use super::filters::ColorRange;
use super::x265_params::{build_x265_params, X265TuneProfile};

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

pub struct H265Options<'a> {
    pub preset: Option<&'a str>,
    pub crf: Option<u8>,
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
}

pub fn build_h265_args(opts: &H265Options<'_>) -> Result<Vec<String>, String> {
    let preset = opts
        .preset
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .unwrap_or("medium")
        .to_ascii_lowercase();
    if !VALID_PRESETS.contains(&preset.as_str()) {
        return Err(format!("Preset libx265 '{preset}' tidak valid."));
    }

    let crf = opts.crf.unwrap_or(25).min(51);
    let pix_fmt = opts
        .pix_fmt
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .unwrap_or("yuv420p");

    let profile = match pix_fmt {
        "yuv420p" => "main",
        "yuv420p10le" => "main10",
        other => {
            return Err(format!(
                "pix_fmt '{other}' belum didukung (gunakan yuv420p atau yuv420p10le)."
            ));
        }
    };

    let (default_gop, default_keyint_min) = match opts.fps_hint {
        Some(fps) if fps > 0 => {
            let gop = (fps * 4).clamp(24, 300);
            (gop, fps.clamp(1, gop))
        }
        _ => (240, 24),
    };

    let gop = opts.gop_size.unwrap_or(default_gop).max(1);
    let keyint_min = opts.keyint_min.unwrap_or(default_keyint_min).clamp(1, gop);

    let mut args = vec![
        "-c:v".to_string(),
        "libx265".to_string(),
        "-preset".to_string(),
        preset,
        "-crf".to_string(),
        crf.to_string(),
        "-profile:v".to_string(),
        profile.to_string(),
        "-pix_fmt".to_string(),
        pix_fmt.to_string(),
        "-g".to_string(),
        gop.to_string(),
        "-keyint_min".to_string(),
        keyint_min.to_string(),
        "-tag:v".to_string(),
        "hvc1".to_string(),
    ];

    let tune = X265TuneProfile::from_opt(opts.tune_profile);
    if let Some(params) = build_x265_params(
        opts.params_enabled,
        tune,
        opts.custom_params,
        opts.color_bt709,
        opts.color_range,
    ) {
        args.push("-x265-params".to_string());
        args.push(params);
    }

    Ok(args)
}
