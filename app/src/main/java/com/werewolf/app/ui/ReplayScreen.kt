package com.werewolf.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController

data class ReplayEntry(val round: Int, val phase: String, val content: String)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReplayScreen(navController: NavController, gameId: Long) {
    // 示例数据（后续从 Room 加载）
    val entries = remember { listOf(
        ReplayEntry(1, "夜晚", "🐺 狼人刀杀 → 老实人"),
        ReplayEntry(1, "夜晚", "🔍 预言家查验 小狐狸 → 狼人"),
        ReplayEntry(1, "夜晚", "🧪 女巫使用解药救活 → 老实人"),
        ReplayEntry(1, "白天投票", "小狐狸 → 分析师, 老实人 → 分析师, 分析师 → 小狐狸 → 分析师出局"),
        ReplayEntry(2, "夜晚", "🐺 狼人刀杀 → 小白兔"),
    )}

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("📋 对局回放 #$gameId") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.Default.ArrowBack, "返回")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp)
        ) {
            items(entries) { entry ->
                Card(modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                    Column(modifier = Modifier.padding(12.dp)) {
                        Text("第${entry.round}轮 · ${entry.phase}", 
                            style = MaterialTheme.typography.labelMedium)
                        Text(entry.content)
                    }
                }
            }
        }
    }
}
