package com.iji.app.data.importer

import com.iji.app.data.model.TransactionType
import java.time.LocalDate

/**
 * 解析器输出的中间行：只保留与落库相关、且各来源能对齐的字段。
 *
 * 之所以不直接产出 [com.iji.app.data.model.Transaction]，是因为分类映射、未命中原名沉淀到
 * tags、金额校验这些「收尾规则」必须集中一处，否则每加一个来源就要复制一遍。
 */
data class RawBillRow(
    val date: LocalDate,
    /** 当天的第几分钟；-1 表示来源只有日期、没有时分 */
    val minuteOfDay: Int,
    val type: TransactionType,
    /** 已换算成「分」并对齐正负号 */
    val amountCents: Long,
    val category: String = "",
    val subCategory: String = "",
    val account: String = "",
    val note: String = "",
    val merchant: String = "",
    /** 不计收支 / 转账：保留金额但不进入收支统计 */
    val excludeFromStats: Boolean = false,
)
/** 收支方向的统一归一结果：类型 + 是否不计入统计。 */
internal data class BillTypeInfo(val type: TransactionType, val excludeFromStats: Boolean = false)

/**
 * 各来源「收支」列的统一解释。
 *
 * 「不计收支 / 转账 / 内部调拨」不直接落 TRANSFER：本项目的转账要求两端账户并联动余额，
 * 外部账单给不出转入账户，硬落转账会把余额算错。改为支出方向 + 标记不计统计，金额仍保留。
 */
internal fun mapBillType(raw: String): BillTypeInfo {
    val s = raw.trim()
    return when {
        s.contains("收入") || s == "收" || s.contains("入账") -> BillTypeInfo(TransactionType.INCOME)
        s.contains("不计") || s == "/" || s.contains("转账") || s.contains("内部") ->
            BillTypeInfo(TransactionType.EXPENSE, excludeFromStats = true)
        else -> BillTypeInfo(TransactionType.EXPENSE)
    }
}