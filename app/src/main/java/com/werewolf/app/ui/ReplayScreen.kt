package com.werewolf.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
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
import com.werewolf.data.entity.GamePlayerEntity
import com.werewolf.data.entity.NightActionEntity
import com.werewolf.data.entity.SpeechRecordEntity
import com.werewolf.data.entity.VoteRecordEntity
import com.werewolf.engine.model.Role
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

    private val _sessionInfo = MutableStateFlow<ReplaySessionInfo?>(null)
    val sessionInfo: StateFlow<ReplaySessionInfo?> = _sessionInfo

    private val _players = MutableStateFlow<List<GamePlayerEntity>>(emptyList())
    val players: StateFlow<List<GamePlayerEntity>> = _players

    private val _rounds = MutableStateFlow<List<RoundReplay>>(emptyList())
    val rounds: StateFlow<List<RoundReplay>> = _rounds

    fun loadReplay(gameId: Long) {
        viewModelScope.launch(Dispatchers.IO) {
            val session = gameDao.getGame(gameId)
            val playerList = gameDao.getPlayers(gameId)
            val nights = gameDao.getNightActions(gameId)
            val speeches = gameDao.getSpeeches(gameId)
            val votes = gameDao.getVotes(gameId)

            _sessionInfo.value = session?.let {
                ReplaySessionInfo(
                    boardSize = (it.boardType ?: "6").toIntOrNull() ?: 6,
                    winner = when (it.winnerCamp) {
                        "wolf" -> "🐺 狼人胜利"
                        "good" -> "😇 好人胜利"
                        else -> "未结束"
                    },
                    rounds = it.roundsPlayed,
                    gameMode = it.gameMode ?: "human"
                )
            }
            _players.value = playerList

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

data class ReplaySessionInfo(
    val boardSize: Int,
    val winner: String,
    val rounds: Int,
    val gameMode: String
)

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
    val sessionInfo by viewModel.sessionInfo.collectAsState()
    val players by viewModel.players.collectAsState()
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
        if (sessionInfo == null && rounds.isEmpty()) {
            Box(
                modifier = Modifier.fillMaxSize().padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(Modifier.height(16.dp))
                    Text("加载中...", style = MaterialTheme.typography.bodyMedium)
                }
            }
        } else {
            Column(modifier = Modifier.fillMaxSize().padding(padding)) {
                // 对局概况 + 玩家身份表
                if (sessionInfo != null || players.isNotEmpty()) {
                    Card(
                        modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
                    ) {
                        Column(Modifier.padding(12.dp)) {
                            // 对局信息
                            sessionInfo?.let { info ->
                                Row(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Text("${info.boardSize}人局", fontWeight = FontWeight.Bold)
                                    Text(info.winner, fontWeight = FontWeight.Bold)
                                    Text("${info.rounds}轮", style = MaterialTheme.typography.bodySmall)
                                }
                                Spacer(Modifier.height(8.dp))
                            }
                            // 玩家身份表
                            if (players.isNotEmpty()) {
                                Text("玩家身份", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                                Spacer(Modifier.height(4.dp))
                                LazyRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    items(players) { p ->
                                        val role = try { Role.valueOf(p.role) } catch (_: Exception) { null }
                                        val bgColor = when (role?.camp) {
                                            "wolf" -> MaterialTheme.colorScheme.errorContainer
                                            else -> MaterialTheme.colorScheme.surfaceVariant
                                        }
                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = bgColor
                                        ) {
                                            Column(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                horizontalAlignment = Alignment.CenterHorizontally
                                            ) {
                                                Text("${p.playerIndex}号", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                                Text(
                                                    "${role?.emoji ?: "❓"} ${role?.displayName ?: p.role}",
                                                    fontSize = 10.sp
                                                )
                                                if (p.diedRound != null && p.diedRound > 0) {
                                                    Text("第${p.diedRound}轮出局", fontSize = 9.sp,
                                                        color = MaterialTheme.colorScheme.error)
                                                } else if (p.isAlive) {
                                                    Text("存活", fontSize = 9.sp,
                                                        color = MaterialTheme.colorScheme.primary)
                                                }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                if (rounds.isEmpty()) {
                    Box(
                        modifier = Modifier.fillMaxSize(),
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("🔄", fontSize = 48.sp)
                            Spacer(Modifier.height(16.dp))
                            Text("暂无回放数据", style = MaterialTheme.typography.titleMedium)
                            Text("该对局没有记录详细操作", style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                } else {
                    // 轮次标签
                    if (rounds.size > 1) {
                        ScrollableTabRow(
                            selectedTabIndex = selectedRound.coerceAtMost(rounds.size - 1),
                            modifier = Modifier.fillMaxWidth()
                        ) {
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
                            modifier = Modifier.fillMaxSize().padding(horizontal = 12.dp, vertical = 8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            // 夜晚记录
                            if (current.nightActions.isNotEmpty()) {
                                item {
                                    Text("🌙 夜晚行动", fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.titleSmall)
                                }
                                items(current.nightActions) { action ->
                                    val actorRole = players.firstOrNull { it.playerIndex == action.actorId }?.let {
                                        try { Role.valueOf(it.role) } catch (_: Exception) { null }
                                    }
                                    val actionDesc = when (action.actionType) {
                                        "kill" -> "🔪 刀杀"
                                        "protect" -> "🛡️ 守护"
                                        "check" -> "🔮 查验"
                                        "save" -> "💚 救人"
                                        "poison" -> "☠️ 毒杀"
                                        "skip" -> "⏭️ 跳过"
                                        else -> action.actionType
                                    }
                                    val targetDesc = if (action.targetId != null) "→ ${action.targetId}号" else ""
                                    val resultDesc = action.result?.let {
                                        if (it == "wolf") " (🐺狼人)" else if (it == "good" || it == "villager" || it == "god") " (😇好人)" else " ($it)"
                                    } ?: ""
                                    Card(shape = RoundedCornerShape(8.dp)) {
                                        Text(
                                            "${actorRole?.emoji ?: ""} ${action.actorId}号 $actionDesc $targetDesc$resultDesc",
                                            modifier = Modifier.padding(12.dp),
                                            style = MaterialTheme.typography.bodyMedium
                                        )
                                    }
                                }
                            }

                            // 发言记录
                            if (current.speeches.isNotEmpty()) {
                                item {
                                    Text("💬 发言", fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.titleSmall)
                                }
                                items(current.speeches) { speech ->
                                    val speakerRole = players.firstOrNull { it.playerIndex == speech.speakerId }?.let {
                                        try { Role.valueOf(it.role) } catch (_: Exception) { null }
                                    }
                                    Card(
                                        shape = RoundedCornerShape(8.dp),
                                        colors = if (speech.content?.startsWith("【") == true)
                                            CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.tertiaryContainer)
                                        else CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                                    ) {
                                        Column(Modifier.padding(12.dp)) {
                                            Text(
                                                "${speakerRole?.emoji ?: ""} ${speech.speakerId}号 ${speakerRole?.displayName ?: ""}",
                                                fontWeight = FontWeight.Bold,
                                                style = MaterialTheme.typography.labelMedium
                                            )
                                            Text(speech.content ?: "", style = MaterialTheme.typography.bodyMedium)
                                        }
                                    }
                                }
                            }

                            // 投票记录
                            if (current.votes.isNotEmpty()) {
                                item {
                                    Text("🗳️ 投票", fontWeight = FontWeight.Bold,
                                        style = MaterialTheme.typography.titleSmall)
                                }
                                items(current.votes) { vote ->
                                    val voterRole = players.firstOrNull { it.playerIndex == vote.voterId }?.let {
                                        try { Role.valueOf(it.role) } catch (_: Exception) { null }
                                    }
                                    val targetDesc = if (vote.targetId != null) "→ ${vote.targetId}号" else "弃权"
                                    val voteTypeDesc = when (vote.voteType) {
                                        "pk" -> "【PK】"
                                        "police_election" -> "【警长】"
                                        else -> ""
                                    }
                                    Text(
                                        "$voteTypeDesc${voterRole?.emoji ?: ""} ${vote.voterId}号 → $targetDesc",
                                        modifier = Modifier.padding(vertical = 4.dp),
                                        style = MaterialTheme.typography.bodyMedium
                                    )
                                }
                            }

                            // 底部留白
                            item { Spacer(Modifier.height(32.dp)) }
                        }
                    }
                }
            }
        }
    }
}
