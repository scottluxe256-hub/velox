package com.scott.aeroshi.presets

import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

enum class VideoCodec(val encoder: String, val defaultCrf: Int, val maxCrf: Int, val defaultPreset: String) {
    H264("libx264", 23, 51, "medium"),
    H265("libx265", 26, 51, "slow"),
    VP9("libvpx-vp9", 31, 63, "4"),
    AV1_SVT("libsvtav1", 36, 63, "5"),
    H264_MC("h264_mediacodec", 23, 51, "medium"),
    HEVC_MC("hevc_mediacodec", 26, 51, "medium");

    val isHevcFamily get() = this == H265 || this == HEVC_MC
    val isMediaCodec get() = this == H264_MC || this == HEVC_MC
}

enum class PresetName {
    NONE, SIGNATURE, BALANCED, FAST, SCREEN, ARCHIVE, ANIME, CINEMATIC, GAME, CUSTOM;

    companion object {
        fun parse(raw: String?): PresetName {
            val k = raw?.trim()?.lowercase(Locale.ROOT) ?: return NONE
            return entries.firstOrNull { it.name.lowercase(Locale.ROOT) == k } ?: NONE
        }
    }
}

enum class Me(val key: String) {
    DIA("dia"), HEX("hex"), UMH("umh"), ESA("esa"), TESA("tesa"), STAR("star"), SEA("sea"), FULL("full")
}

enum class Vp9Tune(val key: String) { DEFAULT("default"), SCREEN("screen"), FILM("film") }

enum class ColorSpace(val scaleMatrix: String?, val prim: String?, val trc: String?, val matrix: String?, val svtMatrix: String?) {
    KEEP(null, null, null, null, null),
    BT709("bt709", "bt709", "bt709", "bt709", "bt709"),
    BT601_NTSC("smpte170m", "smpte170m", "smpte170m", "smpte170m", "smpte170m"),
    BT601_PAL("bt470bg", "bt470bg", "gamma28", "bt470bg", "bt470bg"),
    BT2020("bt2020", "bt2020", "bt2020-10", "bt2020nc", "bt2020-ncl"),
}

enum class ColorRange(val ffmpeg: String?, val x264: String?, val x265: String?, val svt: String?) {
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

enum class RateControl {
    CRF, VBR, CBR;

    companion object {
        fun parse(raw: String): RateControl = when (raw.trim().lowercase(Locale.ROOT)) {
            "", "crf", "cq", "cqp" -> CRF
            "vbr", "abr" -> VBR
            "cbr" -> CBR
            else -> throw IllegalArgumentException("rate_control '$raw' tidak didukung (crf/vbr/cbr).")
        }
    }
}

enum class ScaleAlgo(val key: String) {
    SPLINE("spline"), LANCZOS("lanczos"), BICUBIC("bicubic"), BILINEAR("bilinear"), AREA("area"), NEIGHBOR("neighbor")
}

data class Deblock(var alpha: Int, var beta: Int)
data class Rdoq(val level: Int, val psyRdoq: Double)
data class GopSpec(val secs: Double, val minSecs: Double, val fbGop: Int, val fbMin: Int)
data class Av1Spec(val lookahead: Int, val qmMin: Int, val qmMax: Int = 15, val tune: Int = 0, val enableQm: Boolean = true, val filmGrain: Int = 0, val filmGrainDenoise: Boolean = false)
data class Vp9Spec(val tune: Vp9Tune = Vp9Tune.DEFAULT, val aqMode: Int = 0, val autoAltRef: Boolean = true)

data class PresetSpec(
    val id: PresetName,
    val gop: GopSpec,
    val aqMode: Int,
    val aqStr: Pair<Double, Double>,       // x264 to x265
    val ref: Pair<Int, Int>,
    val bframes: Pair<Int, Int>,
    val lookahead: Pair<Int, Int>,
    val me: Pair<Me, Me>,
    val merange: Pair<Int, Int>,
    val subme: Pair<Int, Int>,
    val deblock: Pair<Deblock?, Deblock?>,
    val psyRd: Pair<Double?, Double?>,
    val psyTrellis: Double?,               // x264
    val rdoq: Rdoq?,                       // x265
    val sao: Boolean,                      // x265
    val sis: Boolean,                      // x265 strong-intra-smoothing
    val av1: Av1Spec,
    val vp9: Vp9Spec,
    val openGop: Boolean = false,
)

private fun <T> same(v: T) = v to v

val ALL_PRESETS: List<PresetSpec> = listOf(
    PresetSpec(PresetName.SIGNATURE, GopSpec(2.0, 0.5, 120, 30), 3, same(0.8), 8 to 5, 8 to 5, same(60), same(Me.UMH), same(24), 9 to 4, same(Deblock(-1, -1)), 1.0 to 1.5, 0.15, Rdoq(2, 1.0), false, true, Av1Spec(40, 0, 15), Vp9Spec(Vp9Tune.DEFAULT, 0, true)),
    PresetSpec(PresetName.BALANCED,  GopSpec(2.0, 0.5, 120, 30), 2, same(1.0), 4 to 3, 5 to 4, 40 to 20, Me.UMH to Me.HEX, same(16), 7 to 2, same(Deblock(0, 0)), 1.0 to null, 0.0, null, true, true, Av1Spec(30, 4, 15), Vp9Spec(Vp9Tune.DEFAULT, 0, true)),
    PresetSpec(PresetName.FAST,      GopSpec(2.0, 0.5, 120, 30), 2, same(1.0), same(2), same(3), 20 to 15, same(Me.HEX), 16 to 12, 5 to 1, Deblock(0, 0) to null, same(null), null, null, true, true, Av1Spec(15, 8, 15), Vp9Spec(Vp9Tune.DEFAULT, 0, false)),
    PresetSpec(PresetName.SCREEN,    GopSpec(4.0, 0.5, 240, 30), 1, same(0.8), 5 to 3, 6 to 4, 40 to 20, Me.UMH to Me.HEX, same(16), 8 to 2, same(Deblock(-1, -1)), 0.4 to null, 0.0, null, false, false, Av1Spec(30, 0, 12), Vp9Spec(Vp9Tune.SCREEN, 0, true)),
    PresetSpec(PresetName.ARCHIVE,   GopSpec(5.0, 0.5, 300, 30), 2, same(0.9), 8 to 4, 10 to 6, 60 to 30, Me.UMH to Me.HEX, 24 to 16, 9 to 3, same(Deblock(0, 0)), 0.8 to 1.0, 0.1, null, true, true, Av1Spec(60, 4, 15), Vp9Spec(Vp9Tune.DEFAULT, 1, true)),
    PresetSpec(PresetName.ANIME,     GopSpec(4.0, 0.5, 240, 30), 3, 0.6 to 0.8, 8 to 5, 8 to 5, same(60), same(Me.UMH), same(24), 9 to 4, Deblock(0, 0) to Deblock(-1, -1), 0.5 to 1.5, 0.0, Rdoq(2, 1.0), false, false, Av1Spec(50, 0, 15), Vp9Spec(Vp9Tune.DEFAULT, 1, true)),
    PresetSpec(PresetName.CINEMATIC, GopSpec(2.5, 0.5, 150, 30), 2, same(1.0), 6 to 4, 6 to 4, 50 to 40, same(Me.UMH), same(24), 9 to 3, same(Deblock(-1, -1)), 1.0 to 2.0, 0.15, Rdoq(2, 1.2), false, true, Av1Spec(40, 2, 15), Vp9Spec(Vp9Tune.DEFAULT, 1, true)),
    PresetSpec(PresetName.GAME,      GopSpec(2.0, 1.0 / 3.0, 120, 20), 3, same(0.9), 4 to 3, 4 to 3, 30 to 25, Me.UMH to Me.HEX, 24 to 16, 7 to 2, same(Deblock(-1, -1)), 1.0 to 1.2, 0.1, Rdoq(1, 0.8), false, true, Av1Spec(25, 4, 15), Vp9Spec(Vp9Tune.DEFAULT, 2, true)),
)

private val DEFAULT_GOP = GopSpec(4.0, 1.0, 240, 24)

fun PresetName.defaultGop(fpsHint: Int? = null): Pair<Int, Int> {
    val g = ALL_PRESETS.firstOrNull { it.id == this }?.gop ?: DEFAULT_GOP
    val fps = fpsHint?.takeIf { it > 0 } ?: return g.fbGop to g.fbMin
    val gop = (fps * g.secs).roundToInt().coerceIn(1, 600)
    return gop to (fps * g.minSecs).roundToInt().coerceIn(1, gop)
}

internal fun Double.finiteOr(fb: Double) = if (isFinite()) this else fb

private fun Double.finiteOr(fb: Double) = if (isFinite()) this else fb
internal fun Double.fmt(): String = String.format(Locale.ROOT, "%.2f", if (!isFinite() || abs(this) < 1e-9) 0.0 else this)
    .trimEnd('0').let { if (it.endsWith('.')) "${it}0" else it }
