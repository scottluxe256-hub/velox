use super::photo_advanced::HeicAdvanced;

/// Racikan andalan harian Aeroshi: tajam, ukuran tipis, chroma & tekstur terjaga (10-bit 4:2:0)
const SIGNATURE_PARAMS: &str = "\
aq-mode=3:aq-strength=0.90:psy-rd=1.80:psy-rdoq=1.00:rdoq-level=2:\
deblock=-1,-1:no-sao=1:no-strong-intra-smoothing=1:rect=1:amp=1";

/// Standar / Seimbang: aman & lebih ringan buat foto harian
const BALANCED_PARAMS: &str = "\
aq-mode=2:aq-strength=0.80:psy-rd=1.50:psy-rdoq=0.60:rdoq-level=1:\
deblock=0,0:no-sao=1";

/// Cepat / Ringan: hemat waktu & suhu HP saat batch banyak foto
const FAST_PARAMS: &str = "\
aq-mode=1:aq-strength=0.70:psy-rd=1.20:deblock=0,0:no-sao=1:fast-intra=1";

/// Hemat Ekstrem / Arsip: peras ukuran sekecil mungkin buat backup galeri
const ARCHIVE_PARAMS: &str = "\
aq-mode=3:aq-strength=1.00:psy-rd=1.60:psy-rdoq=1.20:rdoq-level=2:\
deblock=-1,-1:no-sao=1";

/// Murni / Tanpa Rugi: identik piksel ke piksel (paired dengan lossless=1)
const LOSSLESS_PARAMS: &str = "\
lossless=1:no-sao=1:aq-mode=0:psy-rd=0:psy-rdoq=0";

/// Teks / Screenshot / UI: aktifkan tskip + 4:4:4 biar huruf 1px bebas blur & halo warna
const SCREEN_PARAMS: &str = "\
no-sao=1:no-strong-intra-smoothing=1:tskip=1:tskip-fast=0:\
aq-mode=0:psy-rd=2.00:deblock=-2,-2";

/// Anime / Ilustrasi / Webtoon: jaga lineart tegas & warna flat bebas banding
const ANIME_PARAMS: &str = "\
aq-mode=3:aq-strength=0.95:psy-rd=2.00:psy-rdoq=1.20:rdoq-level=2:\
deblock=-1,-1:no-sao=1:no-strong-intra-smoothing=1:tu-intra-depth=3";

/// Foto / Portrait / Natural: jaga tekstur kulit & gradasi bayangan halus
const PHOTO_PARAMS: &str = "\
aq-mode=2:aq-strength=0.90:psy-rd=1.80:psy-rdoq=1.00:rdoq-level=2:\
deblock=-1,-1:no-sao=1";

/// Parameter wajib single-frame intra HEIC (selalu dipasang terakhir agar muxing tetap valid)
const STILL_MANDATORY: &[(&str, &str)] = &[
    ("keyint", "1"),
    ("min-keyint", "1"),
    ("scenecut", "0"),
    ("bframes", "0"),
    ("open-gop", "0"),
    ("repeat-headers", "0"),
    ("aud", "0"),
    ("info", "0"),
    ("log-level", "error"),
    ("colorprim", "bt709"),
    ("transfer", "bt709"),
    ("colormatrix", "bt709"),
    ("range", "full"),
];

const LOSSLESS_OVERRIDE: &[(&str, &str)] = &[
    ("lossless", "1"),
    ("no-sao", "1"),
    ("aq-mode", "0"),
    ("psy-rd", "0"),
    ("psy-rdoq", "0"),
];

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum HeicTuneProfile {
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
pub struct HeicPresetDefaults {
    pub default_crf: u8,
    pub default_effort: u8, // 0 (placebo) ..= 8 (ultrafast), sejajar cpu-used AVIF
    pub default_pix_fmt: &'static str,
    pub is_lossless: bool,
}

impl HeicTuneProfile {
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

    pub fn defaults(self) -> HeicPresetDefaults {
        match self {
            Self::Signature => HeicPresetDefaults {
                default_crf: 24,
                default_effort: 3, // slow
                default_pix_fmt: "yuv420p10le",
                is_lossless: false,
            },
            Self::Balanced => HeicPresetDefaults {
                default_crf: 27,
                default_effort: 4, // medium
                default_pix_fmt: "yuv420p",
                is_lossless: false,
            },
            Self::Fast => HeicPresetDefaults {
                default_crf: 29,
                default_effort: 6, // faster
                default_pix_fmt: "yuv420p",
                is_lossless: false,
            },
            Self::Archive => HeicPresetDefaults {
                default_crf: 31,
                default_effort: 2, // slower
                default_pix_fmt: "yuv420p10le",
                is_lossless: false,
            },
            Self::Lossless => HeicPresetDefaults {
                default_crf: 0,
                default_effort: 4, // medium
                default_pix_fmt: "yuv444p",
                is_lossless: true,
            },
            Self::Screen => HeicPresetDefaults {
                default_crf: 20,
                default_effort: 3, // slow
                default_pix_fmt: "yuv444p",
                is_lossless: false,
            },
            Self::Anime => HeicPresetDefaults {
                default_crf: 22,
                default_effort: 3, // slow
                default_pix_fmt: "yuv420p10le",
                is_lossless: false,
            },
            Self::Photo => HeicPresetDefaults {
                default_crf: 24,
                default_effort: 2, // slower
                default_pix_fmt: "yuv420p10le",
                is_lossless: false,
            },
            Self::None | Self::Custom => HeicPresetDefaults {
                default_crf: 24,
                default_effort: 3, // slow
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

/// Konversi slider effort UI 0..=8 ke preset libx265 (0 paling lambat/tajam, 8 paling cepat)
pub fn effort_to_preset(effort: u8) -> &'static str {
    match effort.min(8) {
        0 => "placebo",
        1 => "veryslow",
        2 => "slower",
        3 => "slow",
        4 => "medium",
        5 => "fast",
        6 => "faster",
        7 => "veryfast",
        _ => "ultrafast",
    }
}

pub fn is_lossless_active(
    params_enabled: bool,
    profile: HeicTuneProfile,
    manual_lossless: bool,
) -> bool {
    manual_lossless || (params_enabled && profile == HeicTuneProfile::Lossless)
}

fn set_param_aliases(pairs: &mut Vec<(String, String)>, aliases: &[&str], key: &str, value: &str) {
    pairs.retain(|(k, _)| !aliases.iter().any(|a| k == *a));
    pairs.push((key.to_string(), value.to_string()));
}

fn set_param(pairs: &mut Vec<(String, String)>, key: &str, value: &str) {
    let norm = key.trim().trim_start_matches('-').to_ascii_lowercase();
    if norm.is_empty() {
        return;
    }
    if norm == "sao" || norm == "no-sao" {
        set_param_aliases(pairs, &["sao", "no-sao"], &norm, value);
        return;
    }
    if norm == "strong-intra-smoothing" || norm == "no-strong-intra-smoothing" {
        set_param_aliases(
            pairs,
            &["strong-intra-smoothing", "no-strong-intra-smoothing"],
            &norm,
            value,
        );
        return;
    }
    if let Some(entry) = pairs.iter_mut().find(|(k, _)| k == &norm) {
        entry.1 = value.to_string();
    } else {
        pairs.push((norm, value.to_string()));
    }
}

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

pub fn build_x265_params(
    params_enabled: bool,
    profile: HeicTuneProfile,
    custom_params: Option<&str>,
    manual_lossless: bool,
    advanced: Option<&HeicAdvanced>,
) -> Result<String, String> {
    let mut pairs: Vec<(String, String)> = Vec::new();

    if params_enabled {
        match profile {
            HeicTuneProfile::Custom => {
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
        adv.apply_to_x265_params(&mut pairs, lossless)?;
    }

    if lossless {
        for (k, v) in LOSSLESS_OVERRIDE {
            set_param(&mut pairs, k, v);
        }
    }

    for (k, v) in STILL_MANDATORY {
        set_param(&mut pairs, k, v);
    }

    Ok(pairs
        .into_iter()
        .map(|(k, v)| format!("{k}={v}"))
        .collect::<Vec<_>>()
        .join(":"))
}

pub fn build_alpha_x265_params(lossless: bool) -> String {
    let base = if lossless {
        "lossless=1:no-sao=1:aq-mode=0:psy-rd=0:psy-rdoq=0"
    } else {
        "no-sao=1:aq-mode=0:psy-rd=0:psy-rdoq=0:deblock=0,0"
    };
    format!(
        "{base}:keyint=1:min-keyint=1:scenecut=0:bframes=0:open-gop=0:\
         repeat-headers=0:aud=0:info=0:log-level=error:range=full"
    )
}

pub fn resolve_alpha_crf(color_crf: u8, lossless: bool) -> u8 {
    if lossless {
        0
    } else {
        color_crf.saturating_sub(6).min(24)
    }
}
