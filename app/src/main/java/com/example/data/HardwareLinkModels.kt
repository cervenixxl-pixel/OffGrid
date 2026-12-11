package com.example.data

import androidx.compose.runtime.Immutable

enum class LinkStatus(val label: String) {
    DISCONNECTED("IDLE"),
    SCANNING("SCANNING"),
    CONNECTING("CONNECTING"),
    CONNECTED("CONNECTED"),
    ERROR("ERROR")
}

enum class InverterModbusPreset(
    val label: String,
    val defaultPort: Int,
    val unitId: Int,
    val startAddress: Int,
    val registerCount: Int,
    val note: String
) {
    SUNSPEC(
        label = "SunSpec",
        defaultPort = 502,
        unitId = 1,
        startAddress = 40070,
        registerCount = 10,
        note = "Standard SunSpec IEEE 1547 inverter model block (FC 0x03)"
    ),
    DEYE_SUNSYNK(
        label = "Deye / SunSynk",
        defaultPort = 502,
        unitId = 1,
        startAddress = 586,
        registerCount = 8,
        note = "Hybrid battery temp, voltage, SoC, power & current block"
    ),
    SOLIS_HYBRID(
        label = "Solis Hybrid",
        defaultPort = 502,
        unitId = 1,
        startAddress = 33133,
        registerCount = 8,
        note = "S5/S6 hybrid inverter battery voltage, current & SoC block"
    ),
    VICTRON_GX(
        label = "Victron GX",
        defaultPort = 502,
        unitId = 100,
        startAddress = 840,
        registerCount = 6,
        note = "Venus OS / Cerbo GX system battery V, I, power & SoC"
    ),
    CUSTOM(
        label = "Custom",
        defaultPort = 502,
        unitId = 1,
        startAddress = 0,
        registerCount = 8,
        note = "Read custom holding registers (1–32 registers, FC 0x03)"
    )
}

@Immutable
data class BleDiscoveredDevice(
    val name: String,
    val address: String,
    val rssiDbm: Int,
    val matchesBmsFilter: Boolean,
    val serviceHints: List<String> = emptyList(),
    val lastSeenMs: Long = 0L
)

@Immutable
data class BleDecodedReading(
    val voltageV: Double? = null,
    val currentA: Double? = null,
    val socPercent: Double? = null,
    val tempC: Double? = null,
    val sourceProtocol: String
)

@Immutable
data class BleBmsUiState(
    val hardwareSupported: Boolean = false,
    val bluetoothEnabled: Boolean = false,
    val hasPermissions: Boolean = false,
    val permissionDenied: Boolean = false,
    val filterBmsOnly: Boolean = false,
    val status: LinkStatus = LinkStatus.DISCONNECTED,
    val discoveredDevices: List<BleDiscoveredDevice> = emptyList(),
    val connectedName: String? = null,
    val connectedAddress: String? = null,
    val connectedRssiDbm: Int? = null,
    val discoveredServiceCount: Int = 0,
    val notifyCharUuid: String? = null,
    val latestReading: BleDecodedReading? = null,
    val recentHexFrames: List<String> = emptyList(),
    val statusMessage: String = "Tap Scan BLE to search for nearby BMS or inverter adapters.",
    val errorMessage: String? = null
)

@Immutable
data class LanDiscoveredHost(
    val host: String,
    val port: Int,
    val latencyMs: Long
)

@Immutable
data class ModbusRegisterEntry(
    val address: Int,
    val rawUnsigned: Int,
    val signedValue: Int
)

@Immutable
data class WifiInverterUiState(
    val transportLabel: String = "Checking network…",
    val isLocalNetworkReady: Boolean = false,
    val localIpv4: String? = null,
    val preset: InverterModbusPreset = InverterModbusPreset.DEYE_SUNSYNK,
    val host: String = "",
    val portText: String = "502",
    val unitIdText: String = "1",
    val startAddressText: String = "586",
    val registerCountText: String = "8",
    val autoPollEnabled: Boolean = false,
    val isScanningLan: Boolean = false,
    val discoveredHosts: List<LanDiscoveredHost> = emptyList(),
    val status: LinkStatus = LinkStatus.DISCONNECTED,
    val latencyMs: Long? = null,
    val lastPollLabel: String? = null,
    val registers: List<ModbusRegisterEntry> = emptyList(),
    val statusMessage: String = "Enter your inverter or RS485-to-Wi-Fi gateway IP, or scan your LAN.",
    val errorMessage: String? = null
)

@Immutable
data class HardwareLinkUiState(
    val ble: BleBmsUiState = BleBmsUiState(),
    val wifi: WifiInverterUiState = WifiInverterUiState()
) {
    val isBleConnected: Boolean get() = ble.status == LinkStatus.CONNECTED
    val isWifiConnected: Boolean get() = wifi.status == LinkStatus.CONNECTED
    val anyConnected: Boolean get() = isBleConnected || isWifiConnected
}
