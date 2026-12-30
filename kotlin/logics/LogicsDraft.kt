package com.scott.aeroshi.logics

import android.app.Activity
import android.content.ClipData
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.ImageDecoder
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMetadataRetriever
import android.os.Build
import android.widget.Toast
import androidx.compose.runtime.*
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.core.content.FileProvider
import com.scott.aeroshi.R
import com.scott.aeroshi.ui.AeroshiMediaFolder
import com.scott.aeroshi.ui.AeroshiMediaHelper
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.io.FileOutputStream
import java.util.Locale
import java.nio.ByteBuffer
import org.aomedia.avif.android.AvifDecoder
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random

enum class DraftMediaType(val id: String, val folder: AeroshiMediaFolder) {
    VIDEO("video", AeroshiMediaFolder.VIDEO),
    PHOTO("photo", AeroshiMediaFolder.PHOTO),
    AUDIO("audio", AeroshiMediaFolder.AUDIO);

    companion object {
        fun fromId(id: String): DraftMediaType = entries.firstOrNull { it.id == id.lowercase(Locale.ROOT) } ?: VIDEO
    }
}

data class DraftItem(
    val id: String, val type: DraftMediaType, val fileName: String,
    val storedFileName: String, val thumbFileName: String?, val mimeType: String,
    val codecLabel: String, val sourceSizeBytes: Long, val outputSizeBytes: Long,
    val durationMs: Long, val createdAtMs: Long, val expiresAtMs: Long,
) {
    val savedPercent: Int?
        get() = if (sourceSizeBytes > 0L && outputSizeBytes > 0L) {
            (((sourceSizeBytes - outputSizeBytes).toDouble() / sourceSizeBytes.toDouble()) * 100.0).roundToInt()
        } else null

    fun toPreviewResult(context: Context): PreviewResult = PreviewResult(
        tempFile = AeroshiDraftStore.resolveFile(context, this),
        outputExt = fileName.substringAfterLast('.', "mp4").lowercase(Locale.ROOT),
        mimeType = mimeType, sourceSizeBytes = sourceSizeBytes,
        outputSizeBytes = outputSizeBytes, codecLabel = codecLabel, durationMs = durationMs,
    )

    fun toJson(): JSONObject = JSONObject().apply {
        put("id", id); put("type", type.id); put("file_name", fileName)
        put("stored_file_name", storedFileName); put("thumb_file_name", thumbFileName ?: JSONObject.NULL)
        put("mime_type", mimeType); put("codec_label", codecLabel)
        put("source_size_bytes", sourceSizeBytes); put("output_size_bytes", outputSizeBytes)
        put("duration_ms", durationMs); put("created_at_ms", createdAtMs); put("expires_at_ms", expiresAtMs)
    }

    companion object {
        fun fromJson(obj: JSONObject): DraftItem? = runCatching {
            val rawThumb = if (obj.isNull("thumb_file_name")) null else obj.optString("thumb_file_name").takeIf { it.isNotBlank() }
            DraftItem(
                id = obj.getString("id"), type = DraftMediaType.fromId(obj.getString("type")),
                fileName = obj.getString("file_name"), storedFileName = obj.getString("stored_file_name"),
                thumbFileName = rawThumb, mimeType = obj.optString("mime_type", "video/mp4"),
                codecLabel = obj.optString("codec_label", ""), sourceSizeBytes = obj.optLong("source_size_bytes", 0L),
                outputSizeBytes = obj.optLong("output_size_bytes", 0L), durationMs = obj.optLong("duration_ms", 0L),
                createdAtMs = obj.getLong("created_at_ms"), expiresAtMs = obj.getLong("expires_at_ms"),
            )
        }.getOrNull()
    }
}

object AeroshiDraftStore {
    private const val DRAFTS_DIR_NAME = "aeroshi_drafts"
    private const val THUMBS_DIR_NAME = "thumbs"
    private const val INDEX_FILE_NAME = "drafts_index.json"
    private const val DRAFT_RETENTION_MS = 7L * 24L * 60L * 60L * 1000L
    private const val THUMB_MAX_PX = 192
    private val lock = Any()

    private fun draftsDir(context: Context): File = File(context.filesDir, DRAFTS_DIR_NAME).apply { mkdirs() }
    private fun thumbsDir(context: Context): File = File(draftsDir(context), THUMBS_DIR_NAME).apply { mkdirs() }
    private fun indexFile(context: Context): File = File(draftsDir(context), INDEX_FILE_NAME)

    fun resolveFile(context: Context, item: DraftItem): File = File(draftsDir(context), item.storedFileName)

    fun resolveThumbFile(context: Context, item: DraftItem): File? {
        val name = item.thumbFileName ?: return null
        return File(thumbsDir(context), name).takeIf { it.isFile }
    }

    /**
     * Pastikan label codec di draft selalu menyertakan video + audio (misal "H.265 + AAC").
     * Otomatis melengkapi draft lama maupun baru memakai MediaExtractor.
     */
    fun resolveFullCodecLabel(context: Context, item: DraftItem): String {
        val base = item.codecLabel.trim()
        if (item.type == DraftMediaType.PHOTO) return base
        if (item.type == DraftMediaType.VIDEO && (base.contains('+') || base.contains('·'))) return base
        val file = resolveFile(context, item)
        if (!file.isFile) return base
        return buildMediaCodecLabel(file, item.type, base)
    }

    private fun buildMediaCodecLabel(file: File, type: DraftMediaType, fallbackBase: String): String {
        val extractor = MediaExtractor()
        var videoCodec = ""
        var audioCodec = ""
        try {
            extractor.setDataSource(file.absolutePath)
            for (i in 0 until extractor.trackCount) {
                val format = extractor.getTrackFormat(i)
                val mime = format.getString(MediaFormat.KEY_MIME) ?: continue
                if (mime.startsWith("video/", ignoreCase = true) && videoCodec.isBlank()) {
                    videoCodec = shortCodecName(mime, isAudio = false)
                } else if (mime.startsWith("audio/", ignoreCase = true) && audioCodec.isBlank()) {
                    audioCodec = shortCodecName(mime, isAudio = true)
                }
            }
        } catch (_: Throwable) {
            return fallbackBase
        } finally {
            try { extractor.release() } catch (_: Throwable) { }
        }

        return when (type) {
            DraftMediaType.AUDIO -> audioCodec.ifBlank { fallbackBase }
            DraftMediaType.PHOTO -> fallbackBase
            DraftMediaType.VIDEO -> {
                val v = fallbackBase.ifBlank { videoCodec }
                when {
                    v.isNotBlank() && audioCodec.isNotBlank() -> "$v + $audioCodec"
                    v.isNotBlank() -> v
                    else -> audioCodec
                }
            }
        }
    }

    private fun shortCodecName(mimeType: String, isAudio: Boolean): String {
        val m = mimeType.lowercase(Locale.ROOT)
        return if (isAudio) {
            when {
                m.contains("opus") -> "OPUS"
                m.contains("mp4a") || m.contains("aac") -> "AAC"
                m.contains("eac3") -> "EAC3"
                m.contains("ac3") -> "AC3"
                m.contains("flac") -> "FLAC"
                m.contains("alac") -> "ALAC"
                m.contains("vorbis") -> "VORBIS"
                m.contains("mpeg") -> "MP3"
                m.contains("raw") || m.contains("pcm") -> "PCM"
                else -> m.substringAfter('/').uppercase(Locale.ROOT)
            }
        } else {
            when {
                m.contains("hevc") || m.contains("h265") -> "H.265"
                m.contains("avc") || m.contains("h264") -> "H.264"
                m.contains("av01") || m.contains("av1") -> "AV1"
                m.contains("vp9") || m.contains("vp09") -> "VP9"
                m.contains("vp8") -> "VP8"
                else -> m.substringAfter('/').uppercase(Locale.ROOT)
            }
        }
    }

    fun formatExpiry(context: Context, expiresAtMs: Long, nowMs: Long = System.currentTimeMillis()): String {
        val remMs = expiresAtMs - nowMs
        if (remMs <= 0L) return context.getString(R.string.draft_expires_soon)
        val dayMs = 86_400_000.0
        return if (remMs >= dayMs) {
            context.getString(R.string.draft_expires_days_fmt, ceil(remMs / dayMs).toInt())
        } else {
            context.getString(R.string.draft_expires_hours_fmt, ceil(remMs / 3_600_000.0).toInt().coerceAtLeast(1))
        }
    }

    fun loadAndPrune(context: Context): List<DraftItem> = synchronized(lock) {
        val now = System.currentTimeMillis()
        val existing = readIndexLocked(context)
        val kept = mutableListOf<DraftItem>()
        var dirty = false
        for (item in existing) {
            val file = resolveFile(context, item)
            if (item.expiresAtMs <= now || !file.isFile) {
                try { if (file.exists()) file.delete() } catch (_: Throwable) { }
                item.thumbFileName?.let { tn -> try { File(thumbsDir(context), tn).delete() } catch (_: Throwable) { } }
                dirty = true
            } else {
                kept.add(item)
            }
        }
        if (dirty) writeIndexLocked(context, kept)
        kept.sortedByDescending { it.createdAtMs }
    }

    fun saveVideoDraft(context: Context, result: PreviewResult): Result<DraftItem> = saveDraft(
        context = context, sourceFile = result.tempFile, type = DraftMediaType.VIDEO,
        displayName = result.tempFile.name, mimeType = result.mimeType, codecLabel = result.codecLabel,
        sourceSizeBytes = result.sourceSizeBytes, outputSizeBytes = result.outputSizeBytes, durationMs = result.durationMs,
    )

    fun savePhotoDraft(context: Context, result: PreviewResult): Result<DraftItem> = saveDraft(
        context = context, sourceFile = result.tempFile, type = DraftMediaType.PHOTO,
        displayName = result.tempFile.name, mimeType = result.mimeType, codecLabel = result.codecLabel,
        sourceSizeBytes = result.sourceSizeBytes, outputSizeBytes = result.outputSizeBytes, durationMs = 0L,
    )

    fun saveDraft(
        context: Context, sourceFile: File, type: DraftMediaType, displayName: String,
        mimeType: String, codecLabel: String, sourceSizeBytes: Long, outputSizeBytes: Long, durationMs: Long,
    ): Result<DraftItem> = runCatching {
        require(sourceFile.isFile) { "Source file not found." }
        val now = System.currentTimeMillis()
        val id = "${now}_${Random.nextInt(1000, 10_000)}"
        val safeBase = displayName.substringAfterLast('/').substringAfterLast('\\')
            .replace(Regex("[^A-Za-z0-9._-]"), "_").ifBlank { "draft_${id}.bin" }
        val storedFileName = "${id}_$safeBase"
        val destFile = File(draftsDir(context), storedFileName)
        sourceFile.inputStream().use { src -> destFile.outputStream().use { dst -> src.copyTo(dst) } }

        val fullCodecLabel = if (type == DraftMediaType.PHOTO || codecLabel.contains('+') || codecLabel.contains('·')) {
            codecLabel
        } else {
            buildMediaCodecLabel(destFile, type, codecLabel)
        }
        val thumbName = generateThumbnail(context, destFile, type, id)
        val actualOutSize = destFile.length().takeIf { it > 0L } ?: outputSizeBytes
        val item = DraftItem(
            id = id, type = type, fileName = displayName, storedFileName = storedFileName,
            thumbFileName = thumbName, mimeType = mimeType, codecLabel = fullCodecLabel,
            sourceSizeBytes = sourceSizeBytes, outputSizeBytes = actualOutSize, durationMs = durationMs,
            createdAtMs = now, expiresAtMs = now + DRAFT_RETENTION_MS,
        )
        synchronized(lock) {
            val current = readIndexLocked(context).toMutableList()
            current.add(0, item)
            writeIndexLocked(context, current)
        }
        item
    }

    fun deleteDraft(context: Context, id: String): List<DraftItem> = synchronized(lock) {
        val current = readIndexLocked(context).toMutableList()
        val target = current.firstOrNull { it.id == id }
        if (target != null) {
            try { resolveFile(context, target).delete() } catch (_: Throwable) { }
            target.thumbFileName?.let { tn -> try { File(thumbsDir(context), tn).delete() } catch (_: Throwable) { } }
            current.removeAll { it.id == id }
            writeIndexLocked(context, current)
        }
        current.sortedByDescending { it.createdAtMs }
    }

    fun shareDraft(context: Context, item: DraftItem): Result<Unit> = runCatching {
        val file = resolveFile(context, item)
        require(file.isFile) { "Draft file not found." }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val sendIntent = Intent(Intent.ACTION_SEND).apply {
            type = item.mimeType
            putExtra(Intent.EXTRA_STREAM, uri)
            clipData = ClipData.newRawUri(item.fileName, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        val chooser = Intent.createChooser(sendIntent, item.fileName)
        if (context !is Activity) chooser.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(chooser)
    }

    fun openExternalAudioPreview(context: Context, item: DraftItem): Result<Unit> = runCatching {
        val file = resolveFile(context, item)
        require(file.isFile) { "Draft file not found." }
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val viewIntent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, item.mimeType)
            clipData = ClipData.newRawUri(item.fileName, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        if (context !is Activity) viewIntent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        context.startActivity(viewIntent)
    }

    fun decodeAvifToBitmap(file: File): Bitmap? = runCatching {
        val bytes = file.readBytes()
        val buffer = ByteBuffer.allocateDirect(bytes.size).apply {
            put(bytes)
            flip()
        }
        val info = AvifDecoder.Info()
        if (!AvifDecoder.getInfo(buffer, bytes.size, info)) return null
        val bmp = Bitmap.createBitmap(info.width, info.height, Bitmap.Config.ARGB_8888)
        if (AvifDecoder.decode(buffer, bytes.size, bmp)) bmp else null
    }.getOrNull()

    fun decodeSampledBitmap(file: File, maxSidePx: Int): Bitmap? {
        if (!file.isFile) return null
        if (file.extension.equals("avif", ignoreCase = true)) {
            decodeAvifToBitmap(file)?.let { return it }
        }
        return runCatching {
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
                ImageDecoder.decodeBitmap(ImageDecoder.createSource(file)) { decoder, info, _ ->
                    decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE
                    val maxDim = max(info.size.width, info.size.height)
                    if (maxDim > maxSidePx) {
                        val ratio = maxSidePx.toFloat() / maxDim.toFloat()
                        decoder.setTargetSize(
                            (info.size.width * ratio).roundToInt().coerceAtLeast(1),
                            (info.size.height * ratio).roundToInt().coerceAtLeast(1),
                        )
                    }
                }
            } else {
                val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
                BitmapFactory.decodeFile(file.absolutePath, bounds)
                var sample = 1
                val maxDim = max(bounds.outWidth, bounds.outHeight)
                while (maxDim / sample > maxSidePx * 2) sample *= 2
                val opts = BitmapFactory.Options().apply { inSampleSize = sample }
                BitmapFactory.decodeFile(file.absolutePath, opts)
            }
        }.getOrNull()
    }

    private fun decodeHeicWithFfmpeg(context: Context, file: File, maxSidePx: Int): Bitmap? {
        val ffmpegPath = context.applicationInfo.nativeLibraryDir
            ?.let { File(it, "libffmpeg.so").absolutePath }
            .orEmpty()
        if (!File(ffmpegPath).isFile) return null
        val tmpPng = File(context.cacheDir, "thumb_heic_${System.currentTimeMillis()}.png")
        return try {
            val proc = ProcessBuilder(
                ffmpegPath, "-nostdin", "-hide_banner", "-y",
                "-i", file.absolutePath,
                "-map", "0:v:0", "-frames:v", "1",
                "-vf", "scale='min($maxSidePx,iw)':-1",
                tmpPng.absolutePath,
            ).redirectErrorStream(true).start()
            proc.inputStream.bufferedReader().use { it.forEachLine { } }
            if (proc.waitFor() == 0 && tmpPng.isFile && tmpPng.length() > 0L) {
                decodeSampledBitmap(tmpPng, maxSidePx)
            } else null
        } catch (_: Throwable) {
            null
        } finally {
            try { if (tmpPng.exists()) tmpPng.delete() } catch (_: Throwable) {}
        }
    }

    private fun generateThumbnail(context: Context, file: File, type: DraftMediaType, id: String): String? {
        val raw: Bitmap = when (type) {
            DraftMediaType.VIDEO -> {
                val retriever = MediaMetadataRetriever()
                try {
                    retriever.setDataSource(file.absolutePath)
                    retriever.getFrameAtTime(0L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC) ?: retriever.getFrameAtTime(-1L)
                } catch (_: Throwable) { null } finally { try { retriever.release() } catch (_: Throwable) { } }
            }
            DraftMediaType.PHOTO -> decodeSampledBitmap(file, THUMB_MAX_PX)
                ?: decodeHeicWithFfmpeg(context, file, THUMB_MAX_PX)
            DraftMediaType.AUDIO -> {
                val retriever = MediaMetadataRetriever()
                val artBytes = try {
                    retriever.setDataSource(file.absolutePath)
                    retriever.embeddedPicture
                } catch (_: Throwable) { null } finally { try { retriever.release() } catch (_: Throwable) { } }
                artBytes?.let { runCatching { BitmapFactory.decodeByteArray(it, 0, it.size) }.getOrNull() }
            }
        } ?: return null

        val thumbName = "$id.jpg"
        val thumbFile = File(thumbsDir(context), thumbName)
        return try {
            val maxDim = max(raw.width, raw.height).coerceAtLeast(1)
            val scaled = if (maxDim > THUMB_MAX_PX) {
                val scale = THUMB_MAX_PX.toFloat() / maxDim.toFloat()
                Bitmap.createScaledBitmap(raw, (raw.width * scale).roundToInt().coerceAtLeast(1), (raw.height * scale).roundToInt().coerceAtLeast(1), true)
            } else raw
            FileOutputStream(thumbFile).use { out -> scaled.compress(Bitmap.CompressFormat.JPEG, 82, out) }
            if (scaled !== raw) scaled.recycle()
            thumbName
        } catch (_: Throwable) {
            try { thumbFile.delete() } catch (_: Throwable) { }
            null
        } finally {
            raw.recycle()
        }
    }

    private fun readIndexLocked(context: Context): List<DraftItem> = runCatching {
        val file = indexFile(context)
        if (!file.isFile) return emptyList()
        val arr = JSONArray(file.readText())
        buildList {
            for (i in 0 until arr.length()) {
                arr.optJSONObject(i)?.let(DraftItem::fromJson)?.let(this::add)
            }
        }
    }.getOrDefault(emptyList())

    private fun writeIndexLocked(context: Context, items: List<DraftItem>) {
        try {
            val arr = JSONArray()
            items.forEach { arr.put(it.toJson()) }
            val target = indexFile(context)
            val tmp = File(draftsDir(context), "$INDEX_FILE_NAME.tmp")
            tmp.writeText(arr.toString())
            if (!tmp.renameTo(target)) {
                target.writeText(arr.toString())
                tmp.delete()
            }
        } catch (_: Throwable) { }
    }
}

@Stable
class DraftTabState(
    private val context: Context, private val haptic: HapticFeedback, private val scope: CoroutineScope,
) {
    var allDrafts by mutableStateOf<List<DraftItem>>(emptyList()); private set
    var isLoading by mutableStateOf(false); private set
    var savingDraftId by mutableStateOf<String?>(null); private set
    var savedDraftIds by mutableStateOf<Set<String>>(emptySet()); private set
    var pendingDelete by mutableStateOf<DraftItem?>(null); private set
    var previewVideoDraft by mutableStateOf<DraftItem?>(null); private set
    var previewPhotoDraft by mutableStateOf<DraftItem?>(null); private set

    fun filteredDrafts(type: DraftMediaType): List<DraftItem> = allDrafts.filter { it.type == type }

    fun refresh() {
        isLoading = true
        val appContext = context.applicationContext
        scope.launch {
            val items = withContext(Dispatchers.IO) { AeroshiDraftStore.loadAndPrune(appContext) }
            allDrafts = items
            isLoading = false
        }
    }

    fun onPreviewClick(item: DraftItem) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        when (item.type) {
            DraftMediaType.VIDEO -> previewVideoDraft = item
            DraftMediaType.PHOTO -> previewPhotoDraft = item
            DraftMediaType.AUDIO -> AeroshiDraftStore.openExternalAudioPreview(context, item).onFailure {
                Toast.makeText(context, context.getString(R.string.draft_toast_no_player), Toast.LENGTH_SHORT).show()
            }
        }
    }

    fun dismissVideoPreview() { previewVideoDraft = null }
    fun dismissPhotoPreview() { previewPhotoDraft = null }

    fun onSaveClick(item: DraftItem) {
        if (savingDraftId != null) return
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        savingDraftId = item.id
        val appContext = context.applicationContext
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                AeroshiMediaHelper.saveFileToPublicMediaStore(
                    context = appContext, sourceFile = AeroshiDraftStore.resolveFile(appContext, item),
                    displayName = item.fileName, mimeType = item.mimeType, folder = item.type.folder,
                )
            }
            savingDraftId = null
            result.onSuccess { location ->
                savedDraftIds = savedDraftIds + item.id
                Toast.makeText(context, context.getString(R.string.preview_toast_saved_fmt, location), Toast.LENGTH_LONG).show()
            }.onFailure { err ->
                Toast.makeText(context, err.message ?: context.getString(R.string.preview_toast_save_failed), Toast.LENGTH_LONG).show()
            }
        }
    }

    fun onShareClick(item: DraftItem) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        AeroshiDraftStore.shareDraft(context, item).onFailure {
            Toast.makeText(context, context.getString(R.string.draft_toast_share_failed), Toast.LENGTH_SHORT).show()
        }
    }

    fun onRequestDelete(item: DraftItem) {
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        pendingDelete = item
    }

    fun onCancelDelete() { pendingDelete = null }

    fun onConfirmDelete() {
        val target = pendingDelete ?: return
        pendingDelete = null
        val appContext = context.applicationContext
        scope.launch {
            val updated = withContext(Dispatchers.IO) { AeroshiDraftStore.deleteDraft(appContext, target.id) }
            allDrafts = updated
            savedDraftIds = savedDraftIds - target.id
            Toast.makeText(context, context.getString(R.string.draft_toast_deleted), Toast.LENGTH_SHORT).show()
        }
    }
}

@Composable
fun rememberDraftTabState(): DraftTabState {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val state = remember(context, haptic, scope) { DraftTabState(context, haptic, scope) }
    LaunchedEffect(Unit) { state.refresh() }
    return state
}
