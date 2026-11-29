package com.iji.app.accessibility

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 组合状态机的关键手感：放行 / 到点触发 / 触发后消费 / 提前松开取消 */
class VolumeKeyComboTrackerTest {

    private companion object {
        const val DOWN = 0
        const val UP = 1
        const val CANCEL = 2
        const val KEY_UP = 24
        const val KEY_DOWN = 25
        const val HOLD = 2_000L
    }

    private val tracker = VolumeKeyComboTracker(HOLD)

    @Test
    fun singleKeyNeverTriggersAndPassesThrough() {
        assertEquals(VolumeKeyComboTracker.Decision.PASS, tracker.onKey(DOWN, KEY_UP, 0L))
        assertFalse(tracker.consumeIfDue(tracker.comboStartAt, HOLD))
        assertEquals(VolumeKeyComboTracker.Decision.PASS, tracker.onKey(UP, KEY_UP, HOLD))
    }

    @Test
    fun comboStartsAtSecondKeyDownAndFiresAfterHold() {
        tracker.onKey(DOWN, KEY_UP, 0L)
        tracker.onKey(DOWN, KEY_DOWN, 300L)
        assertEquals(300L, tracker.comboStartAt)
        assertFalse(tracker.consumeIfDue(300L, 300L + HOLD - 1))
        assertTrue(tracker.consumeIfDue(300L, 300L + HOLD))
    }

    @Test
    fun repeatDownsDoNotRestartComboClock() {
        tracker.onKey(DOWN, KEY_UP, 0L)
        tracker.onKey(DOWN, KEY_DOWN, 100L)
        assertEquals(100L, tracker.comboStartAt)
        tracker.onKey(DOWN, KEY_UP, 500L)
        tracker.onKey(DOWN, KEY_DOWN, 900L)
        assertEquals(100L, tracker.comboStartAt)
        assertTrue(tracker.consumeIfDue(100L, 2_100L))
    }

    @Test
    fun releasingOneKeyBeforeHoldCancelsCombo() {
        tracker.onKey(DOWN, KEY_UP, 0L)
        tracker.onKey(DOWN, KEY_DOWN, 100L)
        tracker.onKey(UP, KEY_DOWN, 1_000L)
        assertEquals(0L, tracker.comboStartAt)
        assertFalse(tracker.consumeIfDue(100L, 3_000L))
        // 松开的键重新按回，组合从新时刻重新起算
        tracker.onKey(DOWN, KEY_DOWN, 4_000L)
        assertEquals(4_000L, tracker.comboStartAt)
        assertTrue(tracker.consumeIfDue(4_000L, 4_000L + HOLD))
    }

    @Test
    fun eventsAfterTriggerAreConsumedUntilBothReleased() {
        tracker.onKey(DOWN, KEY_UP, 0L)
        tracker.onKey(DOWN, KEY_DOWN, 0L)
        assertTrue(tracker.consumeIfDue(tracker.comboStartAt, HOLD))
        assertEquals(VolumeKeyComboTracker.Decision.CONSUME, tracker.onKey(DOWN, KEY_UP, HOLD + 100))
        assertEquals(VolumeKeyComboTracker.Decision.CONSUME, tracker.onKey(UP, KEY_DOWN, HOLD + 150))
        assertEquals(VolumeKeyComboTracker.Decision.CONSUME, tracker.onKey(UP, KEY_UP, HOLD + 200))
        // 双手都松开后复位，后续事件恢复放行
        assertEquals(VolumeKeyComboTracker.Decision.PASS, tracker.onKey(DOWN, KEY_UP, HOLD + 300))
    }

    @Test
    fun cancelResetsEverything() {
        tracker.onKey(DOWN, KEY_UP, 0L)
        tracker.onKey(DOWN, KEY_DOWN, 0L)
        tracker.onKey(CANCEL, KEY_UP, 10L)
        assertEquals(0L, tracker.comboStartAt)
        assertFalse(tracker.consumeIfDue(0L, HOLD))
    }
}
