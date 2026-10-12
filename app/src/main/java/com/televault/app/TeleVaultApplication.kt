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

        // Register ContentObserver if auto-upload is enabled
        appScope.launch {
            val prefs = preferencesDataSource.preferencesFlow.first()
            if (prefs.autoUploadNewMedia) {
                mediaContentObserver.startListening {
                    workScheduler.triggerUploadWork(prefs)
                }
            }
        }
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()
}
