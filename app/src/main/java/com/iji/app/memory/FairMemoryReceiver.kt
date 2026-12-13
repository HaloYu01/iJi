package com.iji.app.memory

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.HandlerThread
import android.os.IBinder
import android.os.Parcel
import com.iji.app.diag.AppDiag
import com.iji.app.ui.components.clearMemoryCaches

/**
 * 公平运行内存机制（金标联盟 2026：vivo / 小米 / OPPO / 荣耀共建，Android 17 特性）适配。
 *
 * 应用「高优先级进程集合」的 PSS 或 Java 堆触达预警线 → 系统发 TRIM 广播要求释放内存；
 * 触达查杀线 → 先发 KILL 广播，应用 3 秒内经广播里的 IBinder 回执，之后系统才杀进程。
 *
 * 防御边界：两个 action 无权限保护（任何应用都能伪造发送），这里只做低风险动作——
 * 清可重建缓存、记诊断日志、回执，不执行敏感操作。iji 状态全部即时落盘
 * （DataStore / Room / SharedPreferences），KILL 时没有积压现场可备份，回执即职责全部。
 *
 * 两个 action 不是系统广播，manifest 静态注册收不到，只能运行时注册 RECEIVER_EXPORTED；
 * 厂商未推送机制时广播永不抵达，注册零成本。
 */
object FairMemoryReceiver {

    private const val ACTION_TRIM = "itgsa.intent.action.TRIM"
    private const val ACTION_KILL = "itgsa.intent.action.KILL"

    // vivo 适配文档的回执协议：FIRST_CALL_TRANSACTION 号位，FLAG_ONEWAY 单向
    private const val TRANSACTION_EXCEPTION_REPLY = IBinder.FIRST_CALL_TRANSACTION

    @Volatile
    private var registered = false

    private var thread: HandlerThread? = null

    private val receiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            handle(intent ?: return)
        }
    }

    /** 由 IjiApplication.onCreate 调用；幂等 */
    fun register(context: Context) {
        if (registered) return
        synchronized(this) {
            if (registered) return
            val app = context.applicationContext
            val t = HandlerThread("fair-memory").also { it.start() }
            thread = t
            val handler = Handler(t.looper)
            val filter = IntentFilter(ACTION_TRIM).apply { addAction(ACTION_KILL) }
            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                app.registerReceiver(receiver, filter, null, handler, Context.RECEIVER_EXPORTED)
            } else {
                app.registerReceiver(receiver, filter, null, handler)
            }
            registered = true
        }
    }

    private fun handle(intent: Intent) {
        val common = intent.getBundleExtra("common")
        val extra = intent.getBundleExtra("extra")
        val notifyType = common?.getInt("notifyType") ?: 0
        val notifyId = common?.getInt("notifyId") ?: 0
        val isKill = intent.action == ACTION_KILL
        // 文档表格与示例代码对堆字段名口径不一（heapSize / heapAlloc），两个都试
        val heapAlloc = extra?.getInt("heapAlloc") ?: 0
        val heap = if (heapAlloc > 0) heapAlloc else extra?.getInt("heapSize") ?: 0
        AppDiag.log(
            "公平运行内存${if (isKill) "KILL" else "TRIM"} type=$notifyType id=$notifyId " +
                "reason=${common?.getString("reason")} " +
                "pss=${extra?.getInt("pss")}/${extra?.getInt("pssLimit")}KB " +
                "heap=$heap/${extra?.getInt("heapCapacity")}KB",
        )
        if (!isKill) clearMemoryCaches()
        common?.getBinder("callback")?.let { reply(it, notifyType, notifyId) }
    }

    /** 系统超时 3s。不缓存 remote、不挂 DeathRecipient：每次广播即收即回，无复用 */
    private fun reply(remote: IBinder, notifyType: Int, notifyId: Int) {
        runCatching {
            val data = Parcel.obtain()
            val resp = Parcel.obtain()
            try {
                data.writeInt(notifyType)
                data.writeInt(notifyId)
                data.writeInt(0) // result=0：已处理
                data.writeBundle(Bundle().apply { putString("reply", "iji 已处理") })
                remote.transact(TRANSACTION_EXCEPTION_REPLY, data, resp, IBinder.FLAG_ONEWAY)
                resp.readException()
            } finally {
                data.recycle()
                resp.recycle()
            }
        }.onFailure { AppDiag.log("公平运行内存回执失败: ${it.message}") }
    }
}
