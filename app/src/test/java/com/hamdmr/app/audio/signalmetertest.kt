package com.hamdmr.app.audio

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.math.PI
import kotlin.math.sin

class SignalMeterTest {
    @Test
    fun silence_isAtFloor() {
        assertEquals(SignalMeter.FLOOR_DBFS, SignalMeter.rmsDbfs(ShortArray(480)), 0.001f)
        assertEquals(0, SignalMeter.barsFor(SignalMeter.FLOOR_DBFS))
    }

    @Test
    fun fullScaleSine_isAboutMinus3Dbfs() {
        val samples = ShortArray(480) { i ->
            (32767.0 * sin(2.0 * PI * 1000.0 * i / 8000.0)).toInt().toShort()
        }
        val db = SignalMeter.rmsDbfs(samples)
        assertEquals(-3.01f, db, 0.25f)
        assertEquals(SignalMeter.BAR_COUNT, SignalMeter.barsFor(db))
    }

    @Test
    fun quietSpeech_mapsToPartialBars() {
        // 1000 Hz tone at amplitude 1000 -> RMS ~707 -> about -33.3 dBFS
        val samples = ShortArray(480) { i ->
            (1000.0 * sin(2.0 * PI * 1000.0 * i / 8000.0)).toInt().toShort()
        }
        val db = SignalMeter.rmsDbfs(samples)
        assertEquals(-33.3f, db, 0.3f)
        assertEquals(4, SignalMeter.barsFor(db))
    }

    @Test
    fun smoothing_attacksQuicklyAndReleasesSlowly() {
        val attack = SignalMeter.smooth(-90f, -20f)
        assertTrue(attack > -50f)
        val release = SignalMeter.smooth(-20f, -60f)
        assertTrue(release < -20f && release > -50f)
    }
}
