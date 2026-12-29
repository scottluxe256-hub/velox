package com.scott.aeroshi.logics

import android.view.Surface
import java.nio.ByteBuffer

class Dav1dDecoder(threads: Int = 4) {
    private var nativeHandle: Long = 0L

    init {
        System.loadLibrary("dav1d")
        System.loadLibrary("dav1dJNI")
        nativeHandle = nativeInit(threads)
    }

    val isReady: Boolean get() = nativeHandle != 0L

    fun decode(buffer: ByteBuffer, size: Int, timestampUs: Long = 0L): Int {
        if (nativeHandle == 0L) return -1
        return nativeDecode(nativeHandle, buffer, size, timestampUs)
    }

    fun renderFrame(surface: Surface): Int {
        if (nativeHandle == 0L) return 0
        return nativeRenderFrame(nativeHandle, surface)
    }

    fun flush() {
        if (nativeHandle != 0L) nativeFlush(nativeHandle)
    }

    fun release() {
        if (nativeHandle != 0L) {
            nativeClose(nativeHandle)
            nativeHandle = 0L
        }
    }

    private external fun nativeInit(threads: Int): Long
    private external fun nativeClose(handle: Long)
    private external fun nativeDecode(handle: Long, inputBuffer: ByteBuffer, size: Int, timestampUs: Long): Int
    private external fun nativeRenderFrame(handle: Long, surface: Surface): Int
    private external fun nativeFlush(handle: Long): Int
}
