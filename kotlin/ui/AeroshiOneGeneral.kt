package com.scott.aeroshi.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Film
import com.composables.icons.lucide.Gauge
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Maximize2
import com.composables.icons.lucide.Zap
import com.scott.aeroshi.R
import com.scott.aeroshi.logics.MediaCodecEvaluator
import com.scott.aeroshi.logics.OneGeneralState
import com.scott.aeroshi.logics.VideoCodecSpec
import com.scott.aeroshi.logics.VideoRateControlMode

@Composable
fun AeroshiOneGeneralSection(
    state: OneGeneralState,
    horizontalPad: Dp,
    modifier: Modifier = Modifier,
) {
    var showCodecSheet by remember { mutableStateOf(false) }
    var showResSheet by remember { mutableStateOf(false) }
    var showFpsSheet by remember { mutableStateOf(false) }
    var showSpeedSheet by remember { mutableStateOf(false) }

    val controlsEnabled = state.controlsEnabled
    val showCodecPlaceholder = !state.hasVideo && !state.oneTopState.presetsEnabled && !state.hasImportedSnapshot
    val cardShape = RoundedCornerShape(18.dp)
    val cardFill = remember {
        Brush.verticalGradient(
            0.00f to AeroshiColors.Slate3.copy(alpha = 0.12f),
            0.55f to AeroshiColors.Slate1.copy(alpha = 0.22f),
            1.00f to AeroshiColors.Slate1.copy(alpha = 0.30f),
        )
    }
    val dividerColor = AeroshiColors.SlateBorder.copy(alpha = 0.45f)

    Column(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPad),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Petunjuk halus saat video belum dipilih
        AnimatedVisibility(visible = !state.hasVideo) {
            Text(
                text = stringResource(R.string.general_pick_video_hint),
                color = AeroshiColors.TextMuted,
                fontSize = 11.5.sp,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
        }

        AnimatedVisibility(visible = state.isCustom) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 2.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = state.sourcePresetName?.let { stringResource(R.string.general_modified_from_fmt, it) }
                        ?: stringResource(R.string.general_custom_badge),
                    color = AeroshiColors.TextActiveTab,
                    fontSize = 11.5.sp,
                    fontWeight = FontWeight.Medium,
                )
                if (state.sourcePresetName != null) {
                    Text(
                        text = stringResource(R.string.general_reset_preset),
                        color = AeroshiColors.TextMuted,
                        fontSize = 11.5.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .border(1.dp, AeroshiColors.SlateBorder, RoundedCornerShape(8.dp))
                            .clickable(enabled = controlsEnabled, onClick = state::resetToSourcePreset)
                            .padding(horizontal = 9.dp, vertical = 4.dp),
                    )
                }
            }
        }

        // Baris atas 2 kolom: Video codec + Resolution
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AeroshiGridDropdownCard(
                icon = Lucide.Film,
                label = stringResource(R.string.general_video_codec),
                value = if (showCodecPlaceholder) stringResource(R.string.general_choose_codec) else state.videoCodec.label,
                enabled = controlsEnabled,
                onClick = { showCodecSheet = true },
                modifier = Modifier.weight(1f),
                isPlaceholder = showCodecPlaceholder,
            )
            AeroshiGridDropdownCard(
                icon = Lucide.Maximize2,
                label = stringResource(R.string.general_resolution),
                value = state.shortSide?.let { "${it}p" } ?: stringResource(R.string.general_original),
                enabled = controlsEnabled && !state.isVideoCopy,
                onClick = { showResSheet = true },
                modifier = Modifier.weight(1f),
            )
        }

        // Kartu kontrol video (sembunyi halus saat Video Codec = Copy)
        AnimatedVisibility(
            visible = !state.isVideoCopy,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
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
                // Rate control pill: CRF | VBR | CBR
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            text = stringResource(R.string.general_rate_control),
                            color = AeroshiColors.TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        Text(
                            text = stringResource(
                                when (state.rateControl) {
                                    VideoRateControlMode.CRF -> R.string.general_rc_tag_crf
                                    VideoRateControlMode.VBR -> R.string.general_rc_tag_vbr
                                    VideoRateControlMode.CBR -> R.string.general_rc_tag_cbr
                                },
                            ),
                            color = AeroshiColors.TextMuted,
                            fontSize = 11.sp,
                        )
                    }

                    AeroshiPillSelector(
                        options = VideoRateControlMode.entries.map { it to it.label },
                        selected = state.rateControl,
                        enabled = controlsEnabled,
                        onSelect = state::onSelectRateControl,
                    )

                    Text(
                        text = stringResource(
                            when {
                                state.videoCodec.isHw && state.rateControl == VideoRateControlMode.CRF ->
                                    R.string.general_rc_desc_hw_crf
                                state.rateControl == VideoRateControlMode.CRF ->
                                    R.string.general_rc_desc_crf
                                state.rateControl == VideoRateControlMode.VBR ->
                                    R.string.general_rc_desc_vbr
                                else ->
                                    R.string.general_rc_desc_cbr
                            },
                        ),
                        color = AeroshiColors.TextMuted,
                        fontSize = 11.sp,
                        lineHeight = 14.sp,
                    )
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(dividerColor),
                )

                // Slider CRF atau Target Bitrate (VBR/CBR)
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 13.dp),
                    verticalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    if (state.rateControl == VideoRateControlMode.CRF) {
                        val crfMin = state.videoCodec.crfMin
                        val crfMax = state.videoCodec.crfMax
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.general_quality_crf),
                                color = AeroshiColors.TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = "CRF ${state.crf} · ${state.videoCodec.qualityLabel(state.crf)}",
                                color = AeroshiColors.TextActiveTab,
                                style = TextStyle(
                                    fontFamily = IbmPlexSans,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum",
                                ),
                            )
                        }
                        AeroshiGlassSlider(
                            value = state.crf,
                            valueRange = crfMin..crfMax,
                            step = 1,
                            enabled = controlsEnabled,
                            onValueChange = state::onCrfChange,
                            minusContentDescription = stringResource(R.string.cd_slider_decrease),
                            plusContentDescription = stringResource(R.string.cd_slider_increase),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = stringResource(R.string.general_crf_low_fmt, crfMin),
                                color = AeroshiColors.TextMuted,
                                fontSize = 10.5.sp,
                            )
                            Text(
                                text = stringResource(R.string.general_crf_high_fmt, crfMax),
                                color = AeroshiColors.TextMuted,
                                fontSize = 10.5.sp,
                            )
                        }
                    } else {
                        val range = state.bitrateRangeKbps
                        val span = range.last - range.first
                        val sliderStep = when { span > 10_000 -> 200; span > 1_000 -> 100; else -> 50 }
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(
                                text = stringResource(R.string.general_target_bitrate),
                                color = AeroshiColors.TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                            )
                            Text(
                                text = formatBitrateKbps(state.videoBitrateKbps),
                                color = AeroshiColors.TextActiveTab,
                                style = TextStyle(
                                    fontFamily = IbmPlexSans,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    fontFeatureSettings = "tnum",
                                ),
                            )
                        }
                        AeroshiGlassSlider(
                            value = state.videoBitrateKbps,
                            valueRange = range,
                            step = sliderStep,
                            enabled = controlsEnabled,
                            onValueChange = state::onVideoBitrateChange,
                            minusContentDescription = stringResource(R.string.cd_slider_decrease),
                            plusContentDescription = stringResource(R.string.cd_slider_increase),
                        )
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                        ) {
                            Text(
                                text = formatBitrateKbps(range.first),
                                color = AeroshiColors.TextMuted,
                                fontSize = 10.5.sp,
                            )
                            Text(
                                text = formatBitrateKbps(range.last),
                                color = AeroshiColors.TextMuted,
                                fontSize = 10.5.sp,
                            )
                        }

                        // Toggle ramah untuk 2-pass (khusus VBR software H.264/H.265/VP9)
                        AnimatedVisibility(visible = state.showPrecisionPass) {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(top = 10.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(
                                    modifier = Modifier.weight(1f),
                                    verticalArrangement = Arrangement.spacedBy(2.dp),
                                ) {
                                    Text(
                                        text = stringResource(R.string.general_precision_pass),
                                        color = AeroshiColors.TextPrimary,
                                        fontSize = 12.5.sp,
                                        fontWeight = FontWeight.Medium,
                                    )
                                    Text(
                                        text = stringResource(R.string.general_precision_pass_sub),
                                        color = AeroshiColors.TextMuted,
                                        fontSize = 10.5.sp,
                                    )
                                }
                                AeroshiGlassToggle(
                                    checked = state.precisionPass,
                                    enabled = controlsEnabled,
                                    onCheckedChange = state::onPrecisionPassToggle,
                                )
                            }
                        }
                    }
                }

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .background(dividerColor),
                )

                // Baris Frame rate (bottom sheet) + Speed (bottom sheet)
                AeroshiSettingRow(
                    icon = Lucide.Gauge,
                    label = stringResource(R.string.general_frame_rate),
                    value = state.targetFps?.let { "${it} fps" } ?: stringResource(R.string.general_original),
                    enabled = controlsEnabled,
                    onClick = { showFpsSheet = true },
                )
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(1.dp)
                        .padding(horizontal = 14.dp)
                        .background(dividerColor),
                )
                AeroshiSettingRow(
                    icon = Lucide.Zap,
                    label = stringResource(R.string.general_speed),
                    value = state.videoCodec.formatSpeedLabel(state.encoderPreset),
                    enabled = controlsEnabled && !state.videoCodec.isHw,
                    onClick = { showSpeedSheet = true },
                )
            }
        }

        Spacer(modifier = Modifier.height(2.dp))

        // Bagian Audio Track + Toggle Replace
        AeroshiGeneralAudioSection(
            state = state.audio,
            containerExt = state.outputExt,
            controlsEnabled = controlsEnabled,
            onSwitchToMkv = state::onSwitchContainerToMkv,
            showPlaceholder = showCodecPlaceholder,
            videoCodecId = state.videoCodec.id,
            onSwitchContainer = state::onSwitchContainerTo,
        )
    }

    // Bottom sheets
    if (showCodecSheet) {
        AeroshiOptionBottomSheet(
            title = stringResource(R.string.general_video_codec),
            options = VideoCodecSpec.entries.map { spec ->
                val supported = state.isHwCodecSupported(spec)
                val badge = when {
                    spec.isHw && !supported -> stringResource(R.string.general_badge_unsupported)
                    spec.isHw -> "HW"
                    spec.isCopy -> "Stream"
                    else -> "CPU"
                }
                SheetOption(
                    value = spec,
                    label = spec.label,
                    subtitle = if (spec.isHw && !supported) {
                        stringResource(R.string.general_hw_unavailable_sub)
                    } else {
                        spec.subtitle
                    },
                    badge = badge,
                    enabled = supported,
                )
            },
            selected = state.videoCodec,
            onSelect = state::onSelectVideoCodec,
            onDismiss = { showCodecSheet = false },
        )
    }

    if (showResSheet) {
        val hwCap = state.activeHwCapability
        val options = buildList {
            val origOk = state.isResolutionSupported(null)
            add(
                SheetOption<Int?>(
                    value = null,
                    label = stringResource(R.string.general_original),
                    subtitle = if (origOk) {
                        stringResource(R.string.general_original_res_sub)
                    } else {
                        stringResource(R.string.general_hw_limit_fmt, hwCap?.maxShortSide ?: 0)
                    },
                    enabled = origOk,
                ),
            )
            MediaCodecEvaluator.ALLOWED_SHORT_SIDES.forEach { res ->
                val ok = state.isResolutionSupported(res)
                val maxFps = hwCap?.maxFpsForShortSide(res)
                add(
                    SheetOption<Int?>(
                        value = res,
                        label = "${res}p",
                        subtitle = when {
                            hwCap != null && ok && maxFps != null -> "HW max ${maxFps} fps"
                            hwCap != null && !ok -> stringResource(R.string.general_badge_unsupported)
                            else -> null
                        },
                        enabled = ok,
                    ),
                )
            }
        }
        AeroshiOptionBottomSheet(
            title = stringResource(R.string.general_resolution),
            options = options,
            selected = state.shortSide,
            onSelect = state::onSelectResolution,
            onDismiss = { showResSheet = false },
        )
    }

    if (showFpsSheet) {
        val maxHwFps = state.maxFpsForCurrentHwResolution()
        val options = buildList {
            val origOk = state.isFpsSupported(null)
            add(
                SheetOption<Int?>(
                    value = null,
                    label = stringResource(R.string.general_original),
                    subtitle = if (origOk) {
                        stringResource(R.string.general_original_fps_sub)
                    } else {
                        "Exceeds HW limit (max ${maxHwFps ?: 0} fps)"
                    },
                    enabled = origOk,
                ),
            )
            MediaCodecEvaluator.ALLOWED_FPS.forEach { fps ->
                val ok = state.isFpsSupported(fps)
                add(
                    SheetOption<Int?>(
                        value = fps,
                        label = "$fps fps",
                        subtitle = if (maxHwFps != null && !ok) "Exceeds HW limit" else null,
                        enabled = ok,
                    ),
                )
            }
        }
        AeroshiOptionBottomSheet(
            title = stringResource(R.string.general_frame_rate),
            options = options,
            selected = state.targetFps,
            onSelect = state::onSelectFps,
            onDismiss = { showFpsSheet = false },
        )
    }

    if (showSpeedSheet && !state.videoCodec.isHw && !state.videoCodec.isCopy) {
        AeroshiOptionBottomSheet(
            title = stringResource(R.string.general_speed),
            subtitle = when (state.videoCodec) {
                VideoCodecSpec.AV1 -> "Lower preset number = slower, better efficiency"
                VideoCodecSpec.VP9 -> "Lower number = slower, better quality"
                else -> "Slower preset = better compression efficiency"
            },
            options = state.videoCodec.speedOptions.map { sp ->
                SheetOption(
                    value = sp,
                    label = state.videoCodec.formatSpeedLabel(sp),
                )
            },
            selected = state.encoderPreset,
            onSelect = state::onSelectSpeed,
            onDismiss = { showSpeedSheet = false },
        )
    }
}
