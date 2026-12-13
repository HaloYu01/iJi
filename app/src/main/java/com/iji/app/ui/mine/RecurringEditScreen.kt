package com.iji.app.ui.mine

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.iji.app.MainViewModel
import com.iji.app.data.model.RecurrenceFreq
import com.iji.app.data.model.RecurringRule
import com.iji.app.data.model.TransactionType
import com.iji.app.data.model.advance
import com.iji.app.data.repository.CategoryCatalog
import com.iji.app.ui.add.TagSelectDialog
import com.iji.app.ui.components.AccountIconImage
import com.iji.app.ui.components.CategoryPickerGrid
import com.iji.app.ui.components.IjiDialog
import com.iji.app.ui.components.IjiFormCard
import com.iji.app.ui.components.IjiFormDivider
import com.iji.app.ui.components.IjiFormTextField
import com.iji.app.ui.components.IjiSwitchRow
import com.iji.app.ui.components.LocalSnackbarController
import com.iji.app.ui.components.WheelOptionDialog
import com.iji.app.ui.components.ijiIconFocusRing
import com.iji.app.ui.components.ijiTopBarContentPadding
import com.iji.app.ui.components.ijiPageBottomPadding
import com.iji.app.ui.theme.IjiIconSize
import com.iji.app.ui.theme.LocalDimens
import com.iji.app.ui.theme.MiuixPrimary
import com.iji.app.ui.theme.Radius
import com.iji.app.ui.theme.TextSecondary
import com.iji.app.ui.theme.minTouchTarget
import com.iji.app.ui.util.ijiFormFillColor
import com.iji.app.ui.util.sharedMainViewModel
import com.iji.app.ui.components.topbar.LiquidTopBarButton
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.extended.ChevronForward
import top.yukonga.miuix.kmp.icon.extended.Ok
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** 频率文案（列表页与编辑页共用） */
internal val FREQ_LABEL: Map<RecurrenceFreq, String> = mapOf(
    RecurrenceFreq.DAILY to "每天",
    RecurrenceFreq.WEEKLY to "每周",
    RecurrenceFreq.MONTHLY to "每月",
    RecurrenceFreq.YEARLY to "每年",
)

private val MD_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("M月d日", Locale.CHINA)
private val YMD_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("yyyy年M月d日", Locale.CHINA)
private val WEEKDAY_CN = arrayOf("周一", "周二", "周三", "周四", "周五", "周六", "周日")

internal fun dateLabel(d: LocalDate, today: LocalDate): String {
    val date = if (d.year == today.year) MD_FORMAT.format(d) else YMD_FORMAT.format(d)
    return "$date ${WEEKDAY_CN[d.dayOfWeek.value - 1]}"
}

/** 账户行槽位：主账户（非转账的账户 / 转账的转出）与转账转入 */
private enum class AccountSlot { MAIN, TO }

/**
 * 周期账单编辑页（新建 / 修改同页；路由 `recurring_edit/{ruleId}`，`new` = 新建）。
 * 独立页面而非弹窗：分类宫格 + 转出/转入账户 + 标签等内容多，弹窗放不下。
 */
@Composable
fun RecurringEditScreen(ruleId: String, onBack: () -> Unit) {
    val snackbar = LocalSnackbarController.current
    val app: MainViewModel = sharedMainViewModel()
    val accounts by app.accounts.collectAsStateWithLifecycle()
    val currentLedger by app.currentLedger.collectAsStateWithLifecycle()
    val today = remember { LocalDate.now() }

    val editId = ruleId.toLongOrNull()
    // recurringRules 是进程启动即加载的内存快照，从列表页点进来必然已就绪
    val existing = remember(editId) { editId?.let { id -> app.recurringRules.firstOrNull { it.id == id } } }

    var draft by remember(editId) {
        mutableStateOf(
            existing ?: RecurringRule(
                type = TransactionType.EXPENSE,
                categoryId = CategoryCatalog.expenses.firstOrNull()?.id ?: "",
                amountCents = 0L,
                freq = RecurrenceFreq.MONTHLY,
                nextRunDate = today,
                account = accounts.firstOrNull()?.name ?: "现金",
                ledgerId = currentLedger,
            ),
        )
    }
    // 新建页打开早于账户流发射时补一次默认账户（「现金」不是真实账户，会被覆盖）
    LaunchedEffect(accounts) {
        val opts = accounts.map { it.name }
        if (editId == null && accounts.isNotEmpty() && draft.account !in opts) {
            draft = draft.copy(account = opts.first())
        }
    }

    // 可选日期窗口：允许回看 30 天（逾期未执行的规则），最长排到一年后
    val dateOptions = remember {
        buildList { for (i in -30..365) add(today.plusDays(i.toLong())) }
    }
    val ledgerOptions = app.ledgers.toList()
    val accountOptions = remember(accounts) {
        accounts.map { it.name }.filter { it.isNotBlank() }.distinct()
    }

    var showFreq by remember { mutableStateOf(false) }
    var showDate by remember { mutableStateOf(false) }
    var showLedger by remember { mutableStateOf(false) }
    var pickingAccount by remember { mutableStateOf<AccountSlot?>(null) }
    var showTags by remember { mutableStateOf(false) }

    fun save() {
        val d = draft
        if (d.amountCents <= 0L) {
            snackbar.show("请填写金额")
            return
        }
        if (d.type == TransactionType.TRANSFER) {
            if (d.account.isBlank() || d.toAccount.isBlank()) {
                snackbar.show("请选择转出与转入账户")
                return
            }
            if (d.account == d.toAccount) {
                snackbar.show("转出与转入账户不能相同")
                return
            }
        } else if (d.categoryId.isBlank()) {
            snackbar.show("请选择分类")
            return
        }
        // 落库在 viewModelScope 里进行，页面先退不影响回填 id
        if (d.id == 0L) {
            app.addRecurringRule(
                type = d.type,
                categoryId = d.categoryId,
                amountCents = d.amountCents,
                note = d.note,
                account = d.account,
                toAccount = d.toAccount,
                tags = d.tags,
                excludeFromStats = d.excludeFromStats,
                excludeFromBudget = d.excludeFromBudget,
                freq = d.freq,
                startDate = d.nextRunDate,
                ledgerId = d.ledgerId,
            )
        } else {
            app.updateRecurringRule(d)
        }
        onBack()
    }

    MineSubPage(
        title = if (editId == null) "新建周期账单" else "编辑周期账单",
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
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        listOf(TransactionType.EXPENSE, TransactionType.INCOME, TransactionType.TRANSFER).forEach { type ->
                            TypeChip(
                                label = when (type) {
                                    TransactionType.EXPENSE -> "支出"
                                    TransactionType.INCOME -> "收入"
                                    TransactionType.TRANSFER -> "转账"
                                },
                                selected = draft.type == type,
                                onClick = { draft = draft.withType(type) },
                            )
                        }
                    }

                    // 转账没有分类语义（与记一笔一致），只有收支显示分类宫格
                    if (draft.type != TransactionType.TRANSFER) {
                        Column {
                            Text(
                                "分类",
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                modifier = Modifier.padding(start = 4.dp, bottom = 6.dp),
                            )
                            val parents = CategoryCatalog.parentsOfType(draft.type)
                            if (parents.isEmpty()) {
                                Text(
                                    "该类型下还没有分类，请先到「分类管理」里添加",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = TextSecondary,
                                )
                            } else {
                                var expandedParentId by remember { mutableStateOf<String?>(null) }
                                CategoryPickerGrid(
                                    type = draft.type,
                                    selectedParentId = CategoryCatalog.of(draft.categoryId).let { it.parentId ?: it.id },
                                    selectedCategoryId = draft.categoryId,
                                    expandedParentId = expandedParentId,
                                    onParentClick = { id ->
                                        if (CategoryCatalog.childrenOf(id).isEmpty()) {
                                            draft = draft.copy(categoryId = id)
                                        } else {
                                            expandedParentId = if (expandedParentId == id) null else id
                                        }
                                    },
                                    onSelectCategory = { draft = draft.copy(categoryId = it) },
                                )
                            }
                        }
                    }

                    AmountField(
                        amountCents = draft.amountCents,
                        onChanged = { draft = draft.copy(amountCents = it) },
                    )
                }
            }

            IjiFormCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    PickRow(
                        title = "重复频率",
                        value = FREQ_LABEL[draft.freq] ?: draft.freq.name,
                        onClick = { showFreq = true },
                    )
                    PickRow(
                        title = "下次执行",
                        value = dateLabel(draft.nextRunDate, today),
                        onClick = { showDate = true },
                    )
                }
            }

            IjiFormCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    if (draft.type == TransactionType.TRANSFER) {
                        PickRow(
                            title = "转出账户",
                            value = draft.account.ifBlank { "请选择" },
                            onClick = { pickingAccount = AccountSlot.MAIN },
                            leading = { AccountIconImage(iconKey = draft.account, size = IjiIconSize.Inline) },
                        )
                        PickRow(
                            title = "转入账户",
                            value = draft.toAccount.ifBlank { "请选择" },
                            onClick = { pickingAccount = AccountSlot.TO },
                            leading = { AccountIconImage(iconKey = draft.toAccount, size = IjiIconSize.Inline) },
                        )
                    } else {
                        PickRow(
                            title = "账户",
                            value = draft.account.ifBlank { "请选择" },
                            onClick = { pickingAccount = AccountSlot.MAIN },
                            leading = { AccountIconImage(iconKey = draft.account, size = IjiIconSize.Inline) },
                        )
                    }
                    PickRow(
                        title = "记入账本",
                        value = draft.ledgerId,
                        onClick = { showLedger = true },
                    )
                }
            }

            IjiFormCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    PickRow(
                        title = "标签（可选）",
                        value = draft.tags.joinToString(" · ").ifBlank { "未选择" },
                        onClick = { showTags = true },
                    )
                    IjiFormTextField(
                        value = draft.note,
                        onValueChange = { draft = draft.copy(note = it.take(50)) },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = "备注（可选）",
                    )
                }
            }

            // 统计口径开关只对收支有意义；转账天然不计入（见下方提示文案）
            if (draft.type != TransactionType.TRANSFER) {
                IjiFormCard {
                    Column {
                        // 开关语义是「计入」，排除项取反
                        IjiSwitchRow(
                            title = "计入收支",
                            desc = "关闭后自动生成的账单不计入收支统计与分类汇总",
                            checked = !draft.excludeFromStats,
                            onCheckedChange = { draft = draft.copy(excludeFromStats = !it) },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        )
                        IjiFormDivider()
                        IjiSwitchRow(
                            title = "计入预算",
                            desc = "关闭后不计入预算进度（仍计入收支）",
                            checked = !draft.excludeFromBudget,
                            onCheckedChange = { draft = draft.copy(excludeFromBudget = !it) },
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 12.dp),
                        )
                    }
                }
            }

            if (draft.type == TransactionType.TRANSFER) {
                Text(
                    "转账生成的账单不计入收支与预算统计",
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    modifier = Modifier.padding(start = 4.dp),
                )
            }
        }
    }

    WheelOptionDialog(
        show = showFreq,
        options = RecurrenceFreq.entries.toList(),
        selected = draft.freq,
        title = "重复频率",
        label = { FREQ_LABEL[it] ?: it.name },
        onDismissRequest = { showFreq = false },
        onConfirm = {
            draft = draft.copy(freq = it, nextRunDate = it.advance(draft.nextRunDate))
            showFreq = false
        },
    )

    WheelOptionDialog(
        show = showDate,
        options = dateOptions,
        selected = draft.nextRunDate,
        title = "下次执行日期",
        label = { dateLabel(it, today) },
        onDismissRequest = { showDate = false },
        onConfirm = {
            draft = draft.copy(nextRunDate = it)
            showDate = false
        },
    )

    WheelOptionDialog(
        show = showLedger,
        options = ledgerOptions,
        selected = draft.ledgerId,
        title = "选择账本",
        onDismissRequest = { showLedger = false },
        onConfirm = {
            draft = draft.copy(ledgerId = it)
            showLedger = false
        },
    )

    val slot = pickingAccount
    if (slot != null) {
        AccountSelectDialog(
            accounts = accountOptions,
            selected = if (slot == AccountSlot.MAIN) draft.account else draft.toAccount,
            title = if (slot == AccountSlot.MAIN && draft.type == TransactionType.TRANSFER) "选择转出账户" else "选择账户",
            onDismiss = { pickingAccount = null },
            onPick = { name ->
                draft = if (slot == AccountSlot.MAIN) draft.copy(account = name) else draft.copy(toAccount = name)
                pickingAccount = null
            },
        )
    }

    TagSelectDialog(
        show = showTags,
        initial = draft.tags,
        context = androidx.compose.ui.platform.LocalContext.current,
        onConfirm = {
            draft = draft.copy(tags = it)
            showTags = false
        },
        onDismiss = { showTags = false },
    )
}

/** 换类型：分类跟着迁到目标类型（转账固定挂「转账」分类），转入账户只对转账保留 */
private fun RecurringRule.withType(type: TransactionType): RecurringRule {
    val categoryId = when (type) {
        TransactionType.TRANSFER -> CategoryCatalog.transfers.firstOrNull()?.id.orEmpty()
        else -> {
            val list = if (type == TransactionType.INCOME) CategoryCatalog.incomes else CategoryCatalog.expenses
            val current = CategoryCatalog.of(categoryId)
            if (current.type == type && list.any { it.id == categoryId }) categoryId
            else list.firstOrNull()?.id.orEmpty()
        }
    }
    return copy(
        type = type,
        categoryId = categoryId,
        toAccount = if (type == TransactionType.TRANSFER) toAccount else "",
    )
}

/** 账户选择弹窗（带图标）：点行即回填 */
@Composable
private fun AccountSelectDialog(
    accounts: List<String>,
    selected: String,
    title: String?,
    onDismiss: () -> Unit,
    onPick: (String) -> Unit,
) {
    IjiDialog(
        show = true,
        onDismissRequest = onDismiss,
        title = title,
        showDismiss = false,
        confirmText = "关闭",
        onConfirm = onDismiss,
    ) {
        if (accounts.isEmpty()) {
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
            accounts.forEach { name ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable { onPick(name) }
                        .padding(vertical = 10.dp, horizontal = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AccountIconImage(iconKey = name, size = IjiIconSize.Action)
                    Spacer(Modifier.width(10.dp))
                    Text(name, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    if (name == selected) {
                        Icon(
                            Icons.Default.Check,
                            contentDescription = null,
                            tint = MaterialTheme.colorScheme.primary,
                            modifier = Modifier.size(18.dp),
                        )
                    }
                }
            }
        }
    }
}

/** 表单里的「点开选值」行：标题 + 值 + 尾箭头，可选前置图标（账户用） */
@Composable
private fun PickRow(
    title: String,
    value: String,
    onClick: () -> Unit,
    leading: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.lg))
            .background(ijiFormFillColor())
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (leading != null) {
            leading()
            Spacer(Modifier.width(10.dp))
        }
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            Text(value, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
        Icon(
            MiuixIcons.ChevronForward,
            contentDescription = null,
            tint = TextSecondary,
            modifier = Modifier.size(18.dp),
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
 * 金额录入：元 → 分。文本是输入过程的唯一真源，仅在外部值与文本解析值不一致时覆盖，
 * 否则每敲一个字符都会被重写成 "3000.0"，无法连续输入；小数点只保留第一个。
 */
@Composable
private fun AmountField(
    amountCents: Long,
    onChanged: (Long) -> Unit,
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
        placeholder = "金额（元）",
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )
}

/** 类型选择小胶囊 */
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
