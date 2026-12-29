package com.werewolf.app.ui.screens.game

import androidx.compose.animation.core.EaseInOut
import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.werewolf.app.ui.components.ConfettiOverlay
import com.werewolf.app.ui.theme.LocalReduceMotion
import com.werewolf.app.ui.theme.WerewolfTheme
import com.werewolf.app.viewmodel.PlayerInfo
import com.werewolf.engine.model.Role

@OptIn(ExperimentalTextApi::class)
@Composable
fun GameOverScreen(
    winner: String,
    players: List<PlayerInfo>,
    humanRole: Role?,
    rounds: Int = 0,
    durationMs: Long = 0,
    onBackToMenu: () -> Unit,
    onPlayAgain: () -> Unit
) {
    val extra = WerewolfTheme.extraColors
    val goodPlayers = remember(players) { players.filter { it.role.camp != "wolf" } }
    val wolfPlayers = remember(players) { players.filter { it.role.camp == "wolf" } }

    // Victory animation
    val reduceMotion = LocalReduceMotion.current
    var trophyScaleState: State<Float>? = null
    var titleGlowState: State<Float>? = null
    if (!reduceMotion) {
        val infiniteTransition = rememberInfiniteTransition(label = "victory")
        trophyScaleState = infiniteTransition.animateFloat(
            initialValue = 0.8f, targetValue = 1.15f,
            animationSpec = infiniteRepeatable(tween(1000, easing = EaseInOut), RepeatMode.Reverse),
            label = "trophyBounce"
        )
        titleGlowState = infiniteTransition.animateFloat(
            initialValue = 0.6f, targetValue = 1f,
            animationSpec = infiniteRepeatable(tween(1500, easing = EaseInOut), RepeatMode.Reverse),
            label = "titleGlow"
        )
    }

    val wolfCount = wolfPlayers.size
    val goodCount = goodPlayers.size
    val humanWon = humanRole?.let { role ->
        if (role.camp == "wolf") winner.contains("狼") else !winner.contains("狼")
    } ?: false
    val titleBrush = remember(extra.goldText, extra.gold) {
        Brush.linearGradient(listOf(extra.goldText, extra.gold, extra.goldText))
    }

    Box(modifier = Modifier.fillMaxSize()) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .background(MaterialTheme.colorScheme.background.copy(alpha = 0.92f))
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(32.dp))

            if (humanRole != null && humanWon) {
                Text(
                    text = "🏆",
                    fontSize = 56.sp,
                    modifier = Modifier.graphicsLayer {
                        val s = trophyScaleState?.value ?: 1f
                        scaleX = s
                        scaleY = s
                    }
                )
            } else {
                Text(
                    text = if (humanRole == null) "观战结果" else "本局结束",
                    style = MaterialTheme.typography.headlineMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
            }
            Spacer(modifier = Modifier.height(12.dp))

            // Gradient title with glow
            Text(
                text = if (winner.contains("胜利")) winner else "$winner 胜利",
                style = TextStyle(
                    fontSize = 26.sp,
                    fontWeight = FontWeight.ExtraBold,
                    brush = titleBrush
                ),
                modifier = Modifier.graphicsLayer { alpha = titleGlowState?.value ?: 1f }
            )

            Text(
                "游戏结束",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )

            if (durationMs > 0) {
                val totalSec = durationMs / 1000
                Spacer(modifier = Modifier.height(6.dp))
                Text(
                    text = "⏱ 总用时 " + String.format(
                        java.util.Locale.US, "%02d:%02d",
                        totalSec / 60, totalSec % 60
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary
                )
            }

            if (humanRole != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(
                                        text = if (humanWon) "🌟 你的身份: ${humanRole.emoji} ${humanRole.displayName} — 你赢了！"
                           else "💔 你的身份: ${humanRole.emoji} ${humanRole.displayName} — 惜败",
                    style = MaterialTheme.typography.bodyLarge,
                    color = if (humanWon) extra.goldText else extra.dangerText
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Stats summary row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                StatBadge(label = "总轮数", value = "$rounds", color = extra.accentText)
                StatBadge(label = "狼人", value = "${wolfCount}", color = extra.roleWolf)
                StatBadge(label = "好人", value = "${goodCount}", color = extra.successText)
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth().weight(1f),
                horizontalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                TeamColumn(
                    title = "好人阵营",
                    titleColor = extra.successText,
                    players = goodPlayers,
                    modifier = Modifier.weight(1f)
                )
                TeamColumn(
                    title = "狼人阵营",
                    titleColor = extra.dangerText,
                    players = wolfPlayers,
                    modifier = Modifier.weight(1f)
                )
            }

            Spacer(modifier = Modifier.height(16.dp))

            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(10.dp)
            ) {
                OutlinedButton(
                    onClick = onBackToMenu,
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(12.dp)
                ) {
                    Text("返回菜单", fontSize = 14.sp)
                }
                Button(
                    onClick = onPlayAgain,
                    modifier = Modifier.weight(1f).height(48.dp),
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Text("再来一局", fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                }
            }
        }

        // Confetti overlay for winning：放在最上层避免被 0.92 alpha 背景遮住；纯 Canvas 不拦截点击
        ConfettiOverlay(
            modifier = Modifier.fillMaxSize(),
            isActive = humanRole != null && humanWon,
            particleCount = 60
        )
    }
}

@Composable
private fun StatBadge(label: String, value: String, color: androidx.compose.ui.graphics.Color) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 20.sp, fontWeight = FontWeight.Bold, color = color)
        Text(label, fontSize = 11.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun TeamColumn(
    title: String,
    titleColor: androidx.compose.ui.graphics.Color,
    players: List<PlayerInfo>,
    modifier: Modifier = Modifier
) {
    Column(modifier = modifier) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            color = titleColor,
            modifier = Modifier.padding(bottom = 8.dp)
        )
        LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            items(players) { p ->
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(
                            MaterialTheme.colorScheme.surfaceVariant,
                            RoundedCornerShape(8.dp)
                        )
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        p.emoji,
                        fontSize = 16.sp,
                        modifier = Modifier.alpha(if (p.isAlive) 1f else 0.5f)
                    )
                    Spacer(modifier = Modifier.width(6.dp))
                    Column {
                        Text(
                            p.name,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.SemiBold
                        )
                        Text(
                            p.role.displayName + if (p.speechMs > 0) String.format(
                                java.util.Locale.US, " · 发言 %.1fs", p.speechMs / 1000.0
                            ) else "",
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                    if (!p.isAlive) {
                        Spacer(modifier = Modifier.weight(1f))
                        Text(
                            "出局",
                            style = MaterialTheme.typography.labelSmall,
                            color = WerewolfTheme.extraColors.dangerText
                        )
                    }
                }
            }
        }
    }
}
