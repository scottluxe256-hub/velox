use super::photo_advanced::JpgAdvanced;

/// Racikan andalan harian Aeroshi: tajam, ukuran ramping, tabel Huffman optimal
const SIGNATURE_PARAMS: &str = "q:v=3:huffman=optimal";

/// Standar / Seimbang: pas buat foto harian & kirim chat
const BALANCED_PARAMS: &str = "q:v=5:huffman=optimal";

/// Cepat / Ringan: skip perhitungan Huffman optimal biar simpan lebih kilat
const FAST_PARAMS: &str = "q:v=5:huffman=default";

/// Hemat Ekstrem / Arsip: ukuran kecil buat backup atau upload ringan
const ARCHIVE_PARAMS: &str = "q:v=8:huffman=optimal";

/// Kualitas Tertinggi (Near-Lossless): batas atas aman MJPEG (tetap lossy secara format JPG)
const LOSSLESS_PARAMS: &str = "q:v=2:huffman=optimal";

/// Teks / Screenshot / UI: dipadukan dengan chroma 4:4:4 (yuvj444p) biar huruf bebas halo warna
const SCREEN_PARAMS: &str = "q:v=4:huffman=optimal";

/// Anime / Ilustrasi / Webtoon: chroma 4:4:4 + q:v 3 jaga garis tinta & warna merah/hitam pekat
const ANIME_PARAMS: &str = "q:v=3:huffman=optimal";

/// Foto / Portrait / Natural: chroma 4:2:2 + q:v 2 jaga detail tekstur & gradasi kulit
const PHOTO_PARAMS: &str = "q:v=2:huffman=optimal";

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum JpgTuneProfile {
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
pub struct JpgPresetDefaults {
    pub default_qscale: u8,
    pub default_pix_fmt: &'static str,
    pub default_huffman: &'static str,
    /// Selalu false karena format JPG / encoder mjpeg tidak mendukung true lossless
    pub is_lossless: bool,
}

impl JpgTuneProfile {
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
    pub fn defaults(self) -> JpgPresetDefaults {
        match self {
            Self::Signature => JpgPresetDefaults {
                default_qscale: 3,
                default_pix_fmt: "yuvj420p",
                default_huffman: "optimal",
                is_lossless: false,
            },
            Self::Balanced => JpgPresetDefaults {
                default_qscale: 5,
                default_pix_fmt: "yuvj420p",
                default_huffman: "optimal",
                is_lossless: false,
            },
            Self::Fast => JpgPresetDefaults {
                default_qscale: 5,
                default_pix_fmt: "yuvj420p",
                default_huffman: "default",
                is_lossless: false,
            },
            Self::Archive => JpgPresetDefaults {
                default_qscale: 8,
                default_pix_fmt: "yuvj420p",
                default_huffman: "optimal",
                is_lossless: false,
            },
            Self::Lossless => JpgPresetDefaults {
                default_qscale: 2,
                default_pix_fmt: "yuvj444p",
                default_huffman: "optimal",
                is_lossless: false,
            },
            Self::Screen => JpgPresetDefaults {
                default_qscale: 4,
                default_pix_fmt: "yuvj444p",
                default_huffman: "optimal",
                is_lossless: false,
            },
            Self::Anime => JpgPresetDefaults {
                default_qscale: 3,
                default_pix_fmt: "yuvj444p",
                default_huffman: "optimal",
                is_lossless: false,
            },
            Self::Photo => JpgPresetDefaults {
                default_qscale: 2,
                default_pix_fmt: "yuvj422p",
                default_huffman: "optimal",
                is_lossless: false,
            },
            Self::None | Self::Custom => JpgPresetDefaults {
                default_qscale: 3,
                default_pix_fmt: "yuvj420p",
                default_huffman: "optimal",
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

/// Terima format "q:v=3:huffman=optimal" maupun "-q:v=3:-huffman=optimal"
const ALLOWED_JPG_KEYS: &[&str] = &[
    "q:v",
    "qscale",
    "huffman",
    "qmin",
    "qmax",
    "lmin",
    "lmax",
    "mbd",
    "pred",
];

fn sanitize_custom(raw: &str) -> Vec<(String, String)> {
    raw.replace(['\\', '\n', '\r', '\t'], "")
        .split(':')
        .filter_map(|token| {
            let (k, v) = token.trim().split_once('=')?;
            let key = k.trim().trim_start_matches('-').to_ascii_lowercase();
            let val = v.trim();
            if key.is_empty() || val.is_empty() || !ALLOWED_JPG_KEYS.contains(&key.as_str()) {
                None
            } else {
                Some((key, val.to_string()))
            }
        })
        .collect()
}

pub fn build_jpg_params(
    params_enabled: bool,
    profile: JpgTuneProfile,
    custom_params: Option<&str>,
    qscale_override: Option<u8>,
    advanced: Option<&JpgAdvanced>,
) -> Result<Vec<String>, String> {
    let mut pairs: Vec<(String, String)> = Vec::new();

    if params_enabled {
        match profile {
            JpgTuneProfile::Custom => {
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

    if let Some(q) = qscale_override {
        set_flag(&mut pairs, "q:v", &q.clamp(2, 31).to_string());
    }

    let mut args = Vec::with_capacity(pairs.len() * 2);
    for (k, v) in pairs {
        args.push(format!("-{k}"));
        args.push(v);
    }
    if let Some(adv) = advanced {
        adv.apply_to_mjpeg_args(&mut args)?;
    }
    Ok(args)
}
