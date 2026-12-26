use serde::{Deserialize, Serialize};

pub const ALLOWED_RESOLUTIONS: [u32; 8] = [144, 240, 360, 540, 720, 1080, 1440, 2160];
pub const ALLOWED_FPS: [u32; 11] = [1, 8, 12, 24, 30, 45, 50, 60, 90, 120, 240];

#[derive(Debug, Clone, Copy, Default, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum ColorSpace {
    #[default]
    Keep,
    Bt709,
    Bt601Ntsc,
    Bt601Pal,
    Bt2020,
}

impl ColorSpace {
    /// Nilai untuk `scale=out_color_matrix=...`
    pub fn as_scale_matrix(self) -> Option<&'static str> {
        match self {
            Self::Keep => None,
            Self::Bt709 => Some("bt709"),
            Self::Bt601Ntsc => Some("smpte170m"),
            Self::Bt601Pal => Some("bt470bg"),
            Self::Bt2020 => Some("bt2020"),
        }
    }

    /// (color_primaries, color_trc, colorspace) untuk `setparams`
    pub fn as_setparams(self) -> Option<(&'static str, &'static str, &'static str)> {
        match self {
            Self::Keep => None,
            Self::Bt709 => Some(("bt709", "bt709", "bt709")),
            Self::Bt601Ntsc => Some(("smpte170m", "smpte170m", "smpte170m")),
            Self::Bt601Pal => Some(("bt470bg", "gamma28", "bt470bg")),
            Self::Bt2020 => Some(("bt2020", "bt2020-10", "bt2020nc")),
        }
    }

    /// (colorprim, transfer, colormatrix) untuk libx264 / libx265
    pub fn as_x26x_tags(self) -> Option<(&'static str, &'static str, &'static str)> {
        match self {
            Self::Keep => None,
            Self::Bt709 => Some(("bt709", "bt709", "bt709")),
            Self::Bt601Ntsc => Some(("smpte170m", "smpte170m", "smpte170m")),
            Self::Bt601Pal => Some(("bt470bg", "bt470bg", "bt470bg")),
            Self::Bt2020 => Some(("bt2020", "bt2020-10", "bt2020nc")),
        }
    }

    /// (color-primaries, transfer-characteristics, matrix-coefficients) untuk libsvtav1
    /// BT.601 PAL transfer pakai kode H.273 "5" (bt470bg/gamma28)
    pub fn as_svtav1_tags(self) -> Option<(&'static str, &'static str, &'static str)> {
        match self {
            Self::Keep => None,
            Self::Bt709 => Some(("bt709", "bt709", "bt709")),
            Self::Bt601Ntsc => Some(("smpte170m", "smpte170m", "smpte170m")),
            Self::Bt601Pal => Some(("bt470bg", "5", "bt470bg")),
            Self::Bt2020 => Some(("bt2020", "bt2020-10", "bt2020-ncl")),
        }
    }
}

#[derive(Debug, Clone, Copy, Default, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum ColorRangeMode {
    #[default]
    Keep,
    Limited,
    Full,
}

impl ColorRangeMode {
    pub fn as_ffmpeg_str(self) -> Option<&'static str> {
        match self {
            Self::Keep => None,
            Self::Limited => Some("tv"),
            Self::Full => Some("pc"),
        }
    }

    pub fn as_x264_str(self) -> Option<&'static str> {
        match self {
            Self::Keep => None,
            Self::Limited => Some("off"),
            Self::Full => Some("on"),
        }
    }

    pub fn as_x265_str(self) -> Option<&'static str> {
        match self {
            Self::Keep => None,
            Self::Limited => Some("limited"),
            Self::Full => Some("full"),
        }
    }

    pub fn as_svtav1_str(self) -> Option<&'static str> {
        match self {
            Self::Keep => None,
            Self::Limited => Some("0"),
            Self::Full => Some("1"),
        }
    }
}

#[derive(Debug, Clone, Default, PartialEq, Serialize, Deserialize)]
#[serde(default)]
pub struct VideoAdvancedConfig {
    pub filter: VideoFilterAdvanced,
    pub x264: X264Advanced,
    pub x265: X265Advanced,
    pub svtav1: SvtAv1Advanced,
    pub vp9: Vp9Advanced,
    pub mediacodec: MediaCodecAdvanced,
}

#[derive(Debug, Clone, Default, PartialEq, Serialize, Deserialize)]
#[serde(default)]
pub struct VideoFilterAdvanced {
    // GOP (dipakai bareng semua codec)
    pub gop_size: Option<u32>,
    pub keyint_min: Option<u32>,

    // Timing (toggle saling eksklusif)
    pub fix_cfr_setpts: Option<bool>,
    pub use_minterpolate: Option<bool>,
    pub mi_mode: Option<String>, // dup | blend | mci
    pub mc_mode: Option<String>, // obmc | aobmc
    pub me_mode: Option<String>, // bidir | bilat
    pub vsbmc: Option<bool>,

    // Scale
    pub scale_algorithm: Option<String>, // spline | bicubic | lanczos | bilinear | area | neighbor
    pub accurate_rnd: Option<bool>,
    pub full_chroma_int: Option<bool>,
    pub full_chroma_inp: Option<bool>,

    // Color (1 bottom sheet color_space + 1 bottom sheet color_range)
    pub color_space: Option<ColorSpace>,
    pub color_range: Option<ColorRangeMode>,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct TimingToggleState {
    pub use_minterpolate: bool,
    pub apply_setpts: bool,
    pub setpts_ui_enabled: bool,
    pub minterpolate_ui_enabled: bool,
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct AdvancedFilterPlan {
    pub vf: Option<String>,
    pub force_cfr: bool,
    pub output_rate: Option<String>,
    pub effective_fps: Option<u32>,
    pub setpts_skipped_no_source_fps: bool,
}

impl VideoFilterAdvanced {
    /// Aturan kunci UI & backend:
    /// - minterpolate ON  -> toggle setpts abu-abu, backend tetap jalankan setpts
    /// - setpts ON        -> toggle minterpolate abu-abu
    pub fn resolve_timing(&self) -> TimingToggleState {
        let wants_mi = self.use_minterpolate.unwrap_or(false);
        let wants_setpts = self.fix_cfr_setpts.unwrap_or(false);

        if wants_mi {
            TimingToggleState {
                use_minterpolate: true,
                apply_setpts: true, // wajib barengan di backend
                setpts_ui_enabled: false,
                minterpolate_ui_enabled: true,
            }
        } else if wants_setpts {
            TimingToggleState {
                use_minterpolate: false,
                apply_setpts: true,
                setpts_ui_enabled: true,
                minterpolate_ui_enabled: false,
            }
        } else {
            TimingToggleState {
                use_minterpolate: false,
                apply_setpts: false,
                setpts_ui_enabled: true,
                minterpolate_ui_enabled: true,
            }
        }
    }

    pub fn resolved_color_space(&self) -> ColorSpace {
        self.color_space.unwrap_or(ColorSpace::Keep)
    }

    pub fn resolved_color_range(&self) -> ColorRangeMode {
        self.color_range.unwrap_or(ColorRangeMode::Keep)
    }

    pub fn build_scale_flags(&self) -> String {
        let algo = match self
            .scale_algorithm
            .as_deref()
            .map(|s| s.trim().to_ascii_lowercase())
            .as_deref()
        {
            Some("bicubic") => "bicubic",
            Some("lanczos") => "lanczos",
            Some("bilinear") => "bilinear",
            Some("area") => "area",
            Some("neighbor") => "neighbor",
            _ => "spline",
        };

        let mut flags = vec![algo];
        if self.accurate_rnd.unwrap_or(true) {
            flags.push("accurate_rnd");
        }
        if self.full_chroma_int.unwrap_or(true) {
            flags.push("full_chroma_int");
        }
        if self.full_chroma_inp.unwrap_or(true) {
            flags.push("full_chroma_inp");
        }
        flags.join("+")
    }

    pub fn build_filter_plan(
        &self,
        short_side: Option<u32>,
        width: Option<u32>,
        height: Option<u32>,
        target_fps: Option<u32>,
        source_fps: Option<f64>,
    ) -> Result<AdvancedFilterPlan, String> {
        let custom_w = width.filter(|&v| v > 0);
        let custom_h = height.filter(|&v| v > 0);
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
            match short_side {
                None | Some(0) => None,
                Some(r) if ALLOWED_RESOLUTIONS.contains(&r) => Some(r),
                Some(other) => {
                    return Err(format!(
                        "Resolusi {other}p tidak didukung. Gunakan: {:?}",
                        ALLOWED_RESOLUTIONS
                    ));
                }
            }
        };

        let target_fps = match target_fps {
            None | Some(0) => None,
            Some(f) if ALLOWED_FPS.contains(&f) => Some(f),
            Some(other) => {
                return Err(format!(
                    "Target FPS {other} tidak didukung. Gunakan: {:?}",
                    ALLOWED_FPS
                ));
            }
        };

        let rounded_src_fps = source_fps
            .filter(|f| f.is_finite() && *f > 0.0 && *f <= 240.0)
            .map(|f| f.round().clamp(1.0, 240.0) as u32);

        let color_space = self.resolved_color_space();
        let color_range = self.resolved_color_range();
        let range_opt = color_range.as_ffmpeg_str();

        let mut chain: Vec<String> = Vec::new();

        // 1. Scale + konversi warna (selalu sebelum minterpolate)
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
        if let Some(mat) = color_space.as_scale_matrix() {
            scale_opts.push(format!("out_color_matrix={mat}"));
        }
        if let Some(r) = range_opt {
            scale_opts.push(format!("out_range={r}"));
        }
        if !scale_opts.is_empty() {
            scale_opts.push(format!("flags={}", self.build_scale_flags()));
            chain.push(format!("scale={}", scale_opts.join(":")));
        }

        // 2. setpts & minterpolate (saling eksklusif di UI; minterpolate tetap bawa setpts)
        let timing = self.resolve_timing();
        let mut force_cfr = false;
        let mut output_rate: Option<String> = None;
        let mut effective_fps: Option<u32> = None;
        let mut setpts_skipped_no_source_fps = false;

        if timing.use_minterpolate {
            let t = target_fps.ok_or_else(|| {
                "Target FPS wajib dipilih saat minterpolation aktif.".to_string()
            })?;
            if let Some(src) = rounded_src_fps {
                chain.push(format!("setpts=N/({src}*TB)"));
            } else {
                setpts_skipped_no_source_fps = true;
            }
            let mi = match self.mi_mode.as_deref().map(str::trim) {
                Some("dup") => "dup",
                Some("blend") => "blend",
                _ => "mci",
            };
            let mc = match self.mc_mode.as_deref().map(str::trim) {
                Some("obmc") => "obmc",
                _ => "aobmc",
            };
            let me = match self.me_mode.as_deref().map(str::trim) {
                Some("bilat") => "bilat",
                _ => "bidir",
            };
            let vsbmc = if self.vsbmc.unwrap_or(true) { 1 } else { 0 };
            chain.push(format!(
                "minterpolate=fps={t}:mi_mode={mi}:mc_mode={mc}:me_mode={me}:vsbmc={vsbmc}"
            ));
            force_cfr = true;
            output_rate = Some(t.to_string());
            effective_fps = Some(t);
        } else if timing.apply_setpts {
            if let Some(src) = rounded_src_fps {
                chain.push(format!("setpts=N/({src}*TB)"));
                force_cfr = true;
                if let Some(t) = target_fps.filter(|&f| f != src) {
                    chain.push(format!("fps={t}"));
                    output_rate = Some(t.to_string());
                    effective_fps = Some(t);
                } else {
                    output_rate = Some(src.to_string());
                    effective_fps = Some(src);
                }
            } else {
                setpts_skipped_no_source_fps = true;
                if let Some(t) = target_fps {
                    chain.push(format!("fps={t}"));
                    force_cfr = true;
                    output_rate = Some(t.to_string());
                    effective_fps = Some(t);
                }
            }
        } else if let Some(t) = target_fps {
            chain.push(format!("fps={t}"));
            force_cfr = true;
            output_rate = Some(t.to_string());
            effective_fps = Some(t);
        } else {
            effective_fps = rounded_src_fps;
        }

        // 3. Tag warna akhir
        let mut setparams_opts: Vec<String> = Vec::new();
        if let Some((cp, trc, cs)) = color_space.as_setparams() {
            setparams_opts.push(format!("color_primaries={cp}"));
            setparams_opts.push(format!("color_trc={trc}"));
            setparams_opts.push(format!("colorspace={cs}"));
        }
        if let Some(r) = range_opt {
            setparams_opts.push(format!("range={r}"));
        }
        if !setparams_opts.is_empty() {
            chain.push(format!("setparams={}", setparams_opts.join(":")));
        }

        Ok(AdvancedFilterPlan {
            vf: if chain.is_empty() { None } else { Some(chain.join(",")) },
            force_cfr,
            output_rate,
            effective_fps,
            setpts_skipped_no_source_fps,
        })
    }
}

#[derive(Debug, Clone, Default, PartialEq, Serialize, Deserialize)]
#[serde(default)]
pub struct X264Advanced {
    // Slider
    pub ref_frames: Option<u8>,      // 1..=16
    pub bframes: Option<u8>,         // 0..=16
    pub rc_lookahead: Option<u16>,   // 0..=250
    pub merange: Option<u8>,         // 4..=64
    pub aq_strength: Option<f32>,    // 0.0..=3.0
    pub psy_rd: Option<f32>,         // 0.0..=3.0
    pub psy_trellis: Option<f32>,    // 0.0..=3.0
    pub deblock_alpha: Option<i8>,   // -6..=6
    pub deblock_beta: Option<i8>,    // -6..=6

    // Toggle
    pub weightb: Option<bool>,
    pub mixed_refs: Option<bool>,
    pub dct8x8: Option<bool>,
    pub dct_decimate: Option<bool>,
    pub fast_pskip: Option<bool>,
    pub open_gop: Option<bool>,

    // Bottom sheet
    pub b_adapt: Option<u8>,         // 0 | 1 | 2
    pub b_pyramid: Option<String>,   // none | strict | normal
    pub direct: Option<String>,      // none | spatial | temporal | auto
    pub weightp: Option<u8>,         // 0 | 1 | 2
    pub partitions: Option<String>,  // none | default | p8x8,b8x8,i8x8,i4x4 | all
    pub aq_mode: Option<u8>,         // 0 | 1 | 2 | 3
    pub trellis: Option<u8>,         // 0 | 1 | 2
    pub me: Option<String>,          // dia | hex | umh | esa | tesa
    pub subme: Option<u8>,           // 0..=11
}

#[derive(Debug, Clone, Default, PartialEq, Serialize, Deserialize)]
#[serde(default)]
pub struct X265Advanced {
    // Slider
    pub ref_frames: Option<u8>,      // 1..=16
    pub bframes: Option<u8>,         // 0..=16
    pub rc_lookahead: Option<u16>,   // 0..=250
    pub merange: Option<u16>,        // 0..=92
    pub aq_strength: Option<f32>,    // 0.0..=3.0
    pub psy_rd: Option<f32>,         // 0.0..=5.0
    pub psy_rdoq: Option<f32>,       // 0.0..=50.0
    pub deblock_alpha: Option<i8>,   // -6..=6
    pub deblock_beta: Option<i8>,    // -6..=6
    pub frame_threads: Option<u8>,   // 0..=16

    // Toggle
    pub tag_hvc1: Option<bool>,
    pub sao: Option<bool>,
    pub strong_intra_smoothing: Option<bool>,
    pub tskip: Option<bool>,
    pub early_skip: Option<bool>,
    pub fast_intra: Option<bool>,
    pub limit_modes: Option<bool>,
    pub wpp: Option<bool>,
    pub open_gop: Option<bool>,

    // Bottom sheet
    pub b_adapt: Option<u8>,         // 0 | 1 | 2
    pub aq_mode: Option<u8>,         // 0 | 1 | 2 | 3 | 4
    pub qg_size: Option<u8>,         // 8 | 16 | 32 | 64
    pub rdoq_level: Option<u8>,      // 0 | 1 | 2
    pub me: Option<String>,          // dia | hex | umh | star | sea | full
    pub subme: Option<u8>,           // 0..=7
    pub limit_refs: Option<u8>,      // 0 | 1 | 2 | 3
    pub rskip: Option<u8>,           // 0 | 1 | 2
    pub pools: Option<String>,       // + | none | 1 | 2 | 4 | 8
}

#[derive(Debug, Clone, Default, PartialEq, Serialize, Deserialize)]
#[serde(default)]
pub struct SvtAv1Advanced {
    // Slider
    pub lookahead: Option<u8>,           // 0..=120
    pub qm_min: Option<u8>,              // 0..=15
    pub qm_max: Option<u8>,              // 0..=15
    pub film_grain: Option<u8>,          // 0..=50

    // Toggle
    pub enable_qm: Option<bool>,
    pub enable_overlays: Option<bool>,
    pub scd: Option<bool>,
    pub enable_tf: Option<bool>,
    pub enable_dlf: Option<bool>,
    pub enable_restoration: Option<bool>,
    pub enable_cdef: Option<bool>,
    pub film_grain_denoise: Option<bool>,

    // Bottom sheet
    pub tune: Option<u8>,                // 0 VQ | 1 PSNR | 2 SSIM
    pub fast_decode: Option<u8>,         // 0 | 1 | 2
    pub scm: Option<u8>,                 // 0 | 1 | 2
}

#[derive(Debug, Clone, Default, PartialEq, Serialize, Deserialize)]
#[serde(default)]
pub struct Vp9Advanced {
    // Slider
    pub lag_in_frames: Option<u8>,   // 0..=25
    pub arnr_maxframes: Option<u8>,  // 0..=15
    pub arnr_strength: Option<u8>,   // 0..=6
    pub sharpness: Option<u8>,       // 0..=7
    pub threads: Option<u8>,         // 0..=16

    // Toggle
    pub auto_alt_ref: Option<bool>,
    pub enable_tpl: Option<bool>,
    pub row_mt: Option<bool>,
    pub frame_parallel: Option<bool>,

    // Bottom sheet
    pub aq_mode: Option<u8>,         // 0 | 1 | 2 | 3
    pub tune_content: Option<String>, // default | screen | film
    pub tile_columns: Option<u8>,    // 0..=6
    pub tile_rows: Option<u8>,       // 0..=2
}

#[derive(Debug, Clone, PartialEq, Eq)]
pub struct Vp9CodecOverrides {
    pub threads: u8,
    pub row_mt: bool,
    pub tile_columns: u8,
    pub tile_rows: u8,
    pub frame_parallel: bool,
}

#[derive(Debug, Clone, Default, PartialEq, Serialize, Deserialize)]
#[serde(default)]
pub struct MediaCodecAdvanced {
    pub tag_hvc1: Option<bool>,
    pub bitrate_mode: Option<String>, // vbr | cbr
}

// --- Helper merge parameter colon-separated & flag VP9 ---

fn split_colon(raw: Option<&str>) -> Vec<String> {
    raw.map(|s| {
        s.split(':')
            .map(str::trim)
            .filter(|t| !t.is_empty())
            .map(str::to_string)
            .collect()
    })
    .unwrap_or_default()
}

fn find_param<'a>(parts: &'a [String], key: &str) -> Option<&'a str> {
    let prefix = format!("{}= ", key.to_ascii_lowercase());
    let prefix = prefix.trim_end();
    parts.iter().find_map(|p| {
        let lower = p.to_ascii_lowercase();
        if lower.starts_with(prefix) {
            Some(&p[prefix.len()..])
        } else {
            None
        }
    })
}

fn set_param_aliases(parts: &mut Vec<String>, aliases: &[&str], key: &str, value: &str) {
    parts.retain(|p| {
        let pl = p.to_ascii_lowercase();
        !aliases.iter().any(|a| {
            let al = a.to_ascii_lowercase();
            pl == al || pl.starts_with(&format!("{al}="))
        })
    });
    parts.push(format!("{key}={value}"));
}

fn set_param_if_missing(parts: &mut Vec<String>, key: &str, value: &str) {
    if find_param(parts, key).is_none() {
        parts.push(format!("{key}={value}"));
    }
}

fn set_vp9_flag(pairs: &mut Vec<(String, String)>, key: &str, value: &str) {
    let norm = key.trim().trim_start_matches('-').to_ascii_lowercase();
    if let Some(entry) = pairs.iter_mut().find(|(k, _)| k == &norm) {
        entry.1 = value.to_string();
    } else {
        pairs.push((norm, value.to_string()));
    }
}

fn parse_pair_f32(raw: Option<&str>, fallback_a: f32, fallback_b: f32) -> (f32, f32) {
    if let Some((a, b)) = raw.and_then(|s| s.split_once(',')) {
        (
            a.trim().parse().unwrap_or(fallback_a),
            b.trim().parse().unwrap_or(fallback_b),
        )
    } else {
        (fallback_a, fallback_b)
    }
}

fn parse_pair_i8(raw: Option<&str>, fallback_a: i8, fallback_b: i8) -> (i8, i8) {
    if let Some((a, b)) = raw.and_then(|s| s.split_once(',')) {
        (
            a.trim().parse().unwrap_or(fallback_a),
            b.trim().parse().unwrap_or(fallback_b),
        )
    } else {
        (fallback_a, fallback_b)
    }
}

impl VideoAdvancedConfig {
    pub fn resolve_hvc1_tag(&self, fallback: bool) -> bool {
        self.x265.tag_hvc1.unwrap_or(fallback)
    }

    pub fn resolve_mediacodec_hvc1_tag(&self, fallback: bool) -> bool {
        self.mediacodec.tag_hvc1.unwrap_or(fallback)
    }

    pub fn resolve_mediacodec_bitrate_mode<'a>(&self, fallback: &'a str) -> &'static str {
        let pick = self.mediacodec.bitrate_mode.as_deref().unwrap_or(fallback);
        if pick.trim().eq_ignore_ascii_case("cbr") { "cbr" } else { "vbr" }
    }

    pub fn resolve_vp9_codec_flags(&self, default_tile_cols: u8) -> Vp9CodecOverrides {
        Vp9CodecOverrides {
            threads: self.vp9.threads.unwrap_or(0).min(16),
            row_mt: self.vp9.row_mt.unwrap_or(true),
            tile_columns: self.vp9.tile_columns.unwrap_or(default_tile_cols).min(6),
            tile_rows: self.vp9.tile_rows.unwrap_or(0).min(2),
            frame_parallel: self.vp9.frame_parallel.unwrap_or(false),
        }
    }

    pub fn merge_x264_params(&self, base_params: Option<&str>, is_cbr: bool) -> Option<String> {
        let mut parts = split_colon(base_params);
        let x = &self.x264;

        if let Some(v) = x.ref_frames { set_param_aliases(&mut parts, &["ref"], "ref", &v.clamp(1, 16).to_string()); }
        if let Some(v) = x.bframes { set_param_aliases(&mut parts, &["bframes"], "bframes", &v.min(16).to_string()); }
        if let Some(v) = x.rc_lookahead { set_param_aliases(&mut parts, &["rc-lookahead"], "rc-lookahead", &v.min(250).to_string()); }
        if let Some(v) = x.merange { set_param_aliases(&mut parts, &["merange"], "merange", &v.clamp(4, 64).to_string()); }
        if let Some(v) = x.aq_strength { set_param_aliases(&mut parts, &["aq-strength"], "aq-strength", &format!("{:.2}", v.clamp(0.0, 3.0))); }
        if x.psy_rd.is_some() || x.psy_trellis.is_some() {
            let (base_rd, base_tr) = parse_pair_f32(find_param(&parts, "psy-rd"), 1.0, 0.0);
            let rd = x.psy_rd.unwrap_or(base_rd).clamp(0.0, 3.0);
            let tr = x.psy_trellis.unwrap_or(base_tr).clamp(0.0, 3.0);
            set_param_aliases(&mut parts, &["psy-rd"], "psy-rd", &format!("{rd:.2},{tr:.2}"));
        }
        if x.deblock_alpha.is_some() || x.deblock_beta.is_some() {
            let (base_a, base_b) = parse_pair_i8(find_param(&parts, "deblock"), 0, 0);
            let a = x.deblock_alpha.unwrap_or(base_a).clamp(-6, 6);
            let b = x.deblock_beta.unwrap_or(base_b).clamp(-6, 6);
            set_param_aliases(&mut parts, &["deblock"], "deblock", &format!("{a},{b}"));
        }

        if let Some(b) = x.weightb { set_param_aliases(&mut parts, &["weightb"], "weightb", if b { "1" } else { "0" }); }
        if let Some(b) = x.mixed_refs { set_param_aliases(&mut parts, &["mixed-refs"], "mixed-refs", if b { "1" } else { "0" }); }
        if let Some(b) = x.dct8x8 { set_param_aliases(&mut parts, &["8x8dct"], "8x8dct", if b { "1" } else { "0" }); }
        if let Some(b) = x.dct_decimate {
            let (k, v) = if b { ("dct-decimate", "1") } else { ("no-dct-decimate", "1") };
            set_param_aliases(&mut parts, &["dct-decimate", "no-dct-decimate"], k, v);
        }
        if let Some(b) = x.fast_pskip {
            let (k, v) = if b { ("fast-pskip", "1") } else { ("no-fast-pskip", "1") };
            set_param_aliases(&mut parts, &["fast-pskip", "no-fast-pskip"], k, v);
        }
        if let Some(b) = x.open_gop { set_param_aliases(&mut parts, &["open-gop"], "open-gop", if b { "1" } else { "0" }); }

        if let Some(v) = x.b_adapt { set_param_aliases(&mut parts, &["b-adapt"], "b-adapt", &v.min(2).to_string()); }
        if let Some(ref s) = x.b_pyramid {
            let v = match s.trim() { "strict" => "strict", "normal" => "normal", _ => "none" };
            set_param_aliases(&mut parts, &["b-pyramid"], "b-pyramid", v);
        }
        if let Some(ref s) = x.direct {
            let v = match s.trim() { "none" => "none", "spatial" => "spatial", "temporal" => "temporal", _ => "auto" };
            set_param_aliases(&mut parts, &["direct"], "direct", v);
        }
        if let Some(v) = x.weightp { set_param_aliases(&mut parts, &["weightp"], "weightp", &v.min(2).to_string()); }
        if let Some(ref s) = x.partitions {
            let v = match s.trim() {
                "none" => "none",
                "default" => "p8x8,b8x8,i8x8,i4x4",
                "all" => "all",
                other if !other.is_empty() => other,
                _ => "all",
            };
            set_param_aliases(&mut parts, &["partitions"], "partitions", v);
        }
        if let Some(v) = x.aq_mode { set_param_aliases(&mut parts, &["aq-mode"], "aq-mode", &v.min(3).to_string()); }
        if let Some(v) = x.trellis { set_param_aliases(&mut parts, &["trellis"], "trellis", &v.min(2).to_string()); }
        if let Some(ref s) = x.me {
            let v = match s.trim() { "dia" => "dia", "hex" => "hex", "esa" => "esa", "tesa" => "tesa", _ => "umh" };
            set_param_aliases(&mut parts, &["me"], "me", v);
        }
        if let Some(v) = x.subme { set_param_aliases(&mut parts, &["subme"], "subme", &v.min(11).to_string()); }

        if let Some((cp, tr, cm)) = self.filter.resolved_color_space().as_x26x_tags() {
            set_param_if_missing(&mut parts, "colorprim", cp);
            set_param_if_missing(&mut parts, "transfer", tr);
            set_param_if_missing(&mut parts, "colormatrix", cm);
        }
        if let Some(val) = self.filter.resolved_color_range().as_x264_str() {
            set_param_if_missing(&mut parts, "fullrange", val);
        }
        if is_cbr {
            set_param_aliases(&mut parts, &["nal-hrd"], "nal-hrd", "cbr");
            set_param_aliases(&mut parts, &["force-cfr"], "force-cfr", "1");
        }

        if parts.is_empty() { None } else { Some(parts.join(":")) }
    }

    pub fn merge_x265_params(
        &self,
        base_params: Option<&str>,
        is_cbr: bool,
        pass_info: Option<(u8, &str)>,
    ) -> Option<String> {
        let mut parts = split_colon(base_params);
        let x = &self.x265;

        if let Some(v) = x.ref_frames { set_param_aliases(&mut parts, &["ref"], "ref", &v.clamp(1, 16).to_string()); }
        if let Some(v) = x.bframes { set_param_aliases(&mut parts, &["bframes"], "bframes", &v.min(16).to_string()); }
        if let Some(v) = x.rc_lookahead { set_param_aliases(&mut parts, &["rc-lookahead"], "rc-lookahead", &v.min(250).to_string()); }
        if let Some(v) = x.merange { set_param_aliases(&mut parts, &["merange"], "merange", &v.min(92).to_string()); }
        if let Some(v) = x.aq_strength { set_param_aliases(&mut parts, &["aq-strength"], "aq-strength", &format!("{:.2}", v.clamp(0.0, 3.0))); }
        if let Some(v) = x.psy_rd { set_param_aliases(&mut parts, &["psy-rd"], "psy-rd", &format!("{:.2}", v.clamp(0.0, 5.0))); }
        if let Some(v) = x.psy_rdoq { set_param_aliases(&mut parts, &["psy-rdoq"], "psy-rdoq", &format!("{:.2}", v.clamp(0.0, 50.0))); }
        if x.deblock_alpha.is_some() || x.deblock_beta.is_some() {
            let (base_a, base_b) = parse_pair_i8(find_param(&parts, "deblock"), 0, 0);
            let a = x.deblock_alpha.unwrap_or(base_a).clamp(-6, 6);
            let b = x.deblock_beta.unwrap_or(base_b).clamp(-6, 6);
            set_param_aliases(&mut parts, &["deblock"], "deblock", &format!("{a},{b}"));
        }
        if let Some(v) = x.frame_threads { set_param_aliases(&mut parts, &["frame-threads"], "frame-threads", &v.min(16).to_string()); }

        if let Some(b) = x.sao {
            let (k, v) = if b { ("sao", "1") } else { ("no-sao", "1") };
            set_param_aliases(&mut parts, &["sao", "no-sao"], k, v);
        }
        if let Some(b) = x.strong_intra_smoothing {
            let (k, v) = if b { ("strong-intra-smoothing", "1") } else { ("no-strong-intra-smoothing", "1") };
            set_param_aliases(&mut parts, &["strong-intra-smoothing", "no-strong-intra-smoothing"], k, v);
        }
        if let Some(b) = x.tskip { set_param_aliases(&mut parts, &["tskip"], "tskip", if b { "1" } else { "0" }); }
        if let Some(b) = x.early_skip { set_param_aliases(&mut parts, &["early-skip"], "early-skip", if b { "1" } else { "0" }); }
        if let Some(b) = x.fast_intra { set_param_aliases(&mut parts, &["fast-intra"], "fast-intra", if b { "1" } else { "0" }); }
        if let Some(b) = x.limit_modes { set_param_aliases(&mut parts, &["limit-modes"], "limit-modes", if b { "1" } else { "0" }); }
        if let Some(b) = x.wpp { set_param_aliases(&mut parts, &["wpp"], "wpp", if b { "1" } else { "0" }); }
        if let Some(b) = x.open_gop { set_param_aliases(&mut parts, &["open-gop"], "open-gop", if b { "1" } else { "0" }); }

        if let Some(v) = x.b_adapt { set_param_aliases(&mut parts, &["b-adapt"], "b-adapt", &v.min(2).to_string()); }
        if let Some(v) = x.aq_mode { set_param_aliases(&mut parts, &["aq-mode"], "aq-mode", &v.min(4).to_string()); }
        if let Some(v) = x.qg_size {
            if matches!(v, 8 | 16 | 32 | 64) {
                set_param_aliases(&mut parts, &["qg-size"], "qg-size", &v.to_string());
            }
        }
        if let Some(v) = x.rdoq_level { set_param_aliases(&mut parts, &["rdoq-level"], "rdoq-level", &v.min(2).to_string()); }
        if let Some(ref s) = x.me {
            let v = match s.trim() { "dia" => "dia", "hex" => "hex", "star" => "star", "sea" => "sea", "full" => "full", _ => "umh" };
            set_param_aliases(&mut parts, &["me"], "me", v);
        }
        if let Some(v) = x.subme { set_param_aliases(&mut parts, &["subme"], "subme", &v.min(7).to_string()); }
        if let Some(v) = x.limit_refs { set_param_aliases(&mut parts, &["limit-refs"], "limit-refs", &v.min(3).to_string()); }
        if let Some(v) = x.rskip { set_param_aliases(&mut parts, &["rskip"], "rskip", &v.min(2).to_string()); }
        if let Some(ref s) = x.pools {
            let clean = s.trim();
            if !clean.is_empty() && !clean.contains([':', ' ', '\n', '\r']) {
                set_param_aliases(&mut parts, &["pools"], "pools", clean);
            }
        }

        if let Some((cp, tr, cm)) = self.filter.resolved_color_space().as_x26x_tags() {
            set_param_if_missing(&mut parts, "colorprim", cp);
            set_param_if_missing(&mut parts, "transfer", tr);
            set_param_if_missing(&mut parts, "colormatrix", cm);
        }
        if let Some(val) = self.filter.resolved_color_range().as_x265_str() {
            set_param_if_missing(&mut parts, "range", val);
        }
        if is_cbr {
            set_param_aliases(&mut parts, &["strict-cbr"], "strict-cbr", "1");
        }
        if let Some((num, stats_path)) = pass_info {
            set_param_aliases(&mut parts, &["pass"], "pass", &num.to_string());
            set_param_aliases(&mut parts, &["stats"], "stats", stats_path);
        }

        if parts.is_empty() { None } else { Some(parts.join(":")) }
    }

    pub fn merge_svtav1_params(&self, base_params: Option<&str>, rc_mode: Option<u8>) -> Option<String> {
        let mut parts = split_colon(base_params);
        let s = &self.svtav1;

        if let Some(v) = s.lookahead { set_param_aliases(&mut parts, &["lookahead"], "lookahead", &v.min(120).to_string()); }
        if s.qm_min.is_some() || s.qm_max.is_some() {
            let base_min = find_param(&parts, "qm-min").and_then(|v| v.parse().ok()).unwrap_or(0u8);
            let base_max = find_param(&parts, "qm-max").and_then(|v| v.parse().ok()).unwrap_or(15u8);
            let qmin = s.qm_min.unwrap_or(base_min).min(15);
            let qmax = s.qm_max.unwrap_or(base_max).min(15).max(qmin);
            set_param_aliases(&mut parts, &["qm-min"], "qm-min", &qmin.to_string());
            set_param_aliases(&mut parts, &["qm-max"], "qm-max", &qmax.to_string());
        }
        if let Some(v) = s.film_grain { set_param_aliases(&mut parts, &["film-grain"], "film-grain", &v.min(50).to_string()); }

        if let Some(b) = s.enable_qm { set_param_aliases(&mut parts, &["enable-qm"], "enable-qm", if b { "1" } else { "0" }); }
        if let Some(b) = s.enable_overlays { set_param_aliases(&mut parts, &["enable-overlays"], "enable-overlays", if b { "1" } else { "0" }); }
        if let Some(b) = s.scd { set_param_aliases(&mut parts, &["scd"], "scd", if b { "1" } else { "0" }); }
        if let Some(b) = s.enable_tf { set_param_aliases(&mut parts, &["enable-tf"], "enable-tf", if b { "1" } else { "0" }); }
        if let Some(b) = s.enable_dlf { set_param_aliases(&mut parts, &["enable-dlf"], "enable-dlf", if b { "1" } else { "0" }); }
        if let Some(b) = s.enable_restoration { set_param_aliases(&mut parts, &["enable-restoration"], "enable-restoration", if b { "1" } else { "0" }); }
        if let Some(b) = s.enable_cdef { set_param_aliases(&mut parts, &["enable-cdef"], "enable-cdef", if b { "1" } else { "0" }); }
        if let Some(b) = s.film_grain_denoise { set_param_aliases(&mut parts, &["film-grain-denoise"], "film-grain-denoise", if b { "1" } else { "0" }); }

        if let Some(v) = s.tune { set_param_aliases(&mut parts, &["tune"], "tune", &v.min(2).to_string()); }
        if let Some(v) = s.fast_decode { set_param_aliases(&mut parts, &["fast-decode"], "fast-decode", &v.min(2).to_string()); }
        if let Some(v) = s.scm { set_param_aliases(&mut parts, &["scm"], "scm", &v.min(2).to_string()); }

        if let Some((cp, tr, cm)) = self.filter.resolved_color_space().as_svtav1_tags() {
            set_param_if_missing(&mut parts, "color-primaries", cp);
            set_param_if_missing(&mut parts, "transfer-characteristics", tr);
            set_param_if_missing(&mut parts, "matrix-coefficients", cm);
        }
        if let Some(val) = self.filter.resolved_color_range().as_svtav1_str() {
            set_param_if_missing(&mut parts, "color-range", val);
        }
        if let Some(rc) = rc_mode {
            set_param_aliases(&mut parts, &["rc"], "rc", &rc.to_string());
        }

        if parts.is_empty() { None } else { Some(parts.join(":")) }
    }

    pub fn merge_vp9_flags(
        &self,
        mut pairs: Vec<(String, String)>,
        is_alpha: bool,
        is_realtime: bool,
    ) -> Vec<String> {
        let v = &self.vp9;

        if let Some(val) = v.lag_in_frames { set_vp9_flag(&mut pairs, "lag-in-frames", &val.min(25).to_string()); }
        if let Some(val) = v.arnr_maxframes { set_vp9_flag(&mut pairs, "arnr-maxframes", &val.min(15).to_string()); }
        if let Some(val) = v.arnr_strength { set_vp9_flag(&mut pairs, "arnr-strength", &val.min(6).to_string()); }
        if let Some(val) = v.sharpness { set_vp9_flag(&mut pairs, "sharpness", &val.min(7).to_string()); }
        if let Some(b) = v.auto_alt_ref { set_vp9_flag(&mut pairs, "auto-alt-ref", if b { "1" } else { "0" }); }
        if let Some(b) = v.enable_tpl { set_vp9_flag(&mut pairs, "enable-tpl", if b { "1" } else { "0" }); }
        if let Some(val) = v.aq_mode { set_vp9_flag(&mut pairs, "aq-mode", &val.min(3).to_string()); }
        if let Some(ref s) = v.tune_content {
            let tc = match s.trim() { "screen" => "screen", "film" => "film", _ => "default" };
            set_vp9_flag(&mut pairs, "tune-content", tc);
        }

        // Pengaman wajib
        if is_alpha {
            set_vp9_flag(&mut pairs, "auto-alt-ref", "0");
        }
        if is_realtime {
            set_vp9_flag(&mut pairs, "lag-in-frames", "0");
            set_vp9_flag(&mut pairs, "auto-alt-ref", "0");
        }

        let mut args = Vec::with_capacity(pairs.len() * 2);
        for (k, val) in pairs {
            args.push(format!("-{k}"));
            args.push(val);
        }
        args
    }
}
