package com.scott.aeroshi.logics

import androidx.compose.runtime.*
import com.scott.aeroshi.presets.ImageCodec

@Stable
class TwoAdvancedState(private val generalState: TwoGeneralState) {
    val activeCodec: ImageCodec get() = generalState.imageCodec
    val isAvif: Boolean get() = activeCodec == ImageCodec.AVIF
    val isJpg: Boolean get() = activeCodec == ImageCodec.JPG
    val isPng: Boolean get() = activeCodec == ImageCodec.PNG
    val controlsEnabled: Boolean get() = generalState.controlsEnabled

    // Common
    var scaleAlgo by mutableStateOf("lanczos"); private set
    var bitDepth by mutableIntStateOf(8); private set
    var chroma by mutableStateOf("4:2:0"); private set
    var stripMetadata by mutableStateOf(true); private set

    // AVIF
    var avifEnableQm by mutableStateOf(true); private set
    var avifQmMin by mutableIntStateOf(0); private set
    var avifQmMax by mutableIntStateOf(15); private set
    var avifSharpness by mutableIntStateOf(0); private set
    var avifCdef by mutableStateOf(true); private set
    var avifRestoration by mutableStateOf(true); private set
    var avifPalette by mutableStateOf(false); private set
    var avifIntraBc by mutableStateOf(false); private set
    var avifAqMode by mutableIntStateOf(0); private set
    var avifDeltaQMode by mutableIntStateOf(0); private set
    var avifTune by mutableStateOf("ssim"); private set
    var avifTuneContent by mutableStateOf("default"); private set

    // JPG
    var jpgQmin by mutableIntStateOf(2); private set
    var jpgQmax by mutableIntStateOf(31); private set
    var jpgHuffmanOpt by mutableStateOf(true); private set
    var jpgMbd by mutableStateOf("rd"); private set

    // PNG
    var pngUsePalette by mutableStateOf(false); private set
    var pngReserveTransparent by mutableStateOf(true); private set
    var pngMaxColors by mutableIntStateOf(256); private set
    var pngDither by mutableStateOf("sierra2_4a"); private set
    var pngPredictor by mutableStateOf("mixed"); private set
    var pngDpi by mutableIntStateOf(0); private set

    private fun markDirty() {
        generalState.syncDirtyState()
    }

    // Common handlers
    fun onSelectScaleAlgo(v: String) { scaleAlgo = v; markDirty() }
    fun onSelectBitDepth(v: Int) { bitDepth = v; markDirty() }
    fun onSelectChroma(v: String) { chroma = v; markDirty() }
    fun onStripMetadataToggle(v: Boolean) { stripMetadata = v; markDirty() }
        if (!isHeic) { stripMetadata = v; markDirty() }
    }

    // AVIF handlers
    fun onAvifEnableQmToggle(v: Boolean) { avifEnableQm = v; markDirty() }
    fun onAvifQmMinChange(v: Int) { avifQmMin = v.coerceIn(0, avifQmMax); markDirty() }
    fun onAvifQmMaxChange(v: Int) { avifQmMax = v.coerceIn(avifQmMin, 15); markDirty() }
    fun onAvifSharpnessChange(v: Int) { avifSharpness = v.coerceIn(0, 7); markDirty() }
    fun onAvifCdefToggle(v: Boolean) { avifCdef = v; markDirty() }
    fun onAvifRestorationToggle(v: Boolean) { avifRestoration = v; markDirty() }
    fun onAvifPaletteToggle(v: Boolean) { avifPalette = v; markDirty() }
    fun onAvifIntraBcToggle(v: Boolean) { avifIntraBc = v; markDirty() }
    fun onAvifAqModeChange(v: Int) { avifAqMode = v; markDirty() }
    fun onAvifDeltaQModeChange(v: Int) { avifDeltaQMode = v; markDirty() }
    fun onAvifTuneChange(v: String) { avifTune = v; markDirty() }
    fun onAvifTuneContentChange(v: String) { avifTuneContent = v; markDirty() }

    // JPG handlers
    fun onJpgQminChange(v: Int) { jpgQmin = v.coerceIn(1, jpgQmax); markDirty() }
    fun onJpgQmaxChange(v: Int) { jpgQmax = v.coerceIn(jpgQmin, 31); markDirty() }
    fun onJpgHuffmanOptToggle(v: Boolean) { jpgHuffmanOpt = v; markDirty() }
    fun onJpgMbdChange(v: String) { jpgMbd = v; markDirty() }

    // PNG handlers
    fun onPngUsePaletteToggle(v: Boolean) { pngUsePalette = v; markDirty() }
    fun onPngReserveTransparentToggle(v: Boolean) { pngReserveTransparent = v; markDirty() }
    fun onPngMaxColorsChange(v: Int) { pngMaxColors = v.coerceIn(2, 256); markDirty() }
    fun onPngDitherChange(v: String) { pngDither = v; markDirty() }
    fun onPngPredictorChange(v: String) { pngPredictor = v; markDirty() }
    fun onPngDpiChange(v: Int) { pngDpi = v.coerceIn(0, 2400); markDirty() }

    companion object {
        val SCALE_ALGOS = listOf("lanczos", "bicubic", "bilinear", "neighbor", "area", "spline")
        val BIT_DEPTHS = listOf(8, 10)
        val CHROMAS = listOf("4:2:0", "4:2:2", "4:4:4")
        val AVIF_TUNES = listOf("ssim", "psnr")
        val AVIF_TUNE_CONTENTS = listOf("default", "screen", "film")
        val JPG_MBDS = listOf("simple", "bits", "rd")
        val PNG_DITHERS = listOf("sierra2_4a", "floyd_steinberg", "bayer", "none")
        val PNG_PREDICTORS = listOf("none", "sub", "up", "avg", "paeth", "mixed")
    }
}

@Composable
fun rememberTwoAdvancedState(generalState: TwoGeneralState): TwoAdvancedState =
    remember(generalState) { TwoAdvancedState(generalState) }
