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
     * stores and displays them immediately in the app, and if auto-upload is allowed (or forced),
     * enqueues them in the upload queue and starts the upload engine / foreground service.
     * Returns the count of newly discovered files.
     */
    suspend fun scanAndEnqueueNewMedia(
        forceUpload: Boolean = false,
        onProgress: ((scanned: Int, newCount: Int) -> Unit)? = null
    ): Int {
        StructuredLogger.i("MediaBackupCoordinator", "Starting media scan and processing pipeline (forceUpload=$forceUpload)")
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

            // Classify and update destination topic for new files so they are immediately displayed with correct metadata
            for (file in newFiles) {
                val classification = RuleClassifier.classify(file, rules)
                mediaFileDao.update(file.copy(destinationTopic = classification.destinationTopic))
            }

            val shouldAutoUpload = forceUpload || prefs.autoUploadNewMedia
            var enqueuedCount = 0

            if (shouldAutoUpload) {
                for (file in newFiles) {
                    // Check file size limit if configured in settings
                    if (prefs.maxUploadFileSizeMb > 0 && file.fileSizeBytes > prefs.maxUploadFileSizeMb * 1024L * 1024L) {
                        StructuredLogger.i(
                            "MediaBackupCoordinator",
                            "Skipping auto-upload for ${file.fileName}: size (${file.fileSizeBytes} bytes) exceeds limit (${prefs.maxUploadFileSizeMb} MB)"
                        )
                        continue
                    }

                    queueDao.deleteFailedByMediaFileId(file.id)
                    val classification = RuleClassifier.classify(file, rules)
                    queueDao.insert(
                        QueueItemEntity(
                            mediaFileId = file.id,
                            destinationTopic = classification.destinationTopic,
                            isEncrypted = classification.isEncrypted || prefs.globalEncryptionEnabled
                        )
                    )
                    enqueuedCount++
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
                StructuredLogger.i("MediaBackupCoordinator", "Discovered ${newFiles.size} items, enqueued $enqueuedCount. Total pending in queue: $pendingCount.")

                // Start upload engine & foreground service if new or existing pending items exist
                if (enqueuedCount > 0 || pendingCount > 0) {
                    uploadEngine.start()
                    val serviceIntent = Intent(context, UploadForegroundService::class.java)
                    try {
                        ContextCompat.startForegroundService(context, serviceIntent)
                    } catch (e: Exception) {
                        StructuredLogger.w("MediaBackupCoordinator", "Could not start foreground service directly: ${e.message}")
                    }
                }
            } else {
                StructuredLogger.i(
                    "MediaBackupCoordinator",
                    "Discovered and analyzed ${newFiles.size} new media files; displayed in app. Auto-upload is disabled."
                )
            }

            newFiles.size
        } catch (e: Exception) {
            StructuredLogger.e("MediaBackupCoordinator", "Error during media scan and processing: ${e.message}", e)
            throw e
        }
    }
}
