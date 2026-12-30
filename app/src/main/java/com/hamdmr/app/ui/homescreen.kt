package com.hamdmr.app.ui

import android.Manifest
import android.app.Activity
import android.content.pm.PackageManager
import android.graphics.BitmapFactory
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.basicMarquee
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Autorenew
import androidx.compose.material.icons.filled.CellTower
import androidx.compose.material.icons.filled.ExitToApp
import androidx.compose.material.icons.filled.History
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Mic
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.SatelliteAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Tune
import androidx.compose.material.icons.filled.VolumeOff
import androidx.compose.material.icons.filled.VolumeUp
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.scale
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLifecycleOwner
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import com.hamdmr.app.audio.AmbeCodec
import com.hamdmr.app.audio.SignalMeter
import com.hamdmr.app.data.CallDirection
import com.hamdmr.app.data.CallLogEntry
import com.hamdmr.app.data.BmRepository
import com.hamdmr.app.data.BmTalkgroup
import com.hamdmr.app.data.GeoLocation
import com.hamdmr.app.data.Talkgroup
import com.hamdmr.app.protocol.LinkState
import com.hamdmr.app.ui.theme.Amber
import com.hamdmr.app.ui.theme.AmberDeep
import com.hamdmr.app.ui.theme.Danger
import com.hamdmr.app.ui.theme.Ink
import com.hamdmr.app.ui.theme.MAP_TILE_DARK_URL
import com.hamdmr.app.ui.theme.MAP_TILE_LIGHT_URL
import com.hamdmr.app.ui.theme.Panel
import com.hamdmr.app.ui.theme.PanelHigh
import com.hamdmr.app.ui.theme.PanelHighest
import com.hamdmr.app.ui.theme.PttRed
import com.hamdmr.app.ui.theme.PttRedDeep
import com.hamdmr.app.ui.theme.SignalGreen
import com.hamdmr.app.ui.theme.Stroke
import com.hamdmr.app.ui.theme.Teal
import com.hamdmr.app.ui.theme.TextMuted
import com.hamdmr.app.ui.theme.TextPrimary
import com.hamdmr.app.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.osmdroid.config.Configuration
import org.osmdroid.tileprovider.tilesource.XYTileSource
import org.osmdroid.util.GeoPoint
import org.osmdroid.views.MapView
import org.osmdroid.views.overlay.Marker
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt
import java.util.Locale

@Composable
fun HomeScreen(
    ui: UiState,
    viewModel: HamDmrViewModel,
    onOpenSettings: () -> Unit
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    var hasMicPermission by remember {
        mutableStateOf(
            ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                PackageManager.PERMISSION_GRANTED
        )
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        hasMicPermission = granted
        viewModel.notifyUser(
            if (granted) "已获得麦克风权限，请按住 PTT 发射" else "未授予麦克风权限，无法发射语音"
        )
    }
    val locationPermissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions()
    ) { }
    // 录音保存到公共下载目录：Android 6-9 需要写存储权限
    val recordStorageLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission()
    ) { granted ->
        if (granted) {
            viewModel.startRecording()
        } else {
            viewModel.notifyUser("未授予存储权限，无法保存录音")
        }
    }
    LaunchedEffect(Unit) {
        val fine = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        val coarse = ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_COARSE_LOCATION) ==
            PackageManager.PERMISSION_GRANTED
        if (!fine && !coarse) {
            locationPermissionLauncher.launch(
                arrayOf(
                    Manifest.permission.ACCESS_FINE_LOCATION,
                    Manifest.permission.ACCESS_COARSE_LOCATION
                )
            )
        }
    }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                hasMicPermission = ContextCompat.checkSelfPermission(context, Manifest.permission.RECORD_AUDIO) ==
                    PackageManager.PERMISSION_GRANTED
                // 热更新：从“安装未知应用”授权页返回后自动继续安装
                viewModel.tryResumePendingInstall()
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    var showExitDialog by remember { mutableStateOf(false) }
    var showTgPicker by remember { mutableStateOf(false) }
    var showLogFieldsDialog by remember { mutableStateOf(false) }
    var detailEntry by remember { mutableStateOf<CallLogEntry?>(null) }

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(
                Brush.radialGradient(
                    colors = listOf(PanelHigh, Ink, Ink),
                    center = Offset(180f, 60f),
                    radius = 900f
                )
            )
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .navigationBarsPadding()
        ) {
            TopBar(
                ui = ui,
                onOpenSettings = onOpenSettings,
                onToggleMute = { viewModel.toggleMute() },
                onToggleRecord = {
                    if (ui.recording) {
                        viewModel.stopRecording()
                    } else if (android.os.Build.VERSION.SDK_INT >= 29 ||
                        ContextCompat.checkSelfPermission(context, Manifest.permission.WRITE_EXTERNAL_STORAGE) ==
                        PackageManager.PERMISSION_GRANTED
                    ) {
                        viewModel.startRecording()
                    } else {
                        recordStorageLauncher.launch(Manifest.permission.WRITE_EXTERNAL_STORAGE)
                    }
                },
                onOpenBmPanel = { viewModel.openBmPanel() },
                onExit = { showExitDialog = true }
            )

            // 距离与方位角、天气预报与温度：显示在地图左上角（发射时显示本机天气与温度）
            val active = ui.activeCall
            val isRx = active?.direction == CallDirection.RX
            val isTx = active?.direction == CallDirection.TX
            val mapTargetId = active?.dmrId ?: ui.settings.dmrId
            val mapTargetLocation = ui.mapLocation?.takeIf { it.dmrId == mapTargetId }
            val showWeather = ui.settings.callPanelWeather
            val showDistance = ui.settings.callPanelDistance
            val mapWeatherLocation = if (isTx) (ui.ownGps ?: mapTargetLocation) else mapTargetLocation
            LaunchedEffect(active != null, isTx, mapTargetId, mapWeatherLocation?.latitude, mapWeatherLocation?.longitude, showWeather) {
                if (showWeather && active != null && mapWeatherLocation != null) {
                    viewModel.requestWeather(mapTargetId, mapWeatherLocation.latitude, mapWeatherLocation.longitude)
                }
            }
            val rxWeatherText = if (showWeather && isRx && ui.weatherDmrId == mapTargetId) ui.callWeather?.displayText else null
            val txWeatherText = if (showWeather && isTx && ui.weatherDmrId == mapTargetId) ui.callWeather?.displayText else null
            val relayText = if (showDistance && isRx && mapTargetLocation != null && ui.ownGps != null) {
                val bearing = bearingDegrees(
                    ui.ownGps.latitude, ui.ownGps.longitude,
                    mapTargetLocation.latitude, mapTargetLocation.longitude
                )
                val distance = distanceKm(
                    ui.ownGps.latitude, ui.ownGps.longitude,
                    mapTargetLocation.latitude, mapTargetLocation.longitude
                )
                val distanceText = if (distance < 1.0) {
                    "${(distance * 1000).roundToInt()} m"
                } else {
                    "${distance.roundToInt()} km"
                }
                "$distanceText ${bearingLabel(bearing)} ${bearing.roundToInt()}°"
            } else ""
            // 天气与距离方位角按设定间隔交替循环（先显示天气）
            val alternateMs = ui.settings.panelAlternateSeconds.coerceIn(1, 10) * 1000L
            var showWeatherSlot by remember { mutableStateOf(true) }
            LaunchedEffect(isRx, rxWeatherText, relayText, alternateMs) {
                if (isRx && rxWeatherText != null && relayText.isNotEmpty()) {
                    showWeatherSlot = true
                    while (true) {
                        kotlinx.coroutines.delay(alternateMs)
                        showWeatherSlot = !showWeatherSlot
                    }
                }
            }
            val slotText = when {
                isTx -> txWeatherText ?: ""
                rxWeatherText != null && relayText.isNotEmpty() -> if (showWeatherSlot) rxWeatherText else relayText
                rxWeatherText != null -> rxWeatherText
                relayText.isNotEmpty() -> relayText
                else -> ""
            }

            LiveCallCard(
                ui = ui,
                onOpenSettings = onOpenSettings,
                onTgClick = { showTgPicker = true },
                onToggleScan = { viewModel.toggleFavoriteScan() },
                onEnsureOwnGps = { viewModel.ensureOwnGps() },
                onRequestLocation = { viewModel.requestLocation(it) },
                onRequestChineseCity = { viewModel.requestChineseCity(it) },
                onConnectClick = { viewModel.toggleConnection() }
            )

            // 地图位于通联信息面板与通联记录面板之间，尺寸与通联面板一致
            if (ui.settings.callPanelMap) {
                Spacer(Modifier.height(6.dp))
                CallLocationMap(
                    location = ui.mapLocation?.takeIf {
                        it.dmrId == (ui.activeCall?.dmrId ?: ui.settings.dmrId)
                    },
                    loading = ui.mapLoading,
                    slotText = slotText,
                    ownLocation = ui.ownGps,
                    showBoth = ui.settings.mapShowBothPositions && ui.activeCall != null,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                        .height(LivePanelHeight)
                )
            }

            Spacer(Modifier.height(6.dp))

            CallLogSection(
                entries = ui.callLog,
                visibleFields = ui.settings.logFields,
                liveStartedAt = ui.activeCall?.startedAt,
                onConfigureRequest = { showLogFieldsDialog = true },
                onCallsignClick = { entry ->
                    detailEntry = entry
                    viewModel.lookupCallerDetail(entry.dmrId)
                },
                modifier = Modifier.weight(1f)
            )

            if (!ui.settings.hidePttPanel) {
                Spacer(Modifier.height(6.dp))

                PttBar(
                    ui = ui,
                    hasMicPermission = hasMicPermission,
                    onRequestPermission = { permissionLauncher.launch(Manifest.permission.RECORD_AUDIO) },
                    onStartTx = { viewModel.startTx() },
                    onStopTx = { viewModel.stopTx() }
                )
            }
        }
    }

    if (showExitDialog) {
        AlertDialog(
            onDismissRequest = { showExitDialog = false },
            containerColor = PanelHigh,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            shape = RoundedCornerShape(24.dp),
            title = { Text("退出 HamDMR？", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    if (ui.linkState != LinkState.DISCONNECTED) {
                        "退出后将断开当前服务器连接，并停止守听与发射。"
                    } else {
                        "确定要退出 HamDMR 吗？"
                    }
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        showExitDialog = false
                        viewModel.disconnect()
                        (context as? Activity)?.finish()
                    },
                    colors = ButtonDefaults.textButtonColors(contentColor = Danger)
                ) {
                    Text("退出", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { showExitDialog = false }) {
                    Text("取消", color = TextSecondary)
                }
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

    if (ui.bmPanelOpen) {
        BmPanelDialog(
            ui = ui,
            activeTalkgroups = ui.bmActiveRich,
            countryOptions = viewModel.activeCountryOptions(),
            onToggleCountry = { viewModel.toggleBmCountry(it) },
            onEnterTalkgroup = { tg ->
                viewModel.enterBmTalkgroup(Talkgroup(tg.id, tg.label))
            },
            onClearCountries = { viewModel.clearBmCountries() },
            onDismiss = { viewModel.closeBmPanel() }
        )
    }

    if (showLogFieldsDialog) {
        CallLogFieldsDialog(
            visibleFields = ui.settings.logFields,
            onToggle = { field, visible -> viewModel.toggleLogField(field, visible) },
            onMove = { field, up -> viewModel.moveLogField(field, up) },
            onDismiss = { showLogFieldsDialog = false }
        )
    }

    val detail = detailEntry
    if (detail != null) {
        val info = ui.callerDetail?.takeIf { ui.callerDetailId == detail.dmrId }
        AlertDialog(
            onDismissRequest = { detailEntry = null },
            containerColor = PanelHigh,
            titleContentColor = TextPrimary,
            textContentColor = TextSecondary,
            shape = RoundedCornerShape(24.dp),
            title = { Text("DMR ID 信息", fontWeight = FontWeight.Bold) },
            text = {
                Column {
                    val rows = listOf(
                        "DMR ID" to detail.dmrId.toString(),
                        "呼号" to (info?.callsign?.ifBlank { null } ?: detail.callsign.ifBlank { "--" }),
                        "姓名" to (info?.name?.ifBlank { null } ?: detail.name.ifBlank { "--" }),
                        "国家/地区" to (info?.country?.ifBlank { null } ?: detail.country.ifBlank { "--" }),
                        "省份/州" to (info?.state?.ifBlank { null } ?: "--"),
                        "城市" to (info?.city?.ifBlank { null } ?: "--")
                    )
                    for ((label, value) in rows) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 3.dp),
                            verticalAlignment = Alignment.Top
                        ) {
                            Text(
                                label,
                                color = TextMuted,
                                fontSize = 12.sp,
                                modifier = Modifier.width(76.dp)
                            )
                            Text(
                                value,
                                color = TextPrimary,
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium
                            )
                        }
                    }
                    if (ui.callerDetailLoading && ui.callerDetailId == detail.dmrId) {
                        Spacer(Modifier.height(6.dp))
                        Text("正在读取 DMR ID 信息…", color = TextMuted, fontSize = 11.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { detailEntry = null }) {
                    Text("关闭", color = TextPrimary, fontWeight = FontWeight.Bold)
                }
            }
        )
    }
}

@Composable
private fun CallLogFieldsDialog(
    visibleFields: List<String>,
    onToggle: (String, Boolean) -> Unit,
    onMove: (String, Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val options = linkedMapOf(
        "TIME" to "时间",
        "CALLSIGN" to "呼号（含国旗）",
        "NAME" to "姓名",
        "ALIAS" to "别名（Talker Alias）",
        "DURATION" to "通话时长",
        "TALKGROUP" to "通话组",
        "DMR_ID" to "DMR ID"
    )
    val visible = visibleFields.filter { it in options }
    val orderedKeys = visible + options.keys.filter { it !in visible }
    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val maxDialogHeight = (screenHeightDp * 0.75).dp
    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PanelHigh,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        shape = RoundedCornerShape(24.dp),
        title = { Text("通联记录显示内容", fontWeight = FontWeight.Bold) },
        text = {
            Column(
                Modifier
                    .heightIn(max = maxDialogHeight)
                    .verticalScroll(rememberScrollState())
            ) {
                Text(
                    "自由勾选要显示的字段，并用箭头调整显示顺序，所选内容将平均分布；至少保留一项。",
                    color = TextSecondary,
                    fontSize = 12.sp,
                    lineHeight = 17.sp
                )
                Spacer(Modifier.height(8.dp))
                for (key in orderedKeys) {
                    val label = options.getValue(key)
                    val checked = key in visible
                    val lastOne = checked && visible.size <= 1
                    val visibleIndex = visible.indexOf(key)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(10.dp))
                            .clickable(enabled = !lastOne) { onToggle(key, !checked) }
                            .padding(vertical = 2.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Checkbox(
                            checked = checked,
                            onCheckedChange = { onToggle(key, it) },
                            enabled = !lastOne,
                            colors = CheckboxDefaults.colors(
                                checkedColor = TextPrimary,
                                uncheckedColor = TextMuted,
                                checkmarkColor = Color.White,
                                disabledCheckedColor = TextPrimary.copy(alpha = 0.4f),
                                disabledUncheckedColor = Stroke
                            )
                        )
                        Spacer(Modifier.width(4.dp))
                        Text(
                            text = if (checked) "${visibleIndex + 1}. $label" else label,
                            color = if (lastOne) TextMuted else TextPrimary,
                            fontSize = 14.sp,
                            modifier = Modifier.weight(1f)
                        )
                        if (checked) {
                            IconButton(
                                onClick = { onMove(key, true) },
                                enabled = visibleIndex > 0,
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    Icons.Filled.KeyboardArrowUp,
                                    contentDescription = "上移",
                                    tint = if (visibleIndex > 0) TextPrimary else TextMuted.copy(alpha = 0.35f)
                                )
                            }
                            IconButton(
                                onClick = { onMove(key, false) },
                                enabled = visibleIndex in 0 until visible.size - 1,
                                modifier = Modifier.size(30.dp)
                            ) {
                                Icon(
                                    Icons.Filled.KeyboardArrowDown,
                                    contentDescription = "下移",
                                    tint = if (visibleIndex in 0 until visible.size - 1) TextPrimary else TextMuted.copy(alpha = 0.35f)
                                )
                            }
                        } else {
                            Spacer(Modifier.width(60.dp))
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = onDismiss) {
                Text("完成", color = TextPrimary, fontWeight = FontWeight.SemiBold)
            }
        }
    )
}

@Composable
private fun TopBar(
    ui: UiState,
    onOpenSettings: () -> Unit,
    onToggleMute: () -> Unit,
    onToggleRecord: () -> Unit,
    onOpenBmPanel: () -> Unit,
    onExit: () -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 4.dp, top = 8.dp, bottom = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(Modifier.weight(1f)) {
            AdaptiveTopText(
                // 开启"呼号显示"时左上角显示本机呼号（无呼号则保持 HamDMR）
                text = if (ui.settings.callsignDisplay && ui.ownCallsign.isNotBlank()) {
                    ui.ownCallsign
                } else {
                    "HamDMR"
                },
                color = TextPrimary,
                fontWeight = FontWeight.Bold,
                letterSpacing = (-0.3).sp,
                maxFontSize = 20.sp,
                minFontSize = 12.sp
            )
        }
        IconButton(
            onClick = onOpenBmPanel,
            modifier = Modifier.size(38.dp)
        ) {
            Icon(
                imageVector = Icons.Filled.CellTower,
                contentDescription = "BM面板",
                tint = if (ui.bmPanelOpen) TextPrimary else TextSecondary,
                modifier = Modifier.size(21.dp)
            )
        }
        if (ui.settings.recordingEnabled) {
            // 录音按钮：静音按钮前面，颜色规则与静音一致
            IconButton(onClick = onToggleRecord, modifier = Modifier.size(38.dp)) {
                Icon(
                    imageVector = Icons.Filled.Mic,
                    contentDescription = if (ui.recording) "停止录音" else "开始录音",
                    tint = if (ui.recording) PttRed else TextSecondary,
                    modifier = Modifier.size(21.dp)
                )
            }
        }
        IconButton(
            onClick = onToggleMute,
            modifier = Modifier.size(38.dp)
        ) {
            Icon(
                imageVector = if (ui.muted) Icons.Filled.VolumeOff else Icons.Filled.VolumeUp,
                contentDescription = if (ui.muted) "取消静音" else "静音",
                tint = if (ui.muted) PttRed else TextSecondary,
                modifier = Modifier.size(21.dp)
            )
        }
        IconButton(onClick = onExit, modifier = Modifier.size(38.dp)) {
            Icon(
                imageVector = Icons.Filled.ExitToApp,
                contentDescription = "退出应用",
                tint = TextSecondary,
                modifier = Modifier.size(21.dp)
            )
        }
        IconButton(onClick = onOpenSettings, modifier = Modifier.size(38.dp)) {
            Icon(
                imageVector = Icons.Filled.Settings,
                contentDescription = "设置",
                tint = TextSecondary,
                modifier = Modifier.size(21.dp)
            )
        }
    }
}

@Composable
private fun AdaptiveTopText(
    text: String,
    color: Color,
    maxFontSize: TextUnit,
    minFontSize: TextUnit,
    fontWeight: FontWeight? = null,
    fontFamily: FontFamily? = null,
    letterSpacing: TextUnit = 0.sp
) {
    val measurer = rememberTextMeasurer()
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val density = LocalDensity.current
        val availableWidth = constraints.maxWidth
        val fontSize = remember(
            text,
            availableWidth,
            maxFontSize,
            minFontSize,
            fontWeight,
            fontFamily,
            letterSpacing,
            density,
            measurer
        ) {
            if (availableWidth <= 0) return@remember maxFontSize
            val measured = measurer.measure(
                text = text,
                style = TextStyle(
                    fontSize = maxFontSize,
                    fontWeight = fontWeight,
                    fontFamily = fontFamily,
                    letterSpacing = letterSpacing
                ),
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Clip
            )
            val widthPx = measured.size.width
            if (widthPx <= availableWidth || widthPx <= 0) {
                maxFontSize
            } else {
                val scaled = maxFontSize.value * (availableWidth.toFloat() / widthPx.toFloat())
                scaled.coerceAtLeast(minFontSize.value).sp
            }
        }
        Text(
            text = text,
            color = color,
            fontSize = fontSize,
            fontWeight = fontWeight,
            fontFamily = fontFamily,
            letterSpacing = letterSpacing,
            maxLines = 1,
            softWrap = false,
            overflow = TextOverflow.Visible
        )
    }
}

@Composable
private fun ConnectionPill(state: LinkState) {
    val (label, color) = when (state) {
        LinkState.READY -> "已连接" to SignalGreen
        LinkState.CONNECTING -> "连接中" to TextSecondary
        LinkState.AUTHENTICATING -> "认证中" to TextSecondary
        LinkState.SUBSCRIBING -> "订阅中" to TextSecondary
        LinkState.DISCONNECTED -> "未连接" to TextMuted
    }
    val pulse by rememberInfiniteTransition(label = "pillPulse").animateFloat(
        initialValue = 0.35f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(800), RepeatMode.Reverse),
        label = "pillPulseAlpha"
    )
    val alpha = if (state == LinkState.CONNECTING || state == LinkState.AUTHENTICATING ||
        state == LinkState.SUBSCRIBING
    ) pulse else 1f
    Surface(
        shape = RoundedCornerShape(50),
        color = color.copy(alpha = 0.10f),
        border = BorderStroke(1.dp, color.copy(alpha = 0.35f))
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .size(7.dp)
                    .clip(CircleShape)
                    .background(color.copy(alpha = alpha))
            )
            Spacer(Modifier.width(6.dp))
            Text(
                label,
                color = color,
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

private val LivePanelHeight = 140.dp

@Composable
private fun LiveCallCard(
    ui: UiState,
    onOpenSettings: () -> Unit,
    onTgClick: () -> Unit,
    onToggleScan: () -> Unit,
    onEnsureOwnGps: () -> Unit,
    onRequestLocation: (Int) -> Unit,
    onRequestChineseCity: (Int) -> Unit,
    onConnectClick: () -> Unit
) {
    val active = ui.activeCall
    val isRx = active?.direction == CallDirection.RX
    val isTx = active?.direction == CallDirection.TX
    val targetDmrId = active?.dmrId ?: ui.settings.dmrId
    LaunchedEffect(targetDmrId) { onRequestLocation(targetDmrId) }
    LaunchedEffect(isRx, targetDmrId, ui.settings.callPanelChineseCity) {
        // 中文城市只描述对方位置：仅接收通联时解析，本机发射时不查询也不显示
        if (isRx && ui.settings.callPanelChineseCity) onRequestChineseCity(targetDmrId)
    }
    LaunchedEffect(active != null, targetDmrId) { if (active != null) onEnsureOwnGps() }
    val targetLocation = ui.mapLocation?.takeIf { it.dmrId == targetDmrId }
    // 天气与距离方位角信息移至地图左上角显示，面板内不再显示
    val alternateMs = ui.settings.panelAlternateSeconds.coerceIn(1, 10) * 1000L
    // 原始 Talker Alias 与中文城市 2s 交替显示（显示在“正在通联”后面）
    val aliasText = if (ui.settings.callPanelAlias) {
        active?.talkerAlias?.trim().orEmpty()
    } else {
        ""
    }
    val cityText = if (
        ui.settings.callPanelChineseCity && isRx &&
        ui.chineseCityDmrId == targetDmrId
    ) {
        ui.callChineseCity.trim()
    } else {
        ""
    }
    var showCitySlot by remember { mutableStateOf(false) }
    LaunchedEffect(active?.dmrId, aliasText, cityText, alternateMs) {
        showCitySlot = false
        if (aliasText.isNotEmpty() && cityText.isNotEmpty()) {
            while (true) {
                kotlinx.coroutines.delay(alternateMs)
                showCitySlot = !showCitySlot
            }
        }
    }
    val aliasSlotText = when {
        aliasText.isNotEmpty() && cityText.isNotEmpty() -> if (showCitySlot) cityText else aliasText
        cityText.isNotEmpty() -> cityText
        else -> aliasText
    }
    val relayFromGps = targetLocation?.fromGps == true
    val relayFromAprs = targetLocation?.fromAprs == true
    val accent = when {
        isRx -> Teal
        isTx -> PttRed
        ui.linkState == LinkState.READY -> SignalGreen
        ui.linkState != LinkState.DISCONNECTED -> TextPrimary
        else -> TextMuted
    }
    val connectingState = ui.linkState == LinkState.CONNECTING ||
        ui.linkState == LinkState.AUTHENTICATING ||
        ui.linkState == LinkState.SUBSCRIBING
    val statusTextColor = if (active == null && connectingState) TextMuted else accent

    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 84.dp)
            .padding(horizontal = 16.dp, vertical = 2.dp),
        shape = RoundedCornerShape(10.dp),
        color = Panel,
        border = BorderStroke(
            1.dp,
            accent.copy(alpha = if (active != null) 0.6f else if (ui.linkState == LinkState.READY) 0.35f else 0.18f)
        )
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .background(
                    Brush.linearGradient(
                        colors = listOf(
                            accent.copy(alpha = if (active != null) 0.14f else 0.07f),
                            Color.Transparent,
                            Color.Transparent
                        )
                    )
                )
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
            ) {
                // Status header + timer
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Row(
                        modifier = Modifier.weight(1f),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        PulsingDot(color = accent, pulsing = active != null || ui.linkState != LinkState.DISCONNECTED)
                        Spacer(Modifier.width(6.dp))
                        Text(
                            text = when {
                                isRx -> "正在通联"
                                isTx -> "正在发射"
                                ui.linkState == LinkState.READY -> "守听中"
                                ui.linkState == LinkState.CONNECTING -> "正在连接"
                                ui.linkState == LinkState.AUTHENTICATING -> "正在认证"
                                ui.linkState == LinkState.SUBSCRIBING -> "正在订阅"
                                ui.settings.isConfigured -> "未连接"
                                else -> "尚未配置"
                            },
                            color = statusTextColor,
                            fontSize = 11.sp,
                            fontWeight = FontWeight.SemiBold,
                            letterSpacing = 0.3.sp,
                            maxLines = 1
                        )
                        if (active != null && aliasSlotText.isNotEmpty()) {
                            // 中文城市、别名显示在“正在通联”后面
                            Spacer(Modifier.width(6.dp))
                            Text(
                                text = aliasSlotText,
                                color = TextSecondary,
                                fontSize = 11.sp,
                                fontWeight = FontWeight.Medium,
                                maxLines = 1,
                                modifier = Modifier
                                    .weight(1f, fill = false)
                                    .basicMarquee(iterations = Int.MAX_VALUE)
                            )
                        }
                    }
                    if (active != null && ui.settings.callPanelTimer) {
                        Spacer(Modifier.width(6.dp))
                        CallTimer(startedAt = active.startedAt)
                        Spacer(Modifier.width(8.dp))
                    }
                    SignalRow(
                        levelDbfs = active?.levelDbfs ?: SignalMeter.FLOOR_DBFS,
                        peakDbfs = active?.peakDbfs ?: SignalMeter.FLOOR_DBFS,
                        accent = accent,
                        hint = "",
                        active = active != null,
                        modifier = Modifier
                    )
                }

                // 呼号、通话组、扫描按钮行与状态行间距 5dp
                Spacer(Modifier.height(5.dp))

                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        // 固定行高：守听与通联两态内容高度不同，固定后通话组/扫描按钮不再上下跳动
                        .height(40.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column(
                        modifier = Modifier.weight(1f)
                    ) {
                        // 通话组徽章与扫描按钮固定在呼号同一水平线最右侧
                        val tgTrailing: @Composable () -> Unit = {
                            TgBadge(
                                tgId = if (ui.settings.masterCustom) {
                                    ui.displayedTalkgroupId
                                } else {
                                    active?.talkgroupId ?: ui.settings.talkgroupId
                                },
                                name = if (ui.settings.masterCustom) {
                                    ui.displayedTalkgroupName
                                } else {
                                    active?.talkgroupName ?: ui.settings.talkgroupName
                                },
                                modifier = Modifier.width(110.dp),
                                onClick = onTgClick
                            )
                            Spacer(Modifier.width(6.dp))
                            ScanFavoriteButton(
                                scanning = ui.scanningFavorites,
                                onClick = onToggleScan
                            )
                        }
                        when {
                            active != null -> ActiveCallBody(
                                active = active,
                                showGpsIcon = isRx && relayFromGps,
                                showAprsIcon = isRx && relayFromAprs,
                                // 呼号解析未完成时，用通联记录中同 DMR ID 的呼号兜底，避免面板只显示 ID
                                fallbackCallsign = ui.callLog.firstOrNull {
                                    it.dmrId == active.dmrId && it.callsign.isNotBlank()
                                }?.callsign.orEmpty(),
                                // 呼号前国旗：优先通联记录中的国家，其次来电详情；仅受"国旗显示"开关控制
                                flagIso = if (ui.settings.callPanelFlag) {
                                    CountryFlags.isoFor(
                                        ui.callLog.firstOrNull { it.dmrId == active.dmrId }?.country.orEmpty()
                                    ) ?: if (ui.callerDetailId == active.dmrId) {
                                        CountryFlags.isoFor(ui.callerDetail?.country.orEmpty())
                                    } else {
                                        null
                                    }
                                } else {
                                    null
                                },
                                trailing = tgTrailing
                            )
                            ui.linkState == LinkState.DISCONNECTED && ui.settings.isConfigured ->
                                DisconnectedReadyBody(onConnectClick = onConnectClick)
                            ui.linkState == LinkState.DISCONNECTED ->
                                UnconfiguredBody(ui = ui, onOpenSettings = onOpenSettings)
                            ui.linkState == LinkState.READY ->
                                IdleReadyBody(trailing = tgTrailing)
                            else -> ConnectingBody(ui = ui)
                        }
                    }
                }

                if (ui.linkState == LinkState.CONNECTING || ui.linkState == LinkState.AUTHENTICATING ||
                    ui.linkState == LinkState.SUBSCRIBING
                ) {
                    Spacer(Modifier.height(4.dp))
                    LinearProgressIndicator(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(2.dp)
                            .clip(RoundedCornerShape(50)),
                        color = TextPrimary,
                        trackColor = Stroke
                    )
                }
            }
        }
    }
}

@Composable
private fun CallLocationMap(
    location: GeoLocation?,
    loading: Boolean,
    slotText: String = "",
    ownLocation: GeoLocation? = null,
    showBoth: Boolean = false,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    val mapView = remember {
        val cfg = Configuration.getInstance()
        cfg.setUserAgentValue(context.packageName)
        val base = File(context.filesDir, "osmdroid").apply { mkdirs() }
        cfg.setOsmdroidBasePath(base)
        cfg.setOsmdroidTileCache(File(base, "tiles").apply { mkdirs() })
        val tileSource = XYTileSource(
            "OSMDE",
            0,
            19,
            256,
            ".png",
            arrayOf(MAP_TILE_LIGHT_URL),
            "© OpenStreetMap contributors"
        )
        MapView(context).apply {
            setTileSource(tileSource)
            // 暗色模式：背景黑色 + 上层压罩，保证地图一定显示且呈深色
            setBackgroundColor(android.graphics.Color.BLACK)
            setMultiTouchControls(false)
            setBuiltInZoomControls(false)
            isTilesScaledToDpi = true
            setOnTouchListener { _, _ -> true }
            // 缩放级别取市级
            controller.setZoom(11.0)
            controller.setCenter(GeoPoint(35.0, 105.0))
        }
    }
    val marker = remember(mapView) {
        // 恢复 osmdroid 原始默认定位图标（不缩放）
        Marker(mapView).apply {
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_BOTTOM)
            isEnabled = false
        }
    }
    // 本机位置标记与双方虚线连线（仅在"显示双方位置"开启且通联时显示）
    // 本机位置：6dp 实心红色圆点
    val ownMarker = remember(mapView) {
        Marker(mapView).apply {
            setAnchor(Marker.ANCHOR_CENTER, Marker.ANCHOR_CENTER)
            isEnabled = false
            val density = mapView.resources.displayMetrics.density
            val pxSize = (6 * density).toInt().coerceAtLeast(6)
            val radius = pxSize / 2f
            val bmp = android.graphics.Bitmap.createBitmap(
                pxSize, pxSize, android.graphics.Bitmap.Config.ARGB_8888
            )
            android.graphics.Canvas(bmp).apply {
                drawCircle(radius, radius, radius, android.graphics.Paint(android.graphics.Paint.ANTI_ALIAS_FLAG).apply {
                    color = android.graphics.Color.RED
                    style = android.graphics.Paint.Style.FILL
                })
            }
            icon = android.graphics.drawable.BitmapDrawable(mapView.resources, bmp)
        }
    }
    val bothLine = remember(mapView) {
        org.osmdroid.views.overlay.Polyline(mapView).apply {
            outlinePaint.color = android.graphics.Color.WHITE
            outlinePaint.strokeWidth = 5f
            outlinePaint.style = android.graphics.Paint.Style.STROKE
            outlinePaint.pathEffect = android.graphics.DashPathEffect(floatArrayOf(14f, 10f), 0f)
            setTitle(null)
        }
    }
    DisposableEffect(lifecycleOwner, mapView) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_RESUME -> mapView.onResume()
                Lifecycle.Event.ON_PAUSE -> mapView.onPause()
                else -> {}
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        mapView.onResume()
        if (!mapView.overlays.contains(marker)) mapView.overlays.add(marker)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            mapView.onPause()
            mapView.onDetach()
        }
    }
    LaunchedEffect(location?.dmrId, location?.latitude, location?.longitude, ownLocation?.latitude, ownLocation?.longitude, showBoth) {
        val loc = location
        if (loc != null) {
            val point = GeoPoint(loc.latitude, loc.longitude)
            marker.position = point
            marker.title = loc.label
            marker.isEnabled = true
            val own = ownLocation
            if (showBoth && own != null) {
                // 双方位置：本机标记 + 虚线连线 + 缩放到包含两点
                val ownPoint = GeoPoint(own.latitude, own.longitude)
                ownMarker.position = ownPoint
                ownMarker.isEnabled = true
                bothLine.setPoints(listOf(ownPoint, point))
                if (!mapView.overlays.contains(ownMarker)) mapView.overlays.add(ownMarker)
                if (!mapView.overlays.contains(bothLine)) mapView.overlays.add(bothLine)
                val box = org.osmdroid.util.BoundingBox.fromGeoPoints(listOf(ownPoint, point))
                mapView.zoomToBoundingBox(box.increaseByScale(1.4f), false)
            } else {
                mapView.overlays.remove(ownMarker)
                mapView.overlays.remove(bothLine)
                // 地图缩放级别取市级
                mapView.controller.setZoom(11.0)
                mapView.controller.setCenter(point)
            }
        } else {
            marker.isEnabled = false
            mapView.overlays.remove(ownMarker)
            mapView.overlays.remove(bothLine)
            mapView.controller.setZoom(11.0)
            mapView.controller.setCenter(GeoPoint(35.0, 105.0))
        }
        mapView.invalidate()
    }
    Box(
        modifier = modifier
            .clip(RoundedCornerShape(8.dp))
            .background(Color.Transparent)
            .border(1.dp, Stroke.copy(alpha = 0.45f), RoundedCornerShape(8.dp))
    ) {
        AndroidView(
            factory = { mapView },
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = 0.72f }
        )
        if (location == null) {
            Text(
                text = if (loading) "定位中…" else "暂无位置",
                color = TextSecondary,
                fontSize = 9.sp,
                modifier = Modifier
                    .align(Alignment.Center)
                    .background(Color(0xAA0B1219), RoundedCornerShape(4.dp))
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            )
        } else {
            Text(
                text = location.label,
                color = Color.White,
                fontSize = 8.sp,
                lineHeight = 10.sp,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .background(Color(0xAA0B1219))
                    .padding(horizontal = 4.dp, vertical = 2.dp)
            )
        }
        if (slotText.isNotEmpty()) {
            // 距离与方位角 / 天气预报与温度，显示在地图左上角
            Text(
                text = slotText,
                color = Color.White,
                fontSize = 10.sp,
                fontWeight = FontWeight.Medium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .align(Alignment.TopStart)
                    .padding(3.dp)
                    .background(Color(0xAA0B1219), RoundedCornerShape(4.dp))
                    .padding(horizontal = 5.dp, vertical = 2.dp)
            )
        }
        Text(
            text = "© OSM",
            color = Color.White.copy(alpha = 0.85f),
            fontSize = 6.sp,
            modifier = Modifier
                .align(Alignment.TopEnd)
                .padding(2.dp)
                .background(Color(0x88000000), RoundedCornerShape(2.dp))
                .padding(horizontal = 2.dp)
        )
    }
}

@Composable
private fun ActiveCallBody(
    active: com.hamdmr.app.data.ActiveCall,
    showGpsIcon: Boolean,
    showAprsIcon: Boolean,
    fallbackCallsign: String,
    flagIso: String?,
    trailing: (@Composable () -> Unit)? = null
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // 呼号过长时自动缩小字号，避免显示省略号
            var callSignSize by remember(active.callsign, fallbackCallsign) { mutableStateOf(26.sp) }
            if (flagIso != null) {
                // 呼号前显示对方国旗，字号与呼号一致（26dp）
                FlagIcon(flagIso, height = 26.dp)
                Spacer(Modifier.width(4.dp))
            }
            Text(
                text = active.callsign.ifBlank { fallbackCallsign.ifBlank { "${active.dmrId}" } },
                modifier = Modifier
                    .weight(1f)
                    .padding(start = 4.dp),
                color = TextPrimary,
                fontSize = callSignSize,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.SansSerif,
                letterSpacing = (-0.4).sp,
                maxLines = 1,
                softWrap = false,
                overflow = TextOverflow.Ellipsis,
                onTextLayout = { result ->
                    if (result.hasVisualOverflow && callSignSize.value > 16f) {
                        callSignSize = (callSignSize.value - 1f).sp
                    }                }
            )
            if (showGpsIcon) {
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Filled.SatelliteAlt,
                    contentDescription = "GPS 定位",
                    tint = Teal,
                    modifier = Modifier.size(13.dp)
                )
            }
            if (showAprsIcon) {
                Spacer(Modifier.width(4.dp))
                Icon(
                    imageVector = Icons.Filled.CellTower,
                    contentDescription = "APRS 定位",
                    tint = Teal,
                    modifier = Modifier.size(13.dp)
                )
            }
            trailing?.invoke()
        }
    }
}

@Composable
private fun IdleReadyBody(
    trailing: (@Composable () -> Unit)? = null
) {
    // 守听时不再显示“守听中”文字，仅保留右侧通话组与扫描按钮
    Column(modifier = Modifier.fillMaxWidth()) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Spacer(Modifier.weight(1f))
            trailing?.invoke()
        }
    }
}

@Composable
private fun ConnectingBody(ui: UiState) {
    // 正在订阅/认证/连接时不显示汉字，保持面板干净
}

@Composable
private fun DisconnectedReadyBody(onConnectClick: () -> Unit) {
    // 未连接时不显示连接服务器按钮，保持面板干净
}

@Composable
private fun UnconfiguredBody(ui: UiState, onOpenSettings: () -> Unit) {
    // 尚未配置时不显示提示文字和设置按钮，保持面板干净
}

@Composable
private fun CallTimer(startedAt: Long) {
    val elapsed by produceState(initialValue = 0L, key1 = startedAt) {
        while (true) {
            value = (System.currentTimeMillis() - startedAt).coerceAtLeast(0L)
            delay(200)
        }
    }
    val totalSeconds = elapsed / 1000
    Text(
        text = "%02d:%02d".format(totalSeconds / 60, totalSeconds % 60),
        // 与“距离与方位角”状态文字保持一致
        color = TextSecondary,
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium
    )
}

@Composable
private fun PulsingDot(color: Color, pulsing: Boolean) {
    val transition = rememberInfiniteTransition(label = "dot")
    val pulse by transition.animateFloat(
        initialValue = 0.4f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(700), RepeatMode.Reverse),
        label = "dotAlpha"
    )
    Box(contentAlignment = Alignment.Center) {
        if (pulsing) {
            Box(
                modifier = Modifier
                    .size(11.dp)
                    .clip(CircleShape)
                    .background(color.copy(alpha = 0.18f * pulse))
            )
        }
        Box(
            modifier = Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(if (pulsing) color.copy(alpha = 0.55f + 0.45f * pulse) else color.copy(alpha = 0.6f))
        )
    }
}

@Composable
private fun TgBadge(
    tgId: Int,
    name: String,
    modifier: Modifier = Modifier,
    onClick: (() -> Unit)? = null
) {
    val chipModifier = if (onClick != null) {
        Modifier
            .clip(RoundedCornerShape(11.dp))
            .background(PanelHigh.copy(alpha = 0.75f))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 3.dp)
    } else {
        Modifier
    }
    Column(modifier = modifier.then(chipModifier), horizontalAlignment = Alignment.End) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                tgId.toString(),
                // 通话组字号 21sp
                color = TextPrimary,
                fontSize = 21.sp,
                fontWeight = FontWeight.Bold,
                fontFamily = FontFamily.Monospace,
                maxLines = 1
            )
            if (onClick != null) {
                Icon(
                    Icons.Filled.KeyboardArrowDown,
                    contentDescription = "切换通话组",
                    tint = TextPrimary,
                    modifier = Modifier
                        .padding(start = 1.dp)
                        .size(15.dp)
                )
            }
        }
    }
}

private fun distanceKm(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val r = 6371.0
    val dLat = Math.toRadians(lat2 - lat1)
    val dLon = Math.toRadians(lon2 - lon1)
    val a = sin(dLat / 2) * sin(dLat / 2) +
        cos(Math.toRadians(lat1)) * cos(Math.toRadians(lat2)) * sin(dLon / 2) * sin(dLon / 2)
    return 2 * r * asin(sqrt(a.coerceIn(0.0, 1.0)))
}

private fun bearingDegrees(lat1: Double, lon1: Double, lat2: Double, lon2: Double): Double {
    val phi1 = Math.toRadians(lat1)
    val phi2 = Math.toRadians(lat2)
    val dLambda = Math.toRadians(lon2 - lon1)
    val y = sin(dLambda) * cos(phi2)
    val x = cos(phi1) * sin(phi2) - sin(phi1) * cos(phi2) * cos(dLambda)
    val deg = Math.toDegrees(atan2(y, x))
    return (deg + 360.0) % 360.0
}

private fun bearingLabel(degrees: Double): String {
    val index = (((degrees + 22.5) % 360.0) / 45.0).toInt().coerceIn(0, 7)
    return when (index) {
        0 -> "北"
        1 -> "东北"
        2 -> "东"
        3 -> "东南"
        4 -> "南"
        5 -> "西南"
        6 -> "西"
        else -> "西北"
    }
}

@Composable
private fun ScanFavoriteButton(scanning: Boolean, onClick: () -> Unit) {
    val transition = rememberInfiniteTransition(label = "scan")
    val angle by transition.animateFloat(
        initialValue = 0f,
        targetValue = 360f,
        animationSpec = infiniteRepeatable(tween(1400, easing = LinearEasing)),
        label = "scanAngle"
    )
    Box(
        modifier = Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(if (scanning) PanelHighest else PanelHigh.copy(alpha = 0.75f))
            .clickable(onClick = onClick)
            .semantics {
                contentDescription = if (scanning) "停止扫描收藏的通话组" else "扫描收藏的通话组"
            },
        contentAlignment = Alignment.Center
    ) {
        Icon(
            Icons.Filled.Autorenew,
            contentDescription = null,
            tint = if (scanning) TextPrimary else TextSecondary,
            modifier = Modifier
                .size(21.dp)
                .graphicsLayer { rotationZ = if (scanning) angle else 0f }
        )
    }
}

@Composable
private fun SignalRow(
    levelDbfs: Float,
    peakDbfs: Float,
    accent: Color,
    hint: String,
    active: Boolean,
    modifier: Modifier = Modifier
) {
    val bars = if (active) SignalMeter.barsFor(levelDbfs) else 0
    Row(
        modifier = modifier,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Row(
            verticalAlignment = Alignment.Bottom,
            horizontalArrangement = Arrangement.spacedBy(3.dp)
        ) {
            for (i in 0 until SignalMeter.BAR_COUNT) {
                val targetHeight = (4 + i * 2).dp
                val lit = i < bars
                val barColor by animateColorAsState(
                    targetValue = if (lit) accent else Stroke,
                    animationSpec = tween(120),
                    label = "barColor"
                )
                Box(
                    modifier = Modifier
                        .width(5.dp)
                        .height(targetHeight)
                        .clip(RoundedCornerShape(2.dp))
                        .background(barColor)
                )
            }
        }
        if (hint.isNotBlank()) {
            Spacer(Modifier.weight(1f))
            Text(
                hint,
                color = TextSecondary,
                fontSize = 9.sp,
                textAlign = TextAlign.End,
                maxLines = 1
            )
        }
    }
}

@Composable
private fun CallLogSection(
    entries: List<CallLogEntry>,
    visibleFields: List<String>,
    liveStartedAt: Long?,
    onConfigureRequest: () -> Unit,
    onCallsignClick: (CallLogEntry) -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val newestKey = entries.firstOrNull()?.id
    val wasAtTop = remember(newestKey) {
        listState.firstVisibleItemIndex == 0 && listState.firstVisibleItemScrollOffset == 0
    }
    LaunchedEffect(newestKey) {
        if (newestKey != null && wasAtTop) {
            listState.animateScrollToItem(0)
        }
    }
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp),
        shape = RoundedCornerShape(10.dp),
        color = Panel,
        border = BorderStroke(1.dp, Stroke.copy(alpha = 0.6f))
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(CallLogTitleHeight)
                    .padding(start = 4.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(
                    Icons.Filled.History,
                    contentDescription = null,
                    tint = TextSecondary,
                    modifier = Modifier.size(16.dp)
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    "通联记录",
                    color = TextPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold
                )
                if (entries.isNotEmpty()) {
                    Spacer(Modifier.width(7.dp))
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(50))
                            .background(PanelHigh)
                            .padding(horizontal = 6.dp, vertical = 1.dp)
                    ) {
                        Text(
                            entries.size.toString(),
                            color = TextSecondary,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 10.sp
                        )
                    }
                }
                Spacer(Modifier.weight(1f))
                TextButton(
                    onClick = onConfigureRequest,
                    contentPadding = PaddingValues(horizontal = 6.dp, vertical = 2.dp)
                ) {
                    Icon(
                        Icons.Filled.Tune,
                        contentDescription = null,
                        modifier = Modifier.size(14.dp),
                        tint = TextSecondary
                    )
                    Spacer(Modifier.width(2.dp))
                    Text(
                        "显示",
                        color = TextSecondary,
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }

            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(1.dp)
                    .background(Stroke.copy(alpha = 0.55f))
            )

            if (entries.isEmpty()) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Box(
                        modifier = Modifier
                            .size(46.dp)
                            .clip(CircleShape)
                            .background(PanelHigh),
                        contentAlignment = Alignment.Center
                    ) {
                        Icon(
                            Icons.Filled.Mic,
                            contentDescription = null,
                            tint = TextMuted,
                            modifier = Modifier.size(21.dp)
                        )
                    }
                    Spacer(Modifier.height(8.dp))
                    Text("暂无通联记录", color = TextSecondary, fontSize = 13.sp)
                    Spacer(Modifier.height(2.dp))
                    Text(
                        "守听或发射后，时间、呼号与通话组会自动记录在这里",
                        color = TextMuted,
                        fontSize = 10.sp,
                        textAlign = TextAlign.Center
                    )
                }
            } else {
                LazyColumn(
                    state = listState,
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f),
                    contentPadding = PaddingValues(top = 1.dp, bottom = 4.dp)
                ) {
                    itemsIndexed(entries, key = { _, entry -> entry.id }) { index, entry ->
                        CallLogRow(entry, visibleFields, liveStartedAt, onCallsignClick)
                        if (index < entries.lastIndex) {
                            Box(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 4.dp)
                                    .height(1.dp)
                                    .background(Stroke.copy(alpha = 0.35f))
                            )
                        }
                    }
                }
            }
        }
    }
}

private val timeFormatter = DateTimeFormatter.ofPattern("HH:mm:ss")

/** 通联记录数据行固定高度 */
private val CallLogRowHeight = 34.dp

/** 通联记录标题栏高度 */
private val CallLogTitleHeight = 38.dp

/** 通联记录每列的固定权重，保证同一字段在所有行中列边界严格对齐 */
private fun logColumnWeight(field: String): Float = when (field) {
    "TIME" -> 1.00f
    "CALLSIGN" -> 1.30f
    "NAME" -> 1.00f
    "ALIAS" -> 0.9f
    "DURATION" -> 0.5f
    "TALKGROUP" -> 0.80f
    "DMR_ID" -> 0.9f
    else -> 1f
}

@Composable
private fun CallLogRow(
    entry: CallLogEntry,
    visibleFields: List<String>,
    liveStartedAt: Long?,
    onCallsignClick: (CallLogEntry) -> Unit
) {
    val zone = remember { ZoneId.systemDefault() }
    val time = remember(entry.startedAt) { Instant.ofEpochMilli(entry.startedAt).atZone(zone).format(timeFormatter) }
    val flagIso = remember(entry.country) { CountryFlags.isoFor(entry.country) }
    // 仅当前真正进行中的通联记录实时读秒，通联结束后立即停止计时
    val isLive = entry.endedAt == null && liveStartedAt != null && entry.startedAt == liveStartedAt
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    LaunchedEffect(isLive) {
        if (isLive) {
            while (true) {
                now = System.currentTimeMillis()
                delay(1000)
            }
        }
    }
    val duration = remember(entry.startedAt, entry.endedAt, isLive, now) {
        val end = entry.endedAt ?: if (isLive) now else entry.startedAt
        val seconds = ((end - entry.startedAt) / 1000).coerceAtLeast(0)
        "${seconds}s"
    }

    // 每列按固定权重分配宽度，保证同一字段在所有行中左右边界一致（列对齐）
    val columnWeight: (String) -> Float = { field -> logColumnWeight(field) }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(CallLogRowHeight)
            .padding(horizontal = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        for (field in visibleFields) {
            when (field) {
                "TIME" -> Text(
                    time,
                    color = TextPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 1,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.weight(columnWeight(field))
                )
                "CALLSIGN" -> Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .weight(columnWeight(field))
                        .clip(RoundedCornerShape(4.dp))
                        .clickable { onCallsignClick(entry) }
                ) {
                    if (flagIso != null) {
                        FlagIcon(flagIso, height = 13.dp)
                        Spacer(Modifier.width(3.dp))
                    }
                    Text(
                        text = entry.callsign.ifBlank { "DMR ${entry.dmrId}" },
                        color = TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        fontFamily = if (entry.callsign.isBlank()) FontFamily.Monospace else FontFamily.SansSerif,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis
                    )
                }
                "NAME" -> Text(
                    text = entry.name.ifBlank { "--" },
                    color = if (entry.name.isBlank()) TextMuted else TextSecondary,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.weight(columnWeight(field))
                )
                "ALIAS" -> {
                    // 别名中剔除呼号、DMR ID、姓名（电台常把呼号/姓名写进 Talker Alias，记录里不再重复展示）
                    val aliasText = remember(entry.talkerAlias, entry.callsign, entry.name, entry.dmrId) {
                        var text = entry.talkerAlias.trim()
                        listOf(entry.callsign, entry.name, entry.dmrId.toString())
                            .filter { it.isNotBlank() }
                            .forEach { token -> text = text.replace(token, " ", ignoreCase = true) }
                        text.trim()
                    }
                    Text(
                        text = aliasText.ifBlank { "--" },
                        color = if (aliasText.isBlank()) TextMuted else TextSecondary,
                        fontSize = 13.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        textAlign = TextAlign.Start,
                        modifier = Modifier.weight(columnWeight(field))
                    )
                }
                "DURATION" -> Text(
                    duration,
                    color = TextSecondary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    maxLines = 1,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.weight(columnWeight(field))
                )
                "TALKGROUP" -> Text(
                    text = entry.talkgroupId.toString(),
                    color = TextPrimary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.weight(columnWeight(field))
                )
                "DMR_ID" -> Text(
                    text = entry.dmrId.toString(),
                    color = TextSecondary,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 13.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    textAlign = TextAlign.Start,
                    modifier = Modifier.weight(columnWeight(field))
                )
            }
        }
    }
}

@Composable
private fun PttBar(
    ui: UiState,
    hasMicPermission: Boolean,
    onRequestPermission: () -> Unit,
    onStartTx: () -> Boolean,
    onStopTx: () -> Unit
) {
    val active = ui.activeCall
    val isTx = active?.direction == CallDirection.TX
    val isRx = active?.direction == CallDirection.RX
    val ready = ui.linkState == LinkState.READY
    val pttToggle = ui.settings.pttToggle
    val canPress = ready && !isRx && !isTx
    val gestureAllowed = ready && !isRx
    val hint = when {
        !ready && ui.linkState == LinkState.DISCONNECTED && !ui.settings.isConfigured ->
            "请先在设置中填写 DMR ID 与热点安全密码"
        !ready && ui.linkState == LinkState.DISCONNECTED -> "未连接 · 请在设置中连接服务器"
        !ready -> ui.linkDetail
        isRx -> "对方正在发言，请稍候…"
        isTx -> if (pttToggle) "正在发射 · 点按停止" else "正在发射 · 松开结束"
        !hasMicPermission -> if (pttToggle) "点按此区域授权麦克风" else "按住此区域授权麦克风"
        else -> if (pttToggle) "点按发射，再点停止" else "按住发射，松开停止"
    }
    val haptic = LocalHapticFeedback.current
    val colors = when {
        isTx -> listOf(PttRed, PttRedDeep)
        else -> listOf(PanelHigh, PanelHigh)
    }
    val contentColor = when {
        isTx -> Color.White
        else -> TextPrimary
    }
    val borderColor = when {
        isTx -> PttRed
        else -> Stroke
    }

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp)
            .padding(bottom = 6.dp)
            .height(114.dp)
            .clip(RoundedCornerShape(10.dp))
            .background(Brush.verticalGradient(colors))
            .border(1.dp, borderColor, RoundedCornerShape(10.dp))
            .semantics {
                contentDescription = when {
                    isTx && pttToggle -> "PTT 正在发射，点按停止"
                    isTx -> "PTT 正在发射，松开结束"
                    pttToggle -> "PTT 点按发射"
                    else -> "PTT 按住发射"
                }
                role = Role.Button
            }
            .pointerInput(gestureAllowed, hasMicPermission, pttToggle, if (pttToggle) isTx else false) {
                if (!gestureAllowed) return@pointerInput
                if (pttToggle) {
                    detectTapGestures(
                        onTap = {
                            if (!hasMicPermission) {
                                onRequestPermission()
                            } else if (isTx) {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onStopTx()
                            } else {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                onStartTx()
                            }
                        }
                    )
                } else {
                    detectTapGestures(
                        onPress = {
                            if (!hasMicPermission) {
                                onRequestPermission()
                            } else {
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                val started = onStartTx()
                                if (started) {
                                    try {
                                        tryAwaitRelease()
                                    } finally {
                                        onStopTx()
                                    }
                                }
                            }
                        }
                    )
                }
            },
        contentAlignment = Alignment.Center
    ) {
        Column(
            modifier = Modifier.fillMaxWidth(),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text(
                text = "PTT",
                color = contentColor,
                fontSize = 26.sp,
                fontWeight = FontWeight.Black,
                letterSpacing = 2.sp
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = hint,
                color = contentColor.copy(alpha = if (isTx || canPress) 0.85f else 0.7f),
                fontSize = 10.sp,
                fontWeight = if (isTx) FontWeight.SemiBold else FontWeight.Normal,
                textAlign = TextAlign.Center,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun BmPanelDialog(
    ui: UiState,
    activeTalkgroups: List<BmTalkgroup>,
    countryOptions: List<Triple<Int, String, Int>>,
    onToggleCountry: (Int) -> Unit,
    onEnterTalkgroup: (BmTalkgroup) -> Unit,
    onClearCountries: () -> Unit,
    onDismiss: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }

    // 实时时钟：每秒刷新一次，用于通话时长滚动
    var nowSec by remember { mutableStateOf(System.currentTimeMillis() / 1000L) }
    LaunchedEffect(Unit) {
        while (true) {
            kotlinx.coroutines.delay(1000)
            nowSec = System.currentTimeMillis() / 1000L
        }
    }

    // 筛选：按选中的国家多选过滤；未选任何国家时显示全部
    val filtered = remember(activeTalkgroups, ui.bmSelectedCountries, ui.bmCountryOptions) {
        if (ui.bmSelectedCountries.isEmpty()) activeTalkgroups
        else activeTalkgroups.filter { tg ->
            viewModelCountryPrefix(tg.id, ui.bmCountryOptions) in ui.bmSelectedCountries
        }
    }

    // 下拉选项按 ISO（国旗）合并：同一国家的多个前缀合并为一项
    data class MenuItem(
        val iso: String,        // 国旗 ISO 代码，空字符串表示无国旗
        val displayName: String, // 有国旗=国家名；无国旗=通话组名
        val count: Int,
        val prefixes: List<Int>,
        val tgIds: List<Int>     // 无国旗时用于显示通话组 ID
    )
    // ISO → 标准国家名覆盖：优先使用标准名而非静态映射中的原始名
    val isoDisplayName = mapOf(
        "us" to "USA", "ca" to "Canada", "gb" to "UK", "de" to "Deutschland",
        "fr" to "France", "es" to "Spain", "it" to "Italy", "au" to "Australia",
        "cn" to "China", "jp" to "Japan", "kr" to "Korea", "br" to "Brazil",
        "ar" to "Argentina", "mx" to "Mexico", "ru" to "Russia", "se" to "Sweden",
        "no" to "Norway", "dk" to "Denmark", "fi" to "Finland", "nl" to "Netherlands",
        "be" to "Belgium", "ch" to "Switzerland", "at" to "Austria", "pl" to "Poland",
        "cz" to "Czechia", "sk" to "Slovakia", "hu" to "Hungary", "pt" to "Portugal",
        "ie" to "Ireland", "gr" to "Greece", "tr" to "Turkey", "il" to "Israel",
        "za" to "South Africa", "eg" to "Egypt", "in" to "India", "th" to "Thailand",
        "id" to "Indonesia", "ph" to "Philippines", "nz" to "New Zealand", "sg" to "Singapore"
    )
    val mergedCountryOptions: List<MenuItem> = remember(countryOptions) {
        countryOptions
            .groupBy { BmRepository.flagCodeForTalkgroup(it.first) }
            .flatMap { (iso, items) ->
                if (iso.length == 2) {
                    // 有国旗：合并为一项，显示标准国家名
                    listOf(
                        MenuItem(
                            iso = iso,
                            displayName = isoDisplayName[iso.lowercase()] ?: items.first().second,
                            count = items.sumOf { it.third },
                            prefixes = items.map { it.first },
                            tgIds = emptyList()
                        )
                    )
                } else {
                    // 无国旗：每个前缀单独一项，显示通话组名
                    items.map { (prefix, name, count) ->
                        MenuItem(
                            iso = "",
                            displayName = name,
                            count = count,
                            prefixes = listOf(prefix),
                            tgIds = listOf(prefix)
                        )
                    }
                }
            }
            .sortedByDescending { it.count }
    }

    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val dialogHeight = (screenHeightDp * 0.66).dp

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = PanelHigh,
        titleContentColor = TextPrimary,
        textContentColor = TextSecondary,
        shape = RoundedCornerShape(24.dp),
        modifier = Modifier.height(dialogHeight),
        confirmButton = {
            TextButton(onClick = onDismiss) { Text("关闭", color = TextPrimary) }
        },
        title = {
            // 标题行：Hose line + 实时状态（状态紧随其后）
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("Hose line", fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(8.dp))
                if (ui.bmLoading) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(11.dp),
                        strokeWidth = 1.5.dp,
                        color = TextPrimary
                    )
                    Spacer(Modifier.width(4.dp))
                }
                val st = ui.bmConnStatus
                val statusText = buildString {
                    append("实时：${ui.bmActiveIds.size} 活跃")
                    if (st.error.isNotEmpty()) append(" | ${st.error}")
                }
                Text(
                    text = statusText,
                    color = TextSecondary,
                    fontSize = 10.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f)
                )
                if (ui.bmSelectedCountries.isNotEmpty()) {
                    Spacer(Modifier.width(6.dp))
                    TextButton(
                        onClick = onClearCountries,
                        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 0.dp),
                        modifier = Modifier.height(20.dp)
                    ) {
                        Text("清除", color = TextPrimary, fontSize = 10.sp)
                    }
                }
            }
        },
        text = {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .fillMaxHeight()
            ) {

                    // Show 下拉：固定在标题下方，不随列表滚动
                    BoxWithConstraints(modifier = Modifier.fillMaxWidth()) {
                        val menuWidth = this.maxWidth
                        OutlinedButton(
                            onClick = { expanded = true },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            // 从完整静态映射查找已选中国家的名称（不依赖活跃列表）
                            val savedNames = ui.bmSelectedCountries.map { prefix ->
                                ui.bmCountryOptions.find { it.first == prefix }?.second
                                    ?: mergedCountryOptions.find { it.prefixes.contains(prefix) }?.displayName
                                    ?: "?$prefix"
                            }
                            val label = if (savedNames.isEmpty()) {
                                "Show: 全部"
                            } else {
                                "Show: " + savedNames.joinToString(", ")
                            }
                            Text(
                                label,
                                color = TextPrimary,
                                fontSize = 13.sp,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f)
                            )
                            Icon(Icons.Filled.KeyboardArrowDown, null, tint = TextSecondary)
                        }
                        DropdownMenu(
                            expanded = expanded,
                            onDismissRequest = { expanded = false },
                            containerColor = PanelHigh,
                            modifier = Modifier
                                .width(menuWidth)
                                .heightIn(max = dialogHeight - 140.dp)
                        ) {
                            DropdownMenuItem(
                                text = {
                                    Row(
                                        modifier = Modifier.fillMaxWidth(),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text("全部", fontSize = 13.sp, modifier = Modifier.weight(1f))
                                        if (ui.bmSelectedCountries.isEmpty()) {
                                            Text("✓", color = TextPrimary, fontSize = 14.sp)
                                        }
                                    }
                                },
                                onClick = {
                                    ui.bmSelectedCountries.toList().forEach { onToggleCountry(it) }
                                }
                            )
                            mergedCountryOptions.forEach { item ->
                                // 该国家的所有前缀是否都已被选中
                                val allSelected = item.prefixes.all { it in ui.bmSelectedCountries }
                                DropdownMenuItem(
                                    text = {
                                        Row(
                                            modifier = Modifier.fillMaxWidth(),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            if (item.iso.length == 2) {
                                                FlagIcon(item.iso, height = 12.dp)
                                                Spacer(Modifier.width(6.dp))
                                            }
                                            Text(
                                                item.displayName,
                                                fontSize = 13.sp,
                                                modifier = Modifier.weight(1f)
                                            )
                                            if (allSelected) {
                                                Text("✓", color = TextPrimary, fontSize = 14.sp)
                                            }
                                        }
                                    },
                                    onClick = {
                                        if (allSelected) {
                                            // 全部已选 → 取消全部
                                            item.prefixes.forEach { onToggleCountry(it) }
                                        } else {
                                            // 未全部选 → 补选未选的
                                            item.prefixes.forEach { p ->
                                                if (p !in ui.bmSelectedCountries) onToggleCountry(p)
                                            }
                                        }
                                    }
                                )
                            }
                        }
                    }
                    Spacer(Modifier.height(10.dp))

                    // 活跃通话组按钮：只有此区域滚动
                    if (filtered.isEmpty()) {
                        Text(
                            if (ui.bmConnStatus.rawEvents == 0)
                                "正在连接 Hose line 实时流，等待数据…"
                            else
                                "暂无符合条件的活跃通话组",
                            color = TextMuted,
                            fontSize = 12.sp
                        )
                    } else {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .weight(1f)
                                .verticalScroll(rememberScrollState())
                        ) {
                            // 每行 2 个，直接平铺不分类
                            val rows = filtered.chunked(2)
                            rows.forEach { rowItems ->
                                Row(modifier = Modifier.fillMaxWidth()) {
                                    rowItems.forEach { tg ->
                                        BmActiveButton(
                                            tg = tg,
                                            nowSec = nowSec,
                                            onClick = { onEnterTalkgroup(tg) },
                                            modifier = Modifier.weight(1f)
                                        )
                                    }
                                    if (rowItems.size == 1) {
                                        Spacer(Modifier.weight(1f))
                                    }
                                }
                            }
                        }
                    }
                }
            }
        )
}

/** 通话组严格归属国家/地区（TG 前 3 位 = MCC，与 ViewModel 一致） */
private fun viewModelCountryPrefix(tgId: Int, options: List<Pair<Int, String>>): Int {
    val s = tgId.toString()
    if (s.length < 3) return 0
    val mcc = s.substring(0, 3).toIntOrNull() ?: return 0
    return if (options.any { it.first == mcc }) mcc else 0
}

/** ISO alpha-2 → 旗帜 emoji（区域指示符字母） */
private fun flagEmoji(isoCode: String): String {
    if (isoCode.length != 2) return ""
    val base = 0x1F1E6
    val c0 = Character.codePointAt(isoCode, 0) - 'a'.code + base
    val c1 = Character.codePointAt(isoCode, 1) - 'a'.code + base
    return String(Character.toChars(c0)) + String(Character.toChars(c1))
}

/** 国旗位图内存缓存（ISO 代码 → 图片），避免重复下载 */
private val flagBitmapCache = object : LinkedHashMap<String, ImageBitmap>(64, 0.75f, true) {
    override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, ImageBitmap>?): Boolean =
        size > 160
}

/** 国旗图片：优先加载真实国旗 PNG，失败时回退到 emoji */
@Composable
private fun FlagIcon(isoCode: String, height: androidx.compose.ui.unit.Dp = 12.dp) {
    if (isoCode.length != 2) return
    val cached = synchronized(flagBitmapCache) { flagBitmapCache[isoCode] }
    val bitmap by produceState<ImageBitmap?>(initialValue = cached, isoCode) {
        if (value == null) {
            val loaded = withContext(Dispatchers.IO) {
                // 两个 CDN 依次回退
                val urls = listOf(
                    "https://flagcdn.com/w40/$isoCode.png",
                    "https://cdn.jsdelivr.net/gh/lipis/flag-icons/flags/4x3/$isoCode.png"
                )
                for (u in urls) {
                    try {
                        val conn = (URL(u).openConnection() as HttpURLConnection).apply {
                            connectTimeout = 6000
                            readTimeout = 6000
                        }
                        val bmp = conn.inputStream.use { BitmapFactory.decodeStream(it) }
                        if (bmp != null) return@withContext bmp.asImageBitmap()
                    } catch (_: Throwable) {
                    }
                }
                null
            }
            if (loaded != null) {
                synchronized(flagBitmapCache) { flagBitmapCache[isoCode] = loaded }
                value = loaded
            }
        }
    }
    val bmp = bitmap
    if (bmp != null) {
        Image(
            bitmap = bmp,
            contentDescription = null,
            modifier = Modifier
                .height(height)
                // 圆角 2dp，全部国旗位置统一生效
                .clip(RoundedCornerShape(2.dp))
        )
    } else {
        // 兜底：emoji 旗帜
        Text(flagEmoji(isoCode), fontSize = (height.value * 0.95f).sp)
    }
}

@Composable
private fun BmActiveButton(
    tg: BmTalkgroup,
    nowSec: Long,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    // 通话时长（秒）
    val duration = if (tg.startTime > 0) (nowSec - tg.startTime).coerceAtLeast(0) else 0
    val durMin = duration / 60
    val durSec = duration % 60
    val durText = if (tg.startTime > 0) "%d:%02d".format(durMin, durSec) else "--:--"

    Button(
        onClick = onClick,
        modifier = modifier.padding(4.dp).heightIn(min = 64.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = PanelHighest,
            contentColor = TextPrimary
        ),
        shape = RoundedCornerShape(14.dp),
        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 6.dp)
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (tg.flagCode.length == 2) {
                    FlagIcon(tg.flagCode, height = 12.dp)
                    Spacer(Modifier.width(4.dp))
                }
                Text(
                    "TG ${tg.id}",
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Medium,
                    color = TextPrimary.copy(alpha = 0.82f),
                    maxLines = 1
                )
                Spacer(Modifier.weight(1f))
                Text(
                    durText,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = TextPrimary.copy(alpha = 0.95f)
                )
            }
            Spacer(Modifier.height(2.dp))
            Text(
                tg.label,
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                color = TextPrimary
            )
            Spacer(Modifier.height(1.dp))
            Text(
                tg.source.ifBlank { "通话中…" },
                fontSize = 10.sp,
                color = TextSecondary.copy(alpha = 0.78f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}


