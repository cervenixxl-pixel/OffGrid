package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Power
import androidx.compose.material.icons.outlined.PowerOff
import androidx.compose.material.icons.outlined.Refresh
import androidx.compose.material.icons.outlined.ViewModule
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BatteryRackMetric
import com.example.data.ContainerClusterSnapshot
import com.example.data.RackState
import com.example.ui.Formatters
import com.example.ui.theme.TelemetryStyles
import kotlin.math.abs

@Composable
fun MultiRackMetricsCard(
    snapshot: ContainerClusterSnapshot,
    selectedRackIndex: Int,
    derateTempC: Double,
    onSelectRack: (Int) -> Unit,
    onToggleRackIsolation: (Int) -> Unit,
    onRestoreAllRacks: () -> Unit,
    modifier: Modifier = Modifier
) {
    val selectedRack = snapshot.racks.firstOrNull { it.rackIndex == selectedRackIndex }
        ?: snapshot.racks.firstOrNull()

    TerminalCard(
        modifier = modifier.fillMaxWidth(),
        accentTopColor = MaterialTheme.colorScheme.secondary,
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
                    imageVector = Icons.Outlined.ViewModule,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(18.dp)
                )
                Column {
                    Text(
                        text = stringResource(R.string.container_racks_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${snapshot.architectureLabel} · ${snapshot.nominalDcBusV}V bus",
                        style = TelemetryStyles.microMono,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            StatusPill(
                text = "${snapshot.onlineRacks}/${snapshot.totalRacks} ONLINE",
                color = when {
                    snapshot.onlineRacks == 0 -> MaterialTheme.colorScheme.error
                    snapshot.isolatedRacks > 0 -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.secondary
                },
                showDot = snapshot.onlineRacks > 0
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Cluster aggregate strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            RackSummaryChip(
                label = "Avg SoC",
                value = "${Formatters.number(snapshot.averageSocPercent, 1)}%",
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.weight(1f)
            )
            RackSummaryChip(
                label = "Avg SoH",
                value = "${Formatters.number(snapshot.averageSohPercent, 1)}%",
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.weight(1f)
            )
            RackSummaryChip(
                label = "Max ΔV",
                value = "${snapshot.maxCellDeltaMv} mV",
                tint = if (snapshot.maxCellDeltaMv >= 28) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            RackSummaryChip(
                label = "DC Bus",
                value = "${if (snapshot.totalDcCurrentA >= 0.5) "+" else ""}${Formatters.number(snapshot.totalDcCurrentA, 0)} A",
                tint = when {
                    snapshot.totalDcCurrentA > 1.0 -> MaterialTheme.colorScheme.secondary
                    snapshot.totalDcCurrentA < -1.0 -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.weight(1f)
            )
        }

        if (snapshot.isolatedRacks > 0) {
            Spacer(modifier = Modifier.height(8.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(9.dp))
                    .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.55f))
                    .border(
                        1.dp,
                        MaterialTheme.colorScheme.primary.copy(alpha = 0.45f),
                        RoundedCornerShape(9.dp)
                    )
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "${snapshot.isolatedRacks} rack${if (snapshot.isolatedRacks > 1) "s" else ""} isolated · ${Formatters.number(snapshot.effectivePowerKw, 0)} kW cap",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.weight(1f)
                )
                OutlinedButton(
                    onClick = onRestoreAllRacks,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 36.dp)
                        .testTag("container_restore_all_racks_button"),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.primary)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(
                        text = stringResource(R.string.action_reconnect_all),
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.primary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Responsive multi-rack grid
        BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
            val columns = when {
                snapshot.racks.size == 1 -> 1
                maxWidth >= 680.dp && snapshot.racks.size >= 3 -> 3
                else -> 2
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                snapshot.racks.chunked(columns).forEach { rowItems ->
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        rowItems.forEach { rack ->
                            RackTile(
                                rack = rack,
                                derateTempC = derateTempC,
                                isSelected = rack.rackIndex == selectedRack?.rackIndex,
                                onClick = { onSelectRack(rack.rackIndex) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        repeat(columns - rowItems.size) {
                            Spacer(modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // Expandable deep-dive panel for the selected battery rack
        AnimatedVisibility(
            visible = selectedRack != null,
            enter = fadeIn() + expandVertically(),
            exit = fadeOut() + shrinkVertically()
        ) {
            selectedRack?.let { rack ->
                SelectedRackInspector(
                    rack = rack,
                    derateTempC = derateTempC,
                    onToggleIsolation = { onToggleRackIsolation(rack.rackIndex) }
                )
            }
        }
    }
}

@Composable
private fun RackSummaryChip(
    label: String,
    value: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Text(
            text = value,
            style = TelemetryStyles.microMono,
            color = tint,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun RackTile(
    rack: BatteryRackMetric,
    derateTempC: Double,
    isSelected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val stateColor = rackStateColor(rack.state)
    val tempColor = thermalColorForTemp(rack.maxTempC, derateTempC)
    val isIsolated = rack.state == RackState.ISOLATED

    Column(
        modifier = modifier
            .defaultMinSize(minHeight = 96.dp)
            .testTag("rack_tile_${rack.rackIndex}")
            .clip(RoundedCornerShape(10.dp))
            .background(
                when {
                    isSelected -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.36f)
                    isIsolated -> MaterialTheme.colorScheme.surfaceContainerLow
                    else -> MaterialTheme.colorScheme.surfaceContainerHigh
                }
            )
            .border(
                width = if (isSelected) 1.4.dp else 1.dp,
                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant,
                shape = RoundedCornerShape(10.dp)
            )
            .clickable(onClick = onClick)
            .padding(10.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(5.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(7.dp)
                        .clip(CircleShape)
                        .background(stateColor)
                )
                Text(
                    text = rack.code,
                    style = TelemetryStyles.tableValue,
                    color = if (isIsolated) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(
                text = rack.state.shortLabel,
                style = TelemetryStyles.microMono,
                color = stateColor,
                fontWeight = FontWeight.SemiBold
            )
        }

        // SoC readout + sleek horizontal charge bar
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Text(
                text = "${Formatters.number(rack.socPercent, 1)}%",
                style = TelemetryStyles.tableValue,
                color = if (isIsolated) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.tertiary,
                fontWeight = FontWeight.Bold
            )
            Text(
                text = "${Formatters.number(rack.maxTempC, 1)}°C",
                style = TelemetryStyles.microMono,
                color = tempColor,
                fontWeight = FontWeight.SemiBold
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth((rack.socPercent / 100.0).toFloat().coerceIn(0.03f, 1f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (isIsolated) MaterialTheme.colorScheme.outline else MaterialTheme.colorScheme.tertiary)
            )
        }

        // Compact voltage / current / deltaV strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "${Formatters.number(rack.dcVoltageV, 0)}V",
                style = TelemetryStyles.microMono,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = if (abs(rack.currentA) < 0.5) "0 A" else "${if (rack.currentA > 0) "+" else ""}${Formatters.number(rack.currentA, 0)}A",
                style = TelemetryStyles.microMono,
                color = when {
                    isIsolated -> MaterialTheme.colorScheme.onSurfaceVariant
                    rack.currentA > 0.5 -> MaterialTheme.colorScheme.secondary
                    rack.currentA < -0.5 -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
            )
            Text(
                text = "Δ${rack.cellDeltaMv}mV",
                style = TelemetryStyles.microMono,
                color = if (rack.cellDeltaMv >= 28) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun SelectedRackInspector(
    rack: BatteryRackMetric,
    derateTempC: Double,
    onToggleIsolation: () -> Unit
) {
    val isIsolated = rack.state == RackState.ISOLATED
    val stateColor = rackStateColor(rack.state)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 12.dp)
            .clip(RoundedCornerShape(11.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(11.dp))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = "Rack ${rack.code} Diagnostics",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold
                    )
                    StatusPill(text = rack.state.label.uppercase(), color = stateColor)
                }
                Text(
                    text = "${Formatters.number(rack.capacityKwh, 1)} kWh string · SoH ${Formatters.number(rack.sohPercent, 2)}%",
                    style = TelemetryStyles.microMono,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            RackSummaryChip(
                label = "Voltage",
                value = "${Formatters.number(rack.dcVoltageV, 1)} V",
                tint = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            RackSummaryChip(
                label = "Power",
                value = "${if (rack.powerKw > 0.2) "+" else ""}${Formatters.number(rack.powerKw, 1)} kW",
                tint = when {
                    rack.powerKw > 0.2 -> MaterialTheme.colorScheme.secondary
                    rack.powerKw < -0.2 -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.weight(1f)
            )
            RackSummaryChip(
                label = "Temp Range",
                value = "${Formatters.number(rack.minTempC, 1)}–${Formatters.number(rack.maxTempC, 1)}°",
                tint = thermalColorForTemp(rack.maxTempC, derateTempC),
                modifier = Modifier.weight(1f)
            )
        }

        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)

        // 8-Module Thermal Uniformity Heatmap Strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = stringResource(R.string.container_module_heatmap_label),
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "Cell spread Δ${rack.cellDeltaMv} mV",
                style = TelemetryStyles.microMono,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            rack.moduleTempsC.forEachIndexed { index, tempC ->
                val cellColor = thermalColorForTemp(tempC, derateTempC)
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(6.dp))
                        .background(cellColor.copy(alpha = 0.22f))
                        .border(1.dp, cellColor.copy(alpha = 0.55f), RoundedCornerShape(6.dp))
                        .padding(vertical = 5.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        text = "M${index + 1}",
                        style = TelemetryStyles.microMono,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        text = "${Formatters.number(tempC, 0)}°",
                        style = TelemetryStyles.microMono,
                        color = cellColor,
                        fontWeight = FontWeight.Bold
                    )
                }
            }
        }

        // DC Contactor Toggle Action
        FilledTonalButton(
            onClick = onToggleIsolation,
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 48.dp)
                .testTag("rack_toggle_isolation_button"),
            shape = MaterialTheme.shapes.small,
            colors = ButtonDefaults.filledTonalButtonColors(
                containerColor = if (isIsolated) {
                    MaterialTheme.colorScheme.secondaryContainer
                } else {
                    MaterialTheme.colorScheme.errorContainer
                },
                contentColor = if (isIsolated) {
                    MaterialTheme.colorScheme.secondary
                } else {
                    MaterialTheme.colorScheme.error
                }
            )
        ) {
            Icon(
                imageVector = if (isIsolated) Icons.Outlined.Power else Icons.Outlined.PowerOff,
                contentDescription = null,
                modifier = Modifier.size(16.dp)
            )
            Spacer(modifier = Modifier.width(6.dp))
            Text(
                text = if (isIsolated) {
                    "Reconnect ${rack.code} DC Contactor"
                } else {
                    "Isolate ${rack.code} for Maintenance"
                },
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

@Composable
internal fun rackStateColor(state: RackState): Color = when (state) {
    RackState.ONLINE -> MaterialTheme.colorScheme.secondary
    RackState.BALANCING -> MaterialTheme.colorScheme.tertiary
    RackState.STANDBY -> MaterialTheme.colorScheme.primary
    RackState.ISOLATED -> MaterialTheme.colorScheme.error
}

@Composable
internal fun thermalColorForTemp(tempC: Double, derateTempC: Double): Color = when {
    tempC >= derateTempC -> MaterialTheme.colorScheme.error
    tempC >= derateTempC - 4.0 -> MaterialTheme.colorScheme.primary
    tempC <= 26.5 -> MaterialTheme.colorScheme.tertiary
    else -> MaterialTheme.colorScheme.secondary
}
