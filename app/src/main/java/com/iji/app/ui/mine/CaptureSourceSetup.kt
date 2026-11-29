package com.iji.app.ui.mine

import android.content.Context
import com.iji.app.accessibility.AccessibilityShortcutHelper
import com.iji.app.accessibility.CapturePreferences
import com.iji.app.accessibility.PaymentAccessibilityStatus
import com.iji.app.shizuku.ShizukuBridge
import com.iji.app.shizuku.ShizukuState

/** 截屏来源的三选一：自动（优先 Shizuku）/ 只用 Shizuku / 只用无障碍 */
val CAPTURE_MODE_VALUES = listOf(
    CapturePreferences.MODE_AUTO,
    CapturePreferences.MODE_SHIZUKU,
    CapturePreferences.MODE_A11Y,
)

fun captureModeLabel(value: String): String = when (value) {
    CapturePreferences.MODE_SHIZUKU -> "Shizuku"
    CapturePreferences.MODE_A11Y -> "无障碍"
    else -> "自动"
}

/** 识屏倒计时的可选秒数：够切到账单页，又不至于让人干等 */
val CAPTURE_DELAY_OPTIONS = listOf(3, 5)

/**
 * 无障碍的三层状态：系统开关、服务连接、真正可用。
 * 混成一个布尔就会写出「开关已开但什么也没发生」这种用户看不懂的提示。
 */
enum class A11yStage { OFF, NOT_CONNECTED, READY }

/** 截屏来源卡与权限页共用这一份判定，避免同一项出现两种说法 */
fun a11yStageOf(enabled: Boolean, connected: Boolean): A11yStage = when {
    !enabled -> A11yStage.OFF
    !connected -> A11yStage.NOT_CONNECTED
    else -> A11yStage.READY
}

/** Shizuku 五态的短提示 + 对应动作；每个动作都必须真能做，不允许点了没反应 */
data class ShizukuHint(val status: String, val action: String? = null)

fun shizukuHint(state: ShizukuState): ShizukuHint = when (state) {
    ShizukuState.NOT_INSTALLED -> ShizukuHint("未安装 · 可选")
    ShizukuState.NOT_RUNNING -> ShizukuHint("已安装，但没在运行", "打开 Shizuku")
    ShizukuState.UNSUPPORTED -> ShizukuHint("版本低于 11，暂不能用", "打开 Shizuku")
    ShizukuState.NO_PERMISSION -> ShizukuHint("正在运行，还没授权给本应用", "请求授权")
    // 不能写「优先用它截屏」：用户可能正选着「只用无障碍」，此刻 Shizuku 只是备选
    ShizukuState.READY -> ShizukuHint("已运行并授权，随时可截屏")
}

/** Shizuku 五态各给一个真能做的动作；未安装也要明确告诉用户「可以不装」 */
fun shizukuAction(context: Context, state: ShizukuState, onMessage: (String) -> Unit) {
    when (state) {
        ShizukuState.NOT_INSTALLED -> onMessage("Shizuku 是可选的：不装也能用无障碍截屏")
        ShizukuState.NOT_RUNNING, ShizukuState.UNSUPPORTED ->
            if (!ShizukuBridge.openManager(context)) {
                onMessage("无法打开 Shizuku，请手动启动它")
            }
        ShizukuState.NO_PERMISSION -> ShizukuBridge.requestPermission()
        ShizukuState.READY -> Unit
    }
}

/** 无障碍开关的执行结果：调用方据此决定提示文案 */
enum class A11yToggleResult {
    /** 借 Shizuku 写入成功 */
    Written,

    /** 已跳到系统无障碍设置，由用户手动改 */
    OpenedSettings,

    /** 写入失败或设置页打不开，需要提示手动处理 */
    Failed,
}

/**
 * 开 / 关无障碍：Shizuku 就绪时借 shell 一键写入，否则如实跳系统设置。
 *
 * 两个页面（自动记账主页、识屏设置页）共用同一套判定，避免「一边能一键关、
 * 另一边只能跳设置」这种口径分裂。
 */
suspend fun toggleAccessibility(
    context: Context,
    shizukuReady: Boolean,
    enabled: Boolean,
): A11yToggleResult {
    if (!shizukuReady) {
        return if (PaymentAccessibilityStatus.openSettings(context)) {
            A11yToggleResult.OpenedSettings
        } else {
            A11yToggleResult.Failed
        }
    }
    val ok = if (enabled) {
        AccessibilityShortcutHelper.disableAccessibility(context)
    } else {
        AccessibilityShortcutHelper.enableAccessibility(context)
    }
    return if (ok) A11yToggleResult.Written else A11yToggleResult.Failed
}
