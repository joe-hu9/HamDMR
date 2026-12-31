package com.hamdmr.app.data

import android.content.Context

class SettingsStore(context: Context) {
    private val prefs = context.applicationContext
        .getSharedPreferences("hamdmr_settings", Context.MODE_PRIVATE)

    fun loadSettings(): AppSettings = AppSettings(
        dmrId = prefs.getInt("dmr_id", 0),
        password = prefs.getString("password", "") ?: "",
        masterId = prefs.getInt("master_id", 4602),
        masterCountry = prefs.getString("master_country", "China") ?: "China",
        masterAddress = prefs.getString("master_address", "43.129.83.124") ?: "43.129.83.124",
        masterPort = prefs.getInt("master_port", 54006),
        masterCustom = prefs.getBoolean("master_custom", false),
        masterProtocol = prefs.getString("master_protocol", "ODTP") ?: "ODTP",
        masterCustomPassword = prefs.getString("master_custom_password", "") ?: "",
        masterHomebrewUseOptions = prefs.getBoolean("master_homebrew_use_options", false),
        masterHomebrewOptions = prefs.getString("master_homebrew_options", "") ?: "",
        customMasters = resolveCustomMasters(),
        serverTalkgroups = PersistCodec.decodeServerTalkgroups(
            prefs.getString("server_tg_lists", null)
        ),
        talkgroupId = prefs.getInt("tg_id", 91),
        talkgroupName = prefs.getString("tg_name", "World-wide") ?: "World-wide",
        micGain = prefs.getFloat("mic_gain", 1.0f),
        rxGain = prefs.getFloat("rx_gain", 1.0f),
        autoGain = prefs.getBoolean("auto_gain", false),
        micAutoGain = prefs.getBoolean("mic_auto_gain", false),
        rxAutoGain = prefs.getBoolean("rx_auto_gain", false),
        noiseReduction = prefs.getBoolean("noise_reduction", false),
        autoConnect = prefs.getBoolean("auto_connect", false),
        autoReconnect = prefs.getBoolean("auto_reconnect", false),
        callsign = prefs.getString("callsign", "") ?: "",
        ignoreBatteryOptimization = prefs.getBoolean("ignore_battery_optimization", false),
        keepScreenOn = prefs.getBoolean("keep_screen_on", false),
        callPanelDistance = prefs.getBoolean("call_panel_distance", true),
        callPanelWeather = prefs.getBoolean("call_panel_weather", true),
        callPanelTimer = prefs.getBoolean("call_panel_timer", false),
        callPanelAlias = prefs.getBoolean("call_panel_alias", true),
        panelAlternateSeconds = prefs.getInt("panel_alternate_seconds", 2).coerceIn(1, 10),
        callPanelChineseCity = prefs.getBoolean("call_panel_chinese_city", true),
        callPanelMap = prefs.getBoolean("call_panel_map", true),
        theme = prefs.getString("theme", "DEFAULT") ?: "DEFAULT",
        mapDarkMode = prefs.getBoolean("map_dark_mode", false),
        mapShowBothPositions = prefs.getBoolean("map_show_both_positions", false),
        callPanelFlag = prefs.getBoolean("call_panel_flag", true),
        callsignDisplay = prefs.getBoolean("callsign_display", false),
        recordingEnabled = prefs.getBoolean("recording_enabled", false),
        tailToneEnabled = prefs.getBoolean("tail_tone_enabled", false),
        tailToneType = normalizeTailToneType(prefs.getString("tail_tone_type", "MDC1200")),
        tailToneSeconds = prefs.getInt("tail_tone_seconds", 3).coerceIn(1, 5),
        tailToneVolume = prefs.getInt("tail_tone_volume", 100).coerceIn(50, 200),
        tailToneCustomAudios = decodeTailToneAudios(prefs),
        tailToneCustomPath = prefs.getString("tail_tone_custom_path", "") ?: "",
        autoDownloadData = prefs.getBoolean("auto_download_data", true),
        pttToggle = prefs.getBoolean("ptt_toggle", false),
        hidePttPanel = prefs.getBoolean("hide_ptt_panel", false),
        hardwarePttKeyCode = prefs.getInt("hardware_ptt_key", 0),
        hardwareScanKeyCode = prefs.getInt("hardware_scan_key", 0),
        scanDwellSeconds = prefs.getInt("scan_dwell_seconds", 5).coerceIn(2, 30),
        aprsEnabled = prefs.getBoolean("aprs_enabled", false),
        aprsSource = prefs.getString("aprs_source", "gps") ?: "gps",
        aprsGrid = prefs.getString("aprs_grid", "") ?: "",
        aprsComment = prefs.getString("aprs_comment", "HamDMR APRS") ?: "HamDMR APRS",
        aprsIsHost = prefs.getString("aprs_is_host", "rotate.aprs2.net") ?: "rotate.aprs2.net",
        aprsIsPort = prefs.getInt("aprs_is_port", 14580),
        aprsIsCallsign = prefs.getString("aprs_is_callsign", "") ?: "",
        aprsIsPasscode = prefs.getString("aprs_is_passcode", "") ?: "",
        aprsIsFilter = prefs.getString("aprs_is_filter", "") ?: "",
        aprsIsAutoConnect = prefs.getBoolean("aprs_is_auto_connect", false),
        aprsBeaconAuto = prefs.getBoolean("aprs_beacon_auto", false),
        aprsBeaconInterval = prefs.getInt("aprs_beacon_interval", 10),
        autoUpdate24h = prefs.getBoolean("auto_update_24h", false),
        lastDmrUpdateAt = prefs.getLong("last_dmr_update_at", 0L),
        lastMastersUpdateAt = prefs.getLong("last_masters_update_at", 0L),
        lastTalkgroupsUpdateAt = prefs.getLong("last_talkgroups_update_at", 0L),
        favoriteTalkgroupIds = (prefs.getString("favorite_tg_ids", "") ?: "")
            .split(',')
            .mapNotNull { it.trim().toIntOrNull() }
            .distinct(),
        scanTalkgroupIds = (prefs.getString("scan_tg_ids", "") ?: "")
            .split(',')
            .mapNotNull { it.trim().toIntOrNull() }
            .distinct(),
        logFields = if (prefs.contains("log_fields")) {
            (prefs.getString("log_fields", "") ?: "")
                .split(',')
                .map { it.trim() }
                .filter { it.isNotEmpty() && it != "DIRECTION" }
                .takeIf { it.isNotEmpty() }
                ?: listOf("TIME", "CALLSIGN", "NAME", "DURATION", "TALKGROUP")
        } else {
            listOf("TIME", "CALLSIGN", "NAME", "DURATION", "TALKGROUP")
        },
        customTalkgroups = PersistCodec.decodeTalkgroups(prefs.getString("custom_talkgroups", null))
    )

    /**
     * 尾音类型归一化：旧版本删除过的音效（如 HK_POLICE）回落为默认的公鸡叫声。
     */
    private fun normalizeTailToneType(stored: String?): String = when (stored) {
        "ROOSTER", "COW", "SHEEP", "MDC1200", "CUSTOM" -> stored
        else -> "ROOSTER"
    }

    /** 自定义尾音列表：新键不存在时迁移旧版单个自定义音频（name+path） */
    private fun decodeTailToneAudios(prefs: android.content.SharedPreferences): List<TailToneAudio> {
        val stored = prefs.getString("tail_tone_custom_audios", null)
        if (stored != null) {
            return runCatching {
                val array = org.json.JSONArray(stored)
                (0 until array.length()).mapNotNull { i ->
                    val obj = array.optJSONObject(i) ?: return@mapNotNull null
                    val path = obj.optString("path")
                    if (path.isBlank()) null else TailToneAudio(obj.optString("name"), path)
                }
            }.getOrDefault(emptyList())
        }
        // 旧版迁移：单文件 tail_tone_custom_path + tail_tone_custom_name
        val legacyPath = prefs.getString("tail_tone_custom_path", "") ?: ""
        if (legacyPath.isBlank()) return emptyList()
        val legacyName = prefs.getString("tail_tone_custom_name", "") ?: ""
        return listOf(TailToneAudio(legacyName, legacyPath))
    }

    private fun encodeTailToneAudios(audios: List<TailToneAudio>): String {
        val array = org.json.JSONArray()
        audios.forEach { audio ->
            array.put(org.json.JSONObject().put("name", audio.name).put("path", audio.path))
        }
        return array.toString()
    }

    /**
     * 自定义服务器列表：
     * - 两台内置自定义服务器（860、46020）保证用户可见；列表里已有同名内置条目时
     *   以用户保存的为准（保留密码等修改），只补齐缺失的内置服务器
     * - 用户删除内置服务器后记录到 tombstone，不再自动恢复
     */
    private fun resolveCustomMasters(): List<MasterServer> {
        val stored = PersistCodec.decodeMasters(prefs.getString("custom_masters", null))
        val deleted = prefs.getStringSet("builtin_custom_deleted", emptySet()) ?: emptySet()
        val missing = BuiltinCustomMasters.filter { builtin ->
            builtin.id.toString() !in deleted && stored.none { it.id == builtin.id }
        }
        return stored + missing
    }

    /** 记录用户删除的内置服务器，之后不再自动恢复 */
    fun recordBuiltinDeleted(id: Int) {
        val deleted = (prefs.getStringSet("builtin_custom_deleted", emptySet()) ?: emptySet())
            .toMutableSet()
        deleted.add(id.toString())
        prefs.edit().putStringSet("builtin_custom_deleted", deleted).apply()
    }

    fun saveSettings(settings: AppSettings) {
        prefs.edit()
            .putInt("dmr_id", settings.dmrId)
            .putString("password", settings.password)
            .putInt("master_id", settings.masterId)
            .putString("master_country", settings.masterCountry)
            .putString("master_address", settings.masterAddress)
            .putInt("master_port", settings.masterPort)
            .putBoolean("master_custom", settings.masterCustom)
            .putString("master_protocol", settings.masterProtocol)
            .putString("master_custom_password", settings.masterCustomPassword)
            .putBoolean("master_homebrew_use_options", settings.masterHomebrewUseOptions)
            .putString("master_homebrew_options", settings.masterHomebrewOptions)
            .putString("custom_masters", PersistCodec.encodeMasters(settings.customMasters))
            .putString(
                "server_tg_lists",
                PersistCodec.encodeServerTalkgroups(settings.serverTalkgroups)
            )
            .putInt("tg_id", settings.talkgroupId)
            .putString("tg_name", settings.talkgroupName)
            .putFloat("mic_gain", settings.micGain)
            .putFloat("rx_gain", settings.rxGain)
            .putBoolean("auto_gain", settings.autoGain)
            .putBoolean("mic_auto_gain", settings.micAutoGain)
            .putBoolean("rx_auto_gain", settings.rxAutoGain)
            .putBoolean("noise_reduction", settings.noiseReduction)
            .putBoolean("auto_connect", settings.autoConnect)
            .putBoolean("auto_reconnect", settings.autoReconnect)
            .putString("callsign", settings.callsign)
            .putBoolean("ignore_battery_optimization", settings.ignoreBatteryOptimization)
            .putBoolean("keep_screen_on", settings.keepScreenOn)
            .putBoolean("call_panel_distance", settings.callPanelDistance)
            .putBoolean("call_panel_weather", settings.callPanelWeather)
            .putBoolean("call_panel_timer", settings.callPanelTimer)
            .putBoolean("call_panel_alias", settings.callPanelAlias)
            .putInt("panel_alternate_seconds", settings.panelAlternateSeconds)
            .putBoolean("call_panel_chinese_city", settings.callPanelChineseCity)
            .putBoolean("call_panel_map", settings.callPanelMap)
            .putString("theme", settings.theme)
            .putBoolean("map_dark_mode", settings.mapDarkMode)
            .putBoolean("map_show_both_positions", settings.mapShowBothPositions)
            .putBoolean("call_panel_flag", settings.callPanelFlag)
            .putBoolean("callsign_display", settings.callsignDisplay)
            .putBoolean("recording_enabled", settings.recordingEnabled)
            .putBoolean("tail_tone_enabled", settings.tailToneEnabled)
            .putString("tail_tone_type", settings.tailToneType)
            .putInt("tail_tone_seconds", settings.tailToneSeconds)
            .putInt("tail_tone_volume", settings.tailToneVolume)
            .putString("tail_tone_custom_audios", encodeTailToneAudios(settings.tailToneCustomAudios))
            .putString("tail_tone_custom_path", settings.tailToneCustomPath)
            .putBoolean("auto_download_data", settings.autoDownloadData)
            .putBoolean("ptt_toggle", settings.pttToggle)
            .putBoolean("hide_ptt_panel", settings.hidePttPanel)
            .putInt("hardware_ptt_key", settings.hardwarePttKeyCode)
            .putInt("hardware_scan_key", settings.hardwareScanKeyCode)
            .putInt("scan_dwell_seconds", settings.scanDwellSeconds)
            .putBoolean("aprs_enabled", settings.aprsEnabled)
            .putString("aprs_source", settings.aprsSource)
            .putString("aprs_grid", settings.aprsGrid)
            .putString("aprs_comment", settings.aprsComment)
            .putString("aprs_is_host", settings.aprsIsHost)
            .putInt("aprs_is_port", settings.aprsIsPort)
            .putString("aprs_is_callsign", settings.aprsIsCallsign)
            .putString("aprs_is_passcode", settings.aprsIsPasscode)
            .putString("aprs_is_filter", settings.aprsIsFilter)
            .putBoolean("aprs_is_auto_connect", settings.aprsIsAutoConnect)
            .putBoolean("aprs_beacon_auto", settings.aprsBeaconAuto)
            .putInt("aprs_beacon_interval", settings.aprsBeaconInterval)
            .putBoolean("auto_update_24h", settings.autoUpdate24h)
            .putLong("last_dmr_update_at", settings.lastDmrUpdateAt)
            .putLong("last_masters_update_at", settings.lastMastersUpdateAt)
            .putLong("last_talkgroups_update_at", settings.lastTalkgroupsUpdateAt)
            .putString("favorite_tg_ids", settings.favoriteTalkgroupIds.joinToString(","))
            .putString("scan_tg_ids", settings.scanTalkgroupIds.joinToString(","))
            .putString("log_fields", settings.logFields.joinToString(","))
            .putString("custom_talkgroups", PersistCodec.encodeTalkgroups(settings.customTalkgroups))
            .apply()
    }

    fun loadCallLog(): List<CallLogEntry> = PersistCodec.decodeLog(prefs.getString("call_log", null))

    fun saveCallLog(entries: List<CallLogEntry>) {
        prefs.edit().putString("call_log", PersistCodec.encodeLog(entries)).apply()
    }

    fun loadCallsigns(): Map<Int, String> = PersistCodec.decodeCallsigns(prefs.getString("callsign_cache", null))

    fun saveCallsigns(map: Map<Int, String>) {
        prefs.edit().putString("callsign_cache", PersistCodec.encodeCallsigns(map)).commit()
    }

    fun loadCountries(): Map<Int, String> = PersistCodec.decodeCountries(prefs.getString("country_cache", null))

    fun saveCountries(map: Map<Int, String>) {
        prefs.edit().putString("country_cache", PersistCodec.encodeCountries(map)).commit()
    }

    fun loadNames(): Map<Int, String> = PersistCodec.decodeCountries(prefs.getString("name_cache", null))

    fun saveNames(map: Map<Int, String>) {
        prefs.edit().putString("name_cache", PersistCodec.encodeCountries(map)).commit()
    }

    fun loadMastersCache(): List<MasterServer> = PersistCodec.decodeMasters(prefs.getString("masters_cache", null))

    fun saveMastersCache(list: List<MasterServer>) {
        prefs.edit().putString("masters_cache", PersistCodec.encodeMasters(list)).commit()
    }

    fun loadTalkgroupsCache(): List<Talkgroup> = PersistCodec.decodeTalkgroups(prefs.getString("talkgroups_cache", null))

    fun saveTalkgroupsCache(list: List<Talkgroup>) {
        prefs.edit().putString("talkgroups_cache", PersistCodec.encodeTalkgroups(list)).commit()
    }

    fun loadPlaces(): Map<Int, String> =
        PersistCodec.decodeCountries(prefs.getString("place_cache", null))

    fun savePlaces(map: Map<Int, String>) {
        prefs.edit().putString("place_cache", PersistCodec.encodeCountries(map)).commit()
    }

    fun loadLocations(): Map<Int, GeoLocation> =
        PersistCodec.decodeCountries(prefs.getString("location_cache", null)).mapNotNull { (id, raw) ->
            val parts = raw.split('|')
            if (parts.size < 3) return@mapNotNull null
            val lat = parts[0].toDoubleOrNull() ?: return@mapNotNull null
            val lon = parts[1].toDoubleOrNull() ?: return@mapNotNull null
            when (parts[2]) {
                "gps" -> GeoLocation(id, lat, lon, parts.drop(3).joinToString("|"), fromGps = true)
                "aprs" -> GeoLocation(id, lat, lon, parts.drop(3).joinToString("|"), fromAprs = true)
                "geo" -> GeoLocation(id, lat, lon, parts.drop(3).joinToString("|"))
                else -> GeoLocation(id, lat, lon, parts.drop(2).joinToString("|"))
            }
        }.associateBy { it.dmrId }

    fun saveLocations(map: Map<Int, GeoLocation>) {
        val encoded = map.mapValues { (_, loc) ->
            val source = when {
                loc.fromGps -> "gps"
                loc.fromAprs -> "aprs"
                else -> "geo"
            }
            "${loc.latitude}|${loc.longitude}|$source|${loc.label}"
        }
        prefs.edit().putString("location_cache", PersistCodec.encodeCountries(encoded)).commit()
    }

    fun mapCacheBytes(): Long {
        val main = prefs.getString("location_cache", null)?.toByteArray(Charsets.UTF_8)?.size?.toLong() ?: 0L
        val legacy = prefs.getString("gps_location_cache", null)?.toByteArray(Charsets.UTF_8)?.size?.toLong() ?: 0L
        return main + legacy
    }

    fun loadChineseCities(): Map<Int, String> =
        PersistCodec.decodeCountries(prefs.getString("chinese_city_cache", null))

    fun saveChineseCities(map: Map<Int, String>) {
        prefs.edit().putString("chinese_city_cache", PersistCodec.encodeCountries(map)).commit()
    }

    fun chineseCityCacheBytes(): Long =
        prefs.getString("chinese_city_cache", null)?.toByteArray(Charsets.UTF_8)?.size?.toLong() ?: 0L

    fun callLogCacheBytes(): Long =
        prefs.getString("call_log", null)?.toByteArray(Charsets.UTF_8)?.size?.toLong() ?: 0L

    fun loadDataSize(key: String): Long = prefs.getLong("data_size_$key", 0L)

    fun saveDataSize(key: String, size: Long) {
        prefs.edit().putLong("data_size_$key", size).apply()
    }

    fun isFirstLaunch(): Boolean = !prefs.getBoolean("first_launch_done", false)

    fun markFirstLaunchDone() {
        prefs.edit().putBoolean("first_launch_done", true).apply()
    }

    fun loadGpsLocations(): Map<Int, GeoLocation> =
        PersistCodec.decodeCountries(prefs.getString("gps_location_cache", null)).mapNotNull { (id, raw) ->
            val parts = raw.split('|')
            if (parts.size < 3) return@mapNotNull null
            val lat = parts[0].toDoubleOrNull() ?: return@mapNotNull null
            val lon = parts[1].toDoubleOrNull() ?: return@mapNotNull null
            GeoLocation(id, lat, lon, parts.drop(2).joinToString("|"), fromGps = true)
        }.associateBy { it.dmrId }

    fun clearGpsLocations() {
        prefs.edit().remove("gps_location_cache").commit()
    }
}
