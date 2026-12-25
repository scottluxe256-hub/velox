package com.scott.aeroshi.presets

import java.util.Locale

val BG_COLOR_PRESETS: List<Pair<String, String>> = listOf(
    "Putih" to "#FFFFFF",
    "Hitam" to "#000000",
    "Abu-abu" to "#808080",
    "Merah" to "#FF0000",
    "Hijau" to "#00FF00",
    "Biru" to "#0000FF",
)

const val PNG8_PALETTE_FILTER: String =
    "split[s0][s1];" +
        "[s0]palettegen=max_colors=256:reserve_transparent=1:stats_mode=full[p];" +
        "[s1][p]paletteuse=dither=sierra2_4a"

private val ALLOWED_WEBP_KEYS = setOf(
    "lossless", "quality", "compression_level", "qscale", "cr_threshold", "cr_size",
)

private val ALLOWED_PNG_KEYS = setOf(
    "compression_level", "pred", "dpi",
)

private val AVIF_LOSSLESS_OVERRIDE = listOf(
    "lossless" to "1",
    "enable-qm" to "0",
    "aq-mode" to "0",
    "enable-cdef" to "0",
    "enable-restoration" to "0",
)

private val HEIC_LOSSLESS_OVERRIDE = listOf(
    "lossless" to "1",
    "no-sao" to "1",
    "aq-mode" to "0",
    "psy-rd" to "0",
    "psy-rdoq" to "0",
)

private val HEIC_STILL_MANDATORY = listOf(
    "keyint" to "1",
    "min-keyint" to "1",
    "scenecut" to "0",
    "bframes" to "0",
    "open-gop" to "0",
    "repeat-headers" to "0",
    "aud" to "0",
    "info" to "0",
    "log-level" to "error",
    "colorprim" to "bt709",
    "transfer" to "bt709",
    "colormatrix" to "bt709",
    "range" to "full",
)

private val ALLOWED_JPG_KEYS = setOf(
    "q:v", "qscale", "huffman", "qmin", "qmax", "lmin", "lmax", "mbd", "pred",
)

data class JpgPresetDefaults(
    val defaultQscale: Int,
    val defaultHuffman: String,
    val defaultPixFmt: String,
    val isLossless: Boolean = false, // JPG / mjpeg tidak mendukung true lossless
)

data class WebpPresetDefaults(
    val defaultQuality: Int,
    val defaultCompressionLevel: Int,
    val defaultPixFmt: String,
    val isLossless: Boolean,
)

data class PngPresetDefaults(
    val defaultCompressionLevel: Int,
    val defaultPred: String,
    val usePalette: Boolean,
    val isLossless: Boolean,
)

data class AvifPresetDefaults(
    val defaultCrf: Int,
    val defaultCpuUsed: Int,
    val defaultPixFmt: String,
    val isLossless: Boolean,
)

data class HeicPresetDefaults(
    val defaultCrf: Int,
    val defaultEffort: Int, // 0 (placebo) .. 8 (ultrafast)
    val defaultPixFmt: String,
    val isLossless: Boolean,
)

data class JpgPresetDefaults(
    val defaultQscale: Int,
    val defaultHuffman: String,
    val defaultPixFmt: String,
)

enum class PhotoTuneProfile(private val aliases: Set<String>) {
    NONE(emptySet()),
    SIGNATURE(setOf("signature", "aeroshi", "aeroshi_signature", "velox", "velox_signature")),
    BALANCED(setOf("balanced", "standard", "standar", "seimbang")),
    FAST(setOf("fast", "light", "cepat", "ringan")),
    ARCHIVE(setOf("archive", "compact", "hemat", "arsip")),
    LOSSLESS(setOf("lossless", "murni")),
    SCREEN(setOf("screen", "text", "teks", "ui", "screenshot")),
    ANIME(setOf("anime", "kartun", "ilustrasi", "illustration", "webtoon")),
    PHOTO(setOf("photo", "foto", "portrait", "natural")),
    CUSTOM(setOf("custom", "kustom"));

    fun webpDefaults(): WebpPresetDefaults = when (this) {
        SIGNATURE -> WebpPresetDefaults(85, 6, "yuv420p", false)
        BALANCED -> WebpPresetDefaults(78, 4, "yuv420p", false)
        FAST -> WebpPresetDefaults(75, 1, "yuv420p", false)
        ARCHIVE -> WebpPresetDefaults(65, 6, "yuv420p", false)
        LOSSLESS -> WebpPresetDefaults(100, 6, "bgra", true)
        SCREEN -> WebpPresetDefaults(75, 4, "bgra", true)
        ANIME -> WebpPresetDefaults(90, 6, "yuv420p", false)
        PHOTO -> WebpPresetDefaults(82, 5, "yuv420p", false)
        NONE, CUSTOM -> WebpPresetDefaults(85, 6, "yuv420p", false)
    }

    fun pngDefaults(): PngPresetDefaults = when (this) {
        SIGNATURE -> PngPresetDefaults(7, "mixed", false, true)
        BALANCED -> PngPresetDefaults(5, "mixed", false, true)
        FAST -> PngPresetDefaults(1, "none", false, true)
        ARCHIVE -> PngPresetDefaults(9, "mixed", true, false)
        LOSSLESS -> PngPresetDefaults(9, "mixed", false, true)
        SCREEN -> PngPresetDefaults(8, "sub", false, true)
        ANIME -> PngPresetDefaults(8, "paeth", false, true)
        PHOTO -> PngPresetDefaults(8, "avg", false, true)
        NONE, CUSTOM -> PngPresetDefaults(7, "mixed", false, true)
    }

    fun avifDefaults(): AvifPresetDefaults = when (this) {
        SIGNATURE -> AvifPresetDefaults(28, 4, "yuv420p10le", false)
        BALANCED -> AvifPresetDefaults(32, 5, "yuv420p", false)
        FAST -> AvifPresetDefaults(34, 6, "yuv420p", false)
        ARCHIVE -> AvifPresetDefaults(36, 3, "yuv420p10le", false)
        LOSSLESS -> AvifPresetDefaults(0, 5, "yuv444p", true)
        SCREEN -> AvifPresetDefaults(24, 4, "yuv444p", false)
        ANIME -> AvifPresetDefaults(26, 4, "yuv420p10le", false)
        PHOTO -> AvifPresetDefaults(28, 3, "yuv420p10le", false)
        NONE, CUSTOM -> AvifPresetDefaults(28, 4, "yuv420p10le", false)
    }

    fun heicDefaults(): HeicPresetDefaults = when (this) {
        SIGNATURE -> HeicPresetDefaults(24, 3, "yuv420p10le", false)
        BALANCED -> HeicPresetDefaults(27, 4, "yuv420p", false)
        FAST -> HeicPresetDefaults(29, 6, "yuv420p", false)
        ARCHIVE -> HeicPresetDefaults(31, 2, "yuv420p10le", false)
        LOSSLESS -> HeicPresetDefaults(0, 4, "yuv444p", true)
        SCREEN -> HeicPresetDefaults(20, 3, "yuv444p", false)
        ANIME -> HeicPresetDefaults(22, 3, "yuv420p10le", false)
        PHOTO -> HeicPresetDefaults(24, 2, "yuv420p10le", false)
        NONE, CUSTOM -> HeicPresetDefaults(24, 3, "yuv420p10le", false)
    }

    fun jpgDefaults(): JpgPresetDefaults = when (this) {
        SIGNATURE -> JpgPresetDefaults(3, "optimal", "yuvj420p", false)
        BALANCED -> JpgPresetDefaults(5, "optimal", "yuvj420p", false)
        FAST -> JpgPresetDefaults(5, "default", "yuvj420p", false)
        ARCHIVE -> JpgPresetDefaults(8, "optimal", "yuvj420p", false)
        LOSSLESS -> JpgPresetDefaults(2, "optimal", "yuvj444p", false)
        SCREEN -> JpgPresetDefaults(4, "optimal", "yuvj444p", false)
        ANIME -> JpgPresetDefaults(3, "optimal", "yuvj444p", false)
        PHOTO -> JpgPresetDefaults(2, "optimal", "yuvj422p", false)
        NONE, CUSTOM -> JpgPresetDefaults(3, "optimal", "yuvj420p", false)
    }

    companion object {
        fun from(raw: String?): PhotoTuneProfile {
            val key = raw?.trim()?.lowercase(Locale.ROOT) ?: return NONE
            return entries.firstOrNull { key in it.aliases } ?: NONE
        }
    }
}

private val WEBP_PRESETS = mapOf(
    PhotoTuneProfile.SIGNATURE to "lossless=0:quality=85:compression_level=6",
    PhotoTuneProfile.BALANCED to "lossless=0:quality=78:compression_level=4",
    PhotoTuneProfile.FAST to "lossless=0:quality=75:compression_level=1",
    PhotoTuneProfile.ARCHIVE to "lossless=0:quality=65:compression_level=6",
    PhotoTuneProfile.LOSSLESS to "lossless=1:quality=100:compression_level=6",
    PhotoTuneProfile.SCREEN to "lossless=1:quality=75:compression_level=4",
    PhotoTuneProfile.ANIME to "lossless=0:quality=90:compression_level=6",
    PhotoTuneProfile.PHOTO to "lossless=0:quality=82:compression_level=5",
)

private val PNG_PRESETS = mapOf(
    PhotoTuneProfile.SIGNATURE to "compression_level=7:pred=mixed",
    PhotoTuneProfile.BALANCED to "compression_level=5:pred=mixed",
    PhotoTuneProfile.FAST to "compression_level=1:pred=none",
    PhotoTuneProfile.ARCHIVE to "compression_level=9:pred=mixed",
    PhotoTuneProfile.LOSSLESS to "compression_level=9:pred=mixed",
    PhotoTuneProfile.SCREEN to "compression_level=8:pred=sub",
    PhotoTuneProfile.ANIME to "compression_level=8:pred=paeth",
    PhotoTuneProfile.PHOTO to "compression_level=8:pred=avg",
)

private val AVIF_PRESETS = mapOf(
    PhotoTuneProfile.SIGNATURE to "enable-qm=1:qm-min=0:qm-max=15:sharpness=0:aq-mode=0:enable-cdef=1:enable-restoration=1:tune=ssim",
    PhotoTuneProfile.BALANCED to "enable-qm=1:qm-min=2:qm-max=15:sharpness=0:aq-mode=1:enable-cdef=1:enable-restoration=1:tune=ssim",
    PhotoTuneProfile.FAST to "enable-qm=0:sharpness=0:aq-mode=0:enable-cdef=1:enable-restoration=0",
    PhotoTuneProfile.ARCHIVE to "enable-qm=1:qm-min=4:qm-max=15:sharpness=1:aq-mode=1:enable-cdef=1:enable-restoration=1:tune=ssim",
    PhotoTuneProfile.LOSSLESS to "lossless=1:enable-qm=0:aq-mode=0:enable-cdef=0:enable-restoration=0:tune=psnr",
    PhotoTuneProfile.SCREEN to "tune-content=screen:enable-palette=1:enable-intrabc=1:enable-qm=1:qm-min=0:sharpness=0:aq-mode=0:enable-cdef=0:enable-restoration=0",
    PhotoTuneProfile.ANIME to "enable-qm=1:qm-min=0:qm-max=15:sharpness=0:aq-mode=1:enable-palette=1:enable-cdef=1:enable-restoration=1:tune=ssim",
    PhotoTuneProfile.PHOTO to "enable-qm=1:qm-min=0:qm-max=15:sharpness=0:aq-mode=1:deltaq-mode=2:enable-cdef=1:enable-restoration=1:tune=ssim",
)

private val HEIC_PRESETS = mapOf(
    PhotoTuneProfile.SIGNATURE to "aq-mode=3:aq-strength=0.90:psy-rd=1.80:psy-rdoq=1.00:rdoq-level=2:deblock=-1,-1:no-sao=1:no-strong-intra-smoothing=1:rect=1:amp=1",
    PhotoTuneProfile.BALANCED to "aq-mode=2:aq-strength=0.80:psy-rd=1.50:psy-rdoq=0.60:rdoq-level=1:deblock=0,0:no-sao=1",
    PhotoTuneProfile.FAST to "aq-mode=1:aq-strength=0.70:psy-rd=1.20:deblock=0,0:no-sao=1:fast-intra=1",
    PhotoTuneProfile.ARCHIVE to "aq-mode=3:aq-strength=1.00:psy-rd=1.60:psy-rdoq=1.20:rdoq-level=2:deblock=-1,-1:no-sao=1",
    PhotoTuneProfile.LOSSLESS to "lossless=1:no-sao=1:aq-mode=0:psy-rd=0:psy-rdoq=0",
    PhotoTuneProfile.SCREEN to "no-sao=1:no-strong-intra-smoothing=1:tskip=1:tskip-fast=0:aq-mode=0:psy-rd=2.00:deblock=-2,-2",
    PhotoTuneProfile.ANIME to "aq-mode=3:aq-strength=0.95:psy-rd=2.00:psy-rdoq=1.20:rdoq-level=2:deblock=-1,-1:no-sao=1:no-strong-intra-smoothing=1:tu-intra-depth=3",
    PhotoTuneProfile.PHOTO to "aq-mode=2:aq-strength=0.90:psy-rd=1.80:psy-rdoq=1.00:rdoq-level=2:deblock=-1,-1:no-sao=1",
)

private val JPG_PRESETS = mapOf(
    PhotoTuneProfile.SIGNATURE to "q:v=3:huffman=optimal",
    PhotoTuneProfile.BALANCED to "q:v=5:huffman=optimal",
    PhotoTuneProfile.FAST to "q:v=5:huffman=default",
    PhotoTuneProfile.ARCHIVE to "q:v=8:huffman=optimal",
    PhotoTuneProfile.LOSSLESS to "q:v=2:huffman=optimal",
    PhotoTuneProfile.SCREEN to "q:v=4:huffman=optimal",
    PhotoTuneProfile.ANIME to "q:v=3:huffman=optimal",
    PhotoTuneProfile.PHOTO to "q:v=2:huffman=optimal",
)

data class RgbColor(
    val r: Int = 255,
    val g: Int = 255,
    val b: Int = 255,
) {
    fun validate(): Result<Unit> =
        if (r in 0..255 && g in 0..255 && b in 0..255) Result.success(Unit)
        else photoErr("Nilai RGB ($r, $g, $b) di luar batas 0..255.")

    fun toHexString(): String =
        String.format(Locale.ROOT, "#%02X%02X%02X", r.coerceIn(0, 255), g.coerceIn(0, 255), b.coerceIn(0, 255))

    fun toFfmpegColor(): String =
        String.format(Locale.ROOT, "0x%02X%02X%02X", r.coerceIn(0, 255), g.coerceIn(0, 255), b.coerceIn(0, 255))
}

enum class PhotoScaleAlgo(val ffmpegStr: String) {
    LANCZOS("lanczos"),
    BICUBIC("bicubic"),
    BILINEAR("bilinear"),
    NEIGHBOR("neighbor"),
    AREA("area"),
    SPLINE("spline"),
}

enum class PhotoChroma(val paramStr: String) {
    YUV420("420"),
    YUV422("422"),
    YUV444("444"),
}

enum class AvifAqMode(val paramStr: String) {
    NONE("0"),
    VARIANCE("1"),
    COMPLEXITY("2"),
    CYCLIC_REFRESH("3"),
}

enum class AvifDeltaQMode(val paramStr: String) {
    OFF("0"),
    OBJECTIVE("1"),
    PERCEPTUAL("2"),
    HDR("3"),
}

enum class AvifTune(val paramStr: String) {
    SSIM("ssim"),
    PSNR("psnr"),
}

enum class AvifTuneContent(val paramStr: String) {
    DEFAULT("default"),
    SCREEN("screen"),
    FILM("film"),
}

enum class HeicAqMode(val paramStr: String) {
    DISABLED("0"),
    VARIANCE("1"),
    AUTO_VARIANCE("2"),
    AUTO_VARIANCE_DARK_BIAS("3"),
    AUTO_VARIANCE_EDGE("4"),
}

enum class HeicRdoqLevel(val paramStr: String) {
    LEVEL_0("0"),
    LEVEL_1("1"),
    LEVEL_2("2"),
}

enum class JpgMbd(val ffmpegStr: String) {
    SIMPLE("simple"),
    BITS("bits"),
    RD("rd"),
}

enum class PngPred(val ffmpegStr: String) {
    NONE("none"),
    SUB("sub"),
    UP("up"),
    AVG("avg"),
    PAETH("paeth"),
    MIXED("mixed"),
}

enum class PngDither(val ffmpegStr: String) {
    SIERRA2_4A("sierra2_4a"),
    FLOYD_STEINBERG("floyd_steinberg"),
    BAYER("bayer"),
    NONE("none"),
}

data class PhotoCommonAdvanced(
    val scaleAlgo: PhotoScaleAlgo? = null,
    val bitDepth: Int? = null,       // null | 8 | 10 (AVIF & HEIC)
    val chroma: PhotoChroma? = null, // null | 420 | 422 | 444
    val manualLossless: Boolean? = null,
    val keepAlpha: Boolean? = null,
    val stripMetadata: Boolean? = null,
    val bgColor: String? = null,
    val bgRgb: RgbColor? = null,
) {
    fun validate(): Result<Unit> {
        bitDepth?.let { d ->
            if (d != 8 && d != 10) return photoErr("bit_depth '$d' tidak valid (gunakan 8 atau 10).")
        }
        val rgb = bgRgb
        if (rgb != null) {
            rgb.validate().getOrElse { return Result.failure(it) }
        } else {
            val raw = bgColor?.trim()?.takeIf { it.isNotEmpty() }
            if (raw != null) parseBgColorToRgb(raw).getOrElse { return Result.failure(it) }
        }
        return Result.success(Unit)
    }

    fun effectiveBgHex(): Result<String?> {
        bgRgb?.let { rgb ->
            rgb.validate().getOrElse { return Result.failure(it) }
            return Result.success(rgb.toHexString())
        }
        val raw = bgColor?.trim()?.takeIf { it.isNotEmpty() } ?: return Result.success(null)
        return parseBgColorToRgb(raw).map { it.toHexString() }
    }

    fun effectiveBgFfmpeg(fallback: String?): Result<String?> {
        bgRgb?.let { rgb ->
            rgb.validate().getOrElse { return Result.failure(it) }
            return Result.success(rgb.toFfmpegColor())
        }
        val chosen = bgColor?.trim()?.takeIf { it.isNotEmpty() }
            ?: fallback?.trim()?.takeIf { it.isNotEmpty() }
            ?: return Result.success(null)
        return parseBgColorToRgb(chosen).map { it.toFfmpegColor() }
    }
}

data class AvifAdvanced(
    val enableQm: Boolean? = null,
    val enableCdef: Boolean? = null,
    val enableRestoration: Boolean? = null,
    val enablePalette: Boolean? = null,
    val enableIntrabc: Boolean? = null,
    val qmMin: Int? = null,          // 0..15
    val qmMax: Int? = null,          // 0..15
    val sharpness: Int? = null,      // 0..7
    val aqMode: AvifAqMode? = null,
    val deltaqMode: AvifDeltaQMode? = null,
    val tune: AvifTune? = null,
    val tuneContent: AvifTuneContent? = null,
) {
    fun validate(): Result<Unit> {
        qmMin?.let { if (it !in 0..15) return photoErr("AVIF qm_min '$it' di luar batas 0..15.") }
        qmMax?.let { if (it !in 0..15) return photoErr("AVIF qm_max '$it' di luar batas 0..15.") }
        if (qmMin != null && qmMax != null && qmMin > qmMax) {
            return photoErr("AVIF qm_min ($qmMin) tidak boleh lebih besar dari qm_max ($qmMax).")
        }
        sharpness?.let { if (it !in 0..7) return photoErr("AVIF sharpness '$it' di luar batas 0..7.") }
        return Result.success(Unit)
    }
}

data class HeicAdvanced(
    val sao: Boolean? = null,
    val strongIntraSmoothing: Boolean? = null,
    val rect: Boolean? = null,
    val amp: Boolean? = null,
    val fastIntra: Boolean? = null,
    val tskip: Boolean? = null,
    val tskipFast: Boolean? = null,
    val aqStrength: Float? = null,   // 0.0..3.0
    val psyRd: Float? = null,        // 0.0..5.0
    val psyRdoq: Float? = null,      // 0.0..50.0
    val deblockAlpha: Int? = null,   // -6..6
    val deblockBeta: Int? = null,    // -6..6
    val aqMode: HeicAqMode? = null,
    val rdoqLevel: HeicRdoqLevel? = null,
    val tuIntraDepth: Int? = null,   // 1..4
) {
    fun validate(): Result<Unit> {
        aqStrength?.let {
            if (!it.isFinite() || it !in 0f..3f) return photoErr("HEIC aq_strength '$it' di luar batas 0.0..3.0.")
        }
        psyRd?.let {
            if (!it.isFinite() || it !in 0f..5f) return photoErr("HEIC psy_rd '$it' di luar batas 0.0..5.0.")
        }
        psyRdoq?.let {
            if (!it.isFinite() || it !in 0f..50f) return photoErr("HEIC psy_rdoq '$it' di luar batas 0.0..50.0.")
        }
        deblockAlpha?.let { if (it !in -6..6) return photoErr("HEIC deblock_alpha '$it' di luar batas -6..6.") }
        deblockBeta?.let { if (it !in -6..6) return photoErr("HEIC deblock_beta '$it' di luar batas -6..6.") }
        tuIntraDepth?.let { if (it !in 1..4) return photoErr("HEIC tu_intra_depth '$it' di luar batas 1..4.") }
        if (rect == false && amp == true) return photoErr("HEIC amp=true membutuhkan rect=true.")
        return Result.success(Unit)
    }
}

data class JpgAdvanced(
    val qmin: Int? = null,           // 2..31
    val qmax: Int? = null,           // 2..31
    val huffmanOptimal: Boolean? = null,
    val mbd: JpgMbd? = null,
) {
    fun validate(): Result<Unit> {
        qmin?.let { if (it !in 2..31) return photoErr("JPG qmin '$it' di luar batas 2..31.") }
        qmax?.let { if (it !in 2..31) return photoErr("JPG qmax '$it' di luar batas 2..31.") }
        if (qmin != null && qmax != null && qmin > qmax) {
            return photoErr("JPG qmin ($qmin) tidak boleh lebih besar dari qmax ($qmax).")
        }
        return Result.success(Unit)
    }

    internal fun applyToMjpegArgs(args: MutableList<String>): Result<Unit> {
        validate().getOrElse { return Result.failure(it) }
        qmin?.let { setOrPushFlag(args, "-qmin", it.toString()) }
        qmax?.let { setOrPushFlag(args, "-qmax", it.toString()) }
        val lo = getFlagValue(args, "-qmin")?.toIntOrNull()
        val hi = getFlagValue(args, "-qmax")?.toIntOrNull()
        if (lo != null && hi != null && lo > hi) {
            return photoErr("JPG qmin ($lo) tidak boleh lebih besar dari qmax ($hi).")
        }
        huffmanOptimal?.let { setOrPushFlag(args, "-huffman", if (it) "optimal" else "default") }
        mbd?.let { setOrPushFlag(args, "-mbd", it.ffmpegStr) }
        return Result.success(Unit)
    }
}

data class PngAdvanced(
    val usePalette: Boolean? = null,
    val reserveTransparent: Boolean? = null,
    val dpi: Int? = null,              // 0 = ikut asli, 1..2400 = set -dpi
    val paletteMaxColors: Int? = null, // 2..256
    val pred: PngPred? = null,
    val paletteDither: PngDither? = null,
) {
    fun validate(): Result<Unit> {
        paletteMaxColors?.let {
            if (it !in 2..256) return photoErr("PNG palette_max_colors '$it' di luar batas 2..256.")
        }
        dpi?.let {
            if (it !in 0..2400) return photoErr("PNG dpi '$it' di luar batas 0..2400.")
        }
        return Result.success(Unit)
    }

    fun isPaletteEffective(presetPaletteActive: Boolean, manualLossless: Boolean): Boolean =
        if (manualLossless) false else usePalette ?: presetPaletteActive

    fun buildPaletteFilter(
        presetPaletteActive: Boolean,
        manualLossless: Boolean,
        flattenAlpha: Boolean,
    ): Result<String?> {
        validate().getOrElse { return Result.failure(it) }
        if (!isPaletteEffective(presetPaletteActive, manualLossless)) return Result.success(null)

        val maxColors = paletteMaxColors ?: 256
        val reserveFlag = if (flattenAlpha) "0" else if (reserveTransparent ?: true) "1" else "0"
        val dither = (paletteDither ?: PngDither.SIERRA2_4A).ffmpegStr
        return Result.success(
            "split[s0][s1];" +
                "[s0]palettegen=max_colors=$maxColors:reserve_transparent=$reserveFlag:stats_mode=full[p];" +
                "[s1][p]paletteuse=dither=$dither",
        )
    }

    internal fun applyToPngArgs(args: MutableList<String>): Result<Unit> {
        validate().getOrElse { return Result.failure(it) }
        pred?.let { setOrPushFlag(args, "-pred", it.ffmpegStr) }
        dpi?.let {
            if (it == 0) removeFlag(args, "-dpi") else setOrPushFlag(args, "-dpi", it.toString())
        }
        return Result.success(Unit)
    }
}

data class PhotoAdvancedConfig(
    val common: PhotoCommonAdvanced = PhotoCommonAdvanced(),
    val avif: AvifAdvanced = AvifAdvanced(),
    val heic: HeicAdvanced = HeicAdvanced(),
    val jpg: JpgAdvanced = JpgAdvanced(),
    val png: PngAdvanced = PngAdvanced(),
) {
    fun validate(): Result<Unit> {
        common.validate().getOrElse { return Result.failure(it) }
        avif.validate().getOrElse { return Result.failure(it) }
        heic.validate().getOrElse { return Result.failure(it) }
        jpg.validate().getOrElse { return Result.failure(it) }
        png.validate().getOrElse { return Result.failure(it) }
        return Result.success(Unit)
    }

    // HEIC selalu true karena bitstream raw -f hevc bebas EXIF
    fun effectiveStripMetadata(codec: ImageCodec, fallback: Boolean): Boolean =
        if (codec == ImageCodec.HEIC) true else common.stripMetadata ?: fallback

    fun effectiveLossless(fallback: Boolean): Boolean = common.manualLossless ?: fallback
    fun effectiveKeepAlpha(fallback: Boolean): Boolean = common.keepAlpha ?: fallback
    fun effectiveScaleAlgo(fallback: String?): String? = common.scaleAlgo?.ffmpegStr ?: fallback
    fun effectiveBitDepth(fallback: Int?): Int? = common.bitDepth ?: fallback
    fun effectiveChroma(fallback: String?): String? = common.chroma?.paramStr ?: fallback
}

fun parseBgColorToRgb(raw: String): Result<RgbColor> {
    val cleaned = raw.trim()
    if (cleaned.isEmpty()) return photoErr("bg_color tidak boleh kosong.")

    val named = when (cleaned.lowercase(Locale.ROOT)) {
        "white" -> RgbColor(255, 255, 255)
        "black" -> RgbColor(0, 0, 0)
        "gray", "grey" -> RgbColor(128, 128, 128)
        "red" -> RgbColor(255, 0, 0)
        "green" -> RgbColor(0, 255, 0)
        "blue" -> RgbColor(0, 0, 255)
        else -> null
    }
    if (named != null) return Result.success(named)

    val hex = cleaned
        .removePrefix("#")
        .removePrefix("0x")
        .removePrefix("0X")

    if (hex.length == 6 && hex.all { it.isAsciiHexDigit() }) {
        val r = hex.substring(0, 2).toInt(16)
        val g = hex.substring(2, 4).toInt(16)
        val b = hex.substring(4, 6).toInt(16)
        return Result.success(RgbColor(r, g, b))
    }

    if (hex.length == 3 && hex.all { it.isAsciiHexDigit() }) {
        fun expand(ch: Char): Int {
            val v = ch.digitToInt(16)
            return (v shl 4) or v
        }
        return Result.success(RgbColor(expand(hex[0]), expand(hex[1]), expand(hex[2])))
    }

    return photoErr("bg_color '$cleaned' tidak valid (gunakan format hex #RRGGBB, misalnya #FFFFFF).")
}

private fun Char.isAsciiHexDigit(): Boolean =
    this in '0'..'9' || this in 'a'..'f' || this in 'A'..'F'

private fun <T> photoErr(msg: String): Result<T> = Result.failure(IllegalArgumentException(msg))

private fun Float.fmt2(): String = String.format(Locale.ROOT, "%.2f", this)

private fun parseDeblockPair(raw: String?): Pair<Int, Int> {
    val parts = raw?.split(',', limit = 2) ?: return 0 to 0
    val a = parts.getOrNull(0)?.trim()?.toIntOrNull() ?: 0
    val b = parts.getOrNull(1)?.trim()?.toIntOrNull() ?: a
    return a to b
}

private class PhotoParamMap {
    private val map = LinkedHashMap<String, String>()

    fun valueOf(key: String): String? = map[key.lowercase(Locale.ROOT)]

    fun set(key: String, value: String) {
        val norm = key.trim().trimStart('-').lowercase(Locale.ROOT)
        if (norm.isNotEmpty()) map[norm] = value
    }

    fun setHeicAware(key: String, value: String) {
        val norm = key.trim().trimStart('-').lowercase(Locale.ROOT)
        if (norm.isEmpty()) return
        when (norm) {
            "sao", "no-sao" -> setAliases(norm, value, "sao", "no-sao")
            "strong-intra-smoothing", "no-strong-intra-smoothing" ->
                setAliases(norm, value, "strong-intra-smoothing", "no-strong-intra-smoothing")
            else -> map[norm] = value
        }
    }

    fun setAliases(key: String, value: String, vararg aliases: String) {
        aliases.forEach { map.remove(it.lowercase(Locale.ROOT)) }
        map.remove(key.lowercase(Locale.ROOT))
        map[key.lowercase(Locale.ROOT)] = value
    }

    fun remove(key: String) {
        map.remove(key.trim().trimStart('-').lowercase(Locale.ROOT))
    }

fun load(
    raw: String?,
    allowedKeys: Set<String>? = null,
    heicAware: Boolean = false,
    jpgQvAware: Boolean = false,
) {
    if (raw.isNullOrBlank()) return
    val rawTokens = raw
        .filterNot { it == '\\' || it == '\n' || it == '\r' || it == '\t' }
        .split(':')

    var idx = 0
    while (idx < rawTokens.size) {
        val cur = rawTokens[idx]
        val next = rawTokens.getOrNull(idx + 1)
        val token = if (
            jpgQvAware &&
            cur.trim().trimStart('-').equals("q", ignoreCase = true) &&
            next != null &&
            next.trimStart().let { it.startsWith("v", ignoreCase = true) && it.substring(1).trimStart().startsWith('=') }
        ) {
            idx += 2
            "$cur:$next"
        } else {
            idx += 1
            cur
        }

        val eq = token.indexOf('=')
        if (eq < 0) continue
        val key = token.substring(0, eq).trim().trimStart('-').lowercase(Locale.ROOT)
        val value = token.substring(eq + 1).trim()
        if (key.isEmpty() || value.isEmpty()) continue
        if (allowedKeys != null && key !in allowedKeys) continue
        if (heicAware) setHeicAware(key, value) else map[key] = value
    }
}

fun loadPreset(
    enabled: Boolean,
    profile: PhotoTuneProfile,
    customParams: String?,
    table: Map<PhotoTuneProfile, String>,
    allowedKeys: Set<String>? = null,
    heicAware: Boolean = false,
    jpgQvAware: Boolean = false,
) {
    if (!enabled) return
    val raw = if (profile == PhotoTuneProfile.CUSTOM) customParams else table[profile]
    load(raw, allowedKeys, heicAware, jpgQvAware)
}

    fun joinColon(): String? =
        map.takeIf { it.isNotEmpty() }?.entries?.joinToString(":") { (k, v) -> "$k=$v" }

    fun toFfmpegFlags(): MutableList<String> = MutableList(map.size * 2) { "" }.apply {
        var idx = 0
        map.forEach { (k, v) ->
            this[idx++] = "-$k"
            this[idx++] = v
        }
    }
}

private fun AvifAdvanced.applyToAomParams(map: PhotoParamMap, lossless: Boolean): Result<Unit> {
    validate().getOrElse { return Result.failure(it) }
    if (!lossless) {
        enableQm?.let { map.set("enable-qm", if (it) "1" else "0") }
        qmMin?.let { map.set("qm-min", it.toString()) }
        qmMax?.let { map.set("qm-max", it.toString()) }
        val lo = map.valueOf("qm-min")?.toIntOrNull()
        val hi = map.valueOf("qm-max")?.toIntOrNull()
        if (lo != null && hi != null && lo > hi) {
            return photoErr("AVIF qm-min ($lo) tidak boleh lebih besar dari qm-max ($hi).")
        }
    }
    enableCdef?.let { map.set("enable-cdef", if (it) "1" else "0") }
    enableRestoration?.let { map.set("enable-restoration", if (it) "1" else "0") }
    enablePalette?.let { map.set("enable-palette", if (it) "1" else "0") }
    enableIntrabc?.let { map.set("enable-intrabc", if (it) "1" else "0") }
    sharpness?.let { map.set("sharpness", it.toString()) }
    aqMode?.let { map.set("aq-mode", it.paramStr) }
    deltaqMode?.let { map.set("deltaq-mode", it.paramStr) }
    tune?.let { map.set("tune", it.paramStr) }
    tuneContent?.let { map.set("tune-content", it.paramStr) }
    return Result.success(Unit)
}

private fun HeicAdvanced.applyToX265Params(map: PhotoParamMap, lossless: Boolean): Result<Unit> {
    validate().getOrElse { return Result.failure(it) }
    sao?.let { map.setHeicAware(if (it) "sao" else "no-sao", "1") }
    strongIntraSmoothing?.let {
        map.setHeicAware(if (it) "strong-intra-smoothing" else "no-strong-intra-smoothing", "1")
    }
    rect?.let { map.set("rect", if (it) "1" else "0") }
    amp?.let {
        if (it && map.valueOf("rect") == "0" && rect == null) map.set("rect", "1")
        map.set("amp", if (it) "1" else "0")
    }
    fastIntra?.let { map.set("fast-intra", if (it) "1" else "0") }
    tskip?.let { map.set("tskip", if (it) "1" else "0") }
    tskipFast?.let { map.set("tskip-fast", if (it) "1" else "0") }
    if (!lossless) {
        aqMode?.let { map.set("aq-mode", it.paramStr) }
        aqStrength?.let { map.set("aq-strength", it.fmt2()) }
        psyRd?.let { map.set("psy-rd", it.fmt2()) }
        psyRdoq?.let { map.set("psy-rdoq", it.fmt2()) }
        rdoqLevel?.let { map.set("rdoq-level", it.paramStr) }
    }
    if (deblockAlpha != null || deblockBeta != null) {
        val (curA, curB) = parseDeblockPair(map.valueOf("deblock"))
        val a = (deblockAlpha ?: curA).coerceIn(-6, 6)
        val b = (deblockBeta ?: curB).coerceIn(-6, 6)
        map.set("deblock", "$a,$b")
    }
    tuIntraDepth?.let { map.set("tu-intra-depth", it.toString()) }
    return Result.success(Unit)
}

internal fun getFlagValue(args: List<String>, flag: String): String? {
    var i = 0
    while (i + 1 < args.size) {
        if (args[i] == flag) return args[i + 1]
        i += 2
    }
    return null
}

internal fun setOrPushFlag(args: MutableList<String>, flag: String, value: String) {
    var i = 0
    while (i + 1 < args.size) {
        if (args[i] == flag) {
            args[i + 1] = value
            return
        }
        i += 2
    }
    args.add(flag)
    args.add(value)
}

private fun removeFlag(args: MutableList<String>, flag: String) {
    var i = 0
    while (i + 1 < args.size) {
        if (args[i] == flag) {
            args.removeAt(i + 1)
            args.removeAt(i)
        } else {
            i += 2
        }
    }
}

fun isWebpLosslessActive(paramsEnabled: Boolean, profile: PhotoTuneProfile, manualLossless: Boolean): Boolean =
    manualLossless || (paramsEnabled && (profile == PhotoTuneProfile.LOSSLESS || profile == PhotoTuneProfile.SCREEN))

fun isPngPaletteActive(paramsEnabled: Boolean, profile: PhotoTuneProfile, manualLossless: Boolean): Boolean =
    paramsEnabled && profile == PhotoTuneProfile.ARCHIVE && !manualLossless

fun isAvifLosslessActive(paramsEnabled: Boolean, profile: PhotoTuneProfile, manualLossless: Boolean): Boolean =
    manualLossless || (paramsEnabled && profile == PhotoTuneProfile.LOSSLESS)

fun isHeicLosslessActive(paramsEnabled: Boolean, profile: PhotoTuneProfile, manualLossless: Boolean): Boolean =
    manualLossless || (paramsEnabled && profile == PhotoTuneProfile.LOSSLESS)

fun effortToHeicPreset(effort: Int): String = when (effort.coerceIn(0, 8)) {
    0 -> "placebo"
    1 -> "veryslow"
    2 -> "slower"
    3 -> "slow"
    4 -> "medium"
    5 -> "fast"
    6 -> "faster"
    7 -> "veryfast"
    else -> "ultrafast"
}

fun resolveAlphaCrf(colorCrf: Int, lossless: Boolean): Int =
    if (lossless) 0 else (colorCrf - 6).coerceAtLeast(0).coerceAtMost(24)

fun buildAvifAlphaAomParams(lossless: Boolean): String =
    if (lossless) "lossless=1:enable-qm=0:aq-mode=0:enable-cdef=0:enable-restoration=0"
    else "enable-qm=1:qm-min=0:sharpness=0:aq-mode=0:enable-cdef=0:enable-restoration=0"

fun buildHeicAlphaX265Params(lossless: Boolean): String {
    val base = if (lossless) "lossless=1:no-sao=1:aq-mode=0:psy-rd=0:psy-rdoq=0"
    else "no-sao=1:aq-mode=0:psy-rd=0:psy-rdoq=0:deblock=0,0"
    return "$base:keyint=1:min-keyint=1:scenecut=0:bframes=0:open-gop=0:repeat-headers=0:aud=0:info=0:log-level=error:range=full"
}

internal fun buildWebpParams(
    paramsEnabled: Boolean,
    profile: PhotoTuneProfile,
    customParams: String?,
    manualLossless: Boolean,
    qualityOverride: Int?,
): MutableList<String> = PhotoParamMap().apply {
    loadPreset(paramsEnabled, profile, customParams, WEBP_PRESETS, ALLOWED_WEBP_KEYS)
    if (isWebpLosslessActive(paramsEnabled, profile, manualLossless)) set("lossless", "1")
    qualityOverride?.let { set("quality", it.coerceIn(0, 100).toString()) }
}.toFfmpegFlags()

internal fun buildPngParams(
    paramsEnabled: Boolean,
    profile: PhotoTuneProfile,
    customParams: String?,
    compressionOverride: Int?,
    advanced: PngAdvanced?,
): Result<MutableList<String>> {
    val args = PhotoParamMap().apply {
        loadPreset(paramsEnabled, profile, customParams, PNG_PRESETS, ALLOWED_PNG_KEYS)
        compressionOverride?.let { set("compression_level", it.coerceIn(0, 9).toString()) }
    }.toFfmpegFlags()
    advanced?.applyToPngArgs(args)?.getOrElse { return Result.failure(it) }
    return Result.success(args)
}

internal fun buildPngPaletteFilter(
    paramsEnabled: Boolean,
    profile: PhotoTuneProfile,
    manualLossless: Boolean,
    flattenAlpha: Boolean,
    advanced: PngAdvanced?,
): Result<String?> {
    val presetActive = isPngPaletteActive(paramsEnabled, profile, manualLossless)
    return if (advanced != null) {
        advanced.buildPaletteFilter(presetActive, manualLossless, flattenAlpha)
    } else if (presetActive) {
        Result.success(PNG8_PALETTE_FILTER)
    } else {
        Result.success(null)
    }
}

internal fun buildAvifAomParams(
    paramsEnabled: Boolean,
    profile: PhotoTuneProfile,
    customParams: String?,
    manualLossless: Boolean,
    advanced: AvifAdvanced?,
): Result<String?> {
    val map = PhotoParamMap().apply {
        loadPreset(paramsEnabled, profile, customParams, AVIF_PRESETS)
    }
    val lossless = isAvifLosslessActive(paramsEnabled, profile, manualLossless) ||
        map.valueOf("lossless") == "1"

    advanced?.applyToAomParams(map, lossless)?.getOrElse { return Result.failure(it) }

    if (lossless) {
        map.remove("qm-min")
        map.remove("qm-max")
        AVIF_LOSSLESS_OVERRIDE.forEach { (k, v) -> map.set(k, v) }
    }
    return Result.success(map.joinColon())
}

internal fun buildHeicX265Params(
    paramsEnabled: Boolean,
    profile: PhotoTuneProfile,
    customParams: String?,
    manualLossless: Boolean,
    advanced: HeicAdvanced?,
): Result<String> {
    val map = PhotoParamMap().apply {
        loadPreset(paramsEnabled, profile, customParams, HEIC_PRESETS, heicAware = true)
    }
    val lossless = isHeicLosslessActive(paramsEnabled, profile, manualLossless) ||
        map.valueOf("lossless") == "1"

    advanced?.applyToX265Params(map, lossless)?.getOrElse { return Result.failure(it) }

    if (lossless) {
        HEIC_LOSSLESS_OVERRIDE.forEach { (k, v) -> map.setHeicAware(k, v) }
    }
    HEIC_STILL_MANDATORY.forEach { (k, v) -> map.setHeicAware(k, v) }
    return Result.success(map.joinColon().orEmpty())
}

internal fun buildJpgParams(
    paramsEnabled: Boolean,
    profile: PhotoTuneProfile,
    customParams: String?,
    qscaleOverride: Int?,
    advanced: JpgAdvanced?,
): Result<MutableList<String>> {
    val args = PhotoParamMap().apply {
        loadPreset(
            paramsEnabled, profile, customParams, JPG_PRESETS,
            allowedKeys = ALLOWED_JPG_KEYS,
            jpgQvAware = true,
        )
    }.toFfmpegFlags()
    qscaleOverride?.let { setOrPushFlag(args, "-q:v", it.coerceIn(2, 31).toString()) }
    advanced?.applyToMjpegArgs(args)?.getOrElse { return Result.failure(it) }
    return Result.success(args)
}
