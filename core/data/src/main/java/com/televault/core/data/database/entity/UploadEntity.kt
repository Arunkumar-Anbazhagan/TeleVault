package com.televault.core.data.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "uploads",
    indices = [
        Index(value = ["sha256", "chatId"], unique = true),
        Index(value = ["status"]),
        Index(value = ["localId"])
    ]
)
data class UploadEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val fileKey: String,
    val sha256: String,
    val size: Long,
    val mime: String,
    val localId: String,
    val chatId: Long,
    val topicId: Long? = null,
    val messageId: Long? = null,
    val remoteFileUniqueId: String? = null,
    val status: String = "pending", // pending | uploading | uploaded | failed
    val isProbableMatch: Boolean = false,
    val attempts: Int = 0,
    val uploadedAt: Long? = null
)
