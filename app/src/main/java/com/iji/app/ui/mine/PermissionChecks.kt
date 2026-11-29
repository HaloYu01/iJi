package com.iji.app.ui.mine

import android.app.ActivityManager
import android.app.AppOpsManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.PowerManager
import android.provider.Settings
import androidx.core.app.NotificationManagerCompat
import com.iji.app.accessibility.A11ySelfHeal
import com.iji.app.accessibility.AccessibilityShortcutHelper
import com.iji.app.accessibility.AutoBookkeepingPrefs
import com.iji.app.accessibility.CapturePreferences
import com.iji.app.accessibility.PaymentAccessibilityStatus
import com.iji.app.reminder.SuperIslandNotifier
import com.iji.app.shizuku.ShizukuBridge
import com.iji.app.shizuku.ShizukuState
import com.iji.app.ui.overlay.BillOverlay
import org.lsposed.hiddenapibypass.HiddenApiBypass

/**
 * 运行前提的检测与修复动作（纯逻辑，无 UI）。
 *
 * 权限与运行保障页、开局引导第 4 步共用这一份，避免两处口径漂移：
 * 通知被关 → 所有提醒无声消失；悬浮窗没授权 → 识屏结果弹不出确认卡片；
 * 电池优化没忽略 / 自启动被禁 → 进程被杀后提醒停摆；
 * 无障碍没开 → 自动记账静默失效。
 *
 * 设计约定：
 * - **只读检测**：不替用户改任何系统设置，只显示状态 + 跳转对应开关页；
 * - **三态**而非布尔：[CheckStatus.SKIP] 表示「无法检测 / 不强制」（如非小米机型的
 *   自启动开关、可选的 Shizuku），不计入失败，避免把没有的东西误报成故障。
 */

/** 单项检测结论三态：OK 就绪 · WARN 需要处理 · SKIP 无法检测 / 不强制（不计入失败） */
internal enum class CheckStatus { OK, WARN, SKIP }

/**
 * 一项运行前提的检测结果。开局引导页的「权限」步骤复用同一份检测，避免两处口径漂移。
 *
 * @param key 动作分发用的稳定 id（见 [runPermissionAction]）
 * @param actionLabel 右侧修复动作文案；null = 当前状态无需动作
 */
internal data class CheckItem(
    val key: String,
    val title: String,
    val detail: String,
    val status: CheckStatus,
    val actionLabel: String? = null,
    /** 就绪时右侧的状态词；null 用「已就绪」。给「可选但没启用」的项用，避免说成故障 */
    val okLabel: String? = null,
)

internal const val KEY_NOTIFICATION = "notification"
internal const val KEY_OVERLAY = "overlay"
internal const val KEY_BATTERY = "battery"
internal const val KEY_BACKGROUND = "background"
internal const val KEY_AUTOSTART = "autostart"
internal const val KEY_MIUI_POWER = "miui_power"
internal const val KEY_SHIZUKU = "shizuku"
internal const val KEY_ACCESSIBILITY = "accessibility"

/** 截屏授权不是系统权限项，单独一个稳定 key，动作是回「自动记账」页选来源而不是系统设置 */
internal const val KEY_CAPTURE_SOURCE = "capture_source"

/** MIUI/HyperOS 自启动开关的 AppOps 编号（无公开名字，历代 MIUI/HyperOS 通用） */
private const val MIUI_OP_AUTO_START = 10008

// ── 检测逻辑（纯函数，页面 ON_RESUME 时整表重算；开局引导页复用同一份）──────────────

internal fun detectPermissions(context: Context): List<CheckItem> = listOf(
    notificationItem(context),
    overlayItem(context),
    batteryItem(context),
    backgroundItem(context),
    autoStartItem(context),
    miuiPowerPolicyItem(context),
    shizukuItem(context),
    accessibilityItem(context),
)

/**
 * 悬浮窗权限（识屏记账的确认卡片要浮在其他应用之上）。
 * 复用 [BillOverlay.canShow] 的口径，保证权限页的结论与实际弹窗判断一致：
 * 未授权时 BillOverlay.show 会退回通知，用户看到的就是「识屏结果没有卡片」。
 */
private fun overlayItem(context: Context): CheckItem {
    val granted = runCatching { BillOverlay.canShow(context) }.getOrDefault(false)
    return CheckItem(
        key = KEY_OVERLAY,
        title = "悬浮窗权限",
        detail = if (granted) {
            "已授权，识屏记账的确认卡片可浮在其他应用上"
        } else {
            "未授权，识屏结果无法弹出确认卡片，会退回通知"
        },
        status = if (granted) CheckStatus.OK else CheckStatus.WARN,
        actionLabel = if (granted) null else "去开启",
    )
}

/**
 * 通知权限。用 areNotificationsEnabled 而不是 checkSelfPermission：
 * 它同时覆盖 Android 13+ 的运行时权限和低版本系统设置里的通知总开关
 * （低版本把通知关掉后权限查询仍是 GRANTED，会误报）。
 */
private fun notificationItem(context: Context): CheckItem {
    val enabled = runCatching { NotificationManagerCompat.from(context).areNotificationsEnabled() }
        .getOrDefault(false)
    return CheckItem(
        key = KEY_NOTIFICATION,
        title = "通知权限",
        detail = if (enabled) {
            "已允许通知，记账提醒与预算告警可正常送达"
        } else {
            "未允许通知，所有提醒都会无声消失"
        },
        status = if (enabled) CheckStatus.OK else CheckStatus.WARN,
        actionLabel = if (enabled) {
            null
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) "去授权" else "去设置",
    )
}

/** 忽略电池优化：白名单内的应用后台不会被 Doze 冻结网络与任务调度 */
private fun batteryItem(context: Context): CheckItem {
    val ignoring = runCatching {
        (context.getSystemService(Context.POWER_SERVICE) as PowerManager)
            .isIgnoringBatteryOptimizations(context.packageName)
    }.getOrDefault(false)
    return CheckItem(
        key = KEY_BATTERY,
        title = "忽略电池优化",
        detail = if (ignoring) {
            "已在电池优化白名单，锁屏后提醒不会被推迟"
        } else {
            "锁屏后提醒可能被推迟到下次亮屏才送达"
        },
        status = if (ignoring) CheckStatus.OK else CheckStatus.WARN,
        actionLabel = if (ignoring) null else "去设置",
    )
}

/**
 * 后台运行限制（Android 9+ 的「受限后台」开关，应用信息 → 电池 → 后台限制）。
 * 该开关一开，应用的后台服务与任务调度全部停摆；9 以下没有这个机制，视为可用。
 */
private fun backgroundItem(context: Context): CheckItem {
    val restricted = isBackgroundRestrictedNow(context)
    return CheckItem(
        key = KEY_BACKGROUND,
        title = "后台运行",
        detail = when {
            restricted -> "后台活动已被系统限制，提醒与自动记账会停摆"
            Build.VERSION.SDK_INT >= Build.VERSION_CODES.P -> "未开启「受限后台」，可正常后台运行"
            else -> "此系统版本不存在后台限制机制"
        },
        status = if (restricted) CheckStatus.WARN else CheckStatus.OK,
        actionLabel = if (restricted) "去设置" else null,
    )
}

/** 系统级「受限后台」当前值；省电策略检测与 [backgroundItem] 共用同一口径 */
private fun isBackgroundRestrictedNow(context: Context): Boolean =
    Build.VERSION.SDK_INT >= Build.VERSION_CODES.P && runCatching {
        (context.getSystemService(Context.ACTIVITY_SERVICE) as ActivityManager).isBackgroundRestricted
    }.getOrDefault(false)

/**
 * 自启动（后台保活）。MIUI/HyperOS 的自启动开关是 AppOps 隐藏 op 10008，
 * 没有公开 API，反射读取；读不到（非小米 / 系统限制）返回 null → 显示「无法检测」
 * 而不是误报。这是 MIUI 杀后台后提醒失效的最常见元凶。
 */
private fun autoStartItem(context: Context): CheckItem {
    val autoStart = detectAutoStart(context)
    return CheckItem(
        key = KEY_AUTOSTART,
        title = "自启动（后台保活）",
        detail = when (autoStart) {
            true -> "已允许自启动，进程被杀后可重新拉起"
            false -> "自启动被禁止，进程被杀后定时提醒会失效"
            null -> "无法检测（非 MIUI/HyperOS），请自行确认"
        },
        status = when (autoStart) {
            true -> CheckStatus.OK
            false -> CheckStatus.WARN
            null -> CheckStatus.SKIP
        },
        actionLabel = "去设置",
    )
}

/** MIUI/HyperOS 自启动开关读取；true/false = 已知状态，null = 读不到 */
private fun detectAutoStart(context: Context): Boolean? {
    // 先按厂商短路：非小米系统上这个 op 没有意义，避免个别 ROM 恰好返回 0 造成误报
    if (!SuperIslandNotifier.isMiui()) return null
    return runCatching {
        val appOps = context.getSystemService(Context.APP_OPS_SERVICE) as AppOpsManager
        val uid = context.packageManager.getApplicationInfo(context.packageName, 0).uid
        val mode = runCatching {
            // API 29+ 公开的 String-op 重载查不到自定义编号，int-op 版本是隐藏方法 ——
            // 统一走 HiddenApiBypass（对非隐藏方法等价于普通反射，对新旧系统都适用）
            HiddenApiBypass.invoke(
                AppOpsManager::class.java,
                appOps,
                "checkOpNoThrow",
                MIUI_OP_AUTO_START,
                uid,
                context.packageName,
            ) as Int
        }.getOrElse {
            runCatching {
                // 老 MIUI 上 HiddenApiBypass 不可用时再退普通反射（该版本上方法还是公开的）
                val method = AppOpsManager::class.java.getMethod(
                    "checkOpNoThrow",
                    Int::class.javaPrimitiveType,
                    Int::class.javaPrimitiveType,
                    String::class.java,
                )
                method.invoke(appOps, MIUI_OP_AUTO_START, uid, context.packageName) as Int
            }.getOrElse { return null }
        }
        when (mode) {
            0 -> true // MODE_ALLOWED
            1, 2 -> false // MODE_IGNORED / MODE_ERRORED
            else -> null // MODE_DEFAULT / ERR 等未知语义，宁可显示无法检测
        }
    }.getOrNull()
}

/**
 * HyperOS per-app 省电策略（无限制 / 智能限制 / 后台超时切断）。
 * PowerKeeper 没有公开的档位读取接口，只能「直达设置页 + 用户人工确认」；
 * 系统侧 [isBackgroundRestrictedNow] 是唯一能读到的旁证：用户确认过但它为 true，
 * 说明档位多半被系统改了回去。
 */
private fun miuiPowerPolicyItem(context: Context): CheckItem {
    if (!SuperIslandNotifier.isMiui()) {
        return CheckItem(
            key = KEY_MIUI_POWER,
            title = "省电策略（HyperOS）",
            detail = "非 HyperOS/MIUI 设备，没有厂商省电策略",
            status = CheckStatus.SKIP,
        )
    }
    val confirmed = runCatching { AutoBookkeepingPrefs.miuiPowerConfirmed(context) }.getOrDefault(false)
    val restricted = isBackgroundRestrictedNow(context)
    val settled = confirmed && !restricted
    return CheckItem(
        key = KEY_MIUI_POWER,
        title = "省电策略（HyperOS）",
        detail = when {
            settled -> "已确认为「无限制」，HyperOS 不会限制本应用后台"
            confirmed && restricted -> "系统检测到后台运行受限，省电策略可能被改回，请重新设为「无限制」"
            else -> "省电策略档位无法程序读取：进入后设为「无限制」，返回后点「已完成」确认"
        },
        status = if (settled) CheckStatus.OK else CheckStatus.WARN,
        actionLabel = if (settled) null else "去设置",
        okLabel = if (settled) "已确认" else null,
    )
}

/**
 * HyperOS 省电策略页的三级直达 Intent（对齐 momi 的回落链）。每个入口随版本增减，
 * 逐级试到能打开为止，全部失败由调用侧回落应用详情页。
 * extras 键随版本不同读 uid 或 package_uid，两个都带上（momi 实证用 "uid"），
 * 目标页不认识的键会忽略。
 */
internal fun buildMiuiPowerIntents(context: Context): List<Intent> {
    val appInfo = context.applicationInfo
    val label = context.packageManager.getApplicationLabel(appInfo).toString()
    fun Intent.putPowerExtras(): Intent = apply {
        putExtra("package_name", context.packageName)
        putExtra("package_label", label)
        putExtra("uid", appInfo.uid)
        putExtra("package_uid", appInfo.uid)
    }
    return listOf(
        // PowerKeeper 的 per-app 省电策略页（应用信息 → 省电策略）
        Intent("miui.intent.action.HIDDEN_APPS_CONFIG_ACTIVITY")
            .setComponent(
                ComponentName("com.miui.powerkeeper", "com.miui.powerkeeper.ui.HiddenAppsConfigActivity"),
            )
            .putPowerExtras(),
        // 老版安全中心的电量详情页（部分版本没有 PowerKeeper 专属页）
        Intent().setComponent(
            ComponentName("com.miui.securitycenter", "com.miui.powercenter.legacypowerrank.PowerDetailActivity"),
        ).putPowerExtras(),
        // PowerKeeper 的省电策略配置 action 入口
        Intent("miui.intent.action.POWER_HIDE_MODE_APP_CONFIG")
            .setPackage("com.miui.powerkeeper")
            .putPowerExtras(),
    ).onEach { it.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK) }
}

/**
 * Shizuku 运行状态（五态来自 [ShizukuState]，严格递进：没装 → 没运行 → 没授权 → 可用）。
 * Shizuku 是可选增强（识屏、超级岛 bypass），未装算 SKIP 不算故障；
 * 但装了没开 / 没授权说明用户想用它而没走完流程，算 WARN 提示补完。
 */
private fun shizukuItem(context: Context): CheckItem {
    val state = runCatching { ShizukuBridge.state(context) }.getOrDefault(ShizukuState.NOT_INSTALLED)
    val (status, detail, action) = when (state) {
        ShizukuState.READY ->
            Triple(CheckStatus.OK, "已安装并授权，识屏与超级岛 bypass 可用", null)
        ShizukuState.NO_PERMISSION ->
            Triple(CheckStatus.WARN, "Shizuku 正在运行，但尚未授权本应用", "去授权")
        ShizukuState.NOT_RUNNING ->
            Triple(CheckStatus.WARN, "已安装但未运行，请先完成启动", "去启动")
        ShizukuState.NOT_INSTALLED ->
            Triple(CheckStatus.SKIP, "未安装（可选增强，缺省不影响基本功能）", "去了解")
        ShizukuState.UNSUPPORTED ->
            Triple(CheckStatus.WARN, "版本过低（需 v11+），借不到 shell 服务", "去了解")
    }
    return CheckItem(
        key = KEY_SHIZUKU,
        title = "Shizuku 运行状态",
        detail = detail,
        status = status,
        actionLabel = action,
    )
}

/**
 * 三态：未开启 / 已开启但未连接 / 已连接。HyperOS 加速后常见「还在列表里但没绑定」，
 * 只读开关会显示正常却已不识别账单。无特殊需求严禁私自修改。
 */
private fun accessibilityItem(context: Context): CheckItem {
    val enabled = runCatching { PaymentAccessibilityStatus.isEnabled(context) }.getOrDefault(false)
    val running = enabled &&
        runCatching { PaymentAccessibilityStatus.isRunning(context) }.getOrDefault(false)
    // 开过但被系统关掉才给自动恢复；从没开过属于引导问题
    val everConnected = runCatching { CapturePreferences.lastA11yConnectedAt(context) > 0L }
        .getOrDefault(false)
    return when {
        !enabled -> CheckItem(
            key = KEY_ACCESSIBILITY,
            title = "无障碍服务（自动记账）",
            detail = if (everConnected) {
                "已被系统关闭，当前不会识别账单；此前可正常识别，可尝试自动恢复"
            } else {
                "未开启，通知自动记账不可用"
            },
            status = CheckStatus.WARN,
            actionLabel = if (everConnected) "恢复服务" else "去开启",
        )
        !running -> CheckItem(
            key = KEY_ACCESSIBILITY,
            title = "无障碍服务（自动记账）",
            detail = "已开启但未连接：服务被系统冻结或清理，当前不会识别账单",
            status = CheckStatus.WARN,
            actionLabel = "重新连接",
        )
        else -> CheckItem(
            key = KEY_ACCESSIBILITY,
            title = "无障碍服务（自动记账）",
            detail = "已连接运行中，支付通知与账单页可自动识别",
            status = CheckStatus.OK,
            actionLabel = null,
        )
    }
}

/**
 * 自动重连：Shizuku 优先，其次 WRITE_SECURE_SETTINGS，都没有返回 false 由调用方跳设置。
 * 只恢复系统绑定，不碰识别规则；无特殊需求严禁私自修改。
 */
internal suspend fun reconnectAccessibility(context: Context): Boolean {
    if (runCatching { PaymentAccessibilityStatus.isRunning(context) }.getOrDefault(false)) return true
    return when {
        AccessibilityShortcutHelper.isShizukuReady(context) ->
            AccessibilityShortcutHelper.enableAccessibility(context)
        A11ySelfHeal.canWrite(context) ->
            A11ySelfHeal.enable(context) && A11ySelfHeal.waitUntilRunning(context)
        else -> false
    }
}

// ── 跳转工具（runCatching 在调用侧统一包）──────────────────────────────────

/**
 * 执行一项运行前提的修复动作：每项一个稳定跳转目标，系统没有对应入口时逐级回落，
 * 不允许「点了没反应」。
 *
 * 抽成共享函数是因为开局引导第 4 步也直接调用它（点某项 → 直接进系统开关），
 * 两处若各写一份，跳转目标与回落链必然漂移。
 *
 * @param onRequestNotificationPermission Android 13+ 用运行时弹窗申请通知权限；
 *        由调用侧传自己的 launcher，保证授权结果回调后能重新检测
 * @param onReconnectAccessibility 「已开启但未连接」时的自动重连（挂起工作在调用侧的
 *        协程里做）；不传或重连失败时退回系统无障碍设置
 * @param onMessage 无法跳转 / 无可跳页面时向用户交代原因（调用侧的 snackbar）
 * @return 是否成功发起了一次跳转；省电策略项据此决定是否弹人工确认框（只有真的
 *         到得了设置页，追问「是否已设为无限制」才有意义）
 */
internal fun runPermissionAction(
    context: Context,
    item: CheckItem,
    onRequestNotificationPermission: () -> Unit,
    onMessage: (String) -> Unit,
    onReconnectAccessibility: (() -> Unit)? = null,
): Boolean =
    runCatching {
        when (item.key) {
            KEY_NOTIFICATION -> {
                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                    onRequestNotificationPermission()
                } else {
                    openAppNotificationSettings(context)
                }
                true
            }

            KEY_OVERLAY -> {
                // 个别 ROM 没有 ACTION_MANAGE_OVERLAY_PERMISSION 入口，回落应用详情页
                if (!BillOverlay.openPermissionSettings(context)) openAppDetails(context)
                true
            }

            KEY_BATTERY -> {
                runCatching {
                    // 直接申请弹窗（需 manifest 声明 REQUEST_IGNORE_BATTERY_OPTIMIZATIONS）
                    context.startActivity(
                        Intent(
                            Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                            Uri.parse("package:${context.packageName}"),
                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }.getOrElse {
                    // 个别 ROM 移除了直接申请入口，回落到白名单总列表（无需权限声明）
                    context.startActivity(
                        Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS)
                            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }
                true
            }

            KEY_BACKGROUND -> {
                openAppDetails(context)
                true
            }

            KEY_AUTOSTART -> {
                val opened = runCatching {
                    // MIUI/HyperOS 的自启动管理页（安全中心内）；签名/包名随版本变化，失败即回落
                    context.startActivity(
                        Intent().setComponent(
                            ComponentName(
                                "com.miui.securitycenter",
                                "com.miui.permcenter.autostart.AutoStartManagementActivity",
                            ),
                        ).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                    )
                }.isSuccess
                if (!opened) openAppDetails(context)
                true
            }

            KEY_MIUI_POWER -> {
                val opened = buildMiuiPowerIntents(context).any { intent ->
                    runCatching { context.startActivity(intent) }.isSuccess
                }
                if (!opened) openAppDetails(context)
                true
            }

            KEY_SHIZUKU -> when (
                runCatching { ShizukuBridge.state(context) }
                    .getOrDefault(ShizukuState.NOT_INSTALLED)
            ) {
                ShizukuState.NOT_RUNNING -> {
                    if (!ShizukuBridge.openManager(context)) {
                        onMessage("无法打开 Shizuku，请手动启动它")
                    }
                    true
                }

                ShizukuState.NO_PERMISSION -> {
                    ShizukuBridge.requestPermission()
                    true
                }
                // 未装 / 版本过低：没有应用内引导页可跳，如实提示安装要求
                ShizukuState.NOT_INSTALLED, ShizukuState.UNSUPPORTED -> {
                    onMessage("需要安装 Shizuku 11 及以上才能用 Shizuku 截屏")
                    false
                }
                ShizukuState.READY -> false
            }

            KEY_ACCESSIBILITY -> {
                // 「已开启未连接」与「被 HyperOS 移出启用列表」都先自动恢复，失败再跳设置
                val needsReconnect = runCatching {
                    !PaymentAccessibilityStatus.isRunning(context) &&
                        (
                            PaymentAccessibilityStatus.isEnabled(context) ||
                                CapturePreferences.lastA11yConnectedAt(context) > 0L
                            )
                }.getOrDefault(false)
                if (needsReconnect && onReconnectAccessibility != null) {
                    onReconnectAccessibility.invoke()
                } else if (!PaymentAccessibilityStatus.openSettings(context)) {
                    onMessage("无法打开无障碍设置，请手动前往")
                }
                true
            }

            // when 作为表达式必须穷尽；未知 key 没有对应跳转，按「没跳成」处理
            else -> false
        }
    }.onFailure { onMessage("无法打开对应设置页，请手动前往系统设置") }.getOrDefault(false)

private fun openAppNotificationSettings(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_APP_NOTIFICATION_SETTINGS)
            .putExtra(Settings.EXTRA_APP_PACKAGE, context.packageName)
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}

private fun openAppDetails(context: Context) {
    context.startActivity(
        Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))
            .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
    )
}
