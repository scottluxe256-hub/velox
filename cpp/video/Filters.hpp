#pragma once

#include "Params.hpp"

#include <algorithm>
#include <array>
#include <cmath>
#include <cstddef>
#include <cstdint>
#include <optional>
#include <string>
#include <string_view>
#include <utility>
#include <vector>

namespace aeroshi::filters {

inline constexpr std::array<uint32_t, 8> ALLOWED_RESOLUTIONS = {
    144, 240, 360, 540, 720, 1080, 1440, 2160
};
inline constexpr std::array<uint32_t, 11> ALLOWED_FPS = {
    1, 8, 12, 24, 30, 45, 50, 60, 90, 120, 240
};
inline constexpr std::string_view SCALE_EXTRA_FLAGS =
    "+accurate_rnd+full_chroma_int+full_chroma_inp";

struct FpsRational {
    uint32_t num = 0;
    uint32_t den = 1;

    static std::optional<FpsRational> fromDouble(std::optional<double> fps) {
        if (!fps || !std::isfinite(*fps) || *fps <= 0.0 || *fps > 240.0) {
            return std::nullopt;
        }
        const auto rounded = static_cast<uint32_t>(
            std::clamp(std::lround(*fps), 1L, 240L)
        );
        return FpsRational{rounded, 1};
    }

    std::string setptsExpr() const {
        return "setpts=N/(" + std::to_string(num) + "*TB)";
    }
    std::string ffmpegRate() const { return std::to_string(num); }
    uint32_t timescale() const { return num * 1000u; }
};

struct FilterOptions {
    std::optional<uint32_t> short_side;
    std::optional<uint32_t> width;
    std::optional<uint32_t> height;
    std::optional<uint32_t> target_fps;
    std::optional<double> source_fps;
};

struct FilterPlan {
    std::optional<std::string> vf;
    bool force_cfr = false;
    std::optional<std::string> output_rate;
    std::optional<FpsRational> effective_fps;
    bool setpts_skipped_no_source_fps = false;
};

struct FilterResult {
    std::optional<FilterPlan> plan;
    std::string error;

    bool ok() const { return plan.has_value(); }
};

template <size_t N>
constexpr bool contains(const std::array<uint32_t, N>& arr, uint32_t v) {
    for (uint32_t x : arr) {
        if (x == v) return true;
    }
    return false;
}

inline std::string kv(std::string_view k, std::string_view v) {
    std::string out;
    out.reserve(k.size() + 1 + v.size());
    out += k;
    out += '=';
    out += v;
    return out;
}

inline std::string joinVec(const std::vector<std::string>& items, std::string_view sep) {
    std::string out;
    for (size_t i = 0; i < items.size(); ++i) {
        if (i > 0) out += sep;
        out += items[i];
    }
    return out;
}

inline FilterResult buildVideoFilter(const FilterOptions& opts, const VideoParams& p) {
    const auto pos = [](std::optional<uint32_t> v) -> std::optional<uint32_t> {
        return (v && *v > 0) ? v : std::nullopt;
    };
    const auto evenDim = [](uint32_t v) -> uint32_t {
        return std::max(2u, v) & ~1u;
    };

    const auto custom_w = pos(opts.width);
    const auto custom_h = pos(opts.height);
    if (custom_w && *custom_w > 8192) {
        return {std::nullopt, "Lebar " + std::to_string(*custom_w) + "px melebihi batas (maks 8192)."};
    }
    if (custom_h && *custom_h > 8192) {
        return {std::nullopt, "Tinggi " + std::to_string(*custom_h) + "px melebihi batas (maks 8192)."};
    }

    std::optional<uint32_t> target_res;
    if (!custom_w && !custom_h) {
        if (const auto res = pos(opts.short_side)) {
            if (!contains(ALLOWED_RESOLUTIONS, *res)) {
                return {std::nullopt, "Resolusi " + std::to_string(*res) + "p tidak didukung."};
            }
            target_res = res;
        }
    }

    const auto target_fps = pos(opts.target_fps);
    if (target_fps && !contains(ALLOWED_FPS, *target_fps)) {
        return {std::nullopt, "Target FPS " + std::to_string(*target_fps) + " tidak didukung."};
    }

    const auto tags = colorTags(p.color_space);
    const auto range = rangeFfmpeg(p.color_range);
    std::vector<std::string> chain;
    FilterPlan plan;

    // 1. Scale + warna (selalu sebelum minterpolate biar hemat CPU)
    std::vector<std::string> sc_opts;
    if (custom_w && custom_h) {
        sc_opts.push_back(kv("w", std::to_string(evenDim(*custom_w))));
        sc_opts.push_back(kv("h", std::to_string(evenDim(*custom_h))));
    } else if (custom_w) {
        sc_opts.push_back("w='trunc(min(iw," + std::to_string(evenDim(*custom_w)) + ")/2)*2'");
        sc_opts.push_back("h=-2");
    } else if (custom_h) {
        sc_opts.push_back("w=-2");
        sc_opts.push_back("h='trunc(min(ih," + std::to_string(evenDim(*custom_h)) + ")/2)*2'");
    } else if (target_res) {
        const std::string r = std::to_string(*target_res);
        sc_opts.push_back("w='if(gt(iw,ih),-2,trunc(min(iw," + r + ")/2)*2)'");
        sc_opts.push_back("h='if(gt(iw,ih),trunc(min(ih," + r + ")/2)*2,-2)'");
    }
    if (tags) sc_opts.push_back(kv("out_color_matrix", tags->scale_matrix));
    if (range) sc_opts.push_back(kv("out_range", *range));
    if (!sc_opts.empty()) {
        std::string fl = "flags=";
        fl += toString(p.scale_algorithm);
        fl += SCALE_EXTRA_FLAGS;
        sc_opts.push_back(std::move(fl));
        chain.push_back("scale=" + joinVec(sc_opts, ":"));
    }

    // 2. FPS / minterpolate (otomatis bawa setpts) / setpts anti-jitter
    if (p.use_minterpolate) {
        if (!target_fps) {
            return {std::nullopt, "Target FPS wajib dipilih saat minterpolation aktif."};
        }
        if (const auto rat = FpsRational::fromDouble(opts.source_fps)) {
            chain.push_back(rat->setptsExpr());
        } else {
            plan.setpts_skipped_no_source_fps = true;
        }
        chain.push_back(
            "minterpolate=fps=" + std::to_string(*target_fps) +
            ":mi_mode=mci:mc_mode=aobmc:me_mode=bidir:vsbmc=1"
        );
        plan.force_cfr = true;
        plan.output_rate = std::to_string(*target_fps);
        plan.effective_fps = FpsRational{*target_fps, 1};
    } else if (target_fps && p.fix_cfr_setpts) {
        const bool same_as_src = opts.source_fps &&
            std::abs(*opts.source_fps - static_cast<double>(*target_fps)) <= 0.15;
        const auto src_rat = same_as_src
            ? FpsRational::fromDouble(opts.source_fps)
            : std::nullopt;
        if (src_rat) {
            chain.push_back(src_rat->setptsExpr());
            plan.output_rate = src_rat->ffmpegRate();
            plan.effective_fps = src_rat;
        } else {
            chain.push_back("fps=" + std::to_string(*target_fps));
            plan.output_rate = std::to_string(*target_fps);
            plan.effective_fps = FpsRational{*target_fps, 1};
        }
        plan.force_cfr = true;
    } else if (target_fps) {
        chain.push_back("fps=" + std::to_string(*target_fps));
        plan.force_cfr = true;
        plan.output_rate = std::to_string(*target_fps);
        plan.effective_fps = FpsRational{*target_fps, 1};
    } else if (p.fix_cfr_setpts) {
        if (const auto rat = FpsRational::fromDouble(opts.source_fps)) {
            chain.push_back(rat->setptsExpr());
            plan.force_cfr = true;
            plan.output_rate = rat->ffmpegRate();
            plan.effective_fps = rat;
        } else {
            plan.setpts_skipped_no_source_fps = true;
        }
    } else {
        plan.effective_fps = FpsRational::fromDouble(opts.source_fps);
    }

    // 3. Tag frame akhir supaya konsisten setelah filter FPS / setpts
    std::vector<std::string> sp_opts;
    if (tags) {
        sp_opts.push_back(kv("color_primaries", tags->prim));
        sp_opts.push_back(kv("color_trc", tags->trc));
        sp_opts.push_back(kv("colorspace", tags->matrix));
    }
    if (range) sp_opts.push_back(kv("range", *range));
    if (!sp_opts.empty()) chain.push_back("setparams=" + joinVec(sp_opts, ":"));

    if (!chain.empty()) plan.vf = joinVec(chain, ",");
    return {std::move(plan), {}};
}

} // namespace aeroshi::filters
