package com.scott.aeroshi.ui

import android.graphics.*
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.*
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.*
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.*
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.*
import com.composables.icons.lucide.*
import com.scott.aeroshi.R
import com.scott.aeroshi.logics.*
import kotlinx.coroutines.*

private object DraftThumbCache {
    // Batas maksimal 6 MB khusus cache thumbnail di tab Draft
    private val cache = object : android.util.LruCache<String, Bitmap>(6 * 1024 * 1024) {
        override fun sizeOf(key: String, value: Bitmap): Int = value.byteCount
    }

    fun get(key: String): Bitmap? = cache.get(key)?.takeIf { !it.isRecycled }

    fun put(key: String, bmp: Bitmap) {
        if (!bmp.isRecycled) cache.put(key, bmp)
    }

    fun clear() {
        cache.evictAll()
    }
}

@Composable
fun AeroshiDraftScreen(isCompressing: Boolean = false, state: DraftTabState, horizontalPad: Dp, modifier: Modifier = Modifier, initialFilter: DraftMediaType = DraftMediaType.VIDEO) {
    val ctx = LocalContext.current
    DisposableEffect(Unit) {
        onDispose { DraftThumbCache.clear() }
    }
    var activeFilter by rememberSaveable { mutableStateOf(initialFilter) }
    val items = state.filteredDrafts(activeFilter)
    val countLabel = if (items.size == 1) stringResource(R.string.draft_count_single) else stringResource(R.string.draft_count_plural_fmt, items.size)
    val filterOpts = listOf(
        Triple(DraftMediaType.VIDEO, stringResource(R.string.draft_type_video), Lucide.Video),
        Triple(DraftMediaType.PHOTO, stringResource(R.string.draft_type_photo), Lucide.Image),
        Triple(DraftMediaType.AUDIO, stringResource(R.string.draft_type_audio), Lucide.Music),
    )

    Column(modifier.fillMaxWidth().padding(horizontal = horizontalPad)) {
        Spacer(Modifier.height(6.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.Bottom) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(stringResource(R.string.draft_title), color = AeroshiColors.TextActiveTab, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                Text(stringResource(R.string.draft_subtitle), color = AeroshiColors.TextMuted, fontSize = 11.5.sp)
            }
            Text(countLabel, color = AeroshiColors.TextMuted, style = androidx.compose.material3.LocalTextStyle.current.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium).tabular())
        }
        Spacer(Modifier.height(12.dp))
        AeroshiSegmentedPill(filterOpts, activeFilter, { activeFilter = it })
        Spacer(Modifier.height(12.dp))
        if (items.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth().navigationBarsPadding().padding(bottom = 84.dp), contentAlignment = Alignment.Center) { DraftEmptyState(activeFilter) }
        } else {
            LazyColumn(Modifier.weight(1f).fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(12.dp), contentPadding = PaddingValues(bottom = 112.dp)) {
                itemsIndexed(items, key = { _, it -> it.id }) { index, item ->
                    val delay = (index.coerceAtMost(6)) * AeroshiMotion.STAGGER_STEP_MS
                    DraftItemCard(item, state.savingDraftId == item.id, item.id in state.savedDraftIds, delay, { state.onPreviewClick(item) }, { state.onSaveClick(item) }, { state.onShareClick(item) }, { state.onRequestDelete(item) })
                }
            }
        }
    }

    state.pendingDelete?.let { AeroshiConfirmDialog(stringResource(R.string.draft_delete_title), stringResource(R.string.draft_delete_message), stringResource(R.string.draft_delete_confirm), stringResource(R.string.draft_delete_cancel), state::onConfirmDelete, state::onCancelDelete, it.fileName) }
    state.previewVideoDraft?.let { d -> AeroshiVideoPreviewDialog(remember(d.id) { d.toPreviewResult(ctx) }, isFromDraft = true, enableAudioBooster = remember(d.id) { !isCompressing }, onShareDraft = { state.onShareClick(d) }, onClose = state::dismissVideoPreview) }
    state.previewAudioDraft?.let { d -> AeroshiAudioPreviewDialog(remember(d.id) { d.toPreviewResult(ctx) }, isFromDraft = true, enableAudioBooster = remember(d.id) { !isCompressing }, onShareDraft = { state.onShareClick(d) }, onClose = state::dismissAudioPreview) }
    state.previewPhotoDraft?.let { d ->
        DraftPhotoPreviewDialog(
            item = d,
            isSaving = state.savingDraftId == d.id,
            isSaved = d.id in state.savedDraftIds,
            onSave = { state.onSaveClick(d) },
            onShare = { state.onShareClick(d) },
            onClose = state::dismissPhotoPreview,
        )
    }
}

@Composable
private fun DraftItemCard(item: DraftItem, isSaving: Boolean, isSaved: Boolean, enterDelayMs: Int = 0, onPreview: () -> Unit, onSave: () -> Unit, onShare: () -> Unit, onDelete: () -> Unit) {
    val ctx = LocalContext.current
    val thumb by produceState<Bitmap?>(DraftThumbCache.get(item.id), item.id, item.thumbFileName) {
        DraftThumbCache.get(item.id)?.let {
            value = it
            return@produceState
        }
        value = withContext(Dispatchers.IO) {
            AeroshiDraftStore.resolveThumbFile(ctx, item)?.let { file ->
                AeroshiDraftStore.decodeSampledBitmap(file, 256)?.also { decoded ->
                    DraftThumbCache.put(item.id, decoded)
                }
            }
        }
    }
    val resolvedCodec by produceState(item.codecLabel, item.id, item.codecLabel) {
        value = withContext(Dispatchers.IO) { AeroshiDraftStore.resolveFullCodecLabel(ctx, item) }
    }
    val typeLabel = stringResource(when (item.type) { DraftMediaType.VIDEO -> R.string.draft_type_video; DraftMediaType.PHOTO -> R.string.draft_type_photo; DraftMediaType.AUDIO -> R.string.draft_type_audio })
    val previewIcon = when (item.type) { DraftMediaType.PHOTO -> Lucide.Eye; DraftMediaType.VIDEO -> Lucide.Play; DraftMediaType.AUDIO -> Lucide.Headphones }
    val fallbackIcon = when (item.type) { DraftMediaType.VIDEO -> Lucide.Video; DraftMediaType.PHOTO -> Lucide.Image; DraftMediaType.AUDIO -> Lucide.Music }
    val expiry = remember(item.expiresAtMs) { AeroshiDraftStore.formatExpiry(ctx, item.expiresAtMs) }
    val sizeSummary = remember(item.sourceSizeBytes, item.outputSizeBytes) {
        buildString {
            if (item.sourceSizeBytes > 0L && item.outputSizeBytes > 0L) { append(formatFileSize(item.sourceSizeBytes)).append(" → ").append(formatFileSize(item.outputSizeBytes)); item.savedPercent?.let { if (it > 0) append(" · -$it%") else if (it < 0) append(" · +${-it}%") } }
            else if (item.outputSizeBytes > 0L) append(formatFileSize(item.outputSizeBytes))
        }
    }
    val meta = if (resolvedCodec.isNotBlank()) "$typeLabel · $resolvedCodec · $expiry" else "$typeLabel · $expiry"

    AeroshiGlassCard(cornerRadius = 16.dp, fillBrush = AeroshiGradients.GlassCardStrong, topRimAlpha = 0.18f, contentPadding = PaddingValues(12.dp), enterDelayMs = enterDelayMs) {
        Column(verticalArrangement = Arrangement.spacedBy(11.dp)) {
            Row(Modifier.fillMaxWidth().clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClick = onPreview), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(Modifier.size(52.dp).fauxGlassSurface(RoundedCornerShape(12.dp), AeroshiGradients.GlassCircle, AeroshiColors.SlateBorder, 0.20f, 0.06f).clip(RoundedCornerShape(12.dp)), contentAlignment = Alignment.Center) {
                    if (thumb != null) Image(thumb!!.asImageBitmap(), null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                    else Icon(fallbackIcon, null, tint = AeroshiColors.TextMuted, modifier = Modifier.size(22.dp))
                }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(item.fileName, color = AeroshiColors.TextPrimary, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    if (sizeSummary.isNotBlank()) Text(sizeSummary, color = AeroshiColors.TextMuted, style = androidx.compose.material3.LocalTextStyle.current.copy(fontSize = 11.5.sp, fontWeight = FontWeight.Medium).tabular(), maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(meta, color = AeroshiColors.TextMuted.copy(0.72f), fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                AeroshiIconButton(previewIcon, stringResource(R.string.draft_cd_preview), onPreview, tint = AeroshiColors.TextActiveTab)
                AeroshiGlassButton(stringResource(when { isSaving -> R.string.draft_saving; isSaved -> R.string.draft_saved; else -> R.string.draft_save }), if (isSaved) Lucide.Check else Lucide.Download, onSave, Modifier.weight(1f), isSaving, !isSaving && !isSaved, if (isSaved) AeroshiColors.Success else null, 38.dp)
                AeroshiGlassButton(stringResource(R.string.draft_share), Lucide.Share2, onShare, Modifier.weight(1f), enabled = !isSaving, height = 38.dp)
                AeroshiIconButton(Lucide.Trash2, stringResource(R.string.draft_cd_delete), onDelete, tint = AeroshiColors.Danger, activeTint = AeroshiColors.Danger, borderColor = AeroshiColors.Danger.copy(0.28f))
            }
        }
    }
}

@Composable
private fun DraftEmptyState(type: DraftMediaType) {
    val (icon, titleRes, subRes) = when (type) {
        DraftMediaType.VIDEO -> Triple(Lucide.Video, R.string.draft_empty_video_title, R.string.draft_empty_video_sub)
        DraftMediaType.PHOTO -> Triple(Lucide.Image, R.string.draft_empty_photo_title, R.string.draft_empty_photo_sub)
        DraftMediaType.AUDIO -> Triple(Lucide.Music, R.string.draft_empty_audio_title, R.string.draft_empty_audio_sub)
    }
    Column(Modifier.padding(horizontal = 32.dp), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Icon(icon, null, tint = AeroshiColors.TextMuted.copy(0.60f), modifier = Modifier.size(34.dp))
        Spacer(Modifier.height(2.dp))
        Text(stringResource(titleRes), color = AeroshiColors.TextPrimary.copy(0.90f), fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Text(stringResource(subRes), color = AeroshiColors.TextMuted.copy(0.80f), fontSize = 12.sp, lineHeight = 17.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun DraftPhotoPreviewDialog(
    item: DraftItem,
    isSaving: Boolean,
    isSaved: Boolean,
    onSave: () -> Unit,
    onShare: () -> Unit,
    onClose: () -> Unit,
) {
    val ctx = LocalContext.current
    var fallbackPng by remember { mutableStateOf<java.io.File?>(null) }

    val bmp by produceState<Bitmap?>(null, item.id) {
        value = withContext(Dispatchers.IO) {
            val file = AeroshiDraftStore.resolveFile(ctx, item)
            val direct = AeroshiDraftStore.decodeSampledBitmap(file, 2048)
            if (direct != null) return@withContext direct

            // Fallback FFmpeg untuk HEIC (10-bit / 4:4:4 / pc range)
            val ffmpegPath = ctx.applicationInfo.nativeLibraryDir
                ?.let { java.io.File(it, "libffmpeg.so").absolutePath }
                .orEmpty()
            if (!java.io.File(ffmpegPath).isFile) return@withContext null

            val tmpPng = java.io.File(ctx.cacheDir, "draft_heic_${item.id}.png")
            val ok = runCatching {
                val proc = ProcessBuilder(
                    ffmpegPath, "-nostdin", "-hide_banner", "-y",
                    "-i", file.absolutePath,
                    "-map", "0:v:0", "-frames:v", "1",
                    "-vf", "scale='min(2048,iw)':-1",
                    tmpPng.absolutePath,
                ).redirectErrorStream(true).start()
                proc.inputStream.bufferedReader().use { it.forEachLine { } }
                proc.waitFor() == 0 && tmpPng.isFile && tmpPng.length() > 0L
            }.getOrDefault(false)

            if (ok) {
                fallbackPng = tmpPng
                AeroshiDraftStore.decodeSampledBitmap(tmpPng, 2048)
            } else {
                try { tmpPng.delete() } catch (_: Throwable) {}
                null
            }
        }
    }

    DisposableEffect(Unit) {
        onDispose {
            fallbackPng?.let { f -> try { if (f.exists()) f.delete() } catch (_: Throwable) {} }
            bmp?.let { if (!it.isRecycled) it.recycle() }
        }
    }

    Dialog(onClose, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        BackHandler(onBack = onClose)
        Column(Modifier.fillMaxSize().background(AeroshiColors.PreviewBg).statusBarsPadding()) {
            val sizeSummary = remember(item.sourceSizeBytes, item.outputSizeBytes) {
                buildString {
                    if (item.sourceSizeBytes > 0L && item.outputSizeBytes > 0L) {
                        append(formatFileSize(item.sourceSizeBytes)).append(" → ").append(formatFileSize(item.outputSizeBytes))
                    } else if (item.outputSizeBytes > 0L) {
                        append(formatFileSize(item.outputSizeBytes))
                    }
                }
            }
            val metaLine = listOf(sizeSummary, item.codecLabel.trim())
                .filter { it.isNotBlank() }
                .joinToString(" · ")

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(AeroshiColors.PreviewBar)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text(
                    text = stringResource(R.string.preview_title),
                    color = AeroshiColors.TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (metaLine.isNotBlank()) {
                    Text(
                        text = metaLine,
                        color = AeroshiColors.TextMuted,
                        style = androidx.compose.material3.LocalTextStyle.current.copy(
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                        ).tabular(),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            Box(Modifier.fillMaxWidth().weight(1f).background(Color.Black), contentAlignment = Alignment.Center) {
                if (bmp != null) Image(bmp!!.asImageBitmap(), null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                else Text(stringResource(R.string.draft_photo_load_failed), color = AeroshiColors.TextMuted, fontSize = 12.sp)
            }
            Column(Modifier.fillMaxWidth().background(AeroshiColors.PreviewBar).navigationBarsPadding().padding(16.dp, 14.dp)) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    AeroshiGlassButton(
                        label = stringResource(when { isSaving -> R.string.draft_saving; isSaved -> R.string.draft_saved; else -> R.string.draft_save }),
                        icon = if (isSaved) Lucide.Check else Lucide.Download,
                        onClick = onSave,
                        modifier = Modifier.weight(1f),
                        loading = isSaving,
                        enabled = !isSaving && !isSaved,
                        height = 48.dp,
                    )
                    AeroshiGlassButton(
                        label = stringResource(R.string.draft_share),
                        icon = Lucide.Share2,
                        onClick = onShare,
                        modifier = Modifier.weight(1f),
                        enabled = !isSaving,
                        height = 48.dp,
                    )
                }
                Spacer(Modifier.height(12.dp))
                Box(Modifier.fillMaxWidth().height(38.dp).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button, onClick = onClose), contentAlignment = Alignment.Center) {
                    Text(stringResource(R.string.preview_close), color = AeroshiColors.TextActiveTab, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}
