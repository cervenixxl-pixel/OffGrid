package com.example.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.AutoGraph
import androidx.compose.material.icons.outlined.BatteryChargingFull
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.Sensors
import androidx.compose.material.icons.outlined.TrendingUp
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.FeedSourceState
import com.example.data.SkyCondition
import com.example.data.SolarRegion
import com.example.data.TradeAction
import com.example.data.VoltGridUiState
import com.example.ui.Formatters
import com.example.ui.components.EngineeringDisclaimerCard
import com.example.ui.components.ProfileModeStrip
import com.example.ui.components.PzuSpotAndSocChart
import com.example.ui.components.SolarForecastCard
import com.example.ui.components.StatusPill
import com.example.ui.components.TerminalCard
import com.example.ui.theme.TelemetryStyles

@Composable
fun LiveGridScreen(
    state: VoltGridUiState,
    onSelectApartment: () -> Unit,
    onSelectSingleHouse: () -> Unit,
    onOpenAgentDesk: () -> Unit,
    onOpenContainerPicker: () -> Unit,
    onToggleTick: () -> Unit,
    onRefreshFeed: () -> Unit,
    onInspectSlot: (Int?) -> Unit,
    onSelectSolarRegion: (SolarRegion) -> Unit,
    onSelectSkyCondition: (SkyCondition) -> Unit,
    onToggleSolarSmartCharge: (Boolean) -> Unit,
    onToggleAutoBackupOnWeather: (Boolean) -> Unit,
    onManualOverride: (TradeAction) -> Unit,
    onStepQuarterHour: () -> Unit,
    onRun24hCycle: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = "Energy Arbitrage & Live Grid",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "YellowGrid RO VPP & YellowBox Modbus dispatch · ${state.activeProfile.title} (${state.activeProfile.shortSpec})",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        item {
            ProfileModeStrip(
                activeCategory = state.activeProfile.category,
                isAgentDeskHighlighted = false,
                containerShortSpec = state.activeProfile.shortSpec,
                onSelectApartment = onSelectApartment,
                onSelectSingleHouse = onSelectSingleHouse,
                onOpenAgentDesk = onOpenAgentDesk,
                onOpenContainerPicker = onOpenContainerPicker
            )
        }

        // Responsive 2x2 KPI grid on phone, 4-across on wide tablets
        item {
            BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                val isWide = maxWidth >= 700.dp
                if (isWide) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(10.dp)
                    ) {
                        SpotKpiCard(state, Modifier.weight(1f))
                        SocKpiCard(state, Modifier.weight(1f))
                        ArbitrageKpiCard(state, Modifier.weight(1f))
                        AgentPnlKpiCard(state, Modifier.weight(1f))
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            SpotKpiCard(state, Modifier.weight(1f))
                            SocKpiCard(state, Modifier.weight(1f))
                        }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(10.dp)
                        ) {
                            ArbitrageKpiCard(state, Modifier.weight(1f))
                            AgentPnlKpiCard(state, Modifier.weight(1f))
                        }
                    }
                }
            }
        }

        // Transelectrica / OPCOM Feed Status Strip
        item {
            FeedStatusCard(
                state = state,
                onToggleTick = onToggleTick,
                onRefreshFeed = onRefreshFeed
            )
        }

        // 24-Hour Romanian Day-Ahead Spot (PZU) & Optimal Agent SoC Chart
        item {
            PzuChartCard(
                state = state,
                onInspectSlot = onInspectSlot
            )
        }

        // Regional Romanian Solar Irradiance Forecast (Bucharest / Constanța)
        item {
            SolarForecastCard(
                forecast = state.solarForecast,
                baseBuyTriggerRon = state.buyTriggerRon,
                smartChargeEnabled = state.solarSmartChargeEnabled,
                autoBackupOnWeatherEnabled = state.autoBackupOnWeatherEnabled,
                emergencyBackupActive = state.emergencyBackupActive,
                activeSlotIndex = state.currentSlotIndex,
                inspectedSlotIndex = state.selectedChartSlotIndex,
                onSelectRegion = onSelectSolarRegion,
                onSelectSky = onSelectSkyCondition,
                onToggleSmartCharge = onToggleSolarSmartCharge,
                onToggleAutoBackupOnWeather = onToggleAutoBackupOnWeather,
                onInspectSlot = onInspectSlot
            )
        }

        // Live Execution & Overrides Quick Dock
        item {
            QuickDispatchCard(
                agentEnabled = state.agentEnabled,
                lastAction = state.lastAction,
                onManualOverride = onManualOverride,
                onStepQuarterHour = onStepQuarterHour,
                onRun24hCycle = onRun24hCycle
            )
        }

        item {
            EngineeringDisclaimerCard()
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun SpotKpiCard(state: VoltGridUiState, modifier: Modifier = Modifier) {
    val slot = state.currentSlot
    TerminalCard(
        modifier = modifier,
        accentTopColor = MaterialTheme.colorScheme.primary,
        contentPadding = PaddingValues(13.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Live RO PZU Spot",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(
                imageVector = Icons.Filled.Bolt,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(16.dp)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = Formatters.number(slot.priceRonKwh, decimals = 3),
                style = TelemetryStyles.kpiHero,
                color = MaterialTheme.colorScheme.primary,
                maxLines = 1
            )
            Text(
                text = "RON",
                style = TelemetryStyles.microMono,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 3.dp)
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "${Formatters.number(slot.priceEurMwh, 1)} €/MWh · ${slot.timeLabel}",
            style = TelemetryStyles.microMono,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun SocKpiCard(state: VoltGridUiState, modifier: Modifier = Modifier) {
    val socFraction by animateFloatAsState(
        targetValue = (state.currentSocPercent / 100.0).toFloat().coerceIn(0f, 1f),
        label = "soc_meter"
    )
    val isSyncHealthy = isGridSyncHealthy(
        frequencyHz = state.telemetry.frequencyHz,
        voltageV = state.telemetry.voltageV,
        balanceStatus = state.telemetry.balanceStatus
    )
    val syncColor = if (isSyncHealthy) {
        MaterialTheme.colorScheme.secondary
    } else {
        MaterialTheme.colorScheme.error
    }
    TerminalCard(
        modifier = modifier,
        borderColor = if (isSyncHealthy) {
            MaterialTheme.colorScheme.outlineVariant
        } else {
            MaterialTheme.colorScheme.error.copy(alpha = 0.55f)
        },
        accentTopColor = if (isSyncHealthy) {
            MaterialTheme.colorScheme.tertiary
        } else {
            MaterialTheme.colorScheme.error
        },
        contentPadding = PaddingValues(13.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Outlined.BatteryChargingFull,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(15.dp)
                )
                Text(
                    text = "BESS SoC & Sync",
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                modifier = Modifier
                    .clip(RoundedCornerShape(50))
                    .background(syncColor.copy(alpha = 0.14f))
                    .border(1.dp, syncColor.copy(alpha = 0.4f), RoundedCornerShape(50))
                    .padding(horizontal = 6.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(3.dp)
            ) {
                PulsingSyncIndicator(
                    isHealthy = isSyncHealthy,
                    modifier = Modifier.testTag("soc_grid_sync_indicator")
                )
                Text(
                    text = if (isSyncHealthy) "SYNC" else "ALERT",
                    style = MaterialTheme.typography.labelSmall,
                    color = syncColor,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1
                )
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = "${Formatters.number(state.currentSocPercent, 1)}%",
                style = TelemetryStyles.kpiHero,
                color = MaterialTheme.colorScheme.tertiary,
                maxLines = 1
            )
            Text(
                text = "${Formatters.number(state.currentEnergyKwh, 1)} kWh",
                style = TelemetryStyles.microMono,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 3.dp),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(socFraction)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(2.dp))
                    .background(MaterialTheme.colorScheme.tertiary)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = "${Formatters.number(state.telemetry.frequencyHz, 3)} Hz · ${state.telemetry.voltageV}V · ${Formatters.number(state.telemetry.renewablePercent, 1)}% Ren",
            style = TelemetryStyles.microMono,
            color = if (isSyncHealthy) {
                MaterialTheme.colorScheme.onSurfaceVariant
            } else {
                MaterialTheme.colorScheme.error
            },
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun isGridSyncHealthy(
    frequencyHz: Double,
    voltageV: Int,
    balanceStatus: String
): Boolean = frequencyHz in 49.960..50.040 &&
    voltageV in 398..405 &&
    !balanceStatus.contains("Alert", ignoreCase = true)

@Composable
private fun PulsingSyncIndicator(
    isHealthy: Boolean,
    modifier: Modifier = Modifier
) {
    val targetColor = if (isHealthy) {
        MaterialTheme.colorScheme.secondary
    } else {
        MaterialTheme.colorScheme.error
    }
    val indicatorColor by animateColorAsState(
        targetValue = targetColor,
        animationSpec = tween(durationMillis = 350),
        label = "grid_sync_color"
    )
    val transition = rememberInfiniteTransition(label = "grid_sync_pulse")
    val pulseProgress by transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(
                durationMillis = if (isHealthy) 1700 else 950,
                easing = FastOutSlowInEasing
            ),
            repeatMode = RepeatMode.Restart
        ),
        label = "grid_sync_ring"
    )
    val description = if (isHealthy) {
        "Transelectrica grid synchronized and healthy"
    } else {
        "Transelectrica grid frequency or voltage deviation alert"
    }

    Box(
        modifier = modifier
            .size(16.dp)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center
    ) {
        Box(
            modifier = Modifier
                .size(14.dp)
                .graphicsLayer {
                    val scale = 0.55f + (pulseProgress * 0.80f)
                    scaleX = scale
                    scaleY = scale
                    alpha = (1f - pulseProgress) * 0.68f
                }
                .clip(CircleShape)
                .background(indicatorColor)
        )
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(indicatorColor)
        )
    }
}

@Composable
private fun ArbitrageKpiCard(state: VoltGridUiState, modifier: Modifier = Modifier) {
    val prof = state.profitability
    TerminalCard(
        modifier = modifier,
        accentTopColor = MaterialTheme.colorScheme.secondary,
        contentPadding = PaddingValues(13.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Net Arbitrage",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Icon(
                imageVector = Icons.Outlined.TrendingUp,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.size(16.dp)
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = Formatters.number(prof.dailyNetTotalRon, decimals = 1, signed = true),
                style = TelemetryStyles.kpiHero,
                color = MaterialTheme.colorScheme.secondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "RON/d",
                style = TelemetryStyles.microMono,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 3.dp)
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "${Formatters.ron(prof.annualNetReturnRon, 0, signed = true)}/yr (${Formatters.number(prof.annualYieldPercent, 0)}% yield)",
            style = TelemetryStyles.microMono,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun AgentPnlKpiCard(state: VoltGridUiState, modifier: Modifier = Modifier) {
    val actionColor = when (state.lastAction) {
        TradeAction.BUY -> MaterialTheme.colorScheme.secondary
        TradeAction.SELL -> MaterialTheme.colorScheme.error
        TradeAction.HOLD -> MaterialTheme.colorScheme.primary
    }
    val pnlColor = if (state.gridSessionPnlRon >= 0.0) {
        MaterialTheme.colorScheme.secondary
    } else {
        MaterialTheme.colorScheme.error
    }
    TerminalCard(
        modifier = modifier,
        accentTopColor = actionColor,
        contentPadding = PaddingValues(13.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Agent & P&L",
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            StatusPill(text = state.lastAction.label, color = actionColor)
        }
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Text(
                text = Formatters.number(state.gridSessionPnlRon, decimals = 2, signed = true),
                style = TelemetryStyles.kpiHero,
                color = pnlColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = "RON",
                style = TelemetryStyles.microMono,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 3.dp)
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "${state.totalExecutions} exec · ${state.buyCount} buy / ${state.sellCount} sell",
            style = TelemetryStyles.microMono,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun FeedStatusCard(
    state: VoltGridUiState,
    onToggleTick: () -> Unit,
    onRefreshFeed: () -> Unit
) {
    val t = state.telemetry
    val isLive = t.pzuFeedState == FeedSourceState.LIVE || t.equityFeedState == FeedSourceState.LIVE
    val statusColor = if (isLive) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary

    TerminalCard(
        containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
        contentPadding = PaddingValues(12.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier.weight(1f)
            ) {
                PulsingSyncIndicator(
                    isHealthy = isGridSyncHealthy(
                        frequencyHz = t.frequencyHz,
                        voltageV = t.voltageV,
                        balanceStatus = t.balanceStatus
                    ),
                    modifier = Modifier.testTag("feed_grid_sync_indicator")
                )
                Text(
                    text = t.balanceStatus,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            StatusPill(
                text = "EUR/RON ${Formatters.number(t.eurRonRate, 4)}",
                color = MaterialTheme.colorScheme.tertiary
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = "${Formatters.number(t.frequencyHz, 3)} Hz · ${t.voltageV}V · ${state.marketModel.title} · ${t.lastUpdatedLabel}",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            FilledTonalButton(
                onClick = onToggleTick,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 42.dp)
                    .testTag("toggle_tick_button"),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                shape = MaterialTheme.shapes.small,
                colors = ButtonDefaults.filledTonalButtonColors(
                    containerColor = if (state.tickRunning) {
                        MaterialTheme.colorScheme.primaryContainer
                    } else {
                        MaterialTheme.colorScheme.surfaceContainerHighest
                    },
                    contentColor = if (state.tickRunning) {
                        MaterialTheme.colorScheme.primary
                    } else {
                        MaterialTheme.colorScheme.onSurface
                    }
                )
            ) {
                Icon(
                    imageVector = if (state.tickRunning) Icons.Filled.Pause else Icons.Filled.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = stringResource(if (state.tickRunning) R.string.action_pause_tick else R.string.action_resume_tick),
                    style = MaterialTheme.typography.labelLarge
                )
            }

            OutlinedButton(
                onClick = onRefreshFeed,
                enabled = !t.isRefreshing,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 42.dp)
                    .testTag("refresh_feed_button"),
                contentPadding = PaddingValues(horizontal = 10.dp, vertical = 8.dp),
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                if (t.isRefreshing) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(14.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.primary
                    )
                } else {
                    Icon(
                        imageVector = Icons.Filled.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                }
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = if (t.isRefreshing) "Syncing…" else stringResource(R.string.action_refresh_feed),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun PzuChartCard(
    state: VoltGridUiState,
    onInspectSlot: (Int?) -> Unit
) {
    val focusIdx = (state.selectedChartSlotIndex ?: state.currentSlotIndex)
        .coerceIn(0, (state.spotCurve.lastIndex).coerceAtLeast(0))
    val focusSlot = state.spotCurve.getOrElse(focusIdx) { state.currentSlot }
    val focusOpt = state.optimalTrajectory.getOrNull(focusIdx)
    val optAction = focusOpt?.action ?: state.lastAction
    val optSoc = focusOpt?.socPercent ?: state.currentSocPercent
    val actionColor = when (optAction) {
        TradeAction.BUY -> MaterialTheme.colorScheme.secondary
        TradeAction.SELL -> MaterialTheme.colorScheme.error
        TradeAction.HOLD -> MaterialTheme.colorScheme.primary
    }

    TerminalCard(contentPadding = PaddingValues(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "24-Hour RO Day-Ahead Spot (PZU) & Optimal SoC",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "96 × 15-min · Min ${Formatters.number(state.minSpotRon, 3)} / Max ${Formatters.number(state.maxSpotRon, 3)} RON/kWh (Spread ${Formatters.number(state.grossSpreadRon, 3)})",
                    style = TelemetryStyles.microMono,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.Outlined.AutoGraph,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Scrub readout bar with precision -15m / +15m stepper and live reset
        val maxSlotIdx = (state.spotCurve.lastIndex).coerceAtLeast(0)
        val isInspecting = state.selectedChartSlotIndex != null
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(
                    1.dp,
                    if (isInspecting) actionColor.copy(alpha = 0.55f) else MaterialTheme.colorScheme.outlineVariant,
                    RoundedCornerShape(8.dp)
                )
                .padding(horizontal = 4.dp, vertical = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .defaultMinSize(minWidth = 36.dp, minHeight = 36.dp)
                    .clip(RoundedCornerShape(6.dp))
                    .clickable(enabled = focusIdx > 0) {
                        onInspectSlot((focusIdx - 1).coerceAtLeast(0))
                    }
                    .testTag("pzu_prev_slot_button"),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                    contentDescription = stringResource(R.string.cd_prev_slot),
                    tint = if (focusIdx > 0) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(18.dp)
                )
            }
            Column(
                modifier = Modifier.weight(1f).padding(horizontal = 4.dp),
                verticalArrangement = Arrangement.spacedBy(1.dp)
            ) {
                Text(
                    text = "${focusSlot.timeLabel} · ${Formatters.number(focusSlot.priceRonKwh, 3)} RON/kWh",
                    style = TelemetryStyles.tableValue,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (isInspecting) {
                        "${Formatters.number(focusSlot.priceEurMwh, 1)} €/MWh · ${Formatters.number(focusSlot.renewableSharePercent, 0)}% renewables"
                    } else {
                        stringResource(R.string.pzu_chart_scrub_hint)
                    },
                    style = TelemetryStyles.microMono,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                if (isInspecting) {
                    StatusPill(
                        text = "LIVE",
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .clickable { onInspectSlot(null) }
                            .testTag("pzu_reset_live_pill")
                    )
                } else {
                    StatusPill(
                        text = "${optAction.label} (${optSoc.toInt()}%)",
                        color = actionColor
                    )
                }
                Box(
                    modifier = Modifier
                        .defaultMinSize(minWidth = 36.dp, minHeight = 36.dp)
                        .clip(RoundedCornerShape(6.dp))
                        .clickable(enabled = focusIdx < maxSlotIdx) {
                            onInspectSlot((focusIdx + 1).coerceAtMost(maxSlotIdx))
                        }
                        .testTag("pzu_next_slot_button"),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = stringResource(R.string.cd_next_slot),
                        tint = if (focusIdx < maxSlotIdx) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.outline,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        PzuSpotAndSocChart(
            curve = state.spotCurve,
            trajectory = state.optimalTrajectory,
            buyTriggerRon = state.buyTriggerRon,
            sellTriggerRon = state.sellTriggerRon,
            activeSlotIndex = state.currentSlotIndex,
            inspectedSlotIndex = state.selectedChartSlotIndex,
            onInspectSlot = onInspectSlot
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Compact legend row
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            ChartLegendItem(color = MaterialTheme.colorScheme.primary, label = "RO Spot", isLine = true)
            ChartLegendItem(color = MaterialTheme.colorScheme.tertiary, label = "Opt SoC", isLine = true)
            ChartLegendItem(color = MaterialTheme.colorScheme.secondary, label = "Auto-Buy", isLine = false)
            ChartLegendItem(color = MaterialTheme.colorScheme.error, label = "Auto-Sell", isLine = false)
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Latest Agent Decision bar
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.45f))
                .border(1.dp, MaterialTheme.colorScheme.primary.copy(alpha = 0.30f), RoundedCornerShape(8.dp))
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(MaterialTheme.colorScheme.primary)
            )
            Text(
                text = "Latest Decision: ${state.latestDecisionText}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onPrimaryContainer
            )
        }
    }
}

@Composable
private fun ChartLegendItem(color: Color, label: String, isLine: Boolean) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        if (isLine) {
            Box(
                modifier = Modifier
                    .width(12.dp)
                    .height(2.5.dp)
                    .clip(RoundedCornerShape(2.dp))
                    .background(color)
            )
        } else {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(color)
            )
        }
        Text(
            text = label,
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun QuickDispatchCard(
    agentEnabled: Boolean,
    lastAction: TradeAction,
    onManualOverride: (TradeAction) -> Unit,
    onStepQuarterHour: () -> Unit,
    onRun24hCycle: () -> Unit
) {
    TerminalCard(contentPadding = PaddingValues(14.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Live Execution & Overrides",
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            StatusPill(
                text = if (agentEnabled) "AUTO ARMED" else "MANUAL",
                color = if (agentEnabled) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                showDot = agentEnabled
            )
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            DispatchActionButton(
                label = stringResource(R.string.action_buy_grid),
                accent = MaterialTheme.colorScheme.secondary,
                selected = lastAction == TradeAction.BUY,
                onClick = { onManualOverride(TradeAction.BUY) },
                modifier = Modifier.weight(1f).testTag("live_buy_grid_button")
            )
            DispatchActionButton(
                label = stringResource(R.string.action_hold),
                accent = MaterialTheme.colorScheme.primary,
                selected = lastAction == TradeAction.HOLD,
                onClick = { onManualOverride(TradeAction.HOLD) },
                modifier = Modifier.weight(1f).testTag("live_hold_button")
            )
            DispatchActionButton(
                label = stringResource(R.string.action_sell_grid),
                accent = MaterialTheme.colorScheme.error,
                selected = lastAction == TradeAction.SELL,
                onClick = { onManualOverride(TradeAction.SELL) },
                modifier = Modifier.weight(1f).testTag("live_sell_grid_button")
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onStepQuarterHour,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 44.dp)
                    .testTag("live_step_15m_button"),
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Icon(Icons.Filled.FastForward, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.action_step_15m), style = MaterialTheme.typography.labelLarge)
            }
            Button(
                onClick = onRun24hCycle,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 44.dp)
                    .testTag("live_run_24h_button"),
                shape = MaterialTheme.shapes.small,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(Icons.Outlined.PlayCircleOutline, contentDescription = null, modifier = Modifier.size(17.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.action_run_24h), style = MaterialTheme.typography.labelLarge)
            }
        }
    }
}

@Composable
fun DispatchActionButton(
    label: String,
    accent: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    FilledTonalButton(
        onClick = onClick,
        modifier = modifier.defaultMinSize(minHeight = 44.dp),
        shape = MaterialTheme.shapes.small,
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 10.dp),
        border = BorderStroke(1.dp, if (selected) accent else accent.copy(alpha = 0.35f)),
        colors = ButtonDefaults.filledTonalButtonColors(
            containerColor = accent.copy(alpha = if (selected) 0.24f else 0.10f),
            contentColor = accent
        )
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.Bold,
            maxLines = 1
        )
    }
}
