package com.iji.app.data.importer

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToLong

/**
 * 各来源解析器的共用工具。
 *
 * 全部为纯函数：不碰 Android API，便于 JVM 单测覆盖「金额/日期/CSV 引号」这些最容易错的地方。
 */

/** 含时分的日期格式，按从精确到宽松排列 */
private val DATE_TIME_PATTERNS = listOf(
    "yyyy-MM-dd HH:mm:ss",
    "yyyy-MM-dd HH:mm",
    "yyyy/M/d HH:mm:ss",
    "yyyy/MM/dd HH:mm:ss",
    "yyyy/M/d H:m",
    "yyyy-M-d H:m",
    "yyyy-M-d H:m:s",
    "yyyy/M/d HH:mm",
)

/** 只有日期的格式（minuteOfDay 记为 -1） */
private val DATE_PATTERNS = listOf(
    "yyyy-MM-dd",
    "yyyy-M-d",
    "yyyy/M/d",
    "yyyy/MM/dd",
)

/** "12:30" / "12:30:00" */
private val TIME_OF_DAY = Regex("""^(\d{1,2}):(\d{2})(?::(\d{2}))?$""")

/**
 * 宽松解析日期时间 → (日期, 当天第几分钟)；解析不了返回 null。
 *
 * 解析失败由调用方计为「失败行」并跳过，绝不用当前时间兜底 —— 否则同一份脏数据
 * 重复导入会每次都变新记录，查重永远失效。
 */
internal fun parseDateTimeLoose(raw: String): Pair<LocalDate, Int>? {
    val text = raw.trim()
    if (text.isEmpty()) return null

    for (pattern in DATE_TIME_PATTERNS) {
        val parsed = runCatching {
            LocalDateTime.parse(text, DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
        }.getOrNull()
        if (parsed != null) return parsed.toLocalDate() to (parsed.hour * 60 + parsed.minute)
    }
    for (pattern in DATE_PATTERNS) {
        val parsed = runCatching {
            LocalDate.parse(text, DateTimeFormatter.ofPattern(pattern, Locale.getDefault()))
        }.getOrNull()
        if (parsed != null) return parsed to -1
    }
    return null
}

/**
 * Excel 日期单元格转日期：xlsx 里日期是 1899-12-30 起的序列号。
 * 1900 年被 Excel 当成闰年（多出的假 2/29 是序列号 60），序列号 >= 61 要少算一天。
 */
internal fun excelSerialToDateTime(raw: String): Pair<LocalDate, Int>? {
    val serial = raw.trim().toDoubleOrNull() ?: return null
    if (serial <= 0.0 || serial > 2_958_465.0) return null // 超出 9999 年的明显不是日期
    val days = serial.toLong()
    val base = if (days < 61) LocalDate.of(1899, 12, 31) else LocalDate.of(1899, 12, 30)
    var date = base.plusDays(days)
    val fraction = serial - days
    val rawMinute = if (fraction > 0.0) (fraction * 24 * 60).roundToLong().toInt() else -1
    val minuteOfDay = when {
        rawMinute < 0 -> -1
        // 四舍五入可能得到 1440：进位到次日 00:00，否则会破坏 0..1439 约定
        rawMinute >= 1440 -> {
            date = date.plusDays(1)
            0
        }
        else -> rawMinute
    }
    return date to minuteOfDay
}

/**
 * 独立的时间单元格 → 当天第几分钟。
 *
 * 兼容两种形态：文本 `12:30(:00)`，以及 Excel 时间序列号（0..1 的小数）。
 * 解析不了返回 null，由调用方决定是否回退到日期列自带的小数部分。
 */
internal fun parseTimeCell(raw: String): Int? {
    val text = raw.trim()
    if (text.isEmpty()) return null
    TIME_OF_DAY.matchEntire(text)?.let { match ->
        val hour = match.groupValues[1].toIntOrNull() ?: return null
        val minute = match.groupValues[2].toIntOrNull() ?: return null
        if (hour !in 0..23 || minute !in 0..59) return null
        return hour * 60 + minute
    }
    val value = text.toDoubleOrNull() ?: return null
    if (value < 0.0 || value >= 1.0) return null
    return (value * 1440.0).roundToLong().toInt().coerceIn(0, 1439)
}

/** 金额文本 → 分。去掉 ¥ / 千分位 / 全角负号，统一取绝对值（收支方向由类型决定）。 */
internal fun parseAmountCents(raw: String): Long {
    val cleaned = raw
        .replace("¥", "")
        .replace("￥", "")
        .replace(",", "")
        .replace("，", "")
        .replace("\u00A0", "")
        .replace(" ", "")
        .trim()
    if (cleaned.isEmpty()) return 0L
    val unsigned = cleaned
        .removePrefix("-")
        .removePrefix("−")
        .removePrefix("－")
        .removePrefix("+")
    val value = unsigned.toDoubleOrNull() ?: return 0L
    return (abs(value) * 100).roundToLong()
}

/** 解析一行 CSV，支持引号包裹与 `""` 转义引号、字段内逗号。 */
internal fun parseCsvLine(line: String): List<String> {
    val result = mutableListOf<String>()
    val sb = StringBuilder()
    var inQuotes = false
    var i = 0
    while (i < line.length) {
        val c = line[i]
        when {
            c == '"' && inQuotes && i + 1 < line.length && line[i + 1] == '"' -> {
                sb.append('"')
                i++
            }
            c == '"' -> inQuotes = !inQuotes
            c == ',' && !inQuotes -> {
                result.add(sb.toString())
                sb.clear()
            }
            else -> sb.append(c)
        }
        i++
    }
    result.add(sb.toString())
    return result.map { it.trim() }
}
/**
 * 按记录解析整段 CSV，支持引号内换行。
 *
 * 之前按 `lines()` 拆行，备注里一旦有换行就会把一条记录拆成两条、列全错位；
 * 这里跨行维护引号状态，只有引号外的换行才结束记录。
 */
internal fun parseCsvRecords(text: String): List<List<String>> {
    val source = text.removePrefix("\uFEFF")
    val records = mutableListOf<List<String>>()
    var fields: MutableList<String> = mutableListOf()
    val field = StringBuilder()
    var inQuotes = false
    var i = 0
    while (i < source.length) {
        val c = source[i]
        when {
            c == '"' && inQuotes && i + 1 < source.length && source[i + 1] == '"' -> {
                field.append('"')
                i++
            }
            c == '"' -> inQuotes = !inQuotes
            c == ',' && !inQuotes -> {
                fields.add(field.toString().trim())
                field.setLength(0)
            }
            (c == '\n' || c == '\r') && !inQuotes -> {
                if (c == '\r' && i + 1 < source.length && source[i + 1] == '\n') i++
                fields.add(field.toString().trim())
                field.setLength(0)
                if (fields.any { it.isNotEmpty() }) records.add(fields)
                fields = mutableListOf()
            }
            else -> field.append(c)
        }
        i++
    }
    if (field.isNotEmpty() || fields.isNotEmpty()) {
        fields.add(field.toString().trim())
        if (fields.any { it.isNotEmpty() }) records.add(fields)
    }
    return records
}