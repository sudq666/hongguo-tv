package com.hongguotv.nativeapp

import android.content.Intent
import android.view.WindowManager
import io.flutter.embedding.android.FlutterActivity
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
                    else -> result.notImplemented()
                }
            }
        }

        if (intent?.getStringExtra(EXTRA_START) == START_SETTINGS) {
            window.decorView.postDelayed({ requestSettingsPage() }, 1500)
            window.decorView.postDelayed({ requestSettingsPage(retry = false) }, 4000)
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
