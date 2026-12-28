#include <jni.h>
#include <android/native_window.h>
#include <android/native_window_jni.h>
#include <android/log.h>
#include <atomic>
#include <thread>
#include <string>
#include <chrono>
#include <cstring>

extern "C" {
#include <libavformat/avformat.h>
#include <libavcodec/avcodec.h>
#include <libswscale/swscale.h>
#include <libavutil/imgutils.h>
}

#define LOG_TAG "AeroshiSwDec"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {
std::atomic<bool> g_running{false};
std::atomic<int64_t> g_seek_target_ms{-1};
std::thread g_worker;
ANativeWindow* g_window = nullptr;

void stop_internal() {
    g_running.store(false);
    if (g_worker.joinable()) g_worker.join();
    if (g_window) {
        ANativeWindow_release(g_window);
        g_window = nullptr;
    }
}

void decode_loop(std::string path, ANativeWindow* win) {
    AVFormatContext* fmt_ctx = nullptr;
    if (avformat_open_input(&fmt_ctx, path.c_str(), nullptr, nullptr) < 0) {
        LOGE("Gagal buka input: %s", path.c_str());
        g_running.store(false);
        return;
    }
    if (avformat_find_stream_info(fmt_ctx, nullptr) < 0) {
        avformat_close_input(&fmt_ctx);
        g_running.store(false);
        return;
    }

    int video_stream_idx = -1;
    for (unsigned i = 0; i < fmt_ctx->nb_streams; ++i) {
        if (fmt_ctx->streams[i]->codecpar->codec_type == AVMEDIA_TYPE_VIDEO) {
            video_stream_idx = static_cast<int>(i);
            break;
        }
    }
    if (video_stream_idx < 0) {
        avformat_close_input(&fmt_ctx);
        g_running.store(false);
        return;
    }

    AVStream* st = fmt_ctx->streams[video_stream_idx];
    const AVCodec* codec = avcodec_find_decoder(st->codecpar->codec_id);
    if (!codec) {
        avformat_close_input(&fmt_ctx);
        g_running.store(false);
        return;
    }

    AVCodecContext* dec_ctx = avcodec_alloc_context3(codec);
    avcodec_parameters_to_context(dec_ctx, st->codecpar);
    dec_ctx->thread_count = 0; // auto multi-thread CPU
    if (avcodec_open2(dec_ctx, codec, nullptr) < 0) {
        avcodec_free_context(&dec_ctx);
        avformat_close_input(&fmt_ctx);
        g_running.store(false);
        return;
    }

    int w = dec_ctx->width;
    int h = dec_ctx->height;
    ANativeWindow_setBuffersGeometry(win, w, h, WINDOW_FORMAT_RGBA_8888);
    SwsContext* sws = nullptr;
    int sws_fmt = AV_PIX_FMT_NONE;

    AVPacket* pkt = av_packet_alloc();
    AVFrame* frame = av_frame_alloc();
    AVFrame* rgba = av_frame_alloc();
    int num_bytes = av_image_get_buffer_size(AV_PIX_FMT_RGBA, w, h, 1);
    uint8_t* rgba_buf = static_cast<uint8_t*>(av_malloc(num_bytes));
    av_image_fill_arrays(rgba->data, rgba->linesize, rgba_buf, AV_PIX_FMT_RGBA, w, h, 1);

    const double tb = av_q2d(st->time_base);
    auto start_wall = std::chrono::steady_clock::now();
    double start_pts = -1.0;

    while (g_running.load()) {
        int64_t seek_ms = g_seek_target_ms.exchange(-1);
        if (seek_ms >= 0) {
            int64_t ts = static_cast<int64_t>((seek_ms / 1000.0) / tb);
            av_seek_frame(fmt_ctx, video_stream_idx, ts, AVSEEK_FLAG_BACKWARD);
            avcodec_flush_buffers(dec_ctx);
            start_pts = -1.0;
        }

        if (av_read_frame(fmt_ctx, pkt) < 0) {
            // Loop balik ke awal
            av_seek_frame(fmt_ctx, video_stream_idx, 0, AVSEEK_FLAG_BACKWARD);
            avcodec_flush_buffers(dec_ctx);
            start_pts = -1.0;
            continue;
        }

        if (pkt->stream_index == video_stream_idx) {
            if (avcodec_send_packet(dec_ctx, pkt) == 0) {
                while (avcodec_receive_frame(dec_ctx, frame) == 0 && g_running.load()) {
                    double pts_sec = (frame->pts != AV_NOPTS_VALUE ? frame->pts : frame->best_effort_timestamp) * tb;
                    if (start_pts < 0.0) {
                        start_pts = pts_sec;
                        start_wall = std::chrono::steady_clock::now();
                    } else {
                        double elapsed = std::chrono::duration<double>(std::chrono::steady_clock::now() - start_wall).count();
                        double diff = (pts_sec - start_pts) - elapsed;
                        if (diff > 0.002 && diff < 1.0) {
                            std::this_thread::sleep_for(std::chrono::duration<double>(diff));
                        }
                    }

                    if (!sws || sws_fmt != frame->format) {
                        if (sws) sws_freeContext(sws);
                        sws_fmt = frame->format;
                        sws = sws_getContext(
                            frame->width, frame->height, static_cast<AVPixelFormat>(frame->format),
                            w, h, AV_PIX_FMT_RGBA,
                            SWS_BILINEAR, nullptr, nullptr, nullptr
                        );
                        if (!sws) continue;
                    }
                    sws_scale(sws, frame->data, frame->linesize, 0, frame->height, rgba->data, rgba->linesize);

                    ANativeWindow_Buffer out_buf;
                    if (ANativeWindow_lock(win, &out_buf, nullptr) == 0) {
                        uint8_t* dst = static_cast<uint8_t*>(out_buf.bits);
                        int dst_stride = out_buf.stride * 4;
                        int src_stride = rgba->linesize[0];
                        for (int y = 0; y < h; ++y) {
                            memcpy(dst + y * dst_stride, rgba->data[0] + y * src_stride, w * 4);
                        }
                        ANativeWindow_unlockAndPost(win);
                    }
                }
            }
        }
        av_packet_unref(pkt);
    }

    av_free(rgba_buf);
    av_frame_free(&rgba);
    av_frame_free(&frame);
    av_packet_free(&pkt);
    if (sws) sws_freeContext(sws);
    avcodec_free_context(&dec_ctx);
    avformat_close_input(&fmt_ctx);
}
} // namespace

extern "C" {
JNIEXPORT jstring JNICALL
Java_com_scott_aeroshi_logics_AeroshiSwDecoderBridge_nativeStart(
    JNIEnv* env, jobject, jstring jpath, jobject surface
) {
    stop_internal();
    const char* cpath = env->GetStringUTFChars(jpath, nullptr);
    std::string path(cpath);
    env->ReleaseStringUTFChars(jpath, cpath);

    g_window = ANativeWindow_fromSurface(env, surface);
    if (!g_window) return env->NewStringUTF("ERR_NO_WINDOW");

    // Cek cepat di thread utama biar status langsung balik ke UI
    AVFormatContext* probe = nullptr;
    if (avformat_open_input(&probe, path.c_str(), nullptr, nullptr) < 0) {
        return env->NewStringUTF("ERR_OPEN_INPUT");
    }
    if (avformat_find_stream_info(probe, nullptr) < 0) {
        avformat_close_input(&probe);
        return env->NewStringUTF("ERR_STREAM_INFO");
    }
    int vidx = -1;
    for (unsigned i = 0; i < probe->nb_streams; ++i) {
        if (probe->streams[i]->codecpar->codec_type == AVMEDIA_TYPE_VIDEO) {
            vidx = static_cast<int>(i);
            break;
        }
    }
    if (vidx < 0) {
        avformat_close_input(&probe);
        return env->NewStringUTF("ERR_NO_VIDEO_STREAM");
    }
    const AVCodec* dec = avcodec_find_decoder(probe->streams[vidx]->codecpar->codec_id);
    if (!dec) {
        std::string msg = "ERR_NO_DECODER_ID_" + std::to_string(static_cast<int>(probe->streams[vidx]->codecpar->codec_id));
        avformat_close_input(&probe);
        return env->NewStringUTF(msg.c_str());
    }
    avformat_close_input(&probe);

    g_running.store(true);
    g_worker = std::thread(decode_loop, std::move(path), g_window);
    return env->NewStringUTF("OK");
}

JNIEXPORT void JNICALL
Java_com_scott_aeroshi_logics_AeroshiSwDecoderBridge_nativeSeekMs(
    JNIEnv*, jobject, jlong ms
) {
    g_seek_target_ms.store(ms);
}

JNIEXPORT void JNICALL
Java_com_scott_aeroshi_logics_AeroshiSwDecoderBridge_nativeStop(
    JNIEnv*, jobject
) {
    stop_internal();
}
}
