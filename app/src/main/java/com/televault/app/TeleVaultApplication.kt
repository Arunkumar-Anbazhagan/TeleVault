package com.televault.app

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import com.televault.core.common.util.StructuredLogger
import com.televault.core.data.datastore.TeleVaultPreferencesDataSource
import com.televault.core.media.observer.MediaContentObserver
import com.televault.core.work.scheduler.WorkScheduler
import dagger.hilt.android.HiltAndroidApp
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

@HiltAndroidApp
class TeleVaultApplication : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject
    lateinit var workScheduler: WorkScheduler

    @Inject
    lateinit var mediaContentObserver: MediaContentObserver

    @Inject
    lateinit var preferencesDataSource: TeleVaultPreferencesDataSource

    @Inject
    lateinit var tdLibClientManager: com.televault.core.telegram.tdlib.TdLibClientManager

    @Inject
    lateinit var mediaBackupCoordinator: com.televault.core.work.backup.MediaBackupCoordinator

    private val appScope = CoroutineScope(Dispatchers.IO)

    override fun onCreate() {
        super.onCreate()
        StructuredLogger.i("TeleVaultApplication", "TeleVault application starting")

        // Eagerly auto-connect TDLib if configured in MTProto mode
        appScope.launch {
            try {
                tdLibClientManager.autoConnectIfConfigured()
            } catch (e: Exception) {
                StructuredLogger.e("TeleVaultApplication", "Failed to auto-connect TDLib on app launch: ${e.message}", e)
            }
        }

        // Schedule periodic database backup every 6 hours safely
        try {
            workScheduler.schedulePeriodicBackups(intervalHours = 6)
        } catch (e: Exception) {
            StructuredLogger.e("TeleVaultApplication", "Failed to schedule periodic backups: ${e.message}", e)
        }

        // Reactively manage ContentObserver vs Scheduled Backup vs Manual based on user preference
        appScope.launch {
            preferencesDataSource.preferencesFlow.collect { prefs ->
                when (prefs.backupScheduleMode) {
                    "AS_SOON_AS_DETECTED" -> {
                        StructuredLogger.i("TeleVaultApplication", "Activating ContentObserver real-time monitoring")
                        workScheduler.cancelDailyBackup()
                        mediaContentObserver.startListening {
                            appScope.launch {
                                try {
                                    val count = mediaBackupCoordinator.scanAndEnqueueNewMedia()
                                    StructuredLogger.i("TeleVaultApplication", "Real-time ContentObserver processed: $count new media files")
                                } catch (e: Exception) {
                                    StructuredLogger.e("TeleVaultApplication", "ContentObserver handler error: ${e.message}", e)
                                }
                            }
                        }
                    }
                    "SCHEDULED" -> {
                        StructuredLogger.i("TeleVaultApplication", "Activating scheduled backup daily at ${prefs.scheduledBackupHour}:${prefs.scheduledBackupMinute}")
                        mediaContentObserver.stopListening()
                        workScheduler.scheduleDailyBackup(
                            hour = prefs.scheduledBackupHour,
                            minute = prefs.scheduledBackupMinute,
                            preferences = prefs
                        )
                    }
                    "MANUAL" -> {
                        StructuredLogger.i("TeleVaultApplication", "Backup mode set to Manual only; stopping background observers")
                        mediaContentObserver.stopListening()
                        workScheduler.cancelDailyBackup()
                    }
                }
            }
        }
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()
}
