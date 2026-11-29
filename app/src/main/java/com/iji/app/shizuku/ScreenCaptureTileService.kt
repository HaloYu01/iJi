package com.iji.app.shizuku

import android.app.PendingIntent
import android.content.Intent
import android.os.Build
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.widget.Toast
import com.iji.app.MainActivity
import com.iji.app.R
import com.iji.app.accessibility.AutoBookkeepingPrefs
import com.iji.app.accessibility.CapturePreferences
import com.iji.app.accessibility.CaptureStart
import com.iji.app.accessibility.ScreenCaptureFlow
import com.iji.app.autorecord.AutoKeepAlive
import com.iji.app.budget.NotificationHelper
import com.iji.app.ui.Routes
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/**
 * 下拉快捷开关「识屏记账」。
 *
 * 为什么是磁贴而不是悬浮球：磁贴只在用户主动下拉时出现，不常驻遮挡别的应用，
 * 也不需要悬浮窗权限。用户在微信/支付宝账单页下拉通知栏点一下，截到的正好是那一屏。
 *
 * 点下去先收起通知栏再截（`cmd statusbar collapse`，见 [ScreenCaptureFlow.startWithShizuku]），
 * 否则截到的是下拉面板本身。没授权时不假装能截，直接把用户带回应用里的授权入口。
 */
class ScreenCaptureTileService : TileService() {

    override fun onStartListening() {
        val masterOn = AutoBookkeepingPrefs.masterEnabled(this)
        val ready = masterOn && ShizukuBridge.state(this) == ShizukuState.READY
        qsTile?.apply {
            state = if (ready) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
            label = getString(R.string.tile_scan_label)
            subtitle = getString(
                when {
                    !masterOn -> R.string.tile_scan_master_off
                    ready -> R.string.tile_scan_ready
                    else -> R.string.tile_scan_need_auth
                },
            )
            updateTile()
        }
        // 下拉控制中心等于系统主动把应用拉起一次：这是自愈的最佳时机，
        // 与钱迹在「下拉快捷设置」时同步修复无障碍的做法一致
        CoroutineScope(SupervisorJob() + Dispatchers.IO).launch {
            runCatching { AutoKeepAlive.ensureRunning(applicationContext) }
        }
    }

    override fun onClick() {
        // 总闸关闭时磁贴仍在系统里，不能假装能截：说清原因并把人带回开关所在页
        if (!AutoBookkeepingPrefs.masterEnabled(this)) {
            Toast.makeText(this, "自动记账已关闭，打开应用里的总开关", Toast.LENGTH_SHORT).show()
            openCaptureSettings()
            return
        }
        // 按当前授权方式分流：Shizuku 可直接收起下拉栏再截；只有无障碍时不做「截到下拉面板」
        // 的假识屏，而是把用户带回应用内的「立即识屏」（那里有退后台倒计时）。
        when (CapturePreferences.resolve(this)) {
            CapturePreferences.MODE_SHIZUKU -> when (
                ScreenCaptureFlow.startWithShizuku(
                    this,
                    delayMillis = CapturePreferences.captureDelayMs(this),
                    fromShade = true,
                )
            ) {
                CaptureStart.Started -> Unit
                CaptureStart.Busy -> Toast.makeText(this, "识屏正在进行", Toast.LENGTH_SHORT).show()
                // 授权刚失效 / 总闸刚被关：磁贴状态没刷新，就地引导一次
                else -> openCaptureSettings()
            }
            else -> openCaptureSettings()
        }
    }

    /** 回到应用内的「自动记账 → Shizuku」入口，那里能申请授权 / 打开 Shizuku */
    private fun openCaptureSettings() {
        val intent = Intent(this, MainActivity::class.java)
            .putExtra(NotificationHelper.EXTRA_NAV_ROUTE, Routes.AUTO_BOOKKEEPING)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP)
        val pending = PendingIntent.getActivity(
            this,
            0,
            intent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            startActivityAndCollapse(pending)
        } else {
            // PendingIntent 重载是 API 34+，34 以下只能用 Intent 重载
            @Suppress("DEPRECATION", "StartActivityAndCollapseDeprecated")
            startActivityAndCollapse(intent)
        }
    }
}
