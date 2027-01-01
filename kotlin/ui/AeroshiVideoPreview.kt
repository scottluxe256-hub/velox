package com.scott.aeroshi.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.*
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.*
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.viewinterop.AndroidView
import androidx.compose.ui.window.*
import androidx.media3.common.util.UnstableApi
import androidx.media3.ui.*
import com.composables.icons.lucide.*
import com.scott.aeroshi.R
import com.scott.aeroshi.logics.*
import kotlinx.coroutines.delay

@Composable
fun AeroshiVideoPreviewDialog(
    result: PreviewResult, isFromDraft: Boolean = false, onClearInput: () -> Unit = {},
    onDraftSaved: () -> Unit = {}, onShareDraft: () -> Unit = {}, enableAudioBooster: Boolean = true, onClose: () -> Unit,
) {
    val state = rememberVideoPreviewState(result, isFromDraft, onClearInput, onDraftSaved, onShareDraft, enableAudioBooster, onClose)
    Dialog(state::onCloseClick, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) { AeroshiVideoPreviewScreen(state) }
}

@androidx.annotation.OptIn(UnstableApi::class)
@Composable
private fun AeroshiVideoPreviewScreen(state: VideoPreviewState) {
    val res = state.result; BackHandler(onBack = state::onCloseClick)
    val codecText = state.displayCodecLabel
    val meta = remember(res, codecText) {
        when {
            res.sourceSizeBytes > 0L && res.outputSizeBytes > 0L && codecText.isNotBlank() ->
                "${formatFileSize(res.sourceSizeBytes)} → ${formatFileSize(res.outputSizeBytes)} · $codecText"
            res.sourceSizeBytes > 0L && res.outputSizeBytes > 0L ->
                "${formatFileSize(res.sourceSizeBytes)} → ${formatFileSize(res.outputSizeBytes)}"
            res.outputSizeBytes > 0L && codecText.isNotBlank() ->
                "${formatFileSize(res.outputSizeBytes)} · $codecText"
            res.outputSizeBytes > 0L -> formatFileSize(res.outputSizeBytes)
            else -> codecText
        }
    }
    val secondEnabled = if (state.isFromDraft) !state.isSaving else (!state.isSaving && !state.isDrafting && !state.isDrafted && !state.isSaved)
    val secondLabel = stringResource(when { state.isFromDraft -> R.string.draft_share; state.isDrafting -> R.string.preview_drafting; state.isDrafted -> R.string.preview_drafted; else -> R.string.preview_draft })
    val secondIcon = when { state.isFromDraft -> Lucide.Share2; state.isDrafted -> Lucide.Check; else -> Lucide.History }

    // Auto-hide indikator -10s / +10s
    LaunchedEffect(state.seekFeedbackSeq) {
        if (state.seekFeedbackDir != 0) {
            delay(550L)
            state.clearSeekFeedback()
        }
    }
    Column(Modifier.fillMaxSize().background(AeroshiColors.PreviewBg).statusBarsPadding()) {
        Box(Modifier.fillMaxWidth().background(AeroshiColors.PreviewBar).padding(16.dp, 10.dp)) {
            Column(Modifier.align(Alignment.Center), horizontalAlignment = Alignment.CenterHorizontally) {
                Text(stringResource(R.string.preview_title), color = AeroshiColors.TextActiveTab, fontSize = 15.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
                Spacer(Modifier.height(2.dp))
                Text(meta, color = AeroshiColors.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        AeroshiDivider(color = AeroshiColors.SlateBorder.copy(0.35f))
        BoxWithConstraints(
            Modifier
                .fillMaxWidth()
                .weight(1f)
                .background(Color.Black)
                .pointerInput(Unit) {
                    detectTapGestures(
                        onTap = { state.togglePlayPause() },
                        onDoubleTap = { offset ->
                            if (offset.x < size.width / 2f) state.seekBy(-10_000L)
                            else state.seekBy(10_000L)
                        },
                        onLongPress = {
                            state.toggleSpeed2x(true)
                        },
                        onPress = {
                            try {
                                awaitRelease()
                            } finally {
                                if (state.isSpeed2x) state.toggleSpeed2x(false)
                            }
                        },
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            when {
                state.isUnsupported -> UnsupportedVideoStage(
                    message = state.unsupportedMessage
                        ?: stringResource(R.string.preview_unsupported_hw_sub),
                )
                state.isAudio -> AudioPreviewStage(res.tempFile.name, codecText, state.isPlaying)
                else -> {
                    val aspect = state.videoAspectRatio.coerceIn(0.35f, 3.2f)
                    val boxRatio = if (maxHeight > 0.dp) maxWidth / maxHeight else 16f / 9f
                    val videoMod = if (aspect > boxRatio) Modifier.fillMaxWidth().aspectRatio(aspect) else Modifier.fillMaxHeight().aspectRatio(aspect)
                    AndroidView(
                        modifier = videoMod,
                        factory = { ctx ->
                            PlayerView(ctx).apply {
                                useController = false
                                resizeMode = AspectRatioFrameLayout.RESIZE_MODE_FIT
                                setShutterBackgroundColor(android.graphics.Color.BLACK)
                                player = state.player
                            }
                        },
                        update = { view ->
                            if (view.player !== state.player) {
                                view.player = state.player
                            }
                        },
                    )
                }
            }

            // Badge 2x saat layar ditekan & ditahan
            androidx.compose.animation.AnimatedVisibility(
                visible = state.isSpeed2x,
                enter = fadeIn(tween(120)),
                exit = fadeOut(tween(150)),
                modifier = Modifier.align(Alignment.TopCenter).padding(top = 18.dp),
            ) {
                Row(
                    Modifier
                        .clip(RoundedCornerShape(50))
                        .background(Color.Black.copy(alpha = 0.65f))
                        .border(1.dp, Color.White.copy(alpha = 0.16f), RoundedCornerShape(50))
                        .padding(horizontal = 12.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp),
                ) {
                    Icon(Lucide.FastForward, null, tint = AeroshiColors.TextActiveTab, modifier = Modifier.size(13.dp))
                    Text("2x", color = AeroshiColors.TextActiveTab, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold)
                }
            }

            // Indikator double-tap -10s (kiri)
            androidx.compose.animation.AnimatedVisibility(
                visible = state.seekFeedbackDir < 0,
                enter = fadeIn(tween(100)),
                exit = fadeOut(tween(220)),
                modifier = Modifier.align(Alignment.CenterStart).padding(start = 72.dp),
            ) {
                SeekFeedbackChip(label = "-10s", isForward = false)
            }

            // Indikator double-tap +10s (kanan)
            androidx.compose.animation.AnimatedVisibility(
                visible = state.seekFeedbackDir > 0,
                enter = fadeIn(tween(100)),
                exit = fadeOut(tween(220)),
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 72.dp),
            ) {
                SeekFeedbackChip(label = "+10s", isForward = true)
            }
        }
        Column(Modifier.fillMaxWidth().background(AeroshiColors.PreviewBar).navigationBarsPadding().padding(16.dp, 14.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(Modifier.size(36.dp).clip(CircleShape).background(Color.White.copy(0.06f)).clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = state::togglePlayPause), contentAlignment = Alignment.Center) {
                    Icon(if (state.isPlaying) Lucide.Pause else Lucide.Play, stringResource(if (state.isPlaying) R.string.preview_cd_pause else R.string.preview_cd_play), tint = AeroshiColors.TextActiveTab, modifier = Modifier.size(17.dp))
                }
                Column(Modifier.weight(1f)) {
                    AeroshiScrubberBar(state.progressFraction, state::onSeekChange, state::onSeekFinished)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(formatDurationMs(state.displayPositionMs), color = AeroshiColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                        Text(formatDurationMs(state.durationMs), color = AeroshiColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                AeroshiGlassButton(stringResource(when { state.isSaving -> R.string.preview_saving; state.isSaved -> R.string.preview_saved; else -> R.string.preview_save }), if (state.isSaved) Lucide.Check else Lucide.Download, state::onSaveClick, Modifier.weight(1f), state.isSaving, !state.isSaving && !state.isSaved && !state.isDrafting, if (state.isSaved) AeroshiColors.Success else null, 48.dp, 14.dp, 13.5.sp, 17.dp)
                AeroshiGlassButton(secondLabel, secondIcon, state::onDraftClick, Modifier.weight(1f), !state.isFromDraft && state.isDrafting, secondEnabled, if (!state.isFromDraft && state.isDrafted) AeroshiColors.Success else null, 48.dp, 14.dp, 13.5.sp, 17.dp)
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().height(38.dp).clip(RoundedCornerShape(10.dp)).clickable(!state.isSaving && !state.isDrafting, role = Role.Button, onClick = state::onCloseClick), contentAlignment = Alignment.Center) {
                Text(stringResource(R.string.preview_close), color = if (state.isSaving || state.isDrafting) AeroshiColors.TextMuted.copy(0.45f) else AeroshiColors.TextActiveTab, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 0.4.sp)
            }
        }
    }
}

@Composable
private fun SeekFeedbackChip(label: String, isForward: Boolean) {
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Icon(if (isForward) Lucide.RotateCw else Lucide.RotateCcw, null, tint = AeroshiColors.TextActiveTab, modifier = Modifier.size(22.dp))
        Spacer(Modifier.height(2.dp))
        Text(label, color = AeroshiColors.TextActiveTab, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun AudioPreviewStage(fileName: String, codecLabel: String, isPlaying: Boolean) {
    val pulse by rememberInfiniteTransition("audioPulse").animateFloat(1f, 1.06f, infiniteRepeatable(tween(950, easing = FastOutSlowInEasing), RepeatMode.Reverse), label = "audioScale")
    val scale = if (isPlaying) pulse else 1f
    val border by animateColorAsState(if (isPlaying) AeroshiColors.SlateBorderStrong else AeroshiColors.SlateBorder, tween(200), label = "audioBorder")
    val tint by animateColorAsState(if (isPlaying) AeroshiColors.TextActiveTab else AeroshiColors.TextMuted, tween(200), label = "audioTint")
    val brush = remember { Brush.verticalGradient(0f to Color.White.copy(0.09f), 1f to Color.White.copy(0.02f)) }

    Column(Modifier.fillMaxWidth().padding(horizontal = 28.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box(Modifier.size(168.dp), contentAlignment = Alignment.Center) {
            if (isPlaying) Box(Modifier.size(168.dp).graphicsLayer { scaleX = scale; scaleY = scale }.background(Brush.radialGradient(listOf(AeroshiColors.TextActiveTab.copy(0.10f), Color.Transparent)), CircleShape))
            Box(Modifier.size(104.dp).graphicsLayer { scaleX = scale; scaleY = scale }.clip(RoundedCornerShape(28.dp)).background(AeroshiColors.DialogBg).background(brush).border(1.dp, border, RoundedCornerShape(28.dp)), contentAlignment = Alignment.Center) {
                Icon(Lucide.Music, null, tint = tint, modifier = Modifier.size(40.dp))
            }
        }
        Spacer(Modifier.height(6.dp))
        Text(fileName, color = AeroshiColors.TextActiveTab, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
        if (codecLabel.isNotBlank()) { Spacer(Modifier.height(4.dp)); Text(codecLabel, color = AeroshiColors.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.Medium) }
    }
}

@Composable
private fun UnsupportedVideoStage(message: String) {
    Column(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        Box(
            Modifier
                .size(64.dp)
                .clip(CircleShape)
                .background(Color.White.copy(alpha = 0.06f))
                .border(1.dp, AeroshiColors.SlateBorderStrong, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Lucide.TriangleAlert,
                contentDescription = null,
                tint = Color(0xFFF59E0B),
                modifier = Modifier.size(28.dp),
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = stringResource(R.string.preview_unsupported_title),
            color = AeroshiColors.TextActiveTab,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
        )
        Spacer(Modifier.height(6.dp))
        Text(
            text = message,
            color = AeroshiColors.TextMuted,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            textAlign = TextAlign.Center,
        )
    }
}

@Composable
fun AeroshiAudioPreviewDialog(
    result: PreviewResult,
    isFromDraft: Boolean = false,
    onClearInput: () -> Unit = {},
    onDraftSaved: () -> Unit = {},
    onShareDraft: () -> Unit = {},
    enableAudioBooster: Boolean = true,
    onClose: () -> Unit,
) {
    val state = rememberVideoPreviewState(result, isFromDraft, onClearInput, onDraftSaved, onShareDraft, enableAudioBooster, onClose)
    Dialog(
        onDismissRequest = state::onCloseClick,
        DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        BackHandler(onBack = state::onCloseClick)
        val res = state.result
        val codecText = state.displayCodecLabel
        val sizeLine = remember(res.sourceSizeBytes, res.outputSizeBytes) {
            when {
                res.sourceSizeBytes > 0L && res.outputSizeBytes > 0L ->
                    "${formatFileSize(res.sourceSizeBytes)} → ${formatFileSize(res.outputSizeBytes)}"
                res.outputSizeBytes > 0L -> formatFileSize(res.outputSizeBytes)
                else -> ""
            }
        }
        val secondEnabled = if (state.isFromDraft) !state.isSaving else (!state.isSaving && !state.isDrafting && !state.isDrafted && !state.isSaved)
        val secondLabel = stringResource(when { state.isFromDraft -> R.string.draft_share; state.isDrafting -> R.string.preview_drafting; state.isDrafted -> R.string.preview_drafted; else -> R.string.preview_draft })
        val secondIcon = when { state.isFromDraft -> Lucide.Share2; state.isDrafted -> Lucide.Check; else -> Lucide.History }

        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.58f))
                .clickable(remember { MutableInteractionSource() }, null, onClick = state::onCloseClick)
                .padding(horizontal = 20.dp),
            contentAlignment = Alignment.Center,
        ) {
            AeroshiGlassCard(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(remember { MutableInteractionSource() }, null) {},
                cornerRadius = 22.dp,
                fillBrush = AeroshiGradients.GlassCardStrong,
                topRimAlpha = 0.22f,
                contentPadding = PaddingValues(18.dp),
            ) {
                Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
                    // Header: Preview + ukuran before→after + codec + tombol X
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.Top,
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(
                                text = stringResource(R.string.preview_title),
                                color = AeroshiColors.TextPrimary,
                                fontSize = 16.sp,
                                fontWeight = FontWeight.SemiBold,
                                maxLines = 1,
                            )
                            if (sizeLine.isNotBlank()) {
                                Text(
                                    text = sizeLine,
                                    color = AeroshiColors.TextMuted,
                                    style = androidx.compose.material3.LocalTextStyle.current.copy(
                                        fontSize = 11.5.sp,
                                        fontWeight = FontWeight.Medium,
                                    ).tabular(),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            if (codecText.isNotBlank()) {
                                Text(
                                    text = codecText,
                                    color = AeroshiColors.TextMuted.copy(0.75f),
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Medium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        }
                        Box(
                            modifier = Modifier
                                .size(34.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(0.06f))
                                .border(1.dp, AeroshiColors.SlateBorder.copy(0.6f), CircleShape)
                                .clickable(!state.isSaving && !state.isDrafting, role = Role.Button, onClick = state::onCloseClick),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(Lucide.X, stringResource(R.string.preview_close), tint = AeroshiColors.TextMuted, modifier = Modifier.size(16.dp))
                        }
                    }

                    AeroshiDivider(color = AeroshiColors.SlateBorder.copy(0.4f))

                    // Player: Tombol Pause/Resume kiri + slider durasi
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(42.dp)
                                .clip(CircleShape)
                                .background(Color.White.copy(0.08f))
                                .border(1.dp, AeroshiColors.SlateBorder.copy(0.7f), CircleShape)
                                .clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = state::togglePlayPause),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = if (state.isPlaying) Lucide.Pause else Lucide.Play,
                                contentDescription = stringResource(if (state.isPlaying) R.string.preview_cd_pause else R.string.preview_cd_play),
                                tint = AeroshiColors.TextActiveTab,
                                modifier = Modifier.size(18.dp),
                            )
                        }
                        Column(Modifier.weight(1f)) {
                            AeroshiScrubberBar(state.progressFraction, state::onSeekChange, state::onSeekFinished)
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text(formatDurationMs(state.displayPositionMs), color = AeroshiColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                                Text(formatDurationMs(state.durationMs), color = AeroshiColors.TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                            }
                        }
                    }

                    // Tombol aksi: Simpan & Draft (atau Simpan & Bagikan dari Draft)
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AeroshiGlassButton(
                            label = stringResource(when { state.isSaving -> R.string.preview_saving; state.isSaved -> R.string.preview_saved; else -> R.string.preview_save }),
                            icon = if (state.isSaved) Lucide.Check else Lucide.Download,
                            onClick = state::onSaveClick,
                            modifier = Modifier.weight(1f),
                            loading = state.isSaving,
                            enabled = !state.isSaving && !state.isSaved && !state.isDrafting,
                            activeTint = if (state.isSaved) AeroshiColors.Success else null,
                            height = 44.dp,
                        )
                        AeroshiGlassButton(
                            label = secondLabel,
                            icon = secondIcon,
                            onClick = state::onDraftClick,
                            modifier = Modifier.weight(1f),
                            loading = !state.isFromDraft && state.isDrafting,
                            enabled = secondEnabled,
                            activeTint = if (!state.isFromDraft && state.isDrafted) AeroshiColors.Success else null,
                            height = 44.dp,
                        )
                    }
                }
            }
        }
    }
}
