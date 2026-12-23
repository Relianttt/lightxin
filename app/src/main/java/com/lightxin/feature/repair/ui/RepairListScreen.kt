package com.lightxin.feature.repair.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import com.lightxin.core.designsystem.theme.lxPressable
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Add
import androidx.compose.material.icons.outlined.Bolt
import androidx.compose.material.icons.outlined.Chair
import androidx.compose.material.icons.outlined.DesktopWindows
import androidx.compose.material.icons.outlined.DoorFront
import androidx.compose.material.icons.outlined.HomeRepairService
import androidx.compose.material.icons.outlined.WaterDrop
import androidx.compose.material.icons.outlined.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import coil3.compose.AsyncImage
import com.lightxin.core.designsystem.component.LocalLxWindowWidthClass
import com.lightxin.core.designsystem.component.LxContentContainer
import com.lightxin.core.designsystem.component.LxEmptyState
import com.lightxin.core.designsystem.component.LxErrorState
import com.lightxin.core.designsystem.component.LxFilterTabs
import com.lightxin.core.designsystem.component.LxFloatingAction
import com.lightxin.core.designsystem.component.LxGroupCard
import com.lightxin.core.designsystem.component.LxGroupDivider
import com.lightxin.core.designsystem.component.LxMonthHeader
import com.lightxin.core.designsystem.component.LxNavBar
import com.lightxin.core.designsystem.component.LxPageHeader
import com.lightxin.core.designsystem.component.LxPaneEmptyState
import com.lightxin.core.designsystem.component.LxSkeletonList
import com.lightxin.core.designsystem.component.ServiceErrorCard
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
import com.lightxin.core.designsystem.component.lxSharedBounds
import com.lightxin.core.designsystem.theme.LxCanvas
import com.lightxin.core.designsystem.theme.LxAccent
import com.lightxin.core.designsystem.theme.LxMotion
import com.lightxin.core.designsystem.theme.LxSurface
import com.lightxin.core.designsystem.theme.LxText
import com.lightxin.core.designsystem.theme.LxTextSecondary
import com.lightxin.core.designsystem.theme.LxTintStrong
import com.lightxin.core.designsystem.theme.lxStaggerEnter
import com.lightxin.feature.repair.data.RepairSummary
import kotlinx.coroutines.delay

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun RepairListScreen(
    onBack: () -> Unit,
    onCreate: () -> Unit,
    onOpenDetail: (String) -> Unit,
    shouldRefresh: Boolean,
    onRefreshConsumed: () -> Unit,
    onRelogin: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: RepairListViewModel = hiltViewModel(),
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
) {
    val uiState by viewModel.uiState.collectAsState()
    val widthClass = LocalLxWindowWidthClass.current
    val supportsTwoPane = widthClass.supportsTwoPane
    val isMedium = widthClass == LxWindowWidthClass.Medium
    val pagerState = rememberLxTabPagerState()
    val selectTab = rememberLxTabPagerSelection(pagerState)
    var expandedTab by rememberSaveable { mutableIntStateOf(0) }
    var rightMode by rememberSaveable { mutableStateOf("empty") }
    var selectedBxdh by rememberSaveable { mutableStateOf<String?>(null) }
    var createSession by rememberSaveable { mutableIntStateOf(0) }
    val activeListState = rememberLazyListState()
    val allListState = rememberLazyListState()

    LaunchedEffect(shouldRefresh) {
        if (shouldRefresh) {
            viewModel.refresh()
            onRefreshConsumed()
        }
    }

    val active = uiState.items.filter { isRepairActive(it.dqzt) }
    val hideCounts = uiState.error != null && uiState.items.isEmpty()

    // 过滤视图联动：切回「进行中」或刷新后，若当前单据不在 active 列表内则自动回落为空态
    LaunchedEffect(supportsTwoPane, expandedTab, rightMode, selectedBxdh, active, uiState.isLoading) {
        if (supportsTwoPane && expandedTab == 0 && rightMode == "detail") {
            val id = selectedBxdh
            if (id != null && !uiState.isLoading && active.none { it.bxdh == id }) {
                rightMode = "empty"
                selectedBxdh = null
            }
        }
    }

    BackHandler(enabled = supportsTwoPane && rightMode == "create") {
        rightMode = "empty"
    }

    val pageContent: @Composable (Int) -> Unit = { pageIndex ->
        val shown = if (pageIndex == 0) active else uiState.items
        val refreshState = rememberLxPullToRefreshState()
        var staggerDone by rememberSaveable { mutableStateOf(false) }
        LaunchedEffect(shown.isNotEmpty()) {
            if (shown.isNotEmpty() && !staggerDone) {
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
                state = if (pageIndex == 0) activeListState else allListState,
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
                    uiState.authExpiredDetail != null -> item(key = "auth_error") {
                        Box(
                            modifier = Modifier.fillParentMaxHeight().fillMaxWidth().padding(24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            ServiceErrorCard(
                                title = "暂时无法加载报修",
                                message = "可能是登录已过期，先重试一次。",
                                technicalDetail = uiState.authExpiredDetail.orEmpty(),
                                isRetrying = uiState.isRefreshing,
                                onRetry = viewModel::retry,
                                onRelogin = onRelogin,
                            )
                        }
                    }
                    uiState.error != null && uiState.items.isEmpty() -> item(key = "error") {
                        Box(
                            modifier = Modifier.fillParentMaxHeight(0.6f).fillMaxWidth().padding(24.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            LxErrorState(message = uiState.error.orEmpty(), onRetry = viewModel::retry)
                        }
                    }
                    shown.isEmpty() -> item(key = "empty") {
                        Box(
                            modifier = Modifier.fillParentMaxHeight(0.6f).fillMaxWidth(),
                            contentAlignment = Alignment.Center,
                        ) {
                            LxEmptyState(
                                title = if (pageIndex == 0) "没有正在处理的报修" else "还没有报修记录",
                                body = "提交后会出现在这里，后勤受理后会电话联系。",
                            )
                        }
                    }
                    else -> {
                        val groups = groupRepairsByMonth(shown)
                        groups.forEachIndexed { groupIndex, (month, groupItems) ->
                            if (month != null) {
                                item(key = "month-$month") { LxMonthHeader(month) }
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
                                        if (itemIndex > 0) LxGroupDivider(startIndent = 72.dp)
                                        RepairRow(
                                            item = item,
                                            selected = supportsTwoPane && rightMode == "detail" && selectedBxdh == item.bxdh,
                                            // 双栏模式下左右同时在屏，关闭共享元素防同 key 冲突
                                            sharedTransitionScope = if (supportsTwoPane) null else {
                                                sharedTransitionScope.takeIf { pagerState.currentPage == pageIndex }
                                            },
                                            animatedVisibilityScope = if (supportsTwoPane) null else animatedVisibilityScope,
                                            onClick = {
                                                viewModel.openDetail(item.id, item.bxdh) {
                                                    if (supportsTwoPane) {
                                                        selectedBxdh = item.bxdh
                                                        rightMode = "detail"
                                                    } else {
                                                        onOpenDetail(item.bxdh)
                                                    }
                                                }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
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
                        backLabel = if (supportsTwoPane) "更多功能" else null,
                    )
                    LxPageHeader(title = "报修", modifier = Modifier.padding(horizontal = 24.dp))
                    LxFilterTabs(
                        items = listOf(
                            LxTabItem("进行中", active.size.takeUnless { hideCounts }),
                            LxTabItem("全部", uiState.items.size.takeUnless { hideCounts }),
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
                    text = "新建报修",
                    icon = Icons.Outlined.Add,
                    onClick = {
                        if (supportsTwoPane) {
                            createSession++
                            selectedBxdh = null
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
                    label = "repairExpandedTab",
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
            "detail" -> "detail:${selectedBxdh.orEmpty()}"
            "create" -> "create:$createSession"
            else -> "empty"
        }
        LxTwoPaneScaffold(
            paneKey = paneKey,
            leftPane = { leftScaffold(Modifier) },
            rightPane = { key ->
                when {
                    key.startsWith("detail:") && key.removePrefix("detail:").isNotBlank() -> {
                        RepairDetailScreen(
                            bxdh = key.removePrefix("detail:"),
                            onBack = {
                                rightMode = "empty"
                                selectedBxdh = null
                            },
                            onChanged = { viewModel.refresh() },
                            sharedTransitionScope = null,
                            animatedVisibilityScope = null,
                        )
                    }
                    key.startsWith("create:") -> {
                        RepairCreateScreen(
                            sessionKey = createSession,
                            onBack = { rightMode = "empty" },
                            onSubmitted = {
                                viewModel.refresh()
                                rightMode = "empty"
                            },
                        )
                    }
                    else -> LxPaneEmptyState(
                        icon = Icons.Outlined.HomeRepairService,
                        title = "选择一条报修单",
                        subtitle = "此处将显示报修进度与详情，或点击新建报修",
                    )
                }
            },
            modifier = modifier,
        )
    } else {
        leftScaffold(modifier)
    }
}

private fun parseRepairMonth(raw: String): java.time.YearMonth? {
    val match = Regex("""(\d{4})[-/](\d{2})""").find(raw) ?: return null
    val year = match.groupValues[1].toIntOrNull() ?: return null
    val month = match.groupValues[2].toIntOrNull() ?: return null
    return runCatching { java.time.YearMonth.of(year, month) }.getOrNull()
}

private fun groupRepairsByMonth(items: List<RepairSummary>): List<Pair<java.time.YearMonth?, List<RepairSummary>>> {
    val result = mutableListOf<Pair<java.time.YearMonth?, MutableList<RepairSummary>>>()
    items.forEach { item ->
        val month = parseRepairMonth(item.bxsj)
        val last = result.lastOrNull()
        if (last != null && last.first == month) {
            last.second.add(item)
        } else {
            result.add(month to mutableListOf(item))
        }
    }
    return result
}

@Composable
private fun RepairRow(
    item: RepairSummary,
    sharedTransitionScope: SharedTransitionScope?,
    animatedVisibilityScope: AnimatedVisibilityScope?,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    selected: Boolean = false,
) {
    Row(
        modifier = modifier
            .fillMaxWidth()
            .lxPaneSelectedBackground(selected)
            .lxPressable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Box(
            modifier = Modifier
                .then(
                    Modifier.lxSharedBounds(
                        key = "repair-photo-${item.bxdh}",
                        sharedTransitionScope = sharedTransitionScope,
                        animatedVisibilityScope = animatedVisibilityScope,
                    ),
                )
                .size(52.dp)
                .clip(RoundedCornerShape(12.dp))
                .background(LxTintStrong),
            contentAlignment = Alignment.Center,
        ) {
            if (item.photoUrl != null) {
                AsyncImage(
                    model = item.photoUrl,
                    contentDescription = null,
                    contentScale = ContentScale.Crop,
                    modifier = Modifier.fillMaxSize(),
                )
            } else {
                Icon(
                    imageVector = repairTypeIcon(item.bxlx),
                    contentDescription = null,
                    tint = LxTextSecondary,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
        Column(modifier = Modifier.weight(1f).padding(start = 14.dp)) {
            Text(
                text = item.gzms.ifBlank { item.bxdd.ifBlank { "报修单" } },
                fontSize = 15.5.sp,
                lineHeight = 22.sp,
                fontWeight = FontWeight.SemiBold,
                color = LxText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            LxStatusLine(
                status = item.dqztMc.ifBlank { "处理中" },
                tone = repairTone(item.dqzt, item.dqztMc),
                meta = listOf(
                    repairTypeLeaf(item.bxlx),
                    repairPlace(item.bxdd),
                    formatRepairTime(item.bxsj),
                ).filter { it.isNotBlank() }.joinToString("  ·  "),
                modifier = Modifier.padding(top = 5.dp),
            )
        }
    }
}

/** “木,房门锁” → “房门锁”：一级分类对用户是噪音，只留最具体的一级。 */
internal fun repairTypeLeaf(raw: String): String =
    raw.split(',', '，').map { it.trim() }.lastOrNull { it.isNotBlank() }.orEmpty()

/** “新芜校区,A36宿舍楼,南楼” → “A36 南楼”：只有一个校区，不重复显示，楼栋名也不带“宿舍楼”。 */
internal fun repairPlace(raw: String): String {
    val parts = raw.split(',', '，').map { it.trim() }.filter { it.isNotBlank() }
    val trimmed = if (parts.size > 1 && parts.first().endsWith("校区")) parts.drop(1) else parts
    return trimmed.mapIndexed { index, part ->
        if (index == 0) part.removeSuffix("宿舍楼").ifBlank { part } else part
    }.joinToString(" ")
}

/** “A36宿舍楼 南楼” + 详细地址 “A36M214” → “A36 南楼 M214”，不把楼栋号写两遍。 */
internal fun repairLocation(raw: String, detail: String): String {
    val place = repairPlace(raw)
    val building = place.substringBefore(' ')
    val prefix = Regex("^[A-Za-z0-9]+").find(building)?.value.orEmpty()
    val room = detail.trim().let { if (prefix.isNotBlank() && it.startsWith(prefix)) it.removePrefix(prefix) else it }
    return listOf(place, room).filter { it.isNotBlank() }.joinToString(" ")
}

private fun repairTypeIcon(type: String): ImageVector = when {
    type.contains("水") -> Icons.Outlined.WaterDrop
    type.contains("电") || type.contains("空调") -> Icons.Outlined.Bolt
    type.contains("多媒体") || type.contains("投影") -> Icons.Outlined.DesktopWindows
    type.contains("门") || type.contains("窗") -> Icons.Outlined.DoorFront
    type.contains("网络") -> Icons.Outlined.Wifi
    type.contains("家具") -> Icons.Outlined.Chair
    else -> Icons.Outlined.HomeRepairService
}

/** 只有未接单/处理中/待确认/待处理/延单审核中算“进行中”；取消、废单、延单、完工都不该计入。 */
private fun isRepairActive(code: String): Boolean =
    code in setOf("1", "2", "3", "9", "11")

private fun repairTone(code: String, status: String): LxTone = when {
    code == "4" || code == "10" || status.contains("完工") || status.contains("完成") -> LxTone.Success
    code == "5" || code == "6" || code == "7" || code == "8" ||
        status.contains("取消") || status.contains("废单") || status.contains("延单") -> LxTone.Neutral
    code == "1" || code == "2" || code == "3" || code == "9" || code == "11" ||
        status.contains("待") -> LxTone.Warning
    else -> LxTone.Accent
}

private fun formatRepairTime(raw: String): String {
    val match = Regex("""(\d{4})[-/](\d{2})[-/](\d{2})[ T](\d{2}):(\d{2})""").find(raw) ?: return raw
    val year = match.groupValues[1].toIntOrNull() ?: return raw
    val month = match.groupValues[2].toIntOrNull() ?: return raw
    val day = match.groupValues[3].toIntOrNull() ?: return raw
    return if (year == java.time.LocalDate.now().year) "$month/$day" else "$year/$month/$day"
}
