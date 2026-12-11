package com.example.ui.screens

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CompareArrows
import androidx.compose.material.icons.outlined.ReceiptLong
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import com.example.data.ArbitrageEngine
import com.example.data.InstrumentType
import com.example.data.LedgerEntry
import com.example.data.TradeAction
import com.example.data.VoltGridUiState
import com.example.ui.Formatters
import com.example.ui.components.EngineeringDisclaimerCard
import com.example.ui.components.StatusPill
import com.example.ui.components.TerminalCard
import com.example.ui.theme.TelemetryStyles

private enum class LedgerFilter(val label: String) {
    ALL("All"),
    PZU("PZU Grid"),
    EQUITY("Equities"),
    BUY("BUY"),
    SELL("SELL")
}

@Composable
fun ProfitLedgerScreen(
    state: VoltGridUiState,
    modifier: Modifier = Modifier
) {
    var ledgerFilter by rememberSaveable { mutableStateOf(LedgerFilter.ALL) }

    val filteredLedger = state.ledger.filter { entry ->
        when (ledgerFilter) {
            LedgerFilter.ALL -> true
            LedgerFilter.PZU -> entry.instrumentType == InstrumentType.PZU_GRID
            LedgerFilter.EQUITY -> entry.instrumentType == InstrumentType.EQUITY
            LedgerFilter.BUY -> entry.side == TradeAction.BUY
            LedgerFilter.SELL -> entry.side == TradeAction.SELL
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                Text(
                    text = "Profitability & Execution Ledger",
                    style = MaterialTheme.typography.headlineSmall,
                    color = MaterialTheme.colorScheme.onBackground
                )
                Text(
                    text = "Calculated on ${ArbitrageEngine.formatKwhCompact(state.activeProfile.capacityKwh)} BESS (${Formatters.number(state.profitability.tradeableKwh, 1)} kWh tradeable above ${state.socFloorPercent.toInt()}% floor).",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // BESS Arbitrage Profitability & Payback Impact
        item {
            ProfitabilityBreakdownCard(state = state)
        }

        // Interactive 10-Year Cumulative Cash Flow & Payback Graph
        item {
            TenYearCashFlowCard(state = state)
        }

        // YellowGrid RO VPP vs Passive ANRE Prosumer Benchmark
        item {
            PassiveProsumerBenchmarkCard(state = state)
        }

        // Execution Ledger Header & Filter Bar
        item {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Autonomous Agent Execution Ledger",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onBackground
                        )
                        Text(
                            text = "Automated & manual buy/sell orders across PZU grid & equities",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    StatusPill(
                        text = "${state.ledger.size} entries",
                        color = MaterialTheme.colorScheme.primary
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    LedgerFilter.entries.forEach { f ->
                        val selected = ledgerFilter == f
                        Row(
                            modifier = Modifier
                                .defaultMinSize(minHeight = 36.dp)
                                .testTag("ledger_filter_${f.name.lowercase()}")
                                .clip(RoundedCornerShape(9.dp))
                                .background(
                                    if (selected) MaterialTheme.colorScheme.primaryContainer
                                    else MaterialTheme.colorScheme.surfaceContainerHigh
                                )
                                .border(
                                    1.dp,
                                    if (selected) MaterialTheme.colorScheme.primary
                                    else MaterialTheme.colorScheme.outlineVariant,
                                    RoundedCornerShape(9.dp)
                                )
                                .clickable { ledgerFilter = f }
                                .padding(horizontal = 12.dp, vertical = 7.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = f.label,
                                style = MaterialTheme.typography.labelMedium,
                                color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }
        }

        if (filteredLedger.isEmpty()) {
            item {
                TerminalCard(contentPadding = PaddingValues(24.dp)) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.ReceiptLong,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(30.dp)
                        )
                        Text(
                            text = "No matching executions",
                            style = MaterialTheme.typography.titleSmall,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Trigger a Buy/Sell override or run a 24h cycle to log new fills.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filteredLedger, key = { it.id }) { entry ->
                LedgerRowCard(entry = entry)
            }
        }

        item {
            EngineeringDisclaimerCard()
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun ProfitabilityBreakdownCard(state: VoltGridUiState) {
    val prof = state.profitability
    val yieldBar by animateFloatAsState(
        targetValue = (prof.annualYieldPercent / 35.0).toFloat().coerceIn(0.06f, 1f),
        label = "yield_bar"
    )

    TerminalCard(
        accentTopColor = MaterialTheme.colorScheme.secondary,
        contentPadding = PaddingValues(14.dp)
    ) {
        Text(
            text = "BESS Arbitrage Profitability & Payback",
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(10.dp))

        ProfitLine(
            label = "Net spread (after losses, fees & deg.)",
            value = "${Formatters.number(prof.netSpreadRonKwh, 3)} RON/kWh",
            valueColor = MaterialTheme.colorScheme.onSurface
        )
        ProfitLine(
            label = "Daily energy arbitrage margin",
            value = "${Formatters.ron(prof.dailyArbitrageMarginRon, 2, signed = true)}/day",
            valueColor = MaterialTheme.colorScheme.secondary
        )
        ProfitLine(
            label = "Evening peak-shaving contribution",
            value = "${Formatters.ron(prof.dailyPeakShavingRon, 2, signed = true)}/day",
            valueColor = MaterialTheme.colorScheme.secondary
        )
        ProfitLine(
            label = "YellowGrid VPP balancing uplift (+18% flex)",
            value = "${Formatters.ron(prof.dailyVppUpliftRon, 2, signed = true)}/day",
            valueColor = if (prof.dailyVppUpliftRon > 0.0) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
        )
        ProfitLine(
            label = "VPP aggregator service share (10%)",
            value = "${Formatters.ron(prof.dailyAggregatorFeeRon, 2, signed = true)}/day",
            valueColor = if (prof.dailyAggregatorFeeRon < 0.0) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant
        )
        ProfitLine(
            label = "LiFePO₄ cycle degradation (0.11 RON/kWh)",
            value = "${Formatters.ron(prof.dailyDegradationRon, 2, signed = true)}/day",
            valueColor = MaterialTheme.colorScheme.error
        )

        Spacer(modifier = Modifier.height(8.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(MaterialTheme.colorScheme.secondary.copy(alpha = 0.10f))
                .border(1.dp, MaterialTheme.colorScheme.secondary.copy(alpha = 0.30f), RoundedCornerShape(10.dp))
                .padding(12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = "Projected net annual return",
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Text(
                    text = "335 days · ~${Formatters.ron(prof.monthlyNetReturnRon, 0)}/mo",
                    style = TelemetryStyles.microMono,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Text(
                text = "${Formatters.ron(prof.annualNetReturnRon, 0, signed = true)}/yr",
                style = TelemetryStyles.kpiMedium,
                color = MaterialTheme.colorScheme.secondary,
                fontWeight = FontWeight.Bold
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = "Annual return vs ${Formatters.ron(state.activeProfile.capexRon, 0)} capex",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                text = "${Formatters.number(prof.annualYieldPercent, 0)}% / yr (~${Formatters.number(prof.paybackYears, 1)} yrs)",
                style = TelemetryStyles.microMono,
                color = MaterialTheme.colorScheme.primary,
                fontWeight = FontWeight.Bold
            )
        }
        Spacer(modifier = Modifier.height(6.dp))
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(6.dp)
                .clip(RoundedCornerShape(3.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(yieldBar)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(3.dp))
                    .background(MaterialTheme.colorScheme.primary)
            )
        }
    }
}

@Composable
private fun TenYearCashFlowCard(state: VoltGridUiState) {
    val projection = remember(state.activeProfile, state.profitability) {
        ArbitrageEngine.computeTenYearCashFlow(state.activeProfile, state.profitability)
    }
    var selectedYear by rememberSaveable { mutableIntStateOf(10) }
    var showPassiveLine by rememberSaveable { mutableStateOf(true) }

    val focusPoint = projection.points.getOrElse(selectedYear.coerceIn(0, 10)) {
        projection.points.last()
    }
    val breakEvenText = projection.breakEvenYear?.let {
        "Payback Yr ${Formatters.number(it, 1)}"
    } ?: "> 10 yrs"
    val breakEvenColor = if (projection.breakEvenYear != null) {
        MaterialTheme.colorScheme.primary
    } else {
        MaterialTheme.colorScheme.error
    }

    TerminalCard(
        accentTopColor = MaterialTheme.colorScheme.tertiary,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Top
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier.weight(1f).padding(end = 8.dp)
            ) {
                Icon(
                    imageVector = Icons.Outlined.Timeline,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.tertiary,
                    modifier = Modifier.size(19.dp)
                )
                Column {
                    Text(
                        text = "10-Year Cumulative Cash Flow",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "Includes 1.8%/yr LFP fade · Drag or tap any year",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            StatusPill(text = breakEvenText, color = breakEvenColor)
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Scrubbed year detail banner
        val cumColor = if (focusPoint.cumulativeActiveRon >= 0.0) {
            MaterialTheme.colorScheme.secondary
        } else {
            MaterialTheme.colorScheme.error
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(9.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(9.dp))
                .padding(horizontal = 11.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column {
                Text(
                    text = if (focusPoint.year == 0) {
                        "Year 0 · Initial Capex"
                    } else {
                        "Year ${focusPoint.year} · SoH ${Formatters.number(focusPoint.retentionPercent, 1)}%"
                    },
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Text(
                    text = if (focusPoint.year == 0) {
                        "Turnkey equipment & PCS outlay"
                    } else {
                        "Annual net: ${Formatters.ron(focusPoint.annualActiveRon, 0, signed = true)}"
                    },
                    style = TelemetryStyles.microMono,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(
                    text = Formatters.ron(focusPoint.cumulativeActiveRon, 0, signed = true),
                    style = TelemetryStyles.tableValue,
                    color = cumColor,
                    fontWeight = FontWeight.Bold
                )
                if (showPassiveLine) {
                    Text(
                        text = "ANRE: ${formatCompactRon(focusPoint.cumulativePassiveRon, signed = true)}",
                        style = TelemetryStyles.microMono,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(10.dp))

        CumulativeCashFlowCanvas(
            projection = projection,
            selectedYear = selectedYear,
            showPassiveLine = showPassiveLine,
            onSelectYear = { selectedYear = it }
        )

        Spacer(modifier = Modifier.height(10.dp))

        // Legend + Passive ANRE curve toggle
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                CashFlowLegendChip(color = MaterialTheme.colorScheme.error, label = "Recovery")
                CashFlowLegendChip(color = MaterialTheme.colorScheme.secondary, label = "Net Profit")
                CashFlowLegendChip(color = MaterialTheme.colorScheme.primary, label = "Break-even")
            }
            Row(
                modifier = Modifier
                    .defaultMinSize(minHeight = 32.dp)
                    .testTag("toggle_passive_cashflow_line")
                    .clip(RoundedCornerShape(8.dp))
                    .background(
                        if (showPassiveLine) MaterialTheme.colorScheme.tertiaryContainer.copy(alpha = 0.7f)
                        else MaterialTheme.colorScheme.surfaceContainerHigh
                    )
                    .border(
                        1.dp,
                        if (showPassiveLine) MaterialTheme.colorScheme.tertiary
                        else MaterialTheme.colorScheme.outlineVariant,
                        RoundedCornerShape(8.dp)
                    )
                    .clickable { showPassiveLine = !showPassiveLine }
                    .padding(horizontal = 8.dp, vertical = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(width = 10.dp, height = 2.dp)
                        .background(MaterialTheme.colorScheme.tertiary)
                )
                Text(
                    text = "ANRE",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (showPassiveLine) MaterialTheme.colorScheme.tertiary else MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        Spacer(modifier = Modifier.height(10.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(modifier = Modifier.height(10.dp))

        // 3-metric summary footer
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            CashFlowFooterStat(
                label = "Initial Capex",
                value = formatCompactRon(-state.activeProfile.capexRon, signed = true),
                valueColor = MaterialTheme.colorScheme.error,
                modifier = Modifier.weight(1f)
            )
            CashFlowFooterStat(
                label = "Year 10 Net",
                value = formatCompactRon(projection.year10NetRon, signed = true),
                valueColor = if (projection.year10NetRon >= 0.0) {
                    MaterialTheme.colorScheme.secondary
                } else {
                    MaterialTheme.colorScheme.error
                },
                modifier = Modifier.weight(1f)
            )
            CashFlowFooterStat(
                label = "10-Yr ROI",
                value = Formatters.percent(projection.year10RoiPercent, decimals = 0, signed = true),
                valueColor = if (projection.year10RoiPercent >= 0.0) {
                    MaterialTheme.colorScheme.primary
                } else {
                    MaterialTheme.colorScheme.error
                },
                modifier = Modifier.weight(1f)
            )
        }
    }
}

@Composable
private fun CumulativeCashFlowCanvas(
    projection: ArbitrageEngine.TenYearProjection,
    selectedYear: Int,
    showPassiveLine: Boolean,
    onSelectYear: (Int) -> Unit
) {
    val points = projection.points
    if (points.size < 2) return

    val profitColor = MaterialTheme.colorScheme.secondary
    val recoveryColor = MaterialTheme.colorScheme.error
    val breakEvenColor = MaterialTheme.colorScheme.primary
    val passiveColor = MaterialTheme.colorScheme.tertiary
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val zeroLineColor = MaterialTheme.colorScheme.outline
    val surfaceBg = MaterialTheme.colorScheme.surface
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant

    val allValues = buildList {
        points.forEach {
            add(it.cumulativeActiveRon)
            if (showPassiveLine) add(it.cumulativePassiveRon)
        }
        add(0.0)
    }
    val rawMin = allValues.minOrNull() ?: -10_000.0
    val rawMax = allValues.maxOrNull() ?: 10_000.0
    val span = (rawMax - rawMin).coerceAtLeast(1000.0)
    val yMin = rawMin - span * 0.10
    val yMax = rawMax + span * 0.12

    Column(modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(216.dp)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(48.dp)
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(formatCompactRon(yMax), style = TelemetryStyles.microMono, color = labelColor, maxLines = 1)
                Text(formatCompactRon((yMin + yMax) / 2.0), style = TelemetryStyles.microMono, color = labelColor, maxLines = 1)
                Text(formatCompactRon(yMin), style = TelemetryStyles.microMono, color = labelColor, maxLines = 1)
            }

            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .testTag("ten_year_cashflow_chart")
                    .semantics {
                        contentDescription = "Interactive 10-year cumulative cash flow and payback period chart"
                    }
                    .pointerInput(points.size) {
                        detectTapGestures { offset ->
                            val ratio = (offset.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            onSelectYear((ratio * 10f).roundToInt().coerceIn(0, 10))
                        }
                    }
                    .pointerInput(points.size) {
                        detectHorizontalDragGestures { change, _ ->
                            change.consume()
                            val ratio = (change.position.x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            onSelectYear((ratio * 10f).roundToInt().coerceIn(0, 10))
                        }
                    }
            ) {
                Canvas(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(horizontal = 6.dp, vertical = 10.dp)
                ) {
                    val w = size.width
                    val h = size.height
                    if (w <= 0f || h <= 0f) return@Canvas

                    fun xForYear(year: Double): Float = ((year / 10.0).toFloat().coerceIn(0f, 1f)) * w
                    fun yForValue(v: Double): Float {
                        val norm = ((v - yMin) / (yMax - yMin)).toFloat().coerceIn(0f, 1f)
                        return h * (1f - norm)
                    }

                    val dashGrid = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    val dashPassive = PathEffect.dashPathEffect(floatArrayOf(8f, 6f), 0f)
                    val zeroY = yForValue(0.0)

                    // Background horizontal gridlines
                    listOf(0f, 0.25f, 0.5f, 0.75f, 1f).forEach { frac ->
                        val gy = h * frac
                        drawLine(
                            color = gridColor.copy(alpha = 0.65f),
                            start = Offset(0f, gy),
                            end = Offset(w, gy),
                            strokeWidth = 1f,
                            pathEffect = dashGrid
                        )
                    }

                    // Prominent zero break-even baseline
                    drawLine(
                        color = zeroLineColor.copy(alpha = 0.95f),
                        start = Offset(0f, zeroY),
                        end = Offset(w, zeroY),
                        strokeWidth = 2f
                    )

                    // Split shaded area fills (coral below zero, emerald above zero)
                    val recoveryFill = Path()
                    val profitFill = Path()
                    val breakX = projection.breakEvenYear?.let { xForYear(it) }

                    // Build recovery polygon (values <= 0) ending cleanly at exact break-even crossing
                    recoveryFill.moveTo(xForYear(0.0), zeroY)
                    points.forEach { pt ->
                        if (pt.cumulativeActiveRon <= 0.0) {
                            recoveryFill.lineTo(xForYear(pt.year.toDouble()), yForValue(pt.cumulativeActiveRon))
                        }
                    }
                    recoveryFill.lineTo(breakX ?: xForYear(10.0), zeroY)
                    recoveryFill.close()
                    drawPath(
                        path = recoveryFill,
                        brush = Brush.verticalGradient(
                            colors = listOf(
                                recoveryColor.copy(alpha = 0.04f),
                                recoveryColor.copy(alpha = 0.28f)
                            ),
                            startY = zeroY,
                            endY = h
                        )
                    )

                    // Build net-profit polygon (values >= 0)
                    if (points.any { it.cumulativeActiveRon > 0.0 }) {
                        val startProfitX = breakX ?: xForYear(0.0)
                        profitFill.moveTo(startProfitX, zeroY)
                        points.filter { it.cumulativeActiveRon > 0.0 }.forEach { pt ->
                            profitFill.lineTo(xForYear(pt.year.toDouble()), yForValue(pt.cumulativeActiveRon))
                        }
                        profitFill.lineTo(xForYear(10.0), zeroY)
                        profitFill.close()
                        drawPath(
                            path = profitFill,
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    profitColor.copy(alpha = 0.34f),
                                    profitColor.copy(alpha = 0.04f)
                                ),
                                startY = 0f,
                                endY = zeroY
                            )
                        )
                    }

                    // Optional dashed Passive ANRE comparison line
                    if (showPassiveLine) {
                        val passivePath = Path()
                        points.forEachIndexed { idx, pt ->
                            val x = xForYear(pt.year.toDouble())
                            val y = yForValue(pt.cumulativePassiveRon)
                            if (idx == 0) passivePath.moveTo(x, y) else passivePath.lineTo(x, y)
                        }
                        drawPath(
                            path = passivePath,
                            color = passiveColor.copy(alpha = 0.8f),
                            style = Stroke(
                                width = 2.4f,
                                cap = StrokeCap.Round,
                                join = StrokeJoin.Round,
                                pathEffect = dashPassive
                            )
                        )
                    }

                    // Active cumulative cash flow line colored by polarity segment
                    for (i in 0 until points.lastIndex) {
                        val p0 = points[i]
                        val p1 = points[i + 1]
                        val x0 = xForYear(p0.year.toDouble())
                        val y0 = yForValue(p0.cumulativeActiveRon)
                        val x1 = xForYear(p1.year.toDouble())
                        val y1 = yForValue(p1.cumulativeActiveRon)

                        if (p0.cumulativeActiveRon < 0.0 && p1.cumulativeActiveRon >= 0.0 && breakX != null) {
                            drawLine(
                                color = recoveryColor,
                                start = Offset(x0, y0),
                                end = Offset(breakX, zeroY),
                                strokeWidth = 3.8f,
                                cap = StrokeCap.Round
                            )
                            drawLine(
                                color = profitColor,
                                start = Offset(breakX, zeroY),
                                end = Offset(x1, y1),
                                strokeWidth = 3.8f,
                                cap = StrokeCap.Round
                            )
                        } else {
                            val segColor = if (p1.cumulativeActiveRon >= 0.0) profitColor else recoveryColor
                            drawLine(
                                color = segColor,
                                start = Offset(x0, y0),
                                end = Offset(x1, y1),
                                strokeWidth = 3.8f,
                                cap = StrokeCap.Round
                            )
                        }
                    }

                    // Vertical break-even indicator line & amber crossing pin
                    if (breakX != null) {
                        drawLine(
                            color = breakEvenColor.copy(alpha = 0.75f),
                            start = Offset(breakX, 0f),
                            end = Offset(breakX, h),
                            strokeWidth = 1.8f,
                            pathEffect = dashPassive
                        )
                        drawCircle(color = breakEvenColor.copy(alpha = 0.28f), radius = 12f, center = Offset(breakX, zeroY))
                        drawCircle(color = surfaceBg, radius = 6.2f, center = Offset(breakX, zeroY))
                        drawCircle(color = breakEvenColor, radius = 4.2f, center = Offset(breakX, zeroY))
                    }

                    // Year anchor dots
                    points.forEach { pt ->
                        val cx = xForYear(pt.year.toDouble())
                        val cy = yForValue(pt.cumulativeActiveRon)
                        val dotColor = if (pt.cumulativeActiveRon >= 0.0) profitColor else recoveryColor
                        drawCircle(color = surfaceBg, radius = 4.2f, center = Offset(cx, cy))
                        drawCircle(color = dotColor, radius = 2.7f, center = Offset(cx, cy))
                    }

                    // Selected year interactive crosshair
                    val focus = points[selectedYear.coerceIn(0, 10)]
                    val fx = xForYear(focus.year.toDouble())
                    val fy = yForValue(focus.cumulativeActiveRon)
                    val fColor = if (focus.cumulativeActiveRon >= 0.0) profitColor else recoveryColor

                    drawLine(
                        color = Color.White.copy(alpha = 0.50f),
                        start = Offset(fx, 0f),
                        end = Offset(fx, h),
                        strokeWidth = 1.5f,
                        pathEffect = dashGrid
                    )
                    drawCircle(color = fColor.copy(alpha = 0.30f), radius = 13f, center = Offset(fx, fy))
                    drawCircle(color = surfaceBg, radius = 6.8f, center = Offset(fx, fy))
                    drawCircle(color = fColor, radius = 4.8f, center = Offset(fx, fy))
                }
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 52.dp, end = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            listOf("Y0", "Y2", "Y4", "Y6", "Y8", "Y10").forEach { lbl ->
                Text(text = lbl, style = TelemetryStyles.microMono, color = labelColor)
            }
        }
    }
}

@Composable
private fun CashFlowLegendChip(color: Color, label: String) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .clip(CircleShape)
                .background(color)
        )
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun CashFlowFooterStat(
    label: String,
    value: String,
    valueColor: Color,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerLow)
            .padding(horizontal = 9.dp, vertical = 7.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            maxLines = 1
        )
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = value,
            style = TelemetryStyles.tableValue,
            color = valueColor,
            fontWeight = FontWeight.Bold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis
        )
    }
}

private fun formatCompactRon(value: Double, signed: Boolean = false): String {
    val prefix = when {
        value < 0.0 -> "-"
        signed -> "+"
        else -> ""
    }
    val mag = abs(value)
    return when {
        mag >= 1_000_000.0 -> String.format(Locale.US, "%s%.1fM", prefix, mag / 1_000_000.0)
        mag >= 1_000.0 -> String.format(Locale.US, "%s%.0fk", prefix, mag / 1_000.0)
        else -> String.format(Locale.US, "%s%.0f", prefix, mag)
    }
}

@Composable
private fun PassiveProsumerBenchmarkCard(state: VoltGridUiState) {
    val prof = state.profitability
    val maxVal = maxOf(prof.annualNetReturnRon, prof.passiveProsumerAnnualRon, 1.0)
    val activeFrac by animateFloatAsState(
        targetValue = (prof.annualNetReturnRon / maxVal).toFloat().coerceIn(0.05f, 1f),
        label = "active_bar"
    )
    val passiveFrac by animateFloatAsState(
        targetValue = (prof.passiveProsumerAnnualRon / maxVal).toFloat().coerceIn(0.05f, 1f),
        label = "passive_bar"
    )

    TerminalCard(
        accentTopColor = MaterialTheme.colorScheme.primary,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.weight(1f)
            ) {
                Icon(
                    imageVector = Icons.Outlined.CompareArrows,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.primary,
                    modifier = Modifier.size(18.dp)
                )
                Text(
                    text = "vs. Passive ANRE Prosumer",
                    style = MaterialTheme.typography.titleMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            StatusPill(
                text = "${Formatters.ron(prof.upliftVsPassiveRon, 0, signed = true)}/yr uplift",
                color = MaterialTheme.colorScheme.secondary
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        BenchmarkBar(
            label = "${state.marketModel.title} (Modbus Dispatch)",
            valueLabel = "${Formatters.ron(prof.annualNetReturnRon, 0)}/yr",
            fraction = activeFrac,
            color = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(10.dp))
        BenchmarkBar(
            label = "Passive ANRE Export (~0.48 RON/kWh)",
            valueLabel = "${Formatters.ron(prof.passiveProsumerAnnualRon, 0)}/yr",
            fraction = passiveFrac,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = "Passive fixed-tariff prosumer export yields ${Formatters.ron(prof.passiveProsumerAnnualRon, 0)}/yr vs ${Formatters.ron(prof.annualNetReturnRon, 0)}/yr using YellowBox Modbus dispatch.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

@Composable
private fun BenchmarkBar(
    label: String,
    valueLabel: String,
    fraction: Float,
    color: Color
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.weight(1f)
            )
            Text(
                text = valueLabel,
                style = TelemetryStyles.microMono,
                color = color,
                fontWeight = FontWeight.Bold
            )
        }
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(8.dp)
                .clip(RoundedCornerShape(4.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerHighest)
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction)
                    .fillMaxHeight()
                    .clip(RoundedCornerShape(4.dp))
                    .background(color)
            )
        }
    }
}

@Composable
private fun ProfitLine(label: String, value: String, valueColor: Color) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 5.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f).padding(end = 8.dp)
        )
        Text(
            text = value,
            style = TelemetryStyles.tableValue,
            color = valueColor,
            maxLines = 1
        )
    }
}

@Composable
private fun LedgerRowCard(entry: LedgerEntry) {
    val sideColor = when (entry.side) {
        TradeAction.BUY -> MaterialTheme.colorScheme.secondary
        TradeAction.SELL -> MaterialTheme.colorScheme.primary
        TradeAction.HOLD -> MaterialTheme.colorScheme.tertiary
    }
    val netColor = if (entry.netRon >= 0.0) {
        MaterialTheme.colorScheme.secondary
    } else {
        MaterialTheme.colorScheme.error
    }

    TerminalCard(
        containerColor = MaterialTheme.colorScheme.surface,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(7.dp),
                modifier = Modifier.weight(1f)
            ) {
                Text(
                    text = entry.slotLabel,
                    style = TelemetryStyles.microMono,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                StatusPill(text = entry.side.label, color = sideColor)
                Text(
                    text = entry.instrumentTitle,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Text(
                text = Formatters.number(entry.netRon, decimals = 1, signed = true) + " RON",
                style = TelemetryStyles.tableValue,
                color = netColor,
                maxLines = 1
            )
        }
        Spacer(modifier = Modifier.height(4.dp))
        Text(
            text = entry.rationale,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Text(
                text = entry.quantityLabel,
                style = TelemetryStyles.microMono,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = entry.priceLabel,
                style = TelemetryStyles.microMono,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
