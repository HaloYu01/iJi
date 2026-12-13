package com.iji.app.ui.mine

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.nestedscroll.nestedScroll
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.iji.app.ui.components.IjiTopBar
import com.iji.app.ui.components.ijiTopBarContentPadding
import com.iji.app.ui.components.ijiTopBarRecordHeight
import com.iji.app.ui.components.topbar.LiquidTopBarButton
import com.iji.app.ui.components.topbar.rememberTopBarScrollBehavior
import com.iji.app.ui.components.topbar.topBarContentInset
import com.iji.app.ui.effects.glass.BackdropRecordGate
import com.iji.app.ui.theme.LocalDimens
import kotlinx.coroutines.flow.collectLatest
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ChevronBackward

/**
 * 「我的」子页顶栏采样层。
 *
 * [MineSubPage] 的 endAction 若要液态玻璃按钮（[LiquidTopBarButton]），从这里取 backdrop；
 * 与主 tab 页各页自建采样层不同，子页的采样层由 [MineSubPage] 统一持有。
 */
val LocalSubPageTopBarBackdrop = compositionLocalOf<Backdrop?> { null }

/**
 * 「我的」子页外壳：NexioSchedule DocumentPageScaffold 同款的沉浸式顶栏 + 内容区。
 *
 * - **渐进模糊带**：内容滚动 / 顶栏折叠时从模糊带下穿过，被 AGSL 渐进模糊柔化
 *   （采样层条带录制，静止零录制开销）；
 * - **大标题折叠**：静息态左上大标题，上滑折叠为居中小标题（[CollapsibleTopBar] 机制）；
 * - **玻璃返回钮**：[LiquidTopBarButton]，玻璃随顶栏材质进度淡入，带按压缩放与拖拽拉伸。
 * - **常驻控件层**：[headerOverlay] 画在顶栏/糊带之上（如分段选择器），随大标题让位收放。
 *
 * 沉浸式要点：
 * - 页面背景铺满整屏（含状态栏与挖孔区），内容绘制在系统栏之下；
 * - 顶栏是**浮层**，本身不占位；标题/按钮用 `ijiTopBarSafeTopPadding()` 避开状态栏
 *   （不能读 Compose 的 `WindowInsets.statusBars`——inset 已被上层消费，读出来是 0）；
 * - 内容区用 `ijiTopBarContentPadding()`（安全区 + 52dp 折叠态高度）让出顶部，
 *   展开态多出的大标题高度由 [topBarContentInset] 在布局期补齐 —— 与四页主页面同一套机制。
 *
 * 折叠的滚动来源是挂在**外层 Column** 上的 [rememberTopBarScrollBehavior] 的
 * nestedScrollConnection：子页自己的 LazyColumn / verticalScroll 都经由嵌套滚动链驱动它；
 * 内容不足一屏（滚不动）的页面，上滑的增量也会经 onPreScroll 先被折叠消费 ——
 * 所以短页同样「向上拖拽一点，标题居中」。无滚动容器的页面（如头像裁剪）不响应折叠。
 *
 * 采样判据（NexioSchedule 同源）：折叠动画写 `heightOffset`、内容滚动写 `contentOffset`，
 * 都是每帧推进的 snapshot state —— [BackdropRecordGate] 的 mustRecord 在 draw 期读值即订阅，
 * 写入重放本层 draw 并逐帧咨询；静止时两值不再推进，零录制。
 *
 * ## 顶栏对齐口径（子页统一，别再引入第二种约定）
 * - **水平**：返回在左（距边 16dp）、标题在**整条栏**上居中、[endAction] 在右（距边 16dp）；
 * - **垂直**：三者都取折叠态栏（52dp）的 y 中心，由 `CollapsibleTopBar` 统一摆放 ——
 *   所以页面提供的 [endAction] 高度不要超过 52dp，也不要在里面自己加 padding/margin 上下偏移；
 * - **标题长度**：`CollapsibleTopBar` 会按左右操作区的实测宽度收紧标题上限（超出省略号，不换行），
 *   因此长标题（账本名 / 分类名）不会伸到返回键底下，栏高也恒定不变。
 */
@Composable
fun MineSubPage(
    title: String,
    onBack: () -> Unit,
    /**
     * 大标题文案；默认跟随 [title]。传 "" = 无大标题、常显居中小标题
     * （[IjiTopBar] 对空串强制常显小标题，避免 vendored 折叠阈值吞掉整条标题）。
     */
    largeTitle: String? = null,
    /** 顶栏右侧操作；图标类用 [LiquidTopBarButton]（backdrop 取 [LocalSubPageTopBarBackdrop.current]） */
    endAction: @Composable ((backdropAlpha: Float, shadowAlpha: Float) -> Unit)? = null,
    /**
     * 全幅背景层：画在内容 Column 之下、铺满整屏（含状态栏与顶栏让位区）。
     * content 里的东西会被 [topBarContentInset] 整体下推，光晕这类要通到屏幕顶的背景
     * 放在 content 里会在页面顶部露出一截底色（表现为状态栏下方悬一条灰带）。
     */
    background: (@Composable () -> Unit)? = null,
    /**
     * 画在顶栏与糊带之上的常驻控件层（NexioSchedule DocumentPageScaffold.headerOverlay 同款）：
     * 随大标题让位收放，水平边距与额外间距由页面自管；入参为顶栏玻璃进度，
     * 与顶栏玻璃按钮同源（上滑/折叠点亮），供控件同步点亮玻璃材质。
     */
    headerOverlay: (@Composable (glassAlpha: Float) -> Unit)? = null,
    content: @Composable ColumnScope.() -> Unit,
) {
    val surface = MaterialTheme.colorScheme.background
    val topBarBackdrop = rememberLayerBackdrop { drawRect(surface); drawContent() }
    val scrollBehavior = rememberTopBarScrollBehavior()

    // 顶栏玻璃进度：onAlphaChanged 与玻璃按钮同源弹簧值，供 headerOverlay 控件同步点亮
    var headerGlassAlpha by remember { mutableFloatStateOf(0f) }

    // 采样闸门：折叠动画（heightOffset）与内容滚动（contentOffset）任一在推进就隔帧重录条带，
    // 停帧补录一帧落定画面；静止页零录制
    val recordGate = remember { BackdropRecordGate() }
    val settleTick = remember { mutableIntStateOf(0) }
    // 末帧也可能轮到跳录；落定后额外推进一次 draw，让 Gate 补录最终画面。
    LaunchedEffect(scrollBehavior) {
        snapshotFlow {
            Triple(
                scrollBehavior.state.heightOffset,
                scrollBehavior.state.contentOffset,
                scrollBehavior.state.heightOffsetLimit,
            )
        }.collectLatest {
            withFrameNanos { }
            settleTick.intValue++
        }
    }
    val mustRecord = remember(scrollBehavior, recordGate) {
        var lastOffset = Float.NaN
        var lastContent = Float.NaN
        var lastLimit = Float.NaN
        {
            settleTick.intValue // 订阅停滚 tick，触发 Gate 的补录咨询
            val offset = scrollBehavior.state.heightOffset
            val contentOffset = scrollBehavior.state.contentOffset
            val limit = scrollBehavior.state.heightOffsetLimit
            val changing = offset != lastOffset || contentOffset != lastContent || limit != lastLimit
            lastOffset = offset
            lastContent = contentOffset
            lastLimit = limit
            recordGate.shouldRecord(changing)
        }
    }

    // 屏幕尺寸 / 方向适配：平板（≥600dp）与横屏加宽两侧留白，
    // 避免大屏内容被拉得过宽、横屏时被侧边挖孔压住
    val configuration = LocalConfiguration.current
    val isTablet = configuration.screenWidthDp >= 600
    val isLandscape = configuration.screenWidthDp > configuration.screenHeightDp
    val extraHorizontal = when {
        isTablet -> 40.dp
        isLandscape -> 56.dp
        else -> 0.dp
    }

    val layerActive by remember(scrollBehavior) {
        derivedStateOf {
            scrollBehavior.state.heightOffset != 0f || scrollBehavior.state.contentOffset != 0f
        }
    }

    CompositionLocalProvider(LocalSubPageTopBarBackdrop provides topBarBackdrop) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(surface),
        ) {
            // 采样层挂这个中间容器（= background + Column），不能只挂 Column：
            // 光晕在 background 层不进 Column，只录 Column 的话上滑后模糊带输出的是
            // 「纯底色」的模糊、盖在真光晕上就是一块灰。IjiTopBar 留在容器外，避免带自采样。
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    // 采样与模糊绘制共用 layerActive，拆装时不会把旧帧留在顶栏。
                    .then(
                        if (layerActive) {
                            Modifier.layerBackdrop(
                                topBarBackdrop,
                                recordKey = Unit,
                                mustRecord = mustRecord,
                                recordHeight = ijiTopBarRecordHeight(),
                            )
                        } else {
                            Modifier
                        }
                    ),
            ) {
                background?.invoke()
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .topBarContentInset(scrollBehavior)
                        .nestedScroll(scrollBehavior.nestedScrollConnection)
                        // 顶部只补"呼吸间距"（cardGap，与页内卡片间距同源）；让出顶栏高度仍由各页
                        // 自己的 ijiTopBarContentPadding() 负责，否则会双重加高。
                        .padding(
                            start = extraHorizontal,
                            top = LocalDimens.current.cardGap,
                            end = extraHorizontal,
                        ),
                    content = content,
                )
            }
            IjiTopBar(
                backdrop = topBarBackdrop,
                blurEnabled = layerActive,
                title = title,
                largeTitle = largeTitle ?: title,
                scrollBehavior = scrollBehavior,
                // 子页短内容页拖拽折叠时内容没滚动，玻璃材质改由折叠进度点亮
                glassOnCollapse = true,
                onAlphaChanged = { alpha, _ -> headerGlassAlpha = alpha },
                startAction = { backdropAlpha, shadowAlpha ->
                    LiquidTopBarButton(
                        onClick = onBack,
                        icon = MiuixIcons.ChevronBackward,
                        contentDescription = "返回",
                        backdrop = topBarBackdrop,
                        backdropAlpha = backdropAlpha,
                        shadowAlpha = shadowAlpha,
                    )
                },
                endAction = endAction,
            )

            // 常驻控件层画在顶栏/糊带之上（NexioSchedule headerOverlay 同款）：控件清晰、
            // 穿越内容只被糊带柔化；让位口径与内容 Column 一致（安全区+折叠栏高+呼吸间距）
            headerOverlay?.let { overlay ->
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = ijiTopBarContentPadding() + LocalDimens.current.cardGap)
                        .topBarContentInset(scrollBehavior)
                        .padding(horizontal = extraHorizontal),
                ) {
                    overlay(headerGlassAlpha)
                }
            }
        }
    }
}
