package com.scott.aeroshi.logics

import android.util.Log
import com.scott.aeroshi.presets.HeicMuxer
import com.scott.aeroshi.presets.ImageCodec
import java.io.BufferedReader
import java.io.File
import java.io.InputStreamReader
import java.util.Locale
import java.util.concurrent.atomic.AtomicBoolean

private const val RUNNER_TAG = "AeroshiCore"

object AeroshiRunner {
    private val ALPHA_PIX_FMTS = setOf("ya8", "ya16be", "ya16le", "pal8", "graya")
    private val ALPHA_PIX_PREFIXES = listOf("yuva", "rgba", "bgra", "argb", "abgr", "gbrap")

    private val lock = Any()
    @Volatile private var activeProcess: Process? = null
    private val cancelled = AtomicBoolean(false)

    fun cancel(): Boolean {
        cancelled.set(true)
        return synchronized(lock) { activeProcess }?.also { it.destroyForcibly() } != null
    }

    private fun inputExists(path: String): Boolean =
        path.startsWith("/proc/self/fd/") || File(path).isFile

    fun execute(ffmpegPath: String, request: JobRequest, onProgress: (ProgressEvent) -> Unit = {}): AeroshiResult<String> {
        if (!File(ffmpegPath).isFile) return err("ERR_FFMPEG_MISSING", ffmpegPath)
        if (!inputExists(request.inputPath)) return err("ERR_INPUT_MISSING", request.inputPath)

        val resolved = if (AeroshiCommand.isImageMode(request.preset.jobMode) && request.inputHasAlpha == null) {
            (probeVideo(ffmpegPath, request.inputPath) as? AeroshiResult.Ok)?.let {
                request.copy(inputHasAlpha = it.value.hasAlpha)
            } ?: request
        } else request

        val passes = when (val built = AeroshiCommand.buildPasses(resolved)) {
            is AeroshiResult.Ok -> built.value
            is AeroshiResult.Err -> {
                Log.e(RUNNER_TAG, "buildPasses gagal: ${built.error.code} (${built.error.detail})")
                return built
            }
        }
        val firstAttempt = runCompression(ffmpegPath, passes, resolved, onProgress)

        // Fallback otomatis ke CPU decoder bila HW decoder (av1/vp9/h264/h265) gagal atau 0 frame
        if (firstAttempt is AeroshiResult.Err &&
            firstAttempt.error.code == "ERR_FFMPEG_FAILED" &&
            !resolved.hwDecoderCodec.isNullOrBlank()
        ) {
            Log.w(RUNNER_TAG, "HW decoder '${resolved.hwDecoderCodec}' gagal, fallback ke CPU decoder...")
            val cpuRequest = resolved.copy(hwDecoderCodec = null)
            val cpuPasses = when (val built = AeroshiCommand.buildPasses(cpuRequest)) {
                is AeroshiResult.Ok -> built.value
                is AeroshiResult.Err -> return firstAttempt
            }
            return runCompression(ffmpegPath, cpuPasses, cpuRequest, onProgress)
        }
        return firstAttempt
    }

    fun probeVideo(ffmpegPath: String, inputPath: String): AeroshiResult<MediaProbe> {
        if (!File(ffmpegPath).isFile) return err("ERR_FFMPEG_MISSING", ffmpegPath)
        if (!inputExists(inputPath)) return err("ERR_INPUT_MISSING", inputPath)

val proc = runCatching { ProcessBuilder(ffmpegPath, "-nostdin", "-hide_banner", "-i", inputPath).start() }
    .getOrElse { return err("ERR_FFMPEG_SPAWN", it.message) }

try {
    proc.outputStream.close()
} catch (_: Exception) {}

val stdoutThread = Thread {
    try {
        val buf = ByteArray(8192)
        proc.inputStream.use { stream ->
            while (stream.read(buf) != -1) {
                // drain stdout
            }
        }
    } catch (_: Exception) {}
}.apply { start() }

val stderr = runCatching {
    proc.errorStream.bufferedReader(Charsets.UTF_8).use { it.readText() }
}.getOrDefault("")

stdoutThread.join()

try {
    proc.waitFor()
} catch (_: InterruptedException) {
    Thread.currentThread().interrupt()
}
            
        var durationMs = 0L; var width = 0; var height = 0; var fps = 0.0; var tbr = 0.0
        var videoCodec = "unknown"; var audioCodec: String? = null; var colorRange: String? = null; var hasAlpha = false

        for (raw in stderr.lineSequence()) {
            val line = raw.trim()
            when {
                line.startsWith("Duration:") -> durationMs = parseDurationMs(line.removePrefix("Duration:").substringBefore(',').trim())
                line.contains("Video:") && width == 0 && !line.contains("(attached pic)") -> {
                    val parts = line.substringAfter("Video:").split(',').map { it.trim() }
                    parts.firstOrNull()?.split(Regex("\\s+"))?.firstOrNull()?.takeIf { it.isNotEmpty() }?.let { videoCodec = it }
                    for (p in parts) {
                        if (width == 0) parseResolution(p)?.let { (w, h) -> width = w; height = h }
                        if (fps == 0.0) when {
                            p.endsWith(" fps") -> p.removeSuffix(" fps").trim().toDoubleOrNull()?.let { fps = it }
                            p.endsWith(" tbr") -> p.removeSuffix(" tbr").trim().toDoubleOrNull()?.let { tbr = it }
                        }
                        if (colorRange == null) when {
                            p.contains("(tv") || p == "tv" -> colorRange = "tv"
                            p.contains("(pc") || p == "pc" -> colorRange = "pc"
                        }
                        if (!hasAlpha && pixFmtHasAlpha(p)) hasAlpha = true
                    }
                    if (fps == 0.0 && tbr > 0.0) fps = tbr
                }
                line.contains("Audio:") && audioCodec == null -> {
                    audioCodec = line.substringAfter("Audio:").substringBefore(',').trim().split(Regex("\\s+")).firstOrNull()?.takeIf { it.isNotEmpty() }
                }
            }
        }
        val sizeBytes = File(inputPath).let { if (it.isFile) it.length() else 0L }
        return AeroshiResult.Ok(MediaProbe(durationMs, width, height, fps, videoCodec, audioCodec, colorRange, sizeBytes, hasAlpha))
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
        val isHeic = AeroshiCommand.isImageMode(request.preset.jobMode) &&
            ImageCodec.parse(request.preset.imageCodec).getOrNull() == ImageCodec.HEIC

        if (isHeic) {
            if (request.tempDir.isBlank()) return err("ERR_INVALID_CONFIG", "temp_dir kosong untuk HEIC.")
            val dir = File(request.tempDir)
            if (!dir.exists() && !dir.mkdirs()) return err("ERR_INVALID_CONFIG", "Gagal membuat temp_dir: ${request.tempDir}")
            cleanupHeicTemps(request.tempDir)
} else if (isMultiPass && request.tempDir.isNotBlank()) {
    try {
        File(request.tempDir).mkdirs()
    } catch (_: Exception) {}
}

try {
    for ((idx, pass) in passes.withIndex()) {
                val isLast = idx + 1 == passes.size
                if (cancelled.get()) return err("STATUS_CANCELLED")

val proc = runCatching { ProcessBuilder(listOf(ffmpegPath) + pass.args).start() }
    .getOrElse { return err("ERR_FFMPEG_SPAWN", it.message) }

try {
    proc.outputStream.close()
} catch (_: Exception) {}

val tail = ArrayDeque<String>(25)
val stderrThread = Thread {
    try {
        BufferedReader(InputStreamReader(proc.errorStream, Charsets.UTF_8)).useLines { lines ->
            lines.forEach {
                if (tail.size >= 25) tail.removeFirst()
                tail.addLast(it)
            }
        }
    } catch (_: Exception) {}
}.apply { start() }
      
                val aborted = synchronized(lock) {
                    if (cancelled.get()) { proc.destroyForcibly(); true } else { activeProcess = proc; false }
                }
if (aborted) {
    try {
        proc.waitFor()
    } catch (_: InterruptedException) {
        Thread.currentThread().interrupt()
    }
    stderrThread.join()
    deleteQuietly(request.outputPath)
                    return err("STATUS_CANCELLED")
                }

var cur = ProgressEvent(stage = pass.stage)
var sentEnd = false

try {
    BufferedReader(InputStreamReader(proc.inputStream, Charsets.UTF_8)).useLines { lines ->
                        for (line in lines) {
                            val eq = line.indexOf('='); if (eq < 0) continue
                            val k = line.substring(0, eq).trim(); val v = line.substring(eq + 1).trim()
                            when (k) {
                                "frame" -> v.toLongOrNull()?.let { cur = cur.copy(frame = it) }
                                "fps" -> v.toDoubleOrNull()?.let { cur = cur.copy(fps = it) }
                                "total_size" -> v.toLongOrNull()?.let { cur = cur.copy(sizeBytes = it) }
                                "out_time_us", "out_time_ms" -> v.toLongOrNull()?.takeIf { it >= 0L }?.let { us ->
                                    val ms = us / 1_000L
                                    val pct = if (totalMs > 0L) ((ms.toDouble() / totalMs) * 100.0).coerceIn(0.0, 99.9) else cur.percent
                                    cur = cur.copy(timeMs = ms, percent = pct)
                                }
                                "speed" -> cur = cur.copy(speed = v)
                                "progress" -> {
                                    if (v == "end") {
                                        if (isHeic && isLast) cur = cur.copy(stage = "finalizing", percent = 99.0)
                                        else { cur = cur.copy(stage = if (isLast) "finalizing" else cur.stage, percent = 100.0); sentEnd = true }
                                    }
                                    onProgress(cur)
                                }
                            }
                        }
                    }
                } catch (_: Exception) {}

                val exitCode = try {
                    proc.waitFor()
                } catch (_: InterruptedException) {
                    proc.destroyForcibly(); Thread.currentThread().interrupt(); null
                } finally {
                    synchronized(lock) { if (activeProcess === proc) activeProcess = null }
                }
                stderrThread.join()

                if (cancelled.get()) { deleteQuietly(request.outputPath); return err("STATUS_CANCELLED") }
                if (exitCode != 0) {
                    deleteQuietly(request.outputPath)
                    val msg = if (exitCode == null) "Proses FFmpeg berhenti tanpa status."
                    else if (tail.isEmpty()) "FFmpeg exit code: $exitCode"
                    else "FFmpeg exit code: $exitCode\n${tail.joinToString("\n")}"
                    return err("ERR_FFMPEG_FAILED", msg)
                }

                if (isHeic && isLast) {
                    val dir = File(request.tempDir)
                    val keepAlpha = request.preset.photoAdvanced?.effectiveKeepAlpha(request.preset.imageKeepAlpha)
                        ?: request.preset.imageKeepAlpha
                    val alphaFile = if (keepAlpha && request.inputHasAlpha == true) File(dir, HeicMuxer.HEIC_ALPHA_TEMP_NAME) else null
                    HeicMuxer.muxHeicFiles(File(dir, HeicMuxer.HEIC_COLOR_TEMP_NAME), alphaFile, File(request.outputPath))
                        .getOrElse { deleteQuietly(request.outputPath); return err("ERR_FFMPEG_FAILED", it.message) }
                    if (cancelled.get()) { deleteQuietly(request.outputPath); return err("STATUS_CANCELLED") }
                }

                if (!sentEnd) {
                    val finalSize = if (isLast) File(request.outputPath).let { if (it.isFile) it.length() else cur.sizeBytes } else cur.sizeBytes
                    cur = cur.copy(stage = if (isLast) "finalizing" else cur.stage, percent = 100.0, sizeBytes = finalSize)
                    onProgress(cur)
                }
            }
            return AeroshiResult.Ok(request.outputPath)
        } finally {
            if (isMultiPass) cleanupTwoPassLogs(request.tempDir)
            if (isMultiPass) cleanupHwPadTemps(request.tempDir)
            if (isHeic) cleanupHeicTemps(request.tempDir)
        }
    }

private fun err(code: String, detail: String? = null) = AeroshiResult.Err(AeroshiError(code, detail))

private fun deleteQuietly(path: String) {
    try {
        File(path).delete()
    } catch (_: Exception) {}
}

private fun deleteQuietly(file: File) {
    try {
        file.delete()
    } catch (_: Exception) {}
}

private fun cleanupTwoPassLogs(tempDir: String) {
    if (tempDir.isBlank()) return
    File(tempDir).listFiles()?.forEach {
        if (it.name.startsWith("aeroshi_2pass")) deleteQuietly(it)
    }
}

private fun cleanupHwPadTemps(tempDir: String) {
    if (tempDir.isBlank()) return
    File(tempDir).listFiles()?.forEach {
        if (it.name.startsWith("aeroshi_hw_pad_")) deleteQuietly(it)
    }
}

private fun cleanupHeicTemps(tempDir: String) {
    if (tempDir.isBlank()) return
    val dir = File(tempDir)
    deleteQuietly(File(dir, HeicMuxer.HEIC_COLOR_TEMP_NAME))
    deleteQuietly(File(dir, HeicMuxer.HEIC_ALPHA_TEMP_NAME))
}

    private fun parseDurationMs(raw: String): Long {
        val p = raw.split(':'); if (p.size != 3) return 0L
        fun num(s: String) = s.trim().toDoubleOrNull()?.takeIf { it.isFinite() && it >= 0.0 } ?: 0.0
        return ((num(p[0]) * 3600.0 + num(p[1]) * 60.0 + num(p[2])) * 1000.0).toLong()
    }

    private fun parseResolution(token: String): Pair<Int, Int>? {
        val clean = token.trim().substringBefore(' ').substringBefore('\t')
        val x = clean.indexOf('x'); if (x <= 0 || x == clean.lastIndex) return null
        val w = clean.substring(0, x).toIntOrNull() ?: return null
        val h = clean.substring(x + 1).toIntOrNull() ?: return null
        return if (w > 0 && h > 0) w to h else null
    }

    private fun pixFmtHasAlpha(token: String): Boolean {
        val base = token.substringBefore('(').trim().lowercase(Locale.ROOT)
        return base in ALPHA_PIX_FMTS || ALPHA_PIX_PREFIXES.any { base.startsWith(it) }
    }
}
