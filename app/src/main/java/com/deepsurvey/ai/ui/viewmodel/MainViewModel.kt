package com.deepsurvey.ai.ui.viewmodel

import android.app.Application
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.deepsurvey.ai.DeepSurveyApp
import com.deepsurvey.ai.automation.AutomationState
import com.deepsurvey.ai.automation.ShizukuController
import com.deepsurvey.ai.automation.SurveyAccessibilityService
import com.deepsurvey.ai.automation.SurveyAutomationService
import com.deepsurvey.ai.data.local.LogLevel
import com.deepsurvey.ai.data.local.ProfileCategory
import com.deepsurvey.ai.data.local.ProfileEntry
import com.deepsurvey.ai.data.local.SurveyLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

data class DashboardMetrics(
    val aiStatus: String = "Not Tested",
    val modelName: String = "deepseek-chat",
    val surveysDetected: Int = 0,
    val questionsAnalyzed: Int = 0,
    val clarificationsNeeded: Int = 0,
    val totalTokensUsed: Long = 0L,
    val shizukuReady: Boolean = false,
    val accessibilityReady: Boolean = false
)

class MainViewModel(application: Application) : AndroidViewModel(application) {

    private val app = application as DeepSurveyApp
    private val storage = app.storage
    private val profileDao = app.database.profileDao()
    private val logDao = app.database.logDao()

    val automationState: StateFlow<AutomationState> = SurveyAutomationService.state
    val accessibilityConnected: StateFlow<Boolean> = SurveyAccessibilityService.isConnected

    val profileEntries: StateFlow<List<ProfileEntry>> = profileDao.observeAll()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val recentLogs: StateFlow<List<SurveyLog>> = logDao.observeRecent(200)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    val errorLogs: StateFlow<List<SurveyLog>> = logDao.observeErrors(20)
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), emptyList())

    private val _metrics = MutableStateFlow(DashboardMetrics())
    val metrics: StateFlow<DashboardMetrics> = _metrics.asStateFlow()

    init {
        refreshMetrics()
    }

    fun refreshMetrics() {
        _metrics.value = _metrics.value.copy(
            modelName = storage.modelName,
            surveysDetected = storage.surveysDetected,
            questionsAnalyzed = storage.questionsAnalyzed,
            clarificationsNeeded = storage.clarificationsNeeded,
            totalTokensUsed = storage.totalTokensUsed,
            shizukuReady = ShizukuController.hasPermission(),
            accessibilityReady = SurveyAccessibilityService.isConnected.value
        )
    }

    fun testAiConnection() {
        viewModelScope.launch {
            _metrics.value = _metrics.value.copy(aiStatus = "Testing...")
            val result = app.analyzer.testConnection()
            result.onSuccess { msg ->
                _metrics.value = _metrics.value.copy(aiStatus = msg)
                logDao.insert(SurveyLog(level = LogLevel.INFO, tag = "DeepSeek", message = msg))
            }.onFailure { err ->
                val msg = "Error: ${err.message}"
                _metrics.value = _metrics.value.copy(aiStatus = msg)
                logDao.insert(SurveyLog(level = LogLevel.ERROR, tag = "DeepSeek", message = msg))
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
        viewModelScope.launch {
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
        viewModelScope.launch {
            profileDao.delete(entry)
        }
    }

    fun clearLogs() {
        viewModelScope.launch {
            logDao.clearAll()
        }
    }

    // Settings helpers
    fun getApiKey(): String = storage.apiKey
    fun getEndpoint(): String = storage.apiEndpoint
    fun getModel(): String = storage.modelName
    fun isOcrEnabled(): Boolean = storage.ocrEnabled
    fun isAutoClickNext(): Boolean = storage.autoClickNext
    fun isVerboseLogging(): Boolean = storage.verboseLogging

    fun saveSettings(
        apiKey: String,
        endpoint: String,
        model: String,
        ocrEnabled: Boolean,
        autoClickNext: Boolean,
        verboseLogging: Boolean
    ) {
        storage.apiKey = apiKey
        storage.apiEndpoint = endpoint
        storage.modelName = model
        storage.ocrEnabled = ocrEnabled
        storage.autoClickNext = autoClickNext
        storage.verboseLogging = verboseLogging
        refreshMetrics()
    }
}
