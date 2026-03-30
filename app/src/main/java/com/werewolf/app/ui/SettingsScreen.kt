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
    var showLlmAdvanced by remember { mutableStateOf(false) }
    var showTtsAdvanced by remember { mutableStateOf(false) }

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

            OutlinedTextField(
                value = state.llmApiKey,
                onValueChange = { viewModel.updateField { copy(llmApiKey = it, saved = false, llmTestResult = TestResult.None, llmTestPassed = false) } },
                label = { Text("API Key") },
                visualTransformation = PasswordVisualTransformation(),
                placeholder = { Text("智谱开放平台的 API Key") },
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            if (state.llmTestPassed && state.llmTestResult is TestResult.None) {
                Text("✅ LLM 已测试通过", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }

            // 高级设置（可折叠）
            TextButton(onClick = { showLlmAdvanced = !showLlmAdvanced }) {
                Text(if (showLlmAdvanced) "▼ 高级设置（收起）" else "▶ 高级设置（模型/地址）")
            }
            if (showLlmAdvanced) {
                OutlinedTextField(
                    value = state.llmModelId,
                    onValueChange = { viewModel.updateField { copy(llmModelId = it, saved = false, llmTestResult = TestResult.None, llmTestPassed = false) } },
                    label = { Text("模型 ID") },
                    placeholder = { Text("glm-4.7") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = state.llmApiUrl,
                    onValueChange = { viewModel.updateField { copy(llmApiUrl = it, saved = false, llmTestResult = TestResult.None, llmTestPassed = false) } },
                    label = { Text("API 地址") },
                    placeholder = { Text("https://open.bigmodel.cn/api/paas/v4/chat/completions") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                TextButton(onClick = { viewModel.resetLlmDefaults() }) {
                    Text("🔄 恢复默认（智谱 GLM-4.7）")
                }
            }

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
            Text("不填则纯文字模式", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)

            OutlinedTextField(
                value = state.ttsApiKey,
                onValueChange = { viewModel.updateField { copy(ttsApiKey = it, saved = false, ttsTestResult = TestResult.None, ttsTestPassed = false) } },
                label = { Text("TTS API Key") },
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth(),
                singleLine = true
            )
            if (state.ttsTestPassed && state.ttsTestResult is TestResult.None) {
                Text("✅ TTS 已测试通过", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.primary)
            }

            // TTS 高级设置
            TextButton(onClick = { showTtsAdvanced = !showTtsAdvanced }) {
                Text(if (showTtsAdvanced) "▼ 高级设置（收起）" else "▶ 高级设置（模型/地址）")
            }
            if (showTtsAdvanced) {
                OutlinedTextField(
                    value = state.ttsModelId,
                    onValueChange = { viewModel.updateField { copy(ttsModelId = it, saved = false, ttsTestResult = TestResult.None, ttsTestPassed = false) } },
                    label = { Text("TTS 模型 ID") },
                    placeholder = { Text("mimo-v2-tts") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                OutlinedTextField(
                    value = state.ttsApiUrl,
                    onValueChange = { viewModel.updateField { copy(ttsApiUrl = it, saved = false, ttsTestResult = TestResult.None, ttsTestPassed = false) } },
                    label = { Text("TTS API 地址") },
                    placeholder = { Text("https://api.xiaomimimo.com/v1/chat/completions") },
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )
                TextButton(onClick = { viewModel.resetTtsDefaults() }) {
                    Text("🔄 恢复默认（小米 Mimo）")
                }
            }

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
            Text("1. 注册智谱 AI：https://open.bigmodel.cn", style = MaterialTheme.typography.bodySmall)
            Text("2. 创建 API Key", style = MaterialTheme.typography.bodySmall)
            Text("3. 充值（支持支付宝）后测试连接，通过即可开始游戏", style = MaterialTheme.typography.bodySmall)
            Text("默认 LLM: 智谱 GLM-4.7 | 默认 TTS: 小米 Mimo", style = MaterialTheme.typography.bodySmall)
            Text("高级设置可更换为其他兼容 OpenAI 格式的 API", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun TestResultCard(result: TestResult) {
    when (result) {
        is TestResult.Success -> {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                Text(
                    "✅ ${result.reply}",
                    modifier = Modifier.padding(12.dp).fillMaxWidth(),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 5
                )
            }
        }
        is TestResult.Error -> {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                Column(modifier = Modifier.padding(12.dp).fillMaxWidth()) {
                    Text(
                        "❌ ${result.message}",
                        style = MaterialTheme.typography.bodyMedium,
                        maxLines = 8
                    )
                }
            }
        }
        else -> {}
    }
}
