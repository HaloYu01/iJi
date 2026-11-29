package com.iji.app.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.PathNode
import androidx.compose.ui.graphics.vector.group
import androidx.compose.ui.unit.dp

/**
 * miuix 图标库（0.9.4）缺少的图标：按官方 miuix-glass-icons 模块
 * （compose-miuix-ui/miuix，0.9.5-beta03）的 Glass.Regular 字形原样录入，
 * 与官方 buildHyperOSIcon 同构（视口 1333.3333、默认 28dp、scale(1,-1)+平移）。
 * 填充纯黑，实际颜色由使用处的 Icon tint 决定。
 */
object IjiIcons {

    /** «：向左双箭头（浏览过去月份时点它回到今天） */
    val JumpNext: ImageVector by lazy {
        buildGlassIcon(
            name = "IjiIcons.JumpNext",
            pathData = jumpNextPath,
            translationX = 6.6667f,
            translationY = 1042.1667f,
            autoMirror = true,
        )
    }

    /** »：向右双箭头（浏览未来月份时点它回到今天） */
    val JumpPrevious: ImageVector by lazy {
        buildGlassIcon(
            name = "IjiIcons.JumpPrevious",
            pathData = jumpPreviousPath,
            translationX = -3.8333f,
            translationY = 1042.1667f,
            autoMirror = true,
        )
    }

    /** 波形（四根高低圆角竖条）：统计页导航图标 */
    val SoundWave: ImageVector by lazy {
        buildGlassIcon(
            name = "IjiIcons.SoundWave",
            pathData = soundWavePath,
            translationX = 2.1667f,
            translationY = 1041.6667f,
            autoMirror = false,
        )
    }

    private fun buildGlassIcon(
        name: String,
        pathData: List<PathNode>,
        translationX: Float,
        translationY: Float,
        autoMirror: Boolean,
    ): ImageVector =
        ImageVector.Builder(
            name = name,
            defaultWidth = 28.0f.dp,
            defaultHeight = 28.0f.dp,
            viewportWidth = 1333.3333f,
            viewportHeight = 1333.3333f,
            autoMirror = autoMirror,
        ).apply {
            group(scaleX = 1f, scaleY = -1f, translationX = translationX, translationY = translationY) {
                addPath(
                    pathData = pathData,
                    fill = SolidColor(Color.Black),
                    fillAlpha = 1f,
                    pathFillType = PathFillType.NonZero,
                )
            }
        }.build()

    private val jumpNextPath: List<PathNode> = listOf(
        PathNode.MoveTo(242f, 360f),
        PathNode.LineTo(668f, -66f),
        PathNode.QuadTo(678f, -76f, 689f, -76f),
        PathNode.QuadTo(700f, -76f, 710f, -66f),
        PathNode.LineTo(729f, -48f),
        PathNode.QuadTo(740f, -38f, 740f, -27f),
        PathNode.QuadTo(740f, -16f, 730f, -6f),
        PathNode.LineTo(343f, 381f),
        PathNode.LineTo(717f, 755f),
        PathNode.QuadTo(727f, 765f, 727f, 776f),
        PathNode.QuadTo(727f, 787f, 717f, 797f),
        PathNode.LineTo(699f, 816f),
        PathNode.QuadTo(689f, 827f, 678f, 827f),
        PathNode.QuadTo(667f, 827f, 657f, 817f),
        PathNode.LineTo(242f, 402f),
        PathNode.QuadTo(232f, 392f, 232f, 381.5f),
        PathNode.QuadTo(232f, 371f, 242f, 360f),
        PathNode.Close,
        PathNode.MoveTo(590f, 360f),
        PathNode.LineTo(1016f, -66f),
        PathNode.QuadTo(1026f, -76f, 1037f, -76f),
        PathNode.QuadTo(1048f, -76f, 1058f, -66f),
        PathNode.LineTo(1077f, -48f),
        PathNode.QuadTo(1088f, -38f, 1088f, -27f),
        PathNode.QuadTo(1088f, -16f, 1078f, -6f),
        PathNode.LineTo(691f, 381f),
        PathNode.LineTo(1065f, 755f),
        PathNode.QuadTo(1075f, 765f, 1075f, 776f),
        PathNode.QuadTo(1075f, 787f, 1065f, 797f),
        PathNode.LineTo(1047f, 816f),
        PathNode.QuadTo(1037f, 827f, 1026f, 827f),
        PathNode.QuadTo(1015f, 827f, 1005f, 817f),
        PathNode.LineTo(590f, 402f),
        PathNode.QuadTo(580f, 392f, 580f, 381.5f),
        PathNode.QuadTo(580f, 371f, 590f, 360f),
        PathNode.Close,
    )

    private val jumpPreviousPath: List<PathNode> = listOf(
        PathNode.MoveTo(631f, 816f),
        PathNode.LineTo(613f, 797f),
        PathNode.QuadTo(603f, 787f, 603f, 776f),
        PathNode.QuadTo(603f, 765f, 613f, 755f),
        PathNode.LineTo(987f, 381f),
        PathNode.LineTo(600f, -6f),
        PathNode.QuadTo(590f, -16f, 590f, -27f),
        PathNode.QuadTo(590f, -38f, 601f, -48f),
        PathNode.LineTo(620f, -66f),
        PathNode.QuadTo(631f, -76f, 641.5f, -76f),
        PathNode.QuadTo(652f, -76f, 662f, -66f),
        PathNode.LineTo(1088f, 360f),
        PathNode.QuadTo(1099f, 371f, 1099f, 381.5f),
        PathNode.QuadTo(1099f, 392f, 1088f, 402f),
        PathNode.LineTo(673f, 817f),
        PathNode.QuadTo(663f, 827f, 652f, 827f),
        PathNode.QuadTo(641f, 827f, 631f, 816f),
        PathNode.Close,
        PathNode.MoveTo(283f, 816f),
        PathNode.LineTo(265f, 797f),
        PathNode.QuadTo(255f, 787f, 255f, 776f),
        PathNode.QuadTo(255f, 765f, 265f, 755f),
        PathNode.LineTo(639f, 381f),
        PathNode.LineTo(252f, -6f),
        PathNode.QuadTo(242f, -16f, 242f, -27f),
        PathNode.QuadTo(242f, -38f, 253f, -48f),
        PathNode.LineTo(272f, -66f),
        PathNode.QuadTo(283f, -76f, 293.5f, -76f),
        PathNode.QuadTo(304f, -76f, 314f, -66f),
        PathNode.LineTo(740f, 360f),
        PathNode.QuadTo(751f, 371f, 751f, 381.5f),
        PathNode.QuadTo(751f, 392f, 740f, 402f),
        PathNode.LineTo(325f, 817f),
        PathNode.QuadTo(315f, 827f, 304f, 827f),
        PathNode.QuadTo(293f, 827f, 283f, 816f),
        PathNode.Close,
    )

    private val soundWavePath: List<PathNode> = listOf(
        PathNode.MoveTo(608f, 36f),
        PathNode.VerticalTo(713f),
        PathNode.QuadTo(608f, 758f, 591.5f, 776f),
        PathNode.QuadTo(575f, 794f, 539f, 794f),
        PathNode.HorizontalTo(524f),
        PathNode.QuadTo(486f, 794f, 470f, 774f),
        PathNode.QuadTo(454f, 754f, 454f, 713f),
        PathNode.VerticalTo(36f),
        PathNode.QuadTo(454f, -3f, 470.5f, -23.5f),
        PathNode.QuadTo(487f, -44f, 524f, -44f),
        PathNode.HorizontalTo(539f),
        PathNode.QuadTo(577f, -44f, 592.5f, -24.5f),
        PathNode.QuadTo(608f, -5f, 608f, 36f),
        PathNode.Close,
        PathNode.MoveTo(338f, 36f),
        PathNode.VerticalTo(364f),
        PathNode.QuadTo(338f, 409f, 321.5f, 427f),
        PathNode.QuadTo(305f, 445f, 269f, 445f),
        PathNode.HorizontalTo(254f),
        PathNode.QuadTo(216f, 445f, 200f, 425f),
        PathNode.QuadTo(184f, 405f, 184f, 364f),
        PathNode.VerticalTo(36f),
        PathNode.QuadTo(184f, -3f, 200.5f, -23.5f),
        PathNode.QuadTo(217f, -44f, 254f, -44f),
        PathNode.HorizontalTo(269f),
        PathNode.QuadTo(307f, -44f, 322.5f, -24.5f),
        PathNode.QuadTo(338f, -5f, 338f, 36f),
        PathNode.Close,
        PathNode.MoveTo(875f, 36f),
        PathNode.VerticalTo(232f),
        PathNode.QuadTo(875f, 277f, 858.5f, 295f),
        PathNode.QuadTo(842f, 313f, 806f, 313f),
        PathNode.HorizontalTo(791f),
        PathNode.QuadTo(753f, 313f, 737f, 293f),
        PathNode.QuadTo(721f, 273f, 721f, 232f),
        PathNode.VerticalTo(36f),
        PathNode.QuadTo(721f, -3f, 737.5f, -23.5f),
        PathNode.QuadTo(754f, -44f, 791f, -44f),
        PathNode.HorizontalTo(806f),
        PathNode.QuadTo(844f, -44f, 859.5f, -24.5f),
        PathNode.QuadTo(875f, -5f, 875f, 36f),
        PathNode.Close,
        PathNode.MoveTo(1145f, 36f),
        PathNode.VerticalTo(434f),
        PathNode.QuadTo(1145f, 479f, 1128.5f, 497f),
        PathNode.QuadTo(1112f, 515f, 1076f, 515f),
        PathNode.HorizontalTo(1061f),
        PathNode.QuadTo(1023f, 515f, 1007f, 495f),
        PathNode.QuadTo(991f, 475f, 991f, 434f),
        PathNode.VerticalTo(36f),
        PathNode.QuadTo(991f, -3f, 1007.5f, -23.5f),
        PathNode.QuadTo(1024f, -44f, 1061f, -44f),
        PathNode.HorizontalTo(1076f),
        PathNode.QuadTo(1114f, -44f, 1129.5f, -24.5f),
        PathNode.QuadTo(1145f, -5f, 1145f, 36f),
        PathNode.Close,
    )
}
