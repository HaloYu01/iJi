package com.iji.app.ui.mine

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.iji.app.remote.RemoteAnnouncement
import com.iji.app.remote.RemoteConfigStore
import com.iji.app.ui.components.IjiDialog
import com.iji.app.ui.theme.TextSecondary

/**
 * 云端远程配置的启动入口（§9.2.2）：后台拉一次配置，有未读公告时弹一次。
 *
 * [enabled] = 不在引导/重配引导页：公告不能打断首启引导；配置拉取本身不受限，静默失败。
 * 弹窗挂 AppRoot 的 Scaffold 内容层（IjiDialog 宿主要求），与 UpdateDialog 同层。
 */
@Composable
fun AnnouncementHost(enabled: Boolean) {
    val context = LocalContext.current
    LaunchedEffect(Unit) { RemoteConfigStore.refresh(context) }

    val state by RemoteConfigStore.state.collectAsStateWithLifecycle()
    var checkedThisSession by remember { mutableStateOf(false) }
    var active by remember { mutableStateOf<RemoteAnnouncement?>(null) }

    LaunchedEffect(state, enabled) {
        if (!enabled || checkedThisSession || active != null) return@LaunchedEffect
        val ann = state.content?.announcement ?: return@LaunchedEffect
        if (RemoteConfigStore.isAnnouncementRead(context, ann.id)) return@LaunchedEffect
        checkedThisSession = true
        active = ann
    }

    val ann = active ?: return
    val dismiss = {
        RemoteConfigStore.markAnnouncementRead(context, ann.id)
        active = null
    }
    IjiDialog(
        show = true,
        onDismissRequest = dismiss,
        title = ann.title,
        confirmText = "知道了",
        showDismiss = false,
        onConfirm = dismiss,
    ) {
        Column {
            Text(ann.body, style = MaterialTheme.typography.bodyMedium)
            ann.date?.takeIf { it.isNotBlank() }?.let { date ->
                Spacer(Modifier.height(6.dp))
                Text(date, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        }
    }
}
