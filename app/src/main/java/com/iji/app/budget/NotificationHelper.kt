package com.iji.app.budget

import android.Manifest
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.util.Log
import androidx.core.app.NotificationManagerCompat
import androidx.core.content.ContextCompat
import com.iji.app.MainActivity
import com.iji.app.R
import com.iji.app.data.model.BudgetAlertLevel
import com.iji.app.data.model.BudgetAlertTrigger
import com.iji.app.data.model.BudgetPeriodType
import com.iji.app.data.model.TransactionType
import com.iji.app.data.repository.CategoryCatalog
import com.iji.app.reminder.NotificationStyle
import com.iji.app.reminder.SuperIslandNotifier
import com.iji.app.ui.Routes
import com.iji.app.ui.components.categoryNotificationIcon
import com.iji.app.ui.components.formatMoney

/**
 * 应用通知统一出口：记账提醒 / 预算 / 识屏进度与结果 / 周期账单。
 *
 * 呈现路径按「通知样式」三选一（不按业务拆开关，模仿 NexioSchedule）：
 * - 小米超级岛：本机焦点协议 ≥ 3 → 超级岛（[SuperIslandNotifier.sendIsland]），
 *   设备不支持时回落原生实况；
 * - 原生实况通知（默认）：[sendLiveUpdate]，Android 15+ 请求 promoted ongoing，
 *   HyperOS 3 渲染实况卡；其余系统为普通 ongoing 通知兜底；
 * - 普通通知：同一入口但**不请求实况渲染**（不附加 promoted extras，见 [wantsLiveUpdate]）。
 *
 * - Android 13+ 需要 POST_NOTIFICATIONS 权限，未授权时静默跳过（不打扰、不崩溃）
 */
object NotificationHelper {

    /**
     * 记账提醒实况渠道。实况渲染（Android 16 Live Updates / HyperOS 3）
     * 对 ongoing 通知建议配高重要性渠道；渠道重要性创建后不可改，只能新开渠道 id。
     */
    const val REMINDER_LIVE_CHANNEL_ID = "record_reminder_live"
    private const val REMINDER_LIVE_CHANNEL_NAME = "记账提醒（实况）"
    private const val REMINDER_LIVE_CHANNEL_DESC = "以原生实况通知（或小米超级岛）样式显示的记账提醒"

    // ── 通知样式三选一（普通通知 / 原生实况通知 / 小米超级岛）：不按业务拆开关 ──
    // 样式=超级岛且本机支持焦点通知时，所有通知统一上岛；普通样式不请求实况渲染；
    // 每条超级岛通知都有对应的实况回落（渠道成对：*_island / *_live）。

    /** 预算提醒超级岛渠道（焦点通知要求高重要性渠道）+ 关岛实况渠道 */
    const val BUDGET_ISLAND_CHANNEL_ID = "budget_alert_island"
    private const val BUDGET_ISLAND_CHANNEL_NAME = "预算提醒（超级岛）"
    private const val BUDGET_ISLAND_CHANNEL_DESC = "预算接近超支或已超支时，以小米超级岛样式显示"
    private const val BUDGET_ISLAND_BUSINESS = "budget_alert"

    /** 预算告警的强调色（#RRGGBB）：「即将超支」琥珀、「已超支」红，取值同界面里的 AppleOrange / AppleRed */
    private const val BUDGET_NEAR_LIMIT_COLOR = "#FF9500"
    private const val BUDGET_OVER_LIMIT_COLOR = "#FF3B30"

    const val BUDGET_LIVE_CHANNEL_ID = "budget_alert_live"
    private const val BUDGET_LIVE_CHANNEL_NAME = "预算提醒（实况）"
    private const val BUDGET_LIVE_CHANNEL_DESC = "预算接近超支或已超支时，以原生实况通知样式显示"

    /** 预算实况卡兜底过期（秒）：告警是状态快照，过期后下次触发会重新发 */
    private const val BUDGET_LIVE_TIMEOUT_SECONDS = 3600

    /** 截屏记账状态：超级岛渠道 + 关岛实况渠道 */
    const val SCREENSHOT_ISLAND_CHANNEL_ID = "screenshot_import_island"
    private const val SCREENSHOT_ISLAND_CHANNEL_NAME = "截屏记账（超级岛）"
    private const val SCREENSHOT_ISLAND_CHANNEL_DESC = "截屏识别的过程与结果，以小米超级岛样式显示"
    private const val SCREENSHOT_ISLAND_BUSINESS = "screenshot_import"

    const val SCREENSHOT_LIVE_CHANNEL_ID = "screenshot_import_live"
    private const val SCREENSHOT_LIVE_CHANNEL_NAME = "截屏记账（实况）"
    private const val SCREENSHOT_LIVE_CHANNEL_DESC = "截屏识别的过程与结果，以原生实况通知样式显示"

    /** 周期账单自动记账：超级岛渠道 + 关岛实况渠道 */
    const val RECURRING_ISLAND_CHANNEL_ID = "recurring_auto_island"
    private const val RECURRING_ISLAND_CHANNEL_NAME = "周期账单（超级岛）"
    private const val RECURRING_ISLAND_CHANNEL_DESC = "周期账单自动记账结果，以小米超级岛样式显示"
    private const val RECURRING_ISLAND_BUSINESS = "recurring_auto"

    const val RECURRING_LIVE_CHANNEL_ID = "recurring_auto_live"
    private const val RECURRING_LIVE_CHANNEL_NAME = "周期账单（实况）"
    private const val RECURRING_LIVE_CHANNEL_DESC = "周期账单自动记账结果，以原生实况通知样式显示"

    private const val RECURRING_NOTIFICATION_ID = 9103

    /** 周期账单实况卡兜底过期（秒）：自动记账结果是事件通报，1 小时后自动撤下 */
    private const val RECURRING_LIVE_TIMEOUT_SECONDS = 3600

    /** 识屏结果实况卡兜底过期（秒）：与超级岛结果卡的 120s 存活对齐 */
    private const val SCREENSHOT_RESULT_LIVE_TIMEOUT_SECONDS = 120

    /** MainActivity 读取该 extra 后执行导航（见 AppRoot 的 LaunchedEffect） */
    const val EXTRA_NAV_ROUTE = "nav_route"

    /** 创建全部通知渠道（Android 8+；重复调用幂等）。实况渠道 HIGH，其余由发送侧按需创建 */
    fun createChannels(context: Context) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(REMINDER_LIVE_CHANNEL_ID) == null) {
            manager.createNotificationChannel(
                NotificationChannel(REMINDER_LIVE_CHANNEL_ID, REMINDER_LIVE_CHANNEL_NAME, NotificationManager.IMPORTANCE_HIGH).apply {
                    description = REMINDER_LIVE_CHANNEL_DESC
                },
            )
        }
        // 历史遗留渠道已不再使用（记账提醒/预算/识屏/周期账单全部改走实况或超级岛渠道）：
        // 删掉避免系统设置里留下死项（项目先例：REMINDER_CHANNEL_ID 同款处理）
        listOf(
            "record_reminder",
            "budget_alert",
            "screenshot_import",
            "recurring_auto",
        ).forEach { legacy ->
            if (manager.getNotificationChannel(legacy) != null) {
                manager.deleteNotificationChannel(legacy)
            }
        }
        // 超级岛渠道（HIGH）由 SuperIslandNotifier.ensureChannel 在发送时按需创建，这里不重复建
        // 实况渠道（HIGH）由 sendLiveUpdate.ensureLiveChannel 在发送时按需创建
    }

    /** 是否有发通知的权限（Android 13+ 需 POST_NOTIFICATIONS） */
    fun canPostNotifications(context: Context): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            ContextCompat.checkSelfPermission(
                context,
                Manifest.permission.POST_NOTIFICATIONS,
            ) == PackageManager.PERMISSION_GRANTED
        } else {
            true
        }

    /**
     * 非岛路是否请求实况渲染：通知样式=普通通知时不附加 promoted extras（真正的普通通知），
     * 实况样式与超级岛回落都请求。岛路自己分流（[SuperIslandNotifier.islandAllowed]），不走这里。
     */
    private fun wantsLiveUpdate(context: Context): Boolean =
        SuperIslandNotifier.notificationStyle(context) != NotificationStyle.NORMAL

    /**
     * 发送一条预算告警通知。
     *
     * 样式=超级岛 → 官方「文本组件1 + 识别图形组件1 + 进度组件2」模板（见 [SuperIslandNotifier.islandParamsJsonV3Progress]）：
     * 右上角图标总预算用应用图标、分类预算用类别图标，其下一条按级别变色的进度条；
     * 其余样式 → 原生实况/普通通知兜底，同样带进度条与图标。两条路展示的是同一组事实（[budgetAlertContent]）。
     *
     * @return 是否真的发出去了（无权限返回 false）
     */
    fun sendBudgetAlert(context: Context, trigger: BudgetAlertTrigger): Boolean {
        if (!canPostNotifications(context)) return false

        val alert = budgetAlertContent(trigger)
        val id = notificationId(alert.budgetId, alert.periodKey, trigger.level)
        // 每次发送都按当前分类目录现算：用户改了分类的图标 / 名称 / 颜色，下一次告警就跟着变
        val categoryIcon = alert.categoryId.takeIf { it.isNotEmpty() }
            ?.let { categoryNotificationIcon(context, it) }
        val clickIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_NAV_ROUTE, Routes.BUDGET)
        }

        // 通知样式=超级岛且本机支持焦点通知时上岛；否则实况/普通由 wantsLiveUpdate 决定
        if (SuperIslandNotifier.islandAllowed(context)) {
            SuperIslandNotifier.sendIsland(
                context,
                channelId = BUDGET_ISLAND_CHANNEL_ID,
                channelName = BUDGET_ISLAND_CHANNEL_NAME,
                channelDesc = BUDGET_ISLAND_CHANNEL_DESC,
                notificationId = id,
                businessTag = BUDGET_ISLAND_BUSINESS,
                // 标题 / 正文只给通知栏里的普通通知用；岛上的卡片由 progressCard 排版
                title = alert.title,
                content = alert.body,
                hintTitle = alert.ticker,
                clickIntent = clickIntent,
                islandIcon = categoryIcon,
                progressCard = SuperIslandNotifier.ProgressCard(
                    content = alert.scope,
                    subContent = alert.balance,
                    title = "已用 ${alert.percent}%",
                    extraTitle = alert.status,
                    percent = alert.percent,
                    accentColor = alert.accentColor,
                    customIcon = categoryIcon != null,
                ),
            )
            return true
        }

        // 非岛回落：原生实况 / 普通通知（Android 15+ 渲染实况卡，其余为普通通知）。
        // 1 小时兜底过期：告警是状态快照，过期后下次触发会重新发。
        sendLiveUpdate(
            context = context,
            channelId = BUDGET_LIVE_CHANNEL_ID,
            channelName = BUDGET_LIVE_CHANNEL_NAME,
            channelDesc = BUDGET_LIVE_CHANNEL_DESC,
            notificationId = id,
            title = alert.title,
            content = alert.body,
            clickIntent = clickIntent,
            ongoing = true,
            ongoingTicker = alert.ticker,
            timeoutSeconds = BUDGET_LIVE_TIMEOUT_SECONDS,
            progressPercent = alert.percent,
            largeIcon = categoryIcon ?: android.graphics.drawable.Icon.createWithResource(context, R.mipmap.ic_launcher),
            liveUpdate = wantsLiveUpdate(context),
        )
        return true
    }

    /** 一条预算告警要展示的事实：超级岛与原生实况两条渲染路共用，文案口径只有这一份 */
    internal data class BudgetAlertContent(
        val budgetId: Long,
        val periodKey: String,
        /** 空串 = 总预算 */
        val categoryId: String,
        /** 岛上的次要文本 1：范围（总预算 / 分类名）加周期 */
        val scope: String,
        /** 主要文本行的补充文本：即将超支 / 已超支 */
        val status: String,
        val percent: Int,
        /** 强调色（#RRGGBB）：补充文本与进度条同色 */
        val accentColor: String,
        /** 剩余 / 超出的金额 */
        val balance: String,
        /** 普通通知的标题 / 正文，以及状态栏横条的短文案 */
        val title: String,
        val body: String,
        val ticker: String,
    )

    internal fun budgetAlertContent(trigger: BudgetAlertTrigger): BudgetAlertContent {
        val progress = trigger.progress
        val budget = progress.budget
        val categoryId = budget.categoryId
        val scopeName = if (categoryId.isEmpty()) "总预算" else CategoryCatalog.of(categoryId).name
        val scope = "$scopeName（${periodLabel(budget.periodType)}）"
        val (status, accentColor) = when (trigger.level) {
            BudgetAlertLevel.NEAR_LIMIT -> "即将超支" to BUDGET_NEAR_LIMIT_COLOR
            BudgetAlertLevel.OVER_LIMIT -> "已超支" to BUDGET_OVER_LIMIT_COLOR
        }
        val remaining = progress.remainingCents
        val balance = if (remaining >= 0) "剩余 ${formatMoney(remaining)}" else "超出 ${formatMoney(-remaining)}"
        return BudgetAlertContent(
            budgetId = budget.id,
            periodKey = progress.period.key,
            categoryId = categoryId,
            scope = scope,
            status = status,
            percent = progress.percent,
            accentColor = accentColor,
            balance = balance,
            title = "$scope$status",
            body = "已用 ${progress.percent}%（${formatMoney(progress.spentCents)} / ${formatMoney(progress.amountCents)}），$balance",
            ticker = "$scopeName ${progress.percent}%",
        )
    }

    /** 预算周期的口语说法（通知里用）；自定义区间没有固定叫法，只能说「本期」 */
    private fun periodLabel(type: BudgetPeriodType): String = when (type) {
        BudgetPeriodType.MONTH -> "本月"
        BudgetPeriodType.WEEK -> "本周"
        BudgetPeriodType.YEAR -> "今年"
        BudgetPeriodType.CUSTOM -> "本期"
    }

    /**
     * 发送「今天还没记账」提醒，按**通知样式**分发：
     * - 样式=超级岛（[SuperIslandNotifier.islandAllowed]）：焦点协议代数 ≥ 3（MIUI/HyperOS，
     *   兜底含岛特性检测）时走小米焦点通知，卡片是官方「新图文组件 + 按钮组件1」模板，
     *   右侧的「去记账」直接弹记一笔面板（见 [goAddButton]）；
     * - 其余样式：原生实况通知（Live Updates，[sendNative]；普通样式不请求实况渲染），
     *   不叠加任何 MIUI 焦点参数（两者互斥，详见 [sendNative] 注释）。
     *
     * @param title 主标题；测试发送时传别的文案复用同一条链路
     * @param testMode 测试发送传 true：岛通知用独立 id，避免与真实提醒的岛互相静默替换
     * @return [SuperIslandNotifier.SendResult]：sent = 是否真的发出；detail = 实际走了哪条路
     */
    fun sendRecordReminder(
        context: Context,
        title: String = "今天还没记账",
        content: String = "趁还记得，把今天的收支补上吧",
        testMode: Boolean = false,
    ): SuperIslandNotifier.SendResult {
        if (!canPostNotifications(context)) {
            return SuperIslandNotifier.SendResult(false, "无通知权限，请先在系统设置里允许通知")
        }
        if (SuperIslandNotifier.islandAllowed(context)) {
            return SuperIslandNotifier.sendReminder(
                context,
                title,
                content,
                testMode,
                sideButton = goAddButton(context),
            )
        }
        return sendNative(context, title, content)
    }

    /**
     * 记账提醒卡片右侧的「去记账」：直接弹记一笔面板。
     * 岛上的按钮由系统插件直接触发、不走卡片本体的 autoCancel，所以带个标记，
     * 应用打开后自己把提醒撤下（见 [dismissReminderIfActioned]）。
     */
    private fun goAddButton(context: Context): SuperIslandNotifier.IslandButton =
        SuperIslandNotifier.IslandButton(
            title = "去记账",
            action = PendingIntent.getActivity(
                context,
                REMINDER_GO_ADD_REQUEST,
                Intent(context, MainActivity::class.java).apply {
                    flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
                    putExtra(EXTRA_NAV_ROUTE, Routes.QUICK_ADD)
                    putExtra(EXTRA_FROM_REMINDER, true)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            ),
        )

    /** MainActivity 收到通知意图时调用（冷启动与 onNewIntent 两条路都要调）：来自「去记账」的，撤下提醒 */
    fun dismissReminderIfActioned(context: Context, intent: Intent) {
        if (!intent.getBooleanExtra(EXTRA_FROM_REMINDER, false)) return
        val manager = NotificationManagerCompat.from(context)
        // 试发用的是独立 id，一并撤；cancel 对不存在的通知没有副作用
        manager.cancel(SuperIslandNotifier.NOTIFICATION_ID)
        manager.cancel(SuperIslandNotifier.ISLAND_TEST_NOTIFICATION_ID)
    }

    /**
     * 原生通知路径：只走 Android 官方实时通知（Android 15+ promoted ongoing，
     * Android 16 再加 `setShortCriticalText` 给状态栏芯片）。
     *
     * **刻意不叠加 `miui.focus.param`**：焦点通知与 `PROMOTED_ONGOING` 是两条互斥的
     * 渲染路。HyperOS 3 只要看到焦点参数就按焦点通知接管（真机 dumpsys 显示
     * `focusType=PARAMS`），而原生样式历史遗留的是 protocol 1 模板（HyperOS 3 不认），
     * 结果两头落空：既不上岛，也没有实时通知——这正是「切到原生后实时通知不触发」的原因。
     * 要岛请把通知样式选「小米超级岛」，两条路各管一段，不再互相打架。
     */
    private fun sendNative(context: Context, title: String, content: String): SuperIslandNotifier.SendResult =
        sendLiveUpdate(
            context = context,
            channelId = REMINDER_LIVE_CHANNEL_ID,
            channelName = REMINDER_LIVE_CHANNEL_NAME,
            channelDesc = REMINDER_LIVE_CHANNEL_DESC,
            notificationId = REMINDER_NOTIFICATION_ID,
            title = title,
            content = content,
            clickIntent = Intent(context, MainActivity::class.java).apply {
                flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            },
            ongoing = true,
            ongoingTicker = "记账提醒",
            liveUpdate = wantsLiveUpdate(context),
        )

    /**
     * 原生实况通知（Live Update）通用入口：非岛路（实况样式 / 普通样式 / 岛回落）的统一渲染路。
     * [liveUpdate] = false 时不请求实况渲染——普通通知样式用，输出一条真正的普通通知。
     *
     * 与超级岛路径的分工（互斥，不叠加 extras）：
     * - Android 15+ 附加 `android.requestPromotedOngoing` 请求实况渲染，
     *   Android 16 再加 `setShortCriticalText` 给状态栏芯片（不认 contentTitle/contentText）；
     * - HyperOS 3 会把这条 ongoing 通知渲染成实况卡片，MIUI/HyperOS 之外（或 Android < 15）
     *   就是一条普通 ongoing 通知——行为永远有兜底，不会两头落空；
     * - ongoing = true（不可滑动清除）：实况语义是「活动进行中」，由发送方撤下或
     *   [timeoutSeconds] 兜底过期；识屏结果这条由「保存 / 忽略」按钮 / 导入页收尾撤下。
     *
     * @param ongoingTicker 实况通知的固定短标题（Android 16 状态栏芯片文案；null 不设置）
     * @param timeoutSeconds 秒数；> 0 时附加 setTimeoutAfter 兜底（进程被杀/流程异常时
     *   实况卡自己过期，不会永久占着状态栏）
     * @param actions 通知上的动作按钮（如识屏结果的「忽略」「保存」），按左→右排列
     * @param progressPercent 进度百分比（超出 0~100 按边界取）：传入即带进度条，
     *   实况卡与普通通知都会画出来
     * @param largeIcon 通知右侧的大图标（如分类预算的类别图标）；null = 不带
     * @return [SuperIslandNotifier.SendResult]：sent = 是否真的发出；detail = 实况诊断串
     */
    fun sendLiveUpdate(
        context: Context,
        channelId: String,
        channelName: String,
        channelDesc: String,
        notificationId: Int,
        title: String,
        content: String,
        clickIntent: Intent,
        ongoing: Boolean = true,
        ongoingTicker: String? = null,
        timeoutSeconds: Int = 0,
        actions: List<SuperIslandNotifier.IslandButton> = emptyList(),
        progressPercent: Int? = null,
        largeIcon: android.graphics.drawable.Icon? = null,
        liveUpdate: Boolean = true,
    ): SuperIslandNotifier.SendResult {
        ensureLiveChannel(context, channelId, channelName, channelDesc)
        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            clickIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or
                (if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.M) PendingIntent.FLAG_IMMUTABLE else 0),
        )
        val builder = Notification.Builder(context, channelId)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(content)
            .setContentIntent(pendingIntent)
            // ongoing 与 autoCancel 语义互斥：实况通知由发送方/系统撤下，点掉不该消失
            .setAutoCancel(false)
            // 不带时间戳、不同步到穿戴设备、同 id 重复更新不重复响铃
            .setShowWhen(false)
            .setLocalOnly(true)
            .setOnlyAlertOnce(true)
        progressPercent?.let { builder.setProgress(100, it.coerceIn(0, 100), false) }
        largeIcon?.let { builder.setLargeIcon(it) }
        val liveRequested = liveUpdate && Build.VERSION.SDK_INT >= 35
        if (liveRequested) {
            builder.setOngoing(true)
            builder.addExtras(
                android.os.Bundle().apply { putBoolean("android.requestPromotedOngoing", true) },
            )
            if (Build.VERSION.SDK_INT >= 36) {
                ongoingTicker?.let { runCatching { builder.setShortCriticalText(it) } }
            }
        }
        if (ongoing) {
            builder.setOngoing(true)
            if (timeoutSeconds > 0) {
                // 兜底：流程异常（进程被杀）时通知与实况卡一起过期，不留残影
                builder.setTimeoutAfter(timeoutSeconds * 1000L)
            }
        }
        actions.forEach { button ->
            builder.addAction(Notification.Action.Builder(null, button.title, button.action).build())
        }

        val notification = builder.build()
        val promotedPermGranted = if (Build.VERSION.SDK_INT >= 36) {
            runCatching {
                context.checkSelfPermission("android.permission.POST_PROMOTED_NOTIFICATIONS") ==
                    PackageManager.PERMISSION_GRANTED
            }.getOrDefault(false)
        } else {
            false
        }
        val manager = context.getSystemService(NotificationManager::class.java)
            ?: return SuperIslandNotifier.SendResult(
                false,
                buildLiveDetail(liveRequested, promotedPermGranted, "无通知服务"),
            )
        return try {
            manager.notify(notificationId, notification)
            SuperIslandNotifier.SendResult(
                true,
                buildLiveDetail(liveRequested, promotedPermGranted, null),
            )
        } catch (t: Throwable) {
            Log.w("NotificationHelper", "原生实况通知发送失败", t)
            SuperIslandNotifier.SendResult(
                false,
                buildLiveDetail(liveRequested, promotedPermGranted, t.message ?: t.javaClass.simpleName),
            )
        }
    }

    /** 实况通知渠道：HIGH 重要性（实况渲染建议配高重要性渠道，创建后不可改） */
    private fun ensureLiveChannel(context: Context, channelId: String, channelName: String, channelDesc: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(channelId) != null) return
        manager.createNotificationChannel(
            NotificationChannel(channelId, channelName, NotificationManager.IMPORTANCE_HIGH).apply {
                description = channelDesc
            },
        )
    }

    /** 实况路径的诊断串：只报实况请求与 promoted 权限（不涉及岛参数） */
    private fun buildLiveDetail(
        liveRequested: Boolean,
        promotedPermGranted: Boolean,
        failure: String?,
    ): String = buildString {
        append(if (liveRequested) "实况请求=已附加" else "实况=未请求")
        if (promotedPermGranted || Build.VERSION.SDK_INT >= 36) {
            append(" · promoted权限=${if (promotedPermGranted) "有" else "无"}")
        }
        failure?.let { append(" · 失败:$it") }
    }

    private const val REMINDER_NOTIFICATION_ID = 9001

    /** 「去记账」按钮的 PendingIntent 请求码：与卡片本体（用通知 id）区分开，两者才不会互相覆盖 */
    private const val REMINDER_GO_ADD_REQUEST = 9006

    /** 记账提醒的「去记账」按钮带这个标记：应用打开后据此撤下提醒（见 [dismissReminderIfActioned]） */
    private const val EXTRA_FROM_REMINDER = "from_reminder"

    private const val SCREENSHOT_NOTIFICATION_ID = 9102

    /** 识屏进行中的岛：与结果通知分开，收尾时整条撤下不动结果 */
    private const val SCREENSHOT_PROGRESS_ID = 9104

    /** 识别中岛的存活上限（秒）；异常时岛自己过期，不会永久挂在状态栏 */
    private const val SCREENSHOT_PROGRESS_TIMEOUT_SECONDS = 120

    /**
     * 识屏**进行中**状态提醒：把「正在识屏 / 正在识别」发布成一条进行中的通知。
     *
     * 为什么必须有它：截屏识别发生在用户已经切到微信/支付宝的时刻，界面上什么都不显示，
     * 从点下到出结果之间是一段没有任何反馈的黑洞（无障碍倒计时 3s + OCR 数秒）。
     * 这条通知是这段时间里唯一能看见的进度，识别结束由 [clearScreenshotProgress] 撤下。
     *
     * 呈现路径按**通知样式**分流：
     * - 超级岛（且焦点能力可用）→ 超级岛；
     * - 其余 → 原生实况进行中通知（Android 15+ 渲染实况卡；普通样式不请求实况渲染）。
     *
     * 只有**真的发出去了**才返回 true：调用方据此决定要不要刷文案，
     * 没有通知权限时静默返回 false —— 识屏本身不依赖它。
     *
     * @param title 主标题（岛卡片大字），如「正在识别」
     * @param content 正文（岛卡片小字），说明此刻在做什么
     */
    fun showScreenshotProgress(context: Context, title: String, content: String): Boolean {
        if (!canPostNotifications(context)) return false
        val progressIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            // 识屏结果落导入预览页（原截屏批量导入页已下线）
            putExtra(EXTRA_NAV_ROUTE, Routes.BILL_IMPORT_PREVIEW)
        }
        if (SuperIslandNotifier.islandAllowed(context)) {
            return SuperIslandNotifier.sendIsland(
                context,
                channelId = SCREENSHOT_ISLAND_CHANNEL_ID,
                channelName = SCREENSHOT_ISLAND_CHANNEL_NAME,
                channelDesc = SCREENSHOT_ISLAND_CHANNEL_DESC,
                // 与结果岛（9102）分开：过程态结束要整条撤下，不能把结果一起带走
                notificationId = SCREENSHOT_PROGRESS_ID,
                businessTag = SCREENSHOT_ISLAND_BUSINESS,
                title = title,
                content = content,
                hintTitle = title.take(8),
                clickIntent = progressIntent,
                ongoing = true,
                // 识别一般 10 秒内结束；给到 2 分钟覆盖 OCR/AI 慢的情况，
                // 真出异常（进程被杀）时岛也会自己过期，不会永久占着状态栏
                islandTimeoutSeconds = SCREENSHOT_PROGRESS_TIMEOUT_SECONDS,
            ).sent
        }
        // 非岛回落：原生实况进行中通知（普通样式不请求实况渲染）；
        // 同一条 id，结束时同样由 clearScreenshotProgress 撤下
        return sendLiveUpdate(
            context = context,
            channelId = SCREENSHOT_LIVE_CHANNEL_ID,
            channelName = SCREENSHOT_LIVE_CHANNEL_NAME,
            channelDesc = SCREENSHOT_LIVE_CHANNEL_DESC,
            notificationId = SCREENSHOT_PROGRESS_ID,
            title = title,
            content = content,
            clickIntent = progressIntent,
            ongoing = true,
            ongoingTicker = title.take(8),
            timeoutSeconds = SCREENSHOT_PROGRESS_TIMEOUT_SECONDS,
            liveUpdate = wantsLiveUpdate(context),
        ).sent
    }

    /** 撤下识屏进行中的岛（幂等；无论上岛成功与否都该调用，避免状态残留） */
    fun clearScreenshotProgress(context: Context) {
        SuperIslandNotifier.cancel(context, SCREENSHOT_PROGRESS_ID)
    }

    /**
     * 结果卡片的主要文本「支出 12.50 餐饮」（空格分隔），识屏与全自动共用，两边格式才不会漂移。
     * 标题绝不能为空：系统对空标题直接抛参数异常，整张卡不渲染。
     *
     * @param amount 已格式化的金额：两条链路各用自己的格式化口径，这里只负责拼接
     */
    fun billHeadline(type: TransactionType, amount: String, categoryId: String): String {
        val kind = when (type) {
            TransactionType.EXPENSE -> "支出"
            TransactionType.INCOME -> "收入"
            // 转账页识别出的是 TRANSFER，标成「支出」等于把自己的钱说成花掉了
            TransactionType.TRANSFER -> "转账"
        }
        // 查不到的分类由目录给「未分类」占位，不抛异常
        return "$kind $amount ${CategoryCatalog.of(categoryId).name}"
    }

    /**
     * 无障碍截屏结果提醒。
     *
     * 截屏发生在用户已经切到支付 App 的时刻，识别结果没法当场告诉他，
     * 所以用一条通知把结果与「回来核对」的入口一起给出（点击直达 [route] 指定的页面）。
     * 成功与失败都走这一条，避免「点了没反应、也不知道成没成」。
     *
     * 呈现路径按**通知样式**分流：超级岛（且焦点能力可用）→ 大岛样式超级岛；
     * 其余 → 原生实况通知（Android 15+ 渲染实况卡；普通样式不请求实况渲染）。
     *
     * @param title 主要文本，如「支出 14.00 餐饮」；大岛的缩小态与状态栏横条也只显示它
     * @param body 次要文本：只放备注，不重复金额 / 类别
     * @param route 目标路由，需与 AppRoot 注册的 route 一致（截屏导入页）
     * @param buttons 通知 / 岛上的按钮，按左→右排列（岛 = 按钮组件 4，最多 2 个；
     *   空 = 不带按钮）。超级岛与实况回落路径都会带上；识屏与全自动共用本入口，
     *   按钮由 BillConfirmReceiver 按链路生成
     * @return 是否真的发出去了（无通知权限返回 false）
     */
    fun sendScreenshotNotice(
        context: Context,
        title: String,
        body: String,
        route: String,
        buttons: List<SuperIslandNotifier.IslandButton> = emptyList(),
        /** 大岛展开卡左侧图标（当前识别到的类别图标）；null = 应用图标 */
        islandIcon: android.graphics.drawable.Icon? = null,
    ): Boolean {
        if (!canPostNotifications(context)) return false

        val clickIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_NAV_ROUTE, route)
        }

        // 通知样式=超级岛且本机支持焦点通知时上岛；否则实况/普通由 wantsLiveUpdate 决定
        if (SuperIslandNotifier.islandAllowed(context)) {
            return SuperIslandNotifier.sendIsland(
                context,
                channelId = SCREENSHOT_ISLAND_CHANNEL_ID,
                channelName = SCREENSHOT_ISLAND_CHANNEL_NAME,
                channelDesc = SCREENSHOT_ISLAND_CHANNEL_DESC,
                notificationId = SCREENSHOT_NOTIFICATION_ID,
                businessTag = SCREENSHOT_ISLAND_BUSINESS,
                title = title,
                content = body,
                // 状态栏横条 / 缩小态就是标题本身，不截断：「支出 14.00 餐饮」截 8 字会被截坏
                hintTitle = title,
                clickIntent = clickIntent,
                islandButtons = buttons,
                // 识屏结果用大岛样式（展开卡 + 「忽略 / 保存」双按钮）：金额、类别一眼可读
                largeIsland = true,
                islandIcon = islandIcon,
                // 岛的存活时长对齐 Maling-Island 的 120s：结果卡不宜挂一小时，
                // 过时只收岛，通知仍在通知栏里（点开进导入页的路不丢）
                islandTimeoutSeconds = 120,
            ).sent
        }

        // 非岛回落：原生实况通知；「忽略 / 保存」不能丢——岛不可用时这两个操作还在
        return sendLiveUpdate(
            context = context,
            channelId = SCREENSHOT_LIVE_CHANNEL_ID,
            channelName = SCREENSHOT_LIVE_CHANNEL_NAME,
            channelDesc = SCREENSHOT_LIVE_CHANNEL_DESC,
            notificationId = SCREENSHOT_NOTIFICATION_ID,
            title = title,
            content = body,
            clickIntent = clickIntent,
            ongoing = true,
            ongoingTicker = title,
            timeoutSeconds = SCREENSHOT_RESULT_LIVE_TIMEOUT_SECONDS,
            actions = buttons,
            liveUpdate = wantsLiveUpdate(context),
        ).sent
    }

    /** 撤下截屏结果通知/岛（「保存」「忽略」按钮收尾时由接收器调用） */
    fun cancelScreenshotNotice(context: Context) {
        runCatching { NotificationManagerCompat.from(context).cancel(SCREENSHOT_NOTIFICATION_ID) }
    }

    /** 周期账单这次自动记下的一笔：通知只关心「类型 金额 类别」和备注 */
    data class RecurringNoticeBill(
        val type: TransactionType,
        val amountCents: Long,
        val categoryId: String,
        val note: String,
    )

    /**
     * 周期账单自动记账结果提醒（此前自动记账完全静默，用户不知道规则执行了没有）。
     * 呈现路径按**通知样式**分流：超级岛（且焦点能力可用）→ 超级岛，点击进周期账单管理页；
     * 其余 → 原生实况通知（Android 15+ 渲染实况卡；普通样式不请求实况渲染）：正文写明这次记了什么，
     * 只记一笔时右侧带它的类别图标，状态栏短文案报笔数。
     *
     * @param bills 这次自动记下的账；空 = 不发
     * @return 是否真的发出（无权限 / 没有账返回 false）
     */
    fun sendRecurringNotice(context: Context, bills: List<RecurringNoticeBill>): Boolean {
        if (bills.isEmpty() || !canPostNotifications(context)) return false

        val title = "周期账单已自动记账"
        val clickIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
            putExtra(EXTRA_NAV_ROUTE, Routes.RECURRING_MANAGE)
        }

        if (SuperIslandNotifier.islandAllowed(context)) {
            return SuperIslandNotifier.sendIsland(
                context,
                channelId = RECURRING_ISLAND_CHANNEL_ID,
                channelName = RECURRING_ISLAND_CHANNEL_NAME,
                channelDesc = RECURRING_ISLAND_CHANNEL_DESC,
                notificationId = RECURRING_NOTIFICATION_ID,
                businessTag = RECURRING_ISLAND_BUSINESS,
                title = title,
                content = "按规则自动记了 ${bills.size} 笔账，点击查看周期账单",
                hintTitle = title.take(8),
                clickIntent = clickIntent,
            ).sent
        }

        // 非岛回落：原生实况通知（1 小时兜底过期，避免实况卡常驻通知栏）
        return sendLiveUpdate(
            context = context,
            channelId = RECURRING_LIVE_CHANNEL_ID,
            channelName = RECURRING_LIVE_CHANNEL_NAME,
            channelDesc = RECURRING_LIVE_CHANNEL_DESC,
            notificationId = RECURRING_NOTIFICATION_ID,
            title = title,
            content = recurringLiveBody(bills),
            clickIntent = clickIntent,
            ongoing = true,
            ongoingTicker = "周期账单 ${bills.size} 笔",
            timeoutSeconds = RECURRING_LIVE_TIMEOUT_SECONDS,
            // 记了多笔时没有哪一个分类能代表全部，退回应用图标
            largeIcon = bills.singleOrNull()?.let { categoryNotificationIcon(context, it.categoryId) }
                ?: android.graphics.drawable.Icon.createWithResource(context, R.mipmap.ic_launcher),
            liveUpdate = wantsLiveUpdate(context),
        ).sent
    }

    /**
     * 实况卡正文：只记一笔时直接写「类型 金额 类别 · 备注」；多笔先报笔数再逐笔列出，
     * 不点开就知道自动记了什么
     */
    internal fun recurringLiveBody(bills: List<RecurringNoticeBill>): String {
        val items = bills.map { bill ->
            listOf(billHeadline(bill.type, formatMoney(bill.amountCents), bill.categoryId), bill.note.trim())
                .filter { it.isNotEmpty() }
                .joinToString(" · ")
        }
        return if (items.size == 1) items[0] else "共 ${items.size} 笔：${items.joinToString("、")}"
    }

    /**
     * 通知 id：按「预算 + 周期 + 级别」稳定派生。
     * 同一组合复用同一条通知（更新内容而不堆叠），不同组合互不影响。
     */
    private fun notificationId(
        budgetId: Long,
        periodKey: String,
        level: BudgetAlertLevel,
    ): Int = ("$budgetId|$periodKey|${level.name}").hashCode() and 0x7FFF_FFFF
}
