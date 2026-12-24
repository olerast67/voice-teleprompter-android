// JNI layer between com.olerast.suflyor.speech.TinyAsrNative and tinyasr's C API (include/tinyasr.h). GPL-3.0-or-later.
#include <jni.h>
#include <stdlib.h>
#include <string.h>
#include <time.h>
#include "tinyasr.h"

#define JNI(ret, name) JNIEXPORT ret JNICALL Java_com_olerast_suflyor_speech_TinyAsrNative_##name

static double now(void) {
    struct timespec t;
    clock_gettime(CLOCK_MONOTONIC, &t);
    return (double) t.tv_sec + (double) t.tv_nsec / 1e9;
}

static void fail(JNIEnv *env, const char *message) {
    jclass c = (*env)->FindClass(env, "java/lang/IllegalStateException");
    if (c != NULL) (*env)->ThrowNew(env, c, message);
}

// The JSON goes back as bytes: NewStringUTF expects Java's modified UTF-8.
static jbyteArray bytes(JNIEnv *env, const char *s) {
    if (s == NULL) return NULL;
    jsize n = (jsize) strlen(s);
    jbyteArray out = (*env)->NewByteArray(env, n);
    if (out != NULL) (*env)->SetByteArrayRegion(env, out, 0, n, (const jbyte *) s);
    return out;
}

JNI(jlong, load)(JNIEnv *env, jclass cls, jstring asr, jstring vad, jint threads) {
    (void) cls;
    char err[512] = "tinyasr: can't load the model";
    const char *a = (*env)->GetStringUTFChars(env, asr, NULL);
    const char *v = a == NULL ? NULL : (*env)->GetStringUTFChars(env, vad, NULL);
    tinyasr_models *m = v == NULL ? NULL : tinyasr_load_file(a, v, err, sizeof err);
    if (v != NULL) (*env)->ReleaseStringUTFChars(env, vad, v);
    if (a != NULL) (*env)->ReleaseStringUTFChars(env, asr, a);
    if (m == NULL) {
        if (!(*env)->ExceptionCheck(env)) fail(env, err);
        return 0;
    }
    tinyasr_set_threads(m, threads > 0 ? (uint32_t) threads : 1);
    return (jlong) (intptr_t) m;
}

JNI(void, free)(JNIEnv *env, jclass cls, jlong models) {
    (void) env, (void) cls;
    tinyasr_free((tinyasr_models *) (intptr_t) models);
}

JNI(jlong, newSession)(JNIEnv *env, jclass cls, jlong models, jstring lang, jint beam, jboolean lowCpu) {
    (void) cls;
    char err[512] = "tinyasr: can't start a session";
    const char *l = (*env)->GetStringUTFChars(env, lang, NULL);
    if (l == NULL) return 0;
    tinyasr_session *s = tinyasr_session_new((const tinyasr_models *) (intptr_t) models, l, now, (uint32_t) beam, lowCpu, err, sizeof err);
    (*env)->ReleaseStringUTFChars(env, lang, l);
    if (s == NULL) fail(env, err);
    return (jlong) (intptr_t) s;
}

JNI(jbyteArray, push)(JNIEnv *env, jclass cls, jlong session, jfloatArray samples, jint count) {
    (void) cls;
    jsize len = (*env)->GetArrayLength(env, samples);
    if (count > len) count = len;
    if (count <= 0) return NULL;
    // A copy, not a critical section: a push can decode for a while, and the garbage collector must not wait for it.
    float *pcm = malloc((size_t) count * sizeof *pcm);
    if (pcm == NULL) return NULL;
    (*env)->GetFloatArrayRegion(env, samples, 0, count, pcm);
    const char *events = tinyasr_session_push((tinyasr_session *) (intptr_t) session, pcm, (size_t) count);
    free(pcm);
    return bytes(env, events);
}

JNI(void, freeSession)(JNIEnv *env, jclass cls, jlong session) {
    (void) env, (void) cls;
    tinyasr_session_free((tinyasr_session *) (intptr_t) session);
}
