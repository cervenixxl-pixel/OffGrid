package com.example.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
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
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.example.R
import com.example.data.OptimalTrajectoryPoint
import com.example.data.SpotSlot
import com.example.data.TradeAction
import com.example.ui.Formatters
import com.example.ui.theme.TelemetryStyles
import java.util.Locale
import kotlin.math.floor
import kotlin.math.roundToInt

@Composable
fun PzuSpotAndSocChart(
    curve: List<SpotSlot>,
    trajectory: List<OptimalTrajectoryPoint>,
    buyTriggerRon: Double,
    sellTriggerRon: Double,
    activeSlotIndex: Int,
    inspectedSlotIndex: Int?,
    onInspectSlot: (Int?) -> Unit,
    modifier: Modifier = Modifier,
    chartHeight: Dp = 232.dp
) {
    if (curve.isEmpty()) return

    val spotColor = MaterialTheme.colorScheme.primary
    val socColor = MaterialTheme.colorScheme.tertiary
    val buyColor = MaterialTheme.colorScheme.secondary
    val sellColor = MaterialTheme.colorScheme.error
    val gridColor = MaterialTheme.colorScheme.outlineVariant
    val surfaceBg = MaterialTheme.colorScheme.surface
    val labelColor = MaterialTheme.colorScheme.onSurfaceVariant
    val cdText = stringResource(R.string.cd_pzu_chart)
    val haptics = LocalHapticFeedback.current
    val density = LocalDensity.current

    val targetPrices = remember(curve) { FloatArray(curve.size) { curve[it].priceRonKwh.toFloat() } }
    val targetSocs = remember(trajectory, curve.size) {
        if (trajectory.size == curve.size) FloatArray(trajectory.size) { trajectory[it].socPercent.toFloat() }
        else FloatArray(0)
    }

    // One-time left-to-right sweep reveal deferred past Frame 1 to avoid startup contention
    val revealProgress = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        withFrameNanos { }
        revealProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 650, easing = FastOutSlowInEasing)
        )
    }

    // Smooth curve morph whenever spot prices or optimal SoC trajectory recalculate
    var fromPrices by remember { mutableStateOf(targetPrices) }
    var fromSocs by remember { mutableStateOf(targetSocs) }
    var renderedPrices by remember { mutableStateOf(targetPrices) }
    var renderedSocs by remember { mutableStateOf(targetSocs) }
    val morphProgress = remember { Animatable(1f) }
    var hasInitializedMorph by remember { mutableStateOf(false) }

    LaunchedEffect(targetPrices, targetSocs) {
        if (!hasInitializedMorph) {
            hasInitializedMorph = true
            fromPrices = targetPrices
            fromSocs = targetSocs
            renderedPrices = targetPrices
            renderedSocs = targetSocs
            return@LaunchedEffect
        }
        val t = morphProgress.value.coerceIn(0f, 1f)
        fromPrices = blendArrays(fromPrices, renderedPrices, t, targetPrices)
        fromSocs = blendArrays(fromSocs, renderedSocs, t, targetSocs)
        renderedPrices = targetPrices
        renderedSocs = targetSocs
        morphProgress.snapTo(0f)
        morphProgress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = 360, easing = FastOutSlowInEasing)
        )
    }

    val animatedBuyTrigger by animateFloatAsState(
        targetValue = buyTriggerRon.toFloat(),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "pzu_buy_trigger"
    )
    val animatedSellTrigger by animateFloatAsState(
        targetValue = sellTriggerRon.toFloat(),
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = Spring.StiffnessMediumLow
        ),
        label = "pzu_sell_trigger"
    )

    val rawMin = minOf(curve.minOf { it.priceRonKwh }, buyTriggerRon)
    val rawMax = maxOf(curve.maxOf { it.priceRonKwh }, sellTriggerRon)
    val targetYMin = (rawMin - 0.18).coerceAtMost(0.50).toFloat()
    val targetYMax = (rawMax + 0.22).coerceAtLeast(targetYMin.toDouble() + 0.5).toFloat()
    val yMin by animateFloatAsState(
        targetValue = targetYMin,
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "pzu_ymin"
    )
    val yMax by animateFloatAsState(
        targetValue = targetYMax,
        animationSpec = tween(durationMillis = 320, easing = FastOutSlowInEasing),
        label = "pzu_ymax"
    )
    val yMid = (yMin + yMax) / 2f

    val safeActiveIndex = activeSlotIndex.coerceIn(0, curve.lastIndex)
    val isInspecting = inspectedSlotIndex != null
    val focusIndex = (inspectedSlotIndex ?: safeActiveIndex).coerceIn(0, curve.lastIndex)
    var isDragging by remember { mutableStateOf(false) }

    // Remember the last inspected slot so exit fade keeps stable text instead of jumping to live
    var lastTooltipIndex by remember { mutableIntStateOf(focusIndex) }
    if (inspectedSlotIndex != null) {
        lastTooltipIndex = focusIndex
    }

    val animatedFocusIndex by animateFloatAsState(
        targetValue = focusIndex.toFloat(),
        animationSpec = if (isDragging) {
            spring(dampingRatio = 0.92f, stiffness = Spring.StiffnessHigh)
        } else {
            spring(dampingRatio = 0.82f, stiffness = Spring.StiffnessMedium)
        },
        label = "pzu_focus_index"
    )
    val haloScale by animateFloatAsState(
        targetValue = when {
            isDragging -> 1.45f
            isInspecting -> 1.22f
            else -> 1.0f
        },
        animationSpec = spring(dampingRatio = 0.7f, stiffness = Spring.StiffnessMedium),
        label = "pzu_halo_scale"
    )

    val latestInspected by rememberUpdatedState(inspectedSlotIndex)
    val latestOnInspect by rememberUpdatedState(onInspectSlot)
    var lastHapticSlot by remember { mutableIntStateOf(-1) }
    var plotSize by remember { mutableStateOf(IntSize.Zero) }
    var tooltipSize by remember { mutableStateOf(IntSize.Zero) }
    val verticalPadPx = with(density) { 8.dp.toPx() }
    val tooltipGapPx = with(density) { 12.dp.toPx() }
    val edgeMarginPx = with(density) { 4.dp.toPx() }

    Column(modifier = modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(chartHeight)
        ) {
            // Left price axis (RON/kWh)
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(42.dp)
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.SpaceBetween
            ) {
                Text(Formatters.number(yMax.toDouble(), 2), style = TelemetryStyles.microMono, color = labelColor)
                Text(Formatters.number(yMid.toDouble(), 2), style = TelemetryStyles.microMono, color = labelColor)
                Text(Formatters.number(yMin.toDouble(), 2), style = TelemetryStyles.microMono, color = labelColor)
            }

            // Main interactive Canvas + floating tooltip overlay
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .onSizeChanged { plotSize = it }
                    .semantics { contentDescription = cdText }
                    .testTag("pzu_spot_chart_canvas")
                    .pointerInput(curve.size) {
                        fun slotAt(x: Float): Int {
                            val ratio = (x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            return (ratio * curve.lastIndex).roundToInt().coerceIn(0, curve.lastIndex)
                        }
                        detectTapGestures(
                            onDoubleTap = { latestOnInspect(null) },
                            onTap = { offset ->
                                val tapped = slotAt(offset.x)
                                if (latestInspected == tapped) {
                                    latestOnInspect(null)
                                } else {
                                    haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    lastHapticSlot = tapped
                                    latestOnInspect(tapped)
                                }
                            }
                        )
                    }
                    .pointerInput(curve.size) {
                        fun updateDrag(x: Float) {
                            val ratio = (x / size.width.coerceAtLeast(1)).coerceIn(0f, 1f)
                            val slot = (ratio * curve.lastIndex).roundToInt().coerceIn(0, curve.lastIndex)
                            if (slot != lastHapticSlot) {
                                haptics.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                lastHapticSlot = slot
                            }
                            latestOnInspect(slot)
                        }
                        detectHorizontalDragGestures(
                            onDragStart = { offset ->
                                isDragging = true
                                updateDrag(offset.x)
                            },
                            onDragEnd = { isDragging = false },
                            onDragCancel = { isDragging = false },
                            onHorizontalDrag = { change, _ ->
                                change.consume()
                                updateDrag(change.position.x)
                            }
                        )
                    }
            ) {
                Canvas(modifier = Modifier.fillMaxSize().padding(vertical = 8.dp)) {
                    val w = size.width
                    val h = size.height
                    if (w <= 0f || h <= 0f) return@Canvas

                    val lastIdx = curve.lastIndex.coerceAtLeast(1)
                    val span = (yMax - yMin).coerceAtLeast(0.01f)
                    val m = morphProgress.value.coerceIn(0f, 1f)
                    val reveal = revealProgress.value.coerceIn(0f, 1f)

                    fun xForFloat(index: Float): Float = (index / lastIdx) * w
                    fun yForPrice(price: Float): Float {
                        val norm = ((price - yMin) / span).coerceIn(0f, 1f)
                        return h * (1f - norm)
                    }
                    fun yForSoc(soc: Float): Float {
                        val norm = (soc / 100f).coerceIn(0f, 1f)
                        return h * (1f - norm)
                    }
                    fun priceAt(index: Int): Float {
                        val target = renderedPrices.getOrElse(index) { curve[index].priceRonKwh.toFloat() }
                        val start = fromPrices.getOrElse(index) { target }
                        return start + (target - start) * m
                    }
                    fun socAt(index: Int): Float? {
                        if (renderedSocs.size != curve.size) return null
                        val target = renderedSocs[index]
                        val start = fromSocs.getOrElse(index) { target }
                        return start + (target - start) * m
                    }
                    fun interpolatedPrice(pos: Float): Float {
                        val low = floor(pos).toInt().coerceIn(0, curve.lastIndex)
                        val high = (low + 1).coerceIn(0, curve.lastIndex)
                        val frac = (pos - low).coerceIn(0f, 1f)
                        return priceAt(low) + (priceAt(high) - priceAt(low)) * frac
                    }
                    fun interpolatedSoc(pos: Float): Float? {
                        if (renderedSocs.size != curve.size) return null
                        val low = floor(pos).toInt().coerceIn(0, curve.lastIndex)
                        val high = (low + 1).coerceIn(0, curve.lastIndex)
                        val frac = (pos - low).coerceIn(0f, 1f)
                        val sLow = socAt(low) ?: return null
                        val sHigh = socAt(high) ?: sLow
                        return sLow + (sHigh - sLow) * frac
                    }

                    val dashGrid = PathEffect.dashPathEffect(floatArrayOf(6f, 6f), 0f)
                    val dashTrigger = PathEffect.dashPathEffect(floatArrayOf(10f, 6f), 0f)

                    // Horizontal background gridlines
                    listOf(0f, 0.25f, 0.5f, 0.75f, 1f).forEach { frac ->
                        val y = h * frac
                        drawLine(
                            color = gridColor.copy(alpha = 0.7f),
                            start = Offset(0f, y),
                            end = Offset(w, y),
                            strokeWidth = 1f,
                            pathEffect = if (frac == 0f || frac == 1f) null else dashGrid
                        )
                    }

                    // Subtle vertical 6-hour guide lines
                    listOf(24, 48, 72).forEach { hourSlot ->
                        if (hourSlot < curve.size) {
                            val gx = xForFloat(hourSlot.toFloat())
                            drawLine(
                                color = gridColor.copy(alpha = 0.42f),
                                start = Offset(gx, 0f),
                                end = Offset(gx, h),
                                strokeWidth = 1f,
                                pathEffect = dashGrid
                            )
                        }
                    }

                    // Spring-animated Auto-buy & Auto-sell trigger lines
                    val buyY = yForPrice(animatedBuyTrigger)
                    val sellY = yForPrice(animatedSellTrigger)
                    drawLine(
                        color = buyColor.copy(alpha = 0.50f),
                        start = Offset(0f, buyY),
                        end = Offset(w, buyY),
                        strokeWidth = 1.6f,
                        pathEffect = dashTrigger
                    )
                    drawLine(
                        color = sellColor.copy(alpha = 0.50f),
                        start = Offset(0f, sellY),
                        end = Offset(w, sellY),
                        strokeWidth = 1.6f,
                        pathEffect = dashTrigger
                    )

                    // Smooth left-to-right revealed spot curve, fill, SoC trajectory, and markers
                    val revealRight = (w * reveal).coerceIn(0f, w)
                    clipRect(left = -8f, top = -10f, right = revealRight + 2f, bottom = h + 10f) {
                        val spotLine = Path()
                        val spotFill = Path()
                        var prevX = 0f
                        var prevY = 0f
                        for (idx in curve.indices) {
                            val x = xForFloat(idx.toFloat())
                            val y = yForPrice(priceAt(idx))
                            if (idx == 0) {
                                spotLine.moveTo(x, y)
                                spotFill.moveTo(x, h)
                                spotFill.lineTo(x, y)
                            } else {
                                val midX = (prevX + x) * 0.5f
                                spotLine.cubicTo(midX, prevY, midX, y, x, y)
                                spotFill.cubicTo(midX, prevY, midX, y, x, y)
                            }
                            prevX = x
                            prevY = y
                        }
                        spotFill.lineTo(prevX, h)
                        spotFill.close()

                        drawPath(
                            path = spotFill,
                            brush = Brush.verticalGradient(
                                colors = listOf(
                                    spotColor.copy(alpha = 0.32f),
                                    spotColor.copy(alpha = 0.02f)
                                )
                            )
                        )
                        drawPath(
                            path = spotLine,
                            color = spotColor,
                            style = Stroke(width = 3.2f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                        )

                        // Smooth optimal SoC trajectory curve
                        if (renderedSocs.size == curve.size) {
                            val socLine = Path()
                            var sPrevX = 0f
                            var sPrevY = 0f
                            for (idx in curve.indices) {
                                val x = xForFloat(idx.toFloat())
                                val y = yForSoc(socAt(idx) ?: 0f)
                                if (idx == 0) {
                                    socLine.moveTo(x, y)
                                } else {
                                    val midX = (sPrevX + x) * 0.5f
                                    socLine.cubicTo(midX, sPrevY, midX, y, x, y)
                                }
                                sPrevX = x
                                sPrevY = y
                            }
                            drawPath(
                                path = socLine,
                                color = socColor,
                                style = Stroke(width = 2.6f, cap = StrokeCap.Round, join = StrokeJoin.Round)
                            )

                            // Hourly auto-buy / auto-sell anchor markers
                            trajectory.forEachIndexed { idx, pt ->
                                if (idx % 4 == 0 && pt.action != TradeAction.HOLD) {
                                    val cx = xForFloat(idx.toFloat())
                                    val cy = yForPrice(priceAt(idx))
                                    val dotColor = if (pt.action == TradeAction.BUY) buyColor else sellColor
                                    drawCircle(color = surfaceBg, radius = 5.0f, center = Offset(cx, cy))
                                    drawCircle(color = dotColor, radius = 3.2f, center = Offset(cx, cy))
                                }
                            }
                        }
                    }

                    // Reference marker on live slot when scrubbing away from current time
                    if (isInspecting && focusIndex != safeActiveIndex) {
                        val liveX = xForFloat(safeActiveIndex.toFloat())
                        val liveY = yForPrice(priceAt(safeActiveIndex))
                        drawLine(
                            color = spotColor.copy(alpha = 0.28f),
                            start = Offset(liveX, 0f),
                            end = Offset(liveX, h),
                            strokeWidth = 1.2f,
                            pathEffect = dashGrid
                        )
                        drawCircle(color = spotColor.copy(alpha = 0.55f), radius = 3.4f, center = Offset(liveX, liveY))
                    }

                    // Spring-interpolated crosshair cursor line & glow halos
                    val focusPos = animatedFocusIndex.coerceIn(0f, curve.lastIndex.toFloat())
                    val focusX = xForFloat(focusPos)
                    val focusPriceY = yForPrice(interpolatedPrice(focusPos))
                    val cursorBrush = Brush.verticalGradient(
                        colors = listOf(
                            Color.White.copy(alpha = if (isInspecting) 0.85f else 0.45f),
                            spotColor.copy(alpha = if (isInspecting) 0.65f else 0.30f),
                            Color.White.copy(alpha = 0.18f)
                        )
                    )
                    drawLine(
                        brush = cursorBrush,
                        start = Offset(focusX, 0f),
                        end = Offset(focusX, h),
                        strokeWidth = if (isInspecting) 2.0f else 1.5f,
                        pathEffect = if (isInspecting) null else dashGrid
                    )

                    // Spot indicator glow + ring
                    drawCircle(
                        color = spotColor.copy(alpha = if (isInspecting) 0.32f else 0.24f),
                        radius = 12f * haloScale,
                        center = Offset(focusX, focusPriceY)
                    )
                    drawCircle(color = surfaceBg, radius = 6.5f, center = Offset(focusX, focusPriceY))
                    drawCircle(color = spotColor, radius = 4.6f, center = Offset(focusX, focusPriceY))

                    // SoC indicator glow + dot
                    interpolatedSoc(focusPos)?.let { socVal ->
                        val focusSocY = yForSoc(socVal)
                        drawCircle(
                            color = socColor.copy(alpha = if (isInspecting) 0.30f else 0.22f),
                            radius = 9.5f * haloScale,
                            center = Offset(focusX, focusSocY)
                        )
                        drawCircle(color = surfaceBg, radius = 5.2f, center = Offset(focusX, focusSocY))
                        drawCircle(color = socColor, radius = 3.7f, center = Offset(focusX, focusSocY))
                    }
                }

                // Floating dark-glass touch-to-inspect tooltip anchored smoothly to the 15-min point
                val tipIdx = lastTooltipIndex.coerceIn(0, curve.lastIndex)
                val tipSlot = curve[tipIdx]
                val liveSlot = curve[safeActiveIndex]
                val tipTrajectory = trajectory.getOrNull(tipIdx)
                val plotW = plotSize.width.toFloat()
                val plotH = plotSize.height.toFloat()
                val tipW = tooltipSize.width.toFloat()
                val tipH = tooltipSize.height.toFloat()

                val fracX = animatedFocusIndex.coerceIn(0f, curve.lastIndex.toFloat()) / curve.lastIndex.coerceAtLeast(1)
                val anchorX = fracX * plotW
                val innerH = (plotH - verticalPadPx * 2f).coerceAtLeast(1f)
                val span = (yMax - yMin).coerceAtLeast(0.01f)
                val priceNorm = ((tipSlot.priceRonKwh.toFloat() - yMin) / span).coerceIn(0f, 1f)
                val anchorY = verticalPadPx + innerH * (1f - priceNorm)

                val clampedX = (anchorX - tipW / 2f)
                    .coerceIn(edgeMarginPx, (plotW - tipW - edgeMarginPx).coerceAtLeast(edgeMarginPx))
                val aboveY = anchorY - tipH - tooltipGapPx
                val belowY = anchorY + tooltipGapPx
                val clampedY = if (aboveY >= edgeMarginPx) {
                    aboveY
                } else {
                    belowY.coerceIn(edgeMarginPx, (plotH - tipH - edgeMarginPx).coerceAtLeast(edgeMarginPx))
                }

                androidx.compose.animation.AnimatedVisibility(
                    visible = isInspecting && plotSize.width > 0,
                    enter = fadeIn(animationSpec = tween(140)) + scaleIn(
                        initialScale = 0.92f,
                        animationSpec = tween(150, easing = FastOutSlowInEasing)
                    ),
                    exit = fadeOut(animationSpec = tween(110)) + scaleOut(
                        targetScale = 0.94f,
                        animationSpec = tween(110)
                    ),
                    modifier = Modifier
                        .graphicsLayer {
                            translationX = clampedX
                            translationY = clampedY
                        }
                        .onSizeChanged { tooltipSize = it }
                ) {
                    SpotIntervalTooltip(
                        slot = tipSlot,
                        totalSlots = curve.size,
                        trajectoryPoint = tipTrajectory,
                        deltaFromLiveRon = if (tipIdx != safeActiveIndex) {
                            tipSlot.priceRonKwh - liveSlot.priceRonKwh
                        } else null,
                        onDismiss = { onInspectSlot(null) }
                    )
                }
            }

            // Right SoC axis (%)
            Column(
                modifier = Modifier
                    .fillMaxHeight()
                    .width(34.dp)
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                Text("100%", style = TelemetryStyles.microMono, color = socColor.copy(alpha = 0.8f))
                Text("50%", style = TelemetryStyles.microMono, color = socColor.copy(alpha = 0.8f))
                Text("0%", style = TelemetryStyles.microMono, color = socColor.copy(alpha = 0.8f))
            }
        }

        Spacer(modifier = Modifier.height(4.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 42.dp, end = 34.dp),
            horizontalArrangement = Arrangement.SpaceBetween
        ) {
            listOf("00:00", "06:00", "12:00", "18:00", "23:45").forEach { tick ->
                Text(text = tick, style = TelemetryStyles.microMono, color = labelColor)
            }
        }
    }
}

@Composable
private fun SpotIntervalTooltip(
    slot: SpotSlot,
    totalSlots: Int,
    trajectoryPoint: OptimalTrajectoryPoint?,
    deltaFromLiveRon: Double?,
    onDismiss: () -> Unit
) {
    val action = trajectoryPoint?.action ?: TradeAction.HOLD
    val actionColor = when (action) {
        TradeAction.BUY -> MaterialTheme.colorScheme.secondary
        TradeAction.SELL -> MaterialTheme.colorScheme.error
        TradeAction.HOLD -> MaterialTheme.colorScheme.primary
    }
    val priceTint = if (slot.priceRonKwh < 0.0) {
        MaterialTheme.colorScheme.secondary
    } else {
        MaterialTheme.colorScheme.primary
    }

    Surface(
        modifier = Modifier.testTag("pzu_interval_tooltip"),
        shape = RoundedCornerShape(10.dp),
        color = MaterialTheme.colorScheme.surfaceContainerHighest.copy(alpha = 0.96f),
        border = BorderStroke(1.dp, actionColor.copy(alpha = 0.65f)),
        shadowElevation = 6.dp
    ) {
        Column(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 7.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp)
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Box(
                    modifier = Modifier
                        .size(6.dp)
                        .clip(CircleShape)
                        .background(actionColor)
                )
                Text(
                    text = formatIntervalWindow(slot.index),
                    style = TelemetryStyles.microMono,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${action.label} · #${slot.index + 1}/$totalSlots",
                    style = TelemetryStyles.microMono,
                    color = actionColor,
                    fontWeight = FontWeight.SemiBold
                )
                Icon(
                    imageVector = Icons.Filled.Close,
                    contentDescription = stringResource(R.string.cd_dismiss_tooltip),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .size(14.dp)
                        .clip(CircleShape)
                        .clickable(onClick = onDismiss)
                        .testTag("pzu_tooltip_dismiss")
                )
            }
            Row(
                verticalAlignment = Alignment.Bottom,
                horizontalArrangement = Arrangement.spacedBy(6.dp)
            ) {
                Text(
                    text = "${Formatters.number(slot.priceRonKwh, 3)} RON",
                    style = TelemetryStyles.tableValue,
                    color = priceTint,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    text = "${Formatters.number(slot.priceEurMwh, 1)} €/MWh",
                    style = TelemetryStyles.microMono,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                trajectoryPoint?.let { pt ->
                    Text(
                        text = "SoC ${Formatters.number(pt.socPercent, 0)}%",
                        style = TelemetryStyles.microMono,
                        color = MaterialTheme.colorScheme.tertiary,
                        fontWeight = FontWeight.SemiBold
                    )
                }
                Text(
                    text = "RES ${Formatters.number(slot.renewableSharePercent, 0)}%",
                    style = TelemetryStyles.microMono,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                if (deltaFromLiveRon != null) {
                    val sign = if (deltaFromLiveRon >= 0.0) "+" else ""
                    Text(
                        text = "$sign${Formatters.number(deltaFromLiveRon, 2)}",
                        style = TelemetryStyles.microMono,
                        color = if (deltaFromLiveRon <= 0.0) MaterialTheme.colorScheme.secondary else MaterialTheme.colorScheme.error
                    )
                }
            }
        }
    }
}

private fun formatIntervalWindow(slotIndex: Int): String {
    val startMin = (slotIndex.coerceIn(0, 95)) * 15
    val endMin = startMin + 15
    return String.format(
        Locale.US,
        "%02d:%02d–%02d:%02d",
        startMin / 60,
        startMin % 60,
        endMin / 60,
        endMin % 60
    )
}

private fun blendArrays(
    from: FloatArray,
    to: FloatArray,
    t: Float,
    fallback: FloatArray
): FloatArray {
    if (to.size != fallback.size) return fallback.copyOf()
    return FloatArray(fallback.size) { idx ->
        val a = from.getOrElse(idx) { to[idx] }
        val b = to[idx]
        a + (b - a) * t
    }
}
