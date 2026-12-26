#include <jni.h>

#include "video/Runner.hpp"

#include <algorithm>
#include <cmath>
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <exception>
#include <limits>
#include <optional>
#include <string>
#include <string_view>
#include <utility>
#include <vector>

namespace {

using aeroshi::presets::eqIgnoreCase;
using aeroshi::presets::trimAscii;

// === JNI & JSON ESCAPE ===

std::string toStdString(JNIEnv* env, jstring jstr) {
    if (!jstr) return {};
    const char* raw = env->GetStringUTFChars(jstr, nullptr);
    if (!raw) return {};
    std::string out(raw);
    env->ReleaseStringUTFChars(jstr, raw);
    return out;
}

std::string escapeJson(std::string_view s) {
    std::string out;
    out.reserve(s.size());
    for (unsigned char c : s) {
        switch (c) {
            case '"':  out += "\\\""; break;
            case '\\': out += "\\\\"; break;
            case '\b': out += "\\b";  break;
            case '\f': out += "\\f";  break;
            case '\n': out += "\\n";  break;
            case '\r': out += "\\r";  break;
            case '\t': out += "\\t";  break;
            default:
                if (c < 0x20) {
                    char buf[8];
                    std::snprintf(buf, sizeof(buf), "\\u%04x", c);
                    out += buf;
                } else {
                    out.push_back(static_cast<char>(c));
                }
                break;
        }
    }
    return out;
}

std::string errorJson(std::string_view msg) {
    return "{\"ok\":false,\"error\":\"" + escapeJson(msg) + "\"}";
}

// === MINI JSON PARSER (ZERO DEPENDENCY, BISA DIPAKAI ULANG BUAT AUDIO & PHOTO) ===

struct JsonVal {
    enum class Type { Null, Bool, Number, String, Other };
    Type type = Type::Null;
    bool bool_val = false;
    double num_val = 0.0;
    std::string str_val;
};

struct JsonObj {
    std::vector<std::pair<std::string, JsonVal>> items;

    const JsonVal* find(std::string_view key) const {
        for (const auto& [k, v] : items) {
            if (k == key) return &v;
        }
        return nullptr;
    }

    bool isNull(std::string_view key) const {
        const JsonVal* v = find(key);
        return v && v->type == JsonVal::Type::Null;
    }

    std::optional<std::string> getStr(std::string_view key) const {
        const JsonVal* v = find(key);
        if (!v || v->type != JsonVal::Type::String) return std::nullopt;
        return v->str_val;
    }

    std::optional<bool> getBool(std::string_view key) const {
        const JsonVal* v = find(key);
        if (!v || v->type != JsonVal::Type::Bool) return std::nullopt;
        return v->bool_val;
    }

    std::optional<double> getDouble(std::string_view key) const {
        const JsonVal* v = find(key);
        if (!v || v->type != JsonVal::Type::Number || !std::isfinite(v->num_val)) {
            return std::nullopt;
        }
        return v->num_val;
    }

    std::optional<int> getInt(std::string_view key) const {
        const auto d = getDouble(key);
        if (!d) return std::nullopt;
        const double r = std::round(*d);
        if (r < static_cast<double>(std::numeric_limits<int>::min()) ||
            r > static_cast<double>(std::numeric_limits<int>::max())) {
            return std::nullopt;
        }
        return static_cast<int>(r);
    }

    std::optional<uint32_t> getU32(std::string_view key) const {
        const auto d = getDouble(key);
        if (!d) return std::nullopt;
        const double r = std::round(*d);
        if (r < 0.0 || r > static_cast<double>(std::numeric_limits<uint32_t>::max())) {
            return std::nullopt;
        }
        return static_cast<uint32_t>(r);
    }

    void set(std::string key, JsonVal val) {
        for (auto& [k, v] : items) {
            if (k == key) { v = std::move(val); return; }
        }
        items.emplace_back(std::move(key), std::move(val));
    }
};

void skipWs(std::string_view s, size_t& i) {
    while (i < s.size() && (s[i] == ' ' || s[i] == '\t' || s[i] == '\r' || s[i] == '\n')) ++i;
}

bool parseHex4(std::string_view s, size_t& i, uint32_t& out) {
    if (i + 4 > s.size()) return false;
    out = 0;
    for (size_t k = 0; k < 4; ++k) {
        const char c = s[i + k];
        uint32_t d = 0;
        if (c >= '0' && c <= '9') d = static_cast<uint32_t>(c - '0');
        else if (c >= 'a' && c <= 'f') d = static_cast<uint32_t>(10 + c - 'a');
        else if (c >= 'A' && c <= 'F') d = static_cast<uint32_t>(10 + c - 'A');
        else return false;
        out = (out << 4) | d;
    }
    i += 4;
    return true;
}

void appendUtf8(std::string& out, uint32_t cp) {
    if (cp <= 0x7F) {
        out.push_back(static_cast<char>(cp));
    } else if (cp <= 0x7FF) {
        out.push_back(static_cast<char>(0xC0 | (cp >> 6)));
        out.push_back(static_cast<char>(0x80 | (cp & 0x3F)));
    } else if (cp <= 0xFFFF) {
        out.push_back(static_cast<char>(0xE0 | (cp >> 12)));
        out.push_back(static_cast<char>(0x80 | ((cp >> 6) & 0x3F)));
        out.push_back(static_cast<char>(0x80 | (cp & 0x3F)));
    } else if (cp <= 0x10FFFF) {
        out.push_back(static_cast<char>(0xF0 | (cp >> 18)));
        out.push_back(static_cast<char>(0x80 | ((cp >> 12) & 0x3F)));
        out.push_back(static_cast<char>(0x80 | ((cp >> 6) & 0x3F)));
        out.push_back(static_cast<char>(0x80 | (cp & 0x3F)));
    }
}

bool parseJsonString(std::string_view s, size_t& i, std::string& out) {
    if (i >= s.size() || s[i] != '"') return false;
    ++i;
    out.clear();
    while (i < s.size()) {
        const char c = s[i++];
        if (c == '"') return true;
        if (c != '\\') { out.push_back(c); continue; }
        if (i >= s.size()) return false;
        const char esc = s[i++];
        switch (esc) {
            case '"':  out.push_back('"');  break;
            case '\\': out.push_back('\\'); break;
            case '/':  out.push_back('/');  break;
            case 'b':  out.push_back('\b'); break;
            case 'f':  out.push_back('\f'); break;
            case 'n':  out.push_back('\n'); break;
            case 'r':  out.push_back('\r'); break;
            case 't':  out.push_back('\t'); break;
            case 'u': {
                uint32_t cp = 0;
                if (!parseHex4(s, i, cp)) return false;
                if (cp >= 0xD800 && cp <= 0xDBFF &&
                    i + 2 <= s.size() && s[i] == '\\' && s[i + 1] == 'u') {
                    const size_t save = i;
                    i += 2;
                    uint32_t lo = 0;
                    if (parseHex4(s, i, lo) && lo >= 0xDC00 && lo <= 0xDFFF) {
                        cp = 0x10000 + (((cp - 0xD800) << 10) | (lo - 0xDC00));
                    } else {
                        i = save;
                        cp = 0xFFFD;
                    }
                } else if (cp >= 0xD800 && cp <= 0xDFFF) {
                    cp = 0xFFFD;
                }
                appendUtf8(out, cp);
                break;
            }
            default:
                return false;
        }
    }
    return false;
}

bool parseJsonNumber(std::string_view s, size_t& i, double& out) {
    const size_t start = i;
    while (i < s.size()) {
        const char c = s[i];
        if ((c >= '0' && c <= '9') || c == '-' || c == '+' || c == '.' || c == 'e' || c == 'E') {
            ++i;
        } else {
            break;
        }
    }
    if (i == start || s[start] == '+') return false;
    const std::string tok(s.substr(start, i - start));
    char* endp = nullptr;
    const double v = std::strtod(tok.c_str(), &endp);
    if (endp != tok.c_str() + tok.size() || !std::isfinite(v)) return false;
    out = v;
    return true;
}

bool skipJsonValue(std::string_view s, size_t& i, int depth) {
    if (depth > 32) return false;
    skipWs(s, i);
    if (i >= s.size()) return false;
    const char c = s[i];
    if (c == '"') { std::string dummy; return parseJsonString(s, i, dummy); }
    if (c == '{' || c == '[') {
        const char close = (c == '{') ? '}' : ']';
        ++i;
        skipWs(s, i);
        if (i < s.size() && s[i] == close) { ++i; return true; }
        while (i < s.size()) {
            if (c == '{') {
                skipWs(s, i);
                std::string k;
                if (!parseJsonString(s, i, k)) return false;
                skipWs(s, i);
                if (i >= s.size() || s[i] != ':') return false;
                ++i;
            }
            if (!skipJsonValue(s, i, depth + 1)) return false;
            skipWs(s, i);
            if (i >= s.size()) return false;
            if (s[i] == close) { ++i; return true; }
            if (s[i] != ',') return false;
            ++i;
        }
        return false;
    }
    if (s.substr(i, 4) == "true")  { i += 4; return true; }
    if (s.substr(i, 5) == "false") { i += 5; return true; }
    if (s.substr(i, 4) == "null")  { i += 4; return true; }
    double dummy = 0.0;
    return parseJsonNumber(s, i, dummy);
}

bool parseJsonObject(std::string_view raw, JsonObj& obj) {
    const std::string_view s = trimAscii(raw);
    if (s.empty()) return true;
    size_t i = 0;
    if (s[i] != '{') return false;
    ++i;
    skipWs(s, i);
    if (i < s.size() && s[i] == '}') {
        ++i;
        skipWs(s, i);
        return i == s.size();
    }
    while (i < s.size()) {
        skipWs(s, i);
        std::string key;
        if (!parseJsonString(s, i, key)) return false;
        skipWs(s, i);
        if (i >= s.size() || s[i] != ':') return false;
        ++i;
        skipWs(s, i);
        if (i >= s.size()) return false;

        JsonVal val;
        if (s[i] == '"') {
            val.type = JsonVal::Type::String;
            if (!parseJsonString(s, i, val.str_val)) return false;
        } else if (s.substr(i, 4) == "true") {
            val.type = JsonVal::Type::Bool; val.bool_val = true; i += 4;
        } else if (s.substr(i, 5) == "false") {
            val.type = JsonVal::Type::Bool; val.bool_val = false; i += 5;
        } else if (s.substr(i, 4) == "null") {
            val.type = JsonVal::Type::Null; i += 4;
        } else if (s[i] == '{' || s[i] == '[') {
            val.type = JsonVal::Type::Other;
            if (!skipJsonValue(s, i, 1)) return false;
        } else {
            val.type = JsonVal::Type::Number;
            if (!parseJsonNumber(s, i, val.num_val)) return false;
        }
        obj.set(std::move(key), std::move(val));

        skipWs(s, i);
        if (i >= s.size()) return false;
        if (s[i] == '}') {
            ++i;
            skipWs(s, i);
            return i == s.size();
        }
        if (s[i] != ',') return false;
        ++i;
    }
    return false;
}

// === MINI JSON WRITER ===

struct JsonWriter {
    std::string out = "{";
    bool first = true;

    void key(std::string_view k) {
        if (!first) out += ',';
        first = false;
        out += '"';
        out += escapeJson(k);
        out += "\":";
    }
    void str(std::string_view k, std::string_view v) {
        key(k); out += '"'; out += escapeJson(v); out += '"';
    }
    void optStr(std::string_view k, const std::optional<std::string>& v) {
        if (v) str(k, *v); else { key(k); out += "null"; }
    }
    void optSv(std::string_view k, std::optional<std::string_view> v) {
        if (v) str(k, *v); else { key(k); out += "null"; }
    }
    void boolean(std::string_view k, bool v) { key(k); out += (v ? "true" : "false"); }
    void intVal(std::string_view k, int64_t v) { key(k); out += std::to_string(v); }
    void optInt(std::string_view k, std::optional<int64_t> v) {
        if (v) intVal(k, *v); else { key(k); out += "null"; }
    }
    void dbl(std::string_view k, double v) { key(k); out += aeroshi::fmtDouble(v); }
    void optDbl(std::string_view k, std::optional<double> v) {
        if (v) dbl(k, *v); else { key(k); out += "null"; }
    }
    void strArr(std::string_view k, const std::vector<std::string>& arr) {
        key(k); out += '[';
        for (size_t i = 0; i < arr.size(); ++i) {
            if (i > 0) out += ',';
            out += '"'; out += escapeJson(arr[i]); out += '"';
        }
        out += ']';
    }
    std::string finish() { out += '}'; return std::move(out); }
};

// === ENUM PARSER & FORMATTER (VIDEO) ===

std::optional<aeroshi::Codec> parseCodec(std::string_view raw) {
    const auto k = trimAscii(raw);
    if (eqIgnoreCase(k, "x264") || eqIgnoreCase(k, "libx264") || eqIgnoreCase(k, "h264"))
        return aeroshi::Codec::X264;
    if (eqIgnoreCase(k, "x265") || eqIgnoreCase(k, "libx265") || eqIgnoreCase(k, "h265") || eqIgnoreCase(k, "hevc"))
        return aeroshi::Codec::X265;
    if (eqIgnoreCase(k, "svt_av1") || eqIgnoreCase(k, "svtav1") || eqIgnoreCase(k, "svt-av1") ||
        eqIgnoreCase(k, "libsvtav1") || eqIgnoreCase(k, "av1"))
        return aeroshi::Codec::SvtAv1;
    if (eqIgnoreCase(k, "vp9") || eqIgnoreCase(k, "libvpx-vp9") || eqIgnoreCase(k, "libvpx_vp9"))
        return aeroshi::Codec::Vp9;
    if (eqIgnoreCase(k, "h264_mediacodec") || eqIgnoreCase(k, "h264mc"))
        return aeroshi::Codec::H264MediaCodec;
    if (eqIgnoreCase(k, "hevc_mediacodec") || eqIgnoreCase(k, "h265_mediacodec") || eqIgnoreCase(k, "hevcmc"))
        return aeroshi::Codec::HevcMediaCodec;
    return std::nullopt;
}

std::string_view codecKey(aeroshi::Codec c) {
    switch (c) {
        case aeroshi::Codec::X264:           return "x264";
        case aeroshi::Codec::X265:           return "x265";
        case aeroshi::Codec::SvtAv1:         return "svt_av1";
        case aeroshi::Codec::Vp9:            return "vp9";
        case aeroshi::Codec::H264MediaCodec: return "h264_mediacodec";
        case aeroshi::Codec::HevcMediaCodec: return "hevc_mediacodec";
    }
    return "x265";
}

std::optional<aeroshi::ColorSpace> parseColorSpace(std::string_view raw) {
    const auto k = trimAscii(raw);
    if (eqIgnoreCase(k, "keep")) return aeroshi::ColorSpace::Keep;
    if (eqIgnoreCase(k, "bt709") || eqIgnoreCase(k, "bt.709")) return aeroshi::ColorSpace::Bt709;
    if (eqIgnoreCase(k, "bt601_ntsc") || eqIgnoreCase(k, "bt601ntsc") || eqIgnoreCase(k, "smpte170m"))
        return aeroshi::ColorSpace::Bt601Ntsc;
    if (eqIgnoreCase(k, "bt601_pal") || eqIgnoreCase(k, "bt601pal") || eqIgnoreCase(k, "bt470bg"))
        return aeroshi::ColorSpace::Bt601Pal;
    if (eqIgnoreCase(k, "bt2020") || eqIgnoreCase(k, "bt.2020")) return aeroshi::ColorSpace::Bt2020;
    return std::nullopt;
}

std::string_view colorSpaceKey(aeroshi::ColorSpace cs) {
    switch (cs) {
        case aeroshi::ColorSpace::Keep:      return "keep";
        case aeroshi::ColorSpace::Bt709:     return "bt709";
        case aeroshi::ColorSpace::Bt601Ntsc: return "bt601_ntsc";
        case aeroshi::ColorSpace::Bt601Pal:  return "bt601_pal";
        case aeroshi::ColorSpace::Bt2020:    return "bt2020";
    }
    return "keep";
}

std::optional<aeroshi::ColorRange> parseColorRange(std::string_view raw) {
    const auto k = trimAscii(raw);
    if (eqIgnoreCase(k, "keep")) return aeroshi::ColorRange::Keep;
    if (eqIgnoreCase(k, "limited") || eqIgnoreCase(k, "tv")) return aeroshi::ColorRange::Limited;
    if (eqIgnoreCase(k, "full") || eqIgnoreCase(k, "pc")) return aeroshi::ColorRange::Full;
    return std::nullopt;
}

std::string_view colorRangeKey(aeroshi::ColorRange r) {
    switch (r) {
        case aeroshi::ColorRange::Keep:    return "keep";
        case aeroshi::ColorRange::Limited: return "limited";
        case aeroshi::ColorRange::Full:    return "full";
    }
    return "keep";
}

std::optional<aeroshi::ScaleAlgo> parseScaleAlgo(std::string_view raw) {
    const auto k = trimAscii(raw);
    if (eqIgnoreCase(k, "spline"))   return aeroshi::ScaleAlgo::Spline;
    if (eqIgnoreCase(k, "lanczos"))  return aeroshi::ScaleAlgo::Lanczos;
    if (eqIgnoreCase(k, "bicubic"))  return aeroshi::ScaleAlgo::Bicubic;
    if (eqIgnoreCase(k, "bilinear")) return aeroshi::ScaleAlgo::Bilinear;
    if (eqIgnoreCase(k, "area"))     return aeroshi::ScaleAlgo::Area;
    if (eqIgnoreCase(k, "neighbor")) return aeroshi::ScaleAlgo::Neighbor;
    return std::nullopt;
}

std::optional<aeroshi::RateControl> parseRateControl(std::string_view raw) {
    const auto k = trimAscii(raw);
    if (eqIgnoreCase(k, "crf")) return aeroshi::RateControl::Crf;
    if (eqIgnoreCase(k, "vbr")) return aeroshi::RateControl::Vbr;
    if (eqIgnoreCase(k, "cbr")) return aeroshi::RateControl::Cbr;
    return std::nullopt;
}

std::optional<aeroshi::BitrateMode> parseBitrateMode(std::string_view raw) {
    const auto k = trimAscii(raw);
    if (eqIgnoreCase(k, "vbr")) return aeroshi::BitrateMode::Vbr;
    if (eqIgnoreCase(k, "cbr")) return aeroshi::BitrateMode::Cbr;
    return std::nullopt;
}

std::optional<aeroshi::Profile> parseProfile(std::string_view raw) {
    const auto k = trimAscii(raw);
    if (eqIgnoreCase(k, "auto"))     return aeroshi::Profile::Auto;
    if (eqIgnoreCase(k, "baseline")) return aeroshi::Profile::Baseline;
    if (eqIgnoreCase(k, "main"))     return aeroshi::Profile::Main;
    if (eqIgnoreCase(k, "high"))     return aeroshi::Profile::High;
    if (eqIgnoreCase(k, "high10"))   return aeroshi::Profile::High10;
    if (eqIgnoreCase(k, "main10"))   return aeroshi::Profile::Main10;
    if (k == "0" || eqIgnoreCase(k, "vp9_0")) return aeroshi::Profile::Vp9_0;
    if (k == "2" || eqIgnoreCase(k, "vp9_2")) return aeroshi::Profile::Vp9_2;
    return std::nullopt;
}

std::optional<aeroshi::presets::Me> parseMe(std::string_view raw) {
    const auto k = trimAscii(raw);
    if (eqIgnoreCase(k, "dia"))  return aeroshi::presets::Me::Dia;
    if (eqIgnoreCase(k, "hex"))  return aeroshi::presets::Me::Hex;
    if (eqIgnoreCase(k, "umh"))  return aeroshi::presets::Me::Umh;
    if (eqIgnoreCase(k, "esa"))  return aeroshi::presets::Me::Esa;
    if (eqIgnoreCase(k, "tesa")) return aeroshi::presets::Me::Tesa;
    if (eqIgnoreCase(k, "star")) return aeroshi::presets::Me::Star;
    if (eqIgnoreCase(k, "sea"))  return aeroshi::presets::Me::Sea;
    if (eqIgnoreCase(k, "full")) return aeroshi::presets::Me::Full;
    return std::nullopt;
}

std::optional<aeroshi::presets::Vp9Tune> parseVp9Tune(std::string_view raw) {
    const auto k = trimAscii(raw);
    if (eqIgnoreCase(k, "default")) return aeroshi::presets::Vp9Tune::Default;
    if (eqIgnoreCase(k, "screen"))  return aeroshi::presets::Vp9Tune::Screen;
    if (eqIgnoreCase(k, "film"))    return aeroshi::presets::Vp9Tune::Film;
    return std::nullopt;
}

std::optional<aeroshi::RdoqPreset> parseRdoqPreset(std::string_view raw) {
    const auto k = trimAscii(raw);
    if (eqIgnoreCase(k, "off_fast"))    return aeroshi::RdoqPreset::OffFast;
    if (eqIgnoreCase(k, "anime_clean")) return aeroshi::RdoqPreset::AnimeClean;
    if (eqIgnoreCase(k, "balanced"))    return aeroshi::RdoqPreset::Balanced;
    if (eqIgnoreCase(k, "film_detail")) return aeroshi::RdoqPreset::FilmDetail;
    if (eqIgnoreCase(k, "film_grain"))  return aeroshi::RdoqPreset::FilmGrain;
    if (eqIgnoreCase(k, "custom"))      return aeroshi::RdoqPreset::Custom;
    return std::nullopt;
}

std::string_view rdoqPresetKey(aeroshi::RdoqPreset rp) {
    switch (rp) {
        case aeroshi::RdoqPreset::OffFast:    return "off_fast";
        case aeroshi::RdoqPreset::AnimeClean: return "anime_clean";
        case aeroshi::RdoqPreset::Balanced:   return "balanced";
        case aeroshi::RdoqPreset::FilmDetail: return "film_detail";
        case aeroshi::RdoqPreset::FilmGrain:  return "film_grain";
        case aeroshi::RdoqPreset::Custom:     return "custom";
    }
    return "custom";
}

std::optional<uint32_t> extractFpsHint(const JsonObj& obj) {
    if (const auto f = aeroshi::filters::FpsRational::fromDouble(obj.getDouble("fps")))
        return f->num;
    if (const auto f = obj.getU32("target_fps"); f && *f > 0) return *f;
    if (const auto f = aeroshi::filters::FpsRational::fromDouble(obj.getDouble("source_fps")))
        return f->num;
    return std::nullopt;
}

// === VIDEO HANDLERS ===

std::string applyVideoJson(const JsonObj& obj, aeroshi::VideoParams& p) {
    if (const auto v = obj.getStr("codec")) {
        const auto c = parseCodec(*v);
        if (!c) return "unknown codec: " + *v;
        p.codec = *c;
    }

    if (const auto v = obj.getStr("preset")) {
        const auto name = aeroshi::presets::parsePresetName(*v);
        if (name == aeroshi::presets::PresetName::None && !eqIgnoreCase(trimAscii(*v), "none")) {
            return "unknown preset: " + *v;
        }
        aeroshi::applyPreset(p, name, extractFpsHint(obj));
    }

    if (const auto v = obj.getBool("is_custom")) p.is_custom = *v;

    if (const auto v = obj.getStr("color_space")) {
        const auto cs = parseColorSpace(*v);
        if (!cs) return "unknown color_space: " + *v;
        p.color_space = *cs;
    }
    if (const auto v = obj.getStr("color_range")) {
        const auto cr = parseColorRange(*v);
        if (!cr) return "unknown color_range: " + *v;
        p.color_range = *cr;
    }
    if (const auto v = obj.getStr("scale_algorithm")) {
        const auto sa = parseScaleAlgo(*v);
        if (!sa) return "unknown scale_algorithm: " + *v;
        p.scale_algorithm = *sa;
    }
    if (obj.isNull("gop_size")) p.gop_size = std::nullopt;
    else if (const auto v = obj.getU32("gop_size")) p.gop_size = *v;
    if (obj.isNull("keyint_min")) p.keyint_min = std::nullopt;
    else if (const auto v = obj.getU32("keyint_min")) p.keyint_min = *v;

    if (const auto v = obj.getBool("fix_cfr_setpts"))   p.fix_cfr_setpts = *v;
    if (const auto v = obj.getBool("use_minterpolate")) p.use_minterpolate = *v;
    if (const auto v = obj.getBool("tag_hvc1"))         p.tag_hvc1 = *v;

    if (const auto v = obj.getStr("rate_control")) {
        const auto rc = parseRateControl(*v);
        if (!rc) return "unknown rate_control: " + *v;
        p.rate_control = *rc;
    }
    if (const auto v = obj.getStr("bitrate_mode")) {
        const auto bm = parseBitrateMode(*v);
        if (!bm) return "unknown bitrate_mode: " + *v;
        p.bitrate_mode = *bm;
    }
    if (const auto v = obj.getStr("profile")) {
        const auto pr = parseProfile(*v);
        if (!pr) return "unknown profile: " + *v;
        p.profile = *pr;
    }

    if (const auto v = obj.getInt("aq_mode"))      p.aq_mode = *v;
    if (const auto v = obj.getDouble("aq_strength")) p.aq_strength = *v;

    if (obj.isNull("deblock_alpha") || obj.isNull("deblock_beta")) {
        p.deblock = std::nullopt;
    } else {
        const auto a = obj.getInt("deblock_alpha");
        const auto b = obj.getInt("deblock_beta");
        if (a || b) {
            auto db = p.deblock.value_or(aeroshi::presets::Deblock{0, 0});
            if (a) db.alpha = *a;
            if (b) db.beta = *b;
            p.deblock = db;
        }
    }

    if (obj.isNull("psy_rd")) p.psy_rd = std::nullopt;
    else if (const auto v = obj.getDouble("psy_rd")) p.psy_rd = *v;
    if (obj.isNull("psy_trellis")) p.psy_trellis = std::nullopt;
    else if (const auto v = obj.getDouble("psy_trellis")) p.psy_trellis = *v;

    if (const auto v = obj.getInt("ref_frames"))             p.ref_frames = *v;
    if (const auto v = obj.getInt("bframes"))                p.bframes = *v;
    if (const auto v = obj.getInt("rc_lookahead"))           p.rc_lookahead = *v;
    if (const auto v = obj.getBool("sao"))                   p.sao = *v;
    if (const auto v = obj.getBool("strong_intra_smoothing")) p.strong_intra_smoothing = *v;
    if (const auto v = obj.getBool("open_gop"))              p.open_gop = *v;
    if (const auto v = obj.getDouble("qcomp"))               p.qcomp = *v;
    if (const auto v = obj.getBool("mb_cu_tree"))            p.mb_cu_tree = *v;

    if (const auto v = obj.getStr("me")) {
        const auto m = parseMe(*v);
        if (!m) return "unknown me: " + *v;
        p.me = *m;
    }
    if (const auto v = obj.getInt("subme"))   p.subme = *v;
    if (const auto v = obj.getInt("merange")) p.merange = *v;

    if (obj.isNull("rdoq_preset")) {
        p.rdoq = std::nullopt;
    } else if (const auto v = obj.getStr("rdoq_preset")) {
        const auto rp = parseRdoqPreset(*v);
        if (!rp) return "unknown rdoq_preset: " + *v;
        if (*rp != aeroshi::RdoqPreset::Custom) p.rdoq = aeroshi::rdoqFromPreset(*rp);
    }
    if (obj.isNull("rdoq_level") || obj.isNull("psy_rdoq")) {
        p.rdoq = std::nullopt;
    } else {
        const auto lvl = obj.getInt("rdoq_level");
        const auto psy = obj.getDouble("psy_rdoq");
        if (lvl || psy) {
            auto r = p.rdoq.value_or(aeroshi::presets::Rdoq{0, 0.0});
            if (lvl) r.level = std::clamp(*lvl, 0, 2);
            if (psy) r.psy_rdoq = std::clamp(*psy, 0.0, 50.0);
            p.rdoq = r;
        }
    }

    if (const auto v = obj.getInt("svt_tune"))               p.svt_tune = *v;
    if (const auto v = obj.getInt("svt_lookahead"))          p.svt_lookahead = *v;
    if (const auto v = obj.getBool("enable_qm"))             p.enable_qm = *v;
    if (const auto v = obj.getInt("qm_min"))                 p.qm_min = *v;
    if (const auto v = obj.getInt("qm_max"))                 p.qm_max = *v;
    if (const auto v = obj.getInt("film_grain"))             p.film_grain = *v;
    if (const auto v = obj.getBool("film_grain_denoise"))    p.film_grain_denoise = *v;
    if (const auto v = obj.getBool("enable_variance_boost")) p.enable_variance_boost = *v;
    if (const auto v = obj.getInt("variance_boost_strength")) p.variance_boost_strength = *v;
    if (const auto v = obj.getInt("svt_sharpness"))          p.svt_sharpness = *v;

    if (const auto v = obj.getStr("vp9_tune_content")) {
        const auto t = parseVp9Tune(*v);
        if (!t) return "unknown vp9_tune_content: " + *v;
        p.vp9_tune_content = *t;
    }
    if (const auto v = obj.getInt("vp9_aq_mode"))   p.vp9_aq_mode = *v;
    if (const auto v = obj.getBool("auto_alt_ref")) p.auto_alt_ref = *v;

    if (const auto v = obj.getStr("custom_params")) p.custom_params = *v;
    if (const auto v = obj.getBool("is_hdr10"))     p.is_hdr10 = *v;
    if (const auto v = obj.getBool("is_alpha"))     p.is_alpha = *v;
    if (const auto v = obj.getBool("is_realtime"))  p.is_realtime = *v;
    return {};
}

std::string handleVideoResolvePreset(std::string_view payload) {
    JsonObj obj;
    if (!parseJsonObject(payload, obj)) return errorJson("invalid json payload");

    aeroshi::VideoParams p;
    if (const auto v = obj.getStr("codec")) {
        const auto c = parseCodec(*v);
        if (!c) return errorJson("unknown codec: " + *v);
        p.codec = *c;
    }
    const std::string preset_raw = obj.getStr("preset").value_or("signature");
    const auto pname = aeroshi::presets::parsePresetName(preset_raw);
    if (pname == aeroshi::presets::PresetName::None && !eqIgnoreCase(trimAscii(preset_raw), "none")) {
        return errorJson("unknown preset: " + preset_raw);
    }

    aeroshi::applyPreset(p, pname, extractFpsHint(obj));
    aeroshi::normalize(p);

    const auto rdoq_preset = aeroshi::matchRdoqPreset(p.rdoq);
    JsonWriter w;
    w.boolean("ok", true);
    w.str("codec", codecKey(p.codec));
    w.str("preset", aeroshi::presets::toString(p.preset));
    w.boolean("is_custom", p.is_custom);
    w.str("color_space", colorSpaceKey(p.color_space));
    w.str("color_range", colorRangeKey(p.color_range));
    w.str("scale_algorithm", aeroshi::toString(p.scale_algorithm));
    w.optInt("gop_size", p.gop_size ? std::optional<int64_t>(*p.gop_size) : std::nullopt);
    w.optInt("keyint_min", p.keyint_min ? std::optional<int64_t>(*p.keyint_min) : std::nullopt);
    w.boolean("fix_cfr_setpts", p.fix_cfr_setpts);
    w.boolean("use_minterpolate", p.use_minterpolate);
    w.boolean("tag_hvc1", p.tag_hvc1);
    w.str("rate_control", aeroshi::toString(p.rate_control));
    w.str("bitrate_mode", aeroshi::toString(p.bitrate_mode));
    w.str("profile", aeroshi::toString(p.profile).value_or("auto"));
    w.intVal("aq_mode", p.aq_mode);
    w.dbl("aq_strength", p.aq_strength);
    w.optInt("deblock_alpha", p.deblock ? std::optional<int64_t>(p.deblock->alpha) : std::nullopt);
    w.optInt("deblock_beta", p.deblock ? std::optional<int64_t>(p.deblock->beta) : std::nullopt);
    w.optDbl("psy_rd", p.psy_rd);
    w.optDbl("psy_trellis", p.psy_trellis);
    w.intVal("ref_frames", p.ref_frames);
    w.intVal("bframes", p.bframes);
    w.intVal("rc_lookahead", p.rc_lookahead);
    w.boolean("sao", p.sao);
    w.boolean("strong_intra_smoothing", p.strong_intra_smoothing);
    w.boolean("open_gop", p.open_gop);
    w.dbl("qcomp", p.qcomp);
    w.boolean("mb_cu_tree", p.mb_cu_tree);
    w.str("me", aeroshi::presets::toString(p.me));
    w.intVal("subme", p.subme);
    w.intVal("merange", p.merange);
    w.optSv("rdoq_preset", rdoq_preset ? std::optional<std::string_view>(rdoqPresetKey(*rdoq_preset)) : std::nullopt);
    w.optInt("rdoq_level", p.rdoq ? std::optional<int64_t>(p.rdoq->level) : std::nullopt);
    w.optDbl("psy_rdoq", p.rdoq ? std::optional<double>(p.rdoq->psy_rdoq) : std::nullopt);
    w.intVal("svt_tune", p.svt_tune);
    w.intVal("svt_lookahead", p.svt_lookahead);
    w.boolean("enable_qm", p.enable_qm);
    w.intVal("qm_min", p.qm_min);
    w.intVal("qm_max", p.qm_max);
    w.intVal("film_grain", p.film_grain);
    w.boolean("film_grain_denoise", p.film_grain_denoise);
    w.boolean("enable_variance_boost", p.enable_variance_boost);
    w.intVal("variance_boost_strength", p.variance_boost_strength);
    w.intVal("svt_sharpness", p.svt_sharpness);
    w.str("vp9_tune_content", aeroshi::presets::toString(p.vp9_tune_content));
    w.intVal("vp9_aq_mode", p.vp9_aq_mode);
    w.boolean("auto_alt_ref", p.auto_alt_ref);
    w.str("custom_params", p.custom_params);
    w.boolean("is_hdr10", p.is_hdr10);
    w.boolean("is_alpha", p.is_alpha);
    w.boolean("is_realtime", p.is_realtime);
    return w.finish();
}

std::string handleVideoBuildCommand(std::string_view payload) {
    JsonObj obj;
    if (!parseJsonObject(payload, obj)) return errorJson("invalid json payload");

    aeroshi::runner::BuildRequest req;
    if (const std::string err = applyVideoJson(obj, req.params); !err.empty()) {
        return errorJson(err);
    }

    req.filter.short_side = obj.getU32("short_side");
    req.filter.width      = obj.getU32("width");
    req.filter.height     = obj.getU32("height");
    req.filter.target_fps = obj.getU32("target_fps");
    req.filter.source_fps = obj.getDouble("source_fps");

    req.input        = obj.getStr("input").value_or("");
    req.output       = obj.getStr("output").value_or("");
    req.speed_preset = obj.getStr("speed_preset");
    req.crf          = obj.getDouble("crf");
    req.bitrate_kbps = obj.getInt("bitrate_kbps");
    req.maxrate_kbps = obj.getInt("maxrate_kbps");
    req.bufsize_kbps = obj.getInt("bufsize_kbps");
    req.pass_log     = obj.getStr("pass_log");
    req.width_hint   = obj.getU32("width_hint");
    if (const auto pn = obj.getInt("pass_num"); pn && (*pn == 1 || *pn == 2)) {
        req.pass_num = static_cast<uint8_t>(*pn);
    }

    const auto res = aeroshi::runner::buildArgs(req);
    if (!res.ok()) return errorJson(res.error);

    JsonWriter w;
    w.boolean("ok", true);
    w.str("preset", aeroshi::presets::toString(req.params.preset));
    w.boolean("is_custom", req.params.is_custom);
    w.strArr("args", res.args);
    w.str("preview", aeroshi::runner::formatArgsPreview(res.args));
    w.optStr("vf", res.filter_plan.vf);
    w.boolean("force_cfr", res.filter_plan.force_cfr);
    w.optStr("output_rate", res.filter_plan.output_rate);
    w.optInt("effective_fps", res.filter_plan.effective_fps
        ? std::optional<int64_t>(res.filter_plan.effective_fps->num)
        : std::nullopt);
    w.boolean("setpts_skipped_no_source_fps", res.filter_plan.setpts_skipped_no_source_fps);
    return w.finish();
}

// === ROUTING UTAMA ===

std::string routeAction(std::string_view action, std::string_view payload) {
    if (action == "ping") {
        return R"({"ok":true,"backend":"aeroshi-cpp20","status":"ready"})";
    }
    if (action == "video_resolve_preset") return handleVideoResolvePreset(payload);
    if (action == "video_build_command")  return handleVideoBuildCommand(payload);

    // Rute berikutnya tinggal ditambah di bawah:
    // if (action == "audio_resolve_preset") return handleAudioResolvePreset(payload);
    // if (action == "audio_build_command")  return handleAudioBuildCommand(payload);
    // if (action == "photo_resolve_preset") return handlePhotoResolvePreset(payload);
    // if (action == "photo_build_command")  return handlePhotoBuildCommand(payload);

    return errorJson("unknown action: " + std::string(action));
}

} // namespace

extern "C" JNIEXPORT jstring JNICALL
Java_com_scott_aeroshi_logics_AeroshiBridge_dispatch(
    JNIEnv* env,
    jobject /* thiz */,
    jstring jAction,
    jstring jPayload
) {
    try {
        const std::string action = toStdString(env, jAction);
        const std::string payload = toStdString(env, jPayload);
        const std::string response = routeAction(action, payload);
        return env->NewStringUTF(response.c_str());
    } catch (const std::exception& e) {
        const std::string err = errorJson(e.what());
        return env->NewStringUTF(err.c_str());
    } catch (...) {
        return env->NewStringUTF(R"({"ok":false,"error":"unexpected native error"})");
    }
}
