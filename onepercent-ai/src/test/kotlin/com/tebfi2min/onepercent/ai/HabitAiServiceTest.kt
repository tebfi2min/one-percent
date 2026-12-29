package com.tebfi2min.onepercent.ai

import kotlinx.coroutines.test.runTest
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class HabitAiServiceTest {

    private lateinit var server: MockWebServer

    @Before
    fun setUp() {
        server = MockWebServer()
        server.start()
    }

    @After
    fun tearDown() {
        server.shutdown()
    }

    private fun envelope(innerJson: String): String {
        val escaped = innerJson
            .replace("\\", "\\\\")
            .replace("\"", "\\\"")
            .replace("\n", "\\n")
        return """{"candidates":[{"content":{"parts":[{"text":"$escaped"}]}}]}"""
    }

    private fun client(maxRetries: Int = 1): GeminiApiClient = GeminiApiClient(
        baseUrl = server.url("/v1beta").toString(),
        maxRetries = maxRetries,
        initialBackoffMs = 1L
    )

    @Test
    fun missingApiKey_returnsOfflineFallbackWithoutNetworkCall() = runTest {
        val service = HabitAiService(
            settingsStore = InMemoryAiSettingsStore(AiSettings(apiKey = "")),
            apiClient = client(),
            cache = InMemoryAiInsightCache()
        )

        val result = service.generateHabit("أريد تحسين لياقتي")
        assertEquals(AiSource.OFFLINE_FALLBACK, result.source)
        assertEquals(AiError.MissingApiKey, result.fallbackReason)
        assertEquals(0, server.requestCount)
    }

    @Test
    fun validGeminiResponse_sendsKeyInHeaderAndCachesResult() = runTest {
        val habitJson = """
            {
              "name": "Morning Stretch",
              "minimum": "Stretch for 2 min",
              "target": "Stretch for 10 min",
              "anchor": "After I brush my teeth",
              "schedule": "daily",
              "grace_per_week": 1,
              "reminder": "07:15",
              "category": "health",
              "first_day_tip": "Place your mat beside your bed."
            }
        """.trimIndent()
        server.enqueue(MockResponse().setResponseCode(200).setBody(envelope(habitJson)))

        val store = InMemoryAiSettingsStore(
            AiSettings(
                apiKey = "test-placeholder-key",
                model = "gemini-2.5-flash",
                language = AiLanguage.ENGLISH
            )
        )
        val cache = InMemoryAiInsightCache()
        val service = HabitAiService(store, client(), cache, clockMs = { 1000L })

        val first = service.generateHabit("Improve flexibility")
        assertEquals(AiSource.GEMINI, first.source)
        assertEquals("Morning Stretch", first.data.name)

        val recorded = server.takeRequest()
        assertEquals("test-placeholder-key", recorded.getHeader("x-goog-api-key"))
        assertFalse(recorded.path.orEmpty().contains("test-placeholder-key"))
        assertTrue(recorded.path.orEmpty().contains("/models/gemini-2.5-flash:generateContent"))

        // Second call within TTL hits cache and avoids network request
        val second = service.generateHabit("Improve flexibility")
        assertEquals(AiSource.CACHE, second.source)
        assertEquals("Morning Stretch", second.data.name)
        assertEquals(1, server.requestCount)
    }

    @Test
    fun rateLimit429_retriesAndSucceeds() = runTest {
        val recoveryJson = """
            {
              "title": "Back on track",
              "message": "Take one small step today.",
              "micro_step": "Read 1 paragraph.",
              "suggested_status": "minimum",
              "tone": "gentle"
            }
        """.trimIndent()
        server.enqueue(MockResponse().setResponseCode(429).setBody("""{"error":{"message":"Quota temporarily exceeded"}}"""))
        server.enqueue(MockResponse().setResponseCode(200).setBody(envelope(recoveryJson)))

        val service = HabitAiService(
            settingsStore = InMemoryAiSettingsStore(AiSettings(apiKey = "test-key", language = AiLanguage.ENGLISH)),
            apiClient = client(maxRetries = 1)
        )

        val result = service.generateRecoveryPlan(
            habit = HabitSnapshot(id = 7L, name = "Reading"),
            missedDays = 1,
            energyLevel = "low"
        )
        assertEquals(AiSource.GEMINI, result.source)
        assertEquals("Back on track", result.data.title)
        assertEquals(2, server.requestCount)
    }

    @Test
    fun unauthorized401_doesNotRetryAndFallsBackGracefully() = runTest {
        server.enqueue(MockResponse().setResponseCode(401).setBody("""{"error":{"message":"Invalid key"}}"""))

        val service = HabitAiService(
            settingsStore = InMemoryAiSettingsStore(AiSettings(apiKey = "bad-key", language = AiLanguage.ARABIC)),
            apiClient = client(maxRetries = 2)
        )

        val result = service.shrinkHabit(HabitSnapshot(id = 3L, name = "كتابة اليوميات"), 25)
        assertEquals(AiSource.OFFLINE_FALLBACK, result.source)
        assertTrue(result.fallbackReason is AiError.Unauthorized)
        assertEquals(3, result.data.variations.size)
        assertEquals(1, server.requestCount) // no pointless retry on 401
    }

    @Test
    fun testConnection_reportsSuccessAndFailure() = runTest {
        server.enqueue(MockResponse().setResponseCode(200).setBody(envelope("""{"ok":true}""")))
        server.enqueue(MockResponse().setResponseCode(403).setBody("""{"error":{"message":"Forbidden"}}"""))

        val store = InMemoryAiSettingsStore(AiSettings(apiKey = "test-key", language = AiLanguage.ARABIC))
        val service = HabitAiService(store, client(maxRetries = 0))

        val ok = service.testConnection()
        assertTrue(ok.ok)
        assertNull(ok.error)
        assertTrue(ok.message.contains("الاتصال ناجح"))

        val fail = service.testConnection()
        assertFalse(fail.ok)
        assertTrue(fail.error is AiError.Unauthorized)
    }
}
