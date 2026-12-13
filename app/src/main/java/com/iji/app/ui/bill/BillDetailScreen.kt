package com.iji.app.ui.bill

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.focus.onFocusChanged
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.SubcomposeAsyncImage
import coil3.request.ImageRequest
import coil3.request.crossfade
import com.iji.app.MainViewModel
import com.iji.app.data.model.Currency
import com.iji.app.data.model.CurrencyDisplay
import com.iji.app.data.model.ReimburseState
import com.iji.app.data.model.Transaction
import com.iji.app.data.model.label
import com.iji.app.data.model.netCents
import com.iji.app.data.model.TransactionType
import com.iji.app.data.repository.CategoryCatalog
import com.iji.app.data.repository.SettingsRepository
import com.iji.app.data.repository.TagStore
import com.iji.app.ui.add.AddTransactionSheet
import com.iji.app.ui.assets.borrowDirectionOfCategory
import com.iji.app.ui.components.AccountIconImage
import com.iji.app.ui.components.AttachmentViewerDialog
import com.iji.app.ui.components.ChoiceRow
import com.iji.app.ui.components.CategoryPickerGrid
import com.iji.app.ui.components.CategoryIconImage
import com.iji.app.ui.components.ContentState
import com.iji.app.ui.components.IjiDialog
import com.iji.app.ui.components.IjiInlineIconAction
import com.iji.app.ui.components.IjiPrimaryButton
import com.iji.app.ui.components.IjiSettingsDivider
import com.iji.app.ui.components.IjiTextAction
import com.iji.app.ui.components.IjiTrailingIcon
import com.iji.app.ui.components.RegisterOverlayBackLayer
import com.iji.app.ui.components.StateView
import com.iji.app.ui.components.formatMoney
import com.iji.app.ui.components.formatSignedMoney
import com.iji.app.ui.components.formatTime
import com.iji.app.ui.components.ijiGlassSheetSurface
import com.iji.app.ui.components.ijiIconFocusRing
import com.iji.app.ui.components.ijiTopBarContentPadding
import com.iji.app.ui.components.ijiPageBottomPadding
import com.iji.app.ui.components.topbar.LiquidTopBarButton
import com.iji.app.ui.effects.glass.LocalAppBackdrop
import com.iji.app.ui.components.parseCents
import com.iji.app.ui.components.sanitizeAmountInput
import com.iji.app.ui.mine.LocalSubPageTopBarBackdrop
import com.iji.app.ui.mine.MineSubPage
import com.iji.app.ui.theme.AppleRed
import com.iji.app.ui.theme.ExpenseAmount
import com.iji.app.ui.theme.IjiIconSize
import com.iji.app.ui.theme.IncomeGreen
import com.iji.app.ui.theme.LocalDimens
import com.iji.app.ui.components.ijiSwitchColors
import com.iji.app.ui.theme.MiuixPrimary
import com.iji.app.ui.theme.Radius
import com.iji.app.ui.theme.TextSecondary
import com.iji.app.ui.theme.minTouchTarget
import com.iji.app.ui.util.sharedMainViewModel
import java.time.LocalDate
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults
import top.yukonga.miuix.kmp.basic.NumberPicker
import top.yukonga.miuix.kmp.basic.Switch
import top.yukonga.miuix.kmp.overlay.OverlayBottomSheet
import top.yukonga.miuix.kmp.theme.MiuixTheme
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.basic.ArrowRight
import top.yukonga.miuix.kmp.icon.basic.Check
import top.yukonga.miuix.kmp.icon.extended.Add
import top.yukonga.miuix.kmp.icon.extended.Close
import top.yukonga.miuix.kmp.icon.extended.Delete
import top.yukonga.miuix.kmp.icon.extended.Edit

/** 详情页可单改的字段：金额 / 日期 / 账户 / 账本 / 分类 / 标签 / 附件 / 关联账单 */
private enum class BillEditor { AMOUNT, DATE, ACCOUNT, LEDGER, CATEGORY, TAGS, ATTACHMENTS, RELATED }

/*账单详情（独立页面）：点列表里任意一笔进来。*/
@Composable
fun BillDetailScreen(
    txId: Long,
    /** 进页即展开编辑面板（列表行侧滑的「编辑」入口） */
    startInEdit: Boolean = false,
    onBack: () -> Unit = {},
    /** 跳到另一笔账单详情（关联账单导航） */
    onOpenBill: (Long) -> Unit = {},
    app: MainViewModel = sharedMainViewModel(),
) {
    val tx by remember(txId) { app.transactionById(txId) }
        .collectAsStateWithLifecycle(initialValue = null)
    // 首帧还没读到数据时不能判定「不存在」，否则冷启动会先闪一下空态
    val ready by app.transactionsReady.collectAsStateWithLifecycle()
    val accounts by app.accounts.collectAsStateWithLifecycle()

    var editing by remember { mutableStateOf(startInEdit) }
    var refunding by remember { mutableStateOf(false) }
    var confirmingDelete by remember { mutableStateOf(false) }
    var viewingAttachment by remember { mutableStateOf(-1) }
    // 单字段编辑统一走底部浮动面板；shownEditor / session 只在「打开」边沿推进 ——
    // 直接用 show 当内容 key 会让收起动画中途把表单重建回默认值
    var editor by remember { mutableStateOf<BillEditor?>(null) }
    var shownEditor by remember { mutableStateOf<BillEditor?>(null) }
    var editorSession by remember { mutableIntStateOf(0) }
    LaunchedEffect(editor) {
        val target = editor
        if (target != null) {
            shownEditor = target
            editorSession++
        }
    }

    val bill = tx
    // 账户候选只取资产页里真实存在的账户，不拼内置的现金 / 银行卡等虚构项
    val accountOptions = remember(accounts) {
        accounts.map { it.name }.filter { it.isNotBlank() }.distinct()
    }
    // 账户名 → 图标 key：详情页「收支账户」行要显示资产页那套 logo
    val accountIcons = remember(accounts) {
        accounts.filter { it.name.isNotBlank() }.associate { it.name to it.iconKey.ifBlank { it.name } }
    }

    MineSubPage(
        title = "账单详情",
        onBack = onBack,
        endAction = if (bill != null) {
            { backdropAlpha, shadowAlpha ->
                LiquidTopBarButton(
                    onClick = { confirmingDelete = true },
                    icon = MiuixIcons.Delete,
                    contentDescription = "删除",
                    backdrop = LocalSubPageTopBarBackdrop.current,
                    backdropAlpha = backdropAlpha,
                    shadowAlpha = shadowAlpha,
                )
            }
        } else {
            null
        },
    ) {
        when {
            bill == null && !ready -> Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                StateView(state = ContentState.Loading("加载中"), areaVerticalPadding = 8.dp)
            }

            bill == null -> Box(
                modifier = Modifier.weight(1f).fillMaxWidth(),
                contentAlignment = Alignment.Center,
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    StateView(
                        state = ContentState.Empty("这笔账单不存在或已被删除"),
                        areaVerticalPadding = 8.dp,
                    )
                    IjiTextAction(text = "返回", onClick = onBack)
                }
            }

            else -> {
                BillDetailBody(
                    tx = bill,
                    app = app,
                    canEditAccount = canEditAccount(bill) && bill.account in accountOptions,
                    accountIcons = accountIcons,
                    onEditAmount = { editor = BillEditor.AMOUNT },
                    onEditDate = { editor = BillEditor.DATE },
                    onEditAccount = { editor = BillEditor.ACCOUNT },
                    onEditLedger = { editor = BillEditor.LEDGER },
                    onEditCategory = { editor = BillEditor.CATEGORY },
                    onEditTags = { editor = BillEditor.TAGS },
                    onEditAttachments = { editor = BillEditor.ATTACHMENTS },
                    onEditRelated = { editor = BillEditor.RELATED },
                    onEditRefund = { refunding = true },
                    onOpenAttachment = { index -> viewingAttachment = index },
                    onOpenRelated = onOpenBill,
                    // 键盘弹出时压掉视口（edge-to-edge 不会自动缩窗口），备注行才滚得出来
                    modifier = Modifier.weight(1f).imePadding(),
                )
                BottomActions(
                    canRefund = canRefund(bill),
                    onRefund = { refunding = true },
                    onEdit = { editing = true },
                )
            }
        }
    }

    val detail = bill ?: return
    val currency = currencyOf(app, detail.ledgerId)

    // ── 单字段编辑：统一底部浮动面板（与「记一笔」同款，可按住顶栏拖动收起）──
    // 金额 / 日期 / 账户 / 账本 / 分类走 updateTransaction（回滚旧余额 → 重放新余额）；
    // 标签 / 附件 / 关联账单不碰余额，走 setBillDetails / setRelatedBills
    BillEditSheet(
        show = editor != null,
        onDismiss = { editor = null },
    ) {
        // 只在「打开」边沿重建表单：收起动画期间内容不变，避免闪回旧值
        key(shownEditor, editorSession) {
            when (shownEditor) {
                BillEditor.AMOUNT -> AmountEditor(
                    tx = detail,
                    onDone = { cents ->
                        editor = null
                        if (cents != detail.amountCents) {
                            app.applyEdit(detail, detail.copy(amountCents = cents))
                        }
                    },
                )

                BillEditor.DATE -> DateEditor(
                    tx = detail,
                    onDone = { date, minuteOfDay ->
                        editor = null
                        if (date != detail.date || minuteOfDay != detail.minuteOfDay) {
                            app.applyEdit(detail, detail.copy(date = date, minuteOfDay = minuteOfDay))
                        }
                    },
                )

                BillEditor.ACCOUNT -> OptionEditor(
                    title = "收支账户",
                    options = accountOptions,
                    selected = detail.account,
                    emptyHint = "还没有资产账户，先在资产页添加",
                    // 图标只取真实账户的 iconKey：已删除账户没有图标，也就不会出现在列表里
                    iconKeyOf = { accountIcons[it] },
                    onPick = { picked ->
                        editor = null
                        if (picked != detail.account) {
                            app.applyEdit(detail, detail.copy(account = picked))
                        }
                    },
                )

                BillEditor.LEDGER -> OptionEditor(
                    title = "所属账本",
                    options = app.ledgers.toList(),
                    selected = detail.ledgerId,
                    emptyHint = "还没有账本",
                    onPick = { picked ->
                        editor = null
                        if (picked != detail.ledgerId) {
                            app.applyEdit(detail, detail.copy(ledgerId = picked))
                        }
                    },
                )

                BillEditor.CATEGORY -> CategoryEditor(
                    type = detail.type,
                    selectedId = detail.categoryId,
                    onPick = { id ->
                        editor = null
                        if (id != detail.categoryId) {
                            app.applyEdit(detail, detail.copy(categoryId = id))
                        }
                    },
                )

                BillEditor.TAGS -> TagsEditor(
                    initial = detail.tags,
                    onDone = { tags ->
                        editor = null
                        app.setBillDetails(detail, tags = tags)
                    },
                )

                BillEditor.ATTACHMENTS -> AttachmentsEditor(
                    attachments = detail.attachments,
                    onDone = { list ->
                        editor = null
                        app.setBillDetails(detail, attachments = list)
                    },
                )

                BillEditor.RELATED -> RelatedEditor(
                    tx = detail,
                    app = app,
                    onDone = { ids ->
                        editor = null
                        app.setRelatedBills(detail, ids)
                    },
                )

                null -> Unit
            }
        }
    }

    AttachmentViewerDialog(
        show = viewingAttachment >= 0,
        attachments = detail.attachments,
        startIndex = viewingAttachment.coerceAtLeast(0),
        onDismissRequest = { viewingAttachment = -1 },
    )

    // 完整编辑面板：改类型 / 组合付款 / 折扣 / 对方资料都在这里（字段联动多，不拆）
    AddTransactionSheet(
        show = editing,
        existing = detail,
        onDismiss = { editing = false },
            onConfirm = { draft ->
                app.updateTransaction(
                    detail, draft.type, draft.categoryId, draft.amountCents, draft.note,
                    draft.account, draft.tags, draft.date, draft.excludeFromStats,
                    draft.excludeFromBudget, draft.reimburse, draft.discountCents, draft.attachments,
                    draft.merchant, draft.counterparty, draft.counterpartyContact, draft.counterpartyOrg,
                    draft.reimburseState, draft.reconciled,
                    ledgerId = draft.ledgerId, transferToAccount = draft.transferToAccount,
                    splits = draft.splits,
                    minuteOfDay = draft.minuteOfDay,
                    feeCents = draft.feeCents,
                )
                editing = false
            },
        )

    // 标注退款：不另记一笔，直接把已退金额写在本账单上（统计/余额按净额联动）
    if (refunding) {
        com.iji.app.ui.components.RefundAmountDialog(
            tx = detail,
            onDismissRequest = { refunding = false },
            onConfirm = { cents ->
                refunding = false
                app.setRefundedCents(detail, cents)
            },
        )
    }

    IjiDialog(
        show = confirmingDelete,
        onDismissRequest = { confirmingDelete = false },
        title = "删除账单",
        summary = "确定删除「${CategoryCatalog.of(detail.categoryId).name} " +
            "${formatSignedMoney(detail.type, detail.amountCents, currency)}」这笔账单吗？删除后余额会同步回滚。",
        confirmText = "删除",
        confirmColor = AppleRed,
        onConfirm = {
            confirmingDelete = false
            app.deleteTransaction(detail)
            onBack()
        },
    )
}

/** 退款只对「正向支出」开放：退款自己、收入、转账都没有「再退一次」的语义 */
private fun canRefund(tx: Transaction): Boolean =
    tx.type == TransactionType.EXPENSE && tx.amountCents > 0L

/**
 * 账户可单改的前提：单账户、非转账。
 * 转账是「转出 → 转入」两侧，组合付款拆在多个账户上 —— 单改一侧会让账不平。
 */
private fun canEditAccount(tx: Transaction): Boolean =
    tx.type != TransactionType.TRANSFER && tx.splits.isEmpty()

/** 账单所属账本的展示币种：跨账本进来时不能借当前账本的符号 */
@Composable
private fun currencyOf(app: MainViewModel, ledgerId: String): Currency {
    // 遍历 SnapshotStateList 会登记读取，账本改币种后本页跟着刷新
    val code = app.ledgerInfos.firstOrNull { it.name == ledgerId }?.currency
    return if (code.isNullOrBlank()) CurrencyDisplay.current else Currency.of(code)
}

/** 单字段修改统一入口：updateTransaction 会先回滚旧余额、再应用新余额 */
private fun MainViewModel.applyEdit(old: Transaction, new: Transaction) {
    updateTransaction(
        old = old,
        type = new.type,
        categoryId = new.categoryId,
        amountCents = new.amountCents,
        note = new.note,
        account = new.account,
        tags = new.tags,
        date = new.date,
        excludeFromStats = new.excludeFromStats,
        excludeFromBudget = new.excludeFromBudget,
        reimburse = new.reimburse,
        discountCents = new.discountCents,
        attachments = new.attachments,
        merchant = new.merchant,
        counterparty = new.counterparty,
        counterpartyContact = new.counterpartyContact,
        counterpartyOrg = new.counterpartyOrg,
        reimburseState = new.reimburseState,
        reconciled = new.reconciled,
        ledgerId = new.ledgerId,
        transferToAccount = new.transferToAccount,
        splits = new.splits,
        minuteOfDay = new.minuteOfDay,
        feeCents = new.feeCents,
    )
}

@Composable
private fun BillDetailBody(
    tx: Transaction,
    app: MainViewModel,
    canEditAccount: Boolean,
    accountIcons: Map<String, String>,
    onEditAmount: () -> Unit,
    onEditDate: () -> Unit,
    onEditAccount: () -> Unit,
    onEditLedger: () -> Unit,
    onEditCategory: () -> Unit,
    onEditTags: () -> Unit,
    onEditAttachments: () -> Unit,
    onEditRelated: () -> Unit,
    onEditRefund: () -> Unit,
    onOpenAttachment: (Int) -> Unit,
    onOpenRelated: (Long) -> Unit,
    modifier: Modifier = Modifier,
) {
    val currency = currencyOf(app, tx.ledgerId)
    val is24Hour = SettingsRepository.getIs24Hour(LocalContext.current)
    val openFirstAttachment: () -> Unit = { onOpenAttachment(0) }
    // 关联账单：跨账本按 id 取，对方被删除后自动从列表里消失（弱引用）
    val linkedIds = tx.relatedIds
    val linkedBills by remember(linkedIds) { app.transactionsByIds(linkedIds) }
        .collectAsStateWithLifecycle(initialValue = emptyList())
    // 关联账单的查看弹窗：点「关联账单」行打开；勾选/取消走行尾「管理」的编辑器
    var viewingLinked by remember { mutableStateOf(false) }
    // 报销 / 垫付状态选择弹窗：点「报销」行打开，点选即生效
    var showReimburseDialog by remember { mutableStateOf(false) }

    LazyColumn(
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            start = LocalDimens.current.screenPadding,
            end = LocalDimens.current.screenPadding,
            top = ijiTopBarContentPadding(),
            bottom = ijiPageBottomPadding(16.dp),
        ),
        verticalArrangement = Arrangement.spacedBy(LocalDimens.current.cardGap),
    ) {
        item(key = "amount") {
            AmountCard(
                tx = tx,
                currency = currency,
                onEditCategory = onEditCategory.takeIf { tx.type != TransactionType.TRANSFER },
                onEditAmount = onEditAmount,
            )
        }

        item(key = "info") {
            DetailCard {
                DetailRow(
                    label = "账单日期",
                    value = buildString {
                        append(tx.date)
                        val time = formatTime(tx.minuteOfDay, is24Hour)
                        if (time.isNotEmpty()) append(' ').append(time)
                    },
                    onClick = onEditDate,
                    chevron = true,
                )
                IjiSettingsDivider()
                // 账户在资产页里不存在（换过名 / 已删掉）时，不把它当成正常账户展示：
                // 不画 logo、文字转次要色，并明确标「未添加」，避免看起来像真的账户
                val accountMissing = tx.splits.size <= 1 &&
                    tx.account.isNotBlank() &&
                    tx.account !in accountIcons
                DetailRow(
                    label = "收支账户",
                    value = when {
                        tx.type == TransactionType.TRANSFER ->
                            "${tx.account.ifBlank { "未指定" }} → ${tx.transferToAccount.ifBlank { "未指定" }}"
                        tx.splits.size > 1 -> "组合付款（${tx.splits.size} 个账户）"
                        accountMissing -> "${tx.account}（未添加）"
                        else -> tx.account.ifBlank { "未指定" }
                    },
                    // 单一账户且账户仍存在才挂图标：组合付款是多个账户，只画一个会误导
                    leading = tx.account
                        .takeIf { it.isNotBlank() && !accountMissing }
                        ?.let { name -> accountIcons[name] }
                        ?.let { key ->
                            {
                                AccountIconImage(iconKey = key, size = IjiIconSize.Inline)
                            }
                        },
                    onClick = onEditAccount.takeIf { canEditAccount },
                    chevron = canEditAccount,
                    muted = accountMissing || (canEditAccount && tx.account.isBlank()),
                )
                IjiSettingsDivider()
                DetailRow(
                    label = "所属账本",
                    value = tx.ledgerId.ifBlank { "未指定" },
                    onClick = onEditLedger,
                    chevron = true,
                )
            }
        }

        item(key = "extra") {
            DetailCard {
                NoteRow(tx = tx, onSave = { app.setBillDetails(tx, note = it) })
                IjiSettingsDivider()
                DetailRow(
                    label = "标签",
                    value = tx.tags.joinToString("、").ifBlank { "点击添加" },
                    muted = tx.tags.isEmpty(),
                    onClick = onEditTags,
                    chevron = true,
                )
                IjiSettingsDivider()
                DetailRow(
                    label = "附件",
                    value = if (tx.attachments.isEmpty()) "点击添加" else "${tx.attachments.size} 张",
                    muted = tx.attachments.isEmpty(),
                    onClick = if (tx.attachments.isEmpty()) onEditAttachments else openFirstAttachment,
                    chevron = tx.attachments.isEmpty(),
                    trailing = if (tx.attachments.isEmpty()) {
                        null
                    } else {
                        {
                            IjiInlineIconAction(
                                MiuixIcons.Edit,
                                contentDescription = "管理附件",
                                onClick = onEditAttachments,
                                tint = TextSecondary,
                            )
                        }
                    },
                )
            }
        }

        item(key = "link") {
            DetailCard {
                DetailRow(label = "记录方式", value = tx.recordSource.label)
                IjiSettingsDivider()
                // 与附件行同一范式：有关联时点行看内容，行尾「管理」才进选择编辑
                val openLinkedView: () -> Unit = { viewingLinked = true }
                DetailRow(
                    label = "关联账单",
                    value = if (linkedBills.isEmpty()) "点击添加" else "${linkedBills.size} 笔",
                    muted = linkedBills.isEmpty(),
                    onClick = if (linkedBills.isEmpty()) onEditRelated else openLinkedView,
                    chevron = true,
                    trailing = if (linkedBills.isEmpty()) {
                        null
                    } else {
                        {
                            IjiInlineIconAction(
                                MiuixIcons.Edit,
                                contentDescription = "管理关联账单",
                                onClick = onEditRelated,
                                tint = TextSecondary,
                            )
                        }
                    },
                )
                IjiSettingsDivider()
                DetailSwitchRow(
                    label = "已对账",
                    subtitle = "只改标记，不动余额",
                    checked = tx.reconciled,
                    onCheckedChange = { app.setReconciled(tx, it) },
                )
                if (tx.merchant.isNotBlank()) {
                    IjiSettingsDivider()
                    DetailRow(label = "商家", value = tx.merchant)
                }
                if (tx.discountCents > 0L) {
                    IjiSettingsDivider()
                    DetailRow(
                        label = "优惠",
                        value = "${formatMoney(tx.discountCents, currency)}（原价 " +
                            "${formatMoney(tx.amountCents + tx.discountCents, currency)}）",
                    )
                }
                if (tx.splits.isNotEmpty()) {
                    IjiSettingsDivider()
                    DetailRow(
                        label = "组合付款",
                        value = tx.splits.joinToString(" · ") {
                            "${it.account} ${formatMoney(it.amountCents, currency)}"
                        },
                    )
                }
                if (tx.type == TransactionType.TRANSFER && tx.feeCents > 0L) {
                    IjiSettingsDivider()
                    DetailRow(
                        label = "手续费",
                        value = "${formatMoney(tx.feeCents, currency)}（转出共 " +
                            "${formatMoney(tx.amountCents + tx.feeCents, currency)}）",
                    )
                }
                if (tx.counterparty.isNotBlank()) {
                    IjiSettingsDivider()
                    DetailRow(
                        label = "对方",
                        value = listOfNotNull(
                            tx.counterparty,
                            tx.counterpartyOrg.takeIf { it.isNotBlank() },
                            tx.counterpartyContact.takeIf { it.isNotBlank() },
                        ).joinToString(" · "),
                    )
                }
                if (tx.type == TransactionType.EXPENSE && tx.refundedCents > 0L) {
                    IjiSettingsDivider()
                    DetailRow(
                        label = "已退",
                        value = "${formatMoney(tx.refundedCents, currency)} · 净 ${formatMoney(tx.netCents, currency)}",
                        onClick = onEditRefund,
                        chevron = true,
                    )
                }
            }
        }

        // 已关联的账单不在详情里逐笔铺开（信息与跳转都收进编辑器）：
        // 「关联账单」行上的笔数就是存在关联的唯一提示
        item(key = "flags") {
            DetailCard {
                // 报销状态：与记一笔面板同一套状态机（点行弹状态选择）。
                // 仅普通支出显示——借入 / 借出行的状态归借贷状态机管，别从这里改乱
                if (tx.type == TransactionType.EXPENSE &&
                    borrowDirectionOfCategory(tx.categoryId) == null
                ) {
                    DetailRow(
                        label = "报销",
                        value = tx.reimburseState.label,
                        muted = tx.reimburseState == ReimburseState.NONE,
                        onClick = { showReimburseDialog = true },
                        chevron = true,
                    )
                    IjiSettingsDivider()
                }
                DetailSwitchRow(
                    label = "不计入预算",
                    subtitle = "仍计入收支统计，只是不推进预算",
                    checked = tx.excludeFromBudget,
                    onCheckedChange = { app.setBillDetails(tx, excludeFromBudget = it) },
                )
                IjiSettingsDivider()
                DetailSwitchRow(
                    label = "不计入收支",
                    subtitle = "统计里完全排除这笔（如报销款、内部调拨）",
                    checked = tx.excludeFromStats,
                    onCheckedChange = { app.setBillDetails(tx, excludeFromStats = it) },
                )
            }
        }
    }

    // 报销 / 垫付状态：与记一笔面板同一套状态机；点选即生效并关闭，「不涉及」即清除
    IjiDialog(
        show = showReimburseDialog,
        onDismissRequest = { showReimburseDialog = false },
        title = "报销 / 垫付",
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            ReimburseState.entries.forEach { state ->
                ChoiceRow(
                    selected = tx.reimburseState == state,
                    title = state.label,
                    subtitle = when (state) {
                        ReimburseState.NONE -> "这笔与报销 / 垫付无关"
                        ReimburseState.PENDING -> "钱还没收回 / 没报下来，计入待收回"
                        ReimburseState.PENDING_CONFIRM -> "对方说已给，等我确认到账"
                        ReimburseState.SETTLED -> "款已到账，核销完成"
                    },
                    onClick = {
                        app.setBillDetails(tx, reimburseState = state)
                        showReimburseDialog = false
                    },
                )
            }
        }
    }

    // 纯查看弹窗：只列出已关联账单、点行跳转；勾选/取消都在「管理」编辑器里
    IjiDialog(
        show = viewingLinked,
        onDismissRequest = { viewingLinked = false },
        title = "关联账单（${linkedBills.size}）",
        showDismiss = false,
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(max = 360.dp)
                .verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            linkedBills.forEach { other ->
                LinkedBillViewRow(
                    tx = other,
                    currency = currencyOf(app, other.ledgerId),
                    onClick = {
                        viewingLinked = false
                        onOpenRelated(other.id)
                    },
                )
            }
        }
    }
}

/** 关联账单查看弹窗里的一行：左分类·备注+日期，右金额；点进那一笔的详情 */
@Composable
private fun LinkedBillViewRow(tx: Transaction, currency: Currency, onClick: () -> Unit) {
    val is24Hour = SettingsRepository.getIs24Hour(LocalContext.current)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(Radius.sm))
            .clickable(onClick = onClick)
            .padding(horizontal = 4.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = CategoryCatalog.of(tx.categoryId).name +
                    tx.note.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = buildString {
                    append(tx.date)
                    val time = formatTime(tx.minuteOfDay, is24Hour)
                    if (time.isNotEmpty()) append(' ').append(time)
                },
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
        }
        Spacer(Modifier.width(8.dp))
        Text(
            text = formatSignedMoney(tx.type, tx.amountCents, currency),
            style = MaterialTheme.typography.bodyMedium,
            color = when (tx.type) {
                TransactionType.EXPENSE -> ExpenseAmount
                TransactionType.INCOME -> IncomeGreen
                TransactionType.TRANSFER -> TextSecondary
            },
        )
        Spacer(Modifier.width(4.dp))
        Icon(
            MiuixIcons.Basic.ArrowRight,
            contentDescription = null,
            tint = TextSecondary,
            modifier = Modifier.size(18.dp),
        )
    }
}

@Composable
private fun AmountCard(
    tx: Transaction,
    currency: Currency,
    onEditCategory: (() -> Unit)?,
    onEditAmount: () -> Unit,
) {
    val category = CategoryCatalog.of(tx.categoryId)
    val parent = category.parentId?.let { CategoryCatalog.of(it) }
    val tint = Color(category.color)
    // 全局约定：消费红 / 收入绿，转账保持中性色
    val amountColor = when (tx.type) {
        TransactionType.EXPENSE -> ExpenseAmount
        TransactionType.INCOME -> IncomeGreen
        TransactionType.TRANSFER -> MaterialTheme.colorScheme.onSurface
    }
    val categoryLabel = if (parent != null && parent.id != category.id) {
        "${parent.name} · ${category.name}"
    } else {
        category.name
    }
    DetailCard {
        // 横向三段：图标锚左、名称+类型居中列、金额锚右。竖排居中版在短金额时
        // 两侧各空一大片，斜对角构图（左上胶囊 / 右上类型 / 居中金额）也留白失衡
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Row(
                modifier = Modifier
                    .weight(1f)
                    .then(
                        if (onEditCategory != null) {
                            Modifier.clip(RoundedCornerShape(Radius.md)).clickable(onClick = onEditCategory)
                        } else {
                            Modifier
                        },
                    ),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                CategoryIconImage(
                    name = category.name,
                    color = tint,
                    size = 44.dp,
                    categoryId = category.id,
                )
                Spacer(Modifier.width(14.dp))
                Column(modifier = Modifier.weight(1f, fill = false)) {
                    Text(
                        text = categoryLabel,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Medium,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        text = when (tx.type) {
                            TransactionType.EXPENSE -> "支出"
                            TransactionType.INCOME -> "收入"
                            TransactionType.TRANSFER -> "转账"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                    )
                }
            }
            Spacer(Modifier.width(12.dp))
            Text(
                text = formatSignedMoney(tx.type, tx.amountCents, currency),
                // 32sp：仍是这一屏最大的字，右锚与左侧图标构成两端的视觉配重
                fontSize = 32.sp,
                lineHeight = 38.sp,
                fontWeight = FontWeight.Medium,
                color = amountColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .clip(RoundedCornerShape(Radius.md))
                    .clickable(onClick = onEditAmount)
                    .padding(horizontal = 4.dp, vertical = 6.dp),
            )
        }
    }
}

/** 字段卡片：圆角与页面其它大卡片一致，行间由调用方插 [IjiSettingsDivider] */
@Composable
private fun DetailCard(content: @Composable () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = Radius.xxl,
        colors = CardDefaults.defaultColors(MaterialTheme.colorScheme.surface),
    ) {
        Column { content() }
    }
}

/**
 * 字段行：左标签、右取值（取值前可挂一枚图标，如收支账户的资产 logo）。
 *
 * 标签用次要色、取值用正文色（设计稿口径）：一眼分得清「字段名」和「值」，
 * 与设置页「标题深、副标题浅」刚好相反 —— 这里的主体是值，不是标题。
 *
 * 行高 46dp / 竖向 8dp：详情页字段多，52dp 那种设置页行距会把整页拉得很长，
 * 而这里的值是短文本，不需要那么大的呼吸。
 */
@Composable
private fun DetailRow(
    label: String,
    value: String,
    onClick: (() -> Unit)? = null,
    muted: Boolean = false,
    chevron: Boolean = false,
    trailing: (@Composable () -> Unit)? = null,
    leading: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier)
            .heightIn(min = 46.dp)
            .padding(horizontal = 18.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
        )
        Spacer(Modifier.width(16.dp))
        Row(
            modifier = Modifier.weight(1f),
            horizontalArrangement = Arrangement.End,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            if (leading != null) {
                leading()
                Spacer(Modifier.width(6.dp))
            }
            Text(
                text = value,
                style = MaterialTheme.typography.bodyMedium,
                color = if (muted) TextSecondary else MaterialTheme.colorScheme.onSurface,
                textAlign = TextAlign.End,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                // fill=false：短值靠右，长值才能占满换行
                modifier = Modifier.weight(1f, fill = false),
            )
        }
        if (trailing != null) {
            Spacer(Modifier.width(10.dp))
            trailing()
        }
        if (chevron) {
            Spacer(Modifier.width(6.dp))
            IjiTrailingIcon(MiuixIcons.Basic.ArrowRight)
        }
    }
}

/** 开关行：整行不响应点击，避免滚动手势误触改口径 */
@Composable
private fun DetailSwitchRow(
    label: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 18.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(
                text = label,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            Spacer(Modifier.height(2.dp))
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
        }
        Spacer(Modifier.width(12.dp))
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = ijiSwitchColors(),
        )
    }
}

/**
 * 备注行：点一下在原位变成输入框（与记一笔面板同一交互），**不再弹第二个弹窗**。
 *
 * 失焦即保存：先记「曾聚焦」再判失焦，否则编辑态一出现就会被首次回调收起。
 */
@Composable
private fun NoteRow(tx: Transaction, onSave: (String) -> Unit) {
    var editing by remember(tx.id) { mutableStateOf(false) }
    var draft by remember(tx.id) { mutableStateOf(tx.note) }

    if (!editing) {
        DetailRow(
            label = "备注",
            value = tx.note.ifBlank { "点击添加" },
            muted = tx.note.isBlank(),
            onClick = {
                draft = tx.note
                editing = true
            },
            chevron = true,
        )
        return
    }

    val focusRequester = remember { FocusRequester() }
    val bringIntoView = remember { BringIntoViewRequester() }
    var everFocused by remember { mutableStateOf(false) }
    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
        // 等键盘把视口压下来再滚：立刻 bringIntoView 时 inset 还没生效，滚了也白滚
        delay(250)
        bringIntoView.bringIntoView()
    }
    val commit: () -> Unit = {
        editing = false
        if (draft.trim() != tx.note) onSave(draft)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .bringIntoViewRequester(bringIntoView)
            .heightIn(min = 52.dp)
            .padding(horizontal = 20.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = "备注",
            style = MaterialTheme.typography.bodyMedium,
            color = TextSecondary,
        )
        Spacer(Modifier.width(16.dp))
        BasicTextField(
            value = draft,
            onValueChange = { draft = it.take(50) },
            singleLine = true,
            textStyle = MaterialTheme.typography.bodyMedium.copy(
                color = MaterialTheme.colorScheme.onSurface,
            ),
            cursorBrush = SolidColor(MiuixPrimary),
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
            keyboardActions = KeyboardActions(onDone = { commit() }),
            modifier = Modifier
                .weight(1f)
                .focusRequester(focusRequester)
                .onFocusChanged { state ->
                    if (state.isFocused) everFocused = true else if (everFocused) commit()
                },
            decorationBox = { inner ->
                Box(contentAlignment = Alignment.CenterEnd) {
                    if (draft.isEmpty()) {
                        Text(
                            text = "备注",
                            style = MaterialTheme.typography.bodyMedium,
                            color = TextSecondary,
                        )
                    }
                    inner()
                }
            },
        )
        Spacer(Modifier.width(8.dp))
        IjiInlineIconAction(
            MiuixIcons.Basic.Check,
            contentDescription = "完成",
            onClick = commit,
            tint = MiuixPrimary,
        )
    }
}

// ── 底部浮动面板：与「记一笔」同款（可按住顶栏拖动收起），替换原来的小弹窗与滚轮选择器 ──

/**
 * 单字段编辑面板外壳。
 *
 * 用 Miuix [OverlayBottomSheet]：白条拖动 / 下拉关闭 / 遮罩点击都由它提供，
 * 内容高度由各编辑器自己决定（都控制在半屏内，不整屏铺满）。
 */
@Composable
private fun BillEditSheet(
    show: Boolean,
    onDismiss: () -> Unit,
    content: @Composable () -> Unit,
) {
    // Miuix 的抽屉自己不拦返回键，登记进返回栈：面板开着时按返回只收起面板
    RegisterOverlayBackLayer(show = show, onDismiss = onDismiss, label = "bill-editor")
    OverlayBottomSheet(
        show = show,
        onDismissRequest = onDismiss,
        title = null,
        // 抽屉不代劳系统栏：自己避让手势条，键盘弹出时整块上浮（标签自定义输入要用）
        defaultWindowInsetsPadding = false,
        // 液态玻璃容器（同记一笔抽屉）：透明底让位给根 modifier 的玻璃面，
        // 圆角由玻璃面按 NexioSchedule 口径随屏幕圆角
        backgroundColor = Color.Transparent,
        modifier = Modifier.ijiGlassSheetSurface(LocalAppBackdrop.current),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .navigationBarsPadding()
                .imePadding(),
        ) {
            Box(modifier = Modifier.padding(bottom = 8.dp)) { content() }
        }
    }
}

/** 面板小标题：左标题 + 可选右侧操作（「完成」这类提交键） */
@Composable
private fun SheetHeader(title: String, trailing: (@Composable () -> Unit)? = null) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(bottom = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Medium,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        trailing?.invoke()
    }
}

/** 金额：面板内自带数字键盘（不弹系统输入法），账户余额 / 统计 / 预算由 updateTransaction 联动 */
@Composable
private fun AmountEditor(
    tx: Transaction,
    onDone: (Long) -> Unit,
) {
    var draft by remember { mutableStateOf("%.2f".format(tx.amountCents / 100.0)) }
    val cents = parseCents(draft)
    Column(modifier = Modifier.fillMaxWidth()) {
        SheetHeader("修改金额")
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(Radius.lg))
                .background(MaterialTheme.colorScheme.surfaceVariant)
                .padding(horizontal = 16.dp, vertical = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = draft.ifEmpty { "0" },
                style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Medium),
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f),
            )
        }
        Spacer(Modifier.height(12.dp))
        listOf(
            listOf("1", "2", "3"),
            listOf("4", "5", "6"),
            listOf("7", "8", "9"),
            listOf(".", "0", "⌫"),
        ).forEach { rowKeys ->
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 8.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                rowKeys.forEach { key ->
                    Box(
                        modifier = Modifier
                            .weight(1f)
                            .height(46.dp)
                            .clip(RoundedCornerShape(Radius.md))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .clickable {
                                draft = when (key) {
                                    "⌫" -> draft.dropLast(1)
                                    "." -> if ('.' in draft) draft else draft + "."
                                    else -> sanitizeAmountInput(draft + key)
                                }
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Text(
                            text = key,
                            style = MaterialTheme.typography.titleMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                        )
                    }
                }
            }
        }
        // 已退金额挂在本账单上：新金额低于它会让净额为负，先去撤销退款
        val belowRefunded = tx.refundedCents > 0L && cents < tx.refundedCents
        if (belowRefunded) {
            Text(
                "金额不能低于已退的 ${formatMoney(tx.refundedCents)}，请先撤销退款",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier.fillMaxWidth(),
                textAlign = TextAlign.Center,
            )
            Spacer(Modifier.height(6.dp))
        }
        IjiPrimaryButton(
            text = "完成",
            onClick = { onDone(cents) },
            enabled = cents != 0L && !belowRefunded,
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
        )
    }
}

/** 日期时间：面板内两列滚轮（日期 + 时分），「只记到天」可保留分钟字段为 -1 */
@Composable
private fun DateEditor(
    tx: Transaction,
    onDone: (LocalDate, Int) -> Unit,
) {
    val today = remember { LocalDate.now() }
    val is24Hour = SettingsRepository.getIs24Hour(LocalContext.current)
    // 近一年足够补记；今天在最上面，往下越来越早
    val days = remember(today) { (0..400).map { today.minusDays(it.toLong()) } }
    var dayIndex by remember {
        mutableIntStateOf(days.indexOfFirst { it == tx.date }.takeIf { it >= 0 } ?: 0)
    }
    var precise by remember { mutableStateOf(tx.minuteOfDay >= 0) }
    var minuteIndex by remember { mutableIntStateOf(tx.minuteOfDay.coerceAtLeast(0)) }

    Column(modifier = Modifier.fillMaxWidth()) {
        SheetHeader("账单时间")
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            NumberPicker(
                value = dayIndex,
                onValueChange = { dayIndex = it },
                range = days.indices,
                label = { index ->
                    val d = days[index]
                    val week = "一二三四五六日"[d.dayOfWeek.value - 1]
                    "${d.monthValue}月${d.dayOfMonth}日 周$week"
                },
                visibleItemCount = 3,
                itemHeight = 46.dp,
                textStyle = MiuixTheme.textStyles.title3,
                modifier = Modifier.weight(1.5f),
            )
            NumberPicker(
                value = minuteIndex,
                onValueChange = {
                    minuteIndex = it
                    precise = true
                },
                range = 0 until 24 * 60,
                label = { formatTime(it, is24Hour) },
                visibleItemCount = 3,
                itemHeight = 46.dp,
                textStyle = MiuixTheme.textStyles.title3,
                modifier = Modifier.weight(1f),
            )
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(top = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            ChoiceChip("只记到天", selected = !precise) { precise = false }
            ChoiceChip("精确到分", selected = precise) { precise = true }
        }
        Spacer(Modifier.height(12.dp))
        IjiPrimaryButton(
            text = "完成",
            onClick = { onDone(days[dayIndex], if (precise) minuteIndex else -1) },
            modifier = Modifier
                .fillMaxWidth()
                .height(48.dp),
        )
    }
}

/**
 * 单选列表：账户 / 账本共用。点一行即选定并关闭，不再套一层「确定」。
 *
 * [iconKeyOf] 非空时行首带资产图标（账户选择用）。图标与名字同一行、行高由图标撑开，
 * 不再「图标一行 + 名字一行」，同样的高度里能多列两个账户。
 *
 * 列表内容由调用方给：**只放资产页里真实存在的账户**，历史账单里已删除的账户名不会混进来。
 */
@Composable
private fun OptionEditor(
    title: String,
    options: List<String>,
    selected: String,
    emptyHint: String,
    onPick: (String) -> Unit,
    iconKeyOf: ((String) -> String?)? = null,
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        SheetHeader(title)
        if (options.isEmpty()) {
            Text(
                text = emptyHint,
                style = MaterialTheme.typography.bodyMedium,
                color = TextSecondary,
                modifier = Modifier.padding(vertical = 12.dp),
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    // 一屏能放 8~9 行，账户/账本多一点也不用先滚半天
                    .heightIn(max = 420.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                options.forEachIndexed { index, option ->
                    if (index > 0) IjiSettingsDivider()
                    val isSelected = option == selected
                    val iconKey = iconKeyOf?.invoke(option)
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(Radius.sm))
                            .clickable { onPick(option) }
                            .padding(horizontal = 10.dp, vertical = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        if (iconKey != null) {
                            AccountIconImage(iconKey = iconKey, size = IjiIconSize.Compact)
                            Spacer(Modifier.width(12.dp))
                        }
                        Text(
                            text = option,
                            style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (isSelected) FontWeight.Medium else FontWeight.Normal,
                            color = if (isSelected) MiuixPrimary else MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.weight(1f),
                        )
                        if (isSelected) {
                            Text(
                                text = "当前",
                                style = MaterialTheme.typography.bodySmall,
                                color = MiuixPrimary,
                            )
                        }
                    }
                }
            }
        }
    }
}

/** 分类两级：复用记一笔面板的宫格交互（图标网格 + 原位下拉），点选即关闭面板 */
@Composable
private fun CategoryEditor(
    type: TransactionType,
    selectedId: String,
    onPick: (String) -> Unit,
) {
    // 进面板先展开当前分类所在的一级，让「现在选的是什么」有上下文
    var expandedId by remember {
        mutableStateOf(
            CategoryCatalog.of(selectedId)
                .let { it.parentId ?: it.id }
                .takeIf { CategoryCatalog.childrenOf(it).isNotEmpty() },
        )
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 420.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        SheetHeader("选择分类")
        CategoryPickerGrid(
            type = type,
            selectedParentId = CategoryCatalog.of(selectedId).let { it.parentId ?: it.id },
            selectedCategoryId = selectedId,
            expandedParentId = expandedId,
            // 无子分类的一级点了就是它；有子分类的切展开，选定交给下拉面板（首格是一级本身）
            onParentClick = { id ->
                if (CategoryCatalog.childrenOf(id).isEmpty()) {
                    onPick(id)
                } else {
                    expandedId = if (expandedId == id) null else id
                }
            },
            onSelectCategory = onPick,
        )
    }
}

/** 胶囊小选项（面板内用，语义色统一走主色） */
@Composable
private fun ChoiceChip(text: String, selected: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .clip(RoundedCornerShape(Radius.sm))
            .background(
                if (selected) MiuixPrimary.copy(alpha = 0.14f)
                else MaterialTheme.colorScheme.surfaceVariant,
            )
            .clickable(onClick = onClick)
            .padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Text(
            text = text,
            style = MaterialTheme.typography.bodySmall,
            color = if (selected) MiuixPrimary else TextSecondary,
            fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
        )
    }
}

/** 标签多选 + 自定义新增（与记一笔面板共用同一份标签库） */
@Composable
private fun TagsEditor(
    initial: List<String>,
    onDone: (List<String>) -> Unit,
) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var picked by remember { mutableStateOf(initial) }
    var customTag by remember { mutableStateOf("") }
    val userTags by TagStore.observe(context)
        .collectAsStateWithLifecycle(initialValue = TagStore.DEFAULT)
    // 已选项始终排前面：不然后打的标签会藏在长列表后面看不见
    val options = remember(userTags, picked) {
        (userTags + picked.filter { it !in userTags }).distinct()
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(max = 460.dp)
            .verticalScroll(rememberScrollState()),
    ) {
        SheetHeader("标签") {
            IjiInlineIconAction(
                MiuixIcons.Basic.Check,
                contentDescription = "完成",
                onClick = { onDone(picked) },
                tint = MiuixPrimary,
            )
        }
        if (options.isEmpty()) {
            Text(
                text = "还没有标签，在下面输入框里新建一个",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
            Spacer(Modifier.height(8.dp))
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            options.forEach { tag ->
                val selected = tag in picked
                Box(
                    modifier = Modifier
                        .clip(RoundedCornerShape(Radius.sm))
                        .background(
                            if (selected) MiuixPrimary.copy(alpha = 0.14f)
                            else MaterialTheme.colorScheme.surfaceVariant,
                        )
                        .clickable {
                            picked = if (selected) picked - tag else picked + tag
                        }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text(
                        text = tag,
                        style = MaterialTheme.typography.bodySmall,
                        color = if (selected) MiuixPrimary else TextSecondary,
                        fontWeight = if (selected) FontWeight.Medium else FontWeight.Normal,
                    )
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            top.yukonga.miuix.kmp.basic.TextField(
                value = customTag,
                onValueChange = { customTag = it.take(8) },
                modifier = Modifier.weight(1f),
                label = "新标签",
                useLabelAsPlaceholder = true,
                singleLine = true,
            )
            Spacer(Modifier.width(8.dp))
            IjiInlineIconAction(
                MiuixIcons.Add,
                contentDescription = "添加标签",
                onClick = {
                    val tag = customTag.trim()
                    if (tag.isNotEmpty() && tag !in picked) {
                        picked = picked + tag
                        // 同步落标签库：标签管理页与下次记一笔都能再选到
                        scope.launch { TagStore.add(context, tag) }
                    }
                    customTag = ""
                },
                tint = MiuixPrimary,
            )
        }
    }
}

/** 附件管理：缩略图 + 移除 + 追加图片。URI 取持久授权，否则重启后打不开 */
@Composable
private fun AttachmentsEditor(
    attachments: List<String>,
    onDone: (List<String>) -> Unit,
) {
    val context = LocalContext.current
    var list by remember { mutableStateOf(attachments) }
    var error by remember { mutableStateOf<String?>(null) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        val granted = runCatching {
            context.contentResolver.takePersistableUriPermission(
                uri,
                android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION,
            )
            true
        }.getOrElse { false }
        if (granted) {
            list = list + uri.toString()
            error = null
        } else {
            error = "无法获取该图片的长期访问权限"
        }
    }
    Column(modifier = Modifier.fillMaxWidth()) {
        SheetHeader("附件（${list.size}）") {
            IjiInlineIconAction(
                MiuixIcons.Basic.Check,
                contentDescription = "完成",
                onClick = { onDone(list) },
                tint = MiuixPrimary,
            )
        }
        error?.let {
            Text(
                text = it,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
            )
            Spacer(Modifier.height(8.dp))
        }
        if (list.isEmpty()) {
            Text(
                text = "还没有附件",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
            Spacer(Modifier.height(8.dp))
        }
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            list.forEach { uri ->
                Box {
                    AttachmentThumb(uri = uri)
                    Box(
                        modifier = Modifier
                            .align(Alignment.TopEnd)
                            .size(22.dp)
                            .clip(RoundedCornerShape(Radius.pill))
                            .background(Color(0x99000000))
                            .clickable { list = list - uri },
                        contentAlignment = Alignment.Center,
                    ) {
                        Icon(
                            MiuixIcons.Close,
                            contentDescription = "移除附件",
                            tint = Color.White,
                            modifier = Modifier.size(12.dp),
                        )
                    }
                }
            }
        }
        Spacer(Modifier.height(12.dp))
        IjiPrimaryButton(
            text = "添加图片",
            onClick = { launcher.launch("image/*") },
            modifier = Modifier.fillMaxWidth().height(48.dp),
        )
    }
}

/**
 * 关联账单：勾选与这笔账相关/是同一件事的其他账单（退款原单、同一次出行的几张票…）。
 * 只管勾选，不承担查看——查看走「关联账单」行的查看弹窗，两个入口不混。
 *
 * 关联是**双向**的，由 [MainViewModel.setRelatedBills] 维护；已关联的固定排在最前面，
 * 其余按时间倒序，可以直接搜备注 / 商家 / 金额。
 */
@Composable
private fun RelatedEditor(
    tx: Transaction,
    app: MainViewModel,
    onDone: (List<Long>) -> Unit,
) {
    val is24Hour = SettingsRepository.getIs24Hour(LocalContext.current)
    var picked by remember { mutableStateOf(tx.relatedIds) }
    var query by remember { mutableStateOf("") }
    val all by app.transactions.collectAsStateWithLifecycle()
    // 已关联的可能属于别的账本（当前账本列表里没有），单独取回来钉在最前面
    val linkedOnlyIds = remember(tx.relatedIds) { tx.relatedIds }
    val linkedOnly by remember(linkedOnlyIds) { app.transactionsByIds(linkedOnlyIds) }
        .collectAsStateWithLifecycle(initialValue = emptyList())

    val keyword = query.trim()
    val candidates = remember(all, linkedOnly, keyword, tx.id) {
        val pool = (linkedOnly + all)
            .filter { it.id != tx.id }
            .distinctBy { it.id }
            .filter { other ->
                keyword.isEmpty() ||
                    other.note.contains(keyword, ignoreCase = true) ||
                    other.merchant.contains(keyword, ignoreCase = true) ||
                    CategoryCatalog.of(other.categoryId).name.contains(keyword, ignoreCase = true) ||
                    "%.2f".format(other.amountCents / 100.0).contains(keyword)
            }
        // 已勾选的在前，其余按日期（含时分）倒序
        pool.sortedWith(
            compareByDescending<Transaction> { it.id in picked }
                .thenByDescending { it.date.toEpochDay() * 1440 + it.minuteOfDay },
        )
    }

    Column(
        modifier = Modifier.fillMaxWidth(),
    ) {
        SheetHeader("关联账单（${picked.size}）") {
            IjiInlineIconAction(
                MiuixIcons.Basic.Check,
                contentDescription = "完成",
                onClick = { onDone(picked) },
                tint = MiuixPrimary,
            )
        }
        top.yukonga.miuix.kmp.basic.TextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            label = "搜索备注 / 商家 / 金额",
            useLabelAsPlaceholder = true,
            singleLine = true,
        )
        Spacer(Modifier.height(8.dp))
        if (candidates.isEmpty()) {
            Text(
                text = if (all.isEmpty()) "还没有其他账单可关联" else "没有匹配的账单",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                modifier = Modifier.padding(vertical = 12.dp),
            )
        } else {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    // 固定上限 + 内部滚动：外层 Column 是 wrap-content，用 weight 拿不到高度
                    .heightIn(max = 300.dp)
                    .verticalScroll(rememberScrollState()),
            ) {
                candidates.forEachIndexed { index, other ->
                    if (index > 0) IjiSettingsDivider()
                    val checked = other.id in picked
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(Radius.sm))
                            .clickable {
                                picked = if (checked) picked - other.id else picked + other.id
                            }
                            .padding(horizontal = 8.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = CategoryCatalog.of(other.categoryId).name +
                                    other.note.takeIf { it.isNotBlank() }?.let { " · $it" }.orEmpty(),
                                style = MaterialTheme.typography.bodyMedium,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                color = MaterialTheme.colorScheme.onSurface,
                            )
                            Text(
                                text = buildString {
                                    append(other.date)
                                    val time = formatTime(other.minuteOfDay, is24Hour)
                                    if (time.isNotEmpty()) append(' ').append(time)
                                    if (other.account.isNotBlank()) append(" · ${other.account}")
                                },
                                style = MaterialTheme.typography.bodySmall,
                                color = TextSecondary,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Spacer(Modifier.width(8.dp))
                        Text(
                            text = formatSignedMoney(other),
                            style = MaterialTheme.typography.bodyMedium,
                            color = when {
                                checked -> MiuixPrimary
                                other.type == TransactionType.EXPENSE -> ExpenseAmount
                                other.type == TransactionType.INCOME -> IncomeGreen
                                else -> TextSecondary
                            },
                        )
                        Spacer(Modifier.width(10.dp))
                        Box(
                            modifier = Modifier
                                .size(20.dp)
                                .clip(RoundedCornerShape(Radius.pill))
                                .background(
                                    if (checked) MiuixPrimary else MaterialTheme.colorScheme.surfaceVariant,
                                ),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (checked) {
                                Text(
                                    text = "✓",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = Color.White,
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun AttachmentThumb(uri: String) {
    val context = LocalContext.current
    SubcomposeAsyncImage(
        model = ImageRequest.Builder(context)
            .data(runCatching { Uri.parse(uri) }.getOrNull())
            .crossfade(true)
            .build(),
        contentDescription = "附件",
        contentScale = ContentScale.Crop,
        modifier = Modifier
            .size(72.dp)
            .clip(RoundedCornerShape(Radius.sm)),
        loading = {
            Box(Modifier.background(MaterialTheme.colorScheme.surfaceVariant))
        },
        error = {
            Box(
                modifier = Modifier.background(MaterialTheme.colorScheme.surfaceVariant),
                contentAlignment = Alignment.Center,
            ) {
                Text("失效", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        },
    )
}

/**
 * 底部固定操作栏。
 *
 * 导航栏 inset 由根 Scaffold 统一垫过一次（AppRoot 给 NavHost 容器 padding(bottom = innerPadding)），
 * 这里再让一次就会悬在半空——离手势条空出一个导航栏高度的缝，只留呼吸间距即可。
 */
@Composable
private fun BottomActions(
    canRefund: Boolean,
    onRefund: () -> Unit,
    onEdit: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(
                start = LocalDimens.current.screenPadding,
                end = LocalDimens.current.screenPadding,
                top = 8.dp,
                bottom = 12.dp,
            ),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        if (canRefund) {
            Box(
                modifier = Modifier
                    .weight(1f)
                    .height(48.dp)
                    .clip(RoundedCornerShape(Radius.lg))
                    .background(MaterialTheme.colorScheme.surfaceVariant)
                    .clickable(onClick = onRefund),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    text = "退款",
                    style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontWeight = FontWeight.Medium,
                )
            }
        }
        IjiPrimaryButton(
            text = "编辑",
            onClick = onEdit,
            modifier = Modifier.weight(if (canRefund) 2f else 1f).height(48.dp),
        )
    }
}
