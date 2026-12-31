package com.hamdmr.app.ui

import android.Manifest
import android.annotation.SuppressLint
import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.net.Uri
import android.os.Looper
import android.provider.OpenableColumns
import android.view.KeyEvent
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.hamdmr.app.DmrIdDownloadState
import com.hamdmr.app.DmrIdUpdateService
import com.hamdmr.app.audio.AmbeCodec
import com.hamdmr.app.audio.SignalMeter
import com.hamdmr.app.audio.TailTones
import com.hamdmr.app.audio.VoiceCapture
import com.hamdmr.app.audio.VoicePlayer
import com.hamdmr.app.data.ActiveCall
import com.hamdmr.app.data.AppSettings
import com.hamdmr.app.data.Aprs
import com.hamdmr.app.data.BmRepository
import com.hamdmr.app.data.BmStatus
import com.hamdmr.app.data.BmTalkgroup
import com.hamdmr.app.data.BuiltinCustomMasters
import com.hamdmr.app.data.CallDirection
import com.hamdmr.app.data.CallLogEntry
import com.hamdmr.app.data.ChineseCityIndex
import com.hamdmr.app.data.GeoLocation
import com.hamdmr.app.data.LookupState
import com.hamdmr.app.data.MasterServer
import com.hamdmr.app.data.OfficialDataParser
import com.hamdmr.app.data.OfficialDataRepository
import com.hamdmr.app.data.SettingsStore
import com.hamdmr.app.data.Talkgroup
import com.hamdmr.app.data.UserInfo
import com.hamdmr.app.data.WeatherForecast
import com.hamdmr.app.protocol.AprsIsClient
import com.hamdmr.app.protocol.ConnectionConfig
import com.hamdmr.app.protocol.DmrAmbeFec
import com.hamdmr.app.protocol.DmrClient
import com.hamdmr.app.protocol.HomebrewClient
import com.hamdmr.app.protocol.HomebrewOptions
import com.hamdmr.app.protocol.LinkState
import com.hamdmr.app.protocol.OdtpClient
import com.hamdmr.app.protocol.OdtpListener
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.BufferOverflow
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlin.math.pow
import kotlin.math.roundToInt

private val LOG_FIELD_ORDER = listOf("TIME", "CALLSIGN", "NAME", "ALIAS", "DURATION", "TALKGROUP", "DMR_ID")
private const val MAX_RECONNECT_ATTEMPTS = 3
private const val MAX_CALL_LOG_ENTRIES = 10000
private const val MIN_GAIN = 0.5012f
private const val MAX_GAIN = 1.9953f
private const val AUTO_UPDATE_24H_MS = 24L * 60 * 60 * 1000
private const val AUTO_UPDATE_CHECK_INTERVAL_MS = 30L * 60 * 1000
private const val WEATHER_CACHE_TTL_MS = 10L * 60 * 1000

data class DownloadStatus(
    val active: Boolean = false,
    val downloaded: Long = 0L,
    val total: Long = 0L,
    val lastSize: Long = 0L
)

/** 软件更新检查状态（Gitea Releases，下载完成后自动弹出安装界面） */
data class UpdateStatus(
    val checking: Boolean = false,
    val checked: Boolean = false,
    val latestVersion: String = "",
    val apkUrl: String = "",
    val hasUpdate: Boolean = false,
    val downloading: Boolean = false,
    val downloaded: Long = 0L,
    val total: Long = 0L
)

fun hardwarePttKeyLabel(keyCode: Int): String = when (keyCode) {
    KeyEvent.KEYCODE_VOLUME_UP -> "音量上键"
    KeyEvent.KEYCODE_VOLUME_DOWN -> "音量下键"
    KeyEvent.KEYCODE_HEADSETHOOK -> "耳机按键"
    KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE -> "媒体播放/暂停键"
    KeyEvent.KEYCODE_MEDIA_NEXT -> "媒体下一曲键"
    KeyEvent.KEYCODE_MEDIA_PREVIOUS -> "媒体上一曲键"
    KeyEvent.KEYCODE_CAMERA -> "相机键"
    KeyEvent.KEYCODE_BUTTON_A -> "游戏手柄 A 键"
    KeyEvent.KEYCODE_BUTTON_B -> "游戏手柄 B 键"
    else -> "按键 $keyCode"
}

data class UiState(
    val settings: AppSettings = AppSettings(),
    val linkState: LinkState = LinkState.DISCONNECTED,
    val linkDetail: String = "未连接",
    val activeCall: ActiveCall? = null,
    val callLog: List<CallLogEntry> = emptyList(),
    val masters: List<MasterServer> = emptyList(),
    val talkgroups: List<Talkgroup> = emptyList(),
    val dataRefreshing: Boolean = false,
    val ownCallsign: String = "",
    val ownLookupState: LookupState = LookupState.IDLE,
    val muted: Boolean = false,
    val recording: Boolean = false,
    val mapLocation: GeoLocation? = null,
    val mapLoading: Boolean = false,
    val mapCacheCount: Int = 0,
    val mapCacheBytes: Long = 0L,
    val callLogCacheBytes: Long = 0L,
    val weatherDmrId: Int = 0,
    val callWeather: WeatherForecast? = null,
    val chineseCityDmrId: Int = 0,
    val callChineseCity: String = "",
    val chineseCityCacheCount: Int = 0,
    val chineseCityCacheBytes: Long = 0L,
    val capturingHardwareKey: Boolean = false,
    val capturingScanKey: Boolean = false,
    val settingsOpen: Boolean = false,
    val scanningFavorites: Boolean = false,
    val ownGps: GeoLocation? = null,
    val aprsLastBeacon: String = "",
    val aprsIsState: String = "disconnected",
    val aprsIsDetail: String = "未连接 APRS-IS",
    val callerDetail: UserInfo? = null,
    val callerDetailId: Int = 0,
    val callerDetailLoading: Boolean = false,
    val mastersDownload: DownloadStatus = DownloadStatus(),
    val talkgroupsDownload: DownloadStatus = DownloadStatus(),
    val dmrIdDownload: DownloadStatus = DownloadStatus(),
    val updateStatus: UpdateStatus = UpdateStatus(),
    val bmPanelOpen: Boolean = false,
    val bmCountryOptions: List<Pair<Int, String>> = emptyList(),
    val bmSelectedCountries: Set<Int> = emptySet(),
    val bmTalkgroups: List<Talkgroup> = emptyList(),
    val bmActiveIds: Set<Int> = emptySet(),
    val bmLoading: Boolean = false,
    val bmActiveRich: List<BmTalkgroup> = emptyList(),
    val bmConnStatus: BmStatus = BmStatus()
) {
    val visibleTalkgroups: List<Talkgroup>
        get() = resolveVisibleTalkgroups(settings, talkgroups)
    val customStaticTalkgroupIds: List<Int>
        get() = if (settings.masterCustom) {
            HomebrewOptions.parseTalkgroupList(settings.masterHomebrewOptions)
        } else {
            emptyList()
        }

    /** 当前自定义服务器的独立通话组列表 id（静态组为空时回落到 options 解析，兼容旧数据） */
    val customServerTgIds: List<Int>
        get() = if (settings.masterCustom) {
            settings.serverTalkgroups[settings.masterId]?.map { it.id }
                ?: customStaticTalkgroupIds
        } else {
            emptyList()
        }
    val displayedTalkgroupId: Int
        get() = if (settings.masterCustom) {
            val ids = customServerTgIds
            if (settings.talkgroupId in ids) settings.talkgroupId
            else ids.firstOrNull() ?: settings.talkgroupId
        } else {
            settings.talkgroupId
        }
    val displayedTalkgroupName: String
        get() = if (settings.masterCustom) {
            if (settings.talkgroupId in customServerTgIds) settings.talkgroupName
            .ifBlank { "通话组" } else "通话组"
        } else settings.talkgroupName
}

internal fun resolveVisibleTalkgroups(settings: AppSettings, all: List<Talkgroup>): List<Talkgroup> {
    if (settings.masterCustom) {
        // 自定义服务器：通话组列表 = 该服务器独立的通话组列表（静态组写入），
        // 不与官方通话组列表混用；无独立列表时回落到 options 静态组（兼容旧数据）
        return settings.serverTalkgroups[settings.masterId]
            ?: HomebrewOptions.parseTalkgroupList(settings.masterHomebrewOptions)
                .map { Talkgroup(it, "TG $it") }
    }
    return all
}

class HamDmrViewModel(application: Application) : AndroidViewModel(application), OdtpListener {
    private val store = SettingsStore(application)
    private val repository = OfficialDataRepository()
    /** 热更新下载专用独立作用域，不随 Activity/ViewModel 销毁取消 */
    private val updateScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private fun localDmrUsersFile() = java.io.File(getApplication<Application>().filesDir, "user.csv")
    private fun localDmrUsersCnFile() = java.io.File(getApplication<Application>().filesDir, "user_cn.csv")

    private suspend fun lookupUserPreferLocal(
        dmrId: Int,
        connectTimeoutMs: Int = 10_000,
        readTimeoutMs: Int = 15_000
    ): UserInfo? {
        // 国服 ID（860 服务器）不在 RadioID 国际库中，接入 radiowo 国服库；
        // 使用自定义服务器时优先查国服库，否则优先查国际库
        val preferCn = _ui.value.settings.isCustomHomebrew
        val localPair = withContext(Dispatchers.IO) {
            val cn = runCatching { repository.lookupUserFromLocalCnCsv(localDmrUsersCnFile(), dmrId) }.getOrNull()
            val intl = runCatching { repository.lookupUserFromLocalCsv(localDmrUsersFile(), dmrId) }.getOrNull()
            if (preferCn) cn to intl else intl to cn
        }
        val primary = localPair.first?.takeIf { it.callsign.isNotBlank() }
        val secondary = localPair.second?.takeIf { it.callsign.isNotBlank() }
        val hit = primary ?: secondary
        if (hit != null) return hit
        val online = repository.lookupUser(dmrId, connectTimeoutMs, readTimeoutMs)
        return online ?: localPair.first ?: localPair.second
    }
    private val player = VoicePlayer()
    private val callRecorder by lazy { com.hamdmr.app.audio.CallRecorder(getApplication()) }
    private val odtpClient = OdtpClient(viewModelScope, this, "HamDMR/${com.hamdmr.app.BuildConfig.VERSION_NAME}")
    private val homebrewClient = HomebrewClient(viewModelScope, this)
    private val client: DmrClient
        get() = if (_ui.value.settings.isCustomHomebrew) homebrewClient else odtpClient

    private val _ui = MutableStateFlow(UiState())
    val ui: StateFlow<UiState> = _ui.asStateFlow()

    private val _events = MutableSharedFlow<String>(
        extraBufferCapacity = 16,
        onBufferOverflow = BufferOverflow.DROP_OLDEST
    )
    val events: SharedFlow<String> = _events.asSharedFlow()

    private val callsigns = ConcurrentHashMap<Int, String>()
    private val bmCallsigns = ConcurrentHashMap<Int, String>()
    private val countries = ConcurrentHashMap<Int, String>()
    private val names = ConcurrentHashMap<Int, String>()
    private val places = ConcurrentHashMap<Int, String>()
    private val locations = ConcurrentHashMap<Int, GeoLocation>()
    private val aprsPositions = ConcurrentHashMap<String, GeoLocation>()
    private val talkerAliases = ConcurrentHashMap<Int, String>()
    private var gpsLocation: GeoLocation? = null
    private val resolvingIds = ConcurrentHashMap.newKeySet<Int>()
    private val callsignLock = Any()
    private val callLock = Any()
    private val logLock = Any()

    private var activeLogId: String? = null
    private var capture: VoiceCapture? = null
    private var txPackets = 0
    private var txFinalizing = false
    @Volatile private var txGpsLatitude: Double = 0.0
    @Volatile private var txGpsLongitude: Double = 0.0
    @Volatile private var txGpsValid: Boolean = false
    private var txGpsBlockCounter: Int = 0
    private var txGpsInitialSends: Int = 0
    private var txTimeoutJob: Job? = null
    private var tailToneJob: Job? = null
    private var rxWatchdogJob: Job? = null
    private var ownLookupJob: Job? = null
    private var mapJob: Job? = null
    private var mapTargetId = 0
    private var weatherJob: Job? = null
    private var weatherKey: String? = null
    private val weatherCache = ConcurrentHashMap<String, Pair<Long, WeatherForecast>>()
    private val chineseCities = ConcurrentHashMap<Int, String>()
    private val chineseCityMisses = ConcurrentHashMap.newKeySet<Int>()
    private var chineseCityJob: Job? = null
    private var chineseCityTargetId = 0
    /** 本次通联中已按对方 GPS 定位解析出的中文城市键值（dmrId:lat,lon），非空时优先于 DMR ID 城市 */
    private var chineseCityGpsKey = ""
    private var chineseCityGpsJob: Job? = null
    private val chineseCityIndex by lazy {
        val json = getApplication<Application>().assets.open("geo_zh.json").bufferedReader().use { it.readText() }
        ChineseCityIndex(json)
    }
    private var lastRxSourceId = 0
    private var agcGain = 1f
    private var txAgcGain = 1f
    private var hardwarePttDown = false
    private var manualDisconnect = false
    private var reconnectJob: Job? = null
    private var reconnectAttempts = 0
    /** 自定义服务器连接成功后需同步到 HTTP 接口的实际通话组 */
    private var pendingServerTgSyncId: Int? = null
    private var serverTgSyncJob: Job? = null
    private var lastRxActivityMs = 0L
    private var scanJob: Job? = null
    private var hardwareScanDown = false
    private var ownGpsJob: Job? = null
    private var aprsAutoJob: Job? = null
    private var handledDmrFinishAt = DmrIdDownloadState.status.value.finishedAt

    /** APRS-IS 未连接时暂存的待发信标，连接成功后自动补发 */
    @Volatile
    private var pendingAprsBeacon: String? = null

    /** 延迟绑定发送函数，避免初始化表达式自引用 */
    @Volatile
    private var aprsSend: ((String) -> Boolean)? = null

    private val aprsIsClient = AprsIsClient(viewModelScope, object : AprsIsClient.Listener {
        override fun onStateChanged(state: String, detail: String) {
            _ui.update { it.copy(aprsIsState = state, aprsIsDetail = detail) }
            if (state == "connected") {
                // 连接成功后补发暂存的信标（例如 PTT 发射时 APRS-IS 正在重连）
                val pending = pendingAprsBeacon
                if (pending != null) {
                    pendingAprsBeacon = null
                    aprsSend?.invoke(pending)
                    _ui.update { it.copy(aprsLastBeacon = pending) }
                }
            } else if (state == "error") {
                // 认证失败等不可恢复错误：清除暂存
                pendingAprsBeacon = null
            }
        }

        override fun onAprsPosition(callsign: String, latitude: Double, longitude: Double, comment: String) {
            handleAprsPosition(callsign, latitude, longitude)
        }
    })

    init {
        aprsSend = { line -> aprsIsClient.sendLine(line) }
        val settings = store.loadSettings()
        callsigns.putAll(store.loadCallsigns())
        countries.putAll(store.loadCountries())
        names.putAll(store.loadNames())
        places.putAll(store.loadPlaces())
        locations.putAll(store.loadLocations())
        chineseCities.putAll(store.loadChineseCities())
        // 旧版 GPS 缓存合并到统一地图缓存，复用同一份缓存文件
        val legacyGps = store.loadGpsLocations()
        if (legacyGps.isNotEmpty()) {
            for ((id, loc) in legacyGps) {
                locations[id] = loc.copy(dmrId = id, fromGps = true, fromAprs = false)
            }
            store.saveLocations(HashMap(locations))
            store.clearGpsLocations()
        }
        gpsLocation = locations[settings.dmrId]?.takeIf { it.fromGps }
        val cachedOwn = callsigns[settings.dmrId]
        val manualOwn = settings.callsign.trim()
        val loadedLog = store.loadCallLog().sortedByDescending { it.startedAt }
        // 上次进程被终止时遗留的未结束记录没有结束时间，加载时统一闭合，避免时长一直计时
        val cleanedLog = loadedLog.map { entry ->
            if (entry.endedAt == null) entry.copy(endedAt = entry.startedAt) else entry
        }
        if (cleanedLog != loadedLog) store.saveCallLog(cleanedLog)
        _ui.value = UiState(
            settings = settings,
            callLog = cleanedLog,
            masters = store.loadMastersCache(),
            talkgroups = mergeTalkgroups(store.loadTalkgroupsCache(), settings.customTalkgroups),
            ownCallsign = manualOwn.ifBlank { cachedOwn ?: "" },
            ownLookupState = if (manualOwn.isNotBlank() || cachedOwn != null) LookupState.FOUND else LookupState.IDLE,
            mastersDownload = DownloadStatus(lastSize = store.loadDataSize("masters")),
            talkgroupsDownload = DownloadStatus(lastSize = store.loadDataSize("talkgroups")),
            dmrIdDownload = DownloadStatus(lastSize = store.loadDataSize("dmr_id")),
            mapCacheCount = locations.size,
            mapCacheBytes = store.mapCacheBytes(),
            chineseCityCacheCount = chineseCities.size,
            chineseCityCacheBytes = store.chineseCityCacheBytes(),
            callLogCacheBytes = store.callLogCacheBytes()
        )
        viewModelScope.launch {
            ensureBootstrapData()
            if (store.isFirstLaunch() ||
                (settings.lastMastersUpdateAt == 0L && settings.lastTalkgroupsUpdateAt == 0L)
            ) {
                // 第一次安装配置时仅下载主服务器和通话组数据并保存到本地，不自动下载 DMR ID
                updateMastersNow()
                updateTalkgroupsNow()
                store.markFirstLaunchDone()
            }
            if (settings.dmrId > 0 && _ui.value.ownCallsign.isBlank()) {
                // 本机呼号缓存缺失时自动从本地数据/官网补全，保证左上角呼号显示
                lookupDmrId(settings.dmrId, announce = false)
            }
            if (settings.autoConnect && settings.isConfigured) {
                connect()
            }
            if (settings.aprsIsAutoConnect && settings.aprsIsCallsign.isNotBlank()) {
                connectAprsIs(silent = true)
            }
            restartAprsAutoBeacon()
        }
        viewModelScope.launch {
            // 开启 24 小时自动更新时，定时检查服务器、通话组、本机 DMR ID 是否超过 24 小时
            while (isActive) {
                runCatching { autoUpdate24hIfDue() }
                delay(AUTO_UPDATE_CHECK_INTERVAL_MS)
            }
        }
        viewModelScope.launch {
            DmrIdDownloadState.status.collect { status ->
                _ui.update { state ->
                    val updatedSettings = if (status.finishedAt > 0L && status.succeeded) {
                        state.settings.copy(lastDmrUpdateAt = status.finishedAt)
                    } else {
                        state.settings
                    }
                    val lastSize = if (status.lastSize > 0L) {
                        status.lastSize
                    } else {
                        state.dmrIdDownload.lastSize
                    }
                    state.copy(
                        settings = updatedSettings,
                        dmrIdDownload = DownloadStatus(
                            active = status.active,
                            downloaded = status.downloaded,
                            total = status.total,
                            lastSize = lastSize
                        )
                    )
                }
                if (status.finishedAt > 0L && status.finishedAt != handledDmrFinishAt) {
                    handledDmrFinishAt = status.finishedAt
                    if (status.succeeded) {
                        // 新的 user.csv 已保存，重新读取本机 DMR ID 对应的呼号并刷新界面
                        refreshOwnCallsignFromLocalData()
                        emit("DMR 用户数据已保存到本地")
                    } else {
                        emit("更新 DMR 数据失败：${status.error.ifBlank { "请检查网络" }}")
                    }
                }
            }
        }
        // 启动后延迟静默检查一次软件更新，失败不打扰用户
        viewModelScope.launch {
            delay(8_000)
            checkForUpdate(manual = false)
        }
    }

    private suspend fun autoUpdate24hIfDue() {
        val settings = _ui.value.settings
        if (!settings.autoUpdate24h) return
        val now = System.currentTimeMillis()
        if (now - settings.lastMastersUpdateAt >= AUTO_UPDATE_24H_MS) {
            updateMastersNow()
        }
        if (now - settings.lastTalkgroupsUpdateAt >= AUTO_UPDATE_24H_MS) {
            updateTalkgroupsNow()
        }
        if (settings.dmrId > 0 && now - settings.lastDmrUpdateAt >= AUTO_UPDATE_24H_MS) {
            updateDmrIdNow()
        }
    }

    fun setAutoUpdate24h(enabled: Boolean) {
        val updated = _ui.value.settings.copy(autoUpdate24h = enabled)
        store.saveSettings(updated)
        _ui.update { it.copy(settings = updated) }
        emit(if (enabled) "已开启：每 24 小时自动更新服务器、通话组和 DMR ID" else "已关闭 24 小时自动更新")
    }

    fun updateMastersNow() {
        if (_ui.value.mastersDownload.active) return
        _ui.update {
            it.copy(mastersDownload = it.mastersDownload.copy(active = true, downloaded = 0, total = 0))
        }
        viewModelScope.launch {
            var lastDownloaded = 0L
            val result = runCatching {
                repository.fetchMasters { downloaded, total ->
                    lastDownloaded = downloaded
                    _ui.update { state ->
                        state.copy(mastersDownload = state.mastersDownload.copy(downloaded = downloaded, total = total))
                    }
                }
            }
            result.onSuccess { fresh ->
                val now = System.currentTimeMillis()
                _ui.update { state ->
                    val updatedSettings = state.settings.copy(lastMastersUpdateAt = now)
                    state.copy(
                        masters = fresh,
                        settings = updatedSettings,
                        mastersDownload = DownloadStatus(lastSize = lastDownloaded)
                    )
                }
                store.saveSettings(_ui.value.settings)
                store.saveMastersCache(fresh)
                store.saveDataSize("masters", lastDownloaded)
                reconcileSelections(_ui.value.masters, _ui.value.talkgroups)
                emit("主服务器已更新：${fresh.size} 台")
            }.onFailure {
                _ui.update { state ->
                    state.copy(mastersDownload = state.mastersDownload.copy(active = false))
                }
                emit("更新主服务器失败：${it.message ?: "请检查网络"}")
            }
        }
    }

    fun updateTalkgroupsNow() {
        if (_ui.value.talkgroupsDownload.active) return
        _ui.update {
            it.copy(talkgroupsDownload = it.talkgroupsDownload.copy(active = true, downloaded = 0, total = 0))
        }
        viewModelScope.launch {
            var lastDownloaded = 0L
            val result = runCatching {
                repository.fetchTalkgroups { downloaded, total ->
                    lastDownloaded = downloaded
                    _ui.update { state ->
                        state.copy(talkgroupsDownload = state.talkgroupsDownload.copy(downloaded = downloaded, total = total))
                    }
                }
            }
            result.onSuccess { fresh ->
                val now = System.currentTimeMillis()
                _ui.update { state ->
                    val updatedSettings = state.settings.copy(lastTalkgroupsUpdateAt = now)
                    state.copy(
                        talkgroups = mergeTalkgroups(fresh, state.settings.customTalkgroups),
                        settings = updatedSettings,
                        talkgroupsDownload = DownloadStatus(lastSize = lastDownloaded)
                    )
                }
                store.saveSettings(_ui.value.settings)
                store.saveTalkgroupsCache(fresh)
                store.saveDataSize("talkgroups", lastDownloaded)
                reconcileSelections(_ui.value.masters, _ui.value.talkgroups)
                emit("通话组已更新：${fresh.size} 个")
            }.onFailure {
                _ui.update { state ->
                    state.copy(talkgroupsDownload = state.talkgroupsDownload.copy(active = false))
                }
                emit("更新通话组失败：${it.message ?: "请检查网络"}")
            }
        }
    }

    fun updateDmrIdNow() {
        if (_ui.value.dmrIdDownload.active || DmrIdDownloadState.status.value.active) return
        _ui.update {
            it.copy(dmrIdDownload = it.dmrIdDownload.copy(active = true, downloaded = 0, total = 0))
        }
        runCatching {
            DmrIdUpdateService.start(getApplication<Application>())
        }.onFailure {
            _ui.update { state ->
                state.copy(dmrIdDownload = state.dmrIdDownload.copy(active = false))
            }
            emit("无法启动后台更新，请重试")
        }
    }

    // ---- 软件更新（GitHub Releases，仅检查与下载 APK，不自动安装）----

    fun checkForUpdate(manual: Boolean) {
        if (_ui.value.updateStatus.checking) return
        _ui.update { it.copy(updateStatus = it.updateStatus.copy(checking = true)) }
        viewModelScope.launch {
            val result = runCatching { repository.fetchLatestRelease() }
            result.onSuccess { latest ->
                val hasUpdate = isNewerVersion(com.hamdmr.app.BuildConfig.VERSION_NAME, latest.version)
                _ui.update {
                    it.copy(
                        updateStatus = UpdateStatus(
                            checking = false,
                            checked = true,
                            latestVersion = latest.version,
                            apkUrl = latest.apkUrl,
                            hasUpdate = hasUpdate
                        )
                    )
                }
                when {
                    manual && hasUpdate -> emit("发现新版本 v${latest.version}，可在下方下载")
                    manual -> emit("当前已是最新版本 v${com.hamdmr.app.BuildConfig.VERSION_NAME}")
                    hasUpdate -> emit("发现新版本 v${latest.version}，可在 设置-关于 中下载")
                }
            }.onFailure {
                _ui.update { state ->
                    state.copy(updateStatus = state.updateStatus.copy(checking = false))
                }
                if (manual) emit("检查更新失败：${it.message ?: "请检查网络"}")
            }
        }
    }

    /** 待授权返回后继续安装的 APK 文件（Android 8+ 未授权时暂存） */
    private var pendingInstallApk: java.io.File? = null

    /** 下载新版 APK 到应用内部目录，完成后自动弹出系统安装界面 */
    fun downloadUpdateApk() {
        val status = _ui.value.updateStatus
        if (!status.hasUpdate || status.apkUrl.isBlank()) return
        if (status.downloading) return
        _ui.update {
            it.copy(updateStatus = it.updateStatus.copy(downloading = true, downloaded = 0, total = 0))
        }
        val app = getApplication<Application>()
        updateScope.launch {
            val result = runCatching {
                val updateDir = java.io.File(app.filesDir, "update").apply { mkdirs() }
                val file = java.io.File(updateDir, "HamDMR-v${status.latestVersion}.apk")
                val connection = java.net.URL(status.apkUrl).openConnection() as java.net.HttpURLConnection
                try {
                    connection.requestMethod = "GET"
                    connection.connectTimeout = 15_000
                    connection.readTimeout = 30_000
                    connection.instanceFollowRedirects = true
                    connection.setRequestProperty("User-Agent", "HamDMR")
                    val code = connection.responseCode
                    if (code !in 200..299) throw java.io.IOException("服务器返回 HTTP $code")
                    val total = connection.contentLengthLong.takeIf { it > 0 } ?: -1L
                    var downloaded = 0L
                    var lastNotify = 0L
                    connection.inputStream.use { input ->
                        file.outputStream().buffered().use { output ->
                            val buffer = ByteArray(16 * 1024)
                            while (true) {
                                val n = input.read(buffer)
                                if (n < 0) break
                                output.write(buffer, 0, n)
                                downloaded += n
                                val now = System.currentTimeMillis()
                                if (now - lastNotify >= 200L) {
                                    lastNotify = now
                                    _ui.update { s ->
                                        s.copy(
                                            updateStatus = s.updateStatus.copy(
                                                downloaded = downloaded,
                                                total = if (total > 0) total else downloaded
                                            )
                                        )
                                    }
                                }
                            }
                        }
                    }
                    if (file.length() == 0L) throw java.io.IOException("下载内容为空")
                    file
                } finally {
                    connection.disconnect()
                }
            }
            _ui.update { s ->
                if (result.isSuccess) {
                    s.copy(updateStatus = s.updateStatus.copy(downloading = false, downloaded = 1, total = 1))
                } else {
                    s.copy(updateStatus = s.updateStatus.copy(downloading = false))
                }
            }
            result.onSuccess { file ->
                emit("下载完成，正在打开安装程序")
                installApk(file)
            }.onFailure {
                emit("下载失败：${it.message ?: "请检查网络"}")
            }
        }
    }

    private fun installApk(file: java.io.File) {
        val app = getApplication<Application>()
        runCatching {
            // Android 8+ 需要“安装未知应用”授权；未授权时跳转系统设置页，返回后自动继续安装
            if (android.os.Build.VERSION.SDK_INT >= 26 &&
                !app.packageManager.canRequestPackageInstalls()
            ) {
                pendingInstallApk = file
                val intent = Intent(android.provider.Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES)
                    .setData(android.net.Uri.parse("package:${app.packageName}"))
                    .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                app.startActivity(intent)
                emit("请在系统设置中允许本应用安装软件，返回后自动开始安装")
                return
            }
            launchInstaller(file)
        }.onFailure {
            emit("无法打开安装程序：${it.message ?: "未知错误"}")
        }
    }

    /** 授权返回后自动继续安装（由界面 ON_RESUME 调用） */
    fun tryResumePendingInstall() {
        val file = pendingInstallApk ?: return
        if (android.os.Build.VERSION.SDK_INT >= 26 &&
            !getApplication<Application>().packageManager.canRequestPackageInstalls()
        ) return
        pendingInstallApk = null
        launchInstaller(file)
    }

    private fun launchInstaller(file: java.io.File) {
        val app = getApplication<Application>()
        val uri = FileProvider.getUriForFile(app, "${app.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_VIEW).apply {
            setDataAndType(uri, "application/vnd.android.package-archive")
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        app.startActivity(intent)
    }

    /** 点分段数字版本比较：latest 是否比 current 新（如 1.2.17 > 1.2.16） */
    private fun isNewerVersion(current: String, latest: String): Boolean {
        fun parts(v: String): List<Int> = v.trim()
            .split('.', '-', '+', ' ')
            .mapNotNull { part -> part.takeWhile { it.isDigit() }.toIntOrNull() }
        val a = parts(current)
        val b = parts(latest)
        for (i in 0 until maxOf(a.size, b.size)) {
            val x = a.getOrElse(i) { 0 }
            val y = b.getOrElse(i) { 0 }
            if (x != y) return y > x
        }
        return false
    }

    fun setAutoConnect(enabled: Boolean) {
        val updated = _ui.value.settings.copy(autoConnect = enabled)
        store.saveSettings(updated)
        _ui.update { it.copy(settings = updated) }
        emit(if (enabled) "已开启：进入软件自动连接上次的服务器和通话组" else "已关闭自动连接")
    }

    fun setAutoReconnect(enabled: Boolean) {
        val updated = _ui.value.settings.copy(autoReconnect = enabled)
        store.saveSettings(updated)
        _ui.update { it.copy(settings = updated) }
        reconnectAttempts = 0
        if (!enabled) reconnectJob?.cancel()
        emit(
            if (enabled) "已开启：断开连接时自动重连（最多 $MAX_RECONNECT_ATTEMPTS 次）"
            else "已关闭断开连接时自动重连"
        )
    }

    fun setIgnoreBatteryOptimization(enabled: Boolean) {
        val updated = _ui.value.settings.copy(ignoreBatteryOptimization = enabled)
        store.saveSettings(updated)
        _ui.update { it.copy(settings = updated) }
        emit(if (enabled) "已开启忽略电池优化" else "已关闭忽略电池优化")
    }

    fun setKeepScreenOn(enabled: Boolean) {
        val updated = _ui.value.settings.copy(keepScreenOn = enabled)
        store.saveSettings(updated)
        _ui.update { it.copy(settings = updated) }
        emit(if (enabled) "已开启屏幕常亮" else "已关闭屏幕常亮")
    }

    fun setCallPanelDistance(enabled: Boolean) = updateCallPanelSettings {
        it.copy(callPanelDistance = enabled)
    }

    fun setCallPanelWeather(enabled: Boolean) = updateCallPanelSettings {
        it.copy(callPanelWeather = enabled)
    }

    fun setCallPanelTimer(enabled: Boolean) = updateCallPanelSettings {
        it.copy(callPanelTimer = enabled)
    }

    fun setCallPanelAlias(enabled: Boolean) = updateCallPanelSettings {
        it.copy(callPanelAlias = enabled)
    }

    fun setCallPanelChineseCity(enabled: Boolean) {
        updateCallPanelSettings { it.copy(callPanelChineseCity = enabled) }
        if (enabled) {
            _ui.value.activeCall?.dmrId?.let { requestChineseCity(it) }
        } else {
            chineseCityJob?.cancel()
            _ui.update { it.copy(callChineseCity = "") }
        }
    }

    fun setCallPanelMap(enabled: Boolean) = updateCallPanelSettings {
        it.copy(callPanelMap = enabled)
    }

    fun setMapShowBothPositions(enabled: Boolean) = updateCallPanelSettings {
        it.copy(mapShowBothPositions = enabled)
    }

    /** 应用主题：DEFAULT / WARM_WHITE / NEW_YEAR_2027 */
    fun setTheme(theme: String) = updateCallPanelSettings {
        it.copy(theme = theme)
    }

    /** 地图暗色模式 */
    fun setMapDarkMode(enabled: Boolean) = updateCallPanelSettings {
        it.copy(mapDarkMode = enabled)
    }

    /** 左上角标题显示本机呼号（关闭时显示 HamDMR） */
    fun setCallsignDisplay(enabled: Boolean) = updateCallPanelSettings {
        it.copy(callsignDisplay = enabled)
    }

    fun setCallPanelFlag(enabled: Boolean) = updateCallPanelSettings {
        it.copy(callPanelFlag = enabled)
    }

    fun setRecordingEnabled(enabled: Boolean) {
        if (!enabled) stopRecording()
        val updated = _ui.value.settings.copy(recordingEnabled = enabled)
        store.saveSettings(updated)
        _ui.update { it.copy(settings = updated) }
    }

    /** 开始录音（需已在设置中打开录音开关并授予麦克风权限） */
    fun startRecording() {
        if (_ui.value.recording) return
        if (!_ui.value.settings.recordingEnabled) {
            notifyUser("请先在 设置-音频 中打开录音开关")
            return
        }
        viewModelScope.launch {
            val ok = withContext(Dispatchers.IO) { callRecorder.start() }
            if (ok) {
                _ui.update { it.copy(recording = true) }
                notifyUser("开始录音，保存到 Download/record")
            } else {
                notifyUser("录音启动失败")
            }
        }
    }

    fun stopRecording() {
        if (!_ui.value.recording) return
        callRecorder.stop()
        _ui.update { it.copy(recording = false) }
        notifyUser("录音已保存到 Download/record")
    }

    /** 删除 Download/record 下的全部录音 */
    fun clearRecordings() {
        viewModelScope.launch {
            val n = withContext(Dispatchers.IO) {
                com.hamdmr.app.audio.RecordingStore.deleteAll(getApplication())
            }
            notifyUser("已删除 $n 个录音")
        }
    }

    fun setPanelAlternateSeconds(seconds: Int) = updateCallPanelSettings {
        it.copy(panelAlternateSeconds = seconds.coerceIn(1, 10))
    }

    private fun updateCallPanelSettings(transform: (AppSettings) -> AppSettings) {
        val updated = transform(_ui.value.settings)
        store.saveSettings(updated)
        _ui.update { it.copy(settings = updated) }
    }

    fun setAutoDownloadData(enabled: Boolean) {
        val updated = _ui.value.settings.copy(autoDownloadData = enabled)
        store.saveSettings(updated)
        _ui.update { it.copy(settings = updated) }
        emit(if (enabled) "已切换为自动下载官方数据" else "已切换为手动下载官方数据")
    }

    fun setPttToggleMode(toggle: Boolean) {
        val updated = _ui.value.settings.copy(pttToggle = toggle)
        store.saveSettings(updated)
        _ui.update { it.copy(settings = updated) }
        emit(if (toggle) "PTT 已切换为点按发射" else "PTT 已切换为长按发射")
    }

    fun setHidePttPanel(hidden: Boolean) {
        val updated = _ui.value.settings.copy(hidePttPanel = hidden)
        store.saveSettings(updated)
        _ui.update { it.copy(settings = updated) }
        emit(if (hidden) "已隐藏 PTT 面板" else "已显示 PTT 面板")
    }

    fun beginHardwarePttCapture() {
        _ui.update { it.copy(capturingHardwareKey = true) }
        emit("请按下要设置为硬件 PTT 的按键…")
    }

    fun cancelHardwarePttCapture() {
        _ui.update { it.copy(capturingHardwareKey = false) }
    }

    fun clearHardwarePttKey() {
        hardwarePttDown = false
        val updated = _ui.value.settings.copy(hardwarePttKeyCode = 0)
        store.saveSettings(updated)
        _ui.update { it.copy(settings = updated, capturingHardwareKey = false) }
        emit("已清除硬件 PTT 按键设置")
    }

    fun beginHardwareScanKeyCapture() {
        _ui.update { it.copy(capturingScanKey = true) }
        emit("请按下要设置为扫描的按键…")
    }

    fun cancelHardwareScanKeyCapture() {
        _ui.update { it.copy(capturingScanKey = false) }
    }

    fun clearHardwareScanKey() {
        hardwareScanDown = false
        val updated = _ui.value.settings.copy(hardwareScanKeyCode = 0)
        store.saveSettings(updated)
        _ui.update { it.copy(settings = updated, capturingScanKey = false) }
        emit("已清除扫描物理按键设置")
    }

    fun setSettingsOpen(open: Boolean) {
        if (_ui.value.settingsOpen != open) {
            _ui.update { it.copy(settingsOpen = open) }
        }
    }

    fun handleHardwareKeyDown(keyCode: Int): Boolean {
        // 捕获硬件按键绑定：优先处理（即使设置页打开也允许绑定）
        if (_ui.value.capturingScanKey) {
            if (keyCode == KeyEvent.KEYCODE_BACK) {
                _ui.update { it.copy(capturingScanKey = false) }
                emit("已取消扫描按键绑定")
            } else if (keyCode == _ui.value.settings.hardwarePttKeyCode) {
                // 冲突检查：该键已绑定 PTT，不允许同时绑定扫描
                emit("按键 ${hardwarePttKeyLabel(keyCode)} 已绑定 PTT，请先清除 PTT 绑定")
                _ui.update { it.copy(capturingScanKey = false) }
            } else {
                val updated = _ui.value.settings.copy(hardwareScanKeyCode = keyCode)
                store.saveSettings(updated)
                _ui.update { it.copy(settings = updated, capturingScanKey = false) }
                emit("已设置扫描按键：${hardwarePttKeyLabel(keyCode)}")
            }
            return true
        }
        if (_ui.value.capturingHardwareKey) {
            if (keyCode == KeyEvent.KEYCODE_BACK) {
                _ui.update { it.copy(capturingHardwareKey = false) }
                emit("已取消 PTT 按键绑定")
            } else if (keyCode == _ui.value.settings.hardwareScanKeyCode) {
                // 冲突检查：该键已绑定扫描，不允许同时绑定 PTT
                emit("按键 ${hardwarePttKeyLabel(keyCode)} 已绑定扫描，请先清除扫描绑定")
                _ui.update { it.copy(capturingHardwareKey = false) }
            } else {
                val updated = _ui.value.settings.copy(hardwarePttKeyCode = keyCode)
                store.saveSettings(updated)
                _ui.update { it.copy(settings = updated, capturingHardwareKey = false) }
                emit("已设置硬件 PTT 按键：${hardwarePttKeyLabel(keyCode)}")
            }
            return true
        }
        // 设置页打开且不在捕获模式：不拦截任何硬件按键，保证输入框可用
        if (_ui.value.settingsOpen) return false
        val bound = _ui.value.settings.hardwarePttKeyCode
        if (bound != 0 && keyCode == bound) {
            if (hardwarePttDown) return true
            hardwarePttDown = true
            if (_ui.value.settings.pttToggle) {
                if (_ui.value.activeCall?.direction == CallDirection.TX) stopTx() else startTx()
            } else {
                startTx()
            }
            return true
        }
        val scanBound = _ui.value.settings.hardwareScanKeyCode
        if (scanBound != 0 && keyCode == scanBound) {
            if (hardwareScanDown) return true
            hardwareScanDown = true
            toggleFavoriteScan()
            return true
        }
        return false
    }

    fun handleHardwareKeyUp(keyCode: Int): Boolean {
        // 捕获模式下不拦截按键抬起
        if (_ui.value.capturingHardwareKey || _ui.value.capturingScanKey) return false
        // 设置页打开时不拦截按键抬起，保证输入框可正常接收
        if (_ui.value.settingsOpen) return false
        val scanBound = _ui.value.settings.hardwareScanKeyCode
        if (scanBound != 0 && keyCode == scanBound) {
            hardwareScanDown = false
            return true
        }
        val bound = _ui.value.settings.hardwarePttKeyCode
        if (bound == 0 || keyCode != bound) return false
        hardwarePttDown = false
        if (!_ui.value.settings.pttToggle && _ui.value.activeCall?.direction == CallDirection.TX) {
            stopTx()
        }
        return true
    }

    fun downloadOfficialDataNow() {
        emit("正在更新官方数据并保存到本地…")
        refreshOfficialData(manual = true)
        val settings = _ui.value.settings
        if (settings.dmrId > 0) lookupDmrId(settings.dmrId, announce = false, force = true)
        val recentIds = _ui.value.callLog.asSequence()
            .map { it.dmrId }
            .filter { it > 0 }
            .distinct()
            .take(20)
            .toList()
        for (id in recentIds) requestCallsign(id, force = true)
        resolvePendingLogCallsigns()
    }

    // ---------------------------------------------------------------------------------------------
    // Connection
    // ---------------------------------------------------------------------------------------------

    fun connect() {
        reconnectAttempts = 0
        startConnection()
    }

    private fun startConnection() {
        val state = _ui.value
        val settings = state.settings
        val customHomebrew = settings.isCustomHomebrew
        val staticTalkgroups = if (customHomebrew) {
            HomebrewOptions.parseTalkgroupList(settings.masterHomebrewOptions)
        } else {
            emptyList()
        }
        when {
            // 使用自定义服务器时允许 DMR ID 为空
            settings.dmrId <= 0 && !customHomebrew -> {
                emit("请先在设置中填写 DMR ID")
                return
            }
            customHomebrew && settings.masterCustomPassword.isBlank() -> {
                emit("请先在自定义服务器中填写密码")
                return
            }
            customHomebrew && staticTalkgroups.isEmpty() &&
                settings.serverTalkgroups[settings.masterId].isNullOrEmpty() -> {
                emit("请先在自定义服务器中填写通话组")
                return
            }
            !customHomebrew && settings.password.isBlank() -> {
                emit("请先在设置中填写热点安全密码")
                return
            }
            settings.masterAddress.isBlank() -> {
                emit("请先在设置中选择主服务器")
                return
            }
            !AmbeCodec.isAvailable -> {
                emit("声码器组件加载失败（${AmbeCodec.unavailableReason ?: "未知原因"}），无法进行语音通联")
                return
            }
        }
        if (state.linkState != LinkState.DISCONNECTED) return
        manualDisconnect = false
        reconnectJob?.cancel()
        val serverTgIds = if (customHomebrew) {
            settings.serverTalkgroups[settings.masterId]?.map { it.id } ?: staticTalkgroups
        } else {
            emptyList()
        }
        val talkgroupId = if (customHomebrew) {
            when {
                settings.talkgroupId in serverTgIds -> settings.talkgroupId
                serverTgIds.isNotEmpty() -> serverTgIds.first()
                else -> settings.talkgroupId
            }
        } else settings.talkgroupId
        // 服务器仅向“当前通话组”转发流量；等 UDP 登录成功后再调 HTTP 接口同步
        pendingServerTgSyncId = if (customHomebrew) talkgroupId else null
        client.connect(
            ConnectionConfig(
                host = settings.masterAddress,
                port = if (settings.masterCustom) settings.masterPort.coerceIn(1, 65535) else OdtpClient.DEFAULT_PORT,
                dmrId = settings.dmrId,
                password = if (customHomebrew) settings.masterCustomPassword else settings.password,
                talkgroupId = talkgroupId,
                homebrew = customHomebrew,
                callsign = settings.callsign.ifBlank { _ui.value.ownCallsign },
                homebrewOptions = if (customHomebrew) {
                    HomebrewOptions.toRptoOptions(settings.masterHomebrewOptions)
                } else {
                    ""
                },
                serverTalkgroupIds = if (customHomebrew) {
                    (settings.serverTalkgroups[settings.masterId]?.map { it.id }?.toSet()
                        ?: emptySet()) +
                        HomebrewOptions.parseTalkgroups(settings.masterHomebrewOptions)
                } else {
                    emptySet()
                }
            )
        )
    }

    fun disconnect() {
        manualDisconnect = true
        stopFavoriteScan(silent = true)
        reconnectJob?.cancel()
        reconnectAttempts = 0
        stopTxInternal(sendTerminator = true)
        client.disconnect()
        synchronized(callLock) { finishRxCallLocked() }
    }

    fun toggleConnection() {
        if (_ui.value.linkState == LinkState.DISCONNECTED) connect() else disconnect()
    }

    override fun onStateChanged(state: LinkState, detail: String) {
        val previous = _ui.value.linkState
        _ui.update { it.copy(linkState = state, linkDetail = detail) }
        if (state != LinkState.DISCONNECTED) {
            if (state == LinkState.READY) {
                reconnectAttempts = 0
                if (previous != LinkState.READY) {
                    emit("已连接 · 正在守听 TG ${_ui.value.displayedTalkgroupId} ${_ui.value.displayedTalkgroupName}")
                    // 热点 UDP 上线后同步“当前通话组”，服务器才会向该组转发流量
                    pendingServerTgSyncId?.let { tgId ->
                        pendingServerTgSyncId = null
                        syncServerCurrentTalkgroup(tgId, announce = false)
                    }
                }
            }
            return
        }
        stopFavoriteScan(silent = true)
        if (_ui.value.activeCall?.direction == CallDirection.TX) {
            stopTxInternal(sendTerminator = false)
        }
        synchronized(callLock) { finishRxCallLocked() }
        if (previous != LinkState.DISCONNECTED) {
            if (detail.isNotBlank() && detail != "已断开连接") {
                emit(detail)
            }
            val settings = _ui.value.settings
            if (!manualDisconnect && settings.autoReconnect && settings.isConfigured) {
                if (reconnectAttempts >= MAX_RECONNECT_ATTEMPTS) {
                    emit("自动重连已达到 $MAX_RECONNECT_ATTEMPTS 次上限，已停止重连")
                } else {
                    scheduleReconnect()
                }
            }
        }
    }

    private fun scheduleReconnect() {
        if (reconnectAttempts >= MAX_RECONNECT_ATTEMPTS) {
            emit("自动重连已达到 $MAX_RECONNECT_ATTEMPTS 次上限，已停止重连")
            return
        }
        reconnectJob?.cancel()
        reconnectAttempts += 1
        val attempt = reconnectAttempts
        reconnectJob = viewModelScope.launch {
            emit("连接已断开，3 秒后进行第 $attempt/$MAX_RECONNECT_ATTEMPTS 次自动重连…")
            delay(3_000L)
            val state = _ui.value
            if (!manualDisconnect && state.settings.autoReconnect &&
                state.settings.isConfigured && state.linkState == LinkState.DISCONNECTED
            ) {
                reconnectJob = null
                startConnection()
            }
        }
    }

    override fun onServerReport(text: String) {
        emit(text)
    }

    override fun onBusyNotice() {
        viewModelScope.launch {
            if (_ui.value.activeCall?.direction == CallDirection.TX) {
                stopTxInternal(sendTerminator = false)
                emit("服务器忙，本次发射未接通")
            } else {
                emit("服务器忙，请稍后再试")
            }
        }
    }

    override fun onFailure(message: String) {
        viewModelScope.launch {
            if (_ui.value.activeCall?.direction == CallDirection.TX) {
                stopTxInternal(sendTerminator = true)
            }
            emit(message)
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Receive path
    // ---------------------------------------------------------------------------------------------

    override fun onCallHeader(sourceId: Int, destinationId: Int, callsign: String?) {
        synchronized(callLock) {
            if (_ui.value.linkState != LinkState.READY) return
            val settings = _ui.value.settings
            val current = _ui.value.activeCall
            if (current?.direction == CallDirection.TX) return
            // 切换通话组后服务器仍可能转发旧组残留语音，忽略非当前通话组的语音头
            val staticTgs = if (settings.isCustomHomebrew) {
                HomebrewOptions.parseTalkgroups(settings.masterHomebrewOptions)
            } else {
                emptySet()
            }
            if (destinationId > 0 && destinationId != settings.dmrId &&
                (if (settings.isCustomHomebrew) destinationId !in staticTgs else destinationId != settings.talkgroupId && destinationId !in staticTgs)
            ) {
                return
            }

            val fallbackTgId = if (settings.isCustomHomebrew) staticTgs.firstOrNull() ?: settings.talkgroupId else settings.talkgroupId
            val tgId = if (destinationId > 0) destinationId else fallbackTgId
            val headerCall = sanitizeCallsign(callsign)

            if (current?.direction == CallDirection.RX) {
                if (current.dmrId == sourceId && current.talkgroupId == tgId) {
                    if (current.callsign.isBlank() && headerCall != null) {
                        applyResolvedCallsign(sourceId, headerCall)
                    }
                    requestCallsign(sourceId)
                    lastRxActivityMs = nowMs()
                    return
                }
                finishRxCallLocked()
            }

            // 通联时优先读取 DMR ID 数据（本地缓存 / 本地 user.csv），本地没有时才暂用服务器附带的呼号
            val dmrDataCall = callsigns[sourceId]?.takeUnless { isPlaceholderCallsign(it, sourceId) }
                ?: currentCallsignFromLog(sourceId)?.takeUnless { isPlaceholderCallsign(it, sourceId) }
            // Super Header 的 sourceCall 仅用于呼号；别名只接受 Talker Alias 数据源。
            // BM 实时流已带主叫呼号，关闭面板后仍可作为即时回退，避免等待在线查询时只显示 ID
            var resolvedCall = dmrDataCall ?: bmCallsigns[sourceId] ?: headerCall
            if (resolvedCall != null && isPlaceholderCallsign(resolvedCall, sourceId)) {
                resolvedCall = null
            }
            if (resolvedCall.isNullOrBlank()) {
                // 首次通话时内存缓存可能尚未填充，先从本地 DMR ID 缓存取呼号，避免只显示 ID
                resolvedCall = cachedUser(sourceId)?.callsign
                    ?.takeUnless { isPlaceholderCallsign(it, sourceId) }
            }
            if (resolvedCall.isNullOrBlank() || !countries.containsKey(sourceId) || names[sourceId].isNullOrBlank()) {
                // 优先读取本地 DMR ID 数据；本地没有该 ID 时由 requestCallsign 继续从官方网站下载查询
                requestCallsign(sourceId)
            }

            val startedAt = System.currentTimeMillis()
            val tgName = talkgroupName(tgId)
            val logId = UUID.randomUUID().toString()
            val call = ActiveCall(
                direction = CallDirection.RX,
                dmrId = sourceId,
                callsign = resolvedCall.orEmpty(),
                talkgroupId = tgId,
                talkgroupName = tgName,
                startedAt = startedAt,
                name = names[sourceId].orEmpty(),
                talkerAlias = talkerAliases[sourceId].orEmpty()
            )
            val entry = CallLogEntry(
                id = logId,
                startedAt = startedAt,
                dmrId = sourceId,
                callsign = resolvedCall.orEmpty(),
                talkgroupId = tgId,
                talkgroupName = tgName,
                direction = CallDirection.RX,
                country = countries[sourceId] ?: currentCountryFromLog(sourceId).orEmpty(),
                name = names[sourceId].orEmpty(),
                talkerAlias = talkerAliases[sourceId].orEmpty()
            )
            activeLogId = logId
            lastRxSourceId = sourceId
            lastRxActivityMs = nowMs()
            updateLog { list ->
                // 新通话开始时钉死所有遗留未结束记录，避免 A 结束后时长继续跳
                val pinned = list.map { e -> if (e.endedAt == null) e.copy(endedAt = e.startedAt) else e }
                (listOf(entry) + pinned).take(MAX_CALL_LOG_ENTRIES)
            }
            _ui.update { it.copy(activeCall = call) }

            if (!AmbeCodec.isAvailable) {
                emit("声码器组件未加载，无法解码语音")
            } else {
                AmbeCodec.reset()
            }
            agcGain = 1f
            player.start()
            startRxWatchdog(logId)
        }
    }

    /** 逐样本增益，并对整块峰值做安全限制 */
    private fun applyPcmGain(pcm: ShortArray, gain: Float) {
        if (gain <= 0f) {
            pcm.fill(0)
            return
        }
        if (gain == 1f) return
        for (i in pcm.indices) {
            pcm[i] = (pcm[i] * gain).roundToInt().coerceIn(-32768, 32767).toShort()
        }
    }

    override fun onAudioFrame(payload: ByteArray) {
        if (payload.size < 27) return
        var snapshot: ActiveCall? = null
        var snapshotLogId: String? = null
        synchronized(callLock) {
            val active = _ui.value.activeCall
            if (active?.direction != CallDirection.RX) return
            snapshot = active
            snapshotLogId = activeLogId
            lastRxActivityMs = nowMs()
        }
        val pcm = ShortArray(480)
        var decodedFrames = 0
        for (i in 0 until 3) {
            val bits = DmrAmbeFec.decode72To49(payload, i * 9)
            if (AmbeCodec.decode(bits, pcm, i * 160)) decodedFrames++
        }
        if (decodedFrames == 0) return
        val settings = _ui.value.settings
        val gain = if (settings.rxAutoGain) {
            val inputDb = SignalMeter.rmsDbfs(pcm)
            // 目标电平 -12dBFS，自动平衡范围限制在 ±6dB
            val targetDb = -12f
            val neededDb = targetDb - inputDb
            val neededGain = Math.pow(10.0, (neededDb / 20.0).toDouble()).toFloat().coerceIn(MIN_GAIN, MAX_GAIN)
            // 平滑跟随：agcGain 与所需增益加权平均，避免突变
            agcGain = (agcGain * 0.7f + neededGain * 0.3f).coerceIn(MIN_GAIN, MAX_GAIN)
            agcGain
        } else {
            agcGain = 1f
            settings.rxGain.coerceIn(MIN_GAIN, MAX_GAIN)
        }
        applyPcmGain(pcm, gain)
        val rawDb = SignalMeter.rmsDbfs(pcm)
        synchronized(callLock) {
            val current = _ui.value.activeCall
            if (current?.direction != CallDirection.RX || activeLogId != snapshotLogId) return
            val level = SignalMeter.smooth(current.levelDbfs, rawDb)
            val peak = maxOf(current.peakDbfs, rawDb)
            _ui.update { state ->
                val call = state.activeCall
                if (call?.direction == CallDirection.RX) {
                    state.copy(
                        activeCall = call.copy(
                            levelDbfs = level,
                            peakDbfs = peak,
                            packets = call.packets + 1
                        )
                    )
                } else {
                    state
                }
            }
            if (!_ui.value.muted) player.write(pcm, 0, pcm.size)
        }
    }

    override fun onCallEnd() {
        synchronized(callLock) {
            val active = _ui.value.activeCall
            if (active?.direction == CallDirection.RX) {
                finishRxCallLocked()
            }
        }
    }

    override fun onTalkerAlias(alias: String) {
        val clean = alias.trim().take(32)
        if (clean.isEmpty()) return
        synchronized(callLock) {
            val active = _ui.value.activeCall ?: return
            if (active.direction != CallDirection.RX) return
            applyTalkerAliasLocked(active.dmrId, clean)
        }
    }

    /** 更新当前通话与通联记录中的实际 Talker Alias；调用方需持有 callLock */
    private fun applyTalkerAliasLocked(dmrId: Int, clean: String) {
        talkerAliases[dmrId] = clean
        _ui.update { state ->
            val call = state.activeCall
            if (call?.direction == CallDirection.RX && call.dmrId == dmrId) {
                state.copy(activeCall = call.copy(talkerAlias = clean))
            } else {
                state
            }
        }
        // 同步更新通联记录条目：进行中的那条优先，其次是刚结束不久的那条
        val now = System.currentTimeMillis()
        updateLog { list ->
            list.map { e ->
                if (e.dmrId != dmrId || e.talkerAlias == clean) {
                    e
                } else if (e.endedAt == null || now - e.endedAt <= 20_000L) {
                    e.copy(talkerAlias = clean)
                } else {
                    e
                }
            }
        }
    }

    /**
     * 用 BrandMeister 实时数据（last heard 事件里的 TalkerAlias）兜底补写别名：
     * 内嵌 LC 未转发或丢包时，仍能在通联记录里显示别名。
     */
    private fun applyServerAliases(list: List<BmTalkgroup>) {
        if (list.isEmpty()) return
        for (item in list) {
            val alias = item.alias.trim().take(32)
            val dmrId = item.sourceId
            if (alias.isEmpty() || dmrId <= 0) continue
            synchronized(callLock) {
                val active = _ui.value.activeCall
                when {
                    active?.direction == CallDirection.RX && active.dmrId == dmrId -> {
                        if (active.talkerAlias.isBlank()) applyTalkerAliasLocked(dmrId, alias)
                    }
                    active == null || active.direction != CallDirection.RX -> {
                        // 通话尚未建立：仅缓存，等本机建立记录时直接带上
                        talkerAliases.putIfAbsent(dmrId, alias)
                    }
                }
            }
        }
    }

    override fun onInCallGps(latitude: Double, longitude: Double) {
        if (!latitude.isFinite() || !longitude.isFinite()) return
        val targetId: Int
        synchronized(callLock) {
            val active = _ui.value.activeCall
            if (active?.direction == CallDirection.TX) return
            targetId = if (active?.direction == CallDirection.RX) active.dmrId else lastRxSourceId
        }
        if (targetId <= 0) return
        val loc = GeoLocation(targetId, latitude, longitude, "对方 GPS", fromGps = true)
        locations[targetId] = loc
        persistLocations()
        // 接收通话期间，自动把地图切到当前通话方，显示对方 GPS 位置
        mapJob?.cancel()
        mapTargetId = targetId
        _ui.update { it.copy(mapLocation = loc, mapLoading = false) }
        // 收到对方 GPS 后，中文城市优先按实际坐标解析
        requestChineseCityFromGps(targetId, latitude, longitude)
    }

    /**
     * 按对方 GPS 坐标解析中文城市。
     * 相同坐标只解析一次；解析成功后覆盖 DMR ID 资料中的城市，直到本次通联结束。
     */
    private fun requestChineseCityFromGps(dmrId: Int, latitude: Double, longitude: Double) {
        if (dmrId <= 0 || !_ui.value.settings.callPanelChineseCity) return
        if (!latitude.isFinite() || !longitude.isFinite()) return
        val key = String.format(
            java.util.Locale.US,
            "%d:%.3f,%.3f",
            dmrId,
            latitude,
            longitude
        )
        if (key == chineseCityGpsKey) return
        chineseCityGpsKey = key
        chineseCityJob?.cancel()
        chineseCityGpsJob?.cancel()
        chineseCityGpsJob = viewModelScope.launch {
            val place = runCatching { repository.reverseGeocode(latitude, longitude) }.getOrNull()
                ?: return@launch
            val label = withContext(Dispatchers.IO) {
                runCatching {
                    chineseCityIndex.resolve(place.city, place.state)
                        ?: chineseCityIndex.resolve(place.state, place.city)
                        ?: chineseCityIndex.resolve(place.name, place.state)
                }.getOrNull()
            }.orEmpty()
            if (label.isEmpty()) {
                // 反向解析失败时保留原 DMR ID 城市
                chineseCityGpsKey = ""
                return@launch
            }
            _ui.update {
                if (it.chineseCityDmrId == dmrId || it.activeCall?.dmrId == dmrId) {
                    it.copy(chineseCityDmrId = dmrId, callChineseCity = label)
                } else {
                    it
                }
            }
        }
    }

    private fun startRxWatchdog(logId: String) {
        rxWatchdogJob?.cancel()
        rxWatchdogJob = viewModelScope.launch {
            while (isActive) {
                delay(150)
                var finished = false
                synchronized(callLock) {
                    val active = _ui.value.activeCall
                    if (active?.direction == CallDirection.RX && activeLogId == logId &&
                        nowMs() - lastRxActivityMs > RX_HANG_TIMEOUT_MS
                    ) {
                        finishRxCallLocked()
                        finished = true
                    }
                }
                if (finished) break
            }
        }
    }

    private fun finishRxCallLocked() {
        // 通联结束后清除本次基于 GPS 的中文城市标记，下次通联重新解析
        chineseCityGpsKey = ""
        chineseCityGpsJob?.cancel()
        chineseCityGpsJob = null
        val active = _ui.value.activeCall
        if (rxWatchdogJob != null) {
            rxWatchdogJob?.cancel()
            rxWatchdogJob = null
        }
        player.end()
        if (active?.direction == CallDirection.RX) {
            finalizeActiveLogLocked()
            activeLogId = null
            _ui.update { state ->
                if (state.activeCall?.direction == CallDirection.RX) state.copy(activeCall = null) else state
            }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Transmit path
    // ---------------------------------------------------------------------------------------------

    fun startTx(): Boolean {
        synchronized(callLock) {
            val state = _ui.value
            if (state.linkState != LinkState.READY) {
                launchEmit("尚未就绪，无法发射")
                return false
            }
            if (!AmbeCodec.isAvailable) {
                launchEmit("声码器组件未加载，无法发射")
                return false
            }
            val current = state.activeCall
            if (current?.direction == CallDirection.TX) return false
            if (current?.direction == CallDirection.RX) {
                launchEmit("对方正在发言，请稍候")
                return false
            }
            val settings = state.settings
            val startedAt = System.currentTimeMillis()
            val ownCall = callsigns[settings.dmrId] ?: _ui.value.ownCallsign
            val ownCountry = countries[settings.dmrId].orEmpty()
                .ifEmpty { _ui.value.callLog.firstOrNull { it.dmrId == settings.dmrId && it.country.isNotBlank() }?.country.orEmpty() }
            val ownName = names[settings.dmrId].orEmpty()
                .ifEmpty { _ui.value.callLog.firstOrNull { it.dmrId == settings.dmrId && it.name.isNotBlank() }?.name.orEmpty() }
            val logId = UUID.randomUUID().toString()
            val txTgId = if (settings.isCustomHomebrew) {
                _ui.value.displayedTalkgroupId
            } else {
                settings.talkgroupId
            }
            val txTgName = if (settings.isCustomHomebrew) "通话组" else settings.talkgroupName
            val call = ActiveCall(
                direction = CallDirection.TX,
                dmrId = settings.dmrId,
                callsign = ownCall,
                talkgroupId = txTgId,
                talkgroupName = txTgName,
                startedAt = startedAt
            )
            val entry = CallLogEntry(
                id = logId,
                startedAt = startedAt,
                dmrId = settings.dmrId,
                callsign = ownCall,
                talkgroupId = txTgId,
                talkgroupName = txTgName,
                direction = CallDirection.TX,
                country = ownCountry,
                name = ownName
            )
            if (!client.startVoice(txTgId, settings.dmrId)) {
                launchEmit("发送语音头失败，请检查连接")
                return false
            }
            txPackets = 0
            txAgcGain = 1f
            txFinalizing = false
            txGpsBlockCounter = 0
            txGpsInitialSends = 0
            txGpsValid = false
            activeLogId = logId
            updateLog { list ->
                val pinned = list.map { e -> if (e.endedAt == null) e.copy(endedAt = e.startedAt) else e }
                (listOf(entry) + pinned).take(MAX_CALL_LOG_ENTRIES)
            }
            _ui.update { it.copy(activeCall = call) }
            AmbeCodec.reset()

            val newCapture = VoiceCapture(
                onBlock = { samples -> handleTxBlock(samples, logId) },
                onError = { message ->
                    viewModelScope.launch {
                        val stillThisCall = synchronized(callLock) {
                            _ui.value.activeCall?.direction == CallDirection.TX && activeLogId == logId
                        }
                        if (stillThisCall) {
                            stopTxInternal(sendTerminator = true)
                            emit(message)
                        }
                    }
                }
            )
            if (!newCapture.start()) {
                client.endVoice()
                updateLog { list -> list.map { if (it.id == logId) it.copy(endedAt = System.currentTimeMillis()) else it } }
                activeLogId = null
                _ui.update { s -> if (s.activeCall?.direction == CallDirection.TX) s.copy(activeCall = null) else s }
                launchEmit("无法启动麦克风，请检查录音权限")
                return false
            }
            capture = newCapture
            if (settings.dmrId > 0 && callsigns[settings.dmrId] == null) requestCallsign(settings.dmrId)
            sendOwnGpsForTx(logId)
            // 预解码尾音，避免松开 PTT 后等待解码造成明显空档
            if (settings.tailToneEnabled) {
                val tailType = settings.tailToneType
                val tailSeconds = settings.tailToneSeconds
                viewModelScope.launch(Dispatchers.IO) {
                    runCatching {
                        TailTones.load(
                            getApplication(), tailType, tailSeconds,
                            settings.tailToneCustomPath, settings.dmrId
                        )
                    }
                }
            }
            // 发射超时保护：180 秒后自动停止发射
            txTimeoutJob?.cancel()
            txTimeoutJob = viewModelScope.launch {
                delay(180_000L)
                val stillTx = synchronized(callLock) {
                    _ui.value.activeCall?.direction == CallDirection.TX && activeLogId == logId
                }
                if (stillTx) {
                    stopTxInternal(sendTerminator = true)
                    emit("发射超时（180秒），已自动停止")
                }
            }
            return true
        }
    }

    /**
     * 发射时把本机 GPS 通过 DMR Embedded Data 发送给服务器，再由服务器转发给通话中的其他终端。
     */
    private fun sendOwnGpsForTx(logId: String) {
        viewModelScope.launch(Dispatchers.IO) {
            // 地图已有准确定位时立即启动发送，不能因等待新定位而错过整次短发射。
            val cached = gpsLocation ?: _ui.value.ownGps
            if (cached != null) {
                client.sendLocationReport(cached.latitude, cached.longitude)
                sendGpsForActiveTx(logId, cached)
            }
            val fresh = runCatching { gpsLocate() }.getOrNull()
            if (fresh != null) {
                applyOwnGps(fresh)
                client.sendLocationReport(fresh.latitude, fresh.longitude)
                sendGpsForActiveTx(logId, fresh)
            }
            if (_ui.value.settings.aprsEnabled) {
                sendAprsForTx(fresh ?: cached)
            }
        }
    }

    private fun applyOwnGps(fresh: GeoLocation) {
        gpsLocation = fresh
        val ownId = _ui.value.settings.dmrId
        if (ownId <= 0) {
            _ui.update { it.copy(ownGps = fresh) }
            return
        }
        val stored = fresh.copy(dmrId = ownId, label = fresh.label.ifBlank { "GPS 定位" }, fromGps = true, fromAprs = false)
        locations[ownId] = stored
        persistLocations()
        if (mapTargetId == ownId) {
            mapJob?.cancel()
            _ui.update { it.copy(ownGps = stored, mapLocation = stored, mapLoading = false) }
        } else {
            _ui.update { it.copy(ownGps = stored) }
        }
    }

    private fun ownAprsCallsign(): String {
        val s = _ui.value.settings
        return _ui.value.ownCallsign.ifBlank { callsigns[s.dmrId].orEmpty() }.trim().uppercase()
    }

    /**
     * APRS 信标源呼号：通过 APRS-IS 发送时必须使用登录呼号，
     * 否则服务器会因源与登录呼号不一致而丢弃报文（地图上不显示）。
     */
    private fun aprsBeaconCallsign(): String {
        val s = _ui.value.settings
        if (aprsIsClient.isConnected) {
            val call = s.aprsIsCallsign.trim().uppercase()
            if (call.isNotEmpty()) return call
        }
        return ownAprsCallsign()
    }

    /** 解析发射用的 APRS 位置：网格优先，其次本次 GPS、上次 GPS 缓存 */
    private fun aprsLocationForTx(gps: GeoLocation?): GeoLocation? {
        val settings = _ui.value.settings
        if (settings.aprsSource == "grid") {
            Aprs.gridToLatLon(settings.aprsGrid)?.let { pair ->
                return GeoLocation(0, pair.first, pair.second, "APRS 网格 ${settings.aprsGrid.uppercase()}")
            }
        }
        return gps ?: gpsLocation ?: _ui.value.ownGps
    }

    /** 信标注释：APRS 注释 + 当前收听的通话组状态 */
    private fun beaconComment(state: UiState): String {
        val tgId = state.activeCall?.talkgroupId ?: state.displayedTalkgroupId
        val tgName = state.activeCall?.talkgroupName?.takeIf { it.isNotBlank() }
            ?: state.displayedTalkgroupName
        val tgStatus = buildString {
            append("TG")
            append(tgId)
            if (tgName.isNotBlank() && !tgName.equals(tgId.toString())) {
                append(' ')
                append(tgName)
            }
        }
        return listOf(state.settings.aprsComment.trim(), "收听 $tgStatus")
            .filter { it.isNotEmpty() }
            .joinToString(" ")
    }

    /**
     * 语音发射时自动发送 APRS 信标。
     * 全程静默处理，不弹任何文字提示；失败时自动重连并在恢复后补发。
     */
    private fun sendAprsForTx(gps: GeoLocation?) {
        val state = _ui.value
        if (!state.settings.aprsEnabled) return
        val location = aprsLocationForTx(gps) ?: return
        val call = aprsBeaconCallsign()
        if (call.isBlank()) return
        val packet = Aprs.positionPacket(call, location.latitude, location.longitude, beaconComment(state))
        _ui.update { it.copy(aprsLastBeacon = packet) }
        if (aprsIsClient.isConnected) {
            val ok = aprsIsClient.sendLine(packet)
            if (!ok) {
                // 写入失败：暂存信标，由自动重连在恢复后补发（不主动 connect，避免断开当前连接）
                pendingAprsBeacon = packet
            }
        }
    }

    private val callerDetailCache = ConcurrentHashMap<Int, UserInfo>()

    fun lookupCallerDetail(dmrId: Int) {
        if (dmrId <= 0) return
        val cached = callerDetailCache[dmrId]
        _ui.update {
            it.copy(
                callerDetailId = dmrId,
                callerDetail = cached,
                callerDetailLoading = cached == null
            )
        }
        if (cached != null && cached.city.isNotBlank() && cached.state.isNotBlank()) return
        viewModelScope.launch {
            val base = cached ?: UserInfo(
                id = dmrId,
                callsign = callsigns[dmrId].orEmpty(),
                name = names[dmrId].orEmpty(),
                country = countries[dmrId].orEmpty()
            )
            val fetched = runCatching { lookupUserPreferLocal(dmrId, 4_000, 5_000) }.getOrNull()
            val detail = if (fetched != null) {
                UserInfo(
                    id = dmrId,
                    callsign = fetched.callsign.ifBlank { base.callsign },
                    name = fetched.name.ifBlank { base.name },
                    country = fetched.country.ifBlank { base.country },
                    city = fetched.city.ifBlank { base.city },
                    state = fetched.state.ifBlank { base.state }
                )
            } else {
                base
            }
            if (detail.callsign.isNotBlank() || detail.name.isNotBlank() || detail.country.isNotBlank() ||
                detail.city.isNotBlank() || detail.state.isNotBlank()
            ) {
                callerDetailCache[dmrId] = detail
            }
            if (_ui.value.callerDetailId == dmrId) {
                _ui.update { it.copy(callerDetail = detail, callerDetailLoading = false) }
            }
        }
    }

    private suspend fun resolveAprsLocation(): GeoLocation? {
        val settings = _ui.value.settings
        if (settings.aprsSource == "grid") {
            val grid = Aprs.gridToLatLon(settings.aprsGrid)
            if (grid != null) {
                return GeoLocation(0, grid.first, grid.second, "APRS 网格 ${settings.aprsGrid.uppercase()}")
            }
            // 网格为空或格式无效时回退到 GPS，避免完全无法发送信标
        }
        // 发送 APRS 前读取最新本机 GPS，避免使用旧缓存导致位置不准确
        val fresh = runCatching { gpsLocate() }.getOrNull()
        if (fresh != null) {
            applyOwnGps(fresh)
            return fresh
        }
        return gpsLocation ?: _ui.value.ownGps
    }

    private fun sendGpsForActiveTx(logId: String, location: GeoLocation) {
        val stillTx = synchronized(callLock) {
            _ui.value.activeCall?.direction == CallDirection.TX && activeLogId == logId && !txFinalizing
        }
        if (!stillTx) return
        if (!location.latitude.isFinite() || !location.longitude.isFinite()) return
        // 等语音流开始后再发送，避免内嵌 LC 抢在语音头处理完成之前到达
        txGpsLatitude = location.latitude
        txGpsLongitude = location.longitude
        txGpsBlockCounter = 5
        txGpsInitialSends = 2
        txGpsValid = true
    }

    fun stopTx() {
        stopTxInternal(sendTerminator = true, withTailTone = true)
    }

    private fun handleTxBlock(samples: ShortArray, logId: String) {
        val settings = _ui.value.settings
        // 自动平衡：按目标电平平滑跟随并限制在 ±6dB；手动：使用滑块设置的增益
        val gain = if (settings.micAutoGain) {
            val inputDb = SignalMeter.rmsDbfs(samples)
            val needed = Math.pow(10.0, ((-18f - inputDb) / 20f).toDouble())
                .toFloat()
                .coerceIn(MIN_GAIN, MAX_GAIN)
            txAgcGain = (txAgcGain * 0.75f + needed * 0.25f).coerceIn(MIN_GAIN, MAX_GAIN)
            var safe = txAgcGain
            var peak = 0
            for (sample in samples) peak = maxOf(peak, kotlin.math.abs(sample.toInt()))
            if (peak > 0) safe = minOf(safe, 30_000f / peak.toFloat())
            safe.coerceIn(MIN_GAIN, MAX_GAIN)
        } else {
            settings.micGain.coerceIn(MIN_GAIN, MAX_GAIN)
        }
        val pcm = if (gain == 1f) {
            samples
        } else {
            ShortArray(samples.size) { i ->
                (samples[i] * gain).roundToInt().coerceIn(-32768, 32767).toShort()
            }
        }
        val db = SignalMeter.rmsDbfs(pcm)
        val payload = ByteArray(27)
        var frameOk = true
        for (frame in 0 until 3) {
            val pcm160 = ShortArray(160)
            System.arraycopy(pcm, frame * 160, pcm160, 0, 160)
            val bits = ByteArray(49)
            if (!AmbeCodec.encode(pcm160, bits)) {
                frameOk = false
                break
            }
            val onAir = DmrAmbeFec.encode49To72(bits)
            System.arraycopy(onAir, 0, payload, frame * 9, 9)
        }
        if (!frameOk) return
        var sendFailed = false
        synchronized(callLock) {
            val active = _ui.value.activeCall
            if (active?.direction != CallDirection.TX || activeLogId != logId || txFinalizing) return
            txPackets++
            val level = SignalMeter.smooth(active.levelDbfs, db)
            val peak = maxOf(active.peakDbfs, db)
            _ui.update { state ->
                val call = state.activeCall
                if (call?.direction == CallDirection.TX) {
                    state.copy(activeCall = call.copy(levelDbfs = level, peakDbfs = peak, packets = txPackets))
                } else {
                    state
                }
            }
            if (!client.sendAudio(payload)) {
                sendFailed = true
            }
            // 首片在下一个音频块后发送，再补发一次；稳定后每 30 块（约 1.8 秒）发送一次
            if (txGpsValid) {
                txGpsBlockCounter++
                val interval = if (txGpsInitialSends > 0) 6 else 30
                if (txGpsBlockCounter >= interval) {
                    txGpsBlockCounter = 0
                    val gpsSent = client.sendGpsLocation(txGpsLatitude, txGpsLongitude)
                    if (gpsSent && txGpsInitialSends > 0) txGpsInitialSends--
                }
            }
        }
        if (sendFailed) {
            viewModelScope.launch {
                if (stopTxInternalAndCheck(sendTerminator = false)) {
                    emit("语音发送失败，请检查网络连接")
                }
            }
        }
    }

    /**
     * 优化的谱减降噪：基于短时能量比动态估计噪声底，平滑衰减低能量成分，避免音乐噪声。
     * - 用长期噪声估计（alpha=0.92 平滑）跟踪环境底噪
     * - 对每个样本块计算瞬时 RMS，与噪声底比较决定增益
     * - 使用 Wiener 型增益公式 max(floor, 1 - (noise/signal)^2 * overSubtraction)
     * - 增益在帧间平滑，减少突变
     */
    @Volatile private var noiseEstimate: Double = 300.0
    private val noiseLock = Any()

    private fun applyNoiseReduction(samples: ShortArray, gain: Float): ShortArray {
        val n = samples.size
        val input = DoubleArray(n) { i -> (samples[i] * gain).toDouble() }

        // 计算本块 RMS 能量
        var sumSq = 0.0
        for (v in input) sumSq += v * v
        val blockRms = Math.sqrt(sumSq / n).coerceAtLeast(1.0)

        synchronized(noiseLock) {
            // 噪声估计自适应：块能量低于噪声估计时视为噪声，缓慢更新
            val prev = noiseEstimate
            noiseEstimate = if (blockRms < prev * 1.5) {
                // 噪声段：快速跟踪
                prev * 0.95 + blockRms * 0.05
            } else {
                // 语音段：缓慢衰减噪声估计（避免语音被当成噪声）
                prev * 0.998
            }
            noiseEstimate = noiseEstimate.coerceIn(50.0, 8000.0)
        }
        val noiseLevel = noiseEstimate

        // 谱减参数
        val overSubtraction = 2.0  // 过度衰减因子
        val gainFloor = 0.15       // 衰减下限（避免完全静音）

        // 计算本块整体增益
        val ratio = if (blockRms > 1.0) noiseLevel / blockRms else 0.0
        val gainDb = 1.0 - overSubtraction * ratio * ratio
        val blockGain = maxOf(gainFloor, gainDb).toFloat()

        // 对每个样本应用增益（在块内再按瞬时振幅微调）
        val output = ShortArray(n)
        for (i in 0 until n) {
            val v = input[i]
            val instantaneous = Math.abs(v)
            // 瞬时振幅远低于噪声底的样本进一步衰减
            val sampleGain = if (instantaneous < noiseLevel * 0.5) blockGain * 0.5f
            else blockGain
            val attenuated = v * sampleGain
            output[i] = attenuated.roundToInt().coerceIn(-32768, 32767).toShort()
        }
        return output
    }

    private fun stopTxInternalAndCheck(sendTerminator: Boolean): Boolean {
        val wasTx = synchronized(callLock) {
            _ui.value.activeCall?.direction == CallDirection.TX && !txFinalizing
        }
        stopTxInternal(sendTerminator)
        return wasTx
    }

    private fun stopTxInternal(sendTerminator: Boolean, withTailTone: Boolean = false) {
        val cap: VoiceCapture?
        val logId: String?
        var tailStarted = false
        txTimeoutJob?.cancel()
        txTimeoutJob = null
        synchronized(callLock) {
            val active = _ui.value.activeCall
            if (active?.direction != CallDirection.TX) return
            if (txFinalizing) {
                // 尾音期间重复松开 PTT 不重启尾音；断链等强制停止则取消尾音并立即收尾
                if (withTailTone || tailToneJob == null) return
                tailToneJob?.cancel()
                tailToneJob = null
            }
            txFinalizing = true
            cap = capture
            capture = null
            logId = activeLogId
        }
        try {
            cap?.stop()
            synchronized(callLock) {
                val active = _ui.value.activeCall
                if (active?.direction != CallDirection.TX || activeLogId != logId) {
                    if (sendTerminator) client.endVoice()
                    return
                }
                if (txPackets == 0) {
                    val silence = buildSilencePacket()
                    if (silence != null) {
                        client.sendAudio(silence)
                        txPackets++
                    }
                }
                if (sendTerminator && withTailTone && _ui.value.settings.tailToneEnabled) {
                    tailStarted = true
                    val tailType = _ui.value.settings.tailToneType
                    val tailVolume = _ui.value.settings.tailToneVolume / 100f
                    tailToneJob = viewModelScope.launch(Dispatchers.IO) {
                        try {
                            val pcm = TailTones.load(
                                getApplication(),
                                tailType,
                                _ui.value.settings.tailToneSeconds,
                                _ui.value.settings.tailToneCustomPath,
                                _ui.value.settings.dmrId
                            )
                            var offset = 0
                            var blocksSent = 0
                            val blockMs = VoiceCapture.BLOCK_SAMPLES * 1000.0 / VoiceCapture.SAMPLE_RATE
                            val loopStart = System.currentTimeMillis()
                            while (offset < pcm.size && isActive) {
                                val block = ShortArray(VoiceCapture.BLOCK_SAMPLES)
                                val count = minOf(block.size, pcm.size - offset)
                                System.arraycopy(pcm, offset, block, 0, count)
                                if (tailVolume != 1f) {
                                    for (i in 0 until count) {
                                        block[i] = (block[i] * tailVolume)
                                            .roundToInt().coerceIn(-32768, 32767).toShort()
                                    }
                                }
                                val payload = encodeTailBlock(block) ?: break
                                val canSend = synchronized(callLock) {
                                    val current = _ui.value.activeCall
                                    if (current?.direction != CallDirection.TX || activeLogId != logId || !txFinalizing) {
                                        false
                                    } else {
                                        txPackets++
                                        true
                                    }
                                }
                                if (!canSend || !client.sendAudio(payload)) break
                                offset += count
                                blocksSent++
                                // 按目标节奏调度并补偿编码/发送耗时，避免尾音被拉长变调
                                if (offset < pcm.size) {
                                    val targetAt = loopStart + blocksSent * blockMs
                                    val sleep = (targetAt - System.currentTimeMillis()).toLong()
                                    if (sleep > 0) delay(sleep)
                                }
                            }
                        } finally {
                            synchronized(callLock) {
                                if (activeLogId == logId) {
                                    if (_ui.value.activeCall?.direction == CallDirection.TX) {
                                        finishTxLocked(sendTerminator = true)
                                    }
                                    txFinalizing = false
                                    tailToneJob = null
                                }
                            }
                        }
                    }
                    return
                }
                finishTxLocked(sendTerminator)
            }
        } finally {
            if (!tailStarted) {
                synchronized(callLock) { txFinalizing = false }
            }
        }
    }

    /** 必须在 callLock 内调用。 */
    private fun finishTxLocked(sendTerminator: Boolean) {
        if (sendTerminator) client.endVoice()
        finalizeActiveLogLocked()
        activeLogId = null
        _ui.update { state ->
            if (state.activeCall?.direction == CallDirection.TX) state.copy(activeCall = null) else state
        }
    }

    private fun encodeTailBlock(samples: ShortArray): ByteArray? {
        if (samples.size != VoiceCapture.BLOCK_SAMPLES) return null
        val payload = ByteArray(27)
        for (frame in 0 until 3) {
            val pcm160 = ShortArray(160)
            System.arraycopy(samples, frame * 160, pcm160, 0, 160)
            val bits = ByteArray(49)
            if (!AmbeCodec.encode(pcm160, bits)) return null
            val onAir = DmrAmbeFec.encode49To72(bits)
            System.arraycopy(onAir, 0, payload, frame * 9, 9)
        }
        return payload
    }

    private fun buildSilencePacket(): ByteArray? {
        if (!AmbeCodec.isAvailable) return null
        return try {
            val payload = ByteArray(27)
            val silence = ShortArray(160)
            for (frame in 0 until 3) {
                val bits = ByteArray(49)
                if (!AmbeCodec.encode(silence, bits)) return null
                val onAir = DmrAmbeFec.encode49To72(bits)
                System.arraycopy(onAir, 0, payload, frame * 9, 9)
            }
            payload
        } catch (_: Throwable) {
            null
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Settings & official data
    // ---------------------------------------------------------------------------------------------

    fun saveIdentity(dmrId: Int, password: String, callsign: String = "") {
        val trimmedPassword = password.trim()
        val cleanCallsign = callsign.trim().uppercase().filter { it.isLetterOrDigit() || it == '/' }.take(12)
        val old = _ui.value.settings
        val customHomebrew = old.isCustomHomebrew
        if (dmrId > 0xFFFFFF) {
            launchEmit("DMR ID 格式不正确（应为 1–16777215 的数字）")
            return
        }
        // 使用自定义服务器时允许 DMR ID 为空（0）
        if (!customHomebrew && dmrId <= 0) {
            launchEmit("请输入 DMR ID（1–16777215 的数字）")
            return
        }
        if (!customHomebrew && trimmedPassword.isEmpty()) {
            launchEmit("热点安全密码不能为空")
            return
        }
        val updated = old.copy(
            dmrId = dmrId,
            password = if (customHomebrew) old.password else trimmedPassword,
            callsign = cleanCallsign
        )
        store.saveSettings(updated)
        if (cleanCallsign.isNotEmpty() && dmrId > 0) {
            callsigns[dmrId] = cleanCallsign
            synchronized(callsignLock) { store.saveCallsigns(HashMap(callsigns)) }
        }
        _ui.update { state ->
            state.copy(
                settings = updated,
                ownCallsign = cleanCallsign.ifBlank {
                    callsigns[dmrId] ?: if (old.dmrId == dmrId) state.ownCallsign else ""
                }
            )
        }
        val wasConnected = _ui.value.linkState != LinkState.DISCONNECTED
        val identityChanged = old.dmrId != dmrId || (!customHomebrew && old.password != trimmedPassword)
        if (wasConnected && identityChanged) {
            disconnect()
            emit("身份信息已更新，连接已断开，请重新连接")
        } else {
            emit("身份信息已保存")
        }
        // 保存后向 RadioID 查询本机 DMR ID 的呼号、国家和姓名
        if (dmrId > 0) {
            lookupDmrId(dmrId, announce = false, force = true)
        }
    }

    fun selectMaster(master: MasterServer) {
        val old = _ui.value.settings
        val custom = master.isCustom
        val updated = old.copy(
            masterId = master.id,
            masterCountry = master.country,
            masterAddress = master.address,
            masterPort = if (custom) master.port else OdtpClient.DEFAULT_PORT,
            masterCustom = custom,
            masterProtocol = if (custom) "Homebrew" else "ODTP",
            masterCustomPassword = if (custom) master.password else old.masterCustomPassword,
            masterHomebrewUseOptions = custom,
            masterHomebrewOptions = if (custom) master.options else ""
        )
        if (updated == old) return
        val wasConnected = _ui.value.linkState != LinkState.DISCONNECTED
        if (wasConnected) {
            disconnect()
        }
        store.saveSettings(updated)
        _ui.update { it.copy(settings = updated) }
        if (wasConnected) {
            emit("服务器已切换为 ${master.country.ifBlank { master.address }}，请重新连接")
        } else {
            emit("已选择服务器：${master.country.ifBlank { master.address }}")
        }
    }

    fun saveCustomMaster(
        name: String,
        address: String,
        port: Int,
        password: String,
        staticGroups: String = "",
        timeslot: Int = HomebrewOptions.SLOT_ALL
    ) {
        val host = address.trim()
        val pwd = password.trim()
        val static = HomebrewOptions.normalizeStatic(staticGroups)
        val options = HomebrewOptions.toRptoOptions(static, timeslot)
        if (host.isEmpty()) {
            emit("请输入自定义服务器地址")
            return
        }
        if (port !in 1..65535) {
            emit("端口范围应为 1–65535")
            return
        }
        val old = _ui.value.settings
        val displayName = name.trim().ifBlank { "自定义服务器" }
        val existing = old.customMasters.firstOrNull {
            it.isCustom && it.address.equals(host, ignoreCase = true) && it.port == port
        }
        val nextId = if (existing != null) existing.id else {
            maxOf(90000, old.customMasters.maxOfOrNull { it.id } ?: 90000) + 1
        }
        val customMaster = MasterServer(
            id = nextId,
            country = displayName,
            address = host,
            port = port,
            protocol = "Homebrew",
            password = pwd,
            isCustom = true,
            useOptions = true,
            options = options
        )
        val customList = if (existing != null) {
            old.customMasters.map { if (it.id == existing.id) customMaster else it }
        } else {
            old.customMasters + customMaster
        }
        // 静态组写入该服务器的独立通话组列表；静态组为空则不写入。
        // 编辑已有服务器时保留用户新建的通话组，仅替换静态组部分
        val serverTgMap = if (static.isNotEmpty()) {
            val newStatics = HomebrewOptions.parseTalkgroupList(options)
                .map { Talkgroup(it, "TG $it") }
            val merged = if (existing != null) {
                mergeServerTgList(old, existing.id, existing, newStatics)
            } else {
                newStatics
            }
            old.serverTalkgroups + (nextId to merged)
        } else {
            old.serverTalkgroups
        }
        val updated = old.copy(
            customMasters = customList,
            serverTalkgroups = serverTgMap,
            masterId = customMaster.id,
            masterCountry = customMaster.country,
            masterAddress = customMaster.address,
            masterPort = customMaster.port,
            masterCustom = true,
            masterProtocol = "Homebrew",
            masterCustomPassword = customMaster.password,
            masterHomebrewUseOptions = true,
            masterHomebrewOptions = customMaster.options
        )
        store.saveSettings(updated)
        _ui.update { it.copy(settings = updated) }
        emit(
            if (static.isNotEmpty()) "已保存自定义服务器：$displayName（通话组 $static）"
            else "已保存自定义服务器：$displayName"
        )
    }

    fun updateCustomMaster(
        id: Int,
        name: String,
        address: String,
        port: Int,
        password: String,
        staticGroups: String = "",
        timeslot: Int = HomebrewOptions.SLOT_ALL
    ) {
        val host = address.trim()
        val pwd = password.trim()
        val static = HomebrewOptions.normalizeStatic(staticGroups)
        val options = HomebrewOptions.toRptoOptions(static, timeslot)
        if (host.isEmpty()) {
            emit("请输入自定义服务器地址")
            return
        }
        if (port !in 1..65535) {
            emit("端口范围应为 1–65535")
            return
        }
        val old = _ui.value.settings
        val existing = old.customMasters.firstOrNull { it.id == id && it.isCustom }
        if (existing == null) {
            emit("未找到该自定义服务器")
            return
        }
        val displayName = name.trim().ifBlank { "自定义服务器" }
        val updatedMaster = existing.copy(
            country = displayName,
            address = host,
            port = port,
            protocol = "Homebrew",
            password = pwd,
            isCustom = true,
            useOptions = true,
            options = options
        )
        val customList = old.customMasters.map { if (it.id == id) updatedMaster else it }
        // 静态组写入该服务器的独立通话组列表；静态组为空则不写入（保留原列表）。
        // 替换静态组部分，保留用户新建的通话组
        val serverTgMap = if (static.isNotEmpty()) {
            val newStatics = HomebrewOptions.parseTalkgroupList(options)
                .map { Talkgroup(it, "TG $it") }
            old.serverTalkgroups + (
                id to mergeServerTgList(old, id, existing, newStatics)
                )
        } else {
            old.serverTalkgroups
        }
        val wasSelected = old.masterCustom && old.masterId == existing.id
        var updated = old.copy(
            customMasters = customList,
            serverTalkgroups = serverTgMap
        )
        if (wasSelected) {
            updated = updated.copy(
                masterCountry = updatedMaster.country,
                masterAddress = updatedMaster.address,
                masterPort = updatedMaster.port,
                masterProtocol = "Homebrew",
                masterCustomPassword = updatedMaster.password,
                masterHomebrewUseOptions = true,
                masterHomebrewOptions = options
            )
        }
        store.saveSettings(updated)
        _ui.update { it.copy(settings = updated) }
        emit(
            if (static.isNotEmpty()) "已保存自定义服务器：$displayName（通话组 $static）"
            else "已保存自定义服务器：$displayName"
        )
    }

    /**
     * 合并服务器通话组列表：保留列表里非静态组的通话组（用户新建的），
     * 静态组部分替换为新值。旧数据无独立列表时从服务器 options 静态组还原。
     */
    private fun mergeServerTgList(
        old: AppSettings,
        serverId: Int,
        existing: MasterServer,
        newStatics: List<Talkgroup>
    ): List<Talkgroup> {
        val prevStaticIds = HomebrewOptions.parseTalkgroupList(existing.options).toSet()
        val prevList = old.serverTalkgroups[serverId]
            ?: HomebrewOptions.parseTalkgroupList(existing.options).map { Talkgroup(it, "TG $it") }
        val userAdded = prevList.filter { it.id !in prevStaticIds }
        val seen = LinkedHashSet<Int>()
        val result = ArrayList<Talkgroup>()
        for (tg in userAdded + newStatics) {
            if (seen.add(tg.id)) result += tg
        }
        return result
    }

    /** 删除自定义服务器；删除的是当前使用中的服务器时自动切回第一台官方服务器 */
    fun deleteCustomMaster(id: Int) {
        val old = _ui.value.settings
        val target = old.customMasters.firstOrNull { it.id == id && it.isCustom }
        if (target == null) {
            emit("未找到该自定义服务器")
            return
        }
        // 内置服务器删除后记录 tombstone，重启后不再自动恢复
        if (id in BuiltinCustomMasters.map { it.id }) {
            store.recordBuiltinDeleted(id)
        }
        val wasSelected = old.masterCustom && old.masterId == id
        if (wasSelected && _ui.value.linkState != LinkState.DISCONNECTED) {
            disconnect()
        }
        var updated = old.copy(
            customMasters = old.customMasters.filterNot { it.id == id },
            serverTalkgroups = old.serverTalkgroups - id
        )
        if (wasSelected) {
            val fallback = _ui.value.masters.firstOrNull()
            updated = if (fallback != null) {
                updated.copy(
                    masterId = fallback.id,
                    masterCountry = fallback.country,
                    masterAddress = fallback.address,
                    masterPort = fallback.port,
                    masterCustom = false,
                    masterProtocol = fallback.protocol,
                    masterCustomPassword = "",
                    masterHomebrewUseOptions = false,
                    masterHomebrewOptions = ""
                )
            } else {
                updated.copy(
                    masterCustom = false,
                    masterId = 0,
                    masterCountry = "",
                    masterAddress = "",
                    masterPort = 0,
                    masterProtocol = "ODTP"
                )
            }
        }
        store.saveSettings(updated)
        _ui.update { it.copy(settings = updated) }
        emit("已删除自定义服务器 ${target.country}")
    }



    fun selectTalkgroup(tg: Talkgroup) {
        stopFavoriteScan(silent = true)
        applyTalkgroup(tg, announce = true)
    }

    private fun applyTalkgroup(tg: Talkgroup, announce: Boolean) {
        val old = _ui.value.settings
        if (old.masterCustom) {
            // 自定义服务器：仅可在该服务器的独立通话组列表内切换
            if (tg.id !in _ui.value.customServerTgIds) {
                if (announce) emit("自定义服务器仅可在其通话组列表内切换")
                return
            }
        }
        val changed = old.talkgroupId != tg.id
        val updated = old.copy(talkgroupId = tg.id, talkgroupName = tg.name)
        store.saveSettings(updated)
        _ui.update { it.copy(settings = updated) }
        if (changed) {
            // 立即停止旧通话组的接收与播放，避免切换后仍播放旧组语音
            synchronized(callLock) { finishRxCallLocked() }
            // 刷新本地组列表，确保切到的组被接收过滤放行（460519 可能不在初始列表）
            if (old.masterCustom && tg.id !in _ui.value.customServerTgIds) {
                val currentList = _ui.value.settings.serverTalkgroups[old.masterId].orEmpty()
                val updatedList = currentList + Talkgroup(id = tg.id, name = tg.name)
                val updatedSettings = old.copy(
                    serverTalkgroups = old.serverTalkgroups + (old.masterId to updatedList)
                )
                store.saveSettings(updatedSettings)
                _ui.update { it.copy(settings = updatedSettings) }
                // 同步 HomebrewClient 的 rxTalkgroups 放行集
                client.changeTalkgroup(tg.id)
            }
            // 服务器仅向“当前通话组”转发流量，切组时需同步 HTTP 接口
            syncServerCurrentTalkgroup(tg.id, announce = true)
        }
        if (_ui.value.linkState == LinkState.READY) {
            client.changeTalkgroup(tg.id)
            if (announce) emit("已切换通话组：TG ${tg.id} ${tg.name}")
        }
    }

    /**
     * 自定义服务器：通过 HTTP 接口同步“当前通话组”，服务器仅向该组转发流量。
     * 连接成功后与切换通话组时各调用一次；接口不存在（404）或网络失败时静默，兼容无此端点的服务器。
     */
    private fun syncServerCurrentTalkgroup(tgId: Int, announce: Boolean) {
        val settings = _ui.value.settings
        if (!settings.isCustomHomebrew || !settings.masterCustom) return
        val dmrId = settings.dmrId
        if (dmrId <= 0) return
        val password = settings.masterCustomPassword
        val host = settings.masterAddress
        if (password.isBlank() || host.isBlank()) return
        serverTgSyncJob?.cancel()
        serverTgSyncJob = viewModelScope.launch(Dispatchers.IO) {
            val result = runCatching { postServerCurrentTalkgroup(host, dmrId, password, tgId) }
            val message = result.getOrElse { t ->
                // 网络异常也提示，避免服务器未同步时静默失败导致收不到语音
                "同步服务器通话组失败：${t.message ?: "网络错误"}"
            }
            if (announce && message != null) emit(message)
        }
    }

    private suspend fun postServerCurrentTalkgroup(
        host: String,
        dmrId: Int,
        password: String,
        tg: Int
    ): String? = withContext(Dispatchers.IO) {
        val connection = java.net.URL("http://$host/api/v1/mmdvm/current-talkgroup")
            .openConnection() as java.net.HttpURLConnection
        try {
            connection.requestMethod = "POST"
            connection.connectTimeout = 5_000
            connection.readTimeout = 5_000
            connection.doOutput = true
            connection.setRequestProperty("Content-Type", "application/json")
            val body = "{\"dmrId\":$dmrId,\"hotspotKey\":${jsonString(password)},\"tg\":$tg}"
            connection.outputStream.use { it.write(body.toByteArray(Charsets.UTF_8)) }
            val code = connection.responseCode
            val text = (if (code in 200..299) connection.inputStream else connection.errorStream)
                ?.bufferedReader()?.use { it.readText() } ?: ""
            when (code) {
                200 -> if (text.contains("\"ok\":true") || text.contains("\"ok\": true")) "已同步服务器通话组：TG $tg" else "同步通话组响应异常：$text"
                401 -> "同步服务器通话组失败：DMR ID 或热点密码错误"
                404 -> "同步通话组失败：服务器当前无在线热点"
                else -> "同步通话组失败：HTTP $code ${text.take(80)}"
            }
        } finally {
            connection.disconnect()
        }
    }

    private fun jsonString(value: String): String = buildString {
        append('"')
        for (c in value) {
            when (c) {
                '"' -> append("\\\"")
                '\\' -> append("\\\\")
                '\n' -> append("\\n")
                '\r' -> append("\\r")
                '\t' -> append("\\t")
                else -> append(c)
            }
        }
        append('"')
    }

    // ---- BM 面板 ----
    fun openBmPanel() {
        _ui.update {
            it.copy(
                bmPanelOpen = true,
                bmSelectedCountries = loadSavedBmCountries()
            )
        }
        if (_ui.value.bmCountryOptions.isEmpty()) {
            loadBmCountryOptions()
        }
        // 启动实时监听，动态更新活跃通话组（每次回调完整活跃列表）
        BmRepository.startListening(
            scope = viewModelScope,
            onActiveChanged = { activeList ->
                _ui.update { s ->
                    s.copy(
                        bmActiveIds = activeList.map { it.id }.toSet(),
                        bmTalkgroups = activeList.map { Talkgroup(it.id, it.label) },
                        bmActiveRich = activeList
                    )
                }
                // BM 之后数据自带 TalkerAlias：内嵌 LC 丢失时用它兜底补写别名
                applyServerAliases(activeList)
                rememberBmCallsigns(activeList)
            },
            onStatus = { st ->
                _ui.update { s -> s.copy(bmConnStatus = st) }
            }
        )
    }

    private fun rememberBmCallsigns(activeList: List<BmTalkgroup>) {
        if (bmCallsigns.size > 1000) bmCallsigns.clear()
        for (tg in activeList) {
            val call = tg.source.trim().uppercase()
            // source 在 SourceCall 缺失时可能是自由文本别名，只接受符合呼号形态的内容
            val looksLikeCallsign = call.length in 3..12 && call.any { it.isDigit() } &&
                call.all { it.isLetterOrDigit() || it == '/' }
            if (tg.sourceId > 0 && looksLikeCallsign && !isPlaceholderCallsign(call, tg.sourceId)) {
                bmCallsigns[tg.sourceId] = call
            }
        }
    }

    fun closeBmPanel() {
        // 保存当前选中国家到 SharedPreferences
        saveBmCountries(_ui.value.bmSelectedCountries)
        _ui.update {
            it.copy(
                bmPanelOpen = false,
                bmActiveRich = emptyList(),
                bmActiveIds = emptySet(),
                bmTalkgroups = emptyList(),
                bmConnStatus = BmStatus()
            )
        }
        BmRepository.stopListening()
    }

    /** 清除已保存的选中国家 */
    fun clearBmCountries() {
        saveBmCountries(emptySet())
        _ui.update { it.copy(bmSelectedCountries = emptySet()) }
    }

    private fun loadSavedBmCountries(): Set<Int> {
        val prefs = getApplication<Application>().getSharedPreferences("hamdmr_bm", android.content.Context.MODE_PRIVATE)
        val str = prefs.getString("selected_countries", "") ?: ""
        return if (str.isEmpty()) emptySet()
        else str.split(",").mapNotNull { it.trim().toIntOrNull() }.toSet()
    }

    private fun saveBmCountries(countries: Set<Int>) {
        val prefs = getApplication<Application>().getSharedPreferences("hamdmr_bm", android.content.Context.MODE_PRIVATE)
        prefs.edit().putString("selected_countries", countries.joinToString(",")).apply()
    }

    private fun loadBmCountryOptions() {
        _ui.update { it.copy(bmLoading = true) }
        viewModelScope.launch {
            val map = BmRepository.fetchStaticTalkgroups()
            val options = map.entries.map { it.key to it.value }.sortedBy { it.first }
            _ui.update { it.copy(bmCountryOptions = options, bmLoading = false) }
        }
    }

    /** 根据通话组 ID 严格归属国家/地区（TG 前 3 位 = MCC） */
    fun countryPrefixOfTalkgroup(tgId: Int, options: List<Pair<Int, String>>): Int {
        val s = tgId.toString()
        if (s.length < 3) return 0
        val mcc = s.substring(0, 3).toIntOrNull() ?: return 0
        return if (options.any { it.first == mcc }) mcc else 0
    }

    /** 活跃通话组按当前 Show 选中的国家筛选；空集合表示全部 */
    fun filteredActiveTalkgroups(): List<Talkgroup> {
        val state = _ui.value
        val selected = state.bmSelectedCountries
        val options = state.bmCountryOptions
        // 活跃通话组列表：实时监听到的组 + 已知通话组库里活跃的
        val activeSet = state.bmActiveIds
        val candidates = state.bmTalkgroups + state.talkgroups
        val distinct = candidates.distinctBy { it.id }
        val filtered = if (selected.isEmpty()) {
            distinct.filter { it.id in activeSet }
        } else {
            distinct.filter {
                it.id in activeSet && countryPrefixOfTalkgroup(it.id, options) in selected
            }
        }
        // 活跃优先排序：实时监听的排前，其余按 ID
        return filtered.sortedByDescending { it.id in activeSet }.sortedBy { it.id }
    }

    /** Show 下拉：当前有活跃通话组的国家/地区 + 该国家通话组数量 */
    fun activeCountryOptions(): List<Triple<Int, String, Int>> {
        val state = _ui.value
        val options = state.bmCountryOptions
        val activeSet = state.bmActiveIds
        if (activeSet.isEmpty() || options.isEmpty()) return emptyList()
        val counts = mutableMapOf<Int, Int>()
        for (tgId in activeSet) {
            val p = countryPrefixOfTalkgroup(tgId, options)
            if (p != 0) counts[p] = (counts[p] ?: 0) + 1
        }
        return options.filter { it.first in counts }
            .map { Triple(it.first, it.second, counts[it.first] ?: 0) }
    }

    /** 多选切换国家/地区 */
    fun toggleBmCountry(prefix: Int) {
        _ui.update {
            val set = it.bmSelectedCountries
            it.copy(
                bmSelectedCountries = if (prefix in set) set - prefix else set + prefix
            )
        }
    }

    fun enterBmTalkgroup(tg: Talkgroup) {
        closeBmPanel()
        selectTalkgroup(tg)
    }

    fun toggleFavoriteScan() {
        if (_ui.value.scanningFavorites) {
            stopFavoriteScan(silent = false)
            return
        }
        val state = _ui.value
        if (state.linkState != LinkState.READY) {
            emit("请先连接服务器后再扫描收藏的通话组")
            return
        }
        val targets = scanTalkgroups(state)
        if (targets.isEmpty()) {
            emit("请先在通话组列表中为要扫描的通话组添加扫描图标")
            return
        }
        _ui.update { it.copy(scanningFavorites = true) }
        // 开启扫描时立即结束当前正在接收的语音，马上切到第一个扫描通话组
        if (_ui.value.activeCall?.direction == CallDirection.RX) {
            synchronized(callLock) { finishRxCallLocked() }
        }
        emit("开始扫描已标记的通话组（${targets.size} 个）")
        scanJob?.cancel()
        scanJob = viewModelScope.launch {
            var index = 0
            while (isActive && _ui.value.scanningFavorites) {
                val list = scanTalkgroups(_ui.value)
                if (list.isEmpty() || _ui.value.linkState != LinkState.READY) break
                if (_ui.value.activeCall != null) {
                    // 收到通联时暂停切换，通话结束后继续扫描
                    delay(500)
                    continue
                }
                val tg = list[index % list.size]
                index++
                applyTalkgroup(tg, announce = false)
                val dwellMs = _ui.value.settings.scanDwellSeconds.coerceIn(2, 30) * 1000L
                var dwell = 0L
                while (isActive && _ui.value.scanningFavorites && dwell < dwellMs) {
                    delay(250)
                    dwell += 250
                    if (_ui.value.activeCall != null) break
                }
            }
            _ui.update { it.copy(scanningFavorites = false) }
        }
    }

    fun setAprsEnabled(enabled: Boolean) {
        val updated = _ui.value.settings.copy(aprsEnabled = enabled)
        store.saveSettings(updated)
        _ui.update { it.copy(settings = updated) }
        emit(if (enabled) "已开启语音发射时发送 APRS 信标" else "已关闭语音发射时发送 APRS 信标")
    }

    fun setAprsSource(source: String) {
        val normalized = if (source == "grid") "grid" else "gps"
        val updated = _ui.value.settings.copy(aprsSource = normalized)
        store.saveSettings(updated)
        _ui.update { it.copy(settings = updated) }
    }

    fun setAprsGrid(grid: String) {
        val clean = grid.trim().uppercase().filter { it.isLetterOrDigit() }.take(8)
        val updated = _ui.value.settings.copy(aprsGrid = clean)
        store.saveSettings(updated)
        _ui.update { it.copy(settings = updated) }
    }

    fun setAprsComment(comment: String) {
        val clean = comment.take(43)
        val updated = _ui.value.settings.copy(aprsComment = clean)
        store.saveSettings(updated)
        _ui.update { it.copy(settings = updated) }
    }

    fun sendAprsBeacon() {
        val state = _ui.value
        if (state.linkState != LinkState.READY && !aprsIsClient.isConnected) {
            emit("请先连接服务器后再发送 APRS 信标")
            return
        }
        viewModelScope.launch(Dispatchers.IO) {
            val settings = _ui.value.settings
            val location = resolveAprsLocation()
            if (location == null) {
                emit(
                    if (settings.aprsSource == "grid")
                        "无法获取位置：请填写有效网格（如 PL09mu），或开启定位权限使用 GPS"
                    else
                        "无法获取 GPS 定位，请检查定位权限，或改用网格定位"
                )
                return@launch
            }
            val current = _ui.value
            val call = aprsBeaconCallsign()
            if (call.isBlank()) {
                emit("未获取到呼号：请在 APRS 设置中填写 APRS-IS 呼号")
                return@launch
            }
            // 信标注释附带当前收听的通话组状态
            val packet = Aprs.positionPacket(call, location.latitude, location.longitude, beaconComment(current))
            val active = current.activeCall

            // APRS-IS 已登录：直接通过 APRS-IS 发送
            if (aprsIsClient.isConnected) {
                if (aprsIsClient.sendLine(packet)) {
                    _ui.update { it.copy(aprsLastBeacon = packet) }
                    emit("APRS 信标已发送")
                } else {
                    // 连接已失效：暂存信标，由自动重连在恢复后补发
                    pendingAprsBeacon = packet
                    _ui.update { it.copy(aprsLastBeacon = packet) }
                    emit("APRS 信标发送失败，请稍后重试")
                }
                return@launch
            }

            var sent = false
            if (current.linkState == LinkState.READY) {
                if (active?.direction == CallDirection.RX) {
                    emit("对方正在发言，请稍候再发送 APRS 信标")
                    return@launch
                } else if (active?.direction == CallDirection.TX) {
                    client.sendGpsLocation(location.latitude, location.longitude)
                    sent = true
                } else {
                    val aprsTgId = if (settings.isCustomHomebrew) {
                        _ui.value.displayedTalkgroupId
                    } else {
                        settings.talkgroupId
                    }
                    if (!client.startVoice(aprsTgId, settings.dmrId)) {
                        emit("发送 APRS 信标失败，请检查连接")
                        return@launch
                    }
                    repeat(2) {
                        client.sendGpsLocation(location.latitude, location.longitude)
                        delay(250L)
                    }
                    delay(200L)
                    client.endVoice()
                    sent = true
                }
            }
            _ui.update { it.copy(aprsLastBeacon = packet) }
            emit(if (sent) "APRS 信标已发送" else "APRS 信标发送失败，请检查连接")
        }
    }

    fun connectAprsIs(silent: Boolean = false) {
        val settings = _ui.value.settings
        // APRS-IS 呼号留空时自动使用配置里的本机呼号
        var call = settings.aprsIsCallsign.trim()
        if (call.isEmpty()) {
            val own = settings.callsign.trim().uppercase().filter { it.isLetterOrDigit() || it == '-' }
            if (own.isNotEmpty()) {
                setAprsIsCallsign(own)
                call = own
            }
        }
        if (call.isEmpty()) {
            if (!silent) emit("请先填写 APRS-IS 呼号")
            return
        }
        val port = settings.aprsIsPort.coerceIn(1, 65535)
        val pass = settings.aprsIsPasscode.trim().ifBlank { Aprs.passcode(call).toString() }
        if (!silent && settings.aprsIsPasscode.isBlank()) {
            setAprsIsPasscode(pass)
        }
        aprsIsClient.connect(
            host = settings.aprsIsHost.trim().ifBlank { "rotate.aprs2.net" },
            port = port,
            callsign = call,
            passcode = pass,
            filter = settings.aprsIsFilter,
            version = com.hamdmr.app.BuildConfig.VERSION_NAME
        )
    }

    fun disconnectAprsIs() {
        aprsIsClient.disconnect(silent = false)
    }

    fun setAprsIsHost(host: String) {
        val updated = _ui.value.settings.copy(aprsIsHost = host.trim())
        store.saveSettings(updated)
        _ui.update { it.copy(settings = updated) }
    }

    fun setAprsIsPort(port: Int) {
        val updated = _ui.value.settings.copy(aprsIsPort = port.coerceIn(1, 65535))
        store.saveSettings(updated)
        _ui.update { it.copy(settings = updated) }
    }

    fun setAprsIsCallsign(call: String) {
        val clean = call.trim().uppercase().filter { it.isLetterOrDigit() || it == '-' }.take(12)
        val updated = _ui.value.settings.copy(aprsIsCallsign = clean)
        store.saveSettings(updated)
        _ui.update { it.copy(settings = updated) }
    }

    fun setAprsIsPasscode(pass: String) {
        val clean = pass.trim().filter { it.isDigit() || it == '-' }.take(6)
        val updated = _ui.value.settings.copy(aprsIsPasscode = clean)
        store.saveSettings(updated)
        _ui.update { it.copy(settings = updated) }
    }

    fun setAprsIsFilter(filter: String) {
        val updated = _ui.value.settings.copy(aprsIsFilter = filter.take(120))
        store.saveSettings(updated)
        _ui.update { it.copy(settings = updated) }
    }

    fun setAprsIsAutoConnect(enabled: Boolean) {
        val updated = _ui.value.settings.copy(aprsIsAutoConnect = enabled)
        store.saveSettings(updated)
        _ui.update { it.copy(settings = updated) }
        emit(if (enabled) "已开启：启动软件自动登录 APRS-IS" else "已关闭自动登录 APRS-IS")
    }

    /** 自动发送 APRS 信标的开关与间隔（0 分钟表示不自动发送） */
    fun setAprsBeaconAuto(enabled: Boolean) {
        val updated = _ui.value.settings.copy(aprsBeaconAuto = enabled)
        store.saveSettings(updated)
        _ui.update { it.copy(settings = updated) }
        restartAprsAutoBeacon()
        emit(if (enabled) "已开启定时发送 APRS 信标" else "已关闭定时发送 APRS 信标")
    }

    fun setAprsBeaconInterval(minutes: Int) {
        val updated = _ui.value.settings.copy(aprsBeaconInterval = minutes.coerceIn(0, 30))
        store.saveSettings(updated)
        _ui.update { it.copy(settings = updated) }
        restartAprsAutoBeacon()
    }

    private fun restartAprsAutoBeacon() {
        aprsAutoJob?.cancel()
        aprsAutoJob = null
        val settings = _ui.value.settings
        val minutes = settings.aprsBeaconInterval
        if (!settings.aprsBeaconAuto || minutes !in 1..30) return
        aprsAutoJob = viewModelScope.launch {
            while (isActive) {
                delay(minutes * 60_000L)
                if (!_ui.value.settings.aprsBeaconAuto) break
                sendAprsBeacon()
            }
        }
    }

    fun ensureOwnGps() {
        val ownId = _ui.value.settings.dmrId
        val cached = gpsLocation ?: _ui.value.ownGps ?: locations[ownId]?.takeIf { it.fromGps }
        if (cached != null) {
            if (gpsLocation == null) gpsLocation = cached
            if (_ui.value.ownGps == null) {
                _ui.update { it.copy(ownGps = cached) }
            }
            return
        }
        // 通联期间若本机尚无 GPS 缓存，读取一次本机定位用于计算距离和方位角
        if (ownGpsJob?.isActive == true) return
        ownGpsJob = viewModelScope.launch {
            val located = runCatching { gpsLocate() }.getOrNull() ?: return@launch
            applyOwnGps(located)
        }
    }

    fun setScanDwellSeconds(seconds: Int) {
        val clamped = seconds.coerceIn(2, 30)
        val updated = _ui.value.settings.copy(scanDwellSeconds = clamped)
        store.saveSettings(updated)
        _ui.update { it.copy(settings = updated) }
        emit("扫描保持时间已设置为 ${clamped} 秒")
    }

    fun toggleScanTalkgroup(tgId: Int) {
        val current = _ui.value.settings
        val isMarked = tgId in current.scanTalkgroupIds
        val updatedIds = if (isMarked) {
            current.scanTalkgroupIds.filterNot { it == tgId }
        } else {
            current.scanTalkgroupIds + tgId
        }
        val updated = current.copy(scanTalkgroupIds = updatedIds)
        store.saveSettings(updated)
        _ui.update { it.copy(settings = updated) }
        emit(if (isMarked) "已取消扫描 TG $tgId" else "已添加扫描 TG $tgId")
    }

    private fun scanTalkgroups(state: UiState): List<Talkgroup> {
        val ids = state.settings.scanTalkgroupIds.distinct()
        if (ids.isEmpty()) return emptyList()
        val visibleIds = state.visibleTalkgroups.mapTo(HashSet()) { it.id }
        val known = state.talkgroups.associateBy { it.id }
        return ids.filter { it in visibleIds }.map { id -> known[id] ?: Talkgroup(id, "TG $id") }
    }

    private fun stopFavoriteScan(silent: Boolean) {
        val wasScanning = _ui.value.scanningFavorites
        scanJob?.cancel()
        scanJob = null
        if (wasScanning) {
            _ui.update { it.copy(scanningFavorites = false) }
            if (!silent) emit("已停止扫描收藏的通话组")
        }
    }

    fun addCustomTalkgroup(id: Int, rawName: String): Boolean {
        if (id <= 0 || id > 0xFFFFFF) {
            emit("请输入有效的通话组编号（1–16777215）")
            return false
        }
        val state = _ui.value
        val name = rawName.trim().ifBlank { id.toString() }
        if (state.settings.isCustomHomebrew) {
            // 自定义服务器：写入该服务器独立的通话组列表
            val currentList = state.visibleTalkgroups
            if (currentList.any { it.id == id }) {
                emit("TG $id 已存在，无需重复添加")
                return false
            }
            val tg = Talkgroup(id, name)
            val updated = state.settings.copy(
                serverTalkgroups = state.settings.serverTalkgroups +
                    (state.settings.masterId to (currentList + tg))
            )
            store.saveSettings(updated)
            _ui.update { it.copy(settings = updated) }
            emit("已添加通话组：TG $id $name")
            return true
        }
        val duplicateTargets = state.talkgroups
        if (duplicateTargets.any { it.id == id }) {
            emit("TG $id 已存在，无需重复添加")
            return false
        }
        val tg = Talkgroup(id, name)
        val updated = state.settings.copy(
            customTalkgroups = state.settings.customTalkgroups.filterNot { it.id == id } + tg
        )
        store.saveSettings(updated)
        _ui.update { it.copy(settings = updated, talkgroups = state.talkgroups + tg) }
        emit("已添加自定义通话组：TG $id $name")
        return true
    }

    fun updateCustomTalkgroup(oldId: Int, newId: Int, rawName: String): Boolean {
        if (newId <= 0 || newId > 0xFFFFFF) {
            emit("请输入有效的通话组编号（1–16777215）")
            return false
        }
        val state = _ui.value
        val name = rawName.trim().ifBlank { newId.toString() }
        if (state.settings.isCustomHomebrew) {
            // 自定义服务器：在该服务器独立的通话组列表内修改
            val currentList = state.visibleTalkgroups
            if (currentList.none { it.id == oldId }) {
                emit("未找到该通话组")
                return false
            }
            if (newId != oldId && currentList.any { it.id == newId }) {
                emit("TG $newId 已存在")
                return false
            }
            val newList = currentList.map { if (it.id == oldId) Talkgroup(newId, name) else it }
            val wasSelected = state.settings.talkgroupId == oldId
            val updated = state.settings.copy(
                serverTalkgroups = state.settings.serverTalkgroups +
                    (state.settings.masterId to newList),
                favoriteTalkgroupIds = state.settings.favoriteTalkgroupIds
                    .map { if (it == oldId) newId else it }.distinct(),
                scanTalkgroupIds = state.settings.scanTalkgroupIds
                    .map { if (it == oldId) newId else it }.distinct(),
                talkgroupId = if (wasSelected) newId else state.settings.talkgroupId,
                talkgroupName = if (wasSelected) name else state.settings.talkgroupName
            )
            store.saveSettings(updated)
            _ui.update { it.copy(settings = updated) }
            if (wasSelected && newId != oldId) {
                synchronized(callLock) { finishRxCallLocked() }
                if (state.linkState == LinkState.READY) client.changeTalkgroup(newId)
            }
            emit("已修改通话组：TG $newId $name")
            return true
        }
        val target = state.settings.customTalkgroups.firstOrNull { it.id == oldId }
        if (target == null) {
            emit("只能修改自定义通话组")
            return false
        }
        val duplicateTargets = state.talkgroups
        if (newId != oldId && duplicateTargets.any { it.id == newId }) {
            emit("TG $newId 已存在")
            return false
        }
        val updatedTg = Talkgroup(newId, name)
        val updatedCustom = state.settings.customTalkgroups.map {
            if (it.id == oldId) updatedTg else it
        }
        val updatedTalkgroups = state.talkgroups.map {
            if (it.id == oldId) updatedTg else it
        }
        val updatedFavorites = state.settings.favoriteTalkgroupIds
            .map { if (it == oldId) newId else it }
            .distinct()
        val updatedScans = state.settings.scanTalkgroupIds
            .map { if (it == oldId) newId else it }
            .distinct()
        val wasSelected = state.settings.talkgroupId == oldId
        var updatedSettings = state.settings.copy(
            customTalkgroups = updatedCustom,
            favoriteTalkgroupIds = updatedFavorites,
            scanTalkgroupIds = updatedScans,
            talkgroupId = if (wasSelected) newId else state.settings.talkgroupId,
            talkgroupName = if (wasSelected) name else state.settings.talkgroupName
        )
        store.saveSettings(updatedSettings)
        _ui.update { it.copy(settings = updatedSettings, talkgroups = updatedTalkgroups) }
        if (wasSelected && newId != oldId) {
            synchronized(callLock) { finishRxCallLocked() }
            if (state.linkState == LinkState.READY) client.changeTalkgroup(newId)
        }
        emit("已修改通话组：TG $newId $name")
        return true
    }

    fun removeCustomTalkgroup(tgId: Int): Boolean {
        val state = _ui.value
        if (state.settings.isCustomHomebrew) {
            // 自定义服务器：从该服务器独立的通话组列表中删除
            val currentList = state.visibleTalkgroups
            val target = currentList.firstOrNull { it.id == tgId }
            if (target == null) {
                emit("未找到该通话组")
                return false
            }
            val newList = currentList.filterNot { it.id == tgId }
            var updatedSettings = state.settings.copy(
                serverTalkgroups = state.settings.serverTalkgroups +
                    (state.settings.masterId to newList),
                favoriteTalkgroupIds = state.settings.favoriteTalkgroupIds.filterNot { it == tgId },
                scanTalkgroupIds = state.settings.scanTalkgroupIds.filterNot { it == tgId }
            )
            var switched: Talkgroup? = null
            if (state.settings.talkgroupId == tgId) {
                val fallback = newList.firstOrNull { it.id == 91 }
                    ?: newList.firstOrNull { it.id == 460 }
                    ?: newList.firstOrNull()
                if (fallback != null) {
                    updatedSettings = updatedSettings.copy(
                        talkgroupId = fallback.id,
                        talkgroupName = fallback.name
                    )
                    switched = fallback
                }
            }
            store.saveSettings(updatedSettings)
            _ui.update { it.copy(settings = updatedSettings) }
            if (switched != null) {
                synchronized(callLock) { finishRxCallLocked() }
                if (state.linkState == LinkState.READY) {
                    client.changeTalkgroup(switched.id)
                }
            }
            emit(
                "已删除通话组：TG $tgId ${target.name}" +
                    if (switched != null) "，已切换到 TG ${switched.id} ${switched.name}" else ""
            )
            return true
        }
        val target = state.settings.customTalkgroups.firstOrNull { it.id == tgId }
        if (target == null) {
            emit("只能删除自定义通话组")
            return false
        }
        val remainingCustom = state.settings.customTalkgroups.filterNot { it.id == tgId }
        val remainingTalkgroups = state.talkgroups.filterNot { it.id == tgId }
        val fallbackPool = remainingTalkgroups
        var updatedSettings = state.settings.copy(
            customTalkgroups = remainingCustom,
            favoriteTalkgroupIds = state.settings.favoriteTalkgroupIds.filterNot { it == tgId },
            scanTalkgroupIds = state.settings.scanTalkgroupIds.filterNot { it == tgId }
        )
        var switched: Talkgroup? = null
        if (state.settings.talkgroupId == tgId) {
            val fallback = fallbackPool.firstOrNull { it.id == 91 }
                ?: fallbackPool.firstOrNull { it.id == 460 }
                ?: fallbackPool.firstOrNull()
            if (fallback != null) {
                updatedSettings = updatedSettings.copy(
                    talkgroupId = fallback.id,
                    talkgroupName = fallback.name
                )
                switched = fallback
            }
        }
        store.saveSettings(updatedSettings)
        _ui.update { it.copy(settings = updatedSettings, talkgroups = remainingTalkgroups) }
        if (switched != null) {
            synchronized(callLock) { finishRxCallLocked() }
            if (state.linkState == LinkState.READY) {
                client.changeTalkgroup(switched.id)
            }
        }
        emit(
            "已删除自定义通话组：TG $tgId ${target.name}" +
                if (switched != null) "，已切换到 TG ${switched.id} ${switched.name}" else ""
        )
        return true
    }

    private fun mergeTalkgroups(official: List<Talkgroup>, custom: List<Talkgroup>): List<Talkgroup> {
        if (custom.isEmpty()) return official
        val ids = official.mapTo(HashSet()) { it.id }
        return official + custom.filter { it.id !in ids }
    }

    fun toggleFavoriteTalkgroup(tgId: Int) {
        val current = _ui.value.settings
        val isFavorite = tgId in current.favoriteTalkgroupIds
        val updatedIds = if (isFavorite) {
            current.favoriteTalkgroupIds.filterNot { it == tgId }
        } else {
            current.favoriteTalkgroupIds + tgId
        }
        val updated = current.copy(favoriteTalkgroupIds = updatedIds)
        store.saveSettings(updated)
        _ui.update { it.copy(settings = updated) }
        emit(if (isFavorite) "已取消收藏 TG $tgId" else "已收藏 TG $tgId")
    }

    fun toggleLogField(field: String, visible: Boolean) {
        if (field !in LOG_FIELD_ORDER) return
        val current = _ui.value.settings.logFields.filter { it in LOG_FIELD_ORDER }.distinct()
        val next = if (visible) {
            if (field in current) current else current + field
        } else {
            current.filterNot { it == field }
        }
        if (next.isEmpty()) return
        val updated = _ui.value.settings.copy(logFields = next)
        store.saveSettings(updated)
        _ui.update { it.copy(settings = updated) }
    }

    fun moveLogField(field: String, up: Boolean) {
        val current = _ui.value.settings.logFields.filter { it in LOG_FIELD_ORDER }.distinct()
        val index = current.indexOf(field)
        if (index < 0) return
        val target = if (up) index - 1 else index + 1
        if (target !in current.indices) return
        val reordered = current.toMutableList().apply {
            val item = removeAt(index)
            add(target, item)
        }
        val updated = _ui.value.settings.copy(logFields = reordered)
        store.saveSettings(updated)
        _ui.update { it.copy(settings = updated) }
    }

    fun updateGains(
        micGain: Float,
        rxGain: Float,
        micAutoGain: Boolean = _ui.value.settings.micAutoGain,
        rxAutoGain: Boolean = _ui.value.settings.rxAutoGain
    ) {
        val micRange = MIN_GAIN..MAX_GAIN
        val rxRange = MIN_GAIN..MAX_GAIN
        val updated = _ui.value.settings.copy(
            micGain = micGain.coerceIn(micRange.start, micRange.endInclusive),
            rxGain = rxGain.coerceIn(rxRange.start, rxRange.endInclusive),
            micAutoGain = micAutoGain,
            rxAutoGain = rxAutoGain,
            autoGain = rxAutoGain
        )
        store.saveSettings(updated)
        _ui.update { it.copy(settings = updated) }
    }

    fun setTailToneEnabled(enabled: Boolean) {
        val updated = _ui.value.settings.copy(tailToneEnabled = enabled)
        store.saveSettings(updated)
        _ui.update { it.copy(settings = updated) }
    }

    fun setTailToneType(type: String) {
        if (type != "CUSTOM" && TailTones.options.none { it.first == type }) return
        if (type == "CUSTOM" && _ui.value.settings.tailToneCustomPath.isBlank()) return
        val updated = _ui.value.settings.copy(tailToneType = type)
        store.saveSettings(updated)
        _ui.update { it.copy(settings = updated) }
    }

    /** 选中列表中的某个自定义尾音 */
    fun setTailToneCustomSelected(path: String) {
        val current = _ui.value.settings
        if (current.tailToneCustomAudios.none { it.path == path }) return
        val updated = current.copy(tailToneType = "CUSTOM", tailToneCustomPath = path)
        store.saveSettings(updated)
        _ui.update { it.copy(settings = updated) }
    }

    /** 导入用户选择的音频文件到自定义尾音列表（复制到应用内部存储，避免授权失效） */
    fun importTailToneCustom(uri: Uri) {
        viewModelScope.launch(Dispatchers.IO) {
            val app = getApplication<Application>()
            val dir = java.io.File(app.filesDir, "tail_tone_custom").apply { mkdirs() }
            val name = resolveAudioDisplayName(app, uri).ifBlank { "自定义音频" }
            val suffix = if (name.contains('.')) name.substringAfterLast('.', "") else ""
            val target = java.io.File(
                dir,
                "tail_${System.currentTimeMillis()}" + (if (suffix.isNotBlank()) ".$suffix" else "")
            )
            val copied = runCatching {
                app.contentResolver.openInputStream(uri)?.use { input ->
                    target.outputStream().use { output -> input.copyTo(output) }
                } ?: error("无法读取所选文件")
                true
            }.getOrElse { false }
            if (!copied) {
                launchEmit("导入音频失败，请重试或更换文件")
                return@launch
            }
            TailTones.clearCache()
            val updated = _ui.value.settings.copy(
                tailToneType = "CUSTOM",
                tailToneCustomPath = target.absolutePath,
                tailToneCustomAudios = _ui.value.settings.tailToneCustomAudios +
                    com.hamdmr.app.data.TailToneAudio(name, target.absolutePath)
            )
            store.saveSettings(updated)
            _ui.update { it.copy(settings = updated) }
            launchEmit("已添加自定义尾音：$name")
        }
    }

    /** 删除列表中的自定义尾音；若删除的是当前选中项则回落到公鸡叫声 */
    fun deleteTailToneCustom(path: String) {
        viewModelScope.launch(Dispatchers.IO) {
            val current = _ui.value.settings
            val removed = current.tailToneCustomAudios.firstOrNull { it.path == path } ?: return@launch
            runCatching { java.io.File(path).delete() }
            TailTones.clearCache()
            val isSelected = current.tailToneCustomPath == path
            val updated = current.copy(
                tailToneCustomAudios = current.tailToneCustomAudios.filterNot { it.path == path },
                tailToneCustomPath = if (isSelected) "" else current.tailToneCustomPath,
                tailToneType = if (isSelected) "ROOSTER" else current.tailToneType
            )
            store.saveSettings(updated)
            _ui.update { it.copy(settings = updated) }
            launchEmit("已删除自定义尾音：${removed.name}")
        }
    }

    /** 设置尾音音量百分比（50–200） */
    fun setTailToneVolume(percent: Int) {
        val volume = percent.coerceIn(50, 200)
        val updated = _ui.value.settings.copy(tailToneVolume = volume)
        store.saveSettings(updated)
        _ui.update { it.copy(settings = updated) }
    }

    private fun resolveAudioDisplayName(app: Application, uri: Uri): String {
        runCatching {
            app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
                ?.use { cursor ->
                    if (cursor.moveToFirst()) {
                        val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
                        if (index >= 0) {
                            val value = cursor.getString(index)
                            if (!value.isNullOrBlank()) return value
                        }
                    }
                }
        }
        return "自定义音频"
    }

    fun setTailToneSeconds(seconds: Int) {
        val updated = _ui.value.settings.copy(tailToneSeconds = seconds.coerceIn(1, 5))
        store.saveSettings(updated)
        _ui.update { it.copy(settings = updated) }
    }

    fun setNoiseReduction(enabled: Boolean) {
        val updated = _ui.value.settings.copy(noiseReduction = enabled)
        store.saveSettings(updated)
        _ui.update { it.copy(settings = updated) }
    }

    private fun refreshOwnCallsignFromLocalData() {
        val dmrId = _ui.value.settings.dmrId
        if (dmrId <= 0) return
        viewModelScope.launch {
            val local = withContext(Dispatchers.IO) {
                runCatching { repository.lookupUserFromLocalCsv(localDmrUsersFile(), dmrId) }.getOrNull()
            }
            if (local == null || local.callsign.isBlank()) return@launch
            rememberPlace(dmrId, local)
            cacheAndApplyCallsign(dmrId, local.callsign, local.country, local.name)
            _ui.update { state ->
                if (state.settings.dmrId == dmrId) {
                    state.copy(
                        ownLookupState = LookupState.FOUND,
                        ownCallsign = state.settings.callsign.ifBlank { local.callsign }
                    )
                } else {
                    state
                }
            }
        }
    }

    fun lookupDmrId(dmrId: Int, announce: Boolean = true, force: Boolean = false) {
        ownLookupJob?.cancel()
        if (dmrId <= 0) {
            _ui.update { it.copy(ownLookupState = LookupState.IDLE, ownCallsign = "") }
            return
        }
        ownLookupJob = viewModelScope.launch {
            val local = if (force) null else cachedUser(dmrId)
            if (local != null) {
                applyResolvedCallsign(dmrId, local.callsign, local.country, local.name)
                _ui.update {
                    it.copy(
                        ownLookupState = LookupState.FOUND,
                        ownCallsign = if (it.settings.dmrId == dmrId) {
                            it.settings.callsign.ifBlank { local.callsign }
                        } else {
                            it.ownCallsign
                        }
                    )
                }
                if (local.country.isNotBlank() && local.name.isNotBlank()) {
                    if (announce) emit("已从本地读取呼号：${local.callsign}")
                    return@launch
                }
            }
            _ui.update {
                it.copy(
                    ownLookupState = LookupState.LOADING,
                    ownCallsign = it.settings.callsign.ifBlank { local?.callsign ?: callsigns[dmrId] ?: "" }
                )
            }
            try {
                val user = lookupUserPreferLocal(dmrId)
                if (user != null) {
                    rememberPlace(dmrId, user)
                    cacheAndApplyCallsign(dmrId, user.callsign, user.country, user.name)
                    _ui.update {
                        it.copy(
                            ownLookupState = LookupState.FOUND,
                            ownCallsign = if (it.settings.dmrId == dmrId) {
                                it.settings.callsign.ifBlank { user.callsign }
                            } else {
                                it.ownCallsign
                            }
                        )
                    }
                    if (announce) emit("RadioID 验证成功：${user.callsign}")
                } else if (local != null) {
                    _ui.update {
                        it.copy(
                            ownLookupState = LookupState.FOUND,
                            ownCallsign = if (it.settings.dmrId == dmrId) {
                                it.settings.callsign.ifBlank { local.callsign }
                            } else {
                                it.ownCallsign
                            }
                        )
                    }
                    if (announce) emit("已从本地读取呼号：${local.callsign}")
                } else {
                    _ui.update {
                        it.copy(
                            ownLookupState = LookupState.NOT_FOUND,
                            ownCallsign = if (it.settings.dmrId == dmrId) it.settings.callsign else it.ownCallsign
                        )
                    }
                    if (announce) emit("RadioID 未查询到 DMR ID $dmrId")
                }
            } catch (c: CancellationException) {
                throw c
            } catch (t: Throwable) {
                if (local != null) {
                    _ui.update {
                        it.copy(
                            ownLookupState = LookupState.FOUND,
                            ownCallsign = if (it.settings.dmrId == dmrId) {
                                it.settings.callsign.ifBlank { local.callsign }
                            } else {
                                it.ownCallsign
                            }
                        )
                    }
                    if (announce) emit("已从本地读取呼号：${local.callsign}")
                } else {
                    _ui.update { it.copy(ownLookupState = LookupState.ERROR) }
                    if (announce) emit("RadioID 查询失败：${t.message ?: "网络错误"}")
                }
            }
        }
    }

    fun refreshOfficialData(manual: Boolean = false) {
        if (_ui.value.dataRefreshing) return
        _ui.update { it.copy(dataRefreshing = true) }
        viewModelScope.launch {
            val mastersDeferred = async { runCatching { repository.fetchMasters() } }
            val talkgroupsDeferred = async { runCatching { repository.fetchTalkgroups() } }
            val mastersResult = mastersDeferred.await()
            val talkgroupsResult = talkgroupsDeferred.await()
            val freshMasters = mastersResult.getOrNull()?.takeIf { it.isNotEmpty() }
            val freshTalkgroups = talkgroupsResult.getOrNull()?.takeIf { it.isNotEmpty() }
            val now = System.currentTimeMillis()
            _ui.update { state ->
                val updatedSettings = state.settings.copy(
                    lastMastersUpdateAt = if (freshMasters != null) now else state.settings.lastMastersUpdateAt,
                    lastTalkgroupsUpdateAt = if (freshTalkgroups != null) now else state.settings.lastTalkgroupsUpdateAt
                )
                state.copy(
                    masters = freshMasters ?: state.masters,
                    talkgroups = freshTalkgroups?.let { mergeTalkgroups(it, state.settings.customTalkgroups) }
                        ?: state.talkgroups,
                    dataRefreshing = false,
                    settings = updatedSettings
                )
            }
            if (freshMasters != null || freshTalkgroups != null) store.saveSettings(_ui.value.settings)
            if (freshMasters != null) store.saveMastersCache(freshMasters)
            if (freshTalkgroups != null) store.saveTalkgroupsCache(freshTalkgroups)
            reconcileSelections(_ui.value.masters, _ui.value.talkgroups)
            if (freshMasters == null || freshTalkgroups == null) {
                if (manual) emit("官方数据刷新失败，继续使用本地缓存")
            } else if (manual) {
                emit("已更新官方数据并保存到本地：${freshMasters.size} 台主服务器、${freshTalkgroups.size} 个通话组")
            }
            if (freshMasters != null || freshTalkgroups != null) resolvePendingLogCallsigns()
        }
    }

    private fun persistLocations() {
        val snapshot = HashMap(locations)
        synchronized(callsignLock) { store.saveLocations(snapshot) }
        val bytes = store.mapCacheBytes()
        _ui.update { it.copy(mapCacheCount = snapshot.size, mapCacheBytes = bytes) }
    }

    private fun normalizeCallsign(call: String): String =
        call.trim().uppercase(java.util.Locale.ROOT).substringBefore('-')

    private fun findDmrIdForCallsign(baseCall: String): Int {
        if (baseCall.isEmpty()) return 0
        val ownId = _ui.value.settings.dmrId
        val ownCall = _ui.value.ownCallsign.ifBlank { callsigns[ownId].orEmpty() }
        if (ownId > 0 && normalizeCallsign(ownCall) == baseCall) return ownId
        _ui.value.activeCall?.let { call ->
            if (call.callsign.isNotBlank() && normalizeCallsign(call.callsign) == baseCall) return call.dmrId
        }
        callsigns.entries.firstOrNull { normalizeCallsign(it.value) == baseCall }?.let { return it.key }
        _ui.value.callLog.firstOrNull {
            it.callsign.isNotBlank() && normalizeCallsign(it.callsign) == baseCall
        }?.let { return it.dmrId }
        return 0
    }

    private fun aprsLocationFor(dmrId: Int): GeoLocation? {
        // 优先级：GPS > APRS > DMR ID，已有 GPS / APRS 精确定位时直接复用
        locations[dmrId]?.takeIf { it.fromGps || it.fromAprs }?.let { return it }
        val candidates = listOfNotNull(
            _ui.value.activeCall?.takeIf { it.dmrId == dmrId }?.callsign,
            callsigns[dmrId],
            _ui.value.callLog.firstOrNull { it.dmrId == dmrId }?.callsign
        )
        for (raw in candidates) {
            val base = normalizeCallsign(raw)
            if (base.isEmpty()) continue
            val pos = aprsPositions[base] ?: continue
            val loc = pos.copy(dmrId = dmrId)
            locations[dmrId] = loc
            persistLocations()
            return loc
        }
        return null
    }

    private fun handleAprsPosition(callsign: String, latitude: Double, longitude: Double) {
        if (!latitude.isFinite() || !longitude.isFinite()) return
        val base = normalizeCallsign(callsign)
        if (base.isEmpty()) return
        val baseLoc = GeoLocation(0, latitude, longitude, "APRS 定位", fromAprs = true)
        if (aprsPositions.size > 500) aprsPositions.clear()
        aprsPositions[base] = baseLoc
        val dmrId = findDmrIdForCallsign(base)
        // 本机位置优先使用本机 GPS，忽略 APRS-IS 回传的自身信标
        if (dmrId <= 0 || dmrId == _ui.value.settings.dmrId) return
        // 地图定位优先级：GPS 信息优先于 APRS 信息，不覆盖已有 GPS 定位
        if (locations[dmrId]?.fromGps == true) return
        val loc = baseLoc.copy(dmrId = dmrId)
        locations[dmrId] = loc
        persistLocations()
        if (mapTargetId == dmrId) {
            mapJob?.cancel()
            _ui.update { it.copy(mapLocation = loc, mapLoading = false) }
        }
    }

    fun requestLocation(dmrId: Int) {
        if (dmrId <= 0) {
            mapJob?.cancel()
            mapTargetId = 0
            _ui.update { it.copy(mapLocation = null, mapLoading = false) }
            return
        }
        val ownId = _ui.value.settings.dmrId
        val isOwn = dmrId == ownId
        if (isOwn) {
            // 本机定位优先级：GPS 缓存 > DMR ID 信息
            gpsLocation?.let { gps ->
                mapTargetId = dmrId
                mapJob?.cancel()
                _ui.update { it.copy(mapLocation = gps.copy(dmrId = dmrId), mapLoading = false, ownGps = gps) }
                return
            }
        } else {
            // 接收通联优先级：GPS 信息 > APRS 信息 > DMR ID 对应信息（共用同一份地图缓存）
            (aprsLocationFor(dmrId) ?: locations[dmrId])?.let { cached ->
                mapTargetId = dmrId
                mapJob?.cancel()
                _ui.update { it.copy(mapLocation = cached.copy(dmrId = dmrId), mapLoading = false) }
                return
            }
        }
        if (mapTargetId == dmrId && mapJob?.isActive == true) return
        mapTargetId = dmrId
        val fallback = if (isOwn) locations[dmrId] else null
        _ui.update { it.copy(mapLocation = fallback, mapLoading = fallback == null) }
        mapJob?.cancel()
        mapJob = viewModelScope.launch {
            try {
                val loc = withTimeoutOrNull(20_000L) { resolveLocation(dmrId) }
                if (isActive && mapTargetId == dmrId) {
                    _ui.update { it.copy(mapLocation = loc, mapLoading = false) }
                }
            } catch (c: CancellationException) {
                throw c
            } catch (_: Throwable) {
                if (isActive && mapTargetId == dmrId) {
                    _ui.update { it.copy(mapLocation = null, mapLoading = false) }
                }
            }
        }
    }

    private suspend fun resolveLocation(dmrId: Int): GeoLocation? {
        val ownId = _ui.value.settings.dmrId
        if (dmrId == ownId) {
            // 本机定位只读取 GPS 缓存，不主动定位
            gpsLocation?.let { return it.copy(dmrId = dmrId) }
        } else {
            // 接收通联优先级：GPS 信息 > APRS 信息 > DMR ID 信息（共用地图缓存）
            (aprsLocationFor(dmrId) ?: locations[dmrId])?.let { return it.copy(dmrId = dmrId) }
        }
        // 最后回退到 DMR ID 对应呼号的地点地理编码
        locations[dmrId]?.let { return it }
        var place = places[dmrId]
        val cachedCountry = countries[dmrId].orEmpty()
        val cachedCallsign = callsigns[dmrId].orEmpty()
        if (place.isNullOrBlank() && cachedCountry.isBlank() && cachedCallsign.isBlank()) {
            val user = runCatching { lookupUserPreferLocal(dmrId, 3_000, 3_000) }.getOrNull()
            if (user != null) {
                rememberPlace(dmrId, user)
                place = places[dmrId]
                if (user.callsign.isNotBlank() &&
                    (callsigns[dmrId].isNullOrBlank() || countries[dmrId].isNullOrBlank())
                ) {
                    cacheAndApplyCallsign(dmrId, user.callsign, user.country, user.name)
                }
            }
        }
        val rawParts = place.orEmpty().split('|').map { it.trim() }.filter { it.isNotEmpty() }
        val country = countries[dmrId]?.takeIf { it.isNotBlank() } ?: cachedCountry
        val rawCity = rawParts.firstOrNull().orEmpty()
        val cityHasSpace = rawCity.any { it.isWhitespace() }
        // DMR ID 城市字段含空格时去除空格后再查询，避免匹配到错误地点
        val parts = if (cityHasSpace) {
            listOf(rawCity.replace(Regex("\\s+"), "")) + rawParts.drop(1)
        } else {
            rawParts
        }
        val query = when {
            parts.isNotEmpty() -> parts.joinToString(", ")
            country.isNotBlank() -> country
            else -> return null
        }
        val resolved = try {
            repository.geocode(query, country)
        } catch (c: CancellationException) {
            throw c
        } catch (_: Throwable) {
            null
        } ?: return null
        // 地理编码期间若已收到 GPS / APRS 实时定位，优先使用实时定位，避免城市坐标覆盖精确位置
        if (dmrId == ownId) gpsLocation?.let { return it.copy(dmrId = dmrId) }
        locations[dmrId]?.takeIf { it.fromGps || it.fromAprs }?.let { return it }
        val result = GeoLocation(
            dmrId = dmrId,
            latitude = resolved.latitude,
            longitude = resolved.longitude,
            label = resolved.label.ifBlank { parts.joinToString(", ") }
        )
        locations[dmrId] = result
        persistLocations()
        return result
    }

    fun clearMapCache() {
        synchronized(callsignLock) {
            locations.clear()
            store.saveLocations(emptyMap())
            store.clearGpsLocations()
        }
        aprsPositions.clear()
        gpsLocation = null
        mapJob?.cancel()
        mapTargetId = 0
        _ui.update {
            it.copy(
                mapLocation = null,
                ownGps = null,
                mapLoading = false,
                mapCacheCount = 0,
                mapCacheBytes = store.mapCacheBytes()
            )
        }
        emit("地图缓存已清除")
    }

    fun requestChineseCity(dmrId: Int) {
        if (dmrId <= 0 || !_ui.value.settings.callPanelChineseCity) return
        // 已有对方 GPS 解析结果时不再用 DMR ID 资料覆盖
        if (chineseCityGpsKey.startsWith("$dmrId:")) return
        val cached = chineseCities[dmrId]
        if (cached != null) {
            chineseCityJob?.cancel()
            chineseCityTargetId = dmrId
            _ui.update { it.copy(chineseCityDmrId = dmrId, callChineseCity = cached) }
            return
        }
        if (chineseCityMisses.contains(dmrId)) {
            _ui.update { it.copy(chineseCityDmrId = dmrId, callChineseCity = "") }
            return
        }
        if (chineseCityTargetId == dmrId && chineseCityJob?.isActive == true) return
        chineseCityJob?.cancel()
        chineseCityTargetId = dmrId
        _ui.update {
            it.copy(
                chineseCityDmrId = dmrId,
                callChineseCity = if (it.chineseCityDmrId == dmrId) it.callChineseCity else ""
            )
        }
        chineseCityJob = viewModelScope.launch {
            val info = runCatching { lookupUserPreferLocal(dmrId) }.getOrNull()
            val label = info?.let { user ->
                withContext(Dispatchers.IO) {
                    runCatching { chineseCityIndex.resolve(user.city, user.state) }.getOrNull()
                }
            }.orEmpty()
            if (label.isEmpty()) {
                chineseCityMisses.add(dmrId)
            } else {
                chineseCities[dmrId] = label
                withContext(Dispatchers.IO) { store.saveChineseCities(HashMap(chineseCities)) }
            }
            _ui.update {
                it.copy(
                    callChineseCity = if (it.chineseCityDmrId == dmrId) label else it.callChineseCity,
                    chineseCityCacheCount = chineseCities.size,
                    chineseCityCacheBytes = store.chineseCityCacheBytes()
                )
            }
        }
    }

    fun clearChineseCityCache() {
        chineseCityJob?.cancel()
        chineseCityTargetId = 0
        chineseCities.clear()
        chineseCityMisses.clear()
        store.saveChineseCities(emptyMap())
        _ui.update {
            it.copy(
                callChineseCity = "",
                chineseCityCacheCount = 0,
                chineseCityCacheBytes = store.chineseCityCacheBytes()
            )
        }
        emit("中文城市缓存已清除")
    }

    fun requestWeather(dmrId: Int, latitude: Double, longitude: Double) {
        if (dmrId <= 0 || !latitude.isFinite() || !longitude.isFinite()) return
        val key = String.format(java.util.Locale.US, "%.4f,%.4f", latitude, longitude)
        val now = System.currentTimeMillis()
        val cached = weatherCache[key]?.takeIf { now - it.first < WEATHER_CACHE_TTL_MS }?.second
        if (cached != null) {
            weatherJob?.cancel()
            weatherKey = null
            _ui.update { it.copy(weatherDmrId = dmrId, callWeather = cached) }
            return
        }
        if (weatherKey == key && weatherJob?.isActive == true) return
        weatherJob?.cancel()
        weatherKey = key
        _ui.update {
            it.copy(
                weatherDmrId = dmrId,
                callWeather = if (it.weatherDmrId == dmrId) it.callWeather else null
            )
        }
        weatherJob = viewModelScope.launch {
            val result = runCatching { repository.fetchWeather(latitude, longitude) }.getOrNull()
            if (result != null) {
                if (weatherCache.size > 32) weatherCache.clear()
                weatherCache[key] = System.currentTimeMillis() to result
            }
            if (weatherKey == key) {
                _ui.update { it.copy(weatherDmrId = dmrId, callWeather = result) }
            }
        }
    }

    @SuppressLint("MissingPermission")
    private suspend fun gpsLocate(): GeoLocation? = withContext(Dispatchers.IO) {
        val app = getApplication<Application>()
        val fine = ContextCompat.checkSelfPermission(app, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(app, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) return@withContext null
        val lm = app.getSystemService(Context.LOCATION_SERVICE) as? LocationManager
            ?: return@withContext null
        val providers = listOf(LocationManager.GPS_PROVIDER, LocationManager.NETWORK_PROVIDER)
            .filter { runCatching { lm.isProviderEnabled(it) }.getOrDefault(false) }
        if (providers.isEmpty()) return@withContext null
        val now = System.currentTimeMillis()
        val lastGps = runCatching { lm.getLastKnownLocation(LocationManager.GPS_PROVIDER) }.getOrNull()
        val lastNet = runCatching { lm.getLastKnownLocation(LocationManager.NETWORK_PROVIDER) }.getOrNull()
        var best: Location? = when {
            lastGps != null && now - lastGps.time <= 120_000L -> lastGps
            lastGps != null && lastNet == null -> lastGps
            lastNet != null && now - lastNet.time <= 30_000L -> lastNet
            else -> null
        }
        if (best == null || best!!.provider != LocationManager.GPS_PROVIDER) {
            val start = System.currentTimeMillis()
            val deadline = start + 3_000L
            val holder = arrayOfNulls<Location>(1)
            val listener = object : LocationListener {
                override fun onLocationChanged(location: Location) {
                    synchronized(holder) {
                        val current = holder[0]
                        val newIsGps = location.provider == LocationManager.GPS_PROVIDER
                        val curIsGps = current?.provider == LocationManager.GPS_PROVIDER
                        if (current == null || newIsGps && !curIsGps ||
                            (newIsGps == curIsGps && location.time > current.time)
                        ) {
                            holder[0] = location
                        }
                    }
                }

                @Deprecated("Deprecated in Java")
                override fun onStatusChanged(provider: String?, status: Int, extras: android.os.Bundle?) = Unit

                override fun onProviderEnabled(provider: String) = Unit

                override fun onProviderDisabled(provider: String) = Unit
            }
            // 同时请求 GPS 与网络定位，优先采用 GPS 定位结果
            for (provider in providers) {
                runCatching { lm.requestSingleUpdate(provider, listener, Looper.getMainLooper()) }
            }
            while (System.currentTimeMillis() < deadline) {
                val h = synchronized(holder) { holder[0] }
                if (h != null && h.provider == LocationManager.GPS_PROVIDER) {
                    best = h
                    break
                }
                if (h != null && System.currentTimeMillis() - start >= 1_500L) {
                    best = h
                    break
                }
                Thread.sleep(80L)
            }
            runCatching { for (provider in providers) lm.removeUpdates(listener) }
            if (best == null) best = synchronized(holder) { holder[0] }
        }
        best?.let {
            GeoLocation(
                dmrId = 0,
                latitude = it.latitude,
                longitude = it.longitude,
                label = "GPS 定位",
                fromGps = true
            )
        }
    }

    private fun rememberPlace(dmrId: Int, user: UserInfo) {
        // 读取 DMR ID 信息中的国家/地区、省份/州、城市，最终以城市位置在地图上显示
        val parts = listOf(user.city, user.state, user.country)
            .map { it.trim() }
            .filter { it.isNotEmpty() }
        if (parts.isEmpty()) return
        val value = parts.joinToString("|")
        if (places[dmrId] != value) {
            places[dmrId] = value
            synchronized(callsignLock) { store.savePlaces(HashMap(places)) }
        }
    }

    fun clearLog() {
        synchronized(callLock) {
            activeLogId = null
        }
        updateLog { emptyList() }
        emit("通联记录已清除")
    }

    private suspend fun ensureBootstrapData() {
        if (_ui.value.masters.isNotEmpty() && _ui.value.talkgroups.isNotEmpty()) {
            reconcileSelections(_ui.value.masters, _ui.value.talkgroups)
            return
        }
        val app = getApplication<Application>()
        val (assetMasters, assetTalkgroups) = withContext(Dispatchers.IO) {
            val masters = runCatching {
                app.assets.open("masters.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
                    .let { OfficialDataParser.parseMasters(it) }
            }.getOrDefault(emptyList())
            val talkgroups = runCatching {
                app.assets.open("talkgroups.json").bufferedReader(Charsets.UTF_8).use { it.readText() }
                    .let { OfficialDataParser.parseTalkgroups(it) }
            }.getOrDefault(emptyList())
            masters to talkgroups
        }
        _ui.update { state ->
            val baseTalkgroups = if (state.talkgroups.isEmpty()) assetTalkgroups else state.talkgroups
            state.copy(
                masters = if (state.masters.isEmpty()) assetMasters else state.masters,
                talkgroups = mergeTalkgroups(baseTalkgroups, state.settings.customTalkgroups)
            )
        }
        reconcileSelections(_ui.value.masters, _ui.value.talkgroups)
    }

    private fun reconcileSelections(masters: List<MasterServer>, talkgroups: List<Talkgroup>) {
        val current = _ui.value.settings
        var updated = current
        masters.firstOrNull { it.id == current.masterId }?.let {
            updated = updated.copy(masterCountry = it.country, masterAddress = it.address)
        }
        talkgroups.firstOrNull { it.id == current.talkgroupId }?.let {
            updated = updated.copy(talkgroupName = it.name)
        }
        if (updated != current) {
            store.saveSettings(updated)
            _ui.update { it.copy(settings = updated) }
        }
    }

    // ---------------------------------------------------------------------------------------------
    // Callsigns & log helpers
    // ---------------------------------------------------------------------------------------------

    private fun cachedUser(dmrId: Int): UserInfo? {
        val call = callsigns[dmrId]?.takeIf { it.isNotBlank() } ?: return null
        return UserInfo(
            id = dmrId,
            callsign = call,
            name = names[dmrId].orEmpty(),
            country = countries[dmrId].orEmpty()
        )
    }

    private fun requestCallsign(dmrId: Int, force: Boolean = false) {
        if (dmrId <= 0) return
        val local = if (force) null else cachedUser(dmrId)?.takeIf {
            !isPlaceholderCallsign(it.callsign, dmrId)
        }
        if (local != null && local.country.isNotBlank() && local.name.isNotBlank()) {
            // 本地已有完整数据，但内存呼号缓存可能缺失，需补齐后再返回，否则通话中只显示 ID
            val cached = callsigns[dmrId]
            if (cached.isNullOrBlank() || isPlaceholderCallsign(cached, dmrId)) {
                applyResolvedCallsign(dmrId, local.callsign, local.country, local.name)
            }
            return
        }
        if (!resolvingIds.add(dmrId)) return
        if (local != null) {
            applyResolvedCallsign(dmrId, local.callsign, local.country, local.name)
        }
        viewModelScope.launch {
            try {
                val user = lookupUserPreferLocal(dmrId)
                if (user != null) {
                    rememberPlace(dmrId, user)
                    cacheAndApplyCallsign(dmrId, user.callsign, user.country, user.name)
                } else if (local != null) {
                    applyResolvedCallsign(dmrId, local.callsign, local.country, local.name)
                }
            } catch (c: CancellationException) {
                throw c
            } catch (_: Throwable) {
                if (local != null) {
                    applyResolvedCallsign(dmrId, local.callsign, local.country, local.name)
                }
                // Offline or rate-limited: keep local/placeholder data, retry after next refresh.
            } finally {
                resolvingIds.remove(dmrId)
            }
        }
    }

    private fun resolvePendingLogCallsigns() {
        val pending = _ui.value.callLog.asSequence()
            .filter { it.callsign.isBlank() || it.country.isBlank() || it.name.isBlank() }
            .map { it.dmrId }
            .distinct()
            .filter {
                it > 0 && !(callsigns.containsKey(it) && countries.containsKey(it) && names.containsKey(it))
            }
            .take(30)
            .toList()
        for (id in pending) requestCallsign(id)
    }

    private fun cacheAndApplyCallsign(dmrId: Int, callsign: String, country: String = "", name: String = "") {
        val clean = callsign.trim()
        if (clean.isEmpty()) return
        callsigns[dmrId] = clean
        val cleanCountry = country.trim()
        val countryChanged = cleanCountry.isNotEmpty() && countries[dmrId] != cleanCountry
        if (cleanCountry.isNotEmpty()) countries[dmrId] = cleanCountry
        val cleanName = name.trim()
        val nameChanged = cleanName.isNotEmpty() && names[dmrId] != cleanName
        if (cleanName.isNotEmpty()) names[dmrId] = cleanName
        synchronized(callsignLock) {
            store.saveCallsigns(HashMap(callsigns))
            if (countryChanged) store.saveCountries(HashMap(countries))
            if (nameChanged) store.saveNames(HashMap(names))
        }
        applyResolvedCallsign(
            dmrId,
            clean,
            cleanCountry.ifEmpty { countries[dmrId].orEmpty() },
            cleanName.ifEmpty { names[dmrId].orEmpty() }
        )
    }

    private fun applyResolvedCallsign(dmrId: Int, callsign: String, country: String = "", name: String = "") {
        val cleanCountry = country.trim()
        val cleanName = name.trim()
        val effectiveCallsign = if (dmrId == _ui.value.settings.dmrId && _ui.value.settings.callsign.isNotBlank()) {
            _ui.value.settings.callsign
        } else {
            callsign
        }
        _ui.update { state ->
            state.copy(
                ownCallsign = if (state.settings.dmrId == dmrId) effectiveCallsign else state.ownCallsign,
                activeCall = state.activeCall?.let { call ->
                    if (call.dmrId == dmrId) {
                        call.copy(callsign = effectiveCallsign)
                    } else {
                        call
                    }
                }
            )
        }
        updateLog { list ->
            val needsUpdate = list.any {
                it.dmrId == dmrId && (
                    it.callsign != effectiveCallsign ||
                        (cleanCountry.isNotEmpty() && it.country != cleanCountry) ||
                        (cleanName.isNotEmpty() && it.name != cleanName)
                    )
            }
            if (!needsUpdate) list
            else list.map {
                if (it.dmrId == dmrId) {
                    it.copy(
                        callsign = effectiveCallsign,
                        country = if (cleanCountry.isNotEmpty()) cleanCountry else it.country,
                        name = if (cleanName.isNotEmpty()) cleanName else it.name
                    )
                } else {
                    it
                }
            }
        }
        if (dmrId > 0 && dmrId != _ui.value.settings.dmrId) {
            aprsLocationFor(dmrId)?.let { loc ->
                if (mapTargetId == dmrId) {
                    _ui.update { it.copy(mapLocation = loc, mapLoading = false) }
                }
            }
        }
    }

    private fun currentCallsignFromLog(dmrId: Int): String? =
        _ui.value.callLog.firstOrNull { it.dmrId == dmrId && it.callsign.isNotBlank() }?.callsign

    private fun currentCountryFromLog(dmrId: Int): String? =
        countries[dmrId] ?: _ui.value.callLog.firstOrNull { it.dmrId == dmrId && it.country.isNotBlank() }?.country

    private fun sanitizeCallsign(raw: String?): String? {
        val value = raw?.trim().orEmpty()
        if (value.isEmpty()) return null
        // Transfer only printable ASCII callsigns; reject binary garbage in super headers.
        if (value.any { it.code < 0x20 || it.code > 0x7E }) return null
        // 纯数字不是呼号，避免把数字 ID 当作呼号缓存
        if (value.none { it.isLetter() }) return null
        return value.uppercase()
    }

    private fun isPlaceholderCallsign(callsign: String, dmrId: Int): Boolean {
        val value = callsign.trim()
        return value.isEmpty() || value == dmrId.toString() || value.all { it.isDigit() }
    }

    /** 粗判一个字符串是否像业余无线电呼号（必须同时含字母和数字，不含空格） */
    private fun looksLikeCallsign(value: String): Boolean {
        val v = value.trim()
        if (v.length !in 3..10) return false
        if (!v.all { it.isLetterOrDigit() || it == '/' }) return false
        return v.any { it.isDigit() } && v.any { it.isLetter() }
    }

    private fun talkgroupName(tgId: Int): String {
        val settings = _ui.value.settings
        if (settings.masterCustom) {
            return if (tgId in HomebrewOptions.parseTalkgroupList(settings.masterHomebrewOptions)) "通话组" else "TG $tgId"
        }
        _ui.value.talkgroups.firstOrNull { it.id == tgId }?.let { return it.name }
        if (settings.talkgroupId == tgId) return settings.talkgroupName
        return "TG $tgId"
    }

    private fun updateLog(transform: (List<CallLogEntry>) -> List<CallLogEntry>) {
        synchronized(logLock) {
            val old = _ui.value.callLog
            val next = transform(old)
            if (next === old) return
            store.saveCallLog(next)
            _ui.update { it.copy(callLog = next, callLogCacheBytes = store.callLogCacheBytes()) }
        }
    }

    private fun finalizeActiveLogLocked() {
        val id = activeLogId ?: return
        val endedAt = System.currentTimeMillis()
        updateLog { list ->
            list.map { entry ->
                when {
                    entry.id == id && entry.endedAt == null -> entry.copy(endedAt = endedAt)
                    // 顺带闭合其他遗留的未结束记录，避免历史记录一直计时
                    entry.endedAt == null -> entry.copy(endedAt = entry.startedAt)
                    else -> entry
                }
            }
        }
    }

    fun toggleMute() {
        val muted = !_ui.value.muted
        _ui.update { it.copy(muted = muted) }
        emit(if (muted) "已静音：接收语音不再播放" else "已取消静音")
    }

    fun notifyUser(message: String) {
        emit(message)
    }

    private fun emit(message: String) {
        _events.tryEmit(message)
    }

    private fun launchEmit(message: String) {
        _events.tryEmit(message)
    }

    private fun nowMs(): Long = System.nanoTime() / 1_000_000L

    override fun onCleared() {
        stopTxInternal(sendTerminator = false)
        synchronized(callLock) { finishRxCallLocked() }
        client.disconnect()
        player.end()
        super.onCleared()
    }

    companion object {
        const val RX_HANG_TIMEOUT_MS = 1_800L
    }
}
