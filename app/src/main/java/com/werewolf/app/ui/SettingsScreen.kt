package com.werewolf.app.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.navigation.NavController

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(navController: NavController) {
    var llmModelId by remember { mutableStateOf("glm-5-flash") }
    var llmApiUrl by remember { mutableStateOf("https://open.bigmodel.cn/api/paas/v4/chat/completions") }
    var llmApiKey by remember { mutableStateOf("") }
    var ttsModelId by remember { mutableStateOf("mimo-v2-tts") }
    var ttsApiUrl by remember { mutableStateOf("") }
    var ttsApiKey by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("⚙️ 设置") },
                navigationIcon = {
                    IconButton(onClick = { navController.popBackStack() }) {
                        Icon(Icons.Default.ArrowBack, "返回")
                    }
                }
            )
        }
    ) { padding ->
        Column(
            modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp)
                .verticalScroll(rememberScrollState())
        ) {
            Text("🤖 AI 模型配置", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(16.dp))

            OutlinedTextField(
                value = llmModelId, onValueChange = { llmModelId = it },
                label = { Text("LLM 模型 ID") }, modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = llmApiUrl, onValueChange = { llmApiUrl = it },
                label = { Text("LLM API 地址") }, modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = llmApiKey, onValueChange = { llmApiKey = it },
                label = { Text("LLM API Key") },
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(24.dp))
            Text("🔊 TTS 配置", style = MaterialTheme.typography.titleMedium)
            Spacer(modifier = Modifier.height(16.dp))

            OutlinedTextField(
                value = ttsModelId, onValueChange = { ttsModelId = it },
                label = { Text("TTS 模型 ID") }, modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = ttsApiUrl, onValueChange = { ttsApiUrl = it },
                label = { Text("TTS API 地址") }, modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = ttsApiKey, onValueChange = { ttsApiKey = it },
                label = { Text("TTS API Key") },
                visualTransformation = PasswordVisualTransformation(),
                modifier = Modifier.fillMaxWidth()
            )

            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = { /* 保存配置到 Room */ },
                modifier = Modifier.fillMaxWidth()
            ) { Text("💾 保存配置") }

            Spacer(modifier = Modifier.height(8.dp))
            OutlinedButton(
                onClick = { /* 测试 LLM 连接 */ },
                modifier = Modifier.fillMaxWidth()
            ) { Text("🔗 测试连接") }
        }
    }
}
