package com.lightxin.feature.aiclass.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.Login
import androidx.compose.material.icons.filled.CameraAlt
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Class
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import com.lightxin.core.designsystem.component.FifMappingErrorPage
import com.lightxin.core.designsystem.component.LocalLxWindowWidthClass
import com.lightxin.core.designsystem.component.LxBottomSheet
import com.lightxin.core.designsystem.component.LxCard
import com.lightxin.core.designsystem.component.LxContentContainer
import com.lightxin.core.designsystem.component.LxErrorState
import com.lightxin.core.designsystem.component.LxFloatingAction
import com.lightxin.core.designsystem.component.LxGroupCard
import com.lightxin.core.designsystem.component.LxGroupDivider
import com.lightxin.core.designsystem.component.LxInput
import com.lightxin.core.designsystem.component.LxNavBar
import com.lightxin.core.designsystem.component.LxPageHeader
import com.lightxin.core.designsystem.component.LxPaneEmptyState
import com.lightxin.core.designsystem.component.LxPrimaryButton
import com.lightxin.core.designsystem.component.LxSectionLabel
import com.lightxin.core.designsystem.component.LxSkeletonBlock
import com.lightxin.core.designsystem.component.LxSnackbarHost
import com.lightxin.core.designsystem.component.LxTwoPaneScaffold
import com.lightxin.core.designsystem.component.LxWindowWidthClass
import com.lightxin.core.designsystem.component.lxHeaderCollapsed
import com.lightxin.core.designsystem.component.lxPaneSelectedBackground
import com.lightxin.core.designsystem.theme.LxAccent
import com.lightxin.core.designsystem.theme.LxCanvas
import com.lightxin.core.designsystem.theme.LxSage
import com.lightxin.core.designsystem.theme.LxSageSoft
import com.lightxin.core.designsystem.theme.LxText
import com.lightxin.core.designsystem.theme.LxTextFaint
import com.lightxin.core.designsystem.theme.LxTextMuted
import com.lightxin.core.designsystem.theme.lxPressable
import com.lightxin.feature.aiclass.domain.AiCourse
import com.lightxin.feature.aiclass.domain.displayName
import com.lightxin.feature.aiclass.domain.studentCountText

@Composable
fun AiClassHomeScreen(
    onBack: () -> Unit,
    onRelogin: () -> Unit,
    onOpenScan: () -> Unit,
    onOpenCourseDetail: (classId: String) -> Unit,
    onOpenWorkingDetail: () -> Unit = {},
    modifier: Modifier = Modifier,
    viewModel: AiClassViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val mapping by viewModel.mappingRecovery.collectAsState()
    val mappingFailure = mapping.failure
    val error = uiState.error
    val signResult = uiState.signResult
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    var showSignResultSheet by rememberSaveable { mutableStateOf(false) }
    val widthClass = LocalLxWindowWidthClass.current
    val supportsTwoPane = widthClass.supportsTwoPane
    val isMedium = widthClass == LxWindowWidthClass.Medium
    var selectedClassId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedHomeworkCwId by rememberSaveable { mutableStateOf<String?>(null) }
    var selectedHomeworkTeachClassId by rememberSaveable { mutableStateOf<String?>(null) }

    BackHandler(enabled = supportsTwoPane && selectedHomeworkCwId != null) {
        selectedHomeworkCwId = null
    }

    LaunchedEffect(signResult) {
        showSignResultSheet = signResult != null
    }

    val leftScaffold: @Composable (Modifier) -> Unit = { scaffoldModifier ->
        Scaffold(
            modifier = scaffoldModifier,
            containerColor = LxCanvas,
            topBar = {
                LxNavBar(
                    onBack = onBack,
                    backLabel = if (supportsTwoPane) "我的" else null,
                    title = "AI 课堂",
                    collapsed = listState.lxHeaderCollapsed(),
                )
            },
            snackbarHost = { LxSnackbarHost(snackbarHostState) },
            floatingActionButton = {
                if (mappingFailure == null) {
                    LxFloatingAction(
                        text = "扫码",
                        icon = Icons.Default.CameraAlt,
                        onClick = onOpenScan,
                    )
                }
            },
        ) { padding ->
            val content: @Composable () -> Unit = {
                when {
                    mappingFailure != null -> FifMappingErrorPage(
                        failure = mappingFailure,
                        isRetrying = mapping.isRetrying,
                        onRetry = viewModel::retryMapping,
                        onRelogin = onRelogin,
                    )

                    error != null && uiState.courses.isEmpty() && !uiState.isLoading && !uiState.isCoursesRefreshing -> {
                        Box(
                            modifier = Modifier.fillMaxSize(),
                            contentAlignment = Alignment.Center,
                        ) {
                            LxErrorState(
                                message = error,
                                onRetry = viewModel::retry,
                            )
                        }
                    }

                    else -> AiClassContent(
                        uiState = uiState,
                        listState = listState,
                        selectedClassId = if (supportsTwoPane) selectedClassId else null,
                        onSubmitSignCode = viewModel::submitSignCode,
                        onOpenCourseDetail = { classId ->
                            if (supportsTwoPane) {
                                selectedHomeworkCwId = null
                                selectedClassId = classId
                            } else {
                                onOpenCourseDetail(classId)
                            }
                        },
                        onOpenWorkingDetail = {
                            if (supportsTwoPane) {
                                viewModel.openWorkingRecordDetail()
                                selectedHomeworkCwId = null
                                selectedClassId = "_working"
                            } else {
                                onOpenWorkingDetail()
                            }
                        },
                    )
                }
            }
            if (isMedium) {
                LxContentContainer(modifier = Modifier.padding(padding)) { content() }
            } else {
                Box(modifier = Modifier.padding(padding).fillMaxSize()) { content() }
            }
        }
    }

    if (supportsTwoPane) {
        val paneKey = when {
            selectedHomeworkCwId != null -> "hw:${selectedHomeworkCwId.orEmpty()}:${selectedHomeworkTeachClassId.orEmpty()}"
            selectedClassId != null -> "course:${selectedClassId.orEmpty()}"
            else -> "empty"
        }
        LxTwoPaneScaffold(
            paneKey = paneKey,
            leftPane = { leftScaffold(Modifier) },
            rightPane = { key ->
                when {
                    key.startsWith("hw:") -> {
                        val cw = selectedHomeworkCwId.orEmpty()
                        val tcid = selectedHomeworkTeachClassId.orEmpty()
                        AiHomeworkDetailScreen(
                            cwId = cw,
                            teachClassId = tcid,
                            onBack = { selectedHomeworkCwId = null },
                            onRelogin = onRelogin,
                        )
                    }
                    key.startsWith("course:") -> {
                        val classId = key.removePrefix("course:")
                        AiClassCourseDetailScreen(
                            classId = classId,
                            viewModel = viewModel,
                            onBack = { selectedClassId = null },
                            onRelogin = onRelogin,
                            onOpenHomeworkDetail = { cwId ->
                                val selectedCourse = viewModel.uiState.value.selectedCourse
                                val teachClassId = selectedCourse?.teachClassId.orEmpty()
                                    .ifBlank { selectedCourse?.classId.orEmpty() }
                                selectedHomeworkTeachClassId = teachClassId
                                selectedHomeworkCwId = cwId
                            },
                        )
                    }
                    else -> LxPaneEmptyState(
                        icon = Icons.Outlined.School,
                        title = "选择一门课程",
                        subtitle = "右栏将展示课程考勤与作业，点击作业可在右栏内继续查看",
                    )
                }
            },
            modifier = modifier,
        )
    } else {
        leftScaffold(modifier)
    }

    if (showSignResultSheet && signResult != null && mappingFailure == null) {
        LxBottomSheet(
            onDismiss = {
                showSignResultSheet = false
                viewModel.consumeSignResult()
            },
        ) {
            SignResultSheet(
                message = signResult,
                onConfirm = {
                    showSignResultSheet = false
                    viewModel.consumeSignResult()
                },
            )
        }
    }
}

@Composable
private fun SignResultSheet(
    message: String,
    onConfirm: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(56.dp)
                .background(LxSageSoft, CircleShape),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = Icons.Default.CheckCircle,
                contentDescription = null,
                tint = LxSage,
                modifier = Modifier.size(30.dp),
            )
        }
        Spacer(modifier = Modifier.height(16.dp))
        Text(
            text = "签到结果",
            fontSize = 18.sp,
            fontWeight = FontWeight.SemiBold,
            color = LxText,
        )
        Spacer(modifier = Modifier.height(8.dp))
        Text(
            text = message,
            fontSize = 14.sp,
            color = LxTextMuted,
        )
        Spacer(modifier = Modifier.height(24.dp))
        LxPrimaryButton(
            text = "知道了",
            onClick = onConfirm,
            modifier = Modifier.fillMaxWidth(),
        )
    }
}

@Composable
private fun AiClassContent(
    uiState: AiClassUiState,
    listState: androidx.compose.foundation.lazy.LazyListState,
    selectedClassId: String?,
    onSubmitSignCode: (String) -> Unit,
    onOpenCourseDetail: (String) -> Unit,
    onOpenWorkingDetail: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val statusText = when {
        uiState.isWorkingLoading -> "正在更新课堂状态…"
        uiState.workingError != null -> "课堂状态更新失败：${uiState.workingError}"
        uiState.isCoursesRefreshing -> "正在更新课程…"
        uiState.coursesRefreshError != null -> "课程更新失败，保留上次内容"
        uiState.workingKnown && uiState.workingRecord == null -> "当前没有进行中的课堂"
        else -> null
    }

    LazyColumn(
        state = listState,
        modifier = modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        item(key = "header") {
            LxPageHeader(
                title = "AI 课堂",
                subtitle = statusText,
                modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
            )
        }

        // 当前课堂状态
        uiState.workingRecord?.let { record ->
            item(key = "working") {
                WorkingClassCard(record = record, onClick = onOpenWorkingDetail)
            }
        }

        // 快捷签到
        item(key = "sign_in") {
            SignInCard(
                isSigningIn = uiState.isSigningIn,
                hasWorkingClass = uiState.workingRecord != null,
                onSubmit = onSubmitSignCode,
            )
        }

        // 课程列表区：无本地缓存且加载中时显示 3 行骨架，不阻塞页面与扫码按钮
        when {
            uiState.courses.isNotEmpty() -> {
                item(key = "courses_title") {
                    LxSectionLabel(
                        text = "我的课程",
                        modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                    )
                }
                item(key = "courses_group") {
                    LxGroupCard {
                        uiState.courses.forEachIndexed { index, course ->
                            if (index > 0) LxGroupDivider(startIndent = 16.dp)
                            CourseRow(
                                course = course,
                                selected = selectedClassId == course.stableId,
                                onClick = { onOpenCourseDetail(course.stableId) },
                            )
                        }
                    }
                }
            }

            uiState.isLoading || uiState.isCoursesRefreshing -> {
                item(key = "courses_title_loading") {
                    LxSectionLabel(
                        text = "我的课程",
                        modifier = Modifier.padding(start = 4.dp, top = 8.dp),
                    )
                }
                item(key = "courses_skeleton") {
                    LxGroupCard {
                        repeat(3) { index ->
                            if (index > 0) LxGroupDivider(startIndent = 16.dp)
                            Column(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(horizontal = 16.dp, vertical = 14.dp),
                            ) {
                                LxSkeletonBlock(height = 15.dp, widthFraction = 0.58f)
                                Spacer(Modifier.height(8.dp))
                                LxSkeletonBlock(height = 11.dp, widthFraction = 0.36f)
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun WorkingClassCard(
    record: com.lightxin.feature.aiclass.domain.AiWorkingRecord,
    onClick: () -> Unit,
) {
    LxCard(onClick = onClick) {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Default.Class,
                    contentDescription = null,
                    tint = LxAccent,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "正在上课",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = LxAccent,
                )
            }
            Spacer(modifier = Modifier.height(10.dp))
            Text(
                text = record.courseName,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = LxText,
            )
            if (record.courseItemName.isNotBlank()) {
                Text(
                    text = record.courseItemName,
                    style = MaterialTheme.typography.labelSmall,
                    color = LxTextMuted,
                )
            }
        }
    }
}

@Composable
private fun SignInCard(
    isSigningIn: Boolean,
    hasWorkingClass: Boolean,
    onSubmit: (String) -> Unit,
) {
    var signCode by rememberSaveable { mutableStateOf("") }

    LxCard {
        Column(modifier = Modifier.padding(20.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.AutoMirrored.Filled.Login,
                    contentDescription = null,
                    tint = LxAccent,
                    modifier = Modifier.size(20.dp),
                )
                Spacer(modifier = Modifier.width(8.dp))
                Text(
                    text = "数字码签到",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    color = LxText,
                )
            }

            Spacer(modifier = Modifier.height(14.dp))

            LxInput(
                value = signCode,
                onValueChange = { if (it.length <= 6) signCode = it },
                placeholder = "输入 6 位签到码",
                keyboardOptions = KeyboardOptions(
                    keyboardType = KeyboardType.Number,
                    imeAction = ImeAction.Done,
                ),
                keyboardActions = KeyboardActions(
                    onDone = {
                        if (signCode.length == 6 && !isSigningIn && hasWorkingClass) onSubmit(signCode)
                    },
                ),
            )

            Spacer(modifier = Modifier.height(12.dp))

            LxPrimaryButton(
                text = if (isSigningIn) "签到中…" else "签到",
                onClick = { onSubmit(signCode) },
                enabled = signCode.length == 6 && !isSigningIn && hasWorkingClass,
            )

            if (!hasWorkingClass) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                    text = "当前没有正在进行的课堂",
                    fontSize = 12.sp,
                    color = LxTextMuted,
                )
            }
        }
    }
}

@Composable
private fun CourseRow(
    course: AiCourse,
    selected: Boolean = false,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .lxPaneSelectedBackground(selected)
            .lxPressable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = course.displayName(),
                fontSize = 15.sp,
                lineHeight = 21.sp,
                fontWeight = FontWeight.Medium,
                color = LxText,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text(
                text = "${course.teacherName} · ${course.studentCountText()}",
                fontSize = 12.5.sp,
                color = LxTextMuted,
            )
        }
        Icon(
            imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
            contentDescription = "查看课程详情",
            tint = LxTextFaint,
            modifier = Modifier.size(18.dp),
        )
    }
}
