package com.iji.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.sp

/**
 * 跟随系统字体（Android/HyperOS 上即 MiSans），项目不内置字体文件。
 *
 * 字号对齐 Nexio 九档阶梯（32/24/20/18/17/16/14/13/11 sp，源自 NexioSchedule 的
 * Miuix TextStyles）：M3 默认 slot 有几个落在档外（displaySmall 36 / headlineMedium 28 /
 * titleLarge 22 / bodySmall·labelMedium 12），在此统一映射到最近档位，让 M3 typography
 * 引用与 Miuix textStyles 引用共用同一套阶梯。行高与字重不写（TextStyle 默认），
 * 与 Nexio「TextStyle(fontSize)」的约定一致；需要收紧行高的段落自行给 lineHeight。
 */
private fun nexioSlot(size: Int) = TextStyle(fontSize = size.sp)

val Typography = Typography(
    displayLarge = nexioSlot(32),
    displayMedium = nexioSlot(32),
    displaySmall = nexioSlot(32),
    headlineLarge = nexioSlot(32),
    headlineMedium = nexioSlot(24),
    headlineSmall = nexioSlot(24),
    titleLarge = nexioSlot(20),
    titleMedium = nexioSlot(16),
    titleSmall = nexioSlot(14),
    bodyLarge = nexioSlot(16),
    bodyMedium = nexioSlot(14),
    bodySmall = nexioSlot(13),
    labelLarge = nexioSlot(14),
    labelMedium = nexioSlot(13),
    labelSmall = nexioSlot(11),
)
