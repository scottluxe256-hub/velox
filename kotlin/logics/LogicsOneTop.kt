package com.scott.aeroshi.logics

import android.content.Context
import android.net.Uri
import android.app.Activity
import android.content.ContextWrapper
import androidx.compose.runtime.DisposableEffect
import kotlinx.coroutines.NonCancellable
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.CubicBezierEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.pager.PagerState
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import com.scott.aeroshi.R
import com.scott.aeroshi.ui.AEROSHI_VIDEO_PRESETS
import com.scott.aeroshi.ui.AeroshiMediaHelper
import com.scott.aeroshi.ui.PickedVideo
import com.scott.aeroshi.ui.VideoPresetTemplate
import com.scott.aeroshi.ui.formatCodecLabel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

const val AEROSHI_SNAP_DURATION_MS = 250
val AEROSHI_SNAP_EASING = CubicBezierEasing(0.22f, 1f, 0.36f, 1f)

@Stable
class OneTopState(
    private val context: Context,
    private val haptic: HapticFeedback,
    private val scope: CoroutineScope,
    val presets: List<VideoPresetTemplate>,
    val pagerState: PagerState,
) {
    val presetCount: Int
        get() = presets.size

    val activePresetIndex: Int
        get() = wrapCarouselIndex(pagerState.currentPage, presetCount)

    val activePreset: VideoPresetTemplate
        get() = presets[activePresetIndex]

    var pickedVideo by mutableStateOf<PickedVideo?>(null)
        private set

    var isProbing by mutableStateOf(false)
        private set

    var presetsEnabled by mutableStateOf(false)
        private set

    var isCompressing by mutableStateOf(false)
        private set

    var progressEvent by mutableStateOf<ProgressEvent?>(null)
        private set

    var previewResult by mutableStateOf<PreviewResult?>(null)
        private set

    fun dismissPreview() {
        previewResult = null
    }
  
    private var activeJob: Job? = null
    private var launchVideoPicker: (() -> Unit)? = null
    private var clearInputJob: Job? = null
    private var presetConfigProvider: (() -> Pair<PresetConfig, String>)? = null
    private var audioSourcePathProvider: (() -> String?)? = null
    private var audioAttachedNameProvider: (() -> String?)? = null
    private var compressSublabelProvider: (() -> String)? = null
    private var validateProvider: (() -> String?)? = null

    val attachedAudioName: String?
        get() = audioAttachedNameProvider?.invoke()

    val liveCompressSublabel: String
        get() = compressSublabelProvider?.invoke() ?: "— · —"
  
    internal fun attachGeneralProviders(
        presetConfigProvider: () -> Pair<PresetConfig, String>,
        audioSourcePathProvider: () -> String?,
        audioAttachedNameProvider: () -> String?,
        compressSublabelProvider: () -> String,
        validateProvider: () -> String?,
    ) {
        this.presetConfigProvider = presetConfigProvider
        this.audioSourcePathProvider = audioSourcePathProvider
        this.audioAttachedNameProvider = audioAttachedNameProvider
        this.compressSublabelProvider = compressSublabelProvider
        this.validateProvider = validateProvider
    }

    internal fun attachVideoPicker(launcher: () -> Unit) {
        launchVideoPicker = launcher
    }

    fun openVideoPicker() {
        launchVideoPicker?.invoke()
    }

    fun clearPickedVideo(silent: Boolean = false) {
        if (isCompressing || isProbing) return
        val hadVideo = pickedVideo != null
        pickedVideo = null
        if (hadVideo && !silent) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        clearInputJob?.cancel()
        val appContext = context.applicationContext
        clearInputJob = scope.launch(Dispatchers.IO) {
            AeroshiMediaHelper.clearInputVideoCache(appContext)
        }
    }

    internal fun handleVideoPicked(uri: Uri?) {
        if (uri == null) return
        isProbing = true
        scope.launch {
            clearInputJob?.join()
            val result = withContext(Dispatchers.IO) {
                AeroshiMediaHelper.importAndProbeVideo(context, uri)
            }
            isProbing = false
            result.onSuccess { video ->
                pickedVideo = video
            }.onFailure { err ->
                Toast.makeText(
                    context,
                    err.message ?: context.getString(R.string.toast_video_read_failed),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    fun onPresetsToggle(enabled: Boolean) {
        presetsEnabled = enabled
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun onSelectPage(targetPage: Int) {
        if (!presetsEnabled) {
            presetsEnabled = true
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        if (targetPage != pagerState.currentPage) {
            scope.launch {
                pagerState.animateScrollToPage(
                    page = targetPage,
                    animationSpec = tween(
                        durationMillis = AEROSHI_SNAP_DURATION_MS,
                        easing = AEROSHI_SNAP_EASING,
                    ),
                )
            }
        }
    }

    fun onDotClick(dotIndex: Int) {
        val curMod = wrapCarouselIndex(pagerState.currentPage, presetCount)
        var delta = dotIndex - curMod
        if (delta > presetCount / 2) delta -= presetCount
        if (delta < -presetCount / 2) delta += presetCount
        scope.launch {
            pagerState.animateScrollToPage(
                page = pagerState.currentPage + delta,
                animationSpec = tween(
                    durationMillis = AEROSHI_SNAP_DURATION_MS,
                    easing = AEROSHI_SNAP_EASING,
                ),
            )
        }
    }

    fun onCompressClick() {
        val currentVideo = pickedVideo
        if (currentVideo == null) {
            openVideoPicker()
        } else if (isCompressing) {
            AeroshiRunner.cancel()
            activeJob?.cancel()
            isCompressing = false
            progressEvent = null
            Toast.makeText(context, context.getString(R.string.toast_compress_canceled), Toast.LENGTH_SHORT).show()
        } else if (!AeroshiMediaHelper.isFfmpegBundled(context)) {
            val validationError = validateProvider?.invoke()
            if (validationError != null) {
                Toast.makeText(context, validationError, Toast.LENGTH_LONG).show()
                return
            }
            val (cfg, outExt) = presetConfigProvider?.invoke() ?: return
            val audioPath = audioSourcePathProvider?.invoke()

            val detailSummary = buildString {
                append(formatCodecLabel(cfg.videoCodec))
                append(" · ")
                append(cfg.rateControl.uppercase())
                if (cfg.rateControl == "crf") append(" ${cfg.crf}") else append(" ${cfg.videoBitrateKbps}k")
                if (cfg.twoPass) append(" · 2P")
                if (cfg.audioMode == "mute") append(" · Mute")
                else if (cfg.audioMode == "replace") append(" · Replace")
                append(" · .").append(outExt)
            }
            Toast.makeText(
                context,
                "FFmpeg off · Ready: $detailSummary",
                Toast.LENGTH_LONG,
            ).show()
        } else {
            val validationError = validateProvider?.invoke()
            if (validationError != null) {
                Toast.makeText(context, validationError, Toast.LENGTH_LONG).show()
                return
            }
            val (cfg, outExt) = presetConfigProvider?.invoke() ?: return
            val audioPath = audioSourcePathProvider?.invoke()

            val (request, outputFile) = AeroshiMediaHelper.buildJobRequest(
                context = context,
                video = currentVideo,
                presetConfig = cfg,
                outputExt = outExt,
                audioSourcePath = audioPath,
            )
            isCompressing = true
            progressEvent = null
            activeJob = scope.launch {
                val appContext = context.applicationContext
                var completedOk = false
                try {
                    val (result, usedCodec) = withContext(Dispatchers.IO) {
                        val ffmpegPath = appContext.applicationInfo.nativeLibraryDir
                            ?.let { File(it, "libffmpeg.so").absolutePath }
                            .orEmpty()

                        fun runPass(req: JobRequest): AeroshiResult<String> = try {
                            AeroshiRunner.execute(ffmpegPath, req) { ev ->
                                scope.launch(Dispatchers.Main.immediate) {
                                    if (isCompressing) progressEvent = ev
                                }
                            }
                        } catch (e: Throwable) {
                            AeroshiResult.Err(AeroshiError("ERR_FFMPEG_FAILED", e.message))
                        }

                        var activeReq = request
                        var finalCodec = activeReq.preset.videoCodec
                        var res = runPass(activeReq)

                        if (
                            res is AeroshiResult.Err &&
                            res.error.code != "STATUS_CANCELLED" &&
                            activeReq.hwDecoderCodec != null &&
                            isCompressing
                        ) {
                            activeReq = activeReq.copy(hwDecoderCodec = null)
                            res = runPass(activeReq)
                        }

                        if (
                            res is AeroshiResult.Err &&
                            res.error.code != "STATUS_CANCELLED" &&
                            MediaCodecEvaluator.isMediaCodecEncoder(activeReq.preset.videoCodec) &&
                            isCompressing
                        ) {
                            val swCodec = MediaCodecEvaluator.softwareFallbackFor(activeReq.preset.videoCodec)
                            finalCodec = swCodec
                            val swPreset = activeReq.preset.copy(
                                videoCodec = swCodec,
                                pixFmt = "yuv420p",
                                encoderPreset = if (swCodec == "av1") "5" else if (swCodec == "vp9") "4" else "slow",
                                twoPass = false,
                            )
                            activeReq = activeReq.copy(preset = swPreset)
                            res = runPass(activeReq)
                        }

                        res to finalCodec
                    }
                    completedOk = result is AeroshiResult.Ok
                    isCompressing = false
                    progressEvent = null
                    when (result) {
                        is AeroshiResult.Ok -> {
                            previewResult = PreviewResult(
                                tempFile = outputFile, outputExt = outExt,
                                mimeType = AeroshiMediaHelper.resolveVideoMimeType(outExt),
                                sourceSizeBytes = currentVideo.probe.sizeBytes,
                                outputSizeBytes = outputFile.length(),
                                codecLabel = formatCodecLabel(usedCodec),
                                durationMs = currentVideo.probe.durationMs,
                            )
                        }
                        is AeroshiResult.Err -> {
                            if (result.error.code != "STATUS_CANCELLED") {
                                Toast.makeText(
                                    context,
                                    result.error.detail ?: result.error.code.ifBlank {
                                        context.getString(R.string.toast_compress_failed)
                                    },
                                    Toast.LENGTH_LONG,
                                ).show()
                            }
                        }
                    }
                } finally {
                    withContext(NonCancellable + Dispatchers.IO) {
                        AeroshiMediaHelper.clearTempCache(appContext)
                        if (!completedOk) try { if (outputFile.exists()) outputFile.delete() } catch (_: Throwable) { }
                    }
                }
            }
        }
    }
}
  
@Composable
fun rememberOneTopState(): OneTopState {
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

    val state = remember(context, haptic, scope, presets, pagerState) {
        OneTopState(
            context = context,
            haptic = haptic,
            scope = scope,
            presets = presets,
            pagerState = pagerState,
        )
    }

    val videoPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        state.handleVideoPicked(uri)
    }

    SideEffect {
        state.attachVideoPicker { videoPicker.launch(arrayOf("video/*")) }
    }

    LaunchedEffect(Unit) {
        if (state.pickedVideo == null && !state.isProbing && !state.isCompressing) {
            withContext(Dispatchers.IO) {
                AeroshiMediaHelper.cleanStaleCachesOnceOnStartup(context.applicationContext)
            }
        }
    }

    DisposableEffect(context) {
        val activity = generateSequence(context) { (it as? ContextWrapper)?.baseContext }
            .filterIsInstance<Activity>().firstOrNull()
        onDispose {
            if (activity?.isFinishing == true && !activity.isChangingConfigurations) {
                val appContext = context.applicationContext
                CoroutineScope(Dispatchers.IO).launch {
                    AeroshiMediaHelper.clearAllWorkingCaches(appContext)
                }
            }
        }
    }

    val activePresetIndex = state.activePresetIndex
    var isFirstSettle by remember { mutableStateOf(true) }
    LaunchedEffect(activePresetIndex) {
        if (isFirstSettle) {
            isFirstSettle = false
            return@LaunchedEffect
        }
        if (state.presetsEnabled) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
    }

    return state
}

fun wrapCarouselIndex(page: Int, count: Int): Int = ((page % count) + count) % count

fun lerpFloat(start: Float, stop: Float, fraction: Float): Float =
    start + (stop - start) * fraction
