package com.werewolf.app.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameStatsScreen(
    navController: NavController,
    viewModel: GameStatsViewModel = hiltViewModel()
) {
    val results by viewModel.results.collectAsState()
    val stats by viewModel.stats.collectAsState()
    val selectedMode by viewModel.selectedMode.collectAsState()
    val humanTotal by viewModel.humanTotal.collectAsState()
    val spectatorTotal by viewModel.spectatorTotal.collectAsState()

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
        Column(
            modifier = Modifier.fillMaxSize().padding(padding)
        ) {
            // 模式切换 Tab
            TabRow(selectedTabIndex = if (selectedMode == "human") 0 else 1) {
                Tab(
                    selected = selectedMode == "human",
                    onClick = { viewModel.selectMode("human") },
                    text = { Text("🎮 真人模式 ($humanTotal)") }
                )
                Tab(
                    selected = selectedMode == "spectator",
                    onClick = { viewModel.selectMode("spectator") },
                    text = { Text("👁️ 观战模式 ($spectatorTotal)") }
                )
            }

            if (results.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("📊", fontSize = 48.sp)
                        Spacer(Modifier.height(16.dp))
                        Text(
                            if (selectedMode == "human") "还没有真人对战记录" else "还没有观战记录",
                            style = MaterialTheme.typography.titleMedium
                        )
                        Text(
                            if (selectedMode == "human") "去玩一局吧！" else "去观战一局吧！",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            } else {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    // 总览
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
                                    StatItem("总局数", "${stats.totalGames}")
                                    if (selectedMode == "human") {
                                        StatItem("胜率", "${stats.winRate}%")
                                    } else {
                                        StatItem("狼胜", "${results.count { it.winner.contains("狼人") }}")
                                    }
                                }
                            }
                        }
                    }

                    // 按角色（仅真人模式）
                    if (selectedMode == "human" && stats.byRole.isNotEmpty()) {
                        item {
                            Text("按角色", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                        }
                        items(stats.byRole.toList()) { (roleName, pair) ->
                            val (total, wins) = pair
                            val rate = if (total > 0) wins * 100 / total else 0
                            Card(modifier = Modifier.fillMaxWidth()) {
                                Row(
                                    modifier = Modifier.fillMaxWidth().padding(16.dp),
                                    horizontalArrangement = Arrangement.SpaceBetween,
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(roleName, fontWeight = FontWeight.Bold)
                                    Text("${total}局 · ${wins}胜 · ${rate}%")
                                }
                            }
                        }
                    }

                    // 历史对局
                    item {
                        Spacer(Modifier.height(8.dp))
                        Text("历史对局", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                    }
                    items(results) { stat ->
                        Card(
                            modifier = Modifier.fillMaxWidth()
                                .clickable { navController.navigate("replay/${stat.id}") }
                        ) {
                            Column(Modifier.padding(12.dp)) {
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text(stat.date, style = MaterialTheme.typography.bodySmall)
                                    if (stat.gameMode == "spectator") {
                                        Text(
                                            stat.winner,
                                            fontWeight = FontWeight.Bold,
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    } else {
                                        Text(
                                            if (stat.isWin) "✅ 胜利" else "❌ 失败",
                                            color = if (stat.isWin) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                                            fontWeight = FontWeight.Bold
                                        )
                                    }
                                }
                                Text("${stat.boardSize}人局 · ${stat.playerRoleName} · ${stat.rounds}轮",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold)
                                if (stat.gameMode == "spectator") {
                                    Text("全场AI对局 · ${stat.winner}胜 · 点击查看详情 →",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                } else {
                                    Text("点击查看对局回放 →",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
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
