package com.hamdmr.app.data

enum class CallDirection { RX, TX }

enum class LookupState { IDLE, LOADING, FOUND, NOT_FOUND, ERROR }

data class MasterServer(
    val id: Int,
    val country: String,
    val address: String,
    val port: Int = 54006,
    val protocol: String = "ODTP",
    val password: String = "",
    val isCustom: Boolean = false,
    val useOptions: Boolean = false,
    val options: String = ""
)

/** 内置可删除的自定义服务器：860（时隙2 · 静态组 860） */
val BuiltinCustomMaster = MasterServer(
    id = 90001,
    country = "860",
    address = "183.230.184.76",
    port = 62031,
    protocol = "Homebrew",
    password = "",
    isCustom = true,
    useOptions = true,
    options = "TS2=860;"
)

/** 内置可删除的自定义服务器：46020（时隙2 · 静态组 46020） */
val BuiltinCustomMaster46020 = MasterServer(
    id = 90002,
    country = "46020",
    address = "46020.link",
    port = 62031,
    protocol = "Homebrew",
    password = "",
    isCustom = true,
    useOptions = true,
    options = "TS2=46020;"
)

val BuiltinCustomMasters = listOf(BuiltinCustomMaster, BuiltinCustomMaster46020)

/** GitHub Releases 最新版本信息（热更新检查） */
data class LatestRelease(
    val version: String,
    val apkUrl: String
)

data class Talkgroup(
    val id: Int,
    val name: String
)

data class UserInfo(
    val id: Int,
    val callsign: String,
    val name: String,
    val country: String,
    val city: String = "",
    val state: String = ""
)

data class GeoLocation(
    val dmrId: Int,
    val latitude: Double,
    val longitude: Double,
    val label: String = "",
    val fromGps: Boolean = false,
    val fromAprs: Boolean = false
)

data class WeatherForecast(
    val description: String,
    val temperatureC: Int,
    val minC: Int? = null,
    val maxC: Int? = null
) {
    val displayText: String
        get() = if (minC != null && maxC != null) {
            "$description ${temperatureC}°C $minC~$maxC°C"
        } else {
            "$description ${temperatureC}°C"
        }
}

data class TailToneAudio(
    val name: String,
    val path: String
)

data class AppSettings(
    val dmrId: Int = 0,
    val password: String = "",
    val masterId: Int = 4602,
    val masterCountry: String = "China",
    val masterAddress: String = "43.129.83.124",
    val masterPort: Int = 54006,
    val masterCustom: Boolean = false,
    val masterProtocol: String = "ODTP",
    val masterCustomPassword: String = "",
    val masterHomebrewUseOptions: Boolean = false,
    val masterHomebrewOptions: String = "",
    val customMasters: List<MasterServer> = listOf(BuiltinCustomMaster),
    /** 每台自定义服务器独立的通话组列表（服务器 id → 通话组），不与官方列表混用 */
    val serverTalkgroups: Map<Int, List<Talkgroup>> = emptyMap(),
    val talkgroupId: Int = 91,
    val talkgroupName: String = "World-wide",
    val micGain: Float = 1.0f,
    val rxGain: Float = 1.0f,
    val autoGain: Boolean = false,
    val micAutoGain: Boolean = false,
    val rxAutoGain: Boolean = false,
    val noiseReduction: Boolean = false,
    val autoConnect: Boolean = false,
    val autoReconnect: Boolean = false,
    val callsign: String = "",
    val ignoreBatteryOptimization: Boolean = false,
    val keepScreenOn: Boolean = false,
    val autoDownloadData: Boolean = true,
    val pttToggle: Boolean = false,
    val hidePttPanel: Boolean = false,
    val hardwarePttKeyCode: Int = 0,
    val hardwareScanKeyCode: Int = 0,
    val scanDwellSeconds: Int = 5,
    val aprsEnabled: Boolean = false,
    val aprsSource: String = "gps",
    val aprsGrid: String = "",
    val aprsComment: String = "HamDMR APRS",
    val aprsIsHost: String = "rotate.aprs2.net",
    val aprsIsPort: Int = 14580,
    val aprsIsCallsign: String = "",
    val aprsIsPasscode: String = "",
    val aprsIsFilter: String = "",
    val aprsIsAutoConnect: Boolean = false,
    val aprsBeaconAuto: Boolean = false,
    val aprsBeaconInterval: Int = 10,
    val autoUpdate24h: Boolean = false,
    val lastDmrUpdateAt: Long = 0L,
    val lastMastersUpdateAt: Long = 0L,
    val lastTalkgroupsUpdateAt: Long = 0L,
    val favoriteTalkgroupIds: List<Int> = emptyList(),
    val scanTalkgroupIds: List<Int> = emptyList(),
    val logFields: List<String> = listOf("TIME", "CALLSIGN", "NAME", "DURATION", "TALKGROUP"),
    val callPanelDistance: Boolean = true,
    val callPanelWeather: Boolean = true,
    val callPanelTimer: Boolean = false,
    val callPanelAlias: Boolean = true,
    val panelAlternateSeconds: Int = 2,
    val callPanelChineseCity: Boolean = true,
    val callPanelMap: Boolean = true,
    /** 应用主题：DEFAULT 蓝琥珀 / WARM_WHITE 暖白 / NEW_YEAR_2027 2027新年（羊年） */
    val theme: String = "DEFAULT",
    /** 地图暗色模式 */
    val mapDarkMode: Boolean = false,
    val mapShowBothPositions: Boolean = false,
    val callPanelFlag: Boolean = true,
    val callsignDisplay: Boolean = false,
    val recordingEnabled: Boolean = false,
    val tailToneEnabled: Boolean = false,
    val tailToneType: String = "MDC1200",
    val tailToneSeconds: Int = 3,
    /** 尾音音量百分比（50–200，默认 100） */
    val tailToneVolume: Int = 100,
    /** 用户上传的自定义尾音列表（可多个） */
    val tailToneCustomAudios: List<TailToneAudio> = emptyList(),
    /** 当前选中的自定义尾音文件路径 */
    val tailToneCustomPath: String = "",
    val customTalkgroups: List<Talkgroup> = emptyList()
) {
    val isCustomHomebrew: Boolean
        get() = masterCustom

    val isConfigured: Boolean
        get() = dmrId > 0 && masterAddress.isNotBlank() &&
            if (isCustomHomebrew) masterCustomPassword.isNotBlank() else password.isNotBlank()
}

data class ActiveCall(
    val direction: CallDirection,
    val dmrId: Int,
    val callsign: String = "",
    val talkgroupId: Int,
    val talkgroupName: String,
    val startedAt: Long,
    val name: String = "",
    val talkerAlias: String = "",
    val levelDbfs: Float = -90f,
    val peakDbfs: Float = -90f,
    val packets: Int = 0
)

data class CallLogEntry(
    val id: String,
    val startedAt: Long,
    val endedAt: Long? = null,
    val dmrId: Int,
    val callsign: String = "",
    val talkgroupId: Int,
    val talkgroupName: String,
    val direction: CallDirection,
    val country: String = "",
    val name: String = "",
    val talkerAlias: String = ""
) {
    val callsignPending: Boolean
        get() = callsign.isBlank()
}
