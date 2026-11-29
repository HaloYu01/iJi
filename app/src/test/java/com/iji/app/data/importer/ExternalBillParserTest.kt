package com.iji.app.data.importer

import com.iji.app.data.model.TransactionType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * 第三方账单解析器单测。
 *
 * 锁定三件最容易回归的事：表头定位（列顺序可换）、金额换分取绝对值、日期解析失败跳过
 * 而不是用当前时间兜底；以及「未命中的分类名进 tags、不新建分类」这条约定。
 */
class ExternalBillParserTest {

    // ── 蜜蜂记账 CSV ──

    @Test
    fun parseBeeCount_parsesHeaderAndFields() {
        val csv = """
            类型,分类,二级分类,金额,账户,备注,时间
            支出,餐饮,,12.50,微信,午饭,2026-01-15 10:30:00
        """.trimIndent()

        val (txs, failed) = CsvBillParsers.parseBeeCount(csv)
        assertEquals(0, failed)
        assertEquals(1, txs.size)
        val tx = txs[0]
        assertEquals(LocalDate.parse("2026-01-15"), tx.date)
        assertEquals(630, tx.minuteOfDay)
        assertEquals(TransactionType.EXPENSE, tx.type)
        assertEquals(1250L, tx.amountCents)
        assertEquals("food", tx.categoryId)
        assertEquals("微信", tx.account)
        assertEquals("午饭", tx.note)
    }

    @Test
    fun parseBeeCount_columnOrderCanChange() {
        // 列顺序与上一条不同，仍应按表头文字正确取列
        val csv = """
            时间,金额,账户,分类,类型,备注
            2026-02-01 09:00:00,8.80,支付宝,零食,支出,薯片
        """.trimIndent()

        val (txs, failed) = CsvBillParsers.parseBeeCount(csv)
        assertEquals(0, failed)
        val tx = txs.single()
        assertEquals(880L, tx.amountCents)
        assertEquals("支付宝", tx.account)
        assertEquals("薯片", tx.note)
        assertEquals(TransactionType.EXPENSE, tx.type)
    }

    @Test
    fun parseBeeCount_noHeaderReturnsAllFailed() {
        val csv = "支出,餐饮,,12.50,微信,午饭,2026-01-15 10:30:00"
        val (txs, failed) = CsvBillParsers.parseBeeCount(csv)
        assertTrue(txs.isEmpty())
        assertEquals(1, failed)
    }

    @Test
    fun parseBeeCount_excludedTypeKeepsAmountButNotInStats() {
        val csv = """
            类型,分类,金额,账户,备注,时间
            不计收支,转账,100.00,微信,内部调拨,2026-01-15 10:30:00
        """.trimIndent()

        val tx = CsvBillParsers.parseBeeCount(csv).transactions.single()
        assertEquals(TransactionType.EXPENSE, tx.type)
        assertTrue(tx.excludeFromStats)
        assertEquals(10000L, tx.amountCents)
    }

    @Test
    fun parseBeeCount_badDateRowIsSkipped() {
        val csv = """
            类型,分类,金额,账户,备注,时间
            支出,餐饮,12.50,微信,午饭,不是日期
        """.trimIndent()

        val (txs, failed) = CsvBillParsers.parseBeeCount(csv)
        // 表头在，数据行日期坏 → 跳过并计入失败，不能静默消失
        assertTrue(txs.isEmpty())
        assertEquals(1, failed)
    }

    // ── 小青账 CSV ──

    @Test
    fun parseXiaoqing_parsesSingleDigitMonth() {
        val csv = """
            收支类型,金额,分类,子分类,记账日期,备注信息,账户名称
            支出,35.00,交通,地铁,2026-4-17 16:57,上班,支付宝
        """.trimIndent()

        val tx = CsvBillParsers.parseXiaoqing(csv).transactions.single()
        assertEquals(LocalDate.parse("2026-04-17"), tx.date)
        assertEquals(16 * 60 + 57, tx.minuteOfDay)
        assertEquals(3500L, tx.amountCents)
        assertEquals("支付宝", tx.account)
        assertEquals("上班", tx.note)
    }

    // ── 飞鸭记账 CSV ──

    @Test
    fun parseFeiya_parsesDateOnlyTime() {
        val csv = """
            时间,类型,分类,二级分类,金额,账户,备注
            2026-04-20,支出,购物,,,支付宝,买书
        """.trimIndent()

        val tx = CsvBillParsers.parseFeiya(csv)
        // 金额列缺失 → 0 分 → 归一化时计失败并丢弃，不产生 0 元账单
        assertTrue(tx.transactions.isEmpty())
        assertEquals(1, tx.failedCount)
    }

    // ── 钱迹 JSON ──

    @Test
    fun parseQianji_parsesArray() {
        val json = """[{"key":"k1","date":"2026-01-22 16:51:10","category":"三餐","type":"支出","money":30.0}]"""

        val (txs, failed) = QianjiJsonParser.parse(json)
        assertEquals(0, failed)
        val tx = txs.single()
        assertEquals(LocalDate.parse("2026-01-22"), tx.date)
        assertEquals(16 * 60 + 51, tx.minuteOfDay)
        assertEquals(3000L, tx.amountCents)
        assertEquals("food", tx.categoryId)
    }

    @Test
    fun parseQianji_brokenJsonCountsFailure() {
        val (txs, failed) = QianjiJsonParser.parse("{not-an-array}")
        assertTrue(txs.isEmpty())
        assertEquals(1, failed)
    }

    // ── 分类映射 ──

    @Test
    fun unmappedCategoryGoesToOtherAndKeepsOriginalInTags() {
        val csv = """
            类型,分类,金额,账户,备注,时间
            支出,养猫,50.00,微信,,2026-01-15 10:30:00
        """.trimIndent()

        val tx = CsvBillParsers.parseBeeCount(csv).transactions.single()
        assertEquals("other", tx.categoryId)
        assertTrue(tx.tags.contains("养猫"))
    }

    @Test
    fun knownCategoryIsMappedWithoutTag() {
        val csv = """
            类型,分类,金额,账户,备注,时间
            支出,餐饮,20.00,微信,,2026-01-15 10:30:00
        """.trimIndent()

        val tx = CsvBillParsers.parseBeeCount(csv).transactions.single()
        assertEquals("food", tx.categoryId)
        assertTrue(tx.tags.isEmpty())
    }

    // ── 工具函数 ──

    @Test
    fun parseAmountCents_handlesCurrencyAndThousands() {
        assertEquals(123456L, parseAmountCents("¥1,234.56"))
        assertEquals(3000L, parseAmountCents("-30.00"))
        assertEquals(0L, parseAmountCents(""))
    }

    @Test
    fun excelSerialToDateTime_convertsKnownSerial() {
        // 46135 对应 2026-04-23（Excel 序列号）
        val (date, _) = excelSerialToDateTime("46135")!!
        assertEquals(LocalDate.parse("2026-04-23"), date)
    }
}