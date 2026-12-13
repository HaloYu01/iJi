package com.iji.app.remote

import org.json.JSONObject

/** 远端赞赏名单条目（金额单位分），与内置 DonationRecord 同构，便于展示层直接换算 */
data class RemoteDonationRecord(
    val name: String,
    val amountCents: Long,
    val date: String?,
    val note: String?,
)

/**
 * 远端赞赏数据块。records 是**权威名单**：空表也生效（管理端清空 = 用户端清空）；
 * 整块缺失（null）才回落内置数据。
 */
data class RemoteDonations(
    val qrUrl: String?,
    val records: List<RemoteDonationRecord>,
)

/** 应用内公告；id 用于已读判定，换内容必须换 id */
data class RemoteAnnouncement(
    val id: String,
    val title: String,
    val body: String,
    val date: String?,
)

/** 开发进度条目（排期页用）：status 已归一化为 [RoadmapStatus] 四态 */
data class RemoteRoadmapItem(
    val phase: String?,
    val title: String,
    val status: String,
    val detail: String?,
)

/** 远端开发进度块；整块缺失 = 页面如实提示未下发 */
data class RemoteRoadmap(val items: List<RemoteRoadmapItem>)

/** 开发进度状态四态与宽松归一化：管理台下拉保证合法，手改 JSON 的中英文别名也兜得住 */
object RoadmapStatus {
    const val DONE = "done"
    const val DOING = "doing"
    const val READY = "ready"
    const val PLAN = "plan"

    /** 未知 / 缺省一律回落「规划中」：宁多显示一条，不静默丢条目 */
    fun normalize(raw: String?): String {
        val v = raw?.trim()?.lowercase().orEmpty()
        if (v.isEmpty()) return PLAN
        if (v == DONE || v == "已完成" || v == "已上线" || v == "已发版") return DONE
        if (v == READY || v == "待发版") return READY
        if (v == DOING || v == "开发中" || v == "进行中" || v == "in_progress" || v == "inprogress") return DOING
        return PLAN
    }

    fun label(status: String): String = when (status) {
        DONE -> "已发版"
        DOING -> "开发中"
        READY -> "待发版"
        else -> "规划中"
    }
}

/** 一次成功解析的远程配置 */
data class RemoteConfigContent(
    val updatedAt: String?,
    val donations: RemoteDonations?,
    val announcement: RemoteAnnouncement?,
    val roadmap: RemoteRoadmap? = null,
)

sealed interface RemoteConfigResult {
    /** raw 为接口原文，Store 原样落盘作为下次离线兜底 */
    data class Success(val content: RemoteConfigContent, val raw: String) : RemoteConfigResult

    /** 拉取/解析失败，reason 仅供诊断日志；UI 一律走兜底，不展示技术细节 */
    data class Failure(val reason: String) : RemoteConfigResult
}

object RemoteConfigParser {

    /** 客户端支持的配置结构版本；管理端加字段不影响老客户端，改语义必须升版 */
    const val SUPPORTED_SCHEMA_VERSION = 1

    /** 纯函数解析（可脱离 Android 单测）：坏行剔除、公告坏块只影响公告本身 */
    fun parse(json: String): RemoteConfigResult {
        val obj = runCatching { JSONObject(json.trim()) }.getOrElse {
            return RemoteConfigResult.Failure("配置不是有效 JSON")
        }
        if (obj.optInt("schemaVersion", -1) != SUPPORTED_SCHEMA_VERSION) {
            return RemoteConfigResult.Failure("配置 schema 版本不受支持（需要 $SUPPORTED_SCHEMA_VERSION）")
        }
        return RemoteConfigResult.Success(
            RemoteConfigContent(
                updatedAt = obj.optString("updatedAt").takeIf { it.isNotBlank() },
                donations = parseDonations(obj.optJSONObject("donations")),
                announcement = parseAnnouncement(obj.optJSONObject("announcement")),
                roadmap = parseRoadmap(obj.optJSONObject("roadmap")),
            ),
            raw = json.trim(),
        )
    }

    /** records 数组缺失 = 该块未下发（回落内置）；块存在但坏行只剔除不整体作废 */
    private fun parseDonations(block: JSONObject?): RemoteDonations? {
        block ?: return null
        val arr = block.optJSONArray("records") ?: return null
        val records = buildList {
            for (i in 0 until arr.length()) {
                val row = arr.optJSONObject(i) ?: continue
                val name = row.optString("name").trim()
                val amount = row.optLong("amount", 0L)
                if (name.isEmpty() || amount <= 0L) continue
                add(
                    RemoteDonationRecord(
                        name = name,
                        amountCents = amount,
                        date = row.optString("date").takeIf { it.isNotBlank() },
                        note = row.optString("note").takeIf { it.isNotBlank() },
                    ),
                )
            }
        }
        return RemoteDonations(
            qrUrl = block.optString("qrUrl").takeIf { it.isNotBlank() },
            records = records,
        )
    }

    /** 公告缺 id/标题/正文任一项即视为无效，当作无公告处理，不拖垮名单数据 */
    private fun parseAnnouncement(block: JSONObject?): RemoteAnnouncement? {
        block ?: return null
        val id = block.optString("id").trim()
        val title = block.optString("title").trim()
        val body = block.optString("body").trim()
        if (id.isEmpty() || title.isEmpty() || body.isEmpty()) return null
        return RemoteAnnouncement(
            id = id,
            title = title,
            body = body,
            date = block.optString("date").takeIf { it.isNotBlank() },
        )
    }

    /** 开发进度块缺 items = 未下发；标题非空即保留，坏行剔除 */
    private fun parseRoadmap(block: JSONObject?): RemoteRoadmap? {
        block ?: return null
        val arr = block.optJSONArray("items") ?: return null
        val items = buildList {
            for (i in 0 until arr.length()) {
                val row = arr.optJSONObject(i) ?: continue
                val title = row.optString("title").trim()
                if (title.isEmpty()) continue
                add(
                    RemoteRoadmapItem(
                        phase = row.optString("phase").takeIf { it.isNotBlank() },
                        title = title,
                        status = RoadmapStatus.normalize(row.optString("status")),
                        detail = row.optString("detail").takeIf { it.isNotBlank() },
                    ),
                )
            }
        }
        return RemoteRoadmap(items = items)
    }
}

/** 赞赏数据的展示来源：远端（本会话新拉或上次缓存）或内置兜底 */
sealed interface DonationSource {
    data object BuiltIn : DonationSource

    /** stale = 来自上次落盘缓存（本次进程未成功联网），UI 据此如实标注 */
    data class Remote(
        val records: List<RemoteDonationRecord>,
        val qrUrl: String?,
        val fetchedAt: Long,
        val stale: Boolean,
    ) : DonationSource
}

object DonationSourceResolver {

    /** 纯函数回落判定：配置里有名单块就用远端，否则内置；同步与否只影响 stale 标注 */
    fun resolve(synced: Boolean, content: RemoteConfigContent?, fetchedAt: Long?): DonationSource {
        val donations = content?.donations ?: return DonationSource.BuiltIn
        return DonationSource.Remote(
            records = donations.records,
            qrUrl = donations.qrUrl,
            fetchedAt = fetchedAt ?: 0L,
            stale = !synced,
        )
    }
}
