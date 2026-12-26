#pragma once

#include <array>
#include <cstddef>
#include <cstdint>
#include <optional>
#include <string_view>

namespace aeroshi::photo::presets {

enum class PresetName {
    None, Signature, Balanced, Fast, Archive, Lossless, Screen, Anime, Photo, Custom
};

enum class AvifTune { Ssim, Psnr, Iq };              // iq = libaom v3.12+
enum class AvifTuneContent { Default, Screen, Film };
enum class WebpPreset { Default, Picture, Photo, Drawing, Icon, Text };
enum class PngPred { None, Sub, Up, Avg, Paeth, Mixed };

struct AvifPreset {
    uint8_t crf;
    uint8_t cpu_used;
    std::string_view pix_fmt;
    bool enable_qm;
    uint8_t qm_min;
    uint8_t qm_max;
    uint8_t sharpness;
    uint8_t aq_mode;
    uint8_t deltaq_mode;
    bool enable_cdef;
    bool enable_restoration;
    bool enable_palette;
    bool enable_intrabc;
    AvifTune tune;
    AvifTuneContent tune_content;
    bool is_lossless;
};

struct WebpPresetDef {
    uint8_t quality;
    uint8_t compression_level;
    std::string_view pix_fmt;
    bool is_lossless;
    WebpPreset webp_preset;
};

struct JpgPreset {
    uint8_t qscale;
    std::string_view pix_fmt;
    bool huffman_optimal;
};

struct PngPreset {
    uint8_t compression_level;
    PngPred pred;
    bool use_palette;
    bool is_lossless;
};

struct HeicPreset {
    uint8_t crf;
    uint8_t effort;             // 0 (placebo) .. 8 (ultrafast)
    std::string_view pix_fmt;
    uint8_t aq_mode;
    double aq_strength;
    double psy_rd;
    double psy_rdoq;
    uint8_t rdoq_level;
    int8_t deblock_alpha;
    int8_t deblock_beta;
    bool sao;
    bool strong_intra_smoothing;
    bool rect;
    bool amp;
    bool fast_intra;
    bool tskip;
    bool tskip_fast;
    uint8_t tu_intra_depth;
    bool is_lossless;
};

struct PhotoPreset {
    PresetName id;
    AvifPreset avif;
    WebpPresetDef webp;
    JpgPreset jpg;
    PngPreset png;
    HeicPreset heic;
};

// === 8 PRESET BAKU PHOTO AEROSHI ===
// Urutan blok: avif | webp | jpg | png | heic
inline constexpr std::array<PhotoPreset, 8> ALL_PRESETS {{
    { PresetName::Signature,
      {28, 4, "yuv420p10le", true, 0, 15, 0, 0, 3, true,  true,  false, false, AvifTune::Ssim, AvifTuneContent::Default, false},
      {85, 6, "yuv420p", false, WebpPreset::Default},
      {3, "yuvj420p", true},
      {7, PngPred::Mixed, false, true},
      {24, 3, "yuv420p10le", 3, 0.90, 1.80, 1.00, 2, -1, -1, false, false, true,  true,  false, false, false, 1, false} },

    { PresetName::Balanced,
      {32, 5, "yuv420p",     true, 2, 15, 0, 1, 3, true,  true,  false, false, AvifTune::Ssim, AvifTuneContent::Default, false},
      {78, 4, "yuv420p", false, WebpPreset::Default},
      {5, "yuvj420p", true},
      {5, PngPred::Mixed, false, true},
      {27, 4, "yuv420p",     2, 0.80, 1.50, 0.60, 1,  0,  0, false, true,  false, false, false, false, false, 1, false} },

    { PresetName::Fast,
      {34, 6, "yuv420p",     false, 0, 15, 0, 0, 0, true,  false, false, false, AvifTune::Ssim, AvifTuneContent::Default, false},
      {75, 1, "yuv420p", false, WebpPreset::Default},
      {5, "yuvj420p", false},
      {1, PngPred::None,  false, true},
      {29, 6, "yuv420p",     1, 0.70, 1.20, 0.00, 0,  0,  0, false, true,  false, false, true,  false, false, 1, false} },

    { PresetName::Archive,
      {36, 3, "yuv420p10le", true, 4, 15, 1, 1, 3, true,  true,  false, false, AvifTune::Ssim, AvifTuneContent::Default, false},
      {65, 6, "yuv420p", false, WebpPreset::Default},
      {8, "yuvj420p", true},
      {9, PngPred::Mixed, true,  false},
      {31, 2, "yuv420p10le", 3, 1.00, 1.60, 1.20, 2, -1, -1, false, true,  false, false, false, false, false, 1, false} },

    { PresetName::Lossless,
      {0,  5, "yuv444p",     false, 0, 15, 0, 0, 0, false, false, false, false, AvifTune::Psnr, AvifTuneContent::Default, true},
      {100, 6, "bgra",   true,  WebpPreset::Default},
      {2, "yuvj444p", true},
      {9, PngPred::Mixed, false, true},
      {0,  4, "yuv444p",     0, 0.00, 0.00, 0.00, 0,  0,  0, false, true,  false, false, false, false, false, 1, true} },

    { PresetName::Screen,
      {24, 4, "yuv444p",     true, 0, 15, 0, 0, 0, false, false, true,  true,  AvifTune::Ssim, AvifTuneContent::Screen,  false},
      {75, 4, "bgra",    true,  WebpPreset::Text},
      {4, "yuvj444p", true},
      {8, PngPred::Sub,   false, true},
      {20, 3, "yuv444p",     0, 0.00, 2.00, 0.00, 0, -2, -2, false, false, false, false, false, true,  false, 1, false} },

    { PresetName::Anime,
      {26, 4, "yuv420p10le", true, 0, 15, 0, 1, 3, true,  true,  true,  false, AvifTune::Ssim, AvifTuneContent::Default, false},
      {90, 6, "yuv420p", false, WebpPreset::Drawing},
      {3, "yuvj444p", true},
      {8, PngPred::Paeth, false, true},
      {22, 3, "yuv420p10le", 3, 0.95, 2.00, 1.20, 2, -1, -1, false, false, false, false, false, false, false, 3, false} },

    { PresetName::Photo,
      {28, 3, "yuv420p10le", true, 0, 15, 0, 1, 2, true,  true,  false, false, AvifTune::Ssim, AvifTuneContent::Default, false},
      {82, 5, "yuv420p", false, WebpPreset::Photo},
      {2, "yuvj422p", true},
      {8, PngPred::Avg,   false, true},
      {24, 2, "yuv420p10le", 2, 0.90, 1.80, 1.00, 2, -1, -1, false, true,  false, false, false, false, false, 1, false} },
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
        case PresetName::Archive:   return "archive";
        case PresetName::Lossless:  return "lossless";
        case PresetName::Screen:    return "screen";
        case PresetName::Anime:     return "anime";
        case PresetName::Photo:     return "photo";
        case PresetName::Custom:    return "custom";
    }
    return "none";
}

constexpr std::string_view toString(AvifTune t) {
    switch (t) {
        case AvifTune::Ssim: return "ssim";
        case AvifTune::Psnr: return "psnr";
        case AvifTune::Iq:   return "iq";
    }
    return "ssim";
}

constexpr std::string_view toString(AvifTuneContent tc) {
    switch (tc) {
        case AvifTuneContent::Default: return "default";
        case AvifTuneContent::Screen:  return "screen";
        case AvifTuneContent::Film:    return "film";
    }
    return "default";
}

constexpr std::string_view toString(WebpPreset p) {
    switch (p) {
        case WebpPreset::Default: return "default";
        case WebpPreset::Picture: return "picture";
        case WebpPreset::Photo:   return "photo";
        case WebpPreset::Drawing: return "drawing";
        case WebpPreset::Icon:    return "icon";
        case WebpPreset::Text:    return "text";
    }
    return "default";
}

constexpr std::string_view toString(PngPred p) {
    switch (p) {
        case PngPred::None:  return "none";
        case PngPred::Sub:   return "sub";
        case PngPred::Up:    return "up";
        case PngPred::Avg:   return "avg";
        case PngPred::Paeth: return "paeth";
        case PngPred::Mixed: return "mixed";
    }
    return "mixed";
}

constexpr PresetName parsePresetName(std::string_view raw) {
    const auto k = trimAscii(raw);
    for (const auto& p : ALL_PRESETS) {
        if (eqIgnoreCase(k, toString(p.id))) return p.id;
    }
    if (eqIgnoreCase(k, "aeroshi") || eqIgnoreCase(k, "aeroshi_signature") ||
        eqIgnoreCase(k, "velox") || eqIgnoreCase(k, "velox_signature")) return PresetName::Signature;
    if (eqIgnoreCase(k, "standard") || eqIgnoreCase(k, "standar") || eqIgnoreCase(k, "seimbang")) return PresetName::Balanced;
    if (eqIgnoreCase(k, "light") || eqIgnoreCase(k, "cepat") || eqIgnoreCase(k, "ringan")) return PresetName::Fast;
    if (eqIgnoreCase(k, "compact") || eqIgnoreCase(k, "hemat") || eqIgnoreCase(k, "arsip")) return PresetName::Archive;
    if (eqIgnoreCase(k, "murni")) return PresetName::Lossless;
    if (eqIgnoreCase(k, "text") || eqIgnoreCase(k, "teks") || eqIgnoreCase(k, "ui") || eqIgnoreCase(k, "screenshot")) return PresetName::Screen;
    if (eqIgnoreCase(k, "kartun") || eqIgnoreCase(k, "ilustrasi") || eqIgnoreCase(k, "illustration") || eqIgnoreCase(k, "webtoon")) return PresetName::Anime;
    if (eqIgnoreCase(k, "foto") || eqIgnoreCase(k, "portrait") || eqIgnoreCase(k, "natural")) return PresetName::Photo;
    if (eqIgnoreCase(k, "custom") || eqIgnoreCase(k, "kustom")) return PresetName::Custom;
    return PresetName::None;
}

constexpr const PhotoPreset* find(PresetName id) {
    for (const auto& p : ALL_PRESETS) {
        if (p.id == id) return &p;
    }
    return nullptr;
}

} // namespace aeroshi::photo::presets
