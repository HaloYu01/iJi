package com.iji.app.ui.theme

import androidx.compose.ui.graphics.Color

// Miuix 风格主色
val MiuixPrimary = Color(0xFF2177E8)
val MiuixPrimaryDark = Color(0xFF4A90E2)

// 首页概览卡专用蓝：整块大卡底色，比 MiuixPrimary 降饱和（H≈214° 不变，S 81%→55%，亮度持平），
// 白字对比度不变、观感不刺眼；按钮 / 开关等小面积控件主色仍走 MiuixPrimary
val SummaryCardBlueSoft = Color(0xFF417CC8)

// 悬浮玻璃按钮的淡红染色：页面级危险操作（如隐私政策「撤回同意」）、白色文字仍可读
val FloatingBarLightRed = Color(0xFFF28B82)

// Apple 风格功能色：绿/红/橙是全局强调语义（收入/支出/警告）保持饱和度；
// 紫/靛只做「我的」页分组图标点缀，降饱和避免小图标群争抢视觉
val AppleGreen = Color(0xFF34C759)
val AppleRed = Color(0xFFFF3B30)
// 支出金额专用红：比 AppleRed 降饱和降亮度（H≈5°，S 100%→68%），大面积金额列表不刺眼；
// 危险操作（删除 / 报错）仍走 AppleRed，保持警示强度
val ExpenseRedSoft = Color(0xFFE25B51)
val AppleOrange = Color(0xFFFF9500)
val ApplePurple = Color(0xFFA76AC6)
val AppleIndigo = Color(0xFF6867C5)

// Apple 风格文字色
val AppleLabel = Color(0xFF1D1D1F)
val AppleSecondaryLabel = Color(0xFF8E8E93)
val AppleTertiaryLabel = Color(0xFFAEAEB2)

// Apple 风格分隔线
val AppleSeparator = Color(0xFFE5E5EA)

// ── 统一背景色系（集中定义，供 MaterialTheme / Miuix 共用，保证各页背景协调一致）──
// 说明：浅色用"近白 + 微冷灰"，深色去掉纯黑（改为低亮度深灰），整体更柔和、与 Miuix 风格统一。
val AppBackgroundLight = Color(0xFFF5F6F8)
val AppSurfaceLight = Color(0xFFFFFFFF)
val AppSurfaceVariantLight = Color(0xFFF0F1F4)

val AppBackgroundDark = Color(0xFF0E0F12)
val AppSurfaceDark = Color(0xFF1C1C1E)
val AppSurfaceVariantDark = Color(0xFF2C2C2E)

// 兼容旧代码
val IjiRed = MiuixPrimary
val IjiRedDark = MiuixPrimaryDark
// 消费金额统一红色 / 收入统一绿色（全局约定）：金额展示处一律用这两个语义色，
// 不要直接写 MiuixPrimary / onSurface，避免再出现「支出是蓝色」的不一致
// 支出走降饱和的 ExpenseRedSoft（用户反馈纯 AppleRed 太艳），收入维持 AppleGreen
val ExpenseAmount = ExpenseRedSoft
val IncomeGreen = AppleGreen
// 优惠徽标的金黄：比 AppleOrange 更黄一档，底纹透明度与 IncomeGreen 徽标对齐（视觉同权重）
val DiscountGold = Color(0xFFE6A700)
val TextSecondary = AppleSecondaryLabel
// 表单填充底色独立成对：浅色 #F2F2F7 保持基线，深色须比弹窗底亮一档（取色统一走 ijiFormFillColor()）
val FormFillLight = Color(0xFFF2F2F7)
val FormFillDark = Color(0xFF434343)
