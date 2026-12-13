package com.iji.app.ui.components.topbar

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.AnimationSpec
import androidx.compose.animation.core.AnimationState
import androidx.compose.animation.core.DecayAnimationSpec
import androidx.compose.animation.core.animateDecay
import androidx.compose.animation.core.animateTo
import androidx.compose.animation.core.exponentialDecay
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.Saver
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.layout
import androidx.compose.ui.layout.layoutId
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.util.fastFirst
import androidx.compose.ui.util.lerp
import androidx.compose.ui.zIndex
import com.iji.app.ui.util.LocalOverScrollState
import com.iji.app.ui.util.isAppDarkTheme
import kotlinx.coroutines.launch
import com.iji.app.ui.components.topbar.dampedSpring
import top.yukonga.miuix.kmp.theme.MiuixTheme
import kotlin.math.abs
import kotlin.math.roundToInt

// ==================== State ====================

@Stable
class CollapsibleTopBarState(
    initialHeightOffsetLimit: Float = -Float.MAX_VALUE,
    initialHeightOffset: Float = 0f,
    initialContentOffset: Float = 0f,
) {
    private var _heightOffsetLimit = mutableFloatStateOf(initialHeightOffsetLimit)

    var heightOffsetLimit: Float
        get() = _heightOffsetLimit.floatValue
        set(value) {
            _heightOffsetLimit.floatValue = value
        }

    var heightOffset: Float
        get() = _heightOffset.floatValue
        set(newOffset) {
            _heightOffset.floatValue = newOffset.coerceIn(
                minimumValue = heightOffsetLimit,
                maximumValue = 0f
            )
        }

    var contentOffset by mutableFloatStateOf(initialContentOffset)

    var showButtonShadow = false

    val collapsedFraction: Float
        get() = if (heightOffsetLimit != 0f) {
            heightOffset / heightOffsetLimit
        } else {
            0f
        }

    private var _heightOffset = mutableFloatStateOf(initialHeightOffset)

    companion object {
        val Saver: Saver<CollapsibleTopBarState, *> = listSaver(
            save = { listOf(it.heightOffsetLimit, it.heightOffset, it.contentOffset) },
            restore = {
                CollapsibleTopBarState(
                    initialHeightOffsetLimit = it[0],
                    initialHeightOffset = it[1],
                    initialContentOffset = it[2],
                )
            },
        )
    }
}

@Composable
fun rememberCollapsibleTopBarState(
    initialHeightOffsetLimit: Float = -Float.MAX_VALUE,
    initialHeightOffset: Float = 0f,
    initialContentOffset: Float = 0f,
): CollapsibleTopBarState = rememberSaveable(saver = CollapsibleTopBarState.Saver) {
    CollapsibleTopBarState(initialHeightOffsetLimit, initialHeightOffset, initialContentOffset)
}

// ==================== ScrollBehavior ====================

@Stable
class TopBarScrollBehavior(
    val state: CollapsibleTopBarState,
    val snapAnimationSpec: AnimationSpec<Float> = dampedSpring(damping = 1.0f, response = 0.3f),
    val flingAnimationSpec: DecayAnimationSpec<Float> = exponentialDecay(frictionMultiplier = 1f),
) {
    var currentHeightPx by mutableFloatStateOf(0f)

    var postCollapseScrollOffset by mutableFloatStateOf(0f)
        internal set

    private var connection: NestedScrollConnection? = null

    /** 带动画收起标题栏 */
    suspend fun collapse() {
        val target = state.heightOffsetLimit
        if (target == 0f) return
        val animatable = Animatable(state.heightOffset)
        animatable.animateTo(target, snapAnimationSpec) {
            state.heightOffset = value
        }
    }

    /** 立即收起标题栏（无动画）。程序化滚动前调用，避免折叠动画与列表滚动抢帧导致二次位移。 */
    fun collapseImmediately() {
        val target = state.heightOffsetLimit
        // 初值 -MAX（大标题尚未测出）或无大标题时的 -1，都不应写入
        if (target >= -1f || target <= -Float.MAX_VALUE / 2f) return
        state.heightOffset = target
    }

    /** 带动画展开标题栏 */
    suspend fun expand() {
        val animatable = Animatable(state.heightOffset)
        animatable.animateTo(0f, snapAnimationSpec) {
            state.heightOffset = value
        }
    }

    val nestedScrollConnection: NestedScrollConnection
        get() {
            if (connection == null) {
                connection = object : NestedScrollConnection {
                    override fun onPreScroll(
                        available: Offset,
                        source: NestedScrollSource
                    ): Offset {
                        if (available.y > 0) {
                            // 向上滚动时不重置 postCollapseScrollOffset
                            // 只在回弹结束时由 LaunchedEffect 重置
                            return Offset.Zero
                        }

                        val currentHeightOffset = state.heightOffset
                        val heightOffsetLimit = state.heightOffsetLimit

                        // 当没有大标题时（heightOffsetLimit == -1f），或者 bar 已完全折叠时，
                        // 更新 postCollapseScrollOffset 用于按钮材质/阴影动画
                        if (currentHeightOffset <= heightOffsetLimit || heightOffsetLimit == -1f) {
                            postCollapseScrollOffset += -available.y
                            return Offset.Zero
                        }

                        val maxConsumable = currentHeightOffset - heightOffsetLimit
                        val consumed = maxConsumable.coerceAtMost(-available.y)

                        state.heightOffset = currentHeightOffset - consumed

                        return if (consumed > 0f) Offset(0f, -consumed) else Offset.Zero
                    }

                    override fun onPostScroll(
                        consumed: Offset,
                        available: Offset,
                        source: NestedScrollSource,
                    ): Offset {
                        state.contentOffset += consumed.y

                        if (available.y > 0f) {
                            val oldHeightOffset = state.heightOffset
                            state.heightOffset = (oldHeightOffset + available.y).coerceAtMost(0f)
                            val consumedByBar = state.heightOffset - oldHeightOffset
                            return Offset(0f, consumedByBar)
                        }

                        return Offset.Zero
                    }

                    override suspend fun onPostFling(
                        consumed: Velocity,
                        available: Velocity
                    ): Velocity {
                        if (available.y > 0) {
                            state.contentOffset = 0f
                        }
                        return settleAppBar(
                            state,
                            available.y,
                            flingAnimationSpec,
                            snapAnimationSpec
                        )
                    }
                }
            }
            return connection!!
        }
}

/**
 * Settles the app bar to a stable state (fully expanded or collapsed) by animating
 * its height offset after a fling gesture.
 */
private suspend fun settleAppBar(
    state: CollapsibleTopBarState,
    velocity: Float,
    flingAnimationSpec: DecayAnimationSpec<Float>?,
    snapAnimationSpec: AnimationSpec<Float>?,
): Velocity {
    if (state.collapsedFraction < 0.01f || state.collapsedFraction == 1f) {
        return Velocity.Zero
    }
    var remainingVelocity = velocity

    if (flingAnimationSpec != null && abs(velocity) > 1f) {
        var lastValue = 0f
        AnimationState(initialValue = 0f, initialVelocity = velocity).animateDecay(
            flingAnimationSpec,
        ) {
            val delta = value - lastValue
            val initialHeightOffset = state.heightOffset
            state.heightOffset = initialHeightOffset + delta
            val consumed = abs(initialHeightOffset - state.heightOffset)
            lastValue = value
            remainingVelocity = this.velocity
            if (abs(delta - consumed) > 0.5f) this.cancelAnimation()
        }
    }

    if (snapAnimationSpec != null) {
        if (state.heightOffset < 0 && state.heightOffset > state.heightOffsetLimit) {
            AnimationState(initialValue = state.heightOffset).animateTo(
                if (state.collapsedFraction < 0.5f) {
                    0f
                } else {
                    state.heightOffsetLimit
                },
                animationSpec = snapAnimationSpec,
            ) {
                state.heightOffset = value
            }
        }
    }
    return Velocity(0f, velocity - remainingVelocity)
}

@Composable
fun rememberTopBarScrollBehavior(
    state: CollapsibleTopBarState = rememberCollapsibleTopBarState(),
): TopBarScrollBehavior = remember(state) {
    TopBarScrollBehavior(state)
}

/**
 * 让内容顶部让位给折叠顶栏，且**只在布局阶段读取**折叠动画的源头状态
 * （[CollapsibleTopBarState.heightOffset] / [CollapsibleTopBarState.heightOffsetLimit]）。
 *
 * 展开态比折叠态多出的「大标题高度」由 `heightOffsetLimit`（= -大标题高度）与 `heightOffset`
 * （当前折叠偏移，≤ 0）推出：`extra = -heightOffsetLimit + heightOffset`。这与
 * [CollapsibleTopBar] 的 `barHeight = collapsedHeight + expansion - |heightOffset|` 完全同源，
 * 因此**同一帧**内内容让位与顶栏高度严格一致。
 *
 * 为什么不用 [TopBarScrollBehavior.currentHeightPx]：那是顶栏在**测量期**回写的高度。本项目
 * 顶栏与列表同处一个 `Box`，且列表声明在顶栏之前（先测量），因此列表读到的是**上一帧**的
 * `currentHeightPx`。快速滑动 / 折叠动画每帧变化量大时，内容让位滞后顶栏一帧，表现为顶栏
 * 下沿内容抖动、与顶栏错位。改为直接读 `heightOffset` 后，两者同帧同步，滞后消失。
 *
 * 用法：把顶部内边距固定为「状态栏高度 + [CollapsibleTopBarDefaults.CollapsedHeight]」，
 * 展开态多出来的那部分交给本 Modifier 在布局阶段补齐。视觉结果与直接用实测高度做内边距一致
 * —— 内容始终贴着顶栏下沿，顶栏完全折叠后内容仍可滚到顶栏下方 —— 但每帧只触发重新测量/摆放，
 * 不再触发重组。
 */
fun Modifier.topBarContentInset(scrollBehavior: TopBarScrollBehavior?): Modifier =
    layout { measurable, constraints ->
        val state = scrollBehavior?.state
        val limit = state?.heightOffsetLimit ?: 0f
        val offset = state?.heightOffset ?: 0f
        // 展开态额外高度（px）。heightOffsetLimit 语义：
        //   -Float.MAX_VALUE = 大标题尚未测出（按折叠态处理）
        //   负值（< -1）= 大标题高度取反，即展开额外高度
        //   -1 = 无大标题哨兵（不折叠，额外高度 0）
        val expansion = when {
            limit <= -Float.MAX_VALUE / 2f -> 0f
            limit < -1f -> -limit
            else -> 0f
        }
        val extraPx = (expansion + offset).roundToInt().coerceAtLeast(0)
        // 与 Modifier.padding(top = extraPx) 等价：上下界同时收窄，子项被要求填满时仍能正确填充
        // （只收窄 maxHeight 会让 weight(1f) 之类的填充约束失配），自身总高度保持不变。
        val placeable = measurable.measure(
            constraints.copy(
                minHeight = (constraints.minHeight - extraPx).coerceAtLeast(0),
                maxHeight = (constraints.maxHeight - extraPx).coerceAtLeast(0),
            )
        )
        layout(placeable.width, placeable.height + extraPx) {
            placeable.place(0, extraPx)
        }
    }

// ==================== Defaults ====================

object CollapsibleTopBarDefaults {
    val CollapsedHeight = 52.dp
    val TitlePadding = 28.dp
    val TitleWidthFraction = 0.9f
    val MaxLargeTitleBlur = 6.dp
    val MaxSmallTitleBlur = 6.dp
}

// ==================== Component ====================

@Composable
fun CollapsibleTopBar(
    title: String,
    modifier: Modifier = Modifier,
    largeTitle: String = title,
    showLargeTitle: Boolean? = null,
    showSmallTitle: Boolean? = null,
    showShadow: Boolean? = null,
    /**
     * true = 顶栏离开展开静息态（折叠中/已折叠）即点亮按钮玻璃材质。
     *
     * 子页短内容页拖拽折叠时内容没有滚动（contentOffset 不动），玻璃只能由折叠进度驱动；
     * 主 tab 页保持按内容滚动 10dp 点亮，不传即可。
     */
    glassOnCollapse: Boolean = false,
    showGradientOverlay: Boolean = true,
    /** 标题色；默认随主题。WebView 页可按页面顶色传黑白 */
    titleColor: Color = MiuixTheme.colorScheme.onSurface,
    scrollBehavior: TopBarScrollBehavior? = null,
    contentPadding: (Dp) -> Unit = {},
    // 左侧自定义 Composable（接收 backdropAlpha、shadowAlpha 用于液态玻璃按钮动画）
    startAction: @Composable ((backdropAlpha: Float, shadowAlpha: Float) -> Unit)? = null,
    // 右侧自定义 Composable（接收 backdropAlpha、shadowAlpha 用于液态玻璃按钮动画）
    endAction: @Composable ((backdropAlpha: Float, shadowAlpha: Float) -> Unit)? = null,
    gradientMaskHeight: Dp = CollapsibleTopBarDefaults.CollapsedHeight + 60.dp,
    // 暴露当前的 backdropAlpha/shadowAlpha，供外部组件（如搜索框）同步动画
    onAlphaChanged: (backdropAlpha: Float, shadowAlpha: Float) -> Unit = { _, _ -> },
) {
    val state = scrollBehavior?.state

    val isTablet = LocalConfiguration.current.screenWidthDp >= 600
    val effectiveShowLargeTitle = showLargeTitle ?: !isTablet

    val overScrollState = LocalOverScrollState.current


    val scrolledOffset = remember(scrollBehavior) {
        { scrollBehavior?.state?.heightOffset ?: 0f }
    }
    val largeTitleAlpha = remember(scrollBehavior) {
        {
            val frac = scrollBehavior?.state?.collapsedFraction ?: 0f
            1f - (frac * 2.5f).coerceIn(0f, 1f)
        }
    }
    val largeTitleBlur: () -> Dp = remember(scrollBehavior) {
        {
            val frac = scrollBehavior?.state?.collapsedFraction ?: 0f
            Dp((frac * 4f).coerceIn(0f, 1f) * CollapsibleTopBarDefaults.MaxLargeTitleBlur.value)
        }
    }
    val updateHeightOffsetLimit = remember(scrollBehavior) {
        { height: Int ->
            scrollBehavior?.state?.let { s ->
                val limit = -height.toFloat()
                if (s.heightOffsetLimit != limit) s.heightOffsetLimit = limit
            }
            Unit
        }
    }

    // 没有大标题时，设置 heightOffsetLimit = -1 表示 bar 已完全折叠，不消费滚动
    // 设为 -1 而非 0，确保 onPreScroll 中 heightOffset(0) > heightOffsetLimit(-1) 为 true，
    // 这样向上滚动时能正确重置 postCollapseScrollOffset
    LaunchedEffect(effectiveShowLargeTitle, scrollBehavior) {
        if (!effectiveShowLargeTitle) {
            scrollBehavior?.state?.heightOffsetLimit = -1f
        }
    }

    val smallTitleVisible by remember(state, effectiveShowLargeTitle, showSmallTitle) {
        derivedStateOf {
            // 外部显式控制时使用外部值
            showSmallTitle
            // 没有大标题时，小标题始终显示
                ?: if (!effectiveShowLargeTitle) true
                // 默认：折叠到一定程度时显示
                else (state?.collapsedFraction ?: 0f) >= 0.45f
        }
    }
    val density = LocalDensity.current
    // 最近一次上报给 scrollBehavior / contentPadding 的顶栏高度，避免同值重复写状态
    val lastReportedHeight = remember { intArrayOf(-1) }
    val scrollShadowThresholdPx = with(density) { 10.dp.toPx() }
    val showButtonShadow = remember(scrollBehavior, showShadow, glassOnCollapse, effectiveShowLargeTitle, overScrollState.offset) {
        derivedStateOf {
            if (showShadow != null) return@derivedStateOf showShadow
            // 折叠中/已折叠：短内容页拖拽折叠时 contentOffset 不动，材质由折叠进度点亮
            if (glassOnCollapse && (state?.collapsedFraction ?: 0f) > 0.05f) return@derivedStateOf true
            val contentOffset = scrollBehavior?.state?.contentOffset ?: 0f
            val overscrollOffset = overScrollState.offset
            // 正常滚动检测：内容滚动超过 10dp 即触发（阈值调低，更易触发）
            if (contentOffset < -scrollShadowThresholdPx) return@derivedStateOf true
            // 向下回弹检测：内容在顶部且向下回弹（overscrollOffset < 0）
            if (contentOffset >= 0f && overscrollOffset < 0f) return@derivedStateOf true
            false
        }
    }
    val shadowAlpha = remember { Animatable(if (showButtonShadow.value) 1f else 0f) }
    val backdropAlpha = remember { Animatable(if (showButtonShadow.value) 1f else 0f) }
    LaunchedEffect(showButtonShadow.value) {
        val target = if (showButtonShadow.value) 1f else 0f
        val spec = if (showButtonShadow.value) {
            dampedSpring(damping = 1.0f, response = 0.6f)
        } else {
            dampedSpring<Float>(damping = 1.0f, response = 0.4f)
        }
        launch { shadowAlpha.animateTo(target, spec) }
        launch { backdropAlpha.animateTo(target, spec) }
    }
    LaunchedEffect(showButtonShadow.value) {
        state?.showButtonShadow = showButtonShadow.value
    }
    val smallTitleAlpha = remember { Animatable(if (smallTitleVisible) 1f else 0f) }
    val smallTitleTranslationY = remember { Animatable(if (smallTitleVisible) 0f else 20f) }
    val smallTitleBlur =
        remember { Animatable(if (smallTitleVisible) 0f else CollapsibleTopBarDefaults.MaxSmallTitleBlur.value) }

    LaunchedEffect(smallTitleVisible) {
        if (smallTitleVisible) {
            val showSpec = dampedSpring<Float>(damping = 1.0f, response = 0.3f)
            launch { smallTitleAlpha.animateTo(1f, showSpec) }
            launch { smallTitleTranslationY.animateTo(0f, showSpec) }
            launch { smallTitleBlur.animateTo(0f, showSpec) }
        } else {
            val hideSpec = dampedSpring<Float>(damping = 1.0f, response = 0.15f)
            launch { smallTitleAlpha.animateTo(0f, hideSpec) }
            launch { smallTitleTranslationY.animateTo(20f, hideSpec) }
            launch {
                smallTitleBlur.animateTo(
                    CollapsibleTopBarDefaults.MaxSmallTitleBlur.value,
                    hideSpec
                )
            }
        }
    }

    // 渐变遮罩动画
    val gradientAlpha = remember { Animatable(0f) }
    LaunchedEffect(showButtonShadow.value) {
        val target = if (showButtonShadow.value) 1f else 0f
        val spec = if (showButtonShadow.value) {
            dampedSpring(damping = 1.0f, response = 0.6f)
        } else {
            dampedSpring<Float>(damping = 1.0f, response = 0.4f)
        }
        gradientAlpha.animateTo(target, spec)
    }
    val gradientColor = if (isAppDarkTheme()) Color.Black else Color.White

    LaunchedEffect(backdropAlpha.value, shadowAlpha.value) {
        onAlphaChanged(backdropAlpha.value, shadowAlpha.value)
    }

    Box {
        // 渐变遮罩（超出顶栏范围）
        if (showGradientOverlay) {
            Box(
                Modifier
                    .fillMaxWidth()
                    .height(gradientMaskHeight)
                    .graphicsLayer { alpha = gradientAlpha.value }
                    .drawBehind {
                        drawRect(
                            brush = Brush.verticalGradient(
                                // 末端多档缓收：原先 0.9→0.15、1.0→0 最后一截太陡，会像一条硬边
                                0f to gradientColor.copy(alpha = 0.85f),
                                0.45f to gradientColor.copy(alpha = 0.55f),
                                0.7f to gradientColor.copy(alpha = 0.32f),
                                0.85f to gradientColor.copy(alpha = 0.14f),
                                0.93f to gradientColor.copy(alpha = 0.05f),
                                1f to Color.Transparent
                            )
                        )
                    }
            )
        }

        Layout(
            {
                // 左侧自定义 Composable
                if (startAction != null) {
                    Box(
                        Modifier
                            .layoutId("startAction")
                            .zIndex(2f),
                    ) {
                        startAction(backdropAlpha.value, shadowAlpha.value)
                    }
                }
                Box(
                    Modifier
                        .layoutId("title")
                        .padding(horizontal = CollapsibleTopBarDefaults.TitlePadding)
                        // 模糊半径在**绘制期**读取（graphicsLayer 块内读 state = 订阅 draw）。
                        // 此前 `.blur(Animatable.value)` 在组合期读，小标题弹簧动画每帧写值
                        // 会把整条顶栏内容逐帧重组——滚动折叠期的隐性 CPU 大头。
                        .graphicsLayer {
                            alpha = smallTitleAlpha.value
                            translationY = smallTitleTranslationY.value
                            val r = smallTitleBlur.value.dp.toPx()
                            renderEffect = if (r > 0.5f) BlurEffect(r, r) else null
                        },
                ) {
                    Text(
                        text = title,
                        color = titleColor,
                        fontSize = 19.sp,
                        fontWeight = FontWeight.Medium,
                        overflow = TextOverflow.Ellipsis,
                        softWrap = false,
                    )
                }
                // 右侧自定义 Composable
                if (endAction != null) {
                    Box(
                        Modifier
                            .layoutId("endAction")
                            .zIndex(2f),
                    ) {
                        endAction(backdropAlpha.value, shadowAlpha.value)
                    }
                }
                if (effectiveShowLargeTitle) {
                    Box(
                        Modifier
                            .layoutId("largeTitle")
                            .padding(top = CollapsibleTopBarDefaults.CollapsedHeight)
                            .padding(horizontal = CollapsibleTopBarDefaults.TitlePadding)
                            // alpha 与模糊半径都在**绘制期**读取：折叠动画每帧写 heightOffset，
                            // 此前 `.blur(largeTitleBlur())` 在组合期读 collapsedFraction，
                            // 折叠期间整条顶栏内容逐帧重组 + 重新测量（startAction/endAction
                            // 玻璃按钮全部跟着重建）。搬进 graphicsLayer 后只重放 draw。
                            .graphicsLayer {
                                alpha = largeTitleAlpha()
                                val r = largeTitleBlur()
                                renderEffect = if (r > 0.5.dp) BlurEffect(r.toPx(), r.toPx()) else null
                            },
                    ) {
                        Column(
                            modifier = Modifier.onSizeChanged { updateHeightOffsetLimit(it.height) },
                        ) {
                            Text(
                                text = largeTitle,
                                color = MiuixTheme.colorScheme.onSurface,
                                fontSize = 32.sp,
                                fontWeight = FontWeight.Normal,
                            )
                        }
                    }
                }
            },
            modifier = modifier
                // 本项目外层 Miuix Scaffold 的 innerPadding（AppRoot 里 `.padding(innerPadding)`）
                // 已经包含状态栏高度，这里若再 windowInsetsPadding 会重复垫一层，
                // 顶栏整体下移一个状态栏高度。状态栏让位统一交给外层的 innerPadding 负责。
                // 顶栏高度必须在「测量期」写入，不能用 onSizeChanged：
                // onSizeChanged 是在摆放（place）阶段才回调的，那时当帧布局已结束，
                // 依赖它的内容（课程表网格顶部间距、星期行位置）只能等下一帧才更新，
                // 表现为切换 tab 时课程表页顶部距离慢一帧才就位。
                // 这里改在测量期写入：Scaffold 先测 TopBar 再测 MainContent，同帧即可生效。
                .layout { measurable, constraints ->
                    val placeable = measurable.measure(constraints)
                    // 测得的尺寸**不含**状态栏高度：状态栏内边距由外层（Scaffold innerPadding）
                    // 提供，这里测的是折叠态标题栏本身（恒为 CollapsedHeight）。
                    val height = placeable.height
                    if (height != lastReportedHeight[0]) {
                        lastReportedHeight[0] = height
                        scrollBehavior?.currentHeightPx = height.toFloat()
                        contentPadding(with(density) { height.toDp() })
                    }
                    layout(placeable.width, placeable.height) {
                        placeable.place(0, 0)
                    }
                },
        ) { measurables, constraints ->
            val backButtonPlaceable = measurables
                .firstOrNull { it.layoutId == "backButton" }
                ?.measure(constraints.copy(minWidth = 0, minHeight = 0))

            val startActionPlaceable = measurables
                .firstOrNull { it.layoutId == "startAction" }
                ?.measure(constraints.copy(minWidth = 0, minHeight = 0))

            val endActionPlaceable = measurables
                .firstOrNull { it.layoutId == "endAction" }
                ?.measure(constraints.copy(minWidth = 0, minHeight = 0))

            val maxTitleWidth = constraints.maxWidth
            // 标题在整条栏上**水平居中**，两侧各留出「操作区宽度 + 间隙」：
            // 只按 0.9 倍栏宽限制时，长标题（账本名 / 分类名）会伸到返回键或右侧按钮底下，
            // 视觉上就是「标题与按钮错位、叠字」。这里按实际测得的操作区宽度收紧上限，
            // 放不下时由 Text 的 Ellipsis 截断（softWrap = false，不换行，栏高恒定）。
            val actionInsetPx = maxOf(
                backButtonPlaceable?.width ?: 0,
                startActionPlaceable?.width ?: 0,
                endActionPlaceable?.width ?: 0,
            )
            val titleSideGapPx = with(density) { 8.dp.roundToPx() }
            val titleMaxWidth = if (maxTitleWidth == Constraints.Infinity) {
                maxTitleWidth
            } else {
                val fractionMax = (maxTitleWidth * CollapsibleTopBarDefaults.TitleWidthFraction).roundToInt()
                minOf(fractionMax, maxTitleWidth - 2 * (actionInsetPx + titleSideGapPx))
                    .coerceAtLeast(1)
            }

            val titlePlaceable = measurables
                .fastFirst { it.layoutId == "title" }
                .measure(constraints.copy(minWidth = 0, maxWidth = titleMaxWidth, minHeight = 0))

            val largeTitlePlaceable = if (effectiveShowLargeTitle) {
                measurables
                    .firstOrNull { it.layoutId == "largeTitle" }
                    ?.measure(
                        constraints.copy(
                            minWidth = 0,
                            minHeight = 0,
                            maxHeight = Constraints.Infinity,
                        ),
                    )
            } else null

            val collapsedHeightPx = CollapsibleTopBarDefaults.CollapsedHeight.roundToPx()
            val expansion =
                ((largeTitlePlaceable?.height ?: 0) - collapsedHeightPx).coerceAtLeast(0)

            val offset = scrolledOffset()
            val collapseFraction = if (expansion > 0 && !offset.isNaN()) {
                (abs(offset) / expansion.toFloat()).coerceIn(0f, 1f)
            } else {
                0f
            }
            val barHeight = lerp(
                start = collapsedHeightPx.toFloat(),
                stop = (collapsedHeightPx + expansion).toFloat(),
                fraction = 1f - collapseFraction,
            ).roundToInt()

            val verticalCenter = collapsedHeightPx / 2

            layout(constraints.maxWidth, barHeight) {
                backButtonPlaceable?.placeRelative(
                    x = with(density) { 16.dp.roundToPx() },
                    y = verticalCenter - backButtonPlaceable.height / 2,
                )

                startActionPlaceable?.placeRelative(
                    x = with(density) { 16.dp.roundToPx() },
                    y = verticalCenter - startActionPlaceable.height / 2,
                )

                titlePlaceable.placeRelative(
                    x = (constraints.maxWidth - titlePlaceable.width) / 2,
                    y = verticalCenter - titlePlaceable.height / 2,
                )

                endActionPlaceable?.placeRelative(
                    x = constraints.maxWidth - with(density) { 16.dp.roundToPx() } - endActionPlaceable.width,
                    y = verticalCenter - endActionPlaceable.height / 2,
                )

                val largeTitleY = if (offset.isNaN()) 0 else offset.roundToInt()
                largeTitlePlaceable?.placeRelative(x = 0, y = largeTitleY)
            }
        }
    }
}
