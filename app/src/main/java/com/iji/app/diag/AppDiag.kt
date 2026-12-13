package com.iji.app.diag

import android.content.Context
import android.os.Build
import android.util.Log
import java.io.File
import java.io.PrintWriter
import java.io.StringWriter
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 诊断日志：**一次录制 = 一条记录**，用户复现问题时主动开录，结束后可分享；
 * 未捕获崩溃不受录制开关影响，始终自动记录。
 *
 * - 每条录制独立成文件 `filesDir/diag/rec-<startMillis>.log`，只留最近 [MAX_SESSIONS] 条；
 * - 文件结构：`#` 开头的元信息（开始 / 版本设备 / 结束）+ 事件行 `HH:mm:ss.SSS 内容`；
 * - 崩溃汇总在 `filesDir/diag/crash.log`，崩溃现场同步落盘（不能等协程调度）；
 * - 全部只落本机、不上传；金额、商户名、账户名、备份原文、AI 原文一律不写入。
 */
object AppDiag {

    /** 一条录制记录 */
    data class Session(
        val startAt: Long,
        /** 0 = 未结束（正在录制，或录制中进程被杀死） */
        val endAt: Long,
        val eventCount: Int,
        val sizeBytes: Long,
        val file: File,
    )

    private const val TAG = "AppDiag"
    private const val DIR = "diag"
    private const val CRASH_FILE_NAME = "crash.log"
    private const val PREFS_NAME = "diag_recording"
    private const val KEY_RECORDING = "recording"
    private const val KEY_SESSION_START = "session_start"
    private const val SESSION_PREFIX = "rec-"
    private const val SESSION_EXT = ".log"
    // 留够用户多天复现问题的量（上限约 20 × 96K ≈ 2MB），再多就裁旧的
    private const val MAX_SESSIONS = 20
    private const val MAX_CHARS = 96 * 1024
    private const val CRASH_MAX_CHARS = 256 * 1024
    private const val MAX_STACK_CHARS = 48 * 1024
    private const val FOOTER_PREFIX = "# 结束："
    private const val CRASH_MARKER = "===== 未捕获崩溃"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    // 多协程并发 append 会交错写坏文件，必须串行
    private val appendMutex = Mutex()
    private val crashLock = Any()
    private val eventTimeFormat: DateTimeFormatter =
        DateTimeFormatter.ofPattern("HH:mm:ss.SSS", Locale.getDefault())
    private val stampFormat: DateTimeFormatter =
        DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss", Locale.getDefault())

    @Volatile
    private var appContext: Context? = null

    @Volatile
    private var recording = false

    @Volatile
    private var sessionStartAt = 0L

    @Volatile
    private var appVersion = "?"

    @Volatile
    private var crashHandlerInstalled = false

    /** 在 [com.iji.app.IjiApplication.onCreate] 里先于任何埋点调用 */
    fun init(context: Context) {
        val app = context.applicationContext
        appContext = app
        appVersion = runCatching {
            app.packageManager.getPackageInfo(app.packageName, 0).versionName
        }.getOrNull() ?: "?"
        val prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        recording = prefs.getBoolean(KEY_RECORDING, false)
        sessionStartAt = prefs.getLong(KEY_SESSION_START, 0L)
        // 上次开录后进程被杀：文件可能还没建起来，补一份头，保证这条记录可读
        if (recording && sessionStartAt > 0L) {
            val file = sessionFile(sessionStartAt)
            if (file != null && !file.exists()) {
                runCatching {
                    file.parentFile?.mkdirs()
                    file.writeText(header(sessionStartAt))
                }
            }
        }
    }

    /** 尽早安装；捕获 Java/Kotlin 未捕获异常，原生崩溃不在此机制覆盖范围内 */
    fun installCrashHandler() {
        synchronized(this) {
            if (crashHandlerInstalled) return
            val previous = Thread.getDefaultUncaughtExceptionHandler()
            Thread.setDefaultUncaughtExceptionHandler { thread, throwable ->
                runCatching { recordCrash(thread, throwable) }
                // 必须交还原 handler，不能吞掉系统默认的崩溃收尾与报告链路
                previous?.uncaughtException(thread, throwable)
            }
            crashHandlerInstalled = true
        }
    }

    fun isRecording(): Boolean = recording

    fun startedAt(): Long = sessionStartAt

    fun startRecording() {
        val context = appContext ?: return
        if (recording) return
        val start = System.currentTimeMillis()
        val file = sessionFile(start) ?: return
        sessionStartAt = start
        recording = true
        // 录制常用于复现崩溃，状态必须同步落盘，重启后才能续录同一条记录
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_RECORDING, true)
            .putLong(KEY_SESSION_START, start)
            .commit()
        runCatching {
            file.parentFile?.mkdirs()
            file.writeText(header(start))
        }
        pruneSessions()
        log("开始录制")
    }

    fun stopRecording() {
        val context = appContext ?: return
        if (!recording) return
        val start = sessionStartAt
        log("停止录制")
        recording = false
        sessionStartAt = 0L
        context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE).edit()
            .putBoolean(KEY_RECORDING, false)
            .putLong(KEY_SESSION_START, 0L)
            .commit()
        runCatching {
            val file = sessionFile(start) ?: return@runCatching
            val text = if (file.exists()) file.readText() else ""
            val footer = FOOTER_PREFIX + stampFormat.format(
                Instant.now().atZone(ZoneId.systemDefault()),
            ) + " · " + eventCountOf(text) + " 行\n"
            file.writeText(nextFileText(text, footer, MAX_CHARS))
        }
    }

    /**
     * 记录一条事件。未在录制中时直接丢弃——平时的普通事件不落盘，
     * 只有用户主动开录的一段时间才进日志。
     */
    fun log(message: String) {
        if (!recording) return
        val file = currentSessionFile() ?: return
        runCatching {
            val line = composeLine(
                eventTimeFormat.format(Instant.now().atZone(ZoneId.systemDefault())),
                message,
            )
            Log.d(TAG, message)
            scope.launch { runCatching { append(file, line) } }
        }
    }

    /** 事件行：`HH:mm:ss.SSS 内容`（同一条录制内只差时刻，日期由文件头给出） */
    internal fun composeLine(time: String, message: String): String = "$time $message\n"

    /**
     * 裁剪策略（纯函数供单测）：超限砍掉旧文前一半保最近；单行超长也兜底截到上限。
     */
    internal fun nextFileText(existing: String, incoming: String, maxChars: Int): String {
        if (existing.isEmpty()) return incoming.takeLast(maxChars)
        val merged = if (existing.length + incoming.length <= maxChars) {
            existing + incoming
        } else {
            existing.takeLast(maxChars / 2) + incoming
        }
        return merged.takeLast(maxChars)
    }

    /** 事件行数：`#` 开头的是元信息，不计入（纯函数供单测） */
    internal fun eventCountOf(text: String): Int =
        text.lineSequence().count { it.isNotBlank() && !it.startsWith("#") }

    /** 崩溃条数：按报告头计数（纯函数供单测） */
    internal fun crashCountOf(text: String): Int =
        text.lineSequence().count { it.startsWith(CRASH_MARKER) }

    /** 从最后一条报告头取崩溃时刻；无崩溃或格式异常返回 0（纯函数供单测） */
    internal fun lastCrashAtOf(text: String): Long {
        val line = text.lineSequence().lastOrNull { it.startsWith(CRASH_MARKER) } ?: return 0L
        val stamp = line.removePrefix(CRASH_MARKER).trim().removeSuffix("=====").trim()
        return runCatching {
            LocalDateTime.parse(stamp, stampFormat)
                .atZone(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli()
        }.getOrDefault(0L)
    }

    /** 从文件尾部的结束行取结束时刻；没有结束行返回 0（纯函数供单测） */
    internal fun endAtOf(text: String): Long {
        val line = text.lineSequence().lastOrNull { it.startsWith(FOOTER_PREFIX) } ?: return 0L
        val stamp = line.removePrefix(FOOTER_PREFIX).substringBefore(" ·").trim()
        return runCatching {
            LocalDateTime.parse(stamp, stampFormat)
                .atZone(ZoneId.systemDefault())
                .toInstant()
                .toEpochMilli()
        }.getOrDefault(0L)
    }

    /** 崩溃报告格式保持纯文本，邮件或 Issue 里可直接粘贴（纯函数供单测） */
    internal fun formatCrashReport(
        time: String,
        version: String,
        device: String,
        android: String,
        thread: String,
        stackTrace: String,
    ): String = buildString {
        appendLine("$CRASH_MARKER $time =====")
        appendLine("应用版本：$version")
        appendLine("设备：$device")
        appendLine("系统：$android")
        appendLine("线程：$thread")
        append(stackTrace.take(MAX_STACK_CHARS).trimEnd())
        appendLine()
        appendLine("===== 崩溃记录结束 =====")
    }

    private fun header(startAt: Long): String = buildString {
        appendLine("# i记 诊断日志")
        appendLine("# 开始：" + stampFormat.format(
            Instant.ofEpochMilli(startAt).atZone(ZoneId.systemDefault()),
        ))
        appendLine("# 版本：$appVersion · ${Build.MANUFACTURER} ${Build.MODEL} · Android ${Build.VERSION.RELEASE}（API ${Build.VERSION.SDK_INT}）")
    }

    private fun recordCrash(thread: Thread, throwable: Throwable) {
        val file = crashFile() ?: return
        val stack = StringWriter().also { writer ->
            PrintWriter(writer).use { throwable.printStackTrace(it) }
        }.toString()
        val report = formatCrashReport(
            time = stampFormat.format(Instant.now().atZone(ZoneId.systemDefault())),
            version = appVersion,
            device = "${Build.MANUFACTURER} ${Build.MODEL}",
            android = "${Build.VERSION.RELEASE}（API ${Build.VERSION.SDK_INT}）",
            thread = thread.name,
            stackTrace = stack,
        )
        // 崩溃后进程随时会被杀，不能 launch 到协程里等调度
        synchronized(crashLock) {
            file.parentFile?.mkdirs()
            val existing = if (file.exists()) file.readText() else ""
            file.writeText(nextFileText(existing, report, CRASH_MAX_CHARS))
        }
    }

    private suspend fun append(file: File, line: String) {
        appendMutex.withLock {
            file.parentFile?.mkdirs()
            val existing = if (file.exists()) file.readText() else ""
            file.writeText(nextFileText(existing, line, MAX_CHARS))
        }
    }

    private fun dir(): File? = appContext?.let { File(it.filesDir, DIR) }

    private fun sessionFile(startAt: Long): File? =
        dir()?.let { File(it, "$SESSION_PREFIX$startAt$SESSION_EXT") }

    private fun currentSessionFile(): File? =
        if (sessionStartAt > 0L) sessionFile(sessionStartAt) else null

    /** 页面一次性读取的聚合快照，避免逐个 getter 反复扫目录 */
    data class Snapshot(
        val sessions: List<Session>,
        val recording: Boolean,
        val startedAt: Long,
        val crashCount: Int,
        val crashSize: Long,
        /** 最近一次崩溃的时刻；0 = 解析失败或暂无崩溃 */
        val lastCrashAt: Long,
    )

    fun snapshot(): Snapshot {
        val crashText = runCatching {
            crashFile()?.takeIf { it.exists() }?.readText()
        }.getOrNull().orEmpty()
        return Snapshot(
            sessions = sessions(),
            recording = recording,
            startedAt = sessionStartAt,
            crashCount = crashCountOf(crashText),
            crashSize = crashSizeBytes(),
            lastCrashAt = lastCrashAtOf(crashText),
        )
    }

    /** 录制记录，最新的在前 */
    fun sessions(): List<Session> = runCatching {
        val files = dir()?.listFiles { file ->
            file.name.startsWith(SESSION_PREFIX) && file.name.endsWith(SESSION_EXT)
        }.orEmpty()
        files.mapNotNull { file ->
            val start = file.name.removePrefix(SESSION_PREFIX).removeSuffix(SESSION_EXT)
                .toLongOrNull() ?: return@mapNotNull null
            val text = runCatching { file.readText() }.getOrNull() ?: ""
            Session(
                startAt = start,
                endAt = endAtOf(text),
                eventCount = eventCountOf(text),
                sizeBytes = file.length(),
                file = file,
            )
        }.sortedByDescending { it.startAt }
    }.getOrDefault(emptyList())

    fun readSession(session: Session, maxChars: Int = 100_000): String = runCatching {
        session.file.takeIf { it.exists() }?.readText()?.takeLast(maxChars).orEmpty()
    }.getOrDefault("")

    fun deleteSession(session: Session) {
        scope.launch { runCatching { session.file.takeIf { it.exists() }?.delete() } }
    }

    /** 只留最近 [MAX_SESSIONS] 条，避免日志无限占地 */
    private fun pruneSessions() {
        runCatching {
            val all = sessions()
            all.drop(MAX_SESSIONS).forEach { it.file.delete() }
        }
    }

    fun crashFile(): File? = dir()?.let { File(it, CRASH_FILE_NAME) }

    fun crashSizeBytes(): Long = crashFile()?.takeIf { it.exists() }?.length() ?: 0L

    /** 崩溃条数：按报告头计数 */
    fun crashCount(): Int = runCatching {
        val text = crashFile()?.takeIf { it.exists() }?.readText() ?: return@runCatching 0
        crashCountOf(text)
    }.getOrDefault(0)

    fun readCrashText(maxChars: Int = 100_000): String = runCatching {
        crashFile()?.takeIf { it.exists() }?.readText()?.takeLast(maxChars).orEmpty()
    }.getOrDefault("")

    fun clearCrash() {
        scope.launch {
            runCatching {
                synchronized(crashLock) { crashFile()?.takeIf { it.exists() }?.delete() }
            }
        }
    }
}
