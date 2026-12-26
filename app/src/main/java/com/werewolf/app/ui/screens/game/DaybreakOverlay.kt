package com.werewolf.app.ui.screens.game

import kotlinx.coroutines.delay
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.scaleIn
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.werewolf.app.ui.components.SunriseRays
import com.werewolf.app.ui.components.WerewolfPrimaryButton
import com.werewolf.app.ui.theme.*
import com.werewolf.app.viewmodel.PlayerInfo

@Composable
fun DaybreakOverlay(
    visible: Boolean,
    deadPlayers: List<PlayerInfo>,
    onContinue: () -> Unit
) {
    // Dramatic reveal animation
    var showDetails by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    LaunchedEffect(visible) {
        if (visible) {
            delay(800)
            showDetails = true
        }
    }

    val infiniteTransition = rememberInfiniteTransition(label = "daybreak")
    val sunGlow by infiniteTransition.animateFloat(
        initialValue = 0.3f, targetValue = 0.8f,
        animationSpec = infiniteRepeatable(tween(2000, easing = EaseInOut), RepeatMode.Reverse),
        label = "sunGlow"
    )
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

    AnimatedVisibility(
        visible = visible,
        enter = fadeIn(tween(500)) + scaleIn(tween(800, easing = EaseInOut))
    ) {
        Box(
            modifier = Modifier.fillMaxSize(),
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
                isActive = true
            )

            // Content
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 32.dp)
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
                        color = WolfSuccess
                    )
                } else {
                    Text(
                        text = "昨晚的死者",
                        fontSize = 16.sp,
                        color = WolfDayPhaseText.copy(alpha = 0.7f)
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
                                color = WolfDanger
                            )
                        }
                    }
                }
                Spacer(modifier = Modifier.height(32.dp))
                WerewolfPrimaryButton(
                    onClick = onContinue,
                    text = "继续",
                    modifier = Modifier.fillMaxWidth(0.6f)
                )
            }
        }
    }
}
