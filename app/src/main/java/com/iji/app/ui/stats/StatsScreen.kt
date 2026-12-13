package com.iji.app.ui.stats

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.Crossfade
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import com.iji.app.CategoryStat
import com.iji.app.MainViewModel
import com.iji.app.data.model.MonthStart
import com.iji.app.data.model.WeekStart
import com.iji.app.data.repository.CategoryCatalog
import com.iji.app.data.repository.SettingsRepository
import com.iji.app.ui.components.ContentState
import com.iji.app.ui.components.IjiSegmentedArrival
import com.iji.app.ui.components.IjiSegmentedRow
import com.iji.app.ui.components.IjiTopBar
import com.iji.app.ui.components.IjiTextAction
import com.iji.app.ui.components.StateView
import com.iji.app.ui.components.CategoryIconImage
import com.iji.app.ui.components.formatMoney
import com.iji.app.ui.components.ijiIconFocusRing
import com.iji.app.ui.components.ijiTopBarContentPadding
import com.iji.app.ui.components.ijiPageBottomPadding
import com.iji.app.ui.components.ijiTopBarRecordHeight
import com.iji.app.ui.components.topbar.LiquidTopBarButton
import com.iji.app.ui.components.topbar.rememberTopBarScrollBehavior
import com.iji.app.ui.components.topbar.topBarContentInset
import com.iji.app.ui.theme.AppleRed
import com.iji.app.ui.theme.ExpenseAmount
import com.iji.app.ui.theme.IjiIconSize
import com.iji.app.ui.theme.IjiTheme
import com.iji.app.ui.theme.IncomeGreen
import com.iji.app.ui.theme.MiuixPrimary
import com.iji.app.ui.theme.Radius
import com.iji.app.ui.theme.TextSecondary
import com.iji.app.ui.theme.minTouchTarget
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.IconButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ChevronBackward
import top.yukonga.miuix.kmp.icon.extended.ChevronForward
import top.yukonga.miuix.kmp.icon.extended.Reset
import java.time.LocalDate
import java.time.Year
import java.time.YearMonth
import java.time.temporal.ChronoUnit
import java.time.temporal.IsoFields
import kotlin.math.abs
import kotlin.math.atan2
import kotlin.math.hypot
import kotlin.math.roundToInt
import com.iji.app.ui.util.sharedMainViewModel

/** 图例最多展示的分类数，其余合并为「其他 N 类」 */
private const val LEGEND_TOP = 4

/** 对比条两侧的最小可见宽度（比例），避免 0.2% 被画成 0 */
private const val MIN_BAR_FRACTION = 0.03f

/** 常驻控制条区加高的糊带：盖住「大标题展开量 + 控制条」整段，从其下穿过的内容不裸露 */
private val ControlBarBlurBandExtra = 96.dp

/**
 * 统计页：时间控制（维度 + 日期导航）+ 收支概览 + 分类构成 + 收支趋势。
 *
 * 口径约定：
 * - 「当期」= 周 / 月 / 年维度下的同一时间段，收支概览与分类构成共用；
 * - 「趋势」与「当期」共用顶部时间选择器（维度 + 日期导航），趋势卡内无独立范围选择。
 *
 * 图表类型按数据语义固定：构成用环形、趋势用柱状图（支出 / 收入单系列切换）。
 */
@Composable
fun StatsScreen(
    onNavigateMine: () -> Unit = {},
    /** 下钻：分类 + 当期区间 → 该分类的账单列表 */
    onNavigateCategory: (categoryId: String, start: LocalDate, end: LocalDate) -> Unit = { _, _, _ -> },
    app: MainViewModel = sharedMainViewModel(),
    viewModel: StatsViewModel = viewModel(
        factory = object : ViewModelProvider.Factory {
            @Suppress("UNCHECKED_CAST")
            override fun <T : ViewModel> create(modelClass: Class<T>): T = StatsViewModel(app) as T
        },
    ),
) {
    val period by viewModel.periodStats.collectAsStateWithLifecycle()
    val trend by viewModel.trend.collectAsStateWithLifecycle()
    val dimension by viewModel.dimension.collectAsStateWithLifecycle()
    val week by viewModel.selectedWeek.collectAsStateWithLifecycle()
    val month by viewModel.selectedMonth.collectAsStateWithLifecycle()
    val year by viewModel.selectedYear.collectAsStateWithLifecycle()
    // 周/月起点：从本页跳偏好页改设置后返回会重组，LaunchedEffect 重推即生效
    val weekStart = SettingsRepository.getWeekStartDay(LocalContext.current)
    val monthStart = SettingsRepository.getMonthStartDay(LocalContext.current)
    LaunchedEffect(weekStart) { viewModel.setWeekStartDay(weekStart) }
    LaunchedEffect(monthStart) { viewModel.setMonthStartDay(monthStart) }
    // 平板 / 横屏（≥600dp）用双列，窄屏单列
    val isWide = LocalConfiguration.current.screenWidthDp >= 600

    // AI 小结：只有用户点了才联网（详见 AiSummaryDialog 的三条边界）
    var showAiSummary by remember { mutableStateOf(false) }

    // ── 固定顶栏（浮层）──
    val listState = rememberLazyListState()
    val topBarSurface = MaterialTheme.colorScheme.background
    val topBarBackdrop = rememberLayerBackdrop { drawRect(topBarSurface); drawContent() }
    // 顶栏采样层节流：滚动中才重录，静止不录、不重跑顶栏模糊 shader
    val topBarRecordGate = remember { com.iji.app.ui.effects.glass.BackdropRecordGate() }
    val topBarMustRecord = remember(listState) { { topBarRecordGate.shouldRecord(listState.isScrollInProgress) } }
    val listScrolled by remember {
        derivedStateOf {
            listState.firstVisibleItemIndex > 0 || listState.firstVisibleItemScrollOffset > 0
        }
    }
    val scrollBehavior = rememberTopBarScrollBehavior()

    // 时间控制条实测高度：列表顶部按它让位，首卡不钻进常驻控制条下面
    val density = LocalDensity.current
    var controlBlockHeight by remember { mutableStateOf(0.dp) }

    // 分段玻璃进度：与顶栏玻璃按钮同源（onAlphaChanged 弹簧值），上滑固定后点亮
    var controlGlassAlpha by remember { mutableFloatStateOf(0f) }

    // 是否停在本期：决定顶栏「回到本期」显隐
    val isCurrentPeriod = remember(dimension, week, month, year, weekStart, monthStart) {
        when (dimension) {
            StatsDimension.WEEK -> WeekStart.startOf(week, weekStart) ==
                WeekStart.startOf(LocalDate.now(), weekStart)
            StatsDimension.MONTH -> month == MonthStart.anchorOf(LocalDate.now(), monthStart)
            StatsDimension.YEAR -> year == Year.now()
        }
    }
    val periodTitle = when (dimension) {
        // 跨年周用 ISO 周所属年，避免出现「2027年第1周」落在 12 月的错位；
        // 非周一起点没有对应周号，标题直接给日期区间
        StatsDimension.WEEK ->
            if (weekStart == WeekStart.MONDAY) {
                "${week.get(IsoFields.WEEK_BASED_YEAR)}年第${
                    week.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR)
                }周"
            } else {
                val start = WeekStart.startOf(week, weekStart)
                val end = start.plusDays(6)
                "${start.year}/${start.monthValue}/${start.dayOfMonth} – ${end.monthValue}/${end.dayOfMonth}"
            }
        // 口径月标题给账期区间（与首页月份行同口径），自然月保持「2026年11月」
        StatsDimension.MONTH -> {
            if (monthStart == MonthStart.DEFAULT) {
                "${month.year}年${month.monthValue}月"
            } else {
                val r = MonthStart.range(month, monthStart)
                val s = r.start
                val e = r.endInclusive
                if (s.year == e.year) {
                    "${s.year}/${s.monthValue}/${s.dayOfMonth} – ${e.monthValue}/${e.dayOfMonth}"
                } else {
                    "${s.year}/${s.monthValue}/${s.dayOfMonth} – ${e.year}/${e.monthValue}/${e.dayOfMonth}"
                }
            }
        }
        StatsDimension.YEAR -> "${year.value}年"
    }
    // 周维度的起止日期信息量最大；月/年标题本身已说明范围，不重复
    val rangeText = period.range
        ?.takeIf { dimension == StatsDimension.WEEK && weekStart == WeekStart.MONDAY }
        ?.let { "${it.start.monthValue}/${it.start.dayOfMonth} – ${it.end.monthValue}/${it.end.dayOfMonth}" }
        .orEmpty()

    Box(modifier = Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background)
                .padding(horizontal = 16.dp)
                .topBarContentInset(scrollBehavior)
                .nestedScroll(scrollBehavior.nestedScrollConnection)
                .then(
                    if (listScrolled) {
                        Modifier.layerBackdrop(topBarBackdrop, recordKey = Unit, mustRecord = topBarMustRecord, recordHeight = ijiTopBarRecordHeight(ControlBarBlurBandExtra))
                    } else {
                        Modifier
                    },
                ),
            // 顶部让位 = 顶栏 + 常驻控制条实测高度 + 卡片间距；底部留出悬浮 tab 栏的高度，
            // 最后一张卡（趋势图 X 轴标签）不会被压在栏下
            contentPadding = PaddingValues(
                top = ijiTopBarContentPadding() + controlBlockHeight + 12.dp,
                bottom = ijiPageBottomPadding(96.dp),
            ),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            // 概览 / 分类 / 趋势随维度切换做「到达动画」：period/trend 由 viewModel 按
            // dimension 派生，切段瞬间旧数据已不在，旧内容即逝、新内容按方向滑入淡入
            item(key = "stats-cards") {
                IjiSegmentedArrival(
                    options = StatsDimension.entries.toList(),
                    selected = dimension,
                ) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        if (isWide) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.Top,
                            ) {
                                Box(Modifier.weight(1f)) {
                                    OverviewCard(period) { showAiSummary = true }
                                }
                                Box(Modifier.weight(1f)) {
                                    CategoryCardBlock(period, onNavigateCategory)
                                }
                            }
                        } else {
                            OverviewCard(period) { showAiSummary = true }
                            CategoryCardBlock(period, onNavigateCategory)
                        }
                        TrendCard(viewModel, trend)
                    }
                }
            }
        }

        IjiTopBar(
            backdrop = topBarBackdrop,
            scrollBehavior = scrollBehavior,
            blurBandExtra = ControlBarBlurBandExtra,
            onAlphaChanged = { alpha, _ -> controlGlassAlpha = alpha },
            onMineClick = onNavigateMine,
            title = "统计",
            endAction = { backdropAlpha, shadowAlpha ->
                // 翻离本期才出现（本期不占位），账单页「返回本月」同款圆钮
                if (!isCurrentPeriod) {
                    LiquidTopBarButton(
                        icon = MiuixIcons.Reset,
                        contentDescription = "回到本期",
                        iconSize = IjiIconSize.Action,
                        onClick = { viewModel.backToCurrentPeriod() },
                        backdrop = topBarBackdrop,
                        backdropAlpha = backdropAlpha,
                        shadowAlpha = shadowAlpha,
                    )
                }
            },
        )

        // 时间控制条常驻顶栏下（参照 Nexio 开发进度页固定层）：随大标题让位收放、滚动全程不消失，
        // 穿过其下方的内容由加高的模糊带糊底
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = ijiTopBarContentPadding())
                .topBarContentInset(scrollBehavior)
                .padding(horizontal = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            TimeControlBar(
                modifier = Modifier
                    .onSizeChanged { controlBlockHeight = with(density) { it.height.toDp() } }
                    .padding(top = 8.dp)
                    .widthIn(max = if (isWide) 760.dp else 560.dp),
                compact = isWide,
                dimension = dimension,
                periodTitle = periodTitle,
                rangeText = rangeText,
                onPrev = {
                    when (dimension) {
                        StatsDimension.WEEK -> viewModel.prevWeek()
                        StatsDimension.MONTH -> viewModel.prevMonth()
                        StatsDimension.YEAR -> viewModel.prevYear()
                    }
                },
                onNext = {
                    when (dimension) {
                        StatsDimension.WEEK -> viewModel.nextWeek()
                        StatsDimension.MONTH -> viewModel.nextMonth()
                        StatsDimension.YEAR -> viewModel.nextYear()
                    }
                },
                onSelectDimension = viewModel::setDimension,
                backdrop = topBarBackdrop,
                glassAlpha = controlGlassAlpha,
            )
        }
    }

    // AI 小结的预算参照：monthBudgetProgress 永远指向**当前口径月**的总预算，
    // 只有「月维度 + 浏览的就是这个月」时口径才对得上；浏览历史月份或周 / 年维度不带。
    val budgetProgress by app.monthBudgetProgress.collectAsStateWithLifecycle()
    val summaryBudget = if (
        dimension == StatsDimension.MONTH && month == MonthStart.anchorOf(LocalDate.now(), monthStart)
    ) {
        budgetProgress?.let { it.amountCents to it.spentCents }
    } else {
        null
    }

    AiSummaryDialog(
        show = showAiSummary,
        dimensionLabel = dimension.label,
        periodTitle = periodTitle,
        period = period,
        budgetCents = summaryBudget?.first,
        budgetSpentCents = summaryBudget?.second,
        onDismiss = { showAiSummary = false },
    )
}

/**
 * 时间控制条：维度分段（周 / 月 / 年）在上，日期导航（‹ 2026年10月 ›）在下；回到本期在顶栏。
 *
 * 维度切换与日期导航放在一起，避免「顶栏改维度、列表里改日期」两处操作互相看不见；
 * 维度切换会真正改变下方账本的口径（见 [StatsViewModel.periodStats]）。
 */
@Composable
private fun TimeControlBar(
    modifier: Modifier = Modifier,
    dimension: StatsDimension,
    periodTitle: String,
    rangeText: String,
    onPrev: () -> Unit,
    onNext: () -> Unit,
    onSelectDimension: (StatsDimension) -> Unit,
    /** 宽屏单行：兼顾横屏（高度只有 360dp）与平板，避免两行控制条吃掉首屏 */
    compact: Boolean = false,
    /** 非空时「周/月/年」分段随 [glassAlpha] 点亮液态玻璃（采样其后方滚动内容） */
    backdrop: Backdrop? = null,
    glassAlpha: Float = 0f,
) {
    if (compact) {
        Row(
            modifier = modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            NavArrow(isBack = true, onClick = onPrev)
            Text(periodTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
            NavArrow(isBack = false, onClick = onNext)
            if (rangeText.isNotEmpty()) {
                Spacer(Modifier.width(6.dp))
                Text(rangeText, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
            Spacer(Modifier.weight(1f))
            DimensionSelector(dimension, onSelectDimension, Modifier.width(240.dp), backdrop, glassAlpha)
        }
        return
    }
    Column(modifier.fillMaxWidth()) {
        DimensionSelector(dimension, onSelectDimension, Modifier.fillMaxWidth(), backdrop, glassAlpha)
        // 上间隙 ≥ 下间隙：大字贴分段会头重脚轻
        Spacer(Modifier.height(8.dp))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            NavArrow(isBack = true, onClick = onPrev)
            Column(
                modifier = Modifier.weight(1f),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Text(periodTitle, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Medium)
                if (rangeText.isNotEmpty()) {
                    Text(rangeText, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                }
            }
            NavArrow(isBack = false, onClick = onNext)
        }
    }
}

@Composable
private fun NavArrow(isBack: Boolean, onClick: () -> Unit) {
    IconButton(
        onClick = onClick,
        modifier = Modifier.minTouchTarget().ijiIconFocusRing(),
    ) {
        Icon(
            if (isBack) MiuixIcons.ChevronBackward else MiuixIcons.ChevronForward,
            contentDescription = if (isBack) "上一期" else "下一期",
            tint = TextSecondary,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun DimensionSelector(
    dimension: StatsDimension,
    onSelect: (StatsDimension) -> Unit,
    modifier: Modifier = Modifier,
    backdrop: Backdrop? = null,
    glassAlpha: Float = 0f,
) {
    IjiSegmentedRow(
        options = StatsDimension.entries.toList(),
        selected = dimension,
        onSelect = onSelect,
        modifier = modifier,
        backdrop = backdrop,
        glassAlpha = glassAlpha,
        label = { it.label },
    )
}

/**
 * 收支概览：支出为主指标（最大字号）+ 环比，收入 / 结余为次级，底部 100% 堆叠对比条。
 *
 * 结余不再靠「绿 / 蓝」切换暗示正负（蓝在本页已代表支出），改用中性色 + 「结余 / 超支」文案。
 */
@Composable
private fun OverviewCard(period: PeriodStats, onAiSummary: () -> Unit) {
    val balance = period.incomeCents - period.expenseCents
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = Radius.sheet,
        colors = CardDefaults.defaultColors(MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "收支概览",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                )
                if (period.billCount > 0) {
                    // 明确是「收支笔数」：转账不计入，避免与列表总条数对不上
                    Text(
                        "${period.billCount} 笔收支",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        modifier = Modifier.padding(end = 8.dp),
                    )
                }
                // AI 小结入口：放在概览卡标题行，和「本期」这个概念挨着，不额外占一屏高度
                IjiTextAction(text = "AI 小结", compact = true, onClick = onAiSummary)
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Column(Modifier.weight(1f)) {
                    Text("支出", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Spacer(Modifier.height(2.dp))
                    // 主数字跟随区间做短促的「上滑淡入」，切换周/月/年时不至于硬跳
                    AnimatedContent(
                        targetState = period.expenseCents,
                        transitionSpec = {
                            (slideInVertically { it / 3 } + fadeIn(tween(180))) togetherWith
                                (slideOutVertically { -it / 3 } + fadeOut(tween(120)))
                        },
                        label = "expenseAmount",
                    ) { value ->
                        Text(
                            formatMoney(value),
                            style = MaterialTheme.typography.headlineSmall,
                            fontWeight = FontWeight.Medium,
                            // 全局约定：消费红色
                            color = ExpenseAmount,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
                MomentumChip(current = period.expenseCents, previous = period.prevExpenseCents)
            }
            Spacer(Modifier.height(14.dp))
            Row(Modifier.fillMaxWidth()) {
                SubMetric(
                    label = "收入",
                    value = formatMoney(period.incomeCents),
                    color = IncomeGreen,
                    modifier = Modifier.weight(1f),
                )
                SubMetric(
                    label = if (balance < 0) "超支" else "结余",
                    value = formatMoney(abs(balance)),
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
            }
            if (period.billCount > 0) {
                Spacer(Modifier.height(16.dp))
                RatioBar(expenseCents = period.expenseCents, incomeCents = period.incomeCents)
            }
            if (period.expenseCount > 0) {
                Spacer(Modifier.height(14.dp))
                HorizontalDivider(
                    thickness = 0.5.dp,
                    color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
                )
                Spacer(Modifier.height(12.dp))
                InsightRow(period)
            }
        }
    }
}

/**
 * 洞察行（不单独开卡，避免首屏多一层卡片、也避免双列布局时高度失衡）。
 *
 * 只放"这段时间的钱怎么花的"：最大分类 / 日均 / 笔均。
 * **刻意不做超支预警**：预算相关提醒已在预算功能里承担，重复展示会让两处口径互相打脸。
 */
@Composable
private fun InsightRow(period: PeriodStats) {
    val days = period.range
        ?.let { ChronoUnit.DAYS.between(it.start, it.end) + 1 }
        ?.coerceAtLeast(1L)
        ?: 1L
    val dailyAverage = period.expenseCents / days
    val perBill = if (period.expenseCount > 0) period.expenseCents / period.expenseCount else 0L
    val top = period.byCategory.firstOrNull()

    Row(Modifier.fillMaxWidth()) {
        InsightItem(
            label = "最大分类",
            value = top?.let { "${CategoryCatalog.of(it.categoryId).name} ${formatMoney(it.totalCents)}" } ?: "—",
            modifier = Modifier.weight(1f),
        )
        InsightDivider()
        InsightItem(
            label = "日均支出",
            value = formatMoney(dailyAverage),
            modifier = Modifier.weight(1f),
        )
        InsightDivider()
        InsightItem(
            label = "笔均支出",
            value = formatMoney(perBill),
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun InsightItem(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        Spacer(Modifier.height(2.dp))
        Text(
            value,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

@Composable
private fun InsightDivider() {
    Box(
        Modifier
            .padding(horizontal = 8.dp)
            .width(0.5.dp)
            .height(26.dp)
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)),
    )
}

/** 环比 chip：支出变多用警示色、变少用收入色；持平用中性色 */
@Composable
private fun MomentumChip(current: Long, previous: Long) {
    if (previous <= 0L) {
        // 上期没有支出：给出中性说明而不是让 chip 凭空消失（否则像是漏算了）
        if (current > 0L) {
            Text(
                "上期无支出",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                modifier = Modifier
                    .clip(RoundedCornerShape(Radius.xxl))
                    .background(TextSecondary.copy(alpha = 0.10f))
                    .padding(horizontal = 10.dp, vertical = 5.dp),
            )
        }
        return
    }
    val percent = ((current - previous) * 100.0 / previous).roundToInt()
    // 同时给金额差：只有「↑12%」时，用户还得自己回算多花了多少钱
    val delta = compactMoney(abs(current - previous))
    val (text, color) = when {
        percent > 0 -> "较上期 ↑$percent% · +$delta" to AppleRed
        percent < 0 -> "较上期 ↓${-percent}% · -$delta" to IncomeGreen
        else -> "与上期持平" to TextSecondary
    }
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = color,
        fontWeight = FontWeight.Medium,
        modifier = Modifier
            .clip(RoundedCornerShape(Radius.xxl))
            .background(color.copy(alpha = 0.10f))
            .padding(horizontal = 10.dp, vertical = 5.dp),
    )
}

@Composable
private fun SubMetric(
    label: String,
    value: String,
    color: Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier) {
        Text(label, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
        Spacer(Modifier.height(2.dp))
        Text(
            value,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium,
            color = color,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/**
 * 100% 堆叠对比条：支出 + 收入 = 整条，条下直接给百分比。
 *
 * 旧实现用 `coerceIn(0.01f, 1f)` 给两侧各自兜底，双方都兜底后总权重 > 1，
 * 比例反而失真；这里只对**有值的一侧**兜最小可见宽度，且百分比文字才是准确值。
 */
@Composable
private fun RatioBar(expenseCents: Long, incomeCents: Long) {
    val expenseMagnitude = abs(expenseCents)
    val incomeMagnitude = abs(incomeCents)
    val total = (expenseMagnitude + incomeMagnitude).toDouble()
    val expenseFraction = if (total > 0.0) expenseMagnitude / total else 0.0

    Box(
        Modifier
            .fillMaxWidth()
            .height(12.dp)
            .clip(RoundedCornerShape(Radius.dot))
            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
    ) {
        Row(Modifier.fillMaxSize()) {
            if (expenseMagnitude > 0L) {
                Box(
                    Modifier
                        .weight(expenseFraction.toFloat().coerceIn(MIN_BAR_FRACTION, 1f))
                        .fillMaxHeight()
                        .background(MiuixPrimary),
                )
            }
            if (incomeMagnitude > 0L) {
                Box(
                    Modifier
                        .weight((1f - expenseFraction.toFloat()).coerceIn(MIN_BAR_FRACTION, 1f))
                        .fillMaxHeight()
                        .background(IncomeGreen),
                )
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(
            if (total > 0.0) "支出 ${(expenseFraction * 100).roundToInt()}%" else "支出 —",
            style = MaterialTheme.typography.bodySmall,
            color = MiuixPrimary,
        )
        Text(
            if (total > 0.0) "收入 ${((1 - expenseFraction) * 100).roundToInt()}%" else "收入 —",
            style = MaterialTheme.typography.bodySmall,
            color = IncomeGreen,
        )
    }
}

/** 分类卡的数据接线（单列 / 双列共用同一份参数，避免两处各写一遍） */
@Composable
private fun CategoryCardBlock(
    period: PeriodStats,
    onNavigateCategory: (String, LocalDate, LocalDate) -> Unit,
) {
    CategoryCard(
        byCategory = period.byCategory,
        byParentCategory = period.byParentCategory,
        categoryTotalCents = period.categoryExpenseCents,
        onSelectCategory = { categoryId ->
            // 区间可能尚未就绪（首帧），此时不响应下钻
            period.range?.let { onNavigateCategory(categoryId, it.start, it.end) }
        },
    )
}

/**
 * 分类构成：环形 + Top 4 图例（其余合并为其他），按需展开完整排行。
 *
 * 「占比」与「排行」原本是两张卡、同一份数据讲两遍；合并后默认只占用一屏内的空间，
 * 需要明细时再展开。
 */
@Composable
private fun CategoryCard(
    byCategory: List<CategoryStat>,
    byParentCategory: List<CategoryStat> = emptyList(),
    categoryTotalCents: Long,
    onSelectCategory: (String) -> Unit,
) {
    var expanded by rememberSaveable { mutableStateOf(false) }
    // 环形/图例共用的选中态：点扇区或点图例都走这里，两处高亮天然同步
    var selectedId by rememberSaveable { mutableStateOf<String?>(null) }
    // 分组口径：账单记的是二级分类（早餐/外卖）时，切换后才是「餐饮一共花了多少」
    var groupByParent by rememberSaveable { mutableStateOf(false) }
    // 两种口径结果一致时（所有账单都记在一级分类）不显示切换，避免多一个无效开关
    val canRegroup = byParentCategory.isNotEmpty() && byParentCategory.size != byCategory.size
    val stats = if (groupByParent && canRegroup) byParentCategory else byCategory
    val collapsible = stats.size > LEGEND_TOP
    // 分类被区间筛掉后自动失效（不回写状态，切回来仍能保持选中）
    val effectiveSelectedId = selectedId?.takeIf { id -> stats.any { it.categoryId == id } }
    val toggleSelect: (String) -> Unit = { id -> selectedId = if (selectedId == id) null else id }

    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = Radius.sheet,
        colors = CardDefaults.defaultColors(MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "分类构成",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                )
                if (canRegroup) {
                    IjiTextAction(
                        text = if (groupByParent) "看细分" else "看一级",
                        onClick = {
                            groupByParent = !groupByParent
                            // 口径变了，之前的选中 id 可能不在新列表里，直接清掉更直观
                            selectedId = null
                        },
                        compact = true,
                    )
                    Spacer(Modifier.width(4.dp))
                }
                if (collapsible) {
                    IjiTextAction(
                        text = if (expanded) "收起" else "全部 ${stats.size} 类",
                        onClick = { expanded = !expanded },
                        compact = true,
                    )
                }
            }
            Spacer(Modifier.height(14.dp))
            if (stats.isEmpty()) {
                StateView(state = ContentState.Empty("本期暂无支出"))
            } else {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .semantics {
                            contentDescription = "分类构成图，共 ${stats.size} 类，" +
                                "总支出 ${formatMoney(categoryTotalCents)}，" +
                                "最大支出为 ${CategoryCatalog.of(stats.first().categoryId).name}；" +
                                "点击扇区或图例可查看单个分类占比"
                        },
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    // 用 BoxWithConstraints 取半栏实际宽度再封顶：weight 会给死宽度，
                    // widthIn(max) 直接被忽略，平板/横屏上环会无限放大
                    BoxWithConstraints(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        val diameter = minOf(maxWidth, 180.dp)
                        DonutChart(
                            stats = stats,
                            totalExpenseCents = categoryTotalCents,
                            selectedId = effectiveSelectedId,
                            onSelect = toggleSelect,
                            modifier = Modifier.size(diameter),
                        )
                    }
                    Spacer(Modifier.width(16.dp))
                    CategoryLegend(
                        stats = stats,
                        selectedId = effectiveSelectedId,
                        onToggle = toggleSelect,
                        modifier = Modifier.weight(1f),
                    )
                }
                AnimatedVisibility(
                    visible = expanded,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    Column {
                        Spacer(Modifier.height(16.dp))
                        HorizontalDivider(
                            thickness = 0.5.dp,
                            color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
                        )
                        Spacer(Modifier.height(14.dp))
                        CategoryDetailList(stats, onSelectCategory)
                    }
                }
            }
        }
    }
}

/** 分类图例：Top 4 + 「其他 N 类」，可点选（与环形扇区共用选中态） */
@Composable
private fun CategoryLegend(
    stats: List<CategoryStat>,
    selectedId: String?,
    onToggle: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val total = stats.sumOf { it.totalCents }.coerceAtLeast(1L)
    val top = stats.take(LEGEND_TOP)
    val rest = stats.drop(LEGEND_TOP)

    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(6.dp)) {
        top.forEach { stat ->
            LegendRow(
                name = CategoryCatalog.of(stat.categoryId).name,
                percent = percentOf(stat.totalCents, total),
                color = Color(CategoryCatalog.of(stat.categoryId).color),
                selected = stat.categoryId == selectedId,
                onClick = { onToggle(stat.categoryId) },
            )
        }
        if (rest.isNotEmpty()) {
            LegendRow(
                name = "其他 ${rest.size} 类",
                percent = percentOf(rest.sumOf { it.totalCents }, total),
                color = TextSecondary.copy(alpha = 0.6f),
            )
        }
    }
}

@Composable
private fun LegendRow(
    name: String,
    percent: Long,
    color: Color,
    selected: Boolean = false,
    onClick: (() -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.xxl))
            .background(if (selected) color.copy(alpha = 0.12f) else Color.Transparent)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(horizontal = 4.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            Modifier
                .size(10.dp)
                .clip(CircleShape)
                .background(color),
        )
        Spacer(Modifier.width(8.dp))
        Text(
            name,
            style = MaterialTheme.typography.bodySmall,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text(
            "$percent%",
            style = MaterialTheme.typography.bodySmall,
            color = if (selected) color else TextSecondary,
            fontWeight = FontWeight.Medium,
        )
    }
}

/**
 * 环形图（构成语义固定用环形）。
 *
 * 弧长按绝对值归一：退款/红字会让某分类合计为负，用带符号的合计当分母会算出负角度；
 * 中心文字仍展示真实合计。
 */
@Composable
private fun DonutChart(
    stats: List<CategoryStat>,
    totalExpenseCents: Long,
    selectedId: String?,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    // 分类已按「净额 > 0」过滤，这里再兜一次 0，避免脏数据画出负角度
    val magnitudes = stats.map { it.totalCents.coerceAtLeast(0L) }
    val total = magnitudes.sum().coerceAtLeast(1L)
    val colors = stats.map { Color(CategoryCatalog.of(it.categoryId).color) }
    val selectedIndex = stats.indexOfFirst { it.categoryId == selectedId }

    Box(modifier, contentAlignment = Alignment.Center) {
        Canvas(
            Modifier
                .fillMaxSize()
                // 命中测试：把点击位置换算成"从 12 点顺时针的角度"，再落到对应扇区
                .pointerInput(stats, magnitudes, total, selectedId) {
                    detectTapGestures { offset ->
                        val radius = minOf(size.width, size.height) / 2f
                        val strokePx = 20.dp.toPx()
                        val dx = offset.x - size.width / 2f
                        val dy = offset.y - size.height / 2f
                        val distance = hypot(dx, dy)
                        // 环带之外（中心文字 / 图外空白）视为「取消选中」
                        if (distance < radius - strokePx * 1.8f || distance > radius + 6.dp.toPx()) {
                            selectedId?.let(onSelect)
                            return@detectTapGestures
                        }
                        val degrees = (Math.toDegrees(atan2(dy, dx).toDouble()).toFloat() + 360f) % 360f
                        val fromTop = (degrees - 270f + 360f) % 360f
                        var accumulated = 0f
                        magnitudes.forEachIndexed { index, magnitude ->
                            val sweep = magnitude.toFloat() / total * 360f
                            if (fromTop >= accumulated && fromTop < accumulated + sweep) {
                                onSelect(stats[index].categoryId)
                                return@detectTapGestures
                            }
                            accumulated += sweep
                        }
                    }
                },
        ) {
            val stroke = 20.dp.toPx()
            val inset = stroke / 2
            val arcSize = Size(this.size.width - stroke, this.size.height - stroke)
            val topLeft = Offset(inset, inset)
            var start = -90f
            magnitudes.forEachIndexed { index, magnitude ->
                val sweep = magnitude.toFloat() / total * 360f
                val gap = if (sweep > 3f) 2f else 0f
                val isSelected = index == selectedIndex
                drawArc(
                    // 有选中项时其余扇区淡化，靠明度而非只靠"多一圈描边"来区分
                    color = if (selectedIndex >= 0 && !isSelected) {
                        colors[index].copy(alpha = 0.28f)
                    } else {
                        colors[index]
                    },
                    startAngle = start,
                    sweepAngle = (sweep - gap).coerceAtLeast(0.6f),
                    useCenter = false,
                    topLeft = topLeft,
                    size = arcSize,
                    style = Stroke(
                        width = if (isSelected) stroke + 4.dp.toPx() else stroke,
                        cap = StrokeCap.Butt,
                    ),
                )
                start += sweep
            }
        }
        // 中心文字跟随选中项：从"总支出"切到"某分类金额 + 占比"
        val focused = stats.getOrNull(selectedIndex)
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            if (focused != null) {
                Text(
                    CategoryCatalog.of(focused.categoryId).name,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    formatMoney(focused.totalCents),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    "${percentOf(focused.totalCents, total)}%",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            } else {
                Text("总支出", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Text(
                    formatMoney(totalExpenseCents),
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Medium,
                    // 全局约定：消费红色
                    color = ExpenseAmount,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

/** 分类明细排行：序号 + 图标 + 占比条 + 金额；整行可点，下钻到该分类账单 */
@Composable
private fun CategoryDetailList(stats: List<CategoryStat>, onSelectCategory: (String) -> Unit) {
    val total = stats.sumOf { it.totalCents }.coerceAtLeast(1L)
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        stats.forEachIndexed { index, stat ->
            val category = CategoryCatalog.of(stat.categoryId)
            val tint = Color(category.color)
            val fraction = (stat.totalCents.toFloat() / total).coerceIn(0f, 1f)
            Row(
                modifier = Modifier
                    // 整行可点 + 最小触控高度；下钻入口
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(Radius.md))
                    .clickable { onSelectCategory(stat.categoryId) }
                    .padding(vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "${index + 1}",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    modifier = Modifier.width(20.dp),
                )
                CategoryIconImage(
                    name = category.name,
                    color = tint,
                    size = IjiIconSize.ChartRow,
                    categoryId = category.id,
                )
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            category.name,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                        Text(
                            "${percentOf(stat.totalCents, total)}%",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                    Spacer(Modifier.height(4.dp))
                    Box(
                        Modifier
                            .fillMaxWidth()
                            .height(4.dp)
                            .clip(RoundedCornerShape(Radius.dot))
                            .background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)),
                    ) {
                        Box(
                            Modifier
                                .fillMaxWidth(fraction)
                                .fillMaxHeight()
                                .background(tint),
                        )
                    }
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    formatMoney(stat.totalCents),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
    }
}

/** 趋势图展示的系列：只切换图表与数值口径，不影响任何聚合数据 */
private enum class TrendSeries(val label: String) {
    EXPENSE("支出"),
    INCOME("收入"),
}

/**
 * 收支趋势卡：标题行系列切换（支出红柱 / 收入绿柱）+ 单系列柱状图。
 *
 * 时间口径完全跟随顶部时间选择器（维度 + 日期导航），卡内不再有独立的范围选择；
 * 系列切换兼作图例，不再单独画双系列图例。
 */
@Composable
private fun TrendCard(viewModel: StatsViewModel, trend: List<TrendBucket>) {
    // 触摸所在的柱（null = 未触摸）：浮窗松手即收起，瞬态状态不需随数据重置
    var scrubIndex by remember { mutableStateOf<Int?>(null) }
    var showTable by rememberSaveable { mutableStateOf(false) }
    var series by remember { mutableStateOf(TrendSeries.EXPENSE) }
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = Radius.sheet,
        colors = CardDefaults.defaultColors(MaterialTheme.colorScheme.surface),
    ) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    "收支趋势",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Medium,
                    modifier = Modifier.weight(1f),
                )
                IjiSegmentedRow(
                    options = TrendSeries.entries.toList(),
                    selected = series,
                    onSelect = { series = it },
                    modifier = Modifier.width(132.dp),
                    label = { it.label },
                )
            }
            Spacer(Modifier.height(12.dp))
            if (trend.isEmpty()) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    StateView(state = ContentState.Empty("该时段暂无数据"))
                }
            } else {
                // 切换周期 / 系列时交叉淡入（200ms），避免柱体「瞬移」；只做淡入淡出，
                // 不加位移，避免与页面滚动方向冲突
                Crossfade(targetState = series to trend, animationSpec = tween(200), label = "trendChart") { (current, data) ->
                    // 合计按出场/入场面各自的系列算：淡入期间新旧两帧并存，用外层状态会串数字
                    val currentTotal = data.sumOf {
                        if (current == TrendSeries.EXPENSE) it.expenseCents else it.incomeCents
                    }
                    MonthBarChart(
                        stats = data,
                        series = current,
                        selectedIndex = scrubIndex?.takeIf { it in data.indices },
                        onSelect = { index -> scrubIndex = index },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(200.dp)
                            .semantics {
                                contentDescription = "收支趋势柱状图，当前展示${current.label}，" +
                                    "合计 ${formatMoney(currentTotal)}；触摸或按住左右拖动可查看各时段数值"
                            },
                    )
                }
                Spacer(Modifier.height(8.dp))
                // 图表数据的文本等价物：读屏与"要精确数字"的场景都靠它
                IjiTextAction(
                    text = if (showTable) "收起数据" else "查看数据",
                    onClick = { showTable = !showTable },
                    compact = true,
                )
                AnimatedVisibility(
                    visible = showTable,
                    enter = expandVertically() + fadeIn(),
                    exit = shrinkVertically() + fadeOut(),
                ) {
                    TrendDataTable(trend)
                }
            }
        }
    }
}

/** 趋势数据的文本等价物（读屏 / 要精确数字时用） */
@Composable
private fun TrendDataTable(trend: List<TrendBucket>) {
    Column(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
            Text("时间", style = MaterialTheme.typography.bodySmall, color = TextSecondary, modifier = Modifier.width(68.dp))
            Text(
                "支出",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.End,
            )
            Text(
                "收入",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.End,
            )
        }
        trend.forEach { stat ->
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                Text(
                    stat.label,
                    style = MaterialTheme.typography.bodySmall,
                    modifier = Modifier.width(68.dp),
                )
                Text(
                    formatMoney(stat.expenseCents),
                    style = MaterialTheme.typography.bodySmall,
                    // 全局约定：消费红色
                    color = ExpenseAmount,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.End,
                )
                Text(
                    formatMoney(stat.incomeCents),
                    style = MaterialTheme.typography.bodySmall,
                    color = IncomeGreen,
                    modifier = Modifier.weight(1f),
                    textAlign = TextAlign.End,
                )
            }
        }
    }
}

/**
 * 收支趋势柱状图（单系列：支出红柱 / 收入绿柱，量级按当前系列重新标定）。
 *
 * - 触摸即出浮窗读数，按住左右拖动沿柱连续切换，松手收起；
 * - 左侧刻度（max / 中值 / 0）+ 水平网格；触摸期间选中的柱画参考线、其余压暗；
 * - 标签按密度抽稀（>12 个只留首/中/末）。
 */
@Composable
private fun MonthBarChart(
    stats: List<TrendBucket>,
    series: TrendSeries,
    selectedIndex: Int?,
    onSelect: (Int?) -> Unit,
    modifier: Modifier = Modifier,
) {
    if (stats.isEmpty()) return
    val max = stats.maxOf { if (series == TrendSeries.EXPENSE) it.expenseCents else it.incomeCents }
        .coerceAtLeast(1L)
    // Canvas 的 DrawScope 取不到 MaterialTheme，颜色先在这里解析
    val gridColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.12f)
    val guideColor = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.22f)
    val barColor = if (series == TrendSeries.EXPENSE) ExpenseAmount else IncomeGreen
    val textMeasurer = rememberTextMeasurer()
    // 浮窗文字样式：颜色在组合期解析（Canvas 的 DrawScope 取不到 MaterialTheme）
    val tooltipTitleStyle = TextStyle(
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurface,
    )
    val tooltipValueStyle = TextStyle(
        fontSize = 13.sp,
        fontWeight = FontWeight.Medium,
        color = barColor,
    )
    val tooltipBg = MaterialTheme.colorScheme.surface

    Column(modifier) {
        Row(Modifier.weight(1f)) {
            Column(
                modifier = Modifier
                    .width(52.dp)
                    .fillMaxHeight(),
                verticalArrangement = Arrangement.SpaceBetween,
            ) {
                Text(compactMoney(max), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Text(compactMoney(max / 2), style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                Text("0", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
            Spacer(Modifier.width(6.dp))
            Canvas(
                Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    // 触摸即出浮窗、按住拖动沿柱连续切换；消费事件避免外层列表同时滚动
                    .pointerInput(stats.size) {
                        val slot = (size.width / stats.size.toFloat()).takeIf { it > 0f }
                        fun bucketAt(x: Float) = (x / (slot ?: Float.MAX_VALUE)).toInt().coerceIn(0, stats.lastIndex)
                        awaitEachGesture {
                            val down = awaitFirstDown()
                            onSelect(bucketAt(down.position.x))
                            try {
                                drag(down.id) { change ->
                                    if (!change.isConsumed) {
                                        onSelect(bucketAt(change.position.x))
                                        change.consume()
                                    }
                                }
                            } finally {
                                // 松手 / 手势被打断都收起浮窗
                                onSelect(null)
                            }
                        }
                    },
            ) {
                val w = size.width
                val h = size.height
                val slot = w / stats.size
                val barWidth = slot * 0.55f
                val corner = (barWidth / 2f).coerceAtMost(4.dp.toPx())

                // 网格：0 / 中值 / 峰值三条，与左侧刻度对齐
                listOf(0f, 0.5f, 1f).forEach { fraction ->
                    val y = h * fraction
                    drawLine(
                        color = gridColor,
                        start = Offset(0f, y),
                        end = Offset(w, y),
                        strokeWidth = 1.dp.toPx(),
                    )
                }

                // 选中时段的竖向参考线，压在柱体下方
                selectedIndex?.let { index ->
                    val x = (index + 0.5f) * slot
                    drawLine(
                        color = guideColor,
                        start = Offset(x, 0f),
                        end = Offset(x, h),
                        strokeWidth = 1.dp.toPx(),
                    )
                }

                stats.forEachIndexed { index, stat ->
                    val value = if (series == TrendSeries.EXPENSE) stat.expenseCents else stat.incomeCents
                    val barHeight = (value.toFloat() / max * h).coerceIn(0f, h)
                    if (barHeight <= 0f) return@forEachIndexed
                    val dimmed = selectedIndex != null && index != selectedIndex
                    drawPath(
                        barPath(
                            left = (index + 0.5f) * slot - barWidth / 2f,
                            baseline = h,
                            width = barWidth,
                            height = barHeight,
                            corner = corner,
                        ),
                        color = barColor.copy(alpha = if (dimmed) 0.5f else 1f),
                    )
                }

                // 浮窗：白底圆角 + 完整时间 + 当系列数值，跟随触摸的柱；顶上放不下就贴顶
                selectedIndex?.let { index ->
                    val stat = stats[index]
                    val value = if (series == TrendSeries.EXPENSE) stat.expenseCents else stat.incomeCents
                    val title = textMeasurer.measure(stat.detail, tooltipTitleStyle)
                    val valueText = textMeasurer.measure("${series.label} ${formatMoney(value)}", tooltipValueStyle)
                    val padH = 8.dp.toPx()
                    val padV = 6.dp.toPx()
                    val lineGap = 2.dp.toPx()
                    val boxW = maxOf(title.size.width, valueText.size.width) + padH * 2
                    val boxH = title.size.height + lineGap + valueText.size.height + padV * 2
                    val centerX = (index + 0.5f) * slot
                    val boxX = (centerX - boxW / 2f).coerceIn(0f, w - boxW)
                    val barTop = h - (value.toFloat() / max * h).coerceIn(0f, h)
                    val boxY = (barTop - boxH - 6.dp.toPx()).coerceAtLeast(0f)
                    val corner = Radius.sm.toPx()

                    drawRoundRect(
                        color = Color.Black.copy(alpha = 0.10f),
                        topLeft = Offset(boxX, boxY + 2.dp.toPx()),
                        size = Size(boxW, boxH),
                        cornerRadius = CornerRadius(corner),
                    )
                    drawRoundRect(
                        color = tooltipBg,
                        topLeft = Offset(boxX, boxY),
                        size = Size(boxW, boxH),
                        cornerRadius = CornerRadius(corner),
                    )
                    drawText(title, topLeft = Offset(boxX + padH, boxY + padV))
                    drawText(valueText, topLeft = Offset(boxX + padH, boxY + padV + title.size.height + lineGap))
                }
            }
        }
        Spacer(Modifier.height(6.dp))
        val labelIndices = if (stats.size > 12) {
            listOf(0, stats.size / 2, stats.lastIndex)
        } else {
            stats.indices.toList()
        }
        Row(Modifier.fillMaxWidth()) {
            Spacer(Modifier.width(58.dp))
            // 标签中心必须落在柱子的槽位中心（(i + 0.5) / n 比例）。用 SpaceBetween 会让首尾
            // 标签各向内偏半个标签宽，看起来浮在柱子旁边而不是在正下方。
            Layout(
                modifier = Modifier.weight(1f),
                content = {
                    labelIndices.forEach { index ->
                        Text(
                            stats[index].label,
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            textAlign = TextAlign.Center,
                        )
                    }
                },
            ) { measurables, constraints ->
                val width = constraints.maxWidth
                val slot = width / stats.size.toFloat()
                val placeables = measurables.map { it.measure(Constraints()) }
                val labelHeight = placeables.maxOfOrNull { it.height } ?: 0
                layout(width, labelHeight) {
                    placeables.forEachIndexed { i, placeable ->
                        // 首尾标签允许溢出画布半个标签宽（左右各落在刻度列 / 卡片内边距里），
                        // 换来的才是中心精确对齐
                        placeable.place(
                            ((labelIndices[i] + 0.5f) * slot - placeable.width / 2f).roundToInt(),
                            0,
                        )
                    }
                }
            }
        }
    }
}

/** 柱体路径：顶部圆角、底部平落在 0 轴（drawRoundRect 没法只圆上边） */
private fun barPath(left: Float, baseline: Float, width: Float, height: Float, corner: Float): Path = Path().apply {
    val r = corner.coerceAtMost(width / 2f).coerceAtMost(height)
    moveTo(left, baseline)
    lineTo(left, baseline - height + r)
    quadraticTo(left, baseline - height, left + r, baseline - height)
    lineTo(left + width - r, baseline - height)
    quadraticTo(left + width, baseline - height, left + width, baseline - height + r)
    lineTo(left + width, baseline)
    close()
}

/** 占比取整：整数除法会系统性偏小（多行相加明显不到 100%），这里四舍五入 */
private fun percentOf(value: Long, total: Long): Long =
    if (total <= 0L) 0L else (value * 100.0 / total).roundToInt().toLong()

/** 图表刻度用的紧凑金额：1.2万 / 3,200（不带币种符号，「万」只是数量级） */
private fun compactMoney(cents: Long): String {
    val yuan = abs(cents) / 100.0
    return when {
        yuan >= 10_000 -> "${"%.1f".format(yuan / 10_000)}万"
        yuan >= 1_000 -> "${"%,.0f".format(yuan)}"
        else -> "${yuan.roundToInt()}"
    }
}

@androidx.compose.ui.tooling.preview.Preview(showBackground = true, heightDp = 900)
@Composable
private fun StatsPreview() {
    IjiTheme { StatsScreen() }
}
