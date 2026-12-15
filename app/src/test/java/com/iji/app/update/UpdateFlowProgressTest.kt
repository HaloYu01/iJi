package com.iji.app.update

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 下载进度推送步进的纯逻辑单测。
 *
 * 回归锚点：服务器不回 Content-Length（透明 gzip / chunked）时 total 为 -1，
 * 旧实现 percent 恒为 -1 与初始值相等，进度状态一次都不推，UI 永远停在 0%。
 * 修复后必须退回更新源声明的 size，或者按 256KB 步进，两者都未知也不许卡死。
 */
class UpdateFlowProgressTest {

    // ── 锚定总量 ──

    @Test
    fun knownTotal_prefersContentLength() {
        assertEquals(20_000_000L, UpdateFlow.knownTotalOf(contentLength = 20_000_000L, declared = 19_999_999L))
    }

    @Test
    fun knownTotal_fallsBackToDeclaredSizeWhenContentLengthMissing() {
        // 透明 gzip / chunked 响应拿不到 Content-Length，退回更新源声明的 size
        assertEquals(20_000_000L, UpdateFlow.knownTotalOf(contentLength = -1L, declared = 20_000_000L))
    }

    @Test
    fun knownTotal_unknownWhenBothMissing() {
        assertEquals(-1L, UpdateFlow.knownTotalOf(contentLength = -1L, declared = null))
        assertEquals(-1L, UpdateFlow.knownTotalOf(contentLength = -1L, declared = 0L))
    }

    // ── 推送步进 ──

    @Test
    fun progress_stepAdvancesWithPercentWhenTotalKnown() {
        val total = 100L
        assertEquals(0L, UpdateFlow.progressStep(received = 0L, total = total))
        assertEquals(50L, UpdateFlow.progressStep(received = 50L, total = total))
        assertEquals(100L, UpdateFlow.progressStep(received = 100L, total = total))
    }

    @Test
    fun progress_stepAdvancesByBytesWhenTotalUnknown() {
        // 旧 bug 场景：total=-1 时步进必须随字节数前进，而不是恒定值导致永不推送
        assertEquals(0L, UpdateFlow.progressStep(received = 0L, total = -1L))
        assertEquals(1L, UpdateFlow.progressStep(received = 256 * 1024L, total = -1L))
        assertEquals(3L, UpdateFlow.progressStep(received = 3 * 256 * 1024L + 1L, total = -1L))
    }

    @Test
    fun progress_stepStaysConstantBetweenByteBoundaries() {
        // 同一 256KB 区间内步进不变（不会重复推送）
        assertEquals(
            UpdateFlow.progressStep(received = 256 * 1024L, total = -1L),
            UpdateFlow.progressStep(received = 256 * 1024L + 255L * 1024L, total = -1L),
        )
    }
}
