use std::fs;
use std::path::Path;

pub const HEIC_COLOR_TEMP_NAME: &str = "aeroshi_heic_color.h265";
pub const HEIC_ALPHA_TEMP_NAME: &str = "aeroshi_heic_alpha.h265";

struct BitReader<'a> {
    data: &'a [u8],
    bit_pos: usize,
}

impl<'a> BitReader<'a> {
    fn new(data: &'a [u8]) -> Self {
        Self { data, bit_pos: 0 }
    }

    fn read_bits(&mut self, count: u32) -> Result<u32, String> {
        let mut val = 0u32;
        for _ in 0..count {
            let byte_idx = self.bit_pos / 8;
            if byte_idx >= self.data.len() {
                return Err("SPS HEVC terpotong saat parsing hvcC.".to_string());
            }
            let shift = 7 - (self.bit_pos % 8);
            let bit = (self.data[byte_idx] >> shift) & 1;
            val = (val << 1) | (bit as u32);
            self.bit_pos += 1;
        }
        Ok(val)
    }

    fn read_bytes<const N: usize>(&mut self) -> Result<[u8; N], String> {
        let mut out = [0u8; N];
        for b in &mut out {
            *b = self.read_bits(8)? as u8;
        }
        Ok(out)
    }

    fn skip_bits(&mut self, count: usize) -> Result<(), String> {
        let next = self
            .bit_pos
            .checked_add(count)
            .ok_or_else(|| "Offset bit SPS overflow.".to_string())?;
        if (next + 7) / 8 > self.data.len() {
            return Err("SPS HEVC terpotong saat skip field.".to_string());
        }
        self.bit_pos = next;
        Ok(())
    }

    fn read_ue(&mut self) -> Result<u32, String> {
        let mut zeros = 0u32;
        while self.read_bits(1)? == 0 {
            zeros += 1;
            if zeros > 31 {
                return Err("Nilai Exp-Golomb SPS HEVC tidak valid.".to_string());
            }
        }
        if zeros == 0 {
            Ok(0)
        } else {
            let suffix = self.read_bits(zeros)?;
            let base = (1u32 << zeros) - 1;
            base.checked_add(suffix)
                .ok_or_else(|| "Nilai Exp-Golomb SPS HEVC overflow.".to_string())
        }
    }
}

struct SpsInfo {
    max_sub_layers_minus1: u8,
    temporal_id_nesting_flag: u8,
    general_profile_space: u8,
    general_tier_flag: u8,
    general_profile_idc: u8,
    general_profile_compatibility_flags: [u8; 4],
    general_constraint_indicator_flags: [u8; 6],
    general_level_idc: u8,
    chroma_format_idc: u8,
    bit_depth_luma_minus8: u8,
    bit_depth_chroma_minus8: u8,
    cropped_width: u32,
    cropped_height: u32,
}

struct ParsedHevc<'a> {
    vps: Vec<&'a [u8]>,
    sps: Vec<&'a [u8]>,
    pps: Vec<&'a [u8]>,
    sps_info: SpsInfo,
    mdat_samples: Vec<u8>,
}

fn find_start_code(data: &[u8], from: usize) -> Option<(usize, usize)> {
    let mut i = from;
    while i + 3 <= data.len() {
        if data[i] == 0 && data[i + 1] == 0 {
            if i + 4 <= data.len() && data[i + 2] == 0 && data[i + 3] == 1 {
                return Some((i, 4));
            }
            if data[i + 2] == 1 {
                return Some((i, 3));
            }
        }
        i += 1;
    }
    None
}

fn split_annex_b(data: &[u8]) -> Vec<&[u8]> {
    let mut nals = Vec::new();
    let Some((mut pos, mut sc_len)) = find_start_code(data, 0) else {
        return nals;
    };

    loop {
        let nal_start = pos + sc_len;
        if let Some((next_pos, next_len)) = find_start_code(data, nal_start) {
            if next_pos > nal_start {
                nals.push(&data[nal_start..next_pos]);
            }
            pos = next_pos;
            sc_len = next_len;
        } else {
            if data.len() > nal_start {
                nals.push(&data[nal_start..]);
            }
            break;
        }
    }
    nals
}

fn strip_emulation_prevention(raw: &[u8]) -> Vec<u8> {
    let mut out = Vec::with_capacity(raw.len());
    let mut zeros = 0u32;
    for &b in raw {
        if zeros >= 2 && b == 0x03 {
            zeros = 0;
            continue;
        }
        out.push(b);
        if b == 0 {
            zeros += 1;
        } else {
            zeros = 0;
        }
    }
    out
}

fn trim_trailing_zeros(nal: &[u8]) -> &[u8] {
    let mut end = nal.len();
    while end > 2 && nal[end - 1] == 0 {
        end -= 1;
    }
    &nal[..end]
}

fn parse_sps(nal: &[u8]) -> Result<SpsInfo, String> {
    if nal.len() <= 2 {
        return Err("NALU SPS HEVC terlalu pendek.".to_string());
    }
    let rbsp = strip_emulation_prevention(&nal[2..]);
    let mut br = BitReader::new(&rbsp);

    let _vps_id = br.read_bits(4)?;
    let max_sub_layers_minus1 = br.read_bits(3)? as u8;
    let temporal_id_nesting_flag = br.read_bits(1)? as u8;

    let general_profile_space = br.read_bits(2)? as u8;
    let general_tier_flag = br.read_bits(1)? as u8;
    let general_profile_idc = br.read_bits(5)? as u8;
    let general_profile_compatibility_flags = br.read_bytes::<4>()?;
    let general_constraint_indicator_flags = br.read_bytes::<6>()?;
    let general_level_idc = br.read_bits(8)? as u8;

    let mut sub_profile_present = [false; 7];
    let mut sub_level_present = [false; 7];
    let sub_count = (max_sub_layers_minus1 as usize).min(7);
    for i in 0..sub_count {
        sub_profile_present[i] = br.read_bits(1)? != 0;
        sub_level_present[i] = br.read_bits(1)? != 0;
    }
    if max_sub_layers_minus1 > 0 {
        for _ in max_sub_layers_minus1..8 {
            br.skip_bits(2)?;
        }
    }
    for i in 0..sub_count {
        if sub_profile_present[i] {
            br.skip_bits(88)?;
        }
        if sub_level_present[i] {
            br.skip_bits(8)?;
        }
    }

    let _sps_id = br.read_ue()?;
    let chroma_format_idc = br.read_ue()?;
    let separate_colour_plane_flag = if chroma_format_idc == 3 {
        br.read_bits(1)?
    } else {
        0
    };

    let pic_width = br.read_ue()?;
    let pic_height = br.read_ue()?;
    let conf_window_flag = br.read_bits(1)? != 0;
    let (conf_l, conf_r, conf_t, conf_b) = if conf_window_flag {
        (br.read_ue()?, br.read_ue()?, br.read_ue()?, br.read_ue()?)
    } else {
        (0, 0, 0, 0)
    };

    let bit_depth_luma_minus8 = br.read_ue()?;
    let bit_depth_chroma_minus8 = br.read_ue()?;

    let (sub_w, sub_h) = if separate_colour_plane_flag == 1 || chroma_format_idc == 0 || chroma_format_idc == 3 {
        (1u32, 1u32)
    } else if chroma_format_idc == 1 {
        (2u32, 2u32)
    } else {
        (2u32, 1u32)
    };

    let crop_x = conf_l
        .saturating_add(conf_r)
        .saturating_mul(sub_w);
    let crop_y = conf_t
        .saturating_add(conf_b)
        .saturating_mul(sub_h);
    let cropped_width = pic_width
        .checked_sub(crop_x)
        .filter(|&w| w > 0)
        .ok_or_else(|| "Dimensi lebar SPS HEVC tidak valid.".to_string())?;
    let cropped_height = pic_height
        .checked_sub(crop_y)
        .filter(|&h| h > 0)
        .ok_or_else(|| "Dimensi tinggi SPS HEVC tidak valid.".to_string())?;

    Ok(SpsInfo {
        max_sub_layers_minus1,
        temporal_id_nesting_flag,
        general_profile_space,
        general_tier_flag,
        general_profile_idc,
        general_profile_compatibility_flags,
        general_constraint_indicator_flags,
        general_level_idc,
        chroma_format_idc: chroma_format_idc.min(3) as u8,
        bit_depth_luma_minus8: bit_depth_luma_minus8.min(7) as u8,
        bit_depth_chroma_minus8: bit_depth_chroma_minus8.min(7) as u8,
        cropped_width,
        cropped_height,
    })
}

fn parse_hevc_stream(bitstream: &[u8]) -> Result<ParsedHevc<'_>, String> {
    let mut vps = Vec::new();
    let mut sps = Vec::new();
    let mut pps = Vec::new();
    let mut mdat_samples = Vec::new();

    for raw_nal in split_annex_b(bitstream) {
        if raw_nal.len() < 2 {
            continue;
        }
        let nal_type = (raw_nal[0] >> 1) & 0x3F;
        match nal_type {
            32 => vps.push(trim_trailing_zeros(raw_nal)),
            33 => sps.push(trim_trailing_zeros(raw_nal)),
            34 => pps.push(trim_trailing_zeros(raw_nal)),
            0..=31 => {
                let len = u32::try_from(raw_nal.len())
                    .map_err(|_| "Ukuran slice HEVC melebihi batas u32.".to_string())?;
                mdat_samples.extend_from_slice(&len.to_be_bytes());
                mdat_samples.extend_from_slice(raw_nal);
            }
            _ => {} // buang AUD (35), EOS/EOB (36/37), Filler (38), SEI (39/40)
        }
    }

    if vps.is_empty() || sps.is_empty() || pps.is_empty() {
        return Err("Bitstream HEVC tidak lengkap (VPS/SPS/PPS tidak ditemukan).".to_string());
    }
    if mdat_samples.is_empty() {
        return Err("Bitstream HEVC tidak memiliki data gambar (VCL slice kosong).".to_string());
    }

    let sps_info = parse_sps(sps[0])?;
    Ok(ParsedHevc {
        vps,
        sps,
        pps,
        sps_info,
        mdat_samples,
    })
}

fn write_box(out: &mut Vec<u8>, box_type: &[u8; 4], payload: &[u8]) -> Result<(), String> {
    let total = 8usize
        .checked_add(payload.len())
        .ok_or_else(|| "Ukuran box HEIC overflow.".to_string())?;
    let size = u32::try_from(total).map_err(|_| "Box HEIC melebihi 4 GB.".to_string())?;
    out.extend_from_slice(&size.to_be_bytes());
    out.extend_from_slice(box_type);
    out.extend_from_slice(payload);
    Ok(())
}

fn write_full_box(
    out: &mut Vec<u8>,
    box_type: &[u8; 4],
    version: u8,
    flags: u32,
    payload: &[u8],
) -> Result<(), String> {
    let total = 12usize
        .checked_add(payload.len())
        .ok_or_else(|| "Ukuran full box HEIC overflow.".to_string())?;
    let size = u32::try_from(total).map_err(|_| "Full box HEIC melebihi 4 GB.".to_string())?;
    out.extend_from_slice(&size.to_be_bytes());
    out.extend_from_slice(box_type);
    out.push(version);
    out.push(((flags >> 16) & 0xFF) as u8);
    out.push(((flags >> 8) & 0xFF) as u8);
    out.push((flags & 0xFF) as u8);
    out.extend_from_slice(payload);
    Ok(())
}

fn build_hvcc_box(parsed: &ParsedHevc<'_>) -> Result<Vec<u8>, String> {
    let s = &parsed.sps_info;
    let mut payload = Vec::new();
    payload.push(1); // configurationVersion
    payload.push(
        ((s.general_profile_space & 0x03) << 6)
            | ((s.general_tier_flag & 0x01) << 5)
            | (s.general_profile_idc & 0x1F),
    );
    payload.extend_from_slice(&s.general_profile_compatibility_flags);
    payload.extend_from_slice(&s.general_constraint_indicator_flags);
    payload.push(s.general_level_idc);
    payload.extend_from_slice(&0xF000u16.to_be_bytes()); // min_spatial_segmentation_idc = 0
    payload.push(0xFC); // parallelismType = 0
    payload.push(0xFC | (s.chroma_format_idc & 0x03));
    payload.push(0xF8 | (s.bit_depth_luma_minus8 & 0x07));
    payload.push(0xF8 | (s.bit_depth_chroma_minus8 & 0x07));
    payload.extend_from_slice(&0u16.to_be_bytes()); // avgFrameRate = 0

    let num_temporal_layers = (s.max_sub_layers_minus1.saturating_add(1)) & 0x07;
    payload.push((num_temporal_layers << 3) | ((s.temporal_id_nesting_flag & 0x01) << 2) | 3);

    let arrays: [(u8, &[&[u8]]); 3] = [
        (32, &parsed.vps),
        (33, &parsed.sps),
        (34, &parsed.pps),
    ];
    payload.push(arrays.len() as u8);
    for (nal_type, nals) in arrays {
        payload.push(0x80 | nal_type); // array_completeness = 1
        let count = u16::try_from(nals.len())
            .map_err(|_| "Jumlah NALU parameter set HEVC terlalu banyak.".to_string())?;
        payload.extend_from_slice(&count.to_be_bytes());
        for nal in nals {
            let nal_len = u16::try_from(nal.len())
                .map_err(|_| "Ukuran NALU parameter set HEVC melebihi batas u16.".to_string())?;
            payload.extend_from_slice(&nal_len.to_be_bytes());
            payload.extend_from_slice(nal);
        }
    }

    let mut out = Vec::new();
    write_box(&mut out, b"hvcC", &payload)?;
    Ok(out)
}

fn build_infe_v2(item_id: u16, flags: u32, name: &[u8]) -> Result<Vec<u8>, String> {
    let mut payload = Vec::with_capacity(9 + name.len());
    payload.extend_from_slice(&item_id.to_be_bytes());
    payload.extend_from_slice(&0u16.to_be_bytes()); // item_protection_index
    payload.extend_from_slice(b"hvc1");
    payload.extend_from_slice(name);
    payload.push(0); // null-terminated UTF-8 string

    let mut out = Vec::new();
    write_full_box(&mut out, b"infe", 2, flags, &payload)?;
    Ok(out)
}

pub fn mux_heic(color_hevc: &[u8], alpha_hevc: Option<&[u8]>) -> Result<Vec<u8>, String> {
    let color = parse_hevc_stream(color_hevc)?;
    let alpha = match alpha_hevc {
        Some(bytes) => Some(parse_hevc_stream(bytes)?),
        None => None,
    };

    let s = &color.sps_info;
    let is_main_8bit_420 = (s.general_profile_idc == 1 || s.general_profile_idc == 3)
        && s.bit_depth_luma_minus8 == 0
        && s.bit_depth_chroma_minus8 == 0
        && s.chroma_format_idc == 1;

    // 1. ftyp
    let mut ftyp_payload = Vec::with_capacity(16);
    if is_main_8bit_420 {
        ftyp_payload.extend_from_slice(b"heic"); // major_brand
        ftyp_payload.extend_from_slice(&0u32.to_be_bytes()); // minor_version
        ftyp_payload.extend_from_slice(b"mif1");
        ftyp_payload.extend_from_slice(b"heic");
    } else {
        ftyp_payload.extend_from_slice(b"heix"); // Main10 / 4:2:2 / 4:4:4
        ftyp_payload.extend_from_slice(&0u32.to_be_bytes());
        ftyp_payload.extend_from_slice(b"mif1");
        ftyp_payload.extend_from_slice(b"heix");
    }
    let mut ftyp = Vec::new();
    write_box(&mut ftyp, b"ftyp", &ftyp_payload)?;

    // 2. meta
    let mut meta_payload = Vec::new();

    // hdlr ("pict")
    let mut hdlr_payload = Vec::with_capacity(21);
    hdlr_payload.extend_from_slice(&0u32.to_be_bytes()); // pre_defined
    hdlr_payload.extend_from_slice(b"pict");
    hdlr_payload.extend_from_slice(&[0u8; 12]); // reserved
    hdlr_payload.push(0); // empty name
    write_full_box(&mut meta_payload, b"hdlr", 0, 0, &hdlr_payload)?;

    // pitm (primary item = 1)
    write_full_box(&mut meta_payload, b"pitm", 0, 0, &1u16.to_be_bytes())?;

    // iinf
    let item_count: u16 = if alpha.is_some() { 2 } else { 1 };
    let mut iinf_payload = Vec::new();
    iinf_payload.extend_from_slice(&item_count.to_be_bytes());
    iinf_payload.extend_from_slice(&build_infe_v2(1, 0, b"Color")?);
    if alpha.is_some() {
        // flags=1 menandai item auxiliary agar disembunyikan dari viewer galeri
        iinf_payload.extend_from_slice(&build_infe_v2(2, 1, b"Alpha")?);
    }
    write_full_box(&mut meta_payload, b"iinf", 0, 0, &iinf_payload)?;

    // iref (khusus kalau alpha ada: item 2 -> auxl -> item 1)
    if alpha.is_some() {
        let mut auxl_payload = Vec::with_capacity(6);
        auxl_payload.extend_from_slice(&2u16.to_be_bytes()); // from_item_ID (alpha)
        auxl_payload.extend_from_slice(&1u16.to_be_bytes()); // reference_count
        auxl_payload.extend_from_slice(&1u16.to_be_bytes()); // to_item_ID (color)
        let mut iref_payload = Vec::new();
        write_box(&mut iref_payload, b"auxl", &auxl_payload)?;
        write_full_box(&mut meta_payload, b"iref", 0, 0, &iref_payload)?;
    }

    // iprp -> ipco + ipma
    let mut ipco_payload = Vec::new();
    // prop #1: color hvcC
    ipco_payload.extend_from_slice(&build_hvcc_box(&color)?);
    // prop #2: ispe (width, height dari SPS cropped)
    let mut ispe_payload = Vec::with_capacity(8);
    ispe_payload.extend_from_slice(&s.cropped_width.to_be_bytes());
    ispe_payload.extend_from_slice(&s.cropped_height.to_be_bytes());
    write_full_box(&mut ipco_payload, b"ispe", 0, 0, &ispe_payload)?;
    // prop #3: colr (nclx BT.709 full-range, selaras dengan out_color_matrix=bt709:out_range=pc)
    let mut colr_payload = Vec::with_capacity(11);
    colr_payload.extend_from_slice(b"nclx");
    colr_payload.extend_from_slice(&1u16.to_be_bytes()); // colour_primaries: BT.709
    colr_payload.extend_from_slice(&1u16.to_be_bytes()); // transfer_characteristics: BT.709
    colr_payload.extend_from_slice(&1u16.to_be_bytes()); // matrix_coefficients: BT.709
    colr_payload.push(0x80); // full_range_flag = 1
    write_box(&mut ipco_payload, b"colr", &colr_payload)?;
    // prop #4: pixi (bit depth warna)
    let bd_l = 8u8.saturating_add(s.bit_depth_luma_minus8);
    let bd_c = 8u8.saturating_add(s.bit_depth_chroma_minus8);
    write_full_box(&mut ipco_payload, b"pixi", 0, 0, &[3, bd_l, bd_c, bd_c])?;

    if let Some(ref a) = alpha {
        // prop #5: alpha hvcC
        ipco_payload.extend_from_slice(&build_hvcc_box(a)?);
        // prop #6: auxC (standar alpha HEIC untuk iOS / Android / libheif)
        write_full_box(
            &mut ipco_payload,
            b"auxC",
            0,
            0,
            b"urn:mpeg:hevc:2015:auxid:1\0",
        )?;
    }

    let mut iprp_payload = Vec::new();
    write_box(&mut iprp_payload, b"ipco", &ipco_payload)?;

    let mut ipma_payload = Vec::new();
    ipma_payload.extend_from_slice(&(item_count as u32).to_be_bytes());
    // Item 1 (Color): hvcC (essential), ispe, colr, pixi
    ipma_payload.extend_from_slice(&1u16.to_be_bytes());
    ipma_payload.push(4);
    ipma_payload.extend_from_slice(&[0x80 | 1, 2, 3, 4]);
    if alpha.is_some() {
        // Item 2 (Alpha): alpha hvcC (essential), shared ispe, auxC (essential)
        ipma_payload.extend_from_slice(&2u16.to_be_bytes());
        ipma_payload.push(3);
        ipma_payload.extend_from_slice(&[0x80 | 5, 2, 0x80 | 6]);
    }
    write_full_box(&mut iprp_payload, b"ipma", 0, 0, &ipma_payload)?;
    write_box(&mut meta_payload, b"iprp", &iprp_payload)?;

    // iloc (v0, offset_size=4, length_size=4; offset diisi setelah ukuran meta diketahui)
    let color_len_u32 = u32::try_from(color.mdat_samples.len())
        .map_err(|_| "Data warna HEIC melebihi 4 GB.".to_string())?;
    let alpha_len_u32 = match alpha {
        Some(ref a) => Some(
            u32::try_from(a.mdat_samples.len())
                .map_err(|_| "Data alpha HEIC melebihi 4 GB.".to_string())?,
        ),
        None => None,
    };

    let mut iloc_payload = Vec::new();
    iloc_payload.push(0x44); // offset_size=4, length_size=4
    iloc_payload.push(0x00); // base_offset_size=0, reserved=0
    iloc_payload.extend_from_slice(&item_count.to_be_bytes());

    iloc_payload.extend_from_slice(&1u16.to_be_bytes()); // item_ID
    iloc_payload.extend_from_slice(&0u16.to_be_bytes()); // data_reference_index
    iloc_payload.extend_from_slice(&1u16.to_be_bytes()); // extent_count
    let color_off_pos = iloc_payload.len();
    iloc_payload.extend_from_slice(&0u32.to_be_bytes()); // placeholder
    iloc_payload.extend_from_slice(&color_len_u32.to_be_bytes());

    let alpha_off_pos = alpha_len_u32.map(|len| {
        iloc_payload.extend_from_slice(&2u16.to_be_bytes());
        iloc_payload.extend_from_slice(&0u16.to_be_bytes());
        iloc_payload.extend_from_slice(&1u16.to_be_bytes());
        let pos = iloc_payload.len();
        iloc_payload.extend_from_slice(&0u32.to_be_bytes()); // placeholder
        iloc_payload.extend_from_slice(&len.to_be_bytes());
        pos
    });

    let iloc_payload_start = meta_payload.len() + 12;
    write_full_box(&mut meta_payload, b"iloc", 0, 0, &iloc_payload)?;

    let mut meta = Vec::new();
    write_full_box(&mut meta, b"meta", 0, 0, &meta_payload)?;

    let mdat_payload_len = color
        .mdat_samples
        .len()
        .checked_add(alpha.as_ref().map_or(0, |a| a.mdat_samples.len()))
        .ok_or_else(|| "Ukuran payload mdat HEIC overflow.".to_string())?;
    let mdat_start_offset = ftyp
        .len()
        .checked_add(meta.len())
        .and_then(|n| n.checked_add(8))
        .ok_or_else(|| "Offset mdat HEIC overflow.".to_string())?;
    let color_offset_u32 = u32::try_from(mdat_start_offset)
        .map_err(|_| "Ukuran file HEIC melebihi 4 GB.".to_string())?;

    let meta_hdr = 12usize;
    let c_patch = meta_hdr + iloc_payload_start + color_off_pos;
    meta[c_patch..c_patch + 4].copy_from_slice(&color_offset_u32.to_be_bytes());
    if let Some(a_pos) = alpha_off_pos {
        let alpha_offset_u32 = color_offset_u32
            .checked_add(color_len_u32)
            .ok_or_else(|| "Ukuran file HEIC melebihi 4 GB.".to_string())?;
        let a_patch = meta_hdr + iloc_payload_start + a_pos;
        meta[a_patch..a_patch + 4].copy_from_slice(&alpha_offset_u32.to_be_bytes());
    }

    // 3. mdat
    let mdat_total = 8usize
        .checked_add(mdat_payload_len)
        .ok_or_else(|| "Ukuran mdat HEIC overflow.".to_string())?;
    let mdat_size_u32 = u32::try_from(mdat_total)
        .map_err(|_| "Ukuran mdat HEIC melebihi 4 GB.".to_string())?;

    let mut out = Vec::with_capacity(ftyp.len() + meta.len() + mdat_total);
    out.extend_from_slice(&ftyp);
    out.extend_from_slice(&meta);
    out.extend_from_slice(&mdat_size_u32.to_be_bytes());
    out.extend_from_slice(b"mdat");
    out.extend_from_slice(&color.mdat_samples);
    if let Some(ref a) = alpha {
        out.extend_from_slice(&a.mdat_samples);
    }
    Ok(out)
}

pub fn mux_heic_files(
    color_path: &Path,
    alpha_path: Option<&Path>,
    output_path: &Path,
) -> Result<(), String> {
    let color_bytes = fs::read(color_path)
        .map_err(|e| format!("Gagal membaca temp HEVC warna: {e}"))?;
    let alpha_bytes = match alpha_path {
        Some(p) => Some(fs::read(p).map_err(|e| format!("Gagal membaca temp HEVC alpha: {e}"))?),
        None => None,
    };

    let heic_bytes = mux_heic(&color_bytes, alpha_bytes.as_deref());

    let _ = fs::remove_file(color_path);
    if let Some(p) = alpha_path {
        let _ = fs::remove_file(p);
    }

    let bytes = heic_bytes?;
    fs::write(output_path, bytes).map_err(|e| format!("Gagal menulis file HEIC: {e}"))
}
