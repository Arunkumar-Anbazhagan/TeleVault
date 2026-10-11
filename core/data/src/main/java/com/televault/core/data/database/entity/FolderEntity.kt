package com.televault.core.data.database.entity

import androidx.room.Entity
import androidx.room.PrimaryKey

@Entity(tableName = "source_folders")
data class FolderEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val treeUri: String,
    val displayName: String,
    val isRecursive: Boolean = true,
    val includeImages: Boolean = true,
    val includeVideos: Boolean = true,
    val ignoreHidden: Boolean = true,
    val lastScannedEpochMs: Long = 0L,
    val isEnabled: Boolean = true
)
