package app.iduanju.ui.theme

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext

/**
 * 统一外观：底色/文字/主题色全部对齐红果宿主（TvStyle，源自 StarScout TV 的 tokens）。
 * 内嵌进红果后三套界面必须像同一个应用，所以这里不再保留 i短剧 自己的墨黑 + 柠檬绿配色。
 *   ｜底色 #070B16，面板 = 白 5.5% 薄膜 + 白 12% 描边，字 #EEF3FF / #94A3C4，主题色青 #5EEAD4 → #7C8CFF
 *   ｜浅色：#E9EEFB 底、#0E1728 字、#0F9E8A → #4457D6 主题色，面板白 74%
 */
@androidx.compose.runtime.Immutable
data class IdjColors(
    val dark: Boolean,
    val bg: Color,
    val surface: Color,
    val elevated: Color,
    val text: Color,
    val secondary: Color,
    val accent: Color,
    val accentWarm: Color,
    val tertiary: Color,
    val glass: Color,
    val glassBorder: Color,
    val hairline: Color,
    val accentSoft: Color,
    val accentLine: Color,
    val onAccent: Color,
    val warmSoft: Color,
    val ok: Color,
    val okSoft: Color,
    val card: Color,
    val cardBorder: Color,
    val thumb: Color,
    val bar: Color,
    val sheet: Color,
    val rail: Color,
    val gold: Color,
    val silver: Color,
    val bronze: Color,
    val pin: Color,
    val dim: Color,
    val shadowSoft: Color,
    val shadowThumb: Color,
    val barShadow: Color,
    val ambientWarm: List<Color>,
    val ambientCool: List<Color>,
    /** Destructive actions, failures and the LIVE dot. */
    val danger: Color,
    val dangerSoft: Color,
    /** Coral-red heart for favorited dramas (iOS STVTheme.favorite). */
    val favorite: Color,
) {
    fun rankColor(r: Int): Color = when (r) { 1 -> gold; 2 -> silver; 3 -> bronze; else -> tertiary }
}

private val Dark = IdjColors(
    dark = true,
    bg = Color(0xFF070B16),
    surface = Color(0xFF121826),
    elevated = Color(0xFF1C2131),
    text = Color(0xFFEEF3FF),
    secondary = Color(0xFF94A3C4),
    accent = Color(0xFF5EEAD4),
    accentWarm = Color(0xFF7C8CFF),
    tertiary = Color(0xA394A3C4),
    glass = Color(0x0EFFFFFF),
    glassBorder = Color(0x1FFFFFFF),
    hairline = Color(0x1AFFFFFF),
    accentSoft = Color(0x265EEAD4),
    accentLine = Color(0x705EEAD4),
    onAccent = Color(0xFF04121A),
    warmSoft = Color(0x267C8CFF),
    ok = Color(0xFF5FD08A),
    okSoft = Color(0x245FD08A),
    card = Color(0x0EFFFFFF),
    cardBorder = Color(0x1CFFFFFF),
    thumb = Color(0x29FFFFFF),
    bar = Color(0xCC0B0F19),
    sheet = Color(0xFF0B0F19),
    rail = Color(0x0AFFFFFF),
    gold = Color(0xFFFFC740),
    silver = Color(0xFFC7D1E6),
    bronze = Color(0xFFDB8C52),
    pin = Color(0xD10B0F19),
    dim = Color(0x8F000000),
    shadowSoft = Color(0x00000000),
    shadowThumb = Color(0x00000000),
    barShadow = Color(0x57000000),
    ambientWarm = listOf(Color(0x245EEAD4), Color(0x0D2E6F63)),
    ambientCool = listOf(Color(0x1F7C8CFF), Color(0x0A2A2F52)),
    danger = Color(0xFFD98A8A),
    dangerSoft = Color(0x29D98A8A),
    favorite = Color(0xFFFF5FA8),
)

private val Light = IdjColors(
    dark = false,
    bg = Color(0xFFE9EEFB),
    surface = Color(0xFFFFFFFF),
    elevated = Color(0xFFF2F5FD),
    text = Color(0xFF0E1728),
    secondary = Color(0xFF5B6B8C),
    accent = Color(0xFF0F9E8A),
    accentWarm = Color(0xFF4457D6),
    tertiary = Color(0xAD5B6B8C),
    glass = Color(0x14101A30),
    glassBorder = Color(0x33101A30),
    hairline = Color(0x17101A30),
    accentSoft = Color(0x1C0F9E8A),
    accentLine = Color(0x5C0F9E8A),
    onAccent = Color(0xFFFFFFFF),
    warmSoft = Color(0x1F4457D6),
    ok = Color(0xFF1E9E57),
    okSoft = Color(0x1F1E9E57),
    card = Color(0xFFFFFFFF),
    cardBorder = Color(0x17101A30),
    thumb = Color(0xFFFFFFFF),
    bar = Color(0xD6E9EEFB),
    sheet = Color(0xFFF2F5FD),
    rail = Color(0x09101A30),
    gold = Color(0xFFDB9A00),
    silver = Color(0xFF8793AD),
    bronze = Color(0xFFC5733A),
    pin = Color(0xD6E9EEFB),
    dim = Color(0x57101A30),
    shadowSoft = Color(0x0F141416),
    shadowThumb = Color(0x1A141416),
    barShadow = Color(0x1F141416),
    ambientWarm = listOf(Color(0x170F9E8A), Color(0x0D4457D6)),
    ambientCool = listOf(Color(0x144457D6), Color(0x084457D6)),
    danger = Color(0xFFA8433C),
    dangerSoft = Color(0x1AA8433C),
    favorite = Color(0xFFE63984),
)

val LocalIdjColors = staticCompositionLocalOf { Dark }

/** The player, image viewer and readers stay dark: wrap them in `IdjTheme(dark = true)`. */
@Composable
fun IdjTheme(dark: Boolean = isSystemInDarkTheme(), content: @Composable () -> Unit) {
    // 颜色跟随宿主 appearance 偏好：深/浅、强调色、副色、玻璃态都以宿主当前选择为准。
    val snapshot = IdjHostTheme.snapshot(LocalContext.current)
    val base = if (snapshot.dark) Dark else Light
    val accent = when {
        snapshot.glass -> Color(0xFFFFFFFF)
        snapshot.accent != 0 -> Color(snapshot.accent)
        else -> base.accent
    }
    val accentWarm = when {
        snapshot.glass -> Color(0xFFC9D8F2)
        snapshot.accent2 != 0 -> Color(snapshot.accent2)
        else -> base.accentWarm
    }
    val colors = base.copy(
        accent = accent,
        accentWarm = accentWarm,
        onAccent = Color(0xFF04121A),
        accentSoft = accent.copy(alpha = 0.26f),
        accentLine = accent.copy(alpha = 0.70f),
    )
    val scheme = if (snapshot.dark) darkColorScheme(
        primary = colors.accent, onPrimary = colors.onAccent, background = colors.bg,
        surface = colors.surface, onBackground = colors.text, onSurface = colors.text,
        secondary = colors.secondary, error = colors.danger, surfaceContainer = colors.sheet, surfaceContainerLow = colors.sheet,
        surfaceContainerHigh = colors.sheet, outline = colors.glassBorder, outlineVariant = colors.hairline,
    ) else lightColorScheme(
        primary = colors.accent, onPrimary = colors.onAccent, background = colors.bg,
        surface = colors.surface, onBackground = colors.text, onSurface = colors.text,
        secondary = colors.secondary, error = colors.danger, surfaceContainer = colors.sheet, surfaceContainerLow = colors.sheet,
        surfaceContainerHigh = colors.sheet, outline = colors.glassBorder, outlineVariant = colors.hairline,
    )
    CompositionLocalProvider(LocalIdjColors provides colors) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

val IdjThemeColors: IdjColors
    @Composable get() = LocalIdjColors.current

/** The player always renders on black with the dark palette (spec `.pl`), whatever the app theme is. */
val IdjDarkColors: IdjColors get() = Dark
