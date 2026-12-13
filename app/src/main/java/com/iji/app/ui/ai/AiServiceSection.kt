package com.iji.app.ui.ai

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.iji.app.ai.AiConfig
import com.iji.app.ui.InputFieldRow
import com.iji.app.ui.components.IjiFormCard
import com.iji.app.ui.components.IjiSettingsDropdownRow
import com.iji.app.ui.theme.AppleRed
import com.iji.app.ui.theme.MiuixPrimary
import com.iji.app.ui.theme.TextSecondary
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import org.json.JSONArray
import org.json.JSONObject
import java.util.concurrent.TimeUnit

/**
 * AI 服务配置区（原「AI 记账设置」整页内容，现在内嵌进 AI 记账页）。
 *
 * 为什么内嵌：配置只有 3 个字段，改完 Key 还要退回上一页再进记账，是纯多余跳转。
 * 这一段是可折叠区块——配置完收起，记账时只占顶部一行状态。
 *
 * 版式与交互对齐开局引导页 AI 服务步（Nexio AI 功能页同构）：服务商 / 模型 / 密钥
 * 全行式；预设服务商不露接口地址行（由服务默认值兜底），模型走下拉 +「自定义」手填。
 * 没有「保存配置」按钮：改动即时落盘（引导页草稿即改即收的同一口径，两处行为一致，
 * 不存在「这边要按保存、那边不用」的困惑）。即时生效无碍——请求只在用户主动记账时
 * 发起，不存在配到一半被打断的请求；测试按钮永远测当前填写值。
 * [onConfigChanged] 让外层状态卡同步刷新：填完 Key 立刻解禁 AI 功能子开关，不必退出重进。
 */
@Composable
internal fun AiServiceSection(
    context: android.content.Context,
    onConfigChanged: () -> Unit,
) {
    val scope = rememberCoroutineScope()

    var providerId by rememberSaveable { mutableStateOf(AiConfig.getProvider(context)) }
    val provider = AiConfig.providers.firstOrNull { it.id == providerId } ?: AiConfig.providers.first()
    var apiKey by rememberSaveable { mutableStateOf(AiConfig.getApiKey(context)) }
    var apiUrl by rememberSaveable { mutableStateOf(AiConfig.getApiUrl(context)) }
    // 回落 resolvedModel 而非存原值：空串会命中「自定义」分支露出输入框（引导页 OnboardingApplier 同款）
    var model by rememberSaveable { mutableStateOf(AiConfig.resolvedModel(context)) }
    var testing by remember { mutableStateOf(false) }
    var testResult by remember { mutableStateOf<TestOutcome?>(null) }

    // 输入框允许留空，实际请求用该服务的默认值（与 resolvedUrl / resolvedModel 同一套兜底）
    val effectiveUrl = apiUrl.trim().ifBlank { provider.defaultUrl }
    val effectiveModel = model.trim().ifBlank { provider.defaultModel }

    fun persistKey(value: String) {
        AiConfig.setApiKey(context, value.trim())
        onConfigChanged()
    }

    fun persistUrl(value: String) {
        AiConfig.setApiUrl(context, value.trim())
        onConfigChanged()
    }

    fun persistModel(value: String) {
        AiConfig.setModel(context, value.trim())
        onConfigChanged()
    }

    fun selectProvider(next: AiConfig.Provider) {
        if (next.id == providerId) return
        providerId = next.id
        // 非自定义服务自动回填默认参数；自定义清空，避免把上一家的地址当自己的（引导页同款）。
        // 默认参数直接落盘：界面显示的（state）＝存储的＝实际生效的（resolved*），三处永远一致
        apiUrl = if (next.id == "custom") "" else next.defaultUrl
        model = if (next.id == "custom") "" else next.defaultModel
        AiConfig.setProvider(context, next.id)
        persistUrl(apiUrl)
        persistModel(model)
        testResult = null
    }

    fun startTest() {
        if (testing) return
        testing = true
        testResult = null
        scope.launch {
            val outcome = withContext(Dispatchers.IO) {
                testConnection(effectiveUrl, apiKey.trim(), effectiveModel)
            }
            testing = false
            testResult = outcome
        }
    }

    IjiFormCard {
        // 与引导页 StepAi 同一节奏：行组件自带上/下 16dp 留白无缝衔接，卡内无分隔线
        IjiSettingsDropdownRow(
            title = "服务商",
            options = AiConfig.providers,
            selected = provider,
            onSelect = { selectProvider(it) },
            label = { it.name },
            maxPanelHeight = 360.dp,
            dragSelectEnabled = false,
        )
        if (provider.id == "custom") {
            ThemeInputFieldRow(
                label = "接口地址",
                value = apiUrl,
                onValueChange = {
                    apiUrl = it
                    persistUrl(it)
                    testResult = null
                },
                hint = "自定义服务必填",
            )
        }
        // 模型：内置候选走下拉（Nexio AI 页同构），只有「自定义」才露出输入框；
        // 服务商无内置候选（自定义）时下拉都不出现，直接手填
        if (provider.models.isEmpty()) {
            ThemeInputFieldRow(
                label = "模型名称",
                value = model,
                onValueChange = {
                    model = it
                    persistModel(it)
                    testResult = null
                },
                hint = "输入模型 ID",
            )
        } else {
            val modelIsCustom = model !in provider.models
            IjiSettingsDropdownRow(
                title = "模型名称",
                options = provider.models + listOf(AiConfig.MODEL_CUSTOM_LABEL),
                selected = if (modelIsCustom) AiConfig.MODEL_CUSTOM_LABEL else model,
                onSelect = { next ->
                    // 选回内置模型直接生效；选「自定义」清空，让输入框接手（引导页同款）
                    model = if (next == AiConfig.MODEL_CUSTOM_LABEL) "" else next
                    persistModel(model)
                    testResult = null
                },
                label = { it },
                maxPanelHeight = 360.dp,
                dragSelectEnabled = false,
            )
            if (modelIsCustom) {
                ThemeInputFieldRow(
                    label = "模型名称",
                    value = model,
                    onValueChange = {
                        model = it
                        persistModel(it)
                        testResult = null
                    },
                    hint = "输入模型 ID",
                )
            }
        }
        ThemeInputFieldRow(
            label = "API Key",
            value = apiKey,
            onValueChange = {
                apiKey = it
                persistKey(it)
                testResult = null
            },
            hint = "留空 = 不使用 AI",
            masked = true,
        )
        // 安抚文案随配置行并入卡内（Nexio byokPrivacy 同位，引导页同款文案）
        Text(
            "密钥只保存在本机，不会上传到任何服务器",
            color = TextSecondary,
            fontSize = 13.sp,
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .padding(top = 4.dp, bottom = 8.dp),
        )
        // 测试行（引导页连接测试卡同构）：左侧状态/完整报错，右侧主色胶囊按钮
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .padding(horizontal = 20.dp)
                .padding(bottom = 16.dp),
        ) {
            val result = testResult
            val statusText = when {
                testing -> "测试中…"
                result == null -> "未测试"
                result is TestOutcome.Success -> result.message
                else -> result.message
            }
            val statusColor = when {
                result is TestOutcome.Success -> MiuixPrimary
                result is TestOutcome.Failure -> AppleRed
                else -> TextSecondary
            }
            Text(
                statusText,
                color = statusColor,
                fontSize = 13.sp,
                lineHeight = 18.sp,
                maxLines = 4,
                modifier = Modifier.weight(1f),
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier
                    .padding(start = 12.dp)
                    .clip(CircleShape)
                    .background(MiuixPrimary.copy(alpha = 0.14f))
                    .clickable { if (!testing) startTest() }
                    .padding(horizontal = 16.dp, vertical = 8.dp),
            ) {
                if (testing) {
                    CircularProgressIndicator(
                        color = MiuixPrimary,
                        strokeWidth = 2.dp,
                        modifier = Modifier.size(14.dp),
                    )
                }
                Text(
                    text = if (testing) "测试中…" else "测试连接",
                    color = MiuixPrimary,
                    fontSize = 14.sp,
                    fontWeight = FontWeight.SemiBold,
                )
            }
        }
    }
}

/**
 * 引导页 [InputFieldRow] 的主题化快捷封装：结构与行距逐像素一致，
 * 色值全部取当前主题（AI 配置页随系统深浅色，引导页则固定浅色基调）。
 */
@Composable
private fun ThemeInputFieldRow(
    label: String,
    value: String,
    onValueChange: (String) -> Unit,
    hint: String,
    masked: Boolean = false,
) {
    InputFieldRow(
        label = label,
        value = value,
        onValueChange = onValueChange,
        hint = hint,
        masked = masked,
        labelColor = MaterialTheme.colorScheme.onSurface,
        inputColor = MaterialTheme.colorScheme.onSurface,
        hintColor = TextSecondary,
        cursorColor = MiuixPrimary,
    )
}

/**
 * 测试连接：发一条 max_tokens=5 的最小请求。
 *
 * 刻意不复用业务请求：连接测试要**快**（10s/15s 超时），配错了立刻能看到；
 * 业务请求是 30s/60s，拿它测试会让「填错了」的反馈慢得离谱。
 */
internal fun testConnection(url: String, apiKey: String, model: String): TestOutcome {
    if (url.isBlank()) return TestOutcome.Failure("请先填写 API 地址")
    if (model.isBlank()) return TestOutcome.Failure("请先填写模型名称")
    if (apiKey.isBlank()) return TestOutcome.Failure("请先填写 API Key")
    return try {
        val client = OkHttpClient.Builder()
            .connectTimeout(10, TimeUnit.SECONDS)
            .readTimeout(15, TimeUnit.SECONDS)
            .build()
        val body = JSONObject().apply {
            put("model", model)
            put("max_tokens", 5)
            put("messages", JSONArray().apply {
                put(JSONObject().apply {
                    put("role", "user")
                    put("content", "ping")
                })
            })
        }
        val request = Request.Builder()
            .url(url)
            .addHeader("Authorization", "Bearer $apiKey")
            .addHeader("Content-Type", "application/json")
            .post(body.toString().toRequestBody("application/json".toMediaType()))
            .build()
        val start = System.currentTimeMillis()
        val response = client.newCall(request).execute()
        val elapsed = System.currentTimeMillis() - start
        val text = response.body?.string().orEmpty()
        if (response.isSuccessful && text.contains("\"choices\"")) {
            TestOutcome.Success("连接成功 · $model · ${elapsed}ms")
        } else {
            TestOutcome.Failure(
                "连接失败：HTTP ${response.code} " + text.take(120).replace("\n", " "),
            )
        }
    } catch (e: Exception) {
        TestOutcome.Failure("连接失败：" + (e.message ?: e.javaClass.simpleName))
    }
}

/** 测试结果：成功 / 失败只区分语义，文案由请求结果给出。开局引导页复用同一份连接测试。 */
internal sealed interface TestOutcome {
    val message: String

    data class Success(override val message: String) : TestOutcome

    data class Failure(override val message: String) : TestOutcome
}
