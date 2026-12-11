package com.example.ui.components

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AcUnit
import androidx.compose.material.icons.outlined.LocalFireDepartment
import androidx.compose.material.icons.outlined.RestartAlt
import androidx.compose.material.icons.outlined.Thermostat
import androidx.compose.material.icons.outlined.Tune
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.BatteryRackMetric
import com.example.data.ContainerClusterSnapshot
import com.example.data.ContainerStorageConfig
import com.example.data.CoolingMode
import com.example.data.SolarRegion
import com.example.data.ThermalHealth
import com.example.ui.Formatters
import com.example.ui.theme.TelemetryStyles
import kotlin.math.roundToInt

@Composable
fun ContainerThermalCard(
    snapshot: ContainerClusterSnapshot,
    config: ContainerStorageConfig,
    solarRegion: SolarRegion,
    onSelectCoolingMode: (CoolingMode) -> Unit,
    modifier: Modifier = Modifier
) {
    val thermal = snapshot.thermal
    val healthColor = when (thermal.health) {
        ThermalHealth.OPTIMAL -> MaterialTheme.colorScheme.tertiary
        ThermalHealth.WARM -> MaterialTheme.colorScheme.primary
        ThermalHealth.DERATING -> MaterialTheme.colorScheme.error
    }

    TerminalCard(
        modifier = modifier.fillMaxWidth(),
        accentTopColor = healthColor,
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
                    imageVector = Icons.Outlined.AcUnit,
                    contentDescription = null,
                    tint = healthColor,
                    modifier = Modifier.size(18.dp)
                )
                Column {
                    Text(
                        text = stringResource(R.string.container_thermal_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "Glycol-water cold plate · ${config.coolingMode.label} · ${solarRegion.label}",
                        style = TelemetryStyles.microMono,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            StatusPill(
                text = thermal.health.label,
                color = healthColor,
                showDot = true
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Animated Liquid-Cooling Loop Schematic
        ThermalLoopSchematic(
            racks = snapshot.racks,
            inletTempC = thermal.inletTempC,
            outletTempC = thermal.outletTempC,
            pumpLoadPercent = thermal.pumpLoadPercent,
            compressorLoadPercent = thermal.compressorLoadPercent,
            derateTempC = config.derateTempC
        )

        Spacer(modifier = Modifier.height(10.dp))

        // 2x2 Liquid Loop KPIs
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ThermalKpiTile(
                label = "Inlet / Outlet",
                primary = "${Formatters.number(thermal.inletTempC, 1)}° → ${Formatters.number(thermal.outletTempC, 1)}°C",
                secondary = "Setpoint ${Formatters.number(config.targetCoolantTempC, 1)}°C",
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.weight(1f)
            )
            ThermalKpiTile(
                label = "Loop ΔT / Spread",
                primary = "Δ${Formatters.number(thermal.deltaTC, 1)} °C",
                secondary = "Cell spread ${Formatters.number(thermal.cellSpreadC, 1)}°C",
                tint = healthColor,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ThermalKpiTile(
                label = "Flow / Pressure",
                primary = "${Formatters.number(thermal.coolantFlowLpm, 0)} L/min",
                secondary = "${Formatters.number(thermal.coolantPressureBar, 2)} bar · Pump ${thermal.pumpLoadPercent}%",
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.weight(1f)
            )
            ThermalKpiTile(
                label = "HVAC Parasitic",
                primary = "${Formatters.number(thermal.hvacDrawKw, 1)} kW",
                secondary = "Comp ${thermal.compressorLoadPercent}% · COP ${Formatters.number(thermal.cop, 1)}",
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Pack temperature envelope bar (10°C .. 50°C) with optimal window and derate line
        ThermalRangeBar(
            minTempC = thermal.minCellTempC,
            maxTempC = thermal.maxCellTempC,
            derateTempC = config.derateTempC,
            healthColor = healthColor
        )

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(modifier = Modifier.height(8.dp))

        // Enclosure environment & fire suppression interlock strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Thermostat,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "Amb ${Formatters.number(thermal.ambientTempC, 1)}°C",
                        style = TelemetryStyles.microMono,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(3.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.WaterDrop,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(14.dp)
                    )
                    Text(
                        text = "${thermal.humidityPercent}% RH · ${thermal.offGasPpm} ppm",
                        style = TelemetryStyles.microMono,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.LocalFireDepartment,
                    contentDescription = null,
                    tint = if (config.fireInterlockArmed) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                    modifier = Modifier.size(14.dp)
                )
                Text(
                    text = thermal.aerosolStatus,
                    style = TelemetryStyles.microMono,
                    color = if (config.fireInterlockArmed) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Quick Cooling Mode Selector Strip
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CoolingMode.entries.forEach { mode ->
                val selected = mode == config.coolingMode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 42.dp)
                        .testTag("thermal_quick_mode_${mode.name.lowercase()}")
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (selected) MaterialTheme.colorScheme.tertiaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                        .border(
                            1.dp,
                            if (selected) MaterialTheme.colorScheme.tertiary
                            else MaterialTheme.colorScheme.outlineVariant,
                            RoundedCornerShape(8.dp)
                        )
                        .clickable { onSelectCoolingMode(mode) }
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = mode.shortLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurface,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun ThermalLoopSchematic(
    racks: List<BatteryRackMetric>,
    inletTempC: Double,
    outletTempC: Double,
    pumpLoadPercent: Int,
    compressorLoadPercent: Int,
    derateTempC: Double
) {
    val transition = rememberInfiniteTransition(label = "coolant_flow")
    val durationMs = (2400 - (pumpLoadPercent * 14)).coerceIn(750, 2200)
    val dashPhase by transition.animateFloat(
        initialValue = 0f,
        targetValue = 28f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = durationMs, easing = LinearEasing),
            repeatMode = RepeatMode.Restart
        ),
        label = "coolant_dash_phase"
    )

    val coldColor = MaterialTheme.colorScheme.tertiary
    val optimalColor = MaterialTheme.colorScheme.secondary
    val warmColor = MaterialTheme.colorScheme.primary
    val hotColor = MaterialTheme.colorScheme.error
    val surfaceColor = MaterialTheme.colorScheme.surfaceContainerLow
    val chillerFill = MaterialTheme.colorScheme.surfaceContainerHighest
    val outlineColor = MaterialTheme.colorScheme.outline

    val cdText = stringResource(R.string.cd_thermal_loop_diagram)

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(10.dp))
            .background(surfaceColor)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "CHILLER (${compressorLoadPercent}%)",
                style = TelemetryStyles.microMono,
                color = coldColor
            )
            Text(
                text = "SUPPLY ${Formatters.number(inletTempC, 1)}°C  ·  RETURN ${Formatters.number(outletTempC, 1)}°C",
                style = TelemetryStyles.microMono,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(82.dp)
                .semantics { contentDescription = cdText }
        ) {
            val w = size.width
            val h = size.height
            val chillerW = w * 0.20f
            val pipeStartX = chillerW + 6.dp.toPx()
            val bankStartX = chillerW + w * 0.08f
            val bankEndX = w - 10.dp.toPx()
            val topPipeY = h * 0.22f
            val botPipeY = h * 0.78f
            val pipeStroke = 3.dp.toPx()

            // Cold supply header (top line flowing right)
            drawLine(
                color = coldColor.copy(alpha = 0.28f),
                start = Offset(pipeStartX, topPipeY),
                end = Offset(bankEndX, topPipeY),
                strokeWidth = pipeStroke,
                cap = StrokeCap.Round
            )
            drawLine(
                color = coldColor,
                start = Offset(pipeStartX, topPipeY),
                end = Offset(bankEndX, topPipeY),
                strokeWidth = pipeStroke * 0.75f,
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 14f), -dashPhase)
            )

            // Warm return header (bottom line flowing left)
            val returnBrush = Brush.horizontalGradient(
                colors = listOf(warmColor, if (outletTempC >= derateTempC - 4.0) hotColor else warmColor),
                startX = pipeStartX,
                endX = bankEndX
            )
            drawLine(
                color = warmColor.copy(alpha = 0.28f),
                start = Offset(bankEndX, botPipeY),
                end = Offset(pipeStartX, botPipeY),
                strokeWidth = pipeStroke,
                cap = StrokeCap.Round
            )
            drawLine(
                brush = returnBrush,
                start = Offset(bankEndX, botPipeY),
                end = Offset(pipeStartX, botPipeY),
                strokeWidth = pipeStroke * 0.75f,
                cap = StrokeCap.Round,
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(14f, 14f), dashPhase)
            )

            // Chiller heat-exchanger block on the left
            val chillerHeight = h * 0.76f
            val chillerTop = (h - chillerHeight) / 2f
            drawRoundRect(
                color = chillerFill,
                topLeft = Offset(2.dp.toPx(), chillerTop),
                size = Size(chillerW, chillerHeight),
                cornerRadius = CornerRadius(8.dp.toPx())
            )
            drawRoundRect(
                color = coldColor.copy(alpha = 0.7f),
                topLeft = Offset(2.dp.toPx(), chillerTop),
                size = Size(chillerW, chillerHeight),
                cornerRadius = CornerRadius(8.dp.toPx()),
                style = Stroke(width = 1.4.dp.toPx())
            )
            // Fan blades ring inside chiller
            val fanCenter = Offset(2.dp.toPx() + chillerW / 2f, h / 2f)
            val fanRadius = (minOf(chillerW, chillerHeight) * 0.30f)
            drawCircle(
                color = coldColor.copy(alpha = 0.22f),
                radius = fanRadius,
                center = fanCenter
            )
            drawCircle(
                color = coldColor,
                radius = fanRadius,
                center = fanCenter,
                style = Stroke(width = 1.5.dp.toPx())
            )
            drawCircle(
                color = coldColor,
                radius = 2.5.dp.toPx(),
                center = fanCenter
            )

            // Cold-plate vertical bars for each rack in the active container
            val count = racks.size.coerceAtLeast(1)
            val totalBankW = (bankEndX - bankStartX).coerceAtLeast(40f)
            val gap = if (count > 8) 4.dp.toPx() else 6.dp.toPx()
            val slotW = ((totalBankW - gap * (count - 1)) / count).coerceAtLeast(6f)
            val plateTop = topPipeY + 7.dp.toPx()
            val plateHeight = (botPipeY - topPipeY - 14.dp.toPx()).coerceAtLeast(16f)

            racks.forEachIndexed { idx, rack ->
                val x = bankStartX + idx * (slotW + gap)
                val centerX = x + slotW / 2f
                val rackTint = when {
                    rack.maxTempC >= derateTempC -> hotColor
                    rack.maxTempC >= derateTempC - 4.0 -> warmColor
                    rack.maxTempC <= 26.5 -> coldColor
                    else -> optimalColor
                }
                val isIsolated = rack.state == com.example.data.RackState.ISOLATED

                // Tap risers to top & bottom manifold
                drawLine(
                    color = if (isIsolated) outlineColor.copy(alpha = 0.4f) else coldColor.copy(alpha = 0.65f),
                    start = Offset(centerX, topPipeY),
                    end = Offset(centerX, plateTop),
                    strokeWidth = 1.6.dp.toPx()
                )
                drawLine(
                    color = if (isIsolated) outlineColor.copy(alpha = 0.4f) else rackTint.copy(alpha = 0.7f),
                    start = Offset(centerX, plateTop + plateHeight),
                    end = Offset(centerX, botPipeY),
                    strokeWidth = 1.6.dp.toPx()
                )

                drawRoundRect(
                    brush = Brush.verticalGradient(
                        colors = if (isIsolated) {
                            listOf(outlineColor.copy(alpha = 0.25f), outlineColor.copy(alpha = 0.12f))
                        } else {
                            listOf(coldColor.copy(alpha = 0.38f), rackTint.copy(alpha = 0.72f))
                        },
                        startY = plateTop,
                        endY = plateTop + plateHeight
                    ),
                    topLeft = Offset(x, plateTop),
                    size = Size(slotW, plateHeight),
                    cornerRadius = CornerRadius(4.dp.toPx())
                )
                drawRoundRect(
                    color = if (isIsolated) outlineColor else rackTint,
                    topLeft = Offset(x, plateTop),
                    size = Size(slotW, plateHeight),
                    cornerRadius = CornerRadius(4.dp.toPx()),
                    style = Stroke(width = 1.dp.toPx())
                )
            }
        }
    }
}

@Composable
private fun ThermalRangeBar(
    minTempC: Double,
    maxTempC: Double,
    derateTempC: Double,
    healthColor: Color
) {
    val minScale = 12.0
    val maxScale = 48.0
    val span = maxScale - minScale
    val optStart = ((20.0 - minScale) / span).toFloat().coerceIn(0f, 1f)
    val optEnd = ((28.0 - minScale) / span).toFloat().coerceIn(0f, 1f)
    val packStart = ((minTempC - minScale) / span).toFloat().coerceIn(0f, 0.96f)
    val packEnd = ((maxTempC - minScale) / span).toFloat().coerceIn(packStart + 0.03f, 1f)
    val deratePos = ((derateTempC - minScale) / span).toFloat().coerceIn(0f, 1f)

    val trackColor = MaterialTheme.colorScheme.surfaceContainerHighest
    val optimalBand = MaterialTheme.colorScheme.secondary.copy(alpha = 0.25f)
    val derateColor = MaterialTheme.colorScheme.error

    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Cell Envelope: ${Formatters.number(minTempC, 1)}° – ${Formatters.number(maxTempC, 1)}°C",
                style = TelemetryStyles.microMono,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = "Derate ≥ ${derateTempC.roundToInt()}°C",
                style = TelemetryStyles.microMono,
                color = derateColor
            )
        }
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(10.dp)
                .clip(RoundedCornerShape(5.dp))
        ) {
            drawRoundRect(color = trackColor, size = size, cornerRadius = CornerRadius(size.height / 2f))
            // Optimal 20–28 °C reference band
            drawRect(
                color = optimalBand,
                topLeft = Offset(size.width * optStart, 0f),
                size = Size(size.width * (optEnd - optStart), size.height)
            )
            // Live min-to-max cell span
            drawRoundRect(
                color = healthColor,
                topLeft = Offset(size.width * packStart, 1.5.dp.toPx()),
                size = Size(size.width * (packEnd - packStart), size.height - 3.dp.toPx()),
                cornerRadius = CornerRadius(size.height / 2f)
            )
            // Configurable thermal derate threshold marker
            val dx = size.width * deratePos
            drawLine(
                color = derateColor,
                start = Offset(dx, 0f),
                end = Offset(dx, size.height),
                strokeWidth = 2.dp.toPx()
            )
        }
    }
}

@Composable
private fun ThermalKpiTile(
    label: String,
    primary: String,
    secondary: String,
    tint: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(9.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 10.dp, vertical = 8.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Text(
            text = primary,
            style = TelemetryStyles.tableValue,
            color = tint,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = secondary,
            style = TelemetryStyles.microMono,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
fun ContainerConfigCard(
    snapshot: ContainerClusterSnapshot,
    config: ContainerStorageConfig,
    onSelectCoolingMode: (CoolingMode) -> Unit,
    onTargetTempChange: (Double) -> Unit,
    onMaxCRateChange: (Double) -> Unit,
    onDerateTempChange: (Double) -> Unit,
    onToggleActiveBalancing: (Boolean) -> Unit,
    onTogglePreCool: (Boolean) -> Unit,
    onToggleFireInterlock: (Boolean) -> Unit,
    onResetDefaults: () -> Unit,
    modifier: Modifier = Modifier
) {
    TerminalCard(
        modifier = modifier.fillMaxWidth(),
        accentTopColor = MaterialTheme.colorScheme.primary,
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
                    imageVector = Icons.Outlined.Tune,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Column {
                    Text(
                        text = stringResource(R.string.container_config_title),
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        text = "${snapshot.container.shortSpec} · ${Formatters.number(snapshot.effectivePowerKw, 0)} kW effective",
                        style = TelemetryStyles.microMono,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            OutlinedButton(
                onClick = onResetDefaults,
                modifier = Modifier
                    .defaultMinSize(minHeight = 36.dp)
                    .testTag("container_config_reset_button"),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                shape = RoundedCornerShape(8.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Icon(Icons.Outlined.RestartAlt, contentDescription = null, modifier = Modifier.size(14.dp))
                Spacer(modifier = Modifier.width(4.dp))
                Text(
                    text = stringResource(R.string.action_reset),
                    style = MaterialTheme.typography.labelSmall
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        Text(
            text = config.coolingMode.description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Sliders
        ConfigSliderRow(
            label = "Coolant Setpoint",
            valueLabel = "${Formatters.number(config.targetCoolantTempC, 1)} °C",
            value = config.targetCoolantTempC.toFloat(),
            valueRange = 16f..30f,
            steps = 27,
            accent = MaterialTheme.colorScheme.tertiary,
            testTag = "container_setpoint_slider",
            onValueChange = { raw ->
                val snapped = (raw * 2f).roundToInt() / 2.0
                onTargetTempChange(snapped)
            }
        )

        ConfigSliderRow(
            label = "Max Dispatch C-Rate",
            valueLabel = "${Formatters.number(config.maxCRate, 2)}C · ${Formatters.number(snapshot.nominalPowerKw, 0)} kW",
            value = config.maxCRate.toFloat(),
            valueRange = 0.25f..1.00f,
            steps = 14,
            accent = MaterialTheme.colorScheme.primary,
            testTag = "container_crate_slider",
            onValueChange = { raw ->
                val snapped = (raw * 20f).roundToInt() / 20.0
                onMaxCRateChange(snapped)
            }
        )

        ConfigSliderRow(
            label = "Thermal Derate Cutoff",
            valueLabel = "${config.derateTempC.roundToInt()} °C",
            value = config.derateTempC.toFloat(),
            valueRange = 32f..45f,
            steps = 12,
            accent = MaterialTheme.colorScheme.error,
            testTag = "container_derate_slider",
            onValueChange = { raw ->
                onDerateTempChange(raw.roundToInt().toDouble())
            }
        )

        Spacer(modifier = Modifier.height(4.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(modifier = Modifier.height(6.dp))

        // Operational safety switches
        ConfigSwitchRow(
            title = "Active Cell Balancing",
            subtitle = "Equalizes LiFePO₄ string voltages to keep ΔV tight",
            checked = config.activeBalancingEnabled,
            testTag = "container_balancing_switch",
            onCheckedChange = onToggleActiveBalancing
        )
        ConfigSwitchRow(
            title = "Pre-Cool Before Evening Peak",
            subtitle = "Lowers coolant target ahead of 14:00–17:30 high-rate export",
            checked = config.preCoolBeforePeakEnabled,
            testTag = "container_precool_switch",
            onCheckedChange = onTogglePreCool
        )
        ConfigSwitchRow(
            title = "Fire Suppression Interlock",
            subtitle = "Auto-trips DC contactors on aerosol or VOC threshold",
            checked = config.fireInterlockArmed,
            testTag = "container_fire_interlock_switch",
            onCheckedChange = onToggleFireInterlock
        )

        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            CoolingMode.entries.forEach { mode ->
                val selected = mode == config.coolingMode
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 40.dp)
                        .testTag("config_cooling_mode_${mode.name.lowercase()}")
                        .clip(RoundedCornerShape(8.dp))
                        .background(
                            if (selected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                        .border(
                            1.dp,
                            if (selected) MaterialTheme.colorScheme.primary
                            else MaterialTheme.colorScheme.outlineVariant,
                            RoundedCornerShape(8.dp)
                        )
                        .clickable { onSelectCoolingMode(mode) }
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = mode.shortLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1
                    )
                }
            }
        }
    }
}

@Composable
private fun ConfigSliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    steps: Int,
    accent: Color,
    testTag: String,
    onValueChange: (Float) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = valueLabel,
                style = TelemetryStyles.tableValue,
                color = accent,
                fontWeight = FontWeight.Bold
            )
        }
        Slider(
            value = value,
            onValueChange = onValueChange,
            valueRange = valueRange,
            steps = steps,
            modifier = Modifier
                .fillMaxWidth()
                .testTag(testTag),
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )
        )
    }
}

@Composable
private fun ConfigSwitchRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    testTag: String,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 48.dp)
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .padding(end = 12.dp)
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                fontWeight = FontWeight.Medium
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag),
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = MaterialTheme.colorScheme.primary
            )
        )
    }
}
