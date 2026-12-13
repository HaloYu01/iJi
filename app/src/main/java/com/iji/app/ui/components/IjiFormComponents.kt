package com.iji.app.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.DpSize
import androidx.compose.ui.unit.dp
import com.iji.app.data.model.Category
import com.iji.app.ui.theme.IjiIconSize
import com.iji.app.ui.theme.MiuixPrimary
import com.iji.app.ui.theme.Radius
import com.iji.app.ui.theme.TextSecondary
import com.kyant.capsule.ContinuousRoundedRectangle
import top.yukonga.miuix.kmp.basic.Button
import top.yukonga.miuix.kmp.basic.ButtonColors
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.basic.TextFieldDefaults
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ChevronBackward
import top.yukonga.miuix.kmp.icon.extended.ChevronForward

/**
 * 分组卡片的**组标题**：卡片外的一行 12sp 次要色文字（如「账户信息」「余额」）。
 *
 * 与卡片内的字段名（14sp onSurface）形成明确的两级层级 ——
 * 之前分组标题、字段名、帮助说明全用同一个 12sp 灰字，视觉上是一堵灰墙。
 */
@Composable
fun IjiFormSectionTitle(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        modifier = modifier.padding(start = 4.dp, bottom = 6.dp),
        style = MaterialTheme.typography.bodySmall,
        color = TextSecondary,
    )
}

/**
 * 表单分组卡片：圆角对齐全站（[Radius.sheet]），底色用 surface。
 *
 * 组内多行之间用 [IjiFormDivider] 分隔，形成 iOS/设置页那种"一张卡里几行"的结构，
 * 比"每个字段自带一个输入框底色"更容易扫读分组。
 */
@Composable
fun IjiFormCard(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column(
        modifier = modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.sheet))
            .background(MaterialTheme.colorScheme.surface),
        content = content,
    )
}

/** 组内发丝线：左侧留 16dp 对齐文字起点（图标列之后的缩进由调用方自己给） */
@Composable
fun IjiFormDivider(startPadding: androidx.compose.ui.unit.Dp = 16.dp) {
    HorizontalDivider(
        modifier = Modifier.padding(start = startPadding),
        thickness = 0.5.dp,
        color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.10f),
    )
}

/**
 * 表单里统一的「开关行」：左标题 + 说明，右开关。
 *
 * 此前同一形态在 [com.iji.app.ui.add.AddTransactionSheet]（MarkSwitchRow）与
 * 添加账户页各写一份，样式已经开始漂移（一个用 onSurface、一个用默认色）。
 * 收敛到一处后，两个页面的开关行完全一致。
 *
 * @param title 主标题（如「计入净资产」）
 * @param desc  副说明（可空）
 * @param enabled false = 整行禁用：开关不可拨、文字变淡。用于前置条件不满足时
 *   如实呈现「暂不生效」（如 AI 未配置时 AI 功能的子开关），而不是摆一个拨了也没用的开关
 * @param titleStyle 标题样式覆盖：默认 14sp/400 紧凑表单口径；设置类页面传
 *   行标准样式（17sp Medium）覆盖，见 AiBookkeepingScreen
 * @param descStyle 说明样式覆盖：默认 13sp；设置类页面传 14sp（bodyMedium）对齐设置行摘要
 */
@Composable
fun IjiSwitchRow(
    title: String,
    desc: String?,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    titleStyle: TextStyle? = null,
    descStyle: TextStyle? = null,
) {
    Row(
        modifier = modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                title,
                style = titleStyle ?: MaterialTheme.typography.bodyMedium,
                color = if (enabled) {
                    MaterialTheme.colorScheme.onSurface
                } else {
                    MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                },
            )
            if (!desc.isNullOrBlank()) {
                Spacer(Modifier.height(2.dp))
                Text(
                    desc,
                    style = descStyle ?: MaterialTheme.typography.bodySmall,
                    color = TextSecondary.copy(alpha = if (enabled) 1f else 0.5f),
                )
            }
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            enabled = enabled,
            colors = ijiSwitchColors(),
            modifier = Modifier.padding(start = 8.dp),
        )
    }
}

/**
 * 表单里统一的「分类胶囊」：**换行铺满**的一排小圆角标签，单选。
 *
 * 用 [FlowRow] 而不是横向 LazyRow：分类只有 8 项，横向滚动会把最后几项藏在屏幕外
 * （右缘硬切、没有可滚动的暗示），换行则一次全部可见。
 *
 * 点击区统一兜到 48dp（外层 [heightIn]），胶囊本身的视觉高度保持紧凑 ——
 * 背景与文字放在内层，两者分离才能做到"点得准但不变高"。
 *
 * @param items    选项
 * @param selected 当前选中项；传 null 表示"这一排没有选中任何项"（如二级分类在父级被选中时）
 * @param onSelect 选中回调
 * @param labelOf  选项文案
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun <T> IjiCategoryChips(
    items: List<T>,
    selected: T?,
    onSelect: (T) -> Unit,
    labelOf: (T) -> String,
    modifier: Modifier = Modifier,
) {
    FlowRow(
        modifier = modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalArrangement = Arrangement.spacedBy(0.dp),
    ) {
        items.forEach { item ->
            val isSelected = item == selected
            // 点击热区 = 可见胶囊 = 波纹范围：三者重合才不会「点透明区也选中、波纹与胶囊错位」；
            // 高度取 40dp 对齐项目 chip 观感（48dp 触控规范让位于用户定的视觉高度）
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(Radius.xxl))
                    .clickable { onSelect(item) },
                contentAlignment = Alignment.Center,
            ) {
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(Radius.xxl))
                        .background(
                            if (isSelected) MiuixPrimary.copy(alpha = 0.15f)
                            else MaterialTheme.colorScheme.surface,
                        )
                        .padding(horizontal = 12.dp, vertical = 10.dp),
                ) {
                    Text(
                        labelOf(item),
                        color = if (isSelected) MiuixPrimary else TextSecondary,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                    )
                }
            }
        }
    }
}

/**
 * 主按钮统一配色：主题主色底 + 白字，禁用态同色降透明度。
 * [IjiPrimaryButton] 与直接调 Miuix `Button` 的主操作共用；主操作是全局强调位，
 * 统一取主题主色，不再有第二颗蓝。
 */
@Composable
fun ijiPrimaryButtonColors(
    containerColor: Color = MiuixPrimary,
): ButtonColors = ButtonDefaults.buttonColorsPrimary().copy(
    color = containerColor,
    disabledColor = containerColor.copy(alpha = 0.4f),
    contentColor = Color.White,
    disabledContentColor = Color.White.copy(alpha = 0.7f),
)

/**
 * 主要操作按钮（页面底部的主按钮，如「创建账户」「保存修改」）。
 *
 * 统一三件事：形状与聚焦描边一致（[ijiButtonFocusRing]）、水波纹与按压缩放由主题层
 * `LocalIndication` 提供、禁用态由调用方自己控制。
 *
 * @param text    按钮文案
 * @param onClick 点击回调
 * @param enabled 是否可点（提交中置 false，防连点）
 * @param containerColor 按钮底色（默认统一蓝，危险操作可传 error 红）
 */
@Composable
fun IjiPrimaryButton(
    text: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    containerColor: Color = MiuixPrimary,
    /** 形状覆盖：null = 组件默认圆角；胶囊按钮传 [Radius.pill] */
    cornerRadius: Dp? = null,
    /** 文字与禁用底色覆盖：浅色染底按钮需要深色文字时用（null = 保持深底白字默认） */
    contentColor: Color? = null,
    disabledContentColor: Color? = null,
    disabledContainerColor: Color? = null,
) {
    val radius = cornerRadius ?: ButtonDefaults.CornerRadius
    val baseColors = ijiPrimaryButtonColors(containerColor)
    val colors = if (contentColor == null && disabledContentColor == null && disabledContainerColor == null) {
        baseColors
    } else {
        baseColors.copy(
            contentColor = contentColor ?: baseColors.contentColor,
            disabledContentColor = disabledContentColor ?: baseColors.disabledContentColor,
            disabledColor = disabledContainerColor ?: baseColors.disabledColor,
        )
    }
    Button(
        onClick = onClick,
        enabled = enabled,
        // Miuix 的 Button 默认用 secondaryVariant（浅灰）作底色，**禁用态与可用态的差别
        // 只有一点点灰度**，主操作按钮看起来永远像不可点。主按钮改用 primary 配色，
        // 禁用态落到 disabledPrimaryButton，一眼能看出「现在能不能点」。
        colors = colors,
        cornerRadius = radius,
        modifier = modifier.ijiButtonFocusRing(
            shape = ContinuousRoundedRectangle(radius),
        ),
    ) {
        // Miuix 的 Button 不会把 ButtonColors.contentColor 透给 Text，必须显式给色
        Text(
            text = text,
            color = if (enabled) {
                contentColor ?: Color.White
            } else {
                disabledContentColor ?: Color.White.copy(alpha = 0.7f)
            },
            fontWeight = FontWeight.Medium,
        )
    }
}

/**
 * 表单输入框：聚焦有明确交互提示（主色描边 + 底色加深），失焦为发丝线边界。
 *
 * 为什么自画底色与描边：Miuix 的 TextField 内部背景在这套主题下画不出来（实测纯白），
 * 聚焦描边宽度写死在组件内只能从颜色上抹掉——所以输入区的视觉锚点全部由外层控制。
 *
 * 此前唯一的反馈是底色 7%→12% 的透明度变化，在白色卡片上几乎不可感知——用户点输入栏
 * 看不到任何变化，不知道点没点上。现在：
 * - **聚焦**：主色 45% 的 1dp 描边亮起 + 底色加深（12%），「正在编辑这个字段」一目了然；
 * - **失焦**：保留 onSurface 6% 的发丝线边界，输入区在卡里可被发现（原来无边框时
 *   只有一层若隐若现的灰底，字段边界靠猜）；
 * - 两态都走 [animateColorAsState] 150ms 过渡，反馈是「亮起」而非「跳变」。
 *
 * 字段名不放这里 —— 用 `FieldLabel` 放在框外，这里只放**占位符**
 * （`useLabelAsPlaceholder`），避免浮动小字贴住输入值。
 *
 * @param placeholder 占位文字（输入后自动让位）
 */
@Composable
fun IjiFormTextField(
    value: String,
    onValueChange: (String) -> Unit,
    placeholder: String,
    modifier: Modifier = Modifier,
    keyboardOptions: KeyboardOptions = KeyboardOptions.Default,
    keyboardActions: KeyboardActions = KeyboardActions.Default,
) {
    var focused by remember { mutableStateOf(false) }
    val shape = RoundedCornerShape(14.dp)
    // 底色由外层自己画：Miuix 的 TextField 内部背景在这套主题下画不出来（实测纯白），
    // 而"输入区"是去掉描边后唯一的视觉锚点，必须可控。
    val background by animateColorAsState(
        targetValue = MaterialTheme.colorScheme.onSurface.copy(alpha = if (focused) 0.12f else 0.07f),
        animationSpec = tween(150),
        label = "fieldBackground",
    )
    val borderColor by animateColorAsState(
        targetValue = if (focused) {
            MiuixPrimary.copy(alpha = 0.45f)
        } else {
            MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f)
        },
        animationSpec = tween(150),
        label = "fieldBorder",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(background)
            .border(1.dp, borderColor, shape),
    ) {
        TextField(
            value = value,
            onValueChange = onValueChange,
            modifier = Modifier
                .fillMaxWidth()
                .onFocusChanged { focused = it.isFocused },
            colors = TextFieldDefaults.textFieldColors(
                backgroundColor = Color.Transparent,
                labelColor = TextSecondary,
                // 透明 = 聚焦时那圈 1.5dp 描边不可见（宽度写死在组件内，只能从颜色上抹掉）
                borderColor = Color.Transparent,
            ),
            // Miuix 的光标颜色默认跟随 colors.borderColor——上面把边框设成了透明，
            // 不显式给光标颜色的话，聚焦后光标也是透明的（「没有光标定位」的根源）
            cursorBrush = SolidColor(MiuixPrimary),
            // 左右 14dp：文字与色块边缘留白；上下 12dp：输入值上下留白均匀
            insideMargin = DpSize(14.dp, 12.dp),
            label = placeholder,
            useLabelAsPlaceholder = true,
            keyboardOptions = keyboardOptions,
            keyboardActions = keyboardActions,
        )
    }
}

/** 分类已删除 / 模型给了目录外词时的占位行颜色（与未分类同灰） */
private const val CATEGORY_PLACEHOLDER_COLOR = 0xFF9CA3AF

/**
 * 两级分类选择弹窗（与自动记账「分类规则」的选择弹窗同款交互）：
 * 一级行有子分类时显示箭头进下一层，无子分类点击直接选中；二级里可「记到父分类」。
 *
 * [options] 传该收支方向的全部候选（含现值兜底行）；[current] 按分类**名字**匹配选中态，
 * 调用方自行落值。层级状态由本组件管理，每次打开都从一级开始。
 */
@Composable
fun IjiCategoryPickerDialog(
    show: Boolean,
    options: List<Category>,
    current: String,
    onDismiss: () -> Unit,
    onSelect: (Category) -> Unit,
) {
    // remember(show)：每次打开重建，层级天然复位到一级
    var parent by remember(show) { mutableStateOf<Category?>(null) }
    val rootParents = remember(options) { options.filter { it.parentId == null } }
    val children = remember(options, parent) {
        parent?.let { p -> options.filter { it.parentId == p.id } }.orEmpty()
    }
    IjiDialog(
        show = show,
        onDismissRequest = onDismiss,
        // 下钻后标题就是父分类名，层级关系不用再靠额外文字解释
        title = parent?.name ?: "选择分类",
        showDismiss = false,
        confirmText = "关闭",
        onConfirm = onDismiss,
    ) {
        // 委托属性不能 smart cast，先落到局部值再分支
        val parentState = parent
        if (rootParents.isEmpty() && parentState == null) {
            Text(
                "这一类还没有分类，先到「分类管理」里新建。",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                modifier = Modifier.padding(vertical = 16.dp),
            )
            return@IjiDialog
        }
        // 二级多出「返回」与「记到父分类」两行，高度按实际行数收缩
        val rowCount = if (parentState == null) rootParents.size else children.size + 2
        LazyColumn(
            Modifier
                .fillMaxWidth()
                .height((rowCount.coerceIn(3, 7) * 52).dp),
        ) {
            if (parentState == null) {
                items(rootParents, key = { it.id.ifBlank { "placeholder" } }) { option ->
                    val hasChildren = options.any { it.parentId == option.id }
                    CategoryPickerOptionRow(
                        category = option,
                        label = option.name,
                        selected = option.name == current,
                        showChevron = hasChildren,
                        onClick = {
                            if (hasChildren) parent = option else onSelect(option)
                        },
                    )
                }
            } else {
                item(key = "back") {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 44.dp)
                            .clip(RoundedCornerShape(Radius.md))
                            .clickable { parent = null }
                            .padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(
                            MiuixIcons.ChevronBackward,
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier.size(16.dp),
                        )
                        Spacer(Modifier.width(6.dp))
                        Text(
                            "全部分类",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                    }
                }
                item(key = "self") {
                    CategoryPickerOptionRow(
                        category = parentState,
                        label = "记到「${parentState.name}」",
                        selected = parentState.name == current,
                        showChevron = false,
                        onClick = { onSelect(parentState) },
                    )
                }
                items(children, key = { it.id }) { option ->
                    CategoryPickerOptionRow(
                        category = option,
                        label = option.name,
                        selected = option.name == current,
                        showChevron = false,
                        onClick = { onSelect(option) },
                    )
                }
            }
        }
    }
}

/** 分类选项行：一级行有子分类时显示箭头（进下一层），可选项用勾表示当前值。 */
@Composable
private fun CategoryPickerOptionRow(
    category: Category,
    label: String,
    selected: Boolean,
    showChevron: Boolean,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.md))
            .background(if (selected) MiuixPrimary.copy(alpha = 0.08f) else Color.Transparent)
            .clickable(onClick = onClick)
            .padding(horizontal = 8.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryIconImage(
            name = category.name,
            color = Color(category.color),
            size = IjiIconSize.Compact,
            categoryId = category.id.takeIf { it.isNotBlank() },
        )
        Spacer(Modifier.width(10.dp))
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (selected) MiuixPrimary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        when {
            selected -> Icon(
                Icons.Default.Check,
                contentDescription = null,
                tint = MiuixPrimary,
                modifier = Modifier.size(18.dp),
            )
            showChevron -> Icon(
                MiuixIcons.ChevronForward,
                contentDescription = null,
                tint = TextSecondary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}
