package com.hamdmr.app.protocol

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.SocketException
import java.net.SocketTimeoutException
import java.nio.ByteBuffer
import java.security.MessageDigest
import java.util.Locale
import kotlin.random.Random

/**
 * MMDVM / Homebrew DMRD UDP client (default port 62031).
 *
 * 登录流程：RPTL -> MSTACK/RPTACK(salt) -> RPTK -> 认证确认 -> RPTC -> RPTO。
 * 同时兼容 MSTACK(hex salt / hex 摘要) 与 RPTACK(raw salt / raw 摘要) 两类 Homebrew 服务器。
 * 语音数据使用 55 字节 DMRD 报文；33 字节 DMR burst 在 bit108..155 携带 48 位同步/嵌入信令，
 * 去掉该 48 位后为 27 字节 AMBE（3×9 字节）。
 */
class HomebrewClient(
    private val scope: CoroutineScope,
    private val listener: OdtpListener
) : DmrClient {
    companion object {
        const val DEFAULT_PORT = 62031
        const val CONNECT_TIMEOUT_MS = 15_000L
        const val AUTH_TIMEOUT_MS = 10_000L
        const val SERVER_TIMEOUT_MS = 90_000L
        const val PING_INTERVAL_MS = 5_000L
        const val RX_TIMEOUT_MS = 800L
        private val VOICE_FRAME_FLAGS = intArrayOf(0x90, 0x81, 0x82, 0x83, 0x84, 0x85)
    }

    private val lock = Any()
    private var socket: DatagramSocket? = null
    private var running = false
    private var generation = 0
    private var state = LinkState.DISCONNECTED
    private var config: ConnectionConfig? = null
    private var repeaterId = 0
    private var currentTalkgroupId = 0
    private var receiverJob: Job? = null
    private var timerJob: Job? = null
    private var connectStartedAt = 0L
    private var authSentAt = 0L
    private var lastServerPacketAt = 0L
    private var lastPingSentAt = 0L

    private var activeRxSource = 0
    private var activeRxDest = 0
    private var activeRxStreamId = 0
    private val embeddedLcDecoder = DmrEmbeddedLcDecoder()
    private var embeddedLcStreamId = 0
    private var lastRxVoiceAt = 0L
    private var staticTalkgroups: Set<Int> = emptySet()
    /** 自定义服务器独立通话组列表（含新建通话组），接收时放行 */
    private var rxTalkgroups: Set<Int> = emptySet()
    private var rptAckStyle = false

    private var txStreamId = 0
    private var txSeq = 0
    private var txVoiceSeq = 0
    private var txTalkgroupId = 0
    private var txSourceId = 0
    private var txActive = false
    private var pendingTxGpsLc: ByteArray? = null
    private var activeTxGpsFrames: List<ByteArray>? = null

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
            repeaterId = newConfig.dmrId
            currentTalkgroupId = newConfig.talkgroupId
            staticTalkgroups = HomebrewOptions.parseTalkgroups(newConfig.homebrewOptions)
            rxTalkgroups = newConfig.serverTalkgroupIds
            activeRxSource = 0
            activeRxDest = 0
            activeRxStreamId = 0
            txActive = false
            txSeq = 0
            txVoiceSeq = 0
            connectStartedAt = nowMs()
            authSentAt = 0L
            lastServerPacketAt = nowMs()
            lastPingSentAt = nowMs()
            rptAckStyle = false
            state = LinkState.CONNECTING
            linkState = LinkState.CONNECTING
        }
        listener.onStateChanged(
            LinkState.CONNECTING,
            "正在连接 ${newConfig.host}:${newConfig.port}（Homebrew）"
        )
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
                sendLogin(newGeneration)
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

    override fun changeTalkgroup(newTalkgroupId: Int) {
        synchronized(lock) {
            currentTalkgroupId = newTalkgroupId
        }
    }

    override fun startVoice(talkgroupId: Int, sourceId: Int): Boolean {
        if (linkState != LinkState.READY) return false
        return synchronized(lock) {
            if (!running || state != LinkState.READY) return false
            txSourceId = sourceId
            txTalkgroupId = talkgroupId
            txStreamId = Random.nextInt(1, Int.MAX_VALUE)
            txSeq = 0
            txVoiceSeq = 0
            pendingTxGpsLc = null
            activeTxGpsFrames = null
            txActive = true
            val seq = txSeq and 0xFF
            txSeq = (txSeq + 1) and 0xFF
            val header = DmrBurstCodec.encodeFullLc(sourceId, talkgroupId, terminator = false)
            val packet = HomebrewPackets.dmrd(
                seq = seq,
                sourceId = txSourceId,
                destinationId = txTalkgroupId,
                repeaterId = repeaterId,
                flags = 0xA1,
                streamId = txStreamId,
                dmrData = header
            )
            val activeSocket = socket ?: return false
            try {
                activeSocket.send(DatagramPacket(packet, packet.size))
                true
            } catch (_: Throwable) {
                txActive = false
                false
            }
        }
    }

    override fun sendAudio(ambe27: ByteArray): Boolean {
        if (ambe27.size != 27) return false
        synchronized(lock) {
            if (!running || state != LinkState.READY || !txActive) return false
            val seq = txSeq and 0xFF
            txSeq = (txSeq + 1) and 0xFF
            val voiceIndex = txVoiceSeq % 6
            val flags = VOICE_FRAME_FLAGS[voiceIndex]
            txVoiceSeq = (txVoiceSeq + 1) % 6
            if (voiceIndex == 1 && pendingTxGpsLc != null) {
                activeTxGpsFrames = DmrEmbeddedLcDecoder.encodeVoiceFrames(pendingTxGpsLc!!)
                pendingTxGpsLc = null
            }
            val embeddedFrame = if (voiceIndex in 1..4) {
                activeTxGpsFrames?.get(voiceIndex - 1)
            } else {
                null
            }
            val payload = if (embeddedFrame != null) {
                DmrBurstCodec.packEmbeddedVoicePayload(ambe27, embeddedFrame, voiceIndex)
            } else {
                DmrBurstCodec.packVoicePayload(ambe27, audioSync = voiceIndex == 0)
            }
            if (voiceIndex == 4) activeTxGpsFrames = null
            val packet = HomebrewPackets.dmrd(
                seq = seq,
                sourceId = txSourceId,
                destinationId = txTalkgroupId,
                repeaterId = repeaterId,
                flags = flags,
                streamId = txStreamId,
                dmrData = payload
            )
            val activeSocket = socket ?: return false
            return try {
                activeSocket.send(DatagramPacket(packet, packet.size))
                true
            } catch (_: Throwable) {
                false
            }
        }
    }

    override fun endVoice(): Boolean {
        val packet: ByteArray
        synchronized(lock) {
            if (!running || state != LinkState.READY || !txActive) return false
            txActive = false
            pendingTxGpsLc = null
            activeTxGpsFrames = null
            val seq = txSeq and 0xFF
            txSeq = (txSeq + 1) and 0xFF
            val flags = 0xA2
            val terminator = DmrBurstCodec.encodeFullLc(txSourceId, txTalkgroupId, terminator = true)
            packet = HomebrewPackets.dmrd(
                seq = seq,
                sourceId = txSourceId,
                destinationId = txTalkgroupId,
                repeaterId = repeaterId,
                flags = flags,
                streamId = txStreamId,
                dmrData = terminator
            )
            val activeSocket = socket ?: return false
            return try {
                activeSocket.send(DatagramPacket(packet, packet.size))
                true
            } catch (_: Throwable) {
                false
            }
        }
    }

    override fun sendGpsLocation(latitude: Double, longitude: Double): Boolean {
        if (!latitude.isFinite() || !longitude.isFinite()) return false
        synchronized(lock) {
            if (!running || state != LinkState.READY || !txActive) return false
            // DMRD 没有独立 GPS 报文；在下一组 B-E 语音帧中发送标准 GPS Info LC。
            pendingTxGpsLc = OdtpPackets.encodeGpsLc(latitude, longitude)
            return true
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
                handlePacket(gen, buffer, datagram.length)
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
            var sendPingNow = false
            var finishRx = false
            synchronized(lock) {
                if (generation != gen || !running) return
                when (state) {
                    LinkState.CONNECTING -> {
                        if (now - connectStartedAt > CONNECT_TIMEOUT_MS) {
                            timeoutMessage = "连接超时：请检查网络或主服务器"
                        }
                    }
                    LinkState.AUTHENTICATING -> {
                        if (now - authSentAt > AUTH_TIMEOUT_MS) {
                            timeoutMessage = "认证失败：请检查 DMR ID 与服务器密码"
                        }
                    }
                    LinkState.READY -> {
                        if (now - lastServerPacketAt > SERVER_TIMEOUT_MS) {
                            timeoutMessage = "与服务器的连接已超时"
                        }
                        if (now - lastPingSentAt >= PING_INTERVAL_MS) {
                            lastPingSentAt = now
                            sendPingNow = true
                        }
                        if (activeRxSource != 0 && now - lastRxVoiceAt > RX_TIMEOUT_MS) {
                            finishRx = true
                        }
                    }
                    LinkState.SUBSCRIBING -> Unit
                    LinkState.DISCONNECTED -> return
                }
            }
            if (timeoutMessage != null) {
                fail(gen, timeoutMessage!!)
                return
            }
            if (sendPingNow) sendIdPacket(gen, "RPTPING")
            if (finishRx) endRxCall()
        }
    }

    private fun handlePacket(gen: Int, data: ByteArray, length: Int) {
        if (length < 4) return
        if (startsWith(data, length, "DMRD")) {
            synchronized(lock) {
                if (generation != gen || !running) return
                lastServerPacketAt = nowMs()
            }
            handleDmrd(gen, data, length)
            return
        }
        if (startsWith(data, length, "MSTPING")) {
            synchronized(lock) {
                if (generation != gen || !running) return
                lastServerPacketAt = nowMs()
            }
            sendIdPacket(gen, "RPTPONG")
            return
        }
        if (startsWith(data, length, "MSTPONG")) {
            synchronized(lock) {
                if (generation == gen && running) lastServerPacketAt = nowMs()
            }
            return
        }
        if (startsWith(data, length, "MSTCL")) {
            fail(gen, "服务器已断开连接")
            return
        }
        if (startsWith(data, length, "MSTNAK")) {
            val currentState: LinkState
            synchronized(lock) {
                if (generation != gen || !running) return
                lastServerPacketAt = nowMs()
                currentState = state
            }
            if (currentState == LinkState.CONNECTING || currentState == LinkState.AUTHENTICATING) {
                fail(
                    gen,
                    if (currentState == LinkState.CONNECTING) {
                        "认证失败：服务器拒绝登录，请检查 DMR ID 与服务器密码"
                    } else {
                        "认证失败：服务器密码错误或拒绝登录"
                    }
                )
            }
            return
        }
        if (startsWith(data, length, "MSTACK")) {
            val now = nowMs()
            var handleAsChallenge = false
            var handleAsAuthOk = false
            synchronized(lock) {
                if (generation != gen || !running) return
                lastServerPacketAt = now
                if (length >= 14) {
                    handleAsChallenge = true
                } else if (length >= 6 && state == LinkState.AUTHENTICATING) {
                    // 部分国内服务器认证成功只回 6 字节 RPTACK/MSTACK（不带 ID 字段）
                    handleAsAuthOk = true
                }
            }
            if (handleAsChallenge) {
                val salt = data.copyOfRange(10, 14)
                handleChallenge(gen, salt, false)
            } else if (handleAsAuthOk) {
                handleAuthOk(gen)
            }
            return
        }
        if (startsWith(data, length, "RPTACK")) {
            val now = nowMs()
            var handleAsChallenge = false
            var handleAsAuthOk = false
            synchronized(lock) {
                if (generation != gen || !running) return
                lastServerPacketAt = now
                if (state == LinkState.CONNECTING && length >= 10) {
                    handleAsChallenge = true
                } else if (state == LinkState.AUTHENTICATING && length >= 6) {
                    // 部分国内服务器认证成功只回 6 字节 "RPTACK"（不带 ID 字段）
                    handleAsAuthOk = true
                }
            }
            if (handleAsChallenge) {
                val salt = data.copyOfRange(6, 10)
                handleChallenge(gen, salt, true)
            } else if (handleAsAuthOk) {
                handleAuthOk(gen)
            }
            return
        }
    }

    private fun handleChallenge(gen: Int, salt: ByteArray, rptAck: Boolean) {
        val cfg: ConnectionConfig
        synchronized(lock) {
            if (generation != gen || !running) return
            if (state != LinkState.CONNECTING && state != LinkState.AUTHENTICATING) return
            cfg = config ?: return
            state = LinkState.AUTHENTICATING
            linkState = LinkState.AUTHENTICATING
            rptAckStyle = rptAck
            authSentAt = nowMs()
        }
        val packet: ByteArray
        if (rptAck) {
            val input = ByteArray(salt.size + cfg.password.toByteArray(Charsets.UTF_8).size)
            System.arraycopy(salt, 0, input, 0, salt.size)
            val passBytes = cfg.password.toByteArray(Charsets.UTF_8)
            System.arraycopy(passBytes, 0, input, salt.size, passBytes.size)
            val digest = MessageDigest.getInstance("SHA-256").digest(input)
            packet = ByteArray(4 + 4 + digest.size)
            System.arraycopy("RPTK".toByteArray(Charsets.US_ASCII), 0, packet, 0, 4)
            System.arraycopy(HomebrewPackets.int4(repeaterId), 0, packet, 4, 4)
            System.arraycopy(digest, 0, packet, 8, digest.size)
        } else {
            val saltHex = salt.joinToString("") { String.format(Locale.US, "%02X", it.toInt() and 0xFF) }
            val digest = MessageDigest.getInstance("SHA-256")
                .digest((saltHex + cfg.password).toByteArray(Charsets.UTF_8))
            val digestHex = digest.joinToString("") { String.format(Locale.US, "%02x", it.toInt() and 0xFF) }
            packet = ByteArray(4 + 4 + 64)
            System.arraycopy("RPTK".toByteArray(Charsets.US_ASCII), 0, packet, 0, 4)
            System.arraycopy(HomebrewPackets.int4(repeaterId), 0, packet, 4, 4)
            System.arraycopy(digestHex.toByteArray(Charsets.US_ASCII), 0, packet, 8, 64)
        }
        sendRaw(gen, packet)
        listener.onStateChanged(LinkState.AUTHENTICATING, "正在认证身份…")
    }

    private fun handleAuthOk(gen: Int) {
        val cfg: ConnectionConfig
        var becameReady = false
        var idFirst = false
        synchronized(lock) {
            if (generation != gen || !running) return
            if (state == LinkState.AUTHENTICATING) {
                state = LinkState.READY
                linkState = LinkState.READY
                becameReady = true
                idFirst = rptAckStyle
            }
            cfg = config ?: return
        }
        if (!becameReady) return
        sendRaw(gen, HomebrewPackets.configuration(cfg.dmrId, cfg.callsign, idFirst))
        if (cfg.homebrewOptions.isNotBlank()) {
            sendRaw(gen, HomebrewPackets.options(cfg.homebrewOptions))
        }
        listener.onStateChanged(LinkState.READY, "已连接 · 守听中（Homebrew）")
    }

    private fun handleDmrd(gen: Int, data: ByteArray, length: Int) {
        if (length < 53) return
        val src = ((data[5].toInt() and 0xFF) shl 16) or
            ((data[6].toInt() and 0xFF) shl 8) or
            (data[7].toInt() and 0xFF)
        val dst = ((data[8].toInt() and 0xFF) shl 16) or
            ((data[9].toInt() and 0xFF) shl 8) or
            (data[10].toInt() and 0xFF)
        val flags = data[15].toInt() and 0xFF
        val streamId = ((data[16].toInt() and 0xFF) shl 24) or
            ((data[17].toInt() and 0xFF) shl 16) or
            ((data[18].toInt() and 0xFF) shl 8) or
            (data[19].toInt() and 0xFF)
        val frameType = (flags ushr 4) and 0x03
        val dtypeSeq = flags and 0x0F
        val privateCall = (flags and 0x40) != 0
        val ownId = synchronized(lock) { config?.dmrId ?: 0 }
        if (src == 0 || src == ownId) return
        val currentTg: Int
        val staticTgs: Set<Int>
        synchronized(lock) {
            currentTg = currentTalkgroupId
            staticTgs = staticTalkgroups
        }
        if (privateCall) {
            if (dst != ownId) return
        } else {
            // 通话组放行范围：当前选中组 + 服务器静态组 + 服务器独立通话组列表
            // 说明：部分服务器推送全部流量且 DMRD flags 时隙位不可靠（实测会清零），
            // 因此不按 flags 过滤时隙，只按通话组过滤
            if (dst != currentTg && dst !in staticTgs && dst !in rxTalkgroups) {
                return
            }
        }
        when (frameType) {
            2 -> {
                if (dtypeSeq == 2) {
                    endRxCallFor(gen, src, streamId)
                } else if (dtypeSeq == 1) {
                    ensureRxCall(gen, src, dst, streamId)
                }
            }
            0, 1 -> {
                ensureRxCall(gen, src, dst, streamId)
                val ambe = DmrBurstCodec.extractAmbe27(data, 20)
                synchronized(lock) {
                    if (generation != gen) return
                    lastRxVoiceAt = nowMs()
                }
                listener.onAudioFrame(ambe)
                val embeddedSequence = HomebrewPackets.embeddedVoiceSequence(flags)
                if (embeddedSequence != null) {
                    if (embeddedLcStreamId != streamId) {
                        embeddedLcStreamId = streamId
                        embeddedLcDecoder.reset()
                    }
                    val lc = embeddedLcDecoder.addVoiceFrame(data, 20, embeddedSequence)
                    val gps = if (lc != null) OdtpPackets.decodeGpsLc(lc) else null
                    if (gps != null) listener.onInCallGps(gps.latitude, gps.longitude)
                }
            }
        }
    }

    private fun ensureRxCall(gen: Int, src: Int, dst: Int, streamId: Int) {
        var changed = false
        synchronized(lock) {
            if (generation != gen || !running) return
            lastRxVoiceAt = nowMs()
            if (activeRxSource != src || activeRxDest != dst || activeRxStreamId != streamId) {
                activeRxSource = src
                activeRxDest = dst
                activeRxStreamId = streamId
                changed = true
            }
        }
        if (changed) listener.onCallHeader(src, dst, null)
    }

    private fun endRxCallFor(gen: Int, src: Int, streamId: Int) {
        var ended = false
        synchronized(lock) {
            if (generation != gen || !running) return
            if (activeRxSource == src && (activeRxStreamId == streamId || streamId == 0)) {
                activeRxSource = 0
                activeRxDest = 0
                activeRxStreamId = 0
                ended = true
            }
        }
        if (ended) listener.onCallEnd()
    }

    private fun endRxCall() {
        var ended = false
        synchronized(lock) {
            if (activeRxSource != 0) {
                activeRxSource = 0
                activeRxDest = 0
                activeRxStreamId = 0
                ended = true
            }
        }
        if (ended) listener.onCallEnd()
    }

    private fun sendLogin(gen: Int) {
        val packet = ByteArray(8)
        System.arraycopy("RPTL".toByteArray(Charsets.US_ASCII), 0, packet, 0, 4)
        System.arraycopy(HomebrewPackets.int4(repeaterId), 0, packet, 4, 4)
        sendRaw(gen, packet)
    }

    private fun sendIdPacket(gen: Int, signature: String) {
        val sig = signature.toByteArray(Charsets.US_ASCII)
        val packet = ByteArray(sig.size + 4)
        System.arraycopy(sig, 0, packet, 0, sig.size)
        System.arraycopy(HomebrewPackets.int4(repeaterId), 0, packet, sig.size, 4)
        sendRaw(gen, packet)
    }

    private fun sendRaw(gen: Int, data: ByteArray): Boolean {
        synchronized(lock) {
            if (generation != gen || !running) return false
            val activeSocket = socket ?: return false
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
            state = LinkState.DISCONNECTED
            linkState = LinkState.DISCONNECTED
            activeRxSource = 0
            activeRxDest = 0
            activeRxStreamId = 0
            txActive = false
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
                        val packet = ByteArray(9)
                        System.arraycopy("RPTCL".toByteArray(Charsets.US_ASCII), 0, packet, 0, 5)
                        System.arraycopy(HomebrewPackets.int4(repeaterId), 0, packet, 5, 4)
                        activeSocket.send(DatagramPacket(packet, packet.size))
                    }
                }
            }
            generation++
            running = false
            state = LinkState.DISCONNECTED
            linkState = LinkState.DISCONNECTED
            activeRxSource = 0
            activeRxDest = 0
            activeRxStreamId = 0
            txActive = false
            runCatching { socket?.close() }
            socket = null
            receiverJob?.cancel()
            timerJob?.cancel()
            receiverJob = null
            timerJob = null
            prev
        }
        if (notify && previousState != LinkState.DISCONNECTED) {
            listener.onStateChanged(LinkState.DISCONNECTED, "已断开连接")
        }
    }

    private fun startsWith(data: ByteArray, length: Int, text: String): Boolean {
        if (length < text.length) return false
        for (i in text.indices) {
            if ((data[i].toInt() and 0xFF) != text[i].code) return false
        }
        return true
    }

    private fun nowMs(): Long = System.nanoTime() / 1_000_000L
}

object HomebrewOptions {
    const val SLOT_ALL = 0
    const val SLOT_1 = 1
    const val SLOT_2 = 2

    /** 从已有 RPTO 静态组配置中读取时隙；未明确区分时默认为全部 */
    fun parseTimeslot(options: String): Int {
        var hasSlot1 = false
        var hasSlot2 = false
        for (rawPart in options.split(';', '\n', '\r')) {
            val part = rawPart.trim()
            val eq = part.indexOf('=')
            if (eq < 0) continue
            val key = part.substring(0, eq).trim().uppercase(Locale.US)
            if (key.startsWith("TS1")) hasSlot1 = true
            if (key.startsWith("TS2")) hasSlot2 = true
        }
        return when {
            hasSlot1 && !hasSlot2 -> SLOT_1
            hasSlot2 && !hasSlot1 -> SLOT_2
            else -> SLOT_ALL
        }
    }

    fun parseTalkgroupList(options: String): List<Int> {
        val result = LinkedHashSet<Int>()
        for (rawPart in options.split(';', '\n', '\r')) {
            val part = rawPart.trim()
            if (part.isEmpty()) continue
            val eq = part.indexOf('=')
            val valuePart = if (eq >= 0) {
                val key = part.substring(0, eq).trim().uppercase(Locale.US)
                if (!key.startsWith("TS1") && !key.startsWith("TS2")) continue
                part.substring(eq + 1)
            } else {
                part
            }
            for (token in valuePart.split(',', ' ', '\t', '，', '、')) {
                val id = token.trim().toIntOrNull()
                if (id != null && id in 1..0xFFFFFF) result += id
            }
        }
        return result.toList()
    }

    fun parseTalkgroups(options: String): Set<Int> = parseTalkgroupList(options).toSet()

    fun normalizeStatic(raw: String): String = parseTalkgroupList(raw).joinToString(",")

    fun toRptoOptions(raw: String, timeslot: Int = SLOT_ALL): String {
        val text = raw.trim()
        if (text.isEmpty()) return ""
        if (text.contains('=')) return if (text.endsWith(";")) text else "$text;"
        val ids = parseTalkgroupList(text)
        if (ids.isEmpty()) return ""
        val list = ids.joinToString(",")
        return when (timeslot) {
            SLOT_1 -> "TS1=$list;"
            SLOT_2 -> "TS2=$list;"
            else -> "TS1=$list;TS2=$list;"
        }
    }
}

object HomebrewPackets {
    fun int4(value: Int): ByteArray = byteArrayOf(
        (value ushr 24).toByte(),
        (value ushr 16).toByte(),
        (value ushr 8).toByte(),
        value.toByte()
    )

    fun dmrd(
        seq: Int,
        sourceId: Int,
        destinationId: Int,
        repeaterId: Int,
        flags: Int,
        streamId: Int,
        dmrData: ByteArray
    ): ByteArray {
        require(dmrData.size == 33) { "DMRD data must be 33 bytes" }
        val packet = ByteArray(55)
        System.arraycopy("DMRD".toByteArray(Charsets.US_ASCII), 0, packet, 0, 4)
        packet[4] = (seq and 0xFF).toByte()
        write24(packet, 5, sourceId)
        write24(packet, 8, destinationId)
        write32(packet, 11, repeaterId)
        packet[15] = (flags and 0xFF).toByte()
        write32(packet, 16, streamId)
        System.arraycopy(dmrData, 0, packet, 20, 33)
        packet[53] = 0
        packet[54] = 0
        return packet
    }

    /** 普通语音 B-E 帧返回内嵌片段序号；同步帧和数据帧返回 null。 */
    fun embeddedVoiceSequence(flags: Int): Int? {
        val frameType = (flags ushr 4) and 0x03
        val sequence = flags and 0x0F
        return if (frameType == 0 && sequence in 1..4) sequence else null
    }

    fun options(options: String): ByteArray {
        val text = options.toByteArray(Charsets.US_ASCII)
        val packet = ByteArray(4 + text.size)
        System.arraycopy("RPTO".toByteArray(Charsets.US_ASCII), 0, packet, 0, 4)
        System.arraycopy(text, 0, packet, 4, text.size)
        return packet
    }

    fun configuration(dmrId: Int, callsign: String, idFirst: Boolean = false): ByteArray {
        val buffer = ByteBuffer.allocate(302)
        buffer.put("RPTC".toByteArray(Charsets.US_ASCII))
        if (idFirst) {
            buffer.put(int4(dmrId))
            buffer.put(padAscii(callsign.ifBlank { "HAMDMR" }.uppercase(Locale.US), 8))
        } else {
            buffer.put(padAscii(callsign.ifBlank { "HAMDMR" }.uppercase(Locale.US), 8))
            buffer.put(int4(dmrId))
        }
        buffer.put(padAscii("434000000", 9))
        buffer.put(padAscii("439000000", 9))
        buffer.put(padAscii("01", 2))
        buffer.put(padAscii("01", 2))
        buffer.put(padAscii("+00.0000", 8))
        buffer.put(padAscii("+000.0000", 9))
        buffer.put(padAscii("000", 3))
        buffer.put(padAscii("HamDMR", 20))
        buffer.put(padAscii("Android DMR Client", 20))
        buffer.put(padAscii("www.hamdmr.app", 124))
        buffer.put(padAscii("HamDMR Android", 40))
        buffer.put(padAscii("com.hamdmr.app", 40))
        return buffer.array()
    }

    private fun padAscii(text: String, length: Int): ByteArray {
        val result = ByteArray(length) { ' '.code.toByte() }
        val bytes = text.toByteArray(Charsets.US_ASCII)
        System.arraycopy(bytes, 0, result, 0, minOf(bytes.size, length))
        return result
    }

    private fun write24(target: ByteArray, offset: Int, value: Int) {
        target[offset] = ((value ushr 16) and 0xFF).toByte()
        target[offset + 1] = ((value ushr 8) and 0xFF).toByte()
        target[offset + 2] = (value and 0xFF).toByte()
    }

    private fun write32(target: ByteArray, offset: Int, value: Int) {
        target[offset] = ((value ushr 24) and 0xFF).toByte()
        target[offset + 1] = ((value ushr 16) and 0xFF).toByte()
        target[offset + 2] = ((value ushr 8) and 0xFF).toByte()
        target[offset + 3] = (value and 0xFF).toByte()
    }
}

/** 从 Homebrew 语音超帧的 B-E 帧重组并校验 72 位内嵌 LC。 */
class DmrEmbeddedLcDecoder {
    private val raw = BooleanArray(128)
    private var state = 0

    fun reset() {
        state = 0
    }

    fun addVoiceFrame(burst: ByteArray, offset: Int = 0, n: Int): ByteArray? {
        if (n !in 1..4 || offset < 0 || offset + 33 > burst.size) return null
        val fragment = extractFragment(burst, offset)
        when (n) {
            1 -> {
                fragment.copyInto(raw, 0)
                state = 1
                return null
            }
            2, 3 -> {
                if (state != n - 1) {
                    state = 0
                    return null
                }
                fragment.copyInto(raw, (n - 1) * 32)
                state = n
                return null
            }
            4 -> {
                if (state != 3) {
                    state = 0
                    return null
                }
                fragment.copyInto(raw, 96)
                state = 0
                return decode(raw)
            }
        }
        return null
    }

    private fun extractFragment(burst: ByteArray, offset: Int): BooleanArray {
        val result = BooleanArray(32)
        for (i in result.indices) {
            val bit = i + 4
            val value = burst[offset + 14 + bit / 8].toInt() and 0xFF
            result[i] = ((value ushr (7 - bit % 8)) and 1) != 0
        }
        return result
    }

    private fun decode(rawData: BooleanArray): ByteArray? {
        val data = BooleanArray(128)
        var b = 0
        for (a in 0 until 128) {
            data[b] = rawData[a]
            b += 16
            if (b > 127) b -= 127
        }
        for (row in 0 until 7) {
            if (!decodeHamming(data, row * 16)) return null
        }
        for (column in 0 until 16) {
            var parity = data[112 + column]
            for (row in 0 until 7) parity = parity xor data[row * 16 + column]
            if (parity) return null
        }
        val payload = BooleanArray(72)
        b = 0
        for (row in PAYLOAD_ROWS.indices) {
            for (i in 0 until PAYLOAD_COUNTS[row]) {
                payload[b++] = data[PAYLOAD_ROWS[row] + i]
            }
        }
        var receivedCrc = 0
        if (data[42]) receivedCrc += 16
        if (data[58]) receivedCrc += 8
        if (data[74]) receivedCrc += 4
        if (data[90]) receivedCrc += 2
        if (data[106]) receivedCrc += 1
        val lc = bitsToBytes(payload)
        val expectedCrc = lc.sumOf { it.toInt() and 0xFF } % 31
        return if (receivedCrc == expectedCrc) lc else null
    }

    companion object {
        private val PAYLOAD_ROWS = intArrayOf(0, 16, 32, 48, 64, 80, 96)
        private val PAYLOAD_COUNTS = intArrayOf(11, 11, 10, 10, 10, 10, 10)

        /** 生成四帧标准内嵌 LC，用于协议回环测试及 Homebrew 语音嵌入。 */
        fun encodeVoiceFrames(lc: ByteArray): List<ByteArray> {
            require(lc.size == 9) { "Embedded LC must be 9 bytes" }
            val payload = bytesToBits(lc)
            val data = BooleanArray(128)
            val crc = lc.sumOf { it.toInt() and 0xFF } % 31
            data[42] = crc and 0x10 != 0
            data[58] = crc and 0x08 != 0
            data[74] = crc and 0x04 != 0
            data[90] = crc and 0x02 != 0
            data[106] = crc and 0x01 != 0
            var b = 0
            for (row in PAYLOAD_ROWS.indices) {
                for (i in 0 until PAYLOAD_COUNTS[row]) {
                    data[PAYLOAD_ROWS[row] + i] = payload[b++]
                }
            }
            for (row in 0 until 7) encodeHamming(data, row * 16)
            for (column in 0 until 16) {
                var parity = false
                for (row in 0 until 7) parity = parity xor data[row * 16 + column]
                data[112 + column] = parity
            }
            val raw = BooleanArray(128)
            b = 0
            for (a in 0 until 128) {
                raw[a] = data[b]
                b += 16
                if (b > 127) b -= 127
            }
            return List(4) { frame ->
                val burst = ByteArray(33)
                for (i in 0 until 32) {
                    if (raw[frame * 32 + i]) {
                        val bit = i + 4
                        burst[14 + bit / 8] = (
                            burst[14 + bit / 8].toInt() or (1 shl (7 - bit % 8))
                            ).toByte()
                    }
                }
                burst
            }
        }

        private fun bytesToBits(bytes: ByteArray): BooleanArray {
            val bits = BooleanArray(bytes.size * 8)
            for (i in bits.indices) {
                bits[i] = (((bytes[i / 8].toInt() and 0xFF) ushr (7 - i % 8)) and 1) != 0
            }
            return bits
        }

        private fun bitsToBytes(bits: BooleanArray): ByteArray {
            val bytes = ByteArray(bits.size / 8)
            for (i in bits.indices) {
                if (bits[i]) bytes[i / 8] = (bytes[i / 8].toInt() or (1 shl (7 - i % 8))).toByte()
            }
            return bytes
        }

        private fun encodeHamming(data: BooleanArray, offset: Int) {
            fun bit(index: Int) = data[offset + index]
            data[offset + 11] = bit(0) xor bit(1) xor bit(2) xor bit(3) xor bit(5) xor bit(7) xor bit(8)
            data[offset + 12] = bit(1) xor bit(2) xor bit(3) xor bit(4) xor bit(6) xor bit(8) xor bit(9)
            data[offset + 13] = bit(2) xor bit(3) xor bit(4) xor bit(5) xor bit(7) xor bit(9) xor bit(10)
            data[offset + 14] = bit(0) xor bit(1) xor bit(2) xor bit(4) xor bit(6) xor bit(7) xor bit(10)
            data[offset + 15] = bit(0) xor bit(2) xor bit(5) xor bit(6) xor bit(8) xor bit(9) xor bit(10)
        }

        private fun decodeHamming(data: BooleanArray, offset: Int): Boolean {
            val row = data.copyOfRange(offset, offset + 16)
            val c0 = row[0] xor row[1] xor row[2] xor row[3] xor row[5] xor row[7] xor row[8]
            val c1 = row[1] xor row[2] xor row[3] xor row[4] xor row[6] xor row[8] xor row[9]
            val c2 = row[2] xor row[3] xor row[4] xor row[5] xor row[7] xor row[9] xor row[10]
            val c3 = row[0] xor row[1] xor row[2] xor row[4] xor row[6] xor row[7] xor row[10]
            val c4 = row[0] xor row[2] xor row[5] xor row[6] xor row[8] xor row[9] xor row[10]
            var syndrome = 0
            if (c0 != row[11]) syndrome = syndrome or 0x01
            if (c1 != row[12]) syndrome = syndrome or 0x02
            if (c2 != row[13]) syndrome = syndrome or 0x04
            if (c3 != row[14]) syndrome = syndrome or 0x08
            if (c4 != row[15]) syndrome = syndrome or 0x10
            if (syndrome == 0) return true
            val error = when (syndrome) {
                0x01 -> 11; 0x02 -> 12; 0x04 -> 13; 0x08 -> 14; 0x10 -> 15
                0x19 -> 0; 0x0B -> 1; 0x1F -> 2; 0x07 -> 3; 0x0E -> 4
                0x15 -> 5; 0x1A -> 6; 0x0D -> 7; 0x13 -> 8; 0x16 -> 9; 0x1C -> 10
                else -> return false
            }
            row[error] = !row[error]
            row.copyInto(data, offset)
            return true
        }
    }
}

/**
 * DMR 264-bit burst 的 AMBE 打包/解包，以及语音 LC 头/结束帧的 RS129+BPTC 编码。
 * 33 字节 burst 中 bit108..155 为 48 位同步/嵌入信令区，其余 216 位承载 3 个 AMBE 帧。
 */
object DmrBurstCodec {
    private val AUDIO_SYNC = hexBytes("755FD7DF75F7")
    private val DATA_SYNC_BS = hexBytes("DFF57D75DF5D")
    // Color Code 1 + DT_VOICE_LC_HEADER(1) / DT_TERMINATOR_WITH_LC(2) 的 Golay(20,8) 码字
    private val SLOT_TYPE_VOICE_LC = hexBytes("11B8C0")
    private val SLOT_TYPE_TERMINATOR = hexBytes("12A590")

    fun extractAmbe27(data: ByteArray, offset: Int): ByteArray {
        require(offset >= 0 && offset + 33 <= data.size) { "DMR burst out of range" }
        val bits = BooleanArray(264)
        for (i in 0 until 33) {
            val value = data[offset + i].toInt() and 0xFF
            for (j in 0 until 8) {
                bits[i * 8 + j] = ((value ushr (7 - j)) and 1) != 0
            }
        }
        val out = ByteArray(27)
        for (k in 0 until 216) {
            val source = if (k < 108) k else k + 48
            if (bits[source]) {
                out[k / 8] = (out[k / 8].toInt() or (1 shl (7 - (k % 8)))).toByte()
            }
        }
        return out
    }

    fun packVoicePayload(ambe27: ByteArray, audioSync: Boolean): ByteArray {
        require(ambe27.size == 27) { "AMBE payload must be 27 bytes" }
        val bits = BooleanArray(264)
        for (k in 0 until 216) {
            val bit = ((ambe27[k / 8].toInt() ushr (7 - (k % 8))) and 1) != 0
            bits[if (k < 108) k else k + 48] = bit
        }
        if (audioSync) writeBits(bits, 108, AUDIO_SYNC, 48)
        return packBurstBits(bits)
    }

    fun packEmbeddedVoicePayload(ambe27: ByteArray, embeddedFrame: ByteArray, sequence: Int): ByteArray {
        require(embeddedFrame.size == 33) { "Embedded LC frame must be a DMR burst" }
        require(sequence in 1..4) { "Embedded LC sequence must be B-E" }
        val data = packVoicePayload(ambe27, audioSync = false)
        data[14] = ((data[14].toInt() and 0xF0) or (embeddedFrame[14].toInt() and 0x0F)).toByte()
        data[15] = embeddedFrame[15]
        data[16] = embeddedFrame[16]
        data[17] = embeddedFrame[17]
        data[18] = ((data[18].toInt() and 0x0F) or (embeddedFrame[18].toInt() and 0xF0)).toByte()
        // MMDVM QR1676：Color Code 1、PI=0，LCSS 依次为 First/Continuation/Continuation/Last。
        val emb = when (sequence) {
            1 -> 0x1391
            4 -> 0x1507
            else -> 0x1774
        }
        data[13] = ((data[13].toInt() and 0xF0) or ((emb ushr 12) and 0x0F)).toByte()
        data[14] = ((data[14].toInt() and 0x0F) or (((emb ushr 8) and 0x0F) shl 4)).toByte()
        data[18] = ((data[18].toInt() and 0xF0) or ((emb ushr 4) and 0x0F)).toByte()
        data[19] = ((data[19].toInt() and 0x0F) or ((emb and 0x0F) shl 4)).toByte()
        return data
    }

    fun encodeFullLc(sourceId: Int, destinationId: Int, terminator: Boolean): ByteArray {
        val data = ByteArray(33)
        val bits = toBits(data)
        writeBits(bits, 108, DATA_SYNC_BS, 48)
        val slotType = if (terminator) SLOT_TYPE_TERMINATOR else SLOT_TYPE_VOICE_LC
        applySlotType(bits, slotType)
        val burst = packBurstBits(bits)
        bptcEncode(encodeLc(sourceId, destinationId, terminator), burst)
        return burst
    }

    private fun encodeLc(sourceId: Int, destinationId: Int, terminator: Boolean): ByteArray {
        val lc = ByteArray(9)
        lc[0] = 0x00 // Group call, PF=0, R=0, FLCO=0
        lc[1] = 0x00 // FID
        lc[2] = 0x00 // options
        lc[3] = ((destinationId ushr 16) and 0xFF).toByte()
        lc[4] = ((destinationId ushr 8) and 0xFF).toByte()
        lc[5] = (destinationId and 0xFF).toByte()
        lc[6] = ((sourceId ushr 16) and 0xFF).toByte()
        lc[7] = ((sourceId ushr 8) and 0xFF).toByte()
        lc[8] = (sourceId and 0xFF).toByte()
        val parity = rs129Encode(lc)
        val mask = if (terminator) 0x99 else 0x96
        val out = ByteArray(12)
        System.arraycopy(lc, 0, out, 0, 9)
        out[9] = (parity[2].toInt() xor mask).toByte()
        out[10] = (parity[1].toInt() xor mask).toByte()
        out[11] = (parity[0].toInt() xor mask).toByte()
        return out
    }

    private fun rs129Encode(msg: ByteArray): ByteArray {
        val parity = IntArray(4)
        for (value in msg) {
            val dbyte = (value.toInt() and 0xFF) xor parity[2]
            for (j in 2 downTo 1) {
                parity[j] = parity[j - 1] xor gfMul(RS_POLY[j], dbyte)
            }
            parity[0] = gfMul(RS_POLY[0], dbyte)
        }
        return ByteArray(4) { (parity[it] and 0xFF).toByte() }
    }

    private fun gfMul(a: Int, b: Int): Int {
        var x = a and 0xFF
        var y = b and 0xFF
        var result = 0
        while (y != 0) {
            if ((y and 1) != 0) result = result xor x
            x = x shl 1
            if ((x and 0x100) != 0) x = x xor 0x11D
            y = y ushr 1
        }
        return result and 0xFF
    }

    private fun bptcEncode(input: ByteArray, output: ByteArray) {
        val deInter = BooleanArray(196)
        var pos = 0
        for (range in BPTC_DATA_RANGES) {
            for (a in range) {
                deInter[a] = ((input[pos / 8].toInt() ushr (7 - (pos % 8))) and 1) != 0
                pos++
            }
        }
        // 9 行 Hamming(15,11,3)
        for (r in 0 until 9) {
            val base = r * 15 + 1
            deInter[base + 11] = xor(deInter, base, intArrayOf(0, 1, 2, 3, 5, 7, 8))
            deInter[base + 12] = xor(deInter, base, intArrayOf(1, 2, 3, 4, 6, 8, 9))
            deInter[base + 13] = xor(deInter, base, intArrayOf(2, 3, 4, 5, 7, 9, 10))
            deInter[base + 14] = xor(deInter, base, intArrayOf(0, 1, 2, 4, 6, 7, 10))
        }
        // 15 列 Hamming(13,9,3)
        for (c in 0 until 15) {
            val col = BooleanArray(13)
            for (a in 0 until 13) col[a] = deInter[c + 1 + a * 15]
            col[9] = col[0] xor col[1] xor col[3] xor col[5] xor col[6]
            col[10] = col[0] xor col[1] xor col[2] xor col[4] xor col[6] xor col[7]
            col[11] = col[0] xor col[1] xor col[2] xor col[3] xor col[5] xor col[7] xor col[8]
            col[12] = col[0] xor col[2] xor col[4] xor col[5] xor col[8]
            for (a in 0 until 13) deInter[c + 1 + a * 15] = col[a]
        }
        val raw = BooleanArray(196)
        for (a in 0 until 196) {
            raw[(a * 181) % 196] = deInter[a]
        }
        for (i in 0 until 12) output[i] = packByte(raw, i * 8)
        val byte96 = packByte(raw, 96).toInt() and 0xFF
        output[12] = ((output[12].toInt() and 0x3F) or ((byte96 ushr 0) and 0xC0)).toByte()
        output[20] = ((output[20].toInt() and 0xFC) or ((byte96 ushr 4) and 0x03)).toByte()
        for (i in 0 until 12) output[21 + i] = packByte(raw, 100 + i * 8)
    }

    private fun xor(bits: BooleanArray, base: Int, indices: IntArray): Boolean {
        var value = false
        for (index in indices) {
            if (bits[base + index]) value = !value
        }
        return value
    }

    private fun packByte(bits: BooleanArray, offset: Int): Byte {
        var value = 0
        for (i in 0 until 8) {
            value = (value shl 1) or (if (bits[offset + i]) 1 else 0)
        }
        return value.toByte()
    }

    private fun toBits(data: ByteArray): BooleanArray {
        val bits = BooleanArray(data.size * 8)
        for (i in data.indices) {
            val value = data[i].toInt() and 0xFF
            for (j in 0 until 8) bits[i * 8 + j] = ((value ushr (7 - j)) and 1) != 0
        }
        return bits
    }

    private fun writeBits(target: BooleanArray, start: Int, source: ByteArray, count: Int) {
        for (i in 0 until count) {
            val bit = ((source[i / 8].toInt() ushr (7 - (i % 8))) and 1) != 0
            target[start + i] = bit
        }
    }

    private fun applySlotType(bits: BooleanArray, slotType: ByteArray) {
        val st0 = slotType[0].toInt() and 0xFF
        val st1 = slotType[1].toInt() and 0xFF
        val st2 = slotType[2].toInt() and 0xFF
        // 20 位 slot type 码字分布在 bit98..107（前 10 位）与 bit156..165（后 10 位）
        val first10 = ((st0 and 0xFF) shl 2) or ((st1 ushr 6) and 0x03)
        val second10 = ((st1 and 0x3F) shl 4) or ((st2 ushr 4) and 0x0F)
        for (i in 0 until 10) {
            bits[98 + i] = ((first10 ushr (9 - i)) and 1) != 0
            bits[156 + i] = ((second10 ushr (9 - i)) and 1) != 0
        }
    }

    private fun packBurstBits(bits: BooleanArray): ByteArray {
        val data = ByteArray(33)
        for (i in 0 until 33) {
            var value = 0
            for (j in 0 until 8) {
                value = (value shl 1) or (if (bits[i * 8 + j]) 1 else 0)
            }
            data[i] = value.toByte()
        }
        return data
    }

    private fun hexBytes(hex: String): ByteArray {
        val result = ByteArray(hex.length / 2)
        for (i in result.indices) {
            result[i] = hex.substring(i * 2, i * 2 + 2).toInt(16).toByte()
        }
        return result
    }

    private val RS_POLY = intArrayOf(64, 56, 14, 1, 0, 0, 0, 0, 0, 0, 0, 0)
    private val BPTC_DATA_RANGES = arrayOf(
        4..11, 16..26, 31..41, 46..56, 61..71,
        76..86, 91..101, 106..116, 121..131
    )
}
