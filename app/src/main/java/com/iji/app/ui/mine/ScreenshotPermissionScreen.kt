package com.iji.app.ui.mine

import android.Manifest
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import com.iji.app.accessibility.CapturePreferences
import com.iji.app.accessibility.PaymentAccessibilityStatus
import com.google.android.accessibility.selecttospeak.SelectToSpeakService
import com.iji.app.shizuku.ShizukuBridge
import com.iji.app.shizuku.ShizukuState
import com.iji.app.ui.components.IjiSettingsDivider
import com.iji.app.ui.components.IjiSettingsSection
import com.iji.app.ui.components.LocalSnackbarController
import com.iji.app.ui.components.ijiTopBarContentPadding
import com.iji.app.ui.components.ijiPageBottomPadding
import com.iji.app.ui.theme.LocalDimens
import com.iji.app.ui.theme.TextSecondary
import kotlinx.coroutines.launch

/**
 * 「识屏记账」自己的权限页：只列它真实依赖的四项。
 *
 * 为什么不复用全自动的「权限与运行保障」：那边有大半是自启动、省电策略、后台保活与
 * 自动恢复——它们服务的是 `AutoKeepAlive`，只在全自动常驻时才有意义。识屏是用户
 * 主动触发的一次性动作，把这些行摆在这里只会让人以为「不配置就不能识屏」。
 *
 * 无障碍单列一行而不是并进「截屏授权」：没装 Shizuku 的人只能走无障碍，
 * 汇总行只说「Shizuku / 无障碍都不可用」，不会告诉他到底该开哪一项。
 */
@Composable
fun ScreenshotPermissionScreen(
    onBack: () -> Unit,
    onOpenSourcePicker: () -> Unit,
) {
    val context = LocalContext.current
    val snackbar = LocalSnackbarController.current
    val scope = rememberCoroutineScope()
    var refreshKey by remember { mutableIntStateOf(0) }

    val state = remember(refreshKey) { screenshotPermissionState(context) }
    val items = state.items
    val missing = state.missing
    val firstMissing = items.firstOrNull { it.status == CheckStatus.WARN }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (!granted) snackbar.show("未授予通知权限，识屏完成后不会有任何提醒")
        refreshKey++
    }

    fun runAction(item: CheckItem) {
        when (item.key) {
            KEY_CAPTURE_SOURCE -> onOpenSourcePicker()

            KEY_ACCESSIBILITY -> scope.launch {
                // toggleAccessibility 的第三个参数是「当前已经开着」，它据此决定关还是开
                when (toggleAccessibility(context, state.shizukuReady, state.a11yEnabled)) {
                    A11yToggleResult.Written -> Unit
                    A11yToggleResult.OpenedSettings ->
                        snackbar.show("请在系统「无障碍」里开启本应用的服务")
                    A11yToggleResult.Failed ->
                        snackbar.show("无法打开无障碍设置，请手动前往")
                }
                refreshKey++
            }

            else -> runPermissionAction(
                context = context,
                item = item,
                onRequestNotificationPermission = {
                    notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                },
                onMessage = { message -> snackbar.show(message) },
            )
        }
    }

    // 系统授权只能在系统设置里改：回到本页时重查，避免状态与真实授权脱节
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshKey++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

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
                    val source = state.sourceLabel ?: "截屏"
                    "当前用 $source 识屏，截屏、通知与悬浮窗都已就绪"
                } else {
                    "缺的项不会影响已经识别出来的账单，但会让下一次识屏失败或没有结果提醒。"
                },
                ok = missing == 0,
                onAction = firstMissing?.let { item -> { runAction(item) } },
            )

            IjiSettingsSection("识屏所需") {
                items.forEachIndexed { index, item ->
                    PermissionStatusRow(item) { runAction(item) }
                    if (index < items.lastIndex) IjiSettingsDivider()
                }
            }

            Text(
                "识屏是你主动触发的一次性动作，不依赖自启动与后台保活；" +
                    "把系统里的授权关掉后，重新开启即可恢复，不需要重装。",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                lineHeight = 18.sp,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 2.dp),
            )
        }
    }
}

/** 页面一次检测的全部结果：避免在渲染层再重算一遍 Shizuku / 无障碍状态 */
private data class ScreenshotPermissionState(
    val items: List<CheckItem>,
    val missing: Int,
    val shizukuReady: Boolean,
    val a11yEnabled: Boolean,
    val sourceLabel: String?,
)

/**
 * 四项的检测：截屏授权（结论）、无障碍服务、通知、悬浮窗。
 *
 * 悬浮窗在用户关掉「悬浮窗确认」后不再算必需：此时结果走通知提醒，
 * 仍把未授权标红会让用户去开一个用不到的权限。
 *
 * 无障碍只在「没有 Shizuku 且它也没连上」时才算缺失，否则有 Shizuku 兜底，
 * 把它标红会让用 Shizuku 的用户一直看到一个修不掉的红项。
 */
private fun screenshotPermissionState(context: Context): ScreenshotPermissionState {
    val shizukuReady = ShizukuBridge.state(context) == ShizukuState.READY
    val a11yEnabled = PaymentAccessibilityStatus.isEnabled(context)
    val a11yConnected = PaymentAccessibilityStatus.isRunning(context) ||
        SelectToSpeakService.isConnected()
    val effective = CapturePreferences.resolveMode(
        mode = CapturePreferences.mode(context),
        shizukuReady = shizukuReady,
        a11yConnected = a11yConnected,
    )
    val all = detectPermissions(context)
    val notification = all.first { it.key == KEY_NOTIFICATION }
    val overlay = all.first { it.key == KEY_OVERLAY }
    val overlayConfirm = CapturePreferences.overlayConfirmEnabled(context, auto = false)

    val screenReady = effective != null
    val notificationReady = notification.status == CheckStatus.OK
    val overlayReady = !overlayConfirm || overlay.status == CheckStatus.OK
    val missing = listOf(!screenReady, !notificationReady, !overlayReady).count { it }
    val a11yStage = a11yStageOf(a11yEnabled, a11yConnected)
    val a11yDetail = when (a11yStage) {
        A11yStage.READY -> "已连接，可随时截屏"
        A11yStage.NOT_CONNECTED -> if (shizukuReady) {
            "开关已开，但服务没连上；当前用 Shizuku 识屏"
        } else {
            "开关已开，但服务没连上，识屏会失败"
        }
        A11yStage.OFF -> if (shizukuReady) {
            "未开启；当前用 Shizuku 识屏，不装也能用"
        } else {
            "未开启，没有 Shizuku 时识屏无法进行"
        }
    }
    val a11yReady = a11yStage == A11yStage.READY

    val sourceLabel = when (effective) {
        CapturePreferences.MODE_SHIZUKU -> "Shizuku"
        CapturePreferences.MODE_A11Y -> "无障碍服务"
        else -> null
    }

    val items = listOf(
        CheckItem(
            key = KEY_CAPTURE_SOURCE,
            title = "截屏授权",
            detail = when (effective) {
                CapturePreferences.MODE_SHIZUKU -> "Shizuku 已授权，可随时截屏"
                CapturePreferences.MODE_A11Y -> "无障碍服务已连接，可截屏"
                else -> "Shizuku 与无障碍都不可用，点「识屏」不会有反应"
            },
            status = if (screenReady) CheckStatus.OK else CheckStatus.WARN,
            actionLabel = if (screenReady) null else "去处理",
        ),
        CheckItem(
            key = KEY_ACCESSIBILITY,
            title = "无障碍服务",
            detail = a11yDetail,
            status = if (a11yReady || shizukuReady) CheckStatus.OK else CheckStatus.WARN,
            actionLabel = if (a11yReady || shizukuReady) null else "去开启",
            // 有 Shizuku 时它只是备选，说「已就绪」会让人以为已经开了
            okLabel = if (a11yReady) null else "可选",
        ),
        notification.copy(
            detail = if (notificationReady) {
                "已允许通知，识屏结果可提醒你回应用核对"
            } else {
                "未允许通知，识屏完成后不会有任何提醒"
            },
        ),
        if (overlayConfirm) {
            overlay
        } else {
            overlay.copy(
                detail = "已关闭悬浮窗确认，识别结果改用通知提醒",
                status = CheckStatus.OK,
                actionLabel = null,
            )
        },
    )

    return ScreenshotPermissionState(
        items = items,
        missing = missing,
        shizukuReady = shizukuReady,
        a11yEnabled = a11yEnabled,
        sourceLabel = sourceLabel,
    )
}
