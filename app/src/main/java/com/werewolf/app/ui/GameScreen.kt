package com.werewolf.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController

data class ChatMessage(
    val playerName: String,
    val emoji: String,
    val content: String,
    val isMe: Boolean = false,
    val isSystem: Boolean = false
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameScreen(navController: NavController) {
    // 示例状态（后续替换为 ViewModel）
    var currentRound by remember { mutableStateOf(1) }
    var phase by remember { mutableStateOf("白天 · 自由发言") }
    var inputText by remember { mutableStateOf("") }
    
    val messages = remember { mutableStateListOf(
        ChatMessage("系统", "📢", "游戏开始！6人局：2狼 预言家+女巫 2民", isSystem = true),
        ChatMessage("系统", "🌙", "天黑请闭眼...", isSystem = true),
        ChatMessage("系统", "☀️", "天亮了！昨晚无人死亡。", isSystem = true),
        ChatMessage("小狐狸", "🦊", "大家好，我是好人，我们来分析一下吧！"),
        ChatMessage("老实人", "🐻", "我同意，我们先从昨晚的情况说起。"),
        ChatMessage("小白兔", "🐰", "呜呜，我好害怕...我觉得大家都可疑！"),
    )}

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("🐺 第${currentRound}轮 · $phase") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.Default.ArrowBack, "返回")
                    }
                }
            )
        },
        bottomBar = {
            // 玩家状态栏
            Row(
                modifier = Modifier.fillMaxWidth().padding(8.dp),
                horizontalArrangement = Arrangement.SpaceEvenly
            ) {
                listOf("🦊小狐", "🐻老实", "🐰小兔", "👤你").forEach {
                    AssistChip(onClick = {}, label = { Text(it) })
                }
            }
        }
    ) { padding ->
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            // 对话区
            val listState = rememberLazyListState()
            LazyColumn(
                modifier = Modifier.weight(1f).padding(horizontal = 16.dp),
                state = listState
            ) {
                items(messages) { msg ->
                    MessageBubble(msg)
                    Spacer(modifier = Modifier.height(8.dp))
                }
            }

            // 输入区
            Row(
                modifier = Modifier.fillMaxWidth().padding(8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                OutlinedTextField(
                    value = inputText,
                    onValueChange = { inputText = it },
                    placeholder = { Text("输入发言...") },
                    modifier = Modifier.weight(1f)
                )
                Spacer(modifier = Modifier.width(8.dp))
                IconButton(onClick = {
                    if (inputText.isNotBlank()) {
                        messages.add(ChatMessage("你", "👤", inputText, isMe = true))
                        inputText = ""
                    }
                }) {
                    Icon(Icons.Default.Send, "发送")
                }
                IconButton(onClick = { /* 按住说话 */ }) {
                    Text("🎤", fontSize = 20.sp)
                }
            }
        }
    }
}

@Composable
fun MessageBubble(msg: ChatMessage) {
    Card(
        colors = if (msg.isSystem) CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        else CardDefaults.cardColors()
    ) {
        Column(modifier = Modifier.fillMaxWidth().padding(12.dp)) {
            if (!msg.isSystem) {
                Text("${msg.emoji} ${msg.playerName}", style = MaterialTheme.typography.labelMedium)
            }
            Text(msg.content, style = MaterialTheme.typography.bodyMedium)
        }
    }
}
