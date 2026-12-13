// 底部弹层的液态玻璃容器面（NexioSchedule BlurBottomSheet 同款特效）。
//
// Miuix 0.9.4 的 OverlayBottomSheet 还没有 surface 替换参数（0.9.5+ 才加入），玻璃
// 画在 sheet 根 modifier 上：调用方传 `backgroundColor = Color.Transparent` 让位，
// 材质在根节点先画，位于拖拽把手 / 头部 / 内容之下；弹层的入场、下滑关闭与预测
// 返回位移动画都在外层 graphicsLayer 里，drawBackdrop 的采样坐标自动跟随。
//
// 玻璃配方与 IjiDialog 的弹窗卡片（DialogContentLayout 移植件）同源：
// vibrancy + 弹窗档采样模糊 + chrome 折射 + 顶部描边光 + 低不透明度染色。
// 顶部两角连续曲率（G2）、底部直角贴屏，与 Miuix 弹层默认几何一致。
//
// 描边光与弹窗的整圈描边不同：NexioSchedule 弹层只有顶边与两角弧有光，两侧直边
// 无光（见 SheetTopEdgeLightNode）。

package com.iji.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.PaintingStyle
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.node.invalidateDraw
import androidx.compose.ui.node.requireGraphicsContext
import androidx.compose.ui.platform.InspectorInfo
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.iji.app.ui.components.dialog.LocalChromeLensEnabled
import com.iji.app.ui.components.dialog.LocalGlassDialogBlurDp
import com.iji.app.ui.components.dialog.LocalMaterialNoneEnabled
import com.iji.app.ui.components.dialog.LocalScreenCornerRadius
import com.iji.app.ui.components.dialog.getRoundedCorner
import com.iji.app.ui.components.dialog.rememberMaterialEdgeLight
import com.iji.app.ui.effects.edgelight.EdgeLight
import com.iji.app.ui.effects.edgelight.clipOutline
import com.iji.app.ui.util.isAppDarkTheme
import com.kyant.backdrop.Backdrop
import com.kyant.backdrop.BackdropEffectScope
import com.kyant.backdrop.drawBackdrop
import com.kyant.backdrop.effects.blur
import com.kyant.backdrop.effects.lens
import com.kyant.backdrop.effects.vibrancy
import com.kyant.backdrop.isRenderEffectSupported
import com.kyant.capsule.AbsoluteContinuousRoundedRectangle
import top.yukonga.miuix.kmp.layout.BottomSheetDefaults
import top.yukonga.miuix.kmp.squircle.squircleSurface
import kotlin.math.ceil

/** 面板类玻璃的折射参数：与弹窗玻璃（DialogContentLayout）同档 */
private val SheetLensRadius = 6.dp
private val SheetLensFocal = 36.dp

/**
 * 弹层容器的液态玻璃面。挂在 [top.yukonga.miuix.kmp.overlay.OverlayBottomSheet] 的
 * `modifier` 上（落在 Miuix 实色底之前），配合 `backgroundColor = Color.Transparent` 使用；
 * 无材质降级时由这里回画 Miuix 原生实色底，两种模式下外观几何一致。
 *
 * @param backdrop 全页采样层（AppRoot 注入的 [com.iji.app.ui.effects.glass.LocalAppBackdrop]），
 *   null 直接走实色降级
 * @param cornerRadius 显式圆角；null（默认）按 NexioSchedule 口径随设备屏幕圆角——
 *   优先 [com.iji.app.ui.components.dialog.LocalScreenCornerRadius]，回退系统资源探测，
 *   仍取不到退 0（不做假圆角）
 * @param backgroundColor 弹层名义底色（默认与 Miuix 弹层底色一致）：玻璃态作染色基色，
 *   降级态作实色填充；注意 OverlayBottomSheet 本身的 backgroundColor 要另传
 *   `Color.Transparent` 让位给这里的玻璃面
 */
@Composable
fun Modifier.ijiGlassSheetSurface(
    backdrop: Backdrop?,
    cornerRadius: Dp? = null,
    backgroundColor: Color = BottomSheetDefaults.backgroundColor(),
): Modifier {
    val radius = cornerRadius ?: (LocalScreenCornerRadius.current ?: getRoundedCorner())
    val shape = AbsoluteContinuousRoundedRectangle(
        topLeft = radius,
        topRight = radius,
        bottomRight = 0.dp,
        bottomLeft = 0.dp,
    )
    // 与弹窗玻璃同判据：无采样层 / RenderEffect 不可用 / 「降低动态效果」→ 实色底
    val glassActive = backdrop != null &&
        isRenderEffectSupported() &&
        !LocalMaterialNoneEnabled.current
    if (!glassActive) {
        return squircleSurface(
            color = backgroundColor,
            topStart = radius,
            topEnd = radius,
            bottomEnd = 0.dp,
            bottomStart = 0.dp,
        )
    }
    val isDark = isAppDarkTheme()
    val blurRadius = LocalGlassDialogBlurDp.current
    val chromeLens = LocalChromeLensEnabled.current
    val tint = backgroundColor.copy(alpha = if (isDark) 0.87f else 0.78f)
    // drawBackdrop 的 shape / effects lambda 按引用比较，remember 固定避免采样层重录
    val shapeBlock: () -> Shape = remember(shape) { { shape } }
    val glassEffects: BackdropEffectScope.() -> Unit = remember(blurRadius, chromeLens) {
        {
            vibrancy()
            blur(blurRadius.dp.toPx())
            if (chromeLens) lens(SheetLensRadius.toPx(), SheetLensFocal.toPx())
        }
    }
    val materialLight = rememberMaterialEdgeLight(baseColor = backgroundColor)
    return this
        .drawBackdrop(
            backdrop = backdrop,
            shape = shapeBlock,
            effects = glassEffects,
            highlight = null,
        )
        .background(tint, shape)
        .sheetTopEdgeLight(shape = shape, light = { materialLight }, bandHeight = radius)
}

// ── 顶部描边光 ──
// NexioSchedule 弹层的边缘光只在顶边与两角弧上，两侧直边无光：整圈描边光会把左右直边
// 也点亮。这里描完整轮廓，但把绘制裁到顶部圆角切线高度（bandHeight = 顶部圆角）以内——
// 顶边与角弧在内侧留下光带，切点以下自然消失；描边语义（裁内半侧 + BlurMaskFilter +
// layer 缓存）与公共 EdgeLightNode 保持一致，参数直接复用材质描边光的配置。

private class SheetTopEdgeLightElement(
    var shape: Shape,
    var light: () -> EdgeLight?,
    var bandHeight: Dp,
) : ModifierNodeElement<SheetTopEdgeLightNode>() {
    override fun create(): SheetTopEdgeLightNode =
        SheetTopEdgeLightNode(shape, light, bandHeight)

    override fun update(node: SheetTopEdgeLightNode) {
        node.shape = shape
        node.light = light
        node.bandHeight = bandHeight
        node.invalidateParams()
    }

    override fun InspectorInfo.inspectableProperties() {
        name = "sheetTopEdgeLight"
        properties["shape"] = shape
        properties["bandHeight"] = bandHeight
    }

    override fun equals(other: Any?): Boolean {
        if (this === other) return true
        if (other !is SheetTopEdgeLightElement) return false
        return shape == other.shape && light == other.light && bandHeight == other.bandHeight
    }

    override fun hashCode(): Int {
        var result = shape.hashCode()
        result = 31 * result + light.hashCode()
        result = 31 * result + bandHeight.hashCode()
        return result
    }
}

private class SheetTopEdgeLightNode(
    var shape: Shape,
    var light: () -> EdgeLight?,
    var bandHeight: Dp,
) : DrawModifierNode, Modifier.Node() {

    override val shouldAutoInvalidate: Boolean = false

    private var layer: GraphicsLayer? = null
    private val paint = Paint().apply { style = PaintingStyle.Stroke }
    private var blurFilter: android.graphics.BlurMaskFilter? = null
    private var cachedBlurPx: Float = -1f

    private var cachedOutline: Outline? = null
    private var cachedOutlineShape: Any? = null
    private var cachedOutlineSize: Size? = null
    private var cachedOutlineLayoutDirection: androidx.compose.ui.unit.LayoutDirection? = null

    private var recordedSize: Size? = null
    private var recordedStroke: Float = -1f
    private var recordedColor: Color? = null
    private var recordedIntensity: Float = -1f
    private var recordedBlendMode: BlendMode? = null
    private var recordedOutlineHash: Int = 0
    private var recordedBand: Dp? = null
    private var needsRecord = true

    fun invalidateParams() {
        cachedOutline = null
        cachedOutlineShape = null
        cachedOutlineSize = null
        cachedOutlineLayoutDirection = null
        needsRecord = true
        invalidateDraw()
    }

    override fun ContentDrawScope.draw() {
        drawContent()

        val light = light() ?: return
        if (light.width.value <= 0f) return
        val graphicsLayer = layer ?: return

        // outline 只在 (shape, size, layoutDirection) 变化时重建
        val outline =
            if (cachedOutline != null &&
                cachedOutlineShape === shape &&
                cachedOutlineSize == size &&
                cachedOutlineLayoutDirection == layoutDirection
            ) {
                cachedOutline!!
            } else {
                shape.createOutline(size, layoutDirection, this).also {
                    cachedOutlineShape = shape
                    cachedOutlineSize = size
                    cachedOutlineLayoutDirection = layoutDirection
                    cachedOutline = it
                }
            }

        val strokePx = ceil(light.width.toPx().coerceAtMost(size.minDimension / 2f)) * 2f
        val blurPx = light.blurRadius.toPx()
        if (cachedBlurPx != blurPx) {
            cachedBlurPx = blurPx
            blurFilter = if (blurPx > 0f) {
                android.graphics.BlurMaskFilter(blurPx, android.graphics.BlurMaskFilter.Blur.NORMAL)
            } else {
                null
            }
        }
        paint.color = light.style.color
        paint.strokeWidth = strokePx
        paint.asFrameworkPaint().maskFilter = blurFilter

        val paramsChanged = recordedSize != size ||
            recordedStroke != strokePx ||
            recordedColor != light.style.color ||
            recordedIntensity != light.intensity ||
            recordedBlendMode != light.style.blendMode ||
            recordedOutlineHash != outline.hashCode() ||
            recordedBand != bandHeight ||
            needsRecord
        if (paramsChanged) {
            recordedSize = size
            recordedStroke = strokePx
            recordedColor = light.style.color
            recordedIntensity = light.intensity
            recordedBlendMode = light.style.blendMode
            recordedOutlineHash = outline.hashCode()
            recordedBand = bandHeight
            needsRecord = false

            // +2px 外扩给模糊溢出留位（与公共 EdgeLightNode 同手法）
            val safeSize = IntSize(ceil(size.width).toInt() + 2, ceil(size.height).toInt() + 2)
            val nodeWidth = size.width
            val bandPx = bandHeight.toPx()
            graphicsLayer.record(safeSize) {
                translate(1f, 1f) {
                    val canvas = drawContext.canvas
                    canvas.save()
                    // 先裁到轮廓内半侧（与整圈描边光同语义），再裁到顶部亮带
                    canvas.clipOutline(outline, null)
                    canvas.clipRect(0f, 0f, nodeWidth, bandPx)
                    canvas.drawOutline(outline, paint)
                    canvas.restore()
                }
            }
        }

        graphicsLayer.alpha = light.intensity
        graphicsLayer.blendMode = light.style.blendMode
        translate(-1f, -1f) {
            drawLayer(graphicsLayer)
        }
    }

    override fun onAttach() {
        layer = requireGraphicsContext().createGraphicsLayer()
    }

    override fun onDetach() {
        layer?.let(requireGraphicsContext()::releaseGraphicsLayer)
        layer = null
        blurFilter = null
        needsRecord = true
    }
}

/** 顶部亮带描边光：只描顶边与两角弧，切点（bandHeight）以下不画。私有于本文件。 */
private fun Modifier.sheetTopEdgeLight(
    shape: Shape,
    light: () -> EdgeLight?,
    bandHeight: Dp,
): Modifier = this.then(
    SheetTopEdgeLightElement(shape = shape, light = light, bandHeight = bandHeight)
)
