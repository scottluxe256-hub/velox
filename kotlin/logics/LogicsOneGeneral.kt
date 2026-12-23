package com.scott.aeroshi.logics

import android.content.Context
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import com.scott.aeroshi.PresetConfig
import com.scott.aeroshi.R
import com.scott.aeroshi.ui.VideoPresetTemplate
import com.scott.aeroshi.ui.formatBitrateKbps
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

enum class VideoRateControlMode(val id: String, val label: String) {
    CRF("crf", "CRF"),
    VBR("vbr", "VBR"),
    CBR("cbr", "CBR"),
}

enum class VideoCodecSpec(
    val id: String,
    val label: String,
    val shortLabel: String,
    val subtitle: String,
    val isHw: Boolean = false,
    val isCopy: Boolean = false,
    val crfMin: Int = 0,
    val crfMax: Int = 51,
    val defaultCrf: Int = 25,
    val defaultBitrateKbps: Int = 4000,
    val defaultSpeed: String = "medium",
    val speedOptions: List<String> = emptyList(),
    val defaultPixFmt: String = "yuv420p",
    val defaultExt: String = "mp4",
    val supportsTwoPassVbr: Boolean = false,
) {
    COPY(
        id = "copy",
        label = "Copy",
        shortLabel = "Copy",
        subtitle = "Keep original video stream without re-encoding",
        isCopy = true,
    ),
    H265(
        id = "h265",
        label = "H.265",
        shortLabel = "H.265",
        subtitle = "x265 software · High efficiency",
        crfMin = 0,
        crfMax = 51,
        defaultCrf = 25,
        defaultBitrateKbps = 4000,
        defaultSpeed = "medium",
        speedOptions = listOf(
            "ultrafast", "superfast", "veryfast", "faster", "fast",
            "medium", "slow", "slower", "veryslow",
        ),
        defaultPixFmt = "yuv420p",
        defaultExt = "mp4",
        supportsTwoPassVbr = true,
    ),
    H264(
        id = "h264",
        label = "H.264",
        shortLabel = "H.264",
        subtitle = "x264 software · Fastest & widest compatibility",
        crfMin = 0,
        crfMax = 51,
        defaultCrf = 23,
        defaultBitrateKbps = 6000,
        defaultSpeed = "veryfast",
        speedOptions = listOf(
            "ultrafast", "superfast", "veryfast", "faster", "fast",
            "medium", "slow", "slower", "veryslow",
        ),
        defaultPixFmt = "yuv420p",
        defaultExt = "mp4",
        supportsTwoPassVbr = true,
    ),
    AV1(
        id = "av1",
        label = "AV1",
        shortLabel = "AV1",
        subtitle = "SVT-AV1 software · Best compression ratio",
        crfMin = 0,
        crfMax = 63,
        defaultCrf = 32,
        defaultBitrateKbps = 3000,
        defaultSpeed = "5",
        speedOptions = (0..13).map { it.toString() },
        defaultPixFmt = "yuv420p",
        defaultExt = "mp4",
        supportsTwoPassVbr = false,
    ),
    VP9(
        id = "vp9",
        label = "VP9",
        shortLabel = "VP9",
        subtitle = "libvpx-vp9 software · High-motion & MKV",
        crfMin = 0,
        crfMax = 63,
        defaultCrf = 31,
        defaultBitrateKbps = 3800,
        defaultSpeed = "4",
        speedOptions = (0..8).map { it.toString() },
        defaultPixFmt = "yuv420p",
        defaultExt = "mkv",
        supportsTwoPassVbr = true,
    ),
    H265_HW(
        id = "hevc_mediacodec",
        label = "H.265 HW",
        shortLabel = "H.265 HW",
        subtitle = "Hardware MediaCodec HEVC",
        isHw = true,
        crfMin = 0,
        crfMax = 51,
        defaultCrf = 25,
        defaultBitrateKbps = 5500,
        defaultSpeed = "auto",
        defaultPixFmt = "nv12",
        defaultExt = "mp4",
    ),
    H264_HW(
        id = "h264_mediacodec",
        label = "H.264 HW",
        shortLabel = "H.264 HW",
        subtitle = "Hardware MediaCodec AVC",
        isHw = true,
        crfMin = 0,
        crfMax = 51,
        defaultCrf = 23,
        defaultBitrateKbps = 8000,
        defaultSpeed = "auto",
        defaultPixFmt = "nv12",
        defaultExt = "mp4",
    ),
    AV1_HW(
        id = "av1_mediacodec",
        label = "AV1 HW",
        shortLabel = "AV1 HW",
        subtitle = "Hardware MediaCodec AV1",
        isHw = true,
        crfMin = 0,
        crfMax = 63,
        defaultCrf = 32,
        defaultBitrateKbps = 4500,
        defaultSpeed = "auto",
        defaultPixFmt = "nv12",
        defaultExt = "mp4",
    ),
    VP9_HW(
        id = "vp9_mediacodec",
        label = "VP9 HW",
        shortLabel = "VP9 HW",
        subtitle = "Hardware MediaCodec VP9",
        isHw = true,
        crfMin = 0,
        crfMax = 63,
        defaultCrf = 31,
        defaultBitrateKbps = 5500,
        defaultSpeed = "auto",
        defaultPixFmt = "nv12",
        defaultExt = "mkv",
    ),
    ;

    fun formatSpeedLabel(raw: String): String = when {
        isHw || isCopy -> "Auto"
        this == AV1 -> "Preset $raw"
        this == VP9 -> "Speed $raw"
        else -> raw.replaceFirstChar { it.uppercase(Locale.ROOT) }
    }

    fun qualityLabel(crf: Int): String {
        if (crf <= 0) return "Lossless"
        return if (crfMax >= 63) {
            when (crf) {
                in 1..20 -> "Near-lossless"
                in 21..28 -> "High"
                in 29..36 -> "Balanced"
                in 37..45 -> "Compact"
                else -> "Small"
            }
        } else {
            when (crf) {
                in 1..17 -> "Near-lossless"
                in 18..22 -> "High"
                in 23..28 -> "Balanced"
                in 29..34 -> "Compact"
                else -> "Small"
            }
        }
    }

    companion object {
        fun fromId(raw: String): VideoCodecSpec = when (raw.trim().lowercase(Locale.ROOT)) {
            "copy" -> COPY
            "h265", "hevc", "libx265" -> H265
            "h264", "avc", "libx264" -> H264
            "av1", "av01", "libsvtav1" -> AV1
            "vp9", "libvpx-vp9" -> VP9
            "hevc_mediacodec", "h265_mediacodec" -> H265_HW
            "h264_mediacodec", "avc_mediacodec" -> H264_HW
            "av1_mediacodec" -> AV1_HW
            "vp9_mediacodec" -> VP9_HW
            else -> H265
        }
    }
}

@Stable
class OneGeneralState(
    private val context: Context,
    private val haptic: HapticFeedback,
    val oneTopState: OneTopState,
    val audio: AudioTrackState,
    val codecReport: DeviceCodecReport,
) {
    // Baseline awal: Signature (H.265 · CRF 25 · medium · yuv420p)
    var videoCodec by mutableStateOf(VideoCodecSpec.H265)
        private set

    var shortSide by mutableStateOf<Int?>(null) // null = Original
        private set

    var rateControl by mutableStateOf(VideoRateControlMode.CRF)
        private set

    var crf by mutableIntStateOf(25)
        private set

    var videoBitrateKbps by mutableIntStateOf(4000)
        private set

    var precisionPass by mutableStateOf(false) // 2-pass untuk VBR software H.264/H.265/VP9
        private set

    var targetFps by mutableStateOf<Int?>(null) // null = Original
        private set

    var encoderPreset by mutableStateOf("medium")
        private set

    var pixFmt by mutableStateOf("yuv420p")
        private set

    var gopSize by mutableStateOf<Int?>(null)
        private set

    var keyintMin by mutableStateOf<Int?>(null)
        private set

    var colorRange by mutableStateOf("tv")
        private set

    var tuneProfile by mutableStateOf("signature")
        private set

    var outputExt by mutableStateOf("mp4")
        private set

    var activeConfigName by mutableStateOf("Signature")
        private set

    val hasVideo: Boolean
        get() = oneTopState.pickedVideo != null

    val controlsEnabled: Boolean
        get() = hasVideo && !oneTopState.isCompressing

    val isVideoCopy: Boolean
        get() = videoCodec.isCopy

    val activeHwCapability: HardwareCodecCapability?
        get() = if (videoCodec.isHw) codecReport.getHwEncoder(videoCodec.id) else null

    val showPrecisionPass: Boolean
        get() = rateControl == VideoRateControlMode.VBR && videoCodec.supportsTwoPassVbr

    val bitrateRangeKbps: IntRange
        get() {
            val hw = activeHwCapability
            return if (hw != null) {
                val lo = hw.minBitrateKbps.coerceAtLeast(50)
                val hi = hw.maxBitrateKbps.coerceAtLeast(lo)
                lo..hi
            } else {
                200..50_000
            }
        }

    fun isHwCodecSupported(spec: VideoCodecSpec): Boolean =
        !spec.isHw || codecReport.isHwEncoderSupported(spec.id)

    fun isResolutionSupported(targetShortSide: Int?): Boolean {
        val hw = activeHwCapability ?: return true
        val probe = oneTopState.pickedVideo?.probe
        return if (targetShortSide == null) {
            if (probe == null || probe.width <= 0 || probe.height <= 0) {
                true
            } else {
                val fitsNormal = probe.width <= hw.maxWidth && probe.height <= hw.maxHeight
                val fitsRotated = probe.height <= hw.maxWidth && probe.width <= hw.maxHeight
                val bucket = snapUpToAllowedBucket(min(probe.width, probe.height))
                (fitsNormal || fitsRotated) && bucket != null && hw.supportedFpsForShortSide(bucket).isNotEmpty()
            }
        } else {
            hw.supportedFpsForShortSide(targetShortSide).isNotEmpty()
        }
    }

    fun isFpsSupported(fps: Int?): Boolean {
        val hw = activeHwCapability ?: return true
        val bucket = resolveEffectiveShortSideBucket(hw)
        if (bucket == null) return false
        val maxFps = hw.maxFpsForShortSide(bucket) ?: return false
        return if (fps == null) {
            val srcFps = oneTopState.pickedVideo?.probe?.fps ?: 0.0
            srcFps <= 0.0 || srcFps <= maxFps + 0.5
        } else {
            hw.isResAndFpsSupported(bucket, fps)
        }
    }

    fun maxFpsForCurrentHwResolution(): Int? {
        val hw = activeHwCapability ?: return null
        val bucket = resolveEffectiveShortSideBucket(hw) ?: return null
        return hw.maxFpsForShortSide(bucket)
    }

    fun onSelectVideoCodec(spec: VideoCodecSpec) {
        if (!isHwCodecSupported(spec)) return
        videoCodec = spec
        if (!spec.isCopy) {
            encoderPreset = spec.defaultSpeed
            crf = spec.defaultCrf.coerceIn(spec.crfMin, spec.crfMax)
            pixFmt = spec.defaultPixFmt
            tuneProfile = if (oneTopState.presetsEnabled) oneTopState.activePreset.tuneProfile else "signature"
            if (spec == VideoCodecSpec.VP9 || spec == VideoCodecSpec.VP9_HW) {
                outputExt = "mkv"
            } else if (outputExt == "webm" && audio.selectedCodec != AudioCodecOption.OPUS) {
                outputExt = "mp4"
            }
            if (!spec.supportsTwoPassVbr) {
                precisionPass = false
            }
            if (spec.isHw) {
                videoBitrateKbps = spec.defaultBitrateKbps.coerceIn(bitrateRangeKbps.first, bitrateRangeKbps.last)
                enforceHwLimits()
            } else {
                videoBitrateKbps = spec.defaultBitrateKbps.coerceIn(bitrateRangeKbps.first, bitrateRangeKbps.last)
            }
        }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun onSelectResolution(value: Int?) {
        if (!isResolutionSupported(value)) return
        shortSide = value
        enforceHwFpsOnly()
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun onSelectRateControl(mode: VideoRateControlMode) {
        rateControl = mode
        if (mode != VideoRateControlMode.VBR) {
            precisionPass = false
        }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun onCrfChange(newCrf: Int) {
        crf = newCrf.coerceIn(videoCodec.crfMin, videoCodec.crfMax)
    }

    fun onVideoBitrateChange(newKbps: Int) {
        val range = bitrateRangeKbps
        videoBitrateKbps = newKbps.coerceIn(range.first, range.last)
    }

    fun onPrecisionPassToggle(enabled: Boolean) {
        precisionPass = enabled
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun onSelectFps(fps: Int?) {
        if (!isFpsSupported(fps)) return
        targetFps = fps
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun onSelectSpeed(speed: String) {
        encoderPreset = speed
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun onSwitchContainerToMkv() {
        outputExt = "mkv"
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun applyPreset(preset: VideoPresetTemplate) {
        activeConfigName = preset.title
        val spec = VideoCodecSpec.fromId(preset.videoCodec)
        videoCodec = if (isHwCodecSupported(spec)) spec else VideoCodecSpec.H265
        rateControl = when (preset.rateControl.trim().lowercase(Locale.ROOT)) {
            "vbr" -> VideoRateControlMode.VBR
            "cbr" -> VideoRateControlMode.CBR
            else -> VideoRateControlMode.CRF
        }
        crf = preset.crf.coerceIn(videoCodec.crfMin, videoCodec.crfMax)
        if (preset.videoBitrateKbps != null && preset.videoBitrateKbps > 0) {
            videoBitrateKbps = preset.videoBitrateKbps.coerceIn(bitrateRangeKbps.first, bitrateRangeKbps.last)
        } else {
            videoBitrateKbps = videoCodec.defaultBitrateKbps.coerceIn(bitrateRangeKbps.first, bitrateRangeKbps.last)
        }
        encoderPreset = if (videoCodec.speedOptions.contains(preset.encoderPreset)) {
            preset.encoderPreset
        } else {
            videoCodec.defaultSpeed
        }
        pixFmt = preset.pixFmt
        gopSize = preset.gopSize
        keyintMin = preset.keyintMin
        colorRange = preset.colorRange
        tuneProfile = preset.tuneProfile
        outputExt = preset.outputExt
        precisionPass = false
        audio.applyFromPreset(preset.audioCodec, preset.audioBitrateKbps)
        enforceHwLimits()
    }

    internal fun onVideoPickedChanged() {
        enforceHwLimits()
    }

    private fun enforceHwLimits() {
        val hw = activeHwCapability ?: return
        // Downgrade bit-depth kalau HW encoder hanya kuat 8-bit
        val wants10Bit = pixFmt.contains("10")
        pixFmt = if (wants10Bit && hw.supports10Bit) "p010le" else "nv12"

        // Clamp bitrate ke batas driver hardware
        val range = bitrateRangeKbps
        videoBitrateKbps = videoBitrateKbps.coerceIn(range.first, range.last)

        // Clamp resolusi kalau nilai sekarang (termasuk Original) melewati batas HW
        if (!isResolutionSupported(shortSide)) {
            val probeShort = oneTopState.pickedVideo?.probe?.let { min(it.width, it.height) }
            val fallback = hw.supportedShortSides
                .filter { probeShort == null || probeShort <= 0 || it <= probeShort }
                .maxOrNull()
                ?: hw.supportedShortSides.firstOrNull()
            shortSide = fallback
        }

        enforceHwFpsOnly()
    }

    private fun enforceHwFpsOnly() {
        val hw = activeHwCapability ?: return
        if (isFpsSupported(targetFps)) return
        val bucket = resolveEffectiveShortSideBucket(hw) ?: return
        val allowed = hw.supportedFpsForShortSide(bucket)
        if (allowed.isEmpty()) return
        val srcFps = oneTopState.pickedVideo?.probe?.fps?.roundToInt() ?: 30
        val desired = targetFps ?: srcFps
        targetFps = allowed.filter { it <= desired }.maxOrNull() ?: allowed.first()
    }

    private fun resolveEffectiveShortSideBucket(hw: HardwareCodecCapability): Int? {
        shortSide?.let { return it }
        val probe = oneTopState.pickedVideo?.probe
        if (probe != null && probe.width > 0 && probe.height > 0) {
            return snapUpToAllowedBucket(min(probe.width, probe.height)) ?: hw.maxShortSide
        }
        return hw.maxShortSide.takeIf { it > 0 }
    }

    private fun snapUpToAllowedBucket(shortSidePx: Int): Int? =
        MediaCodecEvaluator.ALLOWED_SHORT_SIDES.firstOrNull { it >= shortSidePx }

    fun validateBeforeCompress(): String? {
        if (audio.replaceEnabled && !audio.isMute && audio.pickedAudio == null) {
            return context.getString(R.string.general_err_audio_not_picked)
        }
        val containerErr = audio.containerWarning(outputExt)
        if (containerErr != null) {
            return containerErr
        }
        return null
    }

    fun buildPresetConfig(): PresetConfig {
        val videoDuration = oneTopState.pickedVideo?.probe?.durationMs ?: 0L
        val useSafeReplacePad = audio.resolvedAudioMode == "replace" &&
            audio.selectedCodec != AudioCodecOption.COPY &&
            videoDuration > 0L

        return PresetConfig(
            name = activeConfigName,
            jobMode = "video",
            videoCodec = videoCodec.id,
            rateControl = rateControl.id,
            crf = crf.coerceIn(videoCodec.crfMin, videoCodec.crfMax),
            videoBitrateKbps = if (rateControl == VideoRateControlMode.CRF) null else videoBitrateKbps,
            encoderPreset = if (videoCodec.isHw || videoCodec.isCopy) null else encoderPreset,
            pixFmt = pixFmt,
            gopSize = gopSize,
            keyintMin = keyintMin,
            shortSide = if (videoCodec.isCopy) null else shortSide,
            width = null,
            height = null,
            targetFps = if (videoCodec.isCopy) null else targetFps,
            useMinterpolate = false,
            fixCfrSetpts = false,
            colorBt709 = true,
            colorRange = colorRange,
            paramsEnabled = oneTopState.presetsEnabled && !videoCodec.isCopy && !videoCodec.isHw,
            tuneProfile = tuneProfile,
            customParams = null,
            audioMode = audio.resolvedAudioMode,
            audioCodec = audio.resolvedFfmpegCodec,
            audioBitrateKbps = if (audio.showBitrateRow) audio.bitrateKbps else null,
            sampleRate = 48000,
            useSoxr = true,
            enableEq = false,
            audioVbrMode = audio.resolvedVbrMode,
            audioTuneProfile = "signature",
            audioCustomParams = null,
            padAudioToVideo = useSafeReplacePad,
            twoPass = showPrecisionPass && precisionPass,
            stripMetadata = true,
            title = null,
        )
    }

    fun buildCompressSublabel(): String {
        if (videoCodec.isCopy) return "Copy"
        val rcLabel = when (rateControl) {
            VideoRateControlMode.CRF -> "CRF $crf"
            VideoRateControlMode.VBR -> "VBR ${formatBitrateKbps(videoBitrateKbps).replace(" ", "")}"
            VideoRateControlMode.CBR -> "CBR ${formatBitrateKbps(videoBitrateKbps).replace(" ", "")}"
        }
        return "${videoCodec.shortLabel} · $rcLabel"
    }
}

@Composable
fun rememberOneGeneralState(oneTopState: OneTopState): OneGeneralState {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val audioState = rememberAudioTrackState()
    val codecReport = remember(context) { MediaCodecEvaluator.evaluate(context) }

    val state = remember(context, haptic, oneTopState, audioState, codecReport) {
        OneGeneralState(
            context = context,
            haptic = haptic,
            oneTopState = oneTopState,
            audio = audioState,
            codecReport = codecReport,
        )
    }

    SideEffect {
        oneTopState.attachGeneralProviders(
            presetConfigProvider = { state.buildPresetConfig() to state.outputExt },
            audioSourcePathProvider = { state.audio.resolvedAudioSourcePath() },
            audioAttachedNameProvider = { state.audio.attachedBadgeName },
            compressSublabelProvider = { state.buildCompressSublabel() },
            validateProvider = { state.validateBeforeCompress() },
        )
    }

    val activePresetIndex = oneTopState.activePresetIndex
    val presetsEnabled = oneTopState.presetsEnabled
    LaunchedEffect(activePresetIndex, presetsEnabled) {
        if (presetsEnabled) {
            state.applyPreset(oneTopState.activePreset)
        }
    }

    val videoPath = oneTopState.pickedVideo?.localPath
    LaunchedEffect(videoPath) {
        if (videoPath != null) {
            state.onVideoPickedChanged()
        }
    }

    return state
}
