package com.iji.app.data.importer

import com.iji.app.data.model.TransactionType
import com.iji.app.data.repository.CategoryCatalog
import com.iji.app.data.repository.CategoryDefaults

/**
 * 外部账单分类名 → 本项目分类 id 的粗粒度映射。
 *
 * 第三方 App 的分类体系与本项目不可能一一对应：这里只做「常见词 → 最近目录项」。
 * 未命中的原名不新建分类（免得导入一次就把用户分类体系灌满），由
 * [ExternalBillNormalizer] 写进 tags 保留，既不丢信息也不污染目录。
 */
object CategoryNameMapper {

    private data class Rule(val keywords: List<String>, val target: String)

    private val EXPENSE_RULES = listOf(
        Rule(listOf("早餐", "早饭"), "早餐"),
        Rule(listOf("午餐", "晚饭", "正餐", "三餐", "餐饮", "吃饭", "食堂", "快餐", "food"), "餐饮"),
        Rule(listOf("零食", "小吃", "夜宵", "宵夜", "烧烤"), "零食"),
        Rule(listOf("饮品", "饮料", "奶茶", "咖啡", "水吧"), "饮品"),
        Rule(listOf("食材", "买菜", "菜市场", "生鲜"), "食材"),
        Rule(listOf("水果"), "水果"),
        Rule(listOf("外卖"), "外卖"),
        Rule(listOf("交通", "出行", "通勤", "地铁", "公交", "打车", "滴滴", "出租车", "加油", "停车", "火车", "高铁"), "交通"),
        Rule(listOf("购物", "淘宝", "京东", "拼多多", "网购"), "购物"),
        Rule(listOf("服饰", "衣服", "鞋", "包包", "美妆", "化妆"), "服饰"),
        Rule(listOf("日用", "家居", "超市"), "日用品"),
        Rule(listOf("数码", "电子"), "数码"),
        Rule(listOf("居住", "房租", "租房", "房贷"), "居住"),
        Rule(listOf("水电", "电费", "水费", "燃气", "煤气", "物业", "宽带", "话费", "通讯"), "居住"),
        Rule(listOf("娱乐", "游戏", "电影", "KTV", "唱歌", "演出", "运动", "健身"), "娱乐"),
        Rule(listOf("医疗", "看病", "医院", "门诊", "药品", "保健"), "医疗"),
        Rule(listOf("教育", "学费", "培训", "课程", "书本", "书籍", "学习"), "教育"),
        Rule(listOf("人情", "红包", "礼物", "请客", "喜事", "份子"), "人情"),
        Rule(listOf("旅行", "旅游", "酒店", "住宿", "门票", "机票"), "旅行"),
        Rule(listOf("借出", "借款", "还钱"), "借出"),
        Rule(listOf("其他", "其它"), "其他"),
    )

    private val INCOME_RULES = listOf(
        Rule(listOf("工资", "薪水", "薪资"), "工资"),
        Rule(listOf("奖金", "年终"), "奖金"),
        Rule(listOf("津贴", "补贴"), "津贴"),
        Rule(listOf("理财", "利息", "分红", "基金", "股票", "收益"), "理财"),
        Rule(listOf("红包"), "红包"),
        Rule(listOf("报销"), "报销"),
        Rule(listOf("借入", "收款"), "借入"),
        Rule(listOf("其他", "其它"), "其他"),
    )

    /** 子分类优先于一级分类匹配（子类更精确）；都未命中则落到该类型的「其他」。 */
    fun map(category: String, subCategory: String, type: TransactionType): String {
        val names = listOf(subCategory, category).filter { it.isNotBlank() }
        for (name in names) {
            directMatch(name, type)?.let { return it }
            ruleTarget(name, type)?.let { target -> directMatch(target, type)?.let { return it } }
        }
        return CategoryDefaults.fallbackId(type)
    }

    /** 该分类名是否没能映射到任何目录项（需要把原名塞进 tags 保留）。 */
    fun isUnmapped(name: String, type: TransactionType): Boolean {
        val trimmed = name.trim()
        if (trimmed.isEmpty()) return false
        if (trimmed in NEUTRAL_NAMES) return false
        return directMatch(trimmed, type) == null && ruleTarget(trimmed, type) == null
    }

    private val NEUTRAL_NAMES = setOf("其他", "其它", "未分类", "不计收支", "转账")

    private fun directMatch(name: String, type: TransactionType): String? {
        val catalog = when (type) {
            TransactionType.INCOME -> CategoryCatalog.incomes
            TransactionType.TRANSFER -> CategoryCatalog.transfers
            TransactionType.EXPENSE -> CategoryCatalog.expenses
        }
        val trimmed = name.trim()
        return catalog.firstOrNull { it.name == trimmed }?.id
    }

    private fun ruleTarget(name: String, type: TransactionType): String? {
        val pool = if (type == TransactionType.INCOME) INCOME_RULES else EXPENSE_RULES
        return pool.firstOrNull { rule -> rule.keywords.any { key -> name.contains(key, ignoreCase = true) } }?.target
    }
}