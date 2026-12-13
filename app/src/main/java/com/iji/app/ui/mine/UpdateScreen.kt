package com.iji.app.ui.mine

import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.iji.app.data.repository.SettingsRepository
import com.iji.app.ui.components.IjiPrimaryButton
import com.iji.app.ui.components.IjiSettingSwitch
import com.iji.app.ui.components.IjiSettingsRow
import com.iji.app.ui.components.IjiSettingValue
import com.iji.app.ui.components.IjiTextAction
import com.iji.app.ui.components.ijiTopBarContentPadding
import com.iji.app.ui.components.ijiPageBottomPadding
import com.iji.app.ui.theme.AppleRed
import com.iji.app.ui.theme.LocalDimens
import com.iji.app.ui.theme.MiuixPrimary
import com.iji.app.ui.theme.Radius
import com.iji.app.ui.theme.TextSecondary
import com.iji.app.update.UpdateChecker
import com.iji.app.update.UpdateFlow
import com.iji.app.update.UpdateInstaller
import com.iji.app.update.UpdateState
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.TextButton

/**
 * 「更新」子页（入口：设置页「关于」组的「更新」行）：手动检查从关于页弹窗迁到这里，
 * 状态 / 日志 / 下载 / 安装一页看完。
 *
 * 两条入口共用 [UpdateFlow] 进程级状态机：启动静默检查发现新版本仍由 AppRoot 的
 * [UpdateDialog] 弹窗告知；本页进入即检查一次（只有空闲态才发起，下载 / 安装中进来
 * 不打断、直接续显当前进度）。更新设置两个开关自关于页迁入，读键不变。
 *
 * 结构：版本状态卡（身份 + 随状态变化的结果区）→
 * 页面级独立主按钮（同一颗按钮随状态换文案：检查 → 下载 → 安装）→
 * 「更新设置」开关组 →「相关」更新日志入口。
 */
@Composable
fun UpdateScreen(
    onBack: () -> Unit,
    onNavigateChangelog: () -> Unit = {},
    onNavigateRoadmap: () -> Unit = {},
) {
    val context = LocalContext.current
    val state by UpdateFlow.state.collectAsState()

    // 进入即检查：入口语义就是「看有没有新版本」。Idle 是唯一「没结果也没任务」的态，
    // 只有它才发起；Downloading / Installing 的任务挂在进程级作用域上，不能被重新组合打断。
    LaunchedEffect(Unit) {
        if (UpdateFlow.state.value is UpdateState.Idle) UpdateFlow.check(context)
    }

    // 与 UpdateFlow.startupCheck 读同一组键，能开就要能关
    var autoCheckUpdate by remember {
        mutableStateOf(SettingsRepository.getBoolean(context, SettingsRepository.KEY_AUTO_CHECK_UPDATE, true))
    }
    var updateReminder by remember {
        mutableStateOf(SettingsRepository.getBoolean(context, SettingsRepository.KEY_UPDATE_REMINDER, true))
    }

    MineSubPage(title = "更新", onBack = onBack) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                top = ijiTopBarContentPadding(),
                start = LocalDimens.current.screenPadding,
                end = LocalDimens.current.screenPadding,
                bottom = ijiPageBottomPadding(32.dp),
            ),
            verticalArrangement = Arrangement.spacedBy(LocalDimens.current.cardGap),
        ) {
            item(key = "status") { UpdateStatusCard(state) }

            item(key = "action") { UpdateActionButton(state) }

            item(key = "settings") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = Radius.xxl,
                    colors = CardDefaults.defaultColors(MaterialTheme.colorScheme.surface),
                ) {
                    Column {
                        IjiSettingsRow("自动检查更新") {
                            IjiSettingSwitch(autoCheckUpdate) { on ->
                                autoCheckUpdate = on
                                SettingsRepository.setBoolean(context, SettingsRepository.KEY_AUTO_CHECK_UPDATE, on)
                            }
                        }
                        IjiSettingsRow("发现新版本时提醒") {
                            IjiSettingSwitch(updateReminder) { on ->
                                updateReminder = on
                                SettingsRepository.setBoolean(context, SettingsRepository.KEY_UPDATE_REMINDER, on)
                            }
                        }
                    }
                }
            }

            item(key = "related") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = Radius.xxl,
                    colors = CardDefaults.defaultColors(MaterialTheme.colorScheme.surface),
                ) {
                    Column {
                        IjiSettingsRow(
                            title = "更新日志",
                            onClick = onNavigateChangelog,
                            trailing = { IjiSettingValue(changelogData.firstOrNull()?.version) },
                        )
                    }
                }
            }

            item(key = "roadmap") {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    cornerRadius = Radius.xxl,
                    colors = CardDefaults.defaultColors(MaterialTheme.colorScheme.surface),
                ) {
                    Column {
                        IjiSettingsRow(
                            title = "排期与开发进度",
                            onClick = onNavigateRoadmap,
                            trailing = { IjiSettingValue() },
                        )
                    }
                }
            }
        }
    }
}

/**
 * 版本状态卡：应用身份（图标 / 名称 / 当前版本）+ 基础信息（包名 / 构建号 / 安装时间）
 * + 随 [UpdateState] 变化的结果区。检查结论、日志、进度、权限引导都渲染在卡内；
 * 主动作统一放在页面级按钮上，卡内只放「去系统设置开启」这类次级跳转。
 */
@Composable
private fun UpdateStatusCard(state: UpdateState) {
    val context = LocalContext.current
    val version = remember { UpdateFlow.currentVersion(context) }
    val appIcon = remember { appIconBitmap(context) }
    // 应用名与关于页同一取法：先资源标签，再非本地化标签，最后兜底
    val packageInfo = remember {
        runCatching { context.packageManager.getPackageInfo(context.packageName, 0) }.getOrNull()
    }
    val appName = packageInfo?.applicationInfo?.labelRes?.let { stringResource(it) }
        ?: context.applicationInfo?.nonLocalizedLabel?.toString()
        ?: "i记"
    // 卡片补充信息：只放用户用得上的——更新日志收录了几个版本、当前版本包含几项变更、
    // 当前版本是什么时候发布的（AboutData 约定 changelogData 第一条即当前版本，其 date 即更新时间）
    val currentItems = changelogData.firstOrNull()?.items?.size ?: 0
    val releasedAt = changelogData.firstOrNull()?.date

    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = Radius.xxl,
        colors = CardDefaults.defaultColors(MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 18.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (appIcon != null) {
                    Image(
                        bitmap = appIcon,
                        contentDescription = null,
                        modifier = Modifier
                            .size(44.dp)
                            .clip(RoundedCornerShape(Radius.lg)),
                    )
                    Spacer(Modifier.width(12.dp))
                }
                Column {
                    Text(
                        text = appName,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                    )
                    Spacer(Modifier.height(3.dp))
                    Text(
                        text = if (version.isBlank()) "版本未知" else "v$version",
                        fontSize = 12.sp,
                        color = TextSecondary,
                    )
                }
            }
            Spacer(Modifier.height(10.dp))
            UpdateCardInfoRow("更新日志", "${changelogData.size} 个版本")
            UpdateCardInfoRow("本版更新", "$currentItems 项变更")
            releasedAt?.let { UpdateCardInfoRow("更新时间", it) }
            Spacer(Modifier.height(14.dp))
            UpdateStatusBody(state)
        }
    }
}

/** 卡内信息行：标签在左、值右对齐，小号灰字 */
@Composable
private fun UpdateCardInfoRow(label: String, value: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            fontSize = 12.sp,
            color = TextSecondary,
        )
        Spacer(Modifier.weight(1f))
        Text(
            text = value,
            fontSize = 12.sp,
            color = TextSecondary,
            maxLines = 1,
            overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis,
        )
    }
}

/** 状态区：一个状态一块，文案口径与更新弹窗保持一致 */
@Composable
private fun UpdateStatusBody(state: UpdateState) {
    val context = LocalContext.current
    when (state) {
        // 进入页面立即转 Checking，本态只在任务被取消后短暂出现
        UpdateState.Idle -> Text(
            "点下方按钮检查新版本",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
        )

        UpdateState.Checking -> UpdateBusyLine("正在检查更新…")

        UpdateState.UpToDate -> Text(
            "已是最新版本",
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            color = MiuixPrimary,
        )

        is UpdateState.Failed -> Text(
            state.reason,
            style = MaterialTheme.typography.bodySmall,
            color = AppleRed,
        )

        is UpdateState.Available -> AvailableBody(state.info)

        is UpdateState.Downloading -> {
            UpdateProgressBar(state.progressOf())
            Spacer(Modifier.height(8.dp))
            UpdateStatusLine(
                buildString {
                    append("下载中 ")
                    if (state.total > 0) append("${(state.received * 100 / state.total).toInt()}%") else append("…")
                    append("  ")
                    append(formatSize(state.received))
                    if (state.total > 0) append(" / ${formatSize(state.total)}")
                },
            )
        }

        is UpdateState.Ready -> Text(
            "安装包已下载并通过校验，点下方「安装」交给系统安装器。",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
        )

        is UpdateState.NeedPermission -> Column {
            Text(
                "系统还没允许本应用「安装未知应用」，安装器会被直接拦下。" +
                    "开启后回来点下方「安装」即可，安装包已留在本机。",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
            Spacer(Modifier.height(10.dp))
            IjiTextAction(
                text = "去系统设置开启",
                onClick = { UpdateInstaller.openInstallPermission(context) },
                compact = true,
            )
        }

        is UpdateState.Installing -> UpdateBusyLine("正在安装应用，请稍候…")
    }
}

/** 有新版本：标题行（版本 + 大小）+ 可滚动的日志正文（远端可能返回整篇） */
@Composable
private fun AvailableBody(info: UpdateChecker.UpdateInfo) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            text = "发现新版本",
            fontSize = 17.sp,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = "v${info.version}${info.sizeSuffix}",
            fontSize = 14.sp,
            fontWeight = FontWeight.Medium,
            color = MiuixPrimary,
        )
    }
    if (info.notes.isNotBlank()) {
        Spacer(Modifier.height(10.dp))
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 220.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            Text(
                text = info.notes.take(UPDATE_NOTES_MAX_CHARS) +
                    if (info.notes.length > UPDATE_NOTES_MAX_CHARS) "\n…" else "",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurface,
            )
        }
    }
    if (!info.hasApk) {
        Spacer(Modifier.height(8.dp))
        UpdateStatusLine("该版本未提供安装包附件，暂无法直接下载")
    }
}

/** 等待类状态：小转圈 + 一句话，不画假进度 */
@Composable
private fun UpdateBusyLine(text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(
            modifier = Modifier.size(16.dp),
            strokeWidth = 2.dp,
            color = MiuixPrimary,
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
        )
    }
}

/**
 * 页面级独立更新按钮：主动作永远占同一位置、同一颗按钮换文案，
 * 「检查 → 下载 → 安装」全程不需要重新找按钮。
 * 文案与可用态取自当前状态；点击时重读 [UpdateFlow.state]，避免重组间隙点旧动作。
 */
@Composable
private fun UpdateActionButton(state: UpdateState) {
    val context = LocalContext.current
    if (state is UpdateState.Downloading) {
        // 取消是次要动作：中性灰的 TextButton，不与主色按钮争语义
        TextButton(
            text = "取消下载",
            onClick = { UpdateFlow.cancelActive() },
            cornerRadius = Radius.xxl,
            modifier = Modifier
                .fillMaxWidth()
                .height(50.dp),
        )
        return
    }
    val (text, enabled) = when (state) {
        UpdateState.Idle, UpdateState.UpToDate -> "检查更新" to true
        UpdateState.Checking -> "检查中…" to false
        is UpdateState.Failed -> "重试" to true
        is UpdateState.Available -> "立即下载" to state.info.hasApk
        is UpdateState.Ready, is UpdateState.NeedPermission -> "安装" to true
        is UpdateState.Installing -> "安装中…" to false
        is UpdateState.Downloading -> "取消下载" to true // 上方已分支，此处不可达
    }
    IjiPrimaryButton(
        text = text,
        onClick = {
            when (val s = UpdateFlow.state.value) {
                is UpdateState.Downloading -> UpdateFlow.cancelActive()
                is UpdateState.Available -> UpdateFlow.download(context, s.info)
                is UpdateState.Ready -> UpdateFlow.install(context, s.info, s.file)
                is UpdateState.NeedPermission -> UpdateFlow.install(context, s.info, s.file)
                else -> UpdateFlow.check(context)
            }
        },
        enabled = enabled,
        // 浅蓝减淡胶囊：主色 16% 染底 + 主色文字，替代原先的饱和深底白字；
        // 禁用态保持同底色，只把文字转灰（检查中 / 安装中是等待而非不可用）
        containerColor = MiuixPrimary.copy(alpha = 0.16f),
        cornerRadius = Radius.pill,
        contentColor = MiuixPrimary,
        disabledContentColor = TextSecondary,
        disabledContainerColor = MiuixPrimary.copy(alpha = 0.16f),
        modifier = Modifier
            .fillMaxWidth()
            .height(50.dp),
    )
}
