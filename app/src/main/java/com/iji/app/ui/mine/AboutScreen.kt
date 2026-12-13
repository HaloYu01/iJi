package com.iji.app.ui.mine

import com.iji.app.ui.components.LocalSnackbarController
import com.iji.app.ui.components.glyphBadgeStyle
import com.iji.app.ui.components.ijiTopBarSafeTopPadding
import com.iji.app.ui.components.ijiTopBarRecordHeight
import com.iji.app.ui.components.IjiTopBarBlurBandHeight
import com.iji.app.ui.components.topbar.BlurTopBar
import com.iji.app.ui.components.topbar.LiquidTopBarButton
import com.iji.app.ui.effects.glass.BackdropRecordGate
import com.iji.app.ui.PerfState
import com.iji.app.ui.theme.LocalDimens
import com.iji.app.ui.theme.AppleRed
import com.iji.app.ui.theme.Radius

import android.annotation.SuppressLint
import android.content.Context
import android.os.Build
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.isActive
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.DpOffset
import top.yukonga.miuix.kmp.blur.BlendColorEntry
import top.yukonga.miuix.kmp.blur.BlurBlendMode
import top.yukonga.miuix.kmp.blur.BlurDefaults
import top.yukonga.miuix.kmp.blur.textureBlur
import com.kyant.backdrop.backdrops.rememberLayerBackdrop as rememberCardBackdrop
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.graphics.createBitmap
import com.iji.app.ui.effects.asMiuixBlurBackdrop
import com.iji.app.ui.effects.background.GlowBackground
import com.iji.app.ui.effects.background.glowEffectDraw
import com.iji.app.ui.components.ijiPageBottomPadding
import com.iji.app.ui.theme.MiuixPrimary
import com.iji.app.ui.theme.TextSecondary
import com.iji.app.ui.util.isAppDarkTheme

import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ChevronBackward
import top.yukonga.miuix.kmp.icon.extended.ChevronForward
import top.yukonga.miuix.kmp.icon.extended.Email
import top.yukonga.miuix.kmp.icon.extended.File
import top.yukonga.miuix.kmp.icon.extended.Lock

/** 顶部留白高度（图标/名称/版本区域），NexioSchedule 关于页同值 */
private val LogoSpacerHeight = 340.dp

/** 页脚固定槽高：用于计算版权中心滚到屏幕中部所需的尾部空间 */
private val FooterHeight = 64.dp

/**
 * 内容区最大宽度：手机上可用宽度更小，自动等于全宽；
 * 平板 / 桌面窗口里内容保持单列阅读宽度并居中，不被拉成超长行。
 */
private val CONTENT_MAX_WIDTH = 720.dp

/**
 * 「关于应用」页面（NexioSchedule AboutScreen 结构移植）。
 *
 * 页面结构：340dp 占位 + 图标/名称/版本错峰淡出（0.35/0.20/0.05），
 * 下方依次为「支持与信息 / 特别致谢（默认展开）/ 页脚」分组卡片。
 * 光晕背景铺满整屏（含状态栏），随占位滚动淡出；卡片纹理模糊采样光晕（降低动态效果退回实色）。
 * 顶栏无大标题：常显返回钮（10dp 阈值起玻璃），滚动过半居中小标题浮现。
 */
@Composable
fun AboutScreen(
    onBack: () -> Unit,
    onNavigateGuide: () -> Unit = {},
    onNavigateLicense: () -> Unit = {},
    onNavigatePrivacy: () -> Unit = {},
    onNavigateDiag: () -> Unit = {},
) {
    val context = LocalContext.current
    val uriHandler = LocalUriHandler.current
    val snackbar = LocalSnackbarController.current

    val listState = rememberLazyListState()

    // 应用信息（包名取真实图标与版本号，取不到时回退首字母）
    val packageInfo = remember {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0)
        } catch (_: Exception) {
            null
        }
    }
    // stringResource 随配置重组（比 LocalContext 读资源更合规）
    val appName = packageInfo?.applicationInfo?.labelRes?.let { stringResource(it) }
        ?: context.applicationInfo?.nonLocalizedLabel?.toString()
        ?: "i记"
    // 版本号取自安装包，页面不写死任何版本常量（改版本只改 build.gradle.kts）。
    val appVersion = remember { currentVersionInfo(context).versionName }
    val appIcon = remember { appIconBitmap(context) }

    // 滚动进度：分母 = 340dp 占位（与 NexioSchedule 同源）。
    // firstVisibleItemIndex > 0 兜底：越过占位后 offset 归零，进度恒 1，光晕不再闪现。
    val logoSpacerHeightPx = with(LocalDensity.current) { LogoSpacerHeight.toPx() }
    val scrollProgress by remember(listState, logoSpacerHeightPx) {
        derivedStateOf {
            if (listState.firstVisibleItemIndex > 0) 1f
            else (listState.firstVisibleItemScrollOffset.toFloat() / logoSpacerHeightPx)
                .coerceIn(0f, 1f)
        }
    }
    val haloAlpha = 1f - scrollProgress
    val smallTitleAlpha by animateFloatAsState(
        targetValue = if (scrollProgress > 0.5f) 1f else 0f,
        label = "aboutSmallTitle",
    )
    // 按钮玻璃/阴影跟 10dp 阈值（全站口径），与背景淡出（340dp）解耦
    val glassOn by remember {
        derivedStateOf { listState.firstVisibleItemScrollOffset > 10 || listState.firstVisibleItemIndex > 0 }
    }
    val glassAlpha by animateFloatAsState(targetValue = if (glassOn) 1f else 0f, label = "aboutGlass")

    val darkTheme = isAppDarkTheme()
    // 纹理模糊混合色（NexioSchedule 关于页原值）：浅色 ColorBurn + LinearLight + Lab
    val cardBlend = remember(darkTheme) {
        if (darkTheme) {
            listOf(
                BlendColorEntry(Color(0x4DA9A9A9), BlurBlendMode.Luminosity),
                BlendColorEntry(Color(0x1A9C9C9C), BlurBlendMode.PlusDarker),
            )
        } else {
            listOf(
                BlendColorEntry(Color(0x340034F9), BlurBlendMode.Overlay),
                BlendColorEntry(Color(0xB3FFFFFF), BlurBlendMode.HardLight),
            )
        }
    }
    // 光晕背景采样层：卡片纹理模糊采它（背景层自己录，不采内容——与 Nexio 的
    // BgEffectBackground + textureBlur 管线同构），降低动态效果时不挂
    val glowBackdrop = if (Build.VERSION.SDK_INT >= 33 && !PerfState.reducedEffects) {
        rememberCardBackdrop { drawContent() }
    } else null
    val glassCards = glowBackdrop != null
    val cardColor = MaterialTheme.colorScheme.surface
    val surface = MaterialTheme.colorScheme.background
    val safeTop = ijiTopBarSafeTopPadding()

    // 顶栏采样层：整页背景+内容入层（Nexio 的 liquidGlassBackdrop 同义），
    // 模糊带与返回钮采它；记录闸门 + 停帧补录 tick 与 MineSubPage 同套。
    val topBarBackdrop = rememberLayerBackdrop { drawRect(surface); drawContent() }
    val recordGate = remember { BackdropRecordGate() }
    val settleTick = remember { mutableIntStateOf(0) }
    LaunchedEffect(listState) {
        snapshotFlow { listState.firstVisibleItemScrollOffset + listState.firstVisibleItemIndex }
            .collectLatest {
                withFrameNanos { }
                settleTick.intValue++
            }
    }
    // 顶栏玻璃出现后，光晕仍在流动：用帧 tick 驱动条带同步重录，
    // 否则静息时顶栏停在旧光晕，和页面中部形成两种颜色及一条横向分界。
    val glowFrameTick = remember { mutableIntStateOf(0) }
    LaunchedEffect(glassAlpha > 0.001f && haloAlpha > 0f) {
        if (glassAlpha <= 0.001f || haloAlpha <= 0f) return@LaunchedEffect
        while (isActive) {
            withFrameNanos { }
            glowFrameTick.intValue++
        }
    }
    val mustRecord = remember(recordGate) {
        var lastValue = -1
        var lastGlowFrame = -1
        {
            settleTick.intValue
            val v = listState.firstVisibleItemScrollOffset + listState.firstVisibleItemIndex
            val glowFrame = glowFrameTick.intValue
            val changing = v != lastValue || glowFrame != lastGlowFrame
            lastValue = v
            lastGlowFrame = glowFrame
            recordGate.shouldRecord(changing)
        }
    }

    // 页面结构照 NexioSchedule AboutScreen 移植：
    // 光晕（默认分布）+ 340dp 占位 + 图标/名称/版本错峰淡出 + 纹理模糊卡片；
    // 顶栏无大标题，常显返回钮，滚动过半居中小标题浮现。
    Box(modifier = Modifier.fillMaxSize()) {
        // 采样层挂整页容器：背景 + 内容整体入层；顶栏留在容器外防自采样
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(
                    topBarBackdrop,
                    recordKey = Unit,
                    mustRecord = mustRecord,
                    recordHeight = ijiTopBarRecordHeight(),
                ),
        ) {
            // 光晕铺满整屏（含状态栏），随滚动淡出；光点分布与 Nexio 原值一致（不上移）。
            // hero（图标/名称/版本）作为 background 的 content 画在特效之上（Nexio 原结构），
            // 采样层挂 bgModifier（只录光晕，不录 hero）供卡片纹理模糊。
            GlowBackground(
                dynamicBackground = true,
                isFullSize = true,
                modifier = Modifier.fillMaxSize(),
                bgModifier = if (glowBackdrop != null) {
                    Modifier.layerBackdrop(glowBackdrop)
                } else Modifier,
                alpha = { haloAlpha },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(top = safeTop + 52.dp + 72.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier
                            .size(100.dp)
                            .graphicsLayer {
                                val p = ((scrollProgress - 0.35f) / 0.15f).coerceIn(0f, 1f)
                                alpha = 1f - p
                                scaleX = 1f - p * 0.05f
                                scaleY = 1f - p * 0.05f
                            },
                    ) {
                        AboutAppIcon(appIcon, appName, 88.dp)
                    }
                    Text(
                        modifier = Modifier
                            .padding(top = 12.dp, bottom = 5.dp)
                            .graphicsLayer {
                                val p = ((scrollProgress - 0.20f) / 0.15f).coerceIn(0f, 1f)
                                alpha = 1f - p
                                scaleX = 1f - p * 0.05f
                                scaleY = 1f - p * 0.05f
                            },
                        text = appName,
                        fontSize = 35.sp,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onBackground,
                    )
                    Text(
                        modifier = Modifier
                            .fillMaxWidth()
                            .graphicsLayer {
                                val p = ((scrollProgress - 0.05f) / 0.15f).coerceIn(0f, 1f)
                                alpha = 1f - p
                                scaleX = 1f - p * 0.05f
                                scaleY = 1f - p * 0.05f
                            },
                        text = "v$appVersion",
                        fontSize = 14.sp,
                        color = TextSecondary,
                        textAlign = TextAlign.Center,
                    )
                }
                // 宽屏（平板 / 桌面窗口）下限制阅读宽度并居中：
                // 少了这一层，卡片会被拉到整个窗口宽，一行说明横跨上千 dp，极难阅读。
                BoxWithConstraints(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.TopCenter,
                ) {
                    // 收拢致谢后内容较短，固定的底部留白到不了 340dp 的淡出阈值。
                    // 让版权中心最多滚到视口中部，同时保证短内容也有完整的 hero 淡出行程。
                    val bottomPadding = (maxHeight / 2 - FooterHeight / 2)
                        .coerceAtLeast(ijiPageBottomPadding(32.dp))
                    LazyColumn(
                        state = listState,
                        modifier = Modifier
                            .widthIn(max = CONTENT_MAX_WIDTH)
                            .fillMaxSize(),
                        contentPadding = PaddingValues(
                            // 与 Nexio 同源：负顶部 padding 让 340dp 占位盖住 hero 区，
                            // 首卡恰好落在 hero 下方；滚动时占位上滑、hero 错峰淡出
                            top = safeTop - 8.dp,
                            bottom = bottomPadding,
                        ),
                        verticalArrangement = Arrangement.spacedBy(LocalDimens.current.cardGap),
                    ) {
                    // 占位：把首卡推到 hero 下方；滚动进度分母与占位高度同源
                    item(key = "logoSpacer") {
                        Spacer(modifier = Modifier.fillMaxWidth().height(LogoSpacerHeight))
                    }

                    // ── 2. 支持与信息：使用说明 + 反馈入口 + 条款类页面 ──
                    // 「检查更新」入口已迁到设置页的「关于」组（改名「更新」），这里不再留导航行；
                    // 「引导教程」自设置页「关于」组并入本卡（设置主页不再单列一行）。
                    item(key = "support") {
                        AboutSection(title = "支持与信息") {
                            AboutCard(containerColor = cardColor, glowBackdrop = glowBackdrop, blend = cardBlend) {
                                AboutEntryRow(
                                    title = "引导教程",
                                    onClick = onNavigateGuide,
                                )
                                AboutEntryRow(
                                    title = "问题反馈",
                                    endText = "邮件",
                                    onClick = {
                                        val intent = Intent(Intent.ACTION_SENDTO).apply {
                                            data = android.net.Uri.parse("mailto:$contactEmail")
                                            putExtra(Intent.EXTRA_SUBJECT, "$appName - 问题反馈")
                                        }
                                        runCatching {
                                            context.startActivity(Intent.createChooser(intent, "问题反馈"))
                                        }.onFailure {
                                            snackbar.show("未找到邮件应用")
                                        }
                                    },
                                )
                                AboutEntryRow(
                                    title = "诊断日志",
                                    onClick = onNavigateDiag,
                                )
                                AboutEntryRow(
                                    title = "隐私政策",
                                    onClick = onNavigatePrivacy,
                                )
                                AboutEntryRow(
                                    title = "许可与授权",
                                    onClick = onNavigateLicense,
                                )
                            }
                        }
                    }

                    // ── 3. 特别致谢（默认展开，可收起；收起时显示条目数）──
                    item(key = "thanks") {
                        var expanded by remember { mutableStateOf(true) }
                        AboutCollapsibleCard(
                            containerColor = cardColor,
                            glowBackdrop = glowBackdrop,
                            blend = cardBlend,
                            modifier = Modifier.padding(horizontal = LocalDimens.current.screenPadding),
                            title = "特别致谢",
                            endText = "${thanksData.size} 个项目",
                            expanded = expanded,
                            onToggle = { expanded = !expanded },
                        ) {
                            Text(
                                // 按数据原顺序列出更准确，也不会漏掉作者。
                                text = "以下项目为本应用提供了参考，点击名称可访问仓库；" +
                                    "依赖库许可见「许可与授权」页。",
                                fontSize = 13.sp,
                                lineHeight = 19.sp,
                                color = TextSecondary,
                            )
                            Spacer(Modifier.height(4.dp))
                            thanksData.forEach { item ->
                                ThanksItem(item = item, uriHandler = uriHandler)
                            }
                        }
                    }

                    // ── 4. 页脚 ──
                    // 固定槽高与 bottomPadding 配套：滚到底时文字中心停在视口中部。
                    item(key = "footer") {
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(FooterHeight)
                                .padding(horizontal = LocalDimens.current.screenPadding),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(
                                text = "© 2026 $appName · HaloYu",
                                fontSize = 13.sp,
                                color = TextSecondary,
                                textAlign = TextAlign.Center,
                            )
                        }
                    }
                    }
                }
            }
        }
        AboutImmersiveTopBar(
            title = "关于应用",
            onBack = onBack,
            backdrop = topBarBackdrop,
            smallTitleAlpha = smallTitleAlpha,
            glassAlpha = glassAlpha,
            modifier = Modifier.align(Alignment.TopCenter),
        )
    }

    // 启动自动检查的更新弹窗统一挂在 AppRoot；手动检查入口是设置页「关于」组的「更新」行（Routes.UPDATE 子页）
}

/**
 * 关于页专用顶栏（NexioSchedule AboutScreen 形态）。
 *
 * 与其他子页共用真实渐进模糊带（带高 = 安全区 + 120dp、底部渐隐、降低动态效果走渐变降级）；
 * 无大标题——hero（图标/名称/版本）在内容里错峰淡出，滚动过半居中小标题浮现。
 * 返回钮真实 backdrop 折射，玻璃/阴影跟 10dp 阈值（全站口径）。
 */
@Composable
private fun AboutImmersiveTopBar(
    title: String,
    onBack: () -> Unit,
    backdrop: Backdrop,
    smallTitleAlpha: Float,
    glassAlpha: Float,
    modifier: Modifier = Modifier,
) {
    val safeTop = ijiTopBarSafeTopPadding()
    Box(modifier = modifier.fillMaxWidth()) {
        // 静息态不盖模糊层，顶部与页面直接显示同一张光晕；
        // 上滑点亮返回钮玻璃时，模糊带同步淡入，避免带底形成横向分层线。
        if (glassAlpha > 0.001f) {
            BlurTopBar(
                backdrop = backdrop,
                modifier = Modifier.fillMaxWidth(),
                height = safeTop + IjiTopBarBlurBandHeight,
                blurAlpha = glassAlpha,
                enabled = !PerfState.reducedEffects,
            ) {}
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .height(safeTop + 52.dp)
                .padding(
                    top = safeTop,
                    start = 8.dp,
                    end = LocalDimens.current.screenPadding,
                ),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            LiquidTopBarButton(
                onClick = onBack,
                icon = MiuixIcons.ChevronBackward,
                contentDescription = "返回",
                backdrop = backdrop,
                backdropAlpha = glassAlpha,
                shadowAlpha = glassAlpha,
            )
            Box(modifier = Modifier.weight(1f), contentAlignment = Alignment.Center) {
                Text(
                    text = title,
                    fontSize = 19.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.graphicsLayer {
                        alpha = smallTitleAlpha
                        translationY = (1f - smallTitleAlpha) * 20f
                    },
                )
            }
            // 对称占位，保证小标题在整条栏上居中
            Spacer(Modifier.size(44.dp))
        }
    }
}

/**
 * 可折叠卡片（标题行可点，右侧给条目数/状态，箭头随展开旋转）。
 *
 * 内容区的内边距由本组件统一提供（20dp，与标题行左边界对齐）：
 * 调用点不再各自写 `padding(horizontal = 18.dp, vertical = 16.dp)`，
 * 避免不同卡片的文字缩进差 2dp。
 */
@Composable
private fun AboutCollapsibleCard(
    containerColor: Color,
    title: String,
    endText: String? = null,
    expanded: Boolean,
    onToggle: () -> Unit,
    modifier: Modifier = Modifier,
    glowBackdrop: com.kyant.backdrop.backdrops.LayerBackdrop? = null,
    blend: List<BlendColorEntry> = emptyList(),
    content: @Composable ColumnScope.() -> Unit,
) {
    top.yukonga.miuix.kmp.basic.Card(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (glowBackdrop != null) {
                    Modifier.textureBlur(
                        backdrop = glowBackdrop.asMiuixBlurBackdrop(),
                        shape = RoundedCornerShape(Radius.xxl),
                        blurRadius = 60f,
                        colors = BlurDefaults.blurColors(blendColors = blend),
                    )
                } else Modifier,
            ),
        cornerRadius = Radius.xxl,
        colors = if (glowBackdrop != null) {
            top.yukonga.miuix.kmp.basic.CardDefaults.defaultColors(Color.Transparent, Color.Transparent)
        } else {
            top.yukonga.miuix.kmp.basic.CardDefaults.defaultColors(containerColor)
        },
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(role = Role.Button, onClick = onToggle)
                    // 展开/收起是状态而不是纯动作：读屏需要能听出当前是否展开
                    .semantics { stateDescription = if (expanded) "已展开" else "已收起" }
                    .padding(start = 20.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                if (!endText.isNullOrBlank()) {
                    Text(
                        text = endText,
                        style = MaterialTheme.typography.bodyMedium,
                        color = TextSecondary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .widthIn(max = 150.dp)
                            .padding(start = 8.dp),
                    )
                }
                val arrowRotation by animateFloatAsState(
                    targetValue = if (expanded) 90f else 0f,
                    animationSpec = tween(180),
                    label = "aboutCollapsibleArrow",
                )
                Icon(
                    imageVector = MiuixIcons.ChevronForward,
                    // 装饰性箭头：展开状态由整行的 stateDescription 播报
                    contentDescription = null,
                    modifier = Modifier
                        .padding(start = 6.dp)
                        .size(20.dp)
                        .graphicsLayer { rotationZ = arrowRotation },
                    tint = TextSecondary,
                )
            }
            AnimatedVisibility(
                visible = expanded,
                enter = expandVertically(),
                exit = shrinkVertically(),
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(start = 20.dp, end = 20.dp, bottom = 18.dp),
                    content = content,
                )
            }
        }
    }
}

/** 关于页分组卡片（左右留白由 [AboutSection] 统一提供）。
 *  [glowBackdrop] 非空时走 Nexio 的纹理模糊玻璃卡（采样光晕背景），空则实色卡片。 */
@Composable
private fun AboutCard(
    containerColor: Color,
    modifier: Modifier = Modifier,
    glowBackdrop: com.kyant.backdrop.backdrops.LayerBackdrop? = null,
    blend: List<BlendColorEntry> = emptyList(),
    content: @Composable ColumnScope.() -> Unit,
) {
    top.yukonga.miuix.kmp.basic.Card(
        modifier = modifier
            .fillMaxWidth()
            .then(
                if (glowBackdrop != null) {
                    Modifier.textureBlur(
                        backdrop = glowBackdrop.asMiuixBlurBackdrop(),
                        shape = RoundedCornerShape(Radius.xxl),
                        blurRadius = 60f,
                        colors = BlurDefaults.blurColors(blendColors = blend),
                    )
                } else Modifier,
            ),
        cornerRadius = Radius.xxl,
        colors = if (glowBackdrop != null) {
            top.yukonga.miuix.kmp.basic.CardDefaults.defaultColors(Color.Transparent, Color.Transparent)
        } else {
            top.yukonga.miuix.kmp.basic.CardDefaults.defaultColors(containerColor)
        },
    ) {
        Column(modifier = Modifier.fillMaxWidth(), content = content)
    }
}

/**
 * 分组容器：小标题 + 卡片，和「我的」页的设置分组用同一套节奏
 * （标题与卡片之间留 10dp，组与组之间的间距交给外层 LazyColumn 的 spacedBy）。
 *
 * 左右留白取 [LocalDimens] 的 screenPadding：原来是写死的 16dp，
 * 比其它页窄 4dp，整页看起来比设置页「宽一圈」。
 */
@Composable
private fun AboutSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(modifier = Modifier.padding(horizontal = LocalDimens.current.screenPadding)) {
        top.yukonga.miuix.kmp.basic.SmallTitle(
            text = title,
            // 与 MineScreen 的 SettingsGroup 保持一致：start/end 置 0 保持左边缘对齐，
            // bottom 10dp 避免小标题压在卡片上
            insideMargin = PaddingValues(bottom = 10.dp),
        )
        content()
    }
}

/** 应用图标：有真实图标就裁圆角显示，取不到则用首字母兜底 */
@Composable
private fun AboutAppIcon(bitmap: ImageBitmap?, appName: String, size: Dp) {
    val shape = RoundedCornerShape(Radius.xxl)
    if (bitmap != null) {
        Image(
            bitmap = bitmap,
            contentDescription = null,
            modifier = Modifier
                .size(size)
                .clip(shape),
        )
    } else {
        Box(
            modifier = Modifier
                .size(size)
                .clip(shape)
                .background(MiuixPrimary),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                text = appName.take(1),
                color = Color.White,
                fontWeight = FontWeight.Bold,
                fontSize = (size.value * 0.42f).sp,
                style = glyphBadgeStyle(),
            )
        }
    }
}

/**
 * 入口行：标题 + 可选右侧摘要 + 箭头（**不带左图标**：关于页条目少且语义已由标题表达，
 * 与偏好设置页同走纯文字行）。
 *
 * 字体对齐「我的」页/设置行口径：标题 17sp Medium（bodyLarge 档本身 16sp/400，需 copy 收口）、
 * 摘要 14sp 灰字、箭头 20dp、左右 20/16dp。
 */
@Composable
private fun AboutEntryRow(
    title: String,
    endText: String? = null,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(role = Role.Button, onClick = onClick)
            // 上下 16dp 与「我的」页/偏好设置页同规格：组内不画分隔线，靠行高与留白分行
            .padding(start = 20.dp, end = 16.dp, top = 16.dp, bottom = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, fontWeight = FontWeight.Medium),
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (!endText.isNullOrBlank()) {
            Text(
                text = endText,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    // 摘要限宽，避免「版本 · 日期」把标题挤出边界
                    .widthIn(max = 150.dp)
                    .padding(start = 8.dp),
            )
        }
        Icon(
            imageVector = MiuixIcons.ChevronForward,
            contentDescription = null,
            tint = TextSecondary,
            modifier = Modifier
                .padding(start = 6.dp)
                .size(20.dp),
        )
    }
}

/** 应用图标转位图（取不到时 null）。单语言应用，读一次即终值，故豁免配置态资源检查。
 *  关于页身份区与「检查更新」子页的状态卡共用同一取图逻辑。 */
@SuppressLint("LocalResourceConfiguration")
internal fun appIconBitmap(context: Context): ImageBitmap? {
    val drawable = try {
        context.packageManager.getApplicationIcon(context.packageName)
    } catch (_: Exception) {
        context.applicationInfo.icon
            .takeIf { it != 0 }
            ?.let { id -> runCatching { context.getDrawable(id) }.getOrNull() }
    }
    if (drawable == null) return null
    val size = maxOf(drawable.intrinsicWidth, drawable.intrinsicHeight, 1)
    val bitmap = createBitmap(size, size)
    val canvas = Canvas(bitmap)
    drawable.setBounds(0, 0, size, size)
    drawable.draw(canvas)
    return cropBitmapToOpaque(bitmap).asImageBitmap()
}

/** 裁掉 AdaptiveIcon 画布四周透明区域，避免图标显得过小 */
private fun cropBitmapToOpaque(source: Bitmap): Bitmap {
    val width = source.width
    val height = source.height
    if (width <= 0 || height <= 0) return source
    val pixels = IntArray(width * height)
    source.getPixels(pixels, 0, width, 0, 0, width, height)
    var minX = width
    var minY = height
    var maxX = -1
    var maxY = -1
    var index = 0
    for (y in 0 until height) {
        for (x in 0 until width) {
            if (pixels[index] ushr 24 != 0) {
                if (x < minX) minX = x
                if (x > maxX) maxX = x
                if (y < minY) minY = y
                if (y > maxY) maxY = y
            }
            index++
        }
    }
    if (maxX < minX || maxY < minY) return source
    val croppedWidth = maxX - minX + 1
    val croppedHeight = maxY - minY + 1
    if (croppedWidth == width && croppedHeight == height) return source
    return Bitmap.createBitmap(source, minX, minY, croppedWidth, croppedHeight)
}

/** 致谢项目名的链接色：统一走主题主色 */
private val ThanksLinkColor = MiuixPrimary

/**
 * 致谢项目单项：左侧项目名、右侧作者，整行可点开仓库。
 */
@Composable
private fun ThanksItem(
    item: OpenSourceItem,
    uriHandler: androidx.compose.ui.platform.UriHandler,
) {
    val linked = item.url.isNotBlank()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(
                if (linked) {
                    Modifier.clickable { uriHandler.openUri(item.url) }
                } else {
                    Modifier
                }
            )
            .padding(vertical = 5.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = item.name,
            fontSize = 13.sp,
            fontWeight = FontWeight.Medium,
            // 有链接才用链接色：链接色 + 可点 = 链接；无链接保持正文色
            color = if (linked) ThanksLinkColor else MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (item.author.isNotBlank()) {
            Text(
                text = item.author,
                fontSize = 11.sp,
                color = TextSecondary,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                textAlign = TextAlign.End,
                modifier = Modifier.padding(start = 10.dp),
            )
        }
    }
}
