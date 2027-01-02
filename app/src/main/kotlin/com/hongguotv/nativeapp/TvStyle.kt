// SPDX-License-Identifier: GPL-3.0-only
package com.hongguotv.nativeapp

// TV 界面的公共颜色及背景样式；调整公共外观时优先查看此处。
// 外观完全照搬 StarScout TV（android/app/src/tv/assets/tv/tv.css）：
//   深色：底色 #070b16，面板 = 白 5.5% 薄膜 + 白 12% 描边，字 #eef3ff / #94a3c4，主题色青 #5eead4 → #7c8cff
//   浅色：底色 #e9eefb，面板 = 白 74%（强态 94%）+ 深墨 10% 描边，字 #0e1728 / #5b6b8c，主题色 #0f9e8a → #4457d6
// 焦点统一是 StarScout 那一套：主题色渐变实底 + 深墨字 #04121a + 外发光，不再用白色半透明底。

import android.content.Context
import android.graphics.Color
import android.graphics.drawable.Drawable
import android.graphics.drawable.GradientDrawable
import android.graphics.drawable.LayerDrawable
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Shared native colors and shapes.
 *
 * 背景由 TvBackdrop 画壁纸，面板和卡片用 StarScout 同款半透明薄膜叠在上面；
 * 透明度只作用在最底层的背景图上，面板保持固定通透度，保证盒子上不掉帧。
 */
object TvStyle {
    data class Palette(
        val id: String,
        val label: String,
        val wallpaper: String,
        /** true = StarScout 的浅色模式（浅底 + 深字 + 白面板）。 */
        val light: Boolean,
        /** 面板白度：对应 CSS 的 --panel。 */
        val panelWhite: Float,
        /** 强面板白度：对应 --panel-strong。 */
        val strongWhite: Float,
        /** 描边：对应 --line / --line-strong。 */
        val line: Int,
        val lineStrong: Int,
        val fg: Int,
        val dim: Int,
        val accent: Int,
        val accent2: Int,
        /** 壁纸底衬：深色压黑、浅色提白。 */
        val scrim: Int,
        val base: Int,
        /** 弹层实底：深色 #0B0F19 90%，浅色白 96%（不再用 5.5% 薄膜）。 */
        val modal: Int,
        val modalLine: Int,
        /** 错误/删除这类提示色，跟主题一起深浅切换。 */
        val danger: Int,
    )

    private fun argb(a: Int, r: Int, g: Int, b: Int) = Color.argb(a, r, g, b)
    private fun hex(value: String) = Color.parseColor(value)

    val themes = listOf(
        Palette(
            id = "dark", label = "深色", wallpaper = "city", light = false,
            panelWhite = .055f, strongWhite = .10f,
            line = argb(31, 255, 255, 255), lineStrong = argb(56, 255, 255, 255),
            fg = hex("#EEF3FF"), dim = hex("#94A3C4"),
            accent = hex("#5EEAD4"), accent2 = hex("#7C8CFF"),
            scrim = argb(153, 7, 11, 22), base = hex("#070B16"),
            modal = argb(204, 11, 15, 25), modalLine = argb(31, 255, 255, 255),
            danger = hex("#D98A8A"),
        ),
        Palette(
            id = "light", label = "浅色", wallpaper = "hills", light = true,
            panelWhite = .74f, strongWhite = .94f,
            line = argb(26, 16, 26, 48), lineStrong = argb(51, 16, 26, 48),
            fg = hex("#0E1728"), dim = hex("#5B6B8C"),
            accent = hex("#0F9E8A"), accent2 = hex("#4457D6"),
            scrim = argb(150, 233, 238, 251), base = hex("#E9EEFB"),
            modal = argb(240, 255, 255, 255), modalLine = argb(26, 16, 26, 48),
            danger = hex("#A8433C"),
        ),
    )

    /** 背景图：与 StarScout TV 同一套素材与命名。 */
    private val wallpaperKeys = listOf("aurora", "stars", "city", "hills", "local", "none")
    private val wallpaperLabels = listOf("极光", "星空", "城市夜", "山峦", "本地图片", "不用背景图")

    /** 旧键落到新外观上：旧的三套玻璃主题并到 StarScout 的深/浅两套。 */
    private val legacyThemes = mapOf("night" to "dark", "bright" to "light", "gradient" to "dark")
    private val legacyWallpaperKeys = mapOf(
        "auto" to "aurora", "night" to "city", "lake" to "hills", "gradient" to "aurora",
    )

    var current: Palette = themes.first()
        private set

    /** 背景图透明度：档位照搬 StarScout（15/30/45/60/80），只作用在背景图层。 */
    val opacitySteps = listOf(15, 30, 45, 60, 80)
    var opacity: Int = 45
        private set

    /** 主题色覆盖；0 表示跟随当前外观主题的强调色。 */
    private var accentOverride: Int = 0
    private var accentOverride2: Int = 0

    /** 「玻璃」无色档：不点亮任何颜色，焦点是一块通透玻璃板 + 深墨字。 */
    private var accentGlass: Boolean = false
    private var wallpaperChoice: String = "aurora"

    /**
     * 已解析外观快照的键名，必须是 `appearance` 偏好内的固定字段；
     * feature-iduanju 的 IdjHostTheme 用同样的字面量读取，改这里要同步改那边。
     */
    private const val KEY_RESOLVED_ACCENT = "r_accent"
    private const val KEY_RESOLVED_ACCENT2 = "r_accent2"
    private const val KEY_RESOLVED_DARK = "r_dark"
    private const val KEY_RESOLVED_GLASS = "r_glass"

    private fun prefs(context: Context) = context.getSharedPreferences("appearance", Context.MODE_PRIVATE)

    fun load(context: Context) {
        val p = prefs(context)
        val id = p.getString("theme", "dark") ?: "dark"
        val mapped = legacyThemes[id] ?: id
        current = themes.firstOrNull { it.id == mapped } ?: themes.first()
        val savedOpacity = p.getInt("opacity", 45)
        opacity = opacitySteps.minByOrNull { abs(it - savedOpacity) } ?: 45
        accentOverride = p.getInt("accent", 0)
        accentOverride2 = p.getInt("accent2", 0)
        accentGlass = p.getBoolean("accent_glass", false)
        val saved = p.getString("wallpaper", null)
            ?: current.wallpaper
        wallpaperChoice = when {
            saved in wallpaperKeys -> saved
            else -> legacyWallpaperKeys[saved] ?: current.wallpaper
        }
        if (wallpaperChoice == "local" && !LocalWallpaper.exists(context)) wallpaperChoice = current.wallpaper
        publishResolved(context)
    }

    /**
     * 把「已解析」的实际外观写成快照供内嵌模块读取。
     *
     * i短剧是同进程的独立 Compose 模块，编译上不能依赖 app 模块的 TvStyle，
     * 而 `accent`/`accent2` 偏好里存的是「覆盖值」（0 = 跟随主题默认色），
     * 模块只读覆盖值时会拿不到深浅主题各自的默认强调色，表现为焦点配色和红果对不上。
     * 这里在每次外观变化后把最终生效的颜色落盘，模块直接读快照即可与宿主完全一致。
     */
    fun publishResolved(context: Context) {
        prefs(context).edit()
            .putInt(KEY_RESOLVED_ACCENT, accent)
            .putInt(KEY_RESOLVED_ACCENT2, accent2)
            .putBoolean(KEY_RESOLVED_DARK, !isLight)
            .putBoolean(KEY_RESOLVED_GLASS, accentGlass)
            .apply()
    }

    fun select(context: Context, palette: Palette) {
        // 只换深浅模式，背景图由「背景图」那一项单独决定（与 StarScout 一致）。
        current = palette
        prefs(context).edit().putString("theme", palette.id).apply()
        publishResolved(context)
    }

    fun setOpacity(context: Context, value: Int) {
        opacity = opacitySteps.minByOrNull { abs(it - value) } ?: 45
        prefs(context).edit().putInt("opacity", opacity).apply()
    }

    fun setAccent(context: Context, color: Int?, color2: Int? = null, glass: Boolean = false) {
        accentGlass = glass
        accentOverride = if (glass) 0 else (color ?: 0)
        accentOverride2 = if (glass) 0 else (color2 ?: color ?: 0)
        prefs(context).edit()
            .putInt("accent", accentOverride)
            .putInt("accent2", accentOverride2)
            .putBoolean("accent_glass", accentGlass)
            .apply()
        publishResolved(context)
    }

    fun setWallpaper(context: Context, key: String) {
        wallpaperChoice = if (key in wallpaperKeys) key else current.wallpaper
        prefs(context).edit().putString("wallpaper", wallpaperChoice).apply()
    }

    val wallpaperOptions: List<Pair<String, String>> get() = wallpaperKeys.zip(wallpaperLabels)
    fun wallpaperOptionIndex(): Int = wallpaperKeys.indexOf(wallpaperChoice).coerceAtLeast(0)
    fun wallpaperLabel(): String = wallpaperLabels[wallpaperOptionIndex()]
    fun wallpaperKey(): String = wallpaperChoice

    /** true = 浅色模式：壁纸层要提白、面板是白膜、文字用深墨。 */
    val isLight: Boolean get() = current.light

    /** 背景图可见度：直接就是档位值（0.15–0.8），与 StarScout 的背景层一致。 */
    fun wallpaperVisibility(): Float = opacity / 100f

    private fun veil(color: Int, alpha: Float): Int {
        val a = (Color.alpha(color) * alpha).toInt().coerceIn(0, 255)
        return Color.argb(a, Color.red(color), Color.green(color), Color.blue(color))
    }

    private fun dp(context: Context, value: Float): Float = value * context.resources.displayMetrics.density

    /** 面板：StarScout 的 --panel 薄膜，白 5.5%（深色）/ 74%（浅色）+ 细描边 + 顶部一点提亮。 */
    fun glass(context: Context, radius: Int = 14): Drawable {
        val r = dp(context, radius.toFloat())
        val body = GradientDrawable().apply {
            setColor(veil(Color.WHITE, TvStyle.current.panelWhite))
            cornerRadius = r
            setStroke(maxOf(1, dp(context, 1f).roundToInt()), if (isLight) TvStyle.current.lineStrong else TvStyle.current.line)
        }
        val sheen = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(
                veil(Color.WHITE, if (isLight) .26f else .07f),
                veil(Color.WHITE, if (isLight) .04f else .012f),
            ),
        ).apply { cornerRadius = r }
        return LayerDrawable(arrayOf(body, sheen))
    }

    /**
     * 弹层实底：跟主题同一块玻璃——深色 80% 墨底、浅色 94% 白底，边缘是主题色细描边 + 顶部微高光。
     * 之前用 90%/96% 实底且描边是中性的白/墨，深色下弹窗像一块死黑面板，和页面薄膜面板割裂。
     */
    fun modal(context: Context, radius: Int = 14): Drawable {
        val r = dp(context, radius.toFloat())
        val rim = if (accentGlass) TvStyle.current.modalLine else veil(accent, if (isLight) .20f else .28f)
        val body = GradientDrawable().apply {
            setColor(TvStyle.current.modal)
            cornerRadius = r
            setStroke(maxOf(1, dp(context, 1f).roundToInt()), rim)
        }
        val sheen = GradientDrawable(
            GradientDrawable.Orientation.TOP_BOTTOM,
            intArrayOf(veil(Color.WHITE, if (isLight) .10f else .05f), veil(Color.WHITE, .012f)),
        ).apply { cornerRadius = r }
        return LayerDrawable(arrayOf(body, sheen))
    }

    /** 焦点：StarScout 的「主题色渐变实底 + 深墨字 + 外发光」，全站只有这一种焦点色。 */
    fun focus(context: Context, radius: Int = 8): Drawable {
        val r = dp(context, radius.toFloat())
        val halo = GradientDrawable().apply {
            setColor(Color.TRANSPARENT)
            cornerRadius = r
            setStroke(dp(context, 6f).roundToInt(), veil(accent, if (isLight) .22f else .30f))
        }
        val body = GradientDrawable(GradientDrawable.Orientation.LEFT_RIGHT, intArrayOf(accent, accent2)).apply {
            cornerRadius = r
        }
        return LayerDrawable(arrayOf(halo, body))
    }

    /** 兼容旧调用：焦点一律走 [focus]。 */
    fun glow(context: Context, fill: Int, border: Int, radius: Int = 7): Drawable = focus(context, radius)

    /**
     * 文字型控件（chip / 按钮 / tab / 选集格）的焦点底。
     * 聚焦 = 主题色渐变实底；未聚焦沿用卡片的薄膜与选中态。
     * 之前这些控件误用了图片卡的 [card]（提亮 + 2.5dp 内环 + 6dp 外光），
     * 在小尺寸上会显示成一圈"白框"，和全站焦点不一致。
     */
    fun chip(context: Context, focused: Boolean, selected: Boolean = false, radius: Int = 10): Drawable =
        if (focused) focus(context, radius) else card(context, false, selected)

    /** [chip] 底上对应的字色：聚焦深墨、选中主题色、其余前景色。 */
    fun chipInk(focused: Boolean, selected: Boolean): Int = when {
        focused -> onAccent
        selected -> accent
        else -> text
    }

    val background get() = current.base

    /** 壁纸上的压层颜色：深色模式压黑，浅色模式提白。 */
    val scrimColor: Int get() = current.scrim
    val surface get() = veil(Color.WHITE, TvStyle.current.panelWhite)
    val raised get() = veil(Color.WHITE, current.strongWhite)
    val accent get(): Int = when {
        accentGlass -> Color.WHITE
        accentOverride != 0 -> accentOverride
        else -> current.accent
    }
    val accent2 get(): Int = when {
        accentGlass -> hex("#C9D8F2")
        accentOverride != 0 -> if (accentOverride2 != 0) accentOverride2 else accentOverride
        else -> current.accent2
    }
    /** 焦点底上的字：StarScout 用 #04121a。 */
    val onAccent get() = hex("#04121A")
    val text get() = current.fg
    val muted get() = current.dim
    val outline get() = if (isLight) TvStyle.current.lineStrong else current.line
    const val POSTER_ASPECT = .7f

    /** 弹层里的按键/密码格底色：深色白 11% 灰阶，浅色深墨 8%，保证边界可见。 */
    val keyFill get() = if (isLight) argb(20, 16, 26, 48) else argb(28, 255, 255, 255)
    val danger get() = current.danger
    val modalOutline get() = current.modalLine

    /** 焦点底（供文字/图标取色判断用）。 */
    val accentFill get() = veil(accent, .26f)

    /** 「主题色」设置项：六套发光色照搬 StarScout TV，另加白与无色玻璃。 */
    data class AccentChoice(
        val label: String,
        val color: Int?,
        val color2: Int? = null,
        val glass: Boolean = false,
    )
    val accentChoices = listOf(
        AccentChoice("跟随主题", null),
        AccentChoice("玻璃（无色）", null, glass = true),
        AccentChoice("白", hex("#FFFFFF"), hex("#C9D8F2")),
        AccentChoice("青", hex("#5EEAD4"), hex("#7C8CFF")),
        AccentChoice("蓝", hex("#7C8CFF"), hex("#5EEAD4")),
        AccentChoice("粉", hex("#F472B6"), hex("#A78BFA")),
        AccentChoice("橙", hex("#FB923C"), hex("#F472B6")),
        AccentChoice("绿", hex("#34D399"), hex("#5EEAD4")),
        AccentChoice("紫", hex("#A78BFA"), hex("#7C8CFF")),
    )
    fun accentChoiceIndex(): Int {
        if (accentGlass) return 1
        if (accentOverride == 0) return 0
        return accentChoices.indexOfFirst { !it.glass && it.color == accentOverride }.coerceAtLeast(0)
    }
    fun accentLabel(): String = accentChoices[accentChoiceIndex()].label
    fun accentChoice(): AccentChoice = accentChoices[accentChoiceIndex()]
    fun setAccentChoice(context: Context, choice: AccentChoice) =
        setAccent(context, choice.color, choice.color2, choice.glass)

    fun shape(context: Context, color: Int, border: Int = Color.TRANSPARENT, radius: Int = 10) =
        GradientDrawable().apply {
            setColor(color)
            cornerRadius = dp(context, radius.toFloat())
            setStroke(maxOf(1, dp(context, 1f).roundToInt()), border)
        }

    /** 卡片焦点照搬 StarScout：底色提到 --panel-strong，加一圈主题色发光，不做整块渐变。 */
    fun card(context: Context, focused: Boolean, selected: Boolean = false): Drawable {
        val r = dp(context, 10f)
        return if (focused) {
            val ring = GradientDrawable().apply {
                setColor(Color.TRANSPARENT)
                cornerRadius = r
                setStroke(dp(context, 2.5f).roundToInt(), veil(accent, .80f))
            }
            val glowRing = GradientDrawable().apply {
                setColor(Color.TRANSPARENT)
                cornerRadius = r
                setStroke(dp(context, 6f).roundToInt(), veil(accent, if (isLight) .16f else .22f))
            }
            val body = GradientDrawable().apply {
                setColor(raised)
                cornerRadius = r
            }
            LayerDrawable(arrayOf(glowRing, body, ring))
        } else {
            GradientDrawable().apply {
                setColor(if (selected) raised else veil(Color.WHITE, TvStyle.current.panelWhite))
                cornerRadius = r
                setStroke(maxOf(1, dp(context, 1f).roundToInt()), if (selected) veil(accent, .55f) else TvStyle.current.line)
            }
        }
    }
}
