package com.iji.app.recurring

import android.content.Context
import com.iji.app.alarm.DailyAlarm

/**
 * 周期记账的每日闹钟。
 *
 * 规则到期日只精确到「天」，所以一天查一次就够；时刻放在 09:05，
 * 错开 09:00 的预算巡检，避免同一时刻两套 DB 写入撞在一起。
 */
object RecurringAlarm {

    private const val REQUEST_CODE = 7401

    /** 每天的检查时刻（本地时间 09:05） */
    private const val CHECK_HOUR = 9
    private const val CHECK_MINUTE = 5

    fun schedule(context: Context) {
        DailyAlarm.schedule(
            context,
            REQUEST_CODE,
            RecurringAlarmReceiver::class.java,
            RecurringAlarmReceiver.ACTION_RUN,
            CHECK_HOUR,
            CHECK_MINUTE,
        )
    }

    fun cancel(context: Context) {
        DailyAlarm.cancel(
            context,
            REQUEST_CODE,
            RecurringAlarmReceiver::class.java,
            RecurringAlarmReceiver.ACTION_RUN,
        )
    }
}
