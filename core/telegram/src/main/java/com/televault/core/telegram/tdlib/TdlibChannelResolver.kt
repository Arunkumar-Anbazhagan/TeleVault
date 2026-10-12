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
                    }
                }
                else -> Unit
            }
        }

        return AppResult.Success(channelList)
    }

    /**
     * Finds an existing backup channel by title or creates a new private channel if missing.
     */
    suspend fun getOrCreateBackupChannel(
        title: String = "TeleVault Cloud",
        description: String = "Encrypted cloud backup created by TeleVault"
    ): AppResult<Long> {
        // First check existing channels
        when (val channelsResult = getUserChannels(100)) {
            is AppResult.Success -> {
                val existing = channelsResult.data.firstOrNull { it.title.equals(title, ignoreCase = true) }
                if (existing != null) {
                    StructuredLogger.i("TdlibChannelResolver", "Found existing backup channel: ${existing.chatId} (${existing.title})")
                    return AppResult.Success(existing.chatId)
                }
            }
            else -> Unit
        }

        StructuredLogger.i("TdlibChannelResolver", "Creating new supergroup for backup: $title")
        val createResult = clientManager.executeSuspend(
            TdApi.CreateNewSupergroupChat(
                title,
                true, // isForum = true for topics support
                false, // isChannel = false (supergroup forum)
                description,
                null,
                0,
                false
            )
        )

        return when (createResult) {
            is AppResult.Success -> {
                StructuredLogger.i("TdlibChannelResolver", "Created backup channel successfully: ${createResult.data.id}")
                AppResult.Success(createResult.data.id)
            }
            is AppResult.Error -> AppResult.Error(createResult.exception, "Failed to create backup channel: ${createResult.message}")
            else -> AppResult.Error(IllegalStateException("Unknown response when creating backup channel"))
        }
    }

    /**
     * Resolves a forum topic ID by name in a supergroup.
     */
    suspend fun resolveTopicThreadId(chatId: Long, topicName: String): AppResult<Long?> {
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
}
