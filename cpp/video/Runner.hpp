#pragma once

#include "Filters.hpp"

#include <algorithm>
#include <array>
#include <cstdint>
#include <optional>
#include <string>
#include <string_view>
#include <utility>
#include <vector>

namespace aeroshi::runner {

struct BuildRequest {
    VideoParams params;
    filters::FilterOptions filter;
    std::string input;
    std::string output;

    std::optional<std::string> speed_preset; // x264/x265/svt-av1: "-preset"
    std::optional<double> crf;
    std::optional<int> bitrate_kbps;
    std::optional<int> maxrate_kbps;
    std::optional<int> bufsize_kbps;
    std::optional<uint8_t> pass_num;         // 1 atau 2
    std::optional<std::string> pass_log;
    std::optional<uint32_t> width_hint;      // bantu hitung tile-columns VP9
};

struct BuildResult {
    std::vector<std::string> args;
    filters::FilterPlan filter_plan;
    std::string error;

    bool ok() const { return error.empty(); }
};

inline std::string toLowerStr(std::string_view s) {
    std::string out;
    out.reserve(s.size());
    for (char c : s) {
        out.push_back(static_cast<char>(
            presets::toLowerAscii(static_cast<unsigned char>(c))
        ));
    }
    return out;
}

inline constexpr std::array<std::string_view, 31> ALLOWED_VP9_KEYS = {
    "lag-in-frames", "auto-alt-ref", "arnr-maxframes", "arnr-strength",
    "arnr-type", "aq-mode", "enable-tpl", "sharpness", "tune-content", "tune",
    "static-thresh", "drop-threshold", "error-resilient", "lossless",
    "undershoot-pct", "overshoot-pct", "minsection-pct", "maxsection-pct",
    "max-intra-rate", "max-inter-rate", "gf-cbr-boost", "noise-sensitivity",
    "corpus-complexity", "qmin", "qmax",
    // Default backend bagian [6] yang boleh dioverride lewat custom_params
    "row-mt", "threads", "tile-columns", "tile-rows", "frame-parallel", "deadline",
};

inline bool isVp9Key(std::string_view key) {
    for (std::string_view allowed : ALLOWED_VP9_KEYS) {
        if (presets::eqIgnoreCase(key, allowed)) return true;
    }
    return false;
}

// Helper key=val agar custom_params & override selalu rapi tanpa duplikat
struct ParamList {
    std::vector<std::pair<std::string, std::string>> items;

    void eraseKey(std::string_view key) {
        items.erase(
            std::remove_if(items.begin(), items.end(), [&](const auto& kv) {
                return presets::eqIgnoreCase(kv.first, key);
            }),
            items.end()
        );
    }

    void set(std::string_view key, std::string value) {
        if (presets::eqIgnoreCase(key, "no-sao")) eraseKey("sao");
        else if (presets::eqIgnoreCase(key, "sao")) eraseKey("no-sao");
        else if (presets::eqIgnoreCase(key, "no-strong-intra-smoothing"))
            eraseKey("strong-intra-smoothing");
        else if (presets::eqIgnoreCase(key, "strong-intra-smoothing"))
            eraseKey("no-strong-intra-smoothing");

        for (auto& kv : items) {
            if (presets::eqIgnoreCase(kv.first, key)) {
                kv.second = std::move(value);
                return;
            }
        }
        items.emplace_back(std::string(key), std::move(value));
    }

    void pushIfMissing(std::string_view key, std::string value) {
        for (const auto& kv : items) {
            if (presets::eqIgnoreCase(kv.first, key)) return;
        }
        items.emplace_back(std::string(key), std::move(value));
    }

    void applyCustom(std::string_view raw, bool vp9_filter = false) {
        std::string clean;
        clean.reserve(raw.size());
        for (char c : raw) {
            if (c != '\\' && c != '\n' && c != '\r' && c != '\t') clean.push_back(c);
        }

        size_t pos = 0;
        while (pos <= clean.size()) {
            const size_t sep = clean.find(':', pos);
            const size_t end = (sep == std::string::npos) ? clean.size() : sep;
            std::string_view tok = presets::trimAscii(
                std::string_view(clean).substr(pos, end - pos)
            );
            while (!tok.empty() && tok.front() == '-') tok.remove_prefix(1);

            if (!tok.empty()) {
                const size_t eq = tok.find('=');
                if (eq != std::string_view::npos) {
                    const std::string_view k = presets::trimAscii(tok.substr(0, eq));
                    const std::string_view v = presets::trimAscii(tok.substr(eq + 1));
                    if (!k.empty() && !v.empty() && (!vp9_filter || isVp9Key(k))) {
                        set(vp9_filter ? toLowerStr(k) : std::string(k), std::string(v));
                    }
                } else if (!vp9_filter && tok.find(' ') == std::string_view::npos) {
                    set(tok, {});
                }
            }
            if (sep == std::string::npos) break;
            pos = sep + 1;
        }
    }

    std::string joinColon() const {
        std::string out;
        for (size_t i = 0; i < items.size(); ++i) {
            if (i > 0) out += ':';
            out += items[i].first;
            if (!items[i].second.empty()) {
                out += '=';
                out += items[i].second;
            }
        }
        return out;
    }
};

inline bool isProfileAllowed(Codec c, Profile prof) {
    switch (c) {
        case Codec::X264:
            return prof == Profile::Baseline || prof == Profile::Main ||
                   prof == Profile::High || prof == Profile::High10;
        case Codec::H264MediaCodec:
            return prof == Profile::Baseline || prof == Profile::Main ||
                   prof == Profile::High;
        case Codec::X265:
        case Codec::HevcMediaCodec:
            return prof == Profile::Main || prof == Profile::Main10;
        case Codec::Vp9:
            return prof == Profile::Vp9_0 || prof == Profile::Vp9_2;
        case Codec::SvtAv1:
            return false;
    }
    return false;
}

inline int autoTileColumns(std::optional<uint32_t> width) {
    if (!width || *width == 0) return 1;
    if (*width >= 2560) return 3;
    if (*width >= 1280) return 2;
    if (*width >= 640)  return 1;
    return 0;
}

inline ParamList buildX264(const VideoParams& p, bool is_cbr) {
    ParamList list;
    list.set("ref", std::to_string(p.ref_frames));
    list.set("bframes", std::to_string(p.bframes));
    list.set("aq-mode", std::to_string(p.aq_mode));
    list.set("aq-strength", fmtDouble(p.aq_strength));
    if (p.deblock) {
        list.set("deblock", std::to_string(p.deblock->alpha) + "," +
                            std::to_string(p.deblock->beta));
    }
    if (p.psy_rd) {
        list.set("psy-rd", fmtDouble(*p.psy_rd) + "," +
                           fmtDouble(p.psy_trellis.value_or(0.0)));
    }
    list.set("rc-lookahead", std::to_string(p.rc_lookahead));
    list.set("me", std::string(presets::toString(p.me)));
    list.set("merange", std::to_string(p.merange));
    list.set("subme", std::to_string(p.subme));
    list.set("open-gop", p.open_gop ? "1" : "0");
    list.set("qcomp", fmtDouble(p.qcomp));
    list.set("mbtree", p.mb_cu_tree ? "1" : "0");
    list.set("scenecut", "40"); // default backend

    if (const auto t = colorTags(p.color_space)) {
        list.pushIfMissing("colorprim", std::string(t->prim));
        list.pushIfMissing("transfer", std::string(t->trc));
        list.pushIfMissing("colormatrix", std::string(t->matrix));
    }
    if (const auto r = rangeX264(p.color_range)) {
        list.pushIfMissing("fullrange", std::string(*r));
    }
    if (!p.custom_params.empty()) list.applyCustom(p.custom_params);
    if (is_cbr) {
        list.set("nal-hrd", "cbr");
        list.set("force-cfr", "1");
    }
    return list;
}

inline ParamList buildX265(
    const VideoParams& p,
    bool is_cbr,
    std::optional<uint8_t> pass_num,
    const std::optional<std::string>& pass_log
) {
    ParamList list;
    list.set("ref", std::to_string(p.ref_frames));
    list.set("bframes", std::to_string(p.bframes));
    list.set("aq-mode", std::to_string(p.aq_mode));
    list.set("aq-strength", fmtDouble(p.aq_strength));
    if (p.deblock) {
        list.set("deblock", std::to_string(p.deblock->alpha) + "," +
                            std::to_string(p.deblock->beta));
    }
    if (p.psy_rd) list.set("psy-rd", fmtDouble(*p.psy_rd));
    if (p.rdoq) {
        list.set("rdoq-level", std::to_string(p.rdoq->level));
        list.set("psy-rdoq", fmtDouble(p.rdoq->psy_rdoq));
    }
    list.set("rc-lookahead", std::to_string(p.rc_lookahead));
    list.set("me", std::string(presets::toString(p.me)));
    list.set("merange", std::to_string(p.merange));
    list.set("subme", std::to_string(p.subme));
    list.set("sao", p.sao ? "1" : "0");
    list.set("strong-intra-smoothing", p.strong_intra_smoothing ? "1" : "0");
    list.set("open-gop", p.open_gop ? "1" : "0");
    list.set("qcomp", fmtDouble(p.qcomp));
    list.set("cutree", p.mb_cu_tree ? "1" : "0");

    // Default multithread backend
    list.set("wpp", "1");
    list.set("pools", "+");
    list.set("frame-threads", "0");

    if (const auto t = colorTags(p.color_space)) {
        list.pushIfMissing("colorprim", std::string(t->prim));
        list.pushIfMissing("transfer", std::string(t->trc));
        list.pushIfMissing("colormatrix", std::string(t->matrix));
    }
    if (const auto r = rangeX265(p.color_range)) {
        list.pushIfMissing("range", std::string(*r));
    }
    if (p.is_hdr10) {
        list.pushIfMissing("hdr10", "1");
        list.pushIfMissing("hdr10-opt", "1");
        list.pushIfMissing("repeat-headers", "1");
    }
    if (!p.custom_params.empty()) list.applyCustom(p.custom_params);
    if (is_cbr) list.set("strict-cbr", "1");
    if (pass_num && pass_log && !pass_log->empty()) {
        list.set("pass", std::to_string(*pass_num));
        list.set("stats", *pass_log);
    }
    return list;
}

inline ParamList buildSvtAv1(const VideoParams& p, uint32_t gop) {
    ParamList list;
    list.set("tune", std::to_string(p.svt_tune));
    list.set("lookahead", std::to_string(p.svt_lookahead));
    list.set("enable-qm", p.enable_qm ? "1" : "0");
    if (p.enable_qm) {
        list.set("qm-min", std::to_string(p.qm_min));
        list.set("qm-max", std::to_string(p.qm_max));
    }
    list.set("film-grain", std::to_string(p.film_grain));
    if (p.film_grain > 0 || p.film_grain_denoise) {
        list.set("film-grain-denoise", p.film_grain_denoise ? "1" : "0");
    }
    list.set("enable-variance-boost", p.enable_variance_boost ? "1" : "0");
    if (p.enable_variance_boost) {
        list.set("variance-boost-strength", std::to_string(p.variance_boost_strength));
    }
    if (p.svt_sharpness != 0) {
        list.set("sharpness", std::to_string(p.svt_sharpness));
    }
    list.set("keyint", std::to_string(gop));
    list.set("lp", "0"); // default backend auto logical processors

    if (const auto t = colorTags(p.color_space)) {
        list.pushIfMissing("color-primaries", std::string(t->prim));
        list.pushIfMissing("transfer-characteristics", std::string(t->trc));
        list.pushIfMissing("matrix-coefficients", std::string(t->matrix));
    }
    if (const auto r = rangeSvtAv1(p.color_range)) {
        list.pushIfMissing("color-range", std::string(*r));
    }
    if (!p.custom_params.empty()) list.applyCustom(p.custom_params);
    if (p.rate_control == RateControl::Vbr) list.set("rc", "1");
    else if (p.rate_control == RateControl::Cbr) list.set("rc", "2");
    return list;
}

inline ParamList buildVp9(const VideoParams& p, std::optional<uint32_t> width_hint) {
    ParamList list;
    list.set("tune-content", std::string(presets::toString(p.vp9_tune_content)));
    list.set("aq-mode", std::to_string(p.vp9_aq_mode));
    list.set("auto-alt-ref", p.auto_alt_ref ? "1" : "0");

    // Default multithread & backend
    list.set("row-mt", "1");
    list.set("threads", "0");
    list.set("tile-columns", std::to_string(autoTileColumns(width_hint)));
    list.set("tile-rows", "0");
    list.set("frame-parallel", "0");
    list.set("deadline", "good");
    list.set("static-thresh", "0");

    if (!p.custom_params.empty()) list.applyCustom(p.custom_params, true);

    // Pengaman wajib alpha / realtime
    if (p.is_alpha) list.set("auto-alt-ref", "0");
    if (p.is_realtime) {
        list.set("lag-in-frames", "0");
        list.set("auto-alt-ref", "0");
    }
    return list;
}

inline BuildResult buildArgs(const BuildRequest& req) {
    BuildResult res;
    VideoParams p = req.params;
    normalize(p);

    const auto f_res = filters::buildVideoFilter(req.filter, p);
    if (!f_res.ok()) {
        res.error = f_res.error;
        return res;
    }
    res.filter_plan = *f_res.plan;

    const auto fps_hint = res.filter_plan.effective_fps
        ? std::optional<uint32_t>(res.filter_plan.effective_fps->num)
        : std::nullopt;
    const auto [def_gop, def_min] = presets::defaultGop(p.preset, fps_hint);
    const uint32_t gop = p.gop_size.value_or(def_gop);
    const uint32_t keyint_min = std::min(p.keyint_min.value_or(def_min), gop);

    const bool is_mc = isMediaCodec(p.codec);
    const bool is_cbr = p.rate_control == RateControl::Cbr ||
                        (is_mc && p.bitrate_mode == BitrateMode::Cbr);
    const std::optional<uint32_t> width_hint = req.width_hint
        ? req.width_hint
        : (req.filter.width ? req.filter.width : req.filter.short_side);

    auto& a = res.args;
    const auto pushKV = [&](std::string_view k, std::string v) {
        a.emplace_back(k);
        a.push_back(std::move(v));
    };

    if (!req.input.empty()) pushKV("-i", req.input);
    if (res.filter_plan.vf) pushKV("-vf", *res.filter_plan.vf);
    if (res.filter_plan.force_cfr && res.filter_plan.output_rate) {
        pushKV("-fps_mode", "cfr");
        pushKV("-r", *res.filter_plan.output_rate);
    }

    pushKV("-c:v", std::string(encoderName(p.codec)));
    if (isProfileAllowed(p.codec, p.profile)) {
        if (const auto prof = toString(p.profile)) pushKV("-profile:v", std::string(*prof));
    }
    if (!is_mc && req.speed_preset && !req.speed_preset->empty() && p.codec != Codec::Vp9) {
        pushKV("-preset", *req.speed_preset);
    }

    pushKV("-g", std::to_string(gop));
    if (p.codec == Codec::X264 || p.codec == Codec::X265) {
        pushKV("-keyint_min", std::to_string(keyint_min));
    }

    // Tag warna container agar konsisten (berguna untuk VP9 & MediaCodec juga)
    if (const auto t = colorTags(p.color_space)) {
        pushKV("-color_primaries", std::string(t->prim));
        pushKV("-color_trc", std::string(t->trc));
        pushKV("-colorspace", std::string(t->matrix));
    }
    if (const auto r = rangeFfmpeg(p.color_range)) {
        pushKV("-color_range", std::string(*r));
    }

    // Rate control
    if (!is_mc && p.rate_control == RateControl::Crf) {
        if (req.crf) pushKV("-crf", fmtDouble(*req.crf));
        if (p.codec == Codec::Vp9) pushKV("-b:v", "0");
    } else if (req.bitrate_kbps && *req.bitrate_kbps > 0) {
        pushKV("-b:v", std::to_string(*req.bitrate_kbps) + "k");
        if (!is_mc && is_cbr) {
            const int mr = req.maxrate_kbps.value_or(*req.bitrate_kbps);
            const int bs = req.bufsize_kbps.value_or(*req.bitrate_kbps * 2);
            pushKV("-maxrate", std::to_string(mr) + "k");
            pushKV("-bufsize", std::to_string(bs) + "k");
        }
    }
    if (req.maxrate_kbps && *req.maxrate_kbps > 0 && !is_cbr) {
        pushKV("-maxrate", std::to_string(*req.maxrate_kbps) + "k");
    }
    if (req.bufsize_kbps && *req.bufsize_kbps > 0 && !is_cbr) {
        pushKV("-bufsize", std::to_string(*req.bufsize_kbps) + "k");
    }

    // Two-pass (x265 juga terima pass/stats di -x265-params)
    if (req.pass_num && (*req.pass_num == 1 || *req.pass_num == 2)) {
        if (p.codec != Codec::X265) pushKV("-pass", std::to_string(*req.pass_num));
        if (p.codec != Codec::X265 && req.pass_log && !req.pass_log->empty()) {
            pushKV("-passlogfile", *req.pass_log);
        }
    }

    // Parameter khusus tiap codec
    switch (p.codec) {
        case Codec::X264:
            pushKV("-x264-params", buildX264(p, is_cbr).joinColon());
            break;
        case Codec::X265:
            pushKV("-x265-params", buildX265(p, is_cbr, req.pass_num, req.pass_log).joinColon());
            break;
        case Codec::SvtAv1:
            pushKV("-svtav1-params", buildSvtAv1(p, gop).joinColon());
            break;
        case Codec::Vp9:
            for (const auto& [k, v] : buildVp9(p, width_hint).items) {
                pushKV("-" + k, v);
            }
            break;
        case Codec::H264MediaCodec:
        case Codec::HevcMediaCodec:
            pushKV("-bitrate_mode", is_cbr ? "cbr" : "vbr");
            pushKV("-priority", "1");
            break;
    }

    if (p.tag_hvc1 && isHevcFamily(p.codec)) {
        pushKV("-tag:v", "hvc1");
    }
    if (!req.output.empty()) a.push_back(req.output);
    return res;
}

inline std::string formatArgsPreview(const std::vector<std::string>& args) {
    std::string out;
    for (size_t i = 0; i < args.size(); ++i) {
        if (i > 0) out += ' ';
        const bool need_quote = args[i].find(' ') != std::string::npos;
        if (need_quote) out += '"';
        out += args[i];
        if (need_quote) out += '"';
    }
    return out;
}

} // namespace aeroshi::runner
