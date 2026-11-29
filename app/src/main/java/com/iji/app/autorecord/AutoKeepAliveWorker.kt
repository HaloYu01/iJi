package com.iji.app.autorecord

import android.content.Context
import android.util.Log
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters

/**
 * 定时自检任务：应用被清理、无障碍被系统关掉后，把服务修回来。
 *
 * 为什么用 WorkManager 而不是自己拉一个 AlarmManager：
 * 排期归系统 JobScheduler 持有，应用进程被杀后仍会按期把进程拉起来；
 * 本工程已有同一套排期方式（预算巡检 / 记账提醒 / 自动备份），不引入新依赖。
 *
 * 失败不 retry：下一次周期检查就是重试，重试风暴只会更耗电。
 */
class AutoKeepAliveWorker(
    context: Context,
    params: WorkerParameters,
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        runCatching { AutoKeepAlive.ensureRunning(applicationContext) }
            .onFailure { Log.w(TAG, "自动恢复失败", it) }
        return Result.success()
    }

    companion object {
        private const val TAG = "AutoKeepAliveWorker"
    }
}
