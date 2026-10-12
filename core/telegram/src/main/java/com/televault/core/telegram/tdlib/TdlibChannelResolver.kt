package com.televault.core.telegram.tdlib

import com.televault.core.common.model.AppResult
import com.televault.core.common.util.StructuredLogger
import org.drinkless.tdlib.TdApi
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
open class TdlibChannelResolver @Inject constructor(
    private val clientManager: TdLibClientManager
) {
    /**
     * Resolves the "Saved Messages" chat ID for the authenticated user.
     * In Telegram, Saved Messages is the private chat with oneself (user's own userId).
     */
    open suspend fun getSavedMessagesChatId(): AppResult<Long> {
        val meResult = clientManager.executeSuspend(TdApi.GetMe())
        val user = when (meResult) {
            is AppResult.Success -> meResult.data
            is AppResult.Error -> return AppResult.Error(meResult.exception, meResult.message)
            else -> return AppResult.Error(IllegalStateException("Failed to fetch current user profile"))
        }

        val chatResult = clientManager.executeSuspend(TdApi.CreatePrivateChat(user.id, false))
        return when (chatResult) {
            is AppResult.Success -> AppResult.Success(chatResult.data.id)
            is AppResult.Error -> AppResult.Error(chatResult.exception, "Failed to resolve Saved Messages chat: ${chatResult.message}")
            else -> AppResult.Error(IllegalStateException("Unknown response when resolving Saved Messages"))
        }
    }

    /**
     * Fetches channels / supergroups accessible to the authenticated user.
     */
    suspend fun getUserChannels(limit: Int = 100): AppResult<List<TelegramDriveChannel>> {
        // Load chats into TDLib cache first
        clientManager.executeSuspend(TdApi.LoadChats(TdApi.ChatListMain(), limit))

        val chatsResult = clientManager.executeSuspend(TdApi.GetChats(TdApi.ChatListMain(), limit))
        val chats = when (chatsResult) {
            is AppResult.Success -> chatsResult.data
            is AppResult.Error -> return AppResult.Error(chatsResult.exception, chatsResult.message)
            else -> return AppResult.Error(IllegalStateException("Failed to get chat list"))
        }

        val channelList = mutableListOf<TelegramDriveChannel>()
        for (chatId in chats.chatIds) {
            when (val chatResult = clientManager.executeSuspend(TdApi.GetChat(chatId))) {
                is AppResult.Success -> {
                    val chat = chatResult.data
                    if (chat.type is TdApi.ChatTypeSupergroup) {
                        val sg = chat.type as TdApi.ChatTypeSupergroup
                        channelList.add(
                            TelegramDriveChannel(
                                chatId = chat.id,
                                title = chat.title,
                                isChannel = sg.isChannel,
                                isForum = chat.viewAsTopics,
                                unreadCount = chat.unreadCount
                            )
                        )
                    } else if (chat.type is TdApi.ChatTypeBasicGroup) {
                        // Standard Telegram group chat
                        channelList.add(
                            TelegramDriveChannel(
                                chatId = chat.id,
                                title = chat.title,
                                isChannel = false,
                                isForum = false,
                                unreadCount = chat.unreadCount
                            )
                        )
                    }
                }
                else -> Unit
            }
        }

        return AppResult.Success(channelList)
    }

    /**
     * Finds an existing broadcast channel by title or creates a new private channel if missing.
     */
    suspend fun getOrCreateBackupChannel(
        title: String = "TeleVault Cloud (Channel)",
        description: String = "Encrypted personal media vault broadcast channel"
    ): AppResult<Long> {
        // First check existing broadcast channels strictly
        when (val channelsResult = getUserChannels(100)) {
            is AppResult.Success -> {
                val existing = channelsResult.data.firstOrNull {
                    it.isChannel && (it.title.equals(title, ignoreCase = true) || it.title.contains("TeleVault Cloud (Channel)", ignoreCase = true))
                }
                if (existing != null) {
                    StructuredLogger.i("TdlibChannelResolver", "Found existing broadcast channel: ${existing.chatId} (${existing.title})")
                    return AppResult.Success(existing.chatId)
                }
            }
            else -> Unit
        }

        StructuredLogger.i("TdlibChannelResolver", "Creating new broadcast channel: $title")
        val createResult = clientManager.executeSuspend(
            TdApi.CreateNewSupergroupChat(
                title,
                false, // isForum = false for broadcast channel
                true,  // isChannel = true (broadcast channel)
                description,
                null,
                0,
                false
            )
        )

        return when (createResult) {
            is AppResult.Success -> {
                StructuredLogger.i("TdlibChannelResolver", "Created broadcast channel successfully: ${createResult.data.id}")
                AppResult.Success(createResult.data.id)
            }
            is AppResult.Error -> AppResult.Error(createResult.exception, "Failed to create broadcast channel: ${createResult.message}")
            else -> AppResult.Error(IllegalStateException("Unknown response when creating broadcast channel"))
        }
    }

    /**
     * Finds an existing supergroup (group) by title or creates a new supergroup forum if missing.
     * Guaranteed to match and create a group (isChannel = false), NEVER a broadcast channel.
     */
    suspend fun getOrCreateBackupSupergroup(
        title: String = "TeleVault Cloud (Supergroup)",
        description: String = "Encrypted media vault supergroup with topic sections",
        isForum: Boolean = true
    ): AppResult<Long> {
        // First check existing supergroups (strictly !it.isChannel)
        when (val channelsResult = getUserChannels(100)) {
            is AppResult.Success -> {
                val existing = channelsResult.data.firstOrNull {
                    !it.isChannel && (it.title.equals(title, ignoreCase = true) || it.title.contains("TeleVault Cloud (Supergroup)", ignoreCase = true) || it.title.contains("TeleVault Group", ignoreCase = true))
                }
                if (existing != null) {
                    StructuredLogger.i("TdlibChannelResolver", "Found existing supergroup: ${existing.chatId} (${existing.title})")
                    return AppResult.Success(existing.chatId)
                }
            }
            else -> Unit
        }

        StructuredLogger.i("TdlibChannelResolver", "Creating new supergroup (isForum=$isForum, isChannel=false): $title")
        val createResult = clientManager.executeSuspend(
            TdApi.CreateNewSupergroupChat(
                title,
                isForum, // isForum
                false,   // isChannel = false (supergroup group)
                description,
                null,
                0,
                false
            )
        )

        return when (createResult) {
            is AppResult.Success -> {
                val newChatId = createResult.data.id
                StructuredLogger.i("TdlibChannelResolver", "Created supergroup successfully: $newChatId (isChannel=${(createResult.data.type as? TdApi.ChatTypeSupergroup)?.isChannel})")

                // Send an introductory welcome message to ensure Telegram activates it as a functional group
                try {
                    val initText = TdApi.FormattedText("🔒 TeleVault Cloud Group Initialized\nEnd-to-end encrypted storage ready.", null)
                    val content = TdApi.InputMessageText(initText, null, false)
                    clientManager.executeSuspend(
                        TdApi.SendMessage(newChatId, null, null, null, null, content)
                    )
                } catch (e: Exception) {
                    StructuredLogger.w("TdlibChannelResolver", "Initial group greeting skipped: ${e.message}")
                }
                
                // Pre-create initial topics if forum mode is enabled
                if (isForum) {
                    try {
                        getOrCreateTopic(newChatId, "Camera")
                        getOrCreateTopic(newChatId, "WhatsApp")
                        getOrCreateTopic(newChatId, "Backups")
                    } catch (e: Exception) {
                        StructuredLogger.w("TdlibChannelResolver", "Error initializing default topics: ${e.message}")
                    }
                }

                AppResult.Success(newChatId)
            }
            is AppResult.Error -> AppResult.Error(createResult.exception, "Failed to create supergroup: ${createResult.message}")
            else -> AppResult.Error(IllegalStateException("Unknown response when creating supergroup"))
        }
    }

    /**
     * Resolves a forum topic ID by name in a supergroup.
     */
    open suspend fun resolveTopicThreadId(chatId: Long, topicName: String): AppResult<Long?> {
        val topicsResult = clientManager.executeSuspend(
            TdApi.GetForumTopics(
                chatId,
                topicName,
                0,
                0L,
                0,
                20
            )
        )

        return when (topicsResult) {
            is AppResult.Success -> {
                val matched = topicsResult.data.topics.firstOrNull {
                    it.info.name.equals(topicName, ignoreCase = true)
                }
                AppResult.Success(matched?.info?.forumTopicId?.toLong())
            }
            is AppResult.Error -> AppResult.Error(topicsResult.exception, "Failed to resolve forum topics: ${topicsResult.message}")
            else -> AppResult.Error(IllegalStateException("Unknown response when resolving forum topics"))
        }
    }

    /**
     * Resolves a forum topic ID by name in a supergroup, or creates a new topic if missing.
     */
    open suspend fun getOrCreateTopic(chatId: Long, topicName: String): AppResult<Long?> {
        if (topicName.isBlank() || topicName.equals("General", ignoreCase = true)) {
            return AppResult.Success(null)
        }

        when (val res = resolveTopicThreadId(chatId, topicName)) {
            is AppResult.Success -> {
                if (res.data != null) return AppResult.Success(res.data)
            }
            else -> Unit
        }

        // Create new forum topic in supergroup
        StructuredLogger.i("TdlibChannelResolver", "Creating forum topic '$topicName' in chatId=$chatId")
        val createQuery = TdApi.CreateForumTopic(
            chatId,
            topicName,
            false, // isNameImplicit
            TdApi.ForumTopicIcon(0x6FB9F0, 0L)
        )

        return when (val createRes = clientManager.executeSuspend(createQuery)) {
            is AppResult.Success -> {
                val topicId = createRes.data.forumTopicId.toLong()
                StructuredLogger.i("TdlibChannelResolver", "Created forum topic '$topicName' with ID=$topicId")
                AppResult.Success(topicId)
            }
            is AppResult.Error -> {
                StructuredLogger.w("TdlibChannelResolver", "Could not create topic '$topicName': ${createRes.message}, falling back to general")
                AppResult.Success(null)
            }
            else -> AppResult.Success(null)
        }
    }

    /**
     * Pins a message in a chat or supergroup topic.
     */
    open suspend fun pinMessage(chatId: Long, messageId: Long): AppResult<Unit> {
        val pinQuery = TdApi.PinChatMessage(
            chatId,
            messageId,
            false, // disableNotification
            false // onlyForSelf
        )
        return when (val res = clientManager.executeSuspend(pinQuery)) {
            is AppResult.Success -> AppResult.Success(Unit)
            is AppResult.Error -> {
                StructuredLogger.w("TdlibChannelResolver", "Failed to pin message $messageId: ${res.message}")
                res
            }
            else -> AppResult.Error(RuntimeException("Failed to pin message"), "Failed to pin message")
        }
    }
}
