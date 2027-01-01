package com.scott.aeroshi.logics

import androidx.compose.runtime.*
import com.scott.aeroshi.presets.*
import org.json.JSONObject

enum class OutputSheet {
    CONTAINER, COLOR_SPACE, COLOR_RANGE, PIX_FMT,
    SCALE_ALGO, PROFILE, AUDIO_PRESET, SAMPLE_RATE,
}

data class VideoOutputState(
    val outputExt: String = "mp4",
    val stripMetadata: Boolean = true,
    val title: String = "",
    val tagHvc1: Boolean = true,
    val colorSpace: ColorSpace = ColorSpace.BT709,
    val colorRange: ColorRange = ColorRange.LIMITED,
    val pixFmt: String = "yuv420p",
    val scaleAlgo: ScaleAlgo = ScaleAlgo.SPLINE,
    val profile: Profile = Profile.AUTO,
    val fixCfrSetpts: Boolean = false,
    val useMinterpolate: Boolean = false,
    val isHdr10: Boolean = false,
    val audioPresetEnabled: Boolean = false,
    val audioTuneProfile: AudioTuneProfile = AudioTuneProfile.SIGNATURE,
    val sampleRate: Int = 48_000,
    val audioChannels: String = "keep",
    val useSoxr: Boolean = true,
    val extraStereoEnabled: Boolean = false,
    val extraStereoWidth: Float = 1.25f,
    val padAudioToVideo: Boolean = false,
    val videoPreset: PresetName = PresetName.NONE,
    val encoderRefinementEnabled: Boolean = false,
    val subme: Int = 2,
    val merange: Int = 16,
)

fun allowedContainersFor(codec: VideoCodec): List<String> = when (codec) {
    VideoCodec.VP9 -> listOf("webm", "mkv")
    VideoCodec.AV1_SVT -> listOf("mp4", "mkv", "webm")
    VideoCodec.H264, VideoCodec.H265, VideoCodec.H264_MC, VideoCodec.HEVC_MC -> listOf("mp4", "mkv", "mov")
}

fun allowedPixFmtsFor(codec: VideoCodec): List<String> = when (codec) {
    VideoCodec.H264_MC, VideoCodec.HEVC_MC -> listOf("nv12", "p010le", "yuv420p", "yuv420p10le")
    else -> listOf("yuv420p", "yuv420p10le")
}

fun allowedProfilesFor(codec: VideoCodec): List<Profile> = when (codec) {
    VideoCodec.H264 -> listOf(Profile.AUTO, Profile.BASELINE, Profile.MAIN, Profile.HIGH, Profile.HIGH10)
    VideoCodec.H265 -> listOf(Profile.AUTO, Profile.MAIN, Profile.MAIN10)
    VideoCodec.VP9 -> listOf(Profile.AUTO, Profile.VP9_0, Profile.VP9_2)
    VideoCodec.H264_MC -> listOf(Profile.AUTO, Profile.BASELINE, Profile.MAIN, Profile.HIGH)
    VideoCodec.HEVC_MC -> listOf(Profile.AUTO, Profile.MAIN, Profile.MAIN10)
    VideoCodec.AV1_SVT -> listOf(Profile.AUTO)
}

fun allowedSampleRates(audioCodec: AudioCodec): List<Int> = when (audioCodec) {
    AudioCodec.OPUS -> listOf(48_000, 24_000, 16_000, 12_000, 8_000)
    AudioCodec.AC3, AudioCodec.EAC3, AudioCodec.FDK_AAC_HE_V2 -> listOf(48_000, 44_100, 32_000)
    AudioCodec.FDK_AAC_HE -> listOf(48_000, 44_100, 32_000, 24_000, 22_050, 16_000)
    AudioCodec.FDK_XHE_AAC -> listOf(48_000, 44_100, 32_000, 24_000, 22_050, 16_000, 12_000, 8_000)
    AudioCodec.FDK_AAC, AudioCodec.AAC -> listOf(96_000, 88_200, 64_000, 48_000, 44_100, 32_000, 24_000, 16_000)
    AudioCodec.FLAC, AudioCodec.ALAC, AudioCodec.PCM_S16LE, AudioCodec.PCM_S24LE, AudioCodec.PCM_F32LE ->
        listOf(192_000, 176_400, 96_000, 88_200, 48_000, 44_100, 32_000)
}

fun pixFmtLabel(pixFmt: String): String = when (pixFmt) {
    "yuv420p" -> "8-bit (yuv420p)"
    "yuv420p10le" -> "10-bit (yuv420p10le)"
    "nv12" -> "8-bit HW (nv12)"
    "p010le" -> "10-bit HW (p010le)"
    else -> pixFmt
}

fun sampleRateLabel(sr: Int): String = when (sr) {
    192_000 -> "192 kHz"
    176_400 -> "176.4 kHz"
    96_000 -> "96 kHz"
    88_200 -> "88.2 kHz"
    64_000 -> "64 kHz"
    48_000 -> "48 kHz"
    44_100 -> "44.1 kHz"
    32_000 -> "32 kHz"
    24_000 -> "24 kHz"
    22_050 -> "22.05 kHz"
    16_000 -> "16 kHz"
    12_000 -> "12 kHz"
    8_000 -> "8 kHz"
    else -> "${sr / 1000} kHz"
}

fun VideoOutputState.applyNormalized(codec: VideoCodec, audioCodec: AudioCodec = AudioCodec.FDK_AAC): VideoOutputState {
    val validContainers = allowedContainersFor(codec)
    val validPixFmts = allowedPixFmtsFor(codec)
    val validProfiles = allowedProfilesFor(codec)
    val validSampleRates = allowedSampleRates(audioCodec)
    val normalizedTuneProfile = if (audioTuneProfile == AudioTuneProfile.CUSTOM) AudioTuneProfile.SIGNATURE else audioTuneProfile
    val normalizedSubme = when (codec) {
        VideoCodec.H264 -> subme.coerceIn(0, 11)
        VideoCodec.H265 -> subme.coerceIn(0, 7)
        else -> subme
    }
    val normalizedMerange = when (codec) {
        VideoCodec.H264 -> merange.coerceIn(4, 64)
        VideoCodec.H265 -> merange.coerceIn(0, 92)
        else -> merange
    }
    return copy(
        subme = normalizedSubme,
        merange = normalizedMerange,
        outputExt = if (outputExt in validContainers) outputExt else validContainers.first(),
        pixFmt = if (pixFmt in validPixFmts) pixFmt else validPixFmts.first(),
        profile = if (profile in validProfiles) profile else Profile.AUTO,
        sampleRate = if (sampleRate in validSampleRates) sampleRate else if (48_000 in validSampleRates) 48_000 else validSampleRates.first(),
        tagHvc1 = if (codec.isHevcFamily && outputExt in setOf("mp4", "mov")) tagHvc1 else false,
        isHdr10 = if (codec == VideoCodec.H265 && pixFmt == "yuv420p10le") isHdr10 else false,
        fixCfrSetpts = if (useMinterpolate) false else fixCfrSetpts,
        audioTuneProfile = normalizedTuneProfile,
        audioChannels = if (audioCodec == AudioCodec.FDK_AAC_HE || audioCodec == AudioCodec.FDK_AAC_HE_V2) {
            "keep"
        } else if (audioChannels in setOf("keep", "mono", "stereo")) {
            audioChannels
        } else {
            "keep"
        },
        extraStereoWidth = extraStereoWidth.coerceIn(1.0f, 1.6f),
    )
}

@Stable
class OneOutputState(private val generalState: OneGeneralState) {
    var data by mutableStateOf(VideoOutputState())
        private set

    val activeCodec: VideoCodec
        get() = when (generalState.videoCodec) {
            VideoCodecSpec.H264 -> VideoCodec.H264
            VideoCodecSpec.H264_HW -> VideoCodec.H264_MC
            VideoCodecSpec.H265_HW -> VideoCodec.HEVC_MC
            VideoCodecSpec.AV1, VideoCodecSpec.AV1_HW -> VideoCodec.AV1_SVT
            VideoCodecSpec.VP9, VideoCodecSpec.VP9_HW -> VideoCodec.VP9
            else -> VideoCodec.H265
        }

    val activeAudioCodec: AudioCodec
        get() = AudioCodec.parse(generalState.buildExportSnapshot().first.audioCodec)
            .getOrDefault(AudioCodec.FDK_AAC)

    fun update(next: VideoOutputState) {
        val normalized = next.applyNormalized(activeCodec, activeAudioCodec)
        val matchingPreset = findMatchingPreset(normalized)
        data = normalized.copy(videoPreset = matchingPreset ?: PresetName.CUSTOM)

        // Sinkronkan pilihan Output balik ke OneGeneralState
        generalState.onSelectOutputExt(normalized.outputExt)
        generalState.onSelectColorRange(normalized.colorRange.ffmpeg ?: "keep")
        generalState.onColorBt709Toggle(normalized.colorSpace == ColorSpace.BT709)
        generalState.onSelectPixFmt(normalized.pixFmt)
        generalState.onStripMetadataToggle(normalized.stripMetadata)
        generalState.onTitleChange(normalized.title.ifBlank { null })
        generalState.onFixCfrSetptsToggle(normalized.fixCfrSetpts)
        generalState.onMinterpolateToggle(normalized.useMinterpolate)

        val sourcePreset = generalState.sourcePresetId?.trim()?.uppercase()
            ?: generalState.tuneProfile.trim().uppercase()
        generalState.setOutputConfigMatchesSourcePreset(matchingPreset?.name == sourcePreset)
    }

    fun applyPreset(presetName: PresetName) {
        data = presetState(presetName).applyNormalized(activeCodec, activeAudioCodec)
        val sourcePreset = generalState.sourcePresetId?.trim()?.uppercase()
            ?: generalState.tuneProfile.trim().uppercase()
        generalState.setOutputConfigMatchesSourcePreset(presetName.name == sourcePreset)
    }

    private fun presetState(presetName: PresetName): VideoOutputState {
        val base = when (presetName) {
            PresetName.SIGNATURE -> VideoOutputState(
                outputExt = "mp4", colorSpace = ColorSpace.BT709, colorRange = ColorRange.LIMITED,
                pixFmt = "yuv420p", scaleAlgo = ScaleAlgo.SPLINE, tagHvc1 = true, stripMetadata = true,
            )
            PresetName.BALANCED -> VideoOutputState(
                outputExt = "mp4", colorSpace = ColorSpace.BT709, colorRange = ColorRange.LIMITED,
                pixFmt = "yuv420p", scaleAlgo = ScaleAlgo.SPLINE, tagHvc1 = true, stripMetadata = true,
            )
            PresetName.ANIME -> VideoOutputState(
                outputExt = "mkv", colorSpace = ColorSpace.BT709, colorRange = ColorRange.LIMITED,
                pixFmt = "yuv420p10le", scaleAlgo = ScaleAlgo.LANCZOS, tagHvc1 = false, stripMetadata = true,
            )
            PresetName.CINEMATIC -> VideoOutputState(
                outputExt = "mp4", colorSpace = ColorSpace.BT709, colorRange = ColorRange.LIMITED,
                pixFmt = "yuv420p10le", scaleAlgo = ScaleAlgo.LANCZOS, tagHvc1 = true, stripMetadata = true,
            )
            PresetName.SCREEN -> VideoOutputState(
                outputExt = "mp4", colorSpace = ColorSpace.BT709, colorRange = ColorRange.FULL,
                pixFmt = "yuv420p", scaleAlgo = ScaleAlgo.SPLINE, fixCfrSetpts = true, stripMetadata = true,
            )
            PresetName.ARCHIVE -> VideoOutputState(
                outputExt = "mkv", colorSpace = ColorSpace.BT709, colorRange = ColorRange.LIMITED,
                pixFmt = "yuv420p10le", scaleAlgo = ScaleAlgo.LANCZOS, stripMetadata = false,
            )
            PresetName.GAME -> VideoOutputState(
                outputExt = "mp4", colorSpace = ColorSpace.BT709, colorRange = ColorRange.LIMITED,
                pixFmt = "yuv420p", scaleAlgo = ScaleAlgo.SPLINE, fixCfrSetpts = true, stripMetadata = true,
            )
            PresetName.FAST -> VideoOutputState(
                outputExt = "mp4", colorSpace = ColorSpace.KEEP, colorRange = ColorRange.LIMITED,
                pixFmt = "yuv420p", scaleAlgo = ScaleAlgo.BILINEAR, stripMetadata = true,
            )
            PresetName.NONE, PresetName.CUSTOM -> VideoOutputState()
        }

        val spec = ALL_PRESETS.firstOrNull { it.id == presetName }
        val encoderTuning = when (activeCodec) {
            VideoCodec.H264, VideoCodec.H264_MC -> spec?.let { it.subme.first to it.merange.first }
            VideoCodec.H265, VideoCodec.HEVC_MC -> spec?.let { it.subme.second to it.merange.second }
            else -> null
        }

        return base.copy(
            videoPreset = presetName,
            encoderRefinementEnabled = encoderTuning != null,
            subme = encoderTuning?.first ?: base.subme,
            merange = encoderTuning?.second ?: base.merange,
        )
    }

    private fun findMatchingPreset(state: VideoOutputState): PresetName? {
        val comparable = state.copy(videoPreset = PresetName.NONE)
        val preferredPreset = state.videoPreset.takeUnless { it == PresetName.CUSTOM } ?: PresetName.NONE
        val candidates = listOf(preferredPreset, PresetName.NONE) + ALL_PRESETS.map { it.id }
        return candidates.firstOrNull { candidate ->
            presetState(candidate)
                .applyNormalized(activeCodec, activeAudioCodec)
                .copy(videoPreset = PresetName.NONE) == comparable
        }
    }

    fun applyEncoderOverrides(config: PresetConfig): PresetConfig {
        if (generalState.isVideoCopy) return config
        if (activeCodec != VideoCodec.H264 && activeCodec != VideoCodec.H265) return config
        if (!data.encoderRefinementEnabled) return config

        return config.copy(
            subme = data.subme,
            merange = data.merange,
        )
    }

    fun exportJson(): String = JSONObject().apply {
        put("video_preset", data.videoPreset.name)
        put("encoder_refinement_enabled", data.encoderRefinementEnabled)
        put("subme", data.subme)
        put("merange", data.merange)
        put("output_ext", data.outputExt)
        put("strip_metadata", data.stripMetadata)
        put("title", data.title)
        put("tag_hvc1", data.tagHvc1)
        put("color_space", data.colorSpace.name)
        put("color_range", data.colorRange.name)
        put("pix_fmt", data.pixFmt)
        put("scale_algo", data.scaleAlgo.name)
        put("profile", data.profile.name)
        put("fix_cfr_setpts", data.fixCfrSetpts)
        put("use_minterpolate", data.useMinterpolate)
        put("is_hdr10", data.isHdr10)
        put("audio_preset_enabled", data.audioPresetEnabled)
        put("audio_tune_profile", data.audioTuneProfile.name)
        put("sample_rate", data.sampleRate)
        put("audio_channels", data.audioChannels)
        put("use_soxr", data.useSoxr)
        put("extra_stereo_enabled", data.extraStereoEnabled)
        put("extra_stereo_width", data.extraStereoWidth.toDouble())
        put("pad_audio_to_video", data.padAudioToVideo)
    }.toString()

    fun importJson(raw: String) {
        val o = runCatching { JSONObject(raw) }.getOrNull() ?: return
        val imported = VideoOutputState(
            videoPreset = runCatching {
                PresetName.valueOf(o.optString("video_preset", data.videoPreset.name))
            }.getOrDefault(data.videoPreset),
            encoderRefinementEnabled = o.optBoolean("encoder_refinement_enabled", data.encoderRefinementEnabled),
            subme = o.optInt("subme", data.subme),
            merange = o.optInt("merange", data.merange),
            outputExt = o.optString("output_ext", data.outputExt),
            stripMetadata = o.optBoolean("strip_metadata", data.stripMetadata),
            title = o.optString("title", data.title),
            tagHvc1 = o.optBoolean("tag_hvc1", data.tagHvc1),
            colorSpace = runCatching { ColorSpace.valueOf(o.optString("color_space", data.colorSpace.name)) }.getOrDefault(data.colorSpace),
            colorRange = runCatching { ColorRange.valueOf(o.optString("color_range", data.colorRange.name)) }.getOrDefault(data.colorRange),
            pixFmt = o.optString("pix_fmt", data.pixFmt),
            scaleAlgo = runCatching { ScaleAlgo.valueOf(o.optString("scale_algo", data.scaleAlgo.name)) }.getOrDefault(data.scaleAlgo),
            profile = runCatching { Profile.valueOf(o.optString("profile", data.profile.name)) }.getOrDefault(data.profile),
            fixCfrSetpts = o.optBoolean("fix_cfr_setpts", data.fixCfrSetpts),
            useMinterpolate = o.optBoolean("use_minterpolate", data.useMinterpolate),
            isHdr10 = o.optBoolean("is_hdr10", data.isHdr10),
            audioPresetEnabled = o.optBoolean("audio_preset_enabled", data.audioPresetEnabled),
            audioTuneProfile = runCatching { AudioTuneProfile.valueOf(o.optString("audio_tune_profile", data.audioTuneProfile.name)) }.getOrDefault(data.audioTuneProfile),
            sampleRate = o.optInt("sample_rate", data.sampleRate),
            audioChannels = o.optString("audio_channels", data.audioChannels),
            useSoxr = o.optBoolean("use_soxr", data.useSoxr),
            extraStereoEnabled = o.optBoolean("extra_stereo_enabled", data.extraStereoEnabled),
            extraStereoWidth = o.optDouble("extra_stereo_width", data.extraStereoWidth.toDouble()).toFloat(),
            padAudioToVideo = o.optBoolean("pad_audio_to_video", data.padAudioToVideo),
        )
        update(imported)
    }
}

@Composable
fun rememberOneOutputState(generalState: OneGeneralState): OneOutputState =
    remember(generalState) { OneOutputState(generalState) }
