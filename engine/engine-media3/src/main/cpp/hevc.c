#include <android/native_window_jni.h>
#include <libavcodec/avcodec.h>
#include "hevc_yuv.h"
#include "hevc_shared.h"
#include <stdint.h>
#include <string.h>

#define JNI(name) Java_com_rinwave_sakuro_engine_media3_HevcNative_##name
#define ARGS JNIEnv *env, jobject self, jlong handle

typedef struct {
    AVCodecContext *codec;
    AVFrame *frame;
    YuvGpu gpu;
    SharedVideo shared;
} Decoder;

static void destroy(Decoder *d) {
    avcodec_free_context(&d->codec);
    av_frame_free(&d->frame);
    release_gpu(&d->gpu);
    shared_destroy(&d->shared);
    av_free(d);
}

JNIEXPORT jlong JNICALL JNI(open)(JNIEnv *env, jobject self, jbyteArray headers) {
    const AVCodec *codec = avcodec_find_decoder(AV_CODEC_ID_HEVC);
    Decoder *d = av_mallocz(sizeof(*d));
    if (!d) return 0;
    d->codec = avcodec_alloc_context3(codec);
    d->frame = av_frame_alloc();
    if (!codec || !d->codec || !d->frame) goto fail;
    int size = (*env)->GetArrayLength(env, headers);
    if (size) {
        d->codec->extradata = av_mallocz((size_t)size + AV_INPUT_BUFFER_PADDING_SIZE);
        if (!d->codec->extradata) goto fail;
        (*env)->GetByteArrayRegion(env, headers, 0, size, (jbyte *)d->codec->extradata);
        d->codec->extradata_size = size;
    }
    if ((codec->capabilities & AV_CODEC_CAP_DR1) && shared_init(&d->shared)) {
        d->codec->opaque = &d->shared;
        d->codec->get_buffer2 = shared_frame;
    } else {
        atomic_store(&d->shared.disabled, 1);
    }
    d->codec->thread_count = 4;
    d->codec->pkt_timebase = (AVRational){1, 1000000};
    d->codec->max_pixels = 4096 * 2304;
    if (avcodec_open2(d->codec, codec, NULL) < 0) goto fail;
    return (intptr_t)d;
fail:
    destroy(d);
    return 0;
}

JNIEXPORT jint JNICALL JNI(send)(ARGS, jobject data, jint size, jlong pts) {
    Decoder *d = (Decoder *)(intptr_t)handle;
    AVPacket *packet = NULL;
    if (data) {
        void *bytes = (*env)->GetDirectBufferAddress(env, data);
        if (!bytes || size <= 0 || size > (*env)->GetDirectBufferCapacity(env, data))
            return AVERROR(EINVAL);
        packet = av_packet_alloc();
        // A Media3 input buffer has neither FFmpeg's padding nor its lifetime.
        if (!packet || av_new_packet(packet, size) < 0) {
            av_packet_free(&packet);
            return AVERROR(ENOMEM);
        }
        memcpy(packet->data, bytes, size);
        packet->pts = pts;
    }
    int result = avcodec_send_packet(d->codec, packet);
    av_packet_free(&packet);
    return result == AVERROR(EAGAIN) ? 0 : result < 0 ? result : 1;
}

JNIEXPORT jint JNICALL JNI(receive)(ARGS, jlongArray info) {
    Decoder *d = (Decoder *)(intptr_t)handle;
    AVFrame *f = d->frame;
    int result = avcodec_receive_frame(d->codec, f);
    if (result == AVERROR(EAGAIN)) return 0;
    if (result == AVERROR_EOF) return 2;
    if (result < 0) return result;
    jlong values[] = {f->best_effort_timestamp, f->width, f->height};
    (*env)->SetLongArrayRegion(env, info, 0, 3, values);
    return 1;
}

JNIEXPORT jboolean JNICALL JNI(draw)(ARGS, jobject surface) {
    Decoder *d = (Decoder *)(intptr_t)handle;
    YuvGpu *g = &d->gpu;
    AVFrame *f = d->frame;
    ANativeWindow *window = ANativeWindow_fromSurface(env, surface);
    if (!window) return JNI_FALSE;
    if (!atomic_load(&d->shared.disabled) && shared_draw(&d->shared, window, f)) {
        ANativeWindow_release(window);
        return JNI_TRUE;
    }
    atomic_store(&d->shared.disabled, 1);
    shared_disconnect(&d->shared);
    if (shared_slot(&d->shared, f)) {
        // Reordered pictures can still belong to the Vulkan pool. A mapped
        // Vulkan pointer can stall a GLES upload. Retain a second reference
        // to force FFmpeg's copy-on-write into ordinary CPU storage.
        AVBufferRef *hold = av_buffer_ref(f->buf[0]);
        int copied = hold && av_frame_make_writable(f) >= 0;
        av_buffer_unref(&hold);
        if (!copied) {
            ANativeWindow_release(window);
            return JNI_FALSE;
        }
    }
    if (g->window != window || g->width != f->width || g->height != f->height) {
        release_gpu(g);
        if (!init_gpu(g, window, f)) {
            release_gpu(g);
            return JNI_FALSE;
        }
    } else {
        ANativeWindow_release(window);
    }

    EGLDisplay prev = eglGetCurrentDisplay();
    EGLContext context = eglGetCurrentContext();
    EGLSurface read = eglGetCurrentSurface(EGL_READ);
    EGLSurface draw = eglGetCurrentSurface(EGL_DRAW);
    if (!eglMakeCurrent(g->display, g->surface, g->surface, g->context)) return JNI_FALSE;
    int ok = (g->program || init_program(g)) && upload_yuv(g, f);
    int64_t pts = f->best_effort_timestamp;
    if (ok && g->timestamp && pts >= 0 && pts <= INT64_MAX / 1000)
        g->timestamp(g->display, g->surface, pts * 1000);
    if (ok) ok = eglSwapBuffers(g->display, g->surface);
    if (!eglMakeCurrent(prev ? prev : g->display, draw, read, context)) return JNI_FALSE;
    return ok;
}

JNIEXPORT jboolean JNICALL JNI(preferGles)(ARGS) {
    Decoder *d = (Decoder *)(intptr_t)handle;
    // Keep the mapped reference pictures alive until FFmpeg releases them.
    if (atomic_exchange(&d->shared.disabled, 1)) return JNI_FALSE;
    shared_disconnect(&d->shared);
    return JNI_TRUE;
}

JNIEXPORT void JNICALL JNI(flush)(ARGS) {
    Decoder *d = (Decoder *)(intptr_t)handle;
    avcodec_flush_buffers(d->codec);
    av_frame_unref(d->frame);
}

JNIEXPORT void JNICALL JNI(close)(ARGS) {
    destroy((Decoder *)(intptr_t)handle);
}

JNIEXPORT jint JNICALL JNI(sharedFrames)(JNIEnv *env, jobject self) {
    return atomic_load(&shared_frames);
}
