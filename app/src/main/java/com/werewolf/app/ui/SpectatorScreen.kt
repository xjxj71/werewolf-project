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
    hasGuard: Boolean = true,
    viewModel: SpectatorViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    // 如果是 Idle 状态且传了 boardSize，直接开始
    LaunchedEffect(Unit) {
        if (uiState is SpectatorUiState.Idle) {
            viewModel.startSpectating(boardSize, hasGuard)
        }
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

/**
 * 观战模式配置页面
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun SpectatorConfigScreen(
    navController: NavController,
    viewModel: SpectatorViewModel = hiltViewModel(),
    checkVM: GameConfigCheckViewModel = hiltViewModel()
) {
    var selectedBoard by remember { mutableStateOf(6) }
    var hasGuard by remember { mutableStateOf(true) }
    var showLLMDialog by remember { mutableStateOf(false) }

    val boards = listOf(6, 9, 10, 12)
    val boardDesc = mapOf(
        6 to "2狼 预言家+女巫 2民",
        9 to "3狼 预言家+女巫+猎人 3民",
        10 to "3狼 预言家+女巫+猎人 4民",
        12 to "4狼 预言家+女巫+猎人+(守卫/白痴) 4民"
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("👁️ 观战配置") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Text("玩家人数", style = MaterialTheme.typography.titleMedium)
            Spacer(Modifier.height(16.dp))

            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                boards.forEach { board ->
                    FilterChip(
                        selected = selectedBoard == board,
                        onClick = { selectedBoard = board },
                        label = { Text("${board}人", fontSize = 18.sp) }
                    )
                }
            }

            Spacer(Modifier.height(24.dp))
            Text("当前板型：${selectedBoard}人局", fontWeight = FontWeight.Bold)
            Text(boardDesc[selectedBoard] ?: "", style = MaterialTheme.typography.bodyMedium)

            if (selectedBoard == 12) {
                Spacer(Modifier.height(16.dp))
                Text("第 4 神职", style = MaterialTheme.typography.titleSmall)
                Spacer(Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(selected = hasGuard, onClick = { hasGuard = true }, label = { Text("🛡️ 守卫") })
                    Spacer(Modifier.width(8.dp))
                    FilterChip(selected = !hasGuard, onClick = { hasGuard = false }, label = { Text("🤡 白痴") })
                }
            }

            Spacer(Modifier.weight(1f))
            Button(
                onClick = {
                    if (checkVM.apiConfig.isReady()) {
                        viewModel.startSpectating(selectedBoard, hasGuard)
                        navController.navigate("spectator/${selectedBoard}/${hasGuard}") {
                            popUpTo("home")
                        }
                    } else {
                        showLLMDialog = true
                    }
                },
                modifier = Modifier.fillMaxWidth().height(56.dp)
            ) {
                Text("👁️ 开始观战", fontSize = 20.sp)
            }
        }

        // LLM/TTS 未就绪提示
        if (showLLMDialog) {
            AlertDialog(
                onDismissRequest = { showLLMDialog = false },
                title = { Text("⚠️ 需要配置并测试大模型") },
                text = {
                    val msgs = mutableListOf<String>()
                    if (!checkVM.apiConfig.isLlmReady()) msgs.add("• LLM 文字模型：未配置或未测试通过")
                    if (!checkVM.apiConfig.isTtsReady()) msgs.add("• TTS 语音模型：已填 Key 但未测试通过")
                    Text("请先完成以下配置：\n${msgs.joinToString("\n")}\n\n前往设置 → 测试连接")
                },
                confirmButton = {
                    TextButton(onClick = { showLLMDialog = false; navController.navigate("settings") { popUpTo("home") } }) { Text("去设置") }
                },
                dismissButton = {
                    TextButton(onClick = { showLLMDialog = false }) { Text("取消") }
                }
            )
        }
    }
}

@Composable
private fun SpectatorContent(state: SpectatorUiState.Watching, modifier: Modifier = Modifier) {
    val listState = rememberLazyListState()

    Column(modifier = modifier.fillMaxSize()) {
        Text(
            "第${state.round}轮 · ${state.phase.displayName()}",
            modifier = Modifier.padding(8.dp),
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Row(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 8.dp),
            horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)
        ) {
            state.players.forEach { p ->
                val isSpeaking = p.index == state.currentSpeaker
                val bgColor = when {
                    !p.isAlive -> MaterialTheme.colorScheme.errorContainer
                    isSpeaking -> MaterialTheme.colorScheme.tertiaryContainer
                    else -> MaterialTheme.colorScheme.surfaceVariant
                }
                val textColor = when {
                    !p.isAlive -> MaterialTheme.colorScheme.onErrorContainer
                    isSpeaking -> MaterialTheme.colorScheme.onTertiaryContainer
                    else -> MaterialTheme.colorScheme.onSurfaceVariant
                }
                Surface(
                    shape = RoundedCornerShape(16.dp),
                    color = bgColor,
                    modifier = Modifier.height(28.dp)
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(2.dp)
                    ) {
                        if (isSpeaking) {
                            Text("🎤", fontSize = 11.sp)
                        }
                        Text(
                            "${p.emoji}${p.index}号",
                            fontSize = 11.sp,
                            color = textColor,
                            fontWeight = if (isSpeaking) FontWeight.Bold else FontWeight.Normal
                        )
                    }
                }
            }
        }

        HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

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
