package com.tebfi2min.onepercent.ai

import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put
import kotlinx.serialization.json.putJsonObject

/**
 * Builds language-aware prompts and structured JSON response schemas for Gemini API.
 * Strictly forbids inventing numbers in weekly reviews.
 */
object GeminiPromptBuilder {

    fun systemInstruction(language: AiLanguage): String = when (language) {
        AiLanguage.ARABIC -> """
            أنت مدرّب عادات عملي ولطيف داخل تطبيق "انضباط / ١٪ أفضل" (1 Percent Better).
            أجب دائماً باللغة العربية الطبيعية والواضحة (أسلوب قريب وسهل يجمع بين الفصحى البسيطة واللهجة المصرية الودودة).
            التزم بإرجاع JSON صحيح فقط مطابق للمخطط المطلوب بدون أي نصوص أو علامات إضافية.
            لا تخترع أي أرقام أو إحصائيات غير موجودة في البيانات المرسلة لك.
        """.trimIndent()

        AiLanguage.ENGLISH -> """
            You are a practical, encouraging habit coach inside the "1 Percent Better" app.
            Always respond in clear, concise, warm English.
            Return ONLY valid JSON matching the requested schema with no extra prose.
            Never invent numbers or statistics that were not provided in the input.
        """.trimIndent()
    }

    fun buildHabitGeneratorRequest(
        goal: String,
        preferredTime: String?,
        existingHabits: List<String>,
        language: AiLanguage
    ): JsonObject {
        val userPrompt = when (language) {
            AiLanguage.ARABIC -> buildString {
                appendLine("الهدف من المستخدم: ${goal.trim()}")
                if (!preferredTime.isNullOrBlank()) {
                    appendLine("الوقت المفضل: ${preferredTime.trim()}")
                }
                if (existingHabits.isNotEmpty()) {
                    appendLine("عادات موجودة بالفعل (تجنب التكرار وممكن تربط بها كـ anchor): ${existingHabits.joinToString("، ")}")
                }
                appendLine("صمّم عادة واحدة عملية بأسلوب العادات الذرية (نسخة دقيقتين كحد أدنى، هدف كامل، رابط بعد عادة موجودة، وقت تذكير HH:mm بنظام 24 ساعة أو null، تصنيف مناسب، ونصيحة لأول يوم).")
            }

            AiLanguage.ENGLISH -> buildString {
                appendLine("User goal: ${goal.trim()}")
                if (!preferredTime.isNullOrBlank()) {
                    appendLine("Preferred time: ${preferredTime.trim()}")
                }
                if (existingHabits.isNotEmpty()) {
                    appendLine("Existing habits (avoid duplicates; can use as anchor): ${existingHabits.joinToString(", ")}")
                }
                appendLine("Design ONE practical habit using the Atomic Habits framework: short name, 2-minute minimum version, full target, 'After I...' anchor cue, schedule ('daily', 'weekdays', 'weekends', or '3x_week'), grace_per_week (0-3), reminder HH:mm (24h) or null, category, and a concise first_day_tip.")
            }
        }

        val schema = buildJsonObject {
            put("type", "OBJECT")
            putJsonObject("properties") {
                put("name", stringSchema())
                put("minimum", stringSchema())
                put("target", stringSchema())
                put("anchor", stringSchema())
                put("schedule", stringSchema())
                put("grace_per_week", buildJsonObject { put("type", "INTEGER") })
                put("reminder", buildJsonObject {
                    put("type", "STRING")
                    put("nullable", true)
                })
                put("category", stringSchema())
                put("first_day_tip", stringSchema())
            }
            put("required", buildJsonArray {
                listOf("name", "minimum", "target", "anchor", "schedule", "grace_per_week", "category", "first_day_tip")
                    .forEach { add(JsonPrimitive(it)) }
            })
        }

        return wrapGenerateContentRequest(language, userPrompt, schema, temperature = 0.6)
    }

    fun buildShrinkHabitRequest(
        habit: HabitSnapshot,
        completionRatePercent: Int,
        blockerNote: String?,
        language: AiLanguage
    ): JsonObject {
        val userPrompt = when (language) {
            AiLanguage.ARABIC -> buildString {
                appendLine("العادة التي يواجه المستخدم صعوبة فيها:")
                appendLine("- الاسم: ${habit.name}")
                appendLine("- الحد الأدنى الحالي: ${habit.minimum ?: "غير محدد"}")
                appendLine("- الهدف الكامل: ${habit.target ?: "غير محدد"}")
                appendLine("- الرابط الحالي (Anchor): ${habit.anchor ?: "غير محدد"}")
                appendLine("- نسبة الالتزام الحقيقية: $completionRatePercent%")
                if (!blockerNote.isNullOrBlank()) {
                    appendLine("- ملاحظة العائق من المستخدم: ${blockerNote.trim()}")
                }
                appendLine("اقترح بالضبط 3 بدائل أسهل جداً (تأخذ دقيقتين أو أقل) مع label و minimum و why_it_works، و improved_anchor أفضل، ورسالة encouragement قصيرة.")
            }

            AiLanguage.ENGLISH -> buildString {
                appendLine("Habit the user is struggling with:")
                appendLine("- Name: ${habit.name}")
                appendLine("- Current minimum: ${habit.minimum ?: "not set"}")
                appendLine("- Full target: ${habit.target ?: "not set"}")
                appendLine("- Current anchor: ${habit.anchor ?: "not set"}")
                appendLine("- Real completion rate: $completionRatePercent%")
                if (!blockerNote.isNullOrBlank()) {
                    appendLine("- Blocker note: ${blockerNote.trim()}")
                }
                appendLine("Return EXACTLY 3 ultra-easy 2-minute minimum variations (each with label, minimum, why_it_works), an improved_anchor cue, and a short encouragement line.")
            }
        }

        val variationSchema = buildJsonObject {
            put("type", "OBJECT")
            putJsonObject("properties") {
                put("label", stringSchema())
                put("minimum", stringSchema())
                put("why_it_works", stringSchema())
            }
            put("required", buildJsonArray {
                listOf("label", "minimum", "why_it_works").forEach { add(JsonPrimitive(it)) }
            })
        }

        val schema = buildJsonObject {
            put("type", "OBJECT")
            putJsonObject("properties") {
                put("variations", buildJsonObject {
                    put("type", "ARRAY")
                    put("items", variationSchema)
                })
                put("improved_anchor", stringSchema())
                put("encouragement", stringSchema())
            }
            put("required", buildJsonArray {
                listOf("variations", "improved_anchor", "encouragement").forEach { add(JsonPrimitive(it)) }
            })
        }

        return wrapGenerateContentRequest(language, userPrompt, schema, temperature = 0.65)
    }

    fun buildWeeklyReviewRequest(
        stats: WeeklyStatsSnapshot,
        language: AiLanguage
    ): JsonObject {
        val habitsBlock = if (stats.habits.isEmpty()) {
            if (language == AiLanguage.ARABIC) "لا توجد عادات مسجلة بعد." else "No habits recorded yet."
        } else {
            stats.habits.joinToString("\n") { h ->
                "- ${h.name}: ${h.completedDays}/${h.scheduledDays} (${h.completionRatePercent}%), streak=${h.currentStreak}, energy=${h.dominantEnergy ?: "unknown"}"
            }
        }

        val notesBlock = if (stats.recentNotes.isEmpty()) {
            if (language == AiLanguage.ARABIC) "لا توجد ملاحظات." else "No notes."
        } else {
            stats.recentNotes.take(10).joinToString("\n") { "- $it" }
        }

        val userPrompt = when (language) {
            AiLanguage.ARABIC -> buildString {
                appendLine("دي إحصائيات Room الحقيقية للأسبوع (${stats.weekStartDate} إلى ${stats.weekEndDate}). ممنوع منعاً باتاً اختراع أي رقم غير موجود هنا:")
                appendLine("- إجمالي المهام المجدولة: ${stats.totalScheduled}")
                appendLine("- نسبة الالتزام: ${stats.completionRatePercent}%")
                appendLine("- كامل (full): ${stats.fullCount} | أدنى (minimum): ${stats.minimumCount} | سماح (grace): ${stats.graceCount} | فات (missed): ${stats.missedCount}")
                appendLine("- أفضل يوم: ${stats.bestWeekday ?: "غير متاح"} | أضعف يوم: ${stats.worstWeekday ?: "غير متاح"}")
                appendLine("- الطاقة: عالية ${stats.highEnergyCount} | متوسطة ${stats.mediumEnergyCount} | منخفضة ${stats.lowEnergyCount}")
                appendLine("- أطول سلسلة حالية: ${stats.longestActiveStreak}")
                appendLine("تفاصيل العادات:")
                appendLine(habitsBlock)
                appendLine("آخر الملاحظات:")
                appendLine(notesBlock)
                appendLine("اعمل مراجعة أسبوعية مختصرة: headline جذاب، summary مبني على الأرقام الحقيقية فقط، بالضبط 3 تعديلات عملية في adjustments، وتوصية واحدة لربط عادتين في habit_stack_recommendation.")
            }

            AiLanguage.ENGLISH -> buildString {
                appendLine("Real Room stats for the week (${stats.weekStartDate} to ${stats.weekEndDate}). STRICT RULE: Do NOT invent any number outside these facts:")
                appendLine("- Total scheduled: ${stats.totalScheduled}")
                appendLine("- Completion rate: ${stats.completionRatePercent}%")
                appendLine("- Full: ${stats.fullCount} | Minimum: ${stats.minimumCount} | Grace: ${stats.graceCount} | Missed: ${stats.missedCount}")
                appendLine("- Best weekday: ${stats.bestWeekday ?: "n/a"} | Worst weekday: ${stats.worstWeekday ?: "n/a"}")
                appendLine("- Energy: high=${stats.highEnergyCount}, medium=${stats.mediumEnergyCount}, low=${stats.lowEnergyCount}")
                appendLine("- Longest active streak: ${stats.longestActiveStreak}")
                appendLine("Per-habit breakdown:")
                appendLine(habitsBlock)
                appendLine("Recent notes:")
                appendLine(notesBlock)
                appendLine("Return: concise headline, factual summary grounded ONLY in the stats above, EXACTLY 3 concrete adjustments for next week, and 1 habit_stack_recommendation.")
            }
        }

        val schema = buildJsonObject {
            put("type", "OBJECT")
            putJsonObject("properties") {
                put("headline", stringSchema())
                put("summary", stringSchema())
                put("adjustments", buildJsonObject {
                    put("type", "ARRAY")
                    put("items", stringSchema())
                })
                put("habit_stack_recommendation", stringSchema())
            }
            put("required", buildJsonArray {
                listOf("headline", "summary", "adjustments", "habit_stack_recommendation")
                    .forEach { add(JsonPrimitive(it)) }
            })
        }

        return wrapGenerateContentRequest(language, userPrompt, schema, temperature = 0.4)
    }

    fun buildRecoveryRequest(
        habit: HabitSnapshot,
        missedDays: Int,
        energyLevel: String,
        lastNote: String?,
        language: AiLanguage
    ): JsonObject {
        val normalizedEnergy = energyLevel.lowercase().trim()
        val userPrompt = when (language) {
            AiLanguage.ARABIC -> buildString {
                appendLine("المستخدم محتاج خطة عودة سريعة (قاعدة لا تفوّت يومين متتاليين):")
                appendLine("- العادة: ${habit.name}")
                appendLine("- الحد الأدنى: ${habit.minimum ?: "دقيقتين فقط"}")
                appendLine("- عدد الأيام الفائتة: $missedDays")
                appendLine("- مستوى الطاقة الحالي: $normalizedEnergy")
                if (!lastNote.isNullOrBlank()) {
                    appendLine("- آخر ملاحظة: ${lastNote.trim()}")
                }
                appendLine("اعمل بطاقة عودة قصيرة ومشجعة بدون لوم، فيها title، و message، و micro_step أقل من دقيقتين، و suggested_status واحد من (minimum أو full أو grace)، و tone واحد من (gentle أو energizing).")
            }

            AiLanguage.ENGLISH -> buildString {
                appendLine("The user needs a Never-Miss-Twice recovery card:")
                appendLine("- Habit: ${habit.name}")
                appendLine("- Minimum version: ${habit.minimum ?: "just 2 minutes"}")
                appendLine("- Missed days: $missedDays")
                appendLine("- Current energy: $normalizedEnergy")
                if (!lastNote.isNullOrBlank()) {
                    appendLine("- Last note: ${lastNote.trim()}")
                }
                appendLine("Return a short, guilt-free recovery card with title, message, micro_step (under 2 minutes), suggested_status ('minimum', 'full', or 'grace'), and tone ('gentle' or 'energizing').")
            }
        }

        val schema = buildJsonObject {
            put("type", "OBJECT")
            putJsonObject("properties") {
                put("title", stringSchema())
                put("message", stringSchema())
                put("micro_step", stringSchema())
                put("suggested_status", stringSchema())
                put("tone", stringSchema())
            }
            put("required", buildJsonArray {
                listOf("title", "message", "micro_step", "suggested_status", "tone")
                    .forEach { add(JsonPrimitive(it)) }
            })
        }

        return wrapGenerateContentRequest(language, userPrompt, schema, temperature = 0.55)
    }

    fun buildPingRequest(): JsonObject = buildJsonObject {
        put("contents", buildJsonArray {
            add(buildJsonObject {
                put("role", "user")
                put("parts", buildJsonArray {
                    add(buildJsonObject {
                        put("text", "Reply with JSON {\"ok\": true}.")
                    })
                })
            })
        })
        putJsonObject("generationConfig") {
            put("responseMimeType", "application/json")
            put("temperature", 0.0)
            put("maxOutputTokens", 32)
        }
    }

    private fun wrapGenerateContentRequest(
        language: AiLanguage,
        userPrompt: String,
        responseSchema: JsonObject,
        temperature: Double
    ): JsonObject = buildJsonObject {
        putJsonObject("systemInstruction") {
            put("parts", buildJsonArray {
                add(buildJsonObject {
                    put("text", systemInstruction(language))
                })
            })
        }
        put("contents", buildJsonArray {
            add(buildJsonObject {
                put("role", "user")
                put("parts", buildJsonArray {
                    add(buildJsonObject {
                        put("text", userPrompt)
                    })
                })
            })
        })
        putJsonObject("generationConfig") {
            put("responseMimeType", "application/json")
            put("responseSchema", responseSchema)
            put("temperature", temperature)
        }
    }

    private fun stringSchema(): JsonObject = buildJsonObject {
        put("type", "STRING")
    }
}
