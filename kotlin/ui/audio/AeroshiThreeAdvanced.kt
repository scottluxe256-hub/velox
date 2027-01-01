package com.scott.aeroshi.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.*
import com.scott.aeroshi.R
import com.scott.aeroshi.logics.ThreeAdvancedState
import java.util.Locale

@Composable
fun AeroshiThreeAdvancedSection(
    state: ThreeAdvancedState,
    horizontalPad: Dp,
    modifier: Modifier = Modifier,
) {
    val enabled = state.controlsEnabled

    Column(
        modifier
            .fillMaxWidth()
            .padding(horizontal = horizontalPad),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        // Card 1 — 4-Band EQ & Filters
        AeroshiGlassCard(enabled = enabled) {
            Column(
                Modifier.fillMaxWidth().padding(14.dp, 13.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    stringResource(R.string.audio_adv_eq_group),
                    color = AeroshiColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                AudioAdvSliderBlock(
                    stringResource(R.string.audio_adv_sub_bass),
                    String.format(Locale.US, "%+.1f dB", state.eqSubBassDb),
                    (state.eqSubBassDb * 10f).toInt(), -120..120, 5, enabled,
                    state::onEqSubBassStep,
                )
                AudioAdvSliderBlock(
                    stringResource(R.string.audio_adv_mid_low),
                    String.format(Locale.US, "%+.1f dB", state.eqLowMidDb),
                    (state.eqLowMidDb * 10f).toInt(), -120..120, 5, enabled,
                    state::onEqLowMidStep,
                )
                AudioAdvSliderBlock(
                    stringResource(R.string.audio_adv_mid_high),
                    String.format(Locale.US, "%+.1f dB", state.eqHighMidDb),
                    (state.eqHighMidDb * 10f).toInt(), -120..120, 5, enabled,
                    state::onEqHighMidStep,
                )
                AudioAdvSliderBlock(
                    stringResource(R.string.audio_adv_treble),
                    String.format(Locale.US, "%+.1f dB", state.eqTrebleDb),
                    (state.eqTrebleDb * 10f).toInt(), -120..120, 5, enabled,
                    state::onEqTrebleStep,
                )
                AeroshiDivider()
                AudioAdvSliderBlock(
                    stringResource(R.string.audio_adv_highpass),
                    if (state.highpassHz == 0) stringResource(R.string.top_off) else "${state.highpassHz} Hz",
                    state.highpassHz, 0..300, 10, enabled,
                    state::onHighpassChange,
                )
                AudioAdvSliderBlock(
                    stringResource(R.string.audio_adv_lowpass),
                    if (state.lowpassHz == 0) stringResource(R.string.top_off) else "${state.lowpassHz} Hz",
                    state.lowpassHz, 0..20000, 500, enabled,
                    state::onLowpassChange,
                )
            }
        }

        // Card 2 — Space, Tempo & Club
        AeroshiGlassCard(enabled = enabled) {
            Column(
                Modifier.fillMaxWidth().padding(14.dp, 13.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text(
                    stringResource(R.string.audio_adv_space_group),
                    color = AeroshiColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
                AudioAdvSliderBlock(
                    stringResource(R.string.audio_adv_stereo_width),
                    String.format(Locale.US, "%.2fx", state.stereoWidth),
                    (state.stereoWidth * 100f).toInt(), 50..200, 5, enabled,
                    state::onStereoWidthStep,
                )
                AudioAdvSliderBlock(
                    stringResource(R.string.audio_adv_speed),
                    String.format(Locale.US, "%.2fx", state.speed),
                    (state.speed * 100f).toInt(), 50..200, 5, enabled,
                    state::onSpeedStep,
                )
            }
            AeroshiDivider()
            AudioAdvToggleRow(
                Lucide.Waves,
                stringResource(R.string.audio_adv_reverb),
                stringResource(R.string.audio_adv_reverb_sub),
                state.reverbEnabled, enabled, state::onReverbToggle,
            )
            Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 12.dp)) {
                AudioAdvSliderBlock(
                    stringResource(R.string.audio_adv_reverb_wet),
                    "${(state.reverbWet * 100f).toInt()}%",
                    (state.reverbWet * 100f).toInt(), 0..100, 5, enabled && state.reverbEnabled,
                    state::onReverbWetStep,
                )
            }
            AeroshiDivider(14.dp)
            AudioAdvToggleRow(
                Lucide.Disc3,
                stringResource(R.string.audio_adv_dj_bass),
                stringResource(R.string.audio_adv_dj_bass_sub),
                state.djBassSplit, enabled, state::onDjBassSplitToggle,
            )
        }

        // Card 3 — Dynamics & Finishing
        AeroshiGlassCard(enabled = enabled) {
            Column(
                Modifier.fillMaxWidth().padding(14.dp, 13.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    stringResource(R.string.audio_adv_dyn_group),
                    color = AeroshiColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            AudioAdvToggleRow(
                Lucide.Activity,
                stringResource(R.string.audio_adv_loudnorm),
                stringResource(R.string.audio_adv_loudnorm_sub),
                state.loudnormEnabled, enabled, state::onLoudnormToggle,
            )
            Column(Modifier.fillMaxWidth().padding(start = 14.dp, end = 14.dp, bottom = 12.dp)) {
                AudioAdvSliderBlock(
                    stringResource(R.string.audio_adv_target_lufs),
                    "${state.targetLufs} LUFS",
                    state.targetLufs, -24..-6, 1, enabled && state.loudnormEnabled,
                    state::onTargetLufsChange,
                )
            }
            AeroshiDivider(14.dp)
            AudioAdvToggleRow(
                Lucide.ShieldCheck,
                stringResource(R.string.audio_adv_limiter),
                stringResource(R.string.audio_adv_limiter_sub),
                state.limiterEnabled, enabled, state::onLimiterToggle,
            )
            AeroshiDivider(14.dp)
            Column(
                Modifier.fillMaxWidth().padding(14.dp, 12.dp),
                verticalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AudioAdvSliderBlock(
                    stringResource(R.string.audio_adv_fade_in),
                    String.format(Locale.US, "%.1f s", state.fadeInSec),
                    (state.fadeInSec * 10f).toInt(), 0..100, 5, enabled,
                    state::onFadeInStep,
                )
                AudioAdvSliderBlock(
                    stringResource(R.string.audio_adv_fade_out),
                    String.format(Locale.US, "%.1f s", state.fadeOutSec),
                    (state.fadeOutSec * 10f).toInt(), 0..100, 5, enabled,
                    state::onFadeOutStep,
                )
            }
        }
    }
}

@Composable
private fun AudioAdvSliderBlock(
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
        Text(
            valueText,
            color = AeroshiColors.TextActiveTab,
            style = androidx.compose.material3.LocalTextStyle.current.copy(
                fontSize = 11.5.sp,
                fontWeight = FontWeight.SemiBold,
            ).tabular(),
        )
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
private fun AudioAdvToggleRow(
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
