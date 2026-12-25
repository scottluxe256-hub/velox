package com.scott.aeroshi.logics

import android.util.Log
import com.scott.aeroshi.presets.*
import java.io.File
import java.util.Locale
import kotlin.math.pow
import kotlin.math.roundToInt

private const val CMD_TAG = "AeroshiCore"

// --- Model data (menggantikan struct di lib.rs tanpa JNI) ---

data class AeroshiError(
    val code: String,
    val detail: String? = null,
)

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
    val videoAdvanced: VideoAdvancedConfig? = null,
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
    val mp4MovflagsMode: String = "faststart",
    val x264Mbtree: Boolean = true,
    val audioChannels: Int? = null,
    val soxrPrecision: Int = 28,
    val soxrDither: String = "default",
    val soxrPhase: Int = 50,
    val soxrCutoff: Float = 0.95f,
    val soxrCheby: Boolean = false,
    val audioOutputSampleFmt: String? = null,
    val fdkAfterburner: Boolean = true,
    val opusApplication: String = "audio",
    val opusCompressionLevel: Int = 10,
    val opusFrameDurationMs: Float = 20f,
    val flacCompressionLevel: Int = 5,
    val audioDsp: AudioDspConfig? = null,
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

data class FfmpegPass(
    val stage: String,
    val args: List<String>,
)

// --- Command builder (menggantikan command.rs) ---

object AeroshiCommand {
    private val MP4_FAMILY_EXTS = setOf("mp4", "mov", "m4v")
    private val IMAGE_EXTS = setOf("jpg", "jpeg", "png", "webp", "avif", "heic", "heif", "gif", "bmp", "tiff")
    private val AUDIO_ONLY_EXTS = setOf("m4a", "opus", "ogg", "flac", "wav", "ac3", "eac3", "mp3")
    private val HW_DECODERS = setOf("h264_mediacodec", "hevc_mediacodec", "av1_mediacodec", "vp9_mediacodec")
    private val SW_TWO_PASS_CODECS = setOf("h264", "libx264", "avc", "h265", "libx265", "hevc", "vp9", "libvpx-vp9")
    private val X26X_CODECS = setOf("h264", "libx264", "avc", "h265", "libx265", "hevc")
    private val MEDIACODEC_NAMES = setOf(
        "h264_mediacodec", "avc_mediacodec",
        "hevc_mediacodec", "h265_mediacodec",
        "av1_mediacodec", "vp9_mediacodec",
    )

    internal fun isImageMode(rawMode: String): Boolean =
        when (rawMode.trim().lowercase(Locale.ROOT)) {
            "image", "photo", "foto" -> true
            else -> false
        }

    private fun invalidConfig(detail: String): AeroshiResult.Err =
        AeroshiResult.Err(AeroshiError("ERR_INVALID_CONFIG", detail))

    private fun baseArgs(hwDecoder: String?): MutableList<String> = mutableListOf(
        "-nostdin", "-hide_banner", "-nostats",
        "-progress", "pipe:1",
        "-y",
    ).apply {
        if (hwDecoder != null) {
            addAll(listOf("-c:v", hwDecoder, "-ndk_codec", "1"))
        }
    }

    fun buildPasses(request: JobRequest): AeroshiResult<List<FfmpegPass>> {
        val cfg = request.preset
        val jobMode = cfg.jobMode.trim().lowercase(Locale.ROOT)
        val videoCodec = cfg.videoCodec.trim().lowercase(Locale.ROOT)
        val audioMode = cfg.audioMode.trim().lowercase(Locale.ROOT)
        val audioCodec = cfg.audioCodec.trim().lowercase(Locale.ROOT)
        val isVideoCopy = videoCodec == "copy"

        val ext = File(request.outputPath).extension.lowercase(Locale.ROOT)
        val isMp4Family = ext in MP4_FAMILY_EXTS

        val hwDecoder: String? = if ((jobMode == "video" || jobMode.isEmpty()) && !isVideoCopy) {
            val rawDec = request.hwDecoderCodec?.trim()?.takeIf { it.isNotEmpty() }?.lowercase(Locale.ROOT)
            when {
                rawDec == null -> null
                rawDec in HW_DECODERS -> rawDec
                else -> {
                    Log.w(CMD_TAG, "hw_decoder_codec '$rawDec' diabaikan (fallback CPU decoder)")
                    null
                }
            }
        } else {
            null
        }

        val args = baseArgs(hwDecoder)
        args += listOf("-i", request.inputPath)

        when (jobMode) {
            "image", "photo", "foto" -> {
                val codec = ImageCodec.parse(cfg.imageCodec)
                    .getOrElse { return invalidConfig(it.message.orEmpty()) }
                checkImageContainer(codec, ext)
                    .getOrElse { return invalidConfig(it.message.orEmpty()) }

                val imagePlan = buildImageArgs(
                    ImageOptions(
                        imageCodec = cfg.imageCodec,
                        quality = cfg.imageQuality,
                        effort = cfg.imageEffort,
                        shortSide = cfg.shortSide,
                        scaleAlgo = cfg.imageScaleAlgo,
                        bitDepth = cfg.imageBitDepth,
                        chroma = cfg.imageChroma,
                        manualLossless = cfg.imageLossless,
                        keepAlpha = cfg.imageKeepAlpha,
                        inputHasAlpha = request.inputHasAlpha ?: false,
                        bgColor = cfg.imageBgColor,
                        paramsEnabled = cfg.imageParamsEnabled,
                        tuneProfile = cfg.imageTuneProfile,
                        customParams = cfg.imageCustomParams,
                        stripMetadata = cfg.stripMetadata,
                        tempDir = request.tempDir,
                        advanced = cfg.photoAdvanced,
                    ),
                ).getOrElse { return invalidConfig(it.message.orEmpty()) }

                if (!imagePlan.hasExplicitMap) {
                    args += listOf("-map", "0:v:0")
                }
                args += imagePlan.args
                if (!imagePlan.hasExplicitOutput) {
                    args += listOf("-an", "-sn", "-dn", request.outputPath)
                }

                return AeroshiResult.Ok(listOf(FfmpegPass("encoding", args)))
            }

            "audio", "audio_only" -> {
                if (ext in IMAGE_EXTS) {
                    return invalidConfig("Ekstensi '.$ext' tidak valid untuk mode audio.")
                }
                if (audioMode == "mute" || audioMode == "replace") {
                    return invalidConfig("audio_mode '$audioMode' tidak berlaku di mode audio mandiri.")
                }

                args += listOf("-map", "0:a:0", "-vn", "-sn", "-dn")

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
                        padAudioToVideo = false,
                        durationMs = request.durationMs,
                        containerExt = ext,
                    ),
                ).getOrElse { return invalidConfig(it.message.orEmpty()) }

                val audioArgs = audioPlan.args.toMutableList()
                applyAdvancedAudioWiring(audioArgs, cfg)
                args += audioArgs
                appendMetadataAndTitle(args, cfg)
                if (ext == "m4a") {
                    appendMp4Movflags(args, cfg.mp4MovflagsMode)
                }
                args += request.outputPath

                return AeroshiResult.Ok(listOf(FfmpegPass("encoding", args)))
            }

            "video", "" -> {
                if (ext in IMAGE_EXTS || ext in AUDIO_ONLY_EXTS) {
                    return invalidConfig("Ekstensi '.$ext' tidak valid untuk mode video.")
                }
            }

            else -> return invalidConfig("job_mode '$jobMode' tidak dikenal (gunakan video, audio, atau image).")
        }

        // Input audio tambahan khusus mode "replace"
        if (audioMode == "replace") {
            val audioPath = request.audioSourcePath?.trim()?.takeIf { it.isNotEmpty() }
                ?: return AeroshiResult.Err(
                    AeroshiError("ERR_AUDIO_MISSING", "audio_source_path kosong untuk mode replace"),
                )
            if (!File(audioPath).isFile) {
                return AeroshiResult.Err(AeroshiError("ERR_AUDIO_MISSING", audioPath))
            }
            args += listOf("-i", audioPath)
        }

        // 1. Mapping stream eksplisit
        args += listOf("-map", "0:v:0")
        when (audioMode) {
            "mute" -> Unit
            "replace" -> args += listOf("-map", "1:a:0")
            "copy", "encode" -> args += listOf("-map", "0:a:0?")
            else -> return invalidConfig("audio_mode '$audioMode' tidak dikenal")
        }

        // 2. Jalur video
        val passes = mutableListOf<FfmpegPass>()
        if (isVideoCopy) {
            args += listOf("-c:v", "copy")
        } else {
            val rateControl = RateControlMode.parse(cfg.rateControl)
                .getOrElse { return invalidConfig(it.message.orEmpty()) }

            val useTwoPass = cfg.twoPass &&
                rateControl == RateControlMode.VBR &&
                videoCodec in SW_TWO_PASS_CODECS
            if (cfg.twoPass && !useTwoPass) {
                Log.i(
                    CMD_TAG,
                    "two_pass dilewati (hanya aktif untuk VBR pada H.264/H.265/VP9; codec='$videoCodec', rc=$rateControl)",
                )
            }

            val colorRange = ColorRange.parse(cfg.colorRange)
            val filterPlan = buildVideoFilter(
                FilterOptions(
                    shortSide = cfg.shortSide,
                    width = cfg.width,
                    height = cfg.height,
                    targetFps = cfg.targetFps,
                    sourceFps = request.sourceFps,
                    useMinterpolate = cfg.useMinterpolate,
                    fixCfrSetpts = cfg.fixCfrSetpts,
                    colorBt709 = cfg.colorBt709,
                    colorRange = colorRange,
                ),
                adv = cfg.videoAdvanced?.filter,
            ).getOrElse { return invalidConfig(it.message.orEmpty()) }

            if (filterPlan.setptsSkippedNoSourceFps) {
                Log.w(CMD_TAG, "fix_cfr_setpts dilewati karena source_fps belum tersedia")
            }

            val fpsHint = filterPlan.effectiveFps
            val forceCfr = filterPlan.forceCfr ||
                (rateControl == RateControlMode.CBR && videoCodec in X26X_CODECS)

            fun pushVideoArgs(target: MutableList<String>, pass: VideoPass?): AeroshiResult.Err? {
                filterPlan.vf?.let { target += listOf("-vf", it) }
                if (forceCfr) {
                    target += listOf("-fps_mode", "cfr")
                    val rate = filterPlan.outputRate ?: filterPlan.effectiveFps?.toString()
                    if (rate != null) target += listOf("-r", rate)
                }

                val codecArgs = when (videoCodec) {
                    "h264", "libx264", "avc" -> buildVideoCodecArgs(
                        VideoEncodeConfig(
                            codec = VideoCodec.H264,
                            preset = cfg.encoderPreset,
                            rateControl = rateControl,
                            crf = cfg.crf,
                            bitrateKbps = cfg.videoBitrateKbps,
                            pass = pass,
                            pixFmt = cfg.pixFmt,
                            shortSide = cfg.shortSide,
                            gopSize = cfg.gopSize,
                            keyintMin = cfg.keyintMin,
                            fpsHint = fpsHint,
                            colorBt709 = cfg.colorBt709,
                            colorRange = colorRange,
                            paramsEnabled = cfg.paramsEnabled,
                            tuneProfile = cfg.tuneProfile,
                            customParams = cfg.customParams,
                            tagHvc1 = false,
                            advanced = cfg.videoAdvanced,
                        ),
                    ).getOrElse { return invalidConfig(it.message.orEmpty()) }

                    "h265", "libx265", "hevc" -> buildVideoCodecArgs(
                        VideoEncodeConfig(
                            codec = VideoCodec.H265,
                            preset = cfg.encoderPreset,
                            rateControl = rateControl,
                            crf = cfg.crf,
                            bitrateKbps = cfg.videoBitrateKbps,
                            pass = pass,
                            pixFmt = cfg.pixFmt,
                            shortSide = cfg.shortSide,
                            gopSize = cfg.gopSize,
                            keyintMin = cfg.keyintMin,
                            fpsHint = fpsHint,
                            colorBt709 = cfg.colorBt709,
                            colorRange = colorRange,
                            paramsEnabled = cfg.paramsEnabled,
                            tuneProfile = cfg.tuneProfile,
                            customParams = cfg.customParams,
                            tagHvc1 = isMp4Family,
                            advanced = cfg.videoAdvanced,
                        ),
                    ).getOrElse { return invalidConfig(it.message.orEmpty()) }

                    "av1", "libsvtav1" -> buildVideoCodecArgs(
                        VideoEncodeConfig(
                            codec = VideoCodec.AV1_SVT,
                            preset = cfg.encoderPreset,
                            rateControl = rateControl,
                            crf = cfg.crf,
                            bitrateKbps = cfg.videoBitrateKbps,
                            pass = null,
                            pixFmt = cfg.pixFmt,
                            shortSide = cfg.shortSide,
                            gopSize = cfg.gopSize,
                            keyintMin = null,
                            fpsHint = fpsHint,
                            colorBt709 = cfg.colorBt709,
                            colorRange = colorRange,
                            paramsEnabled = cfg.paramsEnabled,
                            tuneProfile = cfg.tuneProfile,
                            customParams = cfg.customParams,
                            tagHvc1 = false,
                            advanced = cfg.videoAdvanced,
                        ),
                    ).getOrElse { return invalidConfig(it.message.orEmpty()) }

                    "vp9", "libvpx-vp9" -> buildVideoCodecArgs(
                        VideoEncodeConfig(
                            codec = VideoCodec.VP9,
                            preset = cfg.encoderPreset,
                            rateControl = rateControl,
                            crf = cfg.crf,
                            bitrateKbps = cfg.videoBitrateKbps,
                            pass = pass,
                            pixFmt = cfg.pixFmt,
                            shortSide = cfg.shortSide,
                            gopSize = cfg.gopSize,
                            keyintMin = cfg.keyintMin,
                            fpsHint = fpsHint,
                            colorBt709 = cfg.colorBt709,
                            colorRange = colorRange,
                            paramsEnabled = cfg.paramsEnabled,
                            tuneProfile = cfg.tuneProfile,
                            customParams = cfg.customParams,
                            tagHvc1 = false,
                            advanced = cfg.videoAdvanced,
                        ),
                    ).getOrElse { return invalidConfig(it.message.orEmpty()) }

                    in MEDIACODEC_NAMES -> {
                        val kind = MediaCodecKind.parse(videoCodec)
                            ?: return invalidConfig("MediaCodec '$videoCodec' tidak dikenali")
                        buildMediaCodecArgs(
                            MediaCodecOptions(
                                codec = kind,
                                bitrateKbps = cfg.videoBitrateKbps,
                                crfHint = cfg.crf,
                                shortSide = cfg.shortSide,
                                pixFmt = cfg.pixFmt,
                                gopSize = cfg.gopSize,
                                fpsHint = fpsHint,
                                tuneProfile = cfg.tuneProfile,
                                rateControl = rateControl,
                                tagHvc1 = isMp4Family,
                                advanced = cfg.videoAdvanced,
                            ),
                        ).getOrElse { return invalidConfig(it.message.orEmpty()) }
                    }
                    else -> return invalidConfig("video_codec '$videoCodec' tidak didukung")
                }
                target += codecArgs

                if (videoCodec in setOf("h264", "libx264", "avc")) {
                    applyX264MbtreeWiring(target, cfg.x264Mbtree)
                }

                val containerColor = cfg.videoAdvanced?.filter?.colorSpace?.setparamsTags
                    ?: if (cfg.colorBt709) Triple("bt709", "bt709", "bt709") else null
                containerColor?.let { (cp, trc, cs) ->
                    target += listOf(
                        "-color_primaries", cp,
                        "-color_trc", trc,
                        "-colorspace", cs,
                    )
                }

                val containerRange = (cfg.videoAdvanced?.filter?.colorRange ?: colorRange).ffmpegStr
                containerRange?.let { target += listOf("-color_range", it) }

                return null
            }

            val passLogPath = File(request.tempDir, "aeroshi_2pass").path

            if (useTwoPass) {
                val pass1Args = baseArgs(hwDecoder)
                pass1Args += listOf("-i", request.inputPath, "-map", "0:v:0")
                pushVideoArgs(pass1Args, VideoPass(1, passLogPath))?.let { return it }
                pass1Args += listOf("-an", "-sn", "-dn", "-f", "null", "/dev/null")
                passes += FfmpegPass("pass1", pass1Args)
            }

            val finalPass = if (useTwoPass) VideoPass(2, passLogPath) else null
            pushVideoArgs(args, finalPass)?.let { return it }

            if (isMp4Family) {
                filterPlan.timescale?.let {
                    args += listOf("-video_track_timescale", it.toString())
                }
            }
        }

        // 3. Jalur audio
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
        ).getOrElse { return invalidConfig(it.message.orEmpty()) }

        val audioArgs = audioPlan.args.toMutableList()
        applyAdvancedAudioWiring(audioArgs, cfg)
        args += audioArgs
        if (
            audioPlan.needShortest ||
            (audioMode == "replace" && cfg.padAudioToVideo && !audioCodec.equals("copy", ignoreCase = true))
        ) {
            args += "-shortest"
        }

        // 4. Metadata bersih & faststart
        appendMetadataAndTitle(args, cfg)
        if (isMp4Family) {
            appendMp4Movflags(args, cfg.mp4MovflagsMode)
        }

        args += request.outputPath

        val finalStage = if (passes.isEmpty()) "encoding" else "pass2"
        passes += FfmpegPass(finalStage, args)
        return AeroshiResult.Ok(passes)
    }

    private fun appendMetadataAndTitle(args: MutableList<String>, cfg: PresetConfig) {
        if (cfg.stripMetadata) {
            args += listOf("-map_metadata", "-1", "-map_chapters", "-1")
        }
        cfg.title?.trim()?.takeIf { it.isNotEmpty() }?.let {
            args += listOf("-metadata", "title=$it")
        }
    }
}

// --- MediaCodec encoder builder (port 1:1 mediacodec.rs) ---

enum class MediaCodecKind(
    val ffmpegEncoder: String,
    val softwareFallback: String,
) {
    H264("h264_mediacodec", "h264"),
    HEVC("hevc_mediacodec", "h265"),
    AV1("av1_mediacodec", "av1"),
    VP9("vp9_mediacodec", "vp9");

    companion object {
        fun parse(raw: String): MediaCodecKind? = when (raw.trim().lowercase(Locale.ROOT)) {
            "h264_mediacodec", "avc_mediacodec" -> H264
            "hevc_mediacodec", "h265_mediacodec" -> HEVC
            "av1_mediacodec" -> AV1
            "vp9_mediacodec" -> VP9
            else -> null
        }
    }
}

data class MediaCodecOptions(
    val codec: MediaCodecKind,
    val bitrateKbps: Int? = null,
    val crfHint: Int? = null,
    val shortSide: Int? = null,
    val pixFmt: String? = null,
    val gopSize: Int? = null,
    val fpsHint: Int? = null,
    val tuneProfile: String? = null,
    val rateControl: RateControlMode = RateControlMode.VBR,
    val tagHvc1: Boolean = false,
    val advanced: VideoAdvancedConfig? = null,
)

private val VALID_MEDIACODEC_PIX_FMTS = setOf("nv12", "yuv420p", "p010le", "yuv420p10le")

private fun estimateBitrateKbps(
    codec: MediaCodecKind,
    shortSide: Int?,
    crfHint: Int?,
    fpsHint: Int?,
): Int {
    val base1080p = when (codec) {
        MediaCodecKind.H264 -> 8000.0
        MediaCodecKind.HEVC -> 5500.0
        MediaCodecKind.VP9 -> 5500.0
        MediaCodecKind.AV1 -> 4500.0
    }

    val resScale = when {
        shortSide == null -> 1.0
        shortSide in 1..360 -> 0.18
        shortSide in 361..540 -> 0.35
        shortSide in 541..720 -> 0.58
        shortSide in 721..1080 -> 1.0
        shortSide in 1081..1440 -> 1.75
        else -> 3.0
    }

    val crfScale = if (crfHint != null) {
        val delta = (25.0 - crfHint.toDouble()).coerceIn(-15.0, 12.0)
        (1.0 + delta * 0.06).coerceIn(0.35, 2.0)
    } else {
        1.0
    }

    val fps = (fpsHint ?: 30).coerceAtLeast(1).toDouble()
    val fpsScale = (fps / 30.0).pow(0.65).coerceIn(0.12, 3.8)

    return (base1080p * resScale * crfScale * fpsScale).roundToInt().coerceIn(100, 80_000)
}

fun buildMediaCodecArgs(opts: MediaCodecOptions): Result<List<String>> {
    val pixFmt = opts.pixFmt?.trim()?.takeIf { it.isNotEmpty() } ?: "nv12"
    if (pixFmt !in VALID_MEDIACODEC_PIX_FMTS) {
        return Result.failure(
            IllegalArgumentException(
                "pix_fmt '$pixFmt' belum didukung untuk MediaCodec (gunakan nv12, yuv420p, p010le, atau yuv420p10le).",
            ),
        )
    }

    // Mode CRF diarahkan ke VBR + estimasi bitrate karena banyak SoC Android menolak CQ
    val baseMode = if (opts.rateControl == RateControlMode.CBR) "cbr" else "vbr"
    val mode = opts.advanced?.resolveMediaCodecBitrateMode(baseMode) ?: baseMode

    val bitrateKbps = opts.bitrateKbps?.takeIf { it > 0 }?.coerceIn(50, 150_000)
        ?: estimateBitrateKbps(opts.codec, opts.shortSide, opts.crfHint, opts.fpsHint)

    val (defaultGop, _) = TuneProfile.from(opts.tuneProfile).defaultGop(opts.fpsHint)
    val gop = opts.advanced?.filter?.gopSize?.takeIf { it > 0 }
        ?: opts.gopSize?.takeIf { it > 0 }
        ?: defaultGop

    val args = mutableListOf(
        "-c:v", opts.codec.ffmpegEncoder,
        // Wajib 1 biar jalan lewat NDK AMediaCodec tanpa butuh JavaVM dari ProcessBuilder
        "-ndk_codec", "1",
        "-pix_fmt", pixFmt,
        "-bitrate_mode", mode,
        "-b:v", "${bitrateKbps}k",
        "-g", gop.toString(),
    )

    val tagHvc1 = opts.advanced?.resolveMediaCodecHvc1Tag(opts.tagHvc1) ?: opts.tagHvc1
    if (opts.codec == MediaCodecKind.HEVC && tagHvc1) {
        args += listOf("-tag:v", "hvc1")
    }

    return Result.success(args)
}
