package com.iji.app.data.importer

import com.iji.app.data.model.Transaction
import com.iji.app.data.repository.BackupRepository

/**
 * 把各来源的 [RawBillRow] 收口成可落库的 [Transaction]。
 *
 * 只做三件事：金额为 0 的行计失败并丢弃、分类名映射成 id、未命中的原名进 tags。
 * 账户保持来源原文（本项目账户是字符串，预览页还能整批覆盖），不自动建账户。
 */
object ExternalBillNormalizer {

    fun toResult(rows: List<RawBillRow>): BackupRepository.ImportResult {
        val ok = ArrayList<Transaction>(rows.size)
        var failed = 0
        for (row in rows) {
            if (row.amountCents <= 0L) {
                failed++
                continue
            }
            val tags = ArrayList<String>(2)
            if (CategoryNameMapper.isUnmapped(row.category, row.type)) {
                row.category.trim().takeIf { it.isNotEmpty() }?.let { tags += it }
            }
            if (CategoryNameMapper.isUnmapped(row.subCategory, row.type)) {
                row.subCategory.trim().takeIf { it.isNotEmpty() && it !in tags }?.let { tags += it }
            }
            ok += Transaction(
                id = 0L,
                type = row.type,
                categoryId = CategoryNameMapper.map(row.category, row.subCategory, row.type),
                amountCents = row.amountCents,
                note = row.note,
                account = row.account,
                tags = tags,
                date = row.date,
                merchant = row.merchant,
                excludeFromStats = row.excludeFromStats,
                minuteOfDay = row.minuteOfDay,
            )
        }
        return BackupRepository.ImportResult(ok, failed)
    }
}