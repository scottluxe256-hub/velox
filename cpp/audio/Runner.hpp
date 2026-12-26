#pragma once

#include "Params.hpp"

#include <algorithm>
#include <array>
#include <cmath>
#include <cstdint>
#include <optional>
#include <string>
#include <string_view>
#include <utility>
#include <vector>

namespace aeroshi::audio::runner {

struct BuildRequest {
    AudioParams params;
    std::string container_ext = "m4a";
};

struct BuildResult {
    std::vector<std::string> args;
    bool need_shortest = false;
    std::string error;
    bool ok() const { return error.empty(); }
};

inline void pushKV(std::vector<std::string>& a, std::string_view k, std::string v) {
    a.emplace_back(k);
    a.push_back(std::move(v));
}

inline std::string checkContainer(AudioCodec codec, std::string_view raw_ext) {
    std::string ext;
    for (char c : presets::trimAscii(raw_ext)) {
        if (c == '.' && ext.empty()) continue;
        ext.push_back(static_cast<char>(presets::toLowerAscii(static_cast<unsigned char>(c))));
    }
    if (ext == "webm" && codec != AudioCodec::Opus)
        return "Container .webm hanya mendukung audio libopus.";
    if ((ext == "mp4" || ext == "m4v" || ext == "m4a") && isPcm(codec))
        return "Audio PCM/WAV tidak didukung di .mp4/.m4a.";
    if (ext == "mov" && (codec == AudioCodec::Opus || codec == AudioCodec::Flac))
        return "Audio tersebut tidak didukung di container .mov.";
    if (ext == "mxf" && !isPcm(codec))
        return "Container .mxf memerlukan audio PCM.";
    if (ext == "wav" && !isPcm(codec))
        return "Container .wav hanya mendukung PCM.";
    if (ext == "flac" && codec != AudioCodec::Flac)
        return "Container .flac hanya mendukung audio flac.";
    if ((ext == "opus" || ext == "ogg") && codec != AudioCodec::Opus)
        return "Container .opus/.ogg hanya mendukung audio libopus.";
    if (ext == "ac3" && codec != AudioCodec::Ac3)
        return "Container .ac3 hanya mendukung audio ac3.";
    if (ext == "eac3" && codec != AudioCodec::Eac3)
        return "Container .eac3 hanya mendukung audio eac3.";
    return {};
}

inline uint32_t snapRate(uint32_t req, const uint32_t* allowed, size_t n, uint32_t fallback) {
    for (size_t i = 0; i < n; ++i) {
        if (allowed[i] == req) return req;
    }
    return fallback;
}

inline uint32_t resolveSampleRate(AudioCodec codec, uint32_t sr) {
    static constexpr uint32_t OPUS[]  = {8000, 12000, 16000, 24000, 48000};
    static constexpr uint32_t AC3[]   = {32000, 44100, 48000};
    static constexpr uint32_t HE[]    = {16000, 22050, 24000, 32000, 44100, 48000};
    static constexpr uint32_t XHE[]   = {8000, 12000, 16000, 22050, 24000, 32000, 44100, 48000};
    static constexpr uint32_t AAC[]   = {8000, 11025, 12000, 16000, 22050, 24000, 32000, 44100, 48000, 64000, 88200, 96000};

    switch (codec) {
        case AudioCodec::Opus:       return snapRate(sr, OPUS, std::size(OPUS), 48000);
        case AudioCodec::Ac3:
        case AudioCodec::Eac3:
        case AudioCodec::FdkAacHeV2: return snapRate(sr, AC3, std::size(AC3), 48000);
        case AudioCodec::FdkAacHe:   return snapRate(sr, HE, std::size(HE), 48000);
        case AudioCodec::FdkXheAac:  return snapRate(sr, XHE, std::size(XHE), 48000);
        case AudioCodec::FdkAac:
        case AudioCodec::Aac:        return snapRate(sr, AAC, std::size(AAC), 48000);
        default:                     return sr;
    }
}

inline std::optional<uint8_t> parseFdkVbr(std::string_view raw) {
    auto s = presets::trimAscii(raw);
    if (s.size() >= 3 && presets::eqIgnoreCase(s.substr(0, 3), "vbr")) s.remove_prefix(3);
    s = presets::trimAscii(s);
    if (s.size() == 1 && s[0] >= '1' && s[0] <= '5') return static_cast<uint8_t>(s[0] - '0');
    return std::nullopt;
}

inline std::string_view parseOpusVbr(std::string_view raw) {
    const auto s = presets::trimAscii(raw);
    if (presets::eqIgnoreCase(s, "off") || presets::eqIgnoreCase(s, "cbr") || s == "0") return "off";
    if (presets::eqIgnoreCase(s, "constrained") || presets::eqIgnoreCase(s, "cvbr")) return "constrained";
    return "on";
}

inline void pushEqFilters(std::vector<std::string>& out, const AudioParams& p, double nyquist, bool include_bass) {
    if (include_bass && std::abs(p.bass_gain_db) >= 0.05 && static_cast<double>(p.bass_freq_hz) < nyquist)
        out.push_back("lowshelf=f=" + std::to_string(p.bass_freq_hz) + ":g=" + fmtDouble(p.bass_gain_db, 1));
    if (std::abs(p.mud_gain_db) >= 0.05 && static_cast<double>(p.mud_freq_hz) < nyquist)
        out.push_back("equalizer=f=" + std::to_string(p.mud_freq_hz) + ":width_type=o:width=1.5:g=" + fmtDouble(p.mud_gain_db, 1));
    if (std::abs(p.presence_gain_db) >= 0.05 && static_cast<double>(p.presence_freq_hz) < nyquist)
        out.push_back("equalizer=f=" + std::to_string(p.presence_freq_hz) + ":width_type=o:width=1.6:g=" + fmtDouble(p.presence_gain_db, 1));
    if (std::abs(p.high_gain_db) >= 0.05 && static_cast<double>(p.high_freq_hz) < nyquist)
        out.push_back("highshelf=f=" + std::to_string(p.high_freq_hz) + ":g=" + fmtDouble(p.high_gain_db, 1));
}

inline std::string buildDjBranch(const AudioParams& p, double nyquist) {
    std::vector<std::string> low = {
        "lowpass=f=150",
        "pan=stereo|c0=0.68*c0+0.32*c1|c1=0.32*c0+0.68*c1"
    };
    if (std::abs(p.bass_gain_db) >= 0.05 && static_cast<double>(p.bass_freq_hz) < nyquist)
        low.push_back("lowshelf=f=" + std::to_string(p.bass_freq_hz) + ":g=" + fmtDouble(p.bass_gain_db, 1));
    low.push_back("equalizer=f=120:width_type=o:width=1.2:g=1.2");

    std::vector<std::string> high = {"highpass=f=150"};
    pushEqFilters(high, p, nyquist, false);
    if (p.stereo_enabled && p.stereo_width > 1.005)
        high.push_back("extrastereo=m=" + fmtDouble(p.stereo_width, 2));

    auto join = [](const std::vector<std::string>& v) {
        std::string s;
        for (size_t i = 0; i < v.size(); ++i) { if (i) s += ','; s += v[i]; }
        return s;
    };
    return "aformat=sample_fmts=fltp:channel_layouts=stereo,asplit=2[dj_l][dj_h];[dj_l]" +
           join(low) + "[dj_bf];[dj_h]" + join(high) + "[dj_wt];[dj_bf][dj_wt]amix=inputs=2:weights=1.08 1:normalize=0";
}

inline std::optional<std::string> buildReverb(presets::ReverbPreset rv, double mix, double nyquist) {
    if (rv == presets::ReverbPreset::Off || mix < 0.01) return std::nullopt;
    const uint32_t nyq = std::max<uint32_t>(1000, static_cast<uint32_t>(std::lround(nyquist)));
    const std::string m = fmtDouble(mix, 2);

    if (rv == presets::ReverbPreset::Subtle) {
        return "aformat=sample_fmts=fltp:channel_layouts=stereo,asplit=2[rv_d][rv_w];[rv_w]highpass=f=" +
               std::to_string(std::min<uint32_t>(250, nyq)) + ",lowpass=f=" +
               std::to_string(std::min<uint32_t>(9000, nyq)) +
               ",aecho=0.8:0.75:19|31:0.28|0.18[rv_o];[rv_d][rv_o]amix=inputs=2:weights=1 " + m + ":normalize=0";
    }
    if (rv == presets::ReverbPreset::Medium) {
        return "aformat=sample_fmts=fltp:channel_layouts=stereo,asplit=2[rv_d][rv_w];[rv_w]highpass=f=" +
               std::to_string(std::min<uint32_t>(300, nyq)) + ",lowpass=f=" +
               std::to_string(std::min<uint32_t>(10000, nyq)) + ",equalizer=f=" +
               std::to_string(std::min<uint32_t>(1600, nyq)) +
               ":width_type=o:width=1.8:g=-3.5,channelsplit=channel_layout=stereo[rv_wl][rv_wr];"
               "[rv_wl]aecho=0.82:0.84:17|31|47:0.42|0.34|0.24,aecho=0.84:0.86:83|167|271:0.52|0.40|0.28[rv_l];"
               "[rv_wr]aecho=0.82:0.84:19|37|53:0.42|0.34|0.24,aecho=0.84:0.86:89|179|283:0.52|0.40|0.28[rv_r];"
               "[rv_l][rv_r]amerge=inputs=2,aformat=sample_fmts=fltp:channel_layouts=stereo[rv_o];"
               "[rv_d][rv_o]amix=inputs=2:weights=1 " + m + ":normalize=0";
    }
    return "aformat=sample_fmts=fltp:channel_layouts=stereo,asplit=2[rv_d][rv_w];[rv_w]highpass=f=" +
           std::to_string(std::min<uint32_t>(350, nyq)) + ",lowpass=f=" +
           std::to_string(std::min<uint32_t>(12000, nyq)) + ",equalizer=f=" +
           std::to_string(std::min<uint32_t>(1600, nyq)) +
           ":width_type=o:width=2.0:g=-5.5,acompressor=threshold=0.12:ratio=4:attack=2:release=80,channelsplit=channel_layout=stereo[rv_wl][rv_wr];"
           "[rv_wl]aecho=0.81:0.83:11|19|29|37|47:0.50|0.44|0.38|0.32|0.26,aecho=0.85:0.88:71|149|241|353|487|643:0.66|0.58|0.50|0.42|0.33|0.25[rv_l];"
           "[rv_wr]aecho=0.81:0.83:13|23|31|41|53:0.50|0.44|0.38|0.32|0.26,aecho=0.85:0.88:79|157|251|367|499|653:0.66|0.58|0.50|0.42|0.33|0.25[rv_r];"
           "[rv_l][rv_r]amerge=inputs=2,aformat=sample_fmts=fltp:channel_layouts=stereo[rv_o];"
           "[rv_d][rv_o]amix=inputs=2:weights=1 " + m + ":normalize=0";
}

inline BuildResult buildArgs(const BuildRequest& req) {
    BuildResult res;
    AudioParams p = req.params;
    normalize(p);

    if (p.mode == AudioMode::Mute) { res.args.emplace_back("-an"); return res; }
    if (p.mode == AudioMode::Copy) { pushKV(res.args, "-c:a", "copy"); return res; }

    if (const std::string err = checkContainer(p.codec, req.container_ext); !err.empty()) {
        res.error = err;
        return res;
    }

    auto& a = res.args;
    pushKV(a, "-c:a", std::string(ffmpegEncoder(p.codec)));

    const auto pushFdkCutoffAndSignaling = [&]() {
        if (p.fdk_aac_cutoff == FdkCutoff::Standard16k) pushKV(a, "-cutoff", "16000");
        else if (p.fdk_aac_cutoff == FdkCutoff::Full20k) pushKV(a, "-cutoff", "20000");

        if (p.codec == AudioCodec::FdkAacHe || p.codec == AudioCodec::FdkAacHeV2) {
            if (p.fdk_aac_signaling == FdkSignaling::Implicit) pushKV(a, "-signaling", "implicit");
            else if (p.fdk_aac_signaling == FdkSignaling::ExplicitSbr) pushKV(a, "-signaling", "explicit_sbr");
        }
    };

    switch (p.codec) {
        case AudioCodec::FdkAac:
            pushKV(a, "-profile:a", "aac_low");
            pushKV(a, "-afterburner", p.fdk_afterburner ? "1" : "0");
            pushFdkCutoffAndSignaling();
            if (const auto vbr = parseFdkVbr(p.vbr_mode)) pushKV(a, "-vbr", std::to_string(*vbr));
            else pushKV(a, "-b:a", std::to_string(std::clamp<uint32_t>(p.bitrate_kbps.value_or(128), 32, 512)) + "k");
            break;
        case AudioCodec::FdkAacHe:
            pushKV(a, "-profile:a", "aac_he");
            pushKV(a, "-afterburner", p.fdk_afterburner ? "1" : "0");
            pushFdkCutoffAndSignaling();
            if (const auto vbr = parseFdkVbr(p.vbr_mode)) pushKV(a, "-vbr", std::to_string(*vbr));
            else pushKV(a, "-b:a", std::to_string(std::clamp<uint32_t>(p.bitrate_kbps.value_or(64), 24, 128)) + "k");
            break;
        case AudioCodec::FdkAacHeV2:
            pushKV(a, "-profile:a", "aac_he_v2");
            pushKV(a, "-afterburner", p.fdk_afterburner ? "1" : "0");
            pushFdkCutoffAndSignaling();
            if (const auto vbr = parseFdkVbr(p.vbr_mode)) pushKV(a, "-vbr", std::to_string(*vbr));
            else pushKV(a, "-b:a", std::to_string(std::clamp<uint32_t>(p.bitrate_kbps.value_or(32), 16, 64)) + "k");
            break;
        case AudioCodec::FdkXheAac:
            pushKV(a, "-b:a", std::to_string(std::clamp<uint32_t>(p.bitrate_kbps.value_or(64), 12, 512)) + "k");
            break;
        case AudioCodec::Aac:
            pushKV(a, "-b:a", std::to_string(std::clamp<uint32_t>(p.bitrate_kbps.value_or(128), 32, 512)) + "k");
            break;
        case AudioCodec::Opus:
            pushKV(a, "-application", std::string(toString(p.opus_application)));
            pushKV(a, "-b:a", std::to_string(std::clamp<uint32_t>(p.bitrate_kbps.value_or(96), 12, 510)) + "k");
            pushKV(a, "-vbr", std::string(parseOpusVbr(p.vbr_mode)));
            pushKV(a, "-compression_level", std::to_string(p.opus_comp_level));
            if (p.opus_frame_ms > 0) pushKV(a, "-frame_duration", std::to_string(p.opus_frame_ms));
            break;
        case AudioCodec::Ac3:
        case AudioCodec::Eac3:
            pushKV(a, "-b:a", std::to_string(std::clamp<uint32_t>(p.bitrate_kbps.value_or(192), 64, 640)) + "k");
            break;
        case AudioCodec::Flac:
            pushKV(a, "-compression_level", std::to_string(p.flac_comp_level));
            if (p.bitexact) pushKV(a, "-flags", "+bitexact");
            break;
        case AudioCodec::PcmS16Le:
        case AudioCodec::PcmS24Le:
        case AudioCodec::PcmF32Le:
            if (p.bitexact) pushKV(a, "-flags", "+bitexact");
            break;
        case AudioCodec::Alac:
            break;
    }

    if (p.codec == AudioCodec::FdkAacHeV2 || p.channels > 0)
        pushKV(a, "-ac", std::to_string(p.codec == AudioCodec::FdkAacHeV2 ? 2 : p.channels));

    const uint32_t sr = resolveSampleRate(p.codec, p.sample_rate);
    pushKV(a, "-ar", std::to_string(sr));

    // === RANTAI FILTER 32-BIT FLOAT ===
    const double nyquist = static_cast<double>(sr) * 0.45;
    std::vector<std::string> dsp;

    if (p.speed_enabled && std::abs(p.speed_ratio - 1.0) >= 0.005) {
        if (p.keep_pitch) {
            dsp.push_back("atempo=" + fmtDouble(p.speed_ratio, 3));
        } else {
            const uint32_t scaled = std::max<uint32_t>(1000, static_cast<uint32_t>(std::lround(sr * p.speed_ratio)));
            dsp.push_back("asetrate=" + std::to_string(scaled));
            dsp.push_back(p.use_soxr
                ? "aresample=" + std::to_string(sr) + ":resampler=soxr:precision=28"
                : "aresample=" + std::to_string(sr));
        }
    }

    if (p.highpass_enabled)
        dsp.push_back("highpass=f=" + std::to_string(std::min<uint32_t>(p.highpass_freq_hz, std::max<uint32_t>(20, static_cast<uint32_t>(nyquist)))));
    if (p.lowpass_enabled && static_cast<double>(p.lowpass_freq_hz) < nyquist)
        dsp.push_back("lowpass=f=" + std::to_string(p.lowpass_freq_hz));

    if (p.dj_bass_split) {
        dsp.push_back(buildDjBranch(p, nyquist));
    } else {
        pushEqFilters(dsp, p, nyquist, true);
        if (p.stereo_enabled && p.stereo_width > 1.005) {
            dsp.push_back("aformat=sample_fmts=fltp:channel_layouts=stereo");
            dsp.push_back("extrastereo=m=" + fmtDouble(p.stereo_width, 2));
        }
    }

    if (p.reverb_enabled) {
        if (const auto rv = buildReverb(p.reverb_preset, p.reverb_mix, nyquist)) dsp.push_back(*rv);
    }

    if (p.normalize_mode == presets::NormalizeMode::Dynamic)
        dsp.push_back("dynaudnorm=f=150:g=15:p=0.95");
    else if (p.normalize_mode == presets::NormalizeMode::Headset)
        dsp.push_back("loudnorm=I=-16:TP=-1.5:LRA=11");
    else if (p.normalize_mode == presets::NormalizeMode::Social)
        dsp.push_back("loudnorm=I=-14:TP=-1.0:LRA=11");

    if (p.limiter_enabled) {
        dsp.push_back(p.limiter_profile == presets::LimiterProfile::Smooth
            ? "alimiter=limit=0.98:attack=7:release=100"
            : "alimiter=limit=0.98:attack=5:release=60");
    }

    std::vector<std::string> af;
    if (!dsp.empty() || p.use_soxr) af.push_back("aformat=sample_fmts=fltp");
    if (p.use_soxr) af.push_back("aresample=" + std::to_string(sr) + ":resampler=soxr:precision=28");
    else if (!dsp.empty()) af.push_back("aresample=" + std::to_string(sr));
    af.insert(af.end(), dsp.begin(), dsp.end());

    if (p.pad_audio_to_video) {
        if (p.duration_ms && *p.duration_ms > 0)
            af.push_back("apad=whole_dur=" + fmtDouble(static_cast<double>(*p.duration_ms) / 1000.0, 3));
        else { af.push_back("apad"); res.need_shortest = true; }
    }

    if (!af.empty()) {
        std::string chain;
        for (size_t i = 0; i < af.size(); ++i) { if (i) chain += ','; chain += af[i]; }
        pushKV(a, "-af", std::move(chain));
    }
    return res;
}

} // namespace aeroshi::audio::runner
