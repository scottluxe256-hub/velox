package com.scott.aeroshi.logics

import android.content.Context
import android.net.Uri
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout
import java.io.File

class VlcPreviewHelper(context: Context, file: File) {
    private val appContext = context.applicationContext
    private val libVlc: LibVLC = LibVLC(
        appContext,
        arrayListOf(
            "--no-drop-late-frames",
            "--no-skip-frames",
            "--avcodec-threads=0",
        ),
    )
    val mediaPlayer: MediaPlayer = MediaPlayer(libVlc)

    init {
        val media = Media(libVlc, Uri.fromFile(file)).apply {
            setHWDecoderEnabled(true, false) // HW dulu, otomatis fallback CPU kalau nolak
        }
        mediaPlayer.media = media
        media.release()
    }

    fun attachView(layout: VLCVideoLayout) {
        mediaPlayer.attachViews(layout, null, false, false)
    }

    fun detachView() {
        try { mediaPlayer.detachViews() } catch (_: Throwable) {}
    }

    fun play() {
        try { mediaPlayer.play() } catch (_: Throwable) {}
    }

    fun pause() {
        try { mediaPlayer.pause() } catch (_: Throwable) {}
    }

    fun isPlaying(): Boolean = try { mediaPlayer.isPlaying } catch (_: Throwable) { false }

    fun getPositionMs(): Long = try { mediaPlayer.time.coerceAtLeast(0L) } catch (_: Throwable) { 0L }

    fun getDurationMs(): Long = try { mediaPlayer.length.coerceAtLeast(0L) } catch (_: Throwable) { 0L }

    fun seekTo(ms: Long) {
        try { mediaPlayer.time = ms.coerceAtLeast(0L) } catch (_: Throwable) {}
    }

    fun setRate(rate: Float) {
        try { mediaPlayer.rate = rate } catch (_: Throwable) {}
    }

    fun release() {
        try {
            mediaPlayer.stop()
            mediaPlayer.detachViews()
            mediaPlayer.release()
        } catch (_: Throwable) {}
        try { libVlc.release() } catch (_: Throwable) {}
    }
}
