package com.scott.aeroshi.ui

import androidx.compose.animation.*
import androidx.compose.animation.core.*
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.pager.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.*
import androidx.compose.ui.geometry.*
import androidx.compose.ui.graphics.*
import androidx.compose.ui.graphics.drawscope.*
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.*
import com.composables.icons.lucide.*
import com.scott.aeroshi.R
import com.scott.aeroshi.logics.*
import kotlin.math.*

private val AUDIO_SWEEP_EASING = CubicBezierEasing(0.20f, 0.80f, 0.35f, 1f)

@Composable
fun AeroshiThreeTopSection(
    state: ThreeTopState,
    containerWidth: Dp,
    horizontalPad: Dp,
    modifier: Modifier = Modifier,
    compressSublabelOverride: String? = null,
) {
    val cardW = when {
        containerWidth >= 430.dp -> 224.dp
        containerWidth >= 380.dp -> 212.dp
        else -> 196.dp
    }
    val picked = state.pickedInput
    val isVideoSelected = picked?.sourceKind == AudioInputSourceKind.VIDEO
    val isAudioSelected = picked?.sourceKind == AudioInputSourceKind.AUDIO

    Column(modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPad)
                .height(IntrinsicSize.Min),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                AudioSourceInputCard(
                    title = when {
                        state.isProbing && isVideoSelected -> stringResource(R.string.top_reading_video)
                        isVideoSelected -> picked.displayName
                        else -> stringResource(R.string.top_extract_video)
                    },
                    subtitle = when {
                        isVideoSelected -> picked.metaLine
                        else -> stringResource(R.string.top_extract_video_sub)
                    },
                    icon = Lucide.Video,
                    hasItem = isVideoSelected,
                    enabled = !state.isCompressing && !state.isProbing,
                    onClick = state::openVideoInputPicker,
                    onClear = { state.clearPickedInput() },
                    modifier = Modifier.weight(1f),
                )

                AudioSourceInputCard(
                    title = when {
                        state.isProbing && isAudioSelected -> stringResource(R.string.top_reading_audio)
                        isAudioSelected -> picked.displayName
                        else -> stringResource(R.string.top_select_audio)
                    },
                    subtitle = when {
                        isAudioSelected -> picked.metaLine
                        else -> stringResource(R.string.top_select_audio_sub)
                    },
                    icon = Lucide.Music,
                    hasItem = isAudioSelected,
                    enabled = !state.isCompressing && !state.isProbing,
                    onClick = state::openAudioInputPicker,
                    onClear = { state.clearPickedInput() },
                    modifier = Modifier.weight(1f),
                )
            }

            AudioCompressGlassButton(
                sublabel = compressSublabelOverride ?: state.liveCompressSublabel,
                hasInput = picked != null,
                isCompressing = state.isCompressing,
                progressPct = state.progressEvent?.percent,
                onClick = state::onCompressClick,
                modifier = Modifier
                    .fillMaxHeight()
                    .aeroshiEnter(delayMs = 35, offsetY = 12.dp),
            )
        }

        AnimatedVisibility(
            visible = state.isCompressing,
            enter = fadeIn(tween(150)),
            exit = fadeOut(tween(180)),
        ) {
            AudioCompressionProgressStrip(state.progressEvent, horizontalPad)
        }

        Spacer(Modifier.height(22.dp))
        val labelColor by animateColorAsState(
            if (state.presetsEnabled) AeroshiColors.TextPrimary else AeroshiColors.TextMuted,
            tween(200),
            label = "audioPresetsLabel",
        )
        val counterColor by animateColorAsState(
            if (state.presetsEnabled) AeroshiColors.TextMuted else AeroshiColors.Slate3,
            tween(200),
            label = "audioPresetsCounter",
        )
        Row(
            Modifier
                .fillMaxWidth()
                .padding(horizontal = horizontalPad)
                .aeroshiEnter(delayMs = 70, offsetY = 12.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.top_presets),
                    color = labelColor,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 1.2.sp,
                )
                AeroshiGlassToggle(state.presetsEnabled, state::onPresetsToggle)
            }
            Text(
                if (state.presetsEnabled) "${state.activePresetIndex + 1} / ${state.presetCount}" else stringResource(R.string.top_off),
                color = counterColor,
                style = androidx.compose.material3.LocalTextStyle.current.copy(
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                ).tabular(),
            )
        }
        Spacer(Modifier.height(10.dp))
        Box(Modifier.aeroshiEnter(delayMs = 105, offsetY = 16.dp)) {
            AudioPresetCarousel(
                presets = state.presets,
                pagerState = state.pagerState,
                containerW = containerWidth,
                cardW = cardW,
                enabled = state.presetsEnabled,
                onSelectPage = state::onSelectPage,
            )
        }
        Spacer(Modifier.height(12.dp))
        AudioPresetDotIndicator(
            count = state.presetCount,
            currentPage = state.pagerState.currentPage,
            offsetFrac = state.pagerState.currentPageOffsetFraction,
            onDotClick = state::onDotClick,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .aeroshiEnter(delayMs = 145, offsetY = 8.dp),
        )
    }
}

@Composable
private fun AudioSourceInputCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    hasItem: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val shape = RoundedCornerShape(14.dp)
    val borderColor by animateColorAsState(
        if (hasItem) AeroshiColors.SlateBorderStrong else AeroshiColors.SlateBorder,
        tween(150),
        label = "audioSrcBorder",
    )
    val fill = remember(hasItem) {
        if (hasItem) {
            Brush.verticalGradient(0f to AeroshiColors.Slate4.copy(0.22f), 1f to AeroshiColors.Slate1.copy(0.18f))
        } else {
            Brush.verticalGradient(0f to AeroshiColors.Slate3.copy(0.08f), 1f to AeroshiColors.Slate1.copy(0.16f))
        }
    }

    Row(
        modifier = modifier
            .fillMaxWidth()
            .fauxGlassSurface(shape, fill, borderColor, if (hasItem) 0.24f else 0.14f, 0.08f)
            .clip(shape)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 9.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(9.dp),
    ) {
        Box(
            modifier = Modifier
                .size(30.dp)
                .clip(RoundedCornerShape(9.dp))
                .background(if (hasItem) AeroshiColors.Slate4.copy(0.22f) else AeroshiColors.Slate1.copy(0.45f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = if (hasItem) AeroshiColors.TextActiveTab else AeroshiColors.TextMuted,
                modifier = Modifier.size(15.dp),
            )
        }
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(1.dp)) {
            Text(
                text = title,
                color = if (hasItem) AeroshiColors.TextActiveTab else AeroshiColors.TextPrimary,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                color = AeroshiColors.TextMuted,
                fontSize = 10.5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (hasItem && enabled) {
            Icon(
                imageVector = Lucide.X,
                contentDescription = stringResource(R.string.top_cd_clear_audio),
                tint = AeroshiColors.TextMuted,
                modifier = Modifier
                    .size(22.dp)
                    .clip(CircleShape)
                    .clickable(role = Role.Button, onClick = onClear)
                    .padding(4.dp),
            )
        }
    }
}

@Composable
private fun AudioCompressGlassButton(
    sublabel: String,
    hasInput: Boolean,
    isCompressing: Boolean,
    progressPct: Double?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val src = remember { MutableInteractionSource() }
    val pressed by src.collectIsPressedAsState()
    val scale by animateFloatAsState(if (pressed) 0.96f else 1f, tween(100), label = "aCmpScale")
    val border by animateColorAsState(
        when {
            pressed -> Color.White.copy(0.42f)
            isCompressing || hasInput -> AeroshiColors.SlateBorderStrong
            else -> AeroshiColors.SlateBorder
        },
        tween(140),
        label = "aCmpBorder",
    )
    val fill = remember {
        Brush.verticalGradient(
            0f to AeroshiColors.Slate4.copy(0.30f),
            0.52f to AeroshiColors.Slate3.copy(0.16f),
            1f to AeroshiColors.Slate1.copy(0.24f),
        )
    }
    val shape = RoundedCornerShape(16.dp)
    val sub = if (isCompressing) {
        stringResource(R.string.top_running_fmt, progressPct?.roundToInt()?.coerceIn(0, 100) ?: 0)
    } else sublabel

    Column(
        modifier
            .graphicsLayer {
                scaleX = scale
                scaleY = scale
                alpha = if (hasInput || isCompressing) 1f else 0.78f
            }
            .fauxGlassSurface(shape, fill, border, if (hasInput || isCompressing) 0.30f else 0.20f, 0.10f)
            .clip(shape)
            .clickable(src, null, role = Role.Button, onClick = onClick)
            .padding(15.dp, 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(if (isCompressing) R.string.top_cancel else R.string.top_compress),
                color = AeroshiColors.TextActiveTab,
                fontSize = 13.sp,
                lineHeight = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
            )
            Icon(
                if (isCompressing) Lucide.X else Lucide.ArrowRight,
                null,
                tint = AeroshiColors.TextActiveTab,
                modifier = Modifier.size(14.dp),
            )
        }
        Spacer(Modifier.height(2.dp))
        Text(
            sub,
            color = AeroshiColors.TextMuted,
            style = androidx.compose.material3.LocalTextStyle.current.copy(
                fontSize = 10.5.sp,
                lineHeight = 13.sp,
                fontWeight = FontWeight.Medium,
            ).tabular(),
            maxLines = 1,
            softWrap = false,
        )
    }
}

@Composable
private fun AudioCompressionProgressStrip(progress: ProgressEvent?, hPad: Dp) {
    val pct = ((progress?.percent ?: 0.0) / 100.0).toFloat().coerceIn(0f, 1f)
    Column(Modifier.fillMaxWidth().padding(start = hPad, end = hPad, top = 10.dp), verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Box(Modifier.fillMaxWidth().height(3.dp).clip(CircleShape).background(AeroshiColors.Slate1.copy(0.55f))) {
            Box(Modifier.fillMaxWidth(pct.coerceAtLeast(0.02f)).fillMaxHeight().clip(CircleShape).background(AeroshiColors.TextActiveTab))
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(progress?.stage?.replaceFirstChar { it.uppercase() } ?: stringResource(R.string.top_starting), fontSize = 10.5.sp, color = AeroshiColors.TextMuted)
            Text(
                if (progress != null) "${progress.percent.roundToInt()}% · ${progress.speed} · ${formatFileSize(progress.sizeBytes)}" else "0%",
                color = AeroshiColors.TextMuted,
                style = androidx.compose.material3.LocalTextStyle.current.copy(fontSize = 10.5.sp).tabular(),
            )
        }
    }
}

@Composable
private fun AudioPresetCarousel(
    presets: List<AudioPresetTemplate>,
    pagerState: PagerState,
    containerW: Dp,
    cardW: Dp,
    enabled: Boolean,
    onSelectPage: (Int) -> Unit,
) {
    val sidePad = ((containerW - cardW) / 2f).coerceAtLeast(16.dp)
    val enProg by animateFloatAsState(if (enabled) 1f else 0f, spring(Spring.DampingRatioNoBouncy, 420f), label = "aEnProg")
    val sweep = remember { Animatable(0f) }
    val activePage = pagerState.currentPage
    var sweepTarget by remember { mutableIntStateOf(-1) }
    var sweepRun by remember { mutableIntStateOf(0) }
    val arrived by remember(pagerState) {
        derivedStateOf {
            pagerState.currentPageOffsetFraction.absoluteValue <= 0.16f &&
                pagerState.currentPage == pagerState.targetPage
        }
    }

    LaunchedEffect(activePage, arrived, enabled) {
        if (!enabled) sweepTarget = -1
        else if (arrived && sweepTarget != activePage) {
            sweepTarget = activePage
            sweepRun++
        }
    }
    LaunchedEffect(sweepRun, enabled) {
        sweep.snapTo(0f)
        if (enabled && sweepTarget != -1) sweep.animateTo(1f, tween(500, easing = AUDIO_SWEEP_EASING))
    }

    val fling = PagerDefaults.flingBehavior(
        pagerState,
        PagerSnapDistance.atMost(1),
        snapAnimationSpec = tween(AEROSHI_SNAP_DURATION_MS, easing = AEROSHI_SNAP_EASING),
        snapPositionalThreshold = 0.25f,
    )
    Box(Modifier.fillMaxWidth()) {
        HorizontalPager(
            pagerState,
            Modifier.fillMaxWidth(),
            PaddingValues(horizontal = sidePad),
            PageSize.Fixed(cardW),
            beyondViewportPageCount = 2,
            pageSpacing = 12.dp,
            flingBehavior = fling,
        ) { page ->
            val offset = ((pagerState.currentPage - page) + pagerState.currentPageOffsetFraction).absoluteValue.coerceIn(0f, 1f)
            AudioPresetCard(
                preset = presets[wrapCarouselIndex(page, presets.size)],
                pageOffset = offset,
                isActive = offset < 0.35f,
                presetsEnabled = enabled,
                enProvider = { enProg },
                isSweep = enabled && page == sweepTarget,
                sweepProvider = { sweep.value },
                onClick = { onSelectPage(page) },
            )
        }
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .width(34.dp)
                .height(172.dp)
                .background(Brush.horizontalGradient(0f to AeroshiColors.Oled, 0.45f to AeroshiColors.Oled.copy(0.65f), 1f to Color.Transparent)),
        )
        Box(
            Modifier
                .align(Alignment.CenterEnd)
                .width(34.dp)
                .height(172.dp)
                .background(Brush.horizontalGradient(0f to Color.Transparent, 0.55f to AeroshiColors.Oled.copy(0.65f), 1f to AeroshiColors.Oled)),
        )
    }
}

@Composable
private fun AudioPresetCard(
    preset: AudioPresetTemplate,
    pageOffset: Float,
    isActive: Boolean,
    presetsEnabled: Boolean,
    enProvider: () -> Float,
    isSweep: Boolean,
    sweepProvider: () -> Float,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(18.dp)
    val activeEff = isActive && presetsEnabled
    val border by animateColorAsState(
        if (!presetsEnabled) AeroshiColors.SlateBorder.copy(0.45f)
        else lerp(AeroshiColors.SlateBorderStrong, AeroshiColors.SlateBorder.copy(0.55f), pageOffset),
        tween(220),
        label = "aPresetBorder",
    )
    val fill = remember(activeEff, presetsEnabled) {
        when {
            !presetsEnabled -> Brush.verticalGradient(0f to AeroshiColors.Slate3.copy(0.06f), 1f to AeroshiColors.Slate1.copy(0.14f))
            activeEff -> Brush.verticalGradient(0f to AeroshiColors.Slate4.copy(0.24f), 0.48f to AeroshiColors.Slate1.copy(0.16f), 1f to AeroshiColors.Slate3.copy(0.14f))
            else -> Brush.verticalGradient(0f to AeroshiColors.Slate3.copy(0.10f), 1f to AeroshiColors.Slate1.copy(0.18f))
        }
    }

    Column(
        Modifier
            .fillMaxWidth()
            .height(166.dp)
            .graphicsLayer {
                val en = enProvider().coerceIn(0f, 1f)
                val s = lerpFloat(0.92f, lerpFloat(1f, 0.92f, pageOffset), en)
                scaleX = s
                scaleY = s
                alpha = lerpFloat(0.46f, lerpFloat(1f, 0.56f, pageOffset), en)
            }
            .fauxGlassSurface(
                shape,
                fill,
                border,
                if (activeEff) 0.28f else if (presetsEnabled) 0.14f else 0.08f,
                if (activeEff) 0.10f else if (presetsEnabled) 0.05f else 0.03f,
            )
            .clip(shape)
            .drawWithCache {
                if (size.width <= 0f || size.height <= 0f) return@drawWithCache onDrawWithContent { drawContent() }
                val bw = 84.dp.toPx()
                val bh = hypot(size.width, size.height) * 1.45f
                val travel = (size.width + size.height) * 0.35355f + bw * 0.5f
                val cx = size.width / 2f
                val brush = Brush.horizontalGradient(
                    0f to Color.Transparent,
                    0.5f to Color.White.copy(0.17f),
                    1f to Color.Transparent,
                    startX = cx - bw / 2f,
                    endX = cx + bw / 2f,
                )
                onDrawWithContent {
                    drawContent()
                    if (isSweep) {
                        val t = sweepProvider()
                        if (t in 0.001f..0.999f) rotate(45f, center) {
                            translate(lerpFloat(-travel, travel, t), 0f) {
                                drawRect(brush, Offset(center.x - bw / 2f, center.y - bh / 2f), Size(bw, bh))
                            }
                        }
                    }
                }
            }
            .clickable(remember { MutableInteractionSource() }, null, role = Role.Tab, onClick = onClick)
            .padding(14.dp),
        verticalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            AeroshiIconBadge(
                audioPresetIconFor(preset.iconKey),
                if (activeEff) AeroshiColors.TextActiveTab else AeroshiColors.TextMuted,
                size = 34.dp,
                iconSize = 16.dp,
                cornerRadius = 10.dp,
            )
            Row(horizontalArrangement = Arrangement.spacedBy(3.dp), verticalAlignment = Alignment.CenterVertically) {
                for (bar in 1..3) {
                    val lit = bar <= preset.speedBars
                    Box(
                        Modifier
                            .size(10.dp, 3.dp)
                            .clip(CircleShape)
                            .background(
                                when {
                                    lit && activeEff -> AeroshiColors.TextActiveTab
                                    lit && presetsEnabled -> AeroshiColors.TextMuted.copy(0.75f)
                                    lit -> AeroshiColors.Slate3.copy(0.55f)
                                    else -> AeroshiColors.Slate3.copy(0.25f)
                                },
                            ),
                    )
                }
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                preset.title,
                color = when {
                    activeEff -> AeroshiColors.TextActiveTab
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
                preset.subtitle,
                color = AeroshiColors.TextMuted,
                fontSize = 11.5.sp,
                lineHeight = 15.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(
                stringResource(R.string.top_speed_fmt, preset.speedLabel),
                color = AeroshiColors.TextMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
            )
            Box(
                Modifier
                    .clip(CircleShape)
                    .background(if (activeEff) AeroshiColors.Slate4.copy(0.24f) else AeroshiColors.Slate1.copy(if (presetsEnabled) 0.35f else 0.24f))
                    .border(1.dp, if (activeEff) AeroshiColors.SlateBorderStrong else AeroshiColors.SlateBorder, CircleShape)
                    .padding(9.dp, 3.dp),
            ) {
                Text(
                    preset.badgeText,
                    color = if (activeEff) AeroshiColors.TextActiveTab else AeroshiColors.TextMuted,
                    style = androidx.compose.material3.LocalTextStyle.current.copy(
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.SemiBold,
                    ).tabular(),
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun AudioPresetDotIndicator(
    count: Int,
    currentPage: Int,
    offsetFrac: Float,
    onDotClick: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val pos = currentPage + offsetFrac
    val inactive = AeroshiColors.Slate3.copy(0.40f)
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
        for (i in 0 until count) {
            val raw = ((pos - i) % count + count) % count
            val factor = (1f - min(raw, count - raw)).coerceIn(0f, 1f)
            Box(
                Modifier
                    .height(5.dp)
                    .width(lerpFloat(5f, 18f, factor).dp)
                    .clip(CircleShape)
                    .background(lerp(inactive, AeroshiColors.Slate4, factor))
                    .clickable(remember { MutableInteractionSource() }, null) { onDotClick(i) },
            )
        }
    }
}

private fun audioPresetIconFor(key: AudioPresetIconKey): ImageVector = when (key) {
    AudioPresetIconKey.SIGNATURE -> Lucide.Diamond
    AudioPresetIconKey.ENHANCED -> Lucide.Sparkles
    AudioPresetIconKey.SLOWED -> Lucide.Clock
    AudioPresetIconKey.FLOW -> Lucide.Waves
    AudioPresetIconKey.CLEAR -> Lucide.SlidersHorizontal
    AudioPresetIconKey.DJ -> Lucide.Disc3
    AudioPresetIconKey.BALANCED -> Lucide.Scale
    AudioPresetIconKey.BASS -> Lucide.Speaker
    AudioPresetIconKey.VOCAL -> Lucide.Mic
    AudioPresetIconKey.BRIGHT -> Lucide.Sun
    AudioPresetIconKey.NORMALIZE -> Lucide.Activity
}
