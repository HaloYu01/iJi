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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import com.iji.app.R
import com.iji.app.accessibility.CapturePreferences
import com.iji.app.shizuku.ScreenCaptureTileService
import com.iji.app.ui.components.IjiSettingSwitch
import com.iji.app.ui.components.IjiSettingValue
import com.iji.app.ui.components.IjiSettingsRow
import com.iji.app.ui.components.LocalSnackbarController
import com.iji.app.ui.theme.Radius
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.SmallTitle

/** 识屏的两个触发入口：音量键是开关行（服务内检测双音量键组合），磁贴是点击行 */
@Composable
internal fun ScreenshotTriggerChips() {
    val context = LocalContext.current
    val snackbar = LocalSnackbarController.current

    var volumeKey by remember { mutableStateOf(CapturePreferences.volumeKeyEnabled(context)) }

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

    // 音量键触发在服务内检测组合，开关只控制偏好本身；无障碍未连接时按住音量键不会有反应
    fun setVolumeKey(on: Boolean) {
        volumeKey = on
        CapturePreferences.setVolumeKeyEnabled(context, on)
    }

    Column {
        SmallTitle(text = "快捷设置", insideMargin = PaddingValues(bottom = 10.dp))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            TriggerCard {
                IjiSettingsRow(
                    title = "音量键快捷触发",
                    subtitle = "开启后同时按住音量加减约 2 秒触发识屏，需无障碍服务保持连接",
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
