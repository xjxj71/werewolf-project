package com.werewolf.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.navigation.NavController

data class GameStat(
    val id: Long,
    val date: String,
    val boardSize: Int,
    val playerRole: String,
    val winner: String,
    val isWin: Boolean,
    val rounds: Int
)

private val demoStats = listOf(
    GameStat(1, "2026-03-25", 6, "🐺 狼人", "🐺 狼人", true, 3),
    GameStat(2, "2026-03-25", 6, "🔮 预言家", "😇 好人", true, 4),
    GameStat(3, "2026-03-26", 9, "👤 村民", "🐺 狼人", false, 5),
    GameStat(4, "2026-03-26", 6, "🧪 女巫", "😇 好人", true, 3),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameStatsScreen(navController: NavController) {
    val totalGames = demoStats.size
    val wins = demoStats.count { it.isWin }
    val winRate = if (totalGames > 0) (wins * 100 / totalGames) else 0

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("📊 战绩统计") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                    }
                }
            )
        }
    ) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            // 总览卡片
            item {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                ) {
                    Column(Modifier.padding(16.dp)) {
                        Text("总览", fontSize = 18.sp, fontWeight = FontWeight.Bold)
                        Spacer(Modifier.height(8.dp))
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceEvenly
                        ) {
                            StatItem("总局数", "$totalGames")
                            StatItem("胜场", "$wins")
                            StatItem("胜率", "${winRate}%")
                        }
                    }
                }
            }

            // 按角色统计
            item {
                Text("按角色", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            }
            val roleGroups = demoStats.groupBy { it.playerRole }
            items(roleGroups.toList()) { (role, games) ->
                val roleWins = games.count { it.isWin }
                Card(modifier = Modifier.fillMaxWidth()) {
                    Row(
                        modifier = Modifier.fillMaxWidth().padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(role, fontWeight = FontWeight.Bold)
                        Text("${games.size}局 · ${roleWins}胜 · ${if (games.isNotEmpty()) roleWins * 100 / games.size else 0}%")
                    }
                }
            }

            // 历史对局
            item {
                Spacer(Modifier.height(8.dp))
                Text("历史对局", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
            }
            items(demoStats) { stat ->
                Card(modifier = Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(12.dp)) {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(stat.date, style = MaterialTheme.typography.bodySmall)
                            Text(
                                if (stat.isWin) "✅ 胜利" else "❌ 失败",
                                color = if (stat.isWin) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                fontWeight = FontWeight.Bold
                            )
                        }
                        Text("${stat.boardSize}人局 · ${stat.playerRole} · ${stat.winner} · ${stat.rounds}轮")
                        TextButton(onClick = { navController.navigate("replay/${stat.id}") }) {
                            Text("🔄 查看回放")
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun StatItem(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, fontSize = 28.sp, fontWeight = FontWeight.Bold)
        Text(label, style = MaterialTheme.typography.bodySmall)
    }
}
