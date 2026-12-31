package app.iduanju.ui.tv

import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import app.iduanju.IdjApp
import app.iduanju.ui.theme.IdjTheme
import app.iduanju.ui.theme.IdjThemeColors
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private const val AUTO_SYNC_START_DELAY_MS = 2_200L

/**
 * 电视端入口（Android TV 桌面的 Leanback 入口）：横屏全屏、常亮，固定深色主题。
 * 自动多端同步：启动时与切到后台时各触发一次（需在 WebDAV 页开启）。
 */
class TvActivity : ComponentActivity() {
    internal var onBackKey: ((androidx.compose.ui.input.key.KeyEvent) -> Unit)? = null

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        val handleBackKey = onBackKey
        if (handleBackKey == null) return super.dispatchKeyEvent(event)
        if (event.keyCode != KeyEvent.KEYCODE_BACK && event.keyCode != KeyEvent.KEYCODE_ESCAPE) {
            return super.dispatchKeyEvent(event)
        }
        // 完整消费返回按键序列，避免松键后又触发系统返回。
        handleBackKey(androidx.compose.ui.input.key.KeyEvent(event))
        return true
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        TvDebugBridge.install()
        setContent {
            IdjTheme(dark = true) {
                Surface(Modifier.fillMaxSize(), color = IdjThemeColors.bg) { TvRoot() }
            }
        }
    }
}

@Composable
private fun TvRoot() {
    val activity = LocalContext.current as? TvActivity ?: return
    TvAutoRefreshSubscriptions()
    TvApp(activity)
}

/** 启动后延迟刷新一次订阅；回到前台时再次刷新。 */
@Composable
private fun TvAutoRefreshSubscriptions() {
    val owner = LocalLifecycleOwner.current
    val plugins = IdjApp.instance.plugins
    LaunchedEffect(plugins) {
        delay(AUTO_SYNC_START_DELAY_MS)
        plugins.autoRefreshSubscriptionsIfNeeded()
    }
    DisposableEffect(owner, plugins) {
        var sawFirstStart = false
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_START) {
                if (sawFirstStart) plugins.autoRefreshSubscriptionsIfNeeded()
                sawFirstStart = true
            }
        }
        owner.lifecycle.addObserver(observer)
        onDispose { owner.lifecycle.removeObserver(observer) }
    }
}
