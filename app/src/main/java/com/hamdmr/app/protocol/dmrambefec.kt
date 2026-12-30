package com.hamdmr.app.protocol

/**
 * DMR AMBE+2 3600x2450 on-air framing (72 bits, "mode 33") <-> 49 AMBE parameter bits.
 *
 * The 72-bit on-air frame is de-interleaved into C0..C3 vectors, C1 is demodulated with the
 * AMBE+2 pseudo-random sequence, and the 49 information bits are extracted from C0/C1/C2/C3.
 * The inverse applies Golay(23,12) FEC to C0/C1, modulates C1 and re-interleaves to 9 bytes.
 * Note: decoding extracts the systematic information bits without running Golay error
 * correction on the check bits returned by the network.
 */
object DmrAmbeFec {
    private val R_W = intArrayOf(
        0, 1, 0, 1, 0, 1,
        0, 1, 0, 1, 0, 1,
        0, 1, 0, 1, 0, 1,
        0, 1, 0, 1, 0, 2,
        0, 2, 0, 2, 0, 2,
        0, 2, 0, 2, 0, 2
    )
    private val R_X = intArrayOf(
        23, 10, 22, 9, 21, 8,
        20, 7, 19, 6, 18, 5,
        17, 4, 16, 3, 15, 2,
        14, 1, 13, 0, 12, 10,
        11, 9, 10, 8, 9, 7,
        8, 6, 7, 5, 6, 4
    )
    private val R_Y = intArrayOf(
        0, 2, 0, 2, 0, 2,
        0, 2, 0, 3, 0, 3,
        1, 3, 1, 3, 1, 3,
        1, 3, 1, 3, 1, 3,
        1, 3, 1, 3, 1, 3,
        1, 3, 1, 3, 1, 3
    )
    private val R_Z = intArrayOf(
        5, 3, 4, 2, 3, 1,
        2, 0, 1, 13, 0, 12,
        22, 11, 21, 10, 20, 9,
        19, 8, 18, 7, 17, 6,
        16, 5, 15, 4, 14, 3,
        13, 2, 12, 1, 11, 0
    )

    /**
     * Decodes a 9-byte on-air AMBE frame to 49 bits (values 0/1, index 0 = first parameter bit).
     * The C0/C1 Golay check bits are not used for error correction here; the systematic
     * information bits are extracted after C1 demodulation.
     */
    fun decode72To49(frame: ByteArray, offset: Int = 0): ByteArray {
        require(offset >= 0 && offset + 9 <= frame.size) { "9-byte AMBE frame required" }
        val fr = Array(4) { IntArray(24) }
        for (i in 0 until 36) {
            val bit1 = bitAt(frame, offset, 2 * i)
            val bit0 = bitAt(frame, offset, 2 * i + 1)
            fr[R_W[i]][R_X[i]] = bit1
            fr[R_Y[i]][R_Z[i]] = bit0
        }
        demodulate(fr)
        val out = ByteArray(49)
        var p = 0
        for (j in 23 downTo 12) out[p++] = fr[0][j].toByte()
        for (j in 22 downTo 11) out[p++] = fr[1][j].toByte()
        for (j in 10 downTo 0) out[p++] = fr[2][j].toByte()
        for (j in 13 downTo 0) out[p++] = fr[3][j].toByte()
        return out
    }

    /**
     * Encodes 49 parameter bits (values 0/1, index 0 = first parameter bit) into a 9-byte
     * on-air AMBE frame: Golay FEC, C1 modulation and DMR interleaving.
     */
    fun encode49To72(ambe49: ByteArray): ByteArray {
        require(ambe49.size >= 49) { "49 AMBE parameter bits required" }
        val fr = Array(4) { IntArray(24) }

        // C0: 12 bits + Golay(23,12) + overall parity bit.
        var tmp = 0
        for (i in 11 downTo 0) tmp = (tmp shl 1) or (ambe49[i].toInt() and 1)
        tmp = golay2312(tmp)
        val parityBit = parity(tmp)
        tmp = tmp or (parityBit shl 23)
        for (i in 23 downTo 0) {
            fr[0][i] = tmp and 1
            tmp = tmp ushr 1
        }

        // C1: 12 bits + Golay(23,12), no overall parity.
        tmp = 0
        for (i in 23 downTo 12) tmp = (tmp shl 1) or (ambe49[i].toInt() and 1)
        tmp = golay2312(tmp)
        for (j in 22 downTo 0) {
            fr[1][j] = tmp and 1
            tmp = tmp ushr 1
        }

        // C2: 11 unprotected bits.
        for (j in 10 downTo 0) fr[2][j] = ambe49[34 - j].toInt() and 1

        // C3: 14 unprotected bits.
        for (j in 13 downTo 0) fr[3][j] = ambe49[48 - j].toInt() and 1

        demodulate(fr)
        return interleave(fr)
    }

    /**
     * Decodes a 27-byte ODTP audio payload (three 9-byte frames) into 49-bit frames.
     */
    fun decodeTripleToBits(payload: ByteArray, offset: Int = 0): Array<ByteArray> {
        require(payload.size >= offset + 27) { "27-byte ODTP audio payload required" }
        return Array(3) { index ->
            decode72To49(payload, offset + index * 9)
        }
    }

    private fun demodulate(fr: Array<IntArray>) {
        var foo = 0
        for (i in 23 downTo 12) {
            foo = (foo shl 1) or (fr[0][i] and 1)
        }
        val pr = IntArray(24)
        val full = IntArray(24)
        full[0] = (16 * foo) and 0xFFFF
        for (i in 1..23) {
            full[i] = (173 * full[i - 1] + 13849) and 0xFFFF
            pr[i] = full[i] ushr 15
        }
        var k = 1
        for (j in 22 downTo 0) {
            fr[1][j] = fr[1][j] xor pr[k]
            k++
        }
    }

    private fun interleave(fr: Array<IntArray>): ByteArray {
        val data = ByteArray(9)
        var bitIndex = 0
        for (i in 0 until 36) {
            putBit(data, bitIndex++, fr[R_W[i]][R_X[i]] and 1)
            putBit(data, bitIndex++, fr[R_Y[i]][R_Z[i]] and 1)
        }
        return data
    }

    private fun bitAt(data: ByteArray, offset: Int, bitIndex: Int): Int =
        (data[offset + bitIndex / 8].toInt() ushr (7 - bitIndex % 8)) and 1

    private fun putBit(data: ByteArray, bitIndex: Int, value: Int) {
        if (value != 0) {
            val index = bitIndex / 8
            data[index] = (data[index].toInt() or (1 shl (7 - bitIndex % 8))).toByte()
        }
    }

    private fun golay2312(input: Int): Int {
        var cw = input and 0xFFF
        val original = cw
        for (i in 1..12) {
            if ((cw and 1) != 0) cw = cw xor 0xAE3
            cw = cw ushr 1
        }
        return (cw shl 12) or original
    }

    private fun parity(value: Int): Int {
        var p = value and 0xFF
        p = p xor ((value ushr 8) and 0xFF)
        p = p xor ((value ushr 16) and 0xFF)
        p = p xor (p ushr 4)
        p = p xor (p ushr 2)
        p = p xor (p ushr 1)
        return p and 1
    }
}
