package com.iji.app.accessibility

/**
 * 「同时按住两个音量键」的组合检测状态机，纯 Kotlin 无 Android 依赖，可直跑 JVM 单测。
 *
 * 手感与原独立音量键服务对齐：
 * - 触发前按键全部放行（音量条照常出现、音量照常变化）；
 * - 双键同时按住满 [holdMs] 判定可触发，由服务的定时器调 [consumeIfDue] 确认并触发，
 *   不依赖按键重复事件的节奏；
 * - 触发后到双手都松开前的事件全部消费，避免残余按动继续改音量；
 * - 任一键先松开即取消未触发的组合；触发过的组合必须双手松开才能再次组成。
 */
class VolumeKeyComboTracker(private val holdMs: Long) {

    /** 事件处理结论：PASS = 放行给系统；CONSUME = 本服务吃掉 */
    enum class Decision { PASS, CONSUME }

    /** 与 KeyEvent.ACTION_DOWN / ACTION_UP / ACTION_CANCEL 数值一致 */
    private companion object {
        const val ACTION_DOWN = 0
        const val ACTION_UP = 1
        const val ACTION_CANCEL = 2
        const val CODE_VOLUME_UP = 24
        const val CODE_VOLUME_DOWN = 25
    }

    private var upDown = false
    private var downDown = false
    private var triggered = false

    /** 进行中组合的起始时刻；0 = 当前没有组合（供服务据此安排定时触发） */
    var comboStartAt: Long = 0L
        private set

    fun onKey(action: Int, code: Int, now: Long): Decision {
        if (action == ACTION_CANCEL) {
            reset()
            return Decision.PASS
        }
        when (action) {
            ACTION_DOWN -> when (code) {
                CODE_VOLUME_UP -> if (!upDown) {
                    upDown = true
                    if (downDown && comboStartAt == 0L) comboStartAt = now
                }
                CODE_VOLUME_DOWN -> if (!downDown) {
                    downDown = true
                    if (upDown && comboStartAt == 0L) comboStartAt = now
                }
            }
            ACTION_UP -> when (code) {
                CODE_VOLUME_UP -> {
                    upDown = false
                    comboStartAt = 0L
                }
                CODE_VOLUME_DOWN -> {
                    downDown = false
                    comboStartAt = 0L
                }
            }
        }
        if (triggered) {
            // 触发后的手势：整段消费到双手都松开为止
            if (!upDown && !downDown) reset()
            return Decision.CONSUME
        }
        return Decision.PASS
    }

    /** 定时器到点：组合仍是当初那一段、双手还在按住且未触发过时，标记触发并返回 true */
    fun consumeIfDue(startToken: Long, now: Long): Boolean {
        if (comboStartAt != startToken || triggered) return false
        if (!upDown || !downDown) return false
        if (now - comboStartAt < holdMs) return false
        triggered = true
        return true
    }

    private fun reset() {
        upDown = false
        downDown = false
        triggered = false
        comboStartAt = 0L
    }
}
