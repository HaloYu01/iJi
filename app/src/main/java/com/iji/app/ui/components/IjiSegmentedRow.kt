package com.iji.app.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.SpringSpec
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.util.fastRoundToInt
import top.yukonga.miuix.kmp.squircle.squircleBackground
import top.yukonga.miuix.kmp.squircle.squircleClip
import com.iji.app.ui.theme.Radius
import kotlinx.coroutines.launch
import kotlin.math.PI
import kotlin.math.pow

/**
 * 等宽分段控件：统计页「周/月/年」、资产页筛选、借入/借出切换的共用底座。
 *
 * 手势与形变机制 fork 自 miuix-glass GlassSegmentedTabRow（Apache-2.0）：滑块左右
 * 边缘各挂独立弹簧——前缘快、拖尾慢，滑行中胶囊被拉长、到位收回；按下即滑向
 * 目标段，拖拽跟手，抬手按累积位移提交选中。
 *
 * 性能：动画帧只走 placement 与 graphicsLayer，不重组文字层。
 */

/** miuix folme 弹簧：response 为自然周期（秒），换算成 Compose 刚度 k = (2π/T)² */
private fun <T> folmeSpring(dampingRatio: Float, response: Float): SpringSpec<T> =
    spring(dampingRatio = dampingRatio, stiffness = ((2.0 * PI) / response).pow(2.0).toFloat())

// 弹簧参数 fork 自 miuix-glass GlassMotion：前缘 0.7/0.4 快、拖尾 0.75/0.5 慢（拉长胶囊）
private val LeadingSpring: SpringSpec<Float> = folmeSpring(0.7f, 0.4f)
private val TrailingSpring: SpringSpec<Float> = folmeSpring(0.75f, 0.5f)
private val DragFollowSpring: SpringSpec<Float> = folmeSpring(1f, 0.15f)
private val PressDownSpring: SpringSpec<Float> = folmeSpring(0.99f, 0.15f)
private val PressUpSpring: SpringSpec<Float> = folmeSpring(0.99f, 0.3f)

@Composable
fun <T> IjiSegmentedRow(
    options: List<T>,
    selected: T,
    onSelect: (T) -> Unit,
    modifier: Modifier = Modifier,
    /** 记一笔反色风格显式传 30dp */
    minSegmentHeight: Dp = 34.dp,
    textStyle: TextStyle = MaterialTheme.typography.bodyMedium,
    label: (T) -> String = { it.toString() },
    /** 记一笔页的反色风格传 surfaceVariant */
    trackColor: Color = MaterialTheme.colorScheme.surface,
    /** 反色风格传 surface */
    indicatorColor: Color = MaterialTheme.colorScheme.surfaceVariant,
    selectedContentColor: Color = MaterialTheme.colorScheme.onSurface,
    /** 记一笔反色风格传 TextSecondary 保持原样 */
    unselectedContentColor: Color = MaterialTheme.colorScheme.onSurface,
    /** 记一笔页传 xl */
    cornerRadius: Dp = Radius.pill,
) {
    val selectedIndex = options.indexOf(selected).coerceAtLeast(0)
    BoxWithConstraints(
        // 槽体必须裁切：滑块滑到两端时得被胶囊圆角收进去
        modifier
            .squircleClip(cornerRadius)
            .background(trackColor)
            .padding(2.dp),
    ) {
        val trackWidthPx = with(LocalDensity.current) { maxWidth.toPx() }
        val slotPx = if (options.isEmpty()) 0f else trackWidthPx / options.size
        // 滑块左右边缘各自独立 Animatable：双边缘不同速即形变的来源
        val indicatorLeft = remember { Animatable(0f) }
        val indicatorRight = remember { Animatable(0f) }
        val pressed = remember { mutableStateOf(false) }
        val scope = rememberCoroutineScope()
        val currentSelectedIndex by rememberUpdatedState(selectedIndex)
        val currentOptions by rememberUpdatedState(options)
        val currentOnSelect by rememberUpdatedState(onSelect)

        fun indexAt(x: Float): Int =
            if (currentOptions.isEmpty()) 0 else (x / slotPx).toInt().coerceIn(0, currentOptions.size - 1)

        fun animateEdges(newLeft: Float, newRight: Float) {
            if (indicatorLeft.targetValue == newLeft && indicatorRight.targetValue == newRight) return
            scope.launch {
                indicatorLeft.animateTo(
                    newLeft,
                    if (newLeft <= indicatorLeft.value) LeadingSpring else TrailingSpring,
                )
            }
            scope.launch {
                indicatorRight.animateTo(
                    newRight,
                    if (newRight >= indicatorRight.value) LeadingSpring else TrailingSpring,
                )
            }
        }

        fun settleEdges() = animateEdges(currentSelectedIndex * slotPx, (currentSelectedIndex + 1) * slotPx)

        LaunchedEffect(selectedIndex, slotPx) {
            val left = selectedIndex * slotPx
            val right = left + slotPx
            if (indicatorRight.value <= indicatorLeft.value) {
                // 首帧或宽度重排导致边缘塌缩：直接落位，不做动画
                indicatorLeft.snapTo(left)
                indicatorRight.snapTo(right)
            } else {
                animateEdges(left, right)
            }
        }

        // 指示器必须先声明：Compose 按声明顺序绘制，后声明的文字层会盖住它
        val pillScale by animateFloatAsState(
            targetValue = if (pressed.value) 0.92f else 1f,
            animationSpec = if (pressed.value) PressDownSpring else PressUpSpring,
            label = "ijiSegmentedPillScale",
        )
        Box(Modifier.matchParentSize()) {
            Box(
                Modifier
                    .offset { IntOffset(indicatorLeft.value.fastRoundToInt(), 0) }
                    .fillMaxHeight()
                    .layout { measurable, constraints ->
                        val w = (indicatorRight.value - indicatorLeft.value).fastRoundToInt().coerceAtLeast(1)
                        val placeable = measurable.measure(constraints.copy(minWidth = w, maxWidth = w))
                        layout(placeable.width, placeable.height) { placeable.place(0, 0) }
                    }
                    .graphicsLayer {
                        // 按压时滑块整体轻微下沉（GlassMotion pressDown/pressUp 同款手感）
                        scaleX = pillScale
                        scaleY = pillScale
                    }
                    .squircleBackground(indicatorColor, cornerRadius),
            )
        }
        Row(
            modifier = Modifier
                // 手势模型 fork 自 miuix-glass GlassSegmentedTabRow（详见类头注释）
                .pointerInput(options.size, slotPx) {
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        if (slotPx <= 0f || currentOptions.isEmpty()) return@awaitEachGesture
                        pressed.value = true
                        var selectionX = down.position.x
                        val startIndex = indexAt(selectionX)
                        animateEdges(startIndex * slotPx, (startIndex + 1) * slotPx)
                        while (true) {
                            val event = awaitPointerEvent()
                            val change = event.changes.firstOrNull { it.id == down.id } ?: break
                            if (change.changedToUp()) {
                                // 最后一帧位移也折进累积值，再换算段位
                                selectionX += change.positionChange().x
                                currentOnSelect(currentOptions[indexAt(selectionX)])
                                break
                            }
                            if (change.isConsumed) break
                            selectionX += change.positionChange().x
                            val followLeft = (selectionX - slotPx / 2f)
                                .coerceIn(0f, (trackWidthPx - slotPx).coerceAtLeast(0f))
                            scope.launch { indicatorLeft.animateTo(followLeft, DragFollowSpring) }
                            scope.launch { indicatorRight.animateTo(followLeft + slotPx, DragFollowSpring) }
                        }
                        pressed.value = false
                        settleEdges()
                    }
                },
        ) {
            options.forEach { option ->
                val selectedNow = option == selected
                // 按压反馈走 SinkOnlyIndication（按压缩放），不用全局水波纹：
                // 遮罩会在整格上闪出矩形「方框」，与圆角浅槽的视觉语言冲突
                val interactionSource = remember { MutableInteractionSource() }
                val pressedSegment by interactionSource.collectIsPressedAsState()
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .heightIn(min = minSegmentHeight)
                        // 已选中不再响应点击：省掉一次无意义的同值写入
                        .clickable(
                            enabled = !selectedNow,
                            interactionSource = interactionSource,
                            indication = IjiButtonFx.SinkOnlyIndication,
                        ) { onSelect(option) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        label(option),
                        style = textStyle,
                        color = when {
                            selectedNow -> selectedContentColor
                            pressedSegment -> unselectedContentColor.copy(alpha = 0.55f)
                            else -> unselectedContentColor
                        },
                        fontWeight = if (selectedNow) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}
