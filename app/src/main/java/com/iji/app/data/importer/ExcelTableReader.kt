package com.iji.app.data.importer

import org.apache.poi.hssf.usermodel.HSSFWorkbook
import org.apache.poi.ss.usermodel.Cell
import org.apache.poi.ss.usermodel.CellType
import org.apache.poi.ss.usermodel.DateUtil
import org.apache.poi.xssf.usermodel.XSSFWorkbook
import java.io.ByteArrayInputStream
import java.math.BigDecimal
import java.text.SimpleDateFormat
import java.util.Locale

/**
 * xls / xlsx 读取（POI，能力与 Tally 一致）。
 *
 * 一木导出常见 .xls；自研 zip+DOM 只能读 xlsx，曾把 xls 直接拒之门外。
 * 按文件魔数显式选择 HSSF/XSSF，而不是 WorkbookFactory 的 SPI 查找：
 * 服务注册文件在合并打包时容易丢，会让 xlsx 被当成未知格式。
 * 日期单元格按 Tally 的 getCellText 规则格式化成 yyyy-MM-dd HH:mm:ss。
 */
object ExcelTableReader {

    /**
     * 读取失败的根本原因。POI 的异常在这里被吞掉后调用方只能看到「空表格」，
     * 真机排障时拿不到任何线索（R8 裁剪 / 文件格式问题的症状一模一样），
     * 所以留出最后一次失败的原因给调用方透出。线程内串行使用，无需加锁。
     */
    var lastError: Throwable? = null
        private set

    fun read(bytes: ByteArray): List<List<String>> = runCatching {
        val input = ByteArrayInputStream(bytes)
        val workbook = if (isOle2(bytes)) HSSFWorkbook(input) else XSSFWorkbook(input)
        workbook.use { wb ->
            val sheet = wb.getSheetAt(0)
            val rows = ArrayList<List<String>>()
            for (row in sheet) {
                if (row == null) {
                    rows.add(emptyList())
                    continue
                }
                val last = row.lastCellNum.toInt()
                if (last <= 0) {
                    rows.add(emptyList())
                    continue
                }
                rows.add(List(last) { index -> cellText(row.getCell(index)) })
            }
            rows
        }
    }.onFailure {
        lastError = it
        // ExceptionInInitializerError 的 message 常为空，真正的凶手在 cause 链上；
        // printStackTrace 落到 logcat，真机排障时与 lastError 互为印证
        it.printStackTrace()
    }
        .onSuccess { lastError = null }
        .getOrDefault(emptyList())

    private fun cellText(cell: Cell?): String {
        if (cell == null) return ""
        return when (cell.cellType) {
            CellType.STRING -> cell.stringCellValue.trim()
            CellType.NUMERIC -> numericText(cell)
            CellType.BOOLEAN -> cell.booleanCellValue.toString()
            CellType.FORMULA -> runCatching {
                when (cell.cachedFormulaResultType) {
                    CellType.STRING -> cell.stringCellValue.trim()
                    CellType.NUMERIC -> numericText(cell)
                    CellType.BOOLEAN -> cell.booleanCellValue.toString()
                    else -> ""
                }
            }.getOrDefault("")
            else -> ""
        }
    }

    private fun numericText(cell: Cell): String {
        if (DateUtil.isCellDateFormatted(cell)) {
            return SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.getDefault()).format(cell.dateCellValue)
        }
        return plainNumber(cell.numericCellValue)
    }

    private fun isOle2(bytes: ByteArray): Boolean =
        bytes.size >= 4 && bytes[0] == 0xD0.toByte() && bytes[1] == 0xCF.toByte() &&
            bytes[2] == 0x11.toByte() && bytes[3] == 0xE0.toByte()

    /** 去掉 ".0" 尾巴，日期序列号与整数金额保持 46135 / 100，而不是 46135.0 / 100.0 */
    private fun plainNumber(value: Double): String {
        if (value.isNaN() || value.isInfinite()) return ""
        return if (value == value.toLong().toDouble()) {
            value.toLong().toString()
        } else {
            BigDecimal.valueOf(value).stripTrailingZeros().toPlainString()
        }
    }
}