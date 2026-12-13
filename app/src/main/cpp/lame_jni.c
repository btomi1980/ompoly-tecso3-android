// Ompoly-Tecso 3 - vekony JNI-reteg a LAME MP3-kodolohoz
#include <jni.h>
#include <stdint.h>
#include "lame.h"

#define FN(name) Java_hu_ompolytecso_android_download_LameEncoder_##name

JNIEXPORT jlong JNICALL FN(nativeInit)(JNIEnv *env, jclass clazz, jint sampleRate, jint channels, jint bitrateKbps) {
    lame_t gf = lame_init();
    if (!gf) return 0;
    lame_set_in_samplerate(gf, sampleRate);
    lame_set_num_channels(gf, channels);
    lame_set_VBR(gf, vbr_off);              // allando bitrata (CBR)
    lame_set_brate(gf, bitrateKbps);        // 128 / 192 / 256 / 320 kbps
    lame_set_quality(gf, 2);                // jo minosegu kodolas
    lame_set_write_id3tag_automatic(gf, 0); // az ID3-at mi irjuk
    lame_set_bWriteVbrTag(gf, 1);           // Xing/LAME fejlec: pontos hossz, tekeres
    if (lame_init_params(gf) < 0) {
        lame_close(gf);
        return 0;
    }
    return (jlong) (intptr_t) gf;
}

JNIEXPORT jint JNICALL FN(nativeEncode)(JNIEnv *env, jclass clazz, jlong handle, jshortArray pcm, jint frames, jint channels, jbyteArray out) {
    lame_t gf = (lame_t) (intptr_t) handle;
    jshort *p = (*env)->GetShortArrayElements(env, pcm, NULL);
    jbyte *o = (*env)->GetByteArrayElements(env, out, NULL);
    jsize outLen = (*env)->GetArrayLength(env, out);
    int n;
    if (channels == 1) n = lame_encode_buffer(gf, p, p, frames, (unsigned char *) o, outLen);
    else n = lame_encode_buffer_interleaved(gf, p, frames, (unsigned char *) o, outLen);
    (*env)->ReleaseShortArrayElements(env, pcm, p, JNI_ABORT);
    (*env)->ReleaseByteArrayElements(env, out, o, 0);
    return n;
}

JNIEXPORT jint JNICALL FN(nativeFlush)(JNIEnv *env, jclass clazz, jlong handle, jbyteArray out) {
    lame_t gf = (lame_t) (intptr_t) handle;
    jbyte *o = (*env)->GetByteArrayElements(env, out, NULL);
    jsize outLen = (*env)->GetArrayLength(env, out);
    int n = lame_encode_flush(gf, (unsigned char *) o, outLen);
    (*env)->ReleaseByteArrayElements(env, out, o, 0);
    return n;
}

JNIEXPORT jint JNICALL FN(nativeLameTag)(JNIEnv *env, jclass clazz, jlong handle, jbyteArray out) {
    lame_t gf = (lame_t) (intptr_t) handle;
    jbyte *o = (*env)->GetByteArrayElements(env, out, NULL);
    jsize outLen = (*env)->GetArrayLength(env, out);
    size_t n = lame_get_lametag_frame(gf, (unsigned char *) o, (size_t) outLen);
    (*env)->ReleaseByteArrayElements(env, out, o, 0);
    return (jint) n;
}

JNIEXPORT void JNICALL FN(nativeClose)(JNIEnv *env, jclass clazz, jlong handle) {
    lame_close((lame_t) (intptr_t) handle);
}
