mod command;
mod presets;
mod runner;

use std::path::Path;

use jni::objects::{JObject, JString, JValue};
use jni::sys::{jboolean, jstring, JNI_FALSE, JNI_TRUE};
use jni::JNIEnv;
use serde::{Deserialize, Serialize};
use presets::video_advanced::VideoAdvancedConfig;
use presets::photo_advanced::PhotoAdvancedConfig;

/// Error terstruktur berisi kode (diterjemahkan Kotlin lewat strings.xml)
/// plus detail teknis opsional buat log / debugging.
#[derive(Debug, Clone)]
pub struct BridgeError {
    pub code: String,
    pub detail: Option<String>,
}

impl BridgeError {
    pub fn new(code: &str, detail: impl Into<Option<String>>) -> Self {
        Self {
            code: code.to_string(),
            detail: detail.into(),
        }
    }
}

/// Amplop balikan standar dari Rust ke Kotlin.
#[derive(Debug, Serialize)]
pub struct BridgeResponse<T: Serialize> {
    pub ok: bool,
    pub code: String,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub data: Option<T>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub detail: Option<String>,
}

/// Request penuh satu pekerjaan kompresi (dipisah dari `preset` supaya
/// objek `preset` bisa langsung disimpan apa adanya ke user_presets.json).
#[derive(Debug, Clone, Deserialize, Serialize)]
pub struct JobRequest {
    pub input_path: String,
    pub output_path: String,
    pub temp_dir: String,
    #[serde(default)]
    pub audio_source_path: Option<String>,
    #[serde(default)]
    pub duration_ms: Option<u64>,
    /// FPS asli dari `probeVideo` / MediaMetadataRetriever (dipakai buat setpts & timescale)
    #[serde(default)]
    pub source_fps: Option<f64>,
    /// Penanda input punya channel alpha (kalau None di mode image, Rust auto-probe)
    #[serde(default)]
    pub input_has_alpha: Option<bool>,
    /// HW decoder pilihan pre-flight Kotlin ("h264_mediacodec", dll.). None = CPU decoder
    #[serde(default)]
    pub hw_decoder_codec: Option<String>,
    pub preset: PresetConfig,
}

/// Struktur preset yang sama persis antara preset bawaan, custom user JSON, dan Rust.
#[derive(Debug, Clone, Deserialize, Serialize)]
#[serde(default)]
pub struct PresetConfig {
    pub name: String,
    /// "video" | "audio" | "image"
    pub job_mode: String,
    /// "copy" | "h264" | "h265" | "av1" | "vp9"
    pub video_codec: String,
    pub crf: Option<u8>,
    /// "crf" | "vbr" | "cbr" (default "crf")
    pub rate_control: String,
    /// Target bitrate video dalam kbps (wajib untuk mode VBR/CBR encoder software)
    pub video_bitrate_kbps: Option<u32>,
    pub encoder_preset: Option<String>,
    /// Format pixel: "yuv420p" (default) atau "yuv420p10le"
    pub pix_fmt: Option<String>,
    /// Override max GOP (keyframe interval). None / 0 = otomatis detik preset × FPS
    pub gop_size: Option<u32>,
    /// Override minimal jarak keyframe (H.264/H.265/VP9). None / 0 = otomatis detik preset × FPS
    pub keyint_min: Option<u32>,
    /// Sisi pendek target (144, 240, 360, 540, 720, 1080, 1440, 2160). None = Asli
    pub short_side: Option<u32>,
    pub width: Option<u32>,
    pub height: Option<u32>,
    /// Target FPS (misal 24, 30, 60, 120). None / 0 = ikut FPS asli
    pub target_fps: Option<u32>,
    pub use_minterpolate: bool,
    /// Rapihin micro-jitter VFR pakai setpts=N/(FPS*TB) + -fps_mode cfr
    pub fix_cfr_setpts: bool,
    pub color_bt709: bool,
    /// "keep" | "tv" | "pc"
    pub color_range: String,
    /// Toggle parameter lanjutan encoder (x265-params, dll.)
    pub params_enabled: bool,
    /// "signature" | "balanced" | "fast" | "screen" | "archive" | "anime" | "cinematic" | "game" | "custom"
    pub tune_profile: Option<String>,
    pub custom_params: Option<String>,
    /// Override parameter lanjutan video dinamis (None = ikut default / preset)
    pub video_advanced: Option<VideoAdvancedConfig>,
    /// "copy" | "encode" | "replace" | "mute"
    pub audio_mode: String,
    /// "copy" | "aac" | "libfdk_aac" | "libfdk_xhe_aac" | "libopus"
    pub audio_codec: String,
    pub audio_bitrate_kbps: Option<u32>,
    pub sample_rate: Option<u32>,
    pub use_soxr: bool,
    pub enable_eq: bool,
    pub audio_vbr_mode: Option<String>,
    pub audio_tune_profile: Option<String>,
    pub audio_custom_params: Option<String>,
    /// Default false biar `apad` nggak nambah durasi hening sembarangan
    pub pad_audio_to_video: bool,
    pub two_pass: bool,
    /// "avif" | "webp" | "jpg" | "png"
    pub image_codec: String,
    /// Skala kualitas universal UI 0..=100 (None = default codec / preset)
    pub image_quality: Option<u8>,
    /// Override effort mentah: AVIF cpu-used (0..=8), WebP/PNG compression_level
    pub image_effort: Option<u8>,
    /// "lanczos" | "bicubic" | "bilinear" | "neighbor" | "area" | "spline"
    pub image_scale_algo: Option<String>,
    /// Bit depth khusus AVIF: Some(8) | Some(10)
    pub image_bit_depth: Option<u8>,
    /// "420" | "422" | "444"
    pub image_chroma: Option<String>,
    pub image_lossless: bool,
    pub image_keep_alpha: bool,
    /// Warna latar saat alpha dibuang / konversi ke JPG (misal "#FFFFFF")
    pub image_bg_color: Option<String>,
    pub image_params_enabled: bool,
    /// "signature" | "balanced" | "fast" | "archive" | "lossless" | "screen" | "anime" | "photo" | "custom"
    pub image_tune_profile: Option<String>,
    pub image_custom_params: Option<String>,
    /// Override parameter lanjutan foto dinamis (None = ikut default / preset)
    pub photo_advanced: Option<PhotoAdvancedConfig>,
    pub strip_metadata: bool,
    pub title: Option<String>,
    pub output_ext: Option<String>,
    pub source_preset: Option<String>,
}

impl Default for PresetConfig {
    fn default() -> Self {
        Self {
            name: "Default H.265".to_string(),
            job_mode: "video".to_string(),
            video_codec: "h265".to_string(),
            crf: Some(26),
            rate_control: "crf".to_string(),
            video_bitrate_kbps: None,
            encoder_preset: Some("slow".to_string()),
            pix_fmt: Some("yuv420p".to_string()),
            gop_size: None,
            keyint_min: None,
            short_side: None,
            width: None,
            height: None,
            target_fps: None,
            use_minterpolate: false,
            fix_cfr_setpts: false,
            color_bt709: true,
            color_range: "tv".to_string(),
            params_enabled: false,
            tune_profile: Some("signature".to_string()),
            custom_params: None,
            video_advanced: None,
            audio_mode: "encode".to_string(),
            audio_codec: "libfdk_aac".to_string(),
            audio_bitrate_kbps: Some(128),
            sample_rate: Some(48000),
            use_soxr: true,
            enable_eq: false,
            audio_vbr_mode: None,
            audio_tune_profile: Some("signature".to_string()),
            audio_custom_params: None,
            pad_audio_to_video: false,
            two_pass: false,
            image_codec: "webp".to_string(),
            image_quality: None,
            image_effort: None,
            image_scale_algo: Some("lanczos".to_string()),
            image_bit_depth: None,
            image_chroma: None,
            image_lossless: false,
            image_keep_alpha: true,
            image_bg_color: Some("#FFFFFF".to_string()),
            image_params_enabled: false,
            image_tune_profile: Some("signature".to_string()),
            image_custom_params: None,
            photo_advanced: None,
            strip_metadata: true,
            title: None,
            output_ext: None,
            source_preset: None,
        }
    }
}

/// Info media hasil `probeVideo` buat ditampilin di UI dan hitung persen progress.
#[derive(Debug, Clone, Serialize)]
pub struct MediaProbe {
    pub duration_ms: u64,
    pub width: u32,
    pub height: u32,
    pub fps: f64,
    pub video_codec: String,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub audio_codec: Option<String>,
    #[serde(skip_serializing_if = "Option::is_none")]
    pub color_range: Option<String>,
    pub size_bytes: u64,
    pub has_alpha: bool,
}

/// Payload progress real-time yang dikirim ke `ProgressListener.onProgress`.
#[derive(Debug, Clone, Serialize)]
pub struct ProgressEvent {
    /// "pass1" | "pass2" | "encoding" | "finalizing"
    pub stage: String,
    pub frame: u64,
    pub fps: f64,
    pub time_ms: u64,
    pub percent: f64,
    pub speed: String,
    pub size_bytes: u64,
}

fn read_jstring(env: &mut JNIEnv, input: &JString) -> Result<String, BridgeError> {
    if input.is_null() {
        return Err(BridgeError::new("ERR_INVALID_CONFIG", None));
    }
    env.get_string(input)
        .map(String::from)
        .map_err(|e| BridgeError::new("ERR_JNI_STRING", Some(e.to_string())))
}

fn to_jstring(env: &JNIEnv, value: String) -> jstring {
    env.new_string(value)
        .map(|s| s.into_raw())
        .unwrap_or(std::ptr::null_mut())
}

fn response_ok<T: Serialize>(code: &str, data: Option<T>) -> String {
    let resp = BridgeResponse {
        ok: true,
        code: code.to_string(),
        data,
        detail: None,
    };
    serde_json::to_string(&resp)
        .unwrap_or_else(|_| format!(r#"{{"ok":true,"code":"{code}"}}"#))
}

fn response_err(err: &BridgeError) -> String {
    let resp = BridgeResponse::<()> {
        ok: false,
        code: err.code.clone(),
        data: None,
        detail: err.detail.clone(),
    };
    serde_json::to_string(&resp)
        .unwrap_or_else(|_| format!(r#"{{"ok":false,"code":"{}"}}"#, err.code))
}

#[no_mangle]
pub extern "system" fn Java_com_scott_aeroshi_RustBridge_initLogger(
    _env: JNIEnv,
    _this: JObject,
) {
    android_logger::init_once(
        android_logger::Config::default()
            .with_max_level(log::LevelFilter::Debug)
            .with_tag("AeroshiCore"),
    );
    log::info!("Aeroshi native core initialized");
}

#[no_mangle]
pub extern "system" fn Java_com_scott_aeroshi_RustBridge_probeVideo(
    mut env: JNIEnv,
    _this: JObject,
    ffmpeg_path_j: JString,
    input_path_j: JString,
) -> jstring {
    let result = (|| -> Result<MediaProbe, BridgeError> {
        let ffmpeg_path = read_jstring(&mut env, &ffmpeg_path_j)?;
        let input_path = read_jstring(&mut env, &input_path_j)?;

        if !Path::new(&ffmpeg_path).is_file() {
            return Err(BridgeError::new("ERR_FFMPEG_MISSING", Some(ffmpeg_path)));
        }
        if !Path::new(&input_path).is_file() {
            return Err(BridgeError::new("ERR_INPUT_MISSING", Some(input_path)));
        }

        runner::probe_video(&ffmpeg_path, &input_path)
    })();

    let json = match result {
        Ok(probe) => response_ok("OK", Some(probe)),
        Err(err) => {
            log::error!("probeVideo failed: {} ({:?})", err.code, err.detail);
            response_err(&err)
        }
    };

    to_jstring(&env, json)
}

#[no_mangle]
pub extern "system" fn Java_com_scott_aeroshi_RustBridge_startCompression(
    mut env: JNIEnv,
    _this: JObject,
    config_json_j: JString,
    ffmpeg_path_j: JString,
    callback: JObject,
) -> jstring {
    let parsed = (|| -> Result<(JobRequest, String), BridgeError> {
        let config_raw = read_jstring(&mut env, &config_json_j)?;
        let ffmpeg_path = read_jstring(&mut env, &ffmpeg_path_j)?;

        if !Path::new(&ffmpeg_path).is_file() {
            return Err(BridgeError::new("ERR_FFMPEG_MISSING", Some(ffmpeg_path)));
        }

        let request: JobRequest = serde_json::from_str(&config_raw)
            .map_err(|e| BridgeError::new("ERR_INVALID_CONFIG", Some(e.to_string())))?;

        if !Path::new(&request.input_path).is_file() {
            return Err(BridgeError::new(
                "ERR_INPUT_MISSING",
                Some(request.input_path.clone()),
            ));
        }

        Ok((request, ffmpeg_path))
    })();

    let (mut request, ffmpeg_path) = match parsed {
        Ok(val) => val,
        Err(err) => {
            log::error!("startCompression rejected: {} ({:?})", err.code, err.detail);
            return to_jstring(&env, response_err(&err));
        }
    };

    if matches!(
        request.preset.job_mode.trim().to_ascii_lowercase().as_str(),
        "image" | "photo" | "foto"
    ) && request.input_has_alpha.is_none()
    {
        if let Ok(probe) = runner::probe_video(&ffmpeg_path, &request.input_path) {
            request.input_has_alpha = Some(probe.has_alpha);
        }
    }

    let passes = match command::build_passes(&request) {
        Ok(p) => p,
        Err(err) => {
            log::error!("command::build_passes failed: {} ({:?})", err.code, err.detail);
            return to_jstring(&env, response_err(&err));
        }
    };

    let has_callback = !callback.is_null();
    let mut emit_progress = |event: &ProgressEvent| {
        if !has_callback {
            return;
        }
        if let Ok(payload) = serde_json::to_string(event) {
            if let Ok(j_payload) = env.new_string(payload) {
                let obj = JObject::from(j_payload);
                let _ = env.call_method(
                    &callback,
                    "onProgress",
                    "(Ljava/lang/String;)V",
                    &[JValue::Object(&obj)],
                );
                if env.exception_check().unwrap_or(false) {
                    let _ = env.exception_clear();
                }
                let _ = env.delete_local_ref(obj);
            }
        }
    };

    let run_result = runner::run_compression(&ffmpeg_path, &passes, &request, &mut emit_progress);
    drop(emit_progress);

    let json = match run_result {
        Ok(output_path) => response_ok("OK", Some(output_path)),
        Err(err) => {
            log::warn!("startCompression ended: {} ({:?})", err.code, err.detail);
            response_err(&err)
        }
    };

    to_jstring(&env, json)
}

#[no_mangle]
pub extern "system" fn Java_com_scott_aeroshi_RustBridge_cancelCompression(
    _env: JNIEnv,
    _this: JObject,
) -> jboolean {
    if runner::cancel() {
        JNI_TRUE
    } else {
        JNI_FALSE
    }
}
