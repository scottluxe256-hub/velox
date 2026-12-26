#pragma once

#include "Params.hpp"

#include <algorithm>
#include <array>
#include <cctype>
#include <cstdint>
#include <optional>
#include <string>
#include <string_view>
#include <utility>
#include <vector>

namespace aeroshi::photo::runner {

inline constexpr std::string_view HEIC_COLOR_TMP = "aeroshi_heic_color.h265";
inline constexpr std::string_view HEIC_ALPHA_TMP = "aeroshi_heic_alpha.h265";

struct BuildRequest {
    PhotoParams params;
    std::string input;
    std::string output;
    std::string temp_dir; // wajib untuk HEIC
};

struct BuildResult {
    std::vector<std::string> args;
    std::string_view output_ext = "avif";
    bool has_explicit_map = false;
    bool has_explicit_output = false;
    std::string error;

    bool ok() const { return error.empty(); }
};

// === HELPER STRING & PARAMS ===

struct KvList {
    std::vector<std::pair<std::string, std::string>> items;

    void erase(std::string_view key) {
        items.erase(std::remove_if(items.begin(), items.end(), [&](const auto& kv) {
            return presets::eqIgnoreCase(kv.first, key);
        }), items.end());
    }

    void set(std::string_view key, std::string val) {
        if (presets::eqIgnoreCase(key, "no-sao")) erase("sao");
        else if (presets::eqIgnoreCase(key, "sao")) erase("no-sao");
        else if (presets::eqIgnoreCase(key, "no-strong-intra-smoothing"))
            erase("strong-intra-smoothing");
        else if (presets::eqIgnoreCase(key, "strong-intra-smoothing"))
            erase("no-strong-intra-smoothing");

        for (auto& kv : items) {
            if (presets::eqIgnoreCase(kv.first, key)) {
                kv.second = std::move(val);
                return;
            }
        }
        items.emplace_back(std::string(key), std::move(val));
    }

    void applyCustom(std::string_view raw, const std::string_view* allow = nullptr, size_t n = 0) {
        std::string clean;
        clean.reserve(raw.size());
        for (char c : raw) {
            if (c != '\\' && c != '\n' && c != '\r' && c != '\t') clean.push_back(c);
        }
        size_t pos = 0;
        while (pos <= clean.size()) {
            const size_t sep = clean.find(':', pos);
            const size_t end = (sep == std::string::npos) ? clean.size() : sep;
            std::string_view tok = presets::trimAscii(std::string_view(clean).substr(pos, end - pos));
            while (!tok.empty() && tok.front() == '-') tok.remove_prefix(1);
            if (const size_t eq = tok.find('='); eq != std::string_view::npos) {
                const std::string_view k = presets::trimAscii(tok.substr(0, eq));
                const std::string_view v = presets::trimAscii(tok.substr(eq + 1));
                bool ok = !k.empty() && !v.empty();
                if (ok && allow) {
                    ok = false;
                    for (size_t i = 0; i < n; ++i) {
                        if (presets::eqIgnoreCase(k, allow[i])) { ok = true; break; }
                    }
                }
                if (ok) set(k, std::string(v));
            }
            if (sep == std::string::npos) break;
            pos = sep + 1;
        }
    }

    std::string joinColon() const {
        std::string out;
        for (size_t i = 0; i < items.size(); ++i) {
            if (i > 0) out += ':';
            out += items[i].first + '=' + items[i].second;
        }
        return out;
    }
};

inline std::string normalizeBgColor(std::string_view raw) {
    const auto s = presets::trimAscii(raw);
    if (s.empty()) return "0xFFFFFF";
    if (presets::eqIgnoreCase(s, "white")) return "0xFFFFFF";
    if (presets::eqIgnoreCase(s, "black")) return "0x000000";
    if (presets::eqIgnoreCase(s, "gray") || presets::eqIgnoreCase(s, "grey")) return "0x808080";
    if (presets::eqIgnoreCase(s, "red"))   return "0xFF0000";
    if (presets::eqIgnoreCase(s, "green")) return "0x00FF00";
    if (presets::eqIgnoreCase(s, "blue"))  return "0x0000FF";

    std::string_view h = s;
    if (!h.empty() && h.front() == '#') h.remove_prefix(1);
    else if (h.size() >= 2 && h[0] == '0' && (h[1] == 'x' || h[1] == 'X')) h.remove_prefix(2);

    auto isHex = [](std::string_view v) {
        for (unsigned char c : v) {
            if (!std::isxdigit(c)) return false;
        }
        return true;
    };
    if (h.size() == 6 && isHex(h)) {
        std::string out = "0x";
        for (unsigned char c : h) out.push_back(static_cast<char>(std::toupper(c)));
        return out;
    }
    if (h.size() == 3 && isHex(h)) {
        std::string out = "0x";
        for (unsigned char c : h) {
            const char u = static_cast<char>(std::toupper(c));
            out.push_back(u);
            out.push_back(u);
        }
        return out;
    }
    return "0xFFFFFF";
}

inline std::optional<std::string> buildScale(const PhotoParams& p, bool even_dims) {
    if (!p.short_side || *p.short_side == 0) return std::nullopt;
    const uint32_t s = std::max(2u, *p.short_side);
    const std::string_view algo = toString(p.scale_algo);
    if (even_dims) {
        const std::string se = std::to_string(s & ~1u);
        return "scale='if(lte(iw,ih),trunc(min(iw," + se + ")/2)*2,-2)':'if(lte(iw,ih),-2,trunc(min(ih," + se + ")/2)*2)':flags=" + std::string(algo);
    }
    const std::string ss = std::to_string(s);
    return "scale='if(lte(iw,ih),min(iw," + ss + "),-1)':'if(lte(iw,ih),-1,min(ih," + ss + "))':flags=" + std::string(algo);
}

inline std::string buildFlatten(const std::optional<std::string>& sc, const std::string& bg) {
    return "[0:v]format=rgba" + (sc ? "," + *sc : "") +
           ",split=2[fg][bgsrc];[bgsrc]format=rgb24,drawbox=x=0:y=0:w=iw:h=ih:color=" +
           bg + ":t=fill[bg];[bg][fg]overlay=0:0:format=auto";
}

inline std::string resolveYuvPixFmt(std::string_view base, Chroma ch, std::optional<uint8_t> bd) {
    const uint8_t depth = bd.value_or(base.find("10le") != std::string_view::npos ? 10 : 8);
    std::string_view c = "420";
    if (ch == Chroma::Yuv422) c = "422";
    else if (ch == Chroma::Yuv444) c = "444";
    else if (ch == Chroma::Auto) {
        if (base.find("444") != std::string_view::npos) c = "444";
        else if (base.find("422") != std::string_view::npos) c = "422";
    }
    return "yuv" + std::string(c) + (depth == 10 ? "p10le" : "p");
}

inline void pushMeta(std::vector<std::string>& a, MetadataMode m) {
    if (m == MetadataMode::StripAll) {
        a.emplace_back("-map_metadata");
        a.emplace_back("-1");
    } else if (m == MetadataMode::KeepIccOrient) {
        // Buang metadata EXIF/GPS umum, biarkan color profile/ICC tetap ikut
        a.emplace_back("-map_metadata");
        a.emplace_back("-1");
        a.emplace_back("-map_metadata:s:v");
        a.emplace_back("0:s:v");
    }
}

inline void pushKV(std::vector<std::string>& a, std::string_view k, std::string v) {
    a.emplace_back(k);
    a.push_back(std::move(v));
}

// === BUILDER 5 CODEC ===

inline void buildAvif(const PhotoParams& p, BuildResult& res) {
    const auto* pr = presets::find(p.preset);
    const std::string_view base_fmt = pr ? pr->avif.pix_fmt : "yuv420p10le";
    const std::string pix_fmt = resolveYuvPixFmt(base_fmt, p.chroma, p.bit_depth);
    const bool lossless = isLosslessEffective(p);
    const uint8_t crf = lossless ? 0 : (p.quality ? qualityToAvifCrf(*p.quality) : (pr ? pr->avif.crf : 28));
    const uint8_t cpu = p.effort.value_or(pr ? pr->avif.cpu_used : 4);

    KvList aom;
    if (!lossless) {
        aom.set("enable-qm", p.avif_enable_qm ? "1" : "0");
        if (p.avif_enable_qm) {
            aom.set("qm-min", std::to_string(p.avif_qm_min));
            aom.set("qm-max", std::to_string(p.avif_qm_max));
        }
        aom.set("sharpness", std::to_string(p.avif_sharpness));
        aom.set("aq-mode", std::to_string(p.avif_aq_mode));
        aom.set("deltaq-mode", std::to_string(p.avif_deltaq_mode));
        aom.set("enable-chroma-deltaq", p.avif_enable_chroma_deltaq ? "1" : "0");
        aom.set("enable-cdef", p.avif_enable_cdef ? "1" : "0");
        aom.set("enable-restoration", p.avif_enable_restoration ? "1" : "0");
        if (p.avif_enable_palette) aom.set("enable-palette", "1");
        if (p.avif_enable_intrabc) aom.set("enable-intrabc", "1");
        aom.set("tune", std::string(presets::toString(p.avif_tune)));
        if (p.avif_tune_content != presets::AvifTuneContent::Default)
            aom.set("tune-content", std::string(presets::toString(p.avif_tune_content)));
        if (p.avif_denoise_noise_level > 0)
            aom.set("denoise-noise-level", std::to_string(p.avif_denoise_noise_level));
    }
    if (!p.custom_params.empty()) aom.applyCustom(p.custom_params);
    if (lossless) {
        aom.erase("qm-min"); aom.erase("qm-max");
        aom.set("lossless", "1"); aom.set("enable-qm", "0"); aom.set("aq-mode", "0");
        aom.set("enable-cdef", "0"); aom.set("enable-restoration", "0");
    }

    const bool even = pix_fmt.starts_with("yuv420") || pix_fmt.starts_with("yuv422");
    const auto sc = buildScale(p, even);
    const bool keep_a = p.keep_alpha && p.input_has_alpha;
    const bool flat_a = !p.keep_alpha && p.input_has_alpha;
    auto& a = res.args;

    if (keep_a) {
        const std::string fc = "[0:v]format=rgba" + (sc ? "," + *sc : "") +
            ",split=2[color][alpha];[alpha]alphaextract,format=gray[a]";
        pushKV(a, "-filter_complex", fc);
        pushKV(a, "-map", "[color]");
        pushKV(a, "-map", "[a]");
        res.has_explicit_map = true;

        pushKV(a, "-c:v:0", "libaom-av1"); pushKV(a, "-b:v:0", "0");
        pushKV(a, "-crf:v:0", std::to_string(crf)); pushKV(a, "-cpu-used:v:0", std::to_string(cpu));
        pushKV(a, "-still-picture:v:0", "1"); pushKV(a, "-row-mt:v:0", "1"); pushKV(a, "-threads:v:0", "0");
        pushKV(a, "-pix_fmt:v:0", pix_fmt); pushKV(a, "-color_range:v:0", "pc");
        pushKV(a, "-aom-params:v:0", aom.joinColon()); pushKV(a, "-frames:v:0", "1");

        const uint8_t a_crf = lossless ? 0 : std::min<uint8_t>(crf > 6 ? crf - 6 : 0, 24);
        const std::string a_params = lossless
            ? "lossless=1:enable-qm=0:aq-mode=0:enable-cdef=0:enable-restoration=0"
            : "enable-qm=1:qm-min=0:sharpness=0:aq-mode=0:enable-cdef=0:enable-restoration=0";
        pushKV(a, "-c:v:1", "libaom-av1"); pushKV(a, "-b:v:1", "0");
        pushKV(a, "-crf:v:1", std::to_string(a_crf)); pushKV(a, "-cpu-used:v:1", std::to_string(cpu));
        pushKV(a, "-still-picture:v:1", "1"); pushKV(a, "-row-mt:v:1", "1"); pushKV(a, "-threads:v:1", "0");
        pushKV(a, "-pix_fmt:v:1", "gray"); pushKV(a, "-color_range:v:1", "pc");
        pushKV(a, "-aom-params:v:1", a_params); pushKV(a, "-frames:v:1", "1");
    } else {
        if (flat_a) {
            pushKV(a, "-filter_complex", buildFlatten(sc, normalizeBgColor(p.bg_color)) + "[out]");
            pushKV(a, "-map", "[out]");
            res.has_explicit_map = true;
        } else if (sc) pushKV(a, "-vf", *sc);

        pushKV(a, "-c:v", "libaom-av1"); pushKV(a, "-b:v", "0");
        pushKV(a, "-crf", std::to_string(crf)); pushKV(a, "-cpu-used", std::to_string(cpu));
        pushKV(a, "-still-picture", "1"); pushKV(a, "-row-mt", "1"); pushKV(a, "-threads", "0");
        pushKV(a, "-pix_fmt", pix_fmt); pushKV(a, "-color_range", "pc");
        pushKV(a, "-aom-params", aom.joinColon()); pushKV(a, "-frames:v", "1");
    }
    pushMeta(a, p.metadata_mode);
}

inline void buildWebp(const PhotoParams& p, BuildResult& res) {
    static constexpr std::array<std::string_view, 7> ALLOW = {
        "lossless", "quality", "compression_level", "preset", "qscale", "cr_threshold", "cr_size"
    };
    const bool lossless = isLosslessEffective(p);
    KvList list;
    list.set("lossless", lossless ? "1" : "0");
    list.set("quality", std::to_string(p.quality.value_or(p.webp_quality)));
    list.set("compression_level", std::to_string(p.effort.value_or(p.webp_compression_level)));
    if (p.webp_preset != presets::WebpPreset::Default) {
        list.set("preset", std::string(presets::toString(p.webp_preset)));
    }
    if (!p.custom_params.empty()) list.applyCustom(p.custom_params, ALLOW.data(), ALLOW.size());
    if (lossless) list.set("lossless", "1");

    const bool keep_a = p.keep_alpha && p.input_has_alpha;
    const bool flat_a = !p.keep_alpha && p.input_has_alpha;
    const std::string pix_fmt = lossless ? "bgra" : (keep_a ? "yuva420p" : "yuv420p");
    const auto sc = buildScale(p, !lossless);
    auto& a = res.args;

    if (flat_a) {
        pushKV(a, "-filter_complex", buildFlatten(sc, normalizeBgColor(p.bg_color)) + "[out]");
        pushKV(a, "-map", "[out]");
        res.has_explicit_map = true;
    } else if (sc) pushKV(a, "-vf", *sc);

    pushKV(a, "-c:v", "libwebp");
    for (const auto& [k, v] : list.items) pushKV(a, "-" + k, v);
    pushKV(a, "-pix_fmt", pix_fmt);
    pushKV(a, "-frames:v", "1");
    pushMeta(a, p.metadata_mode);
}

inline void buildJpg(const PhotoParams& p, BuildResult& res) {
    static constexpr std::array<std::string_view, 7> ALLOW = {
        "q:v", "qscale", "huffman", "qmin", "qmax", "mbd", "pred"
    };
    const auto* pr = presets::find(p.preset);
    std::string_view pix_fmt = pr ? pr->jpg.pix_fmt : "yuvj420p";
    if (p.chroma == Chroma::Yuv420) pix_fmt = "yuvj420p";
    else if (p.chroma == Chroma::Yuv422) pix_fmt = "yuvj422p";
    else if (p.chroma == Chroma::Yuv444) pix_fmt = "yuvj444p";

    KvList list;
    list.set("q:v", std::to_string(p.quality ? qualityToJpgQscale(*p.quality) : p.jpg_qscale));
    list.set("huffman", p.jpg_huffman_optimal ? "optimal" : "default");
    if (p.jpg_qmin) list.set("qmin", std::to_string(*p.jpg_qmin));
    if (p.jpg_qmax) list.set("qmax", std::to_string(*p.jpg_qmax));
    if (p.jpg_mbd != JpgMbd::Simple) list.set("mbd", std::string(toString(p.jpg_mbd)));
    if (!p.custom_params.empty()) list.applyCustom(p.custom_params, ALLOW.data(), ALLOW.size());

    const bool even = pix_fmt == "yuvj420p" || pix_fmt == "yuvj422p";
    const auto sc = buildScale(p, even);
    auto& a = res.args;

    if (p.input_has_alpha) {
        pushKV(a, "-filter_complex", buildFlatten(sc, normalizeBgColor(p.bg_color)) + "[out]");
        pushKV(a, "-map", "[out]");
        res.has_explicit_map = true;
    } else if (sc) pushKV(a, "-vf", *sc);

    pushKV(a, "-c:v", "mjpeg");
    for (const auto& [k, v] : list.items) pushKV(a, "-" + k, v);
    pushKV(a, "-pix_fmt", std::string(pix_fmt));
    pushKV(a, "-color_range", "pc");
    pushKV(a, "-frames:v", "1");
    pushMeta(a, p.metadata_mode);
}

inline void buildPng(const PhotoParams& p, BuildResult& res) {
    static constexpr std::array<std::string_view, 3> ALLOW = {
        "compression_level", "pred", "dpi"
    };
    const uint8_t lvl = p.effort ? *p.effort : (p.quality ? qualityToPngLevel(*p.quality) : p.png_compression_level);
    KvList list;
    list.set("compression_level", std::to_string(lvl));
    list.set("pred", std::string(presets::toString(p.png_pred)));
    if (p.png_dpi > 0) list.set("dpi", std::to_string(p.png_dpi));
    if (!p.custom_params.empty()) list.applyCustom(p.custom_params, ALLOW.data(), ALLOW.size());

    const bool flat_a = !p.keep_alpha && p.input_has_alpha;
    const bool use_pal = p.png_use_palette && !p.manual_lossless;
    const auto sc = buildScale(p, false);
    auto& a = res.args;

    std::string pal;
    if (use_pal) {
        pal = "split[s0][s1];[s0]palettegen=max_colors=" + std::to_string(p.png_palette_max_colors) +
              ":reserve_transparent=" + ((flat_a || !p.png_reserve_transparent) ? "0" : "1") +
              ":stats_mode=full[p];[s1][p]paletteuse=dither=" + std::string(toString(p.png_palette_dither));
    }

    if (flat_a || use_pal) {
        std::string fc = flat_a ? buildFlatten(sc, normalizeBgColor(p.bg_color))
                                : ("[0:v]" + (sc ? *sc : "null"));
        if (use_pal) fc += "," + pal;
        pushKV(a, "-filter_complex", fc + "[out]");
        pushKV(a, "-map", "[out]");
        res.has_explicit_map = true;
    } else if (sc) pushKV(a, "-vf", *sc);

    pushKV(a, "-c:v", "png");
    for (const auto& [k, v] : list.items) pushKV(a, "-" + k, v);
    if (!use_pal) {
        if (const auto pf = toString(p.png_pix_fmt)) pushKV(a, "-pix_fmt", std::string(*pf));
        else if (flat_a) pushKV(a, "-pix_fmt", "rgb24");
    }
    pushKV(a, "-frames:v", "1");
    pushMeta(a, p.metadata_mode);
}

inline void buildHeic(const PhotoParams& p, const std::string& temp_dir, BuildResult& res) {
    if (temp_dir.empty()) {
        res.error = "temp_dir kosong untuk encoding HEIC.";
        return;
    }
    const auto* pr = presets::find(p.preset);
    const std::string_view base_fmt = pr ? pr->heic.pix_fmt : "yuv420p10le";
    const std::string pix_fmt = resolveYuvPixFmt(base_fmt, p.chroma, p.bit_depth);
    const bool lossless = isLosslessEffective(p);
    const uint8_t crf = lossless ? 0 : (p.quality ? qualityToHeicCrf(*p.quality) : (pr ? pr->heic.crf : 24));
    const std::string_view preset = effortToHeicPreset(p.effort.value_or(pr ? pr->heic.effort : 3));

    KvList x;
    x.set("aq-mode", std::to_string(p.heic_aq_mode));
    x.set("aq-strength", fmtDouble(p.heic_aq_strength));
    x.set("psy-rd", fmtDouble(p.heic_psy_rd));
    x.set("psy-rdoq", fmtDouble(p.heic_psy_rdoq));
    x.set("rdoq-level", std::to_string(p.heic_rdoq_level));
    x.set("deblock", std::to_string(p.heic_deblock_alpha) + "," + std::to_string(p.heic_deblock_beta));
    x.set(p.heic_sao ? "sao" : "no-sao", "1");
    x.set(p.heic_strong_intra_smoothing ? "strong-intra-smoothing" : "no-strong-intra-smoothing", "1");
    x.set("rect", p.heic_rect ? "1" : "0");
    x.set("amp", p.heic_amp ? "1" : "0");
    if (p.heic_fast_intra) x.set("fast-intra", "1");
    if (p.heic_tskip) x.set("tskip", "1");
    if (p.heic_tskip_fast) x.set("tskip-fast", "1");
    if (p.heic_tu_intra_depth > 1) x.set("tu-intra-depth", std::to_string(p.heic_tu_intra_depth));
    if (!p.custom_params.empty()) x.applyCustom(p.custom_params);

    if (lossless) {
        x.set("lossless", "1"); x.set("no-sao", "1"); x.set("aq-mode", "0");
        x.set("psy-rd", "0"); x.set("psy-rdoq", "0");
    }
    // Parameter wajib still-image HEIC
    x.set("keyint", "1"); x.set("min-keyint", "1"); x.set("scenecut", "0");
    x.set("bframes", "0"); x.set("open-gop", "0"); x.set("repeat-headers", "0");
    x.set("aud", "0"); x.set("info", "0"); x.set("log-level", "error");
    x.set("colorprim", "bt709"); x.set("transfer", "bt709");
    x.set("colormatrix", "bt709"); x.set("range", "full");

    const std::string sep = (temp_dir.back() == '/') ? "" : "/";
    const std::string color_tmp = temp_dir + sep + std::string(HEIC_COLOR_TMP);
    const std::string alpha_tmp = temp_dir + sep + std::string(HEIC_ALPHA_TMP);
    const bool keep_a = p.keep_alpha && p.input_has_alpha;
    const bool flat_a = !p.keep_alpha && p.input_has_alpha;
    const bool even = pix_fmt.starts_with("yuv420") || pix_fmt.starts_with("yuv422") || keep_a;
    const auto sc = buildScale(p, even);
    const std::string algo(toString(p.scale_algo));
    auto& a = res.args;

    if (keep_a) {
        const std::string fc = "[0:v]format=rgba" + (sc ? "," + *sc : "") +
            ",split=2[color_raw][alpha_raw];"
            "[color_raw]scale=out_color_matrix=bt709:out_range=pc:flags=" + algo + ",format=" + pix_fmt + "[color];"
            "[alpha_raw]alphaextract,format=gray,scale=in_range=pc:out_range=pc:flags=" + algo + ",format=yuv420p[a]";
        const uint8_t a_crf = lossless ? 0 : std::min<uint8_t>(crf > 6 ? crf - 6 : 0, 24);
        const std::string a_params = std::string(lossless
            ? "lossless=1:no-sao=1:aq-mode=0:psy-rd=0:psy-rdoq=0"
            : "no-sao=1:aq-mode=0:psy-rd=0:psy-rdoq=0:deblock=0,0") +
            ":keyint=1:min-keyint=1:scenecut=0:bframes=0:open-gop=0:repeat-headers=0:aud=0:info=0:log-level=error:range=full";

        pushKV(a, "-filter_complex", fc);
        pushKV(a, "-map", "[color]"); pushKV(a, "-c:v", "libx265"); pushKV(a, "-preset", std::string(preset));
        pushKV(a, "-crf", std::to_string(crf)); pushKV(a, "-pix_fmt", pix_fmt); pushKV(a, "-color_range", "pc");
        pushKV(a, "-x265-params", x.joinColon()); pushKV(a, "-frames:v", "1");
        a.insert(a.end(), {"-an", "-sn", "-dn", "-f", "hevc", color_tmp});

        pushKV(a, "-map", "[a]"); pushKV(a, "-c:v", "libx265"); pushKV(a, "-preset", std::string(preset));
        pushKV(a, "-crf", std::to_string(a_crf)); pushKV(a, "-pix_fmt", "yuv420p"); pushKV(a, "-color_range", "pc");
        pushKV(a, "-x265-params", a_params); pushKV(a, "-frames:v", "1");
        a.insert(a.end(), {"-an", "-sn", "-dn", "-f", "hevc", alpha_tmp});
        res.has_explicit_map = true;
    } else {
        if (flat_a) {
            pushKV(a, "-filter_complex", buildFlatten(sc, normalizeBgColor(p.bg_color)) +
                ",scale=out_color_matrix=bt709:out_range=pc:flags=" + algo + ",format=" + pix_fmt + "[out]");
            pushKV(a, "-map", "[out]");
            res.has_explicit_map = true;
        } else {
            const std::string col = ":out_color_matrix=bt709:out_range=pc:flags=" + algo;
            std::string vf = sc ? *sc : ("scale=out_color_matrix=bt709:out_range=pc:flags=" + algo);
            if (sc) {
                const std::string needle = ":flags=" + algo;
                if (const size_t pos = vf.find(needle); pos != std::string::npos) vf.replace(pos, needle.size(), col);
            }
            pushKV(a, "-vf", vf + ",format=" + pix_fmt);
        }
        pushKV(a, "-c:v", "libx265"); pushKV(a, "-preset", std::string(preset));
        pushKV(a, "-crf", std::to_string(crf)); pushKV(a, "-pix_fmt", pix_fmt); pushKV(a, "-color_range", "pc");
        pushKV(a, "-x265-params", x.joinColon()); pushKV(a, "-frames:v", "1");
        a.insert(a.end(), {"-an", "-sn", "-dn", "-f", "hevc", color_tmp});
    }
    res.has_explicit_output = true;
}

inline BuildResult buildArgs(const BuildRequest& req) {
    BuildResult res;
    PhotoParams p = req.params;
    normalize(p);
    res.output_ext = defaultExt(p.codec);

    if (!req.input.empty()) pushKV(res.args, "-i", req.input);

    switch (p.codec) {
        case ImageCodec::Avif: buildAvif(p, res); break;
        case ImageCodec::Webp: buildWebp(p, res); break;
        case ImageCodec::Jpg:  buildJpg(p, res);  break;
        case ImageCodec::Png:  buildPng(p, res);  break;
        case ImageCodec::Heic: buildHeic(p, req.temp_dir, res); break;
    }

    if (res.ok() && !res.has_explicit_output && !req.output.empty()) {
        res.args.push_back(req.output);
    }
    return res;
}

} // namespace aeroshi::photo::runner
