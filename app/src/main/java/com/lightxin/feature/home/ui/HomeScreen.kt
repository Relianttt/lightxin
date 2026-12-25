package com.lightxin.feature.home.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CalendarMonth
import androidx.compose.material.icons.outlined.Home
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.currentStateAsState
import androidx.navigation.NavHostController
import com.lightxin.core.designsystem.component.LocalLxWindowWidthClass
import com.lightxin.core.designsystem.component.LxDialog
import com.lightxin.core.designsystem.component.LxDialogConfirmTone
import com.lightxin.core.designsystem.theme.LxMotion
import com.lightxin.core.designsystem.theme.LxInkFaint
import com.lightxin.core.designsystem.theme.LxSand
import com.lightxin.core.designsystem.theme.LxInkMuted
import com.lightxin.core.designsystem.theme.LxParchment
import com.lightxin.core.designsystem.theme.LxTerra
import com.lightxin.feature.schedule.ui.ScheduleScreen
import com.lightxin.navigation.Routes

private data class TabItem(
    val label: String,
    val icon: ImageVector,
)

// 全部线性图标：选中态靠陶土色 + 加粗区分，不切换 Filled 版本，
// 避免顶部 Newsreader 衬线与底部 Material filled 的视觉冲突。
private val tabs = listOf(
    TabItem("首页", Icons.Outlined.Home),
    TabItem("课程表", Icons.Outlined.CalendarMonth),
    TabItem("我的", Icons.Outlined.Person),
)

@Composable
fun HomeScreen(
    navController: NavHostController,
    homeViewModel: HomeViewModel = hiltViewModel(),
    updatePromptViewModel: UpdatePromptViewModel = hiltViewModel(),
    onRelogin: () -> Unit = {},
    selectedTab: Int = 0,
    onSelectTab: ((Int) -> Unit)? = null,
) {
    var localSelectedTab by rememberSaveable { mutableIntStateOf(selectedTab) }
    val activeTab = if (onSelectTab != null) selectedTab else localSelectedTab
    val setActiveTab: (Int) -> Unit = onSelectTab ?: { localSelectedTab = it }
    val useSidebar = LocalLxWindowWidthClass.current.useSidebar
    var cardsEntered by rememberSaveable { mutableStateOf(false) }

    // ── 更新弹窗 ──
    UpdateDialog(updatePromptViewModel)

    Scaffold(
        containerColor = MaterialTheme.colorScheme.background,
        bottomBar = {
            if (!useSidebar) {
                NavigationBar(
                    containerColor = LxParchment.copy(alpha = 0.92f),
                ) {
                    tabs.forEachIndexed { index, tab ->
                        val selected = activeTab == index
                        NavigationBarItem(
                            selected = selected,
                            onClick = { setActiveTab(index) },
                            icon = { Icon(tab.icon, contentDescription = tab.label) },
                            label = {
                                Text(
                                    tab.label,
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
                                )
                            },
                            colors = NavigationBarItemDefaults.colors(
                                selectedIconColor = MaterialTheme.colorScheme.primary,
                                selectedTextColor = MaterialTheme.colorScheme.primary,
                                unselectedIconColor = LxInkFaint,
                                unselectedTextColor = LxInkFaint,
                                indicatorColor = LxSand,
                            ),
                        )
                    }
                }
            }
        },
    ) { padding ->
        // 宽屏侧栏下采用 60ms 错峰淡入 + 轻上浮；手机底部 Tab 保持按顺序左右推移
        val tabShiftPx = with(LocalDensity.current) { LxMotion.EnterShiftDp.roundToPx() }
        AnimatedContent(
            targetState = activeTab,
            transitionSpec = {
                if (useSidebar) {
                    (fadeIn(LxMotion.enter(LxMotion.PaneEnterMs, delayMs = LxMotion.ContentDelayMs)) +
                        slideInVertically(LxMotion.enter(LxMotion.PaneEnterMs, delayMs = LxMotion.ContentDelayMs)) { tabShiftPx })
                        .togetherWith(fadeOut(LxMotion.exit(LxMotion.PaneExitMs)))
                } else {
                    val direction = if (targetState > initialState) 1 else -1
                    slideInHorizontally(LxMotion.pageSlide()) { it * direction }
                        .togetherWith(slideOutHorizontally(LxMotion.pageSlide()) { -it * direction })
                }
            },
            label = "tab_content",
        ) { tab ->
            when (tab) {
                0 -> HomeDashboard(
                    viewModel = homeViewModel,
                    modifier = Modifier.padding(padding),
                    navController = navController,
                    onTabSelected = setActiveTab,
                    onRelogin = onRelogin,
                    playEntrance = !cardsEntered,
                    onEntranceLeft = { cardsEntered = true },
                )
                1 -> ScheduleScreen(modifier = Modifier.padding(padding))
                2 -> ProfileScreen(
                    modifier = Modifier.padding(padding),
                    onNavigateCheckin = {
                        navController.navigate(Routes.CHECKIN_LIST) {
                            launchSingleTop = true
                        }
                    },
                    onNavigateAiClass = {
                        navController.navigate(Routes.AICLASS_HOME) {
                            launchSingleTop = true
                        }
                    },
                    onNavigateMore = {
                        navController.navigate(Routes.MORE_FEATURES) {
                            launchSingleTop = true
                        }
                    },
                    onNavigateRouteSimulation = {
                        navController.navigate(Routes.RUNNING_ROUTE_SETTINGS) {
                            launchSingleTop = true
                        }
                    },
                    onNavigateAbout = {
                        navController.navigate(Routes.ABOUT) {
                            launchSingleTop = true
                        }
                    },
                    onLogout = {
                        navController.navigate(Routes.LOGIN) {
                            popUpTo(Routes.HOME) { inclusive = true }
                        }
                    },
                )
            }
        }
    }
}

@Composable
private fun UpdateDialog(viewModel: UpdatePromptViewModel) {
    val state by viewModel.state.collectAsState()
    // 仅在首页真正处于 RESUMED（返回手势与转场落定）时弹出，避免从二级页手势返回预览期间闪现弹窗。
    val lifecycleState by LocalLifecycleOwner.current.lifecycle.currentStateAsState()
    val isResumed = lifecycleState.isAtLeast(Lifecycle.State.RESUMED)

    if (state.showDialog && isResumed) {
        val maxNotesHeight = (LocalConfiguration.current.screenHeightDp.dp * 0.36f)
            .coerceIn(140.dp, 280.dp)
        LxDialog(
            title = "发现新版本",
            confirmText = "立即更新",
            dismissText = "稍后",
            onDismissRequest = { viewModel.dismiss() },
            onDismiss = { viewModel.dismiss() },
            onConfirm = { viewModel.downloadUpdate() },
            confirmTone = LxDialogConfirmTone.Primary,
            leadingText = "跳过此版本",
            onLeading = { viewModel.skipVersion() },
            content = {
                Text(
                    text = "v${state.versionName}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = LxTerra,
                )
                val notes = state.releaseNotes.trim()
                if (notes.isNotBlank()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(max = maxNotesHeight)
                            .verticalScroll(rememberScrollState()),
                    ) {
                        Text(
                            text = notes,
                            style = MaterialTheme.typography.bodySmall,
                            lineHeight = 20.sp,
                            color = LxInkMuted,
                        )
                    }
                }
            },
        )
    }
}
