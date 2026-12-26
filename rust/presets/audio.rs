use log::warn;

use super::audio_params::{build_audio_filters, AudioTuneProfile};

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum AudioCodec {
    FdkAac,
    FdkAacHe,
    FdkAacHeV2,
    FdkXheAac,
    Aac,
    Opus,
    Ac3,
    Eac3,
    Flac,
    Alac,
    PcmS16Le,
    PcmS24Le,
    PcmF32Le,
}

impl AudioCodec {
    pub fn parse(raw: &str) -> Result<Self, String> {
        match raw.trim().to_ascii_lowercase().as_str() {
            "libfdk_aac" | "fdk_aac" | "aac_lc" => Ok(Self::FdkAac),
            "libfdk_aac_he" | "fdk_aac_he" | "aac_he" => Ok(Self::FdkAacHe),
            "libfdk_aac_hev2" | "fdk_aac_hev2" | "aac_he_v2" => Ok(Self::FdkAacHeV2),
            "libfdk_xhe_aac" | "xhe_aac" => Ok(Self::FdkXheAac),
            "aac" => Ok(Self::Aac),
            "libopus" | "opus" => Ok(Self::Opus),
            "ac3" => Ok(Self::Ac3),
            "eac3" | "ec3" => Ok(Self::Eac3),
            "flac" => Ok(Self::Flac),
            "alac" => Ok(Self::Alac),
            "pcm_s16le" | "pcm16" | "wav" => Ok(Self::PcmS16Le),
            "pcm_s24le" | "pcm24" | "wav24" => Ok(Self::PcmS24Le),
            "pcm_f32le" | "pcm32f" | "wav32f" => Ok(Self::PcmF32Le),
            other => Err(format!("audio_codec '{other}' tidak didukung.")),
        }
    }

    pub fn ffmpeg_encoder(self) -> &'static str {
        match self {
            Self::FdkAac | Self::FdkAacHe | Self::FdkAacHeV2 => "libfdk_aac",
            Self::FdkXheAac => "libfdk_xhe_aac",
            Self::Aac => "aac",
            Self::Opus => "libopus",
            Self::Ac3 => "ac3",
            Self::Eac3 => "eac3",
            Self::Flac => "flac",
            Self::Alac => "alac",
            Self::PcmS16Le => "pcm_s16le",
            Self::PcmS24Le => "pcm_s24le",
            Self::PcmF32Le => "pcm_f32le",
        }
    }

    pub fn is_pcm(self) -> bool {
        matches!(self, Self::PcmS16Le | Self::PcmS24Le | Self::PcmF32Le)
    }

    #[allow(dead_code)]
    pub fn is_lossless(self) -> bool {
        matches!(
            self,
            Self::Flac | Self::Alac | Self::PcmS16Le | Self::PcmS24Le | Self::PcmF32Le
        )
    }
}

pub struct AudioOptions<'a> {
    pub audio_mode: &'a str,
    pub audio_codec: &'a str,
    pub bitrate_kbps: Option<u32>,
    /// Mode VBR opsional:
    /// - libfdk_aac: "1".."5" (atau "vbr1".."vbr5"); kosong/"cbr" = pakai bitrate_kbps
    /// - libopus: "on" | "off" | "constrained" (default "on")
    pub vbr_mode: Option<&'a str>,
    pub sample_rate: Option<u32>,
    pub use_soxr: bool,
    pub params_enabled: bool,
    pub tune_profile: Option<&'a str>,
    pub custom_params: Option<&'a str>,
    pub pad_audio_to_video: bool,
    pub duration_ms: Option<u64>,
    pub container_ext: &'a str,
}

#[derive(Debug, Clone)]
pub struct AudioPlan {
    pub args: Vec<String>,
    pub need_shortest: bool,
}

fn check_container(codec: AudioCodec, raw_ext: &str) -> Result<(), String> {
    let ext = raw_ext.trim().trim_start_matches('.').to_ascii_lowercase();
    match ext.as_str() {
        "webm" if codec != AudioCodec::Opus => Err(
            "Container .webm hanya mendukung audio libopus. Gunakan .mkv untuk codec audio lain."
                .to_string(),
        ),
        "mp4" | "m4v" | "m4a" if codec.is_pcm() => Err(
            "Audio PCM/WAV tidak didukung di container .mp4/.m4a. Gunakan .mkv, .mov, atau .wav."
                .to_string(),
        ),
        "mov" if matches!(codec, AudioCodec::Opus | AudioCodec::Flac) => Err(format!(
            "Audio {} tidak didukung di container .mov. Gunakan .mkv.",
            codec.ffmpeg_encoder()
        )),
        "ts" if codec.is_pcm()
            || matches!(codec, AudioCodec::Alac | AudioCodec::Opus | AudioCodec::Flac) =>
        {
            Err(format!(
                "Audio {} tidak didukung di container .ts. Gunakan .mkv.",
                codec.ffmpeg_encoder()
            ))
        }
        "m2ts" if matches!(codec, AudioCodec::Opus | AudioCodec::Flac | AudioCodec::Alac) => {
            Err(format!(
                "Audio {} tidak didukung di container .m2ts. Gunakan .mkv.",
                codec.ffmpeg_encoder()
            ))
        }
        "mxf" if !codec.is_pcm() => {
            Err("Container .mxf memerlukan audio PCM (pcm_s16le / pcm_s24le / pcm_f32le).".to_string())
        }
        "wav" if !codec.is_pcm() => Err(
            "Container .wav hanya mendukung PCM (pcm_s16le / pcm_s24le / pcm_f32le).".to_string(),
        ),
        "flac" if codec != AudioCodec::Flac => {
            Err("Container .flac hanya mendukung audio flac.".to_string())
        }
        "opus" | "ogg" if codec != AudioCodec::Opus => {
            Err("Container .opus/.ogg hanya mendukung audio libopus.".to_string())
        }
        "ac3" if codec != AudioCodec::Ac3 => {
            Err("Container .ac3 hanya mendukung audio ac3.".to_string())
        }
        "eac3" if codec != AudioCodec::Eac3 => {
            Err("Container .eac3 hanya mendukung audio eac3.".to_string())
        }
        _ => Ok(()),
    }
}

fn snap_sample_rate(requested: u32, allowed: &[u32], fallback: u32, codec_name: &str) -> u32 {
    if allowed.contains(&requested) {
        requested
    } else {
        warn!(
            "Sample rate {requested}Hz tidak didukung oleh {codec_name}, dialihkan ke {fallback}Hz"
        );
        fallback
    }
}

fn resolve_sample_rate(codec: AudioCodec, sr: u32) -> u32 {
    match codec {
        AudioCodec::Opus => snap_sample_rate(
            sr,
            &[8000, 12000, 16000, 24000, 48000],
            48000,
            "libopus",
        ),
        AudioCodec::Ac3 | AudioCodec::Eac3 => {
            snap_sample_rate(sr, &[32000, 44100, 48000], 48000, codec.ffmpeg_encoder())
        }
        AudioCodec::FdkAacHeV2 => {
            snap_sample_rate(sr, &[32000, 44100, 48000], 48000, "libfdk_aac (he-v2)")
        }
        AudioCodec::FdkAacHe => snap_sample_rate(
            sr,
            &[16000, 22050, 24000, 32000, 44100, 48000],
            48000,
            "libfdk_aac (he)",
        ),
        AudioCodec::FdkXheAac => snap_sample_rate(
            sr,
            &[8000, 12000, 16000, 22050, 24000, 32000, 44100, 48000],
            48000,
            "libfdk_xhe_aac",
        ),
        AudioCodec::FdkAac | AudioCodec::Aac => snap_sample_rate(
            sr,
            &[
                8000, 11025, 12000, 16000, 22050, 24000, 32000, 44100, 48000, 64000, 88200, 96000,
            ],
            48000,
            codec.ffmpeg_encoder(),
        ),
        AudioCodec::Flac
        | AudioCodec::Alac
        | AudioCodec::PcmS16Le
        | AudioCodec::PcmS24Le
        | AudioCodec::PcmF32Le => sr,
    }
}

fn parse_fdk_vbr(raw: Option<&str>) -> Option<u8> {
    let s = raw?.trim().to_ascii_lowercase();
    let trimmed = s.strip_prefix("vbr").unwrap_or(&s).trim();
    match trimmed.parse::<u8>() {
        Ok(lvl @ 1..=5) => Some(lvl),
        _ => None,
    }
}

fn parse_opus_vbr(raw: Option<&str>) -> &'static str {
    match raw.map(|s| s.trim().to_ascii_lowercase()).as_deref() {
        Some("off") | Some("cbr") | Some("0") => "off",
        Some("constrained") | Some("cvbr") => "constrained",
        _ => "on",
    }
}

pub fn build_audio_args(opts: &AudioOptions<'_>) -> Result<AudioPlan, String> {
    let mode = opts.audio_mode.trim().to_ascii_lowercase();
    match mode.as_str() {
        "mute" => {
            return Ok(AudioPlan {
                args: vec!["-an".to_string()],
                need_shortest: false,
            });
        }
        "copy" => {
            return Ok(AudioPlan {
                args: vec!["-c:a".to_string(), "copy".to_string()],
                need_shortest: false,
            });
        }
        "encode" | "replace" => {}
        other => return Err(format!("audio_mode '{other}' tidak dikenal.")),
    }

    if opts.audio_codec.trim().eq_ignore_ascii_case("copy") {
        return Ok(AudioPlan {
            args: vec!["-c:a".to_string(), "copy".to_string()],
            need_shortest: false,
        });
    }

    let codec = AudioCodec::parse(opts.audio_codec)?;
    check_container(codec, opts.container_ext)?;

    let profile = AudioTuneProfile::from_opt(opts.tune_profile);
    let mut args = vec!["-c:a".to_string(), codec.ffmpeg_encoder().to_string()];

    // Profil, VBR/CBR, atau compression_level khusus tiap codec
    match codec {
        AudioCodec::FdkAac => {
            args.extend([
                "-profile:a".to_string(),
                "aac_low".to_string(),
                "-afterburner".to_string(),
                "1".to_string(),
            ]);
            if let Some(vbr) = parse_fdk_vbr(opts.vbr_mode) {
                args.extend(["-vbr".to_string(), vbr.to_string()]);
            } else {
                let br = opts.bitrate_kbps.unwrap_or(128).clamp(32, 512);
                args.extend(["-b:a".to_string(), format!("{br}k")]);
            }
        }
        AudioCodec::FdkAacHe => {
            args.extend([
                "-profile:a".to_string(),
                "aac_he".to_string(),
                "-afterburner".to_string(),
                "1".to_string(),
            ]);
            if let Some(vbr) = parse_fdk_vbr(opts.vbr_mode) {
                args.extend(["-vbr".to_string(), vbr.to_string()]);
            } else {
                let br = opts.bitrate_kbps.unwrap_or(64).clamp(24, 128);
                args.extend(["-b:a".to_string(), format!("{br}k")]);
            }
        }
        AudioCodec::FdkAacHeV2 => {
            // HE-AACv2 wajib stereo (-ac 2) biar nggak crash kalau input mono
            args.extend([
                "-profile:a".to_string(),
                "aac_he_v2".to_string(),
                "-ac".to_string(),
                "2".to_string(),
                "-afterburner".to_string(),
                "1".to_string(),
            ]);
            if let Some(vbr) = parse_fdk_vbr(opts.vbr_mode) {
                args.extend(["-vbr".to_string(), vbr.to_string()]);
            } else {
                let br = opts.bitrate_kbps.unwrap_or(32).clamp(16, 64);
                args.extend(["-b:a".to_string(), format!("{br}k")]);
            }
        }
        AudioCodec::FdkXheAac => {
            let br = opts.bitrate_kbps.unwrap_or(64).clamp(12, 512);
            args.extend(["-b:a".to_string(), format!("{br}k")]);
        }
        AudioCodec::Aac => {
            let br = opts.bitrate_kbps.unwrap_or(128).clamp(32, 512);
            args.extend(["-b:a".to_string(), format!("{br}k")]);
        }
        AudioCodec::Opus => {
            let br = opts.bitrate_kbps.unwrap_or(96).clamp(12, 510);
            let vbr = parse_opus_vbr(opts.vbr_mode);
            args.extend([
                "-application".to_string(),
                "audio".to_string(),
                "-b:a".to_string(),
                format!("{br}k"),
                "-vbr".to_string(),
                vbr.to_string(),
                "-compression_level".to_string(),
                "10".to_string(),
            ]);
        }
        AudioCodec::Ac3 | AudioCodec::Eac3 => {
            let br = opts.bitrate_kbps.unwrap_or(192).clamp(64, 640);
            args.extend(["-b:a".to_string(), format!("{br}k")]);
        }
        AudioCodec::Flac => {
            args.extend(["-compression_level".to_string(), "5".to_string()]);
        }
        AudioCodec::Alac | AudioCodec::PcmS16Le | AudioCodec::PcmS24Le | AudioCodec::PcmF32Le => {}
    }

    // Default sample rate: 48000 Hz
    let requested_sr = opts.sample_rate.filter(|&r| r > 0).unwrap_or(48000);
    let effective_sr = resolve_sample_rate(codec, requested_sr);
    args.push("-ar".to_string());
    args.push(effective_sr.to_string());

    // Universal 32-bit float (fltp) DSP chain untuk SEMUA codec (termasuk lossless):
    // aformat(fltp) -> aresample(soxr / rate) -> preset / custom -> apad
    let mut af_chain: Vec<String> = Vec::new();
    let preset_filter = build_audio_filters(
        opts.params_enabled,
        profile,
        effective_sr,
        opts.use_soxr,
        opts.custom_params,
    );

    if preset_filter.is_some() || opts.use_soxr {
        af_chain.push("aformat=sample_fmts=fltp".to_string());
    }

    if opts.use_soxr {
        af_chain.push(format!("aresample={effective_sr}:resampler=soxr:precision=28"));
    } else if preset_filter.is_some() {
        af_chain.push(format!("aresample={effective_sr}"));
    }

    if let Some(pf) = preset_filter {
        af_chain.push(pf);
    }

    let mut need_shortest = false;
    if opts.pad_audio_to_video {
        if let Some(ms) = opts.duration_ms.filter(|&d| d > 0) {
            af_chain.push(format!("apad=whole_dur={:.3}", ms as f64 / 1000.0));
        } else {
            af_chain.push("apad".to_string());
            need_shortest = true;
        }
    }

    if !af_chain.is_empty() {
        args.push("-af".to_string());
        args.push(af_chain.join(","));
    }

    Ok(AudioPlan {
        args,
        need_shortest,
    })
}
