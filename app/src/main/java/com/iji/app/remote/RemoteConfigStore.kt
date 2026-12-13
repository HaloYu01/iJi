package com.iji.app.remote

import android.content.Context
import com.iji.app.data.repository.SettingsRepository
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * 远程配置的进程级状态（§9.2.2）：启动后台拉一次、进赞赏页再拉一次，失败静默。
 *
 * 三级数据源：本会话新拉 → 上次成功落盘的缓存 → 页面内置数据；Store 只负责前两级，
 * 兜底红线（§7.3 第 19 条）——绝不写死「已同步」，缓存与否由 [State.synced] 如实交给 UI 标注。
 */
object RemoteConfigStore {

    private const val KEY_CONFIG_JSON = "remote_config_json"
    private const val KEY_FETCHED_AT_MS = "remote_config_fetched_at"
    private const val KEY_READ_ANNOUNCEMENTS = "announcement_read_ids"

    data class State(
        /** 最近一次可用配置（本会话拉到的或上次落盘的）；null = 从没拿到过，页面用内置 */
        val content: RemoteConfigContent? = null,
        /** 该配置的获取时刻（epoch ms），0/未知为 null */
        val fetchedAt: Long? = null,
        /** 本进程内成功联网过；false 时 content 一定是缓存 */
        val synced: Boolean = false,
    )

    private val _state = MutableStateFlow(State())
    val state: StateFlow<State> = _state.asStateFlow()

    private val refreshMutex = Mutex()

    @Volatile
    private var restored = false

    /** 上次成功配置从 DataStore 拉回内存；SettingsRepository 已 warmUp，只碰缓存不碰磁盘 */
    fun restore(context: Context) {
        if (restored) return
        restored = true
        val json = SettingsRepository.getString(context, KEY_CONFIG_JSON)
        if (json.isBlank()) return
        val content = (RemoteConfigParser.parse(json) as? RemoteConfigResult.Success)?.content ?: return
        _state.value = State(
            content = content,
            fetchedAt = SettingsRepository.getString(context, KEY_FETCHED_AT_MS).toLongOrNull(),
            synced = false,
        )
    }

    /** 联网拉取并落盘；mutex 防启动与进页并发重复请求。失败保留现状（缓存/内置），不清空已有数据 */
    suspend fun refresh(context: Context) {
        restore(context)
        refreshMutex.withLock {
            when (val result = RemoteConfigFetcher.fetch()) {
                is RemoteConfigResult.Success -> {
                    val at = System.currentTimeMillis()
                    SettingsRepository.setString(context, KEY_CONFIG_JSON, result.raw)
                    SettingsRepository.setString(context, KEY_FETCHED_AT_MS, at.toString())
                    _state.value = State(content = result.content, fetchedAt = at, synced = true)
                }
                is RemoteConfigResult.Failure -> Unit
            }
        }
    }

    fun isAnnouncementRead(context: Context, id: String): Boolean =
        id in SettingsRepository.getStringSet(context, KEY_READ_ANNOUNCEMENTS)

    /** 确认与关闭弹窗都算已读：公告是单向通知，没有「稍后再提醒」的诉求 */
    fun markAnnouncementRead(context: Context, id: String) {
        val ids = SettingsRepository.getStringSet(context, KEY_READ_ANNOUNCEMENTS) + id
        SettingsRepository.setStringSet(context, KEY_READ_ANNOUNCEMENTS, ids)
    }
}
