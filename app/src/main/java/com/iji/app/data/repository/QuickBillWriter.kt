package com.iji.app.data.repository

import android.content.Context
import com.iji.app.accessibility.CapturePreferences
import com.iji.app.ai.BillDraft
import com.iji.app.data.db.DbProvider
import com.iji.app.data.model.RecordSource
import com.iji.app.data.model.Transaction
import com.iji.app.data.model.TransactionType
import java.time.LocalDate

/**
 * 悬浮窗里点「记 N 笔」之后的落库通道。
 *
 * 与界面内记账的区别只是**没有 ViewModel**：识屏发生时应用在后台（甚至没有界面），
 * 所以直接从数据库容器取仓库。写入本身仍走 [writeTransaction]，
 * 余额联动与预算提醒和界面记账完全一致。
 */
object QuickBillWriter {

    /**
     * 识别类入口的记录方式：全自动工作流落 [RecordSource.AUTO]，其余（主动识屏 / 截屏）落
     * [RecordSource.SEMI_AUTO]。识别本身没法反推是谁发起的，只能看当前工作流。
     */
    fun sourceOf(context: Context): RecordSource =
        if (CapturePreferences.workflow(context) == CapturePreferences.WORKFLOW_AUTO) {
            RecordSource.AUTO
        } else {
            RecordSource.SEMI_AUTO
        }

    /**
     * @param drafts 悬浮窗里勾选待记的草稿
     * @param ledgerId 写进哪本账（取当前账本，见 [LedgerSelection]）
     * @param source 记录方式，见 [sourceOf]
     * @return 实际写入成功的笔数；单笔失败不影响其他笔
     */
    suspend fun addDrafts(
        drafts: List<BillDraft>,
        ledgerId: String,
        source: RecordSource = RecordSource.SEMI_AUTO,
    ): Int {
        if (drafts.isEmpty()) return 0
        val db = DbProvider.database
        val transactions = TransactionRepository(db.transactionDao())
        val accounts = AccountRepository(db.accountDao())

        var written = 0
        drafts.forEach { draft ->
            if (draft.amountCents == 0L) return@forEach
            runCatching {
                writeTransaction(
                    transactions = transactions,
                    accounts = accounts,
                    tx = Transaction(
                        id = 0,
                        type = draft.type,
                        categoryId = draft.categoryId,
                        amountCents = draft.amountCents,
                        note = draft.note.trim(),
                        account = draft.account,
                        // 商户单列：同商户历史分类复用、商家统计都要用，不能只塞进 note
                        merchant = draft.merchant,
                        date = draft.date,
                        ledgerId = ledgerId,
                        // 全自动会把立减/抵扣归集到 discountCents（半自动默认 0）
                        discountCents = draft.discountCents,
                        recordSource = source,
                    ),
                )
            }.onSuccess { written++ }
        }
        return written
    }

    /**
     * 写单笔「详细版」悬浮卡片确认过的账单。
     *
     * 与 [addDrafts] 的区别：卡片里能改的东西比 [BillDraft] 多——
     * 标签、不计入预算、是否关联资产账户、转账转入账户。这些都属于「用户当场做的决定」，
     * 不能塞回识别产物里，所以单独走一个入口。
     *
     * @param account 传空串表示「不计入资产」（不联动账户余额）
     * @return 是否真的写进去了（金额为 0 或异常时为 false）
     */
    suspend fun addDetailed(
        ledgerId: String,
        type: TransactionType,
        categoryId: String,
        amountCents: Long,
        note: String,
        account: String,
        transferToAccount: String,
        tags: List<String>,
        date: LocalDate,
        excludeFromBudget: Boolean,
        /** 当天的第几分钟；-1 = 只记到天（默认） */
        minuteOfDay: Int = -1,
        /** 记录方式，见 [sourceOf] */
        source: RecordSource = RecordSource.SEMI_AUTO,
    ): Boolean {
        if (amountCents == 0L) return false
        val db = DbProvider.database
        val transactions = TransactionRepository(db.transactionDao())
        val accounts = AccountRepository(db.accountDao())
        return runCatching {
            writeTransaction(
                transactions = transactions,
                accounts = accounts,
                tx = Transaction(
                    id = 0,
                    type = type,
                    categoryId = categoryId,
                    amountCents = amountCents,
                    note = note.trim(),
                    account = account,
                    tags = tags,
                    date = date,
                    ledgerId = ledgerId,
                    excludeFromBudget = excludeFromBudget,
                    transferToAccount = transferToAccount,
                    minuteOfDay = minuteOfDay,
                    recordSource = source,
                ),
            )
            true
        }.getOrDefault(false)
    }
}
