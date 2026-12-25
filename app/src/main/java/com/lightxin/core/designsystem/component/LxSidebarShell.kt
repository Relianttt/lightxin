package com.lightxin.core.designsystem.component

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.ViewSidebar
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lightxin.core.designsystem.theme.LxAccent
import com.lightxin.core.designsystem.theme.LxHairline
import com.lightxin.core.designsystem.theme.LxMotion
import com.lightxin.core.designsystem.theme.LxRadiusControl
import com.lightxin.core.designsystem.theme.LxSidebarSurface
import com.lightxin.core.designsystem.theme.LxText
import com.lightxin.core.designsystem.theme.LxTextMuted
import com.lightxin.core.designsystem.theme.LxTextSecondary
import com.lightxin.core.designsystem.theme.LxTintStrong
import com.lightxin.core.designsystem.theme.lxPressable

data class LxSidebarItem(
    val label: String,
    val icon: ImageVector,
)

private val SidebarExpandedWidth = 200.dp
private val SidebarCollapsedWidth = 72.dp
private val SidebarItemHeight = 44.dp
private val SidebarItemSpacing = 4.dp

/**
 * 宽屏常驻可折叠侧边栏：纯实色暖纸/暖墨底 + 右侧 0.5dp 细边，不使用毛玻璃或重阴影。
 */
@Composable
fun LxSidebar(
    items: List<LxSidebarItem>,
    selectedIndex: Int,
    expanded: Boolean,
    onToggleExpanded: () -> Unit,
    onSelect: (Int) -> Unit,
    modifier: Modifier = Modifier,
) {
    val sidebarWidth by animateDpAsState(
        targetValue = if (expanded) SidebarExpandedWidth else SidebarCollapsedWidth,
        animationSpec = tween(LxMotion.StateMs, easing = LxMotion.EaseInOut),
        label = "lxSidebarWidth",
    )

    Row(
        modifier = modifier
            .width(sidebarWidth)
            .fillMaxHeight()
            .background(LxSidebarSurface),
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .windowInsetsPadding(WindowInsets.safeDrawing.only(WindowInsetsSides.Vertical + WindowInsetsSides.Start))
                .padding(horizontal = if (expanded) 10.dp else 8.dp, vertical = 12.dp),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Box(
                modifier = Modifier
                    .padding(start = if (expanded) 4.dp else 0.dp, bottom = 10.dp)
                    .align(if (expanded) Alignment.Start else Alignment.CenterHorizontally)
                    .size(40.dp)
                    .clip(RoundedCornerShape(LxRadiusControl))
                    .lxPressable(
                        role = Role.Button,
                        shape = RoundedCornerShape(LxRadiusControl),
                        onClick = onToggleExpanded,
                    ),
                contentAlignment = Alignment.Center,
            ) {
                Icon(
                    imageVector = Icons.Outlined.ViewSidebar,
                    contentDescription = if (expanded) "收起导航栏" else "展开导航栏",
                    tint = LxTextSecondary,
                    modifier = Modifier.size(20.dp),
                )
            }

            if (items.isNotEmpty()) {
                val clampedIndex = selectedIndex.coerceIn(0, items.lastIndex)
                val highlightOffsetY by animateDpAsState(
                    targetValue = (SidebarItemHeight + SidebarItemSpacing) * clampedIndex,
                    animationSpec = spring(dampingRatio = 1f, stiffness = LxMotion.MoveStiffness),
                    label = "lxSidebarHighlightY",
                )
                val itemShape = RoundedCornerShape(LxRadiusControl)
                Box(modifier = Modifier.fillMaxWidth()) {
                    // 选中底色阴影 + 左侧橙色竖条作为一体平滑纵向滑移
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .offset { IntOffset(0, highlightOffsetY.roundToPx()) }
                            .height(SidebarItemHeight)
                            .clip(itemShape)
                            .background(LxTintStrong),
                    ) {
                        Box(
                            modifier = Modifier
                                .align(Alignment.CenterStart)
                                .padding(start = 2.dp)
                                .width(3.dp)
                                .height(18.dp)
                                .clip(RoundedCornerShape(99.dp))
                                .background(LxAccent),
                        )
                    }
                    Column(
                        modifier = Modifier.fillMaxWidth(),
                        verticalArrangement = Arrangement.spacedBy(SidebarItemSpacing),
                    ) {
                        items.forEachIndexed { index, item ->
                            SidebarNavButton(
                                item = item,
                                selected = index == clampedIndex,
                                expanded = expanded,
                                onClick = { onSelect(index) },
                            )
                        }
                    }
                }
            }
        }

        Box(
            modifier = Modifier
                .width(0.5.dp)
                .fillMaxHeight()
                .background(LxHairline),
        )
    }
}

@Composable
private fun SidebarNavButton(
    item: LxSidebarItem,
    selected: Boolean,
    expanded: Boolean,
    onClick: () -> Unit,
) {
    val shape = RoundedCornerShape(LxRadiusControl)
    val iconColor by animateColorAsState(
        targetValue = if (selected) LxAccent else LxTextMuted,
        animationSpec = LxMotion.ColorSpring,
        label = "lxSidebarIconColor",
    )
    val textColor by animateColorAsState(
        targetValue = if (selected) LxText else LxTextMuted,
        animationSpec = LxMotion.ColorSpring,
        label = "lxSidebarTextColor",
    )

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(SidebarItemHeight)
            .clip(shape)
            .lxPressable(role = Role.Tab, shape = shape, onClick = onClick),
        contentAlignment = if (expanded) Alignment.CenterStart else Alignment.Center,
    ) {
        if (expanded) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(
                    imageVector = item.icon,
                    contentDescription = item.label,
                    tint = iconColor,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(Modifier.width(12.dp))
                Text(
                    text = item.label,
                    fontSize = 14.sp,
                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                    color = textColor,
                    maxLines = 1,
                    softWrap = false,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        } else {
            Icon(
                imageVector = item.icon,
                contentDescription = item.label,
                tint = iconColor,
                modifier = Modifier.size(20.dp),
            )
        }
    }
}
