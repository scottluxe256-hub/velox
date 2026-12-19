use crate::presets::{filters, h265};
use crate::{BridgeError, JobRequest};

#[derive(Debug, Clone)]
pub struct FfmpegPass {
    pub stage: String,
    pub args: Vec<String>,
}

/// Merakit daftar argumen FFmpeg dari JobRequest.
/// Untuk percobaan awal, codec video yang aktif adalah `h265` (dan `copy`).
pub fn build_passes(request: &JobRequest) -> Result<Vec<FfmpegPass>, BridgeError> {
    let preset = &request.preset;
    let mut args = vec![
        "-nostdin".to_string(),
        "-y".to_string(),
        "-i".to_string(),
        request.input_path.clone(),
    ];

    match preset.video_codec.as_str() {
        "h265" => {
            h265::push_args(&mut args, preset);
            filters::push_video_filters(&mut args, preset);
        }
        "copy" => {
            args.push("-c:v".to_string());
            args.push("copy".to_string());
        }
        other => {
            return Err(BridgeError::new(
                "ERR_UNSUPPORTED_CODEC",
                Some(format!("Codec '{other}' belum diaktifkan di build tes ini.")),
            ));
        }
    }

    // Audio sementara: copy atau mute (kalau inputnya foto)
    match preset.audio_mode.as_str() {
        "mute" => {
            args.push("-an".to_string());
        }
        _ => {
            args.push("-c:a".to_string());
            args.push("copy".to_string());
            args.push("-shortest".to_string());
        }
    }

    if preset.strip_metadata {
        args.push("-map_metadata".to_string());
        args.push("-1".to_string());
    }

    let title = preset
        .title
        .as_deref()
        .filter(|s| !s.is_empty())
        .unwrap_or("H265 BT709 Limited Range");
    args.push("-metadata".to_string());
    args.push(format!("title={title}"));

    if request.output_path.ends_with(".mp4") {
        args.push("-movflags".to_string());
        args.push("+faststart".to_string());
    }

    // Kirim progress terstruktur ke stdout untuk dibaca runner.rs
    args.push("-progress".to_string());
    args.push("pipe:1".to_string());
    args.push("-nostats".to_string());
    args.push(request.output_path.clone());

    Ok(vec![FfmpegPass {
        stage: "encoding".to_string(),
        args,
    }])
}
