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
import androidx.media3.common.AudioAttributes
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MimeTypes
import androidx.media3.common.PlaybackException
import androidx.media3.common.Player
import androidx.media3.common.Tracks
import androidx.media3.common.VideoSize
import androidx.media3.common.audio.AudioProcessor
import androidx.media3.common.audio.BaseAudioProcessor
import androidx.media3.common.util.UnstableApi
import androidx.media3.exoplayer.DefaultRenderersFactory
import androidx.media3.exoplayer.ExoPlayer
import androidx.media3.exoplayer.audio.AudioCapabilities
import androidx.media3.exoplayer.audio.AudioSink
import androidx.media3.exoplayer.audio.DefaultAudioSink
import androidx.media3.exoplayer.mediacodec.MediaCodecSelector
import androidx.media3.exoplayer.mediacodec.MediaCodecUtil
import com.scott.aeroshi.R
import com.scott.aeroshi.ui.AeroshiMediaFolder
import com.scott.aeroshi.ui.AeroshiMediaHelper
import kotlinx.coroutines.*
import java.io.File
import java.nio.ByteBuffer

private val AudioExtensions = setOf("opus", "ogg", "m4a", "aac", "mp3", "flac", "wav", "ac3", "eac3", "alac")

data class PreviewResult(
    val tempFile: File,
    val outputExt: String,
    val mimeType: String,
    val sourceSizeBytes: Long,
    val outputSizeBytes: Long,
    val codecLabel: String,
    val durationMs: Long,
) {
    val isAudio: Boolean
        get() = mimeType.startsWith("audio/", ignoreCase = true) ||
            outputExt.lowercase().trimStart('.') in AudioExtensions
}

@Stable
class VideoPreviewState(
    private val context: Context,
    private val haptic: HapticFeedback,
    private val scope: CoroutineScope,
    val result: PreviewResult,
    initialPlayer: ExoPlayer,
    val isFromDraft: Boolean,
    private val audioBooster: PreviewAudioBooster? = null,
    private val onClearInput: () -> Unit,
    private val onDraftSaved: () -> Unit,
    private val onShareDraft: () -> Unit,
    private val onClose: () -> Unit,
) {
    val isAudio: Boolean get() = result.isAudio

    var player by mutableStateOf(initialPlayer); internal set
    var isPlaying by mutableStateOf(false); internal set
    var isSpeed2x by mutableStateOf(false); private set
    var seekFeedbackDir by mutableStateOf(0); private set // -1 = -10s, 1 = +10s, 0 = sembunyi
    var seekFeedbackSeq by mutableStateOf(0); private set
    var positionMs by mutableStateOf(0L); internal set
    var durationMs by mutableStateOf(result.durationMs.coerceAtLeast(0L)); internal set
    var videoAspectRatio by mutableStateOf(16f / 9f); internal set
    var detectedVideoCodec by mutableStateOf(""); internal set
    var detectedAudioCodec by mutableStateOf(""); internal set
    var isSeeking by mutableStateOf(false); internal set
    var seekFraction by mutableStateOf(0f); internal set
    var isSaving by mutableStateOf(false); private set
    var isSaved by mutableStateOf(false); private set
    var isDrafting by mutableStateOf(false); private set
    var isDrafted by mutableStateOf(false); private set
    var usingSoftwareFallback by mutableStateOf(false); internal set
    private var isClosing = false

    internal val isClosingNow: Boolean get() = isClosing

    val displayCodecLabel: String
        get() {
            val base = result.codecLabel.trim()
            val v = detectedVideoCodec
            val a = detectedAudioCodec
            if (isAudio) return a.ifBlank { base }
            if (base.contains('+') || base.contains('·')) return base
            val videoPart = base.ifBlank { v }
            return when {
                videoPart.isNotBlank() && a.isNotBlank() -> "$videoPart + $a"
                videoPart.isNotBlank() -> videoPart
                else -> a
            }
        }

    val progressFraction: Float
        get() = if (isSeeking) seekFraction else if (durationMs > 0L) (positionMs.toFloat() / durationMs.toFloat()).coerceIn(0f, 1f) else 0f

    val displayPositionMs: Long
        get() = if (isSeeking && durationMs > 0L) (seekFraction * durationMs).toLong() else positionMs

    fun togglePlayPause() {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        if (player.isPlaying) player.pause() else player.play()
    }

    fun seekBy(deltaMs: Long) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val total = player.duration.takeIf { it > 0L } ?: durationMs
        val current = player.currentPosition.coerceAtLeast(0L)
        val target = if (total > 0L) (current + deltaMs).coerceIn(0L, total) else (current + deltaMs).coerceAtLeast(0L)
        positionMs = target
        player.seekTo(target)
        seekFeedbackDir = if (deltaMs < 0L) -1 else 1
        seekFeedbackSeq++
    }

    fun clearSeekFeedback() {
        seekFeedbackDir = 0
    }

    fun toggleSpeed2x(enabled: Boolean) {
        if (isSpeed2x == enabled) return
        isSpeed2x = enabled
        if (enabled) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        try {
            player.setPlaybackSpeed(if (enabled) 2f else 1f)
        } catch (_: Throwable) { }
    }

    fun onSeekChange(fraction: Float) { isSeeking = true; seekFraction = fraction.coerceIn(0f, 1f) }

    fun onSeekFinished() {
        val target = if (durationMs > 0L) (seekFraction * durationMs).toLong() else 0L
        positionMs = target
        player.seekTo(target)
        isSeeking = false
    }

    fun onSaveClick() {
        if (isSaving || isSaved || isDrafting || isClosing) return
        isSaving = true
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val appContext = context.applicationContext
        val snapResult = result
        scope.launch {
            val saved = withContext(Dispatchers.IO) {
                AeroshiMediaHelper.saveFileToPublicMediaStore(
                    context = appContext,
                    sourceFile = snapResult.tempFile,
                    displayName = snapResult.tempFile.name,
                    mimeType = snapResult.mimeType,
                    folder = AeroshiMediaFolder.VIDEO,
                )
            }
            isSaving = false
            saved.onSuccess { location ->
                isSaved = true
                if (!isFromDraft) onClearInput()
                Toast.makeText(appContext, appContext.getString(R.string.preview_toast_saved_fmt, location), Toast.LENGTH_LONG).show()
            }.onFailure { err ->
                Toast.makeText(appContext, err.message ?: appContext.getString(R.string.preview_toast_save_failed), Toast.LENGTH_LONG).show()
            }
        }
    }

    fun onDraftClick() {
        if (isFromDraft) {
            if (!isSaving && !isClosing) {
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                onShareDraft()
            }
            return
        }
        if (isSaving || isDrafting || isDrafted || isSaved || isClosing) return
        isDrafting = true
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        val appContext = context.applicationContext
        val snapResult = result
        scope.launch {
            val saved = withContext(Dispatchers.IO) { AeroshiDraftStore.saveVideoDraft(appContext, snapResult) }
            isDrafting = false
            saved.onSuccess {
                isDrafted = true
                onClearInput()
                onDraftSaved()
                Toast.makeText(appContext, appContext.getString(R.string.preview_toast_draft_saved), Toast.LENGTH_SHORT).show()
            }.onFailure { err ->
                Toast.makeText(appContext, err.message ?: appContext.getString(R.string.preview_toast_draft_failed), Toast.LENGTH_LONG).show()
            }
        }
    }

    fun onCloseClick() {
        if (isSaving || isDrafting || isClosing) return
        if (isFromDraft) {
            isClosing = true
            audioBooster?.release()
            player.stop()
            onClose()
            return
        }
        if (isSaved || isDrafted) {
            isClosing = true
            audioBooster?.release()
            player.stop()
            val fileToDelete = result.tempFile
            CoroutineScope(Dispatchers.IO).launch { try { if (fileToDelete.exists()) fileToDelete.delete() } catch (_: Throwable) { } }
            onClose()
            return
        }
        isClosing = true
        isDrafting = true
        audioBooster?.release()
        player.stop()
        val appContext = context.applicationContext
        val snapResult = result
        CoroutineScope(NonCancellable + Dispatchers.IO).launch {
            val saved = AeroshiDraftStore.saveVideoDraft(appContext, snapResult)
            if (saved.isSuccess) try { if (snapResult.tempFile.exists()) snapResult.tempFile.delete() } catch (_: Throwable) { }
            withContext(Dispatchers.Main) {
                isDrafting = false
                saved.onSuccess {
                    onClearInput()
                    onDraftSaved()
                    Toast.makeText(appContext, appContext.getString(R.string.preview_toast_auto_drafted), Toast.LENGTH_SHORT).show()
                    onClose()
                }.onFailure { err ->
                    isClosing = false
                    Toast.makeText(appContext, err.message ?: appContext.getString(R.string.preview_toast_draft_failed), Toast.LENGTH_LONG).show()
                }
            }
        }
    }
}

private fun formatCodecShortLabel(mimeType: String?, isAudio: Boolean): String {
    if (mimeType.isNullOrBlank()) return ""
    val m = mimeType.lowercase()
    return if (isAudio) {
        when {
            m.contains("opus") -> "OPUS"
            m.contains("mp4a") || m.contains("aac") -> "AAC"
            m.contains("eac3") -> "EAC3"
            m.contains("ac3") -> "AC3"
            m.contains("flac") -> "FLAC"
            m.contains("alac") -> "ALAC"
            m.contains("vorbis") -> "VORBIS"
            m.contains("mpeg") -> "MP3"
            m.contains("raw") || m.contains("pcm") -> "PCM"
            else -> m.substringAfter('/').uppercase()
        }
    } else {
        when {
            m.contains("hevc") || m.contains("h265") -> "H.265"
            m.contains("avc") || m.contains("h264") -> "H.264"
            m.contains("av01") || m.contains("av1") -> "AV1"
            m.contains("vp9") || m.contains("vp09") -> "VP9"
            m.contains("vp8") -> "VP8"
            else -> m.substringAfter('/').uppercase()
        }
    }
}

private fun buildPreviewAudioAttributes(useSpeakerProfile: Boolean): AudioAttributes =
    AudioAttributes.Builder()
        .setUsage(if (useSpeakerProfile) C.USAGE_GAME else C.USAGE_MEDIA)
        .setContentType(C.AUDIO_CONTENT_TYPE_MOVIE)
        .build()

/**
 * Selector decoder universal (H.264, H.265/HEVC, VP9, AV1, dll.):
 * - forceSoftwareOnly = false: prioritaskan decoder HARDWARE tanpa membatasi FPS media_codecs.xml vendor.
 * - forceSoftwareOnly = true : fallback penuh ke decoder CPU/software.
 */
@OptIn(UnstableApi::class)
private fun createFlexibleCodecSelector(forceSoftwareOnly: Boolean): MediaCodecSelector =
    MediaCodecSelector { mimeType, requiresSecureDecoder, requiresTunnelingDecoder ->
        val all = MediaCodecUtil.getDecoderInfos(mimeType, requiresSecureDecoder, requiresTunnelingDecoder)
        if (!MimeTypes.isVideo(mimeType)) {
            return@MediaCodecSelector all
        }
        val software = all.filter { it.softwareOnly }
        val hardware = all.filter { it.hardwareAccelerated && !it.softwareOnly }
        if (forceSoftwareOnly) {
            if (software.isNotEmpty()) software else all
        } else {
            (hardware + software).ifEmpty { all }
        }
    }

@OptIn(UnstableApi::class)
private fun buildPreviewPlayer(
    context: Context,
    file: File,
    useSpeakerProfile: Boolean,
    forceSoftwareVideo: Boolean = false,
    startPositionMs: Long = 0L,
    autoPlay: Boolean = false,
): ExoPlayer {
    val renderersFactory = object : DefaultRenderersFactory(context) {
        override fun buildAudioSink(
            context: Context,
            enableFloatOutput: Boolean,
            enableAudioTrackPlaybackParams: Boolean,
        ): AudioSink =
            DefaultAudioSink.Builder(context)
                // Matikan passthrough AC3/EAC3 & paksa ke jalur PCM 16-bit aman
                .setAudioCapabilities(AudioCapabilities.DEFAULT_AUDIO_CAPABILITIES)
                .setEnableFloatOutput(false)
                .setEnableAudioTrackPlaybackParams(enableAudioTrackPlaybackParams)
                .setAudioProcessors(arrayOf(To16BitPcmAudioProcessor()))
                .build()
    }
        .setMediaCodecSelector(createFlexibleCodecSelector(forceSoftwareVideo))
        // PREFER agar media3-decoder-ffmpeg otomatis dipakai untuk audio (AC3, EAC3, FLAC, ALAC, PCM 24/32-bit, dll.)
        .setExtensionRendererMode(DefaultRenderersFactory.EXTENSION_RENDERER_MODE_PREFER)
        .setEnableDecoderFallback(true)

    return ExoPlayer.Builder(context, renderersFactory)
        .setAudioAttributes(buildPreviewAudioAttributes(useSpeakerProfile), true)
        .build()
        .apply {
            setMediaItem(MediaItem.fromUri(Uri.fromFile(file)))
            repeatMode = Player.REPEAT_MODE_ONE
            if (startPositionMs > 0L) seekTo(startPositionMs)
            playWhenReady = autoPlay
            prepare()
        }
}

@Composable
fun rememberVideoPreviewState(
    result: PreviewResult,
    isFromDraft: Boolean = false,
    onClearInput: () -> Unit = {},
    onDraftSaved: () -> Unit = {},
    onShareDraft: () -> Unit = {},
    enableAudioBooster: Boolean = true,
    onClose: () -> Unit,
): VideoPreviewState {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current
    val initialSpeakerRoute = remember(result.tempFile.absolutePath, enableAudioBooster) {
        enableAudioBooster && PreviewAudioBooster.isBuiltInSpeaker(context)
    }
    val initialPlayer = remember(result.tempFile.absolutePath) {
        buildPreviewPlayer(
            context = context,
            file = result.tempFile,
            useSpeakerProfile = initialSpeakerRoute,
            forceSoftwareVideo = false,
            autoPlay = false,
        )
    }
    val booster = remember(result.tempFile.absolutePath, enableAudioBooster) {
        if (enableAudioBooster) PreviewAudioBooster(context) else null
    }
    val state = remember(result.tempFile.absolutePath, isFromDraft, booster) {
        VideoPreviewState(
            context = context,
            haptic = haptic,
            scope = scope,
            result = result,
            initialPlayer = initialPlayer,
            isFromDraft = isFromDraft,
            audioBooster = booster,
            onClearInput = onClearInput,
            onDraftSaved = onDraftSaved,
            onShareDraft = onShareDraft,
            onClose = onClose,
        )
    }

    val activePlayer = state.player

    DisposableEffect(activePlayer, lifecycleOwner, booster) {
        var isLifecycleActive = lifecycleOwner.lifecycle.currentState.isAtLeast(Lifecycle.State.STARTED)
        var currentSpeakerRoute = initialSpeakerRoute

        val syncAudioRoute: (Boolean) -> Unit = { useSpeakerProfile ->
            if (enableAudioBooster && !state.isClosingNow && useSpeakerProfile != currentSpeakerRoute) {
                currentSpeakerRoute = useSpeakerProfile
                try {
                    activePlayer.setAudioAttributes(buildPreviewAudioAttributes(useSpeakerProfile), true)
                } catch (_: Throwable) { }
            }
        }

        val listener = object : Player.Listener {
            override fun onAudioSessionIdChanged(audioSessionId: Int) {
                if (isLifecycleActive && !state.isClosingNow && activePlayer.isPlaying) {
                    booster?.attach(audioSessionId, syncAudioRoute)
                }
            }

            override fun onIsPlayingChanged(playing: Boolean) {
                state.isPlaying = playing
                if (playing && isLifecycleActive && !state.isClosingNow) {
                    booster?.attach(activePlayer.audioSessionId, syncAudioRoute)
                } else if (!playing) {
                    booster?.release()
                }
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                val dur = activePlayer.duration
                if (dur > 0L) state.durationMs = dur
            }

            override fun onTracksChanged(tracks: Tracks) {
                for (group in tracks.groups) {
                    if (!group.isSelected) continue
                    for (i in 0 until group.length) {
                        if (!group.isTrackSelected(i)) continue
                        val fmt = group.getTrackFormat(i)
                        if (group.type == C.TRACK_TYPE_VIDEO && state.detectedVideoCodec.isBlank()) {
                            state.detectedVideoCodec = formatCodecShortLabel(fmt.sampleMimeType, isAudio = false)
                        } else if (group.type == C.TRACK_TYPE_AUDIO && state.detectedAudioCodec.isBlank()) {
                            state.detectedAudioCodec = formatCodecShortLabel(fmt.sampleMimeType, isAudio = true)
                        }
                    }
                }
            }

            override fun onVideoSizeChanged(videoSize: VideoSize) {
                if (videoSize.width > 0 && videoSize.height > 0) {
                    val ratio = (videoSize.width * videoSize.pixelWidthHeightRatio) / videoSize.height.toFloat()
                    if (ratio.isFinite() && ratio > 0f) state.videoAspectRatio = ratio
                }
            }

            override fun onPlayerError(error: PlaybackException) {
                // Hardware menolak (resolusi 2K/dll. di semua codec): otomatis pindah ke CPU/software
                if (!state.usingSoftwareFallback && !state.isAudio && !state.isClosingNow) {
                    val resumePos = activePlayer.currentPosition.coerceAtLeast(0L)
                    val shouldResume = activePlayer.playWhenReady
                    state.usingSoftwareFallback = true
                    state.positionMs = resumePos
                    state.player = buildPreviewPlayer(
                        context = context,
                        file = result.tempFile,
                        useSpeakerProfile = currentSpeakerRoute,
                        forceSoftwareVideo = true,
                        startPositionMs = resumePos,
                        autoPlay = shouldResume,
                    )
                    return
                }
                Toast.makeText(context, context.getString(R.string.preview_toast_player_error), Toast.LENGTH_LONG).show()
            }
        }

        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> {
                    isLifecycleActive = true
                    if (!state.isClosingNow && activePlayer.isPlaying) {
                        booster?.attach(activePlayer.audioSessionId, syncAudioRoute)
                    }
                }
                Lifecycle.Event.ON_PAUSE -> {
                    isLifecycleActive = false
                    if (activePlayer.isPlaying) activePlayer.pause()
                    booster?.release()
                }
                else -> Unit
            }
        }

        activePlayer.addListener(listener)
        lifecycleOwner.lifecycle.addObserver(observer)
        if (isLifecycleActive && !state.isClosingNow && activePlayer.isPlaying) {
            booster?.attach(activePlayer.audioSessionId, syncAudioRoute)
        }

        onDispose {
            isLifecycleActive = false
            booster?.release()
            lifecycleOwner.lifecycle.removeObserver(observer)
            activePlayer.removeListener(listener)
            activePlayer.stop()
            activePlayer.clearMediaItems()
            activePlayer.release()
        }
    }

    LaunchedEffect(activePlayer, state.isPlaying, state.isSeeking) {
        while (state.isPlaying && !state.isSeeking) {
            state.positionMs = activePlayer.currentPosition.coerceAtLeast(0L)
            val dur = activePlayer.duration
            if (dur > 0L) state.durationMs = dur
            delay(50L)
        }
    }

    return state
}

/**
 * Downconvert PCM 24-bit, 32-bit integer, dan 32-bit float menjadi 16-bit PCM
 * khusus untuk jalur playback preview agar aman di semua driver AudioTrack dan
 * kompatibel penuh dengan PreviewAudioBooster (DynamicsProcessing / LoudnessEnhancer).
 * File hasil kompresi asli tidak diubah sama sekali.
 */
@OptIn(UnstableApi::class)
private class To16BitPcmAudioProcessor : BaseAudioProcessor() {
    override fun onConfigure(inputAudioFormat: AudioProcessor.AudioFormat): AudioProcessor.AudioFormat {
        return when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_16BIT -> AudioProcessor.AudioFormat.NOT_SET
            C.ENCODING_PCM_24BIT,
            C.ENCODING_PCM_32BIT,
            C.ENCODING_PCM_FLOAT -> AudioProcessor.AudioFormat(
                inputAudioFormat.sampleRate,
                inputAudioFormat.channelCount,
                C.ENCODING_PCM_16BIT,
            )
            else -> AudioProcessor.AudioFormat.NOT_SET
        }
    }

    override fun queueInput(inputBuffer: ByteBuffer) {
        val pos = inputBuffer.position()
        val limit = inputBuffer.limit()
        val size = limit - pos
        val outSize = when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_24BIT -> (size / 3) * 2
            C.ENCODING_PCM_32BIT, C.ENCODING_PCM_FLOAT -> (size / 4) * 2
            else -> 0
        }
        val out = replaceOutputBuffer(outSize)
        when (inputAudioFormat.encoding) {
            C.ENCODING_PCM_24BIT -> {
                var i = pos
                while (i + 2 < limit) {
                    out.put(inputBuffer.get(i + 1))
                    out.put(inputBuffer.get(i + 2))
                    i += 3
                }
            }
            C.ENCODING_PCM_32BIT -> {
                var i = pos
                while (i + 3 < limit) {
                    out.put(inputBuffer.get(i + 2))
                    out.put(inputBuffer.get(i + 3))
                    i += 4
                }
            }
            C.ENCODING_PCM_FLOAT -> {
                var i = pos
                while (i + 3 < limit) {
                    val sample = (inputBuffer.getFloat(i).coerceIn(-1f, 1f) * 32767f).toInt().toShort()
                    out.putShort(sample)
                    i += 4
                }
            }
        }
        inputBuffer.position(limit)
        out.flip()
    }
}
