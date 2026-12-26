use std::path::Path;

use crate::presets::audio::{build_audio_args, AudioOptions};
use crate::presets::av1_svt::{build_av1_svt_args, Av1SvtOptions};
use crate::presets::filters::{
    build_video_filter, build_video_filter_with_advanced, ColorRange, FilterOptions,
    RateControlMode, VideoPass,
};
use crate::presets::h264::{build_h264_args, H264Options};
use crate::presets::h265::{build_h265_args, H265Options};
use crate::presets::images::{build_image_args, check_image_container, ImageCodec, ImageOptions};
use crate::presets::mediacodec::{build_mediacodec_args, MediaCodecKind, MediaCodecOptions};
use crate::presets::vp9::{build_vp9_args, Vp9Options};
use crate::{BridgeError, JobRequest};

/// Satu tahap eksekusi FFmpeg yang dikirim ke `runner.rs`.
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

    let job_mode = cfg.job_mode.trim().to_ascii_lowercase();
    let hw_decoder: Option<&'static str> = if matches!(job_mode.as_str(), "video" | "") && !is_video_copy {
        match request
            .hw_decoder_codec
            .as_deref()
            .map(str::trim)
            .filter(|s| !s.is_empty())
            .map(str::to_ascii_lowercase)
            .as_deref()
        {
            Some("h264_mediacodec") => Some("h264_mediacodec"),
            Some("hevc_mediacodec") => Some("hevc_mediacodec"),
            Some("av1_mediacodec") => Some("av1_mediacodec"),
            Some("vp9_mediacodec") => Some("vp9_mediacodec"),
            Some(other) => {
                log::warn!("hw_decoder_codec '{other}' diabaikan (fallback CPU decoder)");
                None
            }
            None => None,
        }
    } else {
        None
    };

    let mut args: Vec<String> = vec![
        "-nostdin".to_string(),
        "-hide_banner".to_string(),
        "-nostats".to_string(),
        "-progress".to_string(),
        "pipe:1".to_string(),
        "-y".to_string(),
    ];
    if let Some(dec) = hw_decoder {
        args.extend([
            "-c:v".to_string(),
            dec.to_string(),
            "-ndk_codec".to_string(),
            "1".to_string(),
        ]);
    }
    args.push("-i".to_string());
    args.push(request.input_path.clone());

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
                temp_dir: Some(&request.temp_dir),
                advanced: cfg.photo_advanced.as_ref(),
            })
            .map_err(|msg| BridgeError::new("ERR_INVALID_CONFIG", Some(msg)))?;

            if !image_plan.has_explicit_map {
                args.push("-map".to_string());
                args.push("0:v:0".to_string());
            }
            args.extend(image_plan.args);
            if !image_plan.has_explicit_output {
                args.extend(["-an".to_string(), "-sn".to_string(), "-dn".to_string()]);
                args.push(request.output_path.clone());
            }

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
    let mut passes: Vec<FfmpegPass> = Vec::new();
    if is_video_copy {
        args.push("-c:v".to_string());
        args.push("copy".to_string());
    } else {
        let rate_control = RateControlMode::parse(&cfg.rate_control)
            .map_err(|msg| BridgeError::new("ERR_INVALID_CONFIG", Some(msg)))?;

        let is_sw_two_pass_codec = matches!(
            video_codec.as_str(),
            "h264" | "libx264" | "avc" | "h265" | "libx265" | "hevc" | "vp9" | "libvpx-vp9"
        );
        let use_two_pass =
            cfg.two_pass && rate_control == RateControlMode::Vbr && is_sw_two_pass_codec;
        if cfg.two_pass && !use_two_pass {
            log::info!(
                "two_pass dilewati (hanya aktif untuk VBR pada H.264/H.265/VP9; codec='{video_codec}', rc={rate_control:?})"
            );
        }

        let color_range = ColorRange::parse(&cfg.color_range);

        let filter_opts = FilterOptions {
            short_side: cfg.short_side,
            width: cfg.width,
            height: cfg.height,
            target_fps: cfg.target_fps,
            source_fps: request.source_fps,
            use_minterpolate: cfg.use_minterpolate,
            fix_cfr_setpts: cfg.fix_cfr_setpts,
            color_bt709: cfg.color_bt709,
            color_range,
        };
        let filter_plan = match cfg.video_advanced.as_ref() {
            Some(adv) => build_video_filter_with_advanced(&filter_opts, &adv.filter),
            None => build_video_filter(&filter_opts),
        }
        .map_err(|msg| BridgeError::new("ERR_INVALID_CONFIG", Some(msg)))?;

        if filter_plan.setpts_skipped_no_source_fps {
            log::warn!("fix_cfr_setpts dilewati karena source_fps belum tersedia");
        }

        let fps_hint = filter_plan.effective_fps.map(|f| f.rounded_fps());
        let force_cfr = filter_plan.force_cfr
            || (rate_control == RateControlMode::Cbr
                && matches!(
                    video_codec.as_str(),
                    "h264" | "libx264" | "avc" | "h265" | "libx265" | "hevc"
                ));

        let push_video_args =
            |target: &mut Vec<String>, pass: Option<VideoPass<'_>>| -> Result<(), BridgeError> {
                if let Some(ref vf) = filter_plan.vf {
                    target.push("-vf".to_string());
                    target.push(vf.clone());
                }
                if force_cfr {
                    target.push("-fps_mode".to_string());
                    target.push("cfr".to_string());
                    if let Some(ref rate) = filter_plan.output_rate {
                        target.push("-r".to_string());
                        target.push(rate.clone());
                    } else if let Some(rat) = filter_plan.effective_fps {
                        target.push("-r".to_string());
                        target.push(rat.as_ffmpeg_rate());
                    }
                }

                match video_codec.as_str() {
                    "h264" | "libx264" | "avc" => {
                        let h264_args = build_h264_args(&H264Options {
                            preset: cfg.encoder_preset.as_deref(),
                            rate_control,
                            crf: cfg.crf,
                            bitrate_kbps: cfg.video_bitrate_kbps,
                            pass,
                            pix_fmt: cfg.pix_fmt.as_deref(),
                            gop_size: cfg.gop_size,
                            keyint_min: cfg.keyint_min,
                            fps_hint,
                            color_bt709: cfg.color_bt709,
                            color_range,
                            params_enabled: cfg.params_enabled,
                            tune_profile: cfg.tune_profile.as_deref(),
                            custom_params: cfg.custom_params.as_deref(),
                            advanced: cfg.video_advanced.as_ref(),
                        })
                        .map_err(|msg| BridgeError::new("ERR_INVALID_CONFIG", Some(msg)))?;
                        target.extend(h264_args);
                    }
                    "h265" | "libx265" | "hevc" => {
                        let h265_args = build_h265_args(&H265Options {
                            tag_hvc1: is_mp4_family,
                            preset: cfg.encoder_preset.as_deref(),
                            rate_control,
                            crf: cfg.crf,
                            bitrate_kbps: cfg.video_bitrate_kbps,
                            pass,
                            pix_fmt: cfg.pix_fmt.as_deref(),
                            gop_size: cfg.gop_size,
                            keyint_min: cfg.keyint_min,
                            fps_hint,
                            color_bt709: cfg.color_bt709,
                            color_range,
                            params_enabled: cfg.params_enabled,
                            tune_profile: cfg.tune_profile.as_deref(),
                            custom_params: cfg.custom_params.as_deref(),
                            advanced: cfg.video_advanced.as_ref(),
                        })
                        .map_err(|msg| BridgeError::new("ERR_INVALID_CONFIG", Some(msg)))?;
                        target.extend(h265_args);
                    }
                    "av1" | "libsvtav1" => {
                        let av1_args = build_av1_svt_args(&Av1SvtOptions {
                            preset: cfg.encoder_preset.as_deref(),
                            rate_control,
                            crf: cfg.crf,
                            bitrate_kbps: cfg.video_bitrate_kbps,
                            pix_fmt: cfg.pix_fmt.as_deref(),
                            gop_size: cfg.gop_size,
                            fps_hint,
                            color_bt709: cfg.color_bt709,
                            color_range,
                            params_enabled: cfg.params_enabled,
                            tune_profile: cfg.tune_profile.as_deref(),
                            custom_params: cfg.custom_params.as_deref(),
                            advanced: cfg.video_advanced.as_ref(),
                        })
                        .map_err(|msg| BridgeError::new("ERR_INVALID_CONFIG", Some(msg)))?;
                        target.extend(av1_args);
                    }
                    "vp9" | "libvpx-vp9" => {
                        let vp9_args = build_vp9_args(&Vp9Options {
                            preset: cfg.encoder_preset.as_deref(),
                            rate_control,
                            crf: cfg.crf,
                            bitrate_kbps: cfg.video_bitrate_kbps,
                            pass,
                            pix_fmt: cfg.pix_fmt.as_deref(),
                            short_side: cfg.short_side,
                            gop_size: cfg.gop_size,
                            keyint_min: cfg.keyint_min,
                            fps_hint,
                            params_enabled: cfg.params_enabled,
                            tune_profile: cfg.tune_profile.as_deref(),
                            custom_params: cfg.custom_params.as_deref(),
                            advanced: cfg.video_advanced.as_ref(),
                        })
                        .map_err(|msg| BridgeError::new("ERR_INVALID_CONFIG", Some(msg)))?;
                        target.extend(vp9_args);
                    }
                    "h264_mediacodec" | "avc_mediacodec" | "hevc_mediacodec"
                    | "h265_mediacodec" | "av1_mediacodec" | "vp9_mediacodec" => {
                        let kind = MediaCodecKind::parse(&video_codec).ok_or_else(|| {
                            BridgeError::new(
                                "ERR_INVALID_CONFIG",
                                Some(format!("MediaCodec '{video_codec}' tidak dikenali")),
                            )
                        })?;
                        let mc_args = build_mediacodec_args(&MediaCodecOptions {
                            codec: kind,
                            tag_hvc1: is_mp4_family,
                            rate_control,
                            bitrate_kbps: cfg.video_bitrate_kbps,
                            crf_hint: cfg.crf,
                            short_side: cfg.short_side,
                            pix_fmt: cfg.pix_fmt.as_deref(),
                            gop_size: cfg.gop_size,
                            fps_hint,
                            tune_profile: cfg.tune_profile.as_deref(),
                            advanced: cfg.video_advanced.as_ref(),
                        })
                        .map_err(|msg| BridgeError::new("ERR_INVALID_CONFIG", Some(msg)))?;
                        target.extend(mc_args);
                    }
                    other => {
                        return Err(BridgeError::new(
                            "ERR_INVALID_CONFIG",
                            Some(format!("video_codec '{other}' tidak didukung")),
                        ));
                    }
                }

                let container_color = match cfg
                    .video_advanced
                    .as_ref()
                    .and_then(|a| a.filter.color_space)
                {
                    Some(cs) => cs.as_setparams(),
                    None if cfg.color_bt709 => Some(("bt709", "bt709", "bt709")),
                    None => None,
                };
                if let Some((cp, trc, cs)) = container_color {
                    target.extend([
                        "-color_primaries".to_string(),
                        cp.to_string(),
                        "-color_trc".to_string(),
                        trc.to_string(),
                        "-colorspace".to_string(),
                        cs.to_string(),
                    ]);
                }

                let container_range = match cfg
                    .video_advanced
                    .as_ref()
                    .and_then(|a| a.filter.color_range)
                {
                    Some(cr) => cr.as_ffmpeg_str(),
                    None => color_range.as_ffmpeg_str(),
                };
                if let Some(range_str) = container_range {
                    target.push("-color_range".to_string());
                    target.push(range_str.to_string());
                }
                Ok(())
            };

        let pass_log_path = Path::new(&request.temp_dir)
            .join("aeroshi_2pass")
            .to_string_lossy()
            .to_string();

        if use_two_pass {
            let mut pass1_args = vec![
                "-nostdin".to_string(),
                "-hide_banner".to_string(),
                "-nostats".to_string(),
                "-progress".to_string(),
                "pipe:1".to_string(),
                "-y".to_string(),
            ];
            if let Some(dec) = hw_decoder {
                pass1_args.extend([
                    "-c:v".to_string(),
                    dec.to_string(),
                    "-ndk_codec".to_string(),
                    "1".to_string(),
                ]);
            }
            pass1_args.extend([
                "-i".to_string(),
                request.input_path.clone(),
                "-map".to_string(),
                "0:v:0".to_string(),
            ]);
            push_video_args(
                &mut pass1_args,
                Some(VideoPass {
                    num: 1,
                    log_path: &pass_log_path,
                }),
            )?;
            pass1_args.extend([
                "-an".to_string(),
                "-sn".to_string(),
                "-dn".to_string(),
                "-f".to_string(),
                "null".to_string(),
                "/dev/null".to_string(),
            ]);
            passes.push(FfmpegPass {
                stage: "pass1".to_string(),
                args: pass1_args,
            });
        }

        let final_pass = if use_two_pass {
            Some(VideoPass {
                num: 2,
                log_path: &pass_log_path,
            })
        } else {
            None
        };
        push_video_args(&mut args, final_pass)?;

        if is_mp4_family {
            if let Some(fps_rat) = filter_plan.effective_fps {
                args.push("-video_track_timescale".to_string());
                args.push(fps_rat.timescale().to_string());
            }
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
    if audio_plan.need_shortest
        || (audio_mode == "replace"
            && cfg.pad_audio_to_video
            && !audio_codec.eq_ignore_ascii_case("copy"))
    {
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

    let final_stage = if passes.is_empty() {
        "encoding".to_string()
    } else {
        "pass2".to_string()
    };
    passes.push(FfmpegPass {
        stage: final_stage,
        args,
    });

    Ok(passes)
}
