package com.example.data

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

@Keep
@IgnoreExtraProperties
data class UserProfileDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val email: String? = null,
    val photoUrl: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VoltGridConfigDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val profileId: String = BessCatalog.singleHouseProfile.id,
    val marketModel: String = MarketModel.YELLOWGRID_VPP.name,
    val strategyPreset: String? = StrategyPreset.BALANCED.name,
    val buyTriggerRon: Double = 0.78,
    val sellTriggerRon: Double = 1.02,
    val socFloorPercent: Double = 15.0,
    val agentEnabled: Boolean = false,
    val negativePriceGuardEnabled: Boolean = true,
    val autoTradeEquitiesEnabled: Boolean = true,
    val solarRegion: String = SolarRegion.BUCHAREST.name,
    val skyCondition: String = SkyCondition.CLEAR.name,
    val solarSmartChargeEnabled: Boolean = true,
    val currentSocPercent: Double = 15.1,
    val gridSessionPnlRon: Double = 25.39,
    val realizedEquityPnlRon: Double = 0.0,
    val neutralConditionsLocked: Boolean = true,
    val autoApplyConsensus: Boolean = false,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun resolveProfile(): BessProfile {
        if (profileId == BessCatalog.apartment30Profile.id) return BessCatalog.apartment30Profile
        if (profileId == BessCatalog.singleHouseProfile.id) return BessCatalog.singleHouseProfile
        return BessCatalog.containerSizes.firstOrNull { it.id == profileId }
            ?: BessCatalog.singleHouseProfile
    }

    fun resolveMarketModel(): MarketModel =
        MarketModel.entries.firstOrNull { it.name == marketModel } ?: MarketModel.YELLOWGRID_VPP

    fun resolveStrategyPreset(): StrategyPreset? =
        strategyPreset?.let { raw -> StrategyPreset.entries.firstOrNull { it.name == raw } }

    fun resolveSolarRegion(): SolarRegion =
        SolarRegion.entries.firstOrNull { it.name == solarRegion } ?: SolarRegion.BUCHAREST

    fun resolveSkyCondition(): SkyCondition =
        SkyCondition.entries.firstOrNull { it.name == skyCondition } ?: SkyCondition.CLEAR

    companion object {
        fun fromStates(
            userId: String,
            grid: VoltGridUiState,
            openBot: OpenBotUiState
        ): VoltGridConfigDoc = VoltGridConfigDoc(
            userId = userId,
            profileId = grid.activeProfile.id.take(64),
            marketModel = grid.marketModel.name,
            strategyPreset = grid.strategyPreset?.name,
            buyTriggerRon = grid.buyTriggerRon.coerceIn(0.0, 5.0),
            sellTriggerRon = grid.sellTriggerRon.coerceIn(0.0, 6.0),
            socFloorPercent = grid.socFloorPercent.coerceIn(5.0, 80.0),
            agentEnabled = grid.agentEnabled,
            negativePriceGuardEnabled = grid.negativePriceGuardEnabled,
            autoTradeEquitiesEnabled = grid.autoTradeEquitiesEnabled,
            solarRegion = grid.solarRegion.name,
            skyCondition = if (grid.skyCondition == SkyCondition.STORM) SkyCondition.OVERCAST.name else grid.skyCondition.name,
            solarSmartChargeEnabled = grid.solarSmartChargeEnabled,
            currentSocPercent = grid.currentSocPercent.coerceIn(0.0, 100.0),
            gridSessionPnlRon = grid.gridSessionPnlRon.coerceIn(-1_000_000.0, 1_000_000.0),
            realizedEquityPnlRon = grid.realizedEquityPnlRon.coerceIn(-1_000_000.0, 1_000_000.0),
            neutralConditionsLocked = openBot.neutralConditionsLocked,
            autoApplyConsensus = openBot.autoApplyConsensus
        )
    }
}

@Keep
@IgnoreExtraProperties
data class LedgerEntryDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val slotLabel: String = "",
    val side: String = TradeAction.HOLD.name,
    val instrumentType: String = InstrumentType.PZU_GRID.name,
    val instrumentTitle: String = "",
    val rationale: String = "",
    val quantityLabel: String = "",
    val priceLabel: String = "",
    val netRon: Double = 0.0,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toDomain(fallbackId: Long): LedgerEntry = LedgerEntry(
        id = id.hashCode().toLong().let { if (it == 0L) fallbackId else it },
        slotLabel = slotLabel.ifBlank { "--:--" },
        side = TradeAction.entries.firstOrNull { it.name == side } ?: TradeAction.HOLD,
        instrumentType = InstrumentType.entries.firstOrNull { it.name == instrumentType }
            ?: InstrumentType.PZU_GRID,
        instrumentTitle = instrumentTitle,
        rationale = rationale,
        quantityLabel = quantityLabel,
        priceLabel = priceLabel,
        netRon = netRon
    )
}

@Keep
@IgnoreExtraProperties
data class OpenBotFrameDoc(
    @DocumentId val id: String = "",
    val userId: String = "",
    val cycleNumber: Long = 1L,
    val slotLabel: String = "",
    val timestampLabel: String = "",
    val fromAgent: String = OpenBotAgentId.OB_EXEC.name,
    val toLabel: String = "ALL",
    val messageType: String = OpenBotMessageType.ANALYSIS.name,
    val conditionTag: String = "NEUTRAL",
    val headline: String = "",
    val body: String = "",
    val metricPill: String = "",
    val confidencePercent: Long = 80L,
    @ServerTimestamp val createdAt: Timestamp? = null
) {
    fun toDomain(): OpenBotMessage = OpenBotMessage(
        id = id.ifBlank { "frame_${System.nanoTime()}" },
        cycleNumber = cycleNumber.toInt().coerceAtLeast(1),
        slotLabel = slotLabel.ifBlank { "--:--" },
        timestampLabel = timestampLabel.ifBlank { "--:--:--" },
        from = OpenBotAgentId.entries.firstOrNull { it.name == fromAgent } ?: OpenBotAgentId.OB_EXEC,
        toLabel = if (toLabel in ALLOWED_TO_LABELS) toLabel else "ALL",
        type = OpenBotMessageType.entries.firstOrNull { it.name == messageType }
            ?: OpenBotMessageType.ANALYSIS,
        conditionTag = if (conditionTag == "ADAPTIVE") "ADAPTIVE" else "NEUTRAL",
        headline = headline,
        body = body,
        metricPill = metricPill,
        confidencePercent = confidencePercent.toInt().coerceIn(0, 100)
    )

    companion object {
        val ALLOWED_TO_LABELS = setOf("OB-GRID", "OB-RISK", "OB-EXEC", "ALL")
    }
}
