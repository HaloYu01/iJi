package com.iji.app.data.model

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate
import java.time.YearMonth

/** 口径月（月开始日）运算的唯一出处 [MonthStart] 的行为基线 */
class MonthStartTest {

    @Test
    fun naturalMonthIsDefault() {
        assertEquals(1, MonthStart.DEFAULT)
        // 1 号起算 = 自然月：锚月区间与自然月首尾一致
        val r = MonthStart.range(YearMonth.of(2026, 11), 1)
        assertEquals(LocalDate.of(2026, 11, 1), r.start)
        assertEquals(LocalDate.of(2026, 11, 30), r.endInclusive)
    }

    @Test
    fun anchorOfSplitsMonthAtStartDay() {
        // 6 号起算：1–5 号属上一锚月，6 号起属当月
        assertEquals(YearMonth.of(2026, 10), MonthStart.anchorOf(LocalDate.of(2026, 11, 1), 6))
        assertEquals(YearMonth.of(2026, 10), MonthStart.anchorOf(LocalDate.of(2026, 11, 5), 6))
        assertEquals(YearMonth.of(2026, 11), MonthStart.anchorOf(LocalDate.of(2026, 11, 6), 6))
        assertEquals(YearMonth.of(2026, 11), MonthStart.anchorOf(LocalDate.of(2026, 11, 30), 6))
    }

    @Test
    fun rangeSpansTwoNaturalMonths() {
        val r = MonthStart.range(YearMonth.of(2026, 11), 6)
        assertEquals(LocalDate.of(2026, 11, 6), r.start)
        assertEquals(LocalDate.of(2026, 12, 5), r.endInclusive)
    }

    @Test
    fun endOfMonthBoundary() {
        // 28 号上限：2 月起算也不会越界（终点=下月 27 日）
        val r = MonthStart.range(YearMonth.of(2026, 2), 28)
        assertEquals(LocalDate.of(2026, 2, 28), r.start)
        assertEquals(LocalDate.of(2026, 3, 27), r.endInclusive)
    }

    @Test
    fun supportedRange() {
        assertEquals(true, MonthStart.isSupported(1))
        assertEquals(true, MonthStart.isSupported(28))
        assertEquals(false, MonthStart.isSupported(0))
        assertEquals(false, MonthStart.isSupported(29))
        assertEquals(false, MonthStart.isSupported(31))
    }
}
