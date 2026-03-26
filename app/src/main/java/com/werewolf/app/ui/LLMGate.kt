package com.werewolf.app.ui

import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.navigation.NavController
import com.werewolf.ai.ApiConfig

/**
 * 检查 LLM 是否就绪
 * 未配置/未测试通过时弹出引导对话框
 */
@Composable
fun LLMGate(
    apiConfig: ApiConfig,
    navController: NavController,
    onReady: () -> Unit,
    content: @Composable () -> Unit
) {
    var showDialog by remember { mutableStateOf(false) }

    content()

    // 首次检查
    LaunchedEffect(Unit) {
        if (!apiConfig.isReady()) {
            showDialog = true
        }
    }

    if (showDialog) {
        AlertDialog(
            onDismissRequest = {
                showDialog = false
                navController.popBackStack()
            },
            title = { Text("⚠️ 需要配置大模型") },
            text = {
                Text(
                    if (!apiConfig.isValid())
                        "请先在设置中填写 API Key，然后测试连接。"
                    else
                        "API 已配置但未通过测试，请在设置中点击「测试连接」确认可用。"
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    showDialog = false
                    navController.navigate("settings") {
                        popUpTo("home")
                    }
                }) {
                    Text("去设置")
                }
            },
            dismissButton = {
                TextButton(onClick = {
                    showDialog = false
                    navController.popBackStack()
                }) {
                    Text("返回")
                }
            }
        )
    }
}

/**
 * 供 ViewModel/Screen 使用的检查方法
 */
fun isLLMReady(apiConfig: ApiConfig): Boolean = apiConfig.isReady()
