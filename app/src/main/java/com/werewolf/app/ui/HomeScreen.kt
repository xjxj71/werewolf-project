package com.werewolf.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController

@Composable
fun HomeScreen(navController: NavController) {
    val context = LocalContext.current
    // 检查是否有存档
    val hasSave = remember {
        try {
            val prefs = context.getSharedPreferences("werewolf.db", android.content.Context.MODE_PRIVATE)
            false // Room 数据库中的存档检查简化处理
        } catch (_: Exception) { false }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(32.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text("🐺 AI 狼人杀", fontSize = 36.sp, textAlign = TextAlign.Center)
        Text(
            "1 个真人 vs N 个 AI",
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(modifier = Modifier.height(48.dp))

        Button(
            onClick = { navController.navigate("game_config") },
            modifier = Modifier.fillMaxWidth().height(56.dp)
        ) {
            Text("🎮 开始游戏", fontSize = 20.sp)
        }

        Spacer(modifier = Modifier.height(16.dp))

        OutlinedButton(
            onClick = { navController.navigate("spectator_config") },
            modifier = Modifier.fillMaxWidth().height(56.dp)
        ) {
            Text("👁️ 观战模式", fontSize = 20.sp)
        }

        Spacer(modifier = Modifier.height(32.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceEvenly
        ) {
            OutlinedButton(onClick = { navController.navigate("role_guide") }) { Text("📖 角色") }
            OutlinedButton(onClick = { navController.navigate("game_stats") }) { Text("📊 战绩") }
            OutlinedButton(onClick = { navController.navigate("persona_editor") }) { Text("🎭 人设") }
            OutlinedButton(onClick = { navController.navigate("settings") }) { Text("⚙️ 设置") }
        }
    }
}
