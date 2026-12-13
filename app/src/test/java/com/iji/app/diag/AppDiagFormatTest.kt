package com.iji.app.diag

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * AppDiag 的行格式、裁剪策略与记录元信息解析（纯函数，无 Android 依赖）。
 */
class AppDiagFormatTest {

    @Test
    fun composeLine_hasTimeThenMessage() {
        assertEquals(
            "10:00:00.000 备份写入成功\n",
            AppDiag.composeLine("10:00:00.000", "备份写入成功"),
        )
    }

    @Test
    fun nextFileText_emptyExisting_returnsIncoming() {
        assertEquals("hello\n", AppDiag.nextFileText("", "hello\n", 100))
    }

    @Test
    fun nextFileText_underLimit_appends() {
        val merged = AppDiag.nextFileText("abc", "def", 100)
        assertEquals("abcdef", merged)
    }

    @Test
    fun nextFileText_overLimit_keepsRecentHalf() {
        val existing = "x".repeat(200)
        val merged = AppDiag.nextFileText(existing, "new", 100)
        assertTrue(merged.endsWith("new"))
        assertTrue(merged.length <= 100)
        // 旧文只保留前一半配额（50），加新行后共 53 字符，仍在上限内
        assertEquals(53, merged.length)
    }

    @Test
    fun nextFileText_hugeSingleLine_clampedToLimit() {
        val merged = AppDiag.nextFileText("", "y".repeat(500), 100)
        assertEquals(100, merged.length)
    }

    @Test
    fun eventCountOf_ignoresMetadataLines() {
        val text = """
            # i记 诊断日志
            # 开始：2026-12-13 20:15:03
            # 版本：1.0.6
            20:15:03.412 开始录制

            20:15:10.001 备份写入成功
        """.trimIndent()
        assertEquals(2, AppDiag.eventCountOf(text))
    }

    @Test
    fun endAtOf_parsesFooterStamp() {
        val text = """
            # 开始：2026-12-13 20:15:03
            20:15:10.001 备份写入成功
            # 结束：2026-12-13 20:17:40 · 2 行
        """.trimIndent()
        val parsed = AppDiag.endAtOf(text)
        assertTrue(parsed > 0L)
        assertEquals("2026-12-13 20:17:40", java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss").format(
            java.time.Instant.ofEpochMilli(parsed).atZone(java.time.ZoneId.systemDefault()),
        ))
    }

    @Test
    fun endAtOf_returnsZeroWhenNoFooter() {
        assertEquals(0L, AppDiag.endAtOf("# 开始：2026-12-13 20:15:03\n20:15:10.001 备份写入成功\n"))
    }

    @Test
    fun formatCrashReport_containsEnvironmentAndStack() {
        val report = AppDiag.formatCrashReport(
            time = "2026-12-13 10:00:00",
            version = "1.0.6",
            device = "Xiaomi 15",
            android = "16（API 36）",
            thread = "main",
            stackTrace = "java.lang.IllegalStateException: test\n\tat com.iji.app.Test.run(Test.kt:1)",
        )
        assertTrue(report.contains("未捕获崩溃 2026-12-13 10:00:00"))
        assertTrue(report.contains("应用版本：1.0.6"))
        assertTrue(report.contains("设备：Xiaomi 15"))
        assertTrue(report.contains("系统：16（API 36）"))
        assertTrue(report.contains("线程：main"))
        assertTrue(report.contains("IllegalStateException: test"))
        assertTrue(report.endsWith("===== 崩溃记录结束 =====\n"))
    }

    @Test
    fun crashCountOf_countsReportHeaders() {
        val text = """
            ===== 未捕获崩溃 2026-12-13 10:00:00 =====
            应用版本：1.0.6
            ===== 未捕获崩溃 2026-12-13 11:00:00 =====
            应用版本：1.0.6
            ===== 崩溃记录结束 =====
        """.trimIndent()
        assertEquals(2, AppDiag.crashCountOf(text))
        assertEquals(0, AppDiag.crashCountOf("普通文本，没有崩溃"))
    }

    @Test
    fun lastCrashAtOf_parsesLatestHeader() {
        val text = """
            ===== 未捕获崩溃 2026-12-13 10:00:00 =====
            应用版本：1.0.6
            ===== 未捕获崩溃 2026-12-13 11:30:05 =====
            应用版本：1.0.6
            ===== 崩溃记录结束 =====
        """.trimIndent()
        val parsed = AppDiag.lastCrashAtOf(text)
        assertTrue(parsed > 0L)
        assertEquals(
            "2026-12-13 11:30:05",
            java.time.format.DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss")
                .format(java.time.Instant.ofEpochMilli(parsed).atZone(java.time.ZoneId.systemDefault())),
        )
        assertEquals(0L, AppDiag.lastCrashAtOf("没有任何崩溃"))
    }
}
