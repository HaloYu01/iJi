package com.iji.app.accessibility

import android.content.Context
import com.iji.app.data.repository.SettingsRepository

/**
 * 自动记账偏好（对照 AutoAccounting「记账设置」里能真实落地的那几项）。
 *
 * 只放**有落点**的设置：
 * - 账本：识屏悬浮窗与通知确认落到哪本账（空 = 跟随当前账本）；
 * - 备注格式：通知草稿的备注模板，支持 `{商户}` / `{来源}`；
 * - 去重窗口：同一条通知重复推送时，多久内视为同一笔。
 *
 * 手续费、债务、自动创建分类、资产映射等在 iji 没有对应数据模型，不做假开关。
 */
object AutoBookkeepingPrefs {

    const val KEY_LEDGER = "auto_bookkeeping_ledger"
    /** 全自动 / 半自动各记一本；旧键只作为升级初值 */
    private const val KEY_LEDGER_AUTO = "auto_bookkeeping_ledger_auto"
    private const val KEY_LEDGER_SEMI = "auto_bookkeeping_ledger_semi"
    /** 通知记账自己的账本：与全自动/半自动的键分开，留空则跟随当前账本 */
    private const val KEY_LEDGER_NOTIFY = "auto_bookkeeping_ledger_notify"
    const val KEY_NOTE_TEMPLATE = "auto_bookkeeping_note_template"
    const val KEY_DEDUP_SECONDS = "auto_bookkeeping_dedup_seconds"
    /** 通知记账独立开关：只关「读支付通知」，节点识别与识屏不受影响 */
    const val KEY_NOTIFY_ENABLED = "auto_notify_enabled"
    /**
     * 应用内逻辑总闸：关掉后识屏、自动识别与通知记账全部停止，系统授权保持不变。
     * 识屏的拦截在 `ScreenCaptureFlow`，磁贴 / 音量键 / 应用内按钮走同一个闸。
     */
    const val KEY_MASTER_ENABLED = "auto_bookkeeping_enabled"
    /** 无障碍被系统关掉后，启动应用时提醒一次（默认开，可关） */
    const val KEY_A11Y_ALERT = "auto_bookkeeping_a11y_alert"

    fun a11yAlertEnabled(context: Context): Boolean =
        SettingsRepository.getBoolean(context, KEY_A11Y_ALERT, true)

    fun setA11yAlertEnabled(context: Context, enabled: Boolean) {
        SettingsRepository.setBoolean(context, KEY_A11Y_ALERT, enabled)
    }

    /**
     * HyperOS 省电策略「无限制」的人工确认：PowerKeeper 的档位没有公开读取接口，
     * 只能用户跳转设置后手工确认（对齐 momi 的做法），不是系统权限的真实检测结果。
     */
    const val KEY_MIUI_POWER_CONFIRMED = "auto_bookkeeping_miui_power_confirmed"

    fun miuiPowerConfirmed(context: Context): Boolean =
        SettingsRepository.getBoolean(context, KEY_MIUI_POWER_CONFIRMED, false)

    fun setMiuiPowerConfirmed(context: Context, confirmed: Boolean) {
        SettingsRepository.setBoolean(context, KEY_MIUI_POWER_CONFIRMED, confirmed)
    }

    const val DEFAULT_NOTE_TEMPLATE = "{商户}"
    const val DEFAULT_DEDUP_SECONDS = 60

    /** 默认保持开：升级用户（含从没动过开关的老用户）开关不动；全新安装的默认关由 [applyInstallDefault] 写入 */
    fun masterEnabled(context: Context): Boolean =
        SettingsRepository.getBoolean(context, KEY_MASTER_ENABLED, true)

    fun setMasterEnabled(context: Context, enabled: Boolean) {
        SettingsRepository.setBoolean(context, KEY_MASTER_ENABLED, enabled)
    }

    /** 首装默认关的标记：写过后每次启动直接跳过，不再碰总闸 */
    private const val KEY_INSTALL_DEFAULT_DONE = "auto_master_install_default_done"

    /**
     * 全新安装（firstInstallTime == lastUpdateTime）的首次启动把总闸写为关；
     * 升级安装则完全不动——键不存在的老用户继续按旧默认「开」运行。
     * 必须在守护自检（AutoKeepAlive.onAppStart）之前调用。
     */
    fun applyInstallDefault(context: Context) {
        if (SettingsRepository.getBoolean(context, KEY_INSTALL_DEFAULT_DONE, false)) return
        SettingsRepository.setBoolean(context, KEY_INSTALL_DEFAULT_DONE, true)
        val pkg = runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0)
        }.getOrNull() ?: return
        if (pkg.firstInstallTime != pkg.lastUpdateTime) return
        setMasterEnabled(context, false)
    }

    /** 默认开：升级用户的行为不变，想静音时自己关 */
    fun notifyEnabled(context: Context): Boolean =
        SettingsRepository.getBoolean(context, KEY_NOTIFY_ENABLED, true)

    fun setNotifyEnabled(context: Context, enabled: Boolean) {
        SettingsRepository.setBoolean(context, KEY_NOTIFY_ENABLED, enabled)
    }

    /** 可选窗口（秒）：0 = 关闭合并；太短会重复入账，太长会把两笔真实同额消费合并 */
    val DEDUP_OPTIONS = listOf(0, 30, 60, 120, 300)

    fun ledger(context: Context): String =
        SettingsRepository.getString(context, KEY_LEDGER, "")

    /** 按 workflow 读账本：全自动与半自动各存一份，未单独设置过则继承旧全局值 */
    fun ledger(context: Context, auto: Boolean): String = SettingsRepository.getString(
        context,
        if (auto) KEY_LEDGER_AUTO else KEY_LEDGER_SEMI,
        ledger(context),
    )

    fun setLedger(context: Context, auto: Boolean, name: String) {
        SettingsRepository.setString(
            context,
            if (auto) KEY_LEDGER_AUTO else KEY_LEDGER_SEMI,
            name.trim(),
        )
    }

    fun setLedger(context: Context, name: String) {
        SettingsRepository.setString(context, KEY_LEDGER, name.trim())
    }

    /** 通知记账的账本；未设置过时继承旧全局值，再为空则跟随当前账本 */
    fun notifyLedger(context: Context): String =
        SettingsRepository.getString(context, KEY_LEDGER_NOTIFY, ledger(context))

    fun setNotifyLedger(context: Context, name: String) {
        SettingsRepository.setString(context, KEY_LEDGER_NOTIFY, name.trim())
    }

    fun noteTemplate(context: Context): String =
        SettingsRepository.getString(context, KEY_NOTE_TEMPLATE, DEFAULT_NOTE_TEMPLATE)

    fun setNoteTemplate(context: Context, template: String) {
        SettingsRepository.setString(context, KEY_NOTE_TEMPLATE, template.trim())
    }

    fun dedupSeconds(context: Context): Int =
        SettingsRepository.getInt(context, KEY_DEDUP_SECONDS, DEFAULT_DEDUP_SECONDS)

    fun setDedupSeconds(context: Context, seconds: Int) {
        SettingsRepository.setInt(context, KEY_DEDUP_SECONDS, seconds)
    }

    /** 设置里选了账本就用它，否则跟随用户当前账本 */
    fun effectiveLedger(setting: String, current: String): String =
        setting.ifBlank { current }

    /**
     * 按模板生成备注。
     *
     * 未知占位符原样保留（用户写错时能看出是模板没生效，而不是被静默吞掉）；
     * 模板为空或结果为空时回退商户名，避免账单没有备注。
     */
    fun buildNote(template: String, merchant: String, source: String): String =
        template
            .replace("{商户}", merchant)
            .replace("{来源}", source)
            .trim()
            .ifBlank { merchant }

    /** 0 表示关闭合并；其余限制在 10–600 秒，避免极端值把真实的两笔同额消费吞掉 */
    fun dedupWindowMs(seconds: Int): Long =
        if (seconds <= 0) 0L else seconds.coerceIn(10, 600) * 1000L

    // ── 重复识别策略（全自动）────────────────────────────────────────────
    // 三档与钱迹一致：拦掉 / 照常确认但标注 / 不检测。
    // 默认「标注」：宁可让用户多点一下，也不误杀同一天两笔同额消费。

    const val KEY_DUP_POLICY = "auto_bill_dup_policy"
    const val DUP_CONFIRM = "confirm"
    const val DUP_BLOCK = "block"
    const val DUP_OFF = "off"

    val DUP_POLICY_VALUES = listOf(DUP_CONFIRM, DUP_BLOCK, DUP_OFF)

    fun dupPolicy(context: Context): String =
        SettingsRepository.getString(context, KEY_DUP_POLICY, DUP_CONFIRM)

    fun setDupPolicy(context: Context, policy: String) {
        SettingsRepository.setString(context, KEY_DUP_POLICY, policy)
    }

    fun dupPolicyLabel(policy: String): String = when (policy) {
        DUP_BLOCK -> "直接拦掉"
        DUP_OFF -> "不检测"
        else -> "确认时标注"
    }
}
