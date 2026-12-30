package com.scott.aeroshi.ui

import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.*
import com.composables.icons.lucide.*
import com.scott.aeroshi.R
import com.scott.aeroshi.logics.*
import com.scott.aeroshi.presets.ImageCodec

private val BG_COLOR_PRESETS = listOf("#FFFFFF", "#000000", "#808080", "#1E293B", "#F8FAFC")

@Composable
fun AeroshiTwoGeneralSection(
    state: TwoGeneralState,
    horizontalPad: Dp,
    modifier: Modifier = Modifier,
) {
    var showCodec by remember { mutableStateOf(false) }
    var showRes by remember { mutableStateOf(false) }
    val enabled = state.controlsEnabled
    val placeholder = !state.hasPhoto && !state.twoTopState.presetsEnabled && !state.hasImportedSnapshot

    Column(
        modifier.fillMaxWidth().padding(horizontal = horizontalPad),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        AnimatedVisibility(!state.hasPhoto) {
            Text(
                stringResource(R.string.general_pick_photo_hint),
                color = AeroshiColors.TextMuted,
                fontSize = 11.5.sp,
                modifier = Modifier.padding(horizontal = 2.dp),
            )
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            AeroshiGridDropdownCard(
                icon = Lucide.Image,
                label = stringResource(R.string.general_photo_codec),
                value = if (placeholder) stringResource(R.string.general_choose_codec) else state.imageCodec.name,
                enabled = enabled,
                onClick = { showCodec = true },
                modifier = Modifier.weight(1f),
                isPlaceholder = placeholder,
            )
            AeroshiGridDropdownCard(
                icon = Lucide.Maximize2,
                label = stringResource(R.string.general_resolution),
                value = state.shortSide?.let { "${it}p" } ?: stringResource(R.string.general_original),
                enabled = enabled,
                onClick = { showRes = true },
                modifier = Modifier.weight(1f),
            )
        }

        AeroshiGlassCard(enabled = enabled) {
            Column(Modifier.fillMaxWidth().padding(14.dp, 13.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                val isPng = state.imageCodec == ImageCodec.PNG
                val label = stringResource(if (isPng) R.string.general_photo_compression_level else R.string.general_photo_quality)
                val valueText = if (isPng) "Lv ${state.effort}" else "${state.quality}"
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                    Text(label, color = AeroshiColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                    Text(
                        valueText,
                        color = AeroshiColors.TextActiveTab,
                        style = androidx.compose.material3.LocalTextStyle.current.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold).tabular(),
                    )
                }
                if (isPng) {
                    AeroshiGlassSlider(
                        value = state.effort,
                        valueRange = state.effortRange,
                        step = 1,
                        enabled = enabled,
                        onValueChange = state::onEffortChange,
                        minusContentDescription = stringResource(R.string.cd_slider_decrease),
                        plusContentDescription = stringResource(R.string.cd_slider_increase),
                    )
                } else {
                    AeroshiGlassSlider(
                        value = state.quality,
                        valueRange = 0..100,
                        step = 1,
                        enabled = enabled && !state.lossless,
                        onValueChange = state::onQualityChange,
                        minusContentDescription = stringResource(R.string.cd_slider_decrease),
                        plusContentDescription = stringResource(R.string.cd_slider_increase),
                    )
                }
            }

            if (state.showEffort && state.imageCodec != ImageCodec.PNG) {
                AeroshiDivider()
                Column(Modifier.fillMaxWidth().padding(14.dp, 13.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(stringResource(R.string.general_photo_effort), color = AeroshiColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.SemiBold)
                        Text(
                            "${state.effort}",
                            color = AeroshiColors.TextActiveTab,
                            style = androidx.compose.material3.LocalTextStyle.current.copy(fontSize = 12.sp, fontWeight = FontWeight.SemiBold).tabular(),
                        )
                    }
                    AeroshiGlassSlider(
                        value = state.effort,
                        valueRange = state.effortRange,
                        step = 1,
                        enabled = enabled,
                        onValueChange = state::onEffortChange,
                        minusContentDescription = stringResource(R.string.cd_slider_decrease),
                        plusContentDescription = stringResource(R.string.cd_slider_increase),
                    )
                }
            }

            if (state.supportsLossless) {
                AeroshiDivider()
                Row(
                    Modifier.fillMaxWidth().padding(14.dp, 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(stringResource(R.string.general_photo_lossless), color = AeroshiColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                        Text(stringResource(R.string.general_photo_lossless_sub), color = AeroshiColors.TextMuted, fontSize = 10.5.sp)
                    }
                    AeroshiGlassToggle(state.lossless, state::onLosslessToggle, enabled = enabled)
                }
            }
        }

        AnimatedVisibility(state.showAlphaSection, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            AeroshiGlassCard(enabled = enabled) {
                if (state.imageCodec != ImageCodec.JPG) {
                    Row(
                        Modifier.fillMaxWidth().padding(14.dp, 12.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                            Text(stringResource(R.string.general_photo_keep_alpha), color = AeroshiColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                            Text(stringResource(R.string.general_photo_keep_alpha_sub), color = AeroshiColors.TextMuted, fontSize = 10.5.sp)
                        }
                        AeroshiGlassToggle(state.keepAlpha, state::onKeepAlphaToggle, enabled = enabled)
                    }
                    AeroshiDivider()
                }
                Column(Modifier.fillMaxWidth().padding(14.dp, 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                        Text(stringResource(R.string.general_photo_bg_color), color = AeroshiColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                        Text(stringResource(R.string.general_photo_bg_color_sub), color = AeroshiColors.TextMuted, fontSize = 10.5.sp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
                        BG_COLOR_PRESETS.forEach { hex ->
                            val selected = state.bgColor.equals(hex, ignoreCase = true)
                            val color = runCatching { Color(android.graphics.Color.parseColor(hex)) }.getOrDefault(Color.White)
                            Box(
                                Modifier.size(28.dp)
                                    .clip(CircleShape)
                                    .background(color)
                                    .border(if (selected) 2.dp else 1.dp, if (selected) AeroshiColors.TextActiveTab else AeroshiColors.SlateBorder, CircleShape)
                                    .clickable(enabled = enabled) { state.onSelectBgColor(hex) },
                            )
                        }
                    }
                }
            }
        }
    }

    if (showCodec) {
        AeroshiOptionPopup(
            title = stringResource(R.string.general_photo_codec),
            options = ImageCodec.entries.map { codec ->
                SheetOption(codec, codec.name, ".${codec.defaultExt}")
            },
            selected = state.imageCodec,
            onSelect = state::onSelectCodec,
            onDismiss = { showCodec = false },
        )
    }

    if (showRes) {
        val opts = buildList<SheetOption<Int?>> {
            add(SheetOption(null, stringResource(R.string.general_original), stringResource(R.string.general_original_res_sub)))
            MediaCodecEvaluator.ALLOWED_SHORT_SIDES.forEach { res ->
                add(SheetOption(res, "${res}p"))
            }
        }
        AeroshiOptionPopup(
            title = stringResource(R.string.general_resolution),
            options = opts,
            selected = state.shortSide,
            onSelect = state::onSelectResolution,
            onDismiss = { showRes = false },
        )
    }
}
