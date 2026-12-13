package com.iji.app.reminder

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.graphics.drawable.Icon
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.provider.Settings
import android.util.Log
import com.iji.app.MainActivity
import com.iji.app.R
import com.iji.app.data.repository.SettingsRepository
import com.iji.app.shizuku.ShizukuBridge
import com.iji.app.shizuku.ShizukuState
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.atomic.AtomicLong

/**
 * 小米超级岛（焦点通知）样式的记账提醒。
 *
 * 实现口径来自 NexioSchedule 与 Hyper-pick-up-code：往一条普通通知的 extras 里塞
 * `miui.focus.param`（岛卡片的参数 JSON）与 `miui.focus.pics`（岛上的图标 Bundle），
 * MIUI/HyperOS 的状态栏框架识别到这两项就会把它渲染成超级岛。
 *
 * 焦点通知有两代协议：老 MIUI 走 `protocol: 1`（NexioSchedule），HyperOS 2+ 走
 * `protocol: 3`（Hyper-pick-up-code，读系统设置 `notification_focus_protocol` 判定），
 * 协议发错一代系统会当普通通知处理——这正是「发了却不上岛」的最常见原因。
 * 另外第三方应用可能被云端白名单校验拦下：Shizuku 可用时借它短暂切断
 * 小米推送框架（XMSF）的网络，断网窗口内本地 notify 会跳过校验直接上岛，发完立即恢复。
 */
object SuperIslandNotifier {

    private const val TAG = "SuperIslandNotifier"

    /** 独立渠道且重要性高、允许绕过勿扰：不然用户开勿扰后岛会被一并屏蔽 */
    const val CHANNEL_ID = "record_reminder_island"
    const val NOTIFICATION_ID = 9002

    /**
     * 测试发送专用 id（对齐 NexioSchedule 的测试岛独立 ID）：同 id 重复发会被岛框架
     * 视为静默替换、不重新浮出，测试与真实提醒必须分开。
     */
    const val ISLAND_TEST_NOTIFICATION_ID = 5000

    private const val CHANNEL_NAME = "记账提醒（超级岛）"
    private const val CHANNEL_DESC = "以小米超级岛（焦点通知）样式显示的记账提醒"

    /** 官方必选：运营场景标识，岛框架靠它归类 */
    private const val BUSINESS_TAG = "record_reminder"

    /** 同一条岛的更新序号，保证多次 notify 不乱序 */
    private val sequence = AtomicLong(System.currentTimeMillis() / 1000)

    /** 超级岛展开光效（outer_glow）的设置键；默认开，对齐 NexioSchedule 的默认值 */
    const val KEY_ISLAND_GLOW = "island_glow"

    /**
     * 通知样式三选一（普通通知 / 原生实况通知 / 小米超级岛），全部通知发送点的唯一分流依据。
     * 老版本只有布尔岛开关（[KEY_SUPER_ISLAND]），读不到新键时按 开=岛 / 关=实况 迁移。
     */
    const val KEY_NOTIFICATION_STYLE = "notification_style"

    private fun styleKey(style: NotificationStyle): String = when (style) {
        NotificationStyle.NORMAL -> "normal"
        NotificationStyle.LIVE -> "live"
        NotificationStyle.ISLAND -> "island"
    }

    /** 当前通知样式（缺省走迁移：老开关开=岛，关 / 未设置=实况，与旧默认行为一致） */
    fun notificationStyle(context: Context): NotificationStyle =
        when (SettingsRepository.getString(context, KEY_NOTIFICATION_STYLE, "")) {
            "normal" -> NotificationStyle.NORMAL
            "island" -> NotificationStyle.ISLAND
            "live" -> NotificationStyle.LIVE
            else ->
                if (SettingsRepository.getBoolean(context, KEY_SUPER_ISLAND, false)) {
                    NotificationStyle.ISLAND
                } else {
                    NotificationStyle.LIVE
                }
        }

    fun setNotificationStyle(context: Context, style: NotificationStyle) {
        SettingsRepository.setString(context, KEY_NOTIFICATION_STYLE, styleKey(style))
    }

    /**
     * 旧版超级岛布尔开关键：只作为 [KEY_NOTIFICATION_STYLE] 缺省时的迁移依据
     * （开=岛 / 关=实况），不再有写入方。
     */
    const val KEY_SUPER_ISLAND = "super_island_enabled"

    /**
     * 统一上岛判定（全部通知发送点的唯一分流依据）：
     * 通知样式选「小米超级岛」且本机焦点通知能力可用（协议 ≥ 3）才走超级岛；
     * 其余走原生实况通知（岛回落 / 实况样式）或普通通知（普通样式不请求实况渲染，
     * 见 [NotificationHelper.sendLiveUpdate] 的 liveUpdate 参数）。
     */
    fun islandAllowed(context: Context): Boolean =
        notificationStyle(context) == NotificationStyle.ISLAND && islandLevel(context) >= 3

    /** 岛展开光效开关：展开超级岛时的外侧辉光动效（JSON 的 outEffectSrc 字段） */
    fun isGlowEnabled(context: Context): Boolean =
        SettingsRepository.getBoolean(context, KEY_ISLAND_GLOW, true)

    /** 发送结果：sent = 通知是否真的发出；detail = 实际走了哪条路，给设置页的提示用 */
    data class SendResult(val sent: Boolean, val detail: String)

    /** 通知 / 岛上的一个文字按钮：[title] 是文案，[action] 是点击后触发的 PendingIntent */
    data class IslandButton(val title: String, val action: PendingIntent)

    /**
     * 「文本组件1 + 识别图形组件1 + 进度组件2」模板的卡片内容（预算提醒）：
     * 次要文本行在上、主要文本行在下，其下一条进度条，右上角一个图标。
     *
     * @param content 次要文本 1；[subContent] 次要文本 2（非空时两者之间带「|」分隔）
     * @param title 主要文本 1；[extraTitle] 补充文本（与主要文本之间带「|」，用 [accentColor] 着色）
     * @param percent 进度百分比；超过 100 按满格显示
     * @param accentColor 强调色（#RRGGBB）：补充文本与进度条同色
     * @param customIcon true = 右上角用 [sendIsland] 传入的类别图标；false = 应用图标
     */
    data class ProgressCard(
        val content: String,
        val subContent: String,
        val title: String,
        val extraTitle: String,
        val percent: Int,
        val accentColor: String,
        val customIcon: Boolean,
    )

    /** 官方「按钮组件4」（纯文字按钮）的按钮数上限 */
    private const val MAX_TEXT_BUTTONS = 2

    /**
     * 主按钮（最右，如「保存」）的底色与文字色：淡蓝底 + 深蓝字。
     * 白字压在淡蓝底上对比度不到 2:1，几乎看不清，所以文字色必须跟着换。
     */
    internal const val PRIMARY_BUTTON_BG = "#A8CFFF"
    internal const val PRIMARY_BUTTON_TITLE = "#14418F"

    // ── 设备能力检测（三项都只做只读探测，异常一律当「不支持」）──

    /** 系统是否开了超级岛特性开关（非小米 / 未开机型开关时为 false） */
    fun isIslandFeature(): Boolean = runCatching {
        val method = Class.forName("android.os.SystemProperties")
            .getMethod("getBoolean", String::class.java, Boolean::class.javaPrimitiveType)
        method.invoke(null, "persist.sys.feature.island", false) as Boolean
    }.getOrDefault(false)

    /** 焦点通知协议代数：0 = 未知（读不到设置项），3 = HyperOS 2+ */
    fun focusProtocol(context: Context): Int = runCatching {
        Settings.System.getInt(context.contentResolver, "notification_focus_protocol")
    }.getOrDefault(0)

    /** 是否 MIUI / HyperOS（读 ro.miui.ui.version.name，非小米机型为空串） */
    fun isMiui(): Boolean = runCatching {
        val get = Class.forName("android.os.SystemProperties").getMethod("get", String::class.java)
        !(get.invoke(null, "ro.miui.ui.version.name") as? String).isNullOrBlank()
    }.getOrDefault(false)

    /**
     * 设备该按哪代焦点协议发。官方判定是系统设置 `notification_focus_protocol`
     * （1/2 = 老焦点模板，3 = HyperOS 3 超级岛模板）；读不到（0）时兜底——
     * 只要是 MIUI/HyperOS 就按 3 发：发错一代系统最多当普通通知处理，不会更糟。
     * 注意不要拿 `persist.sys.feature.island` 当硬门槛：小米 14 这类挖孔屏机型上
     * 该属性可能为 false，但它照样支持焦点通知。
     */
    fun islandLevel(context: Context): Int {
        focusProtocol(context).takeIf { it >= 1 }?.let { return it }
        return if (isMiui() || isIslandFeature()) 3 else 0
    }

    /** 本应用是否有焦点通知展示权限（HyperOS 状态栏框架的白名单判定） */
    fun hasFocusPermission(context: Context): Boolean = runCatching {
        val uri = Uri.parse("content://miui.statusbar.notification.public")
        val args = Bundle().apply { putString("package", context.packageName) }
        context.contentResolver.call(uri, "canShowFocus", null, args)
            ?.getBoolean("canShowFocus", false) ?: false
    }.getOrDefault(false)

    /**
     * 发一条超级岛样式的记账提醒（通用入口 [sendIsland] 的记账提醒特化）。
     * Shizuku 可用时总是走 XMSF 断网窗口（100ms 实测口径）；
     * 失败不抛异常，结果与路径都在 [SendResult] 里。
     *
     * @param testMode 测试发送用独立通知 id：同 id 重复发会被岛框架视为静默替换
     *   （不重新浮出），测试与真实提醒分开才不会互相干扰
     * @param sideButton 卡片右侧的文字按钮（「去记账」），见 [sendIsland] 的同名参数
     */
    fun sendReminder(
        context: Context,
        title: String,
        content: String,
        testMode: Boolean = false,
        sideButton: IslandButton? = null,
    ): SendResult = sendIsland(
        context,
        channelId = CHANNEL_ID,
        channelName = CHANNEL_NAME,
        channelDesc = CHANNEL_DESC,
        notificationId = if (testMode) ISLAND_TEST_NOTIFICATION_ID else NOTIFICATION_ID,
        businessTag = BUSINESS_TAG,
        title = title,
        content = content,
        hintTitle = title.take(8),
        clickIntent = Intent(context, MainActivity::class.java).apply {
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_CLEAR_TOP
        },
        sideButton = sideButton,
    )

    /**
     * 通用焦点通知（超级岛）发送入口：任意业务（记账提醒 / 预算提醒 / 截屏状态 /
     * 周期账单自动记账）都能借它上岛，渠道、通知 id、business 标识、点击行为各自独立。
     *
     * 岛参数整体采用 NexioSchedule 的成熟结构（协议 1：baseInfo 卡片 + hintInfo 底栏 +
     * 模板 2 岛区域 + islandTimeout 3600），在 HyperOS 2/3 上经其用户群充分验证，
     * 没有模板 16 的图标位/组件替换坑。展开卡按钮由 hintInfo.actionInfo 的
     * actionIntent URI（actionIntentType=1 跳 Activity）承载，不需要 actions Bundle。
     *
     * @param title 展开卡主要文本；大岛样式下缩小态与状态栏横条也只显示它
     * @param content 展开卡次要文本（大岛样式下只放备注）；普通岛是副行
     * @param hintTitle 底部横条的短文案（横条空间窄，过长必出省略号）
     * @param clickIntent 点击展开卡/横条时的跳转意图（同时用于按钮的 intent URI）
     * @param islandButtons 大岛展开卡的文字按钮，按左→右排列、最多 [MAX_TEXT_BUTTONS] 个；
     *   仅 [largeIsland] 生效，承载方式见下方实现（识屏结果的「保存」用广播，
     *   点按钮直接入账，不必回应用）
     * @param ongoing 进行中（不可滑动清除，靠 [cancel] 或超时结束）。识屏「正在识别」
     *   这类过程态用它：用户此刻在别的 App 上，岛是唯一的进度反馈，不能被误清除
     * @param islandTimeoutSeconds 岛存活秒数；过程态给短值（分钟级），
     *   万一流程异常没走到收尾，岛自己消失，不会永久占着状态栏
     * @param sideButton 卡片右侧的单个文字按钮（官方「按钮组件1」的文字按钮，靠右垂直居中）。
     *   传入后协议 3 的卡片换成「新图文组件 + 按钮组件1」模板，见 [islandParamsJsonV3SideButton]；
     *   与 [islandButtons] 互斥使用
     * @param progressCard 「文本组件1 + 识别图形组件1 + 进度组件2」模板的卡片内容（预算提醒），
     *   见 [islandParamsJsonV3Progress]；传入后协议 3 用它取代 [title] / [content] 排卡片
     */
    fun sendIsland(
        context: Context,
        channelId: String,
        channelName: String,
        channelDesc: String,
        notificationId: Int,
        businessTag: String,
        title: String,
        content: String,
        hintTitle: String,
        clickIntent: Intent,
        islandButtons: List<IslandButton> = emptyList(),
        ongoing: Boolean = false,
        islandTimeoutSeconds: Int = 3600,
        /** 大岛样式（islandProperty=2，展开卡片直接浮出）；默认普通岛 */
        largeIsland: Boolean = false,
        /** 卡片上的自定义图标（当前识别到 / 告警的类别图标）；null = 用应用图标 */
        islandIcon: Icon? = null,
        sideButton: IslandButton? = null,
        progressCard: ProgressCard? = null,
    ): SendResult {
        ensureChannel(context, channelId, channelName, channelDesc)

        val level = islandLevel(context)
        val focusAllowed = hasFocusPermission(context)

        val pendingIntent = PendingIntent.getActivity(
            context,
            notificationId,
            clickIntent,
            PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
        )

        // 岛按钮（协议 3）：按钮不在 JSON 参数里，而是 extras 的 `miui.focus.actions`
        // Bundle（Maling-Island 真机验证的承载方式）。JSON 的 action 只写键名，SystemUI
        // 拿键名到 Bundle 里取 PendingIntent，两边必须同名（见 [textButtonActionKey]）。
        val cardActions = if (level >= 3) {
            (islandButtons.take(MAX_TEXT_BUTTONS) + listOfNotNull(sideButton))
                .map { Notification.Action.Builder(null, it.title, it.action).build() }
        } else {
            emptyList()
        }

        fun buildIslandNotification(params: String): Notification {
            val b = Notification.Builder(context, channelId)
                .setSmallIcon(R.drawable.ic_notification)
                .setContentTitle(title)
                .setContentText(content)
                .setContentIntent(pendingIntent)
                // ongoing 与 autoCancel 语义互斥：进行中的岛由调用方撤下，点掉不该消失
                .setAutoCancel(!ongoing)
                // 不带时间戳、不同步到穿戴设备、同岛重复更新不重复响铃
                .setShowWhen(false)
                .setLocalOnly(true)
                .setOnlyAlertOnce(true)
            if (ongoing) {
                b.setOngoing(true)
                    .setCategory(Notification.CATEGORY_PROGRESS)
                    // 兜底：流程异常（进程被杀）时通知与岛一起过期，不留残影
                    .setTimeoutAfter(islandTimeoutSeconds * 1000L)
            }
            // 通知栏里降级成普通通知时也带上进度条，与岛上的进度组件同一个意思
            progressCard?.let { b.setProgress(100, it.percent.coerceIn(0, 100), false) }
            b.addExtras(picsExtras(context, islandIcon))
            if (cardActions.isNotEmpty()) {
                // 通知栏同序按钮：不上岛的渲染（降级成普通通知）也保住这些操作
                cardActions.forEach { b.addAction(it) }
                b.addExtras(
                    Bundle().apply {
                        putBundle(
                            "miui.focus.actions",
                            Bundle().apply {
                                cardActions.forEachIndexed { index, cardAction ->
                                    putParcelable(textButtonActionKey(index), cardAction)
                                }
                                // 大岛主按钮（最右）再挂到两个老键上：协议 3 真机只验证过这两个键名能被回调
                                if (largeIsland) {
                                    cardActions.last().let { primary ->
                                        putParcelable("miui.focus.action_complete", primary)
                                        putParcelable("miui.focus.action_hint_v2", primary)
                                    }
                                }
                            },
                        )
                    },
                )
            }
            b.extras.putString("miui.focus.param", params)
            return b.build()
        }

        val clickUri = clickIntent.toUri(Intent.URI_INTENT_SCHEME)
        // 协议按设备选：HyperOS 3（focusProtocol = 3）只认 protocol 3 的模板，
        // 拿 protocol 1 发过去 SystemUI 会建出岛事件但**不渲染**（真机 logcat 实测：
        // DynamicIslandEventCoordinator 收到 UpdateDynamicIsland，屏幕上什么都没有）。
        val params = when {
            level >= 3 && largeIsland -> islandParamsJsonV3Large(
                title = title,
                content = content,
                businessTag = businessTag,
                ticker = hintTitle,
                buttonTitles = islandButtons.take(MAX_TEXT_BUTTONS).map { it.title },
                islandTimeoutSeconds = islandTimeoutSeconds,
                glowEnabled = isGlowEnabled(context),
                clickTargetPage = MainActivity::class.java.name,
            )
            level >= 3 && sideButton != null -> islandParamsJsonV3SideButton(
                title = title,
                content = content,
                businessTag = businessTag,
                ticker = hintTitle,
                buttonTitle = sideButton.title,
                islandTimeoutSeconds = islandTimeoutSeconds,
                glowEnabled = isGlowEnabled(context),
            )
            level >= 3 && progressCard != null -> islandParamsJsonV3Progress(
                progressCard = progressCard,
                businessTag = businessTag,
                ticker = hintTitle,
                islandTimeoutSeconds = islandTimeoutSeconds,
                glowEnabled = isGlowEnabled(context),
            )
            level >= 3 -> islandParamsJsonV3(
                title = title,
                content = content,
                businessTag = businessTag,
                ticker = hintTitle,
                islandTimeoutSeconds = islandTimeoutSeconds,
                glowEnabled = isGlowEnabled(context),
            )
            else -> islandParamsJson(
                title = title,
                content = content,
                businessTag = businessTag,
                hintTitle = hintTitle,
                clickUri = clickUri,
                glowEnabled = isGlowEnabled(context),
                islandTimeoutSeconds = islandTimeoutSeconds,
            )
        }
        val notification = buildIslandNotification(params)

        // 焦点通知需要过白名单：直发时校验在线执行、未过会回落普通通知（实测）；
        // Shizuku 可用时走断网窗口（100ms，真机实测有效口径），校验被跳过直接上岛。
        // 窗口全局串行（见 ShizukuBridge.withXmsfBypass），连续测试不会互相踩。
        val manager = context.getSystemService(NotificationManager::class.java)
        val (sent, bypassed) = ShizukuBridge.withXmsfBypass(context) {
            try {
                if (manager == null) {
                    false
                } else {
                    manager.notify(notificationId, notification)
                    true
                }
            } catch (t: Throwable) {
                Log.w(TAG, "超级岛通知发送失败", t)
                false
            }
        }

        val bypassText = when {
            bypassed -> "已生效"
            ShizukuBridge.state(context) == ShizukuState.READY -> "调用失败"
            else -> "未生效（Shizuku 未授权或未运行）"
        }
        // 诊断串尽量全：真机上只看它就能判定走哪条分支、卡在哪一环
        val detail = "岛 protocol=$level · 岛特性=${if (isIslandFeature()) "√" else "×"}" +
            " · MIUI=${if (isMiui()) "√" else "×"} · 焦点权限=${if (focusAllowed) "有" else "无"}" +
            " · bypass=$bypassText"
        return SendResult(sent, detail)
    }

    /** 撤下一条岛通知（进行中状态收尾；幂等，通知不存在时也安全） */
    fun cancel(context: Context, notificationId: Int) {
        runCatching {
            context.getSystemService(NotificationManager::class.java)?.cancel(notificationId)
        }
    }

    private fun ensureChannel(context: Context, channelId: String, channelName: String, channelDesc: String) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.O) return
        val manager = context.getSystemService(NotificationManager::class.java) ?: return
        if (manager.getNotificationChannel(channelId) != null) return
        manager.createNotificationChannel(
            NotificationChannel(channelId, channelName, NotificationManager.IMPORTANCE_HIGH).apply {
                description = channelDesc
                setBypassDnd(true)
            },
        )
    }

    /**
     * 岛上的图标：对齐 NexioSchedule，只备 4 个键、全部用桌面图标（岛参数只引用
     * pic_small / pic_small_dark，缩略岛显示应用图标）。
     *
     * 大岛展开卡另备「类别图标」键 `miui.focus.pic_category`（含 dark 同图）：
     * 展开卡左侧大图标显示当前识别到的分类（彩色圆底 + 白线素材 / 首字徽标），
     * 由调用方按识别结果合成（见 `categoryNotificationBitmap`）。
     * internal：现在只服务超级岛路径；原生实时通知刻意不再叠加焦点 extras。
     */
    internal fun picsExtras(context: Context, islandIcon: Icon? = null): Bundle = Bundle().apply {
        val icon = Icon.createWithResource(context, R.mipmap.ic_launcher)
        putBundle(
            "miui.focus.pics",
            Bundle().apply {
                // 协议 1 用的键
                putParcelable("miui.focus.pic_app_icon", icon)
                putParcelable("miui.focus.pic_app_icon_dark", icon)
                putParcelable("miui.focus.pic_small", icon)
                putParcelable("miui.focus.pic_small_dark", icon)
                // 协议 3 用的键（见 islandParamsJsonV3 / V3Large）；两套键同时带上，
                // 系统按自己那代协议取用，多余的键会被忽略
                putParcelable("miui.focus.pic_app", icon)
                putParcelable("miui.focus.pic_icon_main", icon)
                putParcelable("miui.focus.pic_ticker", icon)
                putParcelable("miui.focus.pic_aod", icon)
                if (islandIcon != null) {
                    putParcelable("miui.focus.pic_category", islandIcon)
                    putParcelable("miui.focus.pic_category_dark", islandIcon)
                }
            },
        )
    }

    /**
     * 岛参数（协议 1），结构逐字段对齐 NexioSchedule 的 buildIslandParamsJson——
     * 其在 HyperOS 2/3 上经用户群充分验证：
     * - 卡片 = baseInfo（标题+正文，纯文本无图标位，天然对齐）+ hintInfo（底栏短文案
     *   + 「查看」按钮，按钮走 actionInfo.actionIntent URI，actionIntentType=1 跳
     *   Activity，无需 actions Bundle）；
     * - 岛 = 模板 2（左标题右正文）+ 缩略态应用图标，islandTimeout=3600 让岛存活
     *   一小时（不随应用退场立即消失）。
     * 布局实验教训：模板 16 的 iconTextInfo/baseInfo 混搭都会让参数不被识别，勿再动。
     */
    internal fun islandParamsJson(
        title: String,
        content: String,
        businessTag: String,
        hintTitle: String,
        clickUri: String,
        glowEnabled: Boolean = true,
        islandTimeoutSeconds: Int = 3600,
    ): String {
        val paramV2 = JSONObject().apply {
            put("business", businessTag)
            put("protocol", 1)
            put("enableFloat", true)
            put("updatable", true)
            // 展开岛的外侧辉光光效；关掉时传空串（NexioSchedule 同款开关的取值口径）
            put("outEffectSrc", if (glowEnabled) "outer_glow" else "")
            put("reopen", "reopen")
            put("sequence", sequence.incrementAndGet())
            put("aodTitle", title)

            put("baseInfo", JSONObject().apply {
                put("type", 2)
                put("title", title)
                put("content", content)
                put("subTitle", "")
                put("extraTitle", "")
                put("specialTitle", "")
                put("subContent", "")
                put("picFunction", "")
                put("showDivider", true)
                put("showContentDivider", false)
                put("colorTitle", "#111111")
                put("colorTitleDark", "#ffffff")
                put("colorContent", "#333333")
                put("colorContentDark", "#cccccc")
            })

            put("picInfo", JSONObject().apply {
                put("type", 1)
                put("pic", "")
            })

            put("hintInfo", JSONObject().apply {
                put("type", 2)
                put("title", hintTitle)
                put("content", "")
                put("timerInfo", JSONObject().apply {
                    put("timerType", 0)
                    put("timerWhen", 0)
                    put("timerTotal", 0)
                    put("timerSystemCurrent", 0)
                })
                put("subContent", "")
                put("subTitle", "")
                put("colorContent", "#666666")
                put("colorContentDark", "#aaaaaa")
                put("colorTitle", "#222222")
                put("colorTitleDark", "#eeeeee")
                put("colorSubContent", "#666666")
                put("colorSubContentDark", "#aaaaaa")
                put("colorSubTitle", "#222222")
                put("colorSubTitleDark", "#eeeeee")
                put("actionInfo", JSONObject().apply {
                    put("action", "miui.focus.action_hint_v2")
                    put("actionTitle", "查看")
                    put("actionTitleColor", "#FFFFFF")
                    put("actionTitleColorDark", "#FFFFFF")
                    put("actionBgColor", "#3482FF")
                    put("actionBgColorDark", "#3482FF")
                    // 1 = url to activity：直接拉起应用，不用再建广播接收器
                    put("actionIntentType", 1)
                    put("actionIntent", clickUri)
                })
            })

            put("param_island", JSONObject().apply {
                put("islandProperty", 1)
                put("islandTimeout", islandTimeoutSeconds)
                put("bigIslandArea", JSONObject().apply {
                    put("templateNo", 2)
                    put("imageTextInfoLeft", JSONObject().apply {
                        put("type", 1)
                        put("textInfo", JSONObject().apply {
                            put("title", title)
                            put("content", "")
                            put("showHighlightColor", false)
                            put("narrowFont", false)
                        })
                    })
                    put("textInfo", JSONObject().apply {
                        put("frontTitle", "")
                        put("title", content)
                        put("content", "")
                        put("showHighlightColor", false)
                        put("narrowFont", false)
                    })
                })
                put("smallIslandArea", JSONObject().apply {
                    put("picInfo", JSONObject().apply {
                        put("type", 1)
                        put("pic", "miui.focus.pic_small")
                        put("picDark", "miui.focus.pic_small_dark")
                    })
                })
            })
        }
        return JSONObject().put("param_v2", paramV2).toString()
    }

    /**
     * 协议 3（HyperOS 2/3 超级岛）参数，结构对齐 Maling-Island 的「正在识别」模板
     * （`IslandNotificationHelper.RECOGNITION_TEMPLATE`，同项目另一条取餐码模板也同族）。
     *
     * 与协议 1 的差别（都是实测得出的）：
     * - 顶层多 `ticker` / `tickerPic` / `isShowNotification` / `islandFirstFloat` / `timeout`
     *   / `aodTitle` / `aodPic`：少了这些，SystemUI 会建出岛事件但不浮出；
     * - `param_island` 用 `imageTextInfoLeft` + `imageTextInfoRight` 两栏（左图标右文字），
     *   而不是协议 1 的 `templateNo = 2` 模板号；
     * - 没有 `hintInfo`（协议 1 的底栏 + 「查看」按钮在协议 3 里换成 shareData/actions）；
     * - 图标键换成 `miui.focus.pic_app` / `pic_ticker` / `pic_aod`（见 [picsExtras]）。
     *
     * @param ticker 状态栏横条与 AOD 的短文案（字符数很少，过长会被截断）
     */
    internal fun islandParamsJsonV3(
        title: String,
        content: String,
        businessTag: String,
        ticker: String,
        islandTimeoutSeconds: Int = 3600,
        glowEnabled: Boolean = true,
    ): String {
        val paramV3 = v3Envelope(businessTag, ticker, islandTimeoutSeconds, glowEnabled) {
            put("picInfo", JSONObject().apply {
                put("type", 1)
                put("pic", "miui.focus.pic_app")
                put("picDark", "miui.focus.pic_app")
                put("loop", false)
                put("autoplay", false)
                put("number", 0)
            })

            put("param_island", v3IslandArea(title, content, islandProperty = 1, islandTimeoutSeconds))

            put("baseInfo", JSONObject().apply {
                put("type", 2)
                put("title", title)
                put("content", content)
                put("showDivider", false)
                put("showContentDivider", false)
                put("colorTitle", "#000000")
                put("colorTitleDark", "#FFFFFF")
                put("colorContent", "#666666")
                put("colorContentDark", "#AAAAAA")
            })
        }
        return JSONObject().put("param_v2", paramV3).toString()
    }

    /**
     * 协议 3「新图文组件 + 按钮组件 1」参数（记账提醒）：左侧应用图标 + 标题 / 正文，
     * 右侧一个文字按钮。系统按组件组合认模板：`iconTextInfo` 落 A 区、`actions` 落 C 区
     * （靠右垂直居中）；别再带 `picInfo` / `baseInfo` / `hintInfo`，会凑成别的模板。
     *
     * @param buttonTitle 文字按钮文案；点击靠 extras 里与 [textButtonActionKey] 同名的 PendingIntent
     */
    internal fun islandParamsJsonV3SideButton(
        title: String,
        content: String,
        businessTag: String,
        ticker: String,
        buttonTitle: String,
        islandTimeoutSeconds: Int = 3600,
        glowEnabled: Boolean = true,
    ): String {
        val paramV3 = v3Envelope(businessTag, ticker, islandTimeoutSeconds, glowEnabled) {
            put("param_island", v3IslandArea(title, content, islandProperty = 1, islandTimeoutSeconds))

            put("iconTextInfo", JSONObject().apply {
                // 1 = 视频、2 = 手电，其余都是静态图标；深色模式取 srcDark，缺了图标整块隐藏
                put("animIconInfo", JSONObject().apply {
                    put("type", 0)
                    put("src", "miui.focus.pic_app")
                    put("srcDark", "miui.focus.pic_app")
                })
                put("title", htmlEscape(title))
                put("content", htmlEscape(content))
                put("colorTitle", "#000000")
                put("colorTitleDark", "#FFFFFF")
                put("colorContent", "#666666")
                put("colorContentDark", "#AAAAAA")
            })

            put("actions", JSONArray().apply {
                put(JSONObject().apply {
                    // 2 = 文字按钮（只允许一个，不能与图标按钮混用）；配色不指定 = 系统默认药丸
                    put("type", 2)
                    put("action", textButtonActionKey(0))
                    put("actionTitle", htmlEscape(buttonTitle))
                })
            })
        }
        return JSONObject().put("param_v2", paramV3).toString()
    }

    /**
     * 协议 3「文本组件1 + 识别图形组件1 + 进度组件2」参数（预算提醒）：次要文本行在上、
     * 主要文本行在下，其下一条进度条，右上角是应用图标或类别图标。
     * 系统按组件组合认模板：`baseInfo` 落 A 区、`picInfo` 落 C 区、`progressInfo` 落 D 区。
     *
     * @param progressCard 卡片内容，见 [ProgressCard]
     */
    internal fun islandParamsJsonV3Progress(
        progressCard: ProgressCard,
        businessTag: String,
        ticker: String,
        islandTimeoutSeconds: Int = 3600,
        glowEnabled: Boolean = true,
    ): String {
        val (content, subContent, title, extraTitle, percent, accentColor, customIcon) = progressCard
        val paramV3 = v3Envelope(businessTag, ticker, islandTimeoutSeconds, glowEnabled) {
            // 识别图形组件 1：右上角图标。类别图标取不到时系统自己回落应用图标
            put("picInfo", JSONObject().apply {
                put("type", 1)
                put("pic", if (customIcon) "miui.focus.pic_category" else "miui.focus.pic_app")
                put("picDark", if (customIcon) "miui.focus.pic_category_dark" else "miui.focus.pic_app")
                put("loop", false)
                put("autoplay", false)
                put("number", 0)
            })

            // 摘要态岛：主要文本行 + 次要文本 1，图标与卡片右上角保持一致
            val iconKey = if (customIcon) "miui.focus.pic_category" else "miui.focus.pic_app"
            put("param_island", v3IslandArea(title, content, islandProperty = 1, islandTimeoutSeconds, iconKey))

            // 文本组件 1（type 1 = 次要文本行在上）：行内各段之间的「|」由两个 divider 开关控制，
            // 没出现的段连同它的分隔符一起不显示
            put("baseInfo", JSONObject().apply {
                put("type", 1)
                put("title", htmlEscape(title))
                put("extraTitle", htmlEscape(extraTitle))
                put("content", htmlEscape(content))
                put("subContent", htmlEscape(subContent))
                put("showDivider", false)
                // 次要文本行两段都是灰字，靠「|」才分得开；主要文本行的状态已有强调色，不再加竖线
                put("showContentDivider", true)
                put("colorTitle", "#000000")
                put("colorTitleDark", "#FFFFFF")
                put("colorContent", "#666666")
                put("colorContentDark", "#AAAAAA")
                put("colorExtraTitle", accentColor)
                put("colorExtraTitleDark", accentColor)
            })

            // 进度组件 2：不带任何 picXXX 字段才是「纯净版」；colorProgress 为空系统不认这个组件
            put("progressInfo", JSONObject().apply {
                put("progress", percent.coerceIn(0, 100))
                put("colorProgress", accentColor)
            })
        }
        return JSONObject().put("param_v2", paramV3).toString()
    }

    /**
     * 协议 3 的浮出外壳：顶层字段是「建出岛事件但不浮出」与「正常浮出」的分水岭，
     * 各套卡片模板共用同一份真机验证过的取值；卡片主体由 [body] 追加。
     */
    private fun v3Envelope(
        businessTag: String,
        ticker: String,
        islandTimeoutSeconds: Int,
        glowEnabled: Boolean,
        body: JSONObject.() -> Unit,
    ): JSONObject = JSONObject().apply {
        put("protocol", 3)
        put("business", businessTag)
        put("updatable", true)
        // 被用户划掉过一次的通知 key 会被 SystemUI 拉黑 24h（HideDeletedFocusController），
        // reopen 缺省是 close → 同 id 重发一律不浮岛。每次投递都是新事件，必须显式要求重新浮出
        put("reopen", "reopen")
        put("ticker", ticker)
        put("tickerPic", "miui.focus.pic_ticker")
        put("enableFloat", true)
        put("isShowNotification", true)
        // 首次出现就浮出，不等用户下拉通知栏
        put("islandFirstFloat", true)
        put("timeout", islandTimeoutSeconds)
        put("aodTitle", ticker)
        put("aodPic", "miui.focus.pic_aod")
        put("outEffectSrc", if (glowEnabled) "outer_glow" else "")
        body()
    }

    /**
     * 协议 3 的摘要态岛：左应用图标 + 右「标题 / 副行」，小岛只剩图标。
     * 结构逐字段对齐**已验证能渲染**的版本：岛组件位校验严格，缺 imageTextInfoLeft /
     * 换 type 6+4 变体都会整条岛不渲染（实测教训）。
     *
     * @param islandProperty 1 普通岛；2 大岛（展开卡直接浮出）
     * @param content 副行；传空串 = 只留标题（系统对空副行是隐藏该行）
     * @param iconKey 左侧图标在图标包里的键；小岛图标位固定用应用图标
     */
    private fun v3IslandArea(
        title: String,
        content: String,
        islandProperty: Int,
        islandTimeoutSeconds: Int,
        iconKey: String = "miui.focus.pic_app",
    ): JSONObject = JSONObject().apply {
        put("islandProperty", islandProperty)
        put("islandOrder", false)
        put("islandTimeout", islandTimeoutSeconds)
        put("dismissIsland", false)
        put("needCloseAnimation", true)
        put("bigIslandArea", JSONObject().apply {
            put("imageTextInfoLeft", JSONObject().apply {
                put("type", 1)
                put("picInfo", JSONObject().apply {
                    put("type", 1)
                    put("pic", iconKey)
                })
            })
            put("imageTextInfoRight", JSONObject().apply {
                put("type", 2)
                put("textInfo", JSONObject().apply {
                    put("title", title)
                    put("content", content)
                    put("colorContent", "#CCD3DD")
                    put("colorTitle", "#FFFFFF")
                    put("turnAnim", false)
                    put("narrowFont", false)
                    put("showHighlightColor", false)
                })
            })
        })
        put("smallIslandArea", JSONObject().apply {
            put("picInfo", JSONObject().apply {
                put("type", 1)
                put("pic", "miui.focus.pic_app")
            })
        })
    }

    /**
     * 协议 3 **大岛样式**参数：官方模板「新图文组件 + 识别图形组件 1 + 按钮组件 4」，
     * `islandProperty = 2`（岛以展开的大卡片浮出）。展开卡的主要文本 / 次要文本 = [title] / [content]，
     * 缩小态与状态栏横条只留 [title]；外层浮出字段沿用 [islandParamsJsonV3] 已真机验证的结构。
     */
    internal fun islandParamsJsonV3Large(
        title: String,
        content: String,
        businessTag: String,
        ticker: String,
        /** 按钮组件 4 的文案，按左→右排列（上限 [MAX_TEXT_BUTTONS]）；最右是主按钮 */
        buttonTitles: List<String>,
        islandTimeoutSeconds: Int = 3600,
        glowEnabled: Boolean = true,
        clickTargetPage: String,
    ): String {
        val paramV3 = v3Envelope(businessTag, ticker, islandTimeoutSeconds, glowEnabled) {
            // 识别图形组件 1：展开卡右上角的应用图标
            put("picInfo", JSONObject().apply {
                put("pic", "miui.focus.pic_app")
                put("type", 1)
            })
            // 小窗点击落地的页面（参考项目 targetPage = 主 Activity）
            put("smallWindowInfo", JSONObject().apply {
                put("targetPage", clickTargetPage)
            })

            // 缩小态只要标题：副行留空，不重复展示
            put("param_island", v3IslandArea(title, content = "", islandProperty = 2, islandTimeoutSeconds))

            // 新图文组件：主要文本 = 标题，次要文本 = 备注（不重复金额 / 类别）。
            // animIconInfo 保持已真机验证的 type 3（type 0 双态是未验证变体，勿顺手改）
            put("iconTextInfo", JSONObject().apply {
                put("animIconInfo", JSONObject().apply {
                    put("type", 3)
                    put("src", "miui.focus.pic_category")
                })
                put("title", htmlEscape(title))
                put("content", htmlEscape(content))
                put("colorTitle", "#111111")
                put("colorTitleDark", "#FFFFFF")
                put("colorContent", "#666666")
                put("colorContentDark", "#AAAAAA")
            })

            // 按钮组件 4：数组顺序即左→右；action 只写键名，点击靠 extras 同名键查 PendingIntent
            val buttons = buttonTitles.take(MAX_TEXT_BUTTONS)
            put("textButton", JSONArray().apply {
                buttons.forEachIndexed { index, buttonTitle ->
                    put(JSONObject().apply {
                        put("action", textButtonActionKey(index))
                        put("actionTitle", buttonTitle)
                        // 主按钮（最右）配淡蓝底 + 深蓝字；其余按钮不指定，走系统默认
                        if (index == buttons.lastIndex) {
                            put("actionBgColor", PRIMARY_BUTTON_BG)
                            put("actionBgColorDark", PRIMARY_BUTTON_BG)
                            put("actionTitleColor", PRIMARY_BUTTON_TITLE)
                            put("actionTitleColorDark", PRIMARY_BUTTON_TITLE)
                        }
                    })
                }
            })
        }
        return JSONObject().put("param_v2", paramV3).toString()
    }

    /**
     * 按钮组件 4 第 [index] 个按钮在 extras `miui.focus.actions` 里的键（从 0 起，JSON 的
     * action 与它同名）。SystemUI 按名字查表——系统自家的热点通知就用自定义键
     * `miui.focus.action_turn_off_hotspot`；带应用前缀是为了避开系统预设 action 的特殊语义。
     */
    internal fun textButtonActionKey(index: Int): String = "miui.focus.action_iji_button_${index + 1}"

    /**
     * 展开卡文字由系统按 HTML 解析（`Html.fromHtml`），裸的 & / < 会截掉其后的内容；
     * 缩小态是纯文本 setText，不能用。引号只在 HTML 属性里才有歧义，这里不用转。
     */
    internal fun htmlEscape(text: String): String =
        text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
}

/** 通知样式（用户在偏好设置里三选一的呈现方式）：普通通知 / 原生实况通知 / 小米超级岛 */
enum class NotificationStyle { NORMAL, LIVE, ISLAND }
