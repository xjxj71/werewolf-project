package com.werewolf.app.ui.screens

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.werewolf.app.ui.components.ChatMessage
import com.werewolf.app.ui.components.ChatMessageData
import com.werewolf.app.ui.components.MessageType
import com.werewolf.app.ui.components.PhaseHeader
import com.werewolf.app.ui.components.PlayerAvatar
import com.werewolf.app.ui.displayName
import com.werewolf.app.ui.screens.game.GameOverScreen
import com.werewolf.app.viewmodel.SpectatorUiState
import com.werewolf.app.viewmodel.SpectatorViewModel
import com.werewolf.engine.model.GameState

@Composable
fun SpectatorScreen(
    boardSize: Int,
    onBackToMenu: () -> Unit,
    viewModel: SpectatorViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    var speed by remember { mutableFloatStateOf(1f) }

    val isNightPhase = when (val state = uiState) {
        is SpectatorUiState.Watching -> state.phase in listOf(
            GameState.Phase.WOLF_NIGHT,
            GameState.Phase.GUARD_NIGHT,
            GameState.Phase.SEER_NIGHT,
            GameState.Phase.WITCH_NIGHT
        )
        else -> false
    }

    val bgColor by animateColorAsState(
        targetValue = if (isNightPhase) Color(0xFF0D1B2A) else MaterialTheme.colorScheme.background,
        animationSpec = tween(600),
        label = "specBg"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
    ) {
        when (val state = uiState) {
            is SpectatorUiState.Watching -> {
                SpectatorBoard(
                    state = state,
                    isNightPhase = isNightPhase,
                    speed = speed,
                    onSpeedChange = { speed = it }
                )
            }
            is SpectatorUiState.GameOver -> {
                GameOverScreen(
                    winner = state.winner,
                    players = state.players,
                    humanRole = null,
                    onBackToMenu = onBackToMenu,
                    onPlayAgain = onBackToMenu
                )
            }
            else -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text("准备中...", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun SpectatorBoard(
    state: SpectatorUiState.Watching,
    isNightPhase: Boolean,
    speed: Float,
    onSpeedChange: (Float) -> Unit
) {
    val players = state.players
    val leftPlayers = players.take(players.size / 2)
    val rightPlayers = players.drop(players.size / 2)

    val chatListState = rememberLazyListState()
    LaunchedEffect(state.messages.size) {
        if (state.messages.isNotEmpty()) {
            chatListState.animateScrollToItem(state.messages.size - 1)
        }
    }

    Column(modifier = Modifier.fillMaxSize()) {
        PhaseHeader(
            isNightPhase = isNightPhase,
            phaseText = "观战 · 第${state.round}轮 · ${state.phase.displayName()}"
        )

        Row(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
                .padding(horizontal = 4.dp)
        ) {
            Column(
                modifier = Modifier
                    .width(54.dp)
                    .fillMaxHeight()
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                leftPlayers.forEach { player ->
                    PlayerAvatar(
                        emoji = player.emoji,
                        number = player.index,
                        isDead = !player.isAlive,
                        isSpeaking = state.currentSpeaker == player.index
                    )
                }
            }

            LazyColumn(
                state = chatListState,
                modifier = Modifier
                    .weight(1f)
                    .fillMaxHeight()
                    .padding(horizontal = 4.dp),
                contentPadding = PaddingValues(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                items(state.messages, key = { "${it.sender}_${it.content.hashCode()}" }) { msg ->
                    ChatMessage(
                        message = ChatMessageData(
                            sender = msg.sender,
                            emoji = msg.emoji,
                            content = msg.content,
                            type = when {
                                msg.isSystem -> MessageType.SYSTEM
                                else -> MessageType.AI
                            }
                        )
                    )
                }
            }

            Column(
                modifier = Modifier
                    .width(54.dp)
                    .fillMaxHeight()
                    .padding(vertical = 4.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                rightPlayers.forEach { player ->
                    PlayerAvatar(
                        emoji = player.emoji,
                        number = player.index,
                        isDead = !player.isAlive,
                        isSpeaking = state.currentSpeaker == player.index
                    )
                }
            }
        }

        SpeedControl(speed = speed, onSpeedChange = onSpeedChange)
    }
}

@Composable
private fun SpeedControl(speed: Float, onSpeedChange: (Float) -> Unit) {
    val speeds = listOf(0.5f, 1f, 2f, 5f)

    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surface)
            .padding(horizontal = 16.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(
            "速度",
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        speeds.forEach { s ->
            val isSelected = speed == s
            if (isSelected) {
                Button(
                    onClick = {},
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.height(32.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.primary
                    )
                ) {
                    Text("${s}x", fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                }
            } else {
                OutlinedButton(
                    onClick = { onSpeedChange(s) },
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.height(32.dp),
                    contentPadding = PaddingValues(horizontal = 12.dp)
                ) {
                    Text("${s}x", fontSize = 12.sp)
                }
            }
        }
    }
}
