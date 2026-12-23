package com.lightxin.feature.exam.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.lightxin.core.designsystem.component.*
import com.lightxin.core.designsystem.theme.*
import com.lightxin.feature.exam.domain.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ElectiveCreditsScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ElectiveCreditsViewModel = hiltViewModel(),
) {
    val state by viewModel.uiState.collectAsState()
    val listState = rememberLazyListState()
    var editingCourse by remember { mutableStateOf<TakenElective?>(null) }

    val filteredRecommendations = remember(state.recommendations, state.activeFilter) {
        state.recommendations.filter { item ->
            when (state.activeFilter) {
                ElectiveFilter.ALL -> true
                ElectiveFilter.ART -> item.course.resolvedCategory == ElectiveCategory.ART
                ElectiveFilter.ONLINE -> item.course.resolvedMode == ElectiveMode.ONLINE
                ElectiveFilter.CAMPUS -> item.course.resolvedMode == ElectiveMode.CAMPUS
                ElectiveFilter.SCIENCE -> item.course.resolvedCategory == ElectiveCategory.SCIENCE
                ElectiveFilter.HUMANITIES -> item.course.resolvedCategory == ElectiveCategory.HUMANITIES
                ElectiveFilter.GENERAL -> item.course.resolvedCategory == ElectiveCategory.GENERAL
            }
        }
    }

    Scaffold(
        modifier = modifier,
        containerColor = LxCanvas,
        topBar = {
            LxNavBar(
                onBack = onBack,
                title = "公选课学分",
                collapsed = listState.lxHeaderCollapsed(),
                actions = {
                    val exempt = state.summary?.artExempt == true
                    if (state.summary != null) {
                        Box(
                            modifier = Modifier
                                .padding(end = 8.dp)
                                .clip(RoundedCornerShape(LxRadiusSm))
                                .lxPressable(onClick = viewModel::toggleArtExempt)
                                .padding(horizontal = 10.dp, vertical = 6.dp),
                        ) {
                            Text(
                                text = if (exempt) "恢复美育" else "美育豁免",
                                fontSize = 13.sp,
                                fontWeight = FontWeight.Medium,
                                color = LxAccentText,
                            )
                        }
                    }
                },
            )
        },
    ) { padding ->
        PullToRefreshBox(
            isRefreshing = state.isRefreshing,
            onRefresh = { viewModel.refresh(silent = true, forceCatalog = true) },
            state = rememberLxPullToRefreshState(),
            modifier = Modifier.padding(padding).fillMaxSize(),
        ) {
            LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = 32.dp),
            ) {
                item("header") {
                    LxPageHeader("公选课学分", modifier = Modifier.padding(horizontal = 24.dp))
                }

                when {
                    state.isLoading && state.summary == null -> item("loading") { LxLoading() }
                    state.error != null && state.summary == null -> item("error") {
                        LxErrorState(state.error!!, { viewModel.refresh(silent = false) }, Modifier.padding(top = 24.dp))
                    }
                    state.summary != null -> {
                        val summary = state.summary!!
                        item("overview") { ElectiveOverviewPanel(summary) }
                        item("plan_label") {
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(start = 24.dp, end = 24.dp, top = 24.dp, bottom = 4.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text("下学期规划", fontSize = 12.sp, fontWeight = FontWeight.Medium, color = LxTextMuted)
                                Text("每学期限 1 校内 + 2 网课", fontSize = 11.sp, color = LxTextFaint)
                            }
                        }
                        item("plan") { ElectivePlanCard(summary.plan) }
                        item("tabs") {
                            ElectiveSegmentedTabs(
                                activeTab = state.activeTab,
                                takenCount = summary.takenCourses.size,
                                onSelect = viewModel::selectTab,
                            )
                        }

                        if (state.activeTab == ElectiveTab.RECOMMEND) {
                            item("filters") {
                                ElectiveFilterRow(
                                    activeFilter = state.activeFilter,
                                    onSelect = viewModel::selectFilter,
                                )
                            }
                            if (filteredRecommendations.isEmpty()) {
                                item("empty_catalog") {
                                    Text(
                                        "当前筛选下暂无课程",
                                        fontSize = 13.sp,
                                        color = LxTextMuted,
                                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
                                    )
                                }
                            } else {
                                item("catalog_group") {
                                    LxGroupCard(modifier = Modifier.padding(horizontal = 20.dp, vertical = 8.dp)) {
                                        filteredRecommendations.forEachIndexed { index, item ->
                                            if (index > 0) LxGroupDivider(startIndent = 16.dp)
                                            CatalogCourseRow(item)
                                        }
                                    }
                                }
                            }
                        } else {
                            if (summary.takenCourses.isEmpty()) {
                                item("empty_taken") {
                                    Text(
                                        "暂未查询到已通过的公选课记录",
                                        fontSize = 13.sp,
                                        color = LxTextMuted,
                                        modifier = Modifier.padding(horizontal = 24.dp, vertical = 20.dp),
                                    )
                                }
                            } else {
                                item("taken_group") {
                                    LxGroupCard(modifier = Modifier.padding(horizontal = 20.dp, vertical = 10.dp)) {
                                        summary.takenCourses.forEachIndexed { index, course ->
                                            if (index > 0) LxGroupDivider(startIndent = 16.dp)
                                            TakenElectiveRow(
                                                course = course,
                                                onClick = { editingCourse = course },
                                            )
                                        }
                                    }
                                }
                            }
                        }

                        item("footnote") {
                            val termHint = state.catalog.termLabel.takeIf { it.isNotBlank() }?.let { "及 $it 公选课清单" }.orEmpty()
                            val ruleHint = state.catalog.ruleNote.takeIf { it.isNotBlank() }?.let { "《$it》" } ?: "学校公选课规定"
                            Text(
                                text = "依据${ruleHint}${termHint}统计，仅供参考；最终毕业认定以教务系统为准。",
                                fontSize = 11.5.sp,
                                lineHeight = 17.sp,
                                color = LxTextFaint,
                                modifier = Modifier.padding(start = 24.dp, end = 24.dp, top = 12.dp),
                            )
                        }
                    }
                }
            }
        }
    }

    editingCourse?.let { course ->
        LxOptionSheet(
            title = "归类 · ${course.courseName}",
            options = ElectiveCategory.assignable.map { it.label to it.label },
            selectedValue = course.category.label,
            onSelect = { _, value ->
                viewModel.updateCourseCategory(course, ElectiveCategory.fromLabel(value))
                editingCourse = null
            },
            onDismiss = { editingCourse = null },
        )
    }
}

@Composable
private fun ElectiveOverviewPanel(summary: ElectiveSummary) {
    val progressTarget = (summary.totalCredits / summary.totalRequired).toFloat().coerceIn(0f, 1f)
    val animatedProgress by animateFloatAsState(
        targetValue = progressTarget,
        animationSpec = LxMotion.enter(),
        label = "electiveProgress",
    )
    val statusText = when {
        summary.isCompleted -> "已达标"
        summary.totalRemaining <= 0.0 && summary.artRemaining > 0.0 -> "美育缺 ${formatCredit(summary.artRemaining)} 分"
        else -> "还差 ${formatCredit(summary.totalRemaining)} 学分"
    }

    LxPanel(
        modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 16.dp).fillMaxWidth(),
        padding = 20.dp,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.Bottom,
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(
                    text = formatCredit(summary.totalCredits),
                    fontSize = 30.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = LxText,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
                Text(
                    text = " / ${formatCredit(summary.totalRequired)} 学分",
                    fontSize = 14.sp,
                    fontWeight = FontWeight.Medium,
                    color = LxTextMuted,
                    modifier = Modifier.padding(bottom = 4.dp),
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
            }
            Box(
                modifier = Modifier
                    .clip(CircleShape)
                    .background(if (summary.isCompleted) LxStateSuccess.copy(alpha = 0.12f) else LxAccent.copy(alpha = 0.12f))
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            ) {
                Text(
                    text = statusText,
                    fontSize = 12.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = if (summary.isCompleted) LxStateSuccess else LxAccentText,
                    style = TextStyle(fontFeatureSettings = "tnum"),
                )
            }
        }

        Box(
            modifier = Modifier
                .padding(top = 14.dp)
                .fillMaxWidth()
                .height(6.dp)
                .clip(CircleShape)
                .background(LxTintStrong),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxHeight()
                    .fillMaxWidth(animatedProgress)
                    .clip(CircleShape)
                    .background(if (summary.isCompleted) LxStateSuccess else LxAccent),
            )
        }

        Box(
            modifier = Modifier
                .padding(top = 16.dp)
                .fillMaxWidth()
                .height(0.5.dp)
                .background(LxHairline),
        )

        Row(
            modifier = Modifier.padding(top = 14.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            val artValue = if (summary.artExempt) "已豁免" else "${formatCredit(summary.artCredits)} / ${formatCredit(summary.artRequired)}"
            val artColor = when {
                summary.artExempt || summary.artRemaining <= 0.0 -> LxStateSuccess
                else -> LxAccentText
            }
            OverviewMetric(
                value = artValue,
                label = if (summary.artExempt) "艺术/专升本" else "美育类（必满）",
                valueColor = artColor,
                modifier = Modifier.weight(1f),
            )
            OverviewMetric(
                value = formatCredit(summary.campusCredits),
                label = "校内公选",
                valueColor = LxText,
                modifier = Modifier.weight(1f),
            )
            OverviewMetric(
                value = formatCredit(summary.onlineCredits),
                label = "网络公选",
                valueColor = LxText,
                modifier = Modifier.weight(1f),
            )
        }

        Row(
            modifier = Modifier.padding(top = 14.dp).fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ElectiveCategory.assignable.forEach { cat ->
                val value = summary.creditsByCategory[cat] ?: 0.0
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(LxRadiusControl))
                        .background(LxTint)
                        .padding(vertical = 8.dp, horizontal = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        text = formatCredit(value),
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = LxText,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                    Text(
                        text = cat.shortLabel,
                        fontSize = 11.sp,
                        color = LxTextMuted,
                        modifier = Modifier.padding(top = 2.dp),
                    )
                }
            }
        }
    }
}

@Composable
private fun OverviewMetric(
    value: String,
    label: String,
    valueColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier = Modifier,
) {
    Column(modifier = modifier) {
        Text(
            text = value,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = valueColor,
            style = TextStyle(fontFeatureSettings = "tnum"),
        )
        Text(
            text = label,
            fontSize = 11.sp,
            color = LxTextMuted,
            modifier = Modifier.padding(top = 3.dp),
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ElectivePlanCard(plan: ElectivePlan) {
    LxPanel(
        modifier = Modifier.padding(horizontal = 20.dp, vertical = 4.dp).fillMaxWidth(),
        padding = 16.dp,
    ) {
        Text(
            text = plan.title,
            fontSize = 14.5.sp,
            fontWeight = FontWeight.SemiBold,
            color = LxText,
            lineHeight = 21.sp,
        )
        Text(
            text = plan.detail,
            fontSize = 12.5.sp,
            color = LxTextMuted,
            lineHeight = 19.sp,
            modifier = Modifier.padding(top = 6.dp),
        )
        if (plan.tags.isNotEmpty()) {
            FlowRow(
                modifier = Modifier.padding(top = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                plan.tags.forEach { tag ->
                    val bg = when {
                        tag.positive -> LxStateSuccess.copy(alpha = 0.12f)
                        tag.highlighted -> LxAccent.copy(alpha = 0.12f)
                        else -> LxTint
                    }
                    val fg = when {
                        tag.positive -> LxStateSuccess
                        tag.highlighted -> LxAccentText
                        else -> LxTextSecondary
                    }
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(bg)
                            .padding(horizontal = 8.dp, vertical = 3.dp),
                    ) {
                        Text(tag.text, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, color = fg)
                    }
                }
            }
        }
    }
}

@Composable
private fun ElectiveSegmentedTabs(
    activeTab: ElectiveTab,
    takenCount: Int,
    onSelect: (ElectiveTab) -> Unit,
) {
    Row(
        modifier = Modifier
            .padding(start = 20.dp, end = 20.dp, top = 18.dp)
            .fillMaxWidth()
            .clip(RoundedCornerShape(LxRadiusControl))
            .background(LxTint)
            .padding(3.dp),
        horizontalArrangement = Arrangement.spacedBy(3.dp),
    ) {
        SegmentTabButton(
            label = "可选课程",
            selected = activeTab == ElectiveTab.RECOMMEND,
            onClick = { onSelect(ElectiveTab.RECOMMEND) },
            modifier = Modifier.weight(1f),
        )
        SegmentTabButton(
            label = "已修记录 · $takenCount",
            selected = activeTab == ElectiveTab.TAKEN,
            onClick = { onSelect(ElectiveTab.TAKEN) },
            modifier = Modifier.weight(1f),
        )
    }
}

@Composable
private fun SegmentTabButton(
    label: String,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Box(
        modifier = modifier
            .height(34.dp)
            .clip(RoundedCornerShape(7.dp))
            .background(if (selected) LxSurface else androidx.compose.ui.graphics.Color.Transparent)
            .lxPressable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = label,
            fontSize = 13.5.sp,
            fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium,
            color = if (selected) LxText else LxTextMuted,
        )
    }
}

@Composable
private fun ElectiveFilterRow(
    activeFilter: ElectiveFilter,
    onSelect: (ElectiveFilter) -> Unit,
) {
    Row(
        modifier = Modifier
            .padding(top = 12.dp, bottom = 2.dp)
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 20.dp),
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        ElectiveFilter.entries.forEach { filter ->
            val selected = filter == activeFilter
            Box(
                modifier = Modifier
                    .clip(RoundedCornerShape(LxRadiusSm))
                    .background(if (selected) LxText else LxSurface)
                    .then(
                        if (!selected) Modifier.border(0.5.dp, LxHairline, RoundedCornerShape(LxRadiusSm))
                        else Modifier,
                    )
                    .lxPressable(onClick = { onSelect(filter) })
                    .padding(horizontal = 11.dp, vertical = 5.dp),
            ) {
                Text(
                    text = filter.label,
                    fontSize = 12.5.sp,
                    fontWeight = FontWeight.Medium,
                    color = if (selected) LxCanvas else LxTextSecondary,
                )
            }
        }
    }
}

@Composable
private fun CatalogCourseRow(item: CatalogRecommendationItem) {
    val course = item.course
    val meta = listOfNotNull(
        course.resolvedCategory.label,
        course.platform.takeIf { it.isNotBlank() },
        course.school.takeIf { it.isNotBlank() && it != "本校开设" },
        course.restricted.takeIf { it.isNotBlank() }?.let { "限：$it" },
    ).joinToString(" · ")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .alpha(if (item.isTaken) 0.55f else 1f)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = course.name,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = LxText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (item.isTaken) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(LxStateSuccess.copy(alpha = 0.12f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text("已修", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = LxStateSuccess)
                    }
                }
            }
            Text(
                text = meta,
                fontSize = 12.sp,
                color = LxTextMuted,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp),
            )
        }
        Column(
            modifier = Modifier.padding(start = 12.dp),
            horizontalAlignment = Alignment.End,
        ) {
            Text(
                text = "${formatCredit(course.credit)} 分",
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = LxText,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
            Text(
                text = course.resolvedMode.label,
                fontSize = 11.sp,
                color = LxTextMuted,
                modifier = Modifier.padding(top = 3.dp),
            )
        }
    }
}

@Composable
private fun TakenElectiveRow(
    course: TakenElective,
    onClick: () -> Unit,
) {
    val unclassified = course.category == ElectiveCategory.UNCLASSIFIED
    val meta = listOfNotNull(
        course.termLabel.takeIf { it.isNotBlank() },
        course.platform.takeIf { it.isNotBlank() },
        course.score.takeIf { it.isNotBlank() }?.let { "成绩 $it" },
    ).joinToString(" · ")

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .lxPressable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    text = course.courseName,
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = LxText,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (unclassified) {
                    Box(
                        modifier = Modifier
                            .clip(RoundedCornerShape(6.dp))
                            .background(LxAccent.copy(alpha = 0.12f))
                            .padding(horizontal = 6.dp, vertical = 2.dp),
                    ) {
                        Text("点此归类", fontSize = 11.sp, fontWeight = FontWeight.Medium, color = LxAccentText)
                    }
                }
            }
            Text(
                text = meta,
                fontSize = 12.sp,
                color = LxTextMuted,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.padding(top = 4.dp),
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
        }
        Column(
            modifier = Modifier.padding(start = 12.dp),
            horizontalAlignment = Alignment.End,
        ) {
            Text(
                text = "${formatCredit(course.credit)} 分",
                fontSize = 14.5.sp,
                fontWeight = FontWeight.SemiBold,
                color = LxText,
                style = TextStyle(fontFeatureSettings = "tnum"),
            )
            Text(
                text = course.category.label,
                fontSize = 11.sp,
                fontWeight = FontWeight.Medium,
                color = if (unclassified) LxAccentText else LxTextMuted,
                modifier = Modifier.padding(top = 3.dp),
            )
        }
    }
}
