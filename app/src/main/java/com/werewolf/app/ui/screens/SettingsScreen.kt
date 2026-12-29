package com.werewolf.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.werewolf.ai.ApiConfig
import com.werewolf.app.service.MotionPrefs
import com.werewolf.app.ui.SaveResult
import com.werewolf.app.ui.SettingsViewModel
import com.werewolf.app.ui.TestResult
import com.werewolf.app.ui.components.GlassCard
import com.werewolf.app.ui.components.ToggleSwitch
import com.werewolf.app.ui.components.WerewolfPrimaryButton
import com.werewolf.app.ui.components.WerewolfSecondaryButton
import com.werewolf.app.ui.theme.SetStatusBarIcons
import kotlinx.coroutines.launch

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun SettingsScreen(
    onBack: () -> Unit,
    onReduceMotionChange: (Boolean) -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel()
) {
    SetStatusBarIcons(darkIcons = true)
    val state by viewModel.config.collectAsState()
    val context = LocalContext.current
    var reduceMotion by remember { mutableStateOf(MotionPrefs.reduceMotion(context)) }
    var lowPerformance by remember { mutableStateOf(MotionPrefs.lowPerformance(context)) }
    val llmVerified = state.llmTestPassed && state.llmVerifiedSignature.isNotBlank() &&
            state.llmVerifiedSignature == ApiConfig.configSignature(state.llmApiKey, state.llmModelId, state.llmApiUrl)
    val ttsVerified = state.ttsTestPassed && state.ttsVerifiedSignature.isNotBlank() &&
            state.ttsVerifiedSignature == ApiConfig.configSignature(state.ttsApiKey, state.ttsModelId, state.ttsApiUrl)
    val fieldColors = OutlinedTextFieldDefaults.colors(
        unfocusedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
        focusedContainerColor = MaterialTheme.colorScheme.surfaceVariant
    )
    val snackbarHostState = remember { SnackbarHostState() }
    val scope = rememberCoroutineScope()
    var isSaving by remember { mutableStateOf(false) }

    // 唯一退出入口：保存成功才返回，失败提示并允许用户选择直接退出
    fun requestSaveAndExit() {
        // 初载尚未完成时直接返回，避免把默认 _config 覆盖写入数据库
        if (state.isLoading) {
            onBack()
            return
        }
        if (isSaving) return
        isSaving = true
        scope.launch {
            when (viewModel.save()) {
                SaveResult.Success -> onBack()
                SaveResult.BlankKey -> {
                    isSaving = false
                    val result = snackbarHostState.showSnackbar(
                        message = "LLM API Key 为空，本次修改未保存",
                        actionLabel = "仍要退出"
                    )
                    if (result == SnackbarResult.ActionPerformed) onBack()
                }
                SaveResult.IoError -> {
                    isSaving = false
                    snackbarHostState.showSnackbar(message = "配置保存失败，请稍后重试")
                }
            }
        }
    }

    BackHandler(enabled = true) { requestSaveAndExit() }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("设置", style = MaterialTheme.typography.titleLarge) },
                navigationIcon = {
                    IconButton(
                        onClick = { requestSaveAndExit() },
                        enabled = !isSaving
                    ) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "返回")
                    }
                },
                colors = TopAppBarDefaults.topAppBarColors(
                    containerColor = MaterialTheme.colorScheme.background
                )
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { padding ->
        if (state.isLoading) {
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(padding),
                contentAlignment = Alignment.Center
            ) {
                Column(horizontalAlignment = Alignment.CenterHorizontally) {
                    CircularProgressIndicator()
                    Spacer(modifier = Modifier.height(12.dp))
                    Text(
                        "加载配置中…",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            return@Scaffold
        }
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .verticalScroll(rememberScrollState())
                .padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Spacer(modifier = Modifier.height(4.dp))

            SectionLabel("显示与动效")
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    MotionSettingRow(
                        title = "减少动态效果",
                        description = "关闭环境粒子、循环动画和强制3D效果",
                        checked = reduceMotion,
                        onCheckedChange = {
                            reduceMotion = it
                            MotionPrefs.setReduceMotion(context, it)
                            onReduceMotionChange(it)
                        }
                    )
                    MotionSettingRow(
                        title = "低性能模式",
                        description = "减少背景和庆祝动画的粒子数量",
                        checked = lowPerformance,
                        onCheckedChange = {
                            lowPerformance = it
                            MotionPrefs.setLowPerformance(context, it)
                        }
                    )
                }
            }

            SectionLabel("服务商")
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = state.providerPreset == "alibaba",
                            onClick = { viewModel.selectProvider("alibaba") },
                            label = { Text("阿里云 Token Plan", fontSize = 13.sp) }
                        )
                        FilterChip(
                            selected = state.providerPreset == "mimo",
                            onClick = { viewModel.selectProvider("mimo") },
                            label = { Text("小米 Token Plan", fontSize = 13.sp) }
                        )
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        FilterChip(
                            selected = state.providerPreset == "custom",
                            onClick = { viewModel.selectProvider("custom") },
                            label = { Text("自定义第三方提供商", fontSize = 13.sp) }
                        )
                    }
                    Text(
                        text = "选预设会自动填入官方地址；模型 ID 点「获取模型」后从列表选择，获取失败可直接手动填写",
                        fontSize = 12.sp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            SectionLabel("LLM 配置")
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = when {
                            state.llmApiKey.isBlank() -> "当前状态：未配置"
                            llmVerified -> "当前状态：已验证"
                            else -> "当前状态：待验证"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (llmVerified) MaterialTheme.colorScheme.tertiary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = state.llmApiKey,
                        onValueChange = { v -> viewModel.updateField { copy(llmApiKey = v) } },
                        label = { Text("API Key") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = fieldColors
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = state.llmModelId,
                            onValueChange = { v -> viewModel.updateField { copy(llmModelId = v) } },
                            label = { Text("Model ID") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            colors = fieldColors
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        TextButton(
                            onClick = { viewModel.fetchLlmModels() },
                            enabled = !state.llmModelsLoading && state.llmApiKey.isNotBlank()
                        ) {
                            Text(if (state.llmModelsLoading) "获取中..." else "获取模型")
                        }
                    }
                    if (state.llmModelOptions.isNotEmpty()) {
                        ModelPicker(
                            options = state.llmModelOptions,
                            onSelect = { model -> viewModel.updateField { copy(llmModelId = model) } }
                        )
                    }
                    state.llmModelsHint?.let { hint ->
                        Text(
                            text = hint,
                            fontSize = 12.sp,
                            color = if (hint.startsWith("获取失败")) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.tertiary
                        )
                    }
                    OutlinedTextField(
                        value = state.llmApiUrl,
                        onValueChange = { v -> viewModel.updateField { copy(llmApiUrl = v, providerPreset = "custom") } },
                        label = { Text("API URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = fieldColors
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { viewModel.resetLlmDefaults() }) {
                            Text("恢复默认")
                        }
                    }
                    WerewolfPrimaryButton(
                        onClick = { viewModel.testLLM() },
                        text = if (state.llmTestResult is TestResult.Testing) "测试中..." else "测试 LLM 连接",
                        enabled = state.llmApiKey.isNotBlank() && state.llmTestResult !is TestResult.Testing
                    )
                    TestResultIndicator(state.llmTestResult)
                }
            }

            SectionLabel("TTS 配置 (可选)")
            GlassCard(modifier = Modifier.fillMaxWidth()) {
                Column(
                    modifier = Modifier.fillMaxWidth(),
                    verticalArrangement = Arrangement.spacedBy(12.dp)
                ) {
                    Text(
                        text = when {
                            state.ttsApiKey.isBlank() -> "当前状态：未配置"
                            ttsVerified -> "当前状态：已验证"
                            else -> "当前状态：待验证"
                        },
                        style = MaterialTheme.typography.bodySmall,
                        color = if (ttsVerified) MaterialTheme.colorScheme.tertiary
                        else MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = state.ttsApiKey,
                        onValueChange = { v -> viewModel.updateField { copy(ttsApiKey = v) } },
                        label = { Text("TTS API Key") },
                        visualTransformation = PasswordVisualTransformation(),
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = fieldColors
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = state.ttsModelId,
                            onValueChange = { v -> viewModel.updateField { copy(ttsModelId = v) } },
                            label = { Text("TTS Model ID") },
                            singleLine = true,
                            modifier = Modifier.weight(1f),
                            colors = fieldColors
                        )
                        Spacer(modifier = Modifier.width(6.dp))
                        TextButton(
                            onClick = { viewModel.fetchTtsModels() },
                            enabled = !state.ttsModelsLoading && state.ttsApiKey.isNotBlank()
                        ) {
                            Text(if (state.ttsModelsLoading) "获取中..." else "获取模型")
                        }
                    }
                    if (state.ttsModelOptions.isNotEmpty()) {
                        ModelPicker(
                            options = state.ttsModelOptions,
                            onSelect = { model -> viewModel.updateField { copy(ttsModelId = model) } }
                        )
                    }
                    state.ttsModelsHint?.let { hint ->
                        Text(
                            text = hint,
                            fontSize = 12.sp,
                            color = if (hint.startsWith("获取失败")) MaterialTheme.colorScheme.error
                            else MaterialTheme.colorScheme.tertiary
                        )
                    }
                    OutlinedTextField(
                        value = state.ttsApiUrl,
                        onValueChange = { v -> viewModel.updateField { copy(ttsApiUrl = v, providerPreset = "custom") } },
                        label = { Text("TTS API URL") },
                        singleLine = true,
                        modifier = Modifier.fillMaxWidth(),
                        colors = fieldColors
                    )
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        TextButton(onClick = { viewModel.resetTtsDefaults() }) {
                            Text("恢复默认")
                        }
                    }
                    WerewolfPrimaryButton(
                        onClick = { viewModel.testTTS() },
                        text = if (state.ttsTestResult is TestResult.Testing) "测试中..." else "测试 TTS 连接",
                        enabled = state.ttsApiKey.isNotBlank() && state.ttsTestResult !is TestResult.Testing
                    )
                    TestResultIndicator(state.ttsTestResult)
                }
            }

            WerewolfSecondaryButton(
                onClick = { if (!isSaving) requestSaveAndExit() },
                text = if (isSaving) "保存中..." else "保存并返回"
            )

            Spacer(modifier = Modifier.height(16.dp))
        }
    }
}

/** 模型下拉选择器：选择后写入上方 Model ID 输入框（输入框仍可直接手动编辑） */
@Composable
private fun ModelPicker(
    options: List<String>,
    onSelect: (String) -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        TextButton(onClick = { expanded = true }) {
            Text("选择模型 (${options.size}) ▾")
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false }
        ) {
            options.forEach { model ->
                DropdownMenuItem(
                    text = { Text(model, fontSize = 13.sp) },
                    onClick = {
                        onSelect(model)
                        expanded = false
                    }
                )
            }
        }
    }
}

@Composable
private fun MotionSettingRow(
    title: String,
    description: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .toggleable(value = checked, onValueChange = onCheckedChange, role = Role.Switch)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.bodyLarge)
            Text(
                description,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        ToggleSwitch(checked = checked, onCheckedChange = null)
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.primary
    )
}

@Composable
private fun TestResultIndicator(result: TestResult) {
    when (result) {
        is TestResult.Testing -> {
            Text(
                text = "正在连接服务器，请稍候...",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        is TestResult.Success -> {
            Text(
                text = result.reply,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.tertiary
            )
        }
        is TestResult.Error -> {
            Text(
                text = result.message,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error
            )
        }
        is TestResult.None -> {}
    }
}
