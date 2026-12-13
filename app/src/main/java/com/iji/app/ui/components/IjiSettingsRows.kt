package com.iji.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.takeOrElse
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.iji.app.ui.theme.LocalDimens
import com.iji.app.ui.theme.LocalSwitchAccent
import com.iji.app.ui.theme.Radius
import com.iji.app.ui.theme.TextSecondary
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.SmallTitle
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.basic.SwitchColors as MiuixSwitchColors
import top.yukonga.miuix.kmp.basic.SwitchDefaults as MiuixSwitchDefaults
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.basic.ArrowRight
import top.yukonga.miuix.kmp.icon.basic.ArrowUpDown

/**
 * 设置页的「小标题 + 卡片」分组，以及三种标准行（纯设置项 / 取值 / 开关）。
 *
 * 抽出来是为了让页面只描述**内容**：改一页设置不该再抄十遍
 * `Card + Row + Column(标题+副标题)`（偏好设置页原来 888 行，60% 是这层样板）。
 *
 * 视觉口径（与「我的」页一致，对齐 HyperOS 设置的无线分组）：
 * - 分组小标题距自己那张卡片 10dp，组与组之间由外层 `Arrangement.spacedBy(12.dp)` 给；
 * - 行内边距左右 20dp、上下 16dp（行高 60dp）；组内**不画分隔线**，靠行高与留白分行，
 *   [IjiSettingsDivider] 只保留为组内行间距的调用点占位。
 *
 * 单卡分组用它；「总开关独占一卡 + 子项各自成卡」的多卡分组走 [IjiSettingsGroup]。
 */
@Composable
fun IjiSettingsSection(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column {
        SmallTitle(text = title, insideMargin = PaddingValues(bottom = 10.dp))
        Card(
            modifier = Modifier.fillMaxWidth(),
            cornerRadius = Radius.xxl,
            colors = CardDefaults.defaultColors(MaterialTheme.colorScheme.surface),
        ) {
            Column(content = content)
        }
    }
}

/** 与 [IjiSettingsSection] 的卡完全同规格的单张设置卡片，供 [IjiSettingsGroup] 按样张粒度拼装 */
@Composable
fun IjiSettingsCard(content: @Composable ColumnScope.() -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = Radius.xxl,
        colors = CardDefaults.defaultColors(MaterialTheme.colorScheme.surface),
    ) {
        Column(content = content)
    }
}

/**
 * 「小标题 + 多张同级卡片」的设置分组（Nexio 课程提醒页样张的卡片粒度）：
 * 总开关独占一卡，随开关展开的子项各自成卡。标题距首卡 10dp（同 [IjiSettingsSection]），
 * 卡间距用全局 cardGap。
 */
@Composable
fun IjiSettingsGroup(
    title: String,
    content: @Composable ColumnScope.() -> Unit,
) {
    Column {
        SmallTitle(text = title, insideMargin = PaddingValues(bottom = 10.dp))
        // 卡间距只在卡片之间生效，别把小标题也编进 spacedBy——否则标题距首卡 = 10dp + cardGap，
        // 比单卡分组凭空多出一截（真机截图比对过）
        Column(
            verticalArrangement = Arrangement.spacedBy(LocalDimens.current.cardGap),
            content = content,
        )
    }
}

/**
 * 组内行间占位（画在行与行之间，别放在最后一行后面）。
 *
 * 不再画发丝线：亮暗两个模式下它都偏重，且 HyperOS 设置本身是无线分组。
 * 调用点全部保留，组内行与行之间靠 [IjiSettingsRow] 自带的上下内边距隔开；
 * 将来若要恢复分隔线，只需在这个函数里补 `Box(0.5dp, outline)`。
 */
@Composable
fun IjiSettingsDivider() = Unit

/**
 * 一行设置项。
 *
 * @param subtitle 补充说明，**只在标题不足以说清时**才给（尽量一行写完）
 * @param onClick  整行可点时为非空；开关行传 null，避免滑动误触
 * @param titleColor 标题色，默认随主题；仅危险操作行给红
 * @param titleSuffix 紧跟标题的小标记（如状态点 + 短词），不额外占行
 * @param trailing 右侧内容：[IjiSettingSwitch] / [IjiSettingValue] / 空
 */
@Composable
fun IjiSettingsRow(
    title: String,
    subtitle: String? = null,
    onClick: (() -> Unit)? = null,
    titleColor: Color = Color.Unspecified,
    titleSuffix: (@Composable () -> Unit)? = null,
    trailing: @Composable RowScope.() -> Unit = {},
) {
    val clickable = if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(clickable)
            // 组内无分隔线，行与行之间只剩两倍 vertical 留白：单行 16dp（行高 60dp，
            // 与 HyperOS 设置项同规格）；有副标题的两行内容本就高，给 12dp 即可
            .padding(horizontal = 20.dp, vertical = if (subtitle == null) 16.dp else 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // 行标题对齐 Nexio 设置行口径（17sp Medium）：bodyLarge 档本身只有 16sp/400，
                // 直接用会偏细，故在行组件统一收口，调用点不再逐个覆盖
                Text(
                    title,
                    style = MaterialTheme.typography.bodyLarge.copy(fontSize = 17.sp, fontWeight = FontWeight.Medium),
                    color = titleColor,
                    maxLines = 1,
                )
                if (titleSuffix != null) {
                    Spacer(Modifier.width(8.dp))
                    titleSuffix()
                }
            }
            if (subtitle != null) {
                Spacer(Modifier.height(2.dp))
                // 摘要对齐 Nexio 设置行 14sp 口径：bodySmall 档是 13sp，偏小一档
                Text(subtitle, style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
            }
        }
        trailing()
    }
}

/** 开关行尾：勾选态取全局开关颜色（偏好设置可切换），只在用户主动拨动时生效（整行不响应点击） */
@Composable
fun IjiSettingSwitch(checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Switch(checked = checked, onCheckedChange = onCheckedChange, colors = ijiSwitchColors())
}

/**
 * 全局开关色（Miuix Switch）：勾选态轨道取 [LocalSwitchAccent]（偏好设置「开关颜色」），
 * 未勾选 / 禁用态沿用 Miuix 默认灰。全 App 的 Miuix 开关统一走这里，别再各自传 colors。
 */
@Composable
fun ijiSwitchColors(): MiuixSwitchColors =
    MiuixSwitchDefaults.switchColors(checkedTrackColor = LocalSwitchAccent.current)

/** 取值行尾：当前值 + 箭头（纯展示，点击由整行承担）；[text] 为空时只留箭头；
 *  [valueColor] 只在状态需要表色时给（如 Shizuku「已就绪」绿字，Nexio 样张口径），默认次级灰 */
@Composable
fun IjiSettingValue(text: String? = null, chevron: Boolean = true, valueColor: Color = Color.Unspecified) {
    if (text != null) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyMedium,
            color = valueColor.takeOrElse { TextSecondary },
            modifier = Modifier.padding(start = 12.dp),
        )
    }
    if (chevron) {
        Spacer(Modifier.width(8.dp))
        IjiTrailingIcon(MiuixIcons.Basic.ArrowRight)
    }
}

/**
 * 下拉选择行尾：当前值 + **上下双箭头**（Miuix basic 的 ArrowUpDown）。
 *
 * 与 [IjiSettingValue] 的 ›（前进箭头，语义「进入下一层」）区分：
 * 上下箭头的语义是「原地展开面板选择」，用于主题颜色 / 周开始日这类
 * 点击后原地弹出浮层面板的行。
 *
 * 别用 extended 的 ExpandLess / ExpandMore 叠放：那两个字形是四角括号，
 * 叠起来会看着像图标渲染残了。
 */
@Composable
fun IjiSettingDropdownValue(text: String? = null, modifier: Modifier = Modifier) {
    Row(modifier = modifier, verticalAlignment = Alignment.CenterVertically) {
        if (text != null) {
            Text(
                text = text,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
        Spacer(Modifier.width(8.dp))
        IjiTrailingIcon(MiuixIcons.Basic.ArrowUpDown)
    }
}

/**
 * 行尾图标统一规格：高度跟随正文字号（含用户字体缩放），与旁边的取值文字一样高；
 * 宽度按 basic 图标 10×16 的 viewport 比例给，塞进正方形会被横向拉伸、笔画显粗。
 * 设置页与「我的」页的行尾箭头都走这里，保证高度、色调一致。
 */
@Composable
fun IjiTrailingIcon(
    imageVector: ImageVector,
    modifier: Modifier = Modifier,
) {
    val h = MaterialTheme.typography.bodyMedium.fontSize.value.dp * LocalDensity.current.fontScale
    Icon(
        imageVector,
        contentDescription = null,
        tint = TextSecondary,
        modifier = modifier.size(width = h * 0.625f, height = h),
    )
}
