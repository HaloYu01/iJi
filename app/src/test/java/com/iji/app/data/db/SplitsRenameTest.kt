package com.iji.app.data.db

import org.json.JSONArray
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/**
 * 账户改名级联中「组合付款拆分 JSON 重写」的纯逻辑单测。
 *
 * 锁定三件事：
 * 1. 整字段精确匹配才替换——「微信」不能误改「微信零钱」的前缀（SQL REPLACE 做不到）；
 * 2. 无需改动（无匹配 / 空串 / 损坏 JSON / 新旧同名）一律返回 null，调用方跳过写库；
 * 3. 金额与其余拆分项原样保留，含逗号 / 引号的账户名经 JSON 往返不丢。
 */
class SplitsRenameTest {

    private fun splits(vararg pairs: Pair<String, Long>): String =
        JSONArray().apply {
            pairs.forEach { (account, cents) ->
                put(
                    org.json.JSONObject().apply {
                        put("account", account)
                        put("amountCents", cents)
                    },
                )
            }
        }.toString()

    private fun accountsOf(raw: String): List<Pair<String, Long>> {
        val arr = JSONArray(raw)
        return List(arr.length()) { i ->
            val o = arr.getJSONObject(i)
            o.getString("account") to o.getLong("amountCents")
        }
    }

    @Test
    fun renamesExactMatch() {
        val raw = splits("微信零钱" to 250L)
        val out = renameAccountInSplits(raw, "微信零钱", "微信")
        assertEquals(listOf("微信" to 250L), accountsOf(out!!))
    }

    @Test
    fun doesNotTouchSubstringNames() {
        // 旧名「微信」是新名「微信零钱」的前缀：反向改名时不能把「微信零钱」也改掉
        val raw = splits("微信零钱" to 250L, "微信" to 100L)
        val out = renameAccountInSplits(raw, "微信", "零钱通")
        assertEquals(listOf("微信零钱" to 250L, "零钱通" to 100L), accountsOf(out!!))
    }

    @Test
    fun renamesAllMatchingEntriesAndKeepsOthers() {
        val raw = splits("微信零钱" to 250L, "支付宝" to 300L, "微信零钱" to 50L)
        val out = renameAccountInSplits(raw, "微信零钱", "微信支付")
        assertEquals(
            listOf("微信支付" to 250L, "支付宝" to 300L, "微信支付" to 50L),
            accountsOf(out!!),
        )
    }

    @Test
    fun returnsNullWhenNoMatch() {
        assertNull(renameAccountInSplits(splits("支付宝" to 300L), "微信零钱", "微信"))
    }

    @Test
    fun returnsNullOnBlankOrCorruptInput() {
        assertNull(renameAccountInSplits("", "微信零钱", "微信"))
        assertNull(renameAccountInSplits("   ", "微信零钱", "微信"))
        assertNull(renameAccountInSplits("not json", "微信零钱", "微信"))
        assertNull(renameAccountInSplits("[{\"account\":", "微信零钱", "微信"))
    }

    @Test
    fun returnsNullWhenNamesIdentical() {
        assertNull(renameAccountInSplits(splits("微信零钱" to 250L), "微信零钱", "微信零钱"))
    }

    @Test
    fun preservesNamesWithCommaAndQuotes() {
        val tricky = "招行,储蓄卡\"1234\""
        val raw = splits(tricky to 888L, "微信零钱" to 1L)
        val out = renameAccountInSplits(raw, "微信零钱", "微信")
        assertEquals(listOf(tricky to 888L, "微信" to 1L), accountsOf(out!!))
    }
}