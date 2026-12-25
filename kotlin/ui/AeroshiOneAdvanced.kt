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
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.composables.icons.lucide.Activity
import com.composables.icons.lucide.ChevronDown
import com.composables.icons.lucide.ChevronUp
import com.composables.icons.lucide.Cpu
import com.composables.icons.lucide.Film
import com.composables.icons.lucide.Gauge
import com.composables.icons.lucide.Info
import com.composables.icons.lucide.Layers
import com.composables.icons.lucide.Lucide
import com.composables.icons.lucide.Palette
import com.composables.icons.lucide.Settings2
import com.composables.icons.lucide.SlidersHorizontal
import com.composables.icons.lucide.Zap
import com.scott.aeroshi.logics.AdvancedOption
import com.scott.aeroshi.logics.AdvancedOptions
import com.scott.aeroshi.logics.MAX_MANUAL_GOP
import com.scott.aeroshi.logics.OneGeneralState
import com.scott.aeroshi.logics.VideoCodecSpec
import com.scott.aeroshi.logics.VideoRateControlMode
import com.scott.aeroshi.logics.fmtF
import com.scott.aeroshi.logics.hasNonDefaultVideoAdvanced
import com.scott.aeroshi.presets.ALLOWED_H26X_LEVELS
import com.scott.aeroshi.presets.ColorSpace
import com.scott.aeroshi.presets.SvtAv1Advanced
import com.scott.aeroshi.presets.Vp9Advanced
import com.scott.aeroshi.presets.X264Advanced
import com.scott.aeroshi.presets.X265Advanced

private val NULLABLE_BOOL_OPTIONS: List<Pair<Boolean?, String>> = listOf(
    null to "Auto",
    true to "On",
    false to "Off",
)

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
    val adv = state.videoAdvanced
    val hasOverrides = hasNonDefaultVideoAdvanced(adv) || state.videoLevel != null

    val isSw = !state.videoCodec.isHw
    val isH264Sw = isSw && state.videoCodec == VideoCodecSpec.H264
    val isH265Sw = isSw && state.videoCodec == VideoCodecSpec.H265
    val isAv1Sw = isSw && state.videoCodec == VideoCodecSpec.AV1
    val isVp9Sw = isSw && state.videoCodec == VideoCodecSpec.VP9
    val showTuningCard = isH264Sw || isH265Sw || isAv1Sw || isVp9Sw

    val hasActiveCodecTuning = when {
        isH264Sw -> adv.x264 != X264Advanced()
        isH265Sw -> adv.x265 != X265Advanced()
        isAv1Sw -> adv.svtav1 != SvtAv1Advanced()
        isVp9Sw -> adv.vp9 != Vp9Advanced()
        else -> false
    }

    var showPixFmtSheet by remember { mutableStateOf(false) }
    var showLevelSheet by remember { mutableStateOf(false) }
    var showGopSheet by remember { mutableStateOf(false) }
    var showKeyintSheet by remember { mutableStateOf(false) }
    var showScaleAlgoSheet by remember { mutableStateOf(false) }
    var showColorSpaceSheet by remember { mutableStateOf(false) }
    var expandTuning by remember(state.videoCodec) { mutableStateOf(hasActiveCodecTuning) }

    val effectiveColorSpace = adv.filter.colorSpace
        ?: if (state.colorBt709) ColorSpace.BT709 else ColorSpace.KEEP
    val miChecked = state.useMinterpolate && state.targetFps != null && isSw
    val cfrChecked = state.fixCfrSetpts && !miChecked

    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 2.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "VIDEO ADVANCED",
                color = AeroshiColors.TextMuted,
                fontSize = 11.sp,
                fontWeight = FontWeight.SemiBold,
                letterSpacing = 1.2.sp,
            )

            if (!state.isVideoCopy && hasOverrides) {
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text(
                        text = "Modified",
                        color = AeroshiColors.TextActiveTab,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.Medium,
                    )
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
                            .clickable(enabled = controlsEnabled) {
                                state.resetVideoAdvanced()
                            }
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    )
                }
            }
        }

        if (state.isVideoCopy) {
            AdvMutedNoticeCard(
                text = "Stream copy keeps the original video bitstream untouched. Switch codec to edit advanced video options.",
                cardShape = cardShape,
                cardFill = cardFill,
            )
            return@Column
        }

        // Card 1: Core Stream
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

            if (isH264Sw || isH265Sw) {
                AdvInsetDivider(dividerColor)
                AeroshiSettingRow(
                    icon = Lucide.Gauge,
                    label = if (isH264Sw) "H.264 Level" else "H.265 Level",
                    value = state.videoLevel?.let { "Level $it" } ?: "Auto",
                    enabled = controlsEnabled,
                    onClick = { showLevelSheet = true },
                )
            }

            if (state.videoCodec.isHw) {
                AdvInsetDivider(dividerColor)
                AdvPillRow(
                    icon = Lucide.Activity,
                    label = "Bitrate Mode",
                    options = AdvancedOptions.MEDIACODEC_BITRATE_MODES,
                    selected = adv.mediacodec.bitrateMode
                        ?: if (state.rateControl == VideoRateControlMode.CBR) "cbr" else "vbr",
                    enabled = controlsEnabled,
                    },
                )
            }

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

            if (isSw && !isAv1Sw && state.gopSize != null) {
                AdvInsetDivider(dividerColor)
                AeroshiSettingRow(
                    icon = Lucide.Gauge,
                    label = "Min Keyint",
                    value = state.keyintMin?.let { "$it frames" } ?: "Auto",
                    enabled = controlsEnabled,
                    onClick = { showKeyintSheet = true },
                )
            }

            if (isH264Sw) {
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

        // Card 2: Scaling & Color
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = if (controlsEnabled) 1f else 0.48f }
                .fauxGlassSurface(cardShape, cardFill, AeroshiColors.SlateBorder, 0.16f, 0.08f)
                .clip(cardShape),
        ) {
            AeroshiSettingRow(
                icon = Lucide.Settings2,
                label = "Scale Algorithm",
                value = AdvancedOptions.formatScaleAlgoLabel(adv.filter.scaleAlgorithm),
                enabled = controlsEnabled,
                onClick = { showScaleAlgoSheet = true },
            )

            AdvInsetDivider(dividerColor)
            AdvToggleRow(
                icon = Lucide.SlidersHorizontal,
                label = "Accurate Rounding",
                subtitle = "Enable accurate_rnd during software scaling",
                checked = adv.filter.accurateRnd ?: true,
                enabled = controlsEnabled,
                onCheckedChange = { on ->
                    state.onUpdateVideoAdvanced { it.copy(filter = it.filter.copy(accurateRnd = on)) }
                },
            )

            AdvInsetDivider(dividerColor)
            AdvToggleRow(
                icon = Lucide.Palette,
                label = "Full Chroma Interpolation",
                subtitle = "Enable full_chroma_int for sharper color edges",
                checked = adv.filter.fullChromaInt ?: true,
                enabled = controlsEnabled,
                onCheckedChange = { on ->
                    state.onUpdateVideoAdvanced { it.copy(filter = it.filter.copy(fullChromaInt = on)) }
                },
            )

            AdvInsetDivider(dividerColor)
            AdvToggleRow(
                icon = Lucide.Layers,
                label = "Full Chroma Input",
                subtitle = "Enable full_chroma_inp when converting color planes",
                checked = adv.filter.fullChromaInp ?: true,
                enabled = controlsEnabled,
                onCheckedChange = { on ->
                    state.onUpdateVideoAdvanced { it.copy(filter = it.filter.copy(fullChromaInp = on)) }
                },
            )

            AdvInsetDivider(dividerColor)
            AeroshiSettingRow(
                icon = Lucide.Palette,
                label = "Color Space",
                value = AdvancedOptions.formatColorSpaceLabel(effectiveColorSpace),
                enabled = controlsEnabled,
                onClick = { showColorSpaceSheet = true },
            )

            AdvInsetDivider(dividerColor)
            AdvPillRow(
                icon = Lucide.SlidersHorizontal,
                label = "Color Range",
                options = AdvancedOptions.COLOR_RANGE_OPTIONS,
                selected = state.colorRange,
                enabled = controlsEnabled,
                onSelect = state::onSelectColorRange,
            )
        }

        // Card 3: Timing & Motion Interpolation
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .graphicsLayer { alpha = if (controlsEnabled) 1f else 0.48f }
                .fauxGlassSurface(cardShape, cardFill, AeroshiColors.SlateBorder, 0.16f, 0.08f)
                .clip(cardShape),
        ) {
            val minterpEnabled = controlsEnabled && isSw && state.targetFps != null && !state.fixCfrSetpts
            AdvToggleRow(
                icon = Lucide.Zap,
                label = "Motion Interpolation",
                subtitle = when {
                    !isSw -> "Software encoders only"
                    state.targetFps == null -> "Pick a target frame rate in General first"
                    state.fixCfrSetpts -> "Turn off Fix CFR Timestamps first"
                    else -> "Smooth frame generation via minterpolate"
                },
                checked = miChecked,
                enabled = minterpEnabled,
                onCheckedChange = { on ->
                    state.onMinterpolateToggle(on)
                    if (on && state.fixCfrSetpts) state.onFixCfrSetptsToggle(false)
                },
            )

            AnimatedVisibility(
                visible = miChecked,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                Column {
                    AdvInsetDivider(dividerColor)
                    AdvStackedPillBlock(
                        label = "Interpolation Mode (mi_mode)",
                        options = AdvancedOptions.MI_MODE_OPTIONS,
                        selected = adv.filter.miMode ?: "mci",
                        enabled = controlsEnabled,
                        onSelect = { v ->
                            state.onUpdateVideoAdvanced { it.copy(filter = it.filter.copy(miMode = v)) }
                        },
                    )
                    AdvInsetDivider(dividerColor)
                    AdvStackedPillBlock(
                        label = "Motion Compensation (mc_mode)",
                        options = AdvancedOptions.MC_MODE_OPTIONS,
                        selected = adv.filter.mcMode ?: "aobmc",
                        enabled = controlsEnabled,
                        onSelect = { v ->
                            state.onUpdateVideoAdvanced { it.copy(filter = it.filter.copy(mcMode = v)) }
                        },
                    )
                    AdvInsetDivider(dividerColor)
                    AdvStackedPillBlock(
                        label = "Motion Estimation (me_mode)",
                        options = AdvancedOptions.ME_MODE_OPTIONS,
                        selected = adv.filter.meMode ?: "bidir",
                        enabled = controlsEnabled,
                        onSelect = { v ->
                            state.onUpdateVideoAdvanced { it.copy(filter = it.filter.copy(meMode = v)) }
                        },
                    )
                    AdvInsetDivider(dividerColor)
                    AdvNullableToggleRow(
                        label = "Variable-Size BMC (vsbmc)",
                        selected = adv.filter.vsbmc,
                        enabled = controlsEnabled,
                        onSelect = { v ->
                            state.onUpdateVideoAdvanced { it.copy(filter = it.filter.copy(vsbmc = v)) }
                        },
                    )
                    AdvInsetDivider(dividerColor)
                    AdvStackedPillBlock(
                        label = "Scene Change Detect (scd)",
                        options = AdvancedOptions.SCD_OPTIONS,
                        selected = adv.filter.scd ?: "auto",
                        enabled = controlsEnabled,
                        onSelect = { v ->
                            state.onUpdateVideoAdvanced {
                                it.copy(filter = it.filter.copy(scd = if (v == "auto") null else v))
                            }
                        },
                    )
                }
            }

            AdvInsetDivider(dividerColor)

            AdvToggleRow(
                icon = Lucide.Activity,
                label = "Fix CFR Timestamps",
                subtitle = if (miChecked) {
                    "Already applied by Motion Interpolation"
                } else {
                    "Normalize VFR timing via setpts (requires source FPS)"
                },
                checked = cfrChecked,
                enabled = controlsEnabled && !miChecked,
                onCheckedChange = state::onFixCfrSetptsToggle,
            )
        }

        // Card 4: Codec Tuning (100% GUI — replaces manual text codec params)
        if (showTuningCard) {
            val tuningTitle = when (state.videoCodec) {
                VideoCodecSpec.H264 -> "x264 Encoder Tuning"
                VideoCodecSpec.H265 -> "x265 Encoder Tuning"
                VideoCodecSpec.AV1 -> "SVT-AV1 Encoder Tuning"
                VideoCodecSpec.VP9 -> "VP9 Encoder Tuning"
            }

            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer { alpha = if (controlsEnabled) 1f else 0.48f }
                    .fauxGlassSurface(cardShape, cardFill, AeroshiColors.SlateBorder, 0.16f, 0.08f)
                    .clip(cardShape),
            ) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(enabled = controlsEnabled) { expandTuning = !expandTuning }
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        AdvIconCircle(Lucide.Cpu)
                        Column {
                            Text(
                                text = tuningTitle,
                                color = AeroshiColors.TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                            )
                            Text(
                                text = if (hasActiveCodecTuning) "Custom GUI overrides active" else "Follows active tune profile",
                                color = if (hasActiveCodecTuning) AeroshiColors.TextActiveTab else AeroshiColors.TextMuted,
                                fontSize = 10.5.sp,
                            )
                        }
                    }
                    Icon(
                        imageVector = if (expandTuning) Lucide.ChevronUp else Lucide.ChevronDown,
                        contentDescription = null,
                        tint = AeroshiColors.TextMuted,
                        modifier = Modifier.size(16.dp),
                    )
                }

                AnimatedVisibility(
                    visible = expandTuning,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    when (state.videoCodec) {
                        VideoCodecSpec.H264 -> X264TuningPanel(
                            x = adv.x264,
                            enabled = controlsEnabled,
                            dividerColor = dividerColor,
                            onUpdate = { fn -> state.onUpdateVideoAdvanced { it.copy(x264 = fn(it.x264)) } },
                        )
                        VideoCodecSpec.H265 -> X265TuningPanel(
                            x = adv.x265,
                            enabled = controlsEnabled,
                            dividerColor = dividerColor,
                            onUpdate = { fn -> state.onUpdateVideoAdvanced { it.copy(x265 = fn(it.x265)) } },
                        )
                        VideoCodecSpec.AV1 -> SvtAv1TuningPanel(
                            s = adv.svtav1,
                            enabled = controlsEnabled,
                            dividerColor = dividerColor,
                            onUpdate = { fn -> state.onUpdateVideoAdvanced { it.copy(svtav1 = fn(it.svtav1)) } },
                        )
                        VideoCodecSpec.VP9 -> Vp9TuningPanel(
                            v = adv.vp9,
                            enabled = controlsEnabled,
                            dividerColor = dividerColor,
                            onUpdate = { fn -> state.onUpdateVideoAdvanced { it.copy(vp9 = fn(it.vp9)) } },
                        )
                    }
                }
            }
        }

        // Info lokasi opsi container / muxing
        AdvMutedNoticeCard(
            text = "Container & compatibility settings (HVC1 tag, MP4 movflags, metadata stripping, title) live in the Output tab.",
            cardShape = cardShape,
            cardFill = cardFill,
        )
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

    if (showLevelSheet) {
        val opts = listOf(SheetOption<String?>(null, "Auto", "Let encoder choose automatically")) +
            ALLOWED_H26X_LEVELS.map { SheetOption(it, "Level $it") }
        AeroshiOptionPopup(
            title = if (isH264Sw) "H.264 Level" else "H.265 Level",
            subtitle = "Higher levels allow higher resolution & frame rate",
            options = opts,
            selected = state.videoLevel,
            onSelect = state::onSelectVideoLevel,
            onDismiss = { showLevelSheet = false },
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

    if (showScaleAlgoSheet) {
        AeroshiOptionPopup(
            title = "Scale Algorithm",
            options = AdvancedOptions.SCALE_ALGO_OPTIONS.toSheetOptions(),
            selected = adv.filter.scaleAlgorithm ?: "spline",
            onSelect = { algo ->
                state.onUpdateVideoAdvanced {
                    it.copy(filter = it.filter.copy(scaleAlgorithm = if (algo == "spline") null else algo))
                }
            },
            onDismiss = { showScaleAlgoSheet = false },
        )
    }

    if (showColorSpaceSheet) {
        AeroshiOptionPopup(
            title = "Color Space",
            options = AdvancedOptions.COLOR_SPACE_OPTIONS.toSheetOptions(),
            selected = effectiveColorSpace,
            onSelect = { cs ->
                state.onUpdateVideoAdvanced { it.copy(filter = it.filter.copy(colorSpace = cs)) }
                state.onColorBt709Toggle(cs == ColorSpace.BT709)
            },
            onDismiss = { showColorSpaceSheet = false },
        )
    }
}

// --- Codec-specific pure GUI tuning panels ---

@Composable
private fun X264TuningPanel(
    x: X264Advanced,
    enabled: Boolean,
    dividerColor: Color,
    onUpdate: ((X264Advanced) -> X264Advanced) -> Unit,
) {
    var showBPyramid by remember { mutableStateOf(false) }
    var showDirect by remember { mutableStateOf(false) }
    var showPartitions by remember { mutableStateOf(false) }
    var showAqMode by remember { mutableStateOf(false) }
    var showMe by remember { mutableStateOf(false) }

    Column {
        AdvInsetDivider(dividerColor)
        AdvNullableIntSliderBlock("Ref Frames", x.refFrames, 4, 1..16, enabled = enabled) { v -> onUpdate { it.copy(refFrames = v) } }
        AdvInsetDivider(dividerColor)
        AdvNullableIntSliderBlock("B-Frames", x.bframes, 5, 0..16, enabled = enabled) { v -> onUpdate { it.copy(bframes = v) } }
        AdvInsetDivider(dividerColor)
        AdvNullableIntSliderBlock("B-Adapt", x.bAdapt, 2, 0..2, enabled = enabled) { v -> onUpdate { it.copy(bAdapt = v) } }
        AdvInsetDivider(dividerColor)
        AeroshiSettingRow(Lucide.Layers, "B-Pyramid", x.bPyramid?.uppercase() ?: "Auto", enabled) { showBPyramid = true }
        AdvInsetDivider(dividerColor)
        AeroshiSettingRow(Lucide.Activity, "Direct Mode", x.direct?.replaceFirstChar(Char::uppercase) ?: "Auto", enabled) { showDirect = true }
        AdvInsetDivider(dividerColor)
        AdvNullableIntSliderBlock("WeightP", x.weightp, 2, 0..2, enabled = enabled) { v -> onUpdate { it.copy(weightp = v) } }
        AdvInsetDivider(dividerColor)
        AdvNullableIntSliderBlock("RC Lookahead", x.rcLookahead, 40, 0..250, step = 5, enabled = enabled) { v -> onUpdate { it.copy(rcLookahead = v) } }
        AdvInsetDivider(dividerColor)
        AeroshiSettingRow(Lucide.Gauge, "AQ Mode", AdvancedOptions.formatAqModeLabel(VideoCodecSpec.H264, x.aqMode), enabled) { showAqMode = true }
        AdvInsetDivider(dividerColor)
        AdvNullableFloatSliderBlock("AQ Strength", x.aqStrength, 1.0f, 0.0f..3.0f, 0.1f, decimals = 2, enabled = enabled) { v -> onUpdate { it.copy(aqStrength = v) } }
        AdvInsetDivider(dividerColor)
        AdvNullableFloatSliderBlock("Psy-RD", x.psyRd, 1.0f, 0.0f..3.0f, 0.05f, decimals = 2, enabled = enabled) { v -> onUpdate { it.copy(psyRd = v) } }
        AdvInsetDivider(dividerColor)
        AdvNullableFloatSliderBlock("Psy-Trellis", x.psyTrellis, 0.0f, 0.0f..3.0f, 0.05f, decimals = 2, enabled = enabled) { v -> onUpdate { it.copy(psyTrellis = v) } }
        AdvInsetDivider(dividerColor)
        AdvNullableIntSliderBlock("Deblock Alpha", x.deblockAlpha, 0, -6..6, enabled = enabled) { v -> onUpdate { it.copy(deblockAlpha = v) } }
        AdvInsetDivider(dividerColor)
        AdvNullableIntSliderBlock("Deblock Beta", x.deblockBeta, 0, -6..6, enabled = enabled) { v -> onUpdate { it.copy(deblockBeta = v) } }
        AdvInsetDivider(dividerColor)
        AeroshiSettingRow(Lucide.Zap, "ME Method", x.me?.uppercase() ?: "Auto", enabled) { showMe = true }
        AdvInsetDivider(dividerColor)
        AdvNullableIntSliderBlock("ME Range", x.merange, 16, 4..64, step = 2, enabled = enabled) { v -> onUpdate { it.copy(merange = v) } }
        AdvInsetDivider(dividerColor)
        AdvNullableIntSliderBlock("SubME", x.subme, 7, 0..11, enabled = enabled) { v -> onUpdate { it.copy(subme = v) } }
        AdvInsetDivider(dividerColor)
        AdvNullableIntSliderBlock("Trellis", x.trellis, 1, 0..2, enabled = enabled) { v -> onUpdate { it.copy(trellis = v) } }
        AdvInsetDivider(dividerColor)
        AeroshiSettingRow(Lucide.Settings2, "Partitions", x.partitions?.replaceFirstChar(Char::uppercase) ?: "Auto", enabled) { showPartitions = true }
        AdvInsetDivider(dividerColor)
        AdvNullableToggleRow("WeightB", x.weightb, enabled) { v -> onUpdate { it.copy(weightb = v) } }
        AdvInsetDivider(dividerColor)
        AdvNullableToggleRow("Mixed Refs", x.mixedRefs, enabled) { v -> onUpdate { it.copy(mixedRefs = v) } }
        AdvInsetDivider(dividerColor)
        AdvNullableToggleRow("8×8 DCT", x.dct8x8, enabled) { v -> onUpdate { it.copy(dct8x8 = v) } }
        AdvInsetDivider(dividerColor)
        AdvNullableToggleRow("DCT Decimate", x.dctDecimate, enabled) { v -> onUpdate { it.copy(dctDecimate = v) } }
        AdvInsetDivider(dividerColor)
        AdvNullableToggleRow("Fast P-Skip", x.fastPskip, enabled) { v -> onUpdate { it.copy(fastPskip = v) } }
        AdvInsetDivider(dividerColor)
        AdvNullableToggleRow("Open GOP", x.openGop, enabled) { v -> onUpdate { it.copy(openGop = v) } }
    }

    if (showBPyramid) {
        AeroshiOptionPopup("B-Pyramid", options = AdvancedOptions.X264_BPYRAMID_OPTIONS.toSheetOptions(), selected = x.bPyramid, onSelect = { v -> onUpdate { it.copy(bPyramid = v) } }) { showBPyramid = false }
    }
    if (showDirect) {
        AeroshiOptionPopup("Direct Mode", options = AdvancedOptions.X264_DIRECT_OPTIONS.toSheetOptions(), selected = x.direct, onSelect = { v -> onUpdate { it.copy(direct = v) } }) { showDirect = false }
    }
    if (showPartitions) {
        AeroshiOptionPopup("Partitions", options = AdvancedOptions.X264_PARTITIONS_OPTIONS.toSheetOptions(), selected = x.partitions, onSelect = { v -> onUpdate { it.copy(partitions = v) } }) { showPartitions = false }
    }
    if (showAqMode) {
        AeroshiOptionPopup("x264 AQ Mode", options = AdvancedOptions.X264_AQ_MODE_OPTIONS.toSheetOptions(), selected = x.aqMode, onSelect = { v -> onUpdate { it.copy(aqMode = v) } }) { showAqMode = false }
    }
    if (showMe) {
        AeroshiOptionPopup("x264 ME Method", options = AdvancedOptions.X264_ME_OPTIONS.toSheetOptions(), selected = x.me, onSelect = { v -> onUpdate { it.copy(me = v) } }) { showMe = false }
    }
}

@Composable
private fun X265TuningPanel(
    x: X265Advanced,
    enabled: Boolean,
    dividerColor: Color,
    onUpdate: ((X265Advanced) -> X265Advanced) -> Unit,
) {
    var showAqMode by remember { mutableStateOf(false) }
    var showQgSize by remember { mutableStateOf(false) }
    var showMe by remember { mutableStateOf(false) }
    var showPools by remember { mutableStateOf(false) }

    Column {
        AdvInsetDivider(dividerColor)
        AdvNullableIntSliderBlock("Ref Frames", x.refFrames, 4, 1..16, enabled = enabled) { v -> onUpdate { it.copy(refFrames = v) } }
        AdvInsetDivider(dividerColor)
        AdvNullableIntSliderBlock("B-Frames", x.bframes, 4, 0..16, enabled = enabled) { v -> onUpdate { it.copy(bframes = v) } }
        AdvInsetDivider(dividerColor)
        AdvNullableIntSliderBlock("B-Adapt", x.bAdapt, 2, 0..2, enabled = enabled) { v -> onUpdate { it.copy(bAdapt = v) } }
        AdvInsetDivider(dividerColor)
        AdvNullableIntSliderBlock("RC Lookahead", x.rcLookahead, 40, 0..250, step = 5, enabled = enabled) { v -> onUpdate { it.copy(rcLookahead = v) } }
        AdvInsetDivider(dividerColor)
        AeroshiSettingRow(Lucide.Gauge, "AQ Mode", AdvancedOptions.formatAqModeLabel(VideoCodecSpec.H265, x.aqMode), enabled) { showAqMode = true }
        AdvInsetDivider(dividerColor)
        AdvNullableFloatSliderBlock("AQ Strength", x.aqStrength, 0.9f, 0.0f..3.0f, 0.1f, decimals = 2, enabled = enabled) { v -> onUpdate { it.copy(aqStrength = v) } }
        AdvInsetDivider(dividerColor)
        AeroshiSettingRow(Lucide.Layers, "QG Size", x.qgSize?.toString() ?: "Auto", enabled) { showQgSize = true }
        AdvInsetDivider(dividerColor)
        AdvNullableFloatSliderBlock("Psy-RD", x.psyRd, 1.5f, 0.0f..5.0f, 0.1f, decimals = 2, enabled = enabled) { v -> onUpdate { it.copy(psyRd = v) } }
        AdvInsetDivider(dividerColor)
        AdvNullableFloatSliderBlock("Psy-RDOQ", x.psyRdoq, 1.0f, 0.0f..50.0f, 0.5f, decimals = 1, enabled = enabled) { v -> onUpdate { it.copy(psyRdoq = v) } }
        AdvInsetDivider(dividerColor)
        AdvNullableIntSliderBlock("RDOQ Level", x.rdoqLevel, 2, 0..2, enabled = enabled) { v -> onUpdate { it.copy(rdoqLevel = v) } }
        AdvInsetDivider(dividerColor)
        AdvNullableIntSliderBlock("Deblock Alpha", x.deblockAlpha, -1, -6..6, enabled = enabled) { v -> onUpdate { it.copy(deblockAlpha = v) } }
        AdvInsetDivider(dividerColor)
        AdvNullableIntSliderBlock("Deblock Beta", x.deblockBeta, -1, -6..6, enabled = enabled) { v -> onUpdate { it.copy(deblockBeta = v) } }
        AdvInsetDivider(dividerColor)
        AeroshiSettingRow(Lucide.Zap, "ME Method", x.me?.uppercase() ?: "Auto", enabled) { showMe = true }
        AdvInsetDivider(dividerColor)
        AdvNullableIntSliderBlock("ME Range", x.merange, 24, 0..92, step = 4, enabled = enabled) { v -> onUpdate { it.copy(merange = v) } }
        AdvInsetDivider(dividerColor)
        AdvNullableIntSliderBlock("SubME", x.subme, 3, 0..7, enabled = enabled) { v -> onUpdate { it.copy(subme = v) } }
        AdvInsetDivider(dividerColor)
        AdvNullableIntSliderBlock("Limit Refs", x.limitRefs, 3, 0..3, enabled = enabled) { v -> onUpdate { it.copy(limitRefs = v) } }
        AdvInsetDivider(dividerColor)
        AdvNullableIntSliderBlock("R-Skip", x.rskip, 1, 0..2, enabled = enabled) { v -> onUpdate { it.copy(rskip = v) } }
        AdvInsetDivider(dividerColor)
        AdvNullableIntSliderBlock("Frame Threads", x.frameThreads, 0, 0..16, enabled = enabled) { v -> onUpdate { it.copy(frameThreads = v) } }
        AdvInsetDivider(dividerColor)
        AeroshiSettingRow(Lucide.Cpu, "Thread Pools", x.pools ?: "Auto", enabled) { showPools = true }
        AdvInsetDivider(dividerColor)
        AdvNullableToggleRow("SAO Filter", x.sao, enabled) { v -> onUpdate { it.copy(sao = v) } }
        AdvInsetDivider(dividerColor)
        AdvNullableToggleRow("Strong Intra Smoothing", x.strongIntraSmoothing, enabled) { v -> onUpdate { it.copy(strongIntraSmoothing = v) } }
        AdvInsetDivider(dividerColor)
        AdvNullableToggleRow("Transform Skip (tskip)", x.tskip, enabled) { v -> onUpdate { it.copy(tskip = v) } }
        AdvInsetDivider(dividerColor)
        AdvNullableToggleRow("Early Skip", x.earlySkip, enabled) { v -> onUpdate { it.copy(earlySkip = v) } }
        AdvInsetDivider(dividerColor)
        AdvNullableToggleRow("Fast Intra", x.fastIntra, enabled) { v -> onUpdate { it.copy(fastIntra = v) } }
        AdvInsetDivider(dividerColor)
        AdvNullableToggleRow("Limit Modes", x.limitModes, enabled) { v -> onUpdate { it.copy(limitModes = v) } }
        AdvInsetDivider(dividerColor)
        AdvNullableToggleRow("Wavefront Parallel (WPP)", x.wpp, enabled) { v -> onUpdate { it.copy(wpp = v) } }
        AdvInsetDivider(dividerColor)
        AdvNullableToggleRow("Open GOP", x.openGop, enabled) { v -> onUpdate { it.copy(openGop = v) } }
    }

    if (showAqMode) {
        AeroshiOptionPopup("x265 AQ Mode", options = AdvancedOptions.X265_AQ_MODE_OPTIONS.toSheetOptions(), selected = x.aqMode, onSelect = { v -> onUpdate { it.copy(aqMode = v) } }) { showAqMode = false }
    }
    if (showQgSize) {
        AeroshiOptionPopup("QG Size", options = AdvancedOptions.X265_QG_SIZE_OPTIONS.toSheetOptions(), selected = x.qgSize, onSelect = { v -> onUpdate { it.copy(qgSize = v) } }) { showQgSize = false }
    }
    if (showMe) {
        AeroshiOptionPopup("x265 ME Method", options = AdvancedOptions.X265_ME_OPTIONS.toSheetOptions(), selected = x.me, onSelect = { v -> onUpdate { it.copy(me = v) } }) { showMe = false }
    }
    if (showPools) {
        AeroshiOptionPopup("Thread Pools", options = AdvancedOptions.X265_POOLS_OPTIONS.toSheetOptions(), selected = x.pools, onSelect = { v -> onUpdate { it.copy(pools = v) } }) { showPools = false }
    }
}

@Composable
private fun SvtAv1TuningPanel(
    s: SvtAv1Advanced,
    enabled: Boolean,
    dividerColor: Color,
    onUpdate: ((SvtAv1Advanced) -> SvtAv1Advanced) -> Unit,
) {
    Column {
        AdvInsetDivider(dividerColor)
        AdvStackedPillBlock("Tune Target", AdvancedOptions.SVT_TUNE_OPTIONS, s.tune, enabled) { v -> onUpdate { it.copy(tune = v) } }
        AdvInsetDivider(dividerColor)
        AdvNullableIntSliderBlock("Lookahead", s.lookahead, 30, 0..120, step = 5, enabled = enabled) { v -> onUpdate { it.copy(lookahead = v) } }
        AdvInsetDivider(dividerColor)
        AdvStackedPillBlock("Fast Decode", AdvancedOptions.SVT_FAST_DECODE_OPTIONS, s.fastDecode, enabled) { v -> onUpdate { it.copy(fastDecode = v) } }
        AdvInsetDivider(dividerColor)
        AdvStackedPillBlock("Screen Content Mode (SCM)", AdvancedOptions.SVT_SCM_OPTIONS, s.scm, enabled) { v -> onUpdate { it.copy(scm = v) } }
        AdvInsetDivider(dividerColor)
        AdvNullableToggleRow("Enable QM", s.enableQm, enabled) { v -> onUpdate { it.copy(enableQm = v) } }
        AdvInsetDivider(dividerColor)
        AdvNullableIntSliderBlock("QM Min", s.qmMin, 4, 0..15, enabled = enabled) { v ->
            onUpdate {
                val safeMax = if (v != null && it.qmMax != null && it.qmMax!! < v) v else it.qmMax
                it.copy(qmMin = v, qmMax = safeMax)
            }
        }
        AdvInsetDivider(dividerColor)
        AdvNullableIntSliderBlock("QM Max", s.qmMax, 15, 0..15, enabled = enabled) { v ->
            onUpdate {
                val safeMin = if (v != null && it.qmMin != null && it.qmMin!! > v) v else it.qmMin
                it.copy(qmMin = safeMin, qmMax = v)
            }
        }
        AdvInsetDivider(dividerColor)
        AdvNullableIntSliderBlock("Film Grain", s.filmGrain, 0, 0..50, enabled = enabled) { v -> onUpdate { it.copy(filmGrain = v) } }
        AdvInsetDivider(dividerColor)
        AdvNullableToggleRow("Film Grain Denoise", s.filmGrainDenoise, enabled) { v -> onUpdate { it.copy(filmGrainDenoise = v) } }
        AdvInsetDivider(dividerColor)
        AdvNullableToggleRow("Enable Overlays", s.enableOverlays, enabled) { v -> onUpdate { it.copy(enableOverlays = v) } }
        AdvInsetDivider(dividerColor)
        AdvNullableToggleRow("Scene Change Detect (SCD)", s.scd, enabled) { v -> onUpdate { it.copy(scd = v) } }
        AdvInsetDivider(dividerColor)
        AdvNullableToggleRow("Temporal Filter (TF)", s.enableTf, enabled) { v -> onUpdate { it.copy(enableTf = v) } }
        AdvInsetDivider(dividerColor)
        AdvNullableToggleRow("Deblocking Loop Filter (DLF)", s.enableDlf, enabled) { v -> onUpdate { it.copy(enableDlf = v) } }
        AdvInsetDivider(dividerColor)
        AdvNullableToggleRow("Loop Restoration", s.enableRestoration, enabled) { v -> onUpdate { it.copy(enableRestoration = v) } }
        AdvInsetDivider(dividerColor)
        AdvNullableToggleRow("CDEF Filter", s.enableCdef, enabled) { v -> onUpdate { it.copy(enableCdef = v) } }
    }
}

@Composable
private fun Vp9TuningPanel(
    v: Vp9Advanced,
    enabled: Boolean,
    dividerColor: Color,
    onUpdate: ((Vp9Advanced) -> Vp9Advanced) -> Unit,
) {
    var showAqMode by remember { mutableStateOf(false) }

    Column {
        AdvInsetDivider(dividerColor)
        AdvStackedPillBlock("Tune Content", AdvancedOptions.VP9_TUNE_CONTENT_OPTIONS, v.tuneContent, enabled) { tc -> onUpdate { it.copy(tuneContent = tc) } }
        AdvInsetDivider(dividerColor)
        AeroshiSettingRow(Lucide.Gauge, "AQ Mode", AdvancedOptions.formatAqModeLabel(VideoCodecSpec.VP9, v.aqMode), enabled) { showAqMode = true }
        AdvInsetDivider(dividerColor)
        AdvNullableIntSliderBlock("Lag in Frames", v.lagInFrames, 16, 0..25, enabled = enabled) { n -> onUpdate { it.copy(lagInFrames = n) } }
        AdvInsetDivider(dividerColor)
        AdvNullableIntSliderBlock("ARNR Max Frames", v.arnrMaxframes, 5, 0..15, enabled = enabled) { n -> onUpdate { it.copy(arnrMaxframes = n) } }
        AdvInsetDivider(dividerColor)
        AdvNullableIntSliderBlock("ARNR Strength", v.arnrStrength, 3, 0..6, enabled = enabled) { n -> onUpdate { it.copy(arnrStrength = n) } }
        AdvInsetDivider(dividerColor)
        AdvNullableIntSliderBlock("Sharpness", v.sharpness, 0, 0..7, enabled = enabled) { n -> onUpdate { it.copy(sharpness = n) } }
        AdvInsetDivider(dividerColor)
        AdvNullableIntSliderBlock("Threads", v.threads, 0, 0..16, enabled = enabled) { n -> onUpdate { it.copy(threads = n) } }
        AdvInsetDivider(dividerColor)
        AdvNullableIntSliderBlock("Tile Columns", v.tileColumns, 2, 0..6, enabled = enabled) { n -> onUpdate { it.copy(tileColumns = n) } }
        AdvInsetDivider(dividerColor)
        AdvNullableIntSliderBlock("Tile Rows", v.tileRows, 0, 0..2, enabled = enabled) { n -> onUpdate { it.copy(tileRows = n) } }
        AdvInsetDivider(dividerColor)
        AdvNullableToggleRow("Auto Alt-Ref", v.autoAltRef, enabled) { b -> onUpdate { it.copy(autoAltRef = b) } }
        AdvInsetDivider(dividerColor)
        AdvNullableToggleRow("Enable TPL", v.enableTpl, enabled) { b -> onUpdate { it.copy(enableTpl = b) } }
        AdvInsetDivider(dividerColor)
        AdvNullableToggleRow("Row-MT", v.rowMt, enabled) { b -> onUpdate { it.copy(rowMt = b) } }
        AdvInsetDivider(dividerColor)
        AdvNullableToggleRow("Frame Parallel", v.frameParallel, enabled) { b -> onUpdate { it.copy(frameParallel = b) } }
    }

    if (showAqMode) {
        AeroshiOptionPopup("VP9 AQ Mode", options = AdvancedOptions.VP9_AQ_MODE_OPTIONS.toSheetOptions(), selected = v.aqMode, onSelect = { n -> onUpdate { it.copy(aqMode = n) } }) { showAqMode = false }
    }
}

// --- Komponen internal ringan khusus tab Advanced ---

private fun <T> List<AdvancedOption<T>>.toSheetOptions(): List<SheetOption<T>> =
    map { SheetOption(it.value, it.label, it.subtitle, it.badge, it.enabled) }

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
            modifier = Modifier
                .weight(1f)
                .padding(end = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AdvIconCircle(icon)
            Column(verticalArrangement = Arrangement.spacedBy(1.dp)) {
                Text(
                    label,
                    color = AeroshiColors.TextPrimary,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!subtitle.isNullOrBlank()) {
                    Text(
                        subtitle,
                        color = AeroshiColors.TextMuted,
                        fontSize = 10.5.sp,
                        lineHeight = 13.sp,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
        AeroshiGlassToggle(checked = checked, enabled = enabled, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun <T> AdvPillRow(
    icon: ImageVector,
    label: String,
    options: List<Pair<T, String>>,
    selected: T,
    enabled: Boolean,
    onSelect: (T) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Row(
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            AdvIconCircle(icon)
            Text(
                text = label,
                color = AeroshiColors.TextPrimary,
                fontSize = 13.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        AeroshiPillSelector(
            options = options,
            selected = selected,
            enabled = enabled,
            onSelect = onSelect,
        )
    }
}

@Composable
private fun <T> AdvStackedPillBlock(
    label: String,
    options: List<Pair<T, String>>,
    selected: T,
    enabled: Boolean,
    onSelect: (T) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            text = label,
            color = AeroshiColors.TextPrimary,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
        )
        AeroshiPillSelector(
            options = options,
            selected = selected,
            enabled = enabled,
            onSelect = onSelect,
        )
    }
}

@Composable
private fun AdvNullableToggleRow(
    label: String,
    selected: Boolean?,
    enabled: Boolean,
    onSelect: (Boolean?) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            color = AeroshiColors.TextPrimary,
            fontSize = 12.5.sp,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier
                .weight(1f)
                .padding(end = 8.dp),
        )
        AeroshiPillSelector(
            options = NULLABLE_BOOL_OPTIONS,
            selected = selected,
            enabled = enabled,
            onSelect = onSelect,
        )
    }
}

@Composable
private fun AdvNullableIntSliderBlock(
    label: String,
    value: Int?,
    defaultValue: Int,
    valueRange: IntRange,
    step: Int = 1,
    enabled: Boolean,
    onValueChange: (Int?) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                color = AeroshiColors.TextPrimary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = value?.toString() ?: "Auto",
                    color = if (value != null) AeroshiColors.TextActiveTab else AeroshiColors.TextMuted,
                    style = TextStyle(
                        fontFamily = IbmPlexSans,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                    ),
                )
                OverrideChip(
                    isOverridden = value != null,
                    enabled = enabled,
                    onClick = { onValueChange(if (value != null) null else defaultValue) },
                )
            }
        }
        if (value != null) {
            AeroshiGlassSlider(
                value = value,
                valueRange = valueRange,
                step = step,
                enabled = enabled,
                onValueChange = { onValueChange(it) },
            )
        }
    }
}

@Composable
private fun AdvNullableFloatSliderBlock(
    label: String,
    value: Float?,
    defaultValue: Float,
    valueRange: ClosedFloatingPointRange<Float>,
    step: Float,
    decimals: Int = 2,
    enabled: Boolean,
    onValueChange: (Float?) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 14.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label,
                color = AeroshiColors.TextPrimary,
                fontSize = 12.5.sp,
                fontWeight = FontWeight.Medium,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    text = value?.let { fmtF(it, decimals) } ?: "Auto",
                    color = if (value != null) AeroshiColors.TextActiveTab else AeroshiColors.TextMuted,
                    style = TextStyle(
                        fontFamily = IbmPlexSans,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFeatureSettings = "tnum",
                    ),
                )
                OverrideChip(
                    isOverridden = value != null,
                    enabled = enabled,
                    onClick = { onValueChange(if (value != null) null else defaultValue) },
                )
            }
        }
        if (value != null) {
            AeroshiGlassSlider(
                value = value,
                valueRange = valueRange,
                step = step,
                enabled = enabled,
                onValueChange = { onValueChange(it) },
            )
        }
    }
}

@Composable
private fun OverrideChip(
    isOverridden: Boolean,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    Text(
        text = if (isOverridden) "Auto" else "Set",
        color = if (enabled) AeroshiColors.TextActiveTab else AeroshiColors.TextMuted.copy(alpha = 0.4f),
        fontSize = 10.5.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .border(
                1.dp,
                if (enabled) AeroshiColors.SlateBorder else AeroshiColors.SlateBorder.copy(alpha = 0.35f),
                RoundedCornerShape(6.dp),
            )
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 7.dp, vertical = 2.dp),
    )
}
