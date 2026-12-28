package com.scott.aeroshi.logics

import android.view.Surface

object AeroshiSwDecoderBridge {
    init {
        try { System.loadLibrary("avutil") } catch (_: Throwable) {}
        try { System.loadLibrary("swresample") } catch (_: Throwable) {}
        try { System.loadLibrary("swscale") } catch (_: Throwable) {}
        try { System.loadLibrary("avcodec") } catch (_: Throwable) {}
        try { System.loadLibrary("avformat") } catch (_: Throwable) {}
        System.loadLibrary("aeroshiswdec")
    }

    external fun nativeStart(path: String, surface: Surface): String
    external fun nativeResize(width: Int, height: Int)
    external fun nativeSeekMs(ms: Long)
    external fun nativeSetPaused(paused: Boolean)
    external fun nativeGetPositionMs(): Long
    external fun nativeSyncClockMs(ms: Long) // <-- tambahin ini
    external fun nativeStop()
}
