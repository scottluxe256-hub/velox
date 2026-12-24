use serde::{Deserialize, Serialize};

use super::images::ImageCodec;

/// Preset warna swatch cepat untuk bottom sheet `bg_color` (selaras dengan `normalize_bg_color` di `images.rs`)
pub const BG_COLOR_PRESETS: &[(&str, &str)] = &[
    ("Putih", "#FFFFFF"),
    ("Hitam", "#000000"),
    ("Abu-abu", "#808080"),
    ("Merah", "#FF0000"),
    ("Hijau", "#00FF00"),
    ("Biru", "#0000FF"),
];

/// Konfigurasi lanjutan mode foto / gambar.
/// Dipasang di `PresetConfig` (Rust `lib.rs`) sebagai `pub photo_advanced: Option<PhotoAdvancedConfig>`.
#[derive(Debug, Clone, Default, PartialEq, Serialize, Deserialize)]
#[serde(default)]
pub struct PhotoAdvancedConfig {
    pub common: PhotoCommonAdvanced,
    pub avif: AvifAdvanced,
    pub heic: HeicAdvanced,
    pub jpg: JpgAdvanced,
    pub png: PngAdvanced,
}

impl PhotoAdvancedConfig {
    /// Validasi seluruh field sekaligus sebelum command FFmpeg dirakit.
    pub fn validate(&self) -> Result<(), String> {
        self.common.validate()?;
        self.avif.validate()?;
        self.heic.validate()?;
        self.jpg.validate()?;
        self.png.validate()?;
        Ok(())
    }

    /// `strip_metadata` efektif: khusus HEIC selalu `true` karena bitstream raw `-f hevc` bebas EXIF.
    pub fn effective_strip_metadata(&self, codec: ImageCodec, fallback: bool) -> bool {
        if codec == ImageCodec::Heic {
            true
        } else {
            self.common.strip_metadata.unwrap_or(fallback)
        }
    }

    pub fn effective_lossless(&self, fallback: bool) -> bool {
        self.common.manual_lossless.unwrap_or(fallback)
    }

    pub fn effective_keep_alpha(&self, fallback: bool) -> bool {
        self.common.keep_alpha.unwrap_or(fallback)
    }

    pub fn effective_scale_algo<'a>(&'a self, fallback: Option<&'a str>) -> Option<&'a str> {
        self.common
            .scale_algo
            .map(PhotoScaleAlgo::as_ffmpeg_str)
            .or(fallback)
    }

    pub fn effective_bit_depth(&self, fallback: Option<u8>) -> Option<u8> {
        self.common.bit_depth.or(fallback)
    }

    pub fn effective_chroma<'a>(&'a self, fallback: Option<&'a str>) -> Option<&'a str> {
        self.common
            .chroma
            .map(PhotoChroma::as_param_str)
            .or(fallback)
    }
}

// ---------------------------------------------------------------------------
// 1. Umum (Filter, Transparansi, Warna Latar Hex + RGB Slider)
// ---------------------------------------------------------------------------

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub struct RgbColor {
    pub r: u8,
    pub g: u8,
    pub b: u8,
}

impl Default for RgbColor {
    fn default() -> Self {
        Self {
            r: 255,
            g: 255,
            b: 255,
        }
    }
}

impl RgbColor {
    pub const fn new(r: u8, g: u8, b: u8) -> Self {
        Self { r, g, b }
    }

    /// Format standar UI & JSON: `#RRGGBB`
    pub fn to_hex_string(self) -> String {
        format!("#{:02X}{:02X}{:02X}", self.r, self.g, self.b)
    }

    /// Format filter FFmpeg (`drawbox`): `0xRRGGBB`
    pub fn to_ffmpeg_color(self) -> String {
        format!("0x{:02X}{:02X}{:02X}", self.r, self.g, self.b)
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum PhotoScaleAlgo {
    Lanczos,
    Bicubic,
    Bilinear,
    #[serde(alias = "nearest")]
    Neighbor,
    Area,
    Spline,
}

impl PhotoScaleAlgo {
    pub const fn as_ffmpeg_str(self) -> &'static str {
        match self {
            Self::Lanczos => "lanczos",
            Self::Bicubic => "bicubic",
            Self::Bilinear => "bilinear",
            Self::Neighbor => "neighbor",
            Self::Area => "area",
            Self::Spline => "spline",
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum PhotoChroma {
    #[serde(rename = "420", alias = "4:2:0", alias = "yuv420")]
    Yuv420,
    #[serde(rename = "422", alias = "4:2:2", alias = "yuv422")]
    Yuv422,
    #[serde(rename = "444", alias = "4:4:4", alias = "yuv444")]
    Yuv444,
}

impl PhotoChroma {
    pub const fn as_param_str(self) -> &'static str {
        match self {
            Self::Yuv420 => "420",
            Self::Yuv422 => "422",
            Self::Yuv444 => "444",
        }
    }
}

#[derive(Debug, Clone, Default, PartialEq, Eq, Serialize, Deserialize)]
#[serde(default)]
pub struct PhotoCommonAdvanced {
    /// Bottom sheet: lanczos / bicubic / bilinear / neighbor / area / spline
    pub scale_algo: Option<PhotoScaleAlgo>,
    /// Bottom sheet (AVIF & HEIC): None = Auto/preset, Some(8) | Some(10)
    pub bit_depth: Option<u8>,
    /// Bottom sheet (AVIF, JPG, HEIC): None = Auto/preset, "420" | "422" | "444"
    pub chroma: Option<PhotoChroma>,
    /// Toggle: paksa lossless (di PNG otomatis matikan PNG-8)
    pub manual_lossless: Option<bool>,
    /// Toggle: pertahankan channel transparansi kalau input punya alpha
    pub keep_alpha: Option<bool>,
    /// Toggle: hapus EXIF/GPS (selalu dikunci ON untuk HEIC)
    pub strip_metadata: Option<bool>,
    /// Bottom sheet swatch / input hex: `#RRGGBB`, `#RGB`, `0xRRGGBB`, atau nama dasar warna
    pub bg_color: Option<String>,
    /// Opsional slider RGB di bottom sheet `bg_color`.
    /// Kalau `Some`, nilainya diprioritaskan lalu dikonversi otomatis ke `#RRGGBB` / `0xRRGGBB`.
    pub bg_rgb: Option<RgbColor>,
}

impl PhotoCommonAdvanced {
    pub fn validate(&self) -> Result<(), String> {
        if let Some(depth) = self.bit_depth {
            if depth != 8 && depth != 10 {
                return Err(format!(
                    "bit_depth '{depth}' tidak valid (gunakan 8 atau 10)."
                ));
            }
        }
        if self.bg_rgb.is_none() {
            if let Some(raw) = self.bg_color.as_deref().map(str::trim).filter(|s| !s.is_empty()) {
                parse_bg_color_to_rgb(raw)?;
            }
        }
        Ok(())
    }

    /// Ambil warna latar efektif dalam format `#RRGGBB` (siap dikirim/disinkronkan dengan UI).
    pub fn effective_bg_hex(&self) -> Result<Option<String>, String> {
        if let Some(rgb) = self.bg_rgb {
            return Ok(Some(rgb.to_hex_string()));
        }
        if let Some(raw) = self.bg_color.as_deref().map(str::trim).filter(|s| !s.is_empty()) {
            let rgb = parse_bg_color_to_rgb(raw)?;
            return Ok(Some(rgb.to_hex_string()));
        }
        Ok(None)
    }

    /// Ambil warna latar efektif dalam format `0xRRGGBB` (siap masuk filter `drawbox` FFmpeg).
    pub fn effective_bg_ffmpeg(&self, fallback: Option<&str>) -> Result<Option<String>, String> {
        if let Some(rgb) = self.bg_rgb {
            return Ok(Some(rgb.to_ffmpeg_color()));
        }
        let chosen = self
            .bg_color
            .as_deref()
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .or_else(|| fallback.map(str::trim).filter(|s| !s.is_empty()));
        match chosen {
            Some(raw) => Ok(Some(parse_bg_color_to_rgb(raw)?.to_ffmpeg_color())),
            None => Ok(None),
        }
    }
}

/// Parse input warna (`#RRGGBB`, `#RGB`, `0xRRGGBB`, `RRGGBB`, atau nama dasar) ke `RgbColor`.
/// Catatan: `"transparent"` sengaja ditolak karena transparansi diatur toggle `keep_alpha`.
pub fn parse_bg_color_to_rgb(raw: &str) -> Result<RgbColor, String> {
    let cleaned = raw.trim();
    if cleaned.is_empty() {
        return Err("bg_color tidak boleh kosong.".to_string());
    }

    let named = match cleaned.to_ascii_lowercase().as_str() {
        "white" => Some(RgbColor::new(255, 255, 255)),
        "black" => Some(RgbColor::new(0, 0, 0)),
        "gray" | "grey" => Some(RgbColor::new(128, 128, 128)),
        "red" => Some(RgbColor::new(255, 0, 0)),
        "green" => Some(RgbColor::new(0, 255, 0)),
        "blue" => Some(RgbColor::new(0, 0, 255)),
        _ => None,
    };
    if let Some(rgb) = named {
        return Ok(rgb);
    }

    let hex = cleaned
        .strip_prefix('#')
        .or_else(|| cleaned.strip_prefix("0x"))
        .or_else(|| cleaned.strip_prefix("0X"))
        .unwrap_or(cleaned);

    if hex.len() == 6 && hex.bytes().all(|b| b.is_ascii_hexdigit()) {
        let r = u8::from_str_radix(&hex[0..2], 16)
            .map_err(|_| format!("bg_color '{cleaned}' tidak valid."))?;
        let g = u8::from_str_radix(&hex[2..4], 16)
            .map_err(|_| format!("bg_color '{cleaned}' tidak valid."))?;
        let b = u8::from_str_radix(&hex[4..6], 16)
            .map_err(|_| format!("bg_color '{cleaned}' tidak valid."))?;
        return Ok(RgbColor::new(r, g, b));
    }

    if hex.len() == 3 && hex.bytes().all(|b| b.is_ascii_hexdigit()) {
        let bytes = hex.as_bytes();
        let expand = |ch: u8| -> Result<u8, String> {
            let v = hex_nibble(ch)
                .ok_or_else(|| format!("bg_color '{cleaned}' tidak valid."))?;
            Ok((v << 4) | v)
        };
        return Ok(RgbColor::new(
            expand(bytes[0])?,
            expand(bytes[1])?,
            expand(bytes[2])?,
        ));
    }

    Err(format!(
        "bg_color '{cleaned}' tidak valid (gunakan format hex #RRGGBB, misalnya #FFFFFF)."
    ))
}

fn hex_nibble(b: u8) -> Option<u8> {
    match b {
        b'0'..=b'9' => Some(b - b'0'),
        b'a'..=b'f' => Some(b - b'a' + 10),
        b'A'..=b'F' => Some(b - b'A' + 10),
        _ => None,
    }
}

// ---------------------------------------------------------------------------
// 2. AVIF (`libaom-av1` -> `-aom-params`)
// ---------------------------------------------------------------------------

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum AvifAqMode {
    #[serde(alias = "0", alias = "off")]
    None,
    #[serde(alias = "1")]
    Variance,
    #[serde(alias = "2")]
    Complexity,
    #[serde(alias = "3", alias = "cyclic")]
    CyclicRefresh,
}

impl AvifAqMode {
    pub const fn as_param_str(self) -> &'static str {
        match self {
            Self::None => "0",
            Self::Variance => "1",
            Self::Complexity => "2",
            Self::CyclicRefresh => "3",
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum AvifDeltaQMode {
    #[serde(alias = "0")]
    Off,
    #[serde(alias = "1", alias = "variance")]
    Objective,
    #[serde(alias = "2")]
    Perceptual,
    #[serde(alias = "3")]
    Hdr,
}

impl AvifDeltaQMode {
    pub const fn as_param_str(self) -> &'static str {
        match self {
            Self::Off => "0",
            Self::Objective => "1",
            Self::Perceptual => "2",
            Self::Hdr => "3",
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum AvifTune {
    Ssim,
    Psnr,
}

impl AvifTune {
    pub const fn as_param_str(self) -> &'static str {
        match self {
            Self::Ssim => "ssim",
            Self::Psnr => "psnr",
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum AvifTuneContent {
    Default,
    Screen,
    Film,
}

impl AvifTuneContent {
    pub const fn as_param_str(self) -> &'static str {
        match self {
            Self::Default => "default",
            Self::Screen => "screen",
            Self::Film => "film",
        }
    }
}

#[derive(Debug, Clone, Default, PartialEq, Eq, Serialize, Deserialize)]
#[serde(default)]
pub struct AvifAdvanced {
    // Toggle
    pub enable_qm: Option<bool>,
    pub enable_cdef: Option<bool>,
    pub enable_restoration: Option<bool>,
    pub enable_palette: Option<bool>,
    pub enable_intrabc: Option<bool>,
    // Slider
    /// 0..=15
    pub qm_min: Option<u8>,
    /// 0..=15
    pub qm_max: Option<u8>,
    /// 0..=7
    pub sharpness: Option<u8>,
    // Bottom sheet
    pub aq_mode: Option<AvifAqMode>,
    pub deltaq_mode: Option<AvifDeltaQMode>,
    pub tune: Option<AvifTune>,
    pub tune_content: Option<AvifTuneContent>,
}

impl AvifAdvanced {
    pub fn validate(&self) -> Result<(), String> {
        if let Some(v) = self.qm_min {
            if v > 15 {
                return Err(format!("AVIF qm_min '{v}' di luar batas 0..=15."));
            }
        }
        if let Some(v) = self.qm_max {
            if v > 15 {
                return Err(format!("AVIF qm_max '{v}' di luar batas 0..=15."));
            }
        }
        if let (Some(lo), Some(hi)) = (self.qm_min, self.qm_max) {
            if lo > hi {
                return Err(format!(
                    "AVIF qm_min ({lo}) tidak boleh lebih besar dari qm_max ({hi})."
                ));
            }
        }
        if let Some(v) = self.sharpness {
            if v > 7 {
                return Err(format!("AVIF sharpness '{v}' di luar batas 0..=7."));
            }
        }
        Ok(())
    }

    /// Terapkan override UI ke daftar pasangan `-aom-params`.
    /// Panggil setelah base preset diisi, sebelum `lossless=1` override final (jika ada).
    pub fn apply_to_aom_params(
        &self,
        pairs: &mut Vec<(String, String)>,
        lossless: bool,
    ) -> Result<(), String> {
        self.validate()?;

        // Quantization matrix tidak relevan saat mode lossless
        if !lossless {
            if let Some(v) = self.enable_qm {
                set_kv(pairs, "enable-qm", bool_flag(v));
            }
            if let Some(v) = self.qm_min {
                set_kv(pairs, "qm-min", v.to_string());
            }
            if let Some(v) = self.qm_max {
                set_kv(pairs, "qm-max", v.to_string());
            }
            if let (Some(lo), Some(hi)) = (
                get_kv(pairs, "qm-min").and_then(|s| s.parse::<u8>().ok()),
                get_kv(pairs, "qm-max").and_then(|s| s.parse::<u8>().ok()),
            ) {
                if lo > hi {
                    return Err(format!(
                        "AVIF qm-min ({lo}) tidak boleh lebih besar dari qm-max ({hi})."
                    ));
                }
            }
        }

        if let Some(v) = self.enable_cdef {
            set_kv(pairs, "enable-cdef", bool_flag(v));
        }
        if let Some(v) = self.enable_restoration {
            set_kv(pairs, "enable-restoration", bool_flag(v));
        }
        if let Some(v) = self.enable_palette {
            set_kv(pairs, "enable-palette", bool_flag(v));
        }
        if let Some(v) = self.enable_intrabc {
            set_kv(pairs, "enable-intrabc", bool_flag(v));
        }
        if let Some(v) = self.sharpness {
            set_kv(pairs, "sharpness", v.to_string());
        }
        if let Some(v) = self.aq_mode {
            set_kv(pairs, "aq-mode", v.as_param_str().to_string());
        }
        if let Some(v) = self.deltaq_mode {
            set_kv(pairs, "deltaq-mode", v.as_param_str().to_string());
        }
        if let Some(v) = self.tune {
            set_kv(pairs, "tune", v.as_param_str().to_string());
        }
        if let Some(v) = self.tune_content {
            set_kv(pairs, "tune-content", v.as_param_str().to_string());
        }

        Ok(())
    }
}

// ---------------------------------------------------------------------------
// 3. HEIC (`libx265` -> `-x265-params`; parameter still wajib tetap dikunci di `heic_params.rs`)
// ---------------------------------------------------------------------------

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum HeicAqMode {
    #[serde(alias = "0", alias = "off")]
    Disabled,
    #[serde(alias = "1")]
    Variance,
    #[serde(alias = "2")]
    AutoVariance,
    #[serde(alias = "3", alias = "dark_bias")]
    AutoVarianceDarkBias,
    #[serde(alias = "4", alias = "edge")]
    AutoVarianceEdge,
}

impl HeicAqMode {
    pub const fn as_param_str(self) -> &'static str {
        match self {
            Self::Disabled => "0",
            Self::Variance => "1",
            Self::AutoVariance => "2",
            Self::AutoVarianceDarkBias => "3",
            Self::AutoVarianceEdge => "4",
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum HeicRdoqLevel {
    #[serde(rename = "0", alias = "off")]
    Level0,
    #[serde(rename = "1", alias = "basic")]
    Level1,
    #[serde(rename = "2", alias = "full")]
    Level2,
}

impl HeicRdoqLevel {
    pub const fn as_param_str(self) -> &'static str {
        match self {
            Self::Level0 => "0",
            Self::Level1 => "1",
            Self::Level2 => "2",
        }
    }
}

#[derive(Debug, Clone, Default, PartialEq, Serialize, Deserialize)]
#[serde(default)]
pub struct HeicAdvanced {
    // Toggle
    pub sao: Option<bool>,
    pub strong_intra_smoothing: Option<bool>,
    pub rect: Option<bool>,
    pub amp: Option<bool>,
    pub fast_intra: Option<bool>,
    pub tskip: Option<bool>,
    pub tskip_fast: Option<bool>,
    // Slider
    /// 0.0..=3.0
    pub aq_strength: Option<f32>,
    /// 0.0..=5.0
    pub psy_rd: Option<f32>,
    /// 0.0..=50.0
    pub psy_rdoq: Option<f32>,
    /// -6..=6 (komponen alpha dari `deblock=alpha,beta`)
    pub deblock_alpha: Option<i8>,
    /// -6..=6 (komponen beta dari `deblock=alpha,beta`)
    pub deblock_beta: Option<i8>,
    // Bottom sheet
    pub aq_mode: Option<HeicAqMode>,
    pub rdoq_level: Option<HeicRdoqLevel>,
    /// 1..=4
    pub tu_intra_depth: Option<u8>,
}

impl HeicAdvanced {
    pub fn validate(&self) -> Result<(), String> {
        if let Some(v) = self.aq_strength {
            if !v.is_finite() || !(0.0..=3.0).contains(&v) {
                return Err(format!(
                    "HEIC aq_strength '{v}' di luar batas 0.0..=3.0."
                ));
            }
        }
        if let Some(v) = self.psy_rd {
            if !v.is_finite() || !(0.0..=5.0).contains(&v) {
                return Err(format!("HEIC psy_rd '{v}' di luar batas 0.0..=5.0."));
            }
        }
        if let Some(v) = self.psy_rdoq {
            if !v.is_finite() || !(0.0..=50.0).contains(&v) {
                return Err(format!("HEIC psy_rdoq '{v}' di luar batas 0.0..=50.0."));
            }
        }
        if let Some(v) = self.deblock_alpha {
            if !(-6..=6).contains(&v) {
                return Err(format!("HEIC deblock_alpha '{v}' di luar batas -6..=6."));
            }
        }
        if let Some(v) = self.deblock_beta {
            if !(-6..=6).contains(&v) {
                return Err(format!("HEIC deblock_beta '{v}' di luar batas -6..=6."));
            }
        }
        if let Some(v) = self.tu_intra_depth {
            if !(1..=4).contains(&v) {
                return Err(format!(
                    "HEIC tu_intra_depth '{v}' di luar batas 1..=4."
                ));
            }
        }
        if self.rect == Some(false) && self.amp == Some(true) {
            return Err("HEIC amp=true membutuhkan rect=true.".to_string());
        }
        Ok(())
    }

    /// Terapkan override UI ke daftar pasangan `-x265-params`.
    /// WAJIB dipanggil SEBELUM `LOSSLESS_OVERRIDE` dan `STILL_MANDATORY` di `heic_params.rs`.
    pub fn apply_to_x265_params(
        &self,
        pairs: &mut Vec<(String, String)>,
        lossless: bool,
    ) -> Result<(), String> {
        self.validate()?;

        if let Some(v) = self.sao {
            if v {
                set_kv_aliases(pairs, &["sao", "no-sao"], "sao", "1".to_string());
            } else {
                set_kv_aliases(pairs, &["sao", "no-sao"], "no-sao", "1".to_string());
            }
        }
        if let Some(v) = self.strong_intra_smoothing {
            if v {
                set_kv_aliases(
                    pairs,
                    &["strong-intra-smoothing", "no-strong-intra-smoothing"],
                    "strong-intra-smoothing",
                    "1".to_string(),
                );
            } else {
                set_kv_aliases(
                    pairs,
                    &["strong-intra-smoothing", "no-strong-intra-smoothing"],
                    "no-strong-intra-smoothing",
                    "1".to_string(),
                );
            }
        }
        if let Some(v) = self.rect {
            set_kv(pairs, "rect", bool_flag(v));
        }
        if let Some(v) = self.amp {
            if v && get_kv(pairs, "rect") == Some("0") && self.rect.is_none() {
                set_kv(pairs, "rect", "1".to_string());
            }
            set_kv(pairs, "amp", bool_flag(v));
        }
        if let Some(v) = self.fast_intra {
            set_kv(pairs, "fast-intra", bool_flag(v));
        }
        if let Some(v) = self.tskip {
            set_kv(pairs, "tskip", bool_flag(v));
        }
        if let Some(v) = self.tskip_fast {
            set_kv(pairs, "tskip-fast", bool_flag(v));
        }

        if !lossless {
            if let Some(v) = self.aq_mode {
                set_kv(pairs, "aq-mode", v.as_param_str().to_string());
            }
            if let Some(v) = self.aq_strength {
                set_kv(pairs, "aq-strength", format!("{v:.2}"));
            }
            if let Some(v) = self.psy_rd {
                set_kv(pairs, "psy-rd", format!("{v:.2}"));
            }
            if let Some(v) = self.psy_rdoq {
                set_kv(pairs, "psy-rdoq", format!("{v:.2}"));
            }
            if let Some(v) = self.rdoq_level {
                set_kv(pairs, "rdoq-level", v.as_param_str().to_string());
            }
        }

        if self.deblock_alpha.is_some() || self.deblock_beta.is_some() {
            let (cur_a, cur_b) = get_kv(pairs, "deblock")
                .map(parse_deblock)
                .unwrap_or((0, 0));
            let a = self.deblock_alpha.unwrap_or(cur_a).clamp(-6, 6);
            let b = self.deblock_beta.unwrap_or(cur_b).clamp(-6, 6);
            set_kv(pairs, "deblock", format!("{a},{b}"));
        }

        if let Some(v) = self.tu_intra_depth {
            set_kv(pairs, "tu-intra-depth", v.to_string());
        }

        Ok(())
    }
}

fn parse_deblock(raw: &str) -> (i8, i8) {
    let mut parts = raw.split(',');
    let a = parts
        .next()
        .and_then(|s| s.trim().parse::<i8>().ok())
        .unwrap_or(0);
    let b = parts
        .next()
        .and_then(|s| s.trim().parse::<i8>().ok())
        .unwrap_or(a);
    (a, b)
}

// ---------------------------------------------------------------------------
// 4. JPG (`mjpeg`)
// ---------------------------------------------------------------------------

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum JpgMbd {
    Simple,
    Bits,
    Rd,
}

impl JpgMbd {
    pub const fn as_ffmpeg_str(self) -> &'static str {
        match self {
            Self::Simple => "simple",
            Self::Bits => "bits",
            Self::Rd => "rd",
        }
    }
}

#[derive(Debug, Clone, Default, PartialEq, Eq, Serialize, Deserialize)]
#[serde(default)]
pub struct JpgAdvanced {
    // Slider
    /// 2..=31
    pub qmin: Option<u8>,
    /// 2..=31
    pub qmax: Option<u8>,
    // Toggle: true = optimal, false = default
    pub huffman_optimal: Option<bool>,
    // Bottom sheet
    pub mbd: Option<JpgMbd>,
}

impl JpgAdvanced {
    pub fn validate(&self) -> Result<(), String> {
        if let Some(v) = self.qmin {
            if !(2..=31).contains(&v) {
                return Err(format!("JPG qmin '{v}' di luar batas 2..=31."));
            }
        }
        if let Some(v) = self.qmax {
            if !(2..=31).contains(&v) {
                return Err(format!("JPG qmax '{v}' di luar batas 2..=31."));
            }
        }
        if let (Some(lo), Some(hi)) = (self.qmin, self.qmax) {
            if lo > hi {
                return Err(format!(
                    "JPG qmin ({lo}) tidak boleh lebih besar dari qmax ({hi})."
                ));
            }
        }
        Ok(())
    }

    pub fn apply_to_mjpeg_args(&self, args: &mut Vec<String>) -> Result<(), String> {
        self.validate()?;

        if let Some(v) = self.qmin {
            set_or_push_flag(args, "-qmin", v.to_string());
        }
        if let Some(v) = self.qmax {
            set_or_push_flag(args, "-qmax", v.to_string());
        }
        if let (Some(lo), Some(hi)) = (
            get_flag_value(args, "-qmin").and_then(|s| s.parse::<u8>().ok()),
            get_flag_value(args, "-qmax").and_then(|s| s.parse::<u8>().ok()),
        ) {
            if lo > hi {
                return Err(format!(
                    "JPG qmin ({lo}) tidak boleh lebih besar dari qmax ({hi})."
                ));
            }
        }
        if let Some(optimal) = self.huffman_optimal {
            let val = if optimal { "optimal" } else { "default" };
            set_or_push_flag(args, "-huffman", val.to_string());
        }
        if let Some(mbd) = self.mbd {
            set_or_push_flag(args, "-mbd", mbd.as_ffmpeg_str().to_string());
        }

        Ok(())
    }
}

// ---------------------------------------------------------------------------
// 5. PNG (`png` + PNG-8 `palettegen` / `paletteuse`)
// ---------------------------------------------------------------------------

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
#[serde(rename_all = "snake_case")]
pub enum PngPred {
    None,
    Sub,
    Up,
    Avg,
    Paeth,
    Mixed,
}

impl PngPred {
    pub const fn as_ffmpeg_str(self) -> &'static str {
        match self {
            Self::None => "none",
            Self::Sub => "sub",
            Self::Up => "up",
            Self::Avg => "avg",
            Self::Paeth => "paeth",
            Self::Mixed => "mixed",
        }
    }
}

#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize)]
pub enum PngDither {
    #[serde(rename = "sierra2_4a")]
    Sierra2_4a,
    #[serde(rename = "floyd_steinberg")]
    FloydSteinberg,
    #[serde(rename = "bayer")]
    Bayer,
    #[serde(rename = "none")]
    None,
}

impl PngDither {
    pub const fn as_ffmpeg_str(self) -> &'static str {
        match self {
            Self::Sierra2_4a => "sierra2_4a",
            Self::FloydSteinberg => "floyd_steinberg",
            Self::Bayer => "bayer",
            Self::None => "none",
        }
    }
}

#[derive(Debug, Clone, Default, PartialEq, Eq, Serialize, Deserialize)]
#[serde(default)]
pub struct PngAdvanced {
    // Toggle
    /// Aktifkan/matikan kuantisasi PNG-8 (otomatis mati jika `manual_lossless` aktif)
    pub use_palette: Option<bool>,
    /// Khusus saat PNG-8 aktif (otomatis false jika alpha di-flatten)
    pub reserve_transparent: Option<bool>,
    // Slider
    /// 0 = ikut asli (hapus flag `-dpi`), 1..=2400 = set `-dpi`
    pub dpi: Option<u32>,
    /// 2..=256 (khusus saat PNG-8 aktif)
    pub palette_max_colors: Option<u16>,
    // Bottom sheet
    pub pred: Option<PngPred>,
    /// Khusus saat PNG-8 aktif
    pub palette_dither: Option<PngDither>,
}

impl PngAdvanced {
    pub fn validate(&self) -> Result<(), String> {
        if let Some(colors) = self.palette_max_colors {
            if !(2..=256).contains(&colors) {
                return Err(format!(
                    "PNG palette_max_colors '{colors}' di luar batas 2..=256."
                ));
            }
        }
        if let Some(dpi) = self.dpi {
            if dpi > 2400 {
                return Err(format!("PNG dpi '{dpi}' di luar batas 0..=2400."));
            }
        }
        Ok(())
    }

    pub fn is_palette_effective(&self, preset_palette_active: bool, manual_lossless: bool) -> bool {
        if manual_lossless {
            false
        } else {
            self.use_palette.unwrap_or(preset_palette_active)
        }
    }

    /// Bangun filter PNG-8 sesuai override UI (default sama persis dengan `PNG8_PALETTE_FILTER`).
    pub fn build_palette_filter(
        &self,
        preset_palette_active: bool,
        manual_lossless: bool,
        flatten_alpha: bool,
    ) -> Result<Option<String>, String> {
        self.validate()?;

        if !self.is_palette_effective(preset_palette_active, manual_lossless) {
            return Ok(None);
        }

        let max_colors = self.palette_max_colors.unwrap_or(256);
        let reserve = if flatten_alpha {
            false
        } else {
            self.reserve_transparent.unwrap_or(true)
        };
        let reserve_flag = if reserve { "1" } else { "0" };
        let dither = self
            .palette_dither
            .unwrap_or(PngDither::Sierra2_4a)
            .as_ffmpeg_str();

        Ok(Some(format!(
            "split[s0][s1];\
             [s0]palettegen=max_colors={max_colors}:reserve_transparent={reserve_flag}:stats_mode=full[p];\
             [s1][p]paletteuse=dither={dither}"
        )))
    }

    pub fn apply_to_png_args(&self, args: &mut Vec<String>) -> Result<(), String> {
        self.validate()?;

        if let Some(pred) = self.pred {
            set_or_push_flag(args, "-pred", pred.as_ffmpeg_str().to_string());
        }
        if let Some(dpi) = self.dpi {
            if dpi == 0 {
                remove_flag(args, "-dpi");
            } else {
                set_or_push_flag(args, "-dpi", dpi.to_string());
            }
        }

        Ok(())
    }
}

// ---------------------------------------------------------------------------
// Helper internal manipulasi key-value & argumen FFmpeg
// ---------------------------------------------------------------------------

fn bool_flag(v: bool) -> String {
    if v {
        "1".to_string()
    } else {
        "0".to_string()
    }
}

fn get_kv<'a>(pairs: &'a [(String, String)], key: &str) -> Option<&'a str> {
    pairs
        .iter()
        .find(|(k, _)| k == key)
        .map(|(_, v)| v.as_str())
}

fn set_kv(pairs: &mut Vec<(String, String)>, key: &str, value: String) {
    if let Some(entry) = pairs.iter_mut().find(|(k, _)| k == key) {
        entry.1 = value;
    } else {
        pairs.push((key.to_string(), value));
    }
}

fn set_kv_aliases(
    pairs: &mut Vec<(String, String)>,
    aliases: &[&str],
    key: &str,
    value: String,
) {
    pairs.retain(|(k, _)| !aliases.iter().any(|a| k == *a));
    pairs.push((key.to_string(), value));
}

fn get_flag_value<'a>(args: &'a [String], flag: &str) -> Option<&'a str> {
    let mut i = 0;
    while i + 1 < args.len() {
        if args[i] == flag {
            return Some(args[i + 1].as_str());
        }
        i += 1;
    }
    None
}

fn set_or_push_flag(args: &mut Vec<String>, flag: &str, value: String) {
    let mut i = 0;
    while i + 1 < args.len() {
        if args[i] == flag {
            args[i + 1] = value;
            return;
        }
        i += 1;
    }
    args.push(flag.to_string());
    args.push(value);
}

fn remove_flag(args: &mut Vec<String>, flag: &str) {
    let mut i = 0;
    while i + 1 < args.len() {
        if args[i] == flag {
            args.drain(i..=i + 1);
        } else {
            i += 1;
        }
    }
}
