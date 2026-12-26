package com.scott.aeroshi.ui

import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import androidx.compose.ui.draw.*
import androidx.compose.ui.window.*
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
                        if (state.activeCodec.isCopy) "Stream copy active — advanced tuning disabled."
                        else "Hardware codec active — switch to CPU codec (x264/x265/SVT-AV1/VP9) to tune advanced parameters.",
                        color = AeroshiColors.TextMuted, fontSize = 11.5.sp, lineHeight = 15.sp,
                    )
                }
            }
            return@Column
        }

        // Card 1 — Row 2 kolom (GOP & Motion)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AeroshiGridDropdownCard(
                icon = Lucide.KeyRound,
                label = "GOP",
                value = state.gopSize?.toString() ?: "Auto",
                enabled = enabled,
                onClick = { showGop = true },
                modifier = Modifier.weight(1f),
            )
            AeroshiGridDropdownCard(
                icon = Lucide.Move,
                label = "Motion (me)",
                value = if (state.availableMeOptions.isNotEmpty()) meLabel.substringBefore(" ") else "Auto",
                enabled = enabled && state.availableMeOptions.isNotEmpty(),
                onClick = { showMe = true },
                modifier = Modifier.weight(1f),
            )
        }

        // Card 2 — Grup Frame & Rate Control
        AeroshiGlassCard(enabled = enabled) {
            Column(Modifier.fillMaxWidth().padding(14.dp, 13.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("Frame & Rate Control", color = AeroshiColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)

                AdvSliderBlock(
                    title = "Ref Frames",
                    valueText = "${state.refFrames}",
                    value = state.refFrames,
                    range = 1..8,
                    step = 1,
                    enabled = enabled,
                    onValueChange = state::onRefFramesChange,
                )
                AdvSliderBlock(
                    title = "B-Frames",
                    valueText = "${state.bframes}",
                    value = state.bframes,
                    range = 0..8,
                    step = 1,
                    enabled = enabled,
                    onValueChange = state::onBframesChange,
                )
                AdvSliderBlock(
                    title = "RC Lookahead",
                    valueText = "${state.rcLookahead}",
                    value = state.rcLookahead,
                    range = 0..120,
                    step = 5,
                    enabled = enabled,
                    onValueChange = state::onRcLookaheadChange,
                )
                AdvSliderBlock(
                    title = "QComp",
                    valueText = String.format(Locale.US, "%.2f", state.qcomp),
                    value = (state.qcomp * 100f).toInt(),
                    range = 0..100,
                    step = 5,
                    enabled = enabled,
                    onValueChange = state::onQcompStepChange,
                )
            }
            AeroshiDivider()
            AdvToggleRow("MB / CU Tree", "Adaptive quantization across frame trees", state.mbCuTree, enabled, state::onMbCuTreeToggle)
            AeroshiDivider(14.dp)
            AdvToggleRow("Open GOP", "Allow B-frames to reference across GOP boundaries", state.openGop, enabled, state::onOpenGopToggle)
        }

        // Card 3 — Grup Psycho-Visual & Deblock
        AnimatedVisibility(state.isX264 || state.isX265, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            AeroshiGlassCard(enabled = enabled) {
                AeroshiSettingRow(Lucide.Eye, "AQ Mode", aqLabel, enabled, { showAqMode = true })
                AeroshiDivider(14.dp)
                Column(Modifier.fillMaxWidth().padding(14.dp, 13.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                    AdvSliderBlock(
                        title = "AQ Strength",
                        valueText = String.format(Locale.US, "%.1f", state.aqStrength),
                        value = (state.aqStrength * 10f).toInt(),
                        range = 0..30,
                        step = 1,
                        enabled = enabled,
                        onValueChange = state::onAqStrengthStepChange,
                    )
                    AdvSliderBlock(
                        title = "Psy-RD",
                        valueText = String.format(Locale.US, "%.1f", state.psyRd),
                        value = (state.psyRd * 10f).toInt(),
                        range = 0..50,
                        step = 1,
                        enabled = enabled,
                        onValueChange = state::onPsyRdStepChange,
                    )
                    if (state.isX264) {
                        AdvSliderBlock(
                            title = "Psy-Trellis",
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
                AdvToggleRow("Deblock Filter", "Control in-loop deblocking strength", state.deblockEnabled, enabled, state::onDeblockToggle)
                AnimatedVisibility(state.deblockEnabled) {
                    Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        AdvSliderBlock("Deblock Alpha", "${state.deblockAlpha}", state.deblockAlpha, -6..6, 1, enabled, state::onDeblockAlphaChange)
                        AdvSliderBlock("Deblock Beta", "${state.deblockBeta}", state.deblockBeta, -6..6, 1, enabled, state::onDeblockBetaChange)
                    }
                }
                if (state.isX265) {
                    AeroshiDivider()
                    AeroshiSettingRow(Lucide.Sparkles, "RDOQ Preset", state.rdoqPreset.label, enabled, { showRdoq = true })
                    if (state.rdoqPreset.level > 0) {
                        Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 13.dp)) {
                            AdvSliderBlock(
                                title = "Psy-RDOQ",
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

        // Card 4 — Grup Codec-Specific (adaptif sesuai codec aktif)
        AnimatedVisibility(state.isX265 || state.isAv1 || state.isVp9, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            AeroshiGlassCard(enabled = enabled) {
                when {
                    state.isX265 -> {
                        AdvToggleRow("SAO (Sample Adaptive Offset)", "Disable for sharper edges and less blur", state.sao, enabled, state::onSaoToggle)
                        AeroshiDivider(14.dp)
                        AdvToggleRow("Strong Intra Smoothing", "Disable to preserve fine gradients & lines", state.strongIntraSmoothing, enabled, state::onStrongIntraSmoothingToggle)
                    }
                    state.isAv1 -> {
                        val tuneLabel = AdvSvtTuneOption.entries.firstOrNull { it.id == state.svtTune }?.label ?: "${state.svtTune}"
                        AeroshiSettingRow(Lucide.SlidersHorizontal, "SVT-AV1 Tune", tuneLabel, enabled, { showSvtTune = true })
                        AeroshiDivider(14.dp)
                        Column(Modifier.fillMaxWidth().padding(14.dp, 13.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            AdvSliderBlock("Lookahead", "${state.svtLookahead}", state.svtLookahead, 0..120, 1, enabled, state::onSvtLookaheadChange)
                            AdvSliderBlock("Film Grain", "${state.filmGrain}", state.filmGrain, 0..50, 1, enabled, state::onFilmGrainChange)
                            AdvSliderBlock("Sharpness", "${state.svtSharpness}", state.svtSharpness, -7..7, 1, enabled, state::onSvtSharpnessChange)
                            if (state.enableQm) {
                                AdvSliderBlock("QM Min", "${state.qmMin}", state.qmMin, 0..15, 1, enabled, state::onQmMinChange)
                                AdvSliderBlock("QM Max", "${state.qmMax}", state.qmMax, 0..15, 1, enabled, state::onQmMaxChange)
                            }
                            if (state.enableVarianceBoost) {
                                AdvSliderBlock("Variance Boost Strength", "${state.varianceBoostStrength}", state.varianceBoostStrength, 1..4, 1, enabled, state::onVarianceBoostStrengthChange)
                            }
                        }
                        AeroshiDivider()
                        AdvToggleRow("Enable QM", "Quantization matrices for cleaner flat areas", state.enableQm, enabled, state::onEnableQmToggle)
                        AeroshiDivider(14.dp)
                        AdvToggleRow("Film Grain Denoise", "Remove source grain before synthesis", state.filmGrainDenoise, enabled, state::onFilmGrainDenoiseToggle)
                        AeroshiDivider(14.dp)
                        AdvToggleRow("Enable Variance Boost", "Preserve detail in dark/low-contrast scenes", state.enableVarianceBoost, enabled, state::onEnableVarianceBoostToggle)
                    }
                    state.isVp9 -> {
                        val tuneLabel = AdvVp9TuneOption.entries.firstOrNull { it.key == state.vp9Tune.key }?.label ?: "Default"
                        val aqVp9Label = AdvVp9AqModeOption.entries.firstOrNull { it.id == state.vp9AqMode }?.label ?: "${state.vp9AqMode}"
                        AeroshiSettingRow(Lucide.SlidersHorizontal, "VP9 Tune", tuneLabel, enabled, { showVp9Tune = true })
                        AeroshiDivider(14.dp)
                        AeroshiSettingRow(Lucide.Eye, "VP9 AQ Mode", aqVp9Label, enabled, { showVp9Aq = true })
                        AeroshiDivider(14.dp)
                        AdvToggleRow("Auto Alt-Ref", "Use alternate reference frames for efficiency", state.autoAltRef, enabled, state::onAutoAltRefToggle)
                        AeroshiDivider(14.dp)
                        AdvToggleRow("Realtime Mode", "Zero lag-in-frames for low-latency encoding", state.isRealtime, enabled, state::onRealtimeToggle)
                    }
                }
            }
        }

        // Card 5 — Custom Params (paling bawah)
        AeroshiGlassCard(enabled = enabled) {
            AeroshiSettingRow(
                icon = Lucide.Terminal,
                label = "Custom Params",
                value = state.customParams.trim().ifBlank { "None" },
                enabled = enabled,
                onClick = { showCustomDialog = true },
            )
        }
    }

    // Bottom sheets / option popups
    if (showGop) AeroshiOptionPopup(
        title = "GOP Size",
        subtitle = "KeyintMin is calculated automatically behind the scenes",
        options = state.gopChipOptions.map { SheetOption(it, it?.toString() ?: "Auto") },
        selected = state.gopSize,
        onSelect = state::onSelectGop,
        onDismiss = { showGop = false },
    )
    if (showMe) AeroshiOptionPopup(
        title = "Motion Estimation (me)",
        options = state.availableMeOptions.map { SheetOption(it, it.label) },
        selected = state.availableMeOptions.firstOrNull { it.key == state.me.key } ?: AdvMeOption.HEX,
        onSelect = state::onSelectMe,
        onDismiss = { showMe = false },
    )
    if (showAqMode) AeroshiOptionPopup(
        title = "AQ Mode",
        options = state.availableAqModes.map { SheetOption(it.id, it.label) },
        selected = state.aqMode,
        onSelect = state::onSelectAqMode,
        onDismiss = { showAqMode = false },
    )
    if (showRdoq) AeroshiOptionPopup(
        title = "RDOQ Preset",
        options = AdvRdoqPreset.entries.map { SheetOption(it, it.label) },
        selected = state.rdoqPreset,
        onSelect = state::onSelectRdoqPreset,
        onDismiss = { showRdoq = false },
    )
    if (showSvtTune) AeroshiOptionPopup(
        title = "SVT-AV1 Tune",
        options = AdvSvtTuneOption.entries.map { SheetOption(it.id, it.label) },
        selected = state.svtTune,
        onSelect = state::onSelectSvtTune,
        onDismiss = { showSvtTune = false },
    )
    if (showVp9Tune) AeroshiOptionPopup(
        title = "VP9 Tune",
        options = AdvVp9TuneOption.entries.map { SheetOption(it.key, it.label) },
        selected = state.vp9Tune.key,
        onSelect = { key -> state.onSelectVp9Tune(Vp9Tune.entries.firstOrNull { it.key == key } ?: Vp9Tune.DEFAULT) },
        onDismiss = { showVp9Tune = false },
    )
    if (showVp9Aq) AeroshiOptionPopup(
        title = "VP9 AQ Mode",
        options = AdvVp9AqModeOption.entries.map { SheetOption(it.id, it.label) },
        selected = state.vp9AqMode,
        onSelect = state::onSelectVp9AqMode,
        onDismiss = { showVp9Aq = false },
    )
    if (showCustomDialog) {
        var draft by remember(state.customParams) { mutableStateOf(state.customParams) }
        androidx.compose.ui.window.Dialog(onDismissRequest = { showCustomDialog = false }) {
            val shape = RoundedCornerShape(18.dp)
            Column(
                Modifier.fillMaxWidth().clip(shape)
                    .background(AeroshiColors.DialogBg)
                    .border(1.dp, AeroshiColors.SlateBorderStrong, shape)
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Custom Params", color = AeroshiColors.TextActiveTab, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                OutlinedTextField(
                    value = draft,
                    onValueChange = { draft = it },
                    placeholder = { Text("e.g. deblock=-1,-1:aq-mode=3", color = AeroshiColors.TextMuted, fontSize = 12.sp) },
                    singleLine = false,
                    minLines = 3,
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    AeroshiGlassButton("Cancel", Lucide.X, { showCustomDialog = false }, Modifier.weight(1f), height = 38.dp)
                    AeroshiGlassButton("Apply", Lucide.Check, { state.onCustomParamsChange(draft); showCustomDialog = false }, Modifier.weight(1f), height = 38.dp)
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
    title: String,
    subtitle: String,
    checked: Boolean,
    enabled: Boolean,
    onToggle: (Boolean) -> Unit,
) = Row(
    Modifier.fillMaxWidth().padding(14.dp, 11.dp),
    horizontalArrangement = Arrangement.SpaceBetween,
    verticalAlignment = Alignment.CenterVertically,
) {
    Column(Modifier.weight(1f).padding(end = 10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(title, color = AeroshiColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
        Text(subtitle, color = AeroshiColors.TextMuted, fontSize = 10.5.sp, lineHeight = 13.5.sp)
    }
    AeroshiGlassToggle(checked, onToggle, enabled = enabled)
}
