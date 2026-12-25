package com.scott.aeroshi.logics

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import com.scott.aeroshi.R
import com.scott.aeroshi.ui.AeroshiMediaHelper
import com.scott.aeroshi.ui.PickedAudio
import com.scott.aeroshi.ui.validateAudioForContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs

enum class AudioRateMode(val label: String) { CBR("CBR"), VBR("VBR"), CVBR("CVBR") }

enum class AudioStereoMode(val id: String, val label: String) {
    OFF("off", "Off"), EXTRASTEREO("extrastereo", "Extrastereo"), STEREOTOOLS("stereotools", "Stereotools"),
}

enum class FdkAacProfile(val ffmpegCodec: String, val label: String, val bitratesKbps: List<Int>, val defaultBitrateKbps: Int) {
    LC("libfdk_aac", "LC", listOf(32, 48, 64, 96, 128, 160, 192, 256, 320, 384, 512), 128),
    HE("libfdk_aac_he", "HE", listOf(24, 32, 48, 64, 80, 96, 128), 64),
    HE_V2("libfdk_aac_hev2", "HEv2", listOf(16, 24, 32, 40, 48, 64), 32),
}

enum class AudioCodecOption(
    val id: String, val label: String, val subtitle: String,
    val bitratesKbps: List<Int> = emptyList(), val defaultBitrateKbps: Int = 128, val isLossless: Boolean = false,
) {
    COPY("copy", "Copy", "Keep original audio stream"),
    MUTE("mute", "Mute", "Remove audio track"),
    FDK_AAC("libfdk_aac", "FDK-AAC", "High-efficiency AAC with LC / HE / HEv2", FdkAacProfile.LC.bitratesKbps, 128),
    XHE_AAC("libfdk_xhe_aac", "xHE-AAC", "Adaptive low-bitrate AAC", listOf(12, 16, 24, 32, 48, 64, 96, 128, 160, 192, 256, 320, 384, 512), 64),
    AAC("aac", "AAC", "Built-in FFmpeg AAC encoder", listOf(32, 48, 64, 96, 128, 160, 192, 256, 320, 384, 512), 128),
    // Min 12 kbps disamakan dengan clamp Rust (12..=510); default 128 kbps jadi patokan tunggal
    OPUS("libopus", "Opus", "Modern open-source lossy codec", listOf(12, 16, 24, 32, 48, 64, 80, 96, 128, 160, 192, 256, 320, 384, 510), 128),
    AC3("ac3", "AC3", "Dolby Digital surround format", listOf(64, 96, 128, 160, 192, 224, 256, 320, 384, 448, 512, 640), 192),
    EAC3("eac3", "EAC3", "Dolby Digital Plus format", listOf(64, 96, 128, 160, 192, 224, 256, 320, 384, 448, 512, 640), 192),
    FLAC("flac", "FLAC", "Lossless compressed audio", isLossless = true),
    ALAC("alac", "ALAC", "Apple Lossless audio", isLossless = true),
    PCM_S16("pcm_s16le", "PCM 16-bit", "Uncompressed WAV audio", isLossless = true),
    PCM_S24("pcm_s24le", "PCM 24-bit", "Studio uncompressed audio", isLossless = true),
    PCM_F32("pcm_f32le", "PCM 32-bit Float", "Float uncompressed audio", isLossless = true);

    val isCopyOrMute: Boolean get() = this == COPY || this == MUTE

    companion object {
        fun fromRawCodec(raw: String): AudioCodecOption = when (raw.trim().lowercase(Locale.ROOT)) {
            "copy" -> COPY; "mute" -> MUTE
            "libfdk_aac", "libfdk_aac_he", "libfdk_aac_hev2", "fdk_aac" -> FDK_AAC
            "libfdk_xhe_aac", "xhe_aac" -> XHE_AAC; "aac" -> AAC
            "libopus", "opus" -> OPUS; "ac3" -> AC3; "eac3", "ec3" -> EAC3
            "flac" -> FLAC; "alac" -> ALAC
            "pcm_s16le", "pcm16", "wav" -> PCM_S16
            "pcm_s24le", "pcm24", "wav24" -> PCM_S24
            "pcm_f32le", "pcm32f", "wav32f" -> PCM_F32
            else -> FDK_AAC
        }
    }
}

data class AudioEqBand(val freqHz: Int, val widthType: String = "o", val width: Float = 1.5f, val gainDb: Float = 0f) {
    fun matches(o: AudioEqBand): Boolean =
        freqHz == o.freqHz && widthType == o.widthType && approxEq(width, o.width) && approxEq(gainDb, o.gainDb)
}

/** Siap diikat ke audio_advanced.rs saat tahap berikutnya dimulai. */
data class AudioDspConfig(
    val asetrateRatio: Float? = null, val atempo: Float? = null,
    val highpassHz: Int? = null,
    val bassFreqHz: Int? = null, val bassGainDb: Float? = null,
    val eqBands: List<AudioEqBand> = emptyList(),
    val highshelfFreqHz: Int? = null, val highshelfGainDb: Float? = null,
    val aechoEnabled: Boolean = false, val aechoInGain: Float = 1.0f, val aechoOutGain: Float = 0.08f,
    val aechoDelaysMs: String = "20", val aechoDecays: String = "0.005",
    val stereoMode: AudioStereoMode = AudioStereoMode.OFF,
    val extrastereoM: Float = 1.32f, val stereotoolsMlev: Float = 1.0f, val stereotoolsSlev: Float = 0.95f,
    val dynaudnormEnabled: Boolean = false, val dynaudnormFramelen: Int = 150, val dynaudnormGauss: Int = 15, val dynaudnormPeak: Float = 0.95f,
    val alimiterEnabled: Boolean = false, val alimiterLimit: Float = 0.98f, val alimiterAttackMs: Int = 5, val alimiterReleaseMs: Int = 60,
) {
    fun matches(o: AudioDspConfig): Boolean =
        approxEqOpt(asetrateRatio, o.asetrateRatio) && approxEqOpt(atempo, o.atempo) &&
        highpassHz == o.highpassHz && bassFreqHz == o.bassFreqHz && approxEqOpt(bassGainDb, o.bassGainDb) &&
        eqBands.size == o.eqBands.size && eqBands.indices.all { eqBands[it].matches(o.eqBands[it]) } &&
        highshelfFreqHz == o.highshelfFreqHz && approxEqOpt(highshelfGainDb, o.highshelfGainDb) &&
        aechoEnabled == o.aechoEnabled && approxEq(aechoInGain, o.aechoInGain) && approxEq(aechoOutGain, o.aechoOutGain) &&
        aechoDelaysMs == o.aechoDelaysMs && aechoDecays == o.aechoDecays &&
        stereoMode == o.stereoMode && approxEq(extrastereoM, o.extrastereoM) &&
        approxEq(stereotoolsMlev, o.stereotoolsMlev) && approxEq(stereotoolsSlev, o.stereotoolsSlev) &&
        dynaudnormEnabled == o.dynaudnormEnabled && dynaudnormFramelen == o.dynaudnormFramelen &&
        dynaudnormGauss == o.dynaudnormGauss && approxEq(dynaudnormPeak, o.dynaudnormPeak) &&
        alimiterEnabled == o.alimiterEnabled && approxEq(alimiterLimit, o.alimiterLimit) &&
        alimiterAttackMs == o.alimiterAttackMs && alimiterReleaseMs == o.alimiterReleaseMs
}

data class ContainerWarningInfo(val message: String, val targetExt: String)

private data class AudioBaselineSnapshot(
    val sampleRate: Int?, val useSoxr: Boolean, val soxrPrecision: Int, val soxrDither: String,
    val soxrPhase: Int, val soxrCutoff: Float, val soxrCheby: Boolean, val outputSampleFmt: String,
    val channels: Int?, val fdkAfterburner: Boolean, val opusApplication: String,
    val opusCompressionLevel: Int, val opusFrameDurationMs: Float, val flacCompressionLevel: Int,
    val padAudioToVideo: Boolean, val allowDspOnLossless: Boolean,
    val enableEq: Boolean, val audioCustomParams: String?, val dspConfig: AudioDspConfig,
) {
    fun matches(o: AudioBaselineSnapshot): Boolean =
        sampleRate == o.sampleRate && useSoxr == o.useSoxr && soxrPrecision == o.soxrPrecision &&
        soxrDither == o.soxrDither && soxrPhase == o.soxrPhase && approxEq(soxrCutoff, o.soxrCutoff) &&
        soxrCheby == o.soxrCheby && outputSampleFmt == o.outputSampleFmt && channels == o.channels &&
        fdkAfterburner == o.fdkAfterburner && opusApplication == o.opusApplication &&
        opusCompressionLevel == o.opusCompressionLevel && approxEq(opusFrameDurationMs, o.opusFrameDurationMs) &&
        flacCompressionLevel == o.flacCompressionLevel && padAudioToVideo == o.padAudioToVideo &&
        allowDspOnLossless == o.allowDspOnLossless && enableEq == o.enableEq &&
        audioCustomParams == o.audioCustomParams && dspConfig.matches(o.dspConfig)
}

private fun approxEq(a: Float, b: Float, eps: Float = 0.0005f): Boolean = abs(a - b) <= eps
private fun approxEqOpt(a: Float?, b: Float?, eps: Float = 0.0005f): Boolean =
    if (a == null || b == null) a == b else approxEq(a, b, eps)

@Stable
class AudioTrackState(
    private val context: Context,
    private val haptic: HapticFeedback,
    private val scope: CoroutineScope,
) {
    // Track dasar (tab General)
    var selectedCodec by mutableStateOf(AudioCodecOption.FDK_AAC); private set
    var fdkProfile by mutableStateOf(FdkAacProfile.LC); private set
    var rateMode by mutableStateOf(AudioRateMode.CBR); private set
    var bitrateKbps by mutableIntStateOf(128); private set
    var fdkVbrLevel by mutableIntStateOf(3); private set // 1..5
    var replaceEnabled by mutableStateOf(false); private set
    var pickedAudio by mutableStateOf<PickedAudio?>(null); private set
    var isProbingAudio by mutableStateOf(false); private set

    // Resampler (soxr) & format output (siap diikat ke audio_advanced.rs)
    var sampleRate by mutableStateOf<Int?>(48000); private set // null = Original
    var useSoxr by mutableStateOf(true); private set
    var soxrPrecision by mutableIntStateOf(28); private set
    var soxrDither by mutableStateOf("default"); private set
    var soxrPhase by mutableIntStateOf(50); private set // 0=Min, 25=Int, 50=Linear
    var soxrCutoff by mutableFloatStateOf(0.95f); private set // 0.80..0.99
    var soxrCheby by mutableStateOf(false); private set
    var outputSampleFmt by mutableStateOf("fltp"); private set
    var channels by mutableStateOf<Int?>(null); private set // null = Original

    // Encoder advanced & guard lossless
    var fdkAfterburner by mutableStateOf(true); private set
    var opusApplication by mutableStateOf("audio"); private set
    var opusCompressionLevel by mutableIntStateOf(10); private set
    var opusFrameDurationMs by mutableFloatStateOf(20f); private set
    var flacCompressionLevel by mutableIntStateOf(5); private set
    var padAudioToVideo by mutableStateOf(false); private set
    var allowDspOnLossless by mutableStateOf(false); private set

    // DSP / EQ & status preset audio terpisah dari video
    var enableEq by mutableStateOf(false); private set
    var audioTuneProfile by mutableStateOf("signature"); private set
    var audioSourcePreset by mutableStateOf<String?>("signature"); private set
    var audioCustomParams by mutableStateOf<String?>(null); private set
    var dspConfig by mutableStateOf(AudioDspConfig()); private set

    private var baselineSnapshot: AudioBaselineSnapshot? = null
    private var launchAudioPicker: (() -> Unit)? = null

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

    val supportedRateModes: List<AudioRateMode>
        get() = when (selectedCodec) {
            AudioCodecOption.FDK_AAC -> listOf(AudioRateMode.CBR, AudioRateMode.VBR)
            AudioCodecOption.OPUS -> listOf(AudioRateMode.CBR, AudioRateMode.VBR, AudioRateMode.CVBR)
            else -> emptyList()
        }
    val showProfileRow: Boolean get() = selectedCodec == AudioCodecOption.FDK_AAC
    val showFdkVbrSelector: Boolean get() = selectedCodec == AudioCodecOption.FDK_AAC && rateMode == AudioRateMode.VBR
    val showBitrateRow: Boolean get() = !selectedCodec.isCopyOrMute && !selectedCodec.isLossless && !showFdkVbrSelector
    val availableBitratesKbps: List<Int> get() = if (selectedCodec == AudioCodecOption.FDK_AAC) fdkProfile.bitratesKbps else selectedCodec.bitratesKbps
    val resolvedFfmpegCodec: String get() = when (selectedCodec) { AudioCodecOption.FDK_AAC -> fdkProfile.ffmpegCodec; AudioCodecOption.MUTE -> "copy"; else -> selectedCodec.id }
    val resolvedAudioMode: String get() = when { isMute -> "mute"; replaceEnabled -> "replace"; selectedCodec == AudioCodecOption.COPY -> "copy"; else -> "encode" }
    val resolvedVbrMode: String?
        get() = when (selectedCodec) {
            AudioCodecOption.FDK_AAC -> if (rateMode == AudioRateMode.VBR) "$fdkVbrLevel" else null
            AudioCodecOption.OPUS -> when (rateMode) { AudioRateMode.CBR -> "off"; AudioRateMode.CVBR -> "constrained"; AudioRateMode.VBR -> "on" }
            else -> null
        }
    val attachedBadgeName: String? get() = if (replaceEnabled && !isMute) pickedAudio?.displayName else null

    /** Path lokal hanya untuk runtime FFmpeg — jangan pernah disertakan saat export JSON. */
    fun resolvedAudioSourcePath(): String? = if (replaceEnabled && !isMute) pickedAudio?.localPath else null
    fun resolvedSampleRateForConfig(): Int? = if (selectedCodec.isCopyOrMute) 48000 else sampleRate
    fun resolvedEnableEq(): Boolean = canEditAudioDsp && enableEq
    fun resolvedPadAudioToVideo(videoDurationMs: Long): Boolean =
        padAudioToVideo && resolvedAudioMode == "replace" && selectedCodec != AudioCodecOption.COPY && videoDurationMs > 0L

    internal fun attachAudioPicker(launcher: () -> Unit) { launchAudioPicker = launcher }
    fun openAudioPicker() { launchAudioPicker?.invoke() }
    private fun tick() = haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)

    private fun currentSnapshot() = AudioBaselineSnapshot(
        sampleRate, useSoxr, soxrPrecision, soxrDither, soxrPhase, soxrCutoff, soxrCheby, outputSampleFmt,
        channels, fdkAfterburner, opusApplication, opusCompressionLevel, opusFrameDurationMs,
        flacCompressionLevel, padAudioToVideo, allowDspOnLossless,
        enableEq, audioCustomParams?.trim()?.takeIf { it.isNotEmpty() }, dspConfig,
    )

    private fun syncAudioDirty() {
        val base = baselineSnapshot ?: run { audioTuneProfile = "custom"; return }
        if (currentSnapshot().matches(base)) {
            audioSourcePreset?.let { audioTuneProfile = it }
        } else {
            audioTuneProfile = "custom"
        }
    }

    internal fun handleAudioPicked(uri: Uri?) {
        if (uri == null) return
        isProbingAudio = true
        scope.launch {
            val result = withContext(Dispatchers.IO) { AeroshiMediaHelper.importAndProbeAudio(context, uri) }
            isProbingAudio = false
            result.onSuccess { pickedAudio = it; tick() }
                .onFailure { Toast.makeText(context, it.message ?: context.getString(R.string.toast_audio_read_failed), Toast.LENGTH_SHORT).show() }
        }
    }

    fun onReplaceToggle(enabled: Boolean) { if (!canToggleReplace) return; replaceEnabled = enabled; tick() }
    fun clearPickedAudio() { pickedAudio = null; tick() }

    fun onSelectCodec(option: AudioCodecOption) {
        selectedCodec = option
        if (option == AudioCodecOption.MUTE) replaceEnabled = false
        when (option) {
            AudioCodecOption.FDK_AAC -> { if (rateMode == AudioRateMode.CVBR) rateMode = AudioRateMode.CBR; bitrateKbps = snapNearest(bitrateKbps, fdkProfile.bitratesKbps, fdkProfile.defaultBitrateKbps) }
            AudioCodecOption.OPUS -> { if (rateMode !in supportedRateModes) rateMode = AudioRateMode.VBR; bitrateKbps = snapNearest(bitrateKbps, option.bitratesKbps, option.defaultBitrateKbps) }
            else -> { rateMode = AudioRateMode.CBR; if (option.bitratesKbps.isNotEmpty()) bitrateKbps = snapNearest(bitrateKbps, option.bitratesKbps, option.defaultBitrateKbps) }
        }
        tick()
    }

    fun onSelectFdkProfile(profile: FdkAacProfile) { fdkProfile = profile; bitrateKbps = profile.defaultBitrateKbps; tick() }
    fun onSelectRateMode(mode: AudioRateMode) { if (mode !in supportedRateModes) return; rateMode = mode; tick() }
    fun onSelectBitrate(kbps: Int) { bitrateKbps = kbps; tick() }
    fun onSelectFdkVbrLevel(level: Int) { fdkVbrLevel = level.coerceIn(1, 5); tick() }

    // Setter Audio Advanced — otomatis dirty-check tanpa mengganggu preset Video
    fun onSelectSampleRate(rate: Int?) { sampleRate = rate; syncAudioDirty(); tick() }
    fun onUseSoxrToggle(enabled: Boolean) { useSoxr = enabled; syncAudioDirty(); tick() }
    fun onSelectSoxrPrecision(bits: Int) { if (bits !in SOXR_PRECISIONS) return; soxrPrecision = bits; syncAudioDirty(); tick() }
    fun onSelectSoxrDither(method: String) { soxrDither = method; syncAudioDirty(); tick() }
    fun onSelectSoxrPhase(phase: Int) { soxrPhase = phase.coerceIn(0, 100); syncAudioDirty() }
    fun onSoxrCutoffChange(cutoff: Float) { soxrCutoff = cutoff.coerceIn(0.80f, 0.99f); syncAudioDirty() }
    fun onSoxrChebyToggle(enabled: Boolean) { soxrCheby = enabled; syncAudioDirty(); tick() }
    fun onSelectOutputSampleFmt(fmt: String) { if (fmt !in AUDIO_SAMPLE_FMTS) return; outputSampleFmt = fmt; syncAudioDirty(); tick() }
    fun onSelectChannels(ch: Int?) { if (isHeV2ChannelsLocked) return; channels = ch; syncAudioDirty(); tick() }
    fun onFdkAfterburnerToggle(enabled: Boolean) { fdkAfterburner = enabled; syncAudioDirty(); tick() }
    fun onSelectOpusApplication(app: String) { if (app !in OPUS_APPS) return; opusApplication = app; syncAudioDirty(); tick() }
    fun onOpusCompressionChange(level: Int) { opusCompressionLevel = level.coerceIn(0, 10); syncAudioDirty() }
    fun onSelectOpusFrameDuration(ms: Float) { if (ms !in OPUS_FRAME_DURATIONS) return; opusFrameDurationMs = ms; syncAudioDirty(); tick() }
    fun onFlacCompressionChange(level: Int) { flacCompressionLevel = level.coerceIn(0, 12); syncAudioDirty() }
    fun onPadAudioToggle(enabled: Boolean) { padAudioToVideo = enabled; syncAudioDirty(); tick() }
    fun onAllowDspOnLosslessToggle(enabled: Boolean) { allowDspOnLossless = enabled; syncAudioDirty(); tick() }
    fun onEnableEqToggle(enabled: Boolean) { enableEq = enabled; syncAudioDirty(); tick() }
    fun onAudioCustomParamsChange(params: String?) { audioCustomParams = params; syncAudioDirty() }
    fun onUpdateDsp(transform: (AudioDspConfig) -> AudioDspConfig) { dspConfig = transform(dspConfig); syncAudioDirty() }

    fun onSelectAudioPresetProfile(profileId: String) {
        val norm = profileId.trim().lowercase(Locale.ROOT).ifEmpty { "signature" }
        audioTuneProfile = norm
        if (norm != "custom") {
            audioSourcePreset = norm
            opusApplication = if (norm == "vocal") "voip" else "audio"
            enableEq = norm != "balanced"
            audioCustomParams = null
            baselineSnapshot = currentSnapshot()
        }
        tick()
    }

    fun resetAudioToSourcePreset() {
        val base = baselineSnapshot ?: return
        val src = audioSourcePreset ?: "signature"
        sampleRate = base.sampleRate; useSoxr = base.useSoxr; soxrPrecision = base.soxrPrecision
        soxrDither = base.soxrDither; soxrPhase = base.soxrPhase; soxrCutoff = base.soxrCutoff
        soxrCheby = base.soxrCheby; outputSampleFmt = base.outputSampleFmt; channels = base.channels
        fdkAfterburner = base.fdkAfterburner; opusApplication = base.opusApplication
        opusCompressionLevel = base.opusCompressionLevel; opusFrameDurationMs = base.opusFrameDurationMs
        flacCompressionLevel = base.flacCompressionLevel; padAudioToVideo = base.padAudioToVideo
        allowDspOnLossless = base.allowDspOnLossless; enableEq = base.enableEq
        audioCustomParams = base.audioCustomParams; dspConfig = base.dspConfig
        audioTuneProfile = src
        tick()
    }

    fun applyFromPreset(
        rawCodec: String, rawBitrateKbps: Int,
        rawVbrLevel: Int? = null, rawSampleRate: Int? = null, rawUseSoxr: Boolean? = null,
        rawEnableEq: Boolean? = null, rawAudioTuneProfile: String? = null,
        rawAudioCustomParams: String? = null, forceApply: Boolean = false,
    ) {
        if (isAudioCustom && !forceApply) return
        applyCodecAndProfile(rawCodec)
        rateMode = when {
            selectedCodec == AudioCodecOption.FDK_AAC && rawVbrLevel != null -> { fdkVbrLevel = rawVbrLevel.coerceIn(1, 5); AudioRateMode.VBR }
            selectedCodec == AudioCodecOption.OPUS -> AudioRateMode.VBR
            else -> AudioRateMode.CBR
        }
        if (availableBitratesKbps.isNotEmpty()) bitrateKbps = snapNearest(rawBitrateKbps, availableBitratesKbps, selectedCodec.defaultBitrateKbps)
        if (rawSampleRate != null && rawSampleRate > 0) sampleRate = rawSampleRate
        if (rawUseSoxr != null) useSoxr = rawUseSoxr
        if (rawEnableEq != null) enableEq = rawEnableEq
        if (rawAudioCustomParams != null) audioCustomParams = rawAudioCustomParams
        if (!rawAudioTuneProfile.isNullOrBlank()) {
            val norm = rawAudioTuneProfile.trim().lowercase(Locale.ROOT)
            audioTuneProfile = norm
            if (norm != "custom") { audioSourcePreset = norm; baselineSnapshot = currentSnapshot() }
        }
    }

    /** Restore penuh saat Import JSON — path file lokal selalu disanitasi (null). */
    fun applyFullSnapshot(
        audioMode: String, rawCodec: String, rawBitrateKbps: Int?, rawVbrMode: String?,
        rawSampleRate: Int, rawUseSoxr: Boolean, rawEnableEq: Boolean,
        rawAudioTuneProfile: String, rawAudioCustomParams: String?, rawPadAudioToVideo: Boolean,
        rawAudioSourcePreset: String? = null,
        rawChannels: Int? = null,
        rawSoxrPrecision: Int = 28,
        rawSoxrDither: String = "default",
        rawSoxrPhase: Int = 50,
        rawSoxrCutoff: Float = 0.95f,
        rawSoxrCheby: Boolean = false,
        rawOutputSampleFmt: String = "fltp",
        rawFdkAfterburner: Boolean = true,
        rawOpusApplication: String = "audio",
        rawOpusCompressionLevel: Int = 10,
        rawOpusFrameDurationMs: Float = 20f,
        rawFlacCompressionLevel: Int = 5,
        rawDspConfig: AudioDspConfig? = null,
    ) {
        val normMode = audioMode.trim().lowercase(Locale.ROOT)
        when (normMode) {
            "mute" -> { selectedCodec = AudioCodecOption.MUTE; replaceEnabled = false; pickedAudio = null }
            "replace" -> { replaceEnabled = true; pickedAudio = null; applyCodecAndProfile(rawCodec) }
            "copy" -> { selectedCodec = AudioCodecOption.COPY; replaceEnabled = false; pickedAudio = null }
            else -> { replaceEnabled = false; pickedAudio = null; applyCodecAndProfile(rawCodec) }
        }
        when (selectedCodec) {
            AudioCodecOption.FDK_AAC -> {
                val lvl = rawVbrMode?.trim()?.toIntOrNull()
                if (lvl != null && lvl in 1..5) { rateMode = AudioRateMode.VBR; fdkVbrLevel = lvl } else rateMode = AudioRateMode.CBR
            }
            AudioCodecOption.OPUS -> rateMode = when (rawVbrMode?.trim()?.lowercase(Locale.ROOT)) {
                "off" -> AudioRateMode.CBR; "constrained" -> AudioRateMode.CVBR; else -> AudioRateMode.VBR
            }
            else -> rateMode = AudioRateMode.CBR
        }
        if (availableBitratesKbps.isNotEmpty() && rawBitrateKbps != null) {
            bitrateKbps = snapNearest(rawBitrateKbps, availableBitratesKbps, selectedCodec.defaultBitrateKbps)
        }
        sampleRate = if (rawSampleRate > 0) rawSampleRate else null
        useSoxr = rawUseSoxr; enableEq = rawEnableEq; padAudioToVideo = rawPadAudioToVideo
        audioCustomParams = rawAudioCustomParams?.trim()?.takeIf { it.isNotEmpty() }
        val normProfile = rawAudioTuneProfile.trim().lowercase(Locale.ROOT).ifEmpty { "custom" }
        audioTuneProfile = normProfile
        audioSourcePreset = rawAudioSourcePreset?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() }
            ?: normProfile.takeIf { it != "custom" }
        channels = rawChannels
        soxrPrecision = rawSoxrPrecision
        soxrDither = rawSoxrDither
        soxrPhase = rawSoxrPhase.coerceIn(0, 100)
        soxrCutoff = rawSoxrCutoff.coerceIn(0.80f, 0.99f)
        soxrCheby = rawSoxrCheby
        outputSampleFmt = rawOutputSampleFmt
        fdkAfterburner = rawFdkAfterburner
        opusApplication = rawOpusApplication
        opusCompressionLevel = rawOpusCompressionLevel.coerceIn(0, 10)
        opusFrameDurationMs = rawOpusFrameDurationMs
        flacCompressionLevel = rawFlacCompressionLevel.coerceIn(0, 12)
        if (rawDspConfig != null) dspConfig = rawDspConfig
        baselineSnapshot = if (normProfile != "custom") currentSnapshot() else null
    }

    fun applyFromInputCodec(rawCodec: String?, preserveCustom: Boolean = false) {
        if (preserveCustom || isAudioCustom) return
        val norm = rawCodec?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (norm.isEmpty() || norm in setOf("none", "mute", "no_audio")) {
            selectedCodec = AudioCodecOption.MUTE; replaceEnabled = false; return
        }
        when (norm) {
            "aac_he", "libfdk_aac_he", "fdk_aac_he", "he-aac", "he_aac" -> setFdk(FdkAacProfile.HE)
            "aac_he_v2", "libfdk_aac_hev2", "fdk_aac_hev2", "he-aacv2", "he_aac_v2" -> setFdk(FdkAacProfile.HE_V2)
            "libfdk_xhe_aac", "xhe_aac", "usac" -> selectAuto(AudioCodecOption.XHE_AAC, AudioRateMode.CBR)
            "opus", "libopus" -> selectAuto(AudioCodecOption.OPUS, AudioRateMode.VBR)
            "ac3", "a52" -> selectAuto(AudioCodecOption.AC3, AudioRateMode.CBR)
            "eac3", "ec3", "ec-3" -> selectAuto(AudioCodecOption.EAC3, AudioRateMode.CBR)
            "flac" -> selectAuto(AudioCodecOption.FLAC, AudioRateMode.CBR)
            "alac" -> selectAuto(AudioCodecOption.ALAC, AudioRateMode.CBR)
            "pcm_s24le", "pcm_s24be", "pcm24", "wav24" -> selectAuto(AudioCodecOption.PCM_S24, AudioRateMode.CBR)
            "pcm_f32le", "pcm_f32be", "pcm32f", "wav32f" -> selectAuto(AudioCodecOption.PCM_F32, AudioRateMode.CBR)
            else -> when {
                norm.startsWith("pcm") || norm == "raw" || norm == "wav" -> selectAuto(AudioCodecOption.PCM_S16, AudioRateMode.CBR)
                else -> setFdk(FdkAacProfile.LC)
            }
        }
        if (selectedCodec.isLossless && !allowDspOnLossless) enableEq = false
    }

    private fun applyCodecAndProfile(rawCodec: String) {
        val norm = rawCodec.trim().lowercase(Locale.ROOT)
        selectedCodec = AudioCodecOption.fromRawCodec(norm)
        when (norm) {
            "libfdk_aac_he", "fdk_aac_he", "aac_he" -> fdkProfile = FdkAacProfile.HE
            "libfdk_aac_hev2", "fdk_aac_hev2", "aac_he_v2" -> fdkProfile = FdkAacProfile.HE_V2
            "libfdk_aac", "fdk_aac", "aac_lc" -> fdkProfile = FdkAacProfile.LC
        }
    }

    private fun setFdk(profile: FdkAacProfile) {
        selectedCodec = AudioCodecOption.FDK_AAC; fdkProfile = profile; rateMode = AudioRateMode.CBR; bitrateKbps = profile.defaultBitrateKbps
    }

    private fun selectAuto(option: AudioCodecOption, mode: AudioRateMode) {
        selectedCodec = option; rateMode = mode; if (option.bitratesKbps.isNotEmpty()) bitrateKbps = option.defaultBitrateKbps
    }

    fun containerWarning(containerExt: String): String? = containerWarningInfo(containerExt, null)?.message

    fun containerWarningInfo(containerExt: String, videoCodecId: String? = null): ContainerWarningInfo? {
        if (isMute) return null
        val ext = containerExt.trim().trimStart('.').lowercase(Locale.ROOT)
        val isCopyReplace = selectedCodec == AudioCodecOption.COPY && replaceEnabled && pickedAudio != null
        val rawSrc = when {
            isCopyReplace -> pickedAudio!!.codec.lowercase(Locale.ROOT)
            selectedCodec == AudioCodecOption.COPY -> return null
            else -> resolvedFfmpegCodec.lowercase(Locale.ROOT)
        }
        val label = if (isCopyReplace) "Replaced ${rawSrc.uppercase(Locale.ROOT)} copy" else selectedCodec.label
        val isPcm = rawSrc.startsWith("pcm") || rawSrc in setOf("wav", "raw")
        val isOpus = rawSrc.contains("opus"); val isVorbis = rawSrc.contains("vorbis")
        val isFlac = rawSrc.contains("flac"); val isAlac = rawSrc.contains("alac")
        val isVp9OrAv1 = videoCodecId?.lowercase(Locale.ROOT)?.let { it.contains("vp9") || it.contains("av1") } == true

        return when (ext) {
            "mkv" -> null
            "mp4" -> when {
                isPcm -> ContainerWarningInfo("$label is not supported in .mp4. Switch to MOV or re-encode.", "mov")
                isVorbis -> ContainerWarningInfo("$label may fail in .mp4. Switch to MKV or re-encode.", "mkv")
                isOpus -> ContainerWarningInfo("$label in .mp4 has limited compatibility. Switch to ${if (isVp9OrAv1) "WEBM" else "MKV"}.", if (isVp9OrAv1) "webm" else "mkv")
                else -> validateAudioForContainer(rawSrc, ext)?.let { ContainerWarningInfo(it, "mkv") }
            }
            "m4v" -> when {
                isPcm -> ContainerWarningInfo("$label is not supported in .m4v. Switch to MOV or re-encode.", "mov")
                isOpus || isVorbis || isFlac -> ContainerWarningInfo("$label is not standard in .m4v. Switch to MKV or re-encode.", "mkv")
                else -> validateAudioForContainer(rawSrc, ext)?.let { ContainerWarningInfo(it, "mkv") }
            }
            "mov" -> if (isOpus || isVorbis || isFlac) ContainerWarningInfo("$label is not supported in .mov. Switch to MKV or re-encode.", "mkv") else null
            "webm" -> if (!isOpus && !isVorbis) ContainerWarningInfo("$label is not supported in .webm. Switch to MKV or use Opus.", "mkv") else null
            "ts" -> when {
                isPcm || isAlac -> ContainerWarningInfo("$label is not supported in .ts. Switch to MOV or MKV.", "mov")
                isOpus || isVorbis || isFlac -> ContainerWarningInfo("$label is not supported in .ts. Switch to MKV or use AAC/AC3.", "mkv")
                else -> null
            }
            "m2ts" -> if (isOpus || isVorbis || isFlac || isAlac) ContainerWarningInfo("$label is not supported in .m2ts. Switch to MKV or use AC3/AAC/PCM.", "mkv") else null
            "mxf" -> when {
                !isPcm -> ContainerWarningInfo(".mxf requires PCM audio at 48 kHz. Switch to MKV or select PCM.", "mkv")
                sampleRate != null && sampleRate != 48000 -> ContainerWarningInfo(".mxf requires 48 kHz PCM. Switch to MOV for other sample rates.", "mov")
                else -> null
            }
            else -> validateAudioForContainer(rawSrc, ext)?.let { ContainerWarningInfo(it, "mkv") }
        }
    }

    private fun snapNearest(target: Int, options: List<Int>, fallback: Int): Int =
        if (options.isEmpty() || target <= 0) fallback else options.minByOrNull { abs(it - target) } ?: fallback

    companion object {
        val SOXR_PRECISIONS = listOf(16, 20, 24, 28, 33)
        val AUDIO_SAMPLE_FMTS = listOf("fltp", "s16", "s24", "s32")
        val OPUS_APPS = listOf("audio", "voip", "lowdelay")
        val OPUS_FRAME_DURATIONS = listOf(2.5f, 5f, 10f, 20f, 40f, 60f)
    }
}

@Composable
fun rememberAudioTrackState(): AudioTrackState {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val state = remember(context, haptic, scope) { AudioTrackState(context, haptic, scope) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { state.handleAudioPicked(it) }
    SideEffect { state.attachAudioPicker { picker.launch(arrayOf("audio/*", "video/*")) } }
    return state
}
