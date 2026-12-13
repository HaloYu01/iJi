package com.iji.app.ui.mine

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.iji.app.MainViewModel
import com.iji.app.data.model.RecurringRule
import com.iji.app.data.model.TransactionType
import com.iji.app.data.repository.CategoryCatalog
import com.iji.app.ui.components.CategoryIconImage
import com.iji.app.ui.components.IjiDialog
import com.iji.app.ui.components.IjiGlassBottomButton
import com.iji.app.ui.components.glassBackdropRecord
import com.iji.app.ui.components.rememberGlassBackdrop
import com.iji.app.ui.components.IjiTextAction
import com.iji.app.ui.components.formatMoney
import com.iji.app.ui.components.ijiTopBarContentPadding
import com.iji.app.ui.components.ijiPageBottomPadding
import com.iji.app.ui.theme.IjiIconSize
import com.iji.app.ui.theme.LocalDimens
import com.iji.app.ui.theme.Radius
import com.iji.app.ui.components.ijiSwitchColors
import com.iji.app.ui.theme.TextSecondary
import com.iji.app.ui.util.sharedMainViewModel
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.Switch
import java.time.LocalDate

/**
 * 周期账单管理页（我的 → 自动化 → 周期账单）。
 * 规则由到期引擎自动生成账单，语义见 [MainViewModel.processRecurringRules]。
 */
@Composable
fun RecurringManageScreen(
    onBack: () -> Unit,
    onEditRule: (Long) -> Unit,
    app: MainViewModel = sharedMainViewModel(),
) {
    val today = remember { LocalDate.now() }
    // 非 null = 正在确认删除该规则
    var deleting by remember { mutableStateOf<RecurringRule?>(null) }

    MineSubPage(title = "周期账单", onBack = onBack) {
        // 主操作钉底悬浮（玻璃采样只录内容列，按钮在页面里随转场滑入滑出）：
        // 底部不垫任何块，内容从按钮下穿过；
        // 列表尾部留出按钮穿越高度，最后一条不会被按在按钮下面
        val contentGlass = rememberGlassBackdrop()
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth(),
        ) {
            if (app.recurringRules.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .glassBackdropRecord(contentGlass),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        "还没有周期账单\n把房租、订阅、工资这类固定收支设成规则，到期自动生成",
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                    )
                }
            } else {
                LazyColumn(
                    modifier = Modifier
                        .fillMaxSize()
                        .glassBackdropRecord(contentGlass),
                    contentPadding = PaddingValues(
                        start = LocalDimens.current.screenPadding,
                        end = LocalDimens.current.screenPadding,
                        top = ijiTopBarContentPadding(),
                        bottom = ijiPageBottomPadding(96.dp),
                    ),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    items(app.recurringRules, key = { it.id }) { rule ->
                        RecurringRuleRow(
                            rule = rule,
                            today = today,
                            onClick = { onEditRule(rule.id) },
                            onToggle = { on -> app.toggleRecurringRule(rule, on) },
                            onRunNow = { app.runRecurringRuleNow(rule) },
                            onDelete = { deleting = rule },
                        )
                    }
                }
            }

            IjiGlassBottomButton(
                text = "新建周期账单",
                onClick = { onEditRule(0L) },
                backdrop = contentGlass.backdrop,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = LocalDimens.current.screenPadding)
                    .navigationBarsPadding()
                    .padding(bottom = 10.dp),
            )
        }
    }

    val target = deleting
    if (target != null) {
        IjiDialog(
            show = true,
            onDismissRequest = { deleting = null },
            title = "删除周期账单",
            summary = "「${target.title()}」将不再自动生成，已生成的账单不受影响。",
            confirmText = "删除",
            confirmColor = MaterialTheme.colorScheme.error,
            onConfirm = {
                app.deleteRecurringRule(target)
                deleting = null
            },
        )
    }
}

/** 行标题：优先备注；转账无分类语义，其次「转账」，收支其次分类名 */
private fun RecurringRule.title(): String =
    note.ifBlank {
        if (type == TransactionType.TRANSFER) "转账"
        else CategoryCatalog.of(categoryId).name.ifBlank { "周期账单" }
    }

/** 账户摘要：转账显示「转出 → 转入」；标签追加在末尾 */
private fun RecurringRule.metaLine(): String {
    val account = if (type == TransactionType.TRANSFER) "${account} → ${toAccount}" else account
    return listOf(account, ledgerId)
        .filter { it.isNotBlank() }
        .joinToString(" · ")
        .plus(tags.takeIf { it.isNotEmpty() }?.let { " · ${it.joinToString("/")}" }.orEmpty())
}

/** 周期账单行：图标 + 标题 + 摘要 + 开关；状态文案与「立即执行」收在底部一行 */
@Composable
private fun RecurringRuleRow(
    rule: RecurringRule,
    today: LocalDate,
    onClick: () -> Unit,
    onToggle: (Boolean) -> Unit,
    onRunNow: () -> Unit,
    onDelete: () -> Unit,
) {
    val category = CategoryCatalog.of(rule.categoryId)
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = Radius.xxl,
        colors = top.yukonga.miuix.kmp.basic.CardDefaults.defaultColors(MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onClick)
                .padding(horizontal = 16.dp, vertical = 12.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                CategoryIconImage(
                    name = category.name,
                    color = Color(category.color),
                    size = IjiIconSize.ListRow,
                )
                Spacer(Modifier.width(12.dp))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        rule.title(),
                        style = MaterialTheme.typography.bodyLarge,
                        color = if (rule.enabled) Color.Unspecified else TextSecondary,
                    )
                    Text(
                        "${formatMoney(rule.amountCents)} · ${FREQ_LABEL[rule.freq] ?: rule.freq.name} · 下次 ${dateLabel(rule.nextRunDate, today)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                    Text(
                        rule.metaLine(),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
                Switch(
                    checked = rule.enabled,
                    onCheckedChange = onToggle,
                    colors = ijiSwitchColors(),
                )
            }
            // 状态在左、操作在右，右缘与上方开关对齐
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                val status = when {
                    !rule.enabled -> "已停用"
                    rule.nextRunDate <= today -> "今日待生成"
                    else -> null
                }
                if (status != null) {
                    Text(
                        status,
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        modifier = Modifier.weight(1f),
                    )
                } else {
                    Spacer(Modifier.weight(1f))
                }
                IjiTextAction(text = "立即执行", onClick = onRunNow, compact = true)
                IjiTextAction(
                    text = "删除",
                    onClick = onDelete,
                    compact = true,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
    }
}
