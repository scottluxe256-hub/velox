/// Racikan andalan harian Velox (persis contoh sorry.mp4 & fortress.opus)
const SIGNATURE_FILTERS: &str = "\
equalizer=f=300:width_type=o:width=1.5:g=-2.0,\
equalizer=f=2500:width_type=o:width=1.8:g=1.5,\
highshelf=f=9000:g=2.0,\
extrastereo=m=1.32,\
alimiter=limit=0.98:attack=5:release=60";

/// Enhanced / Vocal Pop (persis contoh output_enhanced_normal_speed.mp4 tanpa -ss & fade hardcode)
const ENHANCED_FILTERS: &str = "\
highpass=f=40,\
bass=g=1.5:f=120,\
equalizer=f=200:width_type=h:width=100:g=1.0,\
equalizer=f=600:width_type=h:width=300:g=-0.8,\
equalizer=f=1800:width_type=h:width=1000:g=2.1,\
equalizer=f=3500:width_type=h:width=1000:g=-2.0,\
aecho=1.0:0.08:20:0.005,\
stereotools=mlev=1.27:slev=0.95,\
dynaudnorm=f=150:g=15:p=0.95,\
alimiter=limit=0.98";

/// Slowed & Chill (persis contoh output_slowed_final.mp4 tanpa -ss & fade hardcode)
const SLOWED_FILTERS: &str = "\
asetrate=48000*0.90,\
atempo=1.0111,\
aresample=48000,\
highpass=f=40,\
bass=g=1.5:f=120,\
equalizer=f=200:width_type=h:width=100:g=1.0,\
equalizer=f=600:width_type=h:width=300:g=-0.8,\
equalizer=f=1800:width_type=h:width=1000:g=1.0,\
equalizer=f=3500:width_type=h:width=1000:g=-1.0,\
aecho=1.0:0.08:20:0.005,\
stereotools=mlev=1.0:slev=0.95,\
dynaudnorm=f=150:g=15:p=0.95,\
alimiter=limit=0.98";

/// Clean / Natural: nggak ngubah karakter lagu, cuma potong sub kotor & cegah clipping
const BALANCED_FILTERS: &str = "\
highpass=f=30,\
alimiter=limit=0.98:attack=5:release=60";

/// Bass Boost: punch di 95Hz, bersihin mud 300Hz, dan rem alimiter biar nggak sember
const BASS_FILTERS: &str = "\
highpass=f=30,\
bass=g=3.5:f=95,\
equalizer=f=300:width_type=o:width=1.4:g=-1.5,\
alimiter=limit=0.98:attack=5:release=60";

/// Podcast / Vokal: jernihkan suara bicara & ratakan volume (tanpa pelebaran stereo)
const VOCAL_FILTERS: &str = "\
highpass=f=80,\
equalizer=f=280:width_type=o:width=1.4:g=-2.5,\
equalizer=f=3000:width_type=o:width=1.6:g=2.0,\
dynaudnorm=f=150:g=15:p=0.95,\
alimiter=limit=0.98:attack=5:release=60";

/// Bright / J-Rock: lebih renyah di high-mid & atas buat gitar/drum cepat
const BRIGHT_FILTERS: &str = "\
highpass=f=40,\
equalizer=f=300:width_type=o:width=1.5:g=-2.0,\
equalizer=f=3200:width_type=o:width=1.8:g=2.2,\
highshelf=f=9500:g=3.0,\
extrastereo=m=1.25,\
alimiter=limit=0.98:attack=5:release=60";

/// Rata Volume / Sosmed: dynaudnorm + alimiter tanpa ngubah EQ
const NORMALIZE_FILTERS: &str = "\
highpass=f=30,\
dynaudnorm=f=150:g=15:p=0.95,\
alimiter=limit=0.98:attack=5:release=60";

#[derive(Debug, Clone, Copy, PartialEq, Eq)]
pub enum AudioTuneProfile {
    None,
    Signature,
    Enhanced,
    Slowed,
    Balanced,
    Bass,
    Vocal,
    Bright,
    Normalize,
    Custom,
}

impl AudioTuneProfile {
    pub fn from_opt(raw: Option<&str>) -> Self {
        match raw.map(|s| s.trim().to_ascii_lowercase()).as_deref() {
            Some("signature") | Some("velox") | Some("velox_signature") => Self::Signature,
            Some("enhanced") | Some("pop") | Some("vocal_pop") => Self::Enhanced,
            Some("slowed") | Some("chill") | Some("slow") => Self::Slowed,
            Some("balanced") | Some("clean") | Some("natural") => Self::Balanced,
            Some("bass") | Some("bass_boost") => Self::Bass,
            Some("vocal") | Some("podcast") | Some("voice") => Self::Vocal,
            Some("bright") | Some("jrock") | Some("rock") => Self::Bright,
            Some("normalize") | Some("norm") | Some("sosmed") => Self::Normalize,
            Some("custom") | Some("kustom") => Self::Custom,
            _ => Self::None,
        }
    }

    /// Hint otomatis buat `-application` pada encoder libopus
    pub fn opus_application(self) -> &'static str {
        match self {
            Self::Vocal => "voip",
            _ => "audio",
        }
    }
}

fn sanitize_custom(raw: &str) -> Vec<String> {
    raw.replace(['\\', '\n', '\r', '\t'], "")
        .split(',')
        .map(str::trim)
        .filter(|s| !s.is_empty())
        .map(str::to_string)
        .collect()
}

/// Rakit filter preset audio.
/// Catatan: `aformat=sample_fmts=fltp` dan `aresample (soxr)` selalu ditaruh di depan
/// oleh `audio.rs` supaya sinyal aman dari clipping sebelum masuk EQ.
pub fn build_audio_filters(
    params_enabled: bool,
    profile: AudioTuneProfile,
    custom_params: Option<&str>,
) -> Vec<String> {
    if !params_enabled {
        return Vec::new();
    }

    let preset_str = match profile {
        AudioTuneProfile::Signature => Some(SIGNATURE_FILTERS),
        AudioTuneProfile::Enhanced => Some(ENHANCED_FILTERS),
        AudioTuneProfile::Slowed => Some(SLOWED_FILTERS),
        AudioTuneProfile::Balanced => Some(BALANCED_FILTERS),
        AudioTuneProfile::Bass => Some(BASS_FILTERS),
        AudioTuneProfile::Vocal => Some(VOCAL_FILTERS),
        AudioTuneProfile::Bright => Some(BRIGHT_FILTERS),
        AudioTuneProfile::Normalize => Some(NORMALIZE_FILTERS),
        AudioTuneProfile::Custom => {
            return custom_params.map(sanitize_custom).unwrap_or_default();
        }
        AudioTuneProfile::None => None,
    };

    preset_str
        .map(|s| s.split(',').map(str::to_string).collect())
        .unwrap_or_default()
}
