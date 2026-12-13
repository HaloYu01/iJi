package com.iji.app.ui.home

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iji.app.ui.PerfState
import com.iji.app.ui.components.IjiTextAction
import com.iji.app.ui.components.LocalOverlayBackStack
import com.iji.app.ui.components.formatMoney
import com.iji.app.ui.effects.edgelight.edgeLight
import com.iji.app.ui.effects.edgelight.rememberDefaultEdgeLight
import com.iji.app.ui.theme.AppleRed
import com.iji.app.ui.theme.MiuixPrimary
import com.iji.app.ui.theme.Radius
import com.iji.app.ui.theme.TextSecondary
import com.iji.app.ui.util.isAppDarkTheme
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.isRenderEffectSupported

/**
 * 多选模式的返回键处理：**返回 = 退出多选**，只清掉选择、留在当前页面。
 *
 * 判定与优先级（由高到低）：
 * 1. 有弹层打开（二次确认 / 记一笔抽屉等，均登记在 [LocalOverlayBackStack]）
 *    → 本回调 `enabled = false`，返回键只关弹层，多选状态与已选项**原样保留**；
 * 2. 弹层全关且 [active] 为 true → 拦截返回并执行 [onExit]（清空已选、收起操作栏、行高亮消失），
 *    事件被消费，不会继续下传给路由出栈 / 退出应用；
 * 3. [active] 为 false（普通状态）→ 不注册任何回调，返回键行为与改动前完全一致
 *    （NavHost 出栈，栈空则由系统退出应用）。
 *
 * 为什么必须显式判掉「有弹层」：返回键同一时刻只能有一个消费者。若这里不判，
 * 弹窗打开时按返回会先退出多选、弹窗仍留在屏幕上，状态与视觉错位。
 *
 * @param active 是否处于多选状态（普通状态传 false，等于不启用）。
 * @param onExit 退出多选的动作：清空已选、收起操作栏、行高亮消失。
 */
@Composable
fun MultiSelectBackHandler(active: Boolean, onExit: () -> Unit) {
    val overlayStack = LocalOverlayBackStack.current
    // entries 是 SnapshotStateList：弹层一开一关都会触发重组，enabled 随之切换
    val overlayOpen = !overlayStack.isEmpty
    val currentOnExit by rememberUpdatedState(onExit)
    BackHandler(enabled = active && !overlayOpen) { currentOnExit() }
}

/** 多选栏形状：顶层单例。drawBackdrop 按**引用**比较 shape，新建实例会导致采样层反复重录 */
private val BarShape = RoundedCornerShape(Radius.sheet)

/** 玻璃多选栏的阴影：轻档，与弹层玻璃的阴影口径一致，贴底不压出重影 */
private val BarShadow = Color(0x22000000)

/**
 * 多选底部操作栏（液态玻璃材质，与底部弹层 / 玻璃按钮同配方）。
 *
 * 关键点：
 * - 由调用方放在**根 Box 内**并 `align(BottomCenter)`，与列表同级 → 不随列表滚动、不参与页面转场；
 * - [backdrop] 传页面内容列的采样层（[rememberGlassBackdrop] + [glassBackdropRecord]）：
 *   栏画在录制树**外**（列表的兄弟节点），采样列表不会自引用 → SIGSEGV（见
 *   LiquidGlassDropdownOverlayHost 的注释）；null / 无 RenderEffect / 降低动态效果时退实色面；
 * - 全选/取消合并为一个切换按钮：已全选显示「取消全选」（点击清空），否则显示「全选」；
 * - 数量/合计随选中集合实时刷新，0 项时删除/导出整体禁用（不隐藏，避免布局跳动）。
 */
@Composable
fun BillMultiSelectBar(
    selectedCount: Int,
    expenseCents: Long,
    incomeCents: Long,
    allSelected: Boolean,
    /** 当前列表有可选项时全选切换才可用 */
    canSelectAll: Boolean,
    onToggleSelectAll: () -> Unit,
    onDelete: () -> Unit,
    onExport: () -> Unit,
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
) {
    val enabled = selectedCount > 0
    // 混选时分开陈述，避免把收入当成支出一并「合计」
    val totalText = when {
        expenseCents > 0 && incomeCents > 0 ->
            "支出 ${formatMoney(expenseCents)} · 收入 ${formatMoney(incomeCents)}"
        incomeCents > 0 -> "合计 ${formatMoney(incomeCents)}"
        else -> "合计 ${formatMoney(expenseCents)}"
    }
    val bd = backdrop
    val glass = bd != null && isRenderEffectSupported() && !PerfState.reducedEffects
    if (glass && bd != null) {
        GlassBarSurface(backdrop = bd, modifier = modifier) {
            BarContent(selectedCount, totalText, allSelected, canSelectAll, onToggleSelectAll, enabled, onDelete, onExport)
        }
    } else {
        Surface(
            modifier = modifier
                .fillMaxWidth()
                .widthIn(max = 560.dp),
            shape = BarShape,
            color = MaterialTheme.colorScheme.surface,
            border = BorderStroke(0.5.dp, MaterialTheme.colorScheme.outline),
            shadowElevation = 6.dp,
        ) {
            BarContent(selectedCount, totalText, allSelected, canSelectAll, onToggleSelectAll, enabled, onDelete, onExport)
        }
    }
}

/** 玻璃面：vibrancy + 采样模糊 + chrome 折射 + 表面染色 + 边缘光，配方与底部弹层玻璃同源 */
@Composable
private fun GlassBarSurface(backdrop: Backdrop, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val isDark = isAppDarkTheme()
    val surface = MaterialTheme.colorScheme.surface
    // 纵向染色：顶部更实、底部更透，采样内容从下半部隐约透出（IjiGlassBottomButton 同款光感）
    val tintBrush = remember(surface, isDark) {
        val topAlpha = if (isDark) 0.88f else 0.82f
        val bottomAlpha = if (isDark) 0.80f else 0.72f
        Brush.verticalGradient(
            0f to surface.copy(alpha = topAlpha),
            1f to surface.copy(alpha = bottomAlpha),
        )
    }
    val shapeBlock: () -> Shape = remember { { BarShape } }
    val glassEffects: BackdropEffectScope.() -> Unit = remember {
        {
            vibrancy()
            blur(8f.dp.toPx())
            lens(6f.dp.toPx(), 36f.dp.toPx())
        }
    }
    val onDrawSurface: DrawScope.() -> Unit = remember(tintBrush) {
        { drawRect(tintBrush) }
    }
    val edgeLight = rememberDefaultEdgeLight()
    Box(
        modifier = modifier
            .fillMaxWidth()
            .widthIn(max = 560.dp)
            .shadow(elevation = 6.dp, shape = BarShape, ambientColor = BarShadow, spotColor = BarShadow)
            .clip(BarShape)
            .drawBackdrop(
                backdrop = backdrop,
                shape = shapeBlock,
                effects = glassEffects,
                highlight = null,
                shadow = null,
                onDrawSurface = onDrawSurface,
            )
            .edgeLight(shape = BarShape, edgeLight = edgeLight),
    ) {
        content()
    }
}

/** 栏内两行布局：选中信息 + 全选切换，下面删除/导出两个动作按钮。玻璃与实色两条路径共用 */
@Composable
private fun BarContent(
    selectedCount: Int,
    totalText: String,
    allSelected: Boolean,
    canSelectAll: Boolean,
    onToggleSelectAll: () -> Unit,
    actionsEnabled: Boolean,
    onDelete: () -> Unit,
    onExport: () -> Unit,
) {
    Column(Modifier.padding(horizontal = 14.dp, vertical = 10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(
                    "已选 $selectedCount 项",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    totalText,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            BarTextAction(if (allSelected) "取消全选" else "全选", canSelectAll, onToggleSelectAll)
        }
        Spacer(Modifier.size(8.dp))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            BarAction("删除", AppleRed, actionsEnabled, Modifier.weight(1f), onDelete)
            BarAction("导出", MiuixPrimary, actionsEnabled, Modifier.weight(1f), onExport)
        }
    }
}

/** 多选栏里的文字操作：统一走胶囊按钮，不再是一串看不出能点的灰字 */
@Composable
private fun BarTextAction(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
    color: Color = TextSecondary,
) {
    IjiTextAction(
        text = text,
        onClick = onClick,
        enabled = enabled,
        color = color,
        compact = true,
    )
}

@Composable
private fun BarAction(
    text: String,
    color: Color,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Box(
        modifier = modifier
            .heightIn(min = 44.dp)
            .clip(RoundedCornerShape(Radius.lg))
            .background(color.copy(alpha = if (enabled) 0.12f else 0.05f))
            .clickable(enabled = enabled, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = color.copy(alpha = if (enabled) 1f else 0.35f),
        )
    }
}
