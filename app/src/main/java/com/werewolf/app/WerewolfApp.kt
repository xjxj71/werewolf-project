package com.werewolf.app

import android.app.Application
import android.util.Log
import com.werewolf.ai.ApiConfig
import com.werewolf.data.db.GameDao
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class WerewolfApp : Application() {

    @Inject lateinit var apiConfig: ApiConfig
    @Inject lateinit var gameDao: GameDao

    override fun onCreate() {
        super.onCreate()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                gameDao.getConfig("llm_api_key")?.let { apiConfig.setLlmApiKey(it) }
                apiConfig.setLlmModelId(gameDao.getConfig("llm_model_id") ?: ApiConfig.DEFAULT_LLM_MODEL_ID)
                apiConfig.setLlmApiUrl(gameDao.getConfig("llm_api_url") ?: ApiConfig.DEFAULT_LLM_API_URL)
                gameDao.getConfig("tts_api_key")?.let { apiConfig.setTtsApiKey(it) }
                apiConfig.setTtsModelId(gameDao.getConfig("tts_model_id") ?: ApiConfig.DEFAULT_TTS_MODEL_ID)
                apiConfig.setTtsApiUrl(gameDao.getConfig("tts_api_url") ?: ApiConfig.DEFAULT_TTS_API_URL)
                apiConfig.setTestPassed(gameDao.getConfig("llm_test_passed") == "true")
                apiConfig.setTtsTestPassed(gameDao.getConfig("tts_test_passed") == "true")
                apiConfig.setLlmVerifiedSignature(gameDao.getConfig("llm_test_signature") ?: "")
                apiConfig.setTtsVerifiedSignature(gameDao.getConfig("tts_test_signature") ?: "")
                // 清理旧版本遗留的空战绩记录（观战模式重复结算产生，无玩家/日志数据）
                try { gameDao.deleteEmptyFinishedGames() } catch (_: Exception) {}
            } catch (e: Exception) {
                Log.e("WerewolfApp", "启动时加载 API 配置失败: ${e.message}", e)
            }
        }
    }
}
