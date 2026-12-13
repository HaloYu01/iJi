package com.iji.app.ui.mine

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import coil3.compose.SubcomposeAsyncImage
import com.iji.app.R
import com.iji.app.remote.DonationSource
import com.iji.app.remote.DonationSourceResolver
import com.iji.app.remote.RemoteConfigStore
import com.iji.app.ui.components.formatMoney
import com.iji.app.ui.components.ijiTopBarContentPadding
import com.iji.app.ui.components.ijiPageBottomPadding
import com.iji.app.ui.theme.LocalDimens
import com.iji.app.ui.theme.MiuixPrimary
import com.iji.app.ui.theme.Radius
import com.iji.app.ui.theme.TextSecondary
import top.yukonga.miuix.kmp.basic.Card
import top.yukonga.miuix.kmp.basic.CardDefaults

/**
 * 赞赏开发者：赞赏码 + 赞赏名单。
 *
 * 数据源「远端优先、内置兜底」（§9.2.2）：管理平台下发的名单 / 赞赏码优先展示，
 * 未下发或拉取失败回落 DonationData 内置数据；页面不展示同步状态标注。
 */
@Composable
fun DonationScreen(onBack: () -> Unit) {
    val context = LocalContext.current
    // 进页即拉：失败静默，页面回落上次缓存或内置名单
    LaunchedEffect(Unit) { RemoteConfigStore.refresh(context) }
    val state by RemoteConfigStore.state.collectAsStateWithLifecycle()

    val source = remember(state) { DonationSourceResolver.resolve(state.synced, state.content, state.fetchedAt) }
    // 远端条目与内置 DonationRecord 字段同构，映射后共用同一套行渲染
    val records = when (source) {
        is DonationSource.BuiltIn -> donationRecords
        is DonationSource.Remote -> source.records.map {
            DonationRecord(it.name, it.amountCents, it.date, it.note)
        }
    }

    MineSubPage(title = "赞赏开发者", onBack = onBack) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(
                start = LocalDimens.current.screenPadding,
                end = LocalDimens.current.screenPadding,
                top = ijiTopBarContentPadding(),
                bottom = ijiPageBottomPadding(32.dp),
            ),
            verticalArrangement = Arrangement.spacedBy(LocalDimens.current.cardGap),
        ) {
            item { QrCard((source as? DonationSource.Remote)?.qrUrl) }
            item {
                Column {
                    // 分组头：左标签 + 右侧说明，名单随管理台下发持续更新
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 4.dp),
                    ) {
                        Text(
                            "最近支持",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.weight(1f),
                        )
                        Text("持续更新", style = MaterialTheme.typography.bodySmall, color = TextSecondary)
                    }
                    Spacer(Modifier.height(8.dp))
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        cornerRadius = Radius.xxl,
                        colors = CardDefaults.defaultColors(MaterialTheme.colorScheme.surface),
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 16.dp, vertical = 10.dp),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            if (records.isEmpty()) {
                                EmptyHint(
                                    if (source is DonationSource.BuiltIn) "名单由维护者手工填入，暂无记录" else "云端名单暂无记录",
                                )
                            } else {
                                records.forEach { record -> SupporterRow(record) }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun QrCard(remoteQrUrl: String?) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        cornerRadius = Radius.xxl,
        colors = CardDefaults.defaultColors(MaterialTheme.colorScheme.surface),
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            QrImage(remoteQrUrl)
            Spacer(Modifier.height(10.dp))
            Text(
                "感谢您的支持",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.height(4.dp))
            Text(
                "截图后用微信「扫一扫」识别",
                style = MaterialTheme.typography.bodySmall,
                color = TextSecondary,
            )
        }
    }
}

/** 远端赞赏码优先，加载失败回落 APK 内置码——离线也必须可扫 */
@Composable
private fun QrImage(remoteUrl: String?) {
    if (remoteUrl.isNullOrBlank()) {
        Image(
            painter = painterResource(R.drawable.donate_qr),
            contentDescription = "赞赏码",
            modifier = Modifier.size(200.dp),
            contentScale = ContentScale.Fit,
        )
        return
    }
    SubcomposeAsyncImage(
        model = remoteUrl,
        contentDescription = "赞赏码",
        modifier = Modifier.size(200.dp),
        contentScale = ContentScale.Fit,
        error = {
            Image(
                painter = painterResource(R.drawable.donate_qr),
                contentDescription = "赞赏码",
                modifier = Modifier.size(200.dp),
                contentScale = ContentScale.Fit,
            )
        },
    )
}

/**
 * 名单行：左字母头像 → 名字 + 留言 → 右金额 + 日期（两列各自顶对齐，参考反馈名单版式）。
 * 留言 / 日期缺省时相应行不占位；名字与留言各限一行省略，防长昵称破版。
 */
@Composable
private fun SupporterRow(record: DonationRecord) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        SupporterAvatar(record.name)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                record.name,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            if (!record.note.isNullOrBlank()) {
                Text(
                    record.note,
                    style = MaterialTheme.typography.bodySmall,
                    color = TextSecondary,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            // formatMoney 按产品决策不带货币符号，名单这里按参考版式补「¥」
            Text(
                "¥" + formatMoney(record.amountCents),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.SemiBold,
                color = MiuixPrimary,
            )
            if (!record.date.isNullOrBlank()) {
                Text(record.date, style = MaterialTheme.typography.bodySmall, color = TextSecondary)
            }
        }
    }
}

/** 名单头像：名字首字符字母头像（主色 10% 底 + 主色字）；匿名条目走中性灰，与实名档区分 */
@Composable
private fun SupporterAvatar(name: String) {
    val anonymous = name.startsWith("匿名")
    val background = if (anonymous) {
        MaterialTheme.colorScheme.onSurface.copy(alpha = 0.08f)
    } else {
        MiuixPrimary.copy(alpha = 0.10f)
    }
    Box(
        modifier = Modifier
            .size(44.dp)
            .clip(CircleShape)
            .background(background),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            name.take(1),
            fontSize = 18.sp,
            fontWeight = FontWeight.Medium,
            color = if (anonymous) TextSecondary else MiuixPrimary,
        )
    }
}

@Composable
private fun EmptyHint(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodySmall,
        color = TextSecondary,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 20.dp, vertical = 18.dp),
    )
}
