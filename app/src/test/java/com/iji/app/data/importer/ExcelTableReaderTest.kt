package com.iji.app.data.importer

import org.apache.poi.hssf.usermodel.HSSFWorkbook
import org.apache.poi.ss.usermodel.Workbook
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId
import java.util.Date

/**
 * POI 读取（xls/xlsx）与三个表格解析器的单测。
 *
 * 读取部分用 POI 现场生成 xls/xlsx，验证日期单元格会被格式化成
 * 「yyyy-MM-dd HH:mm:ss」、整数不会变成 12.5.0 这类脏值；解析器直接吃 rows，
 * 避免依赖真实导出文件。
 */
class ExcelTableReaderTest {

    @Test
    fun read_xlsxFormatsDateCellAndNumbers() {
        val rows = ExcelTableReader.read(buildWorkbook(xlsx = true))
        assertEquals(listOf("日期", "金额"), rows[0])
        assertEquals(listOf("2026-04-23 08:34:15", "12.5"), rows[1])
        assertEquals(listOf("46135", "100"), rows[2])
    }

    @Test
    fun read_xlsLegacyFormat() {
        val rows = ExcelTableReader.read(buildWorkbook(xlsx = false))
        assertEquals(listOf("日期", "金额"), rows[0])
        assertEquals(listOf("2026-04-23 08:34:15", "12.5"), rows[1])
    }

    @Test
    fun parseYimu_fromXlsWorkbook() {
        val rows = ExcelTableReader.read(buildYimuXls())
        val (txs, failed) = XlsxBillParsers.parseYimu(rows)
        assertEquals(0, failed)
        val tx = txs.single()
        assertEquals(1250L, tx.amountCents)
        assertEquals(LocalDate.parse("2026-04-23"), tx.date)
        assertEquals(8 * 60 + 34, tx.minuteOfDay)
        assertEquals("food", tx.categoryId)
        assertEquals("微信", tx.account)
    }

    @Test
    fun parseWeChat_fixedColumns() {
        val rows = listOf(
            listOf("交易时间", "交易类型", "交易对方", "商品", "收/支", "金额(元)", "支付方式", "当前状态"),
            listOf("2026-04-23 08:34:15", "商户消费", "星巴克", "拿铁", "支出", "35.00", "零钱", "支付成功"),
        )

        val tx = XlsxBillParsers.parseWeChat(rows).transactions.single()
        assertEquals(3500L, tx.amountCents)
        assertEquals(8 * 60 + 34, tx.minuteOfDay)
        assertEquals("零钱", tx.account)
        assertEquals("星巴克", tx.note)
    }

    @Test
    fun parseYimu_mapsColumnsAndExcelSerialDate() {
        val rows = listOf(
            listOf("日期", "收支类型", "金额", "类别", "二级分类", "账户", "备注"),
            listOf("2026-04-23 08:34:15", "支出", "12.50", "餐饮", "", "微信", "午饭"),
            listOf("46135", "收入", "100.00", "工资", "", "银行卡", "月薪"),
        )

        val (txs, failed) = XlsxBillParsers.parseYimu(rows)
        assertEquals(0, failed)
        assertEquals(2, txs.size)
        assertEquals(1250L, txs[0].amountCents)
        assertEquals(LocalDate.parse("2026-04-23"), txs[0].date)
        assertEquals(8 * 60 + 34, txs[0].minuteOfDay)
        assertEquals(10000L, txs[1].amountCents)
        assertEquals(LocalDate.parse("2026-04-23"), txs[1].date)
    }

    @Test
    fun parseXiaomi_defaultsAccount() {
        val rows = listOf(
            listOf("账单日期", "记账分类", "分类子类", "收支类型", "备注", "金额"),
            listOf("2026-04-23 08:34:15", "餐饮", "正餐", "支出", "早饭", "9.90"),
        )

        val tx = XlsxBillParsers.parseXiaomi(rows).transactions.single()
        assertEquals(990L, tx.amountCents)
        assertEquals("", tx.account)
        assertEquals("food-meal", tx.categoryId)
    }

    @Test
    fun parseKapi_mergesDateAndTimeColumns() {
        val rows = listOf(
            listOf("日期", "时间", "类型", "金额", "一级分类", "二级分类", "账户", "备注"),
            listOf("2026/5/1", "12:30:00", "支出", "15.00", "交通", "打车", "支付宝", "回家"),
        )

        val tx = XlsxBillParsers.parseKapi(rows).transactions.single()
        assertEquals(LocalDate.parse("2026-05-01"), tx.date)
        assertEquals(12 * 60 + 30, tx.minuteOfDay)
        assertEquals(1500L, tx.amountCents)
        assertEquals("支付宝", tx.account)
    }

    @Test
    fun parseMissingHeaderReturnsEmpty() {
        val result = XlsxBillParsers.parseYimu(listOf(listOf("随便", "什么")))
        assertTrue(result.transactions.isEmpty())
    }

    private fun buildWorkbook(xlsx: Boolean): ByteArray {
        val out = ByteArrayOutputStream()
        val workbook: Workbook = if (xlsx) XSSFWorkbook() else HSSFWorkbook()
        workbook.use { wb ->
            val sheet = wb.createSheet("Sheet1")
            val header = sheet.createRow(0)
            header.createCell(0).setCellValue("日期")
            header.createCell(1).setCellValue("金额")

            val data = sheet.createRow(1)
            val dateCell = data.createCell(0)
            dateCell.cellStyle = dateStyle(wb)
            dateCell.setCellValue(dateOf(2026, 4, 23, 8, 34, 15))
            data.createCell(1).setCellValue(12.5)

            val numbers = sheet.createRow(2)
            numbers.createCell(0).setCellValue(46135.0)
            numbers.createCell(1).setCellValue(100.0)

            wb.write(out)
        }
        return out.toByteArray()
    }

    private fun buildYimuXls(): ByteArray {
        val out = ByteArrayOutputStream()
        val workbook: Workbook = HSSFWorkbook()
        workbook.use { wb ->
            val sheet = wb.createSheet("Sheet1")
            val header = sheet.createRow(0)
            listOf("日期", "收支类型", "金额", "类别", "二级分类", "账户", "备注")
                .forEachIndexed { index, value -> header.createCell(index).setCellValue(value) }
            val row = sheet.createRow(1)
            val dateCell = row.createCell(0)
            dateCell.cellStyle = dateStyle(wb)
            dateCell.setCellValue(dateOf(2026, 4, 23, 8, 34, 15))
            row.createCell(1).setCellValue("支出")
            row.createCell(2).setCellValue(12.5)
            row.createCell(3).setCellValue("餐饮")
            row.createCell(4).setCellValue("")
            row.createCell(5).setCellValue("微信")
            row.createCell(6).setCellValue("午饭")
            wb.write(out)
        }
        return out.toByteArray()
    }

    private fun dateStyle(wb: Workbook): org.apache.poi.ss.usermodel.CellStyle =
        wb.createCellStyle().apply {
            dataFormat = wb.creationHelper.createDataFormat().getFormat("yyyy-mm-dd hh:mm:ss")
        }

    private fun dateOf(year: Int, month: Int, day: Int, hour: Int, minute: Int, second: Int): Date =
        Date.from(
            LocalDateTime.of(year, month, day, hour, minute, second)
                .atZone(ZoneId.systemDefault())
                .toInstant(),
        )
}