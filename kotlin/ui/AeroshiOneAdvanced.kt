package com.scott.aeroshi.ui

import androidx.compose.animation.*
import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.window.Dialog
import com.composables.icons.lucide.*
import com.scott.aeroshi.R
import com.scott.aeroshi.logics.*
import com.scott.aeroshi.presets.*
import java.util.Locale

@Composable
fun AeroshiOneAdvancedSection(
    state: OneAdvancedState,
    horizontalPad: Dp,
    modifier: Modifier = Modifier,
) {
    var showGop by remember { mutableStateOf(false) }
    var showMe by remember { mutableStateOf(false) }
    var showAqMode by remember { mutableStateOf(false) }
    var showRdoq by remember { mutableStateOf(false) }
    var showSvtTune by remember { mutableStateOf(false) }
    var showVp9Tune by remember { mutableStateOf(false) }
    var showVp9Aq by remember { mutableStateOf(false) }
    var showCustomDialog by remember { mutableStateOf(false) }

    val enabled = state.controlsEnabled
    val autoLabel = stringResource(R.string.adv_auto)
    val noneLabel = stringResource(R.string.adv_none)
    val meLabel = state.availableMeOptions.firstOrNull { it.key == state.me.key }?.label ?: state.me.key.uppercase(Locale.ROOT)
    val aqLabel = state.availableAqModes.firstOrNull { it.id == state.aqMode }?.label ?: "${state.aqMode}"

    Column(
        modifier.fillMaxWidth().padding(horizontal = horizontalPad),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (state.isHwOrCopy) {
            AeroshiGlassCard(enabled = false) {
                Box(Modifier.fillMaxWidth().padding(14.dp, 16.dp), contentAlignment = Alignment.Center) {
                    Text(
                        text = stringResource(R.string.adv_hw_or_copy_disabled),
                        color = AeroshiColors.TextMuted,
                        fontSize = 11.5.sp,
                        lineHeight = 15.sp,
                    )
                }
            }
            return@Column
        }

        // Card 1 — GOP & Motion
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AeroshiGridDropdownCard(
                icon = Lucide.KeyRound,
                label = stringResource(R.string.adv_gop),
                value = state.gopSize?.toString() ?: autoLabel,
                enabled = enabled,
                onClick = { showGop = true },
                modifier = Modifier.weight(1f),
            )
            AeroshiGridDropdownCard(
                icon = Lucide.Move,
                label = stringResource(R.string.adv_motion_me),
                value = if (state.availableMeOptions.isNotEmpty()) meLabel.substringBefore(" ") else autoLabel,
                enabled = enabled && state.availableMeOptions.isNotEmpty(),
                onClick = { showMe = true },
                modifier = Modifier.weight(1f),
            )
        }

        // Card 2 — Frame & Rate Control
        AeroshiGlassCard(enabled = enabled) {
            Column(Modifier.fillMaxWidth().padding(14.dp, 13.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.adv_frame_rc_group), color = AeroshiColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)

                AdvSliderBlock(stringResource(R.string.adv_ref_frames), "${state.refFrames}", state.refFrames, 1..8, 1, enabled, state::onRefFramesChange)
                AdvSliderBlock(stringResource(R.string.adv_bframes), "${state.bframes}", state.bframes, 0..8, 1, enabled, state::onBframesChange)
                AdvSliderBlock(stringResource(R.string.adv_rc_lookahead), "${state.rcLookahead}", state.rcLookahead, 0..120, 5, enabled, state::onRcLookaheadChange)
                AdvSliderBlock(
                    title = stringResource(R.string.adv_qcomp),
                    valueText = String.format(Locale.US, "%.2f", state.qcomp),
                    value = (state.qcomp * 100f).toInt(),
                    range = 0..100,
                    step = 5,
                    enabled = enabled,
                    onValueChange = state::onQcompStepChange,
                )
            }
            AeroshiDivider()
            AdvToggleRow(Lucide.GitBranch, stringResource(R.string.adv_mb_cu_tree), stringResource(R.string.adv_mb_cu_tree_sub), state.mbCuTree, enabled, state::onMbCuTreeToggle)
            AeroshiDivider(14.dp)
            AdvToggleRow(Lucide.Link2, stringResource(R.string.adv_open_gop), stringResource(R.string.adv_open_gop_sub), state.openGop, enabled, state::onOpenGopToggle)
        }

        // Card 3 — Psycho-Visual & Deblock
        AnimatedVisibility(state.isX264 || state.isX265, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            AeroshiGlassCard(enabled = enabled) {
                AeroshiSettingRow(Lucide.Eye, stringResource(R.string.adv_aq_mode), aqLabel, enabled, { showAqMode = true })
                AeroshiDivider(14.dp)
                Column(Modifier.fillMaxWidth().padding(14.dp, 13.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AdvSliderBlock(
                        title = stringResource(R.string.adv_aq_strength),
                        valueText = String.format(Locale.US, "%.1f", state.aqStrength),
                        value = (state.aqStrength * 10f).toInt(),
                        range = 0..30,
                        step = 1,
                        enabled = enabled,
                        onValueChange = state::onAqStrengthStepChange,
                    )
                    AdvSliderBlock(
                        title = stringResource(R.string.adv_psy_rd),
                        valueText = String.format(Locale.US, "%.1f", state.psyRd),
                        value = (state.psyRd * 10f).toInt(),
                        range = 0..50,
                        step = 1,
                        enabled = enabled,
                        onValueChange = state::onPsyRdStepChange,
                    )
                    if (state.isX264) {
                        AdvSliderBlock(
                            title = stringResource(R.string.adv_psy_trellis),
                            valueText = String.format(Locale.US, "%.1f", state.psyTrellis),
                            value = (state.psyTrellis * 10f).toInt(),
                            range = 0..20,
                            step = 1,
                            enabled = enabled,
                            onValueChange = state::onPsyTrellisStepChange,
                        )
                    }
                }
                AeroshiDivider()
                AdvToggleRow(Lucide.Scissors, stringResource(R.string.adv_deblock), stringResource(R.string.adv_deblock_sub), state.deblockEnabled, enabled, state::onDeblockToggle)
                AnimatedVisibility(state.deblockEnabled) {
                    Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        AdvSliderBlock(stringResource(R.string.adv_deblock_alpha), "${state.deblockAlpha}", state.deblockAlpha, -6..6, 1, enabled, state::onDeblockAlphaChange)
                        AdvSliderBlock(stringResource(R.string.adv_deblock_beta), "${state.deblockBeta}", state.deblockBeta, -6..6, 1, enabled, state::onDeblockBetaChange)
                    }
                }
                if (state.isX265) {
                    AeroshiDivider()
                    AeroshiSettingRow(Lucide.SlidersHorizontal, stringResource(R.string.adv_rdoq_preset), state.rdoqPreset.label, enabled, { showRdoq = true })
                    if (state.rdoqPreset.level > 0) {
                        Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 13.dp)) {
                            AdvSliderBlock(
                                title = stringResource(R.string.adv_psy_rdoq),
                                valueText = String.format(Locale.US, "%.1f", state.psyRdoq),
                                value = (state.psyRdoq * 10f).toInt(),
                                range = 0..50,
                                step = 1,
                                enabled = enabled,
                                onValueChange = state::onPsyRdoqStepChange,
                            )
                        }
                    }
                }
            }
        }

        // Card 4 — Codec-Specific
        AnimatedVisibility(state.isX265 || state.isAv1 || state.isVp9, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            AeroshiGlassCard(enabled = enabled) {
                when {
                    state.isX265 -> {
                        AdvToggleRow(Lucide.Layers, stringResource(R.string.adv_sao), stringResource(R.string.adv_sao_sub), state.sao, enabled, state::onSaoToggle)
                        AeroshiDivider(14.dp)
                        AdvToggleRow(Lucide.Blend, stringResource(R.string.adv_strong_intra_smoothing), stringResource(R.string.adv_strong_intra_smoothing_sub), state.strongIntraSmoothing, enabled, state::onStrongIntraSmoothingToggle)
                    }
                    state.isAv1 -> {
                        val tuneLabel = AdvSvtTuneOption.entries.firstOrNull { it.id == state.svtTune }?.label ?: "${state.svtTune}"
                        AeroshiSettingRow(Lucide.SlidersHorizontal, stringResource(R.string.adv_svt_tune), tuneLabel, enabled, { showSvtTune = true })
                        AeroshiDivider(14.dp)
                        Column(Modifier.fillMaxWidth().padding(14.dp, 13.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            AdvSliderBlock(stringResource(R.string.adv_lookahead), "${state.svtLookahead}", state.svtLookahead, 0..120, 1, enabled, state::onSvtLookaheadChange)
                            AdvSliderBlock(stringResource(R.string.adv_film_grain), "${state.filmGrain}", state.filmGrain, 0..50, 1, enabled, state::onFilmGrainChange)
                            AdvSliderBlock(stringResource(R.string.adv_sharpness), "${state.svtSharpness}", state.svtSharpness, -7..7, 1, enabled, state::onSvtSharpnessChange)
                            if (state.enableQm) {
                                AdvSliderBlock(stringResource(R.string.adv_qm_min), "${state.qmMin}", state.qmMin, 0..15, 1, enabled, state::onQmMinChange)
                                AdvSliderBlock(stringResource(R.string.adv_qm_max), "${state.qmMax}", state.qmMax, 0..15, 1, enabled, state::onQmMaxChange)
                            }
                            if (state.enableVarianceBoost) {
                                AdvSliderBlock(stringResource(R.string.adv_var_boost_strength), "${state.varianceBoostStrength}", state.varianceBoostStrength, 1..4, 1, enabled, state::onVarianceBoostStrengthChange)
                            }
                        }
                        AeroshiDivider()
                        AdvToggleRow(Lucide.Grid2x2, stringResource(R.string.adv_enable_qm), stringResource(R.string.adv_enable_qm_sub), state.enableQm, enabled, state::onEnableQmToggle)
                        AeroshiDivider(14.dp)
                        AdvToggleRow(Lucide.Eraser, stringResource(R.string.adv_film_grain_denoise), stringResource(R.string.adv_film_grain_denoise_sub), state.filmGrainDenoise, enabled, state::onFilmGrainDenoiseToggle)
                        AeroshiDivider(14.dp)
                        AdvToggleRow(Lucide.Contrast, stringResource(R.string.adv_enable_var_boost), stringResource(R.string.adv_enable_var_boost_sub), state.enableVarianceBoost, enabled, state::onEnableVarianceBoostToggle)
                    }
                    state.isVp9 -> {
                        val tuneLabel = AdvVp9TuneOption.entries.firstOrNull { it.key == state.vp9Tune.key }?.label ?: "Default"
                        val aqVp9Label = AdvVp9AqModeOption.entries.firstOrNull { it.id == state.vp9AqMode }?.label ?: "${state.vp9AqMode}"
                        AeroshiSettingRow(Lucide.SlidersHorizontal, stringResource(R.string.adv_vp9_tune), tuneLabel, enabled, { showVp9Tune = true })
                        AeroshiDivider(14.dp)
                        AeroshiSettingRow(Lucide.Eye, stringResource(R.string.adv_vp9_aq_mode), aqVp9Label, enabled, { showVp9Aq = true })
                        AeroshiDivider(14.dp)
                        AdvToggleRow(Lucide.Repeat, stringResource(R.string.adv_auto_alt_ref), stringResource(R.string.adv_auto_alt_ref_sub), state.autoAltRef, enabled, state::onAutoAltRefToggle)
                        AeroshiDivider(14.dp)
                        AdvToggleRow(Lucide.Gauge, stringResource(R.string.adv_realtime_mode), stringResource(R.string.adv_realtime_mode_sub), state.isRealtime, enabled, state::onRealtimeToggle)
                    }
                }
            }
        }

        // Card 5 — Custom Params
        AeroshiGlassCard(enabled = enabled) {
            AeroshiSettingRow(
                icon = Lucide.Terminal,
                label = stringResource(R.string.adv_custom_params),
                value = state.customParams.trim().ifBlank { noneLabel },
                enabled = enabled,
                onClick = { showCustomDialog = true },
            )
        }
    }

    if (showGop) AeroshiOptionPopup(
        title = stringResource(R.string.adv_gop_title),
        subtitle = stringResource(R.string.adv_gop_sub),
        options = state.gopChipOptions.map { SheetOption(it, it?.toString() ?: autoLabel) },
        selected = state.gopSize,
        onSelect = state::onSelectGop,
        onDismiss = { showGop = false },
    )
    if (showMe) AeroshiOptionPopup(
        title = stringResource(R.string.adv_motion_me_title),
        options = state.availableMeOptions.map { SheetOption(it, it.label) },
        selected = state.availableMeOptions.firstOrNull { it.key == state.me.key } ?: AdvMeOption.HEX,
        onSelect = state::onSelectMe,
        onDismiss = { showMe = false },
    )
    if (showAqMode) AeroshiOptionPopup(
        title = stringResource(R.string.adv_aq_mode),
        options = state.availableAqModes.map { SheetOption(it.id, it.label) },
        selected = state.aqMode,
        onSelect = state::onSelectAqMode,
        onDismiss = { showAqMode = false },
    )
    if (showRdoq) AeroshiOptionPopup(
        title = stringResource(R.string.adv_rdoq_preset),
        options = AdvRdoqPreset.entries.map { SheetOption(it, it.label) },
        selected = state.rdoqPreset,
        onSelect = state::onSelectRdoqPreset,
        onDismiss = { showRdoq = false },
    )
    if (showSvtTune) AeroshiOptionPopup(
        title = stringResource(R.string.adv_svt_tune),
        options = AdvSvtTuneOption.entries.map { SheetOption(it.id, it.label) },
        selected = state.svtTune,
        onSelect = state::onSelectSvtTune,
        onDismiss = { showSvtTune = false },
    )
    if (showVp9Tune) AeroshiOptionPopup(
        title = stringResource(R.string.adv_vp9_tune),
        options = AdvVp9TuneOption.entries.map { SheetOption(it.key, it.label) },
        selected = state.vp9Tune.key,
        onSelect = { key -> state.onSelectVp9Tune(Vp9Tune.entries.firstOrNull { it.key == key } ?: Vp9Tune.DEFAULT) },
        onDismiss = { showVp9Tune = false },
    )
    if (showVp9Aq) AeroshiOptionPopup(
        title = stringResource(R.string.adv_vp9_aq_mode),
        options = AdvVp9AqModeOption.entries.map { SheetOption(it.id, it.label) },
        selected = state.vp9AqMode,
        onSelect = state::onSelectVp9AqMode,
        onDismiss = { showVp9Aq = false },
    )
    if (showCustomDialog) {
        var draft by remember(state.customParams) { mutableStateOf(state.customParams) }
        Dialog(onDismissRequest = { showCustomDialog = false }) {
            val shape = RoundedCornerShape(18.dp)
            Column(
                Modifier.fillMaxWidth().clip(shape)
                    .background(AeroshiColors.DialogBg)
                    .border(1.dp, AeroshiColors.SlateBorderStrong, shape)
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(stringResource(R.string.adv_custom_params), color = AeroshiColors.TextActiveTab, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = { Text(stringResource(R.string.adv_custom_params_hint), color = AeroshiColors.TextMuted, fontSize = 12.sp) },
                    singleLine = false,
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AeroshiGlassButton(stringResource(R.string.action_cancel), Lucide.X, { showCustomDialog = false }, Modifier.weight(1f), height = 38.dp)
                    AeroshiGlassButton(stringResource(R.string.action_apply), Lucide.Check, { state.onCustomParamsChange(draft); showCustomDialog = false }, Modifier.weight(1f), height = 38.dp)
                }
            }
        }
    }
}

@Composable
private fun AdvSliderBlock(
    title: String,
    valueText: String,
    value: Int,
    range: IntRange,
    step: Int,
    enabled: Boolean,
    onValueChange: (Int) -> Unit,
) = Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = AeroshiColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
        Text(valueText, color = AeroshiColors.TextActiveTab, style = TextStyle(fontFamily = IbmPlexSans, fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold).tabular())
    }
    AeroshiGlassSlider(
        value = value,
        valueRange = range,
        step = step,
        enabled = enabled,
        onValueChange = onValueChange,
        minusContentDescription = stringResource(R.string.cd_slider_decrease),
        plusContentDescription = stringResource(R.string.cd_slider_increase),
    )
}

@Composable
private fun AdvToggleRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
) = Row(
    Modifier.fillMaxWidth().padding(14.dp, 11.dp),
    horizontalArrangement = Arrangement.spacedBy(10.dp),
    verticalAlignment = Alignment.CenterVertically,
) {
    AeroshiIconBadge(icon)
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, color = AeroshiColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
        Text(subtitle, color = AeroshiColors.TextMuted, fontSize = 10.5.sp, lineHeight = 13.5.sp)
    }
    AeroshiGlassToggle(checked, onToggle, enabled = enabled)
}
