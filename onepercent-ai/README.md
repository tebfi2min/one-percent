# One Percent Better (انضباط) v2.0.0 — Gemini AI Module (`ai/`)

Production-ready, drop-in **Gemini API AI Integration** module for `com.tebfi2min.onepercent`, built by **أحمد Antigravity 4**.

## Security Guarantees
- **Zero hardcoded API keys** anywhere in code, tests, or resources.
- API key is transmitted in the `x-goog-api-key` HTTP header (never in URL query parameters).
- Drop-in Android Keystore storage via `android-integration/EncryptedAiSettingsStore.kt` (`EncryptedSharedPreferences`, AES-256-GCM).

## Structure
```
src/main/kotlin/com/tebfi2min/onepercent/ai/
├── AiModels.kt                # Models, error hierarchy, AiResult, AiInsightRecord (matches `ai_insights`)
├── AiContracts.kt             # AiDefaults, AiSettingsStore, AiInsightCache + in-memory adapters
├── GeminiPromptBuilder.kt     # Arabic/English prompts & structured JSON responseSchema
├── GeminiResponseParser.kt    # Envelope parser, markdown fence stripping, sanitization & validation
├── GeminiApiClient.kt         # OkHttp REST client, timeouts, exponential backoff retries, testConnection()
├── OfflineRuleBasedCoach.kt   # Deterministic Arabic/English fallback coach (never invents stats)
└── HabitAiService.kt          # High-level orchestrator with TTL caching + graceful fallback

android-integration/
└── EncryptedAiSettingsStore.kt  # Drop into Android `app` module (needs security-crypto)

src/test/kotlin/com/tebfi2min/onepercent/ai/
├── GeminiResponseParserTest.kt
├── OfflineRuleBasedCoachTest.kt
├── PromptBuilderTest.kt
└── HabitAiServiceTest.kt      # MockWebServer tests for retry, 401, cache hit, fallback & testConnection
```

## Features Covered
1. **Smart Habit Generator** (`generateHabit`) — goal in Arabic/English → `name`, 2-min `minimum`, `target`, `anchor`, `schedule`, `grace_per_week`, `reminder`, `category`, `first_day_tip`.
2. **AI Habit Breakdown / Shrinker** (`shrinkHabit`) — 3 easier 2-minute variations + improved anchor + encouragement.
3. **AI Weekly Coach & Review** (`generateWeeklyReview`) — grounded strictly in real Room `WeeklyStatsSnapshot` (verified `groundedStats` always echoed from input).
4. **Never-Miss-Twice Recovery Card** (`generateRecoveryPlan`) — energy-aware recovery micro-step (`low` / `medium` / `high`).
5. **Test Connection** (`testConnection`) — latency & localized status message for Profile → AI Settings.

## Android App Integration
Copy `src/main/kotlin/com/tebfi2min/onepercent/ai/*.kt` and `android-integration/EncryptedAiSettingsStore.kt` into `app/src/main/java/com/tebfi2min/onepercent/ai/`.

Required Gradle dependencies:
```kotlin
implementation("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.8.1")
implementation("org.jetbrains.kotlinx:kotlinx-serialization-json:1.6.3")
implementation("com.squareup.okhttp3:okhttp:4.12.0")
implementation("androidx.security:security-crypto:1.1.0-alpha06")
```

Also ensure the Kotlin Serialization plugin is enabled:
```kotlin
plugins {
    kotlin("plugin.serialization")
}
```

### Wiring Room `ai_insights` Cache
Implement `AiInsightCache` around the Room DAO for table `ai_insights` (`id`, `kind`, `content_json`, `created_at`). Pass it into `HabitAiService(settingsStore, cache = roomAiInsightCache)`.

### How Users Add Their Gemini API Key
1. Open **Profile & Settings (`الملف الشخصي`) → AI Settings (`إعدادات الذكاء الاصطناعي`)**.
2. Paste your personal Gemini API key (stored encrypted on device via Android Keystore).
3. Keep default model `gemini-2.5-flash` (or edit to `gemini-2.5-flash-lite` / `gemini-2.0-flash`).
4. Tap **Test Connection (`اختبار الاتصال`)**.
5. If no key is entered or the device is offline, all 4 features automatically use `OfflineRuleBasedCoach` with `source = AiSource.OFFLINE_FALLBACK`.

## Build & Test
```bash
gradle test
```
