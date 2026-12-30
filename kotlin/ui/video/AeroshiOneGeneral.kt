package com.scott.aeroshi.ui

import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.composables.icons.lucide.*
import com.scott.aeroshi.R
import com.scott.aeroshi.logics.*
import java.util.Locale

@Composable
fun AeroshiOneGeneralSection(state: OneGeneralState, horizontalPad: Dp, modifier: Modifier = Modifier) {
    var showCodec by remember { mutableStateOf(false) }; var showRes by remember { mutableStateOf(false) }
    var showFps by remember { mutableStateOf(false) }; var showSpeed by remember { mutableStateOf(false) }
    val enabled = state.controlsEnabled
    val placeholder = !state.hasVideo && !state.oneTopState.presetsEnabled && !state.hasImportedSnapshot

    Column(modifier.fillMaxWidth().padding(horizontal = horizontalPad), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        AnimatedVisibility(!state.hasVideo) { Text(stringResource(R.string.general_pick_video_hint), color = AeroshiColors.TextMuted, fontSize = 11.5.sp, modifier = Modifier.padding(horizontal = 2.dp)) }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AeroshiGridDropdownCard(Lucide.Film, stringResource(R.string.general_video_codec), if (placeholder) stringResource(R.string.general_choose_codec) else state.videoCodec.label, enabled, { showCodec = true }, Modifier.weight(1f), placeholder)
            AeroshiGridDropdownCard(Lucide.Maximize2, stringResource(R.string.general_resolution), state.shortSide?.let { "${it}p" } ?: stringResource(R.string.general_original), enabled && !state.isVideoCopy, { showRes = true }, Modifier.weight(1f))
        }

        AnimatedVisibility(!state.isVideoCopy, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            AeroshiGlassCard(enabled = enabled) {
                Column(Modifier.fillMaxWidth().padding(14.dp, 13.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.general_rate_control), color = AeroshiColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(stringResource(when (state.rateControl) { VideoRateControlMode.CRF -> R.string.general_rc_tag_crf; VideoRateControlMode.VBR -> R.string.general_rc_tag_vbr; VideoRateControlMode.CBR -> R.string.general_rc_tag_cbr }), color = AeroshiColors.TextMuted, fontSize = 11.sp)
                    }
                    AeroshiPillSelector(state.availableRateControlModes.map { it to it.label }, state.rateControl, enabled, state::onSelectRateControl)
                    Text(stringResource(when { state.videoCodec.isHw && state.rateControl == VideoRateControlMode.CRF -> R.string.general_rc_desc_hw_crf; state.rateControl == VideoRateControlMode.CRF -> R.string.general_rc_desc_crf; state.rateControl == VideoRateControlMode.VBR -> R.string.general_rc_desc_vbr; else -> R.string.general_rc_desc_cbr }), color = AeroshiColors.TextMuted, fontSize = 11.sp, lineHeight = 14.sp)
                }
                AeroshiDivider()
                Column(Modifier.fillMaxWidth().padding(14.dp, 13.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    if (state.rateControl == VideoRateControlMode.CRF) {
                        val min = state.videoCodec.crfMin; val max = state.videoCodec.crfMax
                        SliderHeader(stringResource(R.string.general_quality_crf), "CRF ${state.crf} · ${state.videoCodec.qualityLabel(state.crf)}")
                        AeroshiGlassSlider(state.crf, min..max, 1, enabled, state::onCrfChange, minusContentDescription = stringResource(R.string.cd_slider_decrease), plusContentDescription = stringResource(R.string.cd_slider_increase))
                        SliderRangeLabels(stringResource(R.string.general_crf_low_fmt, min), stringResource(R.string.general_crf_high_fmt, max))
                    } else {
                        val range = state.bitrateRangeKbps; val span = range.last - range.first
                        val step = when { span > 10_000 -> 200; span > 1_000 -> 100; else -> 50 }
                        SliderHeader(stringResource(R.string.general_target_bitrate), formatBitrateKbps(state.videoBitrateKbps))
                        AeroshiGlassSlider(state.videoBitrateKbps, range, step, enabled, state::onVideoBitrateChange, minusContentDescription = stringResource(R.string.cd_slider_decrease), plusContentDescription = stringResource(R.string.cd_slider_increase))
                        SliderRangeLabels(formatBitrateKbps(range.first), formatBitrateKbps(range.last))
                        AnimatedVisibility(state.showPrecisionPass) {
                            Row(Modifier.fillMaxWidth().padding(top = 10.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                                    Text(stringResource(R.string.general_precision_pass), color = AeroshiColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                                    Text(stringResource(R.string.general_precision_pass_sub), color = AeroshiColors.TextMuted, fontSize = 10.5.sp)
                                }
                                AeroshiGlassToggle(state.precisionPass, state::onPrecisionPassToggle, enabled = enabled)
                            }
                        }
                    }
                }
                AeroshiDivider()
                AeroshiSettingRow(Lucide.Gauge, stringResource(R.string.general_frame_rate), state.targetFps?.let { "$it fps" } ?: stringResource(R.string.general_original), enabled, { showFps = true })
                AeroshiDivider(14.dp)
                AeroshiSettingRow(Lucide.Zap, stringResource(R.string.general_speed), state.videoCodec.formatSpeedLabel(state.encoderPreset), enabled && !state.videoCodec.isHw, { showSpeed = true })
            }
        }
        Spacer(Modifier.height(2.dp))
        AeroshiGeneralAudioSection(state.audio, state.outputExt, enabled, state::onSwitchContainerToMkv, showPlaceholder = placeholder, videoCodecId = state.videoCodec.id, onSwitchContainer = state::onSwitchContainerTo)
    }

    if (showCodec) AeroshiOptionPopup(stringResource(R.string.general_video_codec), options = VideoCodecSpec.entries.map { spec ->
        val ok = state.isHwCodecSupported(spec)
        SheetOption(spec, spec.label, if (spec.isHw && !ok) stringResource(R.string.general_hw_unavailable_sub) else spec.subtitle, when { spec.isHw && !ok -> stringResource(R.string.general_badge_unsupported); spec.isHw -> "HW"; spec.isCopy -> "Stream"; else -> "CPU" }, ok)
    }, selected = state.videoCodec, onSelect = state::onSelectVideoCodec, onDismiss = { showCodec = false })

    if (showRes) {
        val hw = state.activeHwCapability
        val opts = buildList<SheetOption<Int?>> {
            val origOk = state.isResolutionSupported(null)
            add(SheetOption<Int?>(null, stringResource(R.string.general_original), if (origOk) stringResource(R.string.general_original_res_sub) else stringResource(R.string.general_hw_limit_fmt, hw?.maxShortSide ?: 0), enabled = origOk))
            MediaCodecEvaluator.ALLOWED_SHORT_SIDES.forEach { res ->
                val ok = state.isResolutionSupported(res); val maxFps = hw?.maxFpsForShortSide(res)
                add(SheetOption(res, "${res}p", when { hw != null && ok && maxFps != null -> "HW max $maxFps fps"; hw != null && !ok -> stringResource(R.string.general_badge_unsupported); else -> null }, enabled = ok))
            }
        }
        AeroshiOptionPopup(stringResource(R.string.general_resolution), options = opts, selected = state.shortSide, onSelect = state::onSelectResolution, onDismiss = { showRes = false })
    }

    if (showFps) {
        val maxFps = state.maxFpsForCurrentHwResolution()
        val opts = buildList<SheetOption<Int?>> {
            val origOk = state.isFpsSupported(null)
            add(SheetOption<Int?>(null, stringResource(R.string.general_original), if (origOk) stringResource(R.string.general_original_fps_sub) else "Exceeds HW limit (max ${maxFps ?: 0} fps)", enabled = origOk))
            MediaCodecEvaluator.ALLOWED_FPS.forEach { fps -> val ok = state.isFpsSupported(fps); add(SheetOption(fps, "$fps fps", if (maxFps != null && !ok) "Exceeds HW limit" else null, enabled = ok)) }
        }
        AeroshiOptionPopup(stringResource(R.string.general_frame_rate), options = opts, selected = state.targetFps, onSelect = state::onSelectFps, onDismiss = { showFps = false })
    }

    if (showSpeed && !state.videoCodec.isHw && !state.videoCodec.isCopy) {
        val sub = when (state.videoCodec) { VideoCodecSpec.AV1 -> "Lower preset number = slower, better efficiency"; VideoCodecSpec.VP9 -> "Lower number = slower, better quality"; else -> "Slower preset = better compression efficiency" }
        AeroshiOptionPopup(stringResource(R.string.general_speed), sub, state.videoCodec.speedOptions.map { SheetOption(it, state.videoCodec.formatSpeedLabel(it)) }, state.encoderPreset, state::onSelectSpeed, { showSpeed = false })
    }
}

@Composable
private fun SliderHeader(title: String, value: String) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
    Text(title, color = AeroshiColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
    Text(value, color = AeroshiColors.TextActiveTab, style = androidx.compose.material3.LocalTextStyle.current.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold).tabular())
}

@Composable
private fun SliderRangeLabels(left: String, right: String) = Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
    Text(left, color = AeroshiColors.TextMuted, fontSize = 10.5.sp); Text(right, color = AeroshiColors.TextMuted, fontSize = 10.5.sp)
}

@Composable
fun AeroshiGeneralAudioSection(
    state: AudioTrackState, containerExt: String, controlsEnabled: Boolean, onSwitchToMkv: () -> Unit,
    modifier: Modifier = Modifier, showPlaceholder: Boolean = false, videoCodecId: String? = null, onSwitchContainer: ((String) -> Unit)? = null,
) {
    var showCodec by remember { mutableStateOf(false) }; var showBitrate by remember { mutableStateOf(false) }; var showVbr by remember { mutableStateOf(false) }
    val warn = state.containerWarningInfo(containerExt, videoCodecId)
    val picked = state.pickedAudio

    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 2.dp), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(stringResource(R.string.general_audio_track), color = AeroshiColors.TextMuted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, letterSpacing = 1.2.sp)
            Row(Modifier.graphicsLayer { alpha = if (controlsEnabled && state.canToggleReplace) 1f else 0.42f }, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(R.string.general_audio_replace), color = if (state.replaceEnabled && state.canToggleReplace) AeroshiColors.TextActiveTab else AeroshiColors.TextMuted, fontSize = 11.5.sp, fontWeight = FontWeight.Medium)
                AeroshiGlassToggle(state.replaceEnabled && state.canToggleReplace, state::onReplaceToggle, enabled = controlsEnabled && state.canToggleReplace)
            }
        }
        AeroshiGlassCard(enabled = controlsEnabled) {
            AnimatedVisibility(state.replaceEnabled && state.canToggleReplace, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
                Column {
                    if (picked != null || state.isProbingAudio) {
                        AeroshiMediaPickerCard(
                            title = if (state.isProbingAudio) stringResource(R.string.general_audio_reading) else picked!!.displayName,
                            subtitle = when {
                                state.isProbingAudio -> stringResource(R.string.general_audio_reading_sub)
                                picked != null && picked.fromVideoContainer -> stringResource(R.string.general_audio_from_video_fmt, picked.metaLine)
                                else -> picked!!.metaLine
                            },
                            fallbackIcon = if (picked?.fromVideoContainer == true) Lucide.Film else Lucide.Music,
                            hasItem = picked != null,
                            isLoading = state.isProbingAudio,
                            enabled = controlsEnabled,
                            isWarning = false,
                            onClick = { if (picked?.fromVideoContainer == true) state.openVideoAudioPicker() else state.openAudioOnlyPicker() },
                            onClear = state::clearPickedAudio,
                            clearContentDescription = stringResource(R.string.cd_clear_audio),
                            badgeSize = 34.dp,
                            cornerRadius = 13.dp,
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                        )
                    } else {
                        val borderColor = if (state.isMissingReplaceAudio) AeroshiColors.Warning.copy(0.55f) else AeroshiColors.SlateBorder
                        val bgColor = if (state.isMissingReplaceAudio) AeroshiColors.WarningBg else AeroshiColors.Slate1.copy(0.42f)
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(12.dp),
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(13.dp))
                                    .background(bgColor)
                                    .border(1.dp, borderColor, RoundedCornerShape(13.dp))
                                    .clickable(enabled = controlsEnabled) { state.openAudioOnlyPicker() }
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            ) {
                                Icon(Lucide.Music, null, tint = AeroshiColors.TextActiveTab, modifier = Modifier.size(16.dp))
                                Text(stringResource(R.string.general_audio_from_audio), color = AeroshiColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }
                            Row(
                                modifier = Modifier
                                    .weight(1f)
                                    .clip(RoundedCornerShape(13.dp))
                                    .background(bgColor)
                                    .border(1.dp, borderColor, RoundedCornerShape(13.dp))
                                    .clickable(enabled = controlsEnabled) { state.openVideoAudioPicker() }
                                    .padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                            ) {
                                Icon(Lucide.Film, null, tint = AeroshiColors.TextActiveTab, modifier = Modifier.size(16.dp))
                                Text(stringResource(R.string.general_audio_from_video), color = AeroshiColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                            }
                        }
                    }
                    AeroshiDivider()
                }
            }
            AeroshiSettingRow(if (state.isMute) Lucide.VolumeX else Lucide.Volume2, stringResource(R.string.general_audio_codec), if (showPlaceholder) stringResource(R.string.general_choose_codec) else state.selectedCodec.label, controlsEnabled, { showCodec = true }, isPlaceholder = showPlaceholder)

            if (!showPlaceholder && state.supportedRateModes.isNotEmpty()) {
                AeroshiDivider(14.dp)
                Row(Modifier.fillMaxWidth().padding(14.dp, 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        AeroshiIconBadge(Lucide.SlidersHorizontal); Text(stringResource(R.string.general_audio_mode), color = AeroshiColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    }
                    AeroshiPillSelector(state.supportedRateModes.map { it to it.label }, state.rateMode, controlsEnabled, state::onSelectRateMode)
                }
            }
            if (!showPlaceholder && (state.showFdkVbrSelector || state.showBitrateRow)) {
                AeroshiDivider(14.dp)
                if (state.showFdkVbrSelector) AeroshiSettingRow(Lucide.Gauge, stringResource(R.string.general_audio_vbr_quality), "VBR ${state.fdkVbrLevel}", controlsEnabled, { showVbr = true })
                else AeroshiSettingRow(Lucide.Gauge, stringResource(R.string.general_audio_bitrate), formatBitrateKbps(state.bitrateKbps), controlsEnabled, { showBitrate = true })
            }
            if (!showPlaceholder && state.showProfileRow) {
                AeroshiDivider(14.dp)
                Column(Modifier.fillMaxWidth().padding(14.dp, 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.SpaceBetween) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            AeroshiIconBadge(Lucide.SlidersHorizontal); Text(stringResource(R.string.general_audio_profile), color = AeroshiColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                        }
                        AeroshiPillSelector(FdkAacProfile.entries.map { it to it.label }, state.fdkProfile, controlsEnabled, state::onSelectFdkProfile)
                    }
                    if (state.fdkProfile == FdkAacProfile.HE_V2) Text(stringResource(R.string.general_audio_hev2_note), color = AeroshiColors.TextMuted, fontSize = 10.5.sp, modifier = Modifier.padding(start = 38.dp))
                }
            }
            if (!showPlaceholder && warn != null) {
                AeroshiDivider()
                Row(Modifier.fillMaxWidth().background(AeroshiColors.WarningBg).padding(14.dp, 10.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    Icon(Lucide.Info, null, tint = AeroshiColors.Warning, modifier = Modifier.size(15.dp))
                    Text(warn.message, color = AeroshiColors.WarningText, fontSize = 11.sp, lineHeight = 14.sp, modifier = Modifier.weight(1f))
                    Box(Modifier.clip(RoundedCornerShape(8.dp)).border(1.dp, AeroshiColors.Warning.copy(0.55f), RoundedCornerShape(8.dp)).clickable(controlsEnabled) { if (onSwitchContainer != null) onSwitchContainer(warn.targetExt) else onSwitchToMkv() }.padding(8.dp, 5.dp)) {
                        Text(stringResource(R.string.general_switch_container_fmt, warn.targetExt.uppercase(Locale.ROOT)), color = AeroshiColors.WarningText, fontSize = 10.5.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }

    if (showCodec) AeroshiOptionPopup(stringResource(R.string.general_audio_codec), options = AudioCodecOption.entries.map { SheetOption(it, it.label, it.subtitle, if (it.isLossless) "Lossless" else null) }, selected = state.selectedCodec, onSelect = state::onSelectCodec, onDismiss = { showCodec = false })
    if (showBitrate) AeroshiOptionPopup(stringResource(R.string.general_audio_bitrate), options = state.availableBitratesKbps.map { SheetOption(it, formatBitrateKbps(it)) }, selected = state.bitrateKbps, onSelect = state::onSelectBitrate, onDismiss = { showBitrate = false })
    if (showVbr) AeroshiOptionPopup(stringResource(R.string.general_audio_vbr_quality), stringResource(R.string.general_audio_vbr_sheet_sub), (1..5).map { SheetOption(it, "VBR $it") }, state.fdkVbrLevel, state::onSelectFdkVbrLevel, { showVbr = false })
}
