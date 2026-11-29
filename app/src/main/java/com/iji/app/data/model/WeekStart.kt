package com.iji.app.data.model

import java.time.LocalDate

/**
 * 周开始日的取值与周起点运算唯一出处：日历网格、悬浮窗迷你日历、统计周维度、周预算共用，
 * 避免各处硬编码周一。1=周一（ISO，默认）、6=周六、7=周日；落盘键 `week_start_day` 读写见
 * SettingsRepository / 偏好设置页。
 */
object WeekStart {
    const val MONDAY = 1
    const val SATURDAY = 6
    const val SUNDAY = 7

    fun isSupported(startDay: Int): Boolean =
        startDay == MONDAY || startDay == SATURDAY || startDay == SUNDAY

    /** [date] 所在周的起点（起点日返回自身；java.time 周一=1…周日=7） */
    fun startOf(date: LocalDate, startDay: Int): LocalDate =
        date.minusDays(((date.dayOfWeek.value - startDay + 7) % 7).toLong())

    /** 把周一开头的星期标签按起点旋转（起点列放最前）；labels[0] 必须是「一」 */
    fun rotateLabels(labels: List<String>, startDay: Int): List<String> =
        List(labels.size) { labels[(startDay - 1 + it) % labels.size] }
}
