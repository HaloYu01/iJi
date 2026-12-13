package com.iji.app.accessibility

import android.content.Context
import android.graphics.Bitmap
import android.util.Log
import com.google.android.accessibility.selecttospeak.SelectToSpeakService
import com.iji.app.ai.BillDraft
import com.iji.app.ai.ScreenshotBillParser
import com.iji.app.ai.markDuplicates
import com.iji.app.autorecord.AutoDiag
import com.iji.app.autorecord.AutoRecordStore
import com.iji.app.budget.NotificationHelper
import com.iji.app.capture.ForegroundAppResolver
import com.iji.app.data.db.DbProvider
import com.iji.app.data.repository.LedgerSelection
import com.iji.app.data.repository.TransactionRepository
import com.iji.app.reminder.SuperIslandNotifier
import com.iji.app.shizuku.ShizukuBridge
import com.iji.app.data.model.TransactionType
import com.iji.app.shizuku.ShizukuState
import com.iji.app.ui.Routes
import com.iji.app.ui.components.categoryNotificationIcon
import com.iji.app.ui.components.formatMoney
import com.iji.app.ui.overlay.BillOverlay
import kotlinx.coroutines.withContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch

/**
 * 发起截屏的结果。
 *
 * 以前只返回 Boolean，「总闸关了」「没授权」「上一次还在跑」三种完全不同的原因
 * 挤在同一句话里，界面只能写「授权可能已失效」——用户按提示去授权，问题却不在那里。
 */
enum class CaptureStart {
    /** 已发起，倒计时后截屏 */
    Started,

    /** 上一次识别还没结束 */
    Busy,

    /** 本机没有可用的截屏授权（Shizuku / 无障碍都不可用） */
    NoPermission,

    /** 自动记账总闸关闭 */
    MasterOff,
}

/**
 * 「无障碍截屏记账」的执行链路。
 *
 * 为什么需要它（而不是在界面里直接截屏）：`AccessibilityService.takeScreenshot()` 截的是
 * **当前可见的那一屏**——用户点按钮时屏幕上正是本 App，截下来只会得到 iji 自己的界面。
 * 所以真实流程必须是：用户点按钮 → 本 App 退到后台 → 倒计时（给用户时间切到
 * 微信/支付宝的账单页）→ 服务截一帧 → 本地 OCR → 结果存进内存并**发一条通知**
 * 把用户带回来核对（识别发生在用户已经不在本 App 的时刻，不通知就无从知晓结果）。
 *
 * 线程与生命周期：跑在自己的 [scope] 上而不是界面的 `rememberCoroutineScope()`——
 * 界面退到后台后组合可能被销毁，挂在上面的协程会一并取消，截屏就永远不会发生。
 *
 * 结果只放内存（不落盘）：识别草稿必须由用户核对后才入账，进程被杀就当作没截过，
 * 不做「偷偷攒着等你下次打开」这种让人意外的行为。
 */
object ScreenCaptureFlow {

    /** 默认倒计时：够切到另一个 App 的账单页，又不至于让人干等 */
    const val DEFAULT_DELAY_MS = 3_000L

    /**
     * Shizuku 版：从磁贴/后台触发时人已经在账单页上了。
     *
     * 这个间隔就是「收起下拉栏 → 露出屏幕」的展示窗口：系统收栏动画约 300ms，
     * 留 500ms 总量（收栏 300 + 200ms 渲染余量），比旧版 900ms 少近一半干等——
     * 再短就会把半收起状态截进去，反而要重试。
     */
    const val SHIZUKU_DELAY_MS = 500L

    private const val TAG = "ScreenCaptureFlow"

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    private val _drafts = MutableStateFlow<List<BillDraft>?>(null)

    /** 待核对的识别结果（未做去重；去重需要与账本内既有账单比对，由界面侧完成） */
    val drafts: StateFlow<List<BillDraft>?> = _drafts.asStateFlow()

    private val _capturing = MutableStateFlow(false)

    /** 是否已发出截屏请求（倒计时 + 识别中） */
    val capturing: StateFlow<Boolean> = _capturing.asStateFlow()

    private val _notice = MutableStateFlow<String?>(null)

    /**
     * 最近一次截屏结果的文案（成功 / 失败都写）。
     *
     * 通知是主要出口，但**没有通知权限时通知发不出去**——那时这条就是用户唯一的反馈，
     * 界面回来时用 Snackbar 补上，避免「点了按钮，什么都没发生」。
     */
    val notice: StateFlow<String?> = _notice.asStateFlow()

    /**
     * 发起一次截屏识别。
     *
     * 调用方（界面）负责在此之前把本 App 退到后台，否则截到的就是自己。
     * 无障碍服务未连接时直接返回 false，由界面提示「请先开启无障碍」——
     * 绝不在没有能力的情况下假装截了。
     *
     * 这条链路只服务**半自动**（用户主动触发）。全自动走的是
     * `AutoBillEngine` 的节点识别，不截屏、不经过这里。
     *
     * 总闸判定放在这里而不是各个入口：磁贴 / 音量键 / 应用内按钮 / 批量导入页
     * 都走同一个闸，新加入口不会漏。
     *
     * @return 发起结果；[CaptureStart.MasterOff] 表示总闸关闭，
     *   [CaptureStart.NoPermission] 表示本机没有可用授权，[CaptureStart.Busy] 表示上一次还没结束
     */
    fun start(context: Context, delayMillis: Long = DEFAULT_DELAY_MS): CaptureStart {
        if (!AutoBookkeepingPrefs.masterEnabled(context)) return CaptureStart.MasterOff
        if (!SelectToSpeakService.isConnected()) return CaptureStart.NoPermission
        return if (launch(context, delayMillis) { SelectToSpeakService.capture() }) {
            CaptureStart.Started
        } else {
            CaptureStart.Busy
        }
    }

    /**
     * Shizuku 版截屏识别：不需要无障碍服务，`screencap` 随时可截，所以倒计时可以短得多。
     *
     * [fromShade] 为 true 表示从通知栏磁贴触发：那一刻屏幕上是下拉面板，
     * 不先收起的话截到的就是通知栏本身，所以先 `cmd statusbar collapse` 再等一小会儿。
     */
    fun startWithShizuku(
        context: Context,
        delayMillis: Long = SHIZUKU_DELAY_MS,
        fromShade: Boolean = false,
    ): CaptureStart {
        if (!AutoBookkeepingPrefs.masterEnabled(context)) return CaptureStart.MasterOff
        if (ShizukuBridge.state(context) != ShizukuState.READY) return CaptureStart.NoPermission
        return if (launch(context, delayMillis, fromShade) { ShizukuBridge.captureScreen(context) }) {
            CaptureStart.Started
        } else {
            CaptureStart.Busy
        }
    }

    private fun launch(
        context: Context,
        delayMillis: Long,
        collapseShade: Boolean = false,
        capture: suspend () -> Bitmap?,
    ): Boolean {
        if (_capturing.value) return false

        val appContext = context.applicationContext
        _capturing.value = true
        scope.launch {
            // 磁贴触发时先收起下拉栏：岛（通知）在下拉栏盖着时看不见，先退出下拉栏
            // 露出屏幕，岛才能浮出来；非磁贴路径（应用内触发）没有栏可收，直接跳过。
            try {
                if (collapseShade) ShizukuBridge.exec(appContext, "cmd statusbar collapse")
            } catch (t: Throwable) {
                Log.w(TAG, "收起下拉栏失败，继续截屏", t)
            }
            // 从这一刻起用户就切到账单页了：界面上看不到任何东西，先上一条进行中的岛。
            // 返回 false 表示这台机器上岛不了（非小米 / 关了开关 / 没通知权限），
            // 后续就不再白刷文案。
            val islandShown = NotificationHelper.showScreenshotProgress(
                appContext,
                "准备识屏",
                "马上自动截屏，请把账单页露出来",
            )
            try {
                // 露出屏幕的展示窗口（收栏动画 + 渲染），到点即截
                delay(delayMillis)
                // 与截图贴在同一时刻取前台包名：倒计时结束后用户已切到账单页，
                // 晚了可能又切走，来源就对不上了。取不到一律降级为 null，识别照常走。
                val foregroundPkg = ForegroundAppResolver.current(appContext)
                val bmp = capture()
                if (bmp == null) {
                    // 授权类失败在服务侧已有 capture 行记录；这里补上流程级标记，与「识别异常」区分开
                    AutoDiag.log(appContext, "capture", "截屏返回空（服务掉线/超时/系统拒绝）")
                    report(appContext, "截屏失败", "没能取到屏幕画面（授权可能已失效，或系统拒绝），可改用相册选图")
                    return@launch
                }
                withContext(Dispatchers.Main) { BillOverlay.showLoading(appContext, auto = false) }
                // 图拿到了，OCR/解析还要几秒：把岛刷成「正在识别」，别让用户以为卡住了
                if (islandShown) {
                    NotificationHelper.showScreenshotProgress(
                        appContext,
                        "正在识别",
                        "已截屏，正在分析账单",
                    )
                }
                val recognized = ScreenshotBillParser.recognizeDrafts(bmp, sourcePkg = foregroundPkg)
                // 能确认来源才在结果里说一句，认不出就不提，避免给用户错误暗示
                val sourceName = ForegroundAppResolver.accountFor(foregroundPkg)
                if (recognized.isEmpty()) {
                    report(appContext, "没识别出账单", "这一屏里没找到账单明细，请确认截的是账单列表页")
                    return@launch
                }
                // 先把数据库摸热：识屏进程常是新起的，首次点「记录」就不再等 Room 初始化
                withContext(Dispatchers.IO) { runCatching { DbProvider.database } }

                // 判重与「截屏导入」预览页同一口径（日期 + 类型 + 金额，计数式匹配）。
                // 必须在这里统一打标：悬浮窗、岛、应用内草稿三条出口都从 found 分叉，
                // 只让导入页判重的话，就地确认的两条快路径会静默重复入账。
                val ledgerId = AutoBookkeepingPrefs.effectiveLedger(
                    setting = AutoBookkeepingPrefs.ledger(appContext, auto = false),
                    current = LedgerSelection.current.value,
                )
                val existing = withContext(Dispatchers.IO) {
                    runCatching {
                        TransactionRepository(DbProvider.database.transactionDao()).allByLedger(ledgerId)
                    }.getOrDefault(emptyList())
                }
                val found = markDuplicates(recognized, existing)
                val dupCount = found.count { it.duplicateOfId != null }
                // 识屏不写识别记录池，只留内存命中：支付通知晚到时据此判断是同一笔，别再弹一次。
                // 切主线程做：记录池由通知渠道与本页共同改写，必须串行，否则会互相覆盖
                withContext(Dispatchers.Main) {
                    found.forEach {
                        val income = it.type == TransactionType.INCOME
                        AutoRecordStore.notePageHit(it.amountCents, income)
                        // 通知先到的反向顺序：把这笔通知提示撤回，只留识屏结果
                        AutoRecordStore.absorbNotificationPrompt(appContext, it.amountCents, income)
                    }
                }
                // 卡片文案：主要文本（含缩小态）只放第一笔的「类型 金额 类别」，次要文本只放备注。
                // 「保存」一键全记，多笔与重复数必须写出来，且排在备注前面：正文只有一行、
                // 超出部分末尾省略，备注一长就会把它们吃掉；逐笔明细回应用后在导入页核对
                val first = found.first()
                val headline = NotificationHelper.billHeadline(first.type, formatMoney(first.amountCents), first.categoryId)
                val noteSegments = buildList {
                    if (found.size > 1) add("共 ${found.size} 笔")
                    if (dupCount > 0) add("疑似重复 $dupCount 笔")
                    first.note.trim().takeIf { it.isNotEmpty() }?.let { add(it) }
                }

                when (CapturePreferences.overlayStyle(appContext, auto = false)) {
                    CapturePreferences.OVERLAY_ISLAND -> {
                        // 通知模式：不弹卡片（不可编辑），以通知提醒（是否超级岛大岛由「小米超级岛」
                        // 总开关决定）；「忽略 / 保存」= 丢草稿不入账 / 直接入账（都不回应用，见
                        // BillConfirmReceiver），点卡片本体仍回应用进导入页逐笔核对。
                        _drafts.value = found
                        // 左侧图标 = 当前识别到的类别（取第一笔的分类合成彩色圆底 + 白线素材）
                        val islandIcon = categoryNotificationIcon(appContext, first.categoryId)
                        report(
                            appContext,
                            headline,
                            noteSegments.joinToString(" · "),
                            buttons = BillConfirmReceiver.captureButtons(appContext),
                            islandIcon = islandIcon,
                            inAppNotice = false,
                        )
                    }
                    else -> {
                        // 悬浮窗模式：优先在卡片里就地确认（用户此刻就在账单页上）；
                        // 没有悬浮窗权限、或窗口加不上时，退回「草稿 + 通知」，绝不让结果凭空消失
                        // 用户可在应用内关掉悬浮窗确认（即使系统权限仍在）；关掉时回落到草稿 + 通知
                        val shownInOverlay = if (CapturePreferences.overlayConfirmEnabled(appContext, auto = false)) {
                            withContext(Dispatchers.Main) {
                                // 记账偏好里指定了账本就用它，否则跟随当前账本
                                BillOverlay.show(
                                    appContext,
                                    found,
                                    ledgerId,
                                    detailed = CapturePreferences.overlayStyle(appContext, auto = false) ==
                                        CapturePreferences.OVERLAY_DETAILED,
                                )
                            }
                        } else {
                            false
                        }
                        if (!shownInOverlay) {
                            _drafts.value = found
                            // 这条通知不带按钮，得说清点了去哪
                            val body = (
                                noteSegments + listOfNotNull(sourceName?.let { "来自 $it" }, "点击核对后再导入")
                                ).joinToString(" · ")
                            report(appContext, headline, body, inAppNotice = false)
                        }
                    }
                }
            } catch (t: Throwable) {
                Log.e(TAG, "截屏识别失败", t)
                // 堆栈整条落盘：release 包异常是混淆名，没有完整堆栈对不了 mapping
                AutoDiag.log(appContext, "capture", "截屏识别异常 ${Log.getStackTraceString(t)}")
                report(appContext, "截屏识别失败", t.message ?: "发生未知错误")
            } finally {
                withContext(Dispatchers.Main) { BillOverlay.dismissLoading() }
                _capturing.value = false
                // 进度岛必须先撤：结果通知（9102）走的是另一条 id，
                // 留着它就会变成「识别已完成」旁边还挂着一个「正在识别」
                NotificationHelper.clearScreenshotProgress(appContext)
            }
        }
        return true
    }

    /** 界面取走结果后清空（避免重组 / 旋转屏幕时重复弹出预览） */
    fun consume() {
        _drafts.value = null
    }

    /** 界面已用 Snackbar 呈现过结果文案 */
    fun consumeNotice() {
        _notice.value = null
    }

    private fun report(
        context: Context,
        title: String,
        body: String,
        /** 通知 / 大岛上的按钮（仅通知模式的结果通知用），按左→右排列 */
        buttons: List<SuperIslandNotifier.IslandButton> = emptyList(),
        /** 大岛展开卡左侧图标（当前识别到的类别图标）；null = 应用图标 */
        islandIcon: android.graphics.drawable.Icon? = null,
        inAppNotice: Boolean = true,
    ) {
        if (inAppNotice) _notice.value = "$title：$body"
        NotificationHelper.sendScreenshotNotice(
            context = context,
            title = title,
            body = body,
            // 识屏结果统一落在导入预览页核对（原批量导入页已下线）
            route = Routes.BILL_IMPORT_PREVIEW,
            buttons = buttons,
            islandIcon = islandIcon,
        )
    }
}
