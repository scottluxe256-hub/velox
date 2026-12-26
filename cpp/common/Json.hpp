#pragma once

#include <jni.h>

#include <cmath>
#include <cstdint>
#include <cstdio>
#include <cstdlib>
#include <limits>
#include <optional>
#include <string>
#include <string_view>
#include <utility>
#include <vector>

namespace aeroshi::common {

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

inline std::string fmtDouble(double v) {
    if (!std::isfinite(v) || std::abs(v) < 1e-9) v = 0.0;
    char buf[32];
    std::snprintf(buf, sizeof(buf), "%.2f", v);
    std::string s(buf);
    while (s.size() > 1 && s.back() == '0' && s[s.size() - 2] != '.') s.pop_back();
    return s;
}

// === JNI & JSON ESCAPE ===

inline std::string toStdString(JNIEnv* env, jstring jstr) {
    if (!jstr) return {};
    const char* raw = env->GetStringUTFChars(jstr, nullptr);
    if (!raw) return {};
    std::string out(raw);
    env->ReleaseStringUTFChars(jstr, raw);
    return out;
}

inline std::string escapeJson(std::string_view s) {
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

inline std::string errorJson(std::string_view msg) {
    return "{\"ok\":false,\"error\":\"" + escapeJson(msg) + "\"}";
}

// === MINI JSON PARSER ===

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
        if (!v || v->type != JsonVal::Type::Number || !std::isfinite(v->num_val))
            return std::nullopt;
        return v->num_val;
    }

    std::optional<int> getInt(std::string_view key) const {
        const auto d = getDouble(key);
        if (!d) return std::nullopt;
        const double r = std::round(*d);
        if (r < static_cast<double>(std::numeric_limits<int>::min()) ||
            r > static_cast<double>(std::numeric_limits<int>::max())) return std::nullopt;
        return static_cast<int>(r);
    }

    std::optional<uint32_t> getU32(std::string_view key) const {
        const auto d = getDouble(key);
        if (!d) return std::nullopt;
        const double r = std::round(*d);
        if (r < 0.0 || r > static_cast<double>(std::numeric_limits<uint32_t>::max()))
            return std::nullopt;
        return static_cast<uint32_t>(r);
    }

    void set(std::string key, JsonVal val) {
        for (auto& [k, v] : items) {
            if (k == key) { v = std::move(val); return; }
        }
        items.emplace_back(std::move(key), std::move(val));
    }
};

namespace detail {

inline void skipWs(std::string_view s, size_t& i) {
    while (i < s.size() && (s[i] == ' ' || s[i] == '\t' || s[i] == '\r' || s[i] == '\n')) ++i;
}

inline bool parseHex4(std::string_view s, size_t& i, uint32_t& out) {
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

inline void appendUtf8(std::string& out, uint32_t cp) {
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

inline bool parseJsonString(std::string_view s, size_t& i, std::string& out) {
    if (i >= s.size() || s[i] != '"') return false;
    ++i;
    out.clear();
    while (i < s.size()) {
        const char c = s[i++];
        if (c == '"') return true;
        if (c != '\\') { out.push_back(c); continue; }
        if (i >= s.size()) return false;
        switch (s[i++]) {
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
                    if (parseHex4(s, i, lo) && lo >= 0xDC00 && lo <= 0xDFFF)
                        cp = 0x10000 + (((cp - 0xD800) << 10) | (lo - 0xDC00));
                    else { i = save; cp = 0xFFFD; }
                } else if (cp >= 0xD800 && cp <= 0xDFFF) {
                    cp = 0xFFFD;
                }
                appendUtf8(out, cp);
                break;
            }
            default: return false;
        }
    }
    return false;
}

inline bool parseJsonNumber(std::string_view s, size_t& i, double& out) {
    const size_t start = i;
    while (i < s.size()) {
        const char c = s[i];
        if ((c >= '0' && c <= '9') || c == '-' || c == '+' || c == '.' || c == 'e' || c == 'E') ++i;
        else break;
    }
    if (i == start || s[start] == '+') return false;
    const std::string tok(s.substr(start, i - start));
    char* endp = nullptr;
    const double v = std::strtod(tok.c_str(), &endp);
    if (endp != tok.c_str() + tok.size() || !std::isfinite(v)) return false;
    out = v;
    return true;
}

inline bool skipJsonValue(std::string_view s, size_t& i, int depth) {
    if (depth > 32) return false;
    skipWs(s, i);
    if (i >= s.size()) return false;
    const char c = s[i];
    if (c == '"') { std::string d; return parseJsonString(s, i, d); }
    if (c == '{' || c == '[') {
        const char close = (c == '{') ? '}' : ']';
        ++i; skipWs(s, i);
        if (i < s.size() && s[i] == close) { ++i; return true; }
        while (i < s.size()) {
            if (c == '{') {
                skipWs(s, i); std::string k;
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
    double d = 0.0;
    return parseJsonNumber(s, i, d);
}

} // namespace detail

inline bool parseJsonObject(std::string_view raw, JsonObj& obj) {
    const std::string_view s = trimAscii(raw);
    if (s.empty()) return true;
    size_t i = 0;
    if (s[i] != '{') return false;
    ++i; detail::skipWs(s, i);
    if (i < s.size() && s[i] == '}') { ++i; detail::skipWs(s, i); return i == s.size(); }
    while (i < s.size()) {
        detail::skipWs(s, i);
        std::string key;
        if (!detail::parseJsonString(s, i, key)) return false;
        detail::skipWs(s, i);
        if (i >= s.size() || s[i] != ':') return false;
        ++i; detail::skipWs(s, i);
        if (i >= s.size()) return false;

        JsonVal val;
        if (s[i] == '"') {
            val.type = JsonVal::Type::String;
            if (!detail::parseJsonString(s, i, val.str_val)) return false;
        } else if (s.substr(i, 4) == "true")  { val.type = JsonVal::Type::Bool; val.bool_val = true;  i += 4; }
        else if (s.substr(i, 5) == "false")   { val.type = JsonVal::Type::Bool; val.bool_val = false; i += 5; }
        else if (s.substr(i, 4) == "null")    { val.type = JsonVal::Type::Null; i += 4; }
        else if (s[i] == '{' || s[i] == '[')  { val.type = JsonVal::Type::Other; if (!detail::skipJsonValue(s, i, 1)) return false; }
        else { val.type = JsonVal::Type::Number; if (!detail::parseJsonNumber(s, i, val.num_val)) return false; }
        obj.set(std::move(key), std::move(val));

        detail::skipWs(s, i);
        if (i >= s.size()) return false;
        if (s[i] == '}') { ++i; detail::skipWs(s, i); return i == s.size(); }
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
        out += '"'; out += escapeJson(k); out += "\":";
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
    void dbl(std::string_view k, double v) { key(k); out += fmtDouble(v); }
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

} // namespace aeroshi::common
