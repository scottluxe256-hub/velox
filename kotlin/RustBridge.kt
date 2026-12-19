package com.scott.velox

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
    val sizeBytes: Long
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
            sizeBytes = obj.optLong("size_bytes", 0L)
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
    val videoCodec: String = "h265",          // "copy" | "h264" | "h265" | "av1"
    val crf: Int? = 25,
    val encoderPreset: String? = "slow",
    val width: Int? = null,
    val height: Int? = null,
    val targetFps: Int? = null,
    val useMinterpolate: Boolean = false,
    val colorBt709: Boolean = true,
    val colorRange: String = "tv",            // "keep" | "tv" | "pc"
    val audioMode: String = "encode",         // "copy" | "encode" | "replace" | "mute"
    val audioCodec: String = "libfdk_aac",    // "copy" | "aac" | "libfdk_aac" | "libfdk_xhe_aac" | "libopus"
    val audioBitrateKbps: Int? = 128,
    val sampleRate: Int? = 48000,
    val useSoxr: Boolean = true,
    val enableEq: Boolean = false,
    val twoPass: Boolean = false,
    val stripMetadata: Boolean = true,
    val title: String? = null
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("name", name)
        put("video_codec", videoCodec)
        put("crf", crf ?: JSONObject.NULL)
        put("encoder_preset", encoderPreset ?: JSONObject.NULL)
        put("width", width ?: JSONObject.NULL)
        put("height", height ?: JSONObject.NULL)
        put("target_fps", targetFps ?: JSONObject.NULL)
        put("use_minterpolate", useMinterpolate)
        put("color_bt709", colorBt709)
        put("color_range", colorRange)
        put("audio_mode", audioMode)
        put("audio_codec", audioCodec)
        put("audio_bitrate_kbps", audioBitrateKbps ?: JSONObject.NULL)
        put("sample_rate", sampleRate ?: JSONObject.NULL)
        put("use_soxr", useSoxr)
        put("enable_eq", enableEq)
        put("two_pass", twoPass)
        put("strip_metadata", stripMetadata)
        put("title", title ?: JSONObject.NULL)
    }

    companion object {
        fun fromJson(obj: JSONObject): PresetConfig = PresetConfig(
            name = obj.optString("name", "Default H.265"),
            videoCodec = obj.optString("video_codec", "h265"),
            crf = obj.optNullableInt("crf"),
            encoderPreset = obj.optNullableString("encoder_preset"),
            width = obj.optNullableInt("width"),
            height = obj.optNullableInt("height"),
            targetFps = obj.optNullableInt("target_fps"),
            useMinterpolate = obj.optBoolean("use_minterpolate", false),
            colorBt709 = obj.optBoolean("color_bt709", true),
            colorRange = obj.optString("color_range", "tv"),
            audioMode = obj.optString("audio_mode", "encode"),
            audioCodec = obj.optString("audio_codec", "libfdk_aac"),
            audioBitrateKbps = obj.optNullableInt("audio_bitrate_kbps"),
            sampleRate = obj.optNullableInt("sample_rate"),
            useSoxr = obj.optBoolean("use_soxr", true),
            enableEq = obj.optBoolean("enable_eq", false),
            twoPass = obj.optBoolean("two_pass", false),
            stripMetadata = obj.optBoolean("strip_metadata", true),
            title = obj.optNullableString("title")
        )
    }
}

data class JobRequest(
    val inputPath: String,
    val outputPath: String,
    val tempDir: String,
    val audioSourcePath: String? = null,
    val durationMs: Long? = null,
    val preset: PresetConfig
) {
    fun toJson(): JSONObject = JSONObject().apply {
        put("input_path", inputPath)
        put("output_path", outputPath)
        put("temp_dir", tempDir)
        put("audio_source_path", audioSourcePath ?: JSONObject.NULL)
        put("duration_ms", durationMs ?: JSONObject.NULL)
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
                runCatching {
                    ProgressEvent.fromJson(payloadJson)?.let(onProgress)
                }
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
