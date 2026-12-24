/// Racikan andalan harian Aeroshi: tajam, ukuran tipis, tanpa flag -preset bawaan libwebp
const SIGNATURE_PARAMS: &str = "lossless=0:quality=85:compression_level=6";

/// Standar / Seimbang: aman & lebih ngebut di Unisoc T610
const BALANCED_PARAMS: &str = "lossless=0:quality=78:compression_level=4";

/// Cepat / Ringan: compression_level=1 buat batch banyak foto tanpa bikin HP panas
const FAST_PARAMS: &str = "lossless=0:quality=75:compression_level=1";

/// Hemat Ekstrem / Arsip: peras ukuran sekecil mungkin buat backup galeri
const ARCHIVE_PARAMS: &str = "lossless=0:quality=65:compression_level=6";

/// Murni / Tanpa Rugi: VP8L lossless upaya maksimal (paired dengan bgra)
const LOSSLESS_PARAMS: &str = "lossless=1:quality=100:compression_level=6";

/// Teks / Screenshot / UI: lossless lebih ringan biar huruf 1px tajam & bebas chroma blur
const SCREEN_PARAMS: &str = "lossless=1:quality=75:compression_level=4";

/// Anime / Ilustrasi / Webtoon: quality tinggi jaga lineart tegas & warna flat bersih
const ANIME_PARAMS: &str = "lossless=0:quality=90:compression_level=6";

/// Foto / Portrait / Natural: seimbang buat tekstur kulit & gradasi natural
const PHOTO_PARAMS: &str = "lossless=0:quality=82:compression_level=5";

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum WebpTuneProfile {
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
pub struct WebpPresetDefaults {
    pub default_quality: u8,
    pub default_compression_level: u8,
    pub default_pix_fmt: &'static str,
    pub is_lossless: bool,
}

impl WebpTuneProfile {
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
    pub fn defaults(self) -> WebpPresetDefaults {
        match self {
            Self::Signature => WebpPresetDefaults {
                default_quality: 85,
                default_compression_level: 6,
                default_pix_fmt: "yuv420p",
                is_lossless: false,
            },
            Self::Balanced => WebpPresetDefaults {
                default_quality: 78,
                default_compression_level: 4,
                default_pix_fmt: "yuv420p",
                is_lossless: false,
            },
            Self::Fast => WebpPresetDefaults {
                default_quality: 75,
                default_compression_level: 1,
                default_pix_fmt: "yuv420p",
                is_lossless: false,
            },
            Self::Archive => WebpPresetDefaults {
                default_quality: 65,
                default_compression_level: 6,
                default_pix_fmt: "yuv420p",
                is_lossless: false,
            },
            Self::Lossless => WebpPresetDefaults {
                default_quality: 100,
                default_compression_level: 6,
                default_pix_fmt: "bgra",
                is_lossless: true,
            },
            Self::Screen => WebpPresetDefaults {
                default_quality: 75,
                default_compression_level: 4,
                default_pix_fmt: "bgra",
                is_lossless: true,
            },
            Self::Anime => WebpPresetDefaults {
                default_quality: 90,
                default_compression_level: 6,
                default_pix_fmt: "yuv420p",
                is_lossless: false,
            },
            Self::Photo => WebpPresetDefaults {
                default_quality: 82,
                default_compression_level: 5,
                default_pix_fmt: "yuv420p",
                is_lossless: false,
            },
            Self::None | Self::Custom => WebpPresetDefaults {
                default_quality: 85,
                default_compression_level: 6,
                default_pix_fmt: "yuv420p",
                is_lossless: false,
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

/// Satu patokan tunggal buat images.rs (Lossless & Screen sama-sama pakai VP8L lossless)
pub fn is_lossless_active(
    params_enabled: bool,
    profile: WebpTuneProfile,
    manual_lossless: bool,
) -> bool {
    manual_lossless
        || (params_enabled && matches!(profile, WebpTuneProfile::Lossless | WebpTuneProfile::Screen))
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

/// Terima format "lossless=0:quality=85:compression_level=6" maupun pakai prefix "-"
const ALLOWED_WEBP_KEYS: &[&str] = &[
    "lossless",
    "quality",
    "compression_level",
    "qscale",
    "cr_threshold",
    "cr_size",
];

fn sanitize_custom(raw: &str) -> Vec<(String, String)> {
    raw.replace(['\\', '\n', '\r', '\t'], "")
        .split(':')
        .filter_map(|token| {
            let (k, v) = token.trim().split_once('=')?;
            let key = k.trim().trim_start_matches('-').to_ascii_lowercase();
            let val = v.trim();
            if key.is_empty() || val.is_empty() || !ALLOWED_WEBP_KEYS.contains(&key.as_str()) {
                None
            } else {
                Some((key, val.to_string()))
            }
        })
        .collect()
}

pub fn build_webp_params(
    params_enabled: bool,
    profile: WebpTuneProfile,
    custom_params: Option<&str>,
    manual_lossless: bool,
    quality_override: Option<u8>,
) -> Vec<String> {
    let mut pairs: Vec<(String, String)> = Vec::new();

    if params_enabled {
        match profile {
            WebpTuneProfile::Custom => {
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

    if is_lossless_active(params_enabled, profile, manual_lossless) {
        set_flag(&mut pairs, "lossless", "1");
    }

    if let Some(q) = quality_override {
        set_flag(&mut pairs, "quality", &q.min(100).to_string());
    }

    let mut args = Vec::with_capacity(pairs.len() * 2);
    for (k, v) in pairs {
        args.push(format!("-{k}"));
        args.push(v);
    }
    args
}
