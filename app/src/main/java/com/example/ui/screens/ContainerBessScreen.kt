package com.example.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.FileUpload
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Straighten
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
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
import com.example.data.ContainerClusterSnapshot
import com.example.data.ContainerTelemetryEngine
import com.example.data.CoolingMode
import com.example.data.HardwareLinkUiState
import com.example.data.MarketModel
import com.example.data.ProfileCategory
import com.example.data.ProfitabilitySummary
import com.example.data.ThermalHealth
import com.example.data.VoltGridUiState
import com.example.ui.Formatters
import com.example.ui.components.BleBmsConnectionCard
import com.example.ui.components.ContainerConfigCard
import com.example.ui.components.ContainerThermalCard
import com.example.ui.components.EngineeringDisclaimerCard
import com.example.ui.components.HardwareLinkActions
import com.example.ui.components.MultiRackMetricsCard
import com.example.ui.components.StatusPill
import com.example.ui.components.TerminalCard
import com.example.ui.components.WifiInverterConnectionCard
import com.example.ui.components.thermalColorForTemp
import com.example.ui.theme.TelemetryStyles

private enum class ContainerSection(val label: String) {
    ALL("Overview"),
    RACKS("Racks"),
    THERMAL("Thermal"),
    CONFIG("Config"),
    CONNECT("Connect"),
    CATALOG("Catalog")
}

private enum class ContainerTier(val label: String) {
    ALL("All (10)"),
    CI_CABINET("C&I · ≤ 500 kWh"),
    MID_SCALE("Mid · 0.7–1.5 MWh"),
    UTILITY("Utility · 2–5 MWh")
}

@Composable
fun ContainerBessScreen(
    state: VoltGridUiState,
    hardwareState: HardwareLinkUiState,
    hardwareActions: HardwareLinkActions,
    onSelectContainer: (BessProfile) -> Unit,
    onSelectMarketModel: (MarketModel) -> Unit,
    onOpenInLiveGrid: (BessProfile) -> Unit,
    onExportContainerRfq: (BessProfile) -> Unit,
    onSelectCoolingMode: (CoolingMode) -> Unit,
    onTargetTempChange: (Double) -> Unit,
    onMaxCRateChange: (Double) -> Unit,
    onDerateTempChange: (Double) -> Unit,
    onToggleActiveBalancing: (Boolean) -> Unit,
    onTogglePreCool: (Boolean) -> Unit,
    onToggleFireInterlock: (Boolean) -> Unit,
    onToggleRackIsolation: (Int) -> Unit,
    onRestoreAllRacks: () -> Unit,
    onResetContainerConfig: () -> Unit,
    modifier: Modifier = Modifier
) {
    var selectedSection by rememberSaveable { mutableStateOf(ContainerSection.ALL) }
    var selectedTier by rememberSaveable { mutableStateOf(ContainerTier.ALL) }
    var selectedRackIndex by rememberSaveable { mutableIntStateOf(1) }

    LaunchedEffect(selectedSection) {
        if (selectedSection == ContainerSection.CONNECT) {
            hardwareActions.onRefreshStatus(false)
        }
    }

    // Highlight the active container if one is loaded, otherwise preview the 1 MWh / 500 kW reference skid
    val featuredContainer = remember(state.activeProfile) {
        if (state.activeProfile.category == ProfileCategory.CONTAINER_BESS) {
            state.activeProfile
        } else {
            BessCatalog.containerSizes.firstOrNull { it.id == "c_1000" } ?: BessCatalog.containerSizes.first()
        }
    }
    val isFeaturedActive = state.activeProfile.id == featuredContainer.id

    val clusterSnapshot = remember(
        featuredContainer,
        state.containerConfig,
        state.currentSocPercent,
        state.lastAction,
        state.currentSlotIndex,
        state.solarRegion,
        state.skyCondition
    ) {
        ContainerTelemetryEngine.buildSnapshot(
            container = featuredContainer,
            config = state.containerConfig,
            baseSocPercent = state.currentSocPercent,
            lastAction = state.lastAction,
            slotIndex = state.currentSlotIndex,
            solarRegion = state.solarRegion,
            skyCondition = state.skyCondition
        )
    }
    val clampedRackIndex = selectedRackIndex.coerceIn(1, clusterSnapshot.totalRacks)

    val projections = remember(state.marketModel, state.socFloorPercent, state.spotCurve) {
        BessCatalog.containerSizes.associate { profile ->
            profile.id to ArbitrageEngine.calculateProfitability(
                profile = profile,
                marketModel = state.marketModel,
                socFloorPercent = state.socFloorPercent,
                curve = state.spotCurve
            )
        }
    }

    val filteredContainers = remember(selectedTier) {
        BessCatalog.containerSizes.filter { c ->
            when (selectedTier) {
                ContainerTier.ALL -> true
                ContainerTier.CI_CABINET -> c.capacityKwh <= 500.0
                ContainerTier.MID_SCALE -> c.capacityKwh in 700.0..1500.0
                ContainerTier.UTILITY -> c.capacityKwh >= 2000.0
            }
        }
    }

    val maxCapacityKwh = remember { BessCatalog.containerSizes.maxOf { it.capacityKwh } }
    val eurRon = state.telemetry.eurRonRate.coerceAtLeast(1.0)

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        // Atmospheric Container Substation Hero Banner
        item {
            ContainerHeroBanner(
                activeProfile = state.activeProfile,
                featured = featuredContainer,
                snapshot = clusterSnapshot,
                isFeaturedActive = isFeaturedActive
            )
        }

        // Compact live cluster strip directly visible above the fold
        item {
            ClusterQuickTelemetryStrip(
                snapshot = clusterSnapshot,
                derateTempC = state.containerConfig.derateTempC
            )
        }

        // Section switcher chips
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                ContainerSection.entries.forEach { section ->
                    val selected = section == selectedSection
                    val chipText = if (section == ContainerSection.RACKS) {
                        "${section.label} (${clusterSnapshot.totalRacks})"
                    } else {
                        section.label
                    }
                    Row(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 42.dp)
                            .testTag("container_section_${section.name.lowercase()}")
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
                            .clickable { selectedSection = section }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = chipText,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface,
                            fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                        )
                    }
                }
            }
        }

        // Multi-Rack Metrics & Interactive Rack Diagnostics
        if (selectedSection == ContainerSection.ALL || selectedSection == ContainerSection.RACKS) {
            item {
                MultiRackMetricsCard(
                    snapshot = clusterSnapshot,
                    selectedRackIndex = clampedRackIndex,
                    derateTempC = state.containerConfig.derateTempC,
                    onSelectRack = { selectedRackIndex = it },
                    onToggleRackIsolation = onToggleRackIsolation,
                    onRestoreAllRacks = onRestoreAllRacks
                )
            }
        }

        // Liquid-Cooling Thermal Management Monitoring
        if (selectedSection == ContainerSection.ALL || selectedSection == ContainerSection.THERMAL) {
            item {
                ContainerThermalCard(
                    snapshot = clusterSnapshot,
                    config = state.containerConfig,
                    solarRegion = state.solarRegion,
                    onSelectCoolingMode = onSelectCoolingMode
                )
            }
        }

        // BMS & Thermal Management Configuration Controls
        if (selectedSection == ContainerSection.ALL || selectedSection == ContainerSection.CONFIG) {
            item {
                ContainerConfigCard(
                    snapshot = clusterSnapshot,
                    config = state.containerConfig,
                    onSelectCoolingMode = onSelectCoolingMode,
                    onTargetTempChange = onTargetTempChange,
                    onMaxCRateChange = onMaxCRateChange,
                    onDerateTempChange = onDerateTempChange,
                    onToggleActiveBalancing = onToggleActiveBalancing,
                    onTogglePreCool = onTogglePreCool,
                    onToggleFireInterlock = onToggleFireInterlock,
                    onResetDefaults = onResetContainerConfig
                )
            }
        }

        // Direct Bluetooth LE BMS & Wi-Fi / LAN Modbus TCP Inverter Connections
        if (selectedSection == ContainerSection.CONNECT) {
            item {
                BleBmsConnectionCard(
                    state = hardwareState.ble,
                    actions = hardwareActions
                )
            }
            item {
                WifiInverterConnectionCard(
                    state = hardwareState.wifi,
                    actions = hardwareActions
                )
            }
        }

        // Featured / Active Container Live Economics Summary
        if (selectedSection == ContainerSection.ALL || selectedSection == ContainerSection.CATALOG) {
            item {
                val featuredProf = projections[featuredContainer.id] ?: state.profitability
                FeaturedContainerSummaryCard(
                    container = featuredContainer,
                    profitability = featuredProf,
                    eurRonRate = eurRon,
                    socFloorPercent = state.socFloorPercent,
                    marketModel = state.marketModel,
                    isActiveInDesk = isFeaturedActive,
                    onSelectMarketModel = onSelectMarketModel,
                    onOpenInLiveGrid = { onOpenInLiveGrid(featuredContainer) },
                    onExportRfq = { onExportContainerRfq(featuredContainer) }
                )
            }
        }

        // Capacity Tier Filter Chips + Responsive Catalog Cards
        if (selectedSection == ContainerSection.ALL || selectedSection == ContainerSection.CATALOG) {
            item {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = "Commercial & Utility Catalog",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Tap card to activate",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }

                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        ContainerTier.entries.forEach { tier ->
                            val selected = tier == selectedTier
                            Row(
                                modifier = Modifier
                                    .defaultMinSize(minHeight = 38.dp)
                                    .testTag("container_tier_${tier.name.lowercase()}")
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
                                    .clickable { selectedTier = tier }
                                    .padding(horizontal = 12.dp, vertical = 8.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    text = tier.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }

            item {
                BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                    val twoColumns = maxWidth >= 680.dp
                    if (twoColumns) {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            filteredContainers.chunked(2).forEach { pair ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                                ) {
                                    pair.forEach { container ->
                                        ContainerSizeCard(
                                            container = container,
                                            profitability = projections[container.id] ?: state.profitability,
                                            eurRonRate = eurRon,
                                            capacityFraction = (container.capacityKwh / maxCapacityKwh).toFloat(),
                                            selected = state.activeProfile.id == container.id,
                                            onClick = { onSelectContainer(container) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    if (pair.size == 1) {
                                        Spacer(modifier = Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    } else {
                        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            filteredContainers.forEach { container ->
                                ContainerSizeCard(
                                    container = container,
                                    profitability = projections[container.id] ?: state.profitability,
                                    eurRonRate = eurRon,
                                    capacityFraction = (container.capacityKwh / maxCapacityKwh).toFloat(),
                                    selected = state.activeProfile.id == container.id,
                                    onClick = { onSelectContainer(container) },
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }
                        }
                    }
                }
            }
        }

        item {
            EngineeringDisclaimerCard()
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun ClusterQuickTelemetryStrip(
    snapshot: ContainerClusterSnapshot,
    derateTempC: Double
) {
    val thermal = snapshot.thermal
    val rackTint = when {
        snapshot.onlineRacks == 0 -> MaterialTheme.colorScheme.error
        snapshot.isolatedRacks > 0 -> MaterialTheme.colorScheme.primary
        else -> MaterialTheme.colorScheme.secondary
    }
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        ContainerMetricTile(
            label = "Racks",
            primaryValue = "${snapshot.onlineRacks}/${snapshot.totalRacks}",
            secondaryValue = if (snapshot.balancingRacks > 0) "${snapshot.balancingRacks} bal." else "${snapshot.nominalDcBusV}V DC",
            valueColor = rackTint,
            modifier = Modifier.weight(1f)
        )
        ContainerMetricTile(
            label = "Max Cell",
            primaryValue = "${Formatters.number(thermal.maxCellTempC, 1)}°C",
            secondaryValue = "ΔT ${Formatters.number(thermal.deltaTC, 1)}°C",
            valueColor = thermalColorForTemp(thermal.maxCellTempC, derateTempC),
            modifier = Modifier.weight(1f)
        )
        ContainerMetricTile(
            label = "Eff. Power",
            primaryValue = "${Formatters.number(snapshot.effectivePowerKw, 0)} kW",
            secondaryValue = "${Formatters.number(snapshot.availableEnergyKwh, 0)} kWh",
            valueColor = MaterialTheme.colorScheme.primary,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun ContainerHeroBanner(
    activeProfile: BessProfile,
    featured: BessProfile,
    snapshot: ContainerClusterSnapshot,
    isFeaturedActive: Boolean
) {
    val thermalColor = when (snapshot.thermal.health) {
        ThermalHealth.OPTIMAL -> MaterialTheme.colorScheme.tertiary
        ThermalHealth.WARM -> MaterialTheme.colorScheme.primary
        ThermalHealth.DERATING -> MaterialTheme.colorScheme.error
    }
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(148.dp)
            .clip(MaterialTheme.shapes.medium)
            .border(1.dp, MaterialTheme.colorScheme.outlineVariant, MaterialTheme.shapes.medium)
    ) {
        SampledDrawableImage(
            resId = R.drawable.img_container_bess_1796976836421,
            contentDescription = stringResource(R.string.cd_container_bess_hero),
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
                            Color(0xF20B0F14),
                            Color(0xCC0B0F14),
                            Color(0x450B0F14)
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
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                StatusPill(
                    text = if (isFeaturedActive) "ACTIVE: ${featured.title.uppercase()}" else "PREVIEW: ${featured.title.uppercase()}",
                    color = if (isFeaturedActive) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary,
                    showDot = isFeaturedActive,
                    containerAlpha = 0.24f
                )
                StatusPill(
                    text = "BMS ${snapshot.thermal.health.label}",
                    color = thermalColor,
                    containerAlpha = 0.22f
                )
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    text = "Container Battery Storage",
                    style = MaterialTheme.typography.headlineSmall,
                    color = Color.White
                )
                Text(
                    text = "${snapshot.architectureLabel} · ${snapshot.container.shortSpec}" +
                        if (!isFeaturedActive) " · Desk: ${activeProfile.title}" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = Color(0xFFCBD5E1),
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}

@Composable
private fun FeaturedContainerSummaryCard(
    container: BessProfile,
    profitability: ProfitabilitySummary,
    eurRonRate: Double,
    socFloorPercent: Double,
    marketModel: MarketModel,
    isActiveInDesk: Boolean,
    onSelectMarketModel: (MarketModel) -> Unit,
    onOpenInLiveGrid: () -> Unit,
    onExportRfq: () -> Unit
) {
    val eurCapex = container.capexRon / eurRonRate
    val ronPerKwh = container.capexRon / container.capacityKwh.coerceAtLeast(1.0)

    TerminalCard(
        accentTopColor = MaterialTheme.colorScheme.primary,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = container.shortSpec,
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    StatusPill(
                        text = if (isActiveInDesk) "ACTIVE" else "PREVIEW",
                        color = if (isActiveInDesk) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.primary
                    )
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = "${container.voltageLabel} · ${Formatters.number(ronPerKwh, 0)} RON/kWh turnkey est.",
                    style = TelemetryStyles.microMono,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Quick Market Model Toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            MarketModel.entries.forEach { model ->
                val selected = marketModel == model
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 36.dp)
                        .testTag("container_model_${model.name.lowercase()}")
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
                        .clickable { onSelectMarketModel(model) }
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Text(
                        text = model.title,
                        style = MaterialTheme.typography.labelMedium,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        // 2x2 Key Financial Tiles
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ContainerMetricTile(
                label = "Estimated Capex",
                primaryValue = Formatters.ron(container.capexRon, 0),
                secondaryValue = "~${Formatters.number(eurCapex, 0)} EUR",
                valueColor = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            ContainerMetricTile(
                label = "Net Annual (335d)",
                primaryValue = "${Formatters.ron(profitability.annualNetReturnRon, 0, signed = true)}/yr",
                secondaryValue = "${Formatters.ron(profitability.dailyNetTotalRon, 0, signed = true)}/day",
                valueColor = MaterialTheme.colorScheme.secondary,
                modifier = Modifier.weight(1f)
            )
        }
        Spacer(modifier = Modifier.height(8.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            ContainerMetricTile(
                label = "Yield / Payback",
                primaryValue = "${Formatters.number(profitability.annualYieldPercent, 1)}% / yr",
                secondaryValue = "~${Formatters.number(profitability.paybackYears, 1)} yrs simple ROI",
                valueColor = MaterialTheme.colorScheme.primary,
                modifier = Modifier.weight(1f)
            )
            ContainerMetricTile(
                label = "vs. Passive ANRE",
                primaryValue = "${Formatters.ron(profitability.upliftVsPassiveRon, 0, signed = true)}/yr",
                secondaryValue = "${Formatters.number(profitability.tradeableKwh, 0)} kWh above ${socFloorPercent.toInt()}%",
                valueColor = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.weight(1f)
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(modifier = Modifier.height(8.dp))

        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Memory,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = "${container.controllerLabel} · ${Formatters.number(container.maxQuarterHourKwh, 1)} kWh / 15-min slot",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Straighten,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(15.dp)
            )
            Text(
                text = "${container.footprintLabel} · ${container.chemistry}",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            OutlinedButton(
                onClick = onOpenInLiveGrid,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 46.dp)
                    .testTag("container_open_live_grid_button"),
                shape = MaterialTheme.shapes.small,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Icon(Icons.Filled.Bolt, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = if (isActiveInDesk) "View Live Grid" else "Use in Live Grid",
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1
                )
            }
            Button(
                onClick = onExportRfq,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 46.dp)
                    .testTag("container_export_rfq_button"),
                shape = MaterialTheme.shapes.small,
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(Icons.Outlined.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(5.dp))
                Text(
                    text = "Export RFQ",
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1
                )
            }
        }
    }
}

@Composable
private fun ContainerMetricTile(
    label: String,
    primaryValue: String,
    secondaryValue: String,
    valueColor: Color,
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
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = primaryValue,
            style = TelemetryStyles.tableValue,
            color = valueColor,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
        Text(
            text = secondaryValue,
            style = TelemetryStyles.microMono,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

@Composable
private fun ContainerSizeCard(
    container: BessProfile,
    profitability: ProfitabilitySummary,
    eurRonRate: Double,
    capacityFraction: Float,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val isMv = container.pcsKw >= 500.0
    val ronPerKwh = container.capexRon / container.capacityKwh.coerceAtLeast(1.0)
    val eurCapex = container.capexRon / eurRonRate

    TerminalCard(
        modifier = modifier
            .testTag("container_tab_card_${container.id}")
            .clickable(onClick = onClick),
        containerColor = if (selected) {
            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.42f)
        } else {
            MaterialTheme.colorScheme.surface
        },
        borderColor = if (selected) {
            MaterialTheme.colorScheme.primary
        } else {
            MaterialTheme.colorScheme.outlineVariant
        },
        contentPadding = PaddingValues(13.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Column(modifier = Modifier.weight(1f).padding(end = 8.dp)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = container.shortSpec,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1
                    )
                    if (selected) {
                        Icon(
                            imageVector = Icons.Filled.CheckCircle,
                            contentDescription = "Active container",
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(16.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.height(2.dp))
                Text(
                    text = container.footprintLabel,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            StatusPill(
                text = if (isMv) "20 kV MV" else "400V LV",
                color = if (isMv) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.secondary
            )
        }

        Spacer(modifier = Modifier.height(8.dp))

        // Capacity proportion gauge vs 5.02 MWh flagship
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(4.dp)
                .clip(RoundedCornerShape(2.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(capacityFraction.coerceIn(0.05f, 1f))
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(2.dp))
                    .background(if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.tertiary)
            )
        }

        Spacer(modifier = Modifier.height(9.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom
        ) {
            Column {
                Text(
                    text = Formatters.ron(container.capexRon, 0),
                    style = TelemetryStyles.tableValue,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "~${Formatters.number(eurCapex, 0)} € · ${Formatters.number(ronPerKwh, 0)} RON/kWh",
                    style = TelemetryStyles.microMono,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = "${Formatters.ron(profitability.annualNetReturnRon, 0, signed = true)}/yr",
                    style = TelemetryStyles.tableValue,
                    color = MaterialTheme.colorScheme.secondary
                )
                Text(
                    text = "${Formatters.number(profitability.annualYieldPercent, 1)}% · ~${Formatters.number(profitability.paybackYears, 1)} yrs",
                    style = TelemetryStyles.microMono,
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
