package com.iji.app.ui.components

import android.content.Context
import android.net.Uri
import com.iji.app.data.importer.ExcelTableReader
import java.nio.charset.Charset

/**
 * 账单文件读取结果。
 *
 * 之所以要区分「文本」「表格」「旧版 Excel」「读失败」，是因为过去一律
 * `bufferedReader().readText()`：用户当真选了 `.xlsx`，读出来是一堆控制字符，
 * 解析结果「成功 0 条、失败 0 条」——既没说清为什么不支持，也没提示改用 CSV。
 */
sealed interface ImportFileResult {
    /** 读到了纯文本内容（已去 BOM、已尝试修复乱码） */
    data class Text(val content: String, val encoding: String) : ImportFileResult

    /** 读到了 xlsx 表格（第一个工作表，已解析成行列文本） */
    data class Sheet(val rows: List<List<String>>) : ImportFileResult

    /** 旧版 `.xls`（OLE2 二进制）—— 需要用户另存为 xlsx / CSV */
    data object ExcelLegacy : ImportFileResult

    /** 空文件或读取失败 */
    data class Failure(val reason: String) : ImportFileResult
}

/**
 * 读取账单导入文件。
 *
 * 支持：CSV / TXT 等纯文本账单（微信、支付宝导出都是 CSV）；以及 `.xlsx`（自研轻量解析）。
 * 不支持：`.xls`（OLE2）—— 给出可操作提示，而不是把二进制当文本硬塞给解析器。
 *
 * 编码：优先 UTF-8；若出现替换字符（U+FFFD）再按 GBK 试一次 —— 国内银行导出
 * 仍有大量 GBK 文件，不兜这一下会整列乱码。
 */
fun readImportFile(context: Context, uri: Uri): ImportFileResult {
    val bytes = runCatching {
        context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
    }.getOrNull() ?: return ImportFileResult.Failure("无法读取文件")

    if (bytes.isEmpty()) return ImportFileResult.Failure("文件是空的")

    if (isExcelBinary(bytes)) {
        return runCatching { ExcelTableReader.read(bytes) }
            .fold(
                onSuccess = { rows ->
                    if (rows.isEmpty()) {
                        // POI 的异常已在读取层吞掉，把根因带在提示里，真机上不用抓 logcat 也能定位；
                        // ExceptionInInitializerError 的 message 为空，要沿 cause 链取最底层
                        val cause = generateSequence(ExcelTableReader.lastError) { it.cause }.lastOrNull()
                        val detail = cause?.let { "（${it.javaClass.name}: ${it.message ?: ""}）" } ?: ""
                        ImportFileResult.Failure("没有读到表格内容$detail，请确认文件未损坏")
                    } else ImportFileResult.Sheet(rows)
                },
                onFailure = { ImportFileResult.Failure("Excel 解析失败：${it.message ?: "文件可能已损坏"}") },
            )
    }

    val utf8 = String(bytes, Charsets.UTF_8)
    if ('\uFFFD' in utf8) {
        val gbk = runCatching { String(bytes, Charset.forName("GBK")) }.getOrNull()
        if (gbk != null && '\uFFFD' !in gbk) {
            return ImportFileResult.Text(gbk.removePrefix("\uFEFF"), "GBK")
        }
    }
    return ImportFileResult.Text(utf8.removePrefix("\uFEFF"), "UTF-8")
}

/** `.xlsx` 是 zip（PK），`.xls` 是 OLE2 复合文档（D0 CF 11 E0）；两者都交给 POI 读取 */
private fun isExcelBinary(bytes: ByteArray): Boolean {
    if (bytes.size < 4) return false
    val zip = bytes[0] == 'P'.code.toByte() && bytes[1] == 'K'.code.toByte()
    val ole2 = bytes[0] == 0xD0.toByte() && bytes[1] == 0xCF.toByte() &&
        bytes[2] == 0x11.toByte() && bytes[3] == 0xE0.toByte()
    return zip || ole2
}

/**
 * 文件选择器的 MIME 过滤（通用，保留给不支持指定来源的入口用）。
 *
 * 具体来源的过滤条件见 `BillSource.mimes`：选一木/小米/咔皮时只放行表格。
 */
val IMPORT_MIME_TYPES = arrayOf(
    "text/*",
    "text/csv",
    "application/csv",
    "application/vnd.ms-excel",
)

/** 旧版 Excel 不支持时给用户看的提示语 */
const val EXCEL_NOT_SUPPORTED_HINT =
    "这是旧版 Excel 文件（.xls），暂不支持。请在 Excel 中另存为 .xlsx 或 CSV 后再导入。"

/**
 * SAF 选中文件的显示名。
 *
 * `uri.lastPathSegment` 拿到的是 documentId（形如 `msf:358`），导入历史里存这个
 * 用户根本认不出导的是哪份；必须查 DISPLAY_NAME。
 */
fun safeDisplayName(context: Context, uri: Uri): String =
    runCatching {
        context.contentResolver
            .query(uri, arrayOf(android.provider.OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { cursor -> if (cursor.moveToFirst()) cursor.getString(0) else null }
    }.getOrNull()
        ?: uri.lastPathSegment.orEmpty().substringAfterLast('/')
