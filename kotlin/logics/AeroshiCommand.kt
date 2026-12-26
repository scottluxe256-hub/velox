package com.scott.aeroshi.logics

import android.util.Log
import com.scott.aeroshi.presets.*
import java.io.File
import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToInt

private const val CMD_TAG = "AeroshiCore"

data class AeroshiError(val code: String, val detail: String? = null)

sealed class AeroshiResult<out T> {
    data class Ok<out T>(val value: T) : AeroshiResult<T>()
    data class Err(val error: AeroshiError) : AeroshiResult<Nothing>()
}

data class JobRequest(
    val inputPath: String,
    val outputPath: String,
    val tempDir: String,
    val audioSourcePath: String? = null,
    val durationMs: Long? = null,
    val sourceFps: Double? = null,
    val inputHasAlpha: Boolean? = null,
    val hwDecoderCodec: String? = null,
    val preset: PresetConfig = PresetConfig(),
)

data class PresetConfig(
    val name: String = "Default H.265",
    val jobMode: String = "video",
    val videoCodec: String = "h265",
    val crf: Int? = 26,
    val rateControl: String = "crf",
    val videoBitrateKbps: Int? = null,
    val encoderPreset: String? = "slow",
    val pixFmt: String? = "yuv420p",
    val gopSize: Int? = null,
    val keyintMin: Int? = null,
    val shortSide: Int? = null,
    val width: Int? = null,
    val height: Int? = null,
    val targetFps: Int? = null,
    val useMinterpolate: Boolean = false,
    val fixCfrSetpts: Boolean = false,
    val colorBt709: Boolean = true,
    val colorRange: String = "tv",
    val paramsEnabled: Boolean = false,
    val tuneProfile: String? = "signature",
    val customParams: String? = null,
    val videoParams: VideoParams? = null,
    val audioMode: String = "encode",
    val audioCodec: String = "libfdk_aac",
    val audioBitrateKbps: Int? = 128,
    val sampleRate: Int? = 48_000,
    val useSoxr: Boolean = true,
    val enableEq: Boolean = false,
    val audioVbrMode: String? = null,
    val audioTuneProfile: String? = "signature",
    val audioCustomParams: String? = null,
    val audioAdvanced: AudioAdvancedParams? = null,
    val padAudioToVideo: Boolean = false,
    val twoPass: Boolean = false,
    val imageCodec: String = "webp",
    val imageQuality: Int? = null,
    val imageEffort: Int? = null,
    val imageScaleAlgo: String? = "lanczos",
    val imageBitDepth: Int? = null,
    val imageChroma: String? = null,
    val imageLossless: Boolean = false,
    val imageKeepAlpha: Boolean = true,
    val imageBgColor: String? = "#FFFFFF",
    val imageParamsEnabled: Boolean = false,
    val imageTuneProfile: String? = "signature",
    val imageCustomParams: String? = null,
    val photoAdvanced: PhotoAdvancedConfig? = null,
    val stripMetadata: Boolean = true,
    val title: String? = null,
    val outputExt: String? = null,
    val sourcePreset: String? = null,
    val videoScaleAlgo: String = "spline", // dikontrol dari tab Output (default spline)
    val videoProfile: String = "auto",     // dikontrol dari tab Output (disesuaikan codec)
    val audioBitDepth: Int? = null,        // null = off/auto (lossy/PCM codec-driven), 16/24 utk FLAC/ALAC
)

data class MediaProbe(
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val fps: Double,
    val videoCodec: String,
    val audioCodec: String? = null,
    val colorRange: String? = null,
    val sizeBytes: Long,
    val hasAlpha: Boolean,
)

data class ProgressEvent(
    val stage: String,
    val frame: Long = 0L,
    val fps: Double = 0.0,
    val timeMs: Long = 0L,
    val percent: Double = 0.0,
    val speed: String = "0x",
    val sizeBytes: Long = 0L,
)

data class FfmpegPass(val stage: String, val args: List<String>)

object AeroshiCommand {
    private val MP4_EXTS = setOf("mp4", "mov", "m4v")
    private val IMAGE_EXTS = setOf("jpg", "jpeg", "png", "webp", "avif", "heic", "heif", "gif", "bmp", "tiff")
    private val AUDIO_EXTS = setOf("m4a", "opus", "ogg", "flac", "wav", "ac3", "eac3", "mp3")
    private val HW_DECODERS = setOf("h264_mediacodec", "hevc_mediacodec", "av1_mediacodec", "vp9_mediacodec")
    private val TWO_PASS_CODECS = setOf("h264", "libx264", "avc", "h265", "libx265", "hevc", "vp9", "libvpx-vp9")
    private val X26X_CODECS = setOf("h264", "libx264", "avc", "h265", "libx265", "hevc")

    internal fun isImageMode(raw: String): Boolean =
        raw.trim().lowercase(Locale.ROOT) in setOf("image", "photo", "foto")

    private fun invalidConfig(detail: String) = AeroshiResult.Err(AeroshiError("ERR_INVALID_CONFIG", detail))

private fun parseScaleAlgo(raw: String?): ScaleAlgo = when (raw?.trim()?.lowercase(Locale.ROOT)) {
    "lanczos" -> ScaleAlgo.LANCZOS
    "bicubic" -> ScaleAlgo.BICUBIC
    "bilinear" -> ScaleAlgo.BILINEAR
    "area" -> ScaleAlgo.AREA
    "neighbor", "nearest" -> ScaleAlgo.NEIGHBOR
    else -> ScaleAlgo.SPLINE
}

private fun parseVideoProfile(raw: String?): Profile = when (raw?.trim()?.lowercase(Locale.ROOT)) {
    "baseline" -> Profile.BASELINE
    "main" -> Profile.MAIN
    "high" -> Profile.HIGH
    "high10" -> Profile.HIGH10
    "main10" -> Profile.MAIN10
    "0", "vp9_0" -> Profile.VP9_0
    "2", "vp9_2" -> Profile.VP9_2
    else -> Profile.AUTO
}

    private fun baseArgs(hwDecoder: String?) = mutableListOf(
        "-nostdin", "-hide_banner", "-nostats", "-progress", "pipe:1", "-y",
    ).apply {
        if (hwDecoder != null) addAll(listOf("-c:v", hwDecoder, "-ndk_codec", "1"))
    }

    private fun parseVideoCodec(raw: String): VideoCodec? = when (raw) {
        "h264", "libx264", "avc" -> VideoCodec.H264
        "h265", "libx265", "hevc" -> VideoCodec.H265
        "av1", "libsvtav1" -> VideoCodec.AV1_SVT
        "vp9", "libvpx-vp9" -> VideoCodec.VP9
        "h264_mediacodec", "avc_mediacodec" -> VideoCodec.H264_MC
        "hevc_mediacodec", "h265_mediacodec" -> VideoCodec.HEVC_MC
        else -> null
    }

    private fun resolveVideoParams(
        cfg: PresetConfig,
        codec: VideoCodec,
        isMp4: Boolean,
        rc: RateControl,
        fpsHint: Int?,
    ): VideoParams {
        val hasExplicitParams = cfg.videoParams != null
        val p = (cfg.videoParams?.copy() ?: VideoParams()).apply {
            this.codec = codec
            if (!hasExplicitParams && cfg.paramsEnabled) {
                applyPreset(PresetName.parse(cfg.tuneProfile), fpsHint)
            }
            rateControl = rc
            if (!hasExplicitParams) {
                scaleAlgo = parseScaleAlgo(cfg.videoScaleAlgo)
                profile = parseVideoProfile(cfg.videoProfile)
                colorSpace = if (cfg.colorBt709) ColorSpace.BT709 else ColorSpace.KEEP
                colorRange = ColorRange.parse(cfg.colorRange)
                useMinterpolate = cfg.useMinterpolate
                fixCfrSetpts = cfg.fixCfrSetpts
                gopSize = cfg.gopSize
                keyintMin = cfg.keyintMin
                if (!cfg.customParams.isNullOrBlank()) customParams = cfg.customParams
            }
            if (rc == RateControl.CBR) bitrateMode = BitrateMode.CBR
            if (codec.isHevcFamily) tagHvc1 = isMp4
        }
        return p.normalize()
    }

    fun buildPasses(request: JobRequest): AeroshiResult<List<FfmpegPass>> = try {
        buildPassesUnsafe(request)
    } catch (e: IllegalArgumentException) {
        invalidConfig(e.message.orEmpty())
    } catch (e: IllegalStateException) {
        invalidConfig(e.message.orEmpty())
    }

    private fun buildPassesUnsafe(request: JobRequest): AeroshiResult<List<FfmpegPass>> {
        val cfg = request.preset
        val jobMode = cfg.jobMode.trim().lowercase(Locale.ROOT)
        val rawVideoCodec = cfg.videoCodec.trim().lowercase(Locale.ROOT)
        val audioMode = cfg.audioMode.trim().lowercase(Locale.ROOT)
        val audioCodec = cfg.audioCodec.trim().lowercase(Locale.ROOT)
        val isVideoCopy = rawVideoCodec == "copy"
        val ext = File(request.outputPath).extension.lowercase(Locale.ROOT)
        val isMp4 = ext in MP4_EXTS

        val hwDecoder = if ((jobMode == "video" || jobMode.isEmpty()) && !isVideoCopy) {
            request.hwDecoderCodec?.trim()?.takeIf { it.isNotEmpty() }?.lowercase(Locale.ROOT)?.let { dec ->
                if (dec in HW_DECODERS) dec else {
                    Log.w(CMD_TAG, "hw_decoder_codec '$dec' diabaikan (fallback CPU)")
                    null
                }
            }
        } else null

        val args = baseArgs(hwDecoder).apply { addAll(listOf("-i", request.inputPath)) }

        when (jobMode) {
            "image", "photo", "foto" -> {
                val codec = ImageCodec.parse(cfg.imageCodec).getOrThrow()
                checkImageContainer(codec, ext).getOrThrow()
                val plan = buildImageArgs(
                    ImageOptions(
                        imageCodec = cfg.imageCodec, quality = cfg.imageQuality, effort = cfg.imageEffort,
                        shortSide = cfg.shortSide, scaleAlgo = cfg.imageScaleAlgo, bitDepth = cfg.imageBitDepth,
                        chroma = cfg.imageChroma, manualLossless = cfg.imageLossless, keepAlpha = cfg.imageKeepAlpha,
                        inputHasAlpha = request.inputHasAlpha ?: false, bgColor = cfg.imageBgColor,
                        paramsEnabled = cfg.imageParamsEnabled, tuneProfile = cfg.imageTuneProfile,
                        customParams = cfg.imageCustomParams, stripMetadata = cfg.stripMetadata,
                        tempDir = request.tempDir, advanced = cfg.photoAdvanced,
                    ),
                ).getOrThrow()
                if (!plan.hasExplicitMap) args += listOf("-map", "0:v:0")
                args += plan.args
                if (!plan.hasExplicitOutput) args += listOf("-an", "-sn", "-dn", request.outputPath)
                return AeroshiResult.Ok(listOf(FfmpegPass("encoding", args)))
            }

            "audio", "audio_only" -> {
                require(ext !in IMAGE_EXTS) { "Ekstensi '.$ext' tidak valid untuk mode audio." }
                require(audioMode != "mute" && audioMode != "replace") { "audio_mode '$audioMode' tidak berlaku di mode audio mandiri." }
                args += listOf("-map", "0:a:0", "-vn", "-sn", "-dn")
                args += buildAudioArgs(
                    AudioOptions(
                        audioMode = audioMode, audioCodec = audioCodec, bitrateKbps = cfg.audioBitrateKbps,
                        vbrMode = cfg.audioVbrMode, sampleRate = cfg.sampleRate, useSoxr = cfg.useSoxr,
                        paramsEnabled = cfg.enableEq, tuneProfile = cfg.audioTuneProfile,
                        customParams = cfg.audioCustomParams, advanced = cfg.audioAdvanced,
                        padAudioToVideo = false, durationMs = request.durationMs, containerExt = ext,
                    ),
                ).getOrThrow().args
                appendMetadataAndTitle(args, cfg)
                if (ext == "m4a") args += listOf("-movflags", "+faststart")
                args += request.outputPath
                return AeroshiResult.Ok(listOf(FfmpegPass("encoding", args)))
            }

            "video", "" -> require(ext !in IMAGE_EXTS && ext !in AUDIO_EXTS) { "Ekstensi '.$ext' tidak valid untuk mode video." }
            else -> return invalidConfig("job_mode '$jobMode' tidak dikenal (video/audio/image).")
        }

        if (audioMode == "replace") {
            val audioPath = request.audioSourcePath?.trim()?.takeIf { it.isNotEmpty() }
                ?: return AeroshiResult.Err(AeroshiError("ERR_AUDIO_MISSING", "audio_source_path kosong untuk mode replace"))
            if (!File(audioPath).isFile) return AeroshiResult.Err(AeroshiError("ERR_AUDIO_MISSING", audioPath))
            args += listOf("-i", audioPath)
        }

        args += listOf("-map", "0:v:0")
        when (audioMode) {
            "mute" -> Unit
            "replace" -> args += listOf("-map", "1:a:0")
            "copy", "encode" -> args += listOf("-map", "0:a:0?")
            else -> return invalidConfig("audio_mode '$audioMode' tidak dikenal")
        }

        val passes = mutableListOf<FfmpegPass>()
        if (isVideoCopy) {
            args += listOf("-c:v", "copy")
        } else {
            val codec = parseVideoCodec(rawVideoCodec)
                ?: return invalidConfig("video_codec '$rawVideoCodec' tidak didukung")
            val rc = RateControl.parse(cfg.rateControl)
            val useTwoPass = cfg.twoPass && rc == RateControl.VBR && rawVideoCodec in TWO_PASS_CODECS
            val fpsHint = (cfg.targetFps ?: request.sourceFps?.roundToInt())?.takeIf { it > 0 }
            val vParams = resolveVideoParams(cfg, codec, isMp4, rc, fpsHint)
            val filterPlan = buildVideoFilter(
                FilterOptions(cfg.shortSide, cfg.width, cfg.height, cfg.targetFps, request.sourceFps),
                vParams,
            )
            if (filterPlan.setptsSkippedNoSourceFps) {
                Log.w(CMD_TAG, "fix_cfr_setpts dilewati karena source_fps belum tersedia")
            }
            val forceCfr = filterPlan.forceCfr || (rc == RateControl.CBR && rawVideoCodec in X26X_CODECS)
            val widthHint = cfg.width ?: cfg.shortSide

            fun pushVideoArgs(target: MutableList<String>, pass: VideoPass?) {
                filterPlan.vf?.let { target += listOf("-vf", it) }
                if (forceCfr) {
                    target += listOf("-fps_mode", "cfr")
                    (filterPlan.outputRate ?: filterPlan.effectiveFps?.toString())?.let { target += listOf("-r", it) }
                }
                if (codec.isMediaCodec) {
                    target += buildMediaCodecArgs(codec, vParams, cfg, filterPlan.effectiveFps)
                } else {
                    target += buildParamsVideoCodecArgs(
                        params = vParams,
                        cfg = cfg,
                        pass = pass,
                        fpsHint = filterPlan.effectiveFps,
                        widthHint = widthHint,
                    )
                }
                vParams.colorSpace.let { cs ->
                    if (cs.prim != null && cs.trc != null && cs.matrix != null) {
                        target += listOf("-color_primaries", cs.prim, "-color_trc", cs.trc, "-colorspace", cs.matrix)
                    }
                }
                vParams.colorRange.ffmpeg?.let { target += listOf("-color_range", it) }
            }

            val passLogPath = File(request.tempDir, "aeroshi_2pass").path
            if (useTwoPass) {
                val p1 = baseArgs(hwDecoder).apply { addAll(listOf("-i", request.inputPath, "-map", "0:v:0")) }
                pushVideoArgs(p1, VideoPass(1, passLogPath))
                p1 += listOf("-an", "-sn", "-dn", "-f", "null", "/dev/null")
                passes += FfmpegPass("pass1", p1)
            }

            pushVideoArgs(args, if (useTwoPass) VideoPass(2, passLogPath) else null)
            if (isMp4) filterPlan.timescale?.let { args += listOf("-video_track_timescale", "$it") }
        }

        val audioPlan = buildAudioArgs(
            AudioOptions(
                audioMode = audioMode,
                audioCodec = audioCodec,
                bitrateKbps = cfg.audioBitrateKbps,
                vbrMode = cfg.audioVbrMode,
                sampleRate = cfg.sampleRate,
                useSoxr = cfg.useSoxr,
                paramsEnabled = cfg.enableEq,
                tuneProfile = cfg.audioTuneProfile,
                customParams = cfg.audioCustomParams,
                advanced = cfg.audioAdvanced,
                padAudioToVideo = cfg.padAudioToVideo,
                durationMs = request.durationMs,
                containerExt = ext,
            ),
        ).getOrThrow()

        args += audioPlan.args
        if (audioPlan.needShortest) args += "-shortest"

        appendMetadataAndTitle(args, cfg)
        if (isMp4) args += listOf("-movflags", "+faststart")
        args += request.outputPath

        passes += FfmpegPass(if (passes.isEmpty()) "encoding" else "pass2", args)
        return AeroshiResult.Ok(passes)
    }

    private fun appendMetadataAndTitle(args: MutableList<String>, cfg: PresetConfig) {
        if (cfg.stripMetadata) args += listOf("-map_metadata", "-1", "-map_chapters", "-1")
        cfg.title?.trim()?.takeIf { it.isNotEmpty() }?.let { args += listOf("-metadata", "title=$it") }
    }
}

private fun isProfileAllowed(codec: VideoCodec, profile: Profile): Boolean = when (codec) {
    VideoCodec.H264 -> profile in setOf(Profile.BASELINE, Profile.MAIN, Profile.HIGH, Profile.HIGH10)
    VideoCodec.H264_MC -> profile in setOf(Profile.BASELINE, Profile.MAIN, Profile.HIGH)
    VideoCodec.H265, VideoCodec.HEVC_MC -> profile in setOf(Profile.MAIN, Profile.MAIN10)
    VideoCodec.VP9 -> profile in setOf(Profile.VP9_0, Profile.VP9_2)
    VideoCodec.AV1_SVT -> false
}

private fun autoTileColumns(width: Int?): Int = when {
    width == null || width <= 0 -> 1
    width >= 2560 -> 3
    width >= 1280 -> 2
    width >= 640 -> 1
    else -> 0
}

private fun buildParamsVideoCodecArgs(
    params: VideoParams,
    cfg: PresetConfig,
    pass: VideoPass?,
    fpsHint: Int?,
    widthHint: Int?,
): List<String> {
    val isCbr = params.rateControl == RateControl.CBR
    val gop = params.gopSize?.takeIf { it > 0 } ?: params.preset.defaultGop(fpsHint).first
    val keyintMin = (params.keyintMin?.takeIf { it > 0 } ?: params.preset.defaultGop(fpsHint).second).coerceAtMost(gop)
    val pixFmt = cfg.pixFmt?.trim()?.takeIf { it.isNotEmpty() } ?: "yuv420p"

    return buildList {
        addAll(listOf("-c:v", params.codec.encoder))
        if (isProfileAllowed(params.codec, params.profile)) {
            params.profile.wire?.let { addAll(listOf("-profile:v", it)) }
        }
        val speed = cfg.encoderPreset?.trim()?.takeIf { it.isNotEmpty() }
        if (speed != null && params.codec != VideoCodec.VP9) {
            addAll(listOf("-preset", speed))
        }
        addAll(listOf("-pix_fmt", pixFmt, "-g", "$gop"))
        if (params.codec == VideoCodec.H264 || params.codec == VideoCodec.H265) {
            addAll(listOf("-keyint_min", "$keyintMin"))
        }

        when (params.rateControl) {
            RateControl.CRF -> {
                cfg.crf?.let { addAll(listOf("-crf", "$it")) }
                if (params.codec == VideoCodec.VP9) addAll(listOf("-b:v", "0"))
            }
            RateControl.VBR, RateControl.CBR -> {
                cfg.videoBitrateKbps?.takeIf { it > 0 }?.let { br ->
                    addAll(listOf("-b:v", "${br}k"))
                    if (isCbr) {
                        addAll(listOf("-maxrate", "${br}k", "-bufsize", "${br * 2}k"))
                    }
                }
            }
        }

        if (pass != null && params.codec != VideoCodec.H265) {
            addAll(listOf("-pass", "${pass.number}", "-passlogfile", pass.logPath))
        }

        when (params.codec) {
            VideoCodec.H264 -> {
                val list = ParamList().apply {
                    set("ref", "${params.refFrames}")
                    set("bframes", "${params.bframes}")
                    set("aq-mode", "${params.aqMode}")
                    set("aq-strength", params.aqStrength.fmt())
                    params.deblock?.let { set("deblock", "${it.alpha},${it.beta}") }
                    params.psyRd?.let { set("psy-rd", "${it.fmt()},${(params.psyTrellis ?: 0.0).fmt()}") }
                    set("rc-lookahead", "${params.rcLookahead}")
                    set("me", params.me.wire)
                    set("merange", "${params.merange}")
                    set("subme", "${params.subme}")
                    set("open-gop", if (params.openGop) "1" else "0")
                    set("qcomp", params.qcomp.fmt())
                    set("mbtree", if (params.mbCuTree) "1" else "0")
                    set("scenecut", "40")
                    applyCustom(params.customParams)
                    if (isCbr) {
                        set("nal-hrd", "cbr")
                        set("force-cfr", "1")
                    }
                }
                addAll(listOf("-x264-params", list.joinColon()))
            }

            VideoCodec.H265 -> {
                val list = ParamList().apply {
                    set("ref", "${params.refFrames}")
                    set("bframes", "${params.bframes}")
                    set("aq-mode", "${params.aqMode}")
                    set("aq-strength", params.aqStrength.fmt())
                    params.deblock?.let { set("deblock", "${it.alpha},${it.beta}") }
                    params.psyRd?.let { set("psy-rd", it.fmt()) }
                    params.rdoq?.let {
                        set("rdoq-level", "${it.level}")
                        set("psy-rdoq", it.psyRdoq.fmt())
                    }
                    set("rc-lookahead", "${params.rcLookahead}")
                    set("me", params.me.wire)
                    set("merange", "${params.merange}")
                    set("subme", "${params.subme}")
                    set("sao", if (params.sao) "1" else "0")
                    set("strong-intra-smoothing", if (params.strongIntraSmoothing) "1" else "0")
                    set("open-gop", if (params.openGop) "1" else "0")
                    set("qcomp", params.qcomp.fmt())
                    set("cutree", if (params.mbCuTree) "1" else "0")
                    set("wpp", "1")
                    set("pools", "+")
                    set("frame-threads", "0")
                    if (params.isHdr10) {
                        pushIfMissing("hdr10", "1")
                        pushIfMissing("hdr10-opt", "1")
                        pushIfMissing("repeat-headers", "1")
                    }
                    applyCustom(params.customParams)
                    if (isCbr) set("strict-cbr", "1")
                    if (pass != null) {
                        set("pass", "${pass.number}")
                        set("stats", pass.logPath)
                    }
                }
                addAll(listOf("-x265-params", list.joinColon()))
            }

            VideoCodec.AV1_SVT -> {
                val list = ParamList().apply {
                    set("tune", "${params.svtTune}")
                    set("lookahead", "${params.svtLookahead}")
                    set("enable-qm", if (params.enableQm) "1" else "0")
                    if (params.enableQm) {
                        set("qm-min", "${params.qmMin}")
                        set("qm-max", "${params.qmMax}")
                    }
                    set("film-grain", "${params.filmGrain}")
                    if (params.filmGrain > 0 || params.filmGrainDenoise) {
                        set("film-grain-denoise", if (params.filmGrainDenoise) "1" else "0")
                    }
                    set("enable-variance-boost", if (params.enableVarianceBoost) "1" else "0")
                    if (params.enableVarianceBoost) {
                        set("variance-boost-strength", "${params.varianceBoostStrength}")
                    }
                    if (params.svtSharpness != 0) set("sharpness", "${params.svtSharpness}")
                    set("keyint", "$gop")
                    set("lp", "0")
                    applyCustom(params.customParams)
                    when (params.rateControl) {
                        RateControl.VBR -> set("rc", "1")
                        RateControl.CBR -> set("rc", "2")
                        RateControl.CRF -> Unit
                    }
                }
                addAll(listOf("-svtav1-params", list.joinColon()))
            }

            VideoCodec.VP9 -> {
                val list = ParamList().apply {
                    set("tune-content", params.vp9Tune.wire)
                    set("aq-mode", "${params.vp9AqMode}")
                    set("auto-alt-ref", if (params.autoAltRef) "1" else "0")
                    set("row-mt", "1")
                    set("threads", "0")
                    set("tile-columns", "${autoTileColumns(widthHint)}")
                    set("tile-rows", "0")
                    set("frame-parallel", "0")
                    set("deadline", "good")
                    set("static-thresh", "0")
                    applyCustom(params.customParams, vp9Only = true)
                    if (params.isAlpha) set("auto-alt-ref", "0")
                    if (params.isRealtime) {
                        set("lag-in-frames", "0")
                        set("auto-alt-ref", "0")
                    }
                }
                list.entries().forEach { (k, v) -> addAll(listOf("-$k", v)) }
            }

            VideoCodec.H264_MC, VideoCodec.HEVC_MC -> Unit
        }

        if (params.codec.isHevcFamily && params.tagHvc1) {
            addAll(listOf("-tag:v", "hvc1"))
        }
    }
}

private val VALID_MC_PIX_FMTS = setOf("nv12", "yuv420p", "p010le", "yuv420p10le")

private fun buildMediaCodecArgs(
    codec: VideoCodec,
    p: VideoParams,
    cfg: PresetConfig,
    fpsHint: Int?,
): List<String> {
    val pixFmt = cfg.pixFmt?.trim()?.takeIf { it.isNotEmpty() } ?: "nv12"
    require(pixFmt in VALID_MC_PIX_FMTS) { "pix_fmt '$pixFmt' belum didukung untuk MediaCodec." }
    val mode = if (p.rateControl == RateControl.CBR || p.bitrateMode == BitrateMode.CBR) "cbr" else "vbr"
    val base = if (codec == VideoCodec.H264_MC) 8000.0 else 5500.0
    val resScale = when (cfg.shortSide) {
        null -> 1.0; in 1..360 -> 0.18; in 361..540 -> 0.35; in 541..720 -> 0.58
        in 721..1080 -> 1.0; in 1081..1440 -> 1.75; else -> 3.0
    }
    val crfScale = cfg.crf?.let { (1.0 + (25.0 - it).coerceIn(-15.0, 12.0) * 0.06).coerceIn(0.35, 2.0) } ?: 1.0
    val fpsScale = ((fpsHint ?: 30).coerceAtLeast(1) / 30.0).pow(0.65).coerceIn(0.12, 3.8)
    val br = cfg.videoBitrateKbps?.takeIf { it > 0 }?.coerceIn(50, 150_000)
        ?: (base * resScale * crfScale * fpsScale).roundToInt().coerceIn(100, 80_000)
    val gop = p.gopSize?.takeIf { it > 0 } ?: p.preset.defaultGop(fpsHint).first

    return buildList {
        addAll(listOf("-c:v", codec.encoder, "-ndk_codec", "1", "-pix_fmt", pixFmt, "-bitrate_mode", mode, "-b:v", "${br}k", "-g", "$gop"))
        if (isProfileAllowed(codec, p.profile)) {
            p.profile.wire?.let { addAll(listOf("-profile:v", it)) }
        }
        if (codec == VideoCodec.HEVC_MC && p.tagHvc1) addAll(listOf("-tag:v", "hvc1"))
    }
}
