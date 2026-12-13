package com.iji.app.budget

import android.content.Context
import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * 预算巡检的共享主体：闹钟（主路）与 WorkManager（兜底）都调这里，只留一份实现。
 *
 * 防重复由 budget_alerts 的唯一索引 (budgetId, periodKey, level) 保证——
 * 仓库只返回首次触发的告警，因此同一周期同一级别不会重复打扰用户。
 */
object BudgetCheckRunner {

    private const val TAG = "BudgetCheckRunner"

    /** @return 本次新触发的告警条数；失败返回 -1 */
    suspend fun run(context: Context): Int = withContext(Dispatchers.IO) {
        runCatching {
            val triggers = BudgetAlertUseCase.checkAll()
            // 顺带清理半年以前的告警记录，避免表无限增长
            BudgetComponents.repository().pruneAlerts()
            Log.i(TAG, "预算巡检完成，新触发 ${triggers.size} 条告警")
            triggers.size
        }.getOrElse { error ->
            // 日巡检明天还会再跑，逻辑性错误不该进入重试风暴
            Log.e(TAG, "预算巡检失败", error)
            -1
        }
    }
}
