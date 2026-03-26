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
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            // ===== LLM 配置 =====
            Text("🤖 大模型配置（LLM）", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                "通过 OpenRouter 调用 mimo-v2-pro 进行 AI 对话和推理",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(16.dp))

            OutlinedTextField(
                value = state.llmModelId,
                onValueChange = { viewModel.updateField { copy(llmModelId = it, saved = false, testResult = TestResult.None) } },
                label = { Text("模型 ID") },
                placeholder = { Text("xiaomi/mimo-v2-pro") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = state.llmApiUrl,
                onValueChange = { viewModel.updateField { copy(llmApiUrl = it, saved = false, testResult = TestResult.None) } },
                label = { Text("API 地址") },
                placeholder = { Text("https://openrouter.ai/api/v1/chat/completions") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = state.llmApiKey,
                onValueChange = { viewModel.updateField { copy(llmApiKey = it, saved = false, testResult = TestResult.None) } },
                label = { Text("API Key（OpenRouter）") },
                visualTransformation = PasswordVisualTransformation(),
                placeholder = { Text("sk-or-v1-...") },
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(24.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(16.dp))

            // ===== TTS 配置 =====
            Text("🔊 语音合成（TTS）— 可选", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(8.dp))
            Text(
                "不填则纯文字模式，填了可开启语音播报",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(modifier = Modifier.height(16.dp))

            OutlinedTextField(
                value = state.ttsModelId,
                onValueChange = { viewModel.updateField { copy(ttsModelId = it, saved = false) } },
                label = { Text("TTS 模型 ID") },
                placeholder = { Text("mimo-v2-tts") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = state.ttsApiUrl,
                onValueChange = { viewModel.updateField { copy(ttsApiUrl = it, saved = false) } },
                label = { Text("TTS API 地址") },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))

            OutlinedTextField(
                value = state.ttsApiKey,
                onValueChange = { viewModel.updateField { copy(ttsApiKey = it, saved = false) } },
                label = { Text("TTS API Key") },
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(24.dp))

            // ===== 操作按钮 =====
            Button(
                onClick = {
                    val ok = viewModel.save()
                    if (ok) viewModel.updateField { copy(saved = true) }
                },
                modifier = Modifier.fillMaxWidth()
            ) {
                Text(if (state.saved) "✅ 已保存" else "💾 保存配置")
            }

            Spacer(modifier = Modifier.height(8.dp))

            OutlinedButton(
                onClick = { viewModel.testConnection() },
                enabled = state.testResult !is TestResult.Testing,
                modifier = Modifier.fillMaxWidth()
            ) {
                if (state.testResult is TestResult.Testing) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("测试中...")
                } else {
                    Text("🔗 测试连接")
                }
            }

            // 测试结果提示
            when (val result = state.testResult) {
                is TestResult.Success -> {
                    Spacer(modifier = Modifier.height(8.dp))
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)) {
                        Text(
                            "✅ 连接成功！回复：${result.reply}",
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
                is TestResult.Error -> {
                    Spacer(modifier = Modifier.height(8.dp))
                    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
                        Text(
                            "❌ ${result.message}",
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodyMedium
                        )
                    }
                }
                else -> {}
            }

            Spacer(modifier = Modifier.height(24.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(16.dp))

            // ===== 帮助信息 =====
            Text("📖 配置说明", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(8.dp))

            Text("1. 注册 OpenRouter 账号：https://openrouter.ai", style = MaterialTheme.typography.bodyMedium)
            Text("2. 在 Keys 页面创建 API Key（sk-or-v1-...）", style = MaterialTheme.typography.bodyMedium)
            Text("3. 充值后即可使用 mimo-v2-pro 等模型", style = MaterialTheme.typography.bodyMedium)
            Spacer(Modifier.height(8.dp))
            Text("默认模型：xiaomi/mimo-v2-pro", style = MaterialTheme.typography.bodySmall)
            Text("也可换成 deepseek/deepseek-chat-v3 等其他模型", style = MaterialTheme.typography.bodySmall)

            Spacer(modifier = Modifier.height(24.dp))
            HorizontalDivider()
            Spacer(modifier = Modifier.height(16.dp))

            Text("📱 关于", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(8.dp))
            Text("AI 狼人杀 v1.0.0", style = MaterialTheme.typography.bodyMedium)
            Text("纯单机 · 用户自带 API Key", style = MaterialTheme.typography.bodySmall)
            Text("LLM: OpenRouter (mimo-v2-pro)", style = MaterialTheme.typography.bodySmall)
        }
    }
}
