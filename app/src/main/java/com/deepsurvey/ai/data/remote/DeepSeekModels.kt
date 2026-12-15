package com.deepsurvey.ai.data.remote

import com.google.gson.annotations.SerializedName

data class ChatCompletionRequest(
    val model: String,
    val messages: List<ChatMessage>,
    val temperature: Double = 0.2,
    @SerializedName("max_tokens") val maxTokens: Int = 512,
    @SerializedName("response_format") val responseFormat: ResponseFormat? = ResponseFormat("json_object")
)

data class ResponseFormat(
    val type: String
)

data class ChatMessage(
    val role: String,
    val content: String
)

data class ChatCompletionResponse(
    val id: String?,
    val choices: List<Choice>?,
    val usage: Usage?
)

data class Choice(
    val index: Int,
    val message: ChatMessage?,
    @SerializedName("finish_reason") val finishReason: String?
)

data class Usage(
    @SerializedName("prompt_tokens") val promptTokens: Int = 0,
    @SerializedName("completion_tokens") val completionTokens: Int = 0,
    @SerializedName("total_tokens") val totalTokens: Int = 0
)

/**
 * Structured JSON output returned by DeepSeek for a survey question.
 */
data class SurveyAnalysisResult(
    val question: String = "",
    val type: String = "unknown", // multiple_choice, single_choice, text_input, rating, boolean, unknown
    @SerializedName("profile_match") val profileMatch: Boolean = false,
    @SerializedName("suggested_answer") val suggestedAnswer: String? = null,
    val confidence: Double = 0.0,
    val reason: String = "",
    @SerializedName("requires_user_input") val requiresUserInput: Boolean = false,
    @SerializedName("contradiction_detected") val contradictionDetected: Boolean = false
)
