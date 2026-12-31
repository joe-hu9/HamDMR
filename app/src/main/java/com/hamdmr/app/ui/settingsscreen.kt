package com.hamdmr.app.ui

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.BackHandler
import androidx.activity.result.contract.ActivityResultContracts
import android.content.Intent
import android.net.Uri
import com.hamdmr.app.audio.TailTones
import com.hamdmr.app.audio.RecordingStore
import android.app.DownloadManager
import android.os.Build
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import android.os.PowerManager
import android.provider.Settings as AndroidSettings
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.DeleteOutline
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.hamdmr.app.audio.AmbeCodec
import com.hamdmr.app.data.MasterServer
import com.hamdmr.app.data.Talkgroup
import com.hamdmr.app.protocol.HomebrewOptions
import com.hamdmr.app.protocol.LinkState
import com.hamdmr.app.ui.theme.Amber
import com.hamdmr.app.ui.theme.Danger
import com.hamdmr.app.ui.theme.Ink
import com.hamdmr.app.ui.theme.InkDeep
import com.hamdmr.app.ui.theme.Panel
import com.hamdmr.app.ui.theme.PanelHigh
import com.hamdmr.app.ui.theme.PanelHighest
import com.hamdmr.app.ui.theme.SignalGreen
import com.hamdmr.app.ui.theme.Stroke
import com.hamdmr.app.ui.theme.Teal
import com.hamdmr.app.ui.theme.TextMuted
import com.hamdmr.app.ui.theme.TextPrimary
import com.hamdmr.app.ui.theme.TextSecondary
import androidx.compose.ui.graphics.Brush
import kotlin.math.pow
import kotlin.math.roundToInt

private enum class SettingsPage(val key: String, val title: String) {
    CONNECTION("connection", "连接服务器"),
    CONFIG("config", "配置"),
    PTT("ptt", "PTT 按键"),
    SCAN("scan", "扫描"),
    APRS("aprs", "APRS"),
    AUDIO("audio", "音频"),
    DMR_DATA("dmr_data", "DMR 数据"),
    CACHE("cache", "缓存"),
    RECORD("record", "录音"),
    CALL_PANEL("call_panel", "通联面板"),
    MAP("map", "地图"),
    THEME("theme", "主题"),
    BACKGROUND("background", "后台运行"),
    KEEP_SCREEN("keep_screen", "屏幕常亮"),
    ABOUT("about", "协议与声码器"),
    APP_ABOUT("app_about", "关于"),
    GROUP_ACCOUNT("group_account", "账号与连接"),
    GROUP_AV("group_av", "通联与音频"),
    GROUP_DISPLAY("group_display", "显示"),
    GROUP_DATA("group_data", "数据"),
    GROUP_SYS("group_sys", "系统与信息")
}

/** 二级页面的父级（一级菜单），返回时先回到所在分组 */
private fun parentOf(page: SettingsPage?): SettingsPage? = when (page) {
    SettingsPage.CONFIG, SettingsPage.CONNECTION -> SettingsPage.GROUP_ACCOUNT
    SettingsPage.PTT, SettingsPage.SCAN, SettingsPage.APRS, SettingsPage.AUDIO -> SettingsPage.GROUP_AV
    SettingsPage.CALL_PANEL, SettingsPage.MAP, SettingsPage.THEME, SettingsPage.KEEP_SCREEN -> SettingsPage.GROUP_DISPLAY
    SettingsPage.DMR_DATA, SettingsPage.CACHE, SettingsPage.RECORD -> SettingsPage.GROUP_DATA
    SettingsPage.BACKGROUND, SettingsPage.ABOUT, SettingsPage.APP_ABOUT -> SettingsPage.GROUP_SYS
    else -> null
}

private fun appVersionName(context: Context): String {
    return runCatching {
        context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
    }.getOrNull().orEmpty().ifBlank { "未知" }
}

@Composable
fun SettingsScreen(
    ui: UiState,
    viewModel: HamDmrViewModel,
    onBack: () -> Unit
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val context = LocalContext.current
    var pageKey by rememberSaveable { mutableStateOf("") }
    val currentPage = SettingsPage.entries.firstOrNull { it.key == pageKey }
    // 菜单页与子页面使用各自独立的滚动状态：返回菜单时停留在进入前的位置，子页面每次进入从顶部开始
    val menuListState = rememberLazyListState()
    val detailPageKey = currentPage?.key
    val detailListState = remember(detailPageKey) { LazyListState() }
    val listState = if (detailPageKey == null) menuListState else detailListState
    val goBack: () -> Unit = {
        keyboard?.hide()
        when {
            currentPage == null -> onBack()
            // 二级页面先返回所在的一级分组，分组页返回首页
            else -> pageKey = parentOf(currentPage)?.key ?: ""
        }
    }
    BackHandler(enabled = currentPage != null) {
        goBack()
    }
    var dmrIdText by rememberSaveable { mutableStateOf(if (ui.settings.dmrId > 0) ui.settings.dmrId.toString() else "") }
    var callsign by rememberSaveable { mutableStateOf(ui.settings.callsign.ifBlank { ui.ownCallsign }) }
    var password by rememberSaveable { mutableStateOf(ui.settings.password) }
    var passwordVisible by rememberSaveable { mutableStateOf(false) }
    var identityError by remember { mutableStateOf<String?>(null) }
    var showMasterPicker by remember { mutableStateOf(false) }
    var showCustomServerDialog by remember { mutableStateOf(false) }
    var editingCustomServer by remember { mutableStateOf<MasterServer?>(null) }
    var showTgPicker by remember { mutableStateOf(false) }
    var scanDwell by remember(ui.settings.scanDwellSeconds) { mutableFloatStateOf(ui.settings.scanDwellSeconds.toFloat()) }
    var aprsGridText by remember(ui.settings.aprsGrid) { mutableStateOf(ui.settings.aprsGrid) }
    var aprsCommentText by remember(ui.settings.aprsComment) { mutableStateOf(ui.settings.aprsComment) }
    var aprsIsHostText by remember(ui.settings.aprsIsHost) { mutableStateOf(ui.settings.aprsIsHost) }
    var aprsIsPortText by remember(ui.settings.aprsIsPort) { mutableStateOf(ui.settings.aprsIsPort.toString()) }
    var aprsIsCallText by remember(ui.settings.aprsIsCallsign) { mutableStateOf(ui.settings.aprsIsCallsign) }
    var aprsIsPassText by remember(ui.settings.aprsIsPasscode) { mutableStateOf(ui.settings.aprsIsPasscode) }
    var aprsIsFilterText by remember(ui.settings.aprsIsFilter) { mutableStateOf(ui.settings.aprsIsFilter) }
    var aprsBeaconIntervalText by remember(ui.settings.aprsBeaconInterval) {
        mutableStateOf(ui.settings.aprsBeaconInterval.toString())
    }
    var showAprsServerMenu by remember { mutableStateOf(false) }

    val usingCustomHomebrew = ui.settings.isCustomHomebrew

    // PNC380 物理确认键：关键盘 + 输入框失去焦点（退出输入模式，可用方向键导航）
    val focusManager = LocalFocusManager.current
    Box(
        modifier = Modifier
            .fillMaxSize()
            .onPreviewKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown &&
                    (event.key == Key.Enter || event.key == Key.NumPadEnter || event.key == Key.DirectionCenter)
                ) {
                    keyboard?.hide()
                    focusManager.clearFocus()
                    true
                } else {
                    false
                }
            }
    ) {

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Panel, Ink, InkDeep)))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 8.dp, end = 12.dp, top = 6.dp, bottom = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                IconButton(onClick = { goBack() }) {
                    Icon(Icons.Filled.ArrowBack, contentDescription = "返回", tint = TextPrimary)
                }
                Text(
                    currentPage?.title ?: "设置",
                    color = TextPrimary,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                    modifier = Modifier.weight(1f)
                )
            }

            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 28.dp),
                verticalArrangement = Arrangement.spacedBy(14.dp)
            ) {
                if (currentPage == null) {
                    item {
                        SettingsMenu(ui = ui, onSelect = { pageKey = it.key })
                    }
                }

                if (currentPage == SettingsPage.GROUP_ACCOUNT) {
                    item {
                        val connected = ui.linkState == LinkState.READY
                        val connecting = ui.linkState != LinkState.DISCONNECTED && !connected
                        val connectionSummary = when {
                            connected -> "已连接 · 正在守听 TG ${ui.displayedTalkgroupId}"
                            connecting -> "正在连接 · ${ui.linkDetail}"
                            else -> "未连接 · MASTER ${ui.settings.masterId} · ${ui.settings.masterCountry}"
                        }
                        SettingsCard(title = "账号与连接", subtitle = "配置 · 连接服务器") {
                            SettingsMenuItem(
                                title = "配置",
                                subtitle = "账号 · 服务器 · 通话组",
                                onClick = { pageKey = SettingsPage.CONFIG.key }
                            )
                            SettingsMenuItem(
                                title = "连接服务器",
                                subtitle = connectionSummary,
                                onClick = { pageKey = SettingsPage.CONNECTION.key }
                            )
                        }
                    }
                }

                if (currentPage == SettingsPage.GROUP_AV) {
                    item {
                        SettingsCard(title = "通联与音频", subtitle = "PTT 按键 · 扫描 · APRS · 音频") {
                            SettingsMenuItem(
                                title = "PTT 按键",
                                subtitle = (if (ui.settings.pttToggle) "点按发射" else "长按发射") +
                                    if (ui.settings.hidePttPanel) " · PTT 面板已隐藏" else "",
                                onClick = { pageKey = SettingsPage.PTT.key }
                            )
                            SettingsMenuItem(
                                title = "扫描",
                                subtitle = (if (ui.scanningFavorites) "正在扫描已标记的通话组" else "扫描已添加扫描图标的通话组") +
                                    if (ui.settings.hardwareScanKeyCode != 0) " · 物理按键：${hardwarePttKeyLabel(ui.settings.hardwareScanKeyCode)}" else "",
                                onClick = { pageKey = SettingsPage.SCAN.key }
                            )
                            SettingsMenuItem(
                                title = "APRS",
                                subtitle = (if (ui.settings.aprsEnabled) "语音发射时发送信标" else "手动发送 APRS 信标") +
                                    (if (ui.settings.aprsSource == "grid") " · 网格" else " · GPS"),
                                onClick = { pageKey = SettingsPage.APRS.key }
                            )
                            SettingsMenuItem(
                                title = "音频",
                                subtitle = "发射 " + (if (ui.settings.micAutoGain) "自动平衡" else "%+.1f".format(20 * kotlin.math.log10(ui.settings.micGain.coerceAtLeast(0.001f))) + "dB") +
                                    " · 接收 " + (if (ui.settings.rxAutoGain) "自动平衡" else "%+.1f".format(20 * kotlin.math.log10(ui.settings.rxGain.coerceAtLeast(0.001f))) + "dB"),
                                onClick = { pageKey = SettingsPage.AUDIO.key }
                            )
                        }
                    }
                }

                if (currentPage == SettingsPage.GROUP_DISPLAY) {
                    item {
                        SettingsCard(title = "显示", subtitle = "主题 · 地图 · 通联面板 · 屏幕常亮") {
                            SettingsMenuItem(
                                title = "主题",
                                subtitle = when (ui.settings.theme) {
                                    "WARM_WHITE" -> "暖白人间"
                                    "NEW_YEAR_2027" -> "鎏金岁月"
                                    else -> "深蓝序曲"
                                },
                                onClick = { pageKey = SettingsPage.THEME.key }
                            )
                            SettingsMenuItem(
                                title = "地图",
                                subtitle = "地图显示 · 距离与方位角 · 天气预报与温度",
                                onClick = { pageKey = SettingsPage.MAP.key }
                            )
                            SettingsMenuItem(
                                title = "通联面板",
                                subtitle = "计时器 · 别名显示 · 中文城市 · 呼号显示",
                                onClick = { pageKey = SettingsPage.CALL_PANEL.key }
                            )
                            SettingsMenuItem(
                                title = "屏幕常亮",
                                subtitle = if (ui.settings.keepScreenOn) "已开启屏幕常亮" else "未开启屏幕常亮",
                                onClick = { pageKey = SettingsPage.KEEP_SCREEN.key }
                            )
                        }
                    }
                }

                if (currentPage == SettingsPage.MAP) {
                    item {
                        SettingsCard(title = "地图", subtitle = "地图与位置信息显示") {
                            CallPanelToggle(
                                title = "地图显示",
                                subtitle = "在通联信息面板下方显示对方定位地图",
                                checked = ui.settings.callPanelMap,
                                onCheckedChange = { viewModel.setCallPanelMap(it) }
                            )
                            Spacer(Modifier.height(14.dp))
                            CallPanelToggle(
                                title = "显示双方位置",
                                subtitle = "通联时在地图上同时显示本机与对方位置，并用虚线连接",
                                checked = ui.settings.mapShowBothPositions,
                                onCheckedChange = { viewModel.setMapShowBothPositions(it) }
                            )
                            Spacer(Modifier.height(14.dp))
                            CallPanelToggle(
                                title = "距离与方位角",
                                subtitle = "显示对方与本机之间的距离和方位角",
                                checked = ui.settings.callPanelDistance,
                                onCheckedChange = { viewModel.setCallPanelDistance(it) }
                            )
                            Spacer(Modifier.height(14.dp))
                            CallPanelToggle(
                                title = "天气预报与温度",
                                subtitle = "显示通联地点的天气预报和温度",
                                checked = ui.settings.callPanelWeather,
                                onCheckedChange = { viewModel.setCallPanelWeather(it) }
                            )
                        }
                    }
                }

                if (currentPage == SettingsPage.THEME) {
                    item {
                        SettingsCard(title = "主题", subtitle = "选择应用整体配色方案") {
                            val themeOptions = listOf(
                                "DEFAULT" to "深蓝序曲",
                                "WARM_WHITE" to "暖白人间",
                                "NEW_YEAR_2027" to "鎏金岁月"
                            )
                            themeOptions.forEach { (id, label) ->
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clickable { viewModel.setTheme(id); onBack() }
                                        .padding(vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = ui.settings.theme == id,
                                        onClick = { viewModel.setTheme(id); onBack() },
                                        colors = RadioButtonDefaults.colors(selectedColor = TextPrimary)
                                    )
                                    Spacer(Modifier.width(8.dp))
                                    Text(label, color = TextPrimary, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                }

                if (currentPage == SettingsPage.GROUP_DATA) {
                    item {
                        SettingsCard(title = "数据", subtitle = "DMR 数据 · 缓存 · 录音") {
                            SettingsMenuItem(
                                title = "DMR 数据",
                                subtitle = "更新服务器、通话组与 DMR ID",
                                onClick = { pageKey = SettingsPage.DMR_DATA.key }
                            )
                            SettingsMenuItem(
                                title = "缓存",
                                subtitle = "地图 ${ui.mapCacheCount} 条 / ${formatDataSize(ui.mapCacheBytes)} · 中文城市 ${ui.chineseCityCacheCount} 条 / ${formatDataSize(ui.chineseCityCacheBytes)} · 通联记录 ${ui.callLog.size} 条 / ${formatDataSize(ui.callLogCacheBytes)}",
                                onClick = { pageKey = SettingsPage.CACHE.key }
                            )
                            SettingsMenuItem(
                                title = "录音",
                                subtitle = "通话录音管理 · Download/record",
                                onClick = { pageKey = SettingsPage.RECORD.key }
                            )
                        }
                    }
                }

                if (currentPage == SettingsPage.GROUP_SYS) {
                    item {
                        SettingsCard(title = "系统与信息", subtitle = "后台运行 · 协议与声码器 · 关于") {
                            SettingsMenuItem(
                                title = "后台运行",
                                subtitle = if (ui.settings.ignoreBatteryOptimization) "已开启忽略电池优化" else "未开启忽略电池优化",
                                onClick = { pageKey = SettingsPage.BACKGROUND.key }
                            )
                            SettingsMenuItem(
                                title = "协议与声码器",
                                subtitle = "ODTP · AMBE+2",
                                onClick = { pageKey = SettingsPage.ABOUT.key }
                            )
                            SettingsMenuItem(
                                title = "关于",
                                subtitle = "版本与作者",
                                onClick = { pageKey = SettingsPage.APP_ABOUT.key }
                            )
                        }
                    }
                }

                if (currentPage == SettingsPage.RECORD) {
                    item {
                        var recInfo by remember { mutableStateOf(RecordingStore.Info(0, 0, "")) }
                        LaunchedEffect(Unit) {
                            recInfo = withContext(Dispatchers.IO) { RecordingStore.info(context) }
                        }
                        SettingsCard(title = "录音", subtitle = "通话录音保存在系统下载目录 Download/record") {
                            Text(
                                "录音文件夹位置：${recInfo.path}",
                                color = TextMuted,
                                fontSize = 11.sp,
                                lineHeight = 16.sp
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "共 ${recInfo.count} 个录音 · 总大小 ${formatDataSize(recInfo.bytes)}",
                                color = TextSecondary,
                                fontSize = 12.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = {
                                    runCatching {
                                        context.startActivity(
                                            Intent(DownloadManager.ACTION_VIEW_DOWNLOADS)
                                                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
                                        )
                                    }
                                },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PanelHighest,
                contentColor = TextPrimary,
                                )
                            ) {
                                Text(
                                    text = "打开文件夹",
                                    color = TextPrimary,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                            }
                            Spacer(Modifier.height(10.dp))
                            Button(
                                onClick = {
                                    viewModel.clearRecordings()
                                    recInfo = RecordingStore.Info(0, 0, recInfo.path)
                                },
                                enabled = recInfo.count > 0,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PanelHighest,
                contentColor = TextPrimary,
                                )
                            ) {
                                Text(
                                    text = if (recInfo.count > 0) "删除录音" else "暂无录音",
                                    color = if (recInfo.count > 0) Danger else TextMuted,
                                    fontWeight = FontWeight.Bold,
                                    fontSize = 14.sp
                                )
                            }
                        }
                    }
                }

                if (currentPage == SettingsPage.CONNECTION) {
                item {
                    SettingsCard(title = "连接服务器", subtitle = "主服务器 / 自定义服务器连接与自动连接") {
                        val connected = ui.linkState == LinkState.READY
                        val connecting = ui.linkState != LinkState.DISCONNECTED && !connected
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    text = when {
                                        connected -> "已连接 · 正在守听"
                                        connecting -> "正在连接 · ${ui.linkDetail}"
                                        else -> "未连接"
                                    },
                                    color = if (connected) SignalGreen else if (connecting) TextSecondary else TextSecondary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = "${if (ui.settings.masterCustom) "自定义" else "MASTER ${ui.settings.masterId} · ODTP"} · ${ui.settings.masterCountry} · ${ui.settings.masterAddress}:${ui.settings.masterPort}",
                                    color = TextMuted,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                                Text(
                                    text = "TG ${ui.displayedTalkgroupId} · ${ui.displayedTalkgroupName}",
                                    color = TextMuted,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { viewModel.toggleConnection() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(44.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PanelHighest,
                                contentColor = TextPrimary
                            )
                        ) {
                            Text(
                                text = when {
                                    connected -> "断开连接"
                                    connecting -> "取消连接"
                                    else -> "连接服务器"
                                },
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "进入软件自动连接",
                                    color = TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    "启动后自动连接上次使用的服务器和通话组",
                                    color = TextMuted,
                                    fontSize = 11.sp
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = ui.settings.autoConnect,
                                onCheckedChange = { viewModel.setAutoConnect(it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Ink,
                                    checkedTrackColor = PanelHighest,
                                    checkedBorderColor = Stroke,
                                    uncheckedThumbColor = TextSecondary,
                                    uncheckedTrackColor = Stroke,
                                    uncheckedBorderColor = Stroke
                                )
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "断开连接时自动连接",
                                    color = TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    "网络或服务器断开后自动重连（最多 3 次）",
                                    color = TextMuted,
                                    fontSize = 11.sp
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = ui.settings.autoReconnect,
                                onCheckedChange = { viewModel.setAutoReconnect(it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Ink,
                                    checkedTrackColor = PanelHighest,
                                    checkedBorderColor = Stroke,
                                    uncheckedThumbColor = TextSecondary,
                                    uncheckedTrackColor = Stroke,
                                    uncheckedBorderColor = Stroke
                                )
                            )
                        }
                    }
                }
                }

                if (currentPage == SettingsPage.CONFIG) {
                item {
                    SettingsCard(
                        title = "账号",
                        subtitle = if (usingCustomHomebrew) {
                            "仅配置呼号与 DMR ID（连接密码使用自定义服务器密码）"
                        } else {
                            "呼号、DMR ID 与热点安全密码"
                        }
                    ) {
                        OutlinedTextField(
                            value = callsign,
                            onValueChange = { value ->
                                callsign = value.uppercase().filter { it.isLetterOrDigit() || it == '/' }.take(12)
                                identityError = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("呼号") },
                            placeholder = { Text("例如 BG1ABC", color = TextMuted) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Ascii,
                                capitalization = KeyboardCapitalization.Characters,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(
                                onDone = {
                                    keyboard?.hide()
                                    val id = dmrIdText.toIntOrNull()
                                    if (id != null && id in 1..0xFFFFFF) {
                                        identityError = null
                                        viewModel.saveIdentity(id, password, callsign)
                                    } else if (dmrIdText.isBlank() && usingCustomHomebrew) {
                                        // 自定义服务器允许 DMR ID 为空
                                        identityError = null
                                        viewModel.saveIdentity(0, password, callsign)
                                    }
                                }
                            ),
                            colors = fieldColors()
                        )
                        Spacer(Modifier.height(6.dp))
                        OutlinedTextField(
                            value = dmrIdText,
                            onValueChange = { value ->
                                dmrIdText = value.filter { it.isDigit() }.take(9)
                                identityError = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("DMR ID") },
                            placeholder = { Text("例如 4601234", color = TextMuted) },
                            singleLine = true,
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Number,
                                imeAction = ImeAction.Next
                            ),
                            colors = fieldColors()
                        )
                        Spacer(Modifier.height(6.dp))
                        if (usingCustomHomebrew) {
                            Text(
                                "当前使用 Homebrew 自定义服务器：DMR ID 可留空，热点安全密码不生效，连接时使用自定义服务器中的密码。",
                                color = TextMuted,
                                fontSize = 11.sp,
                                lineHeight = 16.sp
                            )
                            Spacer(Modifier.height(6.dp))
                        } else {
                        OutlinedTextField(
                            value = password,
                            onValueChange = {
                                password = it
                                identityError = null
                            },
                            modifier = Modifier.fillMaxWidth(),
                            label = { Text("热点安全密码") },
                            singleLine = true,
                            visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                            keyboardOptions = KeyboardOptions(
                                keyboardType = KeyboardType.Password,
                                imeAction = ImeAction.Done
                            ),
                            keyboardActions = KeyboardActions(onDone = { keyboard?.hide() }),
                            colors = fieldColors(),
                            trailingIcon = {
                                IconButton(onClick = { passwordVisible = !passwordVisible }) {
                                    Icon(
                                        if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                        contentDescription = if (passwordVisible) "隐藏密码" else "显示密码",
                                        tint = TextSecondary
                                    )
                                }
                            },
                            supportingText = {
                                Text(
                                    "BrandMeister SelfCare 中的 Hotspot security password（不是账户密码）",
                                    color = TextMuted,
                                    fontSize = 11.sp
                                )
                            }
                        )
                        }
                        identityError?.let { error ->
                            Spacer(Modifier.height(2.dp))
                            Text(error, color = Danger, fontSize = 12.sp)
                        }
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = {
                                keyboard?.hide()
                                val id = dmrIdText.toIntOrNull()
                                if (id != null && id in 1..0xFFFFFF) {
                                    identityError = null
                                    viewModel.saveIdentity(id, password, callsign)
                                } else if (dmrIdText.isBlank() && usingCustomHomebrew) {
                                    // 自定义服务器允许 DMR ID 为空
                                    identityError = null
                                    viewModel.saveIdentity(0, password, callsign)
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PanelHighest,
                contentColor = TextPrimary,
                            )
                        ) {
                            Text("保存", fontWeight = FontWeight.Bold)
                        }
                    }
                }
                }

                if (currentPage == SettingsPage.CONFIG) {
                item {
                    SettingsCard(
                        title = "主服务器（MASTER）",
                        subtitle = "BrandMeister 官方主服务器与自定义 Homebrew 服务器"
                    ) {
                        SelectorCard(
                            eyebrow = if (ui.settings.masterCustom) "自定义服务器" else "MASTER ${ui.settings.masterId}",
                            title = ui.settings.masterCountry.ifBlank { "主服务器" },
                            detail = if (ui.settings.masterCustom) {
                                val staticText = ui.customStaticTalkgroupIds.joinToString(",").ifBlank { "未设置" }
                                "${ui.settings.masterAddress}:${ui.settings.masterPort} · 通话组 $staticText"
                            } else {
                                "${ui.settings.masterAddress}:${ui.settings.masterPort} · ODTP"
                            },
                            onClick = { showMasterPicker = true },
                            accent = TextPrimary
                        )
                        Spacer(Modifier.height(8.dp))
                        Button(
                            onClick = { showCustomServerDialog = true },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PanelHighest,
                contentColor = TextPrimary,
                            )
                        ) {
                            Text("自定义服务器", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            "来源：api.brandmeister.network/v2/master · 官方 ${ui.masters.size} 台 · 自定义 ${ui.settings.customMasters.size} 台",
                            color = TextMuted,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                    }
                }
                }

                if (currentPage == SettingsPage.CONFIG) {
                item {
                    val quick = quickTalkgroups(ui.visibleTalkgroups, ui.settings.favoriteTalkgroupIds)
                    SettingsCard(
                        title = "通话组（TG）",
                        subtitle = "守听与发射的目标通话组",
                    ) {
                        SelectorCard(
                            eyebrow = "TG ${ui.displayedTalkgroupId}",
                            title = ui.displayedTalkgroupName.ifBlank { "通话组" },
                            detail = if (ui.settings.masterCustom) {
                                if (ui.visibleTalkgroups.isEmpty()) {
                                    "自定义服务器通话组列表为空，可在服务器通话组中填写"
                                } else {
                                    "来自该服务器独立的通话组列表，可在列表内切换"
                                }
                            } else {
                                "连接中切换将立即重新订阅；离线时在下次连接生效"
                            },
                            onClick = { showTgPicker = true },
                            accent = TextPrimary
                        )
                        if (quick.isNotEmpty()) {
                            Spacer(Modifier.height(10.dp))
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .horizontalScroll(rememberScrollState()),
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                for (tg in quick) {
                                    TgQuickChip(
                                        tg = tg,
                                        selected = tg.id == ui.settings.talkgroupId,
                                        favorite = tg.id in ui.settings.favoriteTalkgroupIds,
                                        onClick = { viewModel.selectTalkgroup(tg) }
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(
                            if (ui.settings.masterCustom) {
                                "来源：该自定义服务器独立的通话组列表 · 已加载 ${ui.visibleTalkgroups.size} 个通话组"
                            } else {
                                "来源：api.brandmeister.network/v2/talkgroup · 已加载 ${ui.visibleTalkgroups.size} 个通话组"
                            },
                            color = TextMuted,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                    }
                }
                }

                if (currentPage == SettingsPage.PTT) {
                item {
                    SettingsCard(title = "PTT 按键", subtitle = "选择点按或长按发射方式，或绑定硬件 PTT 按键") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PttModeOption(
                                title = "点按",
                                description = "点按发射，再点停止",
                                selected = ui.settings.pttToggle,
                                onClick = { viewModel.setPttToggleMode(true) },
                                modifier = Modifier.weight(1f)
                            )
                            PttModeOption(
                                title = "长按",
                                description = "按住发射，松开停止",
                                selected = !ui.settings.pttToggle,
                                onClick = { viewModel.setPttToggleMode(false) },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "硬件 PTT 按钮",
                                    color = TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = when {
                                        ui.capturingHardwareKey -> "请按下硬件按键（按返回键取消）"
                                        ui.settings.hardwarePttKeyCode != 0 ->
                                            "当前按键：${hardwarePttKeyLabel(ui.settings.hardwarePttKeyCode)}"
                                        else -> "未设置 · 支持音量键、耳机按键等"
                                    },
                                    color = if (ui.capturingHardwareKey) TextPrimary else TextMuted,
                                    fontSize = 11.sp
                                )
                            }
                            if (ui.settings.hardwarePttKeyCode != 0 && !ui.capturingHardwareKey) {
                                TextButton(onClick = { viewModel.clearHardwarePttKey() }) {
                                    Text("清除设置", color = TextPrimary, fontSize = 12.sp)
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Button(
                            onClick = {
                                if (ui.capturingHardwareKey) {
                                    viewModel.cancelHardwarePttCapture()
                                } else {
                                    viewModel.beginHardwarePttCapture()
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PanelHighest,
                contentColor = TextPrimary,
                            )
                        ) {
                            Text(
                                if (ui.capturingHardwareKey) "取消" else if (ui.settings.hardwarePttKeyCode != 0) "重新设置按键" else "设置PTT按键",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "隐藏 PTT 面板",
                                    color = TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    "隐藏主界面底部的 PTT 面板，仍可使用已设置的硬件 PTT 按键",
                                    color = TextMuted,
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = ui.settings.hidePttPanel,
                                onCheckedChange = { viewModel.setHidePttPanel(it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Ink,
                                    checkedTrackColor = PanelHighest,
                                    checkedBorderColor = Stroke,
                                    uncheckedThumbColor = TextSecondary,
                                    uncheckedTrackColor = Stroke,
                                    uncheckedBorderColor = Stroke
                                )
                            )
                        }
                    }
                }
                }

                if (currentPage == SettingsPage.SCAN) {
                item {
                    SettingsCard(title = "扫描", subtitle = "扫描收藏的通话组，可映射机器物理按键") {
                        Button(
                            onClick = { viewModel.toggleFavoriteScan() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PanelHighest,
                                contentColor = TextPrimary
                            )
                        ) {
                            Text(
                                if (ui.scanningFavorites) "停止扫描" else "开始扫描已标记的通话组",
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Spacer(Modifier.height(6.dp))
                        Text(
                            "按设置的保持时间依次切换已添加扫描图标的通话组，收到通联时暂停切换；需要先连接服务器并在通话组列表中点亮扫描图标。",
                            color = TextMuted,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                        Spacer(Modifier.height(10.dp))
                        Text(
                            "扫描保持时间  ${scanDwell.roundToInt()} 秒",
                            color = TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Slider(
                            value = scanDwell,
                            onValueChange = { scanDwell = it },
                            onValueChangeFinished = {
                                viewModel.setScanDwellSeconds(scanDwell.roundToInt())
                            },
                            valueRange = 2f..30f,
                            steps = 27,
                            colors = sliderColors()
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "物理按键",
                                    color = TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    text = when {
                                        ui.capturingScanKey -> "请按下硬件按键（按返回键取消）"
                                        ui.settings.hardwareScanKeyCode != 0 ->
                                            "当前按键：${hardwarePttKeyLabel(ui.settings.hardwareScanKeyCode)}"
                                        else -> "未设置 · 支持音量键、耳机按键等"
                                    },
                                    color = if (ui.capturingScanKey) TextPrimary else TextMuted,
                                    fontSize = 11.sp
                                )
                            }
                            if (ui.settings.hardwareScanKeyCode != 0 && !ui.capturingScanKey) {
                                TextButton(onClick = { viewModel.clearHardwareScanKey() }) {
                                    Text("清除设置", color = TextPrimary, fontSize = 12.sp)
                                }
                            }
                        }
                        Spacer(Modifier.height(4.dp))
                        Button(
                            onClick = {
                                if (ui.capturingScanKey) {
                                    viewModel.cancelHardwareScanKeyCapture()
                                } else {
                                    viewModel.beginHardwareScanKeyCapture()
                                }
                            },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PanelHighest,
                contentColor = TextPrimary,
                            )
                        ) {
                            Text(
                                if (ui.capturingScanKey) "取消" else if (ui.settings.hardwareScanKeyCode != 0) "重新设置按键" else "设置扫描按键",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                    }
                }
                }

                if (currentPage == SettingsPage.APRS) {
                item {
                    SettingsCard(title = "APRS", subtitle = "通过梅登黑德网格或 GPS 发送 APRS 位置信标") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "语音发射时发送 APRS 信标",
                                    color = TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    "发射语音时自动通过 APRS-IS 附带本机 APRS 位置信标",
                                    color = TextMuted,
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = ui.settings.aprsEnabled,
                                onCheckedChange = { viewModel.setAprsEnabled(it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Ink,
                                    checkedTrackColor = PanelHighest,
                                    uncheckedThumbColor = TextSecondary,
                                    uncheckedTrackColor = Stroke
                                )
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        Text(
                            "位置来源",
                            color = TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(Modifier.height(6.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            PttModeOption(
                                title = "网格",
                                description = "使用梅登黑德网格定位",
                                selected = ui.settings.aprsSource == "grid",
                                onClick = { viewModel.setAprsSource("grid") },
                                modifier = Modifier.weight(1f)
                            )
                            PttModeOption(
                                title = "GPS",
                                description = "使用本机 GPS 定位",
                                selected = ui.settings.aprsSource == "gps",
                                onClick = { viewModel.setAprsSource("gps") },
                                modifier = Modifier.weight(1f)
                            )
                        }
                        if (ui.settings.aprsSource == "grid") {
                            Spacer(Modifier.height(10.dp))
                            OutlinedTextField(
                                value = aprsGridText,
                                onValueChange = {
                                    val clean = it.trim().uppercase().filter { c -> c.isLetterOrDigit() }.take(8)
                                    aprsGridText = clean
                                    viewModel.setAprsGrid(clean)
                                },
                                label = { Text("网格定位（如 PL09mu）", fontSize = 12.sp) },
                                singleLine = true,
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = fieldColors(),
                                keyboardOptions = KeyboardOptions(
                                    capitalization = KeyboardCapitalization.Characters,
                                    imeAction = ImeAction.Done
                                )
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        OutlinedTextField(
                            value = aprsCommentText,
                            onValueChange = {
                                val clean = it.take(43)
                                aprsCommentText = clean
                                viewModel.setAprsComment(clean)
                            },
                            label = { Text("APRS 注释", fontSize = 12.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = fieldColors(),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done)
                        )
                        Spacer(Modifier.height(12.dp))
                        Button(
                            onClick = { viewModel.sendAprsBeacon() },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp),
                            shape = RoundedCornerShape(14.dp),
                            contentPadding = PaddingValues(horizontal = 20.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PanelHighest,
                contentColor = TextPrimary,
                            )
                        ) {
                            Text("立即发送 APRS 信标", fontWeight = FontWeight.Bold, fontSize = 14.sp)
                        }
                        Spacer(Modifier.height(12.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "定时发送 APRS 信标",
                                    color = TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    "按设定间隔自动发送；间隔为 0 分钟时不发送",
                                    color = TextMuted,
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = ui.settings.aprsBeaconAuto,
                                onCheckedChange = { viewModel.setAprsBeaconAuto(it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Ink,
                                    checkedTrackColor = PanelHighest,
                                    uncheckedThumbColor = TextSecondary,
                                    uncheckedTrackColor = Stroke
                                )
                            )
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = aprsBeaconIntervalText,
                            onValueChange = { input ->
                                val digits = input.filter { it.isDigit() }.take(2)
                                aprsBeaconIntervalText = digits
                                viewModel.setAprsBeaconInterval(digits.toIntOrNull() ?: 0)
                            },
                            label = { Text("发送间隔（分钟，0-30）", fontSize = 12.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = fieldColors(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                        if (ui.aprsLastBeacon.isNotBlank()) {
                            Spacer(Modifier.height(10.dp))
                            Text(
                                "最近发送：${ui.aprsLastBeacon}",
                                color = TextMuted,
                                fontSize = 11.sp,
                                lineHeight = 15.sp
                            )
                        }
                    }
                }
                item {
                    SettingsCard(title = "APRS-IS 登录", subtitle = "TCP 登录 APRS-IS 服务器，发送和接收 APRS 位置") {
                        val connected = ui.aprsIsState == "connected"
                        val connecting = ui.aprsIsState == "connecting"
                        // APRS-IS 呼号留空时自动带入配置中的本机呼号
                        LaunchedEffect(ui.settings.callsign, ui.settings.aprsIsCallsign) {
                            if (ui.settings.aprsIsCallsign.isBlank() && ui.settings.callsign.isNotBlank()) {
                                val own = ui.settings.callsign.trim().uppercase()
                                if (own.isNotEmpty()) {
                                    aprsIsCallText = own
                                    viewModel.setAprsIsCallsign(own)
                                }
                            }
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "登录状态",
                                    color = TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    ui.aprsIsDetail,
                                    color = when {
                                        connected -> SignalGreen
                                        connecting -> TextSecondary
                                        ui.aprsIsState == "error" -> Danger
                                        else -> TextMuted
                                    },
                                    fontSize = 11.sp
                                )
                            }
                            Button(
                                onClick = {
                                    if (connected || connecting) viewModel.disconnectAprsIs() else viewModel.connectAprsIs()
                                },
                                modifier = Modifier
                                    .height(46.dp)
                                    .width(96.dp),
                                shape = RoundedCornerShape(14.dp),
                                contentPadding = PaddingValues(horizontal = 0.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PanelHighest,
                contentColor = TextPrimary,
                                )
                            ) {
                                Text(
                                    if (connected || connecting) "断开" else "登录",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }
                        Spacer(Modifier.height(10.dp))
                        // APRS-IS 服务器下拉选择：选中后自动填入地址和端口
                        Box(modifier = Modifier.fillMaxWidth()) {
                            OutlinedButton(
                                onClick = { showAprsServerMenu = true },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(44.dp),
                                shape = RoundedCornerShape(12.dp),
                                border = BorderStroke(1.dp, Stroke),
                                contentPadding = PaddingValues(horizontal = 14.dp)
                            ) {
                                Text(
                                    "APRS 服务器：${aprsIsHostText.ifBlank { "rotate.aprs2.net" }}:${aprsIsPortText.ifBlank { "14580" }}",
                                    color = TextPrimary,
                                    fontSize = 12.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                Icon(
                                    imageVector = Icons.Filled.KeyboardArrowDown,
                                    contentDescription = "选择 APRS 服务器",
                                    tint = TextMuted,
                                    modifier = Modifier.size(18.dp)
                                )
                            }
                            DropdownMenu(
                                expanded = showAprsServerMenu,
                                onDismissRequest = { showAprsServerMenu = false }
                            ) {
                                for ((host, port) in AprsIsServers) {
                                    DropdownMenuItem(
                                        text = {
                                            Text(
                                                "$host : $port",
                                                fontSize = 13.sp,
                                                color = TextPrimary
                                            )
                                        },
                                        onClick = {
                                            showAprsServerMenu = false
                                            aprsIsHostText = host
                                            aprsIsPortText = port.toString()
                                            viewModel.setAprsIsHost(host)
                                            viewModel.setAprsIsPort(port)
                                        }
                                    )
                                }
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = aprsIsHostText,
                            onValueChange = {
                                aprsIsHostText = it
                                viewModel.setAprsIsHost(it)
                            },
                            label = { Text("服务器地址", fontSize = 12.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = fieldColors()
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = aprsIsPortText,
                            onValueChange = { input ->
                                val digits = input.filter { it.isDigit() }.take(5)
                                aprsIsPortText = digits
                                digits.toIntOrNull()?.let { viewModel.setAprsIsPort(it) }
                            },
                            label = { Text("端口", fontSize = 12.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = fieldColors(),
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                        )
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = aprsIsCallText,
                            onValueChange = {
                                val clean = it.trim().uppercase().filter { c -> c.isLetterOrDigit() || c == '-' }.take(12)
                                aprsIsCallText = clean
                                viewModel.setAprsIsCallsign(clean)
                            },
                            label = { Text("APRS-IS 呼号", fontSize = 12.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = fieldColors(),
                            keyboardOptions = KeyboardOptions(
                                capitalization = KeyboardCapitalization.Characters,
                                imeAction = ImeAction.Next
                            )
                        )
                        Spacer(Modifier.height(8.dp))
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            OutlinedTextField(
                                value = aprsIsPassText,
                                onValueChange = {
                                    val clean = it.trim().filter { c -> c.isDigit() || c == '-' }.take(6)
                                    aprsIsPassText = clean
                                    viewModel.setAprsIsPasscode(clean)
                                },
                                label = { Text("Passcode（留空自动生成）", fontSize = 12.sp) },
                                singleLine = true,
                                modifier = Modifier.weight(1f),
                                shape = RoundedCornerShape(12.dp),
                                colors = fieldColors(),
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
                            )
                            Spacer(Modifier.width(8.dp))
                            TextButton(
                                onClick = {
                                    val generated = if (aprsIsCallText.isBlank()) "" else com.hamdmr.app.data.Aprs.passcode(aprsIsCallText).toString()
                                    if (generated.isNotEmpty()) {
                                        aprsIsPassText = generated
                                        viewModel.setAprsIsPasscode(generated)
                                    }
                                }
                            ) {
                                Text("生成", color = TextPrimary, fontSize = 12.sp)
                            }
                        }
                        Spacer(Modifier.height(8.dp))
                        OutlinedTextField(
                            value = aprsIsFilterText,
                            onValueChange = {
                                aprsIsFilterText = it
                                viewModel.setAprsIsFilter(it)
                            },
                            label = { Text("过滤规则（可选，如 r/35.0/105.0/500）", fontSize = 12.sp) },
                            singleLine = true,
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = fieldColors()
                        )
                        Spacer(Modifier.height(10.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "启动软件自动登录 APRS-IS",
                                    color = TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                            }
                            Switch(
                                checked = ui.settings.aprsIsAutoConnect,
                                onCheckedChange = { viewModel.setAprsIsAutoConnect(it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Ink,
                                    checkedTrackColor = PanelHighest,
                                    uncheckedThumbColor = TextSecondary,
                                    uncheckedTrackColor = Stroke
                                )
                            )
                        }
                    }
                }
                }

                if (currentPage == SettingsPage.AUDIO) {
                item {
                    SettingsCard(title = "音频", subtitle = "增益与发射尾音") {
                        CallPanelToggle(
                            title = "录音",
                            subtitle = "打开后顶部显示录音按钮，录音保存到系统下载目录 Download/record",
                            checked = ui.settings.recordingEnabled,
                            onCheckedChange = { viewModel.setRecordingEnabled(it) }
                        )
                        Spacer(Modifier.height(14.dp))
                        val rxAuto = ui.settings.rxAutoGain
                        // 接收增益范围固定 ±6dB
                        val rxDbRange = -6f..6f

                        // 把已保存的倍数转成 dB
                        var rxGainDb by remember(ui.settings.rxGain) {
                            mutableStateOf((20 * kotlin.math.log10(ui.settings.rxGain.coerceAtLeast(0.001f))).coerceIn(rxDbRange.start, rxDbRange.endInclusive))
                        }

                        // 开关切换时，把滑块数值同步到新范围
                        LaunchedEffect(rxAuto) {
                            rxGainDb = rxGainDb.coerceIn(rxDbRange.start, rxDbRange.endInclusive)
                        }

                        val txAuto = ui.settings.micAutoGain
                        // 发射增益范围固定 ±6dB
                        val txDbRange = -6f..6f
                        var txGainDb by remember(ui.settings.micGain) {
                            mutableStateOf((20 * kotlin.math.log10(ui.settings.micGain.coerceAtLeast(0.001f))).coerceIn(txDbRange.start, txDbRange.endInclusive))
                        }

                        // 发射增益 + 自动平衡开关
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (txAuto) "发射增益  自动平衡" else "发射增益  ${"%+.1f".format(txGainDb)}dB",
                                color = TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("自动平衡", color = TextMuted, fontSize = 11.sp)
                            Spacer(Modifier.width(4.dp))
                            Switch(
                                checked = txAuto,
                                onCheckedChange = {
                                    val txGain = 10.0.pow((txGainDb / 20f).toDouble()).toFloat()
                                    val rxGain = 10.0.pow((rxGainDb / 20f).toDouble()).toFloat()
                                    viewModel.updateGains(txGain, rxGain, it, rxAuto)
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Ink,
                                    checkedTrackColor = PanelHighest,
                                    checkedBorderColor = Stroke,
                                    uncheckedThumbColor = TextSecondary,
                                    uncheckedTrackColor = Stroke,
                                    uncheckedBorderColor = Stroke
                                )
                            )
                        }
                        Slider(
                            value = txGainDb,
                            onValueChange = { txGainDb = it },
                            onValueChangeFinished = {
                                txGainDb = txGainDb.coerceIn(txDbRange.start, txDbRange.endInclusive)
                                val txGain = 10.0.pow((txGainDb / 20f).toDouble()).toFloat()
                                val rxGain = 10.0.pow((rxGainDb / 20f).toDouble()).toFloat()
                                viewModel.updateGains(txGain, rxGain, txAuto, rxAuto)
                            },
                            enabled = !txAuto,
                            valueRange = txDbRange,
                            steps = 11,
                            colors = sliderColors()
                        )
                        Spacer(Modifier.height(4.dp))

                        // 接收增益 + 自动平衡开关
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                if (rxAuto) "接收增益  自动平衡" else "接收增益  ${"%+.1f".format(rxGainDb)}dB",
                                color = TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                modifier = Modifier.weight(1f)
                            )
                            Spacer(Modifier.width(8.dp))
                            Text("自动平衡", color = TextMuted, fontSize = 11.sp)
                            Spacer(Modifier.width(4.dp))
                            Switch(
                                checked = rxAuto,
                                onCheckedChange = {
                                    val txGain = 10.0.pow((txGainDb / 20f).toDouble()).toFloat()
                                    val rxGain = 10.0.pow((rxGainDb / 20f).toDouble()).toFloat()
                                    viewModel.updateGains(txGain, rxGain, txAuto, it)
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Ink,
                                    checkedTrackColor = PanelHighest,
                                    checkedBorderColor = Stroke,
                                    uncheckedThumbColor = TextSecondary,
                                    uncheckedTrackColor = Stroke,
                                    uncheckedBorderColor = Stroke
                                )
                            )
                        }
                        Slider(
                            value = rxGainDb,
                            onValueChange = { rxGainDb = it },
                            onValueChangeFinished = {
                                rxGainDb = rxGainDb.coerceIn(rxDbRange.start, rxDbRange.endInclusive)
                                val txGain = 10.0.pow((txGainDb / 20f).toDouble()).toFloat()
                                val rxGain = 10.0.pow((rxGainDb / 20f).toDouble()).toFloat()
                                viewModel.updateGains(txGain, rxGain, txAuto, rxAuto)
                            },
                            enabled = !rxAuto,
                            valueRange = rxDbRange,
                            steps = 11,
                            colors = sliderColors()
                        )
                        Spacer(Modifier.height(14.dp))

                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "尾音",
                                    color = TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    "发射语音结束后，连续发送所选尾音再结束本次通联",
                                    color = TextMuted,
                                    fontSize = 11.sp
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = ui.settings.tailToneEnabled,
                                onCheckedChange = { viewModel.setTailToneEnabled(it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Ink,
                                    checkedTrackColor = PanelHighest,
                                    checkedBorderColor = Stroke,
                                    uncheckedThumbColor = TextSecondary,
                                    uncheckedTrackColor = Stroke,
                                    uncheckedBorderColor = Stroke
                                )
                            )
                        }
                        if (ui.settings.tailToneEnabled) {
                            var tailExpanded by remember { mutableStateOf(false) }
                            val customAudios = ui.settings.tailToneCustomAudios
                            val customSelected = ui.settings.tailToneType == "CUSTOM" &&
                                ui.settings.tailToneCustomPath.isNotBlank()
                            val selectedCustomName = customAudios.firstOrNull {
                                it.path == ui.settings.tailToneCustomPath
                            }?.name
                            val tailLabel = if (customSelected) {
                                selectedCustomName ?: "已选音频"
                            } else {
                                TailTones.options.firstOrNull {
                                    it.first == ui.settings.tailToneType
                                }?.second ?: "公鸡叫声"
                            }
                            val tonePicker = rememberLauncherForActivityResult(
                                ActivityResultContracts.OpenDocument()
                            ) { uri -> if (uri != null) viewModel.importTailToneCustom(uri) }
                            Spacer(Modifier.height(8.dp))
                            Box(Modifier.fillMaxWidth()) {
                                OutlinedButton(
                                    onClick = { tailExpanded = true },
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Text(
                                        tailLabel,
                                        color = TextPrimary,
                                        modifier = Modifier.weight(1f)
                                    )
                                    Icon(Icons.Filled.KeyboardArrowDown, null, tint = TextSecondary)
                                }
                                DropdownMenu(
                                    expanded = tailExpanded,
                                    onDismissRequest = { tailExpanded = false },
                                    containerColor = PanelHigh
                                ) {
                                    customAudios.forEach { audio ->
                                        val isSelected = customSelected &&
                                            audio.path == ui.settings.tailToneCustomPath
                                        DropdownMenuItem(
                                            text = {
                                                Text(
                                                    if (isSelected) "✓ ${audio.name}" else audio.name,
                                                    color = TextPrimary
                                                )
                                            },
                                            onClick = {
                                                viewModel.setTailToneCustomSelected(audio.path)
                                                tailExpanded = false
                                            },
                                            trailingIcon = {
                                                IconButton(onClick = {
                                                    viewModel.deleteTailToneCustom(audio.path)
                                                }) {
                                                    Icon(
                                                        Icons.Filled.DeleteOutline,
                                                        contentDescription = "删除",
                                                        tint = Color(0xFFE05555)
                                                    )
                                                }
                                            }
                                        )
                                    }
                                    TailTones.options.forEach { (id, label) ->
                                        DropdownMenuItem(
                                            text = { Text(label, color = TextPrimary) },
                                            onClick = {
                                                viewModel.setTailToneType(id)
                                                tailExpanded = false
                                            }
                                        )
                                    }
                                }
                            }
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = { tonePicker.launch(arrayOf("audio/*")) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PanelHighest,
                contentColor = TextPrimary,
                                )
                            ) {
                                Text("上传自定义音频", fontSize = 14.sp, fontWeight = FontWeight.Bold)
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "支持常见音频格式（mp3 / wav / m4a / aac / ogg / flac 等），可上传多个，按原始声音播放，列表内可删除；MDC1200 信令携带本机 DMR ID 作为识别码。",
                                color = TextMuted,
                                fontSize = 11.sp,
                                lineHeight = 15.sp
                            )
                            Spacer(Modifier.height(12.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        "尾音音量",
                                        color = TextPrimary,
                                        fontSize = 13.sp,
                                        fontWeight = FontWeight.Medium
                                    )
                                    Text(
                                        "尾音发送音量，默认 100%",
                                        color = TextMuted,
                                        fontSize = 11.sp
                                    )
                                }
                                Text(
                                    "${ui.settings.tailToneVolume}%",
                                    color = TextPrimary,
                                    fontSize = 12.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Slider(
                                value = ui.settings.tailToneVolume.toFloat(),
                                onValueChange = { viewModel.setTailToneVolume(it.roundToInt()) },
                                valueRange = 50f..200f,
                                steps = 29,
                                colors = sliderColors()
                            )
                            Spacer(Modifier.height(8.dp))
                            Text(
                                "尾音时长",
                                color = TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                "尾音最长播放时间，最长 5 秒",
                                color = TextMuted,
                                fontSize = 11.sp
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(1, 2, 3, 4, 5).forEach { seconds ->
                                    val selected = ui.settings.tailToneSeconds == seconds
                                    Text(
                                        text = "${seconds}秒",
                                        color = if (selected) TextPrimary else TextSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (selected) PanelHighest else PanelHigh)
                                            .clickable { viewModel.setTailToneSeconds(seconds) }
                                            .padding(horizontal = 12.dp, vertical = 6.dp)
                                    )
                                }
                            }
                            Spacer(Modifier.height(6.dp))
                            Text(
                                "公鸡、牛叫声为真实录音（Wikimedia Commons 自由许可），播放时自动截取能量最强的片段；自定义音频按原始声音完整播放。",
                                color = TextMuted,
                                fontSize = 10.sp,
                                lineHeight = 14.sp
                            )
                        }
                    }
                }
                }

                if (currentPage == SettingsPage.DMR_DATA) {
                item {
                    SettingsCard(title = "DMR 数据", subtitle = "手动更新主服务器、通话组与 DMR ID 数据") {
                        DmrDataUpdateItem(
                            title = "更新主服务器",
                            status = ui.mastersDownload,
                            lastUpdateAt = ui.settings.lastMastersUpdateAt,
                            onClick = { viewModel.updateMastersNow() }
                        )
                        Spacer(Modifier.height(14.dp))
                        DmrDataUpdateItem(
                            title = "更新通话组",
                            status = ui.talkgroupsDownload,
                            lastUpdateAt = ui.settings.lastTalkgroupsUpdateAt,
                            onClick = { viewModel.updateTalkgroupsNow() }
                        )
                        Spacer(Modifier.height(14.dp))
                        DmrDataUpdateItem(
                            title = "更新 DMR ID",
                            status = ui.dmrIdDownload,
                            lastUpdateAt = ui.settings.lastDmrUpdateAt,
                            onClick = { viewModel.updateDmrIdNow() }
                        )
                        Spacer(Modifier.height(18.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "每 24 小时自动更新",
                                    color = TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    "开启后每 24 小时自动更新服务器、通话组和 DMR ID，并保留最近更新时间",
                                    color = TextMuted,
                                    fontSize = 11.sp,
                                    lineHeight = 15.sp
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = ui.settings.autoUpdate24h,
                                onCheckedChange = { viewModel.setAutoUpdate24h(it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Ink,
                                    checkedTrackColor = PanelHighest,
                                    uncheckedThumbColor = TextSecondary,
                                    uncheckedTrackColor = Stroke
                                )
                            )
                        }
                    }
                }
                }

                if (currentPage == SettingsPage.CACHE) {
                item {
                    SettingsCard(
                        title = "地图缓存",
                        subtitle = "GPS / APRS / DMR ID 定位共用，可手动删除"
                    ) {
                        Text(
                            "已缓存 ${ui.mapCacheCount} 条地图定位信息；DMR ID 城市含空格时会去除空格识别并记住结果",
                            color = TextMuted,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "缓存文件大小：${formatDataSize(ui.mapCacheBytes)}",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { viewModel.clearMapCache() },
                            enabled = ui.mapCacheCount > 0,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PanelHighest,
                contentColor = TextPrimary,
                            )
                        ) {
                            Text(
                                text = if (ui.mapCacheCount > 0) "删除地图缓存" else "暂无地图缓存",
                                color = if (ui.mapCacheCount > 0) Danger else TextMuted,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
                item {
                    SettingsCard(
                        title = "中文城市缓存",
                        subtitle = "按 DMR ID 保存已识别的中文城市与省份，可手动删除"
                    ) {
                        Text(
                            "已缓存 ${ui.chineseCityCacheCount} 条中文城市信息",
                            color = TextMuted,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "缓存文件大小：${formatDataSize(ui.chineseCityCacheBytes)}",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { viewModel.clearChineseCityCache() },
                            enabled = ui.chineseCityCacheCount > 0,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PanelHighest,
                contentColor = TextPrimary,
                            )
                        ) {
                            Text(
                                text = if (ui.chineseCityCacheCount > 0) "删除中文城市缓存" else "暂无中文城市缓存",
                                color = if (ui.chineseCityCacheCount > 0) Danger else TextMuted,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
                item {
                    SettingsCard(
                        title = "通联记录缓存",
                        subtitle = "保存的通联记录，可手动删除"
                    ) {
                        Text(
                            "已缓存 ${ui.callLog.size} 条通联记录",
                            color = TextMuted,
                            fontSize = 11.sp,
                            lineHeight = 16.sp
                        )
                        Spacer(Modifier.height(4.dp))
                        Text(
                            "缓存文件大小：${formatDataSize(ui.callLogCacheBytes)}",
                            color = TextSecondary,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium
                        )
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { viewModel.clearLog() },
                            enabled = ui.callLog.isNotEmpty(),
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PanelHighest,
                contentColor = TextPrimary,
                            )
                        ) {
                            Text(
                                text = if (ui.callLog.isNotEmpty()) "删除通联记录缓存" else "暂无通联记录缓存",
                                color = if (ui.callLog.isNotEmpty()) Danger else TextMuted,
                                fontWeight = FontWeight.Bold,
                                fontSize = 14.sp
                            )
                        }
                    }
                }
                }

                if (currentPage == SettingsPage.CALL_PANEL) {
                item {
                    SettingsCard(title = "通联面板", subtitle = "选择通联信息面板中显示的内容") {
                        CallPanelToggle(
                            title = "计时器",
                            subtitle = "显示本次通联的持续时间",
                            checked = ui.settings.callPanelTimer,
                            onCheckedChange = { viewModel.setCallPanelTimer(it) }
                        )
                        Spacer(Modifier.height(14.dp))
                        CallPanelToggle(
                            title = "别名显示",
                            subtitle = "显示对方或本机发射时携带的 Talker Alias",
                            checked = ui.settings.callPanelAlias,
                            onCheckedChange = { viewModel.setCallPanelAlias(it) }
                        )
                        Spacer(Modifier.height(14.dp))
                        CallPanelToggle(
                            title = "中文城市",
                            subtitle = "根据 DMR ID 城市显示中文城市与省份，并与别名按设定间隔交替",
                            checked = ui.settings.callPanelChineseCity,
                            onCheckedChange = { viewModel.setCallPanelChineseCity(it) }
                        )
                        Spacer(Modifier.height(14.dp))
                        CallPanelToggle(
                            title = "呼号显示",
                            subtitle = "左上角标题显示本机呼号（关闭时显示 HamDMR）",
                            checked = ui.settings.callsignDisplay,
                            onCheckedChange = { viewModel.setCallsignDisplay(it) }
                        )
                        Spacer(Modifier.height(14.dp))
                        Column {
                            Text(
                                "交替显示时间",
                                color = TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                            Text(
                                "别名与中文城市、距离与方位角、天气预报与温度的切换间隔",
                                color = TextMuted,
                                fontSize = 11.sp
                            )
                            Spacer(Modifier.height(8.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                listOf(1 to "1秒", 2 to "2秒", 3 to "3秒", 5 to "5秒").forEach { (seconds, label) ->
                                    val selected = ui.settings.panelAlternateSeconds == seconds
                                    Text(
                                        text = label,
                                        color = if (selected) TextPrimary else TextSecondary,
                                        fontSize = 12.sp,
                                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                                        modifier = Modifier
                                            .clip(RoundedCornerShape(10.dp))
                                            .background(if (selected) PanelHighest else PanelHigh)
                                            .clickable { viewModel.setPanelAlternateSeconds(seconds) }
                                            .padding(horizontal = 14.dp, vertical = 6.dp)
                                    )
                                }
                            }
                        }
                    }
                }
                }

                if (currentPage == SettingsPage.BACKGROUND) {
                item {
                    SettingsCard(title = "后台运行", subtitle = "忽略电池优化，避免后台限制网络导致连接中断") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "忽略电池优化",
                                    color = TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    "避免系统在后台限制网络导致连接中断",
                                    color = TextMuted,
                                    fontSize = 11.sp
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = ui.settings.ignoreBatteryOptimization,
                                onCheckedChange = { checked ->
                                    viewModel.setIgnoreBatteryOptimization(checked)
                                    if (checked) {
                                        try {
                                            val pm = context.getSystemService(Context.POWER_SERVICE) as PowerManager
                                            if (!pm.isIgnoringBatteryOptimizations(context.packageName)) {
                                                context.startActivity(
                                                    Intent(
                                                        AndroidSettings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                                                        Uri.parse("package:${context.packageName}")
                                                    )
                                                )
                                            }
                                        } catch (_: Throwable) {
                                            runCatching {
                                                context.startActivity(
                                                    Intent(AndroidSettings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                                                )
                                            }
                                        }
                                    }
                                },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Ink,
                                    checkedTrackColor = PanelHighest,
                                    checkedBorderColor = Stroke,
                                    uncheckedThumbColor = TextSecondary,
                                    uncheckedTrackColor = Stroke,
                                    uncheckedBorderColor = Stroke
                                )
                            )
                        }
                    }
                }
                }

                if (currentPage == SettingsPage.KEEP_SCREEN) {
                item {
                    SettingsCard(title = "屏幕常亮", subtitle = "使用软件时保持屏幕常亮") {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text(
                                    "保持屏幕常亮",
                                    color = TextPrimary,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Medium
                                )
                                Text(
                                    "开启后使用软件期间屏幕不会自动熄灭",
                                    color = TextMuted,
                                    fontSize = 11.sp
                                )
                            }
                            Spacer(Modifier.width(8.dp))
                            Switch(
                                checked = ui.settings.keepScreenOn,
                                onCheckedChange = { viewModel.setKeepScreenOn(it) },
                                colors = SwitchDefaults.colors(
                                    checkedThumbColor = Ink,
                                    checkedTrackColor = PanelHighest,
                                    checkedBorderColor = Stroke,
                                    uncheckedThumbColor = TextSecondary,
                                    uncheckedTrackColor = Stroke,
                                    uncheckedBorderColor = Stroke
                                )
                            )
                        }
                    }
                }
                }

                if (currentPage == SettingsPage.ABOUT) {
                item {
                    SettingsCard(title = "协议与声码器", subtitle = "HamDMR 技术信息") {
                        InfoLine("协议", "Open DMR Terminal Protocol（ODTP / Rewind）")
                        InfoLine("语音帧", "AMBE+2 3600×2450，每包 3 帧 / 60 ms，DMR 72-bit 空中帧")
                        InfoLine(
                            "声码器",
                            if (AmbeCodec.isAvailable) "mbelib-neo ${AmbeCodec.version()}（AMBE+2 编解码）"
                            else "不可用：${AmbeCodec.unavailableReason ?: "native 库未加载"}"
                        )
                        InfoLine("官方数据", "RadioID DMR 用户库（呼号）· BrandMeister API（主服务器、通话组）")
                        InfoLine("信号强度", "解码/采集 PCM 的 RMS 电平（dBFS）；ODTP 不携带射频 RSSI")
                        InfoLine("隐私", "密码仅保存在本机，用于 SHA-256 挑战应答，不发送到其他服务器")
                    }
                }
                }

                if (currentPage == SettingsPage.APP_ABOUT) {
                item {
                    // 应用图标（板块上方，独立显示）
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.Center,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Icon(
                            painter = androidx.compose.ui.res.painterResource(id = com.hamdmr.app.R.drawable.ic_launcher_foreground),
                            contentDescription = null,
                            tint = Color.Unspecified,
                            modifier = Modifier
                                .size(72.dp)
                                .clip(RoundedCornerShape(16.dp))
                                .background(Panel)
                        )
                    }
                }
                item {
                    SettingsCard(title = "关于", subtitle = "HamDMR") {
                        InfoLine("版本", appVersionName(context))
                        InfoLine("作者", "BH6BGF（微信同号）")
                        InfoLine("邮箱", "huzuwei@msn.com")
                        Spacer(Modifier.height(10.dp))
                        Row(modifier = Modifier.padding(vertical = 4.dp)) {
                            Text(
                                "下载地址",
                                color = TextMuted,
                                fontSize = 11.sp,
                                modifier = Modifier.width(58.dp)
                            )
                            Text(
                                "https://github.com/joe-hu9/HamDMR/releases/",
                                color = TextPrimary,
                                fontSize = 12.sp,
                                lineHeight = 17.sp,
                                modifier = Modifier
                                    .weight(1f)
                                    .clickable {
                                        val intent = Intent(
                                            Intent.ACTION_VIEW,
                                            Uri.parse("https://github.com/joe-hu9/HamDMR/releases/")
                                        )
                                        context.startActivity(intent)
                                    }
                            )
                        }
                        Spacer(Modifier.height(10.dp))
                        Button(
                            onClick = { viewModel.checkForUpdate(manual = true) },
                            enabled = !ui.updateStatus.checking,
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(46.dp),
                            shape = RoundedCornerShape(14.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PanelHighest,
                contentColor = TextPrimary,
                            )
                        ) {
                            Text(
                                if (ui.updateStatus.checking) "正在检查更新..." else "检查更新",
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        if (ui.updateStatus.checked) {
                            Spacer(Modifier.height(8.dp))
                            Text(
                                if (ui.updateStatus.hasUpdate) {
                                    "发现新版本 v${ui.updateStatus.latestVersion}（当前 v${appVersionName(context)}）"
                                } else {
                                    "当前已是最新版本"
                                },
                                color = if (ui.updateStatus.hasUpdate) TextPrimary else TextMuted,
                                fontSize = 12.sp
                            )
                        }
                        if (ui.updateStatus.hasUpdate) {
                            Spacer(Modifier.height(8.dp))
                            Button(
                                onClick = { viewModel.downloadUpdateApk() },
                                enabled = !ui.updateStatus.downloading,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .height(46.dp),
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = PanelHighest,
                contentColor = TextPrimary,
                                )
                            ) {
                                val percent = if (ui.updateStatus.downloading && ui.updateStatus.total > 0) {
                                    " ${(ui.updateStatus.downloaded * 100 / ui.updateStatus.total)}%"
                                } else {
                                    ""
                                }
                                Text(
                                    if (ui.updateStatus.downloading) "正在下载$percent" else "下载并安装",
                                    fontSize = 14.sp,
                                    fontWeight = FontWeight.Bold
                                )
                            }
                            Spacer(Modifier.height(4.dp))
                            Text(
                                "下载完成后自动弹出安装界面，点击“安装”即可完成更新",
                                color = TextMuted,
                                fontSize = 11.sp,
                                lineHeight = 15.sp
                            )
                        }
                    }
                }
                }
            }
        }
    }

    if (showMasterPicker) {
        MasterPickerDialog(
            current = ui.settings,
            masters = ui.settings.customMasters + ui.masters,
            onDismiss = { showMasterPicker = false },
            onSelect = { master ->
                viewModel.selectMaster(master)
                showMasterPicker = false
            },
            onEditCustom = { master ->
                showMasterPicker = false
                editingCustomServer = master
            },
            onDeleteCustom = { master ->
                viewModel.deleteCustomMaster(master.id)
            }
        )
    }

    if (showCustomServerDialog || editingCustomServer != null) {
        val editing = editingCustomServer
        CustomServerConfigDialog(
            existing = editing,
            onDismiss = {
                showCustomServerDialog = false
                editingCustomServer = null
            },
            onSave = { name, address, port, password, staticGroups, timeslot ->
                if (editing != null) {
                    viewModel.updateCustomMaster(
                        editing.id, name, address, port, password, staticGroups, timeslot
                    )
                } else {
                    viewModel.saveCustomMaster(
                        name, address, port, password, staticGroups, timeslot
                    )
                }
                showCustomServerDialog = false
                editingCustomServer = null
            }
        )
    }

    if (showTgPicker) {
        TalkgroupPickerDialog(
            currentId = ui.displayedTalkgroupId,
            talkgroups = ui.visibleTalkgroups,
            favoriteIds = ui.settings.favoriteTalkgroupIds,
            scanIds = ui.settings.scanTalkgroupIds,
            customIds = if (ui.settings.masterCustom) {
                ui.visibleTalkgroups.map { it.id }.toSet()
            } else {
                ui.settings.customTalkgroups.map { it.id }.toSet()
            },
            onToggleFavorite = { viewModel.toggleFavoriteTalkgroup(it.id) },
            onToggleScan = { viewModel.toggleScanTalkgroup(it.id) },
            onAddCustom = { id, name -> viewModel.addCustomTalkgroup(id, name) },
            onEditCustom = { oldId, newId, name -> viewModel.updateCustomTalkgroup(oldId, newId, name) },
            onRemoveCustom = { viewModel.removeCustomTalkgroup(it.id) },
            onDismiss = { showTgPicker = false },
            onSelect = { tg ->
                viewModel.selectTalkgroup(tg)
                showTgPicker = false
            }
        )
    }
    }
}

@Composable
private fun SettingsMenu(ui: UiState, onSelect: (SettingsPage) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SettingsMenuItem(
            title = "账号与连接",
            subtitle = "配置 · 连接服务器",
            onClick = { onSelect(SettingsPage.GROUP_ACCOUNT) },
            bordered = true,
            icon = Icons.Filled.Person
        )
        SettingsMenuItem(
            title = "通联与音频",
            subtitle = "PTT 按键 · 扫描 · APRS · 音频",
            onClick = { onSelect(SettingsPage.GROUP_AV) },
            bordered = true,
            icon = Icons.Filled.Mic
        )
        SettingsMenuItem(
            title = "显示",
            subtitle = "主题 · 地图 · 通联面板 · 屏幕常亮",
            onClick = { onSelect(SettingsPage.GROUP_DISPLAY) },
            bordered = true,
            icon = Icons.Filled.Palette
        )
        SettingsMenuItem(
            title = "数据",
            subtitle = "DMR 数据 · 缓存 · 录音",
            onClick = { onSelect(SettingsPage.GROUP_DATA) },
            bordered = true,
            icon = Icons.Filled.Storage
        )
        SettingsMenuItem(
            title = "系统与信息",
            subtitle = "后台运行 · 协议与声码器 · 关于",
            onClick = { onSelect(SettingsPage.GROUP_SYS) },
            bordered = true,
            icon = Icons.Filled.Settings
        )
    }
}

/** APRS-IS 常用服务器（均实测可登录，端口统一 14580） */
private val AprsIsServers = listOf(
    "china.aprs2.net" to 14580,
    "rotate.aprs2.net" to 14580,
    "asia.aprs2.net" to 14580,
    "euro.aprs2.net" to 14580,
    "noam.aprs2.net" to 14580,
    "soam.aprs2.net" to 14580,
    "aunz.aprs2.net" to 14580
)

@Composable
private fun CallPanelToggle(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, color = TextPrimary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(subtitle, color = TextMuted, fontSize = 11.sp, lineHeight = 15.sp)
        }
        Spacer(Modifier.width(8.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = SwitchDefaults.colors(
                checkedThumbColor = Ink,
                checkedTrackColor = PanelHighest,
                checkedBorderColor = Stroke,
                uncheckedThumbColor = TextSecondary,
                uncheckedTrackColor = Stroke,
                uncheckedBorderColor = Stroke
            )
        )
    }
}

private fun formatDataSize(bytes: Long): String {
    if (bytes <= 0L) return "0 B"
    return when {
        bytes >= 1024L * 1024L -> String.format(java.util.Locale.US, "%.2f MB", bytes / (1024.0 * 1024.0))
        bytes >= 1024L -> String.format(java.util.Locale.US, "%.1f KB", bytes / 1024.0)
        else -> "$bytes B"
    }
}

private fun formatUpdateTime(timestamp: Long): String {
    if (timestamp <= 0L) return "尚未更新"
    return java.text.SimpleDateFormat("yyyy-MM-dd HH:mm", java.util.Locale.getDefault())
        .format(java.util.Date(timestamp))
}

@Composable
private fun DmrDataUpdateItem(
    title: String,
    status: DownloadStatus,
    lastUpdateAt: Long,
    onClick: () -> Unit
) {
    val sizeText = if (status.total > 0L) formatDataSize(status.total) else formatDataSize(status.downloaded)
    val statusText = if (status.active) {
        val percent = if (status.total > 0L) ((status.downloaded * 100 / status.total).coerceIn(0, 100)) else 0
        "正在下载 ${percent}% · ${formatDataSize(status.downloaded)} / $sizeText"
    } else {
        "点击下载更新"
    }
    val sizeSuffix = if (status.lastSize > 0L) " · ${formatDataSize(status.lastSize)}" else ""
    Column {
        Button(
            onClick = onClick,
            enabled = !status.active,
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp),
            shape = RoundedCornerShape(12.dp),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = PanelHighest,
                contentColor = TextPrimary,
                disabledContainerColor = PanelHigh,
                disabledContentColor = TextMuted
            )
        ) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                Text(title, fontWeight = FontWeight.Bold, fontSize = 13.sp)
                Text(statusText, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            "最近更新时间：${formatUpdateTime(lastUpdateAt)}$sizeSuffix",
            color = TextMuted,
            fontSize = 11.sp
        )
    }
}

@Composable
private fun SettingsMenuItem(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    bordered: Boolean = false,
    icon: androidx.compose.ui.graphics.vector.ImageVector? = null
) {
    val row: @Composable () -> Unit = {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(12.dp))
                .clickable(onClick = onClick)
                .padding(horizontal = 4.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            if (icon != null) {
                Icon(
                    icon,
                    contentDescription = null,
                    tint = TextPrimary,
                    modifier = Modifier.size(32.dp).padding(end = 6.dp)
                )
            }
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    color = TextPrimary,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold
                )
                Spacer(Modifier.height(2.dp))
                Text(
                    subtitle,
                    color = TextMuted,
                    fontSize = 11.sp,
                    lineHeight = 15.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Spacer(Modifier.width(8.dp))
            Icon(
                Icons.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = TextMuted
            )
        }
    }
    if (bordered) {
        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = RoundedCornerShape(24.dp),
            color = Panel,
            border = BorderStroke(1.dp, Stroke.copy(alpha = 0.65f))
        ) {
            Box(Modifier.padding(horizontal = 8.dp, vertical = 4.dp)) { row() }
        }
    } else {
        row()
    }
}

private fun quickTalkgroups(all: List<Talkgroup>, favorites: List<Int>): List<Talkgroup> {
    val preferredIds = listOf(91, 460, 46001, 46002)
    val result = ArrayList<Talkgroup>()
    val added = HashSet<Int>()
    for (id in favorites + preferredIds) {
        if (!added.add(id)) continue
        val found = all.firstOrNull { it.id == id }
        result += found ?: when (id) {
            91 -> Talkgroup(91, "World-wide")
            460 -> Talkgroup(460, "China")
            46001 -> Talkgroup(46001, "National Multi mode")
            46002 -> Talkgroup(46002, "China Section #2")
            else -> Talkgroup(id, "TG $id")
        }
    }
    return result
}

@Composable
private fun PttModeOption(
    title: String,
    description: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) PanelHighest else PanelHigh)
            .border(1.dp, if (selected) TextPrimary else Stroke, RoundedCornerShape(12.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Text(
            title,
            color = if (selected) TextPrimary else TextSecondary,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
        )
        Spacer(Modifier.height(2.dp))
        Text(
            description,
            color = TextMuted,
            fontSize = 10.sp,
            lineHeight = 14.sp,
            textAlign = TextAlign.Center
        )
    }
}

@Composable
private fun SettingsCard(
    title: String,
    subtitle: String? = null,
    trailing: (@Composable () -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(24.dp),
        color = Panel,
        border = BorderStroke(1.dp, Stroke.copy(alpha = 0.65f))
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(title, color = TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
                    if (subtitle != null) {
                        Text(subtitle, color = TextMuted, fontSize = 11.sp)
                    }
                }
                trailing?.invoke()
            }
            Spacer(Modifier.height(12.dp))
            content()
        }
    }
}

@Composable
private fun SelectorCard(
    eyebrow: String,
    title: String,
    detail: String,
    onClick: () -> Unit,
    accent: Color = Teal
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(16.dp))
            .background(PanelHigh)
            .border(1.dp, Stroke.copy(alpha = 0.7f), RoundedCornerShape(16.dp))
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                eyebrow,
                color = accent,
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
                fontWeight = FontWeight.Bold,
                letterSpacing = 0.6.sp
            )
            Text(
                title,
                color = TextPrimary,
                fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(2.dp))
            Text(
                detail,
                color = TextMuted,
                fontSize = 11.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        Spacer(Modifier.width(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("更换", color = TextPrimary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
            Icon(Icons.Filled.KeyboardArrowRight, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(18.dp))
        }
    }
}

@Composable
private fun TgQuickChip(tg: Talkgroup, selected: Boolean, favorite: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(if (selected) PanelHighest else PanelHigh)
            .border(
                1.dp,
                if (selected) TextPrimary else Stroke.copy(alpha = 0.7f),
                RoundedCornerShape(50)
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 11.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (favorite) {
            Icon(
                Icons.Filled.Star,
                contentDescription = "已收藏",
                tint = TextPrimary,
                modifier = Modifier.size(12.dp)
            )
            Spacer(Modifier.width(3.dp))
        }
        Text(
            "TG ${tg.id}",
            color = if (selected) TextPrimary else TextSecondary,
            fontFamily = FontFamily.Monospace,
            fontSize = 11.sp,
            fontWeight = FontWeight.Bold
        )
        if (selected) {
            Spacer(Modifier.width(4.dp))
            Icon(Icons.Filled.Check, contentDescription = null, tint = TextPrimary, modifier = Modifier.size(13.dp))
        }
    }
}

@Composable
private fun InfoLine(label: String, value: String) {
    Row(modifier = Modifier.padding(vertical = 4.dp)) {
        Text(
            label,
            color = TextMuted,
            fontSize = 11.sp,
            modifier = Modifier.width(58.dp)
        )
        Text(
            value,
            color = TextSecondary,
            fontSize = 12.sp,
            lineHeight = 17.sp,
            modifier = Modifier.weight(1f)
        )
    }
}

@Composable
private fun fieldColors() = OutlinedTextFieldDefaults.colors(
    focusedTextColor = TextPrimary,
    unfocusedTextColor = TextPrimary,
    focusedBorderColor = TextPrimary,
    unfocusedBorderColor = Stroke,
    focusedLabelColor = TextPrimary,
    unfocusedLabelColor = TextSecondary,
    cursorColor = TextPrimary,
    selectionColors = androidx.compose.foundation.text.selection.TextSelectionColors(
        handleColor = TextPrimary,
        backgroundColor = TextPrimary.copy(alpha = 0.25f)
    ),
    focusedContainerColor = Color.Transparent,
    unfocusedContainerColor = Color.Transparent,
    errorBorderColor = Danger,
    errorLabelColor = Danger,
    errorCursorColor = Danger,
    errorTextColor = TextPrimary
)

@Composable
private fun sliderColors() = SliderDefaults.colors(
    thumbColor = TextPrimary,
    activeTrackColor = PanelHighest,
    inactiveTrackColor = Stroke,
    activeTickColor = Color.Transparent,
    inactiveTickColor = Color.Transparent
)

@Composable
private fun CustomServerDialog(
    existing: MasterServer? = null,
    onDismiss: () -> Unit,
    onSave: (name: String, address: String, port: Int, password: String) -> Unit
) {
    var name by remember(existing?.id) { mutableStateOf(existing?.country ?: "") }
    var address by remember(existing?.id) { mutableStateOf(existing?.address ?: "") }
    var portText by remember(existing?.id) { mutableStateOf((existing?.port ?: 62031).toString()) }
    var password by remember(existing?.id) { mutableStateOf(existing?.password ?: "") }
    var passwordVisible by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val keyboard = LocalSoftwareKeyboardController.current

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = RoundedCornerShape(26.dp),
            color = PanelHigh,
            border = BorderStroke(1.dp, Stroke)
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    if (existing != null) "修改自定义服务器" else "自定义服务器",
                    color = TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Homebrew 协议（DMRD）· 默认端口 62031",
                    color = TextMuted,
                    fontSize = 11.sp
                )
                Spacer(Modifier.height(12.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(24); error = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("服务器名称（可选）") },
                    placeholder = { Text("例如 我的 Homebrew 服务器", color = TextMuted) },
                    singleLine = true,
                    colors = fieldColors()
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it.trim(); error = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("服务器地址") },
                    placeholder = { Text("IP 或域名", color = TextMuted) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Next
                    ),
                    colors = fieldColors()
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = portText,
                    onValueChange = { value ->
                        portText = value.filter { it.isDigit() }.take(5)
                        error = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("端口") },
                    placeholder = { Text("62031", color = TextMuted) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Next
                    ),
                    colors = fieldColors(),
                    supportingText = {
                        Text("Homebrew 默认端口 62031", color = TextMuted, fontSize = 11.sp)
                    }
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; error = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("连接密码") },
                    singleLine = true,
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { keyboard?.hide() }),
                    colors = fieldColors(),
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (passwordVisible) "隐藏密码" else "显示密码",
                                tint = TextSecondary
                            )
                        }
                    },
                    supportingText = {
                        Text("Homebrew 服务器登录密码（RPTK 认证）", color = TextMuted, fontSize = 11.sp)
                    }
                )
                error?.let { message ->
                    Spacer(Modifier.height(4.dp))
                    Text(message, color = Danger, fontSize = 12.sp)
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            keyboard?.hide()
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Stroke),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = TextSecondary)
                    ) {
                        Text("取消", fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = {
                            val port = portText.toIntOrNull()
                            when {
                                address.trim().isEmpty() -> error = "请输入服务器地址"
                                port == null || port !in 1..65535 -> error = "端口范围应为 1–65535"
                                password.trim().isEmpty() -> error = "请输入连接密码"
                                else -> {
                                    error = null
                                    keyboard?.hide()
                                    onSave(name.trim(), address.trim(), port, password.trim())
                                }
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PanelHighest,
                contentColor = TextPrimary,
                        )
                    ) {
                        Text("保存并使用", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun CustomServerConfigDialog(
    existing: MasterServer? = null,
    onDismiss: () -> Unit,
    onSave: (name: String, address: String, port: Int, password: String, staticGroups: String, timeslot: Int) -> Unit
) {
    var name by remember(existing?.id) { mutableStateOf(existing?.country ?: "") }
    var address by remember(existing?.id) { mutableStateOf(existing?.address ?: "") }
    var portText by remember(existing?.id) { mutableStateOf((existing?.port ?: 62031).toString()) }
    var password by remember(existing?.id) { mutableStateOf(existing?.password ?: "") }
    var staticGroups by remember(existing?.id) {
        val normalized = HomebrewOptions.normalizeStatic(existing?.options.orEmpty())
        mutableStateOf(normalized.ifBlank { existing?.options.orEmpty() })
    }
    var timeslot by remember(existing?.id) {
        mutableStateOf(HomebrewOptions.parseTimeslot(existing?.options.orEmpty()))
    }
    var showTimeslotMenu by remember { mutableStateOf(false) }
    var passwordVisible by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf<String?>(null) }
    val keyboard = LocalSoftwareKeyboardController.current

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
            shape = RoundedCornerShape(26.dp),
            color = PanelHigh,
            border = BorderStroke(1.dp, Stroke)
        ) {
            Column(
                modifier = Modifier
                    .padding(16.dp)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    if (existing != null) "修改自定义服务器" else "自定义服务器",
                    color = TextPrimary,
                    fontSize = 18.sp,
                    fontWeight = FontWeight.Bold
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    "Homebrew 自定义服务器",
                    color = TextMuted,
                    fontSize = 11.sp
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it.take(24); error = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("服务器名称（可选）") },
                    placeholder = { Text("例如 我的服务器", color = TextMuted) },
                    singleLine = true,
                    colors = fieldColors()
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = address,
                    onValueChange = { address = it.trim(); error = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("服务器地址") },
                    placeholder = { Text("IP 或域名", color = TextMuted) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Uri,
                        imeAction = ImeAction.Next
                    ),
                    colors = fieldColors()
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = portText,
                    onValueChange = { value ->
                        portText = value.filter { it.isDigit() }.take(5)
                        error = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("端口") },
                    placeholder = { Text("62031", color = TextMuted) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Number,
                        imeAction = ImeAction.Next
                    ),
                    colors = fieldColors(),
                    supportingText = {
                        Text(
                            "Homebrew 默认端口 62031",
                            color = TextMuted,
                            fontSize = 11.sp
                        )
                    }
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = password,
                    onValueChange = { password = it; error = null },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("连接密码") },
                    singleLine = true,
                    visualTransformation = if (passwordVisible) VisualTransformation.None else PasswordVisualTransformation(),
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Password,
                        imeAction = ImeAction.Next
                    ),
                    colors = fieldColors(),
                    trailingIcon = {
                        IconButton(onClick = { passwordVisible = !passwordVisible }) {
                            Icon(
                                if (passwordVisible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                                contentDescription = if (passwordVisible) "隐藏密码" else "显示密码",
                                tint = TextSecondary
                            )
                        }
                    },
                    supportingText = {
                        Text("Homebrew 服务器登录密码（RPTK 认证）", color = TextMuted, fontSize = 11.sp)
                    }
                )
                Spacer(Modifier.height(6.dp))
                Box(modifier = Modifier.fillMaxWidth()) {
                    OutlinedButton(
                        onClick = { showTimeslotMenu = true },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(50.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Stroke),
                        contentPadding = PaddingValues(horizontal = 14.dp)
                    ) {
                        Text("时隙", color = TextMuted, fontSize = 13.sp)
                        Spacer(Modifier.weight(1f))
                        Text(
                            when (timeslot) {
                                HomebrewOptions.SLOT_1 -> "时隙1"
                                HomebrewOptions.SLOT_2 -> "时隙2"
                                else -> "全部"
                            },
                            color = TextPrimary,
                            fontSize = 13.sp
                        )
                        Spacer(Modifier.width(6.dp))
                        Icon(
                            Icons.Filled.KeyboardArrowDown,
                            contentDescription = "选择订阅时隙",
                            tint = TextSecondary,
                            modifier = Modifier.size(18.dp)
                        )
                    }
                    DropdownMenu(
                        expanded = showTimeslotMenu,
                        onDismissRequest = { showTimeslotMenu = false }
                    ) {
                        listOf(
                            HomebrewOptions.SLOT_1 to "时隙1",
                            HomebrewOptions.SLOT_2 to "时隙2",
                            HomebrewOptions.SLOT_ALL to "全部"
                        ).forEach { (slot, label) ->
                            DropdownMenuItem(
                                text = { Text(label, color = TextPrimary, fontSize = 13.sp) },
                                onClick = {
                                    timeslot = slot
                                    showTimeslotMenu = false
                                }
                            )
                        }
                    }
                }
                Text(
                    "选择通话组订阅到时隙1、时隙2或两个时隙",
                    color = TextMuted,
                    fontSize = 11.sp,
                    modifier = Modifier.padding(start = 4.dp, top = 3.dp)
                )
                Spacer(Modifier.height(6.dp))
                OutlinedTextField(
                    value = staticGroups,
                    onValueChange = {
                        staticGroups = it.take(120)
                        error = null
                    },
                    modifier = Modifier.fillMaxWidth(),
                    label = { Text("通话组") },
                    placeholder = { Text("例如 91 或 91,92", color = TextMuted) },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(
                        keyboardType = KeyboardType.Ascii,
                        imeAction = ImeAction.Done
                    ),
                    keyboardActions = KeyboardActions(onDone = { keyboard?.hide() }),
                    colors = fieldColors(),
                    supportingText = {
                        Text(
                            "连接服务器时使用的通话组号码，多个用逗号分隔",
                            color = TextMuted,
                            fontSize = 11.sp
                        )
                    }
                )
                error?.let { message ->
                    Spacer(Modifier.height(6.dp))
                    Text(message, color = Danger, fontSize = 12.sp)
                }
                Spacer(Modifier.height(12.dp))
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    OutlinedButton(
                        onClick = {
                            keyboard?.hide()
                            onDismiss()
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                        shape = RoundedCornerShape(12.dp),
                        border = BorderStroke(1.dp, Stroke),
                        colors = ButtonDefaults.outlinedButtonColors(contentColor = TextSecondary)
                    ) {
                        Text("取消", fontWeight = FontWeight.SemiBold)
                    }
                    Button(
                        onClick = {
                            val port = portText.toIntOrNull()
                            val parsedStatic = HomebrewOptions.parseTalkgroupList(staticGroups)
                            when {
                                address.trim().isEmpty() -> error = "请输入服务器地址"
                                port == null || port !in 1..65535 -> error = "端口范围应为 1–65535"
                                else -> {
                                    error = null
                                    keyboard?.hide()
                                    onSave(
                                        name.trim(),
                                        address.trim(),
                                        port,
                                        password.trim(),
                                        parsedStatic.joinToString(","),
                                        timeslot
                                    )
                                }
                            }
                        },
                        modifier = Modifier
                            .weight(1f)
                            .height(44.dp),
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = PanelHighest,
                contentColor = TextPrimary,
                        )
                    ) {
                        Text(if (existing != null) "保存修改" else "保存并使用", fontWeight = FontWeight.Bold)
                    }
                }
            }
        }
    }
}

@Composable
private fun MasterPickerDialog(
    current: com.hamdmr.app.data.AppSettings,
    masters: List<MasterServer>,
    onDismiss: () -> Unit,
    onSelect: (MasterServer) -> Unit,
    onEditCustom: ((MasterServer) -> Unit)? = null,
    onDeleteCustom: ((MasterServer) -> Unit)? = null
) {
    var query by remember { mutableStateOf("") }
    val filtered = remember(query, masters) {
        val q = query.trim()
        if (q.isEmpty()) masters
        else masters.filter {
            it.id.toString().contains(q) ||
                it.country.contains(q, ignoreCase = true) ||
                it.address.contains(q, ignoreCase = true) ||
                it.port.toString().contains(q) ||
                (it.isCustom && "自定义".contains(q))
        }
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .heightIn(max = 620.dp),
            shape = RoundedCornerShape(26.dp),
            color = PanelHigh,
            border = BorderStroke(1.dp, Stroke)
        ) {
            Column(Modifier.padding(16.dp)) {
                PickerHeader(
                    title = "选择主服务器",
                    count = "${filtered.size} / ${masters.size} 台",
                    onRefresh = null,
                    refreshing = false,
                    onDismiss = onDismiss
                )
                PickerSearch(query = query, placeholder = "搜索服务器编号、国家或 IP", onQueryChange = { query = it })
                Spacer(Modifier.height(8.dp))
                if (filtered.isEmpty()) {
                    PickerEmpty("没有匹配的主服务器")
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = 420.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        items(filtered, key = { "${it.isCustom}-${it.id}-${it.address}:${it.port}" }) { master ->
                            val selected = master.id == current.masterId &&
                                master.address == current.masterAddress &&
                                master.port == current.masterPort
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(14.dp))
                                    .background(if (selected) PanelHighest else Color.Transparent)
                                    .clickable { onSelect(master) }
                                    .padding(horizontal = 12.dp, vertical = 10.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            if (master.isCustom) "自定义" else master.id.toString(),
                                            color = if (selected) TextPrimary else TextPrimary,
                                            fontFamily = if (master.isCustom) FontFamily.Default else FontFamily.Monospace,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Spacer(Modifier.width(8.dp))
                                        Text(
                                            master.country.ifBlank { "自定义服务器" },
                                            color = TextPrimary,
                                            fontSize = 14.sp,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                    }
                                    val detailText = if (master.isCustom) {
                                        val staticText = HomebrewOptions.normalizeStatic(master.options).ifBlank { "未设置" }
                                        "${master.address}:${master.port} · 通话组 $staticText"
                                    } else {
                                        "${master.address}:${master.port} · ODTP"
                                    }
                                    Text(
                                        detailText,
                                        color = TextMuted,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp
                                    )
                                }
                                if (master.isCustom && onDeleteCustom != null) {
                                    IconButton(
                                        onClick = { onDeleteCustom(master) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.DeleteOutline,
                                            contentDescription = "删除服务器",
                                            tint = Danger,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                                if (master.isCustom && onEditCustom != null) {
                                    IconButton(
                                        onClick = { onEditCustom(master) },
                                        modifier = Modifier.size(32.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.Edit,
                                            contentDescription = "修改参数",
                                            tint = TextSecondary,
                                            modifier = Modifier.size(17.dp)
                                        )
                                    }
                                }
                                if (selected) {
                                    Icon(Icons.Filled.Check, contentDescription = "当前", tint = TextPrimary, modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
internal fun TalkgroupPickerDialog(
    currentId: Int,
    talkgroups: List<Talkgroup>,
    favoriteIds: List<Int> = emptyList(),
    scanIds: List<Int> = emptyList(),
    customIds: Set<Int> = emptySet(),
    customServerMode: Boolean = false,
    onToggleFavorite: (Talkgroup) -> Unit = {},
    onToggleScan: (Talkgroup) -> Unit = {},
    onAddCustom: ((Int, String) -> Boolean)? = null,
    onEditCustom: ((Int, Int, String) -> Boolean)? = null,
    onRemoveCustom: ((Talkgroup) -> Unit)? = null,
    onDismiss: () -> Unit,
    onSelect: (Talkgroup) -> Unit
) {
    var query by remember { mutableStateOf("") }
    var customId by remember { mutableStateOf("") }
    var customName by remember { mutableStateOf("") }
    var customError by remember { mutableStateOf<String?>(null) }
    var editingTg by remember { mutableStateOf<Talkgroup?>(null) }
    var editId by remember { mutableStateOf("") }
    var editName by remember { mutableStateOf("") }
    var editError by remember { mutableStateOf<String?>(null) }
    val favoriteSet = remember(favoriteIds) { favoriteIds.toSet() }
    val scanSet = remember(scanIds) { scanIds.toSet() }
    val favoriteOrder = remember(favoriteIds) { favoriteIds.withIndex().associate { it.value to it.index } }
    val filtered = remember(query, talkgroups, favoriteIds) {
        val q = query.trim()
        val matches = if (q.isEmpty()) {
            talkgroups
        } else {
            talkgroups.filter {
                it.id.toString().contains(q) || it.name.contains(q, ignoreCase = true)
            }
        }
        matches.sortedWith(
            compareBy<Talkgroup> { favoriteOrder[it.id] ?: Int.MAX_VALUE }.thenBy { it.id }
        )
    }
    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false)
    ) {
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp)
                .heightIn(max = 640.dp),
            shape = RoundedCornerShape(26.dp),
            color = PanelHigh,
            border = BorderStroke(1.dp, Stroke)
        ) {
            Column(Modifier.padding(16.dp)) {
                PickerHeader(
                    title = "选择通话组",
                    count = "${filtered.size} / ${talkgroups.size} 个",
                    onRefresh = null,
                    refreshing = false,
                    onDismiss = onDismiss
                )
                if (!customServerMode) {
                    PickerSearch(query = query, placeholder = "搜索 TG 编号或名称（如 91、China）", onQueryChange = { query = it })
                }
                if (!customServerMode && onAddCustom != null) {
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        OutlinedTextField(
                            value = customId,
                            onValueChange = { value ->
                                customId = value.filter { it.isDigit() }.take(8)
                                customError = null
                            },
                            modifier = Modifier.weight(1f),
                            placeholder = { Text("TG 编号", color = TextMuted, fontSize = 12.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            textStyle = TextStyle(fontSize = 13.sp, color = TextPrimary),
                            colors = fieldColors()
                        )
                        OutlinedTextField(
                            value = customName,
                            onValueChange = { value ->
                                customName = value.take(24)
                                customError = null
                            },
                            modifier = Modifier.weight(1.2f),
                            placeholder = { Text("名称（可选）", color = TextMuted, fontSize = 12.sp) },
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp),
                            textStyle = TextStyle(fontSize = 13.sp, color = TextPrimary),
                            colors = fieldColors()
                        )
                        Button(
                            onClick = {
                                val id = customId.trim().toIntOrNull()
                                if (id == null || id <= 0 || id > 0xFFFFFF) {
                                    customError = "请输入有效的 TG 编号（1–16777215）"
                                } else {
                                    val name = customName.trim().ifBlank { id.toString() }
                                    if (onAddCustom(id, customName.trim())) {
                                        onSelect(Talkgroup(id, name))
                                    } else {
                                        customError = "添加失败：TG 已存在或编号无效"
                                    }
                                }
                            },
                            modifier = Modifier.height(44.dp),
                            contentPadding = PaddingValues(horizontal = 10.dp),
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = PanelHighest,
                contentColor = TextPrimary,
                            )
                        ) {
                            Text("新建", fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        }
                    }
                    customError?.let { error ->
                        Spacer(Modifier.height(4.dp))
                        Text(error, color = Danger, fontSize = 11.sp)
                    }
                }
                Spacer(Modifier.height(8.dp))
                if (filtered.isEmpty()) {
                    PickerEmpty(if (customServerMode) "自定义服务器通话组列表为空" else "没有匹配的通话组")
                } else {
                    LazyColumn(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = if (onAddCustom != null) 360.dp else 450.dp),
                        verticalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        items(filtered, key = { it.id }) { tg ->
                            val selected = tg.id == currentId
                            val favorite = tg.id in favoriteSet
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(12.dp))
                                    .background(if (selected) PanelHighest else Color.Transparent)
                                    .clickable { onSelect(tg) }
                                    .padding(start = 12.dp, end = 2.dp, top = 4.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Text(
                                    tg.id.toString(),
                                    color = if (selected) TextPrimary else TextPrimary,
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 13.sp,
                                    fontWeight = FontWeight.Bold,
                                    modifier = Modifier.width(58.dp)
                                )
                                Text(
                                    tg.name,
                                    color = if (selected) TextPrimary else TextSecondary,
                                    fontSize = 14.sp,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f)
                                )
                                if (selected) {
                                    Icon(Icons.Filled.Check, contentDescription = "当前", tint = TextPrimary, modifier = Modifier.size(18.dp))
                                }
                                if (onEditCustom != null && tg.id in customIds) {
                                    IconButton(
                                        onClick = {
                                            editingTg = tg
                                            editId = tg.id.toString()
                                            editName = tg.name
                                            editError = null
                                        },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.Edit,
                                            contentDescription = "修改通话组",
                                            tint = TextSecondary,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                if (onRemoveCustom != null && tg.id in customIds) {
                                    IconButton(
                                        onClick = { onRemoveCustom(tg) },
                                        modifier = Modifier.size(30.dp)
                                    ) {
                                        Icon(
                                            Icons.Filled.DeleteOutline,
                                            contentDescription = "删除自定义通话组",
                                            tint = Danger,
                                            modifier = Modifier.size(18.dp)
                                        )
                                    }
                                }
                                val markScan = tg.id in scanSet
                                IconButton(
                                    onClick = { onToggleScan(tg) },
                                    modifier = Modifier.size(30.dp)
                                ) {
                                    Icon(
                                        Icons.Filled.Autorenew,
                                        contentDescription = if (markScan) "取消扫描" else "添加扫描",
                                        tint = if (markScan) TextPrimary else TextMuted,
                                        modifier = Modifier.size(18.dp)
                                    )
                                }
                                IconButton(
                                    onClick = { onToggleFavorite(tg) },
                                    modifier = Modifier.size(34.dp)
                                ) {
                                    Icon(
                                        imageVector = if (favorite) Icons.Filled.Star else Icons.Outlined.StarBorder,
                                        contentDescription = if (favorite) "取消收藏" else "收藏",
                                        tint = if (favorite) TextPrimary else TextMuted,
                                        modifier = Modifier.size(19.dp)
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    val editing = editingTg
    if (editing != null && onEditCustom != null) {
        AlertDialog(
            onDismissRequest = { editingTg = null },
            containerColor = PanelHigh,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            shape = RoundedCornerShape(24.dp),
            title = { Text("修改通话组", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    OutlinedTextField(
                        value = editId,
                        onValueChange = { value ->
                            editId = value.filter { it.isDigit() }.take(8)
                            editError = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("TG 编号", fontSize = 12.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        textStyle = TextStyle(fontSize = 13.sp, color = TextPrimary),
                        colors = fieldColors()
                    )
                    OutlinedTextField(
                        value = editName,
                        onValueChange = { value ->
                            editName = value.take(24)
                            editError = null
                        },
                        modifier = Modifier.fillMaxWidth(),
                        label = { Text("名称（留空显示编号）", fontSize = 12.sp) },
                        singleLine = true,
                        shape = RoundedCornerShape(12.dp),
                        textStyle = TextStyle(fontSize = 13.sp, color = TextPrimary),
                        colors = fieldColors()
                    )
                    editError?.let { error ->
                        Text(error, color = Danger, fontSize = 11.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        val newId = editId.trim().toIntOrNull()
                        if (newId == null || newId <= 0 || newId > 0xFFFFFF) {
                            editError = "请输入有效的 TG 编号（1–16777215）"
                        } else if (onEditCustom(editing.id, newId, editName.trim())) {
                            editingTg = null
                        } else {
                            editError = "修改失败：TG 编号已存在"
                        }
                    }
                ) {
                    Text("保存", color = TextPrimary, fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { editingTg = null }) {
                    Text("取消", color = TextSecondary)
                }
            }
        )
    }
}

@Composable
private fun PickerHeader(
    title: String,
    count: String,
    onRefresh: (() -> Unit)?,
    refreshing: Boolean,
    onDismiss: () -> Unit
) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, color = TextPrimary, fontSize = 18.sp, fontWeight = FontWeight.Bold)
            Text(count, color = TextMuted, fontFamily = FontFamily.Monospace, fontSize = 11.sp)
        }
        if (onRefresh != null) {
            IconButton(onClick = onRefresh, enabled = !refreshing) {
                if (refreshing) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = TextPrimary)
                } else {
                    Icon(Icons.Filled.Refresh, contentDescription = "刷新", tint = TextSecondary)
                }
            }
        }
        IconButton(onClick = onDismiss) {
            Icon(Icons.Filled.Close, contentDescription = "关闭", tint = TextSecondary)
        }
    }
}

@Composable
private fun PickerSearch(query: String, placeholder: String, onQueryChange: (String) -> Unit) {
    Spacer(Modifier.height(8.dp))
    OutlinedTextField(
        value = query,
        onValueChange = onQueryChange,
        modifier = Modifier.fillMaxWidth(),
        placeholder = { Text(placeholder, color = TextMuted, fontSize = 13.sp) },
        leadingIcon = { Icon(Icons.Filled.Search, contentDescription = null, tint = TextMuted) },
        singleLine = true,
        shape = RoundedCornerShape(14.dp),
        colors = fieldColors()
    )
}

@Composable
private fun PickerEmpty(text: String) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(140.dp),
        contentAlignment = Alignment.Center
    ) {
        Text(text, color = TextSecondary, fontSize = 13.sp)
    }
}
