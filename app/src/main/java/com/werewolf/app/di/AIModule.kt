package com.werewolf.app.di

import android.content.Context
import com.werewolf.ai.*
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
    fun provideApiConfig(): ApiConfig {
        return ApiConfig()
    }

    @Provides
    @Singleton
    fun provideLLMClient(apiConfig: ApiConfig): LLMClient = LLMClient(apiConfig)

    @Provides
    @Singleton
    fun provideTTSClient(apiConfig: ApiConfig): TTSClient = TTSClient(apiConfig)

    @Provides
    @Singleton
    fun provideModelListClient(): ModelListClient = ModelListClient()

    @Provides
    @Singleton
    fun providePromptBuilder(@ApplicationContext context: Context): PromptBuilder {
        val pb = PromptBuilder()
        val templateNames = listOf(
            "speech_generation", "night_wolf", "night_seer",
            "night_witch", "night_guard", "night_hunter", "night_police_badge", "police_election"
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
