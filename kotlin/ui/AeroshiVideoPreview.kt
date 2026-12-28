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
import dev.jdtech.mpv.MPVLib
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
    var isMpvReady by remember(res.tempFile.absolutePath) { mutableStateOf(false) }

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
            if (!state.isAudio) {
                AeroshiGlassToggle(
                    checked = state.useNativeSwDecoder,
                    onCheckedChange = { useDecodingCopy ->
                        state.useNativeSwDecoder = useDecodingCopy
                        // Kiri (false) = mediacodec (Full), Kanan (true) = mediacodec-copy (Decoding)
                        if (isMpvReady) {
                            try {
                                MPVLib.setPropertyString(
                                    "hwdec",
                                    if (useDecodingCopy) "mediacodec-copy" else "mediacodec",
                                )
                            } catch (_: Throwable) {}
                        }
                    },
                    modifier = Modifier.align(Alignment.CenterEnd),
                )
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
            if (state.isAudio) AudioPreviewStage(res.tempFile.name, codecText, state.isPlaying)
            else {
                val aspect = state.videoAspectRatio.coerceIn(0.35f, 3.2f)
                val boxRatio = if (maxHeight > 0.dp) maxWidth / maxHeight else 16f / 9f
                val videoMod = if (aspect > boxRatio) Modifier.fillMaxWidth().aspectRatio(aspect) else Modifier.fillMaxHeight().aspectRatio(aspect)
                AndroidView(
                    modifier = videoMod,
                    factory = { ctx ->
                        android.view.TextureView(ctx).apply {
                            isOpaque = true
                            surfaceTextureListener = object : android.view.TextureView.SurfaceTextureListener {
                                private var surface: android.view.Surface? = null
                                override fun onSurfaceTextureAvailable(st: android.graphics.SurfaceTexture, width: Int, height: Int) {
                                    surface = android.view.Surface(st).also { s ->
                                        MPVLib.create(ctx.applicationContext)
                                        MPVLib.setOptionString("vo", "gpu")
                                        MPVLib.setOptionString("gpu-context", "android")
                                        MPVLib.setOptionString("opengl-es", "yes")
                                        MPVLib.setOptionString("hwdec", if (state.useNativeSwDecoder) "mediacodec-copy" else "mediacodec")
                                        MPVLib.setOptionString("loop-file", "inf")
                                        MPVLib.init()
                                        MPVLib.attachSurface(s)
                                        MPVLib.setPropertyString("android-surface-size", "${width}x${height}")
                                        MPVLib.command(arrayOf("loadfile", res.tempFile.absolutePath))
                                        isMpvReady = true
                                        state.isPlaying = true
                                        // Matikan ExoPlayer karena MPV sudah handle video + audio
                                        try { state.player.pause() } catch (_: Throwable) {}
                                    }
                                }
                                override fun onSurfaceTextureSizeChanged(st: android.graphics.SurfaceTexture, width: Int, height: Int) {
                                    if (isMpvReady) {
                                        MPVLib.setPropertyString("android-surface-size", "${width}x${height}")
                                    }
                                }
                                override fun onSurfaceTextureDestroyed(st: android.graphics.SurfaceTexture): Boolean {
                                    if (isMpvReady) {
                                        isMpvReady = false
                                        try {
                                            MPVLib.detachSurface()
                                            MPVLib.destroy()
                                        } catch (_: Throwable) {}
                                    }
                                    surface?.release()
                                    surface = null
                                    return true
                                }
                                override fun onSurfaceTextureUpdated(st: android.graphics.SurfaceTexture) {}
                            }
                        }
                    },
                )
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
                modifier = Modifier.align(Alignment.CenterStart).padding(start = 32.dp),
            ) {
                SeekFeedbackChip(label = "-10s", isForward = false)
            }

            // Indikator double-tap +10s (kanan)
            androidx.compose.animation.AnimatedVisibility(
                visible = state.seekFeedbackDir > 0,
                enter = fadeIn(tween(100)),
                exit = fadeOut(tween(220)),
                modifier = Modifier.align(Alignment.CenterEnd).padding(end = 32.dp),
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
