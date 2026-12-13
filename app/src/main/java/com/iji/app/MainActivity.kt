package com.iji.app

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import androidx.lifecycle.ViewModelProvider
import androidx.lifecycle.lifecycleScope
import androidx.compose.runtime.CompositionLocalProvider
import androidx.navigationevent.compose.LocalNavigationEventDispatcherOwner
import androidx.navigationevent.compose.rememberNavigationEventDispatcherOwner
import com.iji.app.accessibility.AutoBookkeepingPrefs
import com.iji.app.accessibility.CapturePreferences
import com.iji.app.accessibility.PaymentAccessibilityStatus
import com.iji.app.ai.TempImages
import com.iji.app.budget.NotificationHelper
import com.iji.app.ui.IjiApp
import com.iji.app.ui.NavIntentHolder
import com.iji.app.ui.Routes
import com.iji.app.ui.SharedReceiptHolder
import com.iji.app.ui.theme.IjiTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * 必须保持继承 [ComponentActivity]，**不要**改成 `FragmentActivity` / `AppCompatActivity`：
 *
 * ① 应用锁的指纹认证已改用**平台** `android.hardware.biometrics.BiometricPrompt`
 *    （只需要 Activity 作 Context），不再要求 FragmentActivity；
 * ② 若继承 FragmentActivity，会被 `androidx.biometric:biometric:1.1.0` 带入的
 *    `androidx.fragment:fragment:1.2.5` 拦截 `startActivityForResult`，对 activity 1.9.3
 *    生成的 requestCode 抛 `IllegalArgumentException: Can only use lower 16 bits for requestCode`
 *    —— 选图片/选文件等一切 `rememberLauncherForActivityResult` 调用点全部崩溃（2026-10-02 实测）。
 */
class MainActivity : ComponentActivity() {

    override fun onNewIntent(intent: android.content.Intent) {
        super.onNewIntent(intent)
        // App 已在前台时通知点击走这里（singleTask，Activity 不重建），把路由转给 Compose 侧导航
        NavIntentHolder.post(intent.getStringExtra(NotificationHelper.EXTRA_NAV_ROUTE))
        NotificationHelper.dismissReminderIfActioned(this, intent)
        handleOpenAddBill(intent)
        handleSharedImage(intent)
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        // 提前创建 Activity 级共享 ViewModel：它持有首屏 Room 订阅。若等到 Compose
        // 首帧才创建，查询会排在窗口创建 / JIT / 首帧组合之后，账单白等近一秒。
        // owner 与 sharedMainViewModel() 一致，取到的是同一个实例。
        ViewModelProvider(this).get(MainViewModel::class.java)
        // 冷启动即由通知唤起：把通知携带的目标路由交给 Compose 侧导航
        NavIntentHolder.post(intent.getStringExtra(NotificationHelper.EXTRA_NAV_ROUTE))
        NotificationHelper.dismissReminderIfActioned(this, intent)
        handleOpenAddBill(intent)
        handleSharedImage(intent)
        // 上次没走完的分享截图（进程被杀 / 用户没进智能识别页）：缓存里的账单图不留过夜
        lifecycleScope.launch(Dispatchers.IO) {
            TempImages.sweep(cacheDir, prefix = "shared_receipt_")
        }
        enableEdgeToEdge()
        // 刘海屏 / 挖孔屏：允许内容绘制到短边 cutout 区域，否则顶部会留出一条黑边。
        // 「避开挖孔」由 Compose 侧用 displayCutout inset 处理（见 IjiTopBar 的安全区计算）。
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            val lp = window.attributes
            lp.layoutInDisplayCutoutMode =
                WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
            window.attributes = lp
        }
        // 初始化主题状态（统一走 SettingsRepository / DataStore，保留既有值）
        com.iji.app.ui.theme.ThemeState.themeMode =
            com.iji.app.data.repository.SettingsRepository.getString(this, "theme_mode", "system")
        // 全局开关颜色（偏好设置「开关颜色」）：主题根的 LocalSwitchAccent 首帧就要用，
        // 与主题模式同处冷启动载入
        com.iji.app.ui.theme.SwitchAccentState.init(this)
        // 个人资料（头像 / 昵称）也要冷启动即读：顶栏「我的」入口在首页直接显示头像，
        // 不能等用户进过「我的」页（MineScreen 才 ensureInit）才生效
        com.iji.app.ui.mine.ProfileState.ensureInit(this)
        // 无障碍被系统关掉后给一次明确交代；读偏好放 IO，避免主线程 runBlocking 首次加载 DataStore
        lifecycleScope.launch(Dispatchers.IO) {
            val needAlert = AutoBookkeepingPrefs.a11yAlertEnabled(this@MainActivity) &&
                AutoBookkeepingPrefs.masterEnabled(this@MainActivity) &&
                CapturePreferences.workflow(this@MainActivity) == CapturePreferences.WORKFLOW_AUTO &&
                !PaymentAccessibilityStatus.isEnabled(this@MainActivity)
            if (needAlert) {
                withContext(Dispatchers.Main) {
                    android.widget.Toast.makeText(
                        this@MainActivity,
                        "无障碍服务已关闭，自动记账已暂停；可在「权限与运行保障」里恢复",
                        android.widget.Toast.LENGTH_LONG,
                    ).show()
                }
            }
        }

        setContent {
            // Miuix 弹层（OverlayDialog / OverlayBottomSheet）内部 NavigationBackHandler 需要
            // LocalNavigationEventDispatcherOwner，缺失时弹层显示即崩溃；此处在根创建 root owner。
            //
            // 注意：这个 root dispatcher 是**孤立**的（parent = null，也未挂 NavigationEventInput），
            // 它收不到任何系统返回事件，只用于满足 Miuix 内部的非空校验。activity 1.9.3 不提供
            // NavigationEventDispatcherOwner 集成（activity 1.12+ 才有），不要指望给它挂 input 接
            // 系统事件——那会与 OnBackPressedDispatcher 的系统回调形成双重注册竞争。
            // 真正的返回（含预测性返回跟手）走 OnBackPressedDispatcher 统一管线，
            // 见 GlassDialog 的 PredictiveBackHandler。
            val navigationEventOwner = rememberNavigationEventDispatcherOwner(parent = null)
            CompositionLocalProvider(LocalNavigationEventDispatcherOwner provides navigationEventOwner) {
                IjiTheme {
                    val view = LocalView.current
                    // 必须跟随 App 内选择的主题（ThemeState），不能只看系统深色：
                    // 系统浅色 + App 手动深色时，状态栏图标会留在深色底上不可见。
                    val isDark = com.iji.app.ui.util.isAppDarkTheme()

                    SideEffect {
                        val window = (view.context as android.app.Activity).window
                        // 沉浸式：状态栏保持透明（enableEdgeToEdge 已设），让顶栏的 AGSL 模糊
                        // 延伸到状态栏区域。这里若刷成 surface 实色，顶部会出现一条与页面割裂的色块。
                        window.statusBarColor = android.graphics.Color.TRANSPARENT
                        // 底部手势小白条同样透明，让内容延伸到它后面（主页玻璃胶囊直接覆盖手势条），
                        // 与 API 35+ 系统强制的 edge-to-edge 行为对齐；API 35+ 忽略此赋值，仅 30–34 生效。
                        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.BAKLAVA) {
                            window.navigationBarColor = android.graphics.Color.TRANSPARENT
                        }
                        WindowCompat.getInsetsController(window, view).isAppearanceLightStatusBars = !isDark
                        WindowCompat.getInsetsController(window, view).isAppearanceLightNavigationBars = !isDark
                    }

                    Surface(
                        modifier = Modifier.fillMaxSize(),
                        // 根 Surface 与各页统一走 MaterialTheme 背景（AppBackground*），
                        // 不用 Miuix 默认底：玻璃模糊/转场露底时不再透出 Miuix 的出厂灰
                        color = MaterialTheme.colorScheme.background,
                    ) {
                        IjiApp()
                    }
                }
            }
        }
    }

    /**
     * 处理「自动记账」通知动作唤起的记账面板。
     *
     * 优先取内存中的 [PendingBillHolder]（进程存活时 Receiver 已写入）；
     * 进程被杀后 Receiver 只来得及落盘，这里再从 [PaymentBillStore] 取一次并消费。
     */
    private fun handleOpenAddBill(intent: android.content.Intent) {
        if (!intent.getBooleanExtra(EXTRA_OPEN_ADD_BILL, false)) return
        if (com.iji.app.ui.PendingBillHolder.pending.value == null) {
            com.iji.app.accessibility.PaymentBillStore.consume(this)?.let {
                com.iji.app.ui.PendingBillHolder.post(it)
            }
        }
    }

    /** 系统分享图片：复制到自己 cache 后把路径交给「智能识别」页，识别完仍要用户确认 */
    private fun handleSharedImage(intent: android.content.Intent) {
        if (intent.action != android.content.Intent.ACTION_SEND) return
        val uri = intent.getParcelableExtra<android.net.Uri>(
            android.content.Intent.EXTRA_STREAM,
        ) ?: return
        lifecycleScope.launch {
            val path = withContext(Dispatchers.IO) {
                runCatching {
                    val file = java.io.File(cacheDir, "shared_receipt_${System.currentTimeMillis()}.jpg")
                    contentResolver.openInputStream(uri)?.use { input ->
                        file.outputStream().use { output -> input.copyTo(output) }
                    } ?: return@runCatching null
                    file.absolutePath
                }.getOrNull()
            }
            if (path != null) {
                NavIntentHolder.post(Routes.SMART_CAPTURE)
                SharedReceiptHolder.post(path)
            }
        }
    }

    companion object {
        /** 「自动记账」通知动作：拉起 App 并打开记账面板 */
        const val EXTRA_OPEN_ADD_BILL = "open_add_bill"
    }
}
