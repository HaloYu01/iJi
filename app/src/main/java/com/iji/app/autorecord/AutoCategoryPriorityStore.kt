package com.iji.app.autorecord

import android.content.Context
import com.iji.app.data.repository.SettingsRepository

/**
 * 分类建议的层级顺序与启停。
 *
 * 默认顺序与历史实现一致（历史 → 用户规则 → 内置 → AI → 默认）；
 * 用户在「记账规则」里拖拽或关掉某一层后，[AutoCategorySuggester] 严格按这里的配置执行。
 */
object AutoCategoryPriorityStore {

    const val HISTORY = "history"
    const val USER_RULE = "user_rule"
    const val BUILTIN = "builtin"
    const val AI = "ai"
    const val DEFAULT = "default"

    /** 默认顺序，从高到低 */
    val ALL = listOf(HISTORY, USER_RULE, BUILTIN, AI, DEFAULT)

    private const val KEY_ORDER = "auto_category_layer_order"
    private const val KEY_DISABLED = "auto_category_layer_disabled"

    fun label(layer: String): String = when (layer) {
        HISTORY -> "历史账单"
        USER_RULE -> "自定义规则"
        BUILTIN -> "内置关键词"
        AI -> "AI 建议"
        else -> "默认分类"
    }

    fun caption(layer: String): String = when (layer) {
        HISTORY -> "同商户沿用上次的分类"
        USER_RULE -> "下面列表里的关键词规则"
        BUILTIN -> "内置商户与关键词表"
        AI -> "调用 AI 判断，需开启 AI 配置"
        else -> "以上都没命中时的兜底"
    }

    /** 默认层是兜底：关掉后账单仍必须有分类，所以它是唯一不可关闭的一层 */
    fun canDisable(layer: String): Boolean = layer != DEFAULT

    fun order(context: Context): List<String> =
        normalize(SettingsRepository.getString(context, KEY_ORDER, "").split(','))

    fun setOrder(context: Context, order: List<String>) {
        SettingsRepository.setString(context, KEY_ORDER, normalize(order).joinToString(","))
    }

    fun disabled(context: Context): Set<String> =
        SettingsRepository.getString(context, KEY_DISABLED, "")
            .split(',')
            .filter { it.isNotBlank() }
            .toSet()

    fun setEnabled(context: Context, layer: String, enabled: Boolean) {
        val next = disabled(context).toMutableSet()
        if (enabled) next.remove(layer) else next.add(layer)
        SettingsRepository.setString(context, KEY_DISABLED, next.joinToString(","))
    }

    fun isEnabled(context: Context, layer: String): Boolean = layer !in disabled(context)

    /** 已存顺序可能缺项（旧版本 / 脏数据）：缺的按默认顺序补到末尾，未知项丢弃 */
    fun normalize(saved: List<String>): List<String> {
        val valid = saved.filter { it in ALL }.distinct()
        return valid + ALL.filterNot { it in valid }
    }
}
