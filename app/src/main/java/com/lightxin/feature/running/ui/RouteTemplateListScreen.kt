package com.lightxin.feature.running.ui

import androidx.compose.animation.AnimatedVisibilityScope
import androidx.compose.animation.SharedTransitionScope
import com.lightxin.core.designsystem.theme.lxPressable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.lightxin.core.designsystem.component.LocalLxWindowWidthClass
import com.lightxin.core.designsystem.component.LxContentContainer
import com.lightxin.core.designsystem.component.LxEmptyState
import com.lightxin.core.designsystem.component.LxFloatingAction
import com.lightxin.core.designsystem.component.LxNavBar
import com.lightxin.core.designsystem.component.LxPageHeader
import com.lightxin.core.designsystem.component.LxPaneEmptyState
import com.lightxin.core.designsystem.component.LxStatusLine
import com.lightxin.core.designsystem.component.LxTextAction
import com.lightxin.core.designsystem.component.LxTone
import com.lightxin.core.designsystem.component.LxTwoPaneScaffold
import com.lightxin.core.designsystem.component.LxWindowWidthClass
import com.lightxin.core.designsystem.component.lxHeaderCollapsed
import com.lightxin.core.designsystem.component.lxPaneSelectedBackground
import com.lightxin.core.designsystem.theme.LxAccentText
import com.lightxin.core.designsystem.theme.LxCanvas
import com.lightxin.core.designsystem.theme.LxMotion
import com.lightxin.core.designsystem.theme.lxStaggerEnter
import com.lightxin.core.designsystem.theme.LxText
import com.lightxin.core.designsystem.theme.LxTextMuted
import com.lightxin.feature.running.domain.RouteQualityStatus
import com.lightxin.feature.running.domain.RouteTemplate

private sealed interface RouteTemplatePaneKey {
    data object Empty : RouteTemplatePaneKey
    data object Import : RouteTemplatePaneKey
    data class Detail(val templateId: String) : RouteTemplatePaneKey
}

@Composable
fun RouteTemplateListScreen(
    onBack: () -> Unit,
    onOpenDetail: (String) -> Unit,
    onImport: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RouteTemplateViewModel = hiltViewModel(),
    sharedTransitionScope: SharedTransitionScope? = null,
    animatedVisibilityScope: AnimatedVisibilityScope? = null,
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val systemCount = uiState.templates.count { it.source == com.lightxin.feature.running.domain.RouteTemplateSource.SYSTEM }
    val listState = rememberLazyListState()
    val collapsed = listState.lxHeaderCollapsed()
    var staggerDone by rememberSaveable { mutableStateOf(false) }
    LaunchedEffect(uiState.templates.isNotEmpty()) {
        if (uiState.templates.isNotEmpty() && !staggerDone) {
            kotlinx.coroutines.delay(LxMotion.StaggerWindowMs.toLong())
            staggerDone = true
        }
    }
    val playStagger = !staggerDone
    val widthClass = LocalLxWindowWidthClass.current
    val supportsTwoPane = widthClass.supportsTwoPane
    val isMedium = widthClass == LxWindowWidthClass.Medium
    var selectedTemplateId by rememberSaveable { mutableStateOf<String?>(null) }
    var showImportInPane by rememberSaveable { mutableStateOf(false) }

    val leftScaffold: @Composable (Modifier) -> Unit = { scaffoldModifier ->
        Scaffold(
            modifier = scaffoldModifier,
            containerColor = LxCanvas,
            topBar = {
                LxNavBar(
                    onBack = onBack,
                    backLabel = if (supportsTwoPane) "路线模拟" else null,
                    title = "路线模板",
                    collapsed = collapsed,
                ) {
                    if (uiState.templates.isNotEmpty()) {
                        LxTextAction(
                            text = "导出",
                            onClick = { RouteTemplateExport.shareAll(context, uiState.templates) },
                            color = LxTextMuted,
                        )
                    }
                }
            },
            floatingActionButton = {
                LxFloatingAction(
                    text = "导入模板",
                    icon = Icons.Outlined.UploadFile,
                    onClick = {
                        if (supportsTwoPane) {
                            showImportInPane = true
                            selectedTemplateId = null
                        } else {
                            onImport()
                        }
                    },
                )
            },
        ) { padding ->
            val listContent: @Composable () -> Unit = {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = 112.dp),
                ) {
                    item(key = "header") {
                        LxPageHeader(
                            title = "路线模板",
                            subtitle = buildString {
                                append("${uiState.templates.size} 个模板")
                                if (systemCount > 0) append(" · 系统内置 $systemCount 个")
                            },
                            modifier = Modifier.padding(horizontal = 24.dp),
                        )
                    }
                    if (uiState.templates.isEmpty()) {
                        item(key = "empty") {
                            Box(
                                modifier = Modifier.fillParentMaxHeight(0.6f).fillMaxWidth().padding(top = 24.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                LxEmptyState(
                                    title = "还没有路线模板",
                                    body = "去跑步页录制一条，或点右下角导入下载好的模板文件。",
                                )
                            }
                        }
                    } else {
                        itemsIndexed(uiState.templates, key = { _, template -> template.id }) { index, template ->
                            TemplateRow(
                                template = template,
                                selected = supportsTwoPane && !showImportInPane && selectedTemplateId == template.id,
                                onClick = {
                                    if (supportsTwoPane) {
                                        showImportInPane = false
                                        selectedTemplateId = template.id
                                    } else {
                                        onOpenDetail(template.id)
                                    }
                                },
                                sharedTransitionScope = if (supportsTwoPane) null else sharedTransitionScope,
                                animatedVisibilityScope = if (supportsTwoPane) null else animatedVisibilityScope,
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
            }
            if (isMedium) {
                LxContentContainer(modifier = Modifier.padding(padding)) {
                    listContent()
                }
            } else {
                Box(modifier = Modifier.padding(padding)) {
                    listContent()
                }
            }
        }
    }

    if (supportsTwoPane) {
        val paneKey: RouteTemplatePaneKey = when {
            showImportInPane -> RouteTemplatePaneKey.Import
            selectedTemplateId != null -> RouteTemplatePaneKey.Detail(selectedTemplateId!!)
            else -> RouteTemplatePaneKey.Empty
        }
        LxTwoPaneScaffold(
            paneKey = paneKey,
            modifier = modifier,
            leftPane = { leftScaffold(Modifier) },
            rightPane = { key ->
                when (key) {
                    RouteTemplatePaneKey.Import -> RouteTemplateImportScreen(
                        viewModel = viewModel,
                        onBack = { showImportInPane = false },
                        onImported = { showImportInPane = false },
                    )
                    is RouteTemplatePaneKey.Detail -> RouteTemplateDetailScreen(
                        templateId = key.templateId,
                        viewModel = viewModel,
                        onBack = { selectedTemplateId = null },
                        sharedTransitionScope = null,
                        animatedVisibilityScope = null,
                    )
                    RouteTemplatePaneKey.Empty -> LxPaneEmptyState(
                        icon = Icons.Outlined.Route,
                        title = "选择一条路线模板",
                        subtitle = "在左侧选择模板查看轨迹与质量，或点击右下角导入",
                    )
                }
            },
        )
    } else {
        leftScaffold(modifier)
    }
}

@Composable
private fun TemplateRow(
    template: RouteTemplate,
    onClick: () -> Unit,
    sharedTransitionScope: SharedTransitionScope?,
    animatedVisibilityScope: AnimatedVisibilityScope?,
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
        TemplateThumb(
            templateId = template.id,
            points = template.points,
            sharedTransitionScope = sharedTransitionScope,
            animatedVisibilityScope = animatedVisibilityScope,
        )
        Column(modifier = Modifier.weight(1f).padding(start = 14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = template.name,
                    fontSize = 16.sp,
                    lineHeight = 22.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = LxText,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (template.isDefault) {
                    Text(
                        text = "默认",
                        fontSize = 10.5.sp,
                        fontWeight = FontWeight.Medium,
                        color = LxAccentText,
                        modifier = Modifier.padding(start = 6.dp),
                    )
                }
            }
            val (label, tone) = when (template.qualityStatus) {
                RouteQualityStatus.PASS -> "已校验" to LxTone.Neutral
                RouteQualityStatus.WARNING -> "待校验" to LxTone.Warning
                RouteQualityStatus.REJECTED -> "已拒绝" to LxTone.Danger
            }
            LxStatusLine(
                status = label,
                tone = tone,
                meta = buildString {
                    append(String.format("%.2f km", template.totalDistanceMeters / 1000.0))
                    append("  ·  ${template.pointCount} 个点")
                    append("  ·  ${formatDate(template.createdAtMillis)}")
                },
                modifier = Modifier.padding(top = 5.dp),
            )
        }
    }
}
