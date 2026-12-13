package com.iji.app.ui.mine

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.iji.app.accessibility.AutoBookkeepingPrefs
import com.iji.app.accessibility.CapturePreferences
import com.iji.app.ui.components.IjiSettingSwitch
import com.iji.app.ui.components.IjiSettingsDivider
import com.iji.app.ui.components.IjiSettingsDropdownRow
import com.iji.app.ui.components.IjiSettingsRow
import com.iji.app.ui.components.IjiSettingsSection
import com.iji.app.ui.components.LocalSnackbarController
import com.iji.app.ui.components.ijiTopBarContentPadding
import com.iji.app.ui.components.ijiPageBottomPadding
import com.iji.app.ui.overlay.BillOverlay
import com.iji.app.ui.theme.LocalDimens
import com.iji.app.ui.theme.TextSecondary
import com.iji.app.ui.util.sharedMainViewModel

private val STYLE_VALUES = listOf(
    CapturePreferences.OVERLAY_DETAILED,
    CapturePreferences.OVERLAY_COMPACT,
    CapturePreferences.OVERLAY_ISLAND,
)

private fun styleLabel(value: String) = when (value) {
    CapturePreferences.OVERLAY_DETAILED -> "详细"
    CapturePreferences.OVERLAY_COMPACT -> "简洁"
    else -> "通知"
}

private fun styleDescription(value: String) = when (value) {
    CapturePreferences.OVERLAY_DETAILED -> "详细卡片：字段都能改"
    CapturePreferences.OVERLAY_COMPACT -> "简洁卡片：只读，可补备注"
    else -> "不弹卡片，走通知提醒（是否超级岛由「小米超级岛」总开关决定）"
}

/**
 * 「弹窗与落账」子页：识别结果怎么呈现、记到哪个账本。
 *
 * 全自动与半自动产出的都是同一种账单，因此两套入口共用这一页；
 * 页内不做模式判断，避免同一项设置出现两套口径。
 */
@Composable
fun AutoSettleScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val snackbar = LocalSnackbarController.current
    val mainVm = sharedMainViewModel()

    // 本页只改「当前方式」的那一套：全自动与半自动各存各的，切模式互不影响
    val auto = CapturePreferences.workflow(context) == CapturePreferences.WORKFLOW_AUTO
    var overlayConfirm by remember {
        mutableStateOf(CapturePreferences.overlayConfirmEnabled(context, auto))
    }
    var style by remember { mutableStateOf(CapturePreferences.overlayStyle(context, auto)) }
    var ledger by remember { mutableStateOf(AutoBookkeepingPrefs.ledger(context, auto)) }
    var dedup by remember { mutableStateOf(AutoBookkeepingPrefs.dedupSeconds(context)) }
    var overlayGranted by remember { mutableStateOf(BillOverlay.canShow(context)) }
    val ledgerOptions = remember { listOf("") + mainVm.ledgers.toList() }

    // 悬浮窗权限只能在系统设置里改，回到本页时重查，避免开关与真实授权脱节
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                overlayGranted = BillOverlay.canShow(context)
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    MineSubPage(title = "弹窗与落账", onBack = onBack) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = LocalDimens.current.screenPadding)
                .padding(top = ijiTopBarContentPadding(), bottom = ijiPageBottomPadding(32.dp)),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                if (auto) "当前：全自动（只影响自动识别）" else "当前：半自动（只影响识屏）",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )

            IjiSettingsSection("结果呈现") {
                // 「弹不弹卡片」的总闸放在样式上方：关掉会把样式自动切到「通知」，
                // 与下面的样式下拉保持单一状态，不再出现两个互相打架的入口。
                IjiSettingsRow(
                    title = "悬浮窗确认",
                    subtitle = when {
                        !overlayGranted -> "未授予悬浮窗权限，开启会跳转系统设置"
                        overlayConfirm -> "识别结果浮窗确认后入账"
                        else -> "已关闭，改用通知 / 超级岛提醒"
                    },
                ) {
                    IjiSettingSwitch(overlayConfirm && overlayGranted) { on ->
                        if (on && !overlayGranted) {
                            if (!BillOverlay.openPermissionSettings(context)) {
                                snackbar.show("无法打开悬浮窗权限设置")
                            }
                            return@IjiSettingSwitch
                        }
                        overlayConfirm = on
                        CapturePreferences.setOverlayConfirmEnabled(context, auto, on)
                        val nextStyle = when {
                            !on -> CapturePreferences.OVERLAY_ISLAND
                            style == CapturePreferences.OVERLAY_ISLAND -> CapturePreferences.OVERLAY_COMPACT
                            else -> style
                        }
                        if (nextStyle != style) {
                            style = nextStyle
                            CapturePreferences.setOverlayStyle(context, auto, nextStyle)
                        }
                    }
                }
                IjiSettingsDivider()
                IjiSettingsDropdownRow(
                    title = "识别结果样式",
                    options = STYLE_VALUES,
                    selected = style,
                    onSelect = {
                        style = it
                        CapturePreferences.setOverlayStyle(context, auto, it)
                        // 反向联动：选「通知」等价于关掉悬浮窗确认，选卡片样式则打开
                        val confirm = it != CapturePreferences.OVERLAY_ISLAND
                        overlayConfirm = confirm
                        CapturePreferences.setOverlayConfirmEnabled(context, auto, confirm)
                    },
                    label = ::styleLabel,
                    subtitle = styleDescription(style),
                )
            }

            IjiSettingsSection("落账") {
                IjiSettingsDropdownRow(
                    title = "落账账本",
                    options = ledgerOptions,
                    selected = ledger,
                    onSelect = {
                        ledger = it
                        AutoBookkeepingPrefs.setLedger(context, auto, it)
                    },
                    label = { if (it.isBlank()) "跟随当前账本" else it },
                    subtitle = if (auto) "全自动识别的账单记到这本" else "识屏确认的账单记到这本",
                )
                IjiSettingsDivider()
                // 去重是落账环节的事，不再挂在通知记账卡里
                IjiSettingsDropdownRow(
                    title = "重复账单合并",
                    options = AutoBookkeepingPrefs.DEDUP_OPTIONS,
                    selected = dedup,
                    onSelect = {
                        dedup = it
                        AutoBookkeepingPrefs.setDedupSeconds(context, it)
                    },
                    label = { if (it == 0) "关闭" else "$it 秒" },
                    subtitle = if (dedup == 0) {
                        "已关闭，重复识别会各记一笔"
                    } else {
                        "同来源、同金额的账单，在窗口内只记一次"
                    },
                )
            }
        }
    }
}
