#include <jni.h>

#include "audio/Runner.hpp"
#include "common/Json.hpp"

#include <algorithm>
#include <cstdint>
#include <exception>
#include <optional>
#include <string>
#include <string_view>

namespace {

using namespace aeroshi::common;
namespace au = aeroshi::audio;
namespace pr = aeroshi::audio::presets;

std::optional<au::AudioMode> parseMode(std::string_view raw) {
    const auto k = trimAscii(raw);
    if (eqIgnoreCase(k, "encode") || eqIgnoreCase(k, "replace")) return au::AudioMode::Encode;
    if (eqIgnoreCase(k, "copy")) return au::AudioMode::Copy;
    if (eqIgnoreCase(k, "mute")) return au::AudioMode::Mute;
    return std::nullopt;
}

std::optional<au::AudioCodec> parseCodec(std::string_view raw) {
    const auto k = trimAscii(raw);
    if (eqIgnoreCase(k, "libfdk_aac") || eqIgnoreCase(k, "fdk_aac") || eqIgnoreCase(k, "aac_lc")) return au::AudioCodec::FdkAac;
    if (eqIgnoreCase(k, "libfdk_aac_he") || eqIgnoreCase(k, "fdk_aac_he") || eqIgnoreCase(k, "aac_he")) return au::AudioCodec::FdkAacHe;
    if (eqIgnoreCase(k, "libfdk_aac_hev2") || eqIgnoreCase(k, "fdk_aac_hev2") || eqIgnoreCase(k, "aac_he_v2")) return au::AudioCodec::FdkAacHeV2;
    if (eqIgnoreCase(k, "libfdk_xhe_aac") || eqIgnoreCase(k, "xhe_aac")) return au::AudioCodec::FdkXheAac;
    if (eqIgnoreCase(k, "aac")) return au::AudioCodec::Aac;
    if (eqIgnoreCase(k, "libopus") || eqIgnoreCase(k, "opus")) return au::AudioCodec::Opus;
    if (eqIgnoreCase(k, "ac3")) return au::AudioCodec::Ac3;
    if (eqIgnoreCase(k, "eac3") || eqIgnoreCase(k, "ec3")) return au::AudioCodec::Eac3;
    if (eqIgnoreCase(k, "flac")) return au::AudioCodec::Flac;
    if (eqIgnoreCase(k, "alac")) return au::AudioCodec::Alac;
    if (eqIgnoreCase(k, "pcm_s16le") || eqIgnoreCase(k, "pcm16") || eqIgnoreCase(k, "wav")) return au::AudioCodec::PcmS16Le;
    if (eqIgnoreCase(k, "pcm_s24le") || eqIgnoreCase(k, "pcm24") || eqIgnoreCase(k, "wav24")) return au::AudioCodec::PcmS24Le;
    if (eqIgnoreCase(k, "pcm_f32le") || eqIgnoreCase(k, "pcm32f") || eqIgnoreCase(k, "wav32f")) return au::AudioCodec::PcmF32Le;
    return std::nullopt;
}

std::optional<au::OpusApp> parseOpusApp(std::string_view raw) {
    const auto k = trimAscii(raw);
    if (eqIgnoreCase(k, "audio"))    return au::OpusApp::Audio;
    if (eqIgnoreCase(k, "voip"))     return au::OpusApp::Voip;
    if (eqIgnoreCase(k, "lowdelay")) return au::OpusApp::LowDelay;
    return std::nullopt;
}

std::optional<au::FdkCutoff> parseFdkCutoff(std::string_view raw) {
    const auto k = trimAscii(raw);
    if (eqIgnoreCase(k, "auto")) return au::FdkCutoff::Auto;
    if (eqIgnoreCase(k, "standard_16k") || eqIgnoreCase(k, "16k")) return au::FdkCutoff::Standard16k;
    if (eqIgnoreCase(k, "full_20k") || eqIgnoreCase(k, "20k")) return au::FdkCutoff::Full20k;
    return std::nullopt;
}

std::optional<au::FdkSignaling> parseFdkSignaling(std::string_view raw) {
    const auto k = trimAscii(raw);
    if (eqIgnoreCase(k, "auto")) return au::FdkSignaling::Auto;
    if (eqIgnoreCase(k, "implicit")) return au::FdkSignaling::Implicit;
    if (eqIgnoreCase(k, "explicit_sbr") || eqIgnoreCase(k, "explicit")) return au::FdkSignaling::ExplicitSbr;
    return std::nullopt;
}

std::optional<pr::ReverbPreset> parseReverb(std::string_view raw) {
    const auto k = trimAscii(raw);
    if (eqIgnoreCase(k, "off"))    return pr::ReverbPreset::Off;
    if (eqIgnoreCase(k, "subtle")) return pr::ReverbPreset::Subtle;
    if (eqIgnoreCase(k, "medium")) return pr::ReverbPreset::Medium;
    if (eqIgnoreCase(k, "deep"))   return pr::ReverbPreset::Deep;
    return std::nullopt;
}

std::optional<pr::NormalizeMode> parseNormalize(std::string_view raw) {
    const auto k = trimAscii(raw);
    if (eqIgnoreCase(k, "off"))     return pr::NormalizeMode::Off;
    if (eqIgnoreCase(k, "dynamic") || eqIgnoreCase(k, "dynaudnorm")) return pr::NormalizeMode::Dynamic;
    if (eqIgnoreCase(k, "headset") || eqIgnoreCase(k, "-16"))        return pr::NormalizeMode::Headset;
    if (eqIgnoreCase(k, "social")  || eqIgnoreCase(k, "sosmed") || eqIgnoreCase(k, "-14")) return pr::NormalizeMode::Social;
    return std::nullopt;
}

std::optional<pr::LimiterProfile> parseLimiter(std::string_view raw) {
    const auto k = trimAscii(raw);
    if (eqIgnoreCase(k, "fast"))   return pr::LimiterProfile::Fast;
    if (eqIgnoreCase(k, "smooth")) return pr::LimiterProfile::Smooth;
    return std::nullopt;
}

std::string applyAudioJson(const JsonObj& obj, au::AudioParams& p) {
    if (const auto v = obj.getStr("audio_mode")) {
        const auto m = parseMode(*v);
        if (!m) return "unknown audio_mode: " + *v;
        p.mode = *m;
    }
    if (const auto v = obj.getStr("audio_codec")) {
        const auto c = parseCodec(*v);
        if (!c) return "unknown audio_codec: " + *v;
        p.codec = *c;
    }
    if (const auto v = obj.getStr("preset")) {
        const auto name = pr::parsePresetName(*v);
        if (name == pr::PresetName::None && !eqIgnoreCase(trimAscii(*v), "none"))
            return "unknown audio preset: " + *v;
        au::applyPreset(p, name);
    }
    if (const auto v = obj.getBool("is_custom")) p.is_custom = *v;

    if (const auto v = obj.getU32("sample_rate")) p.sample_rate = *v;
    if (const auto v = obj.getInt("channels"))    p.channels = static_cast<uint8_t>(std::clamp(*v, 0, 2));
    if (const auto v = obj.getStr("vbr_mode"))    p.vbr_mode = *v;
    if (obj.isNull("bitrate_kbps")) p.bitrate_kbps = std::nullopt;
    else if (const auto v = obj.getU32("bitrate_kbps")) p.bitrate_kbps = *v;

    if (const auto v = obj.getStr("opus_application")) {
        if (const auto a = parseOpusApp(*v)) p.opus_application = *a;
        else return "unknown opus_application: " + *v;
    }
    if (const auto v = obj.getInt("flac_comp_level")) p.flac_comp_level = static_cast<uint8_t>(std::clamp(*v, 0, 12));
    if (const auto v = obj.getBool("use_soxr"))       p.use_soxr = *v;

    if (const auto v = obj.getStr("fdk_aac_cutoff")) {
        if (const auto c = parseFdkCutoff(*v)) p.fdk_aac_cutoff = *c;
        else return "unknown fdk_aac_cutoff: " + *v;
    }
    if (const auto v = obj.getStr("fdk_aac_signaling")) {
        if (const auto s = parseFdkSignaling(*v)) p.fdk_aac_signaling = *s;
        else return "unknown fdk_aac_signaling: " + *v;
    }
    if (const auto v = obj.getBool("fdk_afterburner"))    p.fdk_afterburner = *v;
    if (const auto v = obj.getInt("opus_comp_level"))     p.opus_comp_level = static_cast<uint8_t>(std::clamp(*v, 0, 10));
    if (const auto v = obj.getInt("opus_frame_ms"))       p.opus_frame_ms = static_cast<uint8_t>(std::clamp(*v, 0, 120));
    if (const auto v = obj.getBool("bitexact"))           p.bitexact = *v;
    if (const auto v = obj.getBool("pad_audio_to_video")) p.pad_audio_to_video = *v;
    if (const auto v = obj.getU32("duration_ms"))         p.duration_ms = static_cast<uint64_t>(*v);

    // DSP
    if (const auto v = obj.getBool("highpass_enabled"))   p.highpass_enabled = *v;
    if (const auto v = obj.getU32("highpass_freq_hz"))    p.highpass_freq_hz = *v;
    if (const auto v = obj.getBool("lowpass_enabled"))    p.lowpass_enabled = *v;
    if (const auto v = obj.getU32("lowpass_freq_hz"))     p.lowpass_freq_hz = *v;
    if (const auto v = obj.getU32("bass_freq_hz"))        p.bass_freq_hz = *v;
    if (const auto v = obj.getDouble("bass_gain_db"))     p.bass_gain_db = *v;
    if (const auto v = obj.getU32("mud_freq_hz"))         p.mud_freq_hz = *v;
    if (const auto v = obj.getDouble("mud_gain_db"))      p.mud_gain_db = *v;
    if (const auto v = obj.getU32("presence_freq_hz"))    p.presence_freq_hz = *v;
    if (const auto v = obj.getDouble("presence_gain_db")) p.presence_gain_db = *v;
    if (const auto v = obj.getU32("high_freq_hz"))        p.high_freq_hz = *v;
    if (const auto v = obj.getDouble("high_gain_db"))     p.high_gain_db = *v;

    if (const auto v = obj.getBool("stereo_enabled"))  p.stereo_enabled = *v;
    if (const auto v = obj.getDouble("stereo_width"))  p.stereo_width = *v;
    if (const auto v = obj.getBool("speed_enabled"))   p.speed_enabled = *v;
    if (const auto v = obj.getDouble("speed_ratio"))   p.speed_ratio = *v;
    if (const auto v = obj.getBool("keep_pitch"))      p.keep_pitch = *v;
    if (const auto v = obj.getBool("reverb_enabled"))  p.reverb_enabled = *v;
    if (const auto v = obj.getStr("reverb_preset")) {
        if (const auto r = parseReverb(*v)) p.reverb_preset = *r;
        else return "unknown reverb_preset: " + *v;
    }
    if (const auto v = obj.getDouble("reverb_mix"))    p.reverb_mix = *v;
    if (const auto v = obj.getBool("dj_bass_split"))   p.dj_bass_split = *v;

    if (const auto v = obj.getStr("normalize_mode")) {
        if (const auto n = parseNormalize(*v)) p.normalize_mode = *n;
        else return "unknown normalize_mode: " + *v;
    }
    if (const auto v = obj.getBool("limiter_enabled")) p.limiter_enabled = *v;
    if (const auto v = obj.getStr("limiter_profile")) {
        if (const auto l = parseLimiter(*v)) p.limiter_profile = *l;
        else return "unknown limiter_profile: " + *v;
    }
    return {};
}

std::string handleResolvePreset(std::string_view payload) {
    JsonObj obj;
    if (!parseJsonObject(payload, obj)) return errorJson("invalid json payload");
    au::AudioParams p;
    const std::string raw = obj.getStr("preset").value_or("signature");
    const auto pname = pr::parsePresetName(raw);
    if (pname == pr::PresetName::None && !eqIgnoreCase(trimAscii(raw), "none"))
        return errorJson("unknown audio preset: " + raw);

    au::applyPreset(p, pname);
    au::normalize(p);

    JsonWriter w;
    w.boolean("ok", true);
    w.str("preset", pr::toString(p.preset));
    w.boolean("is_custom", p.is_custom);
    w.boolean("highpass_enabled", p.highpass_enabled);
    w.intVal("highpass_freq_hz", p.highpass_freq_hz);
    w.intVal("bass_freq_hz", p.bass_freq_hz);     w.dbl("bass_gain_db", p.bass_gain_db);
    w.intVal("mud_freq_hz", p.mud_freq_hz);       w.dbl("mud_gain_db", p.mud_gain_db);
    w.intVal("presence_freq_hz", p.presence_freq_hz); w.dbl("presence_gain_db", p.presence_gain_db);
    w.intVal("high_freq_hz", p.high_freq_hz);     w.dbl("high_gain_db", p.high_gain_db);
    w.boolean("stereo_enabled", p.stereo_enabled); w.dbl("stereo_width", p.stereo_width);
    w.boolean("speed_enabled", p.speed_enabled);   w.dbl("speed_ratio", p.speed_ratio);
    w.boolean("keep_pitch", p.keep_pitch);
    w.boolean("reverb_enabled", p.reverb_enabled);
    w.str("reverb_preset", pr::toString(p.reverb_preset));
    w.dbl("reverb_mix", p.reverb_mix);
    w.boolean("dj_bass_split", p.dj_bass_split);
    w.str("normalize_mode", pr::toString(p.normalize_mode));
    w.boolean("limiter_enabled", p.limiter_enabled);
    w.str("limiter_profile", pr::toString(p.limiter_profile));
    return w.finish();
}

std::string handleBuildCommand(std::string_view payload) {
    JsonObj obj;
    if (!parseJsonObject(payload, obj)) return errorJson("invalid json payload");
    au::runner::BuildRequest req;
    if (const std::string err = applyAudioJson(obj, req.params); !err.empty())
        return errorJson(err);
    req.container_ext = obj.getStr("container_ext").value_or("m4a");

    const auto res = au::runner::buildArgs(req);
    if (!res.ok()) return errorJson(res.error);

    JsonWriter w;
    w.boolean("ok", true);
    w.str("preset", pr::toString(req.params.preset));
    w.boolean("is_custom", req.params.is_custom);
    w.boolean("need_shortest", res.need_shortest);
    w.strArr("args", res.args);
    return w.finish();
}

std::string routeAction(std::string_view action, std::string_view payload) {
    if (action == "ping") return R"({"ok":true,"backend":"aeroshi-audio-cpp20","status":"ready"})";
    if (action == "resolve_preset") return handleResolvePreset(payload);
    if (action == "build_command")  return handleBuildCommand(payload);
    return errorJson("unknown audio action: " + std::string(action));
}

} // namespace

extern "C" JNIEXPORT jstring JNICALL
Java_com_scott_aeroshi_logics_AeroshiAudioBridge_dispatch(
    JNIEnv* env, jobject /* thiz */, jstring jAction, jstring jPayload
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
