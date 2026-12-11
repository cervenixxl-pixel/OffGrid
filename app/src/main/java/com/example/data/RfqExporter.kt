package com.example.data

import android.content.Context
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import androidx.core.content.FileProvider
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class RfqExportFormat(
    val label: String,
    val mimeType: String,
    val extension: String
) {
    PDF("PDF Report (A4)", "application/pdf", "pdf"),
    JSON("JSON RFQ", "application/json", "json")
}

data class RfqMetadata(
    val rfqReference: String,
    val projectName: String = "",
    val siteLocation: String = "Romania",
    val contractorName: String = "",
    val generatedAtIso: String,
    val generatedAtDisplay: String
) {
    companion object {
        fun createDefault(now: Date = Date()): RfqMetadata {
            val refFmt = SimpleDateFormat("yyyyMMdd-HHmm", Locale.US)
            val isoFmt = SimpleDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'", Locale.US)
            val displayFmt = SimpleDateFormat("dd MMM yyyy · HH:mm", Locale.US)
            return RfqMetadata(
                rfqReference = "VGRO-${refFmt.format(now)}",
                projectName = "",
                siteLocation = "Romania",
                contractorName = "",
                generatedAtIso = isoFmt.format(now),
                generatedAtDisplay = displayFmt.format(now)
            )
        }
    }
}

object RfqExporter {

    private val contractorChecklist = listOf(
        "Verify DC string/rack fusing, bidirectional SPD protection, and breaker selectivity.",
        "Confirm 15-minute interval site load profile and approved grid connection power (ATR).",
        "Install shielded RS485 (Modbus RTU) or Ethernet (Modbus TCP / IEC-104) to YellowBox EMS.",
        "Validate smart meter CT orientation and phase rotation prior to VPP export commissioning.",
        "Confirm ANRE prosumer / aggregator technical compliance and fire-safety clearances."
    )

    fun suggestedFileName(state: VoltGridUiState, metadata: RfqMetadata, format: RfqExportFormat): String {
        val slug = state.activeProfile.id.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        val refSlug = metadata.rfqReference.replace(Regex("[^a-zA-Z0-9_-]"), "_")
        return "VoltGridRO_${slug}_${refSlug}.${format.extension}"
    }

    fun buildJson(state: VoltGridUiState, metadata: RfqMetadata): String {
        val p = state.activeProfile
        val prof = state.profitability
        val t = state.telemetry

        val root = JSONObject().apply {
            put("schemaVersion", "1.0")
            put("generator", "VoltGrid RO")
            put("rfq", JSONObject().apply {
                put("reference", metadata.rfqReference)
                put("generatedAt", metadata.generatedAtIso)
                put("projectName", metadata.projectName.ifBlank { "${p.title} BESS Installation" })
                put("siteLocation", metadata.siteLocation.ifBlank { "Romania" })
                put("contractorAttention", metadata.contractorName.ifBlank { "Electrical EPC / Installer" })
            })
            put("hardwareSpecification", JSONObject().apply {
                put("profileId", p.id)
                put("category", p.category.label)
                put("title", p.title)
                put("shortSpec", p.shortSpec)
                put("chemistry", p.chemistry)
                put("nameplateCapacityKwh", round2(p.capacityKwh))
                put("tradeableCapacityKwh", round2(prof.tradeableKwh))
                put("backupReserveCapacityKwh", round2(p.reserveKwh(state.socFloorPercent)))
                put("pcsPowerKw", round2(p.pcsKw))
                put("maxQuarterHourEnergyKwh", round2(p.maxQuarterHourKwh))
                put("gridConnectionVoltage", p.voltageLabel)
                put("vppControllerInterface", p.controllerLabel)
                put("footprint", p.footprintLabel)
                put("roundTripEfficiency", p.roundTripEfficiency)
                put("degradationCostRonPerKwh", p.degradationRonPerKwh)
                put("estimatedCapexRon", p.capexRon.roundToInt())
                put("estimatedCapexEur", (p.capexRon / t.eurRonRate.coerceAtLeast(1.0)).roundToInt())
            })
            put("marketAndDispatchRules", JSONObject().apply {
                put("marketModelId", state.marketModel.name)
                put("marketModel", state.marketModel.title)
                put("flexUpliftRate", state.marketModel.flexUpliftRate)
                put("aggregatorFeeRate", state.marketModel.aggregatorFeeRate)
                put("strategyPreset", state.strategyPreset?.label ?: "Custom")
                put("autoAgentEnabled", state.agentEnabled)
                put("autoBuyTriggerRonPerKwh", round2(state.buyTriggerRon))
                put("autoSellTriggerRonPerKwh", round2(state.sellTriggerRon))
                put("backupReserveSocFloorPercent", state.socFloorPercent.roundToInt())
                put("negativePriceGuardEnabled", state.negativePriceGuardEnabled)
                put("negativePriceGuardThresholdRonPerKwh", ArbitrageEngine.NEGATIVE_PRICE_GUARD_RON)
                put("autoTradeEquitiesEnabled", state.autoTradeEquitiesEnabled)
            })
            put("marketTelemetrySnapshot", JSONObject().apply {
                put("eurRonRate", round4(t.eurRonRate))
                put("usdRonRate", round4(t.usdRonRate))
                put("pzuFeedState", t.pzuFeedState.badgeLabel)
                put("sourceNote", t.lastUpdatedLabel)
                put("gridBalanceStatus", t.balanceStatus)
                put("frequencyHz", t.frequencyHz)
                put("voltageV", t.voltageV)
                put("renewableSharePercent", t.renewablePercent)
                put("pzuIntervalCount", state.spotCurve.size)
                put("pzuMinRonPerKwh", round3(state.minSpotRon))
                put("pzuMaxRonPerKwh", round3(state.maxSpotRon))
                put("pzuGrossSpreadRonPerKwh", round3(prof.grossSpreadRonKwh))
                put("currentSlot", state.currentSlot.timeLabel)
                put("currentSpotRonPerKwh", round3(state.currentSlot.priceRonKwh))
                put("currentSpotEurPerMwh", state.currentSlot.priceEurMwh)
                put("hourlySpotCurveRonPerKwh", JSONArray().apply {
                    state.spotCurve.filterIndexed { idx, _ -> idx % 4 == 0 }.forEach { slot ->
                        put(JSONObject().apply {
                            put("time", slot.timeLabel)
                            put("ronPerKwh", round3(slot.priceRonKwh))
                            put("eurPerMwh", slot.priceEurMwh)
                        })
                    }
                })
            })
            put("financialProjection", JSONObject().apply {
                put("operatingDaysPerYear", 335)
                put("netSpreadRonPerKwh", round3(prof.netSpreadRonKwh))
                put("dailyArbitrageMarginRon", round2(prof.dailyArbitrageMarginRon))
                put("dailyPeakShavingRon", round2(prof.dailyPeakShavingRon))
                put("dailyVppFlexUpliftRon", round2(prof.dailyVppUpliftRon))
                put("dailyAggregatorFeeRon", round2(prof.dailyAggregatorFeeRon))
                put("dailyCycleDegradationRon", round2(prof.dailyDegradationRon))
                put("dailyNetReturnRon", round2(prof.dailyNetTotalRon))
                put("monthlyNetReturnRon", prof.monthlyNetReturnRon.roundToInt())
                put("annualNetReturnRon", prof.annualNetReturnRon.roundToInt())
                put("annualYieldPercent", round2(prof.annualYieldPercent))
                put("simplePaybackYears", round1(prof.paybackYears))
            })
            put("anrePassiveProsumerBenchmark", JSONObject().apply {
                put("assumedFixedExportTariffRonPerKwh", 0.48)
                put("passiveAnnualReturnRon", prof.passiveProsumerAnnualRon.roundToInt())
                put("activeDispatchAnnualReturnRon", prof.annualNetReturnRon.roundToInt())
                put("annualUpliftRon", prof.upliftVsPassiveRon.roundToInt())
            })
            put("contractorChecklist", JSONArray(contractorChecklist))
            put(
                "disclaimer",
                "Preliminary BESS sizing & Romania cost estimator. Always verify final DC fusing, 15-min interval demand, and ANRE compliance with a certified electrical engineer."
            )
        }
        return root.toString(2)
    }

    fun writeJson(state: VoltGridUiState, metadata: RfqMetadata, outputStream: OutputStream) {
        outputStream.write(buildJson(state, metadata).toByteArray(Charsets.UTF_8))
        outputStream.flush()
    }

    fun writePdf(state: VoltGridUiState, metadata: RfqMetadata, outputStream: OutputStream) {
        val pageWidth = 595 // A4 width in PostScript points (72 dpi)
        val pageHeight = 842 // A4 height in PostScript points
        val margin = 32f
        val contentWidth = pageWidth - margin * 2

        val pdf = PdfDocument()
        val pageInfo = PdfDocument.PageInfo.Builder(pageWidth, pageHeight, 1).create()
        val page = pdf.startPage(pageInfo)
        val canvas = page.canvas

        // Palette tuned for crisp printability & screen reading
        val obsidian = Color.parseColor("#0B0F14")
        val slateCard = Color.parseColor("#F5F7FA")
        val slateBorder = Color.parseColor("#D5DDE7")
        val inkDark = Color.parseColor("#0F172A")
        val inkMuted = Color.parseColor("#475569")
        val amber = Color.parseColor("#D99B00")
        val amberBright = Color.parseColor("#F5B700")
        val emerald = Color.parseColor("#059669")
        val emeraldBg = Color.parseColor("#ECFDF5")
        val emeraldBorder = Color.parseColor("#A7F3D0")
        val coral = Color.parseColor("#E11D48")
        val cyan = Color.parseColor("#0284C7")

        val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }
        val strokePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE }

        fun textPaint(
            size: Float,
            color: Int = inkDark,
            bold: Boolean = false,
            mono: Boolean = false,
            align: Paint.Align = Paint.Align.LEFT
        ) = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = size
            this.color = color
            typeface = Typeface.create(
                if (mono) Typeface.MONOSPACE else Typeface.SANS_SERIF,
                if (bold) Typeface.BOLD else Typeface.NORMAL
            )
            textAlign = align
        }

        // White page backdrop
        fillPaint.color = Color.WHITE
        canvas.drawRect(0f, 0f, pageWidth.toFloat(), pageHeight.toFloat(), fillPaint)

        // Header banner
        val headerHeight = 88f
        fillPaint.color = obsidian
        canvas.drawRect(0f, 0f, pageWidth.toFloat(), headerHeight, fillPaint)
        fillPaint.color = amberBright
        canvas.drawRect(0f, headerHeight - 4f, pageWidth.toFloat(), headerHeight, fillPaint)

        canvas.drawText("VOLTGRID RO", margin, 36f, textPaint(20f, Color.WHITE, bold = true))
        canvas.drawText(
            "REQUEST FOR QUOTATION · BESS ARBITRAGE & TECHNICAL SPEC",
            margin,
            54f,
            textPaint(8.5f, amberBright, bold = true)
        )
        canvas.drawText(
            "Romania · OPCOM 15-min PZU Spot Model & YellowBox Modbus Dispatch",
            margin,
            70f,
            textPaint(8.5f, Color.parseColor("#CBD5E1"))
        )

        canvas.drawText(
            "REF: ${metadata.rfqReference}",
            pageWidth - margin,
            34f,
            textPaint(9.5f, amberBright, bold = true, mono = true, align = Paint.Align.RIGHT)
        )
        canvas.drawText(
            metadata.generatedAtDisplay,
            pageWidth - margin,
            50f,
            textPaint(8f, Color.parseColor("#CBD5E1"), mono = true, align = Paint.Align.RIGHT)
        )
        canvas.drawText(
            "EUR/RON ${formatNum(state.telemetry.eurRonRate, 4)}",
            pageWidth - margin,
            66f,
            textPaint(8f, Color.parseColor("#94A3B8"), mono = true, align = Paint.Align.RIGHT)
        )

        var y = headerHeight + 14f

        // Metadata strip
        val metaRect = RectF(margin, y, pageWidth - margin, y + 36f)
        fillPaint.color = slateCard
        canvas.drawRoundRect(metaRect, 6f, 6f, fillPaint)
        strokePaint.color = slateBorder
        strokePaint.strokeWidth = 0.8f
        canvas.drawRoundRect(metaRect, 6f, 6f, strokePaint)

        val projectTitle = metadata.projectName.ifBlank { "${state.activeProfile.title} BESS Installation" }
        val location = metadata.siteLocation.ifBlank { "Romania" }
        val contractor = metadata.contractorName.ifBlank { "Electrical EPC / Installer" }
        val colW = contentWidth / 3f
        drawMetaCell(canvas, margin + 10f, y + 13f, "PROJECT / SITE", projectTitle, colW - 14f, inkMuted, inkDark)
        drawMetaCell(canvas, margin + colW + 6f, y + 13f, "LOCATION", location, colW - 12f, inkMuted, inkDark)
        drawMetaCell(canvas, margin + colW * 2f + 4f, y + 13f, "PREPARED FOR", contractor, colW - 14f, inkMuted, inkDark)

        y += 48f

        // Two-column specs: 01 Hardware BESS & 02 Market / Dispatch Rules
        val gap = 12f
        val halfW = (contentWidth - gap) / 2f
        val boxH = 194f
        val p = state.activeProfile
        val prof = state.profitability

        val hwRect = RectF(margin, y, margin + halfW, y + boxH)
        fillPaint.color = slateCard
        canvas.drawRoundRect(hwRect, 6f, 6f, fillPaint)
        canvas.drawRoundRect(hwRect, 6f, 6f, strokePaint)
        canvas.drawText("01. HARDWARE BESS SPECIFICATION", margin + 10f, y + 17f, textPaint(8.5f, amber, bold = true))

        val eurCapex = p.capexRon / state.telemetry.eurRonRate.coerceAtLeast(1.0)
        val hwRows = listOf(
            "System Profile" to p.title,
            "Category" to p.category.label,
            "Nameplate / PCS" to p.shortSpec,
            "Tradeable Window" to "${formatNum(prof.tradeableKwh, 1)} kWh",
            "Max 15-min Step" to "${formatNum(p.maxQuarterHourKwh, 2)} kWh",
            "Grid Voltage" to p.voltageLabel,
            "Round-Trip Eff." to "${(p.roundTripEfficiency * 100).roundToInt()}%",
            "Est. Capex (RON)" to "${formatNum(p.capexRon, 0)} RON",
            "Est. Capex (EUR)" to "~${formatNum(eurCapex, 0)} EUR"
        )
        var rowY = y + 34f
        hwRows.forEach { (k, v) ->
            drawKeyValueRow(canvas, margin + 10f, margin + halfW - 10f, rowY, k, v, inkMuted, inkDark)
            rowY += 15.5f
        }
        canvas.drawText(
            ellipsize("Controller: ${p.controllerLabel}", textPaint(6.8f, inkMuted), halfW - 20f),
            margin + 10f,
            y + boxH - 16f,
            textPaint(6.8f, inkMuted)
        )
        canvas.drawText(
            ellipsize("Footprint: ${p.footprintLabel}", textPaint(6.8f, inkMuted), halfW - 20f),
            margin + 10f,
            y + boxH - 6.5f,
            textPaint(6.8f, inkMuted)
        )

        val rightX = margin + halfW + gap
        val ruleRect = RectF(rightX, y, rightX + halfW, y + boxH)
        fillPaint.color = slateCard
        canvas.drawRoundRect(ruleRect, 6f, 6f, fillPaint)
        canvas.drawRoundRect(ruleRect, 6f, 6f, strokePaint)
        canvas.drawText("02. MARKET & DISPATCH RULES", rightX + 10f, y + 17f, textPaint(8.5f, cyan, bold = true))

        val ruleRows = listOf(
            "Market Model" to state.marketModel.title,
            "Strategy Preset" to (state.strategyPreset?.label ?: "Custom"),
            "Auto-Buy Trigger" to "≤ ${formatNum(state.buyTriggerRon, 2)} RON/kWh",
            "Auto-Sell Trigger" to "≥ ${formatNum(state.sellTriggerRon, 2)} RON/kWh",
            "Reserve SoC Floor" to "${state.socFloorPercent.roundToInt()}% (${formatNum(p.reserveKwh(state.socFloorPercent), 1)} kWh)",
            "Neg-Price Guard" to if (state.negativePriceGuardEnabled) "ON (≤ 0.05 RON)" else "OFF",
            "VPP Flex Uplift" to "+${(state.marketModel.flexUpliftRate * 100).roundToInt()}%",
            "Aggregator Share" to "${(state.marketModel.aggregatorFeeRate * 100).roundToInt()}%",
            "PZU 24h Spread" to "${formatNum(prof.grossSpreadRonKwh, 3)} RON/kWh"
        )
        rowY = y + 34f
        ruleRows.forEach { (k, v) ->
            drawKeyValueRow(canvas, rightX + 10f, rightX + halfW - 10f, rowY, k, v, inkMuted, inkDark)
            rowY += 15.5f
        }
        canvas.drawText(
            ellipsize("Range: ${formatNum(state.minSpotRon, 3)} – ${formatNum(state.maxSpotRon, 3)} RON/kWh", textPaint(6.8f, inkMuted), halfW - 20f),
            rightX + 10f,
            y + boxH - 16f,
            textPaint(6.8f, inkMuted)
        )
        canvas.drawText(
            ellipsize("Feed: ${state.telemetry.lastUpdatedLabel}", textPaint(6.8f, inkMuted), halfW - 20f),
            rightX + 10f,
            y + boxH - 6.5f,
            textPaint(6.8f, inkMuted)
        )

        y += boxH + 14f

        // 03. Embedded 24-Hour OPCOM PZU Curve Chart
        val chartBoxH = 114f
        val chartBox = RectF(margin, y, pageWidth - margin, y + chartBoxH)
        fillPaint.color = Color.WHITE
        canvas.drawRoundRect(chartBox, 6f, 6f, fillPaint)
        canvas.drawRoundRect(chartBox, 6f, 6f, strokePaint)
        canvas.drawText(
            "03. 24-HOUR ROMANIAN DAY-AHEAD SPOT (PZU) CURVE & TRIGGERS",
            margin + 10f,
            y + 16f,
            textPaint(8.5f, inkDark, bold = true)
        )
        canvas.drawText(
            "Min ${formatNum(state.minSpotRon, 3)} · Max ${formatNum(state.maxSpotRon, 3)} RON/kWh",
            pageWidth - margin - 10f,
            y + 16f,
            textPaint(7.5f, inkMuted, mono = true, align = Paint.Align.RIGHT)
        )
        drawPdfPzuChart(
            canvas = canvas,
            state = state,
            plotRect = RectF(margin + 36f, y + 25f, pageWidth - margin - 14f, y + chartBoxH - 19f),
            spotColor = amber,
            buyColor = emerald,
            sellColor = coral,
            gridColor = slateBorder,
            labelColor = inkMuted
        )

        y += chartBoxH + 14f

        // 04. Financial Projection Table (335 operating days)
        val finBoxH = 176f
        val finRect = RectF(margin, y, pageWidth - margin, y + finBoxH)
        fillPaint.color = Color.WHITE
        canvas.drawRoundRect(finRect, 6f, 6f, fillPaint)
        canvas.drawRoundRect(finRect, 6f, 6f, strokePaint)
        canvas.drawText(
            "04. PROJECTED ARBITRAGE PROFITABILITY & PAYBACK (335 OPERATING DAYS / YEAR)",
            margin + 10f,
            y + 17f,
            textPaint(8.5f, emerald, bold = true)
        )

        val finRows = listOf(
            Triple("Net arbitrage spread (after losses, fees & degradation)", "${formatNum(prof.netSpreadRonKwh, 3)} RON/kWh", inkDark),
            Triple("Daily energy arbitrage margin", "${formatSignedRon(prof.dailyArbitrageMarginRon, 2)}/day", emerald),
            Triple("Evening peak-shaving contribution", "${formatSignedRon(prof.dailyPeakShavingRon, 2)}/day", emerald),
            Triple("YellowGrid VPP balancing uplift (+${(state.marketModel.flexUpliftRate * 100).roundToInt()}% flex)", "${formatSignedRon(prof.dailyVppUpliftRon, 2)}/day", if (prof.dailyVppUpliftRon > 0) cyan else inkMuted),
            Triple("VPP aggregator service share (${(state.marketModel.aggregatorFeeRate * 100).roundToInt()}%)", "${formatSignedRon(prof.dailyAggregatorFeeRon, 2)}/day", if (prof.dailyAggregatorFeeRon < 0) coral else inkMuted),
            Triple("LiFePO₄ cycle degradation (0.11 RON/kWh)", "${formatSignedRon(prof.dailyDegradationRon, 2)}/day", coral),
            Triple("Net daily projected cashflow", "${formatSignedRon(prof.dailyNetTotalRon, 2)}/day", inkDark)
        )
        var fy = y + 32f
        finRows.forEachIndexed { idx, (label, value, color) ->
            if (idx % 2 == 0) {
                fillPaint.color = slateCard
                canvas.drawRect(margin + 6f, fy - 10f, pageWidth - margin - 6f, fy + 4.5f, fillPaint)
            }
            canvas.drawText(label, margin + 12f, fy, textPaint(8f, inkMuted, bold = idx == finRows.lastIndex))
            canvas.drawText(value, pageWidth - margin - 12f, fy, textPaint(8f, color, bold = true, mono = true, align = Paint.Align.RIGHT))
            fy += 15f
        }

        // Highlighted Net Annual Return & ROI summary ribbon
        val totalRect = RectF(margin + 8f, y + finBoxH - 36f, pageWidth - margin - 8f, y + finBoxH - 7f)
        fillPaint.color = emeraldBg
        canvas.drawRoundRect(totalRect, 5f, 5f, fillPaint)
        strokePaint.color = emeraldBorder
        canvas.drawRoundRect(totalRect, 5f, 5f, strokePaint)
        strokePaint.color = slateBorder

        canvas.drawText(
            "PROJECTED NET ANNUAL RETURN: ${formatSignedRon(prof.annualNetReturnRon, 0)}/yr  (~${formatNum(prof.monthlyNetReturnRon, 0)} RON/mo)",
            margin + 16f,
            totalRect.centerY() + 3f,
            textPaint(8.8f, emerald, bold = true, mono = true)
        )
        canvas.drawText(
            "YIELD: ${formatNum(prof.annualYieldPercent, 1)}%/yr · PAYBACK: ~${formatNum(prof.paybackYears, 1)} yrs",
            pageWidth - margin - 16f,
            totalRect.centerY() + 3f,
            textPaint(8.2f, inkDark, bold = true, mono = true, align = Paint.Align.RIGHT)
        )

        y += finBoxH + 12f

        // 05. Active Dispatch vs Passive ANRE Prosumer Benchmark
        val benchH = 66f
        val benchRect = RectF(margin, y, pageWidth - margin, y + benchH)
        fillPaint.color = slateCard
        canvas.drawRoundRect(benchRect, 6f, 6f, fillPaint)
        canvas.drawRoundRect(benchRect, 6f, 6f, strokePaint)
        canvas.drawText(
            "05. BENCHMARK VS. PASSIVE ANRE PROSUMER EXPORT (~0.48 RON/kWh)",
            margin + 10f,
            y + 15f,
            textPaint(8f, inkDark, bold = true)
        )
        canvas.drawText(
            "${formatSignedRon(prof.upliftVsPassiveRon, 0)}/yr UPLIFT",
            pageWidth - margin - 10f,
            y + 15f,
            textPaint(8f, emerald, bold = true, mono = true, align = Paint.Align.RIGHT)
        )

        val maxBench = maxOf(prof.annualNetReturnRon, prof.passiveProsumerAnnualRon, 1.0)
        val barLeft = margin + 175f
        val barRight = pageWidth - margin - 88f
        val barSpan = (barRight - barLeft).coerceAtLeast(80f)

        val activeW = ((prof.annualNetReturnRon / maxBench).toFloat().coerceIn(0.05f, 1f)) * barSpan
        canvas.drawText("${state.marketModel.title} (Modbus)", margin + 10f, y + 34f, textPaint(7.6f, inkDark, bold = true))
        fillPaint.color = slateBorder
        canvas.drawRoundRect(RectF(barLeft, y + 26.5f, barRight, y + 35.5f), 3f, 3f, fillPaint)
        fillPaint.color = amber
        canvas.drawRoundRect(RectF(barLeft, y + 26.5f, barLeft + activeW, y + 35.5f), 3f, 3f, fillPaint)
        canvas.drawText("${formatNum(prof.annualNetReturnRon, 0)} RON/yr", pageWidth - margin - 10f, y + 34f, textPaint(7.6f, inkDark, bold = true, mono = true, align = Paint.Align.RIGHT))

        val passiveW = ((prof.passiveProsumerAnnualRon / maxBench).toFloat().coerceIn(0.05f, 1f)) * barSpan
        canvas.drawText("Passive ANRE Fixed Export", margin + 10f, y + 52f, textPaint(7.6f, inkMuted))
        fillPaint.color = slateBorder
        canvas.drawRoundRect(RectF(barLeft, y + 44.5f, barRight, y + 53.5f), 3f, 3f, fillPaint)
        fillPaint.color = inkMuted
        canvas.drawRoundRect(RectF(barLeft, y + 44.5f, barLeft + passiveW, y + 53.5f), 3f, 3f, fillPaint)
        canvas.drawText("${formatNum(prof.passiveProsumerAnnualRon, 0)} RON/yr", pageWidth - margin - 10f, y + 52f, textPaint(7.6f, inkMuted, mono = true, align = Paint.Align.RIGHT))

        y += benchH + 12f

        // 06. Electrical Contractor Verification Checklist
        canvas.drawText(
            "06. ELECTRICAL CONTRACTOR PRE-COMMISSIONING CHECKLIST",
            margin,
            y + 10f,
            textPaint(8f, inkDark, bold = true)
        )
        y += 22f
        val checkPaint = textPaint(7.3f, inkMuted)
        contractorChecklist.forEach { item ->
            strokePaint.color = inkMuted
            strokePaint.strokeWidth = 0.8f
            canvas.drawRect(margin + 2f, y - 6.5f, margin + 8.5f, y, strokePaint)
            canvas.drawText(item, margin + 14f, y, checkPaint)
            y += 12.2f
        }

        // Footer disclaimer
        val footerY = pageHeight - 28f
        strokePaint.color = slateBorder
        canvas.drawLine(margin, footerY - 10f, pageWidth - margin, footerY - 10f, strokePaint)
        canvas.drawText(
            "Preliminary BESS sizing & Romania cost estimator. Verify final DC fusing, 15-min interval demand, and ANRE compliance with a certified electrical engineer.",
            margin,
            footerY + 2f,
            textPaint(6.6f, inkMuted)
        )
        canvas.drawText(
            "Page 1 / 1",
            pageWidth - margin,
            footerY + 2f,
            textPaint(6.8f, inkMuted, mono = true, align = Paint.Align.RIGHT)
        )

        pdf.finishPage(page)
        try {
            pdf.writeTo(outputStream)
            outputStream.flush()
        } finally {
            pdf.close()
        }
    }

    fun writeShareableTempUri(
        context: Context,
        state: VoltGridUiState,
        metadata: RfqMetadata,
        format: RfqExportFormat
    ): android.net.Uri {
        val dir = File(context.cacheDir, "rfq_exports").apply { mkdirs() }
        // Clean stale exports beyond the latest few files
        dir.listFiles()?.sortedByDescending { it.lastModified() }?.drop(5)?.forEach { it.delete() }
        val file = File(dir, suggestedFileName(state, metadata, format))
        FileOutputStream(file).use { out ->
            when (format) {
                RfqExportFormat.PDF -> writePdf(state, metadata, out)
                RfqExportFormat.JSON -> writeJson(state, metadata, out)
            }
        }
        return FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
    }

    private fun drawPdfPzuChart(
        canvas: Canvas,
        state: VoltGridUiState,
        plotRect: RectF,
        spotColor: Int,
        buyColor: Int,
        sellColor: Int,
        gridColor: Int,
        labelColor: Int
    ) {
        val curve = state.spotCurve
        if (curve.size < 2) return
        val yMin = (minOf(state.minSpotRon, state.buyTriggerRon) - 0.15).coerceAtMost(0.50)
        val yMax = (maxOf(state.maxSpotRon, state.sellTriggerRon) + 0.18).coerceAtLeast(yMin + 0.5)
        val yMid = (yMin + yMax) / 2.0

        fun xFor(i: Int): Float = plotRect.left + (i.toFloat() / curve.lastIndex) * plotRect.width()
        fun yFor(v: Double): Float {
            val norm = ((v - yMin) / (yMax - yMin)).toFloat().coerceIn(0f, 1f)
            return plotRect.bottom - norm * plotRect.height()
        }

        val gridPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = gridColor
            style = Paint.Style.STROKE
            strokeWidth = 0.7f
        }
        val labelPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = labelColor
            textSize = 6.6f
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.NORMAL)
            textAlign = Paint.Align.RIGHT
        }

        listOf(yMax to plotRect.top, yMid to plotRect.centerY(), yMin to plotRect.bottom).forEach { (valNum, py) ->
            canvas.drawLine(plotRect.left, py, plotRect.right, py, gridPaint)
            canvas.drawText(formatNum(valNum, 2), plotRect.left - 4f, py + 2.5f, labelPaint)
        }

        val dashPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = 0.9f
            pathEffect = DashPathEffect(floatArrayOf(4f, 3f), 0f)
        }
        dashPaint.color = buyColor
        val buyY = yFor(state.buyTriggerRon)
        canvas.drawLine(plotRect.left, buyY, plotRect.right, buyY, dashPaint)

        dashPaint.color = sellColor
        val sellY = yFor(state.sellTriggerRon)
        canvas.drawLine(plotRect.left, sellY, plotRect.right, sellY, dashPaint)

        val linePath = Path()
        val fillPath = Path()
        curve.forEachIndexed { idx, slot ->
            val x = xFor(idx)
            val y = yFor(slot.priceRonKwh)
            if (idx == 0) {
                linePath.moveTo(x, y)
                fillPath.moveTo(x, plotRect.bottom)
                fillPath.lineTo(x, y)
            } else {
                linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
        }
        fillPath.lineTo(plotRect.right, plotRect.bottom)
        fillPath.close()

        val areaPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.argb(38, Color.red(spotColor), Color.green(spotColor), Color.blue(spotColor))
            style = Paint.Style.FILL
        }
        canvas.drawPath(fillPath, areaPaint)

        val linePaint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = spotColor
            style = Paint.Style.STROKE
            strokeWidth = 1.8f
            strokeCap = Paint.Cap.ROUND
            strokeJoin = Paint.Join.ROUND
        }
        canvas.drawPath(linePath, linePaint)

        // X-axis ticks
        labelPaint.textAlign = Paint.Align.CENTER
        listOf(0 to "00:00", 24 to "06:00", 48 to "12:00", 72 to "18:00", 95 to "23:45").forEach { (idx, lbl) ->
            canvas.drawText(lbl, xFor(idx), plotRect.bottom + 10.5f, labelPaint)
        }
    }

    private fun drawMetaCell(
        canvas: Canvas,
        x: Float,
        y: Float,
        label: String,
        value: String,
        maxWidth: Float,
        labelColor: Int,
        valueColor: Int
    ) {
        val lp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 6.5f
            color = labelColor
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        val vp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 8.5f
            color = valueColor
            typeface = Typeface.create(Typeface.SANS_SERIF, Typeface.BOLD)
        }
        canvas.drawText(label, x, y, lp)
        canvas.drawText(ellipsize(value, vp, maxWidth), x, y + 13.5f, vp)
    }

    private fun drawKeyValueRow(
        canvas: Canvas,
        left: Float,
        right: Float,
        y: Float,
        key: String,
        value: String,
        keyColor: Int,
        valueColor: Int
    ) {
        val kp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 7.6f
            color = keyColor
        }
        val vp = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            textSize = 7.6f
            color = valueColor
            typeface = Typeface.create(Typeface.MONOSPACE, Typeface.BOLD)
            textAlign = Paint.Align.RIGHT
        }
        canvas.drawText(key, left, y, kp)
        canvas.drawText(value, right, y, vp)
    }

    private fun ellipsize(text: String, paint: Paint, maxWidth: Float): String {
        if (paint.measureText(text) <= maxWidth) return text
        var end = text.length
        while (end > 1 && paint.measureText(text.substring(0, end) + "…") > maxWidth) {
            end--
        }
        return text.substring(0, end) + "…"
    }

    private fun formatNum(value: Double, decimals: Int): String {
        val fmt = when (decimals) {
            0 -> "%,.0f"
            1 -> "%,.1f"
            3 -> "%,.3f"
            4 -> "%,.4f"
            else -> "%,.2f"
        }
        return String.format(Locale.US, fmt, value)
    }

    private fun formatSignedRon(value: Double, decimals: Int): String {
        val sign = if (value >= 0.0) "+" else "-"
        return "$sign${formatNum(abs(value), decimals)} RON"
    }

    private fun round1(v: Double): Double = (v * 10.0).roundToInt() / 10.0
    private fun round2(v: Double): Double = (v * 100.0).roundToInt() / 100.0
    private fun round3(v: Double): Double = (v * 1000.0).roundToInt() / 1000.0
    private fun round4(v: Double): Double = (v * 10000.0).roundToInt() / 10000.0
}
