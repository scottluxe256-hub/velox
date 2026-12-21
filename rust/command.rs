use std::path::Path;

use crate::presets::filters::{build_video_filter, ColorRange, FilterOptions};
use crate::presets::audio::{build_audio_args, AudioOptions};
use crate::presets::h264::{build_h264_args, H264Options}; 
use crate::presets::h265::{build_h265_args, H265Options};
use crate::presets::av1_svt::{build_av1_svt_args, Av1SvtOptions};
use crate::presets::vp9::{build_vp9_args, Vp9Options};
use crate::presets::images::{build_image_args, check_image_container, ImageCodec, ImageOptions};
use crate::{BridgeError, JobRequest};

/// Satu tahap eksekusi FFmpeg yang dikirim ke `runner.rs`.
/// (Pastikan nama field `stage` & `args` cocok dengan yang dibaca `runner.rs`.)
#[derive(Debug, Clone)]
pub struct FfmpegPass {
    pub stage: String,
    pub args: Vec<String>,
}

pub fn build_passes(request: &JobRequest) -> Result<Vec<FfmpegPass>, BridgeError> {
    let cfg = &request.preset;
    let video_codec = cfg.video_codec.trim().to_ascii_lowercase();
    let audio_mode = cfg.audio_mode.trim().to_ascii_lowercase();
    let audio_codec = cfg.audio_codec.trim().to_ascii_lowercase();
    let is_video_copy = video_codec == "copy";

    let ext = Path::new(&request.output_path)
        .extension()
        .and_then(|s| s.to_str())
        .unwrap_or("")
        .to_ascii_lowercase();
    let is_mp4_family = matches!(ext.as_str(), "mp4" | "mov" | "m4v");

    let mut args: Vec<String> = vec![
        "-nostdin".to_string(),
        "-hide_banner".to_string(),
        "-nostats".to_string(),
        "-progress".to_string(),
        "pipe:1".to_string(),
        "-y".to_string(),
        "-i".to_string(),
        request.input_path.clone(),
    ];

    let job_mode = cfg.job_mode.trim().to_ascii_lowercase();
    let is_image_ext = matches!(
        ext.as_str(),
        "jpg" | "jpeg" | "png" | "webp" | "avif" | "heic" | "heif" | "gif" | "bmp" | "tiff"
    );
    let is_audio_only_ext = matches!(
        ext.as_str(),
        "m4a" | "opus" | "ogg" | "flac" | "wav" | "ac3" | "eac3" | "mp3"
    );

    match job_mode.as_str() {
        "image" | "photo" | "foto" => {
            let codec = ImageCodec::parse(&cfg.image_codec)
                .map_err(|msg| BridgeError::new("ERR_INVALID_CONFIG", Some(msg)))?;
            check_image_container(codec, &ext)
                .map_err(|msg| BridgeError::new("ERR_INVALID_CONFIG", Some(msg)))?;

            let image_plan = build_image_args(&ImageOptions {
                image_codec: &cfg.image_codec,
                quality: cfg.image_quality,
                effort: cfg.image_effort,
                short_side: cfg.short_side,
                scale_algo: cfg.image_scale_algo.as_deref(),
                bit_depth: cfg.image_bit_depth,
                chroma: cfg.image_chroma.as_deref(),
                manual_lossless: cfg.image_lossless,
                keep_alpha: cfg.image_keep_alpha,
                input_has_alpha: request.input_has_alpha.unwrap_or(false),
                bg_color: cfg.image_bg_color.as_deref(),
                params_enabled: cfg.image_params_enabled,
                tune_profile: cfg.image_tune_profile.as_deref(),
                custom_params: cfg.image_custom_params.as_deref(),
                strip_metadata: cfg.strip_metadata,
            })
            .map_err(|msg| BridgeError::new("ERR_INVALID_CONFIG", Some(msg)))?;

            if !image_plan.has_explicit_map {
                args.push("-map".to_string());
                args.push("0:v:0".to_string());
            }
            args.extend(image_plan.args);
            args.extend(["-an".to_string(), "-sn".to_string(), "-dn".to_string()]);
            args.push(request.output_path.clone());

            return Ok(vec![FfmpegPass {
                stage: "encoding".to_string(),
                args,
            }]);
        }
        "audio" | "audio_only" => {
            if is_image_ext {
                return Err(BridgeError::new(
                    "ERR_INVALID_CONFIG",
                    Some(format!("Ekstensi '.{ext}' tidak valid untuk mode audio.")),
                ));
            }
            if matches!(audio_mode.as_str(), "mute" | "replace") {
                return Err(BridgeError::new(
                    "ERR_INVALID_CONFIG",
                    Some(format!(
                        "audio_mode '{audio_mode}' tidak berlaku di mode audio mandiri."
                    )),
                ));
            }

            args.extend([
                "-map".to_string(),
                "0:a:0".to_string(),
                "-vn".to_string(),
                "-sn".to_string(),
                "-dn".to_string(),
            ]);

            let audio_plan = build_audio_args(&AudioOptions {
                audio_mode: &audio_mode,
                audio_codec: &audio_codec,
                bitrate_kbps: cfg.audio_bitrate_kbps,
                vbr_mode: cfg.audio_vbr_mode.as_deref(),
                sample_rate: cfg.sample_rate,
                use_soxr: cfg.use_soxr,
                params_enabled: cfg.enable_eq,
                tune_profile: cfg.audio_tune_profile.as_deref(),
                custom_params: cfg.audio_custom_params.as_deref(),
                pad_audio_to_video: false,
                duration_ms: request.duration_ms,
                container_ext: &ext,
            })
            .map_err(|msg| BridgeError::new("ERR_INVALID_CONFIG", Some(msg)))?;

            args.extend(audio_plan.args);

            if cfg.strip_metadata {
                args.extend([
                    "-map_metadata".to_string(),
                    "-1".to_string(),
                    "-map_chapters".to_string(),
                    "-1".to_string(),
                ]);
            }
            if let Some(title) = cfg.title.as_deref().map(str::trim).filter(|s| !s.is_empty()) {
                args.push("-metadata".to_string());
                args.push(format!("title={title}"));
            }
            if ext == "m4a" {
                args.push("-movflags".to_string());
                args.push("+faststart".to_string());
            }

            args.push(request.output_path.clone());

            return Ok(vec![FfmpegPass {
                stage: "encoding".to_string(),
                args,
            }]);
        }
        "video" | "" => {
            if is_image_ext || is_audio_only_ext {
                return Err(BridgeError::new(
                    "ERR_INVALID_CONFIG",
                    Some(format!("Ekstensi '.{ext}' tidak valid untuk mode video.")),
                ));
            }
        }
        other => {
            return Err(BridgeError::new(
                "ERR_INVALID_CONFIG",
                Some(format!(
                    "job_mode '{other}' tidak dikenal (gunakan video, audio, atau image)."
                )),
            ));
        }
    }

    // Input audio tambahan khusus mode "replace"
    if audio_mode == "replace" {
        let audio_path = request
            .audio_source_path
            .as_deref()
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .ok_or_else(|| {
                BridgeError::new(
                    "ERR_AUDIO_MISSING",
                    Some("audio_source_path kosong untuk mode replace".to_string()),
                )
            })?;

        if !Path::new(audio_path).is_file() {
            return Err(BridgeError::new(
                "ERR_AUDIO_MISSING",
                Some(audio_path.to_string()),
            ));
        }

        args.push("-i".to_string());
        args.push(audio_path.to_string());
    }

    // 1. Mapping stream (eksplisit biar audio nggak pernah kelewat di video 60fps)
    args.push("-map".to_string());
    args.push("0:v:0".to_string());
    match audio_mode.as_str() {
        "mute" => {}
        "replace" => {
            args.push("-map".to_string());
            args.push("1:a:0".to_string());
        }
        "copy" | "encode" => {
            args.push("-map".to_string());
            args.push("0:a:0?".to_string());
        }
        other => {
            return Err(BridgeError::new(
                "ERR_INVALID_CONFIG",
                Some(format!("audio_mode '{other}' tidak dikenal")),
            ));
        }
    }

    // 2. Jalur video
    if is_video_copy {
        args.push("-c:v".to_string());
        args.push("copy".to_string());
    } else {
        let color_range = ColorRange::parse(&cfg.color_range);

        let filter_plan = build_video_filter(&FilterOptions {
            short_side: cfg.short_side,
            target_fps: cfg.target_fps,
            source_fps: request.source_fps,
            use_minterpolate: cfg.use_minterpolate,
            fix_cfr_setpts: cfg.fix_cfr_setpts,
            color_bt709: cfg.color_bt709,
            color_range,
        })
        .map_err(|msg| BridgeError::new("ERR_INVALID_CONFIG", Some(msg)))?;

        if filter_plan.setpts_skipped_no_source_fps {
            log::warn!("fix_cfr_setpts dilewati karena source_fps belum tersedia");
        }

        if let Some(ref vf) = filter_plan.vf {
            args.push("-vf".to_string());
            args.push(vf.clone());
        }
        if filter_plan.force_cfr {
            args.push("-fps_mode".to_string());
            args.push("cfr".to_string());
            if let Some(ref rate) = filter_plan.output_rate {
                args.push("-r".to_string());
                args.push(rate.clone());
            }
        }

        let fps_hint = filter_plan.effective_fps.map(|f| f.rounded_fps());

        match video_codec.as_str() {
            "h264" | "libx264" | "avc" => {
                let h264_args = build_h264_args(&H264Options {
                    preset: cfg.encoder_preset.as_deref(),
                    crf: cfg.crf,
                    pix_fmt: cfg.pix_fmt.as_deref(),
                    gop_size: None,
                    keyint_min: None,
                    fps_hint,
                    color_bt709: cfg.color_bt709,
                    color_range,
                    params_enabled: cfg.params_enabled,
                    tune_profile: cfg.tune_profile.as_deref(),
                    custom_params: cfg.custom_params.as_deref(),
                })
                .map_err(|msg| BridgeError::new("ERR_INVALID_CONFIG", Some(msg)))?;
                args.extend(h264_args);
            }
            "h265" | "libx265" | "hevc" => {
                let h265_args = build_h265_args(&H265Options {
                    preset: cfg.encoder_preset.as_deref(),
                    crf: cfg.crf,
                    pix_fmt: cfg.pix_fmt.as_deref(),
                    gop_size: None,
                    keyint_min: None,
                    fps_hint,
                    color_bt709: cfg.color_bt709,
                    color_range,
                    params_enabled: cfg.params_enabled,
                    tune_profile: cfg.tune_profile.as_deref(),
                    custom_params: cfg.custom_params.as_deref(),
                })
                .map_err(|msg| BridgeError::new("ERR_INVALID_CONFIG", Some(msg)))?;
                args.extend(h265_args);
            }
            "av1" | "libsvtav1" => {
                let av1_args = build_av1_svt_args(&Av1SvtOptions {
                    preset: cfg.encoder_preset.as_deref(),
                    crf: cfg.crf,
                    pix_fmt: cfg.pix_fmt.as_deref(),
                    gop_size: None,
                    fps_hint,
                    color_bt709: cfg.color_bt709,
                    color_range,
                    params_enabled: cfg.params_enabled,
                    tune_profile: cfg.tune_profile.as_deref(),
                    custom_params: cfg.custom_params.as_deref(),
                })
                .map_err(|msg| BridgeError::new("ERR_INVALID_CONFIG", Some(msg)))?;
                args.extend(av1_args);
            }
            "vp9" | "libvpx-vp9" => {
                let vp9_args = build_vp9_args(&Vp9Options {
                    preset: cfg.encoder_preset.as_deref(),
                    crf: cfg.crf,
                    pix_fmt: cfg.pix_fmt.as_deref(),
                    short_side: cfg.short_side,
                    gop_size: None,
                    keyint_min: None,
                    fps_hint,
                    params_enabled: cfg.params_enabled,
                    tune_profile: cfg.tune_profile.as_deref(),
                    custom_params: cfg.custom_params.as_deref(),
                })
                .map_err(|msg| BridgeError::new("ERR_INVALID_CONFIG", Some(msg)))?;
                args.extend(vp9_args);
            }
            other => {
                return Err(BridgeError::new(
                    "ERR_INVALID_CONFIG",
                    Some(format!("video_codec '{other}' tidak didukung")),
                ));
            }
        }

        // video_track_timescale dinamis khusus MP4/MOV/M4V (30 -> 30000, 60 -> 60000)
        if is_mp4_family {
            if let Some(fps_rat) = filter_plan.effective_fps {
                args.push("-video_track_timescale".to_string());
                args.push(fps_rat.timescale().to_string());
            }
        }

        // Tag warna container/stream (sinkron dengan filters.rs & x265_params.rs)
        if cfg.color_bt709 {
            args.extend([
                "-color_primaries".to_string(),
                "bt709".to_string(),
                "-color_trc".to_string(),
                "bt709".to_string(),
                "-colorspace".to_string(),
                "bt709".to_string(),
            ]);
        }
        if let Some(range_str) = color_range.as_ffmpeg_str() {
            args.push("-color_range".to_string());
            args.push(range_str.to_string());
        }
    }
  
    // 3. Jalur audio (pakai modul presets/audio.rs)
    let audio_plan = build_audio_args(&AudioOptions {
        audio_mode: &audio_mode,
        audio_codec: &audio_codec,
        bitrate_kbps: cfg.audio_bitrate_kbps,
        vbr_mode: cfg.audio_vbr_mode.as_deref(),
        sample_rate: cfg.sample_rate,
        use_soxr: cfg.use_soxr,
        params_enabled: cfg.enable_eq,
        tune_profile: cfg.audio_tune_profile.as_deref(),
        custom_params: cfg.audio_custom_params.as_deref(),
        pad_audio_to_video: cfg.pad_audio_to_video,
        duration_ms: request.duration_ms,
        container_ext: &ext,
    })
    .map_err(|msg| BridgeError::new("ERR_INVALID_CONFIG", Some(msg)))?;

    args.extend(audio_plan.args);
    if audio_plan.need_shortest {
        args.push("-shortest".to_string());
    }

    // 4. Metadata bersih — nggak nulis judul hardcoded saat strip_metadata = true
    if cfg.strip_metadata {
        args.extend([
            "-map_metadata".to_string(),
            "-1".to_string(),
            "-map_chapters".to_string(),
            "-1".to_string(),
        ]);
    }
    if let Some(title) = cfg.title.as_deref().map(str::trim).filter(|s| !s.is_empty()) {
        args.push("-metadata".to_string());
        args.push(format!("title={title}"));
    }

    if is_mp4_family {
        args.push("-movflags".to_string());
        args.push("+faststart".to_string());
    }

    args.push(request.output_path.clone());

    if cfg.two_pass && !is_video_copy {
        log::info!("two_pass sementara memakai single-pass (mode CRF belum memakai bitrate target)");
    }

    Ok(vec![FfmpegPass {
        stage: "encoding".to_string(),
        args,
    }])
}
