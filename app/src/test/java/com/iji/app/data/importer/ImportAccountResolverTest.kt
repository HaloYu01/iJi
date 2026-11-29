package com.iji.app.data.importer

import org.junit.Assert.assertEquals
import org.junit.Test

/**
 * 导入自动建账户的纯计算：与 AccountRepository.existsByName 同一口径（去空格精确匹配），
 * ViewModel 只负责把结果落库。
 */
class ImportAccountResolverTest {

    @Test
    fun usedAccountNames_batchOverrideIgnoresRowAccounts() {
        val used = ImportAccountResolver.usedAccountNames(
            "默认账户",
            listOf("微信零钱", "招商银行"),
        )
        assertEquals(listOf("默认账户"), used)
    }

    @Test
    fun usedAccountNames_blankBatchUsesRowAccounts() {
        val used = ImportAccountResolver.usedAccountNames(
            "",
            listOf("微信零钱", " 招商银行 ", "", "微信零钱"),
        )
        assertEquals(listOf("微信零钱", "招商银行"), used)
    }

    @Test
    fun missingAccounts_keepsOrderAndFiltersExisting() {
        val missing = ImportAccountResolver.missingAccounts(
            listOf("微信零钱", "招商银行", "零钱通", "支付宝"),
            listOf(" 招商银行", "支付宝"),
        )
        assertEquals(listOf("微信零钱", "零钱通"), missing)
    }

    @Test
    fun missingAccounts_allExistReturnsEmpty() {
        val missing = ImportAccountResolver.missingAccounts(
            listOf("微信零钱", "招商银行"),
            listOf("招商银行", "微信零钱"),
        )
        assertEquals(emptyList<String>(), missing)
    }

    @Test
    fun distinctNames_exactMatchNotCaseInsensitive() {
        // 资产页重名判定是精确匹配，「Bank」与「bank」是两个账户 —— 保持同一口径
        val names = ImportAccountResolver.distinctNames(listOf("Bank", "bank"))
        assertEquals(listOf("Bank", "bank"), names)
    }

    @Test
    fun distinctNames_skipsBlankAndTrims() {
        assertEquals(listOf("零钱"), ImportAccountResolver.distinctNames(listOf("  ", " 零钱 ", "")))
    }
}
