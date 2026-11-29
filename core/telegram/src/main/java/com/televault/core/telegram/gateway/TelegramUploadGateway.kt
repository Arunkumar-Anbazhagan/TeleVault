package com.televault.core.telegram.gateway

import android.content.Context
import com.televault.core.common.model.AppResult
import com.televault.core.common.util.CaptionBuilder
import com.televault.core.common.util.StructuredLogger
import com.televault.core.data.datastore.TeleVaultPreferencesDataSource
import com.televault.core.telegram.client.TelegramApiClient
import com.televault.core.telegram.pool.BotPoolManager
import com.televault.core.telegram.tdlib.TdlibChannelResolver
import com.televault.core.telegram.tdlib.TdlibUploadEngine
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withContext
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import javax.inject.Inject
import com.televault.core.telegram.tdlib.TdLibClientManager
import javax.inject.Singleton

@Singleton
class TelegramUploadGateway @Inject constructor(
    @ApplicationContext private val context: Context? = null,
    private val preferencesDataSource: TeleVaultPreferencesDataSource,
    private val botPoolManager: BotPoolManager,
    private val apiClient: TelegramApiClient,
    private val tdlibUploadEngine: TdlibUploadEngine,
    private val tdlibChannelResolver: TdlibChannelResolver,
    private val tdLibClientManager: TdLibClientManager? = null
) : TelegramUploadEngine {

    override val mode: String
        get() = "DUAL_GATEWAY"

    suspend fun ensureReady(): Boolean {
        val prefs = preferencesDataSource.preferencesFlow.first()
        val isUserAccount = prefs.activeConnectionMode.equals("USER_ACCOUNT", ignoreCase = true) ||
                prefs.activeConnectionMode.equals("MTPROTO_USER", ignoreCase = true)
        return if (isUserAccount) {
            tdLibClientManager?.autoConnectIfConfigured() ?: true
        } else {
            true
        }
    }

    override suspend fun uploadFile(
        task: UploadItem,
        onProgress: ((uploadedBytes: Long, totalBytes: Long) -> Unit)?
    ): AppResult<UploadedItemResult> {
        val prefs = preferencesDataSource.preferencesFlow.first()
        val activeMode = prefs.activeConnectionMode

        return if (activeMode.equals("USER_ACCOUNT", ignoreCase = true) || activeMode.equals("MTPROTO_USER", ignoreCase = true)) {
            ensureReady()
            uploadViaMtproto(task, prefs.mtprotoTargetChatId, prefs.backupTopicId, prefs, onProgress)
        } else {
            uploadViaBotPool(task, prefs.supergroupChatId, prefs, onProgress)
        }
    }

    private suspend fun uploadViaMtproto(
        task: UploadItem,
        preferredChatId: Long,
        preferredTopicId: Long,
        prefs: com.televault.core.data.datastore.UserPreferences,
        onProgress: ((uploadedBytes: Long, totalBytes: Long) -> Unit)?
    ): AppResult<UploadedItemResult> {
        val targetChatId = when {
            task.destinationChatId != null && task.destinationChatId != 0L -> task.destinationChatId
            preferredChatId != 0L -> preferredChatId
            else -> {
                when (val savedRes = tdlibChannelResolver.getSavedMessagesChatId()) {
                    is AppResult.Success -> savedRes.data
                    is AppResult.Error -> return AppResult.Error(savedRes.exception, "Cannot resolve MTProto destination: ${savedRes.message}")
                    else -> return AppResult.Error(IllegalStateException("Unknown Saved Messages resolution"))
                }
            }
        }

        val targetThreadId = task.destinationThreadId
            ?: if (!task.destinationTopic.isNullOrBlank()) {
                when (val topicRes = tdlibChannelResolver.getOrCreateTopic(targetChatId, task.destinationTopic)) {
                    is AppResult.Success -> topicRes.data
                    else -> if (preferredTopicId != 0L) preferredTopicId else null
                }
            } else if (preferredTopicId != 0L) preferredTopicId else null

        // Preflight verification check before upload (do not require topic creation permissions for sending messages to existing topics)
        when (val preflight = tdlibChannelResolver.verifyWriteAccess(targetChatId, needCreateTopics = false)) {
            is com.televault.core.telegram.tdlib.PreflightResult.Failure -> {
                val errMsg = "${preflight.userMessage} Fix: ${preflight.fixAction}"
                StructuredLogger.e("TelegramUploadGateway", "Preflight write verification failed for chat $targetChatId: $errMsg")
                return AppResult.Error(IllegalStateException(errMsg), errMsg)
            }
            com.televault.core.telegram.tdlib.PreflightResult.Success -> Unit
        }

        // Resolve absolute file path for TDLib
        // Files sent via TDLib must retain their actual original filename without any prefix
        var tempDir: File? = null
        var tempFile: File? = null
        val filePath = if (task.localFile != null && task.localFile.exists() && task.localFile.name == task.fileName) {
            task.localFile.absolutePath
        } else {
            tempFile = withContext(Dispatchers.IO) {
                val cacheDir = context?.cacheDir ?: File(System.getProperty("java.io.tmpdir") ?: ".")
                val uploadDir = File(cacheDir, "up_${System.currentTimeMillis()}_${java.util.UUID.randomUUID().toString().take(8)}").apply { mkdirs() }
                tempDir = uploadDir
                val temp = File(uploadDir, task.fileName)
                task.inputStreamProvider().use { input ->
                    FileOutputStream(temp).use { output ->
                        input.copyTo(output)
                    }
                }
                temp
            }
            tempFile.absolutePath
        }

        var tempThumbFile: File? = null
        val thumbPath = if (task.thumbnailBytes != null && task.thumbnailBytes.isNotEmpty()) {
            tempThumbFile = withContext(Dispatchers.IO) {
                val cacheDir = context?.cacheDir ?: File(System.getProperty("java.io.tmpdir") ?: ".")
                val thumbDir = File(cacheDir, "thumbnails").apply { if (!exists()) mkdirs() }
                val temp = File(thumbDir, "thumb_gw_${System.currentTimeMillis()}_${task.fileName}.jpg")
                FileOutputStream(temp).use { it.write(task.thumbnailBytes) }
                temp
            }
            tempThumbFile.absolutePath
        } else null

        var tempPreviewFile: File? = null

        try {
            // Step 1: If preview toggle is enabled, send preview thumbnail photo first
            if (prefs.uploadPreviewsEnabled) {
                val previewSourcePath = when {
                    task.previewBytes != null && task.previewBytes.isNotEmpty() -> {
                        tempPreviewFile = withContext(Dispatchers.IO) {
                            val cacheDir = context?.cacheDir ?: File(System.getProperty("java.io.tmpdir") ?: ".")
                            val previewDir = File(cacheDir, "previews").apply { if (!exists()) mkdirs() }
                            val temp = File(previewDir, "preview_${System.currentTimeMillis()}_${task.fileName}.jpg")
                            FileOutputStream(temp).use { it.write(task.previewBytes) }
                            temp
                        }
                        tempPreviewFile.absolutePath
                    }
                    thumbPath != null && File(thumbPath).exists() -> thumbPath
                    else -> null
                }

                if (previewSourcePath != null) {
                    StructuredLogger.i("TelegramUploadGateway", "1/2 Uploading preview photo for ${task.fileName} (Chat: $targetChatId, Thread: $targetThreadId)")
                    try {
                        tdlibUploadEngine.uploadDocument(
                            chatId = targetChatId,
                            messageThreadId = targetThreadId,
                            filePath = previewSourcePath,
                            fileName = "preview_${task.fileName}.jpg",
                            mimeType = "image/jpeg",
                            caption = "🖼️ Preview: ${task.fileName}",
                            thumbnailPath = thumbPath,
                            asPhoto = true,
                            uploadPreviewsEnabled = false,
                            onProgress = null
                        )
                    } catch (e: Exception) {
                        StructuredLogger.w("TelegramUploadGateway", "Preview photo dispatch notice: ${e.message}")
                    }
                }
            }

            // Step 2: Actual original file is ALWAYS uploaded as document format
            StructuredLogger.i("TelegramUploadGateway", "2/2 Uploading actual original file as document (Chat: $targetChatId, Thread: $targetThreadId)")
            when (val result = tdlibUploadEngine.uploadDocument(
                chatId = targetChatId,
                messageThreadId = targetThreadId,
                filePath = filePath,
                fileName = task.fileName,
                mimeType = task.mimeType,
                caption = task.caption,
                thumbnailPath = thumbPath,
                asPhoto = false, // Always false for actual files: uploaded strictly as document format
                asVideo = false, // Always false for actual files: uploaded strictly as document format
                uploadPreviewsEnabled = prefs.uploadPreviewsEnabled,
                onProgress = onProgress
            )) {
                is AppResult.Success -> {
                    return AppResult.Success(
                        UploadedItemResult(
                            messageId = result.data.messageId,
                            telegramFileId = result.data.remoteFileId,
                            telegramFileUniqueId = result.data.remoteFileUniqueId
                        )
                    )
                }
                is AppResult.Error -> return AppResult.Error(result.exception, result.message)
                else -> return AppResult.Error(IllegalStateException("MTProto upload returned unexpected state"))
            }
        } finally {
            tempFile?.delete()
            tempDir?.delete()
            tempThumbFile?.delete()
            tempPreviewFile?.delete()
        }
    }

    private suspend fun uploadViaBotPool(
        task: UploadItem,
        supergroupIdPref: String,
        prefs: com.televault.core.data.datastore.UserPreferences,
        onProgress: ((uploadedBytes: Long, totalBytes: Long) -> Unit)?
    ): AppResult<UploadedItemResult> {
        val bot = botPoolManager.getAvailableBot()
            ?: return AppResult.Error(IllegalStateException("No available bots in bot pool"))

        val targetChatId = task.destinationChatId?.toString() ?: supergroupIdPref
        val threadId = task.destinationThreadId

        try {
            StructuredLogger.i("TelegramUploadGateway", "Routing upload to Bot API engine via bot ${bot.username} (Chat: $targetChatId)")

            if (task.isUnencryptedImage && task.previewBytes != null && task.previewBytes.isNotEmpty() && prefs.uploadPreviewsEnabled && task.previewBytes.size < 10 * 1024 * 1024) {
                // 1. Send photo preview inline
                val photoResult = apiClient.sendPhoto(
                    botToken = bot.token,
                    chatId = targetChatId,
                    messageThreadId = threadId,
                    inputStreamProvider = { ByteArrayInputStream(task.previewBytes) },
                    contentLength = task.previewBytes.size.toLong(),
                    fileName = task.fileName,
                    caption = task.caption,
                    onProgress = onProgress
                )

                if (photoResult is AppResult.Success) {
                    val photoMsg = photoResult.data

                    // 2. Upload full original as uncompressed document reply
                    val docResult = apiClient.sendDocument(
                        botToken = bot.token,
                        chatId = targetChatId,
                        messageThreadId = threadId,
                        inputStreamProvider = task.inputStreamProvider,
                        contentLength = task.fileSizeBytes,
                        fileName = task.fileName,
                        mimeType = task.mimeType,
                        caption = "📎 <b>Original Quality</b> (${CaptionBuilder.formatFileSize(task.fileSizeBytes)})",
                        replyToMessageId = photoMsg.messageId,
                        thumbnailBytes = task.thumbnailBytes
                    )

                    return when (docResult) {
                        is AppResult.Success -> AppResult.Success(
                            UploadedItemResult(
                                messageId = docResult.data.messageId,
                                telegramFileId = docResult.data.document?.fileId ?: photoMsg.photo?.lastOrNull()?.fileId ?: "",
                                telegramFileUniqueId = docResult.data.document?.fileUniqueId ?: photoMsg.photo?.lastOrNull()?.fileUniqueId
                            )
                        )
                        is AppResult.Error -> AppResult.Success(
                            UploadedItemResult(
                                messageId = photoMsg.messageId,
                                telegramFileId = photoMsg.photo?.lastOrNull()?.fileId ?: "",
                                telegramFileUniqueId = photoMsg.photo?.lastOrNull()?.fileUniqueId
                            )
                        )
                        else -> AppResult.Error(IllegalStateException("Photo document reply failed"))
                    }
                }
            }

            // Standard document upload
            val docResult = apiClient.sendDocument(
                botToken = bot.token,
                chatId = targetChatId,
                messageThreadId = threadId,
                inputStreamProvider = task.inputStreamProvider,
                contentLength = task.fileSizeBytes,
                fileName = task.fileName,
                mimeType = task.mimeType,
                caption = task.caption,
                thumbnailBytes = task.thumbnailBytes,
                onProgress = onProgress
            )

            return when (docResult) {
                is AppResult.Success -> {
                    AppResult.Success(
                        UploadedItemResult(
                            messageId = docResult.data.messageId,
                            telegramFileId = docResult.data.document?.fileId ?: "",
                            telegramFileUniqueId = docResult.data.document?.fileUniqueId
                        )
                    )
                }
                is AppResult.Error -> AppResult.Error(docResult.exception, docResult.message)
                else -> AppResult.Error(IllegalStateException("Document upload failed"))
            }
        } catch (e: Exception) {
            return AppResult.Error(e, e.message ?: "Bot upload failed")
        }
    }

    override suspend fun testConnection(): AppResult<ConnectionStatus> {
        val prefs = preferencesDataSource.preferencesFlow.first()
        val activeMode = prefs.activeConnectionMode

        return if (activeMode.equals("USER_ACCOUNT", ignoreCase = true) || activeMode.equals("MTPROTO_USER", ignoreCase = true)) {
            ensureReady()
            when (val res = tdlibChannelResolver.getSavedMessagesChatId()) {
                is AppResult.Success -> AppResult.Success(ConnectionStatus.Connected("USER_ACCOUNT", "MTProto authenticated. Saved Messages Chat ID: ${res.data}"))
                is AppResult.Error -> AppResult.Error(res.exception, "MTProto connection error: ${res.message}")
                else -> AppResult.Error(IllegalStateException("Unknown MTProto connection status"))
            }
        } else {
            val bot = botPoolManager.getAvailableBot()
                ?: return AppResult.Error(IllegalStateException("No bot available in pool"))
            when (val res = apiClient.getMe(bot.token)) {
                is AppResult.Success -> AppResult.Success(ConnectionStatus.Connected("BOT_POOL", "Bot pool ready. Tested with @${res.data.username}"))
                is AppResult.Error -> AppResult.Error(res.exception, "Bot API connection error: ${res.message}")
                else -> AppResult.Error(IllegalStateException("Unknown Bot API connection status"))
            }
        }
    }
}
