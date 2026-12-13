package com.iji.app.data.model

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 报销口径一致性（v30 起：布尔标记由核销状态推导，双字段不再各自为政）。
 *
 * 锁定三件事：
 * 1. [ReimburseState.label] 文案 —— 记一笔 / 账单详情 / 核销页共用一份，改文案必须同步预期；
 * 2. [legacyReimburseBackfill] 回填规则 —— 与 `MIGRATION_29_30` 的 SQL 同源：
 *    只回填「标记了报销但状态 NONE」的幽灵行（首页筛得到、核销页看不见），
 *    借入 / 借出行（状态已有值）不动，普通行不动；
 * 3. [ReimburseState.isOpen] —— 首页「报销」角标与核销页「待收回」必须同口径。
 */
class ReimburseConsistencyTest {

    // ── label：一处定义，三处共用 ──

    @Test
    fun label_coversAllStates() {
        assertEquals("不涉及", ReimburseState.NONE.label)
        assertEquals("待处理", ReimburseState.PENDING.label)
        assertEquals("待确认", ReimburseState.PENDING_CONFIRM.label)
        assertEquals("已结清", ReimburseState.SETTLED.label)
    }

    // ── legacyReimburseBackfill：与 MIGRATION_29_30 的 SQL 同一条规则 ──

    @Test
    fun backfill_ghostBillMarkedButNeverStateful_becomesPending() {
        // 旧详情页开关只写布尔产生的「幽灵报销」，统一按待处理回填进核销页
        assertEquals(ReimburseState.PENDING, legacyReimburseBackfill(reimburse = true, state = ReimburseState.NONE))
    }

    @Test
    fun backfill_statefulAndPlainRowsAreUntouched() {
        // 状态已有值的行（含借入 / 借出，状态归借贷状态机管）与普通行都不回填
        assertNull(legacyReimburseBackfill(reimburse = true, state = ReimburseState.PENDING))
        assertNull(legacyReimburseBackfill(reimburse = false, state = ReimburseState.SETTLED))
        assertNull(legacyReimburseBackfill(reimburse = false, state = ReimburseState.PENDING_CONFIRM))
        assertNull(legacyReimburseBackfill(reimburse = false, state = ReimburseState.NONE))
    }

    // ── isOpen：角标与核销页「待收回」同口径 ──

    @Test
    fun isOpen_coversPendingAndConfirmingOnly() {
        assertFalse(ReimburseState.NONE.isOpen)
        assertTrue(ReimburseState.PENDING.isOpen)
        assertTrue(ReimburseState.PENDING_CONFIRM.isOpen)
        assertFalse(ReimburseState.SETTLED.isOpen)
    }
}
