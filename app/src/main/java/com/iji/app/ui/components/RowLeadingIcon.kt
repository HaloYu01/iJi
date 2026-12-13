package com.iji.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.capsule.ContinuousRoundedRectangle
import com.iji.app.ui.theme.IjiIconSize
import com.iji.app.ui.theme.Radius

/**
 * 设置行左图标（Nexio 定稿：实心色块 + 白图标）。
 *
 * accent 是分组语义色，按分组复用，具体分配由调用方维护；外层勿再补间距（end padding 自带）。
 */
@Composable
fun RowLeadingIcon(
    icon: ImageVector,
    accent: Color,
    modifier: Modifier = Modifier,
    boxSize: Dp = IjiIconSize.BadgeBox,
) {
    Box(
        modifier = modifier
            // 图标与标题 16dp，对齐 Nexio SettingsEntryRow
            .padding(end = 16.dp)
            .size(boxSize)
            .background(
                // 连续曲率对齐 Nexio：小块 chip 上普通圆弧的"掐尖"最明显
                color = accent,
                shape = ContinuousRoundedRectangle(Radius.sm),
            ),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = Color.White,
            modifier = Modifier.size(boxSize * 0.714f),
        )
    }
}
