package com.werewolf.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.werewolf.ai.ApiConfig
import com.werewolf.ai.LLMClient
import com.werewolf.ai.TTSClient
import com.werewolf.data.db.GameDao
import com.werewolf.data.entity.UserConfigEntity
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val apiConfig: ApiConfig,
    private val llmClient: LLMClient,
    private val ttsClient: TTSClient,
    private val gameDao: GameDao
) : ViewModel() {

    private val _config = MutableStateFlow(SettingsFormState())
    val config: StateFlow<SettingsFormState> = _config

    init { loadFromRoom() }

    private fun loadFromRoom() {
        viewModelScope.launch(Dispatchers.IO) {
            val saved = SettingsFormState(
                llmModelId = gameDao.getConfig("llm_model_id") ?: "xiaomi/mimo-v2-pro",
                llmApiUrl = gameDao.getConfig("llm_api_url") ?: "https://openrouter.ai/api/v1/chat/completions",
                llmApiKey = gameDao.getConfig("llm_api_key") ?: "",
                ttsModelId = gameDao.getConfig("tts_model_id") ?: "mimo-v2-tts",
                ttsApiUrl = gameDao.getConfig("tts_api_url") ?: "",
                ttsApiKey = gameDao.getConfig("tts_api_key") ?: ""
            )
            _config.value = saved
            applyToApiConfig(saved)
        }
    }

    fun updateField(update: SettingsFormState.() -> SettingsFormState) {
        _config.value = _config.value.update()
    }

    fun save(): Boolean {
        val s = _config.value
        if (s.llmApiKey.isBlank()) return false
        applyToApiConfig(s)
        viewModelScope.launch(Dispatchers.IO) {
            gameDao.saveConfig(UserConfigEntity().apply { key = "llm_model_id"; value = s.llmModelId })
            gameDao.saveConfig(UserConfigEntity().apply { key = "llm_api_url"; value = s.llmApiUrl })
            gameDao.saveConfig(UserConfigEntity().apply { key = "llm_api_key"; value = s.llmApiKey })
            gameDao.saveConfig(UserConfigEntity().apply { key = "tts_model_id"; value = s.ttsModelId })
            gameDao.saveConfig(UserConfigEntity().apply { key = "tts_api_url"; value = s.ttsApiUrl })
            gameDao.saveConfig(UserConfigEntity().apply { key = "tts_api_key"; value = s.ttsApiKey })
        }
        return true
    }

    // ========== LLM 测试 ==========

    fun testLLM() {
        val s = _config.value
        if (s.llmApiKey.isBlank()) {
            _config.value = s.copy(llmTestResult = TestResult.Error("请先填写 LLM API Key"))
            return
        }
        if (s.llmApiUrl.isBlank()) {
            _config.value = s.copy(llmTestResult = TestResult.Error("请先填写 LLM API 地址"))
            return
        }
        _config.value = s.copy(llmTestResult = TestResult.Testing)

        viewModelScope.launch {
            try {
                applyToApiConfig(s)
                val response = withContext(Dispatchers.IO) {
                    llmClient.chat("You are a helpful assistant.", "Reply with: Hello")
                }
                _config.value = _config.value.copy(llmTestResult = TestResult.Success(response.take(100)))
                apiConfig.setTestPassed(true)
            } catch (e: Exception) {
                e.printStackTrace()
                val errMsg = e.message ?: e.toString()
                val msg = formatError(errMsg)
                _config.value = _config.value.copy(llmTestResult = TestResult.Error(msg))
                apiConfig.setTestPassed(false)
            }
        }
    }

    // ========== TTS 测试 ==========

    fun testTTS() {
        val s = _config.value
        if (s.ttsApiKey.isBlank()) {
            _config.value = s.copy(ttsTestResult = TestResult.Error("请先填写 TTS API Key"))
            return
        }
        if (s.ttsApiUrl.isBlank()) {
            _config.value = s.copy(ttsTestResult = TestResult.Error("请先填写 TTS API 地址"))
            return
        }
        _config.value = s.copy(ttsTestResult = TestResult.Testing)

        viewModelScope.launch {
            try {
                applyToApiConfig(s)
                val ok = withContext(Dispatchers.IO) {
                    ttsClient.synthesize("测试", "default")
                }
                if (ok != null && ok.isNotEmpty()) {
                    _config.value = _config.value.copy(ttsTestResult = TestResult.Success("TTS 连接成功，音频 ${ok.size} 字节"))
                    apiConfig.setTtsTestPassed(true)
                } else {
                    _config.value = _config.value.copy(ttsTestResult = TestResult.Error("TTS 返回空数据"))
                    apiConfig.setTtsTestPassed(false)
                }
            } catch (e: Exception) {
                e.printStackTrace()
                _config.value = _config.value.copy(ttsTestResult = TestResult.Error("TTS 连接失败：${(e.message ?: e.toString()).take(80)}"))
                apiConfig.setTtsTestPassed(false)
            }
        }
    }

    private fun formatError(errMsg: String): String = when {
        errMsg.contains("401") -> "API Key 无效，请检查"
        errMsg.contains("403") -> "无权限或余额不足"
        errMsg.contains("429") -> "请求太频繁，稍后再试"
        errMsg.contains("timeout") || errMsg.contains("timed out") -> "连接超时，请检查网络"
        errMsg.contains("Failed to connect") || errMsg.contains("Unable to resolve") -> "网络连接失败"
        errMsg.contains("parse_error") -> "API 返回格式异常，请检查模型 ID"
        else -> "连接失败：${errMsg.take(80)}"
    }

    private fun applyToApiConfig(s: SettingsFormState) {
        apiConfig.llmModelId = s.llmModelId
        apiConfig.llmApiUrl = s.llmApiUrl
        apiConfig.llmApiKey = s.llmApiKey
        apiConfig.ttsModelId = s.ttsModelId
        apiConfig.ttsApiUrl = s.ttsApiUrl
        apiConfig.ttsApiKey = s.ttsApiKey
    }
}

sealed class TestResult {
    data object None : TestResult()
    data object Testing : TestResult()
    data class Success(val reply: String) : TestResult()
    data class Error(val message: String) : TestResult()
}

data class SettingsFormState(
    val llmModelId: String = "",
    val llmApiUrl: String = "",
    val llmApiKey: String = "",
    val ttsModelId: String = "",
    val ttsApiUrl: String = "",
    val ttsApiKey: String = "",
    val saved: Boolean = false,
    val llmTestResult: TestResult = TestResult.None,
    val ttsTestResult: TestResult = TestResult.None
)
