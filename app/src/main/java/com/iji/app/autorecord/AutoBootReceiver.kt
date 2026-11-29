package com.iji.app.autorecord

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 开机 / 应用更新后重新起跑全自动记账。
 *
 * 为什么必须有它：进程被杀后没有任何东西会替我们恢复服务，
 * 重启手机尤其明显——无障碍开关还在，但服务要等用户主动打开应用才会重新绑定。
 * BOOT_COMPLETED 是系统允许后台启动前台服务的豁免场景之一，在这里启动是安全的。
 *
 * 只处理「应该运行」的情况：总闸关 / 半自动时 [AutoKeepAlive] 会直接退出并撤掉排期。
 */
class AutoBootReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent?) {
        val action = intent?.action ?: return
        if (action != Intent.ACTION_BOOT_COMPLETED &&
            action != ACTION_QUICKBOOT_POWERON &&
            action != Intent.ACTION_MY_PACKAGE_REPLACED &&
            action != ACTION_KEEPALIVE
        ) {
            return
        }
        val pending = goAsync()
        val app = context.applicationContext
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            try {
                AutoKeepAlive.ensureRunning(app)
                // 修回成功后前台状态服务由无障碍服务的 onServiceConnected 拉起；
                // 这里再显式补一次，覆盖「无障碍写不进去、但服务本身还能起」的情况
                AutoRecordStatusService.startIfEnabled(app)
            } catch (t: Throwable) {
                Log.w(TAG, "开机恢复失败", t)
            } finally {
                pending.finish()
            }
        }
    }

    companion object {
        private const val TAG = "AutoBoot"
        /** 部分国产 ROM（联想/酷派等）用这个私有 action 代替 BOOT_COMPLETED */
        private const val ACTION_QUICKBOOT_POWERON = "android.intent.action.QUICKBOOT_POWERON"
        /** 由 [AutoKeepAlive] 的闹钟与本应用 PendingIntent 触发，不对外开放 */
        const val ACTION_KEEPALIVE = "com.iji.app.action.KEEPALIVE_CHECK"
    }
}
