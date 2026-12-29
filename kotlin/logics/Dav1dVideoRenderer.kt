package com.scott.aeroshi.logics

import android.os.Handler
import android.view.Surface
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.Format
import androidx.media3.common.MimeTypes
import androidx.media3.common.util.UnstableApi
import androidx.media3.decoder.DecoderInputBuffer
import androidx.media3.exoplayer.BaseRenderer
import androidx.media3.exoplayer.RendererCapabilities
import androidx.media3.exoplayer.video.VideoRendererEventListener

@OptIn(UnstableApi::class)
class Dav1dVideoRenderer(
    private val eventHandler: Handler,
    private val eventListener: VideoRendererEventListener,
) : BaseRenderer(C.TRACK_TYPE_VIDEO) {

    private var decoder: Dav1dDecoder? = null
    private var outputSurface: Surface? = null
    private val inputBuffer = DecoderInputBuffer(DecoderInputBuffer.BUFFER_REPLACEMENT_MODE_DIRECT)
    private var isEnded = false

    override fun getName(): String = "Dav1dVideoRenderer"

    override fun supportsFormat(format: Format): Int {
        return if (MimeTypes.VIDEO_AV1.equals(format.sampleMimeType, ignoreCase = true)) {
            RendererCapabilities.create(C.FORMAT_HANDLED)
        } else {
            RendererCapabilities.create(C.FORMAT_UNSUPPORTED_TYPE)
        }
    }

    override fun onEnabled(joining: Boolean, mayRenderStartOfStream: Boolean) {
        if (decoder == null) {
            val threads = Runtime.getRuntime().availableProcessors().coerceIn(2, 8)
            decoder = Dav1dDecoder(threads = threads)
        }
        isEnded = false
    }

    override fun onPositionReset(
        positionUs: Long,
        joining: Boolean,
        sampleStreamIsResetToKeyFrame: Boolean,
    ) {
        decoder?.flush()
        isEnded = false
    }

    override fun onDisabled() {
        decoder?.release()
        decoder = null
    }

    override fun handleMessage(messageType: Int, message: Any?) {
        if (messageType == MSG_SET_VIDEO_OUTPUT) {
            outputSurface = message as? Surface
        } else {
            super.handleMessage(messageType, message)
        }
    }

    override fun render(positionUs: Long, elapsedRealtimeUs: Long) {
        val dec = decoder ?: return
        val surface = outputSurface

        if (!isEnded) {
            inputBuffer.clear()
            val result = readSource(formatHolder, inputBuffer, 0)
            if (result == C.RESULT_BUFFER_READ) {
                if (inputBuffer.isEndOfStream) {
                    isEnded = true
                } else {
                    inputBuffer.data?.let { buf ->
                        dec.decode(buf, buf.remaining(), inputBuffer.timeUs)
                    }
                }
            }
        }

        if (surface != null && surface.isValid) {
            dec.renderFrame(surface)
        }
    }

    override fun isEnded(): Boolean = isEnded

    override fun isReady(): Boolean = decoder?.isReady == true
}
