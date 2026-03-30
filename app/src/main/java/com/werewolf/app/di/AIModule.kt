package com.werewolf.app.di

import android.content.Context
import com.werewolf.ai.*
import com.werewolf.data.db.GameDao
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AIModule {

    @Provides
    @Singleton
    fun provideApiConfig(gameDao: GameDao): ApiConfig {
        val config = ApiConfig()
        // 从 Room 加载已保存的配置和测试状态
        try {
            config.llmApiKey = gameDao.getConfig("llm_api_key") ?: ""
            config.llmModelId = gameDao.getConfig("llm_model_id") ?: ApiConfig.DEFAULT_LLM_MODEL_ID
            config.llmApiUrl = gameDao.getConfig("llm_api_url") ?: ApiConfig.DEFAULT_LLM_API_URL
            config.ttsApiKey = gameDao.getConfig("tts_api_key") ?: ""
            config.ttsModelId = gameDao.getConfig("tts_model_id") ?: ApiConfig.DEFAULT_TTS_MODEL_ID
            config.ttsApiUrl = gameDao.getConfig("tts_api_url") ?: ApiConfig.DEFAULT_TTS_API_URL
            config.testPassed = gameDao.getConfig("llm_test_passed") == "true"
            config.ttsTestPassed = gameDao.getConfig("tts_test_passed") == "true"
        } catch (_: Exception) {
            // 数据库还没建好时用默认值
        }
        return config
    }

    @Provides
    @Singleton
    fun provideLLMClient(apiConfig: ApiConfig): LLMClient = LLMClient(apiConfig)

    @Provides
    @Singleton
    fun provideTTSClient(apiConfig: ApiConfig): TTSClient = TTSClient(apiConfig)

    @Provides
    @Singleton
    fun providePromptBuilder(@ApplicationContext context: Context): PromptBuilder {
        val pb = PromptBuilder()
        val templateNames = listOf(
            "speech_generation", "night_wolf", "night_seer",
            "night_witch", "night_guard", "police_election"
        )
        for (name in templateNames) {
            try {
                val stream = context.assets.open("prompts/$name.md")
                pb.loadFromStream(name, stream)
            } catch (_: Exception) {
                // 模板不存在时 PromptBuilder 内置默认值
            }
        }
        return pb
    }

    @Provides
    @Singleton
    fun provideAIDecisionEngine(
        llmClient: LLMClient,
        promptBuilder: PromptBuilder
    ): AIDecisionEngine = AIDecisionEngine(llmClient, promptBuilder)
}
