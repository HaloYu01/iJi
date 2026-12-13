package com.iji.app.ui.effects

import androidx.compose.ui.graphics.GraphicsLayerScope
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.unit.Density
import com.kyant.backdrop.Backdrop
import top.yukonga.miuix.kmp.blur.Backdrop as MiuixBlurBackdrop

/**
 * 内嵌 backdrop（com.kyant）→ miuix-blur（top.yukonga.miuix.kmp.blur）的类型桥接。
 *
 * 项目 glass 链路用内嵌 com.kyant.backdrop，纹理模糊（textureBlur）来自 miuix-blur artifact，
 * 两者 Backdrop 是同名不同包的两套类型。此适配器把前者包成后者，
 * 让「光晕采样层（LayerBackdrop）→ 卡片纹理模糊」能直接对接（NexioSchedule 同管线）。
 * downscaleFactor 参数内嵌版没有，丢弃（内嵌录制已按自身密度处理）。
 */
fun Backdrop.asMiuixBlurBackdrop(): MiuixBlurBackdrop {
    val source = this
    return object : MiuixBlurBackdrop {
        override val isCoordinatesDependent: Boolean
            get() = source.isCoordinatesDependent

        override fun DrawScope.drawBackdrop(
            density: Density,
            coordinates: LayoutCoordinates?,
            layerBlock: (GraphicsLayerScope.() -> Unit)?,
            downscaleFactor: Int,
        ) {
            with(source) { drawBackdrop(density, coordinates, layerBlock) }
        }
    }
}
