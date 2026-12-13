package com.iji.app.ui.mine

import android.content.Context
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInWindow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.iji.app.MainViewModel
import com.iji.app.backup.BackupManager
import com.iji.app.backup.CloudBackupManager
import com.iji.app.backup.WebDavClient
import com.iji.app.data.repository.ConfigBackupRepository
import com.iji.app.ui.components.ChoiceRow
import com.iji.app.ui.components.IjiDialog
import com.iji.app.ui.components.IjiGlassBottomButton
import com.iji.app.ui.components.glassBackdropRecord
import com.iji.app.ui.components.IjiSettingDropdownValue
import com.iji.app.ui.components.IjiSettingValue
import com.iji.app.ui.components.IjiSettingsDropdownRow
import com.iji.app.ui.components.IjiSettingsRow
import com.iji.app.ui.components.IjiSettingsSection
import com.iji.app.ui.components.IjiTextAction
import com.iji.app.ui.components.LocalSnackbarController
import com.iji.app.ui.components.ijiTopBarContentPadding
import com.iji.app.ui.components.ijiPageBottomPadding
import com.iji.app.ui.components.menu.LiquidGlassDropdownMenu
import com.iji.app.ui.components.menu.LiquidGlassDropdownMenuItem
import com.iji.app.ui.components.menu.LiquidGlassDropdownOverlayHost
import com.iji.app.ui.components.safeDisplayName
import com.iji.app.ui.components.rememberGlassBackdrop
import com.kyant.backdrop.Backdrop
import com.iji.app.ui.effects.glass.LocalAppBackdrop
import com.iji.app.ui.theme.AppleRed
import com.iji.app.ui.theme.LocalDimens
import com.iji.app.ui.theme.MiuixPrimary
import com.iji.app.ui.theme.Radius
import com.iji.app.ui.theme.TextSecondary
import com.iji.app.ui.util.saveToDownloads
import com.iji.app.ui.util.sharedMainViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import top.yukonga.miuix.kmp.basic.SnackbarDuration
import java.io.File
import java.text.SimpleDateFormat
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit
import java.util.Date
import java.util.Locale

/**
 * 备份与同步页（对齐 NexioSchedule BackupCenterScreen，2026-12-01 重构）：
 * 状态卡 → 备份（备份到 / 备份内容）→ 备份历史（本机 + 云端合并清单）→ 其他操作，
 * 底部悬浮「立即备份」，结果一律走轻量提示。
 *
 * - 备份到：本机 / 云端 / 两者都；云端未配置时选云端/两者都直接跳 [CloudBackupScreen]。
 * - 备份内容：全量 / 仅配置；云端固定全量（与参考项目「云端备份固定为全部课表」同口径）。
 * - 备份历史：本机加密备份与网盘备份合并展示，行内下拉提供「恢复 / 删除」。
 * - 恢复语义保持 iji 的「合并还原」：配置同名跳过、流水追加（参考项目是覆盖式恢复，不适配）。
 *
 * 账单 CSV 的导入/导出与批量删除不属于数据备份：统一在「我的 → 预算与账单」（[BillImportScreen]）。
 */
@Composable
fun BackupSettingsScreen(
    onBack: () -> Unit,
    /** 网盘（WebDAV）是独立子页：配置 / 测试连接 / 自动备份都在那边 */
    onNavigateCloudBackup: () -> Unit = {},
    viewModel: MainViewModel = sharedMainViewModel(),
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbarController.current

    // ── 清单状态 ──
    var records by remember { mutableStateOf<List<BackupRecord>>(emptyList()) }
    var scanning by remember { mutableStateOf(true) }
    var cloudReady by remember { mutableStateOf(false) }
    var lastSyncAt by remember { mutableStateOf(0L) }

    // ── 备份参数 ──
    var target by remember { mutableStateOf(BackupTarget.LOCAL) }
    var content by remember { mutableStateOf(BackupManager.Content.FULL) }
    var expanded by remember { mutableStateOf(false) }

    // ── 进行中的操作文案；落到底部「立即备份」按钮上，页面其余部分只关心是否忙碌 ──
    var busy by remember { mutableStateOf<String?>(null) }

    var pendingRestore by remember { mutableStateOf<PendingImport?>(null) }
    var pendingDelete by remember { mutableStateOf<BackupRecord?>(null) }

    // ── 导出（明文 JSON，换设备唯一可恢复的通道） ──
    var showExportPanel by remember { mutableStateOf(false) }
    var exportContent by remember { mutableStateOf(ExportContent.FULL) }
    var exportToDownloads by remember { mutableStateOf(true) }
    var pendingFileExport by remember { mutableStateOf<Pair<String, String>?>(null) }

    suspend fun refresh() {
        scanning = true
        val local = withContext(Dispatchers.IO) {
            runCatching { BackupManager.listBackups(context) }.getOrDefault(emptyList())
        }.map(::localRecord)
        cloudReady = CloudBackupManager.isConfigured(context)
        lastSyncAt = CloudBackupManager.lastUploadAt(context)
        val cloud = if (cloudReady) {
            CloudBackupManager.listRemote(context).getOrDefault(emptyList()).map(::cloudRecord)
        } else {
            emptyList()
        }
        records = (local + cloud).sortedByDescending { it.stamp }
        scanning = false
    }

    LaunchedEffect(Unit) { refresh() }

    // 从网盘页返回时重读一次：那边可能刚配置好、换了目录，或者清空了配置
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                scope.launch { refresh() }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    /** Nexio 同款口径：选云端但没配置 → 不弹提示，直接带去配置页 */
    fun chooseTarget(value: BackupTarget) {
        if (value == target) return
        if (value != BackupTarget.LOCAL && !cloudReady) {
            onNavigateCloudBackup()
            return
        }
        target = value
        if (value != BackupTarget.LOCAL) content = BackupManager.Content.FULL
    }

    fun backupNow() {
        if (busy != null) return
        val toLocal = target != BackupTarget.CLOUD
        val toCloud = target != BackupTarget.LOCAL
        if (toCloud && !cloudReady) {
            snackbar.show("请先配置 WebDAV 服务器")
            return
        }
        scope.launch {
            busy = "备份中…"
            val localResult = if (toLocal) BackupManager.writeBackup(context, content) else null
            val cloudResult = if (toCloud) CloudBackupManager.uploadNow(context, content) else null
            busy = null
            val lines = buildList {
                localResult?.fold(
                    onSuccess = { add("本机：备份成功") },
                    onFailure = { add("本机：备份失败 ${it.message ?: "未知错误"}") },
                )
                cloudResult?.fold(
                    onSuccess = { add("云端：备份成功") },
                    onFailure = { add("云端：备份失败 ${it.message ?: "未知错误"}") },
                )
            }
            snackbar.show(lines.joinToString("\n"), duration = SnackbarDuration.Long)
            refresh()
        }
    }

    /** 先读出内容并解析，非法备份在确认前就被拦下 */
    fun requestRestore(record: BackupRecord) {
        if (busy != null) return
        scope.launch {
            busy = "读取备份…"
            val parsed = withContext(Dispatchers.IO) {
                runCatching {
                    val text = when (val src = record.source) {
                        is BackupRecordSource.Local ->
                            BackupManager.readSnapshot(context, src.file) ?: error("没有可恢复的文件")
                        is BackupRecordSource.Cloud ->
                            CloudBackupManager.downloadSnapshot(context, src.remote).getOrThrow()
                    }
                    describeImport(text)
                }
            }
            busy = null
            parsed.fold(
                onSuccess = { pendingRestore = it.copy(source = record.fileName) },
                onFailure = { snackbar.show("无法识别备份文件：${it.message ?: "格式错误"}") },
            )
        }
    }

    fun executeImport(item: PendingImport) {
        scope.launch {
            busy = "恢复中…"
            val summary = executeRestoreImport(context, viewModel, item)
            busy = null
            snackbar.show(summary)
            refresh()
        }
    }

    fun confirmDelete(record: BackupRecord) {
        scope.launch {
            val ok = withContext(Dispatchers.IO) {
                when (val src = record.source) {
                    is BackupRecordSource.Local -> runCatching { src.file.delete() }.getOrDefault(false)
                    is BackupRecordSource.Cloud -> CloudBackupManager.deleteRemote(context, src.remote).isSuccess
                }
            }
            // 云端备份删光后撤掉「最近上传」记录，状态卡才不会谎报已备份
            if (ok && record.source is BackupRecordSource.Cloud) {
                val remaining = CloudBackupManager.listRemote(context).getOrDefault(emptyList())
                if (remaining.isEmpty()) CloudBackupManager.clearUploadRecord(context)
            }
            snackbar.show(if (ok) "已删除备份：${record.fileName}" else "删除失败：文件不存在或不可写")
            refresh()
        }
    }

    // ── 从文件恢复：读取（明文 JSON 或本机加密的 .ijbak）→ 识别类型 → 预览 ──
    val importPicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            busy = "读取备份…"
            // 必须按字节读：加密备份是二进制，用 Reader 读会把密文糟蹋成无意义的字符
            val bytes = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
                }.getOrNull()
            }
            val text = bytes?.let { withContext(Dispatchers.IO) { BackupManager.decodeSnapshot(it) } }
            busy = null
            if (bytes == null || text.isNullOrBlank()) {
                // text == null 只可能是「加密备份但解不开」，这个原因必须说清楚
                val message = if (bytes != null && text == null) {
                    "解密失败：这份备份不是本机密钥加密的（换设备后无法还原本机备份），请改用配置备份"
                } else {
                    "读取文件失败"
                }
                snackbar.show(message)
                return@launch
            }
            val preview = runCatching { describeImport(text) }.getOrNull()
            if (preview == null) {
                snackbar.show("无法识别为备份文件（支持全量 / 流水 / 配置）。账单 CSV 请到「设置 → 账单管理」")
                return@launch
            }
            // SAF 的 lastPathSegment 是 documentId（如 msf:358），要查 DISPLAY_NAME 才是用户认得的文件名
            pendingRestore = preview.copy(source = safeDisplayName(context, uri))
        }
    }

    // ── 导出到「自选位置」 ──
    val fileExportLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.CreateDocument("*/*")
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        val job = pendingFileExport
        pendingFileExport = null
        if (job == null) return@rememberLauncherForActivityResult
        scope.launch {
            busy = "导出中…"
            val (mime, text) = job
            val ok = withContext(Dispatchers.IO) {
                runCatching {
                    context.contentResolver.openOutputStream(uri)?.use { it.write(text.toByteArray(Charsets.UTF_8)) }
                        ?: error("无法写入文件")
                }.isSuccess
            }
            busy = null
            if (!ok) snackbar.show("导出失败：无法写入文件")
        }
    }

    /** 生成备份内容（明文 JSON）：账单 CSV 导出在「账单管理」页 */
    suspend fun buildExportText(content: ExportContent): Pair<String, String>? =
        runCatching {
            when (content) {
                ExportContent.FULL -> "application/json" to BackupManager.buildSnapshot(context)
                ExportContent.CONFIG -> "application/json" to ConfigBackupRepository.exportJson(context)
                ExportContent.TX -> "application/json" to BackupManager.buildTransactionsSnapshot(context)
            }
        }.getOrNull()

    fun runExport() {
        scope.launch {
            busy = "导出中…"
            val payload = buildExportText(exportContent)
            busy = null
            if (payload == null) {
                snackbar.show("导出失败：生成数据时出错")
                return@launch
            }
            val (mime, text) = payload
            val name = defaultExportName(exportContent)
            if (exportToDownloads) {
                val ok = withContext(Dispatchers.IO) {
                    runCatching { saveToDownloads(context, name, mime, text) }.getOrNull() != null
                }
                if (ok) {
                    showExportPanel = false
                    refresh()
                } else {
                    snackbar.show("保存失败：请检查存储空间")
                }
            } else {
                pendingFileExport = mime to text
                fileExportLauncher.launch(name)
                showExportPanel = false
            }
        }
    }

    MineSubPage(title = "备份与同步", onBack = onBack) {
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

            // ── 状态卡：最近一次备份的相对时间 + 本机/云端份数 + 状态胶囊 ──
            item(key = "status") {
                val latest = records.firstOrNull()
                val days = daysSince(latest?.stamp ?: 0L)
                val headline = when {
                    latest == null -> "还没有备份"
                    days == null -> latest.timestamp
                    days <= 0 -> "今天已备份"
                    days == 1 -> "昨天备份"
                    else -> "$days 天前备份"
                }
                val localCount = records.count { it.source is BackupRecordSource.Local }
                val cloudCount = records.count { it.source is BackupRecordSource.Cloud }
                val statusDetail = if (latest == null) {
                    "本机 $localCount 份 / 云端 $cloudCount 份"
                } else {
                    "上次备份 ${latest.timestamp}\n本机 $localCount 份 / 云端 $cloudCount 份"
                }
                val (pillText, warn) = when {
                    latest == null -> "尚未备份" to true
                    days != null && days > 7 -> "备份较旧" to true
                    days != null && days > 1 -> "建议备份" to false
                    else -> "已保护" to false
                }
                SurfaceCard {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(
                                headline,
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                            )
                            Spacer(Modifier.height(4.dp))
                            Text(
                                statusDetail,
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                        }
                        Spacer(Modifier.width(12.dp))
                        BackupStatusPill(pillText, warn)
                    }
                }
            }

            // ── 备份参数 ──
            item(key = "backup") {
                IjiSettingsSection(title = "备份") {
                    IjiSettingsDropdownRow(
                        title = "备份到",
                        options = BackupTarget.entries.toList(),
                        selected = target,
                        onSelect = ::chooseTarget,
                        label = { it.label },
                        subtitle = target.hint,
                    )
                    IjiSettingsDropdownRow(
                        title = "备份内容",
                        options = BackupManager.Content.entries.toList(),
                        selected = content,
                        onSelect = { content = it },
                        label = { it.label },
                        enabled = target == BackupTarget.LOCAL,
                        subtitle = if (target == BackupTarget.LOCAL) null else "云端备份固定为全量备份",
                    )
                }
            }

            // ── 备份历史：本机 + 云端合并，默认 5 条，超出展开 ──
            item(key = "history") {
                IjiSettingsSection(title = "备份历史") {
                    val visible = records.take(HISTORY_PREVIEW)
                    if (visible.isEmpty()) {
                        IjiSettingsRow(
                            title = if (scanning) "正在扫描备份文件…" else "暂无备份记录",
                            titleColor = TextSecondary,
                        )
                    } else {
                        visible.forEach { record ->
                            BackupRecordRow(
                                record = record,
                                onRestore = { requestRestore(record) },
                                onDelete = { pendingDelete = record },
                            )
                        }
                        AnimatedVisibility(visible = expanded && records.size > HISTORY_PREVIEW) {
                            Column {
                                records.drop(HISTORY_PREVIEW).forEach { record ->
                                    BackupRecordRow(
                                        record = record,
                                        onRestore = { requestRestore(record) },
                                        onDelete = { pendingDelete = record },
                                    )
                                }
                            }
                        }
                        if (records.size > HISTORY_PREVIEW) {
                            IjiSettingsRow(
                                title = if (expanded) "收起" else "查看全部 ${records.size} 份记录",
                                onClick = { expanded = !expanded },
                            ) { IjiSettingValue() }
                        }
                    }
                }
            }

            // ── 其他操作 ──
            item(key = "other") {
                IjiSettingsSection(title = "其他操作") {
                    IjiSettingsRow(
                        title = "WebDAV 云同步",
                        subtitle = if (cloudReady) {
                            "已连接 · 上次 " + if (lastSyncAt > 0) formatStamp(lastSyncAt) else "尚未同步"
                        } else {
                            "配置服务器地址与应用密码"
                        },
                        onClick = onNavigateCloudBackup,
                    ) { IjiSettingValue() }
                    IjiSettingsRow(
                        title = "导出数据备份",
                        subtitle = "明文 JSON（换设备可恢复），存到下载目录或自选位置",
                        onClick = { showExportPanel = true },
                    ) { IjiSettingValue() }
                    IjiSettingsRow(
                        title = "从文件恢复",
                        subtitle = "从其他位置选择备份文件进行恢复",
                        onClick = { importPicker.launch(arrayOf("application/json", "text/plain", "*/*")) },
                    ) { IjiSettingValue() }
                }
            }
        }

        BackupFloatingButton(
            text = busy ?: "立即备份",
            enabled = busy == null,
            onClick = { backupNow() },
            backdrop = contentGlass.backdrop,
            modifier = Modifier
                .align(Alignment.BottomCenter)
                .padding(horizontal = LocalDimens.current.screenPadding)
                .navigationBarsPadding()
                .padding(bottom = 10.dp),
        )
        }
    }

    // ── 恢复确认：唯一一次确认，把"从哪来、包含什么、会怎么合并"讲清楚 ──
    val importItem = pendingRestore
    IjiDialog(
        show = importItem != null,
        onDismissRequest = { pendingRestore = null },
        title = "恢复备份",
        summary = importItem?.let {
            "「${it.source}」\n${it.detail}\n配置按「合并」还原（同名跳过，不覆盖本机数据）；流水一律追加，同一笔可能重复。"
        }.orEmpty(),
        confirmText = "确定恢复",
        onConfirm = {
            val item = importItem ?: return@IjiDialog
            pendingRestore = null
            executeImport(item)
        },
    )

    // ── 删除确认：破坏性操作，先说清结果 ──
    val deleting = pendingDelete
    IjiDialog(
        show = deleting != null,
        onDismissRequest = { pendingDelete = null },
        title = "删除备份",
        summary = deleting?.let { "确定要删除备份「${it.fileName}」吗？\n此操作不可恢复" }.orEmpty(),
        confirmText = "删除",
        confirmColor = AppleRed,
        onConfirm = {
            val record = deleting ?: return@IjiDialog
            pendingDelete = null
            confirmDelete(record)
        },
    )

    // ══════════════════ 导出面板（明文 JSON） ══════════════════
    IjiDialog(
        show = showExportPanel,
        onDismissRequest = { showExportPanel = false },
        title = "导出数据备份",
        summary = "只导出备份（全量 / 仅配置），选内容与位置后直接写文件。账单 CSV 请到「设置 → 账单管理」。",
        dismissText = "关闭",
        confirmText = "导出",
        confirmEnabled = busy == null,
        onConfirm = { if (busy == null) runExport() },
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 440.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            SectionTitle("导出内容")
            ExportContent.entries.forEach { option ->
                ChoiceRow(
                    selected = exportContent == option,
                    title = option.label,
                    subtitle = option.hint,
                ) { exportContent = option }
            }

            Spacer(Modifier.height(12.dp))
            SectionTitle("保存位置")
            ChoiceRow(
                selected = exportToDownloads,
                title = "下载目录（一键，不用选）",
                subtitle = "保存到系统「下载」文件夹，文件名带日期",
            ) { exportToDownloads = true }
            ChoiceRow(
                selected = !exportToDownloads,
                title = "选择保存位置…",
                subtitle = "弹出系统文件选择器，可存到网盘 App / SD 卡",
            ) { exportToDownloads = false }
        }
    }
}

// ══════════════════ 数据模型与工具（网盘页共用） ══════════════════

/** 备份参数：写入目标 */
private enum class BackupTarget(val label: String, val hint: String) {
    LOCAL("本机", "将写入本机存储"),
    CLOUD("云端", "将上传到 WebDAV"),
    BOTH("两者都", "将同时写入本机和 WebDAV"),
}

/** 备份导出内容选项（账单 CSV 已在「账单管理」页） */
private enum class ExportContent(val label: String, val hint: String) {
    FULL("全量备份（配置 + 全部流水）", "换机、误删都能救，体积最大"),
    CONFIG("仅配置（分类 / 账户 / 预算等）", "不含流水，体积小，适合只搬设置"),
    TX("流水备份（不含配置）", "只导出流水，适合只搬账目到别的配置上"),
}

/** 备份记录来源：本机文件或云端备份 */
internal sealed interface BackupRecordSource {
    data class Local(val file: File) : BackupRecordSource
    data class Cloud(val remote: WebDavClient.RemoteFile) : BackupRecordSource
}

/** 一条可恢复的备份记录（本机与云端共用同一行样式） */
internal data class BackupRecord(
    val source: BackupRecordSource,
    val id: String,
    val fileName: String,
    val title: String,
    val timestamp: String,
    val detail: String,
    /** 排序用时间戳（毫秒），取不到为 0 沉底 */
    val stamp: Long,
)

private fun fileSizeText(bytes: Long): String =
    if (bytes >= 1024 * 1024) "%.1f MB".format(bytes / 1024f / 1024f)
    else "%.1f KB".format(bytes / 1024f)

internal fun formatStamp(millis: Long): String =
    SimpleDateFormat("yyyy-MM-dd HH:mm", Locale.getDefault()).format(Date(millis))

/** 云端文件名里的毫秒时间戳（iji_backup_<millis>.ijbak）；解析不出为 0 */
internal fun cloudStampOf(fileName: String): Long =
    Regex("(\\d+)\\.ijbak$").find(fileName)?.groupValues?.get(1)?.toLongOrNull() ?: 0L

private fun backupTitle(fileName: String): String = when (BackupManager.contentOf(fileName)) {
    BackupManager.Content.CONFIG -> "配置备份"
    BackupManager.Content.TRANSACTIONS -> "流水备份"
    else -> "全量备份"
}

private fun localRecord(file: File) = BackupRecord(
    source = BackupRecordSource.Local(file),
    id = file.absolutePath,
    fileName = file.name,
    title = backupTitle(file.name),
    timestamp = formatStamp(file.lastModified()),
    detail = "本机 · ${fileSizeText(file.length())}",
    stamp = file.lastModified(),
)

private fun cloudRecord(remote: WebDavClient.RemoteFile) = BackupRecord(
    source = BackupRecordSource.Cloud(remote),
    id = remote.url,
    fileName = remote.name,
    title = backupTitle(remote.name),
    timestamp = cloudStampOf(remote.name).takeIf { it > 0 }?.let(::formatStamp) ?: remote.lastModified,
    detail = "云端 · ${fileSizeText(remote.sizeBytes)}",
    stamp = cloudStampOf(remote.name),
)

private fun daysSince(stamp: Long): Int? {
    if (stamp <= 0L) return null
    val date = Instant.ofEpochMilli(stamp).atZone(ZoneId.systemDefault()).toLocalDate()
    return ChronoUnit.DAYS.between(date, LocalDate.now()).toInt()
}

/** 导入内容的形态：决定走哪套还原逻辑 */
internal enum class ImportKind {
    /** 完整快照（含 config 节点，可能还有 transactions） */
    SNAPSHOT,

    /** 裸配置 JSON（导出的「仅配置」就是这种，字段平铺：categories / accounts / ledgers …） */
    CONFIG,

    /** 旧版纯流水数组 */
    LEGACY_TX,
}

/**
 * 待确认的恢复项。
 *
 * [snapshot] 是**已经解析好**的明文 JSON（本机备份已解密），确认后直接交给还原逻辑，
 * 避免"确认完再读一次文件"导致两次结果不一致。
 */
internal data class PendingImport(
    val source: String,
    val detail: String,
    val snapshot: String,
    val kind: ImportKind,
)

/**
 * 识别一段文本是哪类备份，并生成人类可读的预览。
 *
 * 对外只说三类：全量 / 流水 / 配置。实际落盘形态有五种（多「带壳配置」「带壳流水」两种），
 * 都要能导入，否则用户手里不同来源的备份就会有一半打不开：
 * 1. 全量快照：有 `transactions` + `config`
 * 2. 带壳的配置（网盘上传的那种）：有 `config`、无 `transactions`
 * 3. 带壳的流水（iji_tx_ 备份）：有 `transactions`、无 `config`
 * 4. 裸配置（导出「仅配置」得到的）：字段平铺，有 `categories`/`accounts`/`ledgers`
 * 5. 纯流水数组（旧版备份）：顶层就是 JSONArray
 */
internal fun describeImport(text: String): PendingImport {
    val obj = runCatching { JSONObject(text) }.getOrNull()
    if (obj != null) {
        val tx = obj.optJSONArray("transactions")
        val cfg = obj.optJSONObject("config")
        val txCount = tx?.length() ?: 0
        return when {
            tx != null && cfg != null -> PendingImport(
                source = "",
                detail = "全量备份：$txCount 笔流水 + 配置（分类/账户/预算等）",
                snapshot = text,
                kind = ImportKind.SNAPSHOT,
            )

            tx != null -> PendingImport(
                source = "",
                detail = "流水备份：$txCount 笔流水（不含配置）",
                snapshot = text,
                kind = ImportKind.SNAPSHOT,
            )

            cfg != null -> PendingImport(
                source = "",
                detail = "配置备份：不含流水，只还原分类/账户/预算等设置",
                snapshot = text,
                kind = ImportKind.SNAPSHOT,
            )

            obj.has("categories") || obj.has("accounts") || obj.has("ledgers") || obj.has("tags") ->
                PendingImport(
                    source = "",
                    detail = "配置备份：不含流水，只还原分类/账户/预算等设置",
                    snapshot = text,
                    kind = ImportKind.CONFIG,
                )

            // 两者都没有就不是备份：抛出去，让调用方提示"无法识别的文件"
            else -> error("无法识别的备份结构")
        }
    }
    // 纯流水备份（旧版数组）
    val arr = runCatching { JSONArray(text) }.getOrNull()
        ?: error("不是 JSON")
    return PendingImport(
        source = "",
        detail = "流水备份：${arr.length()} 条流水（不含配置）",
        snapshot = JSONObject().apply { put("transactions", arr) }.toString(),
        kind = ImportKind.LEGACY_TX,
    )
}

/** 真正执行一次恢复：快照走统一恢复（配置合并、流水追加），裸配置走配置还原 */
internal suspend fun executeRestoreImport(
    context: Context,
    viewModel: MainViewModel,
    item: PendingImport,
): String = runCatching {
    if (item.kind == ImportKind.CONFIG) {
        val r = ConfigBackupRepository.importJson(context, item.snapshot)
        "配置还原 ${r.total} 项（跳过 ${r.skipped} 项已存在）"
    } else {
        BackupManager.restoreSnapshot(context, item.snapshot) { arrayText ->
            var ok = 0
            var bad = 0
            viewModel.importBackupJson(arrayText) { o, b ->
                ok = o
                bad = b
            }
            ok to bad
        }
    }
}.getOrElse { "恢复失败：${it.message ?: "文件内容异常"}" }

private fun defaultExportName(content: ExportContent): String {
    // 精确到秒：一分钟内连点两次导出不会撞名（撞名会被系统改写成 "xxx (1).json"，反而难认）
    val date = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.getDefault()).format(Date())
    return when (content) {
        ExportContent.FULL -> "iji_backup_$date.json"
        ExportContent.CONFIG -> "iji_config_$date.json"
        ExportContent.TX -> "iji_tx_$date.json"
    }
}

// ══════════════════ 小组件 ══════════════════

private const val HISTORY_PREVIEW = 5

@Composable
private fun SurfaceCard(content: @Composable () -> Unit) {
    top.yukonga.miuix.kmp.basic.Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = Radius.xxl,
        colors = top.yukonga.miuix.kmp.basic.CardDefaults.defaultColors(MaterialTheme.colorScheme.surface),
    ) {
        Column(modifier = Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) { content() }
    }
}

/** 状态胶囊：颜色只从主题派生，告警档用统一危险色 */
@Composable
private fun BackupStatusPill(text: String, warn: Boolean) {
    val color = if (warn) AppleRed else MiuixPrimary
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = color,
        maxLines = 1,
        modifier = Modifier
            .clip(CircleShape)
            .background(color.copy(alpha = 0.12f))
            .padding(horizontal = 10.dp, vertical = 4.dp),
    )
}

/**
 * 备份记录行：点开是「恢复 / 删除」下拉（Nexio 备份中心同款交互）。
 * 无玻璃采样层（如省流动效）时兜底为弹窗动作，其余走 LiquidGlass 面板。
 */
@Composable
private fun BackupRecordRow(
    record: BackupRecord,
    onRestore: () -> Unit,
    onDelete: () -> Unit,
) {
    var dropdownOpen by remember { mutableStateOf(false) }
    var fallbackOpen by remember { mutableStateOf(false) }
    val anchorBounds = remember { mutableStateOf(Rect.Zero) }
    val hostOrigin = remember { mutableStateOf(Offset.Zero) }
    val fraction = remember { Animatable(0f) }
    val backdrop = LocalAppBackdrop.current

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .onGloballyPositioned { anchorBounds.value = it.boundsInWindow() },
    ) {
        IjiSettingsRow(
            title = record.title,
            subtitle = "${record.timestamp} · ${record.detail}",
            onClick = { if (backdrop != null) dropdownOpen = true else fallbackOpen = true },
        ) { IjiSettingDropdownValue() }
    }

    if (backdrop != null) {
        LiquidGlassDropdownOverlayHost(
            expanded = dropdownOpen,
            onOutsideTap = { dropdownOpen = false },
        ) {
            Box(
                Modifier
                    .fillMaxSize()
                    .onGloballyPositioned { hostOrigin.value = it.positionInWindow() },
            ) {
                LiquidGlassDropdownMenu(
                    show = dropdownOpen,
                    backdrop = backdrop,
                    fraction = fraction,
                    onDismiss = { dropdownOpen = false },
                    modifier = Modifier.graphicsLayer {
                        val b = anchorBounds.value
                        // 与 IjiSettingsDropdownRow 同款几何：面板从行位置长出，收起缩回
                        alpha = (fraction.value.coerceAtLeast(0f) / 0.3f).coerceIn(0f, 1f)
                        translationX = b.right + 26.dp.toPx() - size.width - hostOrigin.value.x
                        translationY = b.top - 26.dp.toPx() - hostOrigin.value.y
                    },
                ) {
                    LiquidGlassDropdownMenuItem(
                        text = "恢复",
                        onClick = {
                            dropdownOpen = false
                            onRestore()
                        },
                    )
                    LiquidGlassDropdownMenuItem(
                        text = "删除",
                        onClick = {
                            dropdownOpen = false
                            onDelete()
                        },
                    )
                }
            }
        }
    } else {
        IjiDialog(
            show = fallbackOpen,
            onDismissRequest = { fallbackOpen = false },
            title = record.fileName,
            onConfirm = null,
        ) {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                IjiTextAction(
                    text = "恢复",
                    onClick = {
                        fallbackOpen = false
                        onRestore()
                    },
                    color = MiuixPrimary,
                    modifier = Modifier.fillMaxWidth(),
                )
                IjiTextAction(
                    text = "删除",
                    onClick = {
                        fallbackOpen = false
                        onDelete()
                    },
                    color = AppleRed,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

/**
 * 底部悬浮主操作按钮（备份与同步页「立即备份」/ 云备份页「立即恢复」共用）。
 * 玻璃材质统一走 [IjiGlassBottomButton]：折射页面内容列、白字、胶囊悬浮钉底。
 * [backdrop] 由调用页用 [rememberGlassBackdrop] + [glassBackdropRecord] 建好传入。
 */
@Composable
internal fun BackupFloatingButton(
    text: String,
    enabled: Boolean,
    onClick: () -> Unit,
    backdrop: Backdrop?,
    modifier: Modifier = Modifier,
) {
    IjiGlassBottomButton(
        text = text,
        enabled = enabled,
        onClick = onClick,
        backdrop = backdrop,
        modifier = modifier,
    )
}

@Composable
private fun SectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier,
        style = MaterialTheme.typography.bodySmall,
        color = TextSecondary,
        fontWeight = FontWeight.Medium,
    )
}
