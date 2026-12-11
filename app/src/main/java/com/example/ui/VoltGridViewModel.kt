package com.example.ui

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.AlertPreferencesRepository
import com.example.data.AppDestination
import com.example.data.ArbitrageEngine
import com.example.data.BessCatalog
import com.example.data.BessProfile
import com.example.data.ContainerStorageConfig
import com.example.data.CoolingMode
import com.example.data.EquityQuote
import com.example.data.FeedSourceState
import com.example.data.GridAlertEvent
import com.example.data.GridAlertNotifier
import com.example.data.GridTelemetry
import com.example.data.InstrumentType
import com.example.data.LedgerEntry
import com.example.data.LiveMarketRepository
import com.example.data.MarketModel
import com.example.data.SavedStrategySnapshot
import com.example.data.SkyCondition
import com.example.data.SolarRegion
import com.example.data.StrategyPreset
import com.example.data.TradeAction
import com.example.data.VoltGridConfigDoc
import com.example.data.VoltGridUiState
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.Locale
import kotlin.math.roundToInt

class VoltGridViewModel(
    application: Application
) : AndroidViewModel(application) {

    private val repository = LiveMarketRepository()
    private val alertPrefsRepository = AlertPreferencesRepository(application.applicationContext)

    private var nextEntryId = 500L
    private var nextAlertId = 1000
    private var lastAlertKey: String? = null
    private var tickJob: Job? = null

    private val _uiState = MutableStateFlow(createDefaultState())
    val uiState: StateFlow<VoltGridUiState> = _uiState.asStateFlow()

    init {
        viewModelScope.launch {
            delay(300L)
            refreshLiveFeed(silentIfOffline = true)
            alertPrefsRepository.preferencesFlow.collect { prefs ->
                _uiState.update { current ->
                    current.copy(
                        notifyNegativePzuEnabled = prefs.notifyNegativePzu,
                        notifyEmergencyFreqEnabled = prefs.notifyEmergencyFreq
                    )
                }
            }
        }
    }

    private fun createDefaultState(): VoltGridUiState {
        val profile = BessCatalog.singleHouseProfile
        val marketModel = MarketModel.YELLOWGRID_VPP
        val preset = StrategyPreset.BALANCED
        val curve = ArbitrageEngine.buildReferenceSpotCurve(ArbitrageEngine.REFERENCE_EUR_RON)
        val defaultRegion = SolarRegion.BUCHAREST
        val defaultSky = SkyCondition.CLEAR
        val solarForecast = ArbitrageEngine.buildSolarForecast(
            region = defaultRegion,
            sky = defaultSky,
            profile = profile,
            baseBuyTriggerRon = preset.buyTriggerRon
        )
        val trajectory = ArbitrageEngine.computeOptimalTrajectory(
            curve = curve,
            buyTriggerRon = preset.buyTriggerRon,
            sellTriggerRon = preset.sellTriggerRon,
            socFloorPercent = preset.socFloorPercent,
            negativePriceGuard = true,
            solarForecast = solarForecast,
            solarSmartCharge = true
        )
        val profitability = ArbitrageEngine.calculateProfitability(
            profile = profile,
            marketModel = marketModel,
            socFloorPercent = preset.socFloorPercent,
            curve = curve
        )
        return VoltGridUiState(
            selectedTab = AppDestination.LIVE_GRID,
            activeProfile = profile,
            marketModel = marketModel,
            strategyPreset = preset,
            agentEnabled = false,
            tickRunning = false,
            buyTriggerRon = preset.buyTriggerRon,
            sellTriggerRon = preset.sellTriggerRon,
            socFloorPercent = preset.socFloorPercent,
            negativePriceGuardEnabled = true,
            autoTradeEquitiesEnabled = true,
            currentSlotIndex = 40, // 10:00
            selectedChartSlotIndex = null,
            currentSocPercent = 15.1,
            lastAction = TradeAction.HOLD,
            latestDecisionText = "Neutral band (0.78–1.02 RON/kWh) — preserving SoC.",
            gridSessionPnlRon = 25.39,
            realizedEquityPnlRon = 0.0,
            spotCurve = curve,
            optimalTrajectory = trajectory,
            solarRegion = defaultRegion,
            skyCondition = defaultSky,
            solarSmartChargeEnabled = true,
            solarForecast = solarForecast,
            equities = ArbitrageEngine.buildReferenceEquities(),
            ledger = ArbitrageEngine.buildInitialLedger(profile),
            telemetry = GridTelemetry(),
            profitability = profitability
        )
    }

    fun selectTab(destination: AppDestination) {
        _uiState.update { it.copy(selectedTab = destination) }
    }

    fun selectProfile(profile: BessProfile) {
        _uiState.update { current ->
            val clampedSoc = current.currentSocPercent.coerceIn(current.socFloorPercent, 98.0)
            val solar = ArbitrageEngine.buildSolarForecast(
                region = current.solarRegion,
                sky = current.skyCondition,
                profile = profile,
                baseBuyTriggerRon = current.buyTriggerRon
            )
            val trajectory = ArbitrageEngine.computeOptimalTrajectory(
                curve = current.spotCurve,
                buyTriggerRon = current.buyTriggerRon,
                sellTriggerRon = current.sellTriggerRon,
                socFloorPercent = current.socFloorPercent,
                negativePriceGuard = current.negativePriceGuardEnabled,
                solarForecast = solar,
                solarSmartCharge = current.solarSmartChargeEnabled
            )
            val profitability = ArbitrageEngine.calculateProfitability(
                profile = profile,
                marketModel = current.marketModel,
                socFloorPercent = current.socFloorPercent,
                curve = current.spotCurve
            )
            current.copy(
                activeProfile = profile,
                currentSocPercent = clampedSoc,
                solarForecast = solar,
                optimalTrajectory = trajectory,
                profitability = profitability,
                containerConfig = current.containerConfig.copy(isolatedRackIds = emptySet()),
                showContainerPickerSheet = false,
                latestDecisionText = "Switched profile to ${profile.title} (${profile.shortSpec})."
            )
        }
    }

    fun selectSolarRegion(region: SolarRegion) {
        _uiState.update { current ->
            val withRegion = current.copy(
                solarRegion = region,
                weatherAlertDismissed = if (current.skyCondition.triggersWeatherWarning && region != current.solarRegion) {
                    false
                } else {
                    current.weatherAlertDismissed
                }
            )
            reconcileWeatherBackup(withRegion, triggerReasonChanged = region != current.solarRegion)
        }
    }

    fun selectSkyCondition(sky: SkyCondition) {
        _uiState.update { current ->
            val withSky = current.copy(
                skyCondition = sky,
                weatherAlertDismissed = false
            )
            reconcileWeatherBackup(withSky, triggerReasonChanged = sky != current.skyCondition)
        }
    }

    fun setAutoBackupOnWeather(enabled: Boolean) {
        _uiState.update { current ->
            val updated = current.copy(autoBackupOnWeatherEnabled = enabled)
            if (enabled && updated.skyCondition.triggersWeatherWarning && !updated.emergencyBackupActive) {
                applyEmergencyBackupState(updated.copy(weatherAlertDismissed = false))
            } else {
                updated.copy(
                    statusBannerMessage = if (enabled) {
                        "Auto Emergency Backup enabled for Bucharest & Constanța storms/overcast."
                    } else {
                        "Auto Emergency Backup paused — weather warnings remain visible."
                    }
                )
            }
        }
    }

    fun engageEmergencyBackup() {
        _uiState.update { current ->
            if (current.emergencyBackupActive) current
            else applyEmergencyBackupState(current)
        }
    }

    fun exitEmergencyBackup() {
        _uiState.update { current ->
            if (!current.emergencyBackupActive) current
            else restoreSavedStrategyState(
                current = current,
                banner = "Exited Emergency Backup Mode — previous BESS strategy restored."
            )
        }
    }

    fun dismissWeatherBanner() {
        _uiState.update { it.copy(weatherAlertDismissed = true) }
    }

    private fun reconcileWeatherBackup(
        current: VoltGridUiState,
        triggerReasonChanged: Boolean
    ): VoltGridUiState {
        val region = current.solarRegion
        val sky = current.skyCondition
        if (sky.triggersWeatherWarning && current.autoBackupOnWeatherEnabled && !current.emergencyBackupActive) {
            return applyEmergencyBackupState(current)
        }
        if (!sky.triggersWeatherWarning && current.emergencyBackupActive) {
            return restoreSavedStrategyState(
                current = current,
                banner = "Weather cleared in ${region.label} — restored previous BESS strategy."
            )
        }
        val solar = ArbitrageEngine.buildSolarForecast(
            region = region,
            sky = sky,
            profile = current.activeProfile,
            baseBuyTriggerRon = current.buyTriggerRon
        )
        val trajectory = ArbitrageEngine.computeOptimalTrajectory(
            curve = current.spotCurve,
            buyTriggerRon = current.buyTriggerRon,
            sellTriggerRon = current.sellTriggerRon,
            socFloorPercent = current.socFloorPercent,
            negativePriceGuard = current.negativePriceGuardEnabled,
            solarForecast = solar,
            solarSmartCharge = current.solarSmartChargeEnabled
        )
        val updatedDecision = if (current.emergencyBackupActive && sky.triggersWeatherWarning) {
            "Emergency Backup active (${region.label} · ${sky.label}) — holding 80% SoC outage reserve."
        } else if (current.solarSmartChargeEnabled) {
            solar.scheduleNote
        } else {
            "Forecast updated: ${region.label} · ${sky.label} (${Formatters.number(solar.dailyYieldKwh, 0)} kWh/d)."
        }
        return current.copy(
            solarForecast = solar,
            optimalTrajectory = trajectory,
            latestDecisionText = updatedDecision,
            statusBannerMessage = if (triggerReasonChanged && sky.triggersWeatherWarning && current.emergencyBackupActive) {
                "${region.label} (${sky.label}) — Emergency Backup remains active at 80% SoC reserve."
            } else {
                current.statusBannerMessage
            }
        )
    }

    private fun applyEmergencyBackupState(current: VoltGridUiState): VoltGridUiState {
        val snapshot = current.savedStrategyBeforeBackup ?: SavedStrategySnapshot(
            preset = current.strategyPreset,
            buyTriggerRon = current.buyTriggerRon,
            sellTriggerRon = current.sellTriggerRon,
            socFloorPercent = current.socFloorPercent,
            solarSmartChargeEnabled = current.solarSmartChargeEnabled
        )
        val backupBuy = 1.45
        val backupSell = 4.50
        val backupFloor = 80.0
        val solar = ArbitrageEngine.buildSolarForecast(
            region = current.solarRegion,
            sky = current.skyCondition,
            profile = current.activeProfile,
            baseBuyTriggerRon = backupBuy
        )
        val trajectory = ArbitrageEngine.computeOptimalTrajectory(
            curve = current.spotCurve,
            buyTriggerRon = backupBuy,
            sellTriggerRon = backupSell,
            socFloorPercent = backupFloor,
            negativePriceGuard = current.negativePriceGuardEnabled,
            solarForecast = solar,
            solarSmartCharge = false
        )
        val profitability = ArbitrageEngine.calculateProfitability(
            profile = current.activeProfile,
            marketModel = current.marketModel,
            socFloorPercent = backupFloor,
            curve = current.spotCurve
        )
        val backupAction = if (current.currentSocPercent < backupFloor) TradeAction.BUY else TradeAction.HOLD
        val reason = "${current.solarRegion.label} ${current.skyCondition.label.lowercase(Locale.US)}"
        return current.copy(
            strategyPreset = null,
            buyTriggerRon = backupBuy,
            sellTriggerRon = backupSell,
            socFloorPercent = backupFloor,
            solarSmartChargeEnabled = false,
            emergencyBackupActive = true,
            savedStrategyBeforeBackup = snapshot,
            lastAction = backupAction,
            solarForecast = solar,
            optimalTrajectory = trajectory,
            profitability = profitability,
            latestDecisionText = "Emergency Backup engaged ($reason) — charging ≤ 1.45 RON/kWh to lock 80% SoC reserve.",
            statusBannerMessage = "Emergency Backup Mode active (80% SoC) — $reason."
        )
    }

    private fun restoreSavedStrategyState(
        current: VoltGridUiState,
        banner: String
    ): VoltGridUiState {
        val saved = current.savedStrategyBeforeBackup ?: SavedStrategySnapshot(
            preset = StrategyPreset.BALANCED,
            buyTriggerRon = StrategyPreset.BALANCED.buyTriggerRon,
            sellTriggerRon = StrategyPreset.BALANCED.sellTriggerRon,
            socFloorPercent = StrategyPreset.BALANCED.socFloorPercent,
            solarSmartChargeEnabled = true
        )
        val solar = ArbitrageEngine.buildSolarForecast(
            region = current.solarRegion,
            sky = current.skyCondition,
            profile = current.activeProfile,
            baseBuyTriggerRon = saved.buyTriggerRon
        )
        val trajectory = ArbitrageEngine.computeOptimalTrajectory(
            curve = current.spotCurve,
            buyTriggerRon = saved.buyTriggerRon,
            sellTriggerRon = saved.sellTriggerRon,
            socFloorPercent = saved.socFloorPercent,
            negativePriceGuard = current.negativePriceGuardEnabled,
            solarForecast = solar,
            solarSmartCharge = saved.solarSmartChargeEnabled
        )
        val profitability = ArbitrageEngine.calculateProfitability(
            profile = current.activeProfile,
            marketModel = current.marketModel,
            socFloorPercent = saved.socFloorPercent,
            curve = current.spotCurve
        )
        return current.copy(
            strategyPreset = saved.preset,
            buyTriggerRon = saved.buyTriggerRon,
            sellTriggerRon = saved.sellTriggerRon,
            socFloorPercent = saved.socFloorPercent,
            solarSmartChargeEnabled = saved.solarSmartChargeEnabled,
            emergencyBackupActive = false,
            savedStrategyBeforeBackup = null,
            solarForecast = solar,
            optimalTrajectory = trajectory,
            profitability = profitability,
            latestDecisionText = "Restored ${saved.preset?.label ?: "custom"} strategy (floor ${saved.socFloorPercent.toInt()}% SoC).",
            statusBannerMessage = banner
        )
    }

    fun toggleSolarSmartCharge(enabled: Boolean) {
        _uiState.update { current ->
            val trajectory = ArbitrageEngine.computeOptimalTrajectory(
                curve = current.spotCurve,
                buyTriggerRon = current.buyTriggerRon,
                sellTriggerRon = current.sellTriggerRon,
                socFloorPercent = current.socFloorPercent,
                negativePriceGuard = current.negativePriceGuardEnabled,
                solarForecast = current.solarForecast,
                solarSmartCharge = enabled
            )
            current.copy(
                solarSmartChargeEnabled = enabled,
                optimalTrajectory = trajectory,
                latestDecisionText = if (enabled) {
                    current.solarForecast.scheduleNote
                } else {
                    "Solar-smart charging paused — following base PZU buy trigger (≤ ${Formatters.number(current.buyTriggerRon, 2)} RON/kWh)."
                }
            )
        }
    }

    fun selectMarketModel(model: MarketModel) {
        _uiState.update { current ->
            val profitability = ArbitrageEngine.calculateProfitability(
                profile = current.activeProfile,
                marketModel = model,
                socFloorPercent = current.socFloorPercent,
                curve = current.spotCurve
            )
            current.copy(
                marketModel = model,
                profitability = profitability
            )
        }
    }

    fun applyStrategyPreset(preset: StrategyPreset) {
        _uiState.update { current ->
            val clampedSoc = current.currentSocPercent.coerceAtLeast(preset.socFloorPercent)
            val solar = ArbitrageEngine.buildSolarForecast(
                region = current.solarRegion,
                sky = current.skyCondition,
                profile = current.activeProfile,
                baseBuyTriggerRon = preset.buyTriggerRon
            )
            val trajectory = ArbitrageEngine.computeOptimalTrajectory(
                curve = current.spotCurve,
                buyTriggerRon = preset.buyTriggerRon,
                sellTriggerRon = preset.sellTriggerRon,
                socFloorPercent = preset.socFloorPercent,
                negativePriceGuard = current.negativePriceGuardEnabled,
                solarForecast = solar,
                solarSmartCharge = current.solarSmartChargeEnabled
            )
            val profitability = ArbitrageEngine.calculateProfitability(
                profile = current.activeProfile,
                marketModel = current.marketModel,
                socFloorPercent = preset.socFloorPercent,
                curve = current.spotCurve
            )
            current.copy(
                strategyPreset = preset,
                buyTriggerRon = preset.buyTriggerRon,
                sellTriggerRon = preset.sellTriggerRon,
                socFloorPercent = preset.socFloorPercent,
                currentSocPercent = clampedSoc,
                emergencyBackupActive = false,
                savedStrategyBeforeBackup = null,
                solarForecast = solar,
                optimalTrajectory = trajectory,
                profitability = profitability,
                latestDecisionText = String.format(
                    Locale.US,
                    "Preset %s loaded — buy ≤ %.2f, sell ≥ %.2f RON/kWh, floor %.0f%%.",
                    preset.label,
                    preset.buyTriggerRon,
                    preset.sellTriggerRon,
                    preset.socFloorPercent
                )
            )
        }
    }

    fun setBuyTrigger(valueRon: Double) {
        val rounded = (valueRon * 100.0).roundToInt() / 100.0
        _uiState.update { current ->
            val buy = rounded.coerceIn(0.0, 2.50)
            val sell = current.sellTriggerRon.coerceAtLeast(buy + 0.08)
            val solar = ArbitrageEngine.buildSolarForecast(
                region = current.solarRegion,
                sky = current.skyCondition,
                profile = current.activeProfile,
                baseBuyTriggerRon = buy
            )
            val trajectory = ArbitrageEngine.computeOptimalTrajectory(
                curve = current.spotCurve,
                buyTriggerRon = buy,
                sellTriggerRon = sell,
                socFloorPercent = current.socFloorPercent,
                negativePriceGuard = current.negativePriceGuardEnabled,
                solarForecast = solar,
                solarSmartCharge = current.solarSmartChargeEnabled
            )
            current.copy(
                strategyPreset = null,
                buyTriggerRon = buy,
                sellTriggerRon = sell,
                solarForecast = solar,
                optimalTrajectory = trajectory
            )
        }
    }

    fun setSellTrigger(valueRon: Double) {
        val rounded = (valueRon * 100.0).roundToInt() / 100.0
        _uiState.update { current ->
            val sell = rounded.coerceIn(0.20, 3.50)
            val buy = current.buyTriggerRon.coerceAtMost((sell - 0.08).coerceAtLeast(0.0))
            val trajectory = ArbitrageEngine.computeOptimalTrajectory(
                curve = current.spotCurve,
                buyTriggerRon = buy,
                sellTriggerRon = sell,
                socFloorPercent = current.socFloorPercent,
                negativePriceGuard = current.negativePriceGuardEnabled,
                solarForecast = current.solarForecast,
                solarSmartCharge = current.solarSmartChargeEnabled
            )
            current.copy(
                strategyPreset = null,
                buyTriggerRon = buy,
                sellTriggerRon = sell,
                optimalTrajectory = trajectory
            )
        }
    }

    fun setSocFloor(percent: Double) {
        val rounded = percent.roundToInt().toDouble().coerceIn(10.0, 60.0)
        _uiState.update { current ->
            val clampedSoc = current.currentSocPercent.coerceAtLeast(rounded)
            val trajectory = ArbitrageEngine.computeOptimalTrajectory(
                curve = current.spotCurve,
                buyTriggerRon = current.buyTriggerRon,
                sellTriggerRon = current.sellTriggerRon,
                socFloorPercent = rounded,
                negativePriceGuard = current.negativePriceGuardEnabled,
                solarForecast = current.solarForecast,
                solarSmartCharge = current.solarSmartChargeEnabled
            )
            val profitability = ArbitrageEngine.calculateProfitability(
                profile = current.activeProfile,
                marketModel = current.marketModel,
                socFloorPercent = rounded,
                curve = current.spotCurve
            )
            current.copy(
                strategyPreset = null,
                socFloorPercent = rounded,
                currentSocPercent = clampedSoc,
                optimalTrajectory = trajectory,
                profitability = profitability
            )
        }
    }

    fun toggleAgentEnabled(enabled: Boolean) {
        _uiState.update { current ->
            current.copy(
                agentEnabled = enabled,
                latestDecisionText = if (enabled) {
                    "Autonomous dispatch armed — monitoring 15-min OPCOM PZU triggers."
                } else {
                    "Paused — manual override controls only."
                }
            )
        }
        if (enabled && !_uiState.value.tickRunning) {
            startTickLoop()
        }
    }

    fun toggleNegativePriceGuard(enabled: Boolean) {
        _uiState.update { current ->
            val trajectory = ArbitrageEngine.computeOptimalTrajectory(
                curve = current.spotCurve,
                buyTriggerRon = current.buyTriggerRon,
                sellTriggerRon = current.sellTriggerRon,
                socFloorPercent = current.socFloorPercent,
                negativePriceGuard = enabled,
                solarForecast = current.solarForecast,
                solarSmartCharge = current.solarSmartChargeEnabled
            )
            current.copy(
                negativePriceGuardEnabled = enabled,
                optimalTrajectory = trajectory
            )
        }
    }

    fun toggleAutoTradeEquities(enabled: Boolean) {
        _uiState.update { it.copy(autoTradeEquitiesEnabled = enabled) }
    }

    fun setNotifyNegativePzu(enabled: Boolean) {
        _uiState.update {
            it.copy(
                notifyNegativePzuEnabled = enabled,
                statusBannerMessage = if (enabled) {
                    if (it.notificationPermissionDenied) {
                        "Negative PZU price alerts enabled (in-app only)"
                    } else {
                        "Negative PZU spot price alerts enabled (≤ 0.05 RON/kWh)"
                    }
                } else {
                    "Negative PZU spot price alerts turned off"
                }
            )
        }
        viewModelScope.launch {
            alertPrefsRepository.setNotifyNegativePzu(enabled)
        }
    }

    fun setNotifyEmergencyFreq(enabled: Boolean) {
        _uiState.update {
            it.copy(
                notifyEmergencyFreqEnabled = enabled,
                statusBannerMessage = if (enabled) {
                    if (it.notificationPermissionDenied) {
                        "Emergency frequency drop alerts enabled (in-app only)"
                    } else {
                        "Emergency grid frequency alerts enabled (< 49.960 Hz)"
                    }
                } else {
                    "Emergency grid frequency alerts turned off"
                }
            )
        }
        viewModelScope.launch {
            alertPrefsRepository.setNotifyEmergencyFreq(enabled)
        }
    }

    fun setNotificationPermissionDenied(denied: Boolean) {
        _uiState.update { it.copy(notificationPermissionDenied = denied) }
    }

    fun consumePendingAlert() {
        _uiState.update { it.copy(pendingAlert = null) }
    }

    private fun buildStepAlertIfNeeded(
        state: VoltGridUiState,
        slotLabel: String,
        priceRonKwh: Double,
        frequencyHz: Double
    ): GridAlertEvent? {
        if (state.notifyEmergencyFreqEnabled && frequencyHz < GridAlertNotifier.EMERGENCY_FREQ_THRESHOLD_HZ) {
            val key = "freq_$slotLabel"
            if (lastAlertKey != key) {
                lastAlertKey = key
                return GridAlertEvent(
                    id = nextAlertId++,
                    title = "Transelectrica Frequency Drop",
                    message = String.format(
                        Locale.US,
                        "Slot %s: Grid frequency dropped to %.3f Hz (below 49.960 Hz normal band).",
                        slotLabel,
                        frequencyHz
                    ),
                    isEmergency = true
                )
            }
        }
        if (state.notifyNegativePzuEnabled && priceRonKwh <= ArbitrageEngine.NEGATIVE_PRICE_GUARD_RON) {
            val key = "neg_$slotLabel"
            if (lastAlertKey != key) {
                lastAlertKey = key
                return GridAlertEvent(
                    id = nextAlertId++,
                    title = "Negative / Ultra-Low PZU Spot",
                    message = String.format(
                        Locale.US,
                        "Slot %s: OPCOM RO PZU hit %.3f RON/kWh (≤ 0.05 threshold). Good window to charge BESS.",
                        slotLabel,
                        priceRonKwh
                    ),
                    isEmergency = false
                )
            }
        }
        return null
    }

    fun toggleTickRunning() {
        if (_uiState.value.tickRunning) {
            stopTickLoop()
        } else {
            startTickLoop()
        }
    }

    private fun startTickLoop() {
        tickJob?.cancel()
        _uiState.update { it.copy(tickRunning = true) }
        tickJob = viewModelScope.launch {
            while (isActive) {
                delay(2800L)
                stepQuarterHour()
            }
        }
    }

    private fun stopTickLoop() {
        tickJob?.cancel()
        tickJob = null
        _uiState.update { it.copy(tickRunning = false) }
    }

    fun selectChartSlot(slotIndex: Int?) {
        _uiState.update { it.copy(selectedChartSlotIndex = slotIndex?.coerceIn(0, 95)) }
    }

    fun executeManualGridOverride(action: TradeAction) {
        _uiState.update { current ->
            val outcome = ArbitrageEngine.evaluateQuarterHourStep(
                state = current,
                slotIndex = current.currentSlotIndex,
                nextEntryId = nextEntryId++,
                manualOverride = action
            )
            val updatedLedger = if (outcome.newEntry != null) {
                listOf(outcome.newEntry) + current.ledger
            } else {
                current.ledger
            }
            current.copy(
                currentSocPercent = outcome.nextSocPercent,
                lastAction = outcome.action,
                latestDecisionText = outcome.decisionText,
                gridSessionPnlRon = ((current.gridSessionPnlRon + outcome.gridDeltaRon) * 100.0).roundToInt() / 100.0,
                ledger = updatedLedger.take(160),
                telemetry = current.telemetry.copy(
                    frequencyHz = outcome.frequencyHz,
                    voltageV = outcome.voltageV,
                    renewablePercent = current.currentSlot.renewableSharePercent,
                    balanceStatus = outcome.balanceStatus
                )
            )
        }
    }

    fun stepQuarterHour() {
        _uiState.update { current ->
            val nextIdx = (current.currentSlotIndex + 1) % 96
            val outcome = ArbitrageEngine.evaluateQuarterHourStep(
                state = current,
                slotIndex = nextIdx,
                nextEntryId = nextEntryId++,
                manualOverride = null
            )
            val newEntries = mutableListOf<LedgerEntry>()
            outcome.newEntry?.let { newEntries.add(it) }

            var updatedEquities = current.equities
            var realizedEqPnl = current.realizedEquityPnlRon

            if (current.agentEnabled && current.autoTradeEquitiesEnabled) {
                val (eqList, eqEntry, pnlDelta) = evaluateAutoEquitySignal(
                    equities = current.equities,
                    slotLabel = ArbitrageEngine.slotLabel(nextIdx),
                    usdRonRate = current.telemetry.usdRonRate
                )
                updatedEquities = eqList
                realizedEqPnl += pnlDelta
                eqEntry?.let { newEntries.add(it) }
            }

            val nextSlot = current.spotCurve.getOrElse(nextIdx) { current.currentSlot }
            val triggeredAlert = buildStepAlertIfNeeded(
                state = current,
                slotLabel = nextSlot.timeLabel,
                priceRonKwh = nextSlot.priceRonKwh,
                frequencyHz = outcome.frequencyHz
            )
            current.copy(
                currentSlotIndex = nextIdx,
                selectedChartSlotIndex = null,
                currentSocPercent = outcome.nextSocPercent,
                lastAction = outcome.action,
                latestDecisionText = outcome.decisionText,
                gridSessionPnlRon = ((current.gridSessionPnlRon + outcome.gridDeltaRon) * 100.0).roundToInt() / 100.0,
                realizedEquityPnlRon = (realizedEqPnl * 100.0).roundToInt() / 100.0,
                equities = updatedEquities,
                ledger = (newEntries + current.ledger).take(160),
                pendingAlert = triggeredAlert ?: current.pendingAlert,
                telemetry = current.telemetry.copy(
                    frequencyHz = outcome.frequencyHz,
                    voltageV = outcome.voltageV,
                    renewablePercent = nextSlot.renewableSharePercent,
                    balanceStatus = outcome.balanceStatus
                )
            )
        }
    }

    fun runFull24hCycle() {
        stopTickLoop()
        _uiState.update { current ->
            var working = current.copy(
                agentEnabled = true,
                currentSocPercent = 52.0.coerceAtLeast(current.socFloorPercent + 10.0),
                gridSessionPnlRon = 0.0,
                ledger = current.ledger.filter { it.instrumentType == InstrumentType.EQUITY }
            )
            val generated = mutableListOf<LedgerEntry>()
            var lastOutcome = ArbitrageEngine.evaluateQuarterHourStep(working, 0, nextEntryId++)

            for (slotIdx in 0 until 96) {
                val outcome = ArbitrageEngine.evaluateQuarterHourStep(working, slotIdx, nextEntryId++)
                lastOutcome = outcome
                outcome.newEntry?.let { generated.add(0, it) }
                working = working.copy(
                    currentSlotIndex = slotIdx,
                    currentSocPercent = outcome.nextSocPercent,
                    gridSessionPnlRon = ((working.gridSessionPnlRon + outcome.gridDeltaRon) * 100.0).roundToInt() / 100.0
                )
            }

            val buys = generated.count { it.side == TradeAction.BUY }
            val sells = generated.count { it.side == TradeAction.SELL }
            val endSlot = current.spotCurve.lastOrNull() ?: current.currentSlot
            working.copy(
                agentEnabled = current.agentEnabled,
                selectedChartSlotIndex = null,
                lastAction = lastOutcome.action,
                latestDecisionText = String.format(
                    Locale.US,
                    "24h simulation complete: %d buys, %d sells · Net %s.",
                    buys,
                    sells,
                    Formatters.ron(working.gridSessionPnlRon, decimals = 2, signed = true)
                ),
                ledger = (generated + working.ledger).take(160),
                telemetry = working.telemetry.copy(
                    frequencyHz = lastOutcome.frequencyHz,
                    voltageV = lastOutcome.voltageV,
                    renewablePercent = endSlot.renewableSharePercent,
                    balanceStatus = lastOutcome.balanceStatus
                )
            )
        }
    }

    fun executePaperEquityBuy(ticker: String, notionalRon: Double = 3_700.0) {
        _uiState.update { current ->
            val target = current.equities.find { it.ticker == ticker } ?: return@update current
            val fx = if (target.currency == "USD") current.telemetry.usdRonRate else 1.0
            val priceRon = target.lastPrice * fx
            if (priceRon <= 0.0) return@update current
            val qty = (notionalRon / priceRon).roundToInt().coerceAtLeast(1)
            val totalCostRon = qty * priceRon
            val newTotalShares = target.holdingShares + qty
            val newAvg = if (newTotalShares > 0) {
                ((target.holdingShares * target.avgEntryPrice) + (qty * target.lastPrice)) / newTotalShares
            } else {
                target.lastPrice
            }

            val updatedEquities = current.equities.map {
                if (it.ticker == ticker) it.copy(holdingShares = newTotalShares, avgEntryPrice = newAvg) else it
            }
            val entry = LedgerEntry(
                id = nextEntryId++,
                slotLabel = current.currentSlot.timeLabel,
                side = TradeAction.BUY,
                instrumentType = InstrumentType.EQUITY,
                instrumentTitle = ticker,
                rationale = "Manual paper desk buy (${target.exchange}) at ${Formatters.stockPrice(target.lastPrice, target.currency)}.",
                quantityLabel = "$qty sh",
                priceLabel = Formatters.stockPrice(target.lastPrice, target.currency),
                netRon = -(totalCostRon * 10.0).roundToInt() / 10.0
            )
            current.copy(
                equities = updatedEquities,
                ledger = (listOf(entry) + current.ledger).take(160),
                statusBannerMessage = "Paper BUY: $qty sh $ticker"
            )
        }
    }

    fun closePaperEquityPosition(ticker: String) {
        _uiState.update { current ->
            val target = current.equities.find { it.ticker == ticker } ?: return@update current
            if (target.holdingShares <= 0) return@update current
            val fx = if (target.currency == "USD") current.telemetry.usdRonRate else 1.0
            val proceedsRon = target.holdingShares * target.lastPrice * fx
            val pnlRon = target.holdingShares * (target.lastPrice - target.avgEntryPrice) * fx

            val updatedEquities = current.equities.map {
                if (it.ticker == ticker) it.copy(holdingShares = 0, avgEntryPrice = 0.0) else it
            }
            val entry = LedgerEntry(
                id = nextEntryId++,
                slotLabel = current.currentSlot.timeLabel,
                side = TradeAction.SELL,
                instrumentType = InstrumentType.EQUITY,
                instrumentTitle = ticker,
                rationale = "Closed paper desk position (realized ${Formatters.ron(pnlRon, signed = true)}).",
                quantityLabel = "${target.holdingShares} sh",
                priceLabel = Formatters.stockPrice(target.lastPrice, target.currency),
                netRon = (proceedsRon * 10.0).roundToInt() / 10.0
            )
            current.copy(
                equities = updatedEquities,
                realizedEquityPnlRon = ((current.realizedEquityPnlRon + pnlRon) * 100.0).roundToInt() / 100.0,
                ledger = (listOf(entry) + current.ledger).take(160),
                statusBannerMessage = "Closed ${target.holdingShares} sh $ticker (${Formatters.ron(pnlRon, signed = true)})"
            )
        }
    }

    private fun evaluateAutoEquitySignal(
        equities: List<EquityQuote>,
        slotLabel: String,
        usdRonRate: Double
    ): Triple<List<EquityQuote>, LedgerEntry?, Double> {
        val candidateBuy = equities.firstOrNull {
            it.isFlat && (it.changePercent >= 0.80 || it.changePercent <= -2.50)
        }
        if (candidateBuy != null) {
            val fx = if (candidateBuy.currency == "USD") usdRonRate else 1.0
            val qty = (3_700.0 / (candidateBuy.lastPrice * fx)).roundToInt().coerceAtLeast(1)
            val costRon = qty * candidateBuy.lastPrice * fx
            val reason = if (candidateBuy.changePercent >= 0.80) {
                "Momentum breakout ${Formatters.percent(candidateBuy.changePercent)} — auto paper entry."
            } else {
                "Dip ${Formatters.percent(candidateBuy.changePercent)} — mean-reversion entry."
            }
            val updated = equities.map {
                if (it.ticker == candidateBuy.ticker) {
                    it.copy(holdingShares = qty, avgEntryPrice = candidateBuy.lastPrice)
                } else it
            }
            val entry = LedgerEntry(
                id = nextEntryId++,
                slotLabel = slotLabel,
                side = TradeAction.BUY,
                instrumentType = InstrumentType.EQUITY,
                instrumentTitle = candidateBuy.ticker,
                rationale = reason,
                quantityLabel = "$qty sh",
                priceLabel = Formatters.stockPrice(candidateBuy.lastPrice, candidateBuy.currency),
                netRon = -(costRon * 10.0).roundToInt() / 10.0
            )
            return Triple(updated, entry, 0.0)
        }

        val candidateTakeProfit = equities.firstOrNull {
            !it.isFlat && ((it.lastPrice - it.avgEntryPrice) / it.avgEntryPrice.coerceAtLeast(0.01)) >= 0.025
        }
        if (candidateTakeProfit != null) {
            val fx = if (candidateTakeProfit.currency == "USD") usdRonRate else 1.0
            val proceedsRon = candidateTakeProfit.holdingShares * candidateTakeProfit.lastPrice * fx
            val pnlRon = candidateTakeProfit.unrealizedPnlRon(usdRonRate)
            val updated = equities.map {
                if (it.ticker == candidateTakeProfit.ticker) it.copy(holdingShares = 0, avgEntryPrice = 0.0) else it
            }
            val entry = LedgerEntry(
                id = nextEntryId++,
                slotLabel = slotLabel,
                side = TradeAction.SELL,
                instrumentType = InstrumentType.EQUITY,
                instrumentTitle = candidateTakeProfit.ticker,
                rationale = "Auto take-profit ≥ +2.5% (${Formatters.ron(pnlRon, signed = true)}).",
                quantityLabel = "${candidateTakeProfit.holdingShares} sh",
                priceLabel = Formatters.stockPrice(candidateTakeProfit.lastPrice, candidateTakeProfit.currency),
                netRon = (proceedsRon * 10.0).roundToInt() / 10.0
            )
            return Triple(updated, entry, pnlRon)
        }

        return Triple(equities, null, 0.0)
    }

    fun refreshLiveFeed(silentIfOffline: Boolean = false) {
        if (_uiState.value.telemetry.isRefreshing) return
        _uiState.update {
            it.copy(
                telemetry = it.telemetry.copy(isRefreshing = true),
                statusBannerMessage = null
            )
        }
        viewModelScope.launch {
            val current = _uiState.value
            val snapshot = repository.fetchAllFeeds(
                tickers = current.equities.map { it.ticker },
                fallbackEurRon = current.telemetry.eurRonRate
            )

            _uiState.update { latest ->
                val eurRon = snapshot.eurRonRate ?: latest.telemetry.eurRonRate
                val usdRon = snapshot.usdRonRate ?: latest.telemetry.usdRonRate
                val spotCurve = snapshot.spotCurve ?: latest.spotCurve
                val pzuState = if (snapshot.spotCurve != null) FeedSourceState.LIVE else latest.telemetry.pzuFeedState
                val fxState = if (snapshot.eurRonRate != null) FeedSourceState.LIVE else latest.telemetry.fxFeedState
                val eqState = if (snapshot.equityUpdates.isNotEmpty()) FeedSourceState.LIVE else latest.telemetry.equityFeedState

                val updatedEquities = latest.equities.map { quote ->
                    val live = snapshot.equityUpdates[quote.ticker]
                    if (live != null) {
                        quote.copy(
                            lastPrice = live.lastPrice,
                            changePercent = live.changePercent,
                            intradayPrices = live.intradayPrices,
                            feedState = FeedSourceState.LIVE
                        )
                    } else quote
                }

                val trajectory = ArbitrageEngine.computeOptimalTrajectory(
                    curve = spotCurve,
                    buyTriggerRon = latest.buyTriggerRon,
                    sellTriggerRon = latest.sellTriggerRon,
                    socFloorPercent = latest.socFloorPercent,
                    negativePriceGuard = latest.negativePriceGuardEnabled,
                    solarForecast = latest.solarForecast,
                    solarSmartCharge = latest.solarSmartChargeEnabled
                )
                val profitability = ArbitrageEngine.calculateProfitability(
                    profile = latest.activeProfile,
                    marketModel = latest.marketModel,
                    socFloorPercent = latest.socFloorPercent,
                    curve = spotCurve
                )

                val anyLive = snapshot.spotCurve != null || snapshot.eurRonRate != null || snapshot.equityUpdates.isNotEmpty()
                val sourceLabel = when {
                    pzuState == FeedSourceState.LIVE && eqState == FeedSourceState.LIVE ->
                        "Live Energy-Charts + BVB/NASDAQ · ${snapshot.syncedTimeLabel}"
                    pzuState == FeedSourceState.LIVE ->
                        "Live Energy-Charts PZU · ${snapshot.syncedTimeLabel}"
                    eqState == FeedSourceState.LIVE ->
                        "Live BVB/NASDAQ · Ref PZU · ${snapshot.syncedTimeLabel}"
                    else -> "Reference OPCOM snapshot · Offline"
                }

                val banner = when {
                    anyLive && !silentIfOffline -> "Feed synced at ${snapshot.syncedTimeLabel}"
                    !anyLive && !silentIfOffline -> "Live endpoints unreachable — showing reference OPCOM snapshot"
                    else -> null
                }

                val activeSlot = spotCurve.getOrElse(latest.currentSlotIndex) { latest.currentSlot }
                val negativeLiveSlot = if (latest.notifyNegativePzuEnabled && snapshot.spotCurve != null) {
                    snapshot.spotCurve.firstOrNull { it.priceRonKwh <= ArbitrageEngine.NEGATIVE_PRICE_GUARD_RON }
                } else {
                    null
                }
                val liveCurveAlert = negativeLiveSlot?.let { slot ->
                    val key = "live_neg_${slot.timeLabel}_${snapshot.syncedTimeLabel.take(5)}"
                    if (lastAlertKey != key) {
                        lastAlertKey = key
                        GridAlertEvent(
                            id = nextAlertId++,
                            title = "OPCOM Negative PZU Window Detected",
                            message = String.format(
                                Locale.US,
                                "Live feed shows %.3f RON/kWh at slot %s (≤ 0.05 threshold).",
                                slot.priceRonKwh,
                                slot.timeLabel
                            ),
                            isEmergency = false
                        )
                    } else null
                }
                latest.copy(
                    spotCurve = spotCurve,
                    optimalTrajectory = trajectory,
                    equities = updatedEquities,
                    profitability = profitability,
                    pendingAlert = liveCurveAlert ?: latest.pendingAlert,
                    telemetry = latest.telemetry.copy(
                        eurRonRate = eurRon,
                        usdRonRate = usdRon,
                        renewablePercent = activeSlot.renewableSharePercent,
                        pzuFeedState = pzuState,
                        fxFeedState = fxState,
                        equityFeedState = eqState,
                        lastUpdatedLabel = sourceLabel,
                        isRefreshing = false
                    ),
                    statusBannerMessage = banner
                )
            }
        }
    }

    fun resetSession() {
        stopTickLoop()
        lastAlertKey = null
        val prev = _uiState.value
        val fresh = createDefaultState().copy(
            selectedTab = prev.selectedTab,
            notifyNegativePzuEnabled = prev.notifyNegativePzuEnabled,
            notifyEmergencyFreqEnabled = prev.notifyEmergencyFreqEnabled,
            notificationPermissionDenied = prev.notificationPermissionDenied,
            statusBannerMessage = "Session reset to Balanced YellowGrid RO defaults"
        )
        _uiState.value = fresh
    }

    fun hydrateFromCloudConfig(config: VoltGridConfigDoc) {
        val profile = config.resolveProfile()
        val marketModel = config.resolveMarketModel()
        val preset = config.resolveStrategyPreset()
        val region = config.resolveSolarRegion()
        val sky = config.resolveSkyCondition()
        val buy = config.buyTriggerRon.coerceIn(0.10, 4.50)
        val sell = config.sellTriggerRon.coerceIn(buy + 0.05, 5.50)
        val floor = config.socFloorPercent.coerceIn(5.0, 80.0)
        val soc = config.currentSocPercent.coerceIn(floor, 98.0)

        _uiState.update { state ->
            val solar = ArbitrageEngine.buildSolarForecast(
                region = region,
                sky = sky,
                profile = profile,
                baseBuyTriggerRon = buy
            )
            val trajectory = ArbitrageEngine.computeOptimalTrajectory(
                curve = state.spotCurve,
                buyTriggerRon = buy,
                sellTriggerRon = sell,
                socFloorPercent = floor,
                negativePriceGuard = config.negativePriceGuardEnabled,
                solarForecast = solar,
                solarSmartCharge = config.solarSmartChargeEnabled
            )
            val profitability = ArbitrageEngine.calculateProfitability(
                curve = state.spotCurve,
                profile = profile,
                marketModel = marketModel,
                socFloorPercent = floor
            )
            state.copy(
                activeProfile = profile,
                marketModel = marketModel,
                strategyPreset = preset,
                buyTriggerRon = buy,
                sellTriggerRon = sell,
                socFloorPercent = floor,
                agentEnabled = config.agentEnabled,
                negativePriceGuardEnabled = config.negativePriceGuardEnabled,
                autoTradeEquitiesEnabled = config.autoTradeEquitiesEnabled,
                solarRegion = region,
                skyCondition = sky,
                solarSmartChargeEnabled = config.solarSmartChargeEnabled,
                solarForecast = solar,
                optimalTrajectory = trajectory,
                profitability = profitability,
                currentSocPercent = soc,
                gridSessionPnlRon = config.gridSessionPnlRon,
                realizedEquityPnlRon = config.realizedEquityPnlRon
            )
        }
    }

    fun mergeCloudLedger(remoteEntries: List<LedgerEntry>) {
        if (remoteEntries.isEmpty()) return
        _uiState.update { state ->
            val existingIds = state.ledger.map { it.id }.toSet()
            val freshRemote = remoteEntries.filter { it.id !in existingIds }
            if (freshRemote.isEmpty()) state
            else state.copy(ledger = (freshRemote + state.ledger).take(120))
        }
    }

    fun setShowContainerPicker(show: Boolean) {
        _uiState.update { it.copy(showContainerPickerSheet = show) }
    }

    fun setShowExportRfq(show: Boolean) {
        _uiState.update { it.copy(showExportRfqSheet = show) }
    }

    fun clearStatusBanner() {
        _uiState.update { it.copy(statusBannerMessage = null) }
    }

    fun buildRfqText(): String = ArbitrageEngine.buildRfqDocument(_uiState.value)

    fun setContainerCoolingMode(mode: CoolingMode) {
        _uiState.update { current ->
            current.copy(
                containerConfig = current.containerConfig.copy(coolingMode = mode),
                statusBannerMessage = "Container thermal mode set to ${mode.label}."
            )
        }
    }

    fun setContainerTargetTemp(tempC: Double) {
        val clamped = tempC.coerceIn(16.0, 30.0)
        _uiState.update { current ->
            current.copy(containerConfig = current.containerConfig.copy(targetCoolantTempC = clamped))
        }
    }

    fun setContainerMaxCRate(cRate: Double) {
        val clamped = cRate.coerceIn(0.25, 1.00)
        _uiState.update { current ->
            current.copy(containerConfig = current.containerConfig.copy(maxCRate = clamped))
        }
    }

    fun setContainerDerateTemp(tempC: Double) {
        val clamped = tempC.coerceIn(32.0, 45.0)
        _uiState.update { current ->
            current.copy(containerConfig = current.containerConfig.copy(derateTempC = clamped))
        }
    }

    fun toggleContainerActiveBalancing(enabled: Boolean) {
        _uiState.update { current ->
            current.copy(containerConfig = current.containerConfig.copy(activeBalancingEnabled = enabled))
        }
    }

    fun toggleContainerPreCool(enabled: Boolean) {
        _uiState.update { current ->
            current.copy(containerConfig = current.containerConfig.copy(preCoolBeforePeakEnabled = enabled))
        }
    }

    fun toggleContainerFireInterlock(enabled: Boolean) {
        _uiState.update { current ->
            current.copy(
                containerConfig = current.containerConfig.copy(fireInterlockArmed = enabled),
                statusBannerMessage = if (enabled) {
                    "Fire suppression DC interlock armed."
                } else {
                    "Warning: Fire suppression interlock set to manual bypass."
                }
            )
        }
    }

    fun toggleContainerRackIsolation(rackIndex: Int) {
        _uiState.update { current ->
            val existing = current.containerConfig.isolatedRackIds
            val isolating = rackIndex !in existing
            val updated = if (isolating) existing + rackIndex else existing - rackIndex
            val code = String.format(Locale.US, "R-%02d", rackIndex)
            current.copy(
                containerConfig = current.containerConfig.copy(isolatedRackIds = updated),
                statusBannerMessage = if (isolating) {
                    "$code DC contactor opened — rack isolated."
                } else {
                    "$code DC contactor closed — rack reconnected."
                }
            )
        }
    }

    fun restoreAllContainerRacks() {
        _uiState.update { current ->
            current.copy(
                containerConfig = current.containerConfig.copy(isolatedRackIds = emptySet()),
                statusBannerMessage = "All container racks reconnected to DC bus."
            )
        }
    }

    fun resetContainerConfig() {
        _uiState.update { current ->
            current.copy(
                containerConfig = ContainerStorageConfig(),
                statusBannerMessage = "Container BMS & thermal settings restored to defaults."
            )
        }
    }

    fun applyHardwareSoc(socPercent: Double, sourceLabel: String) {
        val clamped = (socPercent.coerceIn(0.0, 100.0) * 10.0).roundToInt() / 10.0
        _uiState.update { current ->
            current.copy(
                currentSocPercent = clamped,
                latestDecisionText = "Battery SoC synced to ${Formatters.number(clamped, 1)}% from $sourceLabel.",
                statusBannerMessage = "Synced SoC: ${Formatters.number(clamped, 1)}% ($sourceLabel)"
            )
        }
    }

    override fun onCleared() {
        tickJob?.cancel()
        super.onCleared()
    }
}
