package com.iji.app.ui.mine

import android.app.StatusBarManager
import android.content.ComponentName
import android.graphics.drawable.Icon
import android.os.Build
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.MaterialTheme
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
import androidx.core.content.ContextCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.iji.app.R
import com.iji.app.accessibility.AccessibilityShortcutHelper
import com.iji.app.accessibility.CapturePreferences
import com.iji.app.accessibility.PaymentAccessibilityStatus
import com.iji.app.shizuku.ScreenCaptureTileService
import com.iji.app.shizuku.ShizukuBridge
import com.iji.app.shizuku.ShizukuState
import com.iji.app.ui.components.IjiSettingSwitch
import com.iji.app.ui.components.IjiSettingValue
import com.iji.app.ui.components.IjiSettingsRow
import com.iji.app.ui.components.LocalSnackbarController
import com.iji.app.ui.theme.Radius
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.SmallTitle

/** 识屏的两个触发入口：音量键绑定系统快捷键，磁贴是点击行 */
@Composable
internal fun ScreenshotTriggerChips() {
    val context = LocalContext.current
    val snackbar = LocalSnackbarController.current
    val scope = rememberCoroutineScope()

    var refreshKey by remember { mutableIntStateOf(0) }
    var volumeKey by remember { mutableStateOf(CapturePreferences.volumeKeyEnabled(context)) }
    var updatingShortcut by remember { mutableStateOf(false) }
    val shizukuReady = remember(refreshKey) { ShizukuBridge.state(context) == ShizukuState.READY }
    val shortcutBound = remember(refreshKey) { PaymentAccessibilityStatus.isVolumeShortcutBound(context) }
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) refreshKey++
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    fun addTile() {
        // requestAddTileService 为 13+ API，低版本如实引导手动编辑
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.TIRAMISU) {
            snackbar.show("系统不支持一键添加（需 Android 13+），请下拉控制中心 → 编辑磁贴手动加入「识屏记账」")
            return
        }
        val manager = context.getSystemService(StatusBarManager::class.java)
        manager.requestAddTileService(
            ComponentName(context, ScreenCaptureTileService::class.java),
            "识屏记账",
            Icon.createWithResource(context, R.drawable.ic_tile_scan),
            ContextCompat.getMainExecutor(context),
        ) { result ->
            val added = result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ADDED ||
                result == StatusBarManager.TILE_ADD_REQUEST_RESULT_TILE_ALREADY_ADDED
            if (!added) snackbar.show("未添加；可下拉控制中心 → 编辑磁贴，手动加入「识屏记账」")
        }
    }

    /** 开关同时维护系统快捷键绑定；关闭时恢复绑定前的 TalkBack 等目标 */
    fun setVolumeKey(on: Boolean) {
        if (updatingShortcut) return
        volumeKey = on
        CapturePreferences.setVolumeKeyEnabled(context, on)
        if (!on) {
            if (shizukuReady && shortcutBound) {
                scope.launch {
                    updatingShortcut = true
                    val ok = AccessibilityShortcutHelper.unbindShortcut(context)
                    refreshKey++
                    updatingShortcut = false
                    if (!ok) snackbar.show("已关闭；请在系统「无障碍」里恢复原快捷键")
                }
            } else if (shortcutBound) {
                PaymentAccessibilityStatus.openShortcutSettings(context)
                snackbar.show("已关闭；请在系统「无障碍」里恢复原快捷键")
            }
            return
        }
        if (shizukuReady) {
            scope.launch {
                updatingShortcut = true
                val ok = AccessibilityShortcutHelper.bindShortcut(context)
                refreshKey++
                updatingShortcut = false
                if (!ok) {
                    snackbar.show("未能自动绑定，请在系统「无障碍」里选择「音量键识屏」")
                    PaymentAccessibilityStatus.openShortcutSettings(context)
                }
            }
        } else if (!shortcutBound) {
            if (PaymentAccessibilityStatus.openShortcutSettings(context)) {
                snackbar.show("请把系统音量键快捷键设为「音量键识屏」")
            } else {
                snackbar.show("无法打开系统无障碍设置")
            }
        }
    }

    Column {
        SmallTitle(text = "快捷设置", insideMargin = PaddingValues(bottom = 10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TriggerCard {
                IjiSettingsRow(
                    title = "音量键快捷触发",
                    subtitle = when {
                        updatingShortcut -> "正在更新系统快捷键…"
                        volumeKey && shortcutBound -> "同时按住音量加减约 3 秒触发识屏"
                        volumeKey -> "待绑定系统音量键快捷键"
                        else -> "同时按住音量加减约 3 秒触发识屏"
                    },
                ) {
                    IjiSettingSwitch(checked = volumeKey, onCheckedChange = { setVolumeKey(it) })
                }
            }
            TriggerCard {
                IjiSettingsRow(
                    title = "控制中心磁贴",
                    subtitle = "添加后下拉控制中心点一下，后台截图识别并上岛",
                    onClick = ::addTile,
                ) { IjiSettingValue() }
            }
        }
    }
}

@Composable
private fun TriggerCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = Radius.xxl,
        insideMargin = PaddingValues(0.dp),
        colors = CardDefaults.defaultColors(MaterialTheme.colorScheme.surface),
    ) { content() }
}
