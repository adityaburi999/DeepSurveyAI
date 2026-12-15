package com.deepsurvey.ai.ui.viewmodel

import android.app.Application
import androidx.compose.runtime.Immutable
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.deepsurvey.ai.DeepSurveyApp
import com.deepsurvey.ai.automation.AutomationState
import com.deepsurvey.ai.automation.HourlySurveyWorker
import com.deepsurvey.ai.automation.ShizukuController
import com.deepsurvey.ai.automation.SurveyAccessibilityService
import com.deepsurvey.ai.automation.SurveyAutomationService
import com.deepsurvey.ai.data.local.AiProvider
import com.deepsurvey.ai.data.local.LogLevel
import com.deepsurvey.ai.data.local.PendingQuestion
import com.deepsurvey.ai.data.local.ProfileCategory
import com.deepsurvey.ai.data.local.ProfileDatabase
import com.deepsurvey.ai.data.local.ProfileEntry
import com.deepsurvey.ai.data.local.SurveyLog
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

@Immutable
data class DashboardMetrics(
    val aiStatus: String = "Not Tested",
    val providerName: String = "DeepSeek",
    val modelName: String = "deepseek-chat",
    val surveysDetected: Int = 0,
    val questionsAnalyzed: Int = 0,
    val clarificationsNeeded: Int = 0,
    val totalTokensUsed: Long = 0L,
    val shizukuReady: Boolean = false,
    val accessibilityReady: Boolean = false
)

@Immutable
data class AdvancedSettingsState(
    val provider: AiProvider = AiProvider.DEEPSEEK,
    val apiKey: String = "",
    val endpoint: String = AiProvider.DEEPSEEK.defaultEndpoint,
    val model: String = AiProvider.DEEPSEEK.defaultModel,
    val temperature: Float = 0.2f,
    val maxTokens: Int = 400,
    val rateLimitMs: Long = 1000L,
    val maxRetries: Int = 3,
    val scanIntervalMs: Long = 2500L,
    val actionDelayMs: Long = 600L,
    val minConfidence: Float = 0.55f,
    val ocrEnabled: Boolean = true,
    val preferAccessibility: Boolean = true,
    val ocrMinConfidence: Float = 0.7f,
    val autoClickNext: Boolean = true,
    val autoScroll: Boolean = true,
    val fallbackNeutralOption: Boolean = true,
    val verboseLogging: Boolean = true,
    val gameTameUrl: String = "https://gametame.com",
    val gameTameRoutes: String = "https://gametame.com,https://gametame.com/surveys,https://gametame.com/offers",
    val hourlyCheckEnabled: Boolean = true
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as DeepSurveyApp
    private val storage = app.storage
    private val profileDao = app.database.profileDao()
    private val pendingDao = app.database.pendingQuestionDao()
    private val logDao = app.database.logDao()

    val automationState: StateFlow<AutomationState> = SurveyAutomationService.state
    val accessibilityConnected: StateFlow<Boolean> = SurveyAccessibilityService.isConnected

    val profileEntries: StateFlow<List<ProfileEntry>> = profileDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val pendingQuestions: StateFlow<List<PendingQuestion>> = pendingDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentLogs: StateFlow<List<SurveyLog>> = logDao.observeRecent(200)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val errorLogs: StateFlow<List<SurveyLog>> = logDao.observeErrors(20)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _metrics = MutableStateFlow(DashboardMetrics())
    val metrics: StateFlow<DashboardMetrics> = _metrics.asStateFlow()

    private val _settingsState = MutableStateFlow(AdvancedSettingsState())
    val settingsState: StateFlow<AdvancedSettingsState> = _settingsState.asStateFlow()

    init {
        viewModelScope.launch(Dispatchers.IO) {
            refreshMetricsSync()
            loadSettingsSync()
        }
    }

    fun refreshMetrics() {
        viewModelScope.launch(Dispatchers.IO) {
            refreshMetricsSync()
        }
    }

    private fun refreshMetricsSync() {
        _metrics.value = _metrics.value.copy(
            providerName = storage.provider.displayName,
            modelName = storage.modelName,
            surveysDetected = storage.surveysDetected,
            questionsAnalyzed = storage.questionsAnalyzed,
            clarificationsNeeded = storage.clarificationsNeeded,
            totalTokensUsed = storage.totalTokensUsed,
            shizukuReady = ShizukuController.hasPermission(),
            accessibilityReady = SurveyAccessibilityService.isConnected.value
        )
    }

    private fun loadSettingsSync() {
        _settingsState.value = AdvancedSettingsState(
            provider = storage.provider,
            apiKey = storage.apiKey,
            endpoint = storage.apiEndpoint,
            model = storage.modelName,
            temperature = storage.temperature,
            maxTokens = storage.maxTokens,
            rateLimitMs = storage.rateLimitMs,
            maxRetries = storage.maxRetries,
            scanIntervalMs = storage.scanIntervalMs,
            actionDelayMs = storage.actionDelayMs,
            minConfidence = storage.minConfidence,
            ocrEnabled = storage.ocrEnabled,
            preferAccessibility = storage.preferAccessibility,
            ocrMinConfidence = storage.ocrMinConfidence,
            autoClickNext = storage.autoClickNext,
            autoScroll = storage.autoScroll,
            fallbackNeutralOption = storage.fallbackNeutralOption,
            verboseLogging = storage.verboseLogging,
            gameTameUrl = storage.gameTameUrl,
            gameTameRoutes = storage.gameTameRoutes,
            hourlyCheckEnabled = storage.hourlyCheckEnabled
        )
    }

    fun testAiConnection() {
        viewModelScope.launch {
            _metrics.value = _metrics.value.copy(aiStatus = "Testing...")
            val result = app.analyzer.testConnection()
            result.onSuccess { msg ->
                _metrics.value = _metrics.value.copy(aiStatus = msg)
                logDao.insert(SurveyLog(level = LogLevel.INFO, tag = storage.provider.displayName, message = msg))
            }.onFailure { err ->
                val msg = "Error: ${err.message}"
                _metrics.value = _metrics.value.copy(aiStatus = msg)
                logDao.insert(SurveyLog(level = LogLevel.ERROR, tag = storage.provider.displayName, message = msg))
            }
            refreshMetrics()
        }
    }

    fun toggleAutomation() {
        if (automationState.value == AutomationState.IDLE) {
            SurveyAutomationService.start(app)
        } else {
            SurveyAutomationService.stop(app)
        }
    }

    fun addOrUpdateProfile(category: ProfileCategory, key: String, value: String, existingId: Long = 0) {
        if (key.isBlank() || value.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            profileDao.insert(
                ProfileEntry(
                    id = existingId,
                    category = category,
                    key = key.trim(),
                    value = value.trim()
                )
            )
        }
    }

    fun deleteProfile(entry: ProfileEntry) {
        viewModelScope.launch(Dispatchers.IO) {
            profileDao.delete(entry)
        }
    }

    fun answerPendingQuestion(question: PendingQuestion, answer: String) {
        if (answer.isBlank()) return
        viewModelScope.launch(Dispatchers.IO) {
            profileDao.insert(
                ProfileEntry(
                    category = question.category,
                    key = question.question,
                    value = answer.trim()
                )
            )
            pendingDao.delete(question)
        }
    }

    fun dismissPendingQuestion(question: PendingQuestion) {
        viewModelScope.launch(Dispatchers.IO) {
            pendingDao.delete(question)
        }
    }

    fun reseedStarterQuestions() {
        viewModelScope.launch(Dispatchers.IO) {
            ProfileDatabase.STARTER_QUESTIONS.forEach { q ->
                if (!pendingDao.existsByQuestion(q.question)) {
                    pendingDao.insert(q)
                }
            }
        }
    }

    fun clearLogs() {
        viewModelScope.launch(Dispatchers.IO) {
            logDao.clearAll()
        }
    }

    fun resetStats() {
        viewModelScope.launch(Dispatchers.IO) {
            storage.resetStats()
            refreshMetricsSync()
        }
    }

    fun saveAdvancedSettings(newState: AdvancedSettingsState) {
        viewModelScope.launch(Dispatchers.IO) {
            storage.provider = newState.provider
            storage.apiKey = newState.apiKey
            storage.apiEndpoint = newState.endpoint
            storage.modelName = newState.model
            storage.temperature = newState.temperature
            storage.maxTokens = newState.maxTokens
            storage.rateLimitMs = newState.rateLimitMs
            storage.maxRetries = newState.maxRetries
            storage.scanIntervalMs = newState.scanIntervalMs
            storage.actionDelayMs = newState.actionDelayMs
            storage.minConfidence = newState.minConfidence
            storage.ocrEnabled = newState.ocrEnabled
            storage.preferAccessibility = newState.preferAccessibility
            storage.ocrMinConfidence = newState.ocrMinConfidence
            storage.autoClickNext = newState.autoClickNext
            storage.autoScroll = newState.autoScroll
            storage.fallbackNeutralOption = newState.fallbackNeutralOption
            storage.verboseLogging = newState.verboseLogging
            storage.gameTameUrl = newState.gameTameUrl
            storage.gameTameRoutes = newState.gameTameRoutes
            storage.hourlyCheckEnabled = newState.hourlyCheckEnabled
            if (newState.hourlyCheckEnabled) {
                HourlySurveyWorker.schedule(app)
            } else {
                HourlySurveyWorker.cancel(app)
            }
            _settingsState.value = newState
            refreshMetricsSync()
        }
    }
}
