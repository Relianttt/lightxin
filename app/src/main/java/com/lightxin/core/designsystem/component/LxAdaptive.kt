package com.lightxin.core.designsystem.component

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.material3.ScaffoldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.lightxin.core.designsystem.theme.LxCanvas

/** Material 3 窗口宽度断点：基于当前容器可用宽度实时计算。 */
enum class LxWindowWidthClass {
    Compact,
    Medium,
    Expanded,
    ;

    val useSidebar: Boolean get() = this != Compact
    val supportsTwoPane: Boolean get() = this == Expanded

    companion object {
        val MediumMinWidth: Dp = 600.dp
        val ExpandedMinWidth: Dp = 840.dp

        fun fromWidth(width: Dp): LxWindowWidthClass = when {
            width < MediumMinWidth -> Compact
            width < ExpandedMinWidth -> Medium
            else -> Expanded
        }
    }
}

val LocalLxWindowWidthClass = staticCompositionLocalOf { LxWindowWidthClass.Compact }

/** 标记当前内容是否嵌入在双栏右侧 `LxPaneContainer` 大卡内。 */
val LocalInDetailPane = staticCompositionLocalOf { false }

/** 嵌入式右栏透出外层异色容器底，独立页面保持 `LxCanvas`。 */
@Composable
fun lxScreenContainerColor(): Color =
    if (LocalInDetailPane.current) Color.Transparent else LxCanvas

/** 嵌入式右栏由外层容器统一吃掉系统栏安全区，内部清零避免重复留白。 */
@Composable
fun lxScreenWindowInsets(): WindowInsets =
    if (LocalInDetailPane.current) WindowInsets(0) else ScaffoldDefaults.contentWindowInsets
