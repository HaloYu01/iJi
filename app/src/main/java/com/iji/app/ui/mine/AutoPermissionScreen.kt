package com.iji.app.ui.mine

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.iji.app.accessibility.A11ySelfHeal
import com.iji.app.accessibility.AutoBookkeepingPrefs
import com.iji.app.accessibility.PaymentAccessibilityStatus
import com.iji.app.autorecord.AutoKeepAlive
import com.iji.app.ui.components.IjiSettingSwitch
import com.iji.app.ui.components.IjiSettingValue
import com.iji.app.ui.components.IjiSettingsDivider
import com.iji.app.ui.components.IjiSettingsRow
import com.iji.app.ui.components.IjiSettingsSection
import com.iji.app.ui.components.LocalSnackbarController
import com.iji.app.ui.components.ijiTopBarContentPadding
import com.iji.app.ui.components.ijiPageBottomPadding
import com.iji.app.ui.theme.LocalDimens
import com.iji.app.ui.theme.Radius
import com.iji.app.ui.theme.TextSecondary
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults

/**
 * 「权限与运行保障」页：全自动与半自动共用的唯一权限页。
 *
 * 单开一页而不是继续塞在自动记账页里：权限、自启动、省电与无障碍恢复都是「缺了才影响」
 * 的运行前提，平铺在主页会把真正要看的「在不在跑、监听谁」挤到下面。
 *
 * 复用 [detectPermissions] 与 [runPermissionAction]；本页只做只读检测 + 跳系统开关，
 * 不替用户改设置。自启动在部分 ROM 上读不到，如实显示「无法检测」，不伪装成已确认；
 * 省电策略（HyperOS）档位没有读取接口，跳转设置后弹窗由用户人工确认。
 */
@Composable
fun AutoPermissionScreen(
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val snackbar = LocalSnackbarController.current
    val scope = rememberCoroutineScope()

    var refreshKey by remember { mutableIntStateOf(0) }
    var items by remember { mutableStateOf(detectPermissions(context)) }
    var a11yAlert by remember { mutableStateOf(AutoBookkeepingPrefs.a11yAlertEnabled(context)) }
    var showBatteryConfirm by remember { mutableStateOf(false) }
    var pendingBatteryConfirm by remember { mutableStateOf(false) }
    val canSelfHeal = remember(refreshKey) { runCatching { A11ySelfHeal.canWrite(context) }.getOrDefault(false) }
    // 自动守护跟随「总闸 + 全自动」：这里只读状态，开关不单独提供，避免两处口径
    val keepAliveArmed = remember(refreshKey) { runCatching { AutoKeepAlive.isArmed(context) }.getOrDefault(false) }

    // 去系统设置授权后回来自动重查，不要求用户手动刷新
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                items = detectPermissions(context)
                // 确认弹窗等从系统授权框回来再弹：跳转是异步的，立即弹会跟系统框叠在一起
                if (pendingBatteryConfirm) {
                    pendingBatteryConfirm = false
                    showBatteryConfirm = true
                }
                refreshKey++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (!granted) snackbar.show("未授予通知权限，提醒将无法送达")
        items = detectPermissions(context)
    }

    val runAction: (CheckItem) -> Unit = { item ->
        val jumped = runPermissionAction(
            context = context,
            item = item,
            onRequestNotificationPermission = {
                permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            },
            onMessage = { message -> snackbar.show(message) },
            onReconnectAccessibility = {
                snackbar.show("正在重新连接无障碍服务…")
                scope.launch {
                    val ok = runCatching { reconnectAccessibility(context) }.getOrDefault(false)
                    if (ok) {
                        snackbar.show("无障碍服务已重新连接")
                    } else {
                        // 没有 Shizuku / WRITE_SECURE_SETTINGS 时只能手动开关一次
                        snackbar.show("请在系统设置里关闭再重新开启该服务")
                        runCatching { PaymentAccessibilityStatus.openSettings(context) }
                    }
                    items = detectPermissions(context)
                    refreshKey++
                }
            },
        )
        // 记下待确认，等从系统授权框回来（ON_RESUME）再弹，避免跟系统框同屏叠加
        if (item.key == KEY_BATTERY && jumped) pendingBatteryConfirm = true
    }

    val byKey = items.associateBy { it.key }
    val required = PermissionRequiredKeys.mapNotNull { byKey[it] }
    val background = PermissionBackgroundKeys.mapNotNull { byKey[it] }
    val optional = PermissionOptionalKeys.mapNotNull { byKey[it] }
    val missing = required.count { it.status == CheckStatus.WARN }
    val firstMissing = required.firstOrNull { it.status == CheckStatus.WARN }

    MineSubPage(title = "权限与运行保障", onBack = onBack) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = LocalDimens.current.screenPadding)
                .padding(top = ijiTopBarContentPadding(), bottom = ijiPageBottomPadding(32.dp)),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            PermissionSummaryCard(
                title = if (missing == 0) "全部就绪" else "$missing 项需要处理",
                subtitle = if (missing == 0) {
                    "三项必需权限已开启，切到账单页会自动识别"
                } else {
                    "开启后自动记账才能在微信、支付宝页面稳定识别账单。"
                },
                ok = missing == 0,
                onAction = firstMissing?.let { item -> { runAction(item) } },
            )

            // 启动提醒：无障碍被系统关掉后，用户下次打开应用时得到一次明确交代
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = Radius.xxl,
                insideMargin = PaddingValues(0.dp),
                colors = CardDefaults.defaultColors(MaterialTheme.colorScheme.surface),
            ) {
                IjiSettingsRow(
                    title = "无障碍关闭提醒",
                    subtitle = "自动记账已开启但无障碍服务关闭时，启动应用提醒我",
                ) {
                    IjiSettingSwitch(a11yAlert) { on ->
                        a11yAlert = on
                        AutoBookkeepingPrefs.setA11yAlertEnabled(context, on)
                    }
                }
            }

            PermissionSection("必需权限", required, runAction)

            IjiSettingsSection("后台运行保障") {
                background.forEachIndexed { index, item ->
                    PermissionStatusRow(item) { runAction(item) }
                    if (index < background.lastIndex) IjiSettingsDivider()
                }
                IjiSettingsDivider()
                // 自动恢复：被系统清理后由后台巡检自己修回，不需要用户点通知
                IjiSettingsRow(
                    title = "自动恢复",
                    subtitle = if (keepAliveArmed) {
                        "开机与每 30 分钟自检，被清理后自动把无障碍服务修回来"
                    } else {
                        "关闭总闸或未切到全自动时不启用"
                    },
                ) {
                    IjiSettingValue(if (keepAliveArmed) "已启用" else "未启用")
                }
                // 高级恢复：没有 Shizuku 时，用一条 adb 命令换「被清理后能自己修回」
                IjiSettingsRow(
                    title = "高级恢复",
                    subtitle = if (canSelfHeal) {
                        "已授权：被系统关闭后可自己修回"
                    } else {
                        "无 Shizuku 时，用电脑执行一次命令"
                    },
                    onClick = {
                        if (!canSelfHeal) {
                            runCatching {
                                val manager = context.getSystemService(Context.CLIPBOARD_SERVICE)
                                    as ClipboardManager
                                manager.setPrimaryClip(
                                    ClipData.newPlainText("adb", A11ySelfHeal.adbCommand(context)),
                                )
                            }
                            snackbar.show("命令已复制，粘贴到电脑终端执行")
                        }
                    },
                ) {
                    IjiSettingValue(if (canSelfHeal) "已开启" else "复制")
                }
            }

            PermissionSection("可选增强", optional, runAction)

            Column(
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            ) {
                Text(
                    "自启动在部分机型上无法准确读取，需要进入系统设置手动确认；" +
                        "它和通知、悬浮窗一样，不会代替上方的必需权限。",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    lineHeight = 18.sp,
                )
            }
        }
    }

    BatteryOptConfirmDialog(
        show = showBatteryConfirm,
        onConfirm = {
            showBatteryConfirm = false
            items = detectPermissions(context)
            refreshKey++
        },
        onDismiss = { showBatteryConfirm = false },
    )
}


