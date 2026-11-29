package com.iji.app.ui.components

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier

/**
 * 分段选择器下方内容的切换容器：纯交叉淡化。
 * content 必须对任意 option 都可独立组合；内容由 viewModel 派生的页面用 [IjiSegmentedArrival]。
 */
@Composable
fun <T> IjiSegmentedContent(
    options: List<T>,
    selected: T,
    modifier: Modifier = Modifier,
    content: @Composable (T) -> Unit,
) {
    val selectedIndex = options.indexOf(selected).coerceAtLeast(0)
    AnimatedContent(
        targetState = selectedIndex,
        modifier = modifier,
        transitionSpec = {
            fadeIn(tween(220)) togetherWith fadeOut(tween(180))
        },
        label = "ijiSegmentedContent",
    ) { index ->
        Box(Modifier.fillMaxSize()) {
            options.getOrNull(index)?.let { content(it) }
        }
    }
}

/**
 * 「到达」容器：内容由 viewModel 派生、切段瞬间旧段数据已不存在时用。
 * 过渡期两份渲染的都是当前数据（像素对齐），旧内容垫底、新内容淡入——
 * 提前撤旧会闪空白，看起来像刷新。
 */
@Composable
fun <T> IjiSegmentedArrival(
    options: List<T>,
    selected: T,
    modifier: Modifier = Modifier,
    content: @Composable () -> Unit,
) {
    val selectedIndex = options.indexOf(selected).coerceAtLeast(0)
    AnimatedContent(
        targetState = selectedIndex,
        modifier = modifier,
        transitionSpec = {
            fadeIn(tween(220)) togetherWith fadeOut(tween(220, delayMillis = 220))
        },
        label = "ijiSegmentedArrival",
    ) { _ ->
        Box(Modifier.fillMaxSize()) { content() }
    }
}
