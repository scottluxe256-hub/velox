package com.scott.aeroshi.presets

import android.util.Log
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private const val LOG_TAG = "AeroshiCore"

enum class AudioCodec(val ffmpegEncoder: String, val isPcm: Boolean = false, val isLossless: Boolean = false) {
    FDK_AAC("libfdk_aac"), FDK_AAC_HE("libfdk_aac"), FDK_AAC_HE_V2("libfdk_aac"),
    FDK_XHE_AAC("libfdk_xhe_aac"), AAC("aac"), OPUS("libopus"), AC3("ac3"), EAC3("eac3"),
    FLAC("flac", isLossless = true), ALAC("alac", isLossless = true),
    PCM_S16LE("pcm_s16le", isPcm = true, isLossless = true),
    PCM_S24LE("pcm_s24le", isPcm = true, isLossless = true),
    PCM_F32LE("pcm_f32le", isPcm = true, isLossless = true);

    companion object {
        private val MAP = mapOf(
            "libfdk_aac" to FDK_AAC, "fdk_aac" to FDK_AAC, "aac_lc" to FDK_AAC,
            "libfdk_aac_he" to FDK_AAC_HE, "fdk_aac_he" to FDK_AAC_HE, "aac_he" to FDK_AAC_HE,
            "libfdk_aac_hev2" to FDK_AAC_HE_V2, "fdk_aac_hev2" to FDK_AAC_HE_V2, "aac_he_v2" to FDK_AAC_HE_V2,
            "libfdk_xhe_aac" to FDK_XHE_AAC, "xhe_aac" to FDK_XHE_AAC, "aac" to AAC,
            "libopus" to OPUS, "opus" to OPUS, "ac3" to AC3, "eac3" to EAC3, "ec3" to EAC3,
            "flac" to FLAC, "alac" to ALAC,
            "pcm_s16le" to PCM_S16LE, "pcm16" to PCM_S16LE, "wav" to PCM_S16LE,
            "pcm_s24le" to PCM_S24LE, "pcm24" to PCM_S24LE, "wav24" to PCM_S24LE,
            "pcm_f32le" to PCM_F32LE, "pcm32f" to PCM_F32LE, "wav32f" to PCM_F32LE,
        )

        fun parse(raw: String): Result<AudioCodec> {
            val k = raw.trim().lowercase(Locale.ROOT)
            return MAP[k]?.let { Result.success(it) } ?: audioErr("audio_codec '$k' tidak didukung.")
        }
    }
}

enum class AudioTuneProfile(private val aliases: Set<String>) {
    SIGNATURE(setOf("signature", "velox", "velox_signature")),
    ENHANCED(setOf("enhanced", "pop", "vocal_pop")),
    SLOWED(setOf("slowed", "slowed_reverb", "chill", "slow")),
    FLOW(setOf("flow", "bdm", "edm", "the_nights")),
    CLEAR(setOf("clear", "jernih", "jernih_lega", "clarity")),
    DJ(setOf("dj", "bass_split", "club")),
    BALANCED(setOf("balanced", "clean", "natural")),
    BASS(setOf("bass", "bass_boost")),
    VOCAL(setOf("vocal", "podcast", "voice")),
    BRIGHT(setOf("bright", "jrock", "rock")),
    NORMALIZE(setOf("normalize", "norm", "sosmed")),
    CUSTOM(setOf("custom", "kustom", "advanced"));

    companion object {
        fun from(raw: String?): AudioTuneProfile {
            val k = raw?.trim()?.lowercase(Locale.ROOT) ?: return SIGNATURE
            return entries.firstOrNull { k in it.aliases } ?: SIGNATURE
        }
    }
}

enum class LimiterProfile(val wireName: String) {
    FAST("fast"), SMOOTH("smooth");
    companion object {
        fun fromWire(raw: String?): LimiterProfile = if (raw?.trim()?.lowercase(Locale.ROOT) == "smooth") SMOOTH else FAST
    }
}

enum class ReverbPreset(val wireName: String) {
    OFF("off"), SUBTLE("subtle"), MEDIUM("medium"), DEEP("deep");
    companion object {
        fun fromWire(raw: String?): ReverbPreset = entries.firstOrNull { it.wireName == raw?.trim()?.lowercase(Locale.ROOT) } ?: OFF
    }
}

data class AudioAdvancedParams(
    val highpassEnabled: Boolean = false, val highpassFreqHz: Int = 30,
    val lowpassEnabled: Boolean = false, val lowpassFreqHz: Int = 16_000,
    val bassFreqHz: Int = 100, val bassGainDb: Float = 0.0f,
    val mudFreqHz: Int = 280, val mudGainDb: Float = 0.0f,
    val presenceFreqHz: Int = 2_500, val presenceGainDb: Float = 0.0f,
    val highFreqHz: Int = 10_000, val highGainDb: Float = 0.0f,
    val stereoEnabled: Boolean = false, val stereoWidth: Float = 1.15f,
    val speedEnabled: Boolean = false, val speedRatio: Float = 0.90f,
    val reverbEnabled: Boolean = false, val reverbPreset: ReverbPreset = ReverbPreset.OFF, val reverbMix: Float = 0.30f,
    val djBassSplit: Boolean = false, val normalizeEnabled: Boolean = false,
    val loudnormEnabled: Boolean = false, val loudnormTargetLufs: Int = -14,
    val fadeInSec: Float = 0.0f, val fadeOutSec: Float = 0.0f,
    val limiterEnabled: Boolean = true, val limiterProfile: LimiterProfile = LimiterProfile.FAST,
) {
    fun sanitized(): AudioAdvancedParams = copy(
        highpassFreqHz = highpassFreqHz.coerceIn(20, 150), lowpassFreqHz = lowpassFreqHz.coerceIn(8_000, 20_000),
        bassFreqHz = bassFreqHz.coerceIn(60, 150), bassGainDb = clampFloat(bassGainDb, -6.0f, 8.0f, 0.0f),
        mudFreqHz = mudFreqHz.coerceIn(200, 400), mudGainDb = clampFloat(mudGainDb, -6.0f, 3.0f, 0.0f),
        presenceFreqHz = presenceFreqHz.coerceIn(1_500, 4_500), presenceGainDb = clampFloat(presenceGainDb, -4.0f, 5.0f, 0.0f),
        highFreqHz = highFreqHz.coerceIn(8_000, 14_000), highGainDb = clampFloat(highGainDb, -4.0f, 6.0f, 0.0f),
        stereoWidth = clampFloat(stereoWidth, 1.00f, 1.60f, 1.15f), speedRatio = clampFloat(speedRatio, 0.75f, 1.25f, 1.0f),
        reverbMix = clampFloat(reverbMix, 0.0f, 0.50f, 0.30f),
        loudnormTargetLufs = loudnormTargetLufs.coerceIn(-24, -6),
        fadeInSec = clampFloat(fadeInSec, 0.0f, 10.0f, 0.0f),
        fadeOutSec = clampFloat(fadeOutSec, 0.0f, 10.0f, 0.0f),
    )

    companion object {
        fun fromProfile(profile: AudioTuneProfile): AudioAdvancedParams = when (profile) {
            AudioTuneProfile.SIGNATURE -> AudioAdvancedParams(mudFreqHz = 300, mudGainDb = -2.0f, presenceFreqHz = 2_500, presenceGainDb = 1.5f, highFreqHz = 9_000, highGainDb = 2.0f, stereoEnabled = true, stereoWidth = 1.32f)
            AudioTuneProfile.ENHANCED -> AudioAdvancedParams(highpassEnabled = true, highpassFreqHz = 40, bassFreqHz = 120, bassGainDb = 1.5f, mudFreqHz = 300, mudGainDb = -0.8f, presenceFreqHz = 1_800, presenceGainDb = 2.1f, reverbEnabled = true, reverbPreset = ReverbPreset.SUBTLE, reverbMix = 0.12f, normalizeEnabled = true)
            AudioTuneProfile.SLOWED -> AudioAdvancedParams(bassFreqHz = 100, bassGainDb = 2.0f, mudFreqHz = 250, mudGainDb = -1.5f, highFreqHz = 12_000, highGainDb = 1.5f, speedEnabled = true, speedRatio = 0.90f, reverbEnabled = true, reverbPreset = ReverbPreset.DEEP, reverbMix = 0.30f, limiterProfile = LimiterProfile.SMOOTH)
            AudioTuneProfile.FLOW -> AudioAdvancedParams(bassFreqHz = 100, bassGainDb = 2.0f, mudFreqHz = 250, mudGainDb = -1.5f, highFreqHz = 12_000, highGainDb = 1.5f, stereoEnabled = true, stereoWidth = 1.15f, limiterProfile = LimiterProfile.SMOOTH)
            AudioTuneProfile.CLEAR -> AudioAdvancedParams(highpassEnabled = true, highpassFreqHz = 40, mudFreqHz = 300, mudGainDb = -3.0f, presenceFreqHz = 4_000, presenceGainDb = 2.0f)
            AudioTuneProfile.DJ -> AudioAdvancedParams(bassFreqHz = 68, bassGainDb = 4.0f, mudFreqHz = 300, mudGainDb = -2.0f, presenceFreqHz = 2_500, presenceGainDb = 1.5f, highFreqHz = 9_000, highGainDb = 2.0f, stereoEnabled = true, stereoWidth = 1.45f, djBassSplit = true)
            AudioTuneProfile.BALANCED -> AudioAdvancedParams(highpassEnabled = true, highpassFreqHz = 30)
            AudioTuneProfile.BASS -> AudioAdvancedParams(highpassEnabled = true, highpassFreqHz = 30, bassFreqHz = 95, bassGainDb = 3.5f, mudFreqHz = 300, mudGainDb = -1.5f)
            AudioTuneProfile.VOCAL -> AudioAdvancedParams(highpassEnabled = true, highpassFreqHz = 80, mudFreqHz = 280, mudGainDb = -2.5f, presenceFreqHz = 3_000, presenceGainDb = 2.0f, normalizeEnabled = true)
            AudioTuneProfile.BRIGHT -> AudioAdvancedParams(highpassEnabled = true, highpassFreqHz = 40, mudFreqHz = 300, mudGainDb = -2.0f, presenceFreqHz = 3_200, presenceGainDb = 2.2f, highFreqHz = 9_500, highGainDb = 3.0f, stereoEnabled = true, stereoWidth = 1.25f)
            AudioTuneProfile.NORMALIZE -> AudioAdvancedParams(highpassEnabled = true, highpassFreqHz = 30, normalizeEnabled = true)
            AudioTuneProfile.CUSTOM -> AudioAdvancedParams()
        }

        fun fromJson(rawJson: String?): AudioAdvancedParams? {
            val s = rawJson?.trim()?.takeIf { it.startsWith('{') } ?: return null
            return runCatching {
                val o = JSONObject(s); val d = AudioAdvancedParams()
                fun f(k: String, fb: Float) = o.optDouble(k, fb.toDouble()).toFloat()
                AudioAdvancedParams(
                    o.optBoolean("highpass_enabled", d.highpassEnabled), o.optInt("highpass_freq_hz", d.highpassFreqHz),
                    o.optBoolean("lowpass_enabled", d.lowpassEnabled), o.optInt("lowpass_freq_hz", d.lowpassFreqHz),
                    o.optInt("bass_freq_hz", d.bassFreqHz), f("bass_gain_db", d.bassGainDb),
                    o.optInt("mud_freq_hz", d.mudFreqHz), f("mud_gain_db", d.mudGainDb),
                    o.optInt("presence_freq_hz", d.presenceFreqHz), f("presence_gain_db", d.presenceGainDb),
                    o.optInt("high_freq_hz", d.highFreqHz), f("high_gain_db", d.highGainDb),
                    o.optBoolean("stereo_enabled", d.stereoEnabled), f("stereo_width", d.stereoWidth),
                    o.optBoolean("speed_enabled", d.speedEnabled), f("speed_ratio", d.speedRatio),
                    o.optBoolean("reverb_enabled", d.reverbEnabled), ReverbPreset.fromWire(o.optString("reverb_preset", d.reverbPreset.wireName)), f("reverb_mix", d.reverbMix),
                    o.optBoolean("dj_bass_split", d.djBassSplit), o.optBoolean("normalize_enabled", d.normalizeEnabled),
                    o.optBoolean("loudnorm_enabled", d.loudnormEnabled), o.optInt("loudnorm_target_lufs", d.loudnormTargetLufs),
                    f("fade_in_sec", d.fadeInSec), f("fade_out_sec", d.fadeOutSec),
                    o.optBoolean("limiter_enabled", d.limiterEnabled), LimiterProfile.fromWire(o.optString("limiter_profile", d.limiterProfile.wireName)),
                )
            }.onFailure { Log.w(LOG_TAG, "Gagal parse JSON AudioAdvancedParams: ${it.message}") }.getOrNull()
        }
    }
}

data class AudioOptions(
    val audioMode: String, val audioCodec: String, val bitrateKbps: Int? = null, val vbrMode: String? = null,
    val sampleRate: Int? = null, val bitDepth: Int? = null, val channels: String? = null, val useSoxr: Boolean = true, val paramsEnabled: Boolean = false,
    val tuneProfile: String? = null, val customParams: String? = null, val advanced: AudioAdvancedParams? = null,
    val padAudioToVideo: Boolean = false, val durationMs: Long? = null, val containerExt: String,
)

data class AudioPlan(val args: List<String>, val needShortest: Boolean)

private fun <T> audioErr(msg: String): Result<T> = Result.failure(IllegalArgumentException(msg))
private fun clampFloat(v: Float, min: Float, max: Float, fb: Float) = if (v.isFinite()) v.coerceIn(min, max) else fb
private fun Float.fmt1() = String.format(Locale.ROOT, "%.1f", this)
private fun Float.fmt2() = String.format(Locale.ROOT, "%.2f", this)

private val SR_OPUS = intArrayOf(8_000, 12_000, 16_000, 24_000, 48_000)
private val SR_32_48 = intArrayOf(32_000, 44_100, 48_000)
private val SR_FDK_HE = intArrayOf(16_000, 22_050, 24_000, 32_000, 44_100, 48_000)
private val SR_FDK_XHE = intArrayOf(8_000, 12_000, 16_000, 22_050, 24_000, 32_000, 44_100, 48_000)
private val SR_AAC = intArrayOf(8_000, 11_025, 12_000, 16_000, 22_050, 24_000, 32_000, 44_100, 48_000, 64_000, 88_200, 96_000)

private fun checkAudioContainer(codec: AudioCodec, rawExt: String): Result<Unit> {
    val ext = rawExt.trim().trimStart('.').lowercase(Locale.ROOT)
    val err = when {
        ext == "webm" && codec != AudioCodec.OPUS -> "Container .webm hanya mendukung audio libopus."
        ext in setOf("mp4", "m4v", "m4a") && codec.isPcm -> "Audio PCM/WAV tidak didukung di .$ext."
        ext == "mov" && codec in setOf(AudioCodec.OPUS, AudioCodec.FLAC) -> "Audio ${codec.ffmpegEncoder} tidak didukung di .mov."
        ext == "ts" && (codec.isPcm || codec in setOf(AudioCodec.ALAC, AudioCodec.OPUS, AudioCodec.FLAC)) -> "Audio ${codec.ffmpegEncoder} tidak didukung di .ts."
        ext == "m2ts" && codec in setOf(AudioCodec.OPUS, AudioCodec.FLAC, AudioCodec.ALAC) -> "Audio ${codec.ffmpegEncoder} tidak didukung di .m2ts."
        ext == "mxf" && !codec.isPcm -> "Container .mxf memerlukan audio PCM."
        ext == "wav" && !codec.isPcm -> "Container .wav hanya mendukung PCM."
        ext == "flac" && codec != AudioCodec.FLAC -> "Container .flac hanya mendukung flac."
        ext in setOf("opus", "ogg") && codec != AudioCodec.OPUS -> "Container .opus/.ogg hanya mendukung libopus."
        ext == "ac3" && codec != AudioCodec.AC3 -> "Container .ac3 hanya mendukung ac3."
        ext == "eac3" && codec != AudioCodec.EAC3 -> "Container .eac3 hanya mendukung eac3."
        else -> null
    }
    return err?.let { audioErr(it) } ?: Result.success(Unit)
}

private fun resolveSampleRate(codec: AudioCodec, sr: Int): Int {
    val allowed = when (codec) {
        AudioCodec.OPUS -> SR_OPUS
        AudioCodec.AC3, AudioCodec.EAC3, AudioCodec.FDK_AAC_HE_V2 -> SR_32_48
        AudioCodec.FDK_AAC_HE -> SR_FDK_HE
        AudioCodec.FDK_XHE_AAC -> SR_FDK_XHE
        AudioCodec.FDK_AAC, AudioCodec.AAC -> SR_AAC
        else -> return sr
    }
    return if (sr in allowed) sr else { Log.w(LOG_TAG, "SR ${sr}Hz -> 48000Hz untuk ${codec.ffmpegEncoder}"); 48_000 }
}

private fun parseFdkVbr(raw: String?) = raw?.trim()?.lowercase(Locale.ROOT)?.removePrefix("vbr")?.trim()?.toIntOrNull()?.takeIf { it in 1..5 }
private fun parseOpusVbr(raw: String?) = when (raw?.trim()?.lowercase(Locale.ROOT)) { "off", "cbr", "0" -> "off"; "constrained", "cvbr" -> "constrained"; else -> "on" }

private fun pushEqFilters(target: MutableList<String>, p: AudioAdvancedParams, nyquist: Float, includeBass: Boolean) {
    if (includeBass && abs(p.bassGainDb) >= 0.05f && p.bassFreqHz < nyquist) target += "lowshelf=f=${p.bassFreqHz}:g=${p.bassGainDb.fmt1()}"
    if (abs(p.mudGainDb) >= 0.05f && p.mudFreqHz < nyquist) target += "equalizer=f=${p.mudFreqHz}:width_type=o:width=1.5:g=${p.mudGainDb.fmt1()}"
    if (abs(p.presenceGainDb) >= 0.05f && p.presenceFreqHz < nyquist) target += "equalizer=f=${p.presenceFreqHz}:width_type=o:width=1.6:g=${p.presenceGainDb.fmt1()}"
    if (abs(p.highGainDb) >= 0.05f && p.highFreqHz < nyquist) target += "highshelf=f=${p.highFreqHz}:g=${p.highGainDb.fmt1()}"
}

private fun buildReverbBranch(preset: ReverbPreset, mix: Float, nyquist: Float): String? {
    if (preset == ReverbPreset.OFF || mix < 0.01f) return null
    val nyq = nyquist.roundToInt().coerceAtLeast(1_000); val m = mix.fmt2()
    val pre = "aformat=sample_fmts=fltp:channel_layouts=stereo,asplit=2[rv_d][rv_w]"
    val tail = "[rv_d][rv_o]amix=inputs=2:weights=1 $m:normalize=0"
    return when (preset) {
        ReverbPreset.OFF -> null
        ReverbPreset.SUBTLE -> "$pre,[rv_w]highpass=f=${250.coerceAtMost(nyq)},lowpass=f=${9_000.coerceAtMost(nyq)},aecho=0.8:0.75:19|31:0.28|0.18[rv_o],$tail"
        ReverbPreset.MEDIUM -> dualEcho(pre, tail, 300.coerceAtMost(nyq), 10_000.coerceAtMost(nyq), 1_600.coerceAtMost(nyq), -3.5f, null, "17|31|47", "0.42|0.34|0.24", "19|37|53", "83|167|271", "0.52|0.40|0.28", "89|179|283")
        ReverbPreset.DEEP -> dualEcho(pre, tail, 350.coerceAtMost(nyq), 12_000.coerceAtMost(nyq), 1_600.coerceAtMost(nyq), -5.5f, "acompressor=threshold=0.12:ratio=4:attack=2:release=80,", "11|19|29|37|47", "0.50|0.44|0.38|0.32|0.26", "13|23|31|41|53", "71|149|241|353|487|643", "0.66|0.58|0.50|0.42|0.33|0.25", "79|157|251|367|499|653")
    }
}

private fun dualEcho(
    pre: String, tail: String, hp: Int, lp: Int, eqF: Int, eqG: Float, comp: String?,
    dL1: String, g1: String, dR1: String, dL2: String, g2: String, dR2: String,
) = "$pre,[rv_w]highpass=f=$hp,lowpass=f=$lp,equalizer=f=$eqF:width_type=o:width=1.8:g=$eqG,${comp.orEmpty()}channelsplit=channel_layout=stereo[rv_wl][rv_wr]," +
    "[rv_wl]aecho=0.82:0.84:$dL1:$g1,aecho=0.84:0.86:$dL2:$g2[rv_l]," +
    "[rv_wr]aecho=0.82:0.84:$dR1:$g1,aecho=0.84:0.86:$dR2:$g2[rv_r]," +
    "[rv_l][rv_r]amerge=inputs=2,aformat=sample_fmts=fltp:channel_layouts=stereo[rv_o],$tail"

fun buildAudioAdvancedFilters(params: AudioAdvancedParams, effectiveSr: Int, useSoxr: Boolean, durationMs: Long? = null): String? {
    val p = params.sanitized(); val sr = effectiveSr.coerceAtLeast(1); val nyq = sr * 0.45f; val s = mutableListOf<String>()
    if (p.speedEnabled && abs(p.speedRatio - 1.0f) >= 0.005f) {
        val scaled = (sr * p.speedRatio).roundToInt().coerceAtLeast(1_000)
        s += "asetrate=$scaled"; s += if (useSoxr) "aresample=$sr:resampler=soxr:precision=28" else "aresample=$sr"
    }
    if (p.highpassEnabled) s += "highpass=f=${p.highpassFreqHz.coerceAtMost(nyq.roundToInt().coerceAtLeast(20))}"
    if (p.lowpassEnabled && p.lowpassFreqHz < nyq) s += "lowpass=f=${p.lowpassFreqHz}"
    if (p.djBassSplit) {
        val low = mutableListOf("lowpass=f=150", "pan=stereo|c0=0.68*c0+0.32*c1|c1=0.32*c0+0.68*c1").apply {
            if (abs(p.bassGainDb) >= 0.05f && p.bassFreqHz < nyq) add("lowshelf=f=${p.bassFreqHz}:g=${p.bassGainDb.fmt1()}")
            add("equalizer=f=120:width_type=o:width=1.2:g=1.2")
        }
        val high = mutableListOf("highpass=f=150").apply {
            pushEqFilters(this, p, nyq, includeBass = false)
            if (p.stereoEnabled && p.stereoWidth > 1.005f) add("extrastereo=m=${p.stereoWidth.fmt2()}")
        }
        s += "aformat=sample_fmts=fltp:channel_layouts=stereo,asplit=2[dj_l][dj_h],[dj_l]${low.joinToString(",")}[dj_bf],[dj_h]${high.joinToString(",")}[dj_wt],[dj_bf][dj_wt]amix=inputs=2:weights=1.08 1:normalize=0"
    } else {
        pushEqFilters(s, p, nyq, includeBass = true)
        if (p.stereoEnabled && p.stereoWidth > 1.005f) s += "aformat=sample_fmts=fltp:channel_layouts=stereo,extrastereo=m=${p.stereoWidth.fmt2()}"
    }
    if (p.reverbEnabled) buildReverbBranch(p.reverbPreset, p.reverbMix, nyq)?.let { s += it }
    if (p.normalizeEnabled) s += "dynaudnorm=f=150:g=15:p=0.95"
    if (p.loudnormEnabled) {
        s += "loudnorm=I=${p.loudnormTargetLufs}:TP=-1.5:LRA=11"
    } else if (p.normalizeEnabled) {
        s += "dynaudnorm=f=150:g=15:p=0.95"
    }
    if (p.fadeInSec >= 0.05f) {
        s += "afade=t=in:st=0:d=${p.fadeInSec.fmt2()}"
    }
    if (p.fadeOutSec >= 0.05f && durationMs != null && durationMs > 0L) {
        val rawSec = durationMs / 1000.0f
        val effectiveSec = if (p.speedEnabled && abs(p.speedRatio - 1.0f) >= 0.005f) rawSec / p.speedRatio else rawSec
        val startOut = (effectiveSec - p.fadeOutSec).coerceAtLeast(0.0f)
        s += "afade=t=out:st=${startOut.fmt2()}:d=${p.fadeOutSec.fmt2()}"
    }
    if (p.limiterEnabled) s += if (p.limiterProfile == LimiterProfile.SMOOTH) "alimiter=limit=0.98:attack=7:release=100" else "alimiter=limit=0.98:attack=5:release=60"
    return s.takeIf { it.isNotEmpty() }?.joinToString(",")
}

fun buildAudioArgs(opts: AudioOptions): Result<AudioPlan> {
    when (val mode = opts.audioMode.trim().lowercase(Locale.ROOT)) {
        "mute" -> return Result.success(AudioPlan(listOf("-an"), false))
        "copy" -> return Result.success(AudioPlan(listOf("-c:a", "copy"), false))
        "encode", "replace" -> Unit
        else -> return audioErr("audio_mode '$mode' tidak dikenal.")
    }
    if (opts.audioCodec.equals("copy", true)) return Result.success(AudioPlan(listOf("-c:a", "copy"), false))

    val codec = AudioCodec.parse(opts.audioCodec).getOrElse { return Result.failure(it) }
    checkAudioContainer(codec, opts.containerExt).getOrElse { return Result.failure(it) }

    val args = mutableListOf("-c:a", codec.ffmpegEncoder)
    fun addFdkRate(defBr: Int, range: IntRange) {
        args += "-afterburner"; args += "1"
        val vbr = parseFdkVbr(opts.vbrMode)
        if (vbr != null) args += listOf("-vbr", "$vbr") else args += listOf("-b:a", "${(opts.bitrateKbps ?: defBr).coerceIn(range)}k")
    }
    when (codec) {
        AudioCodec.FDK_AAC -> { args += listOf("-profile:a", "aac_low"); addFdkRate(128, 32..512) }
        AudioCodec.FDK_AAC_HE -> { args += listOf("-profile:a", "aac_he"); addFdkRate(64, 24..128) }
        AudioCodec.FDK_AAC_HE_V2 -> { args += listOf("-profile:a", "aac_he_v2", "-ac", "2"); addFdkRate(32, 16..64) }
        AudioCodec.FDK_XHE_AAC -> args += listOf("-b:a", "${(opts.bitrateKbps ?: 64).coerceIn(12, 512)}k")
        AudioCodec.AAC -> args += listOf("-b:a", "${(opts.bitrateKbps ?: 128).coerceIn(32, 512)}k")
        AudioCodec.OPUS -> args += listOf("-application", "audio", "-b:a", "${(opts.bitrateKbps ?: 96).coerceIn(12, 510)}k", "-vbr", parseOpusVbr(opts.vbrMode), "-compression_level", "10")
        AudioCodec.AC3, AudioCodec.EAC3 -> args += listOf("-b:a", "${(opts.bitrateKbps ?: 192).coerceIn(64, 640)}k")
        AudioCodec.FLAC -> {
            args += listOf("-compression_level", "5")
            when (opts.bitDepth) {
                16 -> args += listOf("-sample_fmt", "s16")
                24 -> args += listOf("-sample_fmt", "s32")
                else -> Unit
            }
        }
        else -> Unit
    }

    val sr = resolveSampleRate(codec, opts.sampleRate?.takeIf { it > 0 } ?: 48_000)
    args += listOf("-ar", "$sr")

    // HE-V2 sudah di-lock stereo (-ac 2) di atas
    if (codec != AudioCodec.FDK_AAC_HE_V2) {
        when (opts.channels?.trim()?.lowercase(Locale.ROOT)) {
            "mono", "1" -> args += listOf("-ac", "1")
            "stereo", "2" -> args += listOf("-ac", "2")
        }
    }

    val profile = AudioTuneProfile.from(opts.tuneProfile)
    val filter = if (!opts.paramsEnabled) null else {
        val adv = if (profile == AudioTuneProfile.CUSTOM) opts.advanced ?: AudioAdvancedParams.fromJson(opts.customParams) else AudioAdvancedParams.fromProfile(profile)
        adv?.let { buildAudioAdvancedFilters(it, sr, opts.useSoxr, opts.durationMs) }
    }

    val af = mutableListOf<String>()
    if (filter != null || opts.useSoxr) af += "aformat=sample_fmts=fltp"
    if (opts.useSoxr) af += "aresample=$sr:resampler=soxr:precision=28" else if (filter != null) af += "aresample=$sr"
    if (filter != null) af += filter

    var needShortest = false
    if (opts.padAudioToVideo) {
        val ms = opts.durationMs?.takeIf { it > 0L }
        if (ms != null) af += String.format(Locale.ROOT, "apad=whole_dur=%.3f", ms / 1000.0)
        else { af += "apad"; needShortest = true }
    }
    if (af.isNotEmpty()) args += listOf("-af", af.joinToString(","))
    return Result.success(AudioPlan(args, needShortest))
}
