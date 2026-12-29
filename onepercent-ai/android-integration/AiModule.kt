package com.tebfi2min.onepercent.ai.android

import android.content.Context
import com.tebfi2min.onepercent.ai.AiInsightCache
import com.tebfi2min.onepercent.ai.AiSettingsStore
import com.tebfi2min.onepercent.ai.GeminiApiClient
import com.tebfi2min.onepercent.ai.HabitAiService
import dagger.Module
import dagger.Provides
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import javax.inject.Singleton

/**
 * Drop-in Hilt DI module for the `app` module (matches the team's Hilt decision).
 *
 * Expects the Room module (أحمد Antigravity 2) to bind an [AiInsightCache] implementation
 * backed by the `ai_insights` DAO. If you want to test before wiring Room, temporarily
 * provide `InMemoryAiInsightCache()`.
 */
@Module
@InstallIn(SingletonComponent::class)
object AiModule {

    @Provides
    @Singleton
    fun provideAiSettingsStore(
        @ApplicationContext context: Context
    ): AiSettingsStore = EncryptedAiSettingsStore(context)

    @Provides
    @Singleton
    fun provideGeminiApiClient(): GeminiApiClient = GeminiApiClient()

    @Provides
    @Singleton
    fun provideHabitAiService(
        settingsStore: AiSettingsStore,
        apiClient: GeminiApiClient,
        cache: AiInsightCache
    ): HabitAiService = HabitAiService(
        settingsStore = settingsStore,
        apiClient = apiClient,
        cache = cache
    )
}
