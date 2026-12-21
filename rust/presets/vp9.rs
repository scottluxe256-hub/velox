use super::vp9_params::{build_vp9_params, Vp9TuneProfile};

pub struct Vp9Options<'a> {
    pub preset: Option<&'a str>,
    pub crf: Option<u8>,
    pub pix_fmt: Option<&'a str>,
    pub short_side: Option<u32>,
    pub gop_size: Option<u32>,
    pub keyint_min: Option<u32>,
    /// FPS bulat dari FilterPlan (buat auto-scaling GOP & keyint_min)
    pub fps_hint: Option<u32>,
    pub params_enabled: bool,
    pub tune_profile: Option<&'a str>,
    pub custom_params: Option<&'a str>,
}

/// Kembalikan pasangan (deadline, cpu-used):
/// 0..=5 pakai "good", 6..=8 otomatis pindah ke "realtime"
fn parse_vp9_speed(raw: Option<&str>) -> Result<(&'static str, u8), String> {
    let cleaned = match raw.map(str::trim).filter(|s| !s.is_empty()) {
        Some(s) => s.to_ascii_lowercase(),
        None => return Ok(("good", 4)), // Sweet spot di T610
    };

    if let Ok(num) = cleaned.parse::<u8>() {
        return match num {
            0..=5 => Ok(("good", num)),
            6..=8 => Ok(("realtime", num)),
            _ => Err(format!(
                "Nilai cpu-used libvpx-vp9 '{num}' di luar batas (gunakan 0..=8)."
            )),
        };
    }

    // Mapping aman kalau nilai encoder_preset masih kebawa dari H.265/H.264
    let mapped = match cleaned.as_str() {
        "placebo" | "veryslow" => ("good", 1),
        "slower" | "slow" => ("good", 2),
        "medium" => ("good", 3),
        "fast" => ("good", 4),
        "faster" => ("good", 5),
        "veryfast" => ("realtime", 5),
        "superfast" => ("realtime", 6),
        "ultrafast" => ("realtime", 8),
        other => {
            return Err(format!(
                "Preset libvpx-vp9 '{other}' tidak valid (gunakan angka 0..=8)."
            ));
        }
    };

    Ok(mapped)
}

/// Jumlah tile-columns (pangkat 2) sesuai resolusi; lebar minimal tiap tile VP9 = 256px
fn auto_tile_columns(short_side: Option<u32>) -> u8 {
    match short_side {
        Some(1..=360) => 0,     // 1 kolom
        Some(361..=719) => 1,   // 2 kolom (mis. 540p)
        Some(720..=1080) => 2,  // 4 kolom (720p-1080p; libvpx auto-clamp kalau portrait <1024px)
        Some(1081..=4320) => 3, // 8 kolom (1440p-2160p)
        _ => 2,                 // default Asli: 4 kolom
    }
}

pub fn build_vp9_args(opts: &Vp9Options<'_>) -> Result<Vec<String>, String> {
    let (deadline, cpu_used) = parse_vp9_speed(opts.preset)?;
    let crf = opts.crf.unwrap_or(31).min(63);
    let pix_fmt = opts
        .pix_fmt
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .unwrap_or("yuv420p");

    let profile = match pix_fmt {
        "yuv420p" | "yuva420p" => "0",
        "yuv420p10le" => "2",
        other => {
            return Err(format!(
                "pix_fmt '{other}' belum didukung untuk VP9 (gunakan yuv420p, yuv420p10le, atau yuva420p)."
            ));
        }
    };
    let is_alpha = pix_fmt == "yuva420p";

    let (default_gop, default_keyint_min) = match opts.fps_hint {
        Some(fps) if fps > 0 => {
            let gop = (fps * 4).clamp(24, 300);
            (gop, fps.clamp(1, gop))
        }
        _ => (240, 24),
    };
    let gop = opts.gop_size.unwrap_or(default_gop).max(1);
    let keyint_min = opts.keyint_min.unwrap_or(default_keyint_min).clamp(1, gop);
    let tile_columns = auto_tile_columns(opts.short_side);

    let mut args = vec![
        "-c:v".to_string(),
        "libvpx-vp9".to_string(),
        "-b:v".to_string(),
        "0".to_string(),
        "-crf".to_string(),
        crf.to_string(),
        "-deadline".to_string(),
        deadline.to_string(),
        "-cpu-used".to_string(),
        cpu_used.to_string(),
        "-profile:v".to_string(),
        profile.to_string(),
        "-pix_fmt".to_string(),
        pix_fmt.to_string(),
        "-row-mt".to_string(),
        "1".to_string(),
        "-threads".to_string(),
        "0".to_string(),
        "-tile-columns".to_string(),
        tile_columns.to_string(),
        "-tile-rows".to_string(),
        "0".to_string(),
        "-frame-parallel".to_string(),
        "0".to_string(),
        "-g".to_string(),
        gop.to_string(),
        "-keyint_min".to_string(),
        keyint_min.to_string(),
    ];

    let tune = Vp9TuneProfile::from_opt(opts.tune_profile);
    args.extend(build_vp9_params(
        opts.params_enabled,
        tune,
        opts.custom_params,
        is_alpha,
    ));

    Ok(args)
}
