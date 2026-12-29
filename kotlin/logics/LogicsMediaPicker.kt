package com.scott.aeroshi.logics

import android.Manifest
import android.content.ContentUris
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import android.os.Build
import android.provider.MediaStore
import android.util.Size
import androidx.annotation.StringRes
import androidx.core.content.ContextCompat
import com.scott.aeroshi.R
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.File

enum class MediaPickerMode(@StringRes val titleRes: Int, @StringRes val emptyRes: Int) {
    VIDEO(R.string.picker_title_video, R.string.picker_empty_video),
    PHOTO(R.string.picker_title_photo, R.string.picker_empty_photo),
    AUDIO(R.string.picker_title_audio, R.string.picker_empty_audio),
}

data class MediaPickerItem(
    val id: Long,
    val contentUri: Uri,
    val displayName: String,
    val path: String?,
    val sizeBytes: Long,
    val durationMs: Long,
    val width: Int,
    val height: Int,
    val bucketName: String,
    val dateAddedSec: Long,
    val mode: MediaPickerMode,
) {
    val hasReadablePath: Boolean
        get() = !path.isNullOrBlank() && File(path).let { it.isFile && it.canRead() }
}

data class MediaPickerFolder(
    val name: String,
    val count: Int,
)

object AeroshiMediaPickerHelper {

    fun requiredPermissionsFor(mode: MediaPickerMode): Array<String> {
        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            when (mode) {
                MediaPickerMode.VIDEO -> arrayOf(Manifest.permission.READ_MEDIA_VIDEO)
                MediaPickerMode.PHOTO -> arrayOf(Manifest.permission.READ_MEDIA_IMAGES)
                MediaPickerMode.AUDIO -> arrayOf(Manifest.permission.READ_MEDIA_AUDIO)
            }
        } else {
            arrayOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    fun hasPermission(context: Context, mode: MediaPickerMode): Boolean {
        return requiredPermissionsFor(mode).all { perm ->
            ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
        }
    }

    suspend fun queryMedia(
        context: Context,
        mode: MediaPickerMode,
    ): List<MediaPickerItem> = withContext(Dispatchers.IO) {
        val results = mutableListOf<MediaPickerItem>()
        val collection = when (mode) {
            MediaPickerMode.VIDEO -> MediaStore.Video.Media.EXTERNAL_CONTENT_URI
            MediaPickerMode.PHOTO -> MediaStore.Images.Media.EXTERNAL_CONTENT_URI
            MediaPickerMode.AUDIO -> MediaStore.Audio.Media.EXTERNAL_CONTENT_URI
        }

        @Suppress("DEPRECATION")
        val dataCol = MediaStore.MediaColumns.DATA

        val projection = buildList {
            add(MediaStore.MediaColumns._ID)
            add(MediaStore.MediaColumns.DISPLAY_NAME)
            add(dataCol)
            add(MediaStore.MediaColumns.SIZE)
            add(MediaStore.MediaColumns.DATE_ADDED)
            add(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
            if (mode == MediaPickerMode.VIDEO || mode == MediaPickerMode.AUDIO) {
                add(MediaStore.MediaColumns.DURATION)
            }
            if (mode == MediaPickerMode.VIDEO || mode == MediaPickerMode.PHOTO) {
                add(MediaStore.MediaColumns.WIDTH)
                add(MediaStore.MediaColumns.HEIGHT)
            }
        }.toTypedArray()

        val sortOrder = "${MediaStore.MediaColumns.DATE_ADDED} DESC"

        try {
            context.contentResolver.query(collection, projection, null, null, sortOrder)?.use { c ->
                val idIdx = c.getColumnIndexOrThrow(MediaStore.MediaColumns._ID)
                val nameIdx = c.getColumnIndex(MediaStore.MediaColumns.DISPLAY_NAME)
                val dataIdx = c.getColumnIndex(dataCol)
                val sizeIdx = c.getColumnIndex(MediaStore.MediaColumns.SIZE)
                val dateIdx = c.getColumnIndex(MediaStore.MediaColumns.DATE_ADDED)
                val bucketIdx = c.getColumnIndex(MediaStore.MediaColumns.BUCKET_DISPLAY_NAME)
                val durIdx = c.getColumnIndex(MediaStore.MediaColumns.DURATION)
                val wIdx = c.getColumnIndex(MediaStore.MediaColumns.WIDTH)
                val hIdx = c.getColumnIndex(MediaStore.MediaColumns.HEIGHT)

                while (c.moveToNext()) {
                    val id = c.getLong(idIdx)
                    val uri = ContentUris.withAppendedId(collection, id)
                    val name = if (nameIdx >= 0 && !c.isNull(nameIdx)) c.getString(nameIdx) else "media_$id"
                    val path = if (dataIdx >= 0 && !c.isNull(dataIdx)) c.getString(dataIdx) else null
                    val size = if (sizeIdx >= 0 && !c.isNull(sizeIdx)) c.getLong(sizeIdx) else 0L
                    val dateAdded = if (dateIdx >= 0 && !c.isNull(dateIdx)) c.getLong(dateIdx) else 0L
                    val bucket = if (bucketIdx >= 0 && !c.isNull(bucketIdx)) c.getString(bucketIdx).orEmpty().ifBlank { "Other" } else "Other"
                    val duration = if (durIdx >= 0 && !c.isNull(durIdx)) c.getLong(durIdx) else 0L
                    val width = if (wIdx >= 0 && !c.isNull(wIdx)) c.getInt(wIdx) else 0
                    val height = if (hIdx >= 0 && !c.isNull(hIdx)) c.getInt(hIdx) else 0

                    // Lewati file 0 byte / rusak
                    if (size <= 0L && (path.isNullOrBlank() || !File(path).isFile)) continue

                    results.add(
                        MediaPickerItem(
                            id = id,
                            contentUri = uri,
                            displayName = name,
                            path = path,
                            sizeBytes = size,
                            durationMs = duration,
                            width = width,
                            height = height,
                            bucketName = bucket,
                            dateAddedSec = dateAdded,
                            mode = mode,
                        )
                    )
                }
            }
        } catch (_: Throwable) { }
        results
    }

    fun buildFolders(items: List<MediaPickerItem>, allLabel: String): List<MediaPickerFolder> {
        if (items.isEmpty()) return emptyList()
        val grouped = items.groupBy { it.bucketName }
            .map { (name, list) -> MediaPickerFolder(name = name, count = list.size) }
            .sortedByDescending { it.count }
        return listOf(MediaPickerFolder(name = allLabel, count = items.size)) + grouped
    }

    @Suppress("DEPRECATION")
    suspend fun loadThumbnail(context: Context, item: MediaPickerItem, sizePx: Int = 240): Bitmap? =
        withContext(Dispatchers.IO) {
            if (item.mode == MediaPickerMode.AUDIO) return@withContext null
            runCatching {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
                    context.contentResolver.loadThumbnail(item.contentUri, Size(sizePx, sizePx), null)
                } else {
                    when (item.mode) {
                        MediaPickerMode.VIDEO -> MediaStore.Video.Thumbnails.getThumbnail(
                            context.contentResolver,
                            item.id,
                            MediaStore.Video.Thumbnails.MINI_KIND,
                            null
                        )
                        MediaPickerMode.PHOTO -> MediaStore.Images.Thumbnails.getThumbnail(
                            context.contentResolver,
                            item.id,
                            MediaStore.Images.Thumbnails.MINI_KIND,
                            null
                        )
                        MediaPickerMode.AUDIO -> null
                    }
                }
            }.getOrNull()
        }
}
