package com.televault.core.work.backup

import android.content.Context
import android.content.Intent
import androidx.core.content.ContextCompat
import com.televault.core.classifier.RuleClassifier
import com.televault.core.common.util.StructuredLogger
import com.televault.core.data.database.dao.MediaFileDao
import com.televault.core.data.database.dao.QueueDao
import com.televault.core.data.database.dao.RuleDao
import com.televault.core.data.database.entity.QueueItemEntity
import com.televault.core.data.datastore.TeleVaultPreferencesDataSource
import com.televault.core.media.scanner.MediaScanner
import com.televault.core.telegram.tdlib.TdLibClientManager
import com.televault.core.work.engine.MultiBotUploadEngine
import com.televault.core.work.service.UploadForegroundService
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class MediaBackupCoordinator @Inject constructor(
    @ApplicationContext private val context: Context,
    private val mediaScanner: MediaScanner,
    private val mediaFileDao: MediaFileDao,
    private val ruleDao: RuleDao,
    private val queueDao: QueueDao,
    private val uploadEngine: MultiBotUploadEngine,
    private val preferencesDataSource: TeleVaultPreferencesDataSource,
    private val tdLibClientManager: TdLibClientManager
) {
    /**
     * Scans media storage for new photos and media, auto-classifies them according to rules,
     * enqueues new items in the queue database, and starts the upload engine / foreground service.
     * Returns the count of newly enqueued files.
     */
    suspend fun scanAndEnqueueNewMedia(
        onProgress: ((scanned: Int, newCount: Int) -> Unit)? = null
    ): Int {
        StructuredLogger.i("MediaBackupCoordinator", "Starting media scan and enqueue pipeline")
        return try {
            try {
                tdLibClientManager.autoConnectIfConfigured()
            } catch (e: Exception) {
                StructuredLogger.w("MediaBackupCoordinator", "TDLib auto-connect warning: ${e.message}")
            }

            val newFiles = mediaScanner.scanAll { scanned, newCount ->
                StructuredLogger.d("MediaBackupCoordinator", "Scanned $scanned files ($newCount new)")
                onProgress?.invoke(scanned, newCount)
            }

            val rules = ruleDao.getActiveRulesOrdered().ifEmpty { RuleClassifier.DEFAULT_SEED_RULES }
            val prefs = preferencesDataSource.preferencesFlow.first()

            for (file in newFiles) {
                queueDao.deleteFailedByMediaFileId(file.id)
                val classification = RuleClassifier.classify(file, rules)
                mediaFileDao.update(file.copy(destinationTopic = classification.destinationTopic))
                queueDao.insert(
                    QueueItemEntity(
                        mediaFileId = file.id,
                        destinationTopic = classification.destinationTopic,
                        isEncrypted = classification.isEncrypted || prefs.globalEncryptionEnabled
                    )
                )
            }

            // Also re-classify existing pending queue items if they have blank or generic topic
            val pendingItems = queueDao.getPendingItems(200)
            for (pending in pendingItems) {
                if (pending.destinationTopic.isBlank() || pending.destinationTopic.equals("General", ignoreCase = true)) {
                    val mf = mediaFileDao.getById(pending.mediaFileId)
                    if (mf != null) {
                        val classification = RuleClassifier.classify(mf, rules)
                        mediaFileDao.update(mf.copy(destinationTopic = classification.destinationTopic))
                        queueDao.update(pending.copy(destinationTopic = classification.destinationTopic))
                    }
                }
            }

            val pendingCount = queueDao.getPendingCount()
            StructuredLogger.i("MediaBackupCoordinator", "Discovered ${newFiles.size} items. Total pending in queue: $pendingCount.")

            // Start upload engine & foreground service if new or existing pending items exist
            if (newFiles.isNotEmpty() || pendingCount > 0) {
                uploadEngine.start()
                val serviceIntent = Intent(context, UploadForegroundService::class.java)
                try {
                    ContextCompat.startForegroundService(context, serviceIntent)
                } catch (e: Exception) {
                    StructuredLogger.w("MediaBackupCoordinator", "Could not start foreground service directly: ${e.message}")
                }
            }

            newFiles.size
        } catch (e: Exception) {
            StructuredLogger.e("MediaBackupCoordinator", "Error during media scan and enqueue: ${e.message}", e)
            throw e
        }
    }
}
