package com.deepsurvey.ai.automation

import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.os.IBinder
import androidx.core.app.NotificationCompat
import com.deepsurvey.ai.DeepSurveyApp
import com.deepsurvey.ai.MainActivity
import com.deepsurvey.ai.data.local.LogLevel
import com.deepsurvey.ai.data.local.PendingQuestion
import com.deepsurvey.ai.data.local.ProfileCategory
import com.deepsurvey.ai.data.local.SurveyLog
import com.deepsurvey.ai.domain.ocr.ScreenOcrEngine
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.io.File

enum class AutomationState(val label: String) {
    IDLE("Idle"),
    SCANNING("Scanning Screen"),
    ANALYZING("Analyzing with DeepSeek"),
    ACTING("Executing Answer"),
    WAITING_USER("Waiting for User Input"),
    ERROR("Error")
}

class SurveyAutomationService : Service() {

    private val serviceScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
    private var loopJob: Job? = null
    private val ocrEngine = ScreenOcrEngine()
    private var lastAnalyzedHash: Int = 0

    override fun onBind(intent: Intent?): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_STOP) {
            stopAutomation()
            return START_NOT_STICKY
        }

        startForeground(NOTIFICATION_ID, buildNotification("Monitoring surveys in background..."))
        DeepSurveyApp.instance.storage.automationWasRunning = true
        startLoop()
        return START_STICKY
    }

    private fun startLoop() {
        if (loopJob?.isActive == true) return
        _state.value = AutomationState.SCANNING
        loopJob = serviceScope.launch {
            log(LogLevel.INFO, "Automation", "24/7 Automation service started")
            while (isActive) {
                try {
                    runCycle()
                } catch (e: Exception) {
                    _state.value = AutomationState.ERROR
                    log(LogLevel.ERROR, "Automation", "Cycle error: ${e.message}")
                }
                // Battery-conscious configurable interval
                delay(DeepSurveyApp.instance.storage.scanIntervalMs)
            }
        }
    }

    private suspend fun runCycle() {
        val app = DeepSurveyApp.instance
        val a11y = SurveyAccessibilityService.instance
        val snapshot = SurveyAccessibilityService.latestSnapshot.value

        var questionText = ""
        var options = emptyList<String>()
        var contentHash = 0
        var hasCaptcha = false

        // 1. Prefer Accessibility snapshot if enabled, available, and non-empty
        if (app.storage.preferAccessibility && snapshot != null && snapshot.texts.isNotEmpty() && snapshot.packageName != packageName) {
            contentHash = snapshot.contentHash
            if (contentHash == lastAnalyzedHash) return

            val joinedLower = snapshot.texts.joinToString(" ").lowercase()
            hasCaptcha = CAPTCHA_KEYWORDS.any { joinedLower.contains(it) }
            questionText = snapshot.texts.firstOrNull { it.contains("?") }
                ?: snapshot.texts.firstOrNull().orEmpty()
            options = snapshot.clickableTexts.filter { it != questionText }
        } else if (app.storage.ocrEnabled && ShizukuController.hasPermission()) {
            // 2. Fallback to Shizuku screencap + ML Kit OCR
            val capFile = File(cacheDir, "screen_cap.png")
            if (ShizukuController.screencap(capFile.absolutePath) && capFile.exists()) {
                val bitmap = BitmapFactory.decodeFile(capFile.absolutePath)
                if (bitmap != null) {
                    val ocrResult = ocrEngine.recognizeBitmap(bitmap).getOrNull()
                    bitmap.recycle()
                    if (ocrResult != null && ocrResult.rawText.isNotBlank()) {
                        contentHash = ocrResult.rawText.hashCode()
                        if (contentHash == lastAnalyzedHash) return
                        hasCaptcha = ocrResult.hasCaptchaOrAntiBot
                        questionText = ocrResult.question
                        options = ocrResult.options
                    }
                }
            }
        }

        if (questionText.isBlank() || contentHash == 0) {
            _state.value = AutomationState.SCANNING
            return
        }

        if (hasCaptcha) {
            lastAnalyzedHash = contentHash
            _state.value = AutomationState.WAITING_USER
            updateNotification("CAPTCHA / verification detected. Please complete it manually.")
            log(LogLevel.WARN, "CAPTCHA", "Anti-bot challenge detected; paused for user.")
            return
        }

        // Heuristic: only analyze if it looks like a survey question
        if (!questionText.contains("?") && options.size < 2) {
            return
        }

        lastAnalyzedHash = contentHash
        app.storage.surveysDetected += 1
        _state.value = AutomationState.ANALYZING
        updateNotification("Analyzing: ${questionText.take(40)}...")

        val profile = app.database.profileDao().getAll()
        val analysis = app.analyzer.analyzeQuestion(questionText, options, profile)

        analysis.onSuccess { output ->
            app.storage.questionsAnalyzed += 1
            val res = output.result
            log(
                LogLevel.AI_DECISION,
                "DeepSeek",
                "Q: ${res.question} | Ans: ${res.suggestedAnswer} | Conf: ${res.confidence} | Match: ${res.profileMatch}"
            )

            val lowConfidence = res.confidence < app.storage.minConfidence
            if (res.requiresUserInput || res.suggestedAnswer.isNullOrBlank() || lowConfidence) {
                app.storage.clarificationsNeeded += 1
                val qText = res.question.ifBlank { questionText }
                val pendingDao = app.database.pendingQuestionDao()
                if (!pendingDao.existsByQuestion(qText)) {
                    pendingDao.insert(
                        PendingQuestion(
                            question = qText,
                            category = ProfileCategory.GENERAL,
                            hint = options.take(3).joinToString(" / "),
                            source = "survey"
                        )
                    )
                }
                log(
                    LogLevel.WARN,
                    "Clarification",
                    "Dropped answer for now (queued for user): $qText"
                )
                _state.value = AutomationState.SCANNING
                return@onSuccess
            }

            _state.value = AutomationState.ACTING
            val answer = res.suggestedAnswer
            var acted = false

            if (a11y != null) {
                acted = if (res.type == "text_input") {
                    a11y.setTextInFirstEditText(answer)
                } else {
                    a11y.clickNodeByText(answer)
                }

                if (acted && app.storage.autoClickNext) {
                    delay(app.storage.actionDelayMs)
                    NEXT_BUTTON_LABELS.firstOrNull { label -> a11y.clickNodeByText(label) }
                } else if (!acted && app.storage.autoScroll) {
                    a11y.scrollForward()
                }
            }

            if (!acted && ShizukuController.hasPermission() && a11y != null) {
                val bounds = a11y.getNodeBoundsByText(answer)
                if (bounds != null) {
                    acted = ShizukuController.tap(bounds.centerX(), bounds.centerY())
                }
            }

            if (acted) {
                log(LogLevel.INFO, "Automation", "Answered '$answer' for '${res.question.take(30)}'")
            } else {
                log(LogLevel.WARN, "Automation", "Could not locate UI element for '$answer'")
            }
            _state.value = AutomationState.SCANNING
        }.onFailure { err ->
            _state.value = AutomationState.ERROR
            log(LogLevel.ERROR, "DeepSeek", "Analysis failed: ${err.message}")
        }
    }

    private fun stopAutomation() {
        DeepSurveyApp.instance.storage.automationWasRunning = false
        loopJob?.cancel()
        _state.value = AutomationState.IDLE
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        super.onDestroy()
        ocrEngine.close()
        serviceScope.cancel()
        _state.value = AutomationState.IDLE
    }

    private fun buildNotification(text: String): Notification {
        val intent = Intent(this, MainActivity::class.java)
        val pendingIntent = PendingIntent.getActivity(
            this, 0, intent, PendingIntent.FLAG_IMMUTABLE
        )
        return NotificationCompat.Builder(this, DeepSurveyApp.CHANNEL_AUTOMATION)
            .setContentTitle("DeepSurvey AI")
            .setContentText(text)
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentIntent(pendingIntent)
            .setOngoing(true)
            .build()
    }

    private fun updateNotification(text: String) {
        val nm = getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(NOTIFICATION_ID, buildNotification(text))
    }

    private suspend fun log(level: LogLevel, tag: String, message: String) {
        DeepSurveyApp.instance.database.logDao().insert(
            SurveyLog(level = level, tag = tag, message = message)
        )
    }

    companion object {
        const val ACTION_START = "com.deepsurvey.ai.START"
        const val ACTION_STOP = "com.deepsurvey.ai.STOP"
        private const val NOTIFICATION_ID = 4201

        private val CAPTCHA_KEYWORDS = listOf(
            "verify you are human", "i am not a robot", "recaptcha", "hcaptcha", "cloudflare"
        )
        private val NEXT_BUTTON_LABELS = listOf("Next", "Continue", "Submit", "Done")

        private val _state = MutableStateFlow(AutomationState.IDLE)
        val state: StateFlow<AutomationState> = _state.asStateFlow()

        fun start(context: Context) {
            val intent = Intent(context, SurveyAutomationService::class.java).apply {
                action = ACTION_START
            }
            context.startForegroundService(intent)
        }

        fun stop(context: Context) {
            val intent = Intent(context, SurveyAutomationService::class.java).apply {
                action = ACTION_STOP
            }
            context.startService(intent)
        }
    }
}
