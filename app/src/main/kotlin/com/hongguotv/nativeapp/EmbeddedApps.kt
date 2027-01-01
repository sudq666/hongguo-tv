package com.hongguotv.nativeapp

/**
 * 开发者模式下并列的两个内嵌模块（与宿主同 APK、同进程）。
 *
 * 果幕是 Flutter module，i短剧是 Compose module；都由宿主显式组件/内嵌承载页拉起，
 * 不再有独立安装包，也不申请桌面图标。
 */
internal data class EmbeddedApp(
    val key: String,
    val label: String,
    /** 内嵌入口类名：果幕为宿主 GuomuFlutterActivity，短剧为模块 TvActivity。 */
    val activity: String?,
) {
    companion object {
        /** 果幕（Flutter TV 版）。 */
        val GUOMU = EmbeddedApp(
            key = "guomu",
            label = "果幕",
            activity = "com.hongguotv.nativeapp.GuomuFlutterActivity",
        )

        /** i短剧（Compose TV 入口 TvActivity）。 */
        val IDUANJU = EmbeddedApp(
            key = "iduanju",
            label = "i短剧",
            activity = "app.iduanju.ui.tv.TvActivity",
        )

        val ALL = listOf(GUOMU, IDUANJU)
    }
}
