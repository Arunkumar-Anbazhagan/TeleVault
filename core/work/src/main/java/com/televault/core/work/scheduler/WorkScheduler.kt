package com.televault.core.work.scheduler

import android.content.Context
import androidx.work.Constraints
import androidx.work.ExistingPeriodicWorkPolicy
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.PeriodicWorkRequestBuilder
import androidx.work.WorkManager
import com.televault.core.common.util.StructuredLogger
import com.televault.core.data.datastore.UserPreferences
import com.televault.core.work.worker.ScheduledBackupWorker
import com.televault.core.work.worker.UploadWorker
import dagger.hilt.android.qualifiers.ApplicationContext
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class WorkScheduler @Inject constructor(
    @ApplicationContext private val context: Context
) {

    private val workManager by lazy { WorkManager.getInstance(context) }

    companion object {
        const val UNIQUE_UPLOAD_WORK = "televault_upload_work"
        const val UNIQUE_BACKUP_WORK = "televault_periodic_backup_work"
        const val UNIQUE_SCHEDULED_DAILY_BACKUP_WORK = "televault_daily_scheduled_backup_work"
    }

    fun triggerUploadWork(preferences: UserPreferences) {
        val constraints = Constraints.Builder().apply {
            val network = if (preferences.requireWifi) NetworkType.UNMETERED else NetworkType.CONNECTED
            setRequiredNetworkType(network)
            if (preferences.requireCharging) {
                setRequiresCharging(true)
            }
        }.build()

        val request = OneTimeWorkRequestBuilder<UploadWorker>()
            .setConstraints(constraints)
            .build()

        workManager.enqueueUniqueWork(
            UNIQUE_UPLOAD_WORK,
            ExistingWorkPolicy.REPLACE,
            request
        )
        StructuredLogger.i("WorkScheduler", "Enqueued UploadWorker (Wi-Fi only: ${preferences.requireWifi}, Charging only: ${preferences.requireCharging})")
    }

    fun schedulePeriodicBackups(intervalHours: Long = 6) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = PeriodicWorkRequestBuilder<ScheduledBackupWorker>(
            intervalHours,
            TimeUnit.HOURS
        )
        .setConstraints(constraints)
        .build()

        workManager.enqueueUniquePeriodicWork(
            UNIQUE_BACKUP_WORK,
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
        StructuredLogger.i("WorkScheduler", "Scheduled periodic backup work every $intervalHours hours")
    }

    /**
     * Schedules recurring background sync to scan, analyze, and display new photos even when the app is in the background.
     */
    fun schedulePeriodicMediaSync(intervalMinutes: Long = 15) {
        val constraints = Constraints.Builder()
            .setRequiredNetworkType(NetworkType.CONNECTED)
            .build()

        val request = PeriodicWorkRequestBuilder<ScheduledBackupWorker>(
            intervalMinutes,
            TimeUnit.MINUTES
        )
        .setConstraints(constraints)
        .build()

        workManager.enqueueUniquePeriodicWork(
            "televault_periodic_media_sync",
            ExistingPeriodicWorkPolicy.KEEP,
            request
        )
        StructuredLogger.i("WorkScheduler", "Scheduled periodic media sync worker every $intervalMinutes minutes")
    }

    /**
     * Schedules daily backup and upload at a custom time of day (e.g. 12:00 AM).
     * Calculates the initial delay until the next occurrence of [hour]:[minute].
     */
    fun scheduleDailyBackup(hour: Int, minute: Int, preferences: UserPreferences) {
        val now = java.util.Calendar.getInstance()
        val target = java.util.Calendar.getInstance().apply {
            set(java.util.Calendar.HOUR_OF_DAY, hour)
            set(java.util.Calendar.MINUTE, minute)
            set(java.util.Calendar.SECOND, 0)
            set(java.util.Calendar.MILLISECOND, 0)
            if (before(now) || timeInMillis <= now.timeInMillis) {
                add(java.util.Calendar.DAY_OF_YEAR, 1)
            }
        }
        val initialDelayMs = target.timeInMillis - now.timeInMillis

        val constraints = Constraints.Builder().apply {
            val network = if (preferences.requireWifi) NetworkType.UNMETERED else NetworkType.CONNECTED
            setRequiredNetworkType(network)
            if (preferences.requireCharging) {
                setRequiresCharging(true)
            }
        }.build()

        val request = PeriodicWorkRequestBuilder<ScheduledBackupWorker>(
            24,
            TimeUnit.HOURS
        )
        .setConstraints(constraints)
        .setInitialDelay(initialDelayMs, TimeUnit.MILLISECONDS)
        .build()

        workManager.enqueueUniquePeriodicWork(
            UNIQUE_SCHEDULED_DAILY_BACKUP_WORK,
            ExistingPeriodicWorkPolicy.UPDATE,
            request
        )
        val targetStr = String.format(java.util.Locale.US, "%02d:%02d", hour, minute)
        StructuredLogger.i("WorkScheduler", "Scheduled daily backup at $targetStr (initial delay: ${initialDelayMs / 1000 / 60} minutes)")
    }

    fun cancelDailyBackup() {
        workManager.cancelUniqueWork(UNIQUE_SCHEDULED_DAILY_BACKUP_WORK)
        StructuredLogger.i("WorkScheduler", "Cancelled daily scheduled backup work")
    }

    fun triggerInstantBackup() {
        val request = OneTimeWorkRequestBuilder<ScheduledBackupWorker>()
            .build()

        workManager.enqueue(request)
        StructuredLogger.i("WorkScheduler", "Enqueued instant backup work")
    }
}
