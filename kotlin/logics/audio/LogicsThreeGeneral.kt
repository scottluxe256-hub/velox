package com.scott.aeroshi.logics

import androidx.compose.runtime.*
import com.scott.aeroshi.presets.AudioCodec
import java.util.Locale

enum class AudioOutputContainer(val ext: String, val label: String) {
    M4A("m4a", "M4A"),
    OPUS("opus", "OPUS"),
    OGG("ogg", "OGG"),
    FLAC("flac", "FLAC"),
    WAV("wav", "WAV"),
    AC3("ac3", "AC3"),
    EAC3("eac3", "EAC3"),
}

@Stable
class ThreeGeneralState(val topState: ThreeTopState) {
    var audioCodec by mutableStateOf(AudioCodec.FDK_AAC); private set
    var container by mutableStateOf(AudioOutputContainer.M4A); private set
    var bitrateKbps by mutableIntStateOf(128); private set
    var vbrMode by mutableStateOf("cbr"); private set
    var sampleRate by mutableIntStateOf(48_000); private set
    var channels by mutableStateOf("keep"); private set
    var bitDepth by mutableIntStateOf(16); private set
    var useSoxr by mutableStateOf(true); private set
    var stripMetadata by mutableStateOf(true); private set
    var customTitle by mutableStateOf(""); private set

    var isCustom by mutableStateOf(false); private set
    var activeConfigName by mutableStateOf("Manual"); private set
    var sourcePresetName by mutableStateOf<String?>(null); private set
    var hasImportedSnapshot by mutableStateOf(false); private set
    var lastPresetEffectKey: Pair<Int, Boolean>? = null

    val hasInput: Boolean get() = topState.hasInput
    val controlsEnabled: Boolean get() = !topState.isCompressing
    val canResetToSource: Boolean get() = isCustom && topState.presetsEnabled

    val isLossless: Boolean get() = audioCodec.isLossless
    val isPcm: Boolean get() = audioCodec.isPcm
    val isFlac: Boolean get() = audioCodec == AudioCodec.FLAC
    val supportsVbr: Boolean get() = audioCodec in setOf(
        AudioCodec.FDK_AAC, AudioCodec.FDK_AAC_HE, AudioCodec.FDK_AAC_HE_V2, AudioCodec.OPUS
    )
    val channelsLockedStereo: Boolean get() = audioCodec == AudioCodec.FDK_AAC_HE_V2

    val allowedContainers: List<AudioOutputContainer>
        get() = when {
            audioCodec.isPcm -> listOf(AudioOutputContainer.WAV)
            audioCodec == AudioCodec.FLAC -> listOf(AudioOutputContainer.FLAC)
            audioCodec == AudioCodec.OPUS -> listOf(AudioOutputContainer.OPUS, AudioOutputContainer.OGG)
            audioCodec == AudioCodec.AC3 -> listOf(AudioOutputContainer.AC3)
            audioCodec == AudioCodec.EAC3 -> listOf(AudioOutputContainer.EAC3)
            else -> listOf(AudioOutputContainer.M4A)
        }

    val allowedSampleRates: List<Int>
        get() = when (audioCodec) {
            AudioCodec.OPUS -> listOf(8_000, 12_000, 16_000, 24_000, 48_000)
            AudioCodec.AC3, AudioCodec.EAC3, AudioCodec.FDK_AAC_HE_V2 -> listOf(32_000, 44_100, 48_000)
            AudioCodec.FDK_AAC_HE -> listOf(16_000, 22_050, 24_000, 32_000, 44_100, 48_000)
            AudioCodec.FDK_XHE_AAC -> listOf(8_000, 12_000, 16_000, 22_050, 24_000, 32_000, 44_100, 48_000)
            else -> listOf(8_000, 11_025, 12_000, 16_000, 22_050, 24_000, 32_000, 44_100, 48_000, 64_000, 88_200, 96_000)
        }

    val bitrateRange: IntRange
        get() = when (audioCodec) {
            AudioCodec.FDK_AAC, AudioCodec.AAC -> 32..512
            AudioCodec.FDK_AAC_HE -> 24..128
            AudioCodec.FDK_AAC_HE_V2 -> 16..64
            AudioCodec.FDK_XHE_AAC -> 12..512
            AudioCodec.OPUS -> 12..510
            AudioCodec.AC3, AudioCodec.EAC3 -> 64..640
            else -> 0..0
        }

    private fun markModified() {
        if (topState.presetsEnabled) isCustom = true
    }

    fun onSelectCodec(codec: AudioCodec) {
        audioCodec = codec
        if (container !in allowedContainers) container = allowedContainers.first()
        if (sampleRate !in allowedSampleRates) sampleRate = 48_000
        if (!codec.isLossless) {
            bitrateKbps = bitrateKbps.coerceIn(bitrateRange)
        }
        if (codec == AudioCodec.FDK_AAC_HE_V2) {
            channels = "stereo"
        }
        if (!supportsVbr) vbrMode = "cbr"
        markModified()
    }

    fun onSelectContainer(c: AudioOutputContainer) { container = c; markModified() }
    fun onBitrateChange(v: Int) { bitrateKbps = v.coerceIn(bitrateRange); markModified() }
    fun onSelectVbrMode(mode: String) { vbrMode = mode; markModified() }
    fun onSelectSampleRate(sr: Int) { sampleRate = sr; markModified() }
    fun onSelectChannels(ch: String) { if (!channelsLockedStereo) { channels = ch; markModified() } }
    fun onSelectBitDepth(bits: Int) { bitDepth = bits; markModified() }
    fun onSoxrToggle(enabled: Boolean) { useSoxr = enabled; markModified() }
    fun onStripMetadataToggle(enabled: Boolean) { stripMetadata = enabled; markModified() }
    fun onTitleChange(title: String) { customTitle = title; markModified() }

    private fun markModified() {
        if (topState.presetsEnabled) {
            isCustom = true
            activeConfigName = "Custom"
        }
    }

    fun applyPreset(preset: AudioPresetTemplate) {
        activeConfigName = preset.title
        sourcePresetName = preset.title
        isCustom = false
        hasImportedSnapshot = false
    }

    fun onPresetsDisabled() {
        activeConfigName = "Manual"
        sourcePresetName = null
        isCustom = false
    }

    fun resetToSourcePreset() {
        if (topState.presetsEnabled) applyPreset(topState.activePreset)
    }

    fun buildCompressSublabel(): String {
        val codecShort = audioCodec.name.replace("FDK_", "").replace("_", " ")
        return "$codecShort · ${container.label}"
    }

    fun validateBeforeCompress(): String? = null

    fun buildExportSnapshot(): Pair<PresetConfig, String> {
        val cfg = PresetConfig(
            jobMode = "audio",
            audioMode = "encode",
            audioCodec = audioCodec.ffmpegEncoder,
            audioBitrateKbps = if (isLossless) null else bitrateKbps,
            audioVbrMode = if (supportsVbr && vbrMode != "cbr") vbrMode else null,
            sampleRate = sampleRate,
            audioChannels = if (channelsLockedStereo) "stereo" else channels,
            audioBitDepth = if (isFlac) bitDepth else null,
            useSoxr = useSoxr,
            stripMetadata = stripMetadata,
            title = customTitle.trim().takeIf { it.isNotEmpty() },
            outputExt = container.ext,
            sourcePreset = if (topState.presetsEnabled) topState.activePreset.id else null,
        )
        return cfg to container.ext
    }

    fun applyFullSnapshot(cfg: PresetConfig): String? {
        AudioCodec.parse(cfg.audioCodec).onSuccess { onSelectCodec(it) }
        cfg.outputExt?.let { ext ->
            AudioOutputContainer.entries.firstOrNull { it.ext.equals(ext, true) }?.let { container = it }
        }
        cfg.audioBitrateKbps?.let { if (!isLossless) bitrateKbps = it.coerceIn(bitrateRange) }
        vbrMode = cfg.audioVbrMode ?: "cbr"
        cfg.sampleRate?.let { if (it in allowedSampleRates) sampleRate = it }
        cfg.audioChannels?.let { if (!channelsLockedStereo) channels = it.lowercase(Locale.ROOT) }
        cfg.audioBitDepth?.let { if (it == 16 || it == 24) bitDepth = it }
        useSoxr = cfg.useSoxr
        stripMetadata = cfg.stripMetadata
        customTitle = cfg.title.orEmpty()
        hasImportedSnapshot = true
        isCustom = true
        return null
    }
}

@Composable
fun rememberThreeGeneralState(topState: ThreeTopState): ThreeGeneralState {
    return remember(topState) { ThreeGeneralState(topState) }
}
