use super::filters::{default_gop_for_profile, RateControlMode};
use super::video_advanced::VideoAdvancedConfig;

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum MediaCodecKind {
    H264,
    Hevc,
    Av1,
    Vp9,
}

impl MediaCodecKind {
    pub fn parse(raw: &str) -> Option<Self> {
        match raw.trim().to_ascii_lowercase().as_str() {
            "h264_mediacodec" | "avc_mediacodec" => Some(Self::H264),
            "hevc_mediacodec" | "h265_mediacodec" => Some(Self::Hevc),
            "av1_mediacodec" => Some(Self::Av1),
            "vp9_mediacodec" => Some(Self::Vp9),
            _ => None,
        }
    }

    pub fn ffmpeg_encoder(self) -> &'static str {
        match self {
            Self::H264 => "h264_mediacodec",
            Self::Hevc => "hevc_mediacodec",
            Self::Av1 => "av1_mediacodec",
            Self::Vp9 => "vp9_mediacodec",
        }
    }

    pub fn software_fallback(self) -> &'static str {
        match self {
            Self::H264 => "h264",
            Self::Hevc => "h265",
            Self::Av1 => "av1",
            Self::Vp9 => "vp9",
        }
    }
}

pub struct MediaCodecOptions<'a> {
    pub codec: MediaCodecKind,
    /// Target bitrate (kbps). Kalau None, otomatis dihitung dari estimasi CRF/resolusi.
    pub bitrate_kbps: Option<u32>,
    /// Estimasi kasar dari slider CRF jika user belum masukin bitrate manual
    pub crf_hint: Option<u8>,
    pub short_side: Option<u32>,
    pub pix_fmt: Option<&'a str>,
    pub gop_size: Option<u32>,
    pub fps_hint: Option<u32>,
    pub tune_profile: Option<&'a str>,
    /// "vbr" | "cbr" | "cq" (default "vbr")
    pub rate_control: RateControlMode,
    pub tag_hvc1: bool,
    pub advanced: Option<&'a VideoAdvancedConfig>,
}

/// Bitrate default aman (kbps) kalau user belum atur bitrate manual di mode MediaCodec.
fn estimate_bitrate_kbps(
    codec: MediaCodecKind,
    short_side: Option<u32>,
    crf_hint: Option<u8>,
    fps_hint: Option<u32>,
) -> u32 {
    let base_1080p = match codec {
        MediaCodecKind::H264 => 8000.0_f64,
        MediaCodecKind::Hevc => 5500.0_f64,
        MediaCodecKind::Vp9 => 5500.0_f64,
        MediaCodecKind::Av1 => 4500.0_f64,
    };

    let res_scale = match short_side {
        Some(1..=360) => 0.18,
        Some(361..=540) => 0.35,
        Some(541..=720) => 0.58,
        Some(721..=1080) | None => 1.0,
        Some(1081..=1440) => 1.75,
        Some(_) => 3.0,
    };

    let crf_scale = match crf_hint {
        Some(crf) => {
            let delta = (25.0 - crf as f64).clamp(-15.0, 12.0);
            (1.0 + delta * 0.06).clamp(0.35, 2.0)
        }
        None => 1.0,
    };

    let fps = fps_hint.unwrap_or(30).max(1) as f64;
    let fps_scale = (fps / 30.0).powf(0.65).clamp(0.12, 3.8);

    ((base_1080p * res_scale * crf_scale * fps_scale).round() as u32).clamp(100, 80_000)
}

pub fn build_mediacodec_args(opts: &MediaCodecOptions<'_>) -> Result<Vec<String>, String> {
    let pix_fmt = opts
        .pix_fmt
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .unwrap_or("nv12");

    if !matches!(pix_fmt, "nv12" | "yuv420p" | "p010le" | "yuv420p10le") {
        return Err(format!(
            "pix_fmt '{pix_fmt}' belum didukung untuk MediaCodec (gunakan nv12, yuv420p, p010le, atau yuv420p10le)."
        ));
    }

    // Mode CRF diarahkan ke VBR + estimasi bitrate karena banyak SoC Android menolak CQ
    let base_mode = match opts.rate_control {
        RateControlMode::Cbr => "cbr",
        RateControlMode::Vbr | RateControlMode::Crf => "vbr",
    };
    let mode = opts
        .advanced
        .map(|a| a.resolve_mediacodec_bitrate_mode(base_mode))
        .unwrap_or(base_mode);

    let bitrate_kbps = opts
        .bitrate_kbps
        .filter(|&v| v > 0)
        .map(|v| v.clamp(50, 150_000))
        .unwrap_or_else(|| {
            estimate_bitrate_kbps(opts.codec, opts.short_side, opts.crf_hint, opts.fps_hint)
        });

    let (default_gop, _) = default_gop_for_profile(opts.tune_profile, opts.fps_hint);
    let gop = opts
        .advanced
        .and_then(|a| a.filter.gop_size.filter(|&v| v > 0))
        .or_else(|| opts.gop_size.filter(|&v| v > 0))
        .unwrap_or(default_gop);

    let mut args = vec![
        "-c:v".to_string(),
        opts.codec.ffmpeg_encoder().to_string(),
        // Wajib 1 biar jalan lewat NDK AMediaCodec tanpa butuh JavaVM dari CLI runner.rs
        "-ndk_codec".to_string(),
        "1".to_string(),
        "-pix_fmt".to_string(),
        pix_fmt.to_string(),
        "-bitrate_mode".to_string(),
        mode.to_string(),
        "-b:v".to_string(),
        format!("{bitrate_kbps}k"),
        "-g".to_string(),
        gop.to_string(),
    ];
    let tag_hvc1 = opts
        .advanced
        .map(|a| a.resolve_mediacodec_hvc1_tag(opts.tag_hvc1))
        .unwrap_or(opts.tag_hvc1);
    if opts.codec == MediaCodecKind::Hevc && tag_hvc1 {
        args.push("-tag:v".to_string());
        args.push("hvc1".to_string());
    }

    Ok(args)
}
