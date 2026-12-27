package com.scott.aeroshi.presets

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

val ALLOWED_RESOLUTIONS = setOf(144, 240, 360, 540, 720, 1080, 1440, 2160)
val ALLOWED_FPS = setOf(1, 8, 12, 24, 30, 45, 50, 60, 90, 120, 240)
private val VALID_X26X_PRESETS = setOf("ultrafast", "superfast", "veryfast", "faster", "fast", "medium", "slow", "slower", "veryslow", "placebo")

data class FilterOptions(
    val shortSide: Int? = null,
    val width: Int? = null,
    val height: Int? = null,
    val targetFps: Int? = null,
    val sourceFps: Double? = null,
)

data class FilterPlan(
    val vf: String? = null,
    val forceCfr: Boolean = false,
    val outputRate: String? = null,
    val effectiveFps: Int? = null,
    val setptsSkippedNoSourceFps: Boolean = false,
) {
    val timescale: Int? get() = effectiveFps?.times(1000)
}

data class VideoPass(val num: Int, val logPath: String)

data class VideoEncodeConfig(
    val params: VideoParams,
    val encoderPreset: String? = null,
    val crf: Int? = null,
    val bitrateKbps: Int? = null,
    val pass: VideoPass? = null,
    val pixFmt: String? = null,
    val shortSide: Int? = null,
    val fpsHint: Int? = null,
)

private fun roundFps(fps: Double?): Int? =
    fps?.takeIf { it.isFinite() && it > 0.0 && it <= 240.0 }?.roundToInt()?.coerceIn(1, 240)

private fun evenDim(px: Int): Int = px.coerceAtLeast(2) and 1.inv()

fun buildVideoFilter(opts: FilterOptions, p: VideoParams): FilterPlan {
    val cw = opts.width?.takeIf { it > 0 }
    val ch = opts.height?.takeIf { it > 0 }
    require(cw == null || cw <= 8192) { "Lebar ${cw}px melebihi batas (maks 8192)." }
    require(ch == null || ch <= 8192) { "Tinggi ${ch}px melebihi batas (maks 8192)." }

    val targetRes = if (cw != null || ch != null) null else opts.shortSide?.takeIf { it > 0 }?.also {
        require(it in ALLOWED_RESOLUTIONS) { "Resolusi ${it}p tidak didukung." }
    }
    val targetFps = opts.targetFps?.takeIf { it > 0 }?.also {
        require(it in ALLOWED_FPS) { "Target FPS $it tidak didukung." }
    }

    val chain = mutableListOf<String>()
    val sc = buildList {
        when {
            cw != null && ch != null -> { add("w=${evenDim(cw)}"); add("h=${evenDim(ch)}") }
            cw != null -> { add("w='trunc(min(iw,${evenDim(cw)})/2)*2'"); add("h=-2") }
            ch != null -> { add("w=-2"); add("h='trunc(min(ih,${evenDim(ch)})/2)*2'") }
            targetRes != null -> {
                add("w='if(gt(iw,ih),-2,trunc(min(iw,$targetRes)/2)*2)'")
                add("h='if(gt(iw,ih),trunc(min(ih,$targetRes)/2)*2,-2)'")
            }
        }
        p.colorSpace.scaleMatrix?.let { add("out_color_matrix=$it") }
        p.colorRange.ffmpeg?.let { add("out_range=$it") }
    }
    if (sc.isNotEmpty()) {
        chain += "scale=${(sc + "flags=${p.scaleAlgo.key}+accurate_rnd+full_chroma_int+full_chroma_inp").joinToString(":")}"
    }

    var forceCfr = false; var outRate: String? = null; var effFps: Int? = null; var skipped = false
    val srcFps = roundFps(opts.sourceFps)
    when {
        p.useMinterpolate -> {
            val t = targetFps ?: requireNotNull(srcFps) { "Target FPS wajib dipilih saat minterpolation aktif." }
            if (srcFps != null) chain += "setpts=N/($srcFps*TB)" else skipped = true
            chain += "minterpolate=fps=$t:mi_mode=mci:mc_mode=aobmc:me_mode=bidir:vsbmc=1"
            forceCfr = true; outRate = "$t"; effFps = t
        }
        targetFps != null && p.fixCfrSetpts -> {
            val same = opts.sourceFps != null && abs(opts.sourceFps - targetFps) <= 0.15
            if (same && srcFps != null) {
                chain += "setpts=N/($srcFps*TB)"; outRate = "$srcFps"; effFps = srcFps
            } else {
                chain += "fps=$targetFps"; outRate = "$targetFps"; effFps = targetFps
            }
            forceCfr = true
        }
        targetFps != null -> {
            chain += "fps=$targetFps"; forceCfr = true; outRate = "$targetFps"; effFps = targetFps
        }
        p.fixCfrSetpts -> {
            if (srcFps != null) {
                chain += "setpts=N/($srcFps*TB)"; forceCfr = true; outRate = "$srcFps"; effFps = srcFps
            } else skipped = true
        }
        else -> effFps = srcFps
    }

    val sp = buildList {
        p.colorSpace.prim?.let { add("color_primaries=$it") }
        p.colorSpace.trc?.let { add("color_trc=$it") }
        p.colorSpace.matrix?.let { add("colorspace=$it") }
        p.colorRange.ffmpeg?.let { add("range=$it") }
    }
    if (sp.isNotEmpty()) chain += "setparams=${sp.joinToString(":")}"

    return FilterPlan(chain.takeIf { it.isNotEmpty() }?.joinToString(","), forceCfr, outRate, effFps, skipped)
}

fun buildVideoCodecArgs(cfg: VideoEncodeConfig): List<String> {
    val p = cfg.params.copy().normalize()
    val c = p.codec
    val pixFmt = cfg.pixFmt?.trim()?.takeIf { it.isNotEmpty() } ?: "yuv420p"
    val (defGop, defMin) = p.preset.defaultGop(cfg.fpsHint)
    val gop = p.gopSize?.takeIf { it > 0 } ?: defGop
    val keyintMin = (p.keyintMin?.takeIf { it > 0 } ?: defMin).coerceIn(1, gop)
    val isCbr = p.rateControl == RateControl.CBR

    val args = mutableListOf("-c:v", c.encoder)
    var vp9Realtime = false
    var svtRc: Int? = null

    when (c) {
        VideoCodec.H264, VideoCodec.H265 -> {
            val autoProfile = when (c to pixFmt) {
                VideoCodec.H264 to "yuv420p" -> "high"
                VideoCodec.H264 to "yuv420p10le" -> "high10"
                VideoCodec.H265 to "yuv420p" -> "main"
                VideoCodec.H265 to "yuv420p10le" -> "main10"
                else -> error("pix_fmt '$pixFmt' tidak didukung untuk ${c.encoder}.")
            }
            val profile = p.profile.takeIf {
                (c == VideoCodec.H264 && it in setOf(Profile.BASELINE, Profile.MAIN, Profile.HIGH, Profile.HIGH10)) ||
                    (c == VideoCodec.H265 && it in setOf(Profile.MAIN, Profile.MAIN10))
            }?.wire ?: autoProfile
            val preset = (cfg.encoderPreset?.trim()?.takeIf { it.isNotEmpty() } ?: c.defaultPreset).lowercase(Locale.ROOT)
            require(preset in VALID_X26X_PRESETS) { "Preset ${c.encoder} '$preset' tidak valid." }
            args += listOf("-preset", preset, "-profile:v", profile, "-pix_fmt", pixFmt, "-g", "$gop", "-keyint_min", "$keyintMin")
            if (c == VideoCodec.H265 && p.tagHvc1) args += listOf("-tag:v", "hvc1")
        }
        VideoCodec.VP9 -> {
            val autoProfile = when (pixFmt) {
                "yuv420p", "yuva420p" -> "0"
                "yuv420p10le" -> "2"
                else -> error("pix_fmt '$pixFmt' tidak didukung untuk VP9.")
            }
            val profile = p.profile.takeIf { it in setOf(Profile.VP9_0, Profile.VP9_2) }?.wire ?: autoProfile
            val (deadline, cpu) = parseVp9Speed(cfg.encoderPreset)
            vp9Realtime = deadline == "realtime"
            val tileCols = when (cfg.shortSide) { in 1..360 -> 0; in 361..719 -> 1; in 720..1080 -> 2; in 1081..4320 -> 3; else -> 2 }
            args += listOf("-deadline", deadline, "-cpu-used", "$cpu", "-profile:v", profile, "-pix_fmt", pixFmt,
                "-row-mt", "1", "-tile-columns", "$tileCols", "-g", "$gop", "-keyint_min", "$keyintMin")
        }
        VideoCodec.AV1_SVT -> {
            val preset = parseSvtPreset(cfg.encoderPreset)
            args += listOf("-preset", "$preset", "-pix_fmt", pixFmt, "-g", "$gop")
        }
        else -> args += listOf("-pix_fmt", pixFmt, "-g", "$gop")
    }

    when (p.rateControl) {
        RateControl.CRF -> {
            if (c == VideoCodec.VP9) args += listOf("-b:v", "0")
            args += listOf("-crf", "${(cfg.crf ?: c.defaultCrf).coerceIn(0, c.maxCrf)}")
        }
        RateControl.VBR -> {
            val br = requireNotNull(cfg.bitrateKbps?.takeIf { it > 0 }) { "bitrate wajib diisi untuk VBR." }.coerceIn(50, 200_000)
            args += listOf("-b:v", "${br}k")
            if ((c == VideoCodec.H264 || c == VideoCodec.H265) && cfg.pass == null) {
                args += listOf("-maxrate", "${(br * 3) / 2}k", "-bufsize", "${br * 2}k")
            }
            if (c == VideoCodec.AV1_SVT) svtRc = 1
        }
        RateControl.CBR -> {
            val br = requireNotNull(cfg.bitrateKbps?.takeIf { it > 0 }) { "bitrate wajib diisi untuk CBR." }.coerceIn(50, 200_000)
            args += listOf("-b:v", "${br}k")
            if (c != VideoCodec.AV1_SVT) args += listOf("-minrate", "${br}k", "-maxrate", "${br}k", "-bufsize", "${br * 2}k")
            else svtRc = 2
        }
    }

    if ((c == VideoCodec.H264 || c == VideoCodec.VP9) && cfg.pass != null) {
        args += listOf("-pass", "${cfg.pass.num}", "-passlogfile", cfg.pass.logPath)
    }

    when (c) {
        VideoCodec.H264 -> ParamList().apply {
            set("ref", "${p.refFrames}")
            set("bframes", "${p.bframes}")
            set("aq-mode", "${p.aqMode}")
            set("aq-strength", p.aqStrength.fmt())
            set("qcomp", p.qcomp.fmt())
            set("rc-lookahead", "${p.rcLookahead}")
            set("me", p.me.key)
            set("merange", "${p.merange}")
            set("subme", "${p.subme}")
            set("mbtree", if (p.mbCuTree) "1" else "0")
            set("open-gop", if (p.openGop) "1" else "0")
            set("scenecut", "40")
            p.deblock?.let { set("deblock", "${it.alpha},${it.beta}") }
            p.psyRd?.let { set("psy-rd", "${it.fmt()},${(p.psyTrellis ?: 0.0).fmt()}") }
            p.colorSpace.prim?.let { set("colorprim", it) }
            p.colorSpace.trc?.let { set("transfer", it) }
            p.colorSpace.matrix?.let { set("colormatrix", it) }
            p.colorRange.x264?.let { set("fullrange", it) }
            applyCustom(p.customParams)
            if (isCbr) { set("nal-hrd", "cbr"); set("force-cfr", "1") }
        }.joinColon().takeIf { it.isNotEmpty() }?.let { args += listOf("-x264-params", it) }

        VideoCodec.H265 -> ParamList().apply {
            set("ref", "${p.refFrames}")
            set("bframes", "${p.bframes}")
            set("aq-mode", "${p.aqMode}")
            set("aq-strength", p.aqStrength.fmt())
            set("qcomp", p.qcomp.fmt())
            set("rc-lookahead", "${p.rcLookahead}")
            set("me", p.me.key)
            set("merange", "${p.merange}")
            set("subme", "${p.subme}")
            set("cutree", if (p.mbCuTree) "1" else "0")
            set("open-gop", if (p.openGop) "1" else "0")
            set("sao", if (p.sao) "1" else "0")
            set("strong-intra-smoothing", if (p.strongIntraSmoothing) "1" else "0")
            set("wpp", "1")
            set("frame-threads", "0")
            set("pools", "+")
            set("me", p.me.key)
            set("merange", "${p.merange}")
            set("subme", "${p.subme}")
            p.deblock?.let { set("deblock", "${it.alpha},${it.beta}") }
            p.psyRd?.let { set("psy-rd", it.fmt()) }
            p.rdoq?.let { set("rdoq-level", "${it.level}"); set("psy-rdoq", it.psyRdoq.fmt()) }
            p.colorSpace.prim?.let { set("colorprim", it) }
            p.colorSpace.trc?.let { set("transfer", it) }
            p.colorSpace.matrix?.let { set("colormatrix", it) }
            p.colorRange.x265?.let { set("range", it) }
            if (p.isHdr10) {
                pushIfMissing("hdr10", "1")
                pushIfMissing("hdr10-opt", "1")
                pushIfMissing("repeat-headers", "1")
            }
            applyCustom(p.customParams)
            if (isCbr) set("strict-cbr", "1")
            cfg.pass?.let { set("pass", "${it.num}"); set("stats", "${it.logPath}.log") }
        }.joinColon().takeIf { it.isNotEmpty() }?.let { args += listOf("-x265-params", it) }

        VideoCodec.AV1_SVT -> ParamList().apply {
            set("tune", "${p.svtTune}")
            set("lookahead", "${p.svtLookahead}")
            set("enable-qm", if (p.enableQm) "1" else "0")
            if (p.enableQm) { set("qm-min", "${p.qmMin}"); set("qm-max", "${p.qmMax}") }
            set("film-grain", "${p.filmGrain}")
            if (p.filmGrain > 0 || p.filmGrainDenoise) set("film-grain-denoise", if (p.filmGrainDenoise) "1" else "0")
            set("enable-variance-boost", if (p.enableVarianceBoost) "1" else "0")
            if (p.enableVarianceBoost) set("variance-boost-strength", "${p.varianceBoostStrength}")
            if (p.svtSharpness != 0) set("sharpness", "${p.svtSharpness}")
            p.colorSpace.prim?.let { set("color-primaries", it) }
            p.colorSpace.trc?.let { set("transfer-characteristics", it) }
            p.colorSpace.svtMatrix?.let { set("matrix-coefficients", it) }
            p.colorRange.svt?.let { set("color-range", it) }
            svtRc?.let { set("rc", "$it") }
            set("lp", "0")
            applyCustom(p.customParams)
        }.joinColon().takeIf { it.isNotEmpty() }?.let { args += listOf("-svtav1-params", it) }

        VideoCodec.VP9 -> {
            val altRef = if (p.isAlpha || vp9Realtime) 0 else if (p.autoAltRef) 1 else 0
            args += listOf("-aq-mode", "${p.vp9AqMode}", "-tune-content", p.vp9Tune.key, "-auto-alt-ref", "$altRef")
            if (vp9Realtime) args += listOf("-lag-in-frames", "0")
        }
        else -> Unit
    }

    return args
}

private fun parseVp9Speed(raw: String?): Pair<String, Int> {
    val s = raw?.trim()?.takeIf { it.isNotEmpty() }?.lowercase(Locale.ROOT) ?: return "good" to 4
    s.toIntOrNull()?.let { return (if (it in 0..5) "good" else "realtime") to it.coerceIn(0, 8) }
    return when (s) {
        "placebo", "veryslow" -> "good" to 1; "slower", "slow" -> "good" to 2; "medium" -> "good" to 3
        "fast" -> "good" to 4; "faster" -> "good" to 5; "veryfast" -> "realtime" to 5
        "superfast" -> "realtime" to 6; "ultrafast" -> "realtime" to 8
        else -> "good" to 4
    }
}

private fun parseSvtPreset(raw: String?): Int {
    val s = raw?.trim()?.takeIf { it.isNotEmpty() }?.lowercase(Locale.ROOT) ?: return 5
    s.toIntOrNull()?.let { return it.coerceIn(0, 13) }
    return when (s) {
        "ultrafast" -> 10; "superfast" -> 9; "veryfast" -> 8; "faster" -> 7; "fast" -> 6
        "medium" -> 5; "slow" -> 4; "slower" -> 3; "veryslow" -> 2; "placebo" -> 1
        else -> 5
    }
}

internal fun Double.fmt(): String =
    String.format(Locale.ROOT, "%.2f", if (!isFinite() || abs(this) < 1e-9) 0.0 else this)
        .trimEnd('0').let { if (it.endsWith('.')) "${it}0" else it }
