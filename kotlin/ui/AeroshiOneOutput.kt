package com.scott.aeroshi.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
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
import com.scott.aeroshi.presets.ColorRange
import com.scott.aeroshi.presets.ColorSpace
import com.scott.aeroshi.presets.Profile
import com.scott.aeroshi.presets.ScaleAlgo
import com.scott.aeroshi.presets.VideoCodec

@Composable
fun AeroshiOneOutput(
    state: VideoOutputState,
    codec: VideoCodec,
    enabled: Boolean,
    onStateChange: (VideoOutputState) -> Unit,
    modifier: Modifier = Modifier,
) {
    val norm = remember(state, codec) { state.applyNormalized(codec) }
    var activeSheet by remember { mutableStateOf<OutputSheet?>(null) }

    Column(
        modifier = modifier.fillMaxWidth(),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Row atas: Card kiri (Container) & kanan (Pixel Format / Bit Depth) — sama seperti General & Advanced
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
            AeroshiSettingRow(
                icon = Lucide.AudioLines,
                label = stringResource(R.string.out_sample_rate),
                value = sampleRateLabel(norm.sampleRate),
                enabled = enabled,
                onClick = { activeSheet = OutputSheet.SAMPLE_RATE },
            )
            AeroshiDivider(horizontalPadding = 14.dp)
            AeroshiSettingRow(
                icon = Lucide.Disc3,
                label = stringResource(R.string.out_audio_bit_depth),
                value = "${norm.audioBitDepth}-bit",
                enabled = enabled,
                onClick = { activeSheet = OutputSheet.AUDIO_BIT_DEPTH },
            )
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
            onSelect = { onStateChange(norm.copy(outputExt = it).applyNormalized(codec)) },
            onDismiss = { activeSheet = null },
        )
        OutputSheet.PIX_FMT -> AeroshiOptionBottomSheet(
            title = stringResource(R.string.out_bit_depth),
            options = allowedPixFmtsFor(codec).map { SheetOption(it, pixFmtLabel(it)) },
            selected = norm.pixFmt,
            onSelect = { onStateChange(norm.copy(pixFmt = it).applyNormalized(codec)) },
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
        OutputSheet.SAMPLE_RATE -> AeroshiOptionBottomSheet(
            title = stringResource(R.string.out_sample_rate),
            options = allowedSampleRates().map { SheetOption(it, sampleRateLabel(it)) },
            selected = norm.sampleRate,
            onSelect = { onStateChange(norm.copy(sampleRate = it)) },
            onDismiss = { activeSheet = null },
        )
        OutputSheet.AUDIO_BIT_DEPTH -> AeroshiOptionBottomSheet(
            title = stringResource(R.string.out_audio_bit_depth),
            options = listOf(SheetOption(16, "16-bit"), SheetOption(24, "24-bit")),
            selected = norm.audioBitDepth,
            onSelect = { onStateChange(norm.copy(audioBitDepth = it)) },
            onDismiss = { activeSheet = null },
        )
        null -> Unit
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
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(AeroshiColors.Slate1.copy(0.32f))
                .border(1.dp, AeroshiColors.SlateBorder, RoundedCornerShape(10.dp))
                .padding(horizontal = 12.dp, vertical = 9.dp),
        ) {
            if (value.isEmpty()) {
                Text(placeholder, color = AeroshiColors.TextMuted.copy(0.75f), fontSize = 12.5.sp)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                enabled = enabled,
                singleLine = true,
                textStyle = TextStyle(fontFamily = IbmPlexSans, color = AeroshiColors.TextPrimary, fontSize = 12.5.sp),
                cursorBrush = SolidColor(AeroshiColors.TextActiveTab),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

private fun colorSpaceLabel(cs: ColorSpace): String = when (cs) {
    ColorSpace.KEEP -> "Keep"
    ColorSpace.BT709 -> "BT.709 (HD)"
    ColorSpace.BT601_NTSC -> "BT.601 NTSC"
    ColorSpace.BT601_PAL -> "BT.601 PAL"
    ColorSpace.BT2020 -> "BT.2020 (HDR)"
}

private fun colorRangeLabel(cr: ColorRange): String = when (cr) {
    ColorRange.KEEP -> "Keep"
    ColorRange.LIMITED -> "Limited (TV)"
    ColorRange.FULL -> "Full (PC)"
}

private fun scaleAlgoLabel(sa: ScaleAlgo): String = when (sa) {
    ScaleAlgo.SPLINE -> "Spline"
    ScaleAlgo.LANCZOS -> "Lanczos"
    ScaleAlgo.BICUBIC -> "Bicubic"
    ScaleAlgo.BILINEAR -> "Bilinear"
    ScaleAlgo.AREA -> "Area"
    ScaleAlgo.NEIGHBOR -> "Nearest"
}

private fun profileLabel(p: Profile): String = when (p) {
    Profile.AUTO -> "Auto"
    Profile.BASELINE -> "Baseline"
    Profile.MAIN -> "Main"
    Profile.HIGH -> "High"
    Profile.HIGH10 -> "High 10"
    Profile.MAIN10 -> "Main 10"
    Profile.VP9_0 -> "Profile 0 (8-bit)"
    Profile.VP9_2 -> "Profile 2 (10-bit)"
}
