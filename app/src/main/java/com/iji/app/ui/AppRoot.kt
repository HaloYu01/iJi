package com.iji.app.ui

import com.iji.app.ui.mine.StartupUpdateCheck
import com.iji.app.ui.mine.AnnouncementHost
import com.iji.app.ui.mine.UpdateDialog
import com.iji.app.ui.mine.privacyPolicyVersion
import com.iji.app.autorecord.AutoRecordStore
import com.iji.app.data.repository.SettingsRepository

import android.net.Uri
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.tween
import android.annotation.SuppressLint
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.withFrameNanos
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.nestedscroll.NestedScrollConnection
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.nestedscroll.NestedScrollSource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Velocity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NamedNavArgument
import androidx.navigation.NavBackStackEntry
import androidx.compose.animation.AnimatedContentTransitionScope
import androidx.navigation.NavGraphBuilder
import androidx.navigation.NavHostController
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import androidx.navigation.NavType
import com.iji.app.ui.components.IjiIcons
import com.iji.app.ui.components.ijiTopBarSafeTopPadding
import com.iji.app.ui.nav.NavMotion
import com.iji.app.ui.add.AddTransactionSheet
import com.iji.app.ui.ai.AiBookkeepingScreen
import com.iji.app.ui.assets.AssetsScreen
import com.iji.app.ui.calendar.CalendarScreen
import com.iji.app.ui.components.LocalSnackbarController
import com.iji.app.ui.components.rememberSnackbarController
import com.iji.app.ui.components.rememberSnackbarHostState
import com.iji.app.ui.home.HomeScreen
import com.iji.app.ui.mine.AvatarEditScreen
import com.iji.app.ui.mine.MineScreen
import com.iji.app.ui.mine.PasswordProtectScreen
import com.iji.app.ui.mine.RoadmapScreen
import com.iji.app.ui.mine.AutoBookkeepingScreen
import com.iji.app.ui.mine.AutoPermissionScreen
import com.iji.app.ui.mine.AutoRecordHistoryScreen
import com.iji.app.ui.mine.AutoRulesScreen
import com.iji.app.ui.mine.AutoSettleScreen
import com.iji.app.ui.mine.ScreenshotSettingsScreen
import com.iji.app.ui.mine.ScreenshotPermissionScreen
import com.iji.app.ui.mine.PreferencesScreen
import com.iji.app.ui.mine.LedgerManageScreen
import com.iji.app.ui.mine.RecurringManageScreen
import com.iji.app.ui.mine.ReimburseManageScreen
import com.iji.app.ui.mine.AboutScreen
import com.iji.app.ui.mine.UpdateScreen
import com.iji.app.ui.mine.DonationScreen
import com.iji.app.ui.mine.ChangelogScreen
import com.iji.app.ui.mine.GuideTutorialScreen
import com.iji.app.ui.mine.LicenseScreen
import com.iji.app.ui.mine.PrivacyPolicyScreen
import com.iji.app.ui.mine.BackupSettingsScreen
import com.iji.app.ui.mine.BillImportScreen
import com.iji.app.ui.mine.CloudBackupScreen
import com.iji.app.ui.mine.DiagLogScreen
import com.iji.app.ui.mine.CategoryManageScreen
import com.iji.app.ui.mine.CategoryEditScreen
import com.iji.app.data.model.TransactionType
import com.iji.app.ui.mine.TagBillsScreen
import com.iji.app.ui.mine.TagManageScreen
import com.iji.app.ui.mine.TemplateManageScreen
import com.iji.app.ui.mine.TemplateEditScreen
import com.iji.app.ui.budget.CategoryBudgetScreen
import com.iji.app.ui.mine.BudgetScreen
import com.iji.app.ui.mine.FontSizeScreen
import com.iji.app.lock.AppLockManager
import com.iji.app.lock.LockScreen
import com.iji.app.ui.components.LocalOverlayBackStack
import com.iji.app.ui.components.OverlayBackHandler
import com.iji.app.ui.components.OverlayBackStack
import androidx.activity.compose.PredictiveBackHandler
import com.iji.app.ui.util.PredictiveBackSettings
import com.iji.app.ui.util.isAppDarkTheme
import kotlin.coroutines.cancellation.CancellationException
import com.iji.app.ui.stats.CategoryBillsScreen
import com.iji.app.ui.stats.StatsScreen
import com.iji.app.ui.effects.glass.LocalAppBackdrop
import com.kyant.backdrop.AppThemeSnapshotSync
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import java.time.LocalDate
import kotlin.math.abs
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import androidx.compose.runtime.snapshotFlow
import com.iji.app.ui.components.navbar.LiquidBottomTab
import com.iji.app.ui.components.navbar.LiquidBottomTabs
import com.iji.app.ui.components.navbar.LiquidBottomTrailing
import top.yukonga.miuix.kmp.basic.NavigationRail
import top.yukonga.miuix.kmp.basic.NavigationRailItem
import top.yukonga.miuix.kmp.basic.SnackbarHost
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Add
import top.yukonga.miuix.kmp.icon.extended.BankCards
import top.yukonga.miuix.kmp.icon.extended.ListView
import top.yukonga.miuix.kmp.icon.extended.Months

/** 路由表 */
object Routes {
    const val HOME = "home"          // 账本
    const val ASSETS = "assets"      // 资产
    const val CALENDAR = "calendar"  // 日历
    const val STATS = "stats"        // 统计
    /** 统计下钻：某分类在指定区间内的账单（start/end 为 yyyy-MM-dd） */
    const val STATS_CATEGORY = "stats_category?categoryId={categoryId}&start={start}&end={end}"
    const val ADD_ACCOUNT = "add_account"  // 添加账户（独立页面）
    const val ACCOUNT_DETAIL = "account_detail/{accountId}"  // 账户详情
    const val EDIT_ACCOUNT = "edit_account/{accountId}"      // 编辑账户
    const val BORROW_LEND = "borrow_lend/{direction}"        // 借贷记录（借入 / 借出）
    const val BORROW_LEND_DETAIL = "borrow_lend_detail/{txId}"  // 借贷订单详情
    /**
     * 账单详情：列表（账本 / 日历 / 账户 / 标签 / 分类下钻）点一行进来。
     * `edit=true` 时进页即展开编辑面板（列表行侧滑的「编辑」走这条）。
     */
    const val BILL_DETAIL = "bill_detail/{txId}?edit={edit}"
    const val MINE = "mine"          // 我的
    const val AI = "ai"              // AI 记账
    const val PROMPTS = "prompts"          // 提示词与规则（AI 提示词 + 本地识别规则）
    const val PROMPT_EDIT = "prompt_edit/{kind}"          // 单条提示词编辑（kind = AiPromptKind.key）
    const val LOCAL_RULE_EDIT = "local_rule_edit/{ruleId}" // 本地识别规则编辑（ruleId = new 表示新增）
    const val BUILTIN_RULES = "builtin_rules"              // 内置识别规则列表（单独成页，条数多）
    const val NOTIFICATION_RULES = "notification_rules"  // 通知识别规则（过滤关键词 + 支持来源）
    
    const val SMART_CAPTURE = "smart_capture"            // 智能识别（一句话 / 小票 / 语音，手动触发）
    const val PASSWORD_PROTECT = "password_protect"
    const val CATEGORY_MANAGE = "category_manage"
    const val CATEGORY_EDIT =
        "category_edit?categoryId={categoryId}&type={type}&parentId={parentId}&ledger={ledger}"
    const val TAG_MANAGE = "tag_manage"
    /** 标签下钻：带该标签的全部账单（tag 需 Uri.encode 后拼接） */
    const val TAG_BILLS = "tag_bills?tag={tag}"
    const val BUDGET = "budget"
    const val CATEGORY_BUDGET = "category_budget"  // 分类预算管理
    const val TEMPLATE_MANAGE = "template_manage"  // 记账模板管理
    const val TEMPLATE_EDIT = "template_edit/{templateId}"  // 记账模板编辑（templateId = new 表示新建）
    const val REIMBURSE_MANAGE = "reimburse_manage"  // 报销（应收 / 垫付核销）
    const val FONT_SIZE = "font_size"
    const val AUTO_BOOKKEEPING = "auto_bookkeeping"
    const val AUTO_PERMISSION = "auto_permission"  // 权限与运行保障（两种模式共用）
    const val AUTO_RULES = "auto_rules"            // 全自动：分类规则 / 账户匹配 / 重复识别
    const val AUTO_RECORD_HISTORY = "auto_record_history"  // 全自动：识别记录（全部）
    const val AUTO_SETTLE = "auto_settle"          // 弹窗与落账（两种模式共用）
    const val SCREENSHOT_SETTINGS = "screenshot_settings"  // 识屏设置（倒计时）
    const val SCREENSHOT_PERMISSION = "screenshot_permission"  // 识屏权限（截屏授权 / 通知 / 悬浮窗）
    const val PREFERENCES = "preferences"
    const val ABOUT = "about"
    const val DONATION = "donation"           // 赞赏开发者（赞赏码 + 手工公示）
    const val CHANGELOG = "changelog"        // 更新日志
    const val UPDATE = "update"             // 更新（独立子页：状态 / 下载 / 安装 / 更新设置，入口在设置页「关于」组）
    const val DEV_ROADMAP = "dev_roadmap"   // 排期与开发进度（内容由管理平台 roadmap 块下发，入口在更新页「相关」组）
    const val GUIDE_TUTORIAL = "guide_tutorial"  // 引导教程（App 使用说明文档）
    const val ONBOARDING = "onboarding"                    // 首启引导：欢迎 → 协议与声明（同意隐私）→ 配置步骤 → 完成
    const val ONBOARDING_RECONFIGURE = "onboarding_reconfigure"  // 引导教程页底部「重新配置引导」
    const val LICENSE = "license"            // 开源许可
    const val PRIVACY = "privacy"            // 隐私政策
    /** 桌面快捷方式「手动记账」/「模板记账」：不是页面，收到后直接弹记一笔面板 */
    const val QUICK_ADD = "quick_add"
    const val QUICK_ADD_TEMPLATE = "quick_add_template"
    const val BILL_IMPORT = "bill_import"
    const val BILL_IMPORT_PREVIEW = "bill_import_preview"  // 导入预览（CSV / 截图识别共用）
    const val IMPORT_HISTORY = "import_history"          // 导入记录与恢复
    const val LEDGER_MANAGE = "ledger_manage"
    const val BACKUP_SETTINGS = "backup_settings"  // 备份与同步（原「数据与备份」）
    const val DIAG_LOG = "diag_log"  // 诊断日志（关于应用内：手动录制运行日志 + 自动崩溃记录）
    const val CLOUD_BACKUP = "cloud_backup"  // WebDAV 云同步（配置 / 测试连接 / 立即恢复 / 自动备份）
    const val RECURRING_MANAGE = "recurring_manage"  // 周期账单（recurring_rules）
    const val RECURRING_EDIT = "recurring_edit/{ruleId}"  // 周期账单编辑（ruleId = new 表示新建）
    const val RECONCILE = "reconcile?account={account}"  // 对账（reconciled）；不传 account = 全部账户
    const val BUDGET_ALERT_HISTORY = "budget_alert_history"  // 预算提醒记录（budget_alerts）
    const val AVATAR_EDIT = "avatar_edit?uri={uri}"  // 调整头像（选图后裁剪保存）
}

/**
 * 新建账户后回传给资产页的「待高亮账户 id」键（放在上一页的 savedStateHandle 里）。
 *
 * 不放在 MainViewModel 上：这是一次性导航结果，跟着返回栈走更清楚，
 * 也不会在用户下次进入资产页时重复触发高亮。
 */
private const val KEY_HIGHLIGHT_ACCOUNT = "highlightAccountId"
// 「调整头像」子页回传给引导配置页的一次性结果（裁剪后的 file:// 头像路径）：
// 经栈底向导条目的 savedStateHandle 走「导航一次性结果」模式，向导重组后写进草稿并消费
private const val KEY_ONBOARDING_AVATAR = "onboardingAvatarUri"

/** 主 tab 路由（顺序 = 底栏顺序）：决定底栏显隐，也决定 tab 转场的滑动方向 */
private val TabOrder = listOf(Routes.HOME, Routes.ASSETS, Routes.CALENDAR, Routes.STATS)
private val TabRouteSet: Set<String> = TabOrder.toSet()

/**
 * 自行处理安全区的路由：主 tab（各页 IjiTopBar 内部已避让）+ 已接入 IjiTopBar 的
 * 「我的」/ 关于 / 更新日志 / 开源许可 / 隐私政策 / 崩溃日志等。
 *
 * 这些页面内部用 ijiTopBarContentPadding()（= 安全区 + 折叠态高度）让位，
 * 若外面再垫一次安全区就会**双重加高**，顶部元素比首页低一截、不与首页齐平。
 * 其余旧式子页面没有 IjiTopBar，仍必须让出安全区，否则顶栏会顶到状态栏/挖孔。
 *
 * 注意：这份清单只被 [ijiRoute] 使用，**不再**参与 NavHost 外层的 padding ——
 * 见 [ijiRoute] 注释里的「切页抖动」说明。
 */
private val ImmersiveRoutes: Set<String> = TabRouteSet + setOf(
    Routes.MINE,
    Routes.PREFERENCES,
    Routes.FONT_SIZE,
    Routes.PASSWORD_PROTECT,
    Routes.TAG_MANAGE,
    Routes.TAG_BILLS,
    Routes.BILL_DETAIL,
    Routes.BUDGET,
    Routes.BILL_IMPORT,
    Routes.BILL_IMPORT_PREVIEW,
    Routes.IMPORT_HISTORY,
    Routes.AUTO_BOOKKEEPING,
    Routes.AUTO_PERMISSION,
    Routes.AUTO_RULES,
    Routes.AUTO_SETTLE,
    Routes.SCREENSHOT_SETTINGS,
    Routes.SCREENSHOT_PERMISSION,
    // 漏登记会让 ijiRoute 先垫一次顶部安全区，MineSubPage 再让一次顶栏高度 —— 顶栏整体下移
    Routes.AUTO_RECORD_HISTORY,
    Routes.CATEGORY_EDIT,
    Routes.STATS_CATEGORY,
    Routes.TEMPLATE_MANAGE,
    Routes.TEMPLATE_EDIT,
    Routes.REIMBURSE_MANAGE,
    Routes.LEDGER_MANAGE,
    Routes.RECURRING_MANAGE,
    Routes.RECURRING_EDIT,
    Routes.RECONCILE,
    Routes.BUDGET_ALERT_HISTORY,
    Routes.BACKUP_SETTINGS,
    Routes.DIAG_LOG,
    Routes.CLOUD_BACKUP,
    Routes.CATEGORY_MANAGE,
    Routes.ABOUT,
    Routes.DONATION,
    Routes.CHANGELOG,
    Routes.UPDATE,
    Routes.DEV_ROADMAP,
    Routes.GUIDE_TUTORIAL,
    // 引导页顶栏是自定义短横条进度，安全区由页面自己吃（statusBarsPadding）；
    // 登记进 ImmersiveRoutes 才不会被 ijiRoute 再垫一次顶部安全区。
    Routes.ONBOARDING,
    Routes.ONBOARDING_RECONFIGURE,
    Routes.LICENSE,
    Routes.PRIVACY,
    Routes.AVATAR_EDIT,
    // AI 记账及其相关子页都用 MineSubPage（浮层 IjiTopBar + 自己消费安全区）。
    // Routes.AI 必须在这里：它同样用 MineSubPage，漏登记会让外层再垫一次安全区，
    // 整条顶栏连着内容一起下移一个状态栏高度（实测 52dp），与其它子页不齐平。
    Routes.AI,
    Routes.PROMPTS,
    Routes.PROMPT_EDIT,
    Routes.LOCAL_RULE_EDIT,
    Routes.BUILTIN_RULES,
    Routes.NOTIFICATION_RULES,
    Routes.SMART_CAPTURE,
)

/**
 * 与 Navigation Compose 的 `composable` 等价，区别只有一点：**安全区在目的地内部消化**。
 *
 * 为什么不能像以前那样在 NavHost 外层按 `currentRoute` 加 padding：
 * `currentRoute` 在转场**开始那一帧**就变成新路由，而旧页面还要在屏幕上滑出 400ms。
 * 于是「主 tab（padding 0）→ 旧式子页（padding = 状态栏高度）」这类跳转里，
 * 正在滑出的原页面会在第一帧整体向下位移一个状态栏高度（返回时向上），
 * 表现为「切页瞬间页面突然上下抖一下」。把 padding 放进每个目的地后，
 * 两个页面各自在自己的容器里完成入场/退场，任何一帧都不会改变高度或位置。
 */
private fun NavGraphBuilder.ijiRoute(
    route: String,
    arguments: List<NamedNavArgument> = emptyList(),
    content: @Composable (NavBackStackEntry) -> Unit,
) = composable(route, arguments) { entry ->
    val routePattern = entry.destination.route
    Box(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = if (routePattern in ImmersiveRoutes) 0.dp else ijiTopBarSafeTopPadding()),
    ) {
        content(entry)
    }
}

/** 底部 4 个主 tab 对应的路由索引 */
private fun tabIndexForRoute(route: String): Int = when (route) {
    Routes.ASSETS -> 1
    Routes.CALENDAR -> 2
    Routes.STATS -> 3
    else -> 0
}

private fun routeForTabIndex(index: Int): String = when (index) {
    1 -> Routes.ASSETS
    2 -> Routes.CALENDAR
    3 -> Routes.STATS
    else -> Routes.HOME
}

/** 返回栈里最靠上的主 tab（子页面沿用进入前的 tab）。公开 API 拿不到整条栈，此处读受限的 currentBackStack。 */
@SuppressLint("RestrictedApi")
private fun topTabIndex(navController: NavHostController, tabRoutes: Set<String>): Int =
    navController.currentBackStack.value
        .lastOrNull { it.destination.route in tabRoutes }
        ?.destination?.route?.let(::tabIndexForRoute) ?: 0

@Composable
fun IjiApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val activity = context as? androidx.activity.ComponentActivity

    // 隐私同意并入引导的「协议与声明」页（Nexio 口径）：未同意当前版本政策时直接进引导，
    // 在引导内完成同意；政策版本升级 / 撤回同意的用户下次冷启动重新走一遍完整引导。
    val privacyAgreed = SettingsRepository.getInt(
        context,
        SettingsRepository.KEY_PRIVACY_AGREED_VERSION,
        0,
    ) >= privacyPolicyVersion

    // 引导状态：FRESH = 存量用户 / 尚未同意隐私；PENDING = 刚同意隐私、引导待完成；
    // DONE = 完成。读的是 SettingsRepository 内存缓存（Application 已 warmUp），组合期零磁盘 IO。
    val onboardingState = SettingsRepository.getInt(
        context,
        SettingsRepository.KEY_ONBOARDING_STATE,
        SettingsRepository.ONBOARDING_FRESH,
    )
    // 1.0.5（构建 8）起引导全面重构：没完整走过该版本引导的安装（老版本升级 / 首装 /
    // 卸载重装）都从欢迎页完整过一遍；走完引导记录当前构建号，之后不再触发。
    val onboardingRunVersion = SettingsRepository.getInt(
        context,
        SettingsRepository.KEY_ONBOARDING_RUN_VERSION,
        0,
    )
    // 先走引导的三个条件：政策未同意（含版本升级 / 撤回重进）、同意过但引导没走完、
    // 当前安装还没走过 1.0.5 的重构引导。
    val startOnOnboarding = !privacyAgreed ||
        onboardingState == SettingsRepository.ONBOARDING_PENDING ||
        onboardingRunVersion < SettingsRepository.ONBOARDING_TRIGGER_VERSION_CODE

    // 应用锁状态：只在**进程冷启动**时锁一次（从后台划掉 / 被系统杀掉后再进会走这里）。
    // 回前台不再重新验证——每次切出去看条通知回来都要输密码太折磨（用户要求）。
    var unlocked by remember { mutableStateOf(!AppLockManager.isEnabled(context)) }
    val lockEnabled = remember { AppLockManager.isEnabled(context) }
    val pin = remember { AppLockManager.getPin(context) ?: "" }
    val fingerprintAvailable = remember { AppLockManager.isFingerprintAvailable(context) }
    val fingerprintEnabled = remember { AppLockManager.isFingerprintEnabled(context) }

    if (!unlocked) {
        LockScreen(
            onUnlocked = { unlocked = true },
            pin = pin,
            fingerprintAvailable = fingerprintAvailable,
            fingerprintEnabled = fingerprintEnabled,
            onFingerprintClick = {
                activity?.let {
                    AppLockManager.showFingerprintPrompt(it, onSuccess = { unlocked = true })
                }
            },
        )
        return
    }

    val navController = rememberNavController()

    var showAddSheet by rememberSaveable { mutableStateOf(false) }
    var prefillBill by remember { mutableStateOf<com.iji.app.ai.AiBookkeepingService.BillResult?>(null) }
    var openTemplatePicker by rememberSaveable { mutableStateOf(false) }

    // 通知点击带来的目标路由（见 NavIntentHolder）：导航一次后立即清空，
    // 避免重组/旋转屏幕时重复跳转。Activity 冷启动与前台 onNewIntent 两条路径都会写入。
    val pendingRoute by NavIntentHolder.pendingRoute.collectAsStateWithLifecycle()
    LaunchedEffect(pendingRoute, onboardingState) {
        val route = pendingRoute ?: return@LaunchedEffect
        // 引导未完成时，通知冷启动不得把首屏顶成目标页；走完引导放行后这里再消费
        if (startOnOnboarding) return@LaunchedEffect
        when (route) {
            // 面板不是页面，交给 NavController 会因无对应目的地而崩
            Routes.QUICK_ADD, Routes.QUICK_ADD_TEMPLATE -> {
                openTemplatePicker = route == Routes.QUICK_ADD_TEMPLATE
                showAddSheet = true
            }
            else -> navController.navigate(route)
        }
        NavIntentHolder.consume()
    }

    // 自动记账：用户点了通知里的「记一笔」→ 打开记账面板并预填（金额/商家/账户已解析好）
    val pendingBill by PendingBillHolder.pending.collectAsStateWithLifecycle()
    LaunchedEffect(pendingBill) {
        val bill = pendingBill ?: return@LaunchedEffect
        // 账本随面板参数传入（bill.ledgerId），不再切换全局当前账本：
        // 收一笔通知账单不该把整个 App 切到另一本账
        prefillBill = bill
        showAddSheet = true
        PendingBillHolder.consume()
    }

    val backStackEntry by navController.currentBackStackEntryAsState()
    // 首帧 NavHost 还没解析出栈顶条目，这里必须回落到**真实的 startDestination**：
    // 写死 HOME 的话，冷启动直接进引导页时第一帧按 HOME 算 showBottomBar=true，
    // 第二帧才翻成 ONBOARDING 收回去 —— 底栏「弹出又滑走」闪一下（已踩过）。
    // 回落值与 startDestination 一致后，引导首帧就是 hidden，正常启动首帧仍是 HOME、无变化。
    val currentRoute = backStackEntry?.destination?.route
        ?: if (startOnOnboarding) Routes.ONBOARDING else Routes.HOME

    // 主 tab 路由（顺序 = 底栏顺序）：决定底栏显隐，也决定 tab 转场的滑动方向
    val tabOrder = TabOrder
    val tabRoutes = TabRouteSet
    // 停在主 tab 区（4 个 tab 都是）→ 底栏常驻；子页面才隐藏
    val showBottomBar = currentRoute in tabRoutes
    // 选中项取返回栈里最靠上的主 tab：停在「我的」等子页时沿用进入前的 tab。
    // 不能直接用 tabIndexForRoute(currentRoute)——它对非 tab 路由回落到 0，
    // 底栏退场动画期间指示器会跳回「账本」。
    val selectedTab = remember(backStackEntry) { topTabIndex(navController, tabRoutes) }

    // 全站转场（push 400ms / pop 250ms / tab 250ms；低内存设备自动降级）
    val motion = NavMotion.remember(tabOrder)

    // 液态玻璃采样层：录制主内容，供底栏/顶栏玻璃模糊透出。
    // onDraw 先铺页面底色再录内容，让录出来的层**不透明**——
    // 此前录的是「透明底 + 内容」，玻璃糊到的是透明底上的文字：文字滚进底栏/顶栏
    // 玻璃后面会直接透出来（表现为玻璃后面的文字变透明、发虚），且各页进场旧帧
    // 内容不同，模糊观感页页不一。铺底色后文字被糊进底色里，所有页面的玻璃
    // 都糊的是同一套「底色 + 内容」材质。
    val pageBackground = MaterialTheme.colorScheme.background
    val backdrop = rememberLayerBackdrop(
        onDraw = remember(pageBackground) {
            {
                drawRect(pageBackground)
                drawContent()
            }
        },
    )

    // 玻璃高光（InteractiveHighlight）在 draw 期读全局主题快照，根部同步一次深浅色
    AppThemeSnapshotSync()

    // 采样层录制：tab 平推期间逐帧录制，让底栏玻璃同步糊到「正在移动的内容」；
    // 平推窗口的最后一帧就是落定帧，**不再额外补录一次** —— 页面显示完再渲染一遍玻璃
    // 会表现为玻璃突然刷新，正是要去掉的二次渲染。
    //
    // 平推只改 graphicsLayer 位移：两页内容各组合一次、动画帧只写矩阵，逐帧录制
    // 比旧的「交叉淡入淡出 + 两页半透明叠加」便宜；滚动帧仍靠 epoch 重录，
    // 静止页零录制。进出子页仍是视差 + alpha 两页叠加，保持落定后只补录一次。
    val backdropScrollEpoch = remember { mutableIntStateOf(0) }
    val backdropScrollConnection = remember {
        object : NestedScrollConnection {
            override fun onPreScroll(available: Offset, source: NestedScrollSource): Offset {
                if (abs(available.y) > abs(available.x)) backdropScrollEpoch.intValue++
                return Offset.Zero
            }

            override suspend fun onPostFling(consumed: Velocity, available: Velocity): Velocity {
                backdropScrollEpoch.intValue++
                return available
            }
        }
    }
    // 用普通数组而非 State：mustRecord 在 draw 阶段读，避免读快照状态触发重组。
    val backdropRecordedEpoch = remember { intArrayOf(-1) }
    val backdropSliding = remember { booleanArrayOf(false) }
    // 平推帧 tick：窗口内每帧写入（withFrameNanos 循环），窗口收口时单发一次。
    // mustRecordBackdrop 在 draw 作用域里读它 → draw 订阅该 state → 写入即重放 draw：
    // 这是逐帧续链与「停帧补录」的唯一可靠通道（invalidateDraw() 在 draw 过程中调用
    // 不产生下一帧重绘，2026-11-05 验证）。
    val backdropFrameTick = remember { mutableLongStateOf(0L) }
    // 录制闸门：内容变化帧隔帧录制 + 停帧后补录一帧落定画面。
    // 玻璃模糊 ≥6dp，采样图半帧率刷新肉眼无感（tab 平推同款实测），而整屏重录
    // （1280×2856 ≈ 14.6MB GPU 层/帧）是滚动期间最重的单项开销——滚动帧此前
    // 每帧都录，是「滑动卡顿」的主因之一。隔帧后录制成本减半，静息结果不变。
    val backdropRecordGate = remember { com.iji.app.ui.effects.glass.BackdropRecordGate() }
    val firstRoute = remember { booleanArrayOf(true) }
    LaunchedEffect(currentRoute) {
        // 首帧不启动平推窗口：采样层由 LayerBackdropNode 创建时的 needsRecord 录好
        if (firstRoute[0]) {
            firstRoute[0] = false
            return@LaunchedEffect
        }
        // 路由再变（含切到子页）时先收起窗口，避免 delay 被取消后标志残留 true
        backdropSliding[0] = false
        if (currentRoute in tabRoutes) {
            // 与 slideSpring（约 350~400ms）同节奏并留余量：窗口内逐帧推 tick（驱动
            // draw 重放，录制密度由 mustRecordBackdrop 隔帧控制），落定后窗口收口，
            // 收口后写一帧 tick 补录落定画面，玻璃与页面内容最终一致。
            backdropSliding[0] = true
            var frames = 0
            while (backdropSliding[0] && frames < 40) {
                withFrameNanos { backdropFrameTick.longValue = it }
                frames++
            }
            backdropSliding[0] = false
            // 收口补录：窗口内最后一帧可能轮到「跳」，补一帧落定画面。
            // 写 tick → mustRecordBackdrop draw 期订阅 → 重放 draw → 补录咨询。
            backdropFrameTick.longValue = System.nanoTime()
        } else {
            // 子页视差转场：两页叠加绘制贵，只在落定后补录一次
            delay(400L)
            backdropScrollEpoch.intValue++
        }
    }
    // 滚动停帧补录：滚动（含惯性）停止后 epoch 不再推进，被跳过的最后一帧需要
    // 补一帧落定画面。这里在 epoch 安静 40ms 后写一帧 tick，强制重放 draw 触发补录；
    // 滚动期间每帧都有新 emission，collectLatest 会取消挂起的补录。
    LaunchedEffect(Unit) {
        snapshotFlow { backdropScrollEpoch.intValue }
            .collectLatest {
                delay(40L)
                backdropFrameTick.longValue = System.nanoTime()
            }
    }
    // lambda 引用必须稳定（LayerBackdropElement.equals 按引用比较）
    val mustRecordBackdrop: () -> Boolean = remember(backdropRecordGate) {
        {
            val epoch = backdropScrollEpoch.intValue
            // draw 期订阅 tick：平推窗口逐帧推进、滚动停帧补录单发推进，都靠它续链
            val tick = backdropFrameTick.longValue
            val changed = epoch != backdropRecordedEpoch[0]
            if (changed) backdropRecordedEpoch[0] = epoch
            // 滚动推进 / 平推窗口内 = 内容在变 → 隔帧录制；停帧 → 补录一帧（见闸门）
            backdropRecordGate.shouldRecord(changed || backdropSliding[0])
        }
    }

    // 统一轻量提示（Snackbar）宿主：替代各处 Toast
    val snackbarHostState = rememberSnackbarHostState()
    val snackbarController = rememberSnackbarController(snackbarHostState)

    CompositionLocalProvider(
        LocalSnackbarController provides snackbarController,
        // 全站液态玻璃采样层：弹层卡片（Scaffold popup 层）采样 NavHost 录制内容做真玻璃
        LocalAppBackdrop provides backdrop,
        // 全 App 弹窗返回栈：NavHost 内外所有弹窗共用同一个栈，才能正确判定层级。
        LocalOverlayBackStack provides remember { OverlayBackStack() },
        // 弹窗卡片材质档（NexioSchedule 移植件在 root host 渲染，读不到页面级 local，
        // 必须提供在 Scaffold 之上）：折射开关目前写死开启，并不跟随任何材质档；
        // 「降低动态效果」= 无材质档（玻璃整体关闭，退半透明底）、
        // 预测性返回全局开关直连偏好设置。
        // LocalGlassDialogBlurDp / LocalEdgeLightResolver / LocalScreenCornerRadius
        // 均未注入，卡片走各自默认值。
        com.iji.app.ui.components.dialog.LocalChromeLensEnabled provides true,
        com.iji.app.ui.components.dialog.LocalMaterialNoneEnabled provides com.iji.app.ui.PerfState.reducedEffects,
        com.iji.app.ui.components.dialog.LocalPredictiveBackEnabled provides com.iji.app.ui.util.PredictiveBackSettings.enabled,
    ) {
    top.yukonga.miuix.kmp.basic.Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        snackbarHost = {
            // 上移避让底部液态玻璃导航栏 + 悬浮记一笔按钮
            SnackbarHost(
                state = snackbarHostState,
                modifier = Modifier.padding(bottom = 96.dp),
            )
        },
    ) { _ ->
        BoxWithConstraints(
            modifier = Modifier
                .fillMaxSize()
                // 背景铺满（含状态栏区域），否则二级页面顶部会露出窗口底色形成色带。
                .background(MaterialTheme.colorScheme.background)
                // 上下都不垫系统栏 inset（edge-to-edge）：内容铺到屏幕最底，滚动时从手势条下穿过。
                // 顶部安全区由每个目的地在自己的容器里处理（见 ijiRoute），否则切页第一帧
                // 整个 NavHost 会跳一个状态栏高度；底部导航栏 inset 由各页滚动内容的底部留白
                // （ijiPageBottomPadding）与贴底悬浮件（navigationBarsPadding）自己让出——
                // 若在这里垫，滚动视口会被截在小白条上方，底部留出一条空白的页面底色。
        ) {
            // 宽屏（平板/横屏）走左侧 rail，手机走底部悬浮胶囊
            val wideLayout = maxWidth >= 600.dp
            NavHost(
                navController = navController,
                // 未同意当前版本隐私政策、或同意过但引导没走完的用户，第一屏就是引导页
                // （欢迎 → 协议与声明 → 配置步骤 → 完成）；同意在引导内的协议页完成。
                startDestination = if (startOnOnboarding) {
                    Routes.ONBOARDING
                } else {
                    Routes.HOME
                },
                modifier = Modifier
                    .fillMaxSize()
                    // 宽屏给左侧 rail 让位，避免内容被压在图标轨下面
                    .padding(start = if (wideLayout) 80.dp else 0.dp)
                    .nestedScroll(backdropScrollConnection)
                    // recordKey 用常量：路由变化不额外触发强制录制；tab 平推期间由
                    // mustRecord 逐帧录制，底栏玻璃同步跟随正在移动的内容。
                    // 仍传非 null —— 传 null 会**永久**每帧全屏录制。
                    .layerBackdrop(backdrop, recordKey = Unit, mustRecord = mustRecordBackdrop),
                // 转场统一由 NavMotion 提供：
                // - 主 tab：按底栏顺序整页平推，两页同速锁步、无 alpha，方向跟索引；
                // - push：新页从右推入 + 淡入，旧页左移 1/4 + 淡出（视差）；
                // - pop：方向相反的视差回位；
                // - 低内存设备自动关掉动画；系统「移除动画」由 MotionDurationScale 处理。
                // 特例「引导收尾 → 主页」：引导页已由内部收尾动画纵深退去（缩小+模糊+淡出），
                // 主页这里从深处推进落位（1.05→1 + 淡入），一镜到底接住镜头；引导页自身
                // 不再叠加 NavMotion 的横向滑出（避免纵向退场被横向位移打断）。
                enterTransition = {
                    if (isOnboardingFinishToHome(this)) onboardingHomeEnter() else motion.enter(this)
                },
                exitTransition = {
                    if (isOnboardingFinishToHome(this)) ExitTransition.None else motion.exit(this)
                },
                popEnterTransition = {
                    if (isOnboardingFinishToHome(this)) onboardingHomeEnter() else motion.popEnter(this)
                },
                popExitTransition = {
                    if (isOnboardingFinishToHome(this)) ExitTransition.None else motion.popExit(this)
                },
            ) {
                ijiRoute(Routes.HOME) {
                    HomeScreen(
                        onNavigateMine = { navController.navigate(Routes.MINE) },
                        onNavigateLedgerManage = { navController.navigate(Routes.LEDGER_MANAGE) },
                        onNavigateBillDetail = { navController.navigate("bill_detail/$it") },
                        onEditBillDetail = { navController.navigate("bill_detail/$it?edit=true") },
                        onNavigateReimburse = { navController.navigate(Routes.REIMBURSE_MANAGE) },
                    )
                }
                // 首次启动引导：完成 / 跳过都把引导出栈后落主页（onCancel 在首启模式下不会被调用）
                ijiRoute(Routes.ONBOARDING) { entry ->
                    val avatarResult by entry.savedStateHandle
                        .getStateFlow<String?>(KEY_ONBOARDING_AVATAR, null)
                        .collectAsStateWithLifecycle()
                    OnboardingWizardScreen(
                        reconfigure = false,
                        avatarResult = avatarResult,
                        onAvatarResultConsumed = {
                            entry.savedStateHandle[KEY_ONBOARDING_AVATAR] = null
                        },
                        onPickAvatarImage = { uri ->
                            // uri 含特殊字符，必须编码后再作为导航参数，否则路由解析会截断
                            navController.navigate(Routes.AVATAR_EDIT.replace("{uri}", Uri.encode(uri.toString())))
                        },
                        onFinish = {
                            navController.navigate(Routes.HOME) {
                                popUpTo(Routes.ONBOARDING) { inclusive = true }
                                launchSingleTop = true
                            }
                        },
                        onCancel = {},
                    )
                }
                // 重配：完成覆盖现有配置后回主页；取消不写任何东西、回引导教程页
                ijiRoute(Routes.ONBOARDING_RECONFIGURE) { entry ->
                    val avatarResult by entry.savedStateHandle
                        .getStateFlow<String?>(KEY_ONBOARDING_AVATAR, null)
                        .collectAsStateWithLifecycle()
                    OnboardingWizardScreen(
                        reconfigure = true,
                        avatarResult = avatarResult,
                        onAvatarResultConsumed = {
                            entry.savedStateHandle[KEY_ONBOARDING_AVATAR] = null
                        },
                        onPickAvatarImage = { uri ->
                            navController.navigate(Routes.AVATAR_EDIT.replace("{uri}", Uri.encode(uri.toString())))
                        },
                        onFinish = {
                            navController.navigate(Routes.HOME) {
                                popUpTo(Routes.HOME) { inclusive = false }
                                launchSingleTop = true
                            }
                        },
                        onCancel = { navController.popBackStack() },
                    )
                }
                ijiRoute(Routes.ASSETS) { entry ->
                    // 新建账户后要定位高亮：即使 MainViewModel 现在全 App 共享，
                    // 「一次性导航结果」仍放 Navigation 的 savedStateHandle——
                    // 它跟着返回栈走，进程重建后还在，也不会污染全局状态。
                    val highlight by entry.savedStateHandle
                        .getStateFlow<Long?>(KEY_HIGHLIGHT_ACCOUNT, null)
                        .collectAsStateWithLifecycle()
                    AssetsScreen(
                        onNavigateMine = { navController.navigate(Routes.MINE) },
                        onNavigateAddAccount = { navController.navigate(Routes.ADD_ACCOUNT) },
                        onNavigateAccount = { navController.navigate("account_detail/$it") },
                        onNavigateEditAccount = { navController.navigate("edit_account/$it") },
                        onNavigateBorrowLend = {
                            navController.navigate("borrow_lend/${it.name}")
                        },
                        onNavigateReimburse = { navController.navigate(Routes.REIMBURSE_MANAGE) },
                        highlightAccountId = highlight,
                        onHighlightConsumed = {
                            entry.savedStateHandle.remove<Long>(KEY_HIGHLIGHT_ACCOUNT)
                        },
                    )
                }
                ijiRoute(Routes.ADD_ACCOUNT) {
                    com.iji.app.ui.assets.AddAccountScreen(
                        onBack = { navController.popBackStack() },
                        onCreated = { newId ->
                            // 把新账户 id 交给资产页（返回后再滚动并高亮它）
                            navController.previousBackStackEntry
                                ?.savedStateHandle
                                ?.set(KEY_HIGHLIGHT_ACCOUNT, newId)
                            navController.popBackStack()
                        },
                    )
                }
                ijiRoute(
                    Routes.ACCOUNT_DETAIL,
                    arguments = listOf(navArgument("accountId") { type = NavType.LongType }),
                ) { backStack ->
                    val id = backStack.arguments?.getLong("accountId") ?: 0L
                    com.iji.app.ui.assets.AccountDetailScreen(
                        accountId = id,
                        onBack = { navController.popBackStack() },
                        onNavigateEdit = { navController.navigate("edit_account/$it") },
                        onNavigateBillDetail = { navController.navigate("bill_detail/$it") },
                        onNavigateReconcile = { name ->
                            navController.navigate(
                                "reconcile?account=${java.net.URLEncoder.encode(name, "UTF-8")}",
                            )
                        },
                    )
                }
                ijiRoute(
                    Routes.EDIT_ACCOUNT,
                    arguments = listOf(navArgument("accountId") { type = NavType.LongType }),
                ) { backStack ->
                    val id = backStack.arguments?.getLong("accountId") ?: 0L
                    // 只把 id 交给页面：账户数据由页面自己从 MainViewModel 取，
                    // 并区分「还没读出来」（加载态）与「账户已不存在」（空态），
                    // 避免首帧把编辑页闪成「添加账户」再退化成新建
                    com.iji.app.ui.assets.AddAccountScreen(
                        onBack = { navController.popBackStack() },
                        accountId = id,
                    )
                }
                ijiRoute(
                    Routes.BORROW_LEND,
                    arguments = listOf(navArgument("direction") { type = NavType.StringType }),
                ) { backStack ->
                    com.iji.app.ui.assets.BorrowLendScreen(
                        initialDirection = backStack.arguments?.getString("direction").orEmpty(),
                        onBack = { navController.popBackStack() },
                        onOpenOrder = { navController.navigate("borrow_lend_detail/$it") },
                    )
                }
                ijiRoute(
                    Routes.BORROW_LEND_DETAIL,
                    arguments = listOf(navArgument("txId") { type = NavType.LongType }),
                ) { backStack ->
                    com.iji.app.ui.assets.BorrowLendDetailScreen(
                        txId = backStack.arguments?.getLong("txId") ?: 0L,
                        onBack = { navController.popBackStack() },
                    )
                }
                ijiRoute(Routes.CALENDAR) {
                    CalendarScreen(
                        onNavigateMine = { navController.navigate(Routes.MINE) },
                        onNavigateBillDetail = { navController.navigate("bill_detail/$it") },
                    )
                }
                ijiRoute(Routes.STATS) {
                    StatsScreen(
                        onNavigateMine = { navController.navigate(Routes.MINE) },
                        onNavigateCategory = { categoryId, start, end ->
                            navController.navigate(
                                "stats_category?categoryId=${Uri.encode(categoryId)}" +
                                    "&start=$start&end=$end",
                            )
                        },
                    )
                }
                ijiRoute(
                    Routes.STATS_CATEGORY,
                    arguments = listOf(
                        navArgument("categoryId") { type = NavType.StringType },
                        navArgument("start") { type = NavType.StringType },
                        navArgument("end") { type = NavType.StringType },
                    ),
                ) { backStack ->
                    val args = backStack.arguments
                    fun dateArg(key: String): LocalDate =
                        args?.getString(key)?.let { runCatching { LocalDate.parse(it) }.getOrNull() }
                            ?: LocalDate.now()
                    CategoryBillsScreen(
                        categoryId = args?.getString("categoryId").orEmpty(),
                        start = dateArg("start"),
                        end = dateArg("end"),
                        onBack = { navController.popBackStack() },
                        onNavigateBillDetail = { navController.navigate("bill_detail/$it") },
                    )
                }
                ijiRoute(Routes.MINE) {
                    MineScreen(
                        onBack = { navController.popBackStack() },
                        onNavigate = { route -> navController.navigate(route) },
                    )
                }
                ijiRoute(
                    Routes.AVATAR_EDIT,
                    arguments = listOf(navArgument("uri") { type = NavType.StringType }),
                ) { backStack ->
                    // 「我的」页发起的裁剪直接回写全局 ProfileState；引导配置页发起的只把结果
                    // 作为一次性导航结果交回栈底向导写进 draft —— 引导是页内预览，跳过 / 取消
                    // 不能动真实头像（AvatarEditScreen 也就不会清理现役头像文件）
                    val forOnboarding = navController.previousBackStackEntry?.destination?.route in
                        setOf(Routes.ONBOARDING, Routes.ONBOARDING_RECONFIGURE)
                    AvatarEditScreen(
                        // Navigation 已对路径参数做过 URL 解码，这里直接用
                        uri = backStack.arguments?.getString("uri").orEmpty(),
                        onBack = { navController.popBackStack() },
                        onSaved = if (forOnboarding) {
                            { saved ->
                                navController.previousBackStackEntry
                                    ?.savedStateHandle
                                    ?.set(KEY_ONBOARDING_AVATAR, saved)
                            }
                        } else {
                            null
                        },
                    )
                }
                ijiRoute(Routes.PASSWORD_PROTECT) { PasswordProtectScreen(onBack = { navController.popBackStack() }) }
                ijiRoute(Routes.BACKUP_SETTINGS) {
                    BackupSettingsScreen(
                        onBack = { navController.popBackStack() },
                        onNavigateCloudBackup = { navController.navigate(Routes.CLOUD_BACKUP) },
                    )
                }
                ijiRoute(Routes.CLOUD_BACKUP) {
                    CloudBackupScreen(onBack = { navController.popBackStack() })
                }
                ijiRoute(Routes.DIAG_LOG) {
                    DiagLogScreen(onBack = { navController.popBackStack() })
                }
                ijiRoute(Routes.REIMBURSE_MANAGE) {
                    ReimburseManageScreen(
                        onBack = { navController.popBackStack() },
                        onOpenBill = { navController.navigate("bill_detail/$it") },
                    )
                }
                ijiRoute(Routes.TEMPLATE_MANAGE) {
                    TemplateManageScreen(
                        onBack = { navController.popBackStack() },
                        onCreateTemplate = { navController.navigate("template_edit/new") },
                        onEditTemplate = { id -> navController.navigate("template_edit/$id") },
                    )
                }
                ijiRoute(Routes.TEMPLATE_EDIT) { entry ->
                    TemplateEditScreen(
                        templateId = entry.arguments?.getString("templateId").orEmpty(),
                        onBack = { navController.popBackStack() },
                    )
                }
                ijiRoute(Routes.CATEGORY_MANAGE) {
                    CategoryManageScreen(
                        onBack = { navController.popBackStack() },
                        onNavigateEdit = { categoryId, type, parentId, ledger ->
                            navController.navigate(
                                Routes.CATEGORY_EDIT
                                    .replace("{categoryId}", Uri.encode(categoryId))
                                    .replace("{type}", type.name)
                                    .replace("{parentId}", Uri.encode(parentId))
                                    .replace("{ledger}", Uri.encode(ledger)),
                            )
                        },
                    )
                }
                ijiRoute(
                    Routes.CATEGORY_EDIT,
                    arguments = listOf(
                        navArgument("categoryId") { type = NavType.StringType },
                        navArgument("type") { type = NavType.StringType },
                        navArgument("parentId") { type = NavType.StringType },
                        navArgument("ledger") { type = NavType.StringType },
                    ),
                ) { backStack ->
                    val args = backStack.arguments
                    CategoryEditScreen(
                        categoryId = args?.getString("categoryId").orEmpty(),
                        type = runCatching {
                            TransactionType.valueOf(args?.getString("type").orEmpty())
                        }.getOrDefault(TransactionType.EXPENSE),
                        parentId = args?.getString("parentId").orEmpty(),
                        ledger = args?.getString("ledger").orEmpty(),
                        onBack = { navController.popBackStack() },
                    )
                }
                ijiRoute(Routes.TAG_MANAGE) {
                    TagManageScreen(
                        onBack = { navController.popBackStack() },
                        // 标签名可能含空格 / # / & 等字符，必须编码后放进 query 参数；
                        // Navigation 解析参数时会自动解码，页面里直接用 getString 即可
                        onOpenBills = { tag ->
                            navController.navigate("tag_bills?tag=${Uri.encode(tag)}")
                        },
                    )
                }
                ijiRoute(
                    Routes.TAG_BILLS,
                    arguments = listOf(navArgument("tag") { type = NavType.StringType }),
                ) { backStack ->
                    TagBillsScreen(
                        tag = backStack.arguments?.getString("tag").orEmpty(),
                        onBack = { navController.popBackStack() },
                        onNavigateBillDetail = { navController.navigate("bill_detail/$it") },
                    )
                }
                ijiRoute(
                    Routes.BILL_DETAIL,
                    arguments = listOf(
                        navArgument("txId") { type = NavType.LongType },
                        navArgument("edit") {
                            type = NavType.BoolType
                            defaultValue = false
                        },
                    ),
                ) { backStack ->
                    com.iji.app.ui.bill.BillDetailScreen(
                        txId = backStack.arguments?.getLong("txId") ?: 0L,
                        // 列表侧滑「编辑」直接展开编辑面板，与点行进来（只看）区分开
                        startInEdit = backStack.arguments?.getBoolean("edit") == true,
                        onBack = { navController.popBackStack() },
                        // 关联账单：点关联的另一笔再压一层详情，返回按键自然回上一笔
                        onOpenBill = { navController.navigate("bill_detail/$it") },
                    )
                }
                ijiRoute(Routes.LEDGER_MANAGE) {
                    LedgerManageScreen(onBack = { navController.popBackStack() })
                }
                ijiRoute(Routes.RECURRING_MANAGE) {
                    RecurringManageScreen(
                        onBack = { navController.popBackStack() },
                        onEditRule = { id ->
                            navController.navigate(if (id == 0L) "recurring_edit/new" else "recurring_edit/$id")
                        },
                    )
                }
                ijiRoute(Routes.RECURRING_EDIT) { entry ->
                    com.iji.app.ui.mine.RecurringEditScreen(
                        ruleId = entry.arguments?.getString("ruleId").orEmpty(),
                        onBack = { navController.popBackStack() },
                    )
                }
                ijiRoute(
                    Routes.RECONCILE,
                    arguments = listOf(
                        navArgument("account") {
                            type = NavType.StringType
                            nullable = true
                            defaultValue = null
                        },
                    ),
                ) { backStack ->
                    com.iji.app.ui.mine.ReconcileScreen(
                        accountName = backStack.arguments?.getString("account")
                            ?: com.iji.app.ui.mine.RECONCILE_ALL_ACCOUNTS,
                        onBack = { navController.popBackStack() },
                    )
                }
                ijiRoute(Routes.BUDGET) {
                    BudgetScreen(
                        onBack = { navController.popBackStack() },
                        onNavigateCategoryBudget = { navController.navigate(Routes.CATEGORY_BUDGET) },
                        onNavigateAlertHistory = { navController.navigate(Routes.BUDGET_ALERT_HISTORY) },
                    )
                }
                ijiRoute(Routes.BUDGET_ALERT_HISTORY) {
                    com.iji.app.ui.mine.BudgetAlertScreen(onBack = { navController.popBackStack() })
                }
                ijiRoute(Routes.CATEGORY_BUDGET) {
                    CategoryBudgetScreen(onBack = { navController.popBackStack() })
                }
                ijiRoute(Routes.FONT_SIZE) { FontSizeScreen(onBack = { navController.popBackStack() }) }
                ijiRoute(Routes.AUTO_BOOKKEEPING) {
                    AutoBookkeepingScreen(
                        onBack = { navController.popBackStack() },
                        onNavigate = { route -> navController.navigate(route) },
                    )
                }
                ijiRoute(Routes.AUTO_PERMISSION) {
                    AutoPermissionScreen(onBack = { navController.popBackStack() })
                }
                ijiRoute(Routes.AUTO_RULES) {
                    AutoRulesScreen(onBack = { navController.popBackStack() })
                }
                ijiRoute(Routes.AUTO_RECORD_HISTORY) {
                    AutoRecordHistoryScreen(onBack = { navController.popBackStack() })
                }
                ijiRoute(Routes.AUTO_SETTLE) {
                    AutoSettleScreen(onBack = { navController.popBackStack() })
                }
                ijiRoute(Routes.SCREENSHOT_SETTINGS) {
                    ScreenshotSettingsScreen(onBack = { navController.popBackStack() })
                }
                ijiRoute(Routes.SCREENSHOT_PERMISSION) {
                    ScreenshotPermissionScreen(
                        onBack = { navController.popBackStack() },
                        // 截屏来源在自动记账主页，退回上一页即可看到来源选择
                        onOpenSourcePicker = { navController.popBackStack() },
                    )
                }
                ijiRoute(Routes.SMART_CAPTURE) {
                    com.iji.app.ui.mine.SmartCaptureScreen(
                        onBack = { navController.popBackStack() },
                        // 详细编辑：带预填弹「记一笔」面板，不退出本页
                        onConfirmDetailEdit = { result ->
                            prefillBill = result
                            showAddSheet = true
                        },
                    )
                }
                ijiRoute(Routes.NOTIFICATION_RULES) {
                    com.iji.app.ui.mine.NotificationRulesScreen(
                        onBack = { navController.popBackStack() },
                    )
                }
                ijiRoute(Routes.PREFERENCES) {
                    PreferencesScreen(
                        onBack = { navController.popBackStack() },
                        onFontSize = { navController.navigate(Routes.FONT_SIZE) },
                    )
                }
                ijiRoute(Routes.ABOUT) {
                    AboutScreen(
                        onBack = { navController.popBackStack() },
                        onNavigateGuide = { navController.navigate(Routes.GUIDE_TUTORIAL) },
                        onNavigateLicense = { navController.navigate(Routes.LICENSE) },
                        onNavigatePrivacy = { navController.navigate(Routes.PRIVACY) },
                        onNavigateDiag = { navController.navigate(Routes.DIAG_LOG) },
                    )
                }
                ijiRoute(Routes.DONATION) { DonationScreen(onBack = { navController.popBackStack() }) }
                ijiRoute(Routes.CHANGELOG) { ChangelogScreen(onBack = { navController.popBackStack() }) }
                ijiRoute(Routes.UPDATE) {
                    UpdateScreen(
                        onBack = { navController.popBackStack() },
                        onNavigateChangelog = { navController.navigate(Routes.CHANGELOG) },
                        onNavigateRoadmap = { navController.navigate(Routes.DEV_ROADMAP) },
                    )
                }
                ijiRoute(Routes.DEV_ROADMAP) { RoadmapScreen(onBack = { navController.popBackStack() }) }
                ijiRoute(Routes.GUIDE_TUTORIAL) {
                    GuideTutorialScreen(
                        onBack = { navController.popBackStack() },
                        onReconfigure = { navController.navigate(Routes.ONBOARDING_RECONFIGURE) },
                    )
                }
                ijiRoute(Routes.LICENSE) { LicenseScreen(onBack = { navController.popBackStack() }) }
                ijiRoute(Routes.PRIVACY) { PrivacyPolicyScreen(onBack = { navController.popBackStack() }) }
                ijiRoute(Routes.BILL_IMPORT) {
                    BillImportScreen(
                        onBack = { navController.popBackStack() },
                        onNavigatePreview = { navController.navigate(Routes.BILL_IMPORT_PREVIEW) },
                        onNavigateHistory = { navController.navigate(Routes.IMPORT_HISTORY) },
                    )
                }
                ijiRoute(Routes.BILL_IMPORT_PREVIEW) {
                    com.iji.app.ui.mine.BillImportPreviewScreen(onBack = { navController.popBackStack() })
                }
                ijiRoute(Routes.IMPORT_HISTORY) {
                    com.iji.app.ui.mine.ImportHistoryScreen(onBack = { navController.popBackStack() })
                }

                // 「提示词与规则」总览 → 二级页（提示词编辑 / 本地规则编辑）
                ijiRoute(Routes.PROMPTS) {
                    com.iji.app.ui.ai.PromptRuleCenterScreen(
                        onBack = { navController.popBackStack() },
                        onOpenPrompt = { kind -> navController.navigate("prompt_edit/${kind.key}") },
                        onOpenRule = { id -> navController.navigate("local_rule_edit/$id") },
                        onCreateRule = { navController.navigate("local_rule_edit/new") },
                        onOpenBuiltinRules = { navController.navigate(Routes.BUILTIN_RULES) },
                        onNavigateAi = { navController.navigate(Routes.AI) },
                    )
                }
                ijiRoute(Routes.BUILTIN_RULES) {
                    com.iji.app.ui.ai.BuiltinRulesScreen(
                        onBack = { navController.popBackStack() },
                        onOpenRule = { id -> navController.navigate("local_rule_edit/$id") },
                    )
                }
                ijiRoute(Routes.PROMPT_EDIT) { entry ->
                    com.iji.app.ui.ai.PromptEditScreen(
                        kindKey = entry.arguments?.getString("kind").orEmpty(),
                        onBack = { navController.popBackStack() },
                    )
                }
                ijiRoute(Routes.LOCAL_RULE_EDIT) { entry ->
                    com.iji.app.ui.ai.LocalRuleEditScreen(
                        ruleId = entry.arguments?.getString("ruleId").orEmpty(),
                        onBack = { navController.popBackStack() },
                    )
                }
                ijiRoute(Routes.AI) {
                    com.iji.app.ui.ai.AiBookkeepingScreen(
                        onBack = { navController.popBackStack() },
                        onNavigatePrompts = { navController.navigate(Routes.PROMPTS) },
                    )
                }
            }

            // 全 App 返回键总入口（见 OverlayBackHandler）：栈里有弹窗时只关闭栈顶那一个。
            // 必须写在 NavHost 之后：同一 dispatcher 后注册者先响应，写在 NavHost 之前会被
            // NavHost 内置出栈 handler 抢先（实测在详情页开着记一笔抽屉按返回会直接退页）。
            // 「记一笔」抽屉自身不拦截返回键；抽屉里再开选择器时选择器位于栈顶，先关选择器。
            OverlayBackHandler()

            // 手机：胶囊 + 圆钮双玻璃底栏；宽屏：左侧 rail，内容让出 80dp。
            // 与 NavHost 同级，只在进出主 tab 区时滑入/滑出。
            if (wideLayout) {
                NavigationRail(
                    modifier = Modifier
                        .align(Alignment.CenterStart)
                        .fillMaxHeight(),
                    expanded = false,
                    color = MaterialTheme.colorScheme.background,
                    showDivider = false,
                ) {
                    MainTabs.forEachIndexed { index, tab ->
                        NavigationRailItem(
                            selected = selectedTab == index,
                            onClick = {
                                if (selectedTab != index) {
                                    navigateToTab(navController, routeForTabIndex(index))
                                }
                            },
                            icon = tab.icon,
                            label = tab.label,
                        )
                    }
                    NavigationRailItem(
                        selected = false,
                        onClick = { showAddSheet = true },
                        icon = MiuixIcons.Demibold.Add,
                        label = "记一笔",
                    )
                }
            } else {
                AnimatedVisibility(
                    visible = showBottomBar,
                    modifier = Modifier.align(Alignment.BottomCenter),
                    enter = slideInVertically(motion.slideSpring()) { it },
                    exit = slideOutVertically(motion.slideSpring()) { it },
                ) {
                    // 每格 21% 屏宽；4 格放不下时收到可用宽度
                    val pillWidth = minOf(
                        maxWidth * 0.21f * MainTabs.size,
                        maxWidth - 24.dp - 10.dp - 56.dp,
                    )
                    // 胶囊底边恒在导航栏 inset 之上再留 8dp：手势条从胶囊下方露出，内容在两者下穿过；
                    // 三键导航同理，不会被胶囊压住。根容器已不再垫底部 inset，必须在这里自己让。
                    val navBottom = WindowInsets.navigationBars
                        .asPaddingValues()
                        .calculateBottomPadding()
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .padding(bottom = navBottom + 8.dp)
                            .height(56.dp),
                        contentAlignment = Alignment.Center,
                    ) {
                        LiquidBottomTabs(
                            // 固定 lambda 实例，否则内部 snapshotFlow 反复重启
                            selectedTabIndex = remember(selectedTab) { { selectedTab } },
                            // 手势与路由同步都会回调，去重避免重复 navigate
                            onTabSelected = remember(navController) {
                                var reportedIndex = Int.MIN_VALUE
                                { index: Int ->
                                    if (index != reportedIndex) {
                                        reportedIndex = index
                                        navigateToTab(navController, routeForTabIndex(index))
                                    }
                                }
                            },
                            backdrop = backdrop,
                            tabsCount = MainTabs.size,
                            trailing = LiquidBottomTrailing(
                                icon = MiuixIcons.Demibold.Add,
                                contentDescription = "记一笔",
                                onClick = { showAddSheet = true },
                            ),
                            modifier = Modifier
                                .width(pillWidth + 10.dp + 56.dp)
                                .height(56.dp),
                        ) {
                            MainTabs.forEach { tab ->
                                LiquidBottomTab { BottomTabContent(tab.label, tab.icon) }
                            }
                        }
                    }
                }
            }

            // 预测性返回总闸：NavHost 的跟手转场无配置项可关，开关关闭时由本 handler 吞进度、松手再出栈。
            // 必须留在 BoxWithConstraints 内且位于 NavHost 之后：dispatcher 只发给最后注册的已启用回调，
            // 而 NavHost 在其 subcomposition 里（效果在测量阶段才应用），写在外面会先注册、抢不到手势。
            val pbGateEnabled = !PredictiveBackSettings.enabled &&
                LocalOverlayBackStack.current.isEmpty &&
                backStackEntry != null &&
                navController.previousBackStackEntry != null
            PredictiveBackHandler(enabled = pbGateEnabled) { progress ->
                try {
                    progress.collect { /* 吞掉进度：不 seek、不驱动任何动画 */ }
                    navController.popBackStack()
                } catch (e: CancellationException) {
                    // 手势取消：本闸没有产生任何动画状态，无需复位
                }
            }
        }

        // 应用更新：A 启动即检查（静默，每天一次），发现新版本弹窗告知；
        // 手动检查已独立为「更新」子页（Routes.UPDATE，入口在设置页「关于」组），与弹窗共用 UpdateFlow 状态机。
        // 弹窗必须留在 Scaffold 内容 lambda 内，IjiDialog 的弹层宿主由它提供。
        StartupUpdateCheck()
        UpdateDialog()
        // 云端远程配置（§9.2.2）：启动后台拉一次配置；有未读公告时弹一次，引导页不打扰
        AnnouncementHost(enabled = currentRoute !in setOf(Routes.ONBOARDING, Routes.ONBOARDING_RECONFIGURE))

        AddTransactionSheet(
            show = showAddSheet,
            onDismiss = {
                showAddSheet = false
                prefillBill = null
                openTemplatePicker = false
            },
            openTemplatePicker = openTemplatePicker,
            prefillType = prefillBill?.let { if (it.type == "income") com.iji.app.data.model.TransactionType.INCOME else com.iji.app.data.model.TransactionType.EXPENSE },
            // 通知记账已给出真实分类 id；只有 AI / 语音等按分类名回传的来源才走名字解析
            prefillCategoryId = prefillBill?.categoryId?.takeIf { it.isNotBlank() }
                ?: prefillBill?.categoryHint?.let { catName ->
                    (com.iji.app.data.repository.CategoryCatalog.expenses + com.iji.app.data.repository.CategoryCatalog.incomes)
                        .firstOrNull { it.name == catName.trim() }?.id
                },
            // 名称对不上时由面板提示「未识别分类」，不要静默落到默认分类
            prefillCategoryHint = prefillBill?.categoryHint,
            prefillAmountCents = prefillBill?.amountCents,
            prefillNote = prefillBill?.note,
            prefillAccount = prefillBill?.accountHint,
            prefillTags = prefillBill?.tags,
            prefillLedgerId = prefillBill?.ledgerId?.takeIf { it.isNotBlank() },
            // 通知账单保存成功后把「识别记录」里那条改成已确认，否则会一直挂在待入账
            onSubmitted = {
                prefillBill?.recordKey?.takeIf { it.isNotBlank() }
                    ?.let { AutoRecordStore.markConfirmedByKey(context, it) }
            },
        )

    }
    }
}

/** 主 tab 定义，底栏与宽屏 rail 共用 */
private data class MainTab(val label: String, val icon: ImageVector)

private val MainTabs = listOf(
    MainTab("账本", MiuixIcons.ListView),
    MainTab("资产", MiuixIcons.BankCards),
    MainTab("日历", MiuixIcons.Months),
    MainTab("统计", IjiIcons.SoundWave),
)

/** 单个 tab：图标 + 文字，颜色统一 80%（选中由滑块表达） */
@Composable
private fun ColumnScope.BottomTabContent(label: String, icon: ImageVector) {
    val tint = if (isAppDarkTheme()) {
        Color.White.copy(alpha = 0.8f)
    } else {
        Color.Black.copy(alpha = 0.8f)
    }
    Icon(
        imageVector = icon,
        contentDescription = label,
        tint = tint,
        modifier = Modifier.size(24.dp),
    )
    Text(
        text = label,
        color = tint,
        fontSize = 11.sp,
        fontWeight = FontWeight.Medium,
    )
}

private fun navigateToTab(navController: NavHostController, route: String) {
    navController.navigate(route) {
        popUpTo(Routes.HOME) { saveState = true }
        launchSingleTop = true
        restoreState = true
    }
}

// 「引导收尾 → 主页」一镜到底特例：只在引导页完成落盘去主页这一条边上生效，
// 引导中途去头像编辑页（ONBOARDING → AVATAR_EDIT）仍走 NavMotion 常规推入。
private fun isOnboardingFinishToHome(
    scope: AnimatedContentTransitionScope<NavBackStackEntry>,
): Boolean =
    scope.targetState.destination.route == Routes.HOME &&
        (scope.initialState.destination.route == Routes.ONBOARDING ||
            scope.initialState.destination.route == Routes.ONBOARDING_RECONFIGURE)

/** 主页从引导页退去的纵深处推进落位：时长与引导页内部收尾动画（FINISH_MS=360）对齐 */
private fun onboardingHomeEnter(): EnterTransition =
    scaleIn(
        initialScale = 1.05f,
        animationSpec = tween(360, easing = FastOutSlowInEasing),
    ) + fadeIn(tween(360, easing = LinearOutSlowInEasing))
