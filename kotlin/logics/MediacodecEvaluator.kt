package com.scott.aeroshi.logics

import android.content.Context
import android.media.MediaCodecInfo
import android.media.MediaCodecList
import android.os.Build
import org.json.JSONArray
import org.json.JSONObject
import java.io.File
import java.util.Locale
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

data class HardwareCodecCapability(
    val codecName: String,
    val mime: String,
    val baseCodec: String,       // "h264" | "h265" | "av1" | "vp9"
    val ffmpegName: String,      // "h264_mediacodec" | "hevc_mediacodec" | "av1_mediacodec" | "vp9_mediacodec"
    val isEncoder: Boolean,
    val maxWidth: Int,
    val maxHeight: Int,
    val maxShortSide: Int,
    val minBitrateKbps: Int,
    val maxBitrateKbps: Int,
    val supports10Bit: Boolean,
    val supportedFpsByShortSide: Map<Int, List<Int>>,
) {
    val supportedShortSides: List<Int>
        get() = supportedFpsByShortSide.keys.sorted()

    fun supportedFpsForShortSide(shortSide: Int): List<Int> =
        supportedFpsByShortSide[shortSide].orEmpty()

    fun maxFpsForShortSide(shortSide: Int): Int? =
        supportedFpsByShortSide[shortSide]?.maxOrNull()

    fun isResAndFpsSupported(shortSide: Int, fps: Int): Boolean =
        supportedFpsByShortSide[shortSide]?.contains(fps) == true

    fun clampBitrateKbps(targetKbps: Int): Int =
        targetKbps.coerceIn(minBitrateKbps, maxBitrateKbps)

    fun toJson(): JSONObject = JSONObject().apply {
        put("codec_name", codecName)
        put("mime", mime)
        put("base_codec", baseCodec)
        put("ffmpeg_name", ffmpegName)
        put("is_encoder", isEncoder)
        put("max_width", maxWidth)
        put("max_height", maxHeight)
        put("max_short_side", maxShortSide)
        put("min_bitrate_kbps", minBitrateKbps)
        put("max_bitrate_kbps", maxBitrateKbps)
        put("supports_10bit", supports10Bit)
        val mapObj = JSONObject()
        supportedFpsByShortSide.forEach { (res, fpsList) ->
            val arr = JSONArray()
            fpsList.forEach { arr.put(it) }
            mapObj.put(res.toString(), arr)
        }
        put("fps_by_res", mapObj)
    }

    companion object {
        fun fromJson(obj: JSONObject): HardwareCodecCapability? = runCatching {
            val mapObj = obj.optJSONObject("fps_by_res") ?: JSONObject()
            val fpsMap = mutableMapOf<Int, List<Int>>()
            val keys = mapObj.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val res = key.toIntOrNull() ?: continue
                val arr = mapObj.optJSONArray(key) ?: continue
                val list = buildList {
                    for (i in 0 until arr.length()) {
                        add(arr.getInt(i))
                    }
                }
                if (list.isNotEmpty()) fpsMap[res] = list
            }
            HardwareCodecCapability(
                codecName = obj.getString("codec_name"),
                mime = obj.getString("mime"),
                baseCodec = obj.getString("base_codec"),
                ffmpegName = obj.getString("ffmpeg_name"),
                isEncoder = obj.getBoolean("is_encoder"),
                maxWidth = obj.getInt("max_width"),
                maxHeight = obj.getInt("max_height"),
                maxShortSide = obj.getInt("max_short_side"),
                minBitrateKbps = obj.getInt("min_bitrate_kbps"),
                maxBitrateKbps = obj.getInt("max_bitrate_kbps"),
                supports10Bit = obj.optBoolean("supports_10bit", false),
                supportedFpsByShortSide = fpsMap.toSortedMap(),
            )
        }.getOrNull()
    }
}

data class DeviceCodecReport(
    val deviceName: String,
    val androidSdk: Int,
    val encoders: Map<String, HardwareCodecCapability>, // key: "h264" | "h265" | "av1" | "vp9"
    val decoders: Map<String, HardwareCodecCapability>,
) {
    fun getHwEncoder(codec: String): HardwareCodecCapability? =
        MediaCodecEvaluator.normalizeBaseCodec(codec)?.let { encoders[it] }

    fun getHwDecoder(codec: String): HardwareCodecCapability? =
        MediaCodecEvaluator.normalizeBaseCodec(codec)?.let { decoders[it] }

    fun isHwEncoderSupported(codec: String): Boolean =
        getHwEncoder(codec) != null

    /**
     * Pre-flight check HW decoder untuk video input:
     * kembalikan nama decoder FFmpeg ("h264_mediacodec", dll.) kalau masuk batas hardware,
     * atau null supaya langsung pakai CPU decoder dari awal.
     */
    fun resolveHwDecoderFor(probe: MediaProbe): String? {
        if (probe.hasAlpha || probe.width <= 0 || probe.height <= 0) return null
        val dec = getHwDecoder(probe.videoCodec) ?: return null

        val fitsNormal = probe.width <= dec.maxWidth && probe.height <= dec.maxHeight
        val fitsRotated = probe.height <= dec.maxWidth && probe.width <= dec.maxHeight
        if (!fitsNormal && !fitsRotated) return null

        val shortSide = min(probe.width, probe.height)
        if (dec.maxShortSide > 0 && shortSide > dec.maxShortSide + 16) return null

        // Abaikan batas FPS konservatif dari MediaCodecInfo; bila driver HW menolak saat runtime, Fallback Lapis 1 pindah ke CPU
        return dec.ffmpegName
    }

    /** Ringkasan siap pakai untuk dialog evaluasi codec di menu Settings. */
    fun formatSummaryLines(): List<String> = buildList {
        add("Device: $deviceName (API $androidSdk)")
        val order = listOf("h264", "h265", "av1", "vp9")
        add("HW Encoders:")
        order.forEach { base ->
            val cap = encoders[base]
            if (cap != null) {
                val topFps = cap.maxFpsForShortSide(cap.maxShortSide) ?: 0
                val bit = if (cap.supports10Bit) "10-bit" else "8-bit"
                add("• ${base.uppercase(Locale.ROOT)}: ${cap.maxShortSide}p@${topFps}fps · $bit · ${cap.minBitrateKbps}–${cap.maxBitrateKbps}k (${cap.codecName})")
            } else {
                add("• ${base.uppercase(Locale.ROOT)}: Not supported (CPU only)")
            }
        }
        add("HW Decoders:")
        order.forEach { base ->
            val cap = decoders[base]
            if (cap != null) {
                val topFps = cap.maxFpsForShortSide(cap.maxShortSide) ?: 0
                val bit = if (cap.supports10Bit) "10-bit" else "8-bit"
                add("• ${base.uppercase(Locale.ROOT)}: ${cap.maxShortSide}p@${topFps}fps · $bit (${cap.codecName})")
            } else {
                add("• ${base.uppercase(Locale.ROOT)}: CPU fallback")
            }
        }
        add("Note: Decode prioritizes HW by resolution; FPS cap ignored with CPU fallback.")
    }

    fun toJson(): JSONObject = JSONObject().apply {
        put("schema_version", MediaCodecEvaluator.SCHEMA_VERSION)
        put("fingerprint", Build.FINGERPRINT)
        put("device", deviceName)
        put("android_sdk", androidSdk)
        put("encoders", JSONObject().apply {
            encoders.forEach { (k, v) -> put(k, v.toJson()) }
        })
        put("decoders", JSONObject().apply {
            decoders.forEach { (k, v) -> put(k, v.toJson()) }
        })
    }

    companion object {
        fun fromJson(obj: JSONObject): DeviceCodecReport? = runCatching {
            if (obj.optInt("schema_version", -1) != MediaCodecEvaluator.SCHEMA_VERSION) return null
            if (obj.optString("fingerprint", "") != Build.FINGERPRINT) return null

            fun decodeMap(section: JSONObject?): Map<String, HardwareCodecCapability> {
                if (section == null) return emptyMap()
                val out = mutableMapOf<String, HardwareCodecCapability>()
                val keys = section.keys()
                while (keys.hasNext()) {
                    val key = keys.next()
                    val cap = section.optJSONObject(key)?.let(HardwareCodecCapability::fromJson)
                    if (cap != null) out[key] = cap
                }
                return out
            }

            DeviceCodecReport(
                deviceName = obj.optString("device", "${Build.MANUFACTURER} ${Build.MODEL}".trim()),
                androidSdk = obj.optInt("android_sdk", Build.VERSION.SDK_INT),
                encoders = decodeMap(obj.optJSONObject("encoders")),
                decoders = decodeMap(obj.optJSONObject("decoders")),
            )
        }.getOrNull()
    }
}

object MediaCodecEvaluator {
    internal const val SCHEMA_VERSION = 1
    private const val CACHE_FILE = "codec_eval_cache.json"

    // Selaras dengan ALLOWED_RESOLUTIONS & ALLOWED_FPS di rust/src/presets/filters.rs
    val ALLOWED_SHORT_SIDES = listOf(144, 240, 360, 540, 720, 1080, 1440, 2160)
    val ALLOWED_FPS = listOf(1, 8, 12, 24, 30, 45, 50, 60, 90, 120, 240)

    private val BASE_BY_MIME = mapOf(
        "video/avc" to "h264",
        "video/hevc" to "h265",
        "video/av01" to "av1",
        "video/x-vnd.on2.vp9" to "vp9",
    )

    private val FFMPEG_HW_BY_BASE = mapOf(
        "h264" to "h264_mediacodec",
        "h265" to "hevc_mediacodec",
        "av1" to "av1_mediacodec",
        "vp9" to "vp9_mediacodec",
    )

    @Volatile
    private var cachedReport: DeviceCodecReport? = null
    private val lock = Any()

    fun evaluate(context: Context, forceRescan: Boolean = false): DeviceCodecReport {
        if (!forceRescan) {
            cachedReport?.let { return it }
        }
        synchronized(lock) {
            if (!forceRescan) {
                cachedReport?.let { return it }
                readCache(context)?.let {
                    cachedReport = it
                    return it
                }
            }
            val fresh = scanDeviceCodecs()
            cachedReport = fresh
            writeCache(context, fresh)
            return fresh
        }
    }

    fun normalizeBaseCodec(raw: String): String? = when (raw.trim().lowercase(Locale.ROOT)) {
        "h264", "avc", "avc1", "libx264", "h264_mediacodec", "avc_mediacodec", "video/avc" -> "h264"
        "h265", "hevc", "hev1", "hvc1", "libx265", "hevc_mediacodec", "h265_mediacodec", "video/hevc" -> "h265"
        "av1", "av01", "libsvtav1", "libaom-av1", "av1_mediacodec", "video/av01" -> "av1"
        "vp9", "vp09", "libvpx-vp9", "vp9_mediacodec", "video/x-vnd.on2.vp9" -> "vp9"
        else -> null
    }

    fun isMediaCodecEncoder(codec: String): Boolean =
        codec.trim().lowercase(Locale.ROOT).endsWith("_mediacodec")

    fun softwareFallbackFor(codec: String): String =
        normalizeBaseCodec(codec) ?: "h265"

    private fun scanDeviceCodecs(): DeviceCodecReport {
        val bestEncoders = mutableMapOf<String, HardwareCodecCapability>()
        val bestDecoders = mutableMapOf<String, HardwareCodecCapability>()

        val codecInfos = runCatching {
            MediaCodecList(MediaCodecList.REGULAR_CODECS).codecInfos
        }.getOrDefault(emptyArray())

        for (info in codecInfos) {
            if (!isTrueHardwareCodec(info)) continue

            for (rawType in info.supportedTypes) {
                val mime = rawType.lowercase(Locale.ROOT)
                val baseCodec = BASE_BY_MIME[mime] ?: continue
                val ffmpegName = FFMPEG_HW_BY_BASE[baseCodec] ?: continue
                val caps = runCatching { info.getCapabilitiesForType(rawType) }.getOrNull() ?: continue
                val vCaps = caps.videoCapabilities ?: continue

                val fpsByRes = probeResFpsMatrix(vCaps)
                if (fpsByRes.isEmpty()) continue

                val maxShort = fpsByRes.keys.maxOrNull() ?: continue
                val maxW = runCatching { vCaps.supportedWidths.upper }.getOrDefault(0)
                val maxH = runCatching { vCaps.supportedHeights.upper }.getOrDefault(0)

                val (minKbps, maxKbps) = if (info.isEncoder) {
                    val range = runCatching { vCaps.bitrateRange }.getOrNull()
                    val lo = ((range?.lower ?: 100_000) / 1000).coerceIn(50, 150_000)
                    val hi = ((range?.upper ?: 20_000_000) / 1000).coerceIn(lo, 150_000)
                    lo to hi
                } else {
                    0 to 0
                }

                val candidate = HardwareCodecCapability(
                    codecName = info.name,
                    mime = mime,
                    baseCodec = baseCodec,
                    ffmpegName = ffmpegName,
                    isEncoder = info.isEncoder,
                    maxWidth = maxW,
                    maxHeight = maxH,
                    maxShortSide = maxShort,
                    minBitrateKbps = minKbps,
                    maxBitrateKbps = maxKbps,
                    supports10Bit = checkSupports10Bit(baseCodec, caps),
                    supportedFpsByShortSide = fpsByRes.toSortedMap(),
                )

                val targetMap = if (info.isEncoder) bestEncoders else bestDecoders
                val existing = targetMap[baseCodec]
                if (existing == null || isBetterCandidate(candidate, existing)) {
                    targetMap[baseCodec] = candidate
                }
            }
        }

        return DeviceCodecReport(
            deviceName = "${Build.MANUFACTURER} ${Build.MODEL}".trim(),
            androidSdk = Build.VERSION.SDK_INT,
            encoders = bestEncoders,
            decoders = bestDecoders,
        )
    }

    private fun isTrueHardwareCodec(info: MediaCodecInfo): Boolean {
        val lower = info.name.lowercase(Locale.ROOT)
        // Buang decoder DRM (.secure) dan codec software Android / Google
        if (lower.endsWith(".secure") || lower.contains(".secure.")) return false
        if (isKnownSoftwareName(lower)) return false

        return if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            !info.isAlias && info.isHardwareAccelerated && !info.isSoftwareOnly
        } else {
            true
        }
    }

    private fun isKnownSoftwareName(lower: String): Boolean =
        lower.startsWith("omx.google.") ||
            lower.startsWith("c2.android.") ||
            lower.startsWith("c2.google.") ||
            lower.startsWith("c2.sec.android.") ||
            lower.startsWith("omx.ffmpeg.") ||
            lower.startsWith("omx.sw.") ||
            lower.contains(".sw.") ||
            lower.contains(".soft.")

    private fun probeResFpsMatrix(vCaps: MediaCodecInfo.VideoCapabilities): Map<Int, List<Int>> {
        val out = mutableMapOf<Int, List<Int>>()
        val wAlign = vCaps.widthAlignment
        val hAlign = vCaps.heightAlignment
        val maxW = runCatching { vCaps.supportedWidths.upper }.getOrDefault(0)
        val maxH = runCatching { vCaps.supportedHeights.upper }.getOrDefault(0)

        for (shortSide in ALLOWED_SHORT_SIDES) {
            val (rawW, rawH) = dimensionsForShortSide(shortSide)
            val w = alignDown(rawW, wAlign)
            val h = alignDown(rawH, hAlign)

            val supportedSize = runCatching { vCaps.isSizeSupported(w, h) }.getOrDefault(false)
            val fitsMaxBounds = maxW > 0 && maxH > 0 && (
                (w <= maxW + 16 && h <= maxH + 16) ||
                (h <= maxW + 16 && w <= maxH + 16)
            )
            if (!supportedSize && !fitsMaxBounds) continue

            // Ambil laporan FPS dari driver kalau ada; bila kosong/terlalu konservatif, tetap izinkan ALLOWED_FPS
            val reportedFps = ALLOWED_FPS.filter { fps ->
                runCatching { vCaps.areSizeAndRateSupported(w, h, fps.toDouble()) }.getOrDefault(false)
            }
            out[shortSide] = if (reportedFps.isNotEmpty() && reportedFps.max() >= 60) {
                reportedFps
            } else {
                // Jangan kunci di 30fps; biarkan sampai minimal 60fps (driver nolak -> fallback CPU di OneTopState)
                ALLOWED_FPS.filter { it <= maxOf(60, reportedFps.maxOrNull() ?: 60) }
            }
        }
        return out
    }

    private fun dimensionsForShortSide(shortSide: Int): Pair<Int, Int> {
        val longSide = ((shortSide * 16.0 / 9.0) / 2.0).roundToInt() * 2
        return max(longSide, 2) to max(shortSide, 2)
    }

    private fun alignDown(value: Int, alignment: Int): Int {
        val step = alignment.coerceAtLeast(1)
        return ((value / step) * step).coerceAtLeast(step)
    }

    private fun checkSupports10Bit(baseCodec: String, caps: MediaCodecInfo.CodecCapabilities): Boolean {
        val levels = caps.profileLevels ?: return false
        return when (baseCodec) {
            "h265" -> levels.any { pl ->
                pl.profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10 ||
                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.N &&
                        pl.profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10) ||
                    (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q &&
                        pl.profile == MediaCodecInfo.CodecProfileLevel.HEVCProfileMain10HDR10Plus)
            }
            "h264" -> levels.any { pl ->
                pl.profile == MediaCodecInfo.CodecProfileLevel.AVCProfileHigh10
            }
            "vp9" -> Build.VERSION.SDK_INT >= Build.VERSION_CODES.N && levels.any { pl ->
                pl.profile == MediaCodecInfo.CodecProfileLevel.VP9Profile2 ||
                    pl.profile == MediaCodecInfo.CodecProfileLevel.VP9Profile2HDR
            }
            "av1" -> Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q && levels.any { pl ->
                pl.profile == MediaCodecInfo.CodecProfileLevel.AV1ProfileMain10 ||
                    pl.profile == MediaCodecInfo.CodecProfileLevel.AV1ProfileMain10HDR10
            }
            else -> false
        }
    }

    private fun isBetterCandidate(
        candidate: HardwareCodecCapability,
        current: HardwareCodecCapability,
    ): Boolean {
        if (candidate.maxShortSide != current.maxShortSide) {
            return candidate.maxShortSide > current.maxShortSide
        }
        val candFps = candidate.maxFpsForShortSide(candidate.maxShortSide) ?: 0
        val curFps = current.maxFpsForShortSide(current.maxShortSide) ?: 0
        if (candFps != curFps) {
            return candFps > curFps
        }
        val candIsC2 = candidate.codecName.lowercase(Locale.ROOT).startsWith("c2.")
        val curIsC2 = current.codecName.lowercase(Locale.ROOT).startsWith("c2.")
        if (candIsC2 != curIsC2) return candIsC2
        return candidate.maxBitrateKbps > current.maxBitrateKbps
    }

    private fun readCache(context: Context): DeviceCodecReport? = runCatching {
        val file = File(context.filesDir, CACHE_FILE)
        if (!file.isFile) return null
        DeviceCodecReport.fromJson(JSONObject(file.readText()))
    }.getOrNull()

    private fun writeCache(context: Context, report: DeviceCodecReport) {
        try {
            File(context.filesDir, CACHE_FILE).writeText(report.toJson().toString())
        } catch (_: Throwable) { }
    }
}
