package com.iji.app.update

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.json.JSONObject
import java.io.InterruptedIOException
import java.util.concurrent.TimeUnit

/**
 * 检查更新（真实联网，双源并发：GitHub 与 Gitee 的 Release latest 接口，见 [feeds]）。
 *
 * 两家的 Releases 接口同构（Gitee API v5 与 GitHub API 字段一致）：
 * ```
 * {"tag_name":"v1.2.0","body":"更新日志","assets":[{"name":"…apk","size":…,"browser_download_url":"…"}]}
 * ```
 * - 版本号取 `tag_name`，统一 **x.x.x**（三段数字），允许可选的 `v` 前缀；比较时按段转数字，
 *   避免 `1.10.0` 被字符串比较判成比 `1.9.9` 旧。不要拿 versionCode 直接比，
 *   因为远端只给 versionName，安装前才用 versionCode 校验待装包。
 * - 下载地址从 `assets` 附件里挑 `.apk`（Release 可能附带校验文件等），是不透明直链：
 *   两源附件都会 302 到自家 CDN，由 OkHttp 自动跟随，后续换 R2 / 任意 CDN 都不需要改客户端。
 * - 双源并发请求（单源 4 秒 callTimeout，整体耗时约等于最慢一路；启动检查一天一次 + 手动点击，
 *   远低于 GitHub 未鉴权接口 60 次/小时的限频），结论由 [merge] 合成：任一源给出可用版本
 *   就采用**版本号更新的那个**（一边先发版、另一边同步慢也不会漏报），一成一败用成功的一路，
 *   两个都失败才报错并合并各自原因。
 */
object UpdateChecker {

    /** 内置更新源（latest release 接口）；换源 / 增删源只需改这两个常量与 [feeds]，界面不提供覆盖入口 */
    const val GITHUB_FEED = "https://api.github.com/repos/HaloYu01/iJi/releases/latest"
    const val GITEE_FEED = "https://gitee.com/api/v5/repos/HaloYu01/iJi-release/releases/latest"

    /** 网络/接口异常时给用户的统一兜底提示 */
    const val FAILURE_HINT = "检查更新失败，请稍后重试"

    /** 单个更新源：[label] 用于失败原因前缀，[url] 为 latest release 接口 */
    internal data class Feed(val label: String, val url: String)

    /** 双源顺序即并列时的优先序：两源版本号相同时取前者 */
    internal val feeds = listOf(
        Feed("GitHub", GITHUB_FEED),
        Feed("Gitee", GITEE_FEED),
    )

    data class UpdateInfo(
        /** 远端版本号，x.x.x（已去掉可选的 v 前缀） */
        val version: String,
        /** 更新日志原文（Release 的 body 字段） */
        val notes: String,
        /** 安装包直链，不透明：任何 CDN / Release 附件地址都能直接用 */
        val downloadUrl: String,
        /** 接口给的文件名，仅用于展示与排障；落盘文件名按 version 生成，避免路径注入 */
        val fileName: String,
        /** 可选：接口声明的字节数 */
        val sizeBytes: Long? = null,
        /** 可选：接口声明的 SHA-256（64 位十六进制） */
        val sha256: String? = null,
        /** 可选：另一更新源同版本安装包的直链；主直链下载失败时自动换源重试用 */
        val altDownloadUrl: String? = null,
    ) {
        val hasApk: Boolean get() = downloadUrl.isNotBlank()
    }

    sealed interface CheckResult {
        /** 已是最新版本 */
        data object UpToDate : CheckResult

        /** 有新版本 */
        data class Available(val info: UpdateInfo) : CheckResult

        /** 检查失败：带上可直接读给用户的原因 */
        data class Failed(val reason: String) : CheckResult
    }

    /** 双源并发查询并合成结论；两个源同时问，整体耗时约等于最慢一路 */
    suspend fun check(currentVersion: String): CheckResult = withContext(Dispatchers.IO) {
        val results = coroutineScope {
            feeds.map { feed -> async { fetch(feed, currentVersion) } }.awaitAll()
        }
        merge(feeds.zip(results))
    }

    /**
     * 合成双源结论（纯函数，可脱离 Android 单测）：
     * 任一源有可用版本 → 取版本号最大的（同版本取靠前的源）；无可用版本但任一源确认已最新 →
     * 已最新（可达的那一路就是权威结论，失败的一路多半是限频 / 网络抖动）；
     * 两个都失败才报错，逐源列出原因，统一带 [FAILURE_HINT] 前缀。
     */
    internal fun merge(results: List<Pair<Feed, CheckResult>>): CheckResult {
        val available = results.mapNotNull { (_, r) -> r as? CheckResult.Available }
        if (available.isNotEmpty()) {
            // reduce 只在 next 更新时换人：版本并列保序，不因源顺序抖动
            val best = available.reduce { acc, next ->
                if (isNewer(next.info.version, acc.info.version)) next else acc
            }
            // 同版本另一源的直链留作下载备用；版本不同步时另一源没有同一个包，不设备用
            val alt = available.firstOrNull { it !== best && it.info.version == best.info.version }
            return best.copy(info = best.info.copy(altDownloadUrl = alt?.info?.downloadUrl))
        }
        if (results.any { it.second == CheckResult.UpToDate }) return CheckResult.UpToDate
        val reasons = results.joinToString("\n") { (feed, r) ->
            "${feed.label}：${(r as CheckResult.Failed).reason}"
        }
        return CheckResult.Failed("$FAILURE_HINT\n$reasons")
    }

    /** 查一个源：HTTP 成功走解析，网络异常翻成人话；失败只带具体原因，兜底文案由 [merge] 统一加 */
    private suspend fun fetch(feed: Feed, currentVersion: String): CheckResult {
        val result = runCatching {
            client.newCall(
                Request.Builder()
                    .url(feed.url)
                    // GitHub API 对无 User-Agent 的请求回 403；OkHttp 有默认值，显式标明应用身份更稳
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "application/json")
                    .build(),
            ).execute().use { resp ->
                if (resp.isSuccessful) {
                    parseFeed(resp.body?.string().orEmpty(), currentVersion)
                } else {
                    CheckResult.Failed(httpFailureReason(resp.code))
                }
            }
        }.getOrElse { t ->
            Log.w(TAG, "检查更新失败（${feed.label}）", t)
            CheckResult.Failed(
                if (t is InterruptedIOException) "请求超时（4 秒）" else (t.message ?: t.javaClass.simpleName),
            )
        }
        return result
    }

    /** 把 HTTP 状态码翻译成可照着处理的原因 */
    internal fun httpFailureReason(code: Int): String = when (code) {
        403 -> "更新源拒绝请求（HTTP 403，多为触发限频）"
        404 -> "更新源不存在（HTTP 404）"
        429 -> "更新服务请求过于频繁（HTTP 429）"
        in 500..599 -> "更新服务暂时不可用（HTTP $code）"
        else -> "更新源返回 HTTP $code"
    }

    /**
     * 解析更新源返回（纯函数，可脱离 Android 单测）：GitHub / Gitee 通用的 Releases 协议
     * （tag_name / assets）。非 x.x.x 版本号、缺下载地址都如实报错。
     */
    fun parseFeed(json: String, currentVersion: String): CheckResult {
        val obj = runCatching { JSONObject(json.trim()) }.getOrNull()
            ?: return CheckResult.Failed("更新源返回的不是 JSON")

        val rawVersion = obj.optString("tag_name").trim()
        if (rawVersion.isEmpty()) return CheckResult.Failed("更新源返回里没有版本号字段")
        val version = rawVersion.removePrefix("v").removePrefix("V")
        if (!VERSION_PATTERN.matches(version)) {
            return CheckResult.Failed("版本号应为 x.x.x 格式，实际：$rawVersion")
        }
        if (!isNewer(version, currentVersion)) return CheckResult.UpToDate

        val assets = obj.optJSONArray("assets")
        var downloadUrl = ""
        var fileName = ""
        var sizeBytes = 0L
        if (assets != null) {
            for (i in 0 until assets.length()) {
                val asset = assets.optJSONObject(i) ?: continue
                val url = asset.optString("browser_download_url").trim()
                if (url.isEmpty()) continue
                val name = asset.optString("name").trim()
                val isApk = name.endsWith(".apk", ignoreCase = true)
                // 首选 .apk 附件；Release 只挂了别的文件时记住第一个附件兜底
                if (isApk || downloadUrl.isEmpty()) {
                    downloadUrl = url
                    fileName = name
                    sizeBytes = asset.optLong("size", 0L)
                    if (isApk) break
                }
            }
        }
        if (downloadUrl.isEmpty()) return CheckResult.Failed("更新源没有提供下载地址")

        return CheckResult.Available(
            UpdateInfo(
                version = version,
                notes = obj.optString("body").trim(),
                downloadUrl = downloadUrl,
                fileName = fileName,
                sizeBytes = sizeBytes.takeIf { it > 0L },
                // 两源接口都不提供哈希，安装前校验按无哈希路径走（versionCode 校验不受影响）
                sha256 = null,
            ),
        )
    }

    /**
     * 远端版本是否比当前版本新：逐段比较数字，
     * `1.10.0 > 1.9.9` 这种按字符串比会错的场景也正确。
     */
    fun isNewer(remote: String, current: String): Boolean {
        val r = versionParts(remote)
        val c = versionParts(current)
        for (i in 0 until maxOf(r.size, c.size)) {
            val a = r.getOrElse(i) { 0 }
            val b = c.getOrElse(i) { 0 }
            if (a != b) return a > b
        }
        return false
    }

    private fun versionParts(v: String): List<Int> = v.trim()
        .removePrefix("v")
        .removePrefix("V")
        .substringBefore('-')
        .substringBefore('+')
        .split('.')
        .map { it.takeWhile(Char::isDigit).toIntOrNull() ?: 0 }

    /** 严格 x.x.x：三段纯数字，避免 `1.0.0Beta` 被截成 [1,0,0] 后误判 */
    private val VERSION_PATTERN = Regex("""^\d+\.\d+\.\d+$""")

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .callTimeout(4, TimeUnit.SECONDS)
            .build()
    }

    private const val TAG = "UpdateChecker"
    private const val USER_AGENT = "iJi-UpdateChecker"
}
