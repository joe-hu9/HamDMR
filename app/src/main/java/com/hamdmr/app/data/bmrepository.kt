package com.hamdmr.app.data

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.InputStreamReader
import java.io.OutputStreamWriter
import java.net.HttpURLConnection
import java.net.URL

/**
 * BrandMeister 面板数据源（对照 hose.brandmeister.network 的实际实现）。
 *
 * 静态列表：https://api.brandmeister.network/v2/talkgroup 返回 {前缀: "国家/地区名"} 映射。
 *
 * 动态活跃通话：
 *   socket.io (Engine.IO v4) polling 连接 wss://api.brandmeister.network path=/lh
 *   连接后 emit:
 *     join("everything")
 *     sendCurrentSessions
 *   然后接收 "mqtt" 事件：{"topic":"LH"|"LH-Startup","payload":"{...session json...}"}
 *   会话字段：SessionID, SessionType(7), DestinationID, DestinationName, SourceCall,
 *            SourceName, TalkerAlias, FlagSet, Start, Stop, Event(Session-Start/Stop/Update), Master
 *   活跃判定：Stop == 0；过滤条件与 hose 站点一致。
 */
data class BmTalkgroup(
    val id: Int,
    val label: String,
    val country: String = "",
    val active: Boolean = false,
    val source: String = "",
    val startTime: Long = 0L,   // 通话开始时间戳（秒），0 表示未知
    val flagCode: String = "",  // ISO 3166-1 alpha-2 国家代码（小写），用于旗帜图标
    val sourceId: Int = 0,      // 发起方 DMR ID
    val alias: String = ""      // 服务器提供的 Talker Alias（别名）
)

/** BM 监听连接状态，用于面板顶部显示诊断信息 */
data class BmStatus(
    val connected: Boolean = false,
    val rawEvents: Int = 0,       // 已收到的 mqtt 事件数
    val matchedEvents: Int = 0,    // 通过过滤条件的事件数
    val error: String = ""         // 最近一次错误描述
)

object BmRepository {
    private const val TAG = "HamDMR-BM"
    private const val TALKGROUP_URL = "https://api.brandmeister.network/v2/talkgroup"
    private const val LH_URL = "https://api.brandmeister.network/lh/?EIO=4&transport=polling"

    private data class ActiveSession(
        val sessionId: String,
        val destId: Int,
        val destName: String,
        val sourceId: Int,
        val sourceCall: String,
        val talkerAlias: String,
        val startTime: Long
    )

    @Volatile
    private var socketJob: Job? = null

    @Volatile
    private var rawEvents: Int = 0

    @Volatile
    private var matchedEvents: Int = 0

    @Volatile
    private var lastError: String = ""

    /** 常用 MCC（移动国家码）→ ISO 3166-1 alpha-2（小写），用于国旗 emoji */
    private val mccToFlag = mapOf(
        202 to "ad", 203 to "be", 204 to "nl", 205 to "by", 206 to "es",
        208 to "fr", 211 to "au", 212 to "mc", 213 to "ad", 214 to "es",
        216 to "hu", 218 to "ba", 219 to "hr", 220 to "rs", 221 to "xk",
        222 to "it", 226 to "ro", 228 to "ch", 230 to "cz", 231 to "sk",
        232 to "at", 234 to "gb", 235 to "gb", 238 to "dk", 240 to "se",
        242 to "no", 244 to "fi", 246 to "lt", 247 to "lv", 248 to "ee",
        250 to "ru", 255 to "ua", 257 to "by", 259 to "md", 260 to "pl",
        262 to "de", 266 to "gi", 268 to "pt", 270 to "lu", 272 to "ie",
        274 to "is", 276 to "al", 278 to "mt", 280 to "cy", 282 to "ge",
        283 to "am", 284 to "bg", 286 to "tr", 288 to "fo", 290 to "gl",
        292 to "sm", 293 to "si", 294 to "mk", 295 to "li", 297 to "me",
        302 to "ca", 308 to "pm", 310 to "us", 311 to "us", 312 to "us",
        313 to "us", 314 to "us", 315 to "us", 316 to "us", 330 to "pr",
        334 to "mx", 338 to "jm", 340 to "gp", 342 to "bb", 344 to "ag",
        346 to "ky", 348 to "vg", 350 to "bm", 352 to "gd", 354 to "ms",
        356 to "kn", 358 to "lc", 360 to "vc", 362 to "cw", 363 to "aw",
        364 to "bs", 365 to "ai", 366 to "dm", 368 to "cu", 370 to "do",
        372 to "ht", 374 to "tt", 376 to "tc", 400 to "az", 401 to "kz",
        402 to "bt", 404 to "in", 405 to "in", 406 to "in", 410 to "pk",
        412 to "af", 413 to "lk", 414 to "mm", 415 to "lb", 416 to "jo",
        417 to "sy", 418 to "iq", 419 to "kw", 420 to "sa", 421 to "ye",
        422 to "om", 424 to "ae", 425 to "il", 426 to "bh", 427 to "qa",
        428 to "mn", 429 to "np", 430 to "ae", 431 to "ae", 432 to "ir",
        434 to "uz", 436 to "tj", 437 to "kg", 438 to "tm", 440 to "jp",
        441 to "jp", 450 to "kr", 452 to "vn", 454 to "hk", 455 to "mo",
        456 to "kh", 457 to "la", 460 to "cn", 461 to "cn", 466 to "tw",
        467 to "kp", 470 to "bd", 472 to "mv", 502 to "my", 505 to "au",
        510 to "id", 514 to "tl", 515 to "ph", 520 to "th", 525 to "sg",
        528 to "bn", 530 to "nz", 536 to "nr", 537 to "pg", 539 to "to",
        540 to "sb", 541 to "vu", 542 to "fj", 543 to "wf", 544 to "as",
        545 to "ki", 546 to "nc", 547 to "pf", 548 to "ck", 549 to "ws",
        550 to "fm", 551 to "mh", 552 to "pw", 553 to "tv", 555 to "nu",
        602 to "eg", 603 to "dz", 604 to "ma", 605 to "tn", 606 to "ly",
        607 to "gm", 608 to "sn", 609 to "mr", 610 to "ml", 611 to "gn",
        612 to "ci", 613 to "bf", 614 to "ne", 615 to "tg", 616 to "bj",
        617 to "mu", 618 to "lr", 619 to "sl", 620 to "gh", 621 to "ng",
        622 to "td", 623 to "cf", 624 to "cm", 625 to "cv", 626 to "st",
        627 to "gq", 628 to "ga", 629 to "cg", 630 to "cd", 631 to "ao",
        632 to "gw", 633 to "sc", 634 to "sd", 635 to "rw", 636 to "et",
        637 to "so", 638 to "dj", 639 to "ke", 640 to "tz", 641 to "ug",
        642 to "bi", 643 to "mz", 645 to "zm", 646 to "mg", 647 to "re",
        648 to "zw", 649 to "na", 650 to "mw", 651 to "ls", 652 to "bw",
        653 to "sz", 654 to "km", 655 to "za", 657 to "er", 702 to "bz",
        704 to "gt", 706 to "sv", 708 to "hn", 710 to "ni", 712 to "cr",
        714 to "pa", 716 to "pe", 722 to "ar", 724 to "br", 730 to "cl",
        732 to "co", 734 to "ve", 736 to "bo", 738 to "gy", 740 to "ec",
        742 to "gf", 744 to "py", 746 to "sr", 748 to "uy", 750 to "fk"
    )

    /** 根据 TG ID 前 3 位（MCC）猜测国家代码 */
    fun flagCodeForTalkgroup(tgId: Int): String {
        val s = tgId.toString()
        if (s.length < 3) return ""
        val mcc = s.substring(0, 3).toIntOrNull() ?: return ""
        return mccToFlag[mcc] ?: ""
    }

    /** 拉取静态国家/地区 → 通话组前缀映射 */
    suspend fun fetchStaticTalkgroups(): Map<Int, String> = withContext(Dispatchers.IO) {
        try {
            val conn = (URL(TALKGROUP_URL).openConnection() as HttpURLConnection).apply {
                connectTimeout = 15000
                readTimeout = 15000
                requestMethod = "GET"
            }
            conn.inputStream.use { stream ->
                val text = InputStreamReader(stream, Charsets.UTF_8).readText()
                val obj = JSONObject(text)
                val result = sortedMapOf<Int, String>()
                val keys = obj.keys()
                while (keys.hasNext()) {
                    val k = keys.next()
                    val id = k.toIntOrNull() ?: continue
                    if (id <= 90) continue // 过滤 Local/Cluster/Regional 等非国家组
                    result[id] = obj.getString(k)
                }
                result
            }
        } catch (t: Throwable) {
            emptyMap()
        }
    }

    /** 当前连接状态快照（诊断用） */
    fun currentStatus() = BmStatus(
        connected = socketJob?.isActive == true,
        rawEvents = rawEvents,
        matchedEvents = matchedEvents,
        error = lastError
    )

    /**
     * 启动实时监听。每次活跃通话组集合变化时回调完整列表，
     * 同时每次状态变化（连接/错误/事件计数）回调 status。
     * 内部自动重连；通过 stopListening() 停止。
     */
    fun startListening(
        scope: CoroutineScope,
        onActiveChanged: (List<BmTalkgroup>) -> Unit,
        onStatus: (BmStatus) -> Unit = {}
    ) {
        stopListening()
        rawEvents = 0
        matchedEvents = 0
        lastError = ""
        socketJob = scope.launch(Dispatchers.IO) {
            val sessions = LinkedHashMap<Int, ActiveSession>()
            while (isActive) {
                try {
                    onStatus(currentStatus().copy(connected = true))
                    runSessionLoop(sessions, onActiveChanged, onStatus)
                } catch (t: Throwable) {
                    lastError = t.javaClass.simpleName + ": " + (t.message ?: "").take(80)
                    onStatus(currentStatus())
                }
                if (isActive) delay(2000)
            }
        }
    }

    private suspend fun runSessionLoop(
        sessions: LinkedHashMap<Int, ActiveSession>,
        onActiveChanged: (List<BmTalkgroup>) -> Unit,
        onStatus: (BmStatus) -> Unit
    ) {
        // 1. Engine.IO 握手：响应形如 0{"sid":"...","upgrades":[...],...}
        val handShake = httpGet(LH_URL, 20000) ?: return
        val braceIdx = handShake.indexOf('{')
        if (braceIdx < 0) {
            lastError = "握手响应缺少 JSON"
            onStatus(currentStatus())
            return
        }
        val sid = try {
            JSONObject(handShake.substring(braceIdx)).optString("sid")
        } catch (t: Throwable) {
            lastError = "握手解析失败：" + (t.message ?: "").take(60)
            onStatus(currentStatus())
            return
        }.takeIf { it.isNotEmpty() } ?: run {
            lastError = "握手缺少 sid"
            onStatus(currentStatus())
            return
        }
        lastError = ""

        val base = "$LH_URL&sid=$sid"

        // 2. socket.io connect
        postRaw(base, "40")
        // 读取 connect ack (40{...})
        httpGet(base, 8000)

        // 3. 订阅（与 hose 站点一致）
        postRaw(base, "42[\"join\",\"everything\"]")
        postRaw(base, "42[\"sendCurrentSessions\"]")

        // 4. 长轮询读事件
        while (true) {
            val payload = httpGet(base, 30000) ?: return // 超时/断开 → 重连
            if (payload.isBlank()) continue
            val trimmed = payload.trim()
            if (trimmed == "2" || trimmed.startsWith("2")) {
                // Engine.IO ping → 回 pong
                postRaw(base, "3")
                continue
            }
            if (trimmed.startsWith("1")) return // close
            lastError = "" // 收到数据说明连接正常，清除偶发错误提示
            handlePayload(payload, sessions, onActiveChanged, onStatus)
        }
    }

    private fun handlePayload(
        raw: String,
        sessions: LinkedHashMap<Int, ActiveSession>,
        onActiveChanged: (List<BmTalkgroup>) -> Unit,
        onStatus: (BmStatus) -> Unit
    ) {
        val now = System.currentTimeMillis() / 1000L
        var changed = false
        for (arr in extractEventArrays(raw)) {
            val eventName = arr.optString(0)
            if (eventName != "mqtt") continue
            rawEvents++
            val envelope = arr.optJSONObject(1) ?: continue
            val topic = envelope.optString("topic")
            if (topic != "LH" && topic != "LH-Startup") continue
            val payloadStr = envelope.optString("payload")
            val n = try {
                JSONObject(payloadStr)
            } catch (_: Throwable) {
                continue
            }
            // 与 hose.brandmeister.network 相同的过滤条件
            if (n.optInt("SessionType", -1) != 7) continue
            val destId = n.optInt("DestinationID", 0)
            if (destId <= 90 || destId > 999999) continue
            val flagSet = n.optInt("FlagSet", 0)
            if ((flagSet and 1) != 0 || (flagSet and 2) != 0) continue
            val stop = n.optLong("Stop", 0L)
            if (stop != 0L && now - stop > 180) continue

            matchedEvents++
            val sessionId = n.optString("SessionID")
            val startTs = n.optLong("Start", 0L)
            if (stop == 0L) {
                // 该通话组已有其它活跃会话 → 忽略新会话（与 hose 行为一致）
                val existing = sessions[destId]
                if (existing != null && existing.sessionId != sessionId && existing.sessionId.isNotEmpty()) {
                    // 已有活跃会话，忽略
                } else {
                    val destName = n.optString("DestinationName")
                    val sourceCall = n.optString("SourceCall")
                    val sourceId = n.optInt("SourceID", 0)
                    val talkerAlias = n.optString("TalkerAlias")
                    sessions[destId] = ActiveSession(
                        sessionId, destId, destName, sourceId, sourceCall, talkerAlias, startTs
                    )
                    changed = true
                }
            } else {
                // 会话结束：仅当 sessionId 匹配时移除该通话组
                val cur = sessions[destId]
                if (cur == null || cur.sessionId == sessionId) {
                    if (sessions.remove(destId) != null) changed = true
                }
            }
        }
        onStatus(currentStatus())
        if (changed) {
            val list = sessions.values.sortedBy { it.destId }.map { s ->
                val label = s.destName.trim().ifEmpty { "TG ${s.destId}" }
                BmTalkgroup(
                    id = s.destId,
                    label = label,
                    active = true,
                    source = s.sourceCall.ifBlank { s.talkerAlias },
                    startTime = s.startTime,
                    flagCode = flagCodeForTalkgroup(s.destId),
                    sourceId = s.sourceId,
                    alias = s.talkerAlias.trim()
                )
            }
            onActiveChanged(list)
        }
    }

    /** 从 Engine.IO polling 响应中扫描所有 `42[...]` 事件并解析（兼容多条事件直接拼接） */
    private fun extractEventArrays(raw: String): List<JSONArray> {
        val out = ArrayList<JSONArray>()
        var idx = raw.indexOf("42[")
        while (idx >= 0) {
            val start = idx + 2 // 指向 '['
            var depth = 0
            var inStr = false
            var esc = false
            var end = -1
            var i = start
            while (i < raw.length) {
                val ch = raw[i]
                if (inStr) {
                    if (esc) esc = false
                    else if (ch == '\\') esc = true
                    else if (ch == '"') inStr = false
                } else {
                    when (ch) {
                        '"' -> inStr = true
                        '[', '{' -> depth++
                        ']', '}' -> {
                            depth--
                            if (depth == 0) {
                                end = i
                                break
                            }
                        }
                    }
                }
                i++
            }
            if (end < 0) break
            try {
                out.add(JSONArray(raw.substring(start, end + 1)))
            } catch (_: Throwable) {
            }
            idx = raw.indexOf("42[", end + 1)
        }
        return out
    }

    private fun httpGet(url: String, timeoutMs: Int): String? {
        return try {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 8000
                readTimeout = timeoutMs
                requestMethod = "GET"
            }
            conn.inputStream.use { InputStreamReader(it, Charsets.UTF_8).readText() }
        } catch (t: Throwable) {
            // sid 过期时服务端返回 400 → FileNotFoundException，属正常重连，不提示为错误
            if (t !is java.io.FileNotFoundException) {
                lastError = t.javaClass.simpleName
            }
            null
        }
    }

    private fun postRaw(url: String, body: String) {
        try {
            val conn = (URL(url).openConnection() as HttpURLConnection).apply {
                connectTimeout = 10000
                readTimeout = 8000
                requestMethod = "POST"
                doOutput = true
                setRequestProperty("Content-Type", "text/plain;charset=UTF-8")
            }
            OutputStreamWriter(conn.outputStream, Charsets.UTF_8).use { it.write(body) }
            conn.inputStream.use { it.read() }
        } catch (_: Throwable) {
        }
    }

    fun stopListening() {
        socketJob?.cancel()
        socketJob = null
    }
}
