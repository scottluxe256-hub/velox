package com.scott.aeroshi.logics

import android.content.Context
import android.net.Uri
import android.os.Build
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import com.scott.aeroshi.R
import com.scott.aeroshi.ui.*
import kotlinx.coroutines.*
import java.util.Locale
import kotlin.math.*

enum class VideoRateControlMode(val id: String, val label: String) { CRF("crf", "CRF"), VBR("vbr", "VBR"), CBR("cbr", "CBR") }
enum class AudioRateMode(val label: String) { CBR("CBR"), VBR("VBR"), CVBR("CVBR") }
enum class AudioStereoMode(val id: String, val label: String) { OFF("off", "Off"), EXTRASTEREO("extrastereo", "Extrastereo"), STEREOTOOLS("stereotools", "Stereotools") }
enum class FdkAacProfile(val ffmpegCodec: String, val label: String, val bitratesKbps: List<Int>, val defaultBitrateKbps: Int) {
    LC("libfdk_aac", "LC", listOf(32, 48, 64, 96, 128, 160, 192, 256, 320, 384, 512), 128),
    HE("libfdk_aac_he", "HE", listOf(24, 32, 48, 64, 80, 96, 128), 64),
    HE_V2("libfdk_aac_hev2", "HEv2", listOf(16, 24, 32, 40, 48, 64), 32),
}

enum class AudioCodecOption(val id: String, val label: String, val subtitle: String, val bitratesKbps: List<Int> = emptyList(), val defaultBitrateKbps: Int = 128, val isLossless: Boolean = false) {
    COPY("copy", "Copy", "Keep original audio stream"), MUTE("mute", "Mute", "Remove audio track"),
    FDK_AAC("libfdk_aac", "FDK-AAC", "High-efficiency AAC with LC / HE / HEv2", FdkAacProfile.LC.bitratesKbps, 128),
    XHE_AAC("libfdk_xhe_aac", "xHE-AAC", "Adaptive low-bitrate AAC", listOf(12, 16, 24, 32, 48, 64, 96, 128, 160, 192, 256, 320, 384, 512), 64),
    AAC("aac", "AAC", "Built-in FFmpeg AAC encoder", listOf(32, 48, 64, 96, 128, 160, 192, 256, 320, 384, 512), 128),
    OPUS("libopus", "Opus", "Modern open-source lossy codec", listOf(12, 16, 24, 32, 48, 64, 80, 96, 128, 160, 192, 256, 320, 384, 510), 128),
    AC3("ac3", "AC3", "Dolby Digital surround format", listOf(64, 96, 128, 160, 192, 224, 256, 320, 384, 448, 512, 640), 192),
    EAC3("eac3", "EAC3", "Dolby Digital Plus format", listOf(64, 96, 128, 160, 192, 224, 256, 320, 384, 448, 512, 640), 192),
    FLAC("flac", "FLAC", "Lossless compressed audio", isLossless = true), ALAC("alac", "ALAC", "Apple Lossless audio", isLossless = true),
    PCM_S16("pcm_s16le", "PCM 16-bit", "Uncompressed WAV audio", isLossless = true), PCM_S24("pcm_s24le", "PCM 24-bit", "Studio uncompressed audio", isLossless = true),
    PCM_F32("pcm_f32le", "PCM 32-bit Float", "Float uncompressed audio", isLossless = true);

    val isCopyOrMute: Boolean get() = this == COPY || this == MUTE
    companion object {
        fun fromRawCodec(raw: String): AudioCodecOption = when (raw.trim().lowercase(Locale.ROOT)) {
            "copy" -> COPY; "mute" -> MUTE; "libfdk_aac", "libfdk_aac_he", "libfdk_aac_hev2", "fdk_aac" -> FDK_AAC
            "libfdk_xhe_aac", "xhe_aac" -> XHE_AAC; "aac" -> AAC; "libopus", "opus" -> OPUS; "ac3" -> AC3; "eac3", "ec3" -> EAC3
            "flac" -> FLAC; "alac" -> ALAC; "pcm_s16le", "pcm16", "wav" -> PCM_S16; "pcm_s24le", "pcm24", "wav24" -> PCM_S24; "pcm_f32le", "pcm32f", "wav32f" -> PCM_F32
            else -> FDK_AAC
        }
    }
}

private val X26X_SPEEDS = listOf("ultrafast", "superfast", "veryfast", "faster", "fast", "medium", "slow", "slower", "veryslow", "placebo")
val MODERN_VIDEO_CONTAINERS = listOf("mp4", "mkv", "webm", "mov", "m4v", "ts")
val MP4_MOVFLAGS_MODES = listOf("faststart", "fragmented", "none")
const val MAX_MANUAL_GOP = 600

enum class VideoCodecSpec(
    val id: String, val label: String, val shortLabel: String, val subtitle: String,
    val isHw: Boolean = false, val isCopy: Boolean = false, val crfMin: Int = 0, val crfMax: Int = 51,
    val defaultCrf: Int = 26, val defaultBitrateKbps: Int = 4000, val defaultSpeed: String = "medium",
    val speedOptions: List<String> = emptyList(), val defaultPixFmt: String = "yuv420p", val defaultExt: String = "mp4", val supportsTwoPassVbr: Boolean = false,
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

    fun formatSpeedLabel(raw: String) = when { isHw || isCopy -> "Auto"; this == AV1 -> "Preset $raw"; this == VP9 -> "Speed $raw"; else -> raw.replaceFirstChar { it.uppercase(Locale.ROOT) } }
    fun qualityLabel(crf: Int) = if (crf <= 0) "Lossless" else if (crfMax >= 63) when (crf) { in 1..20 -> "Near-lossless"; in 21..28 -> "High"; in 29..36 -> "Balanced"; in 37..45 -> "Compact"; else -> "Small" }
    else when (crf) { in 1..17 -> "Near-lossless"; in 18..22 -> "High"; in 23..28 -> "Balanced"; in 29..34 -> "Compact"; else -> "Small" }

    companion object {
        fun fromId(raw: String) = when (raw.trim().lowercase(Locale.ROOT)) {
            "copy" -> COPY; "h265", "hevc", "libx265" -> H265; "h264", "avc", "libx264" -> H264; "av1", "av01", "libsvtav1" -> AV1; "vp9", "libvpx-vp9" -> VP9
            "hevc_mediacodec", "h265_mediacodec" -> H265_HW; "h264_mediacodec", "avc_mediacodec" -> H264_HW; "av1_mediacodec" -> AV1_HW; "vp9_mediacodec" -> VP9_HW; else -> H265
        }
        fun fromInputCodec(raw: String?) = when (raw?.trim()?.lowercase(Locale.ROOT).orEmpty()) {
            "h265", "hevc", "hev1", "hvc1", "libx265", "hevc_mediacodec", "h265_mediacodec" -> H265; "av1", "av01", "libsvtav1", "libaom-av1", "av1_mediacodec" -> AV1
            "vp9", "vp09", "libvpx-vp9", "vp9_mediacodec" -> VP9; "h264", "avc", "avc1", "libx264", "h264_mediacodec", "avc_mediacodec" -> H264; else -> H264
        }
        fun swFallbackFor(spec: VideoCodecSpec) = when (spec) { H265_HW -> H265; H264_HW -> H264; AV1_HW -> AV1; VP9_HW -> VP9; else -> spec }
    }
}

data class AudioEqBand(val freqHz: Int, val widthType: String = "o", val width: Float = 1.5f, val gainDb: Float = 0f) {
    fun matches(o: AudioEqBand) = freqHz == o.freqHz && widthType == o.widthType && approxEq(width, o.width) && approxEq(gainDb, o.gainDb)
}

data class AudioDspConfig(
    val asetrateRatio: Float? = null, val atempo: Float? = null, val highpassHz: Int? = null, val bassFreqHz: Int? = null, val bassGainDb: Float? = null,
    val eqBands: List<AudioEqBand> = emptyList(), val highshelfFreqHz: Int? = null, val highshelfGainDb: Float? = null,
    val aechoEnabled: Boolean = false, val aechoInGain: Float = 1.0f, val aechoOutGain: Float = 0.08f, val aechoDelaysMs: String = "20", val aechoDecays: String = "0.005",
    val stereoMode: AudioStereoMode = AudioStereoMode.OFF, val extrastereoM: Float = 1.32f, val stereotoolsMlev: Float = 1.0f, val stereotoolsSlev: Float = 0.95f,
    val dynaudnormEnabled: Boolean = false, val dynaudnormFramelen: Int = 150, val dynaudnormGauss: Int = 15, val dynaudnormPeak: Float = 0.95f,
    val alimiterEnabled: Boolean = false, val alimiterLimit: Float = 0.98f, val alimiterAttackMs: Int = 5, val alimiterReleaseMs: Int = 60,
) {
    fun matches(o: AudioDspConfig) = approxEqOpt(asetrateRatio, o.asetrateRatio) && approxEqOpt(atempo, o.atempo) && highpassHz == o.highpassHz &&
        bassFreqHz == o.bassFreqHz && approxEqOpt(bassGainDb, o.bassGainDb) && eqBands.size == o.eqBands.size && eqBands.indices.all { eqBands[it].matches(o.eqBands[it]) } &&
        highshelfFreqHz == o.highshelfFreqHz && approxEqOpt(highshelfGainDb, o.highshelfGainDb) && aechoEnabled == o.aechoEnabled &&
        approxEq(aechoInGain, o.aechoInGain) && approxEq(aechoOutGain, o.aechoOutGain) && aechoDelaysMs == o.aechoDelaysMs && aechoDecays == o.aechoDecays &&
        stereoMode == o.stereoMode && approxEq(extrastereoM, o.extrastereoM) && approxEq(stereotoolsMlev, o.stereotoolsMlev) && approxEq(stereotoolsSlev, o.stereotoolsSlev) &&
        dynaudnormEnabled == o.dynaudnormEnabled && dynaudnormFramelen == o.dynaudnormFramelen && dynaudnormGauss == o.dynaudnormGauss && approxEq(dynaudnormPeak, o.dynaudnormPeak) &&
        alimiterEnabled == o.alimiterEnabled && approxEq(alimiterLimit, o.alimiterLimit) && alimiterAttackMs == o.alimiterAttackMs && alimiterReleaseMs == o.alimiterReleaseMs
}

data class ContainerWarningInfo(val message: String, val targetExt: String)

private data class AudioBaselineSnapshot(
    val sampleRate: Int?, val useSoxr: Boolean, val soxrPrecision: Int, val soxrDither: String, val soxrPhase: Int, val soxrCutoff: Float, val soxrCheby: Boolean,
    val outputSampleFmt: String, val channels: Int?, val fdkAfterburner: Boolean, val opusApplication: String, val opusCompressionLevel: Int, val opusFrameDurationMs: Float,
    val flacCompressionLevel: Int, val padAudioToVideo: Boolean, val allowDspOnLossless: Boolean, val enableEq: Boolean, val audioCustomParams: String?, val dspConfig: AudioDspConfig,
) {
    fun matches(o: AudioBaselineSnapshot) = sampleRate == o.sampleRate && useSoxr == o.useSoxr && soxrPrecision == o.soxrPrecision && soxrDither == o.soxrDither &&
        soxrPhase == o.soxrPhase && approxEq(soxrCutoff, o.soxrCutoff) && soxrCheby == o.soxrCheby && outputSampleFmt == o.outputSampleFmt && channels == o.channels &&
        fdkAfterburner == o.fdkAfterburner && opusApplication == o.opusApplication && opusCompressionLevel == o.opusCompressionLevel && approxEq(opusFrameDurationMs, o.opusFrameDurationMs) &&
        flacCompressionLevel == o.flacCompressionLevel && padAudioToVideo == o.padAudioToVideo && allowDspOnLossless == o.allowDspOnLossless &&
        enableEq == o.enableEq && audioCustomParams == o.audioCustomParams && dspConfig.matches(o.dspConfig)
}

private fun approxEq(a: Float, b: Float, eps: Float = 0.0005f) = abs(a - b) <= eps
private fun approxEqOpt(a: Float?, b: Float?, eps: Float = 0.0005f) = if (a == null || b == null) a == b else approxEq(a, b, eps)

@Stable
class AudioTrackState(private val context: Context, private val haptic: HapticFeedback, private val scope: CoroutineScope) {
    var selectedCodec by mutableStateOf(AudioCodecOption.FDK_AAC); private set
    var fdkProfile by mutableStateOf(FdkAacProfile.LC); private set
    var rateMode by mutableStateOf(AudioRateMode.CBR); private set
    var bitrateKbps by mutableIntStateOf(128); private set
    var fdkVbrLevel by mutableIntStateOf(3); private set
    var replaceEnabled by mutableStateOf(false); private set
    var pickedAudio by mutableStateOf<PickedAudio?>(null); private set
    var isProbingAudio by mutableStateOf(false); private set

    var sampleRate by mutableStateOf<Int?>(48000); private set
    var useSoxr by mutableStateOf(true); private set
    var soxrPrecision by mutableIntStateOf(28); private set
    var soxrDither by mutableStateOf("default"); private set
    var soxrPhase by mutableIntStateOf(50); private set
    var soxrCutoff by mutableFloatStateOf(0.95f); private set
    var soxrCheby by mutableStateOf(false); private set
    var outputSampleFmt by mutableStateOf("fltp"); private set
    var channels by mutableStateOf<Int?>(null); private set

    var fdkAfterburner by mutableStateOf(true); private set
    var opusApplication by mutableStateOf("audio"); private set
    var opusCompressionLevel by mutableIntStateOf(10); private set
    var opusFrameDurationMs by mutableFloatStateOf(20f); private set
    var flacCompressionLevel by mutableIntStateOf(5); private set
    var padAudioToVideo by mutableStateOf(false); private set
    var allowDspOnLossless by mutableStateOf(false); private set

    var enableEq by mutableStateOf(false); private set
    var audioTuneProfile by mutableStateOf("signature"); private set
    var audioSourcePreset by mutableStateOf<String?>("signature"); private set
    var audioCustomParams by mutableStateOf<String?>(null); private set
    var dspConfig by mutableStateOf(AudioDspConfig()); private set

    private var baselineSnapshot: AudioBaselineSnapshot? = null
    private var launchAudioPicker: ((MediaPickerMode) -> Unit)? = null
    var activePickerMode by mutableStateOf<MediaPickerMode?>(null); private set

    init { baselineSnapshot = currentSnapshot() }

    val isMute: Boolean get() = selectedCodec == AudioCodecOption.MUTE
    val canToggleReplace: Boolean get() = !isMute
    val canEditAudioEngine: Boolean get() = !selectedCodec.isCopyOrMute
    val canEditAudioDsp: Boolean get() = canEditAudioEngine && (!selectedCodec.isLossless || allowDspOnLossless)
    val isHeV2ChannelsLocked: Boolean get() = selectedCodec == AudioCodecOption.FDK_AAC && fdkProfile == FdkAacProfile.HE_V2
    val effectiveChannels: Int? get() = if (isHeV2ChannelsLocked) 2 else channels
    val isMissingReplaceAudio: Boolean get() = replaceEnabled && !isMute && pickedAudio == null
    val isAudioCustom: Boolean get() = audioTuneProfile == "custom"
    val isAudioModifiedFromPreset: Boolean get() = isAudioCustom && audioSourcePreset != null
    val supportedRateModes: List<AudioRateMode> get() = when (selectedCodec) { AudioCodecOption.FDK_AAC -> listOf(AudioRateMode.CBR, AudioRateMode.VBR); AudioCodecOption.OPUS -> listOf(AudioRateMode.CBR, AudioRateMode.VBR, AudioRateMode.CVBR); else -> emptyList() }
    val showProfileRow: Boolean get() = selectedCodec == AudioCodecOption.FDK_AAC
    val showFdkVbrSelector: Boolean get() = selectedCodec == AudioCodecOption.FDK_AAC && rateMode == AudioRateMode.VBR
    val showBitrateRow: Boolean get() = !selectedCodec.isCopyOrMute && !selectedCodec.isLossless && !showFdkVbrSelector
    val availableBitratesKbps: List<Int> get() = if (selectedCodec == AudioCodecOption.FDK_AAC) fdkProfile.bitratesKbps else selectedCodec.bitratesKbps
    val resolvedFfmpegCodec: String get() = when (selectedCodec) { AudioCodecOption.FDK_AAC -> fdkProfile.ffmpegCodec; AudioCodecOption.MUTE -> "copy"; else -> selectedCodec.id }
    val resolvedAudioMode: String get() = when { isMute -> "mute"; replaceEnabled -> "replace"; selectedCodec == AudioCodecOption.COPY -> "copy"; else -> "encode" }
    val resolvedVbrMode: String? get() = when (selectedCodec) {
        AudioCodecOption.FDK_AAC -> if (rateMode == AudioRateMode.VBR) "$fdkVbrLevel" else null
        AudioCodecOption.OPUS -> when (rateMode) { AudioRateMode.CBR -> "off"; AudioRateMode.CVBR -> "constrained"; AudioRateMode.VBR -> "on" }
        else -> null
    }
    val attachedBadgeName: String? get() = if (replaceEnabled && !isMute) pickedAudio?.displayName else null

    fun resolvedAudioSourcePath() = if (replaceEnabled && !isMute) pickedAudio?.localPath else null
    fun resolvedSampleRateForConfig() = if (selectedCodec.isCopyOrMute) 48000 else (sampleRate ?: 48000)
    fun resolvedEnableEq() = canEditAudioDsp && enableEq
    fun resolvedPadAudioToVideo(videoDurationMs: Long) = padAudioToVideo && resolvedAudioMode == "replace" && selectedCodec != AudioCodecOption.COPY && videoDurationMs > 0L

    internal fun attachAudioPicker(launcher: (MediaPickerMode) -> Unit) { launchAudioPicker = launcher }
    fun openAudioPicker() { openAudioOnlyPicker() }
    fun openAudioOnlyPicker() { launchAudioPicker?.invoke(MediaPickerMode.AUDIO) }
    fun openVideoAudioPicker() { launchAudioPicker?.invoke(MediaPickerMode.VIDEO) }
    fun showMediaPickerSheet(mode: MediaPickerMode) { activePickerMode = mode }
    fun dismissMediaPickerSheet() { activePickerMode = null }
    private fun tick() = haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    private fun currentSnapshot() = AudioBaselineSnapshot(sampleRate, useSoxr, soxrPrecision, soxrDither, soxrPhase, soxrCutoff, soxrCheby, outputSampleFmt, channels, fdkAfterburner, opusApplication, opusCompressionLevel, opusFrameDurationMs, flacCompressionLevel, padAudioToVideo, allowDspOnLossless, enableEq, audioCustomParams?.trim()?.takeIf { it.isNotEmpty() }, dspConfig)
    private fun mutateDirty(block: () -> Unit) { block(); syncAudioDirty(); tick() }

    private fun syncAudioDirty() {
        val base = baselineSnapshot ?: run { audioTuneProfile = "custom"; return }
        audioTuneProfile = if (currentSnapshot().matches(base)) audioSourcePreset ?: audioTuneProfile else "custom"
    }

    internal fun handleAudioPicked(uri: Uri?) {
        if (uri == null) return; isProbingAudio = true
        scope.launch {
            val res = withContext(Dispatchers.IO) { AeroshiMediaHelper.importAndProbeAudio(context, uri) }; isProbingAudio = false
            res.onSuccess { pickedAudio = it; tick() }.onFailure { Toast.makeText(context, it.message ?: context.getString(R.string.toast_audio_read_failed), Toast.LENGTH_SHORT).show() }
        }
    }

    fun onReplaceToggle(enabled: Boolean) { if (canToggleReplace) { replaceEnabled = enabled; tick() } }
    fun clearPickedAudio() { pickedAudio = null; tick() }

    fun onSelectCodec(option: AudioCodecOption) {
        selectedCodec = option; if (option == AudioCodecOption.MUTE) replaceEnabled = false
        when (option) {
            AudioCodecOption.FDK_AAC -> { if (rateMode == AudioRateMode.CVBR) rateMode = AudioRateMode.CBR; bitrateKbps = snapNearest(bitrateKbps, fdkProfile.bitratesKbps, fdkProfile.defaultBitrateKbps) }
            AudioCodecOption.OPUS -> { if (rateMode !in supportedRateModes) rateMode = AudioRateMode.VBR; bitrateKbps = snapNearest(bitrateKbps, option.bitratesKbps, option.defaultBitrateKbps) }
            else -> { rateMode = AudioRateMode.CBR; if (option.bitratesKbps.isNotEmpty()) bitrateKbps = snapNearest(bitrateKbps, option.bitratesKbps, option.defaultBitrateKbps) }
        }
        tick()
    }

    fun onSelectFdkProfile(profile: FdkAacProfile) { fdkProfile = profile; bitrateKbps = profile.defaultBitrateKbps; tick() }
    fun onSelectRateMode(mode: AudioRateMode) { if (mode in supportedRateModes) { rateMode = mode; tick() } }
    fun onSelectBitrate(kbps: Int) { bitrateKbps = kbps; tick() }
    fun onSelectFdkVbrLevel(level: Int) { fdkVbrLevel = level.coerceIn(1, 5); tick() }

    fun onSelectSampleRate(rate: Int?) = mutateDirty { sampleRate = rate }
    fun onUseSoxrToggle(enabled: Boolean) = mutateDirty { useSoxr = enabled }
    fun onSelectSoxrPrecision(bits: Int) { if (bits in SOXR_PRECISIONS) mutateDirty { soxrPrecision = bits } }
    fun onSelectSoxrDither(method: String) = mutateDirty { soxrDither = method }
    fun onSelectSoxrPhase(phase: Int) = mutateDirty { soxrPhase = phase.coerceIn(0, 100) }
    fun onSoxrCutoffChange(cutoff: Float) = mutateDirty { soxrCutoff = cutoff.coerceIn(0.80f, 0.99f) }
    fun onSoxrChebyToggle(enabled: Boolean) = mutateDirty { soxrCheby = enabled }
    fun onSelectOutputSampleFmt(fmt: String) { if (fmt in AUDIO_SAMPLE_FMTS) mutateDirty { outputSampleFmt = fmt } }
    fun onSelectChannels(ch: Int?) { if (!isHeV2ChannelsLocked) mutateDirty { channels = ch } }
    fun onFdkAfterburnerToggle(enabled: Boolean) = mutateDirty { fdkAfterburner = enabled }
    fun onSelectOpusApplication(app: String) { if (app in OPUS_APPS) mutateDirty { opusApplication = app } }
    fun onOpusCompressionChange(level: Int) = mutateDirty { opusCompressionLevel = level.coerceIn(0, 10) }
    fun onSelectOpusFrameDuration(ms: Float) { if (ms in OPUS_FRAME_DURATIONS) mutateDirty { opusFrameDurationMs = ms } }
    fun onFlacCompressionChange(level: Int) = mutateDirty { flacCompressionLevel = level.coerceIn(0, 12) }
    fun onPadAudioToggle(enabled: Boolean) = mutateDirty { padAudioToVideo = enabled }
    fun onAllowDspOnLosslessToggle(enabled: Boolean) = mutateDirty { allowDspOnLossless = enabled }
    fun onEnableEqToggle(enabled: Boolean) = mutateDirty { enableEq = enabled }
    fun onAudioCustomParamsChange(params: String?) = mutateDirty { audioCustomParams = params }
    fun onUpdateDsp(transform: (AudioDspConfig) -> AudioDspConfig) = mutateDirty { dspConfig = transform(dspConfig) }

    fun onSelectAudioPresetProfile(profileId: String) {
        val norm = profileId.trim().lowercase(Locale.ROOT).ifEmpty { "signature" }; audioTuneProfile = norm
        if (norm != "custom") { audioSourcePreset = norm; opusApplication = if (norm == "vocal") "voip" else "audio"; enableEq = norm != "balanced"; audioCustomParams = null; baselineSnapshot = currentSnapshot() }
        tick()
    }

    fun resetAudioToSourcePreset() {
        val b = baselineSnapshot ?: return
        sampleRate = b.sampleRate; useSoxr = b.useSoxr; soxrPrecision = b.soxrPrecision; soxrDither = b.soxrDither; soxrPhase = b.soxrPhase; soxrCutoff = b.soxrCutoff; soxrCheby = b.soxrCheby
        outputSampleFmt = b.outputSampleFmt; channels = b.channels; fdkAfterburner = b.fdkAfterburner; opusApplication = b.opusApplication; opusCompressionLevel = b.opusCompressionLevel
        opusFrameDurationMs = b.opusFrameDurationMs; flacCompressionLevel = b.flacCompressionLevel; padAudioToVideo = b.padAudioToVideo; allowDspOnLossless = b.allowDspOnLossless
        enableEq = b.enableEq; audioCustomParams = b.audioCustomParams; dspConfig = b.dspConfig; audioTuneProfile = audioSourcePreset ?: "signature"; tick()
    }

    fun applyFromPreset(rawCodec: String, rawBitrateKbps: Int, rawVbrLevel: Int? = null, rawSampleRate: Int? = null, rawUseSoxr: Boolean? = null, rawEnableEq: Boolean? = null, rawAudioTuneProfile: String? = null, rawAudioCustomParams: String? = null, forceApply: Boolean = false) {
        if (isAudioCustom && !forceApply) return; applyCodecAndProfile(rawCodec)
        rateMode = when { selectedCodec == AudioCodecOption.FDK_AAC && rawVbrLevel != null -> { fdkVbrLevel = rawVbrLevel.coerceIn(1, 5); AudioRateMode.VBR }; selectedCodec == AudioCodecOption.OPUS -> AudioRateMode.VBR; else -> AudioRateMode.CBR }
        if (availableBitratesKbps.isNotEmpty()) bitrateKbps = snapNearest(rawBitrateKbps, availableBitratesKbps, selectedCodec.defaultBitrateKbps)
        if (rawSampleRate != null && rawSampleRate > 0) sampleRate = rawSampleRate; if (rawUseSoxr != null) useSoxr = rawUseSoxr; if (rawEnableEq != null) enableEq = rawEnableEq; if (rawAudioCustomParams != null) audioCustomParams = rawAudioCustomParams
        rawAudioTuneProfile?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }?.let { norm -> audioTuneProfile = norm; if (norm != "custom") { audioSourcePreset = norm; baselineSnapshot = currentSnapshot() } }
    }

    fun applyFullSnapshot(audioMode: String, rawCodec: String, rawBitrateKbps: Int?, rawVbrMode: String?, rawSampleRate: Int, rawUseSoxr: Boolean, rawEnableEq: Boolean, rawAudioTuneProfile: String, rawAudioCustomParams: String?, rawPadAudioToVideo: Boolean, rawAudioSourcePreset: String? = null) {
        val m = audioMode.trim().lowercase(Locale.ROOT)
        when (m) { "mute" -> { selectedCodec = AudioCodecOption.MUTE; replaceEnabled = false; pickedAudio = null }; "replace" -> { replaceEnabled = true; pickedAudio = null; applyCodecAndProfile(rawCodec) }; "copy" -> { selectedCodec = AudioCodecOption.COPY; replaceEnabled = false; pickedAudio = null }; else -> { replaceEnabled = false; pickedAudio = null; applyCodecAndProfile(rawCodec) } }
        when (selectedCodec) {
            AudioCodecOption.FDK_AAC -> { val lvl = rawVbrMode?.trim()?.toIntOrNull(); if (lvl != null && lvl in 1..5) { rateMode = AudioRateMode.VBR; fdkVbrLevel = lvl } else rateMode = AudioRateMode.CBR }
            AudioCodecOption.OPUS -> rateMode = when (rawVbrMode?.trim()?.lowercase(Locale.ROOT)) { "off" -> AudioRateMode.CBR; "constrained" -> AudioRateMode.CVBR; else -> AudioRateMode.VBR }
            else -> rateMode = AudioRateMode.CBR
        }
        if (availableBitratesKbps.isNotEmpty() && rawBitrateKbps != null) bitrateKbps = snapNearest(rawBitrateKbps, availableBitratesKbps, selectedCodec.defaultBitrateKbps)
        sampleRate = if (rawSampleRate > 0) rawSampleRate else null; useSoxr = rawUseSoxr; enableEq = rawEnableEq; padAudioToVideo = rawPadAudioToVideo
        audioCustomParams = rawAudioCustomParams?.trim()?.takeIf { it.isNotEmpty() }
        val p = rawAudioTuneProfile.trim().lowercase(Locale.ROOT).ifEmpty { "custom" }; audioTuneProfile = p
        audioSourcePreset = rawAudioSourcePreset?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() } ?: p.takeIf { it != "custom" }
        baselineSnapshot = if (p != "custom") currentSnapshot() else null
    }

    fun applyFromInputCodec(rawCodec: String?, preserveCustom: Boolean = false) {
        if (preserveCustom || isAudioCustom) return
        val n = rawCodec?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (n.isEmpty() || n in setOf("none", "mute", "no_audio")) { selectedCodec = AudioCodecOption.MUTE; replaceEnabled = false; return }
        when (n) {
            "aac_he", "libfdk_aac_he", "fdk_aac_he", "he-aac", "he_aac" -> setFdk(FdkAacProfile.HE)
            "aac_he_v2", "libfdk_aac_hev2", "fdk_aac_hev2", "he-aacv2", "he_aac_v2" -> setFdk(FdkAacProfile.HE_V2)
            "libfdk_xhe_aac", "xhe_aac", "usac" -> selectAuto(AudioCodecOption.XHE_AAC, AudioRateMode.CBR)
            "opus", "libopus" -> selectAuto(AudioCodecOption.OPUS, AudioRateMode.VBR)
            "ac3", "a52" -> selectAuto(AudioCodecOption.AC3, AudioRateMode.CBR); "eac3", "ec3", "ec-3" -> selectAuto(AudioCodecOption.EAC3, AudioRateMode.CBR)
            "flac" -> selectAuto(AudioCodecOption.FLAC, AudioRateMode.CBR); "alac" -> selectAuto(AudioCodecOption.ALAC, AudioRateMode.CBR)
            "pcm_s24le", "pcm_s24be", "pcm24", "wav24" -> selectAuto(AudioCodecOption.PCM_S24, AudioRateMode.CBR)
            "pcm_f32le", "pcm_f32be", "pcm32f", "wav32f" -> selectAuto(AudioCodecOption.PCM_F32, AudioRateMode.CBR)
            else -> if (n.startsWith("pcm") || n == "raw" || n == "wav") selectAuto(AudioCodecOption.PCM_S16, AudioRateMode.CBR) else setFdk(FdkAacProfile.LC)
        }
        if (selectedCodec.isLossless && !allowDspOnLossless) enableEq = false
    }

    private fun applyCodecAndProfile(raw: String) { val n = raw.trim().lowercase(Locale.ROOT); selectedCodec = AudioCodecOption.fromRawCodec(n); fdkProfile = when (n) { "libfdk_aac_he", "fdk_aac_he", "aac_he" -> FdkAacProfile.HE; "libfdk_aac_hev2", "fdk_aac_hev2", "aac_he_v2" -> FdkAacProfile.HE_V2; else -> FdkAacProfile.LC } }
    private fun setFdk(p: FdkAacProfile) { selectedCodec = AudioCodecOption.FDK_AAC; fdkProfile = p; rateMode = AudioRateMode.CBR; bitrateKbps = p.defaultBitrateKbps }
    private fun selectAuto(o: AudioCodecOption, m: AudioRateMode) { selectedCodec = o; rateMode = m; if (o.bitratesKbps.isNotEmpty()) bitrateKbps = o.defaultBitrateKbps }
    fun containerWarning(containerExt: String) = containerWarningInfo(containerExt, null)?.message

    fun containerWarningInfo(containerExt: String, videoCodecId: String? = null): ContainerWarningInfo? {
        if (isMute) return null
        val ext = containerExt.trim().trimStart('.').lowercase(Locale.ROOT)
        val isCopyRep = selectedCodec == AudioCodecOption.COPY && replaceEnabled && pickedAudio != null
        val raw = when { isCopyRep -> pickedAudio!!.codec.lowercase(Locale.ROOT); selectedCodec == AudioCodecOption.COPY -> return null; else -> resolvedFfmpegCodec.lowercase(Locale.ROOT) }
        val lbl = if (isCopyRep) "Replaced ${raw.uppercase(Locale.ROOT)} copy" else selectedCodec.label
        val pcm = raw.startsWith("pcm") || raw in setOf("wav", "raw"); val opus = raw.contains("opus"); val vorbis = raw.contains("vorbis"); val flac = raw.contains("flac"); val alac = raw.contains("alac")
        val vp9Av1 = videoCodecId?.lowercase(Locale.ROOT)?.let { "vp9" in it || "av1" in it } == true
        return when (ext) {
            "mkv" -> null
            "mp4" -> when { pcm -> ContainerWarningInfo("$lbl is not supported in .mp4. Switch to MOV or re-encode.", "mov"); vorbis -> ContainerWarningInfo("$lbl may fail in .mp4. Switch to MKV or re-encode.", "mkv"); opus -> ContainerWarningInfo("$lbl in .mp4 has limited compatibility. Switch to ${if (vp9Av1) "WEBM" else "MKV"}.", if (vp9Av1) "webm" else "mkv"); else -> validateAudioForContainer(raw, ext)?.let { ContainerWarningInfo(it, "mkv") } }
            "m4v" -> when { pcm -> ContainerWarningInfo("$lbl is not supported in .m4v. Switch to MOV or re-encode.", "mov"); opus || vorbis || flac -> ContainerWarningInfo("$lbl is not standard in .m4v. Switch to MKV or re-encode.", "mkv"); else -> validateAudioForContainer(raw, ext)?.let { ContainerWarningInfo(it, "mkv") } }
            "mov" -> if (opus || vorbis || flac) ContainerWarningInfo("$lbl is not supported in .mov. Switch to MKV or re-encode.", "mkv") else null
            "webm" -> if (!opus && !vorbis) ContainerWarningInfo("$lbl is not supported in .webm. Switch to MKV or use Opus.", "mkv") else null
            "ts" -> when { pcm || alac -> ContainerWarningInfo("$lbl is not supported in .ts. Switch to MOV or MKV.", "mov"); opus || vorbis || flac -> ContainerWarningInfo("$lbl is not supported in .ts. Switch to MKV or use AAC/AC3.", "mkv"); else -> null }
            "m2ts" -> if (opus || vorbis || flac || alac) ContainerWarningInfo("$lbl is not supported in .m2ts. Switch to MKV or use AC3/AAC/PCM.", "mkv") else null
            "mxf" -> when { !pcm -> ContainerWarningInfo(".mxf requires PCM audio at 48 kHz. Switch to MKV or select PCM.", "mkv"); sampleRate != null && sampleRate != 48000 -> ContainerWarningInfo(".mxf requires 48 kHz PCM. Switch to MOV for other sample rates.", "mov"); else -> null }
            else -> validateAudioForContainer(raw, ext)?.let { ContainerWarningInfo(it, "mkv") }
        }
    }

    private fun snapNearest(target: Int, options: List<Int>, fallback: Int) = if (options.isEmpty() || target <= 0) fallback else options.minByOrNull { abs(it - target) } ?: fallback
    companion object { val SOXR_PRECISIONS = listOf(16, 20, 24, 28, 33); val AUDIO_SAMPLE_FMTS = listOf("fltp", "s16", "s24", "s32"); val OPUS_APPS = listOf("audio", "voip", "lowdelay"); val OPUS_FRAME_DURATIONS = listOf(2.5f, 5f, 10f, 20f, 40f, 60f) }
}

@Composable
fun rememberAudioTrackState(): AudioTrackState {
    val ctx = LocalContext.current; val hap = LocalHapticFeedback.current; val scope = rememberCoroutineScope()
    val state = remember(ctx, hap, scope) { AudioTrackState(ctx, hap, scope) }
    var pendingMode by remember { mutableStateOf<MediaPickerMode?>(null) }
    var browseMode by remember { mutableStateOf(MediaPickerMode.AUDIO) }

    val fallbackPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { state.handleAudioPicked(it) }
    val permLauncher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { results ->
        val mode = pendingMode
        pendingMode = null
        if (mode != null) {
            if (results.values.all { it }) {
                state.showMediaPickerSheet(mode)
            } else {
                Toast.makeText(ctx, ctx.getString(R.string.picker_perm_denied), Toast.LENGTH_SHORT).show()
                browseMode = mode
                fallbackPicker.launch(if (mode == MediaPickerMode.VIDEO) arrayOf("video/*") else arrayOf("audio/*"))
            }
        }
    }

    SideEffect {
        state.attachAudioPicker { mode ->
            if (AeroshiMediaPickerHelper.hasPermission(ctx, mode)) {
                state.showMediaPickerSheet(mode)
            } else {
                pendingMode = mode
                permLauncher.launch(AeroshiMediaPickerHelper.requiredPermissionsFor(mode))
            }
        }
    }

    state.activePickerMode?.let { mode ->
        AeroshiMediaPickerSheet(
            mode = mode,
            onSelect = { item ->
                state.dismissMediaPickerSheet()
                state.handleAudioPicked(item.contentUri)
            },
            onBrowseFiles = {
                browseMode = mode
                fallbackPicker.launch(if (mode == MediaPickerMode.VIDEO) arrayOf("video/*") else arrayOf("audio/*"))
            },
            onDismiss = { state.dismissMediaPickerSheet() },
        )
    }

    return state
}

private data class VideoPresetSnapshot(
    val shortSide: Int?, val customWidth: Int?, val customHeight: Int?, val rateControl: VideoRateControlMode, val crf: Int, val videoBitrateKbps: Int, val precisionPass: Boolean,
    val targetFps: Int?, val encoderPreset: String, val pixFmt: String, val gopSize: Int?, val keyintMin: Int?, val useMinterpolate: Boolean, val fixCfrSetpts: Boolean,
    val colorBt709: Boolean, val colorRange: String, val customParams: String?, val mp4MovflagsMode: String, val stripMetadata: Boolean, val title: String?,
)

@Stable
class OneGeneralState(private val context: Context, private val haptic: HapticFeedback, val oneTopState: OneTopState, val audio: AudioTrackState, val codecReport: DeviceCodecReport) {
    var videoCodec by mutableStateOf(VideoCodecSpec.H265); private set; var shortSide by mutableStateOf<Int?>(null); private set
    var customWidth by mutableStateOf<Int?>(null); private set; var customHeight by mutableStateOf<Int?>(null); private set
    var rateControl by mutableStateOf(VideoRateControlMode.CRF); private set; var crf by mutableIntStateOf(VideoCodecSpec.H265.defaultCrf); private set
    var videoBitrateKbps by mutableIntStateOf(VideoCodecSpec.H265.defaultBitrateKbps); private set; var precisionPass by mutableStateOf(false); private set
    var targetFps by mutableStateOf<Int?>(null); private set; var encoderPreset by mutableStateOf(VideoCodecSpec.H265.defaultSpeed); private set
    var pixFmt by mutableStateOf(VideoCodecSpec.H265.defaultPixFmt); private set; var gopSize by mutableStateOf<Int?>(null); private set
    var keyintMin by mutableStateOf<Int?>(null); private set; var useMinterpolate by mutableStateOf(false); private set
    var fixCfrSetpts by mutableStateOf(false); private set; var colorBt709 by mutableStateOf(true); private set
    var colorRange by mutableStateOf("tv"); private set; var tuneProfile by mutableStateOf("signature"); private set
    var customParams by mutableStateOf<String?>(null); private set; var outputExt by mutableStateOf("mp4"); private set
    var mp4MovflagsMode by mutableStateOf("faststart"); private set; var stripMetadata by mutableStateOf(true); private set; var title by mutableStateOf<String?>(null); private set
    var activeConfigName by mutableStateOf("Signature"); private set; var sourcePresetId by mutableStateOf<String?>("signature"); private set
    var sourcePresetName by mutableStateOf<String?>("Signature"); private set; var hasImportedSnapshot by mutableStateOf(false); private set

    private var baselineSnapshot: VideoPresetSnapshot? = null
    private var importedParamsEnabled: Boolean? = null
    internal var lastPresetEffectKey: Pair<Int, Boolean>? = null
    private var outputConfigMatchesSourcePreset by mutableStateOf(true)
    internal var advancedState: OneAdvancedState? = null

    internal fun attachAdvancedState(adv: OneAdvancedState) {
        advancedState = adv
    }

    val hasVideo: Boolean get() = oneTopState.pickedVideo != null
    val controlsEnabled: Boolean get() = !oneTopState.isCompressing
    val isVideoCopy: Boolean get() = videoCodec.isCopy
    val isCustom: Boolean get() = tuneProfile == "custom"
    val isModifiedFromPreset: Boolean get() = isCustom && sourcePresetName != null
    val canResetToSource: Boolean get() = isCustom && ((sourcePresetId != null && oneTopState.presets.any { it.tuneProfile == sourcePresetId }) || baselineSnapshot != null)
    val activeHwCapability: HardwareCodecCapability? get() = if (videoCodec.isHw) codecReport.getHwEncoder(videoCodec.id) else null
    val availableRateControlModes: List<VideoRateControlMode> get() = if (videoCodec.isHw) listOf(VideoRateControlMode.VBR, VideoRateControlMode.CBR) else VideoRateControlMode.entries
    val showPrecisionPass: Boolean get() = rateControl == VideoRateControlMode.VBR && videoCodec.supportsTwoPassVbr
    val bitrateRangeKbps: IntRange get() = activeHwCapability?.let { val lo = it.minBitrateKbps.coerceAtLeast(50); lo..it.maxBitrateKbps.coerceAtLeast(lo) } ?: 200..50_000

    fun isHwCodecSupported(spec: VideoCodecSpec) = !spec.isHw || codecReport.isHwEncoderSupported(spec.id)
    fun isResolutionSupported(targetShortSide: Int?): Boolean {
        val hw = activeHwCapability ?: return true; if (targetShortSide != null) return hw.supportedFpsForShortSide(targetShortSide).isNotEmpty()
        val p = oneTopState.pickedVideo?.probe ?: return true; if (p.width <= 0 || p.height <= 0) return true
        val fits = (p.width <= hw.maxWidth && p.height <= hw.maxHeight) || (p.height <= hw.maxWidth && p.width <= hw.maxHeight)
        val b = snapUpToAllowedBucket(min(p.width, p.height)); return fits && b != null && hw.supportedFpsForShortSide(b).isNotEmpty()
    }
    fun isFpsSupported(fps: Int?): Boolean {
        if (activeHwCapability == null) return true
        // Abaikan batas FPS konservatif dari MediaCodecInfo; bila driver menolak saat runtime, fallback otomatis ke CPU
        return true
    }
    fun maxFpsForCurrentHwResolution() = activeHwCapability?.let { hw -> resolveEffectiveShortSideBucket(hw)?.let { hw.maxFpsForShortSide(it) } }

    private fun tick() = haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    private fun currentSnapshot() = VideoPresetSnapshot(shortSide, customWidth, customHeight, rateControl, crf, videoBitrateKbps, precisionPass, targetFps, encoderPreset, pixFmt, gopSize, keyintMin, useMinterpolate, fixCfrSetpts, colorBt709, colorRange, customParams?.trim()?.takeIf { it.isNotEmpty() }, mp4MovflagsMode, stripMetadata, title?.trim()?.takeIf { it.isNotEmpty() })
    private fun mutateDirty(block: () -> Unit) { block(); syncDirtyState(); tick() }

    internal fun syncDirtyState() {
        val base = baselineSnapshot ?: run {
            tuneProfile = "custom"
            activeConfigName = "Custom"
            return
        }

        if (currentSnapshot() == base && outputConfigMatchesSourcePreset) {
            val id = sourcePresetId
            val name = sourcePresetName

            if (id != null && name != null) {
                tuneProfile = id
                activeConfigName = name
            }
        } else {
            tuneProfile = "custom"
            activeConfigName = "Custom"
        }
    }

    internal fun setOutputConfigMatchesSourcePreset(matches: Boolean) {
        outputConfigMatchesSourcePreset = matches
        syncDirtyState()
    }

    internal fun markCustomIfNeeded() {
        tuneProfile = "custom"
        activeConfigName = "Custom"
    }

    fun onSelectVideoCodec(spec: VideoCodecSpec) {
        if (!isHwCodecSupported(spec)) return; videoCodec = spec
        if (!spec.isCopy) {
            if (oneTopState.presetsEnabled && !isCustom) {
                val p = oneTopState.activePreset; val t = p.tuningFor(spec)
                encoderPreset = if (spec.isHw) "auto" else if (spec.speedOptions.contains(t.encoderPreset)) t.encoderPreset else spec.defaultSpeed
                crf = t.crf.coerceIn(spec.crfMin, spec.crfMax); pixFmt = t.pixFmt; tuneProfile = p.tuneProfile; activeConfigName = p.title; sourcePresetId = p.tuneProfile; sourcePresetName = p.title; importedParamsEnabled = null; baselineSnapshot = currentSnapshot()
            } else { encoderPreset = spec.defaultSpeed; crf = spec.defaultCrf.coerceIn(spec.crfMin, spec.crfMax); pixFmt = spec.defaultPixFmt; if (isCustom) activeConfigName = "Custom" }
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

    fun onSelectResolution(value: Int?) { if (isResolutionSupported(value)) mutateDirty { shortSide = value; if (value != null) { customWidth = null; customHeight = null }; enforceHwFpsOnly() } }
    fun onCustomDimensionsChange(w: Int?, h: Int?) { customWidth = w; customHeight = h; if (w != null && h != null) shortSide = null; syncDirtyState() }
    fun onSelectRateControl(mode: VideoRateControlMode) = mutateDirty { rateControl = mode; if (mode != VideoRateControlMode.VBR) precisionPass = false }
    fun onCrfChange(newCrf: Int) { crf = newCrf.coerceIn(videoCodec.crfMin, videoCodec.crfMax); syncDirtyState() }
    fun onVideoBitrateChange(newKbps: Int) { videoBitrateKbps = newKbps.coerceIn(bitrateRangeKbps.first, bitrateRangeKbps.last); syncDirtyState() }
    fun onPrecisionPassToggle(enabled: Boolean) = mutateDirty { precisionPass = enabled }
    fun onSelectFps(fps: Int?) { if (isFpsSupported(fps)) mutateDirty { targetFps = fps } }
    fun onSelectSpeed(speed: String) = mutateDirty { encoderPreset = speed }
    fun onSelectPixFmt(fmt: String) = mutateDirty { pixFmt = if (videoCodec.isHw) if ("10" in fmt && activeHwCapability?.supports10Bit == true) "p010le" else "nv12" else fmt }
    fun onGopSizeChange(gop: Int?) { val c = gop?.coerceIn(1, MAX_MANUAL_GOP); gopSize = c; keyintMin = c?.let { keyintMin?.coerceIn(1, it) }; syncDirtyState() }
    fun onKeyintMinChange(minKey: Int?) { keyintMin = gopSize?.let { g -> minKey?.coerceIn(1, g) }; syncDirtyState() }
    fun onMinterpolateToggle(enabled: Boolean) = mutateDirty { useMinterpolate = enabled }
    fun onFixCfrSetptsToggle(enabled: Boolean) = mutateDirty { fixCfrSetpts = enabled }
    fun onColorBt709Toggle(enabled: Boolean) = mutateDirty { colorBt709 = enabled }
    fun onSelectColorRange(range: String) { if (range in setOf("keep", "tv", "pc")) mutateDirty { colorRange = range } }
    fun onCustomParamsChange(params: String?) { customParams = params; syncDirtyState() }
    fun onSelectOutputExt(ext: String) { val n = ext.trim().trimStart('.').lowercase(Locale.ROOT); if (n in MODERN_VIDEO_CONTAINERS) { outputExt = n; tick() } }
    fun onSelectMp4MovflagsMode(mode: String) { if (mode in MP4_MOVFLAGS_MODES) mutateDirty { mp4MovflagsMode = mode } }
    fun onStripMetadataToggle(enabled: Boolean) = mutateDirty { stripMetadata = enabled }
    fun onTitleChange(newTitle: String?) { title = newTitle; syncDirtyState() }
    fun onSwitchContainerTo(ext: String) = onSelectOutputExt(ext)
    fun onSwitchContainerToMkv() = onSwitchContainerTo("mkv")

    fun resetToSourcePreset() {
        val id = sourcePresetId; val matched = id?.let { k -> oneTopState.presets.firstOrNull { it.tuneProfile == k } }
        if (matched != null) { hasImportedSnapshot = false; applyPreset(matched); tick(); return }
        val b = baselineSnapshot ?: return
        shortSide = b.shortSide; customWidth = b.customWidth; customHeight = b.customHeight; rateControl = b.rateControl; crf = b.crf; videoBitrateKbps = b.videoBitrateKbps; precisionPass = b.precisionPass
        targetFps = b.targetFps; encoderPreset = b.encoderPreset; pixFmt = b.pixFmt; gopSize = b.gopSize; keyintMin = b.keyintMin; useMinterpolate = b.useMinterpolate; fixCfrSetpts = b.fixCfrSetpts
        colorBt709 = b.colorBt709; colorRange = b.colorRange; customParams = b.customParams; mp4MovflagsMode = b.mp4MovflagsMode; stripMetadata = b.stripMetadata; title = b.title
        tuneProfile = id ?: "signature"; activeConfigName = sourcePresetName ?: "Signature"; tick()
    }

    fun applyPreset(preset: VideoPresetTemplate) {
        hasImportedSnapshot = false; activeConfigName = preset.title; sourcePresetId = preset.tuneProfile; sourcePresetName = preset.title; tuneProfile = preset.tuneProfile
        if (videoCodec.isCopy) { baselineSnapshot = currentSnapshot(); advancedState?.applyPresetDefaults(preset.tuneProfile, preset.gopSize); return }
        val t = preset.tuningFor(videoCodec)
        rateControl = when (preset.rateControl.trim().lowercase(Locale.ROOT)) { "vbr" -> VideoRateControlMode.VBR; "cbr" -> VideoRateControlMode.CBR; else -> VideoRateControlMode.CRF }
        crf = t.crf.coerceIn(videoCodec.crfMin, videoCodec.crfMax); videoBitrateKbps = (preset.videoBitrateKbps?.takeIf { it > 0 } ?: videoCodec.defaultBitrateKbps).coerceIn(bitrateRangeKbps.first, bitrateRangeKbps.last)
        encoderPreset = if (videoCodec.isHw) "auto" else if (videoCodec.speedOptions.contains(t.encoderPreset)) t.encoderPreset else videoCodec.defaultSpeed
        pixFmt = t.pixFmt; gopSize = preset.gopSize; keyintMin = preset.keyintMin; useMinterpolate = false; fixCfrSetpts = false; colorBt709 = true; colorRange = preset.colorRange
        customParams = null; customWidth = null; customHeight = null; precisionPass = false; mp4MovflagsMode = "faststart"; stripMetadata = true; title = null; importedParamsEnabled = null
        enforceHwLimits(); baselineSnapshot = currentSnapshot()
        audio.onSelectAudioPresetProfile(preset.tuneProfile)
        advancedState?.applyPresetDefaults(preset.tuneProfile, preset.gopSize)
    }

    fun applyFullSnapshot(config: PresetConfig, snapshotOutputExt: String? = null, snapshotSourcePreset: String? = null, snapshotMp4Movflags: String? = null): String? {
        val req = VideoCodecSpec.fromId(config.videoCodec)
        val warn = if (req.isHw && !isHwCodecSupported(req)) { val fb = VideoCodecSpec.swFallbackFor(req); videoCodec = fb; "${req.label} is unavailable on this device. Switched to ${fb.label}." } else { videoCodec = req; null }
        rateControl = when (config.rateControl.trim().lowercase(Locale.ROOT)) { "vbr" -> VideoRateControlMode.VBR; "cbr" -> VideoRateControlMode.CBR; else -> VideoRateControlMode.CRF }
        crf = (config.crf ?: videoCodec.defaultCrf).coerceIn(videoCodec.crfMin, videoCodec.crfMax)
        videoBitrateKbps = (config.videoBitrateKbps?.takeIf { it > 0 } ?: videoCodec.defaultBitrateKbps).coerceIn(bitrateRangeKbps.first, bitrateRangeKbps.last)
        encoderPreset = when { videoCodec.isHw -> "auto"; config.encoderPreset != null && videoCodec.speedOptions.contains(config.encoderPreset) -> config.encoderPreset; else -> videoCodec.defaultSpeed }
        pixFmt = config.pixFmt?.takeIf { it.isNotBlank() } ?: videoCodec.defaultPixFmt; shortSide = config.shortSide; customWidth = config.width; customHeight = config.height; targetFps = config.targetFps
        gopSize = config.gopSize?.coerceIn(1, MAX_MANUAL_GOP); keyintMin = gopSize?.let { g -> config.keyintMin?.coerceIn(1, g) }; useMinterpolate = config.useMinterpolate; fixCfrSetpts = config.fixCfrSetpts
        colorBt709 = config.colorBt709; colorRange = config.colorRange.ifBlank { "tv" }; customParams = config.customParams?.trim()?.takeIf { it.isNotEmpty() }
        precisionPass = config.twoPass && videoCodec.supportsTwoPassVbr && rateControl == VideoRateControlMode.VBR; stripMetadata = config.stripMetadata; title = config.title?.trim()?.takeIf { it.isNotEmpty() }
        (snapshotOutputExt ?: config.outputExt)?.trim()?.trimStart('.')?.lowercase(Locale.ROOT)?.takeIf { it in MODERN_VIDEO_CONTAINERS }?.let { outputExt = it }
        snapshotMp4Movflags?.takeIf { it in MP4_MOVFLAGS_MODES }?.let { mp4MovflagsMode = it }; importedParamsEnabled = config.paramsEnabled
        audio.applyFullSnapshot(config.audioMode, config.audioCodec, config.audioBitrateKbps, config.audioVbrMode, config.sampleRate ?: 0, config.useSoxr, config.enableEq, config.audioTuneProfile ?: "custom", config.audioCustomParams, config.padAudioToVideo)
        val src = (snapshotSourcePreset ?: config.sourcePreset)?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }
        tuneProfile = config.tuneProfile?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() } ?: "custom"; activeConfigName = config.name.ifBlank { "Custom" }
        sourcePresetId = src ?: tuneProfile.takeIf { it != "custom" }; sourcePresetName = sourcePresetId?.replaceFirstChar { it.uppercase(Locale.ROOT) }
        baselineSnapshot = if (tuneProfile != "custom") currentSnapshot() else null; hasImportedSnapshot = true; lastPresetEffectKey = oneTopState.activePresetIndex to oneTopState.presetsEnabled
        if (videoCodec.isHw) enforceHwLimits(); return warn
    }

    fun onPresetsDisabled() { if (!isCustom && !hasImportedSnapshot) { activeConfigName = "Manual"; sourcePresetId = null; sourcePresetName = null; baselineSnapshot = null; gopSize = null; keyintMin = null } }

    internal fun onVideoPickedChanged() {
        val p = oneTopState.pickedVideo?.probe ?: return
        val keep = isCustom || hasImportedSnapshot
        if (!oneTopState.presetsEnabled && !keep) applyFromInputProbe(p) else if (keep) audio.applyFromInputCodec(p.audioCodec, preserveCustom = true)
        enforceHwLimits()
    }

    private fun applyFromInputProbe(p: MediaProbe) {
        val s = VideoCodecSpec.fromInputCodec(p.videoCodec); videoCodec = s; rateControl = VideoRateControlMode.CRF; crf = s.defaultCrf.coerceIn(s.crfMin, s.crfMax)
        videoBitrateKbps = s.defaultBitrateKbps.coerceIn(bitrateRangeKbps.first, bitrateRangeKbps.last); encoderPreset = s.defaultSpeed; pixFmt = s.defaultPixFmt; precisionPass = false
        shortSide = null; customWidth = null; customHeight = null; targetFps = null; gopSize = null; keyintMin = null; useMinterpolate = false; fixCfrSetpts = false
        colorBt709 = true; colorRange = "tv"; tuneProfile = "signature"; customParams = null; outputExt = s.defaultExt; activeConfigName = "Input Match"; sourcePresetId = null; sourcePresetName = null; baselineSnapshot = null
        audio.applyFromInputCodec(p.audioCodec, preserveCustom = audio.isAudioCustom)
        advancedState?.applyPresetDefaults("signature", null)
    }

    private fun enforceHwLimits() {
        val hw = activeHwCapability ?: return; if (rateControl == VideoRateControlMode.CRF) rateControl = VideoRateControlMode.VBR
        pixFmt = if ("10" in pixFmt && hw.supports10Bit) "p010le" else "nv12"; videoBitrateKbps = videoBitrateKbps.coerceIn(bitrateRangeKbps.first, bitrateRangeKbps.last)
        if (!isResolutionSupported(shortSide)) { val ps = oneTopState.pickedVideo?.probe?.let { min(it.width, it.height) }; shortSide = hw.supportedShortSides.filter { ps == null || ps <= 0 || it <= ps }.maxOrNull() ?: hw.supportedShortSides.firstOrNull() }
        enforceHwFpsOnly()
    }

    private fun enforceHwFpsOnly() {
        val hw = activeHwCapability ?: return; if (isFpsSupported(targetFps)) return
        val allowed = resolveEffectiveShortSideBucket(hw)?.let { hw.supportedFpsForShortSide(it) }.orEmpty(); if (allowed.isEmpty()) return
        val desired = targetFps ?: oneTopState.pickedVideo?.probe?.fps?.roundToInt() ?: 30; targetFps = allowed.filter { it <= desired }.maxOrNull() ?: allowed.first()
    }

    private fun resolveEffectiveShortSideBucket(hw: HardwareCodecCapability) = shortSide ?: run { val p = oneTopState.pickedVideo?.probe; if (p != null && p.width > 0 && p.height > 0) snapUpToAllowedBucket(min(p.width, p.height)) ?: hw.maxShortSide else hw.maxShortSide.takeIf { it > 0 } }
    private fun snapUpToAllowedBucket(shortSidePx: Int) = MediaCodecEvaluator.ALLOWED_SHORT_SIDES.firstOrNull { it >= shortSidePx }

    fun validateVideoForContainer(spec: VideoCodecSpec = videoCodec, ext: String = outputExt): ContainerWarningInfo? {
        if (spec.isCopy) return null; val e = ext.trim().trimStart('.').lowercase(Locale.ROOT); val vp9 = spec == VideoCodecSpec.VP9 || spec == VideoCodecSpec.VP9_HW; val av1 = spec == VideoCodecSpec.AV1 || spec == VideoCodecSpec.AV1_HW
        return when (e) {
            "ts", "m2ts", "mxf", "mov", "m4v" -> if (vp9 || av1) ContainerWarningInfo("${spec.label} is not ${if (e in setOf("mov", "m4v")) "standard" else "supported"} in .$e. Switch to MKV or MP4.", "mkv") else null
            "webm" -> if (!vp9 && !av1) ContainerWarningInfo("${spec.label} is not supported in .webm. Switch to MP4 or MKV.", "mp4") else null
            "mp4" -> if (vp9 && pixFmt == "yuva420p") ContainerWarningInfo("VP9 alpha (yuva420p) requires WebM or MKV.", "webm") else null
            else -> null
        }
    }

    fun validateBeforeCompress() = if (audio.isMissingReplaceAudio) context.getString(R.string.general_err_audio_not_picked) else validateVideoForContainer()?.message ?: audio.containerWarningInfo(outputExt, videoCodec.id)?.message
    fun buildExportSnapshot() = buildPresetConfig() to outputExt

    fun buildPresetConfig(): PresetConfig {
        val dur = oneTopState.pickedVideo?.probe?.durationMs ?: 0L; val gop = if (videoCodec.isCopy) null else gopSize
        return PresetConfig(
            name = activeConfigName, jobMode = "video", videoCodec = videoCodec.id, rateControl = rateControl.id, crf = crf.coerceIn(videoCodec.crfMin, videoCodec.crfMax),
            videoBitrateKbps = if (rateControl == VideoRateControlMode.CRF) null else videoBitrateKbps, encoderPreset = if (videoCodec.isHw || videoCodec.isCopy) null else encoderPreset,
            pixFmt = pixFmt, gopSize = gop, keyintMin = gop?.let { g0 -> keyintMin?.coerceIn(1, g0) }, shortSide = if (videoCodec.isCopy) null else shortSide,
            width = if (videoCodec.isCopy) null else customWidth, height = if (videoCodec.isCopy) null else customHeight, targetFps = if (videoCodec.isCopy) null else targetFps,
            useMinterpolate = useMinterpolate && !videoCodec.isCopy && targetFps != null, fixCfrSetpts = fixCfrSetpts && !videoCodec.isCopy, colorBt709 = colorBt709, colorRange = colorRange,
            paramsEnabled = !videoCodec.isCopy && !videoCodec.isHw && (importedParamsEnabled ?: (oneTopState.presetsEnabled || isCustom)),
            tuneProfile = tuneProfile,
            customParams = null,
            videoParams = if (videoCodec.isCopy || videoCodec.isHw) null else advancedState?.applyToVideoParams(),
            audioMode = audio.resolvedAudioMode, audioCodec = audio.resolvedFfmpegCodec, audioBitrateKbps = if (audio.showBitrateRow) audio.bitrateKbps else null,
            sampleRate = audio.resolvedSampleRateForConfig(), useSoxr = audio.useSoxr, enableEq = audio.resolvedEnableEq(), audioVbrMode = audio.resolvedVbrMode,
            audioTuneProfile = audio.audioTuneProfile, audioCustomParams = audio.audioCustomParams?.trim()?.takeIf { it.isNotEmpty() }, padAudioToVideo = audio.resolvedPadAudioToVideo(dur),
            twoPass = showPrecisionPass && precisionPass, stripMetadata = stripMetadata, title = title?.trim()?.takeIf { it.isNotEmpty() }, outputExt = outputExt, sourcePreset = sourcePresetId?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() },
        )
    }

    fun buildCompressSublabel(): String {
        if (!hasVideo && !oneTopState.presetsEnabled && !hasImportedSnapshot) return "— · —"; if (videoCodec.isCopy) return "Copy"
        val rc = when (rateControl) { VideoRateControlMode.CRF -> "CRF $crf"; VideoRateControlMode.VBR -> "VBR ${formatBitrateKbps(videoBitrateKbps).replace(" ", "")}"; VideoRateControlMode.CBR -> "CBR ${formatBitrateKbps(videoBitrateKbps).replace(" ", "")}" }
        return "${videoCodec.shortLabel} · $rc"
    }
}

@Composable
fun rememberOneGeneralState(
    oneTopState: OneTopState,
    codecReport: DeviceCodecReport? = null,
    audio: AudioTrackState = rememberAudioTrackState(),
): OneGeneralState {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val resolvedReport = codecReport ?: remember(context) {
        MediaCodecEvaluator.evaluate(context.applicationContext)
    }
    return remember(context, haptic, oneTopState, audio, resolvedReport) {
        OneGeneralState(
            context = context,
            haptic = haptic,
            oneTopState = oneTopState,
            audio = audio,
            codecReport = resolvedReport,
        )
    }
}

@Composable
fun rememberOneAdvancedState(generalState: OneGeneralState): OneAdvancedState {
    val state = remember(generalState) { OneAdvancedState(generalState) }
    SideEffect { generalState.attachAdvancedState(state) }
    return state
}
