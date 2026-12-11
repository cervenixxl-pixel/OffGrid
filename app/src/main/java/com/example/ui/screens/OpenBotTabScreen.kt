package com.example.ui.screens

import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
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
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Bolt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Hub
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SettingsInputComponent
import androidx.compose.material.icons.outlined.Balance
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Forum
import androidx.compose.material.icons.outlined.SyncAlt
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.OpenBotAgentId
import com.example.data.OpenBotAgentStatus
import com.example.data.OpenBotConsensusAction
import com.example.data.OpenBotCycleUiState
import com.example.data.OpenBotFilter
import com.example.data.OpenBotMessage
import com.example.data.OpenBotMessageType
import com.example.data.OpenBotUiState
import com.example.data.TradeAction
import com.example.data.VoltGridUiState
import com.example.ui.Formatters
import com.example.ui.components.StatusPill
import com.example.ui.components.TerminalCard
import com.example.ui.theme.TelemetryStyles

@Composable
fun OpenBotTabScreen(
    gridState: VoltGridUiState,
    openBotState: OpenBotUiState,
    onRunCycle: (String?) -> Unit,
    onApplyConsensus: (OpenBotConsensusAction) -> Unit,
    onToggleNeutralConditions: (Boolean) -> Unit,
    onToggleAutoApply: (Boolean) -> Unit,
    onToggleAutoLoop: (Boolean) -> Unit,
    onDirectiveChange: (String) -> Unit,
    onSelectFilter: (OpenBotFilter) -> Unit,
    onClearTranscript: () -> Unit,
    onDismissError: () -> Unit,
    modifier: Modifier = Modifier
) {
    val filteredMessages = openBotState.filteredMessages
    val currentPvKw = gridState.solarForecast.slots
        .getOrNull(gridState.currentSlotIndex)?.pvPowerKw ?: 0.0

    LazyColumn(
        modifier = modifier.fillMaxWidth(),
        contentPadding = PaddingValues(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp)
    ) {
        item(key = "openbot_header") {
            OpenBotHeaderCard(
                gridState = gridState,
                openBotState = openBotState,
                currentPvKw = currentPvKw
            )
        }

        item(key = "openbot_topology") {
            AgentTopologyStrip(
                agentStatuses = openBotState.agentStatuses,
                selectedFilter = openBotState.selectedFilter,
                onAgentClick = { agent ->
                    val target = when (agent) {
                        OpenBotAgentId.OB_GRID -> OpenBotFilter.OB_GRID
                        OpenBotAgentId.OB_RISK -> OpenBotFilter.OB_RISK
                        OpenBotAgentId.OB_EXEC -> OpenBotFilter.OB_EXEC
                    }
                    onSelectFilter(if (openBotState.selectedFilter == target) OpenBotFilter.ALL else target)
                }
            )
        }

        item(key = "openbot_controls") {
            OpenBotControlsCard(
                openBotState = openBotState,
                onToggleNeutralConditions = onToggleNeutralConditions,
                onToggleAutoApply = onToggleAutoApply,
                onToggleAutoLoop = onToggleAutoLoop,
                onDirectiveChange = onDirectiveChange,
                onRunCycle = { onRunCycle(null) },
                onClearTranscript = onClearTranscript
            )
        }

        val cycleState = openBotState.cycleState
        if (cycleState is OpenBotCycleUiState.Error) {
            item(key = "openbot_error") {
                OpenBotErrorCard(
                    message = cycleState.message,
                    onRetry = { onRunCycle(null) },
                    onDismiss = onDismissError
                )
            }
        }

        openBotState.latestConsensus?.let { consensus ->
            item(key = "openbot_consensus") {
                ConsensusDirectiveCard(
                    consensus = consensus,
                    onApply = { onApplyConsensus(consensus) }
                )
            }
        }

        item(key = "openbot_bus_header") {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Icon(
                            imageVector = Icons.Outlined.Forum,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp)
                        )
                        Text(
                            text = stringResource(R.string.openbot_bus_title),
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }
                    StatusPill(
                        text = "${filteredMessages.size} frames · C${openBotState.cycleCount}",
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OpenBotFilter.entries.forEach { filter ->
                        val selected = openBotState.selectedFilter == filter
                        val accent = when (filter) {
                            OpenBotFilter.OB_GRID -> MaterialTheme.colorScheme.tertiary
                            OpenBotFilter.OB_RISK -> MaterialTheme.colorScheme.primary
                            OpenBotFilter.OB_EXEC -> MaterialTheme.colorScheme.secondary
                            else -> MaterialTheme.colorScheme.primary
                        }
                        Surface(
                            onClick = { onSelectFilter(filter) },
                            modifier = Modifier
                                .defaultMinSize(minHeight = 40.dp)
                                .testTag("openbot_filter_${filter.name.lowercase()}"),
                            shape = RoundedCornerShape(10.dp),
                            color = if (selected) accent.copy(alpha = 0.16f) else MaterialTheme.colorScheme.surfaceContainerHigh,
                            border = BorderStroke(
                                1.dp,
                                if (selected) accent else MaterialTheme.colorScheme.outlineVariant
                            )
                        ) {
                            Box(
                                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                contentAlignment = Alignment.Center
                            ) {
                                Text(
                                    text = filter.label,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = if (selected) accent else MaterialTheme.colorScheme.onSurfaceVariant,
                                    fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium
                                )
                            }
                        }
                    }
                }
            }
        }

        if (filteredMessages.isEmpty()) {
            item(key = "openbot_empty") {
                OpenBotEmptyBusCard(
                    hasAnyMessages = openBotState.messages.isNotEmpty(),
                    isRunning = openBotState.isRunning,
                    onQuickPrompt = { prompt -> onRunCycle(prompt) }
                )
            }
        } else {
            items(items = filteredMessages, key = { it.id }) { msg ->
                OpenBotMessageCard(message = msg)
            }
        }

        item(key = "openbot_bottom_spacer") {
            Spacer(modifier = Modifier.height(12.dp))
        }
    }
}

@Composable
private fun OpenBotHeaderCard(
    gridState: VoltGridUiState,
    openBotState: OpenBotUiState,
    currentPvKw: Double
) {
    val conditionLabel = if (openBotState.neutralConditionsLocked) {
        stringResource(R.string.openbot_neutral_locked)
    } else {
        stringResource(R.string.openbot_neutral_adaptive)
    }
    val conditionColor = if (openBotState.neutralConditionsLocked) {
        MaterialTheme.colorScheme.tertiary
    } else {
        MaterialTheme.colorScheme.primary
    }

    TerminalCard(accentTopColor = MaterialTheme.colorScheme.tertiary) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .background(MaterialTheme.colorScheme.tertiaryContainer)
                        .border(1.dp, MaterialTheme.colorScheme.tertiary.copy(alpha = 0.45f), RoundedCornerShape(10.dp)),
                    contentAlignment = Alignment.Center
                ) {
                    Icon(
                        imageVector = Icons.Filled.Hub,
                        contentDescription = stringResource(R.string.cd_openbot_mesh),
                        tint = MaterialTheme.colorScheme.tertiary,
                        modifier = Modifier.size(20.dp)
                    )
                }
                Column {
                    Text(
                        text = stringResource(R.string.openbot_title),
                        style = MaterialTheme.typography.titleLarge,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = stringResource(R.string.openbot_subtitle),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(modifier = Modifier.width(8.dp))
            StatusPill(
                text = conditionLabel,
                color = conditionColor,
                showDot = true
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Spacer(modifier = Modifier.height(10.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            SnapshotStat("SLOT", gridState.currentSlot.timeLabel, MaterialTheme.colorScheme.onSurface)
            SnapshotStat("PZU SPOT", "${Formatters.number(gridState.currentSlot.priceRonKwh, 3)}", MaterialTheme.colorScheme.primary)
            SnapshotStat("BESS SoC", "${Formatters.number(gridState.currentSocPercent, 1)}%", MaterialTheme.colorScheme.tertiary)
            SnapshotStat("GRID HZ", Formatters.number(gridState.telemetry.frequencyHz, 2), MaterialTheme.colorScheme.secondary)
            SnapshotStat("PV NOW", "${Formatters.number(currentPvKw, 1)} kW", MaterialTheme.colorScheme.primary)
        }
    }
}

@Composable
private fun SnapshotStat(label: String, value: String, valueColor: Color) {
    Column(horizontalAlignment = Alignment.Start) {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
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
private fun AgentTopologyStrip(
    agentStatuses: Map<OpenBotAgentId, OpenBotAgentStatus>,
    selectedFilter: OpenBotFilter,
    onAgentClick: (OpenBotAgentId) -> Unit
) {
    val agents = OpenBotAgentId.entries
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        agents.forEachIndexed { index, agent ->
            val status = agentStatuses[agent] ?: OpenBotAgentStatus.IDLE
            val accent = agentColor(agent)
            val isSelected = (agent == OpenBotAgentId.OB_GRID && selectedFilter == OpenBotFilter.OB_GRID) ||
                (agent == OpenBotAgentId.OB_RISK && selectedFilter == OpenBotFilter.OB_RISK) ||
                (agent == OpenBotAgentId.OB_EXEC && selectedFilter == OpenBotFilter.OB_EXEC)

            AgentNodeCard(
                agent = agent,
                status = status,
                accent = accent,
                selected = isSelected,
                onClick = { onAgentClick(agent) },
                modifier = Modifier.weight(1f)
            )
            if (index < agents.lastIndex) {
                Icon(
                    imageVector = Icons.Outlined.SyncAlt,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.outline,
                    modifier = Modifier.size(14.dp)
                )
            }
        }
    }
}

@Composable
private fun AgentNodeCard(
    agent: OpenBotAgentId,
    status: OpenBotAgentStatus,
    accent: Color,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val pulseTransition = rememberInfiniteTransition(label = "agent_pulse_${agent.name}")
    val pulseAlpha by pulseTransition.animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(650), RepeatMode.Reverse),
        label = "pulse_alpha"
    )
    val dotColor = when (status) {
        OpenBotAgentStatus.THINKING -> accent
        OpenBotAgentStatus.SYNCED, OpenBotAgentStatus.EXECUTED -> MaterialTheme.colorScheme.secondary
        OpenBotAgentStatus.ERROR -> MaterialTheme.colorScheme.error
        OpenBotAgentStatus.IDLE -> MaterialTheme.colorScheme.onSurfaceVariant
    }

    Surface(
        modifier = modifier
            .testTag("agent_node_${agent.name.lowercase()}")
            .clip(MaterialTheme.shapes.medium)
            .clickable(onClick = onClick),
        shape = MaterialTheme.shapes.medium,
        color = if (selected) accent.copy(alpha = 0.14f) else MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            width = if (selected || status == OpenBotAgentStatus.THINKING) 1.4.dp else 1.dp,
            color = if (selected || status == OpenBotAgentStatus.THINKING) accent else MaterialTheme.colorScheme.outlineVariant
        )
    ) {
        Column(
            modifier = Modifier.padding(10.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp)
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.SpaceBetween
            ) {
                Icon(
                    imageVector = agentIcon(agent),
                    contentDescription = agent.displayName,
                    tint = accent,
                    modifier = Modifier.size(16.dp)
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp)
                ) {
                    Box(
                        modifier = Modifier
                            .size(6.dp)
                            .alpha(if (status == OpenBotAgentStatus.THINKING) pulseAlpha else 1f)
                            .clip(CircleShape)
                            .background(dotColor)
                    )
                    Text(
                        text = status.shortLabel,
                        style = MaterialTheme.typography.labelSmall,
                        color = dotColor,
                        maxLines = 1
                    )
                }
            }
            Text(
                text = agent.code,
                style = TelemetryStyles.tableValue,
                color = accent,
                maxLines = 1
            )
            Text(
                text = agent.roleLabel,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun OpenBotControlsCard(
    openBotState: OpenBotUiState,
    onToggleNeutralConditions: (Boolean) -> Unit,
    onToggleAutoApply: (Boolean) -> Unit,
    onToggleAutoLoop: (Boolean) -> Unit,
    onDirectiveChange: (String) -> Unit,
    onRunCycle: () -> Unit,
    onClearTranscript: () -> Unit
) {
    TerminalCard(contentPadding = PaddingValues(14.dp)) {
        ControlToggleRow(
            title = stringResource(R.string.openbot_neutral_toggle_title),
            subtitle = stringResource(R.string.openbot_neutral_toggle_desc),
            checked = openBotState.neutralConditionsLocked,
            onCheckedChange = onToggleNeutralConditions,
            testTag = "openbot_neutral_switch"
        )
        HorizontalDivider(
            modifier = Modifier.padding(vertical = 8.dp),
            color = MaterialTheme.colorScheme.outlineVariant
        )
        ControlToggleRow(
            title = stringResource(R.string.openbot_auto_apply_title),
            subtitle = stringResource(R.string.openbot_auto_apply_desc),
            checked = openBotState.autoApplyConsensus,
            onCheckedChange = onToggleAutoApply,
            testTag = "openbot_auto_apply_switch"
        )
        HorizontalDivider(
            modifier = Modifier.padding(vertical = 8.dp),
            color = MaterialTheme.colorScheme.outlineVariant
        )
        ControlToggleRow(
            title = stringResource(R.string.openbot_auto_loop_title),
            subtitle = stringResource(R.string.openbot_auto_loop_desc),
            checked = openBotState.autoLoopEnabled,
            onCheckedChange = onToggleAutoLoop,
            testTag = "openbot_auto_loop_switch"
        )

        Spacer(modifier = Modifier.height(10.dp))
        OutlinedTextField(
            value = openBotState.directiveInput,
            onValueChange = onDirectiveChange,
            modifier = Modifier
                .fillMaxWidth()
                .testTag("openbot_directive_input"),
            label = { Text(stringResource(R.string.openbot_directive_label)) },
            placeholder = { Text(stringResource(R.string.openbot_directive_placeholder)) },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium,
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.primary,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                focusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow,
                unfocusedContainerColor = MaterialTheme.colorScheme.surfaceContainerLow
            ),
            shape = RoundedCornerShape(10.dp)
        )

        if (openBotState.cycleState is OpenBotCycleUiState.Running) {
            Spacer(modifier = Modifier.height(10.dp))
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(8.dp))
                    .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                    .padding(horizontal = 10.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                CircularProgressIndicator(
                    modifier = Modifier.size(14.dp),
                    strokeWidth = 2.dp,
                    color = agentColor(openBotState.cycleState.activeAgent)
                )
                Text(
                    text = openBotState.cycleState.statusText,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }

        Spacer(modifier = Modifier.height(12.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Button(
                onClick = onRunCycle,
                enabled = !openBotState.isRunning,
                modifier = Modifier
                    .weight(1f)
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("openbot_run_cycle_button"),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary
                )
            ) {
                Icon(
                    imageVector = Icons.Filled.PlayArrow,
                    contentDescription = null,
                    modifier = Modifier.size(18.dp)
                )
                Spacer(modifier = Modifier.width(6.dp))
                Text(
                    text = if (openBotState.isRunning) {
                        stringResource(R.string.openbot_running_label)
                    } else {
                        stringResource(R.string.openbot_run_cycle)
                    },
                    style = MaterialTheme.typography.labelLarge
                )
            }

            OutlinedButton(
                onClick = onClearTranscript,
                modifier = Modifier
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("openbot_clear_log_button"),
                shape = RoundedCornerShape(10.dp),
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline)
            ) {
                Icon(
                    imageVector = Icons.Outlined.DeleteSweep,
                    contentDescription = stringResource(R.string.cd_openbot_clear),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }
    }
}

@Composable
private fun ControlToggleRow(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    testTag: String
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            modifier = Modifier.testTag(testTag)
        )
    }
}

@Composable
private fun ConsensusDirectiveCard(
    consensus: OpenBotConsensusAction,
    onApply: () -> Unit
) {
    val actionColor = when (consensus.dispatchAction) {
        TradeAction.BUY -> MaterialTheme.colorScheme.secondary
        TradeAction.SELL -> MaterialTheme.colorScheme.error
        TradeAction.HOLD -> MaterialTheme.colorScheme.primary
    }

    TerminalCard(
        borderColor = actionColor.copy(alpha = 0.5f),
        accentTopColor = actionColor,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                StatusPill(
                    text = "OB-EXEC · ${consensus.dispatchAction.label}",
                    color = actionColor,
                    showDot = true
                )
                Text(
                    text = "Cycle #${consensus.cycleNumber} · ${consensus.slotLabel}",
                    style = TelemetryStyles.microMono,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            StatusPill(
                text = "${consensus.confidencePercent}% conf",
                color = MaterialTheme.colorScheme.secondary
            )
        }

        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = consensus.rationale,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(modifier = Modifier.height(4.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(6.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.Balance,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(14.dp)
            )
            Text(
                text = consensus.neutralStanceSummary,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.tertiary
            )
        }

        Spacer(modifier = Modifier.height(10.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(8.dp))
                .background(MaterialTheme.colorScheme.surfaceContainerLow)
                .padding(horizontal = 10.dp, vertical = 8.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            SnapshotStat("BUY ≤", Formatters.number(consensus.recommendedBuyTriggerRon, 2), MaterialTheme.colorScheme.secondary)
            SnapshotStat("SELL ≥", Formatters.number(consensus.recommendedSellTriggerRon, 2), MaterialTheme.colorScheme.error)
            SnapshotStat("FLOOR", "${consensus.recommendedSocFloorPercent.toInt()}%", MaterialTheme.colorScheme.tertiary)
            SnapshotStat("NEG GUARD", if (consensus.negativePriceGuard) "ON" else "OFF", MaterialTheme.colorScheme.onSurface)
            SnapshotStat("SOLAR", if (consensus.solarSmartCharge) "ON" else "OFF", MaterialTheme.colorScheme.primary)
        }

        Spacer(modifier = Modifier.height(10.dp))
        if (consensus.applied) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Icon(
                    imageVector = Icons.Filled.CheckCircle,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.secondary,
                    modifier = Modifier.size(16.dp)
                )
                Text(
                    text = stringResource(R.string.openbot_consensus_applied),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.secondary,
                    fontWeight = FontWeight.SemiBold
                )
            }
        } else {
            Button(
                onClick = onApply,
                modifier = Modifier
                    .fillMaxWidth()
                    .defaultMinSize(minHeight = 48.dp)
                    .testTag("openbot_apply_consensus_button"),
                shape = RoundedCornerShape(10.dp),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.secondary,
                    contentColor = MaterialTheme.colorScheme.onSecondary
                )
            ) {
                Text(
                    text = stringResource(R.string.openbot_apply_consensus, consensus.dispatchAction.label),
                    style = MaterialTheme.typography.labelLarge
                )
            }
        }
    }
}

@Composable
private fun OpenBotMessageCard(message: OpenBotMessage) {
    val senderColor = agentColor(message.from)
    val typeColor = when (message.type) {
        OpenBotMessageType.TELEMETRY -> MaterialTheme.colorScheme.tertiary
        OpenBotMessageType.ANALYSIS -> MaterialTheme.colorScheme.onSurfaceVariant
        OpenBotMessageType.CHALLENGE -> MaterialTheme.colorScheme.error
        OpenBotMessageType.PROPOSAL -> MaterialTheme.colorScheme.primary
        OpenBotMessageType.CONSENSUS -> MaterialTheme.colorScheme.secondary
        OpenBotMessageType.EXECUTED -> MaterialTheme.colorScheme.secondary
    }

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .testTag("openbot_message_${message.id}"),
        shape = MaterialTheme.shapes.medium,
        color = MaterialTheme.colorScheme.surface,
        border = BorderStroke(
            1.dp,
            if (message.type == OpenBotMessageType.CONSENSUS || message.type == OpenBotMessageType.EXECUTED) {
                MaterialTheme.colorScheme.secondary.copy(alpha = 0.45f)
            } else {
                MaterialTheme.colorScheme.outlineVariant
            }
        )
    ) {
        Row(modifier = Modifier.height(IntrinsicSize.Min)) {
            Box(
                modifier = Modifier
                    .width(4.dp)
                    .fillMaxHeight()
                    .background(senderColor)
            )
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(5.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(
                            text = message.from.code,
                            style = TelemetryStyles.microMono,
                            color = senderColor,
                            fontWeight = FontWeight.Bold
                        )
                        Icon(
                            imageVector = Icons.AutoMirrored.Filled.ArrowForward,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.size(12.dp)
                        )
                        Text(
                            text = message.toLabel,
                            style = TelemetryStyles.microMono,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        StatusPill(text = message.type.label, color = typeColor)
                    }
                    Text(
                        text = "#C${message.cycleNumber} · ${message.slotLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Text(
                    text = message.headline,
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Text(
                    text = message.body,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        StatusPill(text = message.metricPill, color = senderColor)
                        StatusPill(text = message.conditionTag, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Text(
                        text = "${message.confidencePercent}% · ${message.timestampLabel}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
}

@Composable
private fun OpenBotEmptyBusCard(
    hasAnyMessages: Boolean,
    isRunning: Boolean,
    onQuickPrompt: (String) -> Unit
) {
    val quickPrompts = listOf(
        "Neutral slot audit",
        "Balance solar PV surplus",
        "Check reserve floor safety"
    )
    TerminalCard(contentPadding = PaddingValues(18.dp)) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.Hub,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.tertiary,
                modifier = Modifier.size(28.dp)
            )
            Text(
                text = if (hasAnyMessages) {
                    stringResource(R.string.openbot_empty_filter_title)
                } else {
                    stringResource(R.string.openbot_empty_title)
                },
                style = MaterialTheme.typography.titleMedium,
                color = MaterialTheme.colorScheme.onSurface
            )
            Text(
                text = stringResource(R.string.openbot_empty_body),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            if (!hasAnyMessages) {
                Spacer(modifier = Modifier.height(4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    quickPrompts.forEachIndexed { idx, prompt ->
                        OutlinedButton(
                            onClick = { onQuickPrompt(prompt) },
                            enabled = !isRunning,
                            modifier = Modifier
                                .defaultMinSize(minHeight = 40.dp)
                                .testTag("openbot_quick_prompt_$idx"),
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)
                        ) {
                            Text(
                                text = prompt,
                                style = MaterialTheme.typography.labelMedium
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun OpenBotErrorCard(
    message: String,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    TerminalCard(
        borderColor = MaterialTheme.colorScheme.error.copy(alpha = 0.65f),
        accentTopColor = MaterialTheme.colorScheme.error,
        contentPadding = PaddingValues(14.dp)
    ) {
        Row(
            verticalAlignment = Alignment.Top,
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            Icon(
                imageVector = Icons.Outlined.ErrorOutline,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.error,
                modifier = Modifier.size(20.dp)
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = stringResource(R.string.openbot_error_title),
                    style = MaterialTheme.typography.titleSmall,
                    color = MaterialTheme.colorScheme.error
                )
                Text(
                    text = message,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
        }
        Spacer(modifier = Modifier.height(10.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = onRetry,
                modifier = Modifier.defaultMinSize(minHeight = 44.dp).testTag("openbot_retry_button"),
                colors = ButtonDefaults.buttonColors(
                    containerColor = MaterialTheme.colorScheme.error,
                    contentColor = MaterialTheme.colorScheme.onError
                ),
                shape = RoundedCornerShape(10.dp)
            ) {
                Icon(Icons.Filled.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                Spacer(modifier = Modifier.width(6.dp))
                Text(stringResource(R.string.action_retry))
            }
            OutlinedButton(
                onClick = onDismiss,
                modifier = Modifier.defaultMinSize(minHeight = 44.dp).testTag("openbot_dismiss_error_button"),
                shape = RoundedCornerShape(10.dp)
            ) {
                Text(stringResource(R.string.action_close))
            }
        }
    }
}

@Composable
private fun agentColor(agent: OpenBotAgentId): Color = when (agent) {
    OpenBotAgentId.OB_GRID -> MaterialTheme.colorScheme.tertiary
    OpenBotAgentId.OB_RISK -> MaterialTheme.colorScheme.primary
    OpenBotAgentId.OB_EXEC -> MaterialTheme.colorScheme.secondary
}

private fun agentIcon(agent: OpenBotAgentId): ImageVector = when (agent) {
    OpenBotAgentId.OB_GRID -> Icons.Filled.Bolt
    OpenBotAgentId.OB_RISK -> Icons.Filled.Security
    OpenBotAgentId.OB_EXEC -> Icons.Filled.SettingsInputComponent
}
