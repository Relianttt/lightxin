package com.lightxin.feature.running.ui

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.FiberManualRecord
import androidx.compose.material.icons.outlined.FormatListBulleted
import androidx.compose.material.icons.outlined.UploadFile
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.lightxin.core.designsystem.component.LocalLxWindowWidthClass
import com.lightxin.core.designsystem.component.LxContentContainer
import com.lightxin.core.designsystem.component.LxGroupCard
import com.lightxin.core.designsystem.component.LxGroupDivider
import com.lightxin.core.designsystem.component.LxMenuRow
import com.lightxin.core.designsystem.component.LxNavBar
import com.lightxin.core.designsystem.component.LxPageHeader
import com.lightxin.core.designsystem.component.LxPaneEmptyState
import com.lightxin.core.designsystem.component.LxSnackbarHost
import com.lightxin.core.designsystem.component.LxTwoPaneScaffold
import com.lightxin.core.designsystem.component.LxWindowWidthClass
import com.lightxin.core.designsystem.component.lxHeaderCollapsed
import com.lightxin.core.designsystem.theme.LxCanvas
import com.lightxin.core.designsystem.theme.LxText
import com.lightxin.core.designsystem.theme.LxTextMuted
import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter
import java.util.Locale

@Composable
fun RouteSimulationSettingsScreen(
    onBack: () -> Unit,
    onOpenRecord: () -> Unit,
    onOpenList: () -> Unit,
    onOpenImport: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: RouteTemplateViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val snackbarHostState = remember { SnackbarHostState() }
    val listState = rememberLazyListState()
    val widthClass = LocalLxWindowWidthClass.current
    val supportsTwoPane = widthClass.supportsTwoPane
    val isMedium = widthClass == LxWindowWidthClass.Medium
    var showImportInPane by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(uiState.pendingSaveMessage) {
        uiState.pendingSaveMessage?.let {
            snackbarHostState.showSnackbar(it)
            viewModel.clearError()
        }
    }

    val leftScaffold: @Composable (Modifier) -> Unit = { scaffoldModifier ->
        Scaffold(
            modifier = scaffoldModifier,
            containerColor = LxCanvas,
            topBar = {
                LxNavBar(
                    onBack = onBack,
                    backLabel = if (supportsTwoPane) "我的" else null,
                    title = "路线模拟",
                    collapsed = listState.lxHeaderCollapsed(),
                )
            },
            snackbarHost = { LxSnackbarHost(snackbarHostState) },
        ) { padding ->
            val listContent: @Composable () -> Unit = {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    item(key = "header") {
                        LxPageHeader(
                            title = "路线模拟",
                            subtitle = "录制真实校园路线，作为后续模拟提交的底稿。",
                            modifier = Modifier.padding(horizontal = 4.dp, vertical = 4.dp),
                        )
                    }
                    item(key = "summary") {
                        LxGroupCard {
                            Column(modifier = Modifier.padding(horizontal = 20.dp, vertical = 18.dp)) {
                                StatRow(label = "默认模板", value = uiState.defaultTemplate?.name ?: "未设置")
                                Spacer(modifier = Modifier.height(10.dp))
                                StatRow(label = "模板数量", value = "${uiState.templates.size} 个")
                                Spacer(modifier = Modifier.height(10.dp))
                                StatRow(
                                    label = "最近录制",
                                    value = uiState.lastRecordedAtMillis?.let { formatDate(it) } ?: "--",
                                )
                            }
                        }
                    }
                    item(key = "actions") {
                        LxGroupCard {
                            RouteMenuRow(
                                icon = Icons.Outlined.FiberManualRecord,
                                title = "录制新模板",
                                onClick = onOpenRecord,
                            )
                            LxGroupDivider(startIndent = 48.dp)
                            RouteMenuRow(
                                icon = Icons.Outlined.UploadFile,
                                title = "导入模板",
                                selected = supportsTwoPane && showImportInPane,
                                onClick = {
                                    if (supportsTwoPane) {
                                        showImportInPane = true
                                    } else {
                                        onOpenImport()
                                    }
                                },
                            )
                            LxGroupDivider(startIndent = 48.dp)
                            RouteMenuRow(
                                icon = Icons.Outlined.FormatListBulleted,
                                title = "管理模板",
                                hint = if (uiState.templates.isEmpty()) "暂无" else "${uiState.templates.size} 个",
                                onClick = onOpenList,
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
        LxTwoPaneScaffold(
            paneKey = showImportInPane,
            modifier = modifier,
            leftPane = { leftScaffold(Modifier) },
            rightPane = { showImport ->
                if (showImport) {
                    RouteTemplateImportScreen(
                        viewModel = viewModel,
                        onBack = { showImportInPane = false },
                        onImported = { showImportInPane = false },
                    )
                } else {
                    LxPaneEmptyState(
                        icon = Icons.Outlined.FormatListBulleted,
                        title = "路线模拟工作台",
                        subtitle = "在左侧导入模板，或点击「管理模板」进入双栏预览",
                    )
                }
            },
        )
    } else {
        leftScaffold(modifier)
    }
}

@Composable
private fun StatRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
    ) {
        Text(text = label, fontSize = 14.sp, color = LxTextMuted)
        Text(text = value, fontSize = 14.sp, color = LxText, fontWeight = FontWeight.Medium)
    }
}

@Composable
internal fun RouteMenuRow(
    icon: ImageVector,
    title: String,
    hint: String? = null,
    selected: Boolean = false,
    onClick: () -> Unit,
) {
    LxMenuRow(
        icon = icon,
        title = title,
        hint = hint,
        hintColor = LxTextMuted,
        selected = selected,
        onClick = onClick,
    )
}

@Composable
internal fun MenuDivider() {
    LxGroupDivider(startIndent = 48.dp)
}

internal fun formatDate(millis: Long): String =
    Instant.ofEpochMilli(millis)
        .atZone(ZoneId.systemDefault())
        .toLocalDateTime()
        .format(DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm", Locale.CHINA))
