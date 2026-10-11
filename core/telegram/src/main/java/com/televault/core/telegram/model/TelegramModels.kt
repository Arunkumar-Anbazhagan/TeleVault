package com.televault.core.telegram.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable

@Serializable
data class TelegramResponse<T>(
    val ok: Boolean,
    val result: T? = null,
    @SerialName("error_code") val errorCode: Int? = null,
    val description: String? = null,
    val parameters: ResponseParameters? = null
)

@Serializable
data class ResponseParameters(
    @SerialName("retry_after") val retryAfterSeconds: Int? = null,
    @SerialName("migrate_to_chat_id") val migrateToChatId: Long? = null
)

@Serializable
data class TelegramErrorResponse(
    val ok: Boolean = false,
    @SerialName("error_code") val errorCode: Int? = null,
    val description: String? = null,
    val parameters: ResponseParameters? = null
)

@Serializable
data class TelegramUser(
    val id: Long,
    @SerialName("is_bot") val isBot: Boolean = true,
    @SerialName("first_name") val firstName: String = "",
    val username: String? = null,
    @SerialName("can_join_groups") val canJoinGroups: Boolean? = null,
    @SerialName("can_read_all_group_messages") val canReadAllGroupMessages: Boolean? = null,
    @SerialName("supports_inline_queries") val supportsInlineQueries: Boolean? = null
)

@Serializable
data class TelegramChatMember(
    val status: String, // "creator", "administrator", "member", "restricted", "left", "kicked"
    val user: TelegramUser? = null,
    @SerialName("can_post_messages") val canPostMessages: Boolean? = null,
    @SerialName("can_send_messages") val canSendMessages: Boolean? = null,
    @SerialName("can_manage_topics") val canManageTopics: Boolean? = null,
    @SerialName("can_pin_messages") val canPinMessages: Boolean? = null,
    @SerialName("is_anonymous") val isAnonymous: Boolean? = null
) {
    val hasPostPermission: Boolean
        get() = status == "creator" || canPostMessages == true || canSendMessages == true

    val hasTopicPermission: Boolean
        get() = status == "creator" || canManageTopics == true

    val hasPinPermission: Boolean
        get() = status == "creator" || canPinMessages == true
}

@Serializable
data class ForumTopic(
    @SerialName("message_thread_id") val messageThreadId: Long,
    val name: String,
    @SerialName("icon_color") val iconColor: Int? = null,
    @SerialName("icon_custom_emoji_id") val iconCustomEmojiId: String? = null
)

@Serializable
data class TelegramChat(
    val id: Long,
    val type: String, // "supergroup", "channel", etc.
    val title: String? = null
)

@Serializable
data class TelegramDocument(
    @SerialName("file_id") val fileId: String,
    @SerialName("file_unique_id") val fileUniqueId: String,
    @SerialName("file_name") val fileName: String? = null,
    @SerialName("mime_type") val mimeType: String? = null,
    @SerialName("file_size") val fileSize: Long? = null
)

@Serializable
data class TelegramPhotoSize(
    @SerialName("file_id") val fileId: String,
    @SerialName("file_unique_id") val fileUniqueId: String,
    val width: Int,
    val height: Int,
    @SerialName("file_size") val fileSize: Long? = null
)

@Serializable
data class TelegramMessage(
    @SerialName("message_id") val messageId: Long,
    @SerialName("message_thread_id") val messageThreadId: Long? = null,
    val chat: TelegramChat? = null,
    val date: Long,
    val document: TelegramDocument? = null,
    val photo: List<TelegramPhotoSize>? = null,
    val caption: String? = null
)
