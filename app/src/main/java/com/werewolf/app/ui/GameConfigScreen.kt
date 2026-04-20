package com.werewolf.app.ui

import android.util.Log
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
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.navigation.NavController
import com.werewolf.ai.ApiConfig
import com.werewolf.data.db.GameDao
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltViewModel
class GameConfigCheckViewModel @Inject constructor(
    val apiConfig: ApiConfig,
    private val gameDao: GameDao
) : ViewModel() {
    private val _configLoaded = MutableStateFlow(false)
    val configLoaded: StateFlow<Boolean> = _configLoaded

    init {
        viewModelScope.launch(Dispatchers.IO) {
            try {
                val llmKey = gameDao.getConfig("llm_api_key")
                if (llmKey != null) apiConfig.setLlmApiKey(llmKey)
                val llmModel = gameDao.getConfig("llm_model_id")
                if (llmModel != null) apiConfig.setLlmModelId(llmModel)
                val llmUrl = gameDao.getConfig("llm_api_url")
                if (llmUrl != null) apiConfig.setLlmApiUrl(llmUrl)
                val ttsKey = gameDao.getConfig("tts_api_key")
                if (ttsKey != null) apiConfig.setTtsApiKey(ttsKey)
                val ttsModel = gameDao.getConfig("tts_model_id")
                if (ttsModel != null) apiConfig.setTtsModelId(ttsModel)
                val ttsUrl = gameDao.getConfig("tts_api_url")
                if (ttsUrl != null) apiConfig.setTtsApiUrl(ttsUrl)
                val llmTestPassed = gameDao.getConfig("llm_test_passed")
                apiConfig.setTestPassed(llmTestPassed == "true")
                val ttsTestPassed = gameDao.getConfig("tts_test_passed")
                apiConfig.setTtsTestPassed(ttsTestPassed == "true")
            } catch (e: Exception) {
                Log.e("GameConfigCheck", "加载 API 配置失败: ${e.message}", e)
            } finally {
                _configLoaded.value = true
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
fun GameConfigScreen(
    navController: NavController,
    checkVM: GameConfigCheckViewModel = hiltViewModel()
) {
    var selectedBoard by remember { mutableStateOf(6) }
    var hasGuard by remember { mutableStateOf(true) }
    var showLLMDialog by remember { mutableStateOf(false) }
    val configLoaded by checkVM.configLoaded.collectAsState()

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

            if (!configLoaded) {
                // 配置加载中
                Button(
                    onClick = {},
                    enabled = false,
                    modifier = Modifier.fillMaxWidth().height(56.dp)
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("加载配置中...", fontSize = 20.sp)
                }
            } else {
                Button(
                    onClick = {
                        if (checkVM.apiConfig.isReady()) {
                            navController.navigate("game/${selectedBoard}/${hasGuard}") { popUpTo("home") }
                        } else {
                            showLLMDialog = true
                        }
                    },
                    modifier = Modifier.fillMaxWidth().height(56.dp)
                ) {
                    Text("🐺 开始游戏", fontSize = 20.sp)
                }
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
                    if (!checkVM.apiConfig.isTtsConfigured()) msgs.add("• TTS 语音：未配置 API Key（纯文字模式）")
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
