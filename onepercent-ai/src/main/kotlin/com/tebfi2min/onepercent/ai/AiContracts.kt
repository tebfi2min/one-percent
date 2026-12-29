package com.tebfi2min.onepercent.ai

import java.util.concurrent.ConcurrentHashMap

/**
 * Default configuration constants for the Gemini AI module.
 * Contains NO secrets or API keys.
 */
object AiDefaults {
    const val BASE_URL = "https://generativelanguage.googleapis.com/v1beta"
    const val DEFAULT_MODEL = "gemini-2.5-flash"

    val RECOMMENDED_MODELS: List<String> = listOf(
        "gemini-2.5-flash",
        "gemini-2.5-flash-lite",
        "gemini-2.0-flash"
    )

    const val CONNECT_TIMEOUT_SECONDS = 15L
    const val READ_TIMEOUT_SECONDS = 30L
    const val CALL_TIMEOUT_SECONDS = 45L
    const val MAX_RETRIES = 2
    const val INITIAL_RETRY_BACKOFF_MS = 500L

    const val WEEKLY_REVIEW_TTL_MS = 24L * 60L * 60L * 1000L
    const val RECOVERY_TTL_MS = 12L * 60L * 60L * 1000L
    const val HABIT_PLAN_TTL_MS = 6L * 60L * 60L * 1000L

    const val MIN_GRACE_PER_WEEK = 0
    const val MAX_GRACE_PER_WEEK = 3
}

/**
 * Abstraction for storing the user's Gemini API key, chosen model, enabled flag, and language.
 * On Android, use [com.tebfi2min.onepercent.ai.android.EncryptedAiSettingsStore].
 */
interface AiSettingsStore {
    fun getSettings(): AiSettings
    fun saveApiKey(apiKey: String)
    fun saveModel(model: String)
    fun setEnabled(enabled: Boolean)
    fun setLanguage(language: AiLanguage)
    fun clearApiKey()
}

/**
 * Abstraction over the Room `ai_insights` table for offline caching.
 */
interface AiInsightCache {
    suspend fun getLatest(kind: String, cacheKey: String): AiInsightRecord?
    suspend fun save(kind: String, cacheKey: String, contentJson: String, createdAtMs: Long)
    suspend fun clearAll()
}

/**
 * Simple in-memory [AiSettingsStore] for tests and previews.
 */
class InMemoryAiSettingsStore(
    initial: AiSettings = AiSettings()
) : AiSettingsStore {
    @Volatile
    private var state: AiSettings = initial

    override fun getSettings(): AiSettings = state

    override fun saveApiKey(apiKey: String) {
        state = state.copy(apiKey = apiKey.trim())
    }

    override fun saveModel(model: String) {
        val cleaned = model.trim()
        if (cleaned.isNotEmpty()) {
            state = state.copy(model = cleaned)
        }
    }

    override fun setEnabled(enabled: Boolean) {
        state = state.copy(enabled = enabled)
    }

    override fun setLanguage(language: AiLanguage) {
        state = state.copy(language = language)
    }

    override fun clearApiKey() {
        state = state.copy(apiKey = "")
    }
}

/**
 * Thread-safe in-memory [AiInsightCache] suitable for tests or before Room DAO wiring is complete.
 */
class InMemoryAiInsightCache : AiInsightCache {
    private val records = ConcurrentHashMap<String, AiInsightRecord>()
    private var nextId = 1L

    private fun compositeKey(kind: String, cacheKey: String): String = "$kind::$cacheKey"

    override suspend fun getLatest(kind: String, cacheKey: String): AiInsightRecord? {
        return records[compositeKey(kind, cacheKey)]
    }

    override suspend fun save(kind: String, cacheKey: String, contentJson: String, createdAtMs: Long) {
        records[compositeKey(kind, cacheKey)] = AiInsightRecord(
            id = nextId++,
            kind = kind,
            contentJson = contentJson,
            createdAt = createdAtMs
        )
    }

    override suspend fun clearAll() {
        records.clear()
    }
}
