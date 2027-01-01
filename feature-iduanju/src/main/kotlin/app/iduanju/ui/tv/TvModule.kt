package app.iduanju.ui.tv

import android.content.Context
import android.view.View
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalConfiguration
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import kotlin.math.roundToInt
import app.iduanju.IdjApp
import app.iduanju.ui.theme.IdjHostTheme
import app.iduanju.ui.theme.IdjTheme
import kotlinx.coroutines.delay

/**
 * 宿主（红果TV）侧的回调：内嵌模块不再自己持有 Activity，退出统一交回宿主。
 * 果幕/i短剧 从开发者模式打开后是「同一窗口里的一个界面」，返回即回到开发者模式面板。
 */
interface TvSurfaceHost {
    fun leaveModule()

    /** 独立页面用「再按一次返回」防误触；内嵌在宿主里时单次返回直接回上一屏。 */
    val doubleBackToLeave: Boolean get() = true
}

/**
 * 宿主按键桥：模块把内部按键分发器挂到这里，宿主在自己的 dispatchKeyEvent 里把返回键转交过来。
 * 未挂载（模块没在显示）时返回 false，宿主按自己的返回逻辑处理。
 */
object TvBackBridge {
    @Volatile
    private var handler: ((android.view.KeyEvent) -> Boolean)? = null

    fun install(next: (android.view.KeyEvent) -> Boolean) {
        handler = next
    }

    fun clear() {
        handler = null
    }

    fun dispatch(event: android.view.KeyEvent): Boolean = handler?.invoke(event) ?: false
}

/**
 * 红果宿主内嵌 i短剧 的唯一入口（对外只暴露 android View，宿主不需要 Compose 依赖）：
 * 返回一个可直接 addView 的 ComposeView，宿主左侧栏、壁纸、焦点体系都还在。
 */
object TvModule {
    const val START_SOURCES = "sources"
    const val START_SETTINGS = "settings"

    fun createView(context: Context, host: TvSurfaceHost, startRoute: String? = null): View {
        IdjApp.init(context.applicationContext)
        return ComposeView(context).apply {
            setContent {
                IdjTheme(dark = IdjHostTheme.isDark(context)) {
                    // 内嵌进红果主窗口：根背景透明，透出宿主壁纸；面板用半透薄膜叠在壁纸上。
                    Surface(Modifier.fillMaxSize(), color = Color.Transparent) {
                        TvModuleSurface(host, startRoute)
                    }
                }
            }
        }
    }
}

/**
 * 模块内容：订阅自动刷新 + 根组合；独立 TvActivity 与宿主内嵌共用这一条路径。
 * 内嵌时可用宽度比全屏窄（宿主左侧栏占了 112dp），因此把 Configuration.screenWidthDp
 * 校正成真实可用宽度，页面里按屏宽算列宽/边距的地方才不会溢出到屏幕外。
 */
@Composable
internal fun TvModuleSurface(host: TvSurfaceHost, startRoute: String? = null) {
    TvAutoRefreshSubscriptions()
    val base = LocalConfiguration.current
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val availableDp = maxWidth.value.roundToInt()
        if (availableDp in 320 until base.screenWidthDp) {
            val narrowed = remember(base, availableDp) {
                android.content.res.Configuration(base).apply { screenWidthDp = availableDp }
            }
            CompositionLocalProvider(LocalConfiguration provides narrowed) {
                TvApp(host, startRoute)
            }
        } else {
            TvApp(host, startRoute)
        }
    }
}

private const val AUTO_SYNC_START_DELAY_MS = 2_200L

/** 启动后延迟刷新一次订阅；回到前台时再刷新。 */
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
