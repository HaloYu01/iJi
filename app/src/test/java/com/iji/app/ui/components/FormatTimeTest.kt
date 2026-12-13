package com.iji.app.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

/** 小时制统一出口 [formatTime] / [formatHourLabel] 的行为基线 */
class FormatTimeTest {

    @Test
    fun unsetMinuteReturnsEmpty() {
        // -1 = 只记到天，两种制式都返回空串
        assertEquals("", formatTime(-1, true))
        assertEquals("", formatTime(-1, false))
    }

    @Test
    fun twentyFourHourFormat() {
        assertEquals("00:00", formatTime(0, true))
        assertEquals("09:05", formatTime(9 * 60 + 5, true))
        assertEquals("13:03", formatTime(13 * 60 + 3, true))
        assertEquals("23:59", formatTime(23 * 60 + 59, true))
    }

    @Test
    fun twelveHourFormat() {
        assertEquals("上午12:00", formatTime(0, false))
        assertEquals("上午9:05", formatTime(9 * 60 + 5, false))
        assertEquals("下午1:03", formatTime(13 * 60 + 3, false))
        assertEquals("下午12:00", formatTime(12 * 60, false))
        assertEquals("下午11:59", formatTime(23 * 60 + 59, false))
    }

    @Test
    fun hourLabelMatches() {
        assertEquals("09", formatHourLabel(9, true))
        assertEquals("00", formatHourLabel(0, true))
        assertEquals("上午12", formatHourLabel(0, false))
        assertEquals("上午9", formatHourLabel(9, false))
        assertEquals("下午12", formatHourLabel(12, false))
        assertEquals("下午11", formatHourLabel(23, false))
    }
}
