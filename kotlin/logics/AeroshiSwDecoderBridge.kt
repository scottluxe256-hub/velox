package com.scott.aeroshi.logics

import android.view.Surface

object AeroshiSwDecoderBridge {
    init {
        System.loadLibrary("aeroshiswdec")
    }

    external fun nativeStart(path: String, surface: Surface)
    external fun nativeSeekMs(ms: Long)
    external fun nativeStop()
}
