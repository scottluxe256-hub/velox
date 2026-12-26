use super::video_advanced::{ColorRangeMode, ColorSpace, VideoFilterAdvanced};

pub const ALLOWED_RESOLUTIONS: [u32; 8] = [144, 240, 360, 540, 720, 1080, 1440, 2160];
pub const ALLOWED_FPS: [u32; 11] = [1, 8, 12, 24, 30, 45, 50, 60, 90, 120, 240];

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

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum RateControlMode {
    Crf,
    Vbr,
    Cbr,
}

impl RateControlMode {
    pub fn parse(raw: &str) -> Result<Self, String> {
        match raw.trim().to_ascii_lowercase().as_str() {
            "" | "crf" | "cq" | "cqp" => Ok(Self::Crf),
            "vbr" | "abr" => Ok(Self::Vbr),
            "cbr" => Ok(Self::Cbr),
            other => Err(format!(
                "rate_control '{other}' tidak didukung (gunakan crf, vbr, atau cbr)."
            )),
        }
    }
}

#[derive(Debug, Clone, Copy)]
pub struct VideoPass<'a> {
    pub num: u8,
    pub log_path: &'a str,
}

/// Representasi FPS bulat (mis. 23.976 -> 24, 29.97 -> 30, 59.94 -> 60) agar timescale & setpts rapi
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
    pub width: Option<u32>,
    pub height: Option<u32>,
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
    let custom_w = opts.width.filter(|&v| v > 0);
    let custom_h = opts.height.filter(|&v| v > 0);
    if let Some(w) = custom_w {
        if w > 8192 {
            return Err(format!("Lebar {w}px melebihi batas (maks 8192)."));
        }
    }
    if let Some(h) = custom_h {
        if h > 8192 {
            return Err(format!("Tinggi {h}px melebihi batas (maks 8192)."));
        }
    }

    let target_res = if custom_w.is_some() || custom_h.is_some() {
        None
    } else {
        match opts.short_side {
            None | Some(0) => None,
            Some(res) if ALLOWED_RESOLUTIONS.contains(&res) => Some(res),
            Some(other) => {
                return Err(format!(
                    "Resolusi {other}p tidak didukung. Gunakan: {:?}",
                    ALLOWED_RESOLUTIONS
                ));
            }
        }
    };

        let target_fps = match opts.target_fps {
        None | Some(0) => None,
        Some(fps) if ALLOWED_FPS.contains(&fps) => Some(fps),
        Some(other) => {
            return Err(format!(
                "Target FPS {other} tidak didukung. Gunakan: {:?}",
                ALLOWED_FPS
            ));
        }
    };

    let mut chain: Vec<String> = Vec::new();
    let range_opt = opts.color_range.as_ffmpeg_str();

    // 1. Scale + konversi warna (selalu sebelum minterpolate biar hemat CPU)
    let mut scale_opts: Vec<String> = Vec::new();
    match (custom_w, custom_h) {
        (Some(w), Some(h)) => {
            scale_opts.push(format!("w={}", w.max(2) & !1));
            scale_opts.push(format!("h={}", h.max(2) & !1));
        }
        (Some(w), None) => {
            scale_opts.push(format!("w='trunc(min(iw,{})/2)*2'", w.max(2) & !1));
            scale_opts.push("h=-2".to_string());
        }
        (None, Some(h)) => {
            scale_opts.push("w=-2".to_string());
            scale_opts.push(format!("h='trunc(min(ih,{})/2)*2'", h.max(2) & !1));
        }
        (None, None) => {
            if let Some(res) = target_res {
                scale_opts.push(format!("w='if(gt(iw,ih),-2,trunc(min(iw,{res})/2)*2)'"));
                scale_opts.push(format!("h='if(gt(iw,ih),trunc(min(ih,{res})/2)*2,-2)'"));
            }
        }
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
        (Some(t), true, fix_cfr) => {
            if fix_cfr {
                if let Some(rat) = opts.source_fps.and_then(FpsRational::from_f64) {
                    chain.push(rat.as_setpts_expr());
                } else {
                    setpts_skipped_no_source_fps = true;
                }
            }
            chain.push(format!(
                "minterpolate=fps={t}:mi_mode=mci:mc_mode=aobmc:me_mode=bidir:vsbmc=1"
            ));
            force_cfr = true;
            output_rate = Some(t.to_string());
            effective_fps = Some(FpsRational { num: t, den: 1 });
        }
        (None, true, _) => {
            return Err("Target FPS wajib dipilih saat minterpolation aktif.".to_string());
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
        (None, false, true) => {
            if let Some(rat) = opts.source_fps.and_then(FpsRational::from_f64) {
                chain.push(rat.as_setpts_expr());
                force_cfr = true;
                output_rate = Some(rat.as_ffmpeg_rate());
                effective_fps = Some(rat);
            } else {
                setpts_skipped_no_source_fps = true;
            }
        }
        (None, false, false) => {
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

pub fn build_video_filter_with_advanced(
    opts: &FilterOptions,
    adv: &VideoFilterAdvanced,
) -> Result<FilterPlan, String> {
    let mut eff = adv.clone();
    if eff.use_minterpolate.is_none() && eff.fix_cfr_setpts != Some(true) {
        eff.use_minterpolate = Some(opts.use_minterpolate);
    }
    if eff.fix_cfr_setpts.is_none() && eff.use_minterpolate != Some(true) {
        eff.fix_cfr_setpts = Some(opts.fix_cfr_setpts);
    }
    if eff.color_space.is_none() && opts.color_bt709 {
        eff.color_space = Some(ColorSpace::Bt709);
    }
    if eff.color_range.is_none() {
        eff.color_range = Some(match opts.color_range {
            ColorRange::Keep => ColorRangeMode::Keep,
            ColorRange::Limited => ColorRangeMode::Limited,
            ColorRange::Full => ColorRangeMode::Full,
        });
    }
    let plan = eff.build_filter_plan(
        opts.short_side,
        opts.width,
        opts.height,
        opts.target_fps,
        opts.source_fps,
    )?;
    Ok(FilterPlan {
        vf: plan.vf,
        force_cfr: plan.force_cfr,
        output_rate: plan.output_rate,
        effective_fps: plan.effective_fps.map(|num| FpsRational { num, den: 1 }),
        setpts_skipped_no_source_fps: plan.setpts_skipped_no_source_fps,
    })
}

/// Hitung default (gop_size, keyint_min) berbasis detik × FPS per preset.
/// Patokan Signature: 2.0s / 0.5s (= 120 / 30 di 60fps).
pub fn default_gop_for_profile(tune_profile: Option<&str>, fps_hint: Option<u32>) -> (u32, u32) {
    let (gop_secs, min_secs, fallback) = match tune_profile
        .map(|s| s.trim().to_ascii_lowercase())
        .as_deref()
    {
        Some("signature") | Some("velox") | Some("velox_signature")
        | Some("balanced") | Some("standard") | Some("standar") | Some("seimbang")
        | Some("fast") | Some("light") | Some("cepat") | Some("ringan") => (2.0_f64, 0.5_f64, (120, 30)),
        Some("screen") | Some("screen_record") | Some("text") | Some("teks") | Some("layar")
        | Some("anime") | Some("kartun") | Some("cartoon") => (4.0_f64, 0.5_f64, (240, 30)),
        Some("archive") | Some("compact") | Some("hemat") | Some("arsip") => (5.0_f64, 0.5_f64, (300, 30)),
        Some("cinematic") | Some("film") => (2.5_f64, 0.5_f64, (150, 30)),
        Some("game") | Some("gaming") => (2.0_f64, 1.0_f64 / 3.0_f64, (120, 20)),
        _ => (4.0_f64, 1.0_f64, (240, 24)),
    };

    match fps_hint {
        Some(fps) if fps > 0 => {
            let gop = (fps as f64 * gop_secs).round().clamp(1.0, 600.0) as u32;
            let keyint_min = (fps as f64 * min_secs).round().clamp(1.0, gop as f64) as u32;
            (gop, keyint_min)
        }
        _ => fallback,
    }
}
