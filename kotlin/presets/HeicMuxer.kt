package com.scott.aeroshi.presets

import java.io.ByteArrayOutputStream
import java.io.File

object HeicMuxer {
    const val HEIC_COLOR_TEMP_NAME = "aeroshi_heic_color.h265"
    const val HEIC_ALPHA_TEMP_NAME = "aeroshi_heic_alpha.h265"
    const val TILE_SIZE = 512
    private const val MAX_U32 = 0xFFFF_FFFFL
    private const val MAX_U16 = 0xFFFF

    private fun fail(msg: String): Nothing = throw IllegalArgumentException(msg)
    private fun ByteArrayOutputStream.u8(v: Int) = apply { write(v and 0xFF) }
    private fun ByteArrayOutputStream.u16(v: Int) = apply { write((v shr 8) and 0xFF); write(v and 0xFF) }
    private fun ByteArrayOutputStream.u32(v: Long) = apply {
        write(((v shr 24) and 0xFF).toInt()); write(((v shr 16) and 0xFF).toInt())
        write(((v shr 8) and 0xFF).toInt()); write((v and 0xFF).toInt())
    }
    private fun ByteArrayOutputStream.ascii(s: String) = apply { for (ch in s) write(ch.code and 0xFF) }
    private fun ByteArrayOutputStream.raw(b: ByteArray) = apply { write(b) }
    private fun patchU32(buf: ByteArray, off: Int, v: Long) {
        buf[off] = ((v shr 24) and 0xFF).toByte(); buf[off + 1] = ((v shr 16) and 0xFF).toByte()
        buf[off + 2] = ((v shr 8) and 0xFF).toByte(); buf[off + 3] = (v and 0xFF).toByte()
    }

    private fun ByteArrayOutputStream.box(type: String, payload: ByteArray) {
        val total = 8L + payload.size; if (total > MAX_U32) fail("Box HEIC '$type' melebihi 4 GB.")
        u32(total).ascii(type).raw(payload)
    }
    private fun ByteArrayOutputStream.fullBox(type: String, ver: Int, flags: Int, payload: ByteArray) {
        val total = 12L + payload.size; if (total > MAX_U32) fail("Full box HEIC '$type' melebihi 4 GB.")
        u32(total).ascii(type).u8(ver).u8(flags shr 16).u8(flags shr 8).u8(flags).raw(payload)
    }

    private class BitReader(private val data: ByteArray, private var pos: Int = 0) {
        fun bits(n: Int): Long {
            var v = 0L
            repeat(n) {
                val bi = pos / 8; if (bi >= data.size) fail("SPS HEVC terpotong saat parsing hvcC.")
                v = (v shl 1) or (((data[bi].toInt() and 0xFF) shr (7 - (pos++ % 8))) and 1).toLong()
            }
            return v
        }
        fun bytes(n: Int) = ByteArray(n) { bits(8).toByte() }
        fun skip(n: Int) { if (n < 0 || pos.toLong() + n > data.size.toLong() * 8L) fail("SPS HEVC terpotong saat skip field."); pos += n }
        fun ue(): Long {
            var z = 0; while (bits(1) == 0L) if (++z > 31) fail("Nilai Exp-Golomb SPS HEVC tidak valid.")
            val t = if (z == 0) 0L else ((1L shl z) - 1L) + bits(z)
            return if (t in 0..MAX_U32) t else fail("Nilai Exp-Golomb SPS HEVC overflow.")
        }
    }

    private class SpsInfo(
        val maxSubLayersMinus1: Int, val temporalIdNestingFlag: Int, val generalProfileSpace: Int,
        val generalTierFlag: Int, val generalProfileIdc: Int, val compatFlags: ByteArray,
        val constraintFlags: ByteArray, val generalLevelIdc: Int, val chromaFormatIdc: Int,
        val bitDepthLumaMinus8: Int, val bitDepthChromaMinus8: Int, val w: Long, val h: Long,
    )
    private class ParsedHevc(val vps: List<ByteArray>, val sps: List<ByteArray>, val pps: List<ByteArray>, val info: SpsInfo, val mdat: ByteArray)

    private fun findStartCode(d: ByteArray, from: Int): Pair<Int, Int>? {
        var i = from
        while (i + 3 <= d.size) {
            if (d[i] == 0.toByte() && d[i + 1] == 0.toByte()) {
                if (i + 4 <= d.size && d[i + 2] == 0.toByte() && d[i + 3] == 1.toByte()) return i to 4
                if (d[i + 2] == 1.toByte()) return i to 3
            }
            i++
        }
        return null
    }

    private fun splitAnnexB(d: ByteArray): List<ByteArray> {
        val out = mutableListOf<ByteArray>()
        var (p, len) = findStartCode(d, 0) ?: return out
        while (true) {
            val s = p + len; val nxt = findStartCode(d, s)
            if (nxt != null) { if (nxt.first > s) out += d.copyOfRange(s, nxt.first); p = nxt.first; len = nxt.second }
            else { if (d.size > s) out += d.copyOfRange(s, d.size); break }
        }
        return out
    }

    private fun stripEpb(raw: ByteArray) = ByteArrayOutputStream(raw.size).apply {
        var z = 0
        for (byte in raw) {
            val b = byte.toInt() and 0xFF
            if (z >= 2 && b == 0x03) { z = 0; continue }
            write(b); z = if (b == 0) z + 1 else 0
        }
    }.toByteArray()

    private fun trimZeros(n: ByteArray): ByteArray {
        var e = n.size; while (e > 2 && n[e - 1] == 0.toByte()) e--
        return if (e == n.size) n else n.copyOfRange(0, e)
    }

    private fun parseSps(nal: ByteArray): SpsInfo {
        if (nal.size <= 2) fail("NALU SPS HEVC terlalu pendek.")
        val br = BitReader(stripEpb(nal.copyOfRange(2, nal.size)))
        br.bits(4) // vps_id
        val maxSub = br.bits(3).toInt(); val nest = br.bits(1).toInt()
        val pSpace = br.bits(2).toInt(); val tier = br.bits(1).toInt(); val pIdc = br.bits(5).toInt()
        val compat = br.bytes(4); val constr = br.bytes(6); val level = br.bits(8).toInt()
        val sc = maxSub.coerceAtMost(7); val sp = BooleanArray(7); val sl = BooleanArray(7)
        for (i in 0 until sc) { sp[i] = br.bits(1) != 0L; sl[i] = br.bits(1) != 0L }
        if (maxSub > 0) for (i in maxSub until 8) br.skip(2)
        for (i in 0 until sc) { if (sp[i]) br.skip(88); if (sl[i]) br.skip(8) }
        br.ue() // sps_id
        val chroma = br.ue(); val sep = if (chroma == 3L) br.bits(1) else 0L
        val pw = br.ue(); val ph = br.ue()
        val (cl, cr, ct, cb) = if (br.bits(1) != 0L) listOf(br.ue(), br.ue(), br.ue(), br.ue()) else listOf(0L, 0L, 0L, 0L)
        val bdl = br.ue(); val bdc = br.ue()
        val (sw, sh) = when { sep == 1L || chroma == 0L || chroma == 3L -> 1L to 1L; chroma == 1L -> 2L to 2L; else -> 2L to 1L }
        val cw = pw - (cl + cr) * sw; val ch = ph - (ct + cb) * sh
        if (cw !in 1..MAX_U32) fail("Dimensi lebar SPS HEVC tidak valid.")
        if (ch !in 1..MAX_U32) fail("Dimensi tinggi SPS HEVC tidak valid.")
        return SpsInfo(maxSub, nest, pSpace, tier, pIdc, compat, constr, level,
            chroma.coerceAtMost(3L).toInt(), bdl.coerceAtMost(7L).toInt(), bdc.coerceAtMost(7L).toInt(), cw, ch)
    }

    private fun parseHevc(bs: ByteArray): ParsedHevc {
        val vps = mutableListOf<ByteArray>(); val sps = mutableListOf<ByteArray>(); val pps = mutableListOf<ByteArray>()
        val mdat = ByteArrayOutputStream()
        for (n in splitAnnexB(bs)) {
            if (n.size < 2) continue
            when (((n[0].toInt() and 0xFF) shr 1) and 0x3F) {
                32 -> vps += trimZeros(n); 33 -> sps += trimZeros(n); 34 -> pps += trimZeros(n)
                in 0..31 -> { if (n.size.toLong() > MAX_U32) fail("Ukuran slice HEVC melebihi batas u32."); mdat.u32(n.size.toLong()).raw(n) }
            }
        }
        if (vps.isEmpty() || sps.isEmpty() || pps.isEmpty()) fail("Bitstream HEVC tidak lengkap (VPS/SPS/PPS tidak ditemukan).")
        if (mdat.size() == 0) fail("Bitstream HEVC tidak memiliki data gambar (VCL slice kosong).")
        return ParsedHevc(vps, sps, pps, parseSps(sps[0]), mdat.toByteArray())
    }

    private fun hvccBox(p: ParsedHevc): ByteArray {
        val s = p.info
        val pay = ByteArrayOutputStream().u8(1)
            .u8(((s.generalProfileSpace and 3) shl 6) or ((s.generalTierFlag and 1) shl 5) or (s.generalProfileIdc and 0x1F))
            .raw(s.compatFlags).raw(s.constraintFlags).u8(s.generalLevelIdc)
            .u16(0xF000).u8(0xFC).u8(0xFC or (s.chromaFormatIdc and 3))
            .u8(0xF8 or (s.bitDepthLumaMinus8 and 7)).u8(0xF8 or (s.bitDepthChromaMinus8 and 7)).u16(0)
            .u8((((s.maxSubLayersMinus1 + 1) and 7) shl 3) or ((s.temporalIdNestingFlag and 1) shl 2) or 3).u8(3)
        for ((t, list) in listOf(32 to p.vps, 33 to p.sps, 34 to p.pps)) {
            if (list.size > MAX_U16) fail("Jumlah NALU parameter set HEVC terlalu banyak.")
            pay.u8(0x80 or t).u16(list.size)
            for (n in list) { if (n.size > MAX_U16) fail("Ukuran NALU parameter set HEVC melebihi batas u16."); pay.u16(n.size).raw(n) }
        }
        return ByteArrayOutputStream().apply { box("hvcC", pay.toByteArray()) }.toByteArray()
    }

    private fun infeV2(id: Int, flags: Int, itemType: String, name: String) = ByteArrayOutputStream().apply {
        fullBox("infe", 2, flags, ByteArrayOutputStream().u16(id).u16(0).ascii(itemType).raw(name.toByteArray(Charsets.UTF_8)).u8(0).toByteArray())
    }.toByteArray()

    private fun buildGridDescriptor(rows: Int, cols: Int, width: Long, height: Long): ByteArray {
        val use32Bit = width > MAX_U16 || height > MAX_U16
        return ByteArrayOutputStream().apply {
            u8(0) // version
            u8(if (use32Bit) 1 else 0) // flags: 1 = 32-bit width/height
            u8((rows - 1) and 0xFF)
            u8((cols - 1) and 0xFF)
            if (use32Bit) {
                u32(width).u32(height)
            } else {
                u16(width.toInt()).u16(height.toInt())
            }
        }.toByteArray()
    }

    /**
     * Mux single-frame HEIC (legacy, tetap tersedia kalau resolusi <= 512px).
     */
    fun muxHeic(colorHevc: ByteArray, alphaHevc: ByteArray?): Result<ByteArray> = runCatching {
        val color = parseHevc(colorHevc); val alpha = alphaHevc?.let(::parseHevc); val s = color.info
        val isMain8 = (s.generalProfileIdc == 1 || s.generalProfileIdc == 3) && s.bitDepthLumaMinus8 == 0 && s.bitDepthChromaMinus8 == 0 && s.chromaFormatIdc == 1
        val brand = if (isMain8) "heic" else "heix"

        val ftyp = ByteArrayOutputStream().apply {
            box("ftyp", ByteArrayOutputStream(16).ascii(brand).u32(0).ascii("mif1").ascii(brand).toByteArray())
        }.toByteArray()

        val metaPay = ByteArrayOutputStream()
        metaPay.fullBox("hdlr", 0, 0, ByteArrayOutputStream(21).u32(0).ascii("pict").raw(ByteArray(12)).u8(0).toByteArray())
        metaPay.fullBox("pitm", 0, 0, ByteArrayOutputStream(2).u16(1).toByteArray())

        val count = if (alpha != null) 2 else 1
        metaPay.fullBox("iinf", 0, 0, ByteArrayOutputStream().u16(count).raw(infeV2(1, 0, "hvc1", "Color"))
            .apply { alpha?.let { raw(infeV2(2, 1, "hvc1", "Alpha")) } }.toByteArray())

        if (alpha != null) {
            val iref = ByteArrayOutputStream().apply { box("auxl", ByteArrayOutputStream(6).u16(2).u16(1).u16(1).toByteArray()) }
            metaPay.fullBox("iref", 0, 0, iref.toByteArray())
        }

        val bdL = (8 + s.bitDepthLumaMinus8).coerceAtMost(255).toByte()
        val bdC = (8 + s.bitDepthChromaMinus8).coerceAtMost(255).toByte()
        val ipco = ByteArrayOutputStream().raw(hvccBox(color)).apply {
            fullBox("ispe", 0, 0, ByteArrayOutputStream(8).u32(s.w).u32(s.h).toByteArray())
            box("colr", ByteArrayOutputStream(11).ascii("nclx").u16(1).u16(1).u16(1).u8(0x80).toByteArray())
            fullBox("pixi", 0, 0, byteArrayOf(3, bdL, bdC, bdC))
            if (alpha != null) {
                raw(hvccBox(alpha))
                fullBox("auxC", 0, 0, "urn:mpeg:hevc:2015:auxid:1\u0000".toByteArray(Charsets.UTF_8))
            }
        }
        val ipma = ByteArrayOutputStream().u32(count.toLong()).u16(1).u8(4).raw(byteArrayOf(0x81.toByte(), 0x82.toByte(), 3, 4))
            .apply { if (alpha != null) u16(2).u8(3).raw(byteArrayOf(0x85.toByte(), 0x82.toByte(), 0x86.toByte())) }
        val iprp = ByteArrayOutputStream().apply { box("ipco", ipco.toByteArray()); fullBox("ipma", 0, 0, ipma.toByteArray()) }
        metaPay.box("iprp", iprp.toByteArray())

        val cLen = color.mdat.size.toLong(); val aLen = alpha?.mdat?.size?.toLong()
        if (cLen > MAX_U32 || (aLen != null && aLen > MAX_U32)) fail("Data HEIC melebihi 4 GB.")
        val iloc = ByteArrayOutputStream().u8(0x44).u8(0).u16(count).u16(1).u16(0).u16(1)
        val cOffPos = iloc.size(); iloc.u32(0).u32(cLen)
        val aOffPos = aLen?.let { len -> iloc.u16(2).u16(0).u16(1); iloc.size().also { iloc.u32(0).u32(len) } }
        val ilocOffsetInMetaPay = metaPay.size()
        metaPay.fullBox("iloc", 0, 0, iloc.toByteArray())

        val meta = ByteArrayOutputStream().apply { fullBox("meta", 0, 0, metaPay.toByteArray()) }.toByteArray()
        val mdatTotal = 8L + cLen + (aLen ?: 0L); val mdatStart = ftyp.size.toLong() + meta.size.toLong() + 8L
        if (mdatTotal > MAX_U32 || mdatStart > MAX_U32 || (aLen != null && mdatStart + cLen > MAX_U32)) fail("Ukuran file HEIC melebihi 4 GB.")
        patchU32(meta, 12 + ilocOffsetInMetaPay + 12 + cOffPos, mdatStart)
        if (aOffPos != null) patchU32(meta, 12 + ilocOffsetInMetaPay + 12 + aOffPos, mdatStart + cLen)

        ByteArrayOutputStream((ftyp.size.toLong() + meta.size.toLong() + mdatTotal).toInt())
            .raw(ftyp).raw(meta).u32(mdatTotal).ascii("mdat").raw(color.mdat).apply { alpha?.let { raw(it.mdat) } }.toByteArray()
    }

    /**
     * Mux Grid-Tiled HEIC (standar iPhone, wajib agar Google Photos & WhatsApp mau buka resolusi besar).
     * Urutan [tilesHevc] harus row-major: baris 0 (kiri -> kanan), baris 1 (kiri -> kanan), dst.
     */
    fun muxHeicGrid(
        tilesHevc: List<ByteArray>,
        rows: Int,
        cols: Int,
        outputWidth: Long,
        outputHeight: Long,
    ): Result<ByteArray> = runCatching {
        if (rows < 1 || cols < 1 || tilesHevc.size != rows * cols) {
            fail("Jumlah tile HEIC (${tilesHevc.size}) tidak cocok dengan grid ${rows}x${cols}.")
        }
        if (tilesHevc.size == 1 && outputWidth <= TILE_SIZE && outputHeight <= TILE_SIZE) {
            return muxHeic(tilesHevc[0], null)
        }

        val parsedTiles = tilesHevc.map(::parseHevc)
        val first = parsedTiles[0]
        val s = first.info
        val isMain8 = (s.generalProfileIdc == 1 || s.generalProfileIdc == 3) &&
            s.bitDepthLumaMinus8 == 0 && s.bitDepthChromaMinus8 == 0 && s.chromaFormatIdc == 1
        val brand = if (isMain8) "heic" else "heix"

        val ftyp = ByteArrayOutputStream().apply {
            box("ftyp", ByteArrayOutputStream(16).ascii(brand).u32(0).ascii("mif1").ascii(brand).toByteArray())
        }.toByteArray()

        val gridItemId = 1
        val totalItems = 1 + parsedTiles.size // item 1 = grid, item 2..N = hvc1 tiles

        val metaPay = ByteArrayOutputStream()
        metaPay.fullBox("hdlr", 0, 0, ByteArrayOutputStream(21).u32(0).ascii("pict").raw(ByteArray(12)).u8(0).toByteArray())
        metaPay.fullBox("pitm", 0, 0, ByteArrayOutputStream(2).u16(gridItemId).toByteArray())

        val iinfPay = ByteArrayOutputStream().u16(totalItems)
        iinfPay.raw(infeV2(gridItemId, 0, "grid", "Color"))
        for (i in parsedTiles.indices) {
            iinfPay.raw(infeV2(gridItemId + 1 + i, 1, "hvc1", "Tile${i + 1}"))
        }
        metaPay.fullBox("iinf", 0, 0, iinfPay.toByteArray())

        // iref dimg: item 1 (grid) mereferensikan semua tile (2..N)
        val dimgPay = ByteArrayOutputStream().u16(gridItemId).u16(parsedTiles.size)
        for (i in parsedTiles.indices) dimgPay.u16(gridItemId + 1 + i)
        val irefPay = ByteArrayOutputStream().apply { box("dimg", dimgPay.toByteArray()) }
        metaPay.fullBox("iref", 0, 0, irefPay.toByteArray())

        val bdL = (8 + s.bitDepthLumaMinus8).coerceAtMost(255).toByte()
        val bdC = (8 + s.bitDepthChromaMinus8).coerceAtMost(255).toByte()
        val ipco = ByteArrayOutputStream().apply {
            raw(hvccBox(first))                                                                          // #1: hvcC (tiles)
            fullBox("ispe", 0, 0, ByteArrayOutputStream(8).u32(s.w).u32(s.h).toByteArray())              // #2: ispe (tile size)
            fullBox("ispe", 0, 0, ByteArrayOutputStream(8).u32(outputWidth).u32(outputHeight).toByteArray()) // #3: ispe (full grid)
            box("colr", ByteArrayOutputStream(11).ascii("nclx").u16(1).u16(1).u16(1).u8(0x80).toByteArray()) // #4: colr
            fullBox("pixi", 0, 0, byteArrayOf(3, bdL, bdC, bdC))                                         // #5: pixi
        }
        val ipma = ByteArrayOutputStream().u32(totalItems.toLong())
        // Grid item: #3 ispe (full), #4 colr, #5 pixi
        ipma.u16(gridItemId).u8(3).raw(byteArrayOf(0x83.toByte(), 4, 5))
        // Setiap tile item: #1 hvcC (essential), #2 ispe (tile, essential)
        for (i in parsedTiles.indices) {
            ipma.u16(gridItemId + 1 + i).u8(2).raw(byteArrayOf(0x81.toByte(), 0x82.toByte()))
        }
        val iprp = ByteArrayOutputStream().apply {
            box("ipco", ipco.toByteArray())
            fullBox("ipma", 0, 0, ipma.toByteArray())
        }
        metaPay.box("iprp", iprp.toByteArray())

        // Data descriptor untuk item grid disimpan di dalam mdat tepat sebelum tile pertama
        val gridDesc = buildGridDescriptor(rows, cols, outputWidth, outputHeight)
        val iloc = ByteArrayOutputStream().u8(0x44).u8(0).u16(totalItems)
        val patchPositions = IntArray(totalItems)

        // Entry grid item (id=1)
        iloc.u16(gridItemId).u16(0).u16(1)
        patchPositions[0] = iloc.size()
        iloc.u32(0).u32(gridDesc.size.toLong())

        // Entry tile items (id=2..N)
        for (i in parsedTiles.indices) {
            iloc.u16(gridItemId + 1 + i).u16(0).u16(1)
            patchPositions[i + 1] = iloc.size()
            iloc.u32(0).u32(parsedTiles[i].mdat.size.toLong())
        }

        val ilocOffsetInMetaPay = metaPay.size()
        metaPay.fullBox("iloc", 0, 0, iloc.toByteArray())

        val meta = ByteArrayOutputStream().apply { fullBox("meta", 0, 0, metaPay.toByteArray()) }.toByteArray()
        val mdatPayloadLen = gridDesc.size.toLong() + parsedTiles.sumOf { it.mdat.size.toLong() }
        val mdatTotal = 8L + mdatPayloadLen
        val mdatStart = ftyp.size.toLong() + meta.size.toLong() + 8L
        if (mdatTotal > MAX_U32 || mdatStart > MAX_U32) fail("Ukuran file HEIC melebihi 4 GB.")

        var cursor = mdatStart
        val baseIlocOff = 12 + ilocOffsetInMetaPay + 12
        patchU32(meta, baseIlocOff + patchPositions[0], cursor)
        cursor += gridDesc.size.toLong()
        for (i in parsedTiles.indices) {
            patchU32(meta, baseIlocOff + patchPositions[i + 1], cursor)
            cursor += parsedTiles[i].mdat.size.toLong()
        }

        ByteArrayOutputStream((ftyp.size.toLong() + meta.size.toLong() + mdatTotal).toInt())
            .raw(ftyp).raw(meta).u32(mdatTotal).ascii("mdat")
            .raw(gridDesc)
            .apply { parsedTiles.forEach { raw(it.mdat) } }
            .toByteArray()
    }

    fun muxHeicFiles(colorPath: File, alphaPath: File?, outputPath: File): Result<Unit> {
        val bytes = try {
            muxHeic(colorPath.readBytes(), alphaPath?.readBytes()).getOrElse { return Result.failure(it) }
        } catch (e: Exception) {
            return Result.failure(IllegalStateException("Gagal membaca temp HEVC: ${e.message}", e))
        } finally {
            try { colorPath.delete() } catch (_: Throwable) {}
            try { alphaPath?.delete() } catch (_: Throwable) {}
        }
        return runCatching { outputPath.writeBytes(bytes) }
            .recoverCatching { throw IllegalStateException("Gagal menulis file HEIC: ${it.message}", it) }
    }

    fun muxHeicGridFiles(
        tilePaths: List<File>,
        rows: Int,
        cols: Int,
        outputWidth: Long,
        outputHeight: Long,
        outputPath: File,
    ): Result<Unit> {
        val bytes = try {
            muxHeicGrid(tilePaths.map { it.readBytes() }, rows, cols, outputWidth, outputHeight)
                .getOrElse { return Result.failure(it) }
        } catch (e: Exception) {
            return Result.failure(IllegalStateException("Gagal membaca temp tile HEVC: ${e.message}", e))
        } finally {
            tilePaths.forEach { try { it.delete() } catch (_: Throwable) {} }
        }
        return runCatching { outputPath.writeBytes(bytes) }
            .recoverCatching { throw IllegalStateException("Gagal menulis file HEIC grid: ${it.message}", it) }
    }
}
