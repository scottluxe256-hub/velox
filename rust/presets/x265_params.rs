use super::filters::ColorRange;

/// Racikan andalan harian (persis sesuai setting original)
const SIGNATURE_PARAMS: &str = "\
ref=5:bframes=5:aq-mode=3:aq-strength=0.8:qg-size=32:\
psy-rd=1.5:psy-rdoq=1.0:rdoq-level=2:deblock=-1,-1:\
rc-lookahead=60:me=umh:merange=24:subme=4:\
wpp=1:frame-threads=0:pools=+:no-sao=1:open-gop=0";

/// Standar / Seimbang: aman buat vlog, kamera HP, dan sosmed
const BALANCED_PARAMS: &str = "\
ref=3:bframes=4:b-adapt=1:aq-mode=2:aq-strength=1.0:deblock=0,0:\
rc-lookahead=20:me=hex:merange=16:subme=2:\
early-skip=1:limit-refs=3:sao=1:open-gop=0:\
wpp=1:frame-threads=0:pools=+";

/// Cepat / Ringan: buat video panjang atau biar HP tetap adem
const FAST_PARAMS: &str = "\
ref=2:bframes=3:b-adapt=0:aq-mode=2:aq-strength=1.0:\
rc-lookahead=15:me=hex:merange=12:subme=1:\
early-skip=1:fast-intra=1:limit-refs=3:limit-modes=1:rskip=1:\
sao=1:open-gop=0:wpp=1:frame-threads=0:pools=+";

/// Rekaman Layar / Teks: huruf kecil & garis UI tetap tajam
const SCREEN_PARAMS: &str = "\
ref=3:bframes=4:b-adapt=1:aq-mode=1:aq-strength=0.8:deblock=-1,-1:\
rc-lookahead=20:me=hex:merange=16:subme=2:\
tskip=1:no-sao=1:no-strong-intra-smoothing=1:open-gop=0:\
wpp=1:frame-threads=0:pools=+";

/// Hemat Ukuran / Arsip: file sekecil mungkin buat backup
const ARCHIVE_PARAMS: &str = "\
ref=4:bframes=6:b-adapt=2:aq-mode=2:aq-strength=0.9:psy-rd=1.0:\
deblock=0,0:rc-lookahead=30:me=hex:merange=16:subme=3:\
sao=1:open-gop=0:wpp=1:frame-threads=0:pools=+";

/// Anime / Kartun: garis tegas & warna flat minim banding
const ANIME_PARAMS: &str = "\
ref=5:bframes=5:aq-mode=3:aq-strength=0.8:qg-size=32:\
psy-rd=1.5:psy-rdoq=1.0:rdoq-level=2:deblock=-1,-1:\
rc-lookahead=60:me=umh:merange=24:subme=4:\
wpp=1:frame-threads=0:pools=+:no-sao=1:no-strong-intra-smoothing=1:open-gop=0";

/// Cinematic / Film: jaga tekstur halus, grain, dan bayangan
const CINEMATIC_PARAMS: &str = "\
ref=4:bframes=4:aq-mode=2:aq-strength=1.0:qg-size=32:\
psy-rd=2.0:psy-rdoq=1.2:rdoq-level=2:deblock=-1,-1:\
rc-lookahead=40:me=umh:merange=24:subme=3:\
wpp=1:frame-threads=0:pools=+:no-sao=1:open-gop=0";

/// Game / Cepat: tahan adegan gerak cepat tanpa bikin HP kepanasan
const GAME_PARAMS: &str = "\
ref=3:bframes=3:b-adapt=1:aq-mode=3:aq-strength=0.9:qg-size=32:\
psy-rd=1.2:psy-rdoq=0.8:rdoq-level=1:deblock=-1,-1:\
rc-lookahead=25:me=hex:merange=16:subme=2:\
wpp=1:frame-threads=0:pools=+:no-sao=1:open-gop=0";

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum X265TuneProfile {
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

impl X265TuneProfile {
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

pub fn build_x265_params(
    params_enabled: bool,
    profile: X265TuneProfile,
    custom_params: Option<&str>,
    color_bt709: bool,
    color_range: ColorRange,
    is_cbr: bool,
    pass_info: Option<(u8, &str)>,
) -> Option<String> {
    let mut parts: Vec<String> = Vec::new();

    if params_enabled {
        let preset_str = match profile {
            X265TuneProfile::Signature => Some(SIGNATURE_PARAMS),
            X265TuneProfile::Balanced => Some(BALANCED_PARAMS),
            X265TuneProfile::Fast => Some(FAST_PARAMS),
            X265TuneProfile::Screen => Some(SCREEN_PARAMS),
            X265TuneProfile::Archive => Some(ARCHIVE_PARAMS),
            X265TuneProfile::Anime => Some(ANIME_PARAMS),
            X265TuneProfile::Cinematic => Some(CINEMATIC_PARAMS),
            X265TuneProfile::Game => Some(GAME_PARAMS),
            X265TuneProfile::Custom => {
                if let Some(raw) = custom_params {
                    parts.extend(sanitize_custom(raw));
                }
                None
            }
            X265TuneProfile::None => None,
        };

        if let Some(s) = preset_str {
            parts.extend(s.split(':').map(str::to_string));
        }
    }

    if color_bt709 {
        push_if_missing(&mut parts, "colorprim", "bt709");
        push_if_missing(&mut parts, "transfer", "bt709");
        push_if_missing(&mut parts, "colormatrix", "bt709");
    }
    if let Some(range_str) = color_range.as_x265_str() {
        push_if_missing(&mut parts, "range", range_str);
    }
    if is_cbr {
        set_param(&mut parts, "strict-cbr", "1");
    }
    if let Some((pass_num, stats_path)) = pass_info {
        set_param(&mut parts, "pass", &pass_num.to_string());
        set_param(&mut parts, "stats", stats_path);
    }

    if parts.is_empty() {
        None
    } else {
        Some(parts.join(":"))
    }
}
