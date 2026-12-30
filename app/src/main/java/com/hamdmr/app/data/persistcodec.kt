package com.hamdmr.app.data

import org.json.JSONArray
import org.json.JSONObject

object PersistCodec {
    fun encodeLog(entries: List<CallLogEntry>): String {
        val array = JSONArray()
        for (entry in entries) {
            val item = JSONObject()
            item.put("id", entry.id)
            item.put("startedAt", entry.startedAt)
            entry.endedAt?.let { item.put("endedAt", it) }
            item.put("dmrId", entry.dmrId)
            item.put("callsign", entry.callsign)
            item.put("name", entry.name)
            item.put("talkerAlias", entry.talkerAlias)
            item.put("talkgroupId", entry.talkgroupId)
            item.put("talkgroupName", entry.talkgroupName)
            item.put("direction", entry.direction.name)
            item.put("country", entry.country)
            array.put(item)
        }
        return array.toString()
    }

    fun decodeLog(text: String?): List<CallLogEntry> {
        if (text.isNullOrBlank()) return emptyList()
        return try {
            val array = JSONArray(text)
            val result = ArrayList<CallLogEntry>(array.length())
            for (i in 0 until array.length()) {
                val item = array.optJSONObject(i) ?: continue
                val direction = runCatching {
                    CallDirection.valueOf(item.optString("direction", "RX"))
                }.getOrDefault(CallDirection.RX)
                result += CallLogEntry(
                    id = item.optString("id", "${item.optLong("startedAt", 0L)}-$i"),
                    startedAt = item.optLong("startedAt", 0L),
                    endedAt = if (item.has("endedAt")) item.optLong("endedAt") else null,
                    dmrId = item.optInt("dmrId", 0),
                    callsign = item.optString("callsign", ""),
                    name = item.optString("name", ""),
                    talkerAlias = item.optString("talkerAlias", ""),
                    talkgroupId = item.optInt("talkgroupId", 0),
                    talkgroupName = item.optString("talkgroupName", ""),
                    direction = direction,
                    country = item.optString("country", "")
                )
            }
            result
        } catch (_: Throwable) {
            emptyList()
        }
    }

    fun encodeMasters(list: List<MasterServer>): String {
        val array = JSONArray()
        for (master in list) {
            array.put(
                JSONObject()
                    .put("id", master.id)
                    .put("country", master.country)
                    .put("address", master.address)
                    .put("port", master.port)
                    .put("protocol", master.protocol)
                    .put("password", master.password)
                    .put("isCustom", master.isCustom)
                    .put("useOptions", master.useOptions)
                    .put("options", master.options)
            )
        }
        return array.toString()
    }

    fun decodeMasters(text: String?): List<MasterServer> = try {
        if (text.isNullOrBlank()) emptyList() else OfficialDataParser.parseMasters(text)
    } catch (_: Throwable) {
        emptyList()
    }

    fun encodeTalkgroups(list: List<Talkgroup>): String {
        val root = JSONObject()
        for (tg in list) root.put(tg.id.toString(), tg.name)
        return root.toString()
    }

    fun decodeTalkgroups(text: String?): List<Talkgroup> = try {
        if (text.isNullOrBlank()) emptyList() else OfficialDataParser.parseTalkgroups(text)
    } catch (_: Throwable) {
        emptyList()
    }

    /** 每台自定义服务器独立的通话组列表：服务器 id → 通话组 JSON */
    fun encodeServerTalkgroups(map: Map<Int, List<Talkgroup>>): String {
        val root = JSONObject()
        for ((id, list) in map) root.put(id.toString(), encodeTalkgroups(list))
        return root.toString()
    }

    fun decodeServerTalkgroups(text: String?): Map<Int, List<Talkgroup>> {
        if (text.isNullOrBlank()) return emptyMap()
        return try {
            val root = JSONObject(text)
            val result = HashMap<Int, List<Talkgroup>>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val id = key.toIntOrNull() ?: continue
                val list = decodeTalkgroups(root.optString(key, ""))
                if (list.isNotEmpty()) result[id] = list
            }
            result
        } catch (_: Throwable) {
            emptyMap()
        }
    }

    fun encodeCallsigns(map: Map<Int, String>): String {
        val root = JSONObject()
        for ((id, call) in map) root.put(id.toString(), call)
        return root.toString()
    }

    fun decodeCallsigns(text: String?): Map<Int, String> {
        if (text.isNullOrBlank()) return emptyMap()
        return try {
            val root = JSONObject(text)
            val result = HashMap<Int, String>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val id = key.toIntOrNull() ?: continue
                val call = root.optString(key, "").trim().uppercase()
                if (call.isNotEmpty()) result[id] = call
            }
            result
        } catch (_: Throwable) {
            emptyMap()
        }
    }

    fun encodeCountries(map: Map<Int, String>): String {
        val root = JSONObject()
        for ((id, country) in map) root.put(id.toString(), country)
        return root.toString()
    }

    fun decodeCountries(text: String?): Map<Int, String> {
        if (text.isNullOrBlank()) return emptyMap()
        return try {
            val root = JSONObject(text)
            val result = HashMap<Int, String>()
            val keys = root.keys()
            while (keys.hasNext()) {
                val key = keys.next()
                val id = key.toIntOrNull() ?: continue
                val country = root.optString(key, "").trim()
                if (country.isNotEmpty()) result[id] = country
            }
            result
        } catch (_: Throwable) {
            emptyMap()
        }
    }
}
