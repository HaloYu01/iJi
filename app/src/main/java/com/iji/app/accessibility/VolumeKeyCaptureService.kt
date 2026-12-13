package com.iji.app.accessibility

import android.accessibilityservice.AccessibilityService
import android.content.Intent
import android.os.Handler
import android.os.Looper
import android.util.Log
import android.view.accessibility.AccessibilityEvent
import android.widget.Toast
import com.iji.app.MainActivity

/**
 * 系统「音量键快捷键」的一次性入口。
 *
 * 常驻服务若直接绑定系统快捷键，第二次组合键会把它关闭；因此由本服务承接系统
 * toggle，识屏期间保持绑定，结束后 disableSelf，下一次才能再次唤起。
 */
class VolumeKeyCaptureService : AccessibilityService() {

    private val mainHandler by lazy { Handler(Looper.getMainLooper()) }

    override fun onServiceConnected() {
        super.onServiceConnected()
        Log.d(TAG, "音量键快捷键已唤起服务")
        if (!CapturePreferences.volumeKeyEnabled(this)) {
            finish("请先在应用内开启「音量键快捷触发」")
            return
        }
        if (!AutoBookkeepingPrefs.masterEnabled(this)) {
            finish("自动记账已关闭，先在应用内打开总开关", open = true)
            return
        }
        val mode = CapturePreferences.resolve(this) ?: run {
            finish("请先授予 Shizuku 或开启无障碍截屏服务", open = true)
            return
        }
        val result = if (mode == CapturePreferences.MODE_SHIZUKU) {
            ScreenCaptureFlow.startWithShizuku(applicationContext, VOLUME_DELAY_MS)
        } else {
            ScreenCaptureFlow.start(applicationContext, VOLUME_DELAY_MS)
        }
        when (result) {
            CaptureStart.Started -> disableSelfWhenCaptureEnds()
            CaptureStart.Busy -> finish("识屏正在进行，请稍后重试")
            CaptureStart.MasterOff -> finish("自动记账已关闭，先在应用内打开总开关", open = true)
            CaptureStart.NoPermission -> finish("识屏没能发起，请检查截屏授权", open = true)
        }
    }

    private fun finish(message: String, open: Boolean = false) {
        runCatching { Toast.makeText(applicationContext, message, Toast.LENGTH_SHORT).show() }
        if (open) {
            runCatching {
                startActivity(Intent(this, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
            }
        }
        runCatching { disableSelf() }
    }

    private fun disableSelfWhenCaptureEnds(elapsedMs: Long = 0L) {
        if (!ScreenCaptureFlow.capturing.value || elapsedMs >= MAX_KEEP_ALIVE_MS) {
            Log.d(TAG, "识屏结束，解除一次性服务绑定")
            runCatching { disableSelf() }
            return
        }
        mainHandler.postDelayed(
            { disableSelfWhenCaptureEnds(elapsedMs + POLL_INTERVAL_MS) },
            POLL_INTERVAL_MS,
        )
    }

    override fun onDestroy() {
        mainHandler.removeCallbacksAndMessages(null)
        super.onDestroy()
    }

    override fun onAccessibilityEvent(event: AccessibilityEvent?) = Unit

    override fun onInterrupt() = Unit

    companion object {
        private const val TAG = "VolumeKeyCapture"
        private const val VOLUME_DELAY_MS = 1_600L
        private const val POLL_INTERVAL_MS = 250L
        private const val MAX_KEEP_ALIVE_MS = 30_000L
    }
}
