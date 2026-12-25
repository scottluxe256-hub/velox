package com.scott.aeroshi.presets

import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

enum class ImageCodec(val defaultExt: String) {
    AVIF("avif"),
    WEBP("webp"),
    JPG("jpg"),
    PNG("png"),
    HEIC("heic");

    companion object {
        fun parse(raw: String): Result<ImageCodec> = when (raw.trim().lowercase(Locale.ROOT)) {
            "avif", "libaom", "libaom-av1", "aom" -> Result.success(AVIF)
            "webp", "libwebp" -> Result.success(WEBP)
            "jpg", "jpeg", "mjpeg" -> Result.success(JPG)
            "png" -> Result.success(PNG)
            "heic", "heif", "hevc_still" -> Result.success(HEIC)
            else -> imgErr("image_codec '${raw.trim().lowercase(Locale.ROOT)}' tidak didukung (gunakan avif, webp, jpg, png, atau heic).")
        }
    }
}

fun checkImageContainer(codec: ImageCodec, rawExt: String): Result<Unit> {
    val ext = rawExt.trim().trimStart('.').lowercase(Locale.ROOT)
    val valid = when (codec) {
        ImageCodec.AVIF -> ext == "avif"
        ImageCodec.WEBP -> ext == "webp"
        ImageCodec.JPG -> ext == "jpg" || ext == "jpeg"
        ImageCodec.PNG -> ext == "png"
        ImageCodec.HEIC -> ext == "heic" || ext == "heif"
    }
    return if (valid) Result.success(Unit)
    else imgErr("Ekstensi '.$ext' tidak cocok dengan codec '${codec.defaultExt}'. Gunakan '.${codec.defaultExt}'.")
}

data class ImageOptions(
    val imageCodec: String,
    val quality: Int? = null,            // skala universal UI 0..100
    val effort: Int? = null,             // AVIF 0..8, WebP 0..6, PNG 0..9, HEIC 0..8
    val shortSide: Int? = null,
    val scaleAlgo: String? = null,       // lanczos (default), bicubic, bilinear, neighbor, area, spline
    val bitDepth: Int? = null,           // AVIF & HEIC: 8 | 10
    val chroma: String? = null,          // "420" | "422" | "444"
    val manualLossless: Boolean = false,
    val keepAlpha: Boolean = true,
    val inputHasAlpha: Boolean = false,
    val bgColor: String? = null,
    val paramsEnabled: Boolean = true,
    val tuneProfile: String? = null,
    val customParams: String? = null,
    val stripMetadata: Boolean = false,
    val tempDir: String? = null,         // wajib untuk HEIC
    val advanced: PhotoAdvancedConfig? = null,
)

data class ImagePlan(
    val args: List<String>,
    val outputExt: String,
    val hasExplicitMap: Boolean,
    val hasExplicitOutput: Boolean,
)

private fun <T> imgErr(msg: String): Result<T> = Result.failure(IllegalArgumentException(msg))

private fun qualityToAvifCrf(quality: Int): Int =
    ((100 - quality.coerceIn(0, 100)) * 63.0f / 100.0f).roundToInt()

private fun qualityToJpgQscale(quality: Int): Int =
    ((100 - quality.coerceIn(0, 100)) * 29.0f / 100.0f).roundToInt() + 2

private fun qualityToPngLevel(quality: Int): Int =
    (quality.coerceIn(0, 100) * 9.0f / 100.0f).roundToInt()

private fun qualityToHeicCrf(quality: Int): Int =
    ((100 - quality.coerceIn(0, 100)) * 51.0f / 100.0f).roundToInt()

private fun parseScaleAlgo(raw: String?): Result<String> = when (raw?.trim()?.lowercase(Locale.ROOT)) {
    null, "", "lanczos" -> Result.success("lanczos")
    "bicubic" -> Result.success("bicubic")
    "bilinear" -> Result.success("bilinear")
    "neighbor", "nearest" -> Result.success("neighbor")
    "area" -> Result.success("area")
    "spline" -> Result.success("spline")
    else -> imgErr("scale_algo '${raw.trim().lowercase(Locale.ROOT)}' tidak didukung.")
}

private fun parseChroma(raw: String?): Result<String?> = when (raw?.trim()?.lowercase(Locale.ROOT)) {
    null, "" -> Result.success(null)
    "420", "4:2:0", "yuv420" -> Result.success("420")
    "422", "4:2:2", "yuv422" -> Result.success("422")
    "444", "4:4:4", "yuv444" -> Result.success("444")
    else -> imgErr("chroma '${raw.trim().lowercase(Locale.ROOT)}' tidak didukung (gunakan 420, 422, atau 444).")
}

private fun normalizeBgColor(raw: String?): Result<String> {
    val cleaned = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return Result.success("0xFFFFFF")
    if (cleaned.equals("transparent", ignoreCase = true)) return Result.success("0xFFFFFF")
    return parseBgColorToRgb(cleaned).map { it.toFfmpegColor() }
}

private fun buildScaleFilter(shortSide: Int?, algo: String, evenDims: Boolean): String? {
    val s = shortSide?.takeIf { it > 0 }?.coerceAtLeast(2) ?: return null
    return if (evenDims) {
        val sEven = s and 1.inv()
        "scale='if(lte(iw,ih),trunc(min(iw,$sEven)/2)*2,-2)':'if(lte(iw,ih),-2,trunc(min(ih,$sEven)/2)*2)':flags=$algo"
    } else {
        "scale='if(lte(iw,ih),min(iw,$s),-1)':'if(lte(iw,ih),-1,min(ih,$s))':flags=$algo"
    }
}

private fun buildFlattenPrefix(scale: String?, bgColor: String): String =
    if (scale != null) {
        "[0:v]format=rgba,$scale,split=2[fg][bgsrc];" +
            "[bgsrc]format=rgb24,drawbox=x=0:y=0:w=iw:h=ih:color=$bgColor:t=fill[bg];" +
            "[bg][fg]overlay=0:0:format=auto"
    } else {
        "[0:v]format=rgba,split=2[fg][bgsrc];" +
            "[bgsrc]format=rgb24,drawbox=x=0:y=0:w=iw:h=ih:color=$bgColor:t=fill[bg];" +
            "[bg][fg]overlay=0:0:format=auto"
    }

private fun resolveSubsampledPixFmt(
    codecLabel: String,
    basePixFmt: String,
    chromaOverride: String?,
    bitDepthOverride: Int?,
): Result<String> {
    val baseDepth = if (basePixFmt.endsWith("10le")) 10 else 8
    val depth = when (bitDepthOverride) {
        null -> baseDepth
        8, 10 -> bitDepthOverride
        else -> return imgErr("bit_depth '$bitDepthOverride' tidak didukung untuk $codecLabel (gunakan 8 atau 10).")
    }
    val baseChroma = when {
        basePixFmt.contains("444") -> "444"
        basePixFmt.contains("422") -> "422"
        else -> "420"
    }
    val fmt = when ((chromaOverride ?: baseChroma) to depth) {
        "420" to 8 -> "yuv420p"
        "420" to 10 -> "yuv420p10le"
        "422" to 8 -> "yuv422p"
        "422" to 10 -> "yuv422p10le"
        "444" to 8 -> "yuv444p"
        "444" to 10 -> "yuv444p10le"
        else -> "yuv420p10le"
    }
    return Result.success(fmt)
}

private fun buildAvif(opts: ImageOptions, algo: String): Result<ImagePlan> {
    val profile = PhotoTuneProfile.from(opts.tuneProfile)
    val defaults = profile.avifDefaults()
    val chromaOpt = parseChroma(opts.chroma).getOrElse { return Result.failure(it) }
    val pixFmt = resolveSubsampledPixFmt("AVIF", defaults.defaultPixFmt, chromaOpt, opts.bitDepth)
        .getOrElse { return Result.failure(it) }

    val aomParams = buildAvifAomParams(
        opts.paramsEnabled, profile, opts.customParams, opts.manualLossless, opts.advanced?.avif,
    ).getOrElse { return Result.failure(it) }

    val customHasLossless = aomParams?.split(':')?.any { it == "lossless=1" } == true
    val lossless = isAvifLosslessActive(opts.paramsEnabled, profile, opts.manualLossless) || customHasLossless
    val crf = when {
        lossless -> 0
        opts.quality != null -> qualityToAvifCrf(opts.quality)
        else -> defaults.defaultCrf
    }
    val cpuUsed = opts.effort?.coerceIn(0, 8) ?: defaults.defaultCpuUsed
    val evenDims = pixFmt.startsWith("yuv420") || pixFmt.startsWith("yuv422")
    val scale = buildScaleFilter(opts.shortSide, algo, evenDims)
    val preserveAlpha = opts.keepAlpha && opts.inputHasAlpha
    val flattenAlpha = !opts.keepAlpha && opts.inputHasAlpha

    val args = mutableListOf<String>()
    val hasExplicitMap: Boolean

    if (preserveAlpha) {
        val fc = if (scale != null) {
            "[0:v]format=rgba,$scale,split=2[color][alpha];[alpha]alphaextract,format=gray[a]"
        } else {
            "[0:v]format=rgba,split=2[color][alpha];[alpha]alphaextract,format=gray[a]"
        }
        args += listOf("-filter_complex", fc, "-map", "[color]", "-map", "[a]")
        hasExplicitMap = true

        // Stream warna (v:0)
        args += listOf(
            "-c:v:0", "libaom-av1",
            "-b:v:0", "0",
            "-crf:v:0", crf.toString(),
            "-cpu-used:v:0", cpuUsed.toString(),
            "-still-picture:v:0", "1",
            "-row-mt:v:0", "1",
            "-threads:v:0", "0",
            "-pix_fmt:v:0", pixFmt,
            "-color_range:v:0", "pc",
        )
        aomParams?.let { args += listOf("-aom-params:v:0", it) }
        args += listOf("-frames:v:0", "1")

        // Stream alpha (v:1)
        val alphaCrf = resolveAlphaCrf(crf, lossless)
        val alphaParams = buildAvifAlphaAomParams(lossless)
        args += listOf(
            "-c:v:1", "libaom-av1",
            "-b:v:1", "0",
            "-crf:v:1", alphaCrf.toString(),
            "-cpu-used:v:1", cpuUsed.toString(),
            "-still-picture:v:1", "1",
            "-row-mt:v:1", "1",
            "-threads:v:1", "0",
            "-pix_fmt:v:1", "gray",
            "-color_range:v:1", "pc",
            "-aom-params:v:1", alphaParams,
            "-frames:v:1", "1",
        )
    } else {
        if (flattenAlpha) {
            val bg = normalizeBgColor(opts.bgColor).getOrElse { return Result.failure(it) }
            args += listOf("-filter_complex", "${buildFlattenPrefix(scale, bg)}[out]", "-map", "[out]")
            hasExplicitMap = true
        } else {
            scale?.let { args += listOf("-vf", it) }
            hasExplicitMap = false
        }

        args += listOf(
            "-c:v", "libaom-av1",
            "-b:v", "0",
            "-crf", crf.toString(),
            "-cpu-used", cpuUsed.toString(),
            "-still-picture", "1",
            "-row-mt", "1",
            "-threads", "0",
            "-pix_fmt", pixFmt,
            "-color_range", "pc",
        )
        aomParams?.let { args += listOf("-aom-params", it) }
        args += listOf("-frames:v", "1")
    }

    if (opts.stripMetadata) args += listOf("-map_metadata", "-1")
    return Result.success(ImagePlan(args, "avif", hasExplicitMap, hasExplicitOutput = false))
}

private fun buildWebp(opts: ImageOptions, algo: String): Result<ImagePlan> {
    val profile = PhotoTuneProfile.from(opts.tuneProfile)
    val defaults = profile.webpDefaults()
    val codecArgs = buildWebpParams(
        opts.paramsEnabled, profile, opts.customParams, opts.manualLossless, opts.quality?.coerceIn(0, 100),
    )

    if (getFlagValue(codecArgs, "-lossless") == null) {
        val ll = if (isWebpLosslessActive(opts.paramsEnabled, profile, opts.manualLossless)) "1" else "0"
        setOrPushFlag(codecArgs, "-lossless", ll)
    }
    if (getFlagValue(codecArgs, "-quality") == null) {
        setOrPushFlag(codecArgs, "-quality", defaults.defaultQuality.toString())
    }
    if (opts.effort != null) {
        setOrPushFlag(codecArgs, "-compression_level", opts.effort.coerceIn(0, 6).toString())
    } else if (getFlagValue(codecArgs, "-compression_level") == null) {
        setOrPushFlag(codecArgs, "-compression_level", defaults.defaultCompressionLevel.toString())
    }

    val lossless = getFlagValue(codecArgs, "-lossless") == "1"
    val preserveAlpha = opts.keepAlpha && opts.inputHasAlpha
    val flattenAlpha = !opts.keepAlpha && opts.inputHasAlpha
    val pixFmt = when {
        lossless -> "bgra"
        preserveAlpha -> "yuva420p"
        else -> "yuv420p"
    }
    val scale = buildScaleFilter(opts.shortSide, algo, !lossless)
    val args = mutableListOf<String>()
    val hasExplicitMap: Boolean

    if (flattenAlpha) {
        val bg = normalizeBgColor(opts.bgColor).getOrElse { return Result.failure(it) }
        args += listOf("-filter_complex", "${buildFlattenPrefix(scale, bg)}[out]", "-map", "[out]")
        hasExplicitMap = true
    } else {
        scale?.let { args += listOf("-vf", it) }
        hasExplicitMap = false
    }

    args += listOf("-c:v", "libwebp")
    args += codecArgs
    args += listOf("-pix_fmt", pixFmt, "-frames:v", "1")
    if (opts.stripMetadata) args += listOf("-map_metadata", "-1")

    return Result.success(ImagePlan(args, "webp", hasExplicitMap, hasExplicitOutput = false))
}

private fun buildJpg(opts: ImageOptions, algo: String): Result<ImagePlan> {
    val profile = PhotoTuneProfile.from(opts.tuneProfile)
    val defaults = profile.jpgDefaults()
    val chromaOpt = parseChroma(opts.chroma).getOrElse { return Result.failure(it) }
    val pixFmt = when (chromaOpt) {
        "420" -> "yuvj420p"
        "422" -> "yuvj422p"
        "444" -> "yuvj444p"
        else -> defaults.defaultPixFmt
    }

    val codecArgs = buildJpgParams(
        opts.paramsEnabled, profile, opts.customParams, opts.quality?.let(::qualityToJpgQscale), opts.advanced?.jpg,
    ).getOrElse { return Result.failure(it) }

    if (getFlagValue(codecArgs, "-q:v") == null) {
        setOrPushFlag(codecArgs, "-q:v", defaults.defaultQscale.toString())
    }
    if (getFlagValue(codecArgs, "-huffman") == null) {
        setOrPushFlag(codecArgs, "-huffman", defaults.defaultHuffman)
    }

    val evenDims = pixFmt == "yuvj420p" || pixFmt == "yuvj422p"
    val scale = buildScaleFilter(opts.shortSide, algo, evenDims)
    val args = mutableListOf<String>()
    val hasExplicitMap: Boolean

    if (opts.inputHasAlpha) {
        val bg = normalizeBgColor(opts.bgColor).getOrElse { return Result.failure(it) }
        args += listOf("-filter_complex", "${buildFlattenPrefix(scale, bg)}[out]", "-map", "[out]")
        hasExplicitMap = true
    } else {
        scale?.let { args += listOf("-vf", it) }
        hasExplicitMap = false
    }

    args += listOf("-c:v", "mjpeg")
    args += codecArgs
    args += listOf("-pix_fmt", pixFmt, "-color_range", "pc", "-frames:v", "1")
    if (opts.stripMetadata) args += listOf("-map_metadata", "-1")

    return Result.success(ImagePlan(args, "jpg", hasExplicitMap, hasExplicitOutput = false))
}

private fun buildPng(opts: ImageOptions, algo: String): Result<ImagePlan> {
    val profile = PhotoTuneProfile.from(opts.tuneProfile)
    val defaults = profile.pngDefaults()
    val compressionOverride = opts.effort?.coerceIn(0, 9) ?: opts.quality?.let(::qualityToPngLevel)

    val codecArgs = buildPngParams(
        opts.paramsEnabled, profile, opts.customParams, compressionOverride, opts.advanced?.png,
    ).getOrElse { return Result.failure(it) }

    if (getFlagValue(codecArgs, "-compression_level") == null) {
        setOrPushFlag(codecArgs, "-compression_level", defaults.defaultCompressionLevel.toString())
    }
    if (getFlagValue(codecArgs, "-pred") == null) {
        setOrPushFlag(codecArgs, "-pred", defaults.defaultPred)
    }

    val flattenAlpha = !opts.keepAlpha && opts.inputHasAlpha
    val paletteFilter = buildPngPaletteFilter(
        opts.paramsEnabled, profile, opts.manualLossless, flattenAlpha, opts.advanced?.png,
    ).getOrElse { return Result.failure(it) }
    val scale = buildScaleFilter(opts.shortSide, algo, false)
    val args = mutableListOf<String>()
    val hasExplicitMap: Boolean

    when {
        flattenAlpha && paletteFilter != null -> {
            val bg = normalizeBgColor(opts.bgColor).getOrElse { return Result.failure(it) }
            args += listOf("-filter_complex", "${buildFlattenPrefix(scale, bg)},$paletteFilter[out]", "-map", "[out]")
            hasExplicitMap = true
        }
        flattenAlpha -> {
            val bg = normalizeBgColor(opts.bgColor).getOrElse { return Result.failure(it) }
            args += listOf("-filter_complex", "${buildFlattenPrefix(scale, bg)}[out]", "-map", "[out]")
            hasExplicitMap = true
        }
        paletteFilter != null -> {
            val fc = if (scale != null) "[0:v]$scale,$paletteFilter[out]" else "[0:v]$paletteFilter[out]"
            args += listOf("-filter_complex", fc, "-map", "[out]")
            hasExplicitMap = true
        }
        else -> {
            scale?.let { args += listOf("-vf", it) }
            hasExplicitMap = false
        }
    }

    args += listOf("-c:v", "png")
    args += codecArgs
    if (flattenAlpha && paletteFilter == null) args += listOf("-pix_fmt", "rgb24")
    args += listOf("-frames:v", "1")
    if (opts.stripMetadata) args += listOf("-map_metadata", "-1")

    return Result.success(ImagePlan(args, "png", hasExplicitMap, hasExplicitOutput = false))
}

private fun buildHeic(opts: ImageOptions, algo: String): Result<ImagePlan> {
    val tempDir = opts.tempDir?.trim()?.takeIf { it.isNotEmpty() }
        ?: return imgErr("temp_dir kosong untuk encoding HEIC.")
    val colorTmp = File(tempDir, HeicMuxer.HEIC_COLOR_TEMP_NAME).path
    val alphaTmp = File(tempDir, HeicMuxer.HEIC_ALPHA_TEMP_NAME).path

    val profile = PhotoTuneProfile.from(opts.tuneProfile)
    val defaults = profile.heicDefaults()
    val chromaOpt = parseChroma(opts.chroma).getOrElse { return Result.failure(it) }
    val pixFmt = resolveSubsampledPixFmt("HEIC", defaults.defaultPixFmt, chromaOpt, opts.bitDepth)
        .getOrElse { return Result.failure(it) }

    val x265Params = buildHeicX265Params(
        opts.paramsEnabled, profile, opts.customParams, opts.manualLossless, opts.advanced?.heic,
    ).getOrElse { return Result.failure(it) }

    val lossless = isHeicLosslessActive(opts.paramsEnabled, profile, opts.manualLossless) ||
        x265Params.split(':').any { it == "lossless=1" }
    val crf = when {
        lossless -> 0
        opts.quality != null -> qualityToHeicCrf(opts.quality)
        else -> defaults.defaultCrf
    }
    val preset = effortToHeicPreset(opts.effort ?: defaults.defaultEffort)

    val preserveAlpha = opts.keepAlpha && opts.inputHasAlpha
    val flattenAlpha = !opts.keepAlpha && opts.inputHasAlpha
    val evenDims = pixFmt.startsWith("yuv420") || pixFmt.startsWith("yuv422") || preserveAlpha
    val scale = buildScaleFilter(opts.shortSide, algo, evenDims)
    val args = mutableListOf<String>()
    val hasExplicitMap: Boolean

    if (preserveAlpha) {
        val scPart = if (scale != null) "$scale," else ""
        val fc = "[0:v]format=rgba,${scPart}split=2[color_raw][alpha_raw];" +
            "[color_raw]scale=out_color_matrix=bt709:out_range=pc:flags=$algo,format=$pixFmt[color];" +
            "[alpha_raw]alphaextract,format=gray,scale=in_range=pc:out_range=pc:flags=$algo,format=yuv420p[a]"
        val alphaCrf = resolveAlphaCrf(crf, lossless)
        val alphaParams = buildHeicAlphaX265Params(lossless)

        args += listOf(
            "-filter_complex", fc,
            // Output 1: warna
            "-map", "[color]",
            "-c:v", "libx265",
            "-preset", preset,
            "-crf", crf.toString(),
            "-pix_fmt", pixFmt,
            "-color_range", "pc",
            "-x265-params", x265Params,
            "-frames:v", "1",
            "-an", "-sn", "-dn",
            "-f", "hevc",
            colorTmp,
            // Output 2: alpha (Y-plane full-range di yuv420p)
            "-map", "[a]",
            "-c:v", "libx265",
            "-preset", preset,
            "-crf", alphaCrf.toString(),
            "-pix_fmt", "yuv420p",
            "-color_range", "pc",
            "-x265-params", alphaParams,
            "-frames:v", "1",
            "-an", "-sn", "-dn",
            "-f", "hevc",
            alphaTmp,
        )
        hasExplicitMap = true
    } else {
        if (flattenAlpha) {
            val bg = normalizeBgColor(opts.bgColor).getOrElse { return Result.failure(it) }
            val fc = "${buildFlattenPrefix(scale, bg)},scale=out_color_matrix=bt709:out_range=pc:flags=$algo,format=$pixFmt[out]"
            args += listOf("-filter_complex", fc, "-map", "[out]")
            hasExplicitMap = true
        } else {
            val vf = if (scale != null) {
                val tagged = scale.replace(":flags=$algo", ":out_color_matrix=bt709:out_range=pc:flags=$algo")
                "$tagged,format=$pixFmt"
            } else {
                "scale=out_color_matrix=bt709:out_range=pc:flags=$algo,format=$pixFmt"
            }
            args += listOf("-vf", vf)
            hasExplicitMap = false
        }

        args += listOf(
            "-c:v", "libx265",
            "-preset", preset,
            "-crf", crf.toString(),
            "-pix_fmt", pixFmt,
            "-color_range", "pc",
            "-x265-params", x265Params,
            "-frames:v", "1",
            "-an", "-sn", "-dn",
            "-f", "hevc",
            colorTmp,
        )
    }

    return Result.success(ImagePlan(args, "heic", hasExplicitMap, hasExplicitOutput = true))
}

fun buildImageArgs(opts: ImageOptions): Result<ImagePlan> {
    val codec = ImageCodec.parse(opts.imageCodec).getOrElse { return Result.failure(it) }
    val resolved = opts.advanced?.let { adv ->
        adv.validate().getOrElse { return Result.failure(it) }
        val effBg = adv.common.effectiveBgFfmpeg(opts.bgColor).getOrElse { return Result.failure(it) }
        opts.copy(
            scaleAlgo = adv.effectiveScaleAlgo(opts.scaleAlgo),
            bitDepth = adv.effectiveBitDepth(opts.bitDepth),
            chroma = adv.effectiveChroma(opts.chroma),
            manualLossless = adv.effectiveLossless(opts.manualLossless),
            keepAlpha = adv.effectiveKeepAlpha(opts.keepAlpha),
            bgColor = effBg ?: opts.bgColor,
            stripMetadata = adv.effectiveStripMetadata(codec, opts.stripMetadata),
            advanced = adv,
        )
    } ?: opts

    val algo = parseScaleAlgo(resolved.scaleAlgo).getOrElse { return Result.failure(it) }
    return when (codec) {
        ImageCodec.AVIF -> buildAvif(resolved, algo)
        ImageCodec.WEBP -> buildWebp(resolved, algo)
        ImageCodec.JPG -> buildJpg(resolved, algo)
        ImageCodec.PNG -> buildPng(resolved, algo)
        ImageCodec.HEIC -> buildHeic(resolved, algo)
    }
}
