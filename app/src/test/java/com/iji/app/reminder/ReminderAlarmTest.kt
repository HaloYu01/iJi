package com.iji.app.reminder

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * 提醒闹钟的下一次触发时刻（纯函数，无 Android 依赖）。
 */
class ReminderAlarmTest {

    private fun millisOf(dateTime: LocalDateTime): Long =
        dateTime.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()

    @Test
    fun nextTriggerAt_laterToday_keepsToday() {
        val now = LocalDateTime.of(2026, 12, 13, 20, 30)
        assertEquals(
            millisOf(LocalDateTime.of(2026, 12, 13, 21, 0)),
            ReminderAlarm.nextTriggerAt(21, 0, now),
        )
    }

    @Test
    fun nextTriggerAt_alreadyPassed_rollsToTomorrow() {
        val now = LocalDateTime.of(2026, 12, 13, 21, 30)
        assertEquals(
            millisOf(LocalDateTime.of(2026, 12, 14, 21, 0)),
            ReminderAlarm.nextTriggerAt(21, 0, now),
        )
    }

    @Test
    fun nextTriggerAt_atExactMoment_rollsToTomorrow() {
        // 恰好等于提醒时刻时不能立刻再响一次，算到明天
        val now = LocalDateTime.of(2026, 12, 13, 21, 0, 0)
        assertEquals(
            millisOf(LocalDateTime.of(2026, 12, 14, 21, 0)),
            ReminderAlarm.nextTriggerAt(21, 0, now),
        )
    }

    @Test
    fun nextTriggerAt_outOfRangeHourIsClamped() {
        val now = LocalDateTime.of(2026, 12, 13, 10, 0)
        assertEquals(
            millisOf(LocalDateTime.of(2026, 12, 13, 23, 59)),
            ReminderAlarm.nextTriggerAt(25, 61, now),
        )
    }
}
