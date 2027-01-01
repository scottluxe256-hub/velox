package com.scott.aeroshi.ui

import androidx.compose.foundation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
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

    val baseEnabled = state.controlsEnabled && !state.isHwOrCopy
    val x26xEnabled = baseEnabled && (state.isX264 || state.isX265)
    val x264Enabled = baseEnabled && state.isX264
    val x265Enabled = baseEnabled && state.isX265
    val av1Enabled = baseEnabled && state.isAv1
    val vp9Enabled = baseEnabled && state.isVp9

    val autoLabel = stringResource(R.string.adv_auto)
    val meLabel = state.availableMeOptions.firstOrNull { it.key == state.me.key }?.label ?: state.me.key.uppercase(Locale.ROOT)
    val aqLabel = state.availableAqModes.firstOrNull { it.id == state.aqMode }?.label ?: "${state.aqMode}"
    val svtTuneLabel = AdvSvtTuneOption.entries.firstOrNull { it.id == state.svtTune }?.label ?: "${state.svtTune}"
    val vp9TuneLabel = AdvVp9TuneOption.entries.firstOrNull { it.key == state.vp9Tune.key }?.label ?: "Default"
    val aqVp9Label = AdvVp9AqModeOption.entries.firstOrNull { it.id == state.vp9AqMode }?.label ?: "${state.vp9AqMode}"

    val hintH264 = stringResource(R.string.hint_only_h264)
    val hintH265 = stringResource(R.string.hint_only_h265)
    val hintX26x = stringResource(R.string.hint_only_x26x)
    val hintAv1 = stringResource(R.string.hint_only_av1)
    val hintVp9 = stringResource(R.string.hint_only_vp9)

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
        }

        // Card 1 — GOP & Motion
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AeroshiGridDropdownCard(
                icon = Lucide.KeyRound,
                label = stringResource(R.string.adv_gop),
                value = state.gopSize?.toString() ?: autoLabel,
                enabled = baseEnabled,
                onClick = { showGop = true },
                modifier = Modifier.weight(1f),
            )
            AeroshiGridDropdownCard(
                icon = Lucide.Move,
                label = stringResource(R.string.adv_motion_me),
                value = if (state.availableMeOptions.isNotEmpty()) meLabel.substringBefore(" ") else autoLabel,
                enabled = baseEnabled && state.availableMeOptions.isNotEmpty(),
                onClick = { showMe = true },
                modifier = Modifier.weight(1f),
            )
        }

        // Card 2 — Frame & Rate Control (gabungan umum + AV1 + VP9)
        AeroshiGlassCard(enabled = baseEnabled) {
            Column(Modifier.fillMaxWidth().padding(14.dp, 13.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(stringResource(R.string.adv_frame_rc_group), color = AeroshiColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)

                AdvSliderBlock(stringResource(R.string.adv_ref_frames), "${state.refFrames}", state.refFrames, 1..8, 1, baseEnabled, state::onRefFramesChange)
                AdvSliderBlock(stringResource(R.string.adv_bframes), "${state.bframes}", state.bframes, 0..8, 1, baseEnabled, state::onBframesChange)
                AdvSliderBlock(stringResource(R.string.adv_rc_lookahead), "${state.rcLookahead}", state.rcLookahead, 0..120, 5, baseEnabled, state::onRcLookaheadChange)
                AdvSliderBlock(
                    title = if (state.isAv1) stringResource(R.string.adv_lookahead) else "${stringResource(R.string.adv_lookahead)} ($hintAv1)",
                    valueText = "${state.svtLookahead}",
                    value = state.svtLookahead,
                    range = 0..120,
                    step = 1,
                    enabled = av1Enabled,
                    onValueChange = state::onSvtLookaheadChange,
                )
                AdvSliderBlock(
                    title = stringResource(R.string.adv_qcomp),
                    valueText = String.format(Locale.US, "%.2f", state.qcomp),
                    value = (state.qcomp * 100f).toInt(),
                    range = 0..100,
                    step = 5,
                    enabled = baseEnabled,
                    onValueChange = state::onQcompStepChange,
                )
            }
            AeroshiDivider()
            AeroshiSettingRow(
                icon = Lucide.SlidersHorizontal,
                label = if (state.isAv1) stringResource(R.string.adv_svt_tune) else "${stringResource(R.string.adv_svt_tune)} ($hintAv1)",
                value = svtTuneLabel,
                enabled = av1Enabled,
                onClick = { showSvtTune = true },
            )
            AeroshiDivider(14.dp)
            AdvToggleRow(Lucide.GitBranch, stringResource(R.string.adv_mb_cu_tree), stringResource(R.string.adv_mb_cu_tree_sub), state.mbCuTree, baseEnabled, state::onMbCuTreeToggle)
            AeroshiDivider(14.dp)
            AdvToggleRow(Lucide.Link2, stringResource(R.string.adv_open_gop), stringResource(R.string.adv_open_gop_sub), state.openGop, baseEnabled, state::onOpenGopToggle)
            AeroshiDivider(14.dp)
            AdvToggleRow(
                icon = Lucide.Repeat,
                title = if (state.isVp9) stringResource(R.string.adv_auto_alt_ref) else "${stringResource(R.string.adv_auto_alt_ref)} ($hintVp9)",
                subtitle = stringResource(R.string.adv_auto_alt_ref_sub),
                checked = state.autoAltRef,
                enabled = vp9Enabled,
                onToggle = state::onAutoAltRefToggle,
            )
            AeroshiDivider(14.dp)
            AdvToggleRow(
                icon = Lucide.Gauge,
                title = if (state.isVp9) stringResource(R.string.adv_realtime_mode) else "${stringResource(R.string.adv_realtime_mode)} ($hintVp9)",
                subtitle = stringResource(R.string.adv_realtime_mode_sub),
                checked = state.isRealtime,
                enabled = vp9Enabled,
                onToggle = state::onRealtimeToggle,
            )
        }

        // Card 3 — Psycho-Visual, Detail & Tuning (gabungan H.264 / H.265 / AV1 / VP9)
        AeroshiGlassCard(enabled = baseEnabled) {
            AeroshiSettingRow(
                icon = Lucide.Eye,
                label = if (state.isX264 || state.isX265) stringResource(R.string.adv_aq_mode) else "${stringResource(R.string.adv_aq_mode)} ($hintX26x)",
                value = aqLabel,
                enabled = x26xEnabled,
                onClick = { showAqMode = true },
            )
            AeroshiDivider(14.dp)
            AeroshiSettingRow(
                icon = Lucide.SlidersHorizontal,
                label = if (state.isVp9) stringResource(R.string.adv_vp9_tune) else "${stringResource(R.string.adv_vp9_tune)} ($hintVp9)",
                value = vp9TuneLabel,
                enabled = vp9Enabled,
                onClick = { showVp9Tune = true },
            )
            AeroshiDivider(14.dp)
            AeroshiSettingRow(
                icon = Lucide.Eye,
                label = if (state.isVp9) stringResource(R.string.adv_vp9_aq_mode) else "${stringResource(R.string.adv_vp9_aq_mode)} ($hintVp9)",
                value = aqVp9Label,
                enabled = vp9Enabled,
                onClick = { showVp9Aq = true },
            )
            AeroshiDivider(14.dp)
            Column(Modifier.fillMaxWidth().padding(14.dp, 13.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                AdvSliderBlock(
                    title = if (state.isX264 || state.isX265) stringResource(R.string.adv_aq_strength) else "${stringResource(R.string.adv_aq_strength)} ($hintX26x)",
                    valueText = String.format(Locale.US, "%.1f", state.aqStrength),
                    value = (state.aqStrength * 10f).toInt(),
                    range = 0..30,
                    step = 1,
                    enabled = x26xEnabled,
                    onValueChange = state::onAqStrengthStepChange,
                )
                AdvSliderBlock(
                    title = if (state.isX264 || state.isX265) stringResource(R.string.adv_psy_rd) else "${stringResource(R.string.adv_psy_rd)} ($hintX26x)",
                    valueText = String.format(Locale.US, "%.1f", state.psyRd),
                    value = (state.psyRd * 10f).toInt(),
                    range = 0..50,
                    step = 1,
                    enabled = x26xEnabled,
                    onValueChange = state::onPsyRdStepChange,
                )
                AdvSliderBlock(
                    title = if (state.isX264) stringResource(R.string.adv_psy_trellis) else "${stringResource(R.string.adv_psy_trellis)} ($hintH264)",
                    valueText = String.format(Locale.US, "%.1f", state.psyTrellis),
                    value = (state.psyTrellis * 10f).toInt(),
                    range = 0..20,
                    step = 1,
                    enabled = x264Enabled,
                    onValueChange = state::onPsyTrellisStepChange,
                )
                AdvSliderBlock(
                    title = if (state.isAv1) stringResource(R.string.adv_film_grain) else "${stringResource(R.string.adv_film_grain)} ($hintAv1)",
                    valueText = "${state.filmGrain}",
                    value = state.filmGrain,
                    range = 0..50,
                    step = 1,
                    enabled = av1Enabled,
                    onValueChange = state::onFilmGrainChange,
                )
                AdvSliderBlock(
                    title = if (state.isAv1) stringResource(R.string.adv_sharpness) else "${stringResource(R.string.adv_sharpness)} ($hintAv1)",
                    valueText = "${state.svtSharpness}",
                    value = state.svtSharpness,
                    range = -7..7,
                    step = 1,
                    enabled = av1Enabled,
                    onValueChange = state::onSvtSharpnessChange,
                )
            }
            AeroshiDivider()
            AdvToggleRow(
                icon = Lucide.Scissors,
                title = if (state.isX264 || state.isX265) stringResource(R.string.adv_deblock) else "${stringResource(R.string.adv_deblock)} ($hintX26x)",
                subtitle = stringResource(R.string.adv_deblock_sub),
                checked = state.deblockEnabled,
                enabled = x26xEnabled,
                onToggle = state::onDeblockToggle,
            )
            Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AdvSliderBlock(stringResource(R.string.adv_deblock_alpha), "${state.deblockAlpha}", state.deblockAlpha, -6..6, 1, x26xEnabled && state.deblockEnabled, state::onDeblockAlphaChange)
                AdvSliderBlock(stringResource(R.string.adv_deblock_beta), "${state.deblockBeta}", state.deblockBeta, -6..6, 1, x26xEnabled && state.deblockEnabled, state::onDeblockBetaChange)
            }
            AeroshiDivider()
            AeroshiSettingRow(
                icon = Lucide.SlidersHorizontal,
                label = if (state.isX265) stringResource(R.string.adv_rdoq_preset) else "${stringResource(R.string.adv_rdoq_preset)} ($hintH265)",
                value = state.rdoqPreset.label,
                enabled = x265Enabled,
                onClick = { showRdoq = true },
            )
            Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 13.dp)) {
                AdvSliderBlock(
                    title = if (state.isX265) stringResource(R.string.adv_psy_rdoq) else "${stringResource(R.string.adv_psy_rdoq)} ($hintH265)",
                    valueText = String.format(Locale.US, "%.1f", state.psyRdoq),
                    value = (state.psyRdoq * 10f).toInt(),
                    range = 0..50,
                    step = 1,
                    enabled = x265Enabled && state.rdoqPreset.level > 0,
                    onValueChange = state::onPsyRdoqStepChange,
                )
            }
            AeroshiDivider()
            AdvToggleRow(
                icon = Lucide.Layers,
                title = if (state.isX265) stringResource(R.string.adv_sao) else "${stringResource(R.string.adv_sao)} ($hintH265)",
                subtitle = stringResource(R.string.adv_sao_sub),
                checked = state.sao,
                enabled = x265Enabled,
                onToggle = state::onSaoToggle,
            )
            AeroshiDivider(14.dp)
            AdvToggleRow(
                icon = Lucide.Blend,
                title = if (state.isX265) stringResource(R.string.adv_strong_intra_smoothing) else "${stringResource(R.string.adv_strong_intra_smoothing)} ($hintH265)",
                subtitle = stringResource(R.string.adv_strong_intra_smoothing_sub),
                checked = state.strongIntraSmoothing,
                enabled = x265Enabled,
                onToggle = state::onStrongIntraSmoothingToggle,
            )
            AeroshiDivider(14.dp)
            AdvToggleRow(
                icon = Lucide.Eraser,
                title = if (state.isAv1) stringResource(R.string.adv_film_grain_denoise) else "${stringResource(R.string.adv_film_grain_denoise)} ($hintAv1)",
                subtitle = stringResource(R.string.adv_film_grain_denoise_sub),
                checked = state.filmGrainDenoise,
                enabled = av1Enabled,
                onToggle = state::onFilmGrainDenoiseToggle,
            )
            AeroshiDivider(14.dp)
            AdvToggleRow(
                icon = Lucide.Grid2x2,
                title = if (state.isAv1) stringResource(R.string.adv_enable_qm) else "${stringResource(R.string.adv_enable_qm)} ($hintAv1)",
                subtitle = stringResource(R.string.adv_enable_qm_sub),
                checked = state.enableQm,
                enabled = av1Enabled,
                onToggle = state::onEnableQmToggle,
            )
            Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AdvSliderBlock(stringResource(R.string.adv_qm_min), "${state.qmMin}", state.qmMin, 0..15, 1, av1Enabled && state.enableQm, state::onQmMinChange)
                AdvSliderBlock(stringResource(R.string.adv_qm_max), "${state.qmMax}", state.qmMax, 0..15, 1, av1Enabled && state.enableQm, state::onQmMaxChange)
            }
            AeroshiDivider(14.dp)
            AdvToggleRow(
                icon = Lucide.Contrast,
                title = if (state.isAv1) stringResource(R.string.adv_enable_var_boost) else "${stringResource(R.string.adv_enable_var_boost)} ($hintAv1)",
                subtitle = stringResource(R.string.adv_enable_var_boost_sub),
                checked = state.enableVarianceBoost,
                enabled = av1Enabled,
                onToggle = state::onEnableVarianceBoostToggle,
            )
            Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 13.dp)) {
                AdvSliderBlock(stringResource(R.string.adv_var_boost_strength), "${state.varianceBoostStrength}", state.varianceBoostStrength, 1..4, 1, av1Enabled && state.enableVarianceBoost, state::onVarianceBoostStrengthChange)
            }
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
) = Column(
    Modifier.fillMaxWidth().graphicsLayer { alpha = if (enabled) 1f else 0.42f },
    verticalArrangement = Arrangement.spacedBy(2.dp),
) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        Text(title, color = AeroshiColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
        Text(valueText, color = AeroshiColors.TextActiveTab, style = androidx.compose.material3.LocalTextStyle.current.copy(fontSize = 11.5.sp, fontWeight = FontWeight.SemiBold).tabular())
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
    Modifier.fillMaxWidth().graphicsLayer { alpha = if (enabled) 1f else 0.42f }.padding(14.dp, 11.dp),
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
