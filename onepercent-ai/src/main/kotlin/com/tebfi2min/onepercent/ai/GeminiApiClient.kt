package com.tebfi2min.onepercent.ai

import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import java.io.IOException
import java.net.SocketTimeoutException
import java.net.URLEncoder
import java.nio.charset.StandardCharsets
import java.util.concurrent.TimeUnit

/**
 * Lightweight OkHttp client for the Gemini REST API (`generateContent`).
 * Sends the API key in the `x-goog-api-key` header (never in URL query parameters).
 */
class GeminiApiClient(
    private val baseUrl: String = AiDefaults.BASE_URL,
    private val httpClient: OkHttpClient = defaultHttpClient(),
    private val maxRetries: Int = AiDefaults.MAX_RETRIES,
    private val initialBackoffMs: Long = AiDefaults.INITIAL_RETRY_BACKOFF_MS,
    private val clockMs: () -> Long = System::currentTimeMillis
) {
    private val jsonMediaType = "application/json; charset=utf-8".toMediaType()
    private val compactJson = Json { encodeDefaults = true }

    /**
     * Posts a structured `generateContent` payload and returns the raw response JSON envelope.
     * Retries transient errors (HTTP 429, 5xx, timeouts) with exponential backoff.
     */
    suspend fun generateContent(
        apiKey: String,
        model: String,
        body: JsonObject
    ): Result<String> = withContext(Dispatchers.IO) {
        val cleanedKey = apiKey.trim()
        if (cleanedKey.isEmpty()) {
            return@withContext Result.failure(AiException(AiError.MissingApiKey))
        }
        val cleanedModel = model.trim().ifEmpty { AiDefaults.DEFAULT_MODEL }
        val encodedModel = URLEncoder.encode(cleanedModel, StandardCharsets.UTF_8.name())
        val url = "${baseUrl.trimEnd('/')}/models/$encodedModel:generateContent"
        val jsonPayload = compactJson.encodeToString(JsonObject.serializer(), body)

        var lastError: AiError? = null
        val totalAttempts = maxRetries.coerceAtLeast(0) + 1

        for (attempt in 0 until totalAttempts) {
            try {
                val request = Request.Builder()
                    .url(url)
                    .addHeader("x-goog-api-key", cleanedKey)
                    .addHeader("Content-Type", "application/json")
                    .post(jsonPayload.toRequestBody(jsonMediaType))
                    .build()

                httpClient.newCall(request).execute().use { response ->
                    val responseBody = response.body?.string().orEmpty()
                    if (response.isSuccessful) {
                        return@withContext Result.success(responseBody)
                    }
                    val apiMessage = GeminiResponseParser.extractApiErrorMessage(responseBody)
                    val mapped = mapHttpError(response.code, apiMessage)
                    lastError = mapped

                    if (isRetryable(response.code) && attempt < totalAttempts - 1) {
                        delay(initialBackoffMs * (1L shl attempt))
                    } else {
                        return@withContext Result.failure(AiException(mapped))
                    }
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: SocketTimeoutException) {
                lastError = AiError.NetworkError("Request timed out: ${e.message ?: "timeout"}")
                if (attempt < totalAttempts - 1) {
                    delay(initialBackoffMs * (1L shl attempt))
                }
            } catch (e: IOException) {
                lastError = AiError.NetworkError("Network error: ${e.message ?: "connection failed"}")
                if (attempt < totalAttempts - 1) {
                    delay(initialBackoffMs * (1L shl attempt))
                }
            }
        }

        Result.failure(AiException(lastError ?: AiError.NetworkError("Unable to reach Gemini API.")))
    }

    /**
     * Tests connectivity and API key validity for the Profile -> AI Settings button.
     */
    suspend fun testConnection(
        apiKey: String,
        model: String,
        language: AiLanguage
    ): TestConnectionResult {
        val cleanedModel = model.trim().ifEmpty { AiDefaults.DEFAULT_MODEL }
        if (apiKey.trim().isEmpty()) {
            return TestConnectionResult(
                ok = false,
                model = cleanedModel,
                latencyMs = 0L,
                message = if (language == AiLanguage.ARABIC) {
                    "أدخل مفتاح Gemini API أولاً."
                } else {
                    "Please enter your Gemini API key first."
                },
                error = AiError.MissingApiKey
            )
        }

        val start = clockMs()
        val result = generateContent(
            apiKey = apiKey,
            model = cleanedModel,
            body = GeminiPromptBuilder.buildPingRequest()
        )
        val latency = (clockMs() - start).coerceAtLeast(0L)

        return result.fold(
            onSuccess = { envelope ->
                GeminiResponseParser.parsePingOk(envelope).fold(
                    onSuccess = {
                        TestConnectionResult(
                            ok = true,
                            model = cleanedModel,
                            latencyMs = latency,
                            message = if (language == AiLanguage.ARABIC) {
                                "الاتصال ناجح مع $cleanedModel (${latency} مللي ثانية)."
                            } else {
                                "Connected to $cleanedModel (${latency} ms)."
                            }
                        )
                    },
                    onFailure = { parseThrowable ->
                        val aiError = (parseThrowable as? AiException)?.aiError
                            ?: AiError.ParseError(parseThrowable.message ?: "Invalid response")
                        TestConnectionResult(
                            ok = false,
                            model = cleanedModel,
                            latencyMs = latency,
                            message = formatErrorMessage(aiError, language),
                            error = aiError
                        )
                    }
                )
            },
            onFailure = { throwable ->
                val aiError = (throwable as? AiException)?.aiError
                    ?: AiError.NetworkError(throwable.message ?: "Unknown error")
                TestConnectionResult(
                    ok = false,
                    model = cleanedModel,
                    latencyMs = latency,
                    message = formatErrorMessage(aiError, language),
                    error = aiError
                )
            }
        )
    }

    private fun isRetryable(statusCode: Int): Boolean =
        statusCode == 429 || statusCode in 500..599

    private fun mapHttpError(code: Int, message: String?): AiError = when {
        code == 401 || code == 403 -> AiError.Unauthorized(
            statusCode = code,
            message = message ?: "API key rejected (HTTP $code)."
        )
        code == 429 -> AiError.RateLimited(
            statusCode = code,
            message = message ?: "Rate limit exceeded (HTTP 429)."
        )
        code in 500..599 -> AiError.ServerError(
            statusCode = code,
            message = message ?: "Gemini server error (HTTP $code)."
        )
        else -> AiError.ClientError(
            statusCode = code,
            message = message ?: "Gemini request failed (HTTP $code)."
        )
    }

    private fun formatErrorMessage(error: AiError, language: AiLanguage): String = when (language) {
        AiLanguage.ARABIC -> when (error) {
            is AiError.MissingApiKey -> "أدخل مفتاح Gemini API أولاً."
            is AiError.Disabled -> "ميزات الذكاء الاصطناعي متوقفة في الإعدادات."
            is AiError.Unauthorized -> "مفتاح API غير صالح أو مرفوض (${error.statusCode})."
            is AiError.RateLimited -> "تم تجاوز حد الطلبات مؤقتاً (429). حاول بعد قليل."
            is AiError.ServerError -> "مشكلة مؤقتة في خادم Gemini (${error.statusCode})."
            is AiError.ClientError -> "فشل الطلب (${error.statusCode}): ${error.message}"
            is AiError.NetworkError -> "تعذّر الاتصال بالإنترنت: ${error.message}"
            is AiError.EmptyResponse -> "رجع رد فاضي من Gemini."
            is AiError.ParseError -> "تعذّر قراءة رد Gemini."
        }

        AiLanguage.ENGLISH -> error.message
    }

    companion object {
        fun defaultHttpClient(): OkHttpClient = OkHttpClient.Builder()
            .connectTimeout(AiDefaults.CONNECT_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .readTimeout(AiDefaults.READ_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .callTimeout(AiDefaults.CALL_TIMEOUT_SECONDS, TimeUnit.SECONDS)
            .build()
    }
}
