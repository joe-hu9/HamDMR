package com.hamdmr.app.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Snackbar
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.hamdmr.app.ui.theme.Ink
import com.hamdmr.app.ui.theme.InkDeep
import com.hamdmr.app.ui.theme.PanelHigh
import com.hamdmr.app.ui.theme.HamDmrTheme
import com.hamdmr.app.ui.theme.Stroke
import com.hamdmr.app.ui.theme.TextPrimary
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map

@Composable
fun HamDmrApp(viewModel: HamDmrViewModel = viewModel()) {
    val snackbarHostState = remember { SnackbarHostState() }
    var showSettings by rememberSaveable { mutableStateOf(false) }
    val keepScreenOn by remember(viewModel) {
        viewModel.ui.map { it.settings.keepScreenOn }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = viewModel.ui.value.settings.keepScreenOn)
    // 当前主题：切换时 HamDmrTheme 内部按 key 强制整树重组换色
    val themeId by remember(viewModel) {
        viewModel.ui.map { it.settings.theme }.distinctUntilChanged()
    }.collectAsStateWithLifecycle(initialValue = viewModel.ui.value.settings.theme)
    val view = LocalView.current
    SideEffect {
        view.keepScreenOn = keepScreenOn
    }

    LaunchedEffect(Unit) {
        viewModel.events.collect { message ->
            snackbarHostState.currentSnackbarData?.dismiss()
            snackbarHostState.showSnackbar(message)
        }
    }

    BackHandler(enabled = showSettings) { showSettings = false }

    // 设置页打开时通知 ViewModel，避免硬件 PTT 按键拦截输入框键盘
    LaunchedEffect(showSettings) {
        viewModel.setSettingsOpen(showSettings)
    }

    HamDmrTheme(themeId = themeId) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Brush.verticalGradient(listOf(Ink, InkDeep)))
    ) {
        if (showSettings) {
            SettingsRoute(
                viewModel = viewModel,
                onBack = { showSettings = false }
            )
        } else {
            HomeRoute(
                viewModel = viewModel,
                onOpenSettings = { showSettings = true }
            )
        }

        SnackbarHost(
            hostState = snackbarHostState,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .navigationBarsPadding()
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) { data ->
            Snackbar(
                snackbarData = data,
                shape = RoundedCornerShape(16.dp),
                containerColor = PanelHigh,
                contentColor = TextPrimary,
                actionColor = com.hamdmr.app.ui.theme.Amber,
                modifier = Modifier.padding(bottom = 96.dp)
            )
        }
    }
    }
}

@Composable
private fun HomeRoute(
    viewModel: HamDmrViewModel,
    onOpenSettings: () -> Unit
) {
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    HomeScreen(
        ui = ui,
        viewModel = viewModel,
        onOpenSettings = onOpenSettings
    )
}

@Composable
private fun SettingsRoute(
    viewModel: HamDmrViewModel,
    onBack: () -> Unit
) {
    val settingsState = remember(viewModel) {
        viewModel.ui
            .map { state ->
                state.copy(activeCall = null, muted = false)
            }
            .distinctUntilChanged()
    }
    val initial = remember(viewModel) {
        viewModel.ui.value.copy(activeCall = null, muted = false)
    }
    val ui by settingsState.collectAsStateWithLifecycle(initialValue = initial)
    SettingsScreen(
        ui = ui,
        viewModel = viewModel,
        onBack = onBack
    )
}
