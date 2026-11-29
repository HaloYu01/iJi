package com.iji.app.autorecord

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.SystemClock
import android.util.Log
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.iji.app.accessibility.A11ySelfHeal
import com.iji.app.accessibility.AccessibilityShortcutHelper
import com.iji.app.accessibility.CapturePreferences
import com.iji.app.accessibility.PaymentAccessibilityStatus
import java.util.concurrent.TimeUnit

/**
 * 全自动模式的自动守护：被系统清理后**自己**把无障碍服务修回来，而不是等用户点通知。
 *
 * 与既有能力的分工（互不替代）：
 * - [AutoRecoverReceiver]：用户手动点通知里的「恢复」，一个人为动作；
 * - [AutoRecordStatusService]：前台服务 + 常驻通知，负责存活与可观测性；
 * - 本对象：定时 / 开机 / 被划掉后**自动**检测一次，条件满足就写回系统设置。
 *
 * 三条自律：
 * 1. 只在「总闸开 + 全自动」时动作，关闭后立刻停排期，绝不偷偷驻留；
 * 2. 只在**用户此前真的连上过**时自动写回（[CapturePreferences.lastA11yConnectedAt]）——
 *    从没开过是引导问题，不该由后台替用户决定要不要开无障碍；
 * 3. 写回失败不假装成功：落到通知栏的「已关闭，点此恢复」，把控制权交回用户。
 *
 * 这里只动「服务在不在跑」，不碰任何识别规则（AutoPlatforms / AutoNode / AutoValues）。
 */
object AutoKeepAlive {

    const val WORK_NAME = "auto_record_keepalive"
    private const val TAG = "AutoKeepAlive"

    /**
     * 周期巡检只负责「被移出启用列表后写回」，复活靠系统对无障碍服务的重绑。
     * 单套 WorkManager 30 分钟，不再叠加同频闹钟；无特殊需求严禁私自修改。
     */
    private const val CHECK_INTERVAL_MINUTES = 30L

    /** 被从最近任务划掉 / 加速后的快速重试：此时进程往往还活着，早一次检查更容易落地 */
    private const val QUICK_RETRY_MS = 60_000L
    private const val RETRY_REQUEST_CODE = 9302

    /** 3 秒内重复自检只读状态、不重复写系统设置：磁贴/页面会频繁触发，写设置要节流 */
    private const val MIN_HEAL_INTERVAL_MS = 3_000L

    @Volatile
    private var lastHealAt = 0L

    @Volatile
    private var workScheduled = false

    /** 总闸开 + 全自动 = 守护生效；与 [AutoRecordStatusService.shouldRun] 同一口径 */
    fun isArmed(context: Context): Boolean = AutoRecordStatusService.shouldRun(context)

    /**
     * 自检并尽量修回。可安全地在任意后台线程反复调用（写回是幂等的：已在列表里就不重复追加）。
     *
     * @param heal 是否允许写系统设置。开机 / 定时巡检 / 被划掉后都是 true；
     *        页面主动刷新时可传 false，只读状态不越权。
     * @return 无障碍服务当前是否真的被系统绑定在运行
     */
    suspend fun ensureRunning(context: Context, heal: Boolean = true): Boolean {
        val app = context.applicationContext
        if (!AutoRecordStatusService.shouldRun(app)) {
            // 用户关了总闸 / 切了半自动：顺带把排期撤掉，不给已关掉的功能留后台任务
            cancel(app)
            AutoRecordStatusService.stop(app)
            return false
        }
        // 排期跟着「应运行」走：冷启动、开机、连上服务时都补一次，KEEP 保证不会重复排
        schedule(app)

        if (PaymentAccessibilityStatus.isRunning(app)) {
            AutoRecordStatusService.refresh(app)
            return true
        }

        // 从没连上过是「引导去开」的问题，不该由后台每天喊一次；只读检查也不发通知。
        // 只有「确实开过、现在被系统关了」才值得占用通知栏。
        if (!heal) return false
        if (CapturePreferences.lastA11yConnectedAt(app) <= 0L) return false

        // 节流：同一次「被拉起」里页面、磁贴、服务可能各调一次，避免连续写系统设置
        val now = SystemClock.elapsedRealtime()
        if (now - lastHealAt < MIN_HEAL_INTERVAL_MS) {
            return PaymentAccessibilityStatus.isRunning(app)
        }
        lastHealAt = now

        val healed = when {
            // 优先 Shizuku：用户已授权过，不需要额外的 adb 授权
            AccessibilityShortcutHelper.isShizukuReady(app) ->
                AccessibilityShortcutHelper.enableAccessibility(app)

            // 其次 adb 授予的 WRITE_SECURE_SETTINGS（A11ySelfHeal 已带「只追加本服务」保护）
            A11ySelfHeal.canWrite(app) ->
                A11ySelfHeal.enable(app) && A11ySelfHeal.waitUntilRunning(app)

            else -> false
        }
        if (healed) {
            AutoRecordStatusService.refresh(app)
        } else {
            // 唯一还能告诉用户「被系统关了」的地方；通知里的恢复按钮仍是最终兜底
            AutoRecordStatusService.publishDisconnected(app)
        }
        return healed
    }

    /** 冷启动 / 进程被拉起后调用：确保排期存在，并立刻自检一次 */
    suspend fun onAppStart(context: Context) {
        val app = context.applicationContext
        if (!AutoRecordStatusService.shouldRun(app)) {
            cancel(app)
            return
        }
        schedule(app)
        ensureRunning(app)
    }

    fun schedule(context: Context) {
        if (!AutoRecordStatusService.shouldRun(context)) return
        if (workScheduled) return
        workScheduled = true
        scheduleWork(context)
    }

    fun cancel(context: Context) {
        workScheduled = false
        lastHealAt = 0L
        cancelWork(context)
        cancelQuickRetry(context)
    }

    /**
     * 被从最近任务划掉 / 一键加速后立刻补一次检查。
     *
     * 划掉后应用处于后台，`startForegroundService` 会被系统拒绝；但写系统设置
     * 不受后台限制，只要进程还能被拉起来，无障碍服务就能重绑回识别链路。
     */
    fun scheduleQuickRetry(context: Context) {
        val app = context.applicationContext
        val manager = runCatching { app.getSystemService(AlarmManager::class.java) }.getOrNull()
            ?: return
        runCatching {
            manager.setAndAllowWhileIdle(
                AlarmManager.RTC_WAKEUP,
                SystemClock.elapsedRealtime() + QUICK_RETRY_MS,
                alarmIntent(app, RETRY_REQUEST_CODE),
            )
        }.onFailure { Log.w(TAG, "排期快速重试失败", it) }
    }

    /** 取消尚未触发的快速重试；周期巡检由 WorkManager 统一取消 */
    private fun cancelQuickRetry(context: Context) {
        val app = context.applicationContext
        val manager = runCatching { app.getSystemService(AlarmManager::class.java) }.getOrNull()
            ?: return
        runCatching {
            val pending = alarmIntent(app, RETRY_REQUEST_CODE)
            manager.cancel(pending)
            pending.cancel()
        }
    }

    private fun alarmIntent(context: Context, requestCode: Int): PendingIntent =
        PendingIntent.getBroadcast(
            context,
            requestCode,
            Intent(context, AutoBootReceiver::class.java)
                .setAction(AutoBootReceiver.ACTION_KEEPALIVE),
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

    private fun scheduleWork(context: Context) {
        val request = PeriodicWorkRequestBuilder<AutoKeepAliveWorker>(
            CHECK_INTERVAL_MINUTES,
            TimeUnit.MINUTES,
        )
            .setInitialDelay(CHECK_INTERVAL_MINUTES, TimeUnit.MINUTES)
            .build()
        runCatching {
            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                // KEEP：已有任务时保留原周期，避免每次服务重连都把下一次检查推后
                ExistingPeriodicWorkPolicy.KEEP,
                request,
            )
        }.onFailure { Log.w(TAG, "排期自动恢复失败", it) }
    }

    private fun cancelWork(context: Context) {
        runCatching {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }.onFailure { Log.w(TAG, "取消自动恢复失败", it) }
    }
}
