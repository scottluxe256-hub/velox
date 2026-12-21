use super::filters::ColorRange;
use super::svtav1_params::{build_svtav1_params, SvtAv1TuneProfile};

pub struct Av1SvtOptions<'a> {
    pub preset: Option<&'a str>,
    pub crf: Option<u8>,
    pub pix_fmt: Option<&'a str>,
    pub gop_size: Option<u32>,
    /// FPS bulat dari FilterPlan (buat auto-scaling GOP)
    pub fps_hint: Option<u32>,
    pub color_bt709: bool,
    pub color_range: ColorRange,
    pub params_enabled: bool,
    pub tune_profile: Option<&'a str>,
    pub custom_params: Option<&'a str>,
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

    let default_gop = match opts.fps_hint {
        Some(fps) if fps > 0 => (fps * 4).clamp(24, 300),
        _ => 240,
    };
    let gop = opts.gop_size.unwrap_or(default_gop).max(1);

    let mut args = vec![
        "-c:v".to_string(),
        "libsvtav1".to_string(),
        "-preset".to_string(),
        preset.to_string(),
        "-crf".to_string(),
        crf.to_string(),
        "-pix_fmt".to_string(),
        pix_fmt.to_string(),
        "-g".to_string(),
        gop.to_string(),
    ];

    let tune = SvtAv1TuneProfile::from_opt(opts.tune_profile);
    if let Some(params) = build_svtav1_params(
        opts.params_enabled,
        tune,
        opts.custom_params,
        opts.color_bt709,
        opts.color_range,
    ) {
        args.push("-svtav1-params".to_string());
        args.push(params);
    }

    Ok(args)
}
