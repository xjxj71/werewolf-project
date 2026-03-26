package com.werewolf.app.ui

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
import androidx.lifecycle.ViewModel
import androidx.navigation.NavController
import com.werewolf.app.viewmodel.GameRepository
import com.werewolf.app.viewmodel.GameResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import javax.inject.Inject

@HiltViewModel
class GameStatsViewModel @Inject constructor(
    private val repository: GameRepository
) : ViewModel() {

    private val _results = MutableStateFlow(repository.getAllResults())
    val results: StateFlow<List<GameResult>> = _results

    fun refresh() {
        _results.value = repository.getAllResults()
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun GameStatsScreen(
    navController: NavController,
    viewModel: GameStatsViewModel = hiltViewModel()
) {
    LaunchedEffect(Unit) { viewModel.refresh() }
    val results by viewModel.results.collectAsState()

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
        if (results.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("📊", fontSize = 48.sp)
                    Spacer(Modifier.height(16.dp))
                    Text("还没有对战记录", style = MaterialTheme.typography.titleMedium)
                    Text("去玩一局吧！", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            val totalGames = results.size
            val wins = results.count { it.isWin }
            val winRate = if (totalGames > 0) wins * 100 / totalGames else 0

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
                val roleGroups = results.groupBy { it.playerRoleName }
                items(roleGroups.toList()) { (role, games) ->
                    val roleWins = games.count { it.isWin }
                    val roleRate = if (games.isNotEmpty()) roleWins * 100 / games.size else 0
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.fillMaxWidth().padding(16.dp),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(role, fontWeight = FontWeight.Bold)
                            Text("${games.size}局 · ${roleWins}胜 · ${roleRate}%")
                        }
                    }
                }

                // 历史对局
                item {
                    Spacer(Modifier.height(8.dp))
                    Text("历史对局", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleMedium)
                }
                items(results) { stat ->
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
                            Text("${stat.boardSize}人局 · ${stat.playerRoleName} · ${stat.winner} · ${stat.rounds}轮")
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
