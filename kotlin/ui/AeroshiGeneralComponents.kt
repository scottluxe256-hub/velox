package com.scott.aeroshi.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.layout.onSizeChanged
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
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val borderColor by animateColorAsState(
        targetValue = if (pressed && enabled) AeroshiColors.SlateBorderStrong else AeroshiColors.SlateBorder,
        animationSpec = tween(120),
        label = "gridDropBorder",
    )
    val shape = RoundedCornerShape(16.dp)
    val fillBrush = remember {
        Brush.verticalGradient(
            0.00f to AeroshiColors.Slate3.copy(alpha = 0.14f),
            0.55f to AeroshiColors.Slate1.copy(alpha = 0.22f),
            1.00f to AeroshiColors.Slate1.copy(alpha = 0.30f),
        )
    }

    Column(
        modifier = modifier
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .fauxGlassSurface(
                shape = shape,
                fillBrush = fillBrush,
                borderColor = borderColor,
                topRimAlpha = 0.18f,
                bottomRimAlpha = 0.08f,
            )
            .clip(shape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 13.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier
                    .size(30.dp)
                    .fauxGlassSurface(
                        shape = RoundedCornerShape(9.dp),
                        fillBrush = AeroshiGradients.GlassCircle,
                        borderColor = AeroshiColors.SlateBorder,
                        topRimAlpha = 0.18f,
                        bottomRimAlpha = 0.06f,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = AeroshiColors.TextActiveTab,
                    modifier = Modifier.size(15.dp),
                )
            }
            Icon(
                imageVector = Lucide.ChevronsUpDown,
                contentDescription = null,
                tint = AeroshiColors.TextMuted,
                modifier = Modifier.size(14.dp),
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = label,
                color = AeroshiColors.TextMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = value,
                color = AeroshiColors.TextPrimary,
                style = TextStyle(
                    fontFamily = IbmPlexSans,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                    fontFeatureSettings = "tnum",
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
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
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val bgAlpha = if (pressed && enabled) 0.14f else 0f

    Row(
        modifier = modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .clip(RoundedCornerShape(12.dp))
            .background(AeroshiColors.Slate3.copy(alpha = bgAlpha))
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            modifier = Modifier.weight(1f),
        ) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .fauxGlassSurface(
                        shape = CircleShape,
                        fillBrush = AeroshiGradients.GlassCircle,
                        borderColor = AeroshiColors.SlateBorder,
                        topRimAlpha = 0.16f,
                        bottomRimAlpha = 0.05f,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = AeroshiColors.TextMuted,
                    modifier = Modifier.size(14.dp),
                )
            }
            Text(
                text = label,
                color = AeroshiColors.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(modifier = Modifier.width(8.dp))
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = value,
                color = AeroshiColors.TextActiveTab,
                style = TextStyle(
                    fontFamily = IbmPlexSans,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                ),
                maxLines = 1,
            )
            Icon(
                imageVector = Lucide.ChevronsUpDown,
                contentDescription = null,
                tint = AeroshiColors.TextMuted,
                modifier = Modifier.size(13.dp),
            )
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
    Row(
        modifier = modifier.graphicsLayer { alpha = if (enabled) 1f else 0.45f },
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        options.forEach { (item, label) ->
            val active = item == selected
            val borderColor by animateColorAsState(
                targetValue = if (active) AeroshiColors.SlateBorderStrong else AeroshiColors.SlateBorder,
                animationSpec = tween(140),
                label = "pillBorder",
            )
            val bgColor by animateColorAsState(
                targetValue = if (active) AeroshiColors.Slate4.copy(alpha = 0.28f) else AeroshiColors.Slate1.copy(alpha = 0.28f),
                animationSpec = tween(140),
                label = "pillBg",
            )
            val textColor by animateColorAsState(
                targetValue = if (active) AeroshiColors.TextActiveTab else AeroshiColors.TextMuted,
                animationSpec = tween(140),
                label = "pillText",
            )

            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .background(bgColor)
                    .border(width = 1.dp, color = borderColor, shape = RoundedCornerShape(10.dp))
                    .clickable(
                        enabled = enabled,
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        role = Role.Tab,
                        onClick = { onSelect(item) },
                    )
                    .padding(horizontal = 12.dp, vertical = 7.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = label,
                    color = textColor,
                    fontSize = 11.5.sp,
                    fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
                    maxLines = 1,
                    softWrap = false,
                )
            }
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
) {
    val safeMin = valueRange.first
    val safeMax = valueRange.last.coerceAtLeast(safeMin)
    val span = (safeMax - safeMin).toFloat()
    val safeStep = step.coerceAtLeast(1)
    val currentValue = value.coerceIn(safeMin, safeMax)
    val rawFraction = if (span > 0f) (currentValue - safeMin) / span else 0f

    val layoutDir = LocalLayoutDirection.current
    val isRtl = layoutDir == LayoutDirection.Rtl
    var widthPx by remember { mutableFloatStateOf(1f) }
    val latestOnChange by rememberUpdatedState(onValueChange)
    val latestMin by rememberUpdatedState(safeMin)
    val latestMax by rememberUpdatedState(safeMax)
    val latestStep by rememberUpdatedState(safeStep)
    val latestEnabled by rememberUpdatedState(enabled)

    fun dispatchPosition(x: Float) {
        if (!latestEnabled || widthPx <= 0f || latestMax <= latestMin) return
        val raw = (x / widthPx).coerceIn(0f, 1f)
        val logical = if (isRtl) 1f - raw else raw
        val mapped = latestMin + logical * (latestMax - latestMin)
        val snapped = (((mapped - latestMin) / latestStep).roundToInt() * latestStep + latestMin)
            .coerceIn(latestMin, latestMax)
        latestOnChange(snapped)
    }

    val trackBg = AeroshiColors.Slate1.copy(alpha = 0.72f)
    val trackFill = POPUP_ACCENT_COLOR.copy(alpha = 0.90f)
    val thumbColor = AeroshiColors.TextActiveTab
    val thumbRing = Color.White.copy(alpha = 0.35f)

    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(30.dp)
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .onSizeChanged { widthPx = it.width.toFloat().coerceAtLeast(1f) }
            .pointerInput(enabled, safeMin, safeMax, safeStep, isRtl) {
                if (!enabled || safeMax <= safeMin) return@pointerInput
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val drag = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ ->
                        change.consume()
                        dispatchPosition(change.position.x)
                    }
                    if (drag != null) {
                        dispatchPosition(drag.position.x)
                        horizontalDrag(drag.id) { change ->
                            change.consume()
                            dispatchPosition(change.position.x)
                        }
                    } else {
                        val up = currentEvent.changes.firstOrNull { it.id == down.id }
                        if (up != null && !up.pressed && !up.isConsumed) {
                            dispatchPosition(up.position.x)
                        }
                    }
                }
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(22.dp),
        ) {
            val h = 4.dp.toPx()
            val y = (size.height - h) / 2f
            val r = CornerRadius(h / 2f, h / 2f)
            val pad = 8.dp.toPx()
            val usableW = (size.width - pad * 2f).coerceAtLeast(0f)
            val thumbX = if (isRtl) pad + (1f - rawFraction) * usableW else pad + rawFraction * usableW

            drawRoundRect(
                color = trackBg,
                topLeft = Offset(pad, y),
                size = Size(usableW, h),
                cornerRadius = r,
            )

            val fillStart = if (isRtl) thumbX else pad
            val fillWidth = if (isRtl) {
                (pad + usableW - thumbX).coerceAtLeast(0f)
            } else {
                (thumbX - pad).coerceAtLeast(0f)
            }
            if (fillWidth > 0f) {
                drawRoundRect(
                    color = trackFill,
                    topLeft = Offset(fillStart, y),
                    size = Size(fillWidth, h),
                    cornerRadius = r,
                )
            }

            drawCircle(
                color = thumbRing,
                radius = 9.5.dp.toPx(),
                center = Offset(thumbX, size.height / 2f),
            )
            drawCircle(
                color = thumbColor,
                radius = 7.dp.toPx(),
                center = Offset(thumbX, size.height / 2f),
            )
        }
    }
}

/**
 * Wrapper kompatibilitas agar seluruh pemanggil lama (`AeroshiOneGeneral` & `AeroshiGeneralAudio`)
 * otomatis memakai pop-up modal faux-glass terpusat.
 */
@Composable
fun <T> AeroshiOptionBottomSheet(
    title: String,
    subtitle: String? = null,
    options: List<SheetOption<T>>,
    selected: T,
    onSelect: (T) -> Unit,
    onDismiss: () -> Unit,
    closeContentDescription: String = "Close",
) {
    AeroshiOptionPopup(
        title = title,
        subtitle = subtitle,
        options = options,
        selected = selected,
        onSelect = onSelect,
        onDismiss = onDismiss,
        closeContentDescription = closeContentDescription,
    )
}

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

    LaunchedEffect(Unit) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = POPUP_ENTER_MS, easing = POPUP_EASING),
        )
    }

    fun dismissAnimated(afterSelect: (() -> Unit)? = null) {
        if (isClosing) return
        isClosing = true
        afterSelect?.invoke()
        scope.launch {
            progress.animateTo(
                targetValue = 0f,
                animationSpec = tween(durationMillis = POPUP_EXIT_MS, easing = POPUP_EASING),
            )
            onDismiss()
        }
    }

    val cardShape = RoundedCornerShape(22.dp)
    val cardFill = remember {
        Brush.verticalGradient(
            0.00f to Color(0xFF1B202B).copy(alpha = 0.96f),
            0.28f to Color(0xFF11141C).copy(alpha = 0.97f),
            1.00f to Color(0xFF0A0C11).copy(alpha = 0.98f),
        )
    }
    val dividerColor = AeroshiColors.SlateBorder.copy(alpha = 0.42f)

    val listState = rememberLazyListState()
    val selectedIndex = remember(options, selected) {
        options.indexOfFirst { it.value == selected }
    }
    val showTopFade by remember { derivedStateOf { listState.canScrollBackward } }
    val showBottomFade by remember { derivedStateOf { listState.canScrollForward } }

    LaunchedEffect(Unit) {
        if (selectedIndex >= 3) {
            listState.scrollToItem((selectedIndex - 1).coerceAtLeast(0))
        }
    }

    Dialog(
        onDismissRequest = { dismissAnimated() },
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                .clickable(
                    interactionSource = remember { MutableInteractionSource() },
                    indication = null,
                    onClick = { dismissAnimated() },
                )
                .padding(horizontal = 20.dp, vertical = 28.dp),
            contentAlignment = Alignment.Center,
        ) {
            val maxCardHeight = (maxHeight * 0.72f).coerceAtMost(500.dp)

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 400.dp)
                    .heightIn(max = maxCardHeight)
                    .graphicsLayer {
                        val p = progress.value.coerceIn(0f, 1f)
                        alpha = p
                        val s = 0.94f + 0.06f * p
                        scaleX = s
                        scaleY = s
                    }
                    .fauxGlassSurface(
                        shape = cardShape,
                        fillBrush = cardFill,
                        borderColor = AeroshiColors.SlateBorderStrong.copy(alpha = 0.72f),
                        topRimAlpha = 0.30f,
                        bottomRimAlpha = 0.10f,
                    )
                    .clip(cardShape)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = {},
                    ),
            ) {
                // Header sticky: Judul + Subtitle + Tombol silang (X) kanan atas
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 18.dp, end = 14.dp, top = 16.dp, bottom = 14.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Column(
                        modifier = Modifier.weight(1f),
                        verticalArrangement = Arrangement.spacedBy(2.dp),
                    ) {
                        Text(
                            text = title,
                            color = AeroshiColors.TextPrimary,
                            fontSize = 15.5.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        if (!subtitle.isNullOrBlank()) {
                            Text(
                                text = subtitle,
                                color = AeroshiColors.TextMuted,
                                fontSize = 11.5.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    }

                    Spacer(modifier = Modifier.width(12.dp))

                    Box(
                        modifier = Modifier
                            .size(30.dp)
                            .fauxGlassSurface(
                                shape = CircleShape,
                                fillBrush = AeroshiGradients.GlassCircle,
                                borderColor = AeroshiColors.SlateBorder.copy(alpha = 0.72f),
                                topRimAlpha = 0.22f,
                                bottomRimAlpha = 0.06f,
                            )
                            .clip(CircleShape)
                            .clickable(
                                interactionSource = remember { MutableInteractionSource() },
                                indication = null,
                                role = Role.Button,
                                onClick = { dismissAnimated() },
                            ),
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            imageVector = Lucide.X,
                            contentDescription = closeContentDescription,
                            tint = AeroshiColors.TextPrimary.copy(alpha = 0.80f),
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }

                // Garis pemisah tipis antara header dan daftar opsi
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(dividerColor),
                )

                // Area scroll internal: menyesuaikan isi saat pendek, scroll saat melebihi maxCardHeight
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f, fill = false),
                ) {
                    LazyColumn(
                        state = listState,
                        modifier = Modifier.fillMaxWidth(),
                        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        items(options) { opt ->
                            val isSelected = opt.value == selected
                            val rowShape = RoundedCornerShape(14.dp)
                            val rowModifier = if (isSelected && opt.enabled) {
                                Modifier
                                    .fillMaxWidth()
                                    .clip(rowShape)
                                    .background(AeroshiColors.Slate4.copy(alpha = 0.22f))
                                    .border(1.dp, AeroshiColors.SlateBorderStrong, rowShape)
                            } else {
                                Modifier
                                    .fillMaxWidth()
                                    .clip(rowShape)
                            }

                            Row(
                                modifier = rowModifier
                                    .graphicsLayer { alpha = if (opt.enabled) 1f else 0.42f }
                                    .clickable(
                                        enabled = opt.enabled,
                                        interactionSource = remember { MutableInteractionSource() },
                                        indication = null,
                                        role = Role.RadioButton,
                                        onClick = { dismissAnimated { onSelect(opt.value) } },
                                    )
                                    .padding(horizontal = 14.dp, vertical = 13.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Row(
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                                    ) {
                                        Text(
                                            text = opt.label,
                                            color = if (isSelected && opt.enabled) {
                                                AeroshiColors.TextActiveTab
                                            } else {
                                                AeroshiColors.TextPrimary.copy(alpha = 0.90f)
                                            },
                                            style = TextStyle(
                                                fontFamily = IbmPlexSans,
                                                fontSize = 14.sp,
                                                fontWeight = if (isSelected) FontWeight.SemiBold else FontWeight.Medium,
                                                fontFeatureSettings = "tnum",
                                            ),
                                        )
                                        if (!opt.badge.isNullOrBlank()) {
                                            Box(
                                                modifier = Modifier
                                                    .clip(CircleShape)
                                                    .background(AeroshiColors.Slate1.copy(alpha = 0.50f))
                                                    .border(1.dp, AeroshiColors.SlateBorder, CircleShape)
                                                    .padding(horizontal = 7.dp, vertical = 2.dp),
                                            ) {
                                                Text(
                                                    text = opt.badge,
                                                    color = AeroshiColors.TextMuted,
                                                    fontSize = 9.5.sp,
                                                    fontWeight = FontWeight.Medium,
                                                )
                                            }
                                        }
                                    }
                                    if (!opt.subtitle.isNullOrBlank()) {
                                        Text(
                                            text = opt.subtitle,
                                            color = AeroshiColors.TextMuted,
                                            fontSize = 11.5.sp,
                                            maxLines = 2,
                                            overflow = TextOverflow.Ellipsis,
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(12.dp))

                                if (isSelected && opt.enabled) {
                                    Box(
                                        modifier = Modifier
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .background(POPUP_ACCENT_COLOR),
                                        contentAlignment = Alignment.Center,
                                    ) {
                                        Icon(
                                            imageVector = Lucide.Check,
                                            contentDescription = null,
                                            tint = Color.White,
                                            modifier = Modifier.size(12.dp),
                                        )
                                    }
                                } else {
                                    Box(
                                        modifier = Modifier
                                            .size(20.dp)
                                            .clip(CircleShape)
                                            .border(
                                                width = 1.5.dp,
                                                color = if (opt.enabled) {
                                                    AeroshiColors.Slate3.copy(alpha = 0.55f)
                                                } else {
                                                    AeroshiColors.Slate3.copy(alpha = 0.25f)
                                                },
                                                shape = CircleShape,
                                            ),
                                    )
                                }
                            }
                        }
                    }

                    // Feather tipis atas & bawah (0 blur GPU) sebagai penanda scroll internal
                    androidx.compose.animation.AnimatedVisibility(
                        visible = showTopFade,
                        enter = fadeIn(tween(120)),
                        exit = fadeOut(tween(120)),
                        modifier = Modifier.align(Alignment.TopCenter),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(20.dp)
                                .background(
                                    Brush.verticalGradient(
                                        0.0f to Color(0xFF121620),
                                        1.0f to Color.Transparent,
                                    ),
                                ),
                        )
                    }

                    androidx.compose.animation.AnimatedVisibility(
                        visible = showBottomFade,
                        enter = fadeIn(tween(120)),
                        exit = fadeOut(tween(120)),
                        modifier = Modifier.align(Alignment.BottomCenter),
                    ) {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(22.dp)
                                .background(
                                    Brush.verticalGradient(
                                        0.0f to Color.Transparent,
                                        1.0f to Color(0xFF0A0C11),
                                    ),
                                ),
                        )
                    }
                }
            }
        }
    }
}
