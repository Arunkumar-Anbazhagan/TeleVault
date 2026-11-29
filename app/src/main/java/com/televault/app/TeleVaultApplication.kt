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

        // Schedule periodic database backup and background media sync worker
        try {
            workScheduler.schedulePeriodicBackups(intervalHours = 6)
            workScheduler.schedulePeriodicMediaSync(intervalMinutes = 15)
        } catch (e: Exception) {
            StructuredLogger.e("TeleVaultApplication", "Failed to schedule periodic workers: ${e.message}", e)
        }

        // Real-time ContentObserver runs continuously in the background to detect, analyse,
        // and display new photos immediately in the app, and auto-upload them if enabled by the user.
        StructuredLogger.i("TeleVaultApplication", "Activating ContentObserver real-time background monitoring for media storage")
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

        // Reactively manage Scheduled Daily Database Backup based on user preference
        appScope.launch {
            preferencesDataSource.preferencesFlow.collect { prefs ->
                // Ensure daily database cloud backup is scheduled (runs once every 24 hours)
                if (prefs.backupScheduleMode != "MANUAL") {
                    workScheduler.scheduleDailyBackup(
                        hour = prefs.scheduledBackupHour,
                        minute = prefs.scheduledBackupMinute,
                        preferences = prefs
                    )
                } else {
                    workScheduler.cancelDailyBackup()
                }
            }
        }
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()
}
