package com.iji.app.ui.components.topbar

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.statusBars
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.runtimeShaderEffect
import com.kyant.backdrop.isRuntimeShaderSupported
import top.yukonga.miuix.kmp.theme.MiuixTheme
import java.util.concurrent.atomic.AtomicInteger

private val blurShaderSeq = AtomicInteger(0)

/**
 * 顶部栏渐进模糊：模糊半径随 Y 从顶部最大连续收到 0。
 *
 * 管线（API 33+）：AGSL 32 点黄金角抖动多重采样 → 12 tap 环形去噪。
 * 采样坐标一律镜像折回内容区（不外扩录制缓冲）：带贴屏幕顶时缓冲外录到的是空，
 * clamp 会让顶边采样大面积失效、糊层顶部固定缺一块。
 *
 * 半径曲线用 `1 - smoothstep(0, 1, t)`：从带顶就开始衰减，
 * 到带底收为 0；底端再叠一层 [edgeFadeStart] 起的透明淡出，因此没有硬边。
 * 模糊强度只与 y 有关，不随滚动变化。
 *
 * 降级：`enabled = false`（项目的「设置 → 偏好设置 → 降低动态效果」）或 API < 33 时，
 * 退化为表面色纵向渐变遮罩，观感接近但不再逐帧采样。
 */
@Composable
fun BlurTopBar(
    backdrop: Backdrop,
    modifier: Modifier = Modifier,
    /**
     * 玻璃带高度。`Dp.Unspecified` 时按「状态栏高度 + 80dp」估算（读不到系统 inset 则 120dp）。
     *
     * 本项目内容在 Scaffold 里、Compose inset 已被上层消费（读出来是 0），因此调用方
     * 必须显式传带高（安全区 + 120dp），否则兜底分支只会拿到 120dp 而不含状态栏。
     */
    height: Dp = Dp.Unspecified,
    /** 染色强度：`mix(模糊结果, tintColor, tintIntensity * u)`，`u` 是随 y 衰减的模糊权重。 */
    tintIntensity: Float = 0.2f,
    /** 染色用的颜色，默认取 Miuix `surface`（明暗主题自动跟随）。 */
    tintColor: Color = MiuixTheme.colorScheme.surface,
    /** 整层透明度（连同模糊一起淡出）。 */
    blurAlpha: Float = 1f,
    /** 底端透明淡出起点（0–1，相对带高）。越小过渡越长。 */
    edgeFadeStart: Float = 0.88f,
    /**
     * `false` = 不跑 AGSL，退化为纯色纵向渐变遮罩（与 API < 33 的降级路径相同）。
     *
     * 项目里由「设置 → 偏好设置 → 降低动态效果」(`PerfState.reducedEffects`) 驱动。
     */
    enabled: Boolean = true,
    content: @Composable BoxScope.() -> Unit
) {
    val density = LocalDensity.current
    val totalHeight = if (height != Dp.Unspecified) {
        height
    } else {
        val statusBarHeight = WindowInsets.statusBars.asPaddingValues().calculateTopPadding()
        if (statusBarHeight > 0.dp) 80.dp + statusBarHeight else 120.dp
    }

    val blurShapeBlock: () -> androidx.compose.ui.graphics.Shape = remember { { RectangleShape } }
    // ShaderRegistry 按 key 共享 RuntimeShader；多顶栏同时挂载时必须各用独立 key，
    // 否则两个 shader 共用名字、缓存按名字索引会取到错误的 shader。
    val shaderKey = remember { "BlurRadial_${blurShaderSeq.incrementAndGet()}" }
    val denoiseKey = remember(shaderKey) { "${shaderKey}_denoise" }
    val blurEffects: com.kyant.backdrop.BackdropEffectScope.() -> Unit =
        remember(shaderKey, denoiseKey, tintColor, tintIntensity, edgeFadeStart) {
            {
                val maxRadiusPx = 12f.dp.toPx()
                // 镜像折回方案：不外扩录制缓冲。外扩圈在带贴屏幕顶时录到的是屏幕外（空），
                // clamp 会让顶边采样大面积失效，糊层顶部固定缺一块
                padding = 0f
                val contentW = size.width * downsampleScale
                val contentH = size.height * downsampleScale

                runtimeShaderEffect(shaderKey, PROGRESSIVE_BLUR_SHADER, "content") {
                    setFloatUniform("contentOrigin", 0f, 0f)
                    setFloatUniform("contentSize", contentW, contentH)
                    setFloatUniform("maxRadius", maxRadiusPx * downsampleScale)
                    setFloatUniform("edgeFadeStart", edgeFadeStart)
                    setColorUniform("tint", tintColor)
                    setFloatUniform("tintIntensity", tintIntensity)
                }
                runtimeShaderEffect(denoiseKey, PROGRESSIVE_DENOISE_SHADER, "content") {
                    setFloatUniform("contentOrigin", 0f, 0f)
                    setFloatUniform("contentSize", contentW, contentH)
                    setFloatUniform("maxRadius", maxRadiusPx * downsampleScale)
                }
            }
        }

    Box(modifier = modifier) {
        if (enabled && isRuntimeShaderSupported()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(totalHeight)
                    .graphicsLayer { alpha = blurAlpha }
                    .drawBackdrop(
                        backdrop = backdrop,
                        shape = blurShapeBlock,
                        effects = blurEffects,
                        highlight = null,
                        shadow = null,
                        // downsampleScale = 1：避免默认降采样在慢滑时跳格抖动
                        downsampleScale = 1f
                    )
            )
        } else {
            val gradientColor = MiuixTheme.colorScheme.surface
            val endY = totalHeight.value * density.density
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .height(totalHeight)
                    .graphicsLayer { alpha = blurAlpha }
                    .background(
                        Brush.verticalGradient(
                            colorStops = arrayOf(
                                0.0f to gradientColor.copy(alpha = 0.9f),
                                0.4f to gradientColor.copy(alpha = 0.82f),
                                0.7f to gradientColor.copy(alpha = 0.6f),
                                1.0f to gradientColor.copy(alpha = 0.0f)
                            ),
                            startY = 0f,
                            endY = endY
                        )
                    )
            )
        }
        content()
    }
}

// 两端导数为 0 的 S 曲线，收尾比 smoothstep 更绵
private const val SOFTER_STEP = """
float softerstep(float a, float b, float x) {
    float s = clamp((x - a) / max(b - a, 0.0001), 0.0, 1.0);
    return s * s * s * (s * (s * 6.0 - 15.0) + 10.0);
}
"""

private const val PROGRESSIVE_BLUR_SHADER = """
uniform shader content;
uniform float2 contentOrigin;
uniform float2 contentSize;
uniform float maxRadius;
uniform float edgeFadeStart;
layout(color) uniform half4 tint;
uniform float tintIntensity;

// 镜像增益：出界采样折回后再按越界量的 (GAIN-1) 倍往内容深处推，避开与正像那一半重叠
const float MIRROR_GAIN = 2.5;

$SOFTER_STEP

float hash12(float2 p) {
    float3 p3 = fract(float3(p.xyx) * 0.1031);
    p3 += dot(p3, p3.yzx + 33.33);
    return fract((p3.x + p3.y) * p3.z);
}

half4 radialBlur(float2 coord, float radius) {
    if (radius < 0.5) {
        return content.eval(coord);
    }
    float h = hash12(coord);
    float2 dir = float2(cos(h * 6.2831853), sin(h * 6.2831853));
    float2 g = float2(cos(2.39996323), sin(2.39996323));
    half4 sum = half4(0.0);
    float wsum = 0.0;
    // 采样坐标一律镜像折回内容区：clamp-to-edge 会把越界采样压到边缘行、造成顶边硬切，
    // 带贴屏幕顶时缓冲外录不到内容，顶边会固定缺一块
    float2 span = max(contentSize - 1.0, float2(1.0));
    for (int i = 0; i < 32; i++) {
        float fi = float(i);
        float ff = (fi + 0.5) / 32.0;
        float r = radius * sqrt(ff);
        r *= 0.90 + 0.20 * fract(h * 93.9898 + fi * 0.7548776662);
        float2 o = dir * r;
        float w = exp(-ff / 0.85);
        float2 relRaw = coord + o - contentOrigin;
        float2 rel = abs(relRaw);
        rel += max(-relRaw, float2(0.0)) * (MIRROR_GAIN - 1.0);
        rel = clamp(rel, float2(0.0), span);
        half4 c = content.eval(contentOrigin + rel);
        if (c.a > 0.02) {
            sum += c * w;
            wsum += w;
        }
        dir = float2(dir.x * g.x - dir.y * g.y, dir.x * g.y + dir.y * g.x);
    }
    if (wsum < 0.0001) {
        return content.eval(coord);
    }
    return sum / wsum;
}

half4 main(float2 coord) {
    // padding 区不上屏：直接直通
    float2 local = coord - contentOrigin;
    if (local.x < 0.0 || local.y < 0.0 ||
        local.x >= contentSize.x || local.y >= contentSize.y) {
        return content.eval(coord);
    }
    float t = clamp(local.y / max(contentSize.y, 1.0), 0.0, 1.0);
    // 参照实现曲线：从带顶就开始衰减，到带底收为 0
    float u = 1.0 - smoothstep(0.0, 1.0, t);
    float radius = maxRadius * u;
    half4 color = radialBlur(coord, radius);
    float edge = softerstep(edgeFadeStart, 1.0, t);
    color *= (1.0 - edge);
    if (tintIntensity > 0.0) {
        color = mix(color, tint * (1.0 - edge), tintIntensity * u);
    }
    return color;
}
"""

/** 小半径盒式平均，压掉上一阶段抖动细噪；半径与模糊强度成正比。 */
private const val PROGRESSIVE_DENOISE_SHADER = """
uniform shader content;
uniform float2 contentOrigin;
uniform float2 contentSize;
uniform float maxRadius;

const float MIRROR_GAIN = 2.5;

half4 main(float2 coord) {
    float2 local = coord - contentOrigin;
    if (local.x < 0.0 || local.y < 0.0 ||
        local.x >= contentSize.x || local.y >= contentSize.y) {
        return content.eval(coord);
    }
    float t = clamp(local.y / max(contentSize.y, 1.0), 0.0, 1.0);
    // 与主着色器同一条曲线，去噪半径才与模糊强度成正比。
    // 环半径必须够到主 pass 的样本间距（≈radius/3），否则只是把噪声磨细、看起来一样噪
    float r = maxRadius * (1.0 - smoothstep(0.0, 1.0, t)) * 0.3;
    if (r < 0.4) {
        return content.eval(coord);
    }
    // 中心权重 2：全等权会把整体再糊掉一圈；黄金角递推，点数不能是 8 的倍数（会转回原点重复）
    half4 sum = content.eval(coord) * half4(2.0);
    float wsum = 2.0;
    float2 dir = float2(1.0, 0.0);
    float2 g = float2(cos(2.39996323), sin(2.39996323));
    float2 span = max(contentSize - 1.0, float2(1.0));
    for (int i = 0; i < 12; i++) {
        float2 relRaw = coord + dir * r - contentOrigin;
        float2 rel = abs(relRaw);
        rel += max(-relRaw, float2(0.0)) * (MIRROR_GAIN - 1.0);
        rel = clamp(rel, float2(0.0), span);
        half4 c = content.eval(contentOrigin + rel);
        if (c.a > 0.02) {
            sum += c;
            wsum += 1.0;
        }
        dir = float2(dir.x * g.x - dir.y * g.y, dir.x * g.y + dir.y * g.x);
    }
    return sum / wsum;
}
"""
