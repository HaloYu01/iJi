package com.iji.app.data.db

import org.json.JSONArray

/**
 * 账户改名时重写组合付款拆分 JSON（`[{account, amountCents}]`）里的账户名。
 *
 * 拆分里的账户名是自由文本（可能含逗号 / 引号 / 百分号），不能用 SQL REPLACE 按子串替换——
 * 那会把「微信」误改成「微信零钱」的前缀。这里解析 JSON 后**整字段精确相等**才替换。
 *
 * @return 重写后的 JSON；无需改动（无匹配 / 空串 / 内容损坏 / 新旧同名）时返回 null，
 *         调用方据此跳过 UPDATE，避免无意义写库触发 Flow 重查。
 */
internal fun renameAccountInSplits(raw: String, oldName: String, newName: String): String? {
    if (raw.isBlank() || oldName == newName || oldName.isBlank()) return null
    return runCatching {
        val arr = JSONArray(raw)
        var changed = false
        for (i in 0 until arr.length()) {
            val o = arr.optJSONObject(i) ?: continue
            if (o.optString("account") == oldName) {
                o.put("account", newName)
                changed = true
            }
        }
        if (changed) arr.toString() else null
    }.getOrNull()
}