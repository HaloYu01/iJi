package com.iji.app.autorecord

import android.app.NotificationManager
import android.content.Context
import android.os.SystemClock
import android.util.Log
import com.iji.app.accessibility.AutoBookkeepingPrefs
import com.iji.app.accessibility.BillConfirmReceiver
import com.iji.app.accessibility.CapturePreferences
import com.google.android.accessibility.selecttospeak.SelectToSpeakService
import com.iji.app.ai.BillDraft
import com.iji.app.budget.NotificationHelper
import com.iji.app.data.db.DbProvider

import com.iji.app.data.repository.LedgerSelection
import com.iji.app.data.repository.SettingsRepository
import com.iji.app.data.model.TransactionType
import com.iji.app.ui.Routes
import com.iji.app.ui.components.categoryNotificationIcon
import com.iji.app.ui.overlay.BillOverlay
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Locale
import java.util.concurrent.atomic.AtomicReference
import kotlin.math.abs
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 自动记账的结果处理层：去重、富化、记录与投递，页面识别与通知共用。
 * 页面识别弹悬浮窗，通知只发系统通知进面板；两条都先确认后入账，同额同向 90s 内合并。
 */
object AutoRecordStore {

    private const val TAG = "AutoRecordStore"
    private const val KEY_RECENT = "auto_record_recent"
    private const val KEY_LAST_HIT = "auto_record_last_hit"
    private const val KEY_UNMATCHED = "auto_record_unmatched_asset"
    /** 最近记录保留条数：识别记录页要能翻历史，6 条只够主页预览 */
    private const val MAX_RECENT = 50
    /** 同一笔账单的重复判定窗口：页面内容变化事件会连发多次，钱迹用 120s */
    private const val DEDUP_WINDOW_MS = 120_000L
    /** 跨进程的重复窗口：杀进程重开后 60s 内同指纹不再重复记（钱迹的 DB 60s 等价物） */
    private const val PERSIST_WINDOW_MS = 60_000L

    /** 记录来源渠道：页面侧（节点/识屏）与通知侧共用一份记录池，靠它区分 */
    const val CHANNEL_AUTO = "auto"
    const val CHANNEL_NOTIFY = "notify"

    /** 跨渠道合并窗口：两条链路可能任一先到，90s 覆盖两种顺序；窗口外视为两笔真实消费 */
    private const val CROSS_CHANNEL_WINDOW_MS = 90_000L

    /** 通知草稿的合成页面类型：只作记录标记，不参与节点规则匹配 */
    private const val PAGE_NOTIFY = "notification"

    /** 半自动识屏刚出的结果（只在内存留窗口）：它不写记录池，靠这份清单参与跨渠道合并 */
    private data class PageHit(val at: Long, val amountCents: Long, val income: Boolean)

    private val pageHits = object : LinkedHashMap<Long, PageHit>(16, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, PageHit>?): Boolean =
            size > 32
    }

    /** key → 最近命中时刻（elapsedRealtime）；LRU 上限防止长时间运行后无限增长 */
    private val hits = object : LinkedHashMap<String, Long>(32, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<String, Long>?): Boolean =
            size > 64
    }

    data class Entry(
        val at: Long,
        val platform: String,
        val amountCents: Long,
        val income: Boolean,
        val status: String,
        /** 匹配到的本机账户；空表示没匹配上（确认卡里由用户手选） */
        val account: String = "",
        /** 识别指纹：确认后回写「已确认」；旧数据没有，回写时退化为同平台同金额匹配 */
        val key: String = "",
        /** 账单本身的交易时间（毫秒）；0 = 页面没给出时间，只能按识别时刻算 */
        val timeMillis: Long = 0L,
        /** 识别时算出的分类：点开记录进记账面板要靠它预填 */
        val categoryId: String = "",
        /** 备注 / 商户：面板预填用 */
        val note: String = "",
        /** 来源渠道：[CHANNEL_AUTO]（页面识别）/ [CHANNEL_NOTIFY]（支付通知） */
        val channel: String = CHANNEL_AUTO,
    )

    /** 通知解析结果（不依赖 Accessibility）；[platform] 用 AutoPlatforms 口径以便复用账户映射 */
    data class NotifyDraft(
        val packageName: String,
        val platform: String,
        val amountCents: Long,
        val income: Boolean,
        val merchant: String,
        val accountHint: String,
        /** 通知来源的展示名（如「微信支付」），备注模板的 `{来源}` 用它 */
        val sourceLabel: String = "",
    )

    /** 通知富化结果：提示与记账面板共用这一份，避免两处账户/分类不一致 */
    data class NotifyPrepared(
        val key: String = "",
        val account: String = "",
        val categoryId: String = "",
        val note: String = "",
        val ledgerId: String = "",
        /** 页面侧已识别同一笔：并进那条记录，不再单独提示 */
        val mergedIntoPage: Boolean = false,
    )

    /** 重复判定的结果：放行 / 标注后仍确认 / 直接丢弃 */
    enum class DupDecision { NONE, SUSPECT, DROP }

    /**
     * 通知模式下待确认的那笔全自动账单（仅内存，进程被杀即当作没识别过，与识屏草稿同口径）：
     * 通知 / 大岛按钮「保存」从这里取。
     */
    data class PendingConfirm(val bill: BillDraft, val ledgerId: String, val draft: AutoBillDraft)

    /** 投递跑主线程、按钮接收端跑 IO 线程，靠原子引用交接 */
    private val pendingConfirm = AtomicReference<PendingConfirm?>(null)

    /**
     * 投递用的应用级作用域。
     *
     * **不绑定无障碍服务**：服务会被系统反复销毁重建，`onDestroy` 取消自己的
     * scope 之后，排在旧实例上的投递会「命中却不弹窗」（真机日志 `scopeActive=false`）。
     * 识别结果属于应用级事件，不该因为服务重建而丢失。
     */
    private val deliverScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

    /**
     * 展示级去重窗口：同一笔账单在这段时间内只弹一次确认卡。
     *
     * 支付宝有 fast(160ms) + main(450ms) 两条独立通道，页面在 160ms 就渲染完成时
     * 两条通道都会命中并各弹一次（真机日志里能看到连续两次 `shown=true`，
     * 第二次还带着「疑似重复」标注）。查重策略为「标注」时不会拦截，必须在展示层再挡一道。
     */
    private const val SHOWN_DEDUP_MS = 8_000L

    /** dedupKey → 最近一次真正弹窗的时刻（LRU 上限 32，防止长期运行堆积） */
    private val lastShownAt = LinkedHashMap<String, Long>(16, 0.75f, true)

    /**
     * 异步投递一笔识别结果：查重 → 悬浮窗 / 通知。
     *
     * 从识别线程直接调用即可，内部负责切主线程弹窗；整条链路留痕，
     * 真机上「识别到了却没弹窗」能一眼分清是被去重拦了、查重异常，还是悬浮窗加不上。
     */
    fun deliverDetected(context: Context, draft: AutoBillDraft) {
        val ctx = context.applicationContext
        val dedupKey = draft.dedupKey
        val now = SystemClock.elapsedRealtime()
        synchronized(lastShownAt) {
            val prev = lastShownAt[dedupKey]
            if (prev != null && now - prev < SHOWN_DEDUP_MS) {
                AutoDiag.log(
                    ctx,
                    "deliver",
                    "同笔 ${SHOWN_DEDUP_MS / 1000}s 内已弹过窗，跳过 amount=${draft.amountCents}",
                )
                deliverScope.launch { BillOverlay.dismissLoading() }
                return
            }
        }
        AutoDiag.log(ctx, "deliver", "入队 ${draft.platform}/${draft.pageType} amount=${draft.amountCents}")
        deliverScope.launch {
            BillOverlay.showLoading(ctx, auto = true)
            // 整条投递链路兜底：任一环节异常都不能让协程静默死掉（否则识别到也不弹窗）
            try {
                val decision = checkDuplicate(ctx, draft)
                AutoDiag.log(ctx, "deliver", "查重 ${decision.name}")
                val shown = when (decision) {
                    DupDecision.DROP -> false
                    DupDecision.SUSPECT -> deliver(ctx, draft, suspect = true)
                    DupDecision.NONE -> deliver(ctx, draft)
                }
                // 只有真的弹出来才记：被去重/DROP 的情况不该占用展示窗口
                if (shown) {
                    synchronized(lastShownAt) {
                        lastShownAt[dedupKey] = SystemClock.elapsedRealtime()
                        if (lastShownAt.size > 32) lastShownAt.remove(lastShownAt.keys.first())
                    }
                }
                AutoDiag.log(ctx, "deliver", "完成 shown=$shown")
            } catch (t: Throwable) {
                AutoDiag.log(
                    ctx,
                    "deliver",
                    "投递异常 ${t.javaClass.simpleName}: ${t.message}",
                )
                Log.w(TAG, "投递异常", t)
            } finally {
                BillOverlay.dismissLoading()
            }
        }
    }

    /** 通知入口：富化 → 跨渠道合并 → 写记录 → 提示；跑在应用级作用域，服务销毁不丢提示 */
    fun deliverNotification(
        context: Context,
        draft: NotifyDraft,
        onPrompt: (NotifyPrepared) -> Unit,
    ) {
        val ctx = context.applicationContext
        deliverScope.launch {
            val prepared = runCatching { prepareNotification(ctx, draft) }
                .getOrElse {
                    AutoDiag.log(ctx, "notify", "富化失败 ${it.javaClass.simpleName}: ${it.message}")
                    Log.w(TAG, "通知账单富化失败", it)
                    // 富化失败也不能吞掉这一笔：退回原始提示，账户与分类交给面板兜底
                    NotifyPrepared(note = notificationNote(ctx, draft))
                }
            if (prepared.mergedIntoPage) return@launch
            // 富化期间用户可能刚关掉通知记账：记录保留，但不再打扰
            if (!AutoBookkeepingPrefs.notifyEnabled(ctx)) return@launch
            onPrompt(prepared)
        }
    }

    private fun notificationNote(context: Context, draft: NotifyDraft): String =
        AutoBookkeepingPrefs.buildNote(
            template = AutoBookkeepingPrefs.noteTemplate(context),
            merchant = draft.merchant,
            source = draft.sourceLabel.ifBlank { draft.platform },
        )

    /** 通知与页面共用同一套尾部：账户匹配、分类建议、备注模板、记录池 */
    private suspend fun prepareNotification(context: Context, draft: NotifyDraft): NotifyPrepared {
        val now = System.currentTimeMillis()
        if (mergeIntoPageHit(context, draft, now)) return NotifyPrepared(mergedIntoPage = true)

        val type = if (draft.income) TransactionType.INCOME else TransactionType.EXPENSE
        val bill = AutoBillDraft(
            packageName = draft.packageName,
            platform = draft.platform,
            pageType = PAGE_NOTIFY,
            amountCents = draft.amountCents,
            type = type,
            remark = draft.merchant,
            merchant = draft.merchant,
            outAsset = if (!draft.income) draft.accountHint else "",
            inAsset = if (draft.income) draft.accountHint else "",
            timeText = "",
            timeMillis = now,
        )
        val rawAsset = draft.accountHint
        val match = if (rawAsset.isBlank()) {
            AssetMatch(rawAsset, "", null, 0, "无渠道")
        } else {
            AutoAssetMatcher.match(
                raw = rawAsset,
                platform = draft.platform,
                assets = AutoAssetSource.loadAssets(),
                mappings = AutoAssetSource.loadMappings(context),
            )
        }
        AutoDiag.log(context, "asset", "$PAGE_NOTIFY ${match.trace}")
        if (!match.matched && rawAsset.isNotBlank()) {
            // 与全自动同一份「账户待指定」入口：指定一次即成为 110 级映射
            SettingsRepository.setString(context, KEY_UNMATCHED, rawAsset)
        }
        val account = match.assetName.orEmpty()
        val categoryId = AutoCategorySuggester.suggest(context, bill)
        val note = notificationNote(context, draft)
        // 指纹带时间：两笔同额同商户的真实消费是两条记录，不能按内容折叠
        val key = "$CHANNEL_NOTIFY|${draft.packageName}|${draft.amountCents}|$now"
        mark(
            context = context,
            draft = bill,
            status = "待确认",
            account = account,
            categoryId = categoryId,
            note = note,
            channel = CHANNEL_NOTIFY,
            key = key,
            at = now,
        )
        return NotifyPrepared(
            key = key,
            account = account,
            categoryId = categoryId,
            note = note,
            ledgerId = AutoBookkeepingPrefs.effectiveLedger(
                setting = AutoBookkeepingPrefs.notifyLedger(context),
                current = LedgerSelection.current.value,
            ),
        )
    }

    /** 页面侧已识别同一笔？（全自动查记录，半自动查内存命中）同额同向且未超窗口 */
    private fun mergeIntoPageHit(context: Context, draft: NotifyDraft, now: Long): Boolean {
        val hit = recent(context).firstOrNull {
            it.channel != CHANNEL_NOTIFY && it.amountCents == draft.amountCents &&
                it.income == draft.income && abs(now - it.at) <= CROSS_CHANNEL_WINDOW_MS
        }
        if (hit != null) {
            if (!hit.status.startsWith("已确认")) annotateByKey(context, hit.key, "· 通知同款")
            AutoDiag.log(context, "notify", "${draft.platform} 页面已识别 amount=${draft.amountCents}")
            return true
        }
        val semiHit = synchronized(pageHits) {
            pageHits.values.any {
                it.amountCents == draft.amountCents &&
                    it.income == draft.income &&
                    abs(now - it.at) <= CROSS_CHANNEL_WINDOW_MS
            }
        }
        if (semiHit) {
            AutoDiag.log(context, "notify", "${draft.platform} 识屏已识别 amount=${draft.amountCents}")
        }
        return semiHit
    }

    /** 半自动识屏刚出结果：只记金额与方向，供通知侧判断是不是同一笔 */
    fun notePageHit(amountCents: Long, income: Boolean) {
        val at = System.currentTimeMillis()
        synchronized(pageHits) { pageHits[at] = PageHit(at, amountCents, income) }
    }

    /** 反向顺序：页面识别晚于通知提示时，删掉通知记录并撤回提示（标注由调用方负责） */
    fun absorbNotificationPrompt(context: Context, amountCents: Long, income: Boolean): Boolean {
        val now = System.currentTimeMillis()
        val victim = recent(context).firstOrNull {
            it.channel == CHANNEL_NOTIFY &&
                it.amountCents == amountCents &&
                it.income == income &&
                !it.status.startsWith("已确认") &&
                abs(now - it.at) <= CROSS_CHANNEL_WINDOW_MS
        } ?: return false
        remove(context, victim.at)
        runCatching {
            context.getSystemService(NotificationManager::class.java)
                ?.cancel(SelectToSpeakService.NOTIFICATION_ID)
        }
        AutoDiag.log(context, "notify", "页面识别晚到，撤回通知提示 amount=$amountCents")
        return true
    }

    /** 给某条记录的状态追加标注；同一后缀不会重复叠加 */
    fun annotateByKey(context: Context, key: String, suffix: String) {
        if (key.isBlank() || suffix.isBlank()) return
        val lines = SettingsRepository.getString(context, KEY_RECENT, "")
            .split('\n')
            .filter { it.isNotBlank() }
        var changed = false
        val next = lines.map { raw ->
            val parts = parseEntryLine(raw) ?: return@map raw
            if (parts.getOrNull(6).orEmpty() != key) return@map raw
            if (parts[4].contains(suffix)) return@map raw
            parts[4] = parts[4] + suffix
            changed = true
            parts.joinToString(SEP)
        }
        if (changed) {
            SettingsRepository.setString(context, KEY_RECENT, next.joinToString("\n"))
            AutoDiag.log(context, "mark", "标注 $suffix key=${key.takeLast(24)}")
        }
    }

    /**
     * 三层重复检测（钱迹同款思路，但更保守）：
     * 1. 内存 120s：同一页面反复触发（内容变化事件连发）；
     * 2. 持久化 60s：跨进程重启仍生效，避免杀进程后重开又记一遍；
     * 3. 同日同额同类型：只做「疑似」标注，**绝不阻断**——同一天两笔同额消费很正常。
     *
     * 策略三档由用户选：直接拦 / 确认时标注 / 不检测。默认标注。
     */
    suspend fun checkDuplicate(context: Context, draft: AutoBillDraft): DupDecision {
        val policy = AutoBookkeepingPrefs.dupPolicy(context)
        if (policy == AutoBookkeepingPrefs.DUP_OFF) return DupDecision.NONE

        val key = draft.dedupKey
        val now = SystemClock.elapsedRealtime()
        val memHit = synchronized(hits) { hits[key]?.let { now - it <= DEDUP_WINDOW_MS } == true }
        val persisted = lastHit(context)
        val persistedHit = persisted != null &&
            persisted.first == key &&
            System.currentTimeMillis() - persisted.second <= PERSIST_WINDOW_MS
        if (memHit || persistedHit) {
            // 去重命中必须留痕：真机上「识别到了却不弹窗」绝大多数就是这里，
            // 没有日志会被误判成「没识别到」
            val by = when {
                memHit && persistedHit -> "内存+持久化"
                memHit -> "内存"
                else -> "持久化"
            }
            return if (policy == AutoBookkeepingPrefs.DUP_BLOCK) {
                AutoDiag.log(
                    context,
                    "dup",
                    "${draft.platform}/${draft.pageType} amount=${draft.amountCents} 命中${by}去重，丢弃",
                )
                Log.d(TAG, "重复识别已拦截：$key")
                DupDecision.DROP
            } else {
                AutoDiag.log(
                    context,
                    "dup",
                    "${draft.platform}/${draft.pageType} amount=${draft.amountCents} 命中${by}去重，标为疑似",
                )
                DupDecision.SUSPECT
            }
        }

        // 同日同额只在确认时轻声提醒，不参与拦截
        val epochDay = draftEpochDay(draft)
        val sameDay = withContext(Dispatchers.IO) {
            runCatching {
                DbProvider.database.transactionDao()
                    .countSameAmountOnDay(draft.amountCents, draft.type.name, epochDay)
            }.getOrDefault(0)
        }
        return if (sameDay > 0) DupDecision.SUSPECT else DupDecision.NONE
    }

    /** 记下这次命中：确认卡展示后调用，避免「只是看了一眼就占掉窗口」 */
    fun markHit(context: Context, draft: AutoBillDraft) {
        val key = draft.dedupKey
        synchronized(hits) { hits[key] = SystemClock.elapsedRealtime() }
        SettingsRepository.setString(
            context,
            KEY_LAST_HIT,
            "$key|${System.currentTimeMillis()}",
        )
    }

    private fun lastHit(context: Context): Pair<String, Long>? {
        val raw = SettingsRepository.getString(context, KEY_LAST_HIT, "")
        val at = raw.lastIndexOf('|')
        if (at <= 0) return null
        val time = raw.substring(at + 1).toLongOrNull() ?: return null
        return raw.substring(0, at) to time
    }

    private fun draftEpochDay(draft: AutoBillDraft): Long =
        if (draft.timeMillis > 0) {
            runCatching {
                Instant.ofEpochMilli(draft.timeMillis).atZone(ZoneId.systemDefault()).toLocalDate()
                    .toEpochDay()
            }.getOrDefault(LocalDate.now().toEpochDay())
        } else {
            LocalDate.now().toEpochDay()
        }

    /**
     * 最近记录的行内分隔符。
     *
     * 不能用 `|`：指纹 `dedupKey` 本身就是 `|` 连接的
     * （`包名|页面|类型|时间|金额`），同分隔符会把指纹拆散，
     * 写入后第 7 段只剩包名，`markConfirmed` 永远匹配不上——
     * 真机日志就是 `[confirm] 没有匹配的待确认记录 key=...4170`。
     * 旧数据是 `|` 分隔且没有指纹段，读时按旧规则解析、指纹视为空。
     */
    private const val SEP = "\u0001"

    /** 解析一条最近记录；旧格式（`|` 分隔）丢弃被拆散的指纹残段 */
    private fun parseEntryLine(raw: String): MutableList<String>? {
        if (raw.isBlank()) return null
        if (raw.contains(SEP)) return raw.split(SEP).toMutableList()
        val parts = raw.split('|').toMutableList()
        if (parts.size > 6) parts.subList(6, parts.size).clear()
        return parts
    }

    fun mark(
        context: Context,
        draft: AutoBillDraft,
        status: String,
        account: String = "",
        categoryId: String = "",
        note: String = "",
        channel: String = CHANNEL_AUTO,
        key: String = draft.dedupKey,
        at: Long = System.currentTimeMillis(),
    ) {
        val existing = SettingsRepository.getString(context, KEY_RECENT, "")
            .split('\n')
            .filter { it.isNotBlank() }
        // 已确认过的同一笔不再回写「待确认」：用户点保存后如果还停在页面上，
        // 展示去重（8s）一过就会再次投递，把「已确认」覆盖回「待确认」
        val confirmedSame = existing.any { raw ->
            val parts = parseEntryLine(raw) ?: return@any false
            parts.getOrNull(6).orEmpty() == key && parts.getOrNull(4).orEmpty().startsWith("已确认")
        }
        if (confirmedSame) {
            AutoDiag.log(
                context,
                "mark",
                "${draft.platform} amount=${draft.amountCents} 已确认，跳过重复写入",
            )
            return
        }
        val entry = Entry(
            at = at,
            platform = draft.platform,
            amountCents = draft.amountCents,
            income = draft.type == TransactionType.INCOME,
            status = status,
            account = account,
            key = key,
            timeMillis = draft.timeMillis,
            categoryId = categoryId,
            // 备注来自页面文案，理论上可能带分隔符；不去掉会把后面的字段切碎
            note = note.replace(SEP, " "),
            channel = channel,
        )
        val line = listOf(
            entry.at, entry.platform, entry.amountCents, if (entry.income) 1 else 0, entry.status,
            entry.account, entry.key, entry.timeMillis, entry.categoryId, entry.note,
            entry.channel,
        ).joinToString(SEP)
        // 同一笔只保留一条：页面反复进出会重复投递（8s 展示去重之后，120s 内仍会再来一次
        // 并带上「疑似重复」标注），不去重的话列表里会堆出好几条一模一样的记录
        val income = draft.type == TransactionType.INCOME
        val withoutSame = existing.filter { raw ->
            val parts = parseEntryLine(raw) ?: return@filter true
            val storedKey = parts.getOrNull(6).orEmpty()
            if (storedKey.isNotEmpty()) {
                storedKey != key
            } else {
                // 旧版本没有指纹段：把「同平台 + 同金额 + 同为待确认」的历史残留一并清掉，
                // 否则每次重新识别都会在那几条旧记录之外再加一条，越堆越多。
                // 已确认的历史记录不在此列，不会被误删。
                val sameLegacy = parts.size >= 5 &&
                    parts[1] == draft.platform &&
                    parts[2].toLongOrNull() == draft.amountCents &&
                    (parts[3] == "1") == income &&
                    parts[4].startsWith("待确认")
                !sameLegacy
            }
        }
        val next = (listOf(line) + withoutSame).take(MAX_RECENT)
        SettingsRepository.setString(context, KEY_RECENT, next.joinToString("\n"))
        AutoDiag.log(context, "mark", "${draft.platform} amount=${draft.amountCents} status=$status")
    }

    fun recent(context: Context): List<Entry> =
        SettingsRepository.getString(context, KEY_RECENT, "")
            .split('\n')
            .mapNotNull { raw ->
                val parts = parseEntryLine(raw) ?: return@mapNotNull null
                if (parts.size < 5) return@mapNotNull null
                val at = parts[0].toLongOrNull() ?: return@mapNotNull null
                Entry(
                    at = at,
                    platform = parts[1],
                    amountCents = parts[2].toLongOrNull() ?: 0L,
                    income = parts[3] == "1",
                    status = parts[4],
                    account = parts.getOrNull(5).orEmpty(),
                    key = parts.getOrNull(6).orEmpty(),
                    // 旧记录只到指纹为止：时间为 0（按识别时刻展示）、分类与备注留空
                    timeMillis = parts.getOrNull(7)?.toLongOrNull() ?: 0L,
                    categoryId = parts.getOrNull(8).orEmpty(),
                    note = parts.getOrNull(9).orEmpty(),
                    // 旧记录没有渠道段：它们全部来自节点识别
                    channel = parts.getOrNull(10).orEmpty().ifBlank { CHANNEL_AUTO },
                )
            }

    /** 删除一条识别记录（按时间戳定位）：只动记录本身，已入账的账单不受影响 */
    fun remove(context: Context, at: Long) {
        val kept = SettingsRepository.getString(context, KEY_RECENT, "")
            .split('\n')
            .filter { it.isNotBlank() }
            .filterNot { raw ->
                parseEntryLine(raw)?.getOrNull(0)?.toLongOrNull() == at
            }
        SettingsRepository.setString(context, KEY_RECENT, kept.joinToString("\n"))
        AutoDiag.log(context, "recent", "删除一条 at=$at 剩余=${kept.size}")
    }

    fun clearRecent(context: Context) {
        SettingsRepository.setString(context, KEY_RECENT, "")
        AutoDiag.log(context, "recent", "清空识别记录")
    }

    /**
     * 把最近一条「待确认」的识别记录改成「已确认」。
     *
     * 确认动作发生在悬浮窗里（`BillOverlay` → `QuickBillWriter` 落库），那条路径不知道
     * 这份最近记录，所以由调用方在**保存成功**后回调过来。没有这一步，列表会一直显示
     * 「待确认 · 疑似重复」，看起来像没记上。
     */
    fun markConfirmed(context: Context, draft: AutoBillDraft) {
        val key = draft.dedupKey
        confirmFirst(context, key) { parts ->
            val entryKey = parts.getOrNull(6).orEmpty()
            // 优先按指纹精确匹配；旧数据没有指纹时退化为「同平台同金额且未确认」的第一条
            if (entryKey.isNotEmpty()) {
                entryKey == key
            } else {
                parts[1] == draft.platform &&
                    parts[2].toLongOrNull() == draft.amountCents &&
                    // 方向也要一致：同额的一收一支不能被串改成已确认
                    (parts[3] == "1") == (draft.type == TransactionType.INCOME)
            }
        }
    }

    /**
     * 识别记录列表里点开某条、在记账面板保存成功后回写。
     *
     * 与 [markConfirmed] 共用同一段逻辑，区别只是匹配依据：这里手上只有存下来的指纹。
     */
    fun markConfirmedByKey(context: Context, key: String) {
        if (key.isBlank()) {
            AutoDiag.log(context, "confirm", "指纹为空，跳过回写")
            return
        }
        confirmFirst(context, key) { parts -> parts.getOrNull(6).orEmpty() == key }
    }

    /** 只改第一条命中的待确认记录：同额同平台可能有多条，回写不能连带把别的也改成已确认 */
    private fun confirmFirst(
        context: Context,
        key: String,
        hit: (List<String>) -> Boolean,
    ) {
        val lines = SettingsRepository.getString(context, KEY_RECENT, "")
            .split('\n')
            .filter { it.isNotBlank() }
        if (lines.isEmpty()) {
            AutoDiag.log(context, "confirm", "最近记录为空，无需标记")
            return
        }
        var changed = false
        val next = lines.map { raw ->
            if (changed) return@map raw
            val parts = parseEntryLine(raw) ?: return@map raw
            if (parts.size < 5) return@map raw
            // 「已提醒」「仅记录」也还没入账，同样是可回写对象；只有已确认的不再动
            if (parts[4].startsWith("已确认")) return@map raw
            if (!hit(parts)) return@map raw
            changed = true
            // 必须用 SEP 写回：用 '|' 会退回旧格式分支，指纹段在下次解析时被截掉
            parts.toMutableList().also { it[4] = "已确认" }.joinToString(SEP)
        }
        if (changed) {
            SettingsRepository.setString(context, KEY_RECENT, next.joinToString("\n"))
            AutoDiag.log(context, "confirm", "已标记为已确认 key=${key.takeLast(24)}")
        } else {
            AutoDiag.log(context, "confirm", "没有匹配的待确认记录 key=${key.takeLast(24)}")
        }
    }

    /**
     * 把识别结果交给用户确认。
     *
     * 落库前先过一遍**独立的账户匹配层**（[AutoAssetMatcher]）：页面上的「零钱 / 余额宝 /
     * 招商银行储蓄卡(1234)」不是本机账户名，直接写库会让余额联动静默失效。
     * 匹配不到时账户留空（确认卡会请用户手选），绝不硬塞一个近似名字。
     *
     * @return 是否已经以某种方式呈现（悬浮窗或通知）；false 表示两样都不行，
     *   此时只留下最近记录，绝不静默入账。
     */
    suspend fun deliver(context: Context, draft: AutoBillDraft, suspect: Boolean = false): Boolean {
        val assets = AutoAssetSource.loadAssets()
        val mappings = AutoAssetSource.loadMappings(context)
        // 收入看入账渠道，支出/转账看出账渠道；
        // 出账缺失时退回入账文案：云闪付转账详情只有「转账到」，
        // 没有「付款方式」，outAsset 为空会导致账户永远匹配不上
        val rawAsset = when {
            draft.type == TransactionType.INCOME && draft.inAsset.isNotBlank() -> draft.inAsset
            draft.outAsset.isNotBlank() -> draft.outAsset
            else -> draft.inAsset
        }
        val match = AutoAssetMatcher.match(
            raw = rawAsset,
            platform = draft.platform,
            assets = assets,
            mappings = mappings,
        )
        Log.d(TAG, "账户匹配 ${draft.platform}/${draft.pageType} → ${match.trace}")
        AutoDiag.log(context, "asset", "${draft.platform}/${draft.pageType} ${match.trace}")
        if (!match.matched && rawAsset.isNotBlank()) {
            // 记下这次没匹配上的原文，页面提供一键指定账户（指定后成为 110 级映射）
            SettingsRepository.setString(context, KEY_UNMATCHED, rawAsset)
        }
        val categoryId = AutoCategorySuggester.suggest(context, draft)
        val bill = draft.toBillDraft(match.assetName.orEmpty(), categoryId)
        val overlayEnabled = CapturePreferences.overlayConfirmEnabled(context, auto = true)
        val canShow = BillOverlay.canShow(context)
        val ledgerId = AutoBookkeepingPrefs.effectiveLedger(
            setting = AutoBookkeepingPrefs.ledger(context, auto = true),
            current = LedgerSelection.current.value,
        )
        val shown = if (overlayEnabled) {
            runCatching {
                BillOverlay.show(
                    context,
                    listOf(bill),
                    ledgerId,
                    detailed = CapturePreferences.overlayStyle(context, auto = true) ==
                        CapturePreferences.OVERLAY_DETAILED,
                    // 卡片里真的写库成功 → 把「最近识别」里这条改成「已确认」。
                    // 不接这个回调，列表会一直停在「待确认」，看起来像没记上。
                    onSaved = { markConfirmed(context, draft) },
                )
            }.getOrElse {
                // 悬浮窗加不上（MIUI「后台弹出界面」没开时会走到这里），
                // 原因必须落到诊断日志，否则真机只能看到「没弹窗」
                AutoDiag.log(context, "overlay", "show failed: ${it.javaClass.simpleName} ${it.message}")
                Log.w(TAG, "悬浮窗展示失败", it)
                false
            }
        } else {
            AutoDiag.log(context, "overlay", "skip enabled=false canShow=$canShow")
            false
        }
        val account = match.assetName.orEmpty()
        AutoDiag.log(context, "deliver", "shown=$shown amount=${draft.amountCents} asset=$account")
        val status = if (suspect) "待确认 · 疑似重复" else "待确认"
        // 通知可能先到（系统通知通常比页面渲染快）：并进这一笔并撤回系统提示
        val absorbed = absorbNotificationPrompt(
            context,
            draft.amountCents,
            draft.type == TransactionType.INCOME,
        )
        if (shown) {
            markHit(context, draft)
            mark(context, draft, status, account, bill.categoryId, bill.note)
            if (absorbed) annotateByKey(context, draft.dedupKey, "· 通知同款")
            return true
        }
        // 用户开了悬浮窗权限还看不到卡片时，通知里必须说清原因，
        // 否则他只会以为「识别坏了」——MIUI/HyperOS 的「后台弹出界面」是独立开关
        val overlayReason = "悬浮窗未能显示，请检查悬浮窗权限与系统「后台弹出界面」"
        pendingConfirm.set(PendingConfirm(bill, ledgerId, draft))
        // 标题里的分类名与图标要查分类索引、读素材，别占主线程
        val (headline, icon) = withContext(Dispatchers.IO) {
            NotificationHelper.billHeadline(draft.type, money(bill.amountCents), bill.categoryId) to
                categoryNotificationIcon(context, bill.categoryId)
        }
        // 卡片次要文本只放备注。疑似重复排在备注前面：正文只有一行、超出部分末尾省略，
        // 备注一长就会把它吃掉；悬浮窗是自己关的就不用解释
        val body = buildList {
            if (suspect) add("疑似重复")
            bill.note.trim().takeIf { it.isNotEmpty() }?.let { add(it) }
            if (overlayEnabled) add(overlayReason)
        }.joinToString(" · ")
        val noticed = runCatching {
            NotificationHelper.sendScreenshotNotice(
                context = context,
                title = headline,
                body = body,
                route = Routes.AUTO_BOOKKEEPING,
                buttons = BillConfirmReceiver.autoButtons(context),
                islandIcon = icon,
            )
        }.getOrDefault(false)
        markHit(context, draft)
        mark(
            context,
            draft,
            if (noticed) "已提醒" else "仅记录",
            account,
            bill.categoryId,
            bill.note,
        )
        if (absorbed) annotateByKey(context, draft.dedupKey, "· 通知同款")
        return noticed
    }

    /** 取走待确认的全自动账单（一次性：保存或忽略之后不能再被重复入账） */
    fun takePendingConfirm(): PendingConfirm? = pendingConfirm.getAndSet(null)

    private fun AutoBillDraft.toBillDraft(matchedAsset: String, categoryId: String): BillDraft {
        val date = if (timeMillis > 0) {
            runCatching {
                Instant.ofEpochMilli(timeMillis).atZone(ZoneId.systemDefault()).toLocalDate()
            }.getOrDefault(LocalDate.now())
        } else {
            LocalDate.now()
        }
        return BillDraft(
            type = type,
            // 分类由 AutoCategorySuggester 给出（历史 → 用户规则 → 关键词 → AI → 默认）
            categoryId = categoryId,
            amountCents = amountCents,
            note = (remark.ifBlank { merchant }).take(50),
            // 匹配不到就留空：确认卡的账户选择器会补默认，用户改过的名字不会被覆盖
            account = matchedAsset,
            date = date,
            discountCents = feeCents,
            // 商户单列保存：同商户历史分类复用、商家统计都依赖它
            merchant = merchant,
        )
    }

    /** 上次没匹配上的账户原文：页面「账户匹配」卡据此提供一键指定 */
    fun lastUnmatched(context: Context): String =
        SettingsRepository.getString(context, KEY_UNMATCHED, "")

    /** 用户指定后落成一条映射，下次同平台直接命中（110 级，优先级最高） */
    fun saveMapping(context: Context, raw: String, assetName: String, platform: String) {
        if (raw.isBlank() || assetName.isBlank()) return
        AutoAssetSource.addMapping(
            context,
            AutoAssetMapping(match = raw, assetName = assetName, platform = platform),
        )
        SettingsRepository.setString(context, KEY_UNMATCHED, "")
        AutoDiag.log(context, "mapping", "用户映射 $raw → $assetName ($platform)")
    }

    // 金额文本不带币种符号：符号只在账本管理页出现，这里供日历/悬浮提示/导出共用
    fun money(cents: Long): String = String.format(Locale.CHINA, "%.2f", cents / 100.0)
}
