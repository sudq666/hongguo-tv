package com.hongguotv.nativeapp

import io.flutter.embedding.android.FlutterActivity
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.plugin.common.MethodChannel

/**
 * 果幕 Flutter 模块的内嵌承载页：由红果开发者模式显式拉起，与宿主同进程。
 *
 * 这里只桥接宿主与果幕之间的平台通道；果幕的界面、播放器、设置都在 Flutter 侧。
 * TV 盒子恒定按电视形态布局，不再回落到手机触屏布局。
 */
internal class GuomuFlutterActivity : FlutterActivity() {

    private var tvChannel: MethodChannel? = null

    override fun configureFlutterEngine(flutterEngine: FlutterEngine) {
        super.configureFlutterEngine(flutterEngine)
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
    }

    override fun cleanUpFlutterEngine(flutterEngine: FlutterEngine) {
        tvChannel?.setMethodCallHandler(null)
        tvChannel = null
        super.cleanUpFlutterEngine(flutterEngine)
    }
}
