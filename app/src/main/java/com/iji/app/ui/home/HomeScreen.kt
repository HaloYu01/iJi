package com.iji.app.ui.home

import com.iji.app.data.repository.SettingsRepository
import com.iji.app.ui.theme.LocalDimens
import com.iji.app.ui.theme.Radius
import android.content.Context
import androidx.compose.ui.layout.positionInWindow
import com.iji.app.ui.components.menu.LiquidGlassDropdownMenu
import com.iji.app.ui.components.menu.LiquidGlassDropdownMenuItem
import com.iji.app.ui.components.menu.LiquidGlassDropdownOverlayHost
import com.iji.app.ui.effects.glass.LocalAppBackdrop
import org.json.JSONArray

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.derivedStateOf
import com.iji.app.ui.components.IjiTopBar
import com.iji.app.ui.components.ijiIconFocusRing
import com.iji.app.ui.components.ijiPrimaryButtonColors
import com.iji.app.ui.components.ijiTopBarContentPadding
import com.iji.app.ui.components.ijiPageBottomPadding
import com.iji.app.ui.components.ijiTopBarRecordHeight
import com.iji.app.ui.components.glassBackdropRecord
import com.iji.app.ui.components.rememberGlassBackdrop
import com.iji.app.ui.components.topbar.LiquidTopBarButton
import com.iji.app.ui.components.topbar.LiquidTopBarButtonSize
import com.iji.app.ui.components.topbar.topBarContentInset
import com.iji.app.ui.components.topbar.rememberTopBarScrollBehavior
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import com.iji.app.ui.components.IjiDialog
import com.iji.app.ui.components.IjiTextAction
import top.yukonga.miuix.kmp.basic.DropdownItem
import top.yukonga.miuix.kmp.basic.PopupPositionProvider
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.AutoAwesome
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.foundation.gestures.AnchoredDraggableDefaults
import androidx.compose.foundation.gestures.AnchoredDraggableState
import androidx.compose.foundation.gestures.DraggableAnchors
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.anchoredDraggable
import androidx.compose.foundation.gestures.animateTo
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.MutableState
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.foundation.layout.offset
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.unit.IntOffset
import kotlin.math.abs
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.iji.app.DaySummary
import com.iji.app.MainViewModel
import com.iji.app.data.model.BudgetAlertLevel
import com.iji.app.data.model.BudgetProgress
import com.iji.app.data.model.MonthStart
import com.iji.app.data.model.Transaction
import com.iji.app.data.model.netCents
import com.iji.app.data.model.TransactionType
import com.iji.app.data.repository.CategoryCatalog
import com.iji.app.ui.components.formatMoney
import com.iji.app.ui.components.formatSignedMoney
import com.iji.app.ui.assets.isBorrowOrder
import com.iji.app.ui.budget.BudgetProgressBar
import com.iji.app.ui.budget.NearLimitColor
import com.iji.app.ui.components.TransactionRow

import com.iji.app.ui.theme.IncomeGreen
import com.iji.app.ui.theme.ExpenseAmount
import com.iji.app.ui.theme.MiuixPrimary
import com.iji.app.ui.theme.minTouchTarget
import com.iji.app.ui.theme.AppleRed
import com.iji.app.ui.theme.SummaryCardBlueSoft
import com.iji.app.ui.theme.ApplePurple
import com.iji.app.ui.theme.TextSecondary
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import com.iji.app.DeleteBillsOutcome
import com.iji.app.ui.components.LocalSnackbarController
import com.iji.app.ui.util.saveToDownloads
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.icon.extended.ChevronBackward
import top.yukonga.miuix.kmp.icon.extended.ChevronForward
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Contacts
import top.yukonga.miuix.kmp.icon.extended.ListView
import top.yukonga.miuix.kmp.icon.extended.Backup
import top.yukonga.miuix.kmp.icon.extended.Reset
import top.yukonga.miuix.kmp.icon.extended.Search
import top.yukonga.miuix.kmp.icon.extended.Tune
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.TextField
import com.iji.app.ui.util.sharedMainViewModel

/** 列表一页渲染多少天：首屏只组合一页，滚到底后再加载 */
private const val DAYS_PER_PAGE = 20

/** 账本页（首页） */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun HomeScreen(
    onNavigateMine: () -> Unit = {},
    /** 账本管理：主页账本下拉菜单末尾的入口 */
    onNavigateLedgerManage: () -> Unit = {},
    /** 点一笔账单 → 打开账单详情页（看与改都在那一页） */
    onNavigateBillDetail: (Long) -> Unit = {},
    /** 侧滑「编辑」：同样进详情页，但直接展开编辑面板 */
    onEditBillDetail: (Long) -> Unit = {},
    /** 月份行右侧「报销」入口：进应收 / 垫付核销页（胶囊上的数字 = 全局待核销笔数） */
    onNavigateReimburse: () -> Unit = {},
    app: MainViewModel = sharedMainViewModel(),
    viewModel: HomeViewModel = viewModel(
        factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = HomeViewModel(app) as T
        },
    ),
) {
    // 单一状态源：列表数据与「是否已加载」同一次发射到达，不可能出现
    // ready 先到、days 还是初始空列表 → 先渲染「无账单」再跳账单
    val monthState by viewModel.monthUiState.collectAsStateWithLifecycle()
    val days = monthState.summaries
    val expenseCents = monthState.expenseCents
    val incomeCents = monthState.incomeCents
    val budgetExpenseCents = monthState.budgetExpenseCents
    val monthBudgetProgress by viewModel.monthBudgetProgress.collectAsStateWithLifecycle()
    val month by viewModel.selectedMonth.collectAsStateWithLifecycle()
    val ledger by viewModel.currentLedger.collectAsStateWithLifecycle()
    // 月口径：从设置注入 VM（改设置返回本页即生效）；isCurrentMonth / 剩余天数同口径
    val monthStartDay = SettingsRepository.getMonthStartDay(LocalContext.current)
    LaunchedEffect(monthStartDay) { app.setMonthStartDay(monthStartDay) }
    // 首帧是否就绪由 monthState.loaded 判定，与列表数据同帧到达
    val ready = monthState.loaded
    // 预算值在屏幕级收集一次：汇总卡和预算弹窗共用，避免同一个 Flow 订阅两遍
    val currentBudget by viewModel.monthlyBudgetCents.collectAsStateWithLifecycle()
    // 读库失败：不能伪装成「没有账单」
    val txError by viewModel.transactionsError.collectAsStateWithLifecycle()

    // 搜索 + 高级筛选（范围 / 类型 / 金额区间 / 日期区间 / 分类），统一放在一个条件对象里。
    // saveable：filter 决定列表内容，tab 切走再回来（含进程重建）不能丢，
    // 否则恢复的滚动位置对应的就是另一批数据。
    var filter by rememberSaveable(stateSaver = SearchFilterSaver) { mutableStateOf(SearchFilter()) }
    // 输入即时回显，过滤走 250ms 防抖：每敲一个字都重算整本账本是上一版卡顿的根因
    var queryText by rememberSaveable { mutableStateOf("") }
    LaunchedEffect(queryText) {
        if (queryText == filter.query) return@LaunchedEffect
        delay(250)
        filter = filter.copy(query = queryText)
    }
    // 搜索框默认收起：首屏多出一行账单；有生效条件时自动展开（否则摘要无从显示）。
    // 刻意不持久化：带筛选切走再回来，searchVisible 靠 filter.isActive 仍会展开；
    // 只为「空开着」而恢复它，还会连带自动唤起键盘，得不偿失。
    var searchOpen by remember { mutableStateOf(false) }
    val searchFocus = remember { FocusRequester() }
    val focusManager = LocalFocusManager.current
    LaunchedEffect(searchOpen) {
        if (searchOpen) {
            delay(150)
            runCatching { searchFocus.requestFocus() }
        }
    }
    var showFilterDialog by remember { mutableStateOf(false) }
    var ledgerMenuOpen by remember { mutableStateOf(false) }
    // 账本下拉面板锚点（占位图标左上角 root 坐标）与展开 fraction（1:1 控件要求外部持有）
    val ledgerMenuAnchor = remember { mutableStateOf(Rect.Zero) }
    val menuHostOrigin = remember { mutableStateOf(Offset.Zero) }
    val ledgerMenuFraction = remember { Animatable(0f) }
    var pendingDelete by remember { mutableStateOf<Transaction?>(null) }
    // 「退款」入口选中的账单；非 null 时打开退款金额弹窗（直接标注在账单上）
    var refundTarget by remember { mutableStateOf<Transaction?>(null) }
    // 附件查看器：账单 + 从第几张开始看
    var viewingAttachments by remember { mutableStateOf<Pair<Transaction, Int>?>(null) }
    // 多选模式（模态批量会话：切 tab 回来刻意不恢复，避免拿着过期选中集误批量操作）
    var multiSelectMode by remember { mutableStateOf(false) }
    val selectedIds = remember { mutableStateListOf<Long>() }
    // 批量删除 / 批量导出的二次确认
    var bulkDeleteConfirm by remember { mutableStateOf(false) }
    var bulkExportConfirm by remember { mutableStateOf(false) }
    // 滑动刷选：行边界（窗口坐标）+ 列表坐标；只在多选模式下行才写入，避免平时给滚动加开销
    val rowBounds = remember { mutableMapOf<Long, Rect>() }
    var listCoordinates by remember { mutableStateOf<LayoutCoordinates?>(null) }
    val snackbar = LocalSnackbarController.current
    val context = LocalContext.current
    // 折叠状态：`账本|月|日期` -> 是否展开（默认展开）；带账本和月份，切走再切回还是原样。
    // 只把「收起」的 key 落盘，重启后仍是原样。
    val expandedDays = remember {
        mutableStateMapOf<String, Boolean>().apply {
            DayCollapseStore.load(context).forEach { put(it, false) }
        }
    }
    // 当前滑出操作区的账单卡片（点击账单以外区域时回弹复位）；随页面状态保存，切 tab 回来不收起
    var openedCardId by rememberSaveable { mutableStateOf<Long?>(null) }
    // 点击「编辑/删除」胶囊按钮时置位，阻止容器级 detectTapGestures 把已开卡片回弹关闭
    val suppressCardClose = remember { mutableStateOf(false) }

    // 列表底表用**全量**账单：范围切「全部时间」时按天分组要跨月
    val allTx by viewModel.transactions.collectAsStateWithLifecycle()

    // 报销入口角标：全局待核销（待处理 / 待确认）笔数，跨月合计——核销是跨月的事，
    // 与报销核销页的「待收回」同口径；借入 / 借出行归借贷页，不计入；为 0 时胶囊只显示「报销」二字
    val reimbursePendingCount = remember(allTx) {
        allTx.count { it.reimburseState.isOpen && !it.isBorrowOrder }
    }

    /**
     * 列表数据源（两层缓存）：
     * 1. [scopeDays]：范围（本月 / 全部时间）决定的底表 —— 只有换范围才重新按天分组；
     * 2. [filteredDays]：在底表上逐笔套条件 —— 关键词变化只走这一层，不再重跑 groupBy。
     */
    val scopeDays = remember(filter.scope, days, allTx) {
        if (filter.scope == SearchScope.MONTH) {
            days
        } else {
            allTx.groupBy { it.date }
                .entries
                .sortedByDescending { it.key }
                .map { (date, txs) ->
                        DaySummary(
                            date = date,
                            transactions = txs.sortedByDescending { it.id },
                            expenseCents = txs
                                .filter { it.type == TransactionType.EXPENSE && !it.excludeFromStats }
                                .sumOf { it.netCents },
                            incomeCents = txs.filter { it.type == TransactionType.INCOME && !it.excludeFromStats }.sumOf { it.amountCents },
                        )
                    }
        }
    }
    val filteredDays = remember(scopeDays, filter) {
        scopeDays.mapNotNull { day ->
            val matched = day.transactions.filter { tx ->
                tx.matchesFilter(filter)
            }
            if (matched.isEmpty()) {
                null
            } else {
                day.copy(
                    transactions = matched,
                    // 与 monthUiState 同口径：剔除「不计入收支」，否则日头相加 ≠ 汇总卡
                    expenseCents = matched
                        .filter { it.type == TransactionType.EXPENSE && !it.excludeFromStats }
                        .sumOf { it.netCents },
                    incomeCents = matched.filter { it.type == TransactionType.INCOME && !it.excludeFromStats }.sumOf { it.amountCents },
                )
            }
        }
    }

    // ── 概览派生数据（预算行）──
    // 卡片的预算数值（剩余 / 进度）始终基于「当前周期」，因此日均预算 / 今日剩余
    // 只在浏览当前月时展示，翻历史月份不给错位数据。当前月 = 当前口径月的锚。
    val isCurrentMonth = month == MonthStart.anchorOf(LocalDate.now(), monthStartDay)
    // 日均预算 = **剩余预算 ÷ 剩余天数**（动态日均）：花得多，后面每天能用的就变少。
    // 剩余预算与卡片「预算剩余」同一数据源（含结转，超支为负）；剩余天数**含今天**——
    // 「今日剩余 = 日均 − 今日支出」里的今天也在日均口径里，两边才闭合。
    // 超支时剩余为负，日均钳到 0（红卡 + 已超支已经表达状态，不再显示负数日均）。
    val dailyBudgetCents = if (isCurrentMonth) {
        val remainingCents = monthBudgetProgress?.remainingCents
            ?: (currentBudget - budgetExpenseCents).takeIf { currentBudget > 0L }
        val monthEnd = MonthStart.endOf(month, monthStartDay)
        val remainingDays = (monthEnd.toEpochDay() - LocalDate.now().toEpochDay() + 1).toInt()
        if (remainingCents != null && remainingCents > 0L && remainingDays > 0) {
            remainingCents / remainingDays
        } else {
            0L
        }
    } else {
        0L
    }
    // 今日支出（与预算同一口径：剔除「不计入预算」）。今天必在本月汇总里，
    // 不必再扫一遍全量账单；浏览历史月份时 dailyBudgetCents 为 0，此处取 0 即可。
    val todayExpenseCents = remember(days) {
        val today = LocalDate.now()
        days.firstOrNull { it.date == today }?.transactions
            ?.filter { it.type == TransactionType.EXPENSE && !it.excludeFromBudget }
            ?.sumOf { it.netCents } ?: 0L
    }
    // 今日剩余 = 日均预算 − 今日支出；可为负（今日已超）
    val todayRemainingCents = if (dailyBudgetCents > 0L) dailyBudgetCents - todayExpenseCents else null

    // ── 多选派生数据 ──
    // 用 allTx 而不是当前筛选结果：筛选条件变化不该让已选中的账单"凭空消失"
    val selectedTxs by remember { derivedStateOf { allTx.filter { it.id in selectedIds } } }
    val selectedExpenseCents = selectedTxs.filter { it.type == TransactionType.EXPENSE }.sumOf { it.netCents }
    val selectedIncomeCents = selectedTxs.filter { it.type == TransactionType.INCOME }.sumOf { it.amountCents }
    // 全选只作用于当前可见列表
    val visibleIds = remember(filteredDays) { filteredDays.flatMap { day -> day.transactions.map { it.id } } }
    val allVisibleSelected = visibleIds.isNotEmpty() && visibleIds.all { it in selectedIds }

    fun exitMultiSelect() {
        multiSelectMode = false
        selectedIds.clear()
        openedCardId = null
    }

    fun toggleSelection(id: Long) {
        if (!selectedIds.remove(id)) selectedIds.add(id)
    }

    // 多选栏的玻璃采样层：只录列表内容列（栏是列表的兄弟节点，不在录制树内 → 无自引用
    // SIGSEGV 风险，见 LiquidGlassDropdownOverlayHost 注释）。降级（无 RenderEffect /
    // 降低动态效果）时 backdrop 为 null，栏退实色面。采样节点只在多选态挂载，普通态零开销。
    val multiSelectGlass = rememberGlassBackdrop()
    // 选中高亮 / 筛选与月份切换不产生滚动事件，采样层不会自动重录 → 内容变了要强制补录，
    // 否则玻璃折射的还是旧画面（行高亮、换月后的账单都定格在旧帧）
    LaunchedEffect(selectedIds.size, month, filter) {
        if (multiSelectMode) multiSelectGlass.forceRecord()
    }

    // 返回键：多选状态下只退出多选（唯一入口：清空已选 → 收起操作栏 →
    // 行高亮消失 → 内容留白恢复 96dp），不离开首页、不退出应用。
    // 弹层打开时本回调自动让位给弹层（优先级见 MultiSelectBackHandler 注释）；
    // 普通状态下不注册回调，退出逻辑（NavHost 出栈 / 系统退出）保持原样。
    MultiSelectBackHandler(active = multiSelectMode, onExit = ::exitMultiSelect)

    // ── 固定顶栏：浮在列表之上，滚动时不动（内容从横栏下方开始滚过去）──
    val listState = rememberLazyListState()
    // 滚动即收起：列表一开始滚动（手指拖动或惯性），左滑打开的账单卡就平滑回弹——
    // 否则操作区跟着列表滚走、滚回来还开着，竖向滑动时看起来像「账单不回弹」。
    // openCardId 置 null 后由卡片的两锚点状态机从当前偏移平滑归位
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }
            .collect { scrolling ->
                if (scrolling && openedCardId != null) {
                    openedCardId = null
                }
            }
    }
    val topBarSurface = MaterialTheme.colorScheme.background
    val topBarBackdrop = rememberLayerBackdrop { drawRect(topBarSurface); drawContent() }
    // 顶栏采样层节流：滚动中隔帧重录 + 停帧补录（BackdropRecordGate）。滚动帧整屏
    // 重录（LazyColumn 全屏 GPU 层）是首页滑动最重的单项开销之一，玻璃模糊半帧率
    // 刷新肉眼无感，成本减半；isScrollInProgress true→false 的写入会 invalidate
    // 订阅它的 draw（mustRecord 在 draw 期读），天然产生停帧补录的那次咨询。
    // mustRecord lambda 必须 remember 稳定，否则每次重组 update→markNeedsRecord
    // 退化成每帧录。
    val topBarRecordGate = remember { com.iji.app.ui.effects.glass.BackdropRecordGate() }
    val topBarMustRecord = remember(listState) { { topBarRecordGate.shouldRecord(listState.isScrollInProgress) } }
    // 采样层只在列表已滚动时才挂：未滚动时横栏下方就是页面底色，没有可模糊的内容，
    // 此时不挂可省掉每帧一次全屏录制（Miuix 的 layerBackdrop 无 recordKey 门控）。
    val listScrolled by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0
        }
    }
    val scrollBehavior = rememberTopBarScrollBehavior()

    // 分页：按天渐进加载。SQL 已按月取数，这一层是给「全部时间」兜住几百天的渲染量；
    // 用 saveable 保存，tab 切走再回来不丢分页深度。
    var visibleDays by rememberSaveable { mutableStateOf(DAYS_PER_PAGE) }

    // 列表内容标识：month / ledger / 筛选任一变化 = 展示的是新一批数据，
    // 查看位置回顶、顶栏展开复位、分页收回首页天数。
    //
    // ⚠️ 这是「切 tab 回来就置顶」bug 的根修点：LaunchedEffect 在**每次进入组合**时都会执行
    // （键没变也拦不住），而 tab 切走再回来是全新组合——无条件 scrollToItem(0) 会把
    // 刚恢复的滚动位置打到顶部。所以复位只认「内容标识真的变了」：标识与滚动位置、
    // 分页深度一样走 Navigation 状态保存，切页往返、进程重建后两边对得上，不会误触发。
    val contentKey = "$month|$ledger|$filter"
    var consumedContentKey by rememberSaveable { mutableStateOf<String?>(null) }
    LaunchedEffect(contentKey) {
        if (contentKey != consumedContentKey) {
            scrollBehavior.state.heightOffset = 0f
            listState.scrollToItem(0)
            visibleDays = DAYS_PER_PAGE
            consumedContentKey = contentKey
        }
    }

    // 搜索框是插在列表头部的 item（key = "search"）。列表带着滚动位置打开时，LazyColumn
    // 会锚住原第一项、把搜索框排进顶栏下方的让位区 —— 视觉上就是「搜索框卡在顶栏阴影底部、
    // 只露出一条」。打开瞬间（含筛选弹窗应用后框自动展开）先复位到列表顶部，并把顶栏折叠
    // 偏移归零（scrollToItem 是直接重排、不走嵌套滚动派发，不会自己把大标题展开回来），
    // 让搜索框稳定落在展开态顶栏的正下方。
    // 同样的回页重跑问题：带着已展开的搜索框（激活的筛选）切 tab 回来不该再复位——
    // saveable 消费标记只认「这次组合里 searchVisible 从无到有」。
    val searchVisible = searchOpen || filter.isActive
    var searchResetConsumed by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(searchVisible) {
        if (searchVisible && !searchResetConsumed) {
            scrollBehavior.state.heightOffset = 0f
            listState.scrollToItem(0)
            searchResetConsumed = true
        } else if (!searchVisible) {
            searchResetConsumed = false
        }
    }

    val pagedDays = remember(filteredDays, visibleDays) { filteredDays.take(visibleDays) }

    Box(modifier = Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
    LazyColumn(
        state = listState,
        modifier = Modifier
            // 平板 / 折叠屏：内容限宽居中，账单行不再横跨 800dp（手机上 widthIn 不生效）
            .fillMaxHeight()
            .widthIn(max = 640.dp)
            .align(Alignment.TopCenter)
            .background(MaterialTheme.colorScheme.background)
            .topBarContentInset(scrollBehavior)
            .nestedScroll(scrollBehavior.nestedScrollConnection)
            .then(if (listScrolled) Modifier.layerBackdrop(topBarBackdrop, recordKey = Unit, mustRecord = topBarMustRecord, recordHeight = ijiTopBarRecordHeight()) else Modifier)
            // 多选栏玻璃的录制节点：只在多选态挂载；与顶栏采样层各自独立闸门，互不影响
            .then(if (multiSelectMode) Modifier.glassBackdropRecord(multiSelectGlass) else Modifier)
            .onGloballyPositioned { listCoordinates = it }
            // 多选模式下的长按刷选（单击仍由卡片自己的手势切换选中）
            .pointerInput(Unit) {
                billPaintGesture(
                    multiSelectMode = { multiSelectMode },
                    rowBounds = rowBounds,
                    listCoordinates = { listCoordinates },
                    listState = listState,
                    isSelected = { it in selectedIds },
                    applySelection = { id, select ->
                        if (select) {
                            if (id !in selectedIds) selectedIds.add(id)
                        } else {
                            selectedIds.remove(id)
                        }
                    },
                )
            }
            // 点击账单以外（未被消费的空白区域）时，滑出的操作区回弹复位；
            // 但点中「编辑/删除」按钮时 suppressCardClose 已置位，需跳过以免误关
            .pointerInput(Unit) {
                detectTapGestures(
                    onPress = { suppressCardClose.value = false },
                    onTap = {
                        if (suppressCardClose.value) {
                            suppressCardClose.value = false
                        } else {
                            openedCardId = null
                        }
                    },
                )
            },
        // 多选时底部多出一条操作栏，留白跟着加大，避免最后几行被压住
        contentPadding = PaddingValues(
            top = ijiTopBarContentPadding(),
            bottom = ijiPageBottomPadding(if (multiSelectMode) 208.dp else 96.dp),
        ),
    ) {
        // 搜索框常驻挂载（不可见时高度为 0）：挂载/卸载由 if 控制的话，收起瞬间 item
        // 直接从组合里移除，退出动画来不及播就消失了。显隐全权交给 AnimatedVisibility。
        item(key = "search") {
            // 弹出/收起动画与当日账单区同一套弹簧（高度展开 + 淡入）：从展开态顶栏
            // 下沿「垂下来」，而不是凭空闪现。visible 跟随 searchVisible（与顶栏复位
            // 逻辑同一个信号），filter.isActive 时保持显示（摘要行常驻）
            AnimatedVisibility(
                visible = searchVisible,
                enter = expandVertically(
                    animationSpec = spring(dampingRatio = 0.8f, stiffness = 480f),
                ) + fadeIn(animationSpec = spring(dampingRatio = 0.8f)),
                exit = shrinkVertically(
                    animationSpec = spring(dampingRatio = 0.8f, stiffness = 480f),
                ) + fadeOut(animationSpec = spring(dampingRatio = 0.8f)),
            ) {
                SearchField(
                    query = queryText,
                    onQueryChange = { queryText = it },
                    onOpenFilter = { showFilterDialog = true },
                    filterActive = filter.isActive,
                    summary = filter.summary(),
                    focusRequester = searchFocus,
                    // 摘要行的「清除」= 清空全部条件（含关键词），字段内的小 × 只清关键词
                    onClearFilter = {
                        queryText = ""
                        filter = SearchFilter()
                        // 条件全清了，搜索框也收起来，把那一行还给列表
                        searchOpen = false
                    },
                )
            }
        }
        item(key = "month") {
            MonthSelector(
                month = month,
                monthStartDay = monthStartDay,
                onPrev = { viewModel.prevMonth() },
                onNext = { viewModel.nextMonth() },
                // 范围切到「全部时间」后月份不参与过滤：翻月箭头置灰，避免点了没反应
                monthRelevant = filter.scope == SearchScope.MONTH,
                // 「报销」入口挂月份行右侧：数字 = 全局待核销笔数，点按直达核销页。
                // 不再承担列表筛选——核销跨月进行，不该被月份框住，统一到管理页处理
                trailing = {
                    ReimburseChip(
                        pendingCount = reimbursePendingCount,
                        onClick = onNavigateReimburse,
                    )
                },
            )
        }
        item(key = "summary") {
            SummaryCard4(
                expenseCents = expenseCents,
                incomeCents = incomeCents,
                budgetCents = currentBudget,
                budgetExpenseCents = budgetExpenseCents,
                budgetProgress = monthBudgetProgress,
                dailyBudgetCents = dailyBudgetCents,
                todayRemainingCents = todayRemainingCents,
            )
        }

        // 读取失败：给出原因和重试，而不是渲染成空列表
        if (txError != null) {
            item(key = "load-error") {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = LocalDimens.current.screenPadding, vertical = 4.dp)
                        .clip(RoundedCornerShape(Radius.xl))
                        .background(AppleRed.copy(alpha = 0.1f))
                        .padding(start = 12.dp, end = 4.dp, top = 2.dp, bottom = 2.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(
                        "账单读取失败：$txError",
                        style = MaterialTheme.typography.bodySmall,
                        color = AppleRed,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f),
                    )
                    IjiTextAction(
                        text = "重试",
                        onClick = { viewModel.retryLoadTransactions() },
                        compact = true,
                    )
                }
            }
        }

        // 加载中：先给骨架行，不让「还没有账单」先闪一下
        if (!ready) {
            item(key = "skeleton") { BillListSkeleton() }
        } else if (txError == null && filteredDays.isEmpty()) {
            item(key = "empty") {
                BillsEmptyState(
                    kind = when {
                        filter.isActive -> EmptyKind.FILTERED
                        allTx.isEmpty() -> EmptyKind.NO_BILL_AT_ALL
                        else -> EmptyKind.NO_BILL_THIS_MONTH
                    },
                    filterSummary = filter.summary(),
                    // 「清除筛选」要把快捷开关也复位，否则点了还是空
                    onClearFilter = {
                        queryText = ""
                        filter = SearchFilter()
                    },
                    onPrevMonth = { viewModel.prevMonth() },
                )
            }
        }

        pagedDays.forEach { day ->
            val collapseKey = "$ledger|$month|${day.date}"
            val expanded = expandedDays[collapseKey] ?: true
            // 日期头吸顶：长列表滚动时始终能看到"这是哪天"
            stickyHeader(key = "day-${day.date}") {
                DayHeaderV2(
                    day = day,
                    expanded = expanded,
                    onToggle = {
                        expandedDays[collapseKey] = !expanded
                        DayCollapseStore.save(context, expandedDays.filterValues { !it }.keys)
                    },
                )
            }
            // 当日账单区：展开/收起走 Miuix 弹簧过渡（高度收缩 + 淡入淡出）
            item(key = "day-${day.date}-txs") {
                AnimatedVisibility(
                    visible = expanded,
                    enter = expandVertically(
                        animationSpec = spring(dampingRatio = 0.8f, stiffness = 480f),
                    ) + fadeIn(animationSpec = spring(dampingRatio = 0.8f)),
                    exit = shrinkVertically(
                        animationSpec = spring(dampingRatio = 0.8f, stiffness = 480f),
                    ) + fadeOut(animationSpec = spring(dampingRatio = 0.8f)),
                ) {
                    // 同一天的账单包进**一张**圆角卡：卡内 0 间距、行间用极细分割线贯穿，
                    // 不同日期的组之间靠日期头 + 留白分隔（对照目标样式，替代原先一笔一张卡）
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = LocalDimens.current.screenPadding, vertical = 4.dp)
                            .clip(RoundedCornerShape(Radius.sheet))
                            .background(MaterialTheme.colorScheme.surface),
                    ) {
                        day.transactions.forEachIndexed { index, tx ->
                            if (index > 0) {
                                // 从文字起点起画（14 卡内边距 + 40 图标 + 12 间距），左侧图标区留白：
                                // 通栏线在密集列表里显得廉价，半截线保留行界功能又更轻。
                                // outline 随明暗自适应；DividerGray 固定近白，暗色下刺眼
                                HorizontalDivider(
                                    modifier = Modifier.padding(start = 66.dp),
                                    thickness = 0.5.dp,
                                    color = MaterialTheme.colorScheme.outline,
                                )
                            }
                            TransactionCard(
                                tx = tx,
                                grouped = true,
                                // 上报行边界供刷选命中判断。**不能只在多选时写**：
                                // 进入多选不会让行的布局发生变化，onGloballyPositioned 也就不再回调，
                                // 结果第一次长按拖动时命中表还是空的（已踩过）。纯 map 写入无重组开销。
                                modifier = Modifier.onGloballyPositioned {
                                    rowBounds[tx.id] = it.boundsInWindow()
                                },
                                isSelected = selectedIds.contains(tx.id),
                                multiSelectMode = multiSelectMode,
                                openCardId = openedCardId,
                                onOpenChange = { open ->
                                    if (open) {
                                        openedCardId = tx.id
                                    } else if (openedCardId == tx.id) {
                                        // 只允许当前打开的卡关闭自己；上一张卡的自动收起
                                        // 不能清掉新一张卡刚写入的打开态
                                        openedCardId = null
                                    }
                                },
                                onClick = {
                                    if (multiSelectMode) {
                                        toggleSelection(tx.id)
                                    } else {
                                        onNavigateBillDetail(tx.id)
                                    }
                                },
                                onEdit = { onEditBillDetail(tx.id) },
                                onLongClick = {
                                    // 长按进入多选：先清空残留，再选中当前这笔
                                    if (!multiSelectMode) {
                                        multiSelectMode = true
                                        openedCardId = null
                                        selectedIds.clear()
                                        selectedIds.add(tx.id)
                                    }
                                },
                                onDelete = { pendingDelete = tx },
                                // 标注退款：只对「正向支出」开放（红字/转账/收入没有退款语义）
                                onRefund = if (tx.type == TransactionType.EXPENSE && tx.amountCents > 0L) {
                                    { refundTarget = tx }
                                } else {
                                    null
                                },
                                // 附件：列表里只看得见缩略图，点开是大图查看器
                                onOpenAttachments = if (tx.attachments.isNotEmpty()) {
                                    { index -> viewingAttachments = tx to index }
                                } else {
                                    null
                                },
                                suppressCardClose = suppressCardClose,
                            )
                        }
                    }
                }
            }
        }

        // 还有更多天：一次性只渲染一页，避免「全部时间」把几百天全塞进组合
        if (ready && filteredDays.size > pagedDays.size) {
            item(key = "load-more") {
                Box(
                    Modifier.fillMaxWidth().padding(vertical = 10.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    top.yukonga.miuix.kmp.basic.TextButton(
                        text = "加载更多（还有 ${filteredDays.size - pagedDays.size} 天）",
                        onClick = { visibleDays += DAYS_PER_PAGE },
                        cornerRadius = Radius.xxl,
                    )
                }
            }
        }
    }

        // 固定顶栏（浮层，最后绘制；滚动时不动，内容从它下方滑过并被渐进式模糊柔化）
        IjiTopBar(
            backdrop = topBarBackdrop,
            title = ledger,
            // 账本名默认 32sp 太重，压到 20sp（收起态小标题按 0.85 倍同步走）
            largeTitleFontSize = 20.sp,
            scrollBehavior = scrollBehavior,
            startAction = { backdropAlpha, shadowAlpha ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    // 账本切换下拉（NexioSchedule LiquidGlassDropdownMenu；触发器在左缘，面板左对齐）。
                    // 占位槽只负责定位与点击，玻璃圆钮与面板由页面根的 overlay 层绘制（不占顶栏布局）。
                    // 收起态玻璃圆钮 = 本组件（采样 topBarBackdrop，页面内无自捕获先例）；
                    // 面板展开时在 popup 层从本占位位置长出（onGloballyPositioned 只做定位上报）
                    LiquidTopBarButton(
                        // 账本切换用 Backup 图标，与搜索/我的同尺寸（Action 22dp）
                        icon = MiuixIcons.Backup,
                        contentDescription = "切换账本",
                        iconSize = com.iji.app.ui.theme.IjiIconSize.Action,
                        onClick = { ledgerMenuOpen = true },
                        backdrop = topBarBackdrop,
                        backdropAlpha = backdropAlpha,
                        shadowAlpha = shadowAlpha,
                        // 玻璃一镜到底的另一半：图标随 fraction 漂移淡出的同时，圆钮玻璃
                        // 与阴影按面板容器 alpha 的饱和节奏让位给面板玻璃（收起反向回补），
                        // 不再出现面板长出时玻璃底纹丝不动、两块玻璃硬叠的突兀感
                        menuFraction = { ledgerMenuFraction.value },
                        iconModifier = Modifier.graphicsLayer {
                            // 一镜到底（NexioSchedule）：面板从本钮长出，图标随 fraction 向面板
                            // 内部（右下）漂移并提前淡完（k=2.5）；收起以更小系数更早浮现（k=1.7）
                            val iconK = if (ledgerMenuOpen) 2.5f else 1.7f
                            val p = (ledgerMenuFraction.value * iconK).coerceIn(0f, 1f)
                            alpha = 1f - p
                            translationX = p * 10.dp.toPx()
                            translationY = p * 10.dp.toPx()
                        },
                        modifier = Modifier.onGloballyPositioned { ledgerMenuAnchor.value = it.boundsInWindow() },
                    )
                    // 返回本月：翻离当前口径月才出现（本月不占位），与账本管理同款玻璃圆钮
                    if (month != MonthStart.anchorOf(LocalDate.now(), monthStartDay)) {
                        LiquidTopBarButton(
                            icon = MiuixIcons.Reset,
                            contentDescription = "返回本月",
                            iconSize = com.iji.app.ui.theme.IjiIconSize.Action,
                            onClick = { viewModel.backToThisMonth() },
                            backdrop = topBarBackdrop,
                            backdropAlpha = backdropAlpha,
                            shadowAlpha = shadowAlpha,
                        )
                    }
                }
            },
            onMineClick = onNavigateMine,
            endAction = { backdropAlpha, shadowAlpha ->
                // 搜索从常驻一行改为顶栏入口：点开才占列表空间。
                // 有条件生效时不能收起（摘要行要一直在），此时入口只负责聚焦
                val canCollapse = searchOpen && !filter.isActive && queryText.isBlank()
                LiquidTopBarButton(
                    icon = MiuixIcons.Search,
                    contentDescription = if (canCollapse) "收起搜索" else "搜索",
                    onClick = {
                        if (canCollapse) {
                            searchOpen = false
                            focusManager.clearFocus()
                        } else {
                            searchOpen = true
                            runCatching { searchFocus.requestFocus() }
                        }
                    },
                    backdrop = topBarBackdrop,
                    backdropAlpha = backdropAlpha,
                    shadowAlpha = shadowAlpha,
                )
            },
        )

        // 账本切换下拉 overlay（NexioSchedule LiquidGlassDropdownMenu）：面板长在全屏覆盖层，
        // graphicsLayer 平移到顶栏圆钮位置（控件自带 24dp 阴影内缩，对齐 44dp 占位中心）。
        // 放在 IjiTopBar 之后：面板展开时盖过顶栏其余部分，与上游 chrome 层叠放一致。
        val ledgerBackdrop = LocalAppBackdrop.current
        if (ledgerBackdrop != null) {
            // 宿主必须是 popup 层（LiquidGlassDropdownOverlayHost，内走 Miuix DialogLayout）：
            // 放 NavHost 内会自捕获（drawBackdrop 节点被 layerBackdrop 录进采样图）
            // → RenderNode 递归 SIGSEGV
            LiquidGlassDropdownOverlayHost(expanded = ledgerMenuOpen, onOutsideTap = { ledgerMenuOpen = false }) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .onGloballyPositioned { menuHostOrigin.value = it.positionInWindow() },
                ) {
                    LiquidGlassDropdownMenu(
                        show = ledgerMenuOpen,
                        backdrop = ledgerBackdrop,
                        fraction = ledgerMenuFraction,
                        onDismiss = { ledgerMenuOpen = false },
                        // 三颗按钮字形必须同尺寸（Action 22dp）
                        panelAlignStart = true,
                        modifier = Modifier
                            .graphicsLayer {
                                // 覆盖式（Start）：控制盒左上角 = 锚点左上角 − 26dp
                                //（玻璃左缘 = 锚左 − 2dp、顶 = 锚顶 − 2dp）——面板从账本圆钮
                                // 位置向右下生长覆盖触发器，收起缩回圆钮与图标衔接。
                                // 锚点用窗口坐标 − 宿主原点（popup 层与页面坐标系可能差状态栏高度）
                                val b = ledgerMenuAnchor.value
                                translationX = b.left - 26.dp.toPx() - menuHostOrigin.value.x
                                translationY = b.top - 26.dp.toPx() - menuHostOrigin.value.y
                            },
                    ) {
                        viewModel.ledgers.forEach { name ->
                            LiquidGlassDropdownMenuItem(
                                text = name,
                                selected = name == ledger,
                                onClick = {
                                    ledgerMenuOpen = false
                                    viewModel.switchLedger(name)
                                },
                            )
                        }
                        LiquidGlassDropdownMenuItem(
                            text = "账本管理…",
                            onClick = {
                                ledgerMenuOpen = false
                                onNavigateLedgerManage()
                            },
                        )
                    }
                }
            }
        }

        // 多选操作栏：与列表同级（根 Box 内）固定贴底，让出悬浮 tab 栏的高度 —— 既不随列表滚动，
        // 也不会和底部导航叠在一起（旧实现放在根 Box 之外，会把内容区挤成空白）。
        // 玻璃采样节点跟着 multiSelectMode 挂卸，与这里的可见窗口同进退：退场动画期间
        // 采样已停，玻璃折射定格在最后一帧，200ms 淡出里肉眼无感。
        AnimatedVisibility(
            visible = multiSelectMode,
            enter = slideInVertically(spring(dampingRatio = 0.8f, stiffness = 480f)) { it } + fadeIn(spring(dampingRatio = 0.8f)),
            exit = slideOutVertically(spring(dampingRatio = 0.8f, stiffness = 480f)) { it } + fadeOut(spring(dampingRatio = 0.8f)),
            modifier = Modifier.align(Alignment.BottomCenter),
        ) {
            BillMultiSelectBar(
                selectedCount = selectedIds.size,
                expenseCents = selectedExpenseCents,
                incomeCents = selectedIncomeCents,
                allSelected = allVisibleSelected,
                canSelectAll = visibleIds.isNotEmpty(),
                onToggleSelectAll = {
                    if (allVisibleSelected) {
                        selectedIds.clear()
                    } else {
                        selectedIds.clear()
                        selectedIds.addAll(visibleIds)
                    }
                },
                onDelete = { bulkDeleteConfirm = true },
                onExport = { bulkExportConfirm = true },
                backdrop = multiSelectGlass.backdrop,
                modifier = Modifier.padding(
                    start = LocalDimens.current.screenPadding,
                    end = LocalDimens.current.screenPadding,
                    bottom = ijiPageBottomPadding(76.dp),
                ),
            )
        }
    }

    // 批量删除：二次确认（写明笔数，并提示余额会回滚）
    IjiDialog(
        show = bulkDeleteConfirm,
        onDismissRequest = { bulkDeleteConfirm = false },
        title = "删除所选账单",
        summary = "将删除 ${selectedIds.size} 笔账单，并同步回滚相关账户余额。此操作无法撤销。",
        confirmText = "确认删除",
        confirmColor = AppleRed,
        onConfirm = {
            bulkDeleteConfirm = false
            viewModel.deleteBillsByIds(selectedIds.toList()) { outcome ->
                exitMultiSelect()
                when (outcome) {
                    is DeleteBillsOutcome.Success -> Unit
                    DeleteBillsOutcome.NoMatch -> snackbar.show(
                        "没有找到可删除的账单",
                        duration = top.yukonga.miuix.kmp.basic.SnackbarDuration.Long,
                    )
                    is DeleteBillsOutcome.Failure -> snackbar.show(
                        outcome.message,
                        duration = top.yukonga.miuix.kmp.basic.SnackbarDuration.Long,
                    )
                }
            }
        },
    ) {
        Text(
            "账户余额会按删除的账单逐笔退回，统计与预算随之刷新。",
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
        )
    }

    // 批量导出：二次确认（写明笔数与去向），确认后才落盘
    IjiDialog(
        show = bulkExportConfirm,
        onDismissRequest = { bulkExportConfirm = false },
        title = "导出所选账单",
        summary = "将 ${selectedIds.size} 笔账单导出为 CSV，保存到系统下载目录。",
        confirmText = "导出",
        onConfirm = {
            bulkExportConfirm = false
            val rows = selectedTxs.sortedBy { it.date }
            val name = "iji_bills_${DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss").format(LocalDateTime.now())}.csv"
            val uri = saveToDownloads(context, name, "text/csv", viewModel.toCsv(rows))
            if (uri == null) {
                snackbar.show("导出失败")
            } else {
                snackbar.show("已导出 ${rows.size} 笔账单，保存在下载/${name}")
            }
        },
    )

    // 高级筛选弹窗（范围 / 类型 / 金额区间 / 日期区间 / 分类）
    AdvancedFilterDialog(
        show = showFilterDialog,
        filter = filter,
        onDismiss = { showFilterDialog = false },
        onApply = {
            filter = it
            // 弹窗里的「重置」只改了草稿，应用后搜索框也要同步清空
            queryText = it.query
            showFilterDialog = false
        },
        // 预览基于全量流水：条件怎么改都能立刻知道会剩几笔
        previewCount = { candidate -> allTx.count { it.matchesFilter(candidate) } },
    )

    // 删除确认弹窗
    IjiDialog(
        show = pendingDelete != null,
        onDismissRequest = { pendingDelete = null },
        title = "删除账单",
        // 原来这里写死成 "确定删除这笔  ¥ 的账单吗？"，金额位置永远是空的：
        // 用户看不到自己要删的是哪一笔（同分类同金额时尤其容易误删）。
        summary = pendingDelete?.let { tx ->
            val name = runCatching { CategoryCatalog.of(tx.categoryId).name }
                .getOrDefault(tx.categoryId)
            "确定删除「$name ${com.iji.app.ui.components.formatSignedMoney(tx.type, tx.amountCents)}」这笔账单吗？删除后余额会同步回滚。"
        } ?: "确定删除这笔账单吗？",
        confirmText = "删除",
        confirmColor = AppleRed,
        onConfirm = {
            pendingDelete?.let { viewModel.deleteTransaction(it) }
            pendingDelete = null
        },
    )

    // 「标注退款」弹窗：不另记一笔，直接把已退金额写在这笔账单上（统计/余额按净额联动）
    val refundTx = refundTarget
    if (refundTx != null) {
        com.iji.app.ui.components.RefundAmountDialog(
            tx = refundTx,
            onDismissRequest = { refundTarget = null },
            onConfirm = { cents ->
                viewModel.setRefundedCents(refundTx, cents)
                refundTarget = null
            },
        )
    }

    // 附件查看器：从列表行缩略图点进来
    val viewing = viewingAttachments
    com.iji.app.ui.components.AttachmentViewerDialog(
        show = viewing != null,
        attachments = viewing?.first?.attachments.orEmpty(),
        startIndex = viewing?.second ?: 0,
        onDismissRequest = { viewingAttachments = null },
    )
}

/**
 * 多选模式下的「长按刷选」手势（挂在列表上，不是每行各挂一份）。
 *
 * 手势冲突处理：
 * - **单击**仍由卡片自己的手势处理（切换选中），这里在长按成立前不做任何消费；
 * - 长按成立前一旦移动超过触摸阈值 → 直接放弃，交还列表纵向滚动，所以多选态照样能滚；
 * - 刷选期间消费事件，避免同时滚动列表或触发卡片点击；
 * - 手指靠近列表上下边缘时自动滚动，方便跨屏连续刷选。
 *
 * @param rowBounds 行 id → 窗口坐标矩形（多选时由每行 `onGloballyPositioned` 写入）
 * @param listCoordinates 列表自身坐标，用于把手指的局部坐标换算到窗口坐标
 */
private suspend fun androidx.compose.ui.input.pointer.PointerInputScope.billPaintGesture(
    multiSelectMode: () -> Boolean,
    rowBounds: Map<Long, Rect>,
    listCoordinates: () -> LayoutCoordinates?,
    listState: androidx.compose.foundation.lazy.LazyListState,
    isSelected: (Long) -> Boolean,
    applySelection: (Long, Boolean) -> Unit,
) {
    val edge = 72.dp.toPx()
    val slop = viewConfiguration.touchSlop
    val longPressTimeout = viewConfiguration.longPressTimeoutMillis

    fun idAt(position: Offset): Long? {
        val coords = listCoordinates() ?: return null
        val windowPosition = coords.localToWindow(position)
        return rowBounds.entries.firstOrNull { it.value.contains(windowPosition) }?.key
    }

    fun paint(position: Offset, select: Boolean) {
        val id = idAt(position) ?: return
        if (select != isSelected(id)) applySelection(id, select)
    }

    awaitEachGesture {
        // 必须先等按下再判断：直接 return 会让 awaitEachGesture 的
        // awaitAllPointersUp() 立刻返回，while 循环空转把主线程打满（实测 ANR）。
        val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
        // 只在已进入多选时接管；"长按进入多选"由卡片自身手势负责
        if (!multiSelectMode()) return@awaitEachGesture
        val downTime = android.os.SystemClock.uptimeMillis()
        var totalX = 0f
        var totalY = 0f
        var painting = false
        var selecting = true

        while (true) {
            val event = awaitPointerEvent(PointerEventPass.Initial)
            val change = event.changes.firstOrNull { it.id == down.id } ?: break

            if (!painting) {
                totalX += change.positionChange().x
                totalY += change.positionChange().y
                val moved = abs(totalX) > slop || abs(totalY) > slop
                val held = android.os.SystemClock.uptimeMillis() - downTime > longPressTimeout
                if (moved && !held) break   // 长按未成立就滑了 → 交还列表滚动
                if (!moved && !held) continue
                // 长按成立：从按下的那一行起刷（原本已选则取消，未选则选中）
                val id = idAt(down.position) ?: break
                painting = true
                selecting = !isSelected(id)
                applySelection(id, selecting)
            }

            change.consume()
            paint(change.position, selecting)

            val info = listState.layoutInfo
            val y = change.position.y
            val topEdge = info.viewportStartOffset + edge
            val bottomEdge = info.viewportEndOffset - edge
            val delta = when {
                y < topEdge -> (y - topEdge) * 0.5f
                y > bottomEdge -> (y - bottomEdge) * 0.5f
                else -> 0f
            }
            if (delta != 0f) {
                // 受限挂起作用域里不能调用 scrollBy（suspend），用同步的 dispatchRawDelta
                listState.dispatchRawDelta(delta.coerceIn(-80f, 80f))
                paint(change.position, selecting)
            }

            if (change.changedToUp()) break
        }
    }
}

@Composable
private fun CircleActionButton(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    desc: String,
    onClick: () -> Unit = {},
) {
    top.yukonga.miuix.kmp.basic.IconButton(
        onClick = onClick,
        modifier = Modifier.minTouchTarget().ijiIconFocusRing(),
    ) {
        // 跟随主题：写死深灰在深色模式下等于隐身
        Icon(icon, contentDescription = desc, tint = MaterialTheme.colorScheme.onBackground, modifier = Modifier.size(20.dp))
    }
}

/** 日头折叠状态：只存「收起」的 key（默认展开），跨进程保留，超上限丢最旧的 */
private object DayCollapseStore {
    private const val KEY = "home.collapsedDays"
    private const val MAX = 200

    fun load(context: Context): List<String> {
        val raw = SettingsRepository.getString(context, KEY)
        if (raw.isBlank()) return emptyList()
        return runCatching {
            val arr = JSONArray(raw)
            List(arr.length()) { arr.optString(it) }
        }.getOrDefault(emptyList())
    }

    fun save(context: Context, keys: Collection<String>) {
        SettingsRepository.setString(context, KEY, JSONArray(keys.toList().takeLast(MAX)).toString())
    }
}

/** 可输入搜索框（标题已上移到固定顶栏）+ 高级筛选入口 + 生效条件摘要 */
@Composable
private fun SearchField(
    query: String,
    onQueryChange: (String) -> Unit,
    onOpenFilter: () -> Unit,
    filterActive: Boolean,
    summary: String,
    onClearFilter: () -> Unit,
    focusRequester: FocusRequester? = null,
) {
    val focusManager = LocalFocusManager.current
    Column(Modifier.padding(horizontal = LocalDimens.current.screenPadding)) {
        Row(
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Box(Modifier.weight(1f), contentAlignment = Alignment.CenterEnd) {
                top.yukonga.miuix.kmp.basic.TextField(
                    query,
                    onQueryChange,
                    Modifier
                        .fillMaxWidth()
                        .then(if (focusRequester != null) Modifier.focusRequester(focusRequester) else Modifier),
                    // 压缩搜索框自身的内边距（默认 16x16 → 12x10），整块不再占那么多纵向空间
                    insideMargin = DpSize(12.dp, 10.dp),
                    // 空态提示可搜索范围，降低学习门槛。useLabelAsPlaceholder=true 时，
                    // 一旦输入 label 状态转为 Placeholder（渲染层跳过绘制），提示自动消失，
                    // 不会像默认的 Floating 那样浮动到上方长期占位。
                    label = "搜索备注、分类、账户或金额",
                    useLabelAsPlaceholder = true,
                )
                // 字段级清空：只清关键词，不动高级筛选（原来只能靠摘要行的「清除」一并清空）
                if (query.isNotEmpty()) {
                    Box(
                        modifier = Modifier
                            .size(40.dp)
                            .clip(CircleShape)
                            .clickable { onQueryChange("") },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            MiuixIcons.Close,
                            contentDescription = "清空搜索",
                            tint = TextSecondary,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                }
            }
            CircleActionButton(
                icon = MiuixIcons.Tune,
                desc = "筛选",
                onClick = {
                    // 先收键盘：否则输入法会把筛选弹窗顶成半屏
                    focusManager.clearFocus()
                    onOpenFilter()
                },
            )
        }
        // 条件生效时常驻一行摘要：不然"列表里怎么少了这么多"没人解释
        if (filterActive && summary.isNotBlank()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(top = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                // 摘要只是"解释"，不该用主色：主色小字在别处都是按钮，这里不可点会误导
                Text(
                    summary,
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
                IjiTextAction(
                    text = "清除",
                    onClick = onClearFilter,
                    color = TextSecondary,
                    compact = true,
                )
            }
        }
    }
}

/** 空态成因：不同成因给不同出口，而不是一句「本月还没有账单」 */
private enum class EmptyKind { NO_BILL_AT_ALL, NO_BILL_THIS_MONTH, FILTERED }

@Composable
private fun BillsEmptyState(
    kind: EmptyKind,
    filterSummary: String,
    onClearFilter: () -> Unit,
    onPrevMonth: () -> Unit,
) {
    val title = when (kind) {
        EmptyKind.NO_BILL_AT_ALL -> "还没有账单"
        EmptyKind.NO_BILL_THIS_MONTH -> "本月还没有账单"
        EmptyKind.FILTERED -> "没有匹配的账单"
    }
    val desc = when (kind) {
        EmptyKind.NO_BILL_AT_ALL -> "记下第一笔，之后每月收支会自动汇总在这里"
        EmptyKind.NO_BILL_THIS_MONTH -> "可以查看上个月"
        EmptyKind.FILTERED -> filterSummary.ifBlank { "当前筛选条件下没有账单" }
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                top = 56.dp,
                start = LocalDimens.current.screenPadding,
                end = LocalDimens.current.screenPadding,
            ),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Icon(
            if (kind == EmptyKind.FILTERED) MiuixIcons.Search else MiuixIcons.ListView,
            contentDescription = null,
            tint = TextSecondary.copy(alpha = 0.5f),
            modifier = Modifier.size(36.dp),
        )
        Spacer(Modifier.height(10.dp))
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            desc,
            style = MaterialTheme.typography.bodySmall,
            color = TextSecondary,
            textAlign = TextAlign.Center,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
        // 「记一笔」由底部全局悬浮按钮承担，空态不再重复放入口；只有「查看上月」
        // 「清除筛选」这两个真实出口才渲染按钮行，否则会留一块没有按钮的空白。
        if (kind != EmptyKind.NO_BILL_AT_ALL) {
            Spacer(Modifier.height(16.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                if (kind == EmptyKind.NO_BILL_THIS_MONTH) {
                    top.yukonga.miuix.kmp.basic.TextButton(
                        text = "查看上月",
                        onClick = onPrevMonth,
                        cornerRadius = Radius.xxl,
                    )
                }
                if (kind == EmptyKind.FILTERED) {
                    top.yukonga.miuix.kmp.basic.Button(
                        onClick = onClearFilter,
                        cornerRadius = Radius.xxl,
                        colors = ijiPrimaryButtonColors(),
                    ) {
                        Text(
                            "清除筛选",
                            color = Color.White,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
        }
    }
}

/** 加载骨架：形状与真实账单行一致，避免首帧闪空态 */
@Composable
private fun BillListSkeleton() {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = LocalDimens.current.screenPadding, vertical = 8.dp)
            .clip(RoundedCornerShape(Radius.sheet))
            .background(MaterialTheme.colorScheme.surface),
    ) {
        repeat(4) { index ->
            if (index > 0) {
                HorizontalDivider(
                    modifier = Modifier.padding(start = 66.dp),
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.outline,
                )
            }
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                SkeletonBar(width = 40.dp, height = 40.dp, circle = true)
                Spacer(Modifier.width(12.dp))
                Column(Modifier.weight(1f)) {
                    SkeletonBar(width = 90.dp, height = 12.dp)
                    Spacer(Modifier.height(6.dp))
                    SkeletonBar(width = 150.dp, height = 10.dp)
                }
                SkeletonBar(width = 56.dp, height = 14.dp)
            }
        }
    }
}

@Composable
private fun SkeletonBar(width: androidx.compose.ui.unit.Dp, height: androidx.compose.ui.unit.Dp, circle: Boolean = false) {
    Box(
        Modifier
            .size(width = width, height = height)
            .clip(if (circle) CircleShape else RoundedCornerShape(Radius.sm))
            // 与「报销」胶囊同口径：底色随主题走，暗色下不再闪出写死的近白亮块
            .background(MaterialTheme.colorScheme.surfaceVariant),
    )
}

/**
 * 月份选择：`2026年10月 < >` + 右侧挂件（首页是「报销」入口）。
 *
 * 整行字重统一为 Medium（原来月份是默认字重、挂件按选中态在 Normal/SemiBold 之间跳，
 * 看着粗细不一）；上下内边距压到 6/2dp，行高整体收紧。
 */
@Composable
private fun MonthSelector(
    month: java.time.YearMonth,
    /** 月开始日：>1 时锚月是口径月，标题显示账期区间（如 11/6 - 12/5）而非「11月」 */
    monthStartDay: Int = MonthStart.DEFAULT,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    /** 月份是否参与过滤；false 时翻月无效，箭头一并淡出 */
    monthRelevant: Boolean = true,
    trailing: @Composable (() -> Unit)? = null,
) {
    val arrowTint = TextSecondary.copy(alpha = if (monthRelevant) 1f else 0.3f)
    val label = if (monthStartDay == MonthStart.DEFAULT) {
        "${month.year}年${month.monthValue}月"
    } else {
        val range = MonthStart.range(month, monthStartDay)
        val s = range.start
        val e = range.endInclusive
        if (s.year == e.year) {
            "${s.year}/${s.monthValue}/${s.dayOfMonth} - ${e.monthValue}/${e.dayOfMonth}"
        } else {
            "${s.year}/${s.monthValue}/${s.dayOfMonth} - ${e.year}/${e.monthValue}/${e.dayOfMonth}"
        }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = 16.dp, end = 16.dp, top = 6.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyLarge,
            fontWeight = FontWeight.Medium,
            color = if (monthRelevant) MaterialTheme.colorScheme.onSurface else TextSecondary,
        )
        Spacer(Modifier.width(8.dp))
        top.yukonga.miuix.kmp.basic.IconButton(
            onClick = { if (monthRelevant) onPrev() },
            modifier = Modifier.minTouchTarget().ijiIconFocusRing(),
        ) {
            Icon(MiuixIcons.ChevronBackward, contentDescription = "上月", tint = arrowTint, modifier = Modifier.size(16.dp))
        }
        Spacer(Modifier.width(6.dp))
        top.yukonga.miuix.kmp.basic.IconButton(
            onClick = { if (monthRelevant) onNext() },
            modifier = Modifier.minTouchTarget().ijiIconFocusRing(),
        ) {
            Icon(MiuixIcons.ChevronForward, contentDescription = "下月", tint = arrowTint, modifier = Modifier.size(16.dp))
        }
        // 挂件推到行尾：与月份、翻页箭头同一行，不另起一行
        Spacer(Modifier.weight(1f))
        trailing?.invoke()
    }
}

/**
 * 月份行右侧的「报销」入口胶囊：数字 = 全局待核销（待处理 / 待确认）笔数，
 * 点按直达应收 / 垫付页。它是导航入口不是筛选开关，因此没有选中态；
 * 有待核销时字染主色（识别优于回忆：不点进去也知道欠着几笔）。
 *
 * 视觉胶囊与热区分离：热区保持 44dp 下限（无障碍），胶囊本体只留一行文字的高度；
 * 底色走 surfaceVariant（暗色取 0xFF2C2C2E），不用写死的近白 AppleTertiaryBackground，
 * 否则暗色下胶囊就是一块刺眼的亮底。
 */
@Composable
private fun ReimburseChip(
    pendingCount: Int,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(Radius.xl)
    Box(
        modifier = Modifier
            // 热区保持 44dp；外层 clip 让点击水波纹呈胶囊形，不越过月份行
            .heightIn(min = 44.dp)
            .clip(shape)
            .clickable(onClick = onClick)
            // 热区与视觉本体之间的透明间隔：只放大点击区，不放大胶囊
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .clip(shape)
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .padding(horizontal = 10.dp, vertical = 4.dp),
        contentAlignment = Alignment.Center,
    ) {
        // Box 的子元素是叠放的，文字和数字必须进 Row 才并排
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "报销",
                style = MaterialTheme.typography.bodySmall,
                color = if (pendingCount > 0) MaterialTheme.colorScheme.primary else TextSecondary,
                fontWeight = FontWeight.Medium,
            )
            if (pendingCount > 0) {
                Spacer(Modifier.width(4.dp))
                Text(
                    "$pendingCount",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.primary,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

/**
 * 首页概览卡。
 *
 * 排版：「本月收支」小标压顶，下面三栏——支出 / 收入 / 预算（右栏贴边）；
 * 收入带 + 号单独成栏，预算未配置时右栏回落「未配置预算」、中部给引导文案；
 * 底行日均 / 今日剩余仅在浏览当前月且有预算时出现。
 */
@Composable
private fun SummaryCard4(
    expenseCents: Long,
    /** 当前月总收入（分），与 [expenseCents] 同口径（已剔除「不计入收支」） */
    incomeCents: Long = 0L,
    budgetCents: Long,
    budgetExpenseCents: Long = expenseCents,
    /** 真实的预算进度（与预算页同一份数据） */
    budgetProgress: BudgetProgress? = null,
    /** 日均预算（分）= 剩余预算 ÷ 剩余天数（含今天）；0 表示不显示底行 */
    dailyBudgetCents: Long = 0L,
    /** 今日剩余可花（分）= 日均预算 − 今日支出；可为负（今日已超） */
    todayRemainingCents: Long? = null,
) {
    val bp = budgetProgress
    val remainingBudget = when {
        bp != null -> bp.remainingCents
        budgetCents > 0L -> budgetCents - budgetExpenseCents
        else -> null
    }
    val percent = bp?.percent
        ?: if (budgetCents > 0L) ((budgetExpenseCents * 100) / budgetCents).toInt() else 0
    val overBudget = bp?.let { it.percent >= 100 }
        ?: (budgetCents > 0L && budgetExpenseCents > budgetCents)
    // 没有真实预算（bp 存在但额度为 0 且未手填）时右栏回落「未配置预算」、中部给引导文案，
    // 不渲染「预算剩余 0.00」这种无意义数值
    val hasBudget = (bp != null && bp.amountCents > 0L) || budgetCents > 0L
    val budgetLabel = when {
        !hasBudget || remainingBudget == null -> "本月预算"
        remainingBudget < 0L -> "已超支"
        else -> "预算剩余"
    }
    val budgetValue = if (!hasBudget || remainingBudget == null) {
        null
    } else {
        formatMoney(kotlin.math.abs(remainingBudget))
    }

    // 大面积卡底走降饱和的 SummaryCardBlueSoft（用户反馈 MiuixPrimary 太艳）；
    // 超支警示仍用 AppleRed，保持警示强度
    val cardColor = if (overBudget) AppleRed else SummaryCardBlueSoft
    val onCardLabel = Color.White.copy(alpha = 0.72f)
    val onCardValue = Color.White
    val progressFill = if (bp?.level == BudgetAlertLevel.NEAR_LIMIT && !overBudget) {
        NearLimitColor
    } else {
        Color.White
    }

    top.yukonga.miuix.kmp.basic.Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = LocalDimens.current.screenPadding, vertical = 8.dp),
        cornerRadius = Radius.sheet,
        colors = top.yukonga.miuix.kmp.basic.CardDefaults.defaultColors(cardColor),
    ) {
        val amountSize = if (LocalDensity.current.fontScale > 1.3f) 14.sp else 18.sp

        Column(Modifier.padding(horizontal = 20.dp, vertical = 16.dp)) {
            Text(
                "本月收支",
                style = MaterialTheme.typography.bodySmall,
                color = onCardLabel,
            )
            Spacer(Modifier.height(10.dp))
            Row(Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f)) {
                    Text(
                        "支出",
                        style = MaterialTheme.typography.bodySmall,
                        color = onCardLabel,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        formatMoney(expenseCents),
                        fontSize = amountSize,
                        fontWeight = FontWeight.Medium,
                        color = onCardValue,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(
                        "收入",
                        style = MaterialTheme.typography.bodySmall,
                        color = onCardLabel,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        // 收入固定带 + 号（含 0）：与支出栏拉开方向感；负数（冲销）由函数翻号
                        formatSignedMoney(TransactionType.INCOME, incomeCents),
                        fontSize = amountSize,
                        fontWeight = FontWeight.Medium,
                        color = onCardValue,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.End) {
                    Text(
                        budgetLabel,
                        style = MaterialTheme.typography.bodySmall,
                        color = onCardLabel,
                    )
                    Spacer(Modifier.height(2.dp))
                    if (budgetValue == null) {
                        Text(
                            "未配置预算",
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.Medium,
                            color = Color.White.copy(alpha = 0.6f),
                            maxLines = 1,
                        )
                    } else {
                        Text(
                            budgetValue,
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Medium,
                            color = onCardValue,
                            maxLines = 1,
                        )
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
            when {
                bp != null && bp.amountCents > 0L -> {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        BudgetProgressBar(
                            progress = bp,
                            modifier = Modifier.weight(1f),
                            height = 6.dp,
                            trackColor = Color.White.copy(alpha = 0.25f),
                            fillColor = progressFill,
                        )
                        Spacer(Modifier.width(10.dp))
                        Text(
                            "${if (overBudget) "超支" else "已用"} $percent%",
                            style = MaterialTheme.typography.bodySmall,
                            color = if (bp.level == BudgetAlertLevel.NEAR_LIMIT && !overBudget) {
                                NearLimitColor
                            } else {
                                Color.White.copy(alpha = 0.85f)
                            },
                            maxLines = 1,
                        )
                    }
                }
                budgetCents > 0L -> {
                    Text(
                        "已用 $percent%",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.85f),
                    )
                }
                else -> {
                    Text(
                        "还没设置本月预算，可在「预算」页设置",
                        style = MaterialTheme.typography.bodySmall,
                        color = Color.White.copy(alpha = 0.85f),
                    )
                }
            }
            if (dailyBudgetCents > 0L) {
                Spacer(Modifier.height(10.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(0.5.dp)
                        .background(Color.White.copy(alpha = 0.25f)),
                )
                Spacer(Modifier.height(8.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top) {
                    Column(Modifier.weight(1f)) {
                        Text(
                            "日均预算",
                            style = MaterialTheme.typography.bodySmall,
                            color = onCardLabel,
                        )
                        Spacer(Modifier.height(2.dp))
                        Text(
                            formatMoney(dailyBudgetCents),
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = FontWeight.Medium,
                            color = onCardValue,
                            maxLines = 1,
                        )
                    }
                    val todayLeft = todayRemainingCents
                    if (todayLeft != null) {
                        Column(horizontalAlignment = Alignment.End) {
                            Text(
                                if (todayLeft < 0L) "今日已超" else "今日剩余",
                                style = MaterialTheme.typography.bodySmall,
                                color = onCardLabel,
                            )
                            Spacer(Modifier.height(2.dp))
                            Text(
                                formatMoney(kotlin.math.abs(todayLeft)),
                                style = MaterialTheme.typography.bodyLarge,
                                fontWeight = FontWeight.Medium,
                                color = onCardValue,
                                maxLines = 1,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 日期头：左日期，右 笔数 + 收入/支出金额 + 箭头（点击折叠/展开；吸顶时靠自身底色遮住下方内容） */
@Composable
private fun DayHeaderV2(day: DaySummary, expanded: Boolean, onToggle: () -> Unit) {
    // 直接用 DaySummary 的聚合值（已按「不计入收支」口径剔除），
    // 否则日头相加≠汇总卡，用户会以为账算错了
    val dayIncome = day.incomeCents
    val dayExpense = day.expenseCents
    // extended 的 ExpandLess/More 是四角括号字形，笔画内缩且偏细，同尺寸下显小；
    val rowStyle = MaterialTheme.typography.bodySmall
    val iconSize = rowStyle.fontSize.value.dp * LocalDensity.current.fontScale
    val chevronRotation by animateFloatAsState(
        targetValue = if (expanded) 90f else 0f,
        animationSpec = spring(stiffness = Spring.StiffnessMedium),
        label = "dayHeaderChevron",
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            // 最小行高 + 上下对称 padding：收起时相邻两个日期头之间不会忽紧忽松
            .heightIn(min = 32.dp)
            // 吸顶后必须有实底：否则下方账单会从日期文字间透出来
            .background(MaterialTheme.colorScheme.background)
            // 折叠只切换显示，不要点击水波纹：整行闪一层灰条比折叠本身更抢眼
            .clickable(
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onClick = onToggle,
            )
            .padding(horizontal = LocalDimens.current.screenPadding, vertical = 6.dp),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val dateStr = "${day.date.monthValue}/${day.date.dayOfMonth}  " +
            when (day.date.dayOfWeek.value) {
                1 -> "星期一"; 2 -> "星期二"; 3 -> "星期三"; 4 -> "星期四"
                5 -> "星期五"; 6 -> "星期六"; else -> "星期日"
            }
        Text(dateStr, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                "${day.transactions.size} 笔",
                style = rowStyle,
                color = TextSecondary.copy(alpha = 0.7f),
            )
            Spacer(Modifier.width(6.dp))
            // 只显示当日实际发生的方向：两个「¥0.00」并列只是噪音
            if (dayIncome > 0L) {
                Text("+${formatMoney(dayIncome)}", style = rowStyle, color = IncomeGreen)
                Spacer(Modifier.width(8.dp))
            }
            if (dayExpense > 0L) {
                Text(
                    "-${formatMoney(dayExpense)}",
                    style = rowStyle,
                    // 全局约定：消费红色
                    color = ExpenseAmount,
                )
                Spacer(Modifier.width(4.dp))
            }
            Icon(
                MiuixIcons.ChevronForward,
                contentDescription = if (expanded) "收起当日账单" else "展开当日账单",
                tint = TextSecondary,
                modifier = Modifier
                    .size(iconSize)
                    .rotate(chevronRotation),
            )
        }
    }
}

private enum class BillSwipeAnchor { Closed, Open }

/**
 * 单条账单卡片：左滑露出右侧胶囊操作区（编辑 / 退款 / 删除），点击空白自动回弹。
 *
 * [onRefund] 为 null 时不渲染「退款」按钮（仅正向支出可标注退款），
 * 此时操作区少一个胶囊 —— 操作区宽度与按钮排布必须用**同一个**数量推导，否则会露不全或露出空白。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun TransactionCard(
    tx: Transaction,
    /**
     * 分组模式：本行被包进「当天一张大卡」里（HomeScreen 列表）。
     * 此时行自身不再画圆角卡片、不带外边距（容器统一负责），行间靠分割线分隔；
     * false = 独立一张卡（日历/账户详情等调用方）。
     */
    grouped: Boolean = false,
    modifier: Modifier = Modifier,
    isSelected: Boolean = false,
    multiSelectMode: Boolean = false,
    openCardId: Long? = null,
    onOpenChange: (Boolean) -> Unit = {},
    onClick: () -> Unit = {},
    /** 侧滑「编辑」胶囊：进详情页并展开编辑面板 */
    onEdit: () -> Unit = onClick,
    onLongClick: () -> Unit = {},
    onDelete: () -> Unit = {},
    onRefund: (() -> Unit)? = null,
    /** 点附件缩略图 → 打开大图查看器（参数是第几张） */
    onOpenAttachments: ((Int) -> Unit)? = null,
    suppressCardClose: MutableState<Boolean>,
) {
    val density = LocalDensity.current
    // 右侧操作区胶囊：编辑 / (退款) / 删除
    // dp 与 px 都从同一组常量推导，避免「滑出宽度」和「按钮实际占宽」对不上
    val actionPillWidth = 56.dp
    val actionPillGap = 7.dp
    val actionCount = if (onRefund != null) 3 else 2
    val actionWidth = with(density) { actionPillWidth.toPx() }
    val actionSpacing = with(density) { actionPillGap.toPx() }
    val maxSwipe = actionWidth * actionCount + actionSpacing * (actionCount - 1)
    val settleSpec = spring<Float>(dampingRatio = 0.9f, stiffness = 260f)
    val swipeState = remember(tx.id) {
        AnchoredDraggableState(
            initialValue = if (openCardId == tx.id) BillSwipeAnchor.Open else BillSwipeAnchor.Closed,
        )
    }
    // 同一状态机负责方向锁、事件消费、边界和松手结算；只有 Closed / Open 两个静止锚点
    SideEffect {
        swipeState.updateAnchors(
            newAnchors = DraggableAnchors {
                BillSwipeAnchor.Closed at 0f
                BillSwipeAnchor.Open at -maxSwipe
            },
            // 退款按钮增减导致宽度变化时保留当前目标，不因几何变化反向跳态
            newTarget = swipeState.targetValue,
        )
    }
    val flingBehavior = AnchoredDraggableDefaults.flingBehavior(
        state = swipeState,
        positionalThreshold = { distance -> distance / 3f },
        animationSpec = settleSpec,
    )
    val animationScope = rememberCoroutineScope()
    fun settleTo(target: BillSwipeAnchor) {
        animationScope.launch { swipeState.animateTo(target, settleSpec) }
    }

    // 外部关闭（滚动、点空白、打开另一张卡）只改变目标；进行中的手势/动画由状态机
    // 从实际偏移接续，不再维护 dragOffset、animating、settleTarget 三套并行状态
    LaunchedEffect(openCardId) {
        val target = if (openCardId == tx.id) BillSwipeAnchor.Open else BillSwipeAnchor.Closed
        if (swipeState.targetValue != target) {
            swipeState.animateTo(target, settleSpec)
        }
    }
    LaunchedEffect(swipeState) {
        snapshotFlow { swipeState.targetValue }.collect { target ->
            onOpenChange(target == BillSwipeAnchor.Open)
        }
    }

    Box(
        modifier = modifier.then(
            if (grouped) {
                Modifier.fillMaxWidth()
            } else {
                Modifier
                    .fillMaxWidth()
                    .padding(horizontal = LocalDimens.current.screenPadding, vertical = 4.dp)
            },
        ),
    ) {
        // 背景操作区（仅右侧）：胶囊按钮 编辑 / (退款) / 删除
        Row(
            modifier = Modifier
                .matchParentSize()
                .padding(vertical = if (grouped) 0.dp else 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Spacer(Modifier.weight(1f))
            ActionPill("编辑", MiuixPrimary, onClick = { suppressCardClose.value = true; onEdit() }, modifier = Modifier.width(actionPillWidth))
            Spacer(Modifier.width(actionPillGap))
            if (onRefund != null) {
                ActionPill("退款", com.iji.app.ui.theme.AppleOrange, onClick = { suppressCardClose.value = true; onRefund() }, modifier = Modifier.width(actionPillWidth))
                Spacer(Modifier.width(actionPillGap))
            }
            // 删除是破坏性操作：用全局约定的语义红，而不是行文字同色的深灰（与普通内容难区分）
            ActionPill("删除", AppleRed, onClick = { suppressCardClose.value = true; onDelete() }, modifier = Modifier.width(actionPillWidth))
        }

        // 前景卡片
        top.yukonga.miuix.kmp.basic.Card(
            modifier = Modifier
                .offset { IntOffset(swipeState.requireOffset().toInt(), 0) }
                // 标准横向手势节点负责方向锁与事件消费，纵向滚动由 LazyColumn 接管；
                // 锚点 0 是右边界，所以关闭态右滑不位移，打开态右滑只用于收回
                .anchoredDraggable(
                    state = swipeState,
                    reverseDirection = false,
                    orientation = Orientation.Horizontal,
                    enabled = !multiSelectMode,
                    flingBehavior = flingBehavior,
                )
                // 点按/长按与横滑共用同一手势仲裁：横滑启动后 detectTapGestures 自动取消
                .pointerInput(tx.id, multiSelectMode) {
                    detectTapGestures(
                        onLongPress = if (multiSelectMode) null else ({ onLongClick() }),
                        onTap = {
                            when {
                                multiSelectMode -> onClick()
                                swipeState.targetValue == BillSwipeAnchor.Open ||
                                    swipeState.currentValue == BillSwipeAnchor.Open -> {
                                    settleTo(BillSwipeAnchor.Closed)
                                }
                                else -> onClick()
                            }
                        },
                    )
                },
            cornerRadius = if (grouped) 0.dp else 24.dp,
            colors = top.yukonga.miuix.kmp.basic.CardDefaults.defaultColors(
                when {
                    // 选中态：主色与底色**不透明**混合。不能用带 alpha 的主色 ——
                    // 行卡片半透明会让背后滑出的操作胶囊透出来（已踩过）
                    isSelected -> androidx.compose.ui.graphics.lerp(
                        MaterialTheme.colorScheme.surface,
                        MiuixPrimary,
                        0.14f,
                    )
                    // 分组模式必须**不透明**且与「当天大卡」同色：操作胶囊画在行的后面，
                    // 靠这张前景卡盖住；设成透明胶囊就会透出来叠在行上（已踩过）
                    grouped -> MaterialTheme.colorScheme.surface
                    else -> MaterialTheme.colorScheme.surface
                }
            ),
        ) {
            TransactionRow(
                tx = tx,
                leadingContent = if (multiSelectMode) {
                    {
                        Box(
                            modifier = Modifier
                                .size(24.dp)
                                .clip(CircleShape)
                                .background(if (isSelected) MiuixPrimary else MaterialTheme.colorScheme.outline),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (isSelected) {
                                Icon(
                                    Icons.Default.Check,
                                    contentDescription = null,
                                    tint = Color.White,
                                    modifier = Modifier.size(16.dp),
                                )
                            }
                        }
                    }
                } else null,
                showAccountUnderAmount = true,
                onOpenAttachments = onOpenAttachments,
            )
        }
    }
}

/**
 * 胶囊形操作按钮（滑出操作区使用）。
 *
 * 不再撑满行高（56 宽 × 全行高 ≈ 一个方块，视觉笨重）：固定 38dp 高、随行垂直居中，
 * 是真正的胶囊比例。按压缩放反馈（0.9 回弹）替代默认涟漪——色块上涟漪发糊，
 * 缩放手感与 app 其余可点元素（悬浮窗 pressableScale / 玻璃按钮）一致。
 */
@Composable
private fun ActionPill(
    text: String,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interactionSource = remember { MutableInteractionSource() }
    val pressed by interactionSource.collectIsPressedAsState()
    val scale by animateFloatAsState(
        targetValue = if (pressed) 0.9f else 1f,
        animationSpec = spring(stiffness = 600f, dampingRatio = Spring.DampingRatioNoBouncy),
        label = "actionPillPress",
    )
    Box(
        modifier = modifier
            .height(ActionPillHeight)
            .graphicsLayer { scaleX = scale; scaleY = scale }
            .clip(RoundedCornerShape(Radius.pill))
            .background(color)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, color = Color.White, fontWeight = FontWeight.Medium, fontSize = 13.sp)
    }
}

/** 操作胶囊的固定高度：窄于行高，让「圈」恢复成胶囊的比例 */
private val ActionPillHeight = 38.dp
