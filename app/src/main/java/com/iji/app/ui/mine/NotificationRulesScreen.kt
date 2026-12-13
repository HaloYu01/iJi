package com.iji.app.ui.mine

import android.app.NotificationManager
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.iji.app.accessibility.AutoBookkeepingPrefs
import com.iji.app.accessibility.PaymentAccessibilityStatus
import com.iji.app.accessibility.PaymentNotificationFilter
import com.iji.app.accessibility.PaymentNotificationParser
import com.google.android.accessibility.selecttospeak.SelectToSpeakService
import com.iji.app.data.repository.SettingsRepository
import com.iji.app.ui.components.IjiFormCard
import com.iji.app.ui.components.IjiFormDivider
import com.iji.app.ui.components.IjiFormSectionTitle
import com.iji.app.ui.components.IjiSettingSwitch
import com.iji.app.ui.components.IjiSettingValue
import com.iji.app.ui.components.IjiSettingsDivider
import com.iji.app.ui.components.IjiSettingsDropdownRow
import com.iji.app.ui.components.IjiSettingsRow
import com.iji.app.ui.components.IjiTextAction
import com.iji.app.ui.components.LocalSnackbarController
import com.iji.app.ui.components.ijiTopBarContentPadding
import com.iji.app.ui.components.ijiPageBottomPadding
import com.iji.app.ui.theme.LocalDimens
import com.iji.app.ui.theme.TextSecondary
import com.iji.app.ui.util.sharedMainViewModel
import top.yukonga.miuix.kmp.basic.TextField

/**
 * 通知识别规则：无障碍开关 + 关键词闸门 + 支持来源。
 *
 * 这三件事原先在自动记账页是「一张状态卡 + 两个弹窗」：30 个词的白名单挤在
 * 单行输入框里，来源清单也塞进弹窗，改一个词要滚半天。改成整页后，
 * 输入框和清单都有足够高度，且页面里没有任何二级弹窗。
 */
@Composable
fun NotificationRulesScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    val snackbar = LocalSnackbarController.current

    var a11yEnabled by remember { mutableStateOf(PaymentAccessibilityStatus.isEnabled(context)) }
    var masterEnabled by remember { mutableStateOf(AutoBookkeepingPrefs.masterEnabled(context)) }
    var notifyEnabled by remember { mutableStateOf(AutoBookkeepingPrefs.notifyEnabled(context)) }
    val mainVm = sharedMainViewModel()
    var ledger by remember { mutableStateOf(AutoBookkeepingPrefs.notifyLedger(context)) }
    val ledgerOptions = listOf("") + mainVm.ledgers.toList()
    var whitelist by remember {
        mutableStateOf(
            SettingsRepository.getString(
                context,
                PaymentNotificationFilter.KEY_WHITELIST,
                PaymentNotificationFilter.DEFAULT_WHITELIST,
            ),
        )
    }
    var blacklist by remember {
        mutableStateOf(SettingsRepository.getString(context, PaymentNotificationFilter.KEY_BLACKLIST, ""))
    }
    /** 改一项立刻写盘（与「记账偏好」一致），不再需要「保存」按钮，也不会有未保存的脏状态 */
    fun persist(nextWhitelist: String, nextBlacklist: String) {
        SettingsRepository.setString(
            context,
            PaymentNotificationFilter.KEY_WHITELIST,
            nextWhitelist,
        )
        SettingsRepository.setString(
            context,
            PaymentNotificationFilter.KEY_BLACKLIST,
            nextBlacklist,
        )
    }

    val sources = remember { PaymentNotificationParser.supportedSources.values.toList() }

    MineSubPage(title = "通知记账", onBack = onBack) {
        Column(
            modifier = Modifier
                .weight(1f)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = LocalDimens.current.screenPadding)
                .padding(top = ijiTopBarContentPadding(), bottom = ijiPageBottomPadding(24.dp)),
            verticalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            IjiFormCard {
                IjiSettingsRow(
                    title = "通知记账",
                    subtitle = "读支付通知，点「记一笔」确认后才入账",
                ) {
                    IjiSettingSwitch(notifyEnabled) { on ->
                        notifyEnabled = on
                        AutoBookkeepingPrefs.setNotifyEnabled(context, on)
                        // 关掉后把还挂在通知栏的待确认提示撤掉，避免点了又进面板
                        if (!on) {
                            context.getSystemService(NotificationManager::class.java)
                                ?.cancel(SelectToSpeakService.NOTIFICATION_ID)
                        }
                    }
                }
                IjiSettingsDivider()
                IjiSettingsDropdownRow(
                    title = "落账账本",
                    subtitle = "通知账单预填到这本账，留空跟随当前账本",
                    options = ledgerOptions,
                    selected = ledger,
                    onSelect = {
                        ledger = it
                        AutoBookkeepingPrefs.setNotifyLedger(context, it)
                    },
                    label = { if (it.isBlank()) "跟随当前账本" else it },
                )
                IjiSettingsDivider()
                IjiSettingsRow(
                    title = "无障碍服务",
                    subtitle = (if (a11yEnabled) {
                        "已开启：只读支付类通知的文字，本机解析后提示你确认。"
                    } else {
                        "未开启：需要在系统「无障碍」里授权，应用才能读到通知文字。"
                    }) + if (!masterEnabled) " 应用内总闸已关闭，暂不会提示记账。" else "",
                    // 整行可点：动作不再是独立小按钮，尾部只留「文案 + ›」
                    onClick = {
                        if (!PaymentAccessibilityStatus.openSettings(context)) {
                            snackbar.show("无法打开系统无障碍设置")
                        }
                    },
                ) {
                    IjiSettingValue(if (a11yEnabled) "去设置" else "去开启")
                }
            }

            Column {
                IjiFormSectionTitle("过滤关键词")
                IjiFormCard {
                    Column(Modifier.padding(16.dp)) {
                        Text(
                            "命中白名单任一词、且不含黑名单词的通知才会去识别；白名单留空 = 不过滤。",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                        )
                        Spacer(Modifier.height(12.dp))
                        // 字段名用正文色/字号，和灰色说明文案拉开层级
                        Text("白名单（逗号 / 换行分隔）", style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(6.dp))
                        TextField(
                            value = whitelist,
                            onValueChange = {
                                whitelist = it
                                persist(it, blacklist)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            // 不再套自绘灰框：Miuix 自带背景与焦点描边，外套一层圆角会把蓝框裁掉
                            minLines = 5,
                            maxLines = 10,
                        )
                        Spacer(Modifier.height(12.dp))
                        Text("黑名单（命中即忽略，优先级更高）", style = MaterialTheme.typography.bodyMedium)
                        Spacer(Modifier.height(6.dp))
                        TextField(
                            value = blacklist,
                            onValueChange = {
                                blacklist = it
                                persist(whitelist, it)
                            },
                            modifier = Modifier.fillMaxWidth(),
                            minLines = 3,
                            maxLines = 6,
                        )
                    }
                    // 状态与重置都是「这组关键词」的属性，放进同一张卡；挂在卡外会被当成别的区块
                    IjiFormDivider()
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text(
                            "即时生效 · 白名单 ${PaymentNotificationFilter.wordCount(whitelist)} 词，" +
                                "黑名单 ${PaymentNotificationFilter.wordCount(blacklist)} 词",
                            style = MaterialTheme.typography.bodySmall,
                            color = TextSecondary,
                            modifier = Modifier.weight(1f),
                        )
                        IjiTextAction(
                            text = "恢复默认",
                            compact = true,
                            // 已经是默认词表时不必再给一个无效果的动作
                            enabled = whitelist.trim() != PaymentNotificationFilter.DEFAULT_WHITELIST ||
                                blacklist.isNotBlank(),
                            onClick = {
                                whitelist = PaymentNotificationFilter.DEFAULT_WHITELIST
                                blacklist = ""
                                persist(PaymentNotificationFilter.DEFAULT_WHITELIST, "")
                            },
                        )
                    }
                }
            }

            Column {
                IjiFormSectionTitle("已支持识别的来源（${sources.size}）")
                IjiFormCard {
                    sources.forEachIndexed { index, name ->
                        if (index > 0) IjiFormDivider()
                        Text(
                            name,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp),
                        )
                    }
                    IjiFormDivider()
                    Text(
                        "以上为带专属模板的来源；其余通知会走通用兜底（识别金额与收支方向）。",
                        style = MaterialTheme.typography.bodySmall,
                        color = TextSecondary,
                        modifier = Modifier.padding(16.dp),
                    )
                }
            }
        }

        val lifecycleOwner = LocalLifecycleOwner.current
        DisposableEffect(lifecycleOwner) {
            val observer = LifecycleEventObserver { _, event ->
                if (event == Lifecycle.Event.ON_RESUME) {
                    a11yEnabled = PaymentAccessibilityStatus.isEnabled(context)
                    masterEnabled = AutoBookkeepingPrefs.masterEnabled(context)
                }
            }
            lifecycleOwner.lifecycle.addObserver(observer)
            onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
        }
    }
}


