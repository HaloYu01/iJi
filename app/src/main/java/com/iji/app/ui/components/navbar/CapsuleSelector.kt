package com.iji.app.ui.components.navbar

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import com.iji.app.ui.util.isAppDarkTheme
import com.kyant.capsule.ContinuousCapsule
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.roundToInt
import kotlin.math.sqrt
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch

/** 底栏滑块的尺寸、颜色与手势参数 */
internal object CapsuleSlider {

    /** 左右各内缩：宽度减 2×本值、位置补 1×本值 */
    val Inset = 0.5.dp

    /** 拖尾上限 */
    val TrailMax = 20.dp

    /** 按压时四周各缩多少 */
    val PressShrink = 2.dp

    /** 拖尾增益 */
    const val TrailGain: Float = 4f

    /** 拖尾一阶低通，避免逐帧 dx 抖动 */
    const val TrailSmoothing: Float = 0.55f

    /** 判定「按在滑块上」的半格宽比例 */
    const val GrabHalfWidthRatio: Float = 0.55f

    /** 快甩补一格阈值 */
    val FlingVelocityDpPerSecond = 420.dp

    const val DampedVisibilityThreshold: Float = 0.001f

    /** 滑块底色：浅色 6% 黑、深色 10% 白 */
    fun color(isLightTheme: Boolean): Color =
        if (isLightTheme) Color.Black.copy(alpha = 0.06f) else Color.White.copy(alpha = 0.1f)

    @Composable
    fun color(): Color = color(!isAppDarkTheme())

    /** 快甩补切：沿 [indexDirection] 至少前进一格，保留更远落点 */
    fun flingTarget(
        startIndex: Int,
        positionalTarget: Int,
        indexDirection: Int,
        lastIndex: Int,
    ): Int {
        if (indexDirection == 0) return positionalTarget
        val flick = (startIndex + indexDirection).coerceIn(0, lastIndex)
        return if (indexDirection > 0) {
            maxOf(positionalTarget, flick)
        } else {
            minOf(positionalTarget, flick)
        }
    }
}

/**
 * 选中滑块：左右边界各一条弹簧。
 *
 * 快边先到、慢边后到，宽度途中先撑开再收回，形成橡皮筋拖尾。
 */
internal class CapsuleSelector(
    private val scope: CoroutineScope,
    private val widthPx: Float,
    startLeftPx: Float,
    private val leftLimit: () -> ClosedRange<Float>,
) {

    private val left = Channel(startLeftPx)
    private val right = Channel(startLeftPx + widthPx)

    private val dragStiffness = omega(0.15f) * omega(0.15f)
    private val dragDamping = 2f * omega(0.15f)

    private var running = false

    val leftPx: Float get() = left.value
    val rightPx: Float get() = right.value
    val centerPx: Float get() = (left.value + right.value) * 0.5f

    /** [leftPx] 不含拖尾，[trailPx] 是尾巴拉伸量，[dir] 为屏幕方向（>0 向右） */
    fun onDrag(leftPx: Float, trailPx: Float, dir: Int) {
        left.useSpring(dragStiffness, dragDamping)
        right.useSpring(dragStiffness, dragDamping)
        val range = leftLimit()
        left.target = (leftPx - if (dir > 0) trailPx else 0f).coerceIn(range)
        right.target = (leftPx + if (dir < 0) trailPx else 0f).coerceIn(range) + widthPx
        ensureLoop()
    }

    /** 吸附到槽位；[forward] 表示目标在当前右側 */
    fun settleTo(leftPx: Float, forward: Boolean) {
        val targetLeft = leftPx.coerceIn(leftLimit())
        val targetRight = targetLeft + widthPx
        if (targetLeft == left.target && targetRight == right.target) return

        if (forward) {
            right.useLeading()
            left.useTrailing()
        } else {
            left.useLeading()
            right.useTrailing()
        }
        left.target = targetLeft
        right.target = targetRight
        ensureLoop()
    }

    private fun ensureLoop() {
        if (running) return
        running = true
        scope.launch {
            var lastNanos = 0L
            while (isActive) {
                val nanos = withFrameNanos { it }
                val rawDt = if (lastNanos == 0L) 1f / 60f else (nanos - lastNanos) / 1_000_000_000f
                lastNanos = nanos
                // 掉帧时限制 dt，显式积分才不会发散
                if (!step(rawDt.coerceIn(1f / 240f, 1f / 30f))) break
            }
            running = false
            // 退出瞬间目标又被改过（松手与点按同帧）时补一轮，避免停在半路
            if (left.needsTick() || right.needsTick()) ensureLoop()
        }
    }

    private fun step(dt: Float): Boolean {
        // 两条边必须分别推进：写成 `left.advance(dt) || right.advance(dt)` 会短路，
        // 左边一动右边就永远不动，滑块宽度会被压到 1px（拖动时消失）
        val leftActive = left.advance(dt)
        val rightActive = right.advance(dt)
        return leftActive || rightActive
    }

    private class Channel(start: Float) {
        var value by mutableFloatStateOf(start)
        var target = start
        private var velocity = 0f
        private var stiffness = leadingStiffness
        private var damping = leadingDamping

        fun useLeading() {
            stiffness = leadingStiffness
            damping = leadingDamping
        }

        fun useTrailing() {
            stiffness = trailingStiffness
            damping = trailingDamping
        }

        fun useSpring(stiffness: Float, damping: Float) {
            this.stiffness = stiffness
            this.damping = damping
        }

        fun needsTick(): Boolean =
            abs(value - target) > SETTLE_PX || abs(velocity) > SETTLE_VELOCITY

        /** 半隐式欧拉，按 [MAX_STEP] 切子步；返回是否还在动 */
        fun advance(dt: Float): Boolean {
            val steps = ceil(dt / MAX_STEP).toInt().coerceAtLeast(1)
            val h = dt / steps
            repeat(steps) {
                val accel = (target - value) * stiffness - velocity * damping
                velocity += accel * h
                value += velocity * h
            }
            if (!needsTick()) {
                value = target
                velocity = 0f
                return false
            }
            return true
        }
    }
}

/** 快弹簧：位移方向先到的那条边 */
private const val leadingStiffness = 260f
private val leadingDamping = 2f * 0.72f * sqrt(leadingStiffness)

/** 慢弹簧：落后那条边，拉伸感的来源 */
private const val trailingStiffness = 165f
private val trailingDamping = 2f * 0.8f * sqrt(trailingStiffness)

private const val MAX_STEP = 1f / 240f
private const val SETTLE_PX = 0.05f
private const val SETTLE_VELOCITY = 2f

/** response（秒）→ 弹簧固有角频率 */
private fun omega(responseSeconds: Float): Float = 6.2831855f / responseSeconds

/** 滑块按「左边界 + 宽度」放进父级，位置与尺寸只在 layout 期读 */
internal fun Modifier.capsuleBounds(
    selector: CapsuleSelector,
    heightPx: Int,
): Modifier = layout { measurable, constraints ->
    val left = selector.leftPx.roundToInt()
    val width = (selector.rightPx - selector.leftPx).roundToInt().coerceAtLeast(1)
    val height = heightPx.coerceAtMost(constraints.maxHeight)
    val placeable = measurable.measure(Constraints.fixed(width, height))
    layout(constraints.maxWidth, constraints.maxHeight) {
        placeable.place(left, ((constraints.maxHeight - height) / 2).coerceAtLeast(0))
    }
}

/** 滑块本体：纯色 G2 胶囊，按压只收缩、不压暗 */
@Composable
internal fun Modifier.capsuleSliderPill(
    selector: CapsuleSelector,
    heightPx: Int,
    pressProgress: () -> Float,
): Modifier = this
    .capsuleBounds(selector, heightPx)
    .graphicsLayer {
        val progress = pressProgress()
        if (progress > 0f && size.width > 0f && size.height > 0f) {
            val shrink = CapsuleSlider.PressShrink.toPx() * 2f
            val targetX = ((size.width - shrink) / size.width).coerceAtLeast(0.5f)
            val targetY = ((size.height - shrink) / size.height).coerceAtLeast(0.5f)
            scaleX = 1f - (1f - targetX) * progress
            scaleY = 1f - (1f - targetY) * progress
        }
    }
    .clip(ContinuousCapsule())
    .background(CapsuleSlider.color())

/** 拖动速度采样：净位移与瞬时速度取较大者，避免最后一帧抖动判反方向 */
internal class CapsuleFlingTracker(
    private val downUptimeMillis: Long,
    downX: Float,
) {
    private val velocityTracker = VelocityTracker()
    private var lastMoveUptime = downUptimeMillis
    private var lastTotalDx = 0f

    init {
        velocityTracker.addPosition(downUptimeMillis, Offset(downX, 0f))
    }

    fun onMove(uptimeMillis: Long, position: Offset, downX: Float) {
        lastMoveUptime = uptimeMillis
        lastTotalDx = position.x - downX
        velocityTracker.addPosition(uptimeMillis, position)
    }

    private fun velocityX(): Float {
        val spanMs = (lastMoveUptime - downUptimeMillis).coerceAtLeast(16L)
        val avg = lastTotalDx * 1000f / spanMs
        val tracked = runCatching { velocityTracker.calculateVelocity().x }.getOrDefault(0f)
        return when {
            avg != 0f && tracked != 0f && (avg > 0f) != (tracked > 0f) -> avg
            abs(avg) > abs(tracked) -> avg
            else -> tracked
        }
    }

    fun flingDirection(thresholdPxPerSec: Float, touchSlop: Float): Int {
        if (abs(lastTotalDx) <= touchSlop) return 0
        val vx = velocityX()
        if (abs(vx) < thresholdPxPerSec) return 0
        return if (vx > 0f) 1 else -1
    }
}
