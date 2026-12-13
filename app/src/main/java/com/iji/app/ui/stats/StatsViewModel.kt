package com.iji.app.ui.stats

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.iji.app.CategoryStat
import com.iji.app.MainViewModel
import com.iji.app.data.model.MonthStart
import com.iji.app.data.model.Transaction
import com.iji.app.data.model.netCents
import com.iji.app.data.model.TransactionType
import com.iji.app.data.model.WeekStart
import com.iji.app.data.repository.CategoryCatalog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Year
import java.time.YearMonth

/** 统计维度：周 / 月 / 年。切换后「当期」数据（收支概览、分类构成）同步换口径。 */
enum class StatsDimension(val label: String) {
    WEEK("周"),
    MONTH("月"),
    YEAR("年"),
}

/** 闭区间日期范围 */
data class DateRange(val start: LocalDate, val end: LocalDate) {
    operator fun contains(date: LocalDate): Boolean = !date.isBefore(start) && !date.isAfter(end)
}

/**
 * 「当期」统计口径：收支概览与分类构成共用这一份数据。
 *
 * 为什么要单独算、而不是复用 [MainViewModel.monthUiState]：那个状态只认 `selectedMonth`，
 * 切到「周 / 年」后数字不会变（旧实现的假交互）。这里按维度真正取区间，
 * 保证一屏之内所有卡片说的是同一个时间段。
 */
data class PeriodStats(
    /** 净支出：支出扣除挂在账单上的已退金额，与首页/概览一致 */
    val expenseCents: Long = 0L,
    val incomeCents: Long = 0L,
    /** 上一期支出（周→上周 / 月→上月 / 年→去年），仅用于环比，不做展示口径 */
    val prevExpenseCents: Long = 0L,
    /** 上一期收入（口径同上）：AI 小结算收入环比用 */
    val prevIncomeCents: Long = 0L,
    /** 分类构成：只保留净额 > 0 的分类（净退款分类不是"花在哪"，会让占比失真） */
    val byCategory: List<CategoryStat> = emptyList(),
    /** 同一份支出按**一级分类**归并；账单多用二级分类时，这里才看得出"餐饮一共花了多少" */
    val byParentCategory: List<CategoryStat> = emptyList(),
    /** [byCategory] 的合计，环形图/占比的分母；与 [expenseCents] 同口径（已含退款净额） */
    val categoryExpenseCents: Long = 0L,
    val billCount: Int = 0,
    /** 支出笔数（不含收入/转账）：算笔均用 */
    val expenseCount: Int = 0,
    val range: DateRange? = null,
)

/**
 * 图表页专属 ViewModel：持有本屏局部 UI 状态（维度），
 * 共享数据（流水 / 趋势 / 日期导航）委托给 App 级 MainViewModel。
 *
 * 所有聚合都在 [Dispatchers.Default] 上做：区间过滤是 O(n)，不要在 UI 线程重扫。
 */
class StatsViewModel(private val app: MainViewModel) : ViewModel() {

    private val _dimension = MutableStateFlow(StatsDimension.MONTH)
    val dimension: StateFlow<StatsDimension> = _dimension
    fun setDimension(dimension: StatsDimension) { _dimension.value = dimension }

    val selectedWeek = app.selectedWeek
    val selectedMonth = app.selectedMonth
    val selectedYear = app.selectedYear

    /** 周起点（1=周一/6=周六/7=周日）：StatsScreen 按落盘设置推入，变化即重算当期 */
    private val _weekStartDay = MutableStateFlow(WeekStart.MONDAY)
    fun setWeekStartDay(day: Int) { _weekStartDay.value = day }

    /** 月起点（1=自然月）：StatsScreen 按落盘设置推入，变化即重算当期 */
    private val _monthStartDay = MutableStateFlow(MonthStart.DEFAULT)
    fun setMonthStartDay(day: Int) { _monthStartDay.value = day }

    /** 当前维度 + 日期导航下的当期统计（收支 / 分类 / 环比基数） */
    // combine 的类型化重载最多收 5 个流，这里 6 个：内层先归并日期锚点
    val periodStats: StateFlow<PeriodStats> =
        combine(
            combine(
                app.transactions,
                _dimension,
                app.selectedMonth,
                app.selectedWeek,
                app.selectedYear,
            ) { list, dimension, month, week, year ->
                PeriodInputs(list, dimension, month, week, year)
            },
            _weekStartDay,
            _monthStartDay,
        ) { inputs, weekStartDay, monthStartDay ->
            buildPeriod(
                inputs.list, inputs.dimension, inputs.month, inputs.week, inputs.year,
                weekStartDay, monthStartDay,
            )
        }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PeriodStats())

    /**
     * 趋势与「当期」共用顶部时间选择器（维度 + 日期导航），卡内不再有独立范围：
     * 年→12 个月柱，月→当月每日柱，周→本周 7 日柱（起点跟随周起点设置）。
     */
    val trend: StateFlow<List<TrendBucket>> =
        combine(
            combine(
                app.transactions,
                _dimension,
                app.selectedMonth,
                app.selectedWeek,
                app.selectedYear,
            ) { list, dimension, month, week, year ->
                PeriodInputs(list, dimension, month, week, year)
            },
            _weekStartDay,
            _monthStartDay,
        ) { inputs, weekStartDay, monthStartDay ->
            buildTrend(
                list = inputs.list,
                dimension = inputs.dimension,
                week = inputs.week,
                month = inputs.month,
                year = inputs.year,
                weekStartDay = weekStartDay,
                monthStartDay = monthStartDay,
            )
        }
            .flowOn(Dispatchers.Default)
            .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun prevWeek() = app.prevWeek()
    fun nextWeek() = app.nextWeek()
    fun prevMonth() = app.prevMonth()
    fun nextMonth() = app.nextMonth()
    fun prevYear() = app.prevYear()
    fun nextYear() = app.nextYear()

    /** 把三个日期锚点都拨回「现在」；维度保持不变（它是用户的显式选择） */
    fun backToCurrentPeriod() {
        app.backToThisWeek()
        app.backToThisMonth()
        app.backToThisYear()
    }
}

/** 内层 combine 的归并结果：周起点流放外层，合流数才够得着类型化重载 */
private data class PeriodInputs(
    val list: List<Transaction>,
    val dimension: StatsDimension,
    val month: YearMonth,
    val week: LocalDate,
    val year: Year,
)

/** 当前维度对应的时间区间（[weekStartDay]/[monthStartDay]：周/月起点设置，与日历页同源） */
internal fun periodRange(
    dimension: StatsDimension,
    week: LocalDate,
    month: YearMonth,
    year: Year,
    weekStartDay: Int = WeekStart.MONDAY,
    monthStartDay: Int = MonthStart.DEFAULT,
): DateRange = when (dimension) {
    StatsDimension.WEEK -> {
        val start = WeekStart.startOf(week, weekStartDay)
        DateRange(start, start.plusDays(6))
    }
    StatsDimension.MONTH -> MonthStart.range(month, monthStartDay).let {
        DateRange(it.start, it.endInclusive)
    }
    StatsDimension.YEAR -> DateRange(year.atDay(1), year.atMonth(12).atEndOfMonth())
}

/** 上一期的同长度区间（周/月/年各退一格），用于环比 */
internal fun previousRange(
    range: DateRange,
    dimension: StatsDimension,
    monthStartDay: Int = MonthStart.DEFAULT,
): DateRange = when (dimension) {
    StatsDimension.WEEK -> DateRange(range.start.minusWeeks(1), range.end.minusWeeks(1))
    StatsDimension.MONTH -> MonthStart.range(YearMonth.from(range.start).minusMonths(1), monthStartDay).let {
        DateRange(it.start, it.endInclusive)
    }
    StatsDimension.YEAR -> DateRange(range.start.minusYears(1), range.end.minusYears(1))
}

private fun buildPeriod(
    list: List<Transaction>,
    dimension: StatsDimension,
    month: YearMonth,
    week: LocalDate,
    year: Year,
    weekStartDay: Int,
    monthStartDay: Int,
): PeriodStats {
    val range = periodRange(dimension, week, month, year, weekStartDay, monthStartDay)
    val previous = previousRange(range, dimension, monthStartDay)

    // 单遍扫描：当期与上一期互斥判断，避免对同一份流水反复 filter/sum
    var expenseCents = 0L
    var incomeCents = 0L
    var prevExpenseCents = 0L
    var prevIncomeCents = 0L
    var billCount = 0
    var expenseCount = 0
    val byCategory = HashMap<String, Long>()
    val byParent = HashMap<String, Long>()
    list.forEach { tx ->
        val inCurrent = tx.date in range
        val inPrevious = !inCurrent && tx.date in previous
        if (!inCurrent && !inPrevious) return@forEach
        // 与首页口径一致：「不计入收支」在支出/收入两侧都剔除
        if (tx.excludeFromStats) return@forEach
        when (tx.type) {
            TransactionType.EXPENSE -> if (inCurrent) {
                // 净额：退款直接挂在账单上（refundedCents），全额退的账单不再计支出
                expenseCents += tx.netCents
                byCategory[tx.categoryId] = (byCategory[tx.categoryId] ?: 0L) + tx.netCents
                // 二级分类归并到它的一级分类；找不到父级（自定义/已删除）就按自己算
                val parentId = runCatching { CategoryCatalog.of(tx.categoryId).parentId }
                    .getOrNull() ?: tx.categoryId
                byParent[parentId] = (byParent[parentId] ?: 0L) + tx.netCents
                billCount++
                expenseCount++
            } else {
                prevExpenseCents += tx.netCents
            }
            TransactionType.INCOME -> if (inCurrent) {
                incomeCents += tx.amountCents
                billCount++
            } else {
                prevIncomeCents += tx.amountCents
            }
            TransactionType.TRANSFER -> Unit
        }
    }

    // 负净额（退款大于支出）不是"钱花在哪"，会污染环形占比，直接排除
    fun toStats(map: Map<String, Long>) = map
        .map { (id, total) -> CategoryStat(id, total) }
        .filter { it.totalCents > 0L }
        .sortedByDescending { it.totalCents }

    val categories = toStats(byCategory)

    return PeriodStats(
        expenseCents = expenseCents,
        incomeCents = incomeCents,
        prevExpenseCents = prevExpenseCents,
        prevIncomeCents = prevIncomeCents,
        byCategory = categories,
        byParentCategory = toStats(byParent),
        categoryExpenseCents = categories.sumOf { it.totalCents },
        billCount = billCount,
        expenseCount = expenseCount,
        range = range,
    )
}

/** 趋势桶：顶部时间选择器所选周期内的最小粒度（年→月，月 / 周→日），从旧到新 */
data class TrendBucket(
    /** 轴上的短标签：1月 / 5日 / 周一 */
    val label: String,
    /** 浮窗里的完整时间描述：2026年11月 / 11月9日 / 11月18日 周三 */
    val detail: String,
    val expenseCents: Long,
    val incomeCents: Long,
)

private fun weekdayLabel(day: DayOfWeek): String = when (day) {
    DayOfWeek.MONDAY -> "周一"
    DayOfWeek.TUESDAY -> "周二"
    DayOfWeek.WEDNESDAY -> "周三"
    DayOfWeek.THURSDAY -> "周四"
    DayOfWeek.FRIDAY -> "周五"
    DayOfWeek.SATURDAY -> "周六"
    DayOfWeek.SUNDAY -> "周日"
}

/**
 * 生成当前周期的趋势桶（从旧到新）：年→每月一桶，月 / 周→每日一桶。
 * 单次分桶 O(N)；口径与收支概览/分类一致：剔除「不计入收支」、不含转账。
 */
private fun buildTrend(
    list: List<Transaction>,
    dimension: StatsDimension,
    week: LocalDate,
    month: YearMonth,
    year: Year,
    weekStartDay: Int,
    monthStartDay: Int,
): List<TrendBucket> {
    val range = periodRange(dimension, week, month, year, weekStartDay, monthStartDay)
    // 月桶数 = 口径月天数（跨自然月时 ≠ lengthOfMonth）；桶索引统一按「距起点第几天」
    val count = when (dimension) {
        StatsDimension.WEEK -> 7
        StatsDimension.MONTH ->
            (range.end.toEpochDay() - range.start.toEpochDay() + 1).toInt()
        StatsDimension.YEAR -> 12
    }
    val expense = LongArray(count)
    val income = LongArray(count)
    list.forEach { tx ->
        if (tx.excludeFromStats || tx.date !in range) return@forEach
        val index = when (dimension) {
            StatsDimension.WEEK -> (tx.date.toEpochDay() - range.start.toEpochDay()).toInt()
            StatsDimension.MONTH -> (tx.date.toEpochDay() - range.start.toEpochDay()).toInt()
            StatsDimension.YEAR -> tx.date.monthValue - 1
        }
        when (tx.type) {
            TransactionType.EXPENSE -> expense[index] += tx.amountCents
            TransactionType.INCOME -> income[index] += tx.amountCents
            TransactionType.TRANSFER -> Unit
        }
    }
    return (0 until count).map { i ->
        val (label, detail) = when (dimension) {
            StatsDimension.WEEK -> {
                val date = range.start.plusDays(i.toLong())
                weekdayLabel(date.dayOfWeek) to "${date.monthValue}月${date.dayOfMonth}日 ${weekdayLabel(date.dayOfWeek)}"
            }
            StatsDimension.MONTH -> {
                val date = range.start.plusDays(i.toLong())
                "${date.dayOfMonth}日" to "${date.monthValue}月${date.dayOfMonth}日"
            }
            StatsDimension.YEAR ->
                "${i + 1}月" to "${year.value}年${i + 1}月"
        }
        TrendBucket(label, detail, expense[i], income[i])
    }
}
