package com.iji.app.reminder

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

/**
 * 每日记账提醒的**兜底**通道。
 *
 * 主路是 [ReminderAlarm] 的精确闹钟；周期 Worker 只用于闹钟被系统清掉
 * （用户手动改设置、部分机型杀闹钟）后不至于完全静默。两条路共用
 * [RecordReminder.sendIfNeeded] 的判定与当日去重，不会重复打扰。
 */
class ReminderWorker(
    appContext: Context,
    params: WorkerParameters,
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result = runCatching {
        RecordReminder.sendIfNeeded(applicationContext)
    }.fold(
        onSuccess = { sent ->
            Log.i(TAG, if (sent) "已发送记账提醒（兜底）" else "无需提醒")
            Result.success()
        },
        onFailure = { error ->
            // 与预算巡检一致：返回 failure 而非 retry，避免逻辑性错误进入重试风暴
            Log.e(TAG, "记账提醒失败", error)
            Result.failure()
        },
    )

    private companion object {
        const val TAG = "ReminderWorker"
    }
}
