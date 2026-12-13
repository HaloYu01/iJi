package com.iji.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Person
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import coil3.compose.AsyncImage
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import com.iji.app.ai.AiConfig
import com.iji.app.data.model.Currency
import com.iji.app.ui.components.IjiSettingSwitch
import com.iji.app.ui.components.IjiSettingValue
import com.iji.app.ui.components.IjiSettingsDropdownRow
import com.iji.app.ui.components.IjiSettingsRow
import com.iji.app.ui.components.IjiTrailingIcon
import com.iji.app.ui.components.TimePickerDialog
import com.iji.app.ui.components.formatTime
import com.iji.app.ui.mine.CheckItem
import com.iji.app.ui.mine.CheckStatus
import com.iji.app.ui.theme.MiuixPrimary
import com.kyant.capsule.ContinuousRoundedRectangle
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.basic.ArrowRight

/**
 * 开局引导页专属配色：对齐 Nexio 引导（HyperOS 激活页）的无彩色基调——
 * 浅蓝流光底 + 白卡 + 黑字，蓝色只用于选中态与流程强调；淡态全靠透明度，不引入灰阶或语义色。
 */
internal object OnboardingPalette {
    val Blue: Color = MiuixPrimary

    /** 头像环渐变的深端：同色系暗档（= M3 onPrimaryContainer） */
    val BlueDeep: Color = Color(0xFF0A4B9E)

    val Black: Color = Color.Black
    val White: Color = Color.White

    /** 页面大标题与主按钮文字：90% 黑（Nexio 引导标题色） */
    val Title: Color = Color(0xE6000000)

    /** 说明/提示文字：40% 黑（Nexio SummaryColor） */
    val Summary: Color = Color(0x66000000)

    /** 蓝的透明度家族：填充 / 选中底 / 描边 */
    val FaintBlue: Color = Blue.copy(alpha = 0.14f)
    val SofterBlue: Color = Blue.copy(alpha = 0.06f)
    val BorderBlue: Color = Blue.copy(alpha = 0.32f)

    /** 中性发丝线与阴影：卡片与描边不再带蓝，对齐白卡基调 */
    val Hairline: Color = Color(0x1A000000)
    val Shadow: Color = Color(0x33000000)

    /** AI 测试失败提示红：结果行的错误档专用（对齐 Nexio 测试行的 error 色） */
    val Error: Color = Color(0xFFD93025)
}

private val CardShape = ContinuousRoundedRectangle(20.dp)
private val RowShape = ContinuousRoundedRectangle(16.dp)

/**
 * 每步开头的「激活页头图」，对齐 Nexio 引导的居中插图区：徽章占住插图位（播一次停稳），
 * 下方是居中的大标题与说明。三段编排时序：徽章弹入（0ms）→ 图标旋入（90ms）→ 文字上浮（180ms）。
 *
 * @param enterKey 步骤页标识；< 0 表示交叉切出的旧页或恢复态，保持静止不播
 */
@Composable
internal fun StepHero(meta: OnboardingStepMeta, enterKey: Int = -1) {
    val animate = enterKey >= 0
    val badgeIn = remember(enterKey) { Animatable(if (animate) 0f else 1f) }
    val iconIn = remember(enterKey) { Animatable(if (animate) 0f else 1f) }
    val textIn = remember(enterKey) { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(enterKey) {
        if (!animate) return@LaunchedEffect
        // 徽章带轻微过冲地长大，图标随后旋入摆正，最后文字从下方浮上来
        launch { badgeIn.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 280f)) }
        delay(90)
        launch { iconIn.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 320f)) }
        delay(90)
        textIn.animateTo(1f, tween(340, easing = FastOutSlowInEasing))
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 2.dp, bottom = 14.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(72.dp)
                .graphicsLayer {
                    alpha = badgeIn.value
                    val s = 0.55f + 0.45f * badgeIn.value
                    scaleX = s
                    scaleY = s
                },
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = meta.icon,
                contentDescription = null,
                tint = OnboardingPalette.Blue,
                modifier = Modifier
                    .size(64.dp)
                    .graphicsLayer {
                        val p = iconIn.value
                        alpha = p
                        rotationZ = -26f * (1f - p)
                        val s = 0.55f + 0.45f * p
                        scaleX = s
                        scaleY = s
                    },
            )
        }
        Spacer(Modifier.height(16.dp))
        Column(
            modifier = Modifier
                .graphicsLayer {
                    alpha = textIn.value
                    translationY = (1f - textIn.value) * 14.dp.toPx()
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Text(
                text = meta.title,
                color = OnboardingPalette.Title,
                fontSize = 32.sp,
                lineHeight = 42.sp,
                fontWeight = FontWeight.Medium,
                textAlign = TextAlign.Center,
            )
            meta.badge?.let { badge ->
                Spacer(Modifier.height(8.dp))
                Box(
                    modifier = Modifier
                        .clip(CircleShape)
                        .background(OnboardingPalette.FaintBlue)
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                ) {
                    Text(
                        text = badge,
                        color = OnboardingPalette.Blue,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
            // desc 只在配置了说明文案时渲染（配置步骤已全部留空压缩到一屏，完成页保留）
            meta.desc.takeIf { it.isNotBlank() }?.let { desc ->
                Spacer(Modifier.height(8.dp))
                Text(
                    text = desc,
                    color = OnboardingPalette.Summary,
                    fontSize = 14.sp,
                    lineHeight = 20.sp,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 16.dp),
                )
            }
        }
    }
}

/**
 * 分组白卡：squircle + 发丝线边界 + 极淡的蓝色柔和投影，激活页里承载表单的「面」。
 *
 * 卡身零留白、卡内零 spacing（全卡对齐设置页 Section）：行组件靠自带上/下 16dp
 * 留白与相邻行衔接（水波纹因此铺到卡片上下边界），非行内容（FieldLabel/输入/
 * 滑杆等）各自带 padding 分行，文字左缘仍统一 20dp。
 */
@Composable
internal fun StepGroup(content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .shadow(
                elevation = 14.dp,
                shape = CardShape,
                ambientColor = OnboardingPalette.Shadow,
                spotColor = OnboardingPalette.Shadow,
            )
            .clip(CardShape)
            .background(OnboardingPalette.White.copy(alpha = 0.78f)),
        content = content,
    )
}

/**
 * 卡片内部的字段标题：与行内容一起对齐 20dp 左缘（设置页卡内边距规格）。
 * 自带底部 10dp（与后续内容的间隙）；卡首调用自补 top 16dp，行后调用不加 top
 * （上一行的 16dp 底距就是行距，对齐设置页节奏）。
 */
@Composable
internal fun FieldLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        color = OnboardingPalette.Black,
        fontSize = 14.sp,
        fontWeight = FontWeight.SemiBold,
        modifier = modifier
            .padding(horizontal = 20.dp)
            .padding(bottom = 10.dp),
    )
}

@Composable
internal fun StepHint(text: String) {
    Text(
        text,
        color = OnboardingPalette.Summary,
        fontSize = 13.sp,
        lineHeight = 19.sp,
        modifier = Modifier
            .padding(horizontal = 20.dp)
            .padding(top = 4.dp, bottom = 16.dp),
    )
}

/** 周开始日取值文案：与偏好设置页同口径（1 → 周一，6 → 周六，7 → 周日）。 */
private fun weekStartLabel(day: Int) = when (day) {
    6 -> "周六"
    7 -> "周日"
    else -> "周一"
}

/**
 * 行内输入行（Nexio SettingInputRow 同构）：左标签、右输入同一行，输入右对齐。
 * 无填充框无描边——设置页没有「框里套字」的样式，文字直接落在分组白卡这一层。
 *
 * [masked] 为 true 时默认掩码，明文只在输入/粘贴过程中出现，停手 2 秒后回掩码
 * （密钥核对刚敲进去的几位足够，又不必长时间明文暴露）。
 *
 * 配色参数默认走引导页固定浅色基调；主题化页面（AI 配置页）传 MaterialTheme
 * 色值复用同一行式结构，保证两处形态逐像素一致。
 */
@Composable
internal fun InputFieldRow(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    masked: Boolean = false,
    labelColor: Color = OnboardingPalette.Title,
    inputColor: Color = OnboardingPalette.Title,
    hintColor: Color = OnboardingPalette.Summary,
    cursorColor: Color = OnboardingPalette.Blue,
) {
    var typingVisible by remember { mutableStateOf(false) }
    var typingTick by remember { mutableIntStateOf(0) }
    LaunchedEffect(typingTick) {
        if (typingVisible) {
            delay(2000)
            typingVisible = false
        }
    }
    val visible = !masked || typingVisible
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 14.dp),
    ) {
        Text(
            label,
            color = labelColor,
            fontSize = 16.sp,
            modifier = Modifier.weight(1f),
        )
        BasicTextField(
            value = value,
            onValueChange = {
                onValueChange(it)
                if (masked) {
                    typingVisible = true
                    typingTick++
                }
            },
            singleLine = true,
            textStyle = TextStyle(
                color = inputColor,
                fontSize = 16.sp,
                textAlign = TextAlign.End,
            ),
            cursorBrush = SolidColor(cursorColor),
            visualTransformation = if (visible) {
                VisualTransformation.None
            } else {
                PasswordVisualTransformation()
            },
            keyboardOptions = KeyboardOptions(autoCorrectEnabled = false),
            modifier = Modifier.fillMaxWidth(0.62f),
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterEnd) {
                    if (value.isEmpty()) {
                        Text(
                            hint,
                            color = hintColor,
                            fontSize = 14.sp,
                            textAlign = TextAlign.End,
                        )
                    }
                    inner()
                }
            },
        )
    }
}

/** 32dp 圆形小按钮：淡蓝底 + 主蓝符号，用于步进器与清除。 */
@Composable
internal fun SmallButton(
    text: String,
    contentDescription: String? = null,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .size(30.dp)
            .clip(CircleShape)
            .background(OnboardingPalette.FaintBlue)
            // 纯符号按钮没有可读文本，必须补无障碍描述，否则读屏只会念出符号
            .then(
                if (contentDescription != null) {
                    Modifier.semantics { this.contentDescription = contentDescription }
                } else {
                    Modifier
                },
            )
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = OnboardingPalette.Blue,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/**
 * 主题三选一：同一个 Row 里的三张独立卡片，缩略图在上、文字在卡片内下方。
 * 选中 = 黑描边 + 实白底 + 标题加粗；缩略图按明暗分别绘制导航行 / 正文行 / 卡片块。
 */
@Composable
internal fun ThemeCards(theme: String, onSelect: (String) -> Unit, modifier: Modifier = Modifier) {
    Row(
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        modifier = modifier,
    ) {
        listOf(
            "system" to "跟随系统",
            "light" to "浅色",
            "dark" to "深色",
        ).forEach { (value, label) ->
            ThemeCard(
                label = label,
                dark = value == "dark",
                half = value == "system",
                selected = theme == value,
                onClick = { onSelect(value) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun ThemeCard(
    label: String,
    dark: Boolean,
    half: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val background by animateColorAsState(
        targetValue = if (selected) OnboardingPalette.White else OnboardingPalette.White.copy(alpha = 0.72f),
        animationSpec = tween(180),
        label = "themeCardBackground",
    )
    val border by animateColorAsState(
        targetValue = if (selected) OnboardingPalette.Black else OnboardingPalette.Hairline,
        animationSpec = tween(180),
        label = "themeCardBorder",
    )
    Column(
        modifier = modifier
            .clip(RowShape)
            .border(1.5.dp, border, RowShape)
            .background(background)
            .clickable(onClick = onClick)
            .padding(horizontal = 10.dp, vertical = 10.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(46.dp)
                .clip(ContinuousRoundedRectangle(12.dp))
                // 「跟随系统」的预览左右对半劈开：左浅右深直接表达「跟着系统变」的语义
                .background(if (dark) OnboardingPalette.Black else OnboardingPalette.White)
                .border(
                    1.dp,
                    if (dark) OnboardingPalette.Black.copy(alpha = 0.25f) else OnboardingPalette.Hairline,
                    ContinuousRoundedRectangle(12.dp),
                )
                .padding(8.dp),
        ) {
            if (half) {
                Row(modifier = Modifier.fillMaxSize()) {
                    MiniThemeContent(
                        dark = false,
                        modifier = Modifier.weight(1f).fillMaxSize().background(OnboardingPalette.White),
                    )
                    MiniThemeContent(
                        dark = true,
                        modifier = Modifier.weight(1f).fillMaxSize().background(OnboardingPalette.Black),
                    )
                }
            } else {
                MiniThemeContent(dark = dark, modifier = Modifier.fillMaxSize())
            }
        }
        Spacer(Modifier.height(8.dp))
        Text(
            label,
            color = OnboardingPalette.Title,
            fontSize = 13.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
        )
    }
}

/** 迷你屏幕预览的内容条：蓝导航行 + 内容行 + 卡片块，「跟随系统」卡左右两半各绘一份。 */
@Composable
private fun MiniThemeContent(dark: Boolean, modifier: Modifier = Modifier) {
    // 迷你屏幕预览里的三种「内容色」：深色档的条与块在黑底上必须比浅色档更亮才看得清
    //（半宽预览里尤其明显，低对比时整半看起来就是一块空黑）
    val previewLineStrong =
        if (dark) OnboardingPalette.White.copy(alpha = 0.65f) else OnboardingPalette.Black.copy(alpha = 0.35f)
    val previewBlock =
        if (dark) OnboardingPalette.White.copy(alpha = 0.18f) else OnboardingPalette.Black.copy(alpha = 0.06f)
    Column(
        modifier = modifier.padding(horizontal = 5.dp),
        // 4+3+4+3+16 = 30dp：恰好填满预览内容区（46dp - 上下 padding），多 1dp 都会被裁掉
        verticalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        Box(
            Modifier
                .fillMaxWidth(0.70f)
                .height(4.dp)
                .clip(CircleShape)
                .background(OnboardingPalette.Blue),
        )
        Box(
            Modifier
                .fillMaxWidth(0.50f)
                .height(4.dp)
                .clip(CircleShape)
                .background(previewLineStrong),
        )
        Box(
            Modifier
                .fillMaxWidth()
                .height(16.dp)
                .clip(ContinuousRoundedRectangle(5.dp))
                .background(previewBlock),
        )
    }
}

// ── 1. 个性化 ──────────────────────────────────────────────────────────────

@Composable
internal fun StepPersonalize(
    draft: OnboardingDraft,
    update: ((OnboardingDraft) -> OnboardingDraft) -> Unit,
    onPickAvatar: () -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        // 一屏放下：主题/预算与昵称/头像并进同一张卡，省掉组间距
        StepGroup {
            FieldLabel("主题", modifier = Modifier.padding(top = 16.dp))
            ThemeCards(
                theme = draft.theme,
                onSelect = { value -> update { d -> d.copy(theme = value) } },
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 10.dp),
            )
            // 每月预算行：行式右对齐输入（IjiSettingsRow 同款 h20/v16），留空 = 不设预算
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            ) {
                Text(
                    "每月预算",
                    color = OnboardingPalette.Title,
                    fontSize = 16.sp,
                    modifier = Modifier.weight(1f),
                )
                BasicTextField(
                    value = draft.monthBudgetText,
                    onValueChange = { v ->
                        // 输入过程只放行数字与第一个小数点、至多两位小数，落盘时才解析成分
                        val cleaned = v.filter { it.isDigit() || it == '.' }.let { s ->
                            val dot = s.indexOf('.')
                            if (dot < 0) {
                                s.take(9)
                            } else {
                                s.substring(0, dot + 1) + s.substring(dot + 1).replace(".", "").take(2)
                            }
                        }
                        update { d -> d.copy(monthBudgetText = cleaned) }
                    },
                    singleLine = true,
                    textStyle = TextStyle(
                        color = OnboardingPalette.Title,
                        fontSize = 16.sp,
                        textAlign = TextAlign.End,
                    ),
                    cursorBrush = SolidColor(OnboardingPalette.Blue),
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
                    modifier = Modifier.width(130.dp),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterEnd) {
                            if (draft.monthBudgetText.isEmpty()) {
                                Text(
                                    "不设置",
                                    color = OnboardingPalette.Summary,
                                    fontSize = 14.sp,
                                )
                            }
                            inner()
                        }
                    },
                )
            }
            // 昵称行：行式右对齐输入，与预算行同节奏
            IjiSettingsRow(title = "昵称", titleColor = OnboardingPalette.Title) {
                BasicTextField(
                    value = draft.nickname,
                    onValueChange = { v -> update { d -> d.copy(nickname = v) } },
                    singleLine = true,
                    textStyle = TextStyle(
                        color = OnboardingPalette.Title,
                        fontSize = 16.sp,
                        textAlign = TextAlign.End,
                    ),
                    cursorBrush = SolidColor(OnboardingPalette.Blue),
                    modifier = Modifier.width(160.dp),
                    decorationBox = { inner ->
                        Box(contentAlignment = Alignment.CenterEnd) {
                            if (draft.nickname.isEmpty()) {
                                Text(
                                    "未设置",
                                    color = OnboardingPalette.Summary,
                                    fontSize = 14.sp,
                                )
                            }
                            inner()
                        }
                    },
                )
            }
            // 头像行走设置页行式：标题左、当前头像小图在行尾 + 前进箭头，整行可点；
            // 原来的「56dp 大圆环 + 填充框按钮」是框里套框的双层 chip
            IjiSettingsRow(
                title = "头像",
                // 引导页固定浅色白卡，深色系统主题下主题内容色会变白字：显式给引导页安全色
                titleColor = OnboardingPalette.Title,
                onClick = onPickAvatar,
            ) {
                Box(
                    modifier = Modifier
                        .size(36.dp)
                        .clip(CircleShape)
                        .background(OnboardingPalette.FaintBlue),
                    contentAlignment = Alignment.Center,
                ) {
                    if (draft.avatarUri.isNotBlank()) {
                        AsyncImage(
                            model = draft.avatarUri,
                            contentDescription = null,
                            modifier = Modifier.fillMaxSize().clip(CircleShape),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Rounded.Person,
                            contentDescription = null,
                            tint = OnboardingPalette.Blue,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
                Spacer(Modifier.width(8.dp))
                IjiTrailingIcon(MiuixIcons.Basic.ArrowRight)
            }
        }
    }
}

// ── 2. 记账口径 ────────────────────────────────────────────────────────────

@Composable
internal fun StepAccounting(
    draft: OnboardingDraft,
    update: ((OnboardingDraft) -> OnboardingDraft) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        StepGroup {
            IjiSettingsDropdownRow(
                title = "币种",
                options = Currency.all,
                selected = Currency.of(draft.currencyCode),
                onSelect = { update { d -> d.copy(currencyCode = it.code) } },
                label = { "${it.code} ${it.name}" },
                maxPanelHeight = 420.dp,
                // 引导页口径：滑动就是滚动、点按才选中（拖选容易滑过即误选）
                dragSelectEnabled = false,
            )
        }

        StepGroup {
            IjiSettingsDropdownRow(
                title = "每月从几号开始算",
                options = (1..28).toList(),
                selected = draft.monthStartDay,
                onSelect = { update { d -> d.copy(monthStartDay = it) } },
                label = { "$it 号" },
                maxPanelHeight = 420.dp,
                dragSelectEnabled = false,
            )
            IjiSettingsDropdownRow(
                title = "周开始日",
                options = listOf(1, 6, 7),
                selected = draft.weekStartDay,
                onSelect = { update { d -> d.copy(weekStartDay = it) } },
                label = { weekStartLabel(it) },
                dragSelectEnabled = false,
            )
            IjiSettingsDropdownRow(
                title = "小时制",
                options = listOf(true, false),
                selected = draft.is24Hour,
                onSelect = { update { d -> d.copy(is24Hour = it) } },
                label = { if (it) "24 小时制" else "12 小时制" },
                dragSelectEnabled = false,
            )
        }
    }
}

// ── 3. AI 服务 ─────────────────────────────────────────────────────────────

@Composable
internal fun StepAi(
    draft: OnboardingDraft,
    update: ((OnboardingDraft) -> OnboardingDraft) -> Unit,
    testing: Boolean,
    testMessage: String?,
    testOk: Boolean?,
    onTest: () -> Unit,
) {
    val provider = AiConfig.providers.firstOrNull { it.id == draft.aiProviderId } ?: AiConfig.providers.first()
    val isCustom = provider.id == "custom"
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        StepGroup {
            // 排版对齐 Nexio AI 功能页：服务商/模型/密钥全行式，行与行无缝衔接；
            // 预设服务商的接口地址由默认值兜底，只有「自定义」才露出行
            // maxPanelHeight 必传：服务商 6 项超过下拉默认上限，缺了会降级成滚轮弹窗
            IjiSettingsDropdownRow(
                title = "服务商",
                options = AiConfig.providers,
                selected = provider,
                onSelect = { next ->
                    update { d ->
                        d.copy(
                            aiProviderId = next.id,
                            aiUrl = if (next.id == "custom") "" else next.defaultUrl,
                            aiModel = if (next.id == "custom") "" else next.defaultModel,
                        )
                    }
                },
                label = { it.name },
                maxPanelHeight = 360.dp,
                dragSelectEnabled = false,
            )
            if (isCustom) {
                InputFieldRow(
                    label = "接口地址",
                    value = draft.aiUrl,
                    onValueChange = { update { d -> d.copy(aiUrl = it) } },
                    hint = "自定义服务必填",
                )
            }
            // 模型：内置候选走下拉（Nexio AI 页同构），只有「自定义」才露出输入框；
            // 服务商无内置候选（自定义）时下拉都不出现，直接手填
            if (provider.models.isEmpty()) {
                InputFieldRow(
                    label = "模型名称",
                    value = draft.aiModel,
                    onValueChange = { update { d -> d.copy(aiModel = it) } },
                    hint = "输入模型 ID",
                )
            } else {
                val modelIsCustom = draft.aiModel !in provider.models
                IjiSettingsDropdownRow(
                    title = "模型名称",
                    options = provider.models + listOf(AiConfig.MODEL_CUSTOM_LABEL),
                    selected = if (modelIsCustom) AiConfig.MODEL_CUSTOM_LABEL else draft.aiModel,
                    onSelect = { next ->
                        update { d ->
                            // 选回内置模型直接生效；选「自定义」清空，让输入框接手
                            d.copy(aiModel = if (next == AiConfig.MODEL_CUSTOM_LABEL) "" else next)
                        }
                    },
                    label = { it },
                    maxPanelHeight = 360.dp,
                    dragSelectEnabled = false,
                )
                if (modelIsCustom) {
                    InputFieldRow(
                        label = "模型名称",
                        value = draft.aiModel,
                        onValueChange = { update { d -> d.copy(aiModel = it) } },
                        hint = "输入模型 ID",
                    )
                }
            }
            InputFieldRow(
                label = "API Key",
                value = draft.aiKey,
                onValueChange = { update { d -> d.copy(aiKey = it) } },
                hint = "留空 = 不使用 AI",
                masked = true,
            )
            // 安抚文案随副标题删除后并入卡内（Nexio byokPrivacy 同位）
            Text(
                "密钥只保存在本机，不会上传到任何服务器",
                color = OnboardingPalette.Summary,
                fontSize = 13.sp,
                modifier = Modifier
                    .padding(horizontal = 20.dp)
                    .padding(top = 4.dp, bottom = 8.dp),
            )
            // 测试行（Nexio 连接测试卡同构）：左侧状态/完整报错，右侧蓝色胶囊按钮
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .padding(horizontal = 20.dp)
                    .padding(bottom = 16.dp),
            ) {
                val statusText = when {
                    testing -> "测试中…"
                    testOk == null -> "未测试"
                    testOk -> testMessage ?: "连接正常"
                    else -> testMessage ?: "连接失败"
                }
                val statusColor = when {
                    testOk == true -> OnboardingPalette.Blue
                    testOk == false -> OnboardingPalette.Error
                    else -> OnboardingPalette.Summary
                }
                Text(
                    statusText,
                    color = statusColor,
                    fontSize = 13.sp,
                    lineHeight = 18.sp,
                    maxLines = 4,
                    modifier = Modifier.weight(1f),
                )
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                    modifier = Modifier
                        .padding(start = 12.dp)
                        .clip(CircleShape)
                        .background(OnboardingPalette.FaintBlue)
                        .clickable { if (!testing) onTest() }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                ) {
                    if (testing) {
                        CircularProgressIndicator(
                            color = OnboardingPalette.Blue,
                            strokeWidth = 2.dp,
                            modifier = Modifier.size(14.dp),
                        )
                    }
                    Text(
                        text = if (testing) "测试中…" else "测试连接",
                        color = OnboardingPalette.Blue,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                    )
                }
            }
        }
    }
}

// ── 4. 权限 ────────────────────────────────────────────────────────────────

@Composable
internal fun StepPermissions(
    items: List<CheckItem>,
    onAction: (CheckItem) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        StepGroup {
            // 不再有「x/x 项就绪」进度行：授权状态直接读每行右侧文字，一屏更聚焦
            Column(modifier = Modifier.padding(top = 3.dp, bottom = 13.dp)) {
                items.forEach { item ->
                    PermissionRow(item = item, onAction = onAction)
                }
            }
        }
    }
}

@Composable
private fun PermissionRow(item: CheckItem, onAction: (CheckItem) -> Unit) {
    // 无需动作（已就绪）的行不可点，避免「点了没反应」
    val actionable = item.actionLabel != null
    // 设置页行式：无底色全宽行，v13 紧凑行高（原 v16 六行挤一屏偏松）
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = actionable) { onAction(item) }
            .padding(horizontal = 20.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            item.title,
            color = OnboardingPalette.Title,
            fontSize = 16.sp,
            modifier = Modifier.weight(1f),
        )
        val (label, color) = when (item.status) {
            // 表达从「状态腔」换成「动作腔」：一眼知道这一行还能不能动、去哪动
            CheckStatus.OK -> "已开启" to OnboardingPalette.Blue
            CheckStatus.WARN -> "去开启" to OnboardingPalette.Summary
            CheckStatus.SKIP -> "可选" to OnboardingPalette.Summary
        }
        Text(label, color = color, fontSize = 14.sp)
        if (actionable) {
            Spacer(Modifier.width(6.dp))
            // Miuix 行尾箭头：高度跟随正文字号，与右侧状态文字齐高
            IjiTrailingIcon(MiuixIcons.Basic.ArrowRight)
        }
    }
}

// ── 5. 提醒 ────────────────────────────────────────────────────────────────

@Composable
internal fun StepReminder(
    draft: OnboardingDraft,
    update: ((OnboardingDraft) -> OnboardingDraft) -> Unit,
    notificationReady: Boolean,
) {
    // 时刻走弹窗滚轮（时+分可自定义，12/24 小时制由 TimePickerDialog 内部转换显示），
    // 不再是整点下拉：分钟粒度会同步写进提醒排期
    var showTimePicker by remember { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        StepGroup {
            IjiSettingsRow(title = "每天提醒我记一笔") {
                IjiSettingSwitch(
                    checked = draft.reminderOn,
                    onCheckedChange = { update { d -> d.copy(reminderOn = it) } },
                )
            }
            // 打开后时刻选择平滑展开，而不是突然长出一行
            AnimatedVisibility(
                visible = draft.reminderOn,
                enter = expandVertically() + fadeIn(),
                exit = shrinkVertically() + fadeOut(),
            ) {
                IjiSettingsRow(
                    title = "提醒时刻",
                    onClick = { showTimePicker = true },
                ) {
                    IjiSettingValue(formatTime(draft.reminderHour * 60 + draft.reminderMinute, draft.is24Hour))
                }
            }
        }
    }
    TimePickerDialog(
        show = showTimePicker,
        initialHour = draft.reminderHour,
        initialMinute = draft.reminderMinute,
        is24Hour = draft.is24Hour,
        onDismiss = { showTimePicker = false },
        onConfirm = { h, m ->
            update { d -> d.copy(reminderHour = h, reminderMinute = m) }
        },
    )
}
