package com.example.data

import androidx.compose.runtime.Immutable

enum class OpenBotAgentId(
    val code: String,
    val displayName: String,
    val roleLabel: String,
    val busTopic: String
) {
    OB_GRID(
        code = "OB-GRID",
        displayName = "Grid & Solar",
        roleLabel = "PZU, Hz/V & PV",
        busTopic = "openbot://ro.grid/telemetry"
    ),
    OB_RISK(
        code = "OB-RISK",
        displayName = "Arbitrage & Risk",
        roleLabel = "SoC & Spread",
        busTopic = "openbot://ro.risk/policy"
    ),
    OB_EXEC(
        code = "OB-EXEC",
        displayName = "Modbus Dispatch",
        roleLabel = "RS485 Consensus",
        busTopic = "openbot://ro.exec/dispatch"
    );

    companion object {
        fun fromWire(value: String): OpenBotAgentId {
            return when (value.trim().uppercase().replace('-', '_')) {
                "OB_GRID", "GRID" -> OB_GRID
                "OB_RISK", "RISK" -> OB_RISK
                "OB_EXEC", "EXEC" -> OB_EXEC
                else -> OB_EXEC
            }
        }
    }
}

enum class OpenBotMessageType(val label: String) {
    TELEMETRY("TELEMETRY"),
    ANALYSIS("ANALYSIS"),
    CHALLENGE("CHALLENGE"),
    PROPOSAL("PROPOSAL"),
    CONSENSUS("CONSENSUS"),
    EXECUTED("EXECUTED");

    companion object {
        fun fromWire(value: String): OpenBotMessageType {
            return entries.firstOrNull { it.name.equals(value.trim(), ignoreCase = true) }
                ?: ANALYSIS
        }
    }
}

enum class OpenBotAgentStatus(val shortLabel: String) {
    IDLE("Idle"),
    THINKING("Active"),
    SYNCED("Synced"),
    EXECUTED("Exec"),
    ERROR("Err")
}

enum class OpenBotFilter(val label: String) {
    ALL("All"),
    OB_GRID("OB-GRID"),
    OB_RISK("OB-RISK"),
    OB_EXEC("OB-EXEC"),
    CONSENSUS("Consensus")
}

@Immutable
data class OpenBotMessage(
    val id: String,
    val cycleNumber: Int,
    val slotLabel: String,
    val timestampLabel: String,
    val from: OpenBotAgentId,
    val toLabel: String,
    val type: OpenBotMessageType,
    val conditionTag: String,
    val headline: String,
    val body: String,
    val metricPill: String,
    val confidencePercent: Int
)

@Immutable
data class OpenBotConsensusAction(
    val cycleNumber: Int,
    val slotLabel: String,
    val dispatchAction: TradeAction,
    val recommendedBuyTriggerRon: Double,
    val recommendedSellTriggerRon: Double,
    val recommendedSocFloorPercent: Double,
    val negativePriceGuard: Boolean,
    val solarSmartCharge: Boolean,
    val confidencePercent: Int,
    val neutralStanceSummary: String,
    val rationale: String,
    val conditionModeLabel: String,
    val applied: Boolean = false
)

@Immutable
sealed interface OpenBotCycleUiState {
    data object Idle : OpenBotCycleUiState
    data class Running(
        val activeAgent: OpenBotAgentId,
        val statusText: String
    ) : OpenBotCycleUiState

    data object Success : OpenBotCycleUiState
    data class Error(val message: String) : OpenBotCycleUiState
}

@Immutable
data class OpenBotUiState(
    val cycleState: OpenBotCycleUiState = OpenBotCycleUiState.Idle,
    val agentStatuses: Map<OpenBotAgentId, OpenBotAgentStatus> = mapOf(
        OpenBotAgentId.OB_GRID to OpenBotAgentStatus.IDLE,
        OpenBotAgentId.OB_RISK to OpenBotAgentStatus.IDLE,
        OpenBotAgentId.OB_EXEC to OpenBotAgentStatus.IDLE
    ),
    val selectedFilter: OpenBotFilter = OpenBotFilter.ALL,
    val neutralConditionsLocked: Boolean = true,
    val autoApplyConsensus: Boolean = false,
    val autoLoopEnabled: Boolean = false,
    val directiveInput: String = "",
    val cycleCount: Int = 0,
    val activeModelLabel: String = "OpenBot Native Mesh",
    val messages: List<OpenBotMessage> = emptyList(),
    val latestConsensus: OpenBotConsensusAction? = null
) {
    val isRunning: Boolean get() = cycleState is OpenBotCycleUiState.Running

    val filteredMessages: List<OpenBotMessage>
        get() = when (selectedFilter) {
            OpenBotFilter.ALL -> messages
            OpenBotFilter.OB_GRID -> messages.filter {
                it.from == OpenBotAgentId.OB_GRID || it.toLabel == OpenBotAgentId.OB_GRID.code
            }
            OpenBotFilter.OB_RISK -> messages.filter {
                it.from == OpenBotAgentId.OB_RISK || it.toLabel == OpenBotAgentId.OB_RISK.code
            }
            OpenBotFilter.OB_EXEC -> messages.filter {
                it.from == OpenBotAgentId.OB_EXEC || it.toLabel == OpenBotAgentId.OB_EXEC.code
            }
            OpenBotFilter.CONSENSUS -> messages.filter {
                it.type == OpenBotMessageType.CONSENSUS || it.type == OpenBotMessageType.EXECUTED
            }
        }
}
