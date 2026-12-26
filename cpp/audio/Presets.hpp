#pragma once

#include <array>
#include <cstdint>
#include <string_view>

namespace aeroshi::audio::presets {

enum class PresetName {
    None, Signature, Enhanced, Slowed, Flow, Clear, Dj,
    Balanced, Bass, Vocal, Bright, Normalize, Custom
};

enum class LimiterProfile { Fast, Smooth };
enum class ReverbPreset { Off, Subtle, Medium, Deep };
enum class NormalizeMode { Off, Dynamic, Headset, Social }; // Dynamic=dynaudnorm, Headset=-16 LUFS, Social=-14 LUFS

struct AudioPreset {
    PresetName id;
    bool highpass_enabled;
    uint32_t highpass_freq_hz;
    uint32_t bass_freq_hz;
    double bass_gain_db;
    uint32_t mud_freq_hz;
    double mud_gain_db;
    uint32_t presence_freq_hz;
    double presence_gain_db;
    uint32_t high_freq_hz;
    double high_gain_db;
    bool stereo_enabled;
    double stereo_width;
    bool speed_enabled;
    double speed_ratio;
    bool keep_pitch;
    bool reverb_enabled;
    ReverbPreset reverb_preset;
    double reverb_mix;
    bool dj_bass_split;
    NormalizeMode normalize_mode;
    bool limiter_enabled;
    LimiterProfile limiter_profile;
};

// === 11 PRESET BAKU AUDIO AEROSHI ===
inline constexpr std::array<AudioPreset, 11> ALL_PRESETS {{
    { PresetName::Signature, false, 30, 100, 0.0, 300, -2.0, 2500, 1.5, 9000,  2.0, true,  1.32, false, 1.00, false, false, ReverbPreset::Off,    0.00, false, NormalizeMode::Off,     true, LimiterProfile::Fast },
    { PresetName::Enhanced,  true,  40, 120, 1.5, 300, -0.8, 1800, 2.1, 10000, 0.0, false, 1.15, false, 1.00, false, true,  ReverbPreset::Subtle, 0.12, false, NormalizeMode::Dynamic, true, LimiterProfile::Fast },
    { PresetName::Slowed,    false, 30, 100, 2.0, 250, -1.5, 2500, 0.0, 12000, 1.5, false, 1.15, true,  0.90, false, true,  ReverbPreset::Deep,   0.30, false, NormalizeMode::Off,     true, LimiterProfile::Smooth },
    { PresetName::Flow,      false, 30, 100, 2.0, 250, -1.5, 2500, 0.0, 12000, 1.5, true,  1.15, false, 1.00, false, false, ReverbPreset::Off,    0.00, false, NormalizeMode::Off,     true, LimiterProfile::Smooth },
    { PresetName::Clear,     true,  40, 100, 0.0, 300, -3.0, 4000, 2.0, 10000, 0.0, false, 1.15, false, 1.00, false, false, ReverbPreset::Off,    0.00, false, NormalizeMode::Off,     true, LimiterProfile::Fast },
    { PresetName::Dj,        false, 30,  68, 4.0, 300, -2.0, 2500, 1.5, 9000,  2.0, true,  1.45, false, 1.00, false, false, ReverbPreset::Off,    0.00, true,  NormalizeMode::Off,     true, LimiterProfile::Fast },
    { PresetName::Balanced,  true,  30, 100, 0.0, 280,  0.0, 2500, 0.0, 10000, 0.0, false, 1.15, false, 1.00, false, false, ReverbPreset::Off,    0.00, false, NormalizeMode::Off,     true, LimiterProfile::Fast },
    { PresetName::Bass,      true,  30,  95, 3.5, 300, -1.5, 2500, 0.0, 10000, 0.0, false, 1.15, false, 1.00, false, false, ReverbPreset::Off,    0.00, false, NormalizeMode::Off,     true, LimiterProfile::Fast },
    { PresetName::Vocal,     true,  80, 100, 0.0, 280, -2.5, 3000, 2.0, 10000, 0.0, false, 1.15, false, 1.00, false, false, ReverbPreset::Off,    0.00, false, NormalizeMode::Dynamic, true, LimiterProfile::Fast },
    { PresetName::Bright,    true,  40, 100, 0.0, 300, -2.0, 3200, 2.2, 9500,  3.0, true,  1.25, false, 1.00, false, false, ReverbPreset::Off,    0.00, false, NormalizeMode::Off,     true, LimiterProfile::Fast },
    { PresetName::Normalize, true,  30, 100, 0.0, 280,  0.0, 2500, 0.0, 10000, 0.0, false, 1.15, false, 1.00, false, false, ReverbPreset::Off,    0.00, false, NormalizeMode::Dynamic, true, LimiterProfile::Fast },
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
        case PresetName::Enhanced:  return "enhanced";
        case PresetName::Slowed:    return "slowed";
        case PresetName::Flow:      return "flow";
        case PresetName::Clear:     return "clear";
        case PresetName::Dj:        return "dj";
        case PresetName::Balanced:  return "balanced";
        case PresetName::Bass:      return "bass";
        case PresetName::Vocal:     return "vocal";
        case PresetName::Bright:    return "bright";
        case PresetName::Normalize: return "normalize";
        case PresetName::Custom:    return "custom";
    }
    return "none";
}

constexpr std::string_view toString(LimiterProfile p) {
    return (p == LimiterProfile::Smooth) ? "smooth" : "fast";
}

constexpr std::string_view toString(ReverbPreset r) {
    switch (r) {
        case ReverbPreset::Off:    return "off";
        case ReverbPreset::Subtle: return "subtle";
        case ReverbPreset::Medium: return "medium";
        case ReverbPreset::Deep:   return "deep";
    }
    return "off";
}

constexpr std::string_view toString(NormalizeMode m) {
    switch (m) {
        case NormalizeMode::Off:     return "off";
        case NormalizeMode::Dynamic: return "dynamic";
        case NormalizeMode::Headset: return "headset";
        case NormalizeMode::Social:  return "social";
    }
    return "off";
}

constexpr PresetName parsePresetName(std::string_view raw) {
    const auto k = trimAscii(raw);
    for (const auto& p : ALL_PRESETS) {
        if (eqIgnoreCase(k, toString(p.id))) return p.id;
    }
    if (eqIgnoreCase(k, "velox") || eqIgnoreCase(k, "velox_signature")) return PresetName::Signature;
    if (eqIgnoreCase(k, "pop") || eqIgnoreCase(k, "vocal_pop")) return PresetName::Enhanced;
    if (eqIgnoreCase(k, "slowed_reverb") || eqIgnoreCase(k, "chill") || eqIgnoreCase(k, "slow")) return PresetName::Slowed;
    if (eqIgnoreCase(k, "bdm") || eqIgnoreCase(k, "edm") || eqIgnoreCase(k, "the_nights")) return PresetName::Flow;
    if (eqIgnoreCase(k, "jernih") || eqIgnoreCase(k, "jernih_lega") || eqIgnoreCase(k, "clarity")) return PresetName::Clear;
    if (eqIgnoreCase(k, "bass_split") || eqIgnoreCase(k, "club")) return PresetName::Dj;
    if (eqIgnoreCase(k, "clean") || eqIgnoreCase(k, "natural")) return PresetName::Balanced;
    if (eqIgnoreCase(k, "bass_boost")) return PresetName::Bass;
    if (eqIgnoreCase(k, "podcast") || eqIgnoreCase(k, "voice")) return PresetName::Vocal;
    if (eqIgnoreCase(k, "jrock") || eqIgnoreCase(k, "rock")) return PresetName::Bright;
    if (eqIgnoreCase(k, "norm") || eqIgnoreCase(k, "sosmed")) return PresetName::Normalize;
    if (eqIgnoreCase(k, "custom") || eqIgnoreCase(k, "kustom") || eqIgnoreCase(k, "advanced")) return PresetName::Custom;
    return PresetName::None;
}

constexpr const AudioPreset* find(PresetName id) {
    for (const auto& p : ALL_PRESETS) {
        if (p.id == id) return &p;
    }
    return nullptr;
}

} // namespace aeroshi::audio::presets
