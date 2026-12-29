#include <jni.h>
#include <android/log.h>
#include <android/native_window.h>
#include <android/native_window_jni.h>
#include <dav1d/dav1d.h>
#include <cstring>
#include <algorithm>

#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, "Dav1dJNI", __VA_ARGS__)

static void free_dummy(const uint8_t* /*buf*/, void* /*cookie*/) {}

static inline uint8_t clamp_u8(int v) {
    return static_cast<uint8_t>(std::max(0, std::min(255, v)));
}

static void render_yuv420_to_rgba(
    const Dav1dPicture* pic,
    ANativeWindow_Buffer* buf
) {
    const int w = pic->p.w;
    const int h = pic->p.h;
    const int bpc = pic->p.bpc; // 8 or 10
    const int shift = (bpc > 8) ? (bpc - 8) : 0;

    const auto* yPlane = static_cast<const uint8_t*>(pic->data[0]);
    const auto* uPlane = static_cast<const uint8_t*>(pic->data[1]);
    const auto* vPlane = static_cast<const uint8_t*>(pic->data[2]);
    const int yStride = static_cast<int>(pic->stride[0]);
    const int uvStride = static_cast<int>(pic->stride[1]);

    auto* dst = static_cast<uint8_t*>(buf->bits);
    const int dstStrideBytes = buf->stride * 4;

    for (int y = 0; y < h && y < buf->height; ++y) {
        uint8_t* outRow = dst + y * dstStrideBytes;
        const int uvY = y >> 1;

        for (int x = 0; x < w && x < buf->width; ++x) {
            const int uvX = x >> 1;
            int Y, U, V;

            if (bpc == 8) {
                Y = yPlane[y * yStride + x];
                U = uPlane[uvY * uvStride + uvX] - 128;
                V = vPlane[uvY * uvStride + uvX] - 128;
            } else {
                const auto* y16 = reinterpret_cast<const uint16_t*>(yPlane + y * yStride);
                const auto* u16 = reinterpret_cast<const uint16_t*>(uPlane + uvY * uvStride);
                const auto* v16 = reinterpret_cast<const uint16_t*>(vPlane + uvY * uvStride);
                Y = y16[x] >> shift;
                U = (u16[uvX] >> shift) - 128;
                V = (v16[uvX] >> shift) - 128;
            }

            // BT.709 fast integer approximation (no float overhead)
            const int c = Y - 16;
            const int r = (298 * c + 459 * V + 128) >> 8;
            const int g = (298 * c - 55 * U - 136 * V + 128) >> 8;
            const int b = (298 * c + 541 * U + 128) >> 8;

            outRow[x * 4 + 0] = clamp_u8(r);
            outRow[x * 4 + 1] = clamp_u8(g);
            outRow[x * 4 + 2] = clamp_u8(b);
            outRow[x * 4 + 3] = 255;
        }
    }
}

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_scott_aeroshi_logics_Dav1dDecoder_nativeInit(JNIEnv* /*env*/, jobject /*thiz*/, jint threads) {
    Dav1dSettings settings;
    dav1d_default_settings(&settings);
    settings.n_threads = (threads > 0) ? threads : 4;
    settings.max_frame_delay = 2; // paralel frame decoding biar 2K ngebut

    Dav1dContext* ctx = nullptr;
    if (dav1d_open(&ctx, &settings) < 0 || !ctx) {
        LOGE("dav1d_open failed");
        return 0;
    }
    return reinterpret_cast<jlong>(ctx);
}

JNIEXPORT void JNICALL
Java_com_scott_aeroshi_logics_Dav1dDecoder_nativeClose(JNIEnv* /*env*/, jobject /*thiz*/, jlong handle) {
    if (!handle) return;
    auto* ctx = reinterpret_cast<Dav1dContext*>(handle);
    dav1d_close(&ctx);
}

JNIEXPORT jint JNICALL
Java_com_scott_aeroshi_logics_Dav1dDecoder_nativeDecode(
    JNIEnv* env, jobject /*thiz*/, jlong handle, jobject inputBuffer, jint size, jlong timestampUs
) {
    if (!handle || !inputBuffer || size <= 0) return -1;
    auto* ctx = reinterpret_cast<Dav1dContext*>(handle);
    auto* dataPtr = static_cast<uint8_t*>(env->GetDirectBufferAddress(inputBuffer));
    if (!dataPtr) return -1;

    Dav1dData data;
    std::memset(&data, 0, sizeof(data));
    if (dav1d_data_wrap(&data, dataPtr, static_cast<size_t>(size), free_dummy, nullptr) < 0) {
        return -1;
    }
    data.m.timestamp = timestampUs;
    return dav1d_send_data(ctx, &data);
}

JNIEXPORT jint JNICALL
Java_com_scott_aeroshi_logics_Dav1dDecoder_nativeRenderFrame(
    JNIEnv* env, jobject /*thiz*/, jlong handle, jobject surface
) {
    if (!handle || !surface) return 0;
    auto* ctx = reinterpret_cast<Dav1dContext*>(handle);

    Dav1dPicture pic;
    std::memset(&pic, 0, sizeof(pic));
    int res = dav1d_get_picture(ctx, &pic);
    if (res < 0) {
        return (res == DAV1D_ERR(EAGAIN)) ? 0 : -1;
    }

    ANativeWindow* window = ANativeWindow_fromSurface(env, surface);
    if (window) {
        ANativeWindow_setBuffersGeometry(window, pic.p.w, pic.p.h, WINDOW_FORMAT_RGBA_8888);
        ANativeWindow_Buffer buf;
        if (ANativeWindow_lock(window, &buf, nullptr) == 0) {
            render_yuv420_to_rgba(&pic, &buf);
            ANativeWindow_unlockAndPost(window);
        }
        ANativeWindow_release(window);
    }

    dav1d_picture_unref(&pic);
    return 1; // 1 frame sukses dirender
}

JNIEXPORT jint JNICALL
Java_com_scott_aeroshi_logics_Dav1dDecoder_nativeFlush(JNIEnv* /*env*/, jobject /*thiz*/, jlong handle) {
    if (!handle) return 0;
    auto* ctx = reinterpret_cast<Dav1dContext*>(handle);
    dav1d_flush(ctx);
    return 0;
}

} // extern "C"
