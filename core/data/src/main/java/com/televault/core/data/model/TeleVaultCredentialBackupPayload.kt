package com.televault.core.data.model

import kotlinx.serialization.Serializable

@Serializable
data class TeleVaultCredentialBackupPayload(
    val version: Int = 1,
    val timestamp: Long = System.currentTimeMillis(),
    val telegramApiId: Int = 0,
    val telegramApiHash: String = "",
    val botTokens: List<String> = emptyList(),
    val mtprotoSessionString: String? = null,
    val selectedChannelId: Long? = null,
    val selectedSupergroupId: String? = null,
    val selectedGroupId: Long? = null,
    val mtprotoTargetType: String? = null,
    val mtprotoTargetTitle: String? = null,
    val appSettings: Map<String, String> = emptyMap()
)
