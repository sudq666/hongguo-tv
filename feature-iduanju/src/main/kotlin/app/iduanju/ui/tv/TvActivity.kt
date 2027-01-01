package app.iduanju.ui.tv

import android.os.Bundle
import android.view.KeyEvent
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import app.iduanju.ui.theme.IdjHostTheme
import app.iduanju.ui.theme.IdjTheme
import app.iduanju.ui.theme.IdjThemeColors

/**
 * 电视端独立入口（Android TV 桌面 Leanback / 旧版外链兜底）：横屏全屏、常亮。
 *
 * 红果TV 开发者模式现在走同窗口内嵌（[TvModule.createView]），这里只负责被系统直接拉起的情况；
 * 两条路径共用同一套模块内容与返回桥，行为一致。
 */
class TvActivity : ComponentActivity(), TvSurfaceHost {

    /** 红果开发者模式直达的起始路由（片源/设置）；空表示正常首页。 */
    private val startRoute: String? by lazy { intent?.getStringExtra(EXTRA_START) }

    override fun leaveModule() = finish()

    // 独立页面保留「再按一次返回」防误触；内嵌到红果时使用宿主的实现。
    override val doubleBackToLeave: Boolean get() = true

    override fun dispatchKeyEvent(event: KeyEvent): Boolean {
        if (event.keyCode == KeyEvent.KEYCODE_BACK || event.keyCode == KeyEvent.KEYCODE_ESCAPE) {
            // 完整消费返回按键序列，避免松键后又触发系统返回；未挂载分发器时交回系统。
            if (!TvBackBridge.dispatch(event)) return super.dispatchKeyEvent(event)
            return true
        }
        return super.dispatchKeyEvent(event)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        TvDebugBridge.install()
        setContent {
            IdjTheme(dark = IdjHostTheme.isDark(this)) {
                Surface(Modifier.fillMaxSize(), color = IdjThemeColors.bg) {
                    TvModuleSurface(this, startRoute)
                }
            }
        }
    }

    companion object {
        /** 宿主拉起 i短剧 时用来直达某个二级页：sources / settings。 */
        const val EXTRA_START = "iduanju.start"
        const val START_SOURCES = TvModule.START_SOURCES
        const val START_SETTINGS = TvModule.START_SETTINGS
    }
}
