package com.iji.app.data.importer

import com.iji.app.data.model.TransactionType
import com.iji.app.data.repository.BackupRepository.ImportResult
import org.json.JSONArray

/**
 * 钱迹导出的 JSON 数组解析。
 *
 * 钱迹导出的每条形如：
 * `{"key":"...","date":"2026-01-22 16:51:10","category":"三餐","type":"支出","money":30.0}`
 * 只有 5 个字段可用，没有账户 / 子分类 / 备注，因此这些字段留空。
 */
object QianjiJsonParser {

    fun parse(json: String): ImportResult {
        val array = runCatching { JSONArray(json.removePrefix("\uFEFF").trim()) }.getOrNull()
            ?: return ImportResult(emptyList(), 1)

        val rows = ArrayList<RawBillRow>(array.length())
        var failed = 0
        for (i in 0 until array.length()) {
            val obj = runCatching { array.getJSONObject(i) }.getOrNull()
            if (obj == null) {
                failed++
                continue
            }
            val dt = parseDateTimeLoose(obj.optString("date"))
            if (dt == null) {
                failed++
                continue
            }
            val type = if (obj.optString("type").contains("收入")) {
                TransactionType.INCOME
            } else {
                TransactionType.EXPENSE
            }
            rows += RawBillRow(
                date = dt.first,
                minuteOfDay = dt.second,
                type = type,
                amountCents = parseAmountCents(obj.opt("money")?.toString().orEmpty()),
                category = obj.optString("category"),
            )
        }
        val result = ExternalBillNormalizer.toResult(rows)
        return ImportResult(result.transactions, result.failedCount + failed)
    }
}