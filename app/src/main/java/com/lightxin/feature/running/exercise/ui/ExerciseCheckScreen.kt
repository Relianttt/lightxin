package com.lightxin.feature.running.exercise.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.lightxin.core.designsystem.component.LocalInDetailPane
import com.lightxin.core.designsystem.component.LocalLxWindowWidthClass
import com.lightxin.core.designsystem.component.LxContentContainer
import com.lightxin.core.designsystem.component.LxGhostButton
import com.lightxin.core.designsystem.component.LxInlineErrorCard
import com.lightxin.core.designsystem.component.LxNavBar
import com.lightxin.core.designsystem.component.LxPageHeader
import com.lightxin.core.designsystem.component.LxPrimaryButton
import com.lightxin.core.designsystem.component.LxSkeletonBlock
import com.lightxin.core.designsystem.component.LxWindowWidthClass
import com.lightxin.core.designsystem.component.lxScreenContainerColor
import com.lightxin.core.designsystem.component.lxScreenWindowInsets
import com.lightxin.core.designsystem.theme.LxAccent
import com.lightxin.core.designsystem.theme.LxMotion
import com.lightxin.core.designsystem.theme.LxRadiusLg
import com.lightxin.core.designsystem.theme.LxSage
import com.lightxin.core.designsystem.theme.LxSageSoft
import com.lightxin.core.designsystem.theme.LxText
import com.lightxin.core.designsystem.theme.LxTextMuted
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun ExerciseCheckScreen(
    onBack: () -> Unit,
    modifier: Modifier = Modifier,
    autoId: String? = null,
    memberId: String? = null,
    onCheckSuccess: () -> Unit = {},
    viewModel: ExerciseCheckViewModel = hiltViewModel(),
) {
    val uiState by viewModel.uiState.collectAsState()
    val context = LocalContext.current
    val inDetailPane = LocalInDetailPane.current
    val isWide = LocalLxWindowWidthClass.current != LxWindowWidthClass.Compact

    LaunchedEffect(autoId, memberId) {
        if (!autoId.isNullOrBlank() && !memberId.isNullOrBlank()) {
            viewModel.load(autoId, memberId)
        }
    }

    // 打卡成功时通知上一页（俱乐部详情）刷新记录
    LaunchedEffect(uiState.phase) {
        if (uiState.phase == CheckPhase.SUCCESS) {
            onCheckSuccess()
        }
    }

    // POLLING 态自动拉高屏幕亮度至 0.9f，离开页面或进入结束态时恢复原值
    DisposableEffect(uiState.phase) {
        val window = context.findActivity()?.window
        val originalBrightness = window?.attributes?.screenBrightness
        if (window != null && uiState.phase == CheckPhase.POLLING) {
            val params = window.attributes
            params.screenBrightness = 0.9f
            window.attributes = params
        }
        onDispose {
            if (window != null && originalBrightness != null) {
                val params = window.attributes
                params.screenBrightness = originalBrightness
                window.attributes = params
            }
        }
    }

    Scaffold(
        modifier = modifier,
        containerColor = lxScreenContainerColor(),
        contentWindowInsets = lxScreenWindowInsets(),
        topBar = {
            LxNavBar(
                onBack = onBack,
                title = "锻炼考勤",
                showBackInDetailPane = true,
            )
        },
    ) { padding ->
        val body: @Composable () -> Unit = {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(horizontal = 24.dp),
            ) {
            LxPageHeader(
                title = "锻炼考勤",
                subtitle = "签到与签退共用此码，由打卡机自动识别",
            )

            Column(
                modifier = Modifier
                    .weight(1f)
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                when (uiState.phase) {
                    CheckPhase.POLLING -> {
                        val qrImage by produceState<ImageBitmap?>(initialValue = null, uiState.qrContent) {
                            value = if (uiState.qrContent.isBlank()) {
                                null
                            } else {
                                withContext(Dispatchers.Default) { qrImageBitmap(uiState.qrContent) }
                            }
                        }

                        // 深色模式白卡安全白边：16dp 圆角纯白容器 + 16dp 内边距
                        Surface(
                            color = Color.White,
                            shape = RoundedCornerShape(LxRadiusLg),
                        ) {
                            Box(
                                modifier = Modifier
                                    .padding(16.dp)
                                    .size(240.dp),
                                contentAlignment = Alignment.Center,
                            ) {
                                val image = qrImage
                                if (image != null) {
                                    Image(
                                        bitmap = image,
                                        contentDescription = "锻炼考勤二维码",
                                        modifier = Modifier.fillMaxSize(),
                                    )
                                } else {
                                    LxSkeletonBlock(height = 240.dp)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(22.dp))

                        Text(
                            text = "请到固定点位打卡机扫描此二维码",
                            fontSize = 14.sp,
                            color = LxText,
                            fontWeight = FontWeight.Medium,
                        )

                        Spacer(modifier = Modifier.height(10.dp))

                        CountdownLine(remainingSeconds = uiState.remainingSeconds)

                        uiState.pollWarning?.let { warning ->
                            Spacer(modifier = Modifier.height(18.dp))
                            LxInlineErrorCard(
                                message = warning,
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }

                    CheckPhase.SUCCESS -> {
                        Box(
                            modifier = Modifier
                                .size(60.dp)
                                .clip(CircleShape)
                                .background(LxSageSoft),
                            contentAlignment = Alignment.Center,
                        ) {
                            Icon(
                                imageVector = Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = LxSage,
                                modifier = Modifier.size(32.dp),
                            )
                        }
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "打卡成功",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = LxText,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "已记录本次签到 / 签退结果",
                            fontSize = 13.5.sp,
                            color = LxTextMuted,
                        )
                        Spacer(modifier = Modifier.height(28.dp))
                        LxPrimaryButton(
                            text = "返回俱乐部详情",
                            onClick = onBack,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    CheckPhase.TIMEOUT -> {
                        Text(
                            text = "二维码已过期",
                            fontSize = 17.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = LxText,
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "等待超时，未检测到打卡结果",
                            fontSize = 13.5.sp,
                            color = LxTextMuted,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                        LxPrimaryButton(
                            text = "重新生成二维码",
                            onClick = viewModel::retry,
                            modifier = Modifier.fillMaxWidth(),
                        )
                    }

                    CheckPhase.ERROR -> {
                        Text(
                            text = uiState.errorMessage ?: "登录信息或任务参数缺失，请返回重试",
                            fontSize = 14.sp,
                            lineHeight = 22.sp,
                            color = LxTextMuted,
                            textAlign = TextAlign.Center,
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                        LxGhostButton(
                            text = "返回俱乐部详情",
                            onClick = onBack,
                            modifier = Modifier.fillMaxWidth(0.6f),
                        )
                    }
                }
            }
            }
        }
        if (!inDetailPane && isWide) {
            LxContentContainer(modifier = Modifier.padding(padding)) {
                body()
            }
        } else {
            Box(modifier = Modifier.padding(padding)) {
                body()
            }
        }
    }
}

@Composable
private fun CountdownLine(remainingSeconds: Int) {
    val transition = rememberInfiniteTransition(label = "qrPulse")
    val alpha by transition.animateFloat(
        initialValue = 1f,
        targetValue = 0.35f,
        animationSpec = infiniteRepeatable(tween(LxMotion.PulseMs), RepeatMode.Reverse),
        label = "qrPulseAlpha",
    )
    Row(
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(
            modifier = Modifier
                .size(7.dp)
                .alpha(alpha)
                .clip(CircleShape)
                .background(LxAccent),
        )
        Text(
            text = "等待识别 · ${remainingSeconds}s 后过期",
            fontSize = 13.sp,
            color = LxTextMuted,
        )
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}
