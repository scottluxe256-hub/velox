package com.scott.aeroshi.logics

import android.content.Context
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
import kotlinx.coroutines.*
import java.io.File

@Stable
class TwoTopState(
    private val context: Context,
    private val haptic: HapticFeedback,
    private val scope: CoroutineScope,
    val presets: List<PhotoPresetTemplate>,
    val pagerState: PagerState,
) {
    val presetCount: Int get() = presets.size
    val activePresetIndex: Int get() = wrapCarouselIndex(pagerState.currentPage, presetCount)
    val activePreset: PhotoPresetTemplate get() = presets[activePresetIndex]

    var pickedPhoto by mutableStateOf<PickedPhoto?>(null); private set
    var isProbing by mutableStateOf(false); private set
    var presetsEnabled by mutableStateOf(false); private set
    var isCompressing by mutableStateOf(false); private set
    var progressEvent by mutableStateOf<ProgressEvent?>(null); private set
    var showPhotoPickerSheet by mutableStateOf(false); private set

    fun openPhotoPickerSheet() { showPhotoPickerSheet = true }
    fun dismissPhotoPickerSheet() { showPhotoPickerSheet = false }

    var previewResult by mutableStateOf<PreviewResult?>(null); private set
    fun dismissPreview() {
        val old = previewResult
        previewResult = null
        scope.launch(Dispatchers.IO) {
            try { old?.tempFile?.delete() } catch (_: Throwable) {}
        }
    }

    private var activeJob: Job? = null
    private var launchPhotoPicker: (() -> Unit)? = null
    private var clearInputJob: Job? = null
    private var presetConfigProvider: (() -> Pair<PresetConfig, String>)? = null
    private var compressSublabelProvider: (() -> String)? = null
    private var validateProvider: (() -> String?)? = null
    private var onCompleteCallback: ((File, String, PickedPhoto) -> Unit)? = null

    val liveCompressSublabel: String get() = compressSublabelProvider?.invoke() ?: "— · —"

    internal fun attachGeneralProviders(
        cfg: () -> Pair<PresetConfig, String>,
        sublabel: () -> String,
        validate: () -> String?,
        onComplete: ((File, String, PickedPhoto) -> Unit)? = null,
    ) {
        presetConfigProvider = cfg
        compressSublabelProvider = sublabel
        validateProvider = validate
        onCompleteCallback = onComplete
    }

    internal fun attachPhotoPicker(launcher: () -> Unit) { launchPhotoPicker = launcher }
    fun openPhotoPicker() { launchPhotoPicker?.invoke() }

    fun clearPickedPhoto(silent: Boolean = false) {
        if (isCompressing || isProbing) return
        val had = pickedPhoto != null
        pickedPhoto = null
        if (had && !silent) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        clearInputJob?.cancel()
        val app = context.applicationContext
        clearInputJob = scope.launch(Dispatchers.IO) { AeroshiMediaHelper.clearInputPhotoCache(app) }
    }

    internal fun handlePhotoPicked(uri: android.net.Uri?) {
        if (uri == null) return
        isProbing = true
        scope.launch {
            clearInputJob?.join()
            val res = withContext(Dispatchers.IO) { AeroshiMediaHelper.importAndProbePhoto(context, uri) }
            isProbing = false
            res.onSuccess { pickedPhoto = it }
                .onFailure { Toast.makeText(context, it.message ?: "Failed to read photo", Toast.LENGTH_SHORT).show() }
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
            pagerState.animateScrollToPage(page, animationSpec = tween(AEROSHI_SNAP_DURATION_MS, easing = AEROSHI_SNAP_EASING))
        }
    }

    fun onCompressClick() {
        val photo = pickedPhoto ?: run { openPhotoPicker(); return }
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
        val (cfg, outExt) = presetConfigProvider?.invoke() ?: return
        if (!AeroshiMediaHelper.isFfmpegBundled(context)) {
            Toast.makeText(context, "FFmpeg off · Ready: ${cfg.imageCodec.uppercase()} · .$outExt", Toast.LENGTH_LONG).show()
            return
        }
        val (req, outFile) = AeroshiMediaHelper.buildPhotoJobRequest(context, photo, cfg, outExt)
        isCompressing = true
        progressEvent = null
        activeJob = scope.launch {
            val app = context.applicationContext
            var ok = false
            try {
                val res = withContext(Dispatchers.IO) {
                    val ffmpegPath = app.applicationInfo.nativeLibraryDir?.let { File(it, "libffmpeg.so").absolutePath }.orEmpty()
                    try {
                        AeroshiRunner.execute(ffmpegPath, req) { ev ->
                            scope.launch(Dispatchers.Main.immediate) { if (isCompressing) progressEvent = ev }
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
                        if (onCompleteCallback != null) {
                            onCompleteCallback?.invoke(outFile, outExt, photo)
                        } else {
                            previewResult = PreviewResult(
                                tempFile = outFile,
                                outputExt = outExt,
                                mimeType = AeroshiMediaHelper.resolveImageMimeType(outExt),
                                codecLabel = cfg.imageCodec.uppercase(),
                                sourceSizeBytes = photo.sizeBytes,
                                outputSizeBytes = outFile.length(),
                                durationMs = 0L,
                            )
                        }
                    }
                    is AeroshiResult.Err -> if (res.error.code != "STATUS_CANCELLED") {
                        Toast.makeText(context, res.error.detail ?: res.error.code.ifBlank { context.getString(R.string.toast_compress_failed) }, Toast.LENGTH_LONG).show()
                    }
                }
            } finally {
                withContext(NonCancellable + Dispatchers.IO) {
                    AeroshiMediaHelper.clearTempCache(app)
                     if (!ok && outFile.exists()) {
                        try {
                            outFile.delete()
                        } catch (_: Throwable) {}
                    }
                }
            }
        }
    }
}

@Composable
fun rememberTwoTopState(): TwoTopState {
    val ctx = LocalContext.current
    val hap = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val presets = AEROSHI_PHOTO_PRESETS
    val pagerState = rememberPagerState(initialPage = presets.size * 500, pageCount = { presets.size * 1000 })
    val state = remember(ctx, hap, scope, presets, pagerState) { TwoTopState(ctx, hap, scope, presets, pagerState) }

    val fallbackPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { state.handlePhotoPicked(it) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        if (results.values.all { it }) state.openPhotoPickerSheet()
        else {
            Toast.makeText(ctx, ctx.getString(R.string.picker_perm_denied), Toast.LENGTH_SHORT).show()
            fallbackPicker.launch(arrayOf("image/*"))
        }
    }

    SideEffect {
        state.attachPhotoPicker {
            if (AeroshiMediaPickerHelper.hasPermission(ctx, MediaPickerMode.PHOTO)) state.openPhotoPickerSheet()
            else permLauncher.launch(AeroshiMediaPickerHelper.requiredPermissionsFor(MediaPickerMode.PHOTO))
        }
    }

    if (state.showPhotoPickerSheet) {
        AeroshiMediaPickerSheet(
            mode = MediaPickerMode.PHOTO,
            onSelect = { item ->
                state.dismissPhotoPickerSheet()
                state.handlePhotoPicked(item.contentUri)
            },
            onBrowseFiles = { fallbackPicker.launch(arrayOf("image/*")) },
            onDismiss = { state.dismissPhotoPickerSheet() },
        )
    }

    var first by remember { mutableStateOf(true) }
    val idx = state.activePresetIndex
    LaunchedEffect(idx) {
        if (first) first = false
        else if (state.presetsEnabled) hap.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }
    return state
}
