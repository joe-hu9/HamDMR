package com.hamdmr.app.data

import org.json.JSONArray
import org.json.JSONObject
import java.io.IOException

/**
 * Parsers for the official BrandMeister and RadioID JSON responses.
 */
object OfficialDataParser {
    fun parseMasters(json: String): List<MasterServer> {
        val array = JSONArray(json)
        val result = ArrayList<MasterServer>(array.length())
        for (i in 0 until array.length()) {
            val item = array.optJSONObject(i) ?: continue
            val id = item.optInt("id", 0)
            val address = item.optString("address", "").trim()
            if (id <= 0 || address.isEmpty()) continue
            val isCustom = item.optBoolean("isCustom", false)
            result += MasterServer(
                id = id,
                country = item.optString("country", "").trim(),
                address = address,
                port = item.optInt("port", if (isCustom) 62031 else 54006),
                protocol = item.optString("protocol", if (isCustom) "Homebrew" else "ODTP"),
                password = item.optString("password", ""),
                isCustom = isCustom,
                useOptions = item.optBoolean("useOptions", false),
                options = item.optString("options", "")
            )
        }
        return result.sortedBy { it.id }
    }

    fun parseTalkgroups(json: String): List<Talkgroup> {
        val root = JSONObject(json)
        val result = ArrayList<Talkgroup>()
        val keys = root.keys()
        while (keys.hasNext()) {
            val key = keys.next()
            val id = key.toIntOrNull() ?: continue
            val name = root.optString(key, "").trim()
            if (id <= 0 || name.isEmpty()) continue
            result += Talkgroup(id, name)
        }
        return result.sortedBy { it.id }
    }

    /**
     * 解析版本发布接口响应（Gitea /releases 数组，兼容单对象格式），
     * 从 tag_name 提取版本号并取第一个 .apk 资产下载地址，返回版本最大的 release。
     */
    fun parseLatestRelease(json: String): LatestRelease {
        val trimmed = json.trim()
        val releases = if (trimmed.startsWith("[")) {
            JSONArray(trimmed)
        } else {
            JSONArray().put(JSONObject(trimmed))
        }
        var best: LatestRelease? = null
        for (i in 0 until releases.length()) {
            val item = releases.optJSONObject(i) ?: continue
            val tagName = item.optString("tag_name", "").trim()
            val version = Regex("(\\d+(?:\\.\\d+)+)").find(tagName)?.groupValues?.get(1) ?: tagName
            if (version.isEmpty()) continue
            val assets = item.optJSONArray("assets") ?: continue
            var apkUrl = ""
            for (j in 0 until assets.length()) {
                val asset = assets.optJSONObject(j) ?: continue
                val name = asset.optString("name", "")
                val url = asset.optString("browser_download_url", "")
                if (name.endsWith(".apk", ignoreCase = true) && url.isNotEmpty()) {
                    apkUrl = url
                    break
                }
            }
            if (apkUrl.isEmpty()) continue
            val candidate = LatestRelease(version, apkUrl)
            if (best == null || isVersionGreater(candidate.version, best.version)) {
                best = candidate
            }
        }
        return best ?: throw IOException("未找到可用的更新包")
    }

    /** 点分段数字版本比较：a 是否比 b 新 */
    private fun isVersionGreater(a: String, b: String): Boolean {
        fun parts(v: String): List<Int> = v.split('.', '-', '+', ' ')
            .mapNotNull { part -> part.takeWhile { it.isDigit() }.toIntOrNull() }
        val pa = parts(a)
        val pb = parts(b)
        for (i in 0 until maxOf(pa.size, pb.size)) {
            val x = pa.getOrElse(i) { 0 }
            val y = pb.getOrElse(i) { 0 }
            if (x != y) return x > y
        }
        return false
    }

    fun parseUser(json: String, requestedId: Int): UserInfo? {
        val root = JSONObject(json)
        val results = root.optJSONArray("results") ?: return null
        for (i in 0 until results.length()) {
            val item = results.optJSONObject(i) ?: continue
            val id = item.optInt("id", item.optInt("radio_id", requestedId))
            if (id != requestedId) continue
            val callsign = item.optString("callsign", "").trim().uppercase()
            if (callsign.isEmpty()) continue
            val name = item.optString("name", "").trim().ifEmpty {
                listOf(item.optString("fname", ""), item.optString("surname", ""))
                    .map { it.trim() }
                    .filter { it.isNotEmpty() }
                    .joinToString(" ")
            }
            return UserInfo(
                id = id,
                callsign = callsign,
                name = name,
                country = item.optString("country", "").trim(),
                city = item.optString("city", "").trim(),
                state = item.optString("state", "").trim()
            )
        }
        return null
    }
}
