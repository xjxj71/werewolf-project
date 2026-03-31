package com.werewolf.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.Send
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
import com.werewolf.engine.model.Role
import com.werewolf.app.viewmodel.*

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameScreen(
    navController: NavController,
    viewModel: GameViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    when (val state = uiState) {
        is GameUiState.Idle -> {
            LaunchedEffect(Unit) {
                viewModel.startGame(6)
            }
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        is GameUiState.Configuring -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
                Text("正在准备游戏...", modifier = Modifier.padding(top = 80.dp))
            }
        }
        is GameUiState.Playing -> {
            PlayingScreen(
                state = state,
                viewModel = viewModel,
                onBack = { navController.popBackStack() }
            )
        }
        is GameUiState.GameOver -> {
            GameOverScreen(
                state = state,
                onBack = { navController.popBackStack() },
                onRestart = { viewModel.startGame(6) }
            )
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PlayingScreen(
    state: GameUiState.Playing,
    viewModel: GameViewModel,
    onBack: () -> Unit
) {
    var inputText by remember { mutableStateOf("") }
    val listState = rememberLazyListState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        "🐺 第${state.round}轮 · ${state.phase.displayName()}",
                        fontSize = 16.sp
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                    }
                },
                actions = {
                    var saved by remember { mutableStateOf(false) }
                    IconButton(onClick = {
                        saved = viewModel.saveGame()
                    }) {
                        Text(if (saved) "✅" else "💾", fontSize = 18.sp)
                    }
                }
            )
        },
        bottomBar = {
            GameBottomBar(state = state, viewModel = viewModel)
        }
    ) { padding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
        ) {
            // 玩家状态栏
            PlayerStatusBar(players = state.players, currentSpeaker = state.currentSpeaker)

            // 聊天消息区
            LazyColumn(
                modifier = Modifier
                    .weight(1f)
                    .padding(horizontal = 8.dp),
                state = listState
            ) {
                items(state.messages) { msg ->
                    GameMessageBubble(msg)
                    Spacer(modifier = Modifier.height(4.dp))
                }

                // 处理中指示器
                if (state.isProcessing) {
                    item {
                        Row(
                            modifier = Modifier.padding(8.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("AI 正在思考...", style = MaterialTheme.typography.bodySmall)
                        }
                    }
                }
            }

            // 自动滚动到最新消息
            LaunchedEffect(state.messages.size) {
                if (state.messages.isNotEmpty()) {
                    listState.animateScrollToItem(state.messages.size - 1)
                }
            }

            // 输入区
            if (state.needsInput) {
                InputArea(
                    state = state,
                    viewModel = viewModel,
                    inputText = inputText,
                    onInputChange = { inputText = it }
                )
            }
        }
    }
}

@Composable
private fun PlayerStatusBar(players: List<PlayerInfo>, currentSpeaker: Int? = null) {
    LazyRow(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(4.dp, Alignment.CenterHorizontally)
    ) {
        items(players) { player ->
            val isSpeaking = player.index == currentSpeaker
            val bgColor = when {
                !player.isAlive -> MaterialTheme.colorScheme.errorContainer
                isSpeaking -> MaterialTheme.colorScheme.tertiaryContainer
                player.isHuman -> MaterialTheme.colorScheme.primaryContainer
                else -> MaterialTheme.colorScheme.surfaceVariant
            }
            val textColor = when {
                !player.isAlive -> MaterialTheme.colorScheme.onErrorContainer
                isSpeaking -> MaterialTheme.colorScheme.onTertiaryContainer
                player.isHuman -> MaterialTheme.colorScheme.onPrimaryContainer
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
                        "${player.emoji}${player.index}号",
                        fontSize = 11.sp,
                        color = textColor,
                        fontWeight = if (isSpeaking) FontWeight.Bold else FontWeight.Normal
                    )
                }
            }
        }
    }
}

@Composable
private fun InputArea(
    state: GameUiState.Playing,
    viewModel: GameViewModel,
    inputText: String,
    onInputChange: (String) -> Unit
) {
    Card(
        modifier = Modifier
            .fillMaxWidth()
            .padding(8.dp),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(modifier = Modifier.padding(12.dp)) {
            Text(
                "⚡ ${state.inputPrompt}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            Spacer(modifier = Modifier.height(8.dp))

            // 警长选择发言顺序（优先于 when）
            if (state.needsSpeechOrderSelect) {
                Column {
                    Text("⭐ 作为警长，选择从谁开始发言", fontWeight = FontWeight.Bold)
                    Spacer(Modifier.height(8.dp))
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        state.players.filter { it.isAlive }.forEach { player ->
                            Button(
                                onClick = { viewModel.onHumanSpeechOrderSelect(player.index) },
                                modifier = Modifier.height(40.dp)
                            ) {
                                Text("${player.emoji} ${player.index}号 开始")
                            }
                        }
                    }
                }
            } else {
            when (state.phase) {
                GameState.Phase.WOLF_NIGHT -> {
                    val human = state.players.firstOrNull { it.isHuman }
                    // 狼人私聊消息区（仅狼人可见）
                    if (human != null && human.role == Role.WEREWOLF && state.wolfChatMessages.isNotEmpty()) {
                        Column(modifier = Modifier.heightIn(max = 120.dp)) {
                            Text("🐺 狼人讨论", fontSize = 12.sp, fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.error)
                            state.wolfChatMessages.forEach { msg ->
                                Text(
                                    "${msg.emoji} ${msg.sender}: ${msg.content}",
                                    fontSize = 11.sp,
                                    color = MaterialTheme.colorScheme.onErrorContainer
                                )
                            }
                            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))
                        }
                    }
                    TargetSelectionIncludingSelf(
                        players = state.players,
                        selfIndex = state.humanIndex,
                        onSelect = { viewModel.onHumanWolfKill(it) }
                    )
                }
                GameState.Phase.GUARD_NIGHT -> {
                    TargetSelection(
                        players = state.players,
                        selfIndex = state.humanIndex,
                        onSelect = { viewModel.onHumanGuardProtect(it) }
                    )
                }
                GameState.Phase.SEER_NIGHT -> {
                    TargetSelection(
                        players = state.players,
                        selfIndex = state.humanIndex,
                        onSelect = { viewModel.onHumanSeerCheck(it) }
                    )
                }
                GameState.Phase.WITCH_NIGHT -> {
                    WitchActionPanel(
                        state = state,
                        viewModel = viewModel
                    )
                }
                GameState.Phase.DAY_SPEECH -> {
                    Column {
                        // 狼人自爆按钮
                        val human = state.players.firstOrNull { it.isHuman }
                        if (human != null && human.role == Role.WEREWOLF && human.isAlive) {
                            var showExplodeConfirm by remember { mutableStateOf(false) }
                            Button(
                                onClick = { showExplodeConfirm = true },
                                modifier = Modifier.fillMaxWidth().height(36.dp),
                                colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                            ) {
                                Text("💥 自爆", fontSize = 14.sp)
                            }
                            if (showExplodeConfirm) {
                                AlertDialog(
                                    onDismissRequest = { showExplodeConfirm = false },
                                    title = { Text("⚠️ 确认自爆？") },
                                    text = { Text("自爆后你将当场出局，跳过所有人发言直接进入黑夜。") },
                                    confirmButton = {
                                        TextButton(onClick = {
                                            showExplodeConfirm = false
                                            viewModel.onHumanExplode()
                                        }) { Text("确认自爆", color = MaterialTheme.colorScheme.error) }
                                    },
                                    dismissButton = {
                                        TextButton(onClick = { showExplodeConfirm = false }) { Text("取消") }
                                    }
                                )
                            }
                            Spacer(Modifier.height(8.dp))
                        }
                        Row(
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                        OutlinedTextField(
                            value = inputText,
                            onValueChange = onInputChange,
                            placeholder = { Text("输入发言...") },
                            modifier = Modifier.weight(1f),
                            singleLine = false,
                            maxLines = 3
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        // 语音输入按钮
                        VoiceInputButton(
                            onResult = { text ->
                                viewModel.onHumanSpeech(text)
                            }
                        )
                        IconButton(
                            onClick = {
                                if (inputText.isNotBlank()) {
                                    viewModel.onHumanSpeech(inputText)
                                    onInputChange("")
                                }
                            }
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, "发送")
                        }
                    }
                    }
                }
                GameState.Phase.VOTING -> {
                    TargetSelection(
                        players = state.votableTargets,
                        selfIndex = state.humanIndex,
                        onSelect = { viewModel.submitVote(it) }
                    )
                }
                GameState.Phase.LAST_WORDS -> {
                    // 真人死亡遗言输入
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        OutlinedTextField(
                            value = inputText,
                            onValueChange = onInputChange,
                            placeholder = { Text("输入你的遗言...") },
                            modifier = Modifier.weight(1f),
                            singleLine = false,
                            maxLines = 3
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        IconButton(
                            onClick = {
                                if (inputText.isNotBlank()) {
                                    viewModel.onHumanLastWords(inputText)
                                    onInputChange("")
                                }
                            }
                        ) {
                            Icon(Icons.AutoMirrored.Filled.Send, "发送")
                        }
                    }
                }
                else -> {
                    Text("等待中...")
                }
            }
            }
        }
    }
}

@Composable
private fun TargetSelection(
    players: List<PlayerInfo>,
    selfIndex: Int,
    onSelect: (Int) -> Unit
) {
    val targets = players.filter { it.isAlive && it.index != selfIndex }
    FlowRow(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        targets.forEach { player ->
            Button(
                onClick = { onSelect(player.index) },
                modifier = Modifier.height(40.dp)
            ) {
                Text("${player.emoji} ${player.index}号")
            }
        }
    }
}

/**
 * 目标选择（包含自己，用于狼人自刀）
 */
@Composable
private fun TargetSelectionIncludingSelf(
    players: List<PlayerInfo>,
    selfIndex: Int,
    onSelect: (Int) -> Unit
) {
    val targets = players.filter { it.isAlive }
    Column {
        Text("🗡️ 可以刀任何人（包括自己）", fontSize = 12.sp, color = MaterialTheme.colorScheme.outline)
        Spacer(Modifier.height(4.dp))
        FlowRow(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            targets.forEach { player ->
                val isSelf = player.index == selfIndex
                Button(
                    onClick = { onSelect(player.index) },
                    modifier = Modifier.height(40.dp),
                    colors = if (isSelf) ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
                    else ButtonDefaults.buttonColors()
                ) {
                    Text("${player.emoji} ${player.index}号${if (isSelf) " 🗡️自刀" else ""}")
                }
            }
        }
    }
}

@Composable
private fun WitchActionPanel(
    state: GameUiState.Playing,
    viewModel: GameViewModel
) {
    val human = state.players.firstOrNull { it.isHuman }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        // 被刀目标显示
        val wolfTarget = state.nightTarget
        if (wolfTarget != null) {
            Text("👁️ 今晚被刀的是 ${wolfTarget}号", fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(4.dp))
        }

        // 救人按钮
        Button(
            onClick = {
                if (wolfTarget != null) {
                    viewModel.onHumanWitchSave(wolfTarget)
                }
            },
            enabled = wolfTarget != null,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("💚 救人")
        }

        // 毒人
        TargetSelection(
            players = state.players,
            selfIndex = state.humanIndex,
            onSelect = { viewModel.onHumanWitchPoison(it) }
        )

        // 跳过
        OutlinedButton(
            onClick = { viewModel.onHumanWitchSkip() },
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("⏭️ 跳过")
        }
    }
}

@Composable
private fun GameBottomBar(
    state: GameUiState.Playing,
    viewModel: GameViewModel
) {
    // 预言家查验结果展示
    if (state.seerResult != null) {
        Card(
            modifier = Modifier
                .fillMaxWidth()
                .padding(8.dp),
            colors = CardDefaults.cardColors(
                containerColor = MaterialTheme.colorScheme.tertiaryContainer
            )
        ) {
            Text(
                "🔮 查验结果：${state.seerResult}",
                modifier = Modifier.padding(12.dp),
                fontWeight = FontWeight.Bold
            )
        }
    }
}

@Composable
private fun GameMessageBubble(msg: ChatMessage) {
    Card(
        colors = if (msg.isSystem) {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        } else if (msg.isMe) {
            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
        } else {
            CardDefaults.cardColors()
        },
        shape = RoundedCornerShape(8.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(10.dp)
        ) {
            if (!msg.isSystem) {
                Text(
                    "${msg.emoji} ${msg.sender}",
                    style = MaterialTheme.typography.labelMedium,
                    fontWeight = FontWeight.Bold
                )
            }
            Text(msg.content, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

@Composable
private fun GameOverScreen(
    state: GameUiState.GameOver,
    onBack: () -> Unit,
    onRestart: () -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(
            state.winner,
            fontSize = 32.sp,
            fontWeight = FontWeight.Bold
        )
        Spacer(modifier = Modifier.height(16.dp))

        val human = state.players.firstOrNull { it.isHuman }
        Text(
            "你的身份：${human?.role?.emoji} ${human?.role?.displayName}",
            style = MaterialTheme.typography.titleMedium
        )
        Spacer(modifier = Modifier.height(32.dp))

        Button(
            onClick = onRestart,
            modifier = Modifier.fillMaxWidth().height(56.dp)
        ) {
            Text("🔄 再来一局", fontSize = 20.sp)
        }
        Spacer(modifier = Modifier.height(16.dp))
        OutlinedButton(
            onClick = onBack,
            modifier = Modifier.fillMaxWidth().height(56.dp)
        ) {
            Text("🏠 返回首页", fontSize = 20.sp)
        }
    }
}

// ========== 扩展函数 ==========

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
