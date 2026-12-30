package com.hamdmr.app.protocol

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone
import kotlin.math.floor
import kotlin.math.round

/**
 * Rewind transport framing used by the BrandMeister Open DMR Terminal Protocol (ODTP).
 * All multi-byte fields are little-endian, except the 8-byte protocol signature.
 */
object Rewind {
    val SIGNATURE = "REWIND01".toByteArray(Charsets.US_ASCII)
    const val HEADER_SIZE = 18

    const val TYPE_KEEP_ALIVE = 0x0000
    const val TYPE_CLOSE = 0x0001
    const val TYPE_CHALLENGE = 0x0002
    const val TYPE_AUTHENTICATION = 0x0003
    const val TYPE_REDIRECTION = 0x0008

    const val TYPE_REPORT = 0x0100
    const val TYPE_BUSY_NOTICE = 0x0200

    const val TYPE_CONFIGURATION = 0x0900
    const val TYPE_SUBSCRIPTION = 0x0901
    const val TYPE_CANCELLING = 0x0902
    const val TYPE_SESSION_POLL = 0x0903
    const val TYPE_DMR_DATA_BASE = 0x0910
    const val TYPE_VOICE_HEADER = TYPE_DMR_DATA_BASE + 1
    const val TYPE_VOICE_TERMINATOR = TYPE_DMR_DATA_BASE + 2
    const val TYPE_DMR_AUDIO_FRAME = 0x0920
    const val TYPE_DMR_EMBEDDED_DATA = 0x0927
    const val TYPE_SUPER_HEADER = 0x0928
    const val TYPE_FAILURE_CODE = 0x0929

    const val TYPE_TERMINAL_WAKEUP = 0x0A04
    const val TYPE_LOCATION_REPORT = 0x0A20
    const val TYPE_LOCATION_REQUEST = 0x0A21

    const val FLAG_NONE = 0
    const val FLAG_REAL_TIME_1 = 1
    const val FLAG_REAL_TIME_2 = 2

    const val SERVICE_OPEN_TERMINAL = 0x21

    const val SESSION_TYPE_PRIVATE_VOICE = 5
    const val SESSION_TYPE_GROUP_VOICE = 7

    fun header(type: Int, flags: Int, sequence: Int, payloadLength: Int): ByteArray {
        val buffer = ByteBuffer.allocate(HEADER_SIZE).order(ByteOrder.LITTLE_ENDIAN)
        buffer.put(SIGNATURE)
        buffer.putShort(type.toShort())
        buffer.putShort(flags.toShort())
        buffer.putInt(sequence)
        buffer.putShort(payloadLength.toShort())
        return buffer.array()
    }

    fun packet(type: Int, flags: Int, sequence: Int, payload: ByteArray): ByteArray {
        val result = ByteArray(HEADER_SIZE + payload.size)
        System.arraycopy(header(type, flags, sequence, payload.size), 0, result, 0, HEADER_SIZE)
        System.arraycopy(payload, 0, result, HEADER_SIZE, payload.size)
        return result
    }

    /**
     * Parses one datagram. Returns null for foreign, truncated or malformed packets.
     */
    fun parse(data: ByteArray, length: Int = data.size): RewindPacket? {
        if (length < HEADER_SIZE) return null
        for (i in SIGNATURE.indices) {
            if (data[i] != SIGNATURE[i]) return null
        }
        val buffer = ByteBuffer.wrap(data, 0, HEADER_SIZE).order(ByteOrder.LITTLE_ENDIAN)
        buffer.position(8)
        val type = buffer.short.toInt() and 0xFFFF
        val flags = buffer.short.toInt() and 0xFFFF
        val sequence = buffer.int.toLong() and 0xFFFFFFFFL
        val payloadLength = buffer.short.toInt() and 0xFFFF
        if (payloadLength > length - HEADER_SIZE) return null
        val payload = data.copyOfRange(HEADER_SIZE, HEADER_SIZE + payloadLength)
        return RewindPacket(type, flags, sequence, payload)
    }
}

data class RewindPacket(
    val type: Int,
    val flags: Int,
    val sequence: Long,
    val payload: ByteArray
)

data class SuperHeader(
    val sessionType: Int,
    val sourceId: Int,
    val destinationId: Int,
    val sourceCall: String,
    val destinationCall: String
)

data class VoiceHeader(
    val destinationId: Int,
    val sourceId: Int,
    val flco: Int
)

data class DmrGpsInfo(
    val latitude: Double,
    val longitude: Double,
    val positionError: Int
)

object OdtpPackets {
    private const val CALL_FIELD_LENGTH = 10
    const val FLCO_GPS_INFO = 8
    /** ETSI 位置误差编码：1 = 误差小于 20 米，7 = 位置未知。 */
    const val POSITION_ERROR_20M = 1
    const val POSITION_ERROR_UNKNOWN = 7

    fun keepAlive(dmrId: Int, description: String, sequence: Int): ByteArray {
        val text = description.toByteArray(Charsets.UTF_8)
        val payload = ByteBuffer.allocate(5 + text.size).order(ByteOrder.LITTLE_ENDIAN)
        payload.putInt(dmrId)
        payload.put(Rewind.SERVICE_OPEN_TERMINAL.toByte())
        payload.put(text)
        return Rewind.packet(Rewind.TYPE_KEEP_ALIVE, Rewind.FLAG_NONE, sequence, payload.array())
    }

    fun authentication(digest: ByteArray, sequence: Int): ByteArray =
        Rewind.packet(Rewind.TYPE_AUTHENTICATION, Rewind.FLAG_NONE, sequence, digest)

    fun configuration(options: Int, sequence: Int): ByteArray {
        val payload = ByteBuffer.allocate(4).order(ByteOrder.LITTLE_ENDIAN).putInt(options).array()
        return Rewind.packet(Rewind.TYPE_CONFIGURATION, Rewind.FLAG_NONE, sequence, payload)
    }

    fun subscription(talkgroupId: Int, sequence: Int, sessionType: Int = Rewind.SESSION_TYPE_GROUP_VOICE): ByteArray {
        val payload = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(sessionType)
            .putInt(talkgroupId)
            .array()
        return Rewind.packet(Rewind.TYPE_SUBSCRIPTION, Rewind.FLAG_NONE, sequence, payload)
    }

    fun cancelling(talkgroupId: Int, sequence: Int, sessionType: Int = Rewind.SESSION_TYPE_GROUP_VOICE): ByteArray {
        val payload = ByteBuffer.allocate(8).order(ByteOrder.LITTLE_ENDIAN)
            .putInt(sessionType)
            .putInt(talkgroupId)
            .array()
        return Rewind.packet(Rewind.TYPE_CANCELLING, Rewind.FLAG_NONE, sequence, payload)
    }

    fun close(sequence: Int): ByteArray =
        Rewind.packet(Rewind.TYPE_CLOSE, Rewind.FLAG_NONE, sequence, ByteArray(0))

    /** ODTP 终端位置报告：reserved + NMEA 格式 + 长度 + 以 0 结尾的 NMEA 文本 */
    fun locationReport(
        latitude: Double,
        longitude: Double,
        sequence: Int,
        timestamp: Long = System.currentTimeMillis()
    ): ByteArray {
        val nmea = nmeaRmc(latitude, longitude, timestamp).toByteArray(Charsets.US_ASCII)
        val payload = ByteBuffer.allocate(11 + nmea.size).order(ByteOrder.LITTLE_ENDIAN)
        payload.putInt(0)
        payload.putInt(0) // LOCATION_FORMAT_NMEA
        payload.putShort((nmea.size + 1).toShort())
        payload.put(nmea)
        payload.put(0)
        return Rewind.packet(Rewind.TYPE_LOCATION_REPORT, Rewind.FLAG_NONE, sequence, payload.array())
    }

    fun parseLocationReport(payload: ByteArray): DmrGpsInfo? {
        if (payload.size < 11) return null
        val buffer = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
        buffer.int // reserved
        if (buffer.int != 0) return null // LOCATION_FORMAT_NMEA
        val length = buffer.short.toInt() and 0xFFFF
        if (length <= 0 || length > payload.size - 10) return null
        var textLength = 0
        while (textLength < length && payload[10 + textLength].toInt() != 0) textLength++
        if (textLength == 0) return null
        return parseNmeaRmc(String(payload, 10, textLength, Charsets.US_ASCII))
    }

    private fun parseNmeaRmc(sentence: String): DmrGpsInfo? {
        val text = sentence.trim()
        val star = text.indexOf('*')
        if (!text.startsWith("$") || star < 0 || star + 3 > text.length) return null
        val body = text.substring(1, star)
        val receivedChecksum = text.substring(star + 1, star + 3).toIntOrNull(16) ?: return null
        var checksum = 0
        for (byte in body.toByteArray(Charsets.US_ASCII)) checksum = checksum xor (byte.toInt() and 0xFF)
        if (checksum != receivedChecksum) return null
        val fields = body.split(',')
        if (fields.size < 7 || (fields[0] != "GPRMC" && fields[0] != "GNRMC") || fields[2] != "A") {
            return null
        }
        val latitude = parseNmeaCoordinate(fields[3], fields[4], true) ?: return null
        val longitude = parseNmeaCoordinate(fields[5], fields[6], false) ?: return null
        return DmrGpsInfo(latitude, longitude, POSITION_ERROR_UNKNOWN)
    }

    private fun parseNmeaCoordinate(raw: String, hemisphere: String, latitude: Boolean): Double? {
        val value = raw.toDoubleOrNull() ?: return null
        val degrees = floor(value / 100.0).toInt()
        val minutes = value - degrees * 100.0
        if (minutes < 0.0 || minutes >= 60.0) return null
        val sign = when {
            latitude && hemisphere == "N" -> 1.0
            latitude && hemisphere == "S" -> -1.0
            !latitude && hemisphere == "E" -> 1.0
            !latitude && hemisphere == "W" -> -1.0
            else -> return null
        }
        val decimal = degrees + minutes / 60.0
        val limit = if (latitude) 90.0 else 180.0
        return if (decimal <= limit) sign * decimal else null
    }

    fun nmeaRmc(latitude: Double, longitude: Double, timestamp: Long = System.currentTimeMillis()): String {
        val date = Date(timestamp)
        val time = SimpleDateFormat("HHmmss", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(date)
        val day = SimpleDateFormat("ddMMyy", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(date)
        val latHemisphere = if (latitude >= 0) "N" else "S"
        val lonHemisphere = if (longitude >= 0) "E" else "W"
        val body = "GPRMC,$time,A,${nmeaCoordinate(latitude, true)},$latHemisphere," +
            "${nmeaCoordinate(longitude, false)},$lonHemisphere,0.0,0.0,$day,,"
        var checksum = 0
        for (byte in body.toByteArray(Charsets.US_ASCII)) checksum = checksum xor (byte.toInt() and 0xFF)
        return "\$${body}*${String.format(Locale.US, "%02X", checksum)}"
    }

    private fun nmeaCoordinate(value: Double, latitude: Boolean): String {
        val absolute = kotlin.math.abs(value)
        var degrees = floor(absolute).toInt()
        var minutes = round((absolute - degrees) * 60.0 * 10_000.0) / 10_000.0
        if (minutes >= 60.0) {
            degrees++
            minutes = 0.0
        }
        val degreeWidth = if (latitude) 2 else 3
        return String.format(Locale.US, "%0${degreeWidth}d%07.4f", degrees, minutes)
    }

    fun busyNotice(sequence: Int): ByteArray =
        Rewind.packet(Rewind.TYPE_BUSY_NOTICE, Rewind.FLAG_NONE, sequence, ByteArray(0))

    /**
     * DMR Voice Header LC: FLCO, FID, Service Options, Destination (24-bit BE),
     * Source (24-bit BE), CRC (zeroed, ignored by the server).
     */
    fun voiceHeader(talkgroupId: Int, sourceId: Int, sequence: Int): ByteArray {
        val lc = ByteArray(12)
        lc[0] = 0
        lc[1] = 0
        lc[2] = 0
        lc[3] = (talkgroupId ushr 16).toByte()
        lc[4] = (talkgroupId ushr 8).toByte()
        lc[5] = talkgroupId.toByte()
        lc[6] = (sourceId ushr 16).toByte()
        lc[7] = (sourceId ushr 8).toByte()
        lc[8] = sourceId.toByte()
        return Rewind.packet(Rewind.TYPE_VOICE_HEADER, Rewind.FLAG_REAL_TIME_1, sequence, lc)
    }

    fun audioFrame(ambe27: ByteArray, sequence: Int): ByteArray {
        require(ambe27.size == 27) { "ODTP audio frame must contain three 9-byte AMBE frames" }
        return Rewind.packet(Rewind.TYPE_DMR_AUDIO_FRAME, Rewind.FLAG_REAL_TIME_1, sequence, ambe27)
    }

    fun voiceTerminator(sequence: Int): ByteArray =
        Rewind.packet(Rewind.TYPE_VOICE_TERMINATOR, Rewind.FLAG_REAL_TIME_1, sequence, ByteArray(0))

    /**
     * ETSI TS 102 361-2 §7.1.1.3 GPS Info LC PDU（9 字节 / 72 bit）。
     * Octet 0: PF(1) + Reserved(1) + FLCO(6)=001000；Octet 1: FID=0；
     * Octet 2..8: Reserved(4) + Position Error(3) + Longitude(25) + Latitude(24)。
     */
    fun encodeGpsLc(
        latitude: Double,
        longitude: Double,
        positionError: Int = POSITION_ERROR_20M
    ): ByteArray {
        val lonScale = 1L shl 25
        val latScale = 1L shl 24
        var lonRaw = Math.round(longitude * lonScale / 360.0)
        var latRaw = Math.round(latitude * latScale / 180.0)
        lonRaw = lonRaw.coerceIn(-(1L shl 24), (1L shl 24) - 1L)
        latRaw = latRaw.coerceIn(-(1L shl 23), (1L shl 23) - 1L)
        val pe = positionError.coerceIn(0, 7).toLong()
        val payload = (pe shl 49) or
            ((lonRaw and 0x1FFFFFFL) shl 24) or
            (latRaw and 0xFFFFFFL)
        val lc = ByteArray(9)
        lc[0] = FLCO_GPS_INFO.toByte()
        lc[1] = 0
        for (i in 0 until 7) {
            lc[2 + i] = (payload ushr (48 - i * 8)).toByte()
        }
        return lc
    }

    fun decodeGpsLc(data: ByteArray, offset: Int = 0): DmrGpsInfo? {
        if (offset < 0 || data.size - offset < 9) return null
        if ((data[offset].toInt() and 0x3F) != FLCO_GPS_INFO) return null
        if ((data[offset + 1].toInt() and 0xFF) != 0) return null
        var payload = 0L
        for (i in 0 until 7) {
            payload = (payload shl 8) or (data[offset + 2 + i].toLong() and 0xFF)
        }
        val positionError = ((payload ushr 49) and 0x7L).toInt()
        if (positionError == POSITION_ERROR_UNKNOWN) return null
        val lonRaw = ((payload ushr 24) and 0x1FFFFFFL).let {
            if ((it and 0x1000000L) != 0L) it - 0x2000000L else it
        }
        val latRaw = (payload and 0xFFFFFFL).let {
            if ((it and 0x800000L) != 0L) it - 0x1000000L else it
        }
        val latitude = latRaw * 180.0 / (1L shl 24).toDouble()
        val longitude = lonRaw * 360.0 / (1L shl 25).toDouble()
        if (latitude < -90.0 || latitude > 90.0 || longitude < -180.0 || longitude > 180.0) return null
        return DmrGpsInfo(latitude, longitude, positionError)
    }

    /**
     * DVSwitch STFU 的 TalkerAlias::send() 使用 9 字节原始 LC 发送 DMR_EMBEDDED_DATA。
     * 空口所需的 CRC5 和 EMB 编码由服务器生成，客户端不能追加第 10 字节。
     */
    fun embeddedGps(
        latitude: Double,
        longitude: Double,
        sequence: Int,
        positionError: Int = POSITION_ERROR_20M
    ): ByteArray {
        val lc = encodeGpsLc(latitude, longitude, positionError)
        return Rewind.packet(
            Rewind.TYPE_DMR_EMBEDDED_DATA,
            Rewind.FLAG_REAL_TIME_1,
            sequence,
            lc
        )
    }

    /**
     * 解析 ODTP 内嵌数据中的 GPS Info LC。兼容 LC 位于第 0 字节或第 1 字节的 10 字节布局。
     */
    fun embeddedGpsLcOffset(payload: ByteArray): Int? {
        for (offset in 0..1) {
            if (decodeGpsLc(payload, offset) != null) return offset
        }
        return null
    }

    fun parseEmbeddedGps(payload: ByteArray): DmrGpsInfo? {
        val offset = embeddedGpsLcOffset(payload) ?: return null
        return decodeGpsLc(payload, offset)
    }

    fun authDigest(salt: ByteArray, password: String): ByteArray {
        val digest = java.security.MessageDigest.getInstance("SHA-256")
        digest.update(salt)
        digest.update(password.toByteArray(Charsets.UTF_8))
        return digest.digest()
    }

    fun parseSuperHeader(payload: ByteArray): SuperHeader? {
        // 协议固定为 3 个 LE Int，后接两个 10 字节字符串；短包按剩余长度宽容读取
        if (payload.size < 12) return null
        val buffer = ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN)
        val sessionType = buffer.int
        val sourceId = buffer.int
        val destinationId = buffer.int
        val sourceCall = readCallField(payload, 12)
        val destinationOffset = 12 + CALL_FIELD_LENGTH
        val destinationCall = readCallField(payload, destinationOffset)
        return SuperHeader(sessionType, sourceId, destinationId, sourceCall, destinationCall)
    }

    fun parseVoiceHeader(payload: ByteArray): VoiceHeader? {
        if (payload.size < 9) return null
        val flco = payload[0].toInt() and 0x3F
        val destination = ((payload[3].toInt() and 0xFF) shl 16) or
            ((payload[4].toInt() and 0xFF) shl 8) or
            (payload[5].toInt() and 0xFF)
        val source = ((payload[6].toInt() and 0xFF) shl 16) or
            ((payload[7].toInt() and 0xFF) shl 8) or
            (payload[8].toInt() and 0xFF)
        return VoiceHeader(destination, source, flco)
    }

    fun parseFailureCode(payload: ByteArray): Int? {
        if (payload.size < 4) return null
        return ByteBuffer.wrap(payload).order(ByteOrder.LITTLE_ENDIAN).int
    }

    private fun readCallField(payload: ByteArray, offset: Int, maxLen: Int = CALL_FIELD_LENGTH): String {
        if (offset >= payload.size || maxLen <= 0) return ""
        var end = offset
        val limit = minOf(offset + maxLen, payload.size)
        while (end < limit && payload[end].toInt() != 0) {
            end++
        }
        return String(payload, offset, end - offset, Charsets.UTF_8).trim()
    }
}
