package com.scott.aeroshi.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.composables.icons.lucide.Activity
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronUp
import com.composables.icons.lucide.Cpu
import com.composables.icons.lucide.Film
import com.composables.icons.lucide.Gauge
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.Layers
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Maximize2
import com.composables.icons.lucide.Palette
import com.composables.icons.lucide.Settings2
import com.composables.icons.lucide.SlidersHorizontal
import com.composables.icons.lucide.Terminal
import com.composables.icons.lucide.Volume2
import com.composables.icons.lucide.X
import com.composables.icons.lucide.Zap
import com.scott.aeroshi.logics.AdvancedOption
import com.scott.aeroshi.logics.AdvancedOptions
import com.scott.aeroshi.logics.AudioCodecOption
import com.scott.aeroshi.logics.AudioStereoMode
import com.scott.aeroshi.logics.AudioTrackState
import com.scott.aeroshi.logics.MAX_MANUAL_GOP
import com.scott.aeroshi.logics.OneGeneralState
import com.scott.aeroshi.logics.VideoCodecSpec
import com.scott.aeroshi.logics.fmtF
import com.scott.aeroshi.logics.hasNonDefaultDsp
import kotlin.math.abs

@Composable
fun AeroshiOneAdvancedSection(
    state: OneGeneralState,
    horizontalPad: Dp,
    modifier: Modifier = Modifier,
) {
    val controlsEnabled = state.controlsEnabled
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
        VideoAdvancedSection(
            state = state,
            controlsEnabled = controlsEnabled,
            cardShape = cardShape,
            cardFill = cardFill,
            dividerColor = dividerColor,
        )

        Spacer(modifier = Modifier.height(2.dp))

        AudioAdvancedSection(
            audio = state.audio,
            controlsEnabled = controlsEnabled,
            cardShape = cardShape,
            cardFill = cardFill,
            dividerColor = dividerColor,
        )
    }
}

@Composable
private fun VideoAdvancedSection(
    state: OneGeneralState,
    controlsEnabled: Boolean,
    cardShape: RoundedCornerShape,
    cardFill: Brush,
    dividerColor: Color,
) {
    var showPixFmtSheet by remember { mutableStateOf(false) }
    var showGopSheet by remember { mutableStateOf(false) }
    var showKeyintSheet by remember { mutableStateOf(false) }
    var showCustomResDialog by remember { mutableStateOf(false) }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        AdvSectionHeader(title = "VIDEO ADVANCED")

        if (state.isVideoCopy) {
            AdvMutedNoticeCard(
                text = "Stream copy keeps the original video bitstream untouched. Switch codec to edit advanced video options.",
                cardShape = cardShape,
                cardFill = cardFill,
            )
            return@Column
        }

        // Card 1: Pixel format, Custom Dimensions, GOP, Keyint Min, x264 MB-Tree
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = if (controlsEnabled) 1f else 0.48f }
                .fauxGlassSurface(cardShape, cardFill, AeroshiColors.SlateBorder, 0.16f, 0.08f)
                .clip(cardShape),
        ) {
            AeroshiSettingRow(
                icon = Lucide.Layers,
                label = "Pixel Format",
                value = AdvancedOptions.formatPixFmtLabel(state.pixFmt),
                enabled = controlsEnabled,
                onClick = { showPixFmtSheet = true },
            )

            AdvInsetDivider(dividerColor)

            val dimValue = if (state.customWidth != null && state.customHeight != null) {
                "${state.customWidth}×${state.customHeight}"
            } else {
                state.shortSide?.let { "${it}p (auto)" } ?: "Auto"
            }
            AeroshiSettingRow(
                icon = Lucide.Maximize2,
                label = "Custom Dimensions",
                value = dimValue,
                enabled = controlsEnabled,
                onClick = { showCustomResDialog = true },
            )

            AdvInsetDivider(dividerColor)

            AeroshiSettingRow(
                icon = Lucide.Film,
                label = "Keyframe Interval (GOP)",
                value = state.gopSize?.let { "$it frames" } ?: "Auto",
                enabled = controlsEnabled,
                onClick = { showGopSheet = true },
            )

            AnimatedVisibility(visible = state.gopSize != null) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    AeroshiGlassSlider(
                        value = state.gopSize ?: 60,
                        valueRange = 1..MAX_MANUAL_GOP,
                        step = 1,
                        enabled = controlsEnabled,
                        onValueChange = { state.onGopSizeChange(it) },
                    )
                }
            }

            if (!state.videoCodec.isHw && state.videoCodec != VideoCodecSpec.AV1 && state.gopSize != null) {
                AdvInsetDivider(dividerColor)
                AeroshiSettingRow(
                    icon = Lucide.Gauge,
                    label = "Min Keyint",
                    value = state.keyintMin?.let { "$it frames" } ?: "Auto",
                    enabled = controlsEnabled,
                    onClick = { showKeyintSheet = true },
                )
            }

            if (state.videoCodec == VideoCodecSpec.H264) {
                AdvInsetDivider(dividerColor)
                AdvToggleRow(
                    icon = Lucide.Cpu,
                    label = "MB-Tree Ratecontrol",
                    subtitle = "Improves x264 efficiency; off keeps uniform frame quality",
                    checked = state.x264Mbtree,
                    enabled = controlsEnabled,
                    onCheckedChange = state::onX264MbtreeToggle,
                )
            }
        }

        // Card 2: Timing & Color
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = if (controlsEnabled) 1f else 0.48f }
                .fauxGlassSurface(cardShape, cardFill, AeroshiColors.SlateBorder, 0.16f, 0.08f)
                .clip(cardShape),
        ) {
            val minterpEnabled = controlsEnabled && !state.videoCodec.isHw && state.targetFps != null
            AdvToggleRow(
                icon = Lucide.Zap,
                label = "Motion Interpolation",
                subtitle = when {
                    state.videoCodec.isHw -> "Software encoders only"
                    state.targetFps == null -> "Pick a target frame rate in General first"
                    else -> "Smooth frame generation via minterpolate"
                },
                checked = state.useMinterpolate && state.targetFps != null && !state.videoCodec.isHw,
                enabled = minterpEnabled,
                onCheckedChange = state::onMinterpolateToggle,
            )

            AdvInsetDivider(dividerColor)

            AdvToggleRow(
                icon = Lucide.Activity,
                label = "Fix CFR Timestamps",
                subtitle = "Normalize VFR timing via setpts (requires source FPS)",
                checked = state.fixCfrSetpts,
                enabled = controlsEnabled,
                onCheckedChange = state::onFixCfrSetptsToggle,
            )

            AdvInsetDivider(dividerColor)

            AdvToggleRow(
                icon = Lucide.Palette,
                label = "BT.709 Color Tag",
                subtitle = "Tag primaries, transfer & matrix as Rec.709",
                checked = state.colorBt709,
                enabled = controlsEnabled,
                onCheckedChange = state::onColorBt709Toggle,
            )

            AdvInsetDivider(dividerColor)

            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AdvIconCircle(Lucide.SlidersHorizontal)
                    Text(
                        text = "Color Range",
                        color = AeroshiColors.TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.Medium,
                    )
                }
                AeroshiPillSelector(
                    options = AdvancedOptions.COLOR_RANGE_OPTIONS,
                    selected = state.colorRange,
                    enabled = controlsEnabled,
                    onSelect = state::onSelectColorRange,
                )
            }
        }

        // Card 3: Raw codec parameters (SW only)
        if (!state.videoCodec.isHw) {
            AdvTextInputCard(
                icon = Lucide.Terminal,
                label = "Custom Codec Params",
                subtitle = when (state.videoCodec) {
                    VideoCodecSpec.H265 -> "Passed as x265-params (e.g. aq-mode=3:deblock=-1,-1)"
                    VideoCodecSpec.H264 -> "Passed as x264-params (e.g. aq-mode=3:ref=5)"
                    VideoCodecSpec.AV1 -> "Passed as svtav1-params (e.g. film-grain=4)"
                    else -> "Extra raw encoder options"
                },
                value = state.customParams.orEmpty(),
                placeholder = "Optional key=value:key=value",
                enabled = controlsEnabled,
                cardShape = cardShape,
                cardFill = cardFill,
                onValueChange = { state.onCustomParamsChange(it.ifBlank { null }) },
            )
        }
    }

    if (showPixFmtSheet) {
        val opts = AdvancedOptions.pixFmtOptionsFor(state.videoCodec, state.activeHwCapability)
        AeroshiOptionPopup(
            title = "Pixel Format",
            options = opts.toSheetOptions(),
            selected = state.pixFmt,
            onSelect = state::onSelectPixFmt,
            onDismiss = { showPixFmtSheet = false },
        )
    }

    if (showGopSheet) {
        AeroshiOptionPopup(
            title = "Keyframe Interval (GOP)",
            subtitle = "Higher GOP = smaller file, slower seeking",
            options = AdvancedOptions.GOP_PRESETS.map { g ->
                SheetOption(
                    value = g,
                    label = g?.let { "$it frames" } ?: "Auto",
                    subtitle = if (g == null) "Follow encoder / preset default" else null,
                )
            },
            selected = state.gopSize,
            onSelect = state::onGopSizeChange,
            onDismiss = { showGopSheet = false },
        )
    }

    if (showKeyintSheet && state.gopSize != null) {
        val maxGop = state.gopSize ?: MAX_MANUAL_GOP
        val choices = AdvancedOptions.KEYINT_MIN_PRESETS.filter { it == null || it <= maxGop }
        AeroshiOptionPopup(
            title = "Min Keyint",
            subtitle = "Must be ≤ GOP ($maxGop frames)",
            options = choices.map { k ->
                SheetOption(value = k, label = k?.let { "$it frames" } ?: "Auto")
            },
            selected = state.keyintMin,
            onSelect = state::onKeyintMinChange,
            onDismiss = { showKeyintSheet = false },
        )
    }

    if (showCustomResDialog) {
        CustomDimensionsDialog(
            initialWidth = state.customWidth,
            initialHeight = state.customHeight,
            onApply = { w, h ->
                state.onCustomDimensionsChange(w, h)
                showCustomResDialog = false
            },
            onDismiss = { showCustomResDialog = false },
        )
    }
}

@Composable
private fun AudioAdvancedSection(
    audio: AudioTrackState,
    controlsEnabled: Boolean,
    cardShape: RoundedCornerShape,
    cardFill: Brush,
    dividerColor: Color,
) {
    var showSampleRateSheet by remember { mutableStateOf(false) }
    var showSampleFmtSheet by remember { mutableStateOf(false) }
    var showDitherSheet by remember { mutableStateOf(false) }
    var showFrameDurSheet by remember { mutableStateOf(false) }
    var showHighpassSheet by remember { mutableStateOf(false) }
    var showBassFreqSheet by remember { mutableStateOf(false) }
    var showHighshelfFreqSheet by remember { mutableStateOf(false) }
    var expandDsp by remember { mutableStateOf(hasNonDefaultDsp(audio.dspConfig)) }

    val audioLabel = when {
        audio.isAudioModifiedFromPreset -> "Modified · ${audio.audioSourcePreset?.replaceFirstChar { it.uppercase(java.util.Locale.ROOT) }}"
        audio.isAudioCustom -> "Custom"
        else -> audio.audioTuneProfile.replaceFirstChar { it.uppercase(java.util.Locale.ROOT) }
    }

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "AUDIO ADVANCED",
                color = AeroshiColors.TextMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.2.sp,
            )

            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = audioLabel,
                    color = if (audio.isAudioCustom) AeroshiColors.TextActiveTab else AeroshiColors.TextMuted,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                )
                if (audio.isAudioCustom && audio.canEditAudioEngine) {
                    Text(
                        text = "Reset",
                        color = if (controlsEnabled) AeroshiColors.TextActiveTab else AeroshiColors.TextMuted.copy(alpha = 0.4f),
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        modifier = Modifier
                            .clip(RoundedCornerShape(7.dp))
                            .border(
                                1.dp,
                                if (controlsEnabled) AeroshiColors.SlateBorderStrong else AeroshiColors.SlateBorder.copy(alpha = 0.4f),
                                RoundedCornerShape(7.dp),
                            )
                            .clickable(enabled = controlsEnabled) { audio.resetAudioToSourcePreset() }
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
        }

        if (!audio.canEditAudioEngine) {
            AdvMutedNoticeCard(
                text = if (audio.isMute) {
                    "Audio track is muted."
                } else {
                    "Audio stream copy keeps the original audio untouched. Pick an encoder in General to tune audio."
                },
                cardShape = cardShape,
                cardFill = cardFill,
            )
            return@Column
        }

        // Card 1: Audio Profile, Sample Rate, Channels (hidden on HE-AACv2!), Sample Fmt, Pad
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = if (controlsEnabled) 1f else 0.48f }
                .fauxGlassSurface(cardShape, cardFill, AeroshiColors.SlateBorder, 0.16f, 0.08f)
                .clip(cardShape),
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = "Audio Tuning Profile",
                    color = AeroshiColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                )
                AeroshiPillSelector(
                    options = AdvancedOptions.AUDIO_PROFILE_OPTIONS,
                    selected = audio.audioTuneProfile,
                    enabled = controlsEnabled,
                    onSelect = audio::onSelectAudioPresetProfile,
                )
            }

            AdvInsetDivider(dividerColor)

            AeroshiSettingRow(
                icon = Lucide.Volume2,
                label = "Sample Rate",
                value = AdvancedOptions.formatSampleRate(audio.sampleRate),
                enabled = controlsEnabled,
                onClick = { showSampleRateSheet = true },
            )

            AdvInsetDivider(dividerColor)

            // Sembunyikan pill Channels saat HE-AACv2 aktif (otomatis stereo)
            if (audio.isHeV2ChannelsLocked) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(
                        imageVector = Lucide.Info,
                        contentDescription = null,
                        tint = AeroshiColors.TextMuted,
                        modifier = Modifier.size(14.dp),
                    )
                    Text(
                        text = "Channels locked to Stereo for HE-AACv2",
                        color = AeroshiColors.TextMuted,
                        fontSize = 11.5.sp,
                    )
                }
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 14.dp, vertical = 10.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AdvIconCircle(Lucide.SlidersHorizontal)
                        Text(
                            text = "Channels",
                            color = AeroshiColors.TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                    AeroshiPillSelector(
                        options = AdvancedOptions.CHANNEL_OPTIONS,
                        selected = audio.channels,
                        enabled = controlsEnabled,
                        onSelect = audio::onSelectChannels,
                    )
                }
            }

            AdvInsetDivider(dividerColor)

            AeroshiSettingRow(
                icon = Lucide.Layers,
                label = "Sample Format",
                value = AdvancedOptions.formatSampleFmtLabel(audio.outputSampleFmt, audio.selectedCodec),
                enabled = controlsEnabled && !audio.selectedCodec.id.startsWith("pcm_"),
                onClick = { showSampleFmtSheet = true },
            )

            if (audio.replaceEnabled) {
                AdvInsetDivider(dividerColor)
                AdvToggleRow(
                    icon = Lucide.Gauge,
                    label = "Pad Audio to Video",
                    subtitle = "Trim or pad replaced audio to match video duration",
                    checked = audio.padAudioToVideo,
                    enabled = controlsEnabled,
                    onCheckedChange = audio::onPadAudioToggle,
                )
            }
        }

        // Card 2: SoXR Resampler
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = if (controlsEnabled) 1f else 0.48f }
                .fauxGlassSurface(cardShape, cardFill, AeroshiColors.SlateBorder, 0.16f, 0.08f)
                .clip(cardShape),
        ) {
            AdvToggleRow(
                icon = Lucide.Settings2,
                label = "SoXR Resampler",
                subtitle = "High-precision resampling via libsoxr",
                checked = audio.useSoxr,
                enabled = controlsEnabled,
                onCheckedChange = audio::onUseSoxrToggle,
            )

            AnimatedVisibility(
                visible = audio.useSoxr,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column {
                    AdvInsetDivider(dividerColor)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("Precision (bits)", color = AeroshiColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                        AeroshiPillSelector(
                            options = AudioTrackState.SOXR_PRECISIONS.map { it to "$it" },
                            selected = audio.soxrPrecision,
                            enabled = controlsEnabled,
                            onSelect = audio::onSelectSoxrPrecision,
                        )
                    }

                    AdvInsetDivider(dividerColor)

                    AeroshiSettingRow(
                        icon = Lucide.SlidersHorizontal,
                        label = "Dither Method",
                        value = AdvancedOptions.formatDitherLabel(audio.soxrDither),
                        enabled = controlsEnabled,
                        onClick = { showDitherSheet = true },
                    )

                    AdvInsetDivider(dividerColor)

                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text("Phase Response", color = AeroshiColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                            Text("Stored for libsoxr", color = AeroshiColors.TextMuted, fontSize = 10.5.sp)
                        }
                        AeroshiPillSelector(
                            options = AdvancedOptions.SOXR_PHASE_OPTIONS,
                            selected = audio.soxrPhase,
                            enabled = controlsEnabled,
                            onSelect = audio::onSelectSoxrPhase,
                        )
                    }

                    AdvInsetDivider(dividerColor)

                    AdvFloatSliderBlock(
                        label = "Cutoff",
                        valueText = fmtF(audio.soxrCutoff, 2),
                        value = audio.soxrCutoff,
                        valueRange = 0.80f..0.99f,
                        step = 0.01f,
                        enabled = controlsEnabled,
                        onValueChange = audio::onSoxrCutoffChange,
                    )

                    AdvInsetDivider(dividerColor)

                    AdvToggleRow(
                        icon = Lucide.Activity,
                        label = "Chebyshev Passband",
                        subtitle = "Enable cheby=1 for steeper filter transition",
                        checked = audio.soxrCheby,
                        enabled = controlsEnabled,
                        onCheckedChange = audio::onSoxrChebyToggle,
                    )
                }
            }
        }

        // Card 3: Encoder-specific Tuning (FDK-AAC / Opus / FLAC)
        if (audio.selectedCodec in setOf(AudioCodecOption.FDK_AAC, AudioCodecOption.OPUS, AudioCodecOption.FLAC)) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = if (controlsEnabled) 1f else 0.48f }
                    .fauxGlassSurface(cardShape, cardFill, AeroshiColors.SlateBorder, 0.16f, 0.08f)
                    .clip(cardShape),
            ) {
                when (audio.selectedCodec) {
                    AudioCodecOption.FDK_AAC -> {
                        AdvToggleRow(
                            icon = Lucide.Zap,
                            label = "FDK Afterburner",
                            subtitle = "Higher audio quality at minimal CPU cost",
                            checked = audio.fdkAfterburner,
                            enabled = controlsEnabled,
                            onCheckedChange = audio::onFdkAfterburnerToggle,
                        )
                    }
                    AudioCodecOption.OPUS -> {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 14.dp, vertical = 11.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                        ) {
                            Text("Opus Application", color = AeroshiColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                            AeroshiPillSelector(
                                options = AdvancedOptions.OPUS_APP_OPTIONS,
                                selected = audio.opusApplication,
                                enabled = controlsEnabled,
                                onSelect = audio::onSelectOpusApplication,
                            )
                        }
                        AdvInsetDivider(dividerColor)
                        AdvIntSliderBlock(
                            label = "Compression Level",
                            valueText = "${audio.opusCompressionLevel}",
                            value = audio.opusCompressionLevel,
                            valueRange = 0..10,
                            enabled = controlsEnabled,
                            onValueChange = audio::onOpusCompressionChange,
                        )
                        AdvInsetDivider(dividerColor)
                        AeroshiSettingRow(
                            icon = Lucide.Gauge,
                            label = "Frame Duration",
                            value = AdvancedOptions.formatFrameDuration(audio.opusFrameDurationMs),
                            enabled = controlsEnabled,
                            onClick = { showFrameDurSheet = true },
                        )
                    }
                    AudioCodecOption.FLAC -> {
                        AdvIntSliderBlock(
                            label = "FLAC Compression Level",
                            valueText = "${audio.flacCompressionLevel}",
                            value = audio.flacCompressionLevel,
                            valueRange = 0..12,
                            enabled = controlsEnabled,
                            onValueChange = audio::onFlacCompressionChange,
                        )
                    }
                    else -> Unit
                }
            }
        }

        // Card 4: DSP & EQ
        val dspEnabled = controlsEnabled && audio.canEditAudioDsp
        val dsp = audio.dspConfig
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = if (controlsEnabled) 1f else 0.48f }
                .fauxGlassSurface(cardShape, cardFill, AeroshiColors.SlateBorder, 0.16f, 0.08f)
                .clip(cardShape),
        ) {
            if (audio.selectedCodec.isLossless) {
                AdvToggleRow(
                    icon = Lucide.Info,
                    label = "Allow DSP on Lossless",
                    subtitle = "Off keeps lossless output bit-exact",
                    checked = audio.allowDspOnLossless,
                    enabled = controlsEnabled,
                    onCheckedChange = audio::onAllowDspOnLosslessToggle,
                )
                AdvInsetDivider(dividerColor)
            }

            AdvToggleRow(
                icon = Lucide.SlidersHorizontal,
                label = "Enable EQ / Tuning",
                subtitle = "Apply profile-based EQ during encoding",
                checked = audio.enableEq && audio.canEditAudioDsp,
                enabled = dspEnabled,
                onCheckedChange = audio::onEnableEqToggle,
            )

            AdvInsetDivider(dividerColor)

            // Expandable Fine DSP Controls
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = if (dspEnabled) 1f else 0.45f }
                    .clickable(enabled = dspEnabled) { expandDsp = !expandDsp }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    AdvIconCircle(Lucide.Activity)
                    Column {
                        Text(
                            text = "Fine DSP Controls",
                            color = AeroshiColors.TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium,
                        )
                        Text(
                            text = if (hasNonDefaultDsp(dsp)) "Active overrides" else "Highpass, shelf, stereo, limiter, echo",
                            color = if (hasNonDefaultDsp(dsp)) AeroshiColors.TextActiveTab else AeroshiColors.TextMuted,
                            fontSize = 10.5.sp,
                        )
                    }
                }
                Icon(
                    imageVector = if (expandDsp) Lucide.ChevronUp else Lucide.ChevronDown,
                    contentDescription = null,
                    tint = AeroshiColors.TextMuted,
                    modifier = Modifier.size(16.dp),
                )
            }

            AnimatedVisibility(
                visible = expandDsp && audio.canEditAudioDsp,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column {
                    AdvInsetDivider(dividerColor)
                    AeroshiSettingRow(
                        icon = Lucide.Activity,
                        label = "Highpass Filter",
                        value = dsp.highpassHz?.let { "$it Hz" } ?: "Off",
                        enabled = dspEnabled,
                        onClick = { showHighpassSheet = true },
                    )

                    AdvInsetDivider(dividerColor)
                    AeroshiSettingRow(
                        icon = Lucide.Volume2,
                        label = "Bass Shelf",
                        value = dsp.bassFreqHz?.let { "$it Hz · ${fmtF(dsp.bassGainDb ?: 0f, 1)} dB" } ?: "Off",
                        enabled = dspEnabled,
                        onClick = { showBassFreqSheet = true },
                    )
                    if (dsp.bassFreqHz != null) {
                        AdvFloatSliderBlock(
                            label = "Bass Gain",
                            valueText = "${fmtF(dsp.bassGainDb ?: 0f, 1)} dB",
                            value = dsp.bassGainDb ?: 0f,
                            valueRange = -6f..9f,
                            step = 0.5f,
                            enabled = dspEnabled,
                            onValueChange = { g -> audio.onUpdateDsp { it.copy(bassGainDb = g) } },
                        )
                    }

                    AdvInsetDivider(dividerColor)
                    AeroshiSettingRow(
                        icon = Lucide.Volume2,
                        label = "High Shelf",
                        value = dsp.highshelfFreqHz?.let { "$it Hz · ${fmtF(dsp.highshelfGainDb ?: 0f, 1)} dB" } ?: "Off",
                        enabled = dspEnabled,
                        onClick = { showHighshelfFreqSheet = true },
                    )
                    if (dsp.highshelfFreqHz != null) {
                        AdvFloatSliderBlock(
                            label = "High Shelf Gain",
                            valueText = "${fmtF(dsp.highshelfGainDb ?: 0f, 1)} dB",
                            value = dsp.highshelfGainDb ?: 0f,
                            valueRange = -6f..9f,
                            step = 0.5f,
                            enabled = dspEnabled,
                            onValueChange = { g -> audio.onUpdateDsp { it.copy(highshelfGainDb = g) } },
                        )
                    }

                    AdvInsetDivider(dividerColor)
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 14.dp, vertical = 11.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text("Stereo Mode", color = AeroshiColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
                        AeroshiPillSelector(
                            options = AudioStereoMode.entries.map { it to it.label },
                            selected = dsp.stereoMode,
                            enabled = dspEnabled,
                            onSelect = { mode -> audio.onUpdateDsp { it.copy(stereoMode = mode) } },
                        )
                    }
                    when (dsp.stereoMode) {
                        AudioStereoMode.EXTRASTEREO -> AdvFloatSliderBlock(
                            label = "Extrastereo Width (m)",
                            valueText = fmtF(dsp.extrastereoM, 2),
                            value = dsp.extrastereoM,
                            valueRange = 0.5f..2.5f,
                            step = 0.02f,
                            enabled = dspEnabled,
                            onValueChange = { v -> audio.onUpdateDsp { it.copy(extrastereoM = v) } },
                        )
                        AudioStereoMode.STEREOTOOLS -> {
                            AdvFloatSliderBlock(
                                label = "Mid Level (mlev)",
                                valueText = fmtF(dsp.stereotoolsMlev, 2),
                                value = dsp.stereotoolsMlev,
                                valueRange = 0.5f..1.5f,
                                step = 0.05f,
                                enabled = dspEnabled,
                                onValueChange = { v -> audio.onUpdateDsp { it.copy(stereotoolsMlev = v) } },
                            )
                            AdvFloatSliderBlock(
                                label = "Side Level (slev)",
                                valueText = fmtF(dsp.stereotoolsSlev, 2),
                                value = dsp.stereotoolsSlev,
                                valueRange = 0.5f..1.5f,
                                step = 0.05f,
                                enabled = dspEnabled,
                                onValueChange = { v -> audio.onUpdateDsp { it.copy(stereotoolsSlev = v) } },
                            )
                        }
                        AudioStereoMode.OFF -> Unit
                    }

                    AdvInsetDivider(dividerColor)
                    AdvToggleRow(
                        icon = Lucide.Gauge,
                        label = "Dynamic Normalizer",
                        subtitle = "Smooth loudness via dynaudnorm",
                        checked = dsp.dynaudnormEnabled,
                        enabled = dspEnabled,
                        onCheckedChange = { on -> audio.onUpdateDsp { it.copy(dynaudnormEnabled = on) } },
                    )
                    if (dsp.dynaudnormEnabled) {
                        AdvIntSliderBlock(
                            label = "Framelen (ms)",
                            valueText = "${dsp.dynaudnormFramelen}",
                            value = dsp.dynaudnormFramelen,
                            valueRange = 50..500,
                            step = 25,
                            enabled = dspEnabled,
                            onValueChange = { v -> audio.onUpdateDsp { it.copy(dynaudnormFramelen = v) } },
                        )
                        AdvFloatSliderBlock(
                            label = "Target Peak",
                            valueText = fmtF(dsp.dynaudnormPeak, 2),
                            value = dsp.dynaudnormPeak,
                            valueRange = 0.50f..1.00f,
                            step = 0.01f,
                            enabled = dspEnabled,
                            onValueChange = { v -> audio.onUpdateDsp { it.copy(dynaudnormPeak = v) } },
                        )
                    }

                    AdvInsetDivider(dividerColor)
                    AdvToggleRow(
                        icon = Lucide.Zap,
                        label = "Audio Limiter",
                        subtitle = "Prevent clipping via alimiter",
                        checked = dsp.alimiterEnabled,
                        enabled = dspEnabled,
                        onCheckedChange = { on -> audio.onUpdateDsp { it.copy(alimiterEnabled = on) } },
                    )
                    if (dsp.alimiterEnabled) {
                        AdvFloatSliderBlock(
                            label = "Limit Ceiling",
                            valueText = fmtF(dsp.alimiterLimit, 2),
                            value = dsp.alimiterLimit,
                            valueRange = 0.50f..1.00f,
                            step = 0.01f,
                            enabled = dspEnabled,
                            onValueChange = { v -> audio.onUpdateDsp { it.copy(alimiterLimit = v) } },
                        )
                        AdvIntSliderBlock(
                            label = "Attack (ms)",
                            valueText = "${dsp.alimiterAttackMs}",
                            value = dsp.alimiterAttackMs,
                            valueRange = 1..50,
                            enabled = dspEnabled,
                            onValueChange = { v -> audio.onUpdateDsp { it.copy(alimiterAttackMs = v) } },
                        )
                        AdvIntSliderBlock(
                            label = "Release (ms)",
                            valueText = "${dsp.alimiterReleaseMs}",
                            value = dsp.alimiterReleaseMs,
                            valueRange = 10..300,
                            step = 10,
                            enabled = dspEnabled,
                            onValueChange = { v -> audio.onUpdateDsp { it.copy(alimiterReleaseMs = v) } },
                        )
                    }

                    AdvInsetDivider(dividerColor)
                    AdvToggleRow(
                        icon = Lucide.Layers,
                        label = "Subtle Echo / Space",
                        subtitle = "Adds spatial tail via aecho",
                        checked = dsp.aechoEnabled,
                        enabled = dspEnabled,
                        onCheckedChange = { on -> audio.onUpdateDsp { it.copy(aechoEnabled = on) } },
                    )
                    if (dsp.aechoEnabled) {
                        AdvFloatSliderBlock(
                            label = "Out Gain",
                            valueText = fmtF(dsp.aechoOutGain, 2),
                            value = dsp.aechoOutGain,
                            valueRange = 0.02f..0.60f,
                            step = 0.02f,
                            enabled = dspEnabled,
                            onValueChange = { v -> audio.onUpdateDsp { it.copy(aechoOutGain = v) } },
                        )
                    }

                    AdvInsetDivider(dividerColor)
                    AdvFloatSliderBlock(
                        label = "Tempo (atempo)",
                        valueText = "${fmtF(dsp.atempo ?: 1f, 2)}×",
                        value = dsp.atempo ?: 1f,
                        valueRange = 0.50f..2.00f,
                        step = 0.05f,
                        enabled = dspEnabled,
                        onValueChange = { v ->
                            audio.onUpdateDsp { it.copy(atempo = if (abs(v - 1f) < 0.01f) null else v) }
                        },
                    )
                    AdvFloatSliderBlock(
                        label = "Pitch / Rate Ratio (asetrate)",
                        valueText = "${fmtF(dsp.asetrateRatio ?: 1f, 2)}×",
                        value = dsp.asetrateRatio ?: 1f,
                        valueRange = 0.75f..1.25f,
                        step = 0.01f,
                        enabled = dspEnabled,
                        onValueChange = { v ->
                            audio.onUpdateDsp { it.copy(asetrateRatio = if (abs(v - 1f) < 0.005f) null else v) }
                        },
                    )
                }
            }
        }

        // Card 5: Custom Audio Filter / Params
        AdvTextInputCard(
            icon = Lucide.Terminal,
            label = "Custom Audio Params",
            subtitle = "Optional raw FFmpeg audio filter or param string",
            value = audio.audioCustomParams.orEmpty(),
            placeholder = "Optional custom audio params",
            enabled = controlsEnabled,
            cardShape = cardShape,
            cardFill = cardFill,
            onValueChange = { audio.onAudioCustomParamsChange(it.ifBlank { null }) },
        )
    }

    if (showSampleRateSheet) {
        AeroshiOptionPopup(
            title = "Sample Rate",
            options = AdvancedOptions.SAMPLE_RATE_OPTIONS.map { r ->
                SheetOption(
                    value = r,
                    label = AdvancedOptions.formatSampleRate(r),
                    subtitle = if (r == null) "Keep input sample rate" else null,
                )
            },
            selected = audio.sampleRate,
            onSelect = audio::onSelectSampleRate,
            onDismiss = { showSampleRateSheet = false },
        )
    }

    if (showSampleFmtSheet) {
        AeroshiOptionPopup(
            title = "Sample Format",
            options = AdvancedOptions.sampleFmtOptionsFor(audio.selectedCodec).toSheetOptions(),
            selected = audio.outputSampleFmt,
            onSelect = audio::onSelectOutputSampleFmt,
            onDismiss = { showSampleFmtSheet = false },
        )
    }

    if (showDitherSheet) {
        AeroshiOptionPopup(
            title = "SoXR Dither",
            options = AdvancedOptions.SOXR_DITHER_OPTIONS.toSheetOptions(),
            selected = audio.soxrDither,
            onSelect = audio::onSelectSoxrDither,
            onDismiss = { showDitherSheet = false },
        )
    }

    if (showFrameDurSheet) {
        AeroshiOptionPopup(
            title = "Opus Frame Duration",
            options = AudioTrackState.OPUS_FRAME_DURATIONS.map { ms ->
                SheetOption(value = ms, label = AdvancedOptions.formatFrameDuration(ms))
            },
            selected = audio.opusFrameDurationMs,
            onSelect = audio::onSelectOpusFrameDuration,
            onDismiss = { showFrameDurSheet = false },
        )
    }

    if (showHighpassSheet) {
        AeroshiOptionPopup(
            title = "Highpass Filter",
            options = AdvancedOptions.HIGHPASS_PRESETS.map { hz ->
                SheetOption(value = hz, label = hz?.let { "$it Hz" } ?: "Off")
            },
            selected = audio.dspConfig.highpassHz,
            onSelect = { hz -> audio.onUpdateDsp { it.copy(highpassHz = hz) } },
            onDismiss = { showHighpassSheet = false },
        )
    }

    if (showBassFreqSheet) {
        AeroshiOptionPopup(
            title = "Bass Shelf Frequency",
            options = AdvancedOptions.BASS_FREQ_PRESETS.map { hz ->
                SheetOption(value = hz, label = hz?.let { "$it Hz" } ?: "Off")
            },
            selected = audio.dspConfig.bassFreqHz,
            onSelect = { hz ->
                audio.onUpdateDsp {
                    it.copy(
                        bassFreqHz = hz,
                        bassGainDb = if (hz == null) null else (it.bassGainDb ?: 2.0f),
                    )
                }
            },
            onDismiss = { showBassFreqSheet = false },
        )
    }

    if (showHighshelfFreqSheet) {
        AeroshiOptionPopup(
            title = "High Shelf Frequency",
            options = AdvancedOptions.HIGHSHELF_FREQ_PRESETS.map { hz ->
                SheetOption(value = hz, label = hz?.let { "$it Hz" } ?: "Off")
            },
            selected = audio.dspConfig.highshelfFreqHz,
            onSelect = { hz ->
                audio.onUpdateDsp {
                    it.copy(
                        highshelfFreqHz = hz,
                        highshelfGainDb = if (hz == null) null else (it.highshelfGainDb ?: 1.5f),
                    )
                }
            },
            onDismiss = { showHighshelfFreqSheet = false },
        )
    }
}

// --- Komponen internal ringan khusus tab Advanced ---

private fun <T> List<AdvancedOption<T>>.toSheetOptions(): List<SheetOption<T>> =
    map { SheetOption(it.value, it.label, it.subtitle, it.badge, it.enabled) }

@Composable
private fun AdvSectionHeader(title: String) {
    Text(
        text = title,
        color = AeroshiColors.TextMuted,
        fontSize = 11.sp,
        fontWeight = FontWeight.SemiBold,
        letterSpacing = 1.2.sp,
        modifier = Modifier.padding(horizontal = 2.dp),
    )
}

@Composable
private fun AdvInsetDivider(color: Color) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(1.dp)
            .padding(horizontal = 14.dp)
            .background(color),
    )
}

@Composable
private fun AdvIconCircle(icon: ImageVector) {
    Box(
        modifier = Modifier
            .size(28.dp)
            .fauxGlassSurface(CircleShape, AeroshiGradients.GlassCircle, AeroshiColors.SlateBorder, 0.16f, 0.05f),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = null, tint = AeroshiColors.TextMuted, modifier = Modifier.size(14.dp))
    }
}

@Composable
private fun AdvMutedNoticeCard(text: String, cardShape: RoundedCornerShape, cardFill: Brush) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .fauxGlassSurface(cardShape, cardFill, AeroshiColors.SlateBorder, 0.14f, 0.06f)
            .clip(cardShape)
            .padding(horizontal = 14.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Icon(Lucide.Info, null, tint = AeroshiColors.TextMuted, modifier = Modifier.size(15.dp))
        Text(text, color = AeroshiColors.TextMuted, fontSize = 11.5.sp, lineHeight = 15.sp)
    }
}

@Composable
private fun AdvToggleRow(
    icon: ImageVector,
    label: String,
    subtitle: String? = null,
    checked: Boolean,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = if (enabled) 1f else 0.50f }
            .padding(horizontal = 14.dp, vertical = 11.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Row(
            modifier = Modifier.weight(1f).padding(end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AdvIconCircle(icon)
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(label, color = AeroshiColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (!subtitle.isNullOrBlank()) {
                    Text(subtitle, color = AeroshiColors.TextMuted, fontSize = 10.5.sp, lineHeight = 13.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
            }
        }
        AeroshiGlassToggle(checked = checked, enabled = enabled, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun AdvIntSliderBlock(
    label: String,
    valueText: String,
    value: Int,
    valueRange: IntRange,
    step: Int = 1,
    enabled: Boolean,
    onValueChange: (Int) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = AeroshiColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
            Text(
                text = valueText,
                color = AeroshiColors.TextActiveTab,
                style = TextStyle(fontFamily = IbmPlexSans, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
            )
        }
        AeroshiGlassSlider(value = value, valueRange = valueRange, step = step, enabled = enabled, onValueChange = onValueChange)
    }
}

@Composable
private fun AdvFloatSliderBlock(
    label: String,
    valueText: String,
    value: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    step: Float,
    enabled: Boolean,
    onValueChange: (Float) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(label, color = AeroshiColors.TextPrimary, fontSize = 12.5.sp, fontWeight = FontWeight.Medium)
            Text(
                text = valueText,
                color = AeroshiColors.TextActiveTab,
                style = TextStyle(fontFamily = IbmPlexSans, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, fontFeatureSettings = "tnum"),
            )
        }
        AeroshiGlassSlider(value = value, valueRange = valueRange, step = step, enabled = enabled, onValueChange = onValueChange)
    }
}

@Composable
private fun AdvTextInputCard(
    icon: ImageVector,
    label: String,
    subtitle: String,
    value: String,
    placeholder: String,
    enabled: Boolean,
    cardShape: RoundedCornerShape,
    cardFill: Brush,
    onValueChange: (String) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .graphicsLayer { alpha = if (enabled) 1f else 0.48f }
            .fauxGlassSurface(cardShape, cardFill, AeroshiColors.SlateBorder, 0.16f, 0.08f)
            .clip(cardShape)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                AdvIconCircle(icon)
                Column {
                    Text(label, color = AeroshiColors.TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
                    Text(subtitle, color = AeroshiColors.TextMuted, fontSize = 10.5.sp)
                }
            }
            if (value.isNotEmpty() && enabled) {
                Box(
                    modifier = Modifier
                        .size(24.dp)
                        .clip(CircleShape)
                        .background(AeroshiColors.Slate1.copy(alpha = 0.65f))
                        .clickable { onValueChange("") },
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Lucide.X, "Clear", tint = AeroshiColors.TextMuted, modifier = Modifier.size(13.dp))
                }
            }
        }

        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF07090D).copy(alpha = 0.85f))
                .border(1.dp, AeroshiColors.SlateBorder.copy(alpha = 0.65f), RoundedCornerShape(10.dp))
                .padding(horizontal = 11.dp, vertical = 10.dp),
        ) {
            if (value.isEmpty()) {
                Text(placeholder, color = AeroshiColors.TextMuted.copy(alpha = 0.6f), fontSize = 12.sp)
            }
            BasicTextField(
                value = value,
                onValueChange = onValueChange,
                enabled = enabled,
                singleLine = true,
                textStyle = TextStyle(
                    fontFamily = IbmPlexSans,
                    color = AeroshiColors.TextPrimary,
                    fontSize = 12.sp,
                ),
                cursorBrush = SolidColor(AeroshiColors.TextActiveTab),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}

@Composable
private fun CustomDimensionsDialog(
    initialWidth: Int?,
    initialHeight: Int?,
    onApply: (Int?, Int?) -> Unit,
    onDismiss: () -> Unit,
) {
    var wText by remember { mutableStateOf(initialWidth?.toString().orEmpty()) }
    var hText by remember { mutableStateOf(initialHeight?.toString().orEmpty()) }
    val wVal = wText.toIntOrNull()?.takeIf { it > 0 }
    val hVal = hText.toIntOrNull()?.takeIf { it > 0 }
    val isOdd = (wVal != null && wVal % 2 != 0) || (hVal != null && hVal % 2 != 0)
    val canApply = (wVal != null && hVal != null) || (wText.isBlank() && hText.isBlank())

    val cardShape = RoundedCornerShape(22.dp)
    val cardFill = remember {
        Brush.verticalGradient(0f to Color(0xFF1B202B).copy(0.96f), 1f to Color(0xFF0A0C11).copy(0.98f))
    }

    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(remember { MutableInteractionSource() }, null) { onDismiss() }
                .padding(horizontal = 24.dp),
            contentAlignment = Alignment.Center,
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .widthIn(max = 360.dp)
                    .fauxGlassSurface(cardShape, cardFill, AeroshiColors.SlateBorderStrong.copy(0.72f), 0.28f, 0.10f)
                    .clip(cardShape)
                    .clickable(remember { MutableInteractionSource() }, null) {}
                    .padding(18.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text("Custom Dimensions", color = AeroshiColors.TextPrimary, fontSize = 15.5.sp, fontWeight = FontWeight.SemiBold)
                Text(
                    "Leave both blank to return to automatic scaling. Even values are recommended for YUV420P.",
                    color = AeroshiColors.TextMuted,
                    fontSize = 11.5.sp,
                    lineHeight = 15.sp,
                )

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    DimNumberField("Width (px)", wText, Modifier.weight(1f)) { wText = it.filter(Char::isDigit).take(5) }
                    DimNumberField("Height (px)", hText, Modifier.weight(1f)) { hText = it.filter(Char::isDigit).take(5) }
                }

                if (isOdd) {
                    Text(
                        "Warning: odd dimensions may fail on YUV420P encoders.",
                        color = Color(0xFFE5A93C),
                        fontSize = 11.sp,
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End),
                ) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .border(1.dp, AeroshiColors.SlateBorder, RoundedCornerShape(10.dp))
                            .clickable { onApply(null, null) }
                            .padding(horizontal = 12.dp, vertical = 8.dp),
                    ) {
                        Text("Clear", color = AeroshiColors.TextMuted, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(10.dp))
                            .background(if (canApply) Color(0xFF646B8E) else AeroshiColors.Slate1.copy(0.5f))
                            .clickable(enabled = canApply, role = Role.Button) {
                                if (wText.isBlank() && hText.isBlank()) onApply(null, null)
                                else onApply(wVal, hVal)
                            }
                            .padding(horizontal = 14.dp, vertical = 8.dp),
                    ) {
                        Text("Apply", color = Color.White, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
        }
    }
}

@Composable
private fun DimNumberField(label: String, value: String, modifier: Modifier = Modifier, onChange: (String) -> Unit) {
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(label, color = AeroshiColors.TextMuted, fontSize = 11.sp)
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(10.dp))
                .background(Color(0xFF07090D).copy(0.85f))
                .border(1.dp, AeroshiColors.SlateBorder.copy(0.65f), RoundedCornerShape(10.dp))
                .padding(horizontal = 11.dp, vertical = 10.dp),
        ) {
            BasicTextField(
                value = value,
                onValueChange = onChange,
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                textStyle = TextStyle(fontFamily = IbmPlexSans, color = AeroshiColors.TextPrimary, fontSize = 13.sp, fontFeatureSettings = "tnum"),
                cursorBrush = SolidColor(AeroshiColors.TextActiveTab),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }
}
