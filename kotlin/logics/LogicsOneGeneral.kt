package com.scott.aeroshi.logics

import android.content.Context
import androidx.compose.runtime.*
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import com.scott.aeroshi.R
import com.scott.aeroshi.presets.VideoAdvancedConfig
import com.scott.aeroshi.ui.VideoPresetTemplate
import com.scott.aeroshi.ui.formatBitrateKbps
import java.util.Locale
import kotlin.math.min
import kotlin.math.roundToInt

enum class VideoRateControlMode(val id: String, val label: String) {
    CRF("crf", "CRF"), VBR("vbr", "VBR"), CBR("cbr", "CBR"),
}

private val X26X_SPEEDS = listOf("ultrafast", "superfast", "veryfast", "faster", "fast", "medium", "slow", "slower", "veryslow", "placebo")
val MODERN_VIDEO_CONTAINERS = listOf("mp4", "mkv", "webm", "mov", "m4v", "ts")
val MP4_MOVFLAGS_MODES = listOf("faststart", "fragmented", "none")
const val MAX_MANUAL_GOP = 600

enum class VideoCodecSpec(
    val id: String, val label: String, val shortLabel: String, val subtitle: String,
    val isHw: Boolean = false, val isCopy: Boolean = false,
    val crfMin: Int = 0, val crfMax: Int = 51, val defaultCrf: Int = 26,
    val defaultBitrateKbps: Int = 4000, val defaultSpeed: String = "medium",
    val speedOptions: List<String> = emptyList(), val defaultPixFmt: String = "yuv420p",
    val defaultExt: String = "mp4", val supportsTwoPassVbr: Boolean = false,
) {
    COPY("copy", "Copy", "Copy", "Keep original video stream without re-encoding", isCopy = true),
    H265("h265", "H.265", "H.265", "x265 software · High efficiency", crfMax = 51, defaultCrf = 26, defaultBitrateKbps = 4000, defaultSpeed = "slow", speedOptions = X26X_SPEEDS, supportsTwoPassVbr = true),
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

        fun swFallbackFor(spec: VideoCodecSpec): VideoCodecSpec = when (spec) {
            H265_HW -> H265; H264_HW -> H264; AV1_HW -> AV1; VP9_HW -> VP9; else -> spec
        }
    }
}

private data class VideoPresetSnapshot(
    val shortSide: Int?,
    val rateControl: VideoRateControlMode, val crf: Int, val videoBitrateKbps: Int, val precisionPass: Boolean,
    val targetFps: Int?, val encoderPreset: String, val videoLevel: String?, val pixFmt: String,
    val gopSize: Int?, val keyintMin: Int?,
    val useMinterpolate: Boolean, val fixCfrSetpts: Boolean,
    val colorBt709: Boolean, val colorRange: String,
    val customParams: String?, val mp4MovflagsMode: String,
    val stripMetadata: Boolean, val title: String?,
    val x264Mbtree: Boolean = true,
    val videoAdvanced: VideoAdvancedConfig = VideoAdvancedConfig(),
)

@Stable
class OneGeneralState(
    private val context: Context,
    private val haptic: HapticFeedback,
    val oneTopState: OneTopState,
    val audio: AudioTrackState,
    val codecReport: DeviceCodecReport,
) {
    // Disamakan dengan VideoCodecSpec.H265 (CRF 26, slow)
    var videoCodec by mutableStateOf(VideoCodecSpec.H265); private set
    var shortSide by mutableStateOf<Int?>(null); private set
    var rateControl by mutableStateOf(VideoRateControlMode.CRF); private set
    var crf by mutableIntStateOf(VideoCodecSpec.H265.defaultCrf); private set
    var videoBitrateKbps by mutableIntStateOf(VideoCodecSpec.H265.defaultBitrateKbps); private set
    var precisionPass by mutableStateOf(false); private set
    var targetFps by mutableStateOf<Int?>(null); private set
    var encoderPreset by mutableStateOf(VideoCodecSpec.H265.defaultSpeed); private set
    var videoLevel by mutableStateOf<String?>(null); private set
    var pixFmt by mutableStateOf(VideoCodecSpec.H265.defaultPixFmt); private set
    var gopSize by mutableStateOf<Int?>(null); private set
    var keyintMin by mutableStateOf<Int?>(null); private set
    var useMinterpolate by mutableStateOf(false); private set
    var fixCfrSetpts by mutableStateOf(false); private set
    var colorBt709 by mutableStateOf(true); private set
    var colorRange by mutableStateOf("tv"); private set
    var tuneProfile by mutableStateOf("signature"); private set
    var customParams by mutableStateOf<String?>(null); private set
    var videoAdvanced by mutableStateOf(VideoAdvancedConfig()); private set
    var outputExt by mutableStateOf("mp4"); private set
    var mp4MovflagsMode by mutableStateOf("faststart"); private set
    var stripMetadata by mutableStateOf(true); private set
    var title by mutableStateOf<String?>(null); private set
    var x264Mbtree by mutableStateOf(true); private set

    // Status Git-snapshot preset Video
    var activeConfigName by mutableStateOf("Signature"); private set
    var sourcePresetId by mutableStateOf<String?>("signature"); private set
    var sourcePresetName by mutableStateOf<String?>("Signature"); private set
    var hasImportedSnapshot by mutableStateOf(false); private set

    private var baselineSnapshot: VideoPresetSnapshot? = null
    private var importedParamsEnabled: Boolean? = null
    internal var lastPresetEffectKey: Pair<Int, Boolean>? = null

    val hasVideo: Boolean get() = oneTopState.pickedVideo != null
    val controlsEnabled: Boolean get() = hasVideo && !oneTopState.isCompressing
    val isVideoCopy: Boolean get() = videoCodec.isCopy
    val isCustom: Boolean get() = tuneProfile == "custom"
    val isModifiedFromPreset: Boolean get() = isCustom && sourcePresetName != null
    val canResetToSource: Boolean
        get() = isCustom && (
            (sourcePresetId != null && oneTopState.presets.any { it.tuneProfile == sourcePresetId }) ||
                baselineSnapshot != null
            )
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

    private fun currentSnapshot() = VideoPresetSnapshot(
        shortSide, rateControl, crf, videoBitrateKbps, precisionPass,
        targetFps, encoderPreset, videoLevel, pixFmt, gopSize, keyintMin, useMinterpolate, fixCfrSetpts,
        colorBt709, colorRange, customParams?.trim()?.takeIf { it.isNotEmpty() },
        mp4MovflagsMode, stripMetadata, title?.trim()?.takeIf { it.isNotEmpty() },
        x264Mbtree, videoAdvanced,
    )

    private fun syncDirtyState() {
        val base = baselineSnapshot ?: run { tuneProfile = "custom"; activeConfigName = "Custom"; return }
        if (currentSnapshot() == base) {
            val srcId = sourcePresetId; val srcName = sourcePresetName
            if (srcId != null && srcName != null) { tuneProfile = srcId; activeConfigName = srcName }
        } else {
            tuneProfile = "custom"; activeConfigName = "Custom"
        }
    }

    fun onSelectVideoCodec(spec: VideoCodecSpec) {
        if (!isHwCodecSupported(spec)) return
        videoCodec = spec
        if (!spec.isCopy) {
            if (oneTopState.presetsEnabled && !isCustom) {
                val preset = oneTopState.activePreset
                val tuning = preset.tuningFor(spec)
                encoderPreset = if (spec.isHw) "auto" else if (spec.speedOptions.contains(tuning.encoderPreset)) tuning.encoderPreset else spec.defaultSpeed
                crf = tuning.crf.coerceIn(spec.crfMin, spec.crfMax)
                pixFmt = tuning.pixFmt; videoLevel = null; videoAdvanced = VideoAdvancedConfig()
                tuneProfile = preset.tuneProfile; activeConfigName = preset.title
                sourcePresetId = preset.tuneProfile; sourcePresetName = preset.title
                importedParamsEnabled = null
                baselineSnapshot = currentSnapshot()
            } else {
                // Jangan timpa balik status Custom ke "signature"
                encoderPreset = spec.defaultSpeed; crf = spec.defaultCrf.coerceIn(spec.crfMin, spec.crfMax)
                pixFmt = spec.defaultPixFmt
                if (spec !in setOf(VideoCodecSpec.H264, VideoCodecSpec.H265)) videoLevel = null
                if (isCustom) activeConfigName = "Custom"
            }
            when {
                (spec == VideoCodecSpec.VP9 || spec == VideoCodecSpec.VP9_HW) && outputExt !in setOf("mkv", "webm") -> outputExt = "mkv"
                (spec == VideoCodecSpec.AV1 || spec == VideoCodecSpec.AV1_HW) && outputExt in setOf("ts", "m4v", "mov") -> outputExt = "mp4"
                outputExt == "webm" && (spec !in setOf(VideoCodecSpec.VP9, VideoCodecSpec.VP9_HW, VideoCodecSpec.AV1, VideoCodecSpec.AV1_HW) || audio.selectedCodec != AudioCodecOption.OPUS) -> outputExt = "mp4"
            }
            if (!spec.supportsTwoPassVbr) precisionPass = false
            videoBitrateKbps = spec.defaultBitrateKbps.coerceIn(bitrateRangeKbps.first, bitrateRangeKbps.last)
            if (spec.isHw) enforceHwLimits()
        }
        tick()
    }

    fun onSelectResolution(value: Int?) {
        if (!isResolutionSupported(value)) return
        shortSide = value
        enforceHwFpsOnly(); syncDirtyState(); tick()
    }
    fun onSelectRateControl(mode: VideoRateControlMode) { rateControl = mode; if (mode != VideoRateControlMode.VBR) precisionPass = false; syncDirtyState(); tick() }
    fun onCrfChange(newCrf: Int) { crf = newCrf.coerceIn(videoCodec.crfMin, videoCodec.crfMax); syncDirtyState() }
    fun onVideoBitrateChange(newKbps: Int) { videoBitrateKbps = newKbps.coerceIn(bitrateRangeKbps.first, bitrateRangeKbps.last); syncDirtyState() }
    fun onPrecisionPassToggle(enabled: Boolean) { precisionPass = enabled; syncDirtyState(); tick() }
    fun onSelectFps(fps: Int?) { if (!isFpsSupported(fps)) return; targetFps = fps; syncDirtyState(); tick() }
    fun onSelectSpeed(speed: String) { encoderPreset = speed; syncDirtyState(); tick() }
    fun onSelectVideoLevel(level: String?) { videoLevel = level?.trim()?.takeIf { it.isNotEmpty() }; syncDirtyState(); tick() }
    fun onSelectPixFmt(fmt: String) { pixFmt = if (videoCodec.isHw) if (fmt.contains("10") && activeHwCapability?.supports10Bit == true) "p010le" else "nv12" else fmt; syncDirtyState(); tick() }
    fun onGopSizeChange(gop: Int?) {
        val clamped = gop?.coerceIn(1, MAX_MANUAL_GOP)
        gopSize = clamped
        keyintMin = if (clamped == null) null else keyintMin?.coerceIn(1, clamped)
        syncDirtyState()
    }
    fun onKeyintMinChange(minKey: Int?) { keyintMin = gopSize?.let { maxG -> minKey?.coerceIn(1, maxG) }; syncDirtyState() }
    fun onMinterpolateToggle(enabled: Boolean) {
        useMinterpolate = enabled
        if (enabled) fixCfrSetpts = false
        syncDirtyState(); tick()
    }
    fun onFixCfrSetptsToggle(enabled: Boolean) {
        fixCfrSetpts = enabled
        if (enabled) useMinterpolate = false
        syncDirtyState(); tick()
    }
    fun onColorBt709Toggle(enabled: Boolean) { colorBt709 = enabled; syncDirtyState(); tick() }
    fun onSelectColorRange(range: String) {
        if (range !in setOf("keep", "tv", "pc")) return
        colorRange = range
        if (videoAdvanced.filter.colorRange != null) {
            videoAdvanced = videoAdvanced.copy(filter = videoAdvanced.filter.copy(colorRange = null))
        }
        syncDirtyState(); tick()
    }
    fun onCustomParamsChange(params: String?) { customParams = params; syncDirtyState() }
    fun onUpdateVideoAdvanced(transform: (VideoAdvancedConfig) -> VideoAdvancedConfig) {
        videoAdvanced = transform(videoAdvanced)
        syncDirtyState()
    }
    fun resetVideoAdvanced() {
        videoAdvanced = VideoAdvancedConfig()
        videoLevel = null
        syncDirtyState(); tick()
    }
    fun onSelectOutputExt(ext: String) { val norm = ext.trim().trimStart('.').lowercase(Locale.ROOT); if (norm !in MODERN_VIDEO_CONTAINERS) return; outputExt = norm; tick() }
    fun onSelectMp4MovflagsMode(mode: String) { if (mode !in MP4_MOVFLAGS_MODES) return; mp4MovflagsMode = mode; syncDirtyState(); tick() }
    fun onStripMetadataToggle(enabled: Boolean) { stripMetadata = enabled; syncDirtyState(); tick() }
    fun onTitleChange(newTitle: String?) { title = newTitle; syncDirtyState() }
    fun onX264MbtreeToggle(enabled: Boolean) {
        x264Mbtree = enabled
        syncDirtyState()
        tick()
    }
    fun onSwitchContainerTo(ext: String) = onSelectOutputExt(ext)
    fun onSwitchContainerToMkv() = onSwitchContainerTo("mkv")

    fun resetToSourcePreset() {
        val srcId = sourcePresetId
        val matchedPreset = srcId?.let { id -> oneTopState.presets.firstOrNull { it.tuneProfile == id } }
        if (matchedPreset != null) {
            hasImportedSnapshot = false
            applyPreset(matchedPreset)
            tick(); return
        }
        val base = baselineSnapshot ?: return
        shortSide = base.shortSide
        rateControl = base.rateControl; crf = base.crf; videoBitrateKbps = base.videoBitrateKbps
        precisionPass = base.precisionPass; targetFps = base.targetFps; encoderPreset = base.encoderPreset
        videoLevel = base.videoLevel; pixFmt = base.pixFmt; gopSize = base.gopSize; keyintMin = base.keyintMin
        useMinterpolate = base.useMinterpolate; fixCfrSetpts = base.fixCfrSetpts
        colorBt709 = base.colorBt709; colorRange = base.colorRange; customParams = base.customParams
        mp4MovflagsMode = base.mp4MovflagsMode; stripMetadata = base.stripMetadata; title = base.title
        x264Mbtree = base.x264Mbtree; videoAdvanced = base.videoAdvanced
        tuneProfile = srcId ?: "signature"; activeConfigName = sourcePresetName ?: "Signature"
        tick()
    }

    /** Checkout template bawaan — tidak menimpa videoCodec, outputExt, ataupun preset Audio. */
    fun applyPreset(preset: VideoPresetTemplate) {
        hasImportedSnapshot = false
        activeConfigName = preset.title
        sourcePresetId = preset.tuneProfile
        sourcePresetName = preset.title
        tuneProfile = preset.tuneProfile
        if (videoCodec.isCopy) { baselineSnapshot = currentSnapshot(); return }

        val tuning = preset.tuningFor(videoCodec)
        rateControl = when (preset.rateControl.trim().lowercase(Locale.ROOT)) {
            "vbr" -> VideoRateControlMode.VBR; "cbr" -> VideoRateControlMode.CBR; else -> VideoRateControlMode.CRF
        }
        crf = tuning.crf.coerceIn(videoCodec.crfMin, videoCodec.crfMax)
        val rawBr = preset.videoBitrateKbps?.takeIf { it > 0 } ?: videoCodec.defaultBitrateKbps
        videoBitrateKbps = rawBr.coerceIn(bitrateRangeKbps.first, bitrateRangeKbps.last)
        encoderPreset = if (videoCodec.isHw) "auto" else if (videoCodec.speedOptions.contains(tuning.encoderPreset)) tuning.encoderPreset else videoCodec.defaultSpeed
        videoLevel = null
        pixFmt = tuning.pixFmt; gopSize = preset.gopSize; keyintMin = preset.keyintMin
        useMinterpolate = false; fixCfrSetpts = false; colorBt709 = true; colorRange = preset.colorRange
        customParams = null; videoAdvanced = VideoAdvancedConfig(); precisionPass = false
        mp4MovflagsMode = "faststart"; stripMetadata = true; title = null
        x264Mbtree = true
        importedParamsEnabled = null
        enforceHwLimits()
        baselineSnapshot = currentSnapshot()
    }

    /** Import JSON penuh — menimpa seluruh tab sekaligus dan memasang guard agar LaunchedEffect tidak menimpa balik. */
    fun applyFullSnapshot(
        config: PresetConfig, snapshotOutputExt: String? = null,
        snapshotSourcePreset: String? = null, snapshotMp4Movflags: String? = null,
    ): String? {
        val requestedSpec = VideoCodecSpec.fromId(config.videoCodec)
        val hwWarning = if (requestedSpec.isHw && !isHwCodecSupported(requestedSpec)) {
            val fallback = VideoCodecSpec.swFallbackFor(requestedSpec)
            videoCodec = fallback
            "${requestedSpec.label} is unavailable on this device. Switched to ${fallback.label}."
        } else {
            videoCodec = requestedSpec; null
        }

        rateControl = when (config.rateControl.trim().lowercase(Locale.ROOT)) {
            "vbr" -> VideoRateControlMode.VBR; "cbr" -> VideoRateControlMode.CBR; else -> VideoRateControlMode.CRF
        }
        crf = (config.crf ?: videoCodec.defaultCrf).coerceIn(videoCodec.crfMin, videoCodec.crfMax)
        val rawBr = config.videoBitrateKbps?.takeIf { it > 0 } ?: videoCodec.defaultBitrateKbps
        videoBitrateKbps = rawBr.coerceIn(bitrateRangeKbps.first, bitrateRangeKbps.last)
        encoderPreset = when {
            videoCodec.isHw -> "auto"
            config.encoderPreset != null && videoCodec.speedOptions.contains(config.encoderPreset) -> config.encoderPreset
            else -> videoCodec.defaultSpeed
        }
        videoLevel = if (videoCodec.isCopy) null else config.videoLevel?.trim()?.takeIf { it.isNotEmpty() }
        pixFmt = config.pixFmt?.takeIf { it.isNotBlank() } ?: videoCodec.defaultPixFmt
        shortSide = config.shortSide
        targetFps = config.targetFps; gopSize = config.gopSize?.coerceIn(1, MAX_MANUAL_GOP)
        keyintMin = gopSize?.let { g -> config.keyintMin?.coerceIn(1, g) }
        useMinterpolate = config.useMinterpolate; fixCfrSetpts = config.fixCfrSetpts && !config.useMinterpolate
        colorBt709 = config.colorBt709; colorRange = config.colorRange.ifBlank { "tv" }
        customParams = config.customParams?.trim()?.takeIf { it.isNotEmpty() }
        videoAdvanced = if (videoCodec.isCopy) VideoAdvancedConfig() else (config.videoAdvanced ?: VideoAdvancedConfig())
        precisionPass = config.twoPass && videoCodec.supportsTwoPassVbr && rateControl == VideoRateControlMode.VBR
        stripMetadata = config.stripMetadata; title = config.title?.trim()?.takeIf { it.isNotEmpty() }
        (snapshotOutputExt ?: config.outputExt)?.trim()?.trimStart('.')?.lowercase(Locale.ROOT)?.takeIf { it in MODERN_VIDEO_CONTAINERS }?.let { outputExt = it }
        (snapshotMp4Movflags ?: config.mp4MovflagsMode)
            .takeIf { it in MP4_MOVFLAGS_MODES }
            ?.let { mp4MovflagsMode = it }
        x264Mbtree = config.x264Mbtree
        importedParamsEnabled = config.paramsEnabled
        audio.applyFullSnapshot(
            audioMode = config.audioMode, rawCodec = config.audioCodec, rawBitrateKbps = config.audioBitrateKbps,
            rawVbrMode = config.audioVbrMode, rawSampleRate = config.sampleRate ?: 0, rawUseSoxr = config.useSoxr,
            rawEnableEq = config.enableEq, rawAudioTuneProfile = config.audioTuneProfile ?: "custom",
            rawAudioCustomParams = config.audioCustomParams, rawPadAudioToVideo = config.padAudioToVideo,
            rawChannels = config.audioChannels,
            rawSoxrPrecision = config.soxrPrecision,
            rawSoxrDither = config.soxrDither,
            rawSoxrPhase = config.soxrPhase,
            rawSoxrCutoff = config.soxrCutoff,
            rawSoxrCheby = config.soxrCheby,
            rawOutputSampleFmt = config.audioOutputSampleFmt ?: "fltp",
            rawFdkAfterburner = config.fdkAfterburner,
            rawOpusApplication = config.opusApplication,
            rawOpusCompressionLevel = config.opusCompressionLevel,
            rawOpusFrameDurationMs = config.opusFrameDurationMs,
            rawFlacCompressionLevel = config.flacCompressionLevel,
            rawDspConfig = config.audioDsp,
        )

        val src = (snapshotSourcePreset ?: config.sourcePreset)?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }
        tuneProfile = config.tuneProfile?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() } ?: "custom"
        activeConfigName = config.name.ifBlank { "Custom" }
        sourcePresetId = src ?: tuneProfile.takeIf { it != "custom" }
        sourcePresetName = sourcePresetId?.replaceFirstChar { it.uppercase(Locale.ROOT) }
        baselineSnapshot = if (tuneProfile != "custom") currentSnapshot() else null
        hasImportedSnapshot = true
        lastPresetEffectKey = oneTopState.activePresetIndex to oneTopState.presetsEnabled
        if (videoCodec.isHw) enforceHwLimits()
        return hwWarning
    }

    /** Matikan preset bawaan tanpa menghapus GOP manual milik state Custom. */
    fun onPresetsDisabled() {
        if (isCustom || hasImportedSnapshot) return
        activeConfigName = "Manual"
        sourcePresetId = null
        sourcePresetName = null
        baselineSnapshot = null
        gopSize = null; keyintMin = null
    }

    internal fun onVideoPickedChanged() {
        val probe = oneTopState.pickedVideo?.probe ?: return
        val keepCustom = isCustom || hasImportedSnapshot
        if (!oneTopState.presetsEnabled && !keepCustom) applyFromInputProbe(probe)
        else if (keepCustom) audio.applyFromInputCodec(probe.audioCodec, preserveCustom = true)
        enforceHwLimits()
    }

    private fun applyFromInputProbe(probe: MediaProbe) {
        val spec = VideoCodecSpec.fromInputCodec(probe.videoCodec)
        videoCodec = spec; rateControl = VideoRateControlMode.CRF
        crf = spec.defaultCrf.coerceIn(spec.crfMin, spec.crfMax)
        videoBitrateKbps = spec.defaultBitrateKbps.coerceIn(bitrateRangeKbps.first, bitrateRangeKbps.last)
        encoderPreset = spec.defaultSpeed; videoLevel = null; pixFmt = spec.defaultPixFmt; precisionPass = false
        shortSide = null; targetFps = null
        gopSize = null; keyintMin = null; useMinterpolate = false; fixCfrSetpts = false
        colorBt709 = true; colorRange = "tv"; tuneProfile = "signature"; customParams = null
        videoAdvanced = VideoAdvancedConfig()
        outputExt = spec.defaultExt; activeConfigName = "Input Match"
        sourcePresetId = null; sourcePresetName = null; baselineSnapshot = null
        audio.applyFromInputCodec(probe.audioCodec, preserveCustom = audio.isAudioCustom)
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

    fun validateVideoForContainer(spec: VideoCodecSpec = videoCodec, ext: String = outputExt): ContainerWarningInfo? {
        if (spec.isCopy) return null
        val e = ext.trim().trimStart('.').lowercase(Locale.ROOT)
        val isVp9 = spec == VideoCodecSpec.VP9 || spec == VideoCodecSpec.VP9_HW
        val isAv1 = spec == VideoCodecSpec.AV1 || spec == VideoCodecSpec.AV1_HW
        return when (e) {
            "ts", "m2ts", "mxf" -> if (isVp9 || isAv1) ContainerWarningInfo("${spec.label} is not supported in .$e. Switch to MKV or MP4.", "mkv") else null
            "mov", "m4v" -> if (isVp9 || isAv1) ContainerWarningInfo("${spec.label} is not standard in .$e. Switch to MKV or MP4.", "mkv") else null
            "webm" -> if (!isVp9 && !isAv1) ContainerWarningInfo("${spec.label} is not supported in .webm. Switch to MP4 or MKV.", "mp4") else null
            "mp4" -> if (isVp9 && pixFmt == "yuva420p") ContainerWarningInfo("VP9 alpha (yuva420p) requires WebM or MKV.", "webm") else null
            else -> null
        }
    }

    fun validateBeforeCompress(): String? {
        if (audio.isMissingReplaceAudio) return context.getString(R.string.general_err_audio_not_picked)
        validateVideoForContainer()?.let { return it.message }
        return audio.containerWarningInfo(outputExt, videoCodec.id)?.message
    }

    /** Snapshot untuk export JSON (tanpa path file lokal audio replacement). */
    fun buildExportSnapshot(): Pair<PresetConfig, String> = buildPresetConfig() to outputExt

    fun buildPresetConfig(): PresetConfig {
        val videoDuration = oneTopState.pickedVideo?.probe?.durationMs ?: 0L
        val safeGop = if (videoCodec.isCopy) null else gopSize
        val effectiveAudioChannels =
            if (audio.selectedCodec.isCopyOrMute || audio.isHeV2ChannelsLocked) null else audio.channels
        val effectiveSampleFmt = if (audio.canEditAudioEngine) audio.outputSampleFmt else null
        val effectiveAudioDsp =
            if (audio.canEditAudioDsp && hasNonDefaultDsp(audio.dspConfig)) audio.dspConfig else null
        val effectiveVideoAdvanced =
            if (!videoCodec.isCopy && hasNonDefaultVideoAdvanced(videoAdvanced)) videoAdvanced else null
        return PresetConfig(
            name = activeConfigName, jobMode = "video", videoCodec = videoCodec.id, rateControl = rateControl.id,
            crf = crf.coerceIn(videoCodec.crfMin, videoCodec.crfMax),
            videoBitrateKbps = if (rateControl == VideoRateControlMode.CRF) null else videoBitrateKbps,
            encoderPreset = if (videoCodec.isHw || videoCodec.isCopy) null else encoderPreset,
            videoLevel = if (videoCodec.isCopy) null else videoLevel,
            pixFmt = pixFmt, gopSize = safeGop, keyintMin = safeGop?.let { g -> keyintMin?.coerceIn(1, g) },
            shortSide = if (videoCodec.isCopy) null else shortSide,
            targetFps = if (videoCodec.isCopy) null else targetFps,
            useMinterpolate = useMinterpolate && !videoCodec.isCopy && targetFps != null,
            fixCfrSetpts = fixCfrSetpts && !videoCodec.isCopy && !useMinterpolate,
            colorBt709 = colorBt709, colorRange = colorRange,
            // Lepas ikatan paramsEnabled dari toggle preset atas saat mode Custom
            paramsEnabled = !videoCodec.isCopy && !videoCodec.isHw && (importedParamsEnabled ?: (oneTopState.presetsEnabled || isCustom)),
            tuneProfile = tuneProfile, customParams = customParams?.trim()?.takeIf { it.isNotEmpty() },
            videoAdvanced = effectiveVideoAdvanced,
            audioMode = audio.resolvedAudioMode, audioCodec = audio.resolvedFfmpegCodec,
            audioBitrateKbps = if (audio.showBitrateRow) audio.bitrateKbps else null,
            sampleRate = audio.resolvedSampleRateForConfig(), useSoxr = audio.useSoxr,
            enableEq = audio.resolvedEnableEq(), audioVbrMode = audio.resolvedVbrMode,
            audioTuneProfile = audio.audioTuneProfile, audioCustomParams = audio.audioCustomParams?.trim()?.takeIf { it.isNotEmpty() },
            padAudioToVideo = audio.resolvedPadAudioToVideo(videoDuration),
            twoPass = showPrecisionPass && precisionPass,
            stripMetadata = stripMetadata, title = title?.trim()?.takeIf { it.isNotEmpty() },
            outputExt = outputExt,
            sourcePreset = sourcePresetId?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() },
            mp4MovflagsMode = mp4MovflagsMode,
            x264Mbtree = x264Mbtree,
            audioChannels = effectiveAudioChannels,
            soxrPrecision = audio.soxrPrecision,
            soxrDither = audio.soxrDither,
            soxrPhase = audio.soxrPhase,
            soxrCutoff = audio.soxrCutoff,
            soxrCheby = audio.soxrCheby,
            audioOutputSampleFmt = effectiveSampleFmt,
            fdkAfterburner = audio.fdkAfterburner,
            opusApplication = audio.opusApplication,
            opusCompressionLevel = audio.opusCompressionLevel,
            opusFrameDurationMs = audio.opusFrameDurationMs,
            flacCompressionLevel = audio.flacCompressionLevel,
            audioDsp = effectiveAudioDsp,
        )
    }

    fun buildCompressSublabel(): String {
        if (!hasVideo && !oneTopState.presetsEnabled && !hasImportedSnapshot) return "— · —"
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

    val effectKey = oneTopState.activePresetIndex to oneTopState.presetsEnabled
    val wasPresetsEnabled = remember { booleanArrayOf(effectKey.second) }
    LaunchedEffect(effectKey) {
        // Cegah overwrite sesaat setelah Import JSON penuh (applyFullSnapshot)
        if (state.lastPresetEffectKey != effectKey) {
            state.lastPresetEffectKey = effectKey
            if (effectKey.second) state.applyPreset(oneTopState.activePreset)
            else if (wasPresetsEnabled[0]) state.onPresetsDisabled()
        }
        wasPresetsEnabled[0] = effectKey.second
    }

    val pickedVideo = oneTopState.pickedVideo
    LaunchedEffect(pickedVideo) { if (pickedVideo != null) state.onVideoPickedChanged() }

    return state
}
