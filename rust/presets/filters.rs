pub const ALLOWED_RESOLUTIONS: [u32; 8] = [144, 240, 360, 540, 720, 1080, 1440, 2160];

const SCALE_FLAGS: &str = "spline+accurate_rnd+full_chroma_int+full_chroma_inp";

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum ColorRange {
    Keep,
    Limited,
    Full,
}

impl ColorRange {
    /// "keep" mempertahankan range asli, "pc"/"full" = full, selain itu default aman "tv"
    pub fn parse(raw: &str) -> Self {
        match raw.trim().to_ascii_lowercase().as_str() {
            "keep" | "auto" | "original" | "asli" => Self::Keep,
            "pc" | "full" | "jpeg" => Self::Full,
            _ => Self::Limited,
        }
    }

    pub fn as_ffmpeg_str(self) -> Option<&'static str> {
        match self {
            Self::Keep => None,
            Self::Limited => Some("tv"),
            Self::Full => Some("pc"),
        }
    }

    pub fn as_x265_str(self) -> Option<&'static str> {
        match self {
            Self::Keep => None,
            Self::Limited => Some("limited"),
            Self::Full => Some("full"),
        }
    }
}

/// Representasi FPS eksak supaya NTSC (23.976 / 29.97 / 59.94 / 119.88) nggak meleset
#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct FpsRational {
    pub num: u32,
    pub den: u32,
}

impl FpsRational {
    pub fn from_f64(fps: f64) -> Option<Self> {
        if !fps.is_finite() || fps <= 0.0 || fps > 240.0 {
            return None;
        }

        let rounded = fps.round().clamp(1.0, 240.0) as u32;
        Some(Self {
            num: rounded,
            den: 1,
        })
    }

    pub fn as_setpts_expr(self) -> String {
        format!("setpts=N/({}*TB)", self.num)
    }

    pub fn as_ffmpeg_rate(self) -> String {
        self.num.to_string()
    }

    pub fn rounded_fps(self) -> u32 {
        self.num
    }

    /// 24 -> 24000, 30 -> 30000, 60 -> 60000, 120 -> 120000
    pub fn timescale(self) -> u32 {
        self.num * 1000
    }
}

#[derive(Debug, Clone, Copy)]
pub struct FilterOptions {
    pub short_side: Option<u32>,
    pub target_fps: Option<u32>,
    pub source_fps: Option<f64>,
    pub use_minterpolate: bool,
    pub fix_cfr_setpts: bool,
    pub color_bt709: bool,
    pub color_range: ColorRange,
}

#[derive(Debug, Clone)]
pub struct FilterPlan {
    pub vf: Option<String>,
    pub force_cfr: bool,
    pub output_rate: Option<String>,
    pub effective_fps: Option<FpsRational>,
    /// True kalau user minta fix_cfr_setpts tapi source_fps belum dikirim
    pub setpts_skipped_no_source_fps: bool,
}

pub fn build_video_filter(opts: &FilterOptions) -> Result<FilterPlan, String> {
    let target_res = match opts.short_side {
        None | Some(0) => None,
        Some(res) if ALLOWED_RESOLUTIONS.contains(&res) => Some(res),
        Some(other) => {
            return Err(format!(
                "Resolusi {other}p tidak didukung. Gunakan: {:?}",
                ALLOWED_RESOLUTIONS
            ));
        }
    };

    let target_fps = match opts.target_fps {
        None | Some(0) => None,
        Some(fps) if fps <= 240 => Some(fps),
        Some(other) => {
            return Err(format!("Target FPS {other} tidak valid (harus 1..=240)."));
        }
    };

    let mut chain: Vec<String> = Vec::new();
    let range_opt = opts.color_range.as_ffmpeg_str();

    // 1. Scale + konversi warna (selalu sebelum minterpolate biar hemat CPU)
    let mut scale_opts: Vec<String> = Vec::new();
    if let Some(res) = target_res {
        scale_opts.push(format!("w='if(gt(iw,ih),-2,{res})'"));
        scale_opts.push(format!("h='if(gt(iw,ih),{res},-2)'"));
    }
    if opts.color_bt709 {
        scale_opts.push("out_color_matrix=bt709".to_string());
    }
    if let Some(r) = range_opt {
        scale_opts.push(format!("out_range={r}"));
    }
    if !scale_opts.is_empty() {
        scale_opts.push(format!("flags={SCALE_FLAGS}"));
        chain.push(format!("scale={}", scale_opts.join(":")));
    }

    // 2. FPS / minterpolate / setpts anti-jitter
    let mut force_cfr = false;
    let mut output_rate: Option<String> = None;
    let mut effective_fps: Option<FpsRational> = None;
    let mut setpts_skipped_no_source_fps = false;

    match (target_fps, opts.use_minterpolate, opts.fix_cfr_setpts) {
        (Some(t), true, _) => {
            chain.push(format!(
                "minterpolate=fps={t}:mi_mode=mci:mc_mode=aobmc:me_mode=bidir:vsbmc=1"
            ));
            force_cfr = true;
            output_rate = Some(t.to_string());
            effective_fps = Some(FpsRational { num: t, den: 1 });
        }
        (Some(t), false, true) => {
            // Kalau FPS target sama dengan sumber (mis. 59.94 vs 60), pakai setpts
            // biar frame utuh & cuma rapihin timestamp jitter. Kalau beda, pakai fps=t.
            let same_as_source = opts
                .source_fps
                .filter(|&f| (f - t as f64).abs() <= 0.15)
                .and_then(FpsRational::from_f64);

            if let Some(rat) = same_as_source {
                chain.push(rat.as_setpts_expr());
                force_cfr = true;
                output_rate = Some(rat.as_ffmpeg_rate());
                effective_fps = Some(rat);
            } else {
                chain.push(format!("fps={t}"));
                force_cfr = true;
                output_rate = Some(t.to_string());
                effective_fps = Some(FpsRational { num: t, den: 1 });
            }
        }
        (Some(t), false, false) => {
            chain.push(format!("fps={t}"));
            force_cfr = true;
            output_rate = Some(t.to_string());
            effective_fps = Some(FpsRational { num: t, den: 1 });
        }
        (None, _, true) => {
            if let Some(rat) = opts.source_fps.and_then(FpsRational::from_f64) {
                chain.push(rat.as_setpts_expr());
                force_cfr = true;
                output_rate = Some(rat.as_ffmpeg_rate());
                effective_fps = Some(rat);
            } else {
                setpts_skipped_no_source_fps = true;
            }
        }
        (None, _, false) => {
            effective_fps = opts.source_fps.and_then(FpsRational::from_f64);
        }
    }

    // 3. Tag frame akhir supaya tetap konsisten setelah filter FPS / setpts
    let mut setparams_opts: Vec<String> = Vec::new();
    if opts.color_bt709 {
        setparams_opts.push("color_primaries=bt709".to_string());
        setparams_opts.push("color_trc=bt709".to_string());
        setparams_opts.push("colorspace=bt709".to_string());
    }
    if let Some(r) = range_opt {
        setparams_opts.push(format!("range={r}"));
    }
    if !setparams_opts.is_empty() {
        chain.push(format!("setparams={}", setparams_opts.join(":")));
    }

    Ok(FilterPlan {
        vf: if chain.is_empty() {
            None
        } else {
            Some(chain.join(","))
        },
        force_cfr,
        output_rate,
        effective_fps,
        setpts_skipped_no_source_fps,
    })
}
