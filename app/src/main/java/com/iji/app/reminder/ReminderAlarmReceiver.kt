package com.iji.app.reminder

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 记账提醒闹钟的落地点，同时负责「闹钟被系统清掉后重排」。
 *
 * - 到点：查当天有没有记账 → 发提醒 → 无论发没发都排下一天（一次性闹钟）；
 * - 开机 / 覆盖安装 / 改时间或时区：原来排的闹钟会失效，按当前设置重排。
 *
 * 用 goAsync 把耗时的 DB 查询与通知发送挪到 IO，主线程不阻塞广播。
 */
class ReminderAlarmReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        val app = context.applicationContext
        when (intent.action) {
            ReminderAlarm.ACTION_FIRE -> fire(app)
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            Intent.ACTION_TIME_CHANGED,
            Intent.ACTION_TIMEZONE_CHANGED,
            QUICKBOOT_POWERON -> reschedule(app)
        }
    }

    private fun fire(context: Context) {
        val pending = goAsync()
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                runCatching { RecordReminder.sendIfNeeded(context) }
                    .onFailure { Log.w(TAG, "记账提醒发送失败", it) }
            } finally {
                // 一次性闹钟：不排下一天就只会提醒这一次
                reschedule(context)
                pending.finish()
            }
        }
    }

    private fun reschedule(context: Context) {
        runCatching {
            if (ReminderScheduler.isEnabled(context)) {
                ReminderAlarm.schedule(
                    context,
                    ReminderScheduler.currentHour(context),
                    ReminderScheduler.currentMinute(context),
                )
            }
        }.onFailure { Log.w(TAG, "记账提醒重排失败", it) }
    }

    private companion object {
        const val TAG = "ReminderAlarmReceiver"

        /** 部分机型（含 HyperOS）快速开机发的非官方广播，与 AutoBootReceiver 同一口径 */
        const val QUICKBOOT_POWERON = "android.intent.action.QUICKBOOT_POWERON"
    }
}
