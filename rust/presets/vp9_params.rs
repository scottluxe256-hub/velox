/// Racikan andalan harian Velox: kompresi kuat, ARNR halus, CRF bersih (aq-mode=0)
const SIGNATURE_PARAMS: &str = "\
lag-in-frames=25:auto-alt-ref=1:arnr-maxframes=5:arnr-strength=2:\
aq-mode=0:enable-tpl=1:sharpness=1:tune-content=default";

/// Standar / Seimbang: aman buat vlog, kamera HP, dan pemakaian harian di T610
const BALANCED_PARAMS: &str = "\
lag-in-frames=16:auto-alt-ref=1:arnr-maxframes=5:arnr-strength=3:\
aq-mode=0:enable-tpl=1:sharpness=0:tune-content=default";

/// Cepat / Ringan: tanpa lookahead berat & tanpa ARNR biar HP tetap adem
const FAST_PARAMS: &str = "\
lag-in-frames=8:auto-alt-ref=0:arnr-maxframes=0:arnr-strength=0:\
aq-mode=0:enable-tpl=0:sharpness=0:tune-content=default";

/// Rekaman Layar / Teks: tune-content=screen aktif, ARNR mati biar huruf 1px tetap tajam
const SCREEN_PARAMS: &str = "\
lag-in-frames=16:auto-alt-ref=1:arnr-maxframes=0:arnr-strength=0:\
aq-mode=0:enable-tpl=1:sharpness=2:tune-content=screen";

/// Hemat Ukuran / Arsip: ARNR & variance AQ aktif biar file sekecil mungkin
const ARCHIVE_PARAMS: &str = "\
lag-in-frames=25:auto-alt-ref=1:arnr-maxframes=7:arnr-strength=4:\
aq-mode=1:enable-tpl=1:sharpness=0:tune-content=default";

/// Anime / Kartun: ARNR mati (garis cel bebas licin/ghosting), aq-mode=1 jaga warna flat
const ANIME_PARAMS: &str = "\
lag-in-frames=25:auto-alt-ref=1:arnr-maxframes=0:arnr-strength=0:\
aq-mode=1:enable-tpl=1:sharpness=1:tune-content=default";

/// Cinematic / Film: jaga detail bayangan & tekstur natural (variance AQ + ARNR sedang)
const CINEMATIC_PARAMS: &str = "\
lag-in-frames=25:auto-alt-ref=1:arnr-maxframes=7:arnr-strength=3:\
aq-mode=1:enable-tpl=1:sharpness=0:tune-content=default";

/// Game / Cepat: complexity AQ (aq-mode=2) buat adegan ramai & gerak cepat
const GAME_PARAMS: &str = "\
lag-in-frames=16:auto-alt-ref=1:arnr-maxframes=0:arnr-strength=0:\
aq-mode=2:enable-tpl=1:sharpness=1:tune-content=default";

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum Vp9TuneProfile {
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

impl Vp9TuneProfile {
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

/// Terima format "aq-mode=1:sharpness=2" maupun "-aq-mode=1:-sharpness=2"
const ALLOWED_VP9_KEYS: &[&str] = &[
    "lag-in-frames",
    "auto-alt-ref",
    "arnr-maxframes",
    "arnr-strength",
    "arnr-type",
    "aq-mode",
    "enable-tpl",
    "sharpness",
    "tune-content",
    "tune",
    "static-thresh",
    "drop-threshold",
    "error-resilient",
    "lossless",
    "undershoot-pct",
    "overshoot-pct",
    "minsection-pct",
    "maxsection-pct",
    "max-intra-rate",
    "max-inter-rate",
    "gf-cbr-boost",
    "noise-sensitivity",
    "corpus-complexity",
    "qmin",
    "qmax",
];

fn sanitize_custom(raw: &str) -> Vec<(String, String)> {
    raw.replace(['\\', '\n', '\r', '\t'], "")
        .split(':')
        .filter_map(|token| {
            let (k, v) = token.trim().split_once('=')?;
            let key = k.trim().trim_start_matches('-').to_ascii_lowercase();
            let val = v.trim();
            if key.is_empty() || val.is_empty() || !ALLOWED_VP9_KEYS.contains(&key.as_str()) {
                None
            } else {
                Some((key, val.to_string()))
            }
        })
        .collect()
}

pub fn build_vp9_pairs(
    params_enabled: bool,
    profile: Vp9TuneProfile,
    custom_params: Option<&str>,
    is_alpha: bool,
    is_realtime: bool,
) -> Vec<(String, String)> {
    let mut pairs: Vec<(String, String)> = Vec::new();

    if params_enabled {
        let preset_str = match profile {
            Vp9TuneProfile::Signature => Some(SIGNATURE_PARAMS),
            Vp9TuneProfile::Balanced => Some(BALANCED_PARAMS),
            Vp9TuneProfile::Fast => Some(FAST_PARAMS),
            Vp9TuneProfile::Screen => Some(SCREEN_PARAMS),
            Vp9TuneProfile::Archive => Some(ARCHIVE_PARAMS),
            Vp9TuneProfile::Anime => Some(ANIME_PARAMS),
            Vp9TuneProfile::Cinematic => Some(CINEMATIC_PARAMS),
            Vp9TuneProfile::Game => Some(GAME_PARAMS),
            Vp9TuneProfile::Custom => {
                if let Some(raw) = custom_params {
                    for (k, v) in sanitize_custom(raw) {
                        set_flag(&mut pairs, &k, &v);
                    }
                }
                None
            }
            Vp9TuneProfile::None => None,
        };

        if let Some(s) = preset_str {
            for (k, v) in sanitize_custom(s) {
                set_flag(&mut pairs, &k, &v);
            }
        }
    }

    // Pengaman wajib kalau pakai yuva420p (transparan): auto-alt-ref=1 merusak alpha
    if is_alpha {
        set_flag(&mut pairs, "auto-alt-ref", "0");
    }
    if is_realtime {
        set_flag(&mut pairs, "lag-in-frames", "0");
        set_flag(&mut pairs, "auto-alt-ref", "0");
    }

    pairs
}

pub fn build_vp9_params(
    params_enabled: bool,
    profile: Vp9TuneProfile,
    custom_params: Option<&str>,
    is_alpha: bool,
    is_realtime: bool,
) -> Vec<String> {
    let pairs = build_vp9_pairs(params_enabled, profile, custom_params, is_alpha, is_realtime);
    let mut args = Vec::with_capacity(pairs.len() * 2);
    for (k, v) in pairs {
        args.push(format!("-{k}"));
        args.push(v);
    }
    args
}
