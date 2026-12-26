use super::photo_advanced::PngAdvanced;

/// Racikan andalan harian Aeroshi: kompresi rapat & prediktor adaptif per baris
const SIGNATURE_PARAMS: &str = "compression_level=7:pred=mixed";

/// Standar / Seimbang: lebih enteng di HP dibanding Signature
const BALANCED_PARAMS: &str = "compression_level=5:pred=mixed";

/// Cepat / Ringan: lewati filter prediksi & pakai zlib level 1 biar simpan instan
const FAST_PARAMS: &str = "compression_level=1:pred=none";

/// Hemat Ekstrem / Arsip: zlib mentok + PNG-8 (palette 256 warna) via filter palettegen/paletteuse
const ARCHIVE_PARAMS: &str = "compression_level=9:pred=mixed";

/// Murni / Tanpa Rugi: true-color lossless tanpa kuantisasi palette, zlib level 9 maksimal
const LOSSLESS_PARAMS: &str = "compression_level=9:pred=mixed";

/// Teks / Screenshot / UI: pred=sub jago buat area datar & baris huruf horizontal
const SCREEN_PARAMS: &str = "compression_level=8:pred=sub";

/// Anime / Ilustrasi / Webtoon: pred=paeth jaga transisi garis tinta 2D tetap efisien
const ANIME_PARAMS: &str = "compression_level=8:pred=paeth";

/// Foto / Portrait / Natural: pred=avg cocok buat gradasi natural yang berubah halus
const PHOTO_PARAMS: &str = "compression_level=8:pred=avg";

/// Filter PNG-8 256 warna khusus gambar diam (bukan stats_mode=diff yang untuk video/GIF)
pub const PNG8_PALETTE_FILTER: &str = "\
split[s0][s1];\
[s0]palettegen=max_colors=256:reserve_transparent=1:stats_mode=full[p];\
[s1][p]paletteuse=dither=sierra2_4a";

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum PngTuneProfile {
    None,
    Signature,
    Balanced,
    Fast,
    Archive,
    Lossless,
    Screen,
    Anime,
    Photo,
    Custom,
}

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub struct PngPresetDefaults {
    pub default_compression_level: u8,
    pub default_pred: &'static str,
    pub use_palette: bool,
    pub is_lossless: bool,
}

impl PngTuneProfile {
    pub fn from_opt(raw: Option<&str>) -> Self {
        match raw.map(|s| s.trim().to_ascii_lowercase()).as_deref() {
            Some("signature")
            | Some("aeroshi")
            | Some("aeroshi_signature")
            | Some("velox")
            | Some("velox_signature") => Self::Signature,
            Some("balanced") | Some("standard") | Some("standar") | Some("seimbang") => {
                Self::Balanced
            }
            Some("fast") | Some("light") | Some("cepat") | Some("ringan") => Self::Fast,
            Some("archive") | Some("compact") | Some("hemat") | Some("arsip") => Self::Archive,
            Some("lossless") | Some("murni") => Self::Lossless,
            Some("screen") | Some("text") | Some("teks") | Some("ui") | Some("screenshot") => {
                Self::Screen
            }
            Some("anime") | Some("kartun") | Some("ilustrasi") | Some("illustration")
            | Some("webtoon") => Self::Anime,
            Some("photo") | Some("foto") | Some("portrait") | Some("natural") => Self::Photo,
            Some("custom") | Some("kustom") => Self::Custom,
            _ => Self::None,
        }
    }

    /// Nilai default saat user nggak override manual (resolusi tetap terpisah di images.rs)
    pub fn defaults(self) -> PngPresetDefaults {
        match self {
            Self::Signature => PngPresetDefaults {
                default_compression_level: 7,
                default_pred: "mixed",
                use_palette: false,
                is_lossless: true,
            },
            Self::Balanced => PngPresetDefaults {
                default_compression_level: 5,
                default_pred: "mixed",
                use_palette: false,
                is_lossless: true,
            },
            Self::Fast => PngPresetDefaults {
                default_compression_level: 1,
                default_pred: "none",
                use_palette: false,
                is_lossless: true,
            },
            Self::Archive => PngPresetDefaults {
                default_compression_level: 9,
                default_pred: "mixed",
                use_palette: true,
                is_lossless: false,
            },
            Self::Lossless => PngPresetDefaults {
                default_compression_level: 9,
                default_pred: "mixed",
                use_palette: false,
                is_lossless: true,
            },
            Self::Screen => PngPresetDefaults {
                default_compression_level: 8,
                default_pred: "sub",
                use_palette: false,
                is_lossless: true,
            },
            Self::Anime => PngPresetDefaults {
                default_compression_level: 8,
                default_pred: "paeth",
                use_palette: false,
                is_lossless: true,
            },
            Self::Photo => PngPresetDefaults {
                default_compression_level: 8,
                default_pred: "avg",
                use_palette: false,
                is_lossless: true,
            },
            Self::None | Self::Custom => PngPresetDefaults {
                default_compression_level: 7,
                default_pred: "mixed",
                use_palette: false,
                is_lossless: true,
            },
        }
    }

    pub fn base_params(self) -> Option<&'static str> {
        match self {
            Self::Signature => Some(SIGNATURE_PARAMS),
            Self::Balanced => Some(BALANCED_PARAMS),
            Self::Fast => Some(FAST_PARAMS),
            Self::Archive => Some(ARCHIVE_PARAMS),
            Self::Lossless => Some(LOSSLESS_PARAMS),
            Self::Screen => Some(SCREEN_PARAMS),
            Self::Anime => Some(ANIME_PARAMS),
            Self::Photo => Some(PHOTO_PARAMS),
            Self::None | Self::Custom => None,
        }
    }
}

/// PNG-8 cuma aktif di preset Archive dan otomatis batal kalau user paksa manual_lossless
pub fn is_palette_active(
    params_enabled: bool,
    profile: PngTuneProfile,
    manual_lossless: bool,
) -> bool {
    params_enabled && profile == PngTuneProfile::Archive && !manual_lossless
}

pub fn build_png_palette_filter(
    params_enabled: bool,
    profile: PngTuneProfile,
    manual_lossless: bool,
    flatten_alpha: bool,
    advanced: Option<&PngAdvanced>,
) -> Result<Option<String>, String> {
    let preset_active = is_palette_active(params_enabled, profile, manual_lossless);
    if let Some(adv) = advanced {
        adv.build_palette_filter(preset_active, manual_lossless, flatten_alpha)
    } else if preset_active {
        Ok(Some(PNG8_PALETTE_FILTER.to_string()))
    } else {
        Ok(None)
    }
}

fn set_flag(pairs: &mut Vec<(String, String)>, key: &str, value: &str) {
    let norm = key.trim().trim_start_matches('-').to_ascii_lowercase();
    if norm.is_empty() {
        return;
    }
    if let Some(entry) = pairs.iter_mut().find(|(k, _)| k == &norm) {
        entry.1 = value.to_string();
    } else {
        pairs.push((norm, value.to_string()));
    }
}

/// Terima format "compression_level=7:pred=mixed" maupun pakai prefix "-"
const ALLOWED_PNG_KEYS: &[&str] = &[
    "compression_level",
    "pred",
    "dpi",
];

fn sanitize_custom(raw: &str) -> Vec<(String, String)> {
    raw.replace(['\\', '\n', '\r', '\t'], "")
        .split(':')
        .filter_map(|token| {
            let (k, v) = token.trim().split_once('=')?;
            let key = k.trim().trim_start_matches('-').to_ascii_lowercase();
            let val = v.trim();
            if key.is_empty() || val.is_empty() || !ALLOWED_PNG_KEYS.contains(&key.as_str()) {
                None
            } else {
                Some((key, val.to_string()))
            }
        })
        .collect()
}

pub fn build_png_params(
    params_enabled: bool,
    profile: PngTuneProfile,
    custom_params: Option<&str>,
    compression_override: Option<u8>,
    advanced: Option<&PngAdvanced>,
) -> Result<Vec<String>, String> {
    let mut pairs: Vec<(String, String)> = Vec::new();

    if params_enabled {
        match profile {
            PngTuneProfile::Custom => {
                if let Some(raw) = custom_params {
                    for (k, v) in sanitize_custom(raw) {
                        set_flag(&mut pairs, &k, &v);
                    }
                }
            }
            other => {
                if let Some(s) = other.base_params() {
                    for (k, v) in sanitize_custom(s) {
                        set_flag(&mut pairs, &k, &v);
                    }
                }
            }
        }
    }

    if let Some(lvl) = compression_override {
        set_flag(&mut pairs, "compression_level", &lvl.min(9).to_string());
    }

    let mut args = Vec::with_capacity(pairs.len() * 2);
    for (k, v) in pairs {
        args.push(format!("-{k}"));
        args.push(v);
    }
    if let Some(adv) = advanced {
        adv.apply_to_png_args(&mut args)?;
    }
    Ok(args)
}
