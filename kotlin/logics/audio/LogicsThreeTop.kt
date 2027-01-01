package com.scott.aeroshi.logics

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.tween
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.*
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import com.scott.aeroshi.R
import com.scott.aeroshi.ui.*
import com.scott.aeroshi.presets.*
import kotlinx.coroutines.*
import java.io.File

enum class AudioInputSourceKind { VIDEO, AUDIO }

data class PickedAudioInput(
    val sourceKind: AudioInputSourceKind,
    val displayName: String,
    val localPath: String,
    val probe: MediaProbe,
    val metaLine: String,
    val pfd: android.os.ParcelFileDescriptor? = null,
)

enum class AudioPresetIconKey {
    SIGNATURE, ENHANCED, SLOWED, FLOW, CLEAR, DJ, BALANCED, BASS, VOCAL, BRIGHT, NORMALIZE
}

data class AudioPresetTemplate(
    val id: String,
    val profile: AudioTuneProfile,
    val title: String,
    val subtitle: String,
    val speedLabel: String,
    val speedBars: Int,
    val badgeText: String,
    val iconKey: AudioPresetIconKey,
)

val AEROSHI_AUDIO_PRESETS: List<AudioPresetTemplate> = listOf(
    AudioPresetTemplate("signature", AudioTuneProfile.SIGNATURE, "Signature", "Warm punch & crisp studio air", "Fast", 3, "DSP", AudioPresetIconKey.SIGNATURE),
    AudioPresetTemplate("enhanced", AudioTuneProfile.ENHANCED, "Enhanced", "Cleaner highs & fuller depth", "Fast", 3, "EQ+", AudioPresetIconKey.ENHANCED),
    AudioPresetTemplate("slowed", AudioTuneProfile.SLOWED, "Slowed", "Laid-back tempo with subtle space", "Mid", 2, "0.85x", AudioPresetIconKey.SLOWED),
    AudioPresetTemplate("flow", AudioTuneProfile.FLOW, "Flow", "Smooth dynamic leveling for chill", "Fast", 3, "DYN", AudioPresetIconKey.FLOW),
    AudioPresetTemplate("clear", AudioTuneProfile.CLEAR, "Clear", "Removes mud & boosts clarity", "Fast", 3, "CLN", AudioPresetIconKey.CLEAR),
    AudioPresetTemplate("dj", AudioTuneProfile.DJ, "DJ Club", "Tight sub-bass & loud energy", "Mid", 2, "CLUB", AudioPresetIconKey.DJ),
    AudioPresetTemplate("balanced", AudioTuneProfile.BALANCED, "Balanced", "Natural flat-ish tuning", "Fast", 3, "FLAT", AudioPresetIconKey.BALANCED),
    AudioPresetTemplate("bass", AudioTuneProfile.BASS, "Bass Boost", "Deep low-end punch without clip", "Fast", 3, "LOW+", AudioPresetIconKey.BASS),
    AudioPresetTemplate("vocal", AudioTuneProfile.VOCAL, "Vocal", "Forward voice for podcast & talk", "Fast", 3, "VOX", AudioPresetIconKey.VOCAL),
    AudioPresetTemplate("bright", AudioTuneProfile.BRIGHT, "Bright", "Open sparkle & airy presence", "Fast", 3, "AIR", AudioPresetIconKey.BRIGHT),
    AudioPresetTemplate("normalize", AudioTuneProfile.NORMALIZE, "Normalize", "Consistent LUFS loudness", "Mid", 2, "LUFS", AudioPresetIconKey.NORMALIZE),
)

@Stable
class ThreeTopState(
    private val context: Context,
    private val haptic: HapticFeedback,
    private val scope: CoroutineScope,
    val presets: List<AudioPresetTemplate>,
    val pagerState: PagerState,
) {
    val presetCount: Int get() = presets.size
    val activePresetIndex: Int get() = wrapCarouselIndex(pagerState.currentPage, presetCount)
    val activePreset: AudioPresetTemplate get() = presets[activePresetIndex]

    var pickedInput by mutableStateOf<PickedAudioInput?>(null); private set
    var isProbing by mutableStateOf(false); private set
    var presetsEnabled by mutableStateOf(false); private set
    var isCompressing by mutableStateOf(false); private set
    var progressEvent by mutableStateOf<ProgressEvent?>(null); private set
    var previewResult by mutableStateOf<PreviewResult?>(null); private set
    fun dismissPreview() { previewResult = null }

    var activePickerMode by mutableStateOf<MediaPickerMode?>(null); private set
    fun openPickerSheet(mode: MediaPickerMode) { activePickerMode = mode }
    fun dismissPickerSheet() { activePickerMode = null }

    private var activeJob: Job? = null
    private var clearInputJob: Job? = null
    private var launchVideoPicker: (() -> Unit)? = null
    private var launchAudioPicker: (() -> Unit)? = null

    private var presetConfigProvider: (() -> Pair<PresetConfig, String>)? = null
    private var compressSublabelProvider: (() -> String)? = null
    private var validateProvider: (() -> String?)? = null

    val hasInput: Boolean get() = pickedInput != null
    val liveCompressSublabel: String get() = compressSublabelProvider?.invoke() ?: "— · —"

    internal fun attachGeneralProviders(
        cfg: () -> Pair<PresetConfig, String>,
        sublabel: () -> String,
        validate: () -> String?,
    ) {
        presetConfigProvider = cfg
        compressSublabelProvider = sublabel
        validateProvider = validate
    }

    internal fun attachPickers(videoLauncher: () -> Unit, audioLauncher: () -> Unit) {
        launchVideoPicker = videoLauncher
        launchAudioPicker = audioLauncher
    }

    fun openVideoInputPicker() { if (!isCompressing && !isProbing) launchVideoPicker?.invoke() }
    fun openAudioInputPicker() { if (!isCompressing && !isProbing) launchAudioPicker?.invoke() }

    fun clearPickedInput(silent: Boolean = false) {
        if (isCompressing || isProbing) return
        val prev = pickedInput
        val had = prev != null
        pickedInput = null
        try { prev?.pfd?.close() } catch (_: Throwable) {}
        if (had && !silent) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        clearInputJob?.cancel()
        val app = context.applicationContext
        clearInputJob = scope.launch(Dispatchers.IO) {
            AeroshiMediaHelper.clearInputVideoCache(app)
        }
    }

    internal fun handleUriPicked(uri: Uri?, kind: AudioInputSourceKind) {
        if (uri == null) return
        isProbing = true
        scope.launch {
            clearInputJob?.join()
            val prev = pickedInput
            try { prev?.pfd?.close() } catch (_: Throwable) {}

            val res = withContext(Dispatchers.IO) {
                if (kind == AudioInputSourceKind.VIDEO) {
                    AeroshiMediaHelper.importAndProbeVideo(context, uri).map { v ->
                        val meta = buildString {
                            v.probe.audioCodec?.takeIf { it.isNotBlank() }?.let { append(it.uppercase()).append(" · ") }
                            if (v.probe.durationMs > 0L) append(formatDurationMs(v.probe.durationMs)).append(" · ")
                            append(formatFileSize(v.probe.sizeBytes))
                        }
                        PickedAudioInput(
                            sourceKind = AudioInputSourceKind.VIDEO,
                            displayName = v.displayName,
                            localPath = v.localPath,
                            probe = v.probe,
                            metaLine = meta,
                            pfd = v.pfd,
                        )
                    }
                } else {
                    importAudioInput(context, uri)
                }
            }
            isProbing = false
            res.onSuccess {
                pickedInput = it
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }.onFailure {
                Toast.makeText(
                    context,
                    it.message ?: context.getString(R.string.toast_video_read_failed),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    private fun importAudioInput(ctx: Context, uri: Uri): Result<PickedAudioInput> = runCatching {
        val resolver = ctx.contentResolver
        var displayName = "audio_input"
        resolver.query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) {
                val idx = c.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                if (idx >= 0 && !c.isNull(idx)) displayName = c.getString(idx)
            }
        }
        val ext = displayName.substringAfterLast('.', "m4a").lowercase()
        val cacheDir = File(ctx.cacheDir, "input_media").apply { mkdirs() }
        val localFile = File(cacheDir, "audio_src_${System.currentTimeMillis()}.$ext")
        (resolver.openInputStream(uri) ?: error("Unable to open audio file.")).use { input ->
            localFile.outputStream().use { output -> input.copyTo(output) }
        }
        val ffmpegPath = ctx.applicationInfo.nativeLibraryDir?.let { File(it, "libffmpeg.so").absolutePath }.orEmpty()
        val probe = when (val p = AeroshiRunner.probeVideo(ffmpegPath, localFile.absolutePath)) {
            is AeroshiResult.Ok -> p.value
            is AeroshiResult.Err -> MediaProbe(0L, 0, 0, 0.0, "unknown", null, null, localFile.length(), false)
        }
        val meta = buildString {
            probe.audioCodec?.takeIf { it.isNotBlank() }?.let { append(it.uppercase()).append(" · ") }
            if (probe.durationMs > 0L) append(formatDurationMs(probe.durationMs)).append(" · ")
            append(formatFileSize(localFile.length()))
        }
        PickedAudioInput(
            sourceKind = AudioInputSourceKind.AUDIO,
            displayName = displayName,
            localPath = localFile.absolutePath,
            probe = probe,
            metaLine = meta,
        )
    }

    // Mekanisme toggle & carousel identik dengan OneTopState
    fun onPresetsToggle(enabled: Boolean) {
        presetsEnabled = enabled
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun onSelectPage(targetPage: Int) {
        if (!presetsEnabled) {
            presetsEnabled = true
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        if (targetPage != pagerState.currentPage) animatePage(targetPage)
    }

    fun onDotClick(dotIndex: Int) {
        val cur = wrapCarouselIndex(pagerState.currentPage, presetCount)
        var d = dotIndex - cur
        if (d > presetCount / 2) d -= presetCount
        if (d < -presetCount / 2) d += presetCount
        animatePage(pagerState.currentPage + d)
    }

    private fun animatePage(page: Int) {
        scope.launch {
            pagerState.animateScrollToPage(
                page,
                animationSpec = tween(AEROSHI_SNAP_DURATION_MS, easing = AEROSHI_SNAP_EASING),
            )
        }
    }

    fun onCompressClick() {
        val input = pickedInput ?: run { openAudioInputPicker(); return }
        if (isCompressing) {
            AeroshiRunner.cancel()
            activeJob?.cancel()
            isCompressing = false
            progressEvent = null
            Toast.makeText(context, context.getString(R.string.toast_compress_canceled), Toast.LENGTH_SHORT).show()
            return
        }
        validateProvider?.invoke()?.let {
            Toast.makeText(context, it, Toast.LENGTH_LONG).show()
            return
        }
        val (baseCfg, outExt) = presetConfigProvider?.invoke() ?: return
        val cfg = baseCfg.copy(jobMode = "audio")

        if (!AeroshiMediaHelper.isFfmpegBundled(context)) {
            Toast.makeText(context, "FFmpeg off · Ready: ${cfg.audioCodec.uppercase()} · .$outExt", Toast.LENGTH_LONG).show()
            return
        }

        val outDir = File(context.cacheDir, "output_media").apply { mkdirs() }
        val tempDir = File(context.cacheDir, "temp_work").apply { mkdirs() }
        val dateStamp = java.text.SimpleDateFormat("ddMMMyyyy", java.util.Locale.ENGLISH)
            .format(java.util.Date())
        val randId = kotlin.random.Random.nextInt(100_000, 1_000_000)
        val outFile = File(outDir, "Aeroshi_${dateStamp}_${randId}.$outExt")

        val req = JobRequest(
            inputPath = input.localPath,
            outputPath = outFile.absolutePath,
            tempDir = tempDir.absolutePath,
            durationMs = input.probe.durationMs.takeIf { it > 0L },
            preset = cfg,
        )

        isCompressing = true
        progressEvent = null
        activeJob = scope.launch {
            val app = context.applicationContext
            var ok = false
            try {
                val ffmpegPath = app.applicationInfo.nativeLibraryDir?.let { File(it, "libffmpeg.so").absolutePath }.orEmpty()
                val res = withContext(Dispatchers.IO) {
                    try {
                        AeroshiRunner.execute(ffmpegPath, req) { ev ->
                            scope.launch(Dispatchers.Main.immediate) {
                                if (isCompressing) progressEvent = ev
                            }
                        }
                    } catch (e: Throwable) {
                        AeroshiResult.Err(AeroshiError("ERR_FFMPEG_FAILED", e.message))
                    }
                }
                ok = res is AeroshiResult.Ok
                isCompressing = false
                progressEvent = null
                when (res) {
                    is AeroshiResult.Ok -> {
                        val audioMime = when (outExt.lowercase(java.util.Locale.ROOT)) {
                            "m4a" -> "audio/mp4"
                            "mp3" -> "audio/mpeg"
                            "opus" -> "audio/opus"
                            "ogg" -> "audio/ogg"
                            "flac" -> "audio/flac"
                            "wav" -> "audio/wav"
                            "ac3" -> "audio/ac3"
                            "eac3" -> "audio/eac3"
                            else -> "audio/mp4"
                        }
                        previewResult = PreviewResult(
                            tempFile = outFile,
                            outputExt = outExt,
                            mimeType = audioMime,
                            sourceSizeBytes = input.probe.sizeBytes,
                            outputSizeBytes = outFile.length(),
                            codecLabel = cfg.audioCodec.uppercase(),
                            durationMs = input.probe.durationMs,
                        )
                    }
                    is AeroshiResult.Err -> if (res.error.code != "STATUS_CANCELLED") {
                        Toast.makeText(
                            context,
                            res.error.detail ?: res.error.code.ifBlank { context.getString(R.string.toast_compress_failed) },
                            Toast.LENGTH_LONG,
                        ).show()
                    }
                }
            } finally {
                withContext(NonCancellable + Dispatchers.IO) {
                    AeroshiMediaHelper.clearTempCache(app)
                    if (!ok) {
                        try { if (outFile.exists()) outFile.delete() } catch (_: Exception) {}
                    }
                }
            }
        }
    }
}

@Composable
fun rememberThreeTopState(): ThreeTopState {
    val ctx = LocalContext.current
    val hap = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val presets = AEROSHI_AUDIO_PRESETS
    val pagerState = rememberPagerState(initialPage = presets.size * 500, pageCount = { presets.size * 1000 })
    val state = remember(ctx, hap, scope, presets, pagerState) { ThreeTopState(ctx, hap, scope, presets, pagerState) }

    val videoFallback = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        state.handleUriPicked(it, AudioInputSourceKind.VIDEO)
    }
    val audioFallback = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) {
        state.handleUriPicked(it, AudioInputSourceKind.AUDIO)
    }

    val videoPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        if (results.values.all { it }) state.openPickerSheet(MediaPickerMode.VIDEO)
        else {
            Toast.makeText(ctx, ctx.getString(R.string.picker_perm_denied), Toast.LENGTH_SHORT).show()
            videoFallback.launch(arrayOf("video/*"))
        }
    }
    val audioPermLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        if (results.values.all { it }) state.openPickerSheet(MediaPickerMode.AUDIO)
        else {
            Toast.makeText(ctx, ctx.getString(R.string.picker_perm_denied), Toast.LENGTH_SHORT).show()
            audioFallback.launch(arrayOf("audio/*"))
        }
    }

    SideEffect {
        state.attachPickers(
            videoLauncher = {
                if (AeroshiMediaPickerHelper.hasPermission(ctx, MediaPickerMode.VIDEO)) {
                    state.openPickerSheet(MediaPickerMode.VIDEO)
                } else {
                    videoPermLauncher.launch(AeroshiMediaPickerHelper.requiredPermissionsFor(MediaPickerMode.VIDEO))
                }
            },
            audioLauncher = {
                if (AeroshiMediaPickerHelper.hasPermission(ctx, MediaPickerMode.AUDIO)) {
                    state.openPickerSheet(MediaPickerMode.AUDIO)
                } else {
                    audioPermLauncher.launch(AeroshiMediaPickerHelper.requiredPermissionsFor(MediaPickerMode.AUDIO))
                }
            },
        )
    }

    state.activePickerMode?.let { mode ->
        AeroshiMediaPickerSheet(
            mode = mode,
            onSelect = { item ->
                state.dismissPickerSheet()
                state.handleUriPicked(
                    item.contentUri,
                    if (mode == MediaPickerMode.VIDEO) AudioInputSourceKind.VIDEO else AudioInputSourceKind.AUDIO,
                )
            },
            onBrowseFiles = {
                if (mode == MediaPickerMode.VIDEO) videoFallback.launch(arrayOf("video/*"))
                else audioFallback.launch(arrayOf("audio/*"))
            },
            onDismiss = { state.dismissPickerSheet() },
        )
    }

    DisposableEffect(ctx) {
        val act = generateSequence(ctx) { (it as? ContextWrapper)?.baseContext }
            .filterIsInstance<Activity>().firstOrNull()
        onDispose {
            if (act?.isFinishing == true && !act.isChangingConfigurations) {
                CoroutineScope(Dispatchers.IO).launch {
                    AeroshiMediaHelper.clearAllWorkingCaches(ctx.applicationContext)
                }
            }
        }
    }

    var first by remember { mutableStateOf(true) }
    val idx = state.activePresetIndex
    LaunchedEffect(idx) {
        if (first) first = false
        else if (state.presetsEnabled) hap.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    return state
}
