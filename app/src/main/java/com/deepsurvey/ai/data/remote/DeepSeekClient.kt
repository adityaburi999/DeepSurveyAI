package com.deepsurvey.ai.data.remote

import com.deepsurvey.ai.data.local.AiProvider
import com.google.gson.Gson
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.OkHttpClient
import okhttp3.Request
import okhttp3.RequestBody.Companion.toRequestBody
import okhttp3.logging.HttpLoggingInterceptor
import java.io.IOException
import java.util.concurrent.TimeUnit

class DeepSeekClient(private val gson: Gson = Gson()) {

    private val rateLimitMutex = Mutex()
    private var lastRequestTimeMs = 0L

    private val okHttpClient: OkHttpClient by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(45, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .addInterceptor(logging)
            .build()
    }

    /**
     * Resolves the full chat/completions URL for any provider (DeepSeek, Azure AI Foundry, OpenAI, OpenRouter, Gemini, Groq, Custom).
     */
    private fun resolveTargetUrl(provider: AiProvider, endpoint: String): String {
        val trimmed = endpoint.trim()
        if (trimmed.contains("chat/completions")) {
            return trimmed
        }
        val base = if (trimmed.endsWith("/")) trimmed else "$trimmed/"
        return "${base}chat/completions"
    }

    /**
     * Executes a chat completion with configurable rate limiting and exponential backoff retry.
     */
    suspend fun chatCompletionWithRetry(
        provider: AiProvider,
        endpoint: String,
        apiKey: String,
        request: ChatCompletionRequest,
        rateLimitMs: Long = 1000L,
        maxRetries: Int = 3
    ): Result<ChatCompletionResponse> {
        if (apiKey.isBlank()) {
            return Result.failure(IllegalStateException("${provider.displayName} API key is not configured"))
        }

        val targetUrl = resolveTargetUrl(provider, endpoint)
        val jsonPayload = gson.toJson(request)
        val mediaType = "application/json; charset=utf-8".toMediaType()

        var attempt = 0
        var backoffMs = 1000L

        while (true) {
            rateLimitMutex.withLock {
                val elapsed = System.currentTimeMillis() - lastRequestTimeMs
                if (elapsed < rateLimitMs) {
                    delay(rateLimitMs - elapsed)
                }
                lastRequestTimeMs = System.currentTimeMillis()
            }

            try {
                val httpRequestBuilder = Request.Builder()
                    .url(targetUrl)
                    .post(jsonPayload.toRequestBody(mediaType))
                    .header("Content-Type", "application/json")

                if (provider.usesApiKeyHeader) {
                    httpRequestBuilder.header("api-key", apiKey)
                } else {
                    httpRequestBuilder.header("Authorization", "Bearer $apiKey")
                }

                if (provider == AiProvider.OPENROUTER) {
                    httpRequestBuilder.header("HTTP-Referer", "https://github.com/adityaburi999/DeepSurveyAI")
                    httpRequestBuilder.header("X-Title", "DeepSurvey AI")
                }

                val response = withContext(Dispatchers.IO) {
                    okHttpClient.newCall(httpRequestBuilder.build()).execute()
                }

                response.use { resp ->
                    val bodyStr = resp.body?.string().orEmpty()
                    if (resp.isSuccessful) {
                        val parsed = gson.fromJson(bodyStr, ChatCompletionResponse::class.java)
                            ?: return Result.failure(IOException("Empty response body from ${provider.displayName}"))
                        return Result.success(parsed)
                    }

                    val code = resp.code
                    val retryable = code == 429 || code in 500..599
                    if (!retryable || attempt >= maxRetries) {
                        return Result.failure(IOException("${provider.displayName} HTTP $code: ${bodyStr.take(300)}"))
                    }
                }
            } catch (e: IOException) {
                if (attempt >= maxRetries) {
                    return Result.failure(e)
                }
            } catch (e: IllegalArgumentException) {
                return Result.failure(IllegalArgumentException("Invalid endpoint URL: $targetUrl", e))
            }

            attempt++
            delay(backoffMs)
            backoffMs *= 2
        }
    }
}
