package com.werewolf.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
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
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.werewolf.data.db.GameDao
import com.werewolf.data.entity.NightActionEntity
import com.werewolf.data.entity.SpeechRecordEntity
import com.werewolf.data.entity.VoteRecordEntity
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class ReplayViewModel @Inject constructor(
    private val gameDao: GameDao
) : ViewModel() {

    private val _rounds = MutableStateFlow<List<RoundReplay>>(emptyList())
    val rounds: StateFlow<List<RoundReplay>> = _rounds

    fun loadReplay(gameId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            val nights = gameDao.getNightActions(gameId)
            val speeches = gameDao.getSpeeches(gameId)
            val votes = gameDao.getVotes(gameId)

            val allRounds = (nights.map { it.roundNum } +
                speeches.map { it.roundNum } +
                votes.map { it.roundNum }).toSet().sorted()

            _rounds.value = allRounds.map { round ->
                RoundReplay(
                    round = round,
                    nightActions = nights.filter { it.roundNum == round },
                    speeches = speeches.filter { it.roundNum == round },
                    votes = votes.filter { it.roundNum == round }
                )
            }
        }
    }
}

data class RoundReplay(
    val round: Int,
    val nightActions: List<NightActionEntity>,
    val speeches: List<SpeechRecordEntity>,
    val votes: List<VoteRecordEntity>
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReplayScreen(
    navController: NavController,
    gameId: Long = 0L,
    viewModel: ReplayViewModel = hiltViewModel()
) {
    val rounds by viewModel.rounds.collectAsState()
    var selectedRound by remember { mutableStateOf(0) }

    LaunchedEffect(Unit) { viewModel.loadReplay(gameId) }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("🔄 对局回放") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                    }
                }
            )
        }
    ) { padding ->
        if (rounds.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    Text("🔄", fontSize = 48.sp)
                    Spacer(Modifier.height(16.dp))
                    Text("暂无回放数据", style = MaterialTheme.typography.titleMedium)
                    Text("对局结束后可查看回放", style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxSize().padding(padding)) {
                // 轮次标签
                if (rounds.size > 1) {
                    ScrollableTabRow(selectedTabIndex = selectedRound.coerceAtMost(rounds.size - 1),
                        modifier = Modifier.fillMaxWidth()) {
                        rounds.forEachIndexed { index, round ->
                            Tab(
                                selected = selectedRound == index,
                                onClick = { selectedRound = index },
                                text = { Text("第${round.round}轮") }
                            )
                        }
                    }
                }

                val current = rounds.getOrNull(selectedRound.coerceAtMost(rounds.size - 1))
                if (current != null) {
                    LazyColumn(
                        modifier = Modifier.fillMaxSize().padding(16.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        // 夜晚记录
                        if (current.nightActions.isNotEmpty()) {
                            item {
                                Text("🌙 夜晚行动", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                            }
                            current.nightActions.forEach { action ->
                                item {
                                    Card(shape = RoundedCornerShape(8.dp)) {
                                        Text(
                                            "${action.actionType}: ${action.actorId}号 → ${action.targetId}号${action.result?.let { " ($it)" } ?: ""}",
                                            modifier = Modifier.padding(12.dp)
                                        )
                                    }
                                }
                            }
                        }

                        // 发言记录
                        if (current.speeches.isNotEmpty()) {
                            item {
                                Text("☀️ 白天发言", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                            }
                            current.speeches.forEach { speech ->
                                item {
                                    Card(shape = RoundedCornerShape(8.dp),
                                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
                                        Column(Modifier.padding(12.dp)) {
                                            Text("${speech.speakerId}号${if (speech.isAi) " (AI)" else ""}",
                                                fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                                            Text(speech.content ?: "", style = MaterialTheme.typography.bodyMedium)
                                        }
                                    }
                                }
                            }
                        }

                        // 投票记录
                        if (current.votes.isNotEmpty()) {
                            item {
                                Text("🗳️ 投票", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                            }
                            current.votes.forEach { vote ->
                                item {
                                    Text("${vote.voterId}号 → ${vote.targetId}号",
                                        style = MaterialTheme.typography.bodyMedium)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}
