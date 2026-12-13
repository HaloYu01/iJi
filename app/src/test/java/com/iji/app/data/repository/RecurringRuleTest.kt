package com.iji.app.data.repository

import com.iji.app.data.model.RecurrenceFreq
import com.iji.app.data.model.RecurringRule
import com.iji.app.data.model.TransactionType
import com.iji.app.data.model.advance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import java.time.LocalDate

/**
 * 周期规则纯逻辑单测：
 * - [advance] 的顺延口径（编辑页改频率联动与到期引擎共用，月末/年末截断不能漂移）；
 * - [RecurringRuleRepository] 无 dao 时的内存回退语义（Compose 预览路径）。
 */
class RecurringRuleTest {

    // ── 频率顺延 ──

    @Test
    fun advance_daily_weekly_addsDays() {
        val d = LocalDate.of(2026, 12, 1)
        assertEquals(LocalDate.of(2026, 12, 2), RecurrenceFreq.DAILY.advance(d))
        assertEquals(LocalDate.of(2026, 12, 8), RecurrenceFreq.WEEKLY.advance(d))
    }

    @Test
    fun advance_monthly_clampsToEndOfMonth() {
        // 1月31日 + 1 个月 = 2月28日（非闰年截断），再 +1 个月 = 3月28日（截断不回弹）
        assertEquals(LocalDate.of(2026, 2, 28), RecurrenceFreq.MONTHLY.advance(LocalDate.of(2026, 1, 31)))
        assertEquals(LocalDate.of(2026, 3, 28), RecurrenceFreq.MONTHLY.advance(LocalDate.of(2026, 2, 28)))
    }

    @Test
    fun advance_yearly_handlesLeapYear() {
        // 2024 闰年 2月29日 → 2025 年落 2月28日
        assertEquals(LocalDate.of(2025, 2, 28), RecurrenceFreq.YEARLY.advance(LocalDate.of(2024, 2, 29)))
    }

    // ── 内存回退仓库 ──

    private fun rule(id: Long = 0L) = RecurringRule(
        type = TransactionType.EXPENSE,
        categoryId = "food",
        amountCents = 1000L,
        account = "微信",
        toAccount = "",
        tags = listOf("固定"),
        freq = RecurrenceFreq.MONTHLY,
        nextRunDate = LocalDate.of(2026, 12, 1),
    ).let { if (id != 0L) it.copy(id = id) else it }

    @Test
    fun memoryRepo_addReturnsUniqueId_andUpdateKeepsFields() {
        val repo = RecurringRuleRepository(null)
        runBlocking {
            val id = repo.add(rule())
            assertTrue(id != 0L)
            repo.update(
                rule(id).copy(
                    toAccount = "银行卡",
                    tags = listOf("固定", "转账"),
                    excludeFromStats = true,
                    excludeFromBudget = true,
                ),
            )
            val stored = repo.rules.first().single()
            assertEquals("银行卡", stored.toAccount)
            assertEquals(listOf("固定", "转账"), stored.tags)
            assertTrue(stored.excludeFromStats)
            assertTrue(stored.excludeFromBudget)
        }
    }

    @Test
    fun memoryRepo_deleteRemovesRule() {
        val repo = RecurringRuleRepository(null)
        runBlocking {
            val id = repo.add(rule())
            repo.delete(rule(id))
            assertTrue(repo.rules.first().isEmpty())
        }
    }

    @Test
    fun transferRule_holdsBothAccounts() {
        val r = rule(id = 7L).copy(
            type = TransactionType.TRANSFER,
            categoryId = "transfer",
            account = "微信",
            toAccount = "银行卡",
        )
        assertEquals("银行卡", r.toAccount)
        assertFalse(r.toAccount == r.account)
    }
}
