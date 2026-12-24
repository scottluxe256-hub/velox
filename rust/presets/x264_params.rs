use super::filters::ColorRange;

/// Racikan andalan harian (memanfaatkan kecepatan x264: ref=8, bframes=8, umh, subme=9)
const SIGNATURE_PARAMS: &str = "\
ref=8:bframes=8:b-adapt=2:b-pyramid=normal:direct=auto:weightb=1:weightp=2:\
aq-mode=3:aq-strength=0.8:psy-rd=1.0,0.15:deblock=-1,-1:trellis=2:\
rc-lookahead=60:me=umh:merange=24:subme=9:\
mixed-refs=1:8x8dct=1:partitions=all:no-dct-decimate=1:no-fast-pskip=1:open-gop=0";

/// Standar / Seimbang: cepat, tajam, dan aman di Level 4.1 (1080p) buat sosmed & perangkat lama
const BALANCED_PARAMS: &str = "\
ref=4:bframes=5:b-adapt=2:b-pyramid=normal:direct=auto:weightp=2:\
aq-mode=2:aq-strength=1.0:psy-rd=1.0,0.0:deblock=0,0:trellis=1:\
rc-lookahead=40:me=umh:merange=16:subme=7:\
mixed-refs=1:8x8dct=1:open-gop=0";

/// Cepat / Ringan: buat video panjang atau biar HP tetap adem
const FAST_PARAMS: &str = "\
ref=2:bframes=3:b-adapt=1:direct=spatial:weightp=1:\
aq-mode=2:aq-strength=1.0:deblock=0,0:trellis=0:\
rc-lookahead=20:me=hex:merange=16:subme=5:\
8x8dct=1:fast-pskip=1:dct-decimate=1:open-gop=0";

/// Rekaman Layar / Teks: huruf kecil & garis UI tetap tajam minim halo
const SCREEN_PARAMS: &str = "\
ref=5:bframes=6:b-adapt=2:b-pyramid=normal:direct=auto:weightp=2:\
aq-mode=1:aq-strength=0.8:psy-rd=0.4,0.0:deblock=-1,-1:trellis=1:\
rc-lookahead=40:me=umh:merange=16:subme=8:\
mixed-refs=1:8x8dct=1:no-dct-decimate=1:no-fast-pskip=1:open-gop=0";

/// Hemat Ukuran / Arsip: bframes tinggi & trellis=2 buat file sekecil mungkin
const ARCHIVE_PARAMS: &str = "\
ref=8:bframes=10:b-adapt=2:b-pyramid=normal:direct=auto:weightb=1:weightp=2:\
aq-mode=2:aq-strength=0.9:psy-rd=0.8,0.1:deblock=0,0:trellis=2:\
rc-lookahead=60:me=umh:merange=24:subme=9:\
mixed-refs=1:8x8dct=1:open-gop=0";

/// Anime / Kartun: warna flat bersih & garis cel tetap rapi (bisa tweak deblock=1,1 atau -1,-1)
const ANIME_PARAMS: &str = "\
ref=8:bframes=8:b-adapt=2:b-pyramid=normal:direct=auto:weightb=1:weightp=2:\
aq-mode=3:aq-strength=0.6:psy-rd=0.5,0.0:deblock=0,0:trellis=2:\
rc-lookahead=60:me=umh:merange=24:subme=9:\
mixed-refs=1:8x8dct=1:partitions=all:no-dct-decimate=1:no-fast-pskip=1:open-gop=0";

/// Cinematic / Film: jaga film grain, detail kulit, dan bayangan halus
const CINEMATIC_PARAMS: &str = "\
ref=6:bframes=6:b-adapt=2:b-pyramid=normal:direct=auto:weightb=1:weightp=2:\
aq-mode=2:aq-strength=1.0:psy-rd=1.0,0.15:deblock=-1,-1:trellis=2:\
rc-lookahead=50:me=umh:merange=24:subme=9:\
mixed-refs=1:8x8dct=1:partitions=all:no-dct-decimate=1:no-fast-pskip=1:open-gop=0";

/// Game / Cepat: tahan adegan gerak cepat tanpa bikin HP kepanasan
const GAME_PARAMS: &str = "\
ref=4:bframes=4:b-adapt=1:b-pyramid=normal:direct=auto:weightp=2:\
aq-mode=3:aq-strength=0.9:psy-rd=1.0,0.1:deblock=-1,-1:trellis=1:\
rc-lookahead=30:me=umh:merange=24:subme=7:\
mixed-refs=1:8x8dct=1:open-gop=0";

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum X264TuneProfile {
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

impl X264TuneProfile {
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

pub fn build_x264_params(
    params_enabled: bool,
    profile: X264TuneProfile,
    custom_params: Option<&str>,
    color_bt709: bool,
    color_range: ColorRange,
    is_cbr: bool,
) -> Option<String> {
    let mut parts: Vec<String> = Vec::new();

    if params_enabled {
        let preset_str = match profile {
            X264TuneProfile::Signature => Some(SIGNATURE_PARAMS),
            X264TuneProfile::Balanced => Some(BALANCED_PARAMS),
            X264TuneProfile::Fast => Some(FAST_PARAMS),
            X264TuneProfile::Screen => Some(SCREEN_PARAMS),
            X264TuneProfile::Archive => Some(ARCHIVE_PARAMS),
            X264TuneProfile::Anime => Some(ANIME_PARAMS),
            X264TuneProfile::Cinematic => Some(CINEMATIC_PARAMS),
            X264TuneProfile::Game => Some(GAME_PARAMS),
            X264TuneProfile::Custom => {
                if let Some(raw) = custom_params {
                    parts.extend(sanitize_custom(raw));
                }
                None
            }
            X264TuneProfile::None => None,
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

    // x264 memakai `fullrange=off/on`, bukan `range=limited/full` seperti x265
    let fullrange = match color_range {
        ColorRange::Keep => None,
        ColorRange::Limited => Some("off"),
        ColorRange::Full => Some("on"),
    };
    if let Some(val) = fullrange {
        push_if_missing(&mut parts, "fullrange", val);
    }
    if is_cbr {
        set_param(&mut parts, "nal-hrd", "cbr");
        set_param(&mut parts, "force-cfr", "1");
    }

    if parts.is_empty() {
        None
    } else {
        Some(parts.join(":"))
    }
}
