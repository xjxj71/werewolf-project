package com.werewolf.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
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
import androidx.navigation.NavController
import com.werewolf.engine.model.GameState
import com.werewolf.engine.model.Role
import com.werewolf.app.viewmodel.*

/**
 * 对局回放页面
 * 显示游戏完整过程，逐轮回顾
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReplayScreen(
    navController: NavController,
    gameId: Long = 0L
) {
    // 从GameViewModel获取最近一局的记录
    // 如果没有最近一局数据，显示示例
    val demoMessages = remember { generateDemoReplay() }
    var selectedRound by remember { mutableStateOf(0) }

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
        Column(modifier = Modifier.fillMaxSize().padding(padding)) {
            // 轮次选择
            ScrollableTabRow(
                selectedTabIndex = selectedRound,
                modifier = Modifier.fillMaxWidth()
            ) {
                demoMessages.forEachIndexed { index, round ->
                    Tab(
                        selected = selectedRound == index,
                        onClick = { selectedRound = index },
                        text = { Text("第${round.round}轮") }
                    )
                }
            }

            // 回放内容
            val currentRound = demoMessages.getOrNull(selectedRound)
            if (currentRound != null) {
                LazyColumn(
                    modifier = Modifier.fillMaxSize().padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    // 回合标题
                    item {
                        Text(
                            "第${currentRound.round}轮",
                            fontSize = 20.sp,
                            fontWeight = FontWeight.Bold
                        )
                        HorizontalDivider()
                    }

                    // 夜晚记录
                    if (currentRound.nightActions.isNotEmpty()) {
                        item {
                            Text("🌙 夜晚", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                        }
                        currentRound.nightActions.forEach { action ->
                            item {
                                Card(shape = RoundedCornerShape(8.dp)) {
                                    Text(action, modifier = Modifier.padding(12.dp))
                                }
                            }
                        }
                    }

                    // 白天发言
                    if (currentRound.speeches.isNotEmpty()) {
                        item {
                            Text("☀️ 白天发言", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                        }
                        currentRound.speeches.forEach { speech ->
                            item {
                                Card(
                                    shape = RoundedCornerShape(8.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                                ) {
                                    Column(Modifier.padding(12.dp)) {
                                        Text(speech.playerName, fontWeight = FontWeight.Bold, style = MaterialTheme.typography.labelMedium)
                                        Text(speech.content, style = MaterialTheme.typography.bodyMedium)
                                    }
                                }
                            }
                        }
                    }

                    // 投票结果
                    if (currentRound.voteResults.isNotEmpty()) {
                        item {
                            Text("🗳️ 投票结果", fontWeight = FontWeight.Bold, style = MaterialTheme.typography.titleSmall)
                        }
                        currentRound.voteResults.forEach { vote ->
                            item {
                                Text(vote, style = MaterialTheme.typography.bodyMedium)
                            }
                        }
                    }
                }
            }
        }
    }
}

// ========== 数据模型 ==========

data class RoundRecord(
    val round: Int,
    val nightActions: List<String>,
    val speeches: List<SpeechRecord>,
    val voteResults: List<String>
)

data class SpeechRecord(
    val playerName: String,
    val content: String
)

private fun generateDemoReplay(): List<RoundRecord> = listOf(
    RoundRecord(
        round = 1,
        nightActions = listOf(
            "🐺 狼人刀杀 → 老实人",
            "🔮 预言家查验 小狐狸 → 狼人",
            "🧪 女巫使用解药救活 → 老实人"
        ),
        speeches = listOf(
            SpeechRecord("小狐狸 🦊", "大家好，我是好人，我们要仔细分析谁是狼人。"),
            SpeechRecord("老实人 🐻", "第一轮信息不多，我暂时没有特别怀疑的人。"),
            SpeechRecord("小白兔 🐰", "呜呜...我觉得小狐狸好像有点可疑..."),
            SpeechRecord("你 👤", "我同意小白兔，小狐狸的发言确实有点奇怪。")
        ),
        voteResults = listOf(
            "小狐狸(2票) ← 你、小白兔",
            "小白兔(1票) ← 老实人",
            "弃权(0票)",
            "→ 小狐狸被投票出局，身份：🐺 狼人"
        )
    ),
    RoundRecord(
        round = 2,
        nightActions = listOf(
            "🐺 狼人刀杀 → 小白兔"
        ),
        speeches = listOf(
            SpeechRecord("老实人 🐻", "小白兔死了...现在只剩3个人了，大家要仔细想。"),
            SpeechRecord("你 👤", "老实人，你觉得呢？我是好人。")
        ),
        voteResults = listOf(
            "老实人(1票) ← 你",
            "弃权(0票)",
            "→ 好人胜利！"
        )
    )
)
