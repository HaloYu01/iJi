package com.iji.app.budget

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

/**
 * 预算巡检的**兜底**通道。
 *
 * 主路是 [BudgetAlarm] 的 09:00 闹钟；周期 Worker 只用于闹钟被系统清掉后
 * 不至于完全静默。两条路共用 [BudgetCheckRunner]，告警去重靠数据库唯一索引。
 */
class BudgetCheckWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = when (BudgetCheckRunner.run(applicationContext)) {
        // -1 = 逻辑性错误：日巡检明天还会再跑，不进入重试风暴
        -1 -> Result.failure()
        else -> {
            Log.i(TAG, "预算巡检完成（兜底）")
            Result.success()
        }
    }

    private companion object {
        const val TAG = "BudgetCheckWorker"
    }
}
