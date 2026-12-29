#include <jni.h>
#include <android/log.h>
#include <dav1d/dav1d.h>
#include <cstring>

#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, "Dav1dJNI", __VA_ARGS__)

static void free_dummy(const uint8_t* /*buf*/, void* /*cookie*/) {}

extern "C" {

JNIEXPORT jlong JNICALL
Java_com_scott_aeroshi_logics_Dav1dDecoder_nativeInit(JNIEnv* /*env*/, jobject /*thiz*/, jint threads) {
    Dav1dSettings settings;
    dav1d_default_settings(&settings);
    settings.n_threads = (threads > 0) ? threads : 4;
    settings.max_frame_delay = 1;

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
    JNIEnv* env, jobject /*thiz*/, jlong handle, jobject inputBuffer, jint size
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
    return dav1d_send_data(ctx, &data);
}

JNIEXPORT jint JNICALL
Java_com_scott_aeroshi_logics_Dav1dDecoder_nativeFlush(JNIEnv* /*env*/, jobject /*thiz*/, jlong handle) {
    if (!handle) return 0;
    auto* ctx = reinterpret_cast<Dav1dContext*>(handle);
    dav1d_flush(ctx);
    return 0;
}

} // extern "C"
