package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.BleBmsClient
import com.example.data.HardwareLinkUiState
import com.example.data.InverterModbusPreset
import com.example.data.LinkStatus
import com.example.data.ModbusTcpInverterClient
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class HardwareLinkViewModel(application: Application) : AndroidViewModel(application) {
    private val appContext = application.applicationContext
    private val _uiState = MutableStateFlow(HardwareLinkUiState())
    val uiState: StateFlow<HardwareLinkUiState> = _uiState.asStateFlow()

    private val bleClient = BleBmsClient(appContext) { transform ->
        _uiState.update { it.copy(ble = transform(it.ble)) }
    }

    private var bleScanTimeoutJob: Job? = null
    private var lanScanJob: Job? = null
    private var autoPollJob: Job? = null
    private var singlePollJob: Job? = null

    fun refreshStatus(permissionDenied: Boolean = false) {
        bleClient.refreshEnvironment(permissionDenied = permissionDenied)
        refreshNetworkStatus()
    }

    fun refreshNetworkStatus() {
        viewModelScope.launch {
            val info = withContext(Dispatchers.IO) {
                ModbusTcpInverterClient.inspectNetwork(appContext)
            }
            _uiState.update { current ->
                current.copy(
                    wifi = current.wifi.copy(
                        transportLabel = info.label,
                        isLocalNetworkReady = info.isLocalReady,
                        localIpv4 = info.localIpv4
                    )
                )
            }
        }
    }

    fun toggleBmsFilter(enabled: Boolean) {
        _uiState.update { it.copy(ble = it.ble.copy(filterBmsOnly = enabled)) }
    }

    fun startBleScan() {
        bleScanTimeoutJob?.cancel()
        val started = bleClient.startScan()
        if (started) {
            bleScanTimeoutJob = viewModelScope.launch {
                delay(12_000L)
                bleClient.stopScan(updateStatus = true)
            }
        }
    }

    fun stopBleScan() {
        bleScanTimeoutJob?.cancel()
        bleScanTimeoutJob = null
        bleClient.stopScan(updateStatus = true)
    }

    fun connectBle(address: String, name: String) {
        bleScanTimeoutJob?.cancel()
        bleScanTimeoutJob = null
        bleClient.connect(address, name)
    }

    fun disconnectBle() {
        bleScanTimeoutJob?.cancel()
        bleScanTimeoutJob = null
        bleClient.disconnect()
    }

    fun selectModbusPreset(preset: InverterModbusPreset) {
        _uiState.update { current ->
            current.copy(
                wifi = current.wifi.copy(
                    preset = preset,
                    portText = preset.defaultPort.toString(),
                    unitIdText = preset.unitId.toString(),
                    startAddressText = preset.startAddress.toString(),
                    registerCountText = preset.registerCount.toString(),
                    errorMessage = null
                )
            )
        }
    }

    fun updateHost(value: String) {
        _uiState.update { it.copy(wifi = it.wifi.copy(host = value.trim(), errorMessage = null)) }
    }

    fun updatePort(value: String) {
        val filtered = value.filter { it.isDigit() }.take(5)
        _uiState.update { it.copy(wifi = it.wifi.copy(portText = filtered, errorMessage = null)) }
    }

    fun updateUnitId(value: String) {
        val filtered = value.filter { it.isDigit() }.take(3)
        _uiState.update { it.copy(wifi = it.wifi.copy(unitIdText = filtered, errorMessage = null)) }
    }

    fun updateStartAddress(value: String) {
        val filtered = value.filter { it.isDigit() }.take(5)
        _uiState.update { it.copy(wifi = it.wifi.copy(startAddressText = filtered, errorMessage = null)) }
    }

    fun updateRegisterCount(value: String) {
        val filtered = value.filter { it.isDigit() }.take(2)
        _uiState.update { it.copy(wifi = it.wifi.copy(registerCountText = filtered, errorMessage = null)) }
    }

    fun selectDiscoveredHost(host: String, port: Int) {
        _uiState.update {
            it.copy(
                wifi = it.wifi.copy(
                    host = host,
                    portText = port.toString(),
                    errorMessage = null,
                    statusMessage = "Selected $host:$port — tap Connect & Read to query holding registers."
                )
            )
        }
    }

    fun scanLocalLan() {
        lanScanJob?.cancel()
        lanScanJob = viewModelScope.launch {
            val info = withContext(Dispatchers.IO) {
                ModbusTcpInverterClient.inspectNetwork(appContext)
            }
            val ipv4 = info.localIpv4
            if (!info.isLocalReady || ipv4.isNullOrBlank()) {
                _uiState.update { current ->
                    current.copy(
                        wifi = current.wifi.copy(
                            transportLabel = info.label,
                            isLocalNetworkReady = info.isLocalReady,
                            localIpv4 = info.localIpv4,
                            isScanningLan = false,
                            errorMessage = "Connect this device to your inverter's Wi-Fi or Ethernet LAN to scan for Modbus gateways."
                        )
                    )
                }
                return@launch
            }
            val subnetLabel = ipv4.substringBeforeLast(".") + ".0/24"
            _uiState.update { current ->
                current.copy(
                    wifi = current.wifi.copy(
                        transportLabel = info.label,
                        isLocalNetworkReady = true,
                        localIpv4 = ipv4,
                        isScanningLan = true,
                        discoveredHosts = emptyList(),
                        errorMessage = null,
                        statusMessage = "Scanning $subnetLabel on TCP ports 502 & 8899…"
                    )
                )
            }
            try {
                val hosts = ModbusTcpInverterClient.scanLocalSubnet(ipv4, listOf(502, 8899))
                _uiState.update { current ->
                    current.copy(
                        wifi = current.wifi.copy(
                            isScanningLan = false,
                            discoveredHosts = hosts,
                            statusMessage = if (hosts.isEmpty()) {
                                "LAN scan finished — no Modbus TCP ports (502 / 8899) responded on $subnetLabel."
                            } else {
                                "Found ${hosts.size} gateway endpoint${if (hosts.size == 1) "" else "s"} on $subnetLabel."
                            }
                        )
                    )
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Exception) {
                _uiState.update { current ->
                    current.copy(
                        wifi = current.wifi.copy(
                            isScanningLan = false,
                            errorMessage = "LAN scan error: ${e.message ?: "unknown error"}"
                        )
                    )
                }
            }
        }
    }

    fun stopLanScan() {
        lanScanJob?.cancel()
        lanScanJob = null
        _uiState.update { current ->
            current.copy(
                wifi = current.wifi.copy(
                    isScanningLan = false,
                    statusMessage = "LAN scan stopped."
                )
            )
        }
    }

    fun pollModbusNow() {
        singlePollJob?.cancel()
        singlePollJob = viewModelScope.launch {
            executeModbusPoll()
        }
    }

    fun toggleAutoPoll(enabled: Boolean) {
        autoPollJob?.cancel()
        autoPollJob = null
        _uiState.update { it.copy(wifi = it.wifi.copy(autoPollEnabled = enabled)) }
        if (enabled) {
            autoPollJob = viewModelScope.launch {
                while (isActive) {
                    val ok = executeModbusPoll()
                    if (!ok) {
                        _uiState.update { it.copy(wifi = it.wifi.copy(autoPollEnabled = false)) }
                        break
                    }
                    delay(5_000L)
                }
            }
        }
    }

    fun disconnectWifi() {
        autoPollJob?.cancel()
        autoPollJob = null
        singlePollJob?.cancel()
        singlePollJob = null
        _uiState.update { current ->
            current.copy(
                wifi = current.wifi.copy(
                    autoPollEnabled = false,
                    status = LinkStatus.DISCONNECTED,
                    latencyMs = null,
                    lastPollLabel = null,
                    registers = emptyList(),
                    errorMessage = null,
                    statusMessage = "Inverter Modbus TCP session closed."
                )
            )
        }
    }

    private suspend fun executeModbusPoll(): Boolean {
        val cfg = _uiState.value.wifi
        val host = cfg.host.trim()
        val port = cfg.portText.toIntOrNull()
        val unitId = cfg.unitIdText.toIntOrNull()
        val startAddr = cfg.startAddressText.toIntOrNull()
        val count = cfg.registerCountText.toIntOrNull()

        val validationError = when {
            host.isBlank() -> "Enter an inverter IP address or hostname."
            port == null || port !in 1..65535 -> "TCP port must be between 1 and 65535."
            unitId == null || unitId !in 1..247 -> "Modbus unit ID must be between 1 and 247."
            startAddr == null || startAddr !in 0..65535 -> "Start register must be between 0 and 65535."
            count == null || count !in 1..32 -> "Register count must be between 1 and 32."
            else -> null
        }
        if (validationError != null) {
            _uiState.update {
                it.copy(wifi = it.wifi.copy(status = LinkStatus.ERROR, errorMessage = validationError))
            }
            return false
        }

        _uiState.update {
            it.copy(
                wifi = it.wifi.copy(
                    status = if (it.wifi.status == LinkStatus.CONNECTED) LinkStatus.CONNECTED else LinkStatus.CONNECTING,
                    statusMessage = "Reading $count holding registers from $host:$port (Unit $unitId @ $startAddr)…",
                    errorMessage = null
                )
            )
        }

        val result = ModbusTcpInverterClient.readHoldingRegisters(
            host = host,
            port = port!!,
            unitId = unitId!!,
            startAddress = startAddr!!,
            quantity = count!!
        )
        return result.fold(
            onSuccess = { poll ->
                _uiState.update {
                    it.copy(
                        wifi = it.wifi.copy(
                            status = LinkStatus.CONNECTED,
                            latencyMs = poll.latencyMs,
                            lastPollLabel = poll.timestampLabel,
                            registers = poll.registers,
                            errorMessage = null,
                            statusMessage = "Read ${poll.registers.size} holding registers in ${poll.latencyMs} ms."
                        )
                    )
                }
                true
            },
            onFailure = { err ->
                if (err is CancellationException) throw err
                _uiState.update {
                    it.copy(
                        wifi = it.wifi.copy(
                            status = LinkStatus.ERROR,
                            latencyMs = null,
                            errorMessage = err.message ?: "Unable to reach $host:$port."
                        )
                    )
                }
                false
            }
        )
    }

    override fun onCleared() {
        bleScanTimeoutJob?.cancel()
        lanScanJob?.cancel()
        autoPollJob?.cancel()
        singlePollJob?.cancel()
        bleClient.release()
        super.onCleared()
    }
}
