package com.iji.app.ui.mine

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.unit.dp
import com.iji.app.ui.theme.MiuixPrimary
import com.iji.app.ui.theme.TextSecondary
import com.iji.app.update.UpdateChecker
import com.iji.app.update.UpdateState
import java.util.Locale

/**
 * 更新弹窗与「检查更新」子页共用的展示件。
 *
 * 两个入口渲染同一个 [UpdateFlow] 状态机，展示规则只写一份：
 * 进度条画法、大小格式化、日志截断长度改一处，弹窗与子页同步生效。
 */

/** 更新日志最多展示这么多字符（远端可能返回整篇日志） */
internal const val UPDATE_NOTES_MAX_CHARS = 400

/** 状态行 / 标题里的大小后缀（如「 · 12.3 MB」）；接口没给大小时为空串 */
internal val UpdateChecker.UpdateInfo.sizeSuffix: String
    get() = sizeBytes?.let { " · ${formatSize(it)}" } ?: ""

/** 下载进度 0..1；接口没给总大小时按 0 处理 */
internal fun UpdateState.Downloading.progressOf(): Float =
    if (total > 0) (received.toFloat() / total).coerceIn(0f, 1f) else 0f

/** 字节数转可读大小（1 位小数，B/KB/MB）；固定 Locale.US，避免某些区域把小数点写成逗号 */
internal fun formatSize(bytes: Long): String = when {
    bytes <= 0L -> "未知大小"
    bytes < 1024L -> "$bytes B"
    bytes < 1024L * 1024L -> String.format(Locale.US, "%.1f KB", bytes / 1024.0)
    else -> String.format(Locale.US, "%.1f MB", bytes / (1024.0 * 1024.0))
}

/** 细进度条：不引 M3 的 LinearProgressIndicator，避免版本差异带来的 API 变动 */
@Composable
internal fun UpdateProgressBar(progress: Float) {
    val p = progress.coerceIn(0f, 1f)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(6.dp)
            .clip(CircleShape)
            .background(MiuixPrimary.copy(alpha = 0.15f)),
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth(p)
                .fillMaxHeight()
                .clip(CircleShape)
                .background(MiuixPrimary),
        )
    }
}

/** 灰色辅助状态行（下载字节数、安装等待等一句话说明） */
@Composable
internal fun UpdateStatusLine(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
}
