package com.werewolf.app.ui.screens.game

import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.werewolf.app.ui.components.SunriseRays
import com.werewolf.app.ui.components.WerewolfPrimaryButton
import com.werewolf.app.ui.theme.*
import com.werewolf.app.viewmodel.PlayerInfo
import kotlinx.coroutines.delay

@Composable
fun DaybreakOverlay(
    visible: Boolean,
    deadPlayers: List<PlayerInfo>,
    onContinue: (() -> Unit)? = null
) {
    val reduceMotion = LocalReduceMotion.current
    var showDetails by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(reduceMotion) }
    LaunchedEffect(visible, reduceMotion) {
        showDetails = reduceMotion
        if (visible && !reduceMotion) {
            delay(800)
            showDetails = true
        }
    }
    val textAlpha by animateFloatAsState(
        targetValue = if (showDetails) 1f else 0f,
        animationSpec = tween(600),
        label = "textAlpha"
    )
    val contentScale by animateFloatAsState(
        targetValue = if (showDetails) 1f else 0.85f,
        animationSpec = tween(600, easing = EaseInOut),
        label = "contentScale"
    )

    // 根节点拦截 1.8s 过渡期间对底层聊天/按钮的穿透点击，不吞系统返回键
    Box(
        modifier = Modifier
            .fillMaxSize()
            .pointerInput(Unit) { detectTapGestures {} },
        contentAlignment = Alignment.Center
    ) {
        // Sunrise gradient background
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(
                    Brush.verticalGradient(
                        colors = listOf(
                            DawnGradientStart,
                            DawnGradientEnd,
                            Color(0xFFFDE68A).copy(alpha = 0.6f)
                        )
                    )
                )
        )

        // Sunrise rays animation
        SunriseRays(
            modifier = Modifier.fillMaxSize(),
            isActive = !reduceMotion
        )

        // Content
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .graphicsLayer {
                        scaleX = contentScale
                        scaleY = contentScale
                        alpha = textAlpha
                    },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Text(text = "☀️", fontSize = 56.sp)
                Spacer(modifier = Modifier.height(12.dp))
                Text(
                    text = "天亮了",
                    fontSize = 26.sp,
                    fontWeight = FontWeight.Bold,
                    color = WolfDayPhaseText
                )
                Spacer(modifier = Modifier.height(20.dp))
                if (deadPlayers.isEmpty()) {
                    Text(
                        text = "🌙 昨晚是平安夜",
                        fontSize = 16.sp,
                        color = WerewolfTheme.extraColors.successText
                    )
                } else {
                    Text(
                        text = "昨晚的死者",
                        fontSize = 16.sp,
                        color = WolfDayPhaseText
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    deadPlayers.forEach { player ->
                        Row(
                            modifier = Modifier.padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(text = player.emoji, fontSize = 20.sp)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = player.name,
                                fontSize = 16.sp,
                                color = WolfDayPhaseText
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = "☠️ 出局",
                                fontSize = 14.sp,
                                color = WerewolfTheme.extraColors.dangerText
                            )
                        }
                    }
                }
                if (onContinue != null) {
                    Spacer(modifier = Modifier.height(32.dp))
                    WerewolfPrimaryButton(
                        onClick = onContinue,
                        text = "继续",
                        modifier = Modifier.fillMaxWidth(0.6f)
                    )
                }
            }

            // 结算进度提示放在 textAlpha 动画之外，过渡卡一出现即可见可读
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .semantics { liveRegion = LiveRegionMode.Polite },
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(modifier = Modifier.height(20.dp))
                Text(
                    text = "正在结算天亮事件…",
                    fontSize = 13.sp,
                    color = WolfDayPhaseText
                )
                Spacer(modifier = Modifier.height(8.dp))
                LinearProgressIndicator(
                    modifier = Modifier.fillMaxWidth(0.6f),
                    color = MaterialTheme.colorScheme.primary
                )
            }
        }
    }
}
