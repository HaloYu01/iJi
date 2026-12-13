package com.iji.app.ui.mine

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.iji.app.autorecord.AutoRecordStore
import com.iji.app.ui.components.IjiDangerTextAction
import com.iji.app.ui.components.IjiDialog
import com.iji.app.ui.components.IjiSettingsDivider
import com.iji.app.ui.components.IjiSettingsRow
import com.iji.app.ui.components.IjiSettingsSection
import com.iji.app.ui.components.ijiTopBarContentPadding
import com.iji.app.ui.components.ijiPageBottomPadding
import com.iji.app.ui.theme.LocalDimens
import com.iji.app.ui.theme.Radius
import com.iji.app.ui.theme.TextSecondary
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults

/** 平板/横屏下的内容上限，与「记账规则」页保持一致 */
private val HISTORY_MAX_WIDTH = 720.dp

/**
 * 识别记录：全自动识别与支付通知共用的记录池（最多 [AutoRecordStore] 的保留条数）。
 *
 * 按「待入账 / 已确认」分组：前者点一下就进记账面板补记，后者只用于回看与清理。
 * 「已提醒」「仅记录」同样还没入账，所以和「待确认」归在一组。
 */
@Composable
fun AutoRecordHistoryScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var refresh by remember { mutableIntStateOf(0) }
    val entries = remember(refresh) { AutoRecordStore.recent(context) }
    var expandedAt by remember { mutableStateOf<Long?>(null) }
    var pendingDelete by remember { mutableStateOf<AutoRecordStore.Entry?>(null) }
    var showDelete by remember { mutableStateOf(false) }
    var showClear by remember { mutableStateOf(false) }
    // 点开的记录：非空即打开记账面板，保存成功后回写为已确认
    var confirmEntry by remember { mutableStateOf<AutoRecordStore.Entry?>(null) }

    val open = entries.filterNot { it.status.startsWith("已确认") }
    val done = entries.filter { it.status.startsWith("已确认") }

    MineSubPage(
        title = "识别记录",
        onBack = onBack,
        // 清空只删这份记录、不动已入账的账单，但仍是不可逆操作，放顶栏右侧并要求二次确认
        endAction = if (entries.isEmpty()) {
            null
        } else {
            { _, _ -> IjiDangerTextAction(text = "清空", compact = true, onClick = { showClear = true }) }
        },
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(top = ijiTopBarContentPadding(), bottom = ijiPageBottomPadding(32.dp))
                .padding(horizontal = LocalDimens.current.screenPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = HISTORY_MAX_WIDTH)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(LocalDimens.current.cardGap),
            ) {
                Text(
                    text = "待入账的记录点一下就能补记一笔；已确认的只能查看，长按任意记录可删除。",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                if (entries.isEmpty()) {
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = Radius.xxl,
                        insideMargin = PaddingValues(0.dp),
                        colors = CardDefaults.defaultColors(MaterialTheme.colorScheme.surface),
                    ) {
                        IjiSettingsRow(
                            title = "还没有识别记录",
                            subtitle = "全自动识别或支付通知都会在这里留一条，最多保留 50 条。",
                        )
                    }
                }
                if (open.isNotEmpty()) {
                    IjiSettingsSection("待入账 · ${open.size}") {
                        open.forEachIndexed { index, entry ->
                            HistoryRow(
                                entry = entry,
                                expanded = expandedAt == entry.at,
                                onClick = { confirmEntry = entry },
                                onLongClick = {
                                    pendingDelete = entry
                                    showDelete = true
                                },
                            )
                            if (index != open.lastIndex) IjiSettingsDivider()
                        }
                    }
                }
                if (done.isNotEmpty()) {
                    IjiSettingsSection("已确认 · ${done.size}") {
                        done.forEachIndexed { index, entry ->
                            HistoryRow(
                                entry = entry,
                                expanded = expandedAt == entry.at,
                                onClick = {
                                    expandedAt =
                                        if (expandedAt == entry.at) null else entry.at
                                },
                                onLongClick = {
                                    pendingDelete = entry
                                    showDelete = true
                                },
                            )
                            if (index != done.lastIndex) IjiSettingsDivider()
                        }
                    }
                }
            }
        }
    }

    IjiDialog(
        show = showDelete,
        onDismissRequest = { showDelete = false },
        title = "删除这条记录",
        summary = "只删除识别记录，已经记入的账单不受影响。",
        confirmText = "删除",
        confirmColor = MaterialTheme.colorScheme.error,
        onConfirm = {
            pendingDelete?.let { AutoRecordStore.remove(context, it.at) }
            showDelete = false
            pendingDelete = null
            refresh++
        },
    )

    IjiDialog(
        show = showClear,
        onDismissRequest = { showClear = false },
        title = "清空识别记录",
        summary = "只清空这里的记录，已经记入的账单不受影响。",
        confirmText = "清空",
        confirmColor = MaterialTheme.colorScheme.error,
        onConfirm = {
            AutoRecordStore.clearRecent(context)
            showClear = false
            refresh++
        },
    )

    AutoRecordConfirmSheet(
        entry = confirmEntry,
        onDismiss = { confirmEntry = null },
        onConfirmed = {
            confirmEntry = null
            refresh++
        },
    )
}

/** 一行记录：内边距由行自身承担，热区才能铺满整行（与设置行同口径） */
@Composable
private fun HistoryRow(
    entry: AutoRecordStore.Entry,
    expanded: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    AutoRecordEntryRow(
        entry = entry,
        expanded = expanded,
        expandable = !entry.status.startsWith("已确认"),
        onClick = onClick,
        onLongClick = onLongClick,
    )
}
