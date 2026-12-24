package com.scott.aeroshi.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Gauge
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Music
import com.composables.icons.lucide.SlidersHorizontal
import com.composables.icons.lucide.Volume2
import com.composables.icons.lucide.VolumeX
import com.composables.icons.lucide.X
import com.scott.aeroshi.R
import com.scott.aeroshi.logics.AudioCodecOption
import com.scott.aeroshi.logics.AudioTrackState
import com.scott.aeroshi.logics.FdkAacProfile
import java.util.Locale

@Composable
fun AeroshiGeneralAudioSection(
    state: AudioTrackState,
    containerExt: String,
    controlsEnabled: Boolean,
    onSwitchToMkv: () -> Unit,
    modifier: Modifier = Modifier,
    showPlaceholder: Boolean = false,
    videoCodecId: String? = null,
    onSwitchContainer: ((String) -> Unit)? = null,
) {
    var showCodecSheet by remember { mutableStateOf(false) }
    var showBitrateSheet by remember { mutableStateOf(false) }
    var showVbrSheet by remember { mutableStateOf(false) }

    val cardShape = RoundedCornerShape(18.dp)
    val cardFill = remember {
        Brush.verticalGradient(
            0.00f to AeroshiColors.Slate3.copy(alpha = 0.12f),
            0.55f to AeroshiColors.Slate1.copy(alpha = 0.22f),
            1.00f to AeroshiColors.Slate1.copy(alpha = 0.30f),
        )
    }
    val dividerColor = AeroshiColors.SlateBorder.copy(alpha = 0.45f)
    val warningInfo = state.containerWarningInfo(containerExt, videoCodecId)

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        // Header AUDIO TRACK + label Replace + Toggle
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = stringResource(R.string.general_audio_track),
                color = AeroshiColors.TextMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.2.sp,
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                modifier = Modifier.graphicsLayer {
                    alpha = if (controlsEnabled && state.canToggleReplace) 1f else 0.42f
                },
            ) {
                Text(
                    text = stringResource(R.string.general_audio_replace),
                    color = if (state.replaceEnabled && state.canToggleReplace) {
                        AeroshiColors.TextActiveTab
                    } else {
                        AeroshiColors.TextMuted
                    },
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                )
                AeroshiGlassToggle(
                    checked = state.replaceEnabled && state.canToggleReplace,
                    enabled = controlsEnabled && state.canToggleReplace,
                    onCheckedChange = state::onReplaceToggle,
                )
            }
        }

        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = if (controlsEnabled) 1f else 0.48f }
                .fauxGlassSurface(
                    shape = cardShape,
                    fillBrush = cardFill,
                    borderColor = AeroshiColors.SlateBorder,
                    topRimAlpha = 0.16f,
                    bottomRimAlpha = 0.08f,
                )
                .clip(cardShape),
        ) {
            // Slot import audio/video terpisah — muncul paling atas hanya saat Replace ON
            AnimatedVisibility(
                visible = state.replaceEnabled && state.canToggleReplace,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column {
                    ReplaceAudioImportRow(
                        pickedAudio = state.pickedAudio,
                        isProbing = state.isProbingAudio,
                        enabled = controlsEnabled,
                        isMissingWarning = state.isMissingReplaceAudio,
                        onPickClick = state::openAudioPicker,
                        onClearClick = state::clearPickedAudio,
                    )
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(dividerColor),
                    )
                }
            }

            // Audio codec
            AeroshiSettingRow(
                icon = if (state.isMute) Lucide.VolumeX else Lucide.Volume2,
                label = stringResource(R.string.general_audio_codec),
                value = if (showPlaceholder) stringResource(R.string.general_choose_codec) else state.selectedCodec.label,
                enabled = controlsEnabled,
                onClick = { showCodecSheet = true },
                isPlaceholder = showPlaceholder,
            )

            // Mode (khusus FDK-AAC: CBR | VBR, Opus: CBR | VBR | CVBR)
            if (!showPlaceholder && state.supportedRateModes.isNotEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .padding(horizontal = 14.dp)
                        .background(dividerColor),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(
                            modifier = Modifier
                                .size(28.dp)
                                .fauxGlassSurface(
                                    shape = CircleShape,
                                    fillBrush = AeroshiGradients.GlassCircle,
                                    borderColor = AeroshiColors.SlateBorder,
                                    topRimAlpha = 0.16f,
                                    bottomRimAlpha = 0.05f,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Lucide.SlidersHorizontal,
                                contentDescription = null,
                                tint = AeroshiColors.TextMuted,
                                modifier = Modifier.size(14.dp),
                            )
                        }
                        Text(
                            text = stringResource(R.string.general_audio_mode),
                            color = AeroshiColors.TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    AeroshiPillSelector(
                        options = state.supportedRateModes.map { it to it.label },
                        selected = state.rateMode,
                        enabled = controlsEnabled,
                        onSelect = state::onSelectRateMode,
                    )
                }
            }

            // Bitrate / VBR 1..5
            if (!showPlaceholder && (state.showFdkVbrSelector || state.showBitrateRow)) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .padding(horizontal = 14.dp)
                        .background(dividerColor),
                )
                if (state.showFdkVbrSelector) {
                    AeroshiSettingRow(
                        icon = Lucide.Gauge,
                        label = stringResource(R.string.general_audio_vbr_quality),
                        value = "VBR ${state.fdkVbrLevel}",
                        enabled = controlsEnabled,
                        onClick = { showVbrSheet = true },
                    )
                } else {
                    AeroshiSettingRow(
                        icon = Lucide.Gauge,
                        label = stringResource(R.string.general_audio_bitrate),
                        value = formatBitrateKbps(state.bitrateKbps),
                        enabled = controlsEnabled,
                        onClick = { showBitrateSheet = true },
                    )
                }
            }

            // Profile (khusus FDK-AAC: LC | HE | HEv2)
            if (!showPlaceholder && state.showProfileRow) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .padding(horizontal = 14.dp)
                        .background(dividerColor),
                )
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                    ) {
                        Row(
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Box(
                                modifier = Modifier
                                    .size(28.dp)
                                    .fauxGlassSurface(
                                        shape = CircleShape,
                                        fillBrush = AeroshiGradients.GlassCircle,
                                        borderColor = AeroshiColors.SlateBorder,
                                        topRimAlpha = 0.16f,
                                        bottomRimAlpha = 0.05f,
                                    ),
                                contentAlignment = Alignment.Center,
                            ) {
                                Icon(
                                    imageVector = Lucide.SlidersHorizontal,
                                    contentDescription = null,
                                    tint = AeroshiColors.TextMuted,
                                    modifier = Modifier.size(14.dp),
                                )
                            }
                            Text(
                                text = stringResource(R.string.general_audio_profile),
                                color = AeroshiColors.TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                            )
                        }
                        AeroshiPillSelector(
                            options = FdkAacProfile.entries.map { it to it.label },
                            selected = state.fdkProfile,
                            enabled = controlsEnabled,
                            onSelect = state::onSelectFdkProfile,
                        )
                    }
                    if (state.fdkProfile == FdkAacProfile.HE_V2) {
                        Text(
                            text = stringResource(R.string.general_audio_hev2_note),
                            color = AeroshiColors.TextMuted,
                            fontSize = 10.5.sp,
                            modifier = Modifier.padding(start = 38.dp),
                        )
                    }
                }
            }

            // Peringatan kompatibilitas container
            if (!showPlaceholder && warningInfo != null) {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(dividerColor),
                )
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(Color(0xFF332612).copy(alpha = 0.52f))
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Icon(
                        imageVector = Lucide.Info,
                        contentDescription = null,
                        tint = Color(0xFFE5A93C),
                        modifier = Modifier.size(15.dp),
                    )
                    Text(
                        text = warningInfo.message,
                        color = Color(0xFFF3CF88),
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                        modifier = Modifier.weight(1f),
                    )
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, Color(0xFFE5A93C).copy(alpha = 0.55f), RoundedCornerShape(8.dp))
                            .clickable(enabled = controlsEnabled) {
                                if (onSwitchContainer != null) onSwitchContainer(warningInfo.targetExt) else onSwitchToMkv()
                            }
                            .padding(horizontal = 8.dp, vertical = 5.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.general_switch_container_fmt, warningInfo.targetExt.uppercase(Locale.ROOT)),
                            color = Color(0xFFF3CF88),
                            fontSize = 10.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
            }
        }
    }

    if (showCodecSheet) {
        AeroshiOptionBottomSheet(
            title = stringResource(R.string.general_audio_codec),
            options = AudioCodecOption.entries.map { opt ->
                SheetOption(
                    value = opt,
                    label = opt.label,
                    subtitle = opt.subtitle,
                    badge = if (opt.isLossless) "Lossless" else null,
                )
            },
            selected = state.selectedCodec,
            onSelect = state::onSelectCodec,
            onDismiss = { showCodecSheet = false },
        )
    }

    if (showBitrateSheet) {
        AeroshiOptionBottomSheet(
            title = stringResource(R.string.general_audio_bitrate),
            options = state.availableBitratesKbps.map { kbps ->
                SheetOption(
                    value = kbps,
                    label = formatBitrateKbps(kbps),
                )
            },
            selected = state.bitrateKbps,
            onSelect = state::onSelectBitrate,
            onDismiss = { showBitrateSheet = false },
        )
    }

    if (showVbrSheet) {
        AeroshiOptionBottomSheet(
            title = stringResource(R.string.general_audio_vbr_quality),
            subtitle = stringResource(R.string.general_audio_vbr_sheet_sub),
            options = (1..5).map { lvl ->
                SheetOption(
                    value = lvl,
                    label = "VBR $lvl",
                )
            },
            selected = state.fdkVbrLevel,
            onSelect = state::onSelectFdkVbrLevel,
            onDismiss = { showVbrSheet = false },
        )
    }
}

@Composable
private fun ReplaceAudioImportRow(
    pickedAudio: PickedAudio?,
    isProbing: Boolean,
    enabled: Boolean,
    isMissingWarning: Boolean = false,
    onPickClick: () -> Unit,
    onClearClick: () -> Unit,
) {
    val slotShape = RoundedCornerShape(13.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(12.dp)
            .fauxGlassSurface(
                shape = slotShape,
                fillBrush = Brush.verticalGradient(
                    0.0f to AeroshiColors.Slate1.copy(alpha = 0.36f),
                    1.0f to AeroshiColors.Slate1.copy(alpha = 0.50f),
                ),
                borderColor = when {
                    pickedAudio != null -> AeroshiColors.SlateBorderStrong.copy(alpha = 0.72f)
                    isMissingWarning -> Color(0xFFE5A93C).copy(alpha = 0.60f)
                    else -> AeroshiColors.SlateBorder
                },
                topRimAlpha = 0.14f,
                bottomRimAlpha = 0.05f,
            )
            .clip(slotShape)
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Button,
                onClick = onPickClick,
            )
            .padding(horizontal = 11.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(
            modifier = Modifier
                .size(34.dp)
                .fauxGlassSurface(
                    shape = RoundedCornerShape(10.dp),
                    fillBrush = AeroshiGradients.GlassCircle,
                    borderColor = AeroshiColors.SlateBorder,
                    topRimAlpha = 0.18f,
                    bottomRimAlpha = 0.06f,
                ),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Lucide.Music,
                contentDescription = null,
                tint = if (pickedAudio != null) AeroshiColors.TextActiveTab else AeroshiColors.TextMuted,
                modifier = Modifier.size(16.dp),
            )
        }

        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Text(
                text = when {
                    isProbing -> stringResource(R.string.general_audio_reading)
                    pickedAudio != null -> pickedAudio.displayName
                    else -> stringResource(R.string.general_audio_pick_title)
                },
                color = if (pickedAudio != null || isProbing) AeroshiColors.TextPrimary else AeroshiColors.TextActiveTab,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = when {
                    isProbing -> stringResource(R.string.general_audio_reading_sub)
                    pickedAudio != null && pickedAudio.fromVideoContainer ->
                    stringResource(R.string.general_audio_from_video_fmt, pickedAudio.metaLine)
                    pickedAudio != null -> pickedAudio.metaLine
                    else -> stringResource(if (isMissingWarning) R.string.general_audio_replace_missing else R.string.general_audio_pick_sub)
                },
                color = AeroshiColors.TextMuted,
                style = TextStyle(
                    fontFamily = IbmPlexSans,
                    fontSize = 10.5.sp,
                    fontFeatureSettings = "tnum",
                ),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }

        if (pickedAudio != null && !isProbing) {
            Box(
                modifier = Modifier
                    .size(28.dp)
                    .clip(CircleShape)
                    .background(AeroshiColors.Slate1.copy(alpha = 0.6f))
                    .clickable(
                        enabled = enabled,
                        onClick = onClearClick,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Lucide.X,
                    contentDescription = stringResource(R.string.cd_clear_audio),
                    tint = AeroshiColors.TextMuted,
                    modifier = Modifier.size(14.dp),
                )
            }
        }
    }
}
