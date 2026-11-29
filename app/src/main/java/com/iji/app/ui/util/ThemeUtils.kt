package com.iji.app.ui.util

import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import com.iji.app.ui.theme.FormFillDark
import com.iji.app.ui.theme.FormFillLight
import com.iji.app.ui.theme.ThemeState

/**
 * 判断当前是否为深色主题。
 *
 * 与 i 记全局主题状态（ThemeState.themeMode）联动：
 * - "dark"  → 强制深色
 * - "light" → 强制浅色
 * - "system"/其他 → 跟随系统
 */
@Composable
fun isAppDarkTheme(): Boolean = when (ThemeState.themeMode) {
    "dark" -> true
    "light" -> false
    else -> isSystemInDarkTheme()
}
/** 表单填充控件的取色入口：统一收口深浅判定，避免各页面自行判断导致取值漂移。 */
@Composable
fun ijiFormFillColor(): Color = if (isAppDarkTheme()) FormFillDark else FormFillLight
