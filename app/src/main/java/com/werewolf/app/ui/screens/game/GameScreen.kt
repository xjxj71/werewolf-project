package com.werewolf.app.ui.screens.game

import androidx.activity.compose.BackHandler
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.werewolf.app.ui.theme.SetStatusBarIcons
import com.werewolf.app.viewmodel.GameUiState
import com.werewolf.app.viewmodel.GameViewModel
import com.werewolf.engine.model.GameState

@Composable
fun GameScreen(
    boardSize: Int = 6,
    hasGuard: Boolean = true,
    humanSeatIndex: Int = 1,
    humanRoleName: String = "VILLAGER",
    isContinue: Boolean = false,
    spectatorPerspective: String = "civilian",
    viewModel: GameViewModel = hiltViewModel(),
    onBackToMenu: () -> Unit,
    onPlayAgain: (Int) -> Unit
) {
    val uiState by viewModel.uiState.collectAsState()
    var showExitConfirm by remember { mutableStateOf(false) }

    BackHandler(enabled = true) { showExitConfirm = true }
    if (showExitConfirm) {
        AlertDialog(
            onDismissRequest = { showExitConfirm = false },
            title = { Text("退出当前对局？") },
            text = { Text("当前对局进度已自动保存，可在首页选择继续游戏。") },
            confirmButton = {
                TextButton(
                    onClick = {
                        showExitConfirm = false
                        onBackToMenu()
                    }
                ) { Text("退出") }
            },
            dismissButton = {
                TextButton(onClick = { showExitConfirm = false }) { Text("继续游戏") }
            }
        )
    }

    // 游戏启动：Idle/Configuring 状态时开始游戏
    if (uiState is GameUiState.Idle || uiState is GameUiState.Configuring) {
        LaunchedEffect(Unit) {
            // StartError 重试会直接进入 Configuring，此处只在 Idle 时自动开局，避免重复 startGame
            if (uiState !is GameUiState.Idle) return@LaunchedEffect
            if (isContinue) {
                // 读档失败（存档损坏/为空）时不要在加载圈里卡死，直接回首页
                if (!viewModel.continueGame()) {
                    onBackToMenu()
                }
            } else {
                viewModel.startGame(boardSize, hasGuard, humanSeatIndex, humanRoleName, spectatorPerspective)
            }
        }
        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background), contentAlignment = Alignment.Center) {
            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                CircularProgressIndicator()
                Spacer(modifier = Modifier.height(16.dp))
                Text(
                    text = "正在准备对局…",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(24.dp))
                OutlinedButton(onClick = onBackToMenu) {
                    Text("返回")
                }
            }
        }
        SetStatusBarIcons(darkIcons = true)
        return
    }

    val isNightPhase = when (val state = uiState) {
        is GameUiState.Playing -> state.phase in listOf(
            GameState.Phase.WOLF_NIGHT,
            GameState.Phase.GUARD_NIGHT,
            GameState.Phase.SEER_NIGHT,
            GameState.Phase.WITCH_NIGHT
        )
        else -> false
    }

    SetStatusBarIcons(darkIcons = if (uiState is GameUiState.Playing) !isNightPhase else true)

    val bgColor by animateColorAsState(
        targetValue = if (isNightPhase) Color(0xFF0D1B2A) else MaterialTheme.colorScheme.background,
        animationSpec = tween(600),
        label = "gameBg"
    )

    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(bgColor)
    ) {
        when (val state = uiState) {
            is GameUiState.Playing -> {
                GameBoardContent(
                    state = state,
                    isNightPhase = isNightPhase,
                    onPlayerAction = { target ->
                        when (state.phase) {
                            GameState.Phase.WOLF_NIGHT -> viewModel.onHumanWolfKill(target)
                            GameState.Phase.GUARD_NIGHT -> viewModel.onHumanGuardProtect(target)
                            GameState.Phase.SEER_NIGHT -> viewModel.onHumanSeerCheck(target)
                            GameState.Phase.WITCH_NIGHT -> {
                                if (target == -2) viewModel.onHumanWitchSave(state.nightTarget ?: 0)
                                else viewModel.onHumanWitchPoison(target)
                            }
                            else -> {}
                        }
                    },
                    onSkipAction = {
                        when (state.phase) {
                            GameState.Phase.GUARD_NIGHT -> viewModel.onHumanGuardSkip()
                            else -> viewModel.onHumanWitchSkip()
                        }
                    },
                    onSendMessage = { msg ->
                        when (val s = uiState) {
                            is GameUiState.Playing -> {
                                when (s.phase) {
                                    // 死亡遗言
                                    GameState.Phase.LAST_WORDS -> viewModel.onHumanLastWords(msg)
                                    // PK 发言有独立的续流逻辑，不能走普通白天发言
                                    GameState.Phase.PK_SPEECH -> viewModel.onHumanPKSpeech(msg)
                                    else -> viewModel.onHumanSpeech(msg)
                                }
                            }
                            else -> {}
                        }
                    },
                    onVote = { target -> viewModel.submitVote(target) },
                    onElectionVote = { target -> viewModel.submitElectionVote(target) },
                    onHunterShoot = { target -> viewModel.onHumanHunterShoot(target) },
                    onWolfKingTake = { target -> viewModel.onHumanWolfKingTake(target) },
                    onSpeechOrderSelect = { start -> viewModel.onHumanSpeechOrderSelect(start) },
                    onBadgeAction = { target -> viewModel.onHumanPoliceBadge(target) },
                    onBgmVolumeChange = { v -> viewModel.setBgmVolume(v) },
                    onVoiceVolumeChange = { v -> viewModel.setVoiceVolume(v) },
                    onSkipSpeech = { viewModel.skipCurrentSpeech() },
                    onSpeedChange = { sp -> viewModel.setPlaybackSpeed(sp) }
                )
            }
            is GameUiState.GameOver -> {
                GameOverScreen(
                    winner = state.winner,
                    players = state.players,
                    humanRole = state.humanRole,
                    rounds = state.rounds,
                    durationMs = state.durationMs,
                    onBackToMenu = onBackToMenu,
                    onPlayAgain = { onPlayAgain(viewModel.getLastBoardSize()) }
                )
            }
            is GameUiState.StartError -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "开局失败",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground
                    )
                    Spacer(modifier = Modifier.height(8.dp))
                    Text(
                        text = state.message,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                    Spacer(modifier = Modifier.height(24.dp))
                    Button(
                        onClick = {
                            viewModel.startGame(
                                boardSize, hasGuard, humanSeatIndex, humanRoleName, spectatorPerspective
                            )
                        },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("重试")
                    }
                    Spacer(modifier = Modifier.height(12.dp))
                    OutlinedButton(
                        onClick = onBackToMenu,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Text("返回首页")
                    }
                }
            }
            else -> {
                Column(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        text = "对局状态异常，暂时无法显示",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(16.dp))
                    OutlinedButton(onClick = onBackToMenu) {
                        Text("返回首页")
                    }
                }
            }
        }
    }
}
