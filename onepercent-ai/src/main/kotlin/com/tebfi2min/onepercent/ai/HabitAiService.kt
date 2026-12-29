package com.tebfi2min.onepercent.ai

import kotlinx.serialization.KSerializer
import kotlinx.serialization.json.Json
import java.security.MessageDigest

/**
 * High-level facade for all Gemini AI features in "1 Percent Better" (انضباط).
 *
 * Flow:
 * 1. Check offline cache (`ai_insights`) when allowed and within TTL.
 * 2. If AI is disabled or no API key is saved, return [OfflineRuleBasedCoach] immediately.
 * 3. Call [GeminiApiClient], parse/validate structured JSON via [GeminiResponseParser].
 * 4. Cache valid Gemini results offline; on any failure fall back gracefully to [OfflineRuleBasedCoach].
 */
class HabitAiService(
    private val settingsStore: AiSettingsStore,
    private val apiClient: GeminiApiClient = GeminiApiClient(),
    private val cache: AiInsightCache? = null,
    private val clockMs: () -> Long = System::currentTimeMillis
) {
    private val json: Json = GeminiResponseParser.json

    suspend fun testConnection(): TestConnectionResult {
        val settings = settingsStore.getSettings()
        return apiClient.testConnection(
            apiKey = settings.apiKey,
            model = settings.model,
            language = settings.language
        )
    }

    suspend fun generateHabit(
        goal: String,
        preferredTime: String? = null,
        existingHabits: List<String> = emptyList(),
        forceRefresh: Boolean = false
    ): AiResult<GeneratedHabitPlan> {
        val settings = settingsStore.getSettings()
        val language = settings.language
        val cacheKey = hashKey("gen|${language.code}|${goal.trim().lowercase()}|${preferredTime.orEmpty()}|${existingHabits.sorted().joinToString(",")}")

        return executeWithCacheAndFallback(
            settings = settings,
            kind = AiInsightKind.HABIT_PLAN,
            cacheKey = cacheKey,
            ttlMs = AiDefaults.HABIT_PLAN_TTL_MS,
            forceRefresh = forceRefresh,
            serializer = GeneratedHabitPlan.serializer(),
            requestBody = {
                GeminiPromptBuilder.buildHabitGeneratorRequest(
                    goal = goal,
                    preferredTime = preferredTime,
                    existingHabits = existingHabits,
                    language = language
                )
            },
            parser = { raw -> GeminiResponseParser.parseHabitPlan(raw) },
            fallback = { OfflineRuleBasedCoach.generateHabitPlan(goal, preferredTime, language) }
        )
    }

    suspend fun shrinkHabit(
        habit: HabitSnapshot,
        completionRatePercent: Int,
        blockerNote: String? = null,
        forceRefresh: Boolean = false
    ): AiResult<HabitShrinkSuggestion> {
        val settings = settingsStore.getSettings()
        val language = settings.language
        val clampedRate = completionRatePercent.coerceIn(0, 100)
        val cacheKey = hashKey("shrink|${language.code}|${habit.id}|${habit.name}|$clampedRate|${blockerNote.orEmpty().trim()}")

        return executeWithCacheAndFallback(
            settings = settings,
            kind = AiInsightKind.HABIT_PLAN,
            cacheKey = cacheKey,
            ttlMs = AiDefaults.HABIT_PLAN_TTL_MS,
            forceRefresh = forceRefresh,
            serializer = HabitShrinkSuggestion.serializer(),
            requestBody = {
                GeminiPromptBuilder.buildShrinkHabitRequest(
                    habit = habit,
                    completionRatePercent = clampedRate,
                    blockerNote = blockerNote,
                    language = language
                )
            },
            parser = { raw -> GeminiResponseParser.parseShrinkSuggestion(raw) },
            fallback = { OfflineRuleBasedCoach.shrinkHabit(habit, clampedRate, language) }
        )
    }

    suspend fun generateWeeklyReview(
        stats: WeeklyStatsSnapshot,
        forceRefresh: Boolean = false
    ): AiResult<WeeklyReviewResult> {
        val settings = settingsStore.getSettings()
        val language = settings.language
        val cacheKey = hashKey(
            "weekly|${language.code}|${stats.weekStartDate}|${stats.weekEndDate}|" +
                "${stats.fullCount}:${stats.minimumCount}:${stats.graceCount}:${stats.missedCount}|${stats.habits.size}"
        )

        return executeWithCacheAndFallback(
            settings = settings,
            kind = AiInsightKind.WEEKLY_REVIEW,
            cacheKey = cacheKey,
            ttlMs = AiDefaults.WEEKLY_REVIEW_TTL_MS,
            forceRefresh = forceRefresh,
            serializer = WeeklyReviewResult.serializer(),
            requestBody = {
                GeminiPromptBuilder.buildWeeklyReviewRequest(
                    stats = stats,
                    language = language
                )
            },
            parser = { raw -> GeminiResponseParser.parseWeeklyReview(raw, stats) },
            fallback = { OfflineRuleBasedCoach.generateWeeklyReview(stats, language) }
        )
    }

    suspend fun generateRecoveryPlan(
        habit: HabitSnapshot,
        missedDays: Int,
        energyLevel: String,
        lastNote: String? = null,
        forceRefresh: Boolean = false
    ): AiResult<RecoveryPlan> {
        val settings = settingsStore.getSettings()
        val language = settings.language
        val normalizedMissed = missedDays.coerceAtLeast(0)
        val normalizedEnergy = energyLevel.lowercase().trim().ifEmpty { "medium" }
        val cacheKey = hashKey("recovery|${language.code}|${habit.id}|$normalizedMissed|$normalizedEnergy|${lastNote.orEmpty().trim()}")

        return executeWithCacheAndFallback(
            settings = settings,
            kind = AiInsightKind.RECOVERY,
            cacheKey = cacheKey,
            ttlMs = AiDefaults.RECOVERY_TTL_MS,
            forceRefresh = forceRefresh,
            serializer = RecoveryPlan.serializer(),
            requestBody = {
                GeminiPromptBuilder.buildRecoveryRequest(
                    habit = habit,
                    missedDays = normalizedMissed,
                    energyLevel = normalizedEnergy,
                    lastNote = lastNote,
                    language = language
                )
            },
            parser = { raw -> GeminiResponseParser.parseRecoveryPlan(raw) },
            fallback = {
                OfflineRuleBasedCoach.generateRecoveryPlan(
                    habit = habit,
                    missedDays = normalizedMissed,
                    energyLevel = normalizedEnergy,
                    language = language
                )
            }
        )
    }

    private suspend fun <T> executeWithCacheAndFallback(
        settings: AiSettings,
        kind: String,
        cacheKey: String,
        ttlMs: Long,
        forceRefresh: Boolean,
        serializer: KSerializer<T>,
        requestBody: () -> kotlinx.serialization.json.JsonObject,
        parser: (String) -> Result<T>,
        fallback: () -> T
    ): AiResult<T> {
        val now = clockMs()

        if (!forceRefresh && cache != null) {
            val cached = cache.getLatest(kind, cacheKey)
            if (cached != null && now - cached.createdAt <= ttlMs) {
                runCatching { json.decodeFromString(serializer, cached.contentJson) }
                    .getOrNull()
                    ?.let { decoded ->
                        return AiResult(
                            data = decoded,
                            source = AiSource.CACHE,
                            cachedAtMs = cached.createdAt
                        )
                    }
            }
        }

        if (!settings.enabled) {
            return AiResult(
                data = fallback(),
                source = AiSource.OFFLINE_FALLBACK,
                fallbackReason = AiError.Disabled
            )
        }

        if (!settings.hasValidKeyFormat) {
            return AiResult(
                data = fallback(),
                source = AiSource.OFFLINE_FALLBACK,
                fallbackReason = AiError.MissingApiKey
            )
        }

        val apiResult = apiClient.generateContent(
            apiKey = settings.apiKey,
            model = settings.model,
            body = requestBody()
        )

        return apiResult.fold(
            onSuccess = { envelope ->
                parser(envelope).fold(
                    onSuccess = { parsed ->
                        cache?.save(
                            kind = kind,
                            cacheKey = cacheKey,
                            contentJson = json.encodeToString(serializer, parsed),
                            createdAtMs = now
                        )
                        AiResult(
                            data = parsed,
                            source = AiSource.GEMINI,
                            cachedAtMs = now
                        )
                    },
                    onFailure = { parseThrowable ->
                        val aiError = (parseThrowable as? AiException)?.aiError
                            ?: AiError.ParseError(parseThrowable.message ?: "Failed to parse Gemini response")
                        AiResult(
                            data = fallback(),
                            source = AiSource.OFFLINE_FALLBACK,
                            fallbackReason = aiError
                        )
                    }
                )
            },
            onFailure = { throwable ->
                val aiError = (throwable as? AiException)?.aiError
                    ?: AiError.NetworkError(throwable.message ?: "Gemini request failed")
                AiResult(
                    data = fallback(),
                    source = AiSource.OFFLINE_FALLBACK,
                    fallbackReason = aiError
                )
            }
        )
    }

    private fun hashKey(input: String): String {
        val bytes = MessageDigest.getInstance("SHA-256").digest(input.toByteArray(Charsets.UTF_8))
        return bytes.joinToString("") { "%02x".format(it) }.take(24)
    }
}
