package com.iji.app.ui.mine

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.widget.Toast
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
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
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.FileProvider
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.iji.app.diag.AppDiag
import com.iji.app.ui.components.IjiDialog
import com.iji.app.ui.components.IjiSettingsRow
import com.iji.app.ui.components.IjiSettingsSection
import com.iji.app.ui.components.LocalSnackbarController
import com.iji.app.ui.components.ijiPageBottomPadding
import com.iji.app.ui.components.ijiTopBarContentPadding
import com.iji.app.ui.theme.IncomeGreen
import com.iji.app.ui.theme.LocalDimens
import com.iji.app.ui.theme.MiuixPrimary
import com.iji.app.ui.theme.Radius
import com.iji.app.ui.theme.TextSecondary
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 诊断日志子页（入口：「我的 → 关于应用 → 诊断日志」）。
 *
 * 一次录制 = 一条记录：记录列表里逐条查看、分享、删除。普通事件只在录制时写入，
 * 未捕获崩溃自动记录且不受录制开关影响。日志只落本机、不上传。
 */
@Composable
fun DiagLogScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val snackbar = LocalSnackbarController.current

    var sessions by remember { mutableStateOf(emptyList<AppDiag.Session>()) }
    var recording by remember { mutableStateOf(false) }
    var startedAt by remember { mutableLongStateOf(0L) }
    var expandedStart by remember { mutableStateOf<Long?>(null) }
    var crashCount by remember { mutableStateOf(0) }
    var crashSize by remember { mutableStateOf(0L) }
    var lastCrashAt by remember { mutableLongStateOf(0L) }
    var crashExpanded by remember { mutableStateOf(false) }
    var deleteSession by remember { mutableStateOf<AppDiag.Session?>(null) }
    var showCrashClear by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()

    // 记录文件最多 20 个、单个可达 96K，读取放 IO 线程，避免进入页面时掉帧
    fun reload() {
        scope.launch {
            val loaded = withContext(Dispatchers.IO) { AppDiag.snapshot() }
            sessions = loaded.sessions
            recording = loaded.recording
            startedAt = loaded.startedAt
            crashCount = loaded.crashCount
            crashSize = loaded.crashSize
            lastCrashAt = loaded.lastCrashAt
        }
    }
    // 分享 / 回到本页时录制可能已结束，每次进入前台重新读一遍
    LifecycleResumeEffect(Unit) {
        reload()
        onPauseOrDispose { }
    }

    // 展开时才读文件，避免每次进页面把所有记录都读一遍
    val preview by produceState("", expandedStart, sessions) {
        value = withContext(Dispatchers.IO) {
            expandedStart?.let { start ->
                sessions.firstOrNull { it.startAt == start }?.let { AppDiag.readSession(it) }
            }.orEmpty()
        }
    }
    val crashPreview by produceState("", crashExpanded) {
        if (crashExpanded) value = withContext(Dispatchers.IO) { AppDiag.readCrashText() }
    }

    val recordingSession = sessions.firstOrNull { it.startAt == startedAt }

    MineSubPage(
        title = "诊断日志",
        onBack = onBack,
    ) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = LocalDimens.current.screenPadding,
                end = LocalDimens.current.screenPadding,
                top = ijiTopBarContentPadding(),
                bottom = ijiPageBottomPadding(32.dp),
            ),
            verticalArrangement = Arrangement.spacedBy(LocalDimens.current.cardGap),
        ) {
            item(key = "recorder") {
                RecorderCard(
                    recording = recording,
                    startedAt = startedAt,
                    eventCount = recordingSession?.eventCount ?: 0,
                    onToggle = {
                        if (recording) AppDiag.stopRecording() else AppDiag.startRecording()
                        reload()
                        expandedStart = null
                    },
                )
            }

            item(key = "sessions") {
                IjiSettingsSection("录制记录") {
                    if (sessions.isEmpty()) {
                        HintRow(
                            if (recording) {
                                "正在记录。复现问题后回来停止，这里就会出现一条可分享的记录。"
                            } else {
                                "还没有记录。遇到异常时点上方「开始记录」，复现完再停止。"
                            },
                        )
                    }
                    sessions.forEach { session ->
                        val live = recording && startedAt == session.startAt
                        val open = expandedStart == session.startAt
                        Column(modifier = Modifier.animateContentSize()) {
                            IjiSettingsRow(
                                title = stamp(session.startAt, "MM-dd HH:mm"),
                                subtitle = sessionSubtitle(session, live),
                                onClick = { expandedStart = if (open) null else session.startAt },
                                titleSuffix = if (live) {
                                    { LiveBadge() }
                                } else {
                                    null
                                },
                                trailing = {
                                    ActionText("分享") {
                                        scope.launch { shareSession(context, session) { snackbar.show(it) } }
                                    }
                                },
                            )
                            if (open) {
                                PreviewBlock(preview)
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 2.dp, bottom = 14.dp),
                                ) {
                                    PillAction(
                                        "复制",
                                        contentColor = MiuixPrimary,
                                        containerColor = MiuixPrimary.copy(alpha = 0.10f),
                                    ) {
                                        copyText(context, "iji-diag", preview, "已复制这条记录")
                                    }
                                    PillAction(
                                        "删除",
                                        contentColor = MaterialTheme.colorScheme.error,
                                        containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                                    ) {
                                        deleteSession = session
                                    }
                                }
                            }
                        }
                    }
                }
            }

            item(key = "crash") {
                IjiSettingsSection("崩溃记录") {
                    if (crashCount == 0) {
                        HintRow("暂无崩溃记录。应用内未捕获异常会自动记录在这里，无需开启录制。")
                    } else {
                        Column(modifier = Modifier.animateContentSize()) {
                            IjiSettingsRow(
                                title = "崩溃详情",
                                subtitle = crashSubtitle(crashCount, crashSize, lastCrashAt),
                                onClick = { crashExpanded = !crashExpanded },
                                trailing = {
                                    ActionText("分享") {
                                        // 崩溃文件可到 256K，先落 IO 读文本再弹分享面板
                                        scope.launch {
                                            val text = withContext(Dispatchers.IO) { AppDiag.readCrashText() }
                                            shareText(
                                                context = context,
                                                fileName = "i记崩溃日志-${stamp(System.currentTimeMillis(), "yyyyMMdd-HHmm")}.txt",
                                                text = text,
                                                subject = "i记 崩溃日志",
                                                onError = { snackbar.show(it) },
                                            )
                                        }
                                    }
                                },
                            )
                            if (crashExpanded) {
                                PreviewBlock(crashPreview)
                                Row(
                                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                                    modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 2.dp, bottom = 14.dp),
                                ) {
                                    PillAction(
                                        "复制",
                                        contentColor = MiuixPrimary,
                                        containerColor = MiuixPrimary.copy(alpha = 0.10f),
                                    ) {
                                        copyText(context, "iji-crash", crashPreview, "崩溃日志已复制")
                                    }
                                    PillAction(
                                        "清空",
                                        contentColor = MaterialTheme.colorScheme.error,
                                        containerColor = MaterialTheme.colorScheme.error.copy(alpha = 0.12f),
                                    ) {
                                        showCrashClear = true
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    deleteSession?.let { session ->
        IjiDialog(
            show = true,
            onDismissRequest = { deleteSession = null },
            title = "删除这条记录",
            summary = "${stamp(session.startAt, "MM-dd HH:mm")} 开始的录制（${session.eventCount} 条），删除后不可恢复。",
            confirmText = "删除",
            confirmColor = MaterialTheme.colorScheme.error,
            onConfirm = {
                AppDiag.deleteSession(session)
                deleteSession = null
                expandedStart = null
                reload()
            },
        ) { }
    }

    IjiDialog(
        show = showCrashClear,
        onDismissRequest = { showCrashClear = false },
        title = "清空崩溃记录",
        summary = "将删除本机保存的 $crashCount 条崩溃记录，不可恢复。",
        confirmText = "清空",
        confirmColor = MaterialTheme.colorScheme.error,
        onConfirm = {
            AppDiag.clearCrash()
            crashExpanded = false
            showCrashClear = false
            reload()
        },
    ) { }
}

/** 顶部录制卡：状态点（录制中呼吸闪烁）+ 右侧实时用时 + 一句话引导 + 主按钮 */
@Composable
private fun RecorderCard(
    recording: Boolean,
    startedAt: Long,
    eventCount: Int,
    onToggle: () -> Unit,
) {
    // 录制中每秒走一格的用时；停止后循环自然退出，不再刷新
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(recording) {
        while (recording) {
            delay(1000)
            now = System.currentTimeMillis()
        }
    }
    val pulse = rememberInfiniteTransition(label = "diagPulse")
    val dotAlpha by pulse.animateFloat(
        initialValue = 1f,
        targetValue = 0.35f,
        animationSpec = infiniteRepeatable(tween(900, easing = LinearEasing)),
        label = "diagDot",
    )

    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.xxl))
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(
                Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(
                        (if (recording) IncomeGreen else TextSecondary)
                            .copy(alpha = if (recording) dotAlpha else 1f),
                    ),
            )
            Text(
                if (recording) "正在记录" else "未在记录",
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.padding(start = 8.dp),
            )
            Spacer(Modifier.weight(1f))
            if (recording) {
                Text(
                    "${clockText(now - startedAt)} · $eventCount 条",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
        }
        Text(
            if (recording) {
                "回到出问题的页面复现操作，完成后回来停止，这条记录可以直接分享。"
            } else {
                "复现问题前先开始录制，每次录制单独成一条，可分享给开发者；应用内崩溃会自动记录，日志只存本机。"
            },
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            modifier = Modifier.padding(top = 8.dp),
        )
        Box(
            modifier = Modifier
                .padding(top = 12.dp)
                .fillMaxWidth()
                .height(44.dp)
                .clip(RoundedCornerShape(Radius.lg))
                .background(if (recording) MaterialTheme.colorScheme.error else MiuixPrimary)
                .clickable(onClick = onToggle),
            contentAlignment = Alignment.Center,
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (recording) {
                    Box(
                        Modifier
                            .size(6.dp)
                            .clip(CircleShape)
                            .background(Color.White),
                    )
                    Spacer(Modifier.width(8.dp))
                }
                Text(
                    if (recording) "停止并保存这条记录" else "开始记录",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = Color.White,
                )
            }
        }
    }
}

/** 录制中那条记录标题旁的小标记：绿点 +「录制中」 */
@Composable
private fun LiveBadge() {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(start = 8.dp),
    ) {
        Box(
            Modifier
                .size(6.dp)
                .clip(CircleShape)
                .background(IncomeGreen),
        )
        Text(
            "录制中",
            style = MaterialTheme.typography.labelSmall,
            color = IncomeGreen,
            modifier = Modifier.padding(start = 4.dp),
        )
    }
}

@Composable
private fun HintRow(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = TextSecondary,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 14.dp),
    )
}

/** 日志正文预览：等宽小字、限高可滚，不挤压页面 */
@Composable
private fun PreviewBlock(text: String) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 6.dp)
            .heightIn(max = 260.dp)
            .clip(RoundedCornerShape(Radius.lg))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.04f))
            .verticalScroll(rememberScrollState())
            .padding(12.dp),
    ) {
        Text(
            text.ifBlank { "（这条记录还没有内容）" },
            style = MaterialTheme.typography.bodySmall.copy(
                fontFamily = FontFamily.Monospace,
                fontSize = 11.sp,
            ),
            color = TextSecondary,
        )
    }
}

/** 小字文字按钮：主色文字 + 点击态，不做底色（行尾「分享」用） */
@Composable
private fun ActionText(label: String, color: Color = MiuixPrimary, onClick: () -> Unit) {
    Text(
        label,
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.Medium,
        color = color,
        modifier = Modifier
            .clip(RoundedCornerShape(Radius.sm))
            .clickable(onClick = onClick)
            .padding(vertical = 4.dp),
    )
}

/** 展开区的小药丸按钮：淡色底 + 同色文字，比纯文字更醒目 */
@Composable
private fun PillAction(
    label: String,
    contentColor: Color,
    containerColor: Color,
    onClick: () -> Unit,
) {
    Text(
        label,
        style = MaterialTheme.typography.bodySmall,
        fontWeight = FontWeight.Medium,
        color = contentColor,
        modifier = Modifier
            .clip(RoundedCornerShape(50))
            .background(containerColor)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 6.dp),
    )
}

private fun stamp(millis: Long, pattern: String): String =
    SimpleDateFormat(pattern, Locale.getDefault()).format(Date(millis))

private fun sizeText(bytes: Long): String =
    if (bytes < 1024) "$bytes B" else String.format(Locale.getDefault(), "%.1f KB", bytes / 1024f)

/** 录制卡的实时用时：1 小时内 mm:ss，超过后 h:mm:ss */
private fun clockText(millis: Long): String {
    val total = (millis / 1000).coerceAtLeast(0)
    val h = total / 3600
    val m = (total % 3600) / 60
    val s = total % 60
    return if (h > 0) {
        String.format(Locale.getDefault(), "%d:%02d:%02d", h, m, s)
    } else {
        String.format(Locale.getDefault(), "%02d:%02d", m, s)
    }
}

/** 行副标题：已结束「用时 2 分 25 秒 · 12 条 · 3.4 KB」；录制中不写用时（标题旁有绿标）；被中断标「未正常结束」 */
private fun sessionSubtitle(session: AppDiag.Session, live: Boolean): String {
    val duration = when {
        live -> null
        session.endAt <= 0L -> "未正常结束"
        else -> "用时 " + durationText(session.endAt - session.startAt)
    }
    val head = duration?.let { "$it · " }.orEmpty()
    return "$head${session.eventCount} 条 · ${sizeText(session.sizeBytes)}"
}

/** 崩溃行副标题：带最近一次时刻；多次时给总数 */
private fun crashSubtitle(count: Int, sizeBytes: Long, lastCrashAt: Long): String {
    if (lastCrashAt <= 0L) return "$count 次 · ${sizeText(sizeBytes)}"
    val latest = stamp(lastCrashAt, "MM-dd HH:mm")
    return if (count == 1) "$latest · ${sizeText(sizeBytes)}" else "最近 $latest · 共 $count 次 · ${sizeText(sizeBytes)}"
}

private fun durationText(millis: Long): String {
    val sec = (millis / 1000).coerceAtLeast(0)
    return when {
        sec < 60 -> "$sec 秒"
        sec < 3600 -> "${sec / 60} 分 ${sec % 60} 秒"
        else -> "${sec / 3600} 小时 ${(sec % 3600) / 60} 分"
    }
}

private fun copyText(context: Context, label: String, text: String, successMessage: String) {
    if (text.isBlank()) {
        Toast.makeText(context, "暂无日志可复制", Toast.LENGTH_SHORT).show()
        return
    }
    val manager = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    manager.setPrimaryClip(ClipData.newPlainText(label, text))
    Toast.makeText(context, successMessage, Toast.LENGTH_SHORT).show()
}

/**
 * 分享一条录制记录：把文件复制到 `cache/share` 再交给系统分享面板，
 * 直接分享 `files/diag` 里的原文件会带一串时间戳文件名，收件人看不懂。
 */
private suspend fun shareSession(context: Context, session: AppDiag.Session, onError: (String) -> Unit) {
    val text = withContext(Dispatchers.IO) { AppDiag.readSession(session) }
    shareText(
        context = context,
        fileName = "i记诊断日志-${stamp(session.startAt, "yyyyMMdd-HHmm")}.txt",
        text = text,
        subject = "i记 诊断日志",
        onError = onError,
    )
}

/** 文本落成文件再走 FileProvider 分享；失败（无可用应用 / 权限）统一回调提示 */
private fun shareText(
    context: Context,
    fileName: String,
    text: String,
    subject: String,
    onError: (String) -> Unit,
) {
    if (text.isBlank()) {
        onError("这条记录还没有内容")
        return
    }
    runCatching {
        val dir = File(context.cacheDir, "share").apply { mkdirs() }
        val file = File(dir, fileName)
        file.writeText(text)
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.fileprovider", file)
        val intent = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_STREAM, uri)
            putExtra(Intent.EXTRA_SUBJECT, subject)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        context.startActivity(Intent.createChooser(intent, "分享诊断日志"))
    }.onFailure { onError("分享失败：${it.message ?: "未找到可用应用"}") }
}
