package com.scott.aeroshi.logics

import android.content.Context
import androidx.compose.runtime.*
import androidx.compose.ui.hapticfeedback.HapticFeedback
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalHapticFeedback
import com.scott.aeroshi.presets.ImageCodec
import com.scott.aeroshi.ui.PhotoPresetTemplate
import java.util.Locale

private data class PhotoPresetSnapshot(
    val imageCodec: ImageCodec,
    val shortSide: Int?,
    val quality: Int,
    val effort: Int,
    val lossless: Boolean,
    val keepAlpha: Boolean,
    val bgColor: String,
)

@Stable
class TwoGeneralState(
    private val context: Context,
    private val haptic: HapticFeedback,
    val twoTopState: TwoTopState,
) {
    var imageCodec by mutableStateOf(ImageCodec.WEBP); private set
    var shortSide by mutableStateOf<Int?>(null); private set
    var quality by mutableIntStateOf(85); private set
    var effort by mutableIntStateOf(6); private set
    var lossless by mutableStateOf(false); private set
    var keepAlpha by mutableStateOf(true); private set
    var bgColor by mutableStateOf("#FFFFFF"); private set

    var activeConfigName by mutableStateOf("Signature"); private set
    var sourcePresetId by mutableStateOf<String?>("signature"); private set
    var sourcePresetName by mutableStateOf<String?>("Signature"); private set
    var hasImportedSnapshot by mutableStateOf(false); private set
    var isManualModified by mutableStateOf(false); private set

    private var baselineSnapshot: PhotoPresetSnapshot? = null
    internal var lastPresetEffectKey: Pair<Int, Boolean>? = null

    val hasPhoto: Boolean get() = twoTopState.pickedPhoto != null
    val controlsEnabled: Boolean get() = !twoTopState.isCompressing
    val isCustom: Boolean get() = isManualModified || sourcePresetId == "custom" || (baselineSnapshot != null && currentSnapshot() != baselineSnapshot)
    val canResetToSource: Boolean get() = isCustom && (sourcePresetId != null || baselineSnapshot != null)

    val outputExt: String get() = imageCodec.defaultExt
    val supportsLossless: Boolean get() = imageCodec != ImageCodec.JPG
    val showEffort: Boolean get() = imageCodec != ImageCodec.JPG
    val effortRange: IntRange
        get() = when (imageCodec) {
            ImageCodec.AVIF -> 0..8
            ImageCodec.WEBP -> 0..6
            ImageCodec.PNG -> 0..9
            ImageCodec.JPG -> 0..0
        }
    val showAlphaSection: Boolean
        get() = imageCodec == ImageCodec.JPG || (twoTopState.pickedPhoto?.hasAlpha == true)

    private fun tick() = haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    private fun currentSnapshot() = PhotoPresetSnapshot(imageCodec, shortSide, quality, effort, lossless, keepAlpha, bgColor)
    private fun mutateDirty(block: () -> Unit) {
        block()
        syncDirtyState()
        tick()
    }

    internal fun syncDirtyState() {
        val base = baselineSnapshot ?: run {
            isManualModified = true
            activeConfigName = "Custom"
            return
        }
        if (currentSnapshot() == base) {
            isManualModified = false
            activeConfigName = sourcePresetName ?: "Signature"
        } else {
            isManualModified = true
            activeConfigName = "Custom"
        }
    }

    fun onSelectCodec(codec: ImageCodec) = mutateDirty {
        imageCodec = codec
        if (codec == ImageCodec.JPG) {
            lossless = false
            keepAlpha = false
        } else {
            keepAlpha = true
        }
        effort = effort.coerceIn(effortRange.first, effortRange.last)
    }

    fun onSelectResolution(value: Int?) = mutateDirty { shortSide = value }
    fun onQualityChange(value: Int) {
        quality = value.coerceIn(0, 100)
        syncDirtyState()
    }
    fun onEffortChange(value: Int) {
        effort = value.coerceIn(effortRange.first, effortRange.last)
        syncDirtyState()
    }
    fun onLosslessToggle(enabled: Boolean) {
        if (!supportsLossless) return
        mutateDirty { lossless = enabled }
    }
    fun onKeepAlphaToggle(enabled: Boolean) = mutateDirty { keepAlpha = enabled }
    fun onSelectBgColor(hex: String) = mutateDirty { bgColor = hex }

    fun applyPreset(preset: PhotoPresetTemplate) {
        hasImportedSnapshot = false
        sourcePresetId = preset.tuneProfile
        sourcePresetName = preset.title
        activeConfigName = preset.title
        quality = preset.defaultQuality.coerceIn(0, 100)
        effort = when (imageCodec) {
            ImageCodec.AVIF -> preset.defaultEffortAvif
            ImageCodec.WEBP -> preset.defaultEffortWebp
            ImageCodec.PNG -> preset.defaultEffortPng
            ImageCodec.JPG -> 0
        }.coerceIn(effortRange.first, effortRange.last)
        lossless = preset.preferLossless && supportsLossless
        baselineSnapshot = currentSnapshot()
    }

    fun onPresetsDisabled() {
        if (!isCustom && !hasImportedSnapshot) {
            activeConfigName = "Manual"
            sourcePresetId = null
            sourcePresetName = null
            baselineSnapshot = null
        }
    }

    fun resetToSourcePreset() {
        val matched = sourcePresetId?.let { id -> twoTopState.presets.firstOrNull { it.tuneProfile == id } }
        if (matched != null) {
            applyPreset(matched)
            tick()
            return
        }
        val b = baselineSnapshot ?: return
        imageCodec = b.imageCodec
        shortSide = b.shortSide
        quality = b.quality
        effort = b.effort
        lossless = b.lossless
        keepAlpha = b.keepAlpha
        bgColor = b.bgColor
        activeConfigName = sourcePresetName ?: "Signature"
        tick()
    }

    internal fun onPhotoPickedChanged() {
        val p = twoTopState.pickedPhoto ?: return
        if (!twoTopState.presetsEnabled && !isCustom && !hasImportedSnapshot) {
            val ext = p.displayName.substringAfterLast('.', "").lowercase(Locale.ROOT)
            imageCodec = when (ext) {
                "avif" -> ImageCodec.AVIF
                "png" -> ImageCodec.PNG
                "jpg", "jpeg" -> ImageCodec.JPG
                else -> ImageCodec.WEBP
            }
            if (imageCodec == ImageCodec.JPG) {
                lossless = false
                keepAlpha = false
            }
            activeConfigName = "Input Match"
            sourcePresetId = null
            sourcePresetName = null
            baselineSnapshot = null
        }
    }

    fun validateBeforeCompress(): String? = null

    fun buildExportSnapshot(): Pair<PresetConfig, String> = buildPresetConfig() to outputExt
    fun applyFullSnapshot(cfg: PresetConfig): String? {
        val parsedCodec = ImageCodec.entries.firstOrNull {
            it.name.equals(cfg.imageCodec, ignoreCase = true)
        } ?: imageCodec

        imageCodec = parsedCodec
        shortSide = cfg.shortSide
        quality = (cfg.imageQuality ?: quality).coerceIn(0, 100)
        effort = (cfg.imageEffort ?: effort).coerceIn(effortRange.first, effortRange.last)
        lossless = supportsLossless && cfg.imageLossless
        keepAlpha = imageCodec != ImageCodec.JPG && cfg.imageKeepAlpha
        bgColor = cfg.imageBgColor ?: bgColor

        sourcePresetId = cfg.sourcePreset ?: "custom"
        sourcePresetName = cfg.name.ifBlank { "Custom" }
        activeConfigName = sourcePresetName ?: "Custom"
        hasImportedSnapshot = true
        baselineSnapshot = currentSnapshot()
        return null
    }
    fun buildPresetConfig(): PresetConfig = PresetConfig(
        name = activeConfigName,
        jobMode = "image",
        imageCodec = imageCodec.name.lowercase(Locale.ROOT),
        imageQuality = quality.coerceIn(0, 100),
        imageEffort = if (showEffort) effort else null,
        imageLossless = supportsLossless && lossless,
        imageKeepAlpha = imageCodec != ImageCodec.JPG && keepAlpha,
        imageBgColor = bgColor,
        shortSide = shortSide,
        outputExt = outputExt,
        sourcePreset = sourcePresetId?.takeIf { it != "custom" },
    )

    fun buildCompressSublabel(): String {
        if (!hasPhoto && !twoTopState.presetsEnabled && !hasImportedSnapshot) return "— · —"
        val metric = when {
            lossless && supportsLossless -> "Lossless"
            imageCodec == ImageCodec.PNG -> "Lv $effort"
            else -> "Q $quality"
        }
        return "${imageCodec.name} · $metric"
    }
}

@Composable
fun rememberTwoGeneralState(twoTopState: TwoTopState): TwoGeneralState {
    val context = LocalContext.current
    val haptic = LocalHapticFeedback.current
    return remember(context, haptic, twoTopState) {
        TwoGeneralState(context, haptic, twoTopState)
    }
}
