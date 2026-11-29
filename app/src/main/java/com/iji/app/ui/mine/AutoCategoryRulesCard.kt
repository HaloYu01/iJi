package com.iji.app.ui.mine

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iji.app.autorecord.AutoCategoryRuleStore
import com.iji.app.data.model.Category
import com.iji.app.data.model.TransactionType
import com.iji.app.data.repository.CategoryCatalog
import com.iji.app.ui.components.CategoryIconImage
import com.iji.app.ui.components.IjiCategoryChips
import com.iji.app.ui.components.IjiDialog
import com.iji.app.ui.components.IjiFormTextField
import com.iji.app.ui.components.IjiInlineIconAction
import com.iji.app.ui.components.IjiPrimaryButton
import com.iji.app.ui.components.IjiSettingsDivider
import com.iji.app.ui.components.IjiSettingsRow
import com.iji.app.ui.components.IjiSettingsSection
import com.iji.app.ui.components.IjiTrailingIcon
import com.iji.app.ui.theme.IjiIconSize
import com.iji.app.ui.theme.MiuixPrimary
import com.iji.app.ui.theme.Radius
import com.iji.app.ui.theme.TextSecondary
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.basic.ArrowRight
import top.yukonga.miuix.kmp.icon.extended.ChevronBackward
import top.yukonga.miuix.kmp.icon.extended.ChevronForward
import top.yukonga.miuix.kmp.icon.extended.Close

/**
 * 「关键词 → 分类」规则管理：用户自定义规则优先级高于内置表，只影响分类建议，不改历史账单。
 *
 * 列表序号即匹配优先级（`AutoCategorySuggester` 用 `firstOrNull` 取第一条命中），
 * 所以删除重加会排到末尾 —— 这一点直接标在界面上，用户改错顺序时不用猜。
 */
@Composable
fun AutoCategoryRulesCard() {
    val context = LocalContext.current
    var refresh by remember { mutableStateOf(0) }
    val rules = remember(refresh) { AutoCategoryRuleStore.list(context) }

    var keyword by remember { mutableStateOf("") }
    var type by remember { mutableStateOf(TransactionType.EXPENSE) }
    var chosen by remember { mutableStateOf<Category?>(null) }
    var showPicker by remember { mutableStateOf(false) }
    /** 分类选择器的层级：null = 一级列表，非空 = 该一级的子分类 */
    var pickParent by remember { mutableStateOf<Category?>(null) }
    var pendingDelete by remember { mutableStateOf<AutoCategoryRuleStore.Rule?>(null) }
    var showDelete by remember { mutableStateOf(false) }
    /** 说明默认折叠：原理看一次就够，常驻会挤掉列表与表单 */
    var tipsExpanded by remember { mutableStateOf(false) }

    val typeCategories = remember(type, refresh) { CategoryCatalog.ofType(type) }
    val rootParents = remember(typeCategories) { typeCategories.filter { it.parentId == null } }
    val drillChildren = remember(typeCategories, pickParent) {
        pickParent?.let { p -> typeCategories.filter { it.parentId == p.id } }.orEmpty()
    }
    val canAdd = keyword.isNotBlank() && chosen != null

    fun addRule() {
        val target = chosen ?: return
        AutoCategoryRuleStore.add(context, keyword, target.id)
        keyword = ""
        chosen = null
        refresh++
    }

    IjiSettingsSection(if (rules.isEmpty()) "分类规则" else "分类规则（${rules.size} 条）") {
        if (rules.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 18.dp),
                verticalArrangement = Arrangement.spacedBy(3.dp),
            ) {
                Text("还没有自定义规则", style = MaterialTheme.typography.bodyMedium)
                Text(
                    "命中内置关键词时直接用内置分类；添加后同关键词优先用你指定的分类。",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            }
        } else {
            rules.forEachIndexed { index, rule ->
                RuleRow(
                    priority = index + 1,
                    rule = rule,
                    onDelete = {
                        pendingDelete = rule
                        showDelete = true
                    },
                )
                if (index != rules.lastIndex) IjiSettingsDivider()
            }
        }

        IjiSettingsDivider()

        Column(
            modifier = Modifier.padding(horizontal = 20.dp, vertical = 16.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Text(
                "新增规则",
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
            )
            IjiFormTextField(
                value = keyword,
                onValueChange = { keyword = it },
                placeholder = "关键词（如：瑞幸）",
            )
            IjiCategoryChips(
                items = listOf(TransactionType.EXPENSE, TransactionType.INCOME),
                selected = type,
                onSelect = {
                    type = it
                    // 换收支后原分类可能不属于这一类，与原实现一致地清空重选
                    chosen = null
                },
                labelOf = { if (it == TransactionType.INCOME) "收入" else "支出" },
            )
            CategoryPickRow(
                category = chosen,
                // 每次打开都从一级开始，不沿用上次钻到的层级
                onClick = {
                    pickParent = null
                    showPicker = true
                },
            )
            IjiPrimaryButton(
                text = "添加规则",
                onClick = { addRule() },
                enabled = canAdd,
                modifier = Modifier.fillMaxWidth(),
            )
            Text(
                addHint(keyword, chosen),
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
        }

        IjiSettingsDivider()

        // 说明放最后并默认折叠：先给规则与表单让位，原理按需展开
        val arrowAngle by animateFloatAsState(
            targetValue = if (tipsExpanded) 90f else 0f,
            animationSpec = tween(220),
            label = "tipsArrow",
        )
        IjiSettingsRow(
            title = "说明",
            onClick = { tipsExpanded = !tipsExpanded },
        ) {
            // 折叠时箭头向右（可展开），展开后转 90° 指向下方
            IjiTrailingIcon(
                imageVector = MiuixIcons.Basic.ArrowRight,
                modifier = Modifier.graphicsLayer { rotationZ = arrowAngle },
            )
        }
        AnimatedVisibility(
            visible = tipsExpanded,
            enter = expandVertically(animationSpec = tween(220)),
            exit = shrinkVertically(animationSpec = tween(220)),
        ) {
            Text(
                "命中商户或备注里的关键词时，用你指定的分类替代内置判断；只影响之后的识别结果。" +
                    "删除后重新添加会排到列表末尾。",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                modifier = Modifier.padding(start = 20.dp, end = 20.dp, bottom = 16.dp),
            )
        }
    }

    // 收起动画期间仍要保留摘要内容，所以内容与可见性分成两个状态
    IjiDialog(
        show = showDelete,
        onDismissRequest = { showDelete = false },
        title = "删除规则",
        summary = pendingDelete?.let {
            "「${it.keyword}」不再参与自动分类；已记的账单不受影响。"
        },
        confirmText = "删除",
        confirmColor = MaterialTheme.colorScheme.error,
        onConfirm = {
            pendingDelete?.let { AutoCategoryRuleStore.remove(context, it.keyword) }
            showDelete = false
            pendingDelete = null
            refresh++
        },
    )

    // 收起动画期间内容要保持稳定，所以层级状态只在打开时重置，不在关闭时清空
    val parent = pickParent
    IjiDialog(
        show = showPicker,
        onDismissRequest = { showPicker = false },
        // 下钻后标题就是父分类名，层级关系不用再靠额外文字解释
        title = parent?.name ?: "选择分类",
        // 点一行即选中并关闭，只留一个出口
        showDismiss = false,
        confirmText = "关闭",
        onConfirm = { showPicker = false },
    ) {
        if (rootParents.isEmpty() && parent == null) {
            Text(
                "这一类还没有分类，先到「分类管理」里新建。",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                modifier = Modifier.padding(vertical = 16.dp),
            )
            return@IjiDialog
        }
        // 二级多出「返回」与「记到父分类」两行，高度按实际行数收缩
        val rowCount = if (parent == null) rootParents.size else drillChildren.size + 2
        LazyColumn(
            Modifier
                .fillMaxWidth()
                .height((rowCount.coerceIn(3, 7) * 52).dp),
        ) {
            if (parent == null) {
                items(rootParents, key = { it.id }) { category ->
                    CategoryOptionRow(
                        category = category,
                        label = category.name,
                        selected = chosen?.id == category.id,
                        // 有子分类时才显示箭头：点它是「进下一层」，不是选中
                        showChevron = typeCategories.any { it.parentId == category.id },
                        onClick = {
                            if (typeCategories.any { it.parentId == category.id }) {
                                pickParent = category
                            } else {
                                chosen = category
                                showPicker = false
                            }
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
                            .clickable { pickParent = null }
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
                    CategoryOptionRow(
                        category = parent,
                        label = "记到「${parent.name}」",
                        selected = chosen?.id == parent.id,
                        showChevron = false,
                        onClick = {
                            chosen = parent
                            showPicker = false
                        },
                    )
                }
                items(drillChildren, key = { it.id }) { category ->
                    CategoryOptionRow(
                        category = category,
                        label = category.name,
                        selected = chosen?.id == category.id,
                        showChevron = false,
                        onClick = {
                            chosen = category
                            showPicker = false
                        },
                    )
                }
            }
        }
    }
}

/** 分类选项行：一级行有子分类时显示箭头（进下一层），二级行用勾表示当前值。 */
@Composable
private fun CategoryOptionRow(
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
            categoryId = category.id,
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

@Composable
private fun RuleRow(
    priority: Int,
    rule: AutoCategoryRuleStore.Rule,
    onDelete: () -> Unit,
) {
    val category = CategoryCatalog.of(rule.categoryId)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(
            modifier = Modifier
                .size(24.dp)
                .clip(CircleShape)
                .background(MiuixPrimary.copy(alpha = 0.10f)),
            contentAlignment = Alignment.Center,
        ) {
            Text(
                "$priority",
                style = MaterialTheme.typography.labelMedium,
                fontWeight = FontWeight.SemiBold,
                color = MiuixPrimary,
            )
        }
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(
                rule.keyword,
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(Modifier.height(2.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                CategoryIconImage(
                    name = category.name,
                    color = Color(category.color),
                    size = IjiIconSize.Inline,
                    categoryId = category.id,
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    category.name,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        IjiInlineIconAction(MiuixIcons.Close, "删除", onClick = onDelete)
    }
}

@Composable
private fun CategoryPickRow(category: Category?, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(Radius.md))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (category == null) {
            Text(
                "记到哪个分类",
                style = MaterialTheme.typography.bodyMedium,
                modifier = Modifier.weight(1f),
            )
            Text("未选择", style = MaterialTheme.typography.bodyMedium, color = TextSecondary)
        } else {
            CategoryIconImage(
                name = category.name,
                color = Color(category.color),
                size = IjiIconSize.Inline,
                categoryId = category.id,
            )
            Spacer(Modifier.width(8.dp))
            Text(
                "记到 ${category.name}",
                style = MaterialTheme.typography.bodyMedium,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        Icon(
            MiuixIcons.ChevronForward,
            contentDescription = null,
            tint = TextSecondary,
            modifier = Modifier.size(18.dp),
        )
    }
}

/** 按钮禁用时说明还缺什么，避免用户对着灰按钮猜 */
private fun addHint(keyword: String, chosen: Category?): String = when {
    keyword.isBlank() && chosen == null -> "关键词与分类都填好后即可添加"
    keyword.isBlank() -> "再填一个关键词"
    chosen == null -> "再选一个分类"
    else -> "同关键词再次添加会覆盖原有分类"
}
