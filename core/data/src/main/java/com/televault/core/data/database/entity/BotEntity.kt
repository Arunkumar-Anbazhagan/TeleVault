package com.televault.core.data.database.entity

import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey
import com.televault.core.common.model.BotStatus

@Entity(
    tableName = "telegram_bots",
    indices = [
        Index(value = ["token"], unique = true)
    ]
)
data class BotEntity(
    @PrimaryKey
    val id: Long, // Telegram bot user ID
    val token: String,
    val username: String,
    val botName: String,
    val status: BotStatus = BotStatus.ACTIVE,
    val retryAfterUntilEpochMs: Long = 0L,
    val canPostMessages: Boolean = false,
    val canManageTopics: Boolean = false,
    val canPinMessages: Boolean = false,
    val failureCount: Int = 0,
    val createdAtEpochMs: Long = System.currentTimeMillis()
)
