package com.iji.app.data.importer

import com.iji.app.data.repository.BackupRepository
import com.iji.app.data.repository.BackupRepository.ImportResult

/**
 * 蜜蜂记账 / 小青账 / 飞鸭记账的 CSV 解析。
 *
 * 三者共同点：都带一行中文表头，列顺序在版本间会变，所以全部按表头文字定位、不写死下标；
 * 表头缺失时整份计失败（而不是猜列），让用户能立刻发现「选错来源」。
 */
object CsvBillParsers {

    fun parseBeeCount(csv: String): ImportResult {
        var skipped = 0
        val result = parseTextTable(
            csv = csv,
            required = listOf("类型", "分类", "金额"),
        ) { header, rows ->
            val typeIdx = indexOfHeader(header, "类型", "收支")
            val catIdx = indexOfHeader(header, "分类")
            val subIdx = indexOfHeader(header, "二级分类", "子分类")
            val amountIdx = indexOfHeader(header, "金额")
            val accountIdx = indexOfHeader(header, "账户")
            val remarkIdx = indexOfHeader(header, "备注")
            val timeIdx = indexOfHeader(header, "时间", "日期")
            rows.mapNotNull { cells ->
                val dt = parseDateTimeLoose(cellAt(cells, timeIdx))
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

    fun parseXiaoqing(csv: String): ImportResult {
        var skipped = 0
        val result = parseTextTable(
            csv = csv,
            required = listOf("收支类型", "记账日期"),
        ) { header, rows ->
            val typeIdx = indexOfHeader(header, "收支类型", "类型")
            val amountIdx = indexOfHeader(header, "金额")
            val catIdx = indexOfHeader(header, "分类")
            val subIdx = indexOfHeader(header, "子分类", "二级分类")
            val dateIdx = indexOfHeader(header, "记账日期", "日期")
            val remarkIdx = indexOfHeader(header, "备注")
            val accountIdx = indexOfHeader(header, "账户")
            rows.mapNotNull { cells ->
                val dt = parseDateTimeLoose(cellAt(cells, dateIdx))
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

    fun parseFeiya(csv: String): ImportResult {
        var skipped = 0
        val result = parseTextTable(
            csv = csv,
            required = listOf("时间", "类型", "金额"),
        ) { header, rows ->
            val timeIdx = indexOfHeader(header, "时间", "日期")
            val typeIdx = indexOfHeader(header, "类型", "收支")
            val catIdx = indexOfHeader(header, "分类")
            val subIdx = indexOfHeader(header, "二级分类", "子分类")
            val amountIdx = indexOfHeader(header, "金额")
            val accountIdx = indexOfHeader(header, "账户")
            val remarkIdx = indexOfHeader(header, "备注")
            rows.mapNotNull { cells ->
                val dt = parseDateTimeLoose(cellAt(cells, timeIdx))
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

    /** 拆记录（支持引号内换行）→ 找表头 → 逐行构建 [RawBillRow] → 归一化为 Transaction */
    private fun parseTextTable(
        csv: String,
        required: List<String>,
        build: (header: List<String>, rows: List<List<String>>) -> List<RawBillRow>,
    ): ImportResult {
        val records = parseCsvRecords(csv)
        val headerIndex = records.indexOfFirst { record ->
            required.all { key -> record.any { it.contains(key) } }
        }
        if (headerIndex == -1) return ImportResult(emptyList(), records.size)
        val header = records[headerIndex]
        val dataRows = records.drop(headerIndex + 1)
        return ExternalBillNormalizer.toResult(build(header, dataRows))
    }

    private fun indexOfHeader(header: List<String>, vararg keys: String): Int {
        keys.forEach { key ->
            val idx = header.indexOfFirst { it.contains(key) }
            if (idx >= 0) return idx
        }
        return -1
    }

    private fun cellAt(cells: List<String>, idx: Int): String =
        if (idx in cells.indices) cells[idx].trim() else ""
}