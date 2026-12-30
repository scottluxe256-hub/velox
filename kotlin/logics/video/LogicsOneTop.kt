package com.scott.aeroshi.logics

import android.app.Activity
import android.content.*
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.pager.*
import androidx.compose.runtime.*
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.*
import com.scott.aeroshi.R
import com.scott.aeroshi.ui.*
import kotlinx.coroutines.*
import java.io.File

const val AEROSHI_SNAP_DURATION_MS = 250
val AEROSHI_SNAP_EASING = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

@Stable
class OneTopState(private val context: Context, private val haptic: HapticFeedback, private val scope: CoroutineScope, val presets: List<VideoPresetTemplate>, val pagerState: PagerState) {
    val presetCount: Int get() = presets.size
    val activePresetIndex: Int get() = wrapCarouselIndex(pagerState.currentPage, presetCount)
    val activePreset: VideoPresetTemplate get() = presets[activePresetIndex]
    var pickedVideo by mutableStateOf<PickedVideo?>(null); private set
    var isProbing by mutableStateOf(false); private set
    var presetsEnabled by mutableStateOf(false); private set
    var isCompressing by mutableStateOf(false); private set
    var progressEvent by mutableStateOf<ProgressEvent?>(null); private set
    var previewResult by mutableStateOf<PreviewResult?>(null); private set
    fun dismissPreview() { previewResult = null }
    var showVideoPickerSheet by mutableStateOf(false); private set
    fun openVideoPickerSheet() { showVideoPickerSheet = true }
    fun dismissVideoPickerSheet() { showVideoPickerSheet = false }

    private var activeJob: Job? = null; private var launchVideoPicker: (() -> Unit)? = null; private var clearInputJob: Job? = null
    private var presetConfigProvider: (() -> Pair<PresetConfig, String>)? = null; private var audioSourcePathProvider: (() -> String?)? = null
    private var audioAttachedNameProvider: (() -> String?)? = null; private var compressSublabelProvider: (() -> String)? = null; private var validateProvider: (() -> String?)? = null

    val attachedAudioName: String? get() = audioAttachedNameProvider?.invoke()
    val liveCompressSublabel: String get() = compressSublabelProvider?.invoke() ?: "— · —"

    internal fun attachGeneralProviders(cfg: () -> Pair<PresetConfig, String>, audioPath: () -> String?, audioName: () -> String?, sublabel: () -> String, validate: () -> String?) {
        presetConfigProvider = cfg; audioSourcePathProvider = audioPath; audioAttachedNameProvider = audioName; compressSublabelProvider = sublabel; validateProvider = validate
    }
    internal fun attachVideoPicker(launcher: () -> Unit) { launchVideoPicker = launcher }
    fun openVideoPicker() { launchVideoPicker?.invoke() }

    fun clearPickedVideo(silent: Boolean = false) {
        if (isCompressing || isProbing) return
        val prev = pickedVideo; val had = prev != null; pickedVideo = null
        try { prev?.pfd?.close() } catch (_: Throwable) { }
        if (had && !silent) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        clearInputJob?.cancel(); val app = context.applicationContext; clearInputJob = scope.launch(Dispatchers.IO) { AeroshiMediaHelper.clearInputVideoCache(app) }
    }

    internal fun handleVideoPicked(uri: android.net.Uri?) {
        if (uri == null) return; isProbing = true
        scope.launch { clearInputJob?.join(); val res = withContext(Dispatchers.IO) { AeroshiMediaHelper.importAndProbeVideo(context, uri) }; isProbing = false; res.onSuccess { pickedVideo = it }.onFailure { Toast.makeText(context, it.message ?: context.getString(R.string.toast_video_read_failed), Toast.LENGTH_SHORT).show() } }
    }

    fun onPresetsToggle(enabled: Boolean) { presetsEnabled = enabled; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    fun onSelectPage(targetPage: Int) { if (!presetsEnabled) { presetsEnabled = true; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }; if (targetPage != pagerState.currentPage) animatePage(targetPage) }
    fun onDotClick(dotIndex: Int) { val cur = wrapCarouselIndex(pagerState.currentPage, presetCount); var d = dotIndex - cur; if (d > presetCount / 2) d -= presetCount; if (d < -presetCount / 2) d += presetCount; animatePage(pagerState.currentPage + d) }
    private fun animatePage(page: Int) { scope.launch { pagerState.animateScrollToPage(page, animationSpec = tween(AEROSHI_SNAP_DURATION_MS, easing = AEROSHI_SNAP_EASING)) } }

    fun onCompressClick() {
        val video = pickedVideo ?: run { openVideoPicker(); return }
        if (isCompressing) { AeroshiRunner.cancel(); activeJob?.cancel(); isCompressing = false; progressEvent = null; Toast.makeText(context, context.getString(R.string.toast_compress_canceled), Toast.LENGTH_SHORT).show(); return }
        validateProvider?.invoke()?.let { Toast.makeText(context, it, Toast.LENGTH_LONG).show(); return }
        val (cfg, outExt) = presetConfigProvider?.invoke() ?: return; val audioPath = audioSourcePathProvider?.invoke()
        if (!AeroshiMediaHelper.isFfmpegBundled(context)) {
            val rate = if (cfg.rateControl == "crf") " ${cfg.crf}" else " ${cfg.videoBitrateKbps}k"
            val extra = "${if (cfg.twoPass) " · 2P" else ""}${when (cfg.audioMode) { "mute" -> " · Mute"; "replace" -> " · Replace"; else -> "" }} · .$outExt"
            Toast.makeText(context, "FFmpeg off · Ready: ${formatCodecLabel(cfg.videoCodec)} · ${cfg.rateControl.uppercase()}$rate$extra", Toast.LENGTH_LONG).show(); return
        }
        val (req, outFile) = AeroshiMediaHelper.buildJobRequest(context, video, cfg, outExt, audioPath)
        isCompressing = true; progressEvent = null
        activeJob = scope.launch {
            val app = context.applicationContext; var ok = false
            try {
                val (res, usedCodec) = withContext(Dispatchers.IO) { executeWithFallback(app, req) }
                ok = res is AeroshiResult.Ok; isCompressing = false; progressEvent = null
                when (res) {
                    is AeroshiResult.Ok -> previewResult = PreviewResult(outFile, outExt, AeroshiMediaHelper.resolveVideoMimeType(outExt), video.probe.sizeBytes, outFile.length(), formatCodecLabel(usedCodec), video.probe.durationMs)
                    is AeroshiResult.Err -> if (res.error.code != "STATUS_CANCELLED") Toast.makeText(context, res.error.detail ?: res.error.code.ifBlank { context.getString(R.string.toast_compress_failed) }, Toast.LENGTH_LONG).show()
                }
} finally {
    withContext(NonCancellable + Dispatchers.IO) {
        AeroshiMediaHelper.clearTempCache(app)
        if (!ok) {
            try {
                if (outFile.exists()) outFile.delete()
            } catch (_: Exception) {}
        }
    }
}
        }
    }

    private fun executeWithFallback(appContext: Context, initial: JobRequest): Pair<AeroshiResult<String>, String> {
        val ffmpegPath = appContext.applicationInfo.nativeLibraryDir?.let { File(it, "libffmpeg.so").absolutePath }.orEmpty()
        fun runPass(r: JobRequest) = try { AeroshiRunner.execute(ffmpegPath, r) { ev -> scope.launch(Dispatchers.Main.immediate) { if (isCompressing) progressEvent = ev } } } catch (e: Throwable) { AeroshiResult.Err(AeroshiError("ERR_FFMPEG_FAILED", e.message)) }
        var req = initial; var codec = req.preset.videoCodec; var res = runPass(req)
        if (res is AeroshiResult.Err && res.error.code != "STATUS_CANCELLED" && MediaCodecEvaluator.isMediaCodecEncoder(req.preset.videoCodec) && isCompressing) {
            val sw = MediaCodecEvaluator.softwareFallbackFor(req.preset.videoCodec); codec = sw
            req = req.copy(
                hwDecoderCodec = null,
                preset = req.preset.copy(
                    videoCodec = sw,
                    pixFmt = "yuv420p",
                    encoderPreset = when (sw) { "av1" -> "5"; "vp9" -> "4"; else -> "slow" },
                    twoPass = false,
                ),
            )
            res = runPass(req)
        }
        return res to codec
    }
}

@Composable
fun rememberOneTopState(): OneTopState {
    val ctx = LocalContext.current; val hap = LocalHapticFeedback.current; val scope = rememberCoroutineScope(); val presets = AEROSHI_VIDEO_PRESETS
    val pagerState = rememberPagerState(initialPage = presets.size * 500, pageCount = { presets.size * 1000 })
    val state = remember(ctx, hap, scope, presets, pagerState) { OneTopState(ctx, hap, scope, presets, pagerState) }
    val fallbackPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { state.handleVideoPicked(it) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        if (results.values.all { it }) {
            state.openVideoPickerSheet()
        } else {
            Toast.makeText(ctx, ctx.getString(R.string.picker_perm_denied), Toast.LENGTH_SHORT).show()
            fallbackPicker.launch(arrayOf("video/*"))
        }
    }

    SideEffect {
        state.attachVideoPicker {
            if (AeroshiMediaPickerHelper.hasPermission(ctx, MediaPickerMode.VIDEO)) {
                state.openVideoPickerSheet()
            } else {
                permLauncher.launch(AeroshiMediaPickerHelper.requiredPermissionsFor(MediaPickerMode.VIDEO))
            }
        }
    }

    if (state.showVideoPickerSheet) {
        AeroshiMediaPickerSheet(
            mode = MediaPickerMode.VIDEO,
            onSelect = { item ->
                state.dismissVideoPickerSheet()
                state.handleVideoPicked(item.contentUri)
            },
            onBrowseFiles = {
                fallbackPicker.launch(arrayOf("video/*"))
            },
            onDismiss = { state.dismissVideoPickerSheet() },
        )
    }
    LaunchedEffect(Unit) { if (state.pickedVideo == null && !state.isProbing && !state.isCompressing) withContext(Dispatchers.IO) { AeroshiMediaHelper.cleanStaleCachesOnceOnStartup(ctx.applicationContext) } }
    DisposableEffect(ctx) {
        val act = generateSequence(ctx) { (it as? ContextWrapper)?.baseContext }.filterIsInstance<Activity>().firstOrNull()
        onDispose { if (act?.isFinishing == true && !act.isChangingConfigurations) CoroutineScope(Dispatchers.IO).launch { AeroshiMediaHelper.clearAllWorkingCaches(ctx.applicationContext) } }
    }
    var first by remember { mutableStateOf(true) }; val idx = state.activePresetIndex
    LaunchedEffect(idx) { if (first) first = false else if (state.presetsEnabled) hap.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
    return state
}

fun wrapCarouselIndex(page: Int, count: Int) = ((page % count) + count) % count
fun lerpFloat(start: Float, stop: Float, fraction: Float) = start + (stop - start) * fraction
