package com.scott.aeroshi.presets

import java.util.Locale
import kotlin.math.abs

enum class Profile(val wire: String?) {
    AUTO(null), BASELINE("baseline"), MAIN("main"), HIGH("high"),
    HIGH10("high10"), MAIN10("main10"), VP9_0("0"), VP9_2("2"),
}

enum class BitrateMode(val wire: String) { VBR("vbr"), CBR("cbr") }

enum class RdoqPreset(val rdoq: Rdoq?) {
    OFF_FAST(Rdoq(0, 0.0)),
    ANIME_CLEAN(Rdoq(1, 0.6)),
    BALANCED(Rdoq(1, 1.0)),
    FILM_DETAIL(Rdoq(2, 1.5)),
    FILM_GRAIN(Rdoq(2, 2.5)),
    CUSTOM(null);

    companion object {
        fun match(r: Rdoq?): RdoqPreset? {
            if (r == null) return null
            fun eq(a: Double, b: Double) = abs(a - b) < 1e-6
            return when {
                r.level == 0 && eq(r.psyRdoq, 0.0) -> OFF_FAST
                r.level == 1 && eq(r.psyRdoq, 0.6) -> ANIME_CLEAN
                r.level == 1 && eq(r.psyRdoq, 1.0) -> BALANCED
                r.level == 2 && eq(r.psyRdoq, 1.5) -> FILM_DETAIL
                r.level == 2 && eq(r.psyRdoq, 2.5) -> FILM_GRAIN
                else -> CUSTOM
            }
        }
    }
}

data class VideoParams(
    var codec: VideoCodec = VideoCodec.H265,
    var preset: PresetName = PresetName.NONE,
    var isCustom: Boolean = false,
    // Filter & output
    var colorSpace: ColorSpace = ColorSpace.KEEP,
    var colorRange: ColorRange = ColorRange.KEEP,
    var scaleAlgo: ScaleAlgo = ScaleAlgo.SPLINE,
    var gopSize: Int? = null,
    var keyintMin: Int? = null,
    var fixCfrSetpts: Boolean = false,
    var useMinterpolate: Boolean = false,
    var tagHvc1: Boolean = false,
    var rateControl: RateControl = RateControl.CRF,
    var bitrateMode: BitrateMode = BitrateMode.VBR,
    var profile: Profile = Profile.AUTO,
    // x264 / x265 inti
    var aqMode: Int = 2,
    var aqStrength: Double = 1.0,
    var deblock: Deblock? = Deblock(0, 0),
    var psyRd: Double? = null,
    var psyTrellis: Double? = null,
    var refFrames: Int = 3,
    var bframes: Int = 4,
    var rcLookahead: Int = 20,
    var sao: Boolean = true,
    var strongIntraSmoothing: Boolean = true,
    var openGop: Boolean = false,
    var qcomp: Double = 0.60,
    var mbCuTree: Boolean = true,
    var me: Me = Me.HEX,
    var subme: Int = 2,
    var merange: Int = 16,
    var rdoq: Rdoq? = null,
    // SVT-AV1
    var svtTune: Int = 0,
    var svtLookahead: Int = 30,
    var enableQm: Boolean = true,
    var qmMin: Int = 4,
    var qmMax: Int = 15,
    var filmGrain: Int = 0,
    var filmGrainDenoise: Boolean = false,
    var enableVarianceBoost: Boolean = false,
    var varianceBoostStrength: Int = 2,
    var svtSharpness: Int = 0,
    // VP9
    var vp9Tune: Vp9Tune = Vp9Tune.DEFAULT,
    var vp9AqMode: Int = 0,
    var autoAltRef: Boolean = true,
    // Override teks & runtime flags
    var customParams: String = "",
    var isHdr10: Boolean = false,
    var isAlpha: Boolean = false,
    var isRealtime: Boolean = false,
) {
    fun applyPreset(name: PresetName, fpsHint: Int? = null) = apply {
        val pr = ALL_PRESETS.firstOrNull { it.id == name }
        preset = name
        isCustom = (name == PresetName.CUSTOM)
        if (pr == null) return@apply

        val (g, k) = name.defaultGop(fpsHint)
        gopSize = g; keyintMin = k
        aqMode = pr.aqMode; openGop = pr.openGop; qcomp = 0.60; mbCuTree = true

        when (codec) {
            VideoCodec.H264 -> {
                aqStrength = pr.aqStr.first; refFrames = pr.ref.first; bframes = pr.bframes.first
                rcLookahead = pr.lookahead.first; me = pr.me.first; merange = pr.merange.first; subme = pr.subme.first
                deblock = pr.deblock.first?.copy(); psyRd = pr.psyRd.first; psyTrellis = pr.psyTrellis; rdoq = null
            }
            VideoCodec.H265 -> {
                aqStrength = pr.aqStr.second; refFrames = pr.ref.second; bframes = pr.bframes.second
                rcLookahead = pr.lookahead.second; me = pr.me.second; merange = pr.merange.second; subme = pr.subme.second
                deblock = pr.deblock.second?.copy(); psyRd = pr.psyRd.second; psyTrellis = null; rdoq = pr.rdoq
                sao = pr.sao; strongIntraSmoothing = pr.sis
            }
            else -> Unit
        }

        svtTune = pr.av1.tune; svtLookahead = pr.av1.lookahead; enableQm = pr.av1.enableQm
        qmMin = pr.av1.qmMin; qmMax = pr.av1.qmMax; filmGrain = pr.av1.filmGrain; filmGrainDenoise = pr.av1.filmGrainDenoise
        enableVarianceBoost = false; varianceBoostStrength = 2; svtSharpness = 0
        vp9Tune = pr.vp9.tune; vp9AqMode = pr.vp9.aqMode; autoAltRef = pr.vp9.autoAltRef
        customParams = ""
    }

    fun normalize() = apply {
        if (useMinterpolate) fixCfrSetpts = false
        if (!codec.isHevcFamily) tagHvc1 = false
        if (isAlpha || isRealtime) autoAltRef = false

        aqStrength = aqStrength.finiteOr(1.0).coerceIn(0.0, 3.0)
        qcomp = qcomp.finiteOr(0.60).coerceIn(0.0, 1.0)
        refFrames = refFrames.coerceIn(1, 16)
        bframes = bframes.coerceIn(0, 16)
        rcLookahead = rcLookahead.coerceIn(0, 250)
        deblock?.let { it.alpha = it.alpha.coerceIn(-6, 6); it.beta = it.beta.coerceIn(-6, 6) }

        when (codec) {
            VideoCodec.H264 -> {
                aqMode = aqMode.coerceIn(0, 3); subme = subme.coerceIn(0, 11); merange = merange.coerceIn(4, 64)
                if (me in setOf(Me.STAR, Me.SEA, Me.FULL)) me = Me.UMH
            }
            VideoCodec.H265 -> {
                aqMode = aqMode.coerceIn(0, 4); subme = subme.coerceIn(0, 7); merange = merange.coerceIn(0, 92)
                if (me in setOf(Me.ESA, Me.TESA)) me = Me.HEX
            }
            else -> Unit
        }
        svtTune = svtTune.coerceIn(0, 2); svtLookahead = svtLookahead.coerceIn(0, 120)
        qmMin = qmMin.coerceIn(0, 15); qmMax = qmMax.coerceIn(qmMin, 15)
        filmGrain = filmGrain.coerceIn(0, 50)
        varianceBoostStrength = varianceBoostStrength.coerceIn(1, 4)
        svtSharpness = svtSharpness.coerceIn(-7, 7)
        vp9AqMode = vp9AqMode.coerceIn(0, 3)
        if (gopSize != null && keyintMin != null && keyintMin!! > gopSize!!) keyintMin = gopSize
    }
}

private val ALLOWED_VP9_KEYS = setOf(
    "lag-in-frames", "auto-alt-ref", "arnr-maxframes", "arnr-strength", "arnr-type",
    "aq-mode", "enable-tpl", "sharpness", "tune-content", "tune", "static-thresh",
    "drop-threshold", "error-resilient", "lossless", "undershoot-pct", "overshoot-pct",
    "minsection-pct", "maxsection-pct", "max-intra-rate", "max-inter-rate", "gf-cbr-boost",
    "noise-sensitivity", "corpus-complexity", "qmin", "qmax",
    "row-mt", "threads", "tile-columns", "tile-rows", "frame-parallel", "deadline",
)

internal class ParamList {
    private val items = LinkedHashMap<String, Pair<String, String>>()

    fun set(key: String, value: String) {
        when (key.lowercase(Locale.ROOT)) {
            "no-sao" -> items.remove("sao")
            "sao" -> items.remove("no-sao")
            "no-strong-intra-smoothing" -> items.remove("strong-intra-smoothing")
            "strong-intra-smoothing" -> items.remove("no-strong-intra-smoothing")
        }
        val k = key.lowercase(Locale.ROOT)
        items[k] = key to value
    }

    fun pushIfMissing(key: String, value: String) {
        val k = key.lowercase(Locale.ROOT)
        if (k !in items) items[k] = key to value
    }

    fun applyCustom(raw: String, vp9Only: Boolean = false) {
        if (raw.isBlank()) return
        raw.filterNot { it in "\\\n\r\t" }.split(':').forEach { tok ->
            val clean = tok.trim().trimStart('-')
            if (clean.isEmpty()) return@forEach
            val eq = clean.indexOf('=')
            if (eq >= 0) {
                val k = clean.substring(0, eq).trim()
                val v = clean.substring(eq + 1).trim()
                if (k.isNotEmpty() && v.isNotEmpty() && (!vp9Only || k.lowercase(Locale.ROOT) in ALLOWED_VP9_KEYS)) {
                    set(if (vp9Only) k.lowercase(Locale.ROOT) else k, v)
                }
            } else if (!vp9Only && clean.none { it.isWhitespace() }) {
                set(clean, "")
            }
        }
    }

    fun joinColon(): String = items.values.joinToString(":") { (k, v) -> if (v.isEmpty()) k else "$k=$v" }
    fun entries(): Collection<Pair<String, String>> = items.values
}

private fun Double.finiteOr(fb: Double) = if (isFinite()) this else fb
internal fun Double.fmt(): String = String.format(Locale.ROOT, "%.2f", if (!isFinite() || abs(this) < 1e-9) 0.0 else this)
    .trimEnd('0').let { if (it.endsWith('.')) "${it}0" else it }
