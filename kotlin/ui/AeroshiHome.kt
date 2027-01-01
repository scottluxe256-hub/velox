package com.scott.aeroshi.ui

import android.widget.Toast
import androidx.activity.compose.BackHandler
import androidx.annotation.StringRes
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.composables.icons.lucide.Check
import com.composables.icons.lucide.Download
import com.composables.icons.lucide.History
import com.composables.icons.lucide.Lucide
import com.scott.aeroshi.R
import com.scott.aeroshi.logics.*
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

internal const val AEROSHI_PREFS = "aeroshi_home_prefs"
internal const val KEY_LAST_ADV_JSON = "last_advanced_json"
internal const val KEY_LAST_OUT_JSON = "last_output_json"
internal const val KEY_LAST_MOVFLAGS = "last_mp4_movflags"
internal const val KEY_LAST_PHOTO_JSON = "last_photo_preset_json"
internal const val KEY_LAST_PHOTO_ADV_JSON = "last_photo_advanced_json"
internal const val KEY_LAST_AUDIO_JSON = "last_audio_preset_json"

enum class VideoConfigTab(@StringRes val labelRes: Int) {
    GENERAL(R.string.tab_general), ADVANCED(R.string.tab_advanced), OUTPUT(R.string.tab_output),
}

enum class PhotoConfigTab(@StringRes val labelRes: Int) {
    GENERAL(R.string.tab_general), ADVANCED(R.string.tab_advanced),
}

enum class AudioConfigTab(@StringRes val labelRes: Int) {
    GENERAL(R.string.tab_general), ADVANCED(R.string.tab_advanced),
}

@Composable
internal fun AeroshiPresetStatusBar(state: OneGeneralState, modifier: Modifier = Modifier) {
    val srcName = state.sourcePresetName
    val label = when {
        state.isCustom && srcName != null -> stringResource(R.string.general_modified_from_fmt, srcName)
        state.isCustom -> stringResource(R.string.general_custom_badge)
        srcName != null -> stringResource(R.string.general_preset_active_fmt, srcName)
        else -> state.activeConfigName
    }
    val canReset = state.controlsEnabled && state.canResetToSource
    val labelColor by animateColorAsState(if (state.isCustom) AeroshiColors.TextActiveTab else AeroshiColors.TextMuted, tween(140), label = "statusTxt")
    val resetTxt by animateColorAsState(if (canReset) AeroshiColors.TextActiveTab else AeroshiColors.TextMuted.copy(0.40f), tween(140), label = "resetTxt")
    val resetBdr by animateColorAsState(if (canReset) AeroshiColors.SlateBorderStrong else AeroshiColors.SlateBorder.copy(0.40f), tween(140), label = "resetBdr")

    Row(modifier.fillMaxWidth().heightIn(min = 28.dp).padding(horizontal = 2.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = labelColor, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f).padding(end = 10.dp))
        Text(
            stringResource(R.string.general_reset_preset), color = resetTxt, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1,
            modifier = Modifier.clip(RoundedCornerShape(8.dp)).border(1.dp, resetBdr, RoundedCornerShape(8.dp))
                .clickable(enabled = canReset, interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = state::resetToSourcePreset)
                .padding(9.dp, 4.dp),
        )
    }
}

@Composable
internal fun PhotoCompressPreviewDialog(
    result: PreviewResult,
    onClearInput: () -> Unit,
    onDraftSaved: () -> Unit,
    onClose: () -> Unit,
) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var isSaving by remember { mutableStateOf(false) }
    var isSaved by remember { mutableStateOf(false) }
    var isDrafting by remember { mutableStateOf(false) }
    var isDrafted by remember { mutableStateOf(false) }
    var isClosing by remember { mutableStateOf(false) }

    var fallbackPngFile by remember { mutableStateOf<File?>(null) }
    var decodeError by remember { mutableStateOf<String?>(null) }

    val bmp by produceState<android.graphics.Bitmap?>(null, result.tempFile.absolutePath) {
        value = withContext(Dispatchers.IO) {
            val isAvif = result.outputExt.equals("avif", ignoreCase = true)
            if (isAvif) {
                val avifBmp = AeroshiDraftStore.decodeAvifToBitmap(result.tempFile)
                if (avifBmp != null) return@withContext avifBmp
            }
            val direct = AeroshiDraftStore.decodeSampledBitmap(result.tempFile, 2048)
            if (direct != null) return@withContext direct
            // Fallback FFmpeg untuk HEIC (10-bit / 4:4:4 / pc range)
            val ffmpegPath = ctx.applicationInfo.nativeLibraryDir
                ?.let { File(it, "libffmpeg.so").absolutePath }
                .orEmpty()
            if (File(ffmpegPath).isFile) {
                val tmpPng = File(ctx.cacheDir, "preview_heic_${System.currentTimeMillis()}.png")
                val ok = runCatching {
                    val proc = ProcessBuilder(
                        ffmpegPath, "-nostdin", "-hide_banner", "-y",
                        "-i", result.tempFile.absolutePath,
                        "-map", "0:v:0", "-frames:v", "1",
                        "-vf", "scale='min(2048,iw)':-1",
                        tmpPng.absolutePath,
                    ).redirectErrorStream(true).start()
                    proc.inputStream.bufferedReader().use { it.forEachLine { } }
                    proc.waitFor() == 0 && tmpPng.isFile && tmpPng.length() > 0L
                }.getOrDefault(false)
                if (ok) {
                    fallbackPngFile = tmpPng
                    AeroshiDraftStore.decodeSampledBitmap(tmpPng, 2048)?.let { return@withContext it }
                } else {
                    try { tmpPng.delete() } catch (_: Throwable) {}
                }
            }
            decodeError = ctx.getString(R.string.preview_decode_failed_fmt, result.outputExt.uppercase())
            null
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            fallbackPngFile?.let { f ->
                try { if (f.exists()) f.delete() } catch (_: Throwable) {}
            }
            bmp?.let {
                if (!it.isRecycled) it.recycle()
            }
        }
    }

    val handleClose: () -> Unit = {
        if (!isSaving && !isDrafting && !isClosing) {
            val appContext = ctx.applicationContext
            val outFile = result.tempFile
            val pngTmp = fallbackPngFile

            if (isSaved || isDrafted) {
                // Sudah Save / Draft: langsung hapus output temp + png fallback
                isClosing = true
                CoroutineScope(NonCancellable + Dispatchers.IO).launch {
                    try { if (outFile.exists()) outFile.delete() } catch (_: Throwable) {}
                    try { pngTmp?.let { if (it.exists()) it.delete() } } catch (_: Throwable) {}
                }
                onClose()
            } else {
                // Belum Save / Draft: otomatis masuk filesDir (Draft Photo 7 hari) + hapus cache input & output
                isClosing = true
                isDrafting = true
                CoroutineScope(NonCancellable + Dispatchers.IO).launch {
                    val saved = AeroshiDraftStore.savePhotoDraft(appContext, result)
                    if (saved.isSuccess) {
                        try { if (outFile.exists()) outFile.delete() } catch (_: Throwable) {}
                    }
                    try { pngTmp?.let { if (it.exists()) it.delete() } } catch (_: Throwable) {}
                    withContext(Dispatchers.Main) {
                        isDrafting = false
                        saved.onSuccess {
                            onClearInput()
                            onDraftSaved()
                            Toast.makeText(appContext, appContext.getString(R.string.preview_toast_auto_drafted), Toast.LENGTH_SHORT).show()
                            onClose()
                        }.onFailure { err ->
                            isClosing = false
                            Toast.makeText(appContext, err.message ?: appContext.getString(R.string.preview_toast_draft_failed), Toast.LENGTH_LONG).show()
                        }
                    }
                }
            }
        }
    }

    val meta = remember(result) {
        when {
            result.sourceSizeBytes > 0L && result.outputSizeBytes > 0L ->
                "${formatFileSize(result.sourceSizeBytes)} → ${formatFileSize(result.outputSizeBytes)} · ${result.codecLabel}"
            result.outputSizeBytes > 0L -> "${formatFileSize(result.outputSizeBytes)} · ${result.codecLabel}"
            else -> result.codecLabel
        }
    }

    Dialog(
        onDismissRequest = handleClose,
        properties = DialogProperties(
            usePlatformDefaultWidth = false,
            decorFitsSystemWindows = false,
        ),
    ) {
        BackHandler(onBack = handleClose)
        Column(
            Modifier
                .fillMaxSize()
                .background(AeroshiColors.PreviewBg)
                .statusBarsPadding(),
        ) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .background(AeroshiColors.PreviewBar)
                    .padding(16.dp, 10.dp),
            ) {
                Column(
                    Modifier.align(Alignment.Center),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        stringResource(R.string.preview_title),
                        color = AeroshiColors.TextActiveTab,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        meta,
                        color = AeroshiColors.TextMuted,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }

            AeroshiDivider(color = AeroshiColors.SlateBorder.copy(0.35f))

            Box(
                Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .background(Color.Black),
                contentAlignment = Alignment.Center,
            ) {
                if (bmp != null) {
                    Image(
                        bitmap = bmp!!.asImageBitmap(),
                        contentDescription = null,
                        contentScale = ContentScale.Fit,
                        modifier = Modifier.fillMaxSize(),
                    )
                } else {
                    Text(
                        decodeError ?: stringResource(R.string.draft_photo_load_failed),
                        color = AeroshiColors.TextMuted,
                        fontSize = 11.sp,
                        modifier = Modifier
                            .padding(16.dp)
                            .verticalScroll(rememberScrollState()),
                    )
                }
            }

            Column(
                Modifier
                    .fillMaxWidth()
                    .background(AeroshiColors.PreviewBar)
                    .navigationBarsPadding()
                    .padding(16.dp, 14.dp),
            ) {
                Row(
                    Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    AeroshiGlassButton(
                        label = stringResource(
                            when {
                                isSaving -> R.string.preview_saving
                                isSaved -> R.string.preview_saved
                                else -> R.string.preview_save
                            }
                        ),
                        icon = if (isSaved) Lucide.Check else Lucide.Download,
                        onClick = {
                            if (isSaving || isSaved || isDrafting || isClosing) return@AeroshiGlassButton
                            isSaving = true
                            val app = ctx.applicationContext
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    AeroshiMediaHelper.saveFileToPublicMediaStore(
                                        context = app,
                                        sourceFile = result.tempFile,
                                        displayName = result.tempFile.name,
                                        mimeType = result.mimeType,
                                        folder = AeroshiMediaFolder.PHOTO,
                                    )
                                }
                                isSaving = false
                                res.onSuccess { loc ->
                                    isSaved = true
                                    onClearInput()
                                    Toast.makeText(app, app.getString(R.string.preview_toast_saved_fmt, loc), Toast.LENGTH_LONG).show()
                                }.onFailure { err ->
                                    Toast.makeText(app, err.message ?: app.getString(R.string.preview_toast_save_failed), Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                        enabled = !isSaving && !isSaved && !isDrafting && !isClosing,
                        height = 48.dp,
                        cornerRadius = 14.dp,
                        fontSize = 13.5.sp,
                        iconSize = 17.dp,
                    )
                    AeroshiGlassButton(
                        label = stringResource(
                            when {
                                isDrafting -> R.string.preview_drafting
                                isDrafted -> R.string.preview_drafted
                                else -> R.string.preview_draft
                            }
                        ),
                        icon = if (isDrafted) Lucide.Check else Lucide.History,
                        onClick = {
                            if (isSaving || isDrafting || isDrafted || isSaved || isClosing) return@AeroshiGlassButton
                            isDrafting = true
                            val app = ctx.applicationContext
                            scope.launch {
                                val res = withContext(Dispatchers.IO) {
                                    AeroshiDraftStore.savePhotoDraft(app, result)
                                }
                                isDrafting = false
                                res.onSuccess {
                                    isDrafted = true
                                    onClearInput()
                                    onDraftSaved()
                                    Toast.makeText(app, app.getString(R.string.preview_toast_draft_saved), Toast.LENGTH_SHORT).show()
                                }.onFailure { err ->
                                    Toast.makeText(app, err.message ?: app.getString(R.string.preview_toast_draft_failed), Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        modifier = Modifier.weight(1f),
                        enabled = !isSaving && !isDrafting && !isDrafted && !isSaved && !isClosing,
                        height = 48.dp,
                        cornerRadius = 14.dp,
                        fontSize = 13.5.sp,
                        iconSize = 17.dp,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(38.dp)
                        .clip(RoundedCornerShape(10.dp))
                        .clickable(!isSaving && !isDrafting && !isClosing, role = Role.Button, onClick = handleClose),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        stringResource(R.string.preview_close),
                        color = if (isSaving || isDrafting || isClosing) AeroshiColors.TextMuted.copy(0.45f) else AeroshiColors.TextActiveTab,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}
