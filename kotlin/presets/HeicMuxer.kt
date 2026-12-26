package com.scott.aeroshi.presets

import java.io.ByteArrayOutputStream
import java.io.File

object HeicMuxer {
    const val HEIC_COLOR_TEMP_NAME = "aeroshi_heic_color.h265"
    const val HEIC_ALPHA_TEMP_NAME = "aeroshi_heic_alpha.h265"

    private const val MAX_U32 = 0xFFFF_FFFFL
    private const val MAX_U16 = 0xFFFF

    private class BitReader(private val data: ByteArray, private var bitPos: Int = 0) {
        fun readBits(count: Int): Result<Long> {
            var value = 0L
            repeat(count) {
                val byteIdx = bitPos / 8
                if (byteIdx >= data.size) {
                    return muxErr("SPS HEVC terpotong saat parsing hvcC.")
                }
                val shift = 7 - (bitPos % 8)
                val bit = ((data[byteIdx].toInt() and 0xFF) shr shift) and 1
                value = (value shl 1) or bit.toLong()
                bitPos++
            }
            return Result.success(value)
        }

        fun readBytes(count: Int): Result<ByteArray> {
            val out = ByteArray(count)
            for (i in 0 until count) {
                out[i] = readBits(8).getOrElse { return Result.failure(it) }.toByte()
            }
            return Result.success(out)
        }

        fun skipBits(count: Int): Result<Unit> {
            val next = bitPos.toLong() + count.toLong()
            if (count < 0 || next > data.size.toLong() * 8L) {
                return muxErr("SPS HEVC terpotong saat skip field.")
            }
            bitPos = next.toInt()
            return Result.success(Unit)
        }

        fun readUe(): Result<Long> {
            var zeros = 0
            while (true) {
                val bit = readBits(1).getOrElse { return Result.failure(it) }
                if (bit != 0L) break
                zeros++
                if (zeros > 31) return muxErr("Nilai Exp-Golomb SPS HEVC tidak valid.")
            }
            if (zeros == 0) return Result.success(0L)
            val suffix = readBits(zeros).getOrElse { return Result.failure(it) }
            val total = ((1L shl zeros) - 1L) + suffix
            return if (total in 0..MAX_U32) Result.success(total)
            else muxErr("Nilai Exp-Golomb SPS HEVC overflow.")
        }
    }

    private class SpsInfo(
        val maxSubLayersMinus1: Int,
        val temporalIdNestingFlag: Int,
        val generalProfileSpace: Int,
        val generalTierFlag: Int,
        val generalProfileIdc: Int,
        val generalProfileCompatibilityFlags: ByteArray,
        val generalConstraintIndicatorFlags: ByteArray,
        val generalLevelIdc: Int,
        val chromaFormatIdc: Int,
        val bitDepthLumaMinus8: Int,
        val bitDepthChromaMinus8: Int,
        val croppedWidth: Long,
        val croppedHeight: Long,
    )

    private class ParsedHevc(
        val vps: List<ByteArray>,
        val sps: List<ByteArray>,
        val pps: List<ByteArray>,
        val spsInfo: SpsInfo,
        val mdatSamples: ByteArray,
    )

    private fun <T> muxErr(msg: String): Result<T> = Result.failure(IllegalArgumentException(msg))

    private fun ByteArrayOutputStream.writeU8(v: Int) = write(v and 0xFF)

    private fun ByteArrayOutputStream.writeU16Be(v: Int) {
        write((v shr 8) and 0xFF)
        write(v and 0xFF)
    }

    private fun ByteArrayOutputStream.writeU32Be(v: Long) {
        write(((v shr 24) and 0xFF).toInt())
        write(((v shr 16) and 0xFF).toInt())
        write(((v shr 8) and 0xFF).toInt())
        write((v and 0xFF).toInt())
    }

    private fun ByteArrayOutputStream.writeAscii(s: String) {
        for (ch in s) write(ch.code and 0xFF)
    }

    private fun patchU32Be(buf: ByteArray, offset: Int, value: Long) {
        buf[offset] = ((value shr 24) and 0xFF).toByte()
        buf[offset + 1] = ((value shr 16) and 0xFF).toByte()
        buf[offset + 2] = ((value shr 8) and 0xFF).toByte()
        buf[offset + 3] = (value and 0xFF).toByte()
    }

    private fun findStartCode(data: ByteArray, from: Int): Pair<Int, Int>? {
        var i = from
        while (i + 3 <= data.size) {
            if (data[i] == 0.toByte() && data[i + 1] == 0.toByte()) {
                if (i + 4 <= data.size && data[i + 2] == 0.toByte() && data[i + 3] == 1.toByte()) {
                    return i to 4
                }
                if (data[i + 2] == 1.toByte()) {
                    return i to 3
                }
            }
            i++
        }
        return null
    }

    private fun splitAnnexB(data: ByteArray): List<ByteArray> {
        val nals = mutableListOf<ByteArray>()
        var (pos, scLen) = findStartCode(data, 0) ?: return nals
        while (true) {
            val nalStart = pos + scLen
            val next = findStartCode(data, nalStart)
            if (next != null) {
                val (nextPos, nextLen) = next
                if (nextPos > nalStart) nals += data.copyOfRange(nalStart, nextPos)
                pos = nextPos
                scLen = nextLen
            } else {
                if (data.size > nalStart) nals += data.copyOfRange(nalStart, data.size)
                break
            }
        }
        return nals
    }

    private fun stripEmulationPrevention(raw: ByteArray): ByteArray {
        val out = ByteArrayOutputStream(raw.size)
        var zeros = 0
        for (byte in raw) {
            val b = byte.toInt() and 0xFF
            if (zeros >= 2 && b == 0x03) {
                zeros = 0
                continue
            }
            out.write(b)
            zeros = if (b == 0) zeros + 1 else 0
        }
        return out.toByteArray()
    }

    private fun trimTrailingZeros(nal: ByteArray): ByteArray {
        var end = nal.size
        while (end > 2 && nal[end - 1] == 0.toByte()) end--
        return if (end == nal.size) nal else nal.copyOfRange(0, end)
    }

    private fun parseSps(nal: ByteArray): Result<SpsInfo> {
        if (nal.size <= 2) return muxErr("NALU SPS HEVC terlalu pendek.")
        val rbsp = stripEmulationPrevention(nal.copyOfRange(2, nal.size))
val br = BitReader(rbsp)

br.readBits(4).fold(
    onSuccess = {},
    onFailure = { return Result.failure(it) }
) // vps_id

val maxSubLayersMinus1 = br.readBits(3).getOrElse { return Result.failure(it) }.toInt()
        val temporalIdNestingFlag = br.readBits(1).getOrElse { return Result.failure(it) }.toInt()

        val generalProfileSpace = br.readBits(2).getOrElse { return Result.failure(it) }.toInt()
        val generalTierFlag = br.readBits(1).getOrElse { return Result.failure(it) }.toInt()
        val generalProfileIdc = br.readBits(5).getOrElse { return Result.failure(it) }.toInt()
        val compatFlags = br.readBytes(4).getOrElse { return Result.failure(it) }
        val constraintFlags = br.readBytes(6).getOrElse { return Result.failure(it) }
        val generalLevelIdc = br.readBits(8).getOrElse { return Result.failure(it) }.toInt()

        val subProfilePresent = BooleanArray(7)
        val subLevelPresent = BooleanArray(7)
        val subCount = maxSubLayersMinus1.coerceAtMost(7)
        for (i in 0 until subCount) {
            subProfilePresent[i] = br.readBits(1).getOrElse { return Result.failure(it) } != 0L
            subLevelPresent[i] = br.readBits(1).getOrElse { return Result.failure(it) } != 0L
        }
        if (maxSubLayersMinus1 > 0) {
            for (i in maxSubLayersMinus1 until 8) {
                br.skipBits(2).getOrElse { return Result.failure(it) }
            }
        }
for (i in 0 until subCount) {
    if (subProfilePresent[i]) br.skipBits(88).getOrElse { return Result.failure(it) }
    if (subLevelPresent[i]) br.skipBits(8).getOrElse { return Result.failure(it) }
}

br.readUe().fold(
    onSuccess = {},
    onFailure = { return Result.failure(it) }
) // sps_id

val chromaFormatIdc = br.readUe().getOrElse { return Result.failure(it) }
        val separateColourPlaneFlag = if (chromaFormatIdc == 3L) {
            br.readBits(1).getOrElse { return Result.failure(it) }
        } else {
            0L
        }

        val picWidth = br.readUe().getOrElse { return Result.failure(it) }
        val picHeight = br.readUe().getOrElse { return Result.failure(it) }
        val confWindowFlag = br.readBits(1).getOrElse { return Result.failure(it) } != 0L
        val confL: Long
        val confR: Long
        val confT: Long
        val confB: Long
        if (confWindowFlag) {
            confL = br.readUe().getOrElse { return Result.failure(it) }
            confR = br.readUe().getOrElse { return Result.failure(it) }
            confT = br.readUe().getOrElse { return Result.failure(it) }
            confB = br.readUe().getOrElse { return Result.failure(it) }
        } else {
            confL = 0L; confR = 0L; confT = 0L; confB = 0L
        }

        val bitDepthLumaMinus8 = br.readUe().getOrElse { return Result.failure(it) }
        val bitDepthChromaMinus8 = br.readUe().getOrElse { return Result.failure(it) }

        val (subW, subH) = when {
            separateColourPlaneFlag == 1L || chromaFormatIdc == 0L || chromaFormatIdc == 3L -> 1L to 1L
            chromaFormatIdc == 1L -> 2L to 2L
            else -> 2L to 1L
        }
        val croppedWidth = picWidth - (confL + confR) * subW
        val croppedHeight = picHeight - (confT + confB) * subH
        if (croppedWidth !in 1..MAX_U32) return muxErr("Dimensi lebar SPS HEVC tidak valid.")
        if (croppedHeight !in 1..MAX_U32) return muxErr("Dimensi tinggi SPS HEVC tidak valid.")

        return Result.success(
            SpsInfo(
                maxSubLayersMinus1 = maxSubLayersMinus1,
                temporalIdNestingFlag = temporalIdNestingFlag,
                generalProfileSpace = generalProfileSpace,
                generalTierFlag = generalTierFlag,
                generalProfileIdc = generalProfileIdc,
                generalProfileCompatibilityFlags = compatFlags,
                generalConstraintIndicatorFlags = constraintFlags,
                generalLevelIdc = generalLevelIdc,
                chromaFormatIdc = chromaFormatIdc.coerceAtMost(3L).toInt(),
                bitDepthLumaMinus8 = bitDepthLumaMinus8.coerceAtMost(7L).toInt(),
                bitDepthChromaMinus8 = bitDepthChromaMinus8.coerceAtMost(7L).toInt(),
                croppedWidth = croppedWidth,
                croppedHeight = croppedHeight,
            ),
        )
    }

    private fun parseHevcStream(bitstream: ByteArray): Result<ParsedHevc> {
        val vps = mutableListOf<ByteArray>()
        val sps = mutableListOf<ByteArray>()
        val pps = mutableListOf<ByteArray>()
        val mdat = ByteArrayOutputStream()

        for (rawNal in splitAnnexB(bitstream)) {
            if (rawNal.size < 2) continue
            val nalType = ((rawNal[0].toInt() and 0xFF) shr 1) and 0x3F
            when (nalType) {
                32 -> vps += trimTrailingZeros(rawNal)
                33 -> sps += trimTrailingZeros(rawNal)
                34 -> pps += trimTrailingZeros(rawNal)
                in 0..31 -> {
                    val len = rawNal.size.toLong()
                    if (len > MAX_U32) return muxErr("Ukuran slice HEVC melebihi batas u32.")
                    mdat.writeU32Be(len)
                    mdat.write(rawNal)
                }
            }
        }

        if (vps.isEmpty() || sps.isEmpty() || pps.isEmpty()) {
            return muxErr("Bitstream HEVC tidak lengkap (VPS/SPS/PPS tidak ditemukan).")
        }
        if (mdat.size() == 0) {
            return muxErr("Bitstream HEVC tidak memiliki data gambar (VCL slice kosong).")
        }

        val spsInfo = parseSps(sps[0]).getOrElse { return Result.failure(it) }
        return Result.success(ParsedHevc(vps, sps, pps, spsInfo, mdat.toByteArray()))
    }

    private fun writeBox(out: ByteArrayOutputStream, type: String, payload: ByteArray): Result<Unit> {
        val total = 8L + payload.size.toLong()
        if (total > MAX_U32) return muxErr("Box HEIC '$type' melebihi 4 GB.")
        out.writeU32Be(total)
        out.writeAscii(type)
        out.write(payload)
        return Result.success(Unit)
    }

    private fun writeFullBox(
        out: ByteArrayOutputStream,
        type: String,
        version: Int,
        flags: Int,
        payload: ByteArray,
    ): Result<Unit> {
        val total = 12L + payload.size.toLong()
        if (total > MAX_U32) return muxErr("Full box HEIC '$type' melebihi 4 GB.")
        out.writeU32Be(total)
        out.writeAscii(type)
        out.writeU8(version)
        out.writeU8(flags shr 16)
        out.writeU8(flags shr 8)
        out.writeU8(flags)
        out.write(payload)
        return Result.success(Unit)
    }

    private fun buildHvccBox(parsed: ParsedHevc): Result<ByteArray> {
        val s = parsed.spsInfo
        val payload = ByteArrayOutputStream()
        payload.writeU8(1) // configurationVersion
        payload.writeU8(
            ((s.generalProfileSpace and 0x03) shl 6) or
                ((s.generalTierFlag and 0x01) shl 5) or
                (s.generalProfileIdc and 0x1F),
        )
        payload.write(s.generalProfileCompatibilityFlags)
        payload.write(s.generalConstraintIndicatorFlags)
        payload.writeU8(s.generalLevelIdc)
        payload.writeU16Be(0xF000) // min_spatial_segmentation_idc = 0
        payload.writeU8(0xFC)      // parallelismType = 0
        payload.writeU8(0xFC or (s.chromaFormatIdc and 0x03))
        payload.writeU8(0xF8 or (s.bitDepthLumaMinus8 and 0x07))
        payload.writeU8(0xF8 or (s.bitDepthChromaMinus8 and 0x07))
        payload.writeU16Be(0)      // avgFrameRate = 0

        val numTemporalLayers = (s.maxSubLayersMinus1 + 1) and 0x07
        payload.writeU8((numTemporalLayers shl 3) or ((s.temporalIdNestingFlag and 0x01) shl 2) or 3)

        val arrays = listOf(32 to parsed.vps, 33 to parsed.sps, 34 to parsed.pps)
        payload.writeU8(arrays.size)
        for ((nalType, nals) in arrays) {
            payload.writeU8(0x80 or nalType) // array_completeness = 1
            if (nals.size > MAX_U16) return muxErr("Jumlah NALU parameter set HEVC terlalu banyak.")
            payload.writeU16Be(nals.size)
            for (nal in nals) {
                if (nal.size > MAX_U16) return muxErr("Ukuran NALU parameter set HEVC melebihi batas u16.")
                payload.writeU16Be(nal.size)
                payload.write(nal)
            }
        }

        val out = ByteArrayOutputStream()
        writeBox(out, "hvcC", payload.toByteArray()).getOrElse { return Result.failure(it) }
        return Result.success(out.toByteArray())
    }

    private fun buildInfeV2(itemId: Int, flags: Int, name: String): Result<ByteArray> {
        val payload = ByteArrayOutputStream()
        payload.writeU16Be(itemId)
        payload.writeU16Be(0) // item_protection_index
        payload.writeAscii("hvc1")
        payload.write(name.toByteArray(Charsets.UTF_8))
        payload.writeU8(0) // null-terminated

        val out = ByteArrayOutputStream()
        writeFullBox(out, "infe", 2, flags, payload.toByteArray()).getOrElse { return Result.failure(it) }
        return Result.success(out.toByteArray())
    }

    fun muxHeic(colorHevc: ByteArray, alphaHevc: ByteArray?): Result<ByteArray> {
        val color = parseHevcStream(colorHevc).getOrElse { return Result.failure(it) }
        val alpha = alphaHevc?.let { parseHevcStream(it).getOrElse { err -> return Result.failure(err) } }

        val s = color.spsInfo
        val isMain8bit420 = (s.generalProfileIdc == 1 || s.generalProfileIdc == 3) &&
            s.bitDepthLumaMinus8 == 0 &&
            s.bitDepthChromaMinus8 == 0 &&
            s.chromaFormatIdc == 1
        val brand = if (isMain8bit420) "heic" else "heix"

        // 1. ftyp
        val ftypPayload = ByteArrayOutputStream(16).apply {
            writeAscii(brand)
            writeU32Be(0)
            writeAscii("mif1")
            writeAscii(brand)
        }
        val ftypStream = ByteArrayOutputStream()
        writeBox(ftypStream, "ftyp", ftypPayload.toByteArray()).getOrElse { return Result.failure(it) }
        val ftyp = ftypStream.toByteArray()

        // 2. meta
        val metaPayload = ByteArrayOutputStream()

        // hdlr ("pict")
        val hdlrPayload = ByteArrayOutputStream(21).apply {
            writeU32Be(0)
            writeAscii("pict")
            write(ByteArray(12))
            writeU8(0)
        }
        writeFullBox(metaPayload, "hdlr", 0, 0, hdlrPayload.toByteArray()).getOrElse { return Result.failure(it) }

        // pitm (primary item = 1)
        val pitmPayload = ByteArrayOutputStream(2).apply { writeU16Be(1) }
        writeFullBox(metaPayload, "pitm", 0, 0, pitmPayload.toByteArray()).getOrElse { return Result.failure(it) }

        // iinf
        val itemCount = if (alpha != null) 2 else 1
        val iinfPayload = ByteArrayOutputStream().apply {
            writeU16Be(itemCount)
            write(buildInfeV2(1, 0, "Color").getOrElse { return Result.failure(it) })
            if (alpha != null) {
                write(buildInfeV2(2, 1, "Alpha").getOrElse { return Result.failure(it) })
            }
        }
        writeFullBox(metaPayload, "iinf", 0, 0, iinfPayload.toByteArray()).getOrElse { return Result.failure(it) }

        // iref (item 2 -> auxl -> item 1)
        if (alpha != null) {
            val auxlPayload = ByteArrayOutputStream(6).apply {
                writeU16Be(2)
                writeU16Be(1)
                writeU16Be(1)
            }
            val irefPayload = ByteArrayOutputStream()
            writeBox(irefPayload, "auxl", auxlPayload.toByteArray()).getOrElse { return Result.failure(it) }
            writeFullBox(metaPayload, "iref", 0, 0, irefPayload.toByteArray()).getOrElse { return Result.failure(it) }
        }

        // iprp -> ipco + ipma
        val ipcoPayload = ByteArrayOutputStream()
        // prop #1: color hvcC
        ipcoPayload.write(buildHvccBox(color).getOrElse { return Result.failure(it) })
        // prop #2: ispe
        val ispePayload = ByteArrayOutputStream(8).apply {
            writeU32Be(s.croppedWidth)
            writeU32Be(s.croppedHeight)
        }
        writeFullBox(ipcoPayload, "ispe", 0, 0, ispePayload.toByteArray()).getOrElse { return Result.failure(it) }
        // prop #3: colr (nclx BT.709 full-range)
        val colrPayload = ByteArrayOutputStream(11).apply {
            writeAscii("nclx")
            writeU16Be(1)
            writeU16Be(1)
            writeU16Be(1)
            writeU8(0x80)
        }
        writeBox(ipcoPayload, "colr", colrPayload.toByteArray()).getOrElse { return Result.failure(it) }
        // prop #4: pixi
        val bdL = (8 + s.bitDepthLumaMinus8).coerceAtMost(255)
        val bdC = (8 + s.bitDepthChromaMinus8).coerceAtMost(255)
        writeFullBox(ipcoPayload, "pixi", 0, 0, byteArrayOf(3, bdL.toByte(), bdC.toByte(), bdC.toByte()))
            .getOrElse { return Result.failure(it) }

        if (alpha != null) {
            // prop #5: alpha hvcC
            ipcoPayload.write(buildHvccBox(alpha).getOrElse { return Result.failure(it) })
            // prop #6: auxC
            writeFullBox(ipcoPayload, "auxC", 0, 0, "urn:mpeg:hevc:2015:auxid:1\u0000".toByteArray(Charsets.UTF_8))
                .getOrElse { return Result.failure(it) }
        }

        val iprpPayload = ByteArrayOutputStream()
        writeBox(iprpPayload, "ipco", ipcoPayload.toByteArray()).getOrElse { return Result.failure(it) }

        val ipmaPayload = ByteArrayOutputStream().apply {
            writeU32Be(itemCount.toLong())
            // Item 1 (Color)
            writeU16Be(1)
            writeU8(4)
            write(byteArrayOf((0x80 or 1).toByte(), 2, 3, 4))
            if (alpha != null) {
                // Item 2 (Alpha)
                writeU16Be(2)
                writeU8(3)
                write(byteArrayOf((0x80 or 5).toByte(), 2, (0x80 or 6).toByte()))
            }
        }
        writeFullBox(iprpPayload, "ipma", 0, 0, ipmaPayload.toByteArray()).getOrElse { return Result.failure(it) }
        writeBox(metaPayload, "iprp", iprpPayload.toByteArray()).getOrElse { return Result.failure(it) }

        // iloc (v0, offset_size=4, length_size=4)
        val colorLen = color.mdatSamples.size.toLong()
        val alphaLen = alpha?.mdatSamples?.size?.toLong()
        if (colorLen > MAX_U32) return muxErr("Data warna HEIC melebihi 4 GB.")
        if (alphaLen != null && alphaLen > MAX_U32) return muxErr("Data alpha HEIC melebihi 4 GB.")

        val ilocPayload = ByteArrayOutputStream()
        ilocPayload.writeU8(0x44)
        ilocPayload.writeU8(0x00)
        ilocPayload.writeU16Be(itemCount)

        ilocPayload.writeU16Be(1) // item_ID
        ilocPayload.writeU16Be(0) // data_reference_index
        ilocPayload.writeU16Be(1) // extent_count
        val colorOffPos = ilocPayload.size()
        ilocPayload.writeU32Be(0) // placeholder
        ilocPayload.writeU32Be(colorLen)

        val alphaOffPos = alphaLen?.let { len ->
            ilocPayload.writeU16Be(2)
            ilocPayload.writeU16Be(0)
            ilocPayload.writeU16Be(1)
            val pos = ilocPayload.size()
            ilocPayload.writeU32Be(0) // placeholder
            ilocPayload.writeU32Be(len)
            pos
        }

        val ilocPayloadStart = metaPayload.size() + 12
        writeFullBox(metaPayload, "iloc", 0, 0, ilocPayload.toByteArray()).getOrElse { return Result.failure(it) }

        val metaStream = ByteArrayOutputStream()
        writeFullBox(metaStream, "meta", 0, 0, metaPayload.toByteArray()).getOrElse { return Result.failure(it) }
        val meta = metaStream.toByteArray()

        val mdatPayloadLen = colorLen + (alphaLen ?: 0L)
        val mdatTotal = 8L + mdatPayloadLen
        val mdatStartOffset = ftyp.size.toLong() + meta.size.toLong() + 8L
        if (mdatTotal > MAX_U32) return muxErr("Ukuran mdat HEIC melebihi 4 GB.")
        if (mdatStartOffset > MAX_U32) return muxErr("Ukuran file HEIC melebihi 4 GB.")

        val metaHdr = 12
        patchU32Be(meta, metaHdr + ilocPayloadStart + colorOffPos, mdatStartOffset)
        if (alphaOffPos != null) {
            val alphaOffset = mdatStartOffset + colorLen
            if (alphaOffset > MAX_U32) return muxErr("Ukuran file HEIC melebihi 4 GB.")
            patchU32Be(meta, metaHdr + ilocPayloadStart + alphaOffPos, alphaOffset)
        }

        // 3. mdat
        val out = ByteArrayOutputStream((ftyp.size.toLong() + meta.size.toLong() + mdatTotal).toInt())
        out.write(ftyp)
        out.write(meta)
        out.writeU32Be(mdatTotal)
        out.writeAscii("mdat")
        out.write(color.mdatSamples)
        alpha?.let { out.write(it.mdatSamples) }
        return Result.success(out.toByteArray())
    }

    fun muxHeicFiles(colorPath: File, alphaPath: File?, outputPath: File): Result<Unit> {
        val heicBytesResult = try {
            val colorBytes = colorPath.readBytes()
            val alphaBytes = alphaPath?.readBytes()
            muxHeic(colorBytes, alphaBytes)
} catch (e: Exception) {
    Result.failure(IllegalStateException("Gagal membaca temp HEVC: ${e.message}", e))
} finally {
    try {
        colorPath.delete()
    } catch (_: Exception) {}

    try {
        alphaPath?.delete()
    } catch (_: Exception) {}
}
      
        val bytes = heicBytesResult.getOrElse { return Result.failure(it) }
        return try {
            outputPath.writeBytes(bytes)
            Result.success(Unit)
        } catch (e: Exception) {
            Result.failure(IllegalStateException("Gagal menulis file HEIC: ${e.message}", e))
        }
    }
}
