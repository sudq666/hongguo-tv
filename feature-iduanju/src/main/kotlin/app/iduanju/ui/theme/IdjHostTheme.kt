package app.iduanju.ui.theme

import android.content.Context

/**
 * 红果宿主 appearance 主题快照：键与宿主 `TvStyle` 存入 `appearance` 偏好的完全一致。
 * i短剧内嵌进红果后，深/浅、强调色、副色、玻璃态都跟随宿主当前选择，不在模块内写死。
 *
 * @param dark 是否深色；false = 浅色
 * @param accent 宿主强调色覆盖值，0 = 跟随主题默认色
 * @param accent2 宿主副强调色覆盖值，0 = 跟随主题默认色
 * @param glass 是否「玻璃（无色）」态；此时强调色取白、副色取浅蓝
 */
data class HostThemeSnapshot(
    val dark: Boolean,
    val accent: Int,
    val accent2: Int,
    val glass: Boolean,
)

object IdjHostTheme {
    private const val PREF_NAME = "appearance"
    private const val KEY_THEME = "theme"
    private const val KEY_ACCENT = "accent"
    private const val KEY_ACCENT2 = "accent2"
    private const val KEY_GLASS = "accent_glass"

    // 宿主 TvStyle.publishResolved 写入的「最终生效」快照：accent/accent2 这两项存的是
    // 用户覆盖值（0 = 跟随当前深浅主题默认色），只读覆盖值会让焦点配色与红果不一致，
    // 所以优先读已解析快照，缺失时才回落到覆盖值。
    private const val KEY_R_ACCENT = "r_accent"
    private const val KEY_R_ACCENT2 = "r_accent2"
    private const val KEY_R_DARK = "r_dark"
    private const val KEY_R_GLASS = "r_glass"

    fun snapshot(context: Context): HostThemeSnapshot {
        val prefs = runCatching {
            context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        }.getOrNull() ?: return HostThemeSnapshot(true, 0, 0, false)
        val glass = prefs.getBoolean(KEY_R_GLASS, prefs.getBoolean(KEY_GLASS, false))
        return HostThemeSnapshot(
            dark = prefs.getBoolean(KEY_R_DARK, prefs.getString(KEY_THEME, "dark") != "light"),
            accent = prefs.getInt(KEY_R_ACCENT, prefs.getInt(KEY_ACCENT, 0)),
            accent2 = prefs.getInt(KEY_R_ACCENT2, prefs.getInt(KEY_ACCENT2, 0)),
            glass = glass,
        )
    }

    fun isDark(context: Context): Boolean = snapshot(context).dark
}
