package com.iji.app.accessibility

import android.accessibilityservice.AccessibilityServiceInfo
import android.content.ComponentName
import com.google.android.accessibility.selecttospeak.SelectToSpeakService
import android.content.Context
import android.content.Intent
import android.provider.Settings
import android.text.TextUtils
import android.view.accessibility.AccessibilityManager

/**
 * 无障碍服务的启用状态查询、系统设置跳转，以及「音量键快捷键」绑定状态查询。
 *
 * 无障碍服务**没有**「是否已授权」的公开 API，只能读系统 `Settings.Secure` 里的
 * `ENABLED_ACCESSIBILITY_SERVICES`（已启用的服务组件列表）和
 * `accessibility_shortcut_target_service`（音量键快捷键当前指向谁）来判断，
 * 这是社区通用做法。**应用自身 uid 无权写入**这些字段；但用户主动点击、且 Shizuku 已授权时，
 * 可借 shell 身份写入（见 [AccessibilityShortcutHelper]，带备份与一键恢复）。
 */
object PaymentAccessibilityStatus {

    /** 目标服务组件名，形如 `com.iji.app/.accessibility.SelectToSpeakService` */
    fun serviceComponent(context: Context): ComponentName = ComponentName(
        context.packageName,
        SelectToSpeakService::class.java.name,
    )

    fun isEnabled(context: Context): Boolean {
        val expected = serviceComponent(context).flattenToString()
        val enabled = runCatching {
            Settings.Secure.getString(
                context.contentResolver,
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,
            )
        }.getOrNull().orEmpty()
        if (enabled.isBlank()) return false
        // 系统返回值是以 ':' 分隔的扁平组件名列表，大小写与简写可能有差异
        val splitter = TextUtils.SimpleStringSplitter(':')
        splitter.setString(enabled)
        return splitter.any { it.equals(expected, ignoreCase = true) }
    }

    /**
     * 服务是否**真的**被系统绑定在运行（钱迹 `RUNNING` 的判定方式）。
     *
     * 与 [isEnabled] 的区别：isEnabled 读的是用户开关，本方法读的是
     * `AccessibilityManager` 里实际已绑定的服务列表。开关开着但服务被冻结、
     * 被系统限制或尚未重新绑定时，isEnabled 为 true 而本方法为 false——
     * 这正是「设置里开着、页面却显示没连上」的那种情况。
     */
    fun isRunning(context: Context): Boolean {
        val manager = runCatching {
            context.getSystemService(Context.ACCESSIBILITY_SERVICE) as? AccessibilityManager
        }.getOrNull() ?: return false
        val expected = serviceComponent(context)
        return runCatching {
            manager.getEnabledAccessibilityServiceList(AccessibilityServiceInfo.FEEDBACK_ALL_MASK)
                .any { info ->
                    val service = info.resolveInfo?.serviceInfo ?: return@any false
                    service.packageName == expected.packageName &&
                        service.name == expected.className
                }
        }.getOrDefault(false)
    }

    /** 跳转系统「无障碍」设置页，让用户手动开启（应用无法代替用户授权） */
    fun openSettings(context: Context): Boolean {
        val intent = Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS).apply {
            addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)
        }
        return runCatching { context.startActivity(intent); true }.getOrDefault(false)
    }

    /** 系统快捷键被其它服务占用时，双音量组合不会进入本应用 */
    fun isVolumeShortcutBound(context: Context): Boolean {
        val expected = ComponentName(context, VolumeKeyCaptureService::class.java).flattenToString()
        return SHORTCUT_TARGET_KEYS.any { key ->
            val targets = runCatching {
                Settings.Secure.getString(context.contentResolver, key)
            }.getOrNull().orEmpty()
            TextUtils.SimpleStringSplitter(':').apply { setString(targets) }
                .any { it.equals(expected, ignoreCase = true) }
        }
    }

    fun openShortcutSettings(context: Context): Boolean = openSettings(context)

    private val SHORTCUT_TARGET_KEYS = listOf(
        "accessibility_shortcut_target_service",
        "accessibility_shortcut_targets",
    )
}