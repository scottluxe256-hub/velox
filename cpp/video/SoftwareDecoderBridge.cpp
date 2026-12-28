#include <jni.h>
#include <android/native_window.h>
#include <android/native_window_jni.h>
#include <android/log.h>
#include <EGL/egl.h>
#include <GLES2/gl2.h>
#include <atomic>
#include <thread>
#include <mutex>
#include <condition_variable>
#include <deque>
#include <string>
#include <chrono>
#include <cstring>
#include <algorithm>

extern "C" {
#include <libavformat/avformat.h>
#include <libavcodec/avcodec.h>
#include <libswscale/swscale.h>
#include <libavutil/imgutils.h>
}

#define LOG_TAG "AeroshiSwDec"
#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, LOG_TAG, __VA_ARGS__)

namespace {
struct PacketItem {
    AVPacket* pkt = nullptr;
    int serial = 0;
};

struct FrameItem {
    AVFrame* frame = nullptr;
    int64_t pts_ms = 0;
    int serial = 0;
};

// --- Sync State ---
std::atomic<bool> g_running{false};
std::atomic<bool> g_paused{false};
std::atomic<int> g_serial{1};
std::atomic<int64_t> g_seek_target_ms{-1};
std::atomic<int64_t> g_current_pos_ms{0};

// --- Master Clock Interpolasi (ExoPlayer + steady_clock) ---
std::mutex g_clock_mtx;
int64_t g_master_clock_ms = -1;
std::chrono::steady_clock::time_point g_master_clock_tp = std::chrono::steady_clock::now();

int64_t get_interpolated_clock_ms() {
    std::lock_guard<std::mutex> lk(g_clock_mtx);
    if (g_master_clock_ms < 0) return -1;
    if (g_paused.load()) return g_master_clock_ms;
    auto elapsed = std::chrono::duration_cast<std::chrono::milliseconds>(
        std::chrono::steady_clock::now() - g_master_clock_tp
    ).count();
    return g_master_clock_ms + elapsed;
}

// --- Window Size (hindari glViewport JNI tiap frame) ---
std::atomic<int> g_win_w{0};
std::atomic<int> g_win_h{0};
std::atomic<bool> g_win_size_dirty{true};

// --- Packet Queue (Thread 1 -> Thread 2) ---
constexpr size_t MAX_PKT_QUEUE = 120;
std::mutex g_pkt_mtx;
std::condition_variable g_pkt_cv_not_full;
std::condition_variable g_pkt_cv_not_empty;
std::deque<PacketItem> g_pkt_queue;

// --- Frame Queue (Thread 2 -> Thread 3) ---
constexpr size_t MAX_FRAME_QUEUE = 4; // ketat biar hemat RAM
std::mutex g_frm_mtx;
std::condition_variable g_frm_cv_not_full;
std::condition_variable g_frm_cv_not_empty;
std::deque<FrameItem> g_frm_queue;

std::thread g_demux_thread;
std::thread g_decode_thread;
std::thread g_render_thread;
ANativeWindow* g_window = nullptr;

// Shared FFmpeg context
AVFormatContext* g_fmt_ctx = nullptr;
AVCodecContext* g_dec_ctx = nullptr;
int g_video_stream_idx = -1;
double g_time_base = 0.0;
std::atomic<int> g_video_w{0};
std::atomic<int> g_video_h{0};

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
    "uniform int is10bit;\n"
    "float samplePlane(sampler2D tex, vec2 uv) {\n"
    "  vec4 c = texture2D(tex, uv);\n"
    "  if (is10bit == 1) {\n"
    "    return (c.r * 255.0 + c.a * 65280.0) / 1023.0;\n"
    "  }\n"
    "  return c.r;\n"
    "}\n"
    "void main() {\n"
    "  float y = samplePlane(yTex, vTex);\n"
    "  float u = samplePlane(uTex, vTex) - 0.5;\n"
    "  float v = samplePlane(vTexSamp, vTex) - 0.5;\n"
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

void clear_packet_queue() {
    std::lock_guard<std::mutex> lk(g_pkt_mtx);
    while (!g_pkt_queue.empty()) {
        av_packet_free(&g_pkt_queue.front().pkt);
        g_pkt_queue.pop_front();
    }
    g_pkt_cv_not_full.notify_all();
}

void clear_frame_queue() {
    std::lock_guard<std::mutex> lk(g_frm_mtx);
    while (!g_frm_queue.empty()) {
        av_frame_free(&g_frm_queue.front().frame);
        g_frm_queue.pop_front();
    }
    g_frm_cv_not_full.notify_all();
}

void wake_all_threads() {
    g_pkt_cv_not_full.notify_all();
    g_pkt_cv_not_empty.notify_all();
    g_frm_cv_not_full.notify_all();
    g_frm_cv_not_empty.notify_all();
}

void stop_internal() {
    g_running.store(false);
    g_paused.store(false);
    wake_all_threads();
    if (g_demux_thread.joinable()) g_demux_thread.join();
    if (g_decode_thread.joinable()) g_decode_thread.join();
    if (g_render_thread.joinable()) g_render_thread.join();

    clear_packet_queue();
    clear_frame_queue();

    if (g_dec_ctx) {
        avcodec_free_context(&g_dec_ctx);
        g_dec_ctx = nullptr;
    }
    if (g_fmt_ctx) {
        avformat_close_input(&g_fmt_ctx);
        g_fmt_ctx = nullptr;
    }
    if (g_window) {
        ANativeWindow_release(g_window);
        g_window = nullptr;
    }
    g_video_stream_idx = -1;
}

// --- THREAD 1: DEMUXER ---
void demux_loop() {
    AVPacket* tmp_pkt = av_packet_alloc();
    while (g_running.load()) {
        int64_t seek_ms = g_seek_target_ms.exchange(-1);
        if (seek_ms >= 0) {
            int new_serial = g_serial.fetch_add(1) + 1;
            clear_packet_queue();
            clear_frame_queue();
            int64_t ts = static_cast<int64_t>((seek_ms / 1000.0) / g_time_base);
            av_seek_frame(g_fmt_ctx, g_video_stream_idx, ts, AVSEEK_FLAG_BACKWARD);
            g_current_pos_ms.store(seek_ms);
            // Kirim packet flush sentinel
            std::lock_guard<std::mutex> lk(g_pkt_mtx);
            g_pkt_queue.push_back({nullptr, new_serial});
            g_pkt_cv_not_empty.notify_one();
            continue;
        }

        if (av_read_frame(g_fmt_ctx, tmp_pkt) < 0) {
            // Loop video saat habis
            int new_serial = g_serial.fetch_add(1) + 1;
            clear_packet_queue();
            clear_frame_queue();
            av_seek_frame(g_fmt_ctx, g_video_stream_idx, 0, AVSEEK_FLAG_BACKWARD);
            g_current_pos_ms.store(0);
            std::lock_guard<std::mutex> lk(g_pkt_mtx);
            g_pkt_queue.push_back({nullptr, new_serial});
            g_pkt_cv_not_empty.notify_one();
            continue;
        }

        if (tmp_pkt->stream_index != g_video_stream_idx) {
            av_packet_unref(tmp_pkt);
            continue;
        }

        AVPacket* pkt_copy = av_packet_alloc();
        av_packet_move_ref(pkt_copy, tmp_pkt);
        int cur_serial = g_serial.load();

        std::unique_lock<std::mutex> lk(g_pkt_mtx);
        g_pkt_cv_not_full.wait(lk, [&] {
            return !g_running.load() || g_pkt_queue.size() < MAX_PKT_QUEUE || g_seek_target_ms.load() >= 0;
        });
        if (!g_running.load() || g_seek_target_ms.load() >= 0) {
            av_packet_free(&pkt_copy);
            continue;
        }
        g_pkt_queue.push_back({pkt_copy, cur_serial});
        g_pkt_cv_not_empty.notify_one();
    }
    av_packet_free(&tmp_pkt);
}

// --- THREAD 2: VIDEO DECODER ---
void decode_loop() {
    AVFrame* tmp_frame = av_frame_alloc();
    while (g_running.load()) {
        PacketItem item;
        {
            std::unique_lock<std::mutex> lk(g_pkt_mtx);
            g_pkt_cv_not_empty.wait(lk, [&] {
                return !g_running.load() || !g_pkt_queue.empty();
            });
            if (!g_running.load()) break;
            item = g_pkt_queue.front();
            g_pkt_queue.pop_front();
            g_pkt_cv_not_full.notify_one();
        }

        // Flush signal dari demuxer setelah seek/loop
        if (item.pkt == nullptr) {
            avcodec_flush_buffers(g_dec_ctx);
            continue;
        }
        if (item.serial != g_serial.load()) {
            av_packet_free(&item.pkt);
            continue;
        }

        // Ala VLC: langsung pangkas beban CPU begitu telat > 50ms
        int64_t master_ms = get_interpolated_clock_ms();
        int64_t cur_pos = g_current_pos_ms.load();
        if (master_ms >= 0 && (cur_pos - master_ms) < -50) {
            g_dec_ctx->skip_frame = AVDISCARD_NONREF;
            g_dec_ctx->skip_loop_filter = AVDISCARD_ALL;
        } else {
            g_dec_ctx->skip_frame = AVDISCARD_DEFAULT;
            g_dec_ctx->skip_loop_filter = AVDISCARD_DEFAULT;
        }

        if (avcodec_send_packet(g_dec_ctx, item.pkt) == 0) {
            while (g_running.load() && avcodec_receive_frame(g_dec_ctx, tmp_frame) == 0) {
                if (item.serial != g_serial.load()) {
                    av_frame_unref(tmp_frame);
                    break;
                }
                double pts_sec = (tmp_frame->pts != AV_NOPTS_VALUE ? tmp_frame->pts : tmp_frame->best_effort_timestamp) * g_time_base;
                int64_t pts_ms = static_cast<int64_t>(pts_sec * 1000.0);

                AVFrame* frame_copy = av_frame_alloc();
                av_frame_move_ref(frame_copy, tmp_frame);

                std::unique_lock<std::mutex> lk(g_frm_mtx);
                g_frm_cv_not_full.wait(lk, [&] {
                    return !g_running.load() || g_frm_queue.size() < MAX_FRAME_QUEUE || item.serial != g_serial.load();
                });
                if (!g_running.load() || item.serial != g_serial.load()) {
                    av_frame_free(&frame_copy);
                    break;
                }
                g_frm_queue.push_back({frame_copy, pts_ms, item.serial});
                g_frm_cv_not_empty.notify_one();
            }
        }
        av_packet_free(&item.pkt);
    }
    av_frame_free(&tmp_frame);
}

// --- THREAD 3: OPENGL ES RENDERER (VOUT) ---
void render_loop(ANativeWindow* win) {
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
    GLint is10bit_loc = glGetUniformLocation(prog, "is10bit");
    glPixelStorei(GL_UNPACK_ALIGNMENT, 1);

    int w = g_video_w.load();
    int h = g_video_h.load();

    SwsContext* sws = nullptr;
    int sws_fmt = AV_PIX_FMT_NONE;
    AVFrame* yuv = av_frame_alloc();
    int yuv_bytes = av_image_get_buffer_size(AV_PIX_FMT_YUV420P, w, h, 1);
    uint8_t* yuv_buf = static_cast<uint8_t*>(av_malloc(yuv_bytes));
    av_image_fill_arrays(yuv->data, yuv->linesize, yuv_buf, AV_PIX_FMT_YUV420P, w, h, 1);

    bool tex_allocated = false;
    int tex_ls[3] = {0, 0, 0};

    while (g_running.load()) {
        if (g_paused.load()) {
            std::this_thread::sleep_for(std::chrono::milliseconds(15));
            continue;
        }

        FrameItem item;
        {
            std::unique_lock<std::mutex> lk(g_frm_mtx);
            g_frm_cv_not_empty.wait(lk, [&] {
                return !g_running.load() || !g_frm_queue.empty();
            });
            if (!g_running.load()) break;
            item = g_frm_queue.front();
            g_frm_queue.pop_front();
            g_frm_cv_not_full.notify_one();
        }

        if (item.serial != g_serial.load()) {
            av_frame_free(&item.frame);
            continue;
        }

        g_current_pos_ms.store(item.pts_ms);

        // Sinkronisasi ke jam ExoPlayer yang sudah diinterpolasi
        int64_t master_ms = get_interpolated_clock_ms();
        if (master_ms >= 0) {
            int64_t diff_ms = item.pts_ms - master_ms;
            if (diff_ms < -45) {
                av_frame_free(&item.frame);
                continue; // Drop frame telat
            }
            if (diff_ms > 2 && diff_ms < 500) {
                std::unique_lock<std::mutex> lk(g_frm_mtx);
                g_frm_cv_not_empty.wait_for(lk, std::chrono::milliseconds(diff_ms), [&] {
                    return !g_running.load() || g_paused.load() || item.serial != g_serial.load();
                });
                if (!g_running.load() || item.serial != g_serial.load()) {
                    av_frame_free(&item.frame);
                    continue;
                }
            }
        }

        AVFrame* draw_f = item.frame;
        bool is_10bit = (draw_f->format == AV_PIX_FMT_YUV420P10LE);
        if (!is_10bit && draw_f->format != AV_PIX_FMT_YUV420P) {
            if (!sws || sws_fmt != draw_f->format) {
                if (sws) sws_freeContext(sws);
                sws_fmt = draw_f->format;
                sws = sws_getContext(
                    draw_f->width, draw_f->height, static_cast<AVPixelFormat>(draw_f->format),
                    w, h, AV_PIX_FMT_YUV420P,
                    SWS_FAST_BILINEAR, nullptr, nullptr, nullptr
                );
            }
            if (!sws) {
                av_frame_free(&item.frame);
                continue;
            }
            sws_scale(sws, draw_f->data, draw_f->linesize, 0, draw_f->height, yuv->data, yuv->linesize);
            draw_f = yuv;
        }

        if (g_win_size_dirty.exchange(false)) {
            int ww = g_win_w.load();
            int wh = g_win_h.load();
            if (ww > 0 && wh > 0) glViewport(0, 0, ww, wh);
        }

        glUniform1i(is10bit_loc, is_10bit ? 1 : 0);
        GLenum gl_fmt = is_10bit ? GL_LUMINANCE_ALPHA : GL_LUMINANCE;
        int w0 = is_10bit ? draw_f->linesize[0] / 2 : draw_f->linesize[0];
        int w1 = is_10bit ? draw_f->linesize[1] / 2 : draw_f->linesize[1];
        int w2 = is_10bit ? draw_f->linesize[2] / 2 : draw_f->linesize[2];

        bool realloc = !tex_allocated || tex_ls[0] != w0 || tex_ls[1] != w1 || tex_ls[2] != w2;
        if (realloc) {
            tex_ls[0] = w0; tex_ls[1] = w1; tex_ls[2] = w2;
            glActiveTexture(GL_TEXTURE0); glBindTexture(GL_TEXTURE_2D, tex[0]);
            glTexImage2D(GL_TEXTURE_2D, 0, gl_fmt, w0, h, 0, gl_fmt, GL_UNSIGNED_BYTE, draw_f->data[0]);
            glActiveTexture(GL_TEXTURE1); glBindTexture(GL_TEXTURE_2D, tex[1]);
            glTexImage2D(GL_TEXTURE_2D, 0, gl_fmt, w1, h / 2, 0, gl_fmt, GL_UNSIGNED_BYTE, draw_f->data[1]);
            glActiveTexture(GL_TEXTURE2); glBindTexture(GL_TEXTURE_2D, tex[2]);
            glTexImage2D(GL_TEXTURE_2D, 0, gl_fmt, w2, h / 2, 0, gl_fmt, GL_UNSIGNED_BYTE, draw_f->data[2]);
            tex_allocated = true;
        } else {
            glActiveTexture(GL_TEXTURE0); glBindTexture(GL_TEXTURE_2D, tex[0]);
            glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, w0, h, gl_fmt, GL_UNSIGNED_BYTE, draw_f->data[0]);
            glActiveTexture(GL_TEXTURE1); glBindTexture(GL_TEXTURE_2D, tex[1]);
            glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, w1, h / 2, gl_fmt, GL_UNSIGNED_BYTE, draw_f->data[1]);
            glActiveTexture(GL_TEXTURE2); glBindTexture(GL_TEXTURE_2D, tex[2]);
            glTexSubImage2D(GL_TEXTURE_2D, 0, 0, 0, w2, h / 2, gl_fmt, GL_UNSIGNED_BYTE, draw_f->data[2]);
        }
        glDrawArrays(GL_TRIANGLE_STRIP, 0, 4);
        eglSwapBuffers(egl_display, egl_surf);

        av_frame_free(&item.frame);
    }

    glDeleteTextures(3, tex);
    glDeleteProgram(prog);
    eglMakeCurrent(egl_display, EGL_NO_SURFACE, EGL_NO_SURFACE, EGL_NO_CONTEXT);
    eglDestroySurface(egl_display, egl_surf);
    eglDestroyContext(egl_display, egl_ctx);
    eglTerminate(egl_display);

    av_free(yuv_buf);
    av_frame_free(&yuv);
    if (sws) sws_freeContext(sws);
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

    if (avformat_open_input(&g_fmt_ctx, path.c_str(), nullptr, nullptr) < 0) {
        LOGE("Gagal buka input: %s", path.c_str());
        stop_internal();
        return env->NewStringUTF("ERR_OPEN");
    }
    if (avformat_find_stream_info(g_fmt_ctx, nullptr) < 0) {
        stop_internal();
        return env->NewStringUTF("ERR_STREAM_INFO");
    }

    g_video_stream_idx = -1;
    for (unsigned i = 0; i < g_fmt_ctx->nb_streams; ++i) {
        if (g_fmt_ctx->streams[i]->codecpar->codec_type == AVMEDIA_TYPE_VIDEO) {
            g_video_stream_idx = static_cast<int>(i);
            break;
        }
    }
    if (g_video_stream_idx < 0) {
        stop_internal();
        return env->NewStringUTF("ERR_NO_VIDEO");
    }

    AVStream* st = g_fmt_ctx->streams[g_video_stream_idx];
    const AVCodec* codec = avcodec_find_decoder(st->codecpar->codec_id);
    if (!codec) {
        stop_internal();
        return env->NewStringUTF("ERR_NO_CODEC");
    }

    g_dec_ctx = avcodec_alloc_context3(codec);
    avcodec_parameters_to_context(g_dec_ctx, st->codecpar);
    int cores = static_cast<int>(std::thread::hardware_concurrency());
    g_dec_ctx->thread_count = std::max(2, std::min(4, cores > 2 ? cores - 2 : 2));
    g_dec_ctx->thread_type = FF_THREAD_FRAME | FF_THREAD_SLICE;
    g_dec_ctx->flags2 |= AV_CODEC_FLAG2_FAST;
    if (avcodec_open2(g_dec_ctx, codec, nullptr) < 0) {
        stop_internal();
        return env->NewStringUTF("ERR_CODEC_OPEN");
    }

    g_time_base = av_q2d(st->time_base);
    g_video_w.store(g_dec_ctx->width);
    g_video_h.store(g_dec_ctx->height);
    g_win_w.store(ANativeWindow_getWidth(g_window));
    g_win_h.store(ANativeWindow_getHeight(g_window));
    g_win_size_dirty.store(true);

    g_current_pos_ms.store(0);
    g_seek_target_ms.store(-1);
    g_paused.store(false);
    g_running.store(true);

    g_demux_thread = std::thread(demux_loop);
    g_decode_thread = std::thread(decode_loop);
    g_render_thread = std::thread(render_loop, g_window);
    return env->NewStringUTF("OK");
}

JNIEXPORT void JNICALL
Java_com_scott_aeroshi_logics_AeroshiSwDecoderBridge_nativeResize(
    JNIEnv*, jobject, jint width, jint height
) {
    g_win_w.store(width);
    g_win_h.store(height);
    g_win_size_dirty.store(true);
}

JNIEXPORT void JNICALL
Java_com_scott_aeroshi_logics_AeroshiSwDecoderBridge_nativeSeekMs(
    JNIEnv*, jobject, jlong ms
) {
    g_seek_target_ms.store(ms);
    wake_all_threads();
}

JNIEXPORT void JNICALL
Java_com_scott_aeroshi_logics_AeroshiSwDecoderBridge_nativeSetPaused(
    JNIEnv*, jobject, jboolean paused
) {
    g_paused.store(paused);
    wake_all_threads();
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
    std::lock_guard<std::mutex> lk(g_clock_mtx);
    g_master_clock_ms = ms;
    g_master_clock_tp = std::chrono::steady_clock::now();
}

JNIEXPORT void JNICALL
Java_com_scott_aeroshi_logics_AeroshiSwDecoderBridge_nativeStop(
    JNIEnv*, jobject
) {
    stop_internal();
}
}
