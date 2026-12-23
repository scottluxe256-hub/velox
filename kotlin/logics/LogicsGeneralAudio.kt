package com.scott.aeroshi.logics

import android.content.Context
import android.net.Uri
import android.widget.Toast
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.runtime.Composable
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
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

enum class AudioRateMode(val label: String) {
    CBR("CBR"),
    VBR("VBR"),
    CVBR("CVBR"),
}

enum class FdkAacProfile(
    val ffmpegCodec: String,
    val label: String,
    val bitratesKbps: List<Int>,
    val defaultBitrateKbps: Int,
) {
    LC(
        ffmpegCodec = "libfdk_aac",
        label = "LC",
        bitratesKbps = listOf(32, 48, 64, 96, 128, 160, 192, 256, 320, 384, 512),
        defaultBitrateKbps = 128,
    ),
    HE(
        ffmpegCodec = "libfdk_aac_he",
        label = "HE",
        bitratesKbps = listOf(24, 32, 48, 64, 80, 96, 128),
        defaultBitrateKbps = 64,
    ),
    HE_V2(
        ffmpegCodec = "libfdk_aac_hev2",
        label = "HEv2",
        bitratesKbps = listOf(16, 24, 32, 40, 48, 64),
        defaultBitrateKbps = 32,
    ),
}

enum class AudioCodecOption(
    val id: String,
    val label: String,
    val subtitle: String,
    val bitratesKbps: List<Int> = emptyList(),
    val defaultBitrateKbps: Int = 128,
    val isLossless: Boolean = false,
) {
    COPY("copy", "Copy", "Keep original audio stream"),
    MUTE("mute", "Mute", "Remove audio track"),
    FDK_AAC(
        id = "libfdk_aac",
        label = "FDK-AAC",
        subtitle = "High-efficiency AAC with LC / HE / HEv2",
        bitratesKbps = FdkAacProfile.LC.bitratesKbps,
        defaultBitrateKbps = 128,
    ),
    XHE_AAC(
        id = "libfdk_xhe_aac",
        label = "xHE-AAC",
        subtitle = "Adaptive low-bitrate AAC",
        bitratesKbps = listOf(12, 16, 24, 32, 48, 64, 96, 128, 160, 192, 256, 320, 384, 512),
        defaultBitrateKbps = 64,
    ),
    AAC(
        id = "aac",
        label = "AAC",
        subtitle = "Built-in FFmpeg AAC encoder",
        bitratesKbps = listOf(32, 48, 64, 96, 128, 160, 192, 256, 320, 384, 512),
        defaultBitrateKbps = 128,
    ),
    OPUS(
        id = "libopus",
        label = "Opus",
        subtitle = "Modern open-source lossy codec",
        bitratesKbps = listOf(16, 24, 32, 48, 64, 80, 96, 128, 160, 192, 256, 320, 384, 510),
        defaultBitrateKbps = 128,
    ),
    AC3(
        id = "ac3",
        label = "AC3",
        subtitle = "Dolby Digital surround format",
        bitratesKbps = listOf(64, 96, 128, 160, 192, 224, 256, 320, 384, 448, 512, 640),
        defaultBitrateKbps = 192,
    ),
    EAC3(
        id = "eac3",
        label = "EAC3",
        subtitle = "Dolby Digital Plus format",
        bitratesKbps = listOf(64, 96, 128, 160, 192, 224, 256, 320, 384, 448, 512, 640),
        defaultBitrateKbps = 192,
    ),
    FLAC("flac", "FLAC", "Lossless compressed audio", isLossless = true),
    ALAC("alac", "ALAC", "Apple Lossless audio", isLossless = true),
    PCM_S16("pcm_s16le", "PCM 16-bit", "Uncompressed WAV audio", isLossless = true),
    PCM_S24("pcm_s24le", "PCM 24-bit", "Studio uncompressed audio", isLossless = true),
    PCM_F32("pcm_f32le", "PCM 32-bit Float", "Float uncompressed audio", isLossless = true),
    ;

    companion object {
        fun fromRawCodec(raw: String): AudioCodecOption = when (raw.trim().lowercase(Locale.ROOT)) {
            "copy" -> COPY
            "mute" -> MUTE
            "libfdk_aac", "libfdk_aac_he", "libfdk_aac_hev2", "fdk_aac" -> FDK_AAC
            "libfdk_xhe_aac", "xhe_aac" -> XHE_AAC
            "aac" -> AAC
            "libopus", "opus" -> OPUS
            "ac3" -> AC3
            "eac3", "ec3" -> EAC3
            "flac" -> FLAC
            "alac" -> ALAC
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
    var selectedCodec by mutableStateOf(AudioCodecOption.FDK_AAC)
        private set

    var fdkProfile by mutableStateOf(FdkAacProfile.LC)
        private set

    var rateMode by mutableStateOf(AudioRateMode.CBR)
        private set

    var bitrateKbps by mutableIntStateOf(128)
        private set

    var fdkVbrLevel by mutableIntStateOf(3) // 1..5
        private set

    var replaceEnabled by mutableStateOf(false)
        private set

    var pickedAudio by mutableStateOf<PickedAudio?>(null)
        private set

    var isProbingAudio by mutableStateOf(false)
        private set

    private var launchAudioPicker: (() -> Unit)? = null

    val isMute: Boolean
        get() = selectedCodec == AudioCodecOption.MUTE

    val canToggleReplace: Boolean
        get() = !isMute

    val supportedRateModes: List<AudioRateMode>
        get() = when (selectedCodec) {
            AudioCodecOption.FDK_AAC -> listOf(AudioRateMode.CBR, AudioRateMode.VBR)
            AudioCodecOption.OPUS -> listOf(AudioRateMode.CBR, AudioRateMode.VBR, AudioRateMode.CVBR)
            else -> emptyList()
        }

    val showProfileRow: Boolean
        get() = selectedCodec == AudioCodecOption.FDK_AAC

    val showFdkVbrSelector: Boolean
        get() = selectedCodec == AudioCodecOption.FDK_AAC && rateMode == AudioRateMode.VBR

    val showBitrateRow: Boolean
        get() = when {
            selectedCodec == AudioCodecOption.COPY || selectedCodec == AudioCodecOption.MUTE -> false
            selectedCodec.isLossless -> false
            showFdkVbrSelector -> false
            else -> true
        }

    val availableBitratesKbps: List<Int>
        get() = when (selectedCodec) {
            AudioCodecOption.FDK_AAC -> fdkProfile.bitratesKbps
            else -> selectedCodec.bitratesKbps
        }

    val resolvedFfmpegCodec: String
        get() = when (selectedCodec) {
            AudioCodecOption.FDK_AAC -> fdkProfile.ffmpegCodec
            AudioCodecOption.MUTE -> "copy"
            else -> selectedCodec.id
        }

    val resolvedAudioMode: String
        get() = when {
            isMute -> "mute"
            replaceEnabled -> "replace"
            selectedCodec == AudioCodecOption.COPY -> "copy"
            else -> "encode"
        }

    val resolvedVbrMode: String?
        get() = when (selectedCodec) {
            AudioCodecOption.FDK_AAC -> if (rateMode == AudioRateMode.VBR) fdkVbrLevel.toString() else null
            AudioCodecOption.OPUS -> when (rateMode) {
                AudioRateMode.CBR -> "off"
                AudioRateMode.CVBR -> "constrained"
                AudioRateMode.VBR -> "on"
            }
            else -> null
        }

    val attachedBadgeName: String?
        get() = if (replaceEnabled && !isMute) pickedAudio?.displayName else null

    fun resolvedAudioSourcePath(): String? =
        if (replaceEnabled && !isMute) pickedAudio?.localPath else null

    internal fun attachAudioPicker(launcher: () -> Unit) {
        launchAudioPicker = launcher
    }

    fun openAudioPicker() {
        launchAudioPicker?.invoke()
    }

    internal fun handleAudioPicked(uri: Uri?) {
        if (uri == null) return
        isProbingAudio = true
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                AeroshiMediaHelper.importAndProbeAudio(context, uri)
            }
            isProbingAudio = false
            result.onSuccess { audio ->
                pickedAudio = audio
                haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
            }.onFailure { err ->
                Toast.makeText(
                    context,
                    err.message ?: context.getString(R.string.toast_audio_read_failed),
                    Toast.LENGTH_SHORT,
                ).show()
            }
        }
    }

    fun onReplaceToggle(enabled: Boolean) {
        if (!canToggleReplace) return
        replaceEnabled = enabled
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun clearPickedAudio() {
        pickedAudio = null
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun onSelectCodec(option: AudioCodecOption) {
        selectedCodec = option
        if (option == AudioCodecOption.MUTE) {
            replaceEnabled = false
        }
        when (option) {
            AudioCodecOption.FDK_AAC -> {
                if (rateMode == AudioRateMode.CVBR) rateMode = AudioRateMode.CBR
                bitrateKbps = snapNearest(bitrateKbps, fdkProfile.bitratesKbps, fdkProfile.defaultBitrateKbps)
            }
            AudioCodecOption.OPUS -> {
                if (rateMode !in supportedRateModes) rateMode = AudioRateMode.VBR
                bitrateKbps = snapNearest(bitrateKbps, option.bitratesKbps, option.defaultBitrateKbps)
            }
            else -> {
                rateMode = AudioRateMode.CBR
                if (option.bitratesKbps.isNotEmpty()) {
                    bitrateKbps = snapNearest(bitrateKbps, option.bitratesKbps, option.defaultBitrateKbps)
                }
            }
        }
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun onSelectFdkProfile(profile: FdkAacProfile) {
        fdkProfile = profile
        bitrateKbps = profile.defaultBitrateKbps
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun onSelectRateMode(mode: AudioRateMode) {
        if (mode !in supportedRateModes) return
        rateMode = mode
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun onSelectBitrate(kbps: Int) {
        bitrateKbps = kbps
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun onSelectFdkVbrLevel(level: Int) {
        fdkVbrLevel = level.coerceIn(1, 5)
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun applyFromPreset(rawCodec: String, rawBitrateKbps: Int) {
        val option = AudioCodecOption.fromRawCodec(rawCodec)
        selectedCodec = option
        when (rawCodec.trim().lowercase(Locale.ROOT)) {
            "libfdk_aac_he", "fdk_aac_he", "aac_he" -> fdkProfile = FdkAacProfile.HE
            "libfdk_aac_hev2", "fdk_aac_hev2", "aac_he_v2" -> fdkProfile = FdkAacProfile.HE_V2
            "libfdk_aac", "fdk_aac", "aac_lc" -> fdkProfile = FdkAacProfile.LC
        }
        rateMode = if (option == AudioCodecOption.OPUS) AudioRateMode.VBR else AudioRateMode.CBR
        val list = availableBitratesKbps
        if (list.isNotEmpty()) {
            bitrateKbps = snapNearest(rawBitrateKbps, list, option.defaultBitrateKbps)
        }
    }

    fun containerWarning(containerExt: String): String? {
        if (isMute) return null
        if (selectedCodec == AudioCodecOption.COPY) {
            if (replaceEnabled && pickedAudio != null) {
                val ext = containerExt.trim().trimStart('.').lowercase(Locale.ROOT)
                val srcCodec = pickedAudio!!.codec.lowercase(Locale.ROOT)
                if (ext == "mp4" && srcCodec in setOf("opus", "vorbis", "pcm")) {
                    return "Replaced ${srcCodec.uppercase(Locale.ROOT)} copy may fail in .$ext. Switch to MKV or re-encode."
                }
                return validateAudioForContainer(srcCodec, ext)
            }
            return null
        }
        return validateAudioForContainer(resolvedFfmpegCodec, containerExt)
    }

    private fun snapNearest(target: Int, options: List<Int>, fallback: Int): Int {
        if (options.isEmpty()) return fallback
        if (target <= 0) return fallback
        return options.minByOrNull { kotlin.math.abs(it - target) } ?: fallback
    }
}

@Composable
fun rememberAudioTrackState(): AudioTrackState {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    val scope = rememberCoroutineScope()

    val state = remember(context, haptic, scope) {
        AudioTrackState(
            context = context,
            haptic = haptic,
            scope = scope,
        )
    }

    val audioPicker = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        state.handleAudioPicked(uri)
    }

    SideEffect {
        state.attachAudioPicker {
            audioPicker.launch(arrayOf("audio/*", "video/*"))
        }
    }

    return state
}
