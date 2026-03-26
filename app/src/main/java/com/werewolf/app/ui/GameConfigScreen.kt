package com.werewolf.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameConfigScreen(navController: NavController) {
    var selectedBoard by remember { mutableStateOf("6") }
    val boards = listOf("6", "9", "10", "12")
    val boardDesc = mapOf(
        "6" to "2狼 预言家+女巫 2民",
        "9" to "3狼 预言家+女巫+猎人 3民",
        "10" to "3狼 预言家+女巫+猎人 4民",
        "12" to "4狼 预言家+女巫+猎人+(守卫/白痴) 4民"
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("新建游戏") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.Default.ArrowBack, "返回")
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
            Spacer(modifier = Modifier.height(16.dp))

            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                boards.forEach { board ->
                    FilterChip(
                        selected = selectedBoard == board,
                        onClick = { selectedBoard = board },
                        label = { Text("${board}人", fontSize = 18.sp) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
            Text("当前板型：${selectedBoard}人局", style = MaterialTheme.typography.titleMedium)
            Text(boardDesc[selectedBoard] ?: "", style = MaterialTheme.typography.bodyMedium)

            if (selectedBoard == "12") {
                Spacer(modifier = Modifier.height(16.dp))
                var hasGuard by remember { mutableStateOf(true) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("第 4 神职：")
                    FilterChip(selected = hasGuard, onClick = { hasGuard = true }, label = { Text("守卫") })
                    Spacer(modifier = Modifier.width(8.dp))
                    FilterChip(selected = !hasGuard, onClick = { hasGuard = false }, label = { Text("白痴") })
                }
            }

            Spacer(modifier = Modifier.height(32.dp))
            Text("你的角色", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(onClick = { /* 随机分配 */ }) { Text("🎲 随机分配") }

            Spacer(modifier = Modifier.weight(1f))
            Button(
                onClick = { navController.navigate("game") },
                modifier = Modifier.fillMaxWidth().height(56.dp)
            ) { Text("🐺 开始游戏", fontSize = 20.sp) }
        }
    }
}
