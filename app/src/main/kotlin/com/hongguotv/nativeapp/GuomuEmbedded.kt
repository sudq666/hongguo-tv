package com.hongguotv.nativeapp

import android.content.Intent
import android.view.View
import android.view.WindowManager
import io.flutter.embedding.android.FlutterView
import io.flutter.embedding.android.RenderMode
import io.flutter.embedding.android.TransparencyMode
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.embedding.engine.dart.DartExecutor
import io.flutter.plugin.common.MethodCall
import io.flutter.plugin.common.MethodChannel
import io.flutter.plugin.common.JSONMethodCodec

/**
 * 果幕（Flutter module）在红果主窗口内的内嵌承载。
 *
 * 以前果幕是独立 [GuomuFlutterActivity]，用户感受是「打开了另一个 APP」。
 * 这里改成：一个复用的 FlutterEngine + 一个 [FlutterView]，直接塞进红果侧栏右侧的内容区，
 * 与 i短剧 走同一套「开发者模式 → 同一窗口里的一个界面」的体验。
 *
 * 生命周期说明：引擎按需创建，退出开发者模式时整块释放（`destroy()`），
 * 下次进入重新创建，避免 Flutter 侧残留播放/定时器继续跑。
 */
internal class GuomuEmbedded(
    private val activity: MainActivity,
    private val onExit: () -> Unit,
) {
    private var engine: FlutterEngine? = null
    private var view: FlutterView? = null
    private var tvChannel: MethodChannel? = null
    private var deepLinkChannel: MethodChannel? = null
    private var shareChannel: MethodChannel? = null

    /** 创建（或复用）Flutter 视图；失败返回 null，调用方回落到独立页面。 */
    fun create(): View? {
        val host = engine ?: runCatching {
            FlutterEngine(activity.applicationContext).also { created ->
                io.flutter.plugins.GeneratedPluginRegistrant.registerWith(created)
                created.dartExecutor.executeDartEntrypoint(DartExecutor.DartEntrypoint.createDefault())
                registerChannels(created)
            }
        }.getOrNull() ?: return null
        engine = host
        val surface = view ?: runCatching {
            // surface 模式走 FlutterSurfaceView（TV / 播放器兼容最好），transparent 让渲染层 clear 成透明，
            // 这样才能透出宿主最底层的 TvBackdrop 壁纸；默认 opaque 会盖一块不透明黑底。
            FlutterView(
                activity,
                RenderMode.surface,
                TransparencyMode.transparent,
            ).also { created ->
                created.setBackgroundColor(android.graphics.Color.TRANSPARENT)
                created.attachToFlutterEngine(host)
            }
        }.getOrNull() ?: return null
        view = surface
        activity.window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        host.lifecycleChannel.appIsResumed()
        surface.requestFocus()
        return surface
    }

    /** 把宿主与果幕之间的平台通道补上（原来在 GuomuFlutterActivity 里做的事）。 */
    private fun registerChannels(host: FlutterEngine) {
        val messenger = host.dartExecutor.binaryMessenger
        tvChannel = MethodChannel(messenger, "com.guomu.huangguo/tv").also { channel ->
            channel.setMethodCallHandler { call, result ->
                when (call.method) {
                    // 宿主就是 TV 端，固定按电视形态。
                    "isTv" -> result.success(true)
                    "showIme" -> result.success(true)
                    else -> result.notImplemented()
                }
            }
        }
        deepLinkChannel = MethodChannel(messenger, "com.guomu.huangguo/deeplink").also { channel ->
            channel.setMethodCallHandler { call, result ->
                when (call.method) {
                    // 内嵌没有外部 deeplink 入参，回空即可。
                    "getInitialLink" -> result.success(null)
                    else -> result.notImplemented()
                }
            }
        }
        shareChannel = MethodChannel(messenger, "com.guomu.huangguo/share").also { channel ->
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
                runCatching { activity.startActivity(Intent.createChooser(intent, "分享到")) }
                result.success(true)
            }
        }
    }

    /**
     * 让果幕打开它自己的设置页（账号 / 播放与缓存 / 通知 / 权限）。
     *
     * 宿主只负责「用现成的页面」，不另写一套设置 UI：这里给 Flutter 侧发一条
     * `openSettings`，由果幕 TV 根页把它的 SettingsPage 压进导航栈。
     */
    fun openSettings() {
        val channel = tvChannel ?: return
        runCatching { channel.invokeMethod("openSettings", null) }
    }

    private var backStreak = 0
    private var lastBackAt = 0L

    /**
     * 返回键：先让 Flutter 自己的 Navigator 退一层（详情 → 首页）。
     *
     * 果幕自身在首页也会把 popRoute 回成「已处理」（它截了返回键），宿主没法从回包里区分
     * 「退了一层」还是「已经在首页」。所以这里按连击判定：连续两次返回（间隔 2.5 秒内）
     * 仍然都报已处理时，第二次就当作离开果幕，交回开发者模式面板。
     * 其它按键会打断这个连击计数。
     */
    fun onBack() {
        val host = engine
        val surface = view
        if (host == null || surface == null) {
            onExit()
            return
        }
        val now = android.os.SystemClock.uptimeMillis()
        if (backStreak > 0 && now - lastBackAt < 2_500L) {
            backStreak = 0
            lastBackAt = now
            onExit()
            return
        }
        lastBackAt = now
        val codec = JSONMethodCodec.INSTANCE
        val message = codec.encodeMethodCall(MethodCall("popRoute", null))
        var answered = false
        val replied = runCatching {
            host.dartExecutor.binaryMessenger.send("flutter/navigation", message) { reply ->
                answered = true
                val handled = reply?.let { runCatching { codec.decodeEnvelope(it) as? Boolean }.getOrNull() }
                if (handled != true) {
                    activity.runOnUiThread { if (engine != null) onExit() }
                } else {
                    backStreak += 1
                }
            }
        }.isSuccess
        if (!replied) {
            onExit()
            return
        }
        // 回包是异步的；600ms 内没人应答（Flutter 侧没有导航栈）就当没处理。
        activity.window.decorView.postDelayed({
            if (!answered && engine != null) onExit()
        }, 600L)
    }

    /** 任意其它按键都会打断「连按两次返回退出」的计数。 */
    fun noteOtherKey() {
        backStreak = 0
    }

    /** 暂停（模块被收起但引擎还在时用；当前实现是直接释放，这里留作扩展）。 */
    fun pause() {
        engine?.lifecycleChannel?.appIsPaused()
    }

    /** 整块释放：摘掉 FlutterView、销毁引擎、清窗口常亮。 */
    fun destroy() {
        activity.window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        tvChannel?.setMethodCallHandler(null)
        deepLinkChannel?.setMethodCallHandler(null)
        shareChannel?.setMethodCallHandler(null)
        tvChannel = null
        deepLinkChannel = null
        shareChannel = null
        val surface = view
        view = null
        runCatching { surface?.detachFromFlutterEngine() }
        runCatching { (surface?.parent as? android.view.ViewGroup)?.removeView(surface) }
        val host = engine
        engine = null
        runCatching { host?.destroy() }
    }
}
