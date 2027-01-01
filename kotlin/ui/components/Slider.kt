package com.scott.aeroshi.ui

import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Icon
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import com.composables.icons.lucide.*
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private val SLIDER_EASING = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

@Composable
fun AeroshiGlassSlider(
    value: Int, valueRange: IntRange, step: Int = 1, enabled: Boolean,
    onValueChange: (Int) -> Unit, modifier: Modifier = Modifier,
    onPreviewChange: ((Int) -> Unit)? = null,
    minusContentDescription: String = "Decrease", plusContentDescription: String = "Increase",
) {
    val safeMin = valueRange.first; val safeMax = valueRange.last.coerceAtLeast(safeMin); val safeStep = step.coerceAtLeast(1)
    val current = value.coerceIn(safeMin, safeMax)
    val span = (safeMax - safeMin).toFloat()
    val rawFrac = if (span > 0f) (current - safeMin) / span else 0f

    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val padPx = with(LocalDensity.current) { 8.dp.toPx() }
    var widthPx by remember { mutableFloatStateOf(1f) }
    var isDragging by remember { mutableStateOf(false) }
    var dragFrac by remember { mutableFloatStateOf(rawFrac) }
    val scope = rememberCoroutineScope()
    val settledFrac = remember { Animatable(rawFrac) }
    var didIntro by remember { mutableStateOf(false) }
    var skipNextAnim by remember { mutableStateOf(false) }

    val latestOnChange by rememberUpdatedState(onValueChange)
    val latestOnPreview by rememberUpdatedState(onPreviewChange)
    val latestCurrent by rememberUpdatedState(current)
    val latestMin by rememberUpdatedState(safeMin); val latestMax by rememberUpdatedState(safeMax); val latestStep by rememberUpdatedState(safeStep)

    LaunchedEffect(rawFrac, isDragging) {
        if (!isDragging) {
            when {
                !didIntro -> {
                    didIntro = true
                    settledFrac.snapTo(0f)
                    settledFrac.animateTo(rawFrac, tween(AeroshiMotion.SLIDER_INTRO_MS, easing = AeroshiMotion.Easing))
                }
                skipNextAnim -> {
                    skipNextAnim = false
                    settledFrac.snapTo(rawFrac)
                }
                else -> {
                    settledFrac.animateTo(rawFrac, tween(220, easing = SLIDER_EASING))
                }
            }
        }
    }

    fun calcFromX(x: Float): Pair<Float, Int> {
        val usable = (widthPx - padPx * 2f).coerceAtLeast(1f)
        val raw = ((x - padPx) / usable).coerceIn(0f, 1f)
        val logical = if (isRtl) 1f - raw else raw
        val mapped = latestMin + logical * (latestMax - latestMin)
        return logical to (((mapped - latestMin) / latestStep).roundToInt() * latestStep + latestMin).coerceIn(latestMin, latestMax)
    }

    val trackBg = AeroshiColors.Slate1.copy(0.72f); val trackFill = AeroshiColors.Slate4.copy(0.90f)
    val thumbColor = AeroshiColors.TextActiveTab; val thumbRing = Color.White.copy(0.35f)

    Row(modifier.fillMaxWidth().graphicsLayer { alpha = if (enabled) 1f else 0.45f }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(2.dp)) {
        SliderStepButton(Lucide.Minus, minusContentDescription, enabled && current > safeMin) { onValueChange((current - safeStep).coerceIn(safeMin, safeMax)) }
        Box(
            Modifier.weight(1f).height(32.dp).onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
                .pointerInput(enabled, safeMin, safeMax, safeStep, isRtl, padPx) {
                    if (!enabled || safeMax <= safeMin) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var last = latestCurrent
                        try {
                            val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ ->
                                change.consume()
                                val (logical, snapped) = calcFromX(change.position.x)
                                isDragging = true
                                dragFrac = logical
                                if (snapped != last) {
                                    last = snapped
                                    latestOnPreview?.invoke(snapped)
                                    latestOnChange(snapped)
                                }
                            }
                            if (drag != null) {
                                horizontalDrag(drag.id) { change ->
                                    change.consume()
                                    val (logical, snapped) = calcFromX(change.position.x)
                                    dragFrac = logical
                                    if (snapped != last) {
                                        last = snapped
                                        latestOnPreview?.invoke(snapped)
                                        latestOnChange(snapped)
                                    }
                                }
                            } else {
                                val up = currentEvent.changes.firstOrNull { it.id == down.id }
                                if (up != null && !up.pressed && !up.isConsumed) {
                                    val (logical, snapped) = calcFromX(up.position.x)
                                    dragFrac = logical
                                    if (snapped != last) {
                                        last = snapped
                                        skipNextAnim = true
                                        latestOnPreview?.invoke(snapped)
                                        latestOnChange(snapped)
                                    }
                                }
                            }
                        } finally {
                            if (isDragging) {
                                val finalFrac = dragFrac
                                skipNextAnim = true
                                scope.launch { settledFrac.snapTo(finalFrac) }
                                isDragging = false
                                if (last != latestCurrent) {
                                    latestOnChange(last)
                                }
                            }
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxWidth().height(22.dp)) {
                val frac = if (isDragging) dragFrac else settledFrac.value
                val h = 4.dp.toPx(); val y = (size.height - h) / 2f; val r = CornerRadius(h / 2f, h / 2f)
                val usableW = (size.width - padPx * 2f).coerceAtLeast(0f)
                val thumbX = if (isRtl) padPx + (1f - frac) * usableW else padPx + frac * usableW
                drawRoundRect(trackBg, Offset(padPx, y), Size(usableW, h), r)
                val fillStart = if (isRtl) thumbX else padPx
                val fillW = (if (isRtl) padPx + usableW - thumbX else thumbX - padPx).coerceAtLeast(0f)
                if (fillW > 0f) drawRoundRect(trackFill, Offset(fillStart, y), Size(fillW, h), r)
                drawCircle(thumbRing, 9.5.dp.toPx(), Offset(thumbX, size.height / 2f))
                drawCircle(thumbColor, 7.dp.toPx(), Offset(thumbX, size.height / 2f))
            }
        }
        SliderStepButton(Lucide.Plus, plusContentDescription, enabled && current < safeMax) { onValueChange((current + safeStep).coerceIn(safeMin, safeMax)) }
    }
}

@Composable
fun AeroshiGlassSlider(
    value: Float, valueRange: ClosedFloatingPointRange<Float>, step: Float = 0.1f, enabled: Boolean,
    onValueChange: (Float) -> Unit, modifier: Modifier = Modifier,
    onPreviewChange: ((Float) -> Unit)? = null,
    minusContentDescription: String = "Decrease", plusContentDescription: String = "Increase",
) {
    val safeStep = step.coerceAtLeast(0.001f); val min = valueRange.start; val max = valueRange.endInclusive.coerceAtLeast(min)
    val steps = ((max - min) / safeStep).roundToInt().coerceAtLeast(0)
    val cur = ((value.coerceIn(min, max) - min) / safeStep).roundToInt().coerceIn(0, steps)
    val factor = when { safeStep < 0.01f -> 1000f; safeStep < 0.1f -> 100f; safeStep < 1f -> 10f; else -> 1f }
    fun mapIdx(idx: Int) = (((min + idx * safeStep).coerceIn(min, max) * factor).roundToInt() / factor).coerceIn(min, max)
    AeroshiGlassSlider(
        value = cur, valueRange = 0..steps, step = 1, enabled = enabled,
        onValueChange = { idx -> onValueChange(mapIdx(idx)) },
        onPreviewChange = onPreviewChange?.let { cb -> { idx -> cb(mapIdx(idx)) } },
        modifier = modifier, minusContentDescription = minusContentDescription, plusContentDescription = plusContentDescription,
    )
}

@Composable
private fun SliderStepButton(icon: ImageVector, contentDescription: String, enabled: Boolean, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    Box(
        Modifier.size(30.dp).graphicsLayer {
            val s = if (pressed && enabled) 0.84f else 1f; scaleX = s; scaleY = s
            alpha = when { !enabled -> 0.28f; pressed -> 0.62f; else -> 0.90f }
        }.clickable(enabled = enabled, interactionSource = src, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription, tint = AeroshiColors.TextActiveTab, modifier = Modifier.size(16.dp)) }
}

@Composable
fun AeroshiScrubberBar(progress: Float, onSeekChange: (Float) -> Unit, onSeekFinished: () -> Unit, modifier: Modifier = Modifier) {
    val clamped = progress.coerceIn(0f, 1f)
    Box(
        modifier.fillMaxWidth().height(26.dp)
            .pointerInput(Unit) { detectTapGestures { if (size.width > 0) { onSeekChange((it.x / size.width).coerceIn(0f, 1f)); onSeekFinished() } } }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { if (size.width > 0) onSeekChange((it.x / size.width).coerceIn(0f, 1f)) },
                    onHorizontalDrag = { change, _ -> change.consume(); if (size.width > 0) onSeekChange((change.position.x / size.width).coerceIn(0f, 1f)) },
                    onDragEnd = onSeekFinished, onDragCancel = onSeekFinished,
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.fillMaxWidth().height(16.dp)) {
            val trackH = 3.dp.toPx(); val y = (size.height - trackH) / 2f; val activeW = size.width * clamped; val thumbR = 6.dp.toPx()
            drawRoundRect(Color.White.copy(0.14f), Offset(0f, y), Size(size.width, trackH), CornerRadius(trackH, trackH))
            drawRoundRect(AeroshiColors.TextMuted, Offset(0f, y), Size(activeW, trackH), CornerRadius(trackH, trackH))
            drawCircle(AeroshiColors.TextActiveTab, thumbR, Offset(activeW.coerceIn(thumbR, (size.width - thumbR).coerceAtLeast(thumbR)), size.height / 2f))
        }
    }
}
