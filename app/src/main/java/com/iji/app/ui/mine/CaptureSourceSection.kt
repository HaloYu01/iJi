package com.iji.app.ui.mine

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.iji.app.accessibility.CapturePreferences
import com.iji.app.accessibility.PaymentAccessibilityStatus
import com.iji.app.shizuku.ShizukuState
import com.iji.app.ui.components.IjiSettingsDivider
import com.iji.app.ui.components.IjiSettingsDropdownRow
import com.iji.app.ui.components.IjiTextAction
import com.iji.app.ui.components.LocalSnackbarController
import com.iji.app.ui.theme.MiuixPrimary
import com.iji.app.ui.theme.Radius
import com.iji.app.ui.theme.TextSecondary
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults

/**
 * 「截屏来源」三选一 + 两条来源现状。
 *
 * 识屏能不能用由这里决定，所以「可识屏 / 未就绪 / 已关闭」挂在来源行尾；
 * 状态行只在真的靠这一路截屏时才给修复动作，备选那条不打扰。
 */
@Composable
fun CaptureSourceSection(
    mode: String,
    onModeChange: (String) -> Unit,
    masterEnabled: Boolean,
    shizukuState: ShizukuState,
    shizukuReady: Boolean,
    a11yStage: A11yStage,
    onEnableA11y: () -> Unit,
) {
    val context = LocalContext.current
    val snackbar = LocalSnackbarController.current
    val scope = rememberCoroutineScope()
    val a11yConnected = a11yStage == A11yStage.READY
    val effective = CapturePreferences.resolveMode(mode, shizukuReady, a11yConnected)
    val shizuku = shizukuHint(shizukuState)
    // 选择「自动」且另一条路已经可用时，这一路只是备选，不该出现修复提示
    val shizukuNeeded = mode == CapturePreferences.MODE_SHIZUKU ||
        (mode == CapturePreferences.MODE_AUTO && !a11yConnected)
    val a11yNeeded = mode == CapturePreferences.MODE_A11Y ||
        (mode == CapturePreferences.MODE_AUTO && !shizukuReady)
    val usable = masterEnabled && effective != null
    val stateLabel = when {
        !masterEnabled -> "已关闭"
        effective == null -> "未就绪"
        else -> "可识屏"
    }

    // 卡内第一行的标题就是「截屏来源」，外面不再套分组小标题，避免同一件事写两遍
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = Radius.xxl,
        insideMargin = PaddingValues(0.dp),
        colors = CardDefaults.defaultColors(MaterialTheme.colorScheme.surface),
    ) {
        Column {
            IjiSettingsDropdownRow(
                title = "截屏来源",
                options = CAPTURE_MODE_VALUES,
                selected = mode,
                onSelect = onModeChange,
                label = ::captureModeLabel,
                // 紧跟标题，不额外占一行；右下角仍留给下拉取值
                titleSuffix = { ReadinessChip(usable = usable, label = stateLabel) },
                subtitle = when {
                    effective == CapturePreferences.MODE_SHIZUKU -> "优先 Shizuku；当前用 Shizuku"
                    effective == CapturePreferences.MODE_A11Y -> "优先 Shizuku；当前用无障碍"
                    mode == CapturePreferences.MODE_SHIZUKU -> "指定了 Shizuku，但它还没授权"
                    else -> "优先 Shizuku，两者都不可用时不能截屏"
                },
            )
            IjiSettingsDivider()
            SourceStatusRow(
                ready = shizukuReady,
                title = "Shizuku",
                status = shizuku.status,
                action = if (shizukuNeeded) shizuku.action else null,
                onAction = {
                    shizukuAction(context, shizukuState) { message -> snackbar.show(message) }
                },
            )
            IjiSettingsDivider()
            SourceStatusRow(
                ready = a11yConnected,
                title = "无障碍服务",
                status = when (a11yStage) {
                    A11yStage.OFF -> "未开启"
                    A11yStage.NOT_CONNECTED -> "开关已开，服务没连上"
                    A11yStage.READY -> "已连接"
                },
                action = when {
                    !a11yNeeded || a11yConnected -> null
                    a11yStage == A11yStage.OFF -> "去开启"
                    // 开关已开却没连上时只剩「去设置里重挂」一条路
                    else -> "打开设置"
                },
                onAction = {
                    if (a11yStage == A11yStage.NOT_CONNECTED) {
                        // 不能走 toggle：已开启状态下它会把开关关掉，问题反而更远
                        scope.launch {
                            if (!PaymentAccessibilityStatus.openSettings(context)) {
                                snackbar.show("无法打开无障碍设置，请手动前往")
                            }
                        }
                    } else {
                        onEnableA11y()
                    }
                },
            )
        }
    }
}

/** 行尾可用状态：圆点 + 短词 */
@Composable
private fun ReadinessChip(usable: Boolean, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        StatusDot(active = usable, size = 6.dp)
        Spacer(Modifier.width(5.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodySmall,
            color = if (usable) MiuixPrimary else TextSecondary,
        )
    }
}

@Composable
private fun StatusDot(active: Boolean, size: Dp) {
    Box(
        Modifier
            .size(size)
            .clip(CircleShape)
            .background(if (active) MiuixPrimary else TextSecondary.copy(alpha = 0.35f)),
    )
}

/** 8dp 状态点 + 两行文字 + 可选动作；卡内不画分隔线（靠留白分层） */
@Composable
private fun SourceStatusRow(
    ready: Boolean,
    title: String,
    status: String,
    action: String?,
    onAction: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        StatusDot(active = ready, size = 8.dp)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium)
            Text(
                status,
                style = MaterialTheme.typography.bodySmall,
                color = if (ready) MiuixPrimary else TextSecondary,
            )
        }
        if (action != null) {
            IjiTextAction(
                text = action,
                color = TextSecondary,
                compact = true,
                onClick = onAction,
            )
        }
    }
}
