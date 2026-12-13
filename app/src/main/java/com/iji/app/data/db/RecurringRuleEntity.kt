package com.iji.app.data.db

import androidx.room.Entity
import androidx.room.PrimaryKey

/** 周期记账规则表：nextRunDate 以 epochDay 存储 */
@Entity(tableName = "recurring_rules")
data class RecurringRuleEntity(
    @PrimaryKey val id: Long,
    val type: String,
    val categoryId: String,
    val amountCents: Long,
    val note: String,
    val account: String,
    /** 转账的转入账户（仅 TRANSFER 有值）；存量行空串 = 非转账 */
    val toAccount: String = "",
    /** 标签，逗号分隔（与 transactions.tags 同口径） */
    val tags: String = "",
    /** 不计入收支 / 预算；生成交易时透传给 transactions 的同名列 */
    val excludeFromStats: Boolean = false,
    val excludeFromBudget: Boolean = false,
    val freq: String,
    val nextRunDate: Long,
    val enabled: Boolean,
    /** 所属账本；v13 存量数据默认落在「默认账本」 */
    val ledgerId: String = "默认账本",
)
