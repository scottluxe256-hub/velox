package com.scott.aeroshi.logics

import android.content.Context
import androidx.compose.runtime.*
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import com.scott.aeroshi.MediaProbe
import com.scott.aeroshi.PresetConfig
import com.scott.aeroshi.R
import com.scott.aeroshi.ui.VideoPresetTemplate
import com.scott.aeroshi.ui.formatBitrateKbps
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

enum class VideoRateControlMode(val id: String, val label: String) {
    CRF("crf", "CRF"), VBR("vbr", "VBR"), CBR("cbr", "CBR"),
}

private val X26X_SPEEDS = listOf("ultrafast", "superfast", "veryfast", "faster", "fast", "medium", "slow", "slower", "veryslow", "placebo")

enum class VideoCodecSpec(
    val id: String, val label: String, val shortLabel: String, val subtitle: String,
    val isHw: Boolean = false, val isCopy: Boolean = false,
    val crfMin: Int = 0, val crfMax: Int = 51, val defaultCrf: Int = 25,
    val defaultBitrateKbps: Int = 4000, val defaultSpeed: String = "medium",
    val speedOptions: List<String> = emptyList(), val defaultPixFmt: String = "yuv420p",
    val defaultExt: String = "mp4", val supportsTwoPassVbr: Boolean = false,
) {
    COPY("copy", "Copy", "Copy", "Keep original video stream without re-encoding", isCopy = true),
    H265("h265", "H.265", "H.265", "x265 software · High efficiency", crfMax = 51, defaultCrf = 26, defaultBitrateKbps = 4000, defaultSpeed = "medium", speedOptions = X26X_SPEEDS, supportsTwoPassVbr = true),
    H264("h264", "H.264", "H.264", "x264 software · Fastest & widest compatibility", crfMax = 51, defaultCrf = 23, defaultBitrateKbps = 6000, defaultSpeed = "veryfast", speedOptions = X26X_SPEEDS, supportsTwoPassVbr = true),
    AV1("av1", "AV1", "AV1", "SVT-AV1 software · Best compression ratio", crfMax = 63, defaultCrf = 32, defaultBitrateKbps = 3000, defaultSpeed = "5", speedOptions = (0..13).map { "$it" }),
    VP9("vp9", "VP9", "VP9", "libvpx-vp9 software · High-motion & MKV", crfMax = 63, defaultCrf = 31, defaultBitrateKbps = 3800, defaultSpeed = "4", speedOptions = (0..8).map { "$it" }, defaultExt = "mkv", supportsTwoPassVbr = true),
    H265_HW("hevc_mediacodec", "H.265 HW", "H.265 HW", "Hardware MediaCodec HEVC", isHw = true, crfMax = 51, defaultCrf = 25, defaultBitrateKbps = 5500, defaultSpeed = "auto", defaultPixFmt = "nv12"),
    H264_HW("h264_mediacodec", "H.264 HW", "H.264 HW", "Hardware MediaCodec AVC", isHw = true, crfMax = 51, defaultCrf = 23, defaultBitrateKbps = 8000, defaultSpeed = "auto", defaultPixFmt = "nv12"),
    AV1_HW("av1_mediacodec", "AV1 HW", "AV1 HW", "Hardware MediaCodec AV1", isHw = true, crfMax = 63, defaultCrf = 32, defaultBitrateKbps = 4500, defaultSpeed = "auto", defaultPixFmt = "nv12"),
    VP9_HW("vp9_mediacodec", "VP9 HW", "VP9 HW", "Hardware MediaCodec VP9", isHw = true, crfMax = 63, defaultCrf = 31, defaultBitrateKbps = 5500, defaultSpeed = "auto", defaultPixFmt = "nv12", defaultExt = "mkv");

    fun formatSpeedLabel(raw: String): String = when {
        isHw || isCopy -> "Auto"; this == AV1 -> "Preset $raw"; this == VP9 -> "Speed $raw"
        else -> raw.replaceFirstChar { it.uppercase(Locale.ROOT) }
    }

    fun qualityLabel(crf: Int): String = if (crf <= 0) "Lossless" else if (crfMax >= 63) when (crf) {
        in 1..20 -> "Near-lossless"; in 21..28 -> "High"; in 29..36 -> "Balanced"; in 37..45 -> "Compact"; else -> "Small"
    } else when (crf) {
        in 1..17 -> "Near-lossless"; in 18..22 -> "High"; in 23..28 -> "Balanced"; in 29..34 -> "Compact"; else -> "Small"
    }

    companion object {
        fun fromId(raw: String): VideoCodecSpec = when (raw.trim().lowercase(Locale.ROOT)) {
            "copy" -> COPY; "h265", "hevc", "libx265" -> H265; "h264", "avc", "libx264" -> H264
            "av1", "av01", "libsvtav1" -> AV1; "vp9", "libvpx-vp9" -> VP9
            "hevc_mediacodec", "h265_mediacodec" -> H265_HW; "h264_mediacodec", "avc_mediacodec" -> H264_HW
            "av1_mediacodec" -> AV1_HW; "vp9_mediacodec" -> VP9_HW; else -> H265
        }

        fun fromInputCodec(raw: String?): VideoCodecSpec = when (raw?.trim()?.lowercase(Locale.ROOT).orEmpty()) {
            "h265", "hevc", "hev1", "hvc1", "libx265", "hevc_mediacodec", "h265_mediacodec" -> H265
            "av1", "av01", "libsvtav1", "libaom-av1", "av1_mediacodec" -> AV1
            "vp9", "vp09", "libvpx-vp9", "vp9_mediacodec" -> VP9
            "h264", "avc", "avc1", "libx264", "h264_mediacodec", "avc_mediacodec" -> H264
            else -> H264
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
    var videoCodec by mutableStateOf(VideoCodecSpec.H265); private set
    var shortSide by mutableStateOf<Int?>(null); private set
    var rateControl by mutableStateOf(VideoRateControlMode.CRF); private set
    var crf by mutableIntStateOf(25); private set
    var videoBitrateKbps by mutableIntStateOf(4000); private set
    var precisionPass by mutableStateOf(false); private set
    var targetFps by mutableStateOf<Int?>(null); private set
    var encoderPreset by mutableStateOf("slow"); private set
    var pixFmt by mutableStateOf("yuv420p"); private set
    var gopSize by mutableStateOf<Int?>(null); private set
    var keyintMin by mutableStateOf<Int?>(null); private set
    var colorRange by mutableStateOf("tv"); private set
    var tuneProfile by mutableStateOf("signature"); private set
    var outputExt by mutableStateOf("mp4"); private set
    var activeConfigName by mutableStateOf("Signature"); private set

    val hasVideo: Boolean get() = oneTopState.pickedVideo != null
    val controlsEnabled: Boolean get() = hasVideo && !oneTopState.isCompressing
    val isVideoCopy: Boolean get() = videoCodec.isCopy
    val activeHwCapability: HardwareCodecCapability? get() = if (videoCodec.isHw) codecReport.getHwEncoder(videoCodec.id) else null
    val showPrecisionPass: Boolean get() = rateControl == VideoRateControlMode.VBR && videoCodec.supportsTwoPassVbr
    val bitrateRangeKbps: IntRange
        get() = activeHwCapability?.let {
            val lo = it.minBitrateKbps.coerceAtLeast(50); lo..it.maxBitrateKbps.coerceAtLeast(lo)
        } ?: 200..50_000

    fun isHwCodecSupported(spec: VideoCodecSpec): Boolean = !spec.isHw || codecReport.isHwEncoderSupported(spec.id)

    fun isResolutionSupported(targetShortSide: Int?): Boolean {
        val hw = activeHwCapability ?: return true
        if (targetShortSide != null) return hw.supportedFpsForShortSide(targetShortSide).isNotEmpty()
        val probe = oneTopState.pickedVideo?.probe ?: return true
        if (probe.width <= 0 || probe.height <= 0) return true
        val fits = (probe.width <= hw.maxWidth && probe.height <= hw.maxHeight) || (probe.height <= hw.maxWidth && probe.width <= hw.maxHeight)
        val bucket = snapUpToAllowedBucket(min(probe.width, probe.height))
        return fits && bucket != null && hw.supportedFpsForShortSide(bucket).isNotEmpty()
    }

    fun isFpsSupported(fps: Int?): Boolean {
        val hw = activeHwCapability ?: return true
        val bucket = resolveEffectiveShortSideBucket(hw) ?: return false
        val maxFps = hw.maxFpsForShortSide(bucket) ?: return false
        return if (fps == null) {
            val srcFps = oneTopState.pickedVideo?.probe?.fps ?: 0.0
            srcFps <= 0.0 || srcFps <= maxFps + 0.5
        } else hw.isResAndFpsSupported(bucket, fps)
    }

    fun maxFpsForCurrentHwResolution(): Int? = activeHwCapability?.let { hw ->
        resolveEffectiveShortSideBucket(hw)?.let { hw.maxFpsForShortSide(it) }
    }

    private fun tick() = haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)

    fun onSelectVideoCodec(spec: VideoCodecSpec) {
        if (!isHwCodecSupported(spec)) return
        videoCodec = spec
        if (!spec.isCopy) {
            if (oneTopState.presetsEnabled) {
                val preset = oneTopState.activePreset
                val tuning = preset.tuningFor(spec)
                encoderPreset = if (spec.isHw) "auto" else if (spec.speedOptions.contains(tuning.encoderPreset)) tuning.encoderPreset else spec.defaultSpeed
                crf = tuning.crf.coerceIn(spec.crfMin, spec.crfMax)
                pixFmt = tuning.pixFmt; tuneProfile = preset.tuneProfile; activeConfigName = preset.title
            } else {
                encoderPreset = spec.defaultSpeed; crf = spec.defaultCrf.coerceIn(spec.crfMin, spec.crfMax)
                pixFmt = spec.defaultPixFmt; tuneProfile = "signature"
            }
            if (spec == VideoCodecSpec.VP9 || spec == VideoCodecSpec.VP9_HW) outputExt = "mkv"
            else if (outputExt == "webm" && audio.selectedCodec != AudioCodecOption.OPUS) outputExt = "mp4"
            if (!spec.supportsTwoPassVbr) precisionPass = false
            videoBitrateKbps = spec.defaultBitrateKbps.coerceIn(bitrateRangeKbps.first, bitrateRangeKbps.last)
            if (spec.isHw) enforceHwLimits()
        }
        tick()
    }

    fun onSelectResolution(value: Int?) { if (!isResolutionSupported(value)) return; shortSide = value; enforceHwFpsOnly(); tick() }
    fun onSelectRateControl(mode: VideoRateControlMode) { rateControl = mode; if (mode != VideoRateControlMode.VBR) precisionPass = false; tick() }
    fun onCrfChange(newCrf: Int) { crf = newCrf.coerceIn(videoCodec.crfMin, videoCodec.crfMax) }
    fun onVideoBitrateChange(newKbps: Int) { videoBitrateKbps = newKbps.coerceIn(bitrateRangeKbps.first, bitrateRangeKbps.last) }
    fun onPrecisionPassToggle(enabled: Boolean) { precisionPass = enabled; tick() }
    fun onSelectFps(fps: Int?) { if (!isFpsSupported(fps)) return; targetFps = fps; tick() }
    fun onSelectSpeed(speed: String) { encoderPreset = speed; tick() }
    fun onSwitchContainerToMkv() { outputExt = "mkv"; tick() }

    /** Terapkan tuning profil ke codec aktif tanpa menimpa videoCodec, outputExt, atau audio. */
    fun applyPreset(preset: VideoPresetTemplate) {
        activeConfigName = preset.title
        tuneProfile = preset.tuneProfile
        if (videoCodec.isCopy) return
        val tuning = preset.tuningFor(videoCodec)
        rateControl = when (preset.rateControl.trim().lowercase(Locale.ROOT)) {
            "vbr" -> VideoRateControlMode.VBR; "cbr" -> VideoRateControlMode.CBR; else -> VideoRateControlMode.CRF
        }
        crf = tuning.crf.coerceIn(videoCodec.crfMin, videoCodec.crfMax)
        val rawBr = preset.videoBitrateKbps?.takeIf { it > 0 } ?: videoCodec.defaultBitrateKbps
        videoBitrateKbps = rawBr.coerceIn(bitrateRangeKbps.first, bitrateRangeKbps.last)
        encoderPreset = if (videoCodec.isHw) "auto" else if (videoCodec.speedOptions.contains(tuning.encoderPreset)) tuning.encoderPreset else videoCodec.defaultSpeed
        pixFmt = tuning.pixFmt; gopSize = preset.gopSize; keyintMin = preset.keyintMin
        colorRange = preset.colorRange; precisionPass = false
        enforceHwLimits()
    }

    /** Matikan injeksi tuneProfile (paramsEnabled otomatis false) tanpa mengubah pilihan codec user. */
    fun onPresetsDisabled() {
        activeConfigName = "Manual"; gopSize = null; keyintMin = null
    }

    internal fun onVideoPickedChanged() {
        val probe = oneTopState.pickedVideo?.probe ?: return
        if (!oneTopState.presetsEnabled) applyFromInputProbe(probe)
        enforceHwLimits()
    }

    private fun applyFromInputProbe(probe: MediaProbe) {
        val spec = VideoCodecSpec.fromInputCodec(probe.videoCodec)
        videoCodec = spec; rateControl = VideoRateControlMode.CRF
        crf = spec.defaultCrf.coerceIn(spec.crfMin, spec.crfMax)
        videoBitrateKbps = spec.defaultBitrateKbps.coerceIn(bitrateRangeKbps.first, bitrateRangeKbps.last)
        encoderPreset = spec.defaultSpeed; pixFmt = spec.defaultPixFmt; precisionPass = false
        shortSide = null; targetFps = null; gopSize = null; keyintMin = null
        colorRange = "tv"; tuneProfile = "signature"; outputExt = spec.defaultExt
        activeConfigName = "Input Match"; audio.applyFromInputCodec(probe.audioCodec)
    }

    private fun enforceHwLimits() {
        val hw = activeHwCapability ?: return
        pixFmt = if (pixFmt.contains("10") && hw.supports10Bit) "p010le" else "nv12"
        videoBitrateKbps = videoBitrateKbps.coerceIn(bitrateRangeKbps.first, bitrateRangeKbps.last)
        if (!isResolutionSupported(shortSide)) {
            val probeShort = oneTopState.pickedVideo?.probe?.let { min(it.width, it.height) }
            shortSide = hw.supportedShortSides.filter { probeShort == null || probeShort <= 0 || it <= probeShort }.maxOrNull() ?: hw.supportedShortSides.firstOrNull()
        }
        enforceHwFpsOnly()
    }

    private fun enforceHwFpsOnly() {
        val hw = activeHwCapability ?: return
        if (isFpsSupported(targetFps)) return
        val allowed = resolveEffectiveShortSideBucket(hw)?.let { hw.supportedFpsForShortSide(it) }.orEmpty()
        if (allowed.isEmpty()) return
        val desired = targetFps ?: oneTopState.pickedVideo?.probe?.fps?.roundToInt() ?: 30
        targetFps = allowed.filter { it <= desired }.maxOrNull() ?: allowed.first()
    }

    private fun resolveEffectiveShortSideBucket(hw: HardwareCodecCapability): Int? = shortSide ?: run {
        val probe = oneTopState.pickedVideo?.probe
        if (probe != null && probe.width > 0 && probe.height > 0) snapUpToAllowedBucket(min(probe.width, probe.height)) ?: hw.maxShortSide
        else hw.maxShortSide.takeIf { it > 0 }
    }

    private fun snapUpToAllowedBucket(shortSidePx: Int): Int? = MediaCodecEvaluator.ALLOWED_SHORT_SIDES.firstOrNull { it >= shortSidePx }

    fun validateBeforeCompress(): String? {
        if (audio.replaceEnabled && !audio.isMute && audio.pickedAudio == null) return context.getString(R.string.general_err_audio_not_picked)
        return audio.containerWarning(outputExt)
    }

    fun buildPresetConfig(): PresetConfig {
        val videoDuration = oneTopState.pickedVideo?.probe?.durationMs ?: 0L
        val safePad = audio.resolvedAudioMode == "replace" && audio.selectedCodec != AudioCodecOption.COPY && videoDuration > 0L
        return PresetConfig(
            name = activeConfigName, jobMode = "video", videoCodec = videoCodec.id, rateControl = rateControl.id,
            crf = crf.coerceIn(videoCodec.crfMin, videoCodec.crfMax),
            videoBitrateKbps = if (rateControl == VideoRateControlMode.CRF) null else videoBitrateKbps,
            encoderPreset = if (videoCodec.isHw || videoCodec.isCopy) null else encoderPreset,
            pixFmt = pixFmt, gopSize = gopSize, keyintMin = keyintMin,
            shortSide = if (videoCodec.isCopy) null else shortSide, width = null, height = null,
            targetFps = if (videoCodec.isCopy) null else targetFps,
            useMinterpolate = false, fixCfrSetpts = false, colorBt709 = true, colorRange = colorRange,
            paramsEnabled = oneTopState.presetsEnabled && !videoCodec.isCopy && !videoCodec.isHw,
            tuneProfile = tuneProfile, customParams = null,
            audioMode = audio.resolvedAudioMode, audioCodec = audio.resolvedFfmpegCodec,
            audioBitrateKbps = if (audio.showBitrateRow) audio.bitrateKbps else null,
            sampleRate = 48000, useSoxr = true, enableEq = false,
            audioVbrMode = audio.resolvedVbrMode, audioTuneProfile = "signature", audioCustomParams = null,
            padAudioToVideo = safePad, twoPass = showPrecisionPass && precisionPass, stripMetadata = true, title = null,
        )
    }

    fun buildCompressSublabel(): String {
        if (!hasVideo && !oneTopState.presetsEnabled) return "— · —"
        if (videoCodec.isCopy) return "Copy"
        val rc = when (rateControl) {
            VideoRateControlMode.CRF -> "CRF $crf"
            VideoRateControlMode.VBR -> "VBR ${formatBitrateKbps(videoBitrateKbps).replace(" ", "")}"
            VideoRateControlMode.CBR -> "CBR ${formatBitrateKbps(videoBitrateKbps).replace(" ", "")}"
        }
        return "${videoCodec.shortLabel} · $rc"
    }
}

@Composable
fun rememberOneGeneralState(oneTopState: OneTopState): OneGeneralState {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val audioState = rememberAudioTrackState()
    val codecReport = remember(context) { MediaCodecEvaluator.evaluate(context) }
    val state = remember(context, haptic, oneTopState, audioState, codecReport) {
        OneGeneralState(context, haptic, oneTopState, audioState, codecReport)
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
    val wasPresetsEnabled = remember { booleanArrayOf(presetsEnabled) }
    LaunchedEffect(activePresetIndex, presetsEnabled) {
        if (presetsEnabled) state.applyPreset(oneTopState.activePreset)
        else if (wasPresetsEnabled[0]) state.onPresetsDisabled()
        wasPresetsEnabled[0] = presetsEnabled
    }

    // Key pakai instance PickedVideo supaya ganti sesama .mp4 (path cache source.mp4) tetap trigger
    val pickedVideo = oneTopState.pickedVideo
    LaunchedEffect(pickedVideo) { if (pickedVideo != null) state.onVideoPickedChanged() }

    return state
}
