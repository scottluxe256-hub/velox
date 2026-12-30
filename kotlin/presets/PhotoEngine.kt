package com.scott.aeroshi.presets

import java.io.File
import java.util.Locale
import kotlin.math.roundToInt

enum class ImageCodec(val defaultExt: String) {
    AVIF("avif"), WEBP("webp"), JPG("jpg"), PNG("png"), HEIC("heic");
    companion object {
        fun parse(raw: String): Result<ImageCodec> = when (val k = raw.trim().lowercase(Locale.ROOT)) {
            "avif", "libaom", "libaom-av1", "aom" -> Result.success(AVIF)
            "webp", "libwebp" -> Result.success(WEBP)
            "jpg", "jpeg", "mjpeg" -> Result.success(JPG)
            "png" -> Result.success(PNG)
            "heic", "heif", "hevc_still" -> Result.success(HEIC)
            else -> imgErr("image_codec '$k' tidak didukung (gunakan avif, webp, jpg, png, atau heic).")
        }
    }
}

fun checkImageContainer(codec: ImageCodec, rawExt: String): Result<Unit> {
    val ext = rawExt.trim().trimStart('.').lowercase(Locale.ROOT)
    val ok = when (codec) {
        ImageCodec.AVIF -> ext == "avif"
        ImageCodec.WEBP -> ext == "webp"
        ImageCodec.JPG -> ext == "jpg" || ext == "jpeg"
        ImageCodec.PNG -> ext == "png"
        ImageCodec.HEIC -> ext == "heic" || ext == "heif"
    }
    return if (ok) Result.success(Unit)
    else imgErr("Ekstensi '.$ext' tidak cocok dengan codec '${codec.defaultExt}'. Gunakan '.${codec.defaultExt}'.")
}

data class ImageOptions(
    val imageCodec: String, val quality: Int? = null, val effort: Int? = null,
    val shortSide: Int? = null, val scaleAlgo: String? = null, val bitDepth: Int? = null,
    val chroma: String? = null, val manualLossless: Boolean = false, val keepAlpha: Boolean = true,
    val inputHasAlpha: Boolean = false, val bgColor: String? = null, val paramsEnabled: Boolean = true,
    val tuneProfile: String? = null, val customParams: String? = null, val stripMetadata: Boolean = false,
    val tempDir: String? = null, val advanced: PhotoAdvancedConfig? = null,
)

data class ImagePlan(val args: List<String>, val outputExt: String, val hasExplicitMap: Boolean, val hasExplicitOutput: Boolean)

private fun <T> imgErr(msg: String): Result<T> = Result.failure(IllegalArgumentException(msg))
private fun mapQuality(q: Int, max: Float, offset: Int = 0) = ((100 - q.coerceIn(0, 100)) * max / 100f).roundToInt() + offset
private fun qualityToPngLevel(q: Int) = (q.coerceIn(0, 100) * 9f / 100f).roundToInt()

private fun parseScaleAlgo(raw: String?): Result<String> = when (val k = raw?.trim()?.lowercase(Locale.ROOT)) {
    null, "", "lanczos" -> Result.success("lanczos")
    "bicubic", "bilinear", "area", "spline" -> Result.success(k)
    "neighbor", "nearest" -> Result.success("neighbor")
    else -> imgErr("scale_algo '$k' tidak didukung.")
}

private fun parseChroma(raw: String?): Result<String?> = when (val k = raw?.trim()?.lowercase(Locale.ROOT)) {
    null, "" -> Result.success(null)
    "420", "4:2:0", "yuv420" -> Result.success("420")
    "422", "4:2:2", "yuv422" -> Result.success("422")
    "444", "4:4:4", "yuv444" -> Result.success("444")
    else -> imgErr("chroma '$k' tidak didukung (gunakan 420, 422, atau 444).")
}

private fun normalizeBgColor(raw: String?): Result<String> {
    val c = raw?.trim()?.takeIf { it.isNotEmpty() } ?: return Result.success("0xFFFFFF")
    return if (c.equals("transparent", true)) Result.success("0xFFFFFF") else parseBgColorToRgb(c).map { it.toFfmpegColor() }
}

private fun buildScaleFilter(shortSide: Int?, algo: String, even: Boolean): String? {
    val s = shortSide?.takeIf { it > 0 }?.coerceAtLeast(2) ?: return null
    return if (even) {
        val se = s and 1.inv()
        "scale='if(lte(iw,ih),trunc(min(iw,$se)/2)*2,-2)':'if(lte(iw,ih),-2,trunc(min(ih,$se)/2)*2)':flags=$algo"
    } else "scale='if(lte(iw,ih),min(iw,$s),-1)':'if(lte(iw,ih),-1,min(ih,$s))':flags=$algo"
}

private fun buildFlattenPrefix(scale: String?, bg: String) =
    "[0:v]format=rgba,${scale?.let { "$it," }.orEmpty()}split=2[fg][bgsrc];" +
        "[bgsrc]format=rgb24,drawbox=x=0:y=0:w=iw:h=ih:color=$bg:t=fill[bg];[bg][fg]overlay=0:0:format=auto"

private fun MutableList<String>.applyScaleOrFlatten(flatten: Boolean, scale: String?, bgRaw: String?, suffix: String = ""): Result<Boolean> =
    if (flatten) {
        val bg = normalizeBgColor(bgRaw).getOrElse { return Result.failure(it) }
        addAll(listOf("-filter_complex", "${buildFlattenPrefix(scale, bg)}$suffix[out]", "-map", "[out]"))
        Result.success(true)
    } else {
        scale?.let { addAll(listOf("-vf", it)) }
        Result.success(false)
    }

private fun resolveSubsampledPixFmt(label: String, baseFmt: String, chroma: String?, depthOpt: Int?): Result<String> {
    val depth = depthOpt?.also { if (it != 8 && it != 10) return imgErr("bit_depth '$it' tidak didukung untuk $label (gunakan 8 atau 10).") }
        ?: if (baseFmt.endsWith("10le")) 10 else 8
    val ch = chroma ?: when { baseFmt.contains("444") -> "444"; baseFmt.contains("422") -> "422"; else -> "420" }
    return Result.success("yuv${ch}p${if (depth == 10) "10le" else ""}")
}

private fun MutableList<String>.addAv1Stream(s: String, crf: Int, cpu: Int, pixFmt: String, params: String?) {
    addAll(listOf("-c:v$s", "libaom-av1", "-b:v$s", "0", "-crf$s", "$crf", "-cpu-used$s", "$cpu",
        "-still-picture$s", "1", "-row-mt$s", "1", "-threads$s", "0", "-pix_fmt$s", pixFmt, "-color_range$s", "pc"))
    addAll(listOf("-colorspace$s", "bt709", "-color_primaries$s", "bt709", "-color_trc$s", "bt709"))
    params?.let { addAll(listOf("-aom-params$s", it)) }
    addAll(listOf("-frames:v$s", "1"))
}

private fun MutableList<String>.addHevcStream(map: String?, preset: String, crf: Int, pixFmt: String, params: String, out: String) {
    map?.let { addAll(listOf("-map", it)) }
    addAll(listOf("-c:v", "libx265", "-preset", preset, "-crf", "$crf", "-pix_fmt", pixFmt,
        "-color_range", "pc", "-x265-params", params, "-frames:v", "1", "-an", "-sn", "-dn", "-f", "hevc", out))
}

private fun buildAvif(opts: ImageOptions, algo: String): Result<ImagePlan> {
    val profile = PhotoTuneProfile.from(opts.tuneProfile); val def = profile.avifDefaults()
    val pixFmt = resolveSubsampledPixFmt("AVIF", def.defaultPixFmt, parseChroma(opts.chroma).getOrElse { return Result.failure(it) }, opts.bitDepth)
        .getOrElse { return Result.failure(it) }
    val aom = buildAvifAomParams(opts.paramsEnabled, profile, opts.customParams, opts.manualLossless, opts.advanced?.avif)
        .getOrElse { return Result.failure(it) }
    val lossless = isAvifLosslessActive(opts.paramsEnabled, profile, opts.manualLossless) || aom?.split(':')?.any { it == "lossless=1" } == true
    val crf = if (lossless) 0 else opts.quality?.let { mapQuality(it, 63f) } ?: def.defaultCrf
    val cpu = opts.effort?.coerceIn(0, 8) ?: def.defaultCpuUsed
    val scale = buildScaleFilter(opts.shortSide, algo, pixFmt.startsWith("yuv420") || pixFmt.startsWith("yuv422"))
    val setBt709 = "setparams=colorspace=bt709:color_primaries=bt709:color_trc=bt709:range=pc"
    val args = mutableListOf<String>()
    val explicitMap = if (opts.keepAlpha && opts.inputHasAlpha) {
        val sc = scale?.let { "$it," }.orEmpty()
        args.addAll(
            listOf(
                "-filter_complex",
                "[0:v]format=rgba,${sc}split=2[color_raw][alpha_raw];" +
                    "[color_raw]$setBt709,format=$pixFmt[color];" +
                    "[alpha_raw]alphaextract,$setBt709,format=gray[a]",
                "-map", "[color]",
                "-map", "[a]",
            )
        )
        args.addAv1Stream(":0", crf, cpu, pixFmt, aom)
        args.addAv1Stream(":1", resolveAlphaCrf(crf, lossless), cpu, "gray", buildAvifAlphaAomParams(lossless))
        true
    } else {
        val em = args.applyScaleOrFlatten(
            !opts.keepAlpha && opts.inputHasAlpha,
            scale,
            opts.bgColor,
            ",$setBt709",
        ).getOrElse { return Result.failure(it) }
        args.addAv1Stream("", crf, cpu, pixFmt, aom)
        em
    }
    if (opts.stripMetadata) args.addAll(listOf("-map_metadata", "-1"))
    return Result.success(ImagePlan(args, "avif", explicitMap, false))
}

private fun buildWebp(opts: ImageOptions, algo: String): Result<ImagePlan> {
    val profile = PhotoTuneProfile.from(opts.tuneProfile); val def = profile.webpDefaults()
    val codecArgs = buildWebpParams(opts.paramsEnabled, profile, opts.customParams, opts.manualLossless, opts.quality?.coerceIn(0, 100))
    if (getFlagValue(codecArgs, "-lossless") == null)
        setOrPushFlag(codecArgs, "-lossless", if (isWebpLosslessActive(opts.paramsEnabled, profile, opts.manualLossless)) "1" else "0")
    if (getFlagValue(codecArgs, "-quality") == null) setOrPushFlag(codecArgs, "-quality", "${def.defaultQuality}")
    opts.effort?.let { setOrPushFlag(codecArgs, "-compression_level", "${it.coerceIn(0, 6)}") }
        ?: if (getFlagValue(codecArgs, "-compression_level") == null) setOrPushFlag(codecArgs, "-compression_level", "${def.defaultCompressionLevel}") else Unit

    val lossless = getFlagValue(codecArgs, "-lossless") == "1"
    val pixFmt = when { lossless -> "bgra"; opts.keepAlpha && opts.inputHasAlpha -> "yuva420p"; else -> "yuv420p" }
    val args = mutableListOf<String>()
    val explicitMap = args.applyScaleOrFlatten(!opts.keepAlpha && opts.inputHasAlpha, buildScaleFilter(opts.shortSide, algo, !lossless), opts.bgColor)
        .getOrElse { return Result.failure(it) }
    args.addAll(listOf("-c:v", "libwebp")); args.addAll(codecArgs); args.addAll(listOf("-pix_fmt", pixFmt, "-frames:v", "1"))
    if (opts.stripMetadata) args.addAll(listOf("-map_metadata", "-1"))
    return Result.success(ImagePlan(args, "webp", explicitMap, false))
}

private fun buildJpg(opts: ImageOptions, algo: String): Result<ImagePlan> {
    val profile = PhotoTuneProfile.from(opts.tuneProfile); val def = profile.jpgDefaults()
    val pixFmt = when (parseChroma(opts.chroma).getOrElse { return Result.failure(it) }) {
        "420" -> "yuvj420p"; "422" -> "yuvj422p"; "444" -> "yuvj444p"; else -> def.defaultPixFmt
    }
    val codecArgs = buildJpgParams(opts.paramsEnabled, profile, opts.customParams, opts.quality?.let { mapQuality(it, 29f, 2) }, opts.advanced?.jpg)
        .getOrElse { return Result.failure(it) }
    if (getFlagValue(codecArgs, "-q:v") == null) setOrPushFlag(codecArgs, "-q:v", "${def.defaultQscale}")
    if (getFlagValue(codecArgs, "-huffman") == null) setOrPushFlag(codecArgs, "-huffman", def.defaultHuffman)

    val args = mutableListOf<String>()
    val explicitMap = args.applyScaleOrFlatten(opts.inputHasAlpha, buildScaleFilter(opts.shortSide, algo, pixFmt != "yuvj444p"), opts.bgColor)
        .getOrElse { return Result.failure(it) }
    args.addAll(listOf("-c:v", "mjpeg")); args.addAll(codecArgs); args.addAll(listOf("-pix_fmt", pixFmt, "-color_range", "pc", "-frames:v", "1"))
    if (opts.stripMetadata) args.addAll(listOf("-map_metadata", "-1"))
    return Result.success(ImagePlan(args, "jpg", explicitMap, false))
}

private fun buildPng(opts: ImageOptions, algo: String): Result<ImagePlan> {
    val profile = PhotoTuneProfile.from(opts.tuneProfile); val def = profile.pngDefaults()
    val comp = opts.effort?.coerceIn(0, 9) ?: opts.quality?.let(::qualityToPngLevel)
    val codecArgs = buildPngParams(opts.paramsEnabled, profile, opts.customParams, comp, opts.advanced?.png)
        .getOrElse { return Result.failure(it) }
    if (getFlagValue(codecArgs, "-compression_level") == null) setOrPushFlag(codecArgs, "-compression_level", "${def.defaultCompressionLevel}")
    if (getFlagValue(codecArgs, "-pred") == null) setOrPushFlag(codecArgs, "-pred", def.defaultPred)

    val flatten = !opts.keepAlpha && opts.inputHasAlpha
    val palette = buildPngPaletteFilter(opts.paramsEnabled, profile, opts.manualLossless, flatten, opts.advanced?.png)
        .getOrElse { return Result.failure(it) }
    val scale = buildScaleFilter(opts.shortSide, algo, false)
    val args = mutableListOf<String>()
    val explicitMap = when {
        flatten -> args.applyScaleOrFlatten(true, scale, opts.bgColor, palette?.let { ",$it" }.orEmpty()).getOrElse { return Result.failure(it) }
        palette != null -> {
            args.addAll(listOf("-filter_complex", "[0:v]${scale?.let { "$it," }.orEmpty()}$palette[out]", "-map", "[out]")); true
        }
        else -> { scale?.let { args.addAll(listOf("-vf", it)) }; false }
    }
    args.addAll(listOf("-c:v", "png")); args.addAll(codecArgs)
    if (flatten && palette == null) args.addAll(listOf("-pix_fmt", "rgb24"))
    args.addAll(listOf("-frames:v", "1"))
    if (opts.stripMetadata) args.addAll(listOf("-map_metadata", "-1"))
    return Result.success(ImagePlan(args, "png", explicitMap, false))
}

private fun buildHeic(opts: ImageOptions, algo: String): Result<ImagePlan> {
    val tempDir = opts.tempDir?.trim()?.takeIf { it.isNotEmpty() } ?: return imgErr("temp_dir kosong untuk encoding HEIC.")
    val colorTmp = File(tempDir, HeicMuxer.HEIC_COLOR_TEMP_NAME).path
    val alphaTmp = File(tempDir, HeicMuxer.HEIC_ALPHA_TEMP_NAME).path
    val profile = PhotoTuneProfile.from(opts.tuneProfile); val def = profile.heicDefaults()
    val pixFmt = resolveSubsampledPixFmt("HEIC", def.defaultPixFmt, parseChroma(opts.chroma).getOrElse { return Result.failure(it) }, opts.bitDepth)
        .getOrElse { return Result.failure(it) }
    val x265 = buildHeicX265Params(opts.paramsEnabled, profile, opts.customParams, opts.manualLossless, opts.advanced?.heic)
        .getOrElse { return Result.failure(it) }
    val lossless = isHeicLosslessActive(opts.paramsEnabled, profile, opts.manualLossless) || x265.split(':').any { it == "lossless=1" }
    val crf = if (lossless) 0 else opts.quality?.let { mapQuality(it, 51f) } ?: def.defaultCrf
    val preset = effortToHeicPreset(opts.effort ?: def.defaultEffort)
    val preserveAlpha = opts.keepAlpha && opts.inputHasAlpha
    val needEven = pixFmt.startsWith("yuv420") || pixFmt.startsWith("yuv422") || preserveAlpha
    val scale = buildScaleFilter(opts.shortSide, algo, needEven)
    val evenPad = if (needEven) "pad=ceil(iw/2)*2:ceil(ih/2)*2," else ""
    val args = mutableListOf<String>()
    val explicitMap = if (preserveAlpha) {
        val sc = scale?.let { "$it," }.orEmpty()
        args.addAll(listOf("-filter_complex",
            "[0:v]format=rgba,${sc}${evenPad}split=2[color_raw][alpha_raw];" +
                "[color_raw]scale=out_color_matrix=bt709:out_range=pc:flags=$algo,format=$pixFmt[color];" +
                "[alpha_raw]alphaextract,format=gray,scale=in_range=pc:out_range=pc:flags=$algo,format=yuv420p[a]"))
        args.addHevcStream("[color]", preset, crf, pixFmt, x265, colorTmp)
        args.addHevcStream("[a]", preset, resolveAlphaCrf(crf, lossless), "yuv420p", buildHeicAlphaX265Params(lossless), alphaTmp)
        true
    } else {
        val em = if (!opts.keepAlpha && opts.inputHasAlpha) {
            args.applyScaleOrFlatten(true, scale, opts.bgColor, ",${evenPad}scale=out_color_matrix=bt709:out_range=pc:flags=$algo,format=$pixFmt")
                .getOrElse { return Result.failure(it) }
        } else {
            val vf = scale?.let { "${it.replace(":flags=$algo", ":out_color_matrix=bt709:out_range=pc:flags=$algo")},${evenPad}format=$pixFmt" }
                ?: "${evenPad}scale=out_color_matrix=bt709:out_range=pc:flags=$algo,format=$pixFmt"
            args.addAll(listOf("-vf", vf)); false
        }
        args.addHevcStream(null, preset, crf, pixFmt, x265, colorTmp); em
    }
    return Result.success(ImagePlan(args, "heic", explicitMap, true))
}

fun buildImageArgs(opts: ImageOptions): Result<ImagePlan> {
    val codec = ImageCodec.parse(opts.imageCodec).getOrElse { return Result.failure(it) }
    val resolved = opts.advanced?.let { adv ->
        adv.validate().getOrElse { return Result.failure(it) }
        val effBg = adv.common.effectiveBgFfmpeg(opts.bgColor).getOrElse { return Result.failure(it) }
        opts.copy(
            scaleAlgo = adv.effectiveScaleAlgo(opts.scaleAlgo), bitDepth = adv.effectiveBitDepth(opts.bitDepth),
            chroma = adv.effectiveChroma(opts.chroma), manualLossless = adv.effectiveLossless(opts.manualLossless),
            keepAlpha = adv.effectiveKeepAlpha(opts.keepAlpha), bgColor = effBg ?: opts.bgColor,
            stripMetadata = adv.effectiveStripMetadata(codec, opts.stripMetadata), advanced = adv,
        )
    } ?: opts
    val algo = parseScaleAlgo(resolved.scaleAlgo).getOrElse { return Result.failure(it) }
    return when (codec) {
        ImageCodec.AVIF -> buildAvif(resolved, algo); ImageCodec.WEBP -> buildWebp(resolved, algo)
        ImageCodec.JPG -> buildJpg(resolved, algo); ImageCodec.PNG -> buildPng(resolved, algo)
        ImageCodec.HEIC -> buildHeic(resolved, algo)
    }
}
