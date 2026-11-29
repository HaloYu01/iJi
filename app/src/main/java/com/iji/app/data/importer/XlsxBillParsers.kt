package com.iji.app.data.importer

import com.iji.app.data.model.TransactionType
import com.iji.app.data.repository.BackupRepository.ImportResult
import java.time.LocalDate

/**
 * 表格类账单的解析：一木 / 小米钱包 / 咔皮 / 微信（Excel）。
 *
 * 表头识别与列名约定按 Tally 对齐：先看首列关键词，列名先精确匹配再包含匹配兜底。
 * 日期单元格已由 [ExcelTableReader] 按 Tally 规则格式化，这里只需宽松解析文本。
 * 小米钱包账单不带账户列，按约定留空，预览页可整批指定；不做自动建账户。
 */
object XlsxBillParsers {

    fun parseYimu(rows: List<List<String>>): ImportResult {
        var skipped = 0
        val result = parseSheetTable(rows, headerKeys = listOf("日期")) { header, data ->
            val dateIdx = indexOfHeader(header, "日期")
            val typeIdx = indexOfHeader(header, "收支类型", "类型")
            val amountIdx = indexOfHeader(header, "金额")
            val catIdx = indexOfHeader(header, "类别", "分类")
            val subIdx = indexOfHeader(header, "二级分类", "子分类")
            val accountIdx = indexOfHeader(header, "账户")
            val remarkIdx = indexOfHeader(header, "备注")
            data.mapNotNull { cells ->
                val dt = parseDateTimeLoose(cellAt(cells, dateIdx))
                    ?: excelSerialToDateTime(cellAt(cells, dateIdx))
                if (dt == null) {
                    skipped++
                    return@mapNotNull null
                }
                val type = mapBillType(cellAt(cells, typeIdx))
                RawBillRow(
                    date = dt.first,
                    minuteOfDay = dt.second,
                    type = type.type,
                    amountCents = parseAmountCents(cellAt(cells, amountIdx)),
                    category = cellAt(cells, catIdx),
                    subCategory = cellAt(cells, subIdx),
                    account = cellAt(cells, accountIdx),
                    note = cellAt(cells, remarkIdx),
                    excludeFromStats = type.excludeFromStats,
                )
            }
        }
        return result.copy(failedCount = result.failedCount + skipped)
    }

    fun parseXiaomi(rows: List<List<String>>): ImportResult {
        var skipped = 0
        val result = parseSheetTable(rows, headerKeys = listOf("账单日期", "记账分类")) { header, data ->
            val dateIdx = indexOfHeader(header, "账单日期", "日期")
            val catIdx = indexOfHeader(header, "记账分类", "分类")
            val subIdx = indexOfHeader(header, "分类子类", "子分类", "二级分类")
            val typeIdx = indexOfHeader(header, "收支类型", "类型")
            val remarkIdx = indexOfHeader(header, "备注")
            val amountIdx = indexOfHeader(header, "金额")
            data.mapNotNull { cells ->
                val rawDate = cellAt(cells, dateIdx)
                val dt = parseDateTimeLoose(rawDate) ?: excelSerialToDateTime(rawDate)
                if (dt == null) {
                    skipped++
                    return@mapNotNull null
                }
                val type = mapBillType(cellAt(cells, typeIdx))
                RawBillRow(
                    date = dt.first,
                    minuteOfDay = dt.second,
                    type = type.type,
                    amountCents = parseAmountCents(cellAt(cells, amountIdx)),
                    category = cellAt(cells, catIdx),
                    subCategory = cellAt(cells, subIdx),
                    // 小米账单通常不写账户，留空由预览页统一指定
                    note = cellAt(cells, remarkIdx),
                    excludeFromStats = type.excludeFromStats,
                )
            }
        }
        return result.copy(failedCount = result.failedCount + skipped)
    }

    fun parseKapi(rows: List<List<String>>): ImportResult {
        var skipped = 0
        val result = parseSheetTable(rows, headerKeys = listOf("日期", "收支")) { header, data ->
            val dateIdx = indexOfHeader(header, "日期")
            val timeIdx = indexOfHeader(header, "时间")
            val typeIdx = indexOfHeader(header, "类型", "收支")
            val amountIdx = indexOfHeader(header, "金额")
            val catIdx = indexOfHeader(header, "一级分类", "分类")
            val subIdx = indexOfHeader(header, "二级分类", "子分类")
            val accountIdx = indexOfHeader(header, "账户")
            val remarkIdx = indexOfHeader(header, "备注")
            data.mapNotNull { cells ->
                val dt = dateTimeFromCells(cellAt(cells, dateIdx), cellAt(cells, timeIdx))
                if (dt == null) {
                    skipped++
                    return@mapNotNull null
                }
                val type = mapBillType(cellAt(cells, typeIdx))
                RawBillRow(
                    date = dt.first,
                    minuteOfDay = dt.second,
                    type = type.type,
                    amountCents = parseAmountCents(cellAt(cells, amountIdx)),
                    category = cellAt(cells, catIdx),
                    subCategory = cellAt(cells, subIdx),
                    account = cellAt(cells, accountIdx),
                    note = cellAt(cells, remarkIdx),
                    excludeFromStats = type.excludeFromStats,
                )
            }
        }
        return result.copy(failedCount = result.failedCount + skipped)
    }

    /**
     * 微信支付账单 Excel（官方导出通常是 xlsx）。
     *
     * Tally 的列约定：0 交易时间 / 1 交易类型 / 2 交易对方 / 4 收/支 / 5 金额(元) / 6 支付方式；
     * 分类取「交易类型」（如「商户消费」），账户取「支付方式」。
     */
    fun parseWeChat(rows: List<List<String>>): ImportResult {
        var skipped = 0
        val result = parseSheetTable(rows, headerKeys = listOf("交易时间")) { _, data ->
            data.mapNotNull { cells ->
                val dt = parseDateTimeLoose(cellAt(cells, 0))
                if (dt == null) {
                    skipped++
                    return@mapNotNull null
                }
                val rawType = cellAt(cells, 4)
                val isIncome = rawType == "收入"
                val isExpense = rawType == "支出"
                val type = if (isIncome) TransactionType.INCOME else TransactionType.EXPENSE
                RawBillRow(
                    date = dt.first,
                    minuteOfDay = dt.second,
                    type = type,
                    amountCents = parseAmountCents(cellAt(cells, 5)),
                    category = cellAt(cells, 1),
                    account = cellAt(cells, 6),
                    note = cellAt(cells, 2),
                    excludeFromStats = !isIncome && !isExpense,
                )
            }
        }
        return result.copy(failedCount = result.failedCount + skipped)
    }

    /** 首列命中优先（与 Tally 一致），整行兜底；避免把数据行里的「日期」字样当表头 */
    private fun parseSheetTable(
        rows: List<List<String>>,
        headerKeys: List<String>,
        build: (header: List<String>, data: List<List<String>>) -> List<RawBillRow>,
    ): ImportResult {
        val byFirstCell = rows.indexOfFirst { row ->
            val first = row.firstOrNull().orEmpty()
            headerKeys.any { first.contains(it) }
        }
        val headerIndex = if (byFirstCell >= 0) {
            byFirstCell
        } else {
            rows.indexOfFirst { row -> headerKeys.any { key -> row.any { it.contains(key) } } }
        }
        if (headerIndex == -1) return ImportResult(emptyList(), rows.size)
        val header = rows[headerIndex]
        val data = rows.drop(headerIndex + 1)
        return ExternalBillNormalizer.toResult(build(header, data))
    }

    /**
     * 日期列 + 独立时间列。
     *
     * 不能先把两列拼成字符串再解析：xlsx 的原生日期/时间是数值（46135 / 0.520833），
     * 拼成 "46135 12:30:00" 后文本日期和序列号两种解析都会失败，整行被丢掉。
     * 用 POI 读取时日期单元格已格式化成文本，这里仍保留序列号兜底。
     */
    private fun dateTimeFromCells(dateRaw: String, timeRaw: String): Pair<LocalDate, Int>? {
        if (dateRaw.isBlank()) return null
        // 日期列本身已带时分（如 2026-05-01 12:30:00）时以它为准
        if (dateRaw.contains(":")) return parseDateTimeLoose(dateRaw)
        val dateOnly = parseDateTimeLoose(dateRaw)?.first
            ?: excelSerialToDateTime(dateRaw)?.first
            ?: return null
        val minute = parseTimeCell(timeRaw)
            ?: excelSerialToDateTime(dateRaw)?.second
            ?: parseDateTimeLoose(dateRaw)?.second
            ?: -1
        return dateOnly to minute
    }

    /** 先精确匹配（Tally 的列名约定），再包含匹配兜底（兼容版本差异） */
    private fun indexOfHeader(header: List<String>, vararg keys: String): Int {
        keys.forEach { key ->
            val exact = header.indexOfFirst { it.trim() == key }
            if (exact >= 0) return exact
        }
        keys.forEach { key ->
            val fuzzy = header.indexOfFirst { it.contains(key) }
            if (fuzzy >= 0) return fuzzy
        }
        return -1
    }

    private fun cellAt(cells: List<String>, idx: Int): String =
        if (idx in cells.indices) cells[idx].trim() else ""
}