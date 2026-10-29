package com.televault.core.work.worker

import android.content.Context
import android.os.Build
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.televault.core.common.model.AppResult
import com.televault.core.common.util.StructuredLogger
import com.televault.core.data.database.dao.BackupDao
import com.televault.core.data.database.dao.BotDao
import com.televault.core.data.database.dao.TopicCacheDao
import com.televault.core.data.database.entity.BackupRecordEntity
import com.televault.core.data.database.entity.TopicCacheEntity
import com.televault.core.data.datastore.TeleVaultPreferencesDataSource
import com.televault.core.telegram.client.TelegramApiClient
import com.televault.core.telegram.gateway.TelegramUploadGateway
import com.televault.core.telegram.gateway.UploadItem
import com.televault.core.work.backup.DatabaseBackupManager
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream

@HiltWorker
class ScheduledBackupWorker @AssistedInject constructor(
    @Assisted private val context: Context,
    @Assisted params: WorkerParameters,
    private val databaseBackupManager: DatabaseBackupManager,
    private val backupDao: BackupDao,
    private val botDao: BotDao,
    private val topicCacheDao: TopicCacheDao,
    private val apiClient: TelegramApiClient,
    private val telegramUploadGateway: TelegramUploadGateway,
    private val preferencesDataSource: TeleVaultPreferencesDataSource,
    private val mediaBackupCoordinator: com.televault.core.work.backup.MediaBackupCoordinator
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        StructuredLogger.i("ScheduledBackupWorker", "Starting scheduled backup and media sync")

        // 0. Automatically scan & backup new media according to rules
        try {
            val enqueued = mediaBackupCoordinator.scanAndEnqueueNewMedia()
            StructuredLogger.i("ScheduledBackupWorker", "Scheduled media scan completed: $enqueued new items enqueued")
        } catch (e: Exception) {
            StructuredLogger.w("ScheduledBackupWorker", "Scheduled media scan error: ${e.message}")
        }

        var backupFile: File? = null
        try {
            // 1. Create encrypted SQLite database snapshot with Tink AEAD
            backupFile = databaseBackupManager.createEncryptedBackupFile()

            val recordId = backupDao.insert(
                BackupRecordEntity(
                    filePath = backupFile.absolutePath,
                    fileSizeBytes = backupFile.length(),
                    status = "LOCAL_ONLY"
                )
            )

            // Rotate local backups (keep last 5)
            backupDao.pruneOldBackups(keepCount = 5)

            // 2. Dispatch encrypted backup to Telegram cloud
            val timestamp = System.currentTimeMillis()
            val caption = "#televault_backup_v1 timestamp=$timestamp size=${backupFile.length()} device=${Build.MODEL}\n💾 <b>TeleVault Encrypted Cloud Backup</b>"

            val prefs = preferencesDataSource.preferencesFlow.first()
            val isUserAccount = prefs.activeConnectionMode.equals("USER_ACCOUNT", ignoreCase = true) ||
                    prefs.activeConnectionMode.equals("MTPROTO_USER", ignoreCase = true)

            val uploadTask = UploadItem(
                id = "db_backup_$timestamp",
                fileName = backupFile.name,
                mimeType = "application/octet-stream",
                fileSizeBytes = backupFile.length(),
                caption = caption,
                inputStreamProvider = { FileInputStream(backupFile) },
                localFile = backupFile,
                destinationTopic = "Backups"
            )

            StructuredLogger.i("ScheduledBackupWorker", "Uploading encrypted backup via gateway (mode=${prefs.activeConnectionMode})")
            val uploadResult = telegramUploadGateway.uploadFile(uploadTask)

            if (uploadResult is AppResult.Success) {
                val msgId = uploadResult.data.messageId
                backupDao.markPinned(recordId, msgId)

                // If in Bot API mode with supergroup, unpin previous and pin new
                if (!isUserAccount && prefs.supergroupChatId.isNotBlank()) {
                    val activeBots = botDao.getAvailableBots()
                    if (activeBots.isNotEmpty()) {
                        val botToken = activeBots.first().token
                        val previousPinned = backupDao.getLatestPinned()
                        val prevMsgId = previousPinned?.telegramMessageId
                        if (prevMsgId != null) {
                            apiClient.unpinChatMessage(botToken, prefs.supergroupChatId, prevMsgId)
                        }
                        apiClient.pinChatMessage(botToken, prefs.supergroupChatId, msgId, disableNotification = true)
                    }
                }

                StructuredLogger.i("ScheduledBackupWorker", "Database backup uploaded successfully (MsgId: $msgId)")
            } else {
                val err = (uploadResult as? AppResult.Error)?.message ?: "Unknown upload failure"
                StructuredLogger.w("ScheduledBackupWorker", "Cloud backup upload failed: $err")
            }

            Result.success()
        } catch (e: Exception) {
            StructuredLogger.e("ScheduledBackupWorker", "Backup failed: ${e.message}", e)
            Result.retry()
        }
    }
}
