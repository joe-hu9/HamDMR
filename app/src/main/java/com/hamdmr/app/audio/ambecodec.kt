package com.hamdmr.app.audio

import android.util.Log

/**
 * AMBE+2 3600x2450 vocoder bridge backed by mbelib-neo (native JNI library "hamdmr").
 * Each call processes one 20 ms frame: 160 samples at 8 kHz <-> 49 AMBE parameter bits.
 */
object AmbeCodec {
    private const val TAG = "HamDMR-Ambe"
    const val FRAME_SAMPLES = 160
    const val PARAM_BITS = 49

    private val loadResult: Throwable? = try {
        System.loadLibrary("hamdmr")
        val init = nativeInit()
        if (init != 0) error("nativeInit returned $init")
        null
    } catch (t: Throwable) {
        Log.e(TAG, "AMBE codec library unavailable", t)
        t
    }

    val isAvailable: Boolean
        get() = loadResult == null

    val unavailableReason: String?
        get() = loadResult?.message

    fun reset(): Boolean {
        if (!isAvailable) return false
        return runCatching { nativeReset() == 0 }.getOrDefault(false)
    }

    /**
     * Encodes 160 PCM samples into 49 AMBE+2 parameter bits (0/1 per byte).
     * @return true when a valid frame was produced.
     */
    fun encode(pcm160: ShortArray, out49: ByteArray): Boolean {
        if (!isAvailable || pcm160.size < FRAME_SAMPLES || out49.size < PARAM_BITS) return false
        val result = runCatching { nativeEncode(pcm160, out49) }.getOrDefault(-1)
        if (result < 0) {
            Log.w(TAG, "AMBE encode failed: $result")
            return false
        }
        return true
    }

    /**
     * Decodes 49 AMBE+2 parameter bits into 160 PCM samples at [offset].
     * @return true when samples were produced.
     */
    fun decode(ambe49: ByteArray, outPcm: ShortArray, offset: Int): Boolean {
        if (!isAvailable || ambe49.size < PARAM_BITS || offset + FRAME_SAMPLES > outPcm.size) return false
        val temp = ShortArray(FRAME_SAMPLES)
        val result = runCatching { nativeDecode(ambe49, temp) }.getOrDefault(-1)
        if (result < 0) {
            Log.w(TAG, "AMBE decode failed: $result")
            return false
        }
        System.arraycopy(temp, 0, outPcm, offset, FRAME_SAMPLES)
        return true
    }

    fun version(): String {
        if (!isAvailable) return "unavailable"
        return runCatching { nativeVersion() }.getOrDefault("unknown")
    }

    private external fun nativeInit(): Int

    private external fun nativeReset(): Int

    private external fun nativeEncode(pcm: ShortArray, out49: ByteArray): Int

    private external fun nativeDecode(ambe49: ByteArray, outPcm: ShortArray): Int

    private external fun nativeVersion(): String
}
