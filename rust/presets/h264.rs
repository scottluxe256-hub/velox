use super::filters::{default_gop_for_profile, ColorRange, RateControlMode, VideoPass};
use super::x264_params::{build_x264_params, X264TuneProfile};
use super::video_advanced::VideoAdvancedConfig;

const VALID_PRESETS: [&str; 10] = [
    "ultrafast",
    "superfast",
    "veryfast",
    "faster",
    "fast",
    "medium",
    "slow",
    "slower",
    "veryslow",
    "placebo",
];

pub struct H264Options<'a> {
    pub preset: Option<&'a str>,
    pub rate_control: RateControlMode,
    pub crf: Option<u8>,
    pub bitrate_kbps: Option<u32>,
    pub pass: Option<VideoPass<'a>>,
    pub pix_fmt: Option<&'a str>,
    pub gop_size: Option<u32>,
    pub keyint_min: Option<u32>,
    /// FPS bulat dari FilterPlan (buat auto-scaling GOP & keyint_min)
    pub fps_hint: Option<u32>,
    pub color_bt709: bool,
    pub color_range: ColorRange,
    pub params_enabled: bool,
    pub tune_profile: Option<&'a str>,
    pub custom_params: Option<&'a str>,
    pub advanced: Option<&'a VideoAdvancedConfig>,
}

pub fn build_h264_args(opts: &H264Options<'_>) -> Result<Vec<String>, String> {
    let preset = opts
        .preset
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .unwrap_or("medium")
        .to_ascii_lowercase();
    if !VALID_PRESETS.contains(&preset.as_str()) {
        return Err(format!("Preset libx264 '{preset}' tidak valid."));
    }

    let crf = opts.crf.unwrap_or(23).min(51);
    let pix_fmt = opts
        .pix_fmt
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .unwrap_or("yuv420p");

    let profile = match pix_fmt {
        "yuv420p" => "high",
        "yuv420p10le" => "high10",
        other => {
            return Err(format!(
                "pix_fmt '{other}' belum didukung untuk H.264 (gunakan yuv420p atau yuv420p10le)."
            ));
        }
    };

    let (default_gop, default_keyint_min) =
        default_gop_for_profile(opts.tune_profile, opts.fps_hint);

    let gop = opts
        .advanced
        .and_then(|a| a.filter.gop_size.filter(|&v| v > 0))
        .or_else(|| opts.gop_size.filter(|&v| v > 0))
        .unwrap_or(default_gop);
    let keyint_min = opts
        .advanced
        .and_then(|a| a.filter.keyint_min.filter(|&v| v > 0))
        .or_else(|| opts.keyint_min.filter(|&v| v > 0))
        .unwrap_or(default_keyint_min)
        .clamp(1, gop);

    if let Some(p) = opts.pass {
        if p.num != 1 && p.num != 2 {
            return Err(format!("Nomor pass H.264 '{}' tidak valid (gunakan 1 atau 2).", p.num));
        }
    }

    let mut args = vec![
        "-c:v".to_string(),
        "libx264".to_string(),
        "-preset".to_string(),
        preset,
        "-profile:v".to_string(),
        profile.to_string(),
        "-pix_fmt".to_string(),
        pix_fmt.to_string(),
        "-g".to_string(),
        gop.to_string(),
        "-keyint_min".to_string(),
        keyint_min.to_string(),
    ];

    let is_cbr = opts.rate_control == RateControlMode::Cbr;
    match opts.rate_control {
        RateControlMode::Crf => {
            args.push("-crf".to_string());
            args.push(crf.to_string());
        }
        RateControlMode::Vbr => {
            let br = opts
                .bitrate_kbps
                .filter(|&v| v > 0)
                .ok_or_else(|| "video_bitrate_kbps wajib diisi untuk mode VBR.".to_string())?
                .clamp(50, 200_000);
            args.push("-b:v".to_string());
            args.push(format!("{br}k"));
            if opts.pass.is_none() {
                let maxrate = (br * 3) / 2;
                let bufsize = br * 2;
                args.push("-maxrate".to_string());
                args.push(format!("{maxrate}k"));
                args.push("-bufsize".to_string());
                args.push(format!("{bufsize}k"));
            }
        }
        RateControlMode::Cbr => {
            let br = opts
                .bitrate_kbps
                .filter(|&v| v > 0)
                .ok_or_else(|| "video_bitrate_kbps wajib diisi untuk mode CBR.".to_string())?
                .clamp(50, 200_000);
            let bufsize = br * 2;
            args.push("-b:v".to_string());
            args.push(format!("{br}k"));
            args.push("-minrate".to_string());
            args.push(format!("{br}k"));
            args.push("-maxrate".to_string());
            args.push(format!("{br}k"));
            args.push("-bufsize".to_string());
            args.push(format!("{bufsize}k"));
        }
    }

    if let Some(p) = opts.pass {
        args.push("-pass".to_string());
        args.push(p.num.to_string());
        args.push("-passlogfile".to_string());
        args.push(p.log_path.to_string());
    }

    let tune = X264TuneProfile::from_opt(opts.tune_profile);
    let params = if let Some(adv) = opts.advanced {
        let base_bt709 = if adv.filter.color_space.is_some() { false } else { opts.color_bt709 };
        let base_range = if adv.filter.color_range.is_some() { ColorRange::Keep } else { opts.color_range };
        let base = build_x264_params(opts.params_enabled, tune, opts.custom_params, base_bt709, base_range, false);
        adv.merge_x264_params(base.as_deref(), is_cbr)
    } else {
        build_x264_params(
            opts.params_enabled,
            tune,
            opts.custom_params,
            opts.color_bt709,
            opts.color_range,
            is_cbr,
        )
    };
    if let Some(params) = params {
        args.push("-x264-params".to_string());
        args.push(params);
    }
  
    Ok(args)
}
