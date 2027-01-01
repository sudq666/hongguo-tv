package com.hongguotv.nativeapp

import android.content.Context
import io.flutter.embedding.engine.FlutterEngine
import io.flutter.embedding.engine.FlutterEngineCache
import io.flutter.embedding.engine.dart.DartExecutor

/**
 * 果幕 Flutter 引擎的预热与复用。
 *
 * 原来每次点开果幕都由 [GuomuFlutterActivity] 现建一个 FlutterEngine：Dart VM 冷启动、
 * 8MB 的 libapp.so 与 libflutter.so 都要现加载，在电视盒子和模拟器上都要等好几秒，
 * 首帧前只有一张「正在准备内容…」的启动页。而旧独立果幕 APK 是常驻进程，点开就出界面，
 * 所以观感差距明显。
 *
 * 这里把引擎提前建好放进 [FlutterEngineCache]：
 * - 解锁开发者模式 / 打开「果幕 · i短剧」选择窗时就预热（用户在选的时候已经在加载）；
 * - [GuomuFlutterActivity] 直接复用这份引擎，不再每次重建，二次进入基本是秒开；
 * - 引擎随进程存活，不随承载页销毁，避免每次返回宿主都重新冷启。
 */
internal object GuomuEngine {

    private const val CACHE_KEY = "guomu-flutter-engine"

    /** 预热（幂等）。必须在主线程调用。 */
    fun warm(context: Context): FlutterEngine {
        FlutterEngineCache.getInstance().get(CACHE_KEY)?.let { return it }
        val engine = FlutterEngine(context.applicationContext, null, true)
        engine.dartExecutor.executeDartEntrypoint(DartExecutor.DartEntrypoint.createDefault())
        FlutterEngineCache.getInstance().put(CACHE_KEY, engine)
        return engine
    }

    /** 已预热的引擎；没预热过就直接建一份，保证承载页永远有引擎可用。 */
    fun obtain(context: Context): FlutterEngine =
        FlutterEngineCache.getInstance().get(CACHE_KEY) ?: warm(context)
}
