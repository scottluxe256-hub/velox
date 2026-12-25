package com.scott.aeroshi.presets

import java.util.Locale
import kotlin.math.roundToInt

enum class TuneProfile(
    private val aliases: Set<String>,
    private val gopSecs: Double,
    private val minSecs: Double,
    private val fallbackGop: Int,
    private val fallbackKeyintMin: Int,
) {
    NONE(emptySet(), 4.0, 1.0, 240, 24),
    SIGNATURE(setOf("signature", "velox", "velox_signature"), 2.0, 0.5, 120, 30),
    BALANCED(setOf("balanced", "standard", "standar", "seimbang"), 2.0, 0.5, 120, 30),
    FAST(setOf("fast", "light", "cepat", "ringan"), 2.0, 0.5, 120, 30),
    SCREEN(setOf("screen", "screen_record", "text", "teks", "layar"), 4.0, 0.5, 240, 30),
    ARCHIVE(setOf("archive", "compact", "hemat", "arsip"), 5.0, 0.5, 300, 30),
    ANIME(setOf("anime", "kartun", "cartoon"), 4.0, 0.5, 240, 30),
    CINEMATIC(setOf("cinematic", "film"), 2.5, 0.5, 150, 30),
    GAME(setOf("game", "gaming"), 2.0, 1.0 / 3.0, 120, 20),
    CUSTOM(setOf("custom", "kustom"), 4.0, 1.0, 240, 24);

    fun defaultGop(fpsHint: Int?): Pair<Int, Int> {
        val fps = fpsHint?.takeIf { it > 0 } ?: return fallbackGop to fallbackKeyintMin
        val gop = (fps * gopSecs).roundToInt().coerceIn(1, 600)
        val keyintMin = (fps * minSecs).roundToInt().coerceIn(1, gop)
        return gop to keyintMin
    }

    companion object {
        fun from(raw: String?): TuneProfile {
            val key = raw?.trim()?.lowercase(Locale.ROOT) ?: return NONE
            return entries.firstOrNull { key in it.aliases } ?: NONE
        }
    }
}

private val X265_PRESETS = mapOf(
    TuneProfile.SIGNATURE to "ref=5:bframes=5:aq-mode=3:aq-strength=0.8:qg-size=32:psy-rd=1.5:psy-rdoq=1.0:rdoq-level=2:deblock=-1,-1:rc-lookahead=60:me=umh:merange=24:subme=4:wpp=1:frame-threads=0:pools=+:no-sao=1:open-gop=0",
    TuneProfile.BALANCED to "ref=3:bframes=4:b-adapt=1:aq-mode=2:aq-strength=1.0:deblock=0,0:rc-lookahead=20:me=hex:merange=16:subme=2:early-skip=1:limit-refs=3:sao=1:open-gop=0:wpp=1:frame-threads=0:pools=+",
    TuneProfile.FAST to "ref=2:bframes=3:b-adapt=0:aq-mode=2:aq-strength=1.0:rc-lookahead=15:me=hex:merange=12:subme=1:early-skip=1:fast-intra=1:limit-refs=3:limit-modes=1:rskip=1:sao=1:open-gop=0:wpp=1:frame-threads=0:pools=+",
    TuneProfile.SCREEN to "ref=3:bframes=4:b-adapt=1:aq-mode=1:aq-strength=0.8:deblock=-1,-1:rc-lookahead=20:me=hex:merange=16:subme=2:tskip=1:no-sao=1:no-strong-intra-smoothing=1:open-gop=0:wpp=1:frame-threads=0:pools=+",
    TuneProfile.ARCHIVE to "ref=4:bframes=6:b-adapt=2:aq-mode=2:aq-strength=0.9:psy-rd=1.0:deblock=0,0:rc-lookahead=30:me=hex:merange=16:subme=3:sao=1:open-gop=0:wpp=1:frame-threads=0:pools=+",
    TuneProfile.ANIME to "ref=5:bframes=5:aq-mode=3:aq-strength=0.8:qg-size=32:psy-rd=1.5:psy-rdoq=1.0:rdoq-level=2:deblock=-1,-1:rc-lookahead=60:me=umh:merange=24:subme=4:wpp=1:frame-threads=0:pools=+:no-sao=1:no-strong-intra-smoothing=1:open-gop=0",
    TuneProfile.CINEMATIC to "ref=4:bframes=4:aq-mode=2:aq-strength=1.0:qg-size=32:psy-rd=2.0:psy-rdoq=1.2:rdoq-level=2:deblock=-1,-1:rc-lookahead=40:me=umh:merange=24:subme=3:wpp=1:frame-threads=0:pools=+:no-sao=1:open-gop=0",
    TuneProfile.GAME to "ref=3:bframes=3:b-adapt=1:aq-mode=3:aq-strength=0.9:qg-size=32:psy-rd=1.2:psy-rdoq=0.8:rdoq-level=1:deblock=-1,-1:rc-lookahead=25:me=hex:merange=16:subme=2:wpp=1:frame-threads=0:pools=+:no-sao=1:open-gop=0",
)

private val X264_PRESETS = mapOf(
    TuneProfile.SIGNATURE to "ref=8:bframes=8:b-adapt=2:b-pyramid=normal:direct=auto:weightb=1:weightp=2:aq-mode=3:aq-strength=0.8:psy-rd=1.0,0.15:deblock=-1,-1:trellis=2:rc-lookahead=60:me=umh:merange=24:subme=9:mixed-refs=1:8x8dct=1:partitions=all:no-dct-decimate=1:no-fast-pskip=1:open-gop=0",
    TuneProfile.BALANCED to "ref=4:bframes=5:b-adapt=2:b-pyramid=normal:direct=auto:weightp=2:aq-mode=2:aq-strength=1.0:psy-rd=1.0,0.0:deblock=0,0:trellis=1:rc-lookahead=40:me=umh:merange=16:subme=7:mixed-refs=1:8x8dct=1:open-gop=0",
    TuneProfile.FAST to "ref=2:bframes=3:b-adapt=1:direct=spatial:weightp=1:aq-mode=2:aq-strength=1.0:deblock=0,0:trellis=0:rc-lookahead=20:me=hex:merange=16:subme=5:8x8dct=1:fast-pskip=1:dct-decimate=1:open-gop=0",
    TuneProfile.SCREEN to "ref=5:bframes=6:b-adapt=2:b-pyramid=normal:direct=auto:weightp=2:aq-mode=1:aq-strength=0.8:psy-rd=0.4,0.0:deblock=-1,-1:trellis=1:rc-lookahead=40:me=umh:merange=16:subme=8:mixed-refs=1:8x8dct=1:no-dct-decimate=1:no-fast-pskip=1:open-gop=0",
    TuneProfile.ARCHIVE to "ref=8:bframes=10:b-adapt=2:b-pyramid=normal:direct=auto:weightb=1:weightp=2:aq-mode=2:aq-strength=0.9:psy-rd=0.8,0.1:deblock=0,0:trellis=2:rc-lookahead=60:me=umh:merange=24:subme=9:mixed-refs=1:8x8dct=1:open-gop=0",
    TuneProfile.ANIME to "ref=8:bframes=8:b-adapt=2:b-pyramid=normal:direct=auto:weightb=1:weightp=2:aq-mode=3:aq-strength=0.6:psy-rd=0.5,0.0:deblock=0,0:trellis=2:rc-lookahead=60:me=umh:merange=24:subme=9:mixed-refs=1:8x8dct=1:partitions=all:no-dct-decimate=1:no-fast-pskip=1:open-gop=0",
    TuneProfile.CINEMATIC to "ref=6:bframes=6:b-adapt=2:b-pyramid=normal:direct=auto:weightb=1:weightp=2:aq-mode=2:aq-strength=1.0:psy-rd=1.0,0.15:deblock=-1,-1:trellis=2:rc-lookahead=50:me=umh:merange=24:subme=9:mixed-refs=1:8x8dct=1:partitions=all:no-dct-decimate=1:no-fast-pskip=1:open-gop=0",
    TuneProfile.GAME to "ref=4:bframes=4:b-adapt=1:b-pyramid=normal:direct=auto:weightp=2:aq-mode=3:aq-strength=0.9:psy-rd=1.0,0.1:deblock=-1,-1:trellis=1:rc-lookahead=30:me=umh:merange=24:subme=7:mixed-refs=1:8x8dct=1:open-gop=0",
)

private val VP9_PRESETS = mapOf(
    TuneProfile.SIGNATURE to "lag-in-frames=25:auto-alt-ref=1:arnr-maxframes=5:arnr-strength=2:aq-mode=0:enable-tpl=1:sharpness=1:tune-content=default",
    TuneProfile.BALANCED to "lag-in-frames=16:auto-alt-ref=1:arnr-maxframes=5:arnr-strength=3:aq-mode=0:enable-tpl=1:sharpness=0:tune-content=default",
    TuneProfile.FAST to "lag-in-frames=8:auto-alt-ref=0:arnr-maxframes=0:arnr-strength=0:aq-mode=0:enable-tpl=0:sharpness=0:tune-content=default",
    TuneProfile.SCREEN to "lag-in-frames=16:auto-alt-ref=1:arnr-maxframes=0:arnr-strength=0:aq-mode=0:enable-tpl=1:sharpness=2:tune-content=screen",
    TuneProfile.ARCHIVE to "lag-in-frames=25:auto-alt-ref=1:arnr-maxframes=7:arnr-strength=4:aq-mode=1:enable-tpl=1:sharpness=0:tune-content=default",
    TuneProfile.ANIME to "lag-in-frames=25:auto-alt-ref=1:arnr-maxframes=0:arnr-strength=0:aq-mode=1:enable-tpl=1:sharpness=1:tune-content=default",
    TuneProfile.CINEMATIC to "lag-in-frames=25:auto-alt-ref=1:arnr-maxframes=7:arnr-strength=3:aq-mode=1:enable-tpl=1:sharpness=0:tune-content=default",
    TuneProfile.GAME to "lag-in-frames=16:auto-alt-ref=1:arnr-maxframes=0:arnr-strength=0:aq-mode=2:enable-tpl=1:sharpness=1:tune-content=default",
)

private val SVTAV1_PRESETS = mapOf(
    TuneProfile.SIGNATURE to "tune=0:enable-qm=1:qm-min=0:qm-max=15:enable-overlays=1:scd=1:lookahead=40:enable-tf=0:enable-dlf=1:enable-restoration=1:enable-cdef=1:scm=2:film-grain=0",
    TuneProfile.BALANCED to "tune=0:enable-qm=1:qm-min=4:qm-max=15:enable-overlays=1:scd=1:lookahead=30:enable-tf=1:enable-dlf=1:enable-restoration=1:enable-cdef=1:scm=0:film-grain=0",
    TuneProfile.FAST to "tune=0:fast-decode=1:enable-qm=1:qm-min=8:qm-max=15:enable-overlays=0:scd=1:lookahead=15:enable-tf=1:enable-dlf=1:enable-restoration=0:enable-cdef=1:scm=0:film-grain=0",
    TuneProfile.SCREEN to "tune=0:enable-qm=1:qm-min=0:qm-max=12:enable-overlays=1:scd=1:lookahead=30:enable-tf=0:enable-dlf=1:enable-restoration=1:enable-cdef=0:scm=1:film-grain=0",
    TuneProfile.ARCHIVE to "tune=0:enable-qm=1:qm-min=4:qm-max=15:enable-overlays=1:scd=1:lookahead=60:enable-tf=1:enable-dlf=1:enable-restoration=1:enable-cdef=1:scm=2:film-grain=0",
    TuneProfile.ANIME to "tune=0:enable-qm=1:qm-min=0:qm-max=15:enable-overlays=1:scd=1:lookahead=50:enable-tf=0:enable-dlf=1:enable-restoration=1:enable-cdef=1:scm=2:film-grain=0",
    TuneProfile.CINEMATIC to "tune=0:enable-qm=1:qm-min=2:qm-max=15:enable-overlays=1:scd=1:lookahead=40:enable-tf=1:enable-dlf=1:enable-restoration=1:enable-cdef=1:scm=0:film-grain=0:film-grain-denoise=0",
    TuneProfile.GAME to "tune=0:fast-decode=1:enable-qm=1:qm-min=4:qm-max=15:enable-overlays=1:scd=1:lookahead=25:enable-tf=1:enable-dlf=1:enable-restoration=1:enable-cdef=1:scm=0:film-grain=0",
)

private val ALLOWED_VP9_KEYS = setOf(
    "lag-in-frames", "auto-alt-ref", "arnr-maxframes", "arnr-strength", "arnr-type",
    "aq-mode", "enable-tpl", "sharpness", "tune-content", "tune",
    "static-thresh", "drop-threshold", "error-resilient", "lossless",
    "undershoot-pct", "overshoot-pct", "minsection-pct", "maxsection-pct",
    "max-intra-rate", "max-inter-rate", "gf-cbr-boost", "noise-sensitivity",
    "corpus-complexity", "qmin", "qmax",
)

private val VALID_QG_SIZES = setOf(8, 16, 32, 64)

data class X264Advanced(
    val refFrames: Int? = null,      // 1..16
    val bframes: Int? = null,        // 0..16
    val rcLookahead: Int? = null,    // 0..250
    val merange: Int? = null,        // 4..64
    val aqStrength: Float? = null,   // 0.0..3.0
    val psyRd: Float? = null,        // 0.0..3.0
    val psyTrellis: Float? = null,   // 0.0..3.0
    val deblockAlpha: Int? = null,   // -6..6
    val deblockBeta: Int? = null,    // -6..6
    val weightb: Boolean? = null,
    val mixedRefs: Boolean? = null,
    val dct8x8: Boolean? = null,
    val dctDecimate: Boolean? = null,
    val fastPskip: Boolean? = null,
    val openGop: Boolean? = null,
    val bAdapt: Int? = null,         // 0..2
    val bPyramid: String? = null,    // none | strict | normal
    val direct: String? = null,      // none | spatial | temporal | auto
    val weightp: Int? = null,        // 0..2
    val partitions: String? = null,  // none | default | p8x8,b8x8,i8x8,i4x4 | all
    val aqMode: Int? = null,         // 0..3
    val trellis: Int? = null,        // 0..2
    val me: String? = null,          // dia | hex | umh | esa | tesa
    val subme: Int? = null,          // 0..11
    val deblock: Boolean? = null,    // deblock | no-deblock
    val mbtree: Boolean? = null,     // mbtree=1/0
    val cabac: Boolean? = null,      // cabac=1/0
) {
    companion object {
        fun fromProfile(profile: TuneProfile): X264Advanced {
            val raw = X264_PRESETS[profile] ?: return X264Advanced()
            val map = ParamMap().apply { load(raw) }
            val psyParts = map.valueOf("psy-rd")?.split(',', limit = 2)
            val deblockOff = map.hasKey("no-deblock") && map.boolOf("no-deblock") != false
            val deblockRaw = map.valueOf("deblock")
            val deblockParts = deblockRaw?.split(',', limit = 2)
            val dAlpha = if (!deblockOff) deblockParts?.getOrNull(0)?.trim()?.toIntOrNull() else null
            val dBeta = if (!deblockOff) deblockParts?.getOrNull(1)?.trim()?.toIntOrNull() else null
            val dEnabled = when {
                deblockOff -> false
                deblockRaw != null && (dAlpha != null || dBeta != null) -> true
                else -> map.boolOf("deblock")
            }
            val normPartitions = map.valueOf("partitions")?.let { p ->
                if (p.equals("p8x8,b8x8,i8x8,i4x4", ignoreCase = true)) "default" else p.lowercase(Locale.ROOT)
            }
            return X264Advanced(
                refFrames = map.intOf("ref"),
                bframes = map.intOf("bframes"),
                rcLookahead = map.intOf("rc-lookahead"),
                merange = map.intOf("merange"),
                aqStrength = map.floatOf("aq-strength"),
                psyRd = psyParts?.getOrNull(0)?.trim()?.toFloatOrNull(),
                psyTrellis = psyParts?.getOrNull(1)?.trim()?.toFloatOrNull(),
                deblockAlpha = dAlpha,
                deblockBeta = dBeta,
                weightb = map.boolOf("weightb"),
                mixedRefs = map.boolOf("mixed-refs"),
                dct8x8 = map.boolOf("8x8dct"),
                dctDecimate = map.toggleBoolOf("dct-decimate", "no-dct-decimate"),
                fastPskip = map.toggleBoolOf("fast-pskip", "no-fast-pskip"),
                openGop = map.boolOf("open-gop"),
                bAdapt = map.intOf("b-adapt"),
                bPyramid = map.valueOf("b-pyramid")?.lowercase(Locale.ROOT),
                direct = map.valueOf("direct")?.lowercase(Locale.ROOT),
                weightp = map.intOf("weightp"),
                partitions = normPartitions,
                aqMode = map.intOf("aq-mode"),
                trellis = map.intOf("trellis"),
                me = map.valueOf("me")?.lowercase(Locale.ROOT),
                subme = map.intOf("subme"),
                deblock = dEnabled,
                mbtree = map.toggleBoolOf("mbtree", "no-mbtree"),
                cabac = map.toggleBoolOf("cabac", "no-cabac"),
            )
        }
    }
}

data class X265Advanced(
    val refFrames: Int? = null,      // 1..16
    val bframes: Int? = null,        // 0..16
    val rcLookahead: Int? = null,    // 0..250
    val merange: Int? = null,        // 0..92
    val aqStrength: Float? = null,   // 0.0..3.0
    val psyRd: Float? = null,        // 0.0..5.0
    val psyRdoq: Float? = null,      // 0.0..50.0
    val deblockAlpha: Int? = null,   // -6..6
    val deblockBeta: Int? = null,    // -6..6
    val frameThreads: Int? = null,   // 0..16
    val tagHvc1: Boolean? = null,
    val sao: Boolean? = null,
    val strongIntraSmoothing: Boolean? = null,
    val tskip: Boolean? = null,
    val earlySkip: Boolean? = null,
    val fastIntra: Boolean? = null,
    val limitModes: Boolean? = null,
    val wpp: Boolean? = null,
    val openGop: Boolean? = null,
    val bAdapt: Int? = null,         // 0..2
    val aqMode: Int? = null,         // 0..4
    val qgSize: Int? = null,         // 8 | 16 | 32 | 64
    val rdoqLevel: Int? = null,      // 0..2
    val me: String? = null,          // dia | hex | umh | star | sea | full
    val subme: Int? = null,          // 0..7
    val limitRefs: Int? = null,      // 0..3
    val rskip: Int? = null,          // 0..2
    val pools: String? = null,       // + | none | 1 | 2 | 4 | 8
    val deblock: Boolean? = null,       // deblock | no-deblock
    val cutree: Boolean? = null,        // cutree=1/0
    val bPyramid: Boolean? = null,      // b-pyramid=1/0
    val weightp: Boolean? = null,       // weightp=1/0
    val weightb: Boolean? = null,       // weightb=1/0
    val rect: Boolean? = null,          // rect=1/0
    val amp: Boolean? = null,           // amp=1/0
    val saoNonDeblock: Boolean? = null, // sao-non-deblock=1/0
    val tskipFast: Boolean? = null,     // tskip-fast=1/0
    val rd: Int? = null,                // 1..6
) {
    companion object {
        fun fromProfile(profile: TuneProfile): X265Advanced {
            val raw = X265_PRESETS[profile] ?: return X265Advanced()
            val map = ParamMap().apply { load(raw) }
            val deblockOff = map.hasKey("no-deblock") && map.boolOf("no-deblock") != false
            val deblockRaw = map.valueOf("deblock")
            val deblockParts = deblockRaw?.split(',', limit = 2)
            val dAlpha = if (!deblockOff) deblockParts?.getOrNull(0)?.trim()?.toIntOrNull() else null
            val dBeta = if (!deblockOff) deblockParts?.getOrNull(1)?.trim()?.toIntOrNull() else null
            val dEnabled = when {
                deblockOff -> false
                deblockRaw != null && (dAlpha != null || dBeta != null) -> true
                else -> map.boolOf("deblock")
            }
            return X265Advanced(
                refFrames = map.intOf("ref"),
                bframes = map.intOf("bframes"),
                rcLookahead = map.intOf("rc-lookahead"),
                merange = map.intOf("merange"),
                aqStrength = map.floatOf("aq-strength"),
                psyRd = map.floatOf("psy-rd"),
                psyRdoq = map.floatOf("psy-rdoq"),
                deblockAlpha = dAlpha,
                deblockBeta = dBeta,
                frameThreads = map.intOf("frame-threads"),
                sao = map.toggleBoolOf("sao", "no-sao"),
                strongIntraSmoothing = map.toggleBoolOf("strong-intra-smoothing", "no-strong-intra-smoothing"),
                tskip = map.boolOf("tskip"),
                earlySkip = map.boolOf("early-skip"),
                fastIntra = map.boolOf("fast-intra"),
                limitModes = map.boolOf("limit-modes"),
                wpp = map.boolOf("wpp"),
                openGop = map.boolOf("open-gop"),
                bAdapt = map.intOf("b-adapt"),
                aqMode = map.intOf("aq-mode"),
                qgSize = map.intOf("qg-size"),
                rdoqLevel = map.intOf("rdoq-level"),
                me = map.valueOf("me")?.lowercase(Locale.ROOT),
                subme = map.intOf("subme"),
                limitRefs = map.intOf("limit-refs"),
                rskip = map.intOf("rskip"),
                pools = map.valueOf("pools"),
                deblock = dEnabled,
                cutree = map.toggleBoolOf("cutree", "no-cutree"),
                bPyramid = map.toggleBoolOf("b-pyramid", "no-b-pyramid"),
                weightp = map.toggleBoolOf("weightp", "no-weightp"),
                weightb = map.toggleBoolOf("weightb", "no-weightb"),
                rect = map.toggleBoolOf("rect", "no-rect"),
                amp = map.toggleBoolOf("amp", "no-amp"),
                saoNonDeblock = map.toggleBoolOf("sao-non-deblock", "no-sao-non-deblock"),
                tskipFast = map.toggleBoolOf("tskip-fast", "no-tskip-fast"),
                rd = map.intOf("rd"),
            )
        }
    }
}

data class SvtAv1Advanced(
    val lookahead: Int? = null,            // 0..120
    val qmMin: Int? = null,                // 0..15
    val qmMax: Int? = null,                // 0..15
    val filmGrain: Int? = null,            // 0..50
    val enableQm: Boolean? = null,
    val enableOverlays: Boolean? = null,
    val scd: Boolean? = null,
    val enableTf: Boolean? = null,
    val enableDlf: Boolean? = null,
    val enableRestoration: Boolean? = null,
    val enableCdef: Boolean? = null,
    val filmGrainDenoise: Boolean? = null,
    val tune: Int? = null,                 // 0 VQ | 1 PSNR | 2 SSIM
    val fastDecode: Int? = null,           // 0..2
    val scm: Int? = null,                  // 0..2
) {
    companion object {
        fun fromProfile(profile: TuneProfile): SvtAv1Advanced {
            val raw = SVTAV1_PRESETS[profile] ?: return SvtAv1Advanced()
            val map = ParamMap().apply { load(raw) }
            return SvtAv1Advanced(
                lookahead = map.intOf("lookahead"),
                qmMin = map.intOf("qm-min"),
                qmMax = map.intOf("qm-max"),
                filmGrain = map.intOf("film-grain"),
                enableQm = map.boolOf("enable-qm"),
                enableOverlays = map.boolOf("enable-overlays"),
                scd = map.boolOf("scd"),
                enableTf = map.boolOf("enable-tf"),
                enableDlf = map.boolOf("enable-dlf"),
                enableRestoration = map.boolOf("enable-restoration"),
                enableCdef = map.boolOf("enable-cdef"),
                filmGrainDenoise = map.boolOf("film-grain-denoise"),
                tune = map.intOf("tune"),
                fastDecode = map.intOf("fast-decode"),
                scm = map.intOf("scm"),
            )
        }
    }
}

data class Vp9Advanced(
    val lagInFrames: Int? = null,     // 0..25
    val arnrMaxframes: Int? = null,   // 0..15
    val arnrStrength: Int? = null,    // 0..6
    val sharpness: Int? = null,       // 0..7
    val threads: Int? = null,         // 0..16
    val autoAltRef: Boolean? = null,
    val enableTpl: Boolean? = null,
    val rowMt: Boolean? = null,
    val frameParallel: Boolean? = null,
    val aqMode: Int? = null,          // 0..3
    val tuneContent: String? = null,  // default | screen | film
    val tileColumns: Int? = null,     // 0..6
    val tileRows: Int? = null,        // 0..2
) {
    companion object {
        fun fromProfile(profile: TuneProfile): Vp9Advanced {
            val raw = VP9_PRESETS[profile] ?: return Vp9Advanced()
            val map = ParamMap().apply { load(raw, vp9Only = true) }
            return Vp9Advanced(
                lagInFrames = map.intOf("lag-in-frames"),
                arnrMaxframes = map.intOf("arnr-maxframes"),
                arnrStrength = map.intOf("arnr-strength"),
                sharpness = map.intOf("sharpness"),
                autoAltRef = map.boolOf("auto-alt-ref"),
                enableTpl = map.boolOf("enable-tpl"),
                aqMode = map.intOf("aq-mode"),
                tuneContent = map.valueOf("tune-content")?.lowercase(Locale.ROOT),
            )
        }
    }
}

data class Vp9CodecOverrides(
    val threads: Int = 0,
    val rowMt: Boolean = true,
    val tileColumns: Int = 2,
    val tileRows: Int = 0,
    val frameParallel: Boolean = false,
)

data class MediaCodecAdvanced(
    val tagHvc1: Boolean? = null,
    val bitrateMode: String? = null,  // vbr | cbr
)

data class VideoAdvancedConfig(
    val filter: VideoFilterAdvanced = VideoFilterAdvanced(),
    val x264: X264Advanced = X264Advanced(),
    val x265: X265Advanced = X265Advanced(),
    val svtav1: SvtAv1Advanced = SvtAv1Advanced(),
    val vp9: Vp9Advanced = Vp9Advanced(),
    val mediacodec: MediaCodecAdvanced = MediaCodecAdvanced(),
) {
    fun resolveHvc1Tag(fallback: Boolean): Boolean = x265.tagHvc1 ?: fallback
    fun resolveMediaCodecHvc1Tag(fallback: Boolean): Boolean = mediacodec.tagHvc1 ?: fallback
    fun resolveMediaCodecBitrateMode(fallback: String): String =
        if ((mediacodec.bitrateMode ?: fallback).trim().equals("cbr", ignoreCase = true)) "cbr" else "vbr"

    fun resolveVp9CodecFlags(defaultTileCols: Int): Vp9CodecOverrides = Vp9CodecOverrides(
        threads = (vp9.threads ?: 0).coerceIn(0, 16),
        rowMt = vp9.rowMt ?: true,
        tileColumns = (vp9.tileColumns ?: defaultTileCols).coerceIn(0, 6),
        tileRows = (vp9.tileRows ?: 0).coerceIn(0, 2),
        frameParallel = vp9.frameParallel ?: false,
    )
}

private class ParamMap {
    private val map = LinkedHashMap<String, Pair<String, String?>>()

    fun hasKey(key: String): Boolean = map.containsKey(key.lowercase(Locale.ROOT))

    fun valueOf(key: String): String? = map[key.lowercase(Locale.ROOT)]?.second

    fun intOf(key: String): Int? = valueOf(key)?.trim()?.toIntOrNull()

    fun floatOf(key: String): Float? = valueOf(key)?.trim()?.toFloatOrNull()

    fun boolOf(key: String): Boolean? {
        val lower = key.lowercase(Locale.ROOT)
        if (!map.containsKey(lower)) return null
        return when (map[lower]?.second?.trim()?.lowercase(Locale.ROOT)) {
            null, "", "1", "true", "on", "yes" -> true
            "0", "false", "off", "no" -> false
            else -> null
        }
    }

    fun toggleBoolOf(onKey: String, offKey: String): Boolean? {
        val offLower = offKey.lowercase(Locale.ROOT)
        val onLower = onKey.lowercase(Locale.ROOT)
        if (map.containsKey(offLower)) {
            return when (map[offLower]?.second?.trim()?.lowercase(Locale.ROOT)) {
                "0", "false", "off", "no" -> true
                else -> false
            }
        }
        return boolOf(onLower)
    }

    fun putIfMissing(key: String, value: String) {
        val lower = key.lowercase(Locale.ROOT)
        if (map[lower]?.second == null) map[lower] = key to value
    }

    fun setInPlace(key: String, value: String?, lowerKey: Boolean = false) {
        val lower = key.lowercase(Locale.ROOT)
        if (lower.isNotEmpty()) map[lower] = (if (lowerKey) lower else key) to value
    }

    fun setAliases(key: String, value: String, vararg aliases: String) {
        val lower = key.lowercase(Locale.ROOT)
        map.remove(lower)
        aliases.forEach { map.remove(it.lowercase(Locale.ROOT)) }
        map[lower] = key to value
    }

    fun setBool(key: String, value: Boolean?) {
        value ?: return
        setAliases(key, if (value) "1" else "0", key, "no-$key")
    }

    fun setInt(key: String, value: Int?, min: Int, max: Int) {
        value?.let { setAliases(key, it.coerceIn(min, max).toString()) }
    }

    fun setFloat(key: String, value: Float?, min: Float, max: Float) {
        value?.let { setAliases(key, it.coerceIn(min, max).fmt2()) }
    }

    fun setTogglePair(value: Boolean?, onKey: String, offKey: String) {
        value ?: return
        setAliases(if (value) onKey else offKey, "1", onKey, offKey)
    }

    fun setDeblock(enabled: Boolean?, alpha: Int?, beta: Int?) {
        if (enabled == false) {
            setAliases("no-deblock", "1", "deblock", "no-deblock")
            return
        }
        if (alpha == null && beta == null) {
            if (enabled == true) {
                val (baseA, baseB) = parsePairInt(valueOf("deblock"), 0, 0)
                setAliases("deblock", "${baseA.coerceIn(-6, 6)},${baseB.coerceIn(-6, 6)}", "deblock", "no-deblock")
            }
            return
        }
        val (baseA, baseB) = parsePairInt(valueOf("deblock"), 0, 0)
        setAliases(
            "deblock",
            "${(alpha ?: baseA).coerceIn(-6, 6)},${(beta ?: baseB).coerceIn(-6, 6)}",
            "deblock", "no-deblock",
        )
    }

    fun load(raw: String?, vp9Only: Boolean = false) {
        if (raw.isNullOrBlank()) return
        raw.filterNot { it == '\\' || it == '\n' || it == '\r' || it == '\t' }
            .split(':')
            .forEach { token ->
                val clean = token.trim().trimStart('-')
                if (clean.isEmpty()) return@forEach
                val eq = clean.indexOf('=')
                if (eq >= 0) {
                    val k = clean.substring(0, eq).trim()
                    val v = clean.substring(eq + 1).trim()
                    if (k.isEmpty() || v.isEmpty()) return@forEach
                    if (!vp9Only || k.lowercase(Locale.ROOT) in ALLOWED_VP9_KEYS) {
                        setInPlace(k, v, lowerKey = vp9Only)
                    }
                } else if (!vp9Only && clean.none { it.isWhitespace() }) {
                    setInPlace(clean, null)
                }
            }
    }

    fun joinColon(): String? = map.values
        .takeIf { it.isNotEmpty() }
        ?.joinToString(":") { (k, v) -> if (v == null) k else "$k=$v" }

    fun toVp9Args(): List<String> = buildList(map.size * 2) {
        map.values.forEach { (k, v) ->
            add("-$k")
            add(v.orEmpty())
        }
    }
}

private fun Float.fmt2(): String = String.format(Locale.ROOT, "%.2f", this)

private fun parsePairFloat(raw: String?, fbA: Float, fbB: Float): Pair<Float, Float> {
    val parts = raw?.split(',', limit = 2) ?: return fbA to fbB
    if (parts.size < 2) return fbA to fbB
    return (parts[0].trim().toFloatOrNull() ?: fbA) to (parts[1].trim().toFloatOrNull() ?: fbB)
}

private fun parsePairInt(raw: String?, fbA: Int, fbB: Int): Pair<Int, Int> {
    val parts = raw?.split(',', limit = 2) ?: return fbA to fbB
    if (parts.size < 2) return fbA to fbB
    return (parts[0].trim().toIntOrNull() ?: fbA) to (parts[1].trim().toIntOrNull() ?: fbB)
}

private fun ParamMap.loadPreset(
    enabled: Boolean,
    profile: TuneProfile,
    customParams: String?,
    table: Map<TuneProfile, String>,
    vp9Only: Boolean = false,
) {
    if (!enabled) return
    val raw = if (profile == TuneProfile.CUSTOM) customParams else table[profile]
    load(raw, vp9Only)
}

private fun ParamMap.putColorTags(tags: Triple<String, String, String>?, keys: Triple<String, String, String>) {
    tags ?: return
    putIfMissing(keys.first, tags.first)
    putIfMissing(keys.second, tags.second)
    putIfMissing(keys.third, tags.third)
}

internal fun buildX264Params(
    paramsEnabled: Boolean,
    profile: TuneProfile,
    customParams: String?,
    colorSpace: ColorSpace,
    colorRange: ColorRange,
    isCbr: Boolean,
    adv: X264Advanced?,
): String? = ParamMap().apply {
    loadPreset(paramsEnabled, profile, customParams, X264_PRESETS)
    adv?.let { x ->
        setInt("ref", x.refFrames, 1, 16)
        setInt("bframes", x.bframes, 0, 16)
        setInt("rc-lookahead", x.rcLookahead, 0, 250)
        setInt("merange", x.merange, 4, 64)
        setFloat("aq-strength", x.aqStrength, 0f, 3f)
        if (x.psyRd != null || x.psyTrellis != null) {
            val (baseRd, baseTr) = parsePairFloat(valueOf("psy-rd"), 1f, 0f)
            setAliases(
                "psy-rd",
                "${(x.psyRd ?: baseRd).coerceIn(0f, 3f).fmt2()},${(x.psyTrellis ?: baseTr).coerceIn(0f, 3f).fmt2()}",
            )
        }
        setDeblock(x.deblock, x.deblockAlpha, x.deblockBeta)
        setBool("mbtree", x.mbtree)
        setBool("cabac", x.cabac)
        setBool("weightb", x.weightb)
        setBool("mixed-refs", x.mixedRefs)
        setBool("8x8dct", x.dct8x8)
        setTogglePair(x.dctDecimate, "dct-decimate", "no-dct-decimate")
        setTogglePair(x.fastPskip, "fast-pskip", "no-fast-pskip")
        setBool("open-gop", x.openGop)
        setInt("b-adapt", x.bAdapt, 0, 2)
        x.bPyramid?.trim()?.lowercase(Locale.ROOT)?.let {
            setAliases("b-pyramid", if (it == "strict" || it == "normal") it else "none")
        }
        x.direct?.trim()?.lowercase(Locale.ROOT)?.let {
            setAliases("direct", if (it == "none" || it == "spatial" || it == "temporal") it else "auto")
        }
        setInt("weightp", x.weightp, 0, 2)
        x.partitions?.trim()?.let { raw ->
            val v = when (raw.lowercase(Locale.ROOT)) {
                "none" -> "none"
                "default" -> "p8x8,b8x8,i8x8,i4x4"
                "all", "" -> "all"
                else -> raw
            }
            setAliases("partitions", v)
        }
        setInt("aq-mode", x.aqMode, 0, 3)
        setInt("trellis", x.trellis, 0, 2)
        x.me?.trim()?.lowercase(Locale.ROOT)?.let {
            setAliases("me", if (it in setOf("dia", "hex", "esa", "tesa")) it else "umh")
        }
        setInt("subme", x.subme, 0, 11)
    }
    putColorTags(colorSpace.x26xTags, Triple("colorprim", "transfer", "colormatrix"))
    colorRange.x264Str?.let { putIfMissing("fullrange", it) }
    if (isCbr) {
        setAliases("nal-hrd", "cbr")
        setAliases("force-cfr", "1")
    }
}.joinColon()

internal fun buildX265Params(
    paramsEnabled: Boolean,
    profile: TuneProfile,
    customParams: String?,
    colorSpace: ColorSpace,
    colorRange: ColorRange,
    isCbr: Boolean,
    passInfo: Pair<Int, String>?,
    adv: X265Advanced?,
): String? = ParamMap().apply {
    loadPreset(paramsEnabled, profile, customParams, X265_PRESETS)
    adv?.let { x ->
        setInt("ref", x.refFrames, 1, 16)
        setInt("bframes", x.bframes, 0, 16)
        setInt("rc-lookahead", x.rcLookahead, 0, 250)
        setInt("merange", x.merange, 0, 92)
        setFloat("aq-strength", x.aqStrength, 0f, 3f)
        setFloat("psy-rd", x.psyRd, 0f, 5f)
        setFloat("psy-rdoq", x.psyRdoq, 0f, 50f)
        setDeblock(x.deblock, x.deblockAlpha, x.deblockBeta)
        setInt("frame-threads", x.frameThreads, 0, 16)
        setTogglePair(x.sao, "sao", "no-sao")
        setTogglePair(x.strongIntraSmoothing, "strong-intra-smoothing", "no-strong-intra-smoothing")
        setBool("sao-non-deblock", x.saoNonDeblock)
        setBool("cutree", x.cutree)
        setBool("b-pyramid", x.bPyramid)
        setBool("weightp", x.weightp)
        setBool("weightb", x.weightb)
        setBool("rect", x.rect)
        setBool("amp", x.amp)
        setBool("tskip", x.tskip)
        setBool("tskip-fast", x.tskipFast)
        setBool("early-skip", x.earlySkip)
        setBool("fast-intra", x.fastIntra)
        setBool("limit-modes", x.limitModes)
        setBool("wpp", x.wpp)
        setBool("open-gop", x.openGop)
        setInt("b-adapt", x.bAdapt, 0, 2)
        setInt("aq-mode", x.aqMode, 0, 4)
        x.qgSize?.takeIf { it in VALID_QG_SIZES }?.let { setAliases("qg-size", it.toString()) }
        setInt("rdoq-level", x.rdoqLevel, 0, 2)
        setInt("rd", x.rd, 1, 6)
        x.me?.trim()?.lowercase(Locale.ROOT)?.let {
            setAliases("me", if (it in setOf("dia", "hex", "star", "sea", "full")) it else "umh")
        }
        setInt("subme", x.subme, 0, 7)
        setInt("limit-refs", x.limitRefs, 0, 3)
        setInt("rskip", x.rskip, 0, 2)
        x.pools?.trim()?.takeIf { p ->
            p.isNotEmpty() && p.none { it == ':' || it == ' ' || it == '\n' || it == '\r' }
        }?.let { setAliases("pools", it) }
    }
    putColorTags(colorSpace.x26xTags, Triple("colorprim", "transfer", "colormatrix"))
    colorRange.x265Str?.let { putIfMissing("range", it) }
    if (isCbr) setAliases("strict-cbr", "1")
    passInfo?.let { (num, statsPath) ->
        setAliases("pass", num.toString())
        setAliases("stats", statsPath)
    }
}.joinColon()

internal fun buildSvtAv1Params(
    paramsEnabled: Boolean,
    profile: TuneProfile,
    customParams: String?,
    colorSpace: ColorSpace,
    colorRange: ColorRange,
    rcMode: Int?,
    adv: SvtAv1Advanced?,
): String? = ParamMap().apply {
    loadPreset(paramsEnabled, profile, customParams, SVTAV1_PRESETS)
    adv?.let { s ->
        setInt("lookahead", s.lookahead, 0, 120)
        if (s.qmMin != null || s.qmMax != null) {
            val qmin = (s.qmMin ?: valueOf("qm-min")?.toIntOrNull() ?: 0).coerceIn(0, 15)
            val qmax = (s.qmMax ?: valueOf("qm-max")?.toIntOrNull() ?: 15).coerceIn(0, 15).coerceAtLeast(qmin)
            setAliases("qm-min", qmin.toString())
            setAliases("qm-max", qmax.toString())
        }
        setInt("film-grain", s.filmGrain, 0, 50)
        setBool("enable-qm", s.enableQm)
        setBool("enable-overlays", s.enableOverlays)
        setBool("scd", s.scd)
        setBool("enable-tf", s.enableTf)
        setBool("enable-dlf", s.enableDlf)
        setBool("enable-restoration", s.enableRestoration)
        setBool("enable-cdef", s.enableCdef)
        setBool("film-grain-denoise", s.filmGrainDenoise)
        setInt("tune", s.tune, 0, 2)
        setInt("fast-decode", s.fastDecode, 0, 2)
        setInt("scm", s.scm, 0, 2)
    }
    putColorTags(colorSpace.svtAv1Tags, Triple("color-primaries", "transfer-characteristics", "matrix-coefficients"))
    colorRange.svtAv1Str?.let { putIfMissing("color-range", it) }
    rcMode?.let { setAliases("rc", it.toString()) }
}.joinColon()

internal fun buildVp9Flags(
    paramsEnabled: Boolean,
    profile: TuneProfile,
    customParams: String?,
    isAlpha: Boolean,
    isRealtime: Boolean,
    adv: Vp9Advanced?,
): List<String> = ParamMap().apply {
    loadPreset(paramsEnabled, profile, customParams, VP9_PRESETS, vp9Only = true)
    adv?.let { v ->
        v.lagInFrames?.let { setInPlace("lag-in-frames", it.coerceIn(0, 25).toString(), lowerKey = true) }
        v.arnrMaxframes?.let { setInPlace("arnr-maxframes", it.coerceIn(0, 15).toString(), lowerKey = true) }
        v.arnrStrength?.let { setInPlace("arnr-strength", it.coerceIn(0, 6).toString(), lowerKey = true) }
        v.sharpness?.let { setInPlace("sharpness", it.coerceIn(0, 7).toString(), lowerKey = true) }
        v.autoAltRef?.let { setInPlace("auto-alt-ref", if (it) "1" else "0", lowerKey = true) }
        v.enableTpl?.let { setInPlace("enable-tpl", if (it) "1" else "0", lowerKey = true) }
        v.aqMode?.let { setInPlace("aq-mode", it.coerceIn(0, 3).toString(), lowerKey = true) }
        v.tuneContent?.trim()?.lowercase(Locale.ROOT)?.let {
            setInPlace("tune-content", if (it == "screen" || it == "film") it else "default", lowerKey = true)
        }
    }
    if (isAlpha) setInPlace("auto-alt-ref", "0", lowerKey = true)
    if (isRealtime) {
        setInPlace("lag-in-frames", "0", lowerKey = true)
        setInPlace("auto-alt-ref", "0", lowerKey = true)
    }
}.toVp9Args()
