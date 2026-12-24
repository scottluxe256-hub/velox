use super::filters::{default_gop_for_profile, RateControlMode, VideoPass};
use super::vp9_params::{build_vp9_params, Vp9TuneProfile};
use super::video_advanced::VideoAdvancedConfig;
use super::vp9_params::{build_vp9_pairs, build_vp9_params, Vp9TuneProfile};

pub struct Vp9Options<'a> {
    pub preset: Option<&'a str>,
    pub rate_control: RateControlMode,
    pub crf: Option<u8>,
    pub bitrate_kbps: Option<u32>,
    pub pass: Option<VideoPass<'a>>,
    pub pix_fmt: Option<&'a str>,
    pub short_side: Option<u32>,
    pub gop_size: Option<u32>,
    pub keyint_min: Option<u32>,
    /// FPS bulat dari FilterPlan (buat auto-scaling GOP & keyint_min)
    pub fps_hint: Option<u32>,
    pub params_enabled: bool,
    pub tune_profile: Option<&'a str>,
    pub custom_params: Option<&'a str>,
    pub advanced: Option<&'a VideoAdvancedConfig>,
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
    let default_tile_cols = auto_tile_columns(opts.short_side);
    let vp9_flags = opts.advanced.map(|a| a.resolve_vp9_codec_flags(default_tile_cols));
    let row_mt = vp9_flags.as_ref().map(|f| f.row_mt).unwrap_or(true);
    let threads = vp9_flags.as_ref().map(|f| f.threads).unwrap_or(0);
    let tile_columns = vp9_flags.as_ref().map(|f| f.tile_columns).unwrap_or(default_tile_cols);
    let tile_rows = vp9_flags.as_ref().map(|f| f.tile_rows).unwrap_or(0);
    let frame_parallel = vp9_flags.as_ref().map(|f| f.frame_parallel).unwrap_or(false);

    let mut args = vec![
        "-c:v".to_string(),
        "libvpx-vp9".to_string(),
        "-deadline".to_string(),
        deadline.to_string(),
        "-cpu-used".to_string(),
        cpu_used.to_string(),
        "-profile:v".to_string(),
        profile.to_string(),
        "-pix_fmt".to_string(),
        pix_fmt.to_string(),
        "-row-mt".to_string(),
        if row_mt { "1" } else { "0" }.to_string(),
        "-threads".to_string(),
        threads.to_string(),
        "-tile-columns".to_string(),
        tile_columns.to_string(),
        "-tile-rows".to_string(),
        tile_rows.to_string(),
        "-frame-parallel".to_string(),
        if frame_parallel { "1" } else { "0" }.to_string(),
        "-g".to_string(),
        gop.to_string(),
        "-keyint_min".to_string(),
        keyint_min.to_string(),
    ];

    match opts.rate_control {
        RateControlMode::Crf => {
            args.push("-b:v".to_string());
            args.push("0".to_string());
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

    let tune = Vp9TuneProfile::from_opt(opts.tune_profile);
    if let Some(adv) = opts.advanced {
        let base_pairs = build_vp9_pairs(
            opts.params_enabled,
            tune,
            opts.custom_params,
            is_alpha,
            deadline == "realtime",
        );
        args.extend(adv.merge_vp9_flags(base_pairs, is_alpha, deadline == "realtime"));
    } else {
        args.extend(build_vp9_params(
            opts.params_enabled,
            tune,
            opts.custom_params,
            is_alpha,
            deadline == "realtime",
        ));
    }

    Ok(args)
}
