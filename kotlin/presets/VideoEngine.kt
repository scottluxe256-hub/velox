package com.scott.aeroshi.presets

import java.util.Locale
import kotlin.math.roundToInt

val ALLOWED_RESOLUTIONS = listOf(144, 240, 360, 540, 720, 1080, 1440, 2160)
val ALLOWED_FPS = listOf(1, 8, 12, 24, 30, 45, 50, 60, 90, 120, 240)
val ALLOWED_H26X_LEVELS = listOf(
    "3.0", "3.1", "3.2",
    "4.0", "4.1", "4.2",
    "5.0", "5.1", "5.2",
    "6.0", "6.1", "6.2",
)

private val VALID_X26X_PRESETS = setOf(
    "ultrafast", "superfast", "veryfast", "faster", "fast",
    "medium", "slow", "slower", "veryslow", "placebo",
)

private val VALID_H26X_LEVELS = setOf(
    "1.0", "1b", "1.1", "1.2", "1.3",
    "2.0", "2.1", "2.2",
    "3.0", "3.1", "3.2",
    "4.0", "4.1", "4.2",
    "5.0", "5.1", "5.2",
    "6.0", "6.1", "6.2",
)

enum class VideoCodec(
    val encoder: String,
    val defaultCrf: Int,
    val maxCrf: Int,
    val defaultPreset: String,
) {
    H264("libx264", 23, 51, "medium"),
    H265("libx265", 26, 51, "slow"),
    VP9("libvpx-vp9", 31, 63, "4"),
    AV1_SVT("libsvtav1", 36, 63, "5"),
}

enum class ColorSpace(
    val scaleMatrix: String?,
    val setparamsTags: Triple<String, String, String>?,
    val x26xTags: Triple<String, String, String>?,
    val svtAv1Tags: Triple<String, String, String>?,
) {
    KEEP(null, null, null, null),
    BT709(
        "bt709",
        Triple("bt709", "bt709", "bt709"),
        Triple("bt709", "bt709", "bt709"),
        Triple("bt709", "bt709", "bt709"),
    ),
    BT601_NTSC(
        "smpte170m",
        Triple("smpte170m", "smpte170m", "smpte170m"),
        Triple("smpte170m", "smpte170m", "smpte170m"),
        Triple("smpte170m", "smpte170m", "smpte170m"),
    ),
    BT601_PAL(
        "bt470bg",
        Triple("bt470bg", "gamma28", "bt470bg"),
        Triple("bt470bg", "bt470bg", "bt470bg"),
        Triple("bt470bg", "5", "bt470bg"),
    ),
    BT2020(
        "bt2020",
        Triple("bt2020", "bt2020-10", "bt2020nc"),
        Triple("bt2020", "bt2020-10", "bt2020nc"),
        Triple("bt2020", "bt2020-10", "bt2020-ncl"),
    ),
}

enum class ColorRange(
    val ffmpegStr: String?,
    val x264Str: String?,
    val x265Str: String?,
    val svtAv1Str: String?,
) {
    KEEP(null, null, null, null),
    LIMITED("tv", "off", "limited", "0"),
    FULL("pc", "on", "full", "1");

    companion object {
        fun parse(raw: String): ColorRange = when (raw.trim().lowercase(Locale.ROOT)) {
            "keep", "auto", "original", "asli" -> KEEP
            "pc", "full", "jpeg" -> FULL
            else -> LIMITED
        }
    }
}

enum class RateControlMode {
    CRF, VBR, CBR;

    companion object {
        fun parse(raw: String): Result<RateControlMode> = when (raw.trim().lowercase(Locale.ROOT)) {
            "", "crf", "cq", "cqp" -> Result.success(CRF)
            "vbr", "abr" -> Result.success(VBR)
            "cbr" -> Result.success(CBR)
            else -> err("rate_control '${raw.trim().lowercase(Locale.ROOT)}' tidak didukung (gunakan crf, vbr, atau cbr).")
        }
    }
}

data class VideoPass(val num: Int, val logPath: String)

data class TimingToggleState(
    val useMinterpolate: Boolean,
    val applySetpts: Boolean,
    val setptsUiEnabled: Boolean,
    val minterpolateUiEnabled: Boolean,
)

data class VideoFilterAdvanced(
    val gopSize: Int? = null,
    val keyintMin: Int? = null,
    val fixCfrSetpts: Boolean? = null,
    val useMinterpolate: Boolean? = null,
    val miMode: String? = null,          // dup | blend | mci
    val mcMode: String? = null,          // obmc | aobmc
    val meMode: String? = null,          // bidir | bilat
    val vsbmc: Boolean? = null,
    val scaleAlgorithm: String? = null,  // spline | bicubic | lanczos | bilinear | area | neighbor
    val accurateRnd: Boolean? = null,
    val fullChromaInt: Boolean? = null,
    val fullChromaInp: Boolean? = null,
    val colorSpace: ColorSpace? = null,
    val colorRange: ColorRange? = null,
    val scd: String? = null,             // none | fdiff (untuk minterpolate)
) {
    fun resolveTiming(): TimingToggleState {
        val wantsMi = useMinterpolate == true
        val wantsSetpts = fixCfrSetpts == true
        return when {
            wantsMi -> TimingToggleState(true, true, setptsUiEnabled = false, minterpolateUiEnabled = true)
            wantsSetpts -> TimingToggleState(false, true, setptsUiEnabled = true, minterpolateUiEnabled = false)
            else -> TimingToggleState(false, false, setptsUiEnabled = true, minterpolateUiEnabled = true)
        }
    }

    fun buildScaleFlags(): String = buildList {
        val algo = when (scaleAlgorithm?.trim()?.lowercase(Locale.ROOT)) {
            "bicubic", "lanczos", "bilinear", "area", "neighbor" -> scaleAlgorithm.trim().lowercase(Locale.ROOT)
            else -> "spline"
        }
        add(algo)
        if (accurateRnd ?: true) add("accurate_rnd")
        if (fullChromaInt ?: true) add("full_chroma_int")
        if (fullChromaInp ?: true) add("full_chroma_inp")
    }.joinToString("+")
}

data class FilterOptions(
    val shortSide: Int? = null,
    val targetFps: Int? = null,
    val sourceFps: Double? = null,
    val useMinterpolate: Boolean = false,
    val fixCfrSetpts: Boolean = false,
    val colorBt709: Boolean = false,
    val colorRange: ColorRange = ColorRange.KEEP,
)

data class FilterPlan(
    val vf: String?,
    val forceCfr: Boolean,
    val outputRate: String?,
    val effectiveFps: Int?,
    val setptsSkippedNoSourceFps: Boolean,
) {
    val timescale: Int? get() = effectiveFps?.times(1000)
}

data class VideoEncodeConfig(
    val codec: VideoCodec,
    val preset: String? = null,
    val rateControl: RateControlMode = RateControlMode.CRF,
    val crf: Int? = null,
    val bitrateKbps: Int? = null,
    val pass: VideoPass? = null,
    val pixFmt: String? = null,
    val shortSide: Int? = null,
    val gopSize: Int? = null,
    val keyintMin: Int? = null,
    val fpsHint: Int? = null,
    val colorBt709: Boolean = false,
    val colorRange: ColorRange = ColorRange.KEEP,
    val paramsEnabled: Boolean = true,
    val tuneProfile: String? = null,
    val customParams: String? = null,
    val tagHvc1: Boolean = false,
    val advanced: VideoAdvancedConfig? = null,
    val level: String? = null,           // null/auto | 3.0..6.2 (untuk H.264/H.265)
)

private fun <T> err(msg: String): Result<T> = Result.failure(IllegalArgumentException(msg))

private fun roundFps(fps: Double?): Int? =
    fps?.takeIf { it.isFinite() && it > 0.0 && it <= 240.0 }?.roundToInt()?.coerceIn(1, 240)

fun normalizeH26xLevel(raw: String?): Result<String?> {
    val cleaned = raw?.trim()?.lowercase(Locale.ROOT) ?: return Result.success(null)
    if (cleaned.isEmpty() || cleaned == "auto" || cleaned == "keep") return Result.success(null)
    val mapped = when (cleaned) {
        "1" -> "1.0"
        "2" -> "2.0"
        "3" -> "3.0"
        "4" -> "4.0"
        "5" -> "5.0"
        "6" -> "6.0"
        else -> cleaned
    }
    return if (mapped in VALID_H26X_LEVELS) {
        Result.success(mapped)
    } else {
        err("Level video '$raw' tidak didukung. Gunakan: $ALLOWED_H26X_LEVELS atau auto.")
    }
}

private fun parseVp9Speed(raw: String?): Result<Pair<String, Int>> {
    val cleaned = raw?.trim()?.takeIf { it.isNotEmpty() }?.lowercase(Locale.ROOT)
        ?: return Result.success("good" to 4)
    cleaned.toIntOrNull()?.let { num ->
        return when (num) {
            in 0..5 -> Result.success("good" to num)
            in 6..8 -> Result.success("realtime" to num)
            else -> err("Nilai cpu-used libvpx-vp9 '$num' di luar batas (gunakan 0..=8).")
        }
    }
    val mapped = when (cleaned) {
        "placebo", "veryslow" -> "good" to 1
        "slower", "slow" -> "good" to 2
        "medium" -> "good" to 3
        "fast" -> "good" to 4
        "faster" -> "good" to 5
        "veryfast" -> "realtime" to 5
        "superfast" -> "realtime" to 6
        "ultrafast" -> "realtime" to 8
        else -> return err("Preset libvpx-vp9 '$cleaned' tidak valid (gunakan angka 0..=8).")
    }
    return Result.success(mapped)
}

private fun parseSvtPreset(raw: String?): Result<Int> {
    val cleaned = raw?.trim()?.takeIf { it.isNotEmpty() }?.lowercase(Locale.ROOT)
        ?: return Result.success(5)
    cleaned.toIntOrNull()?.let { num ->
        return if (num in 0..13) Result.success(num)
        else err("Preset libsvtav1 '$num' di luar batas (gunakan 0..=13).")
    }
    val mapped = when (cleaned) {
        "ultrafast" -> 10
        "superfast" -> 9
        "veryfast" -> 8
        "faster" -> 7
        "fast" -> 6
        "medium" -> 5
        "slow" -> 4
        "slower" -> 3
        "veryslow" -> 2
        "placebo" -> 1
        else -> return err("Preset libsvtav1 '$cleaned' tidak valid (gunakan angka 0..=13).")
    }
    return Result.success(mapped)
}

private fun autoTileColumns(shortSide: Int?): Int = when (shortSide) {
    in 1..360 -> 0
    in 361..719 -> 1
    in 720..1080 -> 2
    in 1081..4320 -> 3
    else -> 2
}

fun buildVideoFilter(opts: FilterOptions, adv: VideoFilterAdvanced? = null): Result<FilterPlan> {
    val eff = if (adv == null) {
        VideoFilterAdvanced(
            useMinterpolate = opts.useMinterpolate,
            fixCfrSetpts = opts.fixCfrSetpts,
            colorSpace = if (opts.colorBt709) ColorSpace.BT709 else ColorSpace.KEEP,
            colorRange = opts.colorRange,
        )
    } else {
        adv.copy(
            useMinterpolate = if (adv.useMinterpolate == null && adv.fixCfrSetpts != true) opts.useMinterpolate else adv.useMinterpolate,
            fixCfrSetpts = if (adv.fixCfrSetpts == null && adv.useMinterpolate != true) opts.fixCfrSetpts else adv.fixCfrSetpts,
            colorSpace = adv.colorSpace ?: if (opts.colorBt709) ColorSpace.BT709 else ColorSpace.KEEP,
            colorRange = adv.colorRange ?: opts.colorRange,
        )
    }

    val customW = opts.width?.takeIf { it > 0 }
    val customH = opts.height?.takeIf { it > 0 }
    if (customW != null && customW > 8192) return err("Lebar ${customW}px melebihi batas (maks 8192).")
    if (customH != null && customH > 8192) return err("Tinggi ${customH}px melebihi batas (maks 8192).")

    val targetRes = when (val r = opts.shortSide) {
        null, 0 -> null
        in ALLOWED_RESOLUTIONS -> r
        else -> return err("Resolusi ${r}p tidak didukung. Gunakan: $ALLOWED_RESOLUTIONS")
    }

    val targetFps = when (val f = opts.targetFps) {
        null, 0 -> null
        in ALLOWED_FPS -> f
        else -> return err("Target FPS $f tidak didukung. Gunakan: $ALLOWED_FPS")
    }

    val srcFps = roundFps(opts.sourceFps)
    val colorSpace = eff.colorSpace ?: ColorSpace.KEEP
    val rangeOpt = (eff.colorRange ?: ColorRange.KEEP).ffmpegStr
    val chain = mutableListOf<String>()

    val scaleOpts = buildList {
        if (targetRes != null) {
            add("w='if(gt(iw,ih),-2,trunc(min(iw,$targetRes)/2)*2)'")
            add("h='if(gt(iw,ih),trunc(min(ih,$targetRes)/2)*2,-2)'")
        }
        colorSpace.scaleMatrix?.let { add("out_color_matrix=$it") }
        rangeOpt?.let { add("out_range=$it") }
    }
    if (scaleOpts.isNotEmpty()) {
        chain += "scale=${(scaleOpts + "flags=${eff.buildScaleFlags()}").joinToString(":")}"
    }

    val timing = eff.resolveTiming()
    var forceCfr = false
    var outputRate: String? = null
    var effectiveFps: Int? = null
    var setptsSkipped = false

    when {
        timing.useMinterpolate -> {
            val t = targetFps ?: return err("Target FPS wajib dipilih saat minterpolation aktif.")
            if (srcFps != null) chain += "setpts=N/($srcFps*TB)" else setptsSkipped = true
            val mi = when (eff.miMode?.trim()?.lowercase(Locale.ROOT)) {
                "dup", "blend" -> eff.miMode.trim().lowercase(Locale.ROOT)
                else -> "mci"
            }
            val mc = if (eff.mcMode?.trim()?.equals("obmc", true) == true) "obmc" else "aobmc"
            val me = if (eff.meMode?.trim()?.equals("bilat", true) == true) "bilat" else "bidir"
            val vsbmc = if (eff.vsbmc ?: true) 1 else 0
            val scdPart = when (eff.scd?.trim()?.lowercase(Locale.ROOT)) {
                "none" -> ":scd=none"
                "fdiff" -> ":scd=fdiff"
                else -> ""
            }
            chain += "minterpolate=fps=$t:mi_mode=$mi:mc_mode=$mc:me_mode=$me:vsbmc=$vsbmc$scdPart"
            forceCfr = true
            outputRate = t.toString()
            effectiveFps = t
        }
        timing.applySetpts -> {
            if (srcFps != null) {
                chain += "setpts=N/($srcFps*TB)"
                forceCfr = true
                val chosen = targetFps?.takeIf { it != srcFps } ?: srcFps
                if (chosen != srcFps) chain += "fps=$chosen"
                outputRate = chosen.toString()
                effectiveFps = chosen
            } else {
                setptsSkipped = true
                if (targetFps != null) {
                    chain += "fps=$targetFps"
                    forceCfr = true
                    outputRate = targetFps.toString()
                    effectiveFps = targetFps
                }
            }
        }
        targetFps != null -> {
            chain += "fps=$targetFps"
            forceCfr = true
            outputRate = targetFps.toString()
            effectiveFps = targetFps
        }
        else -> effectiveFps = srcFps
    }

    val setparamsOpts = buildList {
        colorSpace.setparamsTags?.let { (cp, trc, cs) ->
            add("color_primaries=$cp")
            add("color_trc=$trc")
            add("colorspace=$cs")
        }
        rangeOpt?.let { add("range=$it") }
    }
    if (setparamsOpts.isNotEmpty()) chain += "setparams=${setparamsOpts.joinToString(":")}"

    return Result.success(
        FilterPlan(
            vf = chain.takeIf { it.isNotEmpty() }?.joinToString(","),
            forceCfr = forceCfr,
            outputRate = outputRate,
            effectiveFps = effectiveFps,
            setptsSkippedNoSourceFps = setptsSkipped,
        ),
    )
}

fun buildVideoCodecArgs(cfg: VideoEncodeConfig): Result<List<String>> {
    val codec = cfg.codec
    val adv = cfg.advanced
    val pixFmt = cfg.pixFmt?.trim()?.takeIf { it.isNotEmpty() } ?: "yuv420p"

    val profile = when (codec) {
        VideoCodec.H264 -> when (pixFmt) {
            "yuv420p" -> "high"
            "yuv420p10le" -> "high10"
            else -> return err("pix_fmt '$pixFmt' belum didukung untuk H.264 (gunakan yuv420p atau yuv420p10le).")
        }
        VideoCodec.H265 -> when (pixFmt) {
            "yuv420p" -> "main"
            "yuv420p10le" -> "main10"
            else -> return err("pix_fmt '$pixFmt' belum didukung (gunakan yuv420p atau yuv420p10le).")
        }
        VideoCodec.VP9 -> when (pixFmt) {
            "yuv420p", "yuva420p" -> "0"
            "yuv420p10le" -> "2"
            else -> return err("pix_fmt '$pixFmt' belum didukung untuk VP9 (gunakan yuv420p, yuv420p10le, atau yuva420p).")
        }
        VideoCodec.AV1_SVT -> when (pixFmt) {
            "yuv420p", "yuv420p10le" -> null
            else -> return err("pix_fmt '$pixFmt' belum didukung untuk AV1 (gunakan yuv420p atau yuv420p10le).")
        }
    }

    if ((codec == VideoCodec.H264 || codec == VideoCodec.H265) && cfg.pass != null && cfg.pass.num !in 1..2) {
        val label = if (codec == VideoCodec.H264) "H.264" else "H.265"
        return err("Nomor pass $label '${cfg.pass.num}' tidak valid (gunakan 1 atau 2).")
    }

    val tune = TuneProfile.from(cfg.tuneProfile)
    val (defaultGop, defaultKeyintMin) = tune.defaultGop(cfg.fpsHint)
    val gop = adv?.filter?.gopSize?.takeIf { it > 0 } ?: cfg.gopSize?.takeIf { it > 0 } ?: defaultGop
    val keyintMin = (adv?.filter?.keyintMin?.takeIf { it > 0 } ?: cfg.keyintMin?.takeIf { it > 0 } ?: defaultKeyintMin)
        .coerceIn(1, gop)

    val effColorSpace = adv?.filter?.colorSpace ?: if (cfg.colorBt709) ColorSpace.BT709 else ColorSpace.KEEP
    val effColorRange = adv?.filter?.colorRange ?: cfg.colorRange
    val isCbr = cfg.rateControl == RateControlMode.CBR

    var vp9Deadline = "good"
    var svtRcMode: Int? = null
    val args = mutableListOf("-c:v", codec.encoder)

    when (codec) {
        VideoCodec.VP9 -> {
            val (deadline, cpuUsed) = parseVp9Speed(cfg.preset).getOrElse { return Result.failure(it) }
            vp9Deadline = deadline
            val flags = adv?.resolveVp9CodecFlags(autoTileColumns(cfg.shortSide))
                ?: Vp9CodecOverrides(tileColumns = autoTileColumns(cfg.shortSide))
            args += listOf(
                "-deadline", deadline,
                "-cpu-used", cpuUsed.toString(),
                "-profile:v", profile!!,
                "-pix_fmt", pixFmt,
                "-row-mt", if (flags.rowMt) "1" else "0",
                "-threads", flags.threads.toString(),
                "-tile-columns", flags.tileColumns.toString(),
                "-tile-rows", flags.tileRows.toString(),
                "-frame-parallel", if (flags.frameParallel) "1" else "0",
                "-g", gop.toString(),
                "-keyint_min", keyintMin.toString(),
            )
        }
        VideoCodec.H264, VideoCodec.H265 -> {
            val preset = (cfg.preset?.trim()?.takeIf { it.isNotEmpty() } ?: codec.defaultPreset).lowercase(Locale.ROOT)
            if (preset !in VALID_X26X_PRESETS) {
                return err("Preset ${codec.encoder} '$preset' tidak valid.")
            }
            val level = normalizeH26xLevel(cfg.level).getOrElse { return Result.failure(it) }
            args += listOf(
                "-preset", preset,
                "-profile:v", profile!!,
            )
            if (level != null) {
                args += listOf("-level:v", level)
            }
            args += listOf(
                "-pix_fmt", pixFmt,
                "-g", gop.toString(),
                "-keyint_min", keyintMin.toString(),
            )
            if (codec == VideoCodec.H265 && (adv?.resolveHvc1Tag(cfg.tagHvc1) ?: cfg.tagHvc1)) {
                args += listOf("-tag:v", "hvc1")
            }
        }
        VideoCodec.AV1_SVT -> {
            val preset = parseSvtPreset(cfg.preset).getOrElse { return Result.failure(it) }
            args += listOf(
                "-preset", preset.toString(),
                "-pix_fmt", pixFmt,
                "-g", gop.toString(),
            )
        }
    }

    when (cfg.rateControl) {
        RateControlMode.CRF -> {
            if (codec == VideoCodec.VP9) args += listOf("-b:v", "0")
            args += listOf("-crf", (cfg.crf ?: codec.defaultCrf).coerceIn(0, codec.maxCrf).toString())
        }
        RateControlMode.VBR -> {
            val br = cfg.bitrateKbps?.takeIf { it > 0 }?.coerceIn(50, 200_000)
                ?: return err("video_bitrate_kbps wajib diisi untuk mode VBR.")
            args += listOf("-b:v", "${br}k")
            if ((codec == VideoCodec.H264 || codec == VideoCodec.H265) && cfg.pass == null) {
                args += listOf("-maxrate", "${(br * 3) / 2}k", "-bufsize", "${br * 2}k")
            }
            if (codec == VideoCodec.AV1_SVT) svtRcMode = 1
        }
        RateControlMode.CBR -> {
            val br = cfg.bitrateKbps?.takeIf { it > 0 }?.coerceIn(50, 200_000)
                ?: return err("video_bitrate_kbps wajib diisi untuk mode CBR.")
            args += listOf("-b:v", "${br}k")
            if (codec != VideoCodec.AV1_SVT) {
                args += listOf("-minrate", "${br}k", "-maxrate", "${br}k", "-bufsize", "${br * 2}k")
            } else {
                svtRcMode = 2
            }
        }
    }

    if ((codec == VideoCodec.H264 || codec == VideoCodec.VP9) && cfg.pass != null) {
        args += listOf("-pass", cfg.pass.num.toString(), "-passlogfile", cfg.pass.logPath)
    }

    when (codec) {
        VideoCodec.H264 -> buildX264Params(
            cfg.paramsEnabled, tune, cfg.customParams, effColorSpace, effColorRange, isCbr, adv?.x264,
        )?.let { args += listOf("-x264-params", it) }

        VideoCodec.H265 -> buildX265Params(
            cfg.paramsEnabled, tune, cfg.customParams, effColorSpace, effColorRange, isCbr,
            cfg.pass?.let { it.num to "${it.logPath}.log" }, adv?.x265,
        )?.let { args += listOf("-x265-params", it) }

        VideoCodec.AV1_SVT -> buildSvtAv1Params(
            cfg.paramsEnabled, tune, cfg.customParams, effColorSpace, effColorRange, svtRcMode, adv?.svtav1,
        )?.let { args += listOf("-svtav1-params", it) }

        VideoCodec.VP9 -> args += buildVp9Flags(
            cfg.paramsEnabled, tune, cfg.customParams,
            isAlpha = pixFmt == "yuva420p", isRealtime = vp9Deadline == "realtime", adv?.vp9,
        )
    }

    return Result.success(args)
}
