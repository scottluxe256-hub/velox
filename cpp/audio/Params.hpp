#pragma once

#include "Presets.hpp"

#include <algorithm>
#include <cmath>
#include <cstdint>
#include <cstdio>
#include <optional>
#include <string>
#include <string_view>

namespace aeroshi::audio {

enum class AudioMode { Encode, Copy, Mute };

enum class AudioCodec {
    FdkAac, FdkAacHe, FdkAacHeV2, FdkXheAac, Aac,
    Opus, Ac3, Eac3, Flac, Alac,
    PcmS16Le, PcmS24Le, PcmF32Le
};

enum class OpusApp { Audio, Voip, LowDelay };
enum class FdkCutoff { Auto, Standard16k, Full20k };
enum class FdkSignaling { Auto, Implicit, ExplicitSbr };

struct AudioParams {
    // [1] Mode, Codec & Output
    AudioMode mode = AudioMode::Encode;
    AudioCodec codec = AudioCodec::FdkAac;
    presets::PresetName preset = presets::PresetName::None;
    bool is_custom = false;

    uint32_t sample_rate = 48000;         // snap otomatis sesuai codec
    uint8_t channels = 0;                 // 0=original, 1=mono, 2=stereo (HE-AACv2 kunci 2)
    std::string vbr_mode;                 // FDK: "1".."5" / "cbr" | Opus: "on" / "constrained" / "off"
    std::optional<uint32_t> bitrate_kbps; // nullopt = default codec
    OpusApp opus_application = OpusApp::Audio;
    uint8_t flac_comp_level = 5;          // 0..12
    bool use_soxr = false;

    // [2] Tambahan Baru & Kunci Default Backend
    FdkCutoff fdk_aac_cutoff = FdkCutoff::Auto;
    FdkSignaling fdk_aac_signaling = FdkSignaling::Auto;
    bool fdk_afterburner = true;
    uint8_t opus_comp_level = 10;         // 0..10
    uint8_t opus_frame_ms = 20;           // ms
    bool bitexact = false;                // -flags +bitexact (khusus FLAC / WAV)
    bool pad_audio_to_video = false;
    std::optional<uint64_t> duration_ms;

    // [3] DSP & Efek (32-bit float fltp)
    bool highpass_enabled = false;
    uint32_t highpass_freq_hz = 30;       // 20..150
    bool lowpass_enabled = false;
    uint32_t lowpass_freq_hz = 16000;     // 8000..20000

    uint32_t bass_freq_hz = 100;          // 60..150
    double bass_gain_db = 0.0;            // -6.0..8.0
    uint32_t mud_freq_hz = 280;           // 200..400
    double mud_gain_db = 0.0;             // -6.0..3.0
    uint32_t presence_freq_hz = 2500;     // 1500..4500
    double presence_gain_db = 0.0;        // -4.0..5.0
    uint32_t high_freq_hz = 10000;        // 8000..14000
    double high_gain_db = 0.0;            // -4.0..6.0

    bool stereo_enabled = false;
    double stereo_width = 1.15;           // 1.00..1.60
    bool speed_enabled = false;
    double speed_ratio = 1.00;            // 0.75..1.25
    bool keep_pitch = false;              // ON=atempo, OFF=asetrate
    bool reverb_enabled = false;
    presets::ReverbPreset reverb_preset = presets::ReverbPreset::Off;
    double reverb_mix = 0.30;             // 0.00..0.50
    bool dj_bass_split = false;

    presets::NormalizeMode normalize_mode = presets::NormalizeMode::Off;
    bool limiter_enabled = true;
    presets::LimiterProfile limiter_profile = presets::LimiterProfile::Fast;
};

// === HELPER CODEC & FORMATTER ===

constexpr std::string_view ffmpegEncoder(AudioCodec c) {
    switch (c) {
        case AudioCodec::FdkAac:
        case AudioCodec::FdkAacHe:
        case AudioCodec::FdkAacHeV2: return "libfdk_aac";
        case AudioCodec::FdkXheAac:  return "libfdk_xhe_aac";
        case AudioCodec::Aac:        return "aac";
        case AudioCodec::Opus:       return "libopus";
        case AudioCodec::Ac3:        return "ac3";
        case AudioCodec::Eac3:       return "eac3";
        case AudioCodec::Flac:       return "flac";
        case AudioCodec::Alac:       return "alac";
        case AudioCodec::PcmS16Le:   return "pcm_s16le";
        case AudioCodec::PcmS24Le:   return "pcm_s24le";
        case AudioCodec::PcmF32Le:   return "pcm_f32le";
    }
    return "libfdk_aac";
}

constexpr bool isPcm(AudioCodec c) {
    return c == AudioCodec::PcmS16Le || c == AudioCodec::PcmS24Le || c == AudioCodec::PcmF32Le;
}

constexpr bool isLossless(AudioCodec c) {
    return c == AudioCodec::Flac || c == AudioCodec::Alac || isPcm(c);
}

constexpr std::string_view toString(OpusApp a) {
    switch (a) {
        case OpusApp::Audio:    return "audio";
        case OpusApp::Voip:     return "voip";
        case OpusApp::LowDelay: return "lowdelay";
    }
    return "audio";
}

constexpr std::string_view toString(FdkCutoff c) {
    switch (c) {
        case FdkCutoff::Auto:        return "auto";
        case FdkCutoff::Standard16k: return "standard_16k";
        case FdkCutoff::Full20k:     return "full_20k";
    }
    return "auto";
}

constexpr std::string_view toString(FdkSignaling s) {
    switch (s) {
        case FdkSignaling::Auto:        return "auto";
        case FdkSignaling::Implicit:    return "implicit";
        case FdkSignaling::ExplicitSbr: return "explicit_sbr";
    }
    return "auto";
}

inline std::string fmtDouble(double v, int prec = 2) {
    if (!std::isfinite(v) || std::abs(v) < 1e-9) v = 0.0;
    char buf[32];
    std::snprintf(buf, sizeof(buf), "%.*f", prec, v);
    std::string s(buf);
    while (s.size() > 1 && s.back() == '0' && s[s.size() - 2] != '.') s.pop_back();
    return s;
}

// === TERAPKAN PRESET & NORMALISASI BATAS ===

inline void applyPreset(AudioParams& p, presets::PresetName name) {
    const auto* pr = presets::find(name);
    p.preset = name;
    p.is_custom = (name == presets::PresetName::Custom);
    if (!pr) return;

    p.highpass_enabled = pr->highpass_enabled;
    p.highpass_freq_hz = pr->highpass_freq_hz;
    p.lowpass_enabled = false;
    p.bass_freq_hz = pr->bass_freq_hz;
    p.bass_gain_db = pr->bass_gain_db;
    p.mud_freq_hz = pr->mud_freq_hz;
    p.mud_gain_db = pr->mud_gain_db;
    p.presence_freq_hz = pr->presence_freq_hz;
    p.presence_gain_db = pr->presence_gain_db;
    p.high_freq_hz = pr->high_freq_hz;
    p.high_gain_db = pr->high_gain_db;
    p.stereo_enabled = pr->stereo_enabled;
    p.stereo_width = pr->stereo_width;
    p.speed_enabled = pr->speed_enabled;
    p.speed_ratio = pr->speed_ratio;
    p.keep_pitch = pr->keep_pitch;
    p.reverb_enabled = pr->reverb_enabled;
    p.reverb_preset = pr->reverb_preset;
    p.reverb_mix = pr->reverb_mix;
    p.dj_bass_split = pr->dj_bass_split;
    p.normalize_mode = pr->normalize_mode;
    p.limiter_enabled = pr->limiter_enabled;
    p.limiter_profile = pr->limiter_profile;
}

inline void normalize(AudioParams& p) {
    const auto finiteOr = [](double v, double fb) { return std::isfinite(v) ? v : fb; };

    if (p.sample_rate == 0) p.sample_rate = 48000;
    if (p.codec == AudioCodec::FdkAacHeV2) p.channels = 2;
    else if (p.channels > 2) p.channels = 2;

    p.flac_comp_level = std::min<uint8_t>(p.flac_comp_level, 12);
    p.opus_comp_level = std::min<uint8_t>(p.opus_comp_level, 10);

    p.highpass_freq_hz = std::clamp<uint32_t>(p.highpass_freq_hz, 20, 150);
    p.lowpass_freq_hz  = std::clamp<uint32_t>(p.lowpass_freq_hz, 8000, 20000);

    p.bass_freq_hz     = std::clamp<uint32_t>(p.bass_freq_hz, 60, 150);
    p.bass_gain_db     = std::clamp(finiteOr(p.bass_gain_db, 0.0), -6.0, 8.0);
    p.mud_freq_hz      = std::clamp<uint32_t>(p.mud_freq_hz, 200, 400);
    p.mud_gain_db      = std::clamp(finiteOr(p.mud_gain_db, 0.0), -6.0, 3.0);
    p.presence_freq_hz = std::clamp<uint32_t>(p.presence_freq_hz, 1500, 4500);
    p.presence_gain_db = std::clamp(finiteOr(p.presence_gain_db, 0.0), -4.0, 5.0);
    p.high_freq_hz     = std::clamp<uint32_t>(p.high_freq_hz, 8000, 14000);
    p.high_gain_db     = std::clamp(finiteOr(p.high_gain_db, 0.0), -4.0, 6.0);

    p.stereo_width = std::clamp(finiteOr(p.stereo_width, 1.15), 1.00, 1.60);
    p.speed_ratio  = std::clamp(finiteOr(p.speed_ratio, 1.00), 0.75, 1.25);
    p.reverb_mix   = std::clamp(finiteOr(p.reverb_mix, 0.30), 0.00, 0.50);
}

} // namespace aeroshi::audio
