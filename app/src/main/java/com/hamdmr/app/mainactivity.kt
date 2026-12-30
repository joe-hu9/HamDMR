package com.hamdmr.app

import android.os.Bundle
import android.view.KeyEvent
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.SystemBarStyle
import androidx.activity.viewModels
import com.hamdmr.app.ui.HamDmrApp
import com.hamdmr.app.ui.HamDmrViewModel
import com.hamdmr.app.ui.theme.HamDmrTheme

class MainActivity : ComponentActivity() {
    private val viewModel: HamDmrViewModel by viewModels()

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val state = viewModel.ui.value
        val code = event.keyCode

        // 恢复到 v1.0.71 行为：统一逻辑，不区分主页/设置页
        // 1. 先调用 handleHardwareKeyDown/Up（捕获绑定模式 + 主页 PTT/扫描）
        val handled = when (event.action) {
            KeyEvent.ACTION_DOWN -> {
                if (event.repeatCount == 0) {
                    viewModel.handleHardwareKeyDown(code)
                } else {
                    state.capturingHardwareKey || state.capturingScanKey ||
                        state.settings.hardwarePttKeyCode == code ||
                        state.settings.hardwareScanKeyCode == code
                }
            }
            KeyEvent.ACTION_UP -> viewModel.handleHardwareKeyUp(code)
            else -> false
        }
        if (handled) return true

        // 2. BACK 键：主动触发 OnBackPressedDispatcher（BackHandler）
        if (code == KeyEvent.KEYCODE_BACK && event.action == KeyEvent.ACTION_DOWN && event.repeatCount == 0) {
            onBackPressedDispatcher.onBackPressed()
            return true
        }

        // 3. 其余按键交给 super 正常分发
        return super.dispatchKeyEvent(event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge(
            statusBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT),
            navigationBarStyle = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        )
        super.onCreate(savedInstanceState)
        setContent {
            HamDmrTheme {
                HamDmrApp(viewModel)
            }
        }
    }
}
