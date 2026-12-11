package com.example.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.outlined.CandlestickChart
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.EquityQuote
import com.example.data.FeedSourceState
import com.example.data.VoltGridUiState
import com.example.ui.Formatters
import com.example.ui.components.EngineeringDisclaimerCard
import com.example.ui.components.IntradaySparkline
import com.example.ui.components.StatusPill
import com.example.ui.components.TerminalCard
import com.example.ui.theme.TelemetryStyles

private enum class MarketFilter(val label: String) {
    ALL("All"),
    BVB("BVB Bucharest"),
    NASDAQ("NASDAQ"),
    HOLDINGS("Open Holdings")
}

@Composable
fun MarketsScreen(
    state: VoltGridUiState,
    onRefreshFeed: () -> Unit,
    onBuyEquity: (String) -> Unit,
    onCloseEquity: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    var filter by rememberSaveable { mutableStateOf(MarketFilter.ALL) }
    var expandedTicker by rememberSaveable { mutableStateOf<String?>(null) }

    val usdRon = state.telemetry.usdRonRate
    val totalExposureRon = state.equities.sumOf { it.positionValueRon(usdRon) }
    val totalUnrealizedRon = state.equities.sumOf { it.unrealizedPnlRon(usdRon) }

    val filteredEquities = state.equities.filter { quote ->
        when (filter) {
            MarketFilter.ALL -> true
            MarketFilter.BVB -> quote.exchange == "BVB"
            MarketFilter.NASDAQ -> quote.exchange != "BVB"
            MarketFilter.HOLDINGS -> !quote.isFlat
        }
    }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.Top
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = "Energy & Storage Equities",
                        style = MaterialTheme.typography.headlineSmall,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Text(
                        text = "BVB Bucharest & NASDAQ · Autonomous paper trading desk",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                IconButton(
                    onClick = onRefreshFeed,
                    enabled = !state.telemetry.isRefreshing,
                    modifier = Modifier.testTag("markets_refresh_button")
                ) {
                    if (state.telemetry.isRefreshing) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(18.dp),
                            strokeWidth = 2.dp,
                            color = MaterialTheme.colorScheme.primary
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Filled.Refresh,
                            contentDescription = stringResource(R.string.cd_refresh),
                            tint = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }
        }

        // Paper Desk Equity Summary Banner
        item {
            TerminalCard(
                accentTopColor = MaterialTheme.colorScheme.secondary,
                contentPadding = PaddingValues(14.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Column(modifier = Modifier.weight(1f)) {
                        Text(
                            text = "Realized Equity P&L",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = Formatters.ron(state.realizedEquityPnlRon, 2, signed = true),
                            style = TelemetryStyles.kpiMedium,
                            color = if (state.realizedEquityPnlRon >= 0.0) {
                                MaterialTheme.colorScheme.secondary
                            } else {
                                MaterialTheme.colorScheme.error
                            }
                        )
                    }
                    Column(
                        modifier = Modifier.weight(1f),
                        horizontalAlignment = Alignment.End
                    ) {
                        Text(
                            text = "Open Exposure",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(3.dp))
                        Text(
                            text = Formatters.ron(totalExposureRon, 0),
                            style = TelemetryStyles.kpiMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                }
                Spacer(modifier = Modifier.height(8.dp))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Spacer(modifier = Modifier.height(8.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Unrealized: ${Formatters.ron(totalUnrealizedRon, 2, signed = true)}",
                        style = TelemetryStyles.microMono,
                        color = if (totalUnrealizedRon >= 0.0) {
                            MaterialTheme.colorScheme.secondary
                        } else {
                            MaterialTheme.colorScheme.error
                        }
                    )
                    Text(
                        text = "USD/RON ${Formatters.number(usdRon, 4)}",
                        style = TelemetryStyles.microMono,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }

        // Filter Chips
        item {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                MarketFilter.entries.forEach { itemFilter ->
                    val selected = filter == itemFilter
                    val label = when (itemFilter) {
                        MarketFilter.ALL -> "${itemFilter.label} (${state.equities.size})"
                        MarketFilter.HOLDINGS -> "${itemFilter.label} (${state.equities.count { !it.isFlat }})"
                        else -> itemFilter.label
                    }
                    Row(
                        modifier = Modifier
                            .defaultMinSize(minHeight = 38.dp)
                            .testTag("market_filter_${itemFilter.name.lowercase()}")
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
                            .clickable { filter = itemFilter }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = label,
                            style = MaterialTheme.typography.labelMedium,
                            color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium
                        )
                    }
                }
            }
        }

        if (filteredEquities.isEmpty()) {
            item {
                TerminalCard(contentPadding = PaddingValues(24.dp)) {
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.CandlestickChart,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(32.dp)
                        )
                        Text(
                            text = "No open paper positions",
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Text(
                            text = "Tap any equity ticker in All to open a tracked paper desk trade.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }
        } else {
            items(filteredEquities, key = { it.ticker }) { quote ->
                EquityQuoteCard(
                    quote = quote,
                    usdRonRate = usdRon,
                    expanded = expandedTicker == quote.ticker,
                    onToggleExpand = {
                        expandedTicker = if (expandedTicker == quote.ticker) null else quote.ticker
                    },
                    onBuy = { onBuyEquity(quote.ticker) },
                    onClose = { onCloseEquity(quote.ticker) }
                )
            }
        }

        item {
            EngineeringDisclaimerCard()
            Spacer(modifier = Modifier.height(8.dp))
        }
    }
}

@Composable
private fun EquityQuoteCard(
    quote: EquityQuote,
    usdRonRate: Double,
    expanded: Boolean,
    onToggleExpand: () -> Unit,
    onBuy: () -> Unit,
    onClose: () -> Unit
) {
    val positive = quote.changePercent >= 0.0
    val changeColor = if (positive) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
    val feedColor = if (quote.feedState == FeedSourceState.LIVE) {
        MaterialTheme.colorScheme.secondary
    } else {
        MaterialTheme.colorScheme.primary
    }

    TerminalCard(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("equity_card_${quote.ticker}")
            .clickable(onClick = onToggleExpand),
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Column(modifier = Modifier.weight(1.25f)) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    Text(
                        text = quote.ticker,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface,
                        fontWeight = FontWeight.Bold
                    )
                    StatusPill(
                        text = quote.exchange,
                        color = MaterialTheme.colorScheme.tertiary,
                        containerAlpha = 0.12f
                    )
                    StatusPill(
                        text = quote.feedState.badgeLabel,
                        color = feedColor,
                        showDot = quote.feedState == FeedSourceState.LIVE,
                        containerAlpha = 0.12f
                    )
                }
                Spacer(modifier = Modifier.height(3.dp))
                Text(
                    text = "${quote.companyName} · ${quote.sector}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }

            IntradaySparkline(
                prices = quote.intradayPrices,
                positive = positive,
                modifier = Modifier
                    .width(68.dp)
                    .height(34.dp)
            )

            Column(
                horizontalAlignment = Alignment.End,
                modifier = Modifier.weight(0.95f)
            ) {
                Text(
                    text = Formatters.stockPrice(quote.lastPrice, quote.currency),
                    style = TelemetryStyles.tableValue,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1
                )
                Spacer(modifier = Modifier.height(3.dp))
                StatusPill(
                    text = Formatters.percent(quote.changePercent),
                    color = changeColor
                )
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(horizontal = 10.dp, vertical = 6.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = if (quote.isFlat) {
                    "Holding: Flat"
                } else {
                    val avgDecimals = if (quote.avgEntryPrice < 5.0) 3 else 1
                    "Holding: ${quote.holdingShares} sh @ ${Formatters.number(quote.avgEntryPrice, avgDecimals)}"
                },
                style = TelemetryStyles.microMono,
                color = if (quote.isFlat) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.primary
            )
            Text(
                text = if (quote.isFlat) {
                    "Tap to trade"
                } else {
                    val uPnl = quote.unrealizedPnlRon(usdRonRate)
                    "P&L ${Formatters.ron(uPnl, 2, signed = true)}"
                },
                style = TelemetryStyles.microMono,
                color = if (quote.isFlat) {
                    MaterialTheme.colorScheme.onSurfaceVariant
                } else if (quote.unrealizedPnlRon(usdRonRate) >= 0.0) {
                    MaterialTheme.colorScheme.secondary
                } else {
                    MaterialTheme.colorScheme.error
                }
            )
        }

        AnimatedVisibility(visible = expanded) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                FilledTonalButton(
                    onClick = onBuy,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 44.dp)
                        .testTag("buy_equity_${quote.ticker}"),
                    shape = MaterialTheme.shapes.small,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = MaterialTheme.colorScheme.secondary.copy(alpha = 0.16f),
                        contentColor = MaterialTheme.colorScheme.secondary
                    )
                ) {
                    Text("Buy ~3,700 RON", style = MaterialTheme.typography.labelLarge)
                }
                OutlinedButton(
                    onClick = onClose,
                    enabled = !quote.isFlat,
                    modifier = Modifier
                        .weight(1f)
                        .defaultMinSize(minHeight = 44.dp)
                        .testTag("close_equity_${quote.ticker}"),
                    shape = MaterialTheme.shapes.small,
                    border = BorderStroke(
                        1.dp,
                        if (!quote.isFlat) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.outlineVariant
                    ),
                    colors = ButtonDefaults.outlinedButtonColors(
                        contentColor = MaterialTheme.colorScheme.error
                    )
                ) {
                    Text("Close Position", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}
