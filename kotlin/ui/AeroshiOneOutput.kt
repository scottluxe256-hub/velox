package com.scott.aeroshi.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.input.setTextAndPlaceCursorAtEnd
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.rememberSliderState
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.*
import com.scott.aeroshi.R
import com.scott.aeroshi.logics.*
import com.scott.aeroshi.presets.AudioCodec
import com.scott.aeroshi.presets.AudioTuneProfile
import com.scott.aeroshi.presets.ColorRange
import com.scott.aeroshi.presets.ColorSpace
import com.scott.aeroshi.presets.Profile
import com.scott.aeroshi.presets.ScaleAlgo
import com.scott.aeroshi.presets.VideoCodec
import java.util.Locale

private val selectableAudioPresets = AudioTuneProfile.entries.filter { it != AudioTuneProfile.CUSTOM }

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AeroshiOneOutput(
    state: VideoOutputState,
    codec: VideoCodec,
    audioCodec: AudioCodec,
    enabled: Boolean,
    onStateChange: (VideoOutputState) -> Unit,
    modifier: Modifier = Modifier,
) {
    val norm = remember(state, codec, audioCodec) { state.applyNormalized(codec, audioCodec) }
    var activeSheet by remember { mutableStateOf<OutputSheet?>(null) }
    val showChannelsPill = audioCodec != AudioCodec.FDK_AAC_HE && audioCodec != AudioCodec.FDK_AAC_HE_V2

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Row atas: Container & Pixel Format / Bit Depth
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AeroshiGridDropdownCard(
                icon = Lucide.Box,
                label = stringResource(R.string.out_container),
                value = ".${norm.outputExt.uppercase()}",
                enabled = enabled,
                onClick = { activeSheet = OutputSheet.CONTAINER },
                modifier = Modifier.weight(1f),
            )
            AeroshiGridDropdownCard(
                icon = Lucide.Layers,
                label = stringResource(R.string.out_bit_depth),
                value = if (norm.pixFmt.contains("10")) "10-bit" else "8-bit",
                enabled = enabled,
                onClick = { activeSheet = OutputSheet.PIX_FMT },
                modifier = Modifier.weight(1f),
            )
        }

        // Card Color & Scaling
        AeroshiGlassCard(enabled = enabled) {
            AeroshiSettingRow(
                icon = Lucide.Palette,
                label = stringResource(R.string.out_color_space),
                value = colorSpaceLabel(norm.colorSpace),
                enabled = enabled,
                onClick = { activeSheet = OutputSheet.COLOR_SPACE },
            )
            AeroshiDivider(horizontalPadding = 14.dp)
            AeroshiSettingRow(
                icon = Lucide.SunMedium,
                label = stringResource(R.string.out_color_range),
                value = colorRangeLabel(norm.colorRange),
                enabled = enabled,
                onClick = { activeSheet = OutputSheet.COLOR_RANGE },
            )
            AeroshiDivider(horizontalPadding = 14.dp)
            AeroshiSettingRow(
                icon = Lucide.Maximize2,
                label = stringResource(R.string.out_scale_algo),
                value = scaleAlgoLabel(norm.scaleAlgo),
                enabled = enabled,
                onClick = { activeSheet = OutputSheet.SCALE_ALGO },
            )
            if (allowedProfilesFor(codec).size > 1) {
                AeroshiDivider(horizontalPadding = 14.dp)
                AeroshiSettingRow(
                    icon = Lucide.ShieldCheck,
                    label = stringResource(R.string.out_profile),
                    value = profileLabel(norm.profile),
                    enabled = enabled,
                    onClick = { activeSheet = OutputSheet.PROFILE },
                )
            }
            if (codec == VideoCodec.H265 && norm.pixFmt == "yuv420p10le") {
                AeroshiDivider(horizontalPadding = 14.dp)
                OutputToggleRow(
                    icon = Lucide.Tv,
                    title = stringResource(R.string.out_hdr10),
                    subtitle = stringResource(R.string.out_hdr10_sub),
                    checked = norm.isHdr10,
                    enabled = enabled,
                    onCheckedChange = { onStateChange(norm.copy(isHdr10 = it)) },
                )
            }
        }

        // Card Timing & Compatibility
        AeroshiGlassCard(enabled = enabled) {
            OutputToggleRow(
                icon = Lucide.Gauge,
                title = stringResource(R.string.out_fix_cfr),
                subtitle = stringResource(R.string.out_fix_cfr_sub),
                checked = norm.fixCfrSetpts,
                enabled = enabled && !norm.useMinterpolate,
                onCheckedChange = { onStateChange(norm.copy(fixCfrSetpts = it)) },
            )
            AeroshiDivider(horizontalPadding = 14.dp)
            OutputToggleRow(
                icon = Lucide.Film,
                title = stringResource(R.string.out_minterpolate),
                subtitle = stringResource(R.string.out_minterpolate_sub),
                checked = norm.useMinterpolate,
                enabled = enabled,
                onCheckedChange = {
                    onStateChange(norm.copy(useMinterpolate = it, fixCfrSetpts = if (it) false else norm.fixCfrSetpts))
                },
            )
            if (codec.isHevcFamily && norm.outputExt in setOf("mp4", "mov")) {
                AeroshiDivider(horizontalPadding = 14.dp)
                OutputToggleRow(
                    icon = Lucide.Tag,
                    title = stringResource(R.string.out_tag_hvc1),
                    subtitle = stringResource(R.string.out_tag_hvc1_sub),
                    checked = norm.tagHvc1,
                    enabled = enabled,
                    onCheckedChange = { onStateChange(norm.copy(tagHvc1 = it)) },
                )
            }
        }

        // Card Metadata & Title
        AeroshiGlassCard(enabled = enabled) {
            OutputToggleRow(
                icon = Lucide.EyeOff,
                title = stringResource(R.string.out_strip_meta),
                subtitle = stringResource(R.string.out_strip_meta_sub),
                checked = norm.stripMetadata,
                enabled = enabled,
                onCheckedChange = { onStateChange(norm.copy(stripMetadata = it)) },
            )
            AeroshiDivider(horizontalPadding = 14.dp)
            OutputTextFieldRow(
                icon = Lucide.Type,
                label = stringResource(R.string.out_title),
                placeholder = stringResource(R.string.out_title_hint),
                value = norm.title,
                enabled = enabled,
                onValueChange = { onStateChange(norm.copy(title = it)) },
            )
        }

        // Card Audio Output Detail
        AeroshiGlassCard(enabled = enabled) {
            OutputToggleRow(
                icon = Lucide.SlidersHorizontal,
                title = stringResource(R.string.out_audio_preset),
                subtitle = stringResource(R.string.out_audio_preset_sub),
                checked = norm.audioPresetEnabled,
                enabled = enabled,
                onCheckedChange = {
                    if (!it && activeSheet == OutputSheet.AUDIO_PRESET) activeSheet = null
                    onStateChange(norm.copy(audioPresetEnabled = it))
                },
            )
            AnimatedVisibility(visible = norm.audioPresetEnabled) {
                Column(modifier = Modifier.fillMaxWidth()) {
                    AeroshiDivider(horizontalPadding = 14.dp)
                    AeroshiSettingRow(
                        icon = Lucide.Music,
                        label = stringResource(R.string.out_audio_preset_select),
                        value = audioTuneProfileLabel(norm.audioTuneProfile),
                        enabled = enabled,
                        onClick = { activeSheet = OutputSheet.AUDIO_PRESET },
                    )
                }
            }
            AeroshiDivider(horizontalPadding = 14.dp)
            AeroshiSettingRow(
                icon = Lucide.AudioLines,
                label = stringResource(R.string.out_sample_rate),
                value = sampleRateLabel(norm.sampleRate),
                enabled = enabled,
                onClick = { activeSheet = OutputSheet.SAMPLE_RATE },
            )
            if (showChannelsPill) {
                AeroshiDivider(horizontalPadding = 14.dp)
                OutputChannelsRow(
                    selected = norm.audioChannels,
                    enabled = enabled,
                    onSelect = { onStateChange(norm.copy(audioChannels = it)) },
                )
            }
            AeroshiDivider(horizontalPadding = 14.dp)
            OutputToggleRow(
                icon = Lucide.Sparkles,
                title = stringResource(R.string.out_soxr),
                subtitle = stringResource(R.string.out_soxr_sub),
                checked = norm.useSoxr,
                enabled = enabled,
                onCheckedChange = { onStateChange(norm.copy(useSoxr = it)) },
            )
            AeroshiDivider(horizontalPadding = 14.dp)
            OutputToggleRow(
                icon = Lucide.Headphones,
                title = stringResource(R.string.out_extra_stereo),
                subtitle = stringResource(R.string.out_extra_stereo_sub),
                checked = norm.extraStereoEnabled,
                enabled = enabled,
                onCheckedChange = { onStateChange(norm.copy(extraStereoEnabled = it)) },
            )
            AnimatedVisibility(visible = norm.extraStereoEnabled) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 14.dp, end = 14.dp, bottom = 12.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            stringResource(R.string.out_stereo_width),
                            color = AeroshiColors.TextMuted,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            String.format(Locale.ROOT, "%.2fx", norm.extraStereoWidth),
                            color = AeroshiColors.TextActiveTab,
                            fontSize = 11.5.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    val sliderState = rememberSliderState(
                        value = norm.extraStereoWidth,
                        valueRange = 1.0f..1.6f,
                    )
                    LaunchedEffect(norm.extraStereoWidth) {
                        if (sliderState.value != norm.extraStereoWidth) {
                            sliderState.value = norm.extraStereoWidth
                        }
                    }
                    Slider(
                        state = sliderState,
                        onValueChange = {
                            val clamped = it.coerceIn(1.0f, 1.6f)
                            sliderState.value = clamped
                            onStateChange(norm.copy(extraStereoWidth = clamped))
                        },
                        enabled = enabled,
                        colors = SliderDefaults.colors(
                            thumbColor = AeroshiColors.TextActiveTab,
                            activeTrackColor = AeroshiColors.TextActiveTab,
                            inactiveTrackColor = AeroshiColors.SlateBorder,
                        ),
                    )
                }
            }
            AeroshiDivider(horizontalPadding = 14.dp)
            OutputToggleRow(
                icon = Lucide.ArrowRightToLine,
                title = stringResource(R.string.out_pad_audio),
                subtitle = stringResource(R.string.out_pad_audio_sub),
                checked = norm.padAudioToVideo,
                enabled = enabled,
                onCheckedChange = { onStateChange(norm.copy(padAudioToVideo = it)) },
            )
        }
    }

    // Bottom sheets
    when (activeSheet) {
        OutputSheet.CONTAINER -> AeroshiOptionBottomSheet(
            title = stringResource(R.string.out_container),
            options = allowedContainersFor(codec).map { SheetOption(it, ".${it.uppercase()}") },
            selected = norm.outputExt,
            onSelect = { onStateChange(norm.copy(outputExt = it).applyNormalized(codec, audioCodec)) },
            onDismiss = { activeSheet = null },
        )
        OutputSheet.PIX_FMT -> AeroshiOptionBottomSheet(
            title = stringResource(R.string.out_bit_depth),
            options = allowedPixFmtsFor(codec).map { SheetOption(it, pixFmtLabel(it)) },
            selected = norm.pixFmt,
            onSelect = { onStateChange(norm.copy(pixFmt = it).applyNormalized(codec, audioCodec)) },
            onDismiss = { activeSheet = null },
        )
        OutputSheet.COLOR_SPACE -> AeroshiOptionBottomSheet(
            title = stringResource(R.string.out_color_space),
            options = ColorSpace.entries.map { SheetOption(it, colorSpaceLabel(it)) },
            selected = norm.colorSpace,
            onSelect = { onStateChange(norm.copy(colorSpace = it)) },
            onDismiss = { activeSheet = null },
        )
        OutputSheet.COLOR_RANGE -> AeroshiOptionBottomSheet(
            title = stringResource(R.string.out_color_range),
            options = ColorRange.entries.map { SheetOption(it, colorRangeLabel(it)) },
            selected = norm.colorRange,
            onSelect = { onStateChange(norm.copy(colorRange = it)) },
            onDismiss = { activeSheet = null },
        )
        OutputSheet.SCALE_ALGO -> AeroshiOptionBottomSheet(
            title = stringResource(R.string.out_scale_algo),
            options = ScaleAlgo.entries.map { SheetOption(it, scaleAlgoLabel(it)) },
            selected = norm.scaleAlgo,
            onSelect = { onStateChange(norm.copy(scaleAlgo = it)) },
            onDismiss = { activeSheet = null },
        )
        OutputSheet.PROFILE -> AeroshiOptionBottomSheet(
            title = stringResource(R.string.out_profile),
            options = allowedProfilesFor(codec).map { SheetOption(it, profileLabel(it)) },
            selected = norm.profile,
            onSelect = { onStateChange(norm.copy(profile = it)) },
            onDismiss = { activeSheet = null },
        )
        OutputSheet.AUDIO_PRESET -> if (norm.audioPresetEnabled) {
            AeroshiOptionBottomSheet(
                title = stringResource(R.string.out_audio_preset),
                options = selectableAudioPresets.map { SheetOption(it, audioTuneProfileLabel(it), audioTuneProfileSub(it)) },
                selected = norm.audioTuneProfile,
                onSelect = { onStateChange(norm.copy(audioTuneProfile = it)) },
                onDismiss = { activeSheet = null },
            )
        }
        OutputSheet.SAMPLE_RATE -> AeroshiOptionBottomSheet(
            title = stringResource(R.string.out_sample_rate),
            options = allowedSampleRates(audioCodec).map { SheetOption(it, sampleRateLabel(it)) },
            selected = norm.sampleRate,
            onSelect = { onStateChange(norm.copy(sampleRate = it)) },
            onDismiss = { activeSheet = null },
        )
        null -> Unit
    }
}

@Composable
private fun OutputChannelsRow(
    selected: String,
    enabled: Boolean,
    onSelect: (String) -> Unit,
) {
    val options = listOf(
        "keep" to stringResource(R.string.out_ch_keep),
        "mono" to stringResource(R.string.out_ch_mono),
        "stereo" to stringResource(R.string.out_ch_stereo),
    )
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AeroshiIconBadge(Lucide.Volume2)
            Text(stringResource(R.string.out_channels), color = AeroshiColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
        AeroshiPillSelector(
            options = options,
            selected = selected,
            enabled = enabled,
            onSelect = onSelect,
        )
    }
}

@Composable
private fun OutputToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .clickable(
                enabled = enabled,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                role = Role.Switch,
            ) { onCheckedChange(!checked) }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        AeroshiIconBadge(icon)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, color = AeroshiColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(subtitle, color = AeroshiColors.TextMuted, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        AeroshiGlassToggle(checked = checked, onCheckedChange = onCheckedChange, enabled = enabled)
    }
}

@Composable
private fun OutputTextFieldRow(
    icon: ImageVector,
    label: String,
    placeholder: String,
    value: String,
    enabled: Boolean,
    onValueChange: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = if (enabled) 1f else 0.45f }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AeroshiIconBadge(icon)
            Text(label, color = AeroshiColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
        }
        val textState = rememberTextFieldState(initialText = value)
        LaunchedEffect(value) {
            if (textState.text.toString() != value) {
                textState.setTextAndPlaceCursorAtEnd(value)
            }
        }
        LaunchedEffect(textState) {
            snapshotFlow { textState.text.toString() }.collect { current ->
                if (current != value) onValueChange(current)
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(AeroshiColors.Slate1.copy(0.32f))
                .border(1.dp, AeroshiColors.SlateBorder, RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 9.dp),
        ) {
            if (textState.text.isEmpty()) {
                Text(placeholder, color = AeroshiColors.TextMuted.copy(0.75f), fontSize = 12.5.sp)
            }
            BasicTextField(
                state = textState,
                enabled = enabled,
                lineLimits = TextFieldLineLimits.SingleLine,
                textStyle = TextStyle(fontFamily = IbmPlexSans, color = AeroshiColors.TextPrimary, fontSize = 12.5.sp),
                cursorBrush = SolidColor(AeroshiColors.TextActiveTab),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun colorSpaceLabel(cs: ColorSpace): String = when (cs) {
    ColorSpace.KEEP -> stringResource(R.string.out_keep)
    ColorSpace.BT709 -> "BT.709 (HD)"
    ColorSpace.BT601_NTSC -> "BT.601 NTSC"
    ColorSpace.BT601_PAL -> "BT.601 PAL"
    ColorSpace.BT2020 -> "BT.2020 (HDR)"
}

@Composable
private fun colorRangeLabel(cr: ColorRange): String = when (cr) {
    ColorRange.KEEP -> stringResource(R.string.out_keep)
    ColorRange.LIMITED -> "Limited (TV)"
    ColorRange.FULL -> "Full (PC)"
}

@Composable
private fun scaleAlgoLabel(sa: ScaleAlgo): String = when (sa) {
    ScaleAlgo.SPLINE -> "Spline"
    ScaleAlgo.LANCZOS -> "Lanczos"
    ScaleAlgo.BICUBIC -> "Bicubic"
    ScaleAlgo.BILINEAR -> "Bilinear"
    ScaleAlgo.AREA -> "Area"
    ScaleAlgo.NEIGHBOR -> "Nearest"
}

@Composable
private fun profileLabel(p: Profile): String = when (p) {
    Profile.AUTO -> stringResource(R.string.adv_auto)
    Profile.BASELINE -> "Baseline"
    Profile.MAIN -> "Main"
    Profile.HIGH -> "High"
    Profile.HIGH10 -> "High 10"
    Profile.MAIN10 -> "Main 10"
    Profile.VP9_0 -> "Profile 0 (8-bit)"
    Profile.VP9_2 -> "Profile 2 (10-bit)"
}

@Composable
private fun audioTuneProfileLabel(p: AudioTuneProfile): String = when (p) {
    AudioTuneProfile.SIGNATURE -> "Signature"
    AudioTuneProfile.ENHANCED -> "Enhanced"
    AudioTuneProfile.SLOWED -> "Slowed"
    AudioTuneProfile.FLOW -> "Flow"
    AudioTuneProfile.CLEAR -> "Clear"
    AudioTuneProfile.DJ -> "DJ"
    AudioTuneProfile.BALANCED -> "Balanced"
    AudioTuneProfile.BASS -> "Bass"
    AudioTuneProfile.VOCAL -> "Vocal"
    AudioTuneProfile.BRIGHT -> "Bright"
    AudioTuneProfile.NORMALIZE -> "Normalize"
    AudioTuneProfile.CUSTOM -> "Signature"
}

@Composable
private fun audioTuneProfileSub(p: AudioTuneProfile): String = when (p) {
    AudioTuneProfile.SIGNATURE -> stringResource(R.string.out_ap_signature_sub)
    AudioTuneProfile.ENHANCED -> stringResource(R.string.out_ap_enhanced_sub)
    AudioTuneProfile.SLOWED -> stringResource(R.string.out_ap_slowed_sub)
    AudioTuneProfile.FLOW -> stringResource(R.string.out_ap_flow_sub)
    AudioTuneProfile.CLEAR -> stringResource(R.string.out_ap_clear_sub)
    AudioTuneProfile.DJ -> stringResource(R.string.out_ap_dj_sub)
    AudioTuneProfile.BALANCED -> stringResource(R.string.out_ap_balanced_sub)
    AudioTuneProfile.BASS -> stringResource(R.string.out_ap_bass_sub)
    AudioTuneProfile.VOCAL -> stringResource(R.string.out_ap_vocal_sub)
    AudioTuneProfile.BRIGHT -> stringResource(R.string.out_ap_bright_sub)
    AudioTuneProfile.NORMALIZE -> stringResource(R.string.out_ap_normalize_sub)
    AudioTuneProfile.CUSTOM -> stringResource(R.string.out_ap_signature_sub)
}
