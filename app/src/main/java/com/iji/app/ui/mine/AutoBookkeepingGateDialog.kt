package com.iji.app.ui.mine

import android.Manifest
import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.iji.app.accessibility.AutoBookkeepingPrefs
import com.iji.app.accessibility.CapturePreferences
import com.iji.app.accessibility.PaymentAccessibilityStatus
import com.iji.app.shizuku.ShizukuBridge
import com.iji.app.shizuku.ShizukuState
import com.iji.app.ui.components.IjiDialog
import com.iji.app.ui.components.LocalSnackbarController
import com.iji.app.ui.theme.Radius
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults

/**
 * 总闸的必需权限清单，按方式取不同的项：
 * 全自动要常驻识别与后台存活；半自动只要一次主动截屏能成。
 * 缺项时不允许合闸——总闸开着但权限不全，识别只会静默失效。
 */
private fun autoGateItems(context: Context, auto: Boolean): List<CheckItem> {
    val byKey = detectPermissions(context).associateBy { it.key }
    if (auto) {
        return listOf(KEY_ACCESSIBILITY, KEY_NOTIFICATION, KEY_OVERLAY).mapNotNull { byKey[it] }
    }
    // 有 Shizuku 时无障碍只是备选，标红会让用 Shizuku 的人永远合不了闸
    val shizukuReady = ShizukuBridge.state(context) == ShizukuState.READY
    return buildList {
        byKey[KEY_ACCESSIBILITY]?.let { a11y ->
            add(
                if (shizukuReady && a11y.status == CheckStatus.WARN) {
                    a11y.copy(
                        detail = "未开启；当前用 Shizuku 截屏，不影响识屏",
                        status = CheckStatus.OK,
                        actionLabel = null,
                        okLabel = "可选",
                    )
                } else {
                    a11y
                },
            )
        }
        byKey[KEY_NOTIFICATION]?.let { add(it) }
        // 关掉悬浮窗确认后结果走通知，这项不再必需
        if (CapturePreferences.overlayConfirmEnabled(context, auto = false)) {
            byKey[KEY_OVERLAY]?.let { add(it) }
        }
    }
}

/** 缺几项必需权限；0 = 可以直接合闸 */
internal fun autoGateMissing(context: Context, auto: Boolean): Int =
    autoGateItems(context, auto).count { it.status == CheckStatus.WARN }

/**
 * 合闸前的权限清单：全部就绪才能确认，整行可点直达系统开关页。
 * [refreshKey] 由调用页 ON_RESUME 推进，从系统设置回来自动重查。
 */
@Composable
internal fun AutoBookkeepingGateDialog(
    show: Boolean,
    auto: Boolean,
    refreshKey: Int,
    onDismiss: () -> Unit,
    onConfirm: () -> Unit,
) {
    val context = LocalContext.current
    val snackbar = LocalSnackbarController.current
    val scope = rememberCoroutineScope()

    var localKey by remember { mutableIntStateOf(0) }
    var showBatteryConfirm by remember { mutableStateOf(false) }
    var pendingBatteryConfirm by remember { mutableStateOf(false) }
    // 确认弹窗等从系统授权框回来再弹：跳转是异步的，立即弹会跟系统框叠在一起
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME && pendingBatteryConfirm) {
                pendingBatteryConfirm = false
                showBatteryConfirm = true
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
    // 收起动画期间保留上次清单，否则弹窗滑出时会先塌成空壳
    var items by remember { mutableStateOf<List<CheckItem>>(emptyList()) }
    LaunchedEffect(show, auto, refreshKey, localKey) {
        if (show) items = autoGateItems(context, auto)
    }
    val ready = items.isNotEmpty() && items.none { it.status == CheckStatus.WARN }

    val notificationLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (!granted) snackbar.show("未授予通知权限，记账提醒不会送达")
        localKey++
    }

    val runAction: (CheckItem) -> Unit = { item ->
        val jumped = runPermissionAction(
            context = context,
            item = item,
            onRequestNotificationPermission = {
                notificationLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
            },
            onMessage = { snackbar.show(it) },
            onReconnectAccessibility = {
                scope.launch {
                    val ok = runCatching { reconnectAccessibility(context) }.getOrDefault(false)
                    if (!ok) {
                        snackbar.show("请在系统设置里关闭再重新开启该服务")
                        runCatching { PaymentAccessibilityStatus.openSettings(context) }
                    }
                    localKey++
                }
            },
        )
        // 记下待确认，等从系统授权框回来（ON_RESUME）再弹，避免跟系统框同屏叠加
        if (item.key == KEY_BATTERY && jumped) pendingBatteryConfirm = true
    }

    IjiDialog(
        show = show,
        onDismissRequest = onDismiss,
        title = "开启自动记账",
        summary = if (auto) {
            "全自动需要常驻识别，请先开启以下权限"
        } else {
            "半自动识屏请先开启以下权限"
        },
        dismissText = "暂不开启",
        confirmText = "确认并开启",
        confirmEnabled = ready,
        onConfirm = onConfirm,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 380.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items.forEach { item ->
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = Radius.xl,
                    insideMargin = PaddingValues(0.dp),
                    colors = CardDefaults.defaultColors(MaterialTheme.colorScheme.surfaceVariant),
                ) {
                    PermissionStatusRow(item) { runAction(item) }
                }
            }
        }
    }

    BatteryOptConfirmDialog(
        show = showBatteryConfirm,
        onConfirm = {
            showBatteryConfirm = false
            localKey++
        },
        onDismiss = { showBatteryConfirm = false },
    )
}
