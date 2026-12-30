package com.hamdmr.app.protocol

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.BufferedReader
import java.io.BufferedWriter
import java.net.InetSocketAddress
import java.net.Socket

/**
 * APRS-IS TCP 客户端：登录、发送 APRS 报文以及解析收到的 APRS 位置报文。
 * 内置 60 秒心跳保活与断线自动重连，避免移动网络 NAT 超时导致频繁掉线。
 */
class AprsIsClient(
    private val scope: CoroutineScope,
    private val listener: Listener
) {
    interface Listener {
        fun onStateChanged(state: String, detail: String)
        fun onAprsPosition(callsign: String, latitude: Double, longitude: Double, comment: String)
    }

    private data class LoginParams(
        val host: String,
        val port: Int,
        val callsign: String,
        val passcode: String,
        val filter: String,
        val version: String
    )

    @Volatile
    private var socket: Socket? = null
    @Volatile
    private var writer: BufferedWriter? = null
    private var job: Job? = null

    @Volatile
    private var manualStop = false
    @Volatile
    private var authFailed = false
    @Volatile
    private var params: LoginParams? = null

    @Volatile
    var isConnected: Boolean = false
        private set

    fun connect(host: String, port: Int, callsign: String, passcode: String, filter: String, version: String) {
        val call = callsign.trim().uppercase()
        params = LoginParams(host, port, call, passcode.trim().ifBlank { "-1" }, filter.trim(), version)
        manualStop = false
        authFailed = false
        job?.cancel()
        job = scope.launch(Dispatchers.IO) { runLoop() }
    }

    private suspend fun runLoop() {
        var attempt = 0
        while (scope.isActive && !manualStop && !authFailed) {
            val p = params ?: return
            val login = buildString {
                append("user ").append(p.callsign)
                append(" pass ").append(p.passcode)
                append(" vers HamDMR ").append(p.version)
                if (p.filter.isNotEmpty()) append(" filter ").append(p.filter)
            }
            listener.onStateChanged("connecting", "正在连接 APRS-IS ${p.host}:${p.port}…")
            var connectedOnce = false
            // 本轮的连接对象使用局部引用，避免旧协程清理掉新连接的 socket/writer
            var localSocket: Socket? = null
            var localWriter: BufferedWriter? = null
            try {
                val s = Socket()
                localSocket = s
                s.connect(InetSocketAddress(p.host, p.port), 10_000)
                // 不使用读超时：Android 上 BufferedReader 读超时可能关闭底层输入流，
                // 进而关闭整个 Socket，导致后续写失败（表现为“连接中断”）
                s.soTimeout = 0
                // 使用 UTF-8 编解码，支持 APRS 注释中的中文（纯 ASCII 协议行编码结果不变）
                val reader: BufferedReader = s.getInputStream().bufferedReader(Charsets.UTF_8)
                val w = s.getOutputStream().bufferedWriter(Charsets.UTF_8)
                localWriter = w
                synchronized(this@AprsIsClient) {
                    if (manualStop) return
                    socket = s
                    writer = w
                }
                synchronized(this@AprsIsClient) {
                    w.write(login + "\r\n")
                    w.flush()
                }

                // 登录不阻塞：立即置为已连接，保证“立即发送信标”可用
                isConnected = true
                connectedOnce = true
                attempt = 0
                listener.onStateChanged("connected", "已登录 APRS-IS · ${p.callsign}")

                // 心跳保活：每 60 秒发送一行注释，# 开头不会被转发，仅维持 TCP 连接
                val heartbeat = scope.launch(Dispatchers.IO) {
                    while (isActive && !manualStop) {
                        delay(60_000)
                        if (!sendRaw("# HamDMR keepalive")) {
                            // 心跳写失败说明连接已死，关闭 socket 让读取循环退出并重连
                            runCatching { localSocket?.close() }
                            break
                        }
                    }
                }
                try {
                    while (scope.isActive && !manualStop) {
                        val line = reader.readLine() ?: break
                        // 异步校验登录结果：仅在服务端明确拒绝时提示
                        if (line.contains("logresp") && line.contains("unverified")) {
                            authFailed = true
                            listener.onStateChanged("error", "APRS-IS 呼号或密码错误（unverified），请检查后重新连接")
                            break
                        }
                        handleLine(line)
                    }
                } finally {
                    heartbeat.cancel()
                }
            } catch (t: Throwable) {
                if (manualStop || !scope.isActive) return
            } finally {
                // 只有当全局引用仍指向本轮连接时才清理，避免旧协程清掉新连接
                synchronized(this@AprsIsClient) {
                    if (socket === localSocket) {
                        isConnected = false
                        writer = null
                        socket = null
                    }
                }
                runCatching { localSocket?.close() }
            }
            if (manualStop || !scope.isActive || authFailed) break
            attempt++
            val waitMs = (if (connectedOnce) 5_000L else minOf(30_000L, 3_000L * attempt))
            listener.onStateChanged("reconnecting", "APRS-IS 连接中断，${waitMs / 1000} 秒后自动重连…")
            delay(waitMs)
        }
    }

    /** 底层写一行，供心跳使用 */
    private fun sendRaw(line: String): Boolean {
        val w = writer ?: return false
        return try {
            synchronized(this) {
                w.write(line + "\r\n")
                w.flush()
            }
            true
        } catch (_: Throwable) {
            // 写失败说明连接已死，仅标记失败；不主动关闭 socket，
            // 让读取循环的 soTimeout 自然检测后触发自动重连，避免反复重建连接
            false
        }
    }

    fun disconnect(silent: Boolean = false) {
        manualStop = true
        isConnected = false
        runCatching { writer?.flush() }
        writer = null
        runCatching { socket?.close() }
        socket = null
        job?.cancel()
        job = null
        if (!silent) {
            listener.onStateChanged("disconnected", "未连接 APRS-IS")
        }
    }

    /**
     * 发送一行 APRS 报文。
     * Android 禁止在主线程做网络 IO，这里统一切到 IO 线程执行，
     * 否则调用方（ViewModel 主线程协程）会触发 NetworkOnMainThreadException 而静默失败。
     */
    fun sendLine(line: String): Boolean {
        if (!isConnected) return false
        return try {
            kotlinx.coroutines.runBlocking(Dispatchers.IO) { sendRaw(line) }
        } catch (_: Throwable) {
            false
        }
    }

    private fun handleLine(line: String) {
        if (line.isEmpty() || line.startsWith("#")) return
        val colon = line.indexOf(':')
        if (colon <= 0) return
        val header = line.substring(0, colon)
        val body = line.substring(colon + 1)
        val source = header.substringBefore('>').substringBefore(',').trim().uppercase()
        if (source.isEmpty()) return
        val pos = parsePosition(body) ?: return
        listener.onAprsPosition(source, pos.first, pos.second, body)
    }

    private fun parsePosition(body: String): Pair<Double, Double>? {
        var text = body
        if (text.startsWith("@") || text.startsWith("/")) {
            if (text.length < 8) return null
            text = text.substring(8)
        }
        if (text.isEmpty() || (text[0] != '!' && text[0] != '=')) return null
        val s = text.substring(1)
        // 无注释的位置报文最小长度为 18：DDMM.mmN/DDDMM.mmE
        if (s.length < 18) return null
        val table = s[8]
        if (table != '/' && table != '\\') return null
        val latStr = s.substring(0, 8)
        val lonStr = s.substring(9, 18)
        val latDeg = latStr.substring(0, 2).toIntOrNull() ?: return null
        val latMin = latStr.substring(2, 7).toDoubleOrNull() ?: return null
        val ns = latStr[7]
        val lonDeg = lonStr.substring(0, 3).toIntOrNull() ?: return null
        val lonMin = lonStr.substring(3, 8).toDoubleOrNull() ?: return null
        val ew = lonStr[8]
        if (ns != 'N' && ns != 'S') return null
        if (ew != 'E' && ew != 'W') return null
        if (latMin < 0.0 || latMin >= 60.0 || lonMin < 0.0 || lonMin >= 60.0) return null
        var lat = latDeg + latMin / 60.0
        var lon = lonDeg + lonMin / 60.0
        if (ns == 'S') lat = -lat
        if (ew == 'W') lon = -lon
        if (lat < -90 || lat > 90 || lon < -180 || lon > 180) return null
        return Pair(lat, lon)
    }
}
