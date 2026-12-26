/// Racikan andalan harian Aeroshi (tajam & agak lebar buat edit umum)
const SIGNATURE_FILTERS: &str = "\
equalizer=f=300:width_type=o:width=1.5:g=-2.0,\
equalizer=f=2500:width_type=o:width=1.8:g=1.5,\
highshelf=f=9000:g=2.0,\
extrastereo=m=1.32,\
alimiter=limit=0.98:attack=5:release=60";

/// Enhanced / Vocal Pop (vokal/pop maju, tebal, & volume rata)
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

/// Flow / BDM (racikan The Nights: lega 3D, vokal-instrumen seimbang, volume tetap penuh)
const FLOW_FILTERS: &str = "\
equalizer=f=250:width_type=o:width=1.5:g=-1.5,\
lowshelf=f=100:g=2,\
highshelf=f=12000:g=1.5,\
extrastereo=m=1.15,\
alimiter=limit=0.98:attack=7:release=100";

/// Clear / Jernih Lega (minimalis & bersih: buang sub kotor, potong 300Hz, angkat 4kHz)
const CLEAR_FILTERS: &str = "\
highpass=f=40,\
equalizer=f=300:width_type=o:width=1:g=-3,\
equalizer=f=4000:width_type=o:width=1:g=2,\
alimiter=limit=0.98:attack=5:release=60";

/// DJ Bass-Split (low <150Hz dipisah & diposisikan ulang, top >150Hz dilebarkan)
const DJ_FILTERS: &str = "\
aformat=sample_fmts=fltp:channel_layouts=stereo,\
asplit=2[low][high];\
[low]lowpass=f=150,pan=stereo|c0=0.68*c0+0.32*c1|c1=0.32*c0+0.68*c1,lowshelf=f=68:g=4.0,equalizer=f=120:width_type=o:width=1.2:g=1.2[bass_front];\
[high]highpass=f=150,equalizer=f=300:width_type=o:width=1.5:g=-2.0,equalizer=f=2500:width_type=o:width=1.8:g=1.5,highshelf=f=9000:g=2.0,extrastereo=m=1.45[wide_top];\
[bass_front][wide_top]amix=inputs=2:weights=1.08 1:normalize=0,\
alimiter=limit=0.98:attack=5:release=60";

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
    Signature,
    Enhanced,
    Slowed,
    Flow,
    Clear,
    Dj,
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
            Some("slowed") | Some("slowed_reverb") | Some("chill") | Some("slow") => Self::Slowed,
            Some("flow") | Some("bdm") | Some("edm") | Some("the_nights") => Self::Flow,
            Some("clear") | Some("jernih") | Some("jernih_lega") | Some("clarity") => Self::Clear,
            Some("dj") | Some("bass_split") | Some("club") => Self::Dj,
            Some("balanced") | Some("clean") | Some("natural") => Self::Balanced,
            Some("bass") | Some("bass_boost") => Self::Bass,
            Some("vocal") | Some("podcast") | Some("voice") => Self::Vocal,
            Some("bright") | Some("jrock") | Some("rock") => Self::Bright,
            Some("normalize") | Some("norm") | Some("sosmed") => Self::Normalize,
            Some("custom") | Some("kustom") | Some("advanced") => Self::Custom,
            _ => Self::Signature,
        }
    }
}

/// Slowed 0.90x + stereo diffused reverb (~30% wet), otomatis ikut `effective_sr` codec.
fn build_slowed_filter(effective_sr: u32, use_soxr: bool) -> String {
    let slowed_sr = ((effective_sr as f64) * 0.90).round().max(1.0) as u32;
    let resampler = if use_soxr {
        format!("aresample={effective_sr}:resampler=soxr:precision=28")
    } else {
        format!("aresample={effective_sr}")
    };
    format!(
        "asetrate={slowed_sr},\
{resampler},\
equalizer=f=250:width_type=o:width=1.5:g=-1.5,\
lowshelf=f=100:g=2,\
highshelf=f=12000:g=1.5,\
aformat=sample_fmts=fltp:channel_layouts=stereo,\
asplit=2[dry][wet];\
[wet]highpass=f=350,lowpass=f=12000,equalizer=f=1600:width_type=o:width=2.0:g=-5.5,acompressor=threshold=0.12:ratio=4:attack=2:release=80,channelsplit=channel_layout=stereo[wL][wR];\
[wL]aecho=0.81:0.83:11|19|29|37|47:0.50|0.44|0.38|0.32|0.26,aecho=0.85:0.88:71|149|241|353|487|643:0.66|0.58|0.50|0.42|0.33|0.25[rL];\
[wR]aecho=0.81:0.83:13|23|31|41|53:0.50|0.44|0.38|0.32|0.26,aecho=0.85:0.88:79|157|251|367|499|653:0.66|0.58|0.50|0.42|0.33|0.25[rR];\
[rL][rR]amerge=inputs=2,aformat=sample_fmts=fltp:channel_layouts=stereo[reverb];\
[dry][reverb]amix=inputs=2:weights=1 0.30:normalize=0,\
alimiter=limit=0.98:attack=7:release=100"
    )
}

/// Rakit filtergraph preset audio (codec-agnostic).
/// `aformat=sample_fmts=fltp` dan `aresample` selalu ditaruh di depan oleh `audio.rs`
/// sehingga semua preset diproses dalam 32-bit float sebelum masuk encoder target.
/// Mode `Custom` / `Advanced` merakit parameter murni GUI (JSON `AudioAdvancedParams`).
pub fn build_audio_filters(
    params_enabled: bool,
    profile: AudioTuneProfile,
    effective_sr: u32,
    use_soxr: bool,
    custom_params: Option<&str>,
) -> Option<String> {
    if !params_enabled {
        return None;
    }

    match profile {
        AudioTuneProfile::Signature => Some(SIGNATURE_FILTERS.to_string()),
        AudioTuneProfile::Enhanced => Some(ENHANCED_FILTERS.to_string()),
        AudioTuneProfile::Slowed => Some(build_slowed_filter(effective_sr, use_soxr)),
        AudioTuneProfile::Flow => Some(FLOW_FILTERS.to_string()),
        AudioTuneProfile::Clear => Some(CLEAR_FILTERS.to_string()),
        AudioTuneProfile::Dj => Some(DJ_FILTERS.to_string()),
        AudioTuneProfile::Balanced => Some(BALANCED_FILTERS.to_string()),
        AudioTuneProfile::Bass => Some(BASS_FILTERS.to_string()),
        AudioTuneProfile::Vocal => Some(VOCAL_FILTERS.to_string()),
        AudioTuneProfile::Bright => Some(BRIGHT_FILTERS.to_string()),
        AudioTuneProfile::Normalize => Some(NORMALIZE_FILTERS.to_string()),
        AudioTuneProfile::Custom => {
            super::audio_advanced::parse_and_build(custom_params, effective_sr, use_soxr)
        }
    }
}
