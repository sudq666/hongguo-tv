package app.iduanju.ui.tv.components

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.iduanju.ui.theme.IdjColors
import app.iduanju.ui.theme.IdjThemeColors
import app.iduanju.ui.tv.TvKey
import app.iduanju.ui.tv.focus.tvFocus
import app.iduanju.ui.tv.theme.TvDimens

/** 按钮色调（原型 .btn.is-primary / is-glass / is-light / is-danger）。 */
enum class TvButtonTone { Primary, Glass, Light, Danger }

private val PillShape = RoundedCornerShape(50)

private class TvButtonColors(val background: Brush, val content: Color)

/**
 * 胶囊按钮：高 32dp；未聚焦为薄膜/淡底，聚焦整块点亮成主题色渐变 + 深墨字并带同色柔光（对齐宿主）。
 * @param key 焦点 key（testTag）
 */
@Composable
fun TvButton(
    key: String,
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    tone: TvButtonTone = TvButtonTone.Glass,
    enabled: Boolean = true,
    zone: String? = null,
    nav: Map<TvKey.Direction, String> = emptyMap(),
    icon: (@Composable () -> Unit)? = null,
    retainFocusWhenDisabled: Boolean = false,
    horizontalPadding: Dp = TvDimens.spaceXl,
) {
    val focus = tvFocus(key = key, onClick = onClick, shape = PillShape, zone = zone, nav = nav, enabled = enabled, retainFocusWhenDisabled = retainFocusWhenDisabled)
    val colors = buttonColors(tone, focus.focused, IdjThemeColors)
    val stroke = if (tone == TvButtonTone.Glass && !focus.focused) Modifier.border(1.dp, IdjThemeColors.glassBorder, PillShape) else Modifier
    Row(
        modifier.then(focus.modifier).height(TvDimens.controlHeight)
            .background(colors.background, PillShape).then(stroke)
            .padding(horizontal = horizontalPadding),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.Center,
    ) {
        icon?.invoke()
        Text(text, color = colors.content, fontSize = TvDimens.textBody, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
    }
}

private fun buttonColors(tone: TvButtonTone, isFocused: Boolean, c: IdjColors): TvButtonColors = when (tone) {
        // 主按钮：未聚焦淡底 + 主题色字，聚焦整块点亮成主题色渐变 + 深墨字（对齐宿主焦点态）。
        TvButtonTone.Primary -> if (isFocused) TvButtonColors(accentFill(c), c.onAccent)
        else TvButtonColors(SolidColor(c.accentSoft), c.accent)
        TvButtonTone.Light -> TvButtonColors(SolidColor(c.text), c.bg)
        TvButtonTone.Danger -> if (isFocused) TvButtonColors(SolidColor(Color.White), c.danger)
        else TvButtonColors(SolidColor(c.danger), c.onAccent)
        // 玻璃按钮：未聚焦薄膜，聚焦整块点亮成主题色渐变 + 深墨字。
        TvButtonTone.Glass -> if (isFocused) TvButtonColors(accentFill(c), c.onAccent)
        else TvButtonColors(SolidColor(Color.White.copy(alpha = 0.07f)), c.text)
    }

/** 焦点实心底：主题色 → 副色横向渐变，全站同一套。 */
internal fun accentFill(c: IdjColors): Brush = Brush.horizontalGradient(listOf(c.accent, c.accentWarm))
