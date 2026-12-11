package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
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
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.FastForward
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.outlined.Apartment
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Inventory2
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.NotificationsActive
import androidx.compose.material.icons.outlined.NotificationsOff
import androidx.compose.material.icons.outlined.PlayCircleOutline
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material.icons.outlined.ShowChart
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.testTag
import com.example.ui.components.SampledDrawableImage
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.ArbitrageEngine
import com.example.data.BessCatalog
import com.example.data.BessProfile
import com.example.data.MarketModel
import com.example.data.ProfileCategory
import com.example.data.StrategyPreset
import com.example.data.TradeAction
import com.example.data.VoltGridUiState
import com.example.ui.Formatters
import com.example.ui.components.EngineeringDisclaimerCard
import com.example.ui.components.StatusPill
import com.example.ui.components.TerminalCard
import com.example.ui.theme.TelemetryStyles

@Composable
fun AgentRulesScreen(
    state: VoltGridUiState,
    onSelectProfile: (BessProfile) -> Unit,
    onOpenContainerPicker: () -> Unit,
    onSelectMarketModel: (MarketModel) -> Unit,
    onToggleAgent: (Boolean) -> Unit,
    onSelectPreset: (StrategyPreset) -> Unit,
    onBuyTriggerChange: (Double) -> Unit,
    onSellTriggerChange: (Double) -> Unit,
    onSocFloorChange: (Double) -> Unit,
    onToggleNegativeGuard: (Boolean) -> Unit,
    onToggleAutoEquities: (Boolean) -> Unit,
    onToggleNotifyNegativePzu: (Boolean) -> Unit,
    onToggleNotifyEmergencyFreq: (Boolean) -> Unit,
    onExitEmergencyBackup: () -> Unit,
    onManualOverride: (TradeAction) -> Unit,
    onStepQuarterHour: () -> Unit,
    onRun24hCycle: () -> Unit,
    onReset: () -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Atmospheric Hardware BESS Hero Banner
        item {
            HardwareHeroCard(
                profile = state.activeProfile,
                agentEnabled = state.agentEnabled,
                onReset = onReset
            )
        }

        // Autonomous Buy/Sell Agent Master Toggle
        item {
            TerminalCard(
                accentTopColor = if (state.agentEnabled) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                contentPadding = PaddingValues(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Text(
                                text = "Autonomous Buy / Sell Agent",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            StatusPill(
                                text = if (state.agentEnabled) "Active" else "Paused",
                                color = if (state.agentEnabled) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                                showDot = state.agentEnabled
                            )
                        }
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = if (state.agentEnabled) {
                                "Active — auto-dispatching every 15-min OPCOM PZU slot."
                            } else {
                                "Paused — manual override controls only"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    Switch(
                        checked = state.agentEnabled,
                        onCheckedChange = onToggleAgent,
                        modifier = Modifier.testTag("agent_master_switch"),
                        colors = SwitchDefaults.colors(
                            checkedThumbColor = MaterialTheme.colorScheme.onSecondary,
                            checkedTrackColor = MaterialTheme.colorScheme.secondary
                        )
                    )
                }
            }
        }

        // Hardware BESS Profile Selector
        item {
            TerminalCard(contentPadding = PaddingValues(14.dp)) {
                Text(
                    text = "Hardware BESS Profile",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(10.dp))
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProfileOptionRow(
                        title = "30-Apt Microgrid",
                        subtitle = BessCatalog.apartment30Profile.shortSpec,
                        capex = Formatters.ron(BessCatalog.apartment30Profile.capexRon, 0),
                        icon = Icons.Outlined.Apartment,
                        selected = state.activeProfile.id == BessCatalog.apartment30Profile.id,
                        onClick = { onSelectProfile(BessCatalog.apartment30Profile) },
                        tag = "profile_option_apartment"
                    )
                    ProfileOptionRow(
                        title = "Single House",
                        subtitle = BessCatalog.singleHouseProfile.shortSpec,
                        capex = Formatters.ron(BessCatalog.singleHouseProfile.capexRon, 0),
                        icon = Icons.Outlined.Home,
                        selected = state.activeProfile.id == BessCatalog.singleHouseProfile.id,
                        onClick = { onSelectProfile(BessCatalog.singleHouseProfile) },
                        tag = "profile_option_house"
                    )
                    val isContainer = state.activeProfile.category == ProfileCategory.CONTAINER_BESS
                    ProfileOptionRow(
                        title = if (isContainer) state.activeProfile.title else "Container BESS (10 Sizes)",
                        subtitle = if (isContainer) state.activeProfile.shortSpec else "215 kWh cabinet → 5.02 MWh 20ft HC",
                        capex = if (isContainer) Formatters.ron(state.activeProfile.capexRon, 0) else "Choose",
                        icon = Icons.Outlined.Inventory2,
                        selected = isContainer,
                        trailingChevron = true,
                        onClick = onOpenContainerPicker,
                        tag = "profile_option_container"
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .padding(horizontal = 10.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Memory,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(16.dp)
                    )
                    Column {
                        Text(
                            text = "VPP Controller / Inverter Interface",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = state.activeProfile.controllerLabel,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            fontWeight = FontWeight.Medium
                        )
                    }
                }
            }
        }

        // Romanian Market Model
        item {
            TerminalCard(contentPadding = PaddingValues(14.dp)) {
                Text(
                    text = "Romanian Market Model",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "Reference Example · Adjusts VPP flex uplift & aggregator share",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    MarketModel.entries.forEach { model ->
                        val selected = state.marketModel == model
                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .testTag("market_model_${model.name.lowercase()}")
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceContainerHigh
                                )
                                .border(
                                    1.dp,
                                    if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { onSelectMarketModel(model) }
                                .padding(11.dp)
                        ) {
                            Text(
                                text = model.title,
                                style = MaterialTheme.typography.labelLarge,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.height(3.dp))
                            Text(
                                text = model.subtitle,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 2
                            )
                        }
                    }
                }
            }
        }

        // 01–04 Strategy Preset & Threshold Sliders
        item {
            TerminalCard(contentPadding = PaddingValues(14.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "01. Trading Strategy Preset",
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    if (state.emergencyBackupActive) {
                        StatusPill(
                            text = "BACKUP 80% · EXIT",
                            color = MaterialTheme.colorScheme.error,
                            showDot = true,
                            modifier = Modifier
                                .clickable(onClick = onExitEmergencyBackup)
                                .testTag("rules_exit_backup_pill")
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    StrategyPreset.entries.forEach { preset ->
                        val selected = state.strategyPreset == preset
                        Box(
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 44.dp)
                                .testTag("preset_${preset.name.lowercase()}")
                                .clip(RoundedCornerShape(10.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.surfaceContainerHigh
                                )
                                .border(
                                    1.dp,
                                    if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant,
                                    RoundedCornerShape(10.dp)
                                )
                                .clickable { onSelectPreset(preset) },
                            contentAlignment = Alignment.Center
                        ) {
                            Text(
                                text = preset.label,
                                style = MaterialTheme.typography.labelLarge,
                                fontWeight = FontWeight.Bold,
                                color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(16.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(14.dp))

                RuleSliderRow(
                    label = "02. Auto-Buy Trigger (≤ RON/kWh)",
                    valueLabel = "${Formatters.number(state.buyTriggerRon, 2)} RON",
                    value = state.buyTriggerRon.toFloat(),
                    valueRange = 0f..2.2f,
                    accent = MaterialTheme.colorScheme.secondary,
                    onValueChange = { onBuyTriggerChange(it.toDouble()) },
                    tag = "slider_buy_trigger"
                )

                Spacer(modifier = Modifier.height(12.dp))

                RuleSliderRow(
                    label = "03. Auto-Sell Trigger (≥ RON/kWh)",
                    valueLabel = "${Formatters.number(state.sellTriggerRon, 2)} RON",
                    value = state.sellTriggerRon.toFloat(),
                    valueRange = 0.4f..3.2f,
                    accent = MaterialTheme.colorScheme.error,
                    onValueChange = { onSellTriggerChange(it.toDouble()) },
                    tag = "slider_sell_trigger"
                )

                Spacer(modifier = Modifier.height(12.dp))

                val reserveKwh = state.activeProfile.reserveKwh(state.socFloorPercent)
                RuleSliderRow(
                    label = "04. Backup Reserve SoC Floor",
                    valueLabel = "${state.socFloorPercent.toInt()}% (${Formatters.number(reserveKwh, 1)} kWh)",
                    value = state.socFloorPercent.toFloat(),
                    valueRange = 10f..60f,
                    accent = MaterialTheme.colorScheme.tertiary,
                    onValueChange = { onSocFloorChange(it.toDouble()) },
                    tag = "slider_soc_floor"
                )
            }
        }

        // Guard & Paper Desk Automation Switches
        item {
            TerminalCard(contentPadding = PaddingValues(14.dp)) {
                GuardToggleRow(
                    icon = Icons.Outlined.Shield,
                    iconTint = MaterialTheme.colorScheme.primary,
                    title = "YellowBox Negative-Price Guard",
                    description = "Blocks cheap grid export and charges BESS when 15-min PZU spot drops ≤ 0.05 RON/kWh.",
                    checked = state.negativePriceGuardEnabled,
                    onCheckedChange = onToggleNegativeGuard,
                    tag = "switch_negative_price_guard"
                )
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
                GuardToggleRow(
                    icon = Icons.Outlined.ShowChart,
                    iconTint = MaterialTheme.colorScheme.secondary,
                    title = "Auto-Trade Energy Equities (Paper Desk)",
                    description = "Automatically signals BUY/SELL orders on H2O.RO, SNP.RO, SNG.RO, TEL.RO, ENPH & TSLA.",
                    checked = state.autoTradeEquitiesEnabled,
                    onCheckedChange = onToggleAutoEquities,
                    tag = "switch_auto_trade_equities"
                )
            }
        }

        // Alert Notification Preferences (persisted on device via DataStore)
        item {
            val anyAlertEnabled = state.notifyNegativePzuEnabled || state.notifyEmergencyFreqEnabled
            val pillText = when {
                !anyAlertEnabled -> "OFF"
                state.notificationPermissionDenied -> "IN-APP ONLY"
                else -> "ACTIVE"
            }
            val pillColor = when {
                !anyAlertEnabled -> MaterialTheme.colorScheme.onSurfaceVariant
                state.notificationPermissionDenied -> MaterialTheme.colorScheme.primary
                else -> MaterialTheme.colorScheme.secondary
            }

            TerminalCard(
                accentTopColor = if (anyAlertEnabled) pillColor else null,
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
                            imageVector = if (anyAlertEnabled) {
                                Icons.Outlined.NotificationsActive
                            } else {
                                Icons.Outlined.NotificationsOff
                            },
                            contentDescription = null,
                            tint = pillColor,
                            modifier = Modifier.size(20.dp)
                        )
                        Column {
                            Text(
                                text = "Grid & Price Notifications",
                                style = MaterialTheme.typography.titleMedium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Text(
                                text = "Saved locally · Instant push & in-app alerts",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                    StatusPill(
                        text = pillText,
                        color = pillColor,
                        showDot = anyAlertEnabled && !state.notificationPermissionDenied
                    )
                }

                Spacer(modifier = Modifier.height(12.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(12.dp))

                GuardToggleRow(
                    icon = Icons.Outlined.NotificationsActive,
                    iconTint = MaterialTheme.colorScheme.primary,
                    title = "Negative PZU Spot Prices",
                    description = "Alert when 15-min OPCOM RO PZU spot drops ≤ 0.05 RON/kWh (or turns negative).",
                    checked = state.notifyNegativePzuEnabled,
                    onCheckedChange = onToggleNotifyNegativePzu,
                    tag = "switch_notify_negative_pzu"
                )
                HorizontalDivider(
                    color = MaterialTheme.colorScheme.outlineVariant,
                    modifier = Modifier.padding(vertical = 12.dp)
                )
                GuardToggleRow(
                    icon = Icons.Outlined.WarningAmber,
                    iconTint = MaterialTheme.colorScheme.error,
                    title = "Emergency Grid Frequency Drop",
                    description = "Alert when Transelectrica synchronous frequency dips below 49.960 Hz.",
                    checked = state.notifyEmergencyFreqEnabled,
                    onCheckedChange = onToggleNotifyEmergencyFreq,
                    tag = "switch_notify_emergency_freq"
                )

                if (anyAlertEnabled && state.notificationPermissionDenied) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        text = "System notification permission is off. Alerts will still display inside the app; enable notifications in Android settings for push banners.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.primary,
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(8.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.4f))
                            .border(
                                1.dp,
                                MaterialTheme.colorScheme.primary.copy(alpha = 0.3f),
                                RoundedCornerShape(8.dp)
                            )
                            .padding(horizontal = 10.dp, vertical = 8.dp)
                    )
                }
            }
        }

        // 05. Live Execution & Overrides
        item {
            TerminalCard(contentPadding = PaddingValues(14.dp)) {
                Text(
                    text = "05. Live Execution & Overrides",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(10.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    DispatchActionButton(
                        label = stringResource(R.string.action_buy_grid),
                        accent = MaterialTheme.colorScheme.secondary,
                        selected = state.lastAction == TradeAction.BUY,
                        onClick = { onManualOverride(TradeAction.BUY) },
                        modifier = Modifier.weight(1f).testTag("rules_buy_grid_button")
                    )
                    DispatchActionButton(
                        label = stringResource(R.string.action_hold),
                        accent = MaterialTheme.colorScheme.primary,
                        selected = state.lastAction == TradeAction.HOLD,
                        onClick = { onManualOverride(TradeAction.HOLD) },
                        modifier = Modifier.weight(1f).testTag("rules_hold_button")
                    )
                    DispatchActionButton(
                        label = stringResource(R.string.action_sell_grid),
                        accent = MaterialTheme.colorScheme.error,
                        selected = state.lastAction == TradeAction.SELL,
                        onClick = { onManualOverride(TradeAction.SELL) },
                        modifier = Modifier.weight(1f).testTag("rules_sell_grid_button")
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
                            .testTag("rules_step_15m_button"),
                        shape = MaterialTheme.shapes.small,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
                    ) {
                        Icon(Icons.Filled.FastForward, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(stringResource(R.string.action_step_15m))
                    }
                    Button(
                        onClick = onRun24hCycle,
                        modifier = Modifier
                            .weight(1f)
                            .defaultMinSize(minHeight = 44.dp)
                            .testTag("rules_run_24h_button"),
                        shape = MaterialTheme.shapes.small
                    ) {
                        Icon(Icons.Outlined.PlayCircleOutline, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(5.dp))
                        Text(stringResource(R.string.action_run_24h))
                    }
                }
            }
        }

        // Compact Technical Spec Summary for Selected Profile
        item {
            val p = state.activeProfile
            TerminalCard(
                containerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                contentPadding = PaddingValues(14.dp)
            ) {
                Text(
                    text = "Active Hardware Specification",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(8.dp))
                SpecLine("Nameplate / PCS", "${ArbitrageEngine.formatKwhCompact(p.capacityKwh)} · ${Formatters.number(p.pcsKw, 0)} kW")
                SpecLine("Tradeable Window", "${Formatters.number(state.profitability.tradeableKwh, 1)} kWh (above ${state.socFloorPercent.toInt()}%)")
                SpecLine("Max 15-min Step", "${Formatters.number(p.maxQuarterHourKwh, 2)} kWh / slot")
                SpecLine("Grid Connection", p.voltageLabel)
                SpecLine("Footprint", p.footprintLabel)
                SpecLine("Estimated Capex", Formatters.ron(p.capexRon, 0))
            }
        }

        item {
            EngineeringDisclaimerCard()
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun HardwareHeroCard(
    profile: BessProfile,
    agentEnabled: Boolean,
    onReset: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(148.dp)
            .clip(MaterialTheme.shapes.medium)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
    ) {
        SampledDrawableImage(
            resId = R.drawable.img_bess_hero_1796975995677,
            contentDescription = stringResource(R.string.cd_bess_hero),
            maxDimensionPx = 960,
            contentScale = ContentScale.Crop,
            modifier = Modifier.fillMaxSize()
        )
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.horizontalGradient(
                        colors = listOf(
                            Color(0xF00B0F14),
                            Color(0xC80B0F14),
                            Color(0x520B0F14)
                        )
                    )
                )
        )
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(14.dp),
            verticalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPill(
                    text = if (agentEnabled) "AUTO DISPATCH ON" else "SIMULATION STANDBY",
                    color = if (agentEnabled) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                    showDot = true,
                    containerAlpha = 0.22f
                )
                OutlinedButton(
                    onClick = onReset,
                    modifier = Modifier
                        .defaultMinSize(minHeight = 36.dp)
                        .testTag("reset_agent_button"),
                    contentPadding = PaddingValues(horizontal = 10.dp, vertical = 4.dp),
                    shape = RoundedCornerShape(8.dp),
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    colors = ButtonDefaults.outlinedButtonColors(
                        containerColor = Color(0xAA0B0F14),
                        contentColor = MaterialTheme.colorScheme.onSurface
                    )
                ) {
                    Icon(Icons.Filled.RestartAlt, contentDescription = null, modifier = Modifier.size(15.dp))
                    Spacer(modifier = Modifier.width(4.dp))
                    Text(stringResource(R.string.action_reset), style = MaterialTheme.typography.labelMedium)
                }
            }
            Column {
                Text(
                    text = "Auto-Agent & Arbitrage Controls",
                    style = MaterialTheme.typography.titleLarge,
                    color = Color.White
                )
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${profile.title} · ${profile.shortSpec}",
                    style = TelemetryStyles.microMono,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}

@Composable
private fun ProfileOptionRow(
    title: String,
    subtitle: String,
    capex: String,
    icon: ImageVector,
    selected: Boolean,
    onClick: () -> Unit,
    tag: String,
    trailingChevron: Boolean = false
) {
    val bg = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.7f) else MaterialTheme.colorScheme.surfaceContainerHigh
    val border = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 56.dp)
            .testTag(tag)
            .clip(RoundedCornerShape(10.dp))
            .background(bg)
            .border(1.dp, border, RoundedCornerShape(10.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.size(20.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = TelemetryStyles.microMono,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Text(
            text = capex,
            style = TelemetryStyles.microMono,
            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            fontWeight = FontWeight.SemiBold
        )
        if (trailingChevron) {
            Icon(
                imageVector = Icons.Filled.ChevronRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(18.dp)
            )
        }
    }
}

@Composable
private fun RuleSliderRow(
    label: String,
    valueLabel: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    accent: Color,
    onValueChange: (Float) -> Unit,
    tag: String
) {
    Column {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            StatusPill(text = valueLabel, color = accent)
        }
        Slider(
            value = value.coerceIn(valueRange.start, valueRange.endInclusive),
            onValueChange = onValueChange,
            valueRange = valueRange,
            modifier = Modifier.fillMaxWidth().testTag(tag),
            colors = SliderDefaults.colors(
                thumbColor = accent,
                activeTrackColor = accent,
                inactiveTrackColor = MaterialTheme.colorScheme.surfaceContainerHighest
            )
        )
    }
}

@Composable
private fun GuardToggleRow(
    icon: ImageVector,
    iconTint: Color,
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    tag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            tint = iconTint,
            modifier = Modifier.size(22.dp)
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(2.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(tag),
            colors = SwitchDefaults.colors(
                checkedThumbColor = MaterialTheme.colorScheme.onPrimary,
                checkedTrackColor = iconTint
            )
        )
    }
}

@Composable
private fun SpecLine(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Text(
            text = value,
            style = TelemetryStyles.microMono,
            color = MaterialTheme.colorScheme.onSurface,
            fontWeight = FontWeight.SemiBold
        )
    }
}
