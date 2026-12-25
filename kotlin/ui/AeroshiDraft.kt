package com.scott.aeroshi.ui

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.composables.icons.lucide.*
import com.scott.aeroshi.R
import com.scott.aeroshi.logics.AeroshiDraftStore
import com.scott.aeroshi.logics.DraftItem
import com.scott.aeroshi.logics.DraftMediaType
import com.scott.aeroshi.logics.DraftTabState
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private val DraftDangerColor = Color(0xFFE06C75)
private val DraftSavedAccent = Color(0xFF2ED8A3)

@Composable
fun AeroshiDraftScreen(
    isCompressing: Boolean = false,
    state: DraftTabState,
    horizontalPad: Dp,
    modifier: Modifier = Modifier,
    initialFilter: DraftMediaType = DraftMediaType.VIDEO,
) {
    val context = LocalContext.current
    var activeFilter by rememberSaveable { mutableStateOf(initialFilter) }
    val items = state.filteredDrafts(activeFilter)
    val countLabel = if (items.size == 1) stringResource(R.string.draft_count_single) else stringResource(R.string.draft_count_plural_fmt, items.size)

    Column(modifier = modifier.fillMaxWidth().padding(horizontal = horizontalPad)) {
        Spacer(modifier = Modifier.height(6.dp))
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(text = stringResource(R.string.draft_title), color = AeroshiColors.TextActiveTab, fontSize = 19.sp, fontWeight = FontWeight.SemiBold)
                Text(text = stringResource(R.string.draft_subtitle), color = AeroshiColors.TextMuted, fontSize = 11.5.sp)
            }
            Text(
                text = countLabel,
                color = AeroshiColors.TextMuted,
                style = TextStyle(fontFamily = IbmPlexSans, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
            )
        }

        Spacer(modifier = Modifier.height(12.dp))
        DraftMediaFilterPill(activeFilter = activeFilter, onSelect = { activeFilter = it })
        Spacer(modifier = Modifier.height(12.dp))

        if (items.isEmpty()) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .navigationBarsPadding()
                    .padding(bottom = 84.dp),
                contentAlignment = Alignment.Center,
            ) {
                DraftEmptyState(type = activeFilter)
            }
        } else {
            LazyColumn(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                contentPadding = PaddingValues(bottom = 112.dp),
            ) {
                items(items = items, key = { it.id }) { item ->
                    DraftItemCard(
                        item = item,
                        isSaving = state.savingDraftId == item.id,
                        isSaved = item.id in state.savedDraftIds,
                        onPreview = { state.onPreviewClick(item) },
                        onSave = { state.onSaveClick(item) },
                        onShare = { state.onShareClick(item) },
                        onDelete = { state.onRequestDelete(item) },
                    )
                }
            }
        }
    }

    state.pendingDelete?.let { target ->
        DraftDeleteConfirmDialog(fileName = target.fileName, onCancel = state::onCancelDelete, onConfirm = state::onConfirmDelete)
    }
    state.previewVideoDraft?.let { draft ->
        AeroshiVideoPreviewDialog(
            result = remember(draft.id) { draft.toPreviewResult(context) },
            isFromDraft = true,
            enableAudioBooster = remember(draft.id) { !isCompressing },
            onShareDraft = { state.onShareClick(draft) },
            onClose = state::dismissVideoPreview,
        )
    }
    state.previewPhotoDraft?.let { draft ->
        DraftPhotoPreviewDialog(item = draft, onClose = state::dismissPhotoPreview)
    }
}

@Composable
private fun DraftMediaFilterPill(
    activeFilter: DraftMediaType,
    onSelect: (DraftMediaType) -> Unit,
    modifier: Modifier = Modifier,
) {
    val options = remember {
        listOf(
            Triple(DraftMediaType.VIDEO, R.string.draft_type_video, Lucide.Video),
            Triple(DraftMediaType.PHOTO, R.string.draft_type_photo, Lucide.Image),
            Triple(DraftMediaType.AUDIO, R.string.draft_type_audio, Lucide.Music),
        )
    }
    val selectedIndex = options.indexOfFirst { it.first == activeFilter }.coerceAtLeast(0)
    val pillShape = CircleShape
    val trackBrush = remember {
        Brush.verticalGradient(0.0f to AeroshiColors.Slate3.copy(alpha = 0.14f), 1.0f to AeroshiColors.Slate1.copy(alpha = 0.28f))
    }
    val thumbBrush = remember {
        Brush.verticalGradient(0.0f to Color.White.copy(alpha = 0.13f), 1.0f to Color.White.copy(alpha = 0.045f))
    }

    BoxWithConstraints(
        modifier = modifier
            .fillMaxWidth()
            .height(38.dp)
            .fauxGlassSurface(pillShape, trackBrush, AeroshiColors.SlateBorder, topRimAlpha = 0.16f, bottomRimAlpha = 0.06f)
            .clip(pillShape)
            .padding(3.dp),
    ) {
        val segWidth = maxWidth / options.size
        val thumbOffset by animateDpAsState(targetValue = segWidth * selectedIndex, animationSpec = tween(220), label = "draftFilterThumb")

        Box(
            modifier = Modifier
                .offset(x = thumbOffset)
                .width(segWidth)
                .fillMaxHeight()
                .clip(pillShape)
                .background(thumbBrush)
                .border(1.dp, Color.White.copy(alpha = 0.18f), pillShape),
        )
        Row(modifier = Modifier.fillMaxSize(), verticalAlignment = Alignment.CenterVertically) {
            options.forEach { (type, labelRes, icon) ->
                val selected = type == activeFilter
                val tint by animateColorAsState(if (selected) AeroshiColors.TextActiveTab else AeroshiColors.TextMuted, tween(160), label = "draftFilterTint")
                Row(
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clip(pillShape)
                        .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Tab) { onSelect(type) },
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(imageVector = icon, contentDescription = null, tint = tint, modifier = Modifier.size(13.5.dp))
                    Spacer(modifier = Modifier.width(5.dp))
                    Text(text = stringResource(labelRes), color = tint, fontSize = 12.sp, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1, softWrap = false)
                }
            }
        }
    }
}

@Composable
private fun DraftItemCard(
    item: DraftItem,
    isSaving: Boolean,
    isSaved: Boolean,
    onPreview: () -> Unit,
    onSave: () -> Unit,
    onShare: () -> Unit,
    onDelete: () -> Unit,
) {
    val context = LocalContext.current
    val cardShape = RoundedCornerShape(16.dp)
    val cardBrush = remember {
        Brush.verticalGradient(
            0.00f to AeroshiColors.Slate3.copy(alpha = 0.14f),
            0.55f to AeroshiColors.Slate1.copy(alpha = 0.24f),
            1.00f to AeroshiColors.Slate1.copy(alpha = 0.34f),
        )
    }
    val thumbBitmap by produceState<Bitmap?>(initialValue = null, item.id, item.thumbFileName) {
        value = withContext(Dispatchers.IO) {
            AeroshiDraftStore.resolveThumbFile(context, item)?.let { BitmapFactory.decodeFile(it.absolutePath) }
        }
    }
    val typeLabel = stringResource(
        when (item.type) {
            DraftMediaType.VIDEO -> R.string.draft_type_video
            DraftMediaType.PHOTO -> R.string.draft_type_photo
            DraftMediaType.AUDIO -> R.string.draft_type_audio
        },
    )
    val previewIcon = when (item.type) {
        DraftMediaType.PHOTO -> Lucide.Eye
        DraftMediaType.VIDEO -> Lucide.Play
        DraftMediaType.AUDIO -> Lucide.Music
    }
    val fallbackThumbIcon = when (item.type) {
        DraftMediaType.VIDEO -> Lucide.Video
        DraftMediaType.PHOTO -> Lucide.Image
        DraftMediaType.AUDIO -> Lucide.Music
    }
    val expiryLabel = remember(item.expiresAtMs) { AeroshiDraftStore.formatExpiry(context, item.expiresAtMs) }
    val sizeSummary = remember(item.sourceSizeBytes, item.outputSizeBytes) {
        buildString {
            if (item.sourceSizeBytes > 0L && item.outputSizeBytes > 0L) {
                append(formatFileSize(item.sourceSizeBytes)).append(" → ").append(formatFileSize(item.outputSizeBytes))
                item.savedPercent?.let { pct ->
                    if (pct > 0) append(" · -$pct%") else if (pct < 0) append(" · +${-pct}%")
                }
            } else if (item.outputSizeBytes > 0L) {
                append(formatFileSize(item.outputSizeBytes))
            }
        }
    }
    val metaLine = if (item.codecLabel.isNotBlank()) "$typeLabel · ${item.codecLabel} · $expiryLabel" else "$typeLabel · $expiryLabel"

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .fauxGlassSurface(cardShape, cardBrush, AeroshiColors.SlateBorder, topRimAlpha = 0.18f, bottomRimAlpha = 0.08f)
            .clip(cardShape)
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(11.dp),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(interactionSource = remember { MutableInteractionSource() }, indication = null, role = Role.Button, onClick = onPreview),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            val thumbShape = RoundedCornerShape(12.dp)
            Box(
                modifier = Modifier
                    .size(52.dp)
                    .fauxGlassSurface(thumbShape, AeroshiGradients.GlassCircle, AeroshiColors.SlateBorder, topRimAlpha = 0.20f, bottomRimAlpha = 0.06f)
                    .clip(thumbShape),
                contentAlignment = Alignment.Center,
            ) {
                val bmp = thumbBitmap
                if (bmp != null) {
                    Image(bitmap = bmp.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Crop, modifier = Modifier.fillMaxSize())
                } else {
                    Icon(imageVector = fallbackThumbIcon, contentDescription = null, tint = AeroshiColors.TextMuted, modifier = Modifier.size(22.dp))
                }
            }

            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(text = item.fileName, color = AeroshiColors.TextPrimary, fontSize = 13.sp, lineHeight = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (sizeSummary.isNotBlank()) {
                    Text(
                        text = sizeSummary,
                        color = AeroshiColors.TextMuted,
                        style = TextStyle(fontFamily = IbmPlexSans, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, fontFeatureSettings = "tnum"),
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(text = metaLine, color = AeroshiColors.TextMuted.copy(alpha = 0.72f), fontSize = 10.5.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            DraftIconActionButton(
                icon = previewIcon,
                contentDescription = stringResource(R.string.draft_cd_preview),
                tint = AeroshiColors.TextActiveTab,
                borderOverride = AeroshiColors.SlateBorder,
                onClick = onPreview,
            )
            DraftLabelActionButton(
                label = stringResource(
                    when {
                        isSaving -> R.string.draft_saving
                        isSaved -> R.string.draft_saved
                        else -> R.string.draft_save
                    },
                ),
                icon = if (isSaved) Lucide.Check else Lucide.Download,
                loading = isSaving,
                accentColor = if (isSaved) DraftSavedAccent else null,
                enabled = !isSaving && !isSaved,
                onClick = onSave,
                modifier = Modifier.weight(1f),
            )
            DraftLabelActionButton(
                label = stringResource(R.string.draft_share),
                icon = Lucide.Share2,
                loading = false,
                accentColor = null,
                enabled = !isSaving,
                onClick = onShare,
                modifier = Modifier.weight(1f),
            )
            DraftIconActionButton(
                icon = Lucide.Trash2,
                contentDescription = stringResource(R.string.draft_cd_delete),
                tint = DraftDangerColor,
                borderOverride = DraftDangerColor.copy(alpha = 0.28f),
                onClick = onDelete,
            )
        }
    }
}

@Composable
private fun DraftIconActionButton(
    icon: ImageVector,
    contentDescription: String,
    tint: Color,
    borderOverride: Color,
    onClick: () -> Unit,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale = if (pressed) 0.94f else 1f
    val shape = RoundedCornerShape(12.dp)
    Box(
        modifier = Modifier
            .size(38.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(Color.White.copy(alpha = if (pressed) 0.11f else 0.055f))
            .border(1.dp, if (pressed) tint.copy(alpha = 0.50f) else borderOverride, shape)
            .clickable(interactionSource = interactionSource, indication = null, role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(imageVector = icon, contentDescription = contentDescription, tint = tint, modifier = Modifier.size(16.dp))
    }
}

@Composable
private fun DraftLabelActionButton(
    label: String,
    icon: ImageVector,
    loading: Boolean,
    accentColor: Color?,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale = if (pressed && enabled) 0.96f else 1f
    val shape = RoundedCornerShape(12.dp)
    val borderColor by animateColorAsState(
        when {
            accentColor != null -> accentColor.copy(alpha = 0.55f)
            pressed && enabled -> Color.White.copy(alpha = 0.30f)
            else -> AeroshiColors.SlateBorder
        },
        tween(120),
        label = "draftBtnBorder",
    )
    val fillBrush = Brush.verticalGradient(
        if (accentColor != null) listOf(accentColor.copy(alpha = 0.20f), accentColor.copy(alpha = 0.08f))
        else listOf(Color.White.copy(alpha = 0.10f), Color.White.copy(alpha = 0.035f)),
    )
    val contentTint = accentColor ?: AeroshiColors.TextActiveTab

    Row(
        modifier = modifier
            .height(38.dp)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(shape)
            .background(Color(0xFF141822))
            .background(fillBrush)
            .border(1.dp, borderColor, shape)
            .clickable(interactionSource = interactionSource, indication = null, enabled = enabled, role = Role.Button, onClick = onClick),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (loading) {
            CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = contentTint)
        } else {
            Icon(imageVector = icon, contentDescription = null, tint = contentTint, modifier = Modifier.size(15.dp))
        }
        Spacer(modifier = Modifier.width(6.dp))
        Text(text = label, color = contentTint, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, softWrap = false)
    }
}

@Composable
private fun DraftEmptyState(type: DraftMediaType, modifier: Modifier = Modifier) {
    val (icon, titleRes, subRes) = when (type) {
        DraftMediaType.VIDEO -> Triple(Lucide.Video, R.string.draft_empty_video_title, R.string.draft_empty_video_sub)
        DraftMediaType.PHOTO -> Triple(Lucide.Image, R.string.draft_empty_photo_title, R.string.draft_empty_photo_sub)
        DraftMediaType.AUDIO -> Triple(Lucide.Music, R.string.draft_empty_audio_title, R.string.draft_empty_audio_sub)
    }
    Column(
        modifier = modifier.padding(horizontal = 32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(imageVector = icon, contentDescription = null, tint = AeroshiColors.TextMuted.copy(alpha = 0.60f), modifier = Modifier.size(34.dp))
        Spacer(modifier = Modifier.height(2.dp))
        Text(text = stringResource(titleRes), color = AeroshiColors.TextPrimary.copy(alpha = 0.90f), fontSize = 14.5.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Text(text = stringResource(subRes), color = AeroshiColors.TextMuted.copy(alpha = 0.80f), fontSize = 12.sp, lineHeight = 17.sp, textAlign = TextAlign.Center)
    }
}

@Composable
private fun DraftDeleteConfirmDialog(fileName: String, onCancel: () -> Unit, onConfirm: () -> Unit) {
    Dialog(onDismissRequest = onCancel) {
        val shape = RoundedCornerShape(18.dp)
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(shape)
                .background(Color(0xFF0E1117))
                .border(1.dp, AeroshiColors.SlateBorderStrong, shape)
                .padding(18.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(text = stringResource(R.string.draft_delete_title), color = AeroshiColors.TextActiveTab, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(text = fileName, color = AeroshiColors.TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(text = stringResource(R.string.draft_delete_message), color = AeroshiColors.TextMuted, fontSize = 12.sp, lineHeight = 17.sp)
            Spacer(modifier = Modifier.height(4.dp))
            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                DraftLabelActionButton(label = stringResource(R.string.draft_delete_cancel), icon = Lucide.X, loading = false, accentColor = null, enabled = true, onClick = onCancel, modifier = Modifier.weight(1f))
                DraftLabelActionButton(label = stringResource(R.string.draft_delete_confirm), icon = Lucide.Trash2, loading = false, accentColor = DraftDangerColor, enabled = true, onClick = onConfirm, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun DraftPhotoPreviewDialog(item: DraftItem, onClose: () -> Unit) {
    val context = LocalContext.current
    val bitmap by produceState<Bitmap?>(initialValue = null, item.id) {
        value = withContext(Dispatchers.IO) {
            AeroshiDraftStore.decodeSampledBitmap(AeroshiDraftStore.resolveFile(context, item), 2048)
        }
    }
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        BackHandler { onClose() }
        Column(modifier = Modifier.fillMaxSize().background(Color(0xFF050608)).statusBarsPadding()) {
            Box(modifier = Modifier.fillMaxWidth().background(Color(0xFF0B0D12)).padding(16.dp, 12.dp), contentAlignment = Alignment.Center) {
                Text(text = item.fileName, color = AeroshiColors.TextActiveTab, fontSize = 13.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box(modifier = Modifier.fillMaxWidth().weight(1f).background(Color.Black), contentAlignment = Alignment.Center) {
                val bmp = bitmap
                if (bmp != null) {
                    Image(bitmap = bmp.asImageBitmap(), contentDescription = null, contentScale = ContentScale.Fit, modifier = Modifier.fillMaxSize())
                } else {
                    Text(text = stringResource(R.string.draft_photo_load_failed), color = AeroshiColors.TextMuted, fontSize = 12.sp)
                }
            }
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .background(Color(0xFF0B0D12))
                    .navigationBarsPadding()
                    .padding(16.dp)
                    .height(42.dp)
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(role = Role.Button, onClick = onClose),
                contentAlignment = Alignment.Center,
            ) {
                Text(text = stringResource(R.string.preview_close), color = AeroshiColors.TextActiveTab, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}
