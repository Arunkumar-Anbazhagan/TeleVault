package com.televault.core.data.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

@Entity(
    tableName = "topic_cache",
    indices = [
        Index(value = ["topicName", "supergroupId"], unique = true)
    ]
)
data class TopicCacheEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val topicName: String,
    val messageThreadId: Long,
    val supergroupId: String,
    val createdAtEpochMs: Long = System.currentTimeMillis()
)
