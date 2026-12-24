use std::io::{BufRead, BufReader};
use std::path::Path;
use std::process::{Child, Command, Stdio};
use std::sync::atomic::{AtomicBool, Ordering};
use std::sync::{Mutex, OnceLock};

use crate::command::FfmpegPass;
use crate::presets::heic_muxer::{mux_heic_files, HEIC_ALPHA_TEMP_NAME, HEIC_COLOR_TEMP_NAME};
use crate::presets::images::ImageCodec;
use crate::{BridgeError, JobRequest, MediaProbe, ProgressEvent};

static ACTIVE_CHILD: OnceLock<Mutex<Option<Child>>> = OnceLock::new();
static CANCELLED: AtomicBool = AtomicBool::new(false);

fn child_slot() -> &'static Mutex<Option<Child>> {
    ACTIVE_CHILD.get_or_init(|| Mutex::new(None))
}

pub fn cancel() -> bool {
    CANCELLED.store(true, Ordering::SeqCst);
    if let Ok(mut guard) = child_slot().lock() {
        if let Some(child) = guard.as_mut() {
            let _ = child.kill();
            return true;
        }
    }
    false
}

pub fn probe_video(ffmpeg_path: &str, input_path: &str) -> Result<MediaProbe, BridgeError> {
    let output = Command::new(ffmpeg_path)
        .args(["-nostdin", "-hide_banner", "-i", input_path])
        .stdin(Stdio::null())
        .stdout(Stdio::null())
        .stderr(Stdio::piped())
        .output()
        .map_err(|e| BridgeError::new("ERR_FFMPEG_SPAWN", Some(e.to_string())))?;

    let stderr = String::from_utf8_lossy(&output.stderr);
    let size_bytes = std::fs::metadata(input_path).map(|m| m.len()).unwrap_or(0);

    let mut duration_ms = 0u64;
    let mut width = 0u32;
    let mut height = 0u32;
    let mut fps = 0.0f64;
    let mut video_codec = "unknown".to_string();
    let mut audio_codec: Option<String> = None;
    let mut color_range: Option<String> = None;
    let mut has_alpha = false;

    for line in stderr.lines() {
        let trimmed = line.trim();

        if let Some(rest) = trimmed.strip_prefix("Duration:") {
            if let Some(time_str) = rest.split(',').next() {
                duration_ms = parse_duration_ms(time_str.trim());
            }
        } else if trimmed.contains("Video:") && width == 0 && !trimmed.contains("(attached pic)") {
            if let Some(after_video) = trimmed.split("Video:").nth(1) {
                let parts: Vec<&str> = after_video.split(',').map(str::trim).collect();
                if let Some(first) = parts.first() {
                    video_codec = first
                        .split_whitespace()
                        .next()
                        .unwrap_or("unknown")
                        .to_string();
                }
                let mut tbr_fallback = 0.0f64;
                for part in &parts {
                    if width == 0 {
                        if let Some((w, h)) = parse_resolution(part) {
                            width = w;
                            height = h;
                        }
                    }
                    if fps == 0.0 {
                        if let Some(fps_str) = part.strip_suffix(" fps") {
                            if let Ok(val) = fps_str.trim().parse::<f64>() {
                                fps = val;
                            }
                        } else if let Some(tbr_str) = part.strip_suffix(" tbr") {
                            if let Ok(val) = tbr_str.trim().parse::<f64>() {
                                tbr_fallback = val;
                            }
                        }
                    }
                    if color_range.is_none() {
                        if part.contains("(tv") || *part == "tv" {
                            color_range = Some("tv".to_string());
                        } else if part.contains("(pc") || *part == "pc" {
                            color_range = Some("pc".to_string());
                        }
                    }
                    if !has_alpha && pix_fmt_has_alpha(part) {
                        has_alpha = true;
                    }
                }
                if fps == 0.0 && tbr_fallback > 0.0 {
                    fps = tbr_fallback;
                }
            }
        } else if trimmed.contains("Audio:") && audio_codec.is_none() {
            if let Some(after_audio) = trimmed.split("Audio:").nth(1) {
                audio_codec = after_audio
                    .split(',')
                    .next()
                    .and_then(|s| s.split_whitespace().next())
                    .map(String::from);
            }
        }
    }

    Ok(MediaProbe {
        duration_ms,
        width,
        height,
        fps,
        video_codec,
        audio_codec,
        color_range,
        size_bytes,
        has_alpha,
    })
}

pub fn run_compression(
    ffmpeg_path: &str,
    passes: &[FfmpegPass],
    request: &JobRequest,
    on_progress: &mut impl FnMut(&ProgressEvent),
) -> Result<String, BridgeError> {
    CANCELLED.store(false, Ordering::SeqCst);
    let total_ms = request.duration_ms.unwrap_or(0);

    let is_multi_pass = passes.len() > 1;
    let is_heic_job = matches!(
        request.preset.job_mode.trim().to_ascii_lowercase().as_str(),
        "image" | "photo" | "foto"
    ) && matches!(
        ImageCodec::parse(&request.preset.image_codec),
        Ok(ImageCodec::Heic)
    );

    if is_heic_job {
        if request.temp_dir.trim().is_empty() {
            return Err(BridgeError::new(
                "ERR_INVALID_CONFIG",
                Some("temp_dir kosong untuk encoding HEIC.".to_string()),
            ));
        }
        std::fs::create_dir_all(&request.temp_dir).map_err(|e| {
            BridgeError::new(
                "ERR_INVALID_CONFIG",
                Some(format!("Gagal membuat temp_dir: {e}")),
            )
        })?;
        cleanup_heic_temps(&request.temp_dir);
    } else if is_multi_pass && !request.temp_dir.trim().is_empty() {
        let _ = std::fs::create_dir_all(&request.temp_dir);
    }

    let run_result = (|| -> Result<String, BridgeError> {
        for (pass_idx, pass) in passes.iter().enumerate() {
            let is_last_pass = pass_idx + 1 == passes.len();
            if CANCELLED.load(Ordering::SeqCst) {
                return Err(BridgeError::new("STATUS_CANCELLED", None));
            }

            let mut child = Command::new(ffmpeg_path)
                .args(&pass.args)
                .stdin(Stdio::null())
                .stdout(Stdio::piped())
                .stderr(Stdio::piped())
                .spawn()
                .map_err(|e| BridgeError::new("ERR_FFMPEG_SPAWN", Some(e.to_string())))?;

            let stdout = child.stdout.take();
            let stderr = child.stderr.take();

            let stderr_handle = std::thread::spawn(move || -> String {
                let mut lines: Vec<String> = Vec::new();
                if let Some(err_stream) = stderr {
                    for line in BufReader::new(err_stream).lines().map_while(Result::ok) {
                        if lines.len() >= 25 {
                            lines.remove(0);
                        }
                        lines.push(line);
                    }
                }
                lines.join("\n")
            });

            if let Ok(mut guard) = child_slot().lock() {
                if CANCELLED.load(Ordering::SeqCst) {
                    let _ = child.kill();
                    let _ = child.wait();
                    drop(guard);
                    let _ = stderr_handle.join();
                    let _ = std::fs::remove_file(&request.output_path);
                    return Err(BridgeError::new("STATUS_CANCELLED", None));
                }
                *guard = Some(child);
            }

            let mut current = ProgressEvent {
                stage: pass.stage.clone(),
                frame: 0,
                fps: 0.0,
                time_ms: 0,
                percent: 0.0,
                speed: "0x".to_string(),
                size_bytes: 0,
            };

            let mut sent_end = false;

            if let Some(out_stream) = stdout {
                for line in BufReader::new(out_stream).lines().map_while(Result::ok) {
                    if let Some((key, val)) = line.split_once('=') {
                        match key.trim() {
                            "frame" => current.frame = val.trim().parse().unwrap_or(current.frame),
                            "fps" => current.fps = val.trim().parse().unwrap_or(current.fps),
                            "total_size" => {
                                current.size_bytes = val.trim().parse().unwrap_or(current.size_bytes)
                            }
                            "out_time_us" | "out_time_ms" => {
                                if let Ok(us) = val.trim().parse::<u64>() {
                                    current.time_ms = us / 1000;
                                    if total_ms > 0 {
                                        current.percent =
                                            ((current.time_ms as f64 / total_ms as f64) * 100.0)
                                                .clamp(0.0, 99.9);
                                    }
                                }
                            }
                            "speed" => current.speed = val.trim().to_string(),
                            "progress" => {
                                if val.trim() == "end" {
                                    if is_heic_job && is_last_pass {
                                        // Tahan di 99% sampai muxing .heic selesai
                                        current.stage = "finalizing".to_string();
                                        current.percent = 99.0;
                                    } else {
                                        if is_last_pass {
                                            current.stage = "finalizing".to_string();
                                        }
                                        current.percent = 100.0;
                                        sent_end = true;
                                    }
                                }
                                on_progress(&current);
                            }
                            _ => {}
                        }
                    }
                }
            }

            let status = child_slot()
                .lock()
                .ok()
                .and_then(|mut guard| guard.take())
                .and_then(|mut c| c.wait().ok());

            let stderr_tail = stderr_handle.join().unwrap_or_default();

            if CANCELLED.load(Ordering::SeqCst) {
                let _ = std::fs::remove_file(&request.output_path);
                return Err(BridgeError::new("STATUS_CANCELLED", None));
            }

            match status {
                Some(s) if s.success() => {
                    if is_heic_job && is_last_pass {
                        let dir = Path::new(&request.temp_dir);
                        let color_path = dir.join(HEIC_COLOR_TEMP_NAME);
                        let alpha_path = dir.join(HEIC_ALPHA_TEMP_NAME);
                        let effective_keep_alpha = request
                            .preset
                            .photo_advanced
                            .as_ref()
                            .map(|adv| adv.effective_keep_alpha(request.preset.image_keep_alpha))
                            .unwrap_or(request.preset.image_keep_alpha);
                        let expect_alpha = effective_keep_alpha
                            && request.input_has_alpha.unwrap_or(false);
                        let alpha_opt = if expect_alpha {
                            Some(alpha_path.as_path())
                        } else {
                            None
                        };

                        mux_heic_files(&color_path, alpha_opt, Path::new(&request.output_path))
                            .map_err(|msg| {
                                let _ = std::fs::remove_file(&request.output_path);
                                BridgeError::new("ERR_FFMPEG_FAILED", Some(msg))
                            })?;

                        if CANCELLED.load(Ordering::SeqCst) {
                            let _ = std::fs::remove_file(&request.output_path);
                            return Err(BridgeError::new("STATUS_CANCELLED", None));
                        }

                        current.stage = "finalizing".to_string();
                        current.percent = 100.0;
                        current.size_bytes = std::fs::metadata(&request.output_path)
                            .map(|m| m.len())
                            .unwrap_or(0);
                        on_progress(&current);
                        sent_end = true;
                    }

                    if !sent_end {
                        if is_last_pass {
                            current.stage = "finalizing".to_string();
                            current.size_bytes = std::fs::metadata(&request.output_path)
                                .map(|m| m.len())
                                .unwrap_or(current.size_bytes);
                        }
                        current.percent = 100.0;
                        on_progress(&current);
                    }
                }
                Some(s) => {
                    let _ = std::fs::remove_file(&request.output_path);
                    let detail = if stderr_tail.is_empty() {
                        format!("FFmpeg exit code: {:?}", s.code())
                    } else {
                        format!("FFmpeg exit code: {:?}\n{}", s.code(), stderr_tail)
                    };
                    return Err(BridgeError::new("ERR_FFMPEG_FAILED", Some(detail)));
                }
                None => {
                    let _ = std::fs::remove_file(&request.output_path);
                    return Err(BridgeError::new(
                        "ERR_FFMPEG_FAILED",
                        Some("Proses FFmpeg berhenti tanpa status.".to_string()),
                    ));
                }
            }
        }

        Ok(request.output_path.clone())
    })();

    if is_multi_pass {
        cleanup_two_pass_logs(&request.temp_dir);
    }
    if is_heic_job {
        cleanup_heic_temps(&request.temp_dir);
    }
    run_result
}

fn cleanup_two_pass_logs(temp_dir: &str) {
    if temp_dir.trim().is_empty() {
        return;
    }
    if let Ok(entries) = std::fs::read_dir(temp_dir) {
        for entry in entries.flatten() {
            if let Some(name) = entry.file_name().to_str() {
                if name.starts_with("aeroshi_2pass") {
                    let _ = std::fs::remove_file(entry.path());
                }
            }
        }
    }
}

fn cleanup_heic_temps(temp_dir: &str) {
    if temp_dir.trim().is_empty() {
        return;
    }
    let dir = Path::new(temp_dir);
    let _ = std::fs::remove_file(dir.join(HEIC_COLOR_TEMP_NAME));
    let _ = std::fs::remove_file(dir.join(HEIC_ALPHA_TEMP_NAME));
}

fn parse_duration_ms(s: &str) -> u64 {
    let parts: Vec<&str> = s.split(':').collect();
    if parts.len() != 3 {
        return 0;
    }
    let h: f64 = parts[0].parse().unwrap_or(0.0);
    let m: f64 = parts[1].parse().unwrap_or(0.0);
    let sec: f64 = parts[2].parse().unwrap_or(0.0);
    ((h * 3600.0 + m * 60.0 + sec) * 1000.0) as u64
}

fn parse_resolution(token: &str) -> Option<(u32, u32)> {
    let clean = token.split_whitespace().next()?;
    let (w_str, h_str) = clean.split_once('x')?;
    let w = w_str.parse::<u32>().ok()?;
    let h = h_str.parse::<u32>().ok()?;
    if w > 0 && h > 0 {
        Some((w, h))
    } else {
        None
    }
}

fn pix_fmt_has_alpha(token: &str) -> bool {
    let base = token
        .split('(')
        .next()
        .unwrap_or(token)
        .trim()
        .to_ascii_lowercase();
    matches!(
        base.as_str(),
        "ya8" | "ya16be" | "ya16le" | "pal8" | "graya"
    ) || base.starts_with("yuva")
        || base.starts_with("rgba")
        || base.starts_with("bgra")
        || base.starts_with("argb")
        || base.starts_with("abgr")
        || base.starts_with("gbrap")
}
