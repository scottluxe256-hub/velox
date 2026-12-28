#include <jni.h>
#include <android/native_window.h>
#include <android/native_window_jni.h>
#include <android/log.h>
#include <EGL/egl.h>
#include <GLES2/gl2.h>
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
std::atomic<bool> g_paused{false};
std::atomic<int64_t> g_seek_target_ms{-1};
std::atomic<int64_t> g_current_pos_ms{0};
std::atomic<int64_t> g_master_clock_ms{-1}; // jam audio asli dari ExoPlayer
std::thread g_worker;
ANativeWindow* g_window = nullptr;

const char* VERT_SHADER =
    "attribute vec4 aPos;\n"
    "attribute vec2 aTex;\n"
    "varying vec2 vTex;\n"
    "void main() {\n"
    "  gl_Position = aPos;\n"
    "  vTex = aTex;\n"
    "}\n";

const char* FRAG_SHADER =
    "precision mediump float;\n"
    "varying vec2 vTex;\n"
    "uniform sampler2D yTex;\n"
    "uniform sampler2D uTex;\n"
    "uniform sampler2D vTexSamp;\n"
    "void main() {\n"
    "  float y = texture2D(yTex, vTex).r;\n"
    "  float u = texture2D(uTex, vTex).r - 0.5;\n"
    "  float v = texture2D(vTexSamp, vTex).r - 0.5;\n"
    "  float r = y + 1.402 * v;\n"
    "  float g = y - 0.344136 * u - 0.714136 * v;\n"
    "  float b = y + 1.772 * u;\n"
    "  gl_FragColor = vec4(r, g, b, 1.0);\n"
    "}\n";

GLuint compile_shader(GLenum type, const char* src) {
    GLuint s = glCreateShader(type);
    glShaderSource(s, 1, &src, nullptr);
    glCompileShader(s);
    return s;
}

void stop_internal() {
    g_running.store(false);
    g_paused.store(false);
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
    dec_ctx->thread_type = FF_THREAD_FRAME | FF_THREAD_SLICE;
    if (avcodec_open2(dec_ctx, codec, nullptr) < 0) {
        avcodec_free_context(&dec_ctx);
        avformat_close_input(&fmt_ctx);
        g_running.store(false);
        return;
    }

    // --- INIT EGL + OPENGL ES 2.0 ---
    EGLDisplay egl_display = eglGetDisplay(EGL_DEFAULT_DISPLAY);
    eglInitialize(egl_display, nullptr, nullptr);
    const EGLint attribs[] = {
        EGL_RENDERABLE_TYPE, EGL_OPENGL_ES2_BIT,
        EGL_SURFACE_TYPE, EGL_WINDOW_BIT,
        EGL_RED_SIZE, 8, EGL_GREEN_SIZE, 8, EGL_BLUE_SIZE, 8,
        EGL_NONE
    };
    EGLConfig egl_config;
    EGLint num_configs = 0;
    eglChooseConfig(egl_display, attribs, &egl_config, 1, &num_configs);
    const EGLint ctx_attribs[] = {EGL_CONTEXT_CLIENT_VERSION, 2, EGL_NONE};
    EGLContext egl_ctx = eglCreateContext(egl_display, egl_config, EGL_NO_CONTEXT, ctx_attribs);
    EGLSurface egl_surf = eglCreateWindowSurface(egl_display, egl_config, win, nullptr);
    eglMakeCurrent(egl_display, egl_surf, egl_surf, egl_ctx);

    GLuint prog = glCreateProgram();
    GLuint vs = compile_shader(GL_VERTEX_SHADER, VERT_SHADER);
    GLuint fs = compile_shader(GL_FRAGMENT_SHADER, FRAG_SHADER);
    glAttachShader(prog, vs);
    glAttachShader(prog, fs);
    glLinkProgram(prog);
    glDeleteShader(vs);
    glDeleteShader(fs);
    glUseProgram(prog);

    GLfloat verts[] = {
        -1.f, -1.f, 0.f, 1.f,
         1.f, -1.f, 1.f, 1.f,
        -1.f,  1.f, 0.f, 0.f,
         1.f,  1.f, 1.f, 0.f,
    };
    GLint pos_loc = glGetAttribLocation(prog, "aPos");
    GLint tex_loc = glGetAttribLocation(prog, "aTex");
    glEnableVertexAttribArray(pos_loc);
    glEnableVertexAttribArray(tex_loc);
    glVertexAttribPointer(pos_loc, 2, GL_FLOAT, GL_FALSE, 4 * sizeof(GLfloat), verts);
    glVertexAttribPointer(tex_loc, 2, GL_FLOAT, GL_FALSE, 4 * sizeof(GLfloat), verts + 2);

    GLuint tex[3];
    glGenTextures(3, tex);
    for (int i = 0; i < 3; ++i) {
        glBindTexture(GL_TEXTURE_2D, tex[i]);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MIN_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_MAG_FILTER, GL_LINEAR);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_S, GL_CLAMP_TO_EDGE);
        glTexParameteri(GL_TEXTURE_2D, GL_TEXTURE_WRAP_T, GL_CLAMP_TO_EDGE);
    }
    glUniform1i(glGetUniformLocation(prog, "yTex"), 0);
    glUniform1i(glGetUniformLocation(prog, "uTex"), 1);
    glUniform1i(glGetUniformLocation(prog, "vTexSamp"), 2);
    glPixelStorei(GL_UNPACK_ALIGNMENT, 1);

    int w = dec_ctx->width;
    int h = dec_ctx->height;
    glViewport(0, 0, ANativeWindow_getWidth(win), ANativeWindow_getHeight(win));

    SwsContext* sws = nullptr;
    int sws_fmt = AV_PIX_FMT_NONE;
    AVFrame* yuv = av_frame_alloc();
    int yuv_bytes = av_image_get_buffer_size(AV_PIX_FMT_YUV420P, w, h, 1);
    uint8_t* yuv_buf = static_cast<uint8_t*>(av_malloc(yuv_bytes));
    av_image_fill_arrays(yuv->data, yuv->linesize, yuv_buf, AV_PIX_FMT_YUV420P, w, h, 1);

    AVPacket* pkt = av_packet_alloc();
    AVFrame* frame = av_frame_alloc();
    const double tb = av_q2d(st->time_base);
    auto start_wall = std::chrono::steady_clock::now();
    double start_pts = -1.0;
    bool tex_allocated = false;
    int tex_ls[3] = {0, 0, 0};

    while (g_running.load()) {
        int64_t seek_ms = g_seek_target_ms.exchange(-1);
        if (seek_ms >= 0) {
            int64_t ts = static_cast<int64_t>((seek_ms / 1000.0) / tb);
            av_seek_frame(fmt_ctx, video_stream_idx, ts, AVSEEK_FLAG_BACKWARD);
            avcodec_flush_buffers(dec_ctx);
            start_pts = -1.0;
            g_current_pos_ms.store(seek_ms);
        }

        if (g_paused.load()) {
            start_pts = -1.0;
            std::this_thread::sleep_for(std::chrono::milliseconds(15));
            continue;
        }

        if (av_read_frame(fmt_ctx, pkt) < 0) {
            av_seek_frame(fmt_ctx, video_stream_idx, 0, AVSEEK_FLAG_BACKWARD);
            avcodec_flush_buffers(dec_ctx);
            start_pts = -1.0;
            g_current_pos_ms.store(0);
            continue;
        }

        if (pkt->stream_index == video_stream_idx) {
            if (avcodec_send_packet(dec_ctx, pkt) == 0) {
                while (avcodec_receive_frame(dec_ctx, frame) == 0 && g_running.load()) {
                    double pts_sec = (frame->pts != AV_NOPTS_VALUE ? frame->pts : frame->best_effort_timestamp) * tb;
                    int64_t pts_ms = static_cast<int64_t>(pts_sec * 1000.0);
                    g_current_pos_ms.store(pts_ms);

                    int64_t master_ms = g_master_clock_ms.load();
                    if (master_ms >= 0) {
                        // Kunci sinkron ke jam audio ExoPlayer
                        int64_t diff_ms = pts_ms - master_ms;
                        if (diff_ms < -45) continue; // telat dari audio -> drop frame biar ngebut & sinkron
                        if (diff_ms > 5 && diff_ms < 500) {
                            std::this_thread::sleep_for(std::chrono::milliseconds(diff_ms));
                        }
                    } else {
                        if (start_pts < 0.0) {
                            start_pts = pts_sec;
                            start_wall = std::chrono::steady_clock::now();
                        } else {
                            double elapsed = std::chrono::duration<double>(std::chrono::steady_clock::now() - start_wall).count();
                            double diff = (pts_sec - start_pts) - elapsed;
                            if (diff < -0.045) continue;
                            if (diff > 0.002 && diff < 1.0) {
                                std::this_thread::sleep_for(std::chrono::duration<double>(diff));
                            }
                        }
                    }

                    AVFrame* draw_f = frame;
                    if (frame->format != AV_PIX_FMT_YUV420P) {
                        if (!sws || sws_fmt != frame->format) {
                            if (sws) sws_freeContext(sws);
                            sws_fmt = frame->format;
                            sws = sws_getContext(
                                frame->width, frame->height, static_cast<AVPixelFormat>(frame->format),
                                w, h, AV_PIX_FMT_YUV420P,
                                SWS_FAST_BILINEAR, nullptr, nullptr, nullptr
                            );
                        }
                        if (!sws) continue;
                        sws_scale(sws, frame->data, frame->linesize, 0, frame->height, yuv->data, yuv->linesize);
                        draw_f = yuv;
                    }

                    glViewport(0, 0, ANativeWindow_getWidth(win), ANativeWindow_getHeight(win));
                    bool realloc = !tex_allocated ||
                        tex_ls[0] != draw_f->linesize[0] ||
                        tex_ls[1] != draw_f->linesize[1] ||
                        tex_ls[2] != draw_f->linesize[2];
                    if (realloc) {
                        tex_ls[0] = draw_f->linesize[0];
                        tex_ls[1] = draw_f->linesize[1];
                        tex_ls[2] = draw_f->linesize[2];
                        glActiveTexture(GL_TEXTURE0); glBindTexture(GL_TEXTURE_2D, tex[0]);
                        glTexImage2D(GL_TEXTURE_2D, 0, GL_LUMINANCE, tex_ls[0], h, 0, GL_LUMINANCE, GL_UNSIGNED_BYTE, draw_f->data[0]);
                        glActiveTexture(GL_TEXTURE1); glBindTexture(GL_TEXTURE_2D, tex[1]);
                        glTexImage2D(GL_TEXTURE_2D, 0, GL_LUMINANCE, tex_ls[1], h / 2, 0, GL_LUMINANCE, GL_UNSIGNED_BYTE, draw_f->data[1]);
                        glActiveTexture(GL_TEXTURE2); glBindTexture(GL_TEXTURE_2D, tex[2]);
                        glTexImage2D(GL_TEXTURE_2D, 0, GL_LUMINANCE, tex_ls[2], h / 2, 0, GL_LUMINANCE, GL_UNSIGNED_BYTE, draw_f->data[2]);
                        tex_allocated = true;
                    } else {
                        glActiveTexture(GL_TEXTURE0); glBindTexture(GL_TEXTURE_2D, tex[0]);
                        glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, tex_ls[0], h, GL_LUMINANCE, GL_UNSIGNED_BYTE, draw_f->data[0]);
                        glActiveTexture(GL_TEXTURE1); glBindTexture(GL_TEXTURE_2D, tex[1]);
                        glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, tex_ls[1], h / 2, GL_LUMINANCE, GL_UNSIGNED_BYTE, draw_f->data[1]);
                        glActiveTexture(GL_TEXTURE2); glBindTexture(GL_TEXTURE_2D, tex[2]);
                        glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, tex_ls[2], h / 2, GL_LUMINANCE, GL_UNSIGNED_BYTE, draw_f->data[2]);
                    }
                    glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
                    eglSwapBuffers(egl_display, egl_surf);
                }
            }
        }
        av_packet_unref(pkt);
    }

    glDeleteTextures(3, tex);
    glDeleteProgram(prog);
    eglMakeCurrent(egl_display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
    eglDestroySurface(egl_display, egl_surf);
    eglDestroyContext(egl_display, egl_ctx);
    eglTerminate(egl_display);

    av_free(yuv_buf);
    av_frame_free(&yuv);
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

    g_current_pos_ms.store(0);
    g_paused.store(false);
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
Java_com_scott_aeroshi_logics_AeroshiSwDecoderBridge_nativeSetPaused(
    JNIEnv*, jobject, jboolean paused
) {
    g_paused.store(paused);
}

JNIEXPORT jlong JNICALL
Java_com_scott_aeroshi_logics_AeroshiSwDecoderBridge_nativeGetPositionMs(
    JNIEnv*, jobject
) {
    return g_current_pos_ms.load();
}

JNIEXPORT void JNICALL
Java_com_scott_aeroshi_logics_AeroshiSwDecoderBridge_nativeSyncClockMs(
    JNIEnv*, jobject, jlong ms
) {
    g_master_clock_ms.store(ms);
}

JNIEXPORT void JNICALL
Java_com_scott_aeroshi_logics_AeroshiSwDecoderBridge_nativeStop(
    JNIEnv*, jobject
) {
    stop_internal();
}
}
