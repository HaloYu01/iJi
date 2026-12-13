package com.iji.app.budget

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 预算巡检闹钟的落地点，同时负责「闹钟被系统清掉后重排」。
 *
 * - 到点：跑一遍 [BudgetCheckRunner]（超支告警由发送侧按唯一索引去重）；
 * - 开机 / 覆盖安装 / 改时间或时区：按固定巡检时刻重排。
 *
 * 用 goAsync 把 DB 巡检挪到 IO，主线程不阻塞广播。
 */
class BudgetAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        when (intent.action) {
            ACTION_CHECK -> check(app)
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            QUICKBOOT_POWERON -> BudgetAlarm.schedule(app)
        }
    }

    private fun check(context: Context) {
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                BudgetCheckRunner.run(context)
            } finally {
                // 一次性闹钟：不排下一天就只能巡检这一次
                BudgetAlarm.schedule(context)
                pending.finish()
            }
        }
    }

    companion object {
        /** 广播 action：巡检到点 */
        const val ACTION_CHECK = "com.iji.app.budget.ACTION_CHECK"

        private const val TAG = "BudgetAlarmReceiver"

        /** 部分机型（含 HyperOS）快速开机发的非官方广播 */
        private const val QUICKBOOT_POWERON = "android.intent.action.QUICKBOOT_POWERON"
    }
}
