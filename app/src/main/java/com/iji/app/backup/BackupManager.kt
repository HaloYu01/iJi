package com.iji.app.backup

import android.content.Context
import android.util.Log
import com.iji.app.data.db.DbProvider
import com.iji.app.data.repository.BackupRepository
import com.iji.app.data.repository.ConfigBackupRepository
import com.iji.app.data.repository.TransactionRepository
import com.iji.app.diag.AppDiag
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import org.json.JSONArray
import org.json.JSONObject
import java.io.File

/**
 * 加密备份的落盘与读取。
 *
 * 备份内容 = **完整快照**（配置 + 交易流水），一次搞定换机/误删恢复：
 * - 配置部分复用 [ConfigBackupRepository]，覆盖分类/标签/账户/账本/预算/模板/周期规则/偏好
 * - 流水部分复用 [BackupRepository.toBackupJson] 的既有格式（还原时直接走已有的 JSON 导入）
 *
 * 文件落在 `getExternalFilesDir("backups")`：应用专属外部目录，无需任何存储权限，
 * 但可被文件管理器 / adb 取出（用户需要能带走自己的数据）。
 */
object BackupManager {

    private const val TAG = "BackupManager"
    private const val DIR = "backups"
    private const val PREFIX = "iji_backup_"
    private const val PREFIX_CONFIG = "iji_config_"
    private const val PREFIX_TX = "iji_tx_"
    private const val EXT = ".ijbak"

    /**
     * 备份内容：全量 = 配置 + 全部流水（换机/误删都能救）；
     * 仅配置 = 分类/账户/预算等设置，不含流水，体积小；
     * 流水 = 只含流水，用于只搬账目、不动本机配置。
     * 两者落盘与上传都先 gzip 再 AES 加密。
     */
    enum class Content(val label: String, val prefix: String) {
        FULL("全量备份", PREFIX),
        CONFIG("仅配置", PREFIX_CONFIG),
        TRANSACTIONS("仅流水", PREFIX_TX),
    }

    /** 从文件名识别备份内容（清单展示用）；不认识返回 null */
    fun contentOf(fileName: String): Content? = when {
        fileName.startsWith(PREFIX) -> Content.FULL
        fileName.startsWith(PREFIX_CONFIG) -> Content.CONFIG
        fileName.startsWith(PREFIX_TX) -> Content.TRANSACTIONS
        else -> null
    }

    /** 保留最近 N 份，超出自动删最旧的（备份文件会随流水增长，不限量会吃满存储） */
    const val KEEP_COUNT = 7

    fun backupDir(context: Context): File? =
        context.getExternalFilesDir(DIR)?.also { if (!it.exists()) it.mkdirs() }

    /** 构建完整快照（明文 JSON） */
    suspend fun buildSnapshot(context: Context): String {
        val configJson = ConfigBackupRepository.exportJson(context)
        val repository = TransactionRepository(DbProvider.database.transactionDao())
        val transactions = repository.transactions.first()
        val txJson = BackupRepository().toBackupJson(transactions)

        return JSONObject().apply {
            put("kind", "iji-full")
            put("version", 1)
            put("app", "i记")
            put("exportTime", System.currentTimeMillis())
            put("transactionCount", transactions.size)
            put("config", JSONObject(configJson))
            put("transactions", JSONArray(txJson))
        }.toString()
    }

    /** 纯配置快照：结构与全量对齐（都有 config 节点），恢复侧同一套逻辑即可识别 */
    suspend fun buildConfigSnapshot(context: Context): String = JSONObject().apply {
        put("kind", "iji-config")
        put("version", 1)
        put("app", "i记")
        put("exportTime", System.currentTimeMillis())
        put("config", JSONObject(ConfigBackupRepository.exportJson(context)))
    }.toString()

    /**
     * 纯流水快照：只带 transactions 节点、不带 config，恢复侧 [restoreSnapshot] 对
     * config 缺失天然跳过配置还原，无需单独的恢复逻辑。
     */
    suspend fun buildTransactionsSnapshot(context: Context): String {
        val repository = TransactionRepository(DbProvider.database.transactionDao())
        val transactions = repository.transactions.first()
        val txJson = BackupRepository().toBackupJson(transactions)
        return JSONObject().apply {
            put("kind", "iji-tx")
            put("version", 1)
            put("app", "i记")
            put("exportTime", System.currentTimeMillis())
            put("transactionCount", transactions.size)
            put("transactions", JSONArray(txJson))
        }.toString()
    }

    /** 备份文件名（本地与网盘共用同一命名约定，便于人工核对「云上那份是哪次」） */
    fun newBackupName(nowMillis: Long = System.currentTimeMillis()): String = "$PREFIX$nowMillis$EXT"

    /**
     * 手动 / 自动共用的落盘备份：构建快照 → gzip+AES → 写入应用外部目录，并按 [KEEP_COUNT] 清理同类旧份。
     *
     * @return 成功时为文件名；失败给可直接展示的原因（外部目录不可用 / 加密失败 / 写入失败）
     */
    suspend fun writeBackup(context: Context, content: Content = Content.FULL): Result<String> {
        val result = withContext(Dispatchers.IO) {
            val dir = backupDir(context)
                ?: return@withContext Result.failure(IllegalStateException("外部存储不可用，无法写入备份"))
            val plain = runCatching {
                when (content) {
                    Content.FULL -> buildSnapshot(context)
                    Content.CONFIG -> buildConfigSnapshot(context)
                    Content.TRANSACTIONS -> buildTransactionsSnapshot(context)
                }
            }.getOrElse { return@withContext Result.failure(it) }
            val encrypted = BackupCipher.encrypt(plain.toByteArray(Charsets.UTF_8))
                ?: return@withContext Result.failure(IllegalStateException("加密失败，未写入备份文件"))
            val name = "${content.prefix}${System.currentTimeMillis()}$EXT"
            runCatching { File(dir, name).writeBytes(encrypted) }
                .onSuccess { prune(dir, content.prefix) }
                .map { name }
        }
        // 手动与自动备份共用这里；成败各记一行，真机排障先看这条
        result.fold(
            onSuccess = { name ->
                val kb = runCatching { backupDir(context)?.let { File(it, name).length() / 1024 } }
                    .getOrNull() ?: 0L
                AppDiag.log("备份写入成功 ${content.label} $name（$kb KB）")
            },
            onFailure = {
                AppDiag.log("备份写入失败 ${content.label}：${it.message ?: it.javaClass.simpleName}")
            },
        )
        return result
    }

    /**
     * 还原一份完整快照：配置按「合并」方式还原（同名跳过），流水**追加**导入。
     *
     * 本地备份恢复与网盘备份恢复共用这一份逻辑 —— 两处各写一遍迟早会走偏
     * （比如一边还原了配置、另一边忘了）。
     *
     * @param importTransactions 把流水 JSON 数组交给 ViewModel 导入，返回 (成功, 失败)
     * @return 可直接展示给用户的摘要
     */
    suspend fun restoreSnapshot(
        context: Context,
        snapshotJson: String,
        importTransactions: (String) -> Pair<Int, Int>,
    ): String {
        val summary = try {
            val root = JSONObject(snapshotJson)
            val configText = root.optJSONObject("config")?.toString()
            val configResult = configText?.let { ConfigBackupRepository.importJson(context, it) }
            val txArray = root.optJSONArray("transactions")
            var txOk = 0
            var txFailed = 0
            if (txArray != null && txArray.length() > 0) {
                val result = importTransactions(txArray.toString())
                txOk = result.first
                txFailed = result.second
            }
            buildString {
                // 流水快照没有 config 节点，此时不该报「配置还原 0 项」误导用户
                if (configText != null) append("配置还原 ${configResult?.total ?: 0} 项")
                if (txOk > 0) {
                    if (isNotEmpty()) append("；")
                    append("流水导入 $txOk 条")
                }
                if (txFailed > 0) append("（$txFailed 条失败）")
            }.ifEmpty { "快照无可还原内容" }
        } catch (t: Throwable) {
            AppDiag.log("备份还原失败：${t.javaClass.simpleName}")
            throw t
        }
        AppDiag.log("备份还原完成：$summary")
        return summary
    }

    /** 全部备份（全量 + 仅配置 + 流水），最新在前 */
    fun listBackups(context: Context): List<File> =
        backupDir(context)
            ?.listFiles { f -> contentOf(f.name) != null && f.name.endsWith(EXT) }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()

    fun latestBackup(context: Context): File? = listBackups(context).firstOrNull()

    /** 最近一次备份时间（毫秒）；无备份返回 0 */
    fun latestBackupTime(context: Context): Long = latestBackup(context)?.lastModified() ?: 0L

    /** 读取并解密指定备份（旧版未压缩的备份同样可读）；失败返回 null */
    suspend fun readSnapshot(context: Context, file: File): String? = withContext(Dispatchers.IO) {
        val bytes = runCatching { file.readBytes() }.getOrNull()
        if (bytes == null) {
            AppDiag.log("备份读取失败（文件不可读）：${file.name}")
            return@withContext null
        }
        decodeSnapshot(bytes)
    }

    /**
     * 备份字节 → 明文 JSON：是加密备份就解密，否则按 UTF-8 读。
     *
     * @return null 表示确认加密但解不开（换设备 / 密钥被清 / 损坏）。不能退化成按明文读，
     *         那只会把密文解成乱码、最后报「无法识别」，把真实原因藏起来。
     */
    fun decodeSnapshot(bytes: ByteArray): String? =
        if (BackupCipher.isEncrypted(bytes)) {
            BackupCipher.decrypt(bytes)?.let { String(it, Charsets.UTF_8) } ?: run {
                AppDiag.log("加密备份解密失败：非本机密钥加密或文件损坏")
                null
            }
        } else {
            String(bytes, Charsets.UTF_8)
        }

    /** 备份总占用（字节） */
    fun totalSize(context: Context): Long = listBackups(context).sumOf { it.length() }

    fun deleteBackup(context: Context, file: File): Boolean = runCatching { file.delete() }.getOrDefault(false)

    /** 同类（同前缀）超出 KEEP_COUNT 的旧备份从最旧开始删 */
    private fun prune(dir: File, prefix: String) {
        val files = dir.listFiles { f -> f.name.startsWith(prefix) && f.name.endsWith(EXT) }
            ?.sortedByDescending { it.lastModified() }
            .orEmpty()
        files.drop(KEEP_COUNT).forEach { old ->
            runCatching { old.delete() }
                .onFailure { Log.w(TAG, "清理旧备份失败：${old.name}", it) }
        }
    }
}