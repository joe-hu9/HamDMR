package com.hamdmr.app.protocol

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketException
import java.net.SocketTimeoutException

enum class LinkState {
    DISCONNECTED,
    CONNECTING,
    AUTHENTICATING,
    SUBSCRIBING,
    READY
}

data class ConnectionConfig(
    val host: String,
    val port: Int = OdtpClient.DEFAULT_PORT,
    val dmrId: Int,
    val password: String,
    val talkgroupId: Int,
    val homebrew: Boolean = false,
    val callsign: String = "",
    val homebrewOptions: String = "",
    /** 自定义服务器独立的通话组列表（已写入静态组与新建通话组），接收时放行 */
    val serverTalkgroupIds: Set<Int> = emptySet()
)

interface DmrClient {
    val linkState: LinkState
    fun connect(config: ConnectionConfig)
    fun disconnect()
    fun changeTalkgroup(newTalkgroupId: Int)
    fun startVoice(talkgroupId: Int, sourceId: Int): Boolean
    fun sendAudio(ambe27: ByteArray): Boolean
    fun endVoice(): Boolean
    fun sendGpsLocation(latitude: Double, longitude: Double): Boolean

    /** ODTP 标准终端位置报告（NMEA）；不支持的客户端返回 false */
    fun sendLocationReport(latitude: Double, longitude: Double): Boolean = false
}

interface OdtpListener {
    fun onStateChanged(state: LinkState, detail: String)
    fun onServerReport(text: String)
    fun onCallHeader(sourceId: Int, destinationId: Int, callsign: String?)
    fun onAudioFrame(payload: ByteArray)
    fun onCallEnd()
    fun onBusyNotice()
    fun onFailure(message: String)
    fun onInCallGps(latitude: Double, longitude: Double)
    fun onTalkerAlias(alias: String) {}
}

/**
 * BrandMeister ODTP (Rewind over UDP) client.
 *
 * Handshake: KEEP_ALIVE -> CHALLENGE -> AUTHENTICATION(SHA-256(salt + password)) -> KEEP_ALIVE,
 * then SUBSCRIPTION (group voice) -> SUBSCRIPTION ack. The client sends KEEP_ALIVE every 5 s.
 * Routine and real-time traffic use separate 32-bit sequence counters.
 */
class OdtpClient(
    private val scope: CoroutineScope,
    private val listener: OdtpListener,
    private val description: String = "HamDMR/1.0.0"
) : DmrClient {
    companion object {
        const val DEFAULT_PORT = 54006
        const val KEEP_ALIVE_INTERVAL_MS = 5_000L
        const val CONNECT_TIMEOUT_MS = 15_000L
        const val AUTH_TIMEOUT_MS = 10_000L
        const val SUBSCRIBE_TIMEOUT_MS = 12_000L
        const val SERVER_TIMEOUT_MS = 25_000L
        const val SWITCH_RESEND_INTERVAL_MS = 1_500L
        const val SWITCH_RETRY_WINDOW_MS = 20_000L
        private const val MAX_AUTH_ATTEMPTS = 5
        /** 同一轮 Talker Alias 文本块的有效时间，超时视为残包丢弃 */
        private const val ALIAS_STALE_MS = 15_000L
    }

    private val lock = Any()
    private var socket: DatagramSocket? = null
    private var running = false
    private var generation = 0
    private var state = LinkState.DISCONNECTED
    private var config: ConnectionConfig? = null
    private var currentTalkgroupId = 0
    private var routineSequence = 0
    private var realtimeSequence = 0
    private var receiverJob: Job? = null
    private var timerJob: Job? = null
    private var connectStartedAt = 0L
    private var authSentAt = 0L
    private var subscribeSentAt = 0L
    private var lastKeepAliveSentAt = 0L
    private var lastServerPacketAt = 0L
    private var pendingAuth = false
    private var authAttempts = 0
    private var pendingSubTalkgroup = 0
    private var pendingCancelTalkgroupId = 0
    private var switchStartedAt = 0L
    private var lastSwitchSendAt = 0L

    @Volatile
    override var linkState: LinkState = LinkState.DISCONNECTED
        private set

    override fun connect(newConfig: ConnectionConfig) {
        stopInternal(notify = true)
        val newGeneration: Int
        synchronized(lock) {
            generation++
            newGeneration = generation
            config = newConfig.copy(password = newConfig.password.trim())
            currentTalkgroupId = newConfig.talkgroupId
            routineSequence = 0
            realtimeSequence = 0
            authAttempts = 0
            pendingAuth = false
            pendingSubTalkgroup = 0
            pendingCancelTalkgroupId = 0
            switchStartedAt = 0L
            lastSwitchSendAt = 0L
            connectStartedAt = nowMs()
            lastServerPacketAt = nowMs()
            state = LinkState.CONNECTING
            linkState = LinkState.CONNECTING
        }
        listener.onStateChanged(LinkState.CONNECTING, "正在连接 ${newConfig.host}:${newConfig.port}")

        scope.launch(Dispatchers.IO) {
            try {
                val address = InetAddress.getByName(newConfig.host)
                val newSocket = DatagramSocket()
                newSocket.connect(InetSocketAddress(address, newConfig.port))
                val accepted = synchronized(lock) {
                    if (generation != newGeneration) {
                        false
                    } else {
                        socket = newSocket
                        running = true
                        true
                    }
                }
                if (!accepted) {
                    runCatching { newSocket.close() }
                    return@launch
                }
                sendKeepAlive(newGeneration)
                receiverJob = scope.launch(Dispatchers.IO) { receiveLoop(newGeneration) }
                timerJob = scope.launch(Dispatchers.IO) { timerLoop(newGeneration) }
            } catch (t: Throwable) {
                fail(newGeneration, "连接失败：${t.message ?: "无法访问服务器"}")
            }
        }
    }

    override fun disconnect() {
        stopInternal(notify = true)
    }

    /**
     * Switches the subscribed group. When ready, subscribes to the new group and cancels the old
     * one; otherwise the new group is used on the next connection.
     */
    override fun changeTalkgroup(newTalkgroupId: Int) {
        val oldTalkgroupId: Int
        val gen: Int
        val sendNow: Boolean
        synchronized(lock) {
            oldTalkgroupId = currentTalkgroupId
            currentTalkgroupId = newTalkgroupId
            gen = generation
            sendNow = running && state == LinkState.READY && newTalkgroupId > 0
            if (sendNow) {
                pendingSubTalkgroup = newTalkgroupId
                pendingCancelTalkgroupId =
                    if (oldTalkgroupId > 0 && oldTalkgroupId != newTalkgroupId) oldTalkgroupId else 0
                switchStartedAt = nowMs()
                lastSwitchSendAt = switchStartedAt
            }
        }
        if (!sendNow) return
        sendRoutine(gen) { seq -> OdtpPackets.subscription(newTalkgroupId, seq) }
        if (oldTalkgroupId > 0 && oldTalkgroupId != newTalkgroupId) {
            sendRoutine(gen) { seq -> OdtpPackets.cancelling(oldTalkgroupId, seq) }
        }
    }

    /**
     * Sends a group voice header three times, matching BrandMeister's reference players.
     */
    override fun startVoice(talkgroupId: Int, sourceId: Int): Boolean {
        if (linkState != LinkState.READY) return false
        val gen = synchronized(lock) { generation }
        var ok = true
        repeat(3) {
            ok = sendRealtime(gen) { seq ->
                OdtpPackets.voiceHeader(talkgroupId, sourceId, seq)
            } && ok
        }
        return ok
    }

    override fun sendAudio(ambe27: ByteArray): Boolean {
        if (ambe27.size != 27) return false
        val gen = synchronized(lock) { generation }
        return sendRealtime(gen) { seq -> OdtpPackets.audioFrame(ambe27, seq) }
    }

    override fun endVoice(): Boolean {
        val gen = synchronized(lock) { generation }
        return sendRealtime(gen) { seq -> OdtpPackets.voiceTerminator(seq) }
    }

    /**
     * 在语音通话期间发送本机 GPS（DMR Embedded Data / GPS Info LC）。
     */
    override fun sendGpsLocation(latitude: Double, longitude: Double): Boolean {
        val gen = synchronized(lock) { generation }
        return sendRealtime(gen) { seq ->
            OdtpPackets.embeddedGps(latitude, longitude, seq)
        }
    }

    override fun sendLocationReport(latitude: Double, longitude: Double): Boolean {
        if (linkState != LinkState.READY) return false
        val gen = synchronized(lock) { generation }
        return sendRoutine(gen) { seq ->
            OdtpPackets.locationReport(latitude, longitude, seq)
        }
    }

    private fun receiveLoop(gen: Int) {
        val buffer = ByteArray(2048)
        while (true) {
            val activeSocket: DatagramSocket
            synchronized(lock) {
                if (generation != gen || !running) return
                activeSocket = socket ?: return
            }
            try {
                val datagram = DatagramPacket(buffer, buffer.size)
                activeSocket.receive(datagram)
                if (synchronized(lock) { generation != gen || !running }) return
                val packet = Rewind.parse(buffer, datagram.length) ?: continue
                handlePacket(gen, packet)
            } catch (_: SocketTimeoutException) {
                continue
            } catch (_: SocketException) {
                if (synchronized(lock) { generation == gen && running }) {
                    fail(gen, "网络连接中断")
                }
                return
            } catch (t: Throwable) {
                if (synchronized(lock) { generation == gen && running }) {
                    fail(gen, "接收数据异常：${t.message ?: "未知错误"}")
                }
                return
            }
        }
    }

    private fun timerLoop(gen: Int) {
        while (true) {
            try {
                Thread.sleep(200)
            } catch (_: InterruptedException) {
                return
            }
            val now = nowMs()
            var timeoutMessage: String? = null
            var sendKeepAliveNow = false
            var resendSubscription = 0
            var resendCancellation = 0
            synchronized(lock) {
                if (generation != gen || !running) return
                when (state) {
                    LinkState.CONNECTING -> {
                        if (now - connectStartedAt > CONNECT_TIMEOUT_MS) {
                            timeoutMessage = "连接超时：请检查网络或主服务器"
                        }
                    }
                    LinkState.AUTHENTICATING -> {
                        if (pendingAuth && now - authSentAt > AUTH_TIMEOUT_MS) {
                            timeoutMessage = "认证失败：请检查 DMR ID 与热点安全密码"
                        }
                    }
                    LinkState.SUBSCRIBING -> {
                        if (now - subscribeSentAt > SUBSCRIBE_TIMEOUT_MS) {
                            timeoutMessage = "订阅通话组超时：请稍后重试"
                        }
                    }
                    LinkState.READY -> {
                        if (now - lastServerPacketAt > SERVER_TIMEOUT_MS) {
                            timeoutMessage = "与服务器的连接已超时"
                        }
                        if (pendingSubTalkgroup != 0 || pendingCancelTalkgroupId != 0) {
                            if (now - switchStartedAt > SWITCH_RETRY_WINDOW_MS) {
                                pendingSubTalkgroup = 0
                                pendingCancelTalkgroupId = 0
                            } else if (now - lastSwitchSendAt >= SWITCH_RESEND_INTERVAL_MS) {
                                lastSwitchSendAt = now
                                resendSubscription = pendingSubTalkgroup
                                resendCancellation = pendingCancelTalkgroupId
                            }
                        }
                    }
                    LinkState.DISCONNECTED -> return
                }
                if (timeoutMessage == null && now - lastKeepAliveSentAt >= KEEP_ALIVE_INTERVAL_MS) {
                    sendKeepAliveNow = true
                }
            }
            if (timeoutMessage != null) {
                fail(gen, timeoutMessage!!)
                return
            }
            if (sendKeepAliveNow) sendKeepAlive(gen)
            if (resendSubscription > 0) {
                sendRoutine(gen) { seq -> OdtpPackets.subscription(resendSubscription, seq) }
            }
            if (resendCancellation > 0) {
                sendRoutine(gen) { seq -> OdtpPackets.cancelling(resendCancellation, seq) }
            }
        }
    }

    private fun handlePacket(gen: Int, packet: RewindPacket) {
        val now = nowMs()
        synchronized(lock) {
            if (generation != gen || !running) return
            lastServerPacketAt = now
        }
        when (packet.type) {
            Rewind.TYPE_KEEP_ALIVE -> handleKeepAlive(gen)
            Rewind.TYPE_CHALLENGE -> handleChallenge(gen, packet.payload)
            Rewind.TYPE_CONFIGURATION -> {
                val tg: Int
                val shouldResubscribe: Boolean
                synchronized(lock) {
                    tg = currentTalkgroupId
                    shouldResubscribe = (state == LinkState.SUBSCRIBING || state == LinkState.READY) && tg > 0
                }
                if (shouldResubscribe) {
                    sendRoutine(gen) { seq -> OdtpPackets.subscription(tg, seq) }
                }
            }
            Rewind.TYPE_SUBSCRIPTION -> {
                if (packet.payload.isEmpty()) {
                    completeSubscription(gen)
                }
            }
            Rewind.TYPE_CANCELLING -> {
                if (packet.payload.isEmpty()) {
                    synchronized(lock) {
                        if (generation == gen && running) pendingCancelTalkgroupId = 0
                    }
                }
            }
            Rewind.TYPE_BUSY_NOTICE -> listener.onBusyNotice()
            Rewind.TYPE_REPORT -> {
                val text = String(packet.payload, Charsets.UTF_8).trim()
                if (text.isNotEmpty()) listener.onServerReport(text)
            }
            Rewind.TYPE_SUPER_HEADER -> {
                val header = OdtpPackets.parseSuperHeader(packet.payload) ?: return
                if ((header.sessionType == Rewind.SESSION_TYPE_GROUP_VOICE ||
                        header.sessionType == Rewind.SESSION_TYPE_PRIVATE_VOICE) &&
                    header.sourceId != 0
                ) {
                    lastCallSourceId = header.sourceId
                    listener.onCallHeader(
                        header.sourceId,
                        header.destinationId,
                        header.sourceCall.ifBlank { null }
                    )
                }
            }
            Rewind.TYPE_VOICE_HEADER -> {
                val header = OdtpPackets.parseVoiceHeader(packet.payload) ?: return
                if (header.sourceId != 0) {
                    lastCallSourceId = header.sourceId
                    listener.onCallHeader(header.sourceId, header.destinationId, null)
                }
            }
            Rewind.TYPE_DMR_AUDIO_FRAME -> {
                if (packet.payload.size >= 27) {
                    listener.onAudioFrame(packet.payload.copyOfRange(0, 27))
                }
            }
            Rewind.TYPE_DMR_EMBEDDED_DATA -> {
                val gpsOffset = OdtpPackets.embeddedGpsLcOffset(packet.payload)
                if (gpsOffset != null) {
                    val info = OdtpPackets.decodeGpsLc(packet.payload, gpsOffset)
                    if (info != null) {
                        listener.onInCallGps(info.latitude, info.longitude)
                        return
                    }
                }
                val alias = assembleTalkerAlias(packet.payload)
                if (alias != null) listener.onTalkerAlias(alias)
            }
            Rewind.TYPE_LOCATION_REPORT -> {
                val info = OdtpPackets.parseLocationReport(packet.payload)
                if (info != null) listener.onInCallGps(info.latitude, info.longitude)
            }
            Rewind.TYPE_VOICE_TERMINATOR -> {
                // 通话结束时把已收到的别名片段先冲出去，避免最后一块丢失导致整轮丢弃
                flushTalkerAliases()
                listener.onCallEnd()
            }
            Rewind.TYPE_FAILURE_CODE -> {
                val code = OdtpPackets.parseFailureCode(packet.payload)
                val message = if (code != null) {
                    "服务器拒绝请求（错误码 $code）"
                } else {
                    "服务器拒绝请求"
                }
                listener.onFailure(message)
            }
            Rewind.TYPE_CLOSE -> fail(gen, "服务器已断开连接")
            Rewind.TYPE_TERMINAL_WAKEUP -> {
                val tg: Int
                synchronized(lock) { tg = currentTalkgroupId }
                if (tg > 0) {
                    sendRoutine(gen) { seq -> OdtpPackets.subscription(tg, seq) }
                }
                listener.onServerReport("服务器请求重新订阅，已重新订阅当前通话组")
            }
        }
    }

    private var lastCallSourceId = 0
    private val talkerAliasFormat = HashMap<Int, Int>()
    private val talkerAliasCount = HashMap<Int, Int>()
    private val talkerAliasBlocks = HashMap<Int, Int>()
    private val talkerAliasStartedAt = HashMap<Int, Long>()
    private val talkerAliasBuffers = HashMap<Int, java.io.ByteArrayOutputStream>()

    /**
     * 解析 DMR Talker Alias 内嵌 LC（ETSI TS 102 361-2 §7.2.18）：
     *  - FLCO 0x04 头：[1]=FID，[2] 高 2 bit = 编码格式、其后 5 bit = 总字符数，[3..8] = 前 6 字节文本
     *  - FLCO 0x05-0x07 文本块：[1]=FID，[2..8] = 7 字节文本
     * 文本收满声明长度（或已收到 3 个文本块）后一次性解码输出。
     */
    private fun assembleTalkerAlias(payload: ByteArray): String? {
        if (payload.size < 9) return null
        val source = lastCallSourceId
        if (source == 0) return null
        // 兼容 LC 起始位置偏前的多种布局：优先取 FID==0 的位置，否则取第一个 FLCO 命中位置
        var offset = -1
        var fallback = -1
        for (candidate in 0..(payload.size - 9).coerceAtMost(2)) {
            val candidateFlco = payload[candidate].toInt() and 0x3F
            if (candidateFlco !in 4..7) continue
            if (fallback < 0) fallback = candidate
            if (payload[candidate + 1].toInt() == 0x00) {
                offset = candidate
                break
            }
        }
        if (offset < 0) offset = fallback
        if (offset < 0) return null
        val flco = payload[offset].toInt() and 0x3F
        val now = nowMs()
        if (flco == 4) {
            // 头：字节 [2] 高 2 bit 为编码格式，其后 5 bit 为总字符数，[3..8] 为前 6 字节文本
            val info = payload[offset + 2].toInt() and 0xFF
            val format = (info ushr 6) and 0x03
            val rawCount = (info ushr 1) and 0x1F
            // 5 bit 长度字段：0 视为未声明长度，按最长 32 个字符收集
            val count = if (rawCount == 0) 32 else rawCount
            // 同一轮 TA 的头部每帧都会重复发送，重复时不能清掉已经收到的文本块
            val sameRound = talkerAliasBuffers[source] != null &&
                talkerAliasFormat[source] == format &&
                talkerAliasCount[source] == count &&
                now - (talkerAliasStartedAt[source] ?: 0L) <= ALIAS_STALE_MS
            if (!sameRound) {
                flushTalkerAliases(source)
                val buffer = java.io.ByteArrayOutputStream()
                if (offset + 9 <= payload.size) buffer.write(payload, offset + 3, 6)
                talkerAliasFormat[source] = format
                talkerAliasCount[source] = count
                talkerAliasBlocks[source] = 0
                talkerAliasStartedAt[source] = now
                talkerAliasBuffers[source] = buffer
            }
            return emitTalkerAlias(source)
        }
        // 后续文本块（FLCO 0x05-0x07）：[2..8] 为 7 字节文本，[1] 是 FID 不是文本
        val buffer = talkerAliasBuffers[source] ?: return null
        if (now - (talkerAliasStartedAt[source] ?: 0L) > ALIAS_STALE_MS) {
            resetTalkerAlias(source)
            return null
        }
        if (offset + 9 > payload.size) return null
        buffer.write(payload, offset + 2, 7)
        talkerAliasBlocks[source] = (talkerAliasBlocks[source] ?: 0) + 1
        // 该块内出现 0 填充字节说明文本已经结束，可立即输出（不必等长度凑满）
        val padded = (2..8).any { payload[offset + it].toInt() == 0 }
        return emitTalkerAlias(source, padded)
    }

    /** 文本够长（或已收到最多 3 个文本块、或已遇到填充）就解码输出，否则继续等待后续块 */
    private fun emitTalkerAlias(source: Int, textEnded: Boolean = false): String? {
        val buffer = talkerAliasBuffers[source] ?: return null
        val format = talkerAliasFormat[source] ?: 1
        val count = talkerAliasCount[source] ?: return null
        val bytes = buffer.toByteArray()
        val needed = when (format) {
            0 -> (count * 7 + 7) / 8
            3 -> count * 2
            else -> count
        }
        val blocks = talkerAliasBlocks[source] ?: 0
        if (!textEnded && bytes.size < needed && blocks < 3) return null
        resetTalkerAlias(source)
        val text = decodeTalkerAlias(bytes, format, count).trim().trim('\u0000').trim()
        return text.ifEmpty { null }
    }

    private fun resetTalkerAlias(source: Int) {
        talkerAliasBuffers.remove(source)
        talkerAliasFormat.remove(source)
        talkerAliasCount.remove(source)
        talkerAliasBlocks.remove(source)
        talkerAliasStartedAt.remove(source)
    }

    /**
     * 把已缓冲但未收满的别名片段立即解码输出（通话结束或换人发言时调用），
     * 避免因为丢了最后一个文本块而整轮别名作废。
     */
    private fun flushTalkerAliases(exceptSource: Int = 0) {
        if (talkerAliasBuffers.isEmpty()) return
        for (source in talkerAliasBuffers.keys.toList()) {
            if (source == exceptSource) continue
            val buffer = talkerAliasBuffers[source] ?: continue
            val format = talkerAliasFormat[source] ?: 1
            val count = talkerAliasCount[source] ?: continue
            val bytes = buffer.toByteArray()
            resetTalkerAlias(source)
            // 只有头部 6 字节时还看不出完整文本，放弃
            if (bytes.size <= 6) continue
            val text = decodeTalkerAlias(bytes, format, count).trim().trim('\u0000').trim()
            if (text.isNotEmpty()) listener.onTalkerAlias(text)
        }
    }

    /**
     * 按 Talker Alias Data Format 解码（§7.2.18）：
     * 0 = 7bit 打包 ASCII，1 = ISO 8859-1，2 = UTF-8，3 = UTF-16BE
     */
    private fun decodeTalkerAlias(bytes: ByteArray, format: Int, count: Int): String {
        val sb = StringBuilder()
        when (format) {
            0 -> {
                // 7-bit packed ASCII：字符从高位开始连续排列，可跨字节
                var bitBuf = 0
                var bitCount = 0
                for (b in bytes) {
                    bitBuf = (bitBuf shl 8) or (b.toInt() and 0xFF)
                    bitCount += 8
                    while (bitCount >= 7 && sb.length < count) {
                        val ch = (bitBuf ushr (bitCount - 7)) and 0x7F
                        if (ch in 32..126) sb.append(ch.toChar())
                        bitCount -= 7
                    }
                }
            }
            2 -> {
                // UTF-8
                for (c in String(bytes, Charsets.UTF_8)) {
                    if (sb.length >= count) break
                    if (c != '\u0000') sb.append(c)
                }
            }
            3 -> {
                // UTF-16BE
                var i = 0
                while (i + 1 < bytes.size && sb.length < count) {
                    val code = ((bytes[i].toInt() and 0xFF) shl 8) or (bytes[i + 1].toInt() and 0xFF)
                    if (code != 0) sb.append(code.toChar())
                    i += 2
                }
            }
            else -> {
                // ISO 8859-1：一个字节等于一个字符
                for (b in bytes) {
                    if (sb.length >= count) break
                    val ch = b.toInt() and 0xFF
                    if (ch != 0) sb.append(ch.toChar())
                }
            }
        }
        return sb.toString()
    }

    private fun handleChallenge(gen: Int, salt: ByteArray) {
        val cfg: ConnectionConfig
        val allowed: Boolean
        synchronized(lock) {
            if (generation != gen || !running) return
            val c = config ?: return
            cfg = c
            if (authAttempts >= MAX_AUTH_ATTEMPTS) {
                allowed = false
            } else {
                authAttempts++
                pendingAuth = true
                authSentAt = nowMs()
                state = LinkState.AUTHENTICATING
                linkState = LinkState.AUTHENTICATING
                allowed = true
            }
        }
        if (!allowed) {
            fail(gen, "认证失败：密码错误或尝试次数过多")
            return
        }
        val digest = OdtpPackets.authDigest(salt, cfg.password)
        sendRoutine(gen) { seq -> OdtpPackets.authentication(digest, seq) }
        listener.onStateChanged(LinkState.AUTHENTICATING, "正在认证身份…")
    }

    private fun handleKeepAlive(gen: Int) {
        var becameSubscribing = false
        var tg = 0
        synchronized(lock) {
            if (generation != gen || !running) return
            if (state == LinkState.AUTHENTICATING && pendingAuth) {
                pendingAuth = false
                authAttempts = 0
                state = LinkState.SUBSCRIBING
                linkState = LinkState.SUBSCRIBING
                subscribeSentAt = nowMs()
                tg = currentTalkgroupId
                becameSubscribing = true
            }
        }
        if (becameSubscribing) {
            sendRoutine(gen) { seq -> OdtpPackets.subscription(tg, seq) }
            listener.onStateChanged(LinkState.SUBSCRIBING, "认证成功，正在订阅 TG $tg…")
        }
    }

    private fun completeSubscription(gen: Int) {
        var becameReady = false
        synchronized(lock) {
            if (generation != gen || !running) return
            if (state == LinkState.SUBSCRIBING) {
                state = LinkState.READY
                linkState = LinkState.READY
                becameReady = true
                pendingSubTalkgroup = 0
                pendingCancelTalkgroupId = 0
            } else if (state == LinkState.READY) {
                pendingSubTalkgroup = 0
            }
        }
        if (becameReady) {
            listener.onStateChanged(LinkState.READY, "已连接 · 守听中")
        }
    }

    private fun sendKeepAlive(gen: Int) {
        val cfg: ConnectionConfig
        synchronized(lock) {
            if (generation != gen || !running) return
            cfg = config ?: return
            lastKeepAliveSentAt = nowMs()
        }
        sendRoutine(gen) { seq -> OdtpPackets.keepAlive(cfg.dmrId, description, seq) }
    }

    private fun sendRoutine(gen: Int, builder: (Int) -> ByteArray): Boolean =
        send(gen, realtime = false, builder = builder)

    private fun sendRealtime(gen: Int, builder: (Int) -> ByteArray): Boolean =
        send(gen, realtime = true, builder = builder)

    private fun send(gen: Int, realtime: Boolean, builder: (Int) -> ByteArray): Boolean {
        synchronized(lock) {
            if (generation != gen || !running) return false
            val activeSocket = socket ?: return false
            val seq = if (realtime) realtimeSequence++ else routineSequence++
            val data = builder(seq)
            return try {
                activeSocket.send(DatagramPacket(data, data.size))
                true
            } catch (_: Throwable) {
                false
            }
        }
    }

    private fun fail(gen: Int, message: String) {
        synchronized(lock) {
            if (generation != gen) return
            generation++
            running = false
            pendingAuth = false
            pendingSubTalkgroup = 0
            pendingCancelTalkgroupId = 0
            state = LinkState.DISCONNECTED
            linkState = LinkState.DISCONNECTED
            runCatching { socket?.close() }
            socket = null
            receiverJob?.cancel()
            timerJob?.cancel()
            receiverJob = null
            timerJob = null
        }
        listener.onStateChanged(LinkState.DISCONNECTED, message)
    }

    private fun stopInternal(notify: Boolean) {
        val previousState = synchronized(lock) {
            val prev = state
            if (running) {
                runCatching {
                    val activeSocket = socket
                    if (activeSocket != null) {
                        val seq = routineSequence++
                        val data = OdtpPackets.close(seq)
                        activeSocket.send(DatagramPacket(data, data.size))
                    }
                }
            }
            generation++
            running = false
            pendingAuth = false
            pendingSubTalkgroup = 0
            pendingCancelTalkgroupId = 0
            runCatching { socket?.close() }
            socket = null
            receiverJob?.cancel()
            timerJob?.cancel()
            receiverJob = null
            timerJob = null
            state = LinkState.DISCONNECTED
            linkState = LinkState.DISCONNECTED
            prev
        }
        if (notify && previousState != LinkState.DISCONNECTED) {
            listener.onStateChanged(LinkState.DISCONNECTED, "已断开连接")
        }
    }

    private fun nowMs(): Long = System.nanoTime() / 1_000_000L
}
