#pragma once

#include "Presets.hpp"

#include <algorithm>
#include <cmath>
#include <cstdint>
#include <cstdio>
#include <optional>
#include <string>
#include <string_view>

namespace aeroshi::photo {

enum class ImageCodec { Avif, Webp, Jpg, Png, Heic };
enum class ScaleAlgo { Lanczos, Bicubic, Bilinear, Neighbor, Area, Spline };
enum class Chroma { Auto, Yuv420, Yuv422, Yuv444 };
enum class JpgMbd { Simple, Bits, Rd };
enum class PngDither { Sierra2_4a, FloydSteinberg, Bayer, None };
enum class PngPixFmt { Auto, Gray, Rgb48be, Rgba64be };
enum class MetadataMode { KeepAll, StripAll, KeepIccOrient };

struct PhotoParams {
    // Identitas codec & state preset
    ImageCodec codec = ImageCodec::Avif;
    presets::PresetName preset = presets::PresetName::None;
    bool is_custom = false;

    // [1] Umum (GUI)
    std::optional<uint8_t> quality;     // universal 0..100 (nullopt = default preset)
    std::optional<uint8_t> effort;      // avif 0-8 | webp 0-6 | png 0-9 | heic 0-8
    std::optional<uint32_t> short_side; // nullopt = asli
    ScaleAlgo scale_algo = ScaleAlgo::Lanczos;
    std::optional<uint8_t> bit_depth;   // avif/heic: nullopt=auto, 8, 10
    Chroma chroma = Chroma::Auto;       // avif/jpg/heic
    bool manual_lossless = false;
    bool keep_alpha = true;
    bool input_has_alpha = false;       // hasil probe input
    std::string bg_color = "#FFFFFF";
    MetadataMode metadata_mode = MetadataMode::KeepAll; // HEIC selalu StripAll

    // [2] AVIF (libaom-av1)
    bool avif_enable_qm = true;
    uint8_t avif_qm_min = 0;            // 0..15
    uint8_t avif_qm_max = 15;           // 0..15
    uint8_t avif_sharpness = 0;         // 0..7
    uint8_t avif_aq_mode = 0;           // 0..3
    uint8_t avif_deltaq_mode = 3;       // 0..3 (default backend 3 untuk still image)
    bool avif_enable_chroma_deltaq = true; // default backend ON
    bool avif_enable_cdef = true;
    bool avif_enable_restoration = true;
    bool avif_enable_palette = false;
    bool avif_enable_intrabc = false;
    presets::AvifTune avif_tune = presets::AvifTune::Ssim;
    presets::AvifTuneContent avif_tune_content = presets::AvifTuneContent::Default;
    uint8_t avif_denoise_noise_level = 0; // 0 = off, opsional 1..50

    // [3] WebP (libwebp)
    presets::WebpPreset webp_preset = presets::WebpPreset::Default;
    uint8_t webp_quality = 85;          // 0..100
    uint8_t webp_compression_level = 6; // 0..6

    // [4] JPG (mjpeg)
    uint8_t jpg_qscale = 3;             // 2..31
    bool jpg_huffman_optimal = true;
    std::optional<uint8_t> jpg_qmin;    // 2..31
    std::optional<uint8_t> jpg_qmax;    // 2..31
    JpgMbd jpg_mbd = JpgMbd::Simple;

    // [5] PNG (png + palettegen/paletteuse)
    uint8_t png_compression_level = 7;  // 0..9
    presets::PngPred png_pred = presets::PngPred::Mixed;
    PngPixFmt png_pix_fmt = PngPixFmt::Auto;
    uint32_t png_dpi = 0;               // 0 = auto, 1..2400
    bool png_use_palette = false;
    bool png_reserve_transparent = true;
    uint16_t png_palette_max_colors = 256; // 2..256
    PngDither png_palette_dither = PngDither::Sierra2_4a;

    // [6] HEIC (libx265 + HeicMuxer)
    uint8_t heic_aq_mode = 3;           // 0..4
    double heic_aq_strength = 0.90;     // 0.0..3.0
    double heic_psy_rd = 1.80;          // 0.0..5.0
    double heic_psy_rdoq = 1.00;        // 0.0..50.0
    uint8_t heic_rdoq_level = 2;        // 0..2
    int8_t heic_deblock_alpha = -1;     // -6..6
    int8_t heic_deblock_beta = -1;      // -6..6
    bool heic_sao = false;
    bool heic_strong_intra_smoothing = false;
    bool heic_rect = true;
    bool heic_amp = true;
    bool heic_fast_intra = false;
    bool heic_tskip = false;
    bool heic_tskip_fast = false;
    uint8_t heic_tu_intra_depth = 1;    // 1..4
    // Box colr dinamis untuk HeicMuxer (default sRGB/BT.709 full-range)
    uint16_t heic_colr_prim = 1;        // 1=BT.709, 12=Display P3
    uint16_t heic_colr_trc = 13;        // 1=BT.709, 13=sRGB
    uint16_t heic_colr_matrix = 1;      // 1=BT.709

    // [7] Override teks bebas
    std::string custom_params;
};

// === HELPER CODEC & KONVERSI ===

constexpr std::string_view defaultExt(ImageCodec c) {
    switch (c) {
        case ImageCodec::Avif: return "avif";
        case ImageCodec::Webp: return "webp";
        case ImageCodec::Jpg:  return "jpg";
        case ImageCodec::Png:  return "png";
        case ImageCodec::Heic: return "heic";
    }
    return "avif";
}

constexpr std::string_view toString(ScaleAlgo a) {
    switch (a) {
        case ScaleAlgo::Lanczos:  return "lanczos";
        case ScaleAlgo::Bicubic:  return "bicubic";
        case ScaleAlgo::Bilinear: return "bilinear";
        case ScaleAlgo::Neighbor: return "neighbor";
        case ScaleAlgo::Area:     return "area";
        case ScaleAlgo::Spline:   return "spline";
    }
    return "lanczos";
}

constexpr std::string_view toString(JpgMbd m) {
    switch (m) {
        case JpgMbd::Simple: return "simple";
        case JpgMbd::Bits:   return "bits";
        case JpgMbd::Rd:     return "rd";
    }
    return "simple";
}

constexpr std::string_view toString(PngDither d) {
    switch (d) {
        case PngDither::Sierra2_4a:     return "sierra2_4a";
        case PngDither::FloydSteinberg: return "floyd_steinberg";
        case PngDither::Bayer:          return "bayer";
        case PngDither::None:           return "none";
    }
    return "sierra2_4a";
}

constexpr std::optional<std::string_view> toString(PngPixFmt f) {
    switch (f) {
        case PngPixFmt::Auto:     return std::nullopt;
        case PngPixFmt::Gray:     return "gray";
        case PngPixFmt::Rgb48be:  return "rgb48be";
        case PngPixFmt::Rgba64be: return "rgba64be";
    }
    return std::nullopt;
}

constexpr std::string_view effortToHeicPreset(uint8_t effort) {
    switch (effort > 8 ? 8 : effort) {
        case 0: return "placebo";
        case 1: return "veryslow";
        case 2: return "slower";
        case 3: return "slow";
        case 4: return "medium";
        case 5: return "fast";
        case 6: return "faster";
        case 7: return "veryfast";
        default: return "ultrafast";
    }
}

inline uint8_t qualityToAvifCrf(uint8_t q) {
    const double c = static_cast<double>(100 - std::min<uint8_t>(q, 100));
    return static_cast<uint8_t>(std::lround(c * 63.0 / 100.0));
}

inline uint8_t qualityToJpgQscale(uint8_t q) {
    const double c = static_cast<double>(100 - std::min<uint8_t>(q, 100));
    return static_cast<uint8_t>(std::lround(c * 29.0 / 100.0) + 2);
}

inline uint8_t qualityToPngLevel(uint8_t q) {
    return static_cast<uint8_t>(std::lround(static_cast<double>(std::min<uint8_t>(q, 100)) * 9.0 / 100.0));
}

inline uint8_t qualityToHeicCrf(uint8_t q) {
    const double c = static_cast<double>(100 - std::min<uint8_t>(q, 100));
    return static_cast<uint8_t>(std::lround(c * 51.0 / 100.0));
}

inline std::string fmtDouble(double v) {
    if (!std::isfinite(v) || std::abs(v) < 1e-9) v = 0.0;
    char buf[32];
    std::snprintf(buf, sizeof(buf), "%.2f", v);
    std::string s(buf);
    while (s.size() > 1 && s.back() == '0' && s[s.size() - 2] != '.') s.pop_back();
    return s;
}

inline bool isLosslessEffective(const PhotoParams& p) {
    if (p.manual_lossless) return true;
    const auto* pr = presets::find(p.preset);
    if (!pr) return false;
    switch (p.codec) {
        case ImageCodec::Avif: return pr->avif.is_lossless;
        case ImageCodec::Webp: return pr->webp.is_lossless;
        case ImageCodec::Png:  return pr->png.is_lossless;
        case ImageCodec::Heic: return pr->heic.is_lossless;
        case ImageCodec::Jpg:  return false;
    }
    return false;
}

// === TERAPKAN PRESET & NORMALISASI BATAS ===

inline void applyPreset(PhotoParams& p, presets::PresetName name) {
    const auto* pr = presets::find(name);
    p.preset = name;
    p.is_custom = (name == presets::PresetName::Custom);
    if (!pr) return;

    // AVIF
    p.avif_enable_qm = pr->avif.enable_qm;
    p.avif_qm_min = pr->avif.qm_min;
    p.avif_qm_max = pr->avif.qm_max;
    p.avif_sharpness = pr->avif.sharpness;
    p.avif_aq_mode = pr->avif.aq_mode;
    p.avif_deltaq_mode = pr->avif.deltaq_mode;
    p.avif_enable_chroma_deltaq = true;
    p.avif_enable_cdef = pr->avif.enable_cdef;
    p.avif_enable_restoration = pr->avif.enable_restoration;
    p.avif_enable_palette = pr->avif.enable_palette;
    p.avif_enable_intrabc = pr->avif.enable_intrabc;
    p.avif_tune = pr->avif.tune;
    p.avif_tune_content = pr->avif.tune_content;
    p.avif_denoise_noise_level = 0;

    // WebP
    p.webp_preset = pr->webp.webp_preset;
    p.webp_quality = pr->webp.quality;
    p.webp_compression_level = pr->webp.compression_level;

    // JPG
    p.jpg_qscale = pr->jpg.qscale;
    p.jpg_huffman_optimal = pr->jpg.huffman_optimal;
    p.jpg_qmin = std::nullopt;
    p.jpg_qmax = std::nullopt;
    p.jpg_mbd = JpgMbd::Simple;

    // PNG
    p.png_compression_level = pr->png.compression_level;
    p.png_pred = pr->png.pred;
    p.png_use_palette = pr->png.use_palette;

    // HEIC
    p.heic_aq_mode = pr->heic.aq_mode;
    p.heic_aq_strength = pr->heic.aq_strength;
    p.heic_psy_rd = pr->heic.psy_rd;
    p.heic_psy_rdoq = pr->heic.psy_rdoq;
    p.heic_rdoq_level = pr->heic.rdoq_level;
    p.heic_deblock_alpha = pr->heic.deblock_alpha;
    p.heic_deblock_beta = pr->heic.deblock_beta;
    p.heic_sao = pr->heic.sao;
    p.heic_strong_intra_smoothing = pr->heic.strong_intra_smoothing;
    p.heic_rect = pr->heic.rect;
    p.heic_amp = pr->heic.amp;
    p.heic_fast_intra = pr->heic.fast_intra;
    p.heic_tskip = pr->heic.tskip;
    p.heic_tskip_fast = pr->heic.tskip_fast;
    p.heic_tu_intra_depth = pr->heic.tu_intra_depth;

    p.custom_params.clear();
}

inline void normalize(PhotoParams& p) {
    if (p.codec == ImageCodec::Heic) p.metadata_mode = MetadataMode::StripAll;
    if (p.bit_depth && *p.bit_depth != 8 && *p.bit_depth != 10) p.bit_depth = std::nullopt;

    if (p.quality) p.quality = std::min<uint8_t>(*p.quality, 100);
    if (p.effort) {
        if (p.codec == ImageCodec::Webp) p.effort = std::min<uint8_t>(*p.effort, 6);
        else if (p.codec == ImageCodec::Png) p.effort = std::min<uint8_t>(*p.effort, 9);
        else p.effort = std::min<uint8_t>(*p.effort, 8);
    }

    // AVIF
    p.avif_qm_min = std::min<uint8_t>(p.avif_qm_min, 15);
    p.avif_qm_max = std::clamp<uint8_t>(p.avif_qm_max, p.avif_qm_min, 15);
    p.avif_sharpness = std::min<uint8_t>(p.avif_sharpness, 7);
    p.avif_aq_mode = std::min<uint8_t>(p.avif_aq_mode, 3);
    p.avif_deltaq_mode = std::min<uint8_t>(p.avif_deltaq_mode, 3);
    p.avif_denoise_noise_level = std::min<uint8_t>(p.avif_denoise_noise_level, 50);

    // WebP
    p.webp_quality = std::min<uint8_t>(p.webp_quality, 100);
    p.webp_compression_level = std::min<uint8_t>(p.webp_compression_level, 6);

    // JPG
    p.jpg_qscale = std::clamp<uint8_t>(p.jpg_qscale, 2, 31);
    if (p.jpg_qmin) p.jpg_qmin = std::clamp<uint8_t>(*p.jpg_qmin, 2, 31);
    if (p.jpg_qmax) p.jpg_qmax = std::clamp<uint8_t>(*p.jpg_qmax, 2, 31);
    if (p.jpg_qmin && p.jpg_qmax && *p.jpg_qmin > *p.jpg_qmax) p.jpg_qmax = *p.jpg_qmin;

    // PNG
    p.png_compression_level = std::min<uint8_t>(p.png_compression_level, 9);
    p.png_dpi = std::min<uint32_t>(p.png_dpi, 2400);
    p.png_palette_max_colors = std::clamp<uint16_t>(p.png_palette_max_colors, 2, 256);
    if (p.manual_lossless) p.png_use_palette = false;
    if (!p.keep_alpha && p.input_has_alpha) p.png_reserve_transparent = false;

    // HEIC
    const auto finiteOr = [](double v, double fb) { return std::isfinite(v) ? v : fb; };
    p.heic_aq_mode = std::min<uint8_t>(p.heic_aq_mode, 4);
    p.heic_aq_strength = std::clamp(finiteOr(p.heic_aq_strength, 0.90), 0.0, 3.0);
    p.heic_psy_rd = std::clamp(finiteOr(p.heic_psy_rd, 1.80), 0.0, 5.0);
    p.heic_psy_rdoq = std::clamp(finiteOr(p.heic_psy_rdoq, 1.00), 0.0, 50.0);
    p.heic_rdoq_level = std::min<uint8_t>(p.heic_rdoq_level, 2);
    p.heic_deblock_alpha = std::clamp<int8_t>(p.heic_deblock_alpha, -6, 6);
    p.heic_deblock_beta = std::clamp<int8_t>(p.heic_deblock_beta, -6, 6);
    p.heic_tu_intra_depth = std::clamp<uint8_t>(p.heic_tu_intra_depth, 1, 4);
    if (!p.heic_rect) p.heic_amp = false;
}

} // namespace aeroshi::photo
