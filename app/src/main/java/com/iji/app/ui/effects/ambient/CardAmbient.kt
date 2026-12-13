/**
 * 身份卡常驻光影：静态玻璃受光氛围——左上主光、右下内投影、一条斜向反光带，
 * 顶缘再加一圈细亮线勾出受光面。纯 drawWithContent 渐变，无 shader、无动画帧循环，
 * 全机型可用；参数即观感，调 alpha 即调浓淡。
 */
package com.iji.app.ui.effects.ambient

import androidx.compose.runtime.Stable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.node.DrawModifierNode
import androidx.compose.ui.node.ModifierNodeElement
import androidx.compose.ui.unit.Dp

/**
 * 常驻光影氛围：内容画完后叠加静态明暗层，[cornerRadius] 用于把光影裁进卡片圆角。
 */
@Stable
fun Modifier.cardAmbient(cornerRadius: Dp): Modifier =
    this then CardAmbientElement(cornerRadius)

private data class CardAmbientElement(
    val radius: Dp,
) : ModifierNodeElement<CardAmbientNode>() {
    override fun create(): CardAmbientNode = CardAmbientNode(radius)
    override fun update(node: CardAmbientNode) {
        node.radius = radius
    }
}

private class CardAmbientNode(
    var radius: Dp,
) : Modifier.Node(), DrawModifierNode {

    override fun ContentDrawScope.draw() {
        drawContent()
        val w = size.width
        val h = size.height
        val clip = Path().apply {
            addRoundRect(RoundRect(0f, 0f, w, h, CornerRadius(radius.toPx())))
        }
        clipPath(clip) {
            // 主光：左上角受光面，向右下衰减
            drawRect(
                brush = Brush.linearGradient(
                    0f to Color.White.copy(alpha = 0.18f),
                    0.45f to Color.White.copy(alpha = 0.06f),
                    0.70f to Color.Transparent,
                    start = Offset(0f, 0f),
                    end = Offset(w * 0.95f, h * 1.05f),
                ),
            )
            // 反光带：斜向窄高光，玻璃反光条
            drawRect(
                brush = Brush.linearGradient(
                    0.44f to Color.Transparent,
                    0.50f to Color.White.copy(alpha = 0.12f),
                    0.56f to Color.Transparent,
                    start = Offset(0f, h * 0.25f),
                    end = Offset(w, h * 0.85f),
                ),
            )
            // 内投影：右下角压暗，与主光形成对角明暗
            drawRect(
                brush = Brush.linearGradient(
                    0.60f to Color.Transparent,
                    1f to Color.Black.copy(alpha = 0.12f),
                    start = Offset(w * 0.2f, 0f),
                    end = Offset(w, h),
                ),
            )
            // 四周轮廓光：同一光源方向的边缘描边——左上缘亮（白 50%）、
            // 中段过渡、右下缘转暗（黑 22%），整圈连续渐变，四周都有光感
            drawOutline(
                outline = Outline.Rounded(
                    RoundRect(0f, 0f, w, h, CornerRadius(radius.toPx())),
                ),
                brush = Brush.linearGradient(
                    0f to Color.White.copy(alpha = 0.50f),
                    0.45f to Color.Transparent,
                    0.72f to Color.Black.copy(alpha = 0.10f),
                    1f to Color.Black.copy(alpha = 0.22f),
                    start = Offset(0f, 0f),
                    end = Offset(w, h),
                ),
                style = Stroke(width = radius.toPx() * 0.075f),
            )
        }
    }
}
