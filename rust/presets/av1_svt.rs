use super::filters::{default_gop_for_profile, ColorRange, RateControlMode};
use super::svtav1_params::{build_svtav1_params, SvtAv1TuneProfile};
use super::video_advanced::VideoAdvancedConfig;

pub struct Av1SvtOptions<'a> {
    pub preset: Option<&'a str>,
    pub rate_control: RateControlMode,
    pub crf: Option<u8>,
    pub bitrate_kbps: Option<u32>,
    pub pix_fmt: Option<&'a str>,
    pub gop_size: Option<u32>,
    /// FPS bulat dari FilterPlan (buat auto-scaling GOP)
    pub fps_hint: Option<u32>,
    pub color_bt709: bool,
    pub color_range: ColorRange,
    pub params_enabled: bool,
    pub tune_profile: Option<&'a str>,
    pub custom_params: Option<&'a str>,
    pub advanced: Option<&'a VideoAdvancedConfig>,
}

fn parse_svt_preset(raw: Option<&str>) -> Result<u8, String> {
    let cleaned = match raw.map(str::trim).filter(|s| !s.is_empty()) {
        Some(s) => s.to_ascii_lowercase(),
        None => return Ok(5), // Sweet spot di HP (cepat & efisien)
    };

    if let Ok(num) = cleaned.parse::<u8>() {
        if num <= 13 {
            return Ok(num);
        }
        return Err(format!(
            "Preset libsvtav1 '{num}' di luar batas (gunakan 0..=13)."
        ));
    }

    // Mapping aman kalau nilai encoder_preset masih kebawa dari H.265/H.264
    let mapped = match cleaned.as_str() {
        "ultrafast" => 10,
        "superfast" => 9,
        "veryfast" => 8,
        "faster" => 7,
        "fast" => 6,
        "medium" => 5,
        "slow" => 4,
        "slower" => 3,
        "veryslow" => 2,
        "placebo" => 1,
        other => {
            return Err(format!(
                "Preset libsvtav1 '{other}' tidak valid (gunakan angka 0..=13)."
            ));
        }
    };

    Ok(mapped)
}

pub fn build_av1_svt_args(opts: &Av1SvtOptions<'_>) -> Result<Vec<String>, String> {
    let preset = parse_svt_preset(opts.preset)?;
    let crf = opts.crf.unwrap_or(36).min(63);
    let pix_fmt = opts
        .pix_fmt
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .unwrap_or("yuv420p");

    if !matches!(pix_fmt, "yuv420p" | "yuv420p10le") {
        return Err(format!(
            "pix_fmt '{pix_fmt}' belum didukung untuk AV1 (gunakan yuv420p atau yuv420p10le)."
        ));
    }

    let (default_gop, _) = default_gop_for_profile(opts.tune_profile, opts.fps_hint);
    let gop = opts
        .advanced
        .and_then(|a| a.filter.gop_size.filter(|&v| v > 0))
        .or_else(|| opts.gop_size.filter(|&v| v > 0))
        .unwrap_or(default_gop);

    let mut args = vec![
        "-c:v".to_string(),
        "libsvtav1".to_string(),
        "-preset".to_string(),
        preset.to_string(),
        "-pix_fmt".to_string(),
        pix_fmt.to_string(),
        "-g".to_string(),
        gop.to_string(),
    ];

    let rc_mode = match opts.rate_control {
        RateControlMode::Crf => {
            args.push("-crf".to_string());
            args.push(crf.to_string());
            None
        }
        RateControlMode::Vbr => {
            let br = opts
                .bitrate_kbps
                .filter(|&v| v > 0)
                .ok_or_else(|| "video_bitrate_kbps wajib diisi untuk mode VBR.".to_string())?
                .clamp(50, 200_000);
            args.push("-b:v".to_string());
            args.push(format!("{br}k"));
            Some(1)
        }
        RateControlMode::Cbr => {
            let br = opts
                .bitrate_kbps
                .filter(|&v| v > 0)
                .ok_or_else(|| "video_bitrate_kbps wajib diisi untuk mode CBR.".to_string())?
                .clamp(50, 200_000);
            args.push("-b:v".to_string());
            args.push(format!("{br}k"));
            Some(2)
        }
    };

    let tune = SvtAv1TuneProfile::from_opt(opts.tune_profile);
    let params = if let Some(adv) = opts.advanced {
        let base_bt709 = if adv.filter.color_space.is_some() { false } else { opts.color_bt709 };
        let base_range = if adv.filter.color_range.is_some() { ColorRange::Keep } else { opts.color_range };
        let base = build_svtav1_params(opts.params_enabled, tune, opts.custom_params, base_bt709, base_range, None);
        adv.merge_svtav1_params(base.as_deref(), rc_mode)
    } else {
        build_svtav1_params(
            opts.params_enabled,
            tune,
            opts.custom_params,
            opts.color_bt709,
            opts.color_range,
            rc_mode,
        )
    };
    if let Some(params) = params {
        args.push("-svtav1-params".to_string());
        args.push(params);
    }

    Ok(args)
}
