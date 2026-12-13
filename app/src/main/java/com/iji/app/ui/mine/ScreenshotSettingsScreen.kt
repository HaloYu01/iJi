package com.iji.app.ui.mine

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.iji.app.accessibility.CapturePreferences
import com.iji.app.ui.components.IjiSettingsDropdownRow
import com.iji.app.ui.components.IjiSettingsSection
import com.iji.app.ui.components.ijiTopBarContentPadding
import com.iji.app.ui.components.ijiPageBottomPadding
import com.iji.app.ui.theme.LocalDimens
import com.iji.app.ui.theme.TextSecondary

/**
 * 「识屏设置」页：触发方式 + 截屏后的等待时长。
 *
 * 应用内不提供发起识屏的按钮；来源与可用状态在「自动记账」主页看。
 */
@Composable
fun ScreenshotSettingsScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    var delaySec by remember { mutableStateOf(CapturePreferences.captureDelaySeconds(context)) }

    MineSubPage(title = "识屏设置", onBack = onBack) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = LocalDimens.current.screenPadding)
                .padding(top = ijiTopBarContentPadding(), bottom = ijiPageBottomPadding(32.dp)),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            ScreenshotTriggerChips()

            IjiSettingsSection("触发后行为") {
                IjiSettingsDropdownRow(
                    title = "识屏倒计时",
                    options = CAPTURE_DELAY_OPTIONS,
                    selected = delaySec,
                    onSelect = {
                        delaySec = it
                        CapturePreferences.setCaptureDelaySeconds(context, it)
                    },
                    label = { "$it 秒" },
                    subtitle = "触发截屏后留给你切到账单页的时间",
                )
            }

            Text(
                "截屏来源在「自动记账」页选择，这里只调等待时长。",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
                modifier = Modifier.padding(horizontal = 4.dp),
            )
        }
    }
}
