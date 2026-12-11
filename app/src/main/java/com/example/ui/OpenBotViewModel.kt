package com.example.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.example.data.FirebaseOpenBotAiRepository
import com.example.data.OpenBotAgentId
import com.example.data.OpenBotAgentStatus
import com.example.data.OpenBotAiRepository
import com.example.data.OpenBotConsensusAction
import com.example.data.OpenBotCycleUiState
import com.example.data.OpenBotFilter
import com.example.data.OpenBotMessage
import com.example.data.OpenBotMessageType
import com.example.data.OpenBotUiState
import com.example.data.VoltGridUiState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class OpenBotViewModel(
    private val repository: OpenBotAiRepository = FirebaseOpenBotAiRepository()
) : ViewModel() {

    companion object {
        private const val AUTO_LOOP_INTERVAL_MS = 45_000L
        private const val MAX_STORED_MESSAGES = 72
    }

    private val _uiState = MutableStateFlow(OpenBotUiState())
    val uiState: StateFlow<OpenBotUiState> = _uiState.asStateFlow()

    private var activeCycleJob: Job? = null
    private var autoLoopJob: Job? = null

    fun setFilter(filter: OpenBotFilter) {
        _uiState.update { it.copy(selectedFilter = filter) }
    }

    fun setDirectiveInput(value: String) {
        _uiState.update { it.copy(directiveInput = value) }
    }

    fun toggleNeutralConditions(locked: Boolean) {
        _uiState.update { it.copy(neutralConditionsLocked = locked) }
    }

    fun toggleAutoApply(enabled: Boolean) {
        _uiState.update { it.copy(autoApplyConsensus = enabled) }
    }

    fun toggleAutoLoop(
        enabled: Boolean,
        snapshotProvider: () -> VoltGridUiState,
        onAutoApply: (OpenBotConsensusAction) -> Unit
    ) {
        autoLoopJob?.cancel()
        autoLoopJob = null
        _uiState.update { it.copy(autoLoopEnabled = enabled) }
        if (!enabled) return

        autoLoopJob = viewModelScope.launch {
            while (isActive) {
                if (!_uiState.value.isRunning) {
                    executeCycleInternal(snapshotProvider, onAutoApply)
                }
                if (!_uiState.value.autoLoopEnabled) break
                delay(AUTO_LOOP_INTERVAL_MS)
            }
        }
    }

    fun runCycle(
        snapshotProvider: () -> VoltGridUiState,
        onAutoApply: (OpenBotConsensusAction) -> Unit,
        overrideDirective: String? = null
    ) {
        if (_uiState.value.isRunning) return
        if (overrideDirective != null) {
            _uiState.update { it.copy(directiveInput = overrideDirective) }
        }
        activeCycleJob?.cancel()
        activeCycleJob = viewModelScope.launch {
            executeCycleInternal(snapshotProvider, onAutoApply)
        }
    }

    private suspend fun executeCycleInternal(
        snapshotProvider: () -> VoltGridUiState,
        onAutoApply: (OpenBotConsensusAction) -> Unit
    ) {
        val snapshot = snapshotProvider()
        val current = _uiState.value
        val nextCycle = current.cycleCount + 1
        val neutralLocked = current.neutralConditionsLocked
        val directive = current.directiveInput.trim()

        _uiState.update {
            it.copy(
                cycleState = OpenBotCycleUiState.Running(
                    activeAgent = OpenBotAgentId.OB_GRID,
                    statusText = "OB-GRID sampling OPCOM PZU, Hz/V & ${snapshot.solarRegion.label} PV..."
                ),
                agentStatuses = mapOf(
                    OpenBotAgentId.OB_GRID to OpenBotAgentStatus.THINKING,
                    OpenBotAgentId.OB_RISK to OpenBotAgentStatus.IDLE,
                    OpenBotAgentId.OB_EXEC to OpenBotAgentStatus.IDLE
                )
            )
        }

        val phaseTicker = viewModelScope.launch {
            delay(1_400L)
            _uiState.update {
                if (!it.isRunning) return@update it
                it.copy(
                    cycleState = OpenBotCycleUiState.Running(
                        activeAgent = OpenBotAgentId.OB_RISK,
                        statusText = "OB-RISK auditing SoC floor, spread & neutral risk bounds..."
                    ),
                    agentStatuses = mapOf(
                        OpenBotAgentId.OB_GRID to OpenBotAgentStatus.SYNCED,
                        OpenBotAgentId.OB_RISK to OpenBotAgentStatus.THINKING,
                        OpenBotAgentId.OB_EXEC to OpenBotAgentStatus.IDLE
                    )
                )
            }
            delay(1_600L)
            _uiState.update {
                if (!it.isRunning) return@update it
                it.copy(
                    cycleState = OpenBotCycleUiState.Running(
                        activeAgent = OpenBotAgentId.OB_EXEC,
                        statusText = "OB-EXEC negotiating Modbus consensus across all 3 agents..."
                    ),
                    agentStatuses = mapOf(
                        OpenBotAgentId.OB_GRID to OpenBotAgentStatus.SYNCED,
                        OpenBotAgentId.OB_RISK to OpenBotAgentStatus.SYNCED,
                        OpenBotAgentId.OB_EXEC to OpenBotAgentStatus.THINKING
                    )
                )
            }
        }

        try {
            val result = repository.runCoordinatedCycle(
                snapshot = snapshot,
                cycleNumber = nextCycle,
                neutralConditionsLocked = neutralLocked,
                operatorDirective = directive
            )
            phaseTicker.cancel()

            val shouldAutoApply = _uiState.value.autoApplyConsensus
            val finalConsensus = result.consensus.copy(applied = shouldAutoApply)
            val cycleMessages = if (shouldAutoApply) {
                result.messages + buildExecutionMessage(finalConsensus, automatic = true)
            } else {
                result.messages
            }

            _uiState.update { state ->
                state.copy(
                    cycleState = OpenBotCycleUiState.Success,
                    cycleCount = nextCycle,
                    activeModelLabel = "OpenBot · ${result.modelUsed}",
                    latestConsensus = finalConsensus,
                    messages = (cycleMessages + state.messages).take(MAX_STORED_MESSAGES),
                    agentStatuses = mapOf(
                        OpenBotAgentId.OB_GRID to OpenBotAgentStatus.SYNCED,
                        OpenBotAgentId.OB_RISK to OpenBotAgentStatus.SYNCED,
                        OpenBotAgentId.OB_EXEC to if (shouldAutoApply) {
                            OpenBotAgentStatus.EXECUTED
                        } else {
                            OpenBotAgentStatus.SYNCED
                        }
                    )
                )
            }

            if (shouldAutoApply) {
                onAutoApply(finalConsensus)
            }
        } catch (e: CancellationException) {
            phaseTicker.cancel()
            throw e
        } catch (e: Exception) {
            phaseTicker.cancel()
            autoLoopJob?.cancel()
            autoLoopJob = null
            _uiState.update { state ->
                state.copy(
                    autoLoopEnabled = false,
                    cycleState = OpenBotCycleUiState.Error(
                        e.message?.takeIf { it.isNotBlank() }
                            ?: "OpenBot coordination cycle failed."
                    ),
                    agentStatuses = mapOf(
                        OpenBotAgentId.OB_GRID to OpenBotAgentStatus.ERROR,
                        OpenBotAgentId.OB_RISK to OpenBotAgentStatus.ERROR,
                        OpenBotAgentId.OB_EXEC to OpenBotAgentStatus.ERROR
                    )
                )
            }
        }
    }

    fun markConsensusApplied() {
        val current = _uiState.value.latestConsensus ?: return
        if (current.applied) return
        val updated = current.copy(applied = true)
        val execMsg = buildExecutionMessage(updated, automatic = false)
        _uiState.update { state ->
            state.copy(
                latestConsensus = updated,
                messages = (listOf(execMsg) + state.messages).take(MAX_STORED_MESSAGES),
                agentStatuses = state.agentStatuses + (OpenBotAgentId.OB_EXEC to OpenBotAgentStatus.EXECUTED)
            )
        }
    }

    fun clearTranscript() {
        activeCycleJob?.cancel()
        autoLoopJob?.cancel()
        activeCycleJob = null
        autoLoopJob = null
        _uiState.update { state ->
            state.copy(
                cycleState = OpenBotCycleUiState.Idle,
                autoLoopEnabled = false,
                cycleCount = 0,
                messages = emptyList(),
                latestConsensus = null,
                agentStatuses = mapOf(
                    OpenBotAgentId.OB_GRID to OpenBotAgentStatus.IDLE,
                    OpenBotAgentId.OB_RISK to OpenBotAgentStatus.IDLE,
                    OpenBotAgentId.OB_EXEC to OpenBotAgentStatus.IDLE
                )
            )
        }
    }

    fun hydrateCloudPreferences(neutralLocked: Boolean, autoApply: Boolean) {
        _uiState.update { state ->
            state.copy(
                neutralConditionsLocked = neutralLocked,
                autoApplyConsensus = autoApply
            )
        }
    }

    fun mergeCloudFrames(remoteFrames: List<OpenBotMessage>) {
        if (remoteFrames.isEmpty()) return
        _uiState.update { state ->
            val existingIds = state.messages.map { it.id }.toSet()
            val unseen = remoteFrames.filter { it.id !in existingIds }
            if (unseen.isEmpty()) state
            else {
                val merged = (state.messages + unseen).take(MAX_STORED_MESSAGES)
                val maxCycle = merged.maxOfOrNull { it.cycleNumber } ?: state.cycleCount
                state.copy(
                    messages = merged,
                    cycleCount = maxOf(state.cycleCount, maxCycle)
                )
            }
        }
    }

    fun dismissError() {
        _uiState.update { state ->
            if (state.cycleState is OpenBotCycleUiState.Error) {
                state.copy(
                    cycleState = OpenBotCycleUiState.Idle,
                    agentStatuses = mapOf(
                        OpenBotAgentId.OB_GRID to OpenBotAgentStatus.IDLE,
                        OpenBotAgentId.OB_RISK to OpenBotAgentStatus.IDLE,
                        OpenBotAgentId.OB_EXEC to OpenBotAgentStatus.IDLE
                    )
                )
            } else {
                state
            }
        }
    }

    private fun buildExecutionMessage(
        consensus: OpenBotConsensusAction,
        automatic: Boolean
    ): OpenBotMessage {
        val timestamp = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        val mode = if (automatic) "auto-applied" else "operator-applied"
        return OpenBotMessage(
            id = "c${consensus.cycleNumber}_exec_${System.nanoTime()}",
            cycleNumber = consensus.cycleNumber,
            slotLabel = consensus.slotLabel,
            timestampLabel = timestamp,
            from = OpenBotAgentId.OB_EXEC,
            toLabel = "ALL",
            type = OpenBotMessageType.EXECUTED,
            conditionTag = if (consensus.conditionModeLabel.contains("Locked")) "NEUTRAL" else "ADAPTIVE",
            headline = "Dispatch ${consensus.dispatchAction.label} $mode to VoltGrid bus",
            body = String.format(
                Locale.US,
                "Applied %s directive with buy <= %.2f RON/kWh, sell >= %.2f RON/kWh, SoC floor %.0f%%, negative-price guard %s, and solar-smart %s.",
                consensus.dispatchAction.label,
                consensus.recommendedBuyTriggerRon,
                consensus.recommendedSellTriggerRon,
                consensus.recommendedSocFloorPercent,
                if (consensus.negativePriceGuard) "ON" else "OFF",
                if (consensus.solarSmartCharge) "ON" else "OFF"
            ),
            metricPill = "EXEC · ${consensus.dispatchAction.label}",
            confidencePercent = consensus.confidencePercent
        )
    }

    override fun onCleared() {
        activeCycleJob?.cancel()
        autoLoopJob?.cancel()
        super.onCleared()
    }
}
