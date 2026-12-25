package com.scott.aeroshi.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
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
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.AspectRatioFrameLayout
import androidx.media3.ui.PlayerView
import com.composables.icons.lucide.*
import com.scott.aeroshi.R
import com.scott.aeroshi.logics.PreviewResult
import com.scott.aeroshi.logics.VideoPreviewState
import com.scott.aeroshi.logics.rememberVideoPreviewState

private val PreviewBg = Color(0xFF050608)
private val PreviewBarBg = Color(0xFF0B0D12)

@Composable
fun AeroshiVideoPreviewDialog(
    result: PreviewResult,
    isFromDraft: Boolean = false,
    onClearInput: () -> Unit = {},
    onDraftSaved: () -> Unit = {},
    onShareDraft: () -> Unit = {},
    enableAudioBooster: Boolean = true,
    onClose: () -> Unit,
) {
    val state = rememberVideoPreviewState(
        result = result,
        isFromDraft = isFromDraft,
        onClearInput = onClearInput,
        onDraftSaved = onDraftSaved,
        onShareDraft = onShareDraft,
        enableAudioBooster = enableAudioBooster,
        onClose = onClose,
    )
    Dialog(
        onDismissRequest = state::onCloseClick,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        AeroshiVideoPreviewScreen(state = state)
    }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun AeroshiVideoPreviewScreen(state: VideoPreviewState) {
    val result = state.result
    BackHandler { state.onCloseClick() }

    val metaSummary = remember(result) {
        if (result.sourceSizeBytes > 0L && result.outputSizeBytes > 0L) {
            "${formatFileSize(result.sourceSizeBytes)} → ${formatFileSize(result.outputSizeBytes)} · ${result.codecLabel}"
        } else if (result.outputSizeBytes > 0L) {
            "${formatFileSize(result.outputSizeBytes)} · ${result.codecLabel}"
        } else result.codecLabel
    }
    val secondEnabled = if (state.isFromDraft) !state.isSaving else (!state.isSaving && !state.isDrafting && !state.isDrafted && !state.isSaved)
    val secondLabel = stringResource(
        when {
            state.isFromDraft -> R.string.draft_share
            state.isDrafting -> R.string.preview_drafting
            state.isDrafted -> R.string.preview_drafted
            else -> R.string.preview_draft
        },
    )
    val secondIcon = when {
        state.isFromDraft -> Lucide.Share2
        state.isDrafted -> Lucide.Check
        else -> Lucide.History
    }

    Column(modifier = Modifier.fillMaxSize().background(PreviewBg).statusBarsPadding()) {
        Column(
            modifier = Modifier.fillMaxWidth().background(PreviewBarBg).padding(horizontal = 16.dp, vertical = 10.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(text = stringResource(R.string.preview_title), color = AeroshiColors.TextActiveTab, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
            Spacer(modifier = Modifier.height(2.dp))
            Text(text = metaSummary, color = AeroshiColors.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Box(modifier = Modifier.fillMaxWidth().height(1.dp).background(AeroshiColors.SlateBorder.copy(alpha = 0.35f)))

        BoxWithConstraints(
            modifier = Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(Color.Black)
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, onClick = state::togglePlayPause),
            contentAlignment = Alignment.Center,
        ) {
            if (state.isAudio) {
                AudioPreviewStage(fileName = result.tempFile.name, codecLabel = result.codecLabel, isPlaying = state.isPlaying)
            } else {
                val aspect = state.videoAspectRatio.coerceIn(0.35f, 3.2f)
                val boxRatio = if (maxHeight > 0.dp) maxWidth / maxHeight else 16f / 9f
                val videoModifier = if (aspect > boxRatio) Modifier.fillMaxWidth().aspectRatio(aspect) else Modifier.fillMaxHeight().aspectRatio(aspect)

                AndroidView(
                    modifier = videoModifier,
                    factory = { ctx ->
                        PlayerView(ctx).apply {
                            useController = false; isClickable = false; isFocusable = false
                            resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT; player = state.player
                        }
                    },
                    update = { view -> if (view.player !== state.player) view.player = state.player },
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(PreviewBarBg)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(Color.White.copy(alpha = 0.06f))
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = state::togglePlayPause),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = if (state.isPlaying) Lucide.Pause else Lucide.Play,
                        contentDescription = stringResource(if (state.isPlaying) R.string.preview_cd_pause else R.string.preview_cd_play),
                        tint = AeroshiColors.TextActiveTab,
                        modifier = Modifier.size(17.dp),
                    )
                }

                Column(modifier = Modifier.weight(1f)) {
                    PreviewScrubberBar(progress = state.progressFraction, onSeekChange = state::onSeekChange, onSeekFinished = state::onSeekFinished)
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(text = formatDurationMs(state.displayPositionMs), color = AeroshiColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                        Text(text = formatDurationMs(state.durationMs), color = AeroshiColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                PreviewGlassButton(
                    label = stringResource(
                        when {
                            state.isSaving -> R.string.preview_saving
                            state.isSaved -> R.string.preview_saved
                            else -> R.string.preview_save
                        },
                    ),
                    icon = if (state.isSaved) Lucide.Check else Lucide.Download,
                    loading = state.isSaving,
                    accentTint = state.isSaved,
                    enabled = !state.isSaving && !state.isSaved && !state.isDrafting,
                    onClick = state::onSaveClick,
                    modifier = Modifier.weight(1f),
                )
                PreviewGlassButton(
                    label = secondLabel,
                    icon = secondIcon,
                    loading = !state.isFromDraft && state.isDrafting,
                    accentTint = !state.isFromDraft && state.isDrafted,
                    enabled = secondEnabled,
                    onClick = state::onDraftClick,
                    modifier = Modifier.weight(1f),
                )
            }

            Spacer(modifier = Modifier.height(12.dp))

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(38.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(enabled = !state.isSaving && !state.isDrafting, role = Role.Button, onClick = state::onCloseClick),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = stringResource(R.string.preview_close),
                    color = if (state.isSaving || state.isDrafting) AeroshiColors.TextMuted.copy(alpha = 0.45f) else AeroshiColors.TextActiveTab,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    letterSpacing = 0.4.sp,
                )
            }
        }
    }
}

@Composable
private fun AudioPreviewStage(fileName: String, codecLabel: String, isPlaying: Boolean) {
    val pulseTransition = rememberInfiniteTransition(label = "audioPulse")
    val animScale by pulseTransition.animateFloat(
        initialValue = 1f,
        targetValue = 1.06f,
        animationSpec = infiniteRepeatable(tween(950, easing = FastOutSlowInEasing), RepeatMode.Reverse),
        label = "audioPulseScale",
    )
    val emblemScale = if (isPlaying) animScale else 1f
    val borderColor by animateColorAsState(
        if (isPlaying) AeroshiColors.SlateBorderStrong else AeroshiColors.SlateBorder,
        tween(200),
        label = "audioBorderColor",
    )
    val iconTint by animateColorAsState(
        if (isPlaying) AeroshiColors.TextActiveTab else AeroshiColors.TextMuted,
        tween(200),
        label = "audioIconTint",
    )
    val emblemShape = RoundedCornerShape(28.dp)
    val emblemBrush = remember {
        Brush.verticalGradient(0.0f to Color.White.copy(alpha = 0.09f), 1.0f to Color.White.copy(alpha = 0.02f))
    }

    Column(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 28.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(modifier = Modifier.size(168.dp), contentAlignment = Alignment.Center) {
            if (isPlaying) {
                Box(
                    modifier = Modifier
                        .size(168.dp)
                        .graphicsLayer { scaleX = emblemScale; scaleY = emblemScale }
                        .background(Brush.radialGradient(listOf(AeroshiColors.TextActiveTab.copy(alpha = 0.10f), Color.Transparent)), CircleShape),
                )
            }
            Box(
                modifier = Modifier
                    .size(104.dp)
                    .graphicsLayer { scaleX = emblemScale; scaleY = emblemScale }
                    .clip(emblemShape)
                    .background(Color(0xFF0E1117))
                    .background(emblemBrush)
                    .border(1.dp, borderColor, emblemShape),
                contentAlignment = Alignment.Center,
            ) {
                Icon(imageVector = Lucide.Music, contentDescription = null, tint = iconTint, modifier = Modifier.size(40.dp))
            }
        }
        Spacer(modifier = Modifier.height(6.dp))
        Text(
            text = fileName,
            color = AeroshiColors.TextActiveTab,
            fontSize = 13.5.sp,
            fontWeight = FontWeight.SemiBold,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
        )
        if (codecLabel.isNotBlank()) {
            Spacer(modifier = Modifier.height(4.dp))
            Text(text = codecLabel, color = AeroshiColors.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Medium)
        }
    }
}

@Composable
private fun PreviewScrubberBar(progress: Float, onSeekChange: (Float) -> Unit, onSeekFinished: () -> Unit) {
    val clamped = progress.coerceIn(0f, 1f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(26.dp)
            .pointerInput(Unit) {
                detectTapGestures { offset -> if (size.width > 0) { onSeekChange((offset.x / size.width).coerceIn(0f, 1f)); onSeekFinished() } }
            }
            .pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragStart = { offset -> if (size.width > 0) onSeekChange((offset.x / size.width).coerceIn(0f, 1f)) },
                    onHorizontalDrag = { change, _ -> change.consume(); if (size.width > 0) onSeekChange((change.position.x / size.width).coerceIn(0f, 1f)) },
                    onDragEnd = onSeekFinished,
                    onDragCancel = onSeekFinished,
                )
            },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(modifier = Modifier.fillMaxWidth().height(16.dp)) {
            val trackH = 3.dp.toPx()
            val y = (size.height - trackH) / 2f
            val activeW = size.width * clamped
            val thumbR = 6.dp.toPx()
            drawRoundRect(Color.White.copy(alpha = 0.14f), Offset(0f, y), Size(size.width, trackH), CornerRadius(trackH, trackH))
            drawRoundRect(AeroshiColors.TextMuted, Offset(0f, y), Size(activeW, trackH), CornerRadius(trackH, trackH))
            drawCircle(AeroshiColors.TextActiveTab, radius = thumbR, center = Offset(activeW.coerceIn(thumbR, (size.width - thumbR).coerceAtLeast(thumbR)), size.height / 2f))
        }
    }
}

@Composable
private fun PreviewGlassButton(
    label: String,
    icon: ImageVector,
    loading: Boolean,
    accentTint: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale = if (pressed && enabled) 0.96f else 1f
    val borderColor by animateColorAsState(
        when {
            accentTint -> AeroshiColors.SlateBorderStrong
            pressed && enabled -> Color.White.copy(alpha = 0.34f)
            else -> Color.White.copy(alpha = 0.16f)
        },
        tween(140),
        label = "previewGlassBorder",
    )
    val glassBrush = Brush.verticalGradient(
        colors = if (accentTint) listOf(Color.White.copy(alpha = 0.20f), Color.White.copy(alpha = 0.07f))
        else listOf(Color.White.copy(alpha = 0.13f), Color.White.copy(alpha = 0.04f)),
    )

    Row(
        modifier = modifier
            .height(48.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(14.dp))
            .background(Color(0xFF141822))
            .background(glassBrush)
            .border(1.dp, borderColor, RoundedCornerShape(14.dp))
            .clickable(interactionSource = interactionSource, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (loading) {
            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = AeroshiColors.TextActiveTab)
        } else {
            Icon(imageVector = icon, contentDescription = null, tint = AeroshiColors.TextActiveTab, modifier = Modifier.size(17.dp))
        }
        Spacer(modifier = Modifier.width(8.dp))
        Text(text = label, color = AeroshiColors.TextActiveTab, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
    }
}
