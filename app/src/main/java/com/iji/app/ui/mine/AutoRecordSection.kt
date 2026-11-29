package com.iji.app.ui.mine

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iji.app.accessibility.AutoBookkeepingPrefs
import com.iji.app.autorecord.AutoDiag
import com.iji.app.autorecord.AutoListenPrefs
import com.iji.app.autorecord.AutoPlatforms
import com.iji.app.autorecord.AutoRecordStore
import com.iji.app.data.model.TransactionType
import com.iji.app.data.repository.LedgerSelection
import com.iji.app.ui.add.AddTransactionSheet
import com.iji.app.ui.components.IjiButtonFx
import com.iji.app.ui.components.IjiSettingValue
import com.iji.app.ui.components.IjiSettingsRow
import com.iji.app.ui.components.WheelOptionDialog
import com.iji.app.ui.theme.MiuixPrimary
import com.iji.app.ui.theme.Radius
import com.iji.app.ui.theme.TextSecondary
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.ZoneId
import java.util.Calendar
import java.util.Date
import java.util.Locale
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.utils.MiuixIndication
import top.yukonga.miuix.kmp.icon.basic.ArrowRight

/**
 * 全自动记账的界面构件——**与半自动完全分离，不复用半自动的卡片/设置行**。
 *
 * 两块，自上而下回答两个问题：
 * 1. [AutoRecordPanel] 在不在干活、监听谁？（状态 + 8 个平台 chip + 需要时才出现的修复按钮，一张卡）
 * 2. [AutoRecordRecentCard] 干过什么？（最近识别的几笔，含金额与账户；没有记录就整块不显示）
 *
 * 全自动不截屏、不需要 Shizuku，所以这里没有任何截屏来源/磁贴/音量键的概念。
 */

/**
 * 一张卡回答全部：在不在跑、监听谁、下一步点哪。
 *
 * 按设计稿把「状态 hero」和「平台 chip 卡」合成一张：
 * 大数字 + 状态胶囊一行，8 个 chip 直接跟下面，底部常驻一个全宽按钮。
 * 按钮是「开关」语义：未授权时开启 / 恢复，运行中是关闭——但后者用次要样式，
 * 避免主色按钮在全自动跑着的时候诱使用户误点断线。
 */
@Composable
fun AutoRecordPanel(
    running: Boolean,
    statusLabel: String,
    platformCount: Int,
    selected: Set<String>,
    onToggle: (String) -> Unit,
    action: Pair<String, () -> Unit>?,
    /** false = 次要样式（浅底 + 主色文字），用于「关闭无障碍」这类破坏性动作 */
    actionPrimary: Boolean = true,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = Radius.xxl,
        insideMargin = PaddingValues(0.dp),
        colors = CardDefaults.defaultColors(MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = platformCount.toString(),
                    style = MaterialTheme.typography.headlineMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (running) MiuixPrimary else TextSecondary,
                )
                Spacer(Modifier.width(6.dp))
                Text(
                    // 没跑起来时不说「正在监听」：选了平台 ≠ 真的在监听
                    text = if (running) "个平台监听中" else "个平台已选",
                    style = MaterialTheme.typography.bodyMedium,
                    color = TextSecondary,
                    modifier = Modifier.weight(1f),
                )
                StatusPill(text = statusLabel, active = running)
            }
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                AutoPlatforms.all.chunked(4).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { platform ->
                            PlatformChip(
                                name = platform.name,
                                selected = platform.packageName in selected,
                                modifier = Modifier.weight(1f),
                                onClick = { onToggle(platform.packageName) },
                            )
                        }
                        repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
            if (action != null) {
                ChipButton(text = action.first, onClick = action.second, primary = actionPrimary)
            }
            DiagLogEntry()
        }
    }
}

/** 一键复制诊断日志：不用 adb 也能拿到 miss / deliver / overlay 的失败原因。 */
@Composable
private fun DiagLogEntry() {
    val context = LocalContext.current
    Text(
        text = "识别异常？复制诊断日志",
        style = MaterialTheme.typography.bodySmall,
        color = TextSecondary,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .clickable {
                val text = AutoDiag.readTail(context)
                val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
                manager.setPrimaryClip(ClipData.newPlainText("auto-bill-diag", text))
                Toast.makeText(context, "诊断日志已复制", Toast.LENGTH_SHORT).show()
            }
            .padding(vertical = 4.dp),
    )
}



/**
 * 主页的「识别记录」入口：没有记录时也显示。
 *
 * 点击热区挂在整张卡上（而不是行内文字）：卡片只剩这一行，用户点到边上也算命中。
 * 逐条补记、看明细、删除都在 [AutoRecordHistoryScreen]。
 */
@Composable
fun AutoRecordEntryCard(
    entries: List<AutoRecordStore.Entry>,
    onOpen: () -> Unit,
) {
    val pendingCount = entries.count { !it.status.startsWith("已确认") }
    val interaction = remember { MutableInteractionSource() }
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = Radius.xxl,
        insideMargin = PaddingValues(0.dp),
        colors = CardDefaults.defaultColors(MaterialTheme.colorScheme.surface),
    ) {
        Box(
            Modifier
                .fillMaxWidth()
                // 波纹按卡片圆角裁切，形状与热区完全重合；不裁的话是矩形，四角会溢出
                .clip(RoundedCornerShape(Radius.xxl))
                // 只取水波纹、不取全局的整卡缩放：0.94 对一张整宽卡片太夸张
                .clickable(
                    interactionSource = interaction,
                    indication = MiuixIndication(IjiButtonFx.RippleColor),
                    onClick = onOpen,
                ),
        ) {
            IjiSettingsRow(
                title = "识别记录",
                subtitle = when {
                    entries.isEmpty() -> "还没有记录，识别到会在这里留一条"
                    pendingCount > 0 -> "$pendingCount 笔待入账，点开可记账"
                    else -> null
                },
            ) {
                IjiSettingValue(if (entries.isEmpty()) null else "${entries.size} 条")
            }
        }
    }
}

/** 识别记录行：点开进记账面板或展开明细，长按删除 */
@Composable
internal fun AutoRecordEntryRow(
    entry: AutoRecordStore.Entry,
    expanded: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
    /** false = 这一行点了不做展开（例如待确认记录点了直接进记账面板） */
    expandable: Boolean = true,
) {
    val arrowAngle by animateFloatAsState(
        targetValue = if (expandable && expanded) 90f else 0f,
        animationSpec = tween(180),
        label = "recentArrow",
    )
    val interaction = remember { MutableInteractionSource() }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            // 水平内边距放进 clickable 里面：热区铺满整行（两侧到卡片边缘），
            // 与上面设置行的口径一致；波纹按行圆角裁切，不取全局的缩放反馈
            .clip(RoundedCornerShape(Radius.md))
            .combinedClickable(
                interactionSource = interaction,
                indication = MiuixIndication(IjiButtonFx.RippleColor),
                onClick = onClick,
                onLongClick = onLongClick,
            )
            .padding(horizontal = 20.dp, vertical = 10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                text = recentTime(entry.at),
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                modifier = Modifier.width(58.dp),
            )
            Column(Modifier.weight(1f)) {
                Text(
                    // 通知渠道单独标出来：两种来源共用一个记录池，用户要能分清这条从哪来
                    text = if (entry.channel == AutoRecordStore.CHANNEL_NOTIFY) {
                        "通知 · ${entry.platform}"
                    } else {
                        entry.platform
                    },
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
                Text(
                    // 账户一起显示：用户能立刻看出「这笔记到了哪个账户」，
                    // 匹配不上时这里会是空的，比默默记错更早被发现
                    text = if (entry.account.isBlank()) {
                        "${entry.status} · 账户待选"
                    } else {
                        "${entry.status} · ${entry.account}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            Text(
                text = (if (entry.income) "+" else "-") + AutoRecordStore.money(entry.amountCents),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = if (entry.income) MiuixPrimary else MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.width(6.dp))
            Icon(
                MiuixIcons.Basic.ArrowRight,
                contentDescription = when {
                    !expandable -> "记账"
                    expanded -> "收起明细"
                    else -> "展开明细"
                },
                tint = TextSecondary,
                modifier = Modifier
                    .size(14.dp)
                    .graphicsLayer { rotationZ = arrowAngle },
            )
        }
        AnimatedVisibility(
            visible = expandable && expanded,
            enter = expandVertically(animationSpec = tween(180)),
            exit = shrinkVertically(animationSpec = tween(180)),
        ) {
            Column(
                modifier = Modifier.padding(start = 58.dp, top = 6.dp, bottom = 2.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
            ) {
                EntryDetail("时间", recentFullTime(entry.at))
                EntryDetail("账户", entry.account.ifBlank { "未匹配，确认时由你手选" })
                EntryDetail(
                    "渠道",
                    if (entry.channel == AutoRecordStore.CHANNEL_NOTIFY) "支付通知" else "页面识别",
                )
                EntryDetail("记录", entry.key.takeLast(8).ifBlank { "旧版本记录" })
            }
        }
    }
}

/**
 * 待确认记录 → 记账面板：金额/类型/账户/时间/分类全部带过去，用户核对后再落库。
 *
 * 面板自己走新增分支（不经过 onConfirm），所以靠 [AddTransactionSheet.onSubmitted]
 * 把这条识别记录回写成「已确认」；不回写的话列表会一直停在待确认，看起来像没记上。
 */
@Composable
fun AutoRecordConfirmSheet(
    entry: AutoRecordStore.Entry?,
    onDismiss: () -> Unit,
    onConfirmed: () -> Unit,
) {
    val context = LocalContext.current
    // 两种渠道各有一套账本设置：历史里补记不能一律落到当前账本
    val ledgerId = remember(entry) {
        entry?.let {
            AutoBookkeepingPrefs.effectiveLedger(
                setting = if (it.channel == AutoRecordStore.CHANNEL_NOTIFY) {
                    AutoBookkeepingPrefs.notifyLedger(context)
                } else {
                    AutoBookkeepingPrefs.ledger(context, auto = true)
                },
                current = LedgerSelection.current.value,
            )
        }
    }
    // 页面没给出交易时间时退回识别时刻：账单刚发生，比丢掉时间更接近事实
    val zoned = entry?.let {
        val at = if (it.timeMillis > 0) it.timeMillis else it.at
        runCatching { Instant.ofEpochMilli(at).atZone(ZoneId.systemDefault()) }.getOrNull()
    }
    AddTransactionSheet(
        show = entry != null,
        onDismiss = onDismiss,
        prefillType = entry?.let {
            if (it.income) TransactionType.INCOME else TransactionType.EXPENSE
        },
        // 分类可能已被用户删掉：面板自己会退回默认分类
        prefillCategoryId = entry?.categoryId?.takeIf { it.isNotBlank() },
        prefillAmountCents = entry?.amountCents,
        prefillNote = entry?.note?.takeIf { it.isNotBlank() },
        prefillAccount = entry?.account?.takeIf { it.isNotBlank() },
        prefillLedgerId = ledgerId,
        prefillDate = zoned?.toLocalDate(),
        prefillMinuteOfDay = zoned?.let { it.hour * 60 + it.minute } ?: -1,
        onSubmitted = {
            entry?.key?.takeIf { it.isNotBlank() }
                ?.let { AutoRecordStore.markConfirmedByKey(context, it) }
            onConfirmed()
        },
    )
}

@Composable
private fun EntryDetail(label: String, value: String) {
    Row {
        Text(
            text = label,
            style = MaterialTheme.typography.labelSmall,
            color = TextSecondary,
            modifier = Modifier.width(40.dp),
        )
        Text(
            text = value,
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f),
        )
    }
}

/**
 * 账户待指定：**只在确实有账户没匹配上时**才出现的一行操作。
 *
 * 之前它是常驻卡，带一段「自动认哪些词」的说明——正常记账时永远用不到，纯占地方。
 * 现在无未匹配就完全不渲染；用户指定一次即落成 110 级映射，下次同一个词直接命中。
 */
@Composable
fun AutoAssetMappingCard(
    unmatched: String,
    accounts: List<String>,
    onMap: (String) -> Unit,
) {
    if (unmatched.isNotBlank()) {
        var picking by remember { mutableStateOf(false) }
        Card(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = Radius.xxl,
            insideMargin = PaddingValues(0.dp),
            colors = CardDefaults.defaultColors(MaterialTheme.colorScheme.surface),
        ) {
            Row(
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        text = "账户待指定",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                    )
                    Text(
                        text = if (accounts.isEmpty()) {
                            "「$unmatched」没匹配上，先去资产页建账户"
                        } else {
                            "「$unmatched」没匹配上，指定一次以后自动认"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
                Row(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(MiuixPrimary.copy(alpha = 0.12f))
                        .clickable(enabled = accounts.isNotEmpty()) { picking = true }
                        .padding(horizontal = 14.dp, vertical = 6.dp),
                ) {
                    Text(
                        text = "指定",
                        style = MaterialTheme.typography.labelLarge,
                        color = MiuixPrimary,
                    )
                }
            }
        }
        WheelOptionDialog(
            show = picking,
            options = accounts,
            selected = accounts.firstOrNull().orEmpty(),
            title = "记到哪个账户",
            onDismissRequest = { picking = false },
            onConfirm = {
                picking = false
                onMap(it)
            },
        )
    }
}

/** 状态胶囊：运行中填充主色，未运行走中性灰，避免「暂停」比「运行」还显眼 */
@Composable
private fun StatusPill(text: String, active: Boolean) {
    Row(
        modifier = Modifier
            .clip(CircleShape)
            .background(
                if (active) MiuixPrimary.copy(alpha = 0.12f) else TextSecondary.copy(alpha = 0.10f),
            )
            .padding(horizontal = 10.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Dot(active = active)
        Spacer(Modifier.width(6.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.labelMedium,
            color = if (active) MiuixPrimary else TextSecondary,
        )
    }
}

@Composable
private fun Dot(active: Boolean) {
    Box(
        Modifier
            .size(6.dp)
            .clip(CircleShape)
            .background(if (active) MiuixPrimary else TextSecondary.copy(alpha = 0.4f)),
    )
}

/** 平台 chip：选中态用主色底 + 勾，未选中只有描边色块的 10% 底 */
@Composable
private fun PlatformChip(
    name: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    // 实心填充是唯一的状态表达：亮 = 监听，灰 = 不监听。
    // 原来每个 chip 带「已监听 / 未监听」小字，8 个 chip 就是 8 行重复信息。
    Box(
        modifier = modifier
            .height(38.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (selected) MiuixPrimary else TextSecondary.copy(alpha = 0.07f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = name,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            color = if (selected) {
                MaterialTheme.colorScheme.onPrimary
            } else {
                MaterialTheme.colorScheme.onSurface
            },
        )
    }
}

/**
 * 全自动自己的按钮，不与半自动的 IjiPrimaryButton 混用。
 *
 * primary=false 走「浅底 + 主色文字」：同一个位置承担开启与关闭两种语义，
 * 关闭不需要抢眼，但必须可发现，所以保留尺寸只降权重。
 */
@Composable
private fun ChipButton(text: String, onClick: () -> Unit, primary: Boolean = true) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(42.dp)
            .clip(RoundedCornerShape(14.dp))
            .background(if (primary) MiuixPrimary else MiuixPrimary.copy(alpha = 0.10f))
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = if (primary) MaterialTheme.colorScheme.onPrimary else MiuixPrimary,
        )
    }
}

/** 最近记录的时间：今天只给时分，跨天补月日 */
private fun recentTime(at: Long): String {
    val now = Calendar.getInstance()
    val then = Calendar.getInstance().apply { timeInMillis = at }
    val sameDay = now.get(Calendar.YEAR) == then.get(Calendar.YEAR) &&
        now.get(Calendar.DAY_OF_YEAR) == then.get(Calendar.DAY_OF_YEAR)
    return SimpleDateFormat(
        if (sameDay) "HH:mm" else "MM-dd HH:mm",
        Locale.getDefault(),
    ).format(Date(at))
}

/** 明细里的完整时间：列表只给时分，展开后要能对上诊断日志 */
private fun recentFullTime(at: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(Date(at))
