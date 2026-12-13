package com.iji.app.ui.components

import androidx.compose.material3.LocalTextStyle
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineHeightStyle
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * 圆底单字徽标（账户 / 分类 / 应用图标的兜底）共用的文字样式。
 *
 * 继承的 LocalTextStyle 行高（bodyMedium 20sp）远大于徽标字号，多出的行高大头分在字上方，
 * 按行框居中会把字压到圆底下方；去掉 fontPadding、裁掉行高富余后行框贴合字形，Box 居中即视觉居中。
 * 字距归零：带 letterSpacing 的样式会在末字后留白，把单字推离圆心。
 */
@Composable
fun glyphBadgeStyle(): TextStyle = LocalTextStyle.current.copy(
    lineHeight = TextUnit.Unspecified,
    letterSpacing = 0.sp,
    platformStyle = PlatformTextStyle(includeFontPadding = false),
    lineHeightStyle = LineHeightStyle(LineHeightStyle.Alignment.Center, LineHeightStyle.Trim.Both),
)
