package com.iji.app.data.model

import java.time.LocalDate
import java.time.YearMonth

/**
 * 月开始日的取值与「口径月」运算唯一出处：首页月查询、统计月维度、预算月周期、按月删除共用，
 * 避免各处硬编码 1 号。startDay=1（默认）时口径月退化为自然月，所有公式自然兼容旧数据。
 *
 * 语义：startDay=6 表示每月 6 号开启新月，即「锚月 M」的账期 =
 * M月6日 .. (M+1)月5日。锚月用 [YearMonth] 表示，翻月就是锚 ±1 个月；
 * 落盘键 `month_start_day` 读写见 SettingsRepository / 偏好设置页。
 */
object MonthStart {
    const val DEFAULT = 1

    /** 上限 28：任何月份都必然存在该日，区间端点无需钳制到月末 */
    fun isSupported(startDay: Int): Boolean = startDay in 1..28

    /** [date] 所在口径月的锚月（如 startDay=6 时，12月1日 → 11月） */
    fun anchorOf(date: LocalDate, startDay: Int): YearMonth {
        val m = YearMonth.from(date)
        return if (date.dayOfMonth >= startDay) m else m.minusMonths(1)
    }

    /** 锚月 [month] 的账期起点（startDay=1 时即自然月首） */
    fun startOf(month: YearMonth, startDay: Int): LocalDate = month.atDay(startDay)

    /** 锚月 [month] 的账期终点（下一锚月起点的前一天，startDay=1 时即自然月末） */
    fun endOf(month: YearMonth, startDay: Int): LocalDate =
        month.plusMonths(1).atDay(startDay).minusDays(1)

    /** 锚月 [month] 的完整账期区间 */
    fun range(month: YearMonth, startDay: Int): ClosedRange<LocalDate> =
        startOf(month, startDay)..endOf(month, startDay)
}
