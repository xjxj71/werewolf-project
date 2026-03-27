package com.werewolf.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.navigation.NavController

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    navController: NavController,
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val state by viewModel.config.collectAsState()

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("⚙️ 设置") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, "返回")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp, vertical = 8.dp).verticalScroll(rememberScrollState()),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // ===== LLM 配置 =====
            Text("🤖 大模型（LLM）— 必填", style = MaterialTheme.typography.titleMedium)
            Text("通过 OpenRouter 调用 mimo-v2-pro 进行 AI 对话和推理", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            OutlinedTextField(value = state.llmModelId, onValueChange = { viewModel.updateField { copy(llmModelId = it, saved = false, llmTestResult = TestResult.None) } }, label = { Text("模型 ID") }, placeholder = { Text("xiaomi/mimo-v2-pro") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(value = state.llmApiUrl, onValueChange = { viewModel.updateField { copy(llmApiUrl = it, saved = false, llmTestResult = TestResult.None) } }, label = { Text("API 地址") }, placeholder = { Text("https://openrouter.ai/api/v1/chat/completions") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(value = state.llmApiKey, onValueChange = { viewModel.updateField { copy(llmApiKey = it, saved = false, llmTestResult = TestResult.None) } }, label = { Text("API Key（OpenRouter）") }, visualTransformation = PasswordVisualTransformation(), placeholder = { Text("sk-or-v1-...") }, modifier = Modifier.fillMaxWidth(), singleLine = true)

            Button(
                onClick = { viewModel.testLLM() },
                enabled = state.llmTestResult !is TestResult.Testing,
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                if (state.llmTestResult is TestResult.Testing) {
                    CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                    Spacer(Modifier.width(8.dp))
                    Text("LLM 测试中...")
                } else {
                    Text("🔗 测试 LLM 连接", fontSize = 16.sp)
                }
            }
            TestResultCard(state.llmTestResult)

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            // ===== TTS 配置 =====
            Text("🔊 语音合成（TTS）— 可选", style = MaterialTheme.typography.titleMedium)
            Text("不填则纯文字模式。填了 API Key 后需测试通过才能开始游戏", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            OutlinedTextField(value = state.ttsModelId, onValueChange = { viewModel.updateField { copy(ttsModelId = it, saved = false, ttsTestResult = TestResult.None) } }, label = { Text("TTS 模型 ID") }, placeholder = { Text("mimo-v2-tts") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(value = state.ttsApiUrl, onValueChange = { viewModel.updateField { copy(ttsApiUrl = it, saved = false, ttsTestResult = TestResult.None) } }, label = { Text("TTS API 地址") }, modifier = Modifier.fillMaxWidth(), singleLine = true)
            OutlinedTextField(value = state.ttsApiKey, onValueChange = { viewModel.updateField { copy(ttsApiKey = it, saved = false, ttsTestResult = TestResult.None) } }, label = { Text("TTS API Key") }, visualTransformation = PasswordVisualTransformation(), modifier = Modifier.fillMaxWidth(), singleLine = true)

            if (state.ttsApiKey.isNotBlank()) {
                Button(
                    onClick = { viewModel.testTTS() },
                    enabled = state.ttsTestResult !is TestResult.Testing,
                    modifier = Modifier.fillMaxWidth().height(48.dp)
                ) {
                    if (state.ttsTestResult is TestResult.Testing) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                        Text("TTS 测试中...")
                    } else {
                        Text("🔊 测试 TTS 连接", fontSize = 16.sp)
                    }
                }
                TestResultCard(state.ttsTestResult)
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            // ===== 保存 =====
            OutlinedButton(
                onClick = { val ok = viewModel.save(); if (ok) viewModel.updateField { copy(saved = true) } },
                modifier = Modifier.fillMaxWidth().height(48.dp)
            ) {
                Text(if (state.saved) "✅ 已保存" else "💾 保存配置", fontSize = 16.sp)
            }

            HorizontalDivider(modifier = Modifier.padding(vertical = 4.dp))

            // ===== 帮助 =====
            Text("📖 配置说明", style = MaterialTheme.typography.titleSmall)
            Text("1. 注册 OpenRouter：https://openrouter.ai", style = MaterialTheme.typography.bodySmall)
            Text("2. 创建 API Key（sk-or-v1-...）", style = MaterialTheme.typography.bodySmall)
            Text("3. 充值后测试连接，通过即可开始游戏", style = MaterialTheme.typography.bodySmall)
            Text("LLM: xiaomi/mimo-v2-pro（必填）", style = MaterialTheme.typography.bodySmall)
            Text("TTS: mimo-v2-tts（可选，不填纯文字模式）", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun TestResultCard(result: TestResult) {
    when (result) {
        is TestResult.Success -> {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Text("✅ ${result.reply}", modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }
        is TestResult.Error -> {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                Text("❌ ${result.message}", modifier = Modifier.padding(12.dp), style = MaterialTheme.typography.bodyMedium)
            }
        }
        else -> {}
    }
}
