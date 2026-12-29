package com.werewolf.app.ui.screens.game

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.werewolf.app.ui.components.PlayerSelectionGrid
import com.werewolf.app.ui.components.PlayerSlotData
import com.werewolf.app.ui.theme.WerewolfTheme
import com.werewolf.app.viewmodel.GameUiState

@Composable
fun WitchPanel(
    state: GameUiState.Playing,
    onSave: () -> Unit,
    onPoison: (Int) -> Unit,
    onSkip: () -> Unit,
    visible: Boolean = true
) {
    var selectedPoisonTarget by remember { mutableStateOf<Int?>(null) }
    var showPoisonGrid by remember { mutableStateOf(false) }
    val extra = WerewolfTheme.extraColors
    val screenHeight = LocalConfiguration.current.screenHeightDp.dp

    val victimPlayer = state.nightTarget?.let { targetIdx ->
        state.players.find { it.index == targetIdx }
    }
    val saveBlockedReason = when {
        state.witchSaveUsed -> "解药已使用"
        victimPlayer == null -> "今晚无人被刀"
        state.players.size == 12 && state.round == 1 && victimPlayer.isHuman -> "12人局首夜不可自救"
        else -> null
    }

    AnimatedVisibility(
        visible = visible,
        enter = slideInVertically(initialOffsetY = { it }) + fadeIn(),
        exit = slideOutVertically(targetOffsetY = { it }) + fadeOut()
    ) {
        Box(
            modifier = Modifier
                .fillMaxSize()
                .background(Color.Black.copy(alpha = 0.55f))
                .clickable(
                    indication = null,
                    interactionSource = remember { MutableInteractionSource() }
                ) {},
            contentAlignment = Alignment.BottomCenter
        ) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .heightIn(max = screenHeight * 0.85f)
                    .shadow(16.dp, RoundedCornerShape(20.dp, 20.dp, 0.dp, 0.dp))
                    .background(
                        MaterialTheme.colorScheme.surface,
                        RoundedCornerShape(20.dp, 20.dp, 0.dp, 0.dp)
                    )
                    .navigationBarsPadding()
                    .padding(16.dp)
            ) {
                Text(
                    "🧪 女巫行动",
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.primary,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(modifier = Modifier.height(12.dp))

                if (victimPlayer != null) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .background(extra.dangerLight, RoundedCornerShape(10.dp))
                            .padding(10.dp),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            "今晚的受害者: ${victimPlayer.emoji} ${victimPlayer.name}",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            color = extra.dangerText
                        )
                    }
                }

                Spacer(modifier = Modifier.height(12.dp))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(10.dp)
                ) {
                    PotionCard(
                        emoji = "💚",
                        label = "解药",
                        description = saveBlockedReason ?: "救活被害者",
                        color = MaterialTheme.colorScheme.tertiary,
                        borderColor = MaterialTheme.colorScheme.tertiary,
                        enabled = saveBlockedReason == null,
                        onClick = onSave,
                        modifier = Modifier.weight(1f)
                    )
                    PotionCard(
                        emoji = "💜",
                        label = "毒药",
                        description = if (state.witchPoisonUsed) "毒药已使用" else "毒杀一名玩家",
                        color = Color(0xFF8B5CF6),
                        borderColor = Color(0xFF8B5CF6),
                        enabled = !state.witchPoisonUsed,
                        onClick = {
                            showPoisonGrid = !showPoisonGrid
                            selectedPoisonTarget = null
                        },
                        modifier = Modifier.weight(1f)
                    )
                }

                if (showPoisonGrid) {
                    Spacer(modifier = Modifier.height(10.dp))
                    Text(
                        "选择毒杀目标",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    PlayerSelectionGrid(
                        players = state.players
                            .filter { it.isAlive && !it.isHuman }
                            .map { PlayerSlotData(it.index, it.emoji, it.name) },
                        selectedIndex = selectedPoisonTarget,
                        onSelect = { selectedPoisonTarget = it },
                        modifier = Modifier
                            .fillMaxWidth()
                            .weight(1f, fill = false)
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Button(
                        onClick = { selectedPoisonTarget?.let { onPoison(it) } },
                        modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                        shape = RoundedCornerShape(10.dp),
                        enabled = selectedPoisonTarget != null,
                        colors = ButtonDefaults.buttonColors(
                            containerColor = Color(0xFF8B5CF6)
                        )
                    ) {
                        Text("确认毒杀", fontSize = 13.sp)
                    }
                }

                Spacer(modifier = Modifier.height(10.dp))

                OutlinedButton(
                    onClick = onSkip,
                    modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp),
                    shape = RoundedCornerShape(10.dp)
                ) {
                    Text("不使用药水", fontSize = 13.sp)
                }
            }
        }
    }
}

@Composable
private fun PotionCard(
    emoji: String,
    label: String,
    description: String,
    color: Color,
    borderColor: Color,
    enabled: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    val alpha = if (enabled) 1f else 0.4f

    Box(
        modifier = modifier
            .shadow(2.dp, RoundedCornerShape(12.dp))
            .clip(RoundedCornerShape(12.dp))
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = if (enabled) 1f else 0.6f))
            .border(1.dp, borderColor.copy(alpha = 0.3f * alpha), RoundedCornerShape(12.dp))
            .then(if (enabled) Modifier.clickable(onClick = onClick) else Modifier)
            .padding(14.dp),
        contentAlignment = Alignment.Center
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(
                emoji,
                fontSize = 28.sp,
                modifier = Modifier
                    .padding(bottom = 4.dp)
                    .alpha(alpha)
            )
            Text(
                label,
                fontSize = 14.sp,
                fontWeight = FontWeight.Bold,
                color = if (enabled) color else MaterialTheme.colorScheme.onSurfaceVariant
            )
            Text(
                description,
                fontSize = 10.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
