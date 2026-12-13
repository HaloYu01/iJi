package com.iji.app.remote

import android.util.Log
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import java.io.InterruptedIOException
import java.util.concurrent.TimeUnit

/**
 * 拉取管理平台下发的远程配置（赞赏数据 + 公告，§9.2.2）。
 *
 * 网络口径与 `UpdateChecker` 一致（4 秒三超时、UA 标明应用身份）；检查更新模块不动，
 * 本接口只服务内容下发，与版本检查互不相干。
 */
object RemoteConfigFetcher {

    /**
     * 管理平台 config.json 地址（Gitee raw 匿名直链）：管理台编辑生成 JSON 后，
     * 在 Gitee 网页更新 remote-config/config.json 即生效，App 无需发版。
     * 仓库当前未公开 / 文件未传时此地址 404，客户端按兜底口径回落内置数据。
     */
    const val ENDPOINT = "https://gitee.com/HaloYu01/iJi-release/raw/master/remote-config/config.json"

    private const val TAG = "RemoteConfigFetcher"
    private const val USER_AGENT = "iJi-RemoteConfig"

    private val client: OkHttpClient by lazy {
        OkHttpClient.Builder()
            .connectTimeout(4, TimeUnit.SECONDS)
            .readTimeout(4, TimeUnit.SECONDS)
            .callTimeout(4, TimeUnit.SECONDS)
            .build()
    }

    suspend fun fetch(): RemoteConfigResult = withContext(Dispatchers.IO) {
        if (ENDPOINT.isBlank()) return@withContext RemoteConfigResult.Failure("管理平台地址未配置")
        runCatching {
            client.newCall(
                Request.Builder()
                    .url(ENDPOINT)
                    .header("User-Agent", USER_AGENT)
                    .header("Accept", "application/json")
                    .build(),
            ).execute().use { resp ->
                if (resp.isSuccessful) {
                    RemoteConfigParser.parse(resp.body?.string().orEmpty())
                } else {
                    RemoteConfigResult.Failure("配置接口返回 HTTP ${resp.code}")
                }
            }
        }.getOrElse { t ->
            Log.w(TAG, "拉取远程配置失败", t)
            RemoteConfigResult.Failure(
                if (t is InterruptedIOException) "请求超时（4 秒）" else (t.message ?: t.javaClass.simpleName),
            )
        }
    }
}
