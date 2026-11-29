package com.iji.app.data.importer

import com.iji.app.data.repository.BackupRepository
import com.iji.app.data.repository.BackupRepository.ImportResult

/**
 * 导入统一入口：按来源把文本 / 表格分发给对应解析器。
 *
 * 微信、支付宝、通用 CSV 复用 [BackupRepository] 既有实现（保留旧单测）；
 * 其余来源走本次新增的解析器。AUTO 只做「能可靠识别的那几种」，识别不出按通用 CSV 处理。
 */
class BillImportEngine(private val repository: BackupRepository = BackupRepository()) {

    private val defaultXlsxOrder = listOf(BillSource.YIMU, BillSource.XIAOMI, BillSource.KAPI)

    fun parseText(source: BillSource, text: String): ImportResult = when (source.kind) {
        BillKind.CSV_COMMON -> repository.parseCsv(text)
        BillKind.CSV_WECHAT -> repository.parseWeChatCsv(text)
        BillKind.CSV_ALIPAY -> repository.parseAlipayCsv(text)
        BillKind.CSV_BEECOUNT -> CsvBillParsers.parseBeeCount(text)
        BillKind.CSV_XIAOQING -> CsvBillParsers.parseXiaoqing(text)
        BillKind.CSV_FEIYA -> CsvBillParsers.parseFeiya(text)
        BillKind.QIANJI_JSON -> QianjiJsonParser.parse(text)
        BillKind.AUTO -> parseText(detectTextSource(text), text)
        // 来源与文件类型不符（如选了一木却给文本）：计 1 笔失败，避免 UI 显示「0 条 0 失败」无法解释
        else -> ImportResult(emptyList(), 1)
    }

    fun parseSheet(source: BillSource, rows: List<List<String>>): ImportResult = when (source.kind) {
        BillKind.XLSX_YIMU -> XlsxBillParsers.parseYimu(rows)
        BillKind.XLSX_XIAOMI -> XlsxBillParsers.parseXiaomi(rows)
        BillKind.XLSX_KAPI -> XlsxBillParsers.parseKapi(rows)
        BillKind.CSV_WECHAT -> XlsxBillParsers.parseWeChat(rows)
        BillKind.AUTO -> autoSheet(rows)
        else -> ImportResult(emptyList(), 1)
    }

    /** 文本指纹：只覆盖能稳定区分的几种，其余归通用 CSV（用户也可在来源列表手动选）。 */
    fun detectTextSource(text: String): BillSource {
        val head = text.take(4000)
        return when {
            head.contains("交易时间") && (head.contains("微信") || head.contains("收/支")) -> BillSource.WECHAT
            head.contains("支付宝") || head.contains("交易号") -> BillSource.ALIPAY
            head.trimStart().startsWith("[") && head.contains("\"money\"") -> BillSource.QIANJI
            head.contains("收支类型") && head.contains("记账日期") -> BillSource.XIAOQING
            head.contains("\"money\"") && head.contains("\"category\"") -> BillSource.QIANJI
            head.contains("类型") && head.contains("分类") && head.contains("金额") && head.contains("时间") -> BillSource.BEECOUNT
            else -> BillSource.COMMON_CSV
        }
    }

    /** 依次尝试各表格解析器，第一个解析出结果的即采用。 */
    private fun autoSheet(rows: List<List<String>>): ImportResult {
        for (source in autoSheetOrder(rows)) {
            val result = parseSheet(source, rows)
            if (result.transactions.isNotEmpty()) return result
        }
        return ImportResult(emptyList(), rows.size)
    }

    /**
     * 按表头指纹决定尝试顺序。
     *
     * 一木的必需列只有「日期+金额」，会被小米/咔皮的表头同样命中；若按固定顺序试，
     * 小米的子分类、咔皮的时分都会被一木解析器吞掉。这里先认特征列再回退。
     */
    private fun autoSheetOrder(rows: List<List<String>>): List<BillSource> {
        val header = rows.firstOrNull { row ->
            row.any { it.contains("金额") } || row.any { it.contains("交易时间") }
        } ?: return defaultXlsxOrder
        // 微信账单表头首列是「交易时间」，先认它，避免落到其他表格解析器
        if (header.firstOrNull()?.contains("交易时间") == true) {
            return listOf(BillSource.WECHAT, BillSource.YIMU, BillSource.XIAOMI, BillSource.KAPI)
        }
        val hasBillDate = header.any { it.contains("账单日期") }
        val hasDate = header.any { it.contains("日期") }
        val hasTime = header.any { it.contains("时间") }
        val hasCategory = header.any { it.contains("类别") }
        return when {
            hasBillDate -> listOf(BillSource.XIAOMI, BillSource.KAPI, BillSource.YIMU)
            hasDate && hasTime -> listOf(BillSource.KAPI, BillSource.XIAOMI, BillSource.YIMU)
            hasCategory -> listOf(BillSource.YIMU, BillSource.XIAOMI, BillSource.KAPI)
            else -> defaultXlsxOrder
        }
    }
}