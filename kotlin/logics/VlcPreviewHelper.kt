package com.scott.aeroshi.logics

import android.content.Context
import android.net.Uri
import org.videolan.libvlc.LibVLC
import org.videolan.libvlc.Media
import org.videolan.libvlc.MediaPlayer
import org.videolan.libvlc.util.VLCVideoLayout
import java.io.File

class VlcPreviewHelper private constructor(
    private val libVlc: LibVLC,
    val mediaPlayer: MediaPlayer,
) {
    private var released = false

    companion object {
        fun create(context: Context, file: File): Result<VlcPreviewHelper> = runCatching {
            val libVlc = LibVLC(context.applicationContext, arrayListOf("--avcodec-threads=0"))
            val mediaPlayer = MediaPlayer(libVlc)
            val media = Media(libVlc, Uri.fromFile(file)).apply {
                setHWDecoderEnabled(true, false)
            }
            mediaPlayer.media = media
            media.release()
            VlcPreviewHelper(libVlc, mediaPlayer)
        }
    }

    fun attachView(layout: VLCVideoLayout) {
        if (released) return
        try { mediaPlayer.attachViews(layout, null, false, false) } catch (_: Throwable) {}
    }

    fun play() {
        if (released) return
        try { mediaPlayer.play() } catch (_: Throwable) {}
    }

    fun pause() {
        if (released) return
        try { mediaPlayer.pause() } catch (_: Throwable) {}
    }

    fun isPlaying(): Boolean = if (released) false else try { mediaPlayer.isPlaying } catch (_: Throwable) { false }

    fun getPositionMs(): Long = if (released) 0L else try { mediaPlayer.time.coerceAtLeast(0L) } catch (_: Throwable) { 0L }

    fun getDurationMs(): Long = if (released) 0L else try { mediaPlayer.length.coerceAtLeast(0L) } catch (_: Throwable) { 0L }

    fun seekTo(ms: Long) {
        if (released) return
        try { mediaPlayer.time = ms.coerceAtLeast(0L) } catch (_: Throwable) {}
    }

    fun setRate(rate: Float) {
        if (released) return
        try { mediaPlayer.rate = rate } catch (_: Throwable) {}
    }

    fun release() {
        if (released) return
        released = true
        try {
            mediaPlayer.stop()
            mediaPlayer.detachViews()
            mediaPlayer.release()
        } catch (_: Throwable) {}
        try { libVlc.release() } catch (_: Throwable) {}
    }
}
