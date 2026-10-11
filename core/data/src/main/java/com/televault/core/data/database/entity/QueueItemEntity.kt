package com.televault.core.data.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.televault.core.common.model.UploadStatus

@Entity(
    tableName = "upload_queue",
    indices = [
        Index(value = ["status"]),
        Index(value = ["mediaFileId"])
    ]
)
data class QueueItemEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val mediaFileId: String,
    val status: UploadStatus = UploadStatus.PENDING,
    val assignedBotToken: String? = null,
    val destinationTopic: String,
    val messageThreadId: Long? = null,
    val attempts: Int = 0,
    val lastError: String? = null,
    val progressPercent: Int = 0,
    val isEncrypted: Boolean = false,
    val createdAtEpochMs: Long = System.currentTimeMillis(),
    val updatedAtEpochMs: Long = System.currentTimeMillis()
)
