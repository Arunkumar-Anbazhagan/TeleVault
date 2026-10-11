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
import com.televault.core.data.database.dao.BotDao
import com.televault.core.data.database.dao.MediaFileDao
import com.televault.core.data.database.dao.QueueDao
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
    private val preferencesDataSource: TeleVaultPreferencesDataSource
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

            val prefs = preferencesDataSource.preferencesFlow.first()
            if (prefs.customBotApiServerUrl.isNotBlank()) {
                apiClient.setCustomBaseUrl(prefs.customBotApiServerUrl)
            }

            while (isActive && isRunning.get()) {
                if (isPaused.get()) {
                    delay(1000L)
                    continue
                }

                val activeBots = botDao.getAvailableBots()
                if (activeBots.isEmpty()) {
                    StructuredLogger.w("MultiBotUploadEngine", "No active bots in pool. Waiting...")
                    updateEngineState(activeBotsCount = 0)
                    delay(3000L)
                    continue
                }

                // Batch fetch pending items
                val batchLimit = activeBots.size.coerceIn(1, 10)
                val pendingItems = queueDao.getPendingItems(batchLimit)
                if (pendingItems.isEmpty()) {
                    updateEngineState(activeBotsCount = activeBots.size)
                    delay(2000L)
                    continue
                }

                // Worker pool with Channel distribution
                val taskChannel = Channel<QueueItemEntity>(capacity = batchLimit)
                val workerJobs = activeBots.map { bot ->
                    launch {
                        for (task in taskChannel) {
                            if (!isActive || isPaused.get()) break
                            processUploadTask(task, bot)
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

    private suspend fun processUploadTask(item: QueueItemEntity, bot: BotEntity) {
        val prefs = preferencesDataSource.preferencesFlow.first()
        val supergroupId = TelegramChatIdHelper.sanitizeChatId(prefs.supergroupChatId)
        if (supergroupId.isBlank() || !TelegramChatIdHelper.isValidSupergroupId(supergroupId)) {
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
            botToken = bot.token,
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

        // 2. Resolve Topic Thread ID (createForumTopic if missing)
        val threadId = resolveForumTopic(bot.token, supergroupId, item.destinationTopic)

        // 3. Rate limiter check before network transmission
        botRateLimiter.acquirePermission(bot.token, supergroupId)

        // 4. Check File Size Limit
        val maxBotApiBytes = if (prefs.customBotApiServerUrl.isNotBlank()) 2000L * 1024 * 1024 else 49L * 1024 * 1024
        if (mediaFile.fileSizeBytes > maxBotApiBytes) {
            val limitMsg = "File size (${CaptionBuilder.formatFileSize(mediaFile.fileSizeBytes)}) exceeds Telegram limit (50 MB). Set custom Bot API server URL in settings."
            StructuredLogger.e("MultiBotUploadEngine", limitMsg)
            queueDao.recordAttempt(item.id, UploadStatus.FAILED, limitMsg)
            return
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
            topicName = item.destinationTopic,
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
                val temp = File(context.cacheDir, "enc_${System.currentTimeMillis()}_${mediaFile.fileName}.enc")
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

        // 7. Streaming Upload via OkHttp
        val isUnencryptedImage = !shouldEncrypt && mediaFile.mimeType.startsWith("image/")
        val uploadResult = if (isUnencryptedImage) {
            // Generate preview image (~1280px) for inline photo display in the Telegram forum topic
            val previewBytes = try {
                PreviewGenerator.generatePreview(
                    inputStreamProvider = streamProvider,
                    maxDimension = 1280,
                    quality = 85
                )
            } catch (e: Exception) {
                StructuredLogger.w("MultiBotUploadEngine", "Preview generation failed for ${mediaFile.fileName}: ${e.message}")
                null
            }

            if (previewBytes != null && previewBytes.isNotEmpty() && previewBytes.size < 10 * 1024 * 1024) {
                // 1. Upload photo directly so Telegram displays it inline in the group topic
                val photoResult = apiClient.sendPhoto(
                    botToken = bot.token,
                    chatId = supergroupId,
                    messageThreadId = threadId,
                    inputStreamProvider = { ByteArrayInputStream(previewBytes) },
                    contentLength = previewBytes.size.toLong(),
                    fileName = uploadName,
                    caption = richCaption,
                    onProgress = { uploaded, total ->
                        val pct = if (total > 0) ((uploaded * 100) / total).toInt() else 0
                        onProgressNotification?.invoke(mediaFile.fileName, 0, 0, pct, false)
                    }
                )

                if (photoResult is AppResult.Success) {
                    val photoMsg = photoResult.data
                    // 2. Upload original uncompressed document as a reply to preserve 100% raw quality
                    val thumbBytes = try {
                        PreviewGenerator.generatePreview(streamProvider, maxDimension = 320, quality = 70)
                    } catch (_: Exception) { null }

                    apiClient.sendDocument(
                        botToken = bot.token,
                        chatId = supergroupId,
                        messageThreadId = threadId,
                        inputStreamProvider = streamProvider,
                        contentLength = uploadLength,
                        fileName = uploadName,
                        mimeType = uploadMime,
                        caption = "📎 <b>Original Quality</b> (${CaptionBuilder.formatFileSize(uploadLength)})",
                        replyToMessageId = photoMsg.messageId,
                        thumbnailBytes = thumbBytes
                    )
                    photoResult
                } else {
                    // Fallback to sendDocument with thumbnail if sendPhoto failed
                    StructuredLogger.w("MultiBotUploadEngine", "sendPhoto failed, falling back to sendDocument: ${(photoResult as AppResult.Error).message}")
                    val thumbBytes = try {
                        PreviewGenerator.generatePreview(streamProvider, maxDimension = 320, quality = 70)
                    } catch (_: Exception) { null }

                    apiClient.sendDocument(
                        botToken = bot.token,
                        chatId = supergroupId,
                        messageThreadId = threadId,
                        inputStreamProvider = streamProvider,
                        contentLength = uploadLength,
                        fileName = uploadName,
                        mimeType = uploadMime,
                        caption = richCaption,
                        thumbnailBytes = thumbBytes,
                        onProgress = { uploaded, total ->
                            val pct = if (total > 0) ((uploaded * 100) / total).toInt() else 0
                            onProgressNotification?.invoke(mediaFile.fileName, 0, 0, pct, false)
                        }
                    )
                }
            } else {
                // Preview too large or unavailable, upload document with thumbnail
                val thumbBytes = try {
                    PreviewGenerator.generatePreview(streamProvider, maxDimension = 320, quality = 70)
                } catch (_: Exception) { null }

                apiClient.sendDocument(
                    botToken = bot.token,
                    chatId = supergroupId,
                    messageThreadId = threadId,
                    inputStreamProvider = streamProvider,
                    contentLength = uploadLength,
                    fileName = uploadName,
                    mimeType = uploadMime,
                    caption = richCaption,
                    thumbnailBytes = thumbBytes,
                    onProgress = { uploaded, total ->
                        val pct = if (total > 0) ((uploaded * 100) / total).toInt() else 0
                        onProgressNotification?.invoke(mediaFile.fileName, 0, 0, pct, false)
                    }
                )
            }
        } else {
            // Video, Encrypted (.enc), or other file types
            val thumbBytes = if (!shouldEncrypt && mediaFile.mimeType.startsWith("video/")) {
                try {
                    PreviewGenerator.generatePreview(streamProvider, maxDimension = 320, quality = 70)
                } catch (_: Exception) { null }
            } else null

            apiClient.sendDocument(
                botToken = bot.token,
                chatId = supergroupId,
                messageThreadId = threadId,
                inputStreamProvider = streamProvider,
                contentLength = uploadLength,
                fileName = uploadName,
                mimeType = uploadMime,
                caption = richCaption,
                thumbnailBytes = thumbBytes,
                onProgress = { uploaded, total ->
                    val pct = if (total > 0) ((uploaded * 100) / total).toInt() else 0
                    onProgressNotification?.invoke(mediaFile.fileName, 0, 0, pct, false)
                }
            )
        }

        // Cleanup temp encrypted file if created
        tempEncryptedFile?.delete()

        // 8. Handle Result
        when (uploadResult) {
            is AppResult.Success -> {
                val msg = uploadResult.data
                val targetChat = msg.chat?.id?.toString() ?: supergroupId
                val uploadedFileId = msg.document?.fileId ?: msg.photo?.lastOrNull()?.fileId
                queueDao.updateStatus(item.id, UploadStatus.DONE)
                mediaFileDao.markUploaded(
                    id = mediaFile.id,
                    uploadedAt = System.currentTimeMillis(),
                    msgId = msg.messageId,
                    fileId = uploadedFileId
                )
                StructuredLogger.i("MultiBotUploadEngine", "Uploaded ${mediaFile.fileName} successfully to chat $targetChat (Msg ID: ${msg.messageId}, Thread ID: ${msg.messageThreadId})")
            }
            is AppResult.Error -> {
                botPoolManager.handleBotError(bot.id, bot.token, uploadResult.exception)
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
