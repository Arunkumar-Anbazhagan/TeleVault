package com.televault.core.data.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.televault.core.common.model.DestinationType

@Entity(
    tableName = "classification_rules",
    indices = [
        Index(value = ["priority"])
    ]
)
data class RuleEntity(
    @PrimaryKey(autoGenerate = true)
    val id: Long = 0,
    val priority: Int,
    val name: String,
    val pathPattern: String? = null,
    val filenamePattern: String? = null,
    val mimeTypePattern: String? = null,
    val sourceApp: String? = null,
    val minSizeBytes: Long? = null,
    val maxSizeBytes: Long? = null,
    val destinationTopic: String,
    val destinationType: DestinationType = DestinationType.TELEGRAM_TOPIC,
    val isEncrypted: Boolean = false,
    val isEnabled: Boolean = true
)
