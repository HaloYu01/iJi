package com.iji.app.ui.mine

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.iji.app.data.repository.SettingsRepository
import com.iji.app.ui.components.IjiDialog
import com.iji.app.ui.components.IjiGlassBottomButton
import com.iji.app.ui.components.exitApp
import com.iji.app.ui.components.glassBackdropRecord
import com.iji.app.ui.components.ijiTopBarContentPadding
import com.iji.app.ui.components.ijiPageBottomPadding
import com.iji.app.ui.components.rememberGlassBackdrop
import com.iji.app.ui.theme.FloatingBarLightRed
import com.iji.app.ui.theme.LocalDimens
import kotlinx.coroutines.launch

/**
 * 隐私政策页：正文与首次启动同意页共用 [privacyPolicyItems]，
 * 同意状态以徽标形式融在头部卡右上角（[privacyPolicyItems] 的 consentAgreed 参数）。
 * 撤回 = 清零已同意版本后退出，下次冷启动重新征求同意。
 */
@Composable
fun PrivacyPolicyScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val agreed = SettingsRepository.getInt(
        context, SettingsRepository.KEY_PRIVACY_AGREED_VERSION, 0,
    ) >= privacyPolicyVersion
    var showRevokeConfirm by remember { mutableStateOf(false) }

    MineSubPage(title = "隐私政策", onBack = onBack) {
        // 撤回同意是页面级危险操作：钉底悬浮玻璃按钮 + 淡红警示色（采样只录内容列，
        // 按钮在页面里随转场滑入滑出）；未同意时没有可撤回的对象，不显示按钮
        val contentGlass = rememberGlassBackdrop()
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            LazyColumn(
                modifier = Modifier
                    .fillMaxSize()
                    .glassBackdropRecord(contentGlass),
                contentPadding = PaddingValues(
                    top = ijiTopBarContentPadding(),
                    start = 16.dp,
                    end = 16.dp,
                    bottom = ijiPageBottomPadding(96.dp),
                ),
            ) {
                privacyPolicyItems(consentAgreed = agreed)
            }

            if (agreed) {
                IjiGlassBottomButton(
                    text = "撤回同意",
                    containerColor = FloatingBarLightRed,
                    onClick = { showRevokeConfirm = true },
                    backdrop = contentGlass.backdrop,
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(horizontal = LocalDimens.current.screenPadding)
                        .navigationBarsPadding()
                        .padding(bottom = 10.dp),
                )
            }
        }
    }

    IjiDialog(
        show = showRevokeConfirm,
        onDismissRequest = { showRevokeConfirm = false },
        title = "撤回隐私政策同意",
        summary = "撤回后将退出应用，下次打开需重新同意《隐私政策》；本机数据不会删除。",
        confirmText = "撤回并退出",
        confirmColor = MaterialTheme.colorScheme.error,
        onConfirm = {
            showRevokeConfirm = false
            scope.launch {
                // 等 DataStore 落盘再退出，避免杀进程丢标记
                SettingsRepository.setIntAwait(
                    context, SettingsRepository.KEY_PRIVACY_AGREED_VERSION, 0,
                )
                context.exitApp()
            }
        },
    )
}
