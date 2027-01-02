package app.iduanju.ui.tv

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import app.iduanju.ui.theme.IdjThemeColors
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.navigation.NavHostController
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import app.iduanju.ui.components.LocalReduceMotion
import app.iduanju.ui.components.rememberSystemReduceMotion
import app.iduanju.ui.tv.components.LocalTvOverlayHost
import app.iduanju.ui.tv.components.TvOverlay
import app.iduanju.ui.tv.components.TvOverlayHost
import app.iduanju.ui.tv.components.TvOverlayLayer
import app.iduanju.ui.tv.components.TvOverlaySpec
import app.iduanju.ui.tv.components.TvOverlayVariant
import app.iduanju.ui.tv.components.TvToastView
import app.iduanju.ui.tv.focus.LocalTvAtTabRoot
import app.iduanju.ui.tv.focus.LocalTvHooks
import app.iduanju.ui.tv.focus.LocalTvRegistry
import app.iduanju.ui.tv.focus.LocalTvToast
import app.iduanju.ui.tv.focus.RAIL_CATCH_ALL
import app.iduanju.ui.tv.focus.TvFocusEngine
import app.iduanju.ui.tv.focus.TvFocusRegistry
import app.iduanju.ui.tv.focus.TvKeyDispatcher
import app.iduanju.ui.tv.focus.TvKeyHooks
import app.iduanju.ui.tv.focus.TvToast

private const val EXIT_CONFIRM_WINDOW_MS = 2_000L
private const val EXIT_HINT = "再按一次退出 i短剧"

/**
 * 电视端根组合：独立 NavHost + 弹层宿主 + 轻提示；根节点的预览按键按原型 app.js 的顺序分发。
 *
 * host 是宿主（红果TV）侧的能力出口：独立 TvActivity 时退出即结束页面，内嵌时退回到开发者模式面板。
 */
@Composable
fun TvApp(host: TvSurfaceHost, startRoute: String? = null) {
    val registry = remember { TvFocusRegistry() }
    val hooks = remember { TvKeyHooks() }
    val overlays = remember { TvOverlayHost(registry) }
    val toast = remember { TvToast() }
    val nav = rememberNavController()
    val tab = rememberTabState(nav)
    val exit = remember { TvExitGuard(host, toast) }
    // 开发者模式管理窗直达的页面（片源 / 设置）；null 表示正常浏览直达。
    val directPanelRoute = when (startRoute) {
        TvModule.START_SOURCES -> TvRoutes.SOURCES
        TvModule.START_SETTINGS -> TvRoutes.SETTINGS
        else -> null
    }
    val dispatcher = remember(registry, hooks, overlays) { TvKeyDispatcher(registry, hooks, { overlays.top?.onKey }) { TvFocusEngine.focusContent(registry) } }
    val back: () -> Unit = {
        // 域名授权确认框优先接管返回键：返回即拒绝，解除阻塞等待。
        val authPending = app.iduanju.ui.components.DomainAuthHost.pending
        if (authPending != null) {
            authPending.finish(app.iduanju.ui.components.DomainAuthHost.Decision.DENY)
        } else when {
            overlays.closeTop() -> Unit
            hooks.pageBack?.invoke() == true -> Unit
            !tab.isAtRoot -> {
                // 管理窗直达片源/设置：返回直接退出模块回开发者面板，不先退到 i短剧 首页这一层。
                if (directPanelRoute != null && nav.currentDestination?.route == directPanelRoute) {
                    host.leaveModule()
                } else if (!nav.popBackStack(TvRoutes.HOME, inclusive = false)) {
                    nav.navigate(TvRoutes.HOME) {
                        popUpTo(nav.graph.id) { inclusive = true }
                        launchSingleTop = true
                    }
                }
            }
            else -> backAtTabRoot(registry, nav, tab.current, exit)
        }
    }
    // 返回键统一走模块自己的分发器：独立页面由 TvActivity 转交，内嵌时由宿主 dispatchKeyEvent 转交。
    SideEffect {
        TvBackBridge.install { native ->
            dispatcher.preview(androidx.compose.ui.input.key.KeyEvent(native)) { back() }
            true
        }
    }
    DisposableEffect(Unit) { onDispose { TvBackBridge.clear() } }
    // 由红果开发者模式直达片源 / 设置：只在首次组合时压栈一次。
    LaunchedEffect(Unit) {
        val target = when (startRoute) {
            TvModule.START_SOURCES -> TvRoutes.SOURCES
            TvModule.START_SETTINGS -> TvRoutes.SETTINGS
            else -> null
        }
        if (target != null && nav.currentDestination?.route != target) nav.navigate(target)
    }
    LaunchedEffect(tab.route) { exit.reset() }
    // 内嵌进红果TV 后不再自带联网自更新：升级统一由宿主发行线（新仓 Release）负责。
    // 域名授权确认框走主树 TvOverlayHost 弹层，按钮纳入 TV 焦点体系（可聚焦、有高亮环），不再用独立 Dialog。
    val authLayer = remember { mutableStateOf<TvOverlay?>(null) }
    LaunchedEffect(app.iduanju.ui.components.DomainAuthHost.pending) {
        val current = authLayer.value
        val req = app.iduanju.ui.components.DomainAuthHost.pending
        if (req != null) {
            if (current == null) {
                val focusKey = if (req.wildcard != null) "domain:wildcard" else "domain:host"
                val layer = overlays.open(
                    TvOverlaySpec(
                        title = "允许插件访问新域名？",
                        subtitle = "插件「${req.pluginName}」请求访问未声明的公网域名",
                        variant = TvOverlayVariant.Center,
                        autofocusKey = focusKey,
                    ) { TvDomainAuthPanel(req) },
                )
                authLayer.value = layer
            }
        } else {
            if (current != null) overlays.close(current)
            authLayer.value = null
        }
    }
    TvAppShell(TvAppModel(registry, hooks, overlays, toast, nav, tab.current, tab.isAtRoot, dispatcher, back))
    // 在 NavHost 之后注册，系统返回也先处理弹层和当前页。
    BackHandler(onBack = back)
}

private class TabState(val route: String, val current: String, val isAtRoot: Boolean)

/** 当前路由与所在一级 Tab；二级页返回后侧栏仍指向最近停留的 Tab。 */
@Composable
private fun rememberTabState(nav: NavHostController): TabState {
    val entry by nav.currentBackStackEntryAsState()
    val route = entry?.destination?.route ?: TvRoutes.HOME
    val isAtRoot = route in TvRoutes.TABS
    var lastTab by rememberSaveable { mutableStateOf(TvRoutes.HOME) }
    val current = if (isAtRoot) route else lastTab
    SideEffect { if (isAtRoot) lastTab = route }
    return remember(route, current) { TabState(route, current, isAtRoot) }
}

/** TvAppShell 需要的全部状态，避免超长参数列表。 */
private class TvAppModel(
    val registry: TvFocusRegistry, val hooks: TvKeyHooks, val overlays: TvOverlayHost, val toast: TvToast,
    val nav: NavHostController, val currentTab: String, val isAtTabRoot: Boolean,
    val dispatcher: TvKeyDispatcher, val back: () -> Unit,
)

@Composable
private fun TvAppShell(m: TvAppModel) {
    CompositionLocalProvider(
        LocalTvRegistry provides m.registry, LocalTvHooks provides m.hooks,
        LocalTvOverlayHost provides m.overlays, LocalTvToast provides m.toast,
        LocalTvAtTabRoot provides m.isAtTabRoot,
        LocalReduceMotion provides rememberSystemReduceMotion(),
    ) {
        Box(Modifier.fillMaxSize().onPreviewKeyEvent { m.dispatcher.preview(it) { m.back() } }) {
            TvAppBody(m)
            TvOverlayLayer(m.overlays)
            TvToastView(m.toast)
            app.iduanju.ui.components.SiteVerifyHostOverlay()
            // 片源访问未声明的公网域名时的授权窗：之前只在手机端定义、电视端从未挂载，
            // 导致插件请求在后台空等 60 秒后失败（整页无内容/封面全空）。
            app.iduanju.ui.components.DomainAuthHostOverlay()
        }
    }
}

@Composable
private fun TvAppBody(m: TvAppModel) {
    // 内嵌红果主窗口：根背景透明，透出宿主壁纸；兜底独立页面仍由 TvActivity 提供实色底。
    Box(Modifier.fillMaxSize().background(Color.Transparent)) {
        TvNavHost(m.nav, Modifier.fillMaxSize())
    }
}

/** Tab 根页面的返回：不在首页 → 回首页；已在首页 → 再按一次退出（退出动作交给宿主）。 */
private fun backAtTabRoot(registry: TvFocusRegistry, nav: NavHostController, currentTab: String, exit: TvExitGuard) {
    if (currentTab != TvRoutes.HOME) {
        switchTab(nav, registry, TvRoutes.HOME)
        return
    }
    exit.pressAgain()
}

/** 切换一级 Tab，保留各 Tab 的记忆，焦点停在侧栏。 */
private fun switchTab(nav: NavHostController, registry: TvFocusRegistry, route: String) {
    val currentRoute = nav.currentDestination?.route ?: return
    if (currentRoute == route || currentRoute !in TvRoutes.TABS) return
    registry.pageScope?.isPageFocusRestoreCancelled = true
    registry.skipInitialFocus = true
    nav.navigate(route) {
        popUpTo(nav.graph.startDestinationId) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

/** 「再按一次返回键退出」：2 秒内再按一次才退出（内嵌时是退回开发者模式面板）。 */
class TvExitGuard(private val host: TvSurfaceHost, private val toast: TvToast) {
    private var armedAt = 0L

    fun reset() { armedAt = 0L }

    fun pressAgain() {
        if (!host.doubleBackToLeave) {
            armedAt = 0L
            host.leaveModule()
            return
        }
        val now = System.currentTimeMillis()
        if (now - armedAt < EXIT_CONFIRM_WINDOW_MS) {
            armedAt = 0L
            host.leaveModule()
            return
        }
        armedAt = now
        toast.show(EXIT_HINT)
    }
}
