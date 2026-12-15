package com.deepsurvey.ai

import android.app.Application
import android.app.NotificationChannel
import android.app.NotificationManager
import android.os.Build
import com.deepsurvey.ai.automation.HourlySurveyWorker
import com.deepsurvey.ai.data.local.ProfileDatabase
import com.deepsurvey.ai.data.local.SecureStorage
import com.deepsurvey.ai.data.remote.DeepSeekClient
import com.deepsurvey.ai.domain.ai.SurveyAnalyzer
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

class DeepSurveyApp : Application() {

    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    lateinit var database: ProfileDatabase
        private set
    lateinit var storage: SecureStorage
        private set
    lateinit var deepSeekClient: DeepSeekClient
        private set
    lateinit var analyzer: SurveyAnalyzer
        private set

    override fun onCreate() {
        super.onCreate()
        instance = this
        database = ProfileDatabase.getInstance(this)
        storage = SecureStorage(this)
        deepSeekClient = DeepSeekClient()
        analyzer = SurveyAnalyzer(deepSeekClient, storage)
        createNotificationChannels()
        seedStarterQuestionsIfNeeded()
        if (storage.hourlyCheckEnabled) {
            HourlySurveyWorker.schedule(this)
        }
    }

    private fun seedStarterQuestionsIfNeeded() {
        if (storage.starterQuestionsSeeded) return
        appScope.launch {
            val dao = database.pendingQuestionDao()
            if (dao.count() == 0) {
                dao.insertAll(ProfileDatabase.STARTER_QUESTIONS)
            }
            storage.starterQuestionsSeeded = true
        }
    }

    private fun createNotificationChannels() {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val channel = NotificationChannel(
                CHANNEL_AUTOMATION,
                "DeepSurvey Automation",
                NotificationManager.IMPORTANCE_LOW
            ).apply {
                description = "Persistent status for 24/7 survey monitoring"
            }
            val nm = getSystemService(NotificationManager::class.java)
            nm.createNotificationChannel(channel)
        }
    }

    companion object {
        const val CHANNEL_AUTOMATION = "deepsurvey_automation"

        @Volatile
        lateinit var instance: DeepSurveyApp
            private set
    }
}
