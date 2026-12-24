use std::path::Path;

use super::avif_params::{self, AvifTuneProfile};
use super::heic_muxer::{HEIC_ALPHA_TEMP_NAME, HEIC_COLOR_TEMP_NAME};
use super::heic_params::{self, HeicTuneProfile};
use super::jpg_params::{self, JpgTuneProfile};
use super::photo_advanced::PhotoAdvancedConfig;
use super::png_params::{self, PngTuneProfile};
use super::webp_params::{self, WebpTuneProfile};

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum ImageCodec {
    Avif,
    Webp,
    Jpg,
    Png,
    Heic,
}

impl ImageCodec {
    pub fn parse(raw: &str) -> Result<Self, String> {
        match raw.trim().to_ascii_lowercase().as_str() {
            "avif" | "libaom" | "libaom-av1" | "aom" => Ok(Self::Avif),
            "webp" | "libwebp" => Ok(Self::Webp),
            "jpg" | "jpeg" | "mjpeg" => Ok(Self::Jpg),
            "png" => Ok(Self::Png),
            "heic" | "heif" | "hevc_still" => Ok(Self::Heic),
            other => Err(format!(
                "image_codec '{other}' tidak didukung (gunakan avif, webp, jpg, png, atau heic)."
            )),
        }
    }

    pub fn default_ext(self) -> &'static str {
        match self {
            Self::Avif => "avif",
            Self::Webp => "webp",
            Self::Jpg => "jpg",
            Self::Png => "png",
            Self::Heic => "heic",
        }
    }
}

pub fn check_image_container(codec: ImageCodec, raw_ext: &str) -> Result<(), String> {
    let ext = raw_ext.trim().trim_start_matches('.').to_ascii_lowercase();
    let valid = match codec {
        ImageCodec::Avif => ext == "avif",
        ImageCodec::Webp => ext == "webp",
        ImageCodec::Jpg => ext == "jpg" || ext == "jpeg",
        ImageCodec::Png => ext == "png",
        ImageCodec::Heic => ext == "heic" || ext == "heif",
    };

    if valid {
        Ok(())
    } else {
        Err(format!(
            "Ekstensi '.{ext}' tidak cocok dengan codec '{}'. Gunakan '.{}'.",
            codec.default_ext(),
            codec.default_ext()
        ))
    }
}

pub struct ImageOptions<'a> {
    pub image_codec: &'a str,
    /// Skala universal UI 0..=100 (None = pakai default codec / preset):
    /// - AVIF: 0..=100 -> CRF 63..=0
    /// - WebP: langsung jadi -quality 0..=100
    /// - JPG : 0..=100 -> -q:v 31..=2
    /// - PNG : 0..=100 -> -compression_level 0..=9 (kalau `effort` None)
    /// - HEIC: 0..=100 -> CRF 51..=0
    pub quality: Option<u8>,
    /// Override kecepatan/kompresi mentah per codec (None = default codec / preset):
    /// - AVIF: -cpu-used (0..=8)
    /// - WebP: -compression_level (0..=6)
    /// - PNG : -compression_level (0..=9)
    /// - HEIC: effort 0 (placebo) ..= 8 (ultrafast)
    pub effort: Option<u8>,
    /// Resolusi sisi pendek maks (None = Asli; terpisah dari preset)
    pub short_side: Option<u32>,
    /// Algoritma scale: lanczos (default), bicubic, bilinear, neighbor, area, spline
    pub scale_algo: Option<&'a str>,
    /// Override bit depth khusus AVIF & HEIC (Some(8) | Some(10))
    pub bit_depth: Option<u8>,
    /// Override chroma subsampling: "420" | "422" | "444"
    pub chroma: Option<&'a str>,
    /// Paksa lossless manual (AVIF, WebP, HEIC jadi lossless; di PNG membatalkan PNG-8 Archive)
    pub manual_lossless: bool,
    /// Pertahankan transparansi kalau input punya alpha (default true)
    pub keep_alpha: bool,
    /// Hasil probe apakah gambar input punya channel alpha
    pub input_has_alpha: bool,
    /// Warna latar saat alpha dibuang / konversi ke JPG (default "#FFFFFF")
    pub bg_color: Option<&'a str>,
    /// Aktifkan 8 preset / custom (*_params.rs)
    pub params_enabled: bool,
    pub tune_profile: Option<&'a str>,
    pub custom_params: Option<&'a str>,
    /// Hapus EXIF/GPS/metadata kamera (auto-rotate decoder FFmpeg tetap jalan)
    pub strip_metadata: bool,
    /// Wajib diisi untuk HEIC (lokasi file temp .h265 sebelum di-mux ke .heic)
    pub temp_dir: Option<&'a str>,
    /// Override parameter lanjutan foto dinamis (None = ikut default / preset)
    pub advanced: Option<&'a PhotoAdvancedConfig>,
}

#[derive(Debug, Clone)]
pub struct ImagePlan {
    pub args: Vec<String>,
    pub output_ext: &'static str,
    /// True kalau ImagePlan sudah emit `-map` sendiri (dari `-filter_complex`).
    /// `command.rs` jangan tambah `-map 0:v:0` lagi kalau field ini true.
    pub has_explicit_map: bool,
    /// True jika ImagePlan sudah menulis `-an -sn -dn` + output file sendiri (khusus HEIC temp .h265)
    pub has_explicit_output: bool,
}

/// Konversi slider kualitas UI 0..=100 -> CRF AVIF 63..=0
fn quality_to_avif_crf(quality: u8) -> u8 {
    let q = quality.min(100);
    ((100 - q) as f32 * 63.0 / 100.0).round() as u8
}

/// Konversi slider kualitas UI 0..=100 -> q:v MJPEG 31..=2
fn quality_to_jpg_qscale(quality: u8) -> u8 {
    let q = quality.min(100);
    (((100 - q) as f32 * 29.0 / 100.0).round() as u8) + 2
}

/// Konversi slider UI 0..=100 -> compression_level PNG 0..=9
fn quality_to_png_level(quality: u8) -> u8 {
    let q = quality.min(100);
    (q as f32 * 9.0 / 100.0).round() as u8
}

/// Konversi slider kualitas UI 0..=100 -> CRF libx265 51..=0
fn quality_to_heic_crf(quality: u8) -> u8 {
    let q = quality.min(100);
    ((100 - q) as f32 * 51.0 / 100.0).round() as u8
}

fn parse_scale_algo(raw: Option<&str>) -> Result<&'static str, String> {
    match raw.map(|s| s.trim().to_ascii_lowercase()).as_deref() {
        None | Some("") | Some("lanczos") => Ok("lanczos"),
        Some("bicubic") => Ok("bicubic"),
        Some("bilinear") => Ok("bilinear"),
        Some("neighbor") | Some("nearest") => Ok("neighbor"),
        Some("area") => Ok("area"),
        Some("spline") => Ok("spline"),
        Some(other) => Err(format!("scale_algo '{other}' tidak didukung.")),
    }
}

fn parse_chroma(raw: Option<&str>) -> Result<Option<&'static str>, String> {
    match raw.map(|s| s.trim().to_ascii_lowercase()).as_deref() {
        None | Some("") => Ok(None),
        Some("420") | Some("4:2:0") | Some("yuv420") => Ok(Some("420")),
        Some("422") | Some("4:2:2") | Some("yuv422") => Ok(Some("422")),
        Some("444") | Some("4:4:4") | Some("yuv444") => Ok(Some("444")),
        Some(other) => Err(format!(
            "chroma '{other}' tidak didukung (gunakan 420, 422, atau 444)."
        )),
    }
}

/// Normalisasi warna latar ke format aman FFmpeg (`0xRRGGBB` atau nama dasar)
fn normalize_bg_color(raw: Option<&str>) -> Result<String, String> {
    let cleaned = raw
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .unwrap_or("#FFFFFF");

    if let Some(hex) = cleaned
        .strip_prefix('#')
        .or_else(|| cleaned.strip_prefix("0x"))
        .or_else(|| cleaned.strip_prefix("0X"))
    {
        if hex.len() == 6 && hex.bytes().all(|b| b.is_ascii_hexdigit()) {
            return Ok(format!("0x{}", hex.to_ascii_uppercase()));
        }
        if hex.len() == 3 && hex.bytes().all(|b| b.is_ascii_hexdigit()) {
            let mut out = String::from("0x");
            for ch in hex.chars() {
                let u = ch.to_ascii_uppercase();
                out.push(u);
                out.push(u);
            }
            return Ok(out);
        }
        return Err(format!("bg_color '{cleaned}' tidak valid (gunakan #RRGGBB)."));
    }

    match cleaned.to_ascii_lowercase().as_str() {
        "white" | "transparent" => Ok("0xFFFFFF".to_string()),
        "black" => Ok("0x000000".to_string()),
        "gray" | "grey" => Ok("0x808080".to_string()),
        "red" => Ok("0xFF0000".to_string()),
        "green" => Ok("0x00FF00".to_string()),
        "blue" => Ok("0x0000FF".to_string()),
        other => Err(format!(
            "bg_color '{other}' tidak valid (gunakan format hex #RRGGBB, misalnya #FFFFFF)."
        )),
    }
}

/// Filter scale proporsional tanpa upscale (bulatkan genap untuk format subsampled 4:2:0 / 4:2:2)
fn build_scale_filter(short_side: Option<u32>, algo: &str, even_dims: bool) -> Option<String> {
    let s = short_side.filter(|&v| v > 0)?.max(2);
    if even_dims {
        let s_even = s & !1;
        Some(format!(
            "scale='if(lte(iw,ih),trunc(min(iw,{s_even})/2)*2,-2)':'if(lte(iw,ih),-2,trunc(min(ih,{s_even})/2)*2)':flags={algo}"
        ))
    } else {
        Some(format!(
            "scale='if(lte(iw,ih),min(iw,{s}),-1)':'if(lte(iw,ih),-1,min(ih,{s}))':flags={algo}"
        ))
    }
}

/// Ratakan transparansi ke warna solid di ruang RGB agar tepian semi-transparan tetap bersih
fn build_flatten_prefix(scale: Option<&str>, bg_color: &str) -> String {
    match scale {
        Some(sc) => format!(
            "[0:v]format=rgba,{sc},split=2[fg][bgsrc];\
             [bgsrc]format=rgb24,drawbox=x=0:y=0:w=iw:h=ih:color={bg_color}:t=fill[bg];\
             [bg][fg]overlay=0:0:format=auto"
        ),
        None => format!(
            "[0:v]format=rgba,split=2[fg][bgsrc];\
             [bgsrc]format=rgb24,drawbox=x=0:y=0:w=iw:h=ih:color={bg_color}:t=fill[bg];\
             [bg][fg]overlay=0:0:format=auto"
        ),
    }
}

fn get_flag_value<'a>(args: &'a [String], flag: &str) -> Option<&'a str> {
    let mut i = 0;
    while i + 1 < args.len() {
        if args[i] == flag {
            return Some(args[i + 1].as_str());
        }
        i += 2;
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
        i += 2;
    }
    args.push(flag.to_string());
    args.push(value);
}

fn resolve_avif_pix_fmt(
    base_pix_fmt: &str,
    chroma_override: Option<&str>,
    bit_depth_override: Option<u8>,
) -> Result<&'static str, String> {
    let base_depth = if base_pix_fmt.ends_with("10le") {
        10u8
    } else {
        8u8
    };
    let depth = match bit_depth_override {
        None => base_depth,
        Some(8) => 8,
        Some(10) => 10,
        Some(other) => {
            return Err(format!(
                "bit_depth '{other}' tidak didukung untuk AVIF (gunakan 8 atau 10)."
            ));
        }
    };

    let base_chroma = if base_pix_fmt.contains("444") {
        "444"
    } else if base_pix_fmt.contains("422") {
        "422"
    } else {
        "420"
    };
    let chroma = chroma_override.unwrap_or(base_chroma);

    Ok(match (chroma, depth) {
        ("420", 8) => "yuv420p",
        ("420", 10) => "yuv420p10le",
        ("422", 8) => "yuv422p",
        ("422", 10) => "yuv422p10le",
        ("444", 8) => "yuv444p",
        ("444", 10) => "yuv444p10le",
        _ => "yuv420p10le",
    })
}

fn build_avif(opts: &ImageOptions<'_>, algo: &str) -> Result<ImagePlan, String> {
    let profile = AvifTuneProfile::from_opt(opts.tune_profile);
    let defaults = profile.defaults();
    let chroma_opt = parse_chroma(opts.chroma)?;
    let pix_fmt = resolve_avif_pix_fmt(defaults.default_pix_fmt, chroma_opt, opts.bit_depth)?;

    let aom_params = avif_params::build_aom_params(
        opts.params_enabled,
        profile,
        opts.custom_params,
        opts.manual_lossless,
        opts.advanced.map(|a| &a.avif),
    )?;

    let custom_has_lossless = aom_params
        .as_deref()
        .map_or(false, |p| p.split(':').any(|t| t == "lossless=1"));
    let lossless =
        avif_params::is_lossless_active(opts.params_enabled, profile, opts.manual_lossless)
            || custom_has_lossless;

    let crf = if lossless {
        0
    } else if let Some(q) = opts.quality {
        quality_to_avif_crf(q)
    } else {
        defaults.default_crf
    };

    let cpu_used = opts
        .effort
        .map(|e| e.min(8))
        .unwrap_or(defaults.default_cpu_used);

    let even_dims = pix_fmt.starts_with("yuv420") || pix_fmt.starts_with("yuv422");
    let scale = build_scale_filter(opts.short_side, algo, even_dims);
    let preserve_alpha = opts.keep_alpha && opts.input_has_alpha;
    let flatten_alpha = !opts.keep_alpha && opts.input_has_alpha;

    let mut args: Vec<String> = Vec::new();
    let has_explicit_map: bool;

    if preserve_alpha {
        // Jalur 2-stream khusus AVIF transparan (warna v:0 + alpha gray v:1)
        let fc = match &scale {
            Some(sc) => format!(
                "[0:v]format=rgba,{sc},split=2[color][alpha];\
                 [alpha]alphaextract,format=gray[a]"
            ),
            None => "[0:v]format=rgba,split=2[color][alpha];\
                     [alpha]alphaextract,format=gray[a]"
                .to_string(),
        };
        args.extend([
            "-filter_complex".to_string(),
            fc,
            "-map".to_string(),
            "[color]".to_string(),
            "-map".to_string(),
            "[a]".to_string(),
        ]);
        has_explicit_map = true;

        // Stream warna (v:0)
        args.extend([
            "-c:v:0".to_string(),
            "libaom-av1".to_string(),
            "-b:v:0".to_string(),
            "0".to_string(),
            "-crf:v:0".to_string(),
            crf.to_string(),
            "-cpu-used:v:0".to_string(),
            cpu_used.to_string(),
            "-still-picture:v:0".to_string(),
            "1".to_string(),
            "-row-mt:v:0".to_string(),
            "1".to_string(),
            "-threads:v:0".to_string(),
            "0".to_string(),
            "-pix_fmt:v:0".to_string(),
            pix_fmt.to_string(),
            "-color_range:v:0".to_string(),
            "pc".to_string(),
        ]);
        if let Some(params) = aom_params {
            args.extend(["-aom-params:v:0".to_string(), params]);
        }
        args.extend(["-frames:v:0".to_string(), "1".to_string()]);

        // Stream alpha (v:1)
        let alpha_crf = avif_params::resolve_alpha_crf(crf, lossless);
        let alpha_params = avif_params::build_alpha_aom_params(lossless);
        args.extend([
            "-c:v:1".to_string(),
            "libaom-av1".to_string(),
            "-b:v:1".to_string(),
            "0".to_string(),
            "-crf:v:1".to_string(),
            alpha_crf.to_string(),
            "-cpu-used:v:1".to_string(),
            cpu_used.to_string(),
            "-still-picture:v:1".to_string(),
            "1".to_string(),
            "-row-mt:v:1".to_string(),
            "1".to_string(),
            "-threads:v:1".to_string(),
            "0".to_string(),
            "-pix_fmt:v:1".to_string(),
            "gray".to_string(),
            "-color_range:v:1".to_string(),
            "pc".to_string(),
            "-aom-params:v:1".to_string(),
            alpha_params,
            "-frames:v:1".to_string(),
            "1".to_string(),
        ]);
    } else {
        if flatten_alpha {
            let bg = normalize_bg_color(opts.bg_color)?;
            let fc = format!("{}[out]", build_flatten_prefix(scale.as_deref(), &bg));
            args.extend([
                "-filter_complex".to_string(),
                fc,
                "-map".to_string(),
                "[out]".to_string(),
            ]);
            has_explicit_map = true;
        } else {
            if let Some(sc) = scale {
                args.extend(["-vf".to_string(), sc]);
            }
            has_explicit_map = false;
        }

        args.extend([
            "-c:v".to_string(),
            "libaom-av1".to_string(),
            "-b:v".to_string(),
            "0".to_string(),
            "-crf".to_string(),
            crf.to_string(),
            "-cpu-used".to_string(),
            cpu_used.to_string(),
            "-still-picture".to_string(),
            "1".to_string(),
            "-row-mt".to_string(),
            "1".to_string(),
            "-threads".to_string(),
            "0".to_string(),
            "-pix_fmt".to_string(),
            pix_fmt.to_string(),
            "-color_range".to_string(),
            "pc".to_string(),
        ]);
        if let Some(params) = aom_params {
            args.extend(["-aom-params".to_string(), params]);
        }
        args.extend(["-frames:v".to_string(), "1".to_string()]);
    }

    if opts.strip_metadata {
        args.extend(["-map_metadata".to_string(), "-1".to_string()]);
    }

    Ok(ImagePlan {
        args,
        output_ext: "avif",
        has_explicit_map,
        has_explicit_output: false,
    })
}

fn build_webp(opts: &ImageOptions<'_>, algo: &str) -> Result<ImagePlan, String> {
    let profile = WebpTuneProfile::from_opt(opts.tune_profile);
    let defaults = profile.defaults();

    let mut codec_args = webp_params::build_webp_params(
        opts.params_enabled,
        profile,
        opts.custom_params,
        opts.manual_lossless,
        opts.quality.map(|q| q.min(100)),
    );

    if get_flag_value(&codec_args, "-lossless").is_none() {
        let ll = if webp_params::is_lossless_active(
            opts.params_enabled,
            profile,
            opts.manual_lossless,
        ) {
            "1"
        } else {
            "0"
        };
        set_or_push_flag(&mut codec_args, "-lossless", ll.to_string());
    }

    if get_flag_value(&codec_args, "-quality").is_none() {
        set_or_push_flag(
            &mut codec_args,
            "-quality",
            defaults.default_quality.to_string(),
        );
    }

    if let Some(e) = opts.effort {
        set_or_push_flag(&mut codec_args, "-compression_level", e.min(6).to_string());
    } else if get_flag_value(&codec_args, "-compression_level").is_none() {
        set_or_push_flag(
            &mut codec_args,
            "-compression_level",
            defaults.default_compression_level.to_string(),
        );
    }

    let lossless = get_flag_value(&codec_args, "-lossless") == Some("1");
    let preserve_alpha = opts.keep_alpha && opts.input_has_alpha;
    let flatten_alpha = !opts.keep_alpha && opts.input_has_alpha;

    let pix_fmt = if lossless {
        "bgra"
    } else if preserve_alpha {
        "yuva420p"
    } else {
        "yuv420p"
    };

    let scale = build_scale_filter(opts.short_side, algo, !lossless);
    let mut args: Vec<String> = Vec::new();
    let has_explicit_map: bool;

    if flatten_alpha {
        let bg = normalize_bg_color(opts.bg_color)?;
        let fc = format!("{}[out]", build_flatten_prefix(scale.as_deref(), &bg));
        args.extend([
            "-filter_complex".to_string(),
            fc,
            "-map".to_string(),
            "[out]".to_string(),
        ]);
        has_explicit_map = true;
    } else {
        if let Some(sc) = scale {
            args.extend(["-vf".to_string(), sc]);
        }
        has_explicit_map = false;
    }

    args.extend(["-c:v".to_string(), "libwebp".to_string()]);
    args.extend(codec_args);
    args.extend([
        "-pix_fmt".to_string(),
        pix_fmt.to_string(),
        "-frames:v".to_string(),
        "1".to_string(),
    ]);

    if opts.strip_metadata {
        args.extend(["-map_metadata".to_string(), "-1".to_string()]);
    }

    Ok(ImagePlan {
        args,
        output_ext: "webp",
        has_explicit_map,
        has_explicit_output: false,
    })
}

fn build_jpg(opts: &ImageOptions<'_>, algo: &str) -> Result<ImagePlan, String> {
    let profile = JpgTuneProfile::from_opt(opts.tune_profile);
    let defaults = profile.defaults();
    let chroma_opt = parse_chroma(opts.chroma)?;

    let pix_fmt = match chroma_opt {
        Some("420") => "yuvj420p",
        Some("422") => "yuvj422p",
        Some("444") => "yuvj444p",
        _ => defaults.default_pix_fmt,
    };

    let mut codec_args = jpg_params::build_jpg_params(
        opts.params_enabled,
        profile,
        opts.custom_params,
        opts.quality.map(quality_to_jpg_qscale),
        opts.advanced.map(|a| &a.jpg),
    )?;

    if get_flag_value(&codec_args, "-q:v").is_none() {
        set_or_push_flag(&mut codec_args, "-q:v", defaults.default_qscale.to_string());
    }
    if get_flag_value(&codec_args, "-huffman").is_none() {
        set_or_push_flag(
            &mut codec_args,
            "-huffman",
            defaults.default_huffman.to_string(),
        );
    }

    let even_dims = pix_fmt == "yuvj420p" || pix_fmt == "yuvj422p";
    let scale = build_scale_filter(opts.short_side, algo, even_dims);

    let mut args: Vec<String> = Vec::new();
    let has_explicit_map: bool;

    // JPG tidak mendukung transparansi: ratakan ke bg_color jika input punya alpha
    if opts.input_has_alpha {
        let bg = normalize_bg_color(opts.bg_color)?;
        let fc = format!("{}[out]", build_flatten_prefix(scale.as_deref(), &bg));
        args.extend([
            "-filter_complex".to_string(),
            fc,
            "-map".to_string(),
            "[out]".to_string(),
        ]);
        has_explicit_map = true;
    } else {
        if let Some(sc) = scale {
            args.extend(["-vf".to_string(), sc]);
        }
        has_explicit_map = false;
    }

    args.extend(["-c:v".to_string(), "mjpeg".to_string()]);
    args.extend(codec_args);
    args.extend([
        "-pix_fmt".to_string(),
        pix_fmt.to_string(),
        "-color_range".to_string(),
        "pc".to_string(),
        "-frames:v".to_string(),
        "1".to_string(),
    ]);

    if opts.strip_metadata {
        args.extend(["-map_metadata".to_string(), "-1".to_string()]);
    }

    Ok(ImagePlan {
        args,
        output_ext: "jpg",
        has_explicit_map,
        has_explicit_output: false,
    })
}

fn build_png(opts: &ImageOptions<'_>, algo: &str) -> Result<ImagePlan, String> {
    let profile = PngTuneProfile::from_opt(opts.tune_profile);
    let defaults = profile.defaults();

    let compression_override = opts
        .effort
        .map(|e| e.min(9))
        .or_else(|| opts.quality.map(quality_to_png_level));

    let mut codec_args = png_params::build_png_params(
        opts.params_enabled,
        profile,
        opts.custom_params,
        compression_override,
        opts.advanced.map(|a| &a.png),
    )?;

    if get_flag_value(&codec_args, "-compression_level").is_none() {
        set_or_push_flag(
            &mut codec_args,
            "-compression_level",
            defaults.default_compression_level.to_string(),
        );
    }
    if get_flag_value(&codec_args, "-pred").is_none() {
        set_or_push_flag(&mut codec_args, "-pred", defaults.default_pred.to_string());
    }

    let flatten_alpha = !opts.keep_alpha && opts.input_has_alpha;
    let palette_filter = png_params::build_png_palette_filter(
        opts.params_enabled,
        profile,
        opts.manual_lossless,
        flatten_alpha,
        opts.advanced.map(|a| &a.png),
    )?;
    let scale = build_scale_filter(opts.short_side, algo, false);

    let mut args: Vec<String> = Vec::new();
    let has_explicit_map: bool;

    match (flatten_alpha, palette_filter.as_deref()) {
        (true, Some(pal)) => {
            let bg = normalize_bg_color(opts.bg_color)?;
            let fc = format!("{},{pal}[out]", build_flatten_prefix(scale.as_deref(), &bg));
            args.extend([
                "-filter_complex".to_string(),
                fc,
                "-map".to_string(),
                "[out]".to_string(),
            ]);
            has_explicit_map = true;
        }
        (true, None) => {
            let bg = normalize_bg_color(opts.bg_color)?;
            let fc = format!("{}[out]", build_flatten_prefix(scale.as_deref(), &bg));
            args.extend([
                "-filter_complex".to_string(),
                fc,
                "-map".to_string(),
                "[out]".to_string(),
            ]);
            has_explicit_map = true;
        }
        (false, Some(pal)) => {
            let fc = match &scale {
                Some(sc) => format!("[0:v]{sc},{pal}[out]"),
                None => format!("[0:v]{pal}[out]"),
            };
            args.extend([
                "-filter_complex".to_string(),
                fc,
                "-map".to_string(),
                "[out]".to_string(),
            ]);
            has_explicit_map = true;
        }
        (false, None) => {
            if let Some(sc) = scale {
                args.extend(["-vf".to_string(), sc]);
            }
            has_explicit_map = false;
        }
    }

    args.extend(["-c:v".to_string(), "png".to_string()]);
    args.extend(codec_args);
    // Saat alpha dibuang tanpa palette PNG-8, kunci ke rgb24 biar channel alpha kosong nggak kebawa
    if flatten_alpha && palette_filter.is_none() {
        args.extend(["-pix_fmt".to_string(), "rgb24".to_string()]);
    }
    args.extend(["-frames:v".to_string(), "1".to_string()]);

    if opts.strip_metadata {
        args.extend(["-map_metadata".to_string(), "-1".to_string()]);
    }

    Ok(ImagePlan {
        args,
        output_ext: "png",
        has_explicit_map,
        has_explicit_output: false,
    })
}

fn resolve_heic_pix_fmt(
    base_pix_fmt: &str,
    chroma_override: Option<&str>,
    bit_depth_override: Option<u8>,
) -> Result<&'static str, String> {
    let base_depth = if base_pix_fmt.ends_with("10le") {
        10u8
    } else {
        8u8
    };
    let depth = match bit_depth_override {
        None => base_depth,
        Some(8) => 8,
        Some(10) => 10,
        Some(other) => {
            return Err(format!(
                "bit_depth '{other}' tidak didukung untuk HEIC (gunakan 8 atau 10)."
            ));
        }
    };

    let base_chroma = if base_pix_fmt.contains("444") {
        "444"
    } else if base_pix_fmt.contains("422") {
        "422"
    } else {
        "420"
    };
    let chroma = chroma_override.unwrap_or(base_chroma);

    Ok(match (chroma, depth) {
        ("420", 8) => "yuv420p",
        ("420", 10) => "yuv420p10le",
        ("422", 8) => "yuv422p",
        ("422", 10) => "yuv422p10le",
        ("444", 8) => "yuv444p",
        ("444", 10) => "yuv444p10le",
        _ => "yuv420p10le",
    })
}

fn build_heic(opts: &ImageOptions<'_>, algo: &str) -> Result<ImagePlan, String> {
    let temp_dir = opts
        .temp_dir
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .ok_or_else(|| "temp_dir kosong untuk encoding HEIC.".to_string())?;
    let color_tmp = Path::new(temp_dir)
        .join(HEIC_COLOR_TEMP_NAME)
        .to_string_lossy()
        .to_string();
    let alpha_tmp = Path::new(temp_dir)
        .join(HEIC_ALPHA_TEMP_NAME)
        .to_string_lossy()
        .to_string();

    let profile = HeicTuneProfile::from_opt(opts.tune_profile);
    let defaults = profile.defaults();
    let chroma_opt = parse_chroma(opts.chroma)?;
    let pix_fmt = resolve_heic_pix_fmt(defaults.default_pix_fmt, chroma_opt, opts.bit_depth)?;

    let x265_params = heic_params::build_x265_params(
        opts.params_enabled,
        profile,
        opts.custom_params,
        opts.manual_lossless,
        opts.advanced.map(|a| &a.heic),
    )?;
    let lossless =
        heic_params::is_lossless_active(opts.params_enabled, profile, opts.manual_lossless)
            || x265_params.split(':').any(|t| t == "lossless=1");

    let crf = if lossless {
        0
    } else if let Some(q) = opts.quality {
        quality_to_heic_crf(q)
    } else {
        defaults.default_crf
    };
    let preset = heic_params::effort_to_preset(opts.effort.unwrap_or(defaults.default_effort));

    let preserve_alpha = opts.keep_alpha && opts.input_has_alpha;
    let flatten_alpha = !opts.keep_alpha && opts.input_has_alpha;
    // Alpha selalu yuv420p, jadi paksa dimensi genap saat preserve_alpha aktif
    let even_dims =
        pix_fmt.starts_with("yuv420") || pix_fmt.starts_with("yuv422") || preserve_alpha;
    let scale = build_scale_filter(opts.short_side, algo, even_dims);

    let mut args: Vec<String> = Vec::new();
    let has_explicit_map: bool;

    if preserve_alpha {
        let fc = match &scale {
            Some(sc) => format!(
                "[0:v]format=rgba,{sc},split=2[color_raw][alpha_raw];\
                 [color_raw]scale=out_color_matrix=bt709:out_range=pc:flags={algo},format={pix_fmt}[color];\
                 [alpha_raw]alphaextract,format=gray,scale=in_range=pc:out_range=pc:flags={algo},format=yuv420p[a]"
            ),
            None => format!(
                "[0:v]format=rgba,split=2[color_raw][alpha_raw];\
                 [color_raw]scale=out_color_matrix=bt709:out_range=pc:flags={algo},format={pix_fmt}[color];\
                 [alpha_raw]alphaextract,format=gray,scale=in_range=pc:out_range=pc:flags={algo},format=yuv420p[a]"
            ),
        };
        let alpha_crf = heic_params::resolve_alpha_crf(crf, lossless);
        let alpha_params = heic_params::build_alpha_x265_params(lossless);

        args.extend([
            "-filter_complex".to_string(),
            fc,
            // Output 1: warna
            "-map".to_string(),
            "[color]".to_string(),
            "-c:v".to_string(),
            "libx265".to_string(),
            "-preset".to_string(),
            preset.to_string(),
            "-crf".to_string(),
            crf.to_string(),
            "-pix_fmt".to_string(),
            pix_fmt.to_string(),
            "-color_range".to_string(),
            "pc".to_string(),
            "-x265-params".to_string(),
            x265_params,
            "-frames:v".to_string(),
            "1".to_string(),
            "-an".to_string(),
            "-sn".to_string(),
            "-dn".to_string(),
            "-f".to_string(),
            "hevc".to_string(),
            color_tmp,
            // Output 2: alpha (Y-plane full-range di yuv420p biar kompatibel semua decoder HP)
            "-map".to_string(),
            "[a]".to_string(),
            "-c:v".to_string(),
            "libx265".to_string(),
            "-preset".to_string(),
            preset.to_string(),
            "-crf".to_string(),
            alpha_crf.to_string(),
            "-pix_fmt".to_string(),
            "yuv420p".to_string(),
            "-color_range".to_string(),
            "pc".to_string(),
            "-x265-params".to_string(),
            alpha_params,
            "-frames:v".to_string(),
            "1".to_string(),
            "-an".to_string(),
            "-sn".to_string(),
            "-dn".to_string(),
            "-f".to_string(),
            "hevc".to_string(),
            alpha_tmp,
        ]);
        has_explicit_map = true;
    } else {
        if flatten_alpha {
            let bg = normalize_bg_color(opts.bg_color)?;
            let fc = format!(
                "{},scale=out_color_matrix=bt709:out_range=pc:flags={algo},format={pix_fmt}[out]",
                build_flatten_prefix(scale.as_deref(), &bg)
            );
            args.extend([
                "-filter_complex".to_string(),
                fc,
                "-map".to_string(),
                "[out]".to_string(),
            ]);
            has_explicit_map = true;
        } else {
            let vf = match scale {
                Some(sc) => format!(
                    "{},format={pix_fmt}",
                    sc.replace(
                        &format!(":flags={algo}"),
                        &format!(":out_color_matrix=bt709:out_range=pc:flags={algo}")
                    )
                ),
                None => {
                    format!("scale=out_color_matrix=bt709:out_range=pc:flags={algo},format={pix_fmt}")
                }
            };
            args.extend(["-vf".to_string(), vf]);
            has_explicit_map = false;
        }

        args.extend([
            "-c:v".to_string(),
            "libx265".to_string(),
            "-preset".to_string(),
            preset.to_string(),
            "-crf".to_string(),
            crf.to_string(),
            "-pix_fmt".to_string(),
            pix_fmt.to_string(),
            "-color_range".to_string(),
            "pc".to_string(),
            "-x265-params".to_string(),
            x265_params,
            "-frames:v".to_string(),
            "1".to_string(),
            "-an".to_string(),
            "-sn".to_string(),
            "-dn".to_string(),
            "-f".to_string(),
            "hevc".to_string(),
            color_tmp,
        ]);
    }

    Ok(ImagePlan {
        args,
        output_ext: "heic",
        has_explicit_map,
        has_explicit_output: true,
    })
}

pub fn build_image_args(opts: &ImageOptions<'_>) -> Result<ImagePlan, String> {
    let codec = ImageCodec::parse(opts.image_codec)?;
    let effective_bg: Option<String>;
    let resolved_opts;
    let opts = if let Some(adv) = opts.advanced {
        adv.validate()?;
        effective_bg = adv.common.effective_bg_ffmpeg(opts.bg_color)?;
        resolved_opts = ImageOptions {
            image_codec: opts.image_codec,
            quality: opts.quality,
            effort: opts.effort,
            short_side: opts.short_side,
            scale_algo: adv.effective_scale_algo(opts.scale_algo),
            bit_depth: adv.effective_bit_depth(opts.bit_depth),
            chroma: adv.effective_chroma(opts.chroma),
            manual_lossless: adv.effective_lossless(opts.manual_lossless),
            keep_alpha: adv.effective_keep_alpha(opts.keep_alpha),
            input_has_alpha: opts.input_has_alpha,
            bg_color: effective_bg.as_deref().or(opts.bg_color),
            params_enabled: opts.params_enabled,
            tune_profile: opts.tune_profile,
            custom_params: opts.custom_params,
            strip_metadata: adv.effective_strip_metadata(codec, opts.strip_metadata),
            temp_dir: opts.temp_dir,
            advanced: Some(adv),
        };
        &resolved_opts
    } else {
        opts
    };

    let algo = parse_scale_algo(opts.scale_algo)?;

    match codec {
        ImageCodec::Avif => build_avif(opts, algo),
        ImageCodec::Webp => build_webp(opts, algo),
        ImageCodec::Jpg => build_jpg(opts, algo),
        ImageCodec::Png => build_png(opts, algo),
        ImageCodec::Heic => build_heic(opts, algo),
    }
}
