package com.iji.app.data.repository

import com.iji.app.data.model.Currency
import com.iji.app.data.model.RecordSource
import com.iji.app.data.model.Transaction
import com.iji.app.data.model.TransactionType
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.util.Locale

/**
 * 账单 CSV / JSON 备份：纯序列化与解析，不持有数据库写入能力。
 * 导入结果以 [ImportResult] 返回，由调用方（ViewModel）负责写入并联动账户余额。
 * 全部为纯函数，可脱离 Android 框架独立单测。
 */
class BackupRepository {

    data class ImportResult(val transactions: List<Transaction>, val failedCount: Int)

    companion object {
        /** 导出表头：前 7 列是历史约定（导入端按位置读），新增列只往后加 */
        private val CSV_HEADER = listOf(
            "日期", "类型", "分类", "金额", "账户", "标签", "备注",
            "转入账户", "商家", "对方", "计入收支", "计入预算", "组合付款",
            // 金额列只有裸数字，币种单独成一列：否则导出美元账本后，谁也看不出那些数字是美元
            "币种",
        )
    }

    // ── CSV 导出（通用格式）──
    //
    // 前 7 列的顺序与 [parseCsv] 的历史约定一致（老文件仍能导回），新增列一律追加在后面。
    // 两个必须处理的坑：
    //   1. 不带 BOM 时 Windows Excel 会把 UTF-8 中文读成乱码；
    //   2. 备注里有逗号 / 引号时不做转义，列会被冲散（导入时再回灌就是错的）。
    // 换行统一压成空格：多行备注在表格里本来也读不了，还会让「按行解析」的导入端错位。
    fun toCsv(transactions: List<Transaction>, currencyCode: String = Currency.CNY.code): String {
        val sb = StringBuilder()
        sb.append('\uFEFF')
        sb.append(CSV_HEADER.joinToString(",")).append('\n')
        transactions.forEach { tx ->
            val categoryName = runCatching { CategoryCatalog.of(tx.categoryId).name }.getOrDefault(tx.categoryId)
            val typeName = when (tx.type) {
                TransactionType.EXPENSE -> "支出"
                TransactionType.INCOME -> "收入"
                TransactionType.TRANSFER -> "转账"
            }
            val cells = listOf(
                tx.date.toString(),
                typeName,
                categoryName,
                money(tx.amountCents),
                tx.account,
                tx.tags.joinToString("|"),
                tx.note,
                tx.transferToAccount,
                tx.merchant,
                tx.counterparty,
                if (tx.excludeFromStats) "否" else "是",
                if (tx.excludeFromBudget) "否" else "是",
                tx.splits.joinToString("|") { "${it.account}:${money(it.amountCents)}" },
                Currency.of(currencyCode).code,
            )
            sb.append(cells.joinToString(",") { escapeCsv(it) }).append('\n')
        }
        return sb.toString()
    }

    private fun money(cents: Long): String =
        String.format(Locale.US, "%.2f", cents / 100.0)

    /** 含分隔符 / 引号（/ 换行）时整体加引号，内部引号翻倍 —— RFC 4180 的最小实现 */
    private fun escapeCsv(raw: String): String {
        val s = raw.replace("\r\n", " ").replace('\n', ' ').replace('\r', ' ')
        return if (s.any { it == ',' || it == '"' }) "\"" + s.replace("\"", "\"\"") + "\"" else s
    }

    // ── CSV 导入（通用格式）──
    fun parseCsv(csv: String): ImportResult {
        // 去掉导出时写的 BOM；按记录解析，备注里的换行不会被拆成两条
        val records = parseCsvRecords(csv).drop(1)
        val ok = mutableListOf<Transaction>()
        var failed = 0
        records.forEach { parts ->
            try {
                if (parts.size >= 4) {
                    val date = LocalDate.parse(parts[0].trim())
                    val type = when (parts[1].trim()) {
                        "收入" -> TransactionType.INCOME
                        "转账" -> TransactionType.TRANSFER
                        else -> TransactionType.EXPENSE
                    }
                    val categoryId = resolveCategoryId(parts[2].trim())
                    val amount = (parts[3].trim().toDoubleOrNull() ?: 0.0)
                    val account = if (parts.size > 4) parts[4].trim() else ""
                    val tags = if (parts.size > 5) parts[5].split("|").map { it.trim() }.filter { it.isNotBlank() } else emptyList()
                    val note = if (parts.size > 6) parts[6].trim() else ""
                    ok += Transaction(id = 0L, type = type, categoryId = categoryId, amountCents = (amount * 100).toLong(), note = note, account = account, tags = tags, date = date)
                } else failed++
            } catch (e: Exception) {
                failed++
            }
        }
        return ImportResult(ok, failed)
    }

    /**
     * 分类列兼容两种写法：优先按**分类 id**匹配，再按**分类名**匹配，都没有则原样保留。
     *
     * 手填 CSV 时用户写的是「餐饮」而不是内部 id「food」；若只认 id，
     * 手写导入会全部落到「其他」，模板也就失去意义。
     */
    private fun resolveCategoryId(raw: String): String {
        val all = CategoryCatalog.expenses + CategoryCatalog.incomes + CategoryCatalog.transfers
        return all.firstOrNull { it.id == raw }?.id
            ?: all.firstOrNull { it.name == raw }?.id
            ?: raw
    }

    /**
     * 支付宝的「交易分类」常是「餐饮美食」「交通出行」这类组合词，
     * 精确匹配目录名会全部落空；这里再做一次包含匹配，仍不命中才交给调用方兜底。
     */
    private fun resolveCategoryIdLoose(raw: String): String {
        val trimmed = raw.trim()
        if (trimmed.isEmpty()) return trimmed
        val all = CategoryCatalog.expenses + CategoryCatalog.incomes + CategoryCatalog.transfers
        all.firstOrNull { it.id == trimmed || it.name == trimmed }?.let { return it.id }
        all.firstOrNull {
            it.name.isNotBlank() && (trimmed.contains(it.name) || it.name.contains(trimmed))
        }?.let { return it.id }
        return trimmed
    }

    /**
     * 微信/支付宝账单的金额列 → 分。
     *
     * 导出文件里金额可能带 `¥`、千分位或空格；只 `removePrefix("¥")` 会让
     * `1,234.50` 解析失败变成 0 元账单，所以这里与服务端一致地清洗后再换算。
     */
    private fun parseMoneyCents(raw: String): Long {
        val cleaned = raw
            .replace("¥", "")
            .replace("￥", "")
            .replace(",", "")
            .replace("，", "")
            .replace("\u00A0", "")
            .replace(" ", "")
            .trim()
            .removePrefix("-")
            .removePrefix("−")
            .removePrefix("－")
            .removePrefix("+")
        val value = cleaned.toDoubleOrNull() ?: return 0L
        return kotlin.math.round(kotlin.math.abs(value) * 100).toLong()
    }

    // ── 微信账单 CSV 导入 ──
    fun parseWeChatCsv(csv: String): ImportResult {
        val records = parseCsvRecords(csv)
        val headerIndex = records.indexOfFirst { record -> record.any { it.contains("交易时间") } }
        if (headerIndex == -1) return ImportResult(emptyList(), records.size)

        // 列位置按表头找，不写死下标：微信不同版本的导出里「支付方式 / 当前状态」顺序会互换，
        // 写死会把「当前状态」当成账户名（账单上出现「支付成功」这种账户）
        val header = records[headerIndex]
        fun columnOf(vararg keys: String): Int {
            keys.forEach { key ->
                val index = header.indexOfFirst { it.contains(key) }
                if (index >= 0) return index
            }
            return -1
        }
        val timeCol = columnOf("交易时间").coerceAtLeast(0)
        val noteCol = columnOf("商品", "交易对方").let { if (it >= 0) it else 3 }
        val typeCol = columnOf("收/支", "收支").let { if (it >= 0) it else 4 }
        val amountCol = columnOf("金额").let { if (it >= 0) it else 5 }
        val accountCol = columnOf("支付方式").let { if (it >= 0) it else 6 }
        val requiredMax = maxOf(timeCol, noteCol, typeCol, amountCol)

        val ok = mutableListOf<Transaction>()
        var failed = 0
        for (i in (headerIndex + 1) until records.size) {
            try {
                val parts = records[i]
                if (parts.size <= requiredMax) {
                    failed++
                    continue
                }
                val date = LocalDate.parse(parts[timeCol].trim().substring(0, 10))
                val rawType = parts[typeCol].trim()
                val isIncome = rawType == "收入"
                val isExpense = rawType == "支出"
                // 「不计收支 / 其他」不能落成 TRANSFER：转账要求两端账户并联动余额，
                // 账单给不出转入账户，硬转会算错余额。按支出保留金额并标记不计统计。
                val type = if (isIncome) TransactionType.INCOME else TransactionType.EXPENSE
                val excludeFromStats = !isIncome && !isExpense
                val amountCents = parseMoneyCents(parts[amountCol].trim())
                if (amountCents <= 0L) {
                    failed++
                    continue
                }
                // 分类写的是中文名，必须转成分类 id 再落库；不计收支归「其他」而不是餐饮
                val categoryId = when {
                    isIncome -> resolveCategoryId("工资")
                    isExpense -> resolveCategoryId("餐饮")
                    else -> resolveCategoryId("其他")
                }
                val note = parts[noteCol].trim()
                val account = parts.getOrNull(accountCol)?.trim().orEmpty().ifBlank { "微信" }
                ok += Transaction(id = 0L, type = type, categoryId = categoryId, amountCents = amountCents, note = note, account = account, date = date, excludeFromStats = excludeFromStats)
            } catch (e: Exception) {
                failed++
            }
        }
        return ImportResult(ok, failed)
    }

    // ── 支付宝账单 CSV 导入 ──
    fun parseAlipayCsv(csv: String): ImportResult {
        val records = parseCsvRecords(csv)
        val headerIndex = records.indexOfFirst { record ->
            record.any { it.contains("交易时间") } || record.any { it.contains("交易号") }
        }
        if (headerIndex == -1) return ImportResult(emptyList(), records.size)

        // 列位置按表头找，不写死下标：支付宝不同版本 / 币种的列顺序会变，
        // 写死会把「收/支」当成金额、把「商品」当备注；找不到列名时再回退旧下标。
        val header = records[headerIndex]
        fun columnOf(vararg keys: String): Int {
            keys.forEach { key ->
                val index = header.indexOfFirst { it.contains(key) }
                if (index >= 0) return index
            }
            return -1
        }
        val timeCol = columnOf("交易时间", "付款时间", "交易创建时间").let { if (it >= 0) it else 2 }
        val noteCol = columnOf("商品说明", "商品名称", "商品", "交易对方").let { if (it >= 0) it else 8 }
        val amountCol = columnOf("金额").let { if (it >= 0) it else 9 }
        val typeCol = columnOf("收/支", "收支").let { if (it >= 0) it else 10 }
        val paymentCol = columnOf("收/付款方式", "付款方式")
        val tradeCatCol = columnOf("交易分类")
        val requiredMax = maxOf(timeCol, noteCol, amountCol, typeCol, paymentCol, tradeCatCol)

        val ok = mutableListOf<Transaction>()
        var failed = 0
        for (i in (headerIndex + 1) until records.size) {
            try {
                val parts = records[i]
                if (parts.size <= requiredMax) {
                    failed++
                    continue
                }
                val date = LocalDate.parse(parts[timeCol].trim().substring(0, 10))
                val rawType = parts[typeCol].trim()
                val isIncome = rawType == "收入"
                val isExpense = rawType == "支出"
                val type = if (isIncome) TransactionType.INCOME else TransactionType.EXPENSE
                val excludeFromStats = !isIncome && !isExpense
                val amountCents = parseMoneyCents(parts[amountCol].trim())
                if (amountCents <= 0L) {
                    failed++
                    continue
                }
                // 分类优先取「交易分类」（Tally 口径），命不中目录才按收支方向兜底；
                // 有交易分类但未命中目录时落「其他」，不擅自新建分类
                val rawCategory = if (tradeCatCol >= 0) parts[tradeCatCol].trim() else ""
                val mappedCategory = if (rawCategory.isNotBlank()) resolveCategoryIdLoose(rawCategory) else ""
                val categoryId = when {
                    mappedCategory.isNotBlank() && mappedCategory != rawCategory -> mappedCategory
                    rawCategory.isNotBlank() -> resolveCategoryId("其他")
                    isIncome -> resolveCategoryId("工资")
                    isExpense -> resolveCategoryId("餐饮")
                    else -> resolveCategoryId("其他")
                }
                val note = parts[noteCol].trim()
                val account = parts.getOrNull(paymentCol)?.trim().orEmpty().ifBlank { "支付宝" }
                ok += Transaction(id = 0L, type = type, categoryId = categoryId, amountCents = amountCents, note = note, account = account, date = date, excludeFromStats = excludeFromStats)
            } catch (e: Exception) {
                failed++
            }
        }
        return ImportResult(ok, failed)
    }

    // ── 本地备份（JSON，仅交易）──
    fun toBackupJson(transactions: List<Transaction>): String {
        val json = JSONArray()
        transactions.forEach { tx ->
            val obj = JSONObject()
            obj.put("date", tx.date.toString())
            obj.put("type", tx.type.name)
            obj.put("categoryId", tx.categoryId)
            obj.put("amountCents", tx.amountCents)
            obj.put("note", tx.note)
            obj.put("account", tx.account)
            obj.put("transferToAccount", tx.transferToAccount)
            // 借贷的对方资料与核销状态：不写的话恢复后「欠谁 / 怎么联系 / 哪个单位 / 还了没」全丢
            obj.put("counterparty", tx.counterparty)
            obj.put("counterpartyContact", tx.counterpartyContact)
            obj.put("counterpartyOrg", tx.counterpartyOrg)
            obj.put("reimburseState", tx.reimburseState.name)
            // 已退金额：退款挂在账单上（净额口径），不写的话恢复后统计/预算会按全额重新计支出。
            // refundOfId 是本库内 id 引用，跨库恢复必然失配，依旧不导出
            if (tx.refundedCents > 0L) obj.put("refundedCents", tx.refundedCents)
            // 组合付款拆分明细：不写的话恢复后组合付款会退化成单账户，余额口径随之错位
            if (tx.splits.isNotEmpty()) {
                obj.put(
                    "splits",
                    org.json.JSONArray().apply {
                        tx.splits.forEach { s ->
                            put(
                                org.json.JSONObject().apply {
                                    put("account", s.account)
                                    put("amountCents", s.amountCents)
                                },
                            )
                        }
                    },
                )
            }
            // 时分：-1 表示只记到天，不写进备份（老版本读不到也多一个无意义字段）
            if (tx.minuteOfDay >= 0) obj.put("minuteOfDay", tx.minuteOfDay)
            // 关联账单与 refundOfId 同理是库内 id 引用，跨库恢复必然失配，不导出
            // 记录方式不是 id 引用，可以原样带走（老备份没有该字段 → 按手动记账）
            if (tx.recordSource != RecordSource.MANUAL) obj.put("recordSource", tx.recordSource.name)
            obj.put("ledgerId", tx.ledgerId)
            val tagsArr = JSONArray()
            tx.tags.forEach { tagsArr.put(it) }
            obj.put("tags", tagsArr)
            json.put(obj)
        }
        return json.toString()
    }

    // ── 全量备份 ──
    //
    // 「完整备份」统一由 `backup/BackupManager.buildSnapshot()` 产出（配置 + 流水一份快照）。
    // 这里**刻意不再提供**只装流水 + 硬编码 settings（currency="CNY"/theme="light"）的
    // `toFullBackupJson`：那条导出路径换机后会丢掉分类、账户、账本、预算、模板、周期规则与偏好，
    // 而它恰恰是用户最常点的「导出备份」。宁可没有第二个实现，也别留一个看着全、实际缺一半的。

    // ── 备份 JSON 导入 ──
    fun parseBackupJson(jsonStr: String): ImportResult {
        val ok = mutableListOf<Transaction>()
        var failed = 0
        try {
            val arr = JSONArray(jsonStr)
            for (i in 0 until arr.length()) {
                try {
                    val obj = arr.getJSONObject(i)
                    val date = LocalDate.parse(obj.getString("date"))
                    val type = TransactionType.valueOf(obj.getString("type"))
                    val categoryId = obj.getString("categoryId")
                    val amountCents = obj.getLong("amountCents")
                    val note = obj.optString("note", "")
                    val account = obj.optString("account", "")
                    val tagsArr = obj.getJSONArray("tags")
                    val tags = (0 until tagsArr.length()).map { tagsArr.getString(it) }
                    // 读回 ledgerId：导出时写了、这里不读的话，恢复后所有流水都会落到当前账本。
                    // 老备份没有该字段时留空串，由调用方回退到用户选择的账本。
                    val ledgerId = obj.optString("ledgerId", "")
                    // 转账的转入账户：老备份没有该字段时留空串
                    val transferToAccount = obj.optString("transferToAccount", "")
                    // 借贷的对方资料 / 核销状态：老备份缺字段时给空串 / NONE
                    val counterparty = obj.optString("counterparty", "")
                    val counterpartyContact = obj.optString("counterpartyContact", "")
                    val counterpartyOrg = obj.optString("counterpartyOrg", "")
                    val reimburseState = runCatching {
                        com.iji.app.data.model.ReimburseState.valueOf(
                            obj.optString("reimburseState", "NONE"),
                        )
                    }.getOrDefault(com.iji.app.data.model.ReimburseState.NONE)
                    // 组合付款拆分：老备份没有该字段时为「无拆分」
                    val splitsArr = obj.optJSONArray("splits")
                    val splits = if (splitsArr == null) {
                        emptyList()
                    } else {
                        List(splitsArr.length()) { k ->
                            val s = splitsArr.getJSONObject(k)
                            com.iji.app.data.model.PaymentSplit(
                                account = s.optString("account"),
                                amountCents = s.optLong("amountCents"),
                            )
                        }.filter { it.account.isNotBlank() }
                    }
                    // 时分：老备份没有该字段 → -1（只记到天），不做"补 0 点"的猜测
                    val minuteOfDay = obj.optInt("minuteOfDay", -1)
                    // 已退金额：老备份没有该字段 → 0（无退款标注）
                    val refundedCents = obj.optLong("refundedCents", 0L)
                    // 记录方式：老备份没有该字段 → 手动记账
                    val recordSource = runCatching {
                        com.iji.app.data.model.RecordSource.valueOf(
                            obj.optString("recordSource", "MANUAL"),
                        )
                    }.getOrDefault(com.iji.app.data.model.RecordSource.MANUAL)
                    ok += Transaction(id = 0L, type = type, categoryId = categoryId, amountCents = amountCents, note = note, account = account, tags = tags, date = date, ledgerId = ledgerId, transferToAccount = transferToAccount, splits = splits, counterparty = counterparty, counterpartyContact = counterpartyContact, counterpartyOrg = counterpartyOrg, reimburseState = reimburseState, refundedCents = refundedCents, minuteOfDay = minuteOfDay, recordSource = recordSource)
                } catch (e: Exception) {
                    failed++
                }
            }
        } catch (e: Exception) {
            failed++ // 整体 JSON 损坏：已解析部分保留，标记一次失败
        }
        return ImportResult(ok, failed)
    }

    /** 解析 CSV 行：支持引号包裹、`""` 转义引号、字段内逗号 */
    private fun parseCsvLine(line: String): List<String> {
        val result = mutableListOf<String>()
        val sb = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < line.length) {
            val c = line[i]
            when {
                // 引号内的 "" 是一个字面引号
                c == '"' && inQuotes && i + 1 < line.length && line[i + 1] == '"' -> {
                    sb.append('"')
                    i++
                }
                c == '"' -> inQuotes = !inQuotes
                c == ',' && !inQuotes -> {
                    result.add(sb.toString())
                    sb.clear()
                }
                else -> sb.append(c)
            }
            i++
        }
        result.add(sb.toString())
        return result.map { it.trim() }
    }

    /**
     * 按记录解析整段 CSV（支持引号内换行）。
     *
     * 微信/支付宝的备注偶尔带换行；按行拆分会把一条记录拆成两条并导致列错位。
     * 与 `data.importer.parseCsvRecords` 同构，但本类不反向依赖导入包，保持独立。
     */
    private fun parseCsvRecords(text: String): List<List<String>> {
        val source = text.removePrefix("\uFEFF")
        val records = mutableListOf<List<String>>()
        var fields: MutableList<String> = mutableListOf()
        val field = StringBuilder()
        var inQuotes = false
        var i = 0
        while (i < source.length) {
            val c = source[i]
            when {
                c == '"' && inQuotes && i + 1 < source.length && source[i + 1] == '"' -> {
                    field.append('"')
                    i++
                }
                c == '"' -> inQuotes = !inQuotes
                c == ',' && !inQuotes -> {
                    fields.add(field.toString().trim())
                    field.setLength(0)
                }
                (c == '\n' || c == '\r') && !inQuotes -> {
                    if (c == '\r' && i + 1 < source.length && source[i + 1] == '\n') i++
                    fields.add(field.toString().trim())
                    field.setLength(0)
                    if (fields.any { it.isNotEmpty() }) records.add(fields)
                    fields = mutableListOf()
                }
                else -> field.append(c)
            }
            i++
        }
        if (field.isNotEmpty() || fields.isNotEmpty()) {
            fields.add(field.toString().trim())
            if (fields.any { it.isNotEmpty() }) records.add(fields)
        }
        return records
    }
}
