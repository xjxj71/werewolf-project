package com.werewolf.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController
import com.werewolf.engine.model.GameState
import com.werewolf.app.viewmodel.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SpectatorScreen(
    navController: NavController,
    boardSize: Int = 6,
    viewModel: SpectatorViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    LaunchedEffect(Unit) {
        viewModel.startSpectating(boardSize)
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("👁️ 观战模式 · ${boardSize}人局") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                    }
                },
                actions = {
                    // 速度控制
                    var expanded by remember { mutableStateOf(false) }
                    Box {
                        TextButton(onClick = { expanded = true }) { Text("⏩ 速度") }
                        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                            DropdownMenuItem(text = { Text("0.5x") }, onClick = { viewModel.setSpeed(0.5f); expanded = false })
                            DropdownMenuItem(text = { Text("1x") }, onClick = { viewModel.setSpeed(1f); expanded = false })
                            DropdownMenuItem(text = { Text("2x") }, onClick = { viewModel.setSpeed(2f); expanded = false })
                            DropdownMenuItem(text = { Text("5x") }, onClick = { viewModel.setSpeed(5f); expanded = false })
                        }
                    }
                }
            )
        }
    ) { padding ->
        when (val state = uiState) {
            is SpectatorUiState.Idle -> {
                Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is SpectatorUiState.Watching -> {
                SpectatorContent(state, Modifier.padding(padding))
            }
            is SpectatorUiState.GameOver -> {
                SpectatorGameOver(state, navController, Modifier.padding(padding))
            }
        }
    }
}

@Composable
private fun SpectatorContent(state: SpectatorUiState.Watching, modifier: Modifier = Modifier) {
    val listState = rememberLazyListState()

    Column(modifier = modifier.fillMaxSize()) {
        // 阶段 & 玩家状态
        Text(
            "第${state.round}轮 · ${state.phase.displayName()}",
            modifier = Modifier.padding(8.dp),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            state.players.forEach { p ->
                val color = when {
                    !p.isAlive -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.outline
                }
                AssistChip(onClick = {}, label = {
                    Text("${p.emoji}${p.index}号", fontSize = 11.sp, color = color)
                })
            }
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

        // 消息流
        LazyColumn(
            modifier = Modifier.weight(1f).padding(horizontal = 8.dp),
            state = listState
        ) {
            items(state.messages) { msg ->
                Card(
                    colors = if (msg.isSystem)
                        CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    else CardDefaults.cardColors(),
                    shape = RoundedCornerShape(8.dp),
                    modifier = Modifier.fillMaxWidth().padding(vertical = 2.dp)
                ) {
                    Column(Modifier.padding(8.dp)) {
                        if (!msg.isSystem) {
                            Text("${msg.emoji} ${msg.sender}", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                        }
                        Text(msg.content, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            if (state.isProcessing) {
                item {
                    Row(Modifier.padding(8.dp), verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(14.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("AI思考中...", style = MaterialTheme.typography.bodySmall)
                    }
                }
            }
        }
        LaunchedEffect(state.messages.size) {
            if (state.messages.isNotEmpty()) listState.animateScrollToItem(state.messages.size - 1)
        }
    }
}

@Composable
private fun SpectatorGameOver(
    state: SpectatorUiState.GameOver,
    navController: NavController,
    modifier: Modifier = Modifier
) {
    Column(
        modifier = modifier.fillMaxSize().padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(state.winner, fontSize = 32.sp, fontWeight = FontWeight.Bold)
        Spacer(Modifier.height(16.dp))
        state.players.forEach { p ->
            Text("${p.emoji} ${p.index}号 ${p.role.displayName} — ${if (p.isAlive) "存活" else p.diedReason ?: "出局"}")
        }
        Spacer(Modifier.height(32.dp))
        Button(onClick = { navController.popBackStack() }, modifier = Modifier.fillMaxWidth()) {
            Text("🏠 返回")
        }
    }
}

private fun GameState.Phase.displayName(): String = when (this) {
    GameState.Phase.WOLF_NIGHT -> "🐺 狼人行动"
    GameState.Phase.GUARD_NIGHT -> "🛡️ 守卫行动"
    GameState.Phase.SEER_NIGHT -> "🔮 预言家查验"
    GameState.Phase.WITCH_NIGHT -> "🧪 女巫行动"
    GameState.Phase.DAYBREAK -> "☀️ 天亮"
    GameState.Phase.LAST_WORDS -> "💀 遗言"
    GameState.Phase.DAY_SPEECH -> "💬 自由发言"
    GameState.Phase.VOTING -> "🗳️ 投票"
    GameState.Phase.PK_SPEECH -> "⚔️ PK发言"
    GameState.Phase.PK_VOTING -> "⚔️ PK投票"
    GameState.Phase.GAME_OVER -> "🏆 游戏结束"
}
