package com.scott.aeroshi.presets

import android.util.Log
import org.json.JSONObject
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private const val LOG_TAG = "AeroshiCore"

// --- Preset filtergraph constants (audio_params.rs) ---

private const val SIGNATURE_FILTERS =
    "equalizer=f=300:width_type=o:width=1.5:g=-2.0," +
        "equalizer=f=2500:width_type=o:width=1.8:g=1.5," +
        "highshelf=f=9000:g=2.0," +
        "extrastereo=m=1.32," +
        "alimiter=limit=0.98:attack=5:release=60"

private const val ENHANCED_FILTERS =
    "highpass=f=40," +
        "bass=g=1.5:f=120," +
        "equalizer=f=200:width_type=h:width=100:g=1.0," +
        "equalizer=f=600:width_type=h:width=300:g=-0.8," +
        "equalizer=f=1800:width_type=h:width=1000:g=2.1," +
        "equalizer=f=3500:width_type=h:width=1000:g=-2.0," +
        "aecho=1.0:0.08:20:0.005," +
        "stereotools=mlev=1.27:slev=0.95," +
        "dynaudnorm=f=150:g=15:p=0.95," +
        "alimiter=limit=0.98"

private const val FLOW_FILTERS =
    "equalizer=f=250:width_type=o:width=1.5:g=-1.5," +
        "lowshelf=f=100:g=2," +
        "highshelf=f=12000:g=1.5," +
        "extrastereo=m=1.15," +
        "alimiter=limit=0.98:attack=7:release=100"

private const val CLEAR_FILTERS =
    "highpass=f=40," +
        "equalizer=f=300:width_type=o:width=1:g=-3," +
        "equalizer=f=4000:width_type=o:width=1:g=2," +
        "alimiter=limit=0.98:attack=5:release=60"

private const val DJ_FILTERS =
    "aformat=sample_fmts=fltp:channel_layouts=stereo," +
        "asplit=2[low][high];" +
        "[low]lowpass=f=150,pan=stereo|c0=0.68*c0+0.32*c1|c1=0.32*c0+0.68*c1,lowshelf=f=68:g=4.0,equalizer=f=120:width_type=o:width=1.2:g=1.2[bass_front];" +
        "[high]highpass=f=150,equalizer=f=300:width_type=o:width=1.5:g=-2.0,equalizer=f=2500:width_type=o:width=1.8:g=1.5,highshelf=f=9000:g=2.0,extrastereo=m=1.45[wide_top];" +
        "[bass_front][wide_top]amix=inputs=2:weights=1.08 1:normalize=0," +
        "alimiter=limit=0.98:attack=5:release=60"

private const val BALANCED_FILTERS =
    "highpass=f=30," +
        "alimiter=limit=0.98:attack=5:release=60"

private const val BASS_FILTERS =
    "highpass=f=30," +
        "bass=g=3.5:f=95," +
        "equalizer=f=300:width_type=o:width=1.4:g=-1.5," +
        "alimiter=limit=0.98:attack=5:release=60"

private const val VOCAL_FILTERS =
    "highpass=f=80," +
        "equalizer=f=280:width_type=o:width=1.4:g=-2.5," +
        "equalizer=f=3000:width_type=o:width=1.6:g=2.0," +
        "dynaudnorm=f=150:g=15:p=0.95," +
        "alimiter=limit=0.98:attack=5:release=60"

private const val BRIGHT_FILTERS =
    "highpass=f=40," +
        "equalizer=f=300:width_type=o:width=1.5:g=-2.0," +
        "equalizer=f=3200:width_type=o:width=1.8:g=2.2," +
        "highshelf=f=9500:g=3.0," +
        "extrastereo=m=1.25," +
        "alimiter=limit=0.98:attack=5:release=60"

private const val NORMALIZE_FILTERS =
    "highpass=f=30," +
        "dynaudnorm=f=150:g=15:p=0.95," +
        "alimiter=limit=0.98:attack=5:release=60"

// --- Enums & Models ---

enum class AudioCodec(val ffmpegEncoder: String) {
    FDK_AAC("libfdk_aac"),
    FDK_AAC_HE("libfdk_aac"),
    FDK_AAC_HE_V2("libfdk_aac"),
    FDK_XHE_AAC("libfdk_xhe_aac"),
    AAC("aac"),
    OPUS("libopus"),
    AC3("ac3"),
    EAC3("eac3"),
    FLAC("flac"),
    ALAC("alac"),
    PCM_S16LE("pcm_s16le"),
    PCM_S24LE("pcm_s24le"),
    PCM_F32LE("pcm_f32le");

    val isPcm: Boolean
        get() = this == PCM_S16LE || this == PCM_S24LE || this == PCM_F32LE

    val isLossless: Boolean
        get() = this == FLAC || this == ALAC || isPcm

    companion object {
        fun parse(raw: String): Result<AudioCodec> = when (val key = raw.trim().lowercase(Locale.ROOT)) {
            "libfdk_aac", "fdk_aac", "aac_lc" -> Result.success(FDK_AAC)
            "libfdk_aac_he", "fdk_aac_he", "aac_he" -> Result.success(FDK_AAC_HE)
            "libfdk_aac_hev2", "fdk_aac_hev2", "aac_he_v2" -> Result.success(FDK_AAC_HE_V2)
            "libfdk_xhe_aac", "xhe_aac" -> Result.success(FDK_XHE_AAC)
            "aac" -> Result.success(AAC)
            "libopus", "opus" -> Result.success(OPUS)
            "ac3" -> Result.success(AC3)
            "eac3", "ec3" -> Result.success(EAC3)
            "flac" -> Result.success(FLAC)
            "alac" -> Result.success(ALAC)
            "pcm_s16le", "pcm16", "wav" -> Result.success(PCM_S16LE)
            "pcm_s24le", "pcm24", "wav24" -> Result.success(PCM_S24LE)
            "pcm_f32le", "pcm32f", "wav32f" -> Result.success(PCM_F32LE)
            else -> audioErr("audio_codec '$key' tidak didukung.")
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
            val key = raw?.trim()?.lowercase(Locale.ROOT) ?: return SIGNATURE
            return entries.firstOrNull { key in it.aliases } ?: SIGNATURE
        }
    }
}

enum class LimiterProfile(val wireName: String) {
    FAST("fast"),
    SMOOTH("smooth");

    companion object {
        fun fromWire(raw: String?): LimiterProfile =
            if (raw?.trim()?.lowercase(Locale.ROOT) == "smooth") SMOOTH else FAST
    }
}

enum class ReverbPreset(val wireName: String) {
    OFF("off"),
    SUBTLE("subtle"),
    MEDIUM("medium"),
    DEEP("deep");

    companion object {
        fun fromWire(raw: String?): ReverbPreset = when (raw?.trim()?.lowercase(Locale.ROOT)) {
            "subtle" -> SUBTLE
            "medium" -> MEDIUM
            "deep" -> DEEP
            else -> OFF
        }
    }
}

data class AudioAdvancedParams(
    // 1. Filter & Pembersih Dasar
    val highpassEnabled: Boolean = false,
    val highpassFreqHz: Int = 30,       // 20..150 Hz
    val lowpassEnabled: Boolean = false,
    val lowpassFreqHz: Int = 16_000,    // 8000..20000 Hz

    // 2. EQ & Tone (32-bit float)
    val bassFreqHz: Int = 100,          // 60..150 Hz (lowshelf)
    val bassGainDb: Float = 0.0f,       // -6.0..8.0 dB
    val mudFreqHz: Int = 280,           // 200..400 Hz (equalizer)
    val mudGainDb: Float = 0.0f,        // -6.0..3.0 dB
    val presenceFreqHz: Int = 2_500,    // 1500..4500 Hz (equalizer)
    val presenceGainDb: Float = 0.0f,   // -4.0..5.0 dB
    val highFreqHz: Int = 10_000,       // 8000..14000 Hz (highshelf)
    val highGainDb: Float = 0.0f,       // -4.0..6.0 dB

    // 3. Ruang, Tempo & Stereo
    val stereoEnabled: Boolean = false,
    val stereoWidth: Float = 1.15f,     // 1.00..1.60
    val speedEnabled: Boolean = false,
    val speedRatio: Float = 0.90f,      // 0.75..1.25
    val reverbEnabled: Boolean = false,
    val reverbPreset: ReverbPreset = ReverbPreset.OFF,
    val reverbMix: Float = 0.30f,       // 0.00..0.50
    val djBassSplit: Boolean = false,

    // 4. Dinamika & Pengaman
    val normalizeEnabled: Boolean = false,
    val limiterEnabled: Boolean = true,
    val limiterProfile: LimiterProfile = LimiterProfile.FAST,
) {
    fun sanitized(): AudioAdvancedParams = copy(
        highpassFreqHz = highpassFreqHz.coerceIn(20, 150),
        lowpassFreqHz = lowpassFreqHz.coerceIn(8_000, 20_000),
        bassFreqHz = bassFreqHz.coerceIn(60, 150),
        bassGainDb = clampFloat(bassGainDb, -6.0f, 8.0f, 0.0f),
        mudFreqHz = mudFreqHz.coerceIn(200, 400),
        mudGainDb = clampFloat(mudGainDb, -6.0f, 3.0f, 0.0f),
        presenceFreqHz = presenceFreqHz.coerceIn(1_500, 4_500),
        presenceGainDb = clampFloat(presenceGainDb, -4.0f, 5.0f, 0.0f),
        highFreqHz = highFreqHz.coerceIn(8_000, 14_000),
        highGainDb = clampFloat(highGainDb, -4.0f, 6.0f, 0.0f),
        stereoWidth = clampFloat(stereoWidth, 1.00f, 1.60f, 1.15f),
        speedRatio = clampFloat(speedRatio, 0.75f, 1.25f, 1.0f),
        reverbMix = clampFloat(reverbMix, 0.0f, 0.50f, 0.30f),
    )

    companion object {
        fun fromProfile(profile: AudioTuneProfile): AudioAdvancedParams = when (profile) {
            AudioTuneProfile.SIGNATURE -> AudioAdvancedParams(
                mudFreqHz = 300,
                mudGainDb = -2.0f,
                presenceFreqHz = 2_500,
                presenceGainDb = 1.5f,
                highFreqHz = 9_000,
                highGainDb = 2.0f,
                stereoEnabled = true,
                stereoWidth = 1.32f,
                limiterEnabled = true,
                limiterProfile = LimiterProfile.FAST,
            )
            AudioTuneProfile.ENHANCED -> AudioAdvancedParams(
                highpassEnabled = true,
                highpassFreqHz = 40,
                bassFreqHz = 120,
                bassGainDb = 1.5f,
                mudFreqHz = 300,
                mudGainDb = -0.8f,
                presenceFreqHz = 1_800,
                presenceGainDb = 2.1f,
                reverbEnabled = true,
                reverbPreset = ReverbPreset.SUBTLE,
                reverbMix = 0.12f,
                normalizeEnabled = true,
                limiterEnabled = true,
                limiterProfile = LimiterProfile.FAST,
            )
            AudioTuneProfile.SLOWED -> AudioAdvancedParams(
                bassFreqHz = 100,
                bassGainDb = 2.0f,
                mudFreqHz = 250,
                mudGainDb = -1.5f,
                highFreqHz = 12_000,
                highGainDb = 1.5f,
                speedEnabled = true,
                speedRatio = 0.90f,
                reverbEnabled = true,
                reverbPreset = ReverbPreset.DEEP,
                reverbMix = 0.30f,
                limiterEnabled = true,
                limiterProfile = LimiterProfile.SMOOTH,
            )
            AudioTuneProfile.FLOW -> AudioAdvancedParams(
                bassFreqHz = 100,
                bassGainDb = 2.0f,
                mudFreqHz = 250,
                mudGainDb = -1.5f,
                highFreqHz = 12_000,
                highGainDb = 1.5f,
                stereoEnabled = true,
                stereoWidth = 1.15f,
                limiterEnabled = true,
                limiterProfile = LimiterProfile.SMOOTH,
            )
            AudioTuneProfile.CLEAR -> AudioAdvancedParams(
                highpassEnabled = true,
                highpassFreqHz = 40,
                mudFreqHz = 300,
                mudGainDb = -3.0f,
                presenceFreqHz = 4_000,
                presenceGainDb = 2.0f,
                limiterEnabled = true,
                limiterProfile = LimiterProfile.FAST,
            )
            AudioTuneProfile.DJ -> AudioAdvancedParams(
                bassFreqHz = 68,
                bassGainDb = 4.0f,
                mudFreqHz = 300,
                mudGainDb = -2.0f,
                presenceFreqHz = 2_500,
                presenceGainDb = 1.5f,
                highFreqHz = 9_000,
                highGainDb = 2.0f,
                stereoEnabled = true,
                stereoWidth = 1.45f,
                djBassSplit = true,
                limiterEnabled = true,
                limiterProfile = LimiterProfile.FAST,
            )
            AudioTuneProfile.BALANCED -> AudioAdvancedParams(
                highpassEnabled = true,
                highpassFreqHz = 30,
                limiterEnabled = true,
                limiterProfile = LimiterProfile.FAST,
            )
            AudioTuneProfile.BASS -> AudioAdvancedParams(
                highpassEnabled = true,
                highpassFreqHz = 30,
                bassFreqHz = 95,
                bassGainDb = 3.5f,
                mudFreqHz = 300,
                mudGainDb = -1.5f,
                limiterEnabled = true,
                limiterProfile = LimiterProfile.FAST,
            )
            AudioTuneProfile.VOCAL -> AudioAdvancedParams(
                highpassEnabled = true,
                highpassFreqHz = 80,
                mudFreqHz = 280,
                mudGainDb = -2.5f,
                presenceFreqHz = 3_000,
                presenceGainDb = 2.0f,
                normalizeEnabled = true,
                limiterEnabled = true,
                limiterProfile = LimiterProfile.FAST,
            )
            AudioTuneProfile.BRIGHT -> AudioAdvancedParams(
                highpassEnabled = true,
                highpassFreqHz = 40,
                mudFreqHz = 300,
                mudGainDb = -2.0f,
                presenceFreqHz = 3_200,
                presenceGainDb = 2.2f,
                highFreqHz = 9_500,
                highGainDb = 3.0f,
                stereoEnabled = true,
                stereoWidth = 1.25f,
                limiterEnabled = true,
                limiterProfile = LimiterProfile.FAST,
            )
            AudioTuneProfile.NORMALIZE -> AudioAdvancedParams(
                highpassEnabled = true,
                highpassFreqHz = 30,
                normalizeEnabled = true,
                limiterEnabled = true,
                limiterProfile = LimiterProfile.FAST,
            )
            AudioTuneProfile.CUSTOM -> AudioAdvancedParams()
        }

        fun fromJson(rawJson: String?): AudioAdvancedParams? {
            val trimmed = rawJson?.trim()?.takeIf { it.isNotEmpty() } ?: return null
            if (!trimmed.startsWith('{')) {
                Log.w(LOG_TAG, "audio_custom_params ditolak: wajib JSON AudioAdvancedParams (mode GUI).")
                return null
            }
            return try {
                val obj = JSONObject(trimmed)
                val def = AudioAdvancedParams()
                fun optStr(key: String): String? =
                    if (obj.has(key) && !obj.isNull(key)) obj.optString(key) else null

                AudioAdvancedParams(
                    highpassEnabled = obj.optBoolean("highpass_enabled", def.highpassEnabled),
                    highpassFreqHz = obj.optInt("highpass_freq_hz", def.highpassFreqHz),
                    lowpassEnabled = obj.optBoolean("lowpass_enabled", def.lowpassEnabled),
                    lowpassFreqHz = obj.optInt("lowpass_freq_hz", def.lowpassFreqHz),
                    bassFreqHz = obj.optInt("bass_freq_hz", def.bassFreqHz),
                    bassGainDb = obj.optDouble("bass_gain_db", def.bassGainDb.toDouble()).toFloat(),
                    mudFreqHz = obj.optInt("mud_freq_hz", def.mudFreqHz),
                    mudGainDb = obj.optDouble("mud_gain_db", def.mudGainDb.toDouble()).toFloat(),
                    presenceFreqHz = obj.optInt("presence_freq_hz", def.presenceFreqHz),
                    presenceGainDb = obj.optDouble("presence_gain_db", def.presenceGainDb.toDouble()).toFloat(),
                    highFreqHz = obj.optInt("high_freq_hz", def.highFreqHz),
                    highGainDb = obj.optDouble("high_gain_db", def.highGainDb.toDouble()).toFloat(),
                    stereoEnabled = obj.optBoolean("stereo_enabled", def.stereoEnabled),
                    stereoWidth = obj.optDouble("stereo_width", def.stereoWidth.toDouble()).toFloat(),
                    speedEnabled = obj.optBoolean("speed_enabled", def.speedEnabled),
                    speedRatio = obj.optDouble("speed_ratio", def.speedRatio.toDouble()).toFloat(),
                    reverbEnabled = obj.optBoolean("reverb_enabled", def.reverbEnabled),
                    reverbPreset = ReverbPreset.fromWire(optStr("reverb_preset")),
                    reverbMix = obj.optDouble("reverb_mix", def.reverbMix.toDouble()).toFloat(),
                    djBassSplit = obj.optBoolean("dj_bass_split", def.djBassSplit),
                    normalizeEnabled = obj.optBoolean("normalize_enabled", def.normalizeEnabled),
                    limiterEnabled = obj.optBoolean("limiter_enabled", def.limiterEnabled),
                    limiterProfile = LimiterProfile.fromWire(optStr("limiter_profile")),
                )
            } catch (e: Exception) {
                Log.w(LOG_TAG, "Gagal parse JSON AudioAdvancedParams: ${e.message}")
                null
            }
        }
    }
}

data class AudioOptions(
    val audioMode: String,
    val audioCodec: String,
    val bitrateKbps: Int? = null,
    val vbrMode: String? = null,
    val sampleRate: Int? = null,
    val useSoxr: Boolean = true,
    val paramsEnabled: Boolean = false,
    val tuneProfile: String? = null,
    val customParams: String? = null,
    val advanced: AudioAdvancedParams? = null,
    val padAudioToVideo: Boolean = false,
    val durationMs: Long? = null,
    val containerExt: String,
    val channels: Int? = null,            // null = Original, 1 = Mono, 2 = Stereo (HE-AACv2 tetap dikunci 2)
    val soxrPrecision: Int = 28,
    val soxrDither: String = "default",
    val soxrCutoff: Float = 0.95f,
    val soxrCheby: Boolean = false,
    val outputSampleFmt: String? = null,  // null = biarkan encoder memilih default
    val fdkAfterburner: Boolean = true,
    val opusApplication: String = "audio",
    val opusCompressionLevel: Int = 10,
    val opusFrameDurationMs: Float? = null,
    val flacCompressionLevel: Int = 5,
)

data class AudioPlan(
    val args: List<String>,
    val needShortest: Boolean,
)

// --- Helpers ---

private fun <T> audioErr(msg: String): Result<T> = Result.failure(IllegalArgumentException(msg))

private fun clampFloat(value: Float, min: Float, max: Float, fallback: Float): Float =
    if (value.isFinite()) value.coerceIn(min, max) else fallback

private fun Float.fmt1(): String = String.format(Locale.ROOT, "%.1f", this)
private fun Float.fmt2(): String = String.format(Locale.ROOT, "%.2f", this)

private val SR_OPUS = intArrayOf(8_000, 12_000, 16_000, 24_000, 48_000)
private val SR_AC3_HEV2 = intArrayOf(32_000, 44_100, 48_000)
private val SR_FDK_HE = intArrayOf(16_000, 22_050, 24_000, 32_000, 44_100, 48_000)
private val SR_FDK_XHE = intArrayOf(8_000, 12_000, 16_000, 22_050, 24_000, 32_000, 44_100, 48_000)
private val SR_AAC = intArrayOf(8_000, 11_025, 12_000, 16_000, 22_050, 24_000, 32_000, 44_100, 48_000, 64_000, 88_200, 96_000)
private val VALID_OPUS_FRAME_MS = floatArrayOf(2.5f, 5f, 10f, 20f, 40f, 60f)

private fun buildSoxrAresample(
    effectiveSr: Int,
    precision: Int = 28,
    dither: String = "default",
    cutoff: Float = 0.95f,
    cheby: Boolean = false,
): String = buildList {
    add("aresample=$effectiveSr")
    add("resampler=soxr")
    add("precision=${precision.coerceIn(15, 33)}")
    val normDither = dither.trim().lowercase(Locale.ROOT)
    if (normDither.isNotEmpty() && normDither != "default") {
        add("dither_method=$normDither")
    }
    val safeCutoff = clampFloat(cutoff, 0.80f, 0.99f, 0.95f)
    if (abs(safeCutoff - 0.95f) > 0.001f) {
        add("cutoff=${safeCutoff.fmt2()}")
    }
    if (cheby) {
        add("cheby=1")
    }
}.joinToString(":")

private fun resolveSafeAudioSampleFmt(codec: AudioCodec, requested: String?): String? {
    val fmt = requested?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() } ?: return null
    return when (codec) {
        AudioCodec.PCM_S16LE, AudioCodec.PCM_S24LE, AudioCodec.PCM_F32LE -> null
        AudioCodec.FDK_AAC, AudioCodec.FDK_AAC_HE, AudioCodec.FDK_AAC_HE_V2, AudioCodec.FDK_XHE_AAC -> "s16"
        AudioCodec.OPUS -> when (fmt) {
            "s16" -> "s16"
            "fltp", "flt" -> "flt"
            else -> null
        }
        AudioCodec.FLAC -> when (fmt) {
            "s16" -> "s16"
            "s24", "s32" -> "s32"
            else -> null
        }
        AudioCodec.ALAC -> when (fmt) {
            "s16", "s16p" -> "s16p"
            "s24", "s32", "s32p" -> "s32p"
            else -> null
        }
        AudioCodec.AAC, AudioCodec.AC3, AudioCodec.EAC3 -> "fltp"
    }
}

private fun checkAudioContainer(codec: AudioCodec, rawExt: String): Result<Unit> {
    val ext = rawExt.trim().trimStart('.').lowercase(Locale.ROOT)
    return when {
        ext == "mp4" && codec == AudioCodec.OPUS ->
            audioErr("Audio libopus tidak didukung di container .mp4. Gunakan .mkv atau .webm.")
        ext == "webm" && codec != AudioCodec.OPUS ->
            audioErr("Container .webm hanya mendukung audio libopus. Gunakan .mkv untuk codec audio lain.")
        ext in setOf("mp4", "m4v", "m4a") && codec.isPcm ->
            audioErr("Audio PCM/WAV tidak didukung di container .mp4/.m4a. Gunakan .mkv, .mov, atau .wav.")
        ext == "mov" && (codec == AudioCodec.OPUS || codec == AudioCodec.FLAC) ->
            audioErr("Audio ${codec.ffmpegEncoder} tidak didukung di container .mov. Gunakan .mkv.")
        ext == "ts" && (codec.isPcm || codec == AudioCodec.ALAC || codec == AudioCodec.OPUS || codec == AudioCodec.FLAC) ->
            audioErr("Audio ${codec.ffmpegEncoder} tidak didukung di container .ts. Gunakan .mkv.")
        ext == "m2ts" && (codec == AudioCodec.OPUS || codec == AudioCodec.FLAC || codec == AudioCodec.ALAC) ->
            audioErr("Audio ${codec.ffmpegEncoder} tidak didukung di container .m2ts. Gunakan .mkv.")
        ext == "mxf" && !codec.isPcm ->
            audioErr("Container .mxf memerlukan audio PCM (pcm_s16le / pcm_s24le / pcm_f32le).")
        ext == "wav" && !codec.isPcm ->
            audioErr("Container .wav hanya mendukung PCM (pcm_s16le / pcm_s24le / pcm_f32le).")
        ext == "flac" && codec != AudioCodec.FLAC ->
            audioErr("Container .flac hanya mendukung audio flac.")
        ext in setOf("opus", "ogg") && codec != AudioCodec.OPUS ->
            audioErr("Container .opus/.ogg hanya mendukung audio libopus.")
        ext == "ac3" && codec != AudioCodec.AC3 ->
            audioErr("Container .ac3 hanya mendukung audio ac3.")
        ext == "eac3" && codec != AudioCodec.EAC3 ->
            audioErr("Container .eac3 hanya mendukung audio eac3.")
        else -> Result.success(Unit)
    }
}

private fun snapSampleRate(requested: Int, allowed: IntArray, fallback: Int, codecName: String): Int =
    if (allowed.contains(requested)) {
        requested
    } else {
        Log.w(LOG_TAG, "Sample rate ${requested}Hz tidak didukung oleh $codecName, dialihkan ke ${fallback}Hz")
        fallback
    }

private fun resolveSampleRate(codec: AudioCodec, sr: Int): Int = when (codec) {
    AudioCodec.OPUS -> snapSampleRate(sr, SR_OPUS, 48_000, "libopus")
    AudioCodec.AC3, AudioCodec.EAC3 -> snapSampleRate(sr, SR_AC3_HEV2, 48_000, codec.ffmpegEncoder)
    AudioCodec.FDK_AAC_HE_V2 -> snapSampleRate(sr, SR_AC3_HEV2, 48_000, "libfdk_aac (he-v2)")
    AudioCodec.FDK_AAC_HE -> snapSampleRate(sr, SR_FDK_HE, 48_000, "libfdk_aac (he)")
    AudioCodec.FDK_XHE_AAC -> snapSampleRate(sr, SR_FDK_XHE, 48_000, "libfdk_xhe_aac")
    AudioCodec.FDK_AAC, AudioCodec.AAC -> snapSampleRate(sr, SR_AAC, 48_000, codec.ffmpegEncoder)
    AudioCodec.FLAC, AudioCodec.ALAC, AudioCodec.PCM_S16LE, AudioCodec.PCM_S24LE, AudioCodec.PCM_F32LE -> sr
}

private fun parseFdkVbr(raw: String?): Int? {
    val s = raw?.trim()?.lowercase(Locale.ROOT) ?: return null
    val num = s.removePrefix("vbr").trim().toIntOrNull() ?: return null
    return num.takeIf { it in 1..5 }
}

private fun parseOpusVbr(raw: String?): String = when (raw?.trim()?.lowercase(Locale.ROOT)) {
    "off", "cbr", "0" -> "off"
    "constrained", "cvbr" -> "constrained"
    else -> "on"
}

// --- Filtergraph Builders ---

private fun pushEqFilters(
    target: MutableList<String>,
    p: AudioAdvancedParams,
    nyquist: Float,
    includeBass: Boolean,
) {
    if (includeBass && abs(p.bassGainDb) >= 0.05f && p.bassFreqHz.toFloat() < nyquist) {
        target += "lowshelf=f=${p.bassFreqHz}:g=${p.bassGainDb.fmt1()}"
    }
    if (abs(p.mudGainDb) >= 0.05f && p.mudFreqHz.toFloat() < nyquist) {
        target += "equalizer=f=${p.mudFreqHz}:width_type=o:width=1.5:g=${p.mudGainDb.fmt1()}"
    }
    if (abs(p.presenceGainDb) >= 0.05f && p.presenceFreqHz.toFloat() < nyquist) {
        target += "equalizer=f=${p.presenceFreqHz}:width_type=o:width=1.6:g=${p.presenceGainDb.fmt1()}"
    }
    if (abs(p.highGainDb) >= 0.05f && p.highFreqHz.toFloat() < nyquist) {
        target += "highshelf=f=${p.highFreqHz}:g=${p.highGainDb.fmt1()}"
    }
}

private fun buildDjBranch(p: AudioAdvancedParams, nyquist: Float): String {
    val lowChain = mutableListOf(
        "lowpass=f=150",
        "pan=stereo|c0=0.68*c0+0.32*c1|c1=0.32*c0+0.68*c1",
    )
    if (abs(p.bassGainDb) >= 0.05f && p.bassFreqHz.toFloat() < nyquist) {
        lowChain += "lowshelf=f=${p.bassFreqHz}:g=${p.bassGainDb.fmt1()}"
    }
    lowChain += "equalizer=f=120:width_type=o:width=1.2:g=1.2"

    val highChain = mutableListOf("highpass=f=150")
    pushEqFilters(highChain, p, nyquist, includeBass = false)
    if (p.stereoEnabled && p.stereoWidth > 1.005f) {
        highChain += "extrastereo=m=${p.stereoWidth.fmt2()}"
    }

    return "aformat=sample_fmts=fltp:channel_layouts=stereo," +
        "asplit=2[dj_l][dj_h];" +
        "[dj_l]${lowChain.joinToString(",")}[dj_bf];" +
        "[dj_h]${highChain.joinToString(",")}[dj_wt];" +
        "[dj_bf][dj_wt]amix=inputs=2:weights=1.08 1:normalize=0"
}

private fun buildReverbBranch(preset: ReverbPreset, mix: Float, nyquist: Float): String? {
    if (preset == ReverbPreset.OFF || mix < 0.01f) return null
    val nyqInt = nyquist.roundToInt().coerceAtLeast(1_000)
    val mixStr = mix.fmt2()

    return when (preset) {
        ReverbPreset.OFF -> null
        ReverbPreset.SUBTLE -> {
            val hp = 250.coerceAtMost(nyqInt)
            val lp = 9_000.coerceAtMost(nyqInt)
            "aformat=sample_fmts=fltp:channel_layouts=stereo," +
                "asplit=2[rv_d][rv_w];" +
                "[rv_w]highpass=f=$hp,lowpass=f=$lp,aecho=0.8:0.75:19|31:0.28|0.18[rv_o];" +
                "[rv_d][rv_o]amix=inputs=2:weights=1 $mixStr:normalize=0"
        }
        ReverbPreset.MEDIUM -> {
            val hp = 300.coerceAtMost(nyqInt)
            val lp = 10_000.coerceAtMost(nyqInt)
            val eqF = 1_600.coerceAtMost(nyqInt)
            "aformat=sample_fmts=fltp:channel_layouts=stereo," +
                "asplit=2[rv_d][rv_w];" +
                "[rv_w]highpass=f=$hp,lowpass=f=$lp,equalizer=f=$eqF:width_type=o:width=1.8:g=-3.5,channelsplit=channel_layout=stereo[rv_wl][rv_wr];" +
                "[rv_wl]aecho=0.82:0.84:17|31|47:0.42|0.34|0.24,aecho=0.84:0.86:83|167|271:0.52|0.40|0.28[rv_l];" +
                "[rv_wr]aecho=0.82:0.84:19|37|53:0.42|0.34|0.24,aecho=0.84:0.86:89|179|283:0.52|0.40|0.28[rv_r];" +
                "[rv_l][rv_r]amerge=inputs=2,aformat=sample_fmts=fltp:channel_layouts=stereo[rv_o];" +
                "[rv_d][rv_o]amix=inputs=2:weights=1 $mixStr:normalize=0"
        }
        ReverbPreset.DEEP -> {
            val hp = 350.coerceAtMost(nyqInt)
            val lp = 12_000.coerceAtMost(nyqInt)
            val eqF = 1_600.coerceAtMost(nyqInt)
            "aformat=sample_fmts=fltp:channel_layouts=stereo," +
                "asplit=2[rv_d][rv_w];" +
                "[rv_w]highpass=f=$hp,lowpass=f=$lp,equalizer=f=$eqF:width_type=o:width=2.0:g=-5.5,acompressor=threshold=0.12:ratio=4:attack=2:release=80,channelsplit=channel_layout=stereo[rv_wl][rv_wr];" +
                "[rv_wl]aecho=0.81:0.83:11|19|29|37|47:0.50|0.44|0.38|0.32|0.26,aecho=0.85:0.88:71|149|241|353|487|643:0.66|0.58|0.50|0.42|0.33|0.25[rv_l];" +
                "[rv_wr]aecho=0.81:0.83:13|23|31|41|53:0.50|0.44|0.38|0.32|0.26,aecho=0.85:0.88:79|157|251|367|499|653:0.66|0.58|0.50|0.42|0.33|0.25[rv_r];" +
                "[rv_l][rv_r]amerge=inputs=2,aformat=sample_fmts=fltp:channel_layouts=stereo[rv_o];" +
                "[rv_d][rv_o]amix=inputs=2:weights=1 $mixStr:normalize=0"
        }
    }
}

fun buildAudioAdvancedFilters(
    params: AudioAdvancedParams,
    effectiveSr: Int,
    useSoxr: Boolean,
    soxrPrecision: Int = 28,
    soxrDither: String = "default",
    soxrCutoff: Float = 0.95f,
    soxrCheby: Boolean = false,
): String? {
    val p = params.sanitized()
    val safeSr = if (effectiveSr > 0) effectiveSr else 48_000
    val nyquist = safeSr * 0.45f
    val stages = mutableListOf<String>()

    // 1. Speed / Slowed
    if (p.speedEnabled && abs(p.speedRatio - 1.0f) >= 0.005f) {
        val scaledSr = (safeSr.toDouble() * p.speedRatio.toDouble()).roundToInt().coerceAtLeast(1_000)
        stages += "asetrate=$scaledSr"
        stages += if (useSoxr) {
            buildSoxrAresample(safeSr, soxrPrecision, soxrDither, soxrCutoff, soxrCheby)
        } else {
            "aresample=$safeSr"
        }
    }

    // 2. Highpass / Lowpass
    if (p.highpassEnabled) {
        val hp = p.highpassFreqHz.coerceAtMost(nyquist.roundToInt().coerceAtLeast(20))
        stages += "highpass=f=$hp"
    }
    if (p.lowpassEnabled && p.lowpassFreqHz.toFloat() < nyquist) {
        stages += "lowpass=f=${p.lowpassFreqHz}"
    }

    // 3. EQ & Stereo (atau digabung ke crossover DJ Bass-Split)
    if (p.djBassSplit) {
        stages += buildDjBranch(p, nyquist)
    } else {
        pushEqFilters(stages, p, nyquist, includeBass = true)
        if (p.stereoEnabled && p.stereoWidth > 1.005f) {
            stages += "aformat=sample_fmts=fltp:channel_layouts=stereo"
            stages += "extrastereo=m=${p.stereoWidth.fmt2()}"
        }
    }

    // 4. Reverb / Echo
    if (p.reverbEnabled) {
        buildReverbBranch(p.reverbPreset, p.reverbMix, nyquist)?.let { stages += it }
    }

    // 5. Dinamika & Pengaman
    if (p.normalizeEnabled) {
        stages += "dynaudnorm=f=150:g=15:p=0.95"
    }
    if (p.limiterEnabled) {
        stages += when (p.limiterProfile) {
            LimiterProfile.FAST -> "alimiter=limit=0.98:attack=5:release=60"
            LimiterProfile.SMOOTH -> "alimiter=limit=0.98:attack=7:release=100"
        }
    }

    return stages.takeIf { it.isNotEmpty() }?.joinToString(",")
}

private fun buildSlowedFilter(
    effectiveSr: Int,
    useSoxr: Boolean,
    soxrPrecision: Int = 28,
    soxrDither: String = "default",
    soxrCutoff: Float = 0.95f,
    soxrCheby: Boolean = false,
): String {
    val slowedSr = (effectiveSr.toDouble() * 0.90).roundToInt().coerceAtLeast(1)
    val resampler = if (useSoxr) {
        buildSoxrAresample(effectiveSr, soxrPrecision, soxrDither, soxrCutoff, soxrCheby)
    } else {
        "aresample=$effectiveSr"
    }
    return "asetrate=$slowedSr,$resampler," +
        "equalizer=f=250:width_type=o:width=1.5:g=-1.5," +
        "lowshelf=f=100:g=2," +
        "highshelf=f=12000:g=1.5," +
        "aformat=sample_fmts=fltp:channel_layouts=stereo," +
        "asplit=2[dry][wet];" +
        "[wet]highpass=f=350,lowpass=f=12000,equalizer=f=1600:width_type=o:width=2.0:g=-5.5,acompressor=threshold=0.12:ratio=4:attack=2:release=80,channelsplit=channel_layout=stereo[wL][wR];" +
        "[wL]aecho=0.81:0.83:11|19|29|37|47:0.50|0.44|0.38|0.32|0.26,aecho=0.85:0.88:71|149|241|353|487|643:0.66|0.58|0.50|0.42|0.33|0.25[rL];" +
        "[wR]aecho=0.81:0.83:13|23|31|41|53:0.50|0.44|0.38|0.32|0.26,aecho=0.85:0.88:79|157|251|367|499|653:0.66|0.58|0.50|0.42|0.33|0.25[rR];" +
        "[rL][rR]amerge=inputs=2,aformat=sample_fmts=fltp:channel_layouts=stereo[reverb];" +
        "[dry][reverb]amix=inputs=2:weights=1 0.30:normalize=0," +
        "alimiter=limit=0.98:attack=7:release=100"
}

private fun buildAudioFilters(
    paramsEnabled: Boolean,
    profile: AudioTuneProfile,
    effectiveSr: Int,
    useSoxr: Boolean,
    resolvedCustom: AudioAdvancedParams?,
    soxrPrecision: Int,
    soxrDither: String,
    soxrCutoff: Float,
    soxrCheby: Boolean,
): String? {
    if (!paramsEnabled) return null
    return when (profile) {
        AudioTuneProfile.SIGNATURE -> SIGNATURE_FILTERS
        AudioTuneProfile.ENHANCED -> ENHANCED_FILTERS
        AudioTuneProfile.SLOWED -> buildSlowedFilter(
            effectiveSr, useSoxr, soxrPrecision, soxrDither, soxrCutoff, soxrCheby,
        )
        AudioTuneProfile.FLOW -> FLOW_FILTERS
        AudioTuneProfile.CLEAR -> CLEAR_FILTERS
        AudioTuneProfile.DJ -> DJ_FILTERS
        AudioTuneProfile.BALANCED -> BALANCED_FILTERS
        AudioTuneProfile.BASS -> BASS_FILTERS
        AudioTuneProfile.VOCAL -> VOCAL_FILTERS
        AudioTuneProfile.BRIGHT -> BRIGHT_FILTERS
        AudioTuneProfile.NORMALIZE -> NORMALIZE_FILTERS
        AudioTuneProfile.CUSTOM -> resolvedCustom?.let {
            buildAudioAdvancedFilters(
                it, effectiveSr, useSoxr, soxrPrecision, soxrDither, soxrCutoff, soxrCheby,
            )
        }
    }
}

// --- Main Entry Point ---

fun buildAudioArgs(opts: AudioOptions): Result<AudioPlan> {
    when (val mode = opts.audioMode.trim().lowercase(Locale.ROOT)) {
        "mute" -> return Result.success(AudioPlan(listOf("-an"), needShortest = false))
        "copy" -> return Result.success(AudioPlan(listOf("-c:a", "copy"), needShortest = false))
        "encode", "replace" -> Unit
        else -> return audioErr("audio_mode '$mode' tidak dikenal.")
    }

    if (opts.audioCodec.trim().equals("copy", ignoreCase = true)) {
        return Result.success(AudioPlan(listOf("-c:a", "copy"), needShortest = false))
    }

    val codec = AudioCodec.parse(opts.audioCodec).getOrElse { return Result.failure(it) }
    checkAudioContainer(codec, opts.containerExt).getOrElse { return Result.failure(it) }

    val profile = AudioTuneProfile.from(opts.tuneProfile)
    val args = mutableListOf("-c:a", codec.ffmpegEncoder)
    val afterburnerStr = if (opts.fdkAfterburner) "1" else "0"

    when (codec) {
        AudioCodec.FDK_AAC -> {
            args += listOf("-profile:a", "aac_low", "-afterburner", afterburnerStr)
            val vbr = parseFdkVbr(opts.vbrMode)
            if (vbr != null) {
                args += listOf("-vbr", vbr.toString())
            } else {
                val br = (opts.bitrateKbps ?: 128).coerceIn(32, 512)
                args += listOf("-b:a", "${br}k")
            }
        }
        AudioCodec.FDK_AAC_HE -> {
            args += listOf("-profile:a", "aac_he", "-afterburner", afterburnerStr)
            val vbr = parseFdkVbr(opts.vbrMode)
            if (vbr != null) {
                args += listOf("-vbr", vbr.toString())
            } else {
                val br = (opts.bitrateKbps ?: 64).coerceIn(24, 128)
                args += listOf("-b:a", "${br}k")
            }
        }
        AudioCodec.FDK_AAC_HE_V2 -> {
            // HE-AACv2 wajib stereo (-ac 2) biar nggak crash kalau input mono
            args += listOf("-profile:a", "aac_he_v2", "-ac", "2", "-afterburner", afterburnerStr)
            val vbr = parseFdkVbr(opts.vbrMode)
            if (vbr != null) {
                args += listOf("-vbr", vbr.toString())
            } else {
                val br = (opts.bitrateKbps ?: 32).coerceIn(16, 64)
                args += listOf("-b:a", "${br}k")
            }
        }
        AudioCodec.FDK_XHE_AAC -> {
            val br = (opts.bitrateKbps ?: 64).coerceIn(12, 512)
            args += listOf("-b:a", "${br}k")
        }
        AudioCodec.AAC -> {
            val br = (opts.bitrateKbps ?: 128).coerceIn(32, 512)
            args += listOf("-b:a", "${br}k")
        }
        AudioCodec.OPUS -> {
            val br = (opts.bitrateKbps ?: 96).coerceIn(12, 510)
            val vbr = parseOpusVbr(opts.vbrMode)
            val opusApp = when (opts.opusApplication.trim().lowercase(Locale.ROOT)) {
                "voip", "lowdelay" -> opts.opusApplication.trim().lowercase(Locale.ROOT)
                else -> "audio"
            }
            args += listOf(
                "-application", opusApp,
                "-b:a", "${br}k",
                "-vbr", vbr,
                "-compression_level", opts.opusCompressionLevel.coerceIn(0, 10).toString(),
            )
            opts.opusFrameDurationMs?.let { rawFd ->
                VALID_OPUS_FRAME_MS.firstOrNull { abs(it - rawFd) < 0.01f }?.let { validFd ->
                    val fdStr = if (validFd % 1f == 0f) validFd.toInt().toString() else validFd.fmt1()
                    args += listOf("-frame_duration", fdStr)
                }
            }
        }
        AudioCodec.AC3, AudioCodec.EAC3 -> {
            val br = (opts.bitrateKbps ?: 192).coerceIn(64, 640)
            args += listOf("-b:a", "${br}k")
        }
        AudioCodec.FLAC -> {
            args += listOf("-compression_level", opts.flacCompressionLevel.coerceIn(0, 12).toString())
        }
        AudioCodec.ALAC, AudioCodec.PCM_S16LE, AudioCodec.PCM_S24LE, AudioCodec.PCM_F32LE -> Unit
    }

    // Channels (HE-AACv2 sudah dipaksa -ac 2 di atas)
    if (codec != AudioCodec.FDK_AAC_HE_V2 && opts.channels != null) {
        args += listOf("-ac", opts.channels.coerceIn(1, 8).toString())
    }

    // Sample format aman per codec (hanya dikirim jika diminta eksplisit)
    resolveSafeAudioSampleFmt(codec, opts.outputSampleFmt)?.let { safeFmt ->
        args += listOf("-sample_fmt", safeFmt)
    }

    val keepOriginalSr = opts.sampleRate == null
    val requestedSr = opts.sampleRate?.takeIf { it > 0 } ?: 48_000
    val effectiveSr = resolveSampleRate(codec, requestedSr)
    val resolvedCustom = if (opts.paramsEnabled && profile == AudioTuneProfile.CUSTOM) {
        opts.advanced ?: AudioAdvancedParams.fromJson(opts.customParams)
    } else {
        null
    }
    val needsExplicitRate = !keepOriginalSr ||
        (opts.paramsEnabled && (profile == AudioTuneProfile.SLOWED || resolvedCustom?.speedEnabled == true))

    if (needsExplicitRate) {
        args += listOf("-ar", effectiveSr.toString())
    }

    // Universal 32-bit float (fltp) DSP chain
    val afChain = mutableListOf<String>()
    val presetFilter = buildAudioFilters(
        paramsEnabled = opts.paramsEnabled,
        profile = profile,
        effectiveSr = effectiveSr,
        useSoxr = opts.useSoxr,
        resolvedCustom = resolvedCustom,
        soxrPrecision = opts.soxrPrecision,
        soxrDither = opts.soxrDither,
        soxrCutoff = opts.soxrCutoff,
        soxrCheby = opts.soxrCheby,
    )

    if (presetFilter != null || (needsExplicitRate && opts.useSoxr)) {
        afChain += "aformat=sample_fmts=fltp"
    }
    if (needsExplicitRate) {
        if (opts.useSoxr) {
            afChain += buildSoxrAresample(
                effectiveSr = effectiveSr,
                precision = opts.soxrPrecision,
                dither = opts.soxrDither,
                cutoff = opts.soxrCutoff,
                cheby = opts.soxrCheby,
            )
        } else if (presetFilter != null) {
            afChain += "aresample=$effectiveSr"
        }
    }
    if (presetFilter != null) {
        afChain += presetFilter
    }

    var needShortest = false
    if (opts.padAudioToVideo) {
        val ms = opts.durationMs?.takeIf { it > 0L }
        if (ms != null) {
            afChain += String.format(Locale.ROOT, "apad=whole_dur=%.3f", ms / 1000.0)
        } else {
            afChain += "apad"
            needShortest = true
        }
    }

    if (afChain.isNotEmpty()) {
        args += listOf("-af", afChain.joinToString(","))
    }

    return Result.success(AudioPlan(args, needShortest))
}
