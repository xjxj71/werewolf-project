package com.werewolf.app.ui

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.werewolf.ai.ApiConfig
import com.werewolf.ai.LLMClient
import com.werewolf.ai.ModelListClient
import com.werewolf.ai.TTSClient
import com.werewolf.data.db.GameDao
import com.werewolf.data.entity.UserConfigEntity
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineExceptionHandler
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
    private val modelListClient: ModelListClient,
    private val gameDao: GameDao
) : ViewModel() {

    private val _config = MutableStateFlow(SettingsFormState())
    val config: StateFlow<SettingsFormState> = _config

    /** 兜底异常处理器，防止未捕获异常导致闪退 */
    private val errorHandler = CoroutineExceptionHandler { _, throwable ->
        val msg = throwable.message ?: "未知错误"
        _config.value = _config.value.copy(
            llmTestResult = TestResult.Error("异常: ${msg.take(80)}")
        )
    }

    init { loadFromRoom() }

    private fun loadFromRoom() {
        viewModelScope.launch(Dispatchers.IO) {
            val llmTestPassed = gameDao.getConfig("llm_test_passed") == "true"
            val ttsTestPassed = gameDao.getConfig("tts_test_passed") == "true"
            val llmUrl = gameDao.getConfig("llm_api_url") ?: ApiConfig.DEFAULT_LLM_API_URL
            val ttsUrl = gameDao.getConfig("tts_api_url") ?: ApiConfig.DEFAULT_TTS_API_URL
            val preset = gameDao.getConfig("provider_preset") ?: inferPreset(llmUrl, ttsUrl)
            val saved = SettingsFormState(
                llmApiKey = gameDao.getConfig("llm_api_key") ?: "",
                llmModelId = gameDao.getConfig("llm_model_id") ?: ApiConfig.DEFAULT_LLM_MODEL_ID,
                llmApiUrl = llmUrl,
                ttsApiKey = gameDao.getConfig("tts_api_key") ?: "",
                ttsModelId = gameDao.getConfig("tts_model_id") ?: ApiConfig.DEFAULT_TTS_MODEL_ID,
                ttsApiUrl = ttsUrl,
                llmTestPassed = llmTestPassed,
                ttsTestPassed = ttsTestPassed,
                providerPreset = preset
            )
            _config.value = saved
            applyToApiConfig(saved)
        }
    }

    private fun inferPreset(llmUrl: String, ttsUrl: String): String {
        val all = "$llmUrl $ttsUrl"
        return when {
            all.contains("maas.aliyuncs.com") -> "alibaba"
            all.contains("token-plan-cn.xiaomimimo.com") -> "mimo"
            else -> "custom"
        }
    }

    fun updateField(update: SettingsFormState.() -> SettingsFormState) {
        _config.value = _config.value.update()
    }

    /**
     * 选择服务商模板：
     *  - alibaba：阿里云 tokenplan（LLM + qwen-audio TTS）
     *  - mimo：小米 tokenplan（LLM + mimo TTS，同一接口地址）
     *  - custom：自定义第三方提供商（保留当前填写内容）
     */
    fun selectProvider(preset: String) {
        val s = _config.value
        val updated = when (preset) {
            "alibaba" -> s.copy(
                providerPreset = "alibaba",
                llmApiUrl = ApiConfig.ALIBABA_TOKEN_PLAN_LLM_URL,
                llmModelId = if (s.llmModelId.isBlank() || !s.llmModelId.startsWith("qwen")) "qwen4-max" else s.llmModelId,
                ttsApiUrl = ApiConfig.DEFAULT_TTS_QWEN_API_URL,
                ttsModelId = if (s.ttsModelId.isBlank() || !s.ttsModelId.startsWith("qwen-audio")) ApiConfig.DEFAULT_TTS_QWEN_MODEL_ID else s.ttsModelId,
                llmModelOptions = emptyList(), llmModelsHint = null,
                ttsModelOptions = emptyList(), ttsModelsHint = null
            )
            "mimo" -> s.copy(
                providerPreset = "mimo",
                llmApiUrl = ApiConfig.DEFAULT_MIMO_TOKEN_PLAN_API_URL,
                llmModelId = if (s.llmModelId.isBlank() || !s.llmModelId.startsWith("mimo")) "mimo-v2.6-flash" else s.llmModelId,
                ttsApiUrl = ApiConfig.DEFAULT_MIMO_TOKEN_PLAN_API_URL,
                ttsModelId = if (s.ttsModelId.isBlank() || !s.ttsModelId.startsWith("mimo")) "mimo-v2.5-tts" else s.ttsModelId,
                llmModelOptions = emptyList(), llmModelsHint = null,
                ttsModelOptions = emptyList(), ttsModelsHint = null
            )
            else -> s.copy(providerPreset = "custom")
        }
        _config.value = updated
        // 已填 Key 时顺便拉一次模型列表，方便直接选择
        if (updated.llmApiKey.isNotBlank()) fetchLlmModels()
        if (updated.ttsApiKey.isNotBlank()) fetchTtsModels()
    }

    // ========== 模型列表自动获取 ==========

    fun fetchLlmModels() {
        val s = _config.value
        if (s.llmApiKey.isBlank()) {
            _config.value = s.copy(llmModelsHint = "请先填写 API Key")
            return
        }
        _config.value = s.copy(llmModelsLoading = true, llmModelsHint = null)
        viewModelScope.launch(errorHandler) {
            try {
                val models = withContext(Dispatchers.IO) {
                    modelListClient.fetchModels(_config.value.llmApiUrl, _config.value.llmApiKey)
                }
                _config.value = _config.value.copy(
                    llmModelOptions = models,
                    llmModelsLoading = false,
                    llmModelsHint = "已获取 ${models.size} 个模型，点击「选择模型」挑选（也可直接手动填写）"
                )
            } catch (e: Exception) {
                _config.value = _config.value.copy(
                    llmModelOptions = emptyList(),
                    llmModelsLoading = false,
                    llmModelsHint = "获取失败，请手动填写 Model ID：${e.message?.take(80)}"
                )
            }
        }
    }

    fun fetchTtsModels() {
        val s = _config.value
        if (s.ttsApiKey.isBlank()) {
            _config.value = s.copy(ttsModelsHint = "请先填写 TTS API Key")
            return
        }
        _config.value = s.copy(ttsModelsLoading = true, ttsModelsHint = null)
        viewModelScope.launch(errorHandler) {
            try {
                val models = withContext(Dispatchers.IO) {
                    modelListClient.fetchModels(_config.value.ttsApiUrl, _config.value.ttsApiKey)
                }
                _config.value = _config.value.copy(
                    ttsModelOptions = models,
                    ttsModelsLoading = false,
                    ttsModelsHint = "已获取 ${models.size} 个模型，点击「选择模型」挑选（也可直接手动填写）"
                )
            } catch (e: Exception) {
                _config.value = _config.value.copy(
                    ttsModelOptions = emptyList(),
                    ttsModelsLoading = false,
                    ttsModelsHint = "获取失败，请手动填写 TTS Model ID：${e.message?.take(80)}"
                )
            }
        }
    }

    fun save(): Boolean {
        val s = _config.value
        if (s.llmApiKey.isBlank()) return false
        applyToApiConfig(s)
        viewModelScope.launch(Dispatchers.IO) {
            gameDao.saveConfig(UserConfigEntity().apply { key = "llm_api_key"; value = s.llmApiKey })
            gameDao.saveConfig(UserConfigEntity().apply { key = "llm_model_id"; value = s.llmModelId })
            gameDao.saveConfig(UserConfigEntity().apply { key = "llm_api_url"; value = s.llmApiUrl })
            gameDao.saveConfig(UserConfigEntity().apply { key = "tts_api_key"; value = s.ttsApiKey })
            gameDao.saveConfig(UserConfigEntity().apply { key = "tts_model_id"; value = s.ttsModelId })
            gameDao.saveConfig(UserConfigEntity().apply { key = "tts_api_url"; value = s.ttsApiUrl })
            gameDao.saveConfig(UserConfigEntity().apply { key = "provider_preset"; value = s.providerPreset })
            gameDao.saveConfig(UserConfigEntity().apply { key = "llm_test_passed"; value = if (s.llmTestPassed) "true" else "false" })
            gameDao.saveConfig(UserConfigEntity().apply { key = "tts_test_passed"; value = if (s.ttsTestPassed) "true" else "false" })
        }
        return true
    }

    /** 重置 LLM 配置为默认值 */
    fun resetLlmDefaults() {
        _config.value = _config.value.copy(
            llmModelId = ApiConfig.DEFAULT_LLM_MODEL_ID,
            llmApiUrl = ApiConfig.DEFAULT_LLM_API_URL,
            providerPreset = "custom"
        )
    }

    /** 重置 TTS 配置为默认值 */
    fun resetTtsDefaults() {
        _config.value = _config.value.copy(
            ttsModelId = ApiConfig.DEFAULT_TTS_MODEL_ID,
            ttsApiUrl = ApiConfig.DEFAULT_TTS_API_URL
        )
    }

    // ========== LLM 测试 ==========

    fun testLLM() {
        val s = _config.value
        if (s.llmApiKey.isBlank()) {
            _config.value = s.copy(llmTestResult = TestResult.Error("请先填写 LLM API Key"))
            return
        }
        _config.value = s.copy(llmTestResult = TestResult.Testing)
        applyToApiConfig(s)

        viewModelScope.launch(errorHandler) {
            try {
                val response = withContext(Dispatchers.IO) {
                    llmClient.chat("You are a helpful assistant.", "Reply with exactly: Hello")
                }
                _config.value = _config.value.copy(llmTestResult = TestResult.Success(response.take(200)), llmTestPassed = true)
                apiConfig.setTestPassed(true)
                saveTestStatus("llm_test_passed", true)
            } catch (e: Exception) {
                val raw = e.message ?: "未知错误"
                val msg = "连接失败：${raw.take(150)}"
                _config.value = _config.value.copy(llmTestResult = TestResult.Error(msg), llmTestPassed = false)
                apiConfig.setTestPassed(false)
                saveTestStatus("llm_test_passed", false)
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
        _config.value = s.copy(ttsTestResult = TestResult.Testing)
        applyToApiConfig(s)

        viewModelScope.launch(errorHandler) {
            try {
                val result = withContext(Dispatchers.IO) {
                    ttsClient.synthesize("测试", "mimo_default")
                }
                if (result != null && result.isNotEmpty()) {
                    _config.value = _config.value.copy(ttsTestResult = TestResult.Success("TTS 连接成功，音频 ${result.size} 字节"), ttsTestPassed = true)
                    apiConfig.setTtsTestPassed(true)
                    saveTestStatus("tts_test_passed", true)
                } else {
                    _config.value = _config.value.copy(ttsTestResult = TestResult.Error("TTS 返回空数据"), ttsTestPassed = false)
                    apiConfig.setTtsTestPassed(false)
                    saveTestStatus("tts_test_passed", false)
                }
            } catch (e: Exception) {
                val raw = e.message ?: "未知错误"
                _config.value = _config.value.copy(ttsTestResult = TestResult.Error(raw.take(150)), ttsTestPassed = false)
                apiConfig.setTtsTestPassed(false)
                saveTestStatus("tts_test_passed", false)
            }
        }
    }

    /** 持久化测试状态到 Room */
    private fun saveTestStatus(key: String, passed: Boolean) {
        viewModelScope.launch(Dispatchers.IO) {
            gameDao.saveConfig(UserConfigEntity().apply {
                this.key = key
                this.value = if (passed) "true" else "false"
            })
        }
    }

    private fun applyToApiConfig(s: SettingsFormState) {
        apiConfig.setLlmApiKey(s.llmApiKey)
        apiConfig.setLlmModelId(s.llmModelId.ifBlank { ApiConfig.DEFAULT_LLM_MODEL_ID })
        apiConfig.setLlmApiUrl(s.llmApiUrl.ifBlank { ApiConfig.DEFAULT_LLM_API_URL })
        apiConfig.setTtsApiKey(s.ttsApiKey)
        apiConfig.setTtsModelId(s.ttsModelId.ifBlank { ApiConfig.DEFAULT_TTS_MODEL_ID })
        apiConfig.setTtsApiUrl(s.ttsApiUrl.ifBlank { ApiConfig.DEFAULT_TTS_API_URL })
        apiConfig.setTestPassed(s.llmTestPassed)
        apiConfig.setTtsTestPassed(s.ttsTestPassed)
    }
}

sealed class TestResult {
    data object None : TestResult()
    data object Testing : TestResult()
    data class Success(val reply: String) : TestResult()
    data class Error(val message: String) : TestResult()
}

data class SettingsFormState(
    val llmApiKey: String = "",
    val llmModelId: String = ApiConfig.DEFAULT_LLM_MODEL_ID,
    val llmApiUrl: String = ApiConfig.DEFAULT_LLM_API_URL,
    val ttsApiKey: String = "",
    val ttsModelId: String = ApiConfig.DEFAULT_TTS_MODEL_ID,
    val ttsApiUrl: String = ApiConfig.DEFAULT_TTS_API_URL,
    val llmTestPassed: Boolean = false,
    val ttsTestPassed: Boolean = false,
    /** 服务商模板：alibaba / mimo / custom */
    val providerPreset: String = "custom",
    /** 自动获取到的可选模型 ID 列表 */
    val llmModelOptions: List<String> = emptyList(),
    val llmModelsLoading: Boolean = false,
    val llmModelsHint: String? = null,
    val ttsModelOptions: List<String> = emptyList(),
    val ttsModelsLoading: Boolean = false,
    val ttsModelsHint: String? = null,
    val llmTestResult: TestResult = TestResult.None,
    val ttsTestResult: TestResult = TestResult.None
)
