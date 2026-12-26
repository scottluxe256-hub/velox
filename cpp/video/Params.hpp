#pragma once

#include "Presets.hpp"

#include <algorithm>
#include <cmath>
#include <cstdint>
#include <cstdio>
#include <optional>
#include <string>
#include <string_view>

namespace aeroshi {

enum class Codec { X264, X265, SvtAv1, Vp9, H264MediaCodec, HevcMediaCodec };
enum class ColorSpace { Keep, Bt709, Bt601Ntsc, Bt601Pal, Bt2020 };
enum class ColorRange { Keep, Limited, Full };
enum class ScaleAlgo { Spline, Lanczos, Bicubic, Bilinear, Area, Neighbor };
enum class RateControl { Crf, Vbr, Cbr };
enum class BitrateMode { Vbr, Cbr };
enum class Profile { Auto, Baseline, Main, High, High10, Main10, Vp9_0, Vp9_2 };
enum class RdoqPreset { OffFast, AnimeClean, Balanced, FilmDetail, FilmGrain, Custom };

struct ColorTags {
    std::string_view scale_matrix;
    std::string_view prim;
    std::string_view trc;
    std::string_view matrix;
};

struct VideoParams {
    // Identitas codec & state preset
    Codec codec = Codec::X265;
    presets::PresetName preset = presets::PresetName::None;
    bool is_custom = false;

    // [1] Filter & output (GUI)
    ColorSpace color_space = ColorSpace::Keep;
    ColorRange color_range = ColorRange::Keep;
    ScaleAlgo scale_algorithm = ScaleAlgo::Spline;
    std::optional<uint32_t> gop_size;
    std::optional<uint32_t> keyint_min;
    bool fix_cfr_setpts = false;        // eksklusif dengan use_minterpolate
    bool use_minterpolate = false;      // backend otomatis sisipkan setpts
    bool tag_hvc1 = false;              // khusus X265 & HevcMediaCodec
    RateControl rate_control = RateControl::Crf;
    BitrateMode bitrate_mode = BitrateMode::Vbr; // khusus MediaCodec
    Profile profile = Profile::Auto;    // level selalu auto dari encoder

    // [2] x264 & x265 inti (GUI)
    int aq_mode = 2;                    // x264: 0-3 | x265: 0-4
    double aq_strength = 1.0;           // 0.0 - 3.0
    std::optional<presets::Deblock> deblock = presets::Deblock{0, 0}; // -6..6
    std::optional<double> psy_rd;
    std::optional<double> psy_trellis;  // khusus x264
    int ref_frames = 3;                 // 1 - 16
    int bframes = 4;                    // 0 - 16
    int rc_lookahead = 20;              // 0 - 250
    bool sao = true;                    // khusus x265
    bool strong_intra_smoothing = true; // khusus x265
    bool open_gop = false;
    double qcomp = 0.60;                // 0.0 - 1.0 (x264 & x265)
    bool mb_cu_tree = true;             // mbtree (x264) / cutree (x265)

    // [3] Motion search (GUI)
    presets::Me me = presets::Me::Hex;
    int subme = 2;                      // x264: 0-11 | x265: 0-7
    int merange = 16;                   // x264: 4-64 | x265: 0-92

    // [4] RDOQ (khusus x265; simpan nilai persis agar preset seperti 2/1.2 utuh)
    std::optional<presets::Rdoq> rdoq;

    // [5] SVT-AV1 (GUI)
    int svt_tune = 0;                   // 0 VQ, 1 PSNR, 2 SSIM
    int svt_lookahead = 30;             // 0 - 120
    bool enable_qm = true;
    int qm_min = 4;                     // 0 - 15
    int qm_max = 15;                    // 0 - 15
    int film_grain = 0;                 // 0 - 50
    bool film_grain_denoise = false;
    bool enable_variance_boost = false;
    int variance_boost_strength = 2;    // 1 - 4
    int svt_sharpness = 0;              // -7 - 7

    // [5] VP9 (GUI)
    presets::Vp9Tune vp9_tune_content = presets::Vp9Tune::Default;
    int vp9_aq_mode = 0;                // 0 - 3
    bool auto_alt_ref = true;           // paksa OFF jika alpha / realtime

    // [7] Override teks bebas & flag konteks runtime
    std::string custom_params;
    bool is_hdr10 = false;              // x265 auto hdr10/hdr10-opt/repeat-headers
    bool is_alpha = false;              // vp9 paksa auto-alt-ref=0
    bool is_realtime = false;           // vp9 paksa lag-in-frames=0 & auto-alt-ref=0
};

// === HELPER CODEC & STRING ===

constexpr bool isHevcFamily(Codec c) { return c == Codec::X265 || c == Codec::HevcMediaCodec; }
constexpr bool isMediaCodec(Codec c) { return c == Codec::H264MediaCodec || c == Codec::HevcMediaCodec; }

constexpr std::string_view encoderName(Codec c) {
    switch (c) {
        case Codec::X264:           return "libx264";
        case Codec::X265:           return "libx265";
        case Codec::SvtAv1:         return "libsvtav1";
        case Codec::Vp9:            return "libvpx-vp9";
        case Codec::H264MediaCodec: return "h264_mediacodec";
        case Codec::HevcMediaCodec: return "hevc_mediacodec";
    }
    return "libx265";
}

constexpr std::string_view toString(ScaleAlgo a) {
    switch (a) {
        case ScaleAlgo::Spline:   return "spline";
        case ScaleAlgo::Lanczos:  return "lanczos";
        case ScaleAlgo::Bicubic:  return "bicubic";
        case ScaleAlgo::Bilinear: return "bilinear";
        case ScaleAlgo::Area:     return "area";
        case ScaleAlgo::Neighbor: return "neighbor";
    }
    return "spline";
}

constexpr std::string_view toString(RateControl rc) {
    switch (rc) {
        case RateControl::Crf: return "crf";
        case RateControl::Vbr: return "vbr";
        case RateControl::Cbr: return "cbr";
    }
    return "crf";
}

constexpr std::string_view toString(BitrateMode bm) {
    return (bm == BitrateMode::Cbr) ? "cbr" : "vbr";
}

constexpr std::optional<std::string_view> toString(Profile p) {
    switch (p) {
        case Profile::Auto:     return std::nullopt;
        case Profile::Baseline: return "baseline";
        case Profile::Main:     return "main";
        case Profile::High:     return "high";
        case Profile::High10:   return "high10";
        case Profile::Main10:   return "main10";
        case Profile::Vp9_0:    return "0";
        case Profile::Vp9_2:    return "2";
    }
    return std::nullopt;
}

// === MAPPING WARNA ANTAR CODEC ===

constexpr std::optional<ColorTags> colorTags(ColorSpace cs) {
    switch (cs) {
        case ColorSpace::Keep:      return std::nullopt;
        case ColorSpace::Bt709:     return ColorTags{"bt709", "bt709", "bt709", "bt709"};
        case ColorSpace::Bt601Ntsc: return ColorTags{"smpte170m", "smpte170m", "smpte170m", "smpte170m"};
        case ColorSpace::Bt601Pal:  return ColorTags{"bt470bg", "bt470bg", "bt470bg", "bt470bg"};
        case ColorSpace::Bt2020:    return ColorTags{"bt2020", "bt2020", "bt2020-10", "bt2020nc"};
    }
    return std::nullopt;
}

constexpr std::optional<std::string_view> rangeFfmpeg(ColorRange r) {
    if (r == ColorRange::Keep) return std::nullopt;
    return r == ColorRange::Full ? "pc" : "tv";
}
constexpr std::optional<std::string_view> rangeX265(ColorRange r) {
    if (r == ColorRange::Keep) return std::nullopt;
    return r == ColorRange::Full ? "full" : "limited";
}
constexpr std::optional<std::string_view> rangeX264(ColorRange r) {
    if (r == ColorRange::Keep) return std::nullopt;
    return r == ColorRange::Full ? "on" : "off";
}
constexpr std::optional<std::string_view> rangeSvtAv1(ColorRange r) {
    if (r == ColorRange::Keep) return std::nullopt;
    return r == ColorRange::Full ? "1" : "0";
}

// === PRESET RDOQ (KHUSUS X265) ===

constexpr std::optional<presets::Rdoq> rdoqFromPreset(RdoqPreset rp) {
    switch (rp) {
        case RdoqPreset::OffFast:    return presets::Rdoq{0, 0.0};
        case RdoqPreset::AnimeClean: return presets::Rdoq{1, 0.6};
        case RdoqPreset::Balanced:   return presets::Rdoq{1, 1.0};
        case RdoqPreset::FilmDetail: return presets::Rdoq{2, 1.5};
        case RdoqPreset::FilmGrain:  return presets::Rdoq{2, 2.5};
        case RdoqPreset::Custom:     return std::nullopt;
    }
    return std::nullopt;
}

constexpr std::optional<RdoqPreset> matchRdoqPreset(std::optional<presets::Rdoq> r) {
    if (!r) return std::nullopt;
    const auto eq = [](double a, double b) { return (a > b ? a - b : b - a) < 1e-6; };
    if (r->level == 0 && eq(r->psy_rdoq, 0.0)) return RdoqPreset::OffFast;
    if (r->level == 1 && eq(r->psy_rdoq, 0.6)) return RdoqPreset::AnimeClean;
    if (r->level == 1 && eq(r->psy_rdoq, 1.0)) return RdoqPreset::Balanced;
    if (r->level == 2 && eq(r->psy_rdoq, 1.5)) return RdoqPreset::FilmDetail;
    if (r->level == 2 && eq(r->psy_rdoq, 2.5)) return RdoqPreset::FilmGrain;
    return RdoqPreset::Custom;
}

// === TERAPKAN PRESET & NORMALISASI BATAS ===

inline void applyPreset(
    VideoParams& p,
    presets::PresetName name,
    std::optional<uint32_t> fps_hint = std::nullopt
) {
    const presets::Preset* pr = presets::find(name);
    p.preset = name;
    p.is_custom = (name == presets::PresetName::Custom);
    if (!pr) return;

    const auto [gop, key_min] = presets::defaultGop(name, fps_hint);
    p.gop_size = gop;
    p.keyint_min = key_min;
    p.aq_mode = pr->aq_mode;
    p.open_gop = pr->open_gop;
    p.qcomp = 0.60;
    p.mb_cu_tree = true;

    if (p.codec == Codec::X264) {
        p.aq_strength = pr->aq_strength.x264;
        p.ref_frames = pr->ref_frames.x264;
        p.bframes = pr->bframes.x264;
        p.rc_lookahead = pr->rc_lookahead.x264;
        p.me = pr->me.x264;
        p.merange = pr->merange.x264;
        p.subme = pr->subme.x264;
        p.deblock = pr->deblock.x264;
        p.psy_rd = pr->psy_rd.x264;
        p.psy_trellis = pr->psy_trellis;
        p.rdoq = std::nullopt;
    } else if (p.codec == Codec::X265) {
        p.aq_strength = pr->aq_strength.x265;
        p.ref_frames = pr->ref_frames.x265;
        p.bframes = pr->bframes.x265;
        p.rc_lookahead = pr->rc_lookahead.x265;
        p.me = pr->me.x265;
        p.merange = pr->merange.x265;
        p.subme = pr->subme.x265;
        p.deblock = pr->deblock.x265;
        p.psy_rd = pr->psy_rd.x265;
        p.psy_trellis = std::nullopt;
        p.rdoq = pr->rdoq;
        p.sao = pr->sao;
        p.strong_intra_smoothing = pr->strong_intra_smoothing;
    }

    p.svt_tune = pr->av1.tune;
    p.svt_lookahead = pr->av1.lookahead;
    p.enable_qm = pr->av1.enable_qm;
    p.qm_min = pr->av1.qm_min;
    p.qm_max = pr->av1.qm_max;
    p.film_grain = pr->av1.film_grain;
    p.film_grain_denoise = pr->av1.film_grain_denoise;
    p.enable_variance_boost = false;
    p.variance_boost_strength = 2;
    p.svt_sharpness = 0;

    p.vp9_tune_content = pr->vp9.tune_content;
    p.vp9_aq_mode = pr->vp9.aq_mode;
    p.auto_alt_ref = pr->vp9.auto_alt_ref;
    p.custom_params.clear();
}

inline void normalize(VideoParams& p) {
    if (p.use_minterpolate) p.fix_cfr_setpts = false;
    if (!isHevcFamily(p.codec)) p.tag_hvc1 = false;
    if (p.is_alpha || p.is_realtime) p.auto_alt_ref = false;

    const auto finiteOr = [](double v, double fb) { return std::isfinite(v) ? v : fb; };
    p.aq_strength = std::clamp(finiteOr(p.aq_strength, 1.0), 0.0, 3.0);
    p.qcomp = std::clamp(finiteOr(p.qcomp, 0.60), 0.0, 1.0);
    p.ref_frames = std::clamp(p.ref_frames, 1, 16);
    p.bframes = std::clamp(p.bframes, 0, 16);
    p.rc_lookahead = std::clamp(p.rc_lookahead, 0, 250);
    if (p.deblock) {
        p.deblock->alpha = std::clamp(p.deblock->alpha, -6, 6);
        p.deblock->beta = std::clamp(p.deblock->beta, -6, 6);
    }

    if (p.codec == Codec::X264) {
        p.aq_mode = std::clamp(p.aq_mode, 0, 3);
        p.subme = std::clamp(p.subme, 0, 11);
        p.merange = std::clamp(p.merange, 4, 64);
        if (p.me == presets::Me::Star || p.me == presets::Me::Sea || p.me == presets::Me::Full)
            p.me = presets::Me::Umh;
    } else if (p.codec == Codec::X265) {
        p.aq_mode = std::clamp(p.aq_mode, 0, 4);
        p.subme = std::clamp(p.subme, 0, 7);
        p.merange = std::clamp(p.merange, 0, 92);
        if (p.me == presets::Me::Esa || p.me == presets::Me::Tesa)
            p.me = presets::Me::Hex;
    }

    p.svt_tune = std::clamp(p.svt_tune, 0, 2);
    p.svt_lookahead = std::clamp(p.svt_lookahead, 0, 120);
    p.qm_min = std::clamp(p.qm_min, 0, 15);
    p.qm_max = std::clamp(p.qm_max, p.qm_min, 15);
    p.film_grain = std::clamp(p.film_grain, 0, 50);
    p.variance_boost_strength = std::clamp(p.variance_boost_strength, 1, 4);
    p.svt_sharpness = std::clamp(p.svt_sharpness, -7, 7);
    p.vp9_aq_mode = std::clamp(p.vp9_aq_mode, 0, 3);

    if (p.gop_size && p.keyint_min && *p.keyint_min > *p.gop_size)
        p.keyint_min = *p.gop_size;
}

// Format desimal ringkas (1.0, 0.8, 0.15) tanpa <iostream> biar .so tetap mungil
inline std::string fmtDouble(double v) {
    if (!std::isfinite(v) || std::abs(v) < 1e-9) v = 0.0;
    char buf[32];
    std::snprintf(buf, sizeof(buf), "%.2f", v);
    std::string s(buf);
    while (s.size() > 1 && s.back() == '0' && s[s.size() - 2] != '.') s.pop_back();
    return s;
}

} // namespace aeroshi
