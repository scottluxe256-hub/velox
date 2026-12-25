use log::warn;
use serde::{Deserialize, Serialize};

use super::audio_params::AudioTuneProfile;

/// Karakter brickwall limiter pengaman (`alimiter`) di ujung rantai 32-bit float.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, Default)]
#[serde(rename_all = "snake_case")]
pub enum LimiterProfile {
    /// Cepat: attack 5 ms, release 60 ms (Signature, DJ, Bass, Clear, Vocal, Bright, Normalize)
    #[default]
    Fast,
    /// Halus: attack 7 ms, release 100 ms (Flow / BDM, Slowed + Reverb)
    Smooth,
}

/// Karakter reverb / gema untuk slider & bottom sheet Reverb.
#[derive(Debug, Clone, Copy, PartialEq, Eq, Serialize, Deserialize, Default)]
#[serde(rename_all = "snake_case")]
pub enum ReverbPreset {
    #[default]
    Off,
    /// Pantulan ruang pendek & tipis tanpa bikin volume ngedrop
    Subtle,
    /// Ruang stereo sedang untuk musik & vokal santai
    Medium,
    /// Diffused stereo reverb lebar (racikan Slowed + Reverb)
    Deep,
}

/// Parameter murni GUI untuk `audio_advanced` (tanpa input string `-af` manual).
/// Semua filter dirakit di atas jalur 32-bit float (`fltp`) dari `audio.rs`,
/// sehingga bebas dipakai di semua codec (lossy maupun lossless).
#[derive(Debug, Clone, PartialEq, Serialize, Deserialize)]
#[serde(default)]
pub struct AudioAdvancedParams {
    // 1. Filter & Pembersih Dasar
    pub highpass_enabled: bool,
    pub highpass_freq_hz: u32,     // 20..=150 Hz
    pub lowpass_enabled: bool,
    pub lowpass_freq_hz: u32,      // 8000..=20000 Hz

    // 2. EQ & Tone (32-bit float)
    pub bass_freq_hz: u32,         // 60..=150 Hz (lowshelf)
    pub bass_gain_db: f32,         // -6.0..=8.0 dB
    pub mud_freq_hz: u32,          // 200..=400 Hz (equalizer)
    pub mud_gain_db: f32,          // -6.0..=3.0 dB
    pub presence_freq_hz: u32,     // 1500..=4500 Hz (equalizer)
    pub presence_gain_db: f32,     // -4.0..=5.0 dB
    pub high_freq_hz: u32,         // 8000..=14000 Hz (highshelf)
    pub high_gain_db: f32,         // -4.0..=6.0 dB

    // 3. Ruang, Tempo & Stereo
    pub stereo_enabled: bool,
    pub stereo_width: f32,         // 1.00..=1.60 (extrastereo m)
    pub speed_enabled: bool,
    pub speed_ratio: f32,          // 0.75..=1.25 (asetrate, ikut effective_sr)
    pub reverb_enabled: bool,
    pub reverb_preset: ReverbPreset,
    pub reverb_mix: f32,           // 0.00..=0.50 (wet mix)
    pub dj_bass_split: bool,       // split <150Hz & >150Hz ala DJ

    // 4. Dinamika & Pengaman
    pub normalize_enabled: bool,   // dynaudnorm
    pub limiter_enabled: bool,     // alimiter (default ON)
    pub limiter_profile: LimiterProfile,
}

impl Default for AudioAdvancedParams {
    fn default() -> Self {
        Self {
            highpass_enabled: false,
            highpass_freq_hz: 30,
            lowpass_enabled: false,
            lowpass_freq_hz: 16_000,

            bass_freq_hz: 100,
            bass_gain_db: 0.0,
            mud_freq_hz: 280,
            mud_gain_db: 0.0,
            presence_freq_hz: 2_500,
            presence_gain_db: 0.0,
            high_freq_hz: 10_000,
            high_gain_db: 0.0,

            stereo_enabled: false,
            stereo_width: 1.15,
            speed_enabled: false,
            speed_ratio: 0.90,
            reverb_enabled: false,
            reverb_preset: ReverbPreset::Off,
            reverb_mix: 0.30,
            dj_bass_split: false,

            normalize_enabled: false,
            limiter_enabled: true,
            limiter_profile: LimiterProfile::Fast,
        }
    }
}

fn clamp_f32(val: f32, min: f32, max: f32, fallback: f32) -> f32 {
    if val.is_finite() {
        val.clamp(min, max)
    } else {
        fallback
    }
}

impl AudioAdvancedParams {
    /// Kunci semua nilai slider ke rentang aman & buang NaN/Infinity.
    pub fn sanitized(&self) -> Self {
        Self {
            highpass_enabled: self.highpass_enabled,
            highpass_freq_hz: self.highpass_freq_hz.clamp(20, 150),
            lowpass_enabled: self.lowpass_enabled,
            lowpass_freq_hz: self.lowpass_freq_hz.clamp(8_000, 20_000),

            bass_freq_hz: self.bass_freq_hz.clamp(60, 150),
            bass_gain_db: clamp_f32(self.bass_gain_db, -6.0, 8.0, 0.0),
            mud_freq_hz: self.mud_freq_hz.clamp(200, 400),
            mud_gain_db: clamp_f32(self.mud_gain_db, -6.0, 3.0, 0.0),
            presence_freq_hz: self.presence_freq_hz.clamp(1_500, 4_500),
            presence_gain_db: clamp_f32(self.presence_gain_db, -4.0, 5.0, 0.0),
            high_freq_hz: self.high_freq_hz.clamp(8_000, 14_000),
            high_gain_db: clamp_f32(self.high_gain_db, -4.0, 6.0, 0.0),

            stereo_enabled: self.stereo_enabled,
            stereo_width: clamp_f32(self.stereo_width, 1.00, 1.60, 1.15),
            speed_enabled: self.speed_enabled,
            speed_ratio: clamp_f32(self.speed_ratio, 0.75, 1.25, 1.0),
            reverb_enabled: self.reverb_enabled,
            reverb_preset: self.reverb_preset,
            reverb_mix: clamp_f32(self.reverb_mix, 0.0, 0.50, 0.30),
            dj_bass_split: self.dj_bass_split,

            normalize_enabled: self.normalize_enabled,
            limiter_enabled: self.limiter_enabled,
            limiter_profile: self.limiter_profile,
        }
    }

    /// Mapping nilai awal tiap preset jadi ke parameter GUI (slider/toggle/bottom sheet).
    #[allow(dead_code)]
    pub fn from_profile(profile: AudioTuneProfile) -> Self {
        match profile {
            AudioTuneProfile::Signature => Self {
                mud_freq_hz: 300,
                mud_gain_db: -2.0,
                presence_freq_hz: 2_500,
                presence_gain_db: 1.5,
                high_freq_hz: 9_000,
                high_gain_db: 2.0,
                stereo_enabled: true,
                stereo_width: 1.32,
                limiter_enabled: true,
                limiter_profile: LimiterProfile::Fast,
                ..Self::default()
            },
            AudioTuneProfile::Enhanced => Self {
                highpass_enabled: true,
                highpass_freq_hz: 40,
                bass_freq_hz: 120,
                bass_gain_db: 1.5,
                mud_freq_hz: 300,
                mud_gain_db: -0.8,
                presence_freq_hz: 1_800,
                presence_gain_db: 2.1,
                reverb_enabled: true,
                reverb_preset: ReverbPreset::Subtle,
                reverb_mix: 0.12,
                normalize_enabled: true,
                limiter_enabled: true,
                limiter_profile: LimiterProfile::Fast,
                ..Self::default()
            },
            AudioTuneProfile::Slowed => Self {
                bass_freq_hz: 100,
                bass_gain_db: 2.0,
                mud_freq_hz: 250,
                mud_gain_db: -1.5,
                high_freq_hz: 12_000,
                high_gain_db: 1.5,
                speed_enabled: true,
                speed_ratio: 0.90,
                reverb_enabled: true,
                reverb_preset: ReverbPreset::Deep,
                reverb_mix: 0.30,
                limiter_enabled: true,
                limiter_profile: LimiterProfile::Smooth,
                ..Self::default()
            },
            AudioTuneProfile::Flow => Self {
                bass_freq_hz: 100,
                bass_gain_db: 2.0,
                mud_freq_hz: 250,
                mud_gain_db: -1.5,
                high_freq_hz: 12_000,
                high_gain_db: 1.5,
                stereo_enabled: true,
                stereo_width: 1.15,
                limiter_enabled: true,
                limiter_profile: LimiterProfile::Smooth,
                ..Self::default()
            },
            AudioTuneProfile::Clear => Self {
                highpass_enabled: true,
                highpass_freq_hz: 40,
                mud_freq_hz: 300,
                mud_gain_db: -3.0,
                presence_freq_hz: 4_000,
                presence_gain_db: 2.0,
                limiter_enabled: true,
                limiter_profile: LimiterProfile::Fast,
                ..Self::default()
            },
            AudioTuneProfile::Dj => Self {
                bass_freq_hz: 68,
                bass_gain_db: 4.0,
                mud_freq_hz: 300,
                mud_gain_db: -2.0,
                presence_freq_hz: 2_500,
                presence_gain_db: 1.5,
                high_freq_hz: 9_000,
                high_gain_db: 2.0,
                stereo_enabled: true,
                stereo_width: 1.45,
                dj_bass_split: true,
                limiter_enabled: true,
                limiter_profile: LimiterProfile::Fast,
                ..Self::default()
            },
            AudioTuneProfile::Balanced => Self {
                highpass_enabled: true,
                highpass_freq_hz: 30,
                limiter_enabled: true,
                limiter_profile: LimiterProfile::Fast,
                ..Self::default()
            },
            AudioTuneProfile::Bass => Self {
                highpass_enabled: true,
                highpass_freq_hz: 30,
                bass_freq_hz: 95,
                bass_gain_db: 3.5,
                mud_freq_hz: 300,
                mud_gain_db: -1.5,
                limiter_enabled: true,
                limiter_profile: LimiterProfile::Fast,
                ..Self::default()
            },
            AudioTuneProfile::Vocal => Self {
                highpass_enabled: true,
                highpass_freq_hz: 80,
                mud_freq_hz: 280,
                mud_gain_db: -2.5,
                presence_freq_hz: 3_000,
                presence_gain_db: 2.0,
                normalize_enabled: true,
                limiter_enabled: true,
                limiter_profile: LimiterProfile::Fast,
                ..Self::default()
            },
            AudioTuneProfile::Bright => Self {
                highpass_enabled: true,
                highpass_freq_hz: 40,
                mud_freq_hz: 300,
                mud_gain_db: -2.0,
                presence_freq_hz: 3_200,
                presence_gain_db: 2.2,
                high_freq_hz: 9_500,
                high_gain_db: 3.0,
                stereo_enabled: true,
                stereo_width: 1.25,
                limiter_enabled: true,
                limiter_profile: LimiterProfile::Fast,
                ..Self::default()
            },
            AudioTuneProfile::Normalize => Self {
                highpass_enabled: true,
                highpass_freq_hz: 30,
                normalize_enabled: true,
                limiter_enabled: true,
                limiter_profile: LimiterProfile::Fast,
                ..Self::default()
            },
            AudioTuneProfile::Custom => Self::default(),
        }
    }
}

fn push_eq_filters(target: &mut Vec<String>, p: &AudioAdvancedParams, nyquist: f32, include_bass: bool) {
    if include_bass && p.bass_gain_db.abs() >= 0.05 && (p.bass_freq_hz as f32) < nyquist {
        target.push(format!("lowshelf=f={}:g={:.1}", p.bass_freq_hz, p.bass_gain_db));
    }
    if p.mud_gain_db.abs() >= 0.05 && (p.mud_freq_hz as f32) < nyquist {
        target.push(format!(
            "equalizer=f={}:width_type=o:width=1.5:g={:.1}",
            p.mud_freq_hz, p.mud_gain_db
        ));
    }
    if p.presence_gain_db.abs() >= 0.05 && (p.presence_freq_hz as f32) < nyquist {
        target.push(format!(
            "equalizer=f={}:width_type=o:width=1.6:g={:.1}",
            p.presence_freq_hz, p.presence_gain_db
        ));
    }
    if p.high_gain_db.abs() >= 0.05 && (p.high_freq_hz as f32) < nyquist {
        target.push(format!("highshelf=f={}:g={:.1}", p.high_freq_hz, p.high_gain_db));
    }
}

fn build_dj_branch(p: &AudioAdvancedParams, nyquist: f32) -> String {
    let mut low_chain = vec![
        "lowpass=f=150".to_string(),
        "pan=stereo|c0=0.68*c0+0.32*c1|c1=0.32*c0+0.68*c1".to_string(),
    ];
    if p.bass_gain_db.abs() >= 0.05 && (p.bass_freq_hz as f32) < nyquist {
        low_chain.push(format!("lowshelf=f={}:g={:.1}", p.bass_freq_hz, p.bass_gain_db));
    }
    low_chain.push("equalizer=f=120:width_type=o:width=1.2:g=1.2".to_string());

    let mut high_chain = vec!["highpass=f=150".to_string()];
    push_eq_filters(&mut high_chain, p, nyquist, false);
    if p.stereo_enabled && p.stereo_width > 1.005 {
        high_chain.push(format!("extrastereo=m={:.2}", p.stereo_width));
    }

    format!(
        "aformat=sample_fmts=fltp:channel_layouts=stereo,\
asplit=2[dj_l][dj_h];\
[dj_l]{}[dj_bf];\
[dj_h]{}[dj_wt];\
[dj_bf][dj_wt]amix=inputs=2:weights=1.08 1:normalize=0",
        low_chain.join(","),
        high_chain.join(","),
    )
}

fn build_reverb_branch(preset: ReverbPreset, mix: f32, nyquist: f32) -> Option<String> {
    if preset == ReverbPreset::Off || mix < 0.01 {
        return None;
    }

    let nyq_u32 = (nyquist.round() as u32).max(1_000);
    let chain = match preset {
        ReverbPreset::Off => return None,
        ReverbPreset::Subtle => {
            let hp = 250.min(nyq_u32);
            let lp = 9_000.min(nyq_u32);
            format!(
                "aformat=sample_fmts=fltp:channel_layouts=stereo,\
asplit=2[rv_d][rv_w];\
[rv_w]highpass=f={hp},lowpass=f={lp},aecho=0.8:0.75:19|31:0.28|0.18[rv_o];\
[rv_d][rv_o]amix=inputs=2:weights=1 {mix:.2}:normalize=0"
            )
        }
        ReverbPreset::Medium => {
            let hp = 300.min(nyq_u32);
            let lp = 10_000.min(nyq_u32);
            let eq_f = 1_600.min(nyq_u32);
            format!(
                "aformat=sample_fmts=fltp:channel_layouts=stereo,\
asplit=2[rv_d][rv_w];\
[rv_w]highpass=f={hp},lowpass=f={lp},equalizer=f={eq_f}:width_type=o:width=1.8:g=-3.5,channelsplit=channel_layout=stereo[rv_wl][rv_wr];\
[rv_wl]aecho=0.82:0.84:17|31|47:0.42|0.34|0.24,aecho=0.84:0.86:83|167|271:0.52|0.40|0.28[rv_l];\
[rv_wr]aecho=0.82:0.84:19|37|53:0.42|0.34|0.24,aecho=0.84:0.86:89|179|283:0.52|0.40|0.28[rv_r];\
[rv_l][rv_r]amerge=inputs=2,aformat=sample_fmts=fltp:channel_layouts=stereo[rv_o];\
[rv_d][rv_o]amix=inputs=2:weights=1 {mix:.2}:normalize=0"
            )
        }
        ReverbPreset::Deep => {
            let hp = 350.min(nyq_u32);
            let lp = 12_000.min(nyq_u32);
            let eq_f = 1_600.min(nyq_u32);
            format!(
                "aformat=sample_fmts=fltp:channel_layouts=stereo,\
asplit=2[rv_d][rv_w];\
[rv_w]highpass=f={hp},lowpass=f={lp},equalizer=f={eq_f}:width_type=o:width=2.0:g=-5.5,acompressor=threshold=0.12:ratio=4:attack=2:release=80,channelsplit=channel_layout=stereo[rv_wl][rv_wr];\
[rv_wl]aecho=0.81:0.83:11|19|29|37|47:0.50|0.44|0.38|0.32|0.26,aecho=0.85:0.88:71|149|241|353|487|643:0.66|0.58|0.50|0.42|0.33|0.25[rv_l];\
[rv_wr]aecho=0.81:0.83:13|23|31|41|53:0.50|0.44|0.38|0.32|0.26,aecho=0.85:0.88:79|157|251|367|499|653:0.66|0.58|0.50|0.42|0.33|0.25[rv_r];\
[rv_l][rv_r]amerge=inputs=2,aformat=sample_fmts=fltp:channel_layouts=stereo[rv_o];\
[rv_d][rv_o]amix=inputs=2:weights=1 {mix:.2}:normalize=0"
            )
        }
    };
    Some(chain)
}

/// Rakit filtergraph FFmpeg `-af` dari parameter GUI `AudioAdvancedParams`.
/// Mengasumsikan `aformat=sample_fmts=fltp` dan `aresample` sudah dipasang di depan oleh `audio.rs`.
pub fn build_advanced_filters(
    params: &AudioAdvancedParams,
    effective_sr: u32,
    use_soxr: bool,
) -> Option<String> {
    let p = params.sanitized();
    let safe_sr = if effective_sr > 0 { effective_sr } else { 48_000 };
    let nyquist = (safe_sr as f32) * 0.45;
    let mut stages: Vec<String> = Vec::new();

    // 1. Speed / Slowed (asetrate ikut effective_sr codec)
    if p.speed_enabled && (p.speed_ratio - 1.0).abs() >= 0.005 {
        let scaled_sr = ((safe_sr as f64) * (p.speed_ratio as f64)).round().max(1_000.0) as u32;
        stages.push(format!("asetrate={scaled_sr}"));
        if use_soxr {
            stages.push(format!("aresample={safe_sr}:resampler=soxr:precision=28"));
        } else {
            stages.push(format!("aresample={safe_sr}"));
        }
    }

    // 2. Pembersih dasar (Highpass / Lowpass)
    if p.highpass_enabled {
        let hp = p.highpass_freq_hz.min((nyquist.round() as u32).max(20));
        stages.push(format!("highpass=f={hp}"));
    }
    if p.lowpass_enabled && (p.lowpass_freq_hz as f32) < nyquist {
        stages.push(format!("lowpass=f={}", p.lowpass_freq_hz));
    }

    // 3. EQ & Stereo (atau digabung ke dalam jalur crossover DJ Bass-Split)
    if p.dj_bass_split {
        stages.push(build_dj_branch(&p, nyquist));
    } else {
        push_eq_filters(&mut stages, &p, nyquist, true);
        if p.stereo_enabled && p.stereo_width > 1.005 {
            stages.push("aformat=sample_fmts=fltp:channel_layouts=stereo".to_string());
            stages.push(format!("extrastereo=m={:.2}", p.stereo_width));
        }
    }

    // 4. Reverb / Echo (label pad `rv_*` terpisah agar aman jika aktif bareng DJ Bass-Split)
    if p.reverb_enabled {
        if let Some(rv) = build_reverb_branch(p.reverb_preset, p.reverb_mix, nyquist) {
            stages.push(rv);
        }
    }

    // 5. Dinamika & Pengaman
    if p.normalize_enabled {
        stages.push("dynaudnorm=f=150:g=15:p=0.95".to_string());
    }
    if p.limiter_enabled {
        let limiter = match p.limiter_profile {
            LimiterProfile::Fast => "alimiter=limit=0.98:attack=5:release=60",
            LimiterProfile::Smooth => "alimiter=limit=0.98:attack=7:release=100",
        };
        stages.push(limiter.to_string());
    }

    if stages.is_empty() {
        None
    } else {
        Some(stages.join(","))
    }
}

/// Parse JSON `AudioAdvancedParams` dari Kotlin lalu rakit filter `-af`.
/// Tidak menerima string filter FFmpeg mentah (100% pure GUI).
pub fn parse_and_build(raw_json: Option<&str>, effective_sr: u32, use_soxr: bool) -> Option<String> {
    let trimmed = raw_json?.trim();
    if trimmed.is_empty() {
        return None;
    }
    if !trimmed.starts_with('{') {
        warn!("audio_custom_params ditolak: wajib JSON AudioAdvancedParams (mode GUI).");
        return None;
    }
    match serde_json::from_str::<AudioAdvancedParams>(trimmed) {
        Ok(params) => build_advanced_filters(&params, effective_sr, use_soxr),
        Err(err) => {
            warn!("Gagal parse JSON AudioAdvancedParams: {err}");
            None
        }
    }
}
