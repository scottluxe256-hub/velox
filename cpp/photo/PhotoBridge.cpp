#include <jni.h>

#include "common/Json.hpp"
#include "photo/HeicMuxer.hpp"
#include "photo/Runner.hpp"

#include <algorithm>
#include <cstdint>
#include <exception>
#include <optional>
#include <string>
#include <string_view>

namespace {

using namespace aeroshi::common;
namespace ph = aeroshi::photo;
namespace pr = aeroshi::photo::presets;

// === ENUM PARSER & FORMATTER (PHOTO) ===

std::optional<ph::ImageCodec> parseCodec(std::string_view raw) {
    const auto k = trimAscii(raw);
    if (eqIgnoreCase(k, "avif") || eqIgnoreCase(k, "libaom") || eqIgnoreCase(k, "libaom-av1")) return ph::ImageCodec::Avif;
    if (eqIgnoreCase(k, "webp") || eqIgnoreCase(k, "libwebp")) return ph::ImageCodec::Webp;
    if (eqIgnoreCase(k, "jpg") || eqIgnoreCase(k, "jpeg") || eqIgnoreCase(k, "mjpeg")) return ph::ImageCodec::Jpg;
    if (eqIgnoreCase(k, "png")) return ph::ImageCodec::Png;
    if (eqIgnoreCase(k, "heic") || eqIgnoreCase(k, "heif")) return ph::ImageCodec::Heic;
    return std::nullopt;
}

std::optional<ph::ScaleAlgo> parseScaleAlgo(std::string_view raw) {
    const auto k = trimAscii(raw);
    if (eqIgnoreCase(k, "lanczos"))  return ph::ScaleAlgo::Lanczos;
    if (eqIgnoreCase(k, "bicubic"))  return ph::ScaleAlgo::Bicubic;
    if (eqIgnoreCase(k, "bilinear")) return ph::ScaleAlgo::Bilinear;
    if (eqIgnoreCase(k, "neighbor") || eqIgnoreCase(k, "nearest")) return ph::ScaleAlgo::Neighbor;
    if (eqIgnoreCase(k, "area"))     return ph::ScaleAlgo::Area;
    if (eqIgnoreCase(k, "spline"))   return ph::ScaleAlgo::Spline;
    return std::nullopt;
}

std::optional<ph::Chroma> parseChroma(std::string_view raw) {
    const auto k = trimAscii(raw);
    if (eqIgnoreCase(k, "auto")) return ph::Chroma::Auto;
    if (k == "420" || eqIgnoreCase(k, "4:2:0") || eqIgnoreCase(k, "yuv420")) return ph::Chroma::Yuv420;
    if (k == "422" || eqIgnoreCase(k, "4:2:2") || eqIgnoreCase(k, "yuv422")) return ph::Chroma::Yuv422;
    if (k == "444" || eqIgnoreCase(k, "4:4:4") || eqIgnoreCase(k, "yuv444")) return ph::Chroma::Yuv444;
    return std::nullopt;
}

std::string_view chromaKey(ph::Chroma c) {
    switch (c) {
        case ph::Chroma::Auto:   return "auto";
        case ph::Chroma::Yuv420: return "420";
        case ph::Chroma::Yuv422: return "422";
        case ph::Chroma::Yuv444: return "444";
    }
    return "auto";
}

std::optional<ph::MetadataMode> parseMetaMode(std::string_view raw) {
    const auto k = trimAscii(raw);
    if (eqIgnoreCase(k, "keep_all") || eqIgnoreCase(k, "keep")) return ph::MetadataMode::KeepAll;
    if (eqIgnoreCase(k, "strip_all") || eqIgnoreCase(k, "strip")) return ph::MetadataMode::StripAll;
    if (eqIgnoreCase(k, "keep_icc_orient") || eqIgnoreCase(k, "icc")) return ph::MetadataMode::KeepIccOrient;
    return std::nullopt;
}

std::string_view metaModeKey(ph::MetadataMode m) {
    switch (m) {
        case ph::MetadataMode::KeepAll:       return "keep_all";
        case ph::MetadataMode::StripAll:      return "strip_all";
        case ph::MetadataMode::KeepIccOrient: return "keep_icc_orient";
    }
    return "keep_all";
}

std::optional<pr::AvifTune> parseAvifTune(std::string_view raw) {
    const auto k = trimAscii(raw);
    if (eqIgnoreCase(k, "ssim")) return pr::AvifTune::Ssim;
    if (eqIgnoreCase(k, "psnr")) return pr::AvifTune::Psnr;
    if (eqIgnoreCase(k, "iq"))   return pr::AvifTune::Iq;
    return std::nullopt;
}

std::optional<pr::AvifTuneContent> parseAvifTuneContent(std::string_view raw) {
    const auto k = trimAscii(raw);
    if (eqIgnoreCase(k, "default")) return pr::AvifTuneContent::Default;
    if (eqIgnoreCase(k, "screen"))  return pr::AvifTuneContent::Screen;
    if (eqIgnoreCase(k, "film"))    return pr::AvifTuneContent::Film;
    return std::nullopt;
}

std::optional<pr::WebpPreset> parseWebpPreset(std::string_view raw) {
    const auto k = trimAscii(raw);
    if (eqIgnoreCase(k, "default")) return pr::WebpPreset::Default;
    if (eqIgnoreCase(k, "picture")) return pr::WebpPreset::Picture;
    if (eqIgnoreCase(k, "photo"))   return pr::WebpPreset::Photo;
    if (eqIgnoreCase(k, "drawing")) return pr::WebpPreset::Drawing;
    if (eqIgnoreCase(k, "icon"))    return pr::WebpPreset::Icon;
    if (eqIgnoreCase(k, "text"))    return pr::WebpPreset::Text;
    return std::nullopt;
}

std::optional<ph::JpgMbd> parseJpgMbd(std::string_view raw) {
    const auto k = trimAscii(raw);
    if (eqIgnoreCase(k, "simple")) return ph::JpgMbd::Simple;
    if (eqIgnoreCase(k, "bits"))   return ph::JpgMbd::Bits;
    if (eqIgnoreCase(k, "rd"))     return ph::JpgMbd::Rd;
    return std::nullopt;
}

std::optional<pr::PngPred> parsePngPred(std::string_view raw) {
    const auto k = trimAscii(raw);
    if (eqIgnoreCase(k, "none"))  return pr::PngPred::None;
    if (eqIgnoreCase(k, "sub"))   return pr::PngPred::Sub;
    if (eqIgnoreCase(k, "up"))    return pr::PngPred::Up;
    if (eqIgnoreCase(k, "avg"))   return pr::PngPred::Avg;
    if (eqIgnoreCase(k, "paeth")) return pr::PngPred::Paeth;
    if (eqIgnoreCase(k, "mixed")) return pr::PngPred::Mixed;
    return std::nullopt;
}

std::optional<ph::PngDither> parsePngDither(std::string_view raw) {
    const auto k = trimAscii(raw);
    if (eqIgnoreCase(k, "sierra2_4a"))      return ph::PngDither::Sierra2_4a;
    if (eqIgnoreCase(k, "floyd_steinberg")) return ph::PngDither::FloydSteinberg;
    if (eqIgnoreCase(k, "bayer"))           return ph::PngDither::Bayer;
    if (eqIgnoreCase(k, "none"))            return ph::PngDither::None;
    return std::nullopt;
}

std::optional<ph::PngPixFmt> parsePngPixFmt(std::string_view raw) {
    const auto k = trimAscii(raw);
    if (eqIgnoreCase(k, "auto"))     return ph::PngPixFmt::Auto;
    if (eqIgnoreCase(k, "gray"))     return ph::PngPixFmt::Gray;
    if (eqIgnoreCase(k, "rgb48be"))  return ph::PngPixFmt::Rgb48be;
    if (eqIgnoreCase(k, "rgba64be")) return ph::PngPixFmt::Rgba64be;
    return std::nullopt;
}

// === APPLY JSON -> PhotoParams ===

std::string applyPhotoJson(const JsonObj& obj, ph::PhotoParams& p) {
    if (const auto v = obj.getStr("codec")) {
        const auto c = parseCodec(*v);
        if (!c) return "unknown photo codec: " + *v;
        p.codec = *c;
    }
    if (const auto v = obj.getStr("preset")) {
        const auto name = pr::parsePresetName(*v);
        if (name == pr::PresetName::None && !eqIgnoreCase(trimAscii(*v), "none"))
            return "unknown photo preset: " + *v;
        ph::applyPreset(p, name);
    }
    if (const auto v = obj.getBool("is_custom")) p.is_custom = *v;

    if (obj.isNull("quality")) p.quality = std::nullopt;
    else if (const auto v = obj.getInt("quality")) p.quality = static_cast<uint8_t>(std::clamp(*v, 0, 100));
    if (obj.isNull("effort")) p.effort = std::nullopt;
    else if (const auto v = obj.getInt("effort")) p.effort = static_cast<uint8_t>(std::clamp(*v, 0, 9));
    if (obj.isNull("short_side")) p.short_side = std::nullopt;
    else if (const auto v = obj.getU32("short_side")) p.short_side = *v;

    if (const auto v = obj.getStr("scale_algo")) {
        const auto sa = parseScaleAlgo(*v);
        if (!sa) return "unknown scale_algo: " + *v;
        p.scale_algo = *sa;
    }
    if (obj.isNull("bit_depth")) p.bit_depth = std::nullopt;
    else if (const auto v = obj.getInt("bit_depth")) p.bit_depth = static_cast<uint8_t>(*v);
    if (const auto v = obj.getStr("chroma")) {
        const auto ch = parseChroma(*v);
        if (!ch) return "unknown chroma: " + *v;
        p.chroma = *ch;
    }
    if (const auto v = obj.getBool("manual_lossless")) p.manual_lossless = *v;
    if (const auto v = obj.getBool("keep_alpha"))      p.keep_alpha = *v;
    if (const auto v = obj.getBool("input_has_alpha")) p.input_has_alpha = *v;
    if (const auto v = obj.getStr("bg_color"))         p.bg_color = *v;
    if (const auto v = obj.getStr("metadata_mode")) {
        const auto mm = parseMetaMode(*v);
        if (!mm) return "unknown metadata_mode: " + *v;
        p.metadata_mode = *mm;
    }

    // AVIF
    if (const auto v = obj.getBool("avif_enable_qm"))            p.avif_enable_qm = *v;
    if (const auto v = obj.getInt("avif_qm_min"))                p.avif_qm_min = static_cast<uint8_t>(std::clamp(*v, 0, 15));
    if (const auto v = obj.getInt("avif_qm_max"))                p.avif_qm_max = static_cast<uint8_t>(std::clamp(*v, 0, 15));
    if (const auto v = obj.getInt("avif_sharpness"))             p.avif_sharpness = static_cast<uint8_t>(std::clamp(*v, 0, 7));
    if (const auto v = obj.getInt("avif_aq_mode"))               p.avif_aq_mode = static_cast<uint8_t>(std::clamp(*v, 0, 3));
    if (const auto v = obj.getInt("avif_deltaq_mode"))           p.avif_deltaq_mode = static_cast<uint8_t>(std::clamp(*v, 0, 3));
    if (const auto v = obj.getBool("avif_enable_chroma_deltaq")) p.avif_enable_chroma_deltaq = *v;
    if (const auto v = obj.getBool("avif_enable_cdef"))          p.avif_enable_cdef = *v;
    if (const auto v = obj.getBool("avif_enable_restoration"))   p.avif_enable_restoration = *v;
    if (const auto v = obj.getBool("avif_enable_palette"))       p.avif_enable_palette = *v;
    if (const auto v = obj.getBool("avif_enable_intrabc"))       p.avif_enable_intrabc = *v;
    if (const auto v = obj.getStr("avif_tune")) {
        const auto t = parseAvifTune(*v);
        if (!t) return "unknown avif_tune: " + *v;
        p.avif_tune = *t;
    }
    if (const auto v = obj.getStr("avif_tune_content")) {
        const auto tc = parseAvifTuneContent(*v);
        if (!tc) return "unknown avif_tune_content: " + *v;
        p.avif_tune_content = *tc;
    }
    if (const auto v = obj.getInt("avif_denoise_noise_level"))
        p.avif_denoise_noise_level = static_cast<uint8_t>(std::clamp(*v, 0, 50));

    // WebP
    if (const auto v = obj.getStr("webp_preset")) {
        const auto wp = parseWebpPreset(*v);
        if (!wp) return "unknown webp_preset: " + *v;
        p.webp_preset = *wp;
    }
    if (const auto v = obj.getInt("webp_quality"))           p.webp_quality = static_cast<uint8_t>(std::clamp(*v, 0, 100));
    if (const auto v = obj.getInt("webp_compression_level")) p.webp_compression_level = static_cast<uint8_t>(std::clamp(*v, 0, 6));

    // JPG
    if (const auto v = obj.getInt("jpg_qscale"))           p.jpg_qscale = static_cast<uint8_t>(std::clamp(*v, 2, 31));
    if (const auto v = obj.getBool("jpg_huffman_optimal")) p.jpg_huffman_optimal = *v;
    if (obj.isNull("jpg_qmin")) p.jpg_qmin = std::nullopt;
    else if (const auto v = obj.getInt("jpg_qmin")) p.jpg_qmin = static_cast<uint8_t>(std::clamp(*v, 2, 31));
    if (obj.isNull("jpg_qmax")) p.jpg_qmax = std::nullopt;
    else if (const auto v = obj.getInt("jpg_qmax")) p.jpg_qmax = static_cast<uint8_t>(std::clamp(*v, 2, 31));
    if (const auto v = obj.getStr("jpg_mbd")) {
        const auto m = parseJpgMbd(*v);
        if (!m) return "unknown jpg_mbd: " + *v;
        p.jpg_mbd = *m;
    }

    // PNG
    if (const auto v = obj.getInt("png_compression_level")) p.png_compression_level = static_cast<uint8_t>(std::clamp(*v, 0, 9));
    if (const auto v = obj.getStr("png_pred")) {
        const auto pd = parsePngPred(*v);
        if (!pd) return "unknown png_pred: " + *v;
        p.png_pred = *pd;
    }
    if (const auto v = obj.getStr("png_pix_fmt")) {
        const auto pf = parsePngPixFmt(*v);
        if (!pf) return "unknown png_pix_fmt: " + *v;
        p.png_pix_fmt = *pf;
    }
    if (const auto v = obj.getU32("png_dpi"))                  p.png_dpi = *v;
    if (const auto v = obj.getBool("png_use_palette"))         p.png_use_palette = *v;
    if (const auto v = obj.getBool("png_reserve_transparent")) p.png_reserve_transparent = *v;
    if (const auto v = obj.getInt("png_palette_max_colors"))   p.png_palette_max_colors = static_cast<uint16_t>(std::clamp(*v, 2, 256));
    if (const auto v = obj.getStr("png_palette_dither")) {
        const auto d = parsePngDither(*v);
        if (!d) return "unknown png_palette_dither: " + *v;
        p.png_palette_dither = *d;
    }

    // HEIC
    if (const auto v = obj.getInt("heic_aq_mode"))                  p.heic_aq_mode = static_cast<uint8_t>(std::clamp(*v, 0, 4));
    if (const auto v = obj.getDouble("heic_aq_strength"))           p.heic_aq_strength = *v;
    if (const auto v = obj.getDouble("heic_psy_rd"))                p.heic_psy_rd = *v;
    if (const auto v = obj.getDouble("heic_psy_rdoq"))              p.heic_psy_rdoq = *v;
    if (const auto v = obj.getInt("heic_rdoq_level"))               p.heic_rdoq_level = static_cast<uint8_t>(std::clamp(*v, 0, 2));
    if (const auto v = obj.getInt("heic_deblock_alpha"))            p.heic_deblock_alpha = static_cast<int8_t>(std::clamp(*v, -6, 6));
    if (const auto v = obj.getInt("heic_deblock_beta"))             p.heic_deblock_beta = static_cast<int8_t>(std::clamp(*v, -6, 6));
    if (const auto v = obj.getBool("heic_sao"))                     p.heic_sao = *v;
    if (const auto v = obj.getBool("heic_strong_intra_smoothing"))  p.heic_strong_intra_smoothing = *v;
    if (const auto v = obj.getBool("heic_rect"))                    p.heic_rect = *v;
    if (const auto v = obj.getBool("heic_amp"))                     p.heic_amp = *v;
    if (const auto v = obj.getBool("heic_fast_intra"))              p.heic_fast_intra = *v;
    if (const auto v = obj.getBool("heic_tskip"))                   p.heic_tskip = *v;
    if (const auto v = obj.getBool("heic_tskip_fast"))              p.heic_tskip_fast = *v;
    if (const auto v = obj.getInt("heic_tu_intra_depth"))           p.heic_tu_intra_depth = static_cast<uint8_t>(std::clamp(*v, 1, 4));
    if (const auto v = obj.getU32("heic_colr_prim"))                p.heic_colr_prim = static_cast<uint16_t>(*v);
    if (const auto v = obj.getU32("heic_colr_trc"))                 p.heic_colr_trc = static_cast<uint16_t>(*v);
    if (const auto v = obj.getU32("heic_colr_matrix"))              p.heic_colr_matrix = static_cast<uint16_t>(*v);

    if (const auto v = obj.getStr("custom_params")) p.custom_params = *v;
    return {};
}

// === PHOTO HANDLERS ===

std::string handleResolvePreset(std::string_view payload) {
    JsonObj obj;
    if (!parseJsonObject(payload, obj)) return errorJson("invalid json payload");

    ph::PhotoParams p;
    if (const auto v = obj.getStr("codec")) {
        const auto c = parseCodec(*v);
        if (!c) return errorJson("unknown photo codec: " + *v);
        p.codec = *c;
    }
    const std::string preset_raw = obj.getStr("preset").value_or("signature");
    const auto pname = pr::parsePresetName(preset_raw);
    if (pname == pr::PresetName::None && !eqIgnoreCase(trimAscii(preset_raw), "none"))
        return errorJson("unknown photo preset: " + preset_raw);

    ph::applyPreset(p, pname);
    ph::normalize(p);

    JsonWriter w;
    w.boolean("ok", true);
    w.str("codec", ph::defaultExt(p.codec));
    w.str("preset", pr::toString(p.preset));
    w.boolean("is_custom", p.is_custom);
    w.boolean("is_lossless", ph::isLosslessEffective(p));
    w.str("scale_algo", ph::toString(p.scale_algo));
    w.str("chroma", chromaKey(p.chroma));
    w.str("metadata_mode", metaModeKey(p.metadata_mode));

    // AVIF
    w.boolean("avif_enable_qm", p.avif_enable_qm);
    w.intVal("avif_qm_min", p.avif_qm_min);
    w.intVal("avif_qm_max", p.avif_qm_max);
    w.intVal("avif_sharpness", p.avif_sharpness);
    w.intVal("avif_aq_mode", p.avif_aq_mode);
    w.intVal("avif_deltaq_mode", p.avif_deltaq_mode);
    w.boolean("avif_enable_chroma_deltaq", p.avif_enable_chroma_deltaq);
    w.boolean("avif_enable_cdef", p.avif_enable_cdef);
    w.boolean("avif_enable_restoration", p.avif_enable_restoration);
    w.boolean("avif_enable_palette", p.avif_enable_palette);
    w.boolean("avif_enable_intrabc", p.avif_enable_intrabc);
    w.str("avif_tune", pr::toString(p.avif_tune));
    w.str("avif_tune_content", pr::toString(p.avif_tune_content));
    w.intVal("avif_denoise_noise_level", p.avif_denoise_noise_level);

    // WebP
    w.str("webp_preset", pr::toString(p.webp_preset));
    w.intVal("webp_quality", p.webp_quality);
    w.intVal("webp_compression_level", p.webp_compression_level);

    // JPG
    w.intVal("jpg_qscale", p.jpg_qscale);
    w.boolean("jpg_huffman_optimal", p.jpg_huffman_optimal);
    w.str("jpg_mbd", ph::toString(p.jpg_mbd));

    // PNG
    w.intVal("png_compression_level", p.png_compression_level);
    w.str("png_pred", pr::toString(p.png_pred));
    w.str("png_pix_fmt", ph::toString(p.png_pix_fmt).value_or("auto"));
    w.intVal("png_dpi", p.png_dpi);
    w.boolean("png_use_palette", p.png_use_palette);
    w.boolean("png_reserve_transparent", p.png_reserve_transparent);
    w.intVal("png_palette_max_colors", p.png_palette_max_colors);
    w.str("png_palette_dither", ph::toString(p.png_palette_dither));

    // HEIC
    w.intVal("heic_aq_mode", p.heic_aq_mode);
    w.dbl("heic_aq_strength", p.heic_aq_strength);
    w.dbl("heic_psy_rd", p.heic_psy_rd);
    w.dbl("heic_psy_rdoq", p.heic_psy_rdoq);
    w.intVal("heic_rdoq_level", p.heic_rdoq_level);
    w.intVal("heic_deblock_alpha", p.heic_deblock_alpha);
    w.intVal("heic_deblock_beta", p.heic_deblock_beta);
    w.boolean("heic_sao", p.heic_sao);
    w.boolean("heic_strong_intra_smoothing", p.heic_strong_intra_smoothing);
    w.boolean("heic_rect", p.heic_rect);
    w.boolean("heic_amp", p.heic_amp);
    w.boolean("heic_fast_intra", p.heic_fast_intra);
    w.boolean("heic_tskip", p.heic_tskip);
    w.boolean("heic_tskip_fast", p.heic_tskip_fast);
    w.intVal("heic_tu_intra_depth", p.heic_tu_intra_depth);
    w.intVal("heic_colr_prim", p.heic_colr_prim);
    w.intVal("heic_colr_trc", p.heic_colr_trc);
    w.intVal("heic_colr_matrix", p.heic_colr_matrix);
    return w.finish();
}

std::string handleBuildCommand(std::string_view payload) {
    JsonObj obj;
    if (!parseJsonObject(payload, obj)) return errorJson("invalid json payload");

    ph::runner::BuildRequest req;
    if (const std::string err = applyPhotoJson(obj, req.params); !err.empty())
        return errorJson(err);
    req.input    = obj.getStr("input").value_or("");
    req.output   = obj.getStr("output").value_or("");
    req.temp_dir = obj.getStr("temp_dir").value_or("");

    const auto res = ph::runner::buildArgs(req);
    if (!res.ok()) return errorJson(res.error);

    JsonWriter w;
    w.boolean("ok", true);
    w.str("preset", pr::toString(req.params.preset));
    w.boolean("is_custom", req.params.is_custom);
    w.str("output_ext", res.output_ext);
    w.boolean("has_explicit_map", res.has_explicit_map);
    w.boolean("has_explicit_output", res.has_explicit_output);
    w.strArr("args", res.args);
    return w.finish();
}

std::string handleMuxHeic(std::string_view payload) {
    JsonObj obj;
    if (!parseJsonObject(payload, obj)) return errorJson("invalid json payload");

    const std::string color_path  = obj.getStr("color_path").value_or("");
    const std::string alpha_path  = obj.getStr("alpha_path").value_or("");
    const std::string output_path = obj.getStr("output_path").value_or("");
    if (color_path.empty() || output_path.empty())
        return errorJson("color_path dan output_path wajib diisi.");

    ph::heic::ColrNclx colr;
    if (const auto v = obj.getU32("primaries")) colr.primaries = static_cast<uint16_t>(*v);
    if (const auto v = obj.getU32("transfer"))  colr.transfer  = static_cast<uint16_t>(*v);
    if (const auto v = obj.getU32("matrix"))    colr.matrix    = static_cast<uint16_t>(*v);
    if (const auto v = obj.getBool("full_range")) colr.full_range = *v;

    const std::string err = ph::heic::muxHeicFiles(color_path, alpha_path, output_path, colr);
    if (!err.empty()) return errorJson(err);
    return R"({"ok":true})";
}

std::string routeAction(std::string_view action, std::string_view payload) {
    if (action == "ping") return R"({"ok":true,"backend":"aeroshi-photo-cpp20","status":"ready"})";
    if (action == "resolve_preset") return handleResolvePreset(payload);
    if (action == "build_command")  return handleBuildCommand(payload);
    if (action == "mux_heic")       return handleMuxHeic(payload);
    return errorJson("unknown photo action: " + std::string(action));
}

} // namespace

extern "C" JNIEXPORT jstring JNICALL
Java_com_scott_aeroshi_logics_AeroshiPhotoBridge_dispatch(
    JNIEnv* env,
    jobject /* thiz */,
    jstring jAction,
    jstring jPayload
) {
    try {
        const std::string response = routeAction(toStdString(env, jAction), toStdString(env, jPayload));
        return env->NewStringUTF(response.c_str());
    } catch (const std::exception& e) {
        return env->NewStringUTF(errorJson(e.what()).c_str());
    } catch (...) {
        return env->NewStringUTF(R"({"ok":false,"error":"unexpected native error"})");
    }
}
