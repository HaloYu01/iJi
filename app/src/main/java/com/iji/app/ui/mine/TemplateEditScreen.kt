package com.iji.app.ui.mine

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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.iji.app.MainViewModel
import com.iji.app.data.model.Category
import com.iji.app.data.model.PaymentSplit
import com.iji.app.data.model.TransactionType
import com.iji.app.data.repository.CategoryCatalog
import com.iji.app.data.repository.TemplateRepository
import com.iji.app.data.repository.TransactionTemplate
import com.iji.app.ui.components.AccountIconImage
import com.iji.app.ui.components.CategoryIconImage
import com.iji.app.ui.components.IjiDialog
import com.iji.app.ui.components.IjiFormCard
import com.iji.app.ui.components.IjiFormDivider
import com.iji.app.ui.components.IjiFormTextField
import com.iji.app.ui.components.IjiInlineIconAction
import com.iji.app.ui.components.ijiIconFocusRing
import com.iji.app.ui.components.IjiSwitchRow
import com.iji.app.ui.components.IjiTextAction
import com.iji.app.ui.components.LocalSnackbarController
import com.iji.app.ui.add.TagSelectDialog
import com.iji.app.ui.components.formatMoney
import com.iji.app.ui.components.ijiTopBarContentPadding
import com.iji.app.ui.components.ijiPageBottomPadding
import com.iji.app.ui.theme.IjiIconSize
import com.iji.app.ui.theme.IncomeGreen
import com.iji.app.ui.theme.LocalDimens
import com.iji.app.ui.theme.MiuixPrimary
import com.iji.app.ui.theme.Radius
import com.iji.app.ui.theme.TextSecondary
import com.iji.app.ui.theme.minTouchTarget
import com.iji.app.ui.util.ijiFormFillColor
import kotlinx.coroutines.launch
import com.iji.app.ui.components.topbar.LiquidTopBarButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ChevronForward
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Ok
import com.iji.app.ui.util.sharedMainViewModel

/**
 * 记账模板编辑页（新建 / 修改同页；路由 `template_edit/{templateId}`，`new` = 新建）。
 * 保存口径：名称、金额必填，校验不过只提示不关页。
 */
@Composable
fun TemplateEditScreen(templateId: String, onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val snackbar = LocalSnackbarController.current
    val app: MainViewModel = sharedMainViewModel()
    val accounts by app.accounts.collectAsStateWithLifecycle(initialValue = emptyList())
    val accountOptions = remember(accounts) {
        accounts.map { it.name }.filter { it.isNotBlank() }.distinct()
    }

    val editId = templateId.toLongOrNull()
    val templates by TemplateRepository.observe(context)
        .collectAsStateWithLifecycle(initialValue = null)
    val existing = editId?.let { id -> templates?.firstOrNull { it.id == id } }

    // 编辑态只在 DataStore 首次发射时回填一次，之后不再覆盖用户输入
    var draft by remember(editId) {
        mutableStateOf(if (editId == null) TransactionTemplate().normalized() else null)
    }
    LaunchedEffect(editId, existing) {
        if (draft == null && existing != null) draft = existing.normalized()
    }

    // 路由指到不存在的模板（编辑中被删 / 手改路由）：提示后退出。
    // 必须以 draft == null 为前提——本页自己删除后流会重发成「不存在」，
    // 再触发就是双重 snackbar + 双重 popBackStack
    LaunchedEffect(editId, templates) {
        if (editId != null && templates != null && existing == null && draft == null) {
            snackbar.show("模板不存在或已被删除")
            onBack()
        }
    }

    var showDelete by remember { mutableStateOf(false) }
    // 写盘期间挡住保存 / 删除的重复触发：新建连点会插出两条，删除窗口里再保存会复活模板
    var committing by remember { mutableStateOf(false) }

    fun save() {
        val d = draft ?: return
        if (committing) return
        if (d.name.isBlank()) {
            snackbar.show("请填写模板名称")
            return
        }
        if (d.amountCents <= 0L) {
            snackbar.show("请填写金额")
            return
        }
        // 与记一笔面板同规则：无效行剔除后，≥2 个账户且合计等于模板金额
        val validSplits = d.splits.filter { it.account.isNotBlank() && it.amountCents > 0L }
        if (validSplits.size == 1) {
            snackbar.show("组合付款至少需要两个账户")
            return
        }
        if (validSplits.size > 1 && validSplits.sumOf { it.amountCents } != d.amountCents) {
            snackbar.show("组合付款合计需等于模板金额")
            return
        }
        committing = true
        // onBack 必须在写盘完成后调用：先退出页面，rememberCoroutineScope 会随组合销毁
        // 取消挂起的 DataStore 写盘，保存 / 删除就静默丢了
        scope.launch {
            TemplateRepository.upsert(
                context,
                d.copy(splits = validSplits.takeIf { it.size >= 2 }.orEmpty()),
            )
            onBack()
        }
    }

    MineSubPage(
        title = if (editId == null) "新建模板" else "编辑模板",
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
        val d = draft
        if (d == null) {
            // 编辑态等 DataStore 首帧发射（毫秒级），不用骨架屏
            Box(Modifier.weight(1f))
        } else {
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
                        TemplateForm(
                            draft = d,
                            onChange = { draft = it },
                        )
                    }
                }

                // 优惠 / 组合付款仅收支有意义；转账走转出→转入
                IjiFormCard {
                    Column(Modifier.padding(16.dp)) {
                        AmountField(
                            amountCents = d.amountCents,
                            onChanged = { draft = d.copy(amountCents = it) },
                        )
                        if (d.type != TransactionType.TRANSFER) {
                            Spacer(Modifier.height(12.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                AccountField(
                                    account = d.account,
                                    accountOptions = accountOptions,
                                    onChange = { draft = d.copy(account = it) },
                                    modifier = Modifier.weight(1f),
                                )
                                TagsField(
                                    tags = d.tags,
                                    onChange = { draft = d.copy(tags = it) },
                                    modifier = Modifier.weight(1f),
                                )
                            }
                            Spacer(Modifier.height(12.dp))
                            SplitsEditor(
                                splits = d.splits,
                                totalCents = d.amountCents,
                                accountOptions = accountOptions,
                                onChange = { draft = d.copy(splits = it) },
                            )
                            Spacer(Modifier.height(12.dp))
                            AmountField(
                                amountCents = d.discountCents,
                                onChanged = { draft = d.copy(discountCents = it) },
                                label = "优惠金额（可选）",
                            )
                        } else {
                            Spacer(Modifier.height(12.dp))
                            TagsField(
                                tags = d.tags,
                                onChange = { draft = d.copy(tags = it) },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                        Spacer(Modifier.height(12.dp))
                        IjiFormTextField(
                            value = d.note,
                            onValueChange = { draft = d.copy(note = it.take(50)) },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = "备注（可选）",
                        )
                    }
                }

                // 转账天然不进收支 / 预算统计，整卡只对收支出现
                if (d.type != TransactionType.TRANSFER) {
                    IjiFormCard {
                        Column {
                            // 开关语义是「计入」，排除项取反
                            IjiSwitchRow(
                                title = "计入收支",
                                desc = "关闭后不计入本月收支统计与分类汇总",
                                checked = !d.excludeFromStats,
                                onCheckedChange = { draft = d.copy(excludeFromStats = !it) },
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            )
                            IjiFormDivider()
                            IjiSwitchRow(
                                title = "计入预算",
                                desc = "关闭后不计入预算进度（仍计入收支）",
                                checked = !d.excludeFromBudget,
                                onCheckedChange = { draft = d.copy(excludeFromBudget = !it) },
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                            )
                        }
                    }
                }

                if (editId != null) {
                    IjiFormCard {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 14.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Column(Modifier.weight(1f)) {
                                Text("删除这条模板", style = MaterialTheme.typography.bodyMedium)
                                Spacer(Modifier.height(2.dp))
                                Text(
                                    "仅移除模板本身，已记录的账单不受影响",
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
    }

    IjiDialog(
        show = showDelete,
        onDismissRequest = { showDelete = false },
        title = "删除模板",
        summary = "「${draft?.name.orEmpty()}」将从模板列表移除，已记录的账单不受影响。",
        confirmText = "删除",
        confirmColor = MaterialTheme.colorScheme.error,
        onConfirm = {
            showDelete = false
            val id = editId ?: return@IjiDialog
            committing = true
            scope.launch {
                TemplateRepository.remove(context, id)
                onBack()
            }
        },
    )
}

private fun categoriesOf(type: TransactionType): List<Category> = when (type) {
    TransactionType.EXPENSE -> CategoryCatalog.expenses
    TransactionType.INCOME -> CategoryCatalog.incomes
    TransactionType.TRANSFER -> CategoryCatalog.transfers
}

/** 分类被删 / 改类型后 categoryId 可能悬空：退回该类型第一个分类，避免落进「未分类」 */
private fun TransactionTemplate.normalized(): TransactionTemplate {
    val list = categoriesOf(type)
    if (list.any { it.id == categoryId }) return this
    return copy(categoryId = list.firstOrNull()?.id.orEmpty())
}

/**
 * 模板基本表单：名称 → 类型 → 分类图标网格。
 * 交互与记一笔面板一致：点一级 = 直接选中并展示它的二级。
 */
@Composable
private fun TemplateForm(
    draft: TransactionTemplate,
    onChange: (TransactionTemplate) -> Unit,
) {
    val categories = remember(draft.type) { categoriesOf(draft.type) }
    val parents = remember(categories) { categories.filter { it.parentId == null } }
    val current = categories.firstOrNull { it.id == draft.categoryId }

    // 选二级时高亮它所属的一级
    var pickedParentId by remember(draft.type, draft.id) {
        mutableStateOf(current?.parentId ?: current?.id ?: parents.firstOrNull()?.id)
    }
    LaunchedEffect(current?.id) {
        pickedParentId = current?.parentId ?: current?.id
    }
    val children = remember(categories, pickedParentId) {
        categories.filter { it.parentId != null && it.parentId == pickedParentId }
    }

    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        IjiFormTextField(
            value = draft.name,
            onValueChange = { onChange(draft.copy(name = it.take(20))) },
            modifier = Modifier.fillMaxWidth(),
            placeholder = "模板名称",
        )

        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            TransactionType.entries.forEach { type ->
                TypeChip(
                    label = when (type) {
                        TransactionType.EXPENSE -> "支出"
                        TransactionType.INCOME -> "收入"
                        TransactionType.TRANSFER -> "转账"
                    },
                    selected = draft.type == type,
                    // 换类型必须重新归一化分类：否则会带着上一个类型的分类 id
                    onClick = { onChange(draft.copy(type = type, categoryId = "").normalized()) },
                )
            }
        }

        Column {
            Text(
                "分类",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
            )
            if (parents.isEmpty()) {
                Text(
                    "该类型下还没有分类，请先到「分类管理」里添加",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                )
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    parents.chunked(CATEGORY_GRID_SPAN).forEach { row ->
                        Column {
                            Row(Modifier.fillMaxWidth()) {
                                row.forEach { category ->
                                    CategoryIconCell(
                                        category = category,
                                        selected = category.id == pickedParentId,
                                        onClick = {
                                            pickedParentId = category.id
                                            // 模板允许挂在一级分类上：点一级 = 直接选它
                                            onChange(draft.copy(categoryId = category.id))
                                        },
                                        modifier = Modifier.weight(1f),
                                    )
                                }
                                repeat(CATEGORY_GRID_SPAN - row.size) { Spacer(Modifier.weight(1f)) }
                            }
                            // 二级面板插在所属一级所在行下方（与记一笔面板一致）
                            val picked = row.firstOrNull { it.id == pickedParentId }
                            if (picked != null && children.isNotEmpty()) {
                                Spacer(Modifier.height(8.dp))
                                Column(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .clip(RoundedCornerShape(Radius.xxl))
                                        .background(MaterialTheme.colorScheme.surfaceVariant)
                                        .padding(horizontal = 10.dp, vertical = 12.dp),
                                ) {
                                    CategoryIconGrid(
                                        items = listOf(picked) + children,
                                        selectedId = draft.categoryId,
                                        onSelect = { onChange(draft.copy(categoryId = it.id)) },
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/** 一级图标网格一行几个：与「记一笔」面板的分类网格同密度 */
private const val CATEGORY_GRID_SPAN = 5

/** 带图标的分类网格：一行 [CATEGORY_GRID_SPAN] 个，不足补空位避免单项被拉满整行 */
@Composable
private fun CategoryIconGrid(
    items: List<Category>,
    selectedId: String?,
    onSelect: (Category) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        items.chunked(CATEGORY_GRID_SPAN).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { category ->
                    CategoryIconCell(
                        category = category,
                        selected = category.id == selectedId,
                        onClick = { onSelect(category) },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(CATEGORY_GRID_SPAN - row.size) { Spacer(Modifier.weight(1f)) }
            }
        }
    }
}

/** 单个分类格子：圆形图标 + 名字，选中时图标转白、文字染分类色（与记一笔面板同款） */
@Composable
private fun CategoryIconCell(
    category: Category,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = Color(category.color)
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(Radius.lg))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CategoryIconImage(
            name = category.name,
            color = accent,
            size = IjiIconSize.Grid,
            selected = selected,
            categoryId = category.id,
        )
        Spacer(Modifier.height(4.dp))
        Text(
            category.name,
            style = MaterialTheme.typography.bodySmall,
            color = if (selected) accent else TextSecondary,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** 分 → 输入框文本（整数金额不带 .0） */
private fun centsToText(cents: Long): String {
    if (cents == 0L) return ""
    val v = cents / 100.0
    return if (v % 1.0 == 0.0) v.toLong().toString() else v.toString()
}

/**
 * 模板的主付款账户；「不指定」= 留空，应用模板时不覆盖面板当前账户。
 * 组合付款生效（≥2 行）时面板以第一条拆分为首选，本字段只在无拆分时预填。
 */
@Composable
private fun AccountField(
    account: String,
    accountOptions: List<String>,
    onChange: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showPicker by remember { mutableStateOf(false) }
    SelectChip(
        text = account.ifBlank { "选择账户" },
        empty = account.isBlank(),
        iconKey = account.takeIf { it.isNotBlank() },
        onClick = { showPicker = true },
        modifier = modifier,
    )
    AccountPickerDialog(
        show = showPicker,
        accountOptions = accountOptions,
        selected = account,
        allowNone = true,
        onDismiss = { showPicker = false },
        onPick = {
            onChange(it)
            showPicker = false
        },
    )
}

/** 表单里的选择行外壳：底色圆角 + 左图标（可选）+ 文本（空则灰显）+ 尾箭头 */
@Composable
private fun SelectChip(
    text: String,
    empty: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    iconKey: String? = null,
) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(14.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant)
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (iconKey != null) {
            AccountIconImage(iconKey = iconKey, size = IjiIconSize.Inline)
            Spacer(Modifier.width(6.dp))
        }
        Text(
            text,
            style = MaterialTheme.typography.bodyMedium,
            color = if (empty) TextSecondary else MaterialTheme.colorScheme.onSurface,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            modifier = Modifier.weight(1f),
        )
        Icon(
            MiuixIcons.ChevronForward,
            contentDescription = null,
            tint = TextSecondary,
            modifier = Modifier.size(18.dp),
        )
    }
}

/** 账户选择弹窗：单选、点行即回填；[allowNone] 时顶部多一个「不指定」（回填空串） */
@Composable
private fun AccountPickerDialog(
    show: Boolean,
    accountOptions: List<String>,
    selected: String,
    allowNone: Boolean,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    IjiDialog(
        show = show,
        onDismissRequest = onDismiss,
        title = "选择账户",
        showDismiss = false,
        confirmText = "关闭",
        onConfirm = onDismiss,
    ) {
        if (accountOptions.isEmpty()) {
            Text(
                "还没有资产账户，请先到「资产」页添加",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                modifier = Modifier.padding(vertical = 12.dp),
            )
            return@IjiDialog
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 360.dp)
                .verticalScroll(rememberScrollState()),
        ) {
            if (allowNone) {
                PickerRow(
                    label = "不指定",
                    selected = selected.isBlank(),
                    onClick = { onPick("") },
                )
            }
            accountOptions.forEach { name ->
                PickerRow(
                    label = name,
                    selected = name == selected,
                    iconKey = name,
                    onClick = { onPick(name) },
                )
            }
        }
    }
}

/** 选择弹窗里的一行：左图标（可选）+ 名称 + 选中勾 */
@Composable
private fun PickerRow(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    iconKey: String? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(vertical = 12.dp, horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (iconKey != null) {
            AccountIconImage(iconKey = iconKey, size = IjiIconSize.Action)
            Spacer(Modifier.width(10.dp))
        }
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        if (selected) {
            Icon(
                Icons.Default.Check,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

/**
 * 组合付款拆分编辑：每行「账户 + 金额」。
 * 合计校验（≥2 个有效账户、等于模板金额）在保存时做，这里只给实时合计提示；
 * 删光所有行 = 不拆分。
 */
@Composable
private fun SplitsEditor(
    splits: List<PaymentSplit>,
    totalCents: Long,
    accountOptions: List<String>,
    onChange: (List<PaymentSplit>) -> Unit,
) {
    // 非 null = 正在为第 idx 行选账户
    var pickerIndex by remember { mutableStateOf<Int?>(null) }
    val sumCents = splits.sumOf { it.amountCents }
    val diffCents = totalCents - sumCents

    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(
                "组合付款（可选）",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                modifier = Modifier.padding(start = 4.dp),
            )
            Spacer(Modifier.weight(1f))
            if (splits.isEmpty()) {
                IjiTextAction(
                    text = "＋ 添加账户",
                    compact = true,
                    onClick = { onChange(splits + PaymentSplit()) },
                )
            }
        }
        splits.forEachIndexed { index, split ->
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                SelectChip(
                    text = split.account.ifBlank { "选择账户" },
                    empty = split.account.isBlank(),
                    iconKey = split.account.takeIf { it.isNotBlank() },
                    onClick = { pickerIndex = index },
                    modifier = Modifier.weight(1f),
                )
                Box(modifier = Modifier.width(104.dp)) {
                    AmountField(
                        amountCents = split.amountCents,
                        onChanged = { cents ->
                            onChange(
                                splits.mapIndexed { i, s -> if (i == index) s.copy(amountCents = cents) else s },
                            )
                        },
                        label = "金额",
                    )
                }
                // 删光即回到「不拆分」
                IjiInlineIconAction(
                    MiuixIcons.Close,
                    contentDescription = "移除该账户",
                    onClick = { onChange(splits.filterIndexed { i, _ -> i != index }) },
                )
            }
        }

        if (splits.isNotEmpty()) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                IjiTextAction(
                    text = "＋ 添加账户",
                    compact = true,
                    onClick = { onChange(splits + PaymentSplit()) },
                )
                Spacer(Modifier.weight(1f))
                Text(
                    when {
                        totalCents == 0L -> "先填模板金额"
                        diffCents == 0L -> "合计 ${formatMoney(sumCents)} · 与金额一致"
                        diffCents > 0L -> "还差 ${formatMoney(diffCents)}"
                        else -> "超出 ${formatMoney(-diffCents)}"
                    },
                    style = MaterialTheme.typography.bodySmall,
                    color = if (totalCents > 0L && diffCents == 0L) IncomeGreen else TextSecondary,
                )
            }
        }
    }

    val picked = pickerIndex
    if (picked != null) {
        AccountPickerDialog(
            show = true,
            accountOptions = accountOptions,
            selected = splits.getOrNull(picked)?.account.orEmpty(),
            allowNone = false,
            onDismiss = { pickerIndex = null },
            onPick = { name ->
                onChange(splits.mapIndexed { i, s -> if (i == picked) s.copy(account = name) else s })
                pickerIndex = null
            },
        )
    }
}

/**
 * 金额录入：元 → 分。
 * 文本是输入过程的唯一真源，仅当外部 [amountCents] 与文本解析值不一致时才覆盖，
 * 否则每敲一个字符都会被重写成 "3000.0"，无法连续输入；小数点只保留第一个。
 */
@Composable
private fun AmountField(
    amountCents: Long,
    onChanged: (Long) -> Unit,
    label: String = "金额（元）",
) {
    var text by remember { mutableStateOf(centsToText(amountCents)) }
    LaunchedEffect(amountCents) {
        val parsed = ((text.toDoubleOrNull() ?: 0.0) * 100).toLong()
        if (parsed != amountCents) text = centsToText(amountCents)
    }
    IjiFormTextField(
        value = text,
        onValueChange = { raw ->
            val filtered = buildString {
                var dotSeen = false
                for (c in raw) {
                    when {
                        c.isDigit() -> append(c)
                        c == '.' && !dotSeen -> {
                            append(c)
                            dotSeen = true
                        }
                    }
                }
            }
            text = filtered
            onChanged((filtered.toDoubleOrNull() ?: 0.0).let { (it * 100).toLong() })
        },
        modifier = Modifier.fillMaxWidth(),
        placeholder = label,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )
}

@Composable
private fun TypeChip(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(Radius.pill))
            .background(if (selected) MiuixPrimary else ijiFormFillColor())
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            style = MaterialTheme.typography.bodyMedium,
            color = if (selected) Color.White else MaterialTheme.colorScheme.onSurface,
        )
    }
}

/** 标签选择行：已选标签在行内列举；弹窗与记一笔面板同一套（多选 + 新建写回标签库） */
@Composable
private fun TagsField(
    tags: List<String>,
    onChange: (List<String>) -> Unit,
    modifier: Modifier = Modifier,
) {
    var showPicker by remember { mutableStateOf(false) }
    val context = LocalContext.current
    SelectChip(
        text = tags.joinToString(" · ").ifBlank { "标签（可选）" },
        empty = tags.isEmpty(),
        onClick = { showPicker = true },
        modifier = modifier,
    )
    TagSelectDialog(
        show = showPicker,
        initial = tags,
        context = context,
        onConfirm = {
            onChange(it)
            showPicker = false
        },
        onDismiss = { showPicker = false },
    )
}
