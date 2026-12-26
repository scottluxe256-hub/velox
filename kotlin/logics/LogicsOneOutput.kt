package com.scott.aeroshi.logics

import androidx.compose.runtime.*
import com.scott.aeroshi.presets.*
import org.json.JSONObject

enum class OutputSheet {
    CONTAINER, COLOR_SPACE, COLOR_RANGE, PIX_FMT,
    SCALE_ALGO, PROFILE, SAMPLE_RATE, AUDIO_BIT_DEPTH,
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
    val sampleRate: Int = 48_000,
    val audioBitDepth: Int = 16,
    val padAudioToVideo: Boolean = false,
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

fun allowedSampleRates(): List<Int> = listOf(48_000, 44_100, 32_000, 24_000, 16_000)

fun pixFmtLabel(pixFmt: String): String = when (pixFmt) {
    "yuv420p" -> "8-bit (yuv420p)"
    "yuv420p10le" -> "10-bit (yuv420p10le)"
    "nv12" -> "8-bit HW (nv12)"
    "p010le" -> "10-bit HW (p010le)"
    else -> pixFmt
}

fun sampleRateLabel(sr: Int): String = when (sr) {
    48_000 -> "48 kHz"
    44_100 -> "44.1 kHz"
    32_000 -> "32 kHz"
    24_000 -> "24 kHz"
    16_000 -> "16 kHz"
    else -> "${sr / 1000} kHz"
}

fun VideoOutputState.applyNormalized(codec: VideoCodec): VideoOutputState {
    val validContainers = allowedContainersFor(codec)
    val validPixFmts = allowedPixFmtsFor(codec)
    val validProfiles = allowedProfilesFor(codec)
    return copy(
        outputExt = if (outputExt in validContainers) outputExt else validContainers.first(),
        pixFmt = if (pixFmt in validPixFmts) pixFmt else validPixFmts.first(),
        profile = if (profile in validProfiles) profile else Profile.AUTO,
        tagHvc1 = if (codec.isHevcFamily && outputExt in setOf("mp4", "mov")) tagHvc1 else false,
        isHdr10 = if (codec == VideoCodec.H265 && pixFmt == "yuv420p10le") isHdr10 else false,
        fixCfrSetpts = if (useMinterpolate) false else fixCfrSetpts,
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

    fun update(next: VideoOutputState) {
        data = next.applyNormalized(activeCodec)
    }

    fun applyPreset(presetName: PresetName) {
        val base = when (presetName) {
            PresetName.SIGNATURE -> VideoOutputState(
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
            else -> VideoOutputState()
        }
        data = base.applyNormalized(activeCodec)
    }

    fun exportJson(): String = JSONObject().apply {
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
        put("sample_rate", data.sampleRate)
        put("audio_bit_depth", data.audioBitDepth)
        put("pad_audio_to_video", data.padAudioToVideo)
    }.toString()

    fun importJson(raw: String) {
        val o = runCatching { JSONObject(raw) }.getOrNull() ?: return
        data = VideoOutputState(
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
            sampleRate = o.optInt("sample_rate", data.sampleRate),
            audioBitDepth = o.optInt("audio_bit_depth", data.audioBitDepth),
            padAudioToVideo = o.optBoolean("pad_audio_to_video", data.padAudioToVideo),
        ).applyNormalized(activeCodec)
    }
}

@Composable
fun rememberOneOutputState(generalState: OneGeneralState): OneOutputState =
    remember(generalState) { OneOutputState(generalState) }
