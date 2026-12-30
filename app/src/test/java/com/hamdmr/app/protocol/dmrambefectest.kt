package com.hamdmr.app.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlin.random.Random

class DmrAmbeFecTest {
    @Test
    fun roundTrip_allZeroAndAllOnes() {
        for (fill in intArrayOf(0, 1)) {
            val bits = ByteArray(49) { fill.toByte() }
            val frame = DmrAmbeFec.encode49To72(bits)
            assertEquals(9, frame.size)
            val decoded = DmrAmbeFec.decode72To49(frame)
            assertArrayEquals(bits, decoded)
        }
    }

    @Test
    fun roundTrip_deterministicRandomFrames() {
        val random = Random(0x48414D44)
        repeat(200) {
            val bits = ByteArray(49) { random.nextInt(2).toByte() }
            val frame = DmrAmbeFec.encode49To72(bits)
            val decoded = DmrAmbeFec.decode72To49(frame)
            assertArrayEquals(bits, decoded)
            val second = DmrAmbeFec.encode49To72(decoded)
            assertArrayEquals(frame, second)
        }
    }

    @Test
    fun referenceVectorsFromDmrUtilsAlgorithm() {
        // Vectors computed with the standalone DMR 49<->72 reference implementation
        // (Golay(23,12) 0xAE3, C1 pseudo-random modulation, DMR interleave schedule).
        assertEquals("220002040220404400", hex(DmrAmbeFec.encode49To72(ByteArray(49) { 0 })))
        assertEquals("DDDDFFFFDFBFBBFFBB", hex(DmrAmbeFec.encode49To72(ByteArray(49) { 1 })))
        assertEquals("3A5C3E587A1CF83870", hex(DmrAmbeFec.encode49To72(ByteArray(49) { (it % 2).toByte() })))
        assertEquals("528976CB30E9DE25D6", hex(DmrAmbeFec.encode49To72(ByteArray(49) { ((it / 2) % 2).toByte() })))
        assertArrayEquals(
            ByteArray(49) { ((it / 2) % 2).toByte() },
            DmrAmbeFec.decode72To49(hexToBytes("528976CB30E9DE25D6"))
        )
    }

    private fun hexToBytes(text: String): ByteArray =
        ByteArray(text.length / 2) { text.substring(it * 2, it * 2 + 2).toInt(16).toByte() }

    @Test
    fun tripleDecodeUsesNineByteOffsets() {
        val a = ByteArray(49) { (it % 2).toByte() }
        val b = ByteArray(49) { ((it / 2) % 2).toByte() }
        val c = ByteArray(49) { ((it / 3) % 2).toByte() }
        val payload = DmrAmbeFec.encode49To72(a) + DmrAmbeFec.encode49To72(b) + DmrAmbeFec.encode49To72(c)
        val decoded = DmrAmbeFec.decodeTripleToBits(payload)
        assertArrayEquals(a, decoded[0])
        assertArrayEquals(b, decoded[1])
        assertArrayEquals(c, decoded[2])
    }

    @Test
    fun allZeroFrameDoesNotContainAllBits() {
        val frame = DmrAmbeFec.encode49To72(ByteArray(49))
        assertTrue(frame.any { it.toInt() != 0 })
        assertFalse(frame.all { it == 0xFF.toByte() })
    }

    private fun hex(bytes: ByteArray): String = bytes.joinToString("") { "%02X".format(it) }
}
