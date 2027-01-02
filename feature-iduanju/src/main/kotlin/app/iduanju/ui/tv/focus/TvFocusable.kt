package app.iduanju.ui.tv.focus

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.focusable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.unit.dp
import app.iduanju.ui.tv.TvKey
import app.iduanju.ui.tv.theme.TvDimens

/**
 * 焦点环档位，对齐宿主 TvStyle：
 * - [Fill]：文字型控件（按钮/tab/chip/图标按钮）只贴边发一圈主题色柔光，不再叠第二道实线内环。
 * - [Card]：图片型卡片（海报/续播）柔光 + 一道 2.5dp 高亮内环。
 */
enum class TvFocusRing { Fill, Card }

/** tvFocus 的结果：要挂到节点上的 Modifier 与焦点状态（组件据此切换配色）。 */
@Stable
class TvFocusState internal constructor(
    val modifier: Modifier,
    val isFocused: State<Boolean>,
    internal val requester: FocusRequester,
) {
    val focused: Boolean get() = isFocused.value
}

/**
 * 可聚焦元素的统一入口：testTag 即焦点 key（与原型 data-focus 一致），
 * 聚焦时放大 1.08 倍并加 accent 焦点环；OK 键由根节点分派到 [onClick]。
 * @param nav 显式方向目标（原型 data-nav-*），值为目标 key 或 [TvFocusEngine.NONE]
 */
@Composable
fun tvFocus(
    key: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    shape: Shape = RoundedCornerShape(50),
    zone: String? = null,
    nav: Map<TvKey.Direction, String> = emptyMap(),
    enabled: Boolean = true,
    onFocused: (() -> Unit)? = null,
    retainFocusWhenDisabled: Boolean = false,
    showFocusRing: Boolean = true,
    scaleOnFocus: Boolean = true,
    focusScale: Float = TvDimens.FOCUS_SCALE,
    ring: TvFocusRing = TvFocusRing.Fill,
): TvFocusState {
    val registry = LocalTvRegistry.current
    val scope = LocalTvFocusScope.current
    val catchAll = LocalTvCatchAll.current
    val clipId = LocalTvClipId.current
    val requester = remember(key) { FocusRequester() }
    val node = remember(key) { TvFocusNode(key, zone, nav, requester, scope, catchAll) }
    val latestOnClick by rememberUpdatedState(onClick)
    val latestEnabled by rememberUpdatedState(enabled)
    val latestOnFocused by rememberUpdatedState(onFocused)
    val focusState = remember(key) { mutableStateOf(false) }
    val focusObserver = remember(registry, node) {
        Modifier.onFocusChanged { state ->
            val focused = state.isFocused
            if (focusState.value != focused) {
                focusState.value = focused
                if (focused) {
                    registry.noteFocused(key)
                    latestOnFocused?.invoke()
                } else {
                    registry.noteFocusLost(key, node)
                }
            }
        }
    }
    DisposableEffect(key, scope, catchAll, nav) {
        node.scope = scope
        node.catchAll = catchAll
        node.nav = nav
        node.onClick = { if (latestEnabled) latestOnClick() }
        registry.register(node)
        onDispose { registry.unregister(key, node) }
    }
    val isFocused by focusState
    val legacy = android.os.Build.VERSION.SDK_INT <= android.os.Build.VERSION_CODES.M
    val scale = if (legacy || !scaleOnFocus) 1f else animateFloatAsState(if (isFocused) focusScale else 1f, tween(105), label = "tvFocusScale").value
    val ringAlpha = if (!showFocusRing) 0f else if (legacy) {
        if (isFocused) 1f else 0f
    } else animateFloatAsState(if (isFocused) 1f else 0f, tween(105), label = "tvFocusRing").value
    val colors = app.iduanju.ui.theme.IdjThemeColors
    val accent = colors.accent
    val ringModifier = if (showFocusRing && ringAlpha > 0f) Modifier.tvFocusHalo(shape, accent, ringAlpha, ring, !colors.dark) else Modifier
    val tapModifier = if (enabled) {
        Modifier.pointerInput(key, registry) {
            detectTapGestures { registry.activateByTap(key, latestEnabled, latestOnClick) }
        }
    } else {
        Modifier
    }
    val focusModifier = modifier
        .testTag(key)
        .onGloballyPositioned { coords ->
            node.bounds = coords.boundsInRoot()
            node.clipId = clipId
        }
        .focusRequester(requester)
        .then(focusObserver)
        .focusable(enabled = enabled || retainFocusWhenDisabled)
        .then(tapModifier)
        .graphicsLayer { scaleX = scale; scaleY = scale }
        .then(ringModifier)
        .semantics(mergeDescendants = true) {
            if (!enabled) disabled()
            onClick { if (latestEnabled) { latestOnClick(); true } else false }
        }
    return TvFocusState(focusModifier, focusState, requester)
}

/** 触摸点击时同步请求焦点并触发操作，保证手机误切电视模式后仍可正常点击与切回。 */
internal fun TvFocusRegistry.activateByTap(key: String, enabled: Boolean, onClick: () -> Unit): Boolean {
    if (!enabled) return false
    requestFocus(key)
    onClick()
    return true
}

/**
 * 对齐宿主焦点环：外层强调色低透明发光 + 卡片才有的内层细环；不再使用纯白 / 深黑对比圈。
 * 发光环居中压在元素边界上（向外、向内各一半），而不是整体外扩成一圈独立外框。
 */
internal fun Modifier.tvFocusHalo(
    shape: Shape,
    accent: Color,
    alpha: Float = 1f,
    ring: TvFocusRing = TvFocusRing.Fill,
    light: Boolean = false,
): Modifier = drawWithContent {
    drawContent()
    val clamped = alpha.coerceIn(0f, 1f)
    if (clamped <= 0f) return@drawWithContent
    // 光晕全部画在元素边界之内：外轮廓一点都不外凸，避免玻璃/白主题下变成一圈跳色外框。
    // 6dp 描边居中压在「内缩 3dp 的形状」上，落点正好是 0~6dp 的内侧环，视觉效果等于边缘加厚同色光。
    val inset = 3.dp.toPx()
    val glowOutline = shape.createOutline(
        Size((size.width - inset * 2f).coerceAtLeast(0f), (size.height - inset * 2f).coerceAtLeast(0f)),
        layoutDirection,
        this,
    )
    val glowAlpha = if (ring == TvFocusRing.Card) {
        if (light) 0.16f else 0.22f
    } else {
        if (light) 0.22f else 0.30f
    }
    translate(inset, inset) {
        drawOutline(glowOutline, color = accent.copy(alpha = glowAlpha * clamped), style = Stroke(width = 6.dp.toPx()))
    }
    // 内细环只给图片卡：文字型控件已经整块填了主题色，再叠一道实线就会变成"双层框"。
    if (ring == TvFocusRing.Card) {
        val mainOutline = shape.createOutline(size, layoutDirection, this)
        drawOutline(mainOutline, color = accent.copy(alpha = 0.80f * clamped), style = Stroke(width = 2.5.dp.toPx()))
    }
}
