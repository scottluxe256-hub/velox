#pragma once

#include <array>
#include <cstddef>
#include <cstdint>
#include <cstdio>
#include <fstream>
#include <optional>
#include <span>
#include <string>
#include <string_view>
#include <utility>
#include <vector>

namespace aeroshi::photo::heic {

struct ColrNclx {
    uint16_t primaries = 1; // 1 = BT.709, 12 = Display P3
    uint16_t transfer  = 1; // 1 = BT.709, 13 = sRGB
    uint16_t matrix    = 1; // 1 = BT.709
    bool full_range    = true;
};

struct MuxResult {
    std::vector<uint8_t> bytes;
    std::string error;
    bool ok() const { return error.empty(); }
};

namespace detail {

struct BitReader {
    std::span<const uint8_t> data;
    size_t bit_pos = 0;

    bool readBits(uint32_t count, uint32_t& out) {
        out = 0;
        for (uint32_t i = 0; i < count; ++i) {
            const size_t idx = bit_pos / 8;
            if (idx >= data.size()) return false;
            const uint32_t bit = (data[idx] >> (7 - (bit_pos % 8))) & 1u;
            out = (out << 1) | bit;
            ++bit_pos;
        }
        return true;
    }

    template <size_t N>
    bool readBytes(std::array<uint8_t, N>& out) {
        for (size_t i = 0; i < N; ++i) {
            uint32_t v = 0;
            if (!readBits(8, v)) return false;
            out[i] = static_cast<uint8_t>(v);
        }
        return true;
    }

    bool skipBits(size_t count) {
        if (count > SIZE_MAX - bit_pos) return false;
        const size_t next = bit_pos + count;
        if ((next + 7) / 8 > data.size()) return false;
        bit_pos = next;
        return true;
    }

    bool readUe(uint32_t& out) {
        uint32_t zeros = 0;
        uint32_t bit = 0;
        while (true) {
            if (!readBits(1, bit)) return false;
            if (bit == 1) break;
            if (++zeros > 31) return false;
        }
        if (zeros == 0) { out = 0; return true; }
        uint32_t suffix = 0;
        if (!readBits(zeros, suffix)) return false;
        const uint32_t base = (1u << zeros) - 1u;
        if (suffix > UINT32_MAX - base) return false;
        out = base + suffix;
        return true;
    }
};

struct SpsInfo {
    uint8_t max_sub_layers_minus1 = 0;
    uint8_t temporal_id_nesting_flag = 0;
    uint8_t general_profile_space = 0;
    uint8_t general_tier_flag = 0;
    uint8_t general_profile_idc = 0;
    std::array<uint8_t, 4> compat_flags{};
    std::array<uint8_t, 6> constraint_flags{};
    uint8_t general_level_idc = 0;
    uint8_t chroma_format_idc = 1;
    uint8_t bit_depth_luma_minus8 = 0;
    uint8_t bit_depth_chroma_minus8 = 0;
    uint32_t width = 0;
    uint32_t height = 0;
};

struct ParsedHevc {
    std::vector<std::span<const uint8_t>> vps;
    std::vector<std::span<const uint8_t>> sps;
    std::vector<std::span<const uint8_t>> pps;
    SpsInfo info{};
    std::vector<uint8_t> mdat;
};

inline void pushU16(std::vector<uint8_t>& out, uint16_t v) {
    out.push_back(static_cast<uint8_t>(v >> 8));
    out.push_back(static_cast<uint8_t>(v & 0xFF));
}

inline void pushU32(std::vector<uint8_t>& out, uint32_t v) {
    out.push_back(static_cast<uint8_t>((v >> 24) & 0xFF));
    out.push_back(static_cast<uint8_t>((v >> 16) & 0xFF));
    out.push_back(static_cast<uint8_t>((v >> 8) & 0xFF));
    out.push_back(static_cast<uint8_t>(v & 0xFF));
}

inline void pushFourCC(std::vector<uint8_t>& out, const char (&cc)[5]) {
    out.insert(out.end(), cc, cc + 4);
}

inline void patchU32(std::vector<uint8_t>& out, size_t offset, uint32_t v) {
    out[offset]     = static_cast<uint8_t>((v >> 24) & 0xFF);
    out[offset + 1] = static_cast<uint8_t>((v >> 16) & 0xFF);
    out[offset + 2] = static_cast<uint8_t>((v >> 8) & 0xFF);
    out[offset + 3] = static_cast<uint8_t>(v & 0xFF);
}

inline void writeBox(std::vector<uint8_t>& out, const char (&type)[5], std::span<const uint8_t> payload) {
    pushU32(out, static_cast<uint32_t>(8 + payload.size()));
    pushFourCC(out, type);
    out.insert(out.end(), payload.begin(), payload.end());
}

inline void writeFullBox(std::vector<uint8_t>& out, const char (&type)[5], uint8_t ver, uint32_t flags,
                         std::span<const uint8_t> payload) {
    pushU32(out, static_cast<uint32_t>(12 + payload.size()));
    pushFourCC(out, type);
    out.push_back(ver);
    out.push_back(static_cast<uint8_t>((flags >> 16) & 0xFF));
    out.push_back(static_cast<uint8_t>((flags >> 8) & 0xFF));
    out.push_back(static_cast<uint8_t>(flags & 0xFF));
    out.insert(out.end(), payload.begin(), payload.end());
}

inline std::optional<std::pair<size_t, size_t>> findStartCode(std::span<const uint8_t> d, size_t from) {
    for (size_t i = from; i + 3 <= d.size(); ++i) {
        if (d[i] == 0 && d[i + 1] == 0) {
            if (i + 4 <= d.size() && d[i + 2] == 0 && d[i + 3] == 1) return std::pair{i, size_t{4}};
            if (d[i + 2] == 1) return std::pair{i, size_t{3}};
        }
    }
    return std::nullopt;
}

inline std::span<const uint8_t> trimZeros(std::span<const uint8_t> nal) {
    size_t end = nal.size();
    while (end > 2 && nal[end - 1] == 0) --end;
    return nal.first(end);
}

inline std::vector<uint8_t> stripEpBytes(std::span<const uint8_t> raw) {
    std::vector<uint8_t> out;
    out.reserve(raw.size());
    int zeros = 0;
    for (uint8_t b : raw) {
        if (zeros >= 2 && b == 0x03) { zeros = 0; continue; }
        out.push_back(b);
        zeros = (b == 0) ? (zeros + 1) : 0;
    }
    return out;
}

inline bool parseSps(std::span<const uint8_t> nal, SpsInfo& info, std::string& err) {
    if (nal.size() <= 2) { err = "NALU SPS HEVC terlalu pendek."; return false; }
    const auto rbsp = stripEpBytes(nal.subspan(2));
    BitReader br{rbsp};
    uint32_t tmp = 0, max_sub = 0, nest = 0, p_space = 0, tier = 0, p_idc = 0, level = 0;

    if (!br.readBits(4, tmp) || !br.readBits(3, max_sub) || !br.readBits(1, nest) ||
        !br.readBits(2, p_space) || !br.readBits(1, tier) || !br.readBits(5, p_idc) ||
        !br.readBytes(info.compat_flags) || !br.readBytes(info.constraint_flags) ||
        !br.readBits(8, level)) {
        err = "SPS HEVC terpotong saat parsing hvcC.";
        return false;
    }

    const size_t sub_cnt = std::min<size_t>(max_sub, 7);
    bool sub_prof[7]{}, sub_lvl[7]{};
    for (size_t i = 0; i < sub_cnt; ++i) {
        uint32_t sp = 0, sl = 0;
        if (!br.readBits(1, sp) || !br.readBits(1, sl)) { err = "SPS HEVC terpotong."; return false; }
        sub_prof[i] = sp != 0; sub_lvl[i] = sl != 0;
    }
    if (max_sub > 0) {
        for (uint32_t i = max_sub; i < 8; ++i) {
            if (!br.skipBits(2)) { err = "SPS HEVC terpotong."; return false; }
        }
    }
    for (size_t i = 0; i < sub_cnt; ++i) {
        if (sub_prof[i] && !br.skipBits(88)) { err = "SPS HEVC terpotong."; return false; }
        if (sub_lvl[i] && !br.skipBits(8)) { err = "SPS HEVC terpotong."; return false; }
    }

    uint32_t chroma = 0, sep = 0, pw = 0, ph = 0, cw = 0;
    uint32_t cl = 0, cr = 0, ct = 0, cb = 0, bd_l = 0, bd_c = 0;
    if (!br.readUe(tmp) || !br.readUe(chroma)) { err = "Exp-Golomb SPS tidak valid."; return false; }
    if (chroma == 3 && !br.readBits(1, sep)) { err = "SPS HEVC terpotong."; return false; }
    if (!br.readUe(pw) || !br.readUe(ph) || !br.readBits(1, cw)) { err = "Dimensi SPS tidak valid."; return false; }
    if (cw && (!br.readUe(cl) || !br.readUe(cr) || !br.readUe(ct) || !br.readUe(cb))) {
        err = "Crop window SPS tidak valid."; return false;
    }
    if (!br.readUe(bd_l) || !br.readUe(bd_c)) { err = "Bit depth SPS tidak valid."; return false; }

    const uint32_t sw = (sep == 1 || chroma == 0 || chroma == 3) ? 1u : 2u;
    const uint32_t sh = (chroma == 1) ? 2u : 1u;
    const uint32_t cx = (cl + cr) * sw;
    const uint32_t cy = (ct + cb) * sh;
    if (pw <= cx || ph <= cy) { err = "Dimensi akhir SPS HEVC tidak valid."; return false; }

    info.max_sub_layers_minus1 = static_cast<uint8_t>(max_sub);
    info.temporal_id_nesting_flag = static_cast<uint8_t>(nest);
    info.general_profile_space = static_cast<uint8_t>(p_space);
    info.general_tier_flag = static_cast<uint8_t>(tier);
    info.general_profile_idc = static_cast<uint8_t>(p_idc);
    info.general_level_idc = static_cast<uint8_t>(level);
    info.chroma_format_idc = static_cast<uint8_t>(std::min(chroma, 3u));
    info.bit_depth_luma_minus8 = static_cast<uint8_t>(std::min(bd_l, 7u));
    info.bit_depth_chroma_minus8 = static_cast<uint8_t>(std::min(bd_c, 7u));
    info.width = pw - cx;
    info.height = ph - cy;
    return true;
}

inline bool parseStream(std::span<const uint8_t> data, ParsedHevc& out, std::string& err) {
    auto sc = findStartCode(data, 0);
    if (!sc) { err = "Start code Annex-B HEVC tidak ditemukan."; return false; }

    while (true) {
        const size_t start = sc->first + sc->second;
        const auto next = findStartCode(data, start);
        const size_t end = next ? next->first : data.size();
        if (end > start) {
            const auto nal = data.subspan(start, end - start);
            if (nal.size() >= 2) {
                const uint8_t type = (nal[0] >> 1) & 0x3F;
                if (type == 32) out.vps.push_back(trimZeros(nal));
                else if (type == 33) out.sps.push_back(trimZeros(nal));
                else if (type == 34) out.pps.push_back(trimZeros(nal));
                else if (type <= 31) {
                    pushU32(out.mdat, static_cast<uint32_t>(nal.size()));
                    out.mdat.insert(out.mdat.end(), nal.begin(), nal.end());
                }
            }
        }
        if (!next) break;
        sc = next;
    }

    if (out.vps.empty() || out.sps.empty() || out.pps.empty()) {
        err = "Bitstream HEVC tidak lengkap (VPS/SPS/PPS hilang).";
        return false;
    }
    if (out.mdat.empty()) {
        err = "Bitstream HEVC tidak punya data gambar (VCL slice kosong).";
        return false;
    }
    return parseSps(out.sps[0], out.info, err);
}

inline std::vector<uint8_t> buildHvcc(const ParsedHevc& p) {
    const auto& s = p.info;
    std::vector<uint8_t> pl;
    pl.push_back(1);
    pl.push_back(static_cast<uint8_t>(((s.general_profile_space & 3) << 6) |
                                      ((s.general_tier_flag & 1) << 5) |
                                      (s.general_profile_idc & 0x1F)));
    pl.insert(pl.end(), s.compat_flags.begin(), s.compat_flags.end());
    pl.insert(pl.end(), s.constraint_flags.begin(), s.constraint_flags.end());
    pl.push_back(s.general_level_idc);
    pushU16(pl, 0xF000);
    pl.push_back(0xFC);
    pl.push_back(static_cast<uint8_t>(0xFC | (s.chroma_format_idc & 3)));
    pl.push_back(static_cast<uint8_t>(0xF8 | (s.bit_depth_luma_minus8 & 7)));
    pl.push_back(static_cast<uint8_t>(0xF8 | (s.bit_depth_chroma_minus8 & 7)));
    pushU16(pl, 0);
    const uint8_t n_layers = static_cast<uint8_t>((s.max_sub_layers_minus1 + 1) & 7);
    pl.push_back(static_cast<uint8_t>((n_layers << 3) | ((s.temporal_id_nesting_flag & 1) << 2) | 3));

    const std::pair<uint8_t, const std::vector<std::span<const uint8_t>>*> sets[3] = {
        {32, &p.vps}, {33, &p.sps}, {34, &p.pps}
    };
    pl.push_back(3);
    for (const auto& [type, vec] : sets) {
        pl.push_back(static_cast<uint8_t>(0x80 | type));
        pushU16(pl, static_cast<uint16_t>(vec->size()));
        for (const auto& nal : *vec) {
            pushU16(pl, static_cast<uint16_t>(nal.size()));
            pl.insert(pl.end(), nal.begin(), nal.end());
        }
    }
    std::vector<uint8_t> box;
    writeBox(box, "hvcC", pl);
    return box;
}

inline std::vector<uint8_t> buildInfe(uint16_t id, uint32_t flags, std::string_view name) {
    std::vector<uint8_t> pl;
    pushU16(pl, id);
    pushU16(pl, 0);
    pushFourCC(pl, "hvc1");
    pl.insert(pl.end(), name.begin(), name.end());
    pl.push_back(0);
    std::vector<uint8_t> box;
    writeFullBox(box, "infe", 2, flags, pl);
    return box;
}

} // namespace detail

inline MuxResult muxHeic(
    std::span<const uint8_t> color_hevc,
    std::optional<std::span<const uint8_t>> alpha_hevc = std::nullopt,
    ColrNclx colr = {}
) {
    MuxResult res;
    detail::ParsedHevc color, alpha;
    if (!detail::parseStream(color_hevc, color, res.error)) return res;
    const bool has_alpha = alpha_hevc.has_value() && !alpha_hevc->empty();
    if (has_alpha && !detail::parseStream(*alpha_hevc, alpha, res.error)) return res;

    const auto& s = color.info;
    const bool is_heic_8bit = (s.general_profile_idc == 1 || s.general_profile_idc == 3) &&
                              s.bit_depth_luma_minus8 == 0 && s.bit_depth_chroma_minus8 == 0 &&
                              s.chroma_format_idc == 1;
    const char brand[5] = { 'h','e','i', is_heic_8bit ? 'c' : 'x', '\0' };

    // 1. ftyp
    std::vector<uint8_t> ftyp_pl, ftyp;
    detail::pushFourCC(ftyp_pl, brand);
    detail::pushU32(ftyp_pl, 0);
    detail::pushFourCC(ftyp_pl, "mif1");
    detail::pushFourCC(ftyp_pl, brand);
    detail::writeBox(ftyp, "ftyp", ftyp_pl);

    // 2. meta
    std::vector<uint8_t> meta_pl;
    std::vector<uint8_t> hdlr_pl(4, 0);
    detail::pushFourCC(hdlr_pl, "pict");
    hdlr_pl.resize(hdlr_pl.size() + 13, 0);
    detail::writeFullBox(meta_pl, "hdlr", 0, 0, hdlr_pl);

    std::vector<uint8_t> pitm_pl;
    detail::pushU16(pitm_pl, 1);
    detail::writeFullBox(meta_pl, "pitm", 0, 0, pitm_pl);

    const uint16_t item_cnt = has_alpha ? 2 : 1;
    std::vector<uint8_t> iinf_pl;
    detail::pushU16(iinf_pl, item_cnt);
    const auto infe1 = detail::buildInfe(1, 0, "Color");
    iinf_pl.insert(iinf_pl.end(), infe1.begin(), infe1.end());
    if (has_alpha) {
        const auto infe2 = detail::buildInfe(2, 1, "Alpha");
        iinf_pl.insert(iinf_pl.end(), infe2.begin(), infe2.end());
    }
    detail::writeFullBox(meta_pl, "iinf", 0, 0, iinf_pl);

    if (has_alpha) {
        std::vector<uint8_t> auxl_pl, iref_pl;
        detail::pushU16(auxl_pl, 2);
        detail::pushU16(auxl_pl, 1);
        detail::pushU16(auxl_pl, 1);
        detail::writeBox(iref_pl, "auxl", auxl_pl);
        detail::writeFullBox(meta_pl, "iref", 0, 0, iref_pl);
    }

    // iprp -> ipco + ipma
    std::vector<uint8_t> ipco_pl;
    const auto hvcc_c = detail::buildHvcc(color);
    ipco_pl.insert(ipco_pl.end(), hvcc_c.begin(), hvcc_c.end());

    std::vector<uint8_t> ispe_pl;
    detail::pushU32(ispe_pl, s.width);
    detail::pushU32(ispe_pl, s.height);
    detail::writeFullBox(ipco_pl, "ispe", 0, 0, ispe_pl);

    // colr (nclx dinamis)
    std::vector<uint8_t> colr_pl;
    detail::pushFourCC(colr_pl, "nclx");
    detail::pushU16(colr_pl, colr.primaries);
    detail::pushU16(colr_pl, colr.transfer);
    detail::pushU16(colr_pl, colr.matrix);
    colr_pl.push_back(colr.full_range ? 0x80 : 0x00);
    detail::writeBox(ipco_pl, "colr", colr_pl);

    const uint8_t bd_l = static_cast<uint8_t>(8 + s.bit_depth_luma_minus8);
    const uint8_t bd_c = static_cast<uint8_t>(8 + s.bit_depth_chroma_minus8);
    const std::array<uint8_t, 4> pixi_pl = {3, bd_l, bd_c, bd_c};
    detail::writeFullBox(ipco_pl, "pixi", 0, 0, pixi_pl);

    if (has_alpha) {
        const auto hvcc_a = detail::buildHvcc(alpha);
        ipco_pl.insert(ipco_pl.end(), hvcc_a.begin(), hvcc_a.end());
        constexpr std::string_view urn = "urn:mpeg:hevc:2015:auxid:1";
        std::vector<uint8_t> aux_pl(urn.begin(), urn.end());
        aux_pl.push_back(0);
        detail::writeFullBox(ipco_pl, "auxC", 0, 0, aux_pl);
    }

    std::vector<uint8_t> iprp_pl, ipma_pl;
    detail::writeBox(iprp_pl, "ipco", ipco_pl);
    detail::pushU32(ipma_pl, item_cnt);
    detail::pushU16(ipma_pl, 1);
    ipma_pl.insert(ipma_pl.end(), {4, 0x81, 2, 3, 4});
    if (has_alpha) {
        detail::pushU16(ipma_pl, 2);
        ipma_pl.insert(ipma_pl.end(), {3, 0x85, 2, 0x86});
    }
    detail::writeFullBox(iprp_pl, "ipma", 0, 0, ipma_pl);
    detail::writeBox(meta_pl, "iprp", iprp_pl);

    // iloc
    const uint32_t c_len = static_cast<uint32_t>(color.mdat.size());
    const uint32_t a_len = has_alpha ? static_cast<uint32_t>(alpha.mdat.size()) : 0;
    std::vector<uint8_t> iloc_pl = {0x44, 0x00};
    detail::pushU16(iloc_pl, item_cnt);
    detail::pushU16(iloc_pl, 1); detail::pushU16(iloc_pl, 0); detail::pushU16(iloc_pl, 1);
    const size_t c_off_pos = iloc_pl.size();
    detail::pushU32(iloc_pl, 0); detail::pushU32(iloc_pl, c_len);
    size_t a_off_pos = 0;
    if (has_alpha) {
        detail::pushU16(iloc_pl, 2); detail::pushU16(iloc_pl, 0); detail::pushU16(iloc_pl, 1);
        a_off_pos = iloc_pl.size();
        detail::pushU32(iloc_pl, 0); detail::pushU32(iloc_pl, a_len);
    }

    const size_t iloc_pl_start = meta_pl.size() + 12;
    detail::writeFullBox(meta_pl, "iloc", 0, 0, iloc_pl);

    std::vector<uint8_t> meta;
    detail::writeFullBox(meta, "meta", 0, 0, meta_pl);

    const uint32_t mdat_start = static_cast<uint32_t>(ftyp.size() + meta.size() + 8);
    detail::patchU32(meta, 12 + iloc_pl_start + c_off_pos, mdat_start);
    if (has_alpha) detail::patchU32(meta, 12 + iloc_pl_start + a_off_pos, mdat_start + c_len);

    // 3. mdat
    const uint32_t mdat_total = 8 + c_len + a_len;
    res.bytes.reserve(ftyp.size() + meta.size() + mdat_total);
    res.bytes.insert(res.bytes.end(), ftyp.begin(), ftyp.end());
    res.bytes.insert(res.bytes.end(), meta.begin(), meta.end());
    detail::pushU32(res.bytes, mdat_total);
    detail::pushFourCC(res.bytes, "mdat");
    res.bytes.insert(res.bytes.end(), color.mdat.begin(), color.mdat.end());
    if (has_alpha) res.bytes.insert(res.bytes.end(), alpha.mdat.begin(), alpha.mdat.end());
    return res;
}

inline std::string muxHeicFiles(
    const std::string& color_path,
    const std::string& alpha_path,
    const std::string& output_path,
    ColrNclx colr = {}
) {
    auto readFile = [](const std::string& path, std::vector<uint8_t>& buf) -> bool {
        std::ifstream f(path, std::ios::binary | std::ios::ate);
        if (!f) return false;
        const auto sz = f.tellg();
        if (sz < 0) return false;
        buf.resize(static_cast<size_t>(sz));
        f.seekg(0);
        return !buf.size() || static_cast<bool>(f.read(reinterpret_cast<char*>(buf.data()), sz));
    };

    std::vector<uint8_t> c_buf, a_buf;
    if (!readFile(color_path, c_buf)) return "Gagal membaca temp HEVC warna.";
    const bool has_alpha = !alpha_path.empty();
    if (has_alpha && !readFile(alpha_path, a_buf)) return "Gagal membaca temp HEVC alpha.";

    const auto res = muxHeic(c_buf, has_alpha ? std::optional<std::span<const uint8_t>>(a_buf) : std::nullopt, colr);
    std::remove(color_path.c_str());
    if (has_alpha) std::remove(alpha_path.c_str());
    if (!res.ok()) return res.error;

    std::ofstream out(output_path, std::ios::binary);
    if (!out) return "Gagal membuka output HEIC untuk ditulis.";
    out.write(reinterpret_cast<const char*>(res.bytes.data()), static_cast<std::streamsize>(res.bytes.size()));
    return out ? "" : "Gagal menulis file HEIC.";
}

} // namespace aeroshi::photo::heic
