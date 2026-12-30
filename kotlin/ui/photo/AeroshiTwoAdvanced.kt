package com.scott.aeroshi.ui

import androidx.compose.animation.*
import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.composables.icons.lucide.*
import com.scott.aeroshi.R
import com.scott.aeroshi.logics.*
import java.util.Locale

@Composable
fun AeroshiTwoAdvancedSection(
    state: TwoAdvancedState,
    horizontalPad: Dp,
    modifier: Modifier = Modifier,
) {
    val enabled = state.controlsEnabled
    var showScaleAlgo by remember { mutableStateOf(false) }
    var showBitDepth by remember { mutableStateOf(false) }
    var showChroma by remember { mutableStateOf(false) }
    var showAvifTune by remember { mutableStateOf(false) }
    var showAvifContent by remember { mutableStateOf(false) }
    var showJpgMbd by remember { mutableStateOf(false) }
    var showPngDither by remember { mutableStateOf(false) }
    var showPngPredictor by remember { mutableStateOf(false) }

    Column(
        modifier.fillMaxWidth().padding(horizontal = horizontalPad),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Common
        AeroshiGlassCard(enabled = enabled) {
            AeroshiSettingRow(
                Lucide.Maximize2,
                stringResource(R.string.adv_photo_scale_algo),
                state.scaleAlgo.replaceFirstChar { it.uppercase(Locale.ROOT) },
                enabled,
                { showScaleAlgo = true },
            )
            if (state.isAvif || state.isHeic) {
                AeroshiDivider(14.dp)
                AeroshiSettingRow(
                    Lucide.Layers,
                    stringResource(R.string.adv_photo_bit_depth),
                    "${state.bitDepth}-bit",
                    enabled,
                    { showBitDepth = true },
                )
            }
            if (state.isAvif || state.isHeic || state.isJpg) {
                AeroshiDivider(14.dp)
                AeroshiSettingRow(
                    Lucide.Palette,
                    stringResource(R.string.adv_photo_chroma),
                    state.chroma,
                    enabled,
                    { showChroma = true },
                )
            }
            AeroshiDivider(14.dp)
            TwoAdvToggleRow(
                Lucide.Eraser,
                stringResource(R.string.adv_photo_strip_meta),
                stringResource(R.string.adv_photo_strip_meta_sub),
                checked = if (state.isHeic) true else state.stripMetadata,
                enabled = enabled && !state.isHeic,
                onToggle = state::onStripMetadataToggle,
            )
        }

        // Codec-Specific
        AnimatedVisibility(
            state.isAvif || state.isHeic || state.isJpg || state.isPng,
            enter = expandVertically() + fadeIn(),
            exit = shrinkVertically() + fadeOut(),
        ) {
            AeroshiGlassCard(enabled = enabled) {
                when {
                    state.isAvif -> {
                        AeroshiSettingRow(Lucide.SlidersHorizontal, stringResource(R.string.adv_photo_tune), state.avifTune.uppercase(Locale.ROOT), enabled, { showAvifTune = true })
                        AeroshiDivider(14.dp)
                        AeroshiSettingRow(Lucide.Image, stringResource(R.string.adv_photo_tune_content), state.avifTuneContent.replaceFirstChar { it.uppercase(Locale.ROOT) }, enabled, { showAvifContent = true })
                        AeroshiDivider(14.dp)
                        Column(Modifier.fillMaxWidth().padding(14.dp, 13.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            TwoAdvSliderBlock(stringResource(R.string.adv_photo_sharpness), "${state.avifSharpness}", state.avifSharpness, 0..7, 1, enabled, state::onAvifSharpnessChange)
                            if (state.avifEnableQm) {
                                TwoAdvSliderBlock(stringResource(R.string.adv_photo_qm_min), "${state.avifQmMin}", state.avifQmMin, 0..15, 1, enabled, state::onAvifQmMinChange)
                                TwoAdvSliderBlock(stringResource(R.string.adv_photo_qm_max), "${state.avifQmMax}", state.avifQmMax, 0..15, 1, enabled, state::onAvifQmMaxChange)
                            }
                            TwoAdvSliderBlock(stringResource(R.string.adv_photo_aq_mode), "${state.avifAqMode}", state.avifAqMode, 0..3, 1, enabled, state::onAvifAqModeChange)
                            TwoAdvSliderBlock(stringResource(R.string.adv_photo_delta_q), "${state.avifDeltaQMode}", state.avifDeltaQMode, 0..4, 1, enabled, state::onAvifDeltaQModeChange)
                        }
                        AeroshiDivider()
                        TwoAdvToggleRow(Lucide.Grid2x2, stringResource(R.string.adv_photo_qm), stringResource(R.string.adv_photo_qm_sub), state.avifEnableQm, enabled, state::onAvifEnableQmToggle)
                        AeroshiDivider(14.dp)
                        TwoAdvToggleRow(Lucide.Sparkles, stringResource(R.string.adv_photo_cdef), stringResource(R.string.adv_photo_cdef_sub), state.avifCdef, enabled, state::onAvifCdefToggle)
                        AeroshiDivider(14.dp)
                        TwoAdvToggleRow(Lucide.Blend, stringResource(R.string.adv_photo_restoration), stringResource(R.string.adv_photo_restoration_sub), state.avifRestoration, enabled, state::onAvifRestorationToggle)
                        AeroshiDivider(14.dp)
                        TwoAdvToggleRow(Lucide.Palette, stringResource(R.string.adv_photo_palette), stringResource(R.string.adv_photo_palette_sub), state.avifPalette, enabled, state::onAvifPaletteToggle)
                        AeroshiDivider(14.dp)
                        TwoAdvToggleRow(Lucide.Monitor, stringResource(R.string.adv_photo_intrabc), stringResource(R.string.adv_photo_intrabc_sub), state.avifIntraBc, enabled, state::onAvifIntraBcToggle)
                    }
                    state.isHeic -> {
                        Column(Modifier.fillMaxWidth().padding(14.dp, 13.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            TwoAdvSliderBlock(stringResource(R.string.adv_photo_aq_mode), "${state.heicAqMode}", state.heicAqMode, 0..4, 1, enabled, state::onHeicAqModeChange)
                            TwoAdvSliderBlock(stringResource(R.string.adv_aq_strength), String.format(Locale.US, "%.1f", state.heicAqStrength), (state.heicAqStrength * 10f).toInt(), 0..30, 1, enabled, state::onHeicAqStrengthStepChange)
                            TwoAdvSliderBlock(stringResource(R.string.adv_psy_rd), String.format(Locale.US, "%.1f", state.heicPsyRd), (state.heicPsyRd * 10f).toInt(), 0..50, 1, enabled, state::onHeicPsyRdStepChange)
                            TwoAdvSliderBlock(stringResource(R.string.adv_photo_rdoq_level), "${state.heicRdoqLevel}", state.heicRdoqLevel, 0..2, 1, enabled, state::onHeicRdoqLevelChange)
                            if (state.heicRdoqLevel > 0) {
                                TwoAdvSliderBlock(stringResource(R.string.adv_psy_rdoq), String.format(Locale.US, "%.1f", state.heicPsyRdoq), (state.heicPsyRdoq * 10f).toInt(), 0..50, 1, enabled, state::onHeicPsyRdoqStepChange)
                            }
                            TwoAdvSliderBlock(stringResource(R.string.adv_deblock_alpha), "${state.heicDeblockAlpha}", state.heicDeblockAlpha, -6..6, 1, enabled, state::onHeicDeblockAlphaChange)
                            TwoAdvSliderBlock(stringResource(R.string.adv_deblock_beta), "${state.heicDeblockBeta}", state.heicDeblockBeta, -6..6, 1, enabled, state::onHeicDeblockBetaChange)
                            TwoAdvSliderBlock(stringResource(R.string.adv_photo_tu_intra_depth), "${state.heicTuIntraDepth}", state.heicTuIntraDepth, 1..4, 1, enabled, state::onHeicTuIntraDepthChange)
                        }
                        AeroshiDivider()
                        TwoAdvToggleRow(Lucide.Layers, stringResource(R.string.adv_sao), stringResource(R.string.adv_sao_sub), state.heicSao, enabled, state::onHeicSaoToggle)
                        AeroshiDivider(14.dp)
                        TwoAdvToggleRow(Lucide.Blend, stringResource(R.string.adv_strong_intra_smoothing), stringResource(R.string.adv_strong_intra_smoothing_sub), state.heicStrongIntraSmoothing, enabled, state::onHeicStrongIntraToggle)
                        AeroshiDivider(14.dp)
                        TwoAdvToggleRow(Lucide.Grid2x2, stringResource(R.string.adv_photo_rect), stringResource(R.string.adv_photo_rect_sub), state.heicRect, enabled, state::onHeicRectToggle)
                        AeroshiDivider(14.dp)
                        TwoAdvToggleRow(Lucide.Move, stringResource(R.string.adv_photo_amp), stringResource(R.string.adv_photo_amp_sub), state.heicAmp, enabled, state::onHeicAmpToggle)
                        AeroshiDivider(14.dp)
                        TwoAdvToggleRow(Lucide.Zap, stringResource(R.string.adv_photo_fast_intra), stringResource(R.string.adv_photo_fast_intra_sub), state.heicFastIntra, enabled, state::onHeicFastIntraToggle)
                        AeroshiDivider(14.dp)
                        TwoAdvToggleRow(Lucide.Scissors, stringResource(R.string.adv_photo_tskip), stringResource(R.string.adv_photo_tskip_sub), state.heicTskip, enabled, state::onHeicTskipToggle)
                        AeroshiDivider(14.dp)
                        TwoAdvToggleRow(Lucide.Gauge, stringResource(R.string.adv_photo_tskip_fast), stringResource(R.string.adv_photo_tskip_fast_sub), state.heicTskipFast, enabled, state::onHeicTskipFastToggle)
                    }
                    state.isJpg -> {
                        Column(Modifier.fillMaxWidth().padding(14.dp, 13.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                            TwoAdvSliderBlock(stringResource(R.string.adv_photo_qmin), "${state.jpgQmin}", state.jpgQmin, 1..31, 1, enabled, state::onJpgQminChange)
                            TwoAdvSliderBlock(stringResource(R.string.adv_photo_qmax), "${state.jpgQmax}", state.jpgQmax, 1..31, 1, enabled, state::onJpgQmaxChange)
                        }
                        AeroshiDivider()
                        TwoAdvToggleRow(Lucide.Archive, stringResource(R.string.adv_photo_huffman_opt), stringResource(R.string.adv_photo_huffman_opt_sub), state.jpgHuffmanOpt, enabled, state::onJpgHuffmanOptToggle)
                        AeroshiDivider(14.dp)
                        AeroshiSettingRow(Lucide.SlidersHorizontal, stringResource(R.string.adv_photo_mbd), state.jpgMbd.uppercase(Locale.ROOT), enabled, { showJpgMbd = true })
                    }
                    state.isPng -> {
                        TwoAdvToggleRow(Lucide.Palette, stringResource(R.string.adv_photo_use_palette), stringResource(R.string.adv_photo_use_palette_sub), state.pngUsePalette, enabled, state::onPngUsePaletteToggle)
                        AnimatedVisibility(state.pngUsePalette) {
                            Column {
                                AeroshiDivider(14.dp)
                                TwoAdvToggleRow(Lucide.ShieldCheck, stringResource(R.string.adv_photo_reserve_transparent), stringResource(R.string.adv_photo_reserve_transparent_sub), state.pngReserveTransparent, enabled, state::onPngReserveTransparentToggle)
                                AeroshiDivider(14.dp)
                                Column(Modifier.fillMaxWidth().padding(14.dp, 13.dp)) {
                                    TwoAdvSliderBlock(stringResource(R.string.adv_photo_max_colors), "${state.pngMaxColors}", state.pngMaxColors, 2..256, 2, enabled, state::onPngMaxColorsChange)
                                }
                                AeroshiDivider(14.dp)
                                AeroshiSettingRow(Lucide.Blend, stringResource(R.string.adv_photo_dither), state.pngDither, enabled, { showPngDither = true })
                            }
                        }
                        AeroshiDivider(14.dp)
                        AeroshiSettingRow(Lucide.SlidersHorizontal, stringResource(R.string.adv_photo_predictor), state.pngPredictor.replaceFirstChar { it.uppercase(Locale.ROOT) }, enabled, { showPngPredictor = true })
                        AeroshiDivider(14.dp)
                        Column(Modifier.fillMaxWidth().padding(14.dp, 13.dp)) {
                            TwoAdvSliderBlock(stringResource(R.string.adv_photo_dpi), "${state.pngDpi}", state.pngDpi, 0..2400, 10, enabled, state::onPngDpiChange)
                        }
                    }
                }
            }
        }
    }

    if (showScaleAlgo) AeroshiOptionPopup(stringResource(R.string.adv_photo_scale_algo), options = TwoAdvancedState.SCALE_ALGOS.map { SheetOption(it, it.replaceFirstChar { c -> c.uppercase(Locale.ROOT) }) }, selected = state.scaleAlgo, onSelect = state::onSelectScaleAlgo, onDismiss = { showScaleAlgo = false })
    if (showBitDepth) AeroshiOptionPopup(stringResource(R.string.adv_photo_bit_depth), options = TwoAdvancedState.BIT_DEPTHS.map { SheetOption(it, "$it-bit") }, selected = state.bitDepth, onSelect = state::onSelectBitDepth, onDismiss = { showBitDepth = false })
    if (showChroma) AeroshiOptionPopup(stringResource(R.string.adv_photo_chroma), options = TwoAdvancedState.CHROMAS.map { SheetOption(it, it) }, selected = state.chroma, onSelect = state::onSelectChroma, onDismiss = { showChroma = false })
    if (showAvifTune) AeroshiOptionPopup(stringResource(R.string.adv_photo_tune), options = TwoAdvancedState.AVIF_TUNES.map { SheetOption(it, it.uppercase(Locale.ROOT)) }, selected = state.avifTune, onSelect = state::onAvifTuneChange, onDismiss = { showAvifTune = false })
    if (showAvifContent) AeroshiOptionPopup(stringResource(R.string.adv_photo_tune_content), options = TwoAdvancedState.AVIF_TUNE_CONTENTS.map { SheetOption(it, it.replaceFirstChar { c -> c.uppercase(Locale.ROOT) }) }, selected = state.avifTuneContent, onSelect = state::onAvifTuneContentChange, onDismiss = { showAvifContent = false })
    if (showJpgMbd) AeroshiOptionPopup(stringResource(R.string.adv_photo_mbd), options = TwoAdvancedState.JPG_MBDS.map { SheetOption(it, it.uppercase(Locale.ROOT)) }, selected = state.jpgMbd, onSelect = state::onJpgMbdChange, onDismiss = { showJpgMbd = false })
    if (showPngDither) AeroshiOptionPopup(stringResource(R.string.adv_photo_dither), options = TwoAdvancedState.PNG_DITHERS.map { SheetOption(it, it) }, selected = state.pngDither, onSelect = state::onPngDitherChange, onDismiss = { showPngDither = false })
    if (showPngPredictor) AeroshiOptionPopup(stringResource(R.string.adv_photo_predictor), options = TwoAdvancedState.PNG_PREDICTORS.map { SheetOption(it, it.replaceFirstChar { c -> c.uppercase(Locale.ROOT) }) }, selected = state.pngPredictor, onSelect = state::onPngPredictorChange, onDismiss = { showPngPredictor = false })
}

@Composable
private fun TwoAdvSliderBlock(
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
private fun TwoAdvToggleRow(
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
