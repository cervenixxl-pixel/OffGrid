package com.example.ui.components

import android.bluetooth.BluetoothAdapter
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bluetooth
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.BluetoothDisabled
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.LinkOff
import androidx.compose.material.icons.filled.Radar
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material.icons.filled.WifiOff
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BleBmsUiState
import com.example.data.BleDiscoveredDevice
import com.example.data.BlePermissionHelper
import com.example.data.HardwareLinkUiState
import com.example.data.InverterModbusPreset
import com.example.data.LinkStatus
import com.example.data.WifiInverterUiState
import com.example.ui.Formatters
import com.example.ui.theme.TelemetryStyles
import java.util.Locale

data class HardwareLinkActions(
    val onRefreshStatus: (Boolean) -> Unit,
    val onRefreshNetwork: () -> Unit,
    val onToggleBmsFilter: (Boolean) -> Unit,
    val onStartBleScan: () -> Unit,
    val onStopBleScan: () -> Unit,
    val onConnectBle: (address: String, name: String) -> Unit,
    val onDisconnectBle: () -> Unit,
    val onApplySocToDesk: (socPercent: Double, sourceLabel: String) -> Unit,
    val onSelectModbusPreset: (InverterModbusPreset) -> Unit,
    val onHostChange: (String) -> Unit,
    val onPortChange: (String) -> Unit,
    val onUnitIdChange: (String) -> Unit,
    val onStartAddressChange: (String) -> Unit,
    val onRegisterCountChange: (String) -> Unit,
    val onSelectDiscoveredHost: (host: String, port: Int) -> Unit,
    val onScanLan: () -> Unit,
    val onStopLanScan: () -> Unit,
    val onPollModbusNow: () -> Unit,
    val onToggleAutoPoll: (Boolean) -> Unit,
    val onDisconnectWifi: () -> Unit
)

@Composable
private fun linkStatusColor(status: LinkStatus): Color = when (status) {
    LinkStatus.CONNECTED -> MaterialTheme.colorScheme.secondary
    LinkStatus.SCANNING, LinkStatus.CONNECTING -> MaterialTheme.colorScheme.tertiary
    LinkStatus.ERROR -> MaterialTheme.colorScheme.error
    LinkStatus.DISCONNECTED -> MaterialTheme.colorScheme.onSurfaceVariant
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HardwareLinkSheet(
    state: HardwareLinkUiState,
    actions: HardwareLinkActions,
    onDismiss: () -> Unit
) {
    val sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true)
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = sheetState,
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentColor = MaterialTheme.colorScheme.onSurface
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(horizontal = 16.dp)
                .padding(bottom = 16.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = stringResource(R.string.hardware_link_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.hardware_link_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onDismiss,
                    modifier = Modifier.testTag("hardware_sheet_close_button")
                ) {
                    Icon(
                        imageVector = Icons.Filled.Close,
                        contentDescription = stringResource(R.string.action_close)
                    )
                }
            }

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                LinkTabChip(
                    label = "Bluetooth BMS",
                    connected = state.isBleConnected,
                    selected = selectedTab == 0,
                    onClick = { selectedTab = 0 },
                    testTag = "hardware_tab_ble",
                    modifier = Modifier.weight(1f)
                )
                LinkTabChip(
                    label = "Wi-Fi Inverter",
                    connected = state.isWifiConnected,
                    selected = selectedTab == 1,
                    onClick = { selectedTab = 1 },
                    testTag = "hardware_tab_wifi",
                    modifier = Modifier.weight(1f)
                )
            }

            if (selectedTab == 0) {
                BleBmsConnectionCard(state = state.ble, actions = actions)
            } else {
                WifiInverterConnectionCard(state = state.wifi, actions = actions)
            }
        }
    }
}

@Composable
private fun LinkTabChip(
    label: String,
    connected: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    testTag: String,
    modifier: Modifier = Modifier
) {
    Row(
        modifier = modifier
            .defaultMinSize(minHeight = 44.dp)
            .testTag(testTag)
            .clip(RoundedCornerShape(10.dp))
            .background(
                if (selected) MaterialTheme.colorScheme.primaryContainer
                else MaterialTheme.colorScheme.surfaceContainerHigh
            )
            .border(
                1.dp,
                if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (connected) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(RoundedCornerShape(50))
                    .background(MaterialTheme.colorScheme.secondary)
            )
            Spacer(modifier = Modifier.width(6.dp))
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun BleBmsConnectionCard(
    state: BleBmsUiState,
    actions: HardwareLinkActions,
    modifier: Modifier = Modifier
) {
    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val allGranted = results.values.all { it }
        actions.onRefreshStatus(!allGranted)
        if (allGranted) {
            actions.onStartBleScan()
        }
    }

    val enableBtLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.StartActivityForResult()
    ) {
        actions.onRefreshStatus(false)
    }

    val statusTint = linkStatusColor(state.status)
    val btIcon = when {
        !state.hardwareSupported || !state.bluetoothEnabled -> Icons.Filled.BluetoothDisabled
        state.status == LinkStatus.CONNECTED -> Icons.Filled.BluetoothConnected
        else -> Icons.Filled.Bluetooth
    }
    val visibleDevices = if (state.filterBmsOnly) {
        state.discoveredDevices.filter { it.matchesBmsFilter }
    } else {
        state.discoveredDevices
    }

    TerminalCard(
        modifier = modifier.fillMaxWidth(),
        accentTopColor = statusTint,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(btIcon, contentDescription = null, tint = statusTint, modifier = Modifier.size(20.dp))
                Text(
                    text = stringResource(R.string.ble_bms_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            StatusPill(
                text = state.status.label,
                color = statusTint,
                showDot = state.status == LinkStatus.CONNECTED || state.status == LinkStatus.SCANNING
            )
        }

        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = state.statusMessage,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (!state.errorMessage.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            HardwareErrorBox(state.errorMessage)
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            when {
                !state.hardwareSupported -> {
                    OutlinedButton(
                        onClick = { actions.onRefreshStatus(false) },
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("ble_recheck_button")
                    ) {
                        Text("Recheck Adapter")
                    }
                }
                !state.hasPermissions -> {
                    Button(
                        onClick = { permissionLauncher.launch(BlePermissionHelper.requiredPermissions()) },
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("ble_grant_permission_button")
                    ) {
                        Text(stringResource(R.string.action_grant_ble))
                    }
                }
                !state.bluetoothEnabled -> {
                    Button(
                        onClick = {
                            enableBtLauncher.launch(Intent(BluetoothAdapter.ACTION_REQUEST_ENABLE))
                        },
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("ble_enable_button")
                    ) {
                        Text(stringResource(R.string.action_enable_bt))
                    }
                }
                state.status == LinkStatus.SCANNING -> {
                    OutlinedButton(
                        onClick = actions.onStopBleScan,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("ble_stop_scan_button")
                    ) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(stringResource(R.string.action_stop_scan))
                    }
                }
                else -> {
                    Button(
                        onClick = actions.onStartBleScan,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 48.dp)
                            .testTag("ble_scan_button"),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = MaterialTheme.colorScheme.primary,
                            contentColor = MaterialTheme.colorScheme.onPrimary
                        )
                    ) {
                        Icon(Icons.Filled.Radar, contentDescription = null, modifier = Modifier.size(17.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text(stringResource(R.string.action_scan_ble))
                    }
                }
            }

            Box(
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("ble_filter_bms_chip")
                    .clip(RoundedCornerShape(10.dp))
                    .background(
                        if (state.filterBmsOnly) MaterialTheme.colorScheme.secondaryContainer
                        else MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                    .border(
                        1.dp,
                        if (state.filterBmsOnly) MaterialTheme.colorScheme.secondary
                        else MaterialTheme.colorScheme.outlineVariant,
                        RoundedCornerShape(10.dp)
                    )
                    .clickable { actions.onToggleBmsFilter(!state.filterBmsOnly) }
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    text = if (state.filterBmsOnly) "BMS Only" else "All BLE",
                    style = MaterialTheme.typography.labelMedium,
                    color = if (state.filterBmsOnly) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface
                )
            }
        }

        // Active GATT connection readout
        if (state.connectedAddress != null) {
            Spacer(modifier = Modifier.height(12.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(10.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .border(1.dp, statusTint.copy(alpha = 0.45f), RoundedCornerShape(10.dp))
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = state.connectedName ?: state.connectedAddress,
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = buildString {
                                append(state.connectedAddress)
                                state.connectedRssiDbm?.let { append(" · $it dBm") }
                                if (state.discoveredServiceCount > 0) append(" · ${state.discoveredServiceCount} svc")
                                state.notifyCharUuid?.let { append(" · $it") }
                            },
                            style = TelemetryStyles.microMono,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    OutlinedButton(
                        onClick = actions.onDisconnectBle,
                        modifier = Modifier
                            .defaultMinSize(minHeight = 40.dp)
                            .testTag("ble_disconnect_button"),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 6.dp)
                    ) {
                        Icon(Icons.Filled.LinkOff, contentDescription = null, modifier = Modifier.size(15.dp))
                        Spacer(modifier = Modifier.width(4.dp))
                        Text(stringResource(R.string.action_disconnect), style = MaterialTheme.typography.labelMedium)
                    }
                }

                val reading = state.latestReading
                if (reading != null) {
                    Text(
                        text = "Decoded · ${reading.sourceProtocol}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.secondary
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        reading.socPercent?.let {
                            MiniReadoutTile("SoC", "${Formatters.number(it, 1)}%", Modifier.weight(1f))
                        }
                        reading.voltageV?.let {
                            MiniReadoutTile("Voltage", "${Formatters.number(it, 2)} V", Modifier.weight(1f))
                        }
                        reading.currentA?.let {
                            MiniReadoutTile("Current", "${Formatters.number(it, 1)} A", Modifier.weight(1f))
                        }
                        reading.tempC?.let {
                            MiniReadoutTile("Temp", "${Formatters.number(it, 1)}°C", Modifier.weight(1f))
                        }
                    }
                    reading.socPercent?.let { soc ->
                        Button(
                            onClick = {
                                actions.onApplySocToDesk(soc, state.connectedName ?: "BLE BMS")
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .defaultMinSize(minHeight = 44.dp)
                                .testTag("ble_apply_soc_button")
                        ) {
                            Text("Apply ${Formatters.number(soc, 1)}% SoC to Desk")
                        }
                    }
                }

                if (state.recentHexFrames.isNotEmpty()) {
                    Text(
                        text = "Recent GATT frames",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(6.dp))
                            .background(MaterialTheme.colorScheme.surface)
                            .padding(8.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        state.recentHexFrames.take(5).forEach { line ->
                            Text(
                                text = line,
                                style = TelemetryStyles.microMono,
                                color = MaterialTheme.colorScheme.tertiary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        }

        if (visibleDevices.isNotEmpty()) {
            Spacer(modifier = Modifier.height(12.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(8.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                visibleDevices.forEach { device ->
                    BleDeviceRow(
                        device = device,
                        isConnected = device.address == state.connectedAddress,
                        onConnect = { actions.onConnectBle(device.address, device.name) }
                    )
                }
            }
        }
    }
}

@Composable
private fun BleDeviceRow(
    device: BleDiscoveredDevice,
    isConnected: Boolean,
    onConnect: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 10.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = device.name,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                if (device.matchesBmsFilter) {
                    StatusPill(text = "BMS", color = MaterialTheme.colorScheme.secondary)
                }
            }
            Text(
                text = buildString {
                    append("${device.address} · ${device.rssiDbm} dBm")
                    if (device.serviceHints.isNotEmpty()) {
                        append(" · ${device.serviceHints.joinToString(",")}")
                    }
                },
                style = TelemetryStyles.microMono,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        OutlinedButton(
            onClick = onConnect,
            enabled = !isConnected,
            modifier = Modifier
                .defaultMinSize(minHeight = 40.dp)
                .testTag("ble_connect_${device.address.replace(":", "_")}"),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
        ) {
            Text(
                text = if (isConnected) "Linked" else stringResource(R.string.action_connect),
                style = MaterialTheme.typography.labelMedium
            )
        }
    }
}

@Composable
fun WifiInverterConnectionCard(
    state: WifiInverterUiState,
    actions: HardwareLinkActions,
    modifier: Modifier = Modifier
) {
    val statusTint = linkStatusColor(state.status)

    TerminalCard(
        modifier = modifier.fillMaxWidth(),
        accentTopColor = statusTint,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = if (state.isLocalNetworkReady) Icons.Filled.Wifi else Icons.Filled.WifiOff,
                    contentDescription = null,
                    tint = statusTint,
                    modifier = Modifier.size(20.dp)
                )
                Text(
                    text = stringResource(R.string.wifi_inverter_title),
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            IconButton(
                onClick = actions.onRefreshNetwork,
                modifier = Modifier.testTag("wifi_refresh_network_button")
            ) {
                Icon(
                    imageVector = Icons.Filled.Refresh,
                    contentDescription = "Refresh local network status",
                    modifier = Modifier.size(18.dp)
                )
            }
            StatusPill(
                text = state.status.label,
                color = statusTint,
                showDot = state.status == LinkStatus.CONNECTED
            )
        }

        Text(
            text = state.transportLabel,
            style = TelemetryStyles.microMono,
            color = if (state.isLocalNetworkReady) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = state.statusMessage,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            InverterModbusPreset.entries.forEach { preset ->
                val selected = preset == state.preset
                Box(
                    modifier = Modifier
                        .defaultMinSize(minHeight = 36.dp)
                        .testTag("modbus_preset_${preset.name.lowercase()}")
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (selected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                        .border(
                            1.dp,
                            if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                            RoundedCornerShape(8.dp)
                        )
                        .clickable { actions.onSelectModbusPreset(preset) }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = preset.label,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                    )
                }
            }
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = state.preset.note,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = state.host,
                onValueChange = actions.onHostChange,
                label = { Text("Inverter IP / Host") },
                placeholder = { Text("192.168.1.50") },
                singleLine = true,
                modifier = Modifier
                    .weight(2f)
                    .testTag("modbus_host_input")
            )
            OutlinedTextField(
                value = state.portText,
                onValueChange = actions.onPortChange,
                label = { Text("Port") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier
                    .weight(1f)
                    .testTag("modbus_port_input")
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedTextField(
                value = state.unitIdText,
                onValueChange = actions.onUnitIdChange,
                label = { Text("Unit ID") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier
                    .weight(1f)
                    .testTag("modbus_unit_input")
            )
            OutlinedTextField(
                value = state.startAddressText,
                onValueChange = actions.onStartAddressChange,
                label = { Text("Start Reg") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier
                    .weight(1.2f)
                    .testTag("modbus_start_input")
            )
            OutlinedTextField(
                value = state.registerCountText,
                onValueChange = actions.onRegisterCountChange,
                label = { Text("Qty") },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier
                    .weight(0.8f)
                    .testTag("modbus_count_input")
            )
        }

        if (!state.errorMessage.isNullOrBlank()) {
            Spacer(modifier = Modifier.height(8.dp))
            HardwareErrorBox(state.errorMessage)
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = if (state.isScanningLan) actions.onStopLanScan else actions.onScanLan,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("wifi_scan_lan_button")
            ) {
                if (state.isScanningLan) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                    Spacer(modifier = Modifier.width(6.dp))
                    Text("Stop Scan", maxLines = 1)
                } else {
                    Icon(Icons.Filled.Radar, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(6.dp))
                    Text(stringResource(R.string.action_scan_lan), maxLines = 1)
                }
            }
            Button(
                onClick = actions.onPollModbusNow,
                enabled = state.status != LinkStatus.CONNECTING,
                modifier = Modifier
                    .weight(1.2f)
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("wifi_poll_modbus_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                if (state.status == LinkStatus.CONNECTING) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(16.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onPrimary
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                }
                Text(
                    text = if (state.status == LinkStatus.CONNECTED) {
                        stringResource(R.string.action_poll_now)
                    } else {
                        stringResource(R.string.action_read_registers)
                    },
                    maxLines = 1
                )
            }
        }

        if (state.discoveredHosts.isNotEmpty()) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                state.discoveredHosts.forEach { item ->
                    Box(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 36.dp)
                            .testTag("lan_host_${item.host}_${item.port}")
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.secondaryContainer)
                            .clickable { actions.onSelectDiscoveredHost(item.host, item.port) }
                            .padding(horizontal = 10.dp, vertical = 6.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "${item.host}:${item.port} (${item.latencyMs}ms)",
                            style = TelemetryStyles.microMono,
                            color = MaterialTheme.colorScheme.onSecondaryContainer
                        )
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    text = "Auto-Poll (5s)",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Switch(
                    checked = state.autoPollEnabled,
                    onCheckedChange = actions.onToggleAutoPoll,
                    modifier = Modifier.testTag("wifi_autopoll_switch")
                )
            }
            if (state.status == LinkStatus.CONNECTED) {
                OutlinedButton(
                    onClick = actions.onDisconnectWifi,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 40.dp)
                        .testTag("wifi_disconnect_button"),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp)
                ) {
                    Icon(Icons.Filled.LinkOff, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.action_disconnect), style = MaterialTheme.typography.labelMedium)
                }
            }
        }

        if (state.registers.isNotEmpty()) {
            Spacer(modifier = Modifier.height(10.dp))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Text(
                    text = "Holding Registers (FC 0x03)",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${state.lastPollLabel ?: ""} · ${state.latencyMs ?: 0} ms",
                    style = TelemetryStyles.microMono,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Spacer(modifier = Modifier.height(6.dp))
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(8.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                RegisterTableRow("REG", "DEC", "INT16", "HEX", header = true)
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                state.registers.forEach { reg ->
                    RegisterTableRow(
                        col1 = reg.address.toString(),
                        col2 = reg.rawUnsigned.toString(),
                        col3 = reg.signedValue.toString(),
                        col4 = String.format(Locale.US, "0x%04X", reg.rawUnsigned),
                        header = false
                    )
                }
            }
        }
    }
}

@Composable
private fun RegisterTableRow(
    col1: String,
    col2: String,
    col3: String,
    col4: String,
    header: Boolean
) {
    val color = if (header) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface
    val weight = if (header) FontWeight.Bold else FontWeight.Normal
    Row(modifier = Modifier.fillMaxWidth()) {
        Text(col1, style = TelemetryStyles.microMono, color = color, fontWeight = weight, modifier = Modifier.weight(1.1f))
        Text(col2, style = TelemetryStyles.microMono, color = color, fontWeight = weight, modifier = Modifier.weight(1f))
        Text(col3, style = TelemetryStyles.microMono, color = color, fontWeight = weight, modifier = Modifier.weight(1f))
        Text(col4, style = TelemetryStyles.microMono, color = if (header) color else MaterialTheme.colorScheme.tertiary, fontWeight = weight, modifier = Modifier.weight(1f))
    }
}

@Composable
private fun MiniReadoutTile(label: String, value: String, modifier: Modifier = Modifier) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = TelemetryStyles.tableValue, color = MaterialTheme.colorScheme.onSurface, fontWeight = FontWeight.Bold)
    }
}

@Composable
private fun HardwareErrorBox(message: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f))
            .border(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.6f), RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            text = message,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onErrorContainer
        )
    }
}
