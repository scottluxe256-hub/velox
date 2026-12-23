package com.scott.aeroshi.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Archive
import com.composables.icons.lucide.ArrowRight
import com.composables.icons.lucide.Diamond
import com.composables.icons.lucide.Video
import com.composables.icons.lucide.Film
import com.composables.icons.lucide.Gamepad2
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Monitor
import com.composables.icons.lucide.Music
import com.composables.icons.lucide.PenTool
import com.composables.icons.lucide.Scale
import com.composables.icons.lucide.X
import com.composables.icons.lucide.Zap
import com.scott.aeroshi.ProgressEvent
import androidx.compose.ui.res.stringResource
import com.scott.aeroshi.R
import com.scott.aeroshi.logics.AEROSHI_SNAP_DURATION_MS
import com.scott.aeroshi.logics.AEROSHI_SNAP_EASING
import com.scott.aeroshi.logics.OneTopState
import com.scott.aeroshi.logics.lerpFloat
import com.scott.aeroshi.logics.wrapCarouselIndex
import kotlin.math.absoluteValue
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

private const val SWEEP_DURATION_MS = 500
private val SWEEP_EASING = CubicBezierEasing(0.20f, 0.80f, 0.35f, 1f)
private val DOT_ACTIVE_COLOR = Color(0xFF646B8E)

@Composable
fun AeroshiOneTopSection(
    state: OneTopState,
    containerWidth: Dp,
    horizontalPad: Dp,
    modifier: Modifier = Modifier,
) {
    val cardWidth = when {
        containerWidth >= 430.dp -> 224.dp
        containerWidth >= 380.dp -> 212.dp
        else -> 196.dp
    }

    Column(modifier = modifier.fillMaxWidth()) {
        // Strip Input Recessed Glass + Tombol Compress Elevated Glass
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPad)
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            InputVideoGlassCard(
                pickedVideo = state.pickedVideo,
                isProbing = state.isProbing,
                enabled = !state.isCompressing,
                onClick = state::openVideoPicker,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight(),
            )

            CompressGlassButton(
                preset = state.activePreset,
                sublabelOverride = state.liveCompressSublabel,
                hasVideo = state.pickedVideo != null,
                isCompressing = state.isCompressing,
                progressPercent = state.progressEvent?.percent,
                onClick = state::onCompressClick,
                modifier = Modifier.fillMaxHeight(),
            )
        }

        // Indikator tipis 1 baris saat mode Replace aktif & file audio sudah dipilih
        AnimatedVisibility(
            visible = !state.attachedAudioName.isNullOrBlank(),
            enter = fadeIn(tween(140)),
            exit = fadeOut(tween(140)),
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = horizontalPad, end = horizontalPad, top = 8.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .background(AeroshiColors.Slate1.copy(alpha = 0.42f))
                    .border(1.dp, AeroshiColors.SlateBorder.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                    .padding(horizontal = 10.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Icon(
                    imageVector = Lucide.Music,
                    contentDescription = null,
                    tint = AeroshiColors.TextActiveTab,
                    modifier = Modifier.size(12.dp),
                )
                Text(
                    text = stringResource(R.string.top_audio_replaced_fmt, state.attachedAudioName.orEmpty()),
                    color = AeroshiColors.TextMuted,
                    fontSize = 10.5.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }

        // Progress strip ramping (muncul hanya saat encode berjalan)
        AnimatedVisibility(
            visible = state.isCompressing,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(180)),
        ) {
            CompressionProgressStrip(
                progress = state.progressEvent,
                horizontalPad = horizontalPad,
            )
        }

        Spacer(modifier = Modifier.height(22.dp))

        // Header section PRESETS + Toggle ON/OFF + Counter
        val presetsLabelColor by animateColorAsState(
            targetValue = if (state.presetsEnabled) AeroshiColors.TextPrimary else AeroshiColors.TextMuted,
            animationSpec = tween(durationMillis = 200),
            label = "presetsLabelColor",
        )
        val presetsCounterColor by animateColorAsState(
            targetValue = if (state.presetsEnabled) AeroshiColors.TextMuted else AeroshiColors.Slate3,
            animationSpec = tween(durationMillis = 200),
            label = "presetsCounterColor",
        )

        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPad),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                horizontalArrangement = Arrangement.spacedBy(10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.top_presets),
                    color = presetsLabelColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.2.sp,
                )
                AeroshiGlassToggle(
                    checked = state.presetsEnabled,
                    onCheckedChange = state::onPresetsToggle,
                )
            }

            Text(
                text = if (state.presetsEnabled) {
                    "${state.activePresetIndex + 1} / ${state.presetCount}"
                } else {
                    stringResource(R.string.top_off)
                },
                color = presetsCounterColor,
                style = TextStyle(
                    fontFamily = IbmPlexSans,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                ),
            )
        }

        Spacer(modifier = Modifier.height(10.dp))

        // Carousel Looping 1-per-1 Snap + Sweep Sinkron
        PresetCarousel(
            presets = state.presets,
            pagerState = state.pagerState,
            containerWidth = containerWidth,
            cardWidth = cardWidth,
            presetsEnabled = state.presetsEnabled,
            onSelectPage = state::onSelectPage,
        )

        Spacer(modifier = Modifier.height(12.dp))

        // Dots indikator tersinkron halus real-time dengan drag jari
        PresetDotIndicator(
            presetCount = state.presetCount,
            currentPage = state.pagerState.currentPage,
            pageOffsetFraction = state.pagerState.currentPageOffsetFraction,
            onDotClick = state::onDotClick,
            modifier = Modifier.align(Alignment.CenterHorizontally),
        )
    }
}

// =============================================================================
// INPUT VIDEO CARD (Recessed Cool Slate Faux-Glass)
// =============================================================================
@Composable
fun InputVideoGlassCard(
    pickedVideo: PickedVideo?,
    isProbing: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale = animateFloatAsState(
        targetValue = if (pressed && enabled) 0.985f else 1f,
        animationSpec = tween(100),
        label = "inputCardScale",
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            pressed && enabled -> AeroshiColors.SlateBorderStrong
            pickedVideo != null -> AeroshiColors.SlateBorderStrong.copy(alpha = 0.72f)
            else -> AeroshiColors.SlateBorder
        },
        animationSpec = tween(140),
        label = "inputCardBorder",
    )

    val cardShape = RoundedCornerShape(16.dp)
    val recessedBrush = remember {
        Brush.verticalGradient(
            0.00f to AeroshiColors.Slate3.copy(alpha = 0.14f),
            0.55f to AeroshiColors.Slate1.copy(alpha = 0.24f),
            1.00f to AeroshiColors.Slate1.copy(alpha = 0.34f),
        )
    }

    Row(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                alpha = if (enabled) 1f else 0.65f
            }
            .fauxGlassSurface(
                shape = cardShape,
                fillBrush = recessedBrush,
                borderColor = borderColor,
                topRimAlpha = 0.18f,
                bottomRimAlpha = 0.08f,
            )
            .clip(cardShape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 11.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val badgeShape = RoundedCornerShape(11.dp)
        Box(
            modifier = Modifier
                .size(38.dp)
                .fauxGlassSurface(
                    shape = badgeShape,
                    fillBrush = AeroshiGradients.GlassCircle,
                    borderColor = AeroshiColors.SlateBorder,
                    topRimAlpha = 0.20f,
                    bottomRimAlpha = 0.06f,
                )
                .clip(badgeShape),
            contentAlignment = Alignment.Center,
        ) {
            val thumb = pickedVideo?.thumbnail
            if (thumb != null) {
                Image(
                    bitmap = thumb.asImageBitmap(),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = Lucide.Video,
                    contentDescription = null,
                    tint = if (pickedVideo != null) AeroshiColors.TextActiveTab else AeroshiColors.TextMuted,
                    modifier = Modifier.size(18.dp),
                )
            }
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = when {
                    isProbing -> stringResource(R.string.top_reading_video)
                    pickedVideo != null -> pickedVideo.displayName
                    else -> stringResource(R.string.top_select_video)
                },
                color = if (pickedVideo != null || isProbing) {
                    AeroshiColors.TextPrimary
                } else {
                    AeroshiColors.TextActiveTab
                },
                fontSize = 13.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = when {
                    isProbing -> stringResource(R.string.top_reading_video_sub)
                    pickedVideo != null -> pickedVideo.metaLine
                    else -> stringResource(R.string.top_select_video_sub)
                },
                color = AeroshiColors.TextMuted,
                style = TextStyle(
                    fontFamily = IbmPlexSans,
                    fontSize = 11.sp,
                    lineHeight = 14.sp,
                    fontWeight = FontWeight.Medium,
                    fontFeatureSettings = "tnum",
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

// =============================================================================
// COMPRESS ACTION BUTTON (Elevated Cool Slate Faux-Glass)
// =============================================================================
@Composable
fun CompressGlassButton(
    preset: VideoPresetTemplate,
    hasVideo: Boolean,
    isCompressing: Boolean,
    progressPercent: Double?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    sublabelOverride: String? = null,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale = animateFloatAsState(
        targetValue = if (pressed) 0.96f else 1f,
        animationSpec = tween(100),
        label = "compressBtnScale",
    )
    val borderColor by animateColorAsState(
        targetValue = when {
            pressed -> Color.White.copy(alpha = 0.42f)
            isCompressing -> AeroshiColors.SlateBorderStrong
            hasVideo -> AeroshiColors.SlateBorderStrong
            else -> AeroshiColors.SlateBorder
        },
        animationSpec = tween(140),
        label = "compressBtnBorder",
    )
    val btnShape = RoundedCornerShape(16.dp)
    val elevatedBrush = remember {
        Brush.verticalGradient(
            0.00f to AeroshiColors.Slate4.copy(alpha = 0.30f),
            0.52f to AeroshiColors.Slate3.copy(alpha = 0.16f),
            1.00f to AeroshiColors.Slate1.copy(alpha = 0.24f),
        )
    }

    val sublabel = if (isCompressing) {
        val pct = progressPercent?.roundToInt()?.coerceIn(0, 100) ?: 0
        stringResource(R.string.top_running_fmt, pct)
    } else {
        sublabelOverride ?: preset.exportSublabel
    }

    Column(
        modifier = modifier
            .graphicsLayer {
                scaleX = scale.value
                scaleY = scale.value
                alpha = if (hasVideo || isCompressing) 1f else 0.78f
            }
            .fauxGlassSurface(
                shape = btnShape,
                fillBrush = elevatedBrush,
                borderColor = borderColor,
                topRimAlpha = if (hasVideo || isCompressing) 0.30f else 0.20f,
                bottomRimAlpha = 0.10f,
            )
            .clip(btnShape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                role = Role.Button,
                onClick = onClick,
            )
            .padding(horizontal = 15.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(if (isCompressing) R.string.top_cancel else R.string.top_compress),
                color = AeroshiColors.TextActiveTab,
                fontSize = 13.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
            )
            Icon(
                imageVector = if (isCompressing) Lucide.X else Lucide.ArrowRight,
                contentDescription = null,
                tint = AeroshiColors.TextActiveTab,
                modifier = Modifier.size(14.dp),
            )
        }
        Spacer(modifier = Modifier.height(2.dp))
        Text(
            text = sublabel,
            color = AeroshiColors.TextMuted,
            style = TextStyle(
                fontFamily = IbmPlexSans,
                fontSize = 10.5.sp,
                lineHeight = 13.sp,
                fontWeight = FontWeight.Medium,
                fontFeatureSettings = "tnum",
            ),
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
fun CompressionProgressStrip(
    progress: ProgressEvent?,
    horizontalPad: Dp,
) {
    val pct = ((progress?.percent ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f)
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = horizontalPad, end = horizontalPad, top = 10.dp),
        verticalArrangement = Arrangement.spacedBy(5.dp),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(3.dp)
                .clip(CircleShape)
                .background(AeroshiColors.Slate1.copy(alpha = 0.55f)),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxWidth(fraction = pct.coerceAtLeast(0.02f))
                    .fillMaxHeight()
                    .clip(CircleShape)
                    .background(AeroshiColors.TextActiveTab),
            )
        }
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = progress?.stage?.replaceFirstChar { it.uppercase() }
                    ?: stringResource(R.string.top_starting),
                fontSize = 10.5.sp,
                color = AeroshiColors.TextMuted,
            )
            Text(
                text = if (progress != null) {
                    "${progress.percent.roundToInt()}% · ${progress.speed} · ${formatFileSize(progress.sizeBytes)}"
                } else {
                    "0%"
                },
                color = AeroshiColors.TextMuted,
                style = TextStyle(
                    fontFamily = IbmPlexSans,
                    fontSize = 10.5.sp,
                    fontFeatureSettings = "tnum",
                ),
            )
        }
    }
}

// =============================================================================
// PRESET CAROUSEL (Looping 2 Kartu Ngintip + 1-per-1 Snap + Sweep Sinkron)
// =============================================================================
@Composable
fun PresetCarousel(
    presets: List<VideoPresetTemplate>,
    pagerState: PagerState,
    containerWidth: Dp,
    cardWidth: Dp,
    presetsEnabled: Boolean,
    onSelectPage: (Int) -> Unit,
) {
    val sidePad = ((containerWidth - cardWidth) / 2f).coerceAtLeast(16.dp)

    // Transisi ON/OFF kartu (skala & redup) dibaca langsung di graphicsLayer -> mulus native Hz layar
    val enableProgress = animateFloatAsState(
        targetValue = if (presetsEnabled) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 420f,
        ),
        label = "presetsEnableProgress",
    )

    // Sweep langsung nyala pas kartu masuk area tengah (<= 0.16f) tanpa nunggu scroll diam total
    val sweepProgress = remember { Animatable(0f) }
    val activePage = pagerState.currentPage
    var sweepTargetPage by remember { mutableIntStateOf(-1) }
    var sweepRunId by remember { mutableIntStateOf(0) }
    val isArrived by remember(pagerState) {
        derivedStateOf {
            pagerState.currentPageOffsetFraction.absoluteValue <= 0.16f &&
                pagerState.currentPage == pagerState.targetPage
        }
    }

    LaunchedEffect(activePage, isArrived, presetsEnabled) {
        if (!presetsEnabled) {
            sweepTargetPage = -1
            return@LaunchedEffect
        }
        if (isArrived && sweepTargetPage != activePage) {
            sweepTargetPage = activePage
            sweepRunId++
        }
    }

    LaunchedEffect(sweepRunId, presetsEnabled) {
        if (!presetsEnabled || sweepTargetPage == -1) {
            sweepProgress.snapTo(0f)
        } else {
            sweepProgress.snapTo(0f)
            sweepProgress.animateTo(
                targetValue = 1f,
                animationSpec = tween(
                    durationMillis = SWEEP_DURATION_MS,
                    easing = SWEEP_EASING,
                ),
            )
        }
    }

    val flingBehavior = PagerDefaults.flingBehavior(
        state = pagerState,
        pagerSnapDistance = PagerSnapDistance.atMost(1),
        snapAnimationSpec = tween(
            durationMillis = AEROSHI_SNAP_DURATION_MS,
            easing = AEROSHI_SNAP_EASING,
        ),
        snapPositionalThreshold = 0.25f,
    )

    Box(modifier = Modifier.fillMaxWidth()) {
        HorizontalPager(
            state = pagerState,
            pageSize = PageSize.Fixed(cardWidth),
            contentPadding = PaddingValues(horizontal = sidePad),
            pageSpacing = 12.dp,
            beyondViewportPageCount = 2,
            flingBehavior = flingBehavior,
            modifier = Modifier.fillMaxWidth(),
        ) { page ->
            val preset = presets[wrapCarouselIndex(page, presets.size)]
            val pageOffset = (
                (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                ).absoluteValue.coerceIn(0f, 1f)
            val isActive = pageOffset < 0.35f

            PresetCard(
                preset = preset,
                pageOffset = pageOffset,
                isActive = isActive,
                presetsEnabled = presetsEnabled,
                enableProgressProvider = { enableProgress.value },
                isSweepTarget = presetsEnabled && page == sweepTargetPage,
                sweepProgressProvider = { sweepProgress.value },
                onClick = { onSelectPage(page) },
                modifier = Modifier.fillMaxWidth(),
            )
        }

        // Feather OLED kiri (0 blur GPU)
        Box(
            modifier = Modifier
                .align(Alignment.CenterStart)
                .width(34.dp)
                .height(172.dp)
                .background(
                    Brush.horizontalGradient(
                        0.0f to AeroshiColors.Oled,
                        0.45f to AeroshiColors.Oled.copy(alpha = 0.65f),
                        1.0f to Color.Transparent,
                    ),
                ),
        )
        // Feather OLED kanan (0 blur GPU)
        Box(
            modifier = Modifier
                .align(Alignment.CenterEnd)
                .width(34.dp)
                .height(172.dp)
                .background(
                    Brush.horizontalGradient(
                        0.0f to Color.Transparent,
                        0.55f to AeroshiColors.Oled.copy(alpha = 0.65f),
                        1.0f to AeroshiColors.Oled,
                    ),
                ),
        )
    }
}

@Composable
fun PresetCard(
    preset: VideoPresetTemplate,
    pageOffset: Float,
    isActive: Boolean,
    presetsEnabled: Boolean,
    enableProgressProvider: () -> Float,
    isSweepTarget: Boolean,
    sweepProgressProvider: () -> Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardShape = RoundedCornerShape(18.dp)
    val activeEffective = isActive && presetsEnabled
    val borderColor by animateColorAsState(
        targetValue = if (!presetsEnabled) {
            AeroshiColors.SlateBorder.copy(alpha = 0.45f)
        } else {
            lerp(
                AeroshiColors.SlateBorderStrong,
                AeroshiColors.SlateBorder.copy(alpha = 0.55f),
                pageOffset,
            )
        },
        animationSpec = tween(durationMillis = 220),
        label = "presetCardBorder",
    )
    val fillBrush = remember(activeEffective, presetsEnabled) {
        when {
            !presetsEnabled -> Brush.verticalGradient(
                0.00f to AeroshiColors.Slate3.copy(alpha = 0.06f),
                1.00f to AeroshiColors.Slate1.copy(alpha = 0.14f),
            )
            activeEffective -> Brush.verticalGradient(
                0.00f to AeroshiColors.Slate4.copy(alpha = 0.24f),
                0.48f to AeroshiColors.Slate1.copy(alpha = 0.16f),
                1.00f to AeroshiColors.Slate3.copy(alpha = 0.14f),
            )
            else -> Brush.verticalGradient(
                0.00f to AeroshiColors.Slate3.copy(alpha = 0.10f),
                1.00f to AeroshiColors.Slate1.copy(alpha = 0.18f),
            )
        }
    }

    Column(
        modifier = modifier
            .height(166.dp)
            .graphicsLayer {
                val en = enableProgressProvider().coerceIn(0f, 1f)
                val targetScale = lerpFloat(1f, 0.92f, pageOffset)
                val targetAlpha = lerpFloat(1f, 0.56f, pageOffset)
                val s = lerpFloat(0.92f, targetScale, en)
                scaleX = s
                scaleY = s
                alpha = lerpFloat(0.46f, targetAlpha, en)
            }
            .fauxGlassSurface(
                shape = cardShape,
                fillBrush = fillBrush,
                borderColor = borderColor,
                topRimAlpha = if (activeEffective) 0.28f else if (presetsEnabled) 0.14f else 0.08f,
                bottomRimAlpha = if (activeEffective) 0.10f else if (presetsEnabled) 0.05f else 0.03f,
            )
            .clip(cardShape)
            .drawWithCache {
                if (size.width <= 0f || size.height <= 0f) {
                    return@drawWithCache onDrawWithContent { drawContent() }
                }
                val bandW = 84.dp.toPx()
                val bandH = hypot(size.width, size.height) * 1.45f
                val cornerDist = (size.width + size.height) * 0.35355f
                val maxTravel = cornerDist + bandW * 0.5f
                val peakAlpha = 0.17f
                val cardCenterX = size.width / 2f
                val sweepBrush = Brush.horizontalGradient(
                    0.00f to Color.White.copy(alpha = 0f),
                    0.50f to Color.White.copy(alpha = peakAlpha),
                    1.00f to Color.White.copy(alpha = 0f),
                    startX = cardCenterX - bandW / 2f,
                    endX = cardCenterX + bandW / 2f,
                )

                onDrawWithContent {
                    drawContent()
                    if (isSweepTarget) {
                        val t = sweepProgressProvider()
                        if (t > 0f && t < 1f) {
                            val travel = lerpFloat(-maxTravel, maxTravel, t)
                            rotate(degrees = 45f, pivot = center) {
                                translate(left = travel, top = 0f) {
                                    drawRect(
                                        brush = sweepBrush,
                                        topLeft = Offset(center.x - bandW / 2f, center.y - bandH / 2f),
                                        size = Size(bandW, bandH),
                                    )
                                }
                            }
                        }
                    }
                }
            }
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Tab,
                onClick = onClick,
            )
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        // Baris atas: Icon box + 3-bar speed gauge
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            val iconBoxShape = RoundedCornerShape(10.dp)
            Box(
                modifier = Modifier
                    .size(34.dp)
                    .fauxGlassSurface(
                        shape = iconBoxShape,
                        fillBrush = AeroshiGradients.GlassCircle,
                        borderColor = if (activeEffective) AeroshiColors.SlateBorderStrong else AeroshiColors.SlateBorder,
                        topRimAlpha = if (presetsEnabled) 0.22f else 0.10f,
                        bottomRimAlpha = if (presetsEnabled) 0.08f else 0.03f,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = presetIconFor(preset.iconKey),
                    contentDescription = null,
                    tint = if (activeEffective) AeroshiColors.TextActiveTab else AeroshiColors.TextMuted,
                    modifier = Modifier.size(16.dp),
                )
            }

            // Indikator 3-bar kecepatan
            Row(
                horizontalArrangement = Arrangement.spacedBy(3.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                for (bar in 1..3) {
                    val lit = bar <= preset.speedBars
                    Box(
                        modifier = Modifier
                            .width(10.dp)
                            .height(3.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    lit && activeEffective -> AeroshiColors.TextActiveTab
                                    lit && presetsEnabled -> AeroshiColors.TextMuted.copy(alpha = 0.75f)
                                    lit -> AeroshiColors.Slate3.copy(alpha = 0.55f)
                                    else -> AeroshiColors.Slate3.copy(alpha = 0.25f)
                                },
                            ),
                    )
                }
            }
        }

        // Judul + deskripsi singkat maksimal 2 baris
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                text = preset.title,
                color = when {
                    activeEffective -> AeroshiColors.TextActiveTab
                    presetsEnabled -> AeroshiColors.TextPrimary
                    else -> AeroshiColors.TextMuted
                },
                fontSize = 15.sp,
                lineHeight = 18.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = preset.subtitle,
                color = AeroshiColors.TextMuted,
                fontSize = 11.5.sp,
                lineHeight = 15.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }

        // Baris bawah: Speed label tanpa nama codec + badge CRF
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.top_speed_fmt, preset.speedLabel),
                color = AeroshiColors.TextMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(
                        when {
                            activeEffective -> AeroshiColors.Slate4.copy(alpha = 0.24f)
                            presetsEnabled -> AeroshiColors.Slate1.copy(alpha = 0.35f)
                            else -> AeroshiColors.Slate1.copy(alpha = 0.24f)
                        },
                    )
                    .border(
                        width = 1.dp,
                        color = if (activeEffective) AeroshiColors.SlateBorderStrong else AeroshiColors.SlateBorder,
                        shape = CircleShape,
                    )
                    .padding(horizontal = 9.dp, vertical = 3.dp),
            ) {
                Text(
                    text = preset.crfBadgeText,
                    color = if (activeEffective) AeroshiColors.TextActiveTab else AeroshiColors.TextMuted,
                    style = TextStyle(
                        fontFamily = IbmPlexSans,
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                    ),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
fun PresetDotIndicator(
    presetCount: Int,
    currentPage: Int,
    pageOffsetFraction: Float,
    onDotClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val position = currentPage + pageOffsetFraction
    val inactiveColor = AeroshiColors.Slate3.copy(alpha = 0.40f)

    Row(
        modifier = modifier,
        horizontalArrangement = Arrangement.spacedBy(5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        for (i in 0 until presetCount) {
            val raw = ((position - i) % presetCount + presetCount) % presetCount
            val dist = min(raw, presetCount - raw)
            val activeFactor = (1f - dist).coerceIn(0f, 1f)
            val dotWidth = lerpFloat(5f, 18f, activeFactor).dp
            val dotColor = lerp(inactiveColor, DOT_ACTIVE_COLOR, activeFactor)

            Box(
                modifier = Modifier
                    .height(5.dp)
                    .width(dotWidth)
                    .clip(CircleShape)
                    .background(dotColor)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { onDotClick(i) },
                    ),
            )
        }
    }
}

@Composable
fun AeroshiGlassToggle(
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()

    // Spring dibaca langsung di fase Draw (onDrawBehind) tanpa recomposition per frame -> native 60/90/120/144Hz
    val thumbProgress = animateFloatAsState(
        targetValue = if (checked) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 480f,
        ),
        label = "presetToggleThumb",
    )
    val pressProgress = animateFloatAsState(
        targetValue = if (pressed) 1f else 0f,
        animationSpec = spring(
            dampingRatio = Spring.DampingRatioNoBouncy,
            stiffness = 750f,
        ),
        label = "presetTogglePress",
    )

    val trackOffColor = AeroshiColors.Slate1.copy(alpha = 0.58f)
    val trackOnColor = DOT_ACTIVE_COLOR.copy(alpha = 0.65f)
    val borderOffColor = AeroshiColors.SlateBorder
    val borderOnColor = AeroshiColors.SlateBorderStrong
    val thumbOffColor = AeroshiColors.TextMuted.copy(alpha = 0.78f)
    val thumbOnColor = AeroshiColors.TextActiveTab

    Box(
        modifier = modifier
            .clip(CircleShape)
            .clickable(
                enabled = enabled,
                interactionSource = interactionSource,
                indication = null,
                role = Role.Switch,
                onClick = { onCheckedChange(!checked) },
            )
            .padding(vertical = 4.dp, horizontal = 2.dp),
        contentAlignment = Alignment.Center,
    ) {
        Spacer(
            modifier = Modifier
                .size(width = 40.dp, height = 22.dp)
                .drawWithCache {
                    val trackW = size.width
                    val trackH = size.height
                    val trackRadius = CornerRadius(trackH / 2f, trackH / 2f)
                    val pad = 3.dp.toPx()
                    val thumbSize = (trackH - pad * 2f).coerceAtLeast(0f)
                    val thumbRadius = CornerRadius(thumbSize / 2f, thumbSize / 2f)
                    val borderPx = 1.dp.toPx()
                    val borderInset = borderPx / 2f
                    val maxPressStretch = 3.dp.toPx()
                    val maxGlideStretch = 2.dp.toPx()
                    val stroke = Stroke(width = borderPx)
                    val rimStroke = Stroke(width = 0.75.dp.toPx())
                    val rimInset = 1.dp.toPx() + 0.375.dp.toPx()
                    val rimBrush = Brush.verticalGradient(
                        0.00f to Color.White.copy(alpha = 0.22f),
                        0.40f to Color.Transparent,
                        1.00f to Color.White.copy(alpha = 0.06f),
                        startY = rimInset,
                        endY = (trackH - rimInset).coerceAtLeast(rimInset),
                    )

                    onDrawBehind {
                        val p = thumbProgress.value.coerceIn(0f, 1f)
                        val pr = pressProgress.value.coerceIn(0f, 1f)
                        val midFlight = 1f - (p * 2f - 1f).absoluteValue

                        drawRoundRect(
                            color = lerp(trackOffColor, trackOnColor, p),
                            cornerRadius = trackRadius,
                        )
                        val rimW = (trackW - rimInset * 2f).coerceAtLeast(0f)
                        val rimH = (trackH - rimInset * 2f).coerceAtLeast(0f)
                        if (rimW > 0f && rimH > 0f) {
                            drawRoundRect(
                                brush = rimBrush,
                                topLeft = Offset(rimInset, rimInset),
                                size = Size(rimW, rimH),
                                cornerRadius = CornerRadius(rimH / 2f, rimH / 2f),
                                style = rimStroke,
                            )
                        }
                        drawRoundRect(
                            color = lerp(borderOffColor, borderOnColor, p),
                            topLeft = Offset(borderInset, borderInset),
                            size = Size(
                                (trackW - borderPx).coerceAtLeast(0f),
                                (trackH - borderPx).coerceAtLeast(0f),
                            ),
                            cornerRadius = CornerRadius(
                                (trackH - borderPx) / 2f,
                                (trackH - borderPx) / 2f,
                            ),
                            style = stroke,
                        )

                        val curThumbW = (thumbSize + pr * maxPressStretch + midFlight * maxGlideStretch)
                            .coerceAtMost(trackW - pad * 2f)
                        val travelMax = (trackW - pad * 2f - curThumbW).coerceAtLeast(0f)
                        val travelT = if (layoutDirection == LayoutDirection.Rtl) 1f - p else p
                        val thumbLeft = pad + travelT * travelMax

                        drawRoundRect(
                            color = lerp(thumbOffColor, thumbOnColor, p),
                            topLeft = Offset(thumbLeft, pad),
                            size = Size(curThumbW, thumbSize),
                            cornerRadius = thumbRadius,
                        )
                    }
                },
        )
    }
}

private fun presetIconFor(key: PresetIconKey): ImageVector = when (key) {
    PresetIconKey.SIGNATURE -> Lucide.Diamond
    PresetIconKey.BALANCED -> Lucide.Scale
    PresetIconKey.FAST -> Lucide.Zap
    PresetIconKey.SCREEN -> Lucide.Monitor
    PresetIconKey.ARCHIVE -> Lucide.Archive
    PresetIconKey.ANIME -> Lucide.PenTool
    PresetIconKey.CINEMATIC -> Lucide.Film
    PresetIconKey.GAME -> Lucide.Gamepad2
}
