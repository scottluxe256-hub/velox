package com.scott.aeroshi.logics

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.*
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import com.scott.aeroshi.R
import com.scott.aeroshi.ui.AeroshiMediaHelper
import com.scott.aeroshi.ui.PickedAudio
import com.scott.aeroshi.ui.validateAudioForContainer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale
import kotlin.math.abs

enum class AudioRateMode(val label: String) { CBR("CBR"), VBR("VBR"), CVBR("CVBR") }

enum class FdkAacProfile(val ffmpegCodec: String, val label: String, val bitratesKbps: List<Int>, val defaultBitrateKbps: Int) {
    LC("libfdk_aac", "LC", listOf(32, 48, 64, 96, 128, 160, 192, 256, 320, 384, 512), 128),
    HE("libfdk_aac_he", "HE", listOf(24, 32, 48, 64, 80, 96, 128), 64),
    HE_V2("libfdk_aac_hev2", "HEv2", listOf(16, 24, 32, 40, 48, 64), 32),
}

enum class AudioCodecOption(
    val id: String, val label: String, val subtitle: String,
    val bitratesKbps: List<Int> = emptyList(), val defaultBitrateKbps: Int = 128, val isLossless: Boolean = false,
) {
    COPY("copy", "Copy", "Keep original audio stream"),
    MUTE("mute", "Mute", "Remove audio track"),
    FDK_AAC("libfdk_aac", "FDK-AAC", "High-efficiency AAC with LC / HE / HEv2", FdkAacProfile.LC.bitratesKbps, 128),
    XHE_AAC("libfdk_xhe_aac", "xHE-AAC", "Adaptive low-bitrate AAC", listOf(12, 16, 24, 32, 48, 64, 96, 128, 160, 192, 256, 320, 384, 512), 64),
    AAC("aac", "AAC", "Built-in FFmpeg AAC encoder", listOf(32, 48, 64, 96, 128, 160, 192, 256, 320, 384, 512), 128),
    OPUS("libopus", "Opus", "Modern open-source lossy codec", listOf(16, 24, 32, 48, 64, 80, 96, 128, 160, 192, 256, 320, 384, 510), 128),
    AC3("ac3", "AC3", "Dolby Digital surround format", listOf(64, 96, 128, 160, 192, 224, 256, 320, 384, 448, 512, 640), 192),
    EAC3("eac3", "EAC3", "Dolby Digital Plus format", listOf(64, 96, 128, 160, 192, 224, 256, 320, 384, 448, 512, 640), 192),
    FLAC("flac", "FLAC", "Lossless compressed audio", isLossless = true),
    ALAC("alac", "ALAC", "Apple Lossless audio", isLossless = true),
    PCM_S16("pcm_s16le", "PCM 16-bit", "Uncompressed WAV audio", isLossless = true),
    PCM_S24("pcm_s24le", "PCM 24-bit", "Studio uncompressed audio", isLossless = true),
    PCM_F32("pcm_f32le", "PCM 32-bit Float", "Float uncompressed audio", isLossless = true);

    companion object {
        fun fromRawCodec(raw: String): AudioCodecOption = when (raw.trim().lowercase(Locale.ROOT)) {
            "copy" -> COPY; "mute" -> MUTE
            "libfdk_aac", "libfdk_aac_he", "libfdk_aac_hev2", "fdk_aac" -> FDK_AAC
            "libfdk_xhe_aac", "xhe_aac" -> XHE_AAC; "aac" -> AAC
            "libopus", "opus" -> OPUS; "ac3" -> AC3; "eac3", "ec3" -> EAC3
            "flac" -> FLAC; "alac" -> ALAC
            "pcm_s16le", "pcm16", "wav" -> PCM_S16
            "pcm_s24le", "pcm24", "wav24" -> PCM_S24
            "pcm_f32le", "pcm32f", "wav32f" -> PCM_F32
            else -> FDK_AAC
        }
    }
}

@Stable
class AudioTrackState(
    private val context: Context,
    private val haptic: HapticFeedback,
    private val scope: CoroutineScope,
) {
    var selectedCodec by mutableStateOf(AudioCodecOption.FDK_AAC); private set
    var fdkProfile by mutableStateOf(FdkAacProfile.LC); private set
    var rateMode by mutableStateOf(AudioRateMode.CBR); private set
    var bitrateKbps by mutableIntStateOf(128); private set
    var fdkVbrLevel by mutableIntStateOf(3); private set // 1..5
    var replaceEnabled by mutableStateOf(false); private set
    var pickedAudio by mutableStateOf<PickedAudio?>(null); private set
    var isProbingAudio by mutableStateOf(false); private set

    private var launchAudioPicker: (() -> Unit)? = null

    val isMute: Boolean get() = selectedCodec == AudioCodecOption.MUTE
    val canToggleReplace: Boolean get() = !isMute
    val supportedRateModes: List<AudioRateMode>
        get() = when (selectedCodec) {
            AudioCodecOption.FDK_AAC -> listOf(AudioRateMode.CBR, AudioRateMode.VBR)
            AudioCodecOption.OPUS -> listOf(AudioRateMode.CBR, AudioRateMode.VBR, AudioRateMode.CVBR)
            else -> emptyList()
        }
    val showProfileRow: Boolean get() = selectedCodec == AudioCodecOption.FDK_AAC
    val showFdkVbrSelector: Boolean get() = selectedCodec == AudioCodecOption.FDK_AAC && rateMode == AudioRateMode.VBR
    val showBitrateRow: Boolean get() = selectedCodec != AudioCodecOption.COPY && selectedCodec != AudioCodecOption.MUTE && !selectedCodec.isLossless && !showFdkVbrSelector
    val availableBitratesKbps: List<Int> get() = if (selectedCodec == AudioCodecOption.FDK_AAC) fdkProfile.bitratesKbps else selectedCodec.bitratesKbps
    val resolvedFfmpegCodec: String get() = when (selectedCodec) { AudioCodecOption.FDK_AAC -> fdkProfile.ffmpegCodec; AudioCodecOption.MUTE -> "copy"; else -> selectedCodec.id }
    val resolvedAudioMode: String get() = when { isMute -> "mute"; replaceEnabled -> "replace"; selectedCodec == AudioCodecOption.COPY -> "copy"; else -> "encode" }
    val resolvedVbrMode: String?
        get() = when (selectedCodec) {
            AudioCodecOption.FDK_AAC -> if (rateMode == AudioRateMode.VBR) "$fdkVbrLevel" else null
            AudioCodecOption.OPUS -> when (rateMode) { AudioRateMode.CBR -> "off"; AudioRateMode.CVBR -> "constrained"; AudioRateMode.VBR -> "on" }
            else -> null
        }
    val attachedBadgeName: String? get() = if (replaceEnabled && !isMute) pickedAudio?.displayName else null

    fun resolvedAudioSourcePath(): String? = if (replaceEnabled && !isMute) pickedAudio?.localPath else null
    internal fun attachAudioPicker(launcher: () -> Unit) { launchAudioPicker = launcher }
    fun openAudioPicker() { launchAudioPicker?.invoke() }
    private fun tick() = haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)

    internal fun handleAudioPicked(uri: Uri?) {
        if (uri == null) return
        isProbingAudio = true
        scope.launch {
            val result = withContext(Dispatchers.IO) { AeroshiMediaHelper.importAndProbeAudio(context, uri) }
            isProbingAudio = false
            result.onSuccess { pickedAudio = it; tick() }
                .onFailure { Toast.makeText(context, it.message ?: context.getString(R.string.toast_audio_read_failed), Toast.LENGTH_SHORT).show() }
        }
    }

    fun onReplaceToggle(enabled: Boolean) { if (!canToggleReplace) return; replaceEnabled = enabled; tick() }
    fun clearPickedAudio() { pickedAudio = null; tick() }

    fun onSelectCodec(option: AudioCodecOption) {
        selectedCodec = option
        if (option == AudioCodecOption.MUTE) replaceEnabled = false
        when (option) {
            AudioCodecOption.FDK_AAC -> { if (rateMode == AudioRateMode.CVBR) rateMode = AudioRateMode.CBR; bitrateKbps = snapNearest(bitrateKbps, fdkProfile.bitratesKbps, fdkProfile.defaultBitrateKbps) }
            AudioCodecOption.OPUS -> { if (rateMode !in supportedRateModes) rateMode = AudioRateMode.VBR; bitrateKbps = snapNearest(bitrateKbps, option.bitratesKbps, option.defaultBitrateKbps) }
            else -> { rateMode = AudioRateMode.CBR; if (option.bitratesKbps.isNotEmpty()) bitrateKbps = snapNearest(bitrateKbps, option.bitratesKbps, option.defaultBitrateKbps) }
        }
        tick()
    }

    fun onSelectFdkProfile(profile: FdkAacProfile) { fdkProfile = profile; bitrateKbps = profile.defaultBitrateKbps; tick() }
    fun onSelectRateMode(mode: AudioRateMode) { if (mode !in supportedRateModes) return; rateMode = mode; tick() }
    fun onSelectBitrate(kbps: Int) { bitrateKbps = kbps; tick() }
    fun onSelectFdkVbrLevel(level: Int) { fdkVbrLevel = level.coerceIn(1, 5); tick() }

    fun applyFromPreset(rawCodec: String, rawBitrateKbps: Int) {
        val option = AudioCodecOption.fromRawCodec(rawCodec)
        selectedCodec = option
        when (rawCodec.trim().lowercase(Locale.ROOT)) {
            "libfdk_aac_he", "fdk_aac_he", "aac_he" -> fdkProfile = FdkAacProfile.HE
            "libfdk_aac_hev2", "fdk_aac_hev2", "aac_he_v2" -> fdkProfile = FdkAacProfile.HE_V2
            "libfdk_aac", "fdk_aac", "aac_lc" -> fdkProfile = FdkAacProfile.LC
        }
        rateMode = if (option == AudioCodecOption.OPUS) AudioRateMode.VBR else AudioRateMode.CBR
        if (availableBitratesKbps.isNotEmpty()) bitrateKbps = snapNearest(rawBitrateKbps, availableBitratesKbps, option.defaultBitrateKbps)
    }

    fun applyFromInputCodec(rawCodec: String?) {
        val norm = rawCodec?.trim()?.lowercase(Locale.ROOT).orEmpty()
        if (norm.isEmpty() || norm in setOf("none", "mute", "no_audio")) {
            selectedCodec = AudioCodecOption.MUTE; replaceEnabled = false; return
        }
        when (norm) {
            "aac_he", "libfdk_aac_he", "fdk_aac_he", "he-aac", "he_aac" -> setFdk(FdkAacProfile.HE)
            "aac_he_v2", "libfdk_aac_hev2", "fdk_aac_hev2", "he-aacv2", "he_aac_v2" -> setFdk(FdkAacProfile.HE_V2)
            "libfdk_xhe_aac", "xhe_aac", "usac" -> selectAuto(AudioCodecOption.XHE_AAC, AudioRateMode.CBR)
            "opus", "libopus" -> selectAuto(AudioCodecOption.OPUS, AudioRateMode.VBR)
            "ac3", "a52" -> selectAuto(AudioCodecOption.AC3, AudioRateMode.CBR)
            "eac3", "ec3", "ec-3" -> selectAuto(AudioCodecOption.EAC3, AudioRateMode.CBR)
            "flac" -> selectAuto(AudioCodecOption.FLAC, AudioRateMode.CBR)
            "alac" -> selectAuto(AudioCodecOption.ALAC, AudioRateMode.CBR)
            "pcm_s24le", "pcm_s24be", "pcm24", "wav24" -> selectAuto(AudioCodecOption.PCM_S24, AudioRateMode.CBR)
            "pcm_f32le", "pcm_f32be", "pcm32f", "wav32f" -> selectAuto(AudioCodecOption.PCM_F32, AudioRateMode.CBR)
            else -> when {
                norm.startsWith("pcm") || norm == "raw" || norm == "wav" -> selectAuto(AudioCodecOption.PCM_S16, AudioRateMode.CBR)
                // aac, mp4a, mp3, mpeg, vorbis, dll -> fallback ke FDK-AAC LC
                else -> setFdk(FdkAacProfile.LC)
            }
        }
    }

    private fun setFdk(profile: FdkAacProfile) {
        selectedCodec = AudioCodecOption.FDK_AAC; fdkProfile = profile; rateMode = AudioRateMode.CBR; bitrateKbps = profile.defaultBitrateKbps
    }

    private fun selectAuto(option: AudioCodecOption, mode: AudioRateMode) {
        selectedCodec = option; rateMode = mode; if (option.bitratesKbps.isNotEmpty()) bitrateKbps = option.defaultBitrateKbps
    }

    fun containerWarning(containerExt: String): String? {
        if (isMute) return null
        if (selectedCodec == AudioCodecOption.COPY) {
            if (replaceEnabled && pickedAudio != null) {
                val ext = containerExt.trim().trimStart('.').lowercase(Locale.ROOT)
                val src = pickedAudio!!.codec.lowercase(Locale.ROOT)
                if (ext == "mp4" && src in setOf("opus", "vorbis", "pcm")) return "Replaced ${src.uppercase(Locale.ROOT)} copy may fail in .$ext. Switch to MKV or re-encode."
                return validateAudioForContainer(src, ext)
            }
            return null
        }
        return validateAudioForContainer(resolvedFfmpegCodec, containerExt)
    }

    private fun snapNearest(target: Int, options: List<Int>, fallback: Int): Int =
        if (options.isEmpty() || target <= 0) fallback else options.minByOrNull { abs(it - target) } ?: fallback
}

@Composable
fun rememberAudioTrackState(): AudioTrackState {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()
    val state = remember(context, haptic, scope) { AudioTrackState(context, haptic, scope) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { state.handleAudioPicked(it) }
    SideEffect { state.attachAudioPicker { picker.launch(arrayOf("audio/*", "video/*")) } }
    return state
}
