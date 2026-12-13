package com.iji.app.budget

import com.iji.app.data.model.Budget
import com.iji.app.data.model.BudgetAlertLevel
import com.iji.app.data.model.BudgetAlertTrigger
import com.iji.app.data.model.BudgetPeriod
import com.iji.app.data.model.BudgetPeriodType
import com.iji.app.data.model.BudgetProgress
import com.iji.app.data.model.TransactionType
import com.iji.app.data.repository.CategoryCatalog
import com.iji.app.ui.components.formatMoney
import org.junit.Assert.assertEquals
import org.junit.Test

/** 结果卡片文案的口径：主要文本见 [NotificationHelper.billHeadline]，预算告警的事实见 [NotificationHelper.budgetAlertContent] */
class NotificationHelperTest {

    /** 一条预算告警：默认「总预算 350 元本月已花 300 元」，按参数改写成别的情形 */
    private fun alert(
        categoryId: String = "",
        periodType: BudgetPeriodType = BudgetPeriodType.MONTH,
        level: BudgetAlertLevel = BudgetAlertLevel.NEAR_LIMIT,
        amountCents: Long = 350_00L,
        spentCents: Long = 300_00L,
    ) = NotificationHelper.budgetAlertContent(
        BudgetAlertTrigger(
            progress = BudgetProgress(
                budget = Budget(id = 7L, categoryId = categoryId, amountCents = amountCents, periodType = periodType),
                period = BudgetPeriod(key = "2026-12", startEpochDay = 0, endEpochDay = 0),
                spentCents = spentCents,
            ),
            level = level,
        ),
    )

    @Test
    fun `主要文本是类型加金额加类别并用空格分隔`() {
        val food = CategoryCatalog.expenses.first()
        assertEquals(
            "支出 12.50 ${food.name}",
            NotificationHelper.billHeadline(TransactionType.EXPENSE, "12.50", food.id),
        )
        val income = CategoryCatalog.incomes.first()
        assertEquals(
            "收入 3000 ${income.name}",
            NotificationHelper.billHeadline(TransactionType.INCOME, "3000", income.id),
        )
    }

    @Test
    fun `转账不标成支出`() {
        // 转账页识别出的是 TRANSFER：标成「支出」等于把自己的钱说成花掉了
        val transfer = CategoryCatalog.transfers.firstOrNull()
        assertEquals(
            "转账 500.00 ${transfer?.name ?: "未分类"}",
            NotificationHelper.billHeadline(TransactionType.TRANSFER, "500.00", transfer?.id ?: "no-such-id"),
        )
    }

    @Test
    fun `分类被删后用未分类占位而不是空标题`() {
        // 系统对空标题直接抛参数异常，整张卡不渲染
        assertEquals(
            "支出 1.00 未分类",
            NotificationHelper.billHeadline(TransactionType.EXPENSE, "1.00", "某个已经被删掉的分类"),
        )
    }

    @Test
    fun `总预算告警写明周期并按级别给状态颜色与余额`() {
        val near = alert()
        // 空分类 id = 总预算，调用方据此决定用应用图标
        assertEquals("", near.categoryId)
        assertEquals("总预算（本月）", near.scope)
        assertEquals("即将超支", near.status)
        assertEquals("#FF9500", near.accentColor)
        assertEquals(85, near.percent)
        assertEquals("剩余 ${formatMoney(50_00L)}", near.balance)
        assertEquals("总预算（本月）即将超支", near.title)
        assertEquals("总预算 85%", near.ticker)

        val over = alert(spentCents = 370_00L, level = BudgetAlertLevel.OVER_LIMIT)
        assertEquals("已超支", over.status)
        assertEquals("#FF3B30", over.accentColor)
        // 已超支时余额为负，文案要翻成「超出」
        assertEquals("超出 ${formatMoney(20_00L)}", over.balance)
    }

    @Test
    fun `分类预算告警用当前分类名并带上自己的周期`() {
        val food = CategoryCatalog.expenses.first()
        val content = alert(categoryId = food.id, periodType = BudgetPeriodType.WEEK)
        assertEquals(food.id, content.categoryId)
        assertEquals("${food.name}（本周）", content.scope)
        assertEquals("${food.name} 85%", content.ticker)
    }

    /** 周期账单自动记下的一笔：默认「午饭 12.50」记在第一个支出分类下 */
    private fun bill(cents: Long = 12_50L, note: String = "午饭") =
        NotificationHelper.RecurringNoticeBill(
            type = TransactionType.EXPENSE,
            amountCents = cents,
            categoryId = CategoryCatalog.expenses.first().id,
            note = note,
        )

    @Test
    fun `周期账单只记一笔时实况正文直接写这一笔`() {
        val food = CategoryCatalog.expenses.first()
        assertEquals(
            "支出 ${formatMoney(12_50L)} ${food.name} · 午饭",
            NotificationHelper.recurringLiveBody(listOf(bill())),
        )
        // 没填备注就不拖一个分隔符出来
        assertEquals(
            "支出 ${formatMoney(12_50L)} ${food.name}",
            NotificationHelper.recurringLiveBody(listOf(bill(note = "  "))),
        )
    }

    @Test
    fun `周期账单记了多笔时实况正文先报笔数再逐笔列出`() {
        val food = CategoryCatalog.expenses.first()
        val salary = CategoryCatalog.incomes.first()
        val bills = listOf(
            bill(),
            NotificationHelper.RecurringNoticeBill(
                type = TransactionType.INCOME,
                amountCents = 3000_00L,
                categoryId = salary.id,
                note = "工资",
            ),
        )
        assertEquals(
            "共 2 笔：支出 ${formatMoney(12_50L)} ${food.name} · 午饭、收入 ${formatMoney(3000_00L)} ${salary.name} · 工资",
            NotificationHelper.recurringLiveBody(bills),
        )
    }
}
