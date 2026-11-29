package com.iji.app.ui.components

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.iji.app.data.model.Category
import com.iji.app.data.model.TransactionType
import com.iji.app.data.repository.CategoryCatalog
import com.iji.app.ui.theme.IjiIconSize
import com.iji.app.ui.theme.Radius
import com.iji.app.ui.theme.TextSecondary

/** 一级分类每行个数（与二级下拉的箭头列共用同一栅格） */
private const val PICKER_GRID_SPAN = 5

/**
 * 分类选择宫格：与「记一笔」面板同一套两级交互 —— 一级是圆形图标网格（一行 5 个，
 * 有子分类的带「···」角标），点图标后其下方原位插入带小三角的子分类下拉卡片。
 *
 * 无状态：展开态与选中值都由调用方持有（详情页「点选即关闭」、记一笔「选完统一保存」
 * 两种确认语义都套得进来）。子分类的首格是一级本身，不选子分类时就地选一级。
 */
@Composable
fun CategoryPickerGrid(
    type: TransactionType,
    selectedParentId: String,
    selectedCategoryId: String,
    expandedParentId: String?,
    onParentClick: (String) -> Unit,
    onSelectCategory: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val parents = CategoryCatalog.parentsOfType(type)
    // 收起动画期间内容不能跟着变空（否则 shrink 会闪一下）：
    // 记一份「最近展开的一级」，expandedParentId 为 null 时用它渲染、visible=false 播退场
    var lastExpandedId by remember { mutableStateOf(selectedParentId) }
    LaunchedEffect(expandedParentId) { if (expandedParentId != null) lastExpandedId = expandedParentId }
    val displayParentId = expandedParentId ?: lastExpandedId

    Column(modifier = modifier.fillMaxWidth()) {
        parents.chunked(PICKER_GRID_SPAN).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { parent ->
                    ParentCategoryCell(
                        category = parent,
                        selected = parent.id == selectedParentId,
                        hasChildren = CategoryCatalog.childrenOf(parent.id).isNotEmpty(),
                        onClick = { onParentClick(parent.id) },
                        modifier = Modifier.weight(1f),
                    )
                }
                repeat(PICKER_GRID_SPAN - row.size) { Spacer(Modifier.weight(1f)) }
            }

            // 下拉卡片插在「当前展开的一级」所在行下方，三角对准该列图标
            val expandedIdx = row.indexOfFirst { it.id == displayParentId }
            val expandedChildren = CategoryCatalog.childrenOf(displayParentId)
            AnimatedVisibility(
                visible = expandedParentId != null && expandedIdx >= 0 && expandedChildren.isNotEmpty(),
                enter = expandVertically(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMediumLow,
                    ),
                ) + fadeIn(),
                exit = shrinkVertically(
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioNoBouncy,
                        stiffness = Spring.StiffnessMedium,
                    ),
                ) + fadeOut(),
            ) {
                SubCategoryPanel(
                    items = listOf(CategoryCatalog.of(displayParentId)) + expandedChildren,
                    selectedCategoryId = selectedCategoryId,
                    onSelectCategory = onSelectCategory,
                    arrowColumn = expandedIdx.coerceAtLeast(0),
                )
            }
            Spacer(Modifier.height(4.dp))
        }
    }
}

/**
 * 一级分类格：圆形图标 + 名称。选中时圆底填充分类色、图标转白、文字染分类色；
 * 未选中只留 12% 浅色底。有子分类时右下角带「···」角标，提示可点开下拉。
 */
@Composable
private fun ParentCategoryCell(
    category: Category,
    selected: Boolean,
    hasChildren: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = Color(category.color)
    Column(
        modifier = modifier
            .clip(RoundedCornerShape(Radius.lg))
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box {
            CategoryIconImage(
                name = category.name,
                color = accent,
                size = IjiIconSize.Grid,
                selected = selected,
                categoryId = category.id,
            )
            if (hasChildren) {
                ChildrenBadge(
                    accent = accent,
                    // 贴在图标圆形底的右下角，作为小徽章（不占额外行高）
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .offset(x = 2.dp, y = 2.dp),
                )
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(
            category.name,
            style = MaterialTheme.typography.bodySmall,
            color = if (selected) accent else TextSecondary,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** 「该一级下还有二级分类」角标：胶囊浅底 + 三颗 2dp 小圆点；无子分类的一级完全不渲染 */
@Composable
private fun ChildrenBadge(accent: Color, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .clip(RoundedCornerShape(Radius.pill))
            .background(accent.copy(alpha = 0.15f))
            .padding(horizontal = 5.dp, vertical = 3.dp),
        horizontalArrangement = Arrangement.spacedBy(2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        repeat(3) {
            Box(
                modifier = Modifier
                    .size(2.dp)
                    .clip(CircleShape)
                    .background(accent),
            )
        }
    }
}

/**
 * 子分类下拉卡片：圆角浅底 + 顶部小三角（对准展开的一级图标），首格是一级本身。
 */
@Composable
private fun SubCategoryPanel(
    items: List<Category>,
    selectedCategoryId: String,
    onSelectCategory: (String) -> Unit,
    arrowColumn: Int,
) {
    val panelColor = MaterialTheme.colorScheme.surfaceVariant
    Column(modifier = Modifier.fillMaxWidth()) {
        // 三角逐列 weight(1f) 均分、居中放在展开那一列里，与一级图标的居中方式一致，
        // 屏宽怎么变都不会错位（旧写法让三角自身宽度参与分配，中心会偏）
        Row(Modifier.fillMaxWidth()) {
            repeat(PICKER_GRID_SPAN) { column ->
                Box(
                    modifier = Modifier.weight(1f),
                    contentAlignment = Alignment.Center,
                ) {
                    if (column == arrowColumn.coerceIn(0, PICKER_GRID_SPAN - 1)) {
                        Triangle(color = panelColor)
                    }
                }
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clip(RoundedCornerShape(Radius.xxl))
                .background(panelColor)
                .padding(horizontal = 10.dp, vertical = 12.dp),
        ) {
            items.chunked(PICKER_GRID_SPAN).forEach { row ->
                Row(Modifier.fillMaxWidth()) {
                    row.forEach { category ->
                        SubCategoryCell(
                            category = category,
                            selected = category.id == selectedCategoryId,
                            onClick = { onSelectCategory(category.id) },
                            modifier = Modifier.weight(1f),
                        )
                    }
                    repeat(PICKER_GRID_SPAN - row.size) { Spacer(Modifier.weight(1f)) }
                }
            }
        }
    }
}

/** 二级分类格：选中 = 分类色浅底 + 描边；未选中透明底，靠图标和文字识别 */
@Composable
private fun SubCategoryCell(
    category: Category,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val accent = Color(category.color)
    val shape = RoundedCornerShape(Radius.lg)
    Column(
        modifier = modifier
            .clip(shape)
            .background(if (selected) accent.copy(alpha = 0.12f) else Color.Transparent)
            .then(if (selected) Modifier.border(1.5.dp, accent, shape) else Modifier)
            .clickable(onClick = onClick)
            .padding(vertical = 6.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        CategoryIconImage(
            name = category.name,
            color = accent,
            size = IjiIconSize.GridChild,
            selected = selected,
            categoryId = category.id,
        )
        Spacer(Modifier.height(3.dp))
        Text(
            category.name,
            style = MaterialTheme.typography.bodySmall,
            color = if (selected) accent else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.70f),
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

/** 下拉卡片顶部的小三角：旋转 45° 的圆角方块，只露上半截尖端（下半截被卡片盖住） */
@Composable
private fun Triangle(color: Color, modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .size(10.dp)
            .rotate(45f)
            .clip(RoundedCornerShape(Radius.xs))
            .background(color),
    )
}
