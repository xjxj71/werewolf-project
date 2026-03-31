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
            val llmKey = gameDao.getConfig("llm_api_key")
            if (llmKey != null) config.setLlmApiKey(llmKey)
            val llmModel = gameDao.getConfig("llm_model_id")
            if (llmModel != null) config.setLlmModelId(llmModel)
            val llmUrl = gameDao.getConfig("llm_api_url")
            if (llmUrl != null) config.setLlmApiUrl(llmUrl)
            val ttsKey = gameDao.getConfig("tts_api_key")
            if (ttsKey != null) config.setTtsApiKey(ttsKey)
            val ttsModel = gameDao.getConfig("tts_model_id")
            if (ttsModel != null) config.setTtsModelId(ttsModel)
            val ttsUrl = gameDao.getConfig("tts_api_url")
            if (ttsUrl != null) config.setTtsApiUrl(ttsUrl)
            val llmTestPassed = gameDao.getConfig("llm_test_passed")
            config.setTestPassed(llmTestPassed == "true")
            val ttsTestPassed = gameDao.getConfig("tts_test_passed")
            config.setTtsTestPassed(ttsTestPassed == "true")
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
