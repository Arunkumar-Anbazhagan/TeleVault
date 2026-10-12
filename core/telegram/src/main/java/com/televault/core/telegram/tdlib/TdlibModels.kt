package com.televault.core.telegram.tdlib

data class TelegramDriveChannel(
    val chatId: Long,
    val title: String,
    val isChannel: Boolean,
    val isForum: Boolean,
    val unreadCount: Int = 0
)

data class TdlibUploadResult(
    val messageId: Long,
    val remoteFileId: String,
    val remoteFileUniqueId: String?,
    val fileSize: Long
)
