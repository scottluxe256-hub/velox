package com.scott.aeroshi.presets

import java.util.Locale

val BG_COLOR_PRESETS = listOf(
    "Putih" to "#FFFFFF", "Hitam" to "#000000", "Abu-abu" to "#808080",
    "Merah" to "#FF0000", "Hijau" to "#00FF00", "Biru" to "#0000FF",
)

const val PNG8_PALETTE_FILTER =
    "split[s0][s1];[s0]palettegen=max_colors=256:reserve_transparent=1:stats_mode=full[p];[s1][p]paletteuse=dither=sierra2_4a"

private val ALLOWED_WEBP_KEYS = setOf("lossless", "quality", "compression_level", "qscale", "cr_threshold", "cr_size")
private val ALLOWED_PNG_KEYS = setOf("compression_level", "pred", "dpi")
private val ALLOWED_JPG_KEYS = setOf("q:v", "qscale", "huffman", "qmin", "qmax", "lmin", "lmax", "mbd", "pred")

private val AVIF_LOSSLESS_OVERRIDE = listOf("lossless" to "1", "enable-qm" to "0", "aq-mode" to "0", "enable-cdef" to "0", "enable-restoration" to "0")
private val HEIC_LOSSLESS_OVERRIDE = listOf("lossless" to "1", "no-sao" to "1", "aq-mode" to "0", "psy-rd" to "0", "psy-rdoq" to "0")
private val HEIC_STILL_MANDATORY = listOf(
    "keyint" to "1", "min-keyint" to "1", "scenecut" to "0", "bframes" to "0", "open-gop" to "0",
    "repeat-headers" to "0", "aud" to "0", "info" to "0", "log-level" to "error",
    "colorprim" to "bt709", "transfer" to "bt709", "colormatrix" to "bt709", "range" to "full",
)

data class JpgPresetDefaults(val defaultQscale: Int, val defaultHuffman: String, val defaultPixFmt: String, val isLossless: Boolean = false)
data class WebpPresetDefaults(val defaultQuality: Int, val defaultCompressionLevel: Int, val defaultPixFmt: String, val isLossless: Boolean)
data class PngPresetDefaults(val defaultCompressionLevel: Int, val defaultPred: String, val usePalette: Boolean, val isLossless: Boolean)
data class AvifPresetDefaults(val defaultCrf: Int, val defaultCpuUsed: Int, val defaultPixFmt: String, val isLossless: Boolean)
data class HeicPresetDefaults(val defaultCrf: Int, val defaultEffort: Int, val defaultPixFmt: String, val isLossless: Boolean)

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

    fun webpDefaults() = when (this) {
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

    fun pngDefaults() = when (this) {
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

    fun avifDefaults() = when (this) {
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

    fun heicDefaults() = when (this) {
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

    fun jpgDefaults() = when (this) {
        SIGNATURE -> JpgPresetDefaults(3, "optimal", "yuvj420p")
        BALANCED -> JpgPresetDefaults(5, "optimal", "yuvj420p")
        FAST -> JpgPresetDefaults(5, "default", "yuvj420p")
        ARCHIVE -> JpgPresetDefaults(8, "optimal", "yuvj420p")
        LOSSLESS -> JpgPresetDefaults(2, "optimal", "yuvj444p")
        SCREEN -> JpgPresetDefaults(4, "optimal", "yuvj444p")
        ANIME -> JpgPresetDefaults(3, "optimal", "yuvj444p")
        PHOTO -> JpgPresetDefaults(2, "optimal", "yuvj422p")
        NONE, CUSTOM -> JpgPresetDefaults(3, "optimal", "yuvj420p")
    }

    companion object {
        fun from(raw: String?): PhotoTuneProfile =
            raw?.trim()?.lowercase(Locale.ROOT)?.let { k -> entries.firstOrNull { k in it.aliases } } ?: NONE
    }
}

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

private fun presetStr(p: PhotoTuneProfile, codec: String) = when (codec) {
    "webp" -> p.webpDefaults().let { "lossless=${if (it.isLossless) 1 else 0}:quality=${it.defaultQuality}:compression_level=${it.defaultCompressionLevel}" }
    "png" -> p.pngDefaults().let { "compression_level=${it.defaultCompressionLevel}:pred=${it.defaultPred}" }
    "jpg" -> p.jpgDefaults().let { "q:v=${it.defaultQscale}:huffman=${it.defaultHuffman}" }
    else -> null
}

private fun <T> photoErr(msg: String): Result<T> = Result.failure(IllegalArgumentException(msg))
private fun checkRange(label: String, v: Int?, r: IntRange): Result<Unit> =
    if (v == null || v in r) Result.success(Unit) else photoErr("$label '$v' di luar batas ${r.first}..${r.last}.")
private fun checkFloat(label: String, v: Float?, r: ClosedFloatingPointRange<Float>): Result<Unit> =
    if (v == null || (v.isFinite() && v in r)) Result.success(Unit) else photoErr("$label '$v' di luar batas ${r.start}..${r.endInclusive}.")
private fun Float.fmt2() = String.format(Locale.ROOT, "%.2f", this)
private fun parseDeblockPair(raw: String?) = raw?.split(',', limit = 2)?.let {
    val a = it.getOrNull(0)?.trim()?.toIntOrNull() ?: 0; a to (it.getOrNull(1)?.trim()?.toIntOrNull() ?: a)
} ?: (0 to 0)

data class RgbColor(val r: Int = 255, val g: Int = 255, val b: Int = 255) {
    fun validate(): Result<Unit> = if (r in 0..255 && g in 0..255 && b in 0..255) Result.success(Unit) else photoErr("Nilai RGB ($r, $g, $b) di luar batas 0..255.")
    fun toHexString() = String.format(Locale.ROOT, "#%02X%02X%02X", r.coerceIn(0, 255), g.coerceIn(0, 255), b.coerceIn(0, 255))
    fun toFfmpegColor() = String.format(Locale.ROOT, "0x%02X%02X%02X", r.coerceIn(0, 255), g.coerceIn(0, 255), b.coerceIn(0, 255))
}

enum class PhotoScaleAlgo(val ffmpegStr: String) { LANCZOS("lanczos"), BICUBIC("bicubic"), BILINEAR("bilinear"), NEIGHBOR("neighbor"), AREA("area"), SPLINE("spline") }
enum class PhotoChroma(val paramStr: String) { YUV420("420"), YUV422("422"), YUV444("444") }
enum class AvifAqMode(val paramStr: String) { NONE("0"), VARIANCE("1"), COMPLEXITY("2"), CYCLIC_REFRESH("3") }
enum class AvifDeltaQMode(val paramStr: String) { OFF("0"), OBJECTIVE("1"), PERCEPTUAL("2"), HDR("3") }
enum class AvifTune(val paramStr: String) { SSIM("ssim"), PSNR("psnr") }
enum class AvifTuneContent(val paramStr: String) { DEFAULT("default"), SCREEN("screen"), FILM("film") }
enum class HeicAqMode(val paramStr: String) { DISABLED("0"), VARIANCE("1"), AUTO_VARIANCE("2"), AUTO_VARIANCE_DARK_BIAS("3"), AUTO_VARIANCE_EDGE("4") }
enum class HeicRdoqLevel(val paramStr: String) { LEVEL_0("0"), LEVEL_1("1"), LEVEL_2("2") }
enum class JpgMbd(val ffmpegStr: String) { SIMPLE("simple"), BITS("bits"), RD("rd") }
enum class PngPred(val ffmpegStr: String) { NONE("none"), SUB("sub"), UP("up"), AVG("avg"), PAETH("paeth"), MIXED("mixed") }
enum class PngDither(val ffmpegStr: String) { SIERRA2_4A("sierra2_4a"), FLOYD_STEINBERG("floyd_steinberg"), BAYER("bayer"), NONE("none") }

data class PhotoCommonAdvanced(
    val scaleAlgo: PhotoScaleAlgo? = null, val bitDepth: Int? = null, val chroma: PhotoChroma? = null,
    val manualLossless: Boolean? = null, val keepAlpha: Boolean? = null, val stripMetadata: Boolean? = null,
    val bgColor: String? = null, val bgRgb: RgbColor? = null,
) {
    fun validate(): Result<Unit> {
        bitDepth?.let { if (it != 8 && it != 10) return photoErr("bit_depth '$it' tidak valid (gunakan 8 atau 10).") }
        return bgRgb?.validate() ?: bgColor?.trim()?.takeIf { it.isNotEmpty() }?.let { parseBgColorToRgb(it).map {} } ?: Result.success(Unit)
    }
    fun effectiveBgHex(): Result<String?> = bgRgb?.let { it.validate().map { _ -> it.toHexString() } }
        ?: bgColor?.trim()?.takeIf { it.isNotEmpty() }?.let { parseBgColorToRgb(it).map { c -> c.toHexString() } } ?: Result.success(null)
    fun effectiveBgFfmpeg(fallback: String?): Result<String?> = bgRgb?.let { it.validate().map { _ -> it.toFfmpegColor() } }
        ?: (bgColor?.trim()?.takeIf { it.isNotEmpty() } ?: fallback?.trim()?.takeIf { it.isNotEmpty() })
            ?.let { parseBgColorToRgb(it).map { c -> c.toFfmpegColor() } } ?: Result.success(null)
}

data class AvifAdvanced(
    val enableQm: Boolean? = null, val enableCdef: Boolean? = null, val enableRestoration: Boolean? = null,
    val enablePalette: Boolean? = null, val enableIntrabc: Boolean? = null, val qmMin: Int? = null,
    val qmMax: Int? = null, val sharpness: Int? = null, val aqMode: AvifAqMode? = null,
    val deltaqMode: AvifDeltaQMode? = null, val tune: AvifTune? = null, val tuneContent: AvifTuneContent? = null,
) {
    fun validate(): Result<Unit> {
        checkRange("AVIF qm_min", qmMin, 0..15).getOrElse { return Result.failure(it) }
        checkRange("AVIF qm_max", qmMax, 0..15).getOrElse { return Result.failure(it) }
        if (qmMin != null && qmMax != null && qmMin > qmMax) return photoErr("AVIF qm_min ($qmMin) tidak boleh lebih besar dari qm_max ($qmMax).")
        return checkRange("AVIF sharpness", sharpness, 0..7)
    }
}

data class HeicAdvanced(
    val sao: Boolean? = null, val strongIntraSmoothing: Boolean? = null, val rect: Boolean? = null,
    val amp: Boolean? = null, val fastIntra: Boolean? = null, val tskip: Boolean? = null, val tskipFast: Boolean? = null,
    val aqStrength: Float? = null, val psyRd: Float? = null, val psyRdoq: Float? = null,
    val deblockAlpha: Int? = null, val deblockBeta: Int? = null, val aqMode: HeicAqMode? = null,
    val rdoqLevel: HeicRdoqLevel? = null, val tuIntraDepth: Int? = null,
) {
    fun validate(): Result<Unit> {
        checkFloat("HEIC aq_strength", aqStrength, 0f..3f).getOrElse { return Result.failure(it) }
        checkFloat("HEIC psy_rd", psyRd, 0f..5f).getOrElse { return Result.failure(it) }
        checkFloat("HEIC psy_rdoq", psyRdoq, 0f..50f).getOrElse { return Result.failure(it) }
        checkRange("HEIC deblock_alpha", deblockAlpha, -6..6).getOrElse { return Result.failure(it) }
        checkRange("HEIC deblock_beta", deblockBeta, -6..6).getOrElse { return Result.failure(it) }
        checkRange("HEIC tu_intra_depth", tuIntraDepth, 1..4).getOrElse { return Result.failure(it) }
        return if (rect == false && amp == true) photoErr("HEIC amp=true membutuhkan rect=true.") else Result.success(Unit)
    }
}

data class JpgAdvanced(val qmin: Int? = null, val qmax: Int? = null, val huffmanOptimal: Boolean? = null, val mbd: JpgMbd? = null) {
    fun validate(): Result<Unit> {
        checkRange("JPG qmin", qmin, 2..31).getOrElse { return Result.failure(it) }
        checkRange("JPG qmax", qmax, 2..31).getOrElse { return Result.failure(it) }
        return if (qmin != null && qmax != null && qmin > qmax) photoErr("JPG qmin ($qmin) tidak boleh lebih besar dari qmax ($qmax).") else Result.success(Unit)
    }
    internal fun applyToMjpegArgs(args: MutableList<String>): Result<Unit> {
        validate().getOrElse { return Result.failure(it) }
        qmin?.let { setOrPushFlag(args, "-qmin", "$it") }; qmax?.let { setOrPushFlag(args, "-qmax", "$it") }
        val lo = getFlagValue(args, "-qmin")?.toIntOrNull(); val hi = getFlagValue(args, "-qmax")?.toIntOrNull()
        if (lo != null && hi != null && lo > hi) return photoErr("JPG qmin ($lo) tidak boleh lebih besar dari qmax ($hi).")
        huffmanOptimal?.let { setOrPushFlag(args, "-huffman", if (it) "optimal" else "default") }
        mbd?.let { setOrPushFlag(args, "-mbd", it.ffmpegStr) }
        return Result.success(Unit)
    }
}

data class PngAdvanced(
    val usePalette: Boolean? = null, val reserveTransparent: Boolean? = null, val dpi: Int? = null,
    val paletteMaxColors: Int? = null, val pred: PngPred? = null, val paletteDither: PngDither? = null,
) {
    fun validate(): Result<Unit> {
        checkRange("PNG palette_max_colors", paletteMaxColors, 2..256).getOrElse { return Result.failure(it) }
        return checkRange("PNG dpi", dpi, 0..2400)
    }
    fun isPaletteEffective(presetActive: Boolean, manualLossless: Boolean) = if (manualLossless) false else usePalette ?: presetActive
    fun buildPaletteFilter(presetActive: Boolean, manualLossless: Boolean, flattenAlpha: Boolean): Result<String?> {
        validate().getOrElse { return Result.failure(it) }
        if (!isPaletteEffective(presetActive, manualLossless)) return Result.success(null)
        val res = if (flattenAlpha) "0" else if (reserveTransparent ?: true) "1" else "0"
        return Result.success("split[s0][s1];[s0]palettegen=max_colors=${paletteMaxColors ?: 256}:reserve_transparent=$res:stats_mode=full[p];[s1][p]paletteuse=dither=${(paletteDither ?: PngDither.SIERRA2_4A).ffmpegStr}")
    }
    internal fun applyToPngArgs(args: MutableList<String>): Result<Unit> {
        validate().getOrElse { return Result.failure(it) }
        pred?.let { setOrPushFlag(args, "-pred", it.ffmpegStr) }
        dpi?.let { if (it == 0) removeFlag(args, "-dpi") else setOrPushFlag(args, "-dpi", "$it") }
        return Result.success(Unit)
    }
}

data class PhotoAdvancedConfig(
    val common: PhotoCommonAdvanced = PhotoCommonAdvanced(), val avif: AvifAdvanced = AvifAdvanced(),
    val heic: HeicAdvanced = HeicAdvanced(), val jpg: JpgAdvanced = JpgAdvanced(), val png: PngAdvanced = PngAdvanced(),
) {
    fun validate(): Result<Unit> = runCatching {
        common.validate().getOrThrow(); avif.validate().getOrThrow()
        heic.validate().getOrThrow(); jpg.validate().getOrThrow(); png.validate().getOrThrow()
    }
    fun effectiveStripMetadata(codec: ImageCodec, fallback: Boolean) = if (codec == ImageCodec.HEIC) true else common.stripMetadata ?: fallback
    fun effectiveLossless(fallback: Boolean) = common.manualLossless ?: fallback
    fun effectiveKeepAlpha(fallback: Boolean) = common.keepAlpha ?: fallback
    fun effectiveScaleAlgo(fallback: String?) = common.scaleAlgo?.ffmpegStr ?: fallback
    fun effectiveBitDepth(fallback: Int?) = common.bitDepth ?: fallback
    fun effectiveChroma(fallback: String?) = common.chroma?.paramStr ?: fallback
}

fun parseBgColorToRgb(raw: String): Result<RgbColor> {
    val c = raw.trim().ifEmpty { return photoErr("bg_color tidak boleh kosong.") }
    val named = when (c.lowercase(Locale.ROOT)) {
        "white" -> RgbColor(255, 255, 255); "black" -> RgbColor(0, 0, 0); "gray", "grey" -> RgbColor(128, 128, 128)
        "red" -> RgbColor(255, 0, 0); "green" -> RgbColor(0, 255, 0); "blue" -> RgbColor(0, 0, 255); else -> null
    }
    if (named != null) return Result.success(named)
    val hex = c.removePrefix("#").removePrefix("0x").removePrefix("0X")
    val isHex = hex.all { it in '0'..'9' || it in 'a'..'f' || it in 'A'..'F' }
    if (isHex && hex.length == 6) return Result.success(RgbColor(hex.substring(0, 2).toInt(16), hex.substring(2, 4).toInt(16), hex.substring(4, 6).toInt(16)))
    if (isHex && hex.length == 3) {
        fun ex(ch: Char) = ch.digitToInt(16).let { (it shl 4) or it }
        return Result.success(RgbColor(ex(hex[0]), ex(hex[1]), ex(hex[2])))
    }
    return photoErr("bg_color '$c' tidak valid (gunakan format hex #RRGGBB, misalnya #FFFFFF).")
}

private class PhotoParamMap {
    private val map = LinkedHashMap<String, String>()
    fun valueOf(key: String) = map[key.lowercase(Locale.ROOT)]
    fun set(key: String, value: String) { key.trim().trimStart('-').lowercase(Locale.ROOT).takeIf { it.isNotEmpty() }?.let { map[it] = value } }
    fun remove(key: String) { map.remove(key.trim().trimStart('-').lowercase(Locale.ROOT)) }
    fun setHeicAware(key: String, value: String) {
        val k = key.trim().trimStart('-').lowercase(Locale.ROOT)
        when (k) {
            "sao", "no-sao" -> { map.remove("sao"); map.remove("no-sao"); map[k] = value }
            "strong-intra-smoothing", "no-strong-intra-smoothing" -> { map.remove("strong-intra-smoothing"); map.remove("no-strong-intra-smoothing"); map[k] = value }
            else -> if (k.isNotEmpty()) map[k] = value
        }
    }
    fun load(raw: String?, allowed: Set<String>? = null, heicAware: Boolean = false, jpgQvAware: Boolean = false) {
        if (raw.isNullOrBlank()) return
        val tok = raw.filterNot { it == '\\' || it == '\n' || it == '\r' || it == '\t' }.split(':')
        var i = 0
        while (i < tok.size) {
            val cur = tok[i]; val nxt = tok.getOrNull(i + 1)
            val t = if (jpgQvAware && cur.trim().trimStart('-').equals("q", true) && nxt != null &&
                nxt.trimStart().let { it.startsWith("v", true) && it.substring(1).trimStart().startsWith('=') }) { i += 2; "$cur:$nxt" }
            else { i++; cur }
            val eq = t.indexOf('='); if (eq < 0) continue
            val k = t.substring(0, eq).trim().trimStart('-').lowercase(Locale.ROOT); val v = t.substring(eq + 1).trim()
            if (k.isEmpty() || v.isEmpty() || (allowed != null && k !in allowed)) continue
            if (heicAware) setHeicAware(k, v) else map[k] = v
        }
    }
    fun loadPreset(enabled: Boolean, p: PhotoTuneProfile, custom: String?, presetRaw: String?, allowed: Set<String>? = null, heicAware: Boolean = false, jpgQvAware: Boolean = false) {
        if (enabled) load(if (p == PhotoTuneProfile.CUSTOM) custom else presetRaw, allowed, heicAware, jpgQvAware)
    }
    fun joinColon() = map.takeIf { it.isNotEmpty() }?.entries?.joinToString(":") { (k, v) -> "$k=$v" }
    fun toFfmpegFlags() = mutableListOf<String>().apply { map.forEach { (k, v) -> add("-$k"); add(v) } }
}

private fun AvifAdvanced.applyToAomParams(map: PhotoParamMap, lossless: Boolean): Result<Unit> {
    validate().getOrElse { return Result.failure(it) }
    if (!lossless) {
        enableQm?.let { map.set("enable-qm", if (it) "1" else "0") }
        qmMin?.let { map.set("qm-min", "$it") }; qmMax?.let { map.set("qm-max", "$it") }
        val lo = map.valueOf("qm-min")?.toIntOrNull(); val hi = map.valueOf("qm-max")?.toIntOrNull()
        if (lo != null && hi != null && lo > hi) return photoErr("AVIF qm-min ($lo) tidak boleh lebih besar dari qm-max ($hi).")
    }
    enableCdef?.let { map.set("enable-cdef", if (it) "1" else "0") }
    enableRestoration?.let { map.set("enable-restoration", if (it) "1" else "0") }
    enablePalette?.let { map.set("enable-palette", if (it) "1" else "0") }
    enableIntrabc?.let { map.set("enable-intrabc", if (it) "1" else "0") }
    sharpness?.let { map.set("sharpness", "$it") }; aqMode?.let { map.set("aq-mode", it.paramStr) }
    deltaqMode?.let { map.set("deltaq-mode", it.paramStr) }; tune?.let { map.set("tune", it.paramStr) }
    tuneContent?.let { map.set("tune-content", it.paramStr) }
    return Result.success(Unit)
}

private fun HeicAdvanced.applyToX265Params(map: PhotoParamMap, lossless: Boolean): Result<Unit> {
    validate().getOrElse { return Result.failure(it) }
    sao?.let { map.setHeicAware(if (it) "sao" else "no-sao", "1") }
    strongIntraSmoothing?.let { map.setHeicAware(if (it) "strong-intra-smoothing" else "no-strong-intra-smoothing", "1") }
    rect?.let { map.set("rect", if (it) "1" else "0") }
    amp?.let { if (it && map.valueOf("rect") == "0" && rect == null) map.set("rect", "1"); map.set("amp", if (it) "1" else "0") }
    fastIntra?.let { map.set("fast-intra", if (it) "1" else "0") }
    tskip?.let { map.set("tskip", if (it) "1" else "0") }; tskipFast?.let { map.set("tskip-fast", if (it) "1" else "0") }
    if (!lossless) {
        aqMode?.let { map.set("aq-mode", it.paramStr) }; aqStrength?.let { map.set("aq-strength", it.fmt2()) }
        psyRd?.let { map.set("psy-rd", it.fmt2()) }; psyRdoq?.let { map.set("psy-rdoq", it.fmt2()) }
        rdoqLevel?.let { map.set("rdoq-level", it.paramStr) }
    }
    if (deblockAlpha != null || deblockBeta != null) {
        val (a, b) = parseDeblockPair(map.valueOf("deblock"))
        map.set("deblock", "${(deblockAlpha ?: a).coerceIn(-6, 6)},${(deblockBeta ?: b).coerceIn(-6, 6)}")
    }
    tuIntraDepth?.let { map.set("tu-intra-depth", "$it") }
    return Result.success(Unit)
}

internal fun getFlagValue(args: List<String>, flag: String): String? {
    var i = 0; while (i + 1 < args.size) { if (args[i] == flag) return args[i + 1]; i += 2 }; return null
}
internal fun setOrPushFlag(args: MutableList<String>, flag: String, value: String) {
    var i = 0; while (i + 1 < args.size) { if (args[i] == flag) { args[i + 1] = value; return }; i += 2 }
    args.add(flag); args.add(value)
}
private fun removeFlag(args: MutableList<String>, flag: String) {
    var i = 0; while (i + 1 < args.size) { if (args[i] == flag) { args.removeAt(i + 1); args.removeAt(i) } else i += 2 }
}

fun isWebpLosslessActive(en: Boolean, p: PhotoTuneProfile, m: Boolean) = m || (en && (p == PhotoTuneProfile.LOSSLESS || p == PhotoTuneProfile.SCREEN))
fun isPngPaletteActive(en: Boolean, p: PhotoTuneProfile, m: Boolean) = en && p == PhotoTuneProfile.ARCHIVE && !m
fun isAvifLosslessActive(en: Boolean, p: PhotoTuneProfile, m: Boolean) = m || (en && p == PhotoTuneProfile.LOSSLESS)
fun isHeicLosslessActive(en: Boolean, p: PhotoTuneProfile, m: Boolean) = m || (en && p == PhotoTuneProfile.LOSSLESS)

fun effortToHeicPreset(effort: Int) = when (effort.coerceIn(0, 8)) {
    0 -> "placebo"; 1 -> "veryslow"; 2 -> "slower"; 3 -> "slow"
    4 -> "medium"; 5 -> "fast"; 6 -> "faster"; 7 -> "veryfast"; else -> "ultrafast"
}
fun resolveAlphaCrf(colorCrf: Int, lossless: Boolean) = if (lossless) 0 else (colorCrf - 6).coerceIn(0, 24)
fun buildAvifAlphaAomParams(lossless: Boolean) =
    if (lossless) "lossless=1:enable-qm=0:aq-mode=0:enable-cdef=0:enable-restoration=0"
    else "enable-qm=1:qm-min=0:sharpness=0:aq-mode=0:enable-cdef=0:enable-restoration=0"
fun buildHeicAlphaX265Params(lossless: Boolean) =
    (if (lossless) "lossless=1:no-sao=1:aq-mode=0:psy-rd=0:psy-rdoq=0" else "no-sao=1:aq-mode=0:psy-rd=0:psy-rdoq=0:deblock=0,0") +
        ":keyint=1:min-keyint=1:scenecut=0:bframes=0:open-gop=0:repeat-headers=0:aud=0:info=0:log-level=error:range=full"

internal fun buildWebpParams(en: Boolean, p: PhotoTuneProfile, custom: String?, manual: Boolean, q: Int?) = PhotoParamMap().apply {
    loadPreset(en, p, custom, presetStr(p, "webp"), ALLOWED_WEBP_KEYS)
    if (isWebpLosslessActive(en, p, manual)) set("lossless", "1")
    q?.let { set("quality", "${it.coerceIn(0, 100)}") }
}.toFfmpegFlags()

internal fun buildPngParams(en: Boolean, p: PhotoTuneProfile, custom: String?, comp: Int?, adv: PngAdvanced?): Result<MutableList<String>> {
    val args = PhotoParamMap().apply {
        loadPreset(en, p, custom, presetStr(p, "png"), ALLOWED_PNG_KEYS)
        comp?.let { set("compression_level", "${it.coerceIn(0, 9)}") }
    }.toFfmpegFlags()
    adv?.applyToPngArgs(args)?.getOrElse { return Result.failure(it) }
    return Result.success(args)
}

internal fun buildPngPaletteFilter(en: Boolean, p: PhotoTuneProfile, manual: Boolean, flatten: Boolean, adv: PngAdvanced?): Result<String?> {
    val active = isPngPaletteActive(en, p, manual)
    return adv?.buildPaletteFilter(active, manual, flatten) ?: Result.success(if (active) PNG8_PALETTE_FILTER else null)
}

internal fun buildAvifAomParams(en: Boolean, p: PhotoTuneProfile, custom: String?, manual: Boolean, adv: AvifAdvanced?): Result<String?> {
    val map = PhotoParamMap().apply { loadPreset(en, p, custom, AVIF_PRESETS[p]) }
    val ll = isAvifLosslessActive(en, p, manual) || map.valueOf("lossless") == "1"
    adv?.applyToAomParams(map, ll)?.getOrElse { return Result.failure(it) }
    if (ll) { map.remove("qm-min"); map.remove("qm-max"); AVIF_LOSSLESS_OVERRIDE.forEach { (k, v) -> map.set(k, v) } }
    return Result.success(map.joinColon())
}

internal fun buildHeicX265Params(en: Boolean, p: PhotoTuneProfile, custom: String?, manual: Boolean, adv: HeicAdvanced?): Result<String> {
    val map = PhotoParamMap().apply { loadPreset(en, p, custom, HEIC_PRESETS[p], heicAware = true) }
    val ll = isHeicLosslessActive(en, p, manual) || map.valueOf("lossless") == "1"
    adv?.applyToX265Params(map, ll)?.getOrElse { return Result.failure(it) }
    if (ll) HEIC_LOSSLESS_OVERRIDE.forEach { (k, v) -> map.setHeicAware(k, v) }
    HEIC_STILL_MANDATORY.forEach { (k, v) -> map.setHeicAware(k, v) }
    return Result.success(map.joinColon().orEmpty())
}

internal fun buildJpgParams(en: Boolean, p: PhotoTuneProfile, custom: String?, q: Int?, adv: JpgAdvanced?): Result<MutableList<String>> {
    val args = PhotoParamMap().apply { loadPreset(en, p, custom, presetStr(p, "jpg"), ALLOWED_JPG_KEYS, jpgQvAware = true) }.toFfmpegFlags()
    q?.let { setOrPushFlag(args, "-q:v", "${it.coerceIn(2, 31)}") }
    adv?.applyToMjpegArgs(args)?.getOrElse { return Result.failure(it) }
    return Result.success(args)
}
