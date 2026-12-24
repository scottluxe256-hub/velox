package com.scott.aeroshi.ui

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.layout.positionInParent
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.ChevronsUpDown
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Minus
import com.composables.icons.lucide.Plus
import com.composables.icons.lucide.X
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private const val POPUP_ENTER_MS = 180
private const val POPUP_EXIT_MS = 110
private val POPUP_EASING = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private val POPUP_ACCENT_COLOR = Color(0xFF646B8E)

data class SheetOption<T>(
    val value: T,
    val label: String,
    val subtitle: String? = null,
    val badge: String? = null,
    val enabled: Boolean = true,
)

@Composable
fun AeroshiGridDropdownCard(
    icon: ImageVector,
    label: String,
    value: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPlaceholder: Boolean = false,
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val border by animateColorAsState(if (pressed && enabled) AeroshiColors.SlateBorderStrong else AeroshiColors.SlateBorder, tween(120), label = "gridDropBorder")
    val shape = RoundedCornerShape(16.dp)
    val fill = remember { Brush.verticalGradient(0f to AeroshiColors.Slate3.copy(0.14f), 0.55f to AeroshiColors.Slate1.copy(0.22f), 1f to AeroshiColors.Slate1.copy(0.30f)) }

    Column(
        modifier = modifier.graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .fauxGlassSurface(shape = shape, fillBrush = fill, borderColor = border, topRimAlpha = 0.18f, bottomRimAlpha = 0.08f)
            .clip(shape).clickable(enabled = enabled, interactionSource = src, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 13.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier.size(30.dp).fauxGlassSurface(RoundedCornerShape(9.dp), AeroshiGradients.GlassCircle, AeroshiColors.SlateBorder, 0.18f, 0.06f),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, null, tint = if (isPlaceholder) AeroshiColors.TextMuted else AeroshiColors.TextActiveTab, modifier = Modifier.size(15.dp)) }
            Icon(Lucide.ChevronsUpDown, null, tint = AeroshiColors.TextMuted, modifier = Modifier.size(14.dp))
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(label, color = AeroshiColors.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                text = value,
                color = if (isPlaceholder) AeroshiColors.TextMuted else AeroshiColors.TextPrimary,
                style = TextStyle(fontFamily = IbmPlexSans, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
                maxLines = 1, overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

@Composable
fun AeroshiSettingRow(
    icon: ImageVector,
    label: String,
    value: String,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    isPlaceholder: Boolean = false,
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()

    Row(
        modifier = modifier.fillMaxWidth().graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .clip(RoundedCornerShape(12.dp)).background(AeroshiColors.Slate3.copy(alpha = if (pressed && enabled) 0.14f else 0f))
            .clickable(enabled = enabled, interactionSource = src, indication = null, role = Role.Button, onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                Modifier.size(28.dp).fauxGlassSurface(CircleShape, AeroshiGradients.GlassCircle, AeroshiColors.SlateBorder, 0.16f, 0.05f),
                contentAlignment = Alignment.Center,
            ) { Icon(icon, null, tint = AeroshiColors.TextMuted, modifier = Modifier.size(14.dp)) }
            Text(label, color = AeroshiColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Spacer(Modifier.width(8.dp))
        Row(Modifier.weight(1f, fill = false), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = value,
                color = if (isPlaceholder) AeroshiColors.TextMuted else AeroshiColors.TextActiveTab,
                style = TextStyle(fontFamily = IbmPlexSans, fontSize = 12.5.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false),
            )
            Icon(Lucide.ChevronsUpDown, null, tint = AeroshiColors.TextMuted, modifier = Modifier.size(13.dp))
        }
    }
}

@Composable
fun <T> AeroshiPillSelector(
    options: List<Pair<T, String>>,
    selected: T,
    enabled: Boolean,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(10.dp)
    val compact = options.size >= 4
    Row(
        modifier = modifier
            .then(if (compact) Modifier.horizontalScroll(rememberScrollState()) else Modifier)
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f },
        horizontalArrangement = Arrangement.spacedBy(if (compact) 5.dp else 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEach { (item, label) ->
            val active = item == selected
            val border by animateColorAsState(if (active) AeroshiColors.SlateBorderStrong else AeroshiColors.SlateBorder, tween(140), label = "pillBorder")
            val bg by animateColorAsState(if (active) AeroshiColors.Slate4.copy(0.28f) else AeroshiColors.Slate1.copy(0.28f), tween(140), label = "pillBg")
            val text by animateColorAsState(if (active) AeroshiColors.TextActiveTab else AeroshiColors.TextMuted, tween(140), label = "pillText")
            Box(
                Modifier.clip(shape).background(bg).border(1.dp, border, shape)
                    .clickable(enabled = enabled, interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Tab) { onSelect(item) }
                    .padding(horizontal = if (compact) 9.dp else 12.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) { Text(label, color = text, fontSize = if (compact) 11.sp else 11.5.sp, fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, softWrap = false) }
        }
    }
}

@Composable
fun AeroshiGlassSlider(
    value: Int,
    valueRange: IntRange,
    step: Int = 1,
    enabled: Boolean,
    onValueChange: (Int) -> Unit,
    modifier: Modifier = Modifier,
    minusContentDescription: String = "Decrease",
    plusContentDescription: String = "Increase",
) {
    val safeMin = valueRange.first
    val safeMax = valueRange.last.coerceAtLeast(safeMin)
    val safeStep = step.coerceAtLeast(1)
    val current = value.coerceIn(safeMin, safeMax)
    val span = (safeMax - safeMin).toFloat()
    val rawFrac = if (span > 0f) (current - safeMin) / span else 0f

    val isRtl = LocalLayoutDirection.current == LayoutDirection.Rtl
    val padPx = with(LocalDensity.current) { 8.dp.toPx() }
    var widthPx by remember { mutableFloatStateOf(1f) }
    var isDragging by remember { mutableStateOf(false) }
    var needsReleaseSnap by remember { mutableStateOf(false) }
    var dragFrac by remember { mutableFloatStateOf(rawFrac) }
    val settledFrac = remember { Animatable(rawFrac) }

    val latestOnChange by rememberUpdatedState(onValueChange)
    val latestCurrent by rememberUpdatedState(current)
    val latestMin by rememberUpdatedState(safeMin)
    val latestMax by rememberUpdatedState(safeMax)
    val latestStep by rememberUpdatedState(safeStep)

    LaunchedEffect(rawFrac, isDragging) {
        if (!isDragging) {
            if (needsReleaseSnap) { needsReleaseSnap = false; settledFrac.snapTo(dragFrac) }
            settledFrac.animateTo(rawFrac, tween(110, easing = POPUP_EASING))
        }
    }

    fun calcFromX(x: Float): Pair<Float, Int> {
        val usable = (widthPx - padPx * 2f).coerceAtLeast(1f)
        val raw = ((x - padPx) / usable).coerceIn(0f, 1f)
        val logical = if (isRtl) 1f - raw else raw
        val mapped = latestMin + logical * (latestMax - latestMin)
        val snapped = (((mapped - latestMin) / latestStep).roundToInt() * latestStep + latestMin).coerceIn(latestMin, latestMax)
        return logical to snapped
    }

    val trackBg = AeroshiColors.Slate1.copy(alpha = 0.72f)
    val trackFill = POPUP_ACCENT_COLOR.copy(alpha = 0.90f)
    val thumbColor = AeroshiColors.TextActiveTab
    val thumbRing = Color.White.copy(alpha = 0.35f)

    Row(
        modifier = modifier.fillMaxWidth().graphicsLayer { alpha = if (enabled) 1f else 0.45f },
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        SliderStepButton(Lucide.Minus, minusContentDescription, enabled && current > safeMin) {
            onValueChange((current - safeStep).coerceIn(safeMin, safeMax))
        }
        Box(
            modifier = Modifier.weight(1f).height(32.dp)
                .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
                .pointerInput(enabled, safeMin, safeMax, safeStep, isRtl, padPx) {
                    if (!enabled || safeMax <= safeMin) return@pointerInput
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        var lastEmitted = latestCurrent
                        try {
                            val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ ->
                                change.consume()
                                val (logical, snapped) = calcFromX(change.position.x)
                                isDragging = true
                                dragFrac = logical
                                if (snapped != lastEmitted) { lastEmitted = snapped; latestOnChange(snapped) }
                            }
                            if (drag != null) {
                                horizontalDrag(drag.id) { change ->
                                    change.consume()
                                    val (logical, snapped) = calcFromX(change.position.x)
                                    dragFrac = logical
                                    if (snapped != lastEmitted) { lastEmitted = snapped; latestOnChange(snapped) }
                                }
                            } else {
                                val up = currentEvent.changes.firstOrNull { it.id == down.id }
                                if (up != null && !up.pressed && !up.isConsumed) {
                                    val (_, snapped) = calcFromX(up.position.x)
                                    if (snapped != lastEmitted) latestOnChange(snapped)
                                }
                            }
                        } finally {
                            if (isDragging) { needsReleaseSnap = true; isDragging = false }
                        }
                    }
                },
            contentAlignment = Alignment.Center,
        ) {
            Canvas(Modifier.fillMaxWidth().height(22.dp)) {
                val frac = if (isDragging) dragFrac else settledFrac.value
                val h = 4.dp.toPx()
                val y = (size.height - h) / 2f
                val r = CornerRadius(h / 2f, h / 2f)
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
        SliderStepButton(Lucide.Plus, plusContentDescription, enabled && current < safeMax) {
            onValueChange((current + safeStep).coerceIn(safeMin, safeMax))
        }
    }
}

@Composable
fun AeroshiGlassSlider(
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    step: Float = 0.1f,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    minusContentDescription: String = "Decrease",
    plusContentDescription: String = "Increase",
) {
    val safeStep = step.coerceAtLeast(0.001f)
    val min = valueRange.start
    val max = valueRange.endInclusive.coerceAtLeast(min)
    val steps = ((max - min) / safeStep).roundToInt().coerceAtLeast(0)
    val cur = ((value.coerceIn(min, max) - min) / safeStep).roundToInt().coerceIn(0, steps)
    val factor = when { safeStep < 0.01f -> 1000f; safeStep < 0.1f -> 100f; safeStep < 1f -> 10f; else -> 1f }
    AeroshiGlassSlider(
        value = cur, valueRange = 0..steps, step = 1, enabled = enabled,
        onValueChange = { idx ->
            val v = (min + idx * safeStep).coerceIn(min, max)
            onValueChange(((v * factor).roundToInt() / factor).coerceIn(min, max))
        },
        modifier = modifier,
        minusContentDescription = minusContentDescription,
        plusContentDescription = plusContentDescription,
    )
}

@Composable
private fun SliderStepButton(icon: ImageVector, contentDescription: String, enabled: Boolean, onClick: () -> Unit) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    Box(
        modifier = Modifier.size(30.dp)
            .graphicsLayer {
                val s = if (pressed && enabled) 0.84f else 1f
                scaleX = s; scaleY = s
                alpha = when { !enabled -> 0.28f; pressed -> 0.62f; else -> 0.90f }
            }
            .clickable(enabled = enabled, interactionSource = src, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { Icon(icon, contentDescription, tint = AeroshiColors.TextActiveTab, modifier = Modifier.size(16.dp)) }
}

/** Wrapper kompatibilitas agar pemanggil lama otomatis memakai pop-up faux-glass terpusat. */
@Composable
fun <T> AeroshiOptionBottomSheet(
    title: String,
    subtitle: String? = null,
    options: List<SheetOption<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
    closeContentDescription: String = "Close",
) = AeroshiOptionPopup(title, subtitle, options, selected, onSelect, onDismiss, closeContentDescription)

@Composable
fun <T> AeroshiOptionPopup(
    title: String,
    subtitle: String? = null,
    options: List<SheetOption<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
    closeContentDescription: String = "Close",
) {
    val scope = rememberCoroutineScope()
    val progress = remember { Animatable(0f) }
    var isClosing by remember { mutableStateOf(false) }

    LaunchedEffect(Unit) { progress.animateTo(1f, tween(POPUP_ENTER_MS, easing = POPUP_EASING)) }

    fun dismissAnimated(afterSelect: (() -> Unit)? = null) {
        if (isClosing) return
        isClosing = true
        afterSelect?.invoke()
        scope.launch { progress.animateTo(0f, tween(POPUP_EXIT_MS, easing = POPUP_EASING)); onDismiss() }
    }

    val cardShape = RoundedCornerShape(22.dp)
    val rowShape = RoundedCornerShape(14.dp)
    val cardFill = remember {
        Brush.verticalGradient(0f to Color(0xFF1B202B).copy(0.96f), 0.28f to Color(0xFF11141C).copy(0.97f), 1f to Color(0xFF0A0C11).copy(0.98f))
    }
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    val fadePx = with(density) { 20.dp.toPx() }.coerceAtLeast(1f)
    val selectedIndex = remember(options, selected) { options.indexOfFirst { it.value == selected } }
    var selectedTopPx by remember { mutableIntStateOf(-1) }
    var didAutoScroll by remember { mutableStateOf(false) }

    LaunchedEffect(selectedTopPx) {
        if (!didAutoScroll && selectedIndex >= 3 && selectedTopPx > 0) {
            didAutoScroll = true
            scrollState.scrollTo((selectedTopPx - with(density) { 56.dp.roundToPx() }).coerceAtLeast(0))
        }
    }

    Dialog(onDismissRequest = { dismissAnimated() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(
            modifier = Modifier.fillMaxSize()
                .clickable(remember { MutableInteractionSource() }, null) { dismissAnimated() }
                .padding(horizontal = 20.dp, vertical = 28.dp),
            contentAlignment = Alignment.Center,
        ) {
            val maxCardH = (maxHeight * 0.72f).coerceAtMost(500.dp)
            Column(
                modifier = Modifier.fillMaxWidth().widthIn(max = 400.dp).heightIn(max = maxCardH)
                    .graphicsLayer {
                        val p = progress.value.coerceIn(0f, 1f)
                        alpha = p; val s = 0.94f + 0.06f * p; scaleX = s; scaleY = s
                    }
                    .fauxGlassSurface(cardShape, cardFill, AeroshiColors.SlateBorderStrong.copy(0.72f), 0.30f, 0.10f)
                    .clip(cardShape).clickable(remember { MutableInteractionSource() }, null) {},
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 18.dp, end = 14.dp, top = 16.dp, bottom = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(title, color = AeroshiColors.TextPrimary, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        if (!subtitle.isNullOrBlank()) Text(subtitle, color = AeroshiColors.TextMuted, fontSize = 11.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                    }
                    Spacer(Modifier.width(12.dp))
                    Box(
                        Modifier.size(30.dp)
                            .fauxGlassSurface(CircleShape, AeroshiGradients.GlassCircle, AeroshiColors.SlateBorder.copy(0.72f), 0.22f, 0.06f)
                            .clip(CircleShape)
                            .clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { dismissAnimated() },
                        contentAlignment = Alignment.Center,
                    ) { Icon(Lucide.X, closeContentDescription, tint = AeroshiColors.TextPrimary.copy(0.80f), modifier = Modifier.size(14.dp)) }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(AeroshiColors.SlateBorder.copy(0.42f)))

                Box(Modifier.fillMaxWidth().weight(1f, fill = false)) {
                    Column(
                        Modifier.fillMaxWidth().verticalScroll(scrollState).padding(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        options.forEach { opt ->
                            val isSelected = opt.value == selected
                            val rowBase = if (isSelected && opt.enabled) {
                                Modifier.fillMaxWidth().clip(rowShape).background(AeroshiColors.Slate4.copy(0.22f)).border(1.dp, AeroshiColors.SlateBorderStrong, rowShape)
                            } else Modifier.fillMaxWidth().clip(rowShape)

                            Row(
                                modifier = rowBase
                                    .onGloballyPositioned { if (isSelected && selectedTopPx < 0) selectedTopPx = it.positionInParent().y.roundToInt() }
                                    .graphicsLayer { alpha = if (opt.enabled) 1f else 0.42f }
                                    .clickable(enabled = opt.enabled, interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.RadioButton) { dismissAnimated { onSelect(opt.value) } }
                                    .padding(horizontal = 14.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                        Text(
                                            text = opt.label,
                                            color = if (isSelected && opt.enabled) AeroshiColors.TextActiveTab else AeroshiColors.TextPrimary.copy(0.90f),
                                            style = TextStyle(fontFamily = IbmPlexSans, fontSize = 14.sp, fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium, fontFeatureSettings = "tnum"),
                                        )
                                        if (!opt.badge.isNullOrBlank()) {
                                            Box(
                                                Modifier.clip(CircleShape).background(AeroshiColors.Slate1.copy(0.50f)).border(1.dp, AeroshiColors.SlateBorder, CircleShape)
                                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                                            ) { Text(opt.badge, color = AeroshiColors.TextMuted, fontSize = 9.5.sp, fontWeight = FontWeight.Medium) }
                                        }
                                    }
                                    if (!opt.subtitle.isNullOrBlank()) Text(opt.subtitle, color = AeroshiColors.TextMuted, fontSize = 11.5.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                                Spacer(Modifier.width(12.dp))
                                if (isSelected && opt.enabled) {
                                    Box(Modifier.size(20.dp).clip(CircleShape).background(POPUP_ACCENT_COLOR), contentAlignment = Alignment.Center) {
                                        Icon(Lucide.Check, null, tint = Color.White, modifier = Modifier.size(12.dp))
                                    }
                                } else {
                                    Box(Modifier.size(20.dp).clip(CircleShape).border(1.5.dp, AeroshiColors.Slate3.copy(if (opt.enabled) 0.55f else 0.25f), CircleShape))
                                }
                            }
                        }
                    }

                    // Feather atas & bawah dibaca di graphicsLayer -> 0 recomposition saat scroll
                    Box(
                        Modifier.align(Alignment.TopCenter).fillMaxWidth().height(20.dp)
                            .graphicsLayer { alpha = (scrollState.value / fadePx).coerceIn(0f, 1f) }
                            .background(Brush.verticalGradient(0f to Color(0xFF121620), 1f to Color.Transparent)),
                    )
                    Box(
                        Modifier.align(Alignment.BottomCenter).fillMaxWidth().height(22.dp)
                            .graphicsLayer {
                                val max = scrollState.maxValue
                                alpha = if (max <= 0 || max == Int.MAX_VALUE) 0f else ((max - scrollState.value) / fadePx).coerceIn(0f, 1f)
                            }
                            .background(Brush.verticalGradient(0f to Color.Transparent, 1f to Color(0xFF0A0C11))),
                    )
                }
            }
        }
    }
}
