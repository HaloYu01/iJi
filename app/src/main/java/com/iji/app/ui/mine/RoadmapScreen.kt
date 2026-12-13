package com.iji.app.ui.mine

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.iji.app.remote.RemoteConfigStore
import com.iji.app.remote.RemoteRoadmapItem
import com.iji.app.remote.RoadmapStatus
import com.iji.app.ui.components.ijiPageBottomPadding
import com.iji.app.ui.components.ijiTopBarContentPadding
import com.iji.app.ui.theme.AppleOrange
import com.iji.app.ui.theme.IncomeGreen
import com.iji.app.ui.theme.LocalDimens
import com.iji.app.ui.theme.MiuixPrimary
import com.iji.app.ui.theme.Radius
import com.iji.app.ui.theme.TextSecondary
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults

/**
 * 排期与开发进度子页（入口：更新页「排期与开发进度」行，§9.2.2）。
 *
 * 内容全部来自管理平台下发的 roadmap 块：进页即拉、远端优先；未下发或拉取失败如实提示，
 * 不内置任何「假排期」。条目顺序与状态由管理台维护。
 *
 * 版式：每条一张独立卡片（小字阶段 → 加粗标题 → 灰色详情 → 5 段式进度条 + 右侧状态字），
 * 不再走设置行的单卡折叠——排期条目是「内容」不是「入口」，行式会让进度信息挤在行尾。
 */
@Composable
fun RoadmapScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { RemoteConfigStore.refresh(context) }
    val state by RemoteConfigStore.state.collectAsStateWithLifecycle()

    val items = remember(state) { state.content?.roadmap?.items.orEmpty() }

    MineSubPage(title = "排期与开发进度", onBack = onBack) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = LocalDimens.current.screenPadding,
                end = LocalDimens.current.screenPadding,
                top = ijiTopBarContentPadding(),
                bottom = ijiPageBottomPadding(32.dp),
            ),
            verticalArrangement = Arrangement.spacedBy(LocalDimens.current.cardGap),
        ) {
            if (items.isEmpty()) {
                item(key = "empty") {
                    RoadmapCardContainer { EmptyHint("云端暂未下发开发进度（由管理台更新）") }
                }
            } else {
                items.forEachIndexed { index, item ->
                    item(key = "roadmap-$index") { RoadmapCard(item) }
                }
            }
        }
    }
}

/** 卡片外壳：与全站设置卡同规格（xxl 圆角 + surface 底），内容由调用方给 */
@Composable
private fun RoadmapCardContainer(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = Radius.xxl,
        colors = CardDefaults.defaultColors(MaterialTheme.colorScheme.surface),
    ) {
        Column { content() }
    }
}

/**
 * 单条进度卡：小字阶段标签 → 加粗标题 → 灰色详情（最多 3 行省略）→
 * 5 段式进度条 + 右侧状态文字（段色 = 状态色，参考反馈广场卡片版式）。
 * 数据模型没有百分比刻度，已填段数按四态给固定档位：
 * 规划中 1 / 开发中 3 / 待发版 4 / 已发版 5。
 */
@Composable
private fun RoadmapCard(item: RemoteRoadmapItem) {
    val statusColor = when (item.status) {
        RoadmapStatus.DONE -> IncomeGreen
        RoadmapStatus.DOING -> MiuixPrimary
        RoadmapStatus.READY -> AppleOrange
        else -> TextSecondary
    }
    val filled = when (item.status) {
        RoadmapStatus.DONE -> 5
        RoadmapStatus.READY -> 4
        RoadmapStatus.DOING -> 3
        else -> 1
    }
    RoadmapCardContainer {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 14.dp),
        ) {
            if (!item.phase.isNullOrBlank()) {
                Text(item.phase, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Spacer(Modifier.height(4.dp))
            }
            Text(
                item.title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
            )
            if (!item.detail.isNullOrBlank()) {
                Spacer(Modifier.height(4.dp))
                Text(
                    item.detail,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 3,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Spacer(Modifier.height(12.dp))
            Row(
                // 段间 4dp 呼吸：weight 平分前先扣除间距，段与段不粘连
                horizontalArrangement = Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                repeat(5) { index ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(5.dp)
                            .clip(RoundedCornerShape(2.5.dp))
                            .background(if (index < filled) statusColor else trackColor()),
                    )
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    RoadmapStatus.label(item.status),
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = FontWeight.Medium,
                    color = statusColor,
                )
            }
        }
    }
}

/** 未填段的轨道色：onSurface 低透明度，深浅色模式都成立 */
@Composable
private fun trackColor() = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)

@Composable
private fun EmptyHint(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = TextSecondary,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 18.dp),
    )
}
