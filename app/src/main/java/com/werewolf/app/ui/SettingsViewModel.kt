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
import kotlinx.coroutines.NonCancellable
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
            try {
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
                    llmVerifiedSignature = gameDao.getConfig("llm_test_signature") ?: "",
                    ttsVerifiedSignature = gameDao.getConfig("tts_test_signature") ?: "",
                    providerPreset = preset
                )
                val normalized = normalize(saved)
                _config.value = normalized.copy(isLoading = false)
                applyToApiConfig(normalized)
            } catch (e: Exception) {
                // 读取失败也要结束加载态，避免页面一直转圈；同时保留默认 isLoading=false 让用户能直接退出
                _config.value = _config.value.copy(isLoading = false)
            }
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
        val current = _config.value
        _config.value = invalidateChangedConfig(current, current.update())
    }

    private fun normalize(state: SettingsFormState): SettingsFormState = state.copy(
        llmModelId = state.llmModelId.ifBlank { ApiConfig.DEFAULT_LLM_MODEL_ID },
        llmApiUrl = state.llmApiUrl.ifBlank { ApiConfig.DEFAULT_LLM_API_URL },
        ttsModelId = state.ttsModelId.ifBlank { ApiConfig.DEFAULT_TTS_MODEL_ID },
        ttsApiUrl = state.ttsApiUrl.ifBlank { ApiConfig.DEFAULT_TTS_API_URL }
    )

    private fun invalidateChangedConfig(current: SettingsFormState, updated: SettingsFormState): SettingsFormState {
        val llmChanged = ApiConfig.configSignature(current.llmApiKey, current.llmModelId, current.llmApiUrl) !=
                ApiConfig.configSignature(updated.llmApiKey, updated.llmModelId, updated.llmApiUrl)
        val ttsChanged = ApiConfig.configSignature(current.ttsApiKey, current.ttsModelId, current.ttsApiUrl) !=
                ApiConfig.configSignature(updated.ttsApiKey, updated.ttsModelId, updated.ttsApiUrl)
        return updated.copy(
            llmTestPassed = if (llmChanged) false else updated.llmTestPassed,
            llmVerifiedSignature = if (llmChanged) "" else updated.llmVerifiedSignature,
            llmTestResult = if (llmChanged) TestResult.None else updated.llmTestResult,
            ttsTestPassed = if (ttsChanged) false else updated.ttsTestPassed,
            ttsVerifiedSignature = if (ttsChanged) "" else updated.ttsVerifiedSignature,
            ttsTestResult = if (ttsChanged) TestResult.None else updated.ttsTestResult
        )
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
        _config.value = invalidateChangedConfig(s, updated)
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

    /**
     * 保存配置到 Room：写库放入 NonCancellable，避免退出页面销毁 ViewModel 时写一半被取消
     */
    suspend fun save(): SaveResult {
        val s = normalize(_config.value)
        _config.value = s
        if (s.llmApiKey.isBlank()) return SaveResult.BlankKey

        val success = withContext(NonCancellable + Dispatchers.IO) {
            try {
                gameDao.saveConfig(UserConfigEntity().apply { key = "llm_api_key"; value = s.llmApiKey })
                gameDao.saveConfig(UserConfigEntity().apply { key = "llm_model_id"; value = s.llmModelId })
                gameDao.saveConfig(UserConfigEntity().apply { key = "llm_api_url"; value = s.llmApiUrl })
                gameDao.saveConfig(UserConfigEntity().apply { key = "tts_api_key"; value = s.ttsApiKey })
                gameDao.saveConfig(UserConfigEntity().apply { key = "tts_model_id"; value = s.ttsModelId })
                gameDao.saveConfig(UserConfigEntity().apply { key = "tts_api_url"; value = s.ttsApiUrl })
                gameDao.saveConfig(UserConfigEntity().apply { key = "provider_preset"; value = s.providerPreset })
                gameDao.saveConfig(UserConfigEntity().apply { key = "llm_test_passed"; value = if (s.llmTestPassed) "true" else "false" })
                gameDao.saveConfig(UserConfigEntity().apply { key = "tts_test_passed"; value = if (s.ttsTestPassed) "true" else "false" })
                gameDao.saveConfig(UserConfigEntity().apply { key = "llm_test_signature"; value = s.llmVerifiedSignature })
                gameDao.saveConfig(UserConfigEntity().apply { key = "tts_test_signature"; value = s.ttsVerifiedSignature })
                true
            } catch (e: Exception) {
                false
            }
        }
        if (!success) return SaveResult.IoError

        applyToApiConfig(s)
        return SaveResult.Success
    }

    /** 重置 LLM 配置为默认值 */
    fun resetLlmDefaults() {
        updateField {
            copy(
                llmModelId = ApiConfig.DEFAULT_LLM_MODEL_ID,
                llmApiUrl = ApiConfig.DEFAULT_LLM_API_URL,
                providerPreset = "custom"
            )
        }
    }

    /** 重置 TTS 配置为默认值 */
    fun resetTtsDefaults() {
        updateField {
            copy(
                ttsModelId = ApiConfig.DEFAULT_TTS_MODEL_ID,
                ttsApiUrl = ApiConfig.DEFAULT_TTS_API_URL
            )
        }
    }

    // ========== LLM 测试 ==========

    fun testLLM() {
        val s = normalize(_config.value)
        _config.value = s
        if (s.llmApiKey.isBlank()) {
            _config.value = s.copy(llmTestResult = TestResult.Error("请先填写 LLM API Key"))
            return
        }
        val signature = ApiConfig.configSignature(s.llmApiKey, s.llmModelId, s.llmApiUrl)
        _config.value = s.copy(llmTestResult = TestResult.Testing)
        applyToApiConfig(s)

        viewModelScope.launch(errorHandler) {
            try {
                val response = withContext(Dispatchers.IO) {
                    llmClient.chat("You are a helpful assistant.", "Reply with exactly: Hello")
                }
                val current = _config.value
                if (ApiConfig.configSignature(current.llmApiKey, current.llmModelId, current.llmApiUrl) != signature) return@launch
                _config.value = current.copy(
                    llmTestResult = TestResult.Success(response.take(200)),
                    llmTestPassed = true,
                    llmVerifiedSignature = signature
                )
                apiConfig.setTestPassed(true)
                apiConfig.setLlmVerifiedSignature(signature)
                saveTestStatus("llm_test", true, signature)
            } catch (e: Exception) {
                val current = _config.value
                if (ApiConfig.configSignature(current.llmApiKey, current.llmModelId, current.llmApiUrl) != signature) return@launch
                val raw = e.message ?: "未知错误"
                val msg = "连接失败：${raw.take(150)}"
                _config.value = current.copy(llmTestResult = TestResult.Error(msg), llmTestPassed = false, llmVerifiedSignature = "")
                apiConfig.setTestPassed(false)
                saveTestStatus("llm_test", false, "")
            }
        }
    }

    // ========== TTS 测试 ==========

    fun testTTS() {
        val s = normalize(_config.value)
        _config.value = s
        if (s.ttsApiKey.isBlank()) {
            _config.value = s.copy(ttsTestResult = TestResult.Error("请先填写 TTS API Key"))
            return
        }
        val signature = ApiConfig.configSignature(s.ttsApiKey, s.ttsModelId, s.ttsApiUrl)
        _config.value = s.copy(ttsTestResult = TestResult.Testing)
        applyToApiConfig(s)

        viewModelScope.launch(errorHandler) {
            try {
                val result = withContext(Dispatchers.IO) {
                    ttsClient.synthesize("测试", "mimo_default")
                }
                val current = _config.value
                if (ApiConfig.configSignature(current.ttsApiKey, current.ttsModelId, current.ttsApiUrl) != signature) return@launch
                if (looksLikeAudio(result)) {
                    _config.value = current.copy(
                        ttsTestResult = TestResult.Success("TTS 连接成功，音频 ${result!!.size} 字节"),
                        ttsTestPassed = true,
                        ttsVerifiedSignature = signature
                    )
                    apiConfig.setTtsTestPassed(true)
                    apiConfig.setTtsVerifiedSignature(signature)
                    saveTestStatus("tts_test", true, signature)
                } else {
                    _config.value = current.copy(ttsTestResult = TestResult.Error("TTS 未返回可识别音频"), ttsTestPassed = false, ttsVerifiedSignature = "")
                    apiConfig.setTtsTestPassed(false)
                    saveTestStatus("tts_test", false, "")
                }
            } catch (e: Exception) {
                val current = _config.value
                if (ApiConfig.configSignature(current.ttsApiKey, current.ttsModelId, current.ttsApiUrl) != signature) return@launch
                val raw = e.message ?: "未知错误"
                _config.value = current.copy(ttsTestResult = TestResult.Error(raw.take(150)), ttsTestPassed = false, ttsVerifiedSignature = "")
                apiConfig.setTtsTestPassed(false)
                saveTestStatus("tts_test", false, "")
            }
        }
    }

    private fun looksLikeAudio(data: ByteArray?): Boolean {
        if (data == null || data.size < 12) return false
        val header = String(data, 0, 4, Charsets.US_ASCII)
        val format = String(data, 4, 4, Charsets.US_ASCII)
        return header == "RIFF" || header == "OggS" || header == "fLaC" || header == "ID3" ||
                format == "ftyp" || (data[0].toInt() and 0xFF == 0xFF && data[1].toInt() and 0xE0 == 0xE0)
    }

    /** 持久化测试状态到 Room */
    private fun saveTestStatus(prefix: String, passed: Boolean, signature: String) {
        viewModelScope.launch(Dispatchers.IO) {
            gameDao.saveConfig(UserConfigEntity().apply {
                key = "${prefix}_passed"
                value = if (passed) "true" else "false"
            })
            gameDao.saveConfig(UserConfigEntity().apply {
                key = "${prefix}_signature"
                value = signature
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
        apiConfig.setLlmVerifiedSignature(s.llmVerifiedSignature)
        apiConfig.setTtsVerifiedSignature(s.ttsVerifiedSignature)
    }
}

enum class SaveResult {
    Success,
    BlankKey,
    IoError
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
    val llmVerifiedSignature: String = "",
    val ttsVerifiedSignature: String = "",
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
    val ttsTestResult: TestResult = TestResult.None,
    /** 初次从 Room 读取配置中，完成前不展示可编辑表单 */
    val isLoading: Boolean = true
)
