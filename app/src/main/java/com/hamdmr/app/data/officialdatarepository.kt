package com.hamdmr.app.data

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import org.json.JSONObject
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import java.util.Locale

/** 本地中文城市索引，匹配 DMR ID 资料里的城市 / 省份名称。 */
class ChineseCityIndex(json: String) {
    private val cities = HashMap<String, String>()
    private val provinces = HashMap<String, String>()

    init {
        val root = JSONObject(json)
        val provinceItems = root.optJSONArray("provinces")
        if (provinceItems != null) {
            for (i in 0 until provinceItems.length()) {
                val item = provinceItems.optJSONObject(i) ?: continue
                val zh = item.optString("zh").trim()
                if (zh.isEmpty()) continue
                indexKeys(provinces, item.optJSONArray("keys"), zh, zh)
            }
        }
        val cityItems = root.optJSONArray("cities")
        if (cityItems != null) {
            for (i in 0 until cityItems.length()) {
                val item = cityItems.optJSONObject(i) ?: continue
                val zh = item.optString("zh").trim()
                if (zh.isEmpty()) continue
                val region = item.optString("region").trim()
                val label = if (region.isEmpty()) zh else "$zh · $region"
                indexKeys(cities, item.optJSONArray("keys"), zh, label)
            }
        }
    }

    fun resolve(city: String, state: String): String? {
        for (candidate in listOf(city, state)) {
            lookup(cities, candidate)?.let { return it }
        }
        for (candidate in listOf(state, city)) {
            lookup(provinces, candidate)?.let { return it }
        }
        return null
    }

    private fun indexKeys(
        target: MutableMap<String, String>,
        keys: org.json.JSONArray?,
        zh: String,
        label: String
    ) {
        target[normalize(zh)] = label
        if (keys == null) return
        for (i in 0 until keys.length()) {
            val normalized = normalize(keys.optString(i))
            if (normalized.isNotEmpty()) target[normalized] = label
        }
    }

    private fun lookup(target: Map<String, String>, text: String): String? {
        val parts = text.split(',', ';', '/', '，').map { it.trim() }.filter { it.isNotEmpty() }
        for (part in listOf(text.trim()) + parts) {
            val normalized = normalize(part)
            if (normalized.isEmpty()) continue
            val variants = listOf(
                normalized,
                normalized.removeSuffix("city"),
                normalized.removeSuffix("shi"),
                normalized.removeSuffix("市")
            )
            for (variant in variants) target[variant]?.let { return it }
        }
        return null
    }

    private fun normalize(text: String): String =
        text.lowercase(Locale.ROOT).replace(Regex("[^\\p{L}\\p{N}]+"), "")
}

/**
 * Fetches DMR identities, talkgroups and master servers from the official public APIs:
 *  - RadioID: https://www.radioid.net/api/dmr/user/?id=...
 *  - BrandMeister talkgroups: https://api.brandmeister.network/v2/talkgroup
 *  - BrandMeister master servers: https://api.brandmeister.network/v2/master
 */
class OfficialDataRepository {
    companion object {
        const val MASTERS_URL = "https://api.brandmeister.network/v2/master"
        const val TALKGROUPS_URL = "https://api.brandmeister.network/v2/talkgroup"
        private val MASTERS_URLS = listOf(MASTERS_URL, "http://api.brandmeister.network/v2/master")
        private val TALKGROUPS_URLS = listOf(TALKGROUPS_URL, "http://api.brandmeister.network/v2/talkgroup")
        const val USER_LOOKUP_URL = "https://radioid.net/api/dmr/user/?id="
        const val DMR_USERS_URL = "https://database.radioid.net/static/user.csv"
        /** 国服（860 服务器）DMR ID 库备用数据源 */
        const val DMR_USERS_CN_URL = "https://www.radiowo.com/id_library/user.csv"
        /** Gitea 最新版本发布信息（热更新检查，取 releases 中版本最大的） */
        const val RELEASE_API_URL =
            "https://gitea.radiowo.com/api/v1/repos/BH6BGF/HamDMR/releases?limit=10"
        const val PHOTON_URL = "https://photon.komoot.io/api/?limit=5&lang=en&q="
        const val PHOTON_REVERSE_URL = "https://photon.komoot.io/reverse?lang=en&lat=%s&lon=%s"
        const val OPEN_METEO_URL = "https://geocoding-api.open-meteo.com/v1/search?count=5&language=en&format=json&name="
        const val OPEN_METEO_WEATHER_URL =
            "https://api.open-meteo.com/v1/forecast?latitude=%s&longitude=%s" +
                "&current=temperature_2m,weather_code" +
                "&daily=weather_code,temperature_2m_min,temperature_2m_max" +
                "&forecast_days=1&timezone=auto"
        private val SETTLEMENT_TYPES = setOf(
            "city", "town", "village", "municipality", "hamlet", "suburb", "locality"
        )
        private val COUNTRY_FEATURE_CODES = setOf("PCLI", "PCLS", "PCL")
        private val isoByEnglishName: Map<String, String> by lazy {
            val map = HashMap<String, String>()
            for (code in Locale.getISOCountries()) {
                val display = Locale.Builder().setRegion(code).build().getDisplayCountry(Locale.ENGLISH)
                val key = normalizeTextStatic(display)
                if (key.isNotEmpty()) map[key] = code.lowercase(Locale.ROOT)
            }
            map
        }

        private fun normalizeTextStatic(text: String): String =
            text.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9\\u4e00-\\u9fff]+"), " ").trim()
        const val USER_AGENT = "HamDMR/1.0.0 (Android amateur radio client)"
    }

    private val geocodeMutex = Mutex()
    private var lastGeocodeAt = 0L

    private suspend fun <T> withRetry(attempts: Int = 3, block: suspend () -> T): T {
        var lastError: Throwable? = null
        for (attempt in 1..attempts) {
            try {
                return block()
            } catch (t: Throwable) {
                if (t is kotlinx.coroutines.CancellationException) throw t
                lastError = t
                if (attempt < attempts) delay(700L * attempt)
            }
        }
        throw lastError ?: IOException("网络请求失败")
    }

    suspend fun fetchMasters(onProgress: ((Long, Long) -> Unit)? = null): List<MasterServer> = withContext(Dispatchers.IO) {
        val list = OfficialDataParser.parseMasters(withRetry { httpGetAny(MASTERS_URLS, onProgress = onProgress) })
        if (list.isEmpty()) throw IOException("主服务器列表为空")
        list
    }

    suspend fun fetchTalkgroups(onProgress: ((Long, Long) -> Unit)? = null): List<Talkgroup> = withContext(Dispatchers.IO) {
        val list = OfficialDataParser.parseTalkgroups(withRetry { httpGetAny(TALKGROUPS_URLS, onProgress = onProgress) })
        if (list.isEmpty()) throw IOException("通话组列表为空")
        list
    }

    /**
     * 查询 GitHub Releases 最新版本信息（版本号 + APK 下载地址）。
     */
    suspend fun fetchLatestRelease(): LatestRelease = withContext(Dispatchers.IO) {
        withRetry(2) {
            val connection = URL(RELEASE_API_URL).openConnection() as HttpURLConnection
            try {
                connection.requestMethod = "GET"
                connection.connectTimeout = 10_000
                connection.readTimeout = 10_000
                connection.setRequestProperty("Accept", "application/vnd.github+json")
                connection.setRequestProperty("User-Agent", USER_AGENT)
                val code = connection.responseCode
                if (code !in 200..299) throw IOException("GitHub 返回 HTTP $code")
                val body = connection.inputStream.bufferedReader().use { it.readText() }
                OfficialDataParser.parseLatestRelease(body)
            } finally {
                connection.disconnect()
            }
        }
    }

    /**
     * 下载 RadioID 官方 DMR 用户数据库 CSV 到本地文件，返回文件字节数。
     */
    suspend fun downloadDmrUsers(
        target: java.io.File,
        onProgress: ((Long, Long) -> Unit)? = null
    ): Long = withContext(Dispatchers.IO) {
        withRetry { downloadDmrUsersOnce(target, onProgress, DMR_USERS_URL) }
    }

    /**
     * 下载国服（radiowo）DMR ID 库 CSV 到本地文件，返回文件字节数。
     */
    suspend fun downloadDmrUsersCn(
        target: java.io.File,
        onProgress: ((Long, Long) -> Unit)? = null
    ): Long = withContext(Dispatchers.IO) {
        withRetry { downloadDmrUsersOnce(target, onProgress, DMR_USERS_CN_URL) }
    }

    private fun downloadDmrUsersOnce(
        target: java.io.File,
        onProgress: ((Long, Long) -> Unit)?,
        url: String
    ): Long {
        target.parentFile?.mkdirs()
        val temp = java.io.File(target.parentFile, target.name + ".tmp")
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = 15_000
            connection.readTimeout = 30_000
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("Accept", "*/*")
            connection.setRequestProperty("User-Agent", USER_AGENT)
            val code = connection.responseCode
            if (code !in 200..299) throw IOException("服务器返回 HTTP $code")
            val total = contentLengthOf(connection)
            var downloaded = 0L
            var lastNotify = 0L
            connection.inputStream.use { input ->
                temp.outputStream().buffered().use { output ->
                    val buffer = ByteArray(16 * 1024)
                    while (true) {
                        val n = input.read(buffer)
                        if (n < 0) break
                        output.write(buffer, 0, n)
                        downloaded += n
                        if (onProgress != null) {
                            val now = System.currentTimeMillis()
                            if (now - lastNotify >= 100L) {
                                lastNotify = now
                                onProgress(downloaded, if (total > 0) total else downloaded)
                            }
                        }
                    }
                }
            }
            onProgress?.invoke(downloaded, if (total > 0) total else downloaded)
            if (target.exists()) target.delete()
            if (!temp.renameTo(target)) {
                temp.copyTo(target, overwrite = true)
                temp.delete()
            }
            return downloaded
        } catch (t: Throwable) {
            runCatching { temp.delete() }
            throw t
        } finally {
            connection.disconnect()
        }
    }

    /**
     * 从本地 user.csv（RADIO_ID,CALLSIGN,FIRST_NAME,LAST_NAME,CITY,STATE,COUNTRY）读取 DMR ID 信息。
     * user.csv 按 RADIO_ID 升序排列，使用 RandomAccessFile 做二分查找，避免逐行扫描大文件造成延迟。
     */
    fun lookupUserFromLocalCsv(file: java.io.File, dmrId: Int): UserInfo? =
        lookupCsvSorted(file, dmrId, ::buildUserFromFields)

    /**
     * 从本地国服 user_cn.csv（RADIO_ID,CALLSIGN,NAME,CITY,STATE,COUNTRY,REMARKS）读取国服 DMR ID 信息。
     * 文件按 RADIO_ID 升序排列，同样使用二分查找。
     */
    fun lookupUserFromLocalCnCsv(file: java.io.File, dmrId: Int): UserInfo? =
        lookupCsvSorted(file, dmrId, ::buildUserFromCnFields)

    private fun lookupCsvSorted(
        file: java.io.File,
        dmrId: Int,
        build: (Int, List<String>) -> UserInfo
    ): UserInfo? {
        if (dmrId <= 0 || !file.exists() || file.length() == 0L) return null
        return try {
            java.io.RandomAccessFile(file, "r").use { raf ->
                val length = raf.length()
                // 跳过表头，从第一条数据开始二分
                raf.seek(0)
                readLineUtf8(raf) ?: return null
                var low = raf.filePointer
                var high = length
                while (low < high) {
                    val mid = low + (high - low) / 2
                    val start = findLineStart(raf, mid)
                    raf.seek(start)
                    val line = readLineUtf8(raf) ?: break
                    val fields = if (line.isBlank()) emptyList() else splitCsvLine(line)
                    val id = fields.getOrNull(0)?.trim()?.trim('"')?.toIntOrNull()
                    if (id == null) {
                        val next = raf.filePointer
                        if (next <= low) break
                        low = next
                        continue
                    }
                    if (id == dmrId) {
                        return build(dmrId, fields)
                    }
                    if (id < dmrId) {
                        low = raf.filePointer
                    } else {
                        high = start
                    }
                }
                null
            }
        } catch (_: Throwable) {
            null
        }
    }

    private fun buildUserFromFields(dmrId: Int, fields: List<String>): UserInfo {
        val callsign = fields.getOrElse(1) { "" }.trim()
        val firstName = fields.getOrElse(2) { "" }.trim()
        val lastName = fields.getOrElse(3) { "" }.trim()
        val city = fields.getOrElse(4) { "" }.trim()
        val state = fields.getOrElse(5) { "" }.trim()
        val country = fields.getOrElse(6) { "" }.trim()
        val name = listOf(firstName, lastName).filter { it.isNotEmpty() }.joinToString(" ")
            .ifBlank { firstName }
        return UserInfo(
            id = dmrId,
            callsign = callsign,
            name = name,
            country = country,
            city = city,
            state = state
        )
    }

    /** 国服 CSV 列：RADIO_ID,CALLSIGN,NAME,CITY,STATE,COUNTRY,REMARKS */
    private fun buildUserFromCnFields(dmrId: Int, fields: List<String>): UserInfo {
        return UserInfo(
            id = dmrId,
            callsign = fields.getOrElse(1) { "" }.trim(),
            name = fields.getOrElse(2) { "" }.trim(),
            country = fields.getOrElse(5) { "" }.trim(),
            city = fields.getOrElse(3) { "" }.trim(),
            state = fields.getOrElse(4) { "" }.trim()
        )
    }

    private fun findLineStart(raf: java.io.RandomAccessFile, pos: Long): Long {
        var p = pos
        while (p > 0) {
            p--
            raf.seek(p)
            if (raf.read() == '\n'.code) return p + 1
        }
        return 0L
    }

    private fun readLineUtf8(raf: java.io.RandomAccessFile): String? {
        val out = java.io.ByteArrayOutputStream(128)
        var b = raf.read()
        if (b < 0) return null
        while (b >= 0 && b != '\n'.code) {
            if (b != '\r'.code) out.write(b)
            b = raf.read()
        }
        return String(out.toByteArray(), Charsets.UTF_8)
    }

    private fun splitCsvLine(line: String): List<String> {
        val result = ArrayList<String>(8)
        val current = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < line.length && line[i + 1] == '"') {
                        current.append('"')
                        i++
                    } else {
                        inQuotes = false
                    }
                } else {
                    current.append(c)
                }
            } else {
                when (c) {
                    '"' -> inQuotes = true
                    ',' -> {
                        result.add(current.toString())
                        current.setLength(0)
                    }
                    else -> current.append(c)
                }
            }
            i++
        }
        result.add(current.toString())
        return result
    }

    /**
     * @return user info, or null when RadioID has no record for this DMR ID.
     * @throws IOException on network or protocol errors.
     */
    suspend fun lookupUser(
        dmrId: Int,
        connectTimeoutMs: Int = 10_000,
        readTimeoutMs: Int = 15_000,
        onProgress: ((Long, Long) -> Unit)? = null
    ): UserInfo? = withContext(Dispatchers.IO) {
        if (dmrId <= 0) return@withContext null
        val body = httpGet(USER_LOOKUP_URL + dmrId, connectTimeoutMs, readTimeoutMs, onProgress)
        OfficialDataParser.parseUser(body, dmrId)
    }

    private data class GeocodeHit(
        val latitude: Double,
        val longitude: Double,
        val label: String,
        val country: String,
        val countryCode: String,
        val admin: String,
        val name: String,
        val settlement: Boolean,
        val countryLevel: Boolean = false
    )

    /**
     * 使用开源 Open-Meteo 天气接口获取指定坐标的当前天气与当日高低温预报。
     */
    suspend fun fetchWeather(latitude: Double, longitude: Double): WeatherForecast? = withContext(Dispatchers.IO) {
        if (!latitude.isFinite() || !longitude.isFinite()) return@withContext null
        val lat = String.format(Locale.US, "%.4f", latitude)
        val lon = String.format(Locale.US, "%.4f", longitude)
        val url = String.format(Locale.US, OPEN_METEO_WEATHER_URL, lat, lon)
        val body = withRetry(attempts = 2) { httpGet(url, 5_000, 6_000) }
        val root = JSONObject(body)
        val current = root.optJSONObject("current")
        val currentTemp = current?.optDouble("temperature_2m", Double.NaN) ?: Double.NaN
        val currentCode = current?.optInt("weather_code", -1) ?: -1
        val daily = root.optJSONObject("daily")
        val minArr = daily?.optJSONArray("temperature_2m_min")
        val maxArr = daily?.optJSONArray("temperature_2m_max")
        val codeArr = daily?.optJSONArray("weather_code")
        val minTemp = minArr?.optDouble(0, Double.NaN) ?: Double.NaN
        val maxTemp = maxArr?.optDouble(0, Double.NaN) ?: Double.NaN
        val dailyCode = codeArr?.optInt(0, -1) ?: -1
        if (currentTemp.isNaN() && minTemp.isNaN() && maxTemp.isNaN()) return@withContext null
        val code = if (currentCode >= 0) currentCode else dailyCode
        WeatherForecast(
            description = weatherDescription(code),
            temperatureC = (if (currentTemp.isNaN()) (minTemp + maxTemp) / 2.0 else currentTemp).toInt(),
            minC = if (minTemp.isNaN()) null else minTemp.toInt(),
            maxC = if (maxTemp.isNaN()) null else maxTemp.toInt()
        )
    }

    private fun weatherDescription(code: Int): String = when (code) {
        0 -> "晴"
        1 -> "少云"
        2 -> "多云"
        3 -> "阴"
        45, 48 -> "雾"
        51, 53, 55 -> "毛毛雨"
        56, 57 -> "冻毛毛雨"
        61 -> "小雨"
        63 -> "中雨"
        65 -> "大雨"
        66, 67 -> "冻雨"
        71 -> "小雪"
        73 -> "中雪"
        75 -> "大雪"
        77 -> "雪粒"
        80 -> "阵雨"
        81 -> "强阵雨"
        82 -> "暴雨"
        85, 86 -> "阵雪"
        95 -> "雷阵雨"
        96, 99 -> "雷暴冰雹"
        else -> "多云"
    }

    /**
     * Geocode a place name with open-source geocoding services (Photon / Open-Meteo).
     * Results are scored and filtered by the expected country so a same-named place
     * in another country is never returned. Requests are serialized to respect usage policies.
     */
    suspend fun geocode(query: String, expectedCountry: String = ""): GeoLocation? = withContext(Dispatchers.IO) {
        val parts = query.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        if (parts.isEmpty()) return@withContext null
        val expected = expectedCountry.trim()
        val candidates = buildList {
            if (parts.size >= 2) {
                val city = parts.first()
                val country = parts.last()
                if (!city.equals(country, ignoreCase = true)) add("$city, $country")
            }
            add(parts.joinToString(", "))
            if (parts.size >= 2) {
                val city = parts.first()
                val country = parts.last()
                if (!city.equals(country, ignoreCase = true)) add(city)
                if (parts.size >= 3) add("${parts[parts.size - 2]}, $country")
            }
            if (expected.isNotEmpty()) add(expected)
        }.filter { it.isNotBlank() }.distinct().take(4)
        geocodeMutex.withLock {
            val wait = 400L - (System.currentTimeMillis() - lastGeocodeAt)
            if (wait > 0) delay(wait)
            lastGeocodeAt = System.currentTimeMillis()
            // Open-Meteo 优先，响应快；未命中或服务异常时切换到 Photon 兜底
            for (candidate in candidates) {
                val attempt = runCatching { tryOpenMeteo(candidate, parts, expected) }
                if (attempt.isFailure) break
                val meteo = attempt.getOrNull()
                if (meteo != null) return@withLock meteo
            }
            for (candidate in candidates) {
                val attempt = runCatching { tryPhoton(candidate, parts, expected) }
                if (attempt.isFailure) break
                val photon = attempt.getOrNull()
                if (photon != null) return@withLock photon
            }
            null
        }
    }

    /**
     * 反向地理编码：把 GPS 坐标转换为英文城市 / 省份名称，供中文城市索引翻译。
     * 使用 Photon 反向接口，结果中的 city / county / district 依次作为城市候选。
     */
    data class ReversePlace(val city: String, val state: String, val name: String, val country: String)

    suspend fun reverseGeocode(latitude: Double, longitude: Double): ReversePlace? =
        withContext(Dispatchers.IO) {
            if (!latitude.isFinite() || !longitude.isFinite()) return@withContext null
            val lat = String.format(Locale.US, "%.5f", latitude)
            val lon = String.format(Locale.US, "%.5f", longitude)
            val body = withRetry(attempts = 2) {
                httpGet(String.format(Locale.US, PHOTON_REVERSE_URL, lat, lon), 4_000, 5_000)
            }
            val features = JSONObject(body).optJSONArray("features") ?: return@withContext null
            for (i in 0 until features.length()) {
                val props = features.optJSONObject(i)?.optJSONObject("properties") ?: continue
                val city = listOf("city", "county", "district", "locality")
                    .map { props.optString(it, "").trim() }
                    .firstOrNull { it.isNotEmpty() }
                    .orEmpty()
                val state = props.optString("state", "").trim()
                val name = props.optString("name", "").trim()
                if (city.isEmpty() && state.isEmpty()) continue
                return@withContext ReversePlace(
                    city = city.ifEmpty { name },
                    state = state,
                    name = name,
                    country = props.optString("country", "").trim()
                )
            }
            null
        }

    private fun tryPhoton(query: String, parts: List<String>, expectedCountry: String): GeoLocation? {
        val body = httpGet(PHOTON_URL + URLEncoder.encode(query, "UTF-8"), 2_500, 3_000)
        val features = JSONObject(body).optJSONArray("features") ?: return null
        val hits = ArrayList<GeocodeHit>(features.length())
        for (i in 0 until features.length()) {
            val feature = features.optJSONObject(i) ?: continue
            val coords = feature.optJSONObject("geometry")?.optJSONArray("coordinates") ?: continue
            if (coords.length() < 2) continue
            val lon = coords.optDouble(0, Double.NaN)
            val lat = coords.optDouble(1, Double.NaN)
            if (lat.isNaN() || lon.isNaN()) continue
            val props = feature.optJSONObject("properties")
            val name = props?.optString("name", "").orEmpty().trim()
            val state = props?.optString("state", "").orEmpty().trim()
            val country = props?.optString("country", "").orEmpty().trim()
            val countryCode = props?.optString("countrycode", "").orEmpty().trim()
            val osmKey = props?.optString("osm_key", "").orEmpty().trim().lowercase()
            val osmValue = props?.optString("osm_value", "").orEmpty().trim().lowercase()
            val label = listOf(name, state, country).filter { it.isNotEmpty() }.joinToString(", ")
            hits += GeocodeHit(
                latitude = lat,
                longitude = lon,
                label = label,
                country = country,
                countryCode = countryCode,
                admin = state,
                name = name,
                settlement = osmValue in SETTLEMENT_TYPES,
                countryLevel = osmKey == "place" && osmValue == "country"
            )
        }
        return pickBestWithCountryFallback(hits, query, parts, expectedCountry)
    }

    private fun tryOpenMeteo(query: String, parts: List<String>, expectedCountry: String): GeoLocation? {
        val body = httpGet(OPEN_METEO_URL + URLEncoder.encode(query, "UTF-8"), 2_500, 3_000)
        val results = JSONObject(body).optJSONArray("results") ?: return null
        val hits = ArrayList<GeocodeHit>(results.length())
        for (i in 0 until results.length()) {
            val item = results.optJSONObject(i) ?: continue
            val lat = item.optDouble("latitude", Double.NaN)
            val lon = item.optDouble("longitude", Double.NaN)
            if (lat.isNaN() || lon.isNaN()) continue
            val name = item.optString("name", "").trim()
            val admin = item.optString("admin1", "").trim()
            val country = item.optString("country", "").trim()
            val countryCode = item.optString("country_code", "").trim()
            val featureCode = item.optString("feature_code", "").trim()
            val label = listOf(name, admin, country).filter { it.isNotEmpty() }.joinToString(", ")
            hits += GeocodeHit(
                latitude = lat,
                longitude = lon,
                label = label,
                country = country,
                countryCode = countryCode,
                admin = admin,
                name = name,
                settlement = featureCode.startsWith("PPL"),
                countryLevel = featureCode in COUNTRY_FEATURE_CODES
            )
        }
        return pickBestWithCountryFallback(hits, query, parts, expectedCountry)
    }

    private fun pickBestWithCountryFallback(
        hits: List<GeocodeHit>,
        query: String,
        parts: List<String>,
        expectedCountry: String
    ): GeoLocation? {
        val nonCountry = pickBest(hits.filter { !it.countryLevel }, parts, expectedCountry)
        if (nonCountry != null) return nonCountry
        val queryNorm = normalizeText(query)
        val expectedNorm = normalizeText(expectedCountry)
        val isCountryQuery = queryNorm.isNotEmpty() && (
            queryNorm == expectedNorm ||
                (parts.size == 1 && queryNorm == normalizeText(parts[0]))
            )
        return if (isCountryQuery) pickBest(hits, parts, expectedCountry) else null
    }

    private fun pickBest(hits: List<GeocodeHit>, parts: List<String>, expectedCountry: String): GeoLocation? {
        val expectedNorm = normalizeText(expectedCountry)
        val expectedCode = countryCodeOf(expectedCountry)
        val normalizedParts = parts.map { normalizeText(it) }.filter { it.isNotEmpty() }
        var best: GeoLocation? = null
        var bestScore = Int.MIN_VALUE
        for (hit in hits) {
            if (expectedNorm.isNotEmpty() && !countryMatches(expectedNorm, expectedCode, hit)) continue
            var score = if (expectedNorm.isNotEmpty()) 100 else 0
            if (hit.settlement) score += 5
            val admin = normalizeText(hit.admin)
            val name = normalizeText(hit.name)
            for (part in normalizedParts) {
                if (part == expectedNorm) continue
                if (admin.isNotEmpty() && (admin == part || admin.contains(part) || part.contains(admin))) score += 20
                if (name.isNotEmpty() && (name == part || name.contains(part) || part.contains(name))) score += 10
            }
            if (score > bestScore) {
                bestScore = score
                best = GeoLocation(0, hit.latitude, hit.longitude, hit.label.ifBlank { parts.joinToString(", ") })
            }
        }
        return best
    }

    private fun countryMatches(expectedNorm: String, expectedCode: String, hit: GeocodeHit): Boolean {
        val actual = normalizeText(hit.country)
        val code = hit.countryCode.trim().lowercase()
        if (actual.isNotEmpty() && (actual == expectedNorm ||
                containsPhrase(actual, expectedNorm) || containsPhrase(expectedNorm, actual))
        ) {
            return true
        }
        if (code.isNotEmpty()) {
            if (expectedCode.isNotEmpty() && code == expectedCode) return true
            val mappedExpected = countryCodeOf(expectedNorm)
            if (mappedExpected.isNotEmpty() && mappedExpected == code) return true
        }
        return false
    }

    private fun containsPhrase(text: String, phrase: String): Boolean {
        if (phrase.isEmpty()) return false
        if (text == phrase) return true
        val words = text.split(' ')
        val target = phrase.split(' ')
        if (target.size > words.size) return false
        for (i in 0..words.size - target.size) {
            var matched = true
            for (j in target.indices) {
                if (words[i + j] != target[j]) {
                    matched = false
                    break
                }
            }
            if (matched) return true
        }
        return false
    }

    private fun countryCodeOf(name: String): String {
        val normalized = normalizeText(name)
        return when (normalized) {
            "china", "中国", "people s republic of china", "prc" -> "cn"
            "united states", "united states of america", "usa", "us" -> "us"
            "united kingdom", "uk", "great britain" -> "gb"
            "russia", "russian federation" -> "ru"
            "south korea", "korea republic of", "republic of korea" -> "kr"
            "north korea", "korea democratic people s republic of" -> "kp"
            "czech republic", "czechia" -> "cz"
            "taiwan", "台湾" -> "tw"
            "hong kong", "香港" -> "hk"
            "macau", "macao", "澳门" -> "mo"
            "germany", "deutschland" -> "de"
            "japan", "日本" -> "jp"
            "france" -> "fr"
            "netherlands", "the netherlands" -> "nl"
            "vietnam", "viet nam" -> "vn"
            "laos", "lao people s democratic republic" -> "la"
            "iran", "islamic republic of iran" -> "ir"
            "syria", "syrian arab republic" -> "sy"
            "bolivia", "plurinational state of bolivia" -> "bo"
            "venezuela", "bolivarian republic of venezuela" -> "ve"
            "tanzania", "united republic of tanzania" -> "tz"
            "moldova", "republic of moldova" -> "md"
            else -> isoByEnglishName[normalized] ?: ""
        }
    }

    private fun normalizeText(text: String): String =
        text.lowercase(Locale.ROOT).replace(Regex("[^a-z0-9\\u4e00-\\u9fff]+"), " ").trim()

    private fun httpGetAny(
        urls: List<String>,
        connectTimeoutMs: Int = 12_000,
        readTimeoutMs: Int = 20_000,
        onProgress: ((Long, Long) -> Unit)? = null
    ): String {
        var lastError: Exception? = null
        for (url in urls) {
            try {
                return httpGet(url, connectTimeoutMs, readTimeoutMs, onProgress)
            } catch (e: Exception) {
                lastError = e
            }
        }
        throw lastError ?: IOException("网络请求失败")
    }

    /**
     * 读取响应长度。
     * Android 6（API 23）没有 HttpURLConnection.getContentLengthLong()，
     * 直接调用会抛 NoSuchMethodError 导致全部 HTTPS 请求失败，故统一解析响应头。
     */
    private fun contentLengthOf(connection: HttpURLConnection): Long =
        connection.getHeaderField("Content-Length")?.trim()?.toLongOrNull() ?: -1L

    private fun httpGet(
        url: String,
        connectTimeoutMs: Int = 10_000,
        readTimeoutMs: Int = 15_000,
        onProgress: ((Long, Long) -> Unit)? = null
    ): String {
        val connection = URL(url).openConnection() as HttpURLConnection
        try {
            connection.requestMethod = "GET"
            connection.connectTimeout = connectTimeoutMs
            connection.readTimeout = readTimeoutMs
            connection.instanceFollowRedirects = true
            connection.setRequestProperty("Accept", "application/json")
            connection.setRequestProperty("User-Agent", USER_AGENT)
            val code = connection.responseCode
            if (code !in 200..299) {
                throw IOException("服务器返回 HTTP $code")
            }
            val stream = connection.inputStream ?: throw IOException("服务器未返回数据")
            val total = contentLengthOf(connection)
            val out = java.io.ByteArrayOutputStream()
            val buffer = ByteArray(8192)
            var downloaded = 0L
            var lastNotify = 0L
            stream.use { input ->
                while (true) {
                    val n = input.read(buffer)
                    if (n < 0) break
                    out.write(buffer, 0, n)
                    downloaded += n
                    if (onProgress != null) {
                        val now = System.currentTimeMillis()
                        if (now - lastNotify >= 100L) {
                            lastNotify = now
                            onProgress(downloaded, if (total > 0) total else downloaded)
                        }
                    }
                }
            }
            onProgress?.invoke(downloaded, if (total > 0) total else downloaded)
            return out.toString("UTF-8")
        } finally {
            connection.disconnect()
        }
    }
}
