package com.scott.aeroshi.ui

import android.content.Context
import android.graphics.Bitmap
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.os.Environment
import android.provider.OpenableColumns
import android.content.ContentValues
import android.media.MediaScannerConnection
import android.os.Build
import android.provider.MediaStore
import com.scott.aeroshi.logics.AeroshiResult
import com.scott.aeroshi.logics.AeroshiRunner
import com.scott.aeroshi.logics.JobRequest
import com.scott.aeroshi.logics.MediaCodecEvaluator
import com.scott.aeroshi.logics.MediaProbe
import com.scott.aeroshi.logics.PresetConfig
import com.scott.aeroshi.logics.VideoCodecSpec
import org.json.JSONObject
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.random.Random

enum class PresetIconKey { SIGNATURE, BALANCED, FAST, SCREEN, ARCHIVE, ANIME, CINEMATIC, GAME }

data class PresetCodecTuning(val crf: Int, val encoderPreset: String, val pixFmt: String)

data class VideoPresetTemplate(
    val id: String, val title: String, val subtitle: String,
    val iconKey: PresetIconKey, val speedLabel: String, val speedBars: Int, // 1=Slow, 2=Medium, 3=Fast
    val tuneProfile: String, val colorRange: String = "tv", val rateControl: String = "crf",
    val videoBitrateKbps: Int? = null, val gopSize: Int? = null, val keyintMin: Int? = null,
    val crfH264: Int, val crfH265: Int, val crfAv1: Int, val crfVp9: Int,
    val speedX26x: String, val speedAv1: String, val speedVp9: String, val prefer10Bit: Boolean = false,
) {
    fun tuningFor(spec: VideoCodecSpec): PresetCodecTuning {
        val (resolvedCrf, resolvedSpeed, allow10Bit) = when (spec) {
            VideoCodecSpec.H264, VideoCodecSpec.H264_HW -> Triple(crfH264, speedX26x, false)
            VideoCodecSpec.H265, VideoCodecSpec.H265_HW -> Triple(crfH265, speedX26x, true)
            VideoCodecSpec.AV1, VideoCodecSpec.AV1_HW -> Triple(crfAv1, speedAv1, true)
            VideoCodecSpec.VP9, VideoCodecSpec.VP9_HW -> Triple(crfVp9, speedVp9, false)
            VideoCodecSpec.COPY -> return PresetCodecTuning(0, "auto", "yuv420p")
        }
        return PresetCodecTuning(
            crf = resolvedCrf.coerceIn(spec.crfMin, spec.crfMax),
            encoderPreset = if (spec.isHw) "auto" else resolvedSpeed,
            pixFmt = if (prefer10Bit && allow10Bit) "yuv420p10le" else "yuv420p",
        )
    }

    fun badgeTextFor(spec: VideoCodecSpec): String = when {
        spec.isCopy -> "Copy"
        rateControl.equals("vbr", true) -> videoBitrateKbps?.let { "VBR ${it}k" } ?: "VBR"
        rateControl.equals("cbr", true) -> videoBitrateKbps?.let { "CBR ${it}k" } ?: "CBR"
        else -> "CRF ${tuningFor(spec).crf}"
    }
}

/** 8 Preset tuning: selaras dengan tuneProfile di x265, x264, SVT-AV1, dan VP9. */
val AEROSHI_VIDEO_PRESETS: List<VideoPresetTemplate> = listOf(
    VideoPresetTemplate(
        id = "signature", title = "Signature", subtitle = "Sharp detail and clean edges for daily edits.",
        iconKey = PresetIconKey.SIGNATURE, speedLabel = "Slow", speedBars = 1,
        tuneProfile = "signature", crfH264 = 23, crfH265 = 26, crfAv1 = 32, crfVp9 = 30,
        speedX26x = "slow", speedAv1 = "5", speedVp9 = "4", prefer10Bit = false,
    ),
    VideoPresetTemplate(
        id = "balanced", title = "Balanced", subtitle = "Reliable quality for vlogs and daily sharing.",
        iconKey = PresetIconKey.BALANCED, speedLabel = "Medium", speedBars = 2,
        tuneProfile = "balanced", crfH264 = 23, crfH265 = 26, crfAv1 = 34, crfVp9 = 32,
        speedX26x = "fast", speedAv1 = "6", speedVp9 = "4", prefer10Bit = false,
    ),
    VideoPresetTemplate(
        id = "fast", title = "Fast", subtitle = "Quick mobile encode that keeps thermals cool.",
        iconKey = PresetIconKey.FAST, speedLabel = "Fast", speedBars = 3,
        tuneProfile = "fast", crfH264 = 23, crfH265 = 27, crfAv1 = 35, crfVp9 = 33,
        speedX26x = "veryfast", speedAv1 = "8", speedVp9 = "6", prefer10Bit = false,
    ),
    VideoPresetTemplate(
        id = "screen", title = "Screen", subtitle = "Crisp UI text and thin 1px lines without halo.",
        iconKey = PresetIconKey.SCREEN, speedLabel = "Fast", speedBars = 3,
        tuneProfile = "screen", crfH264 = 21, crfH265 = 24, crfAv1 = 30, crfVp9 = 28,
        speedX26x = "fast", speedAv1 = "6", speedVp9 = "4", prefer10Bit = false,
    ),
    VideoPresetTemplate(
        id = "archive", title = "Archive", subtitle = "Tightest compression ratio for long-term backup.",
        iconKey = PresetIconKey.ARCHIVE, speedLabel = "Slow", speedBars = 1,
        tuneProfile = "archive", crfH264 = 24, crfH265 = 27, crfAv1 = 36, crfVp9 = 34,
        speedX26x = "slow", speedAv1 = "4", speedVp9 = "2", prefer10Bit = true,
    ),
    VideoPresetTemplate(
        id = "anime", title = "Anime", subtitle = "Clean flat cel colors and low banding.",
        iconKey = PresetIconKey.ANIME, speedLabel = "Slow", speedBars = 1,
        tuneProfile = "anime", crfH264 = 20, crfH265 = 24, crfAv1 = 31, crfVp9 = 29,
        speedX26x = "slow", speedAv1 = "4", speedVp9 = "2", prefer10Bit = true,
    ),
    VideoPresetTemplate(
        id = "cinematic", title = "Cinematic", subtitle = "Preserves shadows and subtle texture with rich detail.",
        iconKey = PresetIconKey.CINEMATIC, speedLabel = "Slow", speedBars = 1,
        tuneProfile = "cinematic", crfH264 = 19, crfH265 = 22, crfAv1 = 32, crfVp9 = 28,
        speedX26x = "slow", speedAv1 = "5", speedVp9 = "2", prefer10Bit = true,
    ),
    VideoPresetTemplate(
        id = "game", title = "Game", subtitle = "Holds complex high-motion scenes cleanly.",
        iconKey = PresetIconKey.GAME, speedLabel = "Medium", speedBars = 2,
        tuneProfile = "game", crfH264 = 21, crfH265 = 24, crfAv1 = 33, crfVp9 = 31,
        speedX26x = "fast", speedAv1 = "6", speedVp9 = "4", prefer10Bit = false,
    ),
)

data class PickedVideo(
    val displayName: String, val localPath: String, val probe: MediaProbe,
    val thumbnail: Bitmap?, val usedFallbackProbe: Boolean,
    val pfd: android.os.ParcelFileDescriptor? = null,
) {
    val metaLine: String
        get() {
            val parts = buildList {
                if (probe.width > 0 && probe.height > 0) add("${probe.width}×${probe.height}")
                if (probe.fps > 0.0) {
                    val r = probe.fps.roundToInt()
                    add(if (abs(probe.fps - r) < 0.1) "${r}fps" else String.format(Locale.US, "%.2ffps", probe.fps))
                }
                if (probe.videoCodec.isNotBlank() && probe.videoCodec != "unknown") add(formatCodecLabel(probe.videoCodec))
                if (probe.sizeBytes > 0L) add(formatFileSize(probe.sizeBytes))
            }
            return if (parts.isEmpty()) "Ready to compress" else parts.joinToString(" · ")
        }
}

data class PickedAudio(
    val displayName: String, val localPath: String, val codec: String,
    val sampleRateHz: Int, val channels: Int, val durationMs: Long,
    val sizeBytes: Long, val fromVideoContainer: Boolean,
) {
    val metaLine: String
        get() {
            val parts = buildList {
                if (codec.isNotBlank() && codec != "unknown") add(formatAudioCodecLabel(codec))
                if (sampleRateHz > 0) {
                    add(if (sampleRateHz % 1000 == 0) "${sampleRateHz / 1000} kHz" else String.format(Locale.US, "%.1f kHz", sampleRateHz / 1000.0))
                }
                if (durationMs > 0L) add(formatDurationMs(durationMs))
                if (sizeBytes > 0L) add(formatFileSize(sizeBytes))
            }
            return if (parts.isEmpty()) "Audio ready" else parts.joinToString(" · ")
        }
}

enum class AeroshiMediaFolder(val relativePath: String, val legacyDir: String) {
    VIDEO("Movies/Aeroshi", Environment.DIRECTORY_MOVIES),
    PHOTO("Pictures/Aeroshi", Environment.DIRECTORY_PICTURES),
    AUDIO("Music/Aeroshi", Environment.DIRECTORY_MUSIC),
}

object AeroshiMediaHelper {
    private const val USER_PRESETS_FILE = "user_presets.json"

    fun isFfmpegBundled(context: Context): Boolean = resolveFfmpegPath(context).isFile

    private fun resolveFfmpegPath(context: Context): File =
        File(context.applicationInfo.nativeLibraryDir, "libffmpeg.so")
 
    fun buildJobRequest(
        context: Context, video: PickedVideo, presetConfig: PresetConfig,
        outputExt: String, audioSourcePath: String? = null,
    ): Pair<JobRequest, File> {
        val safeExt = outputExt.trim().trimStart('.').lowercase(Locale.ROOT).ifBlank { "mp4" }
        val outputFile = buildTempOutputFile(context, safeExt)
        val tempDir = File(context.cacheDir, "aeroshi_tmp").apply { mkdirs() }
        val codecReport = MediaCodecEvaluator.evaluate(context)
        val isAv1Input = video.probe.videoCodec.lowercase(Locale.ROOT) in setOf("av1", "av01")
        val hwDecoder = if (presetConfig.videoCodec.equals("copy", ignoreCase = true)) null
        else codecReport.resolveHwDecoderFor(video.probe) ?: if (isAv1Input) "libdav1d" else null
        val request = JobRequest(
            inputPath = video.localPath, outputPath = outputFile.absolutePath, tempDir = tempDir.absolutePath,
            audioSourcePath = audioSourcePath, durationMs = video.probe.durationMs.takeIf { it > 0L },
            sourceFps = video.probe.fps.takeIf { it.isFinite() && it > 0.0 },
            inputHasAlpha = video.probe.hasAlpha, hwDecoderCodec = hwDecoder, preset = presetConfig.copy(outputExt = safeExt),
        )
        return request to outputFile
    }

    /** Folder terpisah (`aeroshi_audio_input`) supaya nggak ketimpa saat ganti video utama. */
    fun importAndProbeAudio(context: Context, uri: Uri): Result<PickedAudio> = runCatching {
        val (displayName, reportedSize) = queryDisplayNameAndSize(context, uri)
        val ext = displayName.substringAfterLast('.', "m4a").lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }.ifBlank { "m4a" }

        val realPath = resolveRealPath(context, uri)?.takeIf { File(it).let { f -> f.isFile && f.canRead() } }
        val (audioPath, actualSize, copiedToCache) = if (realPath != null) {
            val f = File(realPath)
            Triple(realPath, f.length().takeIf { it > 0L } ?: reportedSize, false)
        } else {
            val audioDir = File(context.cacheDir, "aeroshi_audio_input").apply {
                if (isDirectory) listFiles()?.forEach { it.delete() } else mkdirs()
            }
            val destFile = File(audioDir, "audio_source.$ext")
            val inputStream = context.contentResolver.openInputStream(uri) ?: error("Unable to open selected audio file.")
            inputStream.use { src -> destFile.outputStream().use { dst -> src.copyTo(dst) } }
            Triple(destFile.absolutePath, destFile.length().takeIf { it > 0L } ?: reportedSize, true)
        }

        val probed = if (isFfmpegBundled(context)) {
            when (
                val res = runCatching {
                    AeroshiRunner.probeVideo(resolveFfmpegPath(context).absolutePath, audioPath)
                }.getOrNull()
            ) {
                is AeroshiResult.Ok -> res.value
                else -> null
            }
        } else null
        val extractorHints = readAudioTrackDetails(audioPath)
        val retrieverInfo = readAudioRetrieverInfo(audioPath)

        val audioCodec = probed?.audioCodec?.takeIf { it.isNotBlank() }
            ?: extractorHints.audioCodec ?: if (retrieverInfo.hasAudio) "audio" else null
        if (audioCodec == null) {
            if (copiedToCache) File(audioPath).delete()
            error("Selected file has no audio track.")
        }

        val durationMs = probed?.durationMs?.takeIf { it > 0L }
            ?: extractorHints.durationMs.takeIf { it > 0L } ?: retrieverInfo.durationMs
        val fromVideo = extractorHints.hasVideo || (probed?.width ?: 0) > 0 ||
            ext in setOf("mp4", "mkv", "mov", "m4v", "webm", "ts", "m2ts", "mxf", "avi")

        PickedAudio(displayName, audioPath, audioCodec, extractorHints.sampleRateHz, extractorHints.channels, durationMs, actualSize, fromVideo)
    }

    private data class AudioTrackDetails(
        val audioCodec: String? = null, val sampleRateHz: Int = 0, val channels: Int = 0,
        val durationMs: Long = 0L, val hasVideo: Boolean = false,
    )

    private fun readAudioTrackDetails(path: String): AudioTrackDetails {
        val extractor = MediaExtractor()
        var audioCodec: String? = null; var sampleRate = 0; var channels = 0; var durationMs = 0L; var hasVideo = false
        try {
            extractor.setDataSource(path)
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty().lowercase(Locale.ROOT)
                if (mime.startsWith("video/")) hasVideo = true
                else if (mime.startsWith("audio/") && audioCodec == null) {
                    audioCodec = mimeToAudioCodecName(mime)
                    if (fmt.containsKey(MediaFormat.KEY_SAMPLE_RATE)) sampleRate = fmt.getInteger(MediaFormat.KEY_SAMPLE_RATE)
                    if (fmt.containsKey(MediaFormat.KEY_CHANNEL_COUNT)) channels = fmt.getInteger(MediaFormat.KEY_CHANNEL_COUNT)
                    if (fmt.containsKey(MediaFormat.KEY_DURATION)) durationMs = fmt.getLong(MediaFormat.KEY_DURATION) / 1000L
                }
            }
        } catch (_: Throwable) { } finally { try { extractor.release() } catch (_: Throwable) { } }
        return AudioTrackDetails(audioCodec, sampleRate, channels, durationMs, hasVideo)
    }

    private data class AudioRetrieverInfo(val hasAudio: Boolean = false, val durationMs: Long = 0L)

    private fun readAudioRetrieverInfo(path: String): AudioRetrieverInfo {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(path)
            val hasAudio = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes"
            val durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            AudioRetrieverInfo(hasAudio, durationMs)
        } catch (_: Throwable) { AudioRetrieverInfo() } finally { try { retriever.release() } catch (_: Throwable) { } }
    }

    private fun mimeToAudioCodecName(mime: String): String = when {
        mime.contains("mp4a") -> "aac"; mime.contains("opus") -> "opus"; mime.contains("mpeg") -> "mp3"
        mime.contains("flac") -> "flac"; mime.contains("alac") -> "alac"; mime.contains("eac3") -> "eac3"
        mime.contains("ac3") -> "ac3"; mime.contains("vorbis") -> "vorbis"; mime.contains("raw") -> "pcm"
        else -> mime.substringAfter('/').ifBlank { "audio" }
    }

    fun buildOutputFile(context: Context, ext: String): File {
        val base = context.getExternalFilesDir(Environment.DIRECTORY_MOVIES) ?: context.filesDir
        val outDir = File(base, "Aeroshi").apply { mkdirs() }
        val dateStamp = SimpleDateFormat("ddMMMyyyy", Locale.ENGLISH).format(Date())
        return File(outDir, "Aeroshi_${dateStamp}_${Random.nextInt(100_000, 1_000_000)}.$ext")
    }

    fun buildTempOutputFile(context: Context, ext: String): File {
        val outDir = File(context.cacheDir, "aeroshi_out").apply { mkdirs() }
        val dateStamp = SimpleDateFormat("ddMMMyyyy", Locale.ENGLISH).format(Date())
        return File(outDir, "Aeroshi_${dateStamp}_${Random.nextInt(100_000, 1_000_000)}.$ext")
    }

    fun resolveVideoMimeType(ext: String): String = when (ext.trim().trimStart('.').lowercase(Locale.ROOT)) {
        "mkv" -> "video/x-matroska"; "webm" -> "video/webm"; "mov" -> "video/quicktime"
        "m4v" -> "video/x-m4v"; "ts" -> "video/mp2t"; "m2ts" -> "video/mp2t"
        "mxf" -> "application/mxf"; "avi" -> "video/x-msvideo"; else -> "video/mp4"
    }

    fun saveFileToPublicMediaStore(
        context: Context, sourceFile: File, displayName: String,
        mimeType: String, folder: AeroshiMediaFolder,
    ): Result<String> = runCatching {
        require(sourceFile.isFile) { "Output file not found." }
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            val resolver = context.contentResolver
            val collection = when (folder) {
                AeroshiMediaFolder.VIDEO -> MediaStore.Video.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                AeroshiMediaFolder.PHOTO -> MediaStore.Images.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
                AeroshiMediaFolder.AUDIO -> MediaStore.Audio.Media.getContentUri(MediaStore.VOLUME_EXTERNAL_PRIMARY)
            }
            val values = ContentValues().apply {
                put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
                put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
                put(MediaStore.MediaColumns.RELATIVE_PATH, "${folder.relativePath}/")
                put(MediaStore.MediaColumns.IS_PENDING, 1)
            }
            val uri = resolver.insert(collection, values) ?: error("Unable to create MediaStore entry.")
            try {
                val out = resolver.openOutputStream(uri) ?: error("Unable to open destination stream.")
                out.use { dst -> sourceFile.inputStream().use { src -> src.copyTo(dst) } }
                values.clear()
                values.put(MediaStore.MediaColumns.IS_PENDING, 0)
                resolver.update(uri, values, null, null)
            } catch (t: Throwable) {
                resolver.delete(uri, null, null)
                throw t
            }
            "${folder.relativePath}/$displayName"
        } else {
            @Suppress("DEPRECATION")
            val dir = File(Environment.getExternalStoragePublicDirectory(folder.legacyDir), "Aeroshi").apply { mkdirs() }
            val dest = File(dir, displayName)
            sourceFile.copyTo(dest, overwrite = true)
            MediaScannerConnection.scanFile(context, arrayOf(dest.absolutePath), arrayOf(mimeType), null)
            "${folder.relativePath}/$displayName"
        }
    }

    @Volatile
    private var startupCacheCleaned = false

    private fun deleteDirContents(dir: File) {
        if (dir.isDirectory) dir.listFiles()?.forEach { try { it.deleteRecursively() } catch (_: Throwable) { } }
    }

    fun clearInputVideoCache(context: Context) {
        deleteDirContents(File(context.cacheDir, "aeroshi_input"))
    }

    fun clearInputPhotoCache(context: Context) {
        deleteDirContents(File(context.cacheDir, "aeroshi_photo_input"))
    }

    fun buildPhotoJobRequest(
        context: Context,
        photo: PickedPhoto,
        presetConfig: PresetConfig,
        outputExt: String,
    ): Pair<JobRequest, File> {
        val safeExt = outputExt.trim().trimStart('.').lowercase(Locale.ROOT).ifBlank { "webp" }
        val outputFile = buildTempOutputFile(context, safeExt)
        val tempDir = File(context.cacheDir, "aeroshi_tmp").apply { mkdirs() }
        val request = JobRequest(
            inputPath = photo.localPath,
            outputPath = outputFile.absolutePath,
            tempDir = tempDir.absolutePath,
            inputHasAlpha = photo.hasAlpha,
            preset = presetConfig.copy(jobMode = "image", outputExt = safeExt),
        )
        return request to outputFile
    }

    fun resolveImageMimeType(ext: String): String = when (ext.trim().trimStart('.').lowercase(Locale.ROOT)) {
        "avif" -> "image/avif"
        "webp" -> "image/webp"
        "png" -> "image/png"
        else -> "image/jpeg"
    }

    fun importAndProbePhoto(context: Context, uri: Uri): Result<PickedPhoto> = runCatching {
        val (displayName, reportedSize) = queryDisplayNameAndSize(context, uri)
        val ext = displayName.substringAfterLast('.', "jpg").lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }.ifBlank { "jpg" }
        val realPath = resolveRealPath(context, uri)?.takeIf { File(it).let { f -> f.isFile && f.canRead() } }
        val (inputPath, actualSize) = if (realPath != null) {
            val f = File(realPath)
            realPath to (f.length().takeIf { it > 0L } ?: reportedSize)
        } else {
            val dir = File(context.cacheDir, "aeroshi_photo_input").apply {
                if (isDirectory) listFiles()?.forEach { it.delete() } else mkdirs()
            }
            val dest = File(dir, "photo_source.$ext")
            (context.contentResolver.openInputStream(uri) ?: error("Unable to open selected photo.")).use { src ->
                dest.outputStream().use { dst -> src.copyTo(dst) }
            }
            dest.absolutePath to (dest.length().takeIf { it > 0L } ?: reportedSize)
        }

        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
        android.graphics.BitmapFactory.decodeFile(inputPath, bounds)
        val w = bounds.outWidth.coerceAtLeast(0)
        val h = bounds.outHeight.coerceAtLeast(0)
        val mime = bounds.outMimeType ?: resolveImageMimeType(ext)

        val thumbOpts = android.graphics.BitmapFactory.Options().apply {
            val maxDim = maxOf(w, h)
            inSampleSize = if (maxDim > 192) (maxDim / 96).coerceAtLeast(1) else 1
        }
        val thumb = runCatching { android.graphics.BitmapFactory.decodeFile(inputPath, thumbOpts) }.getOrNull()
        val hasAlpha = thumb?.hasAlpha() == true || ext in setOf("png", "webp", "avif")

        PickedPhoto(displayName, inputPath, w, h, actualSize, hasAlpha, mime, thumb)
    }

    fun clearTempCache(context: Context) {
        deleteDirContents(File(context.cacheDir, "aeroshi_tmp"))
    }

    fun clearOutputCache(context: Context) {
        deleteDirContents(File(context.cacheDir, "aeroshi_out"))
    }

    fun clearAllWorkingCaches(context: Context) {
        clearInputVideoCache(context)
        clearTempCache(context)
        clearOutputCache(context)
    }

    fun cleanStaleCachesOnceOnStartup(context: Context) {
        if (startupCacheCleaned) return
        synchronized(this) {
            if (startupCacheCleaned) return
            startupCacheCleaned = true
            clearAllWorkingCaches(context)
        }
    }

    fun saveLastVideoPreset(
        context: Context, preset: PresetConfig,
        outputExt: String? = null, sourcePreset: String? = null,
    ) {
        try {
            val file = File(context.filesDir, USER_PRESETS_FILE)
            val root = if (file.isFile) runCatching { JSONObject(file.readText()) }.getOrElse { JSONObject() } else JSONObject()
            val cleanExt = outputExt?.trim()?.trimStart('.')?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
                ?: preset.outputExt?.trim()?.trimStart('.')?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
            val cleanSource = sourcePreset?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
                ?: preset.sourcePreset?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
            val json = presetToExportJson(preset.copy(outputExt = cleanExt, sourcePreset = cleanSource, title = null))
            root.put("last_video_preset", json)
            file.writeText(root.toString())
        } catch (_: Throwable) { }
    }

    fun loadLastVideoPreset(context: Context): PresetConfig? = runCatching {
        val file = File(context.filesDir, USER_PRESETS_FILE)
        if (!file.isFile) return@runCatching null
        val root = JSONObject(file.readText())
        val obj = root.optJSONObject("last_video_preset") ?: return@runCatching null
        presetFromJson(obj).copy(title = null)
    }.getOrNull()

    fun exportPresetJson(
        preset: PresetConfig, outputExt: String? = null, sourcePreset: String? = null,
    ): String {
        val cleanExt = outputExt?.trim()?.trimStart('.')?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
            ?: preset.outputExt?.trim()?.trimStart('.')?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
        val cleanSource = sourcePreset?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
            ?: preset.sourcePreset?.trim()?.lowercase(Locale.ROOT)?.takeIf { it.isNotBlank() }
        return presetToExportJson(preset.copy(outputExt = cleanExt, sourcePreset = cleanSource, title = null))
            .toString(2)
    }

    fun importPresetJson(rawJson: String): Result<PresetConfig> = runCatching {
        val obj = JSONObject(rawJson.trim())
        val target = obj.optJSONObject("preset") ?: obj.optJSONObject("last_video_preset") ?: obj
        presetFromJson(target).copy(title = null)
    }

    private fun presetToExportJson(p: PresetConfig): JSONObject = JSONObject().apply {
        put("name", p.name)
        put("job_mode", p.jobMode)
        put("video_codec", p.videoCodec)
        put("rate_control", p.rateControl)
        put("crf", p.crf ?: JSONObject.NULL)
        put("video_bitrate_kbps", p.videoBitrateKbps ?: JSONObject.NULL)
        put("encoder_preset", p.encoderPreset ?: JSONObject.NULL)
        put("pix_fmt", p.pixFmt ?: JSONObject.NULL)
        put("gop_size", p.gopSize ?: JSONObject.NULL)
        put("keyint_min", p.keyintMin ?: JSONObject.NULL)
        put("short_side", p.shortSide ?: JSONObject.NULL)
        put("width", p.width ?: JSONObject.NULL)
        put("height", p.height ?: JSONObject.NULL)
        put("target_fps", p.targetFps ?: JSONObject.NULL)
        put("use_minterpolate", p.useMinterpolate)
        put("fix_cfr_setpts", p.fixCfrSetpts)
        put("color_bt709", p.colorBt709)
        put("color_range", p.colorRange)
        put("params_enabled", p.paramsEnabled)
        put("tune_profile", p.tuneProfile ?: JSONObject.NULL)
        put("custom_params", p.customParams ?: JSONObject.NULL)
        put("audio_mode", p.audioMode)
        put("audio_codec", p.audioCodec)
        put("audio_bitrate_kbps", p.audioBitrateKbps ?: JSONObject.NULL)
        put("sample_rate", p.sampleRate ?: JSONObject.NULL)
        put("use_soxr", p.useSoxr)
        put("enable_eq", p.enableEq)
        put("audio_vbr_mode", p.audioVbrMode ?: JSONObject.NULL)
        put("audio_tune_profile", p.audioTuneProfile ?: JSONObject.NULL)
        put("audio_custom_params", p.audioCustomParams ?: JSONObject.NULL)
        put("pad_audio_to_video", p.padAudioToVideo)
        put("two_pass", p.twoPass)
        put("image_codec", p.imageCodec)
        put("image_quality", p.imageQuality ?: JSONObject.NULL)
        put("image_effort", p.imageEffort ?: JSONObject.NULL)
        put("image_scale_algo", p.imageScaleAlgo ?: JSONObject.NULL)
        put("image_bit_depth", p.imageBitDepth ?: JSONObject.NULL)
        put("image_chroma", p.imageChroma ?: JSONObject.NULL)
        put("image_lossless", p.imageLossless)
        put("image_keep_alpha", p.imageKeepAlpha)
        put("image_bg_color", p.imageBgColor ?: JSONObject.NULL)
        put("image_params_enabled", p.imageParamsEnabled)
        put("image_tune_profile", p.imageTuneProfile ?: JSONObject.NULL)
        put("image_custom_params", p.imageCustomParams ?: JSONObject.NULL)
        put("strip_metadata", p.stripMetadata)
        put("output_ext", p.outputExt ?: JSONObject.NULL)
        put("source_preset", p.sourcePreset ?: JSONObject.NULL)
        put("video_scale_algo", p.videoScaleAlgo)
        put("video_profile", p.videoProfile)
        put("audio_bit_depth", p.audioBitDepth ?: JSONObject.NULL)
        put("subme", p.subme ?: JSONObject.NULL)
        put("merange", p.merange ?: JSONObject.NULL)
    }

    private fun presetFromJson(obj: JSONObject): PresetConfig = PresetConfig(
        name = obj.optString("name", "Default H.265"),
        jobMode = obj.optString("job_mode", "video"),
        videoCodec = obj.optString("video_codec", "h265"),
        rateControl = obj.optNullableStr("rate_control") ?: "crf",
        crf = obj.optNullableIntVal("crf"),
        videoBitrateKbps = obj.optNullableIntVal("video_bitrate_kbps"),
        encoderPreset = if (!obj.has("encoder_preset")) "slow" else obj.optNullableStr("encoder_preset"),
        pixFmt = obj.optNullableStr("pix_fmt") ?: "yuv420p",
        gopSize = obj.optNullableIntVal("gop_size"),
        keyintMin = obj.optNullableIntVal("keyint_min"),
        shortSide = obj.optNullableIntVal("short_side"),
        width = obj.optNullableIntVal("width"),
        height = obj.optNullableIntVal("height"),
        targetFps = obj.optNullableIntVal("target_fps"),
        useMinterpolate = obj.optBoolean("use_minterpolate", false),
        fixCfrSetpts = obj.optBoolean("fix_cfr_setpts", false),
        colorBt709 = obj.optBoolean("color_bt709", true),
        colorRange = obj.optString("color_range", "tv"),
        paramsEnabled = obj.optBoolean("params_enabled", false),
        tuneProfile = obj.optNullableStr("tune_profile") ?: "signature",
        customParams = obj.optNullableStr("custom_params"),
        audioMode = obj.optString("audio_mode", "encode"),
        audioCodec = obj.optString("audio_codec", "libfdk_aac"),
        audioBitrateKbps = obj.optNullableIntVal("audio_bitrate_kbps"),
        sampleRate = obj.optNullableIntVal("sample_rate"),
        useSoxr = obj.optBoolean("use_soxr", true),
        enableEq = obj.optBoolean("enable_eq", false),
        audioVbrMode = obj.optNullableStr("audio_vbr_mode"),
        audioTuneProfile = obj.optNullableStr("audio_tune_profile") ?: "signature",
        audioCustomParams = obj.optNullableStr("audio_custom_params"),
        padAudioToVideo = obj.optBoolean("pad_audio_to_video", false),
        twoPass = obj.optBoolean("two_pass", false),
        imageCodec = obj.optString("image_codec", "webp"),
        imageQuality = obj.optNullableIntVal("image_quality"),
        imageEffort = obj.optNullableIntVal("image_effort"),
        imageScaleAlgo = obj.optNullableStr("image_scale_algo") ?: "lanczos",
        imageBitDepth = obj.optNullableIntVal("image_bit_depth"),
        imageChroma = obj.optNullableStr("image_chroma"),
        imageLossless = obj.optBoolean("image_lossless", false),
        imageKeepAlpha = obj.optBoolean("image_keep_alpha", true),
        imageBgColor = obj.optNullableStr("image_bg_color") ?: "#FFFFFF",
        imageParamsEnabled = obj.optBoolean("image_params_enabled", false),
        imageTuneProfile = obj.optNullableStr("image_tune_profile") ?: "signature",
        imageCustomParams = obj.optNullableStr("image_custom_params"),
        stripMetadata = obj.optBoolean("strip_metadata", true),
        outputExt = obj.optNullableStr("output_ext"),
        sourcePreset = obj.optNullableStr("source_preset"),
        videoScaleAlgo = obj.optNullableStr("video_scale_algo") ?: "spline",
        videoProfile = obj.optNullableStr("video_profile") ?: "auto",
        audioBitDepth = obj.optNullableIntVal("audio_bit_depth"),
        subme = obj.optNullableIntVal("subme"),
        merange = obj.optNullableIntVal("merange"),
    )

    private fun JSONObject.optNullableStr(key: String): String? =
        if (!has(key) || isNull(key)) null else optString(key)

    private fun JSONObject.optNullableIntVal(key: String): Int? =
        if (!has(key) || isNull(key)) null else optInt(key)

    fun importAndProbeVideo(context: Context, uri: Uri): Result<PickedVideo> = runCatching {
        val (displayName, reportedSize) = queryDisplayNameAndSize(context, uri)

        // 1. Coba resolve ke path asli (ala Alight Motion) — 0 detik, tanpa copy ke cache!
        val realPath = resolveRealPath(context, uri)?.takeIf { File(it).let { f -> f.isFile && f.canRead() } }

        val (inputPath, actualSize) = if (realPath != null) {
            val f = File(realPath)
            realPath to (f.length().takeIf { it > 0L } ?: reportedSize)
        } else {
            // 2. Fallback salin ke cacheDir kalau URI dari cloud / tidak ada path asli
            val ext = displayName.substringAfterLast('.', "mp4").lowercase(Locale.ROOT).filter { it.isLetterOrDigit() }.ifBlank { "mp4" }
            val inputDir = File(context.cacheDir, "aeroshi_input").apply {
                if (isDirectory) listFiles()?.forEach { it.delete() } else mkdirs()
            }
            val destFile = File(inputDir, "source.$ext")
            val inputStream = context.contentResolver.openInputStream(uri) ?: error("Unable to open selected video.")
            inputStream.use { src -> destFile.outputStream().use { dst -> src.copyTo(dst) } }
            destFile.absolutePath to (destFile.length().takeIf { it > 0L } ?: reportedSize)
        }

        val probed = if (isFfmpegBundled(context)) {
            when (
                val res = runCatching {
                    AeroshiRunner.probeVideo(resolveFfmpegPath(context).absolutePath, inputPath)
                }.getOrNull()
            ) {
                is AeroshiResult.Ok -> res.value
                else -> null
            }
        } else null
        val fallback = extractFallbackInfo(context, uri, inputPath, actualSize, null)
        val finalProbe = (probed ?: fallback.probe).let {
            if (it.sizeBytes <= 0L && actualSize > 0L) it.copy(sizeBytes = actualSize) else it
        }
        PickedVideo(displayName, inputPath, finalProbe, fallback.thumbnail, usedFallbackProbe = probed == null, pfd = null)
    }

    private fun resolveRealPath(context: Context, uri: Uri): String? {
        if (uri.scheme.equals("file", ignoreCase = true)) return uri.path
        if (android.provider.DocumentsContract.isDocumentUri(context, uri)) {
            val docId = android.provider.DocumentsContract.getDocumentId(uri)
            when (uri.authority) {
                "com.android.externalstorage.documents" -> {
                    val split = docId.split(":")
                    if (split.size >= 2 && split[0].equals("primary", ignoreCase = true)) {
                        return "${Environment.getExternalStorageDirectory().absolutePath}/${split[1]}"
                    }
                }
                "com.android.providers.media.documents" -> {
                    val split = docId.split(":")
                    val id = split.getOrNull(1) ?: return null
                    val contentUri = when (split[0]) {
                        "video" -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
                        "image" -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
                        "audio" -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
                        else -> return null
                    }
                    return queryDataColumn(context, contentUri, "_id=?", arrayOf(id))
                }
            }
        }
        return queryDataColumn(context, uri, null, null)
    }

    private fun queryDataColumn(context: Context, uri: Uri, selection: String?, selectionArgs: Array<String>?): String? =
        runCatching {
            @Suppress("DEPRECATION")
            val column = MediaStore.MediaColumns.DATA
            context.contentResolver.query(uri, arrayOf(column), selection, selectionArgs, null)?.use { c ->
                if (c.moveToFirst()) {
                    val idx = c.getColumnIndex(column)
                    if (idx >= 0 && !c.isNull(idx)) c.getString(idx) else null
                } else null
            }
        }.getOrNull()

    private data class FallbackProbeResult(val probe: MediaProbe, val thumbnail: Bitmap?)

    private fun extractFallbackInfo(
        context: Context,
        uri: Uri,
        path: String,
        sizeBytes: Long,
        pfd: android.os.ParcelFileDescriptor? = null,
    ): FallbackProbeResult {
        val retriever = MediaMetadataRetriever()
        var durationMs = 0L; var width = 0; var height = 0; var fps = 0.0
        var codec = "unknown"; var audioCodec: String? = null; var thumb: Bitmap? = null
        try {
            if (pfd != null) retriever.setDataSource(context, uri) else retriever.setDataSource(path)
            durationMs = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val rawW = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            val rawH = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rot = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            if (rot == 90 || rot == 270) { width = rawH; height = rawW } else { width = rawW; height = rawH }
            fps = retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_CAPTURE_FRAMERATE)?.toDoubleOrNull() ?: 0.0
            if (retriever.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == "yes") audioCodec = "audio"

            retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)?.let { raw ->
                val scale = 96f / maxOf(raw.width, raw.height).coerceAtLeast(1)
                thumb = if (scale < 1f) Bitmap.createScaledBitmap(raw, (raw.width * scale).roundToInt().coerceAtLeast(1), (raw.height * scale).roundToInt().coerceAtLeast(1), true) else raw
            }
        } catch (_: Throwable) { } finally { try { retriever.release() } catch (_: Throwable) { } }

        val info = readTrackHintsViaExtractor(context, uri, path, pfd)
        if (fps <= 0.0 && info.fps > 0.0) fps = info.fps
        if (info.videoCodec != null) codec = info.videoCodec
        if (info.audioCodec != null) audioCodec = info.audioCodec
        if (width == 0 && info.width > 0) width = info.width
        if (height == 0 && info.height > 0) height = info.height

        return FallbackProbeResult(MediaProbe(durationMs, width, height, fps, codec, audioCodec, null, sizeBytes, false), thumb)
    }

    private data class TrackHints(
        val width: Int = 0, val height: Int = 0, val fps: Double = 0.0,
        val videoCodec: String? = null, val audioCodec: String? = null,
    )

    private fun readTrackHintsViaExtractor(
        context: Context,
        uri: Uri,
        path: String,
        pfd: android.os.ParcelFileDescriptor? = null,
    ): TrackHints {
        val extractor = MediaExtractor()
        var width = 0; var height = 0; var fps = 0.0; var videoCodec: String? = null; var audioCodec: String? = null
        try {
            if (pfd != null) extractor.setDataSource(context, uri, null) else extractor.setDataSource(path)
            for (i in 0 until extractor.trackCount) {
                val fmt = extractor.getTrackFormat(i)
                val mime = fmt.getString(MediaFormat.KEY_MIME).orEmpty().lowercase(Locale.ROOT)
                if (mime.startsWith("video/") && videoCodec == null) {
                    videoCodec = mimeToCodecName(mime)
                    if (fmt.containsKey(MediaFormat.KEY_WIDTH)) width = fmt.getInteger(MediaFormat.KEY_WIDTH)
                    if (fmt.containsKey(MediaFormat.KEY_HEIGHT)) height = fmt.getInteger(MediaFormat.KEY_HEIGHT)
                    if (fmt.containsKey(MediaFormat.KEY_FRAME_RATE)) fps = fmt.getInteger(MediaFormat.KEY_FRAME_RATE).toDouble()
                } else if (mime.startsWith("audio/") && audioCodec == null) {
                    audioCodec = mimeToAudioCodecName(mime)
                }
            }
        } catch (_: Throwable) { } finally { try { extractor.release() } catch (_: Throwable) { } }
        return TrackHints(width, height, fps, videoCodec, audioCodec)
    }

    private fun mimeToCodecName(mime: String): String = when {
        mime.contains("hevc") -> "hevc"; mime.contains("avc") -> "h264"; mime.contains("av01") -> "av1"
        mime.contains("vp9") -> "vp9"; mime.contains("vp8") -> "vp8"
        else -> mime.substringAfter('/').ifBlank { "unknown" }
    }

    private fun queryDisplayNameAndSize(context: Context, uri: Uri): Pair<String, Long> {
        var name = "video.mp4"; var size = 0L
        try {
            context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME, OpenableColumns.SIZE), null, null, null)?.use { c ->
                if (c.moveToFirst()) {
                    val nameIdx = c.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                    val sizeIdx = c.getColumnIndex(OpenableColumns.SIZE)
                    if (nameIdx >= 0 && !c.isNull(nameIdx)) name = c.getString(nameIdx)
                    if (sizeIdx >= 0 && !c.isNull(sizeIdx)) size = c.getLong(sizeIdx)
                }
            }
        } catch (_: Throwable) { }
        return name to size
    }
}

fun formatCodecLabel(raw: String): String = when (raw.lowercase(Locale.ROOT)) {
    "h265", "hevc", "libx265" -> "H.265"; "h264", "avc", "libx264" -> "H.264"
    "av1", "av01", "libsvtav1" -> "AV1"; "vp9", "libvpx-vp9" -> "VP9"
    "hevc_mediacodec", "h265_mediacodec" -> "H.265 HW"; "h264_mediacodec", "avc_mediacodec" -> "H.264 HW"
    "av1_mediacodec" -> "AV1 HW"; "vp9_mediacodec" -> "VP9 HW"; "copy" -> "Copy"
    else -> raw.uppercase(Locale.ROOT)
}

fun formatFileSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val kb = bytes / 1024.0
    if (kb < 1024.0) return String.format(Locale.US, "%.0f KB", kb)
    val mb = kb / 1024.0
    return if (mb < 1024.0) String.format(Locale.US, "%.1f MB", mb) else String.format(Locale.US, "%.2f GB", mb / 1024.0)
}

fun formatAudioCodecLabel(raw: String): String = when (raw.trim().lowercase(Locale.ROOT)) {
    "libfdk_aac", "fdk_aac", "aac_lc" -> "FDK-AAC"; "libfdk_aac_he", "fdk_aac_he", "aac_he" -> "FDK-AAC HE"
    "libfdk_aac_hev2", "fdk_aac_hev2", "aac_he_v2" -> "FDK-AAC HEv2"; "libfdk_xhe_aac", "xhe_aac" -> "xHE-AAC"
    "aac", "mp4a" -> "AAC"; "libopus", "opus" -> "Opus"; "ac3" -> "AC3"; "eac3", "ec3" -> "EAC3"
    "flac" -> "FLAC"; "alac" -> "ALAC"; "pcm_s16le", "pcm16", "wav" -> "PCM 16-bit"
    "pcm_s24le", "pcm24", "wav24" -> "PCM 24-bit"; "pcm_f32le", "pcm32f", "wav32f" -> "PCM 32-bit"
    "copy" -> "Copy"; "mute" -> "Mute"; else -> raw.uppercase(Locale.ROOT)
}

fun formatBitrateKbps(kbps: Int): String {
    if (kbps < 1000) return "$kbps kbps"
    val mbps = kbps / 1000.0
    return if (kbps % 1000 == 0) String.format(Locale.US, "%.0f Mbps", mbps) else String.format(Locale.US, "%.1f Mbps", mbps)
}

fun formatDurationMs(ms: Long): String {
    if (ms <= 0L) return "0:00"
    val totalSec = ms / 1000L; val h = totalSec / 3600L; val m = (totalSec % 3600L) / 60L; val s = totalSec % 60L
    return if (h > 0L) String.format(Locale.US, "%d:%02d:%02d", h, m, s) else String.format(Locale.US, "%02d:%02d", m, s)
}

fun validateAudioForContainer(audioCodec: String, containerExt: String): String? {
    val codec = audioCodec.trim().lowercase(Locale.ROOT)
    val ext = containerExt.trim().trimStart('.').lowercase(Locale.ROOT)
    val isPcm = codec.startsWith("pcm") || codec in setOf("wav", "raw")
    val isOpus = codec.contains("opus"); val isVorbis = codec.contains("vorbis")
    val isFlac = codec.contains("flac"); val isAlac = codec.contains("alac")
    return when (ext) {
        "mkv" -> null
        "webm" -> if (!isOpus && !isVorbis) "WebM only supports Opus/Vorbis audio. Switch container to MKV." else null
        "mp4", "m4v", "m4a" -> when {
            isPcm -> "PCM audio is not supported in .$ext. Switch container to ${if (ext == "m4a") "MKV" else "MOV"}."
            isVorbis -> "Vorbis audio may fail in .$ext. Switch container to MKV."
            else -> null
        }
        "mov" -> if (isOpus || isVorbis || isFlac) "${codec.uppercase(Locale.ROOT)} is not supported in .mov. Switch container to MKV." else null
        "ts" -> when {
            isPcm || isAlac -> "${codec.uppercase(Locale.ROOT)} is not supported in .ts. Switch container to MOV or MKV."
            isOpus || isVorbis || isFlac -> "${codec.uppercase(Locale.ROOT)} is not supported in .ts. Switch container to MKV."
            else -> null
        }
        "m2ts" -> if (isOpus || isVorbis || isFlac || isAlac) "${codec.uppercase(Locale.ROOT)} is not supported in .m2ts. Switch container to MKV." else null
        "mxf" -> if (!isPcm) "MXF requires PCM audio (48 kHz). Switch container to MKV." else null
        else -> null
    }
}

enum class PhotoPresetIconKey { SIGNATURE, BALANCED, FAST, ARCHIVE, LOSSLESS, SCREEN, ANIME, PHOTO }

data class PhotoPresetTemplate(
    val id: String, val title: String, val subtitle: String,
    val iconKey: PhotoPresetIconKey, val speedLabel: String, val speedBars: Int,
    val tuneProfile: String,
    val defaultQuality: Int, val defaultEffortAvif: Int, val defaultEffortWebp: Int,
    val defaultEffortPng: Int,
    val preferLossless: Boolean = false,
) {
    fun badgeTextFor(codec: com.scott.aeroshi.presets.ImageCodec): String = when {
        preferLossless && codec != com.scott.aeroshi.presets.ImageCodec.JPG -> "Lossless"
        codec == com.scott.aeroshi.presets.ImageCodec.PNG -> "Lv $defaultEffortPng"
        else -> "Q $defaultQuality"
    }
}

val AEROSHI_PHOTO_PRESETS: List<PhotoPresetTemplate> = listOf(
    PhotoPresetTemplate("signature", "Signature", "Crisp detail and balanced file size for daily photos.", PhotoPresetIconKey.SIGNATURE, "Medium", 2, "signature", 85, 4, 6, 7, 3),
    PhotoPresetTemplate("balanced", "Balanced", "Reliable quality for everyday sharing and social.", PhotoPresetIconKey.BALANCED, "Medium", 2, "balanced", 78, 5, 4, 5, 4),
    PhotoPresetTemplate("fast", "Fast", "Quick mobile encode that keeps thermals cool.", PhotoPresetIconKey.FAST, "Fast", 3, "fast", 75, 6, 1, 1, 6),
    PhotoPresetTemplate("archive", "Archive", "Tightest compression ratio for long-term backup.", PhotoPresetIconKey.ARCHIVE, "Slow", 1, "archive", 65, 3, 6, 9, 2),
    PhotoPresetTemplate("lossless", "Lossless", "Bit-exact output with zero visual loss.", PhotoPresetIconKey.LOSSLESS, "Slow", 1, "lossless", 100, 5, 6, 9, 4, preferLossless = true),
    PhotoPresetTemplate("screen", "Screen", "Razor-sharp UI text and flat edges without halo.", PhotoPresetIconKey.SCREEN, "Medium", 2, "screen", 88, 4, 4, 8, 3),
    PhotoPresetTemplate("anime", "Anime", "Clean flat cel colors and minimal banding.", PhotoPresetIconKey.ANIME, "Slow", 1, "anime", 90, 4, 6, 8, 3),
    PhotoPresetTemplate("photo", "Photo", "Preserves natural texture and soft gradients.", PhotoPresetIconKey.PHOTO, "Slow", 1, "photo", 82, 3, 5, 8, 2),
)

data class PickedPhoto(
    val displayName: String,
    val localPath: String,
    val width: Int,
    val height: Int,
    val sizeBytes: Long,
    val hasAlpha: Boolean,
    val mimeType: String,
    val thumbnail: Bitmap?,
) {
    val metaLine: String
        get() {
            val parts = buildList {
                if (width > 0 && height > 0) add("${width}×${height}")
                val fmt = displayName.substringAfterLast('.', "").uppercase(Locale.ROOT)
                if (fmt.isNotBlank()) add(fmt)
                if (hasAlpha) add("Alpha")
                if (sizeBytes > 0L) add(formatFileSize(sizeBytes))
            }
            return if (parts.isEmpty()) "Ready to compress" else parts.joinToString(" · ")
        }
}
