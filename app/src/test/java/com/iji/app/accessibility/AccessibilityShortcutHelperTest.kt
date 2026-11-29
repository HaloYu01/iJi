package com.iji.app.accessibility

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 一键授权里可纯 JVM 验证的部分：服务列表追加 / 摘除。
 * 真正写 `Settings.Secure` 的 suspend 函数需要 Shizuku + 真机，留待设备接入后走查。
 */
class AccessibilityShortcutHelperTest {

    private val mine =
        "com.haloyu.iji/com.google.android.accessibility.selecttospeak.SelectToSpeakService"
    private val other = "com.other/.SomeService"

    @Test
    fun appendServiceKeepsOtherServicesAndDoesNotDuplicate() {
        val once = AccessibilityShortcutHelper.appendService(other, mine)
        assertEquals("$other:$mine", once)
        assertEquals(once, AccessibilityShortcutHelper.appendService(once, mine))
    }

    @Test
    fun appendServiceHandlesEmptyAndNull() {
        assertEquals(mine, AccessibilityShortcutHelper.appendService(null, mine))
        assertEquals(mine, AccessibilityShortcutHelper.appendService("", mine))
    }

    @Test
    fun removeServiceOnlyRemovesOurs() {
        assertEquals(
            other,
            AccessibilityShortcutHelper.removeService("$other:$mine", mine),
        )
        assertEquals("", AccessibilityShortcutHelper.removeService(mine, mine))
        assertEquals("", AccessibilityShortcutHelper.removeService(null, mine))
    }
}
