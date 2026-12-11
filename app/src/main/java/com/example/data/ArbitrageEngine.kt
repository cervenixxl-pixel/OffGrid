package com.example.data

import java.util.Locale
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.roundToInt
import kotlin.math.sin

object ArbitrageEngine {

    const val NEGATIVE_PRICE_GUARD_RON = 0.05
    const val REFERENCE_EUR_RON = 5.3484
    const val REFERENCE_USD_RON = 5.0268
    private const val REFERENCE_GROSS_SPREAD = 2.113
    private const val OPERATING_DAYS_PER_YEAR = 335.0

    fun slotLabel(index: Int): String {
        val normalized = ((index % 96) + 96) % 96
        val hour = normalized / 4
        val minute = (normalized % 4) * 15
        return String.format(Locale.US, "%02d:%02d", hour, minute)
    }

    /**
     * Calibrated 96 x 15-minute OPCOM Romania Day-Ahead (PZU) reference snapshot
     * matching the documented intraday anchor slots (min 0.890 / max 3.003 RON/kWh,
     * slot 10:00 = 1.476 RON/kWh). Replaced seamlessly whenever the live Energy-Charts
     * feed responds.
     */
    fun buildReferenceSpotCurve(eurRonRate: Double = REFERENCE_EUR_RON): List<SpotSlot> {
        val anchors: List<Pair<Int, Double>> = listOf(
            0 to 1.678,   // 00:00
            2 to 1.430,   // 00:30
            4 to 1.639,   // 01:00
            6 to 1.356,   // 01:30
            8 to 1.377,   // 02:00
            10 to 1.209,  // 02:30
            12 to 1.093,  // 03:00
            14 to 1.023,  // 03:30
            18 to 0.962,  // 04:30
            21 to 0.995,  // 05:15
            24 to 1.188,  // 06:00
            26 to 1.306,  // 06:30
            28 to 1.705,  // 07:00
            30 to 2.515,  // 07:30 morning ramp
            32 to 1.999,  // 08:00
            34 to 1.608,  // 08:30
            36 to 1.573,  // 09:00
            38 to 1.462,  // 09:30
            40 to 1.476,  // 10:00 live anchor
            44 to 1.190,  // 11:00
            48 to 0.985,  // 12:00
            52 to 0.912,  // 13:00
            54 to 0.890,  // 13:30 solar trough min
            58 to 0.935,  // 14:30
            62 to 1.088,  // 15:30
            66 to 1.465,  // 16:30
            70 to 2.040,  // 17:30
            74 to 2.685,  // 18:30
            77 to 3.003,  // 19:15 evening peak max
            80 to 2.740,  // 20:00
            84 to 2.180,  // 21:00
            88 to 1.825,  // 22:00
            92 to 1.590,  // 23:00
            95 to 1.495   // 23:45
        )

        return List(96) { idx ->
            val ronKwh = interpolateAnchor(idx, anchors)
            val eurMwh = (ronKwh / eurRonRate) * 1000.0
            val hour = idx / 4.0
            val solarBell = exp(-((hour - 13.0) * (hour - 13.0)) / 16.0)
            val renShare = if (idx == 40) 37.2 else (20.4 + solarBell * 29.8)
            SpotSlot(
                index = idx,
                timeLabel = slotLabel(idx),
                priceEurMwh = (eurMwh * 10.0).roundToInt() / 10.0,
                priceRonKwh = (ronKwh * 1000.0).roundToInt() / 1000.0,
                renewableSharePercent = (renShare * 10.0).roundToInt() / 10.0
            )
        }
    }

    private fun interpolateAnchor(idx: Int, anchors: List<Pair<Int, Double>>): Double {
        if (idx <= anchors.first().first) return anchors.first().second
        if (idx >= anchors.last().first) return anchors.last().second
        for (i in 0 until anchors.lastIndex) {
            val (x0, y0) = anchors[i]
            val (x1, y1) = anchors[i + 1]
            if (idx in x0..x1) {
                val t = (idx - x0).toDouble() / (x1 - x0).toDouble()
                return y0 + (y1 - y0) * t
            }
        }
        return anchors.last().second
    }

    fun buildReferenceEquities(): List<EquityQuote> = listOf(
        EquityQuote(
            ticker = "H2O.RO",
            companyName = "Hidroelectrica SA",
            sector = "Hydro Generation",
            exchange = "BVB",
            currency = "RON",
            lastPrice = 195.00,
            changePercent = 0.21,
            intradayPrices = listOf(194.2, 194.5, 194.4, 194.7, 194.6, 194.9, 195.1, 194.8, 195.0, 195.2, 194.9, 195.0),
            holdingShares = 0,
            avgEntryPrice = 0.0,
            feedState = FeedSourceState.REFERENCE
        ),
        EquityQuote(
            ticker = "SNP.RO",
            companyName = "OMV Petrom SA",
            sector = "Integrated Energy",
            exchange = "BVB",
            currency = "RON",
            lastPrice = 1.3390,
            changePercent = 0.53,
            intradayPrices = listOf(1.329, 1.331, 1.330, 1.333, 1.334, 1.332, 1.335, 1.337, 1.336, 1.338, 1.3375, 1.339),
            holdingShares = 2800,
            avgEntryPrice = 1.339,
            feedState = FeedSourceState.REFERENCE
        ),
        EquityQuote(
            ticker = "SNG.RO",
            companyName = "Romgaz SA",
            sector = "Gas & Power",
            exchange = "BVB",
            currency = "RON",
            lastPrice = 18.48,
            changePercent = 0.22,
            intradayPrices = listOf(18.40, 18.42, 18.44, 18.41, 18.43, 18.45, 18.44, 18.46, 18.47, 18.46, 18.47, 18.48),
            holdingShares = 0,
            avgEntryPrice = 0.0,
            feedState = FeedSourceState.REFERENCE
        ),
        EquityQuote(
            ticker = "TEL.RO",
            companyName = "Transelectrica SA",
            sector = "TSO Grid Operator",
            exchange = "BVB",
            currency = "RON",
            lastPrice = 102.60,
            changePercent = 1.18,
            intradayPrices = listOf(101.1, 101.4, 101.3, 101.6, 101.9, 101.8, 102.1, 102.0, 102.3, 102.5, 102.4, 102.6),
            holdingShares = 36,
            avgEntryPrice = 102.6,
            feedState = FeedSourceState.REFERENCE
        ),
        EquityQuote(
            ticker = "ENPH",
            companyName = "Enphase Energy",
            sector = "Solar Inverters & BESS",
            exchange = "NGM",
            currency = "USD",
            lastPrice = 19.70,
            changePercent = -4.74,
            intradayPrices = listOf(20.68, 20.52, 20.45, 20.30, 20.18, 20.22, 20.04, 19.95, 19.88, 19.82, 19.76, 19.70),
            holdingShares = 37,
            avgEntryPrice = 19.7,
            feedState = FeedSourceState.REFERENCE
        ),
        EquityQuote(
            ticker = "TSLA",
            companyName = "Tesla Inc.",
            sector = "Megapack & Storage",
            exchange = "NMS",
            currency = "USD",
            lastPrice = 347.87,
            changePercent = -0.33,
            intradayPrices = listOf(349.1, 349.4, 348.9, 348.5, 348.8, 348.2, 348.0, 348.4, 347.9, 348.1, 347.7, 347.87),
            holdingShares = 0,
            avgEntryPrice = 0.0,
            feedState = FeedSourceState.REFERENCE
        )
    )

    fun buildInitialLedger(profile: BessProfile = BessCatalog.singleHouseProfile): List<LedgerEntry> {
        val instrument = "RO PZU (${formatKwhCompact(profile.capacityKwh)} BESS)"
        val rawSells = listOf(
            Triple("09:30", 1.462, Pair("0.7 kWh (2.8 kW)", 0.9)),
            Triple("09:00", 1.573, Pair("1.3 kWh (5.0 kW)", 1.7)),
            Triple("08:30", 1.608, Pair("1.3 kWh (5.0 kW)", 1.8)),
            Triple("08:00", 1.999, Pair("1.3 kWh (5.0 kW)", 2.2)),
            Triple("07:30", 2.515, Pair("1.3 kWh (5.0 kW)", 2.9)),
            Triple("07:00", 1.705, Pair("1.3 kWh (5.0 kW)", 1.9)),
            Triple("06:30", 1.306, Pair("1.3 kWh (5.0 kW)", 1.4)),
            Triple("06:00", 1.188, Pair("1.3 kWh (5.0 kW)", 1.2)),
            Triple("03:30", 1.023, Pair("1.3 kWh (5.0 kW)", 1.0)),
            Triple("03:00", 1.093, Pair("1.3 kWh (5.0 kW)", 1.1)),
            Triple("02:30", 1.209, Pair("1.3 kWh (5.0 kW)", 1.3)),
            Triple("02:00", 1.377, Pair("1.3 kWh (5.0 kW)", 1.5)),
            Triple("01:30", 1.356, Pair("1.3 kWh (5.0 kW)", 1.4)),
            Triple("01:00", 1.639, Pair("1.3 kWh (5.0 kW)", 1.8)),
            Triple("00:30", 1.430, Pair("1.3 kWh (5.0 kW)", 1.5)),
            Triple("00:00", 1.678, Pair("1.3 kWh (5.0 kW)", 1.8))
        )
        var id = 100L
        val entries = rawSells.map { (slot, price, qtyNet) ->
            LedgerEntry(
                id = id--,
                slotLabel = slot,
                side = TradeAction.SELL,
                instrumentType = InstrumentType.PZU_GRID,
                instrumentTitle = instrument,
                rationale = String.format(Locale.US, "Peak spot %.3f RON/kWh ≥ sell trigger 1.02", price),
                quantityLabel = qtyNet.first,
                priceLabel = String.format(Locale.US, "%.3f RON/kWh", price),
                netRon = qtyNet.second
            )
        }.toMutableList()

        entries += listOf(
            LedgerEntry(
                id = id--,
                slotLabel = "00:00",
                side = TradeAction.BUY,
                instrumentType = InstrumentType.EQUITY,
                instrumentTitle = "SNP.RO",
                rationale = "Momentum breakout +0.53% — opening tracked energy position.",
                quantityLabel = "2800 sh",
                priceLabel = "1.339 RON",
                netRon = -3749.2
            ),
            LedgerEntry(
                id = id--,
                slotLabel = "00:00",
                side = TradeAction.BUY,
                instrumentType = InstrumentType.EQUITY,
                instrumentTitle = "TEL.RO",
                rationale = "Momentum breakout +1.18% — opening tracked energy position.",
                quantityLabel = "36 sh",
                priceLabel = "102.6 RON",
                netRon = -3693.6
            ),
            LedgerEntry(
                id = id,
                slotLabel = "00:00",
                side = TradeAction.BUY,
                instrumentType = InstrumentType.EQUITY,
                instrumentTitle = "ENPH",
                rationale = "Dip -4.74% below previous close — mean-reversion entry.",
                quantityLabel = "37 sh",
                priceLabel = "19.7 USD",
                netRon = -3664.5
            )
        )
        return entries
    }

    fun buildSolarForecast(
        region: SolarRegion,
        sky: SkyCondition,
        profile: BessProfile,
        baseBuyTriggerRon: Double
    ): SolarForecastSummary {
        val arrayKwp = when (profile.id) {
            BessCatalog.singleHouseProfile.id -> 10.0
            BessCatalog.apartment30Profile.id -> 65.0
            else -> (profile.capacityKwh * 0.28).roundToInt().toDouble().coerceAtLeast(30.0)
        }
        val performanceRatio = 0.82
        val dayLength = (region.sunsetHour - region.sunriseHour).coerceAtLeast(1.0)

        val slots = List(96) { idx ->
            val hour = idx / 4.0
            val ghi = if (hour in region.sunriseHour..region.sunsetHour) {
                val phase = (hour - region.sunriseHour) / dayLength
                val clearBell = sin(phase * PI).let { it * it * 0.35 + it * 0.65 }
                val cloudWave = when (sky) {
                    SkyCondition.CLEAR -> 1.0 - region.cloudRipple * 0.22 * (1.0 - sin(hour * 1.15))
                    SkyCondition.PARTLY_CLOUDY -> 0.78 + 0.22 * sin(hour * 2.1 + if (region == SolarRegion.CONSTANTA) 0.9 else 0.0)
                    SkyCondition.OVERCAST -> 0.86 + 0.14 * sin(hour * 1.4)
                    SkyCondition.STORM -> 0.58 + 0.24 * sin(hour * 3.1 + if (region == SolarRegion.CONSTANTA) 1.2 else 0.3)
                }
                (region.peakIrradianceWm2 * sky.transmittance * clearBell * cloudWave).coerceAtLeast(0.0)
            } else {
                0.0
            }
            val pvKw = (arrayKwp * (ghi / 1000.0) * performanceRatio)
            val pvKwh = pvKw * 0.25
            SolarForecastSlot(
                slotIndex = idx,
                irradianceWm2 = ghi.roundToInt().toDouble(),
                pvPowerKw = (pvKw * 10.0).roundToInt() / 10.0,
                pvQuarterHourKwh = (pvKwh * 100.0).roundToInt() / 100.0
            )
        }

        val dailyYield = slots.sumOf { it.pvQuarterHourKwh }
        val peakGhi = slots.maxOfOrNull { it.irradianceWm2 } ?: 0.0
        val thresholdGhi = peakGhi * 0.55
        val strongSlots = slots.filter { it.irradianceWm2 >= thresholdGhi && it.irradianceWm2 > 120.0 }
        val windowLabel = if (strongSlots.isNotEmpty()) {
            "${slotLabel(strongSlots.first().slotIndex)}–${slotLabel(strongSlots.last().slotIndex)}"
        } else {
            "Low Irradiance"
        }

        val coverageRatio = (dailyYield / profile.capacityKwh.coerceAtLeast(1.0)).coerceIn(0.0, 1.0)
        // Lower morning grid auto-buy limit on bright days to preserve BESS headroom for free PV
        val triggerReduction = (coverageRatio * 0.24).coerceIn(0.0, 0.24)
        val adjustedBuy = ((baseBuyTriggerRon - triggerReduction).coerceAtLeast(0.05) * 100.0).roundToInt() / 100.0
        val offsetKwh = (dailyYield * 0.72).coerceAtMost(profile.capacityKwh * 0.80)

        val note = when (sky) {
            SkyCondition.CLEAR -> String.format(
                Locale.US,
                "Strong %s sun (%.0f kWh PV) — AM grid buy lowered to ≤ %.2f RON/kWh to reserve headroom for %s PV.",
                region.label,
                dailyYield,
                adjustedBuy,
                windowLabel
            )
            SkyCondition.PARTLY_CLOUDY -> String.format(
                Locale.US,
                "Mixed %s sky (%.0f kWh PV) — trimming AM grid buy to ≤ %.2f RON/kWh; blending PV & spot dips.",
                region.label,
                dailyYield,
                adjustedBuy
            )
            SkyCondition.OVERCAST -> String.format(
                Locale.US,
                "Heavy %s cloud cover (%.0f kWh PV) — solar headroom minimized; protecting grid reserve.",
                region.label,
                dailyYield
            )
            SkyCondition.STORM -> String.format(
                Locale.US,
                "Severe %s storm alert (%.0f kWh PV) — prioritizing 80%% Emergency Backup grid reserve.",
                region.label,
                dailyYield
            )
        }

        return SolarForecastSummary(
            region = region,
            sky = sky,
            pvArrayKwp = arrayKwp,
            peakIrradianceWm2 = peakGhi,
            dailyYieldKwh = (dailyYield * 10.0).roundToInt() / 10.0,
            peakWindowLabel = windowLabel,
            gridChargeOffsetKwh = (offsetKwh * 10.0).roundToInt() / 10.0,
            adjustedBuyTriggerRon = adjustedBuy,
            scheduleNote = note,
            slots = slots
        )
    }

    fun computeOptimalTrajectory(
        curve: List<SpotSlot>,
        buyTriggerRon: Double,
        sellTriggerRon: Double,
        socFloorPercent: Double,
        negativePriceGuard: Boolean,
        solarForecast: SolarForecastSummary? = null,
        solarSmartCharge: Boolean = false
    ): List<OptimalTrajectoryPoint> {
        if (curve.isEmpty()) return emptyList()
        val sortedPrices = curve.map { it.priceRonKwh }.sorted()
        val adaptiveLow = sortedPrices[(sortedPrices.size * 0.24).toInt().coerceIn(0, sortedPrices.lastIndex)]
        val adaptiveHigh = sortedPrices[(sortedPrices.size * 0.72).toInt().coerceIn(0, sortedPrices.lastIndex)]
        val effectiveBuy = maxOf(buyTriggerRon, adaptiveLow)
        val effectiveSell = maxOf(sellTriggerRon, adaptiveHigh)
        val hasStrongSolar = solarSmartCharge && solarForecast != null && solarForecast.peakIrradianceWm2 >= 360.0
        val morningBuyLimit = if (solarSmartCharge && solarForecast != null) {
            solarForecast.adjustedBuyTriggerRon
        } else {
            buyTriggerRon
        }

        var soc = 58.0.coerceAtLeast(socFloorPercent + 10.0)
        return curve.map { slot ->
            val p = slot.priceRonKwh
            val solarSlot = solarForecast?.slots?.getOrNull(slot.index)
            val ghi = solarSlot?.irradianceWm2 ?: 0.0
            val action = when {
                negativePriceGuard && p <= NEGATIVE_PRICE_GUARD_RON && soc < 96.0 -> {
                    soc = (soc + 6.5).coerceAtMost(96.0)
                    TradeAction.BUY
                }
                solarSmartCharge && ghi >= 300.0 && soc < 96.0 && p < effectiveSell -> {
                    val pvStep = ((ghi / 950.0) * 5.8).coerceIn(2.0, 6.2)
                    soc = (soc + pvStep).coerceAtMost(96.0)
                    TradeAction.BUY
                }
                hasStrongSolar && slot.index in 16..38 && p > morningBuyLimit -> {
                    // Hold morning headroom instead of buying grid before solar peak
                    TradeAction.HOLD
                }
                (p <= morningBuyLimit || (!hasStrongSolar && p <= effectiveBuy)) && soc < 94.0 -> {
                    val step = if (p <= morningBuyLimit) 5.2 else 3.8
                    soc = (soc + step).coerceAtMost(94.0)
                    TradeAction.BUY
                }
                (p >= sellTriggerRon && p >= effectiveSell) && soc > socFloorPercent + 2.0 -> {
                    val step = if (p >= effectiveSell * 1.18) 6.2 else 4.2
                    soc = (soc - step).coerceAtLeast(socFloorPercent)
                    TradeAction.SELL
                }
                else -> TradeAction.HOLD
            }
            OptimalTrajectoryPoint(
                slotIndex = slot.index,
                socPercent = soc.roundToInt().toDouble(),
                action = action
            )
        }
    }

    fun calculateProfitability(
        profile: BessProfile,
        marketModel: MarketModel,
        socFloorPercent: Double,
        curve: List<SpotSlot>
    ): ProfitabilitySummary {
        val minP = curve.minOfOrNull { it.priceRonKwh } ?: 0.890
        val maxP = curve.maxOfOrNull { it.priceRonKwh } ?: 3.003
        val grossSpread = (maxP - minP).coerceAtLeast(0.05)

        val tradeableKwh = profile.tradeableKwh(socFloorPercent)
        val baseTradeable = profile.tradeableKwh(15.0).coerceAtLeast(1.0)
        val floorScale = (tradeableKwh / baseTradeable).coerceIn(0.25, 1.20)
        val spreadScale = (grossSpread / REFERENCE_GROSS_SPREAD).coerceIn(0.20, 2.50)

        // Net spread after 10% round-trip loss, grid tariffs/fees & LiFePO4 degradation
        val netSpread = (grossSpread * 0.7726 - profile.degradationRonPerKwh).coerceAtLeast(0.05)

        val dailyArbitrage = if (profile.id == BessCatalog.singleHouseProfile.id) {
            19.65 * spreadScale * floorScale
        } else {
            val cycledKwh = (tradeableKwh * profile.dailyArbitrageCycles).coerceAtMost(profile.pcsKw * 5.2)
            cycledKwh * netSpread * 0.62
        }

        val dailyPeakShaving = profile.dailyPeakShavingBaseRon * (0.45 + 0.55 * floorScale)
        val grossDailyBeforeVpp = dailyArbitrage + dailyPeakShaving

        val dailyVppUplift = if (marketModel == MarketModel.YELLOWGRID_VPP) {
            if (profile.id == BessCatalog.singleHouseProfile.id) {
                8.57 * spreadScale * floorScale
            } else {
                grossDailyBeforeVpp * marketModel.flexUpliftRate
            }
        } else {
            0.0
        }

        val dailyAggregatorFee = if (marketModel == MarketModel.YELLOWGRID_VPP) {
            if (profile.id == BessCatalog.singleHouseProfile.id) {
                -2.82 * spreadScale * floorScale
            } else {
                -(dailyArbitrage + dailyVppUplift) * marketModel.aggregatorFeeRate
            }
        } else {
            0.0
        }

        val dailyDegradation = if (profile.id == BessCatalog.singleHouseProfile.id) {
            -3.13 * floorScale
        } else {
            val cycledKwh = (tradeableKwh * profile.dailyArbitrageCycles).coerceAtMost(profile.pcsKw * 5.2)
            -(cycledKwh * profile.degradationRonPerKwh * 0.45)
        }

        val dailyNet = dailyArbitrage + dailyPeakShaving + dailyVppUplift + dailyAggregatorFee + dailyDegradation
        val annualNet = dailyNet * OPERATING_DAYS_PER_YEAR
        val monthlyNet = annualNet / 12.0
        val yieldPct = if (profile.capexRon > 0.0) (annualNet / profile.capexRon) * 100.0 else 0.0
        val paybackYears = if (annualNet > 100.0) (profile.capexRon / annualNet).coerceAtMost(99.0) else 99.0
        val passiveAnnual = profile.passiveProsumerAnnualRon * floorScale
        val uplift = annualNet - passiveAnnual

        return ProfitabilitySummary(
            tradeableKwh = tradeableKwh,
            grossSpreadRonKwh = grossSpread,
            netSpreadRonKwh = netSpread,
            dailyArbitrageMarginRon = dailyArbitrage,
            dailyPeakShavingRon = dailyPeakShaving,
            dailyVppUpliftRon = dailyVppUplift,
            dailyAggregatorFeeRon = dailyAggregatorFee,
            dailyDegradationRon = dailyDegradation,
            dailyNetTotalRon = dailyNet,
            annualNetReturnRon = annualNet,
            monthlyNetReturnRon = monthlyNet,
            annualYieldPercent = yieldPct,
            paybackYears = paybackYears,
            passiveProsumerAnnualRon = passiveAnnual,
            upliftVsPassiveRon = uplift
        )
    }

    data class StepOutcome(
        val nextSlotIndex: Int,
        val nextSocPercent: Double,
        val action: TradeAction,
        val decisionText: String,
        val gridDeltaRon: Double,
        val newEntry: LedgerEntry?,
        val frequencyHz: Double,
        val voltageV: Int,
        val balanceStatus: String
    )

    fun evaluateQuarterHourStep(
        state: VoltGridUiState,
        slotIndex: Int,
        nextEntryId: Long,
        manualOverride: TradeAction? = null
    ): StepOutcome {
        val normalizedSlot = ((slotIndex % 96) + 96) % 96
        val slot = state.spotCurve.getOrElse(normalizedSlot) { state.currentSlot }
        val price = slot.priceRonKwh
        val profile = state.activeProfile
        val floor = state.socFloorPercent
        val maxQuarterKwh = profile.maxQuarterHourKwh
        val capacity = profile.capacityKwh

        val chosenAction: TradeAction
        val rationale: String

        val solarSlot = state.solarForecast.slots.getOrNull(normalizedSlot)
        val effectiveBuyTrigger = if (state.solarSmartChargeEnabled && normalizedSlot < 44) {
            state.solarForecast.adjustedBuyTriggerRon
        } else {
            state.buyTriggerRon
        }
        var isSolarFreeCharge = false

        if (manualOverride != null) {
            if (manualOverride == TradeAction.SELL &&
                state.negativePriceGuardEnabled &&
                price <= NEGATIVE_PRICE_GUARD_RON
            ) {
                chosenAction = TradeAction.BUY
                rationale = String.format(
                    Locale.US,
                    "YellowBox negative-price guard blocked export at %.3f RON/kWh — charging BESS.",
                    price
                )
            } else {
                chosenAction = manualOverride
                rationale = when (manualOverride) {
                    TradeAction.BUY -> String.format(Locale.US, "Manual grid buy override at %.3f RON/kWh.", price)
                    TradeAction.SELL -> String.format(Locale.US, "Manual grid export override at %.3f RON/kWh.", price)
                    TradeAction.HOLD -> String.format(Locale.US, "Manual HOLD override — preserving %.1f%% SoC.", state.currentSocPercent)
                }
            }
        } else if (!state.agentEnabled) {
            chosenAction = TradeAction.HOLD
            rationale = String.format(
                Locale.US,
                "Agent paused at %s (%.3f RON/kWh) — manual override controls only.",
                slot.timeLabel,
                price
            )
        } else if (state.negativePriceGuardEnabled && price <= NEGATIVE_PRICE_GUARD_RON) {
            chosenAction = TradeAction.BUY
            rationale = String.format(
                Locale.US,
                "Negative-price guard triggered (%.3f ≤ 0.05 RON/kWh) — forced charge.",
                price
            )
        } else if (state.solarSmartChargeEnabled &&
            solarSlot != null &&
            solarSlot.irradianceWm2 >= 300.0 &&
            state.currentSocPercent < 96.0 &&
            price < state.sellTriggerRon
        ) {
            chosenAction = TradeAction.BUY
            isSolarFreeCharge = true
            rationale = String.format(
                Locale.US,
                "%s PV charge (%.0f W/m² · %.1f kW) — storing zero-cost solar.",
                state.solarRegion.label,
                solarSlot.irradianceWm2,
                solarSlot.pvPowerKw
            )
        } else if (price <= effectiveBuyTrigger && state.currentSocPercent < 98.0) {
            chosenAction = TradeAction.BUY
            rationale = String.format(
                Locale.US,
                "Low spot %.3f RON/kWh ≤ buy trigger %.2f",
                price,
                effectiveBuyTrigger
            )
        } else if (price >= state.sellTriggerRon && state.currentSocPercent > floor + 0.05) {
            chosenAction = TradeAction.SELL
            rationale = String.format(
                Locale.US,
                "Peak spot %.3f RON/kWh ≥ sell trigger %.2f",
                price,
                state.sellTriggerRon
            )
        } else {
            chosenAction = TradeAction.HOLD
            rationale = if (price >= state.sellTriggerRon && state.currentSocPercent <= floor + 0.05) {
                String.format(
                    Locale.US,
                    "Reserve floor %.0f%% reached at %.3f RON/kWh — holding backup energy.",
                    floor,
                    price
                )
            } else {
                String.format(
                    Locale.US,
                    "Neutral band (%.2f–%.2f RON/kWh) — preserving SoC.",
                    effectiveBuyTrigger,
                    state.sellTriggerRon
                )
            }
        }

        var nextSoc = state.currentSocPercent
        var deltaRon = 0.0
        var ledgerEntry: LedgerEntry? = null
        var finalAction = chosenAction
        var finalDecision = rationale

        val currentKwh = capacity * (state.currentSocPercent / 100.0)
        val floorKwh = capacity * (floor / 100.0)
        val ceilingKwh = capacity * 0.98

        when (chosenAction) {
            TradeAction.BUY -> {
                val maxCharge = if (isSolarFreeCharge && solarSlot != null) {
                    minOf(maxQuarterKwh, solarSlot.pvQuarterHourKwh)
                } else {
                    maxQuarterKwh
                }
                val deliverable = (ceilingKwh - currentKwh).coerceIn(0.0, maxCharge)
                if (deliverable >= 0.05) {
                    nextSoc = ((currentKwh + deliverable) / capacity * 100.0).coerceIn(floor, 100.0)
                    val powerKw = deliverable * 4.0
                    deltaRon = if (isSolarFreeCharge) 0.0 else -(deliverable * price)
                    ledgerEntry = LedgerEntry(
                        id = nextEntryId,
                        slotLabel = slot.timeLabel,
                        side = TradeAction.BUY,
                        instrumentType = InstrumentType.PZU_GRID,
                        instrumentTitle = if (isSolarFreeCharge) {
                            "PV Solar (${state.solarRegion.label})"
                        } else {
                            "RO PZU (${formatKwhCompact(capacity)} BESS)"
                        },
                        rationale = rationale,
                        quantityLabel = String.format(Locale.US, "%.1f kWh (%.1f kW)", deliverable, powerKw),
                        priceLabel = if (isSolarFreeCharge) "0.000 RON/kWh (PV)" else String.format(Locale.US, "%.3f RON/kWh", price),
                        netRon = (deltaRon * 10.0).roundToInt() / 10.0
                    )
                } else {
                    finalAction = TradeAction.HOLD
                    finalDecision = "Battery near full (98% SoC ceiling) — holding charge."
                }
            }
            TradeAction.SELL -> {
                val exportable = (currentKwh - floorKwh).coerceIn(0.0, maxQuarterKwh)
                if (exportable >= 0.05) {
                    nextSoc = ((currentKwh - exportable) / capacity * 100.0).coerceIn(floor, 100.0)
                    val powerKw = exportable * 4.0
                    val netUnit = price * profile.roundTripEfficiency - profile.degradationRonPerKwh
                    deltaRon = exportable * netUnit
                    ledgerEntry = LedgerEntry(
                        id = nextEntryId,
                        slotLabel = slot.timeLabel,
                        side = TradeAction.SELL,
                        instrumentType = InstrumentType.PZU_GRID,
                        instrumentTitle = "RO PZU (${formatKwhCompact(capacity)} BESS)",
                        rationale = rationale,
                        quantityLabel = String.format(Locale.US, "%.1f kWh (%.1f kW)", exportable, powerKw),
                        priceLabel = String.format(Locale.US, "%.3f RON/kWh", price),
                        netRon = (deltaRon * 10.0).roundToInt() / 10.0
                    )
                } else {
                    finalAction = TradeAction.HOLD
                    finalDecision = String.format(
                        Locale.US,
                        "Backup reserve floor %.0f%% (%.1f kWh) active — export blocked.",
                        floor,
                        floorKwh
                    )
                }
            }
            TradeAction.HOLD -> Unit
        }

        // Deterministic grid frequency/voltage telemetry shift linked to spot tightness
        val spreadRatio = ((price - state.minSpotRon) / state.grossSpreadRon.coerceAtLeast(0.1)).coerceIn(0.0, 1.0)
        val freq = (50.025 - spreadRatio * 0.075).let { (it * 1000.0).roundToInt() / 1000.0 }
        val voltage = (403 - (spreadRatio * 5.0).roundToInt()).coerceIn(396, 406)
        val balance = when {
            price <= NEGATIVE_PRICE_GUARD_RON -> "Surplus · Negative Price Alert"
            slot.renewableSharePercent >= 46.0 -> "High Renewable Injection"
            spreadRatio >= 0.80 -> "Tight Evening Peak"
            else -> "Normal Grid Balance"
        }

        return StepOutcome(
            nextSlotIndex = normalizedSlot,
            nextSocPercent = (nextSoc * 10.0).roundToInt() / 10.0,
            action = finalAction,
            decisionText = finalDecision,
            gridDeltaRon = deltaRon,
            newEntry = ledgerEntry,
            frequencyHz = freq,
            voltageV = voltage,
            balanceStatus = balance
        )
    }

    data class CashFlowPoint(
        val year: Int,
        val annualActiveRon: Double,
        val cumulativeActiveRon: Double,
        val cumulativePassiveRon: Double,
        val retentionPercent: Double
    )

    data class TenYearProjection(
        val points: List<CashFlowPoint>,
        val breakEvenYear: Double?,
        val year10NetRon: Double,
        val year10RoiPercent: Double,
        val annualFadeRate: Double = 0.018
    )

    fun computeTenYearCashFlow(
        profile: BessProfile,
        profitability: ProfitabilitySummary,
        annualFadeRate: Double = 0.018
    ): TenYearProjection {
        val capex = profile.capexRon.coerceAtLeast(1.0)
        val points = mutableListOf(
            CashFlowPoint(
                year = 0,
                annualActiveRon = -capex,
                cumulativeActiveRon = -capex,
                cumulativePassiveRon = -capex,
                retentionPercent = 100.0
            )
        )
        var cumActive = -capex
        var cumPassive = -capex
        var breakEven: Double? = null

        for (year in 1..10) {
            val retention = Math.pow(1.0 - annualFadeRate, (year - 1).toDouble())
            val prevActive = cumActive
            val annualActive = profitability.annualNetReturnRon * retention
            val annualPassive = profitability.passiveProsumerAnnualRon * retention
            cumActive += annualActive
            cumPassive += annualPassive

            if (breakEven == null && prevActive < 0.0 && cumActive >= 0.0 && annualActive > 0.0) {
                val fraction = -prevActive / annualActive
                breakEven = (year - 1) + fraction.coerceIn(0.0, 1.0)
            }

            points.add(
                CashFlowPoint(
                    year = year,
                    annualActiveRon = annualActive,
                    cumulativeActiveRon = cumActive,
                    cumulativePassiveRon = cumPassive,
                    retentionPercent = retention * 100.0
                )
            )
        }

        val roiPct = (cumActive / capex) * 100.0
        return TenYearProjection(
            points = points,
            breakEvenYear = breakEven,
            year10NetRon = cumActive,
            year10RoiPercent = roiPct,
            annualFadeRate = annualFadeRate
        )
    }

    fun formatKwhCompact(kwh: Double): String {
        return if (abs(kwh - kwh.roundToInt()) < 0.01) {
            if (kwh >= 1000.0) {
                val formatted = String.format(Locale.US, "%,.0f", kwh)
                "$formatted kWh"
            } else {
                "${kwh.roundToInt()} kWh"
            }
        } else {
            String.format(Locale.US, "%.2f kWh", kwh)
        }
    }

    fun buildRfqDocument(state: VoltGridUiState): String {
        val p = state.activeProfile
        val prof = state.profitability
        val t = state.telemetry
        return buildString {
            appendLine("============================================")
            appendLine("VOLTGRID RO · TECHNICAL SPEC & RFQ SUMMARY")
            appendLine("============================================")
            appendLine("System Profile : ${p.title} (${p.shortSpec})")
            appendLine("Category       : ${p.category.label}")
            appendLine("Chemistry      : ${p.chemistry}")
            appendLine("Nameplate Cap. : ${formatKwhCompact(p.capacityKwh)}")
            appendLine("Tradeable Cap. : ${String.format(Locale.US, "%.1f kWh", prof.tradeableKwh)} (above ${state.socFloorPercent.toInt()}% reserve floor)")
            appendLine("Inverter / PCS : ${String.format(Locale.US, "%.0f kW", p.pcsKw)} (${p.voltageLabel})")
            appendLine("VPP Interface  : ${p.controllerLabel}")
            appendLine("Footprint      : ${p.footprintLabel}")
            appendLine("Est. Capex     : ${String.format(Locale.US, "%,.0f RON", p.capexRon)} (~${String.format(Locale.US, "%,.0f EUR", p.capexRon / t.eurRonRate)})")
            appendLine()
            appendLine("MARKET & DISPATCH CONFIGURATION")
            appendLine("--------------------------------------------")
            appendLine("Market Model   : ${state.marketModel.title}")
            appendLine("FX Rate        : EUR/RON ${String.format(Locale.US, "%.4f", t.eurRonRate)}")
            appendLine("PZU 24h Range  : ${String.format(Locale.US, "%.3f – %.3f RON/kWh", state.minSpotRon, state.maxSpotRon)}")
            appendLine("Gross Spread   : ${String.format(Locale.US, "%.3f RON/kWh", prof.grossSpreadRonKwh)}")
            appendLine("Auto-Buy Limit : ≤ ${String.format(Locale.US, "%.2f RON/kWh", state.buyTriggerRon)}")
            appendLine("Auto-Sell Limit: ≥ ${String.format(Locale.US, "%.2f RON/kWh", state.sellTriggerRon)}")
            appendLine("Neg-Price Guard: ${if (state.negativePriceGuardEnabled) "Enabled (≤ 0.05 RON/kWh)" else "Disabled"}")
            appendLine("Round-Trip Eff.: ${(p.roundTripEfficiency * 100).toInt()}%")
            appendLine()
            appendLine("PROJECTED PROFITABILITY (335 CYCLING DAYS)")
            appendLine("--------------------------------------------")
            appendLine("Net Spread     : ${String.format(Locale.US, "%.3f RON/kWh", prof.netSpreadRonKwh)}")
            appendLine("Daily Arbitrage: ${formatSignedRon(prof.dailyArbitrageMarginRon)}/day")
            appendLine("Peak Shaving   : ${formatSignedRon(prof.dailyPeakShavingRon)}/day")
            appendLine("VPP Flex Uplift: ${formatSignedRon(prof.dailyVppUpliftRon)}/day")
            appendLine("Aggregator Fee : ${formatSignedRon(prof.dailyAggregatorFeeRon)}/day")
            appendLine("Degradation    : ${formatSignedRon(prof.dailyDegradationRon)}/day")
            appendLine("Net Daily Total: ${formatSignedRon(prof.dailyNetTotalRon)}/day")
            appendLine("Net Annual Est.: ${formatSignedRonWhole(prof.annualNetReturnRon)}/yr (~${String.format(Locale.US, "%,.0f RON/mo", prof.monthlyNetReturnRon)})")
            appendLine("Est. Yield/ROI : ${String.format(Locale.US, "%.1f%% / yr (~%.1f yrs)", prof.annualYieldPercent, prof.paybackYears)}")
            appendLine("vs ANRE Passive: ${formatSignedRonWhole(prof.upliftVsPassiveRon)}/yr uplift (vs ${String.format(Locale.US, "%,.0f RON/yr", prof.passiveProsumerAnnualRon)})")
            appendLine()
            appendLine("NOTE: Preliminary BESS sizing & Romania cost estimator.")
            appendLine("Verify final DC fusing, 15-min interval demand, and ANRE")
            appendLine("connection compliance with a certified electrical engineer.")
        }
    }

    private fun formatSignedRon(value: Double): String {
        val sign = if (value >= 0.0) "+" else "-"
        return String.format(Locale.US, "%s%.2f RON", sign, abs(value))
    }

    private fun formatSignedRonWhole(value: Double): String {
        val sign = if (value >= 0.0) "+" else "-"
        return String.format(Locale.US, "%s%,.0f RON", sign, abs(value))
    }
}
