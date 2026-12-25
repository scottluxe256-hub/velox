package com.scott.aeroshi.logics

import android.util.Log
import com.scott.aeroshi.presets.HeicMuxer
import com.scott.aeroshi.presets.ImageCodec
import java.io.BufferedReader
import java.io.File
import java.io.InputStream
import java.io.InputStreamReader
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

private const val RUNNER_TAG = "AeroshiCore"

object AeroshiRunner {
    private val ALPHA_PIX_FMTS = setOf("ya8", "ya16be", "ya16le", "pal8", "graya")
    private val ALPHA_PIX_PREFIXES = listOf("yuva", "rgba", "bgra", "argb", "abgr", "gbrap")

    private val processLock = Any()
    @Volatile
    private var activeProcess: Process? = null
    private val cancelled = AtomicBoolean(false)

    fun cancel(): Boolean {
        cancelled.set(true)
        val proc = synchronized(processLock) { activeProcess } ?: return false
        proc.destroyForcibly()
        return true
    }

    /** Pengganti alur penuh RustBridge.startCompression: cek file, auto-probe alpha foto, rakit pass, jalankan. */
    fun execute(
        ffmpegPath: String,
        request: JobRequest,
        onProgress: (ProgressEvent) -> Unit = {},
    ): AeroshiResult<String> {
        if (!File(ffmpegPath).isFile) {
            return AeroshiResult.Err(AeroshiError("ERR_FFMPEG_MISSING", ffmpegPath))
        }
        if (!File(request.inputPath).isFile) {
            return AeroshiResult.Err(AeroshiError("ERR_INPUT_MISSING", request.inputPath))
        }

        val resolvedRequest = if (
            AeroshiCommand.isImageMode(request.preset.jobMode) && request.inputHasAlpha == null
        ) {
            when (val probe = probeVideo(ffmpegPath, request.inputPath)) {
                is AeroshiResult.Ok -> request.copy(inputHasAlpha = probe.value.hasAlpha)
                is AeroshiResult.Err -> request
            }
        } else {
            request
        }

        val passes = when (val built = AeroshiCommand.buildPasses(resolvedRequest)) {
            is AeroshiResult.Ok -> built.value
            is AeroshiResult.Err -> {
                Log.e(RUNNER_TAG, "buildPasses gagal: ${built.error.code} (${built.error.detail})")
                return built
            }
        }

        return runCompression(ffmpegPath, passes, resolvedRequest, onProgress)
    }

    fun probeVideo(ffmpegPath: String, inputPath: String): AeroshiResult<MediaProbe> {
        if (!File(ffmpegPath).isFile) {
            return AeroshiResult.Err(AeroshiError("ERR_FFMPEG_MISSING", ffmpegPath))
        }
        if (!File(inputPath).isFile) {
            return AeroshiResult.Err(AeroshiError("ERR_INPUT_MISSING", inputPath))
        }

        val process = try {
            ProcessBuilder(ffmpegPath, "-nostdin", "-hide_banner", "-i", inputPath).start()
        } catch (e: Exception) {
            return AeroshiResult.Err(AeroshiError("ERR_FFMPEG_SPAWN", e.message))
        }

        runCatching { process.outputStream.close() }
        val stdoutThread = Thread { drainStream(process.inputStream) }.apply { start() }
        val stderrText = try {
            BufferedReader(InputStreamReader(process.errorStream, Charsets.UTF_8)).use { it.readText() }
        } catch (_: Exception) {
            ""
        }
        stdoutThread.join()
        runCatching { process.waitFor() } // FFmpeg selalu exit != 0 jika tanpa output

        val sizeBytes = File(inputPath).let { if (it.isFile) it.length() else 0L }
        var durationMs = 0L
        var width = 0
        var height = 0
        var fps = 0.0
        var videoCodec = "unknown"
        var audioCodec: String? = null
        var colorRange: String? = null
        var hasAlpha = false

        for (line in stderrText.lineSequence()) {
            val trimmed = line.trim()
            when {
                trimmed.startsWith("Duration:") -> {
                    val timeStr = trimmed.removePrefix("Duration:").substringBefore(',').trim()
                    durationMs = parseDurationMs(timeStr)
                }

                trimmed.contains("Video:") && width == 0 && !trimmed.contains("(attached pic)") -> {
                    val afterVideo = trimmed.substringAfter("Video:")
                    val parts = afterVideo.split(',').map { it.trim() }
                    parts.firstOrNull()?.let { first ->
                        videoCodec = first.split(Regex("\\s+")).firstOrNull()?.takeIf { it.isNotEmpty() } ?: "unknown"
                    }
                    var tbrFallback = 0.0
                    for (part in parts) {
                        if (width == 0) {
                            parseResolution(part)?.let { (w, h) ->
                                width = w
                                height = h
                            }
                        }
                        if (fps == 0.0) {
                            when {
                                part.endsWith(" fps") -> part.removeSuffix(" fps").trim().toDoubleOrNull()?.let { fps = it }
                                part.endsWith(" tbr") -> part.removeSuffix(" tbr").trim().toDoubleOrNull()?.let { tbrFallback = it }
                            }
                        }
                        if (colorRange == null) {
                            when {
                                part.contains("(tv") || part == "tv" -> colorRange = "tv"
                                part.contains("(pc") || part == "pc" -> colorRange = "pc"
                            }
                        }
                        if (!hasAlpha && pixFmtHasAlpha(part)) {
                            hasAlpha = true
                        }
                    }
                    if (fps == 0.0 && tbrFallback > 0.0) {
                        fps = tbrFallback
                    }
                }

                trimmed.contains("Audio:") && audioCodec == null -> {
                    val afterAudio = trimmed.substringAfter("Audio:")
                    audioCodec = afterAudio
                        .substringBefore(',')
                        .trim()
                        .split(Regex("\\s+"))
                        .firstOrNull()
                        ?.takeIf { it.isNotEmpty() }
                }
            }
        }

        return AeroshiResult.Ok(
            MediaProbe(
                durationMs = durationMs,
                width = width,
                height = height,
                fps = fps,
                videoCodec = videoCodec,
                audioCodec = audioCodec,
                colorRange = colorRange,
                sizeBytes = sizeBytes,
                hasAlpha = hasAlpha,
            ),
        )
    }

    fun runCompression(
        ffmpegPath: String,
        passes: List<FfmpegPass>,
        request: JobRequest,
        onProgress: (ProgressEvent) -> Unit = {},
    ): AeroshiResult<String> {
        cancelled.set(false)
        val totalMs = request.durationMs ?: 0L
        val isMultiPass = passes.size > 1
        val isHeicJob = AeroshiCommand.isImageMode(request.preset.jobMode) &&
            ImageCodec.parse(request.preset.imageCodec).getOrNull() == ImageCodec.HEIC

        if (isHeicJob) {
            if (request.tempDir.isBlank()) {
                return AeroshiResult.Err(
                    AeroshiError("ERR_INVALID_CONFIG", "temp_dir kosong untuk encoding HEIC."),
                )
            }
            val dir = File(request.tempDir)
            if (!dir.exists() && !dir.mkdirs()) {
                return AeroshiResult.Err(
                    AeroshiError("ERR_INVALID_CONFIG", "Gagal membuat temp_dir: ${request.tempDir}"),
                )
            }
            cleanupHeicTemps(request.tempDir)
        } else if (isMultiPass && request.tempDir.isNotBlank()) {
            runCatching { File(request.tempDir).mkdirs() }
        }

        try {
            for ((passIdx, pass) in passes.withIndex()) {
                val isLastPass = passIdx + 1 == passes.size
                if (cancelled.get()) {
                    return AeroshiResult.Err(AeroshiError("STATUS_CANCELLED"))
                }

                val cmd = ArrayList<String>(pass.args.size + 1).apply {
                    add(ffmpegPath)
                    addAll(pass.args)
                }

                val process = try {
                    ProcessBuilder(cmd).start()
                } catch (e: Exception) {
                    return AeroshiResult.Err(AeroshiError("ERR_FFMPEG_SPAWN", e.message))
                }

                runCatching { process.outputStream.close() }

                val stderrTailLines = ArrayDeque<String>(25)
                val stderrThread = Thread {
                    try {
                        BufferedReader(InputStreamReader(process.errorStream, Charsets.UTF_8)).useLines { seq ->
                            for (line in seq) {
                                if (stderrTailLines.size >= 25) stderrTailLines.removeFirst()
                                stderrTailLines.addLast(line)
                            }
                        }
                    } catch (_: Exception) {
                    }
                }.apply { start() }

                val abortedEarly = synchronized(processLock) {
                    if (cancelled.get()) {
                        process.destroyForcibly()
                        true
                    } else {
                        activeProcess = process
                        false
                    }
                }
                if (abortedEarly) {
                    runCatching { process.waitFor() }
                    stderrThread.join()
                    deleteQuietly(request.outputPath)
                    return AeroshiResult.Err(AeroshiError("STATUS_CANCELLED"))
                }

                var current = ProgressEvent(stage = pass.stage)
                var sentEnd = false

                try {
                    BufferedReader(InputStreamReader(process.inputStream, Charsets.UTF_8)).useLines { seq ->
                        for (line in seq) {
                            val eq = line.indexOf('=')
                            if (eq < 0) continue
                            val key = line.substring(0, eq).trim()
                            val value = line.substring(eq + 1).trim()
                            when (key) {
                                "frame" -> value.toLongOrNull()?.let { current = current.copy(frame = it) }
                                "fps" -> value.toDoubleOrNull()?.let { current = current.copy(fps = it) }
                                "total_size" -> value.toLongOrNull()?.let { current = current.copy(sizeBytes = it) }
                                "out_time_us", "out_time_ms" -> {
                                    value.toLongOrNull()?.takeIf { it >= 0L }?.let { us ->
                                        val timeMs = us / 1_000L
                                        val pct = if (totalMs > 0L) {
                                            ((timeMs.toDouble() / totalMs.toDouble()) * 100.0).coerceIn(0.0, 99.9)
                                        } else {
                                            current.percent
                                        }
                                        current = current.copy(timeMs = timeMs, percent = pct)
                                    }
                                }
                                "speed" -> current = current.copy(speed = value)
                                "progress" -> {
                                    if (value == "end") {
                                        if (isHeicJob && isLastPass) {
                                            // Tahan di 99% sampai muxing .heic selesai
                                            current = current.copy(stage = "finalizing", percent = 99.0)
                                        } else {
                                            current = current.copy(
                                                stage = if (isLastPass) "finalizing" else current.stage,
                                                percent = 100.0,
                                            )
                                            sentEnd = true
                                        }
                                    }
                                    onProgress(current)
                                }
                            }
                        }
                    }
                } catch (_: Exception) {
                }

                val exitCode = try {
                    process.waitFor()
                } catch (_: InterruptedException) {
                    process.destroyForcibly()
                    Thread.currentThread().interrupt()
                    null
                } finally {
                    synchronized(processLock) {
                        if (activeProcess === process) activeProcess = null
                    }
                }

                stderrThread.join()
                val stderrTail = stderrTailLines.joinToString("\n")

                if (cancelled.get()) {
                    deleteQuietly(request.outputPath)
                    return AeroshiResult.Err(AeroshiError("STATUS_CANCELLED"))
                }

                when {
                    exitCode == 0 -> {
                        if (isHeicJob && isLastPass) {
                            val dir = File(request.tempDir)
                            val colorPath = File(dir, HeicMuxer.HEIC_COLOR_TEMP_NAME)
                            val alphaPath = File(dir, HeicMuxer.HEIC_ALPHA_TEMP_NAME)
                            val effectiveKeepAlpha = request.preset.photoAdvanced
                                ?.effectiveKeepAlpha(request.preset.imageKeepAlpha)
                                ?: request.preset.imageKeepAlpha
                            val expectAlpha = effectiveKeepAlpha && (request.inputHasAlpha == true)
                            val alphaOpt = if (expectAlpha) alphaPath else null

                            HeicMuxer.muxHeicFiles(colorPath, alphaOpt, File(request.outputPath))
                                .getOrElse { err ->
                                    deleteQuietly(request.outputPath)
                                    return AeroshiResult.Err(
                                        AeroshiError("ERR_FFMPEG_FAILED", err.message),
                                    )
                                }

                            if (cancelled.get()) {
                                deleteQuietly(request.outputPath)
                                return AeroshiResult.Err(AeroshiError("STATUS_CANCELLED"))
                            }

                            val finalSize = File(request.outputPath).let { if (it.isFile) it.length() else 0L }
                            current = current.copy(
                                stage = "finalizing",
                                percent = 100.0,
                                sizeBytes = finalSize,
                            )
                            onProgress(current)
                            sentEnd = true
                        }

                        if (!sentEnd) {
                            val finalSize = if (isLastPass) {
                                File(request.outputPath).let { if (it.isFile) it.length() else current.sizeBytes }
                            } else {
                                current.sizeBytes
                            }
                            current = current.copy(
                                stage = if (isLastPass) "finalizing" else current.stage,
                                percent = 100.0,
                                sizeBytes = finalSize,
                            )
                            onProgress(current)
                        }
                    }

                    exitCode != null -> {
                        deleteQuietly(request.outputPath)
                        val detail = if (stderrTail.isEmpty()) {
                            "FFmpeg exit code: $exitCode"
                        } else {
                            "FFmpeg exit code: $exitCode\n$stderrTail"
                        }
                        return AeroshiResult.Err(AeroshiError("ERR_FFMPEG_FAILED", detail))
                    }

                    else -> {
                        deleteQuietly(request.outputPath)
                        return AeroshiResult.Err(
                            AeroshiError("ERR_FFMPEG_FAILED", "Proses FFmpeg berhenti tanpa status."),
                        )
                    }
                }
            }

            return AeroshiResult.Ok(request.outputPath)
        } finally {
            if (isMultiPass) cleanupTwoPassLogs(request.tempDir)
            if (isHeicJob) cleanupHeicTemps(request.tempDir)
        }
    }

    private fun cleanupTwoPassLogs(tempDir: String) {
        if (tempDir.isBlank()) return
        File(tempDir).listFiles()?.forEach { file ->
            if (file.name.startsWith("aeroshi_2pass")) {
                runCatching { file.delete() }
            }
        }
    }

    private fun cleanupHeicTemps(tempDir: String) {
        if (tempDir.isBlank()) return
        val dir = File(tempDir)
        runCatching { File(dir, HeicMuxer.HEIC_COLOR_TEMP_NAME).delete() }
        runCatching { File(dir, HeicMuxer.HEIC_ALPHA_TEMP_NAME).delete() }
    }

    private fun deleteQuietly(path: String) {
        runCatching { File(path).delete() }
    }

    private fun drainStream(stream: InputStream) {
        try {
            val buf = ByteArray(4096)
            while (stream.read(buf) != -1) {
                // discard
            }
        } catch (_: Exception) {
        } finally {
            runCatching { stream.close() }
        }
    }

    private fun parseDurationMs(raw: String): Long {
        val parts = raw.split(':')
        if (parts.size != 3) return 0L
        val h = parts[0].trim().toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
        val m = parts[1].trim().toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
        val sec = parts[2].trim().toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
        return ((h * 3600.0 + m * 60.0 + sec) * 1000.0).toLong()
    }

    private fun parseResolution(token: String): Pair<Int, Int>? {
        val clean = token.trim().substringBefore(' ').substringBefore('\t')
        val xIdx = clean.indexOf('x')
        if (xIdx <= 0 || xIdx == clean.lastIndex) return null
        val w = clean.substring(0, xIdx).toIntOrNull() ?: return null
        val h = clean.substring(xIdx + 1).toIntOrNull() ?: return null
        return if (w > 0 && h > 0) w to h else null
    }

    private fun pixFmtHasAlpha(token: String): Boolean {
        val base = token.substringBefore('(').trim().lowercase(Locale.ROOT)
        return base in ALPHA_PIX_FMTS || ALPHA_PIX_PREFIXES.any { base.startsWith(it) }
    }
}
