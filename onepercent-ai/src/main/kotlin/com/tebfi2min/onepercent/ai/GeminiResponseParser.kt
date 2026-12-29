package com.tebfi2min.onepercent.ai

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive

/**
 * Resilient parser for Gemini `generateContent` JSON responses.
 * Validates required fields, strips accidental Markdown code fences, and sanitizes bounded values.
 */
object GeminiResponseParser {

    val json: Json = Json {
        ignoreUnknownKeys = true
        isLenient = true
        coerceInputValues = true
    }

    private val REMINDER_REGEX = Regex("^([01]\\d|2[0-3]):([0-5]\\d)$")
    private val VALID_STATUSES = setOf("full", "minimum", "grace")
    private val VALID_TONES = setOf("gentle", "energizing")
    private val VALID_SCHEDULES = setOf("daily", "weekdays", "weekends", "3x_week")

    /**
     * Extracts the generated text payload from a raw Gemini `generateContent` envelope.
     */
    fun extractCandidateText(rawEnvelope: String): Result<String> {
        if (rawEnvelope.isBlank()) {
            return Result.failure(AiException(AiError.EmptyResponse()))
        }
        return try {
            val root = json.parseToJsonElement(rawEnvelope).jsonObject
            val candidates = root["candidates"]?.jsonArray
            if (candidates.isNullOrEmpty()) {
                return Result.failure(AiException(AiError.EmptyResponse("No candidates returned by Gemini.")))
            }
            val firstCandidate = candidates[0].jsonObject
            val parts = firstCandidate["content"]?.jsonObject?.get("parts")?.jsonArray
            if (parts.isNullOrEmpty()) {
                return Result.failure(AiException(AiError.EmptyResponse("Gemini candidate had no content parts.")))
            }
            val text = parts.mapNotNull { it.jsonObject["text"]?.jsonPrimitive?.contentOrNull }
                .joinToString("")
                .trim()
            if (text.isEmpty()) {
                return Result.failure(AiException(AiError.EmptyResponse("Gemini content text was blank.")))
            }
            Result.success(stripMarkdownFences(text))
        } catch (e: Exception) {
            Result.failure(AiException(AiError.ParseError("Failed to parse Gemini envelope: ${e.message}")))
        }
    }

    /**
     * Extracts a human-readable error message from a Gemini error JSON response body.
     */
    fun extractApiErrorMessage(rawErrorBody: String?): String? {
        if (rawErrorBody.isNullOrBlank()) return null
        return try {
            val root = json.parseToJsonElement(rawErrorBody).jsonObject
            root["error"]?.jsonObject?.get("message")?.jsonPrimitive?.contentOrNull?.take(300)
        } catch (_: Exception) {
            rawErrorBody.trim().take(200).ifEmpty { null }
        }
    }

    fun parseHabitPlan(rawEnvelope: String): Result<GeneratedHabitPlan> =
        extractCandidateText(rawEnvelope).mapCatching { text ->
            val decoded = json.decodeFromString(GeneratedHabitPlan.serializer(), text)
            require(decoded.name.isNotBlank()) { "Habit name cannot be blank" }
            require(decoded.minimum.isNotBlank()) { "Minimum version cannot be blank" }
            sanitizeHabitPlan(decoded)
        }.recoverToAiError("Invalid habit plan JSON")

    fun parseShrinkSuggestion(rawEnvelope: String): Result<HabitShrinkSuggestion> =
        extractCandidateText(rawEnvelope).mapCatching { text ->
            val decoded = json.decodeFromString(HabitShrinkSuggestion.serializer(), text)
            val validVariations = decoded.variations.filter { it.label.isNotBlank() && it.minimum.isNotBlank() }.take(3)
            require(validVariations.isNotEmpty()) { "At least one shrink variation is required" }
            decoded.copy(
                variations = validVariations,
                improvedAnchor = decoded.improvedAnchor.trim(),
                encouragement = decoded.encouragement.trim()
            )
        }.recoverToAiError("Invalid shrink suggestion JSON")

    fun parseWeeklyReview(
        rawEnvelope: String,
        sourceStats: WeeklyStatsSnapshot
    ): Result<WeeklyReviewResult> =
        extractCandidateText(rawEnvelope).mapCatching { text ->
            val decoded = json.decodeFromString(WeeklyReviewResult.serializer(), text)
            require(decoded.headline.isNotBlank() && decoded.summary.isNotBlank()) {
                "Weekly review headline and summary cannot be blank"
            }
            val cleanedAdjustments = decoded.adjustments.map { it.trim() }.filter { it.isNotEmpty() }.take(3)
            require(cleanedAdjustments.isNotEmpty()) { "Weekly review needs at least one adjustment" }
            decoded.copy(
                headline = decoded.headline.trim(),
                summary = decoded.summary.trim(),
                adjustments = cleanedAdjustments,
                habitStackRecommendation = decoded.habitStackRecommendation.trim(),
                // Always attach the verified Room numbers rather than trusting model arithmetic.
                groundedStats = GroundedWeeklyStats(
                    completionRatePercent = sourceStats.completionRatePercent,
                    fullCount = sourceStats.fullCount,
                    minimumCount = sourceStats.minimumCount,
                    graceCount = sourceStats.graceCount,
                    missedCount = sourceStats.missedCount,
                    bestWeekday = sourceStats.bestWeekday,
                    worstWeekday = sourceStats.worstWeekday,
                    longestActiveStreak = sourceStats.longestActiveStreak
                )
            )
        }.recoverToAiError("Invalid weekly review JSON")

    fun parseRecoveryPlan(rawEnvelope: String): Result<RecoveryPlan> =
        extractCandidateText(rawEnvelope).mapCatching { text ->
            val decoded = json.decodeFromString(RecoveryPlan.serializer(), text)
            require(decoded.title.isNotBlank() && decoded.microStep.isNotBlank()) {
                "Recovery title and micro_step cannot be blank"
            }
            val normalizedStatus = decoded.suggestedStatus.lowercase().trim()
            val normalizedTone = decoded.tone.lowercase().trim()
            decoded.copy(
                title = decoded.title.trim(),
                message = decoded.message.trim(),
                microStep = decoded.microStep.trim(),
                suggestedStatus = if (normalizedStatus in VALID_STATUSES) normalizedStatus else "minimum",
                tone = if (normalizedTone in VALID_TONES) normalizedTone else "gentle"
            )
        }.recoverToAiError("Invalid recovery plan JSON")

    fun parsePingOk(rawEnvelope: String): Result<Boolean> =
        extractCandidateText(rawEnvelope).mapCatching { text ->
            val obj: JsonObject = json.parseToJsonElement(text).jsonObject
            obj["ok"]?.jsonPrimitive?.contentOrNull?.toBooleanStrictOrNull() ?: true
        }.recoverToAiError("Invalid ping response")

    internal fun stripMarkdownFences(text: String): String {
        val trimmed = text.trim()
        if (!trimmed.startsWith("```")) return trimmed
        val firstNewline = trimmed.indexOf('\n')
        if (firstNewline == -1) return trimmed.removePrefix("```").removeSuffix("```").trim()
        val withoutOpening = trimmed.substring(firstNewline + 1)
        val closingIndex = withoutOpening.lastIndexOf("```")
        return if (closingIndex >= 0) {
            withoutOpening.substring(0, closingIndex).trim()
        } else {
            withoutOpening.trim()
        }
    }

    internal fun sanitizeHabitPlan(plan: GeneratedHabitPlan): GeneratedHabitPlan {
        val cleanedReminder = plan.reminder?.trim()?.takeIf { REMINDER_REGEX.matches(it) }
        val normalizedSchedule = plan.schedule.lowercase().trim()
        val safeSchedule = if (normalizedSchedule in VALID_SCHEDULES || normalizedSchedule.startsWith("[")) {
            plan.schedule.trim()
        } else {
            "daily"
        }
        return plan.copy(
            name = plan.name.trim(),
            minimum = plan.minimum.trim(),
            target = plan.target.trim().ifEmpty { plan.minimum.trim() },
            anchor = plan.anchor.trim(),
            schedule = safeSchedule,
            gracePerWeek = plan.gracePerWeek.coerceIn(
                AiDefaults.MIN_GRACE_PER_WEEK,
                AiDefaults.MAX_GRACE_PER_WEEK
            ),
            reminder = cleanedReminder,
            category = plan.category.trim().ifEmpty { "general" },
            firstDayTip = plan.firstDayTip.trim()
        )
    }

    private fun <T> Result<T>.recoverToAiError(prefix: String): Result<T> =
        recoverCatching { throwable ->
            if (throwable is AiException) throw throwable
            throw AiException(AiError.ParseError("$prefix: ${throwable.message}"))
        }
}

/**
 * Internal wrapper exception carrying a typed [AiError] inside Kotlin [Result].
 */
class AiException(val aiError: AiError) : RuntimeException(aiError.message)
