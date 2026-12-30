package com.hamdmr.app.protocol

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.security.MessageDigest

class RewindPacketTest {
    @Test
    fun header_isLittleEndianWithSignature() {
        val packet = Rewind.header(Rewind.TYPE_SUBSCRIPTION, Rewind.FLAG_REAL_TIME_1, 0x01020304, 8)
        assertEquals(18, packet.size)
        assertArrayEquals("REWIND01".toByteArray(), packet.copyOfRange(0, 8))
        assertEquals(0x01, packet[8].toInt() and 0xFF) // type 0x0901 LE -> 0x01, 0x09
        assertEquals(0x09, packet[9].toInt() and 0xFF)
        assertEquals(0x01, packet[10].toInt() and 0xFF) // flags 0x0001 LE
        assertEquals(0x00, packet[11].toInt() and 0xFF)
        assertEquals(0x04, packet[12].toInt() and 0xFF) // sequence LE
        assertEquals(0x03, packet[13].toInt() and 0xFF)
        assertEquals(0x02, packet[14].toInt() and 0xFF)
        assertEquals(0x01, packet[15].toInt() and 0xFF)
        assertEquals(0x08, packet[16].toInt() and 0xFF) // payload length 8 LE
        assertEquals(0x00, packet[17].toInt() and 0xFF)
    }

    @Test
    fun parse_roundTrip() {
        val payload = byteArrayOf(7, 0, 0, 0, 91, 0, 0, 0)
        val raw = Rewind.packet(Rewind.TYPE_SUBSCRIPTION, Rewind.FLAG_NONE, 42, payload)
        val parsed = Rewind.parse(raw)
        assertNotNull(parsed)
        assertEquals(Rewind.TYPE_SUBSCRIPTION, parsed!!.type)
        assertEquals(0, parsed.flags)
        assertEquals(42L, parsed.sequence)
        assertArrayEquals(payload, parsed.payload)
    }

    @Test
    fun parse_rejectsForeignAndTruncatedPackets() {
        val raw = Rewind.packet(Rewind.TYPE_KEEP_ALIVE, 0, 0, ByteArray(0))
        val foreign = raw.copyOf().also { it[0] = 'X'.code.toByte() }
        assertNull(Rewind.parse(foreign))
        assertNull(Rewind.parse(raw, 10))

        val tooLong = ByteBuffer.allocate(20).order(ByteOrder.LITTLE_ENDIAN)
            .put("REWIND01".toByteArray()).putShort(0).putShort(0).putInt(0).putShort(10)
            .put(byteArrayOf(1, 2)).array()
        assertNull(Rewind.parse(tooLong))
    }

    @Test
    fun authenticationDigest_matchesSha256SaltPlusPassword() {
        // SHA-256("abc") is a standard NIST test vector.
        val digest = OdtpPackets.authDigest("a".toByteArray(), "bc")
        assertEquals(
            "ba7816bf8f01cfea414140de5dae2223b00361a396177a9cb410ff61f20015ad",
            digest.joinToString("") { "%02x".format(it) }
        )
    }

    @Test
    fun keepAlive_containsVersionData() {
        val raw = OdtpPackets.keepAlive(4601234, "HamDMR/1.0.0", 7)
        val parsed = Rewind.parse(raw)!!
        assertEquals(Rewind.TYPE_KEEP_ALIVE, parsed.type)
        assertEquals(0, parsed.flags)
        assertEquals(7L, parsed.sequence)
        val buffer = ByteBuffer.wrap(parsed.payload).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(4601234, buffer.int)
        assertEquals(Rewind.SERVICE_OPEN_TERMINAL, buffer.get().toInt() and 0xFF)
        val description = String(parsed.payload, 5, parsed.payload.size - 5, Charsets.UTF_8)
        assertEquals("HamDMR/1.0.0", description)
    }

    @Test
    fun subscription_andCancellingPayloads() {
        val sub = Rewind.parse(OdtpPackets.subscription(460, 10))!!
        assertEquals(Rewind.TYPE_SUBSCRIPTION, sub.type)
        assertEquals(Rewind.SESSION_TYPE_GROUP_VOICE, ByteBuffer.wrap(sub.payload).order(ByteOrder.LITTLE_ENDIAN).int)
        assertEquals(460, ByteBuffer.wrap(sub.payload).order(ByteOrder.LITTLE_ENDIAN).let { it.int; it.int })
        val cancel = Rewind.parse(OdtpPackets.cancelling(91, 11))!!
        assertEquals(Rewind.TYPE_CANCELLING, cancel.type)
        assertEquals(91, ByteBuffer.wrap(cancel.payload).order(ByteOrder.LITTLE_ENDIAN).let { it.int; it.int })
    }

    @Test
    fun voiceHeader_usesDmrLcLayout() {
        val parsedPacket = Rewind.parse(OdtpPackets.voiceHeader(460, 4601234, 1))!!
        assertEquals(Rewind.TYPE_VOICE_HEADER, parsedPacket.type)
        assertEquals(Rewind.FLAG_REAL_TIME_1, parsedPacket.flags)
        assertEquals(12, parsedPacket.payload.size)
        // FLCO/FID/Service options
        assertEquals(0, parsedPacket.payload[0].toInt())
        assertEquals(0, parsedPacket.payload[1].toInt())
        assertEquals(0, parsedPacket.payload[2].toInt())
        // 460 = 0x0001CC big-endian 24-bit
        assertEquals(0x00, parsedPacket.payload[3].toInt() and 0xFF)
        assertEquals(0x01, parsedPacket.payload[4].toInt() and 0xFF)
        assertEquals(0xCC, parsedPacket.payload[5].toInt() and 0xFF)
        val parsed = OdtpPackets.parseVoiceHeader(parsedPacket.payload)!!
        assertEquals(460, parsed.destinationId)
        assertEquals(4601234, parsed.sourceId)
    }

    @Test
    fun audioFrame_isTwentySevenBytesRealTime() {
        val payload = ByteArray(27) { it.toByte() }
        val parsed = Rewind.parse(OdtpPackets.audioFrame(payload, 5))!!
        assertEquals(Rewind.TYPE_DMR_AUDIO_FRAME, parsed.type)
        assertEquals(Rewind.FLAG_REAL_TIME_1, parsed.flags)
        assertEquals(5L, parsed.sequence)
        assertArrayEquals(payload, parsed.payload)

        val terminator = Rewind.parse(OdtpPackets.voiceTerminator(6))!!
        assertEquals(Rewind.TYPE_VOICE_TERMINATOR, terminator.type)
        assertEquals(Rewind.FLAG_REAL_TIME_1, terminator.flags)
        assertEquals(0, terminator.payload.size)
    }

    @Test
    fun superHeader_parsesIdsAndCallsigns() {
        val payload = ByteBuffer.allocate(36).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(Rewind.SESSION_TYPE_GROUP_VOICE)
            .putInt(4601234)
            .putInt(460)
            .put("BG7ABC\u0000\u0000\u0000\u0000".toByteArray())
            .put("China\u0000\u0000\u0000\u0000\u0000".toByteArray())
            .array()
        val header = OdtpPackets.parseSuperHeader(payload)!!
        assertEquals(Rewind.SESSION_TYPE_GROUP_VOICE, header.sessionType)
        assertEquals(4601234, header.sourceId)
        assertEquals(460, header.destinationId)
        assertEquals("BG7ABC", header.sourceCall)
        assertEquals("China", header.destinationCall)
    }

    @Test
    fun failureCode_parsesLittleEndian() {
        val code = OdtpPackets.parseFailureCode(byteArrayOf(0x05, 0x00, 0x00, 0x00))
        assertEquals(5, code)
        assertNull(OdtpPackets.parseFailureCode(ByteArray(0)))
    }

    @Test
    fun gpsInfoLc_encodesAndDecodesCoordinates() {
        val lc = OdtpPackets.encodeGpsLc(39.9042, 116.4074)
        assertEquals(9, lc.size)
        assertEquals(0x08, lc[0].toInt() and 0xFF)
        assertEquals(0, lc[1].toInt())
        val decoded = OdtpPackets.decodeGpsLc(lc)
        assertNotNull(decoded)
        assertEquals(39.9042, decoded!!.latitude, 1e-5)
        assertEquals(116.4074, decoded.longitude, 1e-5)
        assertEquals(OdtpPackets.POSITION_ERROR_20M, decoded.positionError)

        val southWest = OdtpPackets.decodeGpsLc(OdtpPackets.encodeGpsLc(-33.8688, -151.2093))!!
        assertEquals(-33.8688, southWest.latitude, 1e-5)
        assertEquals(-151.2093, southWest.longitude, 1e-5)
    }

    @Test
    fun embeddedGps_matchesReferenceNineByteRealTimePayload() {
        val raw = OdtpPackets.embeddedGps(39.9042, 116.4074, 9)
        val parsed = Rewind.parse(raw)
        assertNotNull(parsed)
        assertEquals(Rewind.TYPE_DMR_EMBEDDED_DATA, parsed!!.type)
        assertEquals(Rewind.FLAG_REAL_TIME_1, parsed.flags)
        assertEquals(9L, parsed.sequence)
        assertEquals(9, parsed.payload.size)
        val lc = OdtpPackets.encodeGpsLc(39.9042, 116.4074)
        assertArrayEquals(lc, parsed.payload)
        val info = OdtpPackets.parseEmbeddedGps(parsed.payload)
        assertNotNull(info)
        assertEquals(39.9042, info!!.latitude, 1e-5)
        assertEquals(116.4074, info.longitude, 1e-5)
    }

    @Test
    fun homebrewVoiceFlags_selectEmbeddedDataFrames() {
        for (sequence in 1..4) {
            assertEquals(sequence, HomebrewPackets.embeddedVoiceSequence(0x80 or sequence))
        }
        assertNull(HomebrewPackets.embeddedVoiceSequence(0x90)) // A 帧语音同步
        assertNull(HomebrewPackets.embeddedVoiceSequence(0x85)) // F 帧不携带内嵌 LC
        assertNull(HomebrewPackets.embeddedVoiceSequence(0xA1)) // 语音头数据帧
    }

    @Test
    fun homebrewEmbeddedLc_reassemblesFourVoiceFrames() {
        val lc = OdtpPackets.encodeGpsLc(39.9042, 116.4074)
        val frames = DmrEmbeddedLcDecoder.encodeVoiceFrames(lc)
        assertEquals(4, frames.size)
        val decoder = DmrEmbeddedLcDecoder()
        val ambe = ByteArray(27) { (it * 7 + 3).toByte() }
        val expectedEmb = intArrayOf(0x1391, 0x1774, 0x1774, 0x1507)
        var decoded: ByteArray? = null
        for (index in 0 until 4) {
            val burst = DmrBurstCodec.packEmbeddedVoicePayload(ambe, frames[index], index + 1)
            assertArrayEquals(ambe, DmrBurstCodec.extractAmbe27(burst, 0))
            val emb0 = ((burst[13].toInt() and 0x0F) shl 4) or ((burst[14].toInt() and 0xF0) ushr 4)
            val emb1 = ((burst[18].toInt() and 0x0F) shl 4) or ((burst[19].toInt() and 0xF0) ushr 4)
            assertEquals(expectedEmb[index], (emb0 shl 8) or emb1)
            decoded = decoder.addVoiceFrame(burst, 0, index + 1)
            if (index < 3) assertNull(decoded)
        }
        assertArrayEquals(lc, decoded)
        val gps = OdtpPackets.decodeGpsLc(decoded!!)
        assertNotNull(gps)
        assertEquals(39.9042, gps!!.latitude, 1e-5)
        assertEquals(116.4074, gps.longitude, 1e-5)

        // 缺少一个片段时不能输出伪造位置。
        val incomplete = DmrEmbeddedLcDecoder()
        incomplete.addVoiceFrame(frames[0], 0, 1)
        incomplete.addVoiceFrame(frames[1], 0, 2)
        assertNull(incomplete.addVoiceFrame(frames[3], 0, 4))
    }

    @Test
    fun locationReport_usesStandardTypeAndNullTerminatedNmea() {
        val nmea = OdtpPackets.nmeaRmc(39.9042, 116.4074, 0L)
        assertEquals('$', nmea.first())
        val body = nmea.substringBeforeLast('*').removePrefix("$")
        assertEquals("GPRMC,000000,A,3954.2520,N,11624.4440,E,0.0,0.0,010170,,", body)
        val checksum = body.toByteArray(Charsets.US_ASCII)
            .fold(0) { value, byte -> value xor (byte.toInt() and 0xFF) }
        assertEquals("%02X".format(checksum), nmea.substringAfterLast('*'))

        val parsed = Rewind.parse(OdtpPackets.locationReport(39.9042, 116.4074, 12, 0L))!!
        assertEquals(Rewind.TYPE_LOCATION_REPORT, parsed.type)
        assertEquals(Rewind.FLAG_NONE, parsed.flags)
        assertEquals(12L, parsed.sequence)
        val buffer = ByteBuffer.wrap(parsed.payload).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(0, buffer.int)
        assertEquals(0, buffer.int)
        assertEquals(nmea.length + 1, buffer.short.toInt() and 0xFFFF)
        assertEquals(nmea, String(parsed.payload, 10, nmea.length, Charsets.US_ASCII))
        assertEquals(0, parsed.payload.last().toInt())
        val location = OdtpPackets.parseLocationReport(parsed.payload)
        assertNotNull(location)
        assertEquals(39.9042, location!!.latitude, 1e-5)
        assertEquals(116.4074, location.longitude, 1e-5)
    }

    @Test
    fun locationReport_parsesReferenceNmeaAndRejectsBadChecksum() {
        fun payloadFor(nmea: String): ByteArray {
            val bytes = nmea.toByteArray(Charsets.US_ASCII)
            return ByteBuffer.allocate(11 + bytes.size).order(ByteOrder.LITTLE_ENDIAN).apply {
                putInt(0)
                putInt(0)
                putShort((bytes.size + 1).toShort())
                put(bytes)
                put(0)
            }.array()
        }

        val nmea = "\$GPRMC,123519,A,4807.038,N,01131.000,E,022.4,084.4,230394,003.1,W*6A"
        val info = OdtpPackets.parseLocationReport(payloadFor(nmea))
        assertNotNull(info)
        assertEquals(48.1173, info!!.latitude, 1e-6)
        assertEquals(11.5166667, info.longitude, 1e-6)
        val corrupted = nmea.replace("4807.038", "4807.039")
        assertNull(OdtpPackets.parseLocationReport(payloadFor(corrupted)))
    }

    @Test
    fun sha256ReferenceMatchesJdk() {
        val expected = MessageDigest.getInstance("SHA-256").digest("salt:secret".toByteArray())
        assertArrayEquals(expected, OdtpPackets.authDigest("salt".toByteArray(), ":secret"))
    }
}
