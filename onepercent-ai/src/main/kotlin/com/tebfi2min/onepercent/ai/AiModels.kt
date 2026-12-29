package com.tebfi2min.onepercent.ai

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

/**
 * Supported app languages for AI prompts and offline fallback responses.
 */
@Serializable
enum class AiLanguage(val code: String) {
    @SerialName("ar")
    ARABIC("ar"),

    @SerialName("en")
    ENGLISH("en");

    companion object {
        fun fromCode(code: String?): AiLanguage {
            return if (code?.lowercase()?.startsWith("ar") == true) ARABIC else ENGLISH
        }
    }
}

/**
 * Indicates where an AI result originated so the UI can show an accurate badge.
 */
@Serializable
enum class AiSource {
    GEMINI,
    CACHE,
    OFFLINE_FALLBACK
}

/**
 * Cache kind values matching the `ai_insights.kind` column in the Room schema.
 */
object AiInsightKind {
    const val WEEKLY_REVIEW = "weekly_review"
    const val RECOVERY = "recovery"
    const val HABIT_PLAN = "habit_plan"
}

/**
 * Persisted AI configuration managed by the user in Profile -> AI Settings.
 * Never hardcode an API key here or in resources.
 */
data class AiSettings(
    val apiKey: String = "",
    val model: String = AiDefaults.DEFAULT_MODEL,
    val enabled: Boolean = true,
    val language: AiLanguage = AiLanguage.ARABIC
) {
    val hasValidKeyFormat: Boolean
        get() = apiKey.trim().isNotEmpty()
}

/**
 * Typed error hierarchy for Gemini API calls and parsing.
 */
sealed class AiError(open val message: String, open val statusCode: Int? = null) {
    data object MissingApiKey : AiError("Gemini API key is not configured.")
    data object Disabled : AiError("AI features are turned off in settings.")
    data class Unauthorized(override val statusCode: Int = 401, override val message: String = "Invalid or unauthorized API key.") :
        AiError(message, statusCode)
    data class RateLimited(override val statusCode: Int = 429, override val message: String = "Gemini API rate limit reached.") :
        AiError(message, statusCode)
    data class ServerError(override val statusCode: Int, override val message: String) :
        AiError(message, statusCode)
    data class ClientError(override val statusCode: Int, override val message: String) :
        AiError(message, statusCode)
    data class NetworkError(override val message: String) : AiError(message)
    data class EmptyResponse(override val message: String = "Gemini returned an empty response.") : AiError(message)
    data class ParseError(override val message: String) : AiError(message)
}

/**
 * Safe result wrapper returned by [HabitAiService].
 * When [source] is [AiSource.OFFLINE_FALLBACK], [fallbackReason] explains why Gemini wasn't used.
 */
data class AiResult<T>(
    val data: T,
    val source: AiSource,
    val cachedAtMs: Long? = null,
    val fallbackReason: AiError? = null
)

/**
 * Result of the Profile -> AI Settings "Test Connection" button.
 */
data class TestConnectionResult(
    val ok: Boolean,
    val model: String,
    val latencyMs: Long,
    val message: String,
    val error: AiError? = null
)

/**
 * Lightweight habit snapshot decoupled from Room entities so this module stays drop-in ready.
 */
@Serializable
data class HabitSnapshot(
    val id: Long = 0L,
    val name: String,
    val minimum: String? = null,
    val target: String? = null,
    val anchor: String? = null,
    val schedule: String = "daily",
    @SerialName("grace_per_week")
    val gracePerWeek: Int = 0,
    val reminder: String? = null,
    val category: String? = null
)

/**
 * Real per-habit completion statistics sourced strictly from Room.
 */
@Serializable
data class HabitStatItem(
    val name: String,
    val completedDays: Int,
    val scheduledDays: Int,
    val completionRatePercent: Int,
    val currentStreak: Int,
    val dominantEnergy: String? = null
)

/**
 * Real weekly statistics snapshot sourced strictly from Room.
 * Passed to the AI Weekly Coach so it never invents numbers.
 */
@Serializable
data class WeeklyStatsSnapshot(
    val weekStartDate: String,
    val weekEndDate: String,
    val totalScheduled: Int,
    val fullCount: Int,
    val minimumCount: Int,
    val graceCount: Int,
    val missedCount: Int,
    val completionRatePercent: Int,
    val bestWeekday: String? = null,
    val worstWeekday: String? = null,
    val highEnergyCount: Int = 0,
    val mediumEnergyCount: Int = 0,
    val lowEnergyCount: Int = 0,
    val longestActiveStreak: Int = 0,
    val habits: List<HabitStatItem> = emptyList(),
    val recentNotes: List<String> = emptyList()
)

/**
 * Feature 1: Smart Habit Generator output.
 */
@Serializable
data class GeneratedHabitPlan(
    val name: String,
    val minimum: String,
    val target: String,
    val anchor: String,
    val schedule: String = "daily",
    @SerialName("grace_per_week")
    val gracePerWeek: Int = 1,
    val reminder: String? = null,
    val category: String = "general",
    @SerialName("first_day_tip")
    val firstDayTip: String
)

/**
 * Single 2-minute variation proposed by the AI Habit Shrinker.
 */
@Serializable
data class ShrinkVariation(
    val label: String,
    val minimum: String,
    @SerialName("why_it_works")
    val whyItWorks: String
)

/**
 * Feature 2: AI Habit Breakdown / Shrinker output.
 */
@Serializable
data class HabitShrinkSuggestion(
    val variations: List<ShrinkVariation>,
    @SerialName("improved_anchor")
    val improvedAnchor: String,
    val encouragement: String
)

/**
 * Verified real numbers echoed back alongside the weekly review.
 */
@Serializable
data class GroundedWeeklyStats(
    val completionRatePercent: Int,
    val fullCount: Int,
    val minimumCount: Int,
    val graceCount: Int,
    val missedCount: Int,
    val bestWeekday: String? = null,
    val worstWeekday: String? = null,
    val longestActiveStreak: Int = 0
)

/**
 * Feature 3: AI Weekly Coach & Review output.
 */
@Serializable
data class WeeklyReviewResult(
    val headline: String,
    val summary: String,
    val adjustments: List<String>,
    @SerialName("habit_stack_recommendation")
    val habitStackRecommendation: String,
    @SerialName("grounded_stats")
    val groundedStats: GroundedWeeklyStats? = null
)

/**
 * Feature 4: Never-Miss-Twice Recovery Card output.
 */
@Serializable
data class RecoveryPlan(
    val title: String,
    val message: String,
    @SerialName("micro_step")
    val microStep: String,
    @SerialName("suggested_status")
    val suggestedStatus: String = "minimum",
    val tone: String = "gentle"
)

/**
 * Cache record matching the `ai_insights` Room table specification:
 * (`id`, `kind`, `content_json`, `created_at`).
 */
@Serializable
data class AiInsightRecord(
    val id: Long = 0L,
    val kind: String,
    @SerialName("content_json")
    val contentJson: String,
    @SerialName("created_at")
    val createdAt: Long
)
