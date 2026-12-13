package com.iji.app.ui.ai

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iji.app.ai.LocalRule
import com.iji.app.ai.LocalRuleEngine
import com.iji.app.ai.LocalRuleStore
import com.iji.app.data.model.Category
import com.iji.app.data.model.TransactionType
import com.iji.app.data.repository.CategoryCatalog
import com.iji.app.ui.components.CategoryIconImage
import com.iji.app.ui.components.IjiCategoryChips
import com.iji.app.ui.components.IjiCategoryPickerDialog
import com.iji.app.ui.components.IjiDialog
import com.iji.app.ui.components.IjiFormCard
import com.iji.app.ui.components.IjiFormDivider
import com.iji.app.ui.components.IjiInlineIconAction
import com.iji.app.ui.components.ijiIconFocusRing
import com.iji.app.ui.components.IjiSwitchRow
import com.iji.app.ui.components.LocalSnackbarController
import com.iji.app.ui.components.ijiTopBarContentPadding
import com.iji.app.ui.components.ijiPageBottomPadding
import com.iji.app.ui.components.topbar.LiquidTopBarButton
import com.iji.app.ui.mine.LocalSubPageTopBarBackdrop
import com.iji.app.ui.mine.MineSubPage
import com.iji.app.ui.theme.IjiIconSize
import com.iji.app.ui.theme.LocalDimens
import com.iji.app.ui.theme.MiuixPrimary
import com.iji.app.ui.theme.Radius
import com.iji.app.ui.theme.TextSecondary
import com.iji.app.ui.theme.minTouchTarget
import top.yukonga.miuix.kmp.basic.TextField
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ChevronBackward
import top.yukonga.miuix.kmp.icon.extended.ChevronForward
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Ok

/**
 * 本地识别规则的编辑页（新增 / 修改同页）。
 *
 * 一条规则 = **关键词 → 分类**（可选再预填账户）；命中后由 [LocalRuleEngine] 决定用哪条，
 * 识别结果直接进「AI 记账」页的结果卡，确认后落到记账面板 —— 全程不联网。
 *
 * 几个刻意的设计：
 * - 分类只给**下拉胶囊**而不是自由输入：手写一个不存在的分类名，记账面板会提示「未识别分类」，
 *   等于让用户自己埋坑；分类名是数据（可改名），所以列表实时取自 [CategoryCatalog]。
 * - 关键词支持「一行一个」也支持逗号分隔：从别处粘贴词表是最常见的用法；正则模式下每行一条。
 * - 金额范围 / 正则是可选条件（AutoAccounting 的 moneyRange / 正则匹配）：留空 = 不限，
 *   保持「一条规则最低只要一个关键词」的简单心智。
 * - 内置规则同样可改可删（「恢复内置规则」能补回来），不做只读白名单。
 */
@Composable
fun LocalRuleEditScreen(ruleId: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val snackbar = LocalSnackbarController.current

    // ruleId 不在存储里 = 新增（路由传 "new"）
    val existing = remember(ruleId) { LocalRuleStore.rules(context).firstOrNull { it.id == ruleId } }
    val isNew = existing == null

    var name by remember(ruleId) { mutableStateOf(existing?.name.orEmpty()) }
    var type by remember(ruleId) { mutableStateOf(existing?.type ?: LocalRule.TYPE_EXPENSE) }
    var category by remember(ruleId) { mutableStateOf(existing?.category ?: "其他") }
    var account by remember(ruleId) { mutableStateOf(existing?.account.orEmpty()) }
    var keywordsText by remember(ruleId) {
        mutableStateOf(LocalRuleEngine.keywordsText(existing?.keywords.orEmpty()))
    }
    var regexOn by remember(ruleId) { mutableStateOf(existing?.regex ?: false) }
    var moneyMinText by remember(ruleId) {
        mutableStateOf(existing?.moneyMin?.let { LocalRule.amountText(it) }.orEmpty())
    }
    var moneyMaxText by remember(ruleId) {
        mutableStateOf(existing?.moneyMax?.let { LocalRule.amountText(it) }.orEmpty())
    }
    var enabled by remember(ruleId) { mutableStateOf(existing?.enabled ?: true) }
    var showDelete by remember { mutableStateOf(false) }
    var showCategoryPicker by remember { mutableStateOf(false) }

    val keywords = LocalRuleEngine.keywordsOf(keywordsText)
    val categoryOptions = categoryCandidates(type, category)

    fun save() {
        if (name.isBlank()) {
            snackbar.show("先给规则起个名字")
            return
        }
        if (keywords.isEmpty()) {
            snackbar.show("至少要有一个关键词，否则这条规则永远不会命中")
            return
        }
        // 金额范围：空 = 不限；填了就必须是数字，且下限不能大于上限
        val moneyMin = moneyMinText.trim().toDoubleOrNull()
        val moneyMax = moneyMaxText.trim().toDoubleOrNull()
        if (moneyMinText.isNotBlank() && moneyMin == null) {
            snackbar.show("金额下限不是数字")
            return
        }
        if (moneyMaxText.isNotBlank() && moneyMax == null) {
            snackbar.show("金额上限不是数字")
            return
        }
        if (moneyMin != null && moneyMax != null && moneyMin > moneyMax) {
            snackbar.show("金额下限不能大于上限")
            return
        }
        val rule = LocalRule(
            id = existing?.id ?: LocalRuleStore.newRuleId(),
            name = name.trim(),
            type = type,
            category = category,
            account = account.trim(),
            keywords = keywords,
            enabled = enabled,
            builtin = existing?.builtin ?: false,
            moneyMin = moneyMin,
            moneyMax = moneyMax,
            regex = regexOn,
        )
        if (!LocalRuleStore.upsert(context, rule)) {
            snackbar.show("保存失败，请重试")
            return
        }
        onBack()
    }

    MineSubPage(
        title = if (isNew) "新增规则" else existing.name,
        onBack = onBack,
        endAction = { backdropAlpha, shadowAlpha ->
            LiquidTopBarButton(
                onClick = { save() },
                icon = MiuixIcons.Ok,
                contentDescription = "保存",
                backdrop = LocalSubPageTopBarBackdrop.current,
                backdropAlpha = backdropAlpha,
                shadowAlpha = shadowAlpha,
            )
        },
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = LocalDimens.current.screenPadding)
                .padding(top = ijiTopBarContentPadding(), bottom = ijiPageBottomPadding(32.dp)),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            IjiFormCard {
                Column(Modifier.padding(16.dp)) {
                    TextField(
                        value = name,
                        onValueChange = { name = it.take(12) },
                        modifier = Modifier.fillMaxWidth(),
                        label = "规则名称",
                        useLabelAsPlaceholder = true,
                    )
                    Spacer(Modifier.height(14.dp))
                    Text("收支类型", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Spacer(Modifier.height(4.dp))
                    IjiCategoryChips(
                        items = listOf(LocalRule.TYPE_EXPENSE, LocalRule.TYPE_INCOME, LocalRule.TYPE_ANY),
                        selected = type,
                        onSelect = { picked ->
                            type = picked
                            // 换类型后原来的分类可能不属于这一类，自动落到新列表的第一项
                            val candidates = categoryCandidates(picked, category)
                            if (candidates.none { it.name == category }) {
                                category = candidates.firstOrNull { it.name == "其他" }?.name
                                    ?: candidates.firstOrNull()?.name.orEmpty()
                            }
                        },
                        labelOf = { LocalRule.typeLabel(it) },
                    )
                    Spacer(Modifier.height(10.dp))
                    // 分类可能有几十个（含二级），铺成胶囊会占满整屏，所以走「选择」弹窗
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { showCategoryPicker = true }
                            .padding(vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("记到哪个分类", style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.weight(1f))
                        Text(
                            category.ifBlank { "未选择" },
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.primary,
                        )
                        Icon(
                            MiuixIcons.ChevronForward,
                            contentDescription = null,
                            tint = TextSecondary,
                            modifier = Modifier
                                .padding(start = 4.dp)
                                .size(18.dp),
                        )
                    }
                }
            }

            IjiFormCard {
                Column(Modifier.padding(16.dp)) {
                    TextField(
                        value = keywordsText,
                        onValueChange = { keywordsText = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(150.dp),
                        label = if (regexOn) "每行一条正则表达式" else "命中任意一个即算匹配",
                        useLabelAsPlaceholder = true,
                    )
                    Spacer(Modifier.height(6.dp))
                    Text(
                        if (regexOn) {
                            "正则模式，如 ^晚餐|夜宵$；坏的正则会被跳过，共 ${keywords.size} 条"
                        } else {
                            "逗号或换行分隔，不区分大小写，共 ${keywords.size} 个"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                    Spacer(Modifier.height(10.dp))
                    IjiSwitchRow(
                        title = "按正则匹配关键词",
                        desc = "每行一条正则表达式（不区分大小写）；关闭则按普通关键词包含匹配",
                        checked = regexOn,
                        onCheckedChange = { regexOn = it },
                        modifier = Modifier.padding(vertical = 4.dp),
                    )
                }
                IjiFormDivider()
                // 金额范围（AutoAccounting 的 moneyRange 条件）：两端都空 = 不限金额
                Column(Modifier.padding(16.dp)) {
                    Text("金额范围（元，可选）", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    Spacer(Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        TextField(
                            value = moneyMinText,
                            onValueChange = { moneyMinText = it },
                            modifier = Modifier.weight(1f),
                            label = "下限",
                            useLabelAsPlaceholder = true,
                        )
                        Text("—", color = TextSecondary)
                        TextField(
                            value = moneyMaxText,
                            onValueChange = { moneyMaxText = it },
                            modifier = Modifier.weight(1f),
                            label = "上限",
                            useLabelAsPlaceholder = true,
                        )
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(
                        "只对解析出金额的账单生效；留空表示不限",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
                IjiFormDivider()
                Column(Modifier.padding(16.dp)) {
                    TextField(
                        value = account,
                        onValueChange = { account = it.take(20) },
                        modifier = Modifier.fillMaxWidth(),
                        label = "命中后预填账户（可选）",
                        useLabelAsPlaceholder = true,
                    )
                }
                IjiFormDivider()
                IjiSwitchRow(
                    title = "启用这条规则",
                    desc = "停用后不参与本地识别，配置保留",
                    checked = enabled,
                    onCheckedChange = { enabled = it },
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                )
            }

            if (!isNew) {
                IjiFormCard {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(Modifier.weight(1f)) {
                            Text("删除这条规则", style = MaterialTheme.typography.bodyMedium)
                            Spacer(Modifier.height(2.dp))
                            Text(
                                if (existing.builtin) {
                                    "删掉后可在「恢复内置规则」补回"
                                } else {
                                    "删除后不可恢复，可先导出备份"
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                            )
                        }
                        IjiInlineIconAction(MiuixIcons.Close, "删除", onClick = { showDelete = true })
                    }
                }
            }
        }
    }

    // 分类选择：两级下钻弹窗（共用组件，与自动记账「分类规则」同款交互）
    IjiCategoryPickerDialog(
        show = showCategoryPicker,
        options = categoryOptions,
        current = category,
        onDismiss = { showCategoryPicker = false },
        onSelect = { picked ->
            category = picked.name
            showCategoryPicker = false
        },
    )

    IjiDialog(
        show = showDelete,
        onDismissRequest = { showDelete = false },
        title = "删除规则",
        summary = "「${existing?.name.orEmpty()}」将不再参与本地识别。已记的账单不受影响。",
        confirmText = "删除",
        confirmColor = MaterialTheme.colorScheme.error,
        onConfirm = {
            showDelete = false
            val ok = existing?.let { LocalRuleStore.remove(context, it.id) } ?: false
            if (ok) onBack() else snackbar.show("删除失败，请重试")
        },
    )
}

/** 分类已删除时的占位行颜色（与未分类同灰） */
private const val CATEGORY_PLACEHOLDER_COLOR = 0xFF9CA3AF

/**
 * 分类候选：按收支类型给列表，并保证**当前值一定在列表里**（分类被改名 / 删除时，
 * 直接换成第一项会让用户没看清就把规则改到了别的分类上）。
 */
/**
 * 收支类型对应的候选分类（含现值兜底行）。
 * 带回 id 与颜色，供两级弹窗渲染彩色圆底图标。
 */
private fun categoryCandidates(type: String, current: String): List<Category> {
    val all = when (type) {
        LocalRule.TYPE_INCOME -> CategoryCatalog.incomes
        LocalRule.TYPE_EXPENSE -> CategoryCatalog.expenses
        else -> CategoryCatalog.expenses + CategoryCatalog.incomes
    }.distinctBy { it.name }
    // 现值不在目录里（分类已被删 / 旧数据）：头部补一行灰色占位，保证当前值可见可选
    return if (current.isNotBlank() && all.none { it.name == current }) {
        listOf(
            Category(
                id = "",
                name = current,
                color = CATEGORY_PLACEHOLDER_COLOR,
                type = TransactionType.EXPENSE,
            ),
        ) + all
    } else {
        all
    }
}
