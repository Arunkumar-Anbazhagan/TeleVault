package com.televault.core.telegram.tdlib

import android.content.Context
import com.televault.core.common.model.AppResult
import com.televault.core.common.util.StructuredLogger
import com.televault.core.media.preview.ThumbnailGenerator
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import org.drinkless.tdlib.TdApi
import java.io.File
import java.io.FileNotFoundException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
open class TdlibUploadEngine(
    private val clientManager: TdLibClientManager,
    @ApplicationContext private val context: Context? = null,
    private val thumbnailGenerator: ThumbnailGenerator = ThumbnailGenerator(),
    private val ioDispatcher: CoroutineDispatcher = Dispatchers.IO
) {

    @Inject
    constructor(
        clientManager: TdLibClientManager,
        @ApplicationContext context: Context?,
        thumbnailGenerator: ThumbnailGenerator
    ) : this(
        clientManager = clientManager,
        context = context,
        thumbnailGenerator = thumbnailGenerator,
        ioDispatcher = Dispatchers.IO
    )

    /**
     * Uploads a document or media file directly via MTProto to Telegram.
     * Supports up to 2GB standard or 4GB for Premium accounts without 50MB Bot API restrictions.
     */
    open suspend fun uploadDocument(
        chatId: Long,
        messageThreadId: Long? = null,
        filePath: String,
        fileName: String,
        mimeType: String,
        caption: String? = null,
        thumbnailPath: String? = null,
        onProgress: ((uploadedBytes: Long, totalBytes: Long) -> Unit)? = null
    ): AppResult<TdlibUploadResult> = uploadDocument(
        chatId = chatId,
        messageThreadId = messageThreadId,
        filePath = filePath,
        fileName = fileName,
        mimeType = mimeType,
        caption = caption,
        thumbnailPath = thumbnailPath,
        asPhoto = false,
        uploadPreviewsEnabled = true,
        onProgress = onProgress
    )

    open suspend fun uploadDocument(
        chatId: Long,
        messageThreadId: Long? = null,
        filePath: String,
        fileName: String,
        mimeType: String,
        caption: String? = null,
        thumbnailPath: String? = null,
        asPhoto: Boolean = false,
        uploadPreviewsEnabled: Boolean = true,
        onProgress: ((uploadedBytes: Long, totalBytes: Long) -> Unit)? = null
    ): AppResult<TdlibUploadResult> = uploadDocument(
        chatId = chatId,
        messageThreadId = messageThreadId,
        filePath = filePath,
        fileName = fileName,
        mimeType = mimeType,
        caption = caption,
        thumbnailPath = thumbnailPath,
        asPhoto = asPhoto,
        asVideo = false,
        uploadPreviewsEnabled = uploadPreviewsEnabled,
        onProgress = onProgress
    )

    open suspend fun uploadDocument(
        chatId: Long,
        messageThreadId: Long? = null,
        filePath: String,
        fileName: String,
        mimeType: String,
        caption: String? = null,
        thumbnailPath: String? = null,
        asPhoto: Boolean = false,
        asVideo: Boolean = false,
        uploadPreviewsEnabled: Boolean = true,
        onProgress: ((uploadedBytes: Long, totalBytes: Long) -> Unit)? = null
    ): AppResult<TdlibUploadResult> = coroutineScope {
        val file = File(filePath)
        if (!file.exists()) {
            return@coroutineScope AppResult.Error(FileNotFoundException("Local file does not exist: $filePath"))
        }

        // Format rich caption entities via TDLib HTML parser
        val formattedCaption = parseCaption(caption)

        // Generate or resolve thumbnail for media files off the main thread
        val cacheDir = context?.cacheDir ?: File(System.getProperty("java.io.tmpdir") ?: ".")
        val thumbResult = if (uploadPreviewsEnabled) {
            withContext(ioDispatcher) {
                try {
                    if (!thumbnailPath.isNullOrBlank() && File(thumbnailPath).exists()) {
                        val tFile = File(thumbnailPath)
                        val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                        android.graphics.BitmapFactory.decodeFile(tFile.absolutePath, bounds)
                        val w = if (bounds.outWidth > 0) bounds.outWidth else 320
                        val h = if (bounds.outHeight > 0) bounds.outHeight else 320
                        ThumbnailGenerator.ThumbnailResult(tFile, w, h)
                    } else {
                        thumbnailGenerator.generateThumbnail(file, mimeType, cacheDir)
                    }
                } catch (e: Exception) {
                    StructuredLogger.w("TdlibUploadEngine", "Thumbnail resolution failed: ${e.message}")
                    null
                }
            }
        } else null

        val inputThumbnail = thumbResult?.let { thumb ->
            TdApi.InputThumbnail(
                TdApi.InputFileLocal(thumb.file.absolutePath),
                thumb.width,
                thumb.height
            )
        }

        if (inputThumbnail != null) {
            StructuredLogger.i(
                "TdlibUploadEngine",
                "Attached thumbnail (${thumbResult.width}x${thumbResult.height}) for $fileName"
            )
        } else {
            StructuredLogger.d(
                "TdlibUploadEngine",
                "No thumbnail attached for $fileName (mimeType=$mimeType, previewsEnabled=$uploadPreviewsEnabled)"
            )
        }

        val inputFile = TdApi.InputFileLocal(filePath)
        val ext = file.extension.lowercase()
        val isImage = mimeType.startsWith("image/", ignoreCase = true) ||
                ext in listOf("jpg", "jpeg", "png", "webp", "bmp", "heic", "heif")
        val isVideo = mimeType.startsWith("video/", ignoreCase = true) ||
                ext in listOf("mp4", "mkv", "mov", "avi", "webm", "3gp", "ts")

        val content: TdApi.InputMessageContent = when {
            asPhoto && isImage -> {
                val (w, h) = withContext(ioDispatcher) { getImageDimensions(file) }
                val photoW = if (w > 0) w else (thumbResult?.width ?: 0)
                val photoH = if (h > 0) h else (thumbResult?.height ?: 0)
                TdApi.InputMessagePhoto(
                    inputFile,
                    inputThumbnail,
                    IntArray(0),
                    photoW,
                    photoH,
                    formattedCaption,
                    false,
                    null,
                    false
                )
            }
            asVideo && isVideo -> {
                val (dur, w, h) = withContext(ioDispatcher) { getVideoMetadata(file) }
                val vidW = if (w > 0) w else (thumbResult?.width ?: 0)
                val vidH = if (h > 0) h else (thumbResult?.height ?: 0)
                TdApi.InputMessageVideo(
                    inputFile,
                    inputThumbnail,
                    null,
                    0,
                    IntArray(0),
                    dur,
                    vidW,
                    vidH,
                    true, // supportsStreaming = true
                    formattedCaption,
                    false,
                    null,
                    false
                )
            }
            else -> {
                TdApi.InputMessageDocument(
                    inputFile,
                    inputThumbnail,
                    false, // disableContentTypeDetection
                    formattedCaption
                )
            }
        }

        val topic = if (messageThreadId != null && messageThreadId > 0) {
            TdApi.MessageTopicForum(messageThreadId.toInt())
        } else {
            null
        }

        val sendQuery = TdApi.SendMessage(
            chatId,
            topic,
            null,
            null,
            null,
            content
        )

        val uploadDeferred = CompletableDeferred<AppResult<TdlibUploadResult>>()
        var tempMsgId = 0L
        var targetFileId = -1
        val earlySucceeded = java.util.concurrent.ConcurrentHashMap<Long, TdApi.UpdateMessageSendSucceeded>()
        val earlyFailed = java.util.concurrent.ConcurrentHashMap<Long, TdApi.UpdateMessageSendFailed>()

        val collectorJob = launch {
            clientManager.updates.collect { update ->
                when (update) {
                    is TdApi.UpdateFile -> {
                        if (targetFileId != -1 && update.file.id == targetFileId) {
                            val uploaded = update.file.remote.uploadedSize
                            val total = if (update.file.size > 0) update.file.size else update.file.expectedSize
                            if (total > 0) {
                                onProgress?.invoke(uploaded, total)
                            }
                        }
                    }
                    is TdApi.UpdateMessageSendSucceeded -> {
                        val oldId = update.oldMessageId
                        val msgId = update.message.id
                        if (tempMsgId != 0L && (oldId == tempMsgId || msgId == tempMsgId)) {
                            val (remoteId, uniqueId, size) = extractFileInfo(update.message.content, file.length())

                            StructuredLogger.i(
                                "TdlibUploadEngine",
                                "Upload succeeded: msgId=$msgId, remoteId=$remoteId, size=$size"
                            )

                            uploadDeferred.complete(
                                AppResult.Success(
                                    TdlibUploadResult(
                                        messageId = msgId,
                                        remoteFileId = remoteId,
                                        remoteFileUniqueId = uniqueId,
                                        fileSize = size
                                    )
                                )
                            )
                        } else {
                            if (oldId != 0L) earlySucceeded[oldId] = update
                            earlySucceeded[msgId] = update
                        }
                    }
                    is TdApi.UpdateMessageSendFailed -> {
                        val oldId = update.oldMessageId
                        val msgId = update.message.id
                        if (tempMsgId != 0L && (oldId == tempMsgId || msgId == tempMsgId)) {
                            val err = "Upload failed: ${update.error.message} (code ${update.error.code})"
                            StructuredLogger.e("TdlibUploadEngine", err)
                            uploadDeferred.complete(AppResult.Error(RuntimeException(err), err))
                        } else {
                            if (oldId != 0L) earlyFailed[oldId] = update
                            earlyFailed[msgId] = update
                        }
                    }
                }
            }
        }

        try {
            StructuredLogger.i("TdlibUploadEngine", "Sending media to chatId=$chatId, topicId=$messageThreadId, file=$filePath, asPhoto=$asPhoto")
            when (val sendResult = clientManager.executeSuspend(sendQuery)) {
                is AppResult.Success -> {
                    val message = sendResult.data
                    tempMsgId = message.id
                    targetFileId = extractTargetFileId(message.content)

                    // Check if success or failure arrived before executeSuspend returned
                    val earlySuccess = earlySucceeded[tempMsgId]
                    if (earlySuccess != null) {
                        val (remoteId, uniqueId, size) = extractFileInfo(earlySuccess.message.content, file.length())
                        uploadDeferred.complete(
                            AppResult.Success(
                                TdlibUploadResult(
                                    messageId = earlySuccess.message.id,
                                    remoteFileId = remoteId,
                                    remoteFileUniqueId = uniqueId,
                                    fileSize = size
                                )
                            )
                        )
                    }
                    val earlyFail = earlyFailed[tempMsgId]
                    if (earlyFail != null) {
                        val err = "Upload failed: ${earlyFail.error.message} (code ${earlyFail.error.code})"
                        uploadDeferred.complete(AppResult.Error(RuntimeException(err), err))
                    }

                    // If message is already finished sending immediately
                    if (message.sendingState == null) {
                        val (remoteId, uniqueId, size) = extractFileInfo(message.content, file.length())

                        uploadDeferred.complete(
                            AppResult.Success(
                                TdlibUploadResult(
                                    messageId = message.id,
                                    remoteFileId = remoteId,
                                    remoteFileUniqueId = uniqueId,
                                    fileSize = size
                                )
                            )
                        )
                    }
                }
                is AppResult.Error -> {
                    uploadDeferred.complete(
                        AppResult.Error(sendResult.exception, "Failed to initiate MTProto message send: ${sendResult.message}")
                    )
                }
                else -> {
                    uploadDeferred.complete(AppResult.Error(IllegalStateException("Failed to initiate MTProto upload")))
                }
            }

            kotlinx.coroutines.withTimeoutOrNull(180_000L) {
                uploadDeferred.await()
            } ?: AppResult.Error(
                java.util.concurrent.TimeoutException("Upload timed out after 3 minutes for $fileName"),
                "Upload timed out after 3 minutes"
            )
        } finally {
            collectorJob.cancel()
            try {
                if (thumbResult?.file?.exists() == true) {
                    val deleted = thumbResult.file.delete()
                    StructuredLogger.d(
                        "TdlibUploadEngine",
                        "Cleaned up temporary thumbnail: ${thumbResult.file.name} (deleted=$deleted)"
                    )
                }
            } catch (e: Exception) {
                StructuredLogger.w("TdlibUploadEngine", "Failed to clean up temporary thumbnail: ${e.message}")
            }
        }
    }

    protected open fun getImageDimensions(file: File): Pair<Int, Int> {
        return try {
            val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
            android.graphics.BitmapFactory.decodeFile(file.absolutePath, bounds)
            val w = if (bounds.outWidth > 0) bounds.outWidth else 0
            val h = if (bounds.outHeight > 0) bounds.outHeight else 0
            Pair(w, h)
        } catch (e: Exception) {
            StructuredLogger.w("TdlibUploadEngine", "Failed to decode image dimensions: ${e.message}")
            Pair(0, 0)
        }
    }

    protected open fun getVideoMetadata(file: File): Triple<Int, Int, Int> {
        val retriever = android.media.MediaMetadataRetriever()
        return try {
            retriever.setDataSource(file.absolutePath)
            val durationMs = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0L
            val durationSec = (durationMs / 1000).toInt()
            var width = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH)?.toIntOrNull() ?: 0
            var height = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT)?.toIntOrNull() ?: 0
            val rotation = retriever.extractMetadata(android.media.MediaMetadataRetriever.METADATA_KEY_VIDEO_ROTATION)?.toIntOrNull() ?: 0
            if (rotation == 90 || rotation == 270) {
                val tmp = width
                width = height
                height = tmp
            }
            Triple(durationSec, width, height)
        } catch (e: Exception) {
            StructuredLogger.w("TdlibUploadEngine", "Failed to extract video metadata: ${e.message}")
            Triple(0, 0, 0)
        } finally {
            try { retriever.release() } catch (_: Exception) {}
        }
    }

    protected open fun extractTargetFileId(content: TdApi.MessageContent?): Int {
        return when (content) {
            is TdApi.MessageDocument -> content.document?.document?.id ?: -1
            is TdApi.MessagePhoto -> content.photo?.sizes?.lastOrNull()?.photo?.id ?: -1
            is TdApi.MessageVideo -> content.video?.video?.id ?: -1
            else -> -1
        }
    }

    protected open fun extractFileInfo(content: TdApi.MessageContent?, fallbackSize: Long): Triple<String, String?, Long> {
        return when (content) {
            is TdApi.MessageDocument -> {
                val remote = content.document?.document?.remote
                Triple(remote?.id ?: "", remote?.uniqueId, content.document?.document?.size ?: fallbackSize)
            }
            is TdApi.MessagePhoto -> {
                val largest = content.photo?.sizes?.lastOrNull()?.photo
                val remote = largest?.remote
                Triple(remote?.id ?: "", remote?.uniqueId, largest?.size ?: fallbackSize)
            }
            is TdApi.MessageVideo -> {
                val remote = content.video?.video?.remote
                Triple(remote?.id ?: "", remote?.uniqueId, content.video?.video?.size ?: fallbackSize)
            }
            else -> Triple("", null, fallbackSize)
        }
    }

    /**
     * Parses HTML captions using TDLib's ParseTextEntities into FormattedText.
     */
    suspend fun parseCaption(caption: String?): TdApi.FormattedText? {
        if (caption.isNullOrBlank()) return null
        return when (val result = clientManager.executeSuspend(TdApi.ParseTextEntities(caption, TdApi.TextParseModeHTML()))) {
            is AppResult.Success -> result.data
            else -> TdApi.FormattedText(caption, emptyArray())
        }
    }
}
