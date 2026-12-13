package com.iji.app.ui.mine

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Menu
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import com.iji.app.autorecord.AutoCategoryPriorityStore
import com.iji.app.ui.components.IjiSettingsDivider
import com.iji.app.ui.components.IjiSettingsSection
import com.iji.app.ui.components.ijiSwitchColors
import com.iji.app.ui.theme.MiuixPrimary
import com.iji.app.ui.theme.TextSecondary
import kotlin.math.roundToInt
import top.yukonga.miuix.kmp.basic.Switch

/**
 * 分类建议的层级顺序与启停。
 *
 * 拖拽和开关都直接写 [AutoCategoryPriorityStore]，[com.iji.app.autorecord.AutoCategorySuggester]
 * 按这份配置执行，不是展示用的假控件。
 */
@Composable
fun AutoCategoryPriorityCard() {
    val context = LocalContext.current
    var order by remember { mutableStateOf(AutoCategoryPriorityStore.order(context)) }
    var disabledLayers by remember { mutableStateOf(AutoCategoryPriorityStore.disabled(context)) }
    var draggingLayer by remember { mutableStateOf<String?>(null) }
    var dragOffset by remember { mutableFloatStateOf(0f) }
    val rowHeight = 64.dp
    val rowHeightPx = with(LocalDensity.current) { rowHeight.toPx() }

    fun persist(next: List<String>) {
        order = next
        AutoCategoryPriorityStore.setOrder(context, next)
    }

    fun move(layer: String, delta: Int) {
        val from = order.indexOf(layer)
        val to = from + delta
        if (from < 0 || to !in order.indices) return
        persist(order.toMutableList().apply { add(to, removeAt(from)) })
    }

    IjiSettingsSection("匹配优先级") {
        Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
            Text(
                "系统将按照从上到下的顺序依次匹配生效",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
        }
        IjiSettingsDivider()

        order.forEachIndexed { index, layer ->
            val isDragging = draggingLayer == layer
            val enabled = layer !in disabledLayers
            // key 不可省略：交换位置时保持行的 identity，否则拖拽手势会被重组打断
            key(layer) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(rowHeight)
                        .zIndex(if (isDragging) 1f else 0f)
                        .offset { IntOffset(0, if (isDragging) dragOffset.roundToInt() else 0) }
                        // 拖拽中的行要盖住相邻分隔线，否则会与下面一行的文字叠在一起
                        .background(if (isDragging) MaterialTheme.colorScheme.surface else Color.Transparent)
                        .padding(horizontal = 20.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Box(
                        modifier = Modifier
                            .size(24.dp)
                            .clip(CircleShape)
                            .background(MiuixPrimary.copy(alpha = if (enabled) 0.12f else 0.06f)),
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            "${index + 1}",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.Medium,
                            color = if (enabled) MiuixPrimary else TextSecondary,
                        )
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            AutoCategoryPriorityStore.label(layer),
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (enabled) MaterialTheme.colorScheme.onSurface else TextSecondary,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            AutoCategoryPriorityStore.caption(layer),
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                    Switch(
                        checked = enabled,
                        // 兜底层关掉会让账单没有分类，只给它禁用态
                        enabled = AutoCategoryPriorityStore.canDisable(layer),
                        colors = ijiSwitchColors(),
                        onCheckedChange = { on ->
                            AutoCategoryPriorityStore.setEnabled(context, layer, on)
                            disabledLayers = AutoCategoryPriorityStore.disabled(context)
                        },
                    )
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .pointerInput(layer) {
                                detectDragGesturesAfterLongPress(
                                    onDragStart = {
                                        draggingLayer = layer
                                        dragOffset = 0f
                                    },
                                    onDrag = { change, amount ->
                                        change.consume()
                                        dragOffset += amount.y
                                        var current = order.indexOf(layer)
                                        while (dragOffset > rowHeightPx / 2f && current in 0 until order.lastIndex) {
                                            move(layer, 1)
                                            dragOffset -= rowHeightPx
                                            current += 1
                                        }
                                        while (dragOffset < -rowHeightPx / 2f && current > 0) {
                                            move(layer, -1)
                                            dragOffset += rowHeightPx
                                            current -= 1
                                        }
                                    },
                                    onDragEnd = {
                                        draggingLayer = null
                                        dragOffset = 0f
                                    },
                                    onDragCancel = {
                                        draggingLayer = null
                                        dragOffset = 0f
                                    },
                                )
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            Icons.Default.Menu,
                            contentDescription = "长按拖拽调整优先级",
                            tint = TextSecondary.copy(alpha = if (enabled) 1f else 0.4f),
                            modifier = Modifier.size(20.dp),
                        )
                    }
                }
                if (index != order.lastIndex) IjiSettingsDivider()
            }
        }

        IjiSettingsDivider()
        Column(Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
            Text(
                "长按右侧图标可拖拽调整优先级",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
        }
    }
}
