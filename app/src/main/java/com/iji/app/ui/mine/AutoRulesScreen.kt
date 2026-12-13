package com.iji.app.ui.mine

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import com.iji.app.accessibility.AutoBookkeepingPrefs
import com.iji.app.autorecord.AutoRecordStore
import com.iji.app.ui.components.IjiSettingsDropdownRow
import com.iji.app.ui.components.IjiSettingsSection
import com.iji.app.ui.components.ijiTopBarContentPadding
import com.iji.app.ui.components.ijiPageBottomPadding
import com.iji.app.ui.theme.LocalDimens
import com.iji.app.ui.util.sharedMainViewModel

/** 平板/横屏下的内容上限：规则行是「关键词 + 分类 + 删除」，拉满整屏会难以扫读 */
private val CONTENT_MAX_WIDTH = 720.dp

/**
 * 「记账规则」子页：全自动识别之后的归类与去重。
 *
 * 这些内容原先平铺在自动记账主页，把「在不在跑、识别到谁」挤到下面；
 * 单开一页后主页只留状态与入口，规则怎么定都在这里。
 * 半自动不读这里的重复识别策略，所以本页只从全自动分支进入。
 */
@Composable
fun AutoRulesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val mainVm = sharedMainViewModel()
    var refresh by remember { mutableIntStateOf(0) }
    var dupPolicy by remember { mutableStateOf(AutoBookkeepingPrefs.dupPolicy(context)) }
    val unmatched = remember(refresh) { AutoRecordStore.lastUnmatched(context) }
    val accountNames = remember(refresh) {
        runCatching { mainVm.accounts.value.map { it.name } }.getOrDefault(emptyList())
    }

    MineSubPage(title = "记账规则", onBack = onBack) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                // 必须在 verticalScroll 之前：先缩小滚动视口，聚焦的输入框才会被滚到键盘之上
                .imePadding()
                .verticalScroll(rememberScrollState())
                .padding(top = ijiTopBarContentPadding(), bottom = ijiPageBottomPadding(32.dp))
                .padding(horizontal = LocalDimens.current.screenPadding),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = CONTENT_MAX_WIDTH)
                    .fillMaxWidth(),
                verticalArrangement = Arrangement.spacedBy(LocalDimens.current.cardGap),
            ) {
                IjiSettingsSection("识别策略") {
                    IjiSettingsDropdownRow(
                        title = "重复识别",
                        options = AutoBookkeepingPrefs.DUP_POLICY_VALUES,
                        selected = dupPolicy,
                        onSelect = {
                            dupPolicy = it
                            AutoBookkeepingPrefs.setDupPolicy(context, it)
                        },
                        label = AutoBookkeepingPrefs::dupPolicyLabel,
                        subtitle = when (dupPolicy) {
                            AutoBookkeepingPrefs.DUP_BLOCK -> "命中重复直接跳过，不再弹确认卡"
                            AutoBookkeepingPrefs.DUP_OFF -> "不做重复检测，识别到就交给确认卡"
                            else -> "标注「疑似重复」，由你核对是否入账"
                        },
                    )
                }

                // 只在真的没匹配上时才出现：平时这张卡只是一段说明，白占一屏
                if (unmatched.isNotBlank()) {
                    AutoAssetMappingCard(
                        unmatched = unmatched,
                        accounts = accountNames,
                        onMap = { asset ->
                            AutoRecordStore.saveMapping(context, unmatched, asset, platform = "")
                            refresh++
                        },
                    )
                }

                // 顺序与启停直接决定每一层是否参与，先于具体规则展示
                AutoCategoryPriorityCard()

                // 内置表判错时在这里纠正：关键词 → 分类
                AutoCategoryRulesCard()
            }
        }
    }
}
