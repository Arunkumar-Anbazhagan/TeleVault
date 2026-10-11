package com.televault.core.work.worker

import android.content.Context
import androidx.hilt.work.HiltWorker
import androidx.work.CoroutineWorker
import androidx.work.WorkerParameters
import com.televault.core.common.model.AppResult
import com.televault.core.common.util.StructuredLogger
import com.televault.core.data.database.TeleVaultDatabase
import com.televault.core.data.database.dao.BackupDao
import com.televault.core.data.database.dao.BotDao
import com.televault.core.data.database.dao.TopicCacheDao
import com.televault.core.data.database.entity.BackupRecordEntity
import com.televault.core.data.database.entity.TopicCacheEntity
import com.televault.core.data.datastore.TeleVaultPreferencesDataSource
import com.televault.core.telegram.client.TelegramApiClient
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.GZIPOutputStream

@HiltWorker
class ScheduledBackupWorker @AssistedInject constructor(
    @Assisted private val context: Context,
    @Assisted params: WorkerParameters,
    private val database: TeleVaultDatabase,
    private val backupDao: BackupDao,
    private val botDao: BotDao,
    private val topicCacheDao: TopicCacheDao,
    private val apiClient: TelegramApiClient,
    private val preferencesDataSource: TeleVaultPreferencesDataSource
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result = withContext(Dispatchers.IO) {
        StructuredLogger.i("ScheduledBackupWorker", "Starting scheduled database backup")

        try {
            // 1. Local Backup with VACUUM INTO
            val timeStamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
            val backupsDir = File(context.filesDir, "backups").apply { if (!exists()) mkdirs() }
            val rawDbSnapshot = File(backupsDir, "televault_snapshot_$timeStamp.db")
            val compressedGzFile = File(backupsDir, "televault_backup_$timeStamp.db.gz")

            // Checkpoint WAL and VACUUM INTO snapshot
            database.checkpoint()
            database.vacuumInto(rawDbSnapshot)

            // Compress to .db.gz
            FileInputStream(rawDbSnapshot).use { rawIn ->
                GZIPOutputStream(FileOutputStream(compressedGzFile)).use { gzOut ->
                    rawIn.copyTo(gzOut)
                }
            }
            rawDbSnapshot.delete()

            val recordId = backupDao.insert(
                BackupRecordEntity(
                    filePath = compressedGzFile.absolutePath,
                    fileSizeBytes = compressedGzFile.length(),
                    status = "LOCAL_ONLY"
                )
            )

            // Rotate local backups (keep last 5)
            backupDao.pruneOldBackups(keepCount = 5)

            // 2. Cloud Backup to Telegram "Backups" topic
            val prefs = preferencesDataSource.preferencesFlow.first()
            val supergroupId = prefs.supergroupChatId
            val activeBots = botDao.getAvailableBots()

            if (supergroupId.isNotBlank() && activeBots.isNotEmpty()) {
                val bot = activeBots.first()

                // Resolve "Backups" forum topic
                val topicThreadId = resolveBackupsTopic(bot.token, supergroupId)

                val uploadResult = apiClient.sendDocument(
                    botToken = bot.token,
                    chatId = supergroupId,
                    messageThreadId = topicThreadId,
                    inputStreamProvider = { FileInputStream(compressedGzFile) },
                    contentLength = compressedGzFile.length(),
                    fileName = compressedGzFile.name,
                    mimeType = "application/gzip",
                    caption = "💾 <b>Automated TeleVault Database Backup</b>\nTimestamp: $timeStamp\nSize: ${compressedGzFile.length()} bytes"
                )

                if (uploadResult is AppResult.Success) {
                    val msgId = uploadResult.data.messageId

                    // Unpin previous pinned backup
                    val previousPinned = backupDao.getLatestPinned()
                    val prevMsgId = previousPinned?.telegramMessageId
                    if (prevMsgId != null) {
                        apiClient.unpinChatMessage(bot.token, supergroupId, prevMsgId)
                    }

                    // Pin newest backup
                    apiClient.pinChatMessage(bot.token, supergroupId, msgId, disableNotification = true)

                    backupDao.unpinAll()
                    backupDao.markPinned(recordId, msgId)
                    StructuredLogger.i("ScheduledBackupWorker", "Cloud backup uploaded and pinned successfully (Msg: $msgId)")
                } else {
                    StructuredLogger.w("ScheduledBackupWorker", "Cloud upload failed: ${(uploadResult as AppResult.Error).message}")
                }
            }

            Result.success()
        } catch (e: Exception) {
            StructuredLogger.e("ScheduledBackupWorker", "Backup failed: ${e.message}", e)
            Result.retry()
        }
    }

    private suspend fun resolveBackupsTopic(botToken: String, supergroupId: String): Long? {
        val topicName = "Backups"
        val cached = topicCacheDao.getTopic(topicName, supergroupId)
        if (cached != null) return cached.messageThreadId

        val createResult = apiClient.createForumTopic(botToken, supergroupId, topicName)
        return if (createResult is AppResult.Success) {
            val newTopic = createResult.data
            topicCacheDao.insertOrUpdate(
                TopicCacheEntity(
                    topicName = topicName,
                    messageThreadId = newTopic.messageThreadId,
                    supergroupId = supergroupId
                )
            )
            newTopic.messageThreadId
        } else {
            null
        }
    }
}
