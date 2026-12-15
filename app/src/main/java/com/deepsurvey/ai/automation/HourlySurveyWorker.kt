package com.deepsurvey.ai.automation

import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import androidx.core.app.NotificationCompat
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.NetworkType
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.deepsurvey.ai.DeepSurveyApp
import com.deepsurvey.ai.MainActivity
import com.deepsurvey.ai.data.local.LogLevel
import com.deepsurvey.ai.data.local.SurveyLog
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import java.util.concurrent.TimeUnit

class HourlySurveyWorker(
    appContext: Context,
    params: WorkerParameters
) : CoroutineWorker(appContext, params) {

    override suspend fun doWork(): Result {
        val app = DeepSurveyApp.instance
        if (!app.storage.hourlyCheckEnabled) return Result.success()

        app.database.logDao().insert(
            SurveyLog(
                level = LogLevel.INFO,
                tag = "HourlyCheck",
                message = "Hourly GameTame survey check triggered for ${app.storage.gameTameUrl}"
            )
        )

        _hourlyTriggerCount.value += 1
        postNotification()
        return Result.success()
    }

    private fun postNotification() {
        val intent = Intent(applicationContext, MainActivity::class.java).apply {
            putExtra(EXTRA_OPEN_BROWSER, true)
            flags = Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_SINGLE_TOP
        }
        val pendingIntent = PendingIntent.getActivity(
            applicationContext, 4202, intent, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE
        )
        val notification = NotificationCompat.Builder(applicationContext, DeepSurveyApp.CHANNEL_AUTOMATION)
            .setContentTitle("GameTame Hourly Check")
            .setContentText("Checking GameTame for new surveys...")
            .setSmallIcon(android.R.drawable.ic_menu_compass)
            .setContentIntent(pendingIntent)
            .setAutoCancel(true)
            .build()
        val nm = applicationContext.getSystemService(Context.NOTIFICATION_SERVICE) as NotificationManager
        nm.notify(4202, notification)
    }

    companion object {
        const val EXTRA_OPEN_BROWSER = "open_browser_tab"
        private const val WORK_NAME = "gametame_hourly_check"

        private val _hourlyTriggerCount = MutableStateFlow(0)
        val hourlyTriggerCount: StateFlow<Int> = _hourlyTriggerCount.asStateFlow()

        fun schedule(context: Context) {
            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .build()

            val request = PeriodicWorkRequestBuilder<HourlySurveyWorker>(1, TimeUnit.HOURS)
                .setConstraints(constraints)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                ExistingPeriodicWorkPolicy.KEEP,
                request
            )
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
        }
    }
}
