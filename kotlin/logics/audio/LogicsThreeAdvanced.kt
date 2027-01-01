package com.scott.aeroshi.logics

import androidx.compose.runtime.*
import com.scott.aeroshi.presets.*
import org.json.JSONObject
import java.util.Locale

data class AudioAdvancedSnapshot(
    val presetId: String = "signature",
    val isCustom: Boolean = false,
    val eqSubBassDb: Float = 0f,
    val eqLowMidDb: Float = 0f,
    val eqHighMidDb: Float = 0f,
    val eqTrebleDb: Float = 0f,
    val highpassHz: Int = 0,
    val lowpassHz: Int = 0,
    val stereoWidth: Float = 1.0f,
    val speed: Float = 1.0f,
    val reverbEnabled: Boolean = false,
    val reverbWet: Float = 0.25f,
    val djBassSplit: Boolean = false,
    val loudnormEnabled: Boolean = false,
    val targetLufs: Int = -14,
    val limiterEnabled: Boolean = true,
    val fadeInSec: Float = 0f,
    val fadeOutSec: Float = 0f,
) {
    fun toJson(): String = JSONObject().apply {
        put("presetId", presetId)
        put("isCustom", isCustom)
        put("eqSubBassDb", eqSubBassDb.toDouble())
        put("eqLowMidDb", eqLowMidDb.toDouble())
        put("eqHighMidDb", eqHighMidDb.toDouble())
        put("eqTrebleDb", eqTrebleDb.toDouble())
        put("highpassHz", highpassHz)
        put("lowpassHz", lowpassHz)
        put("stereoWidth", stereoWidth.toDouble())
        put("speed", speed.toDouble())
        put("reverbEnabled", reverbEnabled)
        put("reverbWet", reverbWet.toDouble())
        put("djBassSplit", djBassSplit)
        put("loudnormEnabled", loudnormEnabled)
        put("targetLufs", targetLufs)
        put("limiterEnabled", limiterEnabled)
        put("fadeInSec", fadeInSec.toDouble())
        put("fadeOutSec", fadeOutSec.toDouble())
    }.toString(2)

    companion object {
        fun fromJson(raw: String): Result<AudioAdvancedSnapshot> = runCatching {
            val o = JSONObject(raw.trim())
            val obj = o.optJSONObject("audio_advanced") ?: o
            AudioAdvancedSnapshot(
                presetId = obj.optString("presetId", "signature"),
                isCustom = obj.optBoolean("isCustom", false),
                eqSubBassDb = obj.optDouble("eqSubBassDb", 0.0).toFloat(),
                eqLowMidDb = obj.optDouble("eqLowMidDb", 0.0).toFloat(),
                eqHighMidDb = obj.optDouble("eqHighMidDb", 0.0).toFloat(),
                eqTrebleDb = obj.optDouble("eqTrebleDb", 0.0).toFloat(),
                highpassHz = obj.optInt("highpassHz", 0),
                lowpassHz = obj.optInt("lowpassHz", 0),
                stereoWidth = obj.optDouble("stereoWidth", 1.0).toFloat(),
                speed = obj.optDouble("speed", 1.0).toFloat(),
                reverbEnabled = obj.optBoolean("reverbEnabled", false),
                reverbWet = obj.optDouble("reverbWet", 0.25).toFloat(),
                djBassSplit = obj.optBoolean("djBassSplit", false),
                loudnormEnabled = obj.optBoolean("loudnormEnabled", false),
                targetLufs = obj.optInt("targetLufs", -14),
                limiterEnabled = obj.optBoolean("limiterEnabled", true),
                fadeInSec = obj.optDouble("fadeInSec", 0.0).toFloat(),
                fadeOutSec = obj.optDouble("fadeOutSec", 0.0).toFloat(),
            )
        }
    }
}

@Stable
class ThreeAdvancedState(private val generalState: ThreeGeneralState) {
    val controlsEnabled: Boolean get() = generalState.controlsEnabled

    var activePresetId by mutableStateOf("signature"); private set
    var isCustomPreset by mutableStateOf(false); private set

    // 4-Band EQ & Filters
    var eqSubBassDb by mutableFloatStateOf(0f); private set
    var eqLowMidDb by mutableFloatStateOf(0f); private set
    var eqHighMidDb by mutableFloatStateOf(0f); private set
    var eqTrebleDb by mutableFloatStateOf(0f); private set
    var highpassHz by mutableIntStateOf(0); private set
    var lowpassHz by mutableIntStateOf(0); private set

    // Space, Tempo & Club
    var stereoWidth by mutableFloatStateOf(1.0f); private set
    var speed by mutableFloatStateOf(1.0f); private set
    var reverbEnabled by mutableStateOf(false); private set
    var reverbWet by mutableFloatStateOf(0.25f); private set
    var djBassSplit by mutableStateOf(false); private set

    // Dynamics & Finishing
    var loudnormEnabled by mutableStateOf(false); private set
    var targetLufs by mutableIntStateOf(-14); private set
    var limiterEnabled by mutableStateOf(true); private set
    var fadeInSec by mutableFloatStateOf(0f); private set
    var fadeOutSec by mutableFloatStateOf(0f); private set

    private fun markCustom() {
        isCustomPreset = true
    }

    fun onEqSubBassStep(step: Int) { eqSubBassDb = (step.coerceIn(-120, 120) / 10f); markCustom() }
    fun onEqLowMidStep(step: Int) { eqLowMidDb = (step.coerceIn(-120, 120) / 10f); markCustom() }
    fun onEqHighMidStep(step: Int) { eqHighMidDb = (step.coerceIn(-120, 120) / 10f); markCustom() }
    fun onEqTrebleStep(step: Int) { eqTrebleDb = (step.coerceIn(-120, 120) / 10f); markCustom() }
    fun onHighpassChange(hz: Int) { highpassHz = hz.coerceIn(0, 300); markCustom() }
    fun onLowpassChange(hz: Int) { lowpassHz = hz.coerceIn(0, 20000); markCustom() }

    fun onStereoWidthStep(step: Int) { stereoWidth = (step.coerceIn(50, 200) / 100f); markCustom() }
    fun onSpeedStep(step: Int) { speed = (step.coerceIn(50, 200) / 100f); markCustom() }
    fun onReverbToggle(v: Boolean) { reverbEnabled = v; markCustom() }
    fun onReverbWetStep(step: Int) { reverbWet = (step.coerceIn(0, 100) / 100f); markCustom() }
    fun onDjBassSplitToggle(v: Boolean) { djBassSplit = v; markCustom() }

    fun onLoudnormToggle(v: Boolean) { loudnormEnabled = v; markCustom() }
    fun onTargetLufsChange(v: Int) { targetLufs = v.coerceIn(-24, -6); markCustom() }
    fun onLimiterToggle(v: Boolean) { limiterEnabled = v; markCustom() }
    fun onFadeInStep(step: Int) { fadeInSec = (step.coerceIn(0, 100) / 10f); markCustom() }
    fun onFadeOutStep(step: Int) { fadeOutSec = (step.coerceIn(0, 100) / 10f); markCustom() }

    fun applyPresetDefaults(profile: AudioTuneProfile) {
        activePresetId = profile.name.lowercase(Locale.ROOT)
        isCustomPreset = false
        val p = AudioAdvancedParams.fromProfile(profile)
        eqSubBassDb = p.bassGainDb
        eqLowMidDb = p.mudGainDb
        eqHighMidDb = p.presenceGainDb
        eqTrebleDb = p.highGainDb
        highpassHz = if (p.highpassEnabled) p.highpassFreqHz else 0
        lowpassHz = if (p.lowpassEnabled) p.lowpassFreqHz else 0
        stereoWidth = p.stereoWidth
        speed = if (p.speedEnabled) p.speedRatio else 1.0f
        reverbEnabled = p.reverbEnabled
        reverbWet = p.reverbMix
        djBassSplit = p.djBassSplit
        loudnormEnabled = p.loudnormEnabled
        targetLufs = p.loudnormTargetLufs
        limiterEnabled = p.limiterEnabled
        fadeInSec = p.fadeInSec
        fadeOutSec = p.fadeOutSec
    }

    fun toSnapshot(): AudioAdvancedSnapshot = AudioAdvancedSnapshot(
        presetId = activePresetId,
        isCustom = isCustomPreset,
        eqSubBassDb = eqSubBassDb,
        eqLowMidDb = eqLowMidDb,
        eqHighMidDb = eqHighMidDb,
        eqTrebleDb = eqTrebleDb,
        highpassHz = highpassHz,
        lowpassHz = lowpassHz,
        stereoWidth = stereoWidth,
        speed = speed,
        reverbEnabled = reverbEnabled,
        reverbWet = reverbWet,
        djBassSplit = djBassSplit,
        loudnormEnabled = loudnormEnabled,
        targetLufs = targetLufs,
        limiterEnabled = limiterEnabled,
        fadeInSec = fadeInSec,
        fadeOutSec = fadeOutSec,
    )

    fun applySnapshot(snap: AudioAdvancedSnapshot) {
        activePresetId = snap.presetId
        isCustomPreset = snap.isCustom
        eqSubBassDb = snap.eqSubBassDb.coerceIn(-12f, 12f)
        eqLowMidDb = snap.eqLowMidDb.coerceIn(-12f, 12f)
        eqHighMidDb = snap.eqHighMidDb.coerceIn(-12f, 12f)
        eqTrebleDb = snap.eqTrebleDb.coerceIn(-12f, 12f)
        highpassHz = snap.highpassHz.coerceIn(0, 300)
        lowpassHz = snap.lowpassHz.coerceIn(0, 20000)
        stereoWidth = snap.stereoWidth.coerceIn(0.5f, 2.0f)
        speed = snap.speed.coerceIn(0.5f, 2.0f)
        reverbEnabled = snap.reverbEnabled
        reverbWet = snap.reverbWet.coerceIn(0f, 1f)
        djBassSplit = snap.djBassSplit
        loudnormEnabled = snap.loudnormEnabled
        targetLufs = snap.targetLufs.coerceIn(-24, -6)
        limiterEnabled = snap.limiterEnabled
        fadeInSec = snap.fadeInSec.coerceIn(0f, 10f)
        fadeOutSec = snap.fadeOutSec.coerceIn(0f, 10f)
    }

    fun exportJson(): String = toSnapshot().toJson()
    fun importJson(raw: String): Result<Unit> = AudioAdvancedSnapshot.fromJson(raw).map { applySnapshot(it) }
}

@Composable
fun rememberThreeAdvancedState(generalState: ThreeGeneralState): ThreeAdvancedState {
    return remember(generalState) { ThreeAdvancedState(generalState) }
}
