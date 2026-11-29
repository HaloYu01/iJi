package com.iji.app.accessibility

import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.iji.app.MainActivity
import com.iji.app.ui.PendingBillHolder

/**
 * 通知动作接收器：「记一笔」把待确认账单落盘并拉起 App；「忽略」关掉通知。
 *
 * 单独用 BroadcastReceiver 而不是在 Service 里处理，是因为 Service 可能已被系统销毁，
 * 而 Receiver 有独立生命周期。
 */
class PaymentActionReceiver : BroadcastReceiver() {

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_SAVE -> {
                val amount = intent.getLongExtra(EXTRA_AMOUNT, 0L)
                if (amount <= 0L) return
                PaymentBillStore.put(
                    context,
                    type = intent.getStringExtra(EXTRA_TYPE) ?: "expense",
                    amountCents = amount,
                    merchant = intent.getStringExtra(EXTRA_MERCHANT).orEmpty(),
                    accountHint = intent.getStringExtra(EXTRA_ACCOUNT).orEmpty(),
                    sourceLabel = intent.getStringExtra(EXTRA_SOURCE).orEmpty(),
                    categoryId = intent.getStringExtra(EXTRA_CATEGORY_ID).orEmpty(),
                    note = intent.getStringExtra(EXTRA_NOTE).orEmpty(),
                    recordKey = intent.getStringExtra(EXTRA_RECORD_KEY).orEmpty(),
                    ledgerId = intent.getStringExtra(EXTRA_LEDGER).orEmpty(),
                )
                // 落盘后直接拉起并打开记账面板；进程被杀死时消费方从 SharedPreferences 取
                PaymentBillStore.consume(context)?.let { bill ->
                    PendingBillHolder.post(bill)
                }
                context.startActivity(
                    Intent(context, MainActivity::class.java).apply {
                        flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
                        putExtra(MainActivity.EXTRA_OPEN_ADD_BILL, true)
                    },
                )
            }

            ACTION_IGNORE -> {
                intent.getIntExtra(EXTRA_ID, 0).takeIf { it != 0 }?.let { id ->
                    context.getSystemService(NotificationManager::class.java)?.cancel(id)
                }
            }
        }
    }

    companion object {
        const val ACTION_SAVE = "com.iji.app.action.SAVE_PAYMENT_BILL"
        const val ACTION_IGNORE = "com.iji.app.action.IGNORE_PAYMENT_BILL"
        const val EXTRA_ID = "notification_id"
        const val EXTRA_TYPE = "type"
        const val EXTRA_AMOUNT = "amount_cents"
        const val EXTRA_MERCHANT = "merchant"
        const val EXTRA_ACCOUNT = "account"
        const val EXTRA_SOURCE = "source"
        const val EXTRA_CATEGORY_ID = "category_id"
        const val EXTRA_NOTE = "note"
        const val EXTRA_RECORD_KEY = "record_key"
        const val EXTRA_LEDGER = "ledger_id"
    }
}
