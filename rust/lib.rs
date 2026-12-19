mod command;
mod presets;
mod runner;

use std::path::Path;

use jni::objects::{JObject, JString, JValue};
use jni::sys::{jboolean, jstring, JNI_FALSE, JNI_TRUE};
use jni::JNIEnv;
use serde::{Deserialize, Serialize};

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
    pub preset: PresetConfig,
}

/// Struktur preset yang sama persis antara preset bawaan, custom user JSON, dan Rust.
#[derive(Debug, Clone, Deserialize, Serialize)]
#[serde(default)]
pub struct PresetConfig {
    pub name: String,
    /// "copy" | "h264" | "h265" | "av1"
    pub video_codec: String,
    pub crf: Option<u8>,
    pub encoder_preset: Option<String>,
    pub width: Option<u32>,
    pub height: Option<u32>,
    pub target_fps: Option<u32>,
    pub use_minterpolate: bool,
    pub color_bt709: bool,
    /// "keep" | "tv" | "pc"
    pub color_range: String,

    /// "copy" | "encode" | "replace" | "mute"
    pub audio_mode: String,
    /// "copy" | "aac" | "libfdk_aac" | "libfdk_xhe_aac" | "libopus"
    pub audio_codec: String,
    pub audio_bitrate_kbps: Option<u32>,
    pub sample_rate: Option<u32>,
    pub use_soxr: bool,
    pub enable_eq: bool,
    pub two_pass: bool,

    pub strip_metadata: bool,
    pub title: Option<String>,
}

impl Default for PresetConfig {
    fn default() -> Self {
        Self {
            name: "Default H.265".to_string(),
            video_codec: "h265".to_string(),
            crf: Some(25),
            encoder_preset: Some("slow".to_string()),
            width: None,
            height: None,
            target_fps: None,
            use_minterpolate: false,
            color_bt709: true,
            color_range: "tv".to_string(),
            audio_mode: "encode".to_string(),
            audio_codec: "libfdk_aac".to_string(),
            audio_bitrate_kbps: Some(128),
            sample_rate: Some(48000),
            use_soxr: true,
            enable_eq: false,
            two_pass: false,
            strip_metadata: true,
            title: None,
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
pub extern "system" fn Java_com_scott_velox_RustBridge_initLogger(
    _env: JNIEnv,
    _this: JObject,
) {
    android_logger::init_once(
        android_logger::Config::default()
            .with_max_level(log::LevelFilter::Debug)
            .with_tag("VeloxCore"),
    );
    log::info!("Velox native core initialized");
}

#[no_mangle]
pub extern "system" fn Java_com_scott_velox_RustBridge_probeVideo(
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
pub extern "system" fn Java_com_scott_velox_RustBridge_startCompression(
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

    let (request, ffmpeg_path) = match parsed {
        Ok(val) => val,
        Err(err) => {
            log::error!("startCompression rejected: {} ({:?})", err.code, err.detail);
            return to_jstring(&env, response_err(&err));
        }
    };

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
                // Cegah exception nyangkut di JVM & cegah local ref table overflow
                // saat proses render panjang mengirim ratusan update progress.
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
pub extern "system" fn Java_com_scott_velox_RustBridge_cancelCompression(
    _env: JNIEnv,
    _this: JObject,
) -> jboolean {
    if runner::cancel() {
        JNI_TRUE
    } else {
        JNI_FALSE
    }
}
