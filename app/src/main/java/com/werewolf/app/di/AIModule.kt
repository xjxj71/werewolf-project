package com.werewolf.app.di

import com.werewolf.ai.*
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

@Module
@InstallIn(SingletonComponent::class)
object AIModule {

    @Provides
    @Singleton
    fun provideApiConfig(): ApiConfig = ApiConfig()

    @Provides
    @Singleton
    fun provideLLMClient(apiConfig: ApiConfig): LLMClient = LLMClient(apiConfig)

    @Provides
    @Singleton
    fun provideTTSClient(apiConfig: ApiConfig): TTSClient = TTSClient(apiConfig)

    @Provides
    @Singleton
    fun providePromptBuilder(): PromptBuilder = PromptBuilder()

    @Provides
    @Singleton
    fun provideAIDecisionEngine(
        llmClient: LLMClient,
        promptBuilder: PromptBuilder
    ): AIDecisionEngine = AIDecisionEngine(llmClient, promptBuilder)
}
