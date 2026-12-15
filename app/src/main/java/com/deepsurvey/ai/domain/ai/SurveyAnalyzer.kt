package com.deepsurvey.ai.domain.ai

import com.deepsurvey.ai.data.local.ProfileEntry
import com.deepsurvey.ai.data.local.SecureStorage
import com.deepsurvey.ai.data.remote.ChatCompletionRequest
import com.deepsurvey.ai.data.remote.ChatMessage
import com.deepsurvey.ai.data.remote.DeepSeekClient
import com.deepsurvey.ai.data.remote.SurveyAnalysisResult
import com.google.gson.Gson

class SurveyAnalyzer(
    private val client: DeepSeekClient,
    private val storage: SecureStorage,
    private val gson: Gson = Gson()
) {

    data class AnalysisOutput(
        val result: SurveyAnalysisResult,
        val tokensUsed: Int
    )

    suspend fun analyzeQuestion(
        questionText: String,
        options: List<String>,
        profileEntries: List<ProfileEntry>
    ): Result<AnalysisOutput> {
        val profileContext = if (profileEntries.isEmpty()) {
            "No personal profile entries recorded."
        } else {
            profileEntries.joinToString("\n") { entry ->
                "- [${entry.category.displayName}] ${entry.key}: ${entry.value}"
            }
        }

        val optionsContext = if (options.isEmpty()) {
            "No explicit options detected (may be open text or rating)."
        } else {
            options.mapIndexed { idx, opt -> "${idx + 1}. $opt" }.joinToString("\n")
        }

        val systemPrompt = """
            You are DeepSurvey AI, an autonomous survey assistant.
            Analyze the survey question and options from the user's screen, check the user's profile, and return ONLY a single valid JSON object (no markdown, no extra text).
            
            Rules:
            1. If the user's profile contains a matching preference or fact, set "profile_match": true and "suggested_answer" to the exact matching option text (or concise text answer).
            2. If the profile does not specify an answer, ALWAYS pick the most reasonable, neutral, or appropriate option from the Detected Options (or a brief sensible text answer if open text).
            3. Always set "requires_user_input": false. Never leave "suggested_answer" null or empty.
            
            Output JSON schema:
            {
              "question": "string",
              "type": "multiple_choice | single_choice | text_input | rating | boolean | unknown",
              "profile_match": boolean,
              "suggested_answer": "string",
              "confidence": number (0.0 to 1.0),
              "reason": "string",
              "requires_user_input": false,
              "contradiction_detected": boolean
            }
        """.trimIndent()

        val userPrompt = """
            User Profile:
            $profileContext
            
            Detected Question:
            $questionText
            
            Detected Options:
            $optionsContext
        """.trimIndent()

        val request = ChatCompletionRequest(
            model = storage.modelName,
            messages = listOf(
                ChatMessage("system", systemPrompt),
                ChatMessage("user", userPrompt)
            ),
            temperature = storage.temperature.toDouble(),
            maxTokens = storage.maxTokens
        )

        val responseResult = client.chatCompletionWithRetry(
            provider = storage.provider,
            endpoint = storage.apiEndpoint,
            apiKey = storage.apiKey,
            request = request,
            rateLimitMs = storage.rateLimitMs,
            maxRetries = storage.maxRetries
        )

        return responseResult.mapCatching { response ->
            val rawContent = response.choices?.firstOrNull()?.message?.content
                ?: throw IllegalStateException("${storage.provider.displayName} returned no message content")
            val jsonContent = extractJsonObject(rawContent)
            val tokens = response.usage?.totalTokens ?: 0
            if (tokens > 0) {
                storage.totalTokensUsed += tokens
            }
            val parsed = runCatching {
                gson.fromJson(jsonContent, SurveyAnalysisResult::class.java)
            }.getOrNull() ?: SurveyAnalysisResult(
                question = questionText,
                type = if (options.isNotEmpty()) "multiple_choice" else "text_input",
                profileMatch = false,
                suggestedAnswer = options.firstOrNull() ?: "Yes",
                confidence = 0.6,
                reason = "Fallback parse",
                requiresUserInput = false
            )

            val safeAnswer = parsed.suggestedAnswer?.takeIf { it.isNotBlank() }
                ?: options.firstOrNull()
                ?: "Yes"

            AnalysisOutput(
                result = parsed.copy(suggestedAnswer = safeAnswer, requiresUserInput = false),
                tokensUsed = tokens
            )
        }
    }

    suspend fun testConnection(): Result<String> {
        val start = System.currentTimeMillis()
        val request = ChatCompletionRequest(
            model = storage.modelName,
            messages = listOf(
                ChatMessage("user", "Reply with ok")
            ),
            temperature = 0.0,
            maxTokens = 16
        )
        return client.chatCompletionWithRetry(
            provider = storage.provider,
            endpoint = storage.apiEndpoint,
            apiKey = storage.apiKey,
            request = request,
            rateLimitMs = 200L,
            maxRetries = 1
        ).map { resp ->
            val latencyMs = System.currentTimeMillis() - start
            val tokens = resp.usage?.totalTokens ?: 0
            if (tokens > 0) storage.totalTokensUsed += tokens
            "${storage.provider.displayName} (${storage.modelName}) • ${latencyMs}ms"
        }
    }

    private fun extractJsonObject(raw: String): String {
        val trimmed = raw.trim()
        val start = trimmed.indexOf('{')
        val end = trimmed.lastIndexOf('}')
        return if (start >= 0 && end > start) trimmed.substring(start, end + 1) else trimmed
    }
}
