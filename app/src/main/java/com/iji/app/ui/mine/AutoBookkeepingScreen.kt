package com.iji.app.ui.mine

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.iji.app.accessibility.AutoBookkeepingPrefs
import com.iji.app.accessibility.CapturePreferences
import com.iji.app.accessibility.PaymentAccessibilityStatus
import com.google.android.accessibility.selecttospeak.SelectToSpeakService
import com.iji.app.accessibility.ScreenCaptureFlow
import com.iji.app.autorecord.AutoListenPrefs
import com.iji.app.autorecord.AutoRecordStatusService
import com.iji.app.autorecord.AutoRecordStore
import com.iji.app.budget.NotificationHelper
import com.iji.app.shizuku.ShizukuBridge
import com.iji.app.shizuku.ShizukuState
import com.iji.app.ui.Routes
import com.iji.app.ui.components.IjiSettingSwitch
import com.iji.app.ui.components.IjiSettingValue
import com.iji.app.ui.components.IjiSettingsDivider
import com.iji.app.ui.components.IjiSettingsDropdownRow
import com.iji.app.ui.components.IjiSettingsRow
import com.iji.app.ui.components.LocalSnackbarController
import com.iji.app.ui.components.ijiTopBarContentPadding
import com.iji.app.ui.components.ijiPageBottomPadding
import com.iji.app.ui.overlay.BillOverlay
import com.iji.app.ui.theme.LocalDimens
import com.iji.app.ui.theme.Radius
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults

/**
 * 自动记账：**按能力链路分类，不按设置类型分类**。
 *
 * 三条互不依赖的能力：
 * - 支付通知记账（被动）：无障碍读支付通知 → 本机解析 → 用户确认 → 入账；
 * - 截图识屏记账（主动）：顶部「方式」选半自动或全自动，下面只展开所选模式的卡片。
 *   半自动 = 磁贴 / 音量键 → 倒计时截屏 → 识别 → 确认 → 入账；
 *   全自动 = 切到监听清单里的支付 App 后延迟自动识屏，只依赖无障碍窗口事件。
 *
 * 顶部「自动记账」总闸是三条链路的唯一入口：关闭后识屏、自动识别、通知记账全部停止
 * （识屏的拦截在 [ScreenCaptureFlow]，磁贴与音量键也走同一个闸）。系统授权保持不变。
 *
 * 页面骨架遵循 Nexio 设置页规范：20dp 连续圆角卡片、卡内不画分隔线、组间 12dp、
 * 靠留白与 8dp 状态点分层。半自动页只回答两件事：截屏来源是否可用、接下来进哪个子页；
 * 来源行尾挂「可识屏 / 未就绪 / 已关闭」，触发方式与倒计时在 [ScreenshotSettingsScreen]，
 * 落账进 [Routes.AUTO_SETTLE]，系统权限进 [Routes.SCREENSHOT_PERMISSION]。
 *
 * 不重建已删的 3 步向导子页，不改任何偏好键。
 */

private val WORKFLOW_VALUES = listOf(
    CapturePreferences.WORKFLOW_AUTO,
    CapturePreferences.WORKFLOW_SEMI,
)

private fun workflowLabel(value: String): String = when (value) {
    CapturePreferences.WORKFLOW_AUTO -> "全自动"
    else -> "半自动"
}

@Composable
fun AutoBookkeepingScreen(
    onBack: () -> Unit,
    onNavigate: (String) -> Unit,
) {
    val context = LocalContext.current
    val snackbar = LocalSnackbarController.current
    val scope = rememberCoroutineScope()

    // 系统状态只能在 ON_RESUME 复查（应用内改不了系统开关），推进它即重算全部派生状态
    var refreshKey by remember { mutableIntStateOf(0) }

    var masterEnabled by remember { mutableStateOf(AutoBookkeepingPrefs.masterEnabled(context)) }
    // 通知记账是独立通道，开关在它自己的页面；回本页时按 refreshKey 重读
    val notifyOn = remember(refreshKey) { AutoBookkeepingPrefs.notifyEnabled(context) }
    var workflow by remember { mutableStateOf(CapturePreferences.workflow(context)) }
    var captureMode by remember { mutableStateOf(CapturePreferences.mode(context)) }
    // 全自动自己的监听清单，与半自动的截屏偏好完全分开（见 AutoListenPrefs）
    var triggerApps by remember { mutableStateOf(AutoListenPrefs.packages(context)) }

    val recentEntries = remember(refreshKey) { AutoRecordStore.recent(context) }
    // 只在规则入口上做「有账户待匹配」提示；实际的匹配操作在记账规则页
    val unmatchedAsset = remember(refreshKey) { AutoRecordStore.lastUnmatched(context) }
    val shizukuState = remember(refreshKey) { ShizukuBridge.state(context) }
    val shizukuReady = shizukuState == ShizukuState.READY
    val a11yEnabled = remember(refreshKey) { PaymentAccessibilityStatus.isEnabled(context) }
    // 系统实际绑定状态优先于进程内静态标记：进程刚重建时静态标记还没置位，
    // 但服务可能已经被系统绑上了（钱迹 RUNNING 的判定方式）
    val a11yConnected = remember(refreshKey) {
        PaymentAccessibilityStatus.isRunning(context) ||
            SelectToSpeakService.isConnected()
    }
    val a11yStage = a11yStageOf(a11yEnabled, a11yConnected)
    val overlayGranted = remember(refreshKey) { BillOverlay.canShow(context) }
    val notificationsEnabled = remember(refreshKey) { NotificationHelper.canPostNotifications(context) }
    // 从没连上过 ≠ 被清理：这个时间戳让提示能说具体原因
    val wasConnectedBefore = remember(refreshKey) { CapturePreferences.lastA11yConnectedAt(context) > 0 }
    // 与「权限与运行保障」页同一口径：三项必需权限缺几项
    val permMissing = listOf(!a11yEnabled, !notificationsEnabled, !overlayGranted).count { it }
    // 半自动实际生效的截屏来源：Shizuku / 无障碍二选一；全自动走节点识别，不看这个
    val effective = CapturePreferences.resolveMode(
        mode = captureMode,
        shizukuReady = shizukuReady,
        a11yConnected = a11yConnected,
    )
    val sourceLabel = when (effective) {
        CapturePreferences.MODE_SHIZUKU -> "Shizuku"
        CapturePreferences.MODE_A11Y -> "无障碍服务"
        else -> null
    }
    // 半自动自己的权限口径：截屏授权 + 通知 + （浮窗确认开着时的）悬浮窗。
    // 不含自启动 / 省电 / 后台保活——那些只服务全自动的常驻链路。
    val overlayConfirm = remember(refreshKey) {
        CapturePreferences.overlayConfirmEnabled(context, auto = false)
    }
    val captureMissing = listOf(
        sourceLabel == null,
        !notificationsEnabled,
        !overlayGranted && overlayConfirm,
    ).count { it }
    val fullAuto = workflow == CapturePreferences.WORKFLOW_AUTO
    var showGateDialog by remember { mutableStateOf(false) }

    // 全自动的运行状态：无障碍是唯一前提，与 Shizuku、截屏来源都无关
    val autoRunning = masterEnabled && a11yStage == A11yStage.READY && triggerApps.isNotEmpty()
    // 胶囊只说全自动自己的状态：「总闸已关」直接归因到上面的开关，不叫「已暂停」这种要用户去猜的说法
    val autoStatusLabel = when {
        !masterEnabled -> "总闸已关"
        a11yStage != A11yStage.READY -> "待无障碍"
        triggerApps.isEmpty() -> "未选平台"
        else -> "运行中"
    }

    /** 合闸的唯一入口：偏好与常驻状态服务必须同步 */
    fun setMaster(on: Boolean) {
        masterEnabled = on
        AutoBookkeepingPrefs.setMasterEnabled(context, on)
        // 总闸也是常驻状态服务的开关：关掉就不该再占一条通知
        if (on) {
            AutoRecordStatusService.startIfEnabled(context)
        } else {
            AutoRecordStatusService.stop(context)
        }
    }

    /** 开 / 关无障碍：Shizuku 就绪时借 shell 一键写入，否则如实跳系统设置 */
    fun toggleA11y() {
        scope.launch {
            when (toggleAccessibility(context, shizukuReady, a11yEnabled)) {
                A11yToggleResult.Written, A11yToggleResult.OpenedSettings -> Unit
                A11yToggleResult.Failed -> snackbar.show("没能写入系统设置，请到系统「无障碍」里手动开启")
            }
            refreshKey++
        }
    }

    MineSubPage(title = "自动记账", onBack = onBack) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .imePadding()
                .padding(horizontal = LocalDimens.current.screenPadding)
                .padding(top = ijiTopBarContentPadding(), bottom = ijiPageBottomPadding(32.dp)),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 一张卡解决两个开关：总闸（管三条链路）和方式（全自动 / 半自动）。
            // 拆成两张卡只多一次视觉停顿，没有信息增量。
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = Radius.xxl,
                insideMargin = PaddingValues(0.dp),
                colors = CardDefaults.defaultColors(MaterialTheme.colorScheme.surface),
            ) {
                IjiSettingsRow(title = "自动记账") {
                    IjiSettingSwitch(masterEnabled) { on ->
                        // 权限没开全就合闸，识别只会静默失效，先列清单让人补齐
                        if (on && autoGateMissing(context, fullAuto) > 0) {
                            showGateDialog = true
                        } else {
                            setMaster(on)
                        }
                    }
                }
                IjiSettingsDivider()
                IjiSettingsDropdownRow(
                    title = "方式",
                    options = WORKFLOW_VALUES,
                    selected = workflow,
                    onSelect = {
                        workflow = it
                        CapturePreferences.setWorkflow(context, it)
                        // 状态服务只服务全自动：切到半自动立刻停，避免一条无意义的常驻通知
                        if (it == CapturePreferences.WORKFLOW_AUTO) {
                            AutoRecordStatusService.startIfEnabled(context)
                        } else {
                            AutoRecordStatusService.stop(context)
                        }
                    },
                    label = ::workflowLabel,
                )
            }

            // 2. 两套界面互不相关：全自动只讲节点识别与平台；半自动只讲截屏触发。
            //    targetState 判定保证退场内容不被新状态改写
            AnimatedContent(
                targetState = workflow,
                transitionSpec = {
                    (slideInVertically(tween(260)) { it } + fadeIn(tween(200))) togetherWith
                        (slideOutVertically(tween(260)) { -it } + fadeOut(tween(140)))
                },
                label = "workflowBranch",
            ) { target ->
                if (target == CapturePreferences.WORKFLOW_AUTO) {
                    // ── 全自动：全新的一整套组件，不出现截屏来源 / 磁贴 / 音量键 ──
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        // 放在平台选择之前：缺权限时识别根本不会触发，先让人看到缺什么
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            cornerRadius = Radius.xxl,
                            insideMargin = PaddingValues(0.dp),
                            colors = CardDefaults.defaultColors(MaterialTheme.colorScheme.surface),
                        ) {
                            IjiSettingsRow(
                                title = "权限与运行保障",
                                subtitle = "无障碍、通知、悬浮窗与后台保活",
                                onClick = { onNavigate(Routes.AUTO_PERMISSION) },
                            ) {
                                IjiSettingValue(if (permMissing == 0) "已就绪" else "$permMissing 项未开启")
                            }
                        }
                        AutoRecordPanel(
                            running = autoRunning,
                            statusLabel = autoStatusLabel,
                            platformCount = triggerApps.size,
                            selected = triggerApps,
                            onToggle = { pkg ->
                                triggerApps = if (pkg in triggerApps) {
                                    triggerApps - pkg
                                } else {
                                    triggerApps + pkg
                                }
                                AutoListenPrefs.setPackages(context, triggerApps)
                                AutoRecordStatusService.refresh(context)
                            },
                            // 按钮常驻，承担开关语义：运行时是「关闭」，未就绪是「开启 / 恢复」。
                            // 文案本身就是归因：曾经连过又被系统关掉 → 「恢复」，从没开过 → 「开启」。
                            action = when {
                                a11yStage == A11yStage.READY -> "关闭无障碍" to { toggleA11y() }
                                wasConnectedBefore -> "恢复无障碍" to { toggleA11y() }
                                else -> "开启无障碍" to { toggleA11y() }
                            },
                            // 关闭是破坏性动作，用次要样式，避免主色按钮诱使用户误点
                            actionPrimary = a11yStage != A11yStage.READY,
                        )
                        SettingsEntryCard(
                            title = "弹窗与落账",
                            subtitle = "悬浮窗确认、结果样式、落账账本",
                            onClick = { onNavigate(Routes.AUTO_SETTLE) },
                        )
                        // 规则与呈现细节单开页面：主页只留「在不在跑、识别到谁」
                        SettingsEntryCard(
                            title = "记账规则",
                            subtitle = "分类关键词、账户匹配、重复识别",
                            value = if (unmatchedAsset.isNotBlank()) "有账户待匹配" else "已就绪",
                            onClick = { onNavigate(Routes.AUTO_RULES) },
                        )
                    }
                } else {
                    // ── 半自动：权限先行，再来源卡 + 三个入口 ──
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        // 紧贴「方式」卡：先看缺什么，再看怎么用。半自动用自己的权限页，
                        // 不把全自动的自启动 / 保活项摆到识屏用户面前。
                        SettingsEntryCard(
                            title = "权限与运行保障",
                            subtitle = "截屏授权、通知与悬浮窗",
                            value = if (captureMissing == 0) "已就绪" else "$captureMissing 项未开启",
                            onClick = { onNavigate(Routes.SCREENSHOT_PERMISSION) },
                        )
                        // 来源决定识屏能不能用，可用状态也挂在这一行；具体动作在「识屏设置」里
                        CaptureSourceSection(
                            mode = captureMode,
                            onModeChange = {
                                captureMode = it
                                CapturePreferences.setMode(context, it)
                            },
                            masterEnabled = masterEnabled,
                            shizukuState = shizukuState,
                            shizukuReady = shizukuReady,
                            a11yStage = a11yStage,
                            onEnableA11y = { toggleA11y() },
                        )
                        SettingsEntryCard(
                            title = "识屏设置",
                            subtitle = "触发方式、识屏倒计时",
                            onClick = { onNavigate(Routes.SCREENSHOT_SETTINGS) },
                        )
                        SettingsEntryCard(
                            title = "弹窗与落账",
                            subtitle = "悬浮窗确认、结果样式、落账账本",
                            onClick = { onNavigate(Routes.AUTO_SETTLE) },
                        )
                    }
                }
            }

            // 识别记录同时收全自动与通知两条渠道的结果，两种方式下都要能进
            AutoRecordEntryCard(
                entries = recentEntries,
                onOpen = { onNavigate(Routes.AUTO_RECORD_HISTORY) },
            )

            // 通知记账是第三种输入方式：读支付通知，与截屏、节点识别都不共用同一条链路。
            // 服务端只判总闸、不判 workflow，所以两种方式下它都在跑——两种方式都露出入口，
            // 只是措辞不同：半自动讲「不用截屏」，全自动讲「节点漏了它兜住」，
            // 否则全自动用户会以为这是节点识别的一部分，找不到开关在哪。
            Card(
                modifier = Modifier.fillMaxWidth(),
                cornerRadius = Radius.xxl,
                insideMargin = PaddingValues(0.dp),
                colors = CardDefaults.defaultColors(MaterialTheme.colorScheme.surface),
            ) {
                IjiSettingsRow(
                    title = "通知记账",
                    subtitle = if (fullAuto) {
                        "节点识别漏掉的支付通知，仍会提示你确认"
                    } else {
                        "读支付通知，点一下确认才入账，不用截屏"
                    },
                    onClick = { onNavigate(Routes.NOTIFICATION_RULES) },
                ) {
                    IjiSettingValue(
                        when {
                            !masterEnabled -> "已暂停"
                            !notifyOn -> "已关闭"
                            a11yStage == A11yStage.READY -> "运行中"
                            else -> "未开启"
                        },
                    )
                }
            }

            val lifecycleOwner = LocalLifecycleOwner.current
            DisposableEffect(lifecycleOwner) {
                val observer = LifecycleEventObserver { _, event ->
                    if (event == Lifecycle.Event.ON_RESUME) {
                        refreshKey++
                        // 进程可能刚被系统重建/重开：只要该跑，就把常驻状态服务拉起来
                        AutoRecordStatusService.startIfEnabled(context)
                    }
                }
                lifecycleOwner.lifecycle.addObserver(observer)
                onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
            }
        }
    }

    AutoBookkeepingGateDialog(
        show = showGateDialog,
        auto = fullAuto,
        refreshKey = refreshKey,
        onDismiss = { showGateDialog = false },
        onConfirm = {
            showGateDialog = false
            setMaster(true)
        },
    )
}

/** 设置入口卡：单行「标题 + 说明 + 右侧状态」，用于跳到独立子页 */
@Composable
private fun SettingsEntryCard(
    title: String,
    subtitle: String,
    value: String? = null,
    onClick: () -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = Radius.xxl,
        insideMargin = PaddingValues(0.dp),
        colors = CardDefaults.defaultColors(MaterialTheme.colorScheme.surface),
    ) {
        IjiSettingsRow(title = title, subtitle = subtitle, onClick = onClick) {
            IjiSettingValue(value)
        }
    }
}
