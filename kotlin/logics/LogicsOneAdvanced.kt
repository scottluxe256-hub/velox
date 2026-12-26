package com.scott.aeroshi.logics

import androidx.compose.runtime.*
import com.scott.aeroshi.presets.*
import java.util.Locale

enum class AdvMeOption(val key: String, val label: String) {
    DIA("dia", "Diamond (dia)"),
    HEX("hex", "Hexagon (hex)"),
    UMH("umh", "Uneven Multi-Hex (umh)"),
    STAR("star", "Star (star)"),
    SEA("sea", "Exhaustive (sea)"),
}

enum class AdvRdoqPreset(val key: String, val label: String, val level: Int, val psyRdoq: Double) {
    OFF("off", "Off", 0, 0.0),
    BALANCED("balanced", "Balanced (L1 · 1.0)", 1, 1.0),
    DETAIL("detail", "Detail (L2 · 1.0)", 2, 1.0),
    SHARP("sharp", "Sharp (L2 · 2.0)", 2, 2.0),
    STRONG("strong", "Strong (L2 · 4.0)", 2, 4.0),
}

enum class AdvAqModeOption(val id: Int, val label: String) {
    OFF(0, "0 · Off"),
    VARIANCE(1, "1 · Variance"),
    AUTO_VARIANCE(2, "2 · Auto-Variance"),
    BIAS_DARK(3, "3 · Auto + Dark Bias"),
    EDGE(4, "4 · Auto + Edge Bias"),
}

enum class AdvSvtTuneOption(val id: Int, val label: String) {
    VQ(0, "0 · Subjective (VQ)"),
    PSNR(1, "1 · Objective (PSNR)"),
    SSIM(2, "2 · SSIM"),
}

enum class AdvVp9TuneOption(val key: String, val label: String) {
    DEFAULT("default", "Default"),
    SCREEN("screen", "Screen"),
    FILM("film", "Film"),
}

enum class AdvVp9AqModeOption(val id: Int, val label: String) {
    OFF(0, "0 · Off"),
    VARIANCE(1, "1 · Variance"),
    COMPLEXITY(2, "2 · Complexity"),
    CYCLIC(3, "3 · Cyclic Refresh"),
}

@Stable
class OneAdvancedState(
    private val generalState: OneGeneralState,
) {
    val activeCodec: VideoCodecSpec get() = generalState.videoCodec
    val isX264: Boolean get() = activeCodec == VideoCodecSpec.H264
    val isX265: Boolean get() = activeCodec == VideoCodecSpec.H265
    val isAv1: Boolean get() = activeCodec == VideoCodecSpec.AV1
    val isVp9: Boolean get() = activeCodec == VideoCodecSpec.VP9
    val isHwOrCopy: Boolean get() = activeCodec.isHw || activeCodec.isCopy
    val controlsEnabled: Boolean get() = generalState.controlsEnabled && !isHwOrCopy

    // Card 1: GOP & Motion
    var gopSize by mutableStateOf<Int?>(null)
        private set
    var me by mutableStateOf(Me.HEX)
        private set

    // Card 2: Frame & Rate Control
    var refFrames by mutableIntStateOf(4)
        private set
    var bframes by mutableIntStateOf(4)
        private set
    var rcLookahead by mutableIntStateOf(40)
        private set
    var qcomp by mutableFloatStateOf(0.60f)
        private set
    var mbCuTree by mutableStateOf(true)
        private set
    var openGop by mutableStateOf(false)
        private set

    // Card 3: Psycho-Visual & Deblock
    var aqMode by mutableIntStateOf(2)
        private set
    var aqStrength by mutableFloatStateOf(1.0f)
        private set
    var deblockEnabled by mutableStateOf(true)
        private set
    var deblockAlpha by mutableIntStateOf(-1)
        private set
    var deblockBeta by mutableIntStateOf(-1)
        private set
    var psyRd by mutableFloatStateOf(2.0f)
        private set
    var psyTrellis by mutableFloatStateOf(0.0f)
        private set
    var rdoqPreset by mutableStateOf(AdvRdoqPreset.BALANCED)
        private set
    var psyRdoq by mutableFloatStateOf(1.0f)
        private set

    // Card 4: Codec-Specific (x265)
    var sao by mutableStateOf(false)
        private set
    var strongIntraSmoothing by mutableStateOf(false)
        private set

    // Card 4: Codec-Specific (SVT-AV1)
    var svtTune by mutableIntStateOf(0)
        private set
    var svtLookahead by mutableIntStateOf(33)
        private set
    var enableQm by mutableStateOf(true)
        private set
    var qmMin by mutableIntStateOf(0)
        private set
    var qmMax by mutableIntStateOf(15)
        private set
    var filmGrain by mutableIntStateOf(0)
        private set
    var filmGrainDenoise by mutableStateOf(false)
        private set
    var enableVarianceBoost by mutableStateOf(false)
        private set
    var varianceBoostStrength by mutableIntStateOf(2)
        private set
    var svtSharpness by mutableIntStateOf(0)
        private set

    // Card 4: Codec-Specific (VP9)
    var vp9Tune by mutableStateOf(Vp9Tune.DEFAULT)
        private set
    var vp9AqMode by mutableIntStateOf(0)
        private set
    var autoAltRef by mutableStateOf(true)
        private set
    var isRealtime by mutableStateOf(false)
        private set

    // Card 5: Custom Params
    var customParams by mutableStateOf("")
        private set

    val gopChipOptions: List<Int?> = listOf(null, 30, 60, 120, 240)

    val availableMeOptions: List<AdvMeOption>
        get() = when {
            isX264 -> listOf(AdvMeOption.DIA, AdvMeOption.HEX, AdvMeOption.UMH)
            isX265 -> AdvMeOption.entries
            else -> emptyList()
        }

    val availableAqModes: List<AdvAqModeOption>
        get() = when {
            isX264 -> AdvAqModeOption.entries.filter { it.id <= 3 }
            isX265 -> AdvAqModeOption.entries
            else -> emptyList()
        }

    private fun markModified() {
        generalState.markCustomIfNeeded()
    }

    fun onSelectGop(value: Int?) {
        gopSize = value
        markModified()
    }

    fun onSelectMe(option: AdvMeOption) {
        me = when (option) {
            AdvMeOption.DIA -> Me.DIA
            AdvMeOption.HEX -> Me.HEX
            AdvMeOption.UMH -> Me.UMH
            AdvMeOption.STAR -> Me.STAR
            AdvMeOption.SEA -> Me.SEA
        }
        markModified()
    }

    fun onRefFramesChange(v: Int) { refFrames = v.coerceIn(1, 8); markModified() }
    fun onBframesChange(v: Int) { bframes = v.coerceIn(0, 8); markModified() }
    fun onRcLookaheadChange(v: Int) { rcLookahead = v.coerceIn(0, 120); markModified() }
    fun onQcompStepChange(step: Int) { qcomp = (step.coerceIn(0, 100) / 100f); markModified() }
    fun onMbCuTreeToggle(v: Boolean) { mbCuTree = v; markModified() }
    fun onOpenGopToggle(v: Boolean) { openGop = v; markModified() }

    fun onSelectAqMode(id: Int) { aqMode = id; markModified() }
    fun onAqStrengthStepChange(step: Int) { aqStrength = (step.coerceIn(0, 30) / 10f); markModified() }
    fun onDeblockToggle(v: Boolean) { deblockEnabled = v; markModified() }
    fun onDeblockAlphaChange(v: Int) { deblockAlpha = v.coerceIn(-6, 6); markModified() }
    fun onDeblockBetaChange(v: Int) { deblockBeta = v.coerceIn(-6, 6); markModified() }
    fun onPsyRdStepChange(step: Int) { psyRd = (step.coerceIn(0, 50) / 10f); markModified() }
    fun onPsyTrellisStepChange(step: Int) { psyTrellis = (step.coerceIn(0, 20) / 10f); markModified() }
    fun onSelectRdoqPreset(preset: AdvRdoqPreset) {
        rdoqPreset = preset
        psyRdoq = preset.psyRdoq.toFloat()
        markModified()
    }
    fun onPsyRdoqStepChange(step: Int) { psyRdoq = (step.coerceIn(0, 50) / 10f); markModified() }

    fun onSaoToggle(v: Boolean) { sao = v; markModified() }
    fun onStrongIntraSmoothingToggle(v: Boolean) { strongIntraSmoothing = v; markModified() }

    fun onSelectSvtTune(id: Int) { svtTune = id; markModified() }
    fun onSvtLookaheadChange(v: Int) { svtLookahead = v.coerceIn(0, 120); markModified() }
    fun onEnableQmToggle(v: Boolean) { enableQm = v; markModified() }
    fun onQmMinChange(v: Int) { qmMin = v.coerceIn(0, qmMax); markModified() }
    fun onQmMaxChange(v: Int) { qmMax = v.coerceIn(qmMin, 15); markModified() }
    fun onFilmGrainChange(v: Int) { filmGrain = v.coerceIn(0, 50); markModified() }
    fun onFilmGrainDenoiseToggle(v: Boolean) { filmGrainDenoise = v; markModified() }
    fun onEnableVarianceBoostToggle(v: Boolean) { enableVarianceBoost = v; markModified() }
    fun onVarianceBoostStrengthChange(v: Int) { varianceBoostStrength = v.coerceIn(1, 4); markModified() }
    fun onSvtSharpnessChange(v: Int) { svtSharpness = v.coerceIn(-7, 7); markModified() }

    fun onSelectVp9Tune(tune: Vp9Tune) { vp9Tune = tune; markModified() }
    fun onSelectVp9AqMode(id: Int) { vp9AqMode = id; markModified() }
    fun onAutoAltRefToggle(v: Boolean) { autoAltRef = v; markModified() }
    fun onRealtimeToggle(v: Boolean) { isRealtime = v; markModified() }

    fun onCustomParamsChange(raw: String) {
        customParams = raw
        markModified()
    }

    fun applyPresetDefaults(presetId: String, presetGopSize: Int? = null) {
        gopSize = presetGopSize
        when (presetId.lowercase(Locale.ROOT)) {
            "anime" -> {
                refFrames = 6; bframes = 6; rcLookahead = 60; qcomp = 0.65f
                mbCuTree = true; openGop = false; aqMode = 3; aqStrength = 0.8f
                deblockEnabled = true; deblockAlpha = -1; deblockBeta = -1
                psyRd = 1.5f; psyTrellis = 0.0f; rdoqPreset = AdvRdoqPreset.DETAIL; psyRdoq = 1.0f
                sao = false; strongIntraSmoothing = false; svtTune = 0; svtLookahead = 45
                enableQm = true; qmMin = 0; qmMax = 15; filmGrain = 0; filmGrainDenoise = false
                enableVarianceBoost = false; svtSharpness = 0; vp9Tune = Vp9Tune.DEFAULT; vp9AqMode = 1
                autoAltRef = true; isRealtime = false; customParams = ""
            }
            "fast" -> {
                refFrames = 2; bframes = 2; rcLookahead = 15; qcomp = 0.60f
                mbCuTree = true; openGop = false; aqMode = 2; aqStrength = 1.0f
                deblockEnabled = true; deblockAlpha = 0; deblockBeta = 0
                psyRd = 1.5f; psyTrellis = 0.0f; rdoqPreset = AdvRdoqPreset.OFF; psyRdoq = 0.0f
                sao = true; strongIntraSmoothing = true; svtTune = 0; svtLookahead = 16
                enableQm = false; filmGrain = 0; filmGrainDenoise = false
                enableVarianceBoost = false; svtSharpness = 0; vp9Tune = Vp9Tune.DEFAULT; vp9AqMode = 1
                autoAltRef = false; isRealtime = true; customParams = ""
            }
            else -> {
                refFrames = 4; bframes = 4; rcLookahead = 40; qcomp = 0.60f
                mbCuTree = true; openGop = false; aqMode = 2; aqStrength = 1.0f
                deblockEnabled = true; deblockAlpha = -1; deblockBeta = -1
                psyRd = 2.0f; psyTrellis = 0.0f; rdoqPreset = AdvRdoqPreset.BALANCED; psyRdoq = 1.0f
                sao = false; strongIntraSmoothing = false; svtTune = 0; svtLookahead = 33
                enableQm = true; qmMin = 0; qmMax = 15; filmGrain = 0; filmGrainDenoise = false
                enableVarianceBoost = false; svtSharpness = 0; vp9Tune = Vp9Tune.DEFAULT; vp9AqMode = 0
                autoAltRef = true; isRealtime = false; customParams = ""
            }
        }
    }

    /** keyintMin otomatis di balik layar mengikuti gopSize. */
    private fun resolveAutoKeyintMin(): Int? = gopSize?.let { (it / 2).coerceAtLeast(1) }

    fun applyToVideoParams(base: VideoParams = VideoParams()): VideoParams = base.apply {
        gopSize = this@OneAdvancedState.gopSize
        keyintMin = resolveAutoKeyintMin()
        me = this@OneAdvancedState.me
        refFrames = this@OneAdvancedState.refFrames
        bframes = this@OneAdvancedState.bframes
        rcLookahead = this@OneAdvancedState.rcLookahead
        qcomp = this@OneAdvancedState.qcomp.toDouble()
        mbCuTree = this@OneAdvancedState.mbCuTree
        openGop = this@OneAdvancedState.openGop
        aqMode = this@OneAdvancedState.aqMode
        aqStrength = this@OneAdvancedState.aqStrength.toDouble()
        deblock = if (deblockEnabled) Deblock(deblockAlpha, deblockBeta) else null
        psyRd = this@OneAdvancedState.psyRd.toDouble()
        psyTrellis = if (isX264) this@OneAdvancedState.psyTrellis.toDouble() else null
        rdoq = if (isX265 && rdoqPreset.level > 0) Rdoq(rdoqPreset.level, psyRdoq.toDouble()) else null
        sao = this@OneAdvancedState.sao
        strongIntraSmoothing = this@OneAdvancedState.strongIntraSmoothing
        svtTune = this@OneAdvancedState.svtTune
        svtLookahead = this@OneAdvancedState.svtLookahead
        enableQm = this@OneAdvancedState.enableQm
        qmMin = this@OneAdvancedState.qmMin
        qmMax = this@OneAdvancedState.qmMax
        filmGrain = this@OneAdvancedState.filmGrain
        filmGrainDenoise = this@OneAdvancedState.filmGrainDenoise
        enableVarianceBoost = this@OneAdvancedState.enableVarianceBoost
        varianceBoostStrength = this@OneAdvancedState.varianceBoostStrength
        svtSharpness = this@OneAdvancedState.svtSharpness
        vp9Tune = this@OneAdvancedState.vp9Tune
        vp9AqMode = this@OneAdvancedState.vp9AqMode
        autoAltRef = this@OneAdvancedState.autoAltRef
        isRealtime = this@OneAdvancedState.isRealtime
        customParams = this@OneAdvancedState.customParams.trim()
    }.normalize()
}
