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
                gameDao.getConfig("llm_model_id")?.let { apiConfig.setLlmModelId(it) }
                gameDao.getConfig("llm_api_url")?.let { apiConfig.setLlmApiUrl(it) }
                gameDao.getConfig("tts_api_key")?.let { apiConfig.setTtsApiKey(it) }
                gameDao.getConfig("tts_model_id")?.let { apiConfig.setTtsModelId(it) }
                gameDao.getConfig("tts_api_url")?.let { apiConfig.setTtsApiUrl(it) }
                apiConfig.setTestPassed(gameDao.getConfig("llm_test_passed") == "true")
                apiConfig.setTtsTestPassed(gameDao.getConfig("tts_test_passed") == "true")
                // 清理旧版本遗留的空战绩记录（观战模式重复结算产生，无玩家/日志数据）
                try { gameDao.deleteEmptyFinishedGames() } catch (_: Exception) {}
            } catch (e: Exception) {
                Log.e("WerewolfApp", "启动时加载 API 配置失败: ${e.message}", e)
            }
        }
    }
}
