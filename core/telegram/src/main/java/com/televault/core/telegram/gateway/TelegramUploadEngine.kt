package com.televault.core.telegram.gateway

import com.televault.core.common.model.AppResult
import java.io.File
import java.io.InputStream

data class UploadItem(
    val id: String,
    val fileName: String,
    val mimeType: String,
    val fileSizeBytes: Long,
    val caption: String,
    val inputStreamProvider: () -> InputStream,
    val localFile: File? = null,
    val destinationChatId: Long? = null,
    val destinationThreadId: Long? = null,
    val destinationTopic: String? = null,
    val isUnencryptedImage: Boolean = false,
    val previewBytes: ByteArray? = null,
    val thumbnailBytes: ByteArray? = null
)

data class UploadedItemResult(
    val messageId: Long,
    val telegramFileId: String,
    val telegramFileUniqueId: String? = null
)

sealed interface ConnectionStatus {
    data class Connected(val mode: String, val detail: String) : ConnectionStatus
    data class Error(val message: String) : ConnectionStatus
}

interface TelegramUploadEngine {
    val mode: String
    suspend fun uploadFile(
        task: UploadItem,
        onProgress: ((uploadedBytes: Long, totalBytes: Long) -> Unit)? = null
    ): AppResult<UploadedItemResult>

    suspend fun testConnection(): AppResult<ConnectionStatus>
}
