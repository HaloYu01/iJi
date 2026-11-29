package com.iji.app.data.db

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

@Dao
interface AccountDao {

    @Query("SELECT * FROM accounts ORDER BY sortOrder, id")
    fun observeAll(): Flow<List<AccountEntity>>

    @Query("SELECT COUNT(*) FROM accounts")
    suspend fun count(): Int

    /** 一次性读取全部账户（AI 账户识别需要「全部账户名」做候选，Flow 版本不方便在 IO 里等） */
    @Query("SELECT * FROM accounts ORDER BY sortOrder, id")
    suspend fun getAllOnce(): List<AccountEntity>

    // 同 LedgerDao：并发播种时按主键忽略重复，避免启动闪退。
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun insert(entity: AccountEntity)

    @androidx.room.Update
    suspend fun update(entity: AccountEntity)

    @androidx.room.Delete
    suspend fun delete(entity: AccountEntity)

    @Query("SELECT * FROM accounts WHERE name = :name LIMIT 1")
    suspend fun getByName(name: String): AccountEntity?

    @Query("SELECT * FROM accounts WHERE id = :id LIMIT 1")
    suspend fun getById(id: Long): AccountEntity?

    @Query("UPDATE accounts SET balanceCents = balanceCents + :delta WHERE name = :name")
    suspend fun adjustBalance(name: String, delta: Long)

    /** 资产页拖动排序后写入新顺序（同类别内的下标） */
    @Query("UPDATE accounts SET sortOrder = :sortOrder WHERE id = :id")
    suspend fun updateSortOrder(id: Long, sortOrder: Int)

    // ── 改名的级联支持（同 LedgerDao.renameWithCascade）──
    // 账单 / 周期规则按「账户名」字符串引用账户，只改 accounts 行会让引用悬空：
    // 账单仍显示旧名、账户详情流水为空、adjustBalance 对着旧名空转。单事务避免改了一半。

    @Query("UPDATE transactions SET account = :newName WHERE account = :oldName")
    suspend fun migrateTransactionAccount(oldName: String, newName: String)

    @Query("UPDATE transactions SET transferToAccount = :newName WHERE transferToAccount = :oldName")
    suspend fun migrateTransactionTransferTo(oldName: String, newName: String)

    @Query("UPDATE recurring_rules SET account = :newName WHERE account = :oldName")
    suspend fun migrateRecurringAccount(oldName: String, newName: String)

    /**
     * 拆分 JSON 里可能含旧账户名的行。LIKE 只是粗筛（名字含 % / _ 时只会多查不会漏查），
     * 是否真的替换由 [renameAccountInSplits] 解析后按整字段精确匹配决定。
     */
    @Query("SELECT id, splits FROM transactions WHERE splits LIKE '%' || :name || '%'")
    suspend fun splitRowsContaining(name: String): List<TransactionSplitRow>

    @Query("UPDATE transactions SET splits = :splits WHERE id = :id")
    suspend fun updateSplits(id: Long, splits: String)

    /** 更新账户；改了名则在同一事务里级联所有账户名引用（要么全成，要么全不成） */
    @androidx.room.Transaction
    suspend fun updateWithRenameCascade(entity: AccountEntity, oldName: String) {
        update(entity)
        if (oldName == entity.name) return
        migrateTransactionAccount(oldName, entity.name)
        migrateTransactionTransferTo(oldName, entity.name)
        migrateRecurringAccount(oldName, entity.name)
        splitRowsContaining(oldName).forEach { row ->
            renameAccountInSplits(row.splits, oldName, entity.name)?.let {
                updateSplits(row.id, it)
            }
        }
    }
}

/** [AccountDao.splitRowsContaining] 的投影行：只取重写拆分所需的两列 */
data class TransactionSplitRow(
    val id: Long,
    val splits: String,
)
