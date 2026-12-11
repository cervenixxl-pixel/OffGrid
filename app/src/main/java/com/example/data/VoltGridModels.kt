package com.example.data

import androidx.compose.runtime.Immutable

enum class AppDestination(
    val route: String,
    val label: String,
    val accessibilityLabel: String = label
) {
    LIVE_GRID("live_grid", "Grid", "Live Grid and PZU"),
    CONTAINERS("containers", "Containers", "Container Battery Storage"),
    OPENBOT("openbot", "OpenBot", "OpenBot AI Agents"),
    AGENT_RULES("agent_rules", "Rules", "Agent Rules"),
    MARKETS("stock_market", "Markets", "Energy Stock Market"),
    PROFIT_LEDGER("profit_ledger", "Profit", "Profit and Ledger")
}

enum class ProfileCategory(val label: String) {
    APARTMENT_30("30-Apartment Building"),
    SINGLE_HOUSE("Single House (50 kWh)"),
    CONTAINER_BESS("Container BESS (10 Sizes)")
}

@Immutable
data class BessProfile(
    val id: String,
    val category: ProfileCategory,
    val title: String,
    val shortSpec: String,
    val capacityKwh: Double,
    val pcsKw: Double,
    val capexRon: Double,
    val controllerLabel: String,
    val voltageLabel: String,
    val footprintLabel: String,
    val chemistry: String = "LiFePO₄ (6,000+ cycles @ 90% DoD)",
    val roundTripEfficiency: Double = 0.90,
    val degradationRonPerKwh: Double = 0.11,
    val dailyPeakShavingBaseRon: Double,
    val dailyArbitrageCycles: Double = 0.92,
    val passiveProsumerAnnualRon: Double
) {
    val maxQuarterHourKwh: Double get() = pcsKw * 0.25
    fun tradeableKwh(socFloorPercent: Double): Double =
        (capacityKwh * (0.95 - socFloorPercent / 100.0)).coerceAtLeast(1.0)

    fun reserveKwh(socFloorPercent: Double): Double =
        capacityKwh * (socFloorPercent / 100.0)
}

enum class MarketModel(
    val title: String,
    val subtitle: String,
    val flexUpliftRate: Double,
    val aggregatorFeeRate: Double
) {
    YELLOWGRID_VPP(
        title = "YellowGrid RO VPP",
        subtitle = "PZU + Balancing (+18% flex · 10% fee)",
        flexUpliftRate = 0.18,
        aggregatorFeeRate = 0.10
    ),
    SELF_DISPATCH_PZU(
        title = "Self-Dispatch PZU",
        subtitle = "Direct day-ahead arbitrage (0% fee)",
        flexUpliftRate = 0.0,
        aggregatorFeeRate = 0.0
    )
}

enum class StrategyPreset(
    val label: String,
    val buyTriggerRon: Double,
    val sellTriggerRon: Double,
    val socFloorPercent: Double
) {
    SAFE("Safe", 0.58, 1.32, 30.0),
    BALANCED("Balanced", 0.78, 1.02, 15.0),
    AGGRESSIVE("Aggressive", 0.96, 1.12, 10.0)
}

enum class TradeAction(val label: String) {
    BUY("BUY"),
    HOLD("HOLD"),
    SELL("SELL")
}

enum class InstrumentType {
    PZU_GRID,
    EQUITY
}

enum class FeedSourceState(val badgeLabel: String) {
    LIVE("Live"),
    REFERENCE("Ref"),
    LOADING("Sync")
}

@Immutable
data class SpotSlot(
    val index: Int, // 0..95
    val timeLabel: String, // "00:00" .. "23:45"
    val priceEurMwh: Double,
    val priceRonKwh: Double,
    val renewableSharePercent: Double
)

@Immutable
data class OptimalTrajectoryPoint(
    val slotIndex: Int,
    val socPercent: Double,
    val action: TradeAction
)

@Immutable
data class EquityQuote(
    val ticker: String,
    val companyName: String,
    val sector: String,
    val exchange: String,
    val currency: String, // "RON" or "USD"
    val lastPrice: Double,
    val changePercent: Double,
    val intradayPrices: List<Double>,
    val holdingShares: Int,
    val avgEntryPrice: Double,
    val feedState: FeedSourceState
) {
    val isFlat: Boolean get() = holdingShares <= 0
    fun positionValueRon(usdRonRate: Double): Double {
        val fx = if (currency == "USD") usdRonRate else 1.0
        return holdingShares * lastPrice * fx
    }

    fun unrealizedPnlRon(usdRonRate: Double): Double {
        if (holdingShares <= 0) return 0.0
        val fx = if (currency == "USD") usdRonRate else 1.0
        return holdingShares * (lastPrice - avgEntryPrice) * fx
    }
}

@Immutable
data class LedgerEntry(
    val id: Long,
    val slotLabel: String,
    val side: TradeAction,
    val instrumentType: InstrumentType,
    val instrumentTitle: String,
    val rationale: String,
    val quantityLabel: String,
    val priceLabel: String,
    val netRon: Double
)

@Immutable
data class ProfitabilitySummary(
    val tradeableKwh: Double,
    val grossSpreadRonKwh: Double,
    val netSpreadRonKwh: Double,
    val dailyArbitrageMarginRon: Double,
    val dailyPeakShavingRon: Double,
    val dailyVppUpliftRon: Double,
    val dailyAggregatorFeeRon: Double,
    val dailyDegradationRon: Double,
    val dailyNetTotalRon: Double,
    val annualNetReturnRon: Double,
    val monthlyNetReturnRon: Double,
    val annualYieldPercent: Double,
    val paybackYears: Double,
    val passiveProsumerAnnualRon: Double,
    val upliftVsPassiveRon: Double
)

@Immutable
data class GridTelemetry(
    val frequencyHz: Double = 49.970,
    val voltageV: Int = 401,
    val renewablePercent: Double = 37.2,
    val balanceStatus: String = "Normal Grid Balance",
    val eurRonRate: Double = 5.3484,
    val usdRonRate: Double = 5.0268,
    val pzuFeedState: FeedSourceState = FeedSourceState.REFERENCE,
    val fxFeedState: FeedSourceState = FeedSourceState.REFERENCE,
    val equityFeedState: FeedSourceState = FeedSourceState.REFERENCE,
    val lastUpdatedLabel: String = "Reference OPCOM snapshot",
    val isRefreshing: Boolean = false
)

enum class SolarRegion(
    val label: String,
    val coordinatesLabel: String,
    val peakIrradianceWm2: Double,
    val sunriseHour: Double,
    val sunsetHour: Double,
    val cloudRipple: Double
) {
    BUCHAREST(
        label = "Bucharest",
        coordinatesLabel = "44.43°N · Muntenia",
        peakIrradianceWm2 = 860.0,
        sunriseHour = 6.2,
        sunsetHour = 19.6,
        cloudRipple = 0.09
    ),
    CONSTANTA(
        label = "Constanța",
        coordinatesLabel = "44.16°N · Dobrogea",
        peakIrradianceWm2 = 945.0,
        sunriseHour = 5.9,
        sunsetHour = 19.4,
        cloudRipple = 0.05
    )
}

enum class SkyCondition(
    val label: String,
    val shortLabel: String,
    val transmittance: Double
) {
    CLEAR("Clear Sky", "Clear", 1.0),
    PARTLY_CLOUDY("Partly Cloudy", "Mixed", 0.66),
    OVERCAST("Overcast", "Overcast", 0.28),
    STORM("Severe Storm", "Storm", 0.11);

    val triggersWeatherWarning: Boolean
        get() = this == OVERCAST || this == STORM
}

enum class WeatherAlertSeverity(val badgeLabel: String) {
    NONE("CLEAR"),
    HEAVY_CLOUD("CODE YELLOW · CLOUD"),
    SEVERE_STORM("CODE ORANGE · STORM")
}

@Immutable
data class WeatherAdvisory(
    val region: SolarRegion,
    val severity: WeatherAlertSeverity,
    val headline: String,
    val detail: String,
    val windGustKmh: Int,
    val cloudCoverPercent: Int,
    val pvDropPercent: Int
)

@Immutable
data class SavedStrategySnapshot(
    val preset: StrategyPreset?,
    val buyTriggerRon: Double,
    val sellTriggerRon: Double,
    val socFloorPercent: Double,
    val solarSmartChargeEnabled: Boolean
)

@Immutable
data class SolarForecastSlot(
    val slotIndex: Int,
    val irradianceWm2: Double,
    val pvPowerKw: Double,
    val pvQuarterHourKwh: Double
)

@Immutable
data class SolarForecastSummary(
    val region: SolarRegion = SolarRegion.BUCHAREST,
    val sky: SkyCondition = SkyCondition.CLEAR,
    val pvArrayKwp: Double = 10.0,
    val peakIrradianceWm2: Double = 860.0,
    val dailyYieldKwh: Double = 58.0,
    val peakWindowLabel: String = "10:30–15:30",
    val gridChargeOffsetKwh: Double = 34.0,
    val adjustedBuyTriggerRon: Double = 0.60,
    val scheduleNote: String = "Clear sky forecast — deferring morning grid charge to absorb midday PV.",
    val slots: List<SolarForecastSlot> = emptyList()
)

@Immutable
data class GridAlertEvent(
    val id: Int,
    val title: String,
    val message: String,
    val isEmergency: Boolean
)

@Immutable
data class VoltGridUiState(
    val selectedTab: AppDestination = AppDestination.LIVE_GRID,
    val activeProfile: BessProfile = BessCatalog.singleHouseProfile,
    val marketModel: MarketModel = MarketModel.YELLOWGRID_VPP,
    val strategyPreset: StrategyPreset? = StrategyPreset.BALANCED,
    val agentEnabled: Boolean = false, // "Paused — manual override controls only"
    val tickRunning: Boolean = false,
    val buyTriggerRon: Double = 0.78,
    val sellTriggerRon: Double = 1.02,
    val socFloorPercent: Double = 15.0,
    val negativePriceGuardEnabled: Boolean = true,
    val autoTradeEquitiesEnabled: Boolean = true,
    val notifyNegativePzuEnabled: Boolean = false,
    val notifyEmergencyFreqEnabled: Boolean = false,
    val notificationPermissionDenied: Boolean = false,
    val pendingAlert: GridAlertEvent? = null,
    val currentSlotIndex: Int = 40, // 10:00
    val selectedChartSlotIndex: Int? = null,
    val currentSocPercent: Double = 15.1,
    val lastAction: TradeAction = TradeAction.HOLD,
    val latestDecisionText: String = "Neutral band (0.78–1.02 RON/kWh) — preserving SoC.",
    val gridSessionPnlRon: Double = 25.39,
    val realizedEquityPnlRon: Double = 0.0,
    val spotCurve: List<SpotSlot> = emptyList(),
    val optimalTrajectory: List<OptimalTrajectoryPoint> = emptyList(),
    val solarRegion: SolarRegion = SolarRegion.BUCHAREST,
    val skyCondition: SkyCondition = SkyCondition.CLEAR,
    val solarSmartChargeEnabled: Boolean = true,
    val solarForecast: SolarForecastSummary = SolarForecastSummary(),
    val autoBackupOnWeatherEnabled: Boolean = true,
    val emergencyBackupActive: Boolean = false,
    val weatherAlertDismissed: Boolean = false,
    val savedStrategyBeforeBackup: SavedStrategySnapshot? = null,
    val equities: List<EquityQuote> = emptyList(),
    val ledger: List<LedgerEntry> = emptyList(),
    val telemetry: GridTelemetry = GridTelemetry(),
    val profitability: ProfitabilitySummary = ProfitabilitySummary(
        tradeableKwh = 49.2,
        grossSpreadRonKwh = 2.113,
        netSpreadRonKwh = 1.523,
        dailyArbitrageMarginRon = 19.65,
        dailyPeakShavingRon = 10.23,
        dailyVppUpliftRon = 8.57,
        dailyAggregatorFeeRon = -2.82,
        dailyDegradationRon = -3.13,
        dailyNetTotalRon = 32.5,
        annualNetReturnRon = 10888.0,
        monthlyNetReturnRon = 907.0,
        annualYieldPercent = 14.0,
        paybackYears = 7.2,
        passiveProsumerAnnualRon = 3399.0,
        upliftVsPassiveRon = 7489.0
    ),
    val containerConfig: ContainerStorageConfig = ContainerStorageConfig(),
    val showContainerPickerSheet: Boolean = false,
    val showExportRfqSheet: Boolean = false,
    val statusBannerMessage: String? = null
) {
    val currentSlot: SpotSlot
        get() = spotCurve.getOrElse(currentSlotIndex) {
            SpotSlot(40, "10:00", 275.9, 1.476, 37.2)
        }

    val currentEnergyKwh: Double
        get() = activeProfile.capacityKwh * (currentSocPercent / 100.0)

    val buyCount: Int get() = ledger.count { it.side == TradeAction.BUY }
    val sellCount: Int get() = ledger.count { it.side == TradeAction.SELL }
    val totalExecutions: Int get() = ledger.size

    val minSpotRon: Double get() = spotCurve.minOfOrNull { it.priceRonKwh } ?: 0.890
    val maxSpotRon: Double get() = spotCurve.maxOfOrNull { it.priceRonKwh } ?: 3.003
    val grossSpreadRon: Double get() = (maxSpotRon - minSpotRon).coerceAtLeast(0.0)

    val activeWeatherAdvisory: WeatherAdvisory?
        get() = when (skyCondition) {
            SkyCondition.CLEAR, SkyCondition.PARTLY_CLOUDY -> null
            SkyCondition.OVERCAST -> WeatherAdvisory(
                region = solarRegion,
                severity = WeatherAlertSeverity.HEAVY_CLOUD,
                headline = when (solarRegion) {
                    SolarRegion.BUCHAREST -> "Bucharest · Heavy Cloud Cover"
                    SolarRegion.CONSTANTA -> "Constanța · Dense Coastal Overcast"
                },
                detail = "Sim forecast shows dense cloud ceiling cutting PV output ~72% across ${solarRegion.coordinatesLabel}.",
                windGustKmh = if (solarRegion == SolarRegion.CONSTANTA) 38 else 29,
                cloudCoverPercent = 90,
                pvDropPercent = 72
            )
            SkyCondition.STORM -> WeatherAdvisory(
                region = solarRegion,
                severity = WeatherAlertSeverity.SEVERE_STORM,
                headline = when (solarRegion) {
                    SolarRegion.BUCHAREST -> "Bucharest · Severe Storm Warning"
                    SolarRegion.CONSTANTA -> "Constanța · Black Sea Gale & Storm"
                },
                detail = "Sim severe convective storm alert with grid outage risk across ${solarRegion.coordinatesLabel} (PV output down ~89%).",
                windGustKmh = if (solarRegion == SolarRegion.CONSTANTA) 88 else 76,
                cloudCoverPercent = 98,
                pvDropPercent = 89
            )
        }
}

object BessCatalog {
    val apartment30Profile = BessProfile(
        id = "apt_30_400",
        category = ProfileCategory.APARTMENT_30,
        title = "30-Apt Microgrid",
        shortSpec = "400 kWh / 80 kW PCS",
        capacityKwh = 400.0,
        pcsKw = 80.0,
        capexRon = 435_000.0,
        controllerLabel = "YellowBox RS485/Modbus · 2× 40 kW Solis / Deye C&I",
        voltageLabel = "400V 3-Phase",
        footprintLabel = "2.4 m × 1.3 m (Indoor/IP55 Cabinets)",
        dailyPeakShavingBaseRon = 68.5,
        dailyArbitrageCycles = 1.08,
        passiveProsumerAnnualRon = 22_120.0
    )

    val singleHouseProfile = BessProfile(
        id = "house_61_5",
        category = ProfileCategory.SINGLE_HOUSE,
        title = "Single House",
        shortSpec = "61.44 kWh / 5 kW Solis",
        capacityKwh = 61.44,
        pcsKw = 5.0,
        capexRon = 78_000.0,
        controllerLabel = "YellowBox RS485/Modbus · Solis / Deye / Livoltek",
        voltageLabel = "401V / 230V",
        footprintLabel = "1.2 m × 0.45 m (4× 15.36 kWh LV Rack)",
        dailyPeakShavingBaseRon = 10.23,
        dailyArbitrageCycles = 0.2622,
        passiveProsumerAnnualRon = 3_399.0
    )

    val containerSizes: List<BessProfile> = listOf(
        makeContainer("c_215", 215.0, 100.0, 248_000.0, "1.3 × 1.3 m IP55 C&I Cabinet"),
        makeContainer("c_372", 372.0, 185.0, 405_000.0, "1.6 × 1.4 m Liquid-Cooled Rack"),
        makeContainer("c_500", 500.0, 250.0, 520_000.0, "10ft ISO Container"),
        makeContainer("c_744", 744.0, 370.0, 745_000.0, "2× Liquid-Cooled C&I Blocks"),
        makeContainer("c_1000", 1_000.0, 500.0, 960_000.0, "10ft HC Liquid-Cooled Skid"),
        makeContainer("c_1500", 1_500.0, 750.0, 1_395_000.0, "20ft ISO Container"),
        makeContainer("c_2000", 2_000.0, 1_000.0, 1_810_000.0, "20ft ISO Container + MV Skid"),
        makeContainer("c_2500", 2_500.0, 1_250.0, 2_210_000.0, "20ft HC Liquid-Cooled BESS"),
        makeContainer("c_3727", 3_727.0, 1_860.0, 3_190_000.0, "20ft HC Utility Block (1500V DC)"),
        makeContainer("c_5015", 5_015.0, 2_500.0, 4_180_000.0, "20ft HC 5 MWh Utility Container")
    )

    private fun makeContainer(
        id: String,
        kwh: Double,
        kw: Double,
        capexRon: Double,
        footprint: String
    ): BessProfile {
        val labelKwh = if (kwh >= 1000.0) {
            val mwh = kwh / 1000.0
            if (mwh % 1.0 == 0.0) "${mwh.toInt()} MWh" else String.format(java.util.Locale.US, "%.2f MWh", mwh)
        } else {
            "${kwh.toInt()} kWh"
        }
        val labelKw = if (kw >= 1000.0) {
            val mw = kw / 1000.0
            if (mw % 1.0 == 0.0) "${mw.toInt()} MW" else String.format(java.util.Locale.US, "%.2f MW", mw)
        } else {
            "${kw.toInt()} kW"
        }
        return BessProfile(
            id = id,
            category = ProfileCategory.CONTAINER_BESS,
            title = "Container $labelKwh",
            shortSpec = "$labelKwh / $labelKw PCS",
            capacityKwh = kwh,
            pcsKw = kw,
            capexRon = capexRon,
            controllerLabel = "YellowBox EMS · Modbus TCP / IEC-104 SCADA",
            voltageLabel = if (kw >= 500.0) "20 kV MV / 690V AC" else "400V 3-Phase",
            footprintLabel = footprint,
            dailyPeakShavingBaseRon = (kw * 1.15),
            dailyArbitrageCycles = 1.18,
            passiveProsumerAnnualRon = kwh * 52.0
        )
    }
}
