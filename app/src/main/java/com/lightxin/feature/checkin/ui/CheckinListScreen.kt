package com.lightxin.feature.checkin.ui

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import com.lightxin.core.designsystem.theme.lxPressable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.EventNote
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.lightxin.core.designsystem.component.LocalLxWindowWidthClass
import com.lightxin.core.designsystem.component.LxContentContainer
import com.lightxin.core.designsystem.component.LxEmptyState
import com.lightxin.core.designsystem.component.LxErrorState
import com.lightxin.core.designsystem.component.LxFilterTabs
import com.lightxin.core.designsystem.component.LxNavBar
import com.lightxin.core.designsystem.component.LxPageHeader
import com.lightxin.core.designsystem.component.LxPaneEmptyState
import com.lightxin.core.designsystem.component.LxLoadMoreFooter
import com.lightxin.core.designsystem.component.LxSectionLabel
import com.lightxin.core.designsystem.component.LxSkeletonList
import com.lightxin.core.designsystem.component.LxStatusLine
import com.lightxin.core.designsystem.component.LxTabItem
import com.lightxin.core.designsystem.component.LxTone
import com.lightxin.core.designsystem.component.LxTwoPaneScaffold
import com.lightxin.core.designsystem.component.LxWindowWidthClass
import com.lightxin.core.designsystem.component.ServiceErrorCard
import com.lightxin.core.designsystem.component.lxPaneSelectedBackground
import com.lightxin.core.designsystem.component.rememberLxTabPagerSelection
import com.lightxin.core.designsystem.component.LxTabPager
import com.lightxin.core.designsystem.component.rememberLxTabPagerState
import com.lightxin.core.designsystem.theme.LxCanvas
import com.lightxin.core.designsystem.theme.LxMotion
import com.lightxin.core.designsystem.theme.LxText
import com.lightxin.core.designsystem.theme.lxStaggerEnter
import com.lightxin.feature.checkin.domain.CheckinTask
import com.lightxin.feature.holiday.domain.HolidayTask
import com.lightxin.feature.holiday.ui.HolidayRegisterScreen
import kotlinx.coroutines.delay

private const val TAB_CHECKIN = 0

/**
 * 学工在线：查寝 / 离校登记 两个 tab。
 * 查寝被拒（非法访问）时只影响查寝 tab，离校登记仍可正常使用。
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun CheckinListScreen(
    onBack: () -> Unit,
    onTaskClick: (taskDateId: String) -> Unit,
    shouldRefresh: Boolean,
    onRefreshConsumed: () -> Unit,
    modifier: Modifier = Modifier,
    onHolidayClick: (holidayId: String) -> Unit = {},
    onRelogin: () -> Unit = {},
    viewModel: CheckinViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val widthClass = LocalLxWindowWidthClass.current
    val supportsTwoPane = widthClass.supportsTwoPane
    val isMedium = widthClass == LxWindowWidthClass.Medium
    val pagerState = rememberLxTabPagerState()
    val selectTab = rememberLxTabPagerSelection(pagerState)
    var expandedTab by rememberSaveable { mutableIntStateOf(TAB_CHECKIN) }
    var selectedCheckinId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedHolidayId by rememberSaveable { mutableStateOf<String?>(null) }
    val checkinListState = rememberLazyListState()
    val holidayListState = rememberLazyListState()

    var staggerDone by rememberSaveable { mutableStateOf(false) }
    val hasRows = uiState.tasks.isNotEmpty() || uiState.holidayTasks.isNotEmpty()
    LaunchedEffect(hasRows) {
        if (hasRows && !staggerDone) {
            delay(LxMotion.StaggerWindowMs.toLong())
            staggerDone = true
        }
    }
    val playStagger = !staggerDone

    LaunchedEffect(shouldRefresh) {
        if (shouldRefresh) {
            viewModel.refresh()
            onRefreshConsumed()
        }
    }

    val shouldLoadMore by remember(uiState, supportsTwoPane, expandedTab) {
        derivedStateOf {
            val isCheckinActive = if (supportsTwoPane) expandedTab == TAB_CHECKIN else pagerState.settledPage == TAB_CHECKIN
            if (!isCheckinActive) return@derivedStateOf false
            val lastVisible = checkinListState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: 0
            val totalItems = checkinListState.layoutInfo.totalItemsCount
            lastVisible >= totalItems - 3 && uiState.hasMore && !uiState.isLoadingMore && !uiState.isLoading
        }
    }
    LaunchedEffect(shouldLoadMore) {
        if (shouldLoadMore) viewModel.loadMore()
    }

    val pageList: @Composable (Int) -> Unit = { pageIndex ->
        LazyColumn(
            state = if (pageIndex == TAB_CHECKIN) checkinListState else holidayListState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(bottom = 28.dp),
        ) {
            when (pageIndex) {
                TAB_CHECKIN -> checkinContent(
                    uiState = uiState,
                    selectedId = if (supportsTwoPane) selectedCheckinId else null,
                    onTaskClick = { id ->
                        if (supportsTwoPane) selectedCheckinId = id else onTaskClick(id)
                    },
                    onRelogin = onRelogin,
                    onRetry = viewModel::retry,
                    playStagger = playStagger,
                )
                else -> holidayContent(
                    uiState = uiState,
                    selectedId = if (supportsTwoPane) selectedHolidayId else null,
                    onHolidayClick = { id ->
                        if (supportsTwoPane) selectedHolidayId = id else onHolidayClick(id)
                    },
                    onRetry = viewModel::retryHoliday,
                    playStagger = playStagger,
                )
            }
        }
    }

    val leftScaffold: @Composable (Modifier) -> Unit = { scaffoldModifier ->
        Scaffold(
            modifier = scaffoldModifier,
            containerColor = LxCanvas,
            topBar = {
                // 标题与 tab 行固定在 pager 外，切页时只有列表内容移动。
                Column(modifier = Modifier.background(LxCanvas)) {
                    LxNavBar(
                        onBack = onBack,
                        backLabel = if (supportsTwoPane) "我的" else null,
                    )
                    LxPageHeader(title = "学工在线", modifier = Modifier.padding(horizontal = 24.dp))
                    LxFilterTabs(
                        items = listOf(LxTabItem("查寝"), LxTabItem("离校登记")),
                        selectedIndex = if (supportsTwoPane) expandedTab else pagerState.currentPage,
                        indicatorFraction = if (supportsTwoPane) {
                            expandedTab.toFloat()
                        } else {
                            pagerState.currentPage + pagerState.currentPageOffsetFraction
                        },
                        equalWidth = supportsTwoPane,
                        onSelect = { index ->
                            if (supportsTwoPane) expandedTab = index else selectTab(index)
                        },
                        modifier = Modifier
                            .then(
                                if (supportsTwoPane) {
                                    Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)
                                } else {
                                    Modifier
                                        .padding(horizontal = 24.dp, vertical = 12.dp)
                                        .wrapContentWidth(Alignment.Start)
                                },
                            ),
                    )
                }
            },
        ) { padding ->
            if (supportsTwoPane) {
                AnimatedContent(
                    targetState = expandedTab,
                    transitionSpec = {
                        fadeIn(LxMotion.enter(LxMotion.QuickFadeMs)) togetherWith
                            fadeOut(LxMotion.exit(LxMotion.StateExitMs))
                    },
                    modifier = Modifier.padding(padding).fillMaxSize(),
                    label = "checkinExpandedTab",
                ) { pageIndex ->
                    pageList(pageIndex)
                }
            } else {
                val pager: @Composable () -> Unit = {
                    LxTabPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                    ) { pageIndex ->
                        pageList(pageIndex)
                    }
                }
                if (isMedium) {
                    LxContentContainer(modifier = Modifier.padding(padding)) { pager() }
                } else {
                    Box(modifier = Modifier.padding(padding).fillMaxSize()) { pager() }
                }
            }
        }
    }

    if (supportsTwoPane) {
        val activePaneKey = if (expandedTab == TAB_CHECKIN) {
            "checkin:${selectedCheckinId.orEmpty()}"
        } else {
            "holiday:${selectedHolidayId.orEmpty()}"
        }
        LxTwoPaneScaffold(
            paneKey = activePaneKey,
            leftPane = { leftScaffold(Modifier) },
            rightPane = { key ->
                when {
                    key.startsWith("checkin:") && key.removePrefix("checkin:").isNotBlank() -> {
                        CheckinDetailScreen(
                            taskDateId = key.removePrefix("checkin:"),
                            onBack = { selectedCheckinId = null },
                            onSubmitSuccess = {
                                viewModel.refresh()
                                selectedCheckinId = null
                            },
                        )
                    }
                    key.startsWith("holiday:") && key.removePrefix("holiday:").isNotBlank() -> {
                        HolidayRegisterScreen(
                            holidayId = key.removePrefix("holiday:"),
                            onBack = { selectedHolidayId = null },
                            onSubmitSuccess = {
                                viewModel.refresh()
                                selectedHolidayId = null
                            },
                        )
                    }
                    expandedTab == TAB_CHECKIN -> LxPaneEmptyState(
                        icon = Icons.Outlined.Groups,
                        title = "选择一项查寝任务",
                        subtitle = "与「离校登记」各自独立记忆选中态，切换绝不串台",
                    )
                    else -> LxPaneEmptyState(
                        icon = Icons.Outlined.EventNote,
                        title = "选择一项离校登记",
                        subtitle = "与「查寝」各自独立记忆选中态，切换绝不串台",
                    )
                }
            },
            modifier = modifier,
        )
    } else {
        leftScaffold(modifier)
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.checkinContent(
    uiState: CheckinUiState,
    selectedId: String?,
    onTaskClick: (String) -> Unit,
    onRelogin: () -> Unit,
    onRetry: () -> Unit,
    playStagger: Boolean = false,
) {
    when {
        uiState.isLoading -> item(key = "checkin_loading") {
            LxSkeletonList(
                count = 5,
                modifier = Modifier.animateItem(
                    fadeInSpec = LxMotion.enter(),
                    fadeOutSpec = LxMotion.exit(),
                ),
            )
        }
        uiState.rejectedDetail != null -> item(key = "checkin_rejected") {
            Box(
                modifier = Modifier.fillParentMaxHeight().fillMaxWidth().padding(24.dp),
                contentAlignment = Alignment.Center,
            ) {
                ServiceErrorCard(
                    title = "暂时无法加载查寝",
                    message = "可能是登录已过期，先重试一次。",
                    technicalDetail = uiState.rejectedDetail,
                    isRetrying = uiState.isLoading,
                    onRetry = onRetry,
                    onRelogin = onRelogin,
                )
            }
        }
        uiState.error != null -> item(key = "checkin_error") {
            CenteredError(message = uiState.error, onRetry = onRetry)
        }
        uiState.tasks.isEmpty() -> item(key = "checkin_empty") {
            CenteredEmpty(
                title = "没有查寝任务",
                body = "有新的查寝任务时会出现在这里。",
            )
        }
        else -> {
            val open = uiState.tasks.filter { !it.isSigned && it.isInOpenWindow }
            val openIds = open.map { it.taskDateId }.toSet()
            val rest = uiState.tasks.filterNot { it.taskDateId in openIds }
            if (open.isNotEmpty()) {
                item(key = "open_label") {
                    LxSectionLabel(
                        text = "现在可以签到",
                        modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 18.dp, bottom = 2.dp),
                    )
                }
                itemsIndexed(open, key = { _, task -> "c_${task.taskDateId}" }) { index, task ->
                    CheckinRow(
                        task = task,
                        status = "可签到",
                        tone = LxTone.Accent,
                        selected = task.taskDateId == selectedId,
                        onClick = { onTaskClick(task.taskDateId) },
                        modifier = Modifier
                            .animateItem(
                                fadeInSpec = LxMotion.enter(),
                                placementSpec = LxMotion.placement(),
                                fadeOutSpec = LxMotion.exit(),
                            )
                            .lxStaggerEnter(index = index, play = playStagger),
                    )
                }
                if (rest.isNotEmpty()) {
                    item(key = "rest_label") {
                        LxSectionLabel(
                            text = "全部记录",
                            modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 22.dp, bottom = 2.dp),
                        )
                    }
                }
            }
            itemsIndexed(rest, key = { _, task -> "c_${task.taskDateId}" }) { index, task ->
                CheckinRow(
                    task = task,
                    status = if (task.isSigned) "已签到" else "未签到",
                    tone = if (task.isSigned) LxTone.Success else LxTone.Warning,
                    selected = task.taskDateId == selectedId,
                    onClick = { if (!task.isSigned) onTaskClick(task.taskDateId) },
                    modifier = Modifier
                        .animateItem(
                            fadeInSpec = LxMotion.enter(),
                            placementSpec = LxMotion.placement(),
                            fadeOutSpec = LxMotion.exit(),
                        )
                        .lxStaggerEnter(index = open.size + index, play = playStagger),
                )
            }
            item(key = "checkin_more") {
                LxLoadMoreFooter(
                    loading = uiState.isLoadingMore,
                    hasMore = uiState.hasMore,
                    error = null,
                    onRetry = onRetry,
                    showEnd = uiState.tasks.size >= 4,
                )
            }
        }
    }
}

private fun androidx.compose.foundation.lazy.LazyListScope.holidayContent(
    uiState: CheckinUiState,
    selectedId: String?,
    onHolidayClick: (String) -> Unit,
    onRetry: () -> Unit,
    playStagger: Boolean = false,
) {
    when {
        uiState.isLoadingHoliday -> item(key = "holiday_loading") {
            LxSkeletonList(
                count = 4,
                modifier = Modifier.animateItem(
                    fadeInSpec = LxMotion.enter(),
                    fadeOutSpec = LxMotion.exit(),
                ),
            )
        }
        uiState.holidayError != null -> item(key = "holiday_error") {
            CenteredError(message = uiState.holidayError, onRetry = onRetry)
        }
        uiState.holidayTasks.isEmpty() -> item(key = "holiday_empty") {
            CenteredEmpty(
                title = "没有离校登记",
                body = "节假日需要登记时会出现在这里。",
            )
        }
        else -> itemsIndexed(uiState.holidayTasks, key = { _, task -> "h_${task.holidayId}" }) { index, task ->
            HolidayRow(
                task = task,
                selected = task.holidayId == selectedId,
                onClick = { onHolidayClick(task.holidayId) },
                modifier = Modifier
                    .animateItem(
                        fadeInSpec = LxMotion.enter(),
                        placementSpec = LxMotion.placement(),
                        fadeOutSpec = LxMotion.exit(),
                    )
                    .lxStaggerEnter(index = index, play = playStagger),
            )
        }
    }
}

@Composable
private fun CenteredError(message: String, onRetry: () -> Unit) {
    Box(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 56.dp),
        contentAlignment = Alignment.Center,
    ) {
        LxErrorState(message = message, onRetry = onRetry)
    }
}

@Composable
private fun CenteredEmpty(title: String, body: String) {
    Box(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 72.dp),
        contentAlignment = Alignment.Center,
    ) {
        LxEmptyState(title = title, body = body)
    }
}

@Composable
private fun CheckinRow(
    task: CheckinTask,
    status: String,
    tone: LxTone,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .lxPaneSelectedBackground(selected)
            .lxPressable(enabled = !task.isSigned, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = task.taskName.ifBlank { "查寝" },
                fontSize = 15.5.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold,
                color = LxText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            LxStatusLine(
                status = status,
                tone = tone,
                meta = listOf(task.startTime, task.endTime)
                    .filter { it.isNotBlank() }
                    .joinToString(" ~ "),
                modifier = Modifier.padding(top = 5.dp),
            )
        }
    }
}

@Composable
private fun HolidayRow(
    task: HolidayTask,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .lxPaneSelectedBackground(selected)
            .lxPressable(onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = task.name.ifBlank { "离校登记" },
                fontSize = 15.5.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold,
                color = LxText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            LxStatusLine(
                status = if (task.isRegistered) "已登记" else "待登记",
                tone = if (task.isRegistered) LxTone.Success else LxTone.Warning,
                meta = listOf(task.registerStartDate, task.registerEndDate)
                    .filter { it.isNotBlank() }
                    .joinToString(" ~ "),
                modifier = Modifier.padding(top = 5.dp),
            )
        }
    }
}
