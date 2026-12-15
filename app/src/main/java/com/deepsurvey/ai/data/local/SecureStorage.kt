package com.deepsurvey.ai.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

enum class AiProvider(
    val displayName: String,
    val defaultEndpoint: String,
    val defaultModel: String,
    val usesApiKeyHeader: Boolean = false
) {
    DEEPSEEK("DeepSeek", "https://api.deepseek.com/v1/", "deepseek-chat"),
    AZURE_FOUNDRY(
        "Azure AI Foundry",
        "https://YOUR-RESOURCE.services.ai.azure.com/models/chat/completions?api-version=2024-05-01-preview",
        "DeepSeek-R1",
        usesApiKeyHeader = true
    ),
    OPENAI("OpenAI", "https://api.openai.com/v1/", "gpt-4o-mini"),
    OPENROUTER("OpenRouter", "https://openrouter.ai/api/v1/", "deepseek/deepseek-chat"),
    GEMINI("Google Gemini", "https://generativelanguage.googleapis.com/v1beta/openai/", "gemini-2.5-flash"),
    GROQ("Groq", "https://api.groq.com/openai/v1/", "llama-3.3-70b-versatile"),
    CUSTOM("Custom (OpenAI-Compatible)", "https://api.deepseek.com/v1/", "deepseek-chat")
}

/**
 * Keystore-backed storage with non-blocking initialization and in-memory caching
 * so UI reads never block the main thread.
 */
class SecureStorage(context: Context) {

    private val appContext = context.applicationContext
    private val ioScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Volatile
    private var encryptedPrefs: SharedPreferences? = null

    // Fast unencrypted prefs for non-sensitive UI/automation settings & counters (zero Keystore lag)
    private val fastPrefs: SharedPreferences =
        appContext.getSharedPreferences("deepsurvey_fast_prefs", Context.MODE_PRIVATE)

    @Volatile
    private var cachedApiKey: String = ""

    init {
        // Warm up Keystore-backed EncryptedSharedPreferences off the main thread
        ioScope.launch {
            runCatching {
                val prefs = createEncryptedPrefs()
                encryptedPrefs = prefs
                cachedApiKey = prefs.getString(KEY_API_KEY, "") ?: ""
            }
        }
    }

    private fun createEncryptedPrefs(): SharedPreferences {
        val masterKey = MasterKey.Builder(appContext)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()

        return EncryptedSharedPreferences.create(
            appContext,
            "deepsurvey_secure_prefs",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    private fun getOrInitEncryptedPrefs(): SharedPreferences {
        return encryptedPrefs ?: synchronized(this) {
            encryptedPrefs ?: createEncryptedPrefs().also {
                encryptedPrefs = it
                cachedApiKey = it.getString(KEY_API_KEY, "") ?: ""
            }
        }
    }

    var apiKey: String
        get() = if (encryptedPrefs != null) cachedApiKey else {
            cachedApiKey = getOrInitEncryptedPrefs().getString(KEY_API_KEY, "") ?: ""
            cachedApiKey
        }
        set(value) {
            val trimmed = value.trim()
            cachedApiKey = trimmed
            ioScope.launch {
                getOrInitEncryptedPrefs().edit().putString(KEY_API_KEY, trimmed).apply()
            }
        }

    var provider: AiProvider
        get() = runCatching {
            AiProvider.valueOf(fastPrefs.getString(KEY_PROVIDER, AiProvider.DEEPSEEK.name) ?: AiProvider.DEEPSEEK.name)
        }.getOrDefault(AiProvider.DEEPSEEK)
        set(value) = fastPrefs.edit().putString(KEY_PROVIDER, value.name).apply()

    var apiEndpoint: String
        get() = fastPrefs.getString(KEY_ENDPOINT, provider.defaultEndpoint) ?: provider.defaultEndpoint
        set(value) = fastPrefs.edit().putString(KEY_ENDPOINT, value.trim().ifEmpty { provider.defaultEndpoint }).apply()

    var modelName: String
        get() = fastPrefs.getString(KEY_MODEL, provider.defaultModel) ?: provider.defaultModel
        set(value) = fastPrefs.edit().putString(KEY_MODEL, value.trim().ifEmpty { provider.defaultModel }).apply()

    var temperature: Float
        get() = fastPrefs.getFloat(KEY_TEMPERATURE, 0.2f)
        set(value) = fastPrefs.edit().putFloat(KEY_TEMPERATURE, value.coerceIn(0f, 1f)).apply()

    var maxTokens: Int
        get() = fastPrefs.getInt(KEY_MAX_TOKENS, 400)
        set(value) = fastPrefs.edit().putInt(KEY_MAX_TOKENS, value.coerceIn(64, 4096)).apply()

    var rateLimitMs: Long
        get() = fastPrefs.getLong(KEY_RATE_LIMIT_MS, 1000L)
        set(value) = fastPrefs.edit().putLong(KEY_RATE_LIMIT_MS, value.coerceIn(200L, 10000L)).apply()

    var maxRetries: Int
        get() = fastPrefs.getInt(KEY_MAX_RETRIES, 3)
        set(value) = fastPrefs.edit().putInt(KEY_MAX_RETRIES, value.coerceIn(0, 6)).apply()

    var scanIntervalMs: Long
        get() = fastPrefs.getLong(KEY_SCAN_INTERVAL_MS, 2500L)
        set(value) = fastPrefs.edit().putLong(KEY_SCAN_INTERVAL_MS, value.coerceIn(1000L, 15000L)).apply()

    var actionDelayMs: Long
        get() = fastPrefs.getLong(KEY_ACTION_DELAY_MS, 600L)
        set(value) = fastPrefs.edit().putLong(KEY_ACTION_DELAY_MS, value.coerceIn(100L, 5000L)).apply()

    var minConfidence: Float
        get() = fastPrefs.getFloat(KEY_MIN_CONFIDENCE, 0.55f)
        set(value) = fastPrefs.edit().putFloat(KEY_MIN_CONFIDENCE, value.coerceIn(0f, 1f)).apply()

    var ocrEnabled: Boolean
        get() = fastPrefs.getBoolean(KEY_OCR_ENABLED, true)
        set(value) = fastPrefs.edit().putBoolean(KEY_OCR_ENABLED, value).apply()

    var preferAccessibility: Boolean
        get() = fastPrefs.getBoolean(KEY_PREFER_A11Y, true)
        set(value) = fastPrefs.edit().putBoolean(KEY_PREFER_A11Y, value).apply()

    var ocrMinConfidence: Float
        get() = fastPrefs.getFloat(KEY_OCR_CONFIDENCE, 0.7f)
        set(value) = fastPrefs.edit().putFloat(KEY_OCR_CONFIDENCE, value.coerceIn(0.1f, 1.0f)).apply()

    var verboseLogging: Boolean
        get() = fastPrefs.getBoolean(KEY_VERBOSE_LOGGING, true)
        set(value) = fastPrefs.edit().putBoolean(KEY_VERBOSE_LOGGING, value).apply()

    var autoClickNext: Boolean
        get() = fastPrefs.getBoolean(KEY_AUTO_CLICK_NEXT, true)
        set(value) = fastPrefs.edit().putBoolean(KEY_AUTO_CLICK_NEXT, value).apply()

    var autoScroll: Boolean
        get() = fastPrefs.getBoolean(KEY_AUTO_SCROLL, true)
        set(value) = fastPrefs.edit().putBoolean(KEY_AUTO_SCROLL, value).apply()

    var fallbackNeutralOption: Boolean
        get() = fastPrefs.getBoolean(KEY_FALLBACK_NEUTRAL, true)
        set(value) = fastPrefs.edit().putBoolean(KEY_FALLBACK_NEUTRAL, value).apply()

    var starterQuestionsSeeded: Boolean
        get() = fastPrefs.getBoolean(KEY_STARTER_SEEDED, false)
        set(value) = fastPrefs.edit().putBoolean(KEY_STARTER_SEEDED, value).apply()

    var gameTameUrl: String
        get() = fastPrefs.getString(KEY_GAMETAME_URL, "https://gametame.com") ?: "https://gametame.com"
        set(value) = fastPrefs.edit().putString(KEY_GAMETAME_URL, value.trim().ifEmpty { "https://gametame.com" }).apply()

    var gameTameRoutes: String
        get() = fastPrefs.getString(
            KEY_GAMETAME_ROUTES,
            "https://gametame.com,https://gametame.com/surveys,https://gametame.com/offers"
        ) ?: "https://gametame.com,https://gametame.com/surveys,https://gametame.com/offers"
        set(value) = fastPrefs.edit().putString(KEY_GAMETAME_ROUTES, value.trim()).apply()

    var hourlyCheckEnabled: Boolean
        get() = fastPrefs.getBoolean(KEY_HOURLY_CHECK, true)
        set(value) = fastPrefs.edit().putBoolean(KEY_HOURLY_CHECK, value).apply()

    var webAutoRunEnabled: Boolean
        get() = fastPrefs.getBoolean(KEY_WEB_AUTO_RUN, false)
        set(value) = fastPrefs.edit().putBoolean(KEY_WEB_AUTO_RUN, value).apply()

    var surveysDetected: Int
        get() = fastPrefs.getInt(KEY_SURVEYS_DETECTED, 0)
        set(value) = fastPrefs.edit().putInt(KEY_SURVEYS_DETECTED, value).apply()

    var questionsAnalyzed: Int
        get() = fastPrefs.getInt(KEY_QUESTIONS_ANALYZED, 0)
        set(value) = fastPrefs.edit().putInt(KEY_QUESTIONS_ANALYZED, value).apply()

    var clarificationsNeeded: Int
        get() = fastPrefs.getInt(KEY_CLARIFICATIONS_NEEDED, 0)
        set(value) = fastPrefs.edit().putInt(KEY_CLARIFICATIONS_NEEDED, value).apply()

    var totalTokensUsed: Long
        get() = fastPrefs.getLong(KEY_TOTAL_TOKENS, 0L)
        set(value) = fastPrefs.edit().putLong(KEY_TOTAL_TOKENS, value).apply()

    var automationWasRunning: Boolean
        get() = fastPrefs.getBoolean(KEY_AUTOMATION_RUNNING, false)
        set(value) = fastPrefs.edit().putBoolean(KEY_AUTOMATION_RUNNING, value).apply()

    fun resetStats() {
        fastPrefs.edit()
            .putInt(KEY_SURVEYS_DETECTED, 0)
            .putInt(KEY_QUESTIONS_ANALYZED, 0)
            .putInt(KEY_CLARIFICATIONS_NEEDED, 0)
            .putLong(KEY_TOTAL_TOKENS, 0L)
            .apply()
    }

    companion object {
        private const val KEY_API_KEY = "deepseek_api_key"
        private const val KEY_PROVIDER = "ai_provider"
        private const val KEY_ENDPOINT = "deepseek_endpoint"
        private const val KEY_MODEL = "deepseek_model"
        private const val KEY_TEMPERATURE = "ai_temperature"
        private const val KEY_MAX_TOKENS = "ai_max_tokens"
        private const val KEY_RATE_LIMIT_MS = "ai_rate_limit_ms"
        private const val KEY_MAX_RETRIES = "ai_max_retries"
        private const val KEY_SCAN_INTERVAL_MS = "scan_interval_ms"
        private const val KEY_ACTION_DELAY_MS = "action_delay_ms"
        private const val KEY_MIN_CONFIDENCE = "min_confidence"
        private const val KEY_OCR_ENABLED = "ocr_enabled"
        private const val KEY_PREFER_A11Y = "prefer_a11y"
        private const val KEY_OCR_CONFIDENCE = "ocr_min_confidence"
        private const val KEY_VERBOSE_LOGGING = "verbose_logging"
        private const val KEY_AUTO_CLICK_NEXT = "auto_click_next"
        private const val KEY_AUTO_SCROLL = "auto_scroll"
        private const val KEY_FALLBACK_NEUTRAL = "fallback_neutral"
        private const val KEY_STARTER_SEEDED = "starter_seeded"
        private const val KEY_GAMETAME_URL = "gametame_url"
        private const val KEY_GAMETAME_ROUTES = "gametame_routes"
        private const val KEY_HOURLY_CHECK = "hourly_check_enabled"
        private const val KEY_WEB_AUTO_RUN = "web_auto_run_enabled"
        private const val KEY_SURVEYS_DETECTED = "surveys_detected"
        private const val KEY_QUESTIONS_ANALYZED = "questions_analyzed"
        private const val KEY_CLARIFICATIONS_NEEDED = "clarifications_needed"
        private const val KEY_TOTAL_TOKENS = "total_tokens_used"
        private const val KEY_AUTOMATION_RUNNING = "automation_was_running"
    }
}
