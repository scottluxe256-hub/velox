package com.scott.aeroshi.logics

import androidx.compose.runtime.*
import com.scott.aeroshi.presets.*
import org.json.JSONObject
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

data class AdvancedPresetSnapshot(
    val presetId: String = "signature",
    val isCustom: Boolean = false,
    val gopSize: Int? = null,
    val meKey: String = "hex",
    val refFrames: Int = 4,
    val bframes: Int = 4,
    val rcLookahead: Int = 40,
    val qcomp: Float = 0.60f,
    val mbCuTree: Boolean = true,
    val openGop: Boolean = false,
    val aqMode: Int = 2,
    val aqStrength: Float = 1.0f,
    val deblockEnabled: Boolean = true,
    val deblockAlpha: Int = -1,
    val deblockBeta: Int = -1,
    val psyRd: Float = 2.0f,
    val psyTrellis: Float = 0.0f,
    val rdoqKey: String = "balanced",
    val psyRdoq: Float = 1.0f,
    val sao: Boolean = false,
    val strongIntraSmoothing: Boolean = false,
    val svtTune: Int = 0,
    val svtLookahead: Int = 33,
    val enableQm: Boolean = true,
    val qmMin: Int = 0,
    val qmMax: Int = 15,
    val filmGrain: Int = 0,
    val filmGrainDenoise: Boolean = false,
    val enableVarianceBoost: Boolean = false,
    val varianceBoostStrength: Int = 2,
    val svtSharpness: Int = 0,
    val vp9TuneKey: String = "default",
    val vp9AqMode: Int = 0,
    val autoAltRef: Boolean = true,
    val isRealtime: Boolean = false,
    val customParams: String = "",
) {
    fun toJson(): String = JSONObject().apply {
        put("presetId", presetId)
        put("isCustom", isCustom)
        put("gopSize", gopSize ?: JSONObject.NULL)
        put("meKey", meKey)
        put("refFrames", refFrames)
        put("bframes", bframes)
        put("rcLookahead", rcLookahead)
        put("qcomp", qcomp.toDouble())
        put("mbCuTree", mbCuTree)
        put("openGop", openGop)
        put("aqMode", aqMode)
        put("aqStrength", aqStrength.toDouble())
        put("deblockEnabled", deblockEnabled)
        put("deblockAlpha", deblockAlpha)
        put("deblockBeta", deblockBeta)
        put("psyRd", psyRd.toDouble())
        put("psyTrellis", psyTrellis.toDouble())
        put("rdoqKey", rdoqKey)
        put("psyRdoq", psyRdoq.toDouble())
        put("sao", sao)
        put("strongIntraSmoothing", strongIntraSmoothing)
        put("svtTune", svtTune)
        put("svtLookahead", svtLookahead)
        put("enableQm", enableQm)
        put("qmMin", qmMin)
        put("qmMax", qmMax)
        put("filmGrain", filmGrain)
        put("filmGrainDenoise", filmGrainDenoise)
        put("enableVarianceBoost", enableVarianceBoost)
        put("varianceBoostStrength", varianceBoostStrength)
        put("svtSharpness", svtSharpness)
        put("vp9TuneKey", vp9TuneKey)
        put("vp9AqMode", vp9AqMode)
        put("autoAltRef", autoAltRef)
        put("isRealtime", isRealtime)
        put("customParams", customParams)
    }.toString(2)

    companion object {
        fun fromJson(raw: String): Result<AdvancedPresetSnapshot> = runCatching {
            val o = JSONObject(raw.trim())
            val obj = o.optJSONObject("advanced") ?: o
            AdvancedPresetSnapshot(
                presetId = obj.optString("presetId", "signature"),
                isCustom = obj.optBoolean("isCustom", false),
                gopSize = if (obj.isNull("gopSize")) null else obj.optInt("gopSize"),
                meKey = obj.optString("meKey", "hex"),
                refFrames = obj.optInt("refFrames", 4),
                bframes = obj.optInt("bframes", 4),
                rcLookahead = obj.optInt("rcLookahead", 40),
                qcomp = obj.optDouble("qcomp", 0.60).toFloat(),
                mbCuTree = obj.optBoolean("mbCuTree", true),
                openGop = obj.optBoolean("openGop", false),
                aqMode = obj.optInt("aqMode", 2),
                aqStrength = obj.optDouble("aqStrength", 1.0).toFloat(),
                deblockEnabled = obj.optBoolean("deblockEnabled", true),
                deblockAlpha = obj.optInt("deblockAlpha", -1),
                deblockBeta = obj.optInt("deblockBeta", -1),
                psyRd = obj.optDouble("psyRd", 2.0).toFloat(),
                psyTrellis = obj.optDouble("psyTrellis", 0.0).toFloat(),
                rdoqKey = obj.optString("rdoqKey", "balanced"),
                psyRdoq = obj.optDouble("psyRdoq", 1.0).toFloat(),
                sao = obj.optBoolean("sao", false),
                strongIntraSmoothing = obj.optBoolean("strongIntraSmoothing", false),
                svtTune = obj.optInt("svtTune", 0),
                svtLookahead = obj.optInt("svtLookahead", 33),
                enableQm = obj.optBoolean("enableQm", true),
                qmMin = obj.optInt("qmMin", 0),
                qmMax = obj.optInt("qmMax", 15),
                filmGrain = obj.optInt("filmGrain", 0),
                filmGrainDenoise = obj.optBoolean("filmGrainDenoise", false),
                enableVarianceBoost = obj.optBoolean("enableVarianceBoost", false),
                varianceBoostStrength = obj.optInt("varianceBoostStrength", 2),
                svtSharpness = obj.optInt("svtSharpness", 0),
                vp9TuneKey = obj.optString("vp9TuneKey", "default"),
                vp9AqMode = obj.optInt("vp9AqMode", 0),
                autoAltRef = obj.optBoolean("autoAltRef", true),
                isRealtime = obj.optBoolean("isRealtime", false),
                customParams = obj.optString("customParams", ""),
            )
        }
    }
}

@Stable
class OneAdvancedState(private val generalState: OneGeneralState) {
    val activeCodec: VideoCodecSpec get() = generalState.videoCodec
    val isX264: Boolean get() = activeCodec == VideoCodecSpec.H264
    val isX265: Boolean get() = activeCodec == VideoCodecSpec.H265
    val isAv1: Boolean get() = activeCodec == VideoCodecSpec.AV1
    val isVp9: Boolean get() = activeCodec == VideoCodecSpec.VP9
    val isHwOrCopy: Boolean get() = activeCodec.isHw || activeCodec.isCopy
    val controlsEnabled: Boolean get() = !generalState.oneTopState.isCompressing && !isHwOrCopy

    var activePresetId by mutableStateOf("signature"); private set
    var isCustomPreset by mutableStateOf(false); private set
    private var lastSavedSnapshot: AdvancedPresetSnapshot? = null
    var hasLastSaved by mutableStateOf(false); private set

    var gopSize by mutableStateOf<Int?>(null); private set
    var me by mutableStateOf(Me.HEX); private set
    var refFrames by mutableIntStateOf(4); private set
    var bframes by mutableIntStateOf(4); private set
    var rcLookahead by mutableIntStateOf(40); private set
    var qcomp by mutableFloatStateOf(0.60f); private set
    var mbCuTree by mutableStateOf(true); private set
    var openGop by mutableStateOf(false); private set
    var aqMode by mutableIntStateOf(2); private set
    var aqStrength by mutableFloatStateOf(1.0f); private set
    var deblockEnabled by mutableStateOf(true); private set
    var deblockAlpha by mutableIntStateOf(-1); private set
    var deblockBeta by mutableIntStateOf(-1); private set
    var psyRd by mutableFloatStateOf(2.0f); private set
    var psyTrellis by mutableFloatStateOf(0.0f); private set
    var rdoqPreset by mutableStateOf(AdvRdoqPreset.BALANCED); private set
    var psyRdoq by mutableFloatStateOf(1.0f); private set
    var sao by mutableStateOf(false); private set
    var strongIntraSmoothing by mutableStateOf(false); private set
    var svtTune by mutableIntStateOf(0); private set
    var svtLookahead by mutableIntStateOf(33); private set
    var enableQm by mutableStateOf(true); private set
    var qmMin by mutableIntStateOf(0); private set
    var qmMax by mutableIntStateOf(15); private set
    var filmGrain by mutableIntStateOf(0); private set
    var filmGrainDenoise by mutableStateOf(false); private set
    var enableVarianceBoost by mutableStateOf(false); private set
    var varianceBoostStrength by mutableIntStateOf(2); private set
    var svtSharpness by mutableIntStateOf(0); private set
    var vp9Tune by mutableStateOf(Vp9Tune.DEFAULT); private set
    var vp9AqMode by mutableIntStateOf(0); private set
    var autoAltRef by mutableStateOf(true); private set
    var isRealtime by mutableStateOf(false); private set
    var customParams by mutableStateOf(""); private set

    val gopChipOptions: List<Int?> = listOf(null, 30, 60, 120, 240)
    val availableMeOptions: List<AdvMeOption> get() = when {
        isX264 -> listOf(AdvMeOption.DIA, AdvMeOption.HEX, AdvMeOption.UMH)
        isX265 -> AdvMeOption.entries
        else -> emptyList()
    }
    val availableAqModes: List<AdvAqModeOption> get() = when {
        isX264 -> AdvAqModeOption.entries.filter { it.id <= 3 }
        isX265 -> AdvAqModeOption.entries
        else -> emptyList()
    }

    private fun markCustom() {
        isCustomPreset = true
        generalState.markCustomIfNeeded()
    }

    fun onSelectGop(value: Int?) { gopSize = value; markCustom() }
    fun onSelectMe(option: AdvMeOption) {
        me = when (option) {
            AdvMeOption.DIA -> Me.DIA; AdvMeOption.HEX -> Me.HEX; AdvMeOption.UMH -> Me.UMH
            AdvMeOption.STAR -> Me.STAR; AdvMeOption.SEA -> Me.SEA
        }
        markCustom()
    }
    fun onRefFramesChange(v: Int) { refFrames = v.coerceIn(1, 8); markCustom() }
    fun onBframesChange(v: Int) { bframes = v.coerceIn(0, 8); markCustom() }
    fun onRcLookaheadChange(v: Int) { rcLookahead = v.coerceIn(0, 120); markCustom() }
    fun onQcompStepChange(step: Int) { qcomp = (step.coerceIn(0, 100) / 100f); markCustom() }
    fun onMbCuTreeToggle(v: Boolean) { mbCuTree = v; markCustom() }
    fun onOpenGopToggle(v: Boolean) { openGop = v; markCustom() }
    fun onSelectAqMode(id: Int) { aqMode = id; markCustom() }
    fun onAqStrengthStepChange(step: Int) { aqStrength = (step.coerceIn(0, 30) / 10f); markCustom() }
    fun onDeblockToggle(v: Boolean) { deblockEnabled = v; markCustom() }
    fun onDeblockAlphaChange(v: Int) { deblockAlpha = v.coerceIn(-6, 6); markCustom() }
    fun onDeblockBetaChange(v: Int) { deblockBeta = v.coerceIn(-6, 6); markCustom() }
    fun onPsyRdStepChange(step: Int) { psyRd = (step.coerceIn(0, 50) / 10f); markCustom() }
    fun onPsyTrellisStepChange(step: Int) { psyTrellis = (step.coerceIn(0, 20) / 10f); markCustom() }
    fun onSelectRdoqPreset(preset: AdvRdoqPreset) { rdoqPreset = preset; psyRdoq = preset.psyRdoq.toFloat(); markCustom() }
    fun onPsyRdoqStepChange(step: Int) { psyRdoq = (step.coerceIn(0, 50) / 10f); markCustom() }
    fun onSaoToggle(v: Boolean) { sao = v; markCustom() }
    fun onStrongIntraSmoothingToggle(v: Boolean) { strongIntraSmoothing = v; markCustom() }
    fun onSelectSvtTune(id: Int) { svtTune = id; markCustom() }
    fun onSvtLookaheadChange(v: Int) { svtLookahead = v.coerceIn(0, 120); markCustom() }
    fun onEnableQmToggle(v: Boolean) { enableQm = v; markCustom() }
    fun onQmMinChange(v: Int) { qmMin = v.coerceIn(0, qmMax); markCustom() }
    fun onQmMaxChange(v: Int) { qmMax = v.coerceIn(qmMin, 15); markCustom() }
    fun onFilmGrainChange(v: Int) { filmGrain = v.coerceIn(0, 50); markCustom() }
    fun onFilmGrainDenoiseToggle(v: Boolean) { filmGrainDenoise = v; markCustom() }
    fun onEnableVarianceBoostToggle(v: Boolean) { enableVarianceBoost = v; markCustom() }
    fun onVarianceBoostStrengthChange(v: Int) { varianceBoostStrength = v.coerceIn(1, 4); markCustom() }
    fun onSvtSharpnessChange(v: Int) { svtSharpness = v.coerceIn(-7, 7); markCustom() }
    fun onSelectVp9Tune(tune: Vp9Tune) { vp9Tune = tune; markCustom() }
    fun onSelectVp9AqMode(id: Int) { vp9AqMode = id; markCustom() }
    fun onAutoAltRefToggle(v: Boolean) { autoAltRef = v; markCustom() }
    fun onRealtimeToggle(v: Boolean) { isRealtime = v; markCustom() }
    fun onCustomParamsChange(raw: String) { customParams = raw; markCustom() }

    fun toSnapshot(): AdvancedPresetSnapshot = AdvancedPresetSnapshot(
        presetId = activePresetId, isCustom = isCustomPreset, gopSize = gopSize,
        meKey = me.name.lowercase(Locale.ROOT), refFrames = refFrames, bframes = bframes,
        rcLookahead = rcLookahead, qcomp = qcomp, mbCuTree = mbCuTree, openGop = openGop,
        aqMode = aqMode, aqStrength = aqStrength, deblockEnabled = deblockEnabled,
        deblockAlpha = deblockAlpha, deblockBeta = deblockBeta, psyRd = psyRd,
        psyTrellis = psyTrellis, rdoqKey = rdoqPreset.key, psyRdoq = psyRdoq, sao = sao,
        strongIntraSmoothing = strongIntraSmoothing, svtTune = svtTune, svtLookahead = svtLookahead,
        enableQm = enableQm, qmMin = qmMin, qmMax = qmMax, filmGrain = filmGrain,
        filmGrainDenoise = filmGrainDenoise, enableVarianceBoost = enableVarianceBoost,
        varianceBoostStrength = varianceBoostStrength, svtSharpness = svtSharpness,
        vp9TuneKey = vp9Tune.key, vp9AqMode = vp9AqMode, autoAltRef = autoAltRef,
        isRealtime = isRealtime, customParams = customParams,
    )

    fun applySnapshot(snap: AdvancedPresetSnapshot) {
        activePresetId = snap.presetId
        isCustomPreset = snap.isCustom
        gopSize = snap.gopSize
        me = runCatching { Me.valueOf(snap.meKey.uppercase(Locale.ROOT)) }.getOrDefault(Me.HEX)
        refFrames = snap.refFrames.coerceIn(1, 8)
        bframes = snap.bframes.coerceIn(0, 8)
        rcLookahead = snap.rcLookahead.coerceIn(0, 120)
        qcomp = snap.qcomp.coerceIn(0f, 1f)
        mbCuTree = snap.mbCuTree
        openGop = snap.openGop
        aqMode = snap.aqMode
        aqStrength = snap.aqStrength.coerceIn(0f, 3f)
        deblockEnabled = snap.deblockEnabled
        deblockAlpha = snap.deblockAlpha.coerceIn(-6, 6)
        deblockBeta = snap.deblockBeta.coerceIn(-6, 6)
        psyRd = snap.psyRd.coerceIn(0f, 5f)
        psyTrellis = snap.psyTrellis.coerceIn(0f, 2f)
        rdoqPreset = AdvRdoqPreset.entries.firstOrNull { it.key == snap.rdoqKey } ?: AdvRdoqPreset.BALANCED
        psyRdoq = snap.psyRdoq.coerceIn(0f, 5f)
        sao = snap.sao
        strongIntraSmoothing = snap.strongIntraSmoothing
        svtTune = snap.svtTune
        svtLookahead = snap.svtLookahead.coerceIn(0, 120)
        enableQm = snap.enableQm
        qmMin = snap.qmMin.coerceIn(0, 15)
        qmMax = snap.qmMax.coerceIn(qmMin, 15)
        filmGrain = snap.filmGrain.coerceIn(0, 50)
        filmGrainDenoise = snap.filmGrainDenoise
        enableVarianceBoost = snap.enableVarianceBoost
        varianceBoostStrength = snap.varianceBoostStrength.coerceIn(1, 4)
        svtSharpness = snap.svtSharpness.coerceIn(-7, 7)
        vp9Tune = Vp9Tune.entries.firstOrNull { it.key == snap.vp9TuneKey } ?: Vp9Tune.DEFAULT
        vp9AqMode = snap.vp9AqMode
        autoAltRef = snap.autoAltRef
        isRealtime = snap.isRealtime
        customParams = snap.customParams
    }

    fun saveLastSaved() { lastSavedSnapshot = toSnapshot(); hasLastSaved = true }
    fun restoreLastSaved(): Boolean { val s = lastSavedSnapshot ?: return false; applySnapshot(s); return true }
    fun exportJson(): String = toSnapshot().toJson()
    fun importJson(raw: String): Result<Unit> = AdvancedPresetSnapshot.fromJson(raw).map { applySnapshot(it) }

    fun applyPresetDefaults(presetId: String, presetGopSize: Int? = null) {
        activePresetId = presetId.lowercase(Locale.ROOT).ifBlank { "signature" }
        isCustomPreset = false
        gopSize = presetGopSize
        when (activePresetId) {
            "anime" -> {
                me = Me.UMH; refFrames = 6; bframes = 6; rcLookahead = 60; qcomp = 0.65f
                mbCuTree = true; openGop = false; aqMode = 3; aqStrength = 0.8f
                deblockEnabled = true; deblockAlpha = -1; deblockBeta = -1
                psyRd = 1.5f; psyTrellis = 0.0f; rdoqPreset = AdvRdoqPreset.DETAIL; psyRdoq = 1.0f
                sao = false; strongIntraSmoothing = false; svtTune = 0; svtLookahead = 45
                enableQm = true; qmMin = 0; qmMax = 15; filmGrain = 0; filmGrainDenoise = false
                enableVarianceBoost = false; svtSharpness = 0; vp9Tune = Vp9Tune.DEFAULT; vp9AqMode = 1
                autoAltRef = true; isRealtime = false
            }
            "cinematic" -> {
                me = Me.STAR; refFrames = 5; bframes = 4; rcLookahead = 50; qcomp = 0.70f
                mbCuTree = true; openGop = false; aqMode = 2; aqStrength = 1.0f
                deblockEnabled = true; deblockAlpha = -1; deblockBeta = -1
                psyRd = 2.0f; psyTrellis = 0.1f; rdoqPreset = AdvRdoqPreset.SHARP; psyRdoq = 2.0f
                sao = false; strongIntraSmoothing = false; svtTune = 0; svtLookahead = 45
                enableQm = true; qmMin = 0; qmMax = 15; filmGrain = 4; filmGrainDenoise = false
                enableVarianceBoost = true; varianceBoostStrength = 2; svtSharpness = 0
                vp9Tune = Vp9Tune.FILM; vp9AqMode = 2; autoAltRef = true; isRealtime = false
            }
            "archive" -> {
                me = Me.UMH; refFrames = 6; bframes = 6; rcLookahead = 60; qcomp = 0.60f
                mbCuTree = true; openGop = false; aqMode = 2; aqStrength = 1.0f
                deblockEnabled = true; deblockAlpha = -1; deblockBeta = -1
                psyRd = 1.8f; psyTrellis = 0.0f; rdoqPreset = AdvRdoqPreset.DETAIL; psyRdoq = 1.0f
                sao = false; strongIntraSmoothing = false; svtTune = 0; svtLookahead = 50
                enableQm = true; qmMin = 0; qmMax = 15; filmGrain = 0; filmGrainDenoise = false
                enableVarianceBoost = false; svtSharpness = 0; vp9Tune = Vp9Tune.DEFAULT; vp9AqMode = 1
                autoAltRef = true; isRealtime = false
            }
            "screen" -> {
                me = Me.HEX; refFrames = 4; bframes = 4; rcLookahead = 30; qcomp = 0.60f
                mbCuTree = true; openGop = false; aqMode = 2; aqStrength = 0.9f
                deblockEnabled = true; deblockAlpha = -2; deblockBeta = -2
                psyRd = 2.0f; psyTrellis = 0.0f; rdoqPreset = AdvRdoqPreset.BALANCED; psyRdoq = 1.0f
                sao = false; strongIntraSmoothing = false; svtTune = 1; svtLookahead = 25
                enableQm = false; filmGrain = 0; filmGrainDenoise = false
                enableVarianceBoost = false; svtSharpness = 1; vp9Tune = Vp9Tune.SCREEN; vp9AqMode = 1
                autoAltRef = true; isRealtime = false
            }
            "game" -> {
                me = Me.HEX; refFrames = 4; bframes = 3; rcLookahead = 30; qcomp = 0.65f
                mbCuTree = true; openGop = false; aqMode = 2; aqStrength = 1.0f
                deblockEnabled = true; deblockAlpha = -1; deblockBeta = -1
                psyRd = 1.8f; psyTrellis = 0.0f; rdoqPreset = AdvRdoqPreset.BALANCED; psyRdoq = 1.0f
                sao = false; strongIntraSmoothing = false; svtTune = 0; svtLookahead = 30
                enableQm = true; qmMin = 0; qmMax = 15; filmGrain = 0; filmGrainDenoise = false
                enableVarianceBoost = false; svtSharpness = 0; vp9Tune = Vp9Tune.DEFAULT; vp9AqMode = 2
                autoAltRef = true; isRealtime = false
            }
            "balanced" -> {
                me = Me.HEX; refFrames = 3; bframes = 4; rcLookahead = 30; qcomp = 0.60f
                mbCuTree = true; openGop = false; aqMode = 2; aqStrength = 1.0f
                deblockEnabled = true; deblockAlpha = -1; deblockBeta = -1
                psyRd = 1.8f; psyTrellis = 0.0f; rdoqPreset = AdvRdoqPreset.BALANCED; psyRdoq = 1.0f
                sao = false; strongIntraSmoothing = false; svtTune = 0; svtLookahead = 28
                enableQm = true; qmMin = 0; qmMax = 15; filmGrain = 0; filmGrainDenoise = false
                enableVarianceBoost = false; svtSharpness = 0; vp9Tune = Vp9Tune.DEFAULT; vp9AqMode = 0
                autoAltRef = true; isRealtime = false
            }
            "fast" -> {
                me = Me.HEX; refFrames = 2; bframes = 2; rcLookahead = 15; qcomp = 0.60f
                mbCuTree = true; openGop = false; aqMode = 2; aqStrength = 1.0f
                deblockEnabled = true; deblockAlpha = 0; deblockBeta = 0
                psyRd = 1.5f; psyTrellis = 0.0f; rdoqPreset = AdvRdoqPreset.OFF; psyRdoq = 0.0f
                sao = true; strongIntraSmoothing = true; svtTune = 0; svtLookahead = 16
                enableQm = false; filmGrain = 0; filmGrainDenoise = false
                enableVarianceBoost = false; svtSharpness = 0; vp9Tune = Vp9Tune.DEFAULT; vp9AqMode = 1
                autoAltRef = false; isRealtime = true
            }
            else -> {
                me = Me.HEX; refFrames = 4; bframes = 4; rcLookahead = 40; qcomp = 0.60f
                mbCuTree = true; openGop = false; aqMode = 2; aqStrength = 1.0f
                deblockEnabled = true; deblockAlpha = -1; deblockBeta = -1
                psyRd = 2.0f; psyTrellis = 0.0f; rdoqPreset = AdvRdoqPreset.BALANCED; psyRdoq = 1.0f
                sao = false; strongIntraSmoothing = false; svtTune = 0; svtLookahead = 33
                enableQm = true; qmMin = 0; qmMax = 15; filmGrain = 0; filmGrainDenoise = false
                enableVarianceBoost = false; svtSharpness = 0; vp9Tune = Vp9Tune.DEFAULT; vp9AqMode = 0
                autoAltRef = true; isRealtime = false
            }
        }
    }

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
