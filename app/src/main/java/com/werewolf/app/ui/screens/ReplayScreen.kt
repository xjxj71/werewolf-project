package com.werewolf.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.ScrollableTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.werewolf.app.ui.ReplayViewModel
import com.werewolf.app.ui.components.GlassCard
import com.werewolf.app.ui.theme.SetStatusBarIcons
import com.werewolf.engine.model.Role

@Composable
fun ReplayScreen(
    gameId: Long,
    onBack: () -> Unit,
    viewModel: ReplayViewModel = hiltViewModel()
) {
    SetStatusBarIcons(darkIcons = true)
    val sessionInfo by viewModel.sessionInfo.collectAsState()
    val players by viewModel.players.collectAsState()
    val rounds by viewModel.rounds.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val error by viewModel.error.collectAsState()
    var selectedRound by remember { mutableIntStateOf(0) }

    LaunchedEffect(gameId) { viewModel.loadReplay(gameId) }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .background(MaterialTheme.colorScheme.background)
            .statusBarsPadding()
            .navigationBarsPadding()
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 4.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
            }
            Text(
                text = "对局回放",
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.weight(1f),
                textAlign = TextAlign.Center
            )
            Spacer(modifier = Modifier.padding(24.dp))
        }

        when {
            isLoading -> {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        CircularProgressIndicator()
                        Spacer(modifier = Modifier.height(16.dp))
                        Text("加载回放中…", style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            error != null -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("回放加载失败", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            error ?: "",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            textAlign = TextAlign.Center
                        )
                        Spacer(modifier = Modifier.height(24.dp))
                        Button(onClick = { viewModel.loadReplay(gameId) }) {
                            Text("重试")
                        }
                        Spacer(modifier = Modifier.height(12.dp))
                        OutlinedButton(onClick = onBack) {
                            Text("返回")
                        }
                    }
                }
            }
            sessionInfo == null && rounds.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(24.dp),
                    contentAlignment = Alignment.Center
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text("未找到该对局", style = MaterialTheme.typography.titleMedium)
                        Spacer(modifier = Modifier.height(24.dp))
                        OutlinedButton(onClick = onBack) {
                            Text("返回")
                        }
                    }
                }
            }
            else -> {
            sessionInfo?.let { info ->
                GlassCard(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column {
                            Text("板型", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${info.boardSize}人局", style = MaterialTheme.typography.titleMedium)
                        }
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("结果", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(
                                info.winner,
                                style = MaterialTheme.typography.titleMedium,
                                color = if (info.winner.contains("好人")) MaterialTheme.colorScheme.tertiary
                                else MaterialTheme.colorScheme.error
                            )
                        }
                        Column(horizontalAlignment = Alignment.End) {
                            Text("轮数", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text("${info.rounds}", style = MaterialTheme.typography.titleMedium)
                        }
                    }
                }
            }

            if (players.isNotEmpty()) {
                Spacer(modifier = Modifier.height(8.dp))
                LazyRow(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp),
                    horizontalArrangement = Arrangement.spacedBy(6.dp)
                ) {
                    items(players) { p ->
                        val role = try { Role.valueOf(p.role) } catch (_: Exception) { null }
                        val bgColor = when (role?.camp) {
                            "wolf" -> MaterialTheme.colorScheme.errorContainer
                            else -> MaterialTheme.colorScheme.surfaceVariant
                        }
                        Surface(
                            shape = RoundedCornerShape(8.dp),
                            color = bgColor
                        ) {
                            Column(
                                modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp),
                                horizontalAlignment = Alignment.CenterHorizontally
                            ) {
                                Text("${p.playerIndex}号", fontSize = 11.sp, fontWeight = FontWeight.Bold)
                                Text(
                                    "${role?.emoji ?: "?"} ${role?.displayName ?: p.role}",
                                    fontSize = 10.sp
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(8.dp))

            if (rounds.isEmpty()) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    Text("暂无回放数据", style = MaterialTheme.typography.titleMedium)
                }
            } else {
                if (rounds.size > 1) {
                    ScrollableTabRow(
                        selectedTabIndex = selectedRound.coerceAtMost(rounds.size - 1),
                        containerColor = MaterialTheme.colorScheme.surface,
                        contentColor = MaterialTheme.colorScheme.primary,
                        edgePadding = 16.dp
                    ) {
                        rounds.forEachIndexed { index, round ->
                            Tab(
                                selected = selectedRound == index,
                                onClick = { selectedRound = index },
                                text = { Text("第${round.round}轮", fontSize = 12.sp) }
                            )
                        }
                    }
                }

                val current = rounds.getOrNull(selectedRound.coerceAtMost(rounds.size - 1))
                if (current != null) {
                    LazyColumn(
                        modifier = Modifier
                            .weight(1f)
                            .padding(horizontal = 16.dp, vertical = 8.dp),
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        if (current.nightActions.isNotEmpty()) {
                            item {
                                Text(
                                    "夜间行动",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            items(current.nightActions) { action ->
                                val actorRole = players.firstOrNull { it.playerIndex == action.actorId }?.let {
                                    try { Role.valueOf(it.role) } catch (_: Exception) { null }
                                }
                                val actionDesc = when (action.actionType) {
                                    "kill" -> "刀杀"
                                    "protect" -> "守护"
                                    "check" -> "查验"
                                    "save" -> "救人"
                                    "poison" -> "毒杀"
                                    "skip" -> "跳过"
                                    else -> action.actionType
                                }
                                val targetDesc = if (action.targetId != null) " -> ${action.targetId}号" else ""
                                val resultDesc = action.result?.let {
                                    when (it) {
                                        "wolf" -> " (狼人)"
                                        "good", "villager", "god" -> " (好人)"
                                        else -> " ($it)"
                                    }
                                } ?: ""
                                GlassCard(modifier = Modifier.fillMaxWidth()) {
                                    Text(
                                        "${actorRole?.emoji ?: ""} ${action.actorId}号 $actionDesc$targetDesc$resultDesc",
                                        style = MaterialTheme.typography.bodySmall
                                    )
                                }
                            }
                        }

                        if (current.speeches.isNotEmpty()) {
                            item {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    "发言",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            items(current.speeches) { speech ->
                                val speakerRole = players.firstOrNull { it.playerIndex == speech.speakerId }?.let {
                                    try { Role.valueOf(it.role) } catch (_: Exception) { null }
                                }
                                GlassCard(modifier = Modifier.fillMaxWidth()) {
                                    Column {
                                        Text(
                                            "${speakerRole?.emoji ?: ""} ${speech.speakerId}号 ${speakerRole?.displayName ?: ""}",
                                            style = MaterialTheme.typography.labelMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            speech.content ?: "",
                                            style = MaterialTheme.typography.bodySmall
                                        )
                                    }
                                }
                            }
                        }

                        if (current.votes.isNotEmpty()) {
                            item {
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    "投票",
                                    style = MaterialTheme.typography.labelLarge,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                            items(current.votes) { vote ->
                                val targetDesc = if (vote.targetId != null) "-> ${vote.targetId}号" else "弃权"
                                val voteTypeDesc = when (vote.voteType) {
                                    "pk" -> "[PK] "
                                    "police_election" -> "[警长] "
                                    else -> ""
                                }
                                Text(
                                    "$voteTypeDesc${vote.voterId}号 $targetDesc",
                                    modifier = Modifier.padding(vertical = 2.dp),
                                    style = MaterialTheme.typography.bodySmall
                                )
                            }
                        }

                        item { Spacer(modifier = Modifier.height(32.dp)) }
                    }
                }
            }
        }
    }
}
}
