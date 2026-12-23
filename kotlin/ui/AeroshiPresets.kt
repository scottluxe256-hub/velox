package com.scott.aeroshi.ui

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Environment
import android.provider.OpenableColumns
import com.scott.aeroshi.JobRequest
import com.scott.aeroshi.MediaProbe
import com.scott.aeroshi.PresetConfig
import com.scott.aeroshi.RustBridge
import com.scott.aeroshi.logics.MediaCodecEvaluator
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.roundToInt
import kotlin.random.Random

enum class PresetIconKey {
    SIGNATURE,
    BALANCED,
    FAST,
    SCREEN,
    ARCHIVE,
    ANIME,
    CINEMATIC,
    GAME,
}

data class VideoPresetTemplate(
    val id: String,
    val title: String,
    val subtitle: String,
    val iconKey: PresetIconKey,
    val speedLabel: String,
    val speedBars: Int, // 1 = Slow, 2 = Medium, 3 = Fast
    val videoCodec: String, // "h265" | "h264" | "av1" | "vp9" | "copy"
    val crf: Int,
    val encoderPreset: String,
    val pixFmt: String, // "yuv420p" | "yuv420p10le"
    val outputExt: String, // "mp4" | "mkv"
    val audioCodec: String = "libfdk_aac",
    val audioBitrateKbps: Int = 128,
    val tuneProfile: String,
    val paramsEnabled: Boolean = true,
    val colorRange: String = "tv",
    val rateControl: String = "crf", // "crf" | "vbr" | "cbr"
    val videoBitrateKbps: Int? = null,
    val gopSize: Int? = null,        // null = auto (detik preset × FPS di Rust)
    val keyintMin: Int? = null,      // null = auto (detik preset × FPS di Rust)
) {
    val codecLabel: String
        get() = formatCodecLabel(videoCodec)

    val crfBadgeText: String
        get() = when (rateControl.lowercase(Locale.ROOT)) {
            "vbr" -> if (videoBitrateKbps != null) "VBR ${videoBitrateKbps}k" else "VBR"
            "cbr" -> if (videoBitrateKbps != null) "CBR ${videoBitrateKbps}k" else "CBR"
            else -> "CRF $crf"
        }

    val exportSublabel: String
        get() = "$codecLabel · $crfBadgeText"

    fun toPresetConfig(
        paramsEnabledOverride: Boolean = paramsEnabled,
        customParamsOverride: String? = null,
        rateControlOverride: String = rateControl,
        videoBitrateKbpsOverride: Int? = videoBitrateKbps,
        gopSizeOverride: Int? = gopSize,
        keyintMinOverride: Int? = keyintMin,
    ): PresetConfig = PresetConfig(
        name = title,
        jobMode = "video",
        videoCodec = videoCodec,
        rateControl = rateControlOverride,
        crf = crf,
        videoBitrateKbps = videoBitrateKbpsOverride,
        encoderPreset = encoderPreset,
        pixFmt = pixFmt,
        gopSize = gopSizeOverride,
        keyintMin = keyintMinOverride,
        shortSide = null,
        width = null,
        height = null,
        targetFps = null,
        useMinterpolate = false,
        fixCfrSetpts = false,
        colorBt709 = true,
        colorRange = colorRange,
        paramsEnabled = paramsEnabledOverride,
        tuneProfile = tuneProfile,
        customParams = customParamsOverride,
        audioMode = "encode",
        audioCodec = audioCodec,
        audioBitrateKbps = audioBitrateKbps,
        sampleRate = 48000,
        useSoxr = true,
        enableEq = false,
        audioVbrMode = null,
        audioTuneProfile = "signature",
        audioCustomParams = null,
        padAudioToVideo = false,
        twoPass = false,
        stripMetadata = true,
        title = null,
    )
}

/**
 * 8 Preset Opsi B — selaras dengan tuneProfile di x265_params.rs, x264_params.rs,
 * svtav1_params.rs, dan vp9_params.rs. Default index 0 = Signature (H.265).
 */
val AEROSHI_VIDEO_PRESETS: List<VideoPresetTemplate> = listOf(
    VideoPresetTemplate(
        id = "signature",
        title = "Signature",
        subtitle = "Sharp detail and clean edges for daily edits.",
        iconKey = PresetIconKey.SIGNATURE,
        speedLabel = "Medium",
        speedBars = 2,
        videoCodec = "h265",
        crf = 25,
        encoderPreset = "medium",
        pixFmt = "yuv420p",
        outputExt = "mp4",
        tuneProfile = "signature",
    ),
    VideoPresetTemplate(
        id = "balanced",
        title = "Balanced",
        subtitle = "Reliable quality for vlogs and daily sharing.",
        iconKey = PresetIconKey.BALANCED,
        speedLabel = "Medium",
        speedBars = 2,
        videoCodec = "h265",
        crf = 26,
        encoderPreset = "fast",
        pixFmt = "yuv420p",
        outputExt = "mp4",
        tuneProfile = "balanced",
    ),
    VideoPresetTemplate(
        id = "fast",
        title = "Fast",
        subtitle = "Quick mobile encode that keeps thermals cool.",
        iconKey = PresetIconKey.FAST,
        speedLabel = "Fast",
        speedBars = 3,
        videoCodec = "h264",
        crf = 23,
        encoderPreset = "veryfast",
        pixFmt = "yuv420p",
        outputExt = "mp4",
        tuneProfile = "fast",
    ),
    VideoPresetTemplate(
        id = "screen",
        title = "Screen",
        subtitle = "Crisp UI text and thin 1px lines without halo.",
        iconKey = PresetIconKey.SCREEN,
        speedLabel = "Fast",
        speedBars = 3,
        videoCodec = "h264",
        crf = 21,
        encoderPreset = "fast",
        pixFmt = "yuv420p",
        outputExt = "mp4",
        tuneProfile = "screen",
    ),
    VideoPresetTemplate(
        id = "archive",
        title = "Archive",
        subtitle = "Tightest AV1 10-bit ratio for long-term backup.",
        iconKey = PresetIconKey.ARCHIVE,
        speedLabel = "Slow",
        speedBars = 1,
        videoCodec = "av1",
        crf = 36,
        encoderPreset = "4",
        pixFmt = "yuv420p10le",
        outputExt = "mp4",
        tuneProfile = "archive",
    ),
    VideoPresetTemplate(
        id = "anime",
        title = "Anime",
        subtitle = "Clean flat cel colors and low banding.",
        iconKey = PresetIconKey.ANIME,
        speedLabel = "Slow",
        speedBars = 1,
        videoCodec = "h265",
        crf = 24,
        encoderPreset = "slow",
        pixFmt = "yuv420p10le",
        outputExt = "mp4",
        tuneProfile = "anime",
    ),
    VideoPresetTemplate(
        id = "cinematic",
        title = "Cinematic",
        subtitle = "Preserves shadows and subtle texture in 10-bit.",
        iconKey = PresetIconKey.CINEMATIC,
        speedLabel = "Slow",
        speedBars = 1,
        videoCodec = "av1",
        crf = 32,
        encoderPreset = "5",
        pixFmt = "yuv420p10le",
        outputExt = "mp4",
        tuneProfile = "cinematic",
    ),
    VideoPresetTemplate(
        id = "game",
        title = "Game",
        subtitle = "Holds complex high-motion scenes via VP9 CQ.",
        iconKey = PresetIconKey.GAME,
        speedLabel = "Medium",
        speedBars = 2,
        videoCodec = "vp9",
        crf = 31,
        encoderPreset = "4",
        pixFmt = "yuv420p",
        outputExt = "mkv",
        audioCodec = "libopus",
        audioBitrateKbps = 128,
        tuneProfile = "game",
    ),
)

data class PickedVideo(
    val displayName: String,
    val localPath: String,
    val probe: MediaProbe,
    val thumbnail: Bitmap?,
    val usedFallbackProbe: Boolean,
) {
    val metaLine: String
        get() {
            val parts = buildList {
                if (probe.width > 0 && probe.height > 0) {
                    add("${probe.width}×${probe.height}")
                }
                if (probe.fps > 0.0) {
                    val rounded = probe.fps.roundToInt()
                    val fpsLabel = if (kotlin.math.abs(probe.fps - rounded) < 0.1) {
                        "${rounded}fps"
                    } else {
                        String.format(Locale.US, "%.2ffps", probe.fps)
                    }
                    add(fpsLabel)
                }
                if (probe.videoCodec.isNotBlank() && probe.videoCodec != "unknown") {
                    add(formatCodecLabel(probe.videoCodec))
                }
                if (probe.sizeBytes > 0L) {
                    add(formatFileSize(probe.sizeBytes))
                }
            }
            return if (parts.isEmpty()) "Ready to compress" else parts.joinToString(" · ")
        }
}

data class PickedAudio(
    val displayName: String,
    val localPath: String,
    val codec: String,
    val sampleRateHz: Int,
    val channels: Int,
    val durationMs: Long,
    val sizeBytes: Long,
    val fromVideoContainer: Boolean,
) {
    val metaLine: String
        get() {
            val parts = buildList {
                if (codec.isNotBlank() && codec != "unknown") {
                    add(formatAudioCodecLabel(codec))
                }
                if (sampleRateHz > 0) {
                    val khz = if (sampleRateHz % 1000 == 0) {
                        "${sampleRateHz / 1000} kHz"
                    } else {
                        String.format(Locale.US, "%.1f kHz", sampleRateHz / 1000.0)
                    }
                    add(khz)
                }
                if (durationMs > 0L) {
                    add(formatDurationMs(durationMs))
                }
                if (sizeBytes > 0L) {
                    add(formatFileSize(sizeBytes))
                }
            }
            return if (parts.isEmpty()) "Audio ready" else parts.joinToString(" · ")
        }
}

object AeroshiMediaHelper {
    private const val USER_PRESETS_FILE = "user_presets.json"

    fun isFfmpegBundled(context: Context): Boolean =
        File(RustBridge.resolveFfmpegPath(context)).isFile

        fun buildJobRequest(
        context: Context,
        video: PickedVideo,
        preset: VideoPresetTemplate,
        paramsEnabled: Boolean = preset.paramsEnabled,
    ): Pair<JobRequest, File> = buildJobRequest(
        context = context,
        video = video,
        presetConfig = preset.toPresetConfig(paramsEnabledOverride = paramsEnabled),
        outputExt = preset.outputExt,
        audioSourcePath = null,
    )
    fun buildJobRequest(
        context: Context,
        video: PickedVideo,
        presetConfig: PresetConfig,
        outputExt: String,
        audioSourcePath: String? = null,
    ): Pair<JobRequest, File> {
        val safeExt = outputExt.trim().trimStart('.').lowercase(Locale.ROOT).ifBlank { "mp4" }
        val outputFile = buildOutputFile(context, safeExt)
        val tempDir = File(context.cacheDir, "aeroshi_tmp").apply { mkdirs() }
        val codecReport = MediaCodecEvaluator.evaluate(context)
        val hwDecoder = if (presetConfig.videoCodec.equals("copy", ignoreCase = true)) {
            null
        } else {
            codecReport.resolveHwDecoderFor(video.probe)
        }
        val request = JobRequest(
            inputPath = video.localPath,
            outputPath = outputFile.absolutePath,
            tempDir = tempDir.absolutePath,
            audioSourcePath = audioSourcePath,
            durationMs = video.probe.durationMs.takeIf { it > 0L },
            sourceFps = video.probe.fps.takeIf { it.isFinite() && it > 0.0 },
            inputHasAlpha = video.probe.hasAlpha,
            hwDecoderCodec = hwDecoder,
            preset = presetConfig,
        )
        return request to outputFile
    }

    /** Disimpan di folder terpisah (`aeroshi_audio_input`) agar nggak terhapus saat ganti video utama. */
    fun importAndProbeAudio(context: Context, uri: Uri): Result<PickedAudio> = runCatching {
        val (displayName, reportedSize) = queryDisplayNameAndSize(context, uri)
        val ext = displayName.substringAfterLast('.', missingDelimiterValue = "m4a")
            .lowercase(Locale.ROOT)
            .filter { it.isLetterOrDigit() }
            .ifBlank { "m4a" }

        val audioDir = File(context.cacheDir, "aeroshi_audio_input").apply {
            if (isDirectory) listFiles()?.forEach { it.delete() } else mkdirs()
        }
        val destFile = File(audioDir, "audio_source.$ext")
        val inputStream = context.contentResolver.openInputStream(uri)
            ?: error("Unable to open selected audio file.")
        inputStream.use { src ->
            destFile.outputStream().use { dst -> src.copyTo(dst) }
        }
        val actualSize = destFile.length().takeIf { it > 0L } ?: reportedSize

        val rustProbe = if (isFfmpegBundled(context)) {
            runCatching { RustBridge.probe(context, destFile.absolutePath) }.getOrNull()
        } else {
            null
        }
        val extractorHints = readAudioTrackDetails(destFile.absolutePath)
        val retrieverInfo = readAudioRetrieverInfo(destFile.absolutePath)

        val audioCodec = rustProbe?.data?.audioCodec?.takeIf { it.isNotBlank() }
            ?: extractorHints.audioCodec
            ?: if (retrieverInfo.hasAudio) "audio" else null

        if (audioCodec == null) {
            destFile.delete()
            error("Selected file has no audio track.")
        }

        val durationMs = rustProbe?.data?.durationMs?.takeIf { it > 0L }
            ?: extractorHints.durationMs.takeIf { it > 0L }
            ?: retrieverInfo.durationMs

        val fromVideo = extractorHints.hasVideo ||
            (rustProbe?.data?.width ?: 0) > 0 ||
            ext in setOf("mp4", "mkv", "mov", "m4v", "webm", "avi")

        PickedAudio(
            displayName = displayName,
            localPath = destFile.absolutePath,
            codec = audioCodec,
            sampleRateHz = extractorHints.sampleRateHz,
            channels = extractorHints.channels,
            durationMs = durationMs,
            sizeBytes = actualSize,
            fromVideoContainer = fromVideo,
        )
    }

    private data class AudioTrackDetails(
        val audioCodec: String? = null,
        val sampleRateHz: Int = 0,
        val channels: Int = 0,
        val durationMs: Long = 0L,
        val hasVideo: Boolean = false,
    )

    private fun readAudioTrackDetails(path: String): AudioTrackDetails {
        val extractor = MediaExtractor()
        var audioCodec: String? = null
        var sampleRate = 0
        var channels = 0
        var durationMs = 0L
        var hasVideo = false
        try {
            extractor.setDataSource(path)
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty().lowercase(Locale.ROOT)
                if (mime.startsWith("video/")) {
                    hasVideo = true
                } else if (mime.startsWith("audio/") && audioCodec == null) {
                    audioCodec = mimeToAudioCodecName(mime)
                    if (format.containsKey(MediaFormat.KEY_SAMPLE_RATE)) {
                        sampleRate = format.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    }
                    if (format.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) {
                        channels = format.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    }
                    if (format.containsKey(MediaFormat.KEY_DURATION)) {
                        durationMs = format.getLong(MediaFormat.KEY_DURATION) / 1000L
                    }
                }
            }
        } catch (_: Throwable) {
            // Biarkan fallback retriever/FFmpeg
        } finally {
            runCatching { extractor.release() }
        }
        return AudioTrackDetails(audioCodec, sampleRate, channels, durationMs, hasVideo)
    }

    private data class AudioRetrieverInfo(
        val hasAudio: Boolean = false,
        val durationMs: Long = 0L,
    )

    private fun readAudioRetrieverInfo(path: String): AudioRetrieverInfo {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(path)
            val hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            AudioRetrieverInfo(hasAudio, durationMs)
        } catch (_: Throwable) {
            AudioRetrieverInfo()
        } finally {
            runCatching { retriever.release() }
        }
    }

    private fun mimeToAudioCodecName(mime: String): String = when {
        mime.contains("mp4a") -> "aac"
        mime.contains("opus") -> "opus"
        mime.contains("mpeg") -> "mp3"
        mime.contains("flac") -> "flac"
        mime.contains("alac") -> "alac"
        mime.contains("eac3") -> "eac3"
        mime.contains("ac3") -> "ac3"
        mime.contains("vorbis") -> "vorbis"
        mime.contains("raw") -> "pcm"
        else -> mime.substringAfter('/').ifBlank { "audio" }
    }

    fun buildOutputFile(context: Context, ext: String): File {
        val base = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir
        val outDir = File(base, "Aeroshi").apply { mkdirs() }
        val dateStamp = SimpleDateFormat("ddMMMyyyy", Locale.ENGLISH).format(Date())
        val uniqueId = Random.nextInt(100_000, 1_000_000)
        return File(outDir, "Aeroshi_${dateStamp}_${uniqueId}.$ext")
    }

    fun saveLastVideoPreset(context: Context, preset: PresetConfig) {
        runCatching {
            val file = File(context.filesDir, USER_PRESETS_FILE)
            val root = if (file.isFile) {
                runCatching { JSONObject(file.readText()) }.getOrElse { JSONObject() }
            } else {
                JSONObject()
            }
            root.put("last_video_preset", preset.toJson())
            file.writeText(root.toString())
        }
    }

    fun importAndProbeVideo(context: Context, uri: Uri): Result<PickedVideo> = runCatching {
        val (displayName, reportedSize) = queryDisplayNameAndSize(context, uri)
        val ext = displayName.substringAfterLast('.', missingDelimiterValue = "mp4")
            .lowercase(Locale.ROOT)
            .filter { it.isLetterOrDigit() }
            .ifBlank { "mp4" }

        val inputDir = File(context.cacheDir, "aeroshi_input").apply {
            if (isDirectory) listFiles()?.forEach { it.delete() } else mkdirs()
        }
        val destFile = File(inputDir, "source.$ext")
        val inputStream = context.contentResolver.openInputStream(uri)
            ?: error("Unable to open selected video.")
        inputStream.use { src ->
            destFile.outputStream().use { dst -> src.copyTo(dst) }
        }
        val actualSize = destFile.length().takeIf { it > 0L } ?: reportedSize

        val rustProbe = if (isFfmpegBundled(context)) {
            runCatching { RustBridge.probe(context, destFile.absolutePath) }.getOrNull()
        } else {
            null
        }

        val fallback = extractFallbackInfo(destFile.absolutePath, actualSize)
        val finalProbe = if (rustProbe?.ok == true && rustProbe.data != null) {
            rustProbe.data
        } else {
            fallback.probe
        }

        PickedVideo(
            displayName = displayName,
            localPath = destFile.absolutePath,
            probe = finalProbe,
            thumbnail = fallback.thumbnail,
            usedFallbackProbe = rustProbe?.ok != true,
        )
    }

    private data class FallbackProbeResult(
        val probe: MediaProbe,
        val thumbnail: Bitmap?,
    )

    private fun extractFallbackInfo(path: String, sizeBytes: Long): FallbackProbeResult {
        val retriever = MediaMetadataRetriever()
        var durationMs = 0L
        var width = 0
        var height = 0
        var fps = 0.0
        var codec = "unknown"
        var audioCodec: String? = null
        var thumb: Bitmap? = null

        try {
            retriever.setDataSource(path)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)
                ?.toLongOrNull() ?: 0L
            val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)
                ?.toIntOrNull() ?: 0
            val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)
                ?.toIntOrNull() ?: 0
            val rotation = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)
                ?.toIntOrNull() ?: 0
            if (rotation == 90 || rotation == 270) {
                width = rawH
                height = rawW
            } else {
                width = rawW
                height = rawH
            }
            fps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)
                ?.toDoubleOrNull() ?: 0.0
            val hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO)
            if (hasAudio == "yes") audioCodec = "audio"

            val rawThumb = retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
            if (rawThumb != null) {
                val maxSide = 96
                val scale = maxSide.toFloat() / maxOf(rawThumb.width, rawThumb.height).coerceAtLeast(1)
                thumb = if (scale < 1f) {
                    Bitmap.createScaledBitmap(
                        rawThumb,
                        (rawThumb.width * scale).roundToInt().coerceAtLeast(1),
                        (rawThumb.height * scale).roundToInt().coerceAtLeast(1),
                        true,
                    )
                } else {
                    rawThumb
                }
            }
        } catch (_: Throwable) {
            // Biarkan fallback metadata minimal kalau container eksotis (mis. MKV/AV1)
        } finally {
            runCatching { retriever.release() }
        }

        val extractorInfo = readTrackHintsViaExtractor(path)
        if (fps <= 0.0 && extractorInfo.fps > 0.0) fps = extractorInfo.fps
        if (extractorInfo.videoCodec != null) codec = extractorInfo.videoCodec
        if (extractorInfo.audioCodec != null) audioCodec = extractorInfo.audioCodec
        if (width == 0 && extractorInfo.width > 0) width = extractorInfo.width
        if (height == 0 && extractorInfo.height > 0) height = extractorInfo.height

        return FallbackProbeResult(
            probe = MediaProbe(
                durationMs = durationMs,
                width = width,
                height = height,
                fps = fps,
                videoCodec = codec,
                audioCodec = audioCodec,
                colorRange = null,
                sizeBytes = sizeBytes,
                hasAlpha = false,
            ),
            thumbnail = thumb,
        )
    }

    private data class TrackHints(
        val width: Int = 0,
        val height: Int = 0,
        val fps: Double = 0.0,
        val videoCodec: String? = null,
        val audioCodec: String? = null,
    )

    private fun readTrackHintsViaExtractor(path: String): TrackHints {
        val extractor = MediaExtractor()
        var width = 0
        var height = 0
        var fps = 0.0
        var videoCodec: String? = null
        var audioCodec: String? = null
        try {
            extractor.setDataSource(path)
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME).orEmpty().lowercase(Locale.ROOT)
                if (mime.startsWith("video/") && videoCodec == null) {
                    videoCodec = mimeToCodecName(mime)
                    if (format.containsKey(MediaFormat.KEY_WIDTH)) {
                        width = format.getInteger(MediaFormat.KEY_WIDTH)
                    }
                    if (format.containsKey(MediaFormat.KEY_HEIGHT)) {
                        height = format.getInteger(MediaFormat.KEY_HEIGHT)
                    }
                    if (format.containsKey(MediaFormat.KEY_FRAME_RATE)) {
                        fps = format.getInteger(MediaFormat.KEY_FRAME_RATE).toDouble()
                    }
                } else if (mime.startsWith("audio/") && audioCodec == null) {
                    audioCodec = mimeToAudioCodecName(mime)
                }
            }
        } catch (_: Throwable) {
            // Abaikan jika MediaExtractor tidak mengenali container
        } finally {
            runCatching { extractor.release() }
        }
        return TrackHints(width, height, fps, videoCodec, audioCodec)
    }

    private fun mimeToCodecName(mime: String): String = when {
        mime.contains("hevc") -> "hevc"
        mime.contains("avc") -> "h264"
        mime.contains("av01") -> "av1"
        mime.contains("vp9") -> "vp9"
        mime.contains("vp8") -> "vp8"
        else -> mime.substringAfter('/').ifBlank { "unknown" }
    }

    private fun queryDisplayNameAndSize(context: Context, uri: Uri): Pair<String, Long> {
        var name = "video.mp4"
        var size = 0L
        runCatching {
            context.contentResolver.query(
                uri,
                arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE),
                null,
                null,
                null,
            )?.use { cursor ->
                if (cursor.moveToFirst()) {
                    val nameIdx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = cursor.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !cursor.isNull(nameIdx)) {
                        name = cursor.getString(nameIdx)
                    }
                    if (sizeIdx >= 0 && !cursor.isNull(sizeIdx)) {
                        size = cursor.getLong(sizeIdx)
                    }
                }
            }
        }
        return name to size
    }
}

fun formatCodecLabel(raw: String): String = when (raw.lowercase(Locale.ROOT)) {
    "h265", "hevc", "libx265" -> "H.265"
    "h264", "avc", "libx264" -> "H.264"
    "av1", "av01", "libsvtav1" -> "AV1"
    "vp9", "libvpx-vp9" -> "VP9"
    "hevc_mediacodec", "h265_mediacodec" -> "H.265 HW"
    "h264_mediacodec", "avc_mediacodec" -> "H.264 HW"
    "av1_mediacodec" -> "AV1 HW"
    "vp9_mediacodec" -> "VP9 HW"
    "copy" -> "Copy"
    else -> raw.uppercase(Locale.ROOT)
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
    val mb = kb / 1024.0
    if (mb < 1024.0) return String.format(Locale.US, "%.1f MB", mb)
    return String.format(Locale.US, "%.2f GB", mb / 1024.0)
}

fun formatAudioCodecLabel(raw: String): String = when (raw.trim().lowercase(Locale.ROOT)) {
    "libfdk_aac", "fdk_aac", "aac_lc" -> "FDK-AAC"
    "libfdk_aac_he", "fdk_aac_he", "aac_he" -> "FDK-AAC HE"
    "libfdk_aac_hev2", "fdk_aac_hev2", "aac_he_v2" -> "FDK-AAC HEv2"
    "libfdk_xhe_aac", "xhe_aac" -> "xHE-AAC"
    "aac", "mp4a" -> "AAC"
    "libopus", "opus" -> "Opus"
    "ac3" -> "AC3"
    "eac3", "ec3" -> "EAC3"
    "flac" -> "FLAC"
    "alac" -> "ALAC"
    "pcm_s16le", "pcm16", "wav" -> "PCM 16-bit"
    "pcm_s24le", "pcm24", "wav24" -> "PCM 24-bit"
    "pcm_f32le", "pcm32f", "wav32f" -> "PCM 32-bit"
    "copy" -> "Copy"
    "mute" -> "Mute"
    else -> raw.uppercase(Locale.ROOT)
}

fun formatBitrateKbps(kbps: Int): String {
    if (kbps < 1000) return "$kbps kbps"
    val mbps = kbps / 1000.0
    return if (kbps % 1000 == 0) {
        String.format(Locale.US, "%.0f Mbps", mbps)
    } else {
        String.format(Locale.US, "%.1f Mbps", mbps)
    }
}

fun formatDurationMs(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSec = ms / 1000L
    val h = totalSec / 3600L
    val m = (totalSec % 3600L) / 60L
    val s = totalSec % 60L
    return if (h > 0L) {
        String.format(Locale.US, "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.US, "%02d:%02d", m, s)
    }
}

fun validateAudioForContainer(audioCodec: String, containerExt: String): String? {
    val codec = audioCodec.trim().lowercase(Locale.ROOT)
    val ext = containerExt.trim().trimStart('.').lowercase(Locale.ROOT)
    val isPcm = codec in setOf("pcm_s16le", "pcm_s24le", "pcm_f32le", "pcm16", "pcm24", "pcm32f", "pcm", "wav")
    return when {
        ext == "webm" && codec !in setOf("libopus", "opus") ->
            "WebM only supports Opus audio. Switch container to MKV."
        ext in setOf("mp4", "m4v", "m4a") && isPcm ->
            "PCM audio is not supported in .$ext. Switch container to MKV."
        else -> null
    }
}
