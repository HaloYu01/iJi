package com.iji.app.ui.mine

import android.Manifest
import android.content.Intent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.iji.app.budget.NotificationHelper
import com.iji.app.data.model.WeekStart
import com.iji.app.data.repository.SettingsRepository
import com.iji.app.reminder.NotificationStyle
import com.iji.app.reminder.ReminderAlarm
import com.iji.app.reminder.ReminderScheduler
import com.iji.app.reminder.SuperIslandNotifier
import com.iji.app.shizuku.ShizukuBridge
import com.iji.app.shizuku.ShizukuState
import com.iji.app.ui.FontScaleState
import com.iji.app.ui.HapticsState
import com.iji.app.ui.PerfState
import com.iji.app.ui.components.IjiDialog
import com.iji.app.ui.components.IjiGlassBottomButton
import com.iji.app.ui.components.IjiSettingSwitch
import com.iji.app.ui.components.IjiSettingValue
import com.iji.app.ui.components.IjiSettingsCard
import com.iji.app.ui.components.IjiSettingsDivider
import com.iji.app.ui.components.IjiSettingsDropdownRow
import com.iji.app.ui.components.IjiSettingsGroup
import com.iji.app.ui.components.IjiSettingsRow
import com.iji.app.ui.components.IjiSettingsSection
import com.iji.app.ui.components.LocalSnackbarController
import com.iji.app.ui.components.TimePickerDialog
import com.iji.app.ui.components.WheelOptionDialog
import com.iji.app.ui.components.formatTime
import com.iji.app.ui.components.glassBackdropRecord
import com.iji.app.ui.components.ijiTopBarContentPadding
import com.iji.app.ui.components.ijiPageBottomPadding
import com.iji.app.ui.components.rememberGlassBackdrop
import com.iji.app.ui.theme.AppleGreen
import com.iji.app.ui.theme.LocalDimens
import com.iji.app.ui.theme.SwitchAccentState
import com.iji.app.ui.theme.ThemeState
import com.iji.app.ui.util.PredictiveBackSettings
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 页面里要弹选择器的取值（同一时刻只会开一个）；少量选项的行统一走 IjiSettingsDropdownRow */
private enum class Picker { Hour, MonthStart }

private val THEME_VALUES = listOf("system", "light", "dark")

private fun themeLabel(value: String) = when (value) {
    "light" -> "浅色"
    "dark" -> "深色"
    else -> "跟随系统"
}

private fun weekStartLabel(day: Int) = when (day) {
    WeekStart.SATURDAY -> "周六"
    WeekStart.SUNDAY -> "周日"
    else -> "周一"
}

/** 通知样式三选一的行文案：选项名即呈现方式 */
private fun notificationStyleLabel(style: NotificationStyle) = when (style) {
    NotificationStyle.NORMAL -> "普通通知"
    NotificationStyle.LIVE -> "原生实况通知"
    NotificationStyle.ISLAND -> "小米超级岛"
}

/** 通知样式行的副标题：讲清该选项对全部通知呈现意味着什么 */
private fun notificationStyleSubtitle(style: NotificationStyle) = when (style) {
    NotificationStyle.NORMAL -> "所有通知以普通通知呈现"
    NotificationStyle.LIVE -> "所有通知以实况卡呈现（Android 15+，其余机型为普通通知）"
    NotificationStyle.ISLAND -> "所有通知以超级岛呈现 · 需在系统设置开启焦点通知"
}

/**
 * Shizuku 在超级岛发送链路里的职责：借它短暂切断小米推送框架的网络，让焦点通知
 * 跳过云端白名单校验直接上岛（见 [ShizukuBridge.withXmsfBypass]）。所以状态行的
 * 五态文案只说「上岛」这一件事，与识屏截屏无关（那边在 CaptureSourceSetup 有自己的口径）。
 */
private fun shizukuIslandValue(state: ShizukuState): String = when (state) {
    ShizukuState.READY -> "已就绪"
    ShizukuState.NOT_RUNNING -> "未运行"
    ShizukuState.NO_PERMISSION -> "未授权"
    ShizukuState.NOT_INSTALLED -> "未安装"
    ShizukuState.UNSUPPORTED -> "版本过低"
}

/** 状态行副标题：非就绪态都指出下一步动作，就绪态说清它带来什么 */
private fun shizukuIslandSubtitle(state: ShizukuState): String = when (state) {
    ShizukuState.READY -> "已运行并授权，发送时自动跳过小米的白名单校验"
    ShizukuState.NOT_RUNNING -> "点此打开 Shizuku 完成启动"
    ShizukuState.NO_PERMISSION -> "Shizuku 在运行，点此授权给本应用"
    ShizukuState.NOT_INSTALLED -> "可选增强：装好并运行后上岛更稳定"
    ShizukuState.UNSUPPORTED -> "需要 v11 及以上，点此打开 Shizuku"
}

/**
 * 偏好设置：外观与手感 / 提醒 / 超级岛 / 时间。手动检查更新的入口在设置页「关于」组（「更新」行）。
 *
 * 归类原则：**同一件事只出现在一个分组里** —— 「通知」合并记账提醒（开关、时刻）与
 * 通知样式（模仿 NexioSchedule：不按业务拆开关）：普通通知 / 原生实况通知 / 小米超级岛
 * 三选一，统一决定全部通知（记账提醒 / 预算 / 识屏进度与结果 / 周期账单）的呈现路。
 * 版式模仿 Nexio 课程提醒页样张：记账提醒卡（提醒时间随开关在卡内展开）；通知样式一卡，
 * 选岛时展开发送链路状态——Shizuku 运行状态行（就绪态绿字无箭头，焦点通知的云端白名单
 * 要靠它直通），再是视觉子项岛展开光效。选岛上时同步检测 Shizuku（见 [checkIslandDelivery]）。
 * 试发通知不占组内行：沉为底部悬浮胶囊钮（Nexio「测试小米超级岛」同位），文案随样式；
 * 验证的是通知样式，不依赖记账提醒，保持常驻。
 */
@Composable
fun PreferencesScreen(
    onBack: () -> Unit,
    onFontSize: () -> Unit,
) {
    val context = LocalContext.current
    val snackbar = LocalSnackbarController.current
    val scope = rememberCoroutineScope()

    var picker by remember { mutableStateOf<Picker?>(null) }

    // 外观
    var theme by remember { mutableStateOf(SettingsRepository.getString(context, "theme_mode", "system")) }

    // 提醒
    var reminderOn by remember { mutableStateOf(ReminderScheduler.isEnabled(context)) }
    var reminderHour by remember { mutableStateOf(ReminderScheduler.currentHour(context)) }
    var reminderMinute by remember { mutableStateOf(ReminderScheduler.currentMinute(context)) }
    // Android 12+「闹钟与提醒」特殊权限：没它精确闹钟会降级成窗口闹钟，可能晚几分钟
    var alarmPermissionRefresh by remember { mutableIntStateOf(0) }
    val exactAlarmOk = remember(alarmPermissionRefresh) { ReminderAlarm.canScheduleExact(context) }

    // 通知样式三选一（普通 / 实况 / 超级岛）+ 岛展开光效子项，键与发送侧一一对应
    var notifStyle by remember { mutableStateOf(SuperIslandNotifier.notificationStyle(context)) }
    var islandGlow by remember { mutableStateOf(SuperIslandNotifier.isGlowEnabled(context)) }
    // Shizuku 状态只能在 ON_RESUME 复查：启动 / 授权都是跨应用操作，从那边回来即重算
    var shizukuRefresh by remember { mutableIntStateOf(0) }
    val shizukuState = remember(shizukuRefresh) {
        runCatching { ShizukuBridge.state(context) }.getOrDefault(ShizukuState.NOT_INSTALLED)
    }
    // 开岛时的前置检查结果：Shizuku 不就绪 → 记下状态，由弹窗给出能直接做的动作
    var islandShizukuHint by remember { mutableStateOf<ShizukuState?>(null) }

    // 时间
    var is24Hour by remember { mutableStateOf(SettingsRepository.getBoolean(context, "is_24_hour", true)) }
    // 读侧走仓库的校验出口：脏值（如备份恢复进来的非法日）回落默认，与全 App 实际生效值一致
    var weekStartDay by remember { mutableStateOf(SettingsRepository.getWeekStartDay(context)) }
    var monthStartDay by remember { mutableStateOf(SettingsRepository.getMonthStartDay(context)) }

    val permissionLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.RequestPermission(),
    ) { granted ->
        if (!granted) snackbar.show("未授予通知权限，提醒不会响")
    }

    // 从系统设置 / Shizuku 回到本页时重查 Shizuku 状态与闹钟权限，让状态行与真实情况对上
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                shizukuRefresh++
                alarmPermissionRefresh++
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // 焦点通知没开就只会收到普通通知（发送侧会自动降级，不报错），用轻提示交代
    fun warnIfNoFocus() {
        if (!SuperIslandNotifier.hasFocusPermission(context)) {
            snackbar.show("未开启「焦点通知」，可能只收到普通通知（系统设置 → 通知与控制中心）")
        }
    }

    /**
     * 选「小米超级岛」样式时的前置检查。「发了却不上岛」的主因是小米的云端白名单校验：
     * Shizuku 未运行 / 未授权 / 版本过低 → 弹窗给出能直接做的动作（打开 Shizuku / 去授权）；
     * 未安装 → 轻提示说明它是可选项。就绪则只查焦点通知权限。
     * 非小米机型没有小米推送框架，白名单与 Shizuku bypass 都无从谈起，不多打扰。
     */
    fun checkIslandDelivery() {
        shizukuRefresh++ // 状态行与刚查到的结果保持同步
        warnIfNoFocus()
        if (!SuperIslandNotifier.isMiui()) return
        val state = runCatching { ShizukuBridge.state(context) }.getOrDefault(ShizukuState.NOT_INSTALLED)
        when (state) {
            ShizukuState.NOT_RUNNING, ShizukuState.NO_PERMISSION, ShizukuState.UNSUPPORTED ->
                islandShizukuHint = state
            ShizukuState.NOT_INSTALLED ->
                snackbar.show("未安装 Shizuku（可选）：焦点通知可能被小米白名单拦截，装好并运行后可自动跳过校验")
            ShizukuState.READY -> Unit
        }
    }

    // 状态行的点击动作：就绪不可点；未授权请求授权；未安装解释它是可选项；其余打开管理器
    val shizukuRowAction: (() -> Unit)? = when (shizukuState) {
        ShizukuState.READY -> null
        ShizukuState.NO_PERMISSION -> ShizukuBridge::requestPermission
        ShizukuState.NOT_INSTALLED -> {
            { snackbar.show("Shizuku 是可选的：不装也能上岛，装好并运行后发送更稳") }
        }
        else -> {
            {
                if (!ShizukuBridge.openManager(context)) {
                    snackbar.show("无法打开 Shizuku，请手动启动它")
                }
            }
        }
    }

    // 试发走真实链路（含 Shizuku 焦点校验切换），放 IO 线程；岛的样式顺带查焦点通知权限，
    // 否则权限没开时通知会默默回落普通通知，用户无从知道为什么没上岛
    val sendTestNotification: () -> Unit = {
        if (notifStyle == NotificationStyle.ISLAND) warnIfNoFocus()
        scope.launch {
            val result = withContext(Dispatchers.IO) {
                NotificationHelper.sendRecordReminder(
                    context,
                    title = "测试提醒",
                    content = "样式与记账提醒一致",
                    testMode = true,
                )
            }
            if (!result.sent) snackbar.show("发送失败：${result.detail}")
        }
    }

    MineSubPage(title = "偏好设置", onBack = onBack) {
        // 试发钮钉底悬浮（Nexio 课程提醒页「测试小米超级岛」同位）：内容列铺满整页并留出
        // 按钮高度，滚到底不被盖住；玻璃采样只录内容列（不含按钮），按钮随页面转场滑入滑出
        val contentGlass = rememberGlassBackdrop()
        Box(modifier = Modifier.fillMaxSize()) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .glassBackdropRecord(contentGlass)
                    .verticalScroll(rememberScrollState())
                    .padding(horizontal = LocalDimens.current.screenPadding)
                    .padding(top = ijiTopBarContentPadding(), bottom = ijiPageBottomPadding(88.dp)),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                IjiSettingsSection("外观与手感") {
                    // 主题颜色：3 个选项走 IjiSettingsDropdownRow（≤5 项原地展开玻璃面板的全站口径）
                    IjiSettingsDropdownRow(
                        title = "主题颜色",
                        options = THEME_VALUES,
                        selected = theme,
                        onSelect = {
                            theme = it
                            SettingsRepository.setString(context, "theme_mode", it)
                            ThemeState.themeMode = it
                        },
                        label = { themeLabel(it) },
                    )
                    IjiSettingsDivider()
                    // 开关颜色：全局开关勾选态的取色档，四选一即选即生效（≤5 项，走行旁 LiquidGlass
                    // 面板，与「主题颜色 / 周开始日」同口径）；亮/暗两档取色随主题模式切换
                    IjiSettingsDropdownRow(
                        title = "开关颜色",
                        options = SwitchAccentState.options,
                        selected = SwitchAccentState.option(SwitchAccentState.colorId),
                        onSelect = { SwitchAccentState.setColor(context, it.id) },
                        label = { it.label },
                    )
                    IjiSettingsDivider()
                    IjiSettingsRow("字体大小", onClick = onFontSize) {
                        IjiSettingValue("${FontScaleState.label()} ${FontScaleState.fontSizeSp.toInt()}sp")
                    }
                    IjiSettingsDivider()
                    IjiSettingsRow("降低动态效果") {
                        IjiSettingSwitch(PerfState.reducedEffects) { PerfState.setReducedEffects(context, it) }
                    }
                    IjiSettingsDivider()
                    IjiSettingsRow("预测性返回动画") {
                        IjiSettingSwitch(PredictiveBackSettings.enabled) { PredictiveBackSettings.setEnabled(context, it) }
                    }
                    IjiSettingsDivider()
                    IjiSettingsRow("触感反馈") {
                        IjiSettingSwitch(HapticsState.enabled) { HapticsState.setEnabled(context, it) }
                    }
                }

                // 「通知」合并原「提醒」与「超级岛」两组：记账提醒卡（提醒时间随开关在卡内
                // 展开）+ 通知样式三选一卡（岛子项随样式展开）；试发沉为页尾悬浮胶囊钮
                IjiSettingsGroup("通知") {
                    // 提醒时间不单独成卡：连在记账提醒行下方，随开关弹出（子设置随总开关口径）
                    IjiSettingsCard {
                        IjiSettingsRow("记账提醒", subtitle = "当天还没记账时才提醒") {
                            IjiSettingSwitch(reminderOn) { on ->
                                reminderOn = on
                                ReminderScheduler.setEnabled(context, on, reminderHour, reminderMinute)
                                // 开启时顺带申请通知权限，否则系统层面收不到
                                if (on) permissionLauncher.launch(Manifest.permission.POST_NOTIFICATIONS)
                            }
                        }
                        AnimatedVisibility(visible = reminderOn) {
                            Column {
                                IjiSettingsDivider()
                                IjiSettingsRow("提醒时间", onClick = { picker = Picker.Hour }) {
                                    IjiSettingValue(formatTime(reminderHour * 60 + reminderMinute, is24Hour))
                                }
                                // 精确闹钟需要系统特殊权限（默认不授予）：不给就只发窗口闹钟，
                                // 到点会晚几分钟甚至更久，必须给用户一条能自己动手的路
                                if (!exactAlarmOk) {
                                    IjiSettingsDivider()
                                    IjiSettingsRow(
                                        "允许「闹钟与提醒」",
                                        subtitle = "未授权时系统会把提醒往后压，可能晚很久",
                                        onClick = {
                                            ReminderAlarm.exactPermissionIntent(context)?.let { intent ->
                                                runCatching {
                                                    context.startActivity(
                                                        intent.addFlags(Intent.FLAG_ACTIVITY_NEW_TASK),
                                                    )
                                                }.onFailure {
                                                    snackbar.show("打不开系统设置，请手动在「闹钟与提醒」里允许")
                                                }
                                            }
                                        },
                                    ) {
                                        IjiSettingValue("去授权")
                                    }
                                }
                            }
                        }
                    }
                    IjiSettingsCard {
                        // 通知样式：三选一走 IjiSettingsDropdownRow（全站 ≤5 项口径），
                        // 统一决定全部通知的呈现路；岛子项只在选「小米超级岛」时展开
                        IjiSettingsDropdownRow(
                            title = "通知样式",
                            subtitle = notificationStyleSubtitle(notifStyle),
                            options = NotificationStyle.entries,
                            selected = notifStyle,
                            onSelect = {
                                notifStyle = it
                                SuperIslandNotifier.setNotificationStyle(context, it)
                                // 选岛上才需要前置检查（焦点通知权限 + Shizuku 链路）
                                if (it == NotificationStyle.ISLAND) checkIslandDelivery()
                            },
                            label = { notificationStyleLabel(it) },
                        )
                        AnimatedVisibility(visible = notifStyle == NotificationStyle.ISLAND) {
                            Column {
                                IjiSettingsDivider()
                                val shizukuReady = shizukuState == ShizukuState.READY
                                IjiSettingsRow(
                                    "Shizuku 运行状态",
                                    subtitle = shizukuIslandSubtitle(shizukuState),
                                    onClick = shizukuRowAction,
                                ) {
                                    // 就绪态绿字无箭头（Nexio 样张口径）；非就绪给箭头引导下一步动作
                                    IjiSettingValue(
                                        shizukuIslandValue(shizukuState),
                                        chevron = !shizukuReady,
                                        valueColor = if (shizukuReady) AppleGreen else Color.Unspecified,
                                    )
                                }
                                IjiSettingsDivider()
                                IjiSettingsRow("岛展开光效", subtitle = "展开超级岛卡片时的外侧辉光动效") {
                                    IjiSettingSwitch(islandGlow) { on ->
                                        islandGlow = on
                                        SettingsRepository.setBoolean(context, SuperIslandNotifier.KEY_ISLAND_GLOW, on)
                                    }
                                }
                            }
                        }
                    }
                }

                IjiSettingsSection("时间") {
                    // 小时制 / 周开始日：少量选项，走 IjiSettingsDropdownRow（全站 ≤5 项口径）
                    IjiSettingsDropdownRow(
                        title = "小时制",
                        options = listOf(true, false),
                        selected = is24Hour,
                        onSelect = {
                            is24Hour = it
                            SettingsRepository.setBoolean(context, "is_24_hour", it)
                        },
                        label = { if (it) "24 小时制" else "12 小时制" },
                    )
                    IjiSettingsDivider()
                    IjiSettingsDropdownRow(
                        title = "周开始日",
                        options = listOf(WeekStart.MONDAY, WeekStart.SATURDAY, WeekStart.SUNDAY),
                        selected = weekStartDay,
                        onSelect = {
                            weekStartDay = it
                            SettingsRepository.setInt(context, "week_start_day", it)
                        },
                        label = { weekStartLabel(it) },
                    )
                    IjiSettingsDivider()
                    IjiSettingsRow("月开始日", onClick = { picker = Picker.MonthStart }) {
                        IjiSettingValue("$monthStartDay 号")
                    }
                }
            }

            // 文案随通知样式：岛=测试上岛（Nexio 同款文案），实况/普通=测试对应样式
            IjiGlassBottomButton(
                text = when (notifStyle) {
                    NotificationStyle.ISLAND -> "测试小米超级岛"
                    NotificationStyle.LIVE -> "测试实况通知"
                    NotificationStyle.NORMAL -> "发送测试通知"
                },
                onClick = sendTestNotification,
                backdrop = contentGlass.backdrop,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = LocalDimens.current.screenPadding)
                    .navigationBarsPadding()
                    .padding(bottom = 10.dp),
            )
        }
    }

    // ── 弹窗选择器（提醒时刻时+分双滚轮 / 月开始日 28 档滚轮）──

    TimePickerDialog(
        show = picker == Picker.Hour,
        initialHour = reminderHour,
        initialMinute = reminderMinute,
        is24Hour = is24Hour,
        title = "提醒时间",
        onDismiss = { picker = null },
        onConfirm = { hour, minute ->
            picker = null
            reminderHour = hour
            reminderMinute = minute
            ReminderScheduler.setHour(context, hour, minute)
        },
    )

    WheelOptionDialog(
        show = picker == Picker.MonthStart,
        options = (1..28).toList(),
        selected = monthStartDay,
        title = "月开始日",
        label = { "$it 号" },
        onDismissRequest = { picker = null },
        onConfirm = { day ->
            picker = null
            monthStartDay = day
            SettingsRepository.setInt(context, "month_start_day", day)
        },
    )

    // ── 开超级岛时 Shizuku 不就绪的提示：只提示不阻断（Shizuku 是可选项，岛仍可能上）──
    IjiDialog(
        show = islandShizukuHint != null,
        onDismissRequest = { islandShizukuHint = null },
        title = when (islandShizukuHint) {
            ShizukuState.NO_PERMISSION -> "Shizuku 未授权"
            ShizukuState.UNSUPPORTED -> "Shizuku 版本过低"
            else -> "Shizuku 未运行"
        },
        summary = when (islandShizukuHint) {
            ShizukuState.NO_PERMISSION ->
                "Shizuku 正在运行，但还没授权给本应用，无法替超级岛跳过小米的云端白名单校验。"
            ShizukuState.UNSUPPORTED ->
                "当前版本借不到 shell 权限（需 v11 及以上），请升级后再启动。"
            else ->
                "焦点通知要过小米的云端白名单校验，Shizuku 没在运行时超级岛可能被拦下、回落普通通知。"
        },
        dismissText = "暂不",
        confirmText = if (islandShizukuHint == ShizukuState.NO_PERMISSION) "去授权" else "打开 Shizuku",
        onConfirm = {
            val hint = islandShizukuHint
            islandShizukuHint = null
            if (hint == ShizukuState.NO_PERMISSION) {
                ShizukuBridge.requestPermission()
            } else if (!ShizukuBridge.openManager(context)) {
                snackbar.show("无法打开 Shizuku，请手动启动它")
            }
        },
    )
}
