package com.iji.app.recurring

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 周期记账闹钟的落地点，同时负责「闹钟被系统清掉后重排」。
 *
 * - 到点：跑一遍 [RecurringRunner]，到期规则落库并发汇总通知；
 * - 开机 / 覆盖安装 / 改时间或时区：按固定检查时刻重排。
 *
 * 用 goAsync 把 DB 读写与通知发送挪到 IO，主线程不阻塞广播。
 */
class RecurringAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        when (intent.action) {
            ACTION_RUN -> run(app)
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            QUICKBOOT_POWERON -> RecurringAlarm.schedule(app)
        }
    }

    private fun run(context: Context) {
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                val booked = RecurringRunner.run(context)
                if (booked > 0) Log.i(TAG, "周期记账执行 $booked 条")
            } finally {
                // 一次性闹钟：不排下一天就只能检查这一次
                RecurringAlarm.schedule(context)
                pending.finish()
            }
        }
    }

    companion object {
        /** 广播 action：到点检查 */
        const val ACTION_RUN = "com.iji.app.recurring.ACTION_RUN"

        private const val TAG = "RecurringAlarmReceiver"

        /** 部分机型（含 HyperOS）快速开机发的非官方广播 */
        private const val QUICKBOOT_POWERON = "android.intent.action.QUICKBOOT_POWERON"
    }
}
