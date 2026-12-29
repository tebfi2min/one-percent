package com.tebfi2min.onepercent.ai

/**
 * Deterministic rule-based offline coach used automatically when:
 * - No Gemini API key is configured,
 * - AI features are disabled in settings,
 * - The device is offline or the API returns an error/malformed payload.
 *
 * Strictly grounded in real Room statistics — never invents numbers.
 */
object OfflineRuleBasedCoach {

    fun generateHabitPlan(
        goal: String,
        preferredTime: String?,
        language: AiLanguage
    ): GeneratedHabitPlan {
        val cleanedGoal = goal.trim().ifEmpty {
            if (language == AiLanguage.ARABIC) "عادة يومية بسيطة" else "A simple daily habit"
        }
        val lower = cleanedGoal.lowercase()
        val time = preferredTime?.trim()?.takeIf { Regex("^([01]\\d|2[0-3]):([0-5]\\d)$").matches(it) }

        return when {
            matchesAny(lower, "رياض", "لياق", "مشي", "جري", "تمرين", "gym", "workout", "fitness", "run", "walk", "exercise") ->
                if (language == AiLanguage.ARABIC) {
                    GeneratedHabitPlan(
                        name = "حركة يومية خفيفة",
                        minimum = "المشي أو التمدد لمدة دقيقتين فقط",
                        target = "20 دقيقة مشي سريع أو تمرين خفيف",
                        anchor = "بعد ما أرجع من الشغل أو أغير ملابسي",
                        schedule = "daily",
                        gracePerWeek = 1,
                        reminder = time ?: "18:30",
                        category = "health",
                        firstDayTip = "جهّز حذاء المشي جنب الباب من بالليل عشان تبدأ بدون تفكير."
                    )
                } else {
                    GeneratedHabitPlan(
                        name = "Daily Movement",
                        minimum = "Stretch or walk in place for 2 minutes",
                        target = "20 minutes of brisk walking or light workout",
                        anchor = "After I finish work and change clothes",
                        schedule = "daily",
                        gracePerWeek = 1,
                        reminder = time ?: "18:30",
                        category = "health",
                        firstDayTip = "Place your shoes by the door the night before to remove friction."
                    )
                }

            matchesAny(lower, "قراء", "كتاب", "اقرا", "read", "book") ->
                if (language == AiLanguage.ARABIC) {
                    GeneratedHabitPlan(
                        name = "قراءة يومية",
                        minimum = "قراءة صفحة واحدة فقط",
                        target = "قراءة 15 دقيقة بدون موبايل",
                        anchor = "بعد ما أستلقي على السرير قبل النوم",
                        schedule = "daily",
                        gracePerWeek = 1,
                        reminder = time ?: "22:00",
                        category = "learning",
                        firstDayTip = "سيب الكتاب مفتوح على المخدة عشان تكون البداية أسهل ما يمكن."
                    )
                } else {
                    GeneratedHabitPlan(
                        name = "Daily Reading",
                        minimum = "Read 1 single page",
                        target = "Read for 15 distraction-free minutes",
                        anchor = "After I get into bed at night",
                        schedule = "daily",
                        gracePerWeek = 1,
                        reminder = time ?: "22:00",
                        category = "learning",
                        firstDayTip = "Leave your book on your pillow with a bookmark ready."
                    )
                }

            matchesAny(lower, "مياه", "ماء", "شرب", "water", "hydrat") ->
                if (language == AiLanguage.ARABIC) {
                    GeneratedHabitPlan(
                        name = "شرب الماء بانتظام",
                        minimum = "شرب كوب ماء واحد أول ما أصحى",
                        target = "8 أكواب ماء على مدار اليوم",
                        anchor = "أول ما أفتح عيني الصبح",
                        schedule = "daily",
                        gracePerWeek = 0,
                        reminder = time ?: "09:00",
                        category = "health",
                        firstDayTip = "حضّر زجاجة مياه ممتلئة جنب السرير قبل ما تنام."
                    )
                } else {
                    GeneratedHabitPlan(
                        name = "Hydration Habit",
                        minimum = "Drink 1 glass of water right after waking up",
                        target = "Drink 8 glasses throughout the day",
                        anchor = "After I wake up in the morning",
                        schedule = "daily",
                        gracePerWeek = 0,
                        reminder = time ?: "09:00",
                        category = "health",
                        firstDayTip = "Keep a filled glass or bottle within reach of your bed."
                    )
                }

            matchesAny(lower, "تأمل", "استرخ", "تنفس", "meditat", "breath", "mindful", "prayer", "صلاة", "قرآن", "ذكر") ->
                if (language == AiLanguage.ARABIC) {
                    GeneratedHabitPlan(
                        name = cleanedGoal.take(40),
                        minimum = "دقيقتان بهدوء وتركيز كامل",
                        target = "10 دقائق يومياً في مكان هادئ",
                        anchor = "بعد قهوة الصباح مباشرة",
                        schedule = "daily",
                        gracePerWeek = 1,
                        reminder = time ?: "07:30",
                        category = "mindfulness",
                        firstDayTip = "اقفل إشعارات الموبايل لدقيقتين فقط وابدأ بالحد الأدنى."
                    )
                } else {
                    GeneratedHabitPlan(
                        name = "Calm Focus Practice",
                        minimum = "2 quiet minutes of slow breathing",
                        target = "10 minutes of mindfulness",
                        anchor = "After I pour my morning coffee",
                        schedule = "daily",
                        gracePerWeek = 1,
                        reminder = time ?: "07:30",
                        category = "mindfulness",
                        firstDayTip = "Silence notifications for 2 minutes and keep it effortless."
                    )
                }

            matchesAny(lower, "مذاكر", "تعل", "برمج", "انجليز", "study", "learn", "code", "english") ->
                if (language == AiLanguage.ARABIC) {
                    GeneratedHabitPlan(
                        name = cleanedGoal.take(40),
                        minimum = "فتح الدرس ومراجعة سطر واحد أو دقيقتين",
                        target = "25 دقيقة تركيز (جلسة بومودورو واحدة)",
                        anchor = "بعد ما أجهز المكتب وأشرب أول مشروب",
                        schedule = "daily",
                        gracePerWeek = 1,
                        reminder = time ?: "20:00",
                        category = "learning",
                        firstDayTip = "ابدأ بأصغر خطوة؛ المهم تحافظ على السلسلة شغالة."
                    )
                } else {
                    GeneratedHabitPlan(
                        name = cleanedGoal.take(40),
                        minimum = "Open the lesson and study for 2 minutes",
                        target = "25 minutes of focused practice",
                        anchor = "After I sit at my desk with a drink",
                        schedule = "daily",
                        gracePerWeek = 1,
                        reminder = time ?: "20:00",
                        category = "learning",
                        firstDayTip = "Focus on showing up first — intensity comes after consistency."
                    )
                }

            else ->
                if (language == AiLanguage.ARABIC) {
                    GeneratedHabitPlan(
                        name = cleanedGoal.take(40),
                        minimum = "نسخة دقيقتين فقط من: ${cleanedGoal.take(28)}",
                        target = "15 دقيقة تركيز يومياً",
                        anchor = "بعد روتين الصباح أو بعد العشاء",
                        schedule = "daily",
                        gracePerWeek = 1,
                        reminder = time ?: "19:00",
                        category = "general",
                        firstDayTip = "خلّي البداية سهلة جداً أول أسبوع، ثم كبّرها تدريجياً."
                    )
                } else {
                    GeneratedHabitPlan(
                        name = cleanedGoal.take(40),
                        minimum = "Spend 2 easy minutes on: ${cleanedGoal.take(28)}",
                        target = "15 minutes of consistent effort",
                        anchor = "After my morning routine or dinner",
                        schedule = "daily",
                        gracePerWeek = 1,
                        reminder = time ?: "19:00",
                        category = "general",
                        firstDayTip = "Shrink the start until it feels almost too easy for week one."
                    )
                }
        }
    }

    fun shrinkHabit(
        habit: HabitSnapshot,
        completionRatePercent: Int,
        language: AiLanguage
    ): HabitShrinkSuggestion {
        return when (language) {
            AiLanguage.ARABIC -> HabitShrinkSuggestion(
                variations = listOf(
                    ShrinkVariation(
                        label = "خطوة التجهيز فقط",
                        minimum = "جهّز الأدوات الخاصة بعادة «${habit.name}» في مكانها لمدة 30 ثانية",
                        whyItWorks = "تكسر حاجز البداية الذهني وتخلّي العادة ملموسة بدون ضغط."
                    ),
                    ShrinkVariation(
                        label = "نسخة الدقيقتين",
                        minimum = "نفّذ أول دقيقتين فقط من «${habit.name}» وبعدها لك حرية التوقف",
                        whyItWorks = "الدقيقتان كافيتان لإبقاء السلسلة حيّة وتقليل المقاومة النفسية."
                    ),
                    ShrinkVariation(
                        label = "نسخة الطاقة المنخفضة",
                        minimum = "نفّذ ربع الكمية المعتادة فقط (${habit.minimum ?: "خطوة صغيرة جداً"})",
                        whyItWorks = "تحمي استمراريتك حتى في الأيام المزدحمة (نسبة الالتزام الحالية $completionRatePercent%)."
                    )
                ),
                improvedAnchor = "بعد عادة ثابتة بتعملها كل يوم زي «${habit.anchor?.ifBlank { "شرب قهوة الصباح" } ?: "شرب قهوة الصباح"}» مباشرة",
                encouragement = "التقليص مش تراجع — ده ذكاء بيخلي عادة «${habit.name}» تعيش معاك سنين."
            )

            AiLanguage.ENGLISH -> HabitShrinkSuggestion(
                variations = listOf(
                    ShrinkVariation(
                        label = "Setup-only step",
                        minimum = "Set up what you need for '${habit.name}' for 30 seconds",
                        whyItWorks = "Eliminates starting friction with zero pressure."
                    ),
                    ShrinkVariation(
                        label = "2-minute gateway",
                        minimum = "Do just the first 2 minutes of '${habit.name}', then stop if you want",
                        whyItWorks = "Protects your identity and streak when motivation is low."
                    ),
                    ShrinkVariation(
                        label = "Low-energy version",
                        minimum = "Do 25% of your usual effort (${habit.minimum ?: "one tiny rep"})",
                        whyItWorks = "Builds reliability even on tough days (current rate: $completionRatePercent%)."
                    )
                ),
                improvedAnchor = "Right after an automatic daily cue like '${habit.anchor?.ifBlank { "your morning coffee" } ?: "your morning coffee"}'",
                encouragement = "Shrinking a habit isn't stepping back — it's how '${habit.name}' becomes unbreakable."
            )
        }
    }

    fun generateWeeklyReview(
        stats: WeeklyStatsSnapshot,
        language: AiLanguage
    ): WeeklyReviewResult {
        val grounded = GroundedWeeklyStats(
            completionRatePercent = stats.completionRatePercent,
            fullCount = stats.fullCount,
            minimumCount = stats.minimumCount,
            graceCount = stats.graceCount,
            missedCount = stats.missedCount,
            bestWeekday = stats.bestWeekday,
            worstWeekday = stats.worstWeekday,
            longestActiveStreak = stats.longestActiveStreak
        )

        val weakestHabit = stats.habits.minByOrNull { it.completionRatePercent }
        val strongestHabit = stats.habits.maxByOrNull { it.completionRatePercent }

        return when (language) {
            AiLanguage.ARABIC -> {
                val headline = when {
                    stats.completionRatePercent >= 80 -> "أسبوع ممتاز! التزامك وصل ${stats.completionRatePercent}%"
                    stats.completionRatePercent >= 50 -> "تقدّم ثابت هذا الأسبوع: ${stats.completionRatePercent}%"
                    else -> "بداية تستحق التقدير — ركّز على نسخة الدقيقتين"
                }

                val summary = buildString {
                    append("خلال الفترة ${stats.weekStartDate} إلى ${stats.weekEndDate} حققت ${stats.completionRatePercent}% ")
                    append("(كامل: ${stats.fullCount}، أدنى: ${stats.minimumCount}، سماح: ${stats.graceCount}، فات: ${stats.missedCount} من أصل ${stats.totalScheduled}).")
                    if (!stats.bestWeekday.isNullOrBlank()) {
                        append(" أفضل يوم عندك كان ${stats.bestWeekday}")
                        if (!stats.worstWeekday.isNullOrBlank()) {
                            append("، وأضعف يوم كان ${stats.worstWeekday}")
                        }
                        append(".")
                    }
                    if (stats.longestActiveStreak > 0) {
                        append(" أطول سلسلة حالية: ${stats.longestActiveStreak} أيام.")
                    }
                }

                val adj1 = if (!stats.worstWeekday.isNullOrBlank()) {
                    "في يوم ${stats.worstWeekday} خطط مسبقاً لتنفيذ النسخة الأدنى (minimum) فقط بدل التفويت."
                } else {
                    "ثبّت وقت تذكير واضح لكل عادة لتقليل الأيام الفائتة (${stats.missedCount})."
                }

                val adj2 = if (weakestHabit != null) {
                    "بسّط عادة «${weakestHabit.name}» (${weakestHabit.completionRatePercent}%) لنسخة دقيقتين حتى تستعيد الزخم."
                } else {
                    "اعتمد على النسخة الأدنى (${stats.minimumCount} هذا الأسبوع) كشبكة أمان في الأيام المزدحمة."
                }

                val adj3 = if (stats.lowEnergyCount >= stats.highEnergyCount && stats.lowEnergyCount > 0) {
                    "ملاحظة طاقة: سجلت طاقة منخفضة ${stats.lowEnergyCount} مرات؛ انقل العادات الأثقل لوقت طاقتك الأعلى."
                } else {
                    "احتفل باستقرار السلسلة وحافظ على قاعدة «لا تفوّت يومين متتاليين»."
                }

                val stack = if (strongestHabit != null && weakestHabit != null && strongestHabit.name != weakestHabit.name) {
                    "اربط عادة «${weakestHabit.name}» مباشرة بعد عادة «${strongestHabit.name}» (${strongestHabit.completionRatePercent}%) للاستفادة من زخمها."
                } else {
                    "اربط عادة جديدة صغيرة بعد روتينك الصباحي الثابت عشان تتم تلقائياً."
                }

                WeeklyReviewResult(
                    headline = headline,
                    summary = summary,
                    adjustments = listOf(adj1, adj2, adj3),
                    habitStackRecommendation = stack,
                    groundedStats = grounded
                )
            }

            AiLanguage.ENGLISH -> {
                val headline = when {
                    stats.completionRatePercent >= 80 -> "Strong week — ${stats.completionRatePercent}% consistency"
                    stats.completionRatePercent >= 50 -> "Steady week — ${stats.completionRatePercent}% completed"
                    else -> "Reset week — lean on your 2-minute minimums"
                }

                val summary = buildString {
                    append("From ${stats.weekStartDate} to ${stats.weekEndDate}, you hit ${stats.completionRatePercent}% ")
                    append("(full: ${stats.fullCount}, minimum: ${stats.minimumCount}, grace: ${stats.graceCount}, missed: ${stats.missedCount} out of ${stats.totalScheduled}).")
                    if (!stats.bestWeekday.isNullOrBlank()) {
                        append(" Best weekday: ${stats.bestWeekday}")
                        if (!stats.worstWeekday.isNullOrBlank()) {
                            append("; toughest weekday: ${stats.worstWeekday}")
                        }
                        append(".")
                    }
                    if (stats.longestActiveStreak > 0) {
                        append(" Longest active streak: ${stats.longestActiveStreak} days.")
                    }
                }

                val adj1 = if (!stats.worstWeekday.isNullOrBlank()) {
                    "Pre-commit to minimum-only mode on ${stats.worstWeekday} instead of skipping."
                } else {
                    "Add or tighten reminders to cut down missed slots (${stats.missedCount} this week)."
                }

                val adj2 = if (weakestHabit != null) {
                    "Shrink '${weakestHabit.name}' (${weakestHabit.completionRatePercent}%) to a 2-minute win next week."
                } else {
                    "Keep using minimum wins (${stats.minimumCount} logged) to protect momentum on busy days."
                }

                val adj3 = if (stats.lowEnergyCount >= stats.highEnergyCount && stats.lowEnergyCount > 0) {
                    "You logged low energy ${stats.lowEnergyCount} times — move harder habits to higher-energy hours."
                } else {
                    "Protect your streak with the Never-Miss-Twice rule whenever life gets hectic."
                }

                val stack = if (strongestHabit != null && weakestHabit != null && strongestHabit.name != weakestHabit.name) {
                    "Stack '${weakestHabit.name}' immediately after '${strongestHabit.name}' (${strongestHabit.completionRatePercent}%)."
                } else {
                    "Attach one tiny habit right after a rock-solid daily cue like brushing your teeth."
                }

                WeeklyReviewResult(
                    headline = headline,
                    summary = summary,
                    adjustments = listOf(adj1, adj2, adj3),
                    habitStackRecommendation = stack,
                    groundedStats = grounded
                )
            }
        }
    }

    fun generateRecoveryPlan(
        habit: HabitSnapshot,
        missedDays: Int,
        energyLevel: String,
        language: AiLanguage
    ): RecoveryPlan {
        val energy = energyLevel.lowercase().trim()
        val isLow = energy == "low"
        val isHigh = energy == "high"
        val safeMinimum = habit.minimum?.takeIf { it.isNotBlank() }

        return when (language) {
            AiLanguage.ARABIC -> when {
                isLow -> RecoveryPlan(
                    title = "طاقتك قليلة اليوم؟ ولا يهمك",
                    message = "يوم واحد أو $missedDays أيام فائتة ما تمسحش تعبك. اليوم هدفنا فقط إننا ما نفوّتش يومين ورا بعض.",
                    microStep = safeMinimum ?: "دقيقة واحدة خفيفة جداً من «${habit.name}» وبعدها راحة.",
                    suggestedStatus = "minimum",
                    tone = "gentle"
                )
                isHigh -> RecoveryPlan(
                    title = "فرصة مثالية للعودة القوية",
                    message = "طاقتك عالية النهاردة! ابدأ بالحد الأدنى عشان تكسر الجمود، ولو حسيت بحماس كمّل الهدف الكامل.",
                    microStep = "شغّل مؤقت دقيقتين لـ «${habit.name}» وابدأ فوراً.",
                    suggestedStatus = "full",
                    tone = "energizing"
                )
                else -> RecoveryPlan(
                    title = "لا تفوّت يومين متتاليين",
                    message = "عودة سريعة لـ «${habit.name}» تحافظ على هويتك واستمراريتك بدون أي ضغط.",
                    microStep = safeMinimum ?: "نفّذ دقيقتين فقط من «${habit.name}» اليوم.",
                    suggestedStatus = "minimum",
                    tone = "gentle"
                )
            }

            AiLanguage.ENGLISH -> when {
                isLow -> RecoveryPlan(
                    title = "Low energy? Keep it tiny",
                    message = "Missing ${missedDays.coerceAtLeast(1)} day(s) doesn't erase your progress. Today is just about staying on the board.",
                    microStep = safeMinimum ?: "Do 1 gentle minute of '${habit.name}', then stop guilt-free.",
                    suggestedStatus = "minimum",
                    tone = "gentle"
                )
                isHigh -> RecoveryPlan(
                    title = "Great moment for a comeback",
                    message = "Your energy is high! Start with the 2-minute version to spark momentum and ride into the full habit.",
                    microStep = "Start the 2-minute timer for '${habit.name}' right now.",
                    suggestedStatus = "full",
                    tone = "energizing"
                )
                else -> RecoveryPlan(
                    title = "Never Miss Twice",
                    message = "One quick comeback on '${habit.name}' protects your streak with zero stress.",
                    microStep = safeMinimum ?: "Complete just 2 minutes of '${habit.name}' today.",
                    suggestedStatus = "minimum",
                    tone = "gentle"
                )
            }
        }
    }

    private fun matchesAny(text: String, vararg keywords: String): Boolean =
        keywords.any { text.contains(it) }
}
