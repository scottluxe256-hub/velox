use super::photo_advanced::AvifAdvanced;

/// Racikan andalan harian Aeroshi (libaom-av1 10-bit: qm-min=0 & sharpness=0 biar tetap tajam)
const SIGNATURE_PARAMS: &str = "\
enable-qm=1:qm-min=0:qm-max=15:sharpness=0:aq-mode=0:\
enable-cdef=1:enable-restoration=1:tune=ssim";

/// Standar / Seimbang: aman & lebih ringan buat foto harian
const BALANCED_PARAMS: &str = "\
enable-qm=1:qm-min=2:qm-max=15:sharpness=0:aq-mode=1:\
enable-cdef=1:enable-restoration=1:tune=ssim";

/// Cepat / Ringan: matikan restoration & QM biar tetap enteng di HP
const FAST_PARAMS: &str = "\
enable-qm=0:sharpness=0:aq-mode=0:\
enable-cdef=1:enable-restoration=0";

/// Hemat Ekstrem / Arsip: kompresi rapat buat backup galeri
const ARCHIVE_PARAMS: &str = "\
enable-qm=1:qm-min=4:qm-max=15:sharpness=1:aq-mode=1:\
enable-cdef=1:enable-restoration=1:tune=ssim";

/// Murni / Tanpa Rugi: identik piksel ke piksel (paired dengan -crf 0)
const LOSSLESS_PARAMS: &str = "\
lossless=1:enable-qm=0:aq-mode=0:\
enable-cdef=0:enable-restoration=0:tune=psnr";

/// Teks / Screenshot / UI: aktifkan palette & intrabc biar huruf 1px bebas blur
const SCREEN_PARAMS: &str = "\
tune-content=screen:enable-palette=1:enable-intrabc=1:\
enable-qm=1:qm-min=0:sharpness=0:aq-mode=0:\
enable-cdef=0:enable-restoration=0";

/// Anime / Ilustrasi / Webtoon: jaga lineart tegas & warna flat bebas banding
const ANIME_PARAMS: &str = "\
enable-qm=1:qm-min=0:qm-max=15:sharpness=0:aq-mode=1:\
enable-palette=1:enable-cdef=1:enable-restoration=1:tune=ssim";

/// Foto / Portrait / Natural: deltaq perceptual jaga tekstur kulit & bayangan halus
const PHOTO_PARAMS: &str = "\
enable-qm=1:qm-min=0:qm-max=15:sharpness=0:aq-mode=1:\
deltaq-mode=2:enable-cdef=1:enable-restoration=1:tune=ssim";

/// Parameter wajib saat mode lossless aktif (manual maupun preset Lossless)
const LOSSLESS_OVERRIDE: &[(&str, &str)] = &[
    ("lossless", "1"),
    ("enable-qm", "0"),
    ("aq-mode", "0"),
    ("enable-cdef", "0"),
    ("enable-restoration", "0"),
];

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum AvifTuneProfile {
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
pub struct AvifPresetDefaults {
    pub default_crf: u8,
    pub default_cpu_used: u8,
    pub default_pix_fmt: &'static str,
    pub is_lossless: bool,
}

impl AvifTuneProfile {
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
    pub fn defaults(self) -> AvifPresetDefaults {
        match self {
            Self::Signature => AvifPresetDefaults {
                default_crf: 28,
                default_cpu_used: 4,
                default_pix_fmt: "yuv420p10le",
                is_lossless: false,
            },
            Self::Balanced => AvifPresetDefaults {
                default_crf: 32,
                default_cpu_used: 5,
                default_pix_fmt: "yuv420p",
                is_lossless: false,
            },
            Self::Fast => AvifPresetDefaults {
                default_crf: 34,
                default_cpu_used: 6,
                default_pix_fmt: "yuv420p",
                is_lossless: false,
            },
            Self::Archive => AvifPresetDefaults {
                default_crf: 36,
                default_cpu_used: 3,
                default_pix_fmt: "yuv420p10le",
                is_lossless: false,
            },
            Self::Lossless => AvifPresetDefaults {
                default_crf: 0,
                default_cpu_used: 5,
                default_pix_fmt: "yuv444p",
                is_lossless: true,
            },
            Self::Screen => AvifPresetDefaults {
                default_crf: 24,
                default_cpu_used: 4,
                default_pix_fmt: "yuv444p",
                is_lossless: false,
            },
            Self::Anime => AvifPresetDefaults {
                default_crf: 26,
                default_cpu_used: 4,
                default_pix_fmt: "yuv420p10le",
                is_lossless: false,
            },
            Self::Photo => AvifPresetDefaults {
                default_crf: 28,
                default_cpu_used: 3,
                default_pix_fmt: "yuv420p10le",
                is_lossless: false,
            },
            Self::None | Self::Custom => AvifPresetDefaults {
                default_crf: 28,
                default_cpu_used: 4,
                default_pix_fmt: "yuv420p10le",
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

/// Satu patokan tunggal buat images.rs (baik mode preset maupun manual lossless)
pub fn is_lossless_active(
    params_enabled: bool,
    profile: AvifTuneProfile,
    manual_lossless: bool,
) -> bool {
    manual_lossless || (params_enabled && profile == AvifTuneProfile::Lossless)
}

fn set_param(pairs: &mut Vec<(String, String)>, key: &str, value: &str) {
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

fn remove_param(pairs: &mut Vec<(String, String)>, key: &str) {
    let norm = key.trim().trim_start_matches('-').to_ascii_lowercase();
    pairs.retain(|(k, _)| k != &norm);
}

/// Terima format "qm-min=0:sharpness=0" maupun "-qm-min=0:-sharpness=0"
fn sanitize_custom(raw: &str) -> Vec<(String, String)> {
    raw.replace(['\\', '\n', '\r', '\t'], "")
        .split(':')
        .filter_map(|token| {
            let (k, v) = token.trim().split_once('=')?;
            let key = k.trim().trim_start_matches('-').to_ascii_lowercase();
            let val = v.trim();
            if key.is_empty() || val.is_empty() {
                None
            } else {
                Some((key, val.to_string()))
            }
        })
        .collect()
}

/// Rakit string `-aom-params` buat stream warna utama (`v:0`).
/// Return `None` kalau mode manual murni tanpa preset & non-lossless.
pub fn build_aom_params(
    params_enabled: bool,
    profile: AvifTuneProfile,
    custom_params: Option<&str>,
    manual_lossless: bool,
    advanced: Option<&AvifAdvanced>,
) -> Result<Option<String>, String> {
    let mut pairs: Vec<(String, String)> = Vec::new();

    if params_enabled {
        match profile {
            AvifTuneProfile::Custom => {
                if let Some(raw) = custom_params {
                    for (k, v) in sanitize_custom(raw) {
                        set_param(&mut pairs, &k, &v);
                    }
                }
            }
            other => {
                if let Some(s) = other.base_params() {
                    for (k, v) in sanitize_custom(s) {
                        set_param(&mut pairs, &k, &v);
                    }
                }
            }
        }
    }

    let lossless = is_lossless_active(params_enabled, profile, manual_lossless)
        || pairs.iter().any(|(k, v)| k == "lossless" && v == "1");

    if let Some(adv) = advanced {
        adv.apply_to_aom_params(&mut pairs, lossless)?;
    }

    if lossless {
        remove_param(&mut pairs, "qm-min");
        remove_param(&mut pairs, "qm-max");
        for (k, v) in LOSSLESS_OVERRIDE {
            set_param(&mut pairs, k, v);
        }
    }

    if pairs.is_empty() {
        Ok(None)
    } else {
        Ok(Some(
            pairs
                .into_iter()
                .map(|(k, v)| format!("{k}={v}"))
                .collect::<Vec<_>>()
                .join(":"),
        ))
    }
}

/// Racikan `-aom-params` khusus stream alpha (`v:1`, format `gray` / `gray10le`)
/// saat input gambar terdeteksi transparan.
pub fn build_alpha_aom_params(lossless: bool) -> String {
    if lossless {
        "lossless=1:enable-qm=0:aq-mode=0:enable-cdef=0:enable-restoration=0".to_string()
    } else {
        "enable-qm=1:qm-min=0:sharpness=0:aq-mode=0:enable-cdef=0:enable-restoration=0".to_string()
    }
}

/// CRF stream alpha dibikin lebih rapat dari warna supaya pinggiran transparan nggak bergerigi
pub fn resolve_alpha_crf(color_crf: u8, lossless: bool) -> u8 {
    if lossless {
        0
    } else {
        color_crf.saturating_sub(6).min(24)
    }
}
