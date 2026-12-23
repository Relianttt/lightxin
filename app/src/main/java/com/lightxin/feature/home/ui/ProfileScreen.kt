package com.lightxin.feature.home.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Apps
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.School
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.lightxin.core.designsystem.component.LocalLxWindowWidthClass
import com.lightxin.core.designsystem.component.LxCard
import com.lightxin.core.designsystem.component.LxContentContainer
import com.lightxin.core.designsystem.component.LxDialog
import com.lightxin.core.designsystem.component.LxDialogConfirmTone
import com.lightxin.core.designsystem.component.LxMenuDivider
import com.lightxin.core.designsystem.component.LxMenuRow
import com.lightxin.core.designsystem.component.LxPaneEmptyState
import com.lightxin.core.designsystem.component.LxTwoPaneScaffold
import com.lightxin.core.designsystem.component.LxWindowWidthClass
import com.lightxin.feature.about.ui.AboutScreen
import com.lightxin.core.designsystem.theme.LxCream
import com.lightxin.core.designsystem.theme.LxInk
import com.lightxin.core.designsystem.theme.LxInkGhost
import com.lightxin.core.designsystem.theme.LxInkMuted
import com.lightxin.core.designsystem.theme.LxInkSoft
import com.lightxin.core.designsystem.theme.LxSand
import com.lightxin.core.designsystem.theme.LxTerra
import com.lightxin.core.designsystem.theme.NewsreaderDisplay
import com.lightxin.core.designsystem.theme.NewsreaderLarge

@Composable
fun ProfileScreen(
    onNavigateCheckin: () -> Unit,
    onNavigateAiClass: () -> Unit,
    onNavigateMore: () -> Unit,
    onNavigateRouteSimulation: () -> Unit,
    onNavigateAbout: () -> Unit,
    onLogout: () -> Unit,
    modifier: Modifier = Modifier,
    viewModel: ProfileViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    val uiState by viewModel.uiState.collectAsState()
    val versionName = remember(context) {
        try {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
        } catch (_: Exception) {
            ""
        }
    }
    var showLogoutDialog by remember { mutableStateOf(false) }
    var showAboutInPane by rememberSaveable { mutableStateOf(false) }
    val widthClass = LocalLxWindowWidthClass.current
    val supportsTwoPane = widthClass.supportsTwoPane
    val isMedium = widthClass == LxWindowWidthClass.Medium

    val profileListContent: @Composable (Modifier) -> Unit = { contentModifier ->
        Column(
            modifier = contentModifier
                .fillMaxSize()
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 20.dp)
                .padding(top = 24.dp, bottom = 28.dp), // 状态栏 ↔ 页标题 24dp
        ) {
            // ── 顶部标题（陶土衬线；本屏陶土色用法 1/2，头像字色用法 2/2）──
            Text(
                text = "我的",
                fontFamily = NewsreaderDisplay,
                fontWeight = FontWeight.Medium,
                fontSize = 28.sp,
                lineHeight = 34.sp,
                letterSpacing = (-0.3).sp,
                color = LxTerra,
                modifier = Modifier.padding(start = 4.dp),
            )

            Spacer(modifier = Modifier.height(18.dp))

            // ── 用户信息卡 ──
            LxCard {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 20.dp, vertical = 22.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AvatarRing(userName = uiState.userName)
                    Spacer(modifier = Modifier.width(16.dp))
                    Column {
                        Text(
                            text = uiState.userName.ifBlank { "未知用户" },
                            fontFamily = NewsreaderLarge,
                            fontWeight = FontWeight.Medium,
                            fontSize = 20.sp,
                            lineHeight = 24.sp,
                            color = LxInk,
                        )
                        Spacer(modifier = Modifier.height(2.dp))
                        Text(
                            text = uiState.userCode.ifBlank { "---" },
                            fontSize = 13.sp,
                            color = LxInkMuted,
                        )
                    }
                }
            }

            // 两个功能组之间 6dp 额外 spacer（合计 22dp，自然分组，无需 section label）
            Spacer(modifier = Modifier.height(22.dp))

            // ── 功能列表（单卡多行） ──
            LxCard {
                Column {
                    ProfileMenuRow(
                        icon = Icons.Outlined.Groups,
                        title = "学工在线",
                        onClick = onNavigateCheckin,
                    )
                    MenuDivider()
                    ProfileMenuRow(
                        icon = Icons.Outlined.School,
                        title = "AI课堂",
                        onClick = onNavigateAiClass,
                    )
                    if (uiState.advancedEnabled) {
                        MenuDivider()
                        ProfileMenuRow(
                            icon = Icons.Outlined.Route,
                            title = "路线模拟",
                            onClick = onNavigateRouteSimulation,
                        )
                    }
                    MenuDivider()
                    ProfileMenuRow(
                        icon = Icons.Outlined.Apps,
                        title = "更多功能",
                        onClick = onNavigateMore,
                    )
                }
            }

            Spacer(modifier = Modifier.height(22.dp))

            // ── 其他组 ──
            LxCard {
                ProfileMenuRow(
                    icon = Icons.Outlined.Info,
                    title = "关于轻小信",
                    hint = uiState.updateHint ?: versionName.takeIf { it.isNotBlank() }?.let { "v$it" },
                    hintHighlight = uiState.updateHint != null,
                    selected = supportsTwoPane && showAboutInPane,
                    onClick = {
                        if (supportsTwoPane) {
                            showAboutInPane = true
                        } else {
                            onNavigateAbout()
                        }
                    },
                )
            }

            Spacer(modifier = Modifier.height(28.dp))

            // ── 退出登录（陶土轮廓按钮，与登录的"实心陶土"做视觉区分）──
            LogoutOutlinedButton(
                isLoggingOut = uiState.isLoggingOut,
                onClick = { showLogoutDialog = true },
            )
        }
    }

    when {
        supportsTwoPane -> LxTwoPaneScaffold(
            paneKey = showAboutInPane,
            leftPane = { profileListContent(Modifier) },
            rightPane = { showingAbout ->
                if (showingAbout) {
                    AboutScreen(onBack = { showAboutInPane = false })
                } else {
                    LxPaneEmptyState(
                        icon = Icons.Outlined.Person,
                        title = "选择一项操作",
                        subtitle = "关于轻小信将在此直接展开",
                    )
                }
            },
            modifier = modifier,
        )
        isMedium -> LxContentContainer(modifier = modifier) { profileListContent(Modifier) }
        else -> profileListContent(modifier)
    }

    if (showLogoutDialog) {
        LxDialog(
            title = "退出登录",
            message = "确定要退出登录吗？",
            confirmText = "确定",
            dismissText = "取消",
            onDismissRequest = { showLogoutDialog = false },
            onDismiss = { showLogoutDialog = false },
            onConfirm = {
                showLogoutDialog = false
                viewModel.logout(onLogout)
            },
            confirmTone = LxDialogConfirmTone.Destructive,
        )
    }
}

// ═══════════════ 子组件 ═══════════════

@Composable
private fun AvatarRing(userName: String) {
    val char = userName.firstOrNull()?.toString() ?: "?"
    Box(
        modifier = Modifier
            .size(56.dp)
            .clip(CircleShape)
            .background(LxSand),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = char,
            fontFamily = NewsreaderLarge,
            fontWeight = FontWeight.Medium,
            fontSize = 24.sp,
            color = LxTerra,
        )
    }
}

@Composable
private fun ProfileMenuRow(
    icon: ImageVector,
    title: String,
    hint: String? = null,
    hintHighlight: Boolean = false,
    selected: Boolean = false,
    onClick: () -> Unit,
) {
    LxMenuRow(
        icon = icon,
        title = title,
        hint = hint,
        hintColor = if (hintHighlight) LxTerra else LxInkMuted,
        hintHighlight = hintHighlight,
        selected = selected,
        onClick = onClick,
    )
}

@Composable
private fun MenuDivider() {
    LxMenuDivider()
}

@Composable
private fun LogoutOutlinedButton(isLoggingOut: Boolean, onClick: () -> Unit) {
    val interactionSource = remember { MutableInteractionSource() }
    val isPressed by interactionSource.collectIsPressedAsState()
    // 按压浅填充陶土 soft，轻微反馈
    val bg = if (isPressed) LxTerra.copy(alpha = 0.06f) else Color.Transparent
    val shape = RoundedCornerShape(16.dp)
    val borderStroke = BorderStroke(1.dp, LxTerra.copy(alpha = 0.55f))

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .height(52.dp)
            .clip(shape)
            .background(bg)
            .border(borderStroke, shape)
            .clickable(
                interactionSource = interactionSource,
                indication = null,
                enabled = !isLoggingOut,
                onClick = onClick,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text = if (isLoggingOut) "退出中..." else "退出登录",
            fontSize = 15.sp,
            fontWeight = FontWeight.Medium,
            color = LxTerra,
        )
    }
}
