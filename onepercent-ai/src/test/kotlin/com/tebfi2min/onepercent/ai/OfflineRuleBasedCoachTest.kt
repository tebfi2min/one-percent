package com.tebfi2min.onepercent.ai

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class OfflineRuleBasedCoachTest {

    @Test
    fun generateHabitPlan_arabicFitnessGoal_returnsArabicHealthHabit() {
        val plan = OfflineRuleBasedCoach.generateHabitPlan(
            goal = "أريد تحسين لياقتي والمشي أكثر",
            preferredTime = "07:00",
            language = AiLanguage.ARABIC
        )
        assertEquals("health", plan.category)
        assertEquals("07:00", plan.reminder)
        assertTrue(plan.minimum.contains("دقيقتين"))
    }

    @Test
    fun generateHabitPlan_englishReadingGoal_returnsEnglishLearningHabit() {
        val plan = OfflineRuleBasedCoach.generateHabitPlan(
            goal = "Read more consistently every night",
            preferredTime = null,
            language = AiLanguage.ENGLISH
        )
        assertEquals("learning", plan.category)
        assertTrue(plan.minimum.contains("page"))
    }

    @Test
    fun shrinkHabit_returnsThreeVariationsInBothLanguages() {
        val habit = HabitSnapshot(id = 1L, name = "الجري الصباحي", minimum = "10 دقائق", anchor = "بعد الفطار")
        val ar = OfflineRuleBasedCoach.shrinkHabit(habit, 30, AiLanguage.ARABIC)
        val en = OfflineRuleBasedCoach.shrinkHabit(habit.copy(name = "Morning Run"), 30, AiLanguage.ENGLISH)

        assertEquals(3, ar.variations.size)
        assertEquals(3, en.variations.size)
        assertTrue(ar.encouragement.contains("الجري الصباحي"))
        assertTrue(en.encouragement.contains("Morning Run"))
    }

    @Test
    fun generateWeeklyReview_groundsOnlyRealStats() {
        val stats = WeeklyStatsSnapshot(
            weekStartDate = "2026-12-22",
            weekEndDate = "2026-12-28",
            totalScheduled = 10,
            fullCount = 6,
            minimumCount = 2,
            graceCount = 0,
            missedCount = 2,
            completionRatePercent = 80,
            bestWeekday = "الثلاثاء",
            worstWeekday = "الجمعة",
            lowEnergyCount = 3,
            highEnergyCount = 1,
            longestActiveStreak = 5,
            habits = listOf(
                HabitStatItem("القراءة", 6, 7, 86, 5, "high"),
                HabitStatItem("المشي", 2, 7, 29, 0, "low")
            )
        )

        val review = OfflineRuleBasedCoach.generateWeeklyReview(stats, AiLanguage.ARABIC)
        assertEquals(3, review.adjustments.size)
        assertTrue(review.summary.contains("80%"))
        assertTrue(review.summary.contains("الثلاثاء"))
        assertTrue(review.summary.contains("الجمعة"))
        assertTrue(review.habitStackRecommendation.contains("القراءة"))
        assertTrue(review.habitStackRecommendation.contains("المشي"))
        assertEquals(80, review.groundedStats?.completionRatePercent)
        assertEquals(2, review.groundedStats?.missedCount)
    }

    @Test
    fun generateRecoveryPlan_adaptsToEnergyLevel() {
        val habit = HabitSnapshot(id = 2L, name = "Meditation", minimum = "2 minutes breathing")
        val low = OfflineRuleBasedCoach.generateRecoveryPlan(habit, 1, "low", AiLanguage.ENGLISH)
        val high = OfflineRuleBasedCoach.generateRecoveryPlan(habit, 1, "high", AiLanguage.ENGLISH)

        assertEquals("minimum", low.suggestedStatus)
        assertEquals("gentle", low.tone)
        assertEquals("full", high.suggestedStatus)
        assertEquals("energizing", high.tone)
    }
}
