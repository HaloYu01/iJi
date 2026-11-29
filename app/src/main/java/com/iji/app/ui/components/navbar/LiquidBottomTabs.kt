package com.iji.app.ui.components.navbar

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.platform.LocalViewConfiguration
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastCoerceIn
import androidx.compose.ui.util.fastRoundToInt
import com.iji.app.ui.components.menu.computeDragTransform
import com.iji.app.ui.effects.glass.DampedDragAnimation
import com.iji.app.ui.effects.glass.InteractiveHighlight
import com.iji.app.ui.util.AppMaterialSettings
import com.iji.app.ui.util.isAppDarkTheme
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.vibrancy
import com.kyant.capsule.ContinuousCapsule
import kotlin.math.abs
import kotlin.math.floor
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.drop
import top.yukonga.miuix.kmp.theme.MiuixTheme

/** 底栏玻璃底色：胶囊与圆钮共用同一档 */
@Composable
private fun bottomBarSurfaceColor(): Color = when {
    MiuixTheme.isDynamicColor ->
        MiuixTheme.colorScheme.surfaceContainer
            .copy(alpha = AppMaterialSettings.solidSurfaceAlpha(0.5f))

    !isAppDarkTheme() ->
        AppMaterialSettings.GlassSurfaceLight.copy(alpha = AppMaterialSettings.solidSurfaceAlpha(0.5f))

    else ->
        AppMaterialSettings.GlassSurfaceDark.copy(alpha = AppMaterialSettings.solidSurfaceAlpha(0.6f))
}

/** 右端圆形按钮：一块独立玻璃，与胶囊只有间距、不融合 */
internal data class LiquidBottomTrailing(
    val icon: ImageVector,
    val contentDescription: String,
    val onClick: () -> Unit,
    val gap: Dp = 10.dp,
)

/** 单个 tab：纯视觉，手势由 [LiquidBottomTabs] 统一处理 */
@Composable
internal fun RowScope.LiquidBottomTab(
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        Modifier
            .clip(ContinuousCapsule())
            .semantics { role = Role.Tab }
            .fillMaxHeight()
            .weight(1f),
        verticalArrangement = Arrangement.spacedBy(2.dp, Alignment.CenterVertically),
        horizontalAlignment = Alignment.CenterHorizontally,
        content = content,
    )
}

/**
 * 液态玻璃底部导航：tab 胶囊 + 独立圆钮两块玻璃。
 *
 * 手势统一由最上层节点处理：按下 tab 选中、拖胶囊跟手、松手吸附最近 tab 并提交；
 * 选中滑块用两条边界弹簧做橡皮筋拖尾。
 */
@Composable
internal fun LiquidBottomTabs(
    selectedTabIndex: () -> Int,
    onTabSelected: (Int) -> Unit,
    backdrop: Backdrop,
    tabsCount: Int,
    modifier: Modifier = Modifier,
    containerHeight: Dp = 56.dp,
    trailing: LiquidBottomTrailing? = null,
    content: @Composable RowScope.() -> Unit,
) {
    val isLightTheme = !isAppDarkTheme()
    val containerColor = bottomBarSurfaceColor()
    val glassBlur = AppMaterialSettings.glassBlurDp()
    val glassEffectsOn = AppMaterialSettings.glassEffectsEnabled()
    val capsuleShape: () -> Shape = remember { { ContinuousCapsule() } }
    val glassEffects: BackdropEffectScope.() -> Unit = remember(glassBlur, glassEffectsOn) {
        {
            if (glassEffectsOn) {
                vibrancy()
                // Mirror：默认 Clamp 会把边缘采样钳到最外一行，边缘一圈模糊退化
                blur(glassBlur.dp.toPx(), TileMode.Mirror)
                padding = 0f
            }
        }
    }
    val surface: DrawScope.() -> Unit = remember(containerColor) { { drawRect(containerColor) } }

    val density = LocalDensity.current
    val animationScope = rememberCoroutineScope()
    val maxIndex = (tabsCount - 1).toFloat()
    val dragAnimation = remember(animationScope, tabsCount) {
        DampedDragAnimation(
            animationScope = animationScope,
            initialValue = selectedTabIndex().toFloat(),
            valueRange = 0f..maxIndex,
            visibilityThreshold = CapsuleSlider.DampedVisibilityThreshold,
            initialScale = 1f,
            pressedScale = 1f,
            onDragStarted = {},
            onDragStopped = {},
            onDrag = { _, _ -> },
        )
    }
    // 胶囊与圆钮各一份按压状态：按哪一块亮哪一块
    val pillHighlight = remember(animationScope) {
        InteractiveHighlight(animationScope = animationScope, lightPeakAlpha = 0.1f)
    }
    val trailingHighlight = trailing?.let {
        remember(animationScope, containerHeight) {
            InteractiveHighlight(
                animationScope = animationScope,
                radiusBaseDp = containerHeight,
                fixedRadius = true,
                drawFlatOverlay = false,
            )
        }
    }

    BoxWithConstraints(modifier, contentAlignment = Alignment.CenterStart) {
        val viewConfiguration = LocalViewConfiguration.current
        val hapticFeedback = LocalHapticFeedback.current
        val gapDp = trailing?.gap ?: 0.dp
        val trailingSize = if (trailing != null) containerHeight else 0.dp
        val pillPx = constraints.maxWidth.toFloat() - with(density) { (gapDp + trailingSize).toPx() }
        val pillWidthDp = with(density) { pillPx.toDp() }
        val padPx = with(density) { 4.dp.toPx() }
        val tabWidthPx = (pillPx - padPx * 2f) / tabsCount
        val selectorInsetPx = with(density) { CapsuleSlider.Inset.toPx() }
        val selectorWidthPx = tabWidthPx - selectorInsetPx * 2f

        val isLtr = LocalLayoutDirection.current == LayoutDirection.Ltr
        val ltrSign = if (isLtr) 1f else -1f
        // 不能拿 selectedTabIndex 当 remember key：每次重组都是新实例
        var currentIndex by remember { mutableIntStateOf(selectedTabIndex()) }
        val latestSelectedTabIndex by rememberUpdatedState(selectedTabIndex)

        val slotLeft: (Float) -> Float = { index ->
            if (isLtr) {
                padPx + index * tabWidthPx + selectorInsetPx
            } else {
                pillPx - padPx - (index + 1f) * tabWidthPx + selectorInsetPx
            }
        }
        val capsule = remember(
            animationScope, tabsCount, tabWidthPx, pillPx, padPx, selectorInsetPx, isLtr,
        ) {
            CapsuleSelector(
                scope = animationScope,
                widthPx = selectorWidthPx,
                startLeftPx = slotLeft(currentIndex.toFloat()),
                leftLimit = { padPx..(pillPx - padPx - selectorWidthPx) },
            )
        }
        // 滑块上下各内缩 4dp
        val selectorHeightPx = with(density) { (containerHeight - 8.dp).roundToPx() }
        val trailMaxPx = with(density) { CapsuleSlider.TrailMax.toPx() }
        val flingThresholdPx = with(density) { CapsuleSlider.FlingVelocityDpPerSecond.toPx() }

        val settleToSlot: (Int) -> Unit = { index ->
            val target = slotLeft(index.toFloat())
            capsule.settleTo(target, forward = target > capsule.leftPx)
        }
        val indexAtCapsule: () -> Int = {
            val raw = if (isLtr) {
                (capsule.centerPx - padPx) / tabWidthPx - 0.5f
            } else {
                (pillPx - padPx - capsule.centerPx) / tabWidthPx - 0.5f
            }
            raw.fastRoundToInt().fastCoerceIn(0, tabsCount - 1)
        }

        LaunchedEffect(dragAnimation) {
            snapshotFlow { latestSelectedTabIndex() }
                .collectLatest { index -> if (index != currentIndex) currentIndex = index }
        }
        LaunchedEffect(dragAnimation, capsule) {
            snapshotFlow { currentIndex }
                .drop(1)
                .collectLatest { index ->
                    dragAnimation.animateToValue(index.toFloat())
                    settleToSlot(index)
                    onTabSelected(index)
                }
        }

        // ── tab 胶囊 ──
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .width(pillWidthDp)
                .height(containerHeight)
                .graphicsLayer {
                    applyBarDragTransform(pillHighlight, fraction = 1f, shapeAspectRatio = 1f)
                }
                .drawBackdrop(
                    backdrop = backdrop,
                    shape = capsuleShape,
                    effects = glassEffects,
                    onDrawSurface = surface,
                ),
        ) {
            // 高光单独一层并裁成胶囊：光晕半径大于节点，不裁会画成亮方块
            Box(
                Modifier
                    .fillMaxSize()
                    .then(pillHighlight.modifier)
                    .clip(ContinuousCapsule()),
            )
            Box(
                Modifier.capsuleSliderPill(
                    selector = capsule,
                    heightPx = selectorHeightPx,
                    pressProgress = { pillHighlight.pressProgress },
                ),
            )
            Row(
                Modifier.fillMaxSize().padding(horizontal = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
                content = content,
            )
        }

        // ── 右侧圆钮 ──
        if (trailing != null && trailingHighlight != null) {
            val interactionSource = remember { MutableInteractionSource() }
            Box(
                Modifier
                    .align(Alignment.CenterStart)
                    .offset(x = pillWidthDp + gapDp)
                    .size(containerHeight)
                    .graphicsLayer { applyBarDragTransform(trailingHighlight, fraction = 0f) }
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = capsuleShape,
                        effects = glassEffects,
                        onDrawSurface = surface,
                    )
                    .then(trailingHighlight.gestureModifier)
                    .clickable(
                        interactionSource = interactionSource,
                        indication = null,
                        role = Role.Button,
                        onClick = {
                            hapticFeedback.performHapticFeedback(HapticFeedbackType.Confirm)
                            trailing.onClick()
                        },
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    Modifier
                        .fillMaxSize()
                        .then(trailingHighlight.modifier)
                        .clip(ContinuousCapsule()),
                )
                Icon(
                    imageVector = trailing.icon,
                    contentDescription = trailing.contentDescription,
                    tint = if (isLightTheme) Color.Black.copy(alpha = 0.85f)
                    else Color.White.copy(alpha = 0.85f),
                    modifier = Modifier.size(28.dp),
                )
            }
        }

        // ── 手势层：只覆盖胶囊宽度，盖到圆钮会抢走命中测试 ──
        Box(
            Modifier
                .align(Alignment.CenterStart)
                .width(pillWidthDp)
                .fillMaxHeight()
                .then(pillHighlight.gestureModifier)
                .pointerInput(
                    capsule, tabsCount, tabWidthPx, isLtr, padPx, pillPx,
                    trailMaxPx, flingThresholdPx,
                ) {
                    val touchSlop = viewConfiguration.touchSlop
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val downX = down.position.x
                        val startIndex = currentIndex.coerceIn(0, tabsCount - 1)
                        val fling = CapsuleFlingTracker(down.uptimeMillis, downX)

                        // 按在滑块上才是拖；按在别的 tab 上直接选中
                        val capsuleHalf = tabWidthPx * CapsuleSlider.GrabHalfWidthRatio
                        var dragging = abs(downX - capsule.centerPx) <= capsuleHalf
                        var pressedTab = -1
                        var dragAnchorLeft = capsule.leftPx
                        var dragAnchorX = downX
                        var trailVelocity = 0f

                        if (dragging) {
                            dragAnimation.press()
                        } else {
                            pressedTab = if (isLtr) {
                                floor((downX - padPx) / tabWidthPx).toInt()
                            } else {
                                floor((size.width - padPx - downX) / tabWidthPx).toInt()
                            }.fastCoerceIn(0, tabsCount - 1)
                            dragAnimation.animateToValueKeepingPress(pressedTab.toFloat())
                            settleToSlot(pressedTab)
                        }

                        var lastX = downX
                        while (true) {
                            val event = awaitPointerEvent(PointerEventPass.Main)
                            val change = event.changes.firstOrNull { it.id == down.id }
                            if (change == null || !change.pressed) {
                                val positionalTarget = if (dragging) {
                                    indexAtCapsule()
                                } else {
                                    pressedTab.fastCoerceIn(0, tabsCount - 1)
                                }
                                // RTL 下把屏幕方向换成逻辑 index 方向
                                val flingDir = if (dragging) {
                                    fling.flingDirection(flingThresholdPx, touchSlop) * ltrSign.toInt()
                                } else {
                                    0
                                }
                                val target = CapsuleSlider.flingTarget(
                                    startIndex = startIndex,
                                    positionalTarget = positionalTarget,
                                    indexDirection = flingDir,
                                    lastIndex = tabsCount - 1,
                                )
                                currentIndex = target
                                dragAnimation.animateToValue(target.toFloat())
                                settleToSlot(target)
                                dragAnimation.release()
                                onTabSelected(target)
                                break
                            }

                            val dx = change.position.x - lastX
                            val totalDx = change.position.x - downX
                            fling.onMove(change.uptimeMillis, change.position, downX)

                            // 点 tab 后继续滑，接管为拖动；锚点取当前手指位置，吃掉滑出 slop 的一段
                            if (!dragging && abs(totalDx) > touchSlop) {
                                dragging = true
                                dragAnimation.press()
                                dragAnchorLeft = capsule.leftPx
                                dragAnchorX = change.position.x
                                trailVelocity = 0f
                                lastX = change.position.x
                            }

                            if (dragging) {
                                trailVelocity = trailVelocity * CapsuleSlider.TrailSmoothing +
                                    dx * (1f - CapsuleSlider.TrailSmoothing)
                                val trail = (abs(trailVelocity) * CapsuleSlider.TrailGain)
                                    .coerceAtMost(trailMaxPx)
                                val dir = when {
                                    trailVelocity > 0.5f -> 1
                                    trailVelocity < -0.5f -> -1
                                    else -> 0
                                }
                                capsule.onDrag(
                                    leftPx = dragAnchorLeft + (change.position.x - dragAnchorX),
                                    trailPx = trail,
                                    dir = dir,
                                )
                                if (abs(dx) > 0.01f) {
                                    dragAnimation.updateValue(
                                        (dragAnimation.targetValue + dx / tabWidthPx * ltrSign)
                                            .fastCoerceIn(0f, maxIndex),
                                    )
                                }
                            }

                            lastX = change.position.x
                            change.consume()
                        }
                    }
                },
        )
    }
}

/** 玻璃档位形变参数（对齐 Miuix `GlassDragStretchRatio` / `GlassDragTranslationDamping`） */
private const val BarDragStretchRatio = 0.012f
private const val BarDragTranslationDamping = 0.032f

/** 胶囊 / 圆钮共用的按压形变：2dp 缩放 + 拉伸 + tanh 跟手 */
private fun androidx.compose.ui.graphics.GraphicsLayerScope.applyBarDragTransform(
    highlight: InteractiveHighlight,
    fraction: Float,
    shapeAspectRatio: Float? = null,
) {
    clip = false
    val transform = computeDragTransform(
        width = size.width,
        height = size.height,
        fraction = fraction,
        pressProgress = highlight.pressProgress,
        offset = highlight.offset,
        density = this,
        shapeAspectRatio = shapeAspectRatio,
        stretchRatio = BarDragStretchRatio,
        translationDamping = BarDragTranslationDamping,
        pressScaleDp = 2f,
    )
    scaleX = transform.scaleX
    scaleY = transform.scaleY
    translationX = transform.translationX
    translationY = transform.translationY
}
