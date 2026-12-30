/*
 * HamDMR AMBE+2 3600x2450 JNI bridge backed by mbelib-neo.
 *
 * PCM format: 8 kHz, mono, signed 16-bit, 160 samples (20 ms) per AMBE frame.
 * Parameter bits: 49 bytes, value 0 or 1, index 0 = first bit of the DMR 49-bit frame.
 */
#include <jni.h>
#include <pthread.h>
#include <string.h>

#include "mbelib-neo/mbelib.h"

#define HAMDMR_FRAME_SAMPLES 160
#define HAMDMR_PARAM_BITS 49
#define HAMDMR_PACKAGE "com_hamdmr_app_audio_AmbeCodec"

static pthread_mutex_t g_lock = PTHREAD_MUTEX_INITIALIZER;
static mbe_ambe2450_encoder* g_encoder = NULL;
static mbe_parms g_enc_cur;
static mbe_parms g_enc_prev;
static mbe_parms g_enc_prev_enh;
static mbe_parms g_dec_cur;
static mbe_parms g_dec_prev;
static mbe_parms g_dec_prev_enh;

static int ensure_initialized_locked(void) {
    if (g_encoder != NULL) {
        return 0;
    }
    g_encoder = mbe_ambe2450EncoderAlloc();
    if (g_encoder == NULL) {
        return -1;
    }
    mbe_initMbeParms(&g_enc_cur, &g_enc_prev, &g_enc_prev_enh);
    mbe_initMbeParms(&g_dec_cur, &g_dec_prev, &g_dec_prev_enh);
    return 0;
}

static void reset_state_locked(void) {
    if (g_encoder != NULL) {
        mbe_ambe2450EncoderReset(g_encoder);
    }
    mbe_initMbeParms(&g_enc_cur, &g_enc_prev, &g_enc_prev_enh);
    mbe_initMbeParms(&g_dec_cur, &g_dec_prev, &g_dec_prev_enh);
}

JNIEXPORT jint JNICALL Java_com_hamdmr_app_audio_AmbeCodec_nativeInit(JNIEnv* env, jobject thiz) {
    (void)env;
    (void)thiz;
    int result;
    pthread_mutex_lock(&g_lock);
    result = ensure_initialized_locked();
    pthread_mutex_unlock(&g_lock);
    return (jint)result;
}

JNIEXPORT jint JNICALL Java_com_hamdmr_app_audio_AmbeCodec_nativeReset(JNIEnv* env, jobject thiz) {
    (void)env;
    (void)thiz;
    pthread_mutex_lock(&g_lock);
    if (ensure_initialized_locked() != 0) {
        pthread_mutex_unlock(&g_lock);
        return -1;
    }
    reset_state_locked();
    pthread_mutex_unlock(&g_lock);
    return 0;
}

JNIEXPORT jint JNICALL Java_com_hamdmr_app_audio_AmbeCodec_nativeEncode(
    JNIEnv* env, jobject thiz, jshortArray pcm, jbyteArray out49) {
    (void)thiz;
    if (pcm == NULL || out49 == NULL) {
        return -1;
    }
    if ((*env)->GetArrayLength(env, pcm) < HAMDMR_FRAME_SAMPLES ||
        (*env)->GetArrayLength(env, out49) < HAMDMR_PARAM_BITS) {
        return -1;
    }
    short samples[HAMDMR_FRAME_SAMPLES];
    char bits[HAMDMR_PARAM_BITS];
    memset(bits, 0, sizeof(bits));
    (*env)->GetShortArrayRegion(env, pcm, 0, HAMDMR_FRAME_SAMPLES, samples);

    int result;
    pthread_mutex_lock(&g_lock);
    if (ensure_initialized_locked() != 0) {
        pthread_mutex_unlock(&g_lock);
        return -1;
    }
    result = mbe_encodeAmbe2450ParmsShort(
        g_encoder, samples, bits, &g_enc_cur, &g_enc_prev);
    if (result >= 0) {
        mbe_moveMbeParms(&g_enc_cur, &g_enc_prev);
    }
    pthread_mutex_unlock(&g_lock);

    if (result < 0) {
        return result;
    }
    (*env)->SetByteArrayRegion(env, out49, 0, HAMDMR_PARAM_BITS, (const jbyte*)bits);
    return result;
}

JNIEXPORT jint JNICALL Java_com_hamdmr_app_audio_AmbeCodec_nativeDecode(
    JNIEnv* env, jobject thiz, jbyteArray in49, jshortArray outPcm) {
    (void)thiz;
    if (in49 == NULL || outPcm == NULL) {
        return -1;
    }
    if ((*env)->GetArrayLength(env, in49) < HAMDMR_PARAM_BITS ||
        (*env)->GetArrayLength(env, outPcm) < HAMDMR_FRAME_SAMPLES) {
        return -1;
    }
    char bits[HAMDMR_PARAM_BITS];
    short samples[HAMDMR_FRAME_SAMPLES];
    memset(samples, 0, sizeof(samples));
    (*env)->GetByteArrayRegion(env, in49, 0, HAMDMR_PARAM_BITS, (jbyte*)bits);

    mbe_process_result process_result;
    mbe_initProcessResult(&process_result);
    int result;
    pthread_mutex_lock(&g_lock);
    if (ensure_initialized_locked() != 0) {
        pthread_mutex_unlock(&g_lock);
        return -1;
    }
    result = mbe_processAmbe2450Data(
        samples, &process_result, bits, &g_dec_cur, &g_dec_prev, &g_dec_prev_enh);
    pthread_mutex_unlock(&g_lock);

    if (result < 0) {
        return result;
    }
    (*env)->SetShortArrayRegion(env, outPcm, 0, HAMDMR_FRAME_SAMPLES, samples);
    return result;
}

JNIEXPORT jstring JNICALL Java_com_hamdmr_app_audio_AmbeCodec_nativeVersion(JNIEnv* env, jobject thiz) {
    (void)thiz;
    return (*env)->NewStringUTF(env, mbe_versionString());
}
