package com.iji.app.data.repository

import com.iji.app.data.model.PaymentSplit
import com.iji.app.data.model.Transaction
import com.iji.app.data.model.TransactionType
import com.iji.app.data.model.netCents
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

/**
 * 退款挂单模型（v26 起：退款不再单独记账，已退金额直接标注在原支出账单上）。
 *
 * 锁定两件事：
 * 1. [netCents] 的口径 —— 统计/预算/报销全按它聚合，非支出类型必须恒等于 amountCents；
 * 2. [balanceDeltas] 的余额联动 —— 支出按净额影响账户，组合付款时退款退回首选账户。
 */
class RefundNetAmountTest {

    private fun expense(amount: Long, refunded: Long = 0L) = Transaction(
        id = 1L, type = TransactionType.EXPENSE, categoryId = "food",
        amountCents = amount, note = "", account = "微信",
        tags = emptyList(), date = LocalDate.parse("2026-11-29"),
        refundedCents = refunded,
    )

    // ── netCents ──

    @Test
    fun netCents_expenseSubtractsRefund() {
        assertEquals(7000L, expense(10_000, refunded = 3_000).netCents)
    }

    @Test
    fun netCents_fullRefundIsZero_andOverRefundIsNegative() {
        assertEquals(0L, expense(10_000, refunded = 10_000).netCents)
        // 超退如实呈现：净额为负（比红字冲销更少见，但语义一致）
        assertEquals(-500L, expense(10_000, refunded = 10_500).netCents)
    }

    @Test
    fun netCents_incomeAndTransferIgnoreRefunded() {
        // 防御口径：refundedCents 只应出现在支出上；万一误带值也不许污染收入/转账
        val income = Transaction(
            id = 2L, type = TransactionType.INCOME, categoryId = "salary",
            amountCents = 5_000, note = "", account = "现金",
            tags = emptyList(), date = LocalDate.parse("2026-11-29"),
            refundedCents = 1_000,
        )
        val transfer = income.copy(type = TransactionType.TRANSFER, categoryId = "transfer")
        assertEquals(5_000L, income.netCents)
        assertEquals(5_000L, transfer.netCents)
    }

    // ── balanceDeltas：单账户 ──

    @Test
    fun balanceDeltas_expenseWithRefundDeductsNet() {
        val deltas = balanceDeltas(
            account = "微信", type = TransactionType.EXPENSE,
            amountCents = 10_000, reverse = false,
            transferToAccount = "", splits = emptyList(),
            refundedCents = 3_000,
        )
        assertEquals(listOf("微信" to -7_000L), deltas)
    }

    @Test
    fun balanceDeltas_expenseRefundReverseRollsBackNet() {
        // 删除/改账回滚：净额取反（少扣的部分也要退回去）
        val deltas = balanceDeltas(
            account = "微信", type = TransactionType.EXPENSE,
            amountCents = 10_000, reverse = true,
            transferToAccount = "", splits = emptyList(),
            refundedCents = 3_000,
        )
        assertEquals(listOf("微信" to 7_000L), deltas)
    }

    @Test
    fun balanceDeltas_zeroRefundKeepsLegacyBehavior() {
        // 无退款标注时必须与旧口径逐分一致（红字冲销的负数支出也走这条路）
        val deltas = balanceDeltas(
            account = "微信", type = TransactionType.EXPENSE,
            amountCents = -2_500, reverse = false,
            transferToAccount = "", splits = emptyList(),
        )
        assertEquals(listOf("微信" to 2_500L), deltas)
    }

    @Test
    fun balanceDeltas_incomeIgnoresRefunded() {
        val deltas = balanceDeltas(
            account = "现金", type = TransactionType.INCOME,
            amountCents = 5_000, reverse = false,
            transferToAccount = "", splits = emptyList(),
            refundedCents = 1_000,
        )
        assertEquals(listOf("现金" to 5_000L), deltas)
    }

    // ── balanceDeltas：组合付款 ──

    @Test
    fun balanceDeltas_splitsDeductFullyAndRefundGoesToPreferredAccount() {
        // 分账 ¥100 = 微信 60 + 银行卡 40，退 ¥25：分账照扣，退款回到首选账户（微信）
        val splits = listOf(PaymentSplit("微信", 6_000), PaymentSplit("银行卡", 4_000))
        val deltas = balanceDeltas(
            account = "微信", type = TransactionType.EXPENSE,
            amountCents = 10_000, reverse = false,
            transferToAccount = "", splits = splits,
            refundedCents = 2_500,
        ).toMap()
        assertEquals(-3_500L, deltas["微信"]) // -6000 + 2500，同账户合并成一条
        assertEquals(-4_000L, deltas["银行卡"])
    }

    @Test
    fun balanceDeltas_splitsWithoutRefundStayUntouched() {
        val splits = listOf(PaymentSplit("微信", 6_000), PaymentSplit("银行卡", 4_000))
        val deltas = balanceDeltas(
            account = "微信", type = TransactionType.EXPENSE,
            amountCents = 10_000, reverse = false,
            transferToAccount = "", splits = splits,
        )
        assertEquals(listOf("微信" to -6_000L, "银行卡" to -4_000L), deltas)
    }
}
