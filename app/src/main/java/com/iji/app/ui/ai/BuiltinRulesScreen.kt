package com.iji.app.ui.ai

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.iji.app.ai.LocalRule
import com.iji.app.ai.LocalRuleStore
import com.iji.app.data.model.Category
import com.iji.app.data.repository.CategoryCatalog
import com.iji.app.ui.components.CategoryIconImage
import com.iji.app.ui.components.IjiDialog
import com.iji.app.ui.components.IjiSettingValue
import com.iji.app.ui.components.IjiSettingsDivider
import com.iji.app.ui.components.IjiSettingsSection
import com.iji.app.ui.components.LocalSnackbarController
import com.iji.app.ui.components.ijiIconFocusRing
import com.iji.app.ui.components.ijiTopBarContentPadding
import com.iji.app.ui.components.ijiPageBottomPadding
import com.iji.app.ui.components.topbar.LiquidTopBarButton
import com.iji.app.ui.mine.LocalSubPageTopBarBackdrop
import com.iji.app.ui.mine.MineSubPage
import com.iji.app.ui.theme.IjiIconSize
import com.iji.app.ui.theme.LocalDimens
import com.iji.app.ui.theme.TextSecondary
import com.iji.app.ui.theme.minTouchTarget
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.Refresh
import top.yukonga.miuix.kmp.icon.extended.Update

/**
 * 内置识别规则页：出厂规则单独成页（「提示词与规则」页里只留一行入口），
 * 条数多，折叠在首页卡片里会把它压得很长。行点击进编辑页，改完返回即刷新。
 */
@Composable
fun BuiltinRulesScreen(
    onBack: () -> Unit,
    onOpenRule: (ruleId: String) -> Unit,
) {
    val context = LocalContext.current
    var rules by remember { mutableStateOf(LocalRuleStore.rules(context)) }
    var showRestore by remember { mutableStateOf(false) }
    /** 同步进行中：Update 按钮换成转圈，Refresh 暂停响应 */
    var updating by remember { mutableStateOf(false) }

    /** 子页改完保存返回时重读；值没变时 structural equality 不触发重组 */
    fun reload() {
        rules = LocalRuleStore.rules(context)
    }

    LifecycleResumeEffect(Unit) {
        reload()
        onPauseOrDispose { }
    }

    val snackbar = LocalSnackbarController.current
    val scope = rememberCoroutineScope()

    MineSubPage(
        title = "内置规则",
        onBack = onBack,
        endAction = { backdropAlpha, shadowAlpha ->
            // 参考 NexioSchedule 节假日与调休页的顶栏动作：同步中动作区只剩一颗同槽位转圈
            // （不套按钮底，尺寸与按钮一致防跳动），空闲时恢复双图标按钮
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                if (!updating) {
                    LiquidTopBarButton(
                        onClick = { showRestore = true },
                        icon = MiuixIcons.Refresh,
                        contentDescription = "恢复内置规则",
                        backdrop = LocalSubPageTopBarBackdrop.current,
                        backdropAlpha = backdropAlpha,
                        shadowAlpha = shadowAlpha,
                        iconSize = TopBarIconSize,
                    )
                }
                if (updating) {
                    Box(
                        modifier = Modifier.minTouchTarget(),
                        contentAlignment = Alignment.Center,
                    ) {
                        CircularProgressIndicator(
                            modifier = Modifier.size(TopBarIconSize),
                            strokeWidth = 3.dp,
                        )
                    }
                } else {
                    // 同步到最新内置定义：同步本身毫秒级完成，转圈至少转一拍才像个反馈
                    LiquidTopBarButton(
                        onClick = {
                            updating = true
                            scope.launch {
                                delay(600)
                                val ok = LocalRuleStore.updateBuiltins(context)
                                reload()
                                updating = false
                                snackbar.show(if (ok) "内置规则已更新" else "内置规则已是最新")
                            }
                        },
                        icon = MiuixIcons.Update,
                        contentDescription = "同步内置规则",
                        backdrop = LocalSubPageTopBarBackdrop.current,
                        backdropAlpha = backdropAlpha,
                        shadowAlpha = shadowAlpha,
                        iconSize = TopBarIconSize,
                    )
                }
            }
        },
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = LocalDimens.current.screenPadding)
                .padding(top = ijiTopBarContentPadding(), bottom = ijiPageBottomPadding(32.dp)),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            IjiSettingsSection("内置规则") {
                Text(
                    "出厂内置的关键词规则，可直接编辑或停用；删除后可从右上角恢复。",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                )
                rules.forEachIndexed { index, rule ->
                    BuiltinRuleRow(rule = rule, onClick = { onOpenRule(rule.id) })
                    // 行间分隔线：最后一条后面不留悬空线
                    if (index < rules.lastIndex) IjiSettingsDivider()
                }
                if (rules.isEmpty()) {
                    Text(
                        "内置规则都被删掉了，可点右上角恢复。",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        modifier = Modifier.padding(horizontal = 20.dp, vertical = 12.dp),
                    )
                }
            }
        }
    }

    // 恢复内置（只补缺失项，所以不需要"会覆盖"的措辞）
    IjiDialog(
        show = showRestore,
        onDismissRequest = { showRestore = false },
        title = "恢复内置规则",
        summary = "只补回被删掉的内置项，你自建的规则不动。",
        confirmText = "恢复",
        onConfirm = {
            showRestore = false
            LocalRuleStore.restoreBuiltins(context)
            reload()
        },
    )
}

/** 分类已删除时的占位行颜色（与未分类同灰） */
private const val CATEGORY_PLACEHOLDER_COLOR = 0xFF9CA3AF

/** 右上角动作图标对齐 NexioSchedule 顶栏的 28dp（全局 Action token 是 22dp，此页刻意放大一档） */
private val TopBarIconSize = 28.dp

/** 内置规则行：行首显示目标分类的彩色圆底图标，停用行整行淡化。 */
@Composable
private fun BuiltinRuleRow(rule: LocalRule, onClick: () -> Unit) {
    // 图标与颜色取自分类目录；分类已删时用灰色占位（与规则编辑页弹窗同款处理）
    val matched = remember(rule.category) {
        (CategoryCatalog.expenses + CategoryCatalog.incomes).firstOrNull { it.name == rule.category }
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        CategoryIconImage(
            name = rule.category,
            color = Color(matched?.color ?: CATEGORY_PLACEHOLDER_COLOR),
            size = IjiIconSize.Compact,
            categoryId = matched?.id,
        )
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    rule.name,
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (rule.enabled) {
                        MaterialTheme.colorScheme.onSurface
                    } else {
                        TextSecondary
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                if (!rule.enabled) {
                    Spacer(Modifier.width(6.dp))
                    Text(
                        "已停用",
                        style = MaterialTheme.typography.labelSmall,
                        color = TextSecondary,
                    )
                }
            }
            Spacer(Modifier.height(2.dp))
            Text(
                rule.summary(),
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        IjiSettingValue()
    }
}
