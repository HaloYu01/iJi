package com.iji.app.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.util.Log
import java.time.LocalDateTime
import java.time.ZoneId

/**
 * 每日定点闹钟的统一实现（记账提醒 / 预算巡检 / 周期账单共用）。
 *
 * 为什么不用 WorkManager 定时：周期任务的执行时刻由系统作业调度器决定，HyperOS
 * 会把它压到「用户打开应用」或待机维护窗口才跑——提醒、巡检、周期记账于是
 * 全都变成「开 App 才补出来」。闹钟到点直接唤醒进程投广播，Doze 也放行。
 *
 * 一次性闹钟：触发后由各自的接收器排下一天（见各 Receiver 的 reschedule）。
 */
object DailyAlarm {

    private const val TAG = "DailyAlarm"

    /** 是否允许精确闹钟（Android 12+ 的「闹钟与提醒」特殊权限，默认不授予） */
    fun canScheduleExact(context: Context): Boolean =
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            true
        } else {
            runCatching {
                context.getSystemService(AlarmManager::class.java)?.canScheduleExactAlarms() == true
            }.getOrDefault(false)
        }

    /** 「闹钟与提醒」授权页；Android 12 以下没有该权限，返回 null */
    fun exactPermissionIntent(context: Context): Intent? =
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.S) {
            null
        } else {
            Intent(
                Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM,
                Uri.parse("package:${context.packageName}"),
            )
        }

    /** 排下一次闹钟（同 requestCode 的 PendingIntent 会覆盖旧闹钟，不会叠加） */
    fun schedule(
        context: Context,
        requestCode: Int,
        receiver: Class<out BroadcastReceiver>,
        action: String,
        hour: Int,
        minute: Int,
    ) {
        val manager = context.getSystemService(AlarmManager::class.java) ?: return
        val at = nextTriggerAt(hour, minute)
        val pending = pendingIntent(context, requestCode, receiver, action)
        runCatching {
            if (canScheduleExact(context)) {
                manager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
            } else {
                // 窗口闹钟虽不精确，但允许在 Doze 里执行，至少不会整天不响
                manager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pending)
            }
        }.onFailure { Log.w(TAG, "每日闹钟排期失败：$action", it) }
    }

    fun cancel(
        context: Context,
        requestCode: Int,
        receiver: Class<out BroadcastReceiver>,
        action: String,
    ) {
        runCatching {
            context.getSystemService(AlarmManager::class.java)
                ?.cancel(pendingIntent(context, requestCode, receiver, action))
        }
    }

    /** 下一次触发时刻毫秒：已过（含恰好等于）则明天同一时刻 */
    fun nextTriggerAt(hour: Int, minute: Int, now: LocalDateTime = LocalDateTime.now()): Long {
        var next = now
            .withHour(hour.coerceIn(0, 23))
            .withMinute(minute.coerceIn(0, 59))
            .withSecond(0)
            .withNano(0)
        if (!next.isAfter(now)) next = next.plusDays(1)
        return next.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    }

    private fun pendingIntent(
        context: Context,
        requestCode: Int,
        receiver: Class<out BroadcastReceiver>,
        action: String,
    ): PendingIntent = PendingIntent.getBroadcast(
        context.applicationContext,
        requestCode,
        Intent(context, receiver).setAction(action),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )
}
