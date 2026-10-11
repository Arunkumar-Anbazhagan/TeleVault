package com.televault.core.data.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "media_files",
    indices = [
        Index(value = ["sha256Hash"]),
        Index(value = ["uri"], unique = true)
    ]
)
data class MediaFileEntity(
    @PrimaryKey
    val id: String,
    val uri: String,
    val relativePath: String,
    val fileName: String,
    val fileSizeBytes: Long,
    val mimeType: String,
    val sha256Hash: String,
    val dateTakenEpochMs: Long?,
    val dateAddedEpochMs: Long,
    val width: Int,
    val height: Int,
    val isUploaded: Boolean = false,
    val uploadedAtEpochMs: Long? = null,
    val telegramMessageId: Long? = null,
    val telegramFileId: String? = null,
    val destinationTopic: String? = null
)
