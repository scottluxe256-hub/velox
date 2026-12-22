package com.scott.aeroshi.ui

import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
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
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.PageSize
import androidx.compose.foundation.pager.PagerDefaults
import androidx.compose.foundation.pager.PagerSnapDistance
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.path
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.scott.aeroshi.ProgressEvent
import com.scott.aeroshi.RustBridge
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.absoluteValue
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.roundToInt

private const val SWEEP_DURATION_MS = 5500
private const val SWEEP_ACTIVE_FRACTION = 0.47f
private val SWEEP_EASING = CubicBezierEasing(0.37f, 0f, 0.63f, 1f)
private val NAV_STYLE_SNAP_EASING = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)
private val DOT_ACTIVE_COLOR = Color(0xFF646B8E)

@Composable
fun AeroshiHomeScreen(
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val presets = AEROSHI_VIDEO_PRESETS
    val presetCount = presets.size

    // Halaman virtual besar agar looping kiri/kanan mulus & Signature (index 0) selalu diapit 2 kartu
    val virtualCount = presetCount * 1000
    val initialVirtualPage = presetCount * 500
    val pagerState = rememberPagerState(
        initialPage = initialVirtualPage,
        pageCount = { virtualCount },
    )
    val activePresetIndex = wrapIndex(pagerState.currentPage, presetCount)
    val activePreset = presets[activePresetIndex]

    var pickedVideo by remember { mutableStateOf<PickedVideo?>(null) }
    var isProbing by remember { mutableStateOf(false) }
    var isCompressing by remember { mutableStateOf(false) }
    var progressEvent by remember { mutableStateOf<ProgressEvent?>(null) }
    var activeJob by remember { mutableStateOf<Job?>(null) }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        isProbing = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                AeroshiMediaHelper.importAndProbeVideo(context, uri)
            }
            isProbing = false
            result.onSuccess { video ->
                pickedVideo = video
            }.onFailure { err ->
                Toast.makeText(
                    context,
                    err.message ?: "Failed to read selected video.",
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    var isFirstSettle by remember { mutableStateOf(true) }
    LaunchedEffect(activePresetIndex) {
        if (isFirstSettle) {
            isFirstSettle = false
            return@LaunchedEffect
        }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        withContext(Dispatchers.IO) {
            AeroshiMediaHelper.saveLastVideoPreset(context, activePreset.toPresetConfig())
        }
    }

    val handleCompressClick = {
        val currentVideo = pickedVideo
        if (currentVideo == null) {
            videoPicker.launch(arrayOf("video/*"))
        } else if (isCompressing) {
            RustBridge.cancel()
            activeJob?.cancel()
            isCompressing = false
            progressEvent = null
            Toast.makeText(context, "Compression canceled.", Toast.LENGTH_SHORT).show()
        } else if (!AeroshiMediaHelper.isFfmpegBundled(context)) {
            val cfg = activePreset.toPresetConfig()
            Toast.makeText(
                context,
                "FFmpeg off · Ready: ${activePreset.title} (${formatCodecLabel(cfg.videoCodec)} · CRF ${cfg.crf} · ${cfg.encoderPreset})",
                Toast.LENGTH_LONG,
            ).show()
        } else {
            val (request, outputFile) = AeroshiMediaHelper.buildJobRequest(
                context = context,
                video = currentVideo,
                preset = activePreset,
            )
            isCompressing = true
            progressEvent = null
            activeJob = scope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        RustBridge.compress(context, request) { ev ->
                            scope.launch(Dispatchers.Main.immediate) {
                                progressEvent = ev
                            }
                        }
                    }.getOrNull()
                }
                isCompressing = false
                progressEvent = null
                if (result?.ok == true) {
                    Toast.makeText(
                        context,
                        "Saved: ${outputFile.name}",
                        Toast.LENGTH_LONG,
                    ).show()
                } else {
                    Toast.makeText(
                        context,
                        result?.detail ?: result?.code ?: "Compression failed.",
                        Toast.LENGTH_LONG,
                    ).show()
                }
            }
        }
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
    ) {
        val containerWidth = maxWidth
        val horizontalPad = when {
            containerWidth >= 430.dp -> 16.dp
            containerWidth >= 380.dp -> 14.dp
            else -> 12.dp
        }
        val cardWidth = when {
            containerWidth >= 430.dp -> 224.dp
            containerWidth >= 380.dp -> 212.dp
            else -> 196.dp
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .padding(top = 8.dp, bottom = 104.dp),
        ) {
            // Strip Input Recessed Glass + Tombol Compress Elevated Glass (tinggi terkunci sama rata)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPad)
                    .height(IntrinsicSize.Min),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                InputVideoGlassCard(
                    pickedVideo = pickedVideo,
                    isProbing = isProbing,
                    enabled = !isCompressing,
                    onClick = { videoPicker.launch(arrayOf("video/*")) },
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight(),
                )

                CompressGlassButton(
                    preset = activePreset,
                    hasVideo = pickedVideo != null,
                    isCompressing = isCompressing,
                    progressPercent = progressEvent?.percent,
                    onClick = handleCompressClick,
                    modifier = Modifier.fillMaxHeight(),
                )
            }

            // Progress strip ramping (muncul hanya saat encode berjalan)
            AnimatedVisibility(
                visible = isCompressing,
                enter = fadeIn(tween(150)),
                exit = fadeOut(tween(180)),
            ) {
                CompressionProgressStrip(
                    progress = progressEvent,
                    horizontalPad = horizontalPad,
                )
            }

            Spacer(modifier = Modifier.height(22.dp))

            // Header section PRESETS + Counter tabular 1 / 9
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = horizontalPad),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = "PRESETS",
                    color = AeroshiColors.TextMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.2.sp,
                )
                Text(
                    text = "${activePresetIndex + 1} / $presetCount",
                    color = AeroshiColors.TextMuted,
                    style = TextStyle(
                        fontFamily = IbmPlexSans,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.Medium,
                        fontFeatureSettings = "tnum",
                    ),
                )
            }

            Spacer(modifier = Modifier.height(10.dp))

            // Carousel Looping 1-per-1 Snap + Sweep Sinkron ala Katalog.tsx
            PresetCarousel(
                presets = presets,
                pagerState = pagerState,
                containerWidth = containerWidth,
                cardWidth = cardWidth,
                onSelectPage = { targetPage ->
                    scope.launch {
                        pagerState.animateScrollToPage(
                            page = targetPage,
                            animationSpec = tween(
                                durationMillis = 250,
                                easing = NAV_STYLE_SNAP_EASING,
                            ),
                        )
                    }
                },
            )

            Spacer(modifier = Modifier.height(12.dp))

            // Dots indikator tersinkron halus real-time dengan drag jari
            PresetDotIndicator(
                presetCount = presetCount,
                currentPage = pagerState.currentPage,
                pageOffsetFraction = pagerState.currentPageOffsetFraction,
                onDotClick = { dotIndex ->
                    val curMod = wrapIndex(pagerState.currentPage, presetCount)
                    var delta = dotIndex - curMod
                    if (delta > presetCount / 2) delta -= presetCount
                    if (delta < -presetCount / 2) delta += presetCount
                    scope.launch {
                        pagerState.animateScrollToPage(
                            page = pagerState.currentPage + delta,
                            animationSpec = tween(
                                durationMillis = 250,
                                easing = NAV_STYLE_SNAP_EASING,
                            ),
                        )
                    }
                },
                modifier = Modifier.align(Alignment.CenterHorizontally),
            )
        }
    }
}

// =============================================================================
// INPUT VIDEO CARD (Recessed Cool Slate Faux-Glass)
// =============================================================================
@Composable
private fun InputVideoGlassCard(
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
                    imageVector = HomeIcons.FileVideo,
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
                    isProbing -> "Reading video..."
                    pickedVideo != null -> pickedVideo.displayName
                    else -> "Select video"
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
                    isProbing -> "Checking resolution & codec"
                    pickedVideo != null -> pickedVideo.metaLine
                    else -> "Tap to pick from storage"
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
private fun CompressGlassButton(
    preset: VideoPresetTemplate,
    hasVideo: Boolean,
    isCompressing: Boolean,
    progressPercent: Double?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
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
        "$pct% · Running"
    } else {
        preset.exportSublabel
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
                text = if (isCompressing) "Cancel" else "Compress",
                color = AeroshiColors.TextActiveTab,
                fontSize = 13.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
            )
            Icon(
                imageVector = if (isCompressing) HomeIcons.X else HomeIcons.ArrowRight,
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
private fun CompressionProgressStrip(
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
                text = progress?.stage?.replaceFirstChar { it.uppercase() } ?: "Starting...",
                color = AeroshiColors.TextMuted,
                fontSize = 10.5.sp,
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
private fun PresetCarousel(
    presets: List<VideoPresetTemplate>,
    pagerState: androidx.compose.foundation.pager.PagerState,
    containerWidth: Dp,
    cardWidth: Dp,
    onSelectPage: (Int) -> Unit,
) {
    val sidePad = ((containerWidth - cardWidth) / 2f).coerceAtLeast(16.dp)

    // 1 clock global untuk semua kartu supaya sapuan cahaya 45° 100% serempak (persis Katalog.tsx)
    val sweepTransition = rememberInfiniteTransition(label = "presetLightSweep")
    val sweepCycle by sweepTransition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(
            animation = tween(durationMillis = SWEEP_DURATION_MS, easing = LinearEasing),
            repeatMode = RepeatMode.Restart,
        ),
        label = "presetSweepCycle",
    )

    val flingBehavior = PagerDefaults.flingBehavior(
        state = pagerState,
        pagerSnapDistance = PagerSnapDistance.atMost(1),
        snapAnimationSpec = tween(
            durationMillis = 250,
            easing = NAV_STYLE_SNAP_EASING,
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
            val preset = presets[wrapIndex(page, presets.size)]
            val pageOffset = (
                (pagerState.currentPage - page) + pagerState.currentPageOffsetFraction
                ).absoluteValue.coerceIn(0f, 1f)
            val isActive = pageOffset < 0.35f

            PresetCard(
                preset = preset,
                pageOffset = pageOffset,
                isActive = isActive,
                sweepCycleProvider = { sweepCycle },
                onClick = {
                    if (page != pagerState.currentPage) onSelectPage(page)
                },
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
private fun PresetCard(
    preset: VideoPresetTemplate,
    pageOffset: Float,
    isActive: Boolean,
    sweepCycleProvider: () -> Float,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val cardShape = RoundedCornerShape(18.dp)
    val scale = lerpF(1f, 0.92f, pageOffset)
    val alpha = lerpF(1f, 0.56f, pageOffset)
    val borderColor = lerp(
        AeroshiColors.SlateBorderStrong,
        AeroshiColors.SlateBorder.copy(alpha = 0.55f),
        pageOffset,
    )
    val fillBrush = remember(isActive) {
        if (isActive) {
            Brush.verticalGradient(
                0.00f to AeroshiColors.Slate4.copy(alpha = 0.24f),
                0.48f to AeroshiColors.Slate1.copy(alpha = 0.16f),
                1.00f to AeroshiColors.Slate3.copy(alpha = 0.14f),
            )
        } else {
            Brush.verticalGradient(
                0.00f to AeroshiColors.Slate3.copy(alpha = 0.10f),
                1.00f to AeroshiColors.Slate1.copy(alpha = 0.18f),
            )
        }
    }

    Column(
        modifier = modifier
            .height(166.dp)
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                this.alpha = alpha
            }
            .fauxGlassSurface(
                shape = cardShape,
                fillBrush = fillBrush,
                borderColor = borderColor,
                topRimAlpha = if (isActive) 0.28f else 0.14f,
                bottomRimAlpha = if (isActive) 0.10f else 0.05f,
            )
            .clip(cardShape)
            .drawWithCache {
                if (size.width <= 0f || size.height <= 0f) {
                    return@drawWithCache onDrawWithContent { drawContent() }
                }
                val diag = hypot(size.width, size.height)
                val bandW = 84.dp.toPx()
                val bandH = diag * 1.45f
                val maxTravel = diag * 0.5f + bandW
                val peakAlpha = if (isActive) 0.17f else 0.09f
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
                    val cycle = sweepCycleProvider()
                    if (cycle < SWEEP_ACTIVE_FRACTION) {
                        val localT = (cycle / SWEEP_ACTIVE_FRACTION).coerceIn(0f, 1f)
                        val eased = SWEEP_EASING.transform(localT)
                        val travel = lerpF(-maxTravel, maxTravel, eased)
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
                        borderColor = if (isActive) AeroshiColors.SlateBorderStrong else AeroshiColors.SlateBorder,
                        topRimAlpha = 0.22f,
                        bottomRimAlpha = 0.08f,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = presetIconFor(preset.iconKey),
                    contentDescription = null,
                    tint = if (isActive) AeroshiColors.TextActiveTab else AeroshiColors.TextMuted,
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
                                    lit && isActive -> AeroshiColors.TextActiveTab
                                    lit -> AeroshiColors.TextMuted.copy(alpha = 0.75f)
                                    else -> AeroshiColors.Slate3.copy(alpha = 0.30f)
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
                color = if (isActive) AeroshiColors.TextActiveTab else AeroshiColors.TextPrimary,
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

        // Baris bawah: speed label + badge CRF
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "${preset.speedLabel} · ${preset.codecLabel}",
                color = AeroshiColors.TextMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(
                        if (isActive) AeroshiColors.Slate4.copy(alpha = 0.24f)
                        else AeroshiColors.Slate1.copy(alpha = 0.35f),
                    )
                    .border(
                        width = 1.dp,
                        color = if (isActive) AeroshiColors.SlateBorderStrong else AeroshiColors.SlateBorder,
                        shape = CircleShape,
                    )
                    .padding(horizontal = 9.dp, vertical = 3.dp),
            ) {
                Text(
                    text = preset.crfBadgeText,
                    color = if (isActive) AeroshiColors.TextActiveTab else AeroshiColors.TextMuted,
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
private fun PresetDotIndicator(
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
            val dotWidth = lerpF(5f, 18f, activeFactor).dp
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

// =============================================================================
// IKON LUCIDE INLINE KHUSUS HOME (tanpa perlu mengubah AeroshiStyle.kt dulu)
// =============================================================================
private fun presetIconFor(key: PresetIconKey): ImageVector = when (key) {
    PresetIconKey.SIGNATURE -> HomeIcons.Sparkles
    PresetIconKey.BALANCED -> HomeIcons.Scale
    PresetIconKey.FAST -> HomeIcons.Zap
    PresetIconKey.SCREEN -> HomeIcons.Monitor
    PresetIconKey.ARCHIVE -> HomeIcons.Archive
    PresetIconKey.ANIME -> HomeIcons.PenTool
    PresetIconKey.CINEMATIC -> HomeIcons.Film
    PresetIconKey.GAME -> HomeIcons.Gamepad2
    PresetIconKey.CUSTOM -> HomeIcons.SlidersHorizontal
}

private object HomeIcons {
    val FileVideo: ImageVector by lazy {
        lucide("FileVideo") {
            stroke {
                moveTo(14f, 2f); lineTo(6f, 2f); quadTo(4f, 2f, 4f, 4f)
                lineTo(4f, 20f); quadTo(4f, 22f, 6f, 22f); lineTo(18f, 22f)
                quadTo(20f, 22f, 20f, 20f); lineTo(20f, 8f); close()
                moveTo(14f, 2f); lineTo(14f, 8f); lineTo(20f, 8f)
                moveTo(10f, 12f); lineTo(15f, 15f); lineTo(10f, 18f); close()
            }
        }
    }

    val ArrowRight: ImageVector by lazy {
        lucide("ArrowRight", autoMirror = true) {
            stroke {
                moveTo(5f, 12f); lineTo(19f, 12f)
                moveTo(12.5f, 5.5f); lineTo(19f, 12f); lineTo(12.5f, 18.5f)
            }
        }
    }

    val X: ImageVector by lazy {
        lucide("X") {
            stroke {
                moveTo(18f, 6f); lineTo(6f, 18f)
                moveTo(6f, 6f); lineTo(18f, 18f)
            }
        }
    }

    val Sparkles: ImageVector by lazy {
        lucide("Sparkles") {
            stroke {
                moveTo(10.5f, 5f); quadTo(11f, 12.5f, 18f, 13f)
                quadTo(11f, 13.5f, 10.5f, 21f); quadTo(10f, 13.5f, 3f, 13f)
                quadTo(10f, 12.5f, 10.5f, 5f); close()
                moveTo(18.5f, 2.5f); lineTo(18.5f, 8.5f)
                moveTo(15.5f, 5.5f); lineTo(21.5f, 5.5f)
            }
        }
    }

    val Scale: ImageVector by lazy {
        lucide("Scale") {
            stroke {
                moveTo(12f, 3f); lineTo(12f, 21f)
                moveTo(8f, 21f); lineTo(16f, 21f)
                moveTo(4f, 7f); lineTo(20f, 7f)
                moveTo(7f, 7f); lineTo(4f, 14f); quadTo(7f, 17f, 10f, 14f); close()
                moveTo(17f, 7f); lineTo(14f, 14f); quadTo(17f, 17f, 20f, 14f); close()
            }
        }
    }

    val Zap: ImageVector by lazy {
        lucide("Zap") {
            stroke {
                moveTo(13f, 2f); lineTo(4f, 13.5f); lineTo(11.5f, 13.5f)
                lineTo(10.5f, 22f); lineTo(20f, 10.5f); lineTo(12.5f, 10.5f); close()
            }
        }
    }

    val Monitor: ImageVector by lazy {
        lucide("Monitor") {
            stroke {
                moveTo(4f, 3f); lineTo(20f, 3f); quadTo(22f, 3f, 22f, 5f)
                lineTo(22f, 15f); quadTo(22f, 17f, 20f, 17f); lineTo(4f, 17f)
                quadTo(2f, 17f, 2f, 15f); lineTo(2f, 5f); quadTo(2f, 3f, 4f, 3f); close()
                moveTo(12f, 17f); lineTo(12f, 21f)
                moveTo(8f, 21f); lineTo(16f, 21f)
            }
        }
    }

    val Archive: ImageVector by lazy {
        lucide("Archive") {
            stroke {
                moveTo(3f, 3f); lineTo(21f, 3f); quadTo(22f, 3f, 22f, 4f)
                lineTo(22f, 7f); quadTo(22f, 8f, 21f, 8f); lineTo(3f, 8f)
                quadTo(2f, 8f, 2f, 7f); lineTo(2f, 4f); quadTo(2f, 3f, 3f, 3f); close()
                moveTo(4f, 8f); lineTo(4f, 19f); quadTo(4f, 21f, 6f, 21f)
                lineTo(18f, 21f); quadTo(20f, 21f, 20f, 19f); lineTo(20f, 8f)
                moveTo(10f, 12.5f); lineTo(14f, 12.5f)
            }
        }
    }

    val PenTool: ImageVector by lazy {
        lucide("PenTool") {
            stroke {
                moveTo(12f, 19f); lineTo(19f, 12f); lineTo(22f, 15f); lineTo(15f, 22f); close()
                moveTo(18f, 13f); lineTo(16.5f, 5.5f); lineTo(2f, 2f)
                lineTo(5.5f, 16.5f); lineTo(13f, 18f); close()
                moveTo(2f, 2f); lineTo(9.5f, 9.5f)
                moveTo(11f, 9.5f); quadTo(12.5f, 9.5f, 12.5f, 11f)
                quadTo(12.5f, 12.5f, 11f, 12.5f); quadTo(9.5f, 12.5f, 9.5f, 11f)
                quadTo(9.5f, 9.5f, 11f, 9.5f); close()
            }
        }
    }

    val Film: ImageVector by lazy {
        lucide("Film") {
            stroke {
                moveTo(4f, 3f); lineTo(20f, 3f); quadTo(21f, 3f, 21f, 4f)
                lineTo(21f, 20f); quadTo(21f, 21f, 20f, 21f); lineTo(4f, 21f)
                quadTo(3f, 21f, 3f, 20f); lineTo(3f, 4f); quadTo(3f, 3f, 4f, 3f); close()
                moveTo(7.5f, 3f); lineTo(7.5f, 21f)
                moveTo(16.5f, 3f); lineTo(16.5f, 21f)
                moveTo(3f, 12f); lineTo(21f, 12f)
                moveTo(3f, 7.5f); lineTo(7.5f, 7.5f)
                moveTo(3f, 16.5f); lineTo(7.5f, 16.5f)
                moveTo(16.5f, 7.5f); lineTo(21f, 7.5f)
                moveTo(16.5f, 16.5f); lineTo(21f, 16.5f)
            }
        }
    }

    val Gamepad2: ImageVector by lazy {
        lucide("Gamepad2") {
            stroke {
                moveTo(6f, 6f); lineTo(18f, 6f); quadTo(22f, 6f, 22f, 12f)
                lineTo(21.5f, 16.5f); quadTo(21f, 19f, 18.5f, 19f)
                quadTo(17f, 19f, 15.5f, 16f); lineTo(8.5f, 16f)
                quadTo(7f, 19f, 5.5f, 19f); quadTo(3f, 19f, 2.5f, 16.5f)
                lineTo(2f, 12f); quadTo(2f, 6f, 6f, 6f); close()
                moveTo(6.5f, 11.5f); lineTo(10.5f, 11.5f)
                moveTo(8.5f, 9.5f); lineTo(8.5f, 13.5f)
                moveTo(15f, 10.5f); lineTo(15.2f, 10.5f)
                moveTo(17.5f, 12.5f); lineTo(17.7f, 12.5f)
            }
        }
    }

    val SlidersHorizontal: ImageVector by lazy {
        lucide("SlidersHorizontal") {
            stroke {
                moveTo(21f, 6f); lineTo(14f, 6f); moveTo(10f, 6f); lineTo(3f, 6f)
                moveTo(14f, 4f); lineTo(14f, 8f)
                moveTo(21f, 12f); lineTo(12f, 12f); moveTo(8f, 12f); lineTo(3f, 12f)
                moveTo(8f, 10f); lineTo(8f, 14f)
                moveTo(21f, 18f); lineTo(16f, 18f); moveTo(12f, 18f); lineTo(3f, 18f)
                moveTo(16f, 16f); lineTo(16f, 20f)
            }
        }
    }

    private fun lucide(
        name: String,
        autoMirror: Boolean = false,
        block: ImageVector.Builder.() -> Unit,
    ): ImageVector = ImageVector.Builder(
        name = name,
        defaultWidth = 24.dp,
        defaultHeight = 24.dp,
        viewportWidth = 24f,
        viewportHeight = 24f,
        autoMirror = autoMirror,
    ).apply(block).build()

    private fun ImageVector.Builder.stroke(
        pathBuilder: androidx.compose.ui.graphics.vector.PathBuilder.() -> Unit,
    ) {
        path(
            stroke = SolidColor(Color.White),
            strokeLineWidth = 1.75f,
            strokeLineCap = StrokeCap.Round,
            strokeLineJoin = StrokeJoin.Round,
            pathBuilder = pathBuilder,
        )
    }
}

private fun wrapIndex(page: Int, count: Int): Int = ((page % count) + count) % count

private fun lerpF(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction
