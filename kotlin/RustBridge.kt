package com.scott.aeroshi

import android.content.Context
import org.json.JSONObject
import java.io.File

interface ProgressListener {
    fun onProgress(payloadJson: String)
}

data class BridgeResult<T>(
    val ok: Boolean,
    val code: String,
    val data: T? = null,
    val detail: String? = null
)

data class MediaProbe(
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val fps: Double,
    val videoCodec: String,
    val audioCodec: String?,
    val colorRange: String?,
    val sizeBytes: Long,
    val hasAlpha: Boolean = false
) {
    companion object {
        fun fromJson(obj: JSONObject): MediaProbe = MediaProbe(
            durationMs = obj.optLong("duration_ms", 0L),
            width = obj.optInt("width", 0),
            height = obj.optInt("height", 0),
            fps = obj.optDouble("fps", 0.0),
            videoCodec = obj.optString("video_codec", "unknown"),
            audioCodec = obj.optNullableString("audio_codec"),
            colorRange = obj.optNullableString("color_range"),
            sizeBytes = obj.optLong("size_bytes", 0L),
            hasAlpha = obj.optBoolean("has_alpha", false)
        )
    }
}

data class ProgressEvent(
    val stage: String,
    val frame: Long,
    val fps: Double,
    val timeMs: Long,
    val percent: Double,
    val speed: String,
    val sizeBytes: Long
) {
    companion object {
        fun fromJson(raw: String): ProgressEvent? = runCatching {
            val obj = JSONObject(raw)
            ProgressEvent(
                stage = obj.optString("stage", "encoding"),
                frame = obj.optLong("frame", 0L),
                fps = obj.optDouble("fps", 0.0),
                timeMs = obj.optLong("time_ms", 0L),
                percent = obj.optDouble("percent", 0.0),
                speed = obj.optString("speed", "0x"),
                sizeBytes = obj.optLong("size_bytes", 0L)
            )
        }.getOrNull()
    }
}

/**
 * Sama persis dengan `PresetConfig` di `rust/lib.rs`.
 * Objek ini bisa langsung di-serialize ke `context.filesDir/user_presets.json`.
 */
data class PresetConfig(
    val name: String = "Default H.265",
    val jobMode: String = "video",            // "video" | "audio" | "image"
    val videoCodec: String = "h265",          // "copy" | "h264" | "h265" | "av1" | "vp9" | "*_mediacodec"
    val rateControl: String = "crf",          // "crf" | "vbr" | "cbr"
    val crf: Int? = 26,
    val videoBitrateKbps: Int? = null,        // wajib untuk VBR/CBR software
    val encoderPreset: String? = "slow",
    val pixFmt: String? = "yuv420p",          // "yuv420p" | "yuv420p10le" | "nv12" | "p010le"
    val gopSize: Int? = null,                 // null / 0 = auto (detik preset × FPS)
    val keyintMin: Int? = null,               // null / 0 = auto (detik preset × FPS)
    val shortSide: Int? = null,               // 144..2160, null = Asli               // 144..2160, null = Asli
    val width: Int? = null,
    val height: Int? = null,
    val targetFps: Int? = null,               // null / 0 = ikut FPS asli
    val useMinterpolate: Boolean = false,
    val fixCfrSetpts: Boolean = false,        // setpts=N/(FPS*TB) + -fps_mode cfr
    val colorBt709: Boolean = true,
    val colorRange: String = "tv",            // "keep" | "tv" | "pc"
    val paramsEnabled: Boolean = false,
    val tuneProfile: String? = "signature",   // "signature" | "balanced" | "fast" | "screen" | "archive" | "anime" | "cinematic" | "game" | "custom"
    val customParams: String? = null,
    val audioMode: String = "encode",         // "copy" | "encode" | "replace" | "mute"
    val audioCodec: String = "libfdk_aac",    // "copy" | "aac" | "libfdk_aac" | "libfdk_xhe_aac" | "libopus"
    val audioBitrateKbps: Int? = 128,
    val sampleRate: Int? = 48000,
    val useSoxr: Boolean = true,
    val enableEq: Boolean = false,
    val audioVbrMode: String? = null,
    val audioTuneProfile: String? = "signature",
    val audioCustomParams: String? = null,
    val padAudioToVideo: Boolean = false,
    val twoPass: Boolean = false,
    val imageCodec: String = "webp",          // "avif" | "webp" | "jpg" | "png"
    val imageQuality: Int? = null,            // 0..100, null = default codec / preset
    val imageEffort: Int? = null,             // AVIF cpu-used 0..8, WebP/PNG compression_level
    val imageScaleAlgo: String? = "lanczos",
    val imageBitDepth: Int? = null,           // 8 | 10 (khusus AVIF)
    val imageChroma: String? = null,          // "420" | "422" | "444"
    val imageLossless: Boolean = false,
    val imageKeepAlpha: Boolean = true,
    val imageBgColor: String? = "#FFFFFF",
    val imageParamsEnabled: Boolean = false,
    val imageTuneProfile: String? = "signature",
    val imageCustomParams: String? = null,
    val stripMetadata: Boolean = true,
    val title: String? = null,
    val outputExt: String? = null,
    val sourcePreset: String? = null
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("name", name)
        put("job_mode", jobMode)
        put("video_codec", videoCodec)
        put("rate_control", rateControl)
        put("crf", crf ?: JSONObject.NULL)
        put("video_bitrate_kbps", videoBitrateKbps ?: JSONObject.NULL)
        put("encoder_preset", encoderPreset ?: JSONObject.NULL)
        put("pix_fmt", pixFmt ?: JSONObject.NULL)
        put("gop_size", gopSize ?: JSONObject.NULL)
        put("keyint_min", keyintMin ?: JSONObject.NULL)
        put("short_side", shortSide ?: JSONObject.NULL)
        put("width", width ?: JSONObject.NULL)
        put("height", height ?: JSONObject.NULL)
        put("target_fps", targetFps ?: JSONObject.NULL)
        put("use_minterpolate", useMinterpolate)
        put("fix_cfr_setpts", fixCfrSetpts)
        put("color_bt709", colorBt709)
        put("color_range", colorRange)
        put("params_enabled", paramsEnabled)
        put("tune_profile", tuneProfile ?: JSONObject.NULL)
        put("custom_params", customParams ?: JSONObject.NULL)
        put("audio_mode", audioMode)
        put("audio_codec", audioCodec)
        put("audio_bitrate_kbps", audioBitrateKbps ?: JSONObject.NULL)
        put("sample_rate", sampleRate ?: JSONObject.NULL)
        put("use_soxr", useSoxr)
        put("enable_eq", enableEq)
        put("audio_vbr_mode", audioVbrMode ?: JSONObject.NULL)
        put("audio_tune_profile", audioTuneProfile ?: JSONObject.NULL)
        put("audio_custom_params", audioCustomParams ?: JSONObject.NULL)
        put("pad_audio_to_video", padAudioToVideo)
        put("two_pass", twoPass)
        put("image_codec", imageCodec)
        put("image_quality", imageQuality ?: JSONObject.NULL)
        put("image_effort", imageEffort ?: JSONObject.NULL)
        put("image_scale_algo", imageScaleAlgo ?: JSONObject.NULL)
        put("image_bit_depth", imageBitDepth ?: JSONObject.NULL)
        put("image_chroma", imageChroma ?: JSONObject.NULL)
        put("image_lossless", imageLossless)
        put("image_keep_alpha", imageKeepAlpha)
        put("image_bg_color", imageBgColor ?: JSONObject.NULL)
        put("image_params_enabled", imageParamsEnabled)
        put("image_tune_profile", imageTuneProfile ?: JSONObject.NULL)
        put("image_custom_params", imageCustomParams ?: JSONObject.NULL)
        put("strip_metadata", stripMetadata)
        put("title", title ?: JSONObject.NULL)
        put("output_ext", outputExt ?: JSONObject.NULL)
        put("source_preset", sourcePreset ?: JSONObject.NULL)
    }

    fun toExportJson(): JSONObject = toJson().apply {
        remove("title")
    }
  
    companion object {
        fun fromJson(obj: JSONObject): PresetConfig = PresetConfig(
            name = obj.optString("name", "Default H.265"),
            jobMode = obj.optString("job_mode", "video"),
            videoCodec = obj.optString("video_codec", "h265"),
            rateControl = obj.optNullableString("rate_control") ?: "crf",
            crf = obj.optNullableInt("crf"),
            videoBitrateKbps = obj.optNullableInt("video_bitrate_kbps"),
            encoderPreset = if (!obj.has("encoder_preset")) "slow" else obj.optNullableString("encoder_preset"),
            pixFmt = obj.optNullableString("pix_fmt") ?: "yuv420p",
            gopSize = obj.optNullableInt("gop_size"),
            keyintMin = obj.optNullableInt("keyint_min"),
            shortSide = obj.optNullableInt("short_side"),
            width = obj.optNullableInt("width"),
            height = obj.optNullableInt("height"),
            targetFps = obj.optNullableInt("target_fps"),
            useMinterpolate = obj.optBoolean("use_minterpolate", false),
            fixCfrSetpts = obj.optBoolean("fix_cfr_setpts", false),
            colorBt709 = obj.optBoolean("color_bt709", true),
            colorRange = obj.optString("color_range", "tv"),
            paramsEnabled = obj.optBoolean("params_enabled", false),
            tuneProfile = obj.optNullableString("tune_profile") ?: "signature",
            customParams = obj.optNullableString("custom_params"),
            audioMode = obj.optString("audio_mode", "encode"),
            audioCodec = obj.optString("audio_codec", "libfdk_aac"),
            audioBitrateKbps = obj.optNullableInt("audio_bitrate_kbps"),
            sampleRate = obj.optNullableInt("sample_rate"),
            useSoxr = obj.optBoolean("use_soxr", true),
            enableEq = obj.optBoolean("enable_eq", false),
            audioVbrMode = obj.optNullableString("audio_vbr_mode"),
            audioTuneProfile = obj.optNullableString("audio_tune_profile") ?: "signature",
            audioCustomParams = obj.optNullableString("audio_custom_params"),
            padAudioToVideo = obj.optBoolean("pad_audio_to_video", false),
            twoPass = obj.optBoolean("two_pass", false),
            imageCodec = obj.optString("image_codec", "webp"),
            imageQuality = obj.optNullableInt("image_quality"),
            imageEffort = obj.optNullableInt("image_effort"),
            imageScaleAlgo = obj.optNullableString("image_scale_algo") ?: "lanczos",
            imageBitDepth = obj.optNullableInt("image_bit_depth"),
            imageChroma = obj.optNullableString("image_chroma"),
            imageLossless = obj.optBoolean("image_lossless", false),
            imageKeepAlpha = obj.optBoolean("image_keep_alpha", true),
            imageBgColor = obj.optNullableString("image_bg_color") ?: "#FFFFFF",
            imageParamsEnabled = obj.optBoolean("image_params_enabled", false),
            imageTuneProfile = obj.optNullableString("image_tune_profile") ?: "signature",
            imageCustomParams = obj.optNullableString("image_custom_params"),
            stripMetadata = obj.optBoolean("strip_metadata", true),
            title = obj.optNullableString("title"),
            outputExt = obj.optNullableString("output_ext"),
            sourcePreset = obj.optNullableString("source_preset")
        )
    }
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
    val preset: PresetConfig
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("input_path", inputPath)
        put("output_path", outputPath)
        put("temp_dir", tempDir)
        put("audio_source_path", audioSourcePath ?: JSONObject.NULL)
        put("duration_ms", durationMs ?: JSONObject.NULL)
        put("source_fps", sourceFps?.takeIf { it.isFinite() && it > 0.0 } ?: JSONObject.NULL)
        put("input_has_alpha", inputHasAlpha ?: JSONObject.NULL)
        put("hw_decoder_codec", hwDecoderCodec ?: JSONObject.NULL)
        put("preset", preset.toJson())
    }
}

object RustBridge {
    init {
        System.loadLibrary("core")
    }

    private external fun initLogger()
    private external fun probeVideo(ffmpegPath: String, inputPath: String): String
    private external fun startCompression(
        configJson: String,
        ffmpegPath: String,
        callback: ProgressListener
    ): String
    private external fun cancelCompression(): Boolean

    fun init() {
        initLogger()
    }

    fun resolveFfmpegPath(context: Context): String =
        File(context.applicationInfo.nativeLibraryDir, "libffmpeg.so").absolutePath

    /** Panggil dari background thread (mis. Dispatchers.IO), jangan dari main thread. */
    fun probe(context: Context, inputPath: String): BridgeResult<MediaProbe> {
        val raw = probeVideo(resolveFfmpegPath(context), inputPath)
        return parseResponse(raw) { obj ->
            obj.optJSONObject("data")?.let(MediaProbe::fromJson)
        }
    }

    /** Panggil dari background thread (mis. Dispatchers.IO), jangan dari main thread. */
    fun compress(
        context: Context,
        request: JobRequest,
        onProgress: (ProgressEvent) -> Unit
    ): BridgeResult<String> {
        val listener = object : ProgressListener {
            override fun onProgress(payloadJson: String) {
                try {
                    ProgressEvent.fromJson(payloadJson)?.let(onProgress)
                } catch (_: Throwable) { }
            }
        }
        val raw = startCompression(
            configJson = request.toJson().toString(),
            ffmpegPath = resolveFfmpegPath(context),
            callback = listener
        )
        return parseResponse(raw) { obj ->
            obj.optNullableString("data")
        }
    }

    fun cancel(): Boolean = cancelCompression()

    private fun <T> parseResponse(
        raw: String,
        decodeData: (JSONObject) -> T?
    ): BridgeResult<T> = runCatching {
        val obj = JSONObject(raw)
        val ok = obj.optBoolean("ok", false)
        BridgeResult(
            ok = ok,
            code = obj.optString("code", if (ok) "OK" else "ERR_UNKNOWN"),
            data = if (ok) decodeData(obj) else null,
            detail = obj.optNullableString("detail")
        )
    }.getOrElse { e ->
        BridgeResult(ok = false, code = "ERR_INVALID_RESPONSE", detail = e.message)
    }
}

// Helper kecil supaya nilai JSON null nggak berubah jadi string "null" di Android.
private fun JSONObject.optNullableString(key: String): String? =
    if (!has(key) || isNull(key)) null else optString(key)

private fun JSONObject.optNullableInt(key: String): Int? =
    if (!has(key) || isNull(key)) null else optInt(key)
