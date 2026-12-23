package com.lightxin.feature.leave.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import com.lightxin.core.designsystem.theme.lxPressable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.wrapContentWidth
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.EventNote
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.collectAsState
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
import com.lightxin.core.designsystem.component.LxDateBlock
import com.lightxin.core.designsystem.component.LxEmptyState
import com.lightxin.core.designsystem.component.ServiceErrorCard
import com.lightxin.core.designsystem.component.LxFilterTabs
import com.lightxin.core.designsystem.component.LxFloatingAction
import com.lightxin.core.designsystem.component.LxGroupCard
import com.lightxin.core.designsystem.component.LxGroupDivider
import com.lightxin.core.designsystem.component.LxMonthHeader
import com.lightxin.core.designsystem.component.LxNavBar
import com.lightxin.core.designsystem.component.LxPageHeader
import com.lightxin.core.designsystem.component.LxPaneEmptyState
import com.lightxin.core.designsystem.component.LxLoadMoreFooter
import com.lightxin.core.designsystem.component.LxSkeletonList
import com.lightxin.core.designsystem.component.LxStatusLine
import com.lightxin.core.designsystem.component.LxTabItem
import com.lightxin.core.designsystem.component.LxTone
import com.lightxin.core.designsystem.component.LxTwoPaneScaffold
import com.lightxin.core.designsystem.component.LxWindowWidthClass
import com.lightxin.core.designsystem.component.lxPaneSelectedBackground
import com.lightxin.core.designsystem.component.rememberLxPullToRefreshState
import com.lightxin.core.designsystem.component.rememberLxTabPagerSelection
import com.lightxin.core.designsystem.component.LxTabPager
import com.lightxin.core.designsystem.component.rememberLxTabPagerState
import com.lightxin.core.designsystem.theme.LxCanvas
import com.lightxin.core.designsystem.theme.LxAccent
import com.lightxin.core.designsystem.theme.LxMotion
import com.lightxin.core.designsystem.theme.LxSurface
import com.lightxin.core.designsystem.theme.LxText
import com.lightxin.core.designsystem.theme.LxTextFaint
import com.lightxin.core.designsystem.theme.LxTextMuted
import com.lightxin.core.designsystem.theme.LxTextSecondary
import com.lightxin.core.designsystem.theme.lxStaggerEnter
import com.lightxin.feature.leave.data.LeaveSummary
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.YearMonth

@Composable
fun LeaveListScreen(
    onBack: () -> Unit,
    onCreate: () -> Unit,
    onOpenDetail: (String) -> Unit,
    shouldRefresh: Boolean,
    onRefreshConsumed: () -> Unit,
    onRelogin: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: LeaveListViewModel = hiltViewModel(),
) {
    val lists by viewModel.uiState.collectAsState()
    val widthClass = LocalLxWindowWidthClass.current
    val supportsTwoPane = widthClass.supportsTwoPane
    val isMedium = widthClass == LxWindowWidthClass.Medium
    val pagerState = rememberLxTabPagerState()
    val selectTab = rememberLxTabPagerSelection(pagerState)
    var expandedTab by rememberSaveable { mutableIntStateOf(0) }
    var rightMode by rememberSaveable { mutableStateOf("empty") }
    var selectedExecutionId by rememberSaveable { mutableStateOf<String?>(null) }
    var createSession by rememberSaveable { mutableIntStateOf(0) }
    val activeListState = rememberLazyListState()
    val allListState = rememberLazyListState()

    // 过滤视图联动：切回「进行中」或刷新后，若当前详情不在「进行中」列表内则自动回落为空态
    LaunchedEffect(supportsTwoPane, expandedTab, rightMode, selectedExecutionId, lists.active.items) {
        if (supportsTwoPane && expandedTab == 0 && rightMode == "detail") {
            val id = selectedExecutionId
            if (id != null && !lists.active.isLoading && lists.active.items.none { it.executionId == id }) {
                rightMode = "empty"
                selectedExecutionId = null
            }
        }
    }

    BackHandler(enabled = supportsTwoPane && rightMode == "create") {
        rightMode = "empty"
    }

    LaunchedEffect(shouldRefresh) {
        if (shouldRefresh) {
            viewModel.refresh()
            onRefreshConsumed()
        }
    }

    val pageContent: @Composable (Int) -> Unit = { pageIndex ->
        val status = if (pageIndex == 0) "1" else "3"
        val uiState = lists.forStatus(status)
        val listState = if (pageIndex == 0) activeListState else allListState
        val shouldLoadMore by remember(uiState, listState) {
            derivedStateOf {
                val layout = listState.layoutInfo
                val last = layout.visibleItemsInfo.lastOrNull()?.index ?: -1
                last >= layout.totalItemsCount - 3 && uiState.hasMore &&
                    !uiState.isLoading && !uiState.isRefreshing && !uiState.isLoadingMore && uiState.error == null
            }
        }
        val isCurrentPage = if (supportsTwoPane) expandedTab == pageIndex else pagerState.settledPage == pageIndex
        LaunchedEffect(shouldLoadMore, isCurrentPage) {
            if (shouldLoadMore && isCurrentPage) viewModel.loadMore(status)
        }
        val refreshState = rememberLxPullToRefreshState()
        var staggerDone by rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(uiState.items.isNotEmpty()) {
            if (uiState.items.isNotEmpty() && !staggerDone) {
                delay(LxMotion.StaggerWindowMs.toLong())
                staggerDone = true
            }
        }
        val playStagger = !staggerDone
        PullToRefreshBox(
            state = refreshState,
            indicator = {
                PullToRefreshDefaults.Indicator(
                    state = refreshState,
                    isRefreshing = uiState.isRefreshing,
                    modifier = Modifier.align(Alignment.TopCenter),
                    containerColor = LxSurface,
                    color = LxAccent,
                )
            },
            isRefreshing = uiState.isRefreshing,
            onRefresh = viewModel::refresh,
            modifier = Modifier.fillMaxSize(),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 112.dp),
            ) {
                when {
                    uiState.isLoading -> item(key = "loading") {
                        LxSkeletonList(
                            count = 6,
                            modifier = Modifier.animateItem(
                                fadeInSpec = LxMotion.enter(),
                                fadeOutSpec = LxMotion.exit(),
                            ),
                        )
                    }
                    uiState.error != null && uiState.items.isEmpty() -> item(key = "error") {
                        Box(
                            modifier = Modifier.fillParentMaxHeight().fillMaxWidth().padding(24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            ServiceErrorCard(
                                title = "暂时无法加载请假",
                                message = "请先重试，仍无法加载可重新登录。",
                                technicalDetail = uiState.error.orEmpty(),
                                isRetrying = uiState.isRefreshing,
                                onRetry = { viewModel.retry(status) },
                                onRelogin = onRelogin,
                            )
                        }
                    }
                    uiState.items.isEmpty() -> item(key = "empty") {
                        Box(
                            modifier = Modifier.fillParentMaxHeight(0.6f).fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            LxEmptyState(
                                title = if (status == "1") "没有进行中的请假" else "还没有请假记录",
                                body = if (status == "1") {
                                    "已结束的申请都在“全部”里。"
                                } else {
                                    "提交后会出现在这里，通过后记得按时销假。"
                                },
                            )
                        }
                    }
                    else -> {
                        val groups = groupLeavesByMonth(uiState.items)
                        groups.forEachIndexed { groupIndex, (month, groupItems) ->
                            if (month != null) {
                                item(key = "month-${month}") { LxMonthHeader(month) }
                            }
                            item(key = "group-${month?.toString() ?: "other"}-$groupIndex") {
                                LxGroupCard(
                                    modifier = Modifier
                                        .padding(horizontal = 20.dp, vertical = 6.dp)
                                        .animateItem(
                                            fadeInSpec = LxMotion.enter(),
                                            placementSpec = LxMotion.placement(),
                                            fadeOutSpec = LxMotion.exit(),
                                        )
                                        .lxStaggerEnter(index = groupIndex, play = playStagger),
                                ) {
                                    groupItems.forEachIndexed { itemIndex, item ->
                                        if (itemIndex > 0) LxGroupDivider(startIndent = 68.dp)
                                        LeaveRow(
                                            item = item,
                                            selected = supportsTwoPane && rightMode == "detail" && selectedExecutionId == item.executionId,
                                            onClick = {
                                                if (supportsTwoPane) {
                                                    selectedExecutionId = item.executionId
                                                    rightMode = "detail"
                                                } else {
                                                    onOpenDetail(item.executionId)
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }

                item(key = "more") {
                    LxLoadMoreFooter(
                        loading = uiState.isLoadingMore,
                        hasMore = uiState.hasMore,
                        error = uiState.error.takeIf { uiState.items.isNotEmpty() },
                        onRetry = { viewModel.retry(status) },
                        showEnd = uiState.items.size >= 4,
                    )
                }
            }
        }
    }

    val leftScaffold: @Composable (Modifier) -> Unit = { scaffoldModifier ->
        Scaffold(
            modifier = scaffoldModifier,
            containerColor = LxCanvas,
            topBar = {
                // 标题与 tab 行固定在 pager 外：切页时只有列表内容移动
                Column(modifier = Modifier.background(LxCanvas)) {
                    LxNavBar(
                        onBack = onBack,
                        backLabel = if (supportsTwoPane) "更多功能" else null,
                    )
                    LxPageHeader(title = "请假", modifier = Modifier.padding(horizontal = 24.dp))
                    LxFilterTabs(
                        items = listOf(
                            LxTabItem("进行中", lists.active.total),
                            LxTabItem("全部", lists.all.total),
                        ),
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
                        modifier = Modifier.then(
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
            floatingActionButton = {
                LxFloatingAction(
                    text = "发起请假",
                    icon = Icons.Outlined.Add,
                    onClick = {
                        if (supportsTwoPane) {
                            createSession++
                            selectedExecutionId = null
                            rightMode = "create"
                        } else {
                            onCreate()
                        }
                    },
                )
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
                    label = "leaveExpandedTab",
                ) { pageIndex ->
                    pageContent(pageIndex)
                }
            } else {
                val pager: @Composable () -> Unit = {
                    LxTabPager(
                        state = pagerState,
                        modifier = Modifier.fillMaxSize(),
                    ) { pageIndex ->
                        pageContent(pageIndex)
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
        val paneKey = when (rightMode) {
            "detail" -> "detail:${selectedExecutionId.orEmpty()}"
            "create" -> "create:$createSession"
            else -> "empty"
        }
        LxTwoPaneScaffold(
            paneKey = paneKey,
            leftPane = { leftScaffold(Modifier) },
            rightPane = { key ->
                when {
                    key.startsWith("detail:") && key.removePrefix("detail:").isNotBlank() -> {
                        LeaveDetailScreen(
                            executionId = key.removePrefix("detail:"),
                            onBack = {
                                rightMode = "empty"
                                selectedExecutionId = null
                            },
                            onChanged = { viewModel.refresh() },
                        )
                    }
                    key.startsWith("create:") -> {
                        LeaveCreateScreen(
                            sessionKey = createSession,
                            onBack = { rightMode = "empty" },
                            onSubmitted = {
                                viewModel.refresh()
                                rightMode = "empty"
                            },
                        )
                    }
                    else -> LxPaneEmptyState(
                        icon = Icons.Outlined.EventNote,
                        title = "选择一条请假记录",
                        subtitle = "此处将显示审批进度与详情，或点击发起新请假",
                    )
                }
            },
            modifier = modifier,
        )
    } else {
        leftScaffold(modifier)
    }
}

private fun groupLeavesByMonth(items: List<LeaveSummary>): List<Pair<YearMonth?, List<LeaveSummary>>> {
    val result = mutableListOf<Pair<YearMonth?, MutableList<LeaveSummary>>>()
    items.forEach { item ->
        val month = parseLeaveTime(item.receiveTime)?.let { YearMonth.from(it) }
        val last = result.lastOrNull()
        if (last != null && last.first == month) {
            last.second.add(item)
        } else {
            result.add(month to mutableListOf(item))
        }
    }
    return result
}

private fun leaveTitle(item: LeaveSummary): String = leaveDisplayTitle(item.flowTitle)

@Composable
private fun LeaveRow(
    item: LeaveSummary,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
) {
    val parsed = parseLeaveTime(item.receiveTime)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .lxPaneSelectedBackground(selected)
            .lxPressable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        LxDateBlock(parsed)
        Column(modifier = Modifier.weight(1f).padding(start = 14.dp)) {
            Text(
                text = leaveTitle(item),
                fontSize = 15.5.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold,
                color = LxText,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            LxStatusLine(
                status = item.statusTxt.ifBlank { "处理中" },
                tone = leaveStatusTone(item.statusTxt),
                meta = buildList {
                    parsed?.let { add("%02d:%02d 提交".format(it.hour, it.minute)) }
                    item.flowNumber.takeLast(6).takeIf { it.isNotBlank() }?.let { add("编号 …$it") }
                }.joinToString("  ·  "),
                modifier = Modifier.padding(top = 5.dp),
            )
        }
    }
}

internal fun leaveDisplayTitle(raw: String): String {
    val type = listOf("病假", "事假", "公假", "丧假", "婚假", "产假", "护理假", "探亲假")
        .firstOrNull { raw.contains(it) }
    return type?.let { "${it}申请" } ?: "学生请假申请"
}

private fun leaveStatusTone(status: String): LxTone = when {
    status.contains("驳回") || status.contains("拒绝") -> LxTone.Danger
    status.contains("待") || status.contains("中") -> LxTone.Warning
    status.contains("完成") || status.contains("通过") || status.contains("销假") -> LxTone.Success
    else -> LxTone.Neutral
}
