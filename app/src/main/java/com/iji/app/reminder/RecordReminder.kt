package com.iji.app.reminder

import android.content.Context
import com.iji.app.budget.NotificationHelper
import com.iji.app.data.db.DbProvider
import com.iji.app.data.repository.TransactionRepository
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.time.LocalDate

/**
 * 「今天还没记账」提醒的发送判定：闹钟（主路）与 WorkManager（兜底）共用这一份。
 *
 * 设计取舍：**只在当天一笔都还没记时才提醒**，且**一天最多一条**。
 * 无脑每天定点推送会让已经记过账的用户觉得被打扰，进而关掉通知；
 * 闹钟与兜底 Worker 可能同一天都触发，靠 `last_reminder_day` 去重。
 */
object RecordReminder {

    private const val PREFS_NAME = "reminder_state"
    private const val KEY_LAST_DAY = "last_reminder_day"

    /** @return 是否真的发出了一条提醒 */
    suspend fun sendIfNeeded(context: Context): Boolean = withContext(Dispatchers.IO) {
        val app = context.applicationContext
        val epochDay = LocalDate.now().toEpochDay()
        val prefs = app.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)
        if (prefs.getLong(KEY_LAST_DAY, Long.MIN_VALUE) == epochDay) return@withContext false

        // 数据库未初始化（极少见：接收器唤醒的新进程也会先跑 Application.onCreate）直接跳过
        val repository = runCatching {
            TransactionRepository(DbProvider.database.transactionDao())
        }.getOrNull() ?: return@withContext false

        if (repository.countOnDate(epochDay) > 0) return@withContext false

        val sent = NotificationHelper.sendRecordReminder(app).sent
        if (sent) prefs.edit().putLong(KEY_LAST_DAY, epochDay).commit()
        sent
    }
}
