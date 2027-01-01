package app.iduanju.ui.theme

import android.content.Context

/**
 * 深/浅色跟随宿主：红果把外观存在 `appearance` 偏好里（键 theme = dark / light）。
 * 内嵌进红果时读同一份偏好，宿主切浅色这里跟着浅色，不再各看各的系统深色开关。
 */
object IdjHostTheme {
    private const val PREF_NAME = "appearance"
    private const val KEY_THEME = "theme"

    fun isDark(context: Context): Boolean {
        val prefs = runCatching {
            context.applicationContext.getSharedPreferences(PREF_NAME, Context.MODE_PRIVATE)
        }.getOrNull() ?: return true
        return prefs.getString(KEY_THEME, "dark") != "light"
    }
}
