package com.scott.aeroshi.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import com.scott.aeroshi.R
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.*
import com.scott.aeroshi.logics.AudioOutputContainer
import com.scott.aeroshi.logics.ThreeGeneralState
import com.scott.aeroshi.presets.AudioCodec

@Composable
fun AeroshiThreeGeneralSection(
    state: ThreeGeneralState,
    horizontalPad: Dp,
    modifier: Modifier = Modifier,
) {
    var showCodecPopup by remember { mutableStateOf(false) }
    var showContainerPopup by remember { mutableStateOf(false) }
    var showVbrPopup by remember { mutableStateOf(false) }
    var showSampleRatePopup by remember { mutableStateOf(false) }
    var showChannelsPopup by remember { mutableStateOf(false) }
    var showBitDepthPopup by remember { mutableStateOf(false) }

    val enabled = state.controlsEnabled
    val isLossy = !state.isLossless
    val vbrEnabled = enabled && state.supportsVbr
    val bitrateEnabled = enabled && isLossy && state.vbrMode == "cbr"
    val channelsEnabled = enabled && !state.channelsLockedStereo
    val bitDepthEnabled = enabled && state.isFlac

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPad),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AnimatedVisibility(!state.hasInput) {
            Text(
                stringResource(R.string.general_pick_audio_hint),
                color = AeroshiColors.TextMuted,
                fontSize = 11.5.sp,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
        }

        // Card 1: Codec & Container
        AeroshiGlassCard(
            cornerRadius = 16.dp,
            contentPadding = PaddingValues(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AudioPickerRow(
                    label = stringResource(R.string.audio_gen_codec),
                    value = formatAudioCodecTitle(state.audioCodec),
                    enabled = enabled,
                    onClick = { showCodecPopup = true },
                )
                AeroshiDivider(color = AeroshiColors.SlateBorder.copy(0.35f))
                AudioPickerRow(
                    label = stringResource(R.string.audio_gen_container),
                    value = ".${state.container.ext.uppercase()}",
                    enabled = enabled && state.allowedContainers.size > 1,
                    onClick = { showContainerPopup = true },
                )
            }
        }


        // Card 2: Rate Control & Bitrate / VBR
        AeroshiGlassCard(
            cornerRadius = 16.dp,
            contentPadding = PaddingValues(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AudioPickerRow(
                    label = stringResource(R.string.audio_gen_rate_mode),
                    value = when {
                        state.isLossless -> stringResource(R.string.audio_gen_lossless)
                        state.vbrMode == "cbr" -> "CBR (Bitrate)"
                        else -> state.vbrMode.uppercase()
                    },
                    enabled = vbrEnabled,
                    onClick = { showVbrPopup = true },
                )
                AeroshiDivider(color = AeroshiColors.SlateBorder.copy(0.35f))
                Column(
                    modifier = Modifier.alpha(if (bitrateEnabled) 1f else 0.45f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(stringResource(R.string.audio_gen_bitrate), color = AeroshiColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text(
                            text = if (isLossy) "${state.bitrateKbps} kbps" else stringResource(R.string.audio_gen_lossless),
                            color = AeroshiColors.TextActiveTab,
                            style = androidx.compose.material3.LocalTextStyle.current.copy(
                                fontSize = 12.sp,
                                fontWeight = FontWeight.SemiBold,
                            ).tabular(),
                        )
                    }
                    AeroshiGlassSlider(
                        value = if (isLossy) state.bitrateKbps else 0,
                        valueRange = if (isLossy) state.bitrateRange else 0..1,
                        step = if (state.bitrateRange.last >= 256) 8 else 4,
                        enabled = bitrateEnabled,
                        onValueChange = state::onBitrateChange,
                    )
                }
            }
        }

        // Card 3: Format (Sample Rate, Channels, Bit Depth)
        AeroshiGlassCard(
            cornerRadius = 16.dp,
            contentPadding = PaddingValues(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                AudioPickerRow(
                    label = stringResource(R.string.audio_gen_sample_rate),
                    value = "${state.sampleRate / 1000.0} kHz".replace(".0 kHz", " kHz"),
                    enabled = enabled,
                    onClick = { showSampleRatePopup = true },
                )
                AeroshiDivider(color = AeroshiColors.SlateBorder.copy(0.35f))
                AudioPickerRow(
                    label = stringResource(R.string.audio_gen_channels),
                    value = when {
                        state.channelsLockedStereo -> stringResource(R.string.audio_gen_channels_locked)
                        state.channels == "mono" -> stringResource(R.string.audio_gen_channels_mono)
                        state.channels == "stereo" -> stringResource(R.string.audio_gen_channels_stereo)
                        else -> stringResource(R.string.audio_gen_channels_keep)
                    },
                    enabled = channelsEnabled,
                    onClick = { showChannelsPopup = true },
                )
                AeroshiDivider(color = AeroshiColors.SlateBorder.copy(0.35f))
                AudioPickerRow(
                    label = stringResource(R.string.audio_gen_bit_depth),
                    value = if (state.isFlac) "${state.bitDepth}-bit" else stringResource(R.string.audio_gen_auto),
                    enabled = bitDepthEnabled,
                    onClick = { showBitDepthPopup = true },
                )
            }
        }

        // Card 4: Resampling & Metadata
        AeroshiGlassCard(
            cornerRadius = 16.dp,
            contentPadding = PaddingValues(14.dp),
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.45f),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.audio_gen_soxr), color = AeroshiColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text(stringResource(R.string.audio_gen_soxr_sub), color = AeroshiColors.TextMuted, fontSize = 11.sp)
                    }
                    AeroshiGlassToggle(state.useSoxr, { if (enabled) state.onSoxrToggle(it) })
                }
                AeroshiDivider(color = AeroshiColors.SlateBorder.copy(0.35f))
                Row(
                    modifier = Modifier.fillMaxWidth().alpha(if (enabled) 1f else 0.45f),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.audio_gen_strip_meta), color = AeroshiColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        Text(stringResource(R.string.audio_gen_strip_meta_sub), color = AeroshiColors.TextMuted, fontSize = 11.sp)
                    }
                    AeroshiGlassToggle(state.stripMetadata, { if (enabled) state.onStripMetadataToggle(it) })
                }
                AeroshiDivider(color = AeroshiColors.SlateBorder.copy(0.35f))
                OutlinedTextField(
                    value = state.customTitle,
                    onValueChange = state::onTitleChange,
                    enabled = enabled,
                    singleLine = true,
                    label = { Text(stringResource(R.string.audio_gen_title_label), fontSize = 12.sp) },
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = AeroshiColors.SlateBorderStrong,
                        unfocusedBorderColor = AeroshiColors.SlateBorder.copy(0.65f),
                        focusedTextColor = AeroshiColors.TextPrimary,
                        unfocusedTextColor = AeroshiColors.TextPrimary,
                        focusedLabelColor = AeroshiColors.TextActiveTab,
                        unfocusedLabelColor = AeroshiColors.TextMuted,
                        cursorColor = AeroshiColors.TextActiveTab,
                        focusedContainerColor = Color.Transparent,
                        unfocusedContainerColor = Color.Transparent,
                    ),
                )
            }
        }
    }

    if (showCodecPopup) {
        AeroshiOptionPopup(
            title = stringResource(R.string.audio_gen_codec),
            options = AudioCodec.entries.map {
                SheetOption(it.name, formatAudioCodecTitle(it), stringResource(if (it.isLossless) R.string.audio_gen_lossless else R.string.audio_gen_lossy))
            },
            selected = state.audioCodec.name,
            onSelect = { name ->
                AudioCodec.entries.firstOrNull { it.name == name }?.let(state::onSelectCodec)
            },
            onDismiss = { showCodecPopup = false },
        )
    }

    if (showContainerPopup) {
        AeroshiOptionPopup(
            title = "Output Container",
            options = state.allowedContainers.map { SheetOption(it.name, ".${it.ext.uppercase()}", it.label) },
            selected = state.container.name,
            onSelect = { name ->
                AudioOutputContainer.entries.firstOrNull { it.name == name }?.let(state::onSelectContainer)
            },
            onDismiss = { showContainerPopup = false },
        )
    }

    if (showVbrPopup) {
        val opts = if (state.audioCodec == AudioCodec.OPUS) {
            listOf(
                SheetOption("cbr", "CBR", "Constant bitrate"),
                SheetOption("on", "VBR", "Variable bitrate (recommended)"),
                SheetOption("constrained", "CVBR", "Constrained variable bitrate"),
            )
        } else {
            listOf(
                SheetOption("cbr", "CBR", "Constant bitrate"),
                SheetOption("vbr1", "VBR 1", "Smallest size"),
                SheetOption("vbr2", "VBR 2", "Low–medium"),
                SheetOption("vbr3", "VBR 3", "Balanced"),
                SheetOption("vbr4", "VBR 4", "High quality"),
                SheetOption("vbr5", "VBR 5", "Highest quality"),
            )
        }
        AeroshiOptionPopup(
            title = "Rate Control",
            options = opts,
            selected = state.vbrMode,
            onSelect = state::onSelectVbrMode,
            onDismiss = { showVbrPopup = false },
        )
    }

    if (showSampleRatePopup) {
        AeroshiOptionPopup(
            title = stringResource(R.string.audio_gen_sample_rate),
            options = state.allowedSampleRates.map { sr ->
                SheetOption("$sr", "${sr / 1000.0} kHz".replace(".0 kHz", " kHz"), "$sr Hz")
            },
            selected = "${state.sampleRate}",
            onSelect = { it.toIntOrNull()?.let(state::onSelectSampleRate) },
            onDismiss = { showSampleRatePopup = false },
        )
    }

    if (showChannelsPopup) {
        AeroshiOptionPopup(
            title = stringResource(R.string.audio_gen_channels),
            options = listOf(
                SheetOption("keep", stringResource(R.string.audio_gen_channels_keep), "Preserve source channels"),
                SheetOption("mono", stringResource(R.string.audio_gen_channels_mono), "Best for voice / podcast"),
                SheetOption("stereo", stringResource(R.string.audio_gen_channels_stereo), "Standard music output"),
            ),
            selected = state.channels,
            onSelect = state::onSelectChannels,
            onDismiss = { showChannelsPopup = false },
        )
    }

    if (showBitDepthPopup) {
        AeroshiOptionPopup(
            title = stringResource(R.string.audio_gen_bit_depth),
            options = listOf(
                SheetOption("16", "16-bit", "CD quality"),
                SheetOption("24", "24-bit", "Studio quality"),
            ),
            selected = "${state.bitDepth}",
            onSelect = { it.toIntOrNull()?.let(state::onSelectBitDepth) },
            onDismiss = { showBitDepthPopup = false },
        )
    }
}

@Composable
private fun AudioPickerRow(
    label: String,
    value: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (enabled) 1f else 0.45f)
            .clip(RoundedCornerShape(8.dp))
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(vertical = 2.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(label, color = AeroshiColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        Row(
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                value,
                color = AeroshiColors.TextActiveTab,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Icon(
                Lucide.ChevronRight,
                contentDescription = null,
                tint = AeroshiColors.TextMuted,
                modifier = Modifier.size(14.dp),
            )
        }
    }
}

private fun formatAudioCodecTitle(codec: AudioCodec): String = when (codec) {
    AudioCodec.FDK_AAC -> "FDK-AAC (LC)"
    AudioCodec.FDK_AAC_HE -> "FDK-AAC HE"
    AudioCodec.FDK_AAC_HE_V2 -> "FDK-AAC HE-V2"
    AudioCodec.FDK_XHE_AAC -> "FDK xHE-AAC"
    AudioCodec.AAC -> "AAC (Native)"
    AudioCodec.OPUS -> "Opus"
    AudioCodec.AC3 -> "AC3 (Dolby Digital)"
    AudioCodec.EAC3 -> "E-AC3 (Dolby Digital+)"
    AudioCodec.FLAC -> "FLAC"
    AudioCodec.ALAC -> "ALAC"
    AudioCodec.PCM_S16LE -> "PCM 16-bit (WAV)"
    AudioCodec.PCM_S24LE -> "PCM 24-bit (WAV)"
    AudioCodec.PCM_F32LE -> "PCM 32-bit Float (WAV)"
}
