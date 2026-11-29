package com.iji.app.autorecord

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.Handler
import android.os.IBinder
import android.os.Looper
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.core.content.ContextCompat
import com.iji.app.MainActivity
import com.iji.app.R
import com.iji.app.accessibility.AutoBookkeepingPrefs
import com.iji.app.accessibility.CapturePreferences
import com.google.android.accessibility.selecttospeak.SelectToSpeakService
import com.iji.app.budget.NotificationHelper
import com.iji.app.ui.Routes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * 全自动常驻状态服务：前台服务防 ROM 清理后台，通知作为运行状态灯。
 * 后台 `startForeground` 会抛异常，必须吞掉并 stopSelf，否则进程（含无障碍）崩溃导致开关闪断。
 */
class AutoRecordStatusService : Service() {

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onCreate() {
        super.onCreate()
        running = true
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // START_STICKY 被系统重建时 intent 为 null，且用户可能已经关了总闸：
        // 这里必须再判一次，否则会留下一条「运行中」的假通知（比没有通知更误导）
        if (!shouldRun(this)) {
            stopSelf()
            return START_NOT_STICKY
        }
        ensureChannel(this)
        val ok = runCatching { startAsForeground(PaymentStatus.isConnected()) }.isSuccess
        if (!ok) {
            // 后台不允许前台服务：安静退出，等下次回前台 / 无障碍重连再启动
            stopSelf()
            return START_NOT_STICKY
        }
        // STICKY：被系统回收（低内存 / 清理后台）后由系统重建，
        // 这是「应用被清理后仍然运行」唯一不依赖用户点的路径
        return START_STICKY
    }

    /**
     * 用户从最近任务里划掉应用时回调（进程通常还会活几秒）。
     * 延迟一拍再自检：立刻检查时服务尚未被回收，只会得到一个「还活着」的假结论。
     */
    override fun onTaskRemoved(rootIntent: Intent?) {
        // 划掉 / 一键加速后应用已处于后台，此刻 startForegroundService 会被系统拒绝；
        // 先用闹钟在 1 分钟后把进程叫回来补一次自检，比等周期巡检快得多
        AutoKeepAlive.scheduleQuickRetry(this)
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            delay(1500)
            runCatching { AutoKeepAlive.ensureRunning(this@AutoRecordStatusService) }
        }
        super.onTaskRemoved(rootIntent)
    }

    override fun onDestroy() {
        running = false
        super.onDestroy()
    }

    private fun startAsForeground(connected: Boolean) {
        startForegroundCompat(this, buildNotification(this, connected))
    }

    companion object {

        private const val CHANNEL_ID = "auto_record_status"
        private const val CHANNEL_NAME = "自动记账运行状态"

        /** 无障碍服务与独立状态服务共用同一条通知，同一时刻只由其中一个持有 */
        const val NOTIFICATION_ID = 9201

        /** 服务当前是否活着：只有活着才允许直接更新通知 */
        @Volatile
        private var running = false

        private val mainHandler = Handler(Looper.getMainLooper())

        /** 总闸开 + 全自动：这是它唯一的运行条件 */
        fun shouldRun(context: Context): Boolean =
            AutoBookkeepingPrefs.masterEnabled(context) &&
                CapturePreferences.workflow(context) == CapturePreferences.WORKFLOW_AUTO

        /**
         * 前台归属：无障碍服务自己 startForeground。它由系统绑定，不受 Android 12+
         * 后台启动前台服务限制，独立服务在后台则起不来。保活关键路径，无特殊需求严禁私自修改。
         */
        fun attachToAccessibility(service: Service): Boolean {
            val context = service.applicationContext
            if (!shouldRun(context)) {
                // 总闸关 / 半自动：无障碍仍连着也不该占通知栏，把前台状态撤掉
                runCatching { service.stopForeground(Service.STOP_FOREGROUND_REMOVE) }
                stop(context)
                return false
            }
            ensureChannel(context)
            AutoKeepAlive.schedule(context)
            if (running) {
                // 先停独立服务再接管：同 ID 通知会随服务销毁被系统一并撤掉，顺序不能反
                runCatching { context.stopService(intent(context)) }
                mainHandler.postDelayed({
                    runCatching { notify(context, PaymentStatus.isConnected()) }
                }, 300)
            }
            val ok = runCatching {
                startForegroundCompat(service, buildNotification(context, PaymentStatus.isConnected()))
            }.isSuccess
            if (!ok) AutoDiag.log(context, "service", "a11y foreground failed")
            return ok
        }

        /** 无障碍连接后调用：优先交给无障碍服务自己前台化，它不在时才退回独立服务 */
        fun startIfEnabled(context: Context) {
            if (!shouldRun(context)) return
            // 排期跟着「应运行」走：连上服务时补一次，KEEP 保证不会重复排
            AutoKeepAlive.schedule(context)
            val host = SelectToSpeakService.overlayHost()
            if (host != null) {
                attachToAccessibility(host)
                return
            }
            safeStart(context, allowForeground = true)
        }

        /** 用户关总闸 / 切到半自动：停止，不占通知栏 */
        fun stop(context: Context) {
            // 功能被关掉就不再留后台巡检，避免「关了还在偷偷跑」
            AutoKeepAlive.cancel(context)
            // 通知可能由无障碍服务持有：只 stopService 独立服务是撤不掉的
            runCatching {
                SelectToSpeakService.overlayHost()
                    ?.stopForeground(Service.STOP_FOREGROUND_REMOVE)
            }
            runCatching { context.stopService(intent(context)) }
        }

        /**
         * 自动恢复失败时的兜底通知：服务没在跑也能发出去（不经过 startForeground）。
         * 运行中或已连上时直接返回，避免把「运行中」误写成「已关闭」。
         */
        fun publishDisconnected(context: Context) {
            if (!shouldRun(context) || PaymentStatus.isConnected()) return
            ensureChannel(context)
            notify(context, connected = false)
        }

        /**
         * 无障碍被系统关掉：只把通知改成「已关闭，点此恢复」，不静默消失。
         * 这是用户唯一能看出「它被系统杀了」而不是「应用坏了」的地方。
         */
        fun markDisconnected(context: Context) {
            if (!shouldRun(context)) {
                stop(context)
                return
            }
            ensureChannel(context)
            // 直接用 NotificationManager 发：此时应用在后台，startForegroundService 会被拒
            notify(context, connected = false)
            if (!running) safeStart(context, allowForeground = false)
        }

        /** 平台数量 / 总闸变化后刷新通知文案 */
        fun refresh(context: Context) {
            if (!shouldRun(context)) {
                stop(context)
                return
            }
            // 无障碍已连接时一律由它接管：即使独立服务正在跑，也要把前台归属收回去
            val host = SelectToSpeakService.overlayHost()
            if (host != null) {
                if (Looper.myLooper() == Looper.getMainLooper()) {
                    attachToAccessibility(host)
                } else {
                    mainHandler.post { runCatching { attachToAccessibility(host) } }
                }
                return
            }
            if (running) {
                notify(context, connected = PaymentStatus.isConnected())
                return
            }
            safeStart(context, allowForeground = false)
        }

        private fun startForegroundCompat(service: Service, notification: Notification) {
            val type = if (Build.VERSION.SDK_INT >= 34) {
                ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE
            } else {
                0
            }
            ServiceCompat.startForeground(service, NOTIFICATION_ID, notification, type)
        }

        private fun notify(context: Context, connected: Boolean) {
            runCatching {
                val manager = context.getSystemService(NotificationManager::class.java) ?: return
                manager.notify(NOTIFICATION_ID, buildNotification(context, connected))
            }
        }

        private fun safeStart(context: Context, allowForeground: Boolean) {
            val ok = runCatching {
                if (allowForeground) {
                    ContextCompat.startForegroundService(context, intent(context))
                } else {
                    context.startService(intent(context))
                }
            }.isSuccess
            if (!ok) {
                // 兜底：前台启动被系统拒绝时再试普通启动；两条都失败就交给下次回前台
                runCatching { context.startService(intent(context)) }
            }
        }

        private fun intent(context: Context): Intent =
            Intent(context, AutoRecordStatusService::class.java)

        private fun ensureChannel(context: Context) {
            if (Build.VERSION.SDK_INT < 26) return
            val manager = context.getSystemService(NotificationManager::class.java) ?: return
            if (manager.getNotificationChannel(CHANNEL_ID) != null) return
            manager.createNotificationChannel(
                NotificationChannel(CHANNEL_ID, CHANNEL_NAME, NotificationManager.IMPORTANCE_LOW).apply {
                    description = "显示自动记账是否在运行；被系统关闭时在这里恢复"
                    setShowBadge(false)
                    enableVibration(false)
                    setSound(null, null)
                },
            )
        }

        fun buildNotification(context: Context, connected: Boolean): Notification {
            val count = AutoListenPrefs.packages(context).size
            val title = if (connected) "自动记账 · 运行中" else "自动记账 · 已关闭"
            val text = if (connected) {
                if (count == 0) "未选择监听平台，点开选择" else "正在监听 $count 个平台，切到账单页会自动识别"
            } else {
                "无障碍服务被系统关闭，点此恢复"
            }
            val contentIntent = PendingIntent.getActivity(
                context,
                NOTIFICATION_ID,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(NotificationHelper.EXTRA_NAV_ROUTE, Routes.AUTO_BOOKKEEPING)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            )
            val builder = NotificationCompat.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(text)
                .setContentIntent(contentIntent)
                .setOngoing(true)
                .setSilent(true)
                .setShowWhen(false)
                .setPriority(NotificationCompat.PRIORITY_LOW)
                .setCategory(NotificationCompat.CATEGORY_SERVICE)
            // 只有断开时才给动作按钮：运行中多一个「恢复」只会让人困惑
            if (!connected) {
                val recover = PendingIntent.getBroadcast(
                    context,
                    NOTIFICATION_ID + 1,
                    Intent(context, AutoRecoverReceiver::class.java)
                        .setAction(AutoRecoverReceiver.ACTION_RECOVER),
                    PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
                )
                builder.addAction(0, "恢复", recover)
            }
            return builder.build()
        }
    }
}

/** 服务与页面共用的一处「无障碍是否连着」判断，避免各自读一份状态 */
object PaymentStatus {
    fun isConnected(): Boolean =
        runCatching {
            com.google.android.accessibility.selecttospeak.SelectToSpeakService.isConnected()
        }.getOrDefault(false)
}