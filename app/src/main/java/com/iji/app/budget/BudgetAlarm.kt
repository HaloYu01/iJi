package com.iji.app.budget

import android.content.Context
import com.iji.app.alarm.DailyAlarm

/** 预算巡检的每日闹钟（09:00）；实现在 [DailyAlarm]，这里只固定请求码与接收器 */
object BudgetAlarm {

    private const val REQUEST_CODE = 7301

    /** 每天的巡检时刻（本地时间 09:00）；WorkManager 兜底的首次延迟也按它算，避免两处漂移 */
    internal const val CHECK_HOUR = 9
    internal const val CHECK_MINUTE = 0

    fun schedule(context: Context) {
        DailyAlarm.schedule(
            context,
            REQUEST_CODE,
            BudgetAlarmReceiver::class.java,
            BudgetAlarmReceiver.ACTION_CHECK,
            CHECK_HOUR,
            CHECK_MINUTE,
        )
    }

    fun cancel(context: Context) {
        DailyAlarm.cancel(
            context,
            REQUEST_CODE,
            BudgetAlarmReceiver::class.java,
            BudgetAlarmReceiver.ACTION_CHECK,
        )
    }
}
