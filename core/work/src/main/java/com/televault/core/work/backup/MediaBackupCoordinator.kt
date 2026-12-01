package com.televault.core.work.backup

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.core.content.ContextCompat
import com.televault.core.classifier.ClassificationResult
import com.televault.core.classifier.RuleClassifier
import com.televault.core.classifier.SmartTagger
import com.televault.core.common.util.StructuredLogger
import com.televault.core.data.database.dao.MediaFileDao
import com.televault.core.data.database.dao.QueueDao
import com.televault.core.data.database.dao.RuleDao
import com.televault.core.data.database.entity.MediaFileEntity
import com.televault.core.data.database.entity.QueueItemEntity
import com.televault.core.data.database.entity.RuleEntity
import com.televault.core.data.datastore.TeleVaultPreferencesDataSource
import com.televault.core.data.datastore.UserPreferences
import com.televault.core.media.scanner.MediaScanner
import com.televault.core.telegram.tdlib.TdLibClientManager
import com.televault.core.work.engine.MultiBotUploadEngine
import com.televault.core.work.service.UploadForegroundService
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import java.util.concurrent.ConcurrentHashMap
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
    private val tdLibClientManager: TdLibClientManager,
    private val smartTagger: SmartTagger
) {
    constructor(
        context: Context,
        mediaScanner: MediaScanner,
        mediaFileDao: MediaFileDao,
        ruleDao: RuleDao,
        queueDao: QueueDao,
        uploadEngine: MultiBotUploadEngine,
        preferencesDataSource: TeleVaultPreferencesDataSource,
        tdLibClientManager: TdLibClientManager
    ) : this(
        context = context,
        mediaScanner = mediaScanner,
        mediaFileDao = mediaFileDao,
        ruleDao = ruleDao,
        queueDao = queueDao,
        uploadEngine = uploadEngine,
        preferencesDataSource = preferencesDataSource,
        tdLibClientManager = tdLibClientManager,
        smartTagger = SmartTagger()
    )

    private val _pendingNewFolders = MutableStateFlow<List<String>>(emptyList())
    val pendingNewFolders: StateFlow<List<String>> = _pendingNewFolders.asStateFlow()
    private val dismissedFolders = ConcurrentHashMap.newKeySet<String>()

    fun dismissNewFolder(folderName: String) {
        dismissedFolders.add(folderName.lowercase())
        _pendingNewFolders.value = _pendingNewFolders.value.filterNot { it.equals(folderName, ignoreCase = true) }
    }

    private suspend fun classifyFile(
        file: MediaFileEntity,
        rules: List<RuleEntity>,
        enableSmartTagging: Boolean
    ): ClassificationResult {
        val initial = RuleClassifier.classify(file, rules)
        if (initial.matchedRuleName == null && enableSmartTagging && file.mimeType.startsWith("image/", ignoreCase = true)) {
            val tag = smartTagger.labelImageFromUri(context, Uri.parse(file.uri))
            if (!tag.isNullOrBlank()) {
                return RuleClassifier.classify(file, rules, smartTagFallback = tag)
            }
        }
        return initial
    }

    private fun isSupergroupDestination(prefs: UserPreferences): Boolean {
        val isUserAccount = prefs.activeConnectionMode.equals("USER_ACCOUNT", ignoreCase = true) ||
            prefs.activeConnectionMode.equals("MTPROTO_USER", ignoreCase = true)
        return if (isUserAccount) {
            prefs.mtprotoTargetChatId != 0L && prefs.mtprotoTargetType.equals("SUPERGROUP", ignoreCase = true)
        } else {
            prefs.supergroupChatId.isNotBlank()
        }
    }

    private fun extractFolderName(relativePath: String, fileName: String): String? {
        val normalized = relativePath.replace('\\', '/').trim('/')
        val folderPath = if (normalized.endsWith("/$fileName", ignoreCase = true)) {
            normalized.removeSuffix("/$fileName")
        } else if (normalized.equals(fileName, ignoreCase = true)) {
            ""
        } else {
            normalized
        }
        val segment = folderPath.split('/').lastOrNull { it.isNotBlank() } ?: return null
        return segment.takeIf { it.isNotBlank() }
    }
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
            val isSupergroup = isSupergroupDestination(prefs)
            val discoveredFolders = linkedSetOf<String>()

            // Classify and update destination topic for new files so they are immediately displayed with correct metadata
            val classifications = HashMap<String, ClassificationResult>(newFiles.size)
            for (file in newFiles) {
                val classification = classifyFile(file, rules, prefs.enableSmartTagging)
                classifications[file.id] = classification
                mediaFileDao.update(file.copy(destinationTopic = classification.destinationTopic))

                if (isSupergroup) {
                    val folderName = extractFolderName(file.relativePath, file.fileName)
                    if (folderName != null && !dismissedFolders.contains(folderName.lowercase())) {
                        val hasDedicatedRule = rules.any { r ->
                            r.destinationTopic.equals(folderName, ignoreCase = true) ||
                                (r.pathPattern?.contains(folderName, ignoreCase = true) == true)
                        }
                        if (!hasDedicatedRule) {
                            discoveredFolders.add(folderName)
                        }
                    }
                }
            }

            if (discoveredFolders.isNotEmpty()) {
                val current = _pendingNewFolders.value.toMutableList()
                for (folder in discoveredFolders) {
                    if (current.none { it.equals(folder, ignoreCase = true) }) {
                        current.add(folder)
                    }
                }
                _pendingNewFolders.value = current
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
                    val classification = classifications[file.id] ?: classifyFile(file, rules, prefs.enableSmartTagging)
                    queueDao.insert(
                        QueueItemEntity(
                            mediaFileId = file.id,
                            destinationTopic = classification.destinationTopic,
                            isEncrypted = classification.isEncrypted || prefs.globalEncryptionEnabled
                        )
                    )
                    enqueuedCount++
                }

                // Re-classify existing pending queue items so rule updates always take effect
                val pendingItems = queueDao.getPendingItems(200)
                for (pending in pendingItems) {
                    val mf = mediaFileDao.getById(pending.mediaFileId)
                    if (mf != null) {
                        val classification = classifyFile(mf, rules, prefs.enableSmartTagging)
                        if (mf.destinationTopic != classification.destinationTopic) {
                            mediaFileDao.update(mf.copy(destinationTopic = classification.destinationTopic))
                        }
                        if (pending.destinationTopic != classification.destinationTopic || pending.destinationTopic.equals("General", ignoreCase = true)) {
                            queueDao.update(
                                pending.copy(
                                    destinationTopic = classification.destinationTopic,
                                    isEncrypted = classification.isEncrypted || prefs.globalEncryptionEnabled
                                )
                            )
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
