package com.televault.core.work.engine

import android.content.Context
import android.net.Uri
import com.televault.core.common.model.AppResult
import com.televault.core.common.model.CaptionVariables
import com.televault.core.common.model.UploadStatus
import com.televault.core.common.util.CaptionBuilder
import com.televault.core.common.util.StructuredLogger
import com.televault.core.common.util.TelegramChatIdHelper
import com.televault.core.crypto.CryptoManager
import com.televault.core.classifier.RuleClassifier
import com.televault.core.classifier.SmartTagger
import com.televault.core.data.database.dao.BotDao
import com.televault.core.data.database.dao.MediaFileDao
import com.televault.core.data.database.dao.QueueDao
import com.televault.core.data.database.dao.RuleDao
import com.televault.core.data.database.dao.TopicCacheDao
import com.televault.core.data.database.entity.BotEntity
import com.televault.core.data.database.entity.MediaFileEntity
import com.televault.core.data.database.entity.QueueItemEntity
import com.televault.core.data.database.entity.TopicCacheEntity
import com.televault.core.data.datastore.TeleVaultPreferencesDataSource
import com.televault.core.media.metadata.ExifMetadataExtractor
import com.televault.core.media.preview.PreviewGenerator
import com.televault.core.telegram.client.TelegramApiClient
import com.televault.core.telegram.pool.BotPoolManager
import com.televault.core.telegram.pool.BotRateLimiter
import java.io.ByteArrayInputStream
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.io.FileInputStream
import java.io.FileOutputStream
import java.io.InputStream
import java.util.concurrent.atomic.AtomicBoolean
import javax.inject.Inject
import javax.inject.Singleton

data class EngineProgress(
    val isRunning: Boolean = false,
    val isPaused: Boolean = false,
    val pendingCount: Int = 0,
    val uploadingCount: Int = 0,
    val doneCount: Int = 0,
    val failedCount: Int = 0,
    val currentFileName: String = "",
    val activeBotsCount: Int = 0,
    val uploadSpeedBps: Long = 0L
)

@Singleton
class MultiBotUploadEngine @Inject constructor(
    @ApplicationContext private val context: Context,
    private val queueDao: QueueDao,
    private val mediaFileDao: MediaFileDao,
    private val botDao: BotDao,
    private val topicCacheDao: TopicCacheDao,
    private val apiClient: TelegramApiClient,
    private val botPoolManager: BotPoolManager,
    private val botRateLimiter: BotRateLimiter,
    private val cryptoManager: CryptoManager,
    private val preferencesDataSource: TeleVaultPreferencesDataSource,
    private val telegramUploadGateway: com.televault.core.telegram.gateway.TelegramUploadGateway,
    private val uploadDao: com.televault.core.data.database.dao.UploadDao,
    private val tdlibChannelResolver: com.televault.core.telegram.tdlib.TdlibChannelResolver,
    private val ruleDao: com.televault.core.data.database.dao.RuleDao,
    private val smartTagger: SmartTagger
) {

    private val engineScope = CoroutineScope(Dispatchers.IO)
    private var engineJob: Job? = null
    private val isPaused = AtomicBoolean(false)
    private val isRunning = AtomicBoolean(false)

    private val _progressFlow = MutableStateFlow(EngineProgress())
    val progressFlow: StateFlow<EngineProgress> = _progressFlow.asStateFlow()

    private var onProgressNotification: ((fileName: String, completed: Int, total: Int, percent: Int, paused: Boolean) -> Unit)? = null

    fun setNotificationCallback(callback: (fileName: String, completed: Int, total: Int, percent: Int, paused: Boolean) -> Unit) {
        onProgressNotification = callback
    }

    /**
     * Starts the multi-bot worker pool processing pending queue items.
     */
    @Synchronized
    fun start() {
        if (isRunning.get()) return
        isRunning.set(true)
        isPaused.set(false)

        engineJob = engineScope.launch {
            // Clean up any items stuck in UPLOADING state from previous process run
            queueDao.resetStuckUploading()
            uploadDao.resetAllStaleUploading()

            val prefs = preferencesDataSource.preferencesFlow.first()
            if (prefs.customBotApiServerUrl.isNotBlank()) {
                apiClient.setCustomBaseUrl(prefs.customBotApiServerUrl)
            }
            telegramUploadGateway.ensureReady()

            while (isActive && isRunning.get()) {
                if (isPaused.get()) {
                    delay(1000L)
                    continue
                }

                // Recover any items that might have been left stuck in UPLOADING state
                queueDao.resetStuckUploading()

                val isUserAccount = prefs.activeConnectionMode.equals("USER_ACCOUNT", ignoreCase = true) ||
                    prefs.activeConnectionMode.equals("MTPROTO_USER", ignoreCase = true)
                val activeBots = if (isUserAccount) emptyList() else botDao.getAvailableBots()
                if (!isUserAccount && activeBots.isEmpty()) {
                    StructuredLogger.w("MultiBotUploadEngine", "No active bots in pool. Waiting...")
                    updateEngineState(activeBotsCount = 0)
                    delay(3000L)
                    continue
                }

                // Batch fetch pending items
                val batchLimit = if (isUserAccount) 2 else activeBots.size.coerceIn(1, 10)
                val pendingItems = queueDao.getPendingItems(batchLimit)
                if (pendingItems.isEmpty()) {
                    updateEngineState(activeBotsCount = if (isUserAccount) 1 else activeBots.size)
                    delay(2000L)
                    continue
                }

                // Worker pool with Channel distribution
                val taskChannel = Channel<QueueItemEntity>(capacity = batchLimit)
                val workerJobs = if (isUserAccount) {
                    (1..batchLimit).map {
                        launch {
                            for (task in taskChannel) {
                                if (!isActive || isPaused.get()) break
                                processUploadTask(task, null)
                            }
                        }
                    }
                } else {
                    activeBots.map { bot ->
                        launch {
                            for (task in taskChannel) {
                                if (!isActive || isPaused.get()) break
                                processUploadTask(task, bot)
                            }
                        }
                    }
                }

                for (task in pendingItems) {
                    taskChannel.send(task)
                }
                taskChannel.close()

                workerJobs.forEach { it.join() }
            }
        }
    }

    fun pause() {
        isPaused.set(true)
        engineScope.launch { queueDao.pauseAll() }
        _progressFlow.value = _progressFlow.value.copy(isPaused = true)
    }

    fun resume() {
        isPaused.set(false)
        engineScope.launch { queueDao.resumeAll() }
        _progressFlow.value = _progressFlow.value.copy(isPaused = false)
    }

    fun stop() {
        isRunning.set(false)
        isPaused.set(false)
        engineJob?.cancel()
        engineJob = null
        _progressFlow.value = EngineProgress()
    }

    private suspend fun processUploadTask(item: QueueItemEntity, bot: BotEntity?) {
        try {
            val completed = kotlinx.coroutines.withTimeoutOrNull(240_000L) {
                doProcessUploadTask(item, bot)
                true
            }
            if (completed == null) {
                val err = "Upload task timed out after 4 minutes"
                StructuredLogger.e("MultiBotUploadEngine", "$err for queue item ${item.id}")
                queueDao.recordAttempt(item.id, UploadStatus.FAILED, err)
            }
        } catch (e: Exception) {
            StructuredLogger.e("MultiBotUploadEngine", "Failed upload task for item ${item.id}: ${e.message}", e)
            queueDao.recordAttempt(item.id, UploadStatus.FAILED, e.message ?: "Upload task failed")
        }
    }

    private suspend fun doProcessUploadTask(item: QueueItemEntity, bot: BotEntity?) {
        val prefs = preferencesDataSource.preferencesFlow.first()
        val isUserAccount = prefs.activeConnectionMode.equals("USER_ACCOUNT", ignoreCase = true) ||
            prefs.activeConnectionMode.equals("MTPROTO_USER", ignoreCase = true)
        val supergroupId = TelegramChatIdHelper.sanitizeChatId(prefs.supergroupChatId)
        if (!isUserAccount && (supergroupId.isBlank() || !TelegramChatIdHelper.isValidSupergroupId(supergroupId))) {
            val err = if (supergroupId.isBlank()) {
                "Supergroup Chat ID is not configured in settings"
            } else {
                "Invalid Supergroup ID '$supergroupId'. Telegram supergroup IDs must start with -100 (e.g. -1002458921820)"
            }
            StructuredLogger.e("MultiBotUploadEngine", err)
            queueDao.recordAttempt(item.id, UploadStatus.FAILED, err)
            return
        }

        val mediaFile = mediaFileDao.getById(item.mediaFileId)
        if (mediaFile == null) {
            queueDao.recordAttempt(item.id, UploadStatus.FAILED, "Media file record not found")
            return
        }

        // Mark uploading
        queueDao.updateProgress(
            id = item.id,
            status = UploadStatus.UPLOADING,
            botToken = bot?.token ?: "MTPROTO_USER",
            progress = 0,
            error = null
        )

        updateEngineState(currentFile = mediaFile.fileName)

        // 1. Dry Run Mode Check
        if (prefs.dryRunMode) {
            delay(1000L) // Simulate network upload
            StructuredLogger.i("MultiBotUploadEngine", "[DRY RUN] Simulated upload for ${mediaFile.fileName} to topic '${item.destinationTopic}'")
            queueDao.updateStatus(item.id, UploadStatus.DONE)
            return
        }

        val targetChatId = if (isUserAccount) {
            if (prefs.mtprotoTargetChatId != 0L) prefs.mtprotoTargetChatId else null
        } else {
            supergroupId.toLongOrNull()
        }

        // Fast Deduplication Check: if already uploaded to this target chat, skip immediately
        if (targetChatId != null && targetChatId != 0L) {
            val existingUpload = uploadDao.findBySha256AndChatId(mediaFile.sha256Hash, targetChatId)
            if (existingUpload != null && existingUpload.status == "uploaded") {
                StructuredLogger.i("MultiBotUploadEngine", "File ${mediaFile.fileName} already uploaded to chat $targetChatId (Msg: ${existingUpload.messageId}). Skipping duplicate.")
                mediaFileDao.markUploaded(
                    id = mediaFile.id,
                    uploadedAt = existingUpload.uploadedAt ?: System.currentTimeMillis(),
                    msgId = existingUpload.messageId,
                    fileId = existingUpload.remoteFileUniqueId
                )
                queueDao.updateStatus(item.id, UploadStatus.DONE)
                return
            }
            // Mark uploading to prevent concurrent duplicate sends
            uploadDao.markUploading(mediaFile.sha256Hash, targetChatId)
        }

        // 1.5 Determine and persist the effective topic for the media item using current rules (+ Smart Tagging if enabled)
        val activeRules = try { ruleDao.getActiveRulesOrdered() } catch (e: Exception) { emptyList() }
        val rules = if (activeRules.isNotEmpty()) activeRules else RuleClassifier.DEFAULT_SEED_RULES
        var classified = RuleClassifier.classify(mediaFile, rules)
        if (classified.matchedRuleName == null && prefs.enableSmartTagging && mediaFile.mimeType.startsWith("image/", ignoreCase = true)) {
            val tag = smartTagger.labelImageFromUri(context, Uri.parse(mediaFile.uri))
            if (!tag.isNullOrBlank()) {
                classified = RuleClassifier.classify(mediaFile, rules, smartTagFallback = tag)
            }
        }
        val effectiveTopic = classified.destinationTopic
        if (item.destinationTopic != effectiveTopic || mediaFile.destinationTopic != effectiveTopic) {
            try {
                if (item.destinationTopic != effectiveTopic) {
                    queueDao.update(item.copy(destinationTopic = effectiveTopic, isEncrypted = classified.isEncrypted || item.isEncrypted))
                }
                if (mediaFile.destinationTopic != effectiveTopic) {
                    mediaFileDao.update(mediaFile.copy(destinationTopic = effectiveTopic))
                }
            } catch (e: Exception) {
                StructuredLogger.w("MultiBotUploadEngine", "Failed to update item destinationTopic: ${e.message}")
            }
        }

        // 2. Resolve Topic Thread ID (forum topic creation for user account or bot mode)
        val threadId = if (isUserAccount && targetChatId != null && targetChatId != 0L) {
            if (!effectiveTopic.isNullOrBlank() && prefs.mtprotoTargetType != "SAVED_MESSAGES" && prefs.mtprotoTargetType != "CHANNEL") {
                when (val topicRes = tdlibChannelResolver.getOrCreateTopic(targetChatId, effectiveTopic)) {
                    is AppResult.Success -> topicRes.data
                    is AppResult.Error -> {
                        if (prefs.mtprotoTargetType.equals("SUPERGROUP", ignoreCase = true)) {
                            val err = "Topic resolution failed for '$effectiveTopic': ${topicRes.message}"
                            StructuredLogger.e("MultiBotUploadEngine", err)
                            queueDao.recordAttempt(item.id, UploadStatus.FAILED, err)
                            return
                        }
                        null
                    }
                    else -> null
                }
            } else null
        } else if (bot != null && supergroupId.isNotBlank()) {
            val resolvedThreadId = resolveForumTopic(bot.token, supergroupId, effectiveTopic)
            if (resolvedThreadId == null) {
                val err = "Could not resolve or create forum topic '$effectiveTopic' in $supergroupId"
                StructuredLogger.e("MultiBotUploadEngine", err)
                queueDao.recordAttempt(item.id, UploadStatus.FAILED, err)
                return
            }
            resolvedThreadId
        } else {
            null
        }

        // 3. Rate limiter check before network transmission (Bot mode only)
        if (bot != null && supergroupId.isNotBlank()) {
            botRateLimiter.acquirePermission(bot.token, supergroupId)
        }

        // 4. Check Configured File Size Limit & Bot API Limits
        if (prefs.maxUploadFileSizeMb > 0 && mediaFile.fileSizeBytes > prefs.maxUploadFileSizeMb * 1024L * 1024L) {
            val limitMsg = "File size (${CaptionBuilder.formatFileSize(mediaFile.fileSizeBytes)}) exceeds configured upload limit (${prefs.maxUploadFileSizeMb} MB)."
            StructuredLogger.w("MultiBotUploadEngine", limitMsg)
            queueDao.recordAttempt(item.id, UploadStatus.FAILED, limitMsg)
            return
        }

        if (!isUserAccount) {
            val maxBotApiBytes = if (prefs.customBotApiServerUrl.isNotBlank()) 2000L * 1024 * 1024 else 49L * 1024 * 1024
            if (mediaFile.fileSizeBytes > maxBotApiBytes) {
                val limitMsg = "File size (${CaptionBuilder.formatFileSize(mediaFile.fileSizeBytes)}) exceeds Telegram Bot limit (50 MB). Switch to User Account mode or set custom Bot API server URL."
                StructuredLogger.e("MultiBotUploadEngine", limitMsg)
                queueDao.recordAttempt(item.id, UploadStatus.FAILED, limitMsg)
                return
            }
        }

        // 5. Build Rich Caption
        val captionVars = CaptionVariables(
            fileName = mediaFile.fileName,
            relativePath = mediaFile.relativePath,
            fileSizeBytes = mediaFile.fileSizeBytes,
            width = mediaFile.width,
            height = mediaFile.height,
            dateTakenEpochMs = mediaFile.dateTakenEpochMs,
            dateAddedEpochMs = mediaFile.dateAddedEpochMs,
            extension = mediaFile.fileName.substringAfterLast('.', "file"),
            topicName = effectiveTopic,
            deviceShortId = ExifMetadataExtractor.extract(null, mediaFile.fileName, 0).deviceShortId,
            deviceModel = ExifMetadataExtractor.extract(null, mediaFile.fileName, 0).deviceModel,
            sha256Hash = mediaFile.sha256Hash
        )

        val richCaption = CaptionBuilder.buildCaption(
            vars = captionVars,
            template = prefs.captionTemplate,
            hidePath = prefs.hideRelativePath,
            hideDeviceId = prefs.hideDeviceId
        )

        // 6. Handle Encryption
        val shouldEncrypt = item.isEncrypted || prefs.globalEncryptionEnabled
        var tempEncryptedFile: File? = null

        val (streamProvider, uploadLength, uploadName, uploadMime) = if (shouldEncrypt) {
            tempEncryptedFile = withContext(Dispatchers.IO) {
                val encDir = File(context.cacheDir, "enc_${System.currentTimeMillis()}_${java.util.UUID.randomUUID().toString().take(6)}").apply { mkdirs() }
                val temp = File(encDir, "${mediaFile.fileName}.enc")
                context.contentResolver.openInputStream(Uri.parse(mediaFile.uri))?.use { rawIn ->
                    FileOutputStream(temp).use { encOut ->
                        cryptoManager.encryptStream(rawIn, encOut)
                    }
                }
                temp
            }
            UploadStreamInfo(
                provider = { FileInputStream(tempEncryptedFile) },
                length = tempEncryptedFile.length(),
                fileName = "${mediaFile.fileName}.enc",
                mimeType = "application/octet-stream"
            )
        } else {
            UploadStreamInfo(
                provider = { context.contentResolver.openInputStream(Uri.parse(mediaFile.uri)) ?: throw IllegalStateException("Cannot open URI") },
                length = mediaFile.fileSizeBytes,
                fileName = mediaFile.fileName,
                mimeType = mediaFile.mimeType
            )
        }

        // 7. Generate Previews/Thumbnails for Images & Videos
        val isImage = mediaFile.mimeType.startsWith("image/")
        val isVideo = mediaFile.mimeType.startsWith("video/")
        val rawStreamProvider: () -> java.io.InputStream = {
            context.contentResolver.openInputStream(Uri.parse(mediaFile.uri)) ?: throw IllegalStateException("Cannot open URI")
        }

        val previewsEnabled = prefs.uploadPreviewsEnabled

        val resEnum = com.televault.core.media.preview.PreviewResolution.fromString(prefs.previewResolution)
        val previewBytes = if (previewsEnabled && !shouldEncrypt && isImage) {
            try {
                PreviewGenerator.generatePreview(
                    inputStreamProvider = rawStreamProvider,
                    maxDimension = resEnum.maxDimension,
                    quality = resEnum.quality
                )
            } catch (e: Exception) {
                StructuredLogger.w("MultiBotUploadEngine", "Preview generation failed for ${mediaFile.fileName}: ${e.message}")
                null
            }
        } else null

        val thumbBytes = if (previewsEnabled && (isImage || isVideo)) {
            try {
                PreviewGenerator.generatePreview(
                    inputStreamProvider = rawStreamProvider,
                    maxDimension = 320,
                    quality = 70
                )
            } catch (e: Exception) {
                StructuredLogger.w("MultiBotUploadEngine", "Thumbnail extraction failed for ${mediaFile.fileName}: ${e.message}")
                null
            }
        } else null

        // 8. Dispatch Upload via TelegramUploadGateway
        // When MTProto destination is CHANNEL or SAVED_MESSAGES, destinationTopic shouldn't be forced into topic threads
        val targetTopic = if (isUserAccount && (prefs.mtprotoTargetType == "SAVED_MESSAGES" || prefs.mtprotoTargetType == "CHANNEL")) {
            null
        } else {
            effectiveTopic
        }

        val uploadItem = com.televault.core.telegram.gateway.UploadItem(
            id = item.id.toString(),
            fileName = uploadName,
            mimeType = uploadMime,
            fileSizeBytes = uploadLength,
            caption = richCaption,
            inputStreamProvider = streamProvider,
            localFile = tempEncryptedFile,
            destinationChatId = targetChatId,
            destinationThreadId = threadId,
            destinationTopic = targetTopic,
            isUnencryptedImage = !shouldEncrypt && isImage,
            previewBytes = previewBytes,
            thumbnailBytes = thumbBytes
        )

        val uploadResult = telegramUploadGateway.uploadFile(uploadItem) { uploaded, total ->
            val pct = if (total > 0) ((uploaded * 100) / total).toInt() else 0
            onProgressNotification?.invoke(mediaFile.fileName, 0, 0, pct, false)
        }

        // Cleanup temp encrypted file if created
        tempEncryptedFile?.delete()

        // 9. Handle Result
        when (uploadResult) {
            is AppResult.Success -> {
                val res = uploadResult.data
                queueDao.updateStatus(item.id, UploadStatus.DONE)
                val uploadedAt = System.currentTimeMillis()
                mediaFileDao.markUploaded(
                    id = mediaFile.id,
                    uploadedAt = uploadedAt,
                    msgId = res.messageId,
                    fileId = res.telegramFileId
                )
                if (targetChatId != null && targetChatId != 0L) {
                    uploadDao.upsert(
                        com.televault.core.data.database.entity.UploadEntity(
                            fileKey = mediaFile.id,
                            sha256 = mediaFile.sha256Hash,
                            size = mediaFile.fileSizeBytes,
                            mime = mediaFile.mimeType,
                            localId = mediaFile.id,
                            chatId = targetChatId,
                            topicId = threadId,
                            messageId = res.messageId,
                            remoteFileUniqueId = res.telegramFileUniqueId,
                            status = "uploaded",
                            isProbableMatch = false,
                            uploadedAt = uploadedAt
                        )
                    )
                }
                StructuredLogger.i("MultiBotUploadEngine", "Uploaded ${mediaFile.fileName} successfully (Msg ID: ${res.messageId}, File ID: ${res.telegramFileId})")
            }
            is AppResult.Error -> {
                if (bot != null) {
                    botPoolManager.handleBotError(bot.id, bot.token, uploadResult.exception)
                }
                if (targetChatId != null && targetChatId != 0L) {
                    val existing = uploadDao.findBySha256AndChatId(mediaFile.sha256Hash, targetChatId)
                    if (existing != null) {
                        uploadDao.update(existing.copy(status = "failed", attempts = existing.attempts + 1))
                    }
                }
                queueDao.recordAttempt(item.id, UploadStatus.FAILED, uploadResult.message)
                StructuredLogger.e("MultiBotUploadEngine", "Upload FAILED for ${mediaFile.fileName}: ${uploadResult.message}")
            }
            is AppResult.Loading -> Unit
        }
    }

    private data class UploadStreamInfo(
        val provider: () -> InputStream,
        val length: Long,
        val fileName: String,
        val mimeType: String
    )

    private suspend fun resolveForumTopic(botToken: String, supergroupId: String, topicName: String): Long? {
        val cleanChatId = TelegramChatIdHelper.sanitizeChatId(supergroupId)
        // Normalize "General" or empty topic name to "Photos" since Telegram API rejects creating a topic named "General"
        val cleanTopicName = when {
            topicName.isBlank() || topicName.equals("General", ignoreCase = true) -> "Photos"
            else -> topicName.trim()
        }

        val cached = topicCacheDao.getTopic(cleanTopicName, cleanChatId)
        if (cached != null) return cached.messageThreadId

        val createResult = apiClient.createForumTopic(botToken, cleanChatId, cleanTopicName)
        return if (createResult is AppResult.Success) {
            val newTopic = createResult.data
            topicCacheDao.insertOrUpdate(
                TopicCacheEntity(
                    topicName = cleanTopicName,
                    messageThreadId = newTopic.messageThreadId,
                    supergroupId = cleanChatId
                )
            )
            StructuredLogger.i("MultiBotUploadEngine", "Created new forum topic '$cleanTopicName' in $cleanChatId (Thread ID: ${newTopic.messageThreadId})")
            newTopic.messageThreadId
        } else {
            val err = (createResult as? AppResult.Error)?.message ?: "unknown"
            StructuredLogger.w("MultiBotUploadEngine", "Could not create forum topic '$cleanTopicName' in $cleanChatId ($err).")
            null
        }
    }

    private fun updateEngineState(currentFile: String = "", activeBotsCount: Int = 1) {
        _progressFlow.value = _progressFlow.value.copy(
            isRunning = isRunning.get(),
            isPaused = isPaused.get(),
            currentFileName = currentFile,
            activeBotsCount = activeBotsCount
        )
    }
}
