package com.tebfi2min.onepercent.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class GeminiResponseParserTest {

    private fun wrapEnvelope(text: String): String {
        val escaped = text
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
        return """{"candidates":[{"content":{"parts":[{"text":"$escaped"}]}}]}"""
    }

    @Test
    fun parseHabitPlan_validJson_parsesAndSanitizes() {
        val payload = """
            {
              "name": "مشي صباحي",
              "minimum": "المشي دقيقتين",
              "target": "20 دقيقة مشي سريع",
              "anchor": "بعد شرب الماء الصبح",
              "schedule": "daily",
              "grace_per_week": 9,
              "reminder": "07:30",
              "category": "health",
              "first_day_tip": "جهّز الحذاء بالليل."
            }
        """.trimIndent()

        val result = GeminiResponseParser.parseHabitPlan(wrapEnvelope(payload))
        assertTrue(result.isSuccess)
        val plan = result.getOrThrow()
        assertEquals("مشي صباحي", plan.name)
        assertEquals(3, plan.gracePerWeek) // clamped to MAX_GRACE_PER_WEEK
        assertEquals("07:30", plan.reminder)
    }

    @Test
    fun parseHabitPlan_markdownFencedAndInvalidReminder_recoversSafely() {
        val fenced = """
            ```json
            {
              "name": "Daily Reading",
              "minimum": "Read 1 page",
              "target": "Read 15 minutes",
              "anchor": "After I get into bed",
              "schedule": "weird_schedule",
              "grace_per_week": -2,
              "reminder": "25:99",
              "category": "learning",
              "first_day_tip": "Keep the book on your pillow."
            }
            ```
        """.trimIndent()

        val plan = GeminiResponseParser.parseHabitPlan(wrapEnvelope(fenced)).getOrThrow()
        assertEquals("daily", plan.schedule)
        assertEquals(0, plan.gracePerWeek) // clamped to MIN_GRACE_PER_WEEK
        assertNull(plan.reminder)
    }

    @Test
    fun parseShrinkSuggestion_capsToThreeValidVariations() {
        val payload = """
            {
              "variations": [
                {"label": "V1", "minimum": "1 min", "why_it_works": "Easy"},
                {"label": "V2", "minimum": "2 min", "why_it_works": "Fast"},
                {"label": "V3", "minimum": "Setup", "why_it_works": "Zero friction"},
                {"label": "V4", "minimum": "Extra", "why_it_works": "Should be dropped"}
              ],
              "improved_anchor": "After coffee",
              "encouragement": "Keep going!"
            }
        """.trimIndent()

        val suggestion = GeminiResponseParser.parseShrinkSuggestion(wrapEnvelope(payload)).getOrThrow()
        assertEquals(3, suggestion.variations.size)
        assertEquals("After coffee", suggestion.improvedAnchor)
    }

    @Test
    fun parseWeeklyReview_alwaysEchoesRealRoomStats() {
        val stats = WeeklyStatsSnapshot(
            weekStartDate = "2026-12-22",
            weekEndDate = "2026-12-28",
            totalScheduled = 14,
            fullCount = 8,
            minimumCount = 3,
            graceCount = 1,
            missedCount = 2,
            completionRatePercent = 86,
            bestWeekday = "Monday",
            worstWeekday = "Friday",
            longestActiveStreak = 9
        )

        val payload = """
            {
              "headline": "Strong week",
              "summary": "You hit 86% consistency.",
              "adjustments": ["Keep Monday momentum", "Use 2-min version on Friday", "Review notes"],
              "habit_stack_recommendation": "Stack reading after dinner."
            }
        """.trimIndent()

        val review = GeminiResponseParser.parseWeeklyReview(wrapEnvelope(payload), stats).getOrThrow()
        assertEquals(86, review.groundedStats?.completionRatePercent)
        assertEquals(8, review.groundedStats?.fullCount)
        assertEquals(2, review.groundedStats?.missedCount)
        assertEquals("Friday", review.groundedStats?.worstWeekday)
        assertEquals(9, review.groundedStats?.longestActiveStreak)
    }

    @Test
    fun parseRecoveryPlan_sanitizesInvalidStatusAndTone() {
        val payload = """
            {
              "title": "Comeback time",
              "message": "No guilt, just start small.",
              "micro_step": "Do 1 minute now.",
              "suggested_status": "INVALID",
              "tone": "HARSH"
            }
        """.trimIndent()

        val plan = GeminiResponseParser.parseRecoveryPlan(wrapEnvelope(payload)).getOrThrow()
        assertEquals("minimum", plan.suggestedStatus)
        assertEquals("gentle", plan.tone)
    }

    @Test
    fun parseHabitPlan_malformedJsonOrEmptyCandidates_failsWithTypedError() {
        val malformed = GeminiResponseParser.parseHabitPlan(wrapEnvelope("{not valid json"))
        assertTrue(malformed.isFailure)
        assertTrue((malformed.exceptionOrNull() as AiException).aiError is AiError.ParseError)

        val empty = GeminiResponseParser.parseHabitPlan("""{"candidates":[]}""")
        assertTrue(empty.isFailure)
        assertTrue((empty.exceptionOrNull() as AiException).aiError is AiError.EmptyResponse)
    }

    @Test
    fun extractApiErrorMessage_readsGeminiErrorObject() {
        val body = """{"error":{"code":400,"message":"API key not valid."}}"""
        assertEquals("API key not valid.", GeminiResponseParser.extractApiErrorMessage(body))
    }
}
