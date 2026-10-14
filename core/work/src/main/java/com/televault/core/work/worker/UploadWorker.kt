package com.televault.core.work.worker

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.televault.core.common.util.StructuredLogger
import com.televault.core.data.database.dao.QueueDao
import com.televault.core.data.datastore.TeleVaultPreferencesDataSource
import com.televault.core.telegram.tdlib.TdLibClientManager
import com.televault.core.work.service.UploadForegroundService
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.flow.first

@HiltWorker
class UploadWorker @AssistedInject constructor(
    @Assisted private val context: Context,
    @Assisted params: WorkerParameters,
    private val queueDao: QueueDao,
    private val preferencesDataSource: TeleVaultPreferencesDataSource,
    private val tdLibClientManager: TdLibClientManager,
    private val mediaBackupCoordinator: com.televault.core.work.backup.MediaBackupCoordinator
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        StructuredLogger.i("UploadWorker", "Checking pending uploads in background")

        try {
            tdLibClientManager.autoConnectIfConfigured()
        } catch (e: Exception) {
            StructuredLogger.w("UploadWorker", "TDLib auto-connect warning: ${e.message}")
        }

        try {
            mediaBackupCoordinator.scanAndEnqueueNewMedia()
        } catch (e: Exception) {
            StructuredLogger.w("UploadWorker", "Media scan warning: ${e.message}")
        }

        val pending = queueDao.getPendingItems(1)
        if (pending.isEmpty()) {
            StructuredLogger.d("UploadWorker", "No pending uploads found. Finished.")
            return Result.success()
        }

        // Start foreground service to perform parallel uploads
        val serviceIntent = Intent(context, UploadForegroundService::class.java)
        try {
            ContextCompat.startForegroundService(context, serviceIntent)
            StructuredLogger.i("UploadWorker", "Started UploadForegroundService from WorkManager")
        } catch (e: Exception) {
            StructuredLogger.e("UploadWorker", "Failed to start foreground service: ${e.message}", e)
            return Result.retry()
        }

        return Result.success()
    }
}
