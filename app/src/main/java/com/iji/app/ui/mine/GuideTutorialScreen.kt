// 引导教程：App 使用说明文档页（原「新手教程」弹窗已废弃，改为一页读到底的详细文档）。
// 结构与 ChangelogScreen 同款：MineSubPage + 分节卡片，从上往下读一遍就是全部。
// 可读性口径也与其对齐：节头「序号徽标 + 标题」，要点写成「关键词：说明」（关键词加粗，
// 先扫关键词再读细节），列表符号与正文分列（折行仍悬挂对齐在符号右侧）。
// 页底「重新配置引导」入口跳回开局配置向导重配（不重启 App、不触发应用锁），
// 完成后覆盖现有配置并回主页。本页不是自动记账教程，也不是分步向导本身。

package com.iji.app.ui.mine

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.iji.app.ui.components.IjiGlassBottomButton
import com.iji.app.ui.components.glassBackdropRecord
import com.iji.app.ui.components.ijiTopBarContentPadding
import com.iji.app.ui.components.ijiPageBottomPadding
import com.iji.app.ui.components.rememberGlassBackdrop
import com.iji.app.ui.theme.LocalDimens
import com.iji.app.ui.theme.MiuixPrimary
import com.iji.app.ui.theme.Radius
import com.iji.app.ui.theme.TextSecondary
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults

/** 一条使用说明：可扫读的关键词 + 详细说明（关键词加粗领先，细节用次级色跟随） */
@Immutable
private data class GuidePoint(
    val lead: String,
    val detail: String,
)

/** 一节使用说明：节标题 + 若干要点；节序号由渲染顺序生成 */
@Immutable
private data class GuideSection(
    val title: String,
    val points: List<GuidePoint>,
)

/** 详细使用说明内容：按新用户第一次接触功能的顺序排列 */
private val guideSections: List<GuideSection> = listOf(
    GuideSection(
        title = "基础记账",
        points = listOf(
            GuidePoint("记一笔", "底栏「＋」打开记账面板，选分类、填金额、保存，一笔就记完。"),
            GuidePoint("再记", "保存后保留分类与账户，连续记多笔最快。"),
            GuidePoint("拆分与备注", "账单支持多分类拆分（组合付款）与备注、标签；长按账单行可进入只读详情。"),
            GuidePoint("浏览与查找", "首页按天分组展示，点右上角月份可翻历史月份；顶部搜索与筛选能按分类、金额、时间等条件过滤。"),
        ),
    ),
    GuideSection(
        title = "AI 与自动记账",
        points = listOf(
            GuidePoint("一句话记账", "「我的 → 智能识别」把消费描述发给 AI，解析成账单后确认落账；模型与 Key 在「AI 配置」里设置。"),
            GuidePoint("识屏记账", "开启 Shizuku / 无障碍授权后，从微信、支付宝等页面截屏即可批量识别账单。"),
            GuidePoint("自动记账", "开启通知权限后，支付通知会自动生成待确认账单，不会直接入账。"),
            GuidePoint("识别规则", "AI 提示词与本地关键词规则都在「提示词与规则」里，支持增删改。"),
        ),
    ),
    GuideSection(
        title = "账单导入",
        points = listOf(
            GuidePoint("CSV 文件", "「我的 → 预算与账单 → 账单管理」支持微信、支付宝导出的 CSV 账单文件。"),
            GuidePoint("截图识别", "同一页的「截图识别导入」可从相册选账单页截图，一次识别多笔。"),
            GuidePoint("预览去重", "导入前可以逐条预览；同一笔在导入窗口期内不会重复入账。"),
        ),
    ),
    GuideSection(
        title = "资产管理",
        points = listOf(
            GuidePoint("账户总览", "资产页展示所有账户的余额与净资产；账户分现金、储蓄卡、电子钱包、信用等类型。"),
            GuidePoint("账户流水", "每个账户都有独立流水（账户详情页可导出 CSV），转账会在两个账户间各记一笔。"),
            GuidePoint("借入借出", "借款记录与普通支出分开，还清后可标记结清。"),
            GuidePoint("更多操作", "点状菜单提供编辑、转账、隐藏（不再统计）与删除。"),
        ),
    ),
    GuideSection(
        title = "预算与统计",
        points = listOf(
            GuidePoint("月度预算", "首页顶部卡片设置月度总预算与分类预算，超额会在账单里高亮提醒。"),
            GuidePoint("收支统计", "支持按周 / 月 / 年三个维度查看收支构成，点任意分类可下钻到具体账单。"),
            GuidePoint("报销与垫付", "记一笔时点「报销」标记状态；待收回的款在资产页「报销」统一核销。"),
        ),
    ),
    GuideSection(
        title = "数据安全与备份",
        points = listOf(
            GuidePoint("本地与备份", "所有数据只存在这台手机上；「备份与同步」提供本地备份文件与网盘（WebDAV）备份。"),
            GuidePoint("自动备份", "建议常开；换机或重装时用备份文件一键恢复全部分类、账户与账单。"),
            GuidePoint("应用锁", "「我的 → 密码保护」提供 4 位 PIN + 可选指纹，只在冷启动时验证一次。"),
        ),
    ),
    GuideSection(
        title = "个性化",
        points = listOf(
            GuidePoint("主题与字号", "「偏好设置」里可以调主题（浅色 / 深色 / 跟随系统）、字号与首页折叠习惯。"),
            GuidePoint("分类与标签", "分类、标签、账本都支持增删改与排序；分类图标可在分类管理里逐个设置。"),
            GuidePoint("降低动态效果", "会关闭液态玻璃的模糊与折射，老设备建议开启。"),
        ),
    ),
)

/**
 * 引导教程页（原「新手教程」）：App 使用说明文档 + 页底「重新配置引导」入口。
 *
 * 内容为一页读到底的详细说明；重配入口是真实跳转（开局配置向导的重配模式），不是假入口。
 */
@Composable
fun GuideTutorialScreen(
    onBack: () -> Unit,
    onReconfigure: () -> Unit,
) {
    MineSubPage(title = "引导教程", onBack = onBack) {
        // 主操作钉底悬浮：按钮在页面里随转场滑入滑出，玻璃采样只录内容列的
        // 局部层（不含按钮，无自采样递归）；底部不垫任何块，文档从按钮下穿过
        val contentGlass = rememberGlassBackdrop()
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                state = rememberLazyListState(),
                modifier = Modifier
                    .fillMaxSize()
                    .glassBackdropRecord(contentGlass),
                contentPadding = PaddingValues(
                    top = ijiTopBarContentPadding(),
                    start = LocalDimens.current.screenPadding,
                    end = LocalDimens.current.screenPadding,
                    bottom = ijiPageBottomPadding(96.dp),
                ),
                verticalArrangement = Arrangement.spacedBy(LocalDimens.current.cardGap),
            ) {
                // 开篇一句话：这份文档是什么
                item(key = "intro") {
                    IntroCard()
                }

                itemsIndexed(items = guideSections, key = { _, section -> section.title }) { index, section ->
                    GuideSectionCard(number = index + 1, section = section)
                }
            }

            IjiGlassBottomButton(
                text = "重新配置引导",
                onClick = onReconfigure,
                backdrop = contentGlass.backdrop,
                modifier = Modifier
                    .align(Alignment.BottomCenter)
                    .padding(horizontal = LocalDimens.current.screenPadding)
                    .navigationBarsPadding()
                    .padding(bottom = 10.dp),
            )
        }
    }
}

/** 开篇卡片：一句主干 + 一句补充，拆成两级字号避免整段灰墙 */
@Composable
private fun IntroCard() {
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = Radius.xxl,
        colors = CardDefaults.defaultColors(MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 18.dp, top = 16.dp, bottom = 16.dp),
        ) {
            Text(
                "这里汇总了 i记 的全部使用说明，从记账到备份一次读完。",
                fontSize = 15.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "每一条都对应真实存在的功能入口，可以在「我的」里逐个找到。",
                fontSize = 13.sp,
                lineHeight = 19.sp,
                color = TextSecondary,
            )
        }
    }
}

/** 一节使用说明卡片：序号徽标 + 节标题 + 逐条「关键词：说明」要点 */
@Composable
private fun GuideSectionCard(number: Int, section: GuideSection) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = Radius.xxl,
        colors = CardDefaults.defaultColors(MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 20.dp, end = 18.dp, top = 16.dp, bottom = 16.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                // 序号徽标（Changelog「当前版本」pill 同款）：强化「按使用顺序阅读」的文档结构
                Text(
                    text = number.toString().padStart(2, '0'),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MiuixPrimary,
                    modifier = Modifier
                        .clip(RoundedCornerShape(Radius.pill))
                        .background(MiuixPrimary.copy(alpha = 0.1f))
                        .padding(horizontal = 7.dp, vertical = 2.dp),
                )
                Spacer(Modifier.width(8.dp))
                Text(
                    section.title,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            Spacer(Modifier.height(12.dp))
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                section.points.forEach { point ->
                    GuidePointRow(point)
                }
            }
        }
    }
}

/** 一条要点：列表符号独占一列（Changelog 同款悬挂缩进），正文 = 加粗关键词 + 次级色说明 */
@Composable
private fun GuidePointRow(point: GuidePoint) {
    val leadColor = MaterialTheme.colorScheme.onSurface
    Row {
        Text(
            text = "•",
            fontSize = 14.sp,
            lineHeight = 21.sp,
            fontWeight = FontWeight.Black,
            color = TextSecondary,
            modifier = Modifier.width(14.dp),
        )
        Text(
            text = buildAnnotatedString {
                withStyle(SpanStyle(fontWeight = FontWeight.SemiBold, color = leadColor)) {
                    append(point.lead + "：")
                }
                withStyle(SpanStyle(color = TextSecondary)) {
                    append(point.detail)
                }
            },
            fontSize = 14.sp,
            lineHeight = 21.sp,
            modifier = Modifier.weight(1f),
        )
    }
}
