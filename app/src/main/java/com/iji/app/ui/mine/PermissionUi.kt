package com.iji.app.ui.mine

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iji.app.ui.components.IjiDialog
import com.iji.app.ui.components.IjiSettingsDivider
import com.iji.app.ui.components.IjiSettingsSection
import com.iji.app.ui.theme.IncomeGreen
import com.iji.app.ui.theme.MiuixPrimary
import com.iji.app.ui.theme.Radius
import com.iji.app.ui.theme.TextSecondary
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.basic.Check
import top.yukonga.miuix.kmp.icon.extended.Alarm
import top.yukonga.miuix.kmp.icon.extended.Background
import top.yukonga.miuix.kmp.icon.extended.ChevronForward
import top.yukonga.miuix.kmp.icon.extended.Contacts
import top.yukonga.miuix.kmp.icon.extended.Lock
import top.yukonga.miuix.kmp.icon.extended.Notes
import top.yukonga.miuix.kmp.icon.extended.ScreenCapture
import top.yukonga.miuix.kmp.icon.extended.Settings
import top.yukonga.miuix.kmp.icon.extended.Stopwatch
import top.yukonga.miuix.kmp.icon.extended.Tune

/**
 * 「权限检验」与「权限与运行保障」共用的视觉语言。
 *
 * 统一前有两套权限页，行样式必然漂移（间距 16 vs 12、有图标 vs 无图标、橙 vs 红）。
 * 这里只定义「长什么样」，检测口径在 [detectPermissions]，页面只决定分组与文案。
 *
 * 规范：
 * - 分组标题走 IjiSettingsSection（SmallTitle + 20dp 连续圆角卡），组间 12dp；
 * - 行内 20dp / 14dp，左侧 36dp 圆底图标，右侧最多一个状态词 + 一个 14dp 图标；
 * - 三态色：就绪 IncomeGreen、需处理 error、无法检测 TextSecondary；
 * - 修复动作一律行内文字（主色），整行可点，不做胶囊按钮。
 */

/** 两种模式都离不开的三项：缺一项就不会自动识别 */
internal val PermissionRequiredKeys = listOf(KEY_ACCESSIBILITY, KEY_NOTIFICATION, KEY_OVERLAY)

/** 只影响「被杀后还能不能自己回来」，不算必需权限 */
internal val PermissionBackgroundKeys = listOf(
    KEY_AUTOSTART,
    KEY_MIUI_POWER,
    KEY_BATTERY,
    KEY_BACKGROUND,
)

/** 可选增强：没装不算故障 */
internal val PermissionOptionalKeys = listOf(KEY_SHIZUKU)

/** 短标题：CheckItem.title 带「（自动记账）」这类括号，行内读起来啰嗦 */
internal fun permissionTitle(key: String): String = when (key) {
    KEY_ACCESSIBILITY -> "无障碍权限"
    KEY_NOTIFICATION -> "通知权限"
    KEY_OVERLAY -> "悬浮窗权限"
    KEY_AUTOSTART -> "自启动与后台运行"
    KEY_MIUI_POWER -> "省电策略（HyperOS）"
    KEY_BATTERY -> "忽略电池优化"
    KEY_BACKGROUND -> "后台运行限制"
    KEY_SHIZUKU -> "Shizuku（可选增强）"
    KEY_CAPTURE_SOURCE -> "截屏授权"
    else -> key
}

internal fun permissionIcon(key: String): ImageVector = when (key) {
    KEY_ACCESSIBILITY -> MiuixIcons.Contacts
    KEY_NOTIFICATION -> MiuixIcons.Alarm
    KEY_OVERLAY -> MiuixIcons.Notes
    KEY_AUTOSTART -> MiuixIcons.Background
    KEY_MIUI_POWER -> MiuixIcons.Tune
    KEY_BATTERY -> MiuixIcons.Stopwatch
    KEY_BACKGROUND -> MiuixIcons.Settings
    KEY_SHIZUKU -> MiuixIcons.ScreenCapture
    else -> MiuixIcons.Lock
}

/**
 * 汇总卡：一句话结论 + 一行说明，整卡可点直达第一个需处理项。
 *
 * 不用「N / M 项就绪」的分数：SKIP 项（未装 Shizuku、读不到自启动）不该被算进分母。
 */
@Composable
internal fun PermissionSummaryCard(
    title: String,
    subtitle: String,
    ok: Boolean,
    onAction: (() -> Unit)? = null,
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = onAction != null) { onAction?.invoke() },
        cornerRadius = Radius.xxl,
        colors = CardDefaults.defaultColors(MaterialTheme.colorScheme.surface),
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    title,
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = if (ok) IncomeGreen else MaterialTheme.colorScheme.error,
                )
                Spacer(Modifier.height(4.dp))
                Text(subtitle, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
            if (onAction != null) {
                Spacer(Modifier.width(8.dp))
                Icon(
                    MiuixIcons.ChevronForward,
                    contentDescription = null,
                    tint = TextSecondary,
                    modifier = Modifier.size(16.dp),
                )
            }
        }
    }
}

/** 一项运行前提：图标 + 名称/现状 + 右侧状态；只有 [CheckItem.actionLabel] 存在时整行可点 */
@Composable
internal fun PermissionStatusRow(
    item: CheckItem,
    onAction: (() -> Unit)? = null,
) {
    val action = item.actionLabel
    val clickable = onAction != null && action != null
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = clickable) { onAction?.invoke() }
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(36.dp)
                .clip(CircleShape)
                .background(MiuixPrimary.copy(alpha = 0.08f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                permissionIcon(item.key),
                contentDescription = null,
                tint = MiuixPrimary,
                modifier = Modifier.size(20.dp),
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(permissionTitle(item.key), style = MaterialTheme.typography.bodyLarge)
            Spacer(Modifier.height(2.dp))
            Text(
                item.detail,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Spacer(Modifier.width(10.dp))
        when {
            item.status == CheckStatus.OK -> {
                Icon(
                    MiuixIcons.Basic.Check,
                    contentDescription = null,
                    tint = IncomeGreen,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    item.okLabel ?: "已就绪",
                    style = MaterialTheme.typography.bodySmall,
                    color = IncomeGreen,
                )
            }

            action != null -> {
                Text(action, style = MaterialTheme.typography.bodySmall, color = MiuixPrimary)
                Spacer(Modifier.width(2.dp))
                Icon(
                    MiuixIcons.ChevronForward,
                    contentDescription = null,
                    tint = MiuixPrimary,
                    modifier = Modifier.size(14.dp),
                )
            }

            else -> Text(
                "无法检测",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
        }
    }
}

/** 成组渲染（必需权限 / 后台运行保障 / 可选增强），空组不出现 */
@Composable
internal fun PermissionSection(
    title: String,
    items: List<CheckItem>,
    onAction: (CheckItem) -> Unit,
) {
    if (items.isEmpty()) return
    IjiSettingsSection(title) {
        items.forEachIndexed { index, item ->
            PermissionStatusRow(item) { onAction(item) }
            if (index < items.lastIndex) IjiSettingsDivider()
        }
    }
}

/**
 * 省电策略人工确认弹窗：PowerKeeper 档位没有读取接口，跳转设置页后只能由用户口头确认。
 * 「已完成」写入确认状态；「还没设置」只关闭弹窗，状态行保持未确认，下次可再来。
 */
@Composable
internal fun MiuiPowerConfirmDialog(
    show: Boolean,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    IjiDialog(
        show = show,
        onDismissRequest = onDismiss,
        title = "确认省电策略",
        summary = "是否已将本应用的省电策略设为「无限制」？" +
            "设置后 HyperOS 不会限制本应用后台运行。",
        dismissText = "还没设置",
        confirmText = "已完成",
        onConfirm = onConfirm,
    )
}
