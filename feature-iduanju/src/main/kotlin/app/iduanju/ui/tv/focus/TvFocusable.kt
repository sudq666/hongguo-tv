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
    val accent = app.iduanju.ui.theme.IdjThemeColors.accent
    val ring = if (showFocusRing && ringAlpha > 0f) Modifier.tvFocusHalo(shape, accent, ringAlpha) else Modifier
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
        .then(ring)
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
 * 对齐宿主焦点环：外层强调色低透明发光环 + 内层强调色高透明细环；不再使用纯白 / 深黑对比圈。
 */
internal fun Modifier.tvFocusHalo(shape: Shape, accent: Color, alpha: Float = 1f): Modifier = drawWithContent {
    drawContent()
    val clamped = alpha.coerceIn(0f, 1f)
    if (clamped <= 0f) return@drawWithContent
    // 外发光：加粗、低透明，向外扩散
    val glowPad = 4.dp.toPx()
    val glowOutline = shape.createOutline(
        Size(size.width + glowPad * 2f, size.height + glowPad * 2f),
        layoutDirection,
        this,
    )
    translate(-glowPad, -glowPad) {
        drawOutline(glowOutline, color = accent.copy(alpha = 0.22f * clamped), style = Stroke(width = 6.dp.toPx()))
    }
    // 内细环：高透明强调色实线
    val mainOutline = shape.createOutline(size, layoutDirection, this)
    drawOutline(mainOutline, color = accent.copy(alpha = 0.80f * clamped), style = Stroke(width = 2.5.dp.toPx()))
}
