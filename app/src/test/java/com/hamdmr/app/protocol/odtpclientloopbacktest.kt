package com.hamdmr.app.protocol

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.concurrent.CountDownLatch
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.TimeUnit

class OdtpClientLoopbackTest {
    private data class CallHeader(val sourceId: Int, val destinationId: Int, val callsign: String?)

    @Test
    fun fullHandshakeReceiveTalkgroupSwitchTransmitAndClose() = runBlocking {
        val server = DatagramSocket(0, InetAddress.getByName("127.0.0.1"))
        server.soTimeout = 5_000
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val states = LinkedBlockingQueue<String>()
        val headers = LinkedBlockingQueue<CallHeader>()
        val audioFrames = LinkedBlockingQueue<ByteArray>()
        val reports = LinkedBlockingQueue<String>()
        val callEnded = CountDownLatch(1)
        val busy = CountDownLatch(1)
        val failures = LinkedBlockingQueue<String>()
        val gpsLocations = LinkedBlockingQueue<Pair<Double, Double>>()

        val listener = object : OdtpListener {
            override fun onStateChanged(state: LinkState, detail: String) {
                states.offer("$state|$detail")
            }

            override fun onServerReport(text: String) {
                reports.offer(text)
            }

            override fun onCallHeader(sourceId: Int, destinationId: Int, callsign: String?) {
                headers.offer(CallHeader(sourceId, destinationId, callsign))
            }

            override fun onAudioFrame(payload: ByteArray) {
                audioFrames.offer(payload)
            }

            override fun onCallEnd() {
                callEnded.countDown()
            }

            override fun onBusyNotice() {
                busy.countDown()
            }

            override fun onFailure(message: String) {
                failures.offer(message)
            }

            override fun onInCallGps(latitude: Double, longitude: Double) {
                gpsLocations.offer(latitude to longitude)
            }
        }

        val client = OdtpClient(scope, listener, "HamDMR-test/1.0")
        try {
            client.connect(ConnectionConfig("127.0.0.1", server.localPort, 4601234, "s3cret", 91))

            // 1. Client announces itself with KEEP_ALIVE + RewindVersionData.
            val first = receive(server)
            assertEquals(Rewind.TYPE_KEEP_ALIVE, first.type)
            assertEquals(0L, first.sequence)
            assertEquals(0, first.flags)
            val ka = ByteBuffer.wrap(first.payload).order(ByteOrder.LITTLE_ENDIAN)
            assertEquals(4601234, ka.int)
            assertEquals(Rewind.SERVICE_OPEN_TERMINAL, ka.get().toInt() and 0xFF)
            assertEquals("HamDMR-test/1.0", String(first.payload, 5, first.payload.size - 5))

            // 2. Server challenges, client answers SHA-256(salt + password).
            val salt = byteArrayOf(9, 8, 7, 6, 5, 4, 3, 2, 1)
            server.send(packetTo(server, clientAddress(server), Rewind.packet(Rewind.TYPE_CHALLENGE, 0, 0, salt)))
            val auth = receive(server)
            assertEquals(Rewind.TYPE_AUTHENTICATION, auth.type)
            assertEquals(1L, auth.sequence)
            assertArrayEquals(OdtpPackets.authDigest(salt, "s3cret"), auth.payload)

            // 3. Empty KEEP_ALIVE confirms authentication; client subscribes to TG 91.
            val serverAddr = lastClientAddress!!
            server.send(packetTo(server, serverAddr, Rewind.packet(Rewind.TYPE_KEEP_ALIVE, 0, 0, ByteArray(0))))
            val subscription = receive(server)
            assertEquals(Rewind.TYPE_SUBSCRIPTION, subscription.type)
            assertEquals(2L, subscription.sequence)
            val subPayload = ByteBuffer.wrap(subscription.payload).order(ByteOrder.LITTLE_ENDIAN)
            assertEquals(Rewind.SESSION_TYPE_GROUP_VOICE, subPayload.int)
            assertEquals(91, subPayload.int)

            // 4. Subscription ack moves the client to READY.
            server.send(packetTo(server, serverAddr, Rewind.packet(Rewind.TYPE_SUBSCRIPTION, 0, 0, ByteArray(0))))
            withTimeout(3_000) {
                while (client.linkState != LinkState.READY) delay(10)
            }
            assertEquals(LinkState.READY, client.linkState)
            assertTrue(states.any { it.startsWith("READY|") })

            // 5. Incoming call: super header -> callsign + TG, audio forwarded verbatim, terminator ends call.
            val superPayload = ByteBuffer.allocate(36).order(ByteOrder.LITTLE_ENDIAN)
                .putInt(Rewind.SESSION_TYPE_GROUP_VOICE)
                .putInt(4601234)
                .putInt(460)
                .put("BG7ABC\u0000\u0000\u0000\u0000".toByteArray())
                .put("China\u0000\u0000\u0000\u0000\u0000".toByteArray())
                .array()
            server.send(packetTo(server, serverAddr, Rewind.packet(Rewind.TYPE_SUPER_HEADER, 0, 0, superPayload)))
            val header = headers.poll(3, TimeUnit.SECONDS)
            assertNotNull(header)
            assertEquals(4601234, header!!.sourceId)
            assertEquals(460, header.destinationId)
            assertEquals("BG7ABC", header.callsign)

            val rxAudio = ByteArray(27) { (it + 0x20).toByte() }
            server.send(packetTo(server, serverAddr, Rewind.packet(Rewind.TYPE_DMR_AUDIO_FRAME, Rewind.FLAG_REAL_TIME_1, 0, rxAudio)))
            val receivedAudio = audioFrames.poll(3, TimeUnit.SECONDS)
            assertNotNull(receivedAudio)
            assertArrayEquals(rxAudio, receivedAudio)

            // Embedded GPS Info LC 应被解析并回调经纬度。
            server.send(packetTo(server, serverAddr, OdtpPackets.embeddedGps(39.9042, 116.4074, 1)))
            val gps = gpsLocations.poll(3, TimeUnit.SECONDS)
            assertNotNull(gps)
            assertEquals(39.9042, gps!!.first, 0.001)
            assertEquals(116.4074, gps.second, 0.001)

            server.send(packetTo(server, serverAddr, Rewind.packet(Rewind.TYPE_VOICE_TERMINATOR, Rewind.FLAG_REAL_TIME_1, 1, ByteArray(0))))
            assertTrue(callEnded.await(3, TimeUnit.SECONDS))

            // Server notices reach the listener.
            server.send(packetTo(server, serverAddr, Rewind.packet(Rewind.TYPE_BUSY_NOTICE, 0, 0, ByteArray(0))))
            assertTrue(busy.await(3, TimeUnit.SECONDS))
            server.send(packetTo(server, serverAddr, Rewind.packet(Rewind.TYPE_REPORT, 0, 0, "maintenance".toByteArray())))
            assertEquals("maintenance", reports.poll(3, TimeUnit.SECONDS))

            // 6. Switching talkgroup while ready: SUBSCRIPTION(460) then CANCELLING(91).
            client.changeTalkgroup(460)
            val newSub = receive(server)
            assertEquals(Rewind.TYPE_SUBSCRIPTION, newSub.type)
            assertEquals(3L, newSub.sequence)
            val newSubPayload = ByteBuffer.wrap(newSub.payload).order(ByteOrder.LITTLE_ENDIAN)
            assertEquals(Rewind.SESSION_TYPE_GROUP_VOICE, newSubPayload.int)
            assertEquals(460, newSubPayload.int)
            val cancel = receive(server)
            assertEquals(Rewind.TYPE_CANCELLING, cancel.type)
            assertEquals(4L, cancel.sequence)
            val cancelPayload = ByteBuffer.wrap(cancel.payload).order(ByteOrder.LITTLE_ENDIAN)
            assertEquals(Rewind.SESSION_TYPE_GROUP_VOICE, cancelPayload.int)
            assertEquals(91, cancelPayload.int)
            // 服务端确认订阅与取消，结束切换重传状态
            server.send(packetTo(server, serverAddr, Rewind.packet(Rewind.TYPE_SUBSCRIPTION, 0, 0, ByteArray(0))))
            server.send(packetTo(server, serverAddr, Rewind.packet(Rewind.TYPE_CANCELLING, 0, 0, ByteArray(0))))

            // 7. Transmit path: three real-time voice headers, audio frame, terminator.
            assertTrue(client.startVoice(460, 4601234))
            repeat(3) { index ->
                val voiceHeader = receive(server)
                assertEquals(Rewind.TYPE_VOICE_HEADER, voiceHeader.type)
                assertEquals(Rewind.FLAG_REAL_TIME_1, voiceHeader.flags)
                assertEquals(index.toLong(), voiceHeader.sequence)
                val lc = OdtpPackets.parseVoiceHeader(voiceHeader.payload)
                assertNotNull(lc)
                assertEquals(460, lc!!.destinationId)
                assertEquals(4601234, lc.sourceId)
            }
            val txAudio = ByteArray(27) { 0x55 }
            assertTrue(client.sendAudio(txAudio))
            val txFrame = receive(server)
            assertEquals(Rewind.TYPE_DMR_AUDIO_FRAME, txFrame.type)
            assertEquals(Rewind.FLAG_REAL_TIME_1, txFrame.flags)
            assertEquals(3L, txFrame.sequence)
            assertArrayEquals(txAudio, txFrame.payload)
            assertTrue(client.endVoice())
            val terminator = receive(server)
            assertEquals(Rewind.TYPE_VOICE_TERMINATOR, terminator.type)
            assertEquals(Rewind.FLAG_REAL_TIME_1, terminator.flags)
            assertEquals(4L, terminator.sequence)

            // 发射 GPS：与 STFU 一致，DMR_EMBEDDED_DATA 为 9 字节原始 LC 负载。
            assertTrue(client.sendGpsLocation(31.2304, 121.4737))
            val txGps = receive(server)
            assertEquals(Rewind.TYPE_DMR_EMBEDDED_DATA, txGps.type)
            assertEquals(Rewind.FLAG_REAL_TIME_1, txGps.flags)
            assertEquals(5L, txGps.sequence)
            assertEquals(9, txGps.payload.size)
            val parsedGps = OdtpPackets.parseEmbeddedGps(txGps.payload)
            assertNotNull(parsedGps)
            assertEquals(31.2304, parsedGps!!.latitude, 0.001)
            assertEquals(121.4737, parsedGps.longitude, 0.001)

            // Sequence counters are independent: the next routine frame continues at 5.
            client.disconnect()
            val close = receive(server)
            assertEquals(Rewind.TYPE_CLOSE, close.type)
            assertEquals(0, close.flags)
            assertEquals(5L, close.sequence)
            withTimeout(3_000) {
                while (client.linkState != LinkState.DISCONNECTED) delay(10)
            }
            assertTrue(states.any { it.startsWith("DISCONNECTED|") })
            assertTrue(failures.isEmpty())
        } finally {
            client.disconnect()
            server.close()
            scope.cancel()
        }
    }

    @Test
    fun voiceHeaderOnlyCallStartsCallWithoutSuperHeader() = runBlocking {
        val server = DatagramSocket(0, InetAddress.getByName("127.0.0.1"))
        server.soTimeout = 5_000
        val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val headers = LinkedBlockingQueue<CallHeader>()
        val listener = object : OdtpListener {
            override fun onStateChanged(state: LinkState, detail: String) {}
            override fun onServerReport(text: String) {}
            override fun onCallHeader(sourceId: Int, destinationId: Int, callsign: String?) {
                headers.offer(CallHeader(sourceId, destinationId, callsign))
            }
            override fun onAudioFrame(payload: ByteArray) {}
            override fun onCallEnd() {}
            override fun onBusyNotice() {}
            override fun onFailure(message: String) {}
            override fun onInCallGps(latitude: Double, longitude: Double) {}
        }
        val client = OdtpClient(scope, listener, "HamDMR-test/1.0")
        try {
            client.connect(ConnectionConfig("127.0.0.1", server.localPort, 4601234, "pw", 91))
            receive(server) // keepalive
            server.send(packetTo(server, lastClientAddress!!, Rewind.packet(Rewind.TYPE_CHALLENGE, 0, 0, byteArrayOf(1, 2, 3))))
            receive(server) // auth
            server.send(packetTo(server, lastClientAddress!!, Rewind.packet(Rewind.TYPE_KEEP_ALIVE, 0, 0, ByteArray(0))))
            receive(server) // subscription
            server.send(packetTo(server, lastClientAddress!!, Rewind.packet(Rewind.TYPE_SUBSCRIPTION, 0, 0, ByteArray(0))))
            withTimeout(3_000) { while (client.linkState != LinkState.READY) delay(10) }

            val voiceHeaderPayload = OdtpPackets.voiceHeader(91, 3100001, 0).copyOfRange(Rewind.HEADER_SIZE, Rewind.HEADER_SIZE + 12)
            server.send(packetTo(server, lastClientAddress!!, Rewind.packet(Rewind.TYPE_VOICE_HEADER, Rewind.FLAG_REAL_TIME_1, 0, voiceHeaderPayload)))
            val header = headers.poll(3, TimeUnit.SECONDS)
            assertNotNull(header)
            assertEquals(3100001, header!!.sourceId)
            assertEquals(91, header.destinationId)
            assertEquals(null, header.callsign)
        } finally {
            client.disconnect()
            server.close()
            scope.cancel()
        }
    }

    private var lastClientAddress: java.net.SocketAddress? = null

    private fun clientAddress(server: DatagramSocket): java.net.SocketAddress = lastClientAddress!!

    private fun packetTo(server: DatagramSocket, address: java.net.SocketAddress, data: ByteArray): DatagramPacket =
        DatagramPacket(data, data.size, address)

    private fun receive(server: DatagramSocket): RewindPacket {
        val buffer = ByteArray(1024)
        val datagram = DatagramPacket(buffer, buffer.size)
        server.receive(datagram)
        lastClientAddress = datagram.socketAddress
        val parsed = Rewind.parse(buffer, datagram.length)
        assertNotNull(parsed)
        return parsed!!
    }
}
