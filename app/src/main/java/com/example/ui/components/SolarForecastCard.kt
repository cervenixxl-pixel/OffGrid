package com.example.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Cloud
import androidx.compose.material.icons.outlined.FilterDrama
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.Thunderstorm
import androidx.compose.material.icons.outlined.WbSunny
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ArbitrageEngine
import com.example.data.SkyCondition
import com.example.data.SolarForecastSummary
import com.example.data.SolarRegion
import com.example.ui.Formatters
import com.example.ui.theme.TelemetryStyles
import kotlin.math.roundToInt

@Composable
fun SolarForecastCard(
    forecast: SolarForecastSummary,
    baseBuyTriggerRon: Double,
    smartChargeEnabled: Boolean,
    autoBackupOnWeatherEnabled: Boolean,
    emergencyBackupActive: Boolean,
    activeSlotIndex: Int,
    inspectedSlotIndex: Int?,
    onSelectRegion: (SolarRegion) -> Unit,
    onSelectSky: (SkyCondition) -> Unit,
    onToggleSmartCharge: (Boolean) -> Unit,
    onToggleAutoBackupOnWeather: (Boolean) -> Unit,
    onInspectSlot: (Int?) -> Unit,
    modifier: Modifier = Modifier
) {
    val slots = forecast.slots
    val focusIdx = (inspectedSlotIndex ?: activeSlotIndex)
        .coerceIn(0, (slots.lastIndex).coerceAtLeast(0))
    val focusSlot = slots.getOrNull(focusIdx)
    val focusTime = ArbitrageEngine.slotLabel(focusIdx)

    val solarAmber = MaterialTheme.colorScheme.primary
    val emerald = MaterialTheme.colorScheme.secondary
    val surfaceBg = MaterialTheme.colorScheme.surface
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant

    TerminalCard(
        modifier = modifier.fillMaxWidth(),
        accentTopColor = if (smartChargeEnabled) solarAmber else MaterialTheme.colorScheme.outline,
        contentPadding = PaddingValues(14.dp)
    ) {
        // Header row + Auto-Adjust charge schedule switch
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.WbSunny,
                    contentDescription = null,
                    tint = solarAmber,
                    modifier = Modifier.size(20.dp)
                )
                Column {
                    Text(
                        text = "Solar Irradiance Forecast",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        text = "${forecast.region.coordinatesLabel} · ${Formatters.number(forecast.pvArrayKwp, 0)} kWp sim PV",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
            Column(horizontalAlignment = Alignment.End) {
                Switch(
                    checked = smartChargeEnabled,
                    onCheckedChange = onToggleSmartCharge,
                    modifier = Modifier.testTag("switch_solar_smart_charge"),
                    colors = SwitchDefaults.colors(
                        checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                        checkedTrackColor = solarAmber
                    )
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Romanian Region segmented picker (Bucharest vs Constanța)
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SolarRegion.entries.forEach { region ->
                val selected = region == forecast.region
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 40.dp)
                        .testTag("solar_region_${region.name.lowercase()}")
                        .clip(RoundedCornerShape(9.dp))
                        .background(
                            if (selected) MaterialTheme.colorScheme.primaryContainer
                            else MaterialTheme.colorScheme.surfaceContainerHigh
                        )
                        .border(
                            1.dp,
                            if (selected) solarAmber else MaterialTheme.colorScheme.outlineVariant,
                            RoundedCornerShape(9.dp)
                        )
                        .clickable { onSelectRegion(region) }
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = region.label,
                        style = MaterialTheme.typography.labelLarge,
                        color = if (selected) solarAmber else MaterialTheme.colorScheme.onSurface,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Sky condition chips
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            SkyCondition.entries.forEach { sky ->
                val selected = sky == forecast.sky
                val isStorm = sky == SkyCondition.STORM
                val isOvercast = sky == SkyCondition.OVERCAST
                val activeTint = when {
                    isStorm -> MaterialTheme.colorScheme.error
                    isOvercast -> MaterialTheme.colorScheme.primary
                    else -> MaterialTheme.colorScheme.tertiary
                }
                val activeBg = when {
                    isStorm -> MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.78f)
                    isOvercast -> MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.72f)
                    else -> MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f)
                }
                val icon = when (sky) {
                    SkyCondition.CLEAR -> Icons.Outlined.WbSunny
                    SkyCondition.PARTLY_CLOUDY -> Icons.Outlined.FilterDrama
                    SkyCondition.OVERCAST -> Icons.Outlined.Cloud
                    SkyCondition.STORM -> Icons.Outlined.Thunderstorm
                }
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 38.dp)
                        .testTag("solar_sky_${sky.name.lowercase()}")
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (selected) activeBg else MaterialTheme.colorScheme.surfaceContainerLow)
                        .border(
                            1.dp,
                            if (selected) activeTint else MaterialTheme.colorScheme.outlineVariant,
                            RoundedCornerShape(8.dp)
                        )
                        .clickable { onSelectSky(sky) }
                        .padding(horizontal = 4.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.Center
                ) {
                    Icon(
                        imageVector = icon,
                        contentDescription = null,
                        tint = if (selected) activeTint else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(13.dp)
                    )
                    Spacer(modifier = Modifier.width(3.dp))
                    Text(
                        text = sky.shortLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = if (selected) activeTint else MaterialTheme.colorScheme.onSurface,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Auto Emergency Backup toggle on severe storm / heavy cloud cover
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(
                    if (emergencyBackupActive) MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.45f)
                    else MaterialTheme.colorScheme.surfaceContainerLow
                )
                .border(
                    1.dp,
                    if (emergencyBackupActive) MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
                    else MaterialTheme.colorScheme.outlineVariant,
                    RoundedCornerShape(8.dp)
                )
                .padding(horizontal = 10.dp, vertical = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                modifier = Modifier.weight(1f).padding(end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Shield,
                    contentDescription = null,
                    tint = if (emergencyBackupActive) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = stringResource(R.string.auto_weather_backup_label),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Switch(
                checked = autoBackupOnWeatherEnabled,
                onCheckedChange = onToggleAutoBackupOnWeather,
                modifier = Modifier.testTag("switch_auto_weather_backup"),
                colors = SwitchDefaults.colors(
                    checkedThumbColor = MaterialTheme.colorScheme.onSecondary,
                    checkedTrackColor = MaterialTheme.colorScheme.secondary
                )
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 3 compact solar telemetry boxes
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            SolarMetricChip(
                label = "Peak GHI",
                value = "${Formatters.number(forecast.peakIrradianceWm2, 0)} W/m²",
                color = solarAmber,
                modifier = Modifier.weight(1f)
            )
            SolarMetricChip(
                label = "PV Harvest",
                value = "${Formatters.number(forecast.dailyYieldKwh, 1)} kWh",
                color = emerald,
                modifier = Modifier.weight(1f)
            )
            val displayTrigger = if (smartChargeEnabled) forecast.adjustedBuyTriggerRon else baseBuyTriggerRon
            SolarMetricChip(
                label = if (smartChargeEnabled) "AM Buy Auto" else "AM Buy Base",
                value = "≤ ${Formatters.number(displayTrigger, 2)}",
                color = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.weight(1f)
            )
        }

        if (slots.size >= 2) {
            Spacer(modifier = Modifier.height(10.dp))

            // Synced slot readout strip
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 4.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "$focusTime · ${Formatters.number(focusSlot?.irradianceWm2 ?: 0.0, 0)} W/m²",
                    style = TelemetryStyles.microMono,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "${Formatters.number(focusSlot?.pvPowerKw ?: 0.0, 1)} kW PV · Peak ${forecast.peakWindowLabel}",
                    style = TelemetryStyles.microMono,
                    color = solarAmber
                )
            }

            // 96-slot interactive irradiance curve synced with PZU chart cursor
            val yMax = 1000.0
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(112.dp)
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxHeight()
                        .width(36.dp)
                        .padding(vertical = 2.dp),
                    verticalArrangement = Arrangement.SpaceBetween
                ) {
                    Text("1000", style = TelemetryStyles.microMono, color = labelColor)
                    Text("500", style = TelemetryStyles.microMono, color = labelColor)
                    Text("0", style = TelemetryStyles.microMono, color = labelColor)
                }

                Box(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .testTag("solar_irradiance_chart")
                        .semantics {
                            contentDescription = "24-hour simulated solar irradiance curve for ${forecast.region.label}"
                        }
                        .pointerInput(slots.size) {
                            detectTapGestures { offset ->
                                val ratio = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                onInspectSlot((ratio * slots.lastIndex).roundToInt())
                            }
                        }
                        .pointerInput(slots.size) {
                            detectHorizontalDragGestures { change, _ ->
                                change.consume()
                                val ratio = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                                onInspectSlot((ratio * slots.lastIndex).roundToInt())
                            }
                        }
                ) {
                    Canvas(modifier = Modifier.fillMaxSize().padding(vertical = 6.dp)) {
                        val w = size.width
                        val h = size.height
                        if (w <= 0f || h <= 0f) return@Canvas

                        fun xFor(i: Int): Float = (i.toFloat() / slots.lastIndex) * w
                        fun yFor(ghi: Double): Float = h * (1f - (ghi / yMax).toFloat().coerceIn(0f, 1f))

                        val dash = PathEffect.dashPathEffect(floatArrayOf(5f, 5f), 0f)
                        listOf(0f, 0.5f, 1f).forEach { frac ->
                            val y = h * frac
                            drawLine(
                                color = gridColor.copy(alpha = 0.65f),
                                start = Offset(0f, y),
                                end = Offset(w, y),
                                strokeWidth = 1f,
                                pathEffect = if (frac == 1f) null else dash
                            )
                        }

                        // Highlight 300 W/m2 PV-direct charge threshold when smart charge is on
                        if (smartChargeEnabled) {
                            val threshY = yFor(300.0)
                            drawLine(
                                color = emerald.copy(alpha = 0.45f),
                                start = Offset(0f, threshY),
                                end = Offset(w, threshY),
                                strokeWidth = 1.4f,
                                pathEffect = dash
                            )
                        }

                        val linePath = Path()
                        val fillPath = Path()
                        slots.forEachIndexed { idx, s ->
                            val x = xFor(idx)
                            val y = yFor(s.irradianceWm2)
                            if (idx == 0) {
                                linePath.moveTo(x, y)
                                fillPath.moveTo(x, h)
                                fillPath.lineTo(x, y)
                            } else {
                                linePath.lineTo(x, y)
                                fillPath.lineTo(x, y)
                            }
                        }
                        fillPath.lineTo(w, h)
                        fillPath.close()

                        drawPath(
                            path = fillPath,
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    solarAmber.copy(alpha = if (smartChargeEnabled) 0.42f else 0.18f),
                                    solarAmber.copy(alpha = 0.02f)
                                )
                            )
                        )
                        drawPath(
                            path = linePath,
                            color = if (smartChargeEnabled) solarAmber else solarAmber.copy(alpha = 0.55f),
                            style = Stroke(width = 2.8f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )

                        // Vertical cursor synced with active/inspected PZU slot
                        val fx = xFor(focusIdx)
                        val fy = yFor(focusSlot?.irradianceWm2 ?: 0.0)
                        drawLine(
                            color = Color.White.copy(alpha = 0.45f),
                            start = Offset(fx, 0f),
                            end = Offset(fx, h),
                            strokeWidth = 1.4f,
                            pathEffect = dash
                        )
                        drawCircle(color = solarAmber.copy(alpha = 0.30f), radius = 9f, center = Offset(fx, fy))
                        drawCircle(color = surfaceBg, radius = 5f, center = Offset(fx, fy))
                        drawCircle(color = solarAmber, radius = 3.2f, center = Offset(fx, fy))
                    }
                }
            }
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 36.dp),
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                listOf("00:00", "06:00", "12:00", "18:00", "23:45").forEach { tick ->
                    Text(tick, style = TelemetryStyles.microMono, color = labelColor)
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Dynamic charging schedule adjustment status line
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(
                    if (smartChargeEnabled) emerald.copy(alpha = 0.10f)
                    else MaterialTheme.colorScheme.surfaceContainerLow
                )
                .border(
                    1.dp,
                    if (smartChargeEnabled) emerald.copy(alpha = 0.30f)
                    else MaterialTheme.colorScheme.outlineVariant,
                    RoundedCornerShape(8.dp)
                )
                .padding(horizontal = 10.dp, vertical = 7.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            Box(
                modifier = Modifier
                    .size(6.5.dp)
                    .clip(CircleShape)
                    .background(if (smartChargeEnabled) emerald else MaterialTheme.colorScheme.onSurfaceVariant)
            )
            Text(
                text = if (smartChargeEnabled) {
                    forecast.scheduleNote
                } else {
                    "Solar auto-adjust off — charging strictly on base OPCOM PZU trigger (≤ ${Formatters.number(baseBuyTriggerRon, 2)} RON/kWh)."
                },
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

@Composable
private fun SolarMetricChip(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(horizontal = 9.dp, vertical = 7.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = TelemetryStyles.tableValue,
            color = color,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}
