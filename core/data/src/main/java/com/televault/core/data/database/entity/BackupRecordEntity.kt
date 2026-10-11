package com.televault.core.data.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "backup_records")
data class BackupRecordEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val timestampEpochMs: Long = System.currentTimeMillis(),
    val filePath: String,
    val fileSizeBytes: Long,
    val telegramMessageId: Long? = null,
    val isPinned: Boolean = false,
    val status: String = "LOCAL_ONLY"
)
