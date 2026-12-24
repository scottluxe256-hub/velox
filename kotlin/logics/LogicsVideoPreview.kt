package com.scott.aeroshi.logics

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.annotation.OptIn
import androidx.compose.runtime.*
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.media3.common.MediaItem
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.VideoSize
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import com.scott.aeroshi.R
import com.scott.aeroshi.ui.AeroshiMediaFolder
import com.scott.aeroshi.ui.AeroshiMediaHelper
import kotlinx.coroutines.*
import java.io.File

data class PreviewResult(
    val tempFile: File, val outputExt: String, val mimeType: String,
    val sourceSizeBytes: Long, val outputSizeBytes: Long,
    val codecLabel: String, val durationMs: Long,
)

@Stable
class VideoPreviewState(
    private val context: Context, private val haptic: HapticFeedback,
    private val scope: CoroutineScope, val result: PreviewResult,
    val player: ExoPlayer, private val onClose: () -> Unit,
) {
    var isPlaying by mutableStateOf(true); internal set
    var positionMs by mutableStateOf(0L); internal set
    var durationMs by mutableStateOf(result.durationMs.coerceAtLeast(0L)); internal set
    var videoAspectRatio by mutableStateOf(16f / 9f); internal set
    var isSeeking by mutableStateOf(false); internal set
    var seekFraction by mutableStateOf(0f); internal set
    var isSaving by mutableStateOf(false); private set
    var isSaved by mutableStateOf(false); private set

    val progressFraction: Float
        get() = if (isSeeking) seekFraction else if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    val displayPositionMs: Long
        get() = if (isSeeking && durationMs > 0L) (seekFraction * durationMs).toLong() else positionMs

    fun togglePlayPause() {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (player.isPlaying) player.pause() else player.play()
    }

    fun onSeekChange(fraction: Float) {
        isSeeking = true
        seekFraction = fraction.coerceIn(0f, 1f)
    }

    fun onSeekFinished() {
        val target = if (durationMs > 0L) (seekFraction * durationMs).toLong() else 0L
        positionMs = target
        player.seekTo(target)
        isSeeking = false
    }

    fun onSaveClick() {
        if (isSaving || isSaved) return
        isSaving = true
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                AeroshiMediaHelper.saveFileToPublicMediaStore(
                    context = context, sourceFile = result.tempFile,
                    displayName = result.tempFile.name, mimeType = result.mimeType,
                    folder = AeroshiMediaFolder.VIDEO,
                )
            }
            isSaving = false
            saved.onSuccess { location ->
                isSaved = true
                Toast.makeText(context, context.getString(R.string.preview_toast_saved_fmt, location), Toast.LENGTH_LONG).show()
            }.onFailure { err ->
                Toast.makeText(context, err.message ?: context.getString(R.string.preview_toast_save_failed), Toast.LENGTH_LONG).show()
            }
        }
    }

    fun onDraftClick() {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        Toast.makeText(context, context.getString(R.string.preview_toast_draft_soon), Toast.LENGTH_SHORT).show()
    }

    fun onCloseClick() {
        if (isSaving) return
        player.stop()
        val fileToDelete = result.tempFile
        CoroutineScope(Dispatchers.IO).launch { runCatching { if (fileToDelete.exists()) fileToDelete.delete() } }
        onClose()
    }
}

@OptIn(UnstableApi::class)
private fun buildPreviewPlayer(context: Context, file: File): ExoPlayer {
    // Utamakan HW decoder; bila tidak tersedia atau gagal, fallback ke extension (libdav1d untuk AV1) / SW sistem
    val renderersFactory = DefaultRenderersFactory(context)
        .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_ON)
        .setEnableDecoderFallback(true)
    return ExoPlayer.Builder(context, renderersFactory).build().apply {
        setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
        repeatMode = Player.REPEAT_MODE_ONE
        playWhenReady = true
        prepare()
    }
}

@Composable
fun rememberVideoPreviewState(result: PreviewResult, onClose: () -> Unit): VideoPreviewState {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val player = remember(result.tempFile.absolutePath) { buildPreviewPlayer(context, result.tempFile) }
    val state = remember(result.tempFile.absolutePath, player) { VideoPreviewState(context, haptic, scope, result, player, onClose) }

    DisposableEffect(player, lifecycleOwner) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) { state.isPlaying = playing }
            override fun onPlaybackStateChanged(playbackState: Int) {
                val dur = player.duration
                if (dur > 0L) state.durationMs = dur
            }
            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    val ratio = (videoSize.width * videoSize.pixelWidthHeightRatio) / videoSize.height.toFloat()
                    if (ratio.isFinite() && ratio > 0f) state.videoAspectRatio = ratio
                }
            }
            override fun onPlayerError(error: PlaybackException) {
                Toast.makeText(context, context.getString(R.string.preview_toast_player_error), Toast.LENGTH_LONG).show()
            }
        }
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_PAUSE && player.isPlaying) player.pause()
        }
        player.addListener(listener)
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            player.removeListener(listener)
            player.stop()
            player.clearMediaItems()
            player.release()
        }
    }

    LaunchedEffect(state.isPlaying, state.isSeeking) {
        while (state.isPlaying && !state.isSeeking) {
            state.positionMs = player.currentPosition.coerceAtLeast(0L)
            val dur = player.duration
            if (dur > 0L) state.durationMs = dur
            delay(50L)
        }
    }

    return state
}
