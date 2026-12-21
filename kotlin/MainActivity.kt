package com.scott.aeroshi

import android.content.ContentValues
import android.content.Context
import android.net.Uri
import android.os.Bundle
import android.os.Environment
import android.provider.MediaStore
import android.provider.OpenableColumns
import android.webkit.MimeTypeMap
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.lifecycleScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.util.Locale

private val TestPresets = listOf(
    PresetConfig(
        name = "1. H.265 (libx265 + FDK-AAC)",
        videoCodec = "h265",
        crf = 25,
        encoderPreset = "slow",
        colorBt709 = true,
        colorRange = "tv",
        audioMode = "encode",
        audioCodec = "libfdk_aac",
        audioBitrateKbps = 128,
        sampleRate = 48000,
        useSoxr = true,
        stripMetadata = true
    ),
    PresetConfig(
        name = "2. H.264 (libx264 + AAC)",
        videoCodec = "h264",
        crf = 23,
        encoderPreset = "fast",
        colorBt709 = true,
        colorRange = "tv",
        audioMode = "encode",
        audioCodec = "aac",
        audioBitrateKbps = 128,
        sampleRate = 48000,
        useSoxr = true,
        stripMetadata = true
    ),
    PresetConfig(
        name = "3. AV1 (SVT-AV1 + Opus)",
        videoCodec = "av1",
        crf = 32,
        encoderPreset = "8",
        colorBt709 = true,
        colorRange = "tv",
        audioMode = "encode",
        audioCodec = "libopus",
        audioBitrateKbps = 96,
        sampleRate = 48000,
        useSoxr = true,
        stripMetadata = true
    ),
    PresetConfig(
        name = "4. Copy (Hapus Metadata)",
        videoCodec = "copy",
        crf = null,
        encoderPreset = null,
        colorBt709 = false,
        colorRange = "keep",
        audioMode = "copy",
        audioCodec = "copy",
        audioBitrateKbps = null,
        sampleRate = null,
        useSoxr = false,
        stripMetadata = true
    )
)

private val ImageTestPresets = listOf(
    PresetConfig(
        name = "1. AVIF (libaom-av1 Signature)",
        jobMode = "image",
        imageCodec = "avif",
        imageParamsEnabled = true,
        imageTuneProfile = "signature",
        imageKeepAlpha = true,
        stripMetadata = true
    ),
    PresetConfig(
        name = "2. WebP (libwebp Signature)",
        jobMode = "image",
        imageCodec = "webp",
        imageParamsEnabled = true,
        imageTuneProfile = "signature",
        imageKeepAlpha = true,
        stripMetadata = true
    ),
    PresetConfig(
        name = "3. JPG (mjpeg Signature)",
        jobMode = "image",
        imageCodec = "jpg",
        imageParamsEnabled = true,
        imageTuneProfile = "signature",
        imageKeepAlpha = false,
        imageBgColor = "#FFFFFF",
        stripMetadata = true
    ),
    PresetConfig(
        name = "4. PNG (png Signature)",
        jobMode = "image",
        imageCodec = "png",
        imageParamsEnabled = true,
        imageTuneProfile = "signature",
        imageKeepAlpha = true,
        stripMetadata = true
    )
)

class MainActivity : ComponentActivity() {

    private var nativeInitError: String? = null

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )

        try {
            RustBridge.init()
        } catch (t: Throwable) {
            nativeInitError = t.message ?: t::class.java.simpleName
        }
            setContent {

            MaterialTheme(
                colorScheme = darkColorScheme(
                    primary = Color(0xFFFF7A18),
                    background = Color(0xFF070A0F),
                    surface = Color(0xFF141821)
                )
            ) {
                Surface(modifier = Modifier.fillMaxSize()) {
                    AeroshiTestScreen()
                }
            }
        }
    }

    @Composable
    private fun AeroshiTestScreen() {
        var selectedFileName by remember { mutableStateOf<String?>(null) }
        var selectedInputPath by remember { mutableStateOf<String?>(null) }
        var selectedMimeType by remember { mutableStateOf<String?>(null) }
        var isSelectedImage by remember { mutableStateOf(false) }
        var mediaProbe by remember { mutableStateOf<MediaProbe?>(null) }

        var selectedPresetIndex by remember { mutableIntStateOf(0) }
        var isBusy by remember { mutableStateOf(false) }
        var isEncoding by remember { mutableStateOf(false) }
        var statusText by remember {
            mutableStateOf(
                nativeInitError?.let { "Gagal load libcore.so: $it" }
                    ?: "Pilih video atau foto untuk mulai tes FFmpeg."
            )
        }
        var progress by remember { mutableStateOf<ProgressEvent?>(null) }

        val pickerLauncher = rememberLauncherForActivityResult(
            contract = ActivityResultContracts.OpenDocument()
        ) { uri: Uri? ->
            if (uri == null || isBusy) return@rememberLauncherForActivityResult

            isBusy = true
            progress = null
            mediaProbe = null
            statusText = "Menyalin file & membaca info media..."

            lifecycleScope.launch {
                val copied = withContext(Dispatchers.IO) {
                    copyUriToCache(this@MainActivity, uri)
                }

                if (copied == null) {
                    isBusy = false
                    statusText = "Gagal menyalin file yang dipilih."
                    return@launch
                }

                selectedFileName = copied.displayName
                selectedInputPath = copied.file.absolutePath
                selectedMimeType = copied.mimeType
                val pickedExt = copied.file.extension.lowercase(Locale.US)
                isSelectedImage = copied.mimeType.startsWith("image/") ||
                    pickedExt in setOf("avif", "webp", "jpg", "jpeg", "png", "heic", "heif")
                selectedPresetIndex = 0

                val initErr = nativeInitError
                if (initErr != null) {
                    isBusy = false
                    statusText = "File siap, tapi libcore.so belum termuat: $initErr"
                    return@launch
                }

                val probeResult = withContext(Dispatchers.IO) {
                    RustBridge.probe(this@MainActivity, copied.file.absolutePath)
                }

                isBusy = false
                if (probeResult.ok && probeResult.data != null) {
                    mediaProbe = probeResult.data
                    statusText = "Siap dikompres. Pilih preset lalu tekan Mulai."
                } else {
                    statusText = "Info media gagal dibaca (${probeResult.code})" +
                        (probeResult.detail?.let { "\n$it" } ?: "")
                }
            }
        }

        Scaffold(modifier = Modifier.fillMaxSize()) { innerPadding ->
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(innerPadding)
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text(
                    text = "Aeroshi — Uji FFmpeg",
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.Bold
                )

                // 1. Pilih File Input
                Button(
                    onClick = { pickerLauncher.launch(arrayOf("video/*", "image/*")) },
                    enabled = !isBusy,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(if (selectedFileName == null) "Pilih Video / Foto" else "Ganti File")
                }

                // Info file terpilih
                if (selectedFileName != null) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.surface
                        )
                    ) {
                        Column(
                            modifier = Modifier.padding(12.dp),
                            verticalArrangement = Arrangement.spacedBy(4.dp)
                        ) {
                            Text(
                                text = selectedFileName.orEmpty(),
                                fontWeight = FontWeight.SemiBold
                            )
                            Text(
                                text = "Tipe: ${if (isSelectedImage) "Foto" else "Video"} (${selectedMimeType ?: "-"})",
                                style = MaterialTheme.typography.bodySmall
                            )
                            mediaProbe?.let { info ->
                                if (isSelectedImage) {
                                    Text(
                                        text = "${info.width}×${info.height} • Codec: ${info.videoCodec} • Alpha: ${if (info.hasAlpha) "Ya" else "Tidak"}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Text(
                                        text = "Ukuran: ${formatBytes(info.sizeBytes)}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                } else {
                                    Text(
                                        text = "${info.width}×${info.height} • ${
                                            String.format(Locale.US, "%.2f", info.fps)
                                        } fps • ${formatDuration(info.durationMs)}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                    Text(
                                        text = "Video: ${info.videoCodec} • Audio: ${info.audioCodec ?: "-"} • ${formatBytes(info.sizeBytes)}",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }
                    }
                }

                HorizontalDivider()

                // 2. Pilih 1 dari 4 Preset
                Text(
                    text = "Pilih Preset Tes",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold
                )

                val activePresets = if (isSelectedImage) ImageTestPresets else TestPresets
                activePresets.forEachIndexed { index, preset ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .selectable(
                                selected = index == selectedPresetIndex,
                                enabled = !isBusy,
                                role = Role.RadioButton,
                                onClick = { selectedPresetIndex = index }
                            )
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(
                            selected = index == selectedPresetIndex,
                            onClick = null,
                            enabled = !isBusy
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Text(
                            text = preset.name,
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }

                // 3. Tombol Mulai / Batal
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Button(
                        onClick = {
                            val inputPath = selectedInputPath ?: return@Button
                            val initErr = nativeInitError
                            if (initErr != null) {
                                statusText = "libcore.so gagal dimuat: $initErr"
                                return@Button
                            }

                            val activePresets = if (isSelectedImage) ImageTestPresets else TestPresets
                            val effectivePreset = activePresets.getOrElse(selectedPresetIndex) {
                                activePresets.first()
                            }

                            val saveAsImage = isSelectedImage
                            val outExt = when {
                                saveAsImage -> effectivePreset.imageCodec
                                effectivePreset.videoCodec == "copy" ->
                                    File(inputPath).extension.ifBlank { "mp4" }
                                else -> "mp4"
                            }
                            val outMime = when {
                                saveAsImage -> when (effectivePreset.imageCodec) {
                                    "avif" -> "image/avif"
                                    "webp" -> "image/webp"
                                    "png" -> "image/png"
                                    else -> "image/jpeg"
                                }
                                effectivePreset.videoCodec == "copy" ->
                                    selectedMimeType?.takeIf { it.startsWith("video/") } ?: "video/mp4"
                                else -> "video/mp4"
                            }

                            val tempDir = File(cacheDir, "ffmpeg_tmp").apply { mkdirs() }
                            val tempOut = File(tempDir, "aeroshi_out_${System.currentTimeMillis()}.$outExt")

                            val request = JobRequest(
                                inputPath = inputPath,
                                outputPath = tempOut.absolutePath,
                                tempDir = tempDir.absolutePath,
                                durationMs = mediaProbe?.durationMs?.takeIf { it > 0L },
                                sourceFps = mediaProbe?.fps?.takeIf { it.isFinite() && it > 0.0 },
                                inputHasAlpha = mediaProbe?.hasAlpha,
                                preset = effectivePreset
                            )

                            isBusy = true
                            isEncoding = true
                            progress = null
                            statusText = "Menjalankan ${effectivePreset.name}..."

                            lifecycleScope.launch {
                                try {
                                    val result = withContext(Dispatchers.IO) {
                                        RustBridge.compress(
                                            context = this@MainActivity,
                                            request = request
                                        ) { event ->
                                            runOnUiThread {
                                                if (isEncoding) {
                                                    progress = event
                                                    statusText = "Stage: ${event.stage} • ${
                                                        String.format(Locale.US, "%.1f", event.percent)
                                                    }%"
                                                }
                                            }
                                        }
                                    }

                                    if (!result.ok) {
                                        statusText = "Gagal (${result.code})" +
                                            (result.detail?.let { "\n$it" } ?: "")
                                        return@launch
                                    }

                                    if (!tempOut.exists() || tempOut.length() == 0L) {
                                        statusText = "Proses selesai tapi file output kosong."
                                        return@launch
                                    }

                                    statusText = "Menyimpan ke folder output..."
                                    val displayName = "Aeroshi_${System.currentTimeMillis()}.$outExt"
                                    val savedLocation = withContext(Dispatchers.IO) {
                                        saveToMediaStore(
                                            context = this@MainActivity,
                                            source = tempOut,
                                            displayName = displayName,
                                            mimeType = outMime,
                                            isImage = saveAsImage
                                        )
                                    }

                                    statusText = if (savedLocation != null) {
                                        "Berhasil disimpan!\n$savedLocation (${formatBytes(tempOut.length())})"
                                    } else {
                                        "Render sukses, tapi gagal menyimpan ke MediaStore."
                                    }
                                } finally {
                                    tempOut.delete()
                                    isBusy = false
                                    isEncoding = false
                                }
                            }
                        },
                        enabled = !isBusy && selectedInputPath != null && nativeInitError == null,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Mulai")
                    }

                    if (isEncoding) {
                        OutlinedButton(
                            onClick = {
                                statusText = "Membatalkan proses..."
                                RustBridge.cancel()
                            }
                        ) {
                            Text("Batal")
                        }
                    }
                }

                // 4. Status & Progress
                if (isEncoding) {
                    val p = progress
                    if (p != null && p.percent > 0.0) {
                        LinearProgressIndicator(
                            progress = { (p.percent / 100.0).toFloat().coerceIn(0f, 1f) },
                            modifier = Modifier.fillMaxWidth()
                        )
                    } else {
                        LinearProgressIndicator(modifier = Modifier.fillMaxWidth())
                    }

                    p?.let {
                        Text(
                            text = "Frame: ${it.frame} • ${
                                String.format(Locale.US, "%.1f", it.fps)
                            } fps • Speed: ${it.speed} • ${formatBytes(it.sizeBytes)}",
                            style = MaterialTheme.typography.bodySmall
                        )
                    }
                }

                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    text = statusText,
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }
    }
}

private data class CopiedInput(
    val file: File,
    val displayName: String,
    val mimeType: String
)

private fun copyUriToCache(context: Context, uri: Uri): CopiedInput? = runCatching {
    val resolver = context.contentResolver
    val mimeType = resolver.getType(uri) ?: "application/octet-stream"
    val displayName = queryDisplayName(context, uri) ?: "input_media"

    val extFromName = File(displayName).extension.takeIf { it.isNotBlank() }
    val extFromMime = MimeTypeMap.getSingleton().getExtensionFromMimeType(mimeType)
    val ext = (extFromName ?: extFromMime ?: "bin").lowercase(Locale.US)

    // Hapus file input lama agar cache tidak menumpuk
    context.cacheDir.listFiles { f -> f.name.startsWith("input_tmp.") }?.forEach { it.delete() }

    val dest = File(context.cacheDir, "input_tmp.$ext")
    resolver.openInputStream(uri)?.use { input ->
        dest.outputStream().use { output ->
            input.copyTo(output)
        }
    } ?: return null

    if (dest.length() == 0L) {
        dest.delete()
        return null
    }

    CopiedInput(file = dest, displayName = displayName, mimeType = mimeType)
}.getOrNull()

private fun queryDisplayName(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(
        uri,
        arrayOf(OpenableColumns.DISPLAY_NAME),
        null,
        null,
        null
    )?.use { cursor ->
        if (cursor.moveToFirst()) {
            val idx = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (idx >= 0) cursor.getString(idx) else null
        } else {
            null
        }
    }
}.getOrNull()

private fun saveToMediaStore(
    context: Context,
    source: File,
    displayName: String,
    mimeType: String,
    isImage: Boolean
): String? {
    val resolver = context.contentResolver
    val collection = if (isImage) {
        MediaStore.Images.Media.EXTERNAL_CONTENT_URI
    } else {
        MediaStore.Video.Media.EXTERNAL_CONTENT_URI
    }
    val relativePath = if (isImage) {
        "${Environment.DIRECTORY_PICTURES}/Aeroshi"
    } else {
        "${Environment.DIRECTORY_MOVIES}/Aeroshi"
    }

    val values = ContentValues().apply {
        put(MediaStore.MediaColumns.DISPLAY_NAME, displayName)
        put(MediaStore.MediaColumns.MIME_TYPE, mimeType)
        put(MediaStore.MediaColumns.RELATIVE_PATH, relativePath)
        put(MediaStore.MediaColumns.IS_PENDING, 1)
    }

    val itemUri = resolver.insert(collection, values) ?: return null
    return try {
        val stream = resolver.openOutputStream(itemUri)
            ?: throw IllegalStateException("Output stream null")
        stream.use { output ->
            source.inputStream().use { input ->
                input.copyTo(output)
            }
        }
        values.clear()
        values.put(MediaStore.MediaColumns.IS_PENDING, 0)
        resolver.update(itemUri, values, null, null)
        "$relativePath/$displayName"
    } catch (_: Throwable) {
        resolver.delete(itemUri, null, null)
        null
    }
}

private fun formatDuration(ms: Long): String {
    if (ms <= 0L) return "-"
    val totalSec = ms / 1000L
    val m = totalSec / 60L
    val s = totalSec % 60L
    return String.format(Locale.US, "%d:%02d", m, s)
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    val mb = bytes / (1024.0 * 1024.0)
    return if (mb >= 1.0) {
        String.format(Locale.US, "%.2f MB", mb)
    } else {
        String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    }
}
