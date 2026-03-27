package com.werewolf.app.ui

import androidx.compose.foundation.layout.*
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
import com.werewolf.ai.ApiConfig
import com.werewolf.app.viewmodel.GameViewModel
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import androidx.lifecycle.ViewModel

@HiltViewModel
class GameConfigCheckViewModel @Inject constructor(
    val apiConfig: ApiConfig
) : ViewModel()

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GameConfigScreen(
    navController: NavController,
    viewModel: GameViewModel = hiltViewModel(),
    checkVM: GameConfigCheckViewModel = hiltViewModel()
) {
    var selectedBoard by remember { mutableStateOf(6) }
    var hasGuard by remember { mutableStateOf(true) }
    var showLLMDialog by remember { mutableStateOf(false) }

    val boards = listOf(6, 9, 10, 12)
    val boardDesc = mapOf(
        6 to "2狼 预言家+女巫 2民",
        9 to "3狼 预言家+女巫+猎人 3民",
        10 to "3狼 预言家+女巫+猎人 4民",
        12 to "4狼 预言家+女巫+猎人+(守卫/白痴) 4民"
    )

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("新建游戏") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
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

            FlowRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                boards.forEach { board ->
                    FilterChip(
                        selected = selectedBoard == board,
                        onClick = { selectedBoard = board },
                        label = { Text("${board}人", fontSize = 18.sp) }
                    )
                }
            }

            Spacer(modifier = Modifier.height(24.dp))
            Text("当前板型：${selectedBoard}人局", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            Text(boardDesc[selectedBoard] ?: "", style = MaterialTheme.typography.bodyMedium)

            if (selectedBoard == 12) {
                Spacer(modifier = Modifier.height(16.dp))
                Text("第 4 神职", style = MaterialTheme.typography.titleSmall)
                Spacer(modifier = Modifier.height(8.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    FilterChip(selected = hasGuard, onClick = { hasGuard = true }, label = { Text("🛡️ 守卫") })
                    Spacer(modifier = Modifier.width(8.dp))
                    FilterChip(selected = !hasGuard, onClick = { hasGuard = false }, label = { Text("🤡 白痴") })
                }
            }

            Spacer(modifier = Modifier.weight(1f))

            Button(
                onClick = {
                    if (checkVM.apiConfig.isReady()) {
                        viewModel.startGame(selectedBoard, hasGuard)
                        navController.navigate("game") { popUpTo("home") }
                    } else {
                        showLLMDialog = true
                    }
                },
                modifier = Modifier.fillMaxWidth().height(56.dp)
            ) {
                Text("🐺 开始游戏", fontSize = 20.sp)
            }
        }

        // LLM/TTS 未就绪提示
        if (showLLMDialog) {
            AlertDialog(
                onDismissRequest = { showLLMDialog = false },
                title = { Text("⚠️ 需要配置并测试大模型") },
                text = {
                    val msgs = mutableListOf<String>()
                    if (!checkVM.apiConfig.isLlmReady()) msgs.add("• LLM 文字模型：未配置或未测试通过")
                    if (!checkVM.apiConfig.isTtsReady()) msgs.add("• TTS 语音模型：已填 Key 但未测试通过")
                    Text("请先完成以下配置：\n${msgs.joinToString("\n")}\n\n前往设置 → 测试连接")
                },
                confirmButton = {
                    TextButton(onClick = { showLLMDialog = false; navController.navigate("settings") { popUpTo("home") } }) { Text("去设置") }
                },
                dismissButton = {
                    TextButton(onClick = { showLLMDialog = false }) { Text("取消") }
                }
            )
        }
    }
}
