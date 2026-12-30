package com.hamdmr.app.audio

import kotlin.math.log10
import kotlin.math.sqrt

/**
 * Converts decoded/transmitted voice PCM into an audio signal strength reading (dBFS).
 * ODTP carries no RF RSSI, so the S-meter reflects the actual voice signal energy.
 */
object SignalMeter {
    const val FLOOR_DBFS = -90f
    const val BAR_COUNT = 6

    private val BAR_THRESHOLDS = floatArrayOf(-58f, -50f, -42f, -34f, -27f, -20f)

    fun rmsDbfs(samples: ShortArray, offset: Int = 0, count: Int = samples.size - offset): Float {
        if (count <= 0) return FLOOR_DBFS
        val end = minOf(samples.size, offset + count)
        var sum = 0.0
        var n = 0
        for (i in offset until end) {
            val v = samples[i].toDouble()
            sum += v * v
            n++
        }
        if (n == 0) return FLOOR_DBFS
        val rms = sqrt(sum / n)
        if (rms < 1.0) return FLOOR_DBFS
        val db = 20.0 * log10(rms / 32768.0)
        return db.toFloat().coerceIn(FLOOR_DBFS, 0f)
    }

    fun barsFor(dbfs: Float): Int = BAR_THRESHOLDS.count { dbfs >= it }

    fun smooth(previous: Float, current: Float): Float {
        if (previous <= FLOOR_DBFS + 0.01f && current > FLOOR_DBFS) return current
        val factor = if (current >= previous) 0.55f else 0.18f
        return previous + (current - previous) * factor
    }

    fun formatDbfs(dbfs: Float): String {
        if (dbfs <= FLOOR_DBFS + 0.5f) return "-- dBFS"
        val rounded = Math.round(dbfs)
        return "$rounded dBFS"
    }
}
