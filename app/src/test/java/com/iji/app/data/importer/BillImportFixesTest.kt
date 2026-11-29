package com.iji.app.data.importer

import com.iji.app.data.model.TransactionType
import com.iji.app.data.repository.BackupRepository
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/**
 * 账单导入缺陷修复的回归用例。
 *
 * 每条对应一个已复现的故障：坏行计数、千分位金额、0 元过滤、不计收支分类、
 * 咔皮序列号日期+独立时间列、AUTO 表格指纹、序列号分钟越界、来源/类型不匹配、
 * 微信 Excel 固定列、支付宝交易分类与付款方式。
 */
class BillImportFixesTest {

    private val repo = BackupRepository()

    @Test
    fun beeCount_badDateCountsAsFailure() {
        val csv = """
            类型,分类,金额,账户,备注,时间
            支出,餐饮,12.50,微信,午饭,2026-01-15 10:30:00
            支出,餐饮,9.90,微信,坏行,不是日期
        """.trimIndent()

        val (txs, failed) = CsvBillParsers.parseBeeCount(csv)
        assertEquals(1, txs.size)
        // 坏日期行必须计入失败，不能静默消失
        assertEquals(1, failed)
    }

    @Test
    fun weChat_thousandsSeparatorAmountIsParsed() {
        val csv = weChatCsv("1,234.50", "支出")
        val (txs, failed) = repo.parseWeChatCsv(csv)
        assertEquals(0, failed)
        assertEquals(123450L, txs.single().amountCents)
    }

    @Test
    fun weChat_invalidAmountIsSkipped() {
        val csv = weChatCsv("abc", "支出")
        val (txs, failed) = repo.parseWeChatCsv(csv)
        assertTrue(txs.isEmpty())
        assertEquals(1, failed)
    }

    @Test
    fun weChat_excludedTypeUsesOtherCategory() {
        val csv = weChatCsv("12.50", "不计收支")
        val tx = repo.parseWeChatCsv(csv).transactions.single()
        assertEquals(TransactionType.EXPENSE, tx.type)
        assertTrue(tx.excludeFromStats)
        // 不计收支不能再落「餐饮」
        assertEquals("other", tx.categoryId)
    }

    @Test
    fun weChatExcel_parsesFixedColumns() {
        val rows = listOf(
            listOf("交易时间", "交易类型", "交易对方", "商品", "收/支", "金额(元)", "支付方式", "当前状态"),
            listOf("2026-04-23 08:34:15", "商户消费", "星巴克", "拿铁", "支出", "35.00", "零钱", "支付成功"),
        )

        val tx = BillImportEngine(repo).parseSheet(BillSource.WECHAT, rows).transactions.single()
        assertEquals(3500L, tx.amountCents)
        assertEquals(8 * 60 + 34, tx.minuteOfDay)
        assertEquals("零钱", tx.account)
        assertEquals("星巴克", tx.note)
    }

    @Test
    fun alipay_newHeaderUsesPaymentMethodAndTradeCategory() {
        val alipay = """
            支付宝交易记录明细
            交易时间,收/支,金额,商品说明,收/付款方式,交易分类
            2026-01-15 10:30:00,支出,12.50,咖啡,招商银行信用卡,餐饮美食
        """.trimIndent()

        val tx = repo.parseAlipayCsv(alipay).transactions.single()
        assertEquals(1250L, tx.amountCents)
        assertEquals("招商银行信用卡", tx.account)
        assertEquals("咖啡", tx.note)
        // 「餐饮美食」包含目录名「餐饮」→ 归到 food
        assertEquals("food", tx.categoryId)
    }

    @Test
    fun alipay_thousandsSeparatorAmountIsParsed() {
        val alipay = """
            支付宝交易记录明细
            交易号,商家订单号,付款时间,交易创建时间,最近修改时间,交易来源地,类型,交易对方,商品名称,金额,收/支,交易状态
            2026010123456789,abcd,2026-01-15 10:30:00,2026-01-15 10:31:00,2026-01-15 10:32:00,支付宝,即时到账,商户B,商品名,"1,234.50",支出,已完成
        """.trimIndent()

        val (txs, failed) = repo.parseAlipayCsv(alipay)
        assertEquals(0, failed)
        assertEquals(123450L, txs.single().amountCents)
    }

    @Test
    fun kapi_serialDateWithSeparateTextTime() {
        val rows = listOf(
            listOf("日期", "时间", "类型", "金额", "一级分类", "二级分类", "账户", "备注"),
            listOf("46135", "12:30:00", "支出", "15.00", "交通", "打车", "支付宝", "回家"),
        )

        val (txs, failed) = XlsxBillParsers.parseKapi(rows)
        assertEquals(0, failed)
        val tx = txs.single()
        assertEquals(LocalDate.parse("2026-04-23"), tx.date)
        assertEquals(12 * 60 + 30, tx.minuteOfDay)
        assertEquals(1500L, tx.amountCents)
    }

    @Test
    fun kapi_serialDateWithSerialTime() {
        val rows = listOf(
            listOf("日期", "时间", "类型", "金额", "一级分类", "二级分类", "账户", "备注"),
            listOf("46135", "0.520833", "支出", "15.00", "交通", "", "", ""),
        )

        val tx = XlsxBillParsers.parseKapi(rows).transactions.single()
        assertEquals(12 * 60 + 30, tx.minuteOfDay)
    }

    @Test
    fun excelSerialNearMidnightRollsToNextDay() {
        val rows = listOf(
            listOf("日期", "收支类型", "金额", "类别", "二级分类", "账户", "备注"),
            listOf("46135.9999999", "支出", "1.00", "餐饮", "", "", ""),
        )

        val tx = XlsxBillParsers.parseYimu(rows).transactions.single()
        assertEquals(LocalDate.parse("2026-04-24"), tx.date)
        assertEquals(0, tx.minuteOfDay)
    }

    @Test
    fun autoSheet_prefersXiaomiByHeaderFingerprint() {
        val rows = listOf(
            listOf("账单日期", "记账分类", "分类子类", "收支类型", "备注", "金额"),
            listOf("2026-04-23 08:34:15", "餐饮", "正餐", "支出", "早饭", "9.90"),
        )

        val engine = BillImportEngine(repo)
        val tx = engine.parseSheet(BillSource.AUTO, rows).transactions.single()
        // 小米的子分类「正餐」必须保留，不能被一木解析器吞掉
        assertEquals("food-meal", tx.categoryId)
    }

    @Test
    fun autoSheet_prefersKapiWhenDateAndTimeColumnsExist() {
        val rows = listOf(
            listOf("日期", "时间", "类型", "金额", "一级分类", "二级分类", "账户", "备注"),
            listOf("2026-05-01", "12:30:00", "支出", "15.00", "交通", "打车", "支付宝", "回家"),
        )

        val tx = BillImportEngine(repo).parseSheet(BillSource.AUTO, rows).transactions.single()
        assertEquals(12 * 60 + 30, tx.minuteOfDay)
    }

    @Test
    fun autoSheet_prefersWeChatWhenFirstColumnIsTradeTime() {
        val rows = listOf(
            listOf("交易时间", "交易类型", "交易对方", "商品", "收/支", "金额(元)", "支付方式", "当前状态"),
            listOf("2026-04-23 08:34:15", "商户消费", "星巴克", "拿铁", "支出", "35.00", "零钱", "支付成功"),
        )

        val tx = BillImportEngine(repo).parseSheet(BillSource.AUTO, rows).transactions.single()
        assertEquals(3500L, tx.amountCents)
    }

    @Test
    fun sourceTypeMismatchCountsAsFailure() {
        val result = BillImportEngine(repo).parseText(BillSource.YIMU, "任意文本")
        assertTrue(result.transactions.isEmpty())
        assertFalse(result.failedCount == 0)
    }

    @Test
    fun csv_quotedNewlineStaysInOneRecord() {
        val csv = "类型,分类,金额,账户,备注,时间\n" +
            "支出,餐饮,12.50,微信,\"第一行\n第二行\",2026-01-15 10:30:00\n"

        val tx = CsvBillParsers.parseBeeCount(csv).transactions.single()
        assertTrue(tx.note.contains("第一行"))
        assertTrue(tx.note.contains("第二行"))
    }

    private fun weChatCsv(amount: String, rawType: String): String = """
        微信支付账单明细
        交易时间,交易类型,交易对方,商品,收/支,金额(元),当前状态,支付方式
        "2026-01-15 10:30:00","转账","商户A","咖啡","$rawType","$amount","支付成功","零钱"
    """.trimIndent()
}