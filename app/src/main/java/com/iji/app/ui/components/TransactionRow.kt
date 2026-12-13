package com.iji.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import com.iji.app.ui.theme.Radius
import com.iji.app.data.model.Transaction
import com.iji.app.data.model.netCents
import com.iji.app.data.model.TransactionType
import com.iji.app.data.repository.CategoryCatalog
import com.iji.app.ui.theme.ExpenseAmount
import com.iji.app.ui.theme.DiscountGold
import com.iji.app.ui.theme.IjiIconSize
import com.iji.app.ui.theme.IncomeGreen
import com.iji.app.ui.theme.MiuixPrimary
import com.iji.app.ui.theme.TextSecondary
import java.time.LocalDate

/**
 * 共享账单行：圆形分类图标 + 一级/二级分类 + 时间/备注/标签 + 右侧金额（按类型带符号与配色）。
 * HomeScreen（外层包滑动/多选）与 CalendarScreen / AccountDetailScreen 共用，消除列表项重复渲染。
 *
 * - [leadingContent]：可选前置内容（如多选勾选框），由调用方控制。
 * - [subtitle]：副标题覆盖文本（CalendarScreen 传"账户"、AccountDetailScreen 传"分类"时启用）；
 *   为空时由本组件根据 [Transaction] 自动渲染「时间 · 备注 · 彩色标签」。
 * - [showAccountUnderAmount]：是否在金额下方显示账户（HomeScreen 需要，其余页不需要）。
 * - [amountOverrideCents]：覆盖右侧显示金额（组合付款在账户详情页只显示本账户分担额）。
 * - 若 [Transaction.excludeFromStats] 为 true，整体做弱化并标注「不计入」徽标，与正常账单区分。
 */
@Composable
fun TransactionRow(
    tx: Transaction,
    modifier: Modifier = Modifier,
    leadingContent: @Composable (() -> Unit)? = null,
    subtitle: String = "",
    /**
     * 分类标题的字重。默认 Medium（Nexio 列表行标题口径）；需要更重的页面开放成参数。
     * **只影响分类标题**，不影响金额、副行、标签胶囊。
     */
    titleFontWeight: FontWeight = FontWeight.Medium,
    showAccountUnderAmount: Boolean = false,
    amountOverrideCents: Long? = null,
    /**
     * 点附件缩略图的回调（参数是第几张）；**传了才渲染缩略图条**。
     *
     * 附件此前只能写不能看：记一笔里能加图，列表里却完全不显示，
     * 于是"我到底传没传这张票"只能再进一次编辑面板确认。
     * 默认 null 是为了不影响多选、搜索结果等不关心附件的调用点。
     */
    onOpenAttachments: ((Int) -> Unit)? = null,
) {
    val category = CategoryCatalog.of(tx.categoryId)
    val parent = category.parentId?.let { CategoryCatalog.of(it) }
    val mainName = category.name
    val subName = parent?.name // 一级分类名（无父级则为 null）
    val excluded = tx.excludeFromStats

    // 时间：仅持久化到「日期」（时分未落库），按今天/昨天/年内/跨年分级展示
    val today = LocalDate.now()
    val timeStr = when {
        tx.date == today -> "今天"
        tx.date == today.minusDays(1) -> "昨天"
        tx.date.year == today.year -> "${tx.date.monthValue}月${tx.date.dayOfMonth}日"
        else -> "${tx.date.year}年${tx.date.monthValue}月${tx.date.dayOfMonth}日"
    }

    Row(
        // 紧凑化：上下内边距 14 → 8dp（分组卡内行与行还靠分割线相连，视觉密度参照目标样式）
        modifier = modifier.padding(horizontal = 14.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leadingContent?.invoke()
        if (leadingContent != null) Spacer(Modifier.width(12.dp))

        CategoryIconImage(
            name = category.name,
            color = Color(category.color),
            size = IjiIconSize.BillRow,
            // 传 id：用户改过名的图标也能按 id 找到（改名不再丢图标）
            categoryId = category.id,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            // 标题：有父级时合并为「一级-二级」；状态角标顶对齐挂在标题右上角（见 [billBadge]）
            Row(verticalAlignment = Alignment.Top) {
                Text(
                    if (subName != null) "$subName-$mainName" else mainName,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = titleFontWeight,
                    color = if (excluded) TextSecondary else MaterialTheme.colorScheme.onSurface,
                )
                if (excluded) billBadge("不计入", MiuixPrimary, bgAlpha = 0.12f)
                if (tx.reimburse) billBadge("报销", IncomeGreen)
                if (tx.discountCents > 0L) billBadge("惠" + formatMoney(tx.discountCents), DiscountGold, bgAlpha = 0.16f)
                // 转账手续费：额外扣的钱单独立标，不标会被当成转多了（手续费扣转出账户）
                if (tx.type == TransactionType.TRANSFER && tx.feeCents > 0L) {
                    billBadge("费" + formatMoney(tx.feeCents), MiuixPrimary, bgAlpha = 0.12f)
                }
                // 负数支出 = 退款/红字冲销：不标会被当成记错账
                if (tx.type == TransactionType.EXPENSE && tx.amountCents < 0L) billBadge("退款", IncomeGreen)
                if (tx.type == TransactionType.EXPENSE && tx.refundedCents > 0L) {
                    billBadge("退" + formatMoney(tx.refundedCents), IncomeGreen)
                }
                // 半填转账（只有一侧账户）无法联动余额；两侧都空是合法状态，不标
                if (tx.type == TransactionType.TRANSFER &&
                    (tx.account.isBlank() != tx.transferToAccount.isBlank())
                ) {
                    billBadge("待补全", MaterialTheme.colorScheme.onSurface)
                }
            }
            Spacer(Modifier.height(2.dp))
            // 副行：调用方覆盖 / 否则 时间 · 备注 · #标签
            if (subtitle.isNotBlank()) {
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            } else {
                // 副行只保留「时间 备注」，用一个空格分开，不用间隔点（用户要求）；标签移到下方胶囊行
                Text(
                    buildAnnotatedString {
                        append(timeStr)
                        if (tx.note.isNotBlank()) {
                            append(" ")
                            append(tx.note)
                        }
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
            // 标签胶囊行：浅灰底、小圆角；放在 if/else **外面**，三处列表样式统一
            val pills = buildList {
                tx.tags.forEach { add("#$it") }
            }
            if (pills.isNotEmpty()) {
                Spacer(Modifier.height(4.dp))
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    pills.forEach { pill ->
                        Text(
                            pill,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            maxLines = 1,
                            modifier = Modifier
                                .clip(RoundedCornerShape(Radius.dot))
                                .background(MaterialTheme.colorScheme.surfaceVariant)
                                .padding(horizontal = 8.dp, vertical = 2.dp),
                        )
                    }
                }
            }
            // 附件缩略图：有图才占位，进可点开看大图（由调用方提供查看器）
            if (onOpenAttachments != null) {
                AttachmentThumbs(attachments = tx.attachments, onOpen = onOpenAttachments)
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            // 组合付款在「账户详情页」只该显示该账户分担的那一份，否则整额重复显示
            val shownCents = amountOverrideCents ?: tx.amountCents
            // 退款划线 + 净额是**整单**口径；账户详情页的份额覆盖没有单账户的退款分摊，不套用
            val refundShown = tx.type == TransactionType.EXPENSE &&
                tx.refundedCents > 0L && amountOverrideCents == null
            val displayCents = if (refundShown) tx.netCents else shownCents
            val amountColor = when (tx.type) {
                // 全局约定：消费红 / 收入绿；配色跟资金流向翻转——
                // 负数支出=退款（钱收回来→绿）、负数收入=红字冲正（钱出去→红），与 formatSignedMoney 一致
                TransactionType.EXPENSE -> if (displayCents < 0) IncomeGreen else ExpenseAmount
                TransactionType.INCOME -> if (displayCents < 0) ExpenseAmount else IncomeGreen
                TransactionType.TRANSFER -> TextSecondary
            }.let { if (excluded) TextSecondary else it }
            // 有优惠/退款：同一行「划线原价（小、灰） + 实付/净额（大、彩色）」
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (tx.discountCents > 0L) {
                    Text(
                        formatMoney(shownCents + tx.discountCents),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        textDecoration = TextDecoration.LineThrough,
                    )
                    Spacer(Modifier.width(6.dp))
                }
                if (refundShown) {
                    Text(
                        formatMoney(shownCents),
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        textDecoration = TextDecoration.LineThrough,
                    )
                    Spacer(Modifier.width(6.dp))
                }
                Text(
                    // 统一带符号格式化，别处再拼 "-" 会把负数输出成 `--¥25.00`
                    formatSignedMoney(tx.type, displayCents),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                    color = amountColor,
                )
            }
            if (showAccountUnderAmount && tx.account.isNotBlank()) {
                Spacer(Modifier.height(2.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    AccountIconImage(iconKey = tx.account, size = IjiIconSize.Inline)
                    Spacer(Modifier.width(4.dp))
                    Text(
                        // 组合付款：列出各账户分担额，而不是只显示首选账户
                        if (tx.splits.size > 1) {
                            tx.splits.joinToString(" + ") { split ->
                                "${split.account} ${formatMoney(split.amountCents)}"
                            }
                        } else {
                            tx.account
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            if (tx.attachments.isNotEmpty()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    "📎 ${tx.attachments.size}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
        }
    }
}

/** 状态角标：小一号、顶对齐挂在标题右上角，不与标题抢视觉权重；各标识共用一套尺寸 */
@Composable
private fun billBadge(text: String, color: Color, bgAlpha: Float = 0.14f) {
    Spacer(Modifier.width(4.dp))
    Box(
        modifier = Modifier
            .padding(top = 2.dp)
            .clip(RoundedCornerShape(50))
            .background(color.copy(alpha = bgAlpha))
            .padding(horizontal = 4.dp, vertical = 1.dp),
    ) {
        Text(
            text,
            style = MaterialTheme.typography.labelSmall,
            color = color,
        )
    }
}
