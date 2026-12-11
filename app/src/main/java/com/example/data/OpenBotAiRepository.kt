package com.example.data

import android.util.Log
import com.google.firebase.Firebase
import com.google.firebase.ai.GenerativeModel
import com.google.firebase.ai.ai
import com.google.firebase.ai.type.GenerativeBackend
import com.google.firebase.ai.type.QuotaExceededException
import com.google.firebase.ai.type.RequestTimeoutException
import com.google.firebase.ai.type.Schema
import com.google.firebase.ai.type.ServerException
import com.google.firebase.ai.type.ThinkingLevel
import com.google.firebase.ai.type.content
import com.google.firebase.ai.type.generationConfig
import com.google.firebase.ai.type.thinkingConfig
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt

data class OpenBotCycleResult(
    val messages: List<OpenBotMessage>,
    val consensus: OpenBotConsensusAction,
    val modelUsed: String
)

interface OpenBotAiRepository {
    suspend fun runCoordinatedCycle(
        snapshot: VoltGridUiState,
        cycleNumber: Int,
        neutralConditionsLocked: Boolean,
        operatorDirective: String
    ): OpenBotCycleResult
}

class FirebaseOpenBotAiRepository : OpenBotAiRepository {

    companion object {
        private const val TAG = "OpenBotAiRepo"
        private const val PRIMARY_MODEL = "gemini-4-hydrogen"
        private const val FALLBACK_MODEL = "gemini-3.5-flash-lite"
        private const val PRIMARY_TIMEOUT_MS = 25_000L
        private const val FALLBACK_TIMEOUT_MS = 35_000L
        private const val MAX_OUTPUT_TOKENS = 4096
    }

    private val sharedSystemInstruction by lazy {
        content {
            text(
                """
                You coordinate 3 autonomous OpenBot infrastructure agents operating VoltGrid RO, a Romanian BESS energy arbitrage and VPP microgrid desk modeled on YellowGrid RO VPP and YellowBox RS485/Modbus dispatch:
                1. OB_GRID (Grid & Solar Telemetry Agent) — monitors OPCOM 15-min PZU spot price, daily min/max spread, Transelectrica frequency/voltage balance, renewable share, and Bucharest/Constanța PV forecast.
                2. OB_RISK (Arbitrage & Risk Policy Agent) — audits battery SoC vs reserve floor, buy/sell triggers, cycle degradation, negative-price guard, aggregator fee, and tracked BVB/NASDAQ equity exposure.
                3. OB_EXEC (Modbus Dispatch Coordinator) — verifies PCS kW ramp/headroom feasibility, resolves disagreements between OB_GRID and OB_RISK, and issues a single consensus dispatch directive.

                Operating rules:
                - Produce strictly factual, concise, engineering-grade inter-agent messages grounded ONLY in the numeric telemetry provided in the user prompt. Never fabricate unprovided readings or claim an external inverter responded.
                - Under NEUTRAL CONDITIONS (default), enforce strict objective neutrality: zero bullish or bearish market speculation, symmetric risk weighting around the 0.78–1.02 RON/kWh neutral baseline band, nominal 50.000 Hz / 400V grid framing, and HOLD preference when net spread after degradation and fees does not clearly justify cycling.
                - Generate exactly 6 sequential cooperative messages representing one full OpenBot bus handshake:
                  1) OB_GRID -> OB_RISK (TELEMETRY)
                  2) OB_RISK -> OB_GRID (ANALYSIS)
                  3) OB_GRID -> OB_EXEC (PROPOSAL)
                  4) OB_RISK -> OB_EXEC (CHALLENGE)
                  5) OB_EXEC -> OB_GRID (ANALYSIS)
                  6) OB_EXEC -> ALL (CONSENSUS)
                - Keep each headline <= 64 chars, each body 1–2 crisp sentences referencing real telemetry numbers, and each metricPill <= 24 chars.
                """.trimIndent()
            )
        }
    }

    private val openBotResponseSchema by lazy {
        val messageSchema = Schema.obj(
            properties = mapOf(
                "from" to Schema.enumeration(
                    values = listOf("OB_GRID", "OB_RISK", "OB_EXEC"),
                    description = "Sending OpenBot agent identifier."
                ),
                "to" to Schema.enumeration(
                    values = listOf("OB_GRID", "OB_RISK", "OB_EXEC", "ALL"),
                    description = "Target OpenBot agent or ALL broadcast."
                ),
                "type" to Schema.enumeration(
                    values = listOf("TELEMETRY", "ANALYSIS", "CHALLENGE", "PROPOSAL", "CONSENSUS"),
                    description = "OpenBot protocol message frame type."
                ),
                "headline" to Schema.string(description = "Short engineering summary line."),
                "body" to Schema.string(description = "Objective 1-2 sentence agent message grounded in the snapshot."),
                "metricPill" to Schema.string(description = "Compact metric tag such as 1.476 RON/kWh or SoC 15.1%."),
                "confidencePercent" to Schema.integer(description = "Integer confidence score between 50 and 99.")
            )
        )

        val consensusSchema = Schema.obj(
            properties = mapOf(
                "dispatchAction" to Schema.enumeration(
                    values = listOf("BUY", "HOLD", "SELL"),
                    description = "Final quarter-hour grid dispatch directive."
                ),
                "recommendedBuyTriggerRon" to Schema.double(description = "Recommended auto-buy trigger in RON/kWh."),
                "recommendedSellTriggerRon" to Schema.double(description = "Recommended auto-sell trigger in RON/kWh."),
                "recommendedSocFloorPercent" to Schema.double(description = "Recommended backup reserve floor percentage (10-50)."),
                "negativePriceGuard" to Schema.boolean(description = "Whether YellowBox negative-price guard should stay active."),
                "solarSmartCharge" to Schema.boolean(description = "Whether solar-smart midday charging offset should stay active."),
                "confidencePercent" to Schema.integer(description = "Overall consensus confidence between 50 and 99."),
                "neutralStanceSummary" to Schema.string(description = "One-line statement summarizing how neutrality constraints were evaluated."),
                "rationale" to Schema.string(description = "Concise 1-2 sentence explanation of the consensus action.")
            )
        )

        Schema.obj(
            properties = mapOf(
                "messages" to Schema.array(
                    items = messageSchema,
                    description = "Exactly 6 ordered inter-agent OpenBot protocol messages."
                ),
                "consensus" to consensusSchema
            )
        )
    }

    private val primaryModel: GenerativeModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = PRIMARY_MODEL,
            systemInstruction = sharedSystemInstruction,
            generationConfig = generationConfig {
                temperature = 0.25f
                maxOutputTokens = MAX_OUTPUT_TOKENS
                responseMimeType = "application/json"
                responseSchema = openBotResponseSchema
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.LOW
                }
            }
        )
    }

    private val fallbackModel: GenerativeModel by lazy {
        Firebase.ai(backend = GenerativeBackend.googleAI()).generativeModel(
            modelName = FALLBACK_MODEL,
            systemInstruction = sharedSystemInstruction,
            generationConfig = generationConfig {
                temperature = 0.25f
                maxOutputTokens = MAX_OUTPUT_TOKENS
                responseMimeType = "application/json"
                responseSchema = openBotResponseSchema
                thinkingConfig = thinkingConfig {
                    thinkingLevel = ThinkingLevel.MINIMAL
                }
            }
        )
    }

    override suspend fun runCoordinatedCycle(
        snapshot: VoltGridUiState,
        cycleNumber: Int,
        neutralConditionsLocked: Boolean,
        operatorDirective: String
    ): OpenBotCycleResult {
        val prompt = buildTelemetryPrompt(
            snapshot = snapshot,
            cycleNumber = cycleNumber,
            neutralConditionsLocked = neutralConditionsLocked,
            operatorDirective = operatorDirective
        )

        val (rawJson, usedModel) = try {
            val text = streamResponseWithTimeout(primaryModel, prompt, PRIMARY_TIMEOUT_MS)
            text to PRIMARY_MODEL
        } catch (e: CancellationException) {
            if (e is TimeoutCancellationException) {
                currentCoroutineContext().ensureActive()
                Log.w(TAG, "Primary model $PRIMARY_MODEL timed out after ${PRIMARY_TIMEOUT_MS}ms; failing over to $FALLBACK_MODEL")
                val fallbackText = streamResponseWithTimeout(fallbackModel, prompt, FALLBACK_TIMEOUT_MS)
                fallbackText to FALLBACK_MODEL
            } else {
                throw e
            }
        } catch (e: Exception) {
            if (isTransientFailoverError(e)) {
                currentCoroutineContext().ensureActive()
                Log.w(TAG, "Primary model $PRIMARY_MODEL hit transient error (${e.javaClass.simpleName}); failing over to $FALLBACK_MODEL", e)
                val fallbackText = streamResponseWithTimeout(fallbackModel, prompt, FALLBACK_TIMEOUT_MS)
                fallbackText to FALLBACK_MODEL
            } else {
                Log.e(TAG, "OpenBot cycle failed on $PRIMARY_MODEL (non-retryable)", e)
                throw IllegalStateException(formatReadableError(e), e)
            }
        }

        return try {
            parseCycleResponse(
                rawJson = rawJson,
                snapshot = snapshot,
                cycleNumber = cycleNumber,
                neutralConditionsLocked = neutralConditionsLocked,
                modelUsed = usedModel
            )
        } catch (e: Exception) {
            Log.e(TAG, "Failed to parse structured OpenBot JSON from $usedModel", e)
            throw IllegalStateException("OpenBot returned unreadable consensus payload: ${e.message}", e)
        }
    }

    private suspend fun streamResponseWithTimeout(
        model: GenerativeModel,
        prompt: String,
        timeoutMs: Long
    ): String {
        return try {
            withTimeout(timeoutMs) {
                val builder = StringBuilder()
                model.generateContentStream(prompt).collect { chunk ->
                    chunk.text?.let { builder.append(it) }
                }
                val result = builder.toString().trim()
                if (result.isEmpty()) {
                    throw IllegalStateException("Empty response stream from model.")
                }
                result
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            Log.e(TAG, "Stream error during OpenBot inference", e)
            throw e
        }
    }

    private fun isTransientFailoverError(error: Throwable): Boolean {
        if (error is RequestTimeoutException || error is QuotaExceededException) return true
        if (error is ServerException) {
            val msg = error.message.orEmpty()
            return msg.contains("429") || msg.contains("503") || msg.contains("504") ||
                msg.contains("UNAVAILABLE", ignoreCase = true) ||
                msg.contains("RESOURCE_EXHAUSTED", ignoreCase = true) ||
                msg.contains("DEADLINE_EXCEEDED", ignoreCase = true)
        }
        return false
    }

    private fun formatReadableError(error: Throwable): String {
        val raw = error.message?.trim().orEmpty()
        return when {
            raw.contains("403") || raw.contains("App Check", ignoreCase = true) ->
                "Firebase App Check rejected the request (HTTP 403). Launch via a registered debug build or verify reCAPTCHA Enterprise."
            raw.contains("network", ignoreCase = true) || raw.contains("Unable to resolve host", ignoreCase = true) ->
                "Network unavailable. Connect to the internet to run the 3-agent OpenBot cycle."
            error is TimeoutCancellationException || error is RequestTimeoutException ->
                "OpenBot agents timed out awaiting Gemini response. Tap Retry to run again."
            error is QuotaExceededException ->
                "AI service quota temporarily reached. Please wait a moment and retry."
            raw.isNotEmpty() -> raw
            else -> "Unable to complete OpenBot agent cycle (${error.javaClass.simpleName})."
        }
    }

    private fun buildTelemetryPrompt(
        snapshot: VoltGridUiState,
        cycleNumber: Int,
        neutralConditionsLocked: Boolean,
        operatorDirective: String
    ): String {
        val currentSlot = snapshot.currentSlot
        val nextSlots = (1..4).mapNotNull { offset ->
            val idx = (snapshot.currentSlotIndex + offset) % snapshot.spotCurve.size.coerceAtLeast(1)
            snapshot.spotCurve.getOrNull(idx)?.let { slot ->
                "${slot.timeLabel}=${fmt(slot.priceRonKwh, 3)}"
            }
        }.joinToString(", ").ifEmpty { "unavailable" }

        val currentSolar = snapshot.solarForecast.slots.getOrNull(snapshot.currentSlotIndex)
        val equitySummary = snapshot.equities.joinToString("; ") { q ->
            val pos = if (q.isFlat) "flat" else "${q.holdingShares}sh"
            "${q.ticker} ${fmt(q.lastPrice, 2)} ${q.currency} (${fmtSigned(q.changePercent, 2)}%, $pos)"
        }

        val conditionMode = if (neutralConditionsLocked) {
            "NEUTRAL_LOCKED (zero directional market bias; symmetric evaluation around 0.78–1.02 RON/kWh; nominal 50.000 Hz / 400V grid reference; avoid aggressive threshold drift > 0.08 RON/kWh)"
        } else {
            "NEUTRAL_ADAPTIVE (objective telemetry-first evaluation; may widen or tighten triggers cleanly within safe LiFePO4 bounds)"
        }

        val directiveLine = operatorDirective.trim().ifEmpty {
            "Run standard neutral infrastructure synchronization across grid arbitrage, solar intake, and reserve safety."
        }

        return buildString {
            appendLine("OPENBOT CYCLE #$cycleNumber — INFRASTRUCTURE SNAPSHOT")
            appendLine("Condition Mode: $conditionMode")
            appendLine("Operator Directive: $directiveLine")
            appendLine("Hardware Profile: ${snapshot.activeProfile.title} (${snapshot.activeProfile.shortSpec}), Controller: ${snapshot.activeProfile.controllerLabel}")
            appendLine("Chemistry & Losses: ${snapshot.activeProfile.chemistry}, RTE=${(snapshot.activeProfile.roundTripEfficiency * 100).roundToInt()}%, Degradation=${fmt(snapshot.activeProfile.degradationRonPerKwh, 2)} RON/kWh")
            appendLine("Market Model: ${snapshot.marketModel.title} (${snapshot.marketModel.subtitle})")
            appendLine("Current Slot: ${currentSlot.timeLabel} | PZU Spot=${fmt(currentSlot.priceRonKwh, 3)} RON/kWh (${fmt(currentSlot.priceEurMwh, 1)} EUR/MWh) | RenShare=${fmt(currentSlot.renewableSharePercent, 1)}%")
            appendLine("24h PZU Range: Min=${fmt(snapshot.minSpotRon, 3)} / Max=${fmt(snapshot.maxSpotRon, 3)} / Spread=${fmt(snapshot.grossSpreadRon, 3)} RON/kWh | Next 4 slots: $nextSlots")
            appendLine("Grid Telemetry: Freq=${fmt(snapshot.telemetry.frequencyHz, 3)} Hz (nominal 50.000 Hz) | Voltage=${snapshot.telemetry.voltageV}V (nominal 400V) | Status=${snapshot.telemetry.balanceStatus} | EUR/RON=${fmt(snapshot.telemetry.eurRonRate, 4)}")
            appendLine("Battery State: SoC=${fmt(snapshot.currentSocPercent, 1)}% (${fmt(snapshot.currentEnergyKwh, 1)} / ${fmt(snapshot.activeProfile.capacityKwh, 1)} kWh) | Reserve Floor=${fmt(snapshot.socFloorPercent, 0)}% | Last Action=${snapshot.lastAction.label} | Session Grid P&L=${fmtSigned(snapshot.gridSessionPnlRon, 2)} RON")
            appendLine("Active Triggers: Buy <= ${fmt(snapshot.buyTriggerRon, 2)} RON/kWh | Sell >= ${fmt(snapshot.sellTriggerRon, 2)} RON/kWh | NegPriceGuard=${snapshot.negativePriceGuardEnabled} | SolarSmartCharge=${snapshot.solarSmartChargeEnabled} | AutoEquities=${snapshot.autoTradeEquitiesEnabled}")
            appendLine("Solar Forecast: ${snapshot.solarRegion.label} (${snapshot.skyCondition.label}), Array=${fmt(snapshot.solarForecast.pvArrayKwp, 1)} kWp, CurrentPV=${fmt(currentSolar?.pvPowerKw ?: 0.0, 1)} kW (${fmt(currentSolar?.irradianceWm2 ?: 0.0, 0)} W/m2), DailyYield=${fmt(snapshot.solarForecast.dailyYieldKwh, 1)} kWh, Peak=${snapshot.solarForecast.peakWindowLabel}, AdjustedBuy=${fmt(snapshot.solarForecast.adjustedBuyTriggerRon, 2)} RON/kWh")
            appendLine("Economics: NetSpread=${fmt(snapshot.profitability.netSpreadRonKwh, 3)} RON/kWh | ProjectedDaily=${fmtSigned(snapshot.profitability.dailyNetTotalRon, 1)} RON | AnnualYield=${fmt(snapshot.profitability.annualYieldPercent, 1)}% | Payback=${fmt(snapshot.profitability.paybackYears, 1)} yrs")
            appendLine("Tracked Equities (Paper Desk): $equitySummary | Realized Equity P&L=${fmtSigned(snapshot.realizedEquityPnlRon, 2)} RON")
        }
    }

    private fun parseCycleResponse(
        rawJson: String,
        snapshot: VoltGridUiState,
        cycleNumber: Int,
        neutralConditionsLocked: Boolean,
        modelUsed: String
    ): OpenBotCycleResult {
        val root = JSONObject(rawJson)
        val messagesArray = root.getJSONArray("messages")
        val consensusObj = root.getJSONObject("consensus")

        val timestamp = SimpleDateFormat("HH:mm:ss", Locale.US).format(Date())
        val slotLabel = snapshot.currentSlot.timeLabel
        val conditionTag = if (neutralConditionsLocked) "NEUTRAL" else "ADAPTIVE"

        val parsedMessages = buildList {
            for (i in 0 until messagesArray.length()) {
                val item = messagesArray.getJSONObject(i)
                val fromAgent = OpenBotAgentId.fromWire(item.optString("from", "OB_EXEC"))
                val rawTo = item.optString("to", "ALL").trim().uppercase()
                val toLabel = if (rawTo == "ALL") "ALL" else OpenBotAgentId.fromWire(rawTo).code
                val msgType = OpenBotMessageType.fromWire(item.optString("type", "ANALYSIS"))
                val headline = item.optString("headline").trim().ifEmpty { "${fromAgent.code} update" }
                val body = item.optString("body").trim()
                if (body.isEmpty()) continue
                val metricPill = item.optString("metricPill").trim().ifEmpty {
                    "${fmt(snapshot.currentSlot.priceRonKwh, 3)} RON"
                }
                val confidence = item.optInt("confidencePercent", 82).coerceIn(50, 99)

                add(
                    OpenBotMessage(
                        id = "c${cycleNumber}_m${i}_${System.nanoTime()}",
                        cycleNumber = cycleNumber,
                        slotLabel = slotLabel,
                        timestampLabel = timestamp,
                        from = fromAgent,
                        toLabel = toLabel,
                        type = msgType,
                        conditionTag = conditionTag,
                        headline = headline,
                        body = body,
                        metricPill = metricPill,
                        confidencePercent = confidence
                    )
                )
            }
        }

        if (parsedMessages.isEmpty()) {
            throw IllegalStateException("No agent messages were returned.")
        }

        val action = when (consensusObj.optString("dispatchAction", "HOLD").trim().uppercase()) {
            "BUY" -> TradeAction.BUY
            "SELL" -> TradeAction.SELL
            else -> TradeAction.HOLD
        }

        val safeBuy = snapTwoDecimals(
            consensusObj.optDouble("recommendedBuyTriggerRon", snapshot.buyTriggerRon)
                .coerceIn(0.20, 2.00)
        )
        val safeSell = snapTwoDecimals(
            consensusObj.optDouble("recommendedSellTriggerRon", snapshot.sellTriggerRon)
                .coerceIn(safeBuy + 0.08, 3.20)
        )
        val safeFloor = (consensusObj.optDouble("recommendedSocFloorPercent", snapshot.socFloorPercent)
            .coerceIn(10.0, 50.0)
            .roundToInt()).toDouble()

        val consensus = OpenBotConsensusAction(
            cycleNumber = cycleNumber,
            slotLabel = slotLabel,
            dispatchAction = action,
            recommendedBuyTriggerRon = safeBuy,
            recommendedSellTriggerRon = safeSell,
            recommendedSocFloorPercent = safeFloor,
            negativePriceGuard = consensusObj.optBoolean(
                "negativePriceGuard",
                snapshot.negativePriceGuardEnabled
            ),
            solarSmartCharge = consensusObj.optBoolean(
                "solarSmartCharge",
                snapshot.solarSmartChargeEnabled
            ),
            confidencePercent = consensusObj.optInt("confidencePercent", 84).coerceIn(50, 99),
            neutralStanceSummary = consensusObj.optString("neutralStanceSummary").trim()
                .ifEmpty { "Evaluated symmetrically under neutral baseline conditions." },
            rationale = consensusObj.optString("rationale").trim()
                .ifEmpty { "Consensus ${action.label} derived from live PZU, solar, and SoC telemetry." },
            conditionModeLabel = if (neutralConditionsLocked) "Neutral Locked" else "Neutral Adaptive",
            applied = false
        )

        return OpenBotCycleResult(
            messages = parsedMessages,
            consensus = consensus,
            modelUsed = modelUsed
        )
    }

    private fun snapTwoDecimals(value: Double): Double = (value * 100.0).roundToInt() / 100.0

    private fun fmt(value: Double, decimals: Int): String =
        String.format(Locale.US, "%.${decimals}f", value)

    private fun fmtSigned(value: Double, decimals: Int): String =
        String.format(Locale.US, "%+.${decimals}f", value)
}
