package com.iji.app.ui.components

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableIntState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import com.iji.app.ui.PerfState
import com.iji.app.ui.effects.edgelight.edgeLight
import com.iji.app.ui.effects.edgelight.rememberDefaultEdgeLight
import com.iji.app.ui.theme.MiuixPrimary
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.backdrops.LayerBackdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.isRenderEffectSupported
import com.kyant.capsule.ContinuousCapsule
import kotlin.math.abs

/** 悬浮底栏按钮阴影：轻档（同引导页 ButtonShadow 口径），贴底不压出重影 */
private val BarShadow = Color(0x22000000)

/** 胶囊轮廓：顶层单例，drawBackdrop 按引用比较 shape，必须稳定 */
private val BarShape = ContinuousCapsule()

/**
 * 页面级玻璃悬浮按钮的采样层（NexioSchedule DocumentPageScaffold.overlay 同构）：
 * 页面把滚动内容列用 [glassBackdropRecord] 挂进录制层，按钮画在内容列旁边——
 * 按钮随页面转场一起滑入滑出（是页面布局的一部分），玻璃采样的是只含内容列的
 * 局部录制层（不含按钮自身），没有「按钮画在录制树内自采样」的递归 SIGSEGV 问题。
 *
 * 录制闸门（省电）：首帧必录一次（空层会让玻璃透明）→ 滚动中隔帧录制（8dp 模糊
 * 下采样图半帧率刷新肉眼无感，与 AppRoot 全局闸门同款结论）→ 停帧后补录一帧落定
 * 画面 → 静止零录制。尺寸变化（键盘弹出/分栏挤压）帧必录。
 * 降级态（无 RenderEffect / 降低动态效果）完全不挂采样层，零录制开销。
 */
class GlassBackdropState internal constructor(
    val backdrop: LayerBackdrop?,
    internal val scrollConnection: NestedScrollConnection?,
    private val scrollEpoch: MutableIntState?,
) {
    // draw 期闸门 lambda：构造期创建，引用稳定（LayerBackdropElement.equals 按引用比较）
    val mustRecord: () -> Boolean = { shouldRecord() }
    val invalidateChain: () -> Boolean = { shouldInvalidateChain() }

    // draw 期状态：普通字段（不进快照），读取不触发重组（AppRoot 全局闸门同款）
    private val lastSeenEpoch = intArrayOf(-1)
    private val lastDrawnEpoch = intArrayOf(-1)
    private val wasRecordingWindow = booleanArrayOf(false)
    private var frameParity = false
    private var pendingResize = false

    /**
     * 内容变化但没有滚动 / 尺寸事件（如多选模式的行选中高亮）时强制下一帧补录一帧采样，
     * 否则玻璃折射的还是旧画面（选中态高亮不随玻璃刷新）。消费方在内容变化处调用即可。
     */
    fun forceRecord() {
        pendingResize = true
    }

    /** 内容列尺寸变化帧（键盘弹出等）强制录一次，否则玻璃折射的还是旧画面 */
    internal fun onContentResized() {
        forceRecord()
    }

    private fun shouldRecord(): Boolean {
        val epoch = scrollEpoch?.intValue ?: return false
        val changed = epoch != lastSeenEpoch[0]
        if (changed) {
            lastSeenEpoch[0] = epoch
            wasRecordingWindow[0] = true
        }
        val record = when {
            pendingResize -> {
                pendingResize = false
                true
            }

            changed -> {
                frameParity = !frameParity
                frameParity
            }

            wasRecordingWindow[0] -> {
                wasRecordingWindow[0] = false
                true
            }

            else -> false
        }
        if (record) {
            frameParity = false
            lastDrawnEpoch[0] = epoch
        }
        return record
    }

    private fun shouldInvalidateChain(): Boolean {
        val epoch = scrollEpoch?.intValue ?: return false
        // 假帧续链：滚动窗口内每帧重放 draw，隔帧节奏才推得动，停帧补录才有机会执行
        return epoch != lastDrawnEpoch[0]
    }

    companion object {
        /** 降级态：无采样层、闸门恒 false，[glassBackdropRecord] 对它零挂载 */
        val Disabled = GlassBackdropState(null, null, null)
    }
}

/**
 * 创建页面级玻璃采样层。降级（无 RenderEffect / 降低动态效果）返回 [GlassBackdropState.Disabled]，
 * 此时页面内容不录制、按钮退半透实底，滚动路径零额外开销。
 */
@Composable
fun rememberGlassBackdrop(): GlassBackdropState {
    val blurSupported = remember { isRenderEffectSupported() }
    if (!blurSupported || PerfState.reducedEffects) return GlassBackdropState.Disabled
    // 铺页面底色再录内容，让录出来的层不透明——否则玻璃糊到的是透明底上的文字，
    // 文字会直接透出来发虚（与 AppRoot 全局采样层同一条教训）
    val pageBackground = MaterialTheme.colorScheme.background
    val backdrop = rememberLayerBackdrop(
        onDraw = remember(pageBackground) {
            {
                drawRect(pageBackground)
                drawContent()
            }
        },
    )
    val scrollEpoch = remember { mutableIntStateOf(0) }
    val scrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (abs(available.y) > abs(available.x)) scrollEpoch.intValue++
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                scrollEpoch.intValue++
                return available
            }
        }
    }
    return remember(backdrop, scrollConnection, scrollEpoch) {
        GlassBackdropState(backdrop, scrollConnection, scrollEpoch)
    }
}

/**
 * 滚动内容列挂载录制层：尺寸变化补录信号 + 滚动侦测（nestedScroll 冒泡，不依赖
 * 具体 list state）+ 录制节点。降级态零挂载。
 */
fun Modifier.glassBackdropRecord(state: GlassBackdropState): Modifier =
    if (state.backdrop == null) {
        this
    } else {
        this
            .onSizeChanged { state.onContentResized() }
            .nestedScroll(state.scrollConnection!!)
            .layerBackdrop(
                backdrop = state.backdrop,
                recordKey = Unit,
                mustRecord = state.mustRecord,
                invalidateWhile = state.invalidateChain,
            )
    }

/**
 * 页面级玻璃悬浮主操作按钮（底部唯一主操作）：vibrancy + blur + lens 折射 + 纵向光感
 * 染色 + 边缘光，内容从按钮下迷迷糊糊透出。页面用 [rememberGlassBackdrop] + 
 * [glassBackdropRecord] 录内容列，再把 [backdrop] 传进来。
 *
 * 布局口径与旧 [IjiFloatingPrimaryButton] 完全一致：fillMaxWidth + 高 52dp + 8dp 轻阴影
 * 胶囊，宽度由页面 modifier 决定（各页保持原来的长度）。降级退半透实底。
 */
@Composable
fun IjiGlassBottomButton(
    text: String,
    onClick: () -> Unit,
    backdrop: Backdrop?,
    enabled: Boolean = true,
    containerColor: Color? = null,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 700f),
        label = "glassBottomButtonPress",
    )
    val blurSupported = remember { isRenderEffectSupported() }
    val glass = backdrop != null && blurSupported && !PerfState.reducedEffects
    val baseColor = containerColor ?: MiuixPrimary
    // 纵向玻璃光感：顶部高光更实、底部更透，采样内容从下半部隐约透出；
    // 禁用沿用旧按钮口径：染色压到 0.45、文字白 0.6
    val surfaceStops = remember(baseColor, enabled) {
        if (enabled) {
            arrayOf(
                0f to baseColor.copy(alpha = 0.88f),
                0.5f to baseColor.copy(alpha = 0.82f),
                1f to baseColor.copy(alpha = 0.74f),
            )
        } else {
            arrayOf(
                0f to baseColor.copy(alpha = 0.45f),
                1f to baseColor.copy(alpha = 0.45f),
            )
        }
    }
    val shapeBlock: () -> Shape = remember { { BarShape } }
    val glassEffects: BackdropEffectScope.() -> Unit = remember {
        {
            vibrancy()
            blur(8f.dp.toPx())
            lens(6f.dp.toPx(), 36f.dp.toPx())
        }
    }
    val onDrawSurface: DrawScope.() -> Unit = remember(surfaceStops) {
        { drawRect(Brush.verticalGradient(*surfaceStops)) }
    }
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(52.dp)
            .graphicsLayer {
                scaleX = pressScale
                scaleY = pressScale
            }
            .shadow(
                elevation = 8.dp,
                shape = BarShape,
                ambientColor = BarShadow,
                spotColor = BarShadow,
            )
            .clip(BarShape)
            .then(
                if (glass && backdrop != null) {
                    Modifier
                        .drawBackdrop(
                            backdrop = backdrop,
                            shape = shapeBlock,
                            effects = glassEffects,
                            highlight = null,
                            shadow = null,
                            onDrawSurface = onDrawSurface,
                        )
                        .edgeLight(shape = BarShape, edgeLight = rememberDefaultEdgeLight())
                } else {
                    Modifier.background(Brush.verticalGradient(*surfaceStops))
                },
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyLarge,
            color = Color.White.copy(alpha = if (enabled) 1f else 0.6f),
            fontWeight = FontWeight.SemiBold,
        )
    }
}
