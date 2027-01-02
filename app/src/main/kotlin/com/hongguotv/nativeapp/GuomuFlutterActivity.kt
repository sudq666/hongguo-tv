package com.hongguotv.nativeapp

import android.content.Context
import android.content.Intent
import android.os.Bundle
import android.view.WindowManager
import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.android.RenderMode
import io.flutter.embedding.android.TransparencyMode
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel

/**
 * 果幕 Flutter 模块的内嵌承载页：由红果开发者模式显式拉起，与宿主同进程。
 *
 * 这里只桥接宿主与果幕之间的平台通道；果幕的界面、播放器、设置都在 Flutter 侧。
 * TV 盒子恒定按电视形态布局，不再回落到手机触屏布局。内嵌后果幕不再独立安装/自更新，
 * 版本跟随宿主统一发布。
 */
internal class GuomuFlutterActivity : FlutterActivity() {

    private var tvChannel: MethodChannel? = null
    private var deepLinkChannel: MethodChannel? = null
    private var shareChannel: MethodChannel? = null

    /** 复用宿主同一套外观/壁纸偏好；同进程 object 已在内存，这里补一次保险。 */
    override fun onCreate(savedInstanceState: Bundle?) {
        TvStyle.load(this)
        super.onCreate(savedInstanceState)
        // 独立 Activity 也铺宿主同款壁纸做最底层：果幕面板走薄膜/透明后，透出的是红果壁纸，
        // 不再是一块孤立的实色深底。Flutter 视图在其上透明叠加。
        window.decorView.background = TvBackdrop(this)
    }

    /**
     * 必须走 texture：SurfaceView 配 TransparencyMode.transparent 会把一个透明的
     * SurfaceView 叠到窗口最上层——透明 SurfaceView 既吃不到 decorView 的壁纸（整页发黑），
     * 又会让 video_player 的 SurfaceTexture 画面出不来（播放黑屏）。
     * FlutterTextureView 走硬件合成，既能透出宿主壁纸，也能正常渲染视频纹理。
     */
    override fun getRenderMode(): RenderMode = RenderMode.texture

    override fun getTransparencyMode(): TransparencyMode = TransparencyMode.transparent

    /**
     * 复用宿主预热的果幕引擎：不再每次进入都新建 FlutterEngine 冷启，
     * 二次进入基本是秒开（旧独立果幕 APK 就是进程常驻所以一点就出）。
     */
    override fun provideFlutterEngine(context: Context): FlutterEngine = GuomuEngine.obtain(context)

    /** 引擎归宿主统一管理，承载页销毁时不跟着销毁，下次进入继续复用。 */
    override fun shouldDestroyEngineWithHost(): Boolean = false

    /**
     * 复用引擎后，果幕的 Dart 侧仍停在上次的页面；播放直达必须回到果幕首页，
     * 不能让用户一进来看到上次的设置页或播放页。
     */
    private fun requestHome(retry: Boolean = true) {
        val channel = tvChannel ?: return
        runCatching {
            channel.invokeMethod(
                "goHome",
                null,
                object : MethodChannel.Result {
                    override fun success(result: Any?) = Unit

                    override fun error(code: String, msg: String?, details: Any?) {
                        if (retry) window.decorView.postDelayed({ requestHome(retry = false) }, 800)
                    }

                    override fun notImplemented() {
                        if (retry) window.decorView.postDelayed({ requestHome(retry = false) }, 800)
                    }
                },
            )
        }
    }

    /**
     * 进场后直接打开果幕自己的设置页（开发者模式「果幕 · 设置与账号」用）。
     * 引擎首帧未起来时通道调用会抛 MissingPluginException，这里做一次重试。
     */
    private fun requestSettingsPage(retry: Boolean = true) {
        val channel = tvChannel ?: return
        runCatching {
            channel.invokeMethod(
                "openSettings",
                null,
                object : MethodChannel.Result {
                    override fun success(result: Any?) = Unit

                    override fun error(code: String, msg: String?, details: Any?) {
                        if (retry) channel.invokeMethod("openSettings", null)
                    }

                    override fun notImplemented() {
                        if (retry) channel.invokeMethod("openSettings", null)
                    }
                },
            )
        }
    }

    /**
     * 主动把宿主当前外观推给果幕。
     *
     * 果幕引擎是预热复用的，Dart 侧只在进程启动时跑一次 main()，那次调用发生在
     * 通道还没注册的预热阶段，必然 MissingPluginException；而引擎复用后也不会再跑第二遍。
     * 所以由 Activity 在挂好通道后推两次：一次立刻、一次稍后（等 Dart 第一帧注册好 handler）。
     */
    private fun pushHostTheme() {
        val channel = tvChannel ?: return
        val payload = mapOf(
            "dark" to !TvStyle.isLight,
            "accent" to TvStyle.accent,
            "accent2" to TvStyle.accent2,
        )
        runCatching { channel.invokeMethod("hostTheme", payload) }
    }

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)

        tvChannel = MethodChannel(
            flutterEngine.dartExecutor.binaryMessenger,
            "com.guomu.huangguo/tv",
        ).also { channel ->
            channel.setMethodCallHandler { call, result ->
                when (call.method) {
                    // 宿主就是 TV 端，固定按电视形态。
                    "isTv" -> result.success(true)
                    "showIme" -> result.success(true)
                    // 果幕模块自己的主题令牌是写死的，进内嵌页后必须改读宿主「外观」里
                    // 当前生效的强调色/副色与深浅，否则焦点色和红果设置对不上。
                    "getHostTheme" -> result.success(
                        mapOf(
                            "dark" to !TvStyle.isLight,
                            "accent" to TvStyle.accent,
                            "accent2" to TvStyle.accent2,
                        ),
                    )
                    else -> result.notImplemented()
                }
            }
        }

        // 通道挂好就推外观；再补一次延迟推送，等 Dart 侧 handler 注册完成。
        window.decorView.post { pushHostTheme() }
        window.decorView.postDelayed({ pushHostTheme() }, 1200)

        if (intent?.getStringExtra(EXTRA_START) == START_SETTINGS) {            // 开发者模式「果幕 · 设置与账号」直达：进场直接压果幕设置页，不再先回果幕首页/播放壳，
            // 避免先闪一下模块界面再进设置；openSettings 本身只是把 SettingsPage 压进导航栈。
            window.decorView.post { requestSettingsPage() }
            window.decorView.postDelayed({ requestSettingsPage(retry = false) }, 1500)
            window.decorView.postDelayed({ requestSettingsPage(retry = false) }, 4000)
        } else {
            // 播放直达：复用引擎后先退回果幕首页，避免停在上次的设置/播放页。
            window.decorView.post { requestHome() }
        }

        deepLinkChannel = MethodChannel(
            flutterEngine.dartExecutor.binaryMessenger,
            "com.guomu.huangguo/deeplink",
        ).also { channel ->
            channel.setMethodCallHandler { call, result ->
                when (call.method) {
                    // 内嵌承载没有外部 deeplink 入参，回空即可。
                    "getInitialLink" -> result.success(intent?.data?.toString())
                    else -> result.notImplemented()
                }
            }
        }

        shareChannel = MethodChannel(
            flutterEngine.dartExecutor.binaryMessenger,
            "com.guomu.huangguo/share",
        ).also { channel ->
            channel.setMethodCallHandler { call, result ->
                if (call.method != "share") {
                    result.notImplemented()
                    return@setMethodCallHandler
                }
                val title = call.argument<String>("title").orEmpty()
                val text = call.argument<String>("text").orEmpty()
                val url = call.argument<String>("url").orEmpty()
                val shareText = listOf(title, text, url).filter { it.isNotBlank() }.joinToString("\n")
                val intent = Intent(Intent.ACTION_SEND).apply {
                    type = "text/plain"
                    putExtra(Intent.EXTRA_TITLE, title)
                    putExtra(Intent.EXTRA_TEXT, shareText)
                }
                runCatching { startActivity(Intent.createChooser(intent, "分享到")) }
                result.success(true)
            }
        }
    }

    override fun cleanUpFlutterEngine(flutterEngine: FlutterEngine) {
        tvChannel?.setMethodCallHandler(null)
        deepLinkChannel?.setMethodCallHandler(null)
        shareChannel?.setMethodCallHandler(null)
        tvChannel = null
        deepLinkChannel = null
        shareChannel = null
        super.cleanUpFlutterEngine(flutterEngine)
    }

    companion object {
        internal const val EXTRA_START = "com.hongguotv.nativeapp.EXTRA_START"
        internal const val START_SETTINGS = "settings"
    }
}
