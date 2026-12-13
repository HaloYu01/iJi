package com.iji.app.accessibility

import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.widget.Toast
import com.iji.app.autorecord.AutoRecordStore
import com.iji.app.budget.NotificationHelper
import com.iji.app.data.db.DbProvider
import com.iji.app.data.model.RecordSource
import com.iji.app.data.repository.LedgerSelection
import com.iji.app.data.repository.QuickBillWriter
import com.iji.app.reminder.SuperIslandNotifier
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 识屏 / 全自动结果通知与大岛「保存」「忽略」按钮的接收端，都不回应用核对：
 * 「保存」= 把识别结果直接入账（事后可在应用里改）；「忽略」= 只丢内存草稿，不入账。
 * 两条链路共用同一个通知 id，按钮用 [EXTRA_KIND] 标明该处理谁的草稿。
 */
class BillConfirmReceiver : BroadcastReceiver() {

    // 用广播而不是拉起 Activity：协议 3 的岛按钮按 Maling-Island 真机验证的结构挂广播
    // PendingIntent，后台起 Activity 在部分 ROM 上会被拦；记账不需要界面，只在失败时轻提示
    override fun onReceive(context: Context, intent: Intent) {
        val save = intent.action == ACTION_CONFIRM
        if (!save && intent.action != ACTION_IGNORE) return
        val auto = intent.getStringExtra(EXTRA_KIND) == KIND_AUTO
        val pending = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                // 无论有没有草稿，先撤通知：挂着一条点完按钮还在的「识别完成」只会让人困惑
                NotificationHelper.cancelScreenshotNotice(context)
                when {
                    !save -> if (auto) {
                        AutoRecordStore.takePendingConfirm()
                    } else {
                        ScreenCaptureFlow.consume()
                    }
                    auto -> confirmAuto(context)
                    else -> confirmCapture(context)
                }
            } finally {
                pending.finish()
            }
        }
    }

    // 识屏草稿只放内存（[ScreenCaptureFlow]，进程活着就能读到）：识别草稿必须经用户确认才入账，
    // 进程被杀就当作没截过。这里「保存」就是用户的那一下
    private suspend fun confirmCapture(context: Context) {
        val drafts = ScreenCaptureFlow.drafts.value
        if (drafts.isNullOrEmpty()) {
            toast(context, "没有待确认的识别结果")
            return
        }
        // 草稿来自半自动识屏，用半自动那套账本；否则全自动改账本会波及截屏确认
        val ledgerId = AutoBookkeepingPrefs.effectiveLedger(
            setting = AutoBookkeepingPrefs.ledger(context, auto = false),
            current = LedgerSelection.current.value,
        )
        // 草稿走的是半自动识屏链路，记录方式按半自动记
        val ok = QuickBillWriter.addDrafts(drafts, ledgerId, RecordSource.SEMI_AUTO)
        // 写完立即清空：回应用打开导入页时不能再把这些笔当「待核对」重复导入
        ScreenCaptureFlow.consume()
        if (ok <= 0) toast(context, "记账失败，请进应用重试")
    }

    // 全自动草稿同样只放内存。识别没给出账户时沿用确认卡的默认（第一个账户）：
    // 留空入账等于不联动任何账户余额，事后很难发现
    private suspend fun confirmAuto(context: Context) {
        val pending = AutoRecordStore.takePendingConfirm()
        if (pending == null) {
            toast(context, "没有待确认的识别结果")
            return
        }
        val account = pending.bill.account.ifBlank { defaultAccount() }
        val ok = QuickBillWriter.addDrafts(
            listOf(pending.bill.copy(account = account)),
            pending.ledgerId,
            RecordSource.AUTO,
        )
        if (ok > 0) AutoRecordStore.markConfirmed(context, pending.draft) else toast(context, "记账失败，请进应用重试")
    }

    private suspend fun defaultAccount(): String = runCatching {
        DbProvider.database.accountDao().getAllOnce().firstOrNull { it.name.isNotBlank() }?.name.orEmpty()
    }.getOrDefault("")

    private suspend fun toast(context: Context, message: String) {
        withContext(Dispatchers.Main) {
            Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
        }
    }

    companion object {
        const val ACTION_CONFIRM = "com.iji.app.action.CONFIRM_CAPTURE_BILLS"

        const val ACTION_IGNORE = "com.iji.app.action.IGNORE_CAPTURE_BILLS"

        private const val EXTRA_KIND = "kind"
        private const val KIND_CAPTURE = "capture"
        private const val KIND_AUTO = "auto"

        private const val REQUEST_CAPTURE_IGNORE = 9105
        private const val REQUEST_CAPTURE_SAVE = 9103
        private const val REQUEST_AUTO_IGNORE = 9106
        private const val REQUEST_AUTO_SAVE = 9107

        /** 识屏结果通知 / 大岛的「忽略」「保存」，按左→右排列 */
        fun captureButtons(context: Context): List<SuperIslandNotifier.IslandButton> = listOf(
            button(context, "忽略", ACTION_IGNORE, KIND_CAPTURE, REQUEST_CAPTURE_IGNORE),
            button(context, "保存", ACTION_CONFIRM, KIND_CAPTURE, REQUEST_CAPTURE_SAVE),
        )

        /** 全自动（通知模式）结果通知 / 大岛的「忽略」「保存」，按左→右排列 */
        fun autoButtons(context: Context): List<SuperIslandNotifier.IslandButton> = listOf(
            button(context, "忽略", ACTION_IGNORE, KIND_AUTO, REQUEST_AUTO_IGNORE),
            button(context, "保存", ACTION_CONFIRM, KIND_AUTO, REQUEST_AUTO_SAVE),
        )

        /** 两条链路各用独立请求码：PendingIntent 才不会带着另一条链路的来源标记 */
        private fun button(
            context: Context,
            title: String,
            action: String,
            kind: String,
            requestCode: Int,
        ): SuperIslandNotifier.IslandButton = SuperIslandNotifier.IslandButton(
            title,
            PendingIntent.getBroadcast(
                context,
                requestCode,
                Intent(context, BillConfirmReceiver::class.java).apply {
                    setAction(action)
                    putExtra(EXTRA_KIND, kind)
                },
                PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
            ),
        )
    }
}
