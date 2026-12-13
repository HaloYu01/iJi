package com.iji.app.ui.mine

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.iji.app.MainViewModel
import com.iji.app.backup.AutoBackupScheduler
import com.iji.app.backup.CloudBackupManager
import com.iji.app.data.repository.SettingsRepository
import com.iji.app.ui.components.IjiDialog
import com.iji.app.ui.components.IjiSettingSwitch
import com.iji.app.ui.components.glassBackdropRecord
import com.iji.app.ui.components.rememberGlassBackdrop
import com.iji.app.ui.components.IjiSettingValue
import com.iji.app.ui.components.IjiSettingsRow
import com.iji.app.ui.components.IjiSettingsSection
import com.iji.app.ui.components.LocalSnackbarController
import com.iji.app.ui.components.WheelOptionDialog
import com.iji.app.ui.components.ijiTopBarContentPadding
import com.iji.app.ui.components.ijiPageBottomPadding
import com.iji.app.ui.components.topbar.LiquidTopBarButton
import com.iji.app.ui.components.topbar.LiquidTopBarButtonSize
import com.iji.app.ui.theme.AppleRed
import com.iji.app.ui.theme.IncomeGreen
import com.iji.app.ui.theme.LocalDimens
import com.iji.app.ui.theme.MiuixPrimary
import com.iji.app.ui.theme.Radius
import com.iji.app.ui.theme.TextSecondary
import com.iji.app.ui.util.sharedMainViewModel
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Ok
import top.yukonga.miuix.kmp.icon.extended.Play
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/**
 * WebDAV 云同步页（对齐 NexioSchedule WebDavSettingsScreen，2026-12-01 重构）。
 *
 * 本页只管服务器配置与状态：备份、上传与恢复都在「备份与同步」页完成。
 * - 配置即保存（参考项目同款，改动立即生效，无需「保存」按钮）；
 * - 顶栏「测试连接」真实发一次 PROPFIND，结果就地显示（错误红字）；
 * - 底部「立即恢复」取云端最新一份，先解析预览再确认还原；
 * - 远端备份清单不再重复列出：它与本机备份合并展示在「备份与同步」页的备份历史里。
 */
@Composable
fun CloudBackupScreen(
    onBack: () -> Unit,
    viewModel: MainViewModel = sharedMainViewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbarController.current

    // ── 服务器配置（表单即事实源，改动自动保存） ──
    var url by remember { mutableStateOf("") }
    var dir by remember { mutableStateOf("") }
    var user by remember { mutableStateOf("") }
    var pass by remember { mutableStateOf("") }
    var legacyType by remember { mutableStateOf(CloudBackupManager.TYPE_JIANGUO) }
    var initialized by remember { mutableStateOf(false) }

    // ── 状态信息 ──
    var statusText by remember { mutableStateOf("") }
    var statusIsError by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var connected by remember { mutableStateOf(false) }
    var lastUploadAt by remember { mutableStateOf(0L) }

    // ── 立即恢复 ──
    var loadingCloud by remember { mutableStateOf(false) }
    var restoring by remember { mutableStateOf(false) }
    var pendingRestore by remember { mutableStateOf<PendingImport?>(null) }

    // ── 自动备份 ──
    var autoOn by remember { mutableStateOf(AutoBackupScheduler.isEnabled(context)) }
    var hour by remember { mutableIntStateOf(AutoBackupScheduler.hour(context)) }
    var showHourPicker by remember { mutableStateOf(false) }

    var showClearConfirm by remember { mutableStateOf(false) }

    val configReady = url.isNotBlank() && user.isNotBlank() && pass.isNotBlank()

    LaunchedEffect(Unit) {
        val cfg = withContext(Dispatchers.IO) { CloudBackupManager.load(context) }
        legacyType = cfg.type
        url = cfg.url
        dir = cfg.dir
        user = cfg.user
        pass = cfg.pass
        lastUploadAt = CloudBackupManager.lastUploadAt(context)
        initialized = true
    }

    // 配置即保存：与参考项目一致，输入即生效（initialized 防止首帧空表单覆盖已有配置）
    LaunchedEffect(initialized, url, dir, user, pass) {
        if (initialized) {
            CloudBackupManager.save(
                context,
                CloudBackupManager.Config(type = legacyType, url = url, user = user, pass = pass, dir = dir),
            )
        }
    }

    fun testConnection() {
        if (testing) return
        testing = true
        statusText = ""
        connected = false
        scope.launch {
            CloudBackupManager.save(
                context,
                CloudBackupManager.Config(type = legacyType, url = url, user = user, pass = pass, dir = dir),
            )
            CloudBackupManager.testConnection(context)
                .onSuccess {
                    statusText = it
                    statusIsError = false
                    connected = true
                }
                .onFailure {
                    statusText = it.message ?: "连接失败"
                    statusIsError = true
                    connected = false
                }
            testing = false
        }
    }

    /** 取云端最新一份，先下载解析出预览，确认后才真正还原 */
    fun restoreLatest() {
        if (loadingCloud || restoring || !configReady) return
        loadingCloud = true
        statusText = ""
        statusIsError = false
        scope.launch {
            val backups = CloudBackupManager.listRemote(context).getOrNull()
            if (backups == null) {
                loadingCloud = false
                statusText = "读取云端备份失败"
                statusIsError = true
                snackbar.show("读取云端备份失败：请检查网络与服务器配置")
                return@launch
            }
            val latest = backups.maxByOrNull { cloudStampOf(it.name) }
            if (latest == null) {
                loadingCloud = false
                snackbar.show("云端没有备份文件")
                return@launch
            }
            val parsed = withContext(Dispatchers.IO) {
                runCatching {
                    val snapshot = CloudBackupManager.downloadSnapshot(context, latest).getOrThrow()
                    describeImport(snapshot)
                }
            }
            loadingCloud = false
            parsed.fold(
                onSuccess = { pendingRestore = it.copy(source = latest.name) },
                onFailure = { snackbar.show("无法识别备份文件：${it.message ?: "格式错误"}") },
            )
        }
    }

    fun confirmRestore() {
        val item = pendingRestore ?: return
        pendingRestore = null
        restoring = true
        scope.launch {
            val summary = executeRestoreImport(context, viewModel, item)
            restoring = false
            lastUploadAt = CloudBackupManager.lastUploadAt(context)
            statusText = summary
            statusIsError = false
            snackbar.show(summary)
        }
    }

    MineSubPage(
        title = "WebDAV 云同步",
        onBack = onBack,
        // Nexio 同款顶栏图标：未连接 = 播放三角（发起测试），已连接 = 绿色对勾；测试中转圈禁点
        endAction = { backdropAlpha, shadowAlpha ->
            if (testing) {
                Box(
                    modifier = Modifier.size(LiquidTopBarButtonSize),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(20.dp),
                        color = MiuixPrimary,
                        strokeWidth = 2.dp,
                    )
                }
            } else {
                LiquidTopBarButton(
                    onClick = { testConnection() },
                    icon = if (connected) MiuixIcons.Ok else MiuixIcons.Play,
                    contentDescription = if (connected) "已连接" else "测试连接",
                    backdrop = LocalSubPageTopBarBackdrop.current,
                    backdropAlpha = backdropAlpha,
                    shadowAlpha = shadowAlpha,
                    iconTint = if (connected) IncomeGreen else Color.Unspecified,
                )
            }
        },
    ) {
        // 悬浮按钮钉在底部、列表铺满整页：列表底部留出按钮高度，滚到底也不会被按钮盖住；
        // 玻璃采样只录内容列（不含按钮），按钮在页面里随转场滑入滑出
        val contentGlass = rememberGlassBackdrop()
        Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .glassBackdropRecord(contentGlass),
            contentPadding = PaddingValues(
                start = LocalDimens.current.screenPadding,
                end = LocalDimens.current.screenPadding,
                top = ijiTopBarContentPadding(),
                bottom = ijiPageBottomPadding(88.dp),
            ),
            verticalArrangement = Arrangement.spacedBy(LocalDimens.current.cardGap),
        ) {
            item { Spacer(Modifier.height(8.dp)) }

            // ── 服务器配置 ──
            item(key = "config") {
                IjiSettingsSection(title = "服务器配置") {
                    WebDavInputRow(
                        label = "服务器地址",
                        value = url,
                        onValueChange = { url = it },
                        hint = CloudBackupManager.JIANGUO_URL,
                    )
                    WebDavInputRow(
                        label = "备份路径",
                        value = dir,
                        onValueChange = { dir = it },
                        hint = "留空=根目录",
                    )
                    WebDavInputRow(
                        label = "用户名",
                        value = user,
                        onValueChange = { user = it },
                        hint = "必填",
                    )
                    WebDavInputRow(
                        label = "应用密码",
                        value = pass,
                        onValueChange = { pass = it },
                        hint = "必填",
                        masked = true,
                    )
                }
            }

            // ── 状态信息 ──
            item(key = "status") {
                SurfaceCard {
                    Text(
                        text = if (!configReady) "请先配置服务器信息" else statusText.ifBlank { "暂无操作记录" },
                        style = MaterialTheme.typography.bodyMedium,
                        color = if (statusIsError && statusText.isNotBlank()) AppleRed else TextSecondary,
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = if (!configReady) {
                            "配置后即可使用云同步功能"
                        } else {
                            lastSyncText(lastUploadAt).ifBlank { "从未操作" }
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                    if (configReady) {
                        Spacer(Modifier.height(8.dp))
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clip(RoundedCornerShape(Radius.lg))
                                .clickable { showClearConfirm = true }
                                .padding(vertical = 8.dp),
                        ) {
                            Text(
                                "清除网盘配置",
                                style = MaterialTheme.typography.bodyMedium,
                                color = AppleRed,
                            )
                        }
                    }
                }
            }

            // ── 自动备份（每日本机加密备份 + 上传，iji 特有） ──
            item(key = "auto") {
                IjiSettingsSection(title = "自动备份") {
                    IjiSettingsRow(
                        title = "每天自动上传",
                        subtitle = when {
                            !configReady -> "先配置网盘，开启后才会生效"
                            autoOn -> "每天 ${hour.toString().padStart(2, '0')}:00 上传（本机同时留一份）"
                            else -> "关闭后只能手动备份"
                        },
                    ) {
                        IjiSettingSwitch(
                            checked = autoOn && configReady,
                            onCheckedChange = { on ->
                                if (configReady) {
                                    autoOn = on
                                    SettingsRepository.setBoolean(context, AutoBackupScheduler.KEY_ENABLED, on)
                                    AutoBackupScheduler.sync(context)
                                }
                            },
                        )
                    }
                    if (configReady) {
                        IjiSettingsRow(
                            title = "备份时间",
                            onClick = { showHourPicker = true },
                        ) { IjiSettingValue("${hour.toString().padStart(2, '0')}:00") }
                    }
                }
            }

            // ── 使用提示 ──
            item(key = "tips") {
                InfoCard(
                    title = "关联坚果云步骤：",
                    detail = "① 注册并登录坚果云\n② 前往「账户信息 → 安全选项」添加应用密码\n③ 将应用密码填入上方「应用密码」，地址保持默认",
                )
            }

            // ── 备份与恢复说明 ──
            item(key = "notes") {
                InfoCard(
                    title = "备份与恢复说明",
                    detail = "本页只配置服务器。备份、上传与恢复都在「备份与同步」页完成，在那里可以选择备份到本机、云端或两者。" +
                        "备份先在本机加密再上传，网盘上只保存密文；上传成功后每类备份保留最近 ${CloudBackupManager.KEEP_COUNT} 份，更旧的自动删除。",
                )
            }
        }

        val busy = when {
            restoring -> "恢复中…"
            loadingCloud -> "读取备份…"
            else -> null
        }
        BackupFloatingButton(
            text = busy ?: "立即恢复",
            enabled = configReady && !loadingCloud && !restoring && !testing,
            onClick = { restoreLatest() },
            backdrop = contentGlass.backdrop,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = LocalDimens.current.screenPadding)
                .navigationBarsPadding()
                .padding(bottom = 10.dp),
        )
        }
    }

    // ── 恢复确认：把"从哪来、包含什么、会怎么合并"讲清楚 ──
    val restoreItem = pendingRestore
    IjiDialog(
        show = restoreItem != null,
        onDismissRequest = { pendingRestore = null },
        title = "恢复备份",
        summary = restoreItem?.let {
            "「${it.source}」\n${it.detail}\n配置按「合并」还原（同名跳过，不覆盖本机数据）；流水一律追加，同一笔可能重复。"
        }.orEmpty(),
        confirmText = "确定恢复",
        onConfirm = {
            if (restoreItem != null) confirmRestore()
        },
    )

    // ── 清除配置：破坏性操作，先说清影响 ──
    IjiDialog(
        show = showClearConfirm,
        onDismissRequest = { showClearConfirm = false },
        title = "清除网盘配置",
        summary = "将删除服务器地址、账号与应用密码，并关闭自动备份；网盘上已上传的备份不受影响。",
        confirmText = "清除",
        confirmColor = AppleRed,
        onConfirm = {
            showClearConfirm = false
            CloudBackupManager.clear(context)
            url = CloudBackupManager.JIANGUO_URL
            dir = ""
            user = ""
            pass = ""
            connected = false
            statusText = ""
            statusIsError = false
            autoOn = false
            SettingsRepository.setBoolean(context, AutoBackupScheduler.KEY_ENABLED, false)
            AutoBackupScheduler.sync(context)
            snackbar.show("已清除网盘配置，自动备份已关闭")
        },
    )

    WheelOptionDialog(
        show = showHourPicker,
        options = (0..23).toList(),
        selected = hour,
        title = "每天几点自动备份",
        label = { "${it.toString().padStart(2, '0')}:00" },
        onDismissRequest = { showHourPicker = false },
        onConfirm = {
            hour = it
            showHourPicker = false
            SettingsRepository.setInt(context, AutoBackupScheduler.KEY_HOUR, it)
            if (autoOn) AutoBackupScheduler.schedule(context)
        },
    )
}

private fun lastSyncText(lastUploadAt: Long): String =
    if (lastUploadAt > 0L) {
        "上次操作：" + SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(lastUploadAt))
    } else {
        ""
    }

// ── 小组件 ──

@Composable
private fun SurfaceCard(content: @Composable () -> Unit) {
    top.yukonga.miuix.kmp.basic.Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = Radius.xxl,
        colors = top.yukonga.miuix.kmp.basic.CardDefaults.defaultColors(MaterialTheme.colorScheme.surface),
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) { content() }
    }
}

/** 说明类卡片（使用提示 / 备份与恢复说明） */
@Composable
private fun InfoCard(title: String, detail: String) {
    top.yukonga.miuix.kmp.basic.Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = Radius.xxl,
        colors = top.yukonga.miuix.kmp.basic.CardDefaults.defaultColors(MaterialTheme.colorScheme.surface),
    ) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(8.dp))
            Text(
                detail,
                style = MaterialTheme.typography.bodySmall.copy(lineHeight = 20.sp),
                color = TextSecondary,
            )
        }
    }
}

/**
 * 行内输入行：左标签、右输入框同一行（Nexio SettingInputRow 同款布局，密码输入过程中明文、
 * 停手 2 秒后回掩码）。
 */
@Composable
private fun WebDavInputRow(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    hint: String = "",
    masked: Boolean = false,
) {
    var typingVisible by remember { mutableStateOf(false) }
    var typingTick by remember { mutableIntStateOf(0) }
    var hadFocus by remember { mutableStateOf(false) }
    val windowFocused = LocalWindowInfo.current.isWindowFocused
    val visible = !masked || typingVisible

    LaunchedEffect(windowFocused) {
        if (!windowFocused) typingVisible = false
    }
    // 每次按键都重启计时，停手后回到掩码
    LaunchedEffect(typingTick) {
        if (typingVisible) {
            delay(TYPING_REVEAL_MS)
            typingVisible = false
        }
    }

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            modifier = Modifier.weight(1f),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface,
        )
        BasicTextField(
            value = value,
            onValueChange = {
                if (it.length <= 512 && '\n' !in it && '\r' !in it) {
                    onValueChange(it)
                    if (masked) {
                        typingVisible = true
                        typingTick++
                    }
                }
            },
            modifier = Modifier
                .fillMaxWidth(0.65f)
                .onFocusChanged {
                    if (hadFocus && !it.isFocused) typingVisible = false
                    hadFocus = it.isFocused
                },
            singleLine = true,
            textStyle = TextStyle(
                fontSize = MaterialTheme.typography.bodyLarge.fontSize,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.End,
            ),
            cursorBrush = SolidColor(MiuixPrimary),
            visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(
                keyboardType = if (masked) KeyboardType.Password else KeyboardType.Uri,
                autoCorrectEnabled = false,
            ),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterEnd) {
                    if (value.isEmpty()) {
                        Text(
                            hint,
                            style = MaterialTheme.typography.bodyLarge,
                            color = TextSecondary,
                            textAlign = TextAlign.End,
                        )
                    }
                    inner()
                }
            },
        )
    }
}

/** 输入过程中明文保持时长：够看清刚敲进去的几位，又不至于长时间暴露。 */
private const val TYPING_REVEAL_MS = 2_000L
