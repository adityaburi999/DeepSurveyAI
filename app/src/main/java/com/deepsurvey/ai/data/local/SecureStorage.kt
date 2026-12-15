package com.deepsurvey.ai.data.local

import android.content.Context
import android.content.SharedPreferences
import androidx.security.crypto.EncryptedSharedPreferences
import androidx.security.crypto.MasterKey

class SecureStorage(context: Context) {

    private val prefs: SharedPreferences by lazy {
        val masterKey = MasterKey.Builder(context)
            .setKeyScheme(MasterKey.KeyScheme.AES256_GCM)
            .build()

        EncryptedSharedPreferences.create(
            context,
            "deepsurvey_secure_prefs",
            masterKey,
            EncryptedSharedPreferences.PrefKeyEncryptionScheme.AES256_SIV,
            EncryptedSharedPreferences.PrefValueEncryptionScheme.AES256_GCM
        )
    }

    var apiKey: String
        get() = prefs.getString(KEY_API_KEY, "") ?: ""
        set(value) = prefs.edit().putString(KEY_API_KEY, value.trim()).apply()

    var apiEndpoint: String
        get() = prefs.getString(KEY_ENDPOINT, DEFAULT_ENDPOINT) ?: DEFAULT_ENDPOINT
        set(value) = prefs.edit().putString(KEY_ENDPOINT, value.trim().ifEmpty { DEFAULT_ENDPOINT }).apply()

    var modelName: String
        get() = prefs.getString(KEY_MODEL, DEFAULT_MODEL) ?: DEFAULT_MODEL
        set(value) = prefs.edit().putString(KEY_MODEL, value.trim().ifEmpty { DEFAULT_MODEL }).apply()

    var ocrEnabled: Boolean
        get() = prefs.getBoolean(KEY_OCR_ENABLED, true)
        set(value) = prefs.edit().putBoolean(KEY_OCR_ENABLED, value).apply()

    var ocrMinConfidence: Float
        get() = prefs.getFloat(KEY_OCR_CONFIDENCE, 0.7f)
        set(value) = prefs.edit().putFloat(KEY_OCR_CONFIDENCE, value.coerceIn(0.1f, 1.0f)).apply()

    var verboseLogging: Boolean
        get() = prefs.getBoolean(KEY_VERBOSE_LOGGING, true)
        set(value) = prefs.edit().putBoolean(KEY_VERBOSE_LOGGING, value).apply()

    var autoClickNext: Boolean
        get() = prefs.getBoolean(KEY_AUTO_CLICK_NEXT, true)
        set(value) = prefs.edit().putBoolean(KEY_AUTO_CLICK_NEXT, value).apply()

    var surveysDetected: Int
        get() = prefs.getInt(KEY_SURVEYS_DETECTED, 0)
        set(value) = prefs.edit().putInt(KEY_SURVEYS_DETECTED, value).apply()

    var questionsAnalyzed: Int
        get() = prefs.getInt(KEY_QUESTIONS_ANALYZED, 0)
        set(value) = prefs.edit().putInt(KEY_QUESTIONS_ANALYZED, value).apply()

    var clarificationsNeeded: Int
        get() = prefs.getInt(KEY_CLARIFICATIONS_NEEDED, 0)
        set(value) = prefs.edit().putInt(KEY_CLARIFICATIONS_NEEDED, value).apply()

    var totalTokensUsed: Long
        get() = prefs.getLong(KEY_TOTAL_TOKENS, 0L)
        set(value) = prefs.edit().putLong(KEY_TOTAL_TOKENS, value).apply()

    var automationWasRunning: Boolean
        get() = prefs.getBoolean(KEY_AUTOMATION_RUNNING, false)
        set(value) = prefs.edit().putBoolean(KEY_AUTOMATION_RUNNING, value).apply()

    companion object {
        const val DEFAULT_ENDPOINT = "https://api.deepseek.com/v1/"
        const val DEFAULT_MODEL = "deepseek-chat"

        private const val KEY_API_KEY = "deepseek_api_key"
        private const val KEY_ENDPOINT = "deepseek_endpoint"
        private const val KEY_MODEL = "deepseek_model"
        private const val KEY_OCR_ENABLED = "ocr_enabled"
        private const val KEY_OCR_CONFIDENCE = "ocr_min_confidence"
        private const val KEY_VERBOSE_LOGGING = "verbose_logging"
        private const val KEY_AUTO_CLICK_NEXT = "auto_click_next"
        private const val KEY_SURVEYS_DETECTED = "surveys_detected"
        private const val KEY_QUESTIONS_ANALYZED = "questions_analyzed"
        private const val KEY_CLARIFICATIONS_NEEDED = "clarifications_needed"
        private const val KEY_TOTAL_TOKENS = "total_tokens_used"
        private const val KEY_AUTOMATION_RUNNING = "automation_was_running"
    }
}
