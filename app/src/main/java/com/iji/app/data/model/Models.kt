package com.iji.app.data.model

import java.time.LocalDate

/** 收支类型 */
enum class TransactionType {
    EXPENSE, INCOME, TRANSFER
}

/**
 * 记账分类。
 * 颜色以 Long 形式存 0xAARRGGBB，UI 层负责渲染；图标按 categoryId 在 UI 层映射。
 * parentId 为空表示一级分类，有值表示该分类是某个一级分类的子分类。
 */
data class Category(
    val id: String,
    val name: String,
    val color: Long,
    val type: TransactionType,
    val parentId: String? = null,
    /**
     * 同层级内的展示顺序（一级分类、每个父下的二级分类各自从 0 连续编号）。
     * 排序只改这个字段，**id 永远不变**，因此账单 / 预算 / 周期规则的引用不会因排序失效。
     */
    val sortOrder: Int = 0,
    /**
     * 是否为「出厂分类」。**只用于「恢复默认分类」时决定初始集合**，
     * 不再作为编辑/删除的权限门槛——出厂分类同样可改名、可删除。
     */
    val builtin: Boolean = false,
    /**
     * 系统语义标记（如 `borrow` / `lend` / `transfer`）。
     *
     * 借贷等业务过去靠 id 前缀（`lend-` / `borrow-`）判断，用户改名不影响、但重建分类就会断。
     * 现在优先看该标记（子分类向上继承父级语义）。
     */
    val semantic: String? = null,
)

/**
 * 一笔账单。金额以「分」存储，避免浮点误差；
 * 账户为内置账户之一，标签为可自定义的字符串列表。
 */
/**
 * 记录方式：这笔账是怎么进到库里的。
 *
 * 用来区分「自己手记」与「系统识别后确认」，排查对账差异时第一眼看的就是它；
 * 老数据与未知来源统一按 [MANUAL]，不臆造更细的来源。
 */
enum class RecordSource {
    /** 手动记账：记一笔面板手填 */
    MANUAL,
    /** 全自动记账：全自动工作流识别后落库 */
    AUTO,
    /** 半自动记账：主动识屏 / 悬浮窗确认后落库 */
    SEMI_AUTO,
    /** 周期记账：由周期规则自动生成 */
    RECURRING,
    /** 批量导入：CSV / 备份 / 截图批量 */
    IMPORT,
    ;

    val label: String
        get() = when (this) {
            MANUAL -> "手动记账"
            AUTO -> "全自动记账"
            SEMI_AUTO -> "半自动记账"
            RECURRING -> "周期记账"
            IMPORT -> "批量导入"
        }
}

/**
 * 垫付 / 借款状态：用于应收应付追踪（最容易丢钱的一段）。
 *
 * - [NONE]：普通交易，不涉及应收应付（**在借入 / 借出分类下按 [PENDING] 对待**，
 *   见 `ui/assets/BorrowOrderFlow.kt`：用户不一定会在「更多」里补填状态）
 * - [PENDING]：钱已付出但尚未收回（垫付、借出），或借入的钱尚未归还，计入「待收回 / 待归还」
 * - [PENDING_CONFIRM]：一方已经还款 / 收款，等待另一方确认。借出时 = 对方已还、等我确认到账；
 *   借入时 = 我已归还、等对方确认。确认后落 [SETTLED]，撤销则回到 [PENDING]
 * - [SETTLED]：款项已收回 / 已归还 / 已报销到账（核销）
 */
enum class ReimburseState {
    NONE,
    PENDING,
    PENDING_CONFIRM,
    SETTLED,
    ;

    /** 钱还没真正结清：待收回 / 待归还 / 待确认都算未结清（汇总与分组用这个口径） */
    val isOpen: Boolean get() = this == PENDING || this == PENDING_CONFIRM
}

/** 报销 / 垫付状态的展示文案：记一笔面板、账单详情、核销页共用一份，避免文案口径漂移 */
val ReimburseState.label: String
    get() = when (this) {
        ReimburseState.NONE -> "不涉及"
        ReimburseState.PENDING -> "待处理"
        ReimburseState.PENDING_CONFIRM -> "待确认"
        ReimburseState.SETTLED -> "已结清"
    }

/**
 * 旧数据回填：布尔标记打开但状态为 NONE 的「幽灵报销」（旧详情页开关只写布尔），
 * 统一按 [PENDING] 回填，否则核销页看不见这笔钱。状态已有值的行（借入 / 借出）
 * 不在此列。`MIGRATION_29_30` 用 SQL 落同一条规则，这里供单测锁定口径。
 */
fun legacyReimburseBackfill(reimburse: Boolean, state: ReimburseState): ReimburseState? =
    if (reimburse && state == ReimburseState.NONE) ReimburseState.PENDING else null

data class Transaction(
    val id: Long,
    val type: TransactionType,
    val categoryId: String,
    val amountCents: Long,
    val note: String = "",
    val account: String = "",
    val tags: List<String> = emptyList(),
    val date: LocalDate = LocalDate.now(),
    val ledgerId: String = "默认账本",
    /**
     * 商家 / 收款方。**与 note 分开存**：note 是自由文本，无法稳定聚合；
     * 有了这个字段才能回答"今年在星巴克花了多少"这类消费归因问题。
     */
    val merchant: String = "",
    /** 是否已与银行/支付账单核对过（对账用） */
    val reconciled: Boolean = false,
    /** 垫付 / 借款状态（[ReimburseState]） */
    val reimburseState: ReimburseState = ReimburseState.NONE,
    /** 对方：借款人 / 被垫付人 / 报销归属项目，用于按人归集与核销 */
    val counterparty: String = "",
    /** 不计入收支统计（如报销款、转账、内部调拨等） */
    val excludeFromStats: Boolean = false,
    /** 不计入预算（仅影响预算进度，仍计入收支统计） */
    val excludeFromBudget: Boolean = false,
    /** 报销标记：由 [reimburseState] 推导（≠ NONE 即 true），写库方不得单独设置；账单行徽章用它 */
    val reimburse: Boolean = false,
    /** 优惠金额（分）；实付 = amountCents，原价 = amountCents + discountCents */
    val discountCents: Long = 0L,
    /** 附件图片 URI 列表（持久化权限后保存） */
    val attachments: List<String> = emptyList(),
    /**
     * 转账的**转入账户**；仅 [TransactionType.TRANSFER] 有值，[account] 即转出账户。
     *
     * 放在末尾是为了不打断既有位置参数调用方（mock 数据、历史构造）。
     */
    val transferToAccount: String = "",
    /**
     * 组合付款的拆分明细；非空即表示这笔账由**多个账户**共同支付（如信用卡 + 储蓄卡分摊）。
     *
     * 此时 [account] 退化为「首选账户」（约定等于 `splits.first().account`），仅用于列表展示；
     * 余额联动以本列表为准，不再重复计入 [account]。
     * 各分账金额之和应当等于 [amountCents]（由写入方保证）。
     */
    val splits: List<PaymentSplit> = emptyList(),
    /** 已退金额（分，正数）：退款直接标注在原账单上，统计/预算/余额一律用 [netCents]；仅支出有语义 */
    val refundedCents: Long = 0L,
    /**
     * 已废弃：旧「退款单 → 原账单」关联（退款曾是一笔负数支出，v26 起改为挂原账单）。
     * 不再写入、不再参与聚合；列保留是为了不做破坏性 schema 变更，历史值仅存档。
     */
    val refundOfId: Long = 0L,
    /**
     * 对方联系方式（电话 / 微信…）。与 [counterparty] 一起构成借入借出的「对方资料」。
     *
     * 放在末尾是为了不打断既有位置参数调用方（mock 数据、历史构造）。
     */
    val counterpartyContact: String = "",
    /** 对方单位名称（借入借出的「对方资料」） */
    val counterpartyOrg: String = "",
    /**
     * 当天的第几分钟（0..1439）；**-1 = 未指定时间**，表示只记到「天」。
     *
     * 记账面板多数场景只需要日期（识屏、语音、手动记一笔），硬塞一个时间反而是噪声；
     * 所以默认 -1，只有明确选过时分的入口（识屏详细卡片）才写入。
     */
    val minuteOfDay: Int = -1,
    /** 记录方式（见 [RecordSource]）；只描述入库路径，不参与任何金额聚合 */
    val recordSource: RecordSource = RecordSource.MANUAL,
    /**
     * 关联账单 id 列表（相互关联，双向维护）。
     *
     * 用于把「同一件事」的多笔账串起来（退款与原消费、分期各期、报销与垫付…），
     * **不参与任何金额聚合**：只是导航入口，避免为查一笔账翻整个列表。
     */
    val relatedIds: List<Long> = emptyList(),
    /**
     * 转账手续费（分，正数）；仅 [TransactionType.TRANSFER] 有语义。
     * 从**转出账户**额外扣除：转出减 amountCents + feeCents，转入加 amountCents；
     * 不参与收支统计（转账本就不计入），只影响余额。
     *
     * 放在末尾是为了不打断既有位置参数调用方（mock 数据、历史构造）。
     */
    val feeCents: Long = 0L,
)

/**
 * 净额 = 金额 − 已退部分：退款直接标注在原支出账单上（[Transaction.refundedCents]），
 * 统计 / 预算 / 余额一律按它聚合。非支出类型没有退款语义，恒等于 [Transaction.amountCents]。
 */
val Transaction.netCents: Long
    get() = if (type == TransactionType.EXPENSE) amountCents - refundedCents else amountCents

/**
 * 组合付款的单笔分账：从 [account] 支出（或收入）[amountCents] 分。
 *
 * 账户仍以**名称**为键，与项目现有做法一致（内置账户是常量、资产账户用名称关联）。
 */
data class PaymentSplit(
    val account: String = "",
    val amountCents: Long = 0L,
)

/** 内置账户（记账面板可选账户，简表） */
object Accounts {
    val all = listOf("现金", "银行卡", "支付宝", "微信")
}

/**
 * 资产账户（资产页）：微信 / 支付宝 / 主流银行等。
 * iconKey 对应 AccountCatalog 中的图标类型；金额以「分」存储。
 */
/**
 * 资产账户（资产页）。
 * [category] 为 [AccountType] 的枚举名（BANK / ONLINE …），**存量账户为空串**，
 * 判分类一律走 `AccountType.ofAccount(category, iconKey, name)`，别直接当分类用。
 */
data class Account(
    val id: Long,
    val name: String,
    val subName: String = "",
    val iconKey: String,
    val balanceCents: Long = 0L,
    val includeInNetWorth: Boolean = true,
    val category: String = "",
    val hidden: Boolean = false,
    /** 同类别内的展示顺序（资产页拖动排序的结果）；新建账户统一排最后 */
    val sortOrder: Int = Int.MAX_VALUE,
)

/** 内置常用标签（记账面板可多选，也支持自定义输入） */
object PresetTags {
    val all = listOf("餐饮", "交通", "购物", "工作", "学习", "生活", "旅行", "人情", "医疗", "娱乐")

    /** 标签默认颜色映射（与分类出厂色同一套高饱和原版） */
    val colors = mapOf(
        "餐饮" to 0xFFFF6B35,
        "交通" to 0xFF3B82F6,
        "购物" to 0xFF8B5CF6,
        "工作" to 0xFF6366F1,
        "学习" to 0xFF06B6D4,
        "生活" to 0xFF10B981,
        "旅行" to 0xFF0EA5E9,
        "人情" to 0xFFF43F5E,
        "医疗" to 0xFFEF4444,
        "娱乐" to 0xFFEC4899,
    )

    /** 获取标签颜色，未设置返回灰色 */
    fun colorOf(tag: String): Long = colors[tag] ?: 0xFF9CA3AF
}

/** 周期记账频率 */
enum class RecurrenceFreq { DAILY, WEEKLY, MONTHLY, YEARLY }

/** 按频率把日期顺延一个周期（周期引擎与编辑页改频率联动共用同一口径） */
fun RecurrenceFreq.advance(date: LocalDate): LocalDate = when (this) {
    RecurrenceFreq.DAILY -> date.plusDays(1)
    RecurrenceFreq.WEEKLY -> date.plusWeeks(1)
    RecurrenceFreq.MONTHLY -> date.plusMonths(1)
    RecurrenceFreq.YEARLY -> date.plusYears(1)
}

/** 周期记账规则：自动按频率生成交易 */
data class RecurringRule(
    val id: Long = 0L,
    val type: TransactionType,
    val categoryId: String,
    val amountCents: Long,
    val note: String = "",
    val account: String = "",
    /** 转账的转入账户；仅 [TransactionType.TRANSFER] 有值，[account] 即转出账户 */
    val toAccount: String = "",
    val tags: List<String> = emptyList(),
    /** 不计入收支统计；转账生成的账单天然不计入，无此开关 */
    val excludeFromStats: Boolean = false,
    /** 不计入预算（仍计入收支） */
    val excludeFromBudget: Boolean = false,
    val freq: RecurrenceFreq,
    val nextRunDate: LocalDate, // 下次自动生成日期
    val enabled: Boolean = true,
    /**
     * 规则所属账本。**必须有**：否则"每月房租"会在生成时落到当时打开的账本，
     * 房租被记到工作账本这类错位就是这么来的。
     */
    val ledgerId: String = "默认账本",
)
