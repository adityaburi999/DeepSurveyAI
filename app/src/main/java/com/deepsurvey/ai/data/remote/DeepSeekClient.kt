package com.deepsurvey.ai.data.remote

import kotlinx.coroutines.delay
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import okhttp3.OkHttpClient
import okhttp3.logging.HttpLoggingInterceptor
import retrofit2.Response
import retrofit2.Retrofit
import retrofit2.converter.gson.GsonConverterFactory
import java.io.IOException
import java.util.concurrent.TimeUnit

class DeepSeekClient {

    private val rateLimitMutex = Mutex()
    private var lastRequestTimeMs = 0L
    private val minIntervalMs = 1000L // Rate limit: max 1 request/sec to keep API costs low

    private val okHttpClient: OkHttpClient by lazy {
        val logging = HttpLoggingInterceptor().apply {
            level = HttpLoggingInterceptor.Level.BASIC
        }
        OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(30, TimeUnit.SECONDS)
            .writeTimeout(15, TimeUnit.SECONDS)
            .addInterceptor(logging)
            .build()
    }

    private fun buildApi(baseUrl: String): DeepSeekApi {
        val normalized = if (baseUrl.endsWith("/")) baseUrl else "$baseUrl/"
        return Retrofit.Builder()
            .baseUrl(normalized)
            .client(okHttpClient)
            .addConverterFactory(GsonConverterFactory.create())
            .build()
            .create(DeepSeekApi::class.java)
    }

    /**
     * Executes a chat completion with rate limiting and exponential backoff retry.
     */
    suspend fun chatCompletionWithRetry(
        endpoint: String,
        apiKey: String,
        request: ChatCompletionRequest,
        maxRetries: Int = 3
    ): Result<ChatCompletionResponse> {
        if (apiKey.isBlank()) {
            return Result.failure(IllegalStateException("DeepSeek API key is not configured"))
        }

        val api = try {
            buildApi(endpoint)
        } catch (e: IllegalArgumentException) {
            return Result.failure(IllegalArgumentException("Invalid API endpoint: $endpoint", e))
        }

        var attempt = 0
        var backoffMs = 1000L

        while (true) {
            rateLimitMutex.withLock {
                val elapsed = System.currentTimeMillis() - lastRequestTimeMs
                if (elapsed < minIntervalMs) {
                    delay(minIntervalMs - elapsed)
                }
                lastRequestTimeMs = System.currentTimeMillis()
            }

            try {
                val response: Response<ChatCompletionResponse> = api.createChatCompletion(
                    authorization = "Bearer $apiKey",
                    request = request
                )

                if (response.isSuccessful) {
                    val body = response.body()
                    if (body != null) {
                        return Result.success(body)
                    }
                    return Result.failure(IOException("Empty response body from DeepSeek"))
                }

                val code = response.code()
                val errBody = response.errorBody()?.string().orEmpty()
                val retryable = code == 429 || code in 500..599
                if (!retryable || attempt >= maxRetries) {
                    return Result.failure(IOException("DeepSeek HTTP $code: $errBody"))
                }
            } catch (e: IOException) {
                if (attempt >= maxRetries) {
                    return Result.failure(e)
                }
            }

            attempt++
            delay(backoffMs)
            backoffMs *= 2
        }
    }
}
