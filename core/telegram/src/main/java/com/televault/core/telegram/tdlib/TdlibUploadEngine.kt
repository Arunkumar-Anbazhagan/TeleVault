package com.televault.core.telegram.tdlib

import android.content.Context
import com.televault.core.common.model.AppResult
import com.televault.core.common.util.StructuredLogger
import com.televault.core.media.preview.ThumbnailGenerator
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import org.drinkless.tdlib.TdApi
import java.io.File
import java.io.FileNotFoundException
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
open class TdlibUploadEngine @Inject constructor(
    private val clientManager: TdLibClientManager,
    @ApplicationContext private val context: Context? = null,
    private val thumbnailGenerator: ThumbnailGenerator = ThumbnailGenerator()
) {

    /**
     * Uploads a document directly via MTProto to Telegram.
     * Supports up to 2GB standard or 4GB for Premium accounts without 50MB Bot API restrictions.
     *
     * @param chatId Telegram Chat ID (e.g. Saved Messages or Channel)
     * @param messageThreadId Forum topic ID if uploading to a specific topic
     * @param filePath Absolute path of the local file
     * @param fileName Display file name
     * @param mimeType MIME type of the file
     * @param caption Rich HTML caption formatted according to TeleVault caption schema
     * @param onProgress Callback invoked on upload progress with (uploadedBytes, totalBytes)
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
    ): AppResult<TdlibUploadResult> = coroutineScope {
        val file = File(filePath)
        if (!file.exists()) {
            return@coroutineScope AppResult.Error(FileNotFoundException("Local file does not exist: $filePath"))
        }

        // Format rich caption entities via TDLib HTML parser
        val formattedCaption = parseCaption(caption)

        // Generate or resolve thumbnail for media files (images and videos)
        val cacheDir = context?.cacheDir ?: File(System.getProperty("java.io.tmpdir") ?: ".")
        var tempThumbFile: File? = null
        val thumbResult = try {
            if (!thumbnailPath.isNullOrBlank() && File(thumbnailPath).exists()) {
                val tFile = File(thumbnailPath)
                tempThumbFile = tFile
                // Resolve dimensions if possible or default to 320x320
                val bounds = android.graphics.BitmapFactory.Options().apply { inJustDecodeBounds = true }
                android.graphics.BitmapFactory.decodeFile(tFile.absolutePath, bounds)
                val w = if (bounds.outWidth > 0) bounds.outWidth else 320
                val h = if (bounds.outHeight > 0) bounds.outHeight else 320
                ThumbnailGenerator.ThumbnailResult(tFile, w, h)
            } else {
                val generated = thumbnailGenerator.generateThumbnail(file, mimeType, cacheDir)
                if (generated != null) tempThumbFile = generated.file
                generated
            }
        } catch (e: Exception) {
            StructuredLogger.w("TdlibUploadEngine", "Thumbnail resolution failed: ${e.message}")
            null
        }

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
                "No thumbnail attached for $fileName (mimeType=$mimeType)"
            )
        }

        val inputFile = TdApi.InputFileLocal(filePath)
        val content = TdApi.InputMessageDocument(
            inputFile,
            inputThumbnail,
            false, // disableContentTypeDetection
            formattedCaption
        )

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
                        if (tempMsgId != 0L && (update.oldMessageId == tempMsgId || update.message.id == tempMsgId)) {
                            val doc = update.message.content as? TdApi.MessageDocument
                            val remoteFile = doc?.document?.document?.remote
                            val remoteId = remoteFile?.id ?: ""
                            val uniqueId = remoteFile?.uniqueId
                            val size = doc?.document?.document?.size ?: file.length()

                            StructuredLogger.i(
                                "TdlibUploadEngine",
                                "Upload succeeded: msgId=${update.message.id}, remoteId=$remoteId, size=$size"
                            )

                            uploadDeferred.complete(
                                AppResult.Success(
                                    TdlibUploadResult(
                                        messageId = update.message.id,
                                        remoteFileId = remoteId,
                                        remoteFileUniqueId = uniqueId,
                                        fileSize = size
                                    )
                                )
                            )
                        }
                    }
                    is TdApi.UpdateMessageSendFailed -> {
                        if (tempMsgId != 0L && (update.oldMessageId == tempMsgId || update.message.id == tempMsgId)) {
                            val err = "Upload failed: ${update.error.message} (code ${update.error.code})"
                            StructuredLogger.e("TdlibUploadEngine", err)
                            uploadDeferred.complete(AppResult.Error(RuntimeException(err), err))
                        }
                    }
                }
            }
        }

        try {
            StructuredLogger.i("TdlibUploadEngine", "Sending document to chatId=$chatId, topicId=$messageThreadId, file=$filePath")
            when (val sendResult = clientManager.executeSuspend(sendQuery)) {
                is AppResult.Success -> {
                    val message = sendResult.data
                    tempMsgId = message.id
                    val doc = message.content as? TdApi.MessageDocument
                    targetFileId = doc?.document?.document?.id ?: -1

                    // If message is already finished sending immediately
                    if (message.sendingState == null) {
                        val remoteFile = doc?.document?.document?.remote
                        val remoteId = remoteFile?.id ?: ""
                        val uniqueId = remoteFile?.uniqueId
                        val size = doc?.document?.document?.size ?: file.length()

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

            uploadDeferred.await()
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
