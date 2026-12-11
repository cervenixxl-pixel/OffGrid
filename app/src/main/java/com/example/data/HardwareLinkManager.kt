package com.example.data

import android.Manifest
import android.annotation.SuppressLint
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.bluetooth.le.BluetoothLeScanner
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.content.pm.PackageManager
import android.net.ConnectivityManager
import android.net.NetworkCapabilities
import android.os.Build
import android.os.SystemClock
import androidx.core.content.ContextCompat
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlinx.coroutines.withContext
import java.io.DataInputStream
import java.net.Inet4Address
import java.net.InetSocketAddress
import java.net.NetworkInterface
import java.net.Socket
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.UUID
import java.util.concurrent.atomic.AtomicInteger

object BlePermissionHelper {
    fun requiredPermissions(): Array<String> = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.S) {
        arrayOf(
            Manifest.permission.BLUETOOTH_SCAN,
            Manifest.permission.BLUETOOTH_CONNECT
        )
    } else {
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }

    fun hasPermissions(context: Context): Boolean = requiredPermissions().all { perm ->
        ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
    }
}

class BleBmsClient(
    context: Context,
    private val onStateTransform: ((BleBmsUiState) -> BleBmsUiState) -> Unit
) {
    private val appContext = context.applicationContext
    private val bluetoothManager = appContext.getSystemService(Context.BLUETOOTH_SERVICE) as? BluetoothManager
    private var activeScanner: BluetoothLeScanner? = null
    private var activeGatt: BluetoothGatt? = null
    private var isScanning = false
    private val timeFormat = SimpleDateFormat("HH:mm:ss", Locale.US)

    companion object {
        private val CCCD_UUID: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        private val BATTERY_LEVEL_UUID: UUID = UUID.fromString("00002a19-0000-1000-8000-00805f9b34fb")
        private val KNOWN_SERVICE_PREFIXES = listOf("0000ffe0", "0000fff0", "6e400001", "0000180f", "0000ff00")
        private val KNOWN_NOTIFY_PREFIXES = listOf("0000ffe1", "0000fff1", "6e400003", "00002a19", "0000ff01")
        private val BMS_NAME_KEYWORDS = listOf(
            "BMS", "DALY", "JK-", "JK_", "JBD", "XIAOXIANG", "SEPLOS", "PYLON",
            "VICTRON", "SOLIS", "DEYE", "SUNSYNK", "PACE", "ANT", "LFP", "LIFEPO",
            "BATTERY", "INVERTER", "YELLOWBOX"
        )
    }

    fun refreshEnvironment(permissionDenied: Boolean = false) {
        val supported = appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE) &&
            bluetoothManager?.adapter != null
        val enabled = try {
            bluetoothManager?.adapter?.isEnabled == true
        } catch (_: SecurityException) {
            false
        }
        val granted = BlePermissionHelper.hasPermissions(appContext)
        onStateTransform { current ->
            val msg = when {
                !supported -> "Bluetooth Low Energy hardware is unavailable on this device."
                !granted -> "Bluetooth permission is required to scan and pair with a BMS."
                !enabled -> "Bluetooth is turned off. Enable Bluetooth to scan nearby units."
                current.status == LinkStatus.CONNECTED -> current.statusMessage
                else -> "Ready to scan for nearby BLE BMS & inverter adapters."
            }
            current.copy(
                hardwareSupported = supported,
                bluetoothEnabled = enabled,
                hasPermissions = granted,
                permissionDenied = permissionDenied && !granted,
                statusMessage = msg,
                errorMessage = if (supported && enabled && granted) current.errorMessage else null
            )
        }
    }

    @SuppressLint("MissingPermission")
    fun startScan(): Boolean {
        refreshEnvironment()
        val adapter = bluetoothManager?.adapter
        val supported = appContext.packageManager.hasSystemFeature(PackageManager.FEATURE_BLUETOOTH_LE)
        if (!supported || adapter == null) {
            onStateTransform {
                it.copy(
                    status = LinkStatus.ERROR,
                    errorMessage = "No Bluetooth LE adapter found on this device."
                )
            }
            return false
        }
        if (!BlePermissionHelper.hasPermissions(appContext)) {
            onStateTransform {
                it.copy(
                    hasPermissions = false,
                    errorMessage = "Grant Bluetooth permission before scanning."
                )
            }
            return false
        }
        if (!adapter.isEnabled) {
            onStateTransform {
                it.copy(
                    bluetoothEnabled = false,
                    errorMessage = "Turn on Bluetooth to discover nearby BMS devices."
                )
            }
            return false
        }

        val scanner = adapter.bluetoothLeScanner ?: run {
            onStateTransform {
                it.copy(
                    status = LinkStatus.ERROR,
                    errorMessage = "BLE scanner is temporarily unavailable."
                )
            }
            return false
        }

        stopScan(updateStatus = false)
        return try {
            val settings = ScanSettings.Builder()
                .setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY)
                .build()
            activeScanner = scanner
            isScanning = true
            onStateTransform {
                it.copy(
                    status = if (it.connectedAddress != null) LinkStatus.CONNECTED else LinkStatus.SCANNING,
                    discoveredDevices = emptyList(),
                    statusMessage = "Scanning for nearby Bluetooth LE devices (12s)…",
                    errorMessage = null
                )
            }
            scanner.startScan(null, settings, scanCallback)
            true
        } catch (se: SecurityException) {
            isScanning = false
            onStateTransform {
                it.copy(
                    hasPermissions = false,
                    status = LinkStatus.ERROR,
                    errorMessage = "Bluetooth scan permission rejected: ${se.message ?: "denied"}"
                )
            }
            false
        } catch (e: Exception) {
            isScanning = false
            onStateTransform {
                it.copy(
                    status = LinkStatus.ERROR,
                    errorMessage = "Unable to start BLE scan: ${e.message ?: "unknown error"}"
                )
            }
            false
        }
    }

    @SuppressLint("MissingPermission")
    fun stopScan(updateStatus: Boolean = true) {
        if (!isScanning) return
        isScanning = false
        try {
            if (BlePermissionHelper.hasPermissions(appContext)) {
                activeScanner?.stopScan(scanCallback)
            }
        } catch (_: Exception) {
            // Safe cleanup when adapter transitions off mid-scan
        }
        activeScanner = null
        if (updateStatus) {
            onStateTransform { current ->
                val count = current.discoveredDevices.size
                current.copy(
                    status = if (current.connectedAddress != null) LinkStatus.CONNECTED else LinkStatus.DISCONNECTED,
                    statusMessage = if (current.connectedAddress != null) {
                        current.statusMessage
                    } else if (count == 0) {
                        "Scan finished — no Bluetooth LE devices detected nearby."
                    } else {
                        "Scan finished — found $count nearby Bluetooth LE device${if (count == 1) "" else "s"}."
                    }
                )
            }
        }
    }

    @SuppressLint("MissingPermission")
    fun connect(address: String, displayName: String?) {
        stopScan(updateStatus = false)
        if (!BlePermissionHelper.hasPermissions(appContext)) {
            onStateTransform {
                it.copy(
                    hasPermissions = false,
                    errorMessage = "Grant Bluetooth connect permission first."
                )
            }
            return
        }
        val adapter = bluetoothManager?.adapter ?: run {
            onStateTransform {
                it.copy(status = LinkStatus.ERROR, errorMessage = "Bluetooth adapter unavailable.")
            }
            return
        }
        closeGattInternal()
        try {
            val device = adapter.getRemoteDevice(address)
            val label = displayName?.takeIf { it.isNotBlank() } ?: address
            onStateTransform {
                it.copy(
                    status = LinkStatus.CONNECTING,
                    connectedName = label,
                    connectedAddress = address,
                    discoveredServiceCount = 0,
                    notifyCharUuid = null,
                    latestReading = null,
                    recentHexFrames = emptyList(),
                    statusMessage = "Opening BLE GATT link to $label…",
                    errorMessage = null
                )
            }
            activeGatt = device.connectGatt(appContext, false, gattCallback, android.bluetooth.BluetoothDevice.TRANSPORT_LE)
        } catch (se: SecurityException) {
            onStateTransform {
                it.copy(
                    status = LinkStatus.ERROR,
                    connectedAddress = null,
                    connectedName = null,
                    errorMessage = "Bluetooth connect permission denied."
                )
            }
        } catch (e: Exception) {
            onStateTransform {
                it.copy(
                    status = LinkStatus.ERROR,
                    connectedAddress = null,
                    connectedName = null,
                    errorMessage = "GATT connect failed: ${e.message ?: "invalid device address"}"
                )
            }
        }
    }

    fun disconnect() {
        stopScan(updateStatus = false)
        closeGattInternal()
        onStateTransform {
            it.copy(
                status = LinkStatus.DISCONNECTED,
                connectedName = null,
                connectedAddress = null,
                connectedRssiDbm = null,
                discoveredServiceCount = 0,
                notifyCharUuid = null,
                latestReading = null,
                statusMessage = "Bluetooth BMS disconnected.",
                errorMessage = null
            )
        }
    }

    fun release() {
        stopScan(updateStatus = false)
        closeGattInternal()
    }

    @SuppressLint("MissingPermission")
    private fun closeGattInternal() {
        val gatt = activeGatt ?: return
        activeGatt = null
        try {
            if (BlePermissionHelper.hasPermissions(appContext)) {
                gatt.disconnect()
            }
            gatt.close()
        } catch (_: Exception) {
            // Ignore teardown errors
        }
    }

    private val scanCallback = object : ScanCallback() {
        @SuppressLint("MissingPermission")
        override fun onScanResult(callbackType: Int, result: ScanResult) {
            val device = result.device ?: return
            val address = device.address ?: return
            val rawName = try {
                result.scanRecord?.deviceName ?: device.name
            } catch (_: SecurityException) {
                null
            }?.trim().orEmpty()
            val serviceUuids = result.scanRecord?.serviceUuids
                ?.map { it.uuid.toString().lowercase(Locale.US) }
                .orEmpty()
            val upperName = rawName.uppercase(Locale.US)
            val matchesName = BMS_NAME_KEYWORDS.any { upperName.contains(it) }
            val matchesUuid = serviceUuids.any { uuid -> KNOWN_SERVICE_PREFIXES.any { uuid.startsWith(it) } }
            val hints = serviceUuids.map { it.substring(4, 8).uppercase(Locale.US) }.distinct().take(3)
            val item = BleDiscoveredDevice(
                name = if (rawName.isNotEmpty()) rawName else "Unnamed BLE Device",
                address = address,
                rssiDbm = result.rssi,
                matchesBmsFilter = matchesName || matchesUuid,
                serviceHints = hints,
                lastSeenMs = System.currentTimeMillis()
            )
            onStateTransform { current ->
                val updated = current.discoveredDevices
                    .filterNot { it.address == address }
                    .plus(item)
                    .sortedWith(
                        compareByDescending<BleDiscoveredDevice> { it.matchesBmsFilter }
                            .thenByDescending { it.rssiDbm }
                    )
                    .take(30)
                current.copy(discoveredDevices = updated)
            }
        }

        override fun onScanFailed(errorCode: Int) {
            isScanning = false
            activeScanner = null
            onStateTransform {
                it.copy(
                    status = LinkStatus.ERROR,
                    errorMessage = "BLE scan failed (Android error code $errorCode)."
                )
            }
        }
    }

    private val gattCallback = object : BluetoothGattCallback() {
        @SuppressLint("MissingPermission")
        override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS && newState != BluetoothProfile.STATE_CONNECTED) {
                closeGattInternal()
                onStateTransform {
                    it.copy(
                        status = LinkStatus.ERROR,
                        connectedAddress = null,
                        connectedName = null,
                        connectedRssiDbm = null,
                        discoveredServiceCount = 0,
                        notifyCharUuid = null,
                        errorMessage = "BLE link closed (GATT status $status)."
                    )
                }
                return
            }
            when (newState) {
                BluetoothProfile.STATE_CONNECTED -> {
                    onStateTransform {
                        it.copy(
                            status = LinkStatus.CONNECTED,
                            statusMessage = "Connected — discovering GATT services…",
                            errorMessage = null
                        )
                    }
                    try {
                        gatt.readRemoteRssi()
                        gatt.discoverServices()
                    } catch (_: SecurityException) {
                        onStateTransform { it.copy(errorMessage = "Missing BLUETOOTH_CONNECT to discover services.") }
                    }
                }

                BluetoothProfile.STATE_DISCONNECTED -> {
                    closeGattInternal()
                    onStateTransform {
                        it.copy(
                            status = LinkStatus.DISCONNECTED,
                            connectedAddress = null,
                            connectedName = null,
                            connectedRssiDbm = null,
                            discoveredServiceCount = 0,
                            notifyCharUuid = null,
                            statusMessage = "Bluetooth device disconnected."
                        )
                    }
                }
            }
        }

        override fun onReadRemoteRssi(gatt: BluetoothGatt, rssi: Int, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                onStateTransform { it.copy(connectedRssiDbm = rssi) }
            }
        }

        @SuppressLint("MissingPermission")
        override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
            if (status != BluetoothGatt.GATT_SUCCESS) {
                onStateTransform { it.copy(errorMessage = "Service discovery failed (status $status).") }
                return
            }
            val services = gatt.services.orEmpty()
            val allChars = services.flatMap { it.characteristics.orEmpty() }
            val batteryChar = allChars.firstOrNull { it.uuid == BATTERY_LEVEL_UUID }
            val preferredNotify = allChars.firstOrNull { ch ->
                val uuid = ch.uuid.toString().lowercase(Locale.US)
                KNOWN_NOTIFY_PREFIXES.any { uuid.startsWith(it) } &&
                    (ch.properties and (BluetoothGattCharacteristic.PROPERTY_NOTIFY or BluetoothGattCharacteristic.PROPERTY_INDICATE)) != 0
            } ?: allChars.firstOrNull { ch ->
                (ch.properties and BluetoothGattCharacteristic.PROPERTY_NOTIFY) != 0
            }

            if (preferredNotify != null) {
                try {
                    gatt.setCharacteristicNotification(preferredNotify, true)
                    val descriptor = preferredNotify.getDescriptor(CCCD_UUID)
                    if (descriptor != null) {
                        val value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
                        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                            gatt.writeDescriptor(descriptor, value)
                        } else {
                            @Suppress("DEPRECATION")
                            descriptor.value = value
                            @Suppress("DEPRECATION")
                            gatt.writeDescriptor(descriptor)
                        }
                    }
                } catch (_: Exception) {
                    // Descriptor write optional on custom UART bridges
                }
            }
            if (batteryChar != null && (batteryChar.properties and BluetoothGattCharacteristic.PROPERTY_READ) != 0) {
                try {
                    gatt.readCharacteristic(batteryChar)
                } catch (_: Exception) {
                    // Best-effort read of standard GATT Battery Level
                }
            }

            val shortUuid = preferredNotify?.uuid?.toString()?.uppercase(Locale.US)?.take(8)
            onStateTransform {
                it.copy(
                    status = LinkStatus.CONNECTED,
                    discoveredServiceCount = services.size,
                    notifyCharUuid = shortUuid,
                    statusMessage = if (shortUuid != null) {
                        "Connected · ${services.size} GATT services · listening on $shortUuid"
                    } else {
                        "Connected · ${services.size} GATT services (no notify stream advertised)"
                    }
                )
            }
        }

        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray
        ) {
            handleIncomingBytes(characteristic.uuid, value)
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicChanged(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic
        ) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
                @Suppress("DEPRECATION")
                characteristic.value?.let { handleIncomingBytes(characteristic.uuid, it) }
            }
        }

        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            value: ByteArray,
            status: Int
        ) {
            if (status == BluetoothGatt.GATT_SUCCESS) {
                handleIncomingBytes(characteristic.uuid, value)
            }
        }

        @Deprecated("Deprecated in API 33")
        override fun onCharacteristicRead(
            gatt: BluetoothGatt,
            characteristic: BluetoothGattCharacteristic,
            status: Int
        ) {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU && status == BluetoothGatt.GATT_SUCCESS) {
                @Suppress("DEPRECATION")
                characteristic.value?.let { handleIncomingBytes(characteristic.uuid, it) }
            }
        }
    }

    private fun handleIncomingBytes(uuid: UUID, bytes: ByteArray) {
        if (bytes.isEmpty()) return
        val hex = bytes.take(24).joinToString(" ") { String.format(Locale.US, "%02X", it) } +
            if (bytes.size > 24) " …" else ""
        val stamp = synchronized(timeFormat) { timeFormat.format(Date()) }
        val line = "$stamp [${bytes.size}B] $hex"
        val decoded = decodeKnownBmsFrame(uuid, bytes)
        onStateTransform { current ->
            current.copy(
                latestReading = decoded ?: current.latestReading,
                recentHexFrames = (listOf(line) + current.recentHexFrames).take(10)
            )
        }
    }

    private fun decodeKnownBmsFrame(uuid: UUID, bytes: ByteArray): BleDecodedReading? {
        // Standard Bluetooth SIG Battery Level Service (0x2A19)
        if (uuid == BATTERY_LEVEL_UUID && bytes.isNotEmpty()) {
            val pct = (bytes[0].toInt() and 0xFF).coerceIn(0, 100).toDouble()
            return BleDecodedReading(socPercent = pct, sourceProtocol = "GATT Battery Service")
        }
        // JBD / Xiaoxiang basic info frame: DD 03 00 <len> <V_hi> <V_lo> <I_hi> <I_lo> ... [23]=SoC
        if (bytes.size >= 24 && (bytes[0].toInt() and 0xFF) == 0xDD && (bytes[1].toInt() and 0xFF) == 0x03) {
            val voltageV = (((bytes[4].toInt() and 0xFF) shl 8) or (bytes[5].toInt() and 0xFF)) * 0.01
            val rawCurrent = ((bytes[6].toInt() shl 8) or (bytes[7].toInt() and 0xFF)).toShort().toInt()
            val currentA = rawCurrent * 0.01
            val socPct = (bytes[23].toInt() and 0xFF).coerceIn(0, 100).toDouble()
            val tempC = if (bytes.size >= 29) {
                val rawK = ((bytes[27].toInt() and 0xFF) shl 8) or (bytes[28].toInt() and 0xFF)
                (rawK - 2731) * 0.1
            } else null
            return BleDecodedReading(
                voltageV = voltageV,
                currentA = currentA,
                socPercent = socPct,
                tempC = tempC,
                sourceProtocol = "JBD / Xiaoxiang UART"
            )
        }
        // Daly Smart BMS response frame 0x90: A5 <addr> 90 08 <V_hi> <V_lo> ... <I_hi> <I_lo> <SoC_hi> <SoC_lo>
        if (bytes.size >= 12 && (bytes[0].toInt() and 0xFF) == 0xA5 && (bytes[2].toInt() and 0xFF) == 0x90) {
            val voltageV = (((bytes[4].toInt() and 0xFF) shl 8) or (bytes[5].toInt() and 0xFF)) * 0.1
            val rawCurrent = ((bytes[8].toInt() and 0xFF) shl 8) or (bytes[9].toInt() and 0xFF)
            val currentA = (rawCurrent - 30000) * 0.1
            val socPct = ((((bytes[10].toInt() and 0xFF) shl 8) or (bytes[11].toInt() and 0xFF)) * 0.1).coerceIn(0.0, 100.0)
            return BleDecodedReading(
                voltageV = voltageV,
                currentA = currentA,
                socPercent = socPct,
                sourceProtocol = "Daly Smart BMS"
            )
        }
        return null
    }
}

data class NetworkTransportInfo(
    val label: String,
    val isLocalReady: Boolean,
    val localIpv4: String?
)

data class ModbusPollResult(
    val latencyMs: Long,
    val registers: List<ModbusRegisterEntry>,
    val timestampLabel: String
)

object ModbusTcpInverterClient {
    private val txCounter = AtomicInteger(1)
    private const val CONNECT_TIMEOUT_MS = 3_500
    private const val READ_TIMEOUT_MS = 3_500
    private const val PROBE_TIMEOUT_MS = 220

    fun inspectNetwork(context: Context): NetworkTransportInfo {
        val cm = context.applicationContext.getSystemService(Context.CONNECTIVITY_SERVICE) as? ConnectivityManager
        val network = cm?.activeNetwork
        val caps = if (network != null) cm.getNetworkCapabilities(network) else null
        val localIp = findLocalIpv4Address()
        return when {
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_WIFI) == true -> NetworkTransportInfo(
                label = if (localIp != null) "Wi-Fi · $localIp" else "Wi-Fi Connected",
                isLocalReady = true,
                localIpv4 = localIp
            )
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET) == true -> NetworkTransportInfo(
                label = if (localIp != null) "Ethernet · $localIp" else "Ethernet Connected",
                isLocalReady = true,
                localIpv4 = localIp
            )
            caps?.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR) == true -> NetworkTransportInfo(
                label = "Cellular (join inverter Wi-Fi for LAN)",
                isLocalReady = false,
                localIpv4 = localIp
            )
            else -> NetworkTransportInfo(
                label = "Offline · No local network",
                isLocalReady = false,
                localIpv4 = null
            )
        }
    }

    private fun findLocalIpv4Address(): String? {
        return runCatching {
            val interfaces = NetworkInterface.getNetworkInterfaces() ?: return null
            while (interfaces.hasMoreElements()) {
                val iface = interfaces.nextElement()
                if (!iface.isUp || iface.isLoopback) continue
                val addrs = iface.inetAddresses
                while (addrs.hasMoreElements()) {
                    val addr = addrs.nextElement()
                    if (addr is Inet4Address && !addr.isLoopbackAddress && addr.isSiteLocalAddress) {
                        return addr.hostAddress
                    }
                }
            }
            null
        }.getOrNull()
    }

    suspend fun scanLocalSubnet(
        localIpv4: String,
        ports: List<Int> = listOf(502, 8899)
    ): List<LanDiscoveredHost> = withContext(Dispatchers.IO) {
        val parts = localIpv4.split(".")
        if (parts.size != 4) return@withContext emptyList()
        val prefix = "${parts[0]}.${parts[1]}.${parts[2]}"
        val semaphore = Semaphore(28)

        coroutineScope {
            (1..254).flatMap { octet ->
                val candidate = "$prefix.$octet"
                if (candidate == localIpv4) emptyList()
                else ports.map { port ->
                    async {
                        semaphore.withPermit {
                            val start = SystemClock.elapsedRealtime()
                            val reachable = runCatching {
                                Socket().use { socket ->
                                    socket.connect(InetSocketAddress(candidate, port), PROBE_TIMEOUT_MS)
                                    true
                                }
                            }.getOrDefault(false)
                            if (reachable) {
                                LanDiscoveredHost(
                                    host = candidate,
                                    port = port,
                                    latencyMs = (SystemClock.elapsedRealtime() - start).coerceAtLeast(1L)
                                )
                            } else null
                        }
                    }
                }
            }.awaitAll().filterNotNull().sortedWith(compareBy<LanDiscoveredHost> { it.port }.thenBy { it.latencyMs })
        }
    }

    suspend fun readHoldingRegisters(
        host: String,
        port: Int,
        unitId: Int,
        startAddress: Int,
        quantity: Int
    ): Result<ModbusPollResult> = withContext(Dispatchers.IO) {
        runCatching {
            val txId = txCounter.getAndIncrement() and 0xFFFF
            val clampedQty = quantity.coerceIn(1, 32)
            val request = byteArrayOf(
                ((txId shr 8) and 0xFF).toByte(),
                (txId and 0xFF).toByte(),
                0x00, 0x00, // Protocol ID: Modbus TCP
                0x00, 0x06, // Remaining length
                (unitId and 0xFF).toByte(),
                0x03, // Function Code 0x03: Read Holding Registers
                ((startAddress shr 8) and 0xFF).toByte(),
                (startAddress and 0xFF).toByte(),
                ((clampedQty shr 8) and 0xFF).toByte(),
                (clampedQty and 0xFF).toByte()
            )
            val startMs = SystemClock.elapsedRealtime()
            Socket().use { socket ->
                socket.soTimeout = READ_TIMEOUT_MS
                socket.connect(InetSocketAddress(host, port), CONNECT_TIMEOUT_MS)
                socket.getOutputStream().apply {
                    write(request)
                    flush()
                }
                val input = DataInputStream(socket.getInputStream())
                val mbap = ByteArray(7)
                input.readFully(mbap)
                val respTx = ((mbap[0].toInt() and 0xFF) shl 8) or (mbap[1].toInt() and 0xFF)
                if (respTx != txId) {
                    error("Modbus transaction mismatch (expected $txId, got $respTx).")
                }
                val pduLen = (((mbap[4].toInt() and 0xFF) shl 8) or (mbap[5].toInt() and 0xFF)) - 1
                if (pduLen <= 0 || pduLen > 256) {
                    error("Invalid Modbus PDU length ($pduLen bytes).")
                }
                val pdu = ByteArray(pduLen)
                input.readFully(pdu)
                val fnCode = pdu[0].toInt() and 0xFF
                if ((fnCode and 0x80) != 0) {
                    val exCode = if (pdu.size > 1) pdu[1].toInt() and 0xFF else 0
                    val label = when (exCode) {
                        1 -> "Illegal Function"
                        2 -> "Illegal Data Address"
                        3 -> "Illegal Data Value"
                        4 -> "Device Failure"
                        else -> "Exception 0x${exCode.toString(16).uppercase(Locale.US)}"
                    }
                    error("Inverter returned Modbus error: $label (code $exCode).")
                }
                val byteCount = if (pdu.size > 1) pdu[1].toInt() and 0xFF else 0
                if (byteCount < clampedQty * 2 || pdu.size < 2 + byteCount) {
                    error("Short Modbus register payload ($byteCount bytes).")
                }
                val entries = List(clampedQty) { idx ->
                    val hi = pdu[2 + idx * 2].toInt() and 0xFF
                    val lo = pdu[3 + idx * 2].toInt() and 0xFF
                    val unsigned = (hi shl 8) or lo
                    ModbusRegisterEntry(
                        address = startAddress + idx,
                        rawUnsigned = unsigned,
                        signedValue = unsigned.toShort().toInt()
                    )
                }
                val elapsed = (SystemClock.elapsedRealtime() - startMs).coerceAtLeast(1L)
                val stamp = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
                ModbusPollResult(
                    latencyMs = elapsed,
                    registers = entries,
                    timestampLabel = stamp
                )
            }
        }
    }
}
