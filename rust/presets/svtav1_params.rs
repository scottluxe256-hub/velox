use super::filters::ColorRange;

/// Racikan andalan harian Velox: detail tajam, garis bersih (enable-tf=0), perceptual VQ
const SIGNATURE_PARAMS: &str = "\
tune=0:enable-qm=1:qm-min=0:qm-max=15:enable-overlays=1:\
scd=1:lookahead=40:enable-tf=0:enable-dlf=1:\
enable-restoration=1:enable-cdef=1:scm=2:film-grain=0";

/// Standar / Seimbang: aman buat vlog, kamera HP, dan sosmed
const BALANCED_PARAMS: &str = "\
tune=0:enable-qm=1:qm-min=4:qm-max=15:enable-overlays=1:\
scd=1:lookahead=30:enable-tf=1:enable-dlf=1:\
enable-restoration=1:enable-cdef=1:scm=0:film-grain=0";

/// Cepat / Ringan: buat video panjang atau HP tetap adem + decode ringan
const FAST_PARAMS: &str = "\
tune=0:fast-decode=1:enable-qm=1:qm-min=8:qm-max=15:enable-overlays=0:\
scd=1:lookahead=15:enable-tf=1:enable-dlf=1:\
enable-restoration=0:enable-cdef=1:scm=0:film-grain=0";

/// Rekaman Layar / Teks: screen content mode aktif & garis huruf 1px tetap tajam
const SCREEN_PARAMS: &str = "\
tune=0:enable-qm=1:qm-min=0:qm-max=12:enable-overlays=1:\
scd=1:lookahead=30:enable-tf=0:enable-dlf=1:\
enable-restoration=1:enable-cdef=0:scm=1:film-grain=0";

/// Hemat Ukuran / Arsip: rasio kompresi paling rapat buat backup
const ARCHIVE_PARAMS: &str = "\
tune=0:enable-qm=1:qm-min=4:qm-max=15:enable-overlays=1:\
scd=1:lookahead=60:enable-tf=1:enable-dlf=1:\
enable-restoration=1:enable-cdef=1:scm=2:film-grain=0";

/// Anime / Kartun: minim ghosting (enable-tf=0), warna flat adaptif & garis tegas
const ANIME_PARAMS: &str = "\
tune=0:enable-qm=1:qm-min=0:qm-max=15:enable-overlays=1:\
scd=1:lookahead=50:enable-tf=0:enable-dlf=1:\
enable-restoration=1:enable-cdef=1:scm=2:film-grain=0";

/// Cinematic / Film: jaga tekstur halus, bayangan & karakter footage natural
const CINEMATIC_PARAMS: &str = "\
tune=0:enable-qm=1:qm-min=2:qm-max=15:enable-overlays=1:\
scd=1:lookahead=40:enable-tf=1:enable-dlf=1:\
enable-restoration=1:enable-cdef=1:scm=0:film-grain=0:film-grain-denoise=0";

/// Game / Cepat: tahan adegan gerak cepat & decoding mulus
const GAME_PARAMS: &str = "\
tune=0:fast-decode=1:enable-qm=1:qm-min=4:qm-max=15:enable-overlays=1:\
scd=1:lookahead=25:enable-tf=1:enable-dlf=1:\
enable-restoration=1:enable-cdef=1:scm=0:film-grain=0";

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum SvtAv1TuneProfile {
    None,
    Signature,
    Balanced,
    Fast,
    Screen,
    Archive,
    Anime,
    Cinematic,
    Game,
    Custom,
}

impl SvtAv1TuneProfile {
    pub fn from_opt(raw: Option<&str>) -> Self {
        match raw.map(|s| s.trim().to_ascii_lowercase()).as_deref() {
            Some("signature") | Some("velox") | Some("velox_signature") => Self::Signature,
            Some("balanced") | Some("standard") | Some("standar") | Some("seimbang") => {
                Self::Balanced
            }
            Some("fast") | Some("light") | Some("cepat") | Some("ringan") => Self::Fast,
            Some("screen") | Some("screen_record") | Some("text") | Some("teks")
            | Some("layar") => Self::Screen,
            Some("archive") | Some("compact") | Some("hemat") | Some("arsip") => Self::Archive,
            Some("anime") | Some("kartun") | Some("cartoon") => Self::Anime,
            Some("cinematic") | Some("film") => Self::Cinematic,
            Some("game") | Some("gaming") => Self::Game,
            Some("custom") | Some("kustom") => Self::Custom,
            _ => Self::None,
        }
    }
}

fn push_if_missing(parts: &mut Vec<String>, key: &str, value: &str) {
    let prefix = format!("{key}=");
    let exists = parts
        .iter()
        .any(|p| p.to_ascii_lowercase().starts_with(&prefix));
    if !exists {
        parts.push(format!("{key}={value}"));
    }
}

fn set_param(parts: &mut Vec<String>, key: &str, value: &str) {
    let lower = key.to_ascii_lowercase();
    let prefix = format!("{lower}=");
    parts.retain(|p| {
        let pl = p.to_ascii_lowercase();
        pl != lower && !pl.starts_with(&prefix)
    });
    parts.push(format!("{key}={value}"));
}

fn sanitize_custom(raw: &str) -> Vec<String> {
    raw.replace(['\\', '\n', '\r', '\t'], "")
        .split(':')
        .filter_map(|token| {
            let clean = token.trim().trim_start_matches('-');
            if clean.is_empty() {
                return None;
            }
            if let Some((k, v)) = clean.split_once('=') {
                let key = k.trim();
                let val = v.trim();
                if key.is_empty() || val.is_empty() {
                    None
                } else {
                    Some(format!("{key}={val}"))
                }
            } else if !clean.contains(char::is_whitespace) {
                Some(clean.to_string())
            } else {
                None
            }
        })
        .collect()
}

pub fn build_svtav1_params(
    params_enabled: bool,
    profile: SvtAv1TuneProfile,
    custom_params: Option<&str>,
    color_bt709: bool,
    color_range: ColorRange,
    rc_mode: Option<u8>,
) -> Option<String> {
    let mut parts: Vec<String> = Vec::new();

    if params_enabled {
        let preset_str = match profile {
            SvtAv1TuneProfile::Signature => Some(SIGNATURE_PARAMS),
            SvtAv1TuneProfile::Balanced => Some(BALANCED_PARAMS),
            SvtAv1TuneProfile::Fast => Some(FAST_PARAMS),
            SvtAv1TuneProfile::Screen => Some(SCREEN_PARAMS),
            SvtAv1TuneProfile::Archive => Some(ARCHIVE_PARAMS),
            SvtAv1TuneProfile::Anime => Some(ANIME_PARAMS),
            SvtAv1TuneProfile::Cinematic => Some(CINEMATIC_PARAMS),
            SvtAv1TuneProfile::Game => Some(GAME_PARAMS),
            SvtAv1TuneProfile::Custom => {
                if let Some(raw) = custom_params {
                    parts.extend(sanitize_custom(raw));
                }
                None
            }
            SvtAv1TuneProfile::None => None,
        };

        if let Some(s) = preset_str {
            parts.extend(s.split(':').map(str::to_string));
        }
    }

    // Syntax warna SVT-AV1: color-primaries / transfer-characteristics / matrix-coefficients
    if color_bt709 {
        push_if_missing(&mut parts, "color-primaries", "bt709");
        push_if_missing(&mut parts, "transfer-characteristics", "bt709");
        push_if_missing(&mut parts, "matrix-coefficients", "bt709");
    }

    // color-range SVT-AV1: 0 = Limited (tv), 1 = Full (pc)
    let svt_range = match color_range {
        ColorRange::Keep => None,
        ColorRange::Limited => Some("0"),
        ColorRange::Full => Some("1"),
    };
    if let Some(val) = svt_range {
        push_if_missing(&mut parts, "color-range", val);
    }
    if let Some(rc) = rc_mode {
        set_param(&mut parts, "rc", &rc.to_string());
    }

    if parts.is_empty() {
        None
    } else {
        Some(parts.join(":"))
    }
}
