package com.lightxin.core.designsystem.component

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.lightxin.core.designsystem.theme.LxAccent
import com.lightxin.core.designsystem.theme.LxCanvas
import com.lightxin.core.designsystem.theme.LxHairline
import com.lightxin.core.designsystem.theme.LxMotion
import com.lightxin.core.designsystem.theme.LxPaneContainer
import com.lightxin.core.designsystem.theme.LxRadiusPane
import com.lightxin.core.designsystem.theme.LxText
import com.lightxin.core.designsystem.theme.LxTextMuted

/**
 * 统一双栏工作台：左栏固定宽度，右栏异色大圆角容器锚定原地，仅在 [paneKey] 变化时淡切内部内容。
 */
@Composable
fun <K> LxTwoPaneScaffold(
    paneKey: K,
    leftPane: @Composable () -> Unit,
    rightPane: @Composable (K) -> Unit,
    modifier: Modifier = Modifier,
    leftPaneWidth: Dp = 340.dp,
) {
    val paneShape = RoundedCornerShape(LxRadiusPane)
    Row(
        modifier = modifier
            .fillMaxSize()
            .background(LxCanvas),
    ) {
        Box(
            modifier = Modifier
                .width(leftPaneWidth)
                .fillMaxHeight(),
        ) {
            leftPane()
        }

        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxHeight()
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(start = 12.dp, top = 12.dp, end = 16.dp, bottom = 16.dp),
        ) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .clip(paneShape)
                    .background(LxPaneContainer)
                    .border(0.5.dp, LxHairline, paneShape),
            ) {
                CompositionLocalProvider(LocalInDetailPane provides true) {
                    AnimatedContent(
                        targetState = paneKey,
                        transitionSpec = {
                            fadeIn(LxMotion.enter(LxMotion.QuickFadeMs)) togetherWith
                                fadeOut(LxMotion.exit(LxMotion.StateExitMs))
                        },
                        label = "lxTwoPaneRight",
                    ) { key ->
                        rightPane(key)
                    }
                }
            }
        }
    }
}

/** 双栏右侧异色卡片的默认引导空态。 */
@Composable
fun LxPaneEmptyState(
    icon: ImageVector,
    title: String,
    subtitle: String? = null,
    modifier: Modifier = Modifier,
) {
    Column(
        modifier = modifier
            .fillMaxSize()
            .padding(32.dp),
        verticalArrangement = Arrangement.Center,
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(
            modifier = Modifier
                .size(58.dp)
                .clip(CircleShape)
                .background(LxAccent.copy(alpha = 0.10f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                imageVector = icon,
                contentDescription = null,
                tint = LxAccent,
                modifier = Modifier.size(24.dp),
            )
        }
        Spacer(Modifier.height(14.dp))
        Text(
            text = title,
            fontSize = 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = LxText,
            textAlign = TextAlign.Center,
        )
        if (!subtitle.isNullOrBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = subtitle,
                fontSize = 13.sp,
                lineHeight = 19.sp,
                color = LxTextMuted,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 280.dp),
            )
        }
    }
}

/** 双栏左栏选中项背景高亮与左侧陶土细竖条。 */
@Composable
fun Modifier.lxPaneSelectedBackground(selected: Boolean): Modifier {
    if (!selected) return this
    val bgAlpha = if (isSystemInDarkTheme()) 0.15f else 0.09f
    val accent = LxAccent
    return this
        .background(accent.copy(alpha = bgAlpha))
        .drawBehind {
            val barWidth = 3.dp.toPx()
            val inset = 8.dp.toPx()
            val barHeight = (size.height - inset * 2f).coerceAtLeast(0f)
            if (barHeight > 0f) {
                val radius = CornerRadius(barWidth, barWidth)
                drawRoundRect(
                    color = accent,
                    topLeft = Offset(0f, inset),
                    size = Size(barWidth, barHeight),
                    cornerRadius = radius,
                )
            }
        }
}
