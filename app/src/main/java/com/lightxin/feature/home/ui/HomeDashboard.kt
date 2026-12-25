package com.lightxin.feature.home.ui

import com.lightxin.core.designsystem.theme.LxAccent
import com.lightxin.core.designsystem.theme.LxSurface
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.navigation.NavHostController
import com.lightxin.core.designsystem.component.LocalLxWindowWidthClass
import com.lightxin.core.designsystem.component.LxSessionBanner
import com.lightxin.core.designsystem.component.LxWindowWidthClass
import com.lightxin.core.designsystem.component.rememberLxPullToRefreshState
import com.lightxin.core.designsystem.component.LxCard
import com.lightxin.core.designsystem.component.LxEmptyHint
import com.lightxin.core.designsystem.component.LxErrorHint
import com.lightxin.core.designsystem.component.LxSkeletonBlock
import com.lightxin.core.designsystem.theme.LxCategoryColors
import com.lightxin.core.designsystem.theme.LxInk
import com.lightxin.core.designsystem.theme.LxInkMuted
import com.lightxin.core.designsystem.theme.LxMotion
import com.lightxin.core.designsystem.theme.LxSage
import com.lightxin.core.designsystem.theme.LxSand
import com.lightxin.core.designsystem.theme.LxTerra
import com.lightxin.core.designsystem.theme.NewsreaderLarge
import com.lightxin.feature.checkin.domain.CheckinTask
import com.lightxin.feature.exam.domain.ParsedExamItem
import com.lightxin.feature.holiday.domain.HolidayTask
import com.lightxin.feature.home.domain.SectionSchedule
import com.lightxin.feature.running.domain.RunningDashboard
import com.lightxin.feature.schedule.domain.Course
import com.lightxin.navigation.Routes
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.max

// 日目标固定值（当前数据模型无专用字段；若后端后续提供，改读该字段）
private const val DAILY_TARGET_KM = 3.0

// 查寝签到条件渲染窗口：开始前 4 小时内才出现在首页
private const val CHECKIN_VISIBLE_HOURS_BEFORE = 4

// 副标题 / 场景每分钟重算一次，驱动“还有 12 分钟上课”等分钟级文案
private const val SUBTITLE_TICK_MS = 60_000L

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun HomeDashboard(
    viewModel: HomeViewModel,
    modifier: Modifier = Modifier,
    navController: NavHostController,
    onTabSelected: (Int) -> Unit,
    onRelogin: () -> Unit = {},
    playEntrance: Boolean = true,
    onEntranceLeft: () -> Unit = {},
) {
    val uiState by viewModel.uiState.collectAsState()
    val widthClass = LocalLxWindowWidthClass.current
    val isWide = widthClass != LxWindowWidthClass.Compact
    // 仅横屏 Expanded 双列 Bento；竖屏 Medium（600–839dp）保持单列限宽居中，贴合 2~4 张卡片的信息密度
    val useTwoColumns = widthClass.supportsTwoPane
    // 首页内容被切走（换 Tab / 进二级页）即视为入场已播，回来时卡片直接就位
    DisposableEffect(Unit) { onDispose(onEntranceLeft) }

    // 生命周期：ON_PAUSE 记录时间戳，ON_RESUME 触发副标题轮换判定 + 重算场景
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { viewModel.onResumed() }
    LifecycleEventEffect(Lifecycle.Event.ON_PAUSE) { viewModel.onPaused() }

    // 前台定时器：每分钟重算副标题，驱动分钟级场景文案
    LaunchedEffect(Unit) {
        while (true) {
            delay(SUBTITLE_TICK_MS)
            viewModel.recomputeSubtitle()
        }
    }

    val refreshState = rememberLxPullToRefreshState()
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
        modifier = modifier.fillMaxSize(),
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState()),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                modifier = Modifier
                    .then(
                        if (isWide) {
                            Modifier.widthIn(max = if (useTwoColumns) 960.dp else 640.dp)
                        } else {
                            Modifier
                        },
                    )
                    .fillMaxWidth()
                    .padding(top = 24.dp, bottom = 16.dp), // 状态栏与页标题之间 24dp
            ) {
                // ── 问候 + 副标 ──
                GreetingSection(
                    userName = uiState.userName,
                    subtitle = uiState.subtitle,
                    modifier = Modifier.padding(horizontal = 24.dp),
                )

                when (uiState.sessionAlert) {
                    SessionAlert.LoginExpired -> {
                        Spacer(modifier = Modifier.height(16.dp))
                        MainSessionExpiredBanner(
                            onRelogin = onRelogin,
                            modifier = Modifier.padding(horizontal = 24.dp),
                        )
                    }
                    SessionAlert.AiClassBlocked -> {
                        Spacer(modifier = Modifier.height(16.dp))
                        LxSessionBanner(
                            title = "AI 课堂已在其他设备登录",
                            body = "AI 课堂签到暂不可用",
                            onAction = onRelogin,
                            modifier = Modifier.padding(horizontal = 24.dp),
                        )
                    }
                    null -> Unit
                }

                Spacer(modifier = Modifier.height(22.dp))

                // ── 陶土横线（叙事切换：问候 → 下一节）──
                SectionRule()

                Spacer(modifier = Modifier.height(22.dp))

                if (uiState.isLoading) {
                    // "下一节" headline 占位
                    Box(modifier = Modifier.padding(horizontal = 24.dp)) {
                        Text(
                            text = "正在加载…",
                            fontFamily = NewsreaderLarge,
                            fontWeight = FontWeight.Medium,
                            fontSize = 22.sp,
                            color = LxInkMuted,
                        )
                    }
                    Spacer(modifier = Modifier.height(18.dp))
                    if (useTwoColumns) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            HomeSkeletonCard(modifier = Modifier.weight(1.1f))
                            HomeSkeletonCard(modifier = Modifier.weight(0.9f))
                        }
                    } else {
                        Column(
                            modifier = Modifier.padding(horizontal = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            repeat(2) { HomeSkeletonCard() }
                        }
                    }
                } else {
                    val data = uiState.dashboardData
                    val errors = uiState.errors

                    // ── "下一节" headline（非卡片，叙事主角）──
                    StaggeredCard(play = playEntrance, index = 0) {
                        NextClassHeadline(
                            courses = data.todayCourses,
                            tomorrowFirstSection = data.tomorrowFirstSection,
                            todayKnown = data.todayKnown,
                            modifier = Modifier.padding(horizontal = 24.dp),
                        )
                    }

                    Spacer(modifier = Modifier.height(18.dp))

                    if (useTwoColumns) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp),
                            horizontalArrangement = Arrangement.spacedBy(14.dp),
                            verticalAlignment = Alignment.Top,
                        ) {
                            Column(
                                modifier = Modifier.weight(1.1f),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                StaggeredCard(play = playEntrance, index = 1) {
                                    TodayCourseCard(
                                        courses = data.todayCourses,
                                        currentWeek = data.currentWeek,
                                        error = errors["schedule"],
                                        todayKnown = data.todayKnown,
                                        syncedAt = data.scheduleSyncedAt,
                                        onClick = { onTabSelected(1) },
                                    )
                                }

                                if (data.upcomingExams.isNotEmpty()) {
                                    StaggeredCard(play = playEntrance, index = 2) {
                                        ExamScheduleCard(
                                            exams = data.upcomingExams,
                                            onClick = {
                                                navController.navigate(Routes.EXAM_SCHEDULE) { launchSingleTop = true }
                                            },
                                        )
                                    }
                                }
                            }

                            Column(
                                modifier = Modifier.weight(0.9f),
                                verticalArrangement = Arrangement.spacedBy(14.dp),
                            ) {
                                StaggeredCard(play = playEntrance, index = 2) {
                                    RunningCard(
                                        dashboard = data.runningProgress,
                                        isLoading = uiState.isRunningLoading,
                                        error = errors["running"],
                                        onClick = {
                                            navController.navigate(Routes.RUNNING_HOME) { launchSingleTop = true }
                                        },
                                    )
                                }

                                data.nextCheckin?.takeIf(::shouldShowCheckin)?.let { task ->
                                    StaggeredCard(play = playEntrance, index = 3) {
                                        CheckinCard(
                                            task = task,
                                            onClick = {
                                                navController.navigate(Routes.CHECKIN_LIST) { launchSingleTop = true }
                                            },
                                        )
                                    }
                                }

                                data.holidayTask?.takeIf(::shouldShowHoliday)?.let { task ->
                                    StaggeredCard(play = playEntrance, index = 4) {
                                        HolidayCard(
                                            task = task,
                                            onClick = {
                                                navController.navigate(Routes.CHECKIN_LIST) { launchSingleTop = true }
                                            },
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Column(
                            modifier = Modifier.padding(horizontal = 20.dp),
                            verticalArrangement = Arrangement.spacedBy(14.dp),
                        ) {
                            StaggeredCard(play = playEntrance, index = 1) {
                                TodayCourseCard(
                                    courses = data.todayCourses,
                                    currentWeek = data.currentWeek,
                                    error = errors["schedule"],
                                    todayKnown = data.todayKnown,
                                    syncedAt = data.scheduleSyncedAt,
                                    onClick = { onTabSelected(1) },
                                )
                            }

                            if (data.upcomingExams.isNotEmpty()) {
                                StaggeredCard(play = playEntrance, index = 2) {
                                    ExamScheduleCard(
                                        exams = data.upcomingExams,
                                        onClick = {
                                            navController.navigate(Routes.EXAM_SCHEDULE) { launchSingleTop = true }
                                        },
                                    )
                                }
                            }

                            StaggeredCard(play = playEntrance, index = 2) {
                                RunningCard(
                                    dashboard = data.runningProgress,
                                    isLoading = uiState.isRunningLoading,
                                    error = errors["running"],
                                    onClick = {
                                        navController.navigate(Routes.RUNNING_HOME) { launchSingleTop = true }
                                    },
                                )
                            }

                            data.nextCheckin?.takeIf(::shouldShowCheckin)?.let { task ->
                                StaggeredCard(play = playEntrance, index = 3) {
                                    CheckinCard(
                                        task = task,
                                        onClick = {
                                            navController.navigate(Routes.CHECKIN_LIST) { launchSingleTop = true }
                                        },
                                    )
                                }
                            }

                            data.holidayTask?.takeIf(::shouldShowHoliday)?.let { task ->
                                StaggeredCard(play = playEntrance, index = 4) {
                                    HolidayCard(
                                        task = task,
                                        onClick = {
                                            navController.navigate(Routes.CHECKIN_LIST) { launchSingleTop = true }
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

@Composable
private fun HomeSkeletonCard(modifier: Modifier = Modifier) {
    LxCard(modifier = modifier) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            LxSkeletonBlock(height = 14.dp, widthFraction = 0.35f)
            Spacer(Modifier.height(14.dp))
            LxSkeletonBlock(height = 16.dp, widthFraction = 0.72f)
            Spacer(Modifier.height(8.dp))
            LxSkeletonBlock(height = 12.dp, widthFraction = 0.48f)
        }
    }
}

// ═══════════════ 登录态降级横幅 ═══════════════

@Composable
private fun GreetingSection(
    userName: String,
    subtitle: String,
    modifier: Modifier = Modifier,
) {
    val hour = remember { LocalTime.now().hour }
    val greeting = remember(hour) {
        when (hour) {
            in 0..5 -> "夜深了"
            in 6..11 -> "早上好"
            in 12..17 -> "下午好"
            else -> "晚上好"
        }
    }

    Column(modifier = modifier) {
        // 陶土衬线主标（陶土色用法 1/2）
        Text(
            text = if (userName.isNotBlank()) "$greeting，$userName" else greeting,
            style = MaterialTheme.typography.headlineLarge,
            color = LxTerra,
        )

        Spacer(modifier = Modifier.height(5.dp))

        // 副标：衬线 italic + 墨灰；切换时旧文字向上淡出，新文字从下方淡入（文档 3.4）
        AnimatedContent(
            targetState = subtitle,
            transitionSpec = {
                (fadeIn(tween(LxMotion.BannerMs, delayMillis = LxMotion.BannerDelayMs)) +
                    slideInVertically(tween(LxMotion.BannerMs, delayMillis = LxMotion.BannerDelayMs)) { it / 2 })
                    .togetherWith(
                        fadeOut(tween(LxMotion.BannerMs)) +
                            slideOutVertically(tween(LxMotion.BannerMs)) { -it / 2 },
                    )
            },
            label = "subtitle-switch",
        ) { text ->
            Text(
                text = text,
                fontFamily = NewsreaderLarge,
                fontStyle = FontStyle.Italic,
                fontWeight = FontWeight.Normal,
                fontSize = 15.sp,
                lineHeight = 21.sp,
                color = LxInkMuted,
            )
        }
    }
}

// ═══════════════ 陶土横线 ═══════════════

@Composable
private fun SectionRule() {
    // 陶土色用法 2/2：1px 陶土 0.18 透明，与文本同水平（左右 24dp）
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 24.dp)
            .height(1.dp)
            .background(LxTerra.copy(alpha = 0.18f)),
    )
}

// ═══════════════ "下一节" headline ═══════════════

@Composable
private fun NextClassHeadline(
    courses: List<Course>,
    tomorrowFirstSection: Int?,
    todayKnown: Boolean,
    modifier: Modifier = Modifier,
) {
    val now = remember { LocalTime.now() }
    val headline = remember(courses, tomorrowFirstSection, todayKnown, now) {
        if (todayKnown) buildNextClassHeadline(courses, tomorrowFirstSection, now) else "课表暂未同步"
    }
    Text(
        text = headline,
        modifier = modifier,
        fontFamily = NewsreaderLarge,
        fontWeight = FontWeight.Medium,
        fontSize = 22.sp,
        lineHeight = 30.sp,
        color = LxInk,
    )
}

private fun buildNextClassHeadline(
    courses: List<Course>,
    tomorrowFirstSection: Int?,
    now: LocalTime,
): String {
    if (courses.isEmpty()) {
        return if (tomorrowFirstSection != null) {
            "明天第 $tomorrowFirstSection 节开课"
        } else {
            "今天没有课程安排"
        }
    }
    val current = courses.firstOrNull { c ->
        val s = SectionSchedule.startOf(c.startSection) ?: return@firstOrNull false
        val e = SectionSchedule.endOf(c.endSection) ?: return@firstOrNull false
        now >= s && now < e
    }
    if (current != null) {
        return "正在上 · ${current.name} · ${current.room}"
    }
    val next = courses.firstOrNull { c ->
        val s = SectionSchedule.startOf(c.startSection) ?: return@firstOrNull false
        now < s
    }
    if (next != null) {
        val start = SectionSchedule.startOf(next.startSection)
        val clock = if (start != null) {
            String.format(Locale.CHINA, "%02d:%02d", start.hour, start.minute)
        } else {
            "第 ${next.startSection} 节"
        }
        return "下一节 · ${next.name} · ${next.room} · $clock"
    }
    return if (tomorrowFirstSection != null) {
        "明天第 $tomorrowFirstSection 节开课"
    } else {
        "今天的课全部结束"
    }
}

// ═══════════════ 通用 stagger 动画 ═══════════════

@Composable
private fun StaggeredCard(play: Boolean, index: Int, content: @Composable () -> Unit) {
    // 只在首次进入时播；7 月手感：350ms 上移 1/3 卡高，每档 60ms 错峰。
    var visible by remember { mutableStateOf(!play) }
    LaunchedEffect(Unit) {
        if (visible) return@LaunchedEffect
        delay(index * LxMotion.CardStaggerMs.toLong())
        visible = true
    }
    val fadeSpec = tween<Float>(LxMotion.CardEnterMs, easing = LxMotion.EaseEnter)
    val slideSpec = tween<IntOffset>(LxMotion.CardEnterMs, easing = LxMotion.EaseEnter)
    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(fadeSpec) +
            slideInVertically(slideSpec) { (it * LxMotion.CardShiftFraction).toInt() },
    ) { content() }
}

// ═══════════════ 今日课程 ═══════════════

@Composable
private fun TodayCourseCard(
    courses: List<Course>,
    currentWeek: Int,
    error: String?,
    todayKnown: Boolean,
    syncedAt: Long?,
    onClick: () -> Unit,
) {
    // badge 改为承载"星期"（课数在列表里可见，不重复）
    val weekdayLabel = remember {
        val idx = java.time.LocalDate.now().dayOfWeek.value - 1
        listOf("星期一", "星期二", "星期三", "星期四", "星期五", "星期六", "星期日")[idx]
    }
    DashboardCard(
        title = "今日课程",
        badge = if (currentWeek > 0) "第 $currentWeek 周 · $weekdayLabel" else weekdayLabel,
        onClick = onClick,
    ) {
        when {
            !todayKnown -> LxErrorHint(error ?: "课表暂未同步，联网后可更新")
            courses.isEmpty() -> LxEmptyHint("今天没有课，好好休息")
            else -> {
                courses.take(3).forEach { course ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(vertical = 5.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        val color = LxCategoryColors[
                            (course.name.hashCode() and 0x7FFFFFFF) % LxCategoryColors.size
                        ]
                        // 唯一保留的彩色：左侧 3dp 竖条（与课表页块色联动，维持"分类"语义）
                        Box(
                            modifier = Modifier
                                .size(width = 3.dp, height = 36.dp)
                                .clip(RoundedCornerShape(2.dp))
                                .background(color),
                        )
                        Spacer(modifier = Modifier.width(12.dp))
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                text = course.name,
                                fontSize = 14.5.sp,
                                fontWeight = FontWeight.Medium,
                                lineHeight = 19.sp,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                            Text(
                                text = "第${course.startSection}-${course.endSection}节 · ${course.room}",
                                fontSize = 12.sp,
                                color = LxInkMuted,
                            )
                        }
                    }
                }
                if (courses.size > 3) {
                    Text(
                        text = "还有 ${courses.size - 3} 节课...",
                        style = MaterialTheme.typography.labelSmall,
                        color = LxInkMuted,
                        modifier = Modifier.padding(top = 4.dp),
                    )
                }
            }
        }
        if (todayKnown && error != null) {
            val time = syncedAt?.let {
                java.time.format.DateTimeFormatter.ofPattern("MM月dd日 HH:mm")
                    .withZone(com.lightxin.feature.schedule.data.local.SCHOOL_ZONE).format(java.time.Instant.ofEpochMilli(it))
            }
            Text("正在显示本地课表" + (time?.let { " · 上次同步 $it" } ?: ""),
                style = MaterialTheme.typography.labelSmall, color = LxInkMuted,
                modifier = Modifier.padding(top = 6.dp))
        }
    }
}

// ═══════════════ 查寝签到（条件渲染）═══════════════

private fun shouldShowCheckin(task: CheckinTask?): Boolean {
    if (task == null) return false
    val start = parseHourMinute(task.startTime) ?: return false
    val now = LocalTime.now()
    val nowMin = now.hour * 60 + now.minute
    val startMin = start.first * 60 + start.second
    val diffMin = startMin - nowMin
    // 开始前 4 小时内 OR 已在窗口内（start..end 之间即 diff <= 0 但未过期）
    return diffMin in -(CHECKIN_VISIBLE_HOURS_BEFORE * 60)..(CHECKIN_VISIBLE_HOURS_BEFORE * 60)
}

private fun parseHourMinute(raw: String): Pair<Int, Int>? {
    val trimmed = raw.trim()
    if (trimmed.isEmpty()) return null
    val parts = trimmed.split(":", "：").mapNotNull { it.toIntOrNull() }
    if (parts.size < 2) return null
    return parts[0] to parts[1]
}

@Composable
private fun CheckinCard(task: CheckinTask, onClick: () -> Unit) {
    DashboardCard(
        title = "查寝签到",
        onClick = onClick,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            // 待签到卡片不需要常驻脉冲：保留一个静态圆点作为状态锚点。
            Box(
                modifier = Modifier
                    .size(8.dp)
                    .clip(CircleShape)
                    .background(LxTerra),
            )
            Spacer(modifier = Modifier.width(10.dp))
            Column {
                Text(
                    text = task.taskName.ifBlank { "查寝签到" },
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                    text = buildString {
                        append(task.startTime)
                        if (task.endTime.isNotBlank()) append(" ~ ${task.endTime}")
                    },
                    fontSize = 12.sp,
                    color = LxInkMuted,
                )
            }
        }
    }
}

@Composable
private fun PulseDot(color: Color) {
    val trans = rememberInfiniteTransition(label = "pulse")
    val a by trans.animateFloat(
        initialValue = 0.80f,
        targetValue = 0.50f,
        animationSpec = infiniteRepeatable(tween(LxMotion.PulseMs), RepeatMode.Reverse),
        label = "pulseA",
    )
    Box(
        modifier = Modifier
            .size(8.dp)
            .alpha(a)
            .clip(CircleShape)
            .background(color),
    )
}

// ═══════════════ 考试安排（有待考场次时浮现） ═══════════════

@Composable
private fun ExamScheduleCard(exams: List<ParsedExamItem>, onClick: () -> Unit) {
    val next = exams.firstOrNull() ?: return
    val seatText = next.raw.seatNumber.takeIf { it.isNotBlank() }?.let { "${it} 号座" }.orEmpty()
    val meta = listOfNotNull(
        "${next.dateMd.replace('/', '-')} ${next.timeRange}".takeIf { next.timeRange.isNotBlank() },
        next.raw.room.takeIf { it.isNotBlank() },
    ).joinToString(" · ")
    val title = if (exams.size > 1) "考试安排 · 共 ${exams.size} 场" else "考试安排"

    DashboardCard(
        title = title,
        onClick = onClick,
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Row(
                modifier = Modifier.weight(1f),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                if (next.isUrgent) {
                    PulseDot(color = LxTerra)
                    Spacer(modifier = Modifier.width(10.dp))
                }
                Column {
                    Text(
                        text = next.raw.courseName,
                        fontSize = 14.5.sp,
                        fontWeight = FontWeight.Medium,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                    if (meta.isNotBlank()) {
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = meta,
                            fontSize = 12.sp,
                            color = LxInkMuted,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            style = TextStyle(fontFeatureSettings = "tnum"),
                        )
                    }
                }
            }
            Column(
                modifier = Modifier.padding(start = 12.dp),
                horizontalAlignment = Alignment.End,
            ) {
                val cd = next.countdownLabel()
                if (cd.isNotBlank()) {
                    Text(
                        text = cd,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.SemiBold,
                        color = if (next.isUrgent) LxTerra else LxInk,
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                }
                if (seatText.isNotBlank()) {
                    Text(
                        text = seatText,
                        fontSize = 11.5.sp,
                        color = LxInkMuted,
                        modifier = Modifier.padding(top = 2.dp),
                        style = TextStyle(fontFeatureSettings = "tnum"),
                    )
                }
            }
        }
    }
}

// ═══════════════ 节假日离返校登记 ═══════════════

private fun shouldShowHoliday(task: HolidayTask?): Boolean {
    if (task == null) return false
    val formatter = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm")
    val now = LocalDateTime.now()
    val start = runCatching { LocalDateTime.parse(task.registerStartDate, formatter) }.getOrNull() ?: return false
    val end = runCatching { LocalDateTime.parse(task.registerEndDate, formatter) }.getOrNull() ?: return false
    return now in start..end
}

@Composable
private fun HolidayCard(task: HolidayTask, onClick: () -> Unit) {
    val now = remember { LocalDateTime.now() }
    val formatter = remember { DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm") }
    val registerStart = remember(task.registerStartDate) {
        runCatching { LocalDateTime.parse(task.registerStartDate, formatter) }.getOrNull()
    }
    val registerEnd = remember(task.registerEndDate) {
        runCatching { LocalDateTime.parse(task.registerEndDate, formatter) }.getOrNull()
    }
    val isUrgent = remember(now, registerEnd) {
        if (registerEnd == null) false
        else java.time.Duration.between(now, registerEnd).toHours() < 24
    }

    DashboardCard(
        title = "节假日登记",
        onClick = onClick,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (isUrgent) {
                PulseDot(color = LxTerra)
                Spacer(modifier = Modifier.width(10.dp))
            }
            Column {
                Text(
                    text = task.name.ifBlank { "节假日登记" },
                    fontSize = 14.5.sp,
                    fontWeight = FontWeight.Medium,
                )
                Spacer(modifier = Modifier.height(1.dp))
                Text(
                    text = "登记截止 ${task.registerEndDate}",
                    fontSize = 12.sp,
                    color = LxInkMuted,
                )
            }
        }
    }
}

// ═══════════════ 运动进度 ═══════════════

@Composable
private fun RunningCard(
    dashboard: RunningDashboard?,
    isLoading: Boolean,
    error: String?,
    onClick: () -> Unit,
) {
    // badge 承载互补信息（body 说"离完成还差 X"，badge 说"目标 3 km"）
    val targetBadge = "目标 ${DAILY_TARGET_KM.toInt()} km"
    DashboardCard(
        title = "运动进度",
        badge = targetBadge,
        onClick = onClick,
    ) {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .defaultMinSize(minHeight = 54.dp),
            contentAlignment = Alignment.CenterStart,
        ) {
            when {
                dashboard != null -> {
                    val dailyProgress = (dashboard.todayKm / DAILY_TARGET_KM).coerceIn(0.0, 1.0).toFloat()
                    val remaining = max(DAILY_TARGET_KM - dashboard.todayKm, 0.0)

                    Row(
                        modifier = Modifier.defaultMinSize(minHeight = 54.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Box(contentAlignment = Alignment.Center, modifier = Modifier.size(54.dp)) {
                            CircularProgressIndicator(
                                progress = { 1f },
                                modifier = Modifier.size(54.dp),
                                strokeWidth = 4.5.dp,
                                color = LxSand,
                                trackColor = Color.Transparent,
                                strokeCap = StrokeCap.Round,
                            )
                            CircularProgressIndicator(
                                progress = { dailyProgress },
                                modifier = Modifier.size(54.dp),
                                strokeWidth = 4.5.dp,
                                color = LxSage,
                                trackColor = Color.Transparent,
                                strokeCap = StrokeCap.Round,
                            )
                            Text(
                                text = String.format(Locale.CHINA, "%.0f%%", dailyProgress * 100),
                                fontSize = 13.sp,
                                fontWeight = FontWeight.SemiBold,
                                lineHeight = 13.sp,
                                style = androidx.compose.ui.text.TextStyle(fontFeatureSettings = "tnum"),
                            )
                        }

                        Column(
                            modifier = Modifier
                                .weight(1f)
                                .defaultMinSize(minHeight = 54.dp),
                            verticalArrangement = Arrangement.Center,
                        ) {
                            Text(
                                text = "今日 ${formatKm(dashboard.todayKm)} km",
                                fontSize = 15.sp,
                                fontWeight = FontWeight.Medium,
                                lineHeight = 19.sp,
                            )
                            Spacer(modifier = Modifier.height(4.dp))
                            val subtitle = if (dashboard.todayKm >= DAILY_TARGET_KM) {
                                "今日目标已达成"
                            } else {
                                "离完成还差 ${formatKm(remaining)} km"
                            }
                            Text(
                                text = subtitle,
                                fontSize = 12.sp,
                                color = LxInkMuted,
                                lineHeight = 16.sp,
                            )
                        }
                    }
                }
                isLoading -> {
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .defaultMinSize(minHeight = 54.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        LxSkeletonBlock(
                            height = 54.dp,
                            modifier = Modifier
                                .size(54.dp)
                                .clip(CircleShape),
                        )
                        Column(
                            modifier = Modifier.weight(1f),
                            verticalArrangement = Arrangement.Center,
                        ) {
                            LxSkeletonBlock(height = 15.dp, widthFraction = 0.45f)
                            Spacer(modifier = Modifier.height(8.dp))
                            LxSkeletonBlock(height = 12.dp, widthFraction = 0.62f)
                        }
                    }
                }
                error != null -> LxErrorHint(error)
                else -> LxEmptyHint("暂无运动数据")
            }
        }
    }
}

// ═══════════════ 通用卡片容器 ═══════════════

@Composable
private fun DashboardCard(
    title: String,
    badge: String? = null,
    onClick: () -> Unit,
    content: @Composable () -> Unit,
) {
    LxCard(onClick = onClick) {
        Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
            // 卡头去图标色块：仅 [serif 标题] ──── [墨灰 badge]
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(bottom = 14.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleMedium,
                    modifier = Modifier.weight(1f),
                )
                if (badge != null) {
                    BadgeText(text = badge)
                }
            }
            content()
        }
    }
}

/** 纯 12sp 墨灰 sans 小字 — 去掉胶囊背景，只承载卡片内没有的信息 */
@Composable
private fun BadgeText(text: String) {
    Text(
        text = text,
        fontSize = 12.sp,
        color = LxInkMuted,
    )
}

private fun formatKm(value: Double): String =
    if (value % 1.0 == 0.0) String.format(Locale.CHINA, "%.0f", value)
    else String.format(Locale.CHINA, "%.2f", value)
