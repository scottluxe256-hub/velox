#pragma once

#include <algorithm>
#include <array>
#include <cmath>
#include <cstddef>
#include <cstdint>
#include <optional>
#include <string_view>
#include <utility>

namespace aeroshi::presets {

enum class PresetName {
    None, Signature, Balanced, Fast, Screen, Archive, Anime, Cinematic, Game, Custom
};

// x264: dia, hex, umh, esa, tesa | x265: dia, hex, umh, star, sea, full
enum class Me { Dia, Hex, Umh, Esa, Tesa, Star, Sea, Full };
enum class Vp9Tune { Default, Screen, Film };

struct Deblock { int alpha; int beta; };
struct Rdoq    { int level; double psy_rdoq; };
struct Gop     { double secs; double min_secs; uint32_t fb_gop; uint32_t fb_min; };

struct Av1 {
    int lookahead;
    int qm_min;
    int qm_max = 15;
    int tune = 0;                // 0 VQ, 1 PSNR, 2 SSIM
    bool enable_qm = true;
    int film_grain = 0;
    bool film_grain_denoise = false;
};

struct Vp9 {
    Vp9Tune tune_content = Vp9Tune::Default;
    int aq_mode = 0;
    bool auto_alt_ref = true;
};

// 1 nilai = sama di x264 & x265 | {a, b} = beda x264 / x265
template <typename T>
struct Val {
    T x264;
    T x265;
    constexpr Val(T same) : x264(same), x265(same) {}
    constexpr Val(T a, T b) : x264(a), x265(b) {}
};

template <typename T>
struct OptPair {
    std::optional<T> x264;
    std::optional<T> x265;
    constexpr OptPair(std::nullopt_t) : x264(std::nullopt), x265(std::nullopt) {}
    constexpr OptPair(T same) : x264(same), x265(same) {}
    constexpr OptPair(std::optional<T> a, std::optional<T> b) : x264(a), x265(b) {}
};

struct Preset {
    PresetName id;
    Gop gop;

    // Inti bersama x264 & x265
    int aq_mode;
    Val<double> aq_strength;
    Val<int> ref_frames;
    Val<int> bframes;
    Val<int> rc_lookahead;
    Val<Me> me;
    Val<int> merange;
    Val<int> subme;
    OptPair<Deblock> deblock;
    OptPair<double> psy_rd;

    // Slot khusus perbedaan sintax / fitur
    std::optional<double> psy_trellis;  // x264 -> psy-rd=<rd>,<trellis>
    std::optional<Rdoq> rdoq;           // x265 -> rdoq-level + psy-rdoq
    bool sao;                           // x265
    bool strong_intra_smoothing;        // x265

    // SVT-AV1 & VP9
    Av1 av1;
    Vp9 vp9;

    bool open_gop = false;
};

inline constexpr Gop DEFAULT_GOP { 4.0, 1.0, 240, 24 };

// === 8 PRESET BAKU AEROSHI ===
// Baris 1: id, gop{secs, min, fbGop, fbMin}
// Baris 2: aq, aqStr, ref, bf, la, me, merange, subme, deblock, psy_rd
// Baris 3: psy_trellis(x264), rdoq(x265), sao, sis | av1{la,qmMin,qmMax} | vp9{tune,aq,altRef}
using Db = Deblock;
inline constexpr auto NO = std::nullopt;

inline constexpr std::array<Preset, 8> ALL_PRESETS {{
    { PresetName::Signature, {2.0, 0.5, 120, 30},
      3, 0.8, {8,5}, {8,5}, 60, Me::Umh, 24, {9,4}, Db{-1,-1}, {1.0,1.5},
      0.15, Rdoq{2, 1.0}, false, true, {40, 0, 15}, {Vp9Tune::Default, 0, true} },

    { PresetName::Balanced, {2.0, 0.5, 120, 30},
      2, 1.0, {4,3}, {5,4}, {40,20}, {Me::Umh,Me::Hex}, 16, {7,2}, Db{0,0}, {1.0,NO},
      0.0, NO, true, true, {30, 4, 15}, {Vp9Tune::Default, 0, true} },

    { PresetName::Fast, {2.0, 0.5, 120, 30},
      2, 1.0, 2, 3, {20,15}, Me::Hex, {16,12}, {5,1}, {Db{0,0},NO}, NO,
      NO, NO, true, true, {15, 8, 15}, {Vp9Tune::Default, 0, false} },

    { PresetName::Screen, {4.0, 0.5, 240, 30},
      1, 0.8, {5,3}, {6,4}, {40,20}, {Me::Umh,Me::Hex}, 16, {8,2}, Db{-1,-1}, {0.4,NO},
      0.0, NO, false, false, {30, 0, 12}, {Vp9Tune::Screen, 0, true} },

    { PresetName::Archive, {5.0, 0.5, 300, 30},
      2, 0.9, {8,4}, {10,6}, {60,30}, {Me::Umh,Me::Hex}, {24,16}, {9,3}, Db{0,0}, {0.8,1.0},
      0.1, NO, true, true, {60, 4, 15}, {Vp9Tune::Default, 1, true} },

    { PresetName::Anime, {4.0, 0.5, 240, 30},
      3, {0.6,0.8}, {8,5}, {8,5}, 60, Me::Umh, 24, {9,4}, {Db{0,0},Db{-1,-1}}, {0.5,1.5},
      0.0, Rdoq{2, 1.0}, false, false, {50, 0, 15}, {Vp9Tune::Default, 1, true} },

    { PresetName::Cinematic, {2.5, 0.5, 150, 30},
      2, 1.0, {6,4}, {6,4}, {50,40}, Me::Umh, 24, {9,3}, Db{-1,-1}, {1.0,2.0},
      0.15, Rdoq{2, 1.2}, false, true, {40, 2, 15}, {Vp9Tune::Default, 1, true} },

    { PresetName::Game, {2.0, 1.0 / 3.0, 120, 20},
      3, 0.9, {4,3}, {4,3}, {30,25}, {Me::Umh,Me::Hex}, {24,16}, {7,2}, Db{-1,-1}, {1.0,1.2},
      0.1, Rdoq{1, 0.8}, false, true, {25, 4, 15}, {Vp9Tune::Default, 2, true} },
}};

// === HELPER ===

constexpr unsigned char toLowerAscii(unsigned char c) {
    return (c >= 'A' && c <= 'Z') ? static_cast<unsigned char>(c + ('a' - 'A')) : c;
}

constexpr bool eqIgnoreCase(std::string_view a, std::string_view b) {
    if (a.size() != b.size()) return false;
    for (size_t i = 0; i < a.size(); ++i) {
        if (toLowerAscii(static_cast<unsigned char>(a[i])) !=
            toLowerAscii(static_cast<unsigned char>(b[i]))) return false;
    }
    return true;
}

constexpr std::string_view trimAscii(std::string_view s) {
    while (!s.empty() && (s.front() == ' ' || s.front() == '\t' || s.front() == '\r' || s.front() == '\n'))
        s.remove_prefix(1);
    while (!s.empty() && (s.back() == ' ' || s.back() == '\t' || s.back() == '\r' || s.back() == '\n'))
        s.remove_suffix(1);
    return s;
}

constexpr std::string_view toString(PresetName id) {
    switch (id) {
        case PresetName::None:      return "none";
        case PresetName::Signature: return "signature";
        case PresetName::Balanced:  return "balanced";
        case PresetName::Fast:      return "fast";
        case PresetName::Screen:    return "screen";
        case PresetName::Archive:   return "archive";
        case PresetName::Anime:     return "anime";
        case PresetName::Cinematic: return "cinematic";
        case PresetName::Game:      return "game";
        case PresetName::Custom:    return "custom";
    }
    return "none";
}

constexpr std::string_view toString(Me m) {
    switch (m) {
        case Me::Dia:  return "dia";
        case Me::Hex:  return "hex";
        case Me::Umh:  return "umh";
        case Me::Esa:  return "esa";
        case Me::Tesa: return "tesa";
        case Me::Star: return "star";
        case Me::Sea:  return "sea";
        case Me::Full: return "full";
    }
    return "hex";
}

constexpr std::string_view toString(Vp9Tune t) {
    switch (t) {
        case Vp9Tune::Default: return "default";
        case Vp9Tune::Screen:  return "screen";
        case Vp9Tune::Film:    return "film";
    }
    return "default";
}

constexpr PresetName parsePresetName(std::string_view raw) {
    const auto key = trimAscii(raw);
    for (const auto& p : ALL_PRESETS) {
        if (eqIgnoreCase(key, toString(p.id))) return p.id;
    }
    return eqIgnoreCase(key, "custom") ? PresetName::Custom : PresetName::None;
}

constexpr const Preset* find(PresetName id) {
    for (const auto& p : ALL_PRESETS) {
        if (p.id == id) return &p;
    }
    return nullptr;
}

inline std::pair<uint32_t, uint32_t> defaultGop(
    PresetName id,
    std::optional<uint32_t> fps_hint = std::nullopt
) {
    const Preset* p = find(id);
    const Gop g = p ? p->gop : DEFAULT_GOP;
    if (!fps_hint || *fps_hint == 0) return { g.fb_gop, g.fb_min };

    const double fps = static_cast<double>(*fps_hint);
    const uint32_t gop = static_cast<uint32_t>(std::clamp(std::lround(fps * g.secs), 1L, 600L));
    const uint32_t keyint_min = static_cast<uint32_t>(
        std::clamp(std::lround(fps * g.min_secs), 1L, static_cast<long>(gop))
    );
    return { gop, keyint_min };
}

} // namespace aeroshi::presets
