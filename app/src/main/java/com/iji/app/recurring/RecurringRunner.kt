package com.iji.app.recurring

import android.content.Context
import android.util.Log
import com.iji.app.budget.NotificationHelper
import com.iji.app.data.db.DbProvider
import com.iji.app.data.model.RecordSource
import com.iji.app.data.model.Transaction
import com.iji.app.data.model.advance
import com.iji.app.data.repository.AccountRepository
import com.iji.app.data.repository.RecurringRuleRepository
import com.iji.app.data.repository.TransactionRepository
import com.iji.app.data.repository.writeTransaction
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * 到期的周期记账执行：闹钟（后台主路）与 MainViewModel（打开应用时）共用这一份实现。
 *
 * 写入必须走 [writeTransaction]——它与界面记账、悬浮窗确认是同一套落库逻辑
 * （账户余额联动、预算检查），否则周期记账会变成「不进预算、余额不扣」的第二套账。
 *
 * [mutex] 防的是同一进程内的并发：闹钟恰好与用户打开应用同时触发时，
 * 不能把同一条规则记两笔（库里的 `nextRunDate` 是跨进程的最终闸门）。
 */
object RecurringRunner {

    private const val TAG = "RecurringRunner"

    private val mutex = Mutex()

    /** @return 本次自动记账的笔数；数据库不可用时 0 */
    suspend fun run(context: Context): Int = mutex.withLock {
        withContext(Dispatchers.IO) {
            runCatching {
                val db = DbProvider.database
                val ruleRepository = RecurringRuleRepository(db.recurringRuleDao())
                val transactions = TransactionRepository(db.transactionDao())
                val accounts = AccountRepository(db.accountDao())
                val today = LocalDate.now()
                val booked = mutableListOf<NotificationHelper.RecurringNoticeBill>()

                ruleRepository.rules.first().forEach { rule ->
                    if (!rule.enabled || rule.nextRunDate > today) return@forEach
                    writeTransaction(
                        transactions = transactions,
                        accounts = accounts,
                        tx = Transaction(
                            id = 0L,
                            type = rule.type,
                            categoryId = rule.categoryId,
                            amountCents = rule.amountCents,
                            note = rule.note.trim(),
                            account = rule.account,
                            transferToAccount = rule.toAccount,
                            tags = rule.tags,
                            date = rule.nextRunDate,
                            // 用规则自己的账本，否则切到别的账本时房租会被记进工作账本
                            ledgerId = rule.ledgerId,
                            excludeFromStats = rule.excludeFromStats,
                            excludeFromBudget = rule.excludeFromBudget,
                            recordSource = RecordSource.RECURRING,
                        ),
                    )
                    // 先落库再记通知：中途进程被杀时，已写的这笔不会因日期没推进而重复生成
                    ruleRepository.update(rule.copy(nextRunDate = rule.freq.advance(rule.nextRunDate)))
                    booked += NotificationHelper.RecurringNoticeBill(
                        type = rule.type,
                        amountCents = rule.amountCents,
                        categoryId = rule.categoryId,
                        note = rule.note,
                    )
                }

                if (booked.isNotEmpty()) {
                    NotificationHelper.sendRecurringNotice(context.applicationContext, booked)
                }
                booked.size
            }.getOrElse { error ->
                Log.e(TAG, "周期记账执行失败", error)
                0
            }
        }
    }
}
