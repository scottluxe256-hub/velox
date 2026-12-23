package com.scott.aeroshi.logics

import android.content.Context
import android.net.Uri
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
import com.scott.aeroshi.ProgressEvent
import com.scott.aeroshi.R
import com.scott.aeroshi.RustBridge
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

    private var activeJob: Job? = null
    private var launchVideoPicker: (() -> Unit)? = null

    internal fun attachVideoPicker(launcher: () -> Unit) {
        launchVideoPicker = launcher
    }

    fun openVideoPicker() {
        launchVideoPicker?.invoke()
    }

    internal fun handleVideoPicked(uri: Uri?) {
        if (uri == null) return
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
            RustBridge.cancel()
            activeJob?.cancel()
            isCompressing = false
            progressEvent = null
            Toast.makeText(context, context.getString(R.string.toast_compress_canceled), Toast.LENGTH_SHORT).show()
        } else if (!AeroshiMediaHelper.isFfmpegBundled(context)) {
            val cfg = activePreset.toPresetConfig(paramsEnabledOverride = presetsEnabled)
            val toastMsg = if (presetsEnabled) {
                "FFmpeg off · Ready: ${activePreset.title} (${formatCodecLabel(cfg.videoCodec)} · CRF ${cfg.crf} · ${cfg.encoderPreset})"
            } else {
                "FFmpeg off · Preset OFF (${formatCodecLabel(cfg.videoCodec)} · CRF ${cfg.crf} · params off)"
            }
            Toast.makeText(
                context,
                toastMsg,
                Toast.LENGTH_LONG,
            ).show()
        } else {
            val (request, outputFile) = AeroshiMediaHelper.buildJobRequest(
                context = context,
                video = currentVideo,
                preset = activePreset,
                paramsEnabled = presetsEnabled,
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
                val result = withContext(Dispatchers.IO) {
                    val firstTry = runCatching {
                        RustBridge.compress(context, request) { ev ->
                            scope.launch(Dispatchers.Main.immediate) {
                                progressEvent = ev
                            }
                        }
                    }.getOrNull()

                    if (
                        firstTry?.ok != true &&
                        firstTry?.code != "STATUS_CANCELLED" &&
                        request.hwDecoderCodec != null &&
                        isCompressing
                    ) {
                        // Driver HW decoder gagal di runtime -> ulang sekali otomatis pakai CPU decoder
                        val cpuRequest = request.copy(hwDecoderCodec = null)
                        runCatching {
                            RustBridge.compress(context, cpuRequest) { ev ->
                                scope.launch(Dispatchers.Main.immediate) {
                                    progressEvent = ev
                                }
                            }
                        }.getOrNull()
                    } else {
                        firstTry
                    }
                }
                isCompressing = false
                progressEvent = null
                if (result?.ok == true) {
                    Toast.makeText(
                        context,
                        context.getString(R.string.toast_saved_fmt, outputFile.name),
                        Toast.LENGTH_LONG,
                    ).show()
                } else {
                    Toast.makeText(
                        context,
                        result?.detail ?: result?.code ?: context.getString(R.string.toast_compress_failed),
                        Toast.LENGTH_LONG,
                    ).show()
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
