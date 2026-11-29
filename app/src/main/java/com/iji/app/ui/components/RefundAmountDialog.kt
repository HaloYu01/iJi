package com.iji.app.ui.components

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.clickable
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.iji.app.data.model.Transaction
import com.iji.app.data.model.netCents
import com.iji.app.ui.theme.IncomeGreen
import com.iji.app.ui.theme.MiuixPrimary
import com.iji.app.ui.theme.TextSecondary
import top.yukonga.miuix.kmp.basic.TextField

/**
 * 退款金额弹窗：把已退金额标注在原支出账单上（退款不单独记一笔）。
 *
 * 预填**还可退**的余额（全额退是主流，部分退改数字即可）；撤销走「撤销退款」（置 0）。
 * 允许超退（净额如实为负），不在此处夹上限。
 */
@Composable
fun RefundAmountDialog(
    tx: Transaction,
    onDismissRequest: () -> Unit,
    /** 确认后的已退合计（分）；调用方负责落库与余额联动 */
    onConfirm: (Long) -> Unit,
) {
    val refundable = (tx.amountCents - tx.refundedCents).coerceAtLeast(0L)
    var input by remember(tx.id, tx.refundedCents) {
        mutableStateOf(if (refundable > 0L) "%.2f".format(refundable / 100.0) else "")
    }
    val parsed = parseRefundYuan(input)
    // 金额非法（解析失败 / 非正数）时禁用确定，而不是点了再报错
    val confirmEnabled = parsed != null && parsed > 0L

    IjiDialog(
        show = true,
        onDismissRequest = onDismissRequest,
        title = "退款",
        confirmText = "标注退款",
        confirmEnabled = confirmEnabled,
        onConfirm = { parsed?.let(onConfirm) },
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Text(
                buildString {
                    append("原金额 ").append(formatMoney(tx.amountCents))
                    if (tx.refundedCents > 0L) {
                        append(" · 已退 ").append(formatMoney(tx.refundedCents))
                    }
                },
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
            Spacer(Modifier.height(10.dp))
            TextField(
                value = input,
                onValueChange = { input = it.take(12) },
                modifier = Modifier.fillMaxWidth(),
                label = "退款金额（元）",
                useLabelAsPlaceholder = true,
                singleLine = true,
            )
            if (tx.refundedCents > 0L) {
                Spacer(Modifier.height(8.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onConfirm(0L) }
                        .padding(vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "撤销退款",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MiuixPrimary,
                        fontWeight = FontWeight.Medium,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        "已退 ${formatMoney(tx.refundedCents)} 将被清零",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            } else {
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "标注后统计按净额计算",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                    Spacer(Modifier.weight(1f))
                    Text(
                        "还可退 ${formatMoney(refundable)}",
                        style = MaterialTheme.typography.bodySmall,
                        color = IncomeGreen,
                    )
                }
            }
        }
    }
}

/** 「元」文本 → 分；空 / 非法返回 null（不经 Double 累加，四舍五入到分） */
private fun parseRefundYuan(raw: String): Long? {
    val s = raw.trim()
    if (s.isEmpty()) return null
    return runCatching {
        java.math.BigDecimal(s).multiply(java.math.BigDecimal(100))
            .setScale(0, java.math.RoundingMode.HALF_UP)
            .toLong()
    }.getOrNull()
}
