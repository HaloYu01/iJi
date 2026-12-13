package com.iji.app.ui

import android.app.Activity
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Easing
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.scaleIn
import androidx.compose.animation.scaleOut
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.ScrollState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.ime
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.ArrowForward
import androidx.compose.material.icons.rounded.AutoAwesome
import androidx.compose.material.icons.rounded.ChevronLeft
import androidx.compose.material.icons.rounded.ChevronRight
import androidx.compose.material.icons.rounded.NotificationsActive
import androidx.compose.material.icons.rounded.Palette
import androidx.compose.material.icons.rounded.TaskAlt
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Verified
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.BlurEffect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import com.iji.app.R
import com.iji.app.accessibility.AutoBookkeepingPrefs
import com.iji.app.ai.AiConfig
import com.iji.app.data.db.DbProvider
import com.iji.app.data.repository.BudgetRepository
import com.iji.app.data.repository.SettingsRepository
import com.iji.app.ui.ai.TestOutcome
import com.iji.app.ui.ai.testConnection
import com.iji.app.accessibility.PaymentAccessibilityStatus
import com.iji.app.ui.components.LocalSnackbarController
import com.iji.app.ui.effects.background.GlowBackground
import com.iji.app.ui.effects.background.GlowConfig
import com.iji.app.ui.mine.CheckItem
import com.iji.app.ui.mine.CheckStatus
import com.iji.app.ui.mine.BatteryOptConfirmDialog
import com.iji.app.ui.mine.KEY_BATTERY
import com.iji.app.ui.mine.KEY_NOTIFICATION
import com.iji.app.ui.mine.detectPermissions
import com.iji.app.ui.mine.currentVersionInfo
import com.iji.app.ui.mine.privacyPolicyItems
import com.iji.app.ui.mine.privacyPolicyVersion
import com.iji.app.ui.mine.reconnectAccessibility
import com.iji.app.ui.mine.runPermissionAction
import com.iji.app.ui.components.topbar.LiquidTopBarButton
import com.iji.app.ui.effects.edgelight.edgeLight
import com.iji.app.ui.effects.edgelight.rememberDefaultEdgeLight
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.backdrops.layerBackdrop
import com.kyant.backdrop.backdrops.rememberLayerBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.isRenderEffectSupported
import com.kyant.backdrop.isRuntimeShaderSupported
import com.kyant.capsule.ContinuousRoundedRectangle
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import top.yukonga.miuix.kmp.basic.ButtonDefaults
import top.yukonga.miuix.kmp.icon.MiuixIcons
import top.yukonga.miuix.kmp.icon.basic.Check
import top.yukonga.miuix.kmp.icon.extended.ChevronBackward

private val ButtonShape = CircleShape
private val DialogShape = ContinuousRoundedRectangle(22.dp)
private val DialogButtonShape = ContinuousRoundedRectangle(12.dp)
private val TermsCardShape = ContinuousRoundedRectangle(24.dp)

// 悬浮「继续」胶囊专用阴影：比页面通用 Shadow(0x33000000) 轻一档，贴底玻璃不压出重影
private val ButtonShadow = Color(0x22000000)

// 步骤切换：旧页缩小+模糊+淡出、新页反向淡入（交叉，新页压上层）
// 一镜到底的步间推移：横移 + 缩放 + 模糊三轴联动，新旧页异速形成视差纵深
// （旧页让出幅宽大于新页推进幅宽 = 旧页在远层滑得更快）。方向由 goTo 按 next/page 差记录。
private const val STEP_SWITCH_MS = 380
private const val STEP_PUSH_OLD = 0.30f
private const val STEP_PUSH_NEW = 0.22f
private const val STEP_SCALE_OLD = 0.94f
private const val STEP_SCALE_NEW = 0.965f
private const val STEP_SWITCH_BLUR_DP = 8f

// 收尾退场：内容层缩到 0.8 + 模糊 + 减速淡出；底色层不缩放不淡出、驻留到导航切换
private const val FINISH_MS = 360
private const val FINISH_SHRINK = 0.2f
private const val FINISH_BLUR_DP = 8f

// 开屏页波纹/水波用的二次缓出（Nexio 引导的 QuadOut 节奏）
private val QuadOutEasing = Easing { t -> 1f - (1f - t) * (1f - t) }

// 引导页固定浅色底与配套流光：主色冷蓝的高亮度衍生，光斑在四角缓慢漂移、颜色循环过渡
private val OobeSurface = Color(0xFFEFF6FF)

/** 开屏页应用名与前进钮箭头的深海军蓝（Nexio 欢迎页标题色系） */
private val WelcomeTitleBlue = Color(0xFF2F4EA0)
private val OobeGlowPreset = GlowConfig.Config(
    points = floatArrayOf(0.8f, 0.2f, 1.0f, 0.8f, 0.9f, 1.0f, 0.2f, 0.9f, 1.0f, 0.2f, 0.2f, 1.0f),
    colors1 = floatArrayOf(
        0.91f, 0.95f, 1.0f, 1.0f, 0.83f, 0.91f, 1.0f, 1.0f,
        0.88f, 0.93f, 1.0f, 1.0f, 0.76f, 0.87f, 1.0f, 1.0f,
    ),
    colors2 = floatArrayOf(
        0.75f, 0.86f, 1.0f, 1.0f, 0.88f, 0.94f, 1.0f, 1.0f,
        0.80f, 0.88f, 1.0f, 1.0f, 0.92f, 0.96f, 1.0f, 1.0f,
    ),
    colors3 = floatArrayOf(
        0.86f, 0.92f, 1.0f, 1.0f, 0.70f, 0.82f, 1.0f, 1.0f,
        0.93f, 0.96f, 1.0f, 1.0f, 0.78f, 0.88f, 1.0f, 1.0f,
    ),
    colorInterpPeriod = 6.0f,
    lightOffset = 0.1f,
    saturateOffset = 0.15f,
    pointOffset = 0.2f,
)

/** 向导中的一屏。 */
private enum class WizardPage { Welcome, Terms, Personalize, Accounting, Ai, Permissions, Reminder, Finish }

/** 配置步骤在 [OnboardingSteps] 里的下标；非配置步骤返回 null。 */
private fun WizardPage.stepIndex(): Int? = when (this) {
    WizardPage.Personalize -> 0
    WizardPage.Accounting -> 1
    WizardPage.Ai -> 2
    WizardPage.Permissions -> 3
    WizardPage.Reminder -> 4
    else -> null
}

/** 屏序：首启从开屏进（协议页只在还没同意当前版本政策时出现），重配直接进配置步骤。 */
private fun wizardPages(reconfigure: Boolean, needsTerms: Boolean): List<WizardPage> = buildList {
    if (!reconfigure) {
        add(WizardPage.Welcome)
        if (needsTerms) add(WizardPage.Terms)
    }
    add(WizardPage.Personalize)
    add(WizardPage.Accounting)
    add(WizardPage.Ai)
    add(WizardPage.Permissions)
    add(WizardPage.Reminder)
    add(WizardPage.Finish)
}

/** 完成页的头图元数据：复用步骤页的编排动画。 */
private val FinishMeta = OnboardingStepMeta(
    title = "一切就绪",
    desc = "初始配置完成；这些选择随时可以在「我的」页调整。",
    icon = Icons.Rounded.TaskAlt,
)

/**
 * 每步的「激活页头图」元数据：大标题 + 说明 + 蓝色图标，文案只在头图出现，步骤函数只负责表单。
 */
internal data class OnboardingStepMeta(
    val title: String,
    val desc: String,
    val icon: ImageVector,
    val badge: String? = null,
)

// 配置步骤的 desc 全部留空：说明文字挤占每页高度，会让「每步一屏放下」破功；
// 关键安抚信息（AI 不发网络请求 / 不授权也能记账）已并入对应步骤的表单结构，
// StepHero 只渲染 title（desc 为空时整体不占位）
private val OnboardingSteps: List<OnboardingStepMeta> = listOf(
    OnboardingStepMeta(
        title = "先把它调成顺手的样子",
        desc = "",
        icon = Icons.Rounded.Palette,
    ),
    OnboardingStepMeta(
        title = "记账口径",
        desc = "",
        icon = Icons.Rounded.Tune,
    ),
    OnboardingStepMeta(
        title = "AI 服务",
        desc = "",
        icon = Icons.Rounded.AutoAwesome,
        badge = "可跳过",
    ),
    OnboardingStepMeta(
        title = "运行前提",
        desc = "",
        icon = Icons.Rounded.Verified,
    ),
    OnboardingStepMeta(
        title = "记账提醒",
        desc = "",
        icon = Icons.Rounded.NotificationsActive,
    ),
)

/**
 * 草稿的存档器：去系统设置授权时系统可能重建 Activity（配置变更 / 低内存），
 * 只用 `remember` 会让返回后掉回第一页、之前填的全丢。全部字段都是可存的基本类型，
 * 因此用 listSaver 平铺即可（顺序必须与 restore 严格一致）。
 */
private val OnboardingDraftSaver = listSaver<OnboardingDraft, Any>(
    save = { d ->
        listOf(
            d.theme, d.fontSizeSp, d.nickname, d.avatarUri, d.currencyCode,
            d.monthStartDay, d.weekStartDay, d.is24Hour, d.monthBudgetText,
            d.aiProviderId, d.aiKey, d.aiUrl, d.aiModel, d.aiEnabled,
            d.aiText, d.aiVision, d.aiCategory, d.aiAccount,
            d.reminderOn, d.reminderHour, d.reminderMinute,
        )
    },
    restore = { v ->
        OnboardingDraft(
            theme = v[0] as String,
            fontSizeSp = v[1] as Float,
            nickname = v[2] as String,
            avatarUri = v[3] as String,
            currencyCode = v[4] as String,
            monthStartDay = v[5] as Int,
            weekStartDay = v[6] as Int,
            is24Hour = v[7] as Boolean,
            monthBudgetText = v[8] as String,
            aiProviderId = v[9] as String,
            aiKey = v[10] as String,
            aiUrl = v[11] as String,
            aiModel = v[12] as String,
            aiEnabled = v[13] as Boolean,
            aiText = v[14] as Boolean,
            aiVision = v[15] as Boolean,
            aiCategory = v[16] as Boolean,
            aiAccount = v[17] as Boolean,
            reminderOn = v[18] as Boolean,
            reminderHour = v[19] as Int,
            reminderMinute = v[20] as Int,
        )
    },
)

/**
 * 开局引导（对齐 Nexio OOBE）：开屏 → 协议与声明 → 五步配置 → 完成。
 *
 * - 开屏：流光底 + 应用图标白卡 + 应用名 + 圆形玻璃前进钮（与 Nexio 欢迎页同构）；
 * - 协议页：勾选同意后「继续」即写入隐私同意标记（原独立门禁页已撤销，撤回同意 / 政策版本
 *   升级的用户下次冷启动重新走一遍完整引导）；政策全文在引导层内从右推入就地展开；
 * - 配置步骤：交叉缩放模糊切页、头图编排动画、底部悬浮的蓝色「继续」胶囊；
 * - 收尾：点「开始使用」后内容层缩到 0.8 + 模糊 + 淡出，与 OnboardingApplier 落盘并行；
 * - 重配：跳过开屏与协议页，从「先把它调成顺手的样子」直达，取消不写任何东西。
 *
 * 固定浅色 / 黑字 / 蓝色强调，不跟随主题：主题与字号只在页内预览，
 * 点「开始使用」才写进 ThemeState / FontScaleState，避免选了深色就把引导页染黑。
 */
@Composable
fun OnboardingWizardScreen(
    reconfigure: Boolean,
    /** 「调整头像」子页裁剪完成的一次性回传；非 null 即写进草稿并立即消费 */
    avatarResult: String?,
    /** 草稿已应用回传结果后清空一次性结果，防止下次重组重复应用 */
    onAvatarResultConsumed: () -> Unit,
    /** 相册选图回调：宿主导航进「调整头像」子页缩放裁剪，引导页自己不落盘原图 */
    onPickAvatarImage: (Uri) -> Unit,
    onFinish: () -> Unit,
    onCancel: () -> Unit,
) {
    val context = LocalContext.current
    val view = LocalView.current
    val density = LocalDensity.current
    val snackbar = LocalSnackbarController.current
    val scope = rememberCoroutineScope()
    val lifecycleOwner = LocalLifecycleOwner.current

    var draft by rememberSaveable(stateSaver = OnboardingDraftSaver) {
        mutableStateOf(OnboardingDraft.current(context))
    }

    // 「调整头像」子页裁剪完成回传的结果写进草稿后立即消费（一次性结果）。
    // 结果经 savedStateHandle 传递：向导被 AVATAR_EDIT 盖住期间不在组合里，
    // 回来重组后才收到，所以只能在这里收，不能在导航回调里直接写。
    LaunchedEffect(avatarResult) {
        val uri = avatarResult
        if (!uri.isNullOrBlank()) {
            draft = draft.copy(avatarUri = uri)
            onAvatarResultConsumed()
        }
    }

    // 重配模式回填现有「全分类自然月」总预算（Draft.current 同步读不了 Room，这里异步补）；
    // 用户已输入或首启读到无预算时都不覆盖
    LaunchedEffect(Unit) {
        if (draft.monthBudgetText.isBlank()) {
            val cents = withContext(Dispatchers.IO) {
                runCatching {
                    BudgetRepository(
                        dao = DbProvider.database.budgetDao(),
                        alertDao = DbProvider.database.budgetAlertDao(),
                    ).findTotalMonthlyBudget()?.amountCents
                }.getOrNull()
            } ?: 0L
            if (cents > 0L) draft = draft.copy(monthBudgetText = centsToBudgetText(cents))
        }
    }
    var submitting by remember { mutableStateOf(false) }
    var testing by remember { mutableStateOf(false) }
    var testMessage by remember { mutableStateOf<String?>(null) }
    // 测试结果取向：null=未测试；状态文字与按钮的配色随它切换（Nexio 测试行口径）
    var testOk by remember { mutableStateOf<Boolean?>(null) }
    var permissionItems by remember { mutableStateOf(detectPermissions(context)) }
    var termsAgreed by rememberSaveable { mutableStateOf(false) }
    var showBatteryConfirm by remember { mutableStateOf(false) }
    var pendingBatteryConfirm by remember { mutableStateOf(false) }

    // 浅色页必须配深色状态栏图标；离开时恢复进入前的值，不影响其它页面
    DisposableEffect(Unit) {
        val window = (view.context as? Activity)?.window
        val controller = window?.let { WindowCompat.getInsetsController(it, view) }
        val previous = controller?.isAppearanceLightStatusBars
        controller?.isAppearanceLightStatusBars = true
        onDispose {
            if (previous != null) controller.isAppearanceLightStatusBars = previous
        }
    }

    // 从系统设置返回时自动重查就绪度（与权限与运行保障页的 ON_RESUME 口径一致）
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                permissionItems = detectPermissions(context)
                // 确认弹窗等从系统授权框回来再弹：跳转是异步的，立即弹会跟系统框叠在一起
                if (pendingBatteryConfirm) {
                    pendingBatteryConfirm = false
                    showBatteryConfirm = true
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    // 头像与「我的」页同一条链路：Photo Picker 先拿到原图 → 宿主导航进「调整头像」
    // 子页缩放 / 拖动 / 确定 → 裁好的 512 圆形图作为一次性结果带回草稿。
    val avatarLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.PickVisualMedia(),
    ) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        onPickAvatarImage(uri)
    }

    val notificationReady = permissionItems
        .firstOrNull { it.key == KEY_NOTIFICATION }?.status == CheckStatus.OK

    // 权限步骤的每一项直接进对应系统开关；通知权限在 13+ 走运行时弹窗，
    // 授权结果回来后整表重查，页内状态立刻更新
    val notificationLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestPermission(),
    ) { permissionItems = detectPermissions(context) }

    val onPermissionAction: (CheckItem) -> Unit = { item ->
        val jumped = runPermissionAction(
            context = context,
            item = item,
            onRequestNotificationPermission = {
                notificationLauncher.launch(android.Manifest.permission.POST_NOTIFICATIONS)
            },
            onMessage = { message -> snackbar.show(message) },
            onReconnectAccessibility = {
                scope.launch {
                    val ok = runCatching { reconnectAccessibility(context) }.getOrDefault(false)
                    if (ok) {
                        snackbar.show("无障碍服务已重新连接")
                    } else {
                        snackbar.show("请在系统设置里关闭再重新开启该服务")
                        runCatching { PaymentAccessibilityStatus.openSettings(context) }
                    }
                    permissionItems = detectPermissions(context)
                }
            },
        )
        // 记下待确认，等从系统授权框回来（ON_RESUME）再弹，避免跟系统框同屏叠加
        if (item.key == KEY_BATTERY && jumped) pendingBatteryConfirm = true
    }

    // 收尾退场：缩放走临界弹簧、淡出走减速曲线；alpha 到位才算动画结束
    // （掉帧拖长动画时不会提前切页）。落盘（写 DataStore / Room / WorkManager）与动画并行，
    // 两者都完成才回调 onFinish 切页。
    var finishing by remember { mutableStateOf(false) }
    var finishAnimDone by remember { mutableStateOf(false) }
    var finishIoDone by remember { mutableStateOf(false) }
    val finishScale = remember { Animatable(0f) }
    val finishAlpha = remember { Animatable(0f) }
    val finishBlurPx = remember(density) { with(density) { FINISH_BLUR_DP.dp.toPx() } }
    LaunchedEffect(finishing) {
        if (!finishing) return@LaunchedEffect
        launch {
            finishScale.animateTo(1f, spring(dampingRatio = 1f, stiffness = 320f))
        }
        launch {
            finishAlpha.animateTo(1f, tween(FINISH_MS, easing = LinearOutSlowInEasing))
        }
        snapshotFlow { finishAlpha.value }.first { it >= 1f }
        finishAnimDone = true
    }
    LaunchedEffect(finishAnimDone, finishIoDone) {
        if (finishAnimDone && finishIoDone) onFinish()
    }

    fun finish() {
        if (submitting || finishing) return
        submitting = true
        finishing = true
        val snapshot = draft
        scope.launch {
            OnboardingApplier.apply(context, snapshot)
            // 完整走完引导：记录当前构建号，1.0.5 起的重引导触发只对没走完的安装生效
            SettingsRepository.setIntAwait(
                context,
                SettingsRepository.KEY_ONBOARDING_RUN_VERSION,
                currentVersionInfo(context).versionCode.toInt(),
            )
            if (!reconfigure) {
                SettingsRepository.setIntAwait(
                    context,
                    SettingsRepository.KEY_ONBOARDING_STATE,
                    SettingsRepository.ONBOARDING_DONE,
                )
            }
            finishIoDone = true
        }
    }

    fun runTest() {
        if (testing) return
        val snapshot = draft
        val provider = AiConfig.providers.firstOrNull { it.id == snapshot.aiProviderId }
            ?: AiConfig.providers.first()
        val url = snapshot.aiUrl.trim().ifBlank { provider.defaultUrl }
        val model = snapshot.aiModel.trim().ifBlank { provider.defaultModel }
        testing = true
        testMessage = null
        testOk = null
        scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                testConnection(url, snapshot.aiKey.trim(), model)
            }
            testing = false
            testOk = outcome is TestOutcome.Success
            testMessage = outcome.message
        }
    }

    val update: ((OnboardingDraft) -> OnboardingDraft) -> Unit = { transform ->
        draft = transform(draft)
    }

    // 协议页只在还没同意当前版本政策时出现；同意动作原样搬自门禁页（同步等落盘再放行）。
    // needsTerms 必须会话内固定：continueFromTerms 落盘后它若随重组翻 false，pages 收缩、
    // 固定的页索引会错位（goTo(page+1) 直接落到第二个配置步骤，跳过 Personalize）。
    // 落盘结果只影响下次冷启动的口径（重走引导时不再显示协议页）
    val needsTerms = remember {
        !reconfigure &&
            SettingsRepository.getInt(context, SettingsRepository.KEY_PRIVACY_AGREED_VERSION, 0) <
            privacyPolicyVersion
    }
    val pages = remember(needsTerms) { wizardPages(reconfigure, needsTerms) }

    // 屏间推进只由前进按钮与顶栏返回键驱动（无手势滑动防误触）。fromPage 指向切出中的旧页，
    // 交叉动画播完置回 -1 卸载旧页；进程重建恢复时不播动画（fromPage 初值 -1）。
    var page by rememberSaveable { mutableIntStateOf(0) }
    var fromPage by remember { mutableIntStateOf(-1) }
    // 推移方向：+1 = 前进（旧页向左退、新页从右进），-1 = 返回（镜像反向）
    var stepDir by remember { mutableIntStateOf(1) }
    val stepProgress = remember { Animatable(1f) }
    val currentIndex = page.coerceIn(0, pages.lastIndex)
    LaunchedEffect(page) {
        if (fromPage < 0) return@LaunchedEffect
        stepProgress.snapTo(0f)
        stepProgress.animateTo(1f, tween(STEP_SWITCH_MS, easing = FastOutSlowInEasing))
        fromPage = -1
    }
    fun goTo(next: Int) {
        if (submitting || finishing) return
        if (next !in pages.indices || next == page) return
        stepDir = if (next > page) 1 else -1
        fromPage = page
        page = next
    }

    // 协议页「继续」：同意当前版本政策并推进引导状态，写入完成后才切到下一步
    fun continueFromTerms() {
        if (submitting || finishing) return
        scope.launch {
            SettingsRepository.setIntAwait(
                context,
                SettingsRepository.KEY_PRIVACY_AGREED_VERSION,
                privacyPolicyVersion,
            )
            // 存量用户（政策版本升级后重新同意）保持 DONE，不重复走配置步骤
            if (SettingsRepository.getInt(
                    context,
                    SettingsRepository.KEY_ONBOARDING_STATE,
                    SettingsRepository.ONBOARDING_FRESH,
                ) == SettingsRepository.ONBOARDING_FRESH
            ) {
                SettingsRepository.setIntAwait(
                    context,
                    SettingsRepository.KEY_ONBOARDING_STATE,
                    SettingsRepository.ONBOARDING_PENDING,
                )
            }
            goTo(page + 1)
        }
    }

    // 政策全文：引导层内从右推入就地展开（Nexio PolicyOverlay 同构），不走宿主导航
    var policyOpen by remember { mutableStateOf(false) }
    val policyProgress = remember { Animatable(0f) }
    fun openPolicy() {
        if (policyOpen) return
        policyOpen = true
        scope.launch {
            policyProgress.animateTo(1f, tween(300, easing = FastOutSlowInEasing))
        }
    }
    fun closePolicy() {
        scope.launch {
            val result = policyProgress.animateTo(0f, tween(260, easing = FastOutSlowInEasing))
            // 中途被 openPolicy 抢占时不关层，避免打开动画被误结束
            if (result.endReason == androidx.compose.animation.core.AnimationEndReason.Finished) {
                policyOpen = false
            }
        }
    }

    // 返回键优先级：政策全文 > 屏间后退；开屏与完成页不响应（首启未同意不能借返回键出引导）
    BackHandler(enabled = !finishing) {
        when {
            policyOpen -> closePolicy()
            pages[currentIndex] == WizardPage.Welcome -> Unit
            currentIndex == 0 -> if (reconfigure) onCancel()
            else -> goTo(currentIndex - 1)
        }
    }

    val blurSupported = remember { isRenderEffectSupported() }
    val glowSupported = remember { isRuntimeShaderSupported() }

    // 底部按钮入场：轻微上浮淡入，只在页面进入时播一次
    val buttonsIn = remember { Animatable(0f) }
    LaunchedEffect(Unit) {
        buttonsIn.animateTo(1f, tween(320, easing = FastOutSlowInEasing))
    }

    val current = pages[currentIndex]

    // 配置步骤与协议页共享的滚动状态：切页即重置；滚动过顶后弹簧显现顶栏渐进模糊带
    // （app 内 IjiTopBar 的滚动驱动模式），欢迎/完成页不滚动则恒隐
    val pageScroll = remember(currentIndex) { ScrollState(0) }
    val scrolled by remember(pageScroll) { derivedStateOf { pageScroll.value > 0 } }
    val topBarBlur by animateFloatAsState(
        targetValue = if (scrolled) 1f else 0f,
        animationSpec = spring(dampingRatio = 1f, stiffness = 300f),
        label = "onboardingTopBarBlur",
    )
    // 顶栏「渐变遮罩」：不采样、无糊像——流光底色进采样管线的观感问题（冻结/色差/脏区）
    // 反复修不干净，改用表面色纵向渐变把穿行内容雾化（NexioUI 无材质档同款形态）。
    // 滚过顶后弹簧显现，直到状态栏都连续

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(OobeSurface),
    ) {
        // 底色层：光场流光（AGSL 光斑漂移 + 颜色循环）；shader 不可用时退回静态浅蓝渐变 + 柔光圆。
        // 不缩放不淡出——收尾时内容缩进它背后，四角露出的仍是引导底色而不是下层页面。
        // 这一层同时是欢迎页前进钮的玻璃采样源：常挂（静态录一次），避免交叉切页时
        // 采样层拆建导致玻璃按钮闪变。流光 shader 持续漂移但玻璃内容冻结在首帧，差异不可察觉。
        val welcomeBackdrop = rememberLayerBackdrop { drawRect(OobeSurface); drawContent() }
        Box(
            modifier = Modifier
                .fillMaxSize()
                .layerBackdrop(welcomeBackdrop, recordKey = Unit),
        ) {
            if (glowSupported) {
                GlowBackground(
                    dynamicBackground = true,
                    isFullSize = true,
                    surfaceColor = OobeSurface,
                    preset = OobeGlowPreset,
                    modifier = Modifier.fillMaxSize(),
                ) {}
            } else {
                Box(
                    Modifier
                        .fillMaxSize()
                        .background(
                            Brush.verticalGradient(
                                colorStops = arrayOf(
                                    0f to Color(0xFFE3EEFF),
                                    0.35f to OobeSurface,
                                    1f to Color(0xFFF8FBFF),
                                ),
                            ),
                        ),
                )
                Box(
                    Modifier
                        .align(Alignment.TopEnd)
                        .offset(x = 72.dp, y = (-96).dp)
                        .size(240.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                listOf(OnboardingPalette.Blue.copy(alpha = 0.10f), Color.Transparent),
                            ),
                        ),
                )
                Box(
                    Modifier
                        .align(Alignment.TopStart)
                        .offset(x = (-64).dp, y = 36.dp)
                        .size(190.dp)
                        .clip(CircleShape)
                        .background(
                            Brush.radialGradient(
                                listOf(OnboardingPalette.Blue.copy(alpha = 0.08f), Color.Transparent),
                            ),
                        ),
                )
            }
        }

        // 内容层：页面与悬浮按钮一起走收尾动画（缩小 + 模糊 + 淡出）；宽屏限宽居中。
        // 顶部渐变遮罩与返回键画在收尾容器之上；收尾动画只发生在完成页（遮罩已隐、
        // 返回键已藏），二者不需要退场处理
        Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.TopCenter) {
            val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
            Box(
                modifier = Modifier
                    .widthIn(max = 640.dp)
                    .fillMaxSize()
                    .graphicsLayer {
                        alpha = 1f - finishAlpha.value
                        val shrink = 1f - FINISH_SHRINK * finishScale.value
                        scaleX = shrink
                        scaleY = shrink
                        val radius = finishBlurPx * finishScale.value
                        renderEffect = if (blurSupported && radius > 0.01f) {
                            BlurEffect(radius, radius, TileMode.Clamp)
                        } else {
                            null
                        }
                    },
            ) {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        // ImmersiveRoutes 已登记：顶部安全区由本页自己消化（不加 ijiRoute 的外层 padding）
                        .statusBarsPadding()
                        .navigationBarsPadding()
                        // adjustResize + edge-to-edge 下 IME inset 全靠这里消化：不补的话，
                        // 填昵称 / API Key / 接口地址时键盘会盖住输入框
                        .imePadding()
                        // 底部不加列 padding：页尾 Spacer 已按悬浮按钮高度对齐，避免多出一块空隙。
                        // 顶部 16+48dp 让出固定返回键行（画在渐变遮罩之上），再 +24dp 呼吸——
                        // 内容起点落在遮罩之下，未滚动时顶部内容完全清晰
                        .padding(horizontal = 18.dp)
                        .padding(top = 88.dp),
                ) {
                    Box(modifier = Modifier.weight(1f)) {
                        val from = fromPage
                        if (from >= 0 && from != currentIndex) {
                            StepLayer(
                                old = true,
                                dir = stepDir,
                                progress = { stepProgress.value },
                                blurSupported = blurSupported,
                            ) {
                                WizardStepContent(
                                    page = pages[from],
                                    entering = false,
                                    enterKey = -1,
                                    backdrop = welcomeBackdrop,
                                    scrollState = pageScroll,
                                    draft = draft,
                                    update = update,
                                    onPickAvatar = {
                                        avatarLauncher.launch(
                                            PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                        )
                                    },
                                    testing = testing,
                                    testMessage = testMessage,
                                    testOk = testOk,
                                    onTest = { runTest() },
                                    permissionItems = permissionItems,
                                    onPermissionAction = onPermissionAction,
                                    notificationReady = notificationReady,
                                    onContinue = {},
                                    onOpenPolicy = {},
                                )
                            }
                        }
                        StepLayer(
                            old = false,
                            dir = stepDir,
                            progress = { stepProgress.value },
                            blurSupported = blurSupported,
                        ) {
                            WizardStepContent(
                                page = current,
                                entering = true,
                                enterKey = currentIndex,
                                backdrop = welcomeBackdrop,
                                scrollState = pageScroll,
                                draft = draft,
                                update = update,
                                onPickAvatar = {
                                    avatarLauncher.launch(
                                        PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly),
                                    )
                                },
                                testing = testing,
                                testMessage = testMessage,
                                testOk = testOk,
                                onTest = { runTest() },
                                permissionItems = permissionItems,
                                onPermissionAction = onPermissionAction,
                                notificationReady = notificationReady,
                                onContinue = { goTo(currentIndex + 1) },
                                onOpenPolicy = { openPolicy() },
                            )
                        }
                    }
                }

                // 悬浮底部区（Nexio OobePrimaryButton 同构：贴导航栏悬浮，不占内容流）；
                // 欢迎页没有按钮，点前进圆钮就是继续
                if (current == WizardPage.Terms) {
                    TermsAgreeChip(
                        checked = termsAgreed,
                        onChange = { termsAgreed = it },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .navigationBarsPadding()
                            .padding(bottom = 72.dp),
                    )
                }
                // 键盘弹出时隐藏「继续」：adjustResize 把按钮顶到键盘上方，玻璃采样 backdrop
                // 会渲染成一块模糊残影，且输入过程中按钮本就不可点
                val imeVisible = WindowInsets.ime.getBottom(LocalDensity.current) > 0
                if (current != WizardPage.Welcome && !imeVisible) {
                    PrimaryButton(
                        // 提交期间 OnboardingApplier 要写 DataStore / Room / WorkManager，
                        // 文案直接表达「正在生效」，防止这 1~2 秒看起来像没反应
                        text = when {
                            submitting -> "配置中…"
                            current == WizardPage.Finish -> if (reconfigure) "完成" else "开始使用"
                            else -> "继续"
                        },
                        enabled = current != WizardPage.Terms || termsAgreed,
                        backdrop = welcomeBackdrop,
                        onClick = {
                            when (current) {
                                WizardPage.Terms -> continueFromTerms()
                                WizardPage.Finish -> finish()
                                else -> goTo(currentIndex + 1)
                            }
                        },
                        modifier = Modifier
                            .align(Alignment.BottomCenter)
                            .fillMaxWidth()
                            // 与内容卡片同宽对齐（按钮延伸到卡片边距处）
                            .padding(horizontal = 18.dp)
                            .navigationBarsPadding(),
                    )
                }
            }

            // 顶部渐变遮罩：表面色纵向渐隐，把上滑穿行的内容雾化（NexioUI 无材质档同款
            // 形态，不采样 backdrop）；滚过顶后弹簧显现，直到状态栏都连续无硬边
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(statusBarHeight + 72.dp)
                    .graphicsLayer { alpha = topBarBlur }
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to OobeSurface.copy(alpha = 0.98f),
                                0.4f to OobeSurface.copy(alpha = 0.92f),
                                0.7f to OobeSurface.copy(alpha = 0.6f),
                                1.0f to OobeSurface.copy(alpha = 0.0f),
                            ),
                        ),
                    ),
            )

            // 固定返回键：画在渐变遮罩之上，滚动内容穿行时不被雾化层盖住
            WizardTopBar(
                showBack = current != WizardPage.Welcome && current != WizardPage.Finish,
                onBack = {
                    if (currentIndex == 0 && reconfigure) onCancel() else goTo(currentIndex - 1)
                },
                modifier = Modifier
                    .fillMaxWidth()
                    .statusBarsPadding()
                    .padding(horizontal = 18.dp)
                    .padding(top = 16.dp),
            )
        }

        // 政策全文推入层：盖在向导之上，返回键与黑幕都只关这一层
        if (policyOpen) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer { alpha = policyProgress.value * 0.3f }
                    .background(Color.Black)
                    .clickable(
                        interactionSource = remember { MutableInteractionSource() },
                        indication = null,
                        onClick = { closePolicy() },
                    ),
            )
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .graphicsLayer {
                        translationX = (1f - policyProgress.value) * size.width
                    }
                    .background(Color.White)
                    .statusBarsPadding()
                    .navigationBarsPadding()
                    // 独占命中：政策层盖住向导期间，下面的「继续」与卡片都点不到
                    .pointerInput(Unit) {
                        awaitEachGesture {
                            awaitFirstDown(requireUnconsumed = false)
                        }
                    },
            ) {
                Column(Modifier.fillMaxSize()) {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(56.dp)
                            .padding(horizontal = 16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Box(
                            modifier = Modifier
                                .size(40.dp)
                                .clip(CircleShape)
                                .clickable(onClick = { closePolicy() }),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = MiuixIcons.ChevronBackward,
                                contentDescription = "返回",
                                tint = OnboardingPalette.Title,
                                modifier = Modifier
                                    .size(24.dp)
                                    .offset(x = (-2).dp),
                            )
                        }
                        Spacer(Modifier.size(8.dp))
                        Text(
                            "隐私政策",
                            color = OnboardingPalette.Title,
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                    LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(horizontal = 20.dp, vertical = 12.dp),
                    ) {
                        privacyPolicyItems()
                    }
                }
            }
        }

        BatteryOptConfirmDialog(
            show = showBatteryConfirm,
            onConfirm = {
                showBatteryConfirm = false
                permissionItems = detectPermissions(context)
            },
            onDismiss = { showBatteryConfirm = false },
        )
    }
}

/** 单屏内容分发：开屏 / 协议 / 完成页直接渲染，配置步骤经 [OnboardingPage]（含头图编排动画）。 */
@Composable
private fun WizardStepContent(
    page: WizardPage,
    entering: Boolean,
    enterKey: Int,
    backdrop: Backdrop?,
    scrollState: ScrollState,
    draft: OnboardingDraft,
    update: ((OnboardingDraft) -> OnboardingDraft) -> Unit,
    onPickAvatar: () -> Unit,
    testing: Boolean,
    testMessage: String?,
    testOk: Boolean?,
    onTest: () -> Unit,
    permissionItems: List<CheckItem>,
    onPermissionAction: (CheckItem) -> Unit,
    notificationReady: Boolean,
    onContinue: () -> Unit,
    onOpenPolicy: () -> Unit,
) {
    when (page) {
        WizardPage.Welcome -> WizardWelcomePage(
            animate = entering,
            backdrop = backdrop,
            onContinue = onContinue,
        )
        WizardPage.Terms -> WizardTermsPage(scrollState = scrollState, onOpenPolicy = onOpenPolicy)
        WizardPage.Finish -> StepHero(FinishMeta, enterKey = if (entering) enterKey else -1)
        else -> OnboardingPage(
            page = page.stepIndex() ?: 0,
            scrollState = scrollState,
            draft = draft,
            update = update,
            entering = entering,
            onPickAvatar = onPickAvatar,
            testing = testing,
            testMessage = testMessage,
            testOk = testOk,
            onTest = onTest,
            permissionItems = permissionItems,
            onPermissionAction = onPermissionAction,
            notificationReady = notificationReady,
        )
    }
}

/**
 * 开屏页（对齐 Nexio 欢迎页 HyperOS 激活动画，编排照抄其时序）：
 *
 * 0ms   场景亮起：浅色幕布淡出（spring 0.9 / ~110，对应其光场 lightProgress 亮起）；
 * 120ms 波纹环自 logo 中心扩散（tween 1000 QuadOut）；
 * 150ms 水波光晕从 44% 屏高下沉到 50%、浓度升到 0.8（tween 2000 QuadOut）；
 * 300ms logo 群组（图标卡 + 应用名）spring(0.9, 48.7)：alpha 0→1、scale 0.848→1、
 *       Y 从 9% 屏高浮回原位；
 * 700ms 前进钮 spring(0.9, 64.9)：alpha 0→1、scale 0.8→1。
 *
 * 交叉切出的旧页（animate = false）全部停在入场完成态。
 */
@Composable
private fun WizardWelcomePage(animate: Boolean, backdrop: Backdrop?, onContinue: () -> Unit) {
    val sceneIn = remember { Animatable(if (animate) 0f else 1f) }
    val rippleIn = remember { Animatable(if (animate) 0f else 1f) }
    val waveIn = remember { Animatable(if (animate) 0f else 1f) }
    val logoIn = remember { Animatable(if (animate) 0f else 1f) }
    val buttonIn = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (!animate) return@LaunchedEffect
        launch {
            sceneIn.animateTo(1f, spring(dampingRatio = 0.9f, stiffness = 109.66f))
        }
        delay(120)
        launch { rippleIn.animateTo(1f, tween(1000, easing = QuadOutEasing)) }
        delay(30)
        launch { waveIn.animateTo(1f, tween(2000, easing = QuadOutEasing)) }
        delay(150)
        launch { logoIn.animateTo(1f, spring(dampingRatio = 0.9f, stiffness = 48.74f)) }
        delay(400)
        buttonIn.animateTo(1f, spring(dampingRatio = 0.9f, stiffness = 64.89f))
    }
    BoxWithConstraints(modifier = Modifier.fillMaxSize()) {
        // 水波光晕：大团柔和径向光从 44% 屏高缓沉到 50%（Nexio waveCenterY 0.4425→0.5 的等效）
        Box(
            modifier = Modifier
                .align(Alignment.TopCenter)
                .size(380.dp)
                .graphicsLayer {
                    alpha = 0.8f * waveIn.value
                    translationY = (maxHeight * (0.44f + 0.06f * waveIn.value)).toPx() - 190.dp.toPx()
                }
                .clip(CircleShape)
                .background(
                    Brush.radialGradient(
                        listOf(
                            OnboardingPalette.Blue.copy(alpha = 0.30f),
                            Color.Transparent,
                        ),
                    ),
                ),
        )
        // logo 群组：图标卡 + 应用名一起浮入（Nexio 字标 logoOpacity/logoScale/logoYRef 三联动）
        Column(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer {
                    alpha = logoIn.value
                    val s = 0.848f + 0.152f * logoIn.value
                    scaleX = s
                    scaleY = s
                    translationY = (1f - logoIn.value) * (maxHeight * 0.09f).toPx()
                },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Spacer(Modifier.weight(0.30f))
            // 图标素材自带圆角与浅蓝底色，直接铺满卡位：不加白底、不留内边距
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .shadow(
                        elevation = 16.dp,
                        shape = TermsCardShape,
                        ambientColor = OnboardingPalette.Shadow,
                        spotColor = OnboardingPalette.Shadow,
                    )
                    .clip(TermsCardShape),
                contentAlignment = Alignment.Center,
            ) {
                Image(
                    painter = painterResource(R.drawable.ic_iji_logo),
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            }
            Spacer(Modifier.height(28.dp))
            Text(
                text = "i记",
                color = WelcomeTitleBlue,
                fontSize = 32.sp,
                fontWeight = FontWeight.Medium,
            )
            Spacer(Modifier.weight(0.42f))
            Spacer(Modifier.weight(0.28f))
        }
        // 波纹环：以 logo 落点为圆心，一圈淡蓝环扩散并淡出（tween 1000 QuadOut，播一次）
        Canvas(modifier = Modifier.fillMaxSize()) {
            val p = rippleIn.value
            if (p > 0.001f && p < 0.999f) {
                val center = Offset(size.width / 2f, size.height * 0.30f + 62.dp.toPx())
                val start = 56.dp.toPx()
                val radius = start + (260.dp.toPx() - start) * p
                drawCircle(
                    color = OnboardingPalette.Blue.copy(alpha = 0.28f * (1f - p)),
                    radius = radius,
                    center = center,
                    style = Stroke(width = 2.dp.toPx()),
                )
            }
        }
        // 前进圆钮：约屏高 72% 处（Nexio 欢迎页位置）。玻璃分支用 LiquidTopBarButton
        // （vibrancy + blur + lens 折射 + 边缘光，采样层见向导根部的 welcomeBackdrop）；
        // 降级（低版本 RenderEffect / 降低动态效果）退回白磨砂圆钮。
        val blurSupported = remember { isRenderEffectSupported() }
        val useGlassButton = backdrop != null && blurSupported && !PerfState.reducedEffects
        Box(
            modifier = Modifier
                .align(Alignment.BottomCenter)
                // alpha<1 的入场动画会离屏合成、把超出节点边界的环形阴影裁出直边
                // （影子先方后圆）：节点四周扩 16dp 余量，阴影全程完整画出。
                // padding 相应减 16dp，按钮落点不变
                .padding(bottom = maxHeight * 0.14f - 16.dp)
                .size(76.dp + 32.dp)
                .graphicsLayer {
                    alpha = buttonIn.value
                    val s = 0.8f + 0.2f * buttonIn.value
                    scaleX = s
                    scaleY = s
                },
            contentAlignment = Alignment.Center,
        ) {
            if (useGlassButton) {
                LiquidTopBarButton(
                    onClick = onContinue,
                    icon = Icons.Rounded.ArrowForward,
                    contentDescription = "继续",
                    backdrop = backdrop,
                    backdropAlpha = 1f,
                    shadowAlpha = 1f,
                    buttonHeight = 76.dp,
                    iconSize = 28.dp,
                    iconTint = WelcomeTitleBlue,
                )
            } else {
                Box(
                    modifier = Modifier
                        .size(76.dp)
                        .shadow(
                            elevation = 14.dp,
                            shape = CircleShape,
                            ambientColor = OnboardingPalette.Shadow,
                            spotColor = OnboardingPalette.Shadow,
                        )
                        .clip(CircleShape)
                        .border(1.dp, OnboardingPalette.Hairline, CircleShape)
                        .background(OnboardingPalette.White.copy(alpha = 0.62f))
                        .clickable(onClick = onContinue),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(
                        imageVector = Icons.Rounded.ArrowForward,
                        contentDescription = "继续",
                        tint = WelcomeTitleBlue,
                        modifier = Modifier.size(28.dp),
                    )
                }
            }
        }
        // 场景亮起：浅色幕布盖住流光，随 sceneIn 淡出（光场从暗到亮的观感等效）
        Box(
            modifier = Modifier
                .fillMaxSize()
                .graphicsLayer { alpha = 1f - sceneIn.value }
                .background(OobeSurface),
        )
    }
}

/** 协议与声明页：大标题 + 说明 + 白卡政策入口（点击就地展开全文），同意行与「继续」在底部固定区。 */
@Composable
private fun WizardTermsPage(scrollState: ScrollState, onOpenPolicy: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState),
    ) {
        Spacer(Modifier.height(48.dp))
        Text(
            text = "协议与声明",
            color = OnboardingPalette.Title,
            fontSize = 32.sp,
            lineHeight = 42.sp,
            fontWeight = FontWeight.SemiBold,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
        Spacer(Modifier.height(10.dp))
        Text(
            text = "您需要同意《i记隐私政策》方可继续使用本应用，我们将严格遵守相关法律法规和该政策以保护您的个人信息。",
            color = OnboardingPalette.Summary,
            fontSize = 14.sp,
            lineHeight = 20.sp,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp),
        )
        Spacer(Modifier.height(24.dp))
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .shadow(
                    elevation = 10.dp,
                    shape = TermsCardShape,
                    ambientColor = OnboardingPalette.Shadow,
                    spotColor = OnboardingPalette.Shadow,
                )
                .clip(TermsCardShape)
                .background(OnboardingPalette.White)
                .clickable(onClick = onOpenPolicy)
                .padding(horizontal = 20.dp, vertical = 18.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = "《i记隐私政策》",
                color = OnboardingPalette.Title,
                fontSize = 17.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.weight(1f),
            )
            androidx.compose.material3.            Icon(
                imageVector = Icons.Rounded.ChevronRight,
                contentDescription = null,
                tint = OnboardingPalette.Summary,
                modifier = Modifier.size(20.dp),
            )

        }
        Spacer(Modifier.height(24.dp))
    }
}

/**
 * 协议页同意行：圆 checkbox + 文案整体居中（fork 自 Nexio TermsAgreeRow）。
 * 未选 = 浅灰圆；选中 = 蓝底白勾，颜色动画过渡；点击不带水波纹。
 */
@Composable
private fun TermsAgreeChip(checked: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .toggleable(
                value = checked,
                role = Role.Checkbox,
                interactionSource = remember { MutableInteractionSource() },
                indication = null,
                onValueChange = onChange,
            ),
        horizontalArrangement = Arrangement.Center,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val circleColor by animateColorAsState(
            targetValue = if (checked) OnboardingPalette.Black else Color(0xFFEDEDED),
            animationSpec = tween(180),
            label = "termsChipCircle",
        )
        // 勾选圆内动画（参照 Nexio checkbox）：圆圈先缩小再弹性回弹，勾（Miuix Check）
        // 从 0 弹性划出；取消勾选时直接静止复位
        val circlePulse = remember { Animatable(1f) }
        val checkScale = remember { Animatable(1f) }
        LaunchedEffect(checked) {
            if (checked) {
                circlePulse.snapTo(0.82f)
                launch { circlePulse.animateTo(1f, spring(dampingRatio = 0.5f, stiffness = 400f)) }
                checkScale.snapTo(0f)
                checkScale.animateTo(1f, spring(dampingRatio = 0.55f, stiffness = 500f))
            } else {
                circlePulse.snapTo(1f)
                checkScale.snapTo(0f)
            }
        }
        Box(
            modifier = Modifier
                .size(22.dp)
                .graphicsLayer {
                    val s = circlePulse.value
                    scaleX = s
                    scaleY = s
                }
                .clip(CircleShape)
                .background(circleColor),
            contentAlignment = Alignment.Center,
        ) {
            if (checked) {
                Icon(
                    imageVector = MiuixIcons.Basic.Check,
                    contentDescription = null,
                    tint = OnboardingPalette.White,
                    modifier = Modifier
                        .size(13.dp)
                        .graphicsLayer {
                            val s = checkScale.value
                            scaleX = s
                            scaleY = s
                        },
                )
            }
        }
        Spacer(Modifier.size(10.dp))
        Text(
            text = "我已阅读并同意《i记隐私政策》",
            color = OnboardingPalette.Title,
            fontSize = 14.sp,
        )
    }
}

/**
 * 底部悬浮的「继续」胶囊（Nexio OobePrimaryButton 同构）：零边距贴导航栏，玻璃材质
 * （vibrancy + blur + lens 折射 + 边缘光，采样 welcomeBackdrop），主蓝染色纵向光感
 * （顶亮底透，背后流光隐约透出）+ 白字；阴影用轻档 [ButtonShadow] 保持贴底轻盈。
 * 完成页白实底黑字；无玻璃可用时退回半透主蓝；按压 0.97 缩放，禁用整层降透明。
 */
@Composable
private fun PrimaryButton(
    text: String,
    enabled: Boolean,
    backdrop: Backdrop?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val interaction = remember { MutableInteractionSource() }
    val pressed by interaction.collectIsPressedAsState()
    val pressScale by animateFloatAsState(
        targetValue = if (pressed) 0.97f else 1f,
        animationSpec = spring(dampingRatio = 0.6f, stiffness = 700f),
        label = "onboardingPrimaryPress",
    )
    val blurSupported = remember { isRenderEffectSupported() }
    val glassBackdrop =
        if (backdrop != null && blurSupported && !PerfState.reducedEffects) backdrop else null
    // 主蓝玻璃染色做纵向光感：顶部高光更实、底部更透，背后流光隐约透出；
    // 叠在浅色流光底上的有效色约 #468CEC，对齐参考效果的蓝色胶囊
    val surfaceStops = remember {
        arrayOf(
            0f to OnboardingPalette.Blue.copy(alpha = 0.88f),
            0.5f to OnboardingPalette.Blue.copy(alpha = 0.82f),
            1f to OnboardingPalette.Blue.copy(alpha = 0.74f),
        )
    }
    val shapeBlock: () -> Shape = remember { { ButtonShape } }
    val glassEffects: BackdropEffectScope.() -> Unit = remember {
        {
            vibrancy()
            blur(8f.dp.toPx())
            lens(6f.dp.toPx(), 36f.dp.toPx())
        }
    }
    val onDrawSurface: DrawScope.() -> Unit = remember(surfaceStops) {
        { drawRect(Brush.verticalGradient(*surfaceStops)) }
    }
    Box(
        modifier = modifier
            .height(50.dp)
            .graphicsLayer {
                alpha = if (enabled) 1f else 0.45f
                scaleX = pressScale
                scaleY = pressScale
            }
            .shadow(
                elevation = 8.dp,
                shape = ButtonShape,
                ambientColor = ButtonShadow,
                spotColor = ButtonShadow,
            )
            .clip(ButtonShape)
            .then(
                if (glassBackdrop != null) {
                    Modifier
                        .drawBackdrop(
                            backdrop = glassBackdrop,
                            shape = shapeBlock,
                            effects = glassEffects,
                            highlight = null,
                            shadow = null,
                            onDrawSurface = onDrawSurface,
                        )
                        .edgeLight(shape = ButtonShape, edgeLight = rememberDefaultEdgeLight())
                } else {
                    // 低版本 / 降低动态效果的降级：半透主蓝（无玻璃管线的等效观感）
                    Modifier.background(
                        Brush.verticalGradient(
                            0f to OnboardingPalette.Blue.copy(alpha = 0.90f),
                            1f to OnboardingPalette.Blue.copy(alpha = 0.78f),
                        ),
                    )
                },
            )
            .clickable(
                interactionSource = interaction,
                indication = null,
                enabled = enabled,
                onClick = onClick,
            )
            .padding(horizontal = 28.dp),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text,
            color = OnboardingPalette.White,
            fontSize = 16.sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/**
 * 单步内容：头图三段编排动画在 [StepHero] 内部（enterKey 驱动），表单区在其后 260ms 上浮淡入；
 * 交叉切出的旧页（entering = false）保持静止，避免旧页跟着重播入场。
 */
@Composable
private fun OnboardingPage(
    page: Int,
    scrollState: ScrollState,
    draft: OnboardingDraft,
    update: ((OnboardingDraft) -> OnboardingDraft) -> Unit,
    entering: Boolean,
    onPickAvatar: () -> Unit,
    testing: Boolean,
    testMessage: String?,
    testOk: Boolean?,
    onTest: () -> Unit,
    permissionItems: List<CheckItem>,
    onPermissionAction: (CheckItem) -> Unit,
    notificationReady: Boolean,
) {
    val bodyIn = remember(page) { Animatable(if (entering) 0f else 1f) }
    LaunchedEffect(page) {
        if (!entering) return@LaunchedEffect
        // 与 StepHero 的编排衔接：图标/标题走完前段，表单最后浮上来
        delay(260)
        bodyIn.animateTo(1f, tween(340, easing = FastOutSlowInEasing))
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(scrollState),
    ) {
        StepHero(OnboardingSteps[page], enterKey = if (entering) page else -1)
        Box(
            modifier = Modifier.graphicsLayer {
                alpha = bodyIn.value
                translationY = (1f - bodyIn.value) * 16.dp.toPx()
            },
        ) {
            when (page) {
                0 -> StepPersonalize(
                    draft = draft,
                    update = update,
                    onPickAvatar = onPickAvatar,
                )

                1 -> StepAccounting(draft = draft, update = update)

                2 -> StepAi(
                    draft = draft,
                    update = update,
                    testing = testing,
                    testMessage = testMessage,
                    testOk = testOk,
                    onTest = onTest,
                )

                3 -> StepPermissions(
                    items = permissionItems,
                    onAction = onPermissionAction,
                )

                else -> StepReminder(
                    draft = draft,
                    update = update,
                    notificationReady = notificationReady,
                )
            }
        }
        // 底部悬浮按钮不占内容流：页尾余量恰好等于按钮高，
        // 滚动到底时内容底缘齐按钮顶缘，按钮下方不再多出一块空白
        Spacer(Modifier.height(50.dp))
    }
}

/**
 * 切页中的一页（一镜到底推移）：前进时旧页向左退远（缩小+模糊+淡出）、新页从右推进落位
 * （放大回 1、模糊退去、淡入压在上层），后退时整段镜像反向；新旧页位移幅宽不同速，
 * 形成镜头横移的视差纵深。progress 只在绘制阶段读，不触发重组。
 */
@Composable
private fun StepLayer(
    old: Boolean,
    dir: Int,
    progress: () -> Float,
    blurSupported: Boolean,
    content: @Composable () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .zIndex(if (old) 0f else 1f)
            .graphicsLayer {
                val p = progress().coerceIn(0f, 1f)
                alpha = if (old) 1f - p else p
                translationX = if (old) {
                    -dir * STEP_PUSH_OLD * p * size.width
                } else {
                    dir * STEP_PUSH_NEW * (1f - p) * size.width
                }
                val scale = if (old) {
                    1f - (1f - STEP_SCALE_OLD) * p
                } else {
                    STEP_SCALE_NEW + (1f - STEP_SCALE_NEW) * p
                }
                scaleX = scale
                scaleY = scale
                val blurDp = STEP_SWITCH_BLUR_DP * (if (old) p else 1f - p)
                renderEffect = if (blurSupported && blurDp > 0.01f) {
                    val px = blurDp.dp.toPx()
                    BlurEffect(px, px, TileMode.Clamp)
                } else {
                    null
                }
            },
    ) {
        content()
    }
}

/**
 * 顶栏：左上返回键。Nexio 的 OobeActionBar 挂在页面根（左 16dp、状态栏下 56dp 行内居中），
 * 而本页顶栏在限宽内容列内（列自带 18/16dp padding），用 offset 抵消列 padding，
 * 让返回键与 Nexio 真机位置重合。宽屏限宽时返回键跟随内容列左缘，与 Nexio 的渐进加宽行为一致。
 */
@Composable
private fun WizardTopBar(
    showBack: Boolean,
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .height(48.dp)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (showBack) {
            Box(
                modifier = Modifier
                    .offset(x = (-18).dp, y = (-16).dp)
                    .size(40.dp)
                    .clip(CircleShape)
                    .clickable(onClick = onBack),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = MiuixIcons.ChevronBackward,
                    contentDescription = "返回",
                    tint = OnboardingPalette.Title,
                    modifier = Modifier
                        .size(24.dp)
                        // Nexio 返回键同款 iconOffset：chevron 字形视觉重心左移 2dp
                        .offset(x = (-2).dp),
                )
            }
        }
    }
}