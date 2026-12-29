package com.tebfi2min.onepercent.ai

import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class PromptBuilderTest {

    @Test
    fun habitGeneratorRequest_setsJsonMimeTypeAndSchema() {
        val req = GeminiPromptBuilder.buildHabitGeneratorRequest(
            goal = "أريد قراءة أكثر",
            preferredTime = "22:00",
            existingHabits = listOf("شرب الماء"),
            language = AiLanguage.ARABIC
        )
        val config = req["generationConfig"]?.jsonObject
        assertEquals("application/json", config?.get("responseMimeType")?.jsonPrimitive?.content)
        assertTrue(config?.containsKey("responseSchema") == true)

        val serialized = Json.encodeToString(req)
        assertTrue(serialized.contains("أريد قراءة أكثر"))
        assertTrue(serialized.contains("شرب الماء"))
    }

    @Test
    fun weeklyReviewRequest_forbidsInventingNumbersAndIncludesRealStats() {
        val stats = WeeklyStatsSnapshot(
            weekStartDate = "2026-12-22",
            weekEndDate = "2026-12-28",
            totalScheduled = 21,
            fullCount = 12,
            minimumCount = 4,
            graceCount = 2,
            missedCount = 3,
            completionRatePercent = 86,
            bestWeekday = "Sunday",
            worstWeekday = "Thursday"
        )
        val req = GeminiPromptBuilder.buildWeeklyReviewRequest(stats, AiLanguage.ENGLISH)
        val serialized = Json.encodeToString(req)

        assertTrue(serialized.contains("Do NOT invent any number"))
        assertTrue(serialized.contains("86%"))
        assertTrue(serialized.contains("Thursday"))
    }
}
