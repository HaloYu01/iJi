package com.iji.app.ui.calendar

import android.icu.util.Calendar
import android.icu.util.ChineseCalendar
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.ZoneId
import java.util.Date

/**
 * 日历格副标签：节日优先，无节日回退农历日名（初一/十五/廿二）。
 *
 * 农历换算直接走系统 ICU 的 ChineseCalendar（API 24+，数据随系统更新），
 * 不自维护 1900-2100 大表——那张表无法在编译期验证，错了还全错。
 */
internal object LunarLabels {

    private val DAY_NAMES = arrayOf(
        "初一", "初二", "初三", "初四", "初五", "初六", "初七", "初八", "初九", "初十",
        "十一", "十二", "十三", "十四", "十五", "十六", "十七", "十八", "十九", "二十",
        "廿一", "廿二", "廿三", "廿四", "廿五", "廿六", "廿七", "廿八", "廿九", "三十",
    )

    /** key = 月*100 + 日 */
    private val SOLAR_FESTIVALS = mapOf(
        101 to "元旦", 214 to "情人节", 308 to "妇女节", 312 to "植树节",
        501 to "劳动节", 504 to "青年节", 601 to "儿童节", 701 to "建党节",
        801 to "建军节", 910 to "教师节", 1001 to "国庆节", 1225 to "圣诞节",
    )

    /** key = 农历月(0 起，正月=0)*100 + 日；闰月一律不算 */
    private val LUNAR_FESTIVALS = mapOf(
        1 to "春节", 15 to "元宵节", 505 to "端午节", 707 to "七夕",
        715 to "中元节", 815 to "中秋节", 909 to "重阳节", 1208 to "腊八节",
    )

    // 翻页起手要当场组合相邻月整页，settle 后数据到达还会全页重组；现算每次要新建
    // 最多 2 个 ICU ChineseCalendar（除夕探测 + 日名），缓存后同一日期只付一次。
    // 可翻范围 ±50 年，LRU 兜底防翻完全部月份后常驻。
    private const val LABEL_CACHE_MAX = 4096
    private val subLabelCache = object : LinkedHashMap<LocalDate, String>(64, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<LocalDate, String>): Boolean =
            size > LABEL_CACHE_MAX
    }

    /** 格子副标签：节日（公历固定 / 推算 / 农历）优先，否则农历日名 */
    fun subLabel(date: LocalDate): String = synchronized(subLabelCache) {
        subLabelCache.getOrPut(date) { festival(date) ?: lunarDayName(date) }
    }

    fun festival(date: LocalDate): String? =
        solarFestival(date) ?: lunarFestival(date)

    private fun lunarDayName(date: LocalDate): String {
        val cc = chinese(date)
        return DAY_NAMES[cc.get(Calendar.DAY_OF_MONTH) - 1]
    }

    private fun solarFestival(date: LocalDate): String? {
        SOLAR_FESTIVALS[date.monthValue * 100 + date.dayOfMonth]?.let { return it }
        // 推算型：母亲节 5 月第 2 个周日、父亲节 6 月第 3 个周日、感恩节 11 月第 4 个周四
        val nth = (date.dayOfMonth - 1) / 7 + 1
        return when {
            date.monthValue == 5 && nth == 2 && date.dayOfWeek == DayOfWeek.SUNDAY -> "母亲节"
            date.monthValue == 6 && nth == 3 && date.dayOfWeek == DayOfWeek.SUNDAY -> "父亲节"
            date.monthValue == 11 && nth == 4 && date.dayOfWeek == DayOfWeek.THURSDAY -> "感恩节"
            else -> null
        }
    }

    private fun lunarFestival(date: LocalDate): String? {
        if (isLunarNewYearsEve(date)) return "除夕"
        val cc = chinese(date)
        // 闰月不庆祝固定农历节日（闰五月不算端午）
        if (cc.get(Calendar.IS_LEAP_MONTH) == 1) return null
        return LUNAR_FESTIVALS[cc.get(Calendar.MONTH) * 100 + cc.get(Calendar.DAY_OF_MONTH)]
    }

    /** 除夕 = 次日是正月初一；不查腊月天数，闰腊月也能算对 */
    private fun isLunarNewYearsEve(date: LocalDate): Boolean {
        val next = chinese(date.plusDays(1))
        return next.get(Calendar.IS_LEAP_MONTH) != 1 &&
            next.get(Calendar.MONTH) == 0 && next.get(Calendar.DAY_OF_MONTH) == 1
    }

    private fun chinese(date: LocalDate): ChineseCalendar =
        ChineseCalendar(Date.from(date.atStartOfDay(ZoneId.systemDefault()).toInstant()))
}
