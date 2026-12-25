package com.scott.aeroshi.logics

import com.scott.aeroshi.presets.ColorSpace
import com.scott.aeroshi.presets.VideoAdvancedConfig
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

data class AdvancedOption<T>(
    val value: T,
    val label: String,
    val subtitle: String? = null,
    val badge: String? = null,
    val enabled: Boolean = true,
)

object AdvancedOptions {
    val GOP_PRESETS: List<Int?> = listOf(null, 24, 30, 48, 60, 120, 240, 300, 600)
    val KEYINT_MIN_PRESETS: List<Int?> = listOf(null, 1, 12, 24, 30, 60, 120)
    val COLOR_RANGE_OPTIONS: List<Pair<String, String>> = listOf(
        "keep" to "Keep",
        "tv" to "TV",
        "pc" to "PC",
    )
    val MEDIACODEC_BITRATE_MODES: List<Pair<String, String>> = listOf(
        "vbr" to "VBR",
        "cbr" to "CBR",
    )

    val SCALE_ALGO_OPTIONS: List<AdvancedOption<String>> = listOf(
        AdvancedOption("spline", "Spline", "Balanced sharpness (default)", badge = "Default"),
        AdvancedOption("lanczos", "Lanczos", "Sharp downscaling / detail retention"),
        AdvancedOption("bicubic", "Bicubic", "Smooth general-purpose scaling"),
        AdvancedOption("bilinear", "Bilinear", "Fast, softer result"),
        AdvancedOption("area", "Area", "Clean integer-like downscaling"),
        AdvancedOption("neighbor", "Nearest", "Hard pixels (pixel art / UI)"),
    )

    val COLOR_SPACE_OPTIONS: List<AdvancedOption<ColorSpace>> = listOf(
        AdvancedOption(ColorSpace.KEEP, "Keep", "Preserve source color tags"),
        AdvancedOption(ColorSpace.BT709, "BT.709", "Standard HD / SDR (Rec.709)", badge = "HD"),
        AdvancedOption(ColorSpace.BT601_NTSC, "BT.601 NTSC", "SD NTSC (SMPTE 170M)"),
        AdvancedOption(ColorSpace.BT601_PAL, "BT.601 PAL", "SD PAL (BT.470BG)"),
        AdvancedOption(ColorSpace.BT2020, "BT.2020", "Wide gamut / UHD (Rec.2020)", badge = "UHD"),
    )

    val MI_MODE_OPTIONS: List<Pair<String, String>> = listOf(
        "mci" to "MCI",
        "blend" to "Blend",
        "dup" to "Dup",
    )

    val MC_MODE_OPTIONS: List<Pair<String, String>> = listOf(
        "aobmc" to "AOBMC",
        "obmc" to "OBMC",
    )

    val ME_MODE_OPTIONS: List<Pair<String, String>> = listOf(
        "bidir" to "Bidir",
        "bilat" to "Bilat",
    )

    val SCD_OPTIONS: List<Pair<String, String>> = listOf(
        "auto" to "Default",
        "none" to "None",
        "fdiff" to "FDiff",
    )

    val X264_BPYRAMID_OPTIONS: List<AdvancedOption<String?>> = listOf(
        AdvancedOption(null, "Auto", "Follow tune profile"),
        AdvancedOption("none", "None"),
        AdvancedOption("strict", "Strict"),
        AdvancedOption("normal", "Normal"),
    )

    val X264_DIRECT_OPTIONS: List<AdvancedOption<String?>> = listOf(
        AdvancedOption(null, "Auto", "Follow tune profile"),
        AdvancedOption("none", "None"),
        AdvancedOption("spatial", "Spatial"),
        AdvancedOption("temporal", "Temporal"),
        AdvancedOption("auto", "Encoder Auto"),
    )

    val X264_PARTITIONS_OPTIONS: List<AdvancedOption<String?>> = listOf(
        AdvancedOption(null, "Auto", "Follow tune profile"),
        AdvancedOption("none", "None"),
        AdvancedOption("default", "Default", "p8x8, b8x8, i8x8, i4x4"),
        AdvancedOption("all", "All"),
    )

    val X264_AQ_MODE_OPTIONS: List<AdvancedOption<Int?>> = listOf(
        AdvancedOption(null, "Auto", "Follow tune profile"),
        AdvancedOption(0, "0 · Disabled"),
        AdvancedOption(1, "1 · Variance"),
        AdvancedOption(2, "2 · Auto-Variance"),
        AdvancedOption(3, "3 · Dark Bias"),
    )

    val X265_AQ_MODE_OPTIONS: List<AdvancedOption<Int?>> = listOf(
        AdvancedOption(null, "Auto", "Follow tune profile"),
        AdvancedOption(0, "0 · Disabled"),
        AdvancedOption(1, "1 · Variance"),
        AdvancedOption(2, "2 · Auto-Variance"),
        AdvancedOption(3, "3 · Dark Bias"),
        AdvancedOption(4, "4 · Edge Bias"),
    )

    val X264_ME_OPTIONS: List<AdvancedOption<String?>> = listOf(
        AdvancedOption(null, "Auto", "Follow tune profile"),
        AdvancedOption("dia", "DIA", "Fastest diamond search"),
        AdvancedOption("hex", "HEX", "Balanced hexagonal search"),
        AdvancedOption("umh", "UMH", "Uneven multi-hex (quality)"),
        AdvancedOption("esa", "ESA", "Exhaustive search (slow)"),
        AdvancedOption("tesa", "TESA", "Transformed exhaustive (slowest)"),
    )

    val X265_ME_OPTIONS: List<AdvancedOption<String?>> = listOf(
        AdvancedOption(null, "Auto", "Follow tune profile"),
        AdvancedOption("dia", "DIA"),
        AdvancedOption("hex", "HEX"),
        AdvancedOption("umh", "UMH"),
        AdvancedOption("star", "STAR"),
        AdvancedOption("sea", "SEA"),
        AdvancedOption("full", "FULL"),
    )

    val X265_QG_SIZE_OPTIONS: List<AdvancedOption<Int?>> = listOf(
        AdvancedOption(null, "Auto", "Follow tune profile"),
        AdvancedOption(8, "8"),
        AdvancedOption(16, "16"),
        AdvancedOption(32, "32"),
        AdvancedOption(64, "64"),
    )

    val X265_POOLS_OPTIONS: List<AdvancedOption<String?>> = listOf(
        AdvancedOption(null, "Auto", "Follow tune profile"),
        AdvancedOption("+", "+ (All Cores)"),
        AdvancedOption("none", "None"),
        AdvancedOption("1", "1"),
        AdvancedOption("2", "2"),
        AdvancedOption("4", "4"),
        AdvancedOption("8", "8"),
    )

    val SVT_TUNE_OPTIONS: List<Pair<Int?, String>> = listOf(
        null to "Auto",
        0 to "VQ",
        1 to "PSNR",
        2 to "SSIM",
    )

    val SVT_FAST_DECODE_OPTIONS: List<Pair<Int?, String>> = listOf(
        null to "Auto",
        0 to "0",
        1 to "1",
        2 to "2",
    )

    val SVT_SCM_OPTIONS: List<Pair<Int?, String>> = listOf(
        null to "Auto",
        0 to "Off",
        1 to "On",
        2 to "Auto-Det",
    )

    val VP9_TUNE_CONTENT_OPTIONS: List<Pair<String?, String>> = listOf(
        null to "Auto",
        "default" to "Default",
        "screen" to "Screen",
        "film" to "Film",
    )

    val VP9_AQ_MODE_OPTIONS: List<AdvancedOption<Int?>> = listOf(
        AdvancedOption(null, "Auto", "Follow tune profile"),
        AdvancedOption(0, "0 · Disabled"),
        AdvancedOption(1, "1 · Variance"),
        AdvancedOption(2, "2 · Complexity"),
        AdvancedOption(3, "3 · Cyclic Refresh"),
    )

    fun formatScaleAlgoLabel(raw: String?): String {
        val key = raw?.trim()?.lowercase(Locale.ROOT) ?: "spline"
        return SCALE_ALGO_OPTIONS.firstOrNull { it.value == key }?.label ?: "Spline"
    }

    fun formatColorSpaceLabel(cs: ColorSpace): String =
        COLOR_SPACE_OPTIONS.firstOrNull { it.value == cs }?.label ?: "Keep"

    fun formatAqModeLabel(codec: VideoCodecSpec, mode: Int?): String {
        if (mode == null) return "Auto"
        val list = when (codec) {
            VideoCodecSpec.H264 -> X264_AQ_MODE_OPTIONS
            VideoCodecSpec.H265 -> X265_AQ_MODE_OPTIONS
            VideoCodecSpec.VP9 -> VP9_AQ_MODE_OPTIONS
            VideoCodecSpec.AV1 -> return mode.toString()
        }
        return list.firstOrNull { it.value == mode }?.label ?: mode.toString()
    }

    val SAMPLE_RATE_OPTIONS: List<Int?> = listOf(null, 44_100, 48_000, 88_200, 96_000)
    val CHANNEL_OPTIONS: List<Pair<Int?, String>> = listOf(
        null to "Original",
        1 to "Mono",
        2 to "Stereo",
    )

    val AUDIO_PROFILE_OPTIONS: List<Pair<String, String>> = listOf(
        "signature" to "Signature",
        "balanced" to "Balanced",
        "vocal" to "Vocal",
    )

    val SOXR_DITHER_OPTIONS: List<AdvancedOption<String>> = listOf(
        AdvancedOption("default", "Default", "Let FFmpeg choose automatically"),
        AdvancedOption("none", "None", "Disable dithering"),
        AdvancedOption("rectangular", "Rectangular", "Simple flat dither"),
        AdvancedOption("triangular", "Triangular", "TPDF standard dither"),
        AdvancedOption("triangular_hp", "Triangular HP", "High-pass TPDF dither"),
        AdvancedOption("lipshitz", "Lipshitz", "Noise-shaped (44.1 kHz)"),
        AdvancedOption("shibata", "Shibata", "Noise-shaped balanced"),
        AdvancedOption("low_shibata", "Low Shibata", "Gentler noise shaping"),
        AdvancedOption("high_shibata", "High Shibata", "Stronger noise shaping"),
    )

    val SOXR_PHASE_OPTIONS: List<Pair<Int, String>> = listOf(
        0 to "Min (0)",
        25 to "Int (25)",
        50 to "Linear (50)",
    )

    val OPUS_APP_OPTIONS: List<Pair<String, String>> = listOf(
        "audio" to "Audio",
        "voip" to "VoIP",
        "lowdelay" to "Low Delay",
    )

    val HIGHPASS_PRESETS: List<Int?> = listOf(null, 20, 30, 40, 60, 80)
    val BASS_FREQ_PRESETS: List<Int?> = listOf(null, 60, 80, 100, 120)
    val HIGHSHELF_FREQ_PRESETS: List<Int?> = listOf(null, 8_000, 10_000, 12_000, 16_000)

    fun pixFmtOptionsFor(
        spec: VideoCodecSpec,
        hwCap: HardwareCodecCapability?,
    ): List<AdvancedOption<String>> = if (spec.isHw) {
        val can10Bit = hwCap?.supports10Bit == true
        listOf(
            AdvancedOption("nv12", "NV12 (8-bit)", "Standard MediaCodec surface format", badge = "HW"),
            AdvancedOption(
                "p010le",
                "P010LE (10-bit)",
                if (can10Bit) "10-bit hardware encoding" else "Not reported by device encoder",
                badge = if (can10Bit) "10-bit" else "Unsupported",
                enabled = can10Bit,
            ),
        )
    } else {
        buildList {
            add(AdvancedOption("yuv420p", "YUV420P (8-bit)", "Widest player compatibility", badge = "8-bit"))
            add(AdvancedOption("yuv420p10le", "YUV420P10LE (10-bit)", "Less banding & better efficiency", badge = "10-bit"))
            if (spec == VideoCodecSpec.VP9) {
                add(AdvancedOption("yuva420p", "YUVA420P (Alpha)", "Transparency (WebM / MKV only)", badge = "Alpha"))
            }
        }
    }

    fun formatPixFmtLabel(raw: String): String = when (raw.lowercase(Locale.ROOT)) {
        "yuv420p" -> "YUV420P (8-bit)"
        "yuv420p10le" -> "YUV420P10 (10-bit)"
        "yuva420p" -> "YUVA420P (Alpha)"
        "nv12" -> "NV12 (8-bit)"
        "p010le" -> "P010LE (10-bit)"
        else -> raw.uppercase(Locale.ROOT)
    }

    fun formatSampleRate(rate: Int?): String = when (rate) {
        null -> "Original"
        44_100 -> "44.1 kHz"
        88_200 -> "88.2 kHz"
        else -> if (rate % 1_000 == 0) "${rate / 1_000} kHz" else "$rate Hz"
    }

    fun formatDitherLabel(raw: String): String =
        SOXR_DITHER_OPTIONS.firstOrNull { it.value == raw }?.label ?: raw

    fun formatFrameDuration(ms: Float): String =
        if (ms % 1f == 0f) "${ms.toInt()} ms" else "${fmtF(ms, 1)} ms"

    fun sampleFmtOptionsFor(codec: AudioCodecOption): List<AdvancedOption<String>> {
        val rawCodec = codec.id.lowercase(Locale.ROOT)
        return when {
            rawCodec.startsWith("libfdk_aac") -> listOf(
                AdvancedOption("s16", "s16 (16-bit int)", "Native format for FDK-AAC", badge = "Native"),
            )
            rawCodec == "libopus" -> listOf(
                AdvancedOption("fltp", "fltp (Float)", "Mapped to flt for libopus", badge = "Float"),
                AdvancedOption("s16", "s16 (16-bit int)", "Direct 16-bit input", badge = "16-bit"),
            )
            rawCodec == "flac" -> listOf(
                AdvancedOption("s16", "s16 (16-bit)", "Standard CD-depth FLAC"),
                AdvancedOption("s24", "s24 (24-bit)", "Mapped to s32 container for FLAC", badge = "24-bit"),
                AdvancedOption("s32", "s32 (32-bit)", "High-depth integer FLAC"),
            )
            rawCodec == "alac" -> listOf(
                AdvancedOption("s16", "s16p (16-bit)", "16-bit planar ALAC"),
                AdvancedOption("s24", "s32p (24/32-bit)", "High-depth planar ALAC"),
                AdvancedOption("s32", "s32p (32-bit)", "High-depth planar ALAC"),
            )
            rawCodec.startsWith("pcm_") -> listOf(
                AdvancedOption("fltp", "Locked by codec", "Determined by selected PCM encoder", enabled = false),
            )
            else -> listOf(
                AdvancedOption("fltp", "fltp (32-bit float)", "Native planar float for AAC / AC3 / EAC3", badge = "Native"),
            )
        }
    }

    fun formatSampleFmtLabel(raw: String, codec: AudioCodecOption): String {
        if (codec.id.startsWith("pcm_")) return "Auto (PCM)"
        return when (raw.lowercase(Locale.ROOT)) {
            "fltp" -> if (codec == AudioCodecOption.FDK_AAC) "s16 (FDK)" else "fltp (Float)"
            "s16" -> "s16 (16-bit)"
            "s24" -> "s24 (24-bit)"
            "s32" -> "s32 (32-bit)"
            else -> raw
        }
    }
}

// --- FFmpeg wiring helpers (dipakai AeroshiCommand.kt & OneGeneralState.kt) ---

internal fun fmtF(value: Float, decimals: Int = 2): String {
    val s = String.format(Locale.US, "%.${decimals}f", value)
        .trimEnd('0')
        .trimEnd('.')
    return if (s.isEmpty() || s == "-0") "0" else s
}

fun hasNonDefaultSoxr(cfg: PresetConfig): Boolean =
    cfg.useSoxr && (
        cfg.soxrPrecision != 28 ||
            (cfg.soxrDither.isNotBlank() && cfg.soxrDither != "default") ||
            abs(cfg.soxrCutoff - 0.95f) > 0.001f ||
            cfg.soxrCheby
        )

fun hasNonDefaultDsp(dsp: AudioDspConfig): Boolean =
    !dsp.matches(AudioDspConfig())

fun hasNonDefaultVideoAdvanced(adv: VideoAdvancedConfig): Boolean =
    adv != VideoAdvancedConfig()

fun resolveSafeAudioSampleFmt(codec: String, requested: String?): String? {
    val fmt = requested?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotEmpty() } ?: return null
    val c = codec.trim().lowercase(Locale.ROOT)
    return when {
        c.startsWith("pcm_") || c == "copy" || c == "mute" -> null
        c.startsWith("libfdk_aac") -> "s16"
        c in setOf("libopus", "opus") -> when (fmt) {
            "s16" -> "s16"
            "fltp", "flt" -> "flt"
            else -> null
        }
        c == "flac" -> when (fmt) {
            "s16" -> "s16"
            "s24", "s32" -> "s32"
            else -> null
        }
        c == "alac" -> when (fmt) {
            "s16" -> "s16p"
            "s24", "s32" -> "s32p"
            else -> null
        }
        c in setOf("aac", "ac3", "eac3") -> "fltp"
        else -> null
    }
}

fun buildSoxrExtraParams(cfg: PresetConfig): String {
    val parts = mutableListOf("resampler=soxr", "precision=${cfg.soxrPrecision.coerceIn(15, 33)}")
    val dither = cfg.soxrDither.trim().lowercase(Locale.ROOT)
    if (dither.isNotEmpty() && dither != "default") {
        parts += "dither_method=$dither"
    }
    if (abs(cfg.soxrCutoff - 0.95f) > 0.001f) {
        parts += "cutoff=${fmtF(cfg.soxrCutoff.coerceIn(0.80f, 0.99f), 2)}"
    }
    if (cfg.soxrCheby) {
        parts += "cheby=1"
    }
    // Catatan: phase_shift di FFmpeg aresample (swr) rentangnya 0..30, bukan phase_response libsoxr 0..100,
    // jadi soxrPhase sengaja belum diinjeksi otomatis supaya tidak memicu out-of-range error.
    return parts.joinToString(":")
}

fun buildAudioDspFilters(dsp: AudioDspConfig, baseRate: Int): List<String> {
    val out = mutableListOf<String>()
    val safeBase = baseRate.coerceIn(8_000, 192_000)

    dsp.asetrateRatio?.takeIf { abs(it - 1f) > 0.001f }?.let { ratio ->
        val shifted = (safeBase * ratio.coerceIn(0.5f, 2.0f)).roundToInt()
        out += "asetrate=$shifted"
        out += "aresample=$safeBase"
    }

    dsp.atempo?.takeIf { abs(it - 1f) > 0.001f }?.let { raw ->
        var remain = raw.coerceIn(0.25f, 4.0f)
        while (remain < 0.5f) {
            out += "atempo=0.5"
            remain /= 0.5f
        }
        while (remain > 2.0f) {
            out += "atempo=2.0"
            remain /= 2.0f
        }
        if (abs(remain - 1f) > 0.001f) {
            out += "atempo=${fmtF(remain, 3)}"
        }
    }

    dsp.highpassHz?.takeIf { it > 0 }?.let { hz ->
        out += "highpass=f=$hz"
    }

    if (dsp.bassFreqHz != null && dsp.bassGainDb != null && abs(dsp.bassGainDb) > 0.05f) {
        out += "bass=f=${dsp.bassFreqHz}:g=${fmtF(dsp.bassGainDb, 1)}"
    }

    dsp.eqBands.forEach { band ->
        if (abs(band.gainDb) > 0.05f) {
            out += "equalizer=f=${band.freqHz}:width_type=${band.widthType}:w=${fmtF(band.width, 2)}:g=${fmtF(band.gainDb, 1)}"
        }
    }

    if (dsp.highshelfFreqHz != null && dsp.highshelfGainDb != null && abs(dsp.highshelfGainDb) > 0.05f) {
        out += "highshelf=f=${dsp.highshelfFreqHz}:g=${fmtF(dsp.highshelfGainDb, 1)}"
    }

    if (dsp.aechoEnabled) {
        val delays = dsp.aechoDelaysMs.trim().ifEmpty { "20" }
        val decays = dsp.aechoDecays.trim().ifEmpty { "0.005" }
        out += "aecho=${fmtF(dsp.aechoInGain, 2)}:${fmtF(dsp.aechoOutGain, 2)}:$delays:$decays"
    }

    when (dsp.stereoMode) {
        AudioStereoMode.OFF -> Unit
        AudioStereoMode.EXTRASTEREO -> out += "extrastereo=m=${fmtF(dsp.extrastereoM, 2)}"
        AudioStereoMode.STEREOTOOLS -> out += "stereotools=mlev=${fmtF(dsp.stereotoolsMlev, 2)}:slev=${fmtF(dsp.stereotoolsSlev, 2)}"
    }

    if (dsp.dynaudnormEnabled) {
        out += "dynaudnorm=f=${dsp.dynaudnormFramelen}:g=${dsp.dynaudnormGauss}:p=${fmtF(dsp.dynaudnormPeak, 2)}"
    }

    if (dsp.alimiterEnabled) {
        out += "alimiter=limit=${fmtF(dsp.alimiterLimit, 2)}:attack=${dsp.alimiterAttackMs}:release=${dsp.alimiterReleaseMs}"
    }

    return out
}

internal fun appendMp4Movflags(args: MutableList<String>, mode: String) {
    when (mode.trim().lowercase(Locale.ROOT)) {
        "faststart", "" -> args += listOf("-movflags", "+faststart")
        "fragmented" -> args += listOf("-movflags", "+frag_keyframe+empty_moov+default_base_moof")
        "none" -> Unit
        else -> args += listOf("-movflags", "+faststart")
    }
}

internal fun applyX264MbtreeWiring(target: MutableList<String>, mbtreeEnabled: Boolean) {
    if (mbtreeEnabled) return
    val idx = target.indexOf("-x264-params")
    if (idx >= 0 && idx + 1 < target.size) {
        val cur = target[idx + 1]
        if (!Regex("(^|:)mbtree=").containsMatchIn(cur)) {
            target[idx + 1] = if (cur.isBlank()) "mbtree=0" else "$cur:mbtree=0"
        }
    } else {
        target += listOf("-x264-params", "mbtree=0")
    }
}

internal fun applyAdvancedAudioWiring(audioArgs: MutableList<String>, cfg: PresetConfig) {
    val mode = cfg.audioMode.trim().lowercase(Locale.ROOT)
    if (mode !in setOf("encode", "replace")) return
    val codec = cfg.audioCodec.trim().lowercase(Locale.ROOT)
    if (codec == "copy" || codec == "mute") return

    // Channels (HE-AACv2 otomatis ditangani stereo oleh AudioEngine)
    if (codec != "libfdk_aac_hev2" && cfg.audioChannels != null && "-ac" !in audioArgs) {
        audioArgs += listOf("-ac", cfg.audioChannels.coerceIn(1, 8).toString())
    }

    // Encoder-specific flags (anti-duplikat)
    when {
        codec.startsWith("libfdk_aac") -> {
            if ("-afterburner" !in audioArgs) {
                audioArgs += listOf("-afterburner", if (cfg.fdkAfterburner) "1" else "0")
            }
        }
        codec in setOf("libopus", "opus") -> {
            if ("-application" !in audioArgs) {
                audioArgs += listOf("-application", cfg.opusApplication)
            }
            if ("-compression_level" !in audioArgs) {
                audioArgs += listOf("-compression_level", cfg.opusCompressionLevel.coerceIn(0, 10).toString())
            }
            if ("-frame_duration" !in audioArgs) {
                val fd = cfg.opusFrameDurationMs
                val fdStr = if (fd % 1f == 0f) fd.toInt().toString() else fmtF(fd, 1)
                audioArgs += listOf("-frame_duration", fdStr)
            }
        }
        codec == "flac" -> {
            if ("-compression_level" !in audioArgs) {
                audioArgs += listOf("-compression_level", cfg.flacCompressionLevel.coerceIn(0, 12).toString())
            }
        }
    }

    // Sample format aman sesuai encoder
    if ("-sample_fmt" !in audioArgs) {
        resolveSafeAudioSampleFmt(codec, cfg.audioOutputSampleFmt)?.let { safeFmt ->
            audioArgs += listOf("-sample_fmt", safeFmt)
        }
    }

    // Merge SoXR params & AudioDspConfig ke -af (hindari duplikat flag -af)
    val needSoxr = hasNonDefaultSoxr(cfg)
    val dspFilters = cfg.audioDsp
        ?.takeIf { hasNonDefaultDsp(it) }
        ?.let { buildAudioDspFilters(it, cfg.sampleRate ?: 48_000) }
        .orEmpty()

    if (!needSoxr && dspFilters.isEmpty()) return

    val afIdx = audioArgs.indexOf("-af")
    if (afIdx >= 0 && afIdx + 1 < audioArgs.size) {
        var chain = audioArgs[afIdx + 1]
        if (needSoxr) {
            chain = patchAresampleWithSoxr(chain, cfg)
        }
        if (dspFilters.isNotEmpty()) {
            val missing = dspFilters.filterNot { f ->
                val name = f.substringBefore('=')
                name != "equalizer" && name != "aresample" && Regex("(^|,)$name=").containsMatchIn(chain)
            }
            if (missing.isNotEmpty()) {
                chain = if (chain.isBlank()) missing.joinToString(",") else "$chain,${missing.joinToString(",")}"
            }
        }
        audioArgs[afIdx + 1] = chain
    } else {
        val built = mutableListOf<String>()
        if (needSoxr) {
            val ratePrefix = cfg.sampleRate?.takeIf { it > 0 }?.let { "$it:" }.orEmpty()
            built += "aresample=${ratePrefix}${buildSoxrExtraParams(cfg)}"
        }
        built += dspFilters
        if (built.isNotEmpty()) {
            audioArgs += listOf("-af", built.joinToString(","))
        }
    }
}

private fun patchAresampleWithSoxr(chain: String, cfg: PresetConfig): String {
    val extra = buildSoxrExtraParams(cfg)
    val ratePrefix = cfg.sampleRate?.takeIf { it > 0 }?.let { "$it:" }.orEmpty()
    val segments = chain.split(',').map { it.trim() }.filter { it.isNotEmpty() }.toMutableList()
    val idx = segments.indexOfFirst { it.startsWith("aresample=") || it == "aresample" }
    if (idx < 0) {
        segments.add(0, "aresample=${ratePrefix}$extra")
        return segments.joinToString(",")
    }

    val existing = segments[idx].removePrefix("aresample=").removePrefix("aresample")
    val kv = existing.split(':').filter { it.isNotBlank() }.toMutableList()
    fun upsert(key: String, value: String) {
        val kIdx = kv.indexOfFirst { it.startsWith("$key=") }
        if (kIdx >= 0) kv[kIdx] = "$key=$value" else kv += "$key=$value"
    }
    upsert("resampler", "soxr")
    upsert("precision", cfg.soxrPrecision.coerceIn(15, 33).toString())
    val dither = cfg.soxrDither.trim().lowercase(Locale.ROOT)
    if (dither.isNotEmpty() && dither != "default") {
        upsert("dither_method", dither)
    } else {
        kv.removeAll { it.startsWith("dither_method=") }
    }
    if (abs(cfg.soxrCutoff - 0.95f) > 0.001f) {
        upsert("cutoff", fmtF(cfg.soxrCutoff.coerceIn(0.80f, 0.99f), 2))
    }
    if (cfg.soxrCheby) upsert("cheby", "1") else kv.removeAll { it.startsWith("cheby=") }
    segments[idx] = "aresample=${kv.joinToString(":")}"
    return segments.joinToString(",")
}
