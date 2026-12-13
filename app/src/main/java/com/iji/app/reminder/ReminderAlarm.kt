package com.iji.app.reminder

import android.content.Context
import android.content.Intent
import java.time.LocalDateTime
import com.iji.app.alarm.DailyAlarm

/**
 * 记账提醒的「到点」触发：一层薄封装，实现在 [DailyAlarm]。
 *
 * 保留本对象是为了让调用点（偏好设置 / ReminderScheduler / 单测）只认「记账提醒」，
 * 不关心闹钟的请求码与接收器。
 */
object ReminderAlarm {

    /** 广播 action：闹钟到点 */
    const val ACTION_FIRE = "com.iji.app.reminder.ACTION_FIRE"

    private const val REQUEST_CODE = 7201

    /** 是否允许精确闹钟（Android 12+「闹钟与提醒」特殊权限） */
    fun canScheduleExact(context: Context): Boolean = DailyAlarm.canScheduleExact(context)

    /** 排下一次提醒（同名 PendingIntent 会覆盖旧闹钟，不会叠加） */
    fun schedule(context: Context, hour: Int, minute: Int) {
        DailyAlarm.schedule(context, REQUEST_CODE, ReminderAlarmReceiver::class.java, ACTION_FIRE, hour, minute)
    }

    fun cancel(context: Context) {
        DailyAlarm.cancel(context, REQUEST_CODE, ReminderAlarmReceiver::class.java, ACTION_FIRE)
    }

    /** 「闹钟与提醒」授权页；Android 12 以下没有该权限，返回 null */
    fun exactPermissionIntent(context: Context): Intent? = DailyAlarm.exactPermissionIntent(context)

    /** 下一次触发时刻毫秒：已过则明天同一时刻 */
    internal fun nextTriggerAt(hour: Int, minute: Int, now: LocalDateTime = LocalDateTime.now()): Long =
        DailyAlarm.nextTriggerAt(hour, minute, now)
}
