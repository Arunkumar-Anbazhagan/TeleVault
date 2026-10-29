package com.televault.core.telegram.tdlib

import android.content.Context
import com.televault.core.common.model.AppResult
import com.televault.core.common.model.BotStatus
import com.televault.core.common.util.CaptionBuilder
import com.televault.core.common.util.StructuredLogger
import com.televault.core.data.database.dao.BotDao
import com.televault.core.data.database.dao.MediaFileDao
import com.televault.core.data.database.dao.RuleDao
import com.televault.core.data.database.dao.TopicCacheDao
import com.televault.core.data.database.dao.UploadDao
import com.televault.core.data.database.entity.BotEntity
import com.televault.core.data.database.entity.MediaFileEntity
import com.televault.core.data.database.entity.RuleEntity
import com.televault.core.data.database.entity.TopicCacheEntity
import com.televault.core.data.database.entity.UploadEntity
import dagger.hilt.android.qualifiers.ApplicationContext
import org.drinkless.tdlib.TdApi
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

sealed class PreflightResult {
    object Success : PreflightResult()
    data class Failure(
        val reason: PreflightFailureReason,
        val userMessage: String,
        val fixAction: String
    ) : PreflightResult()
}

enum class PreflightFailureReason {
    CLIENT_NOT_INITIALIZED,
    CLIENT_NOT_AUTHORIZED,
    DATABASE_NOT_WRITABLE,
    CHAT_NOT_RESOLVED,
    NO_SEND_MEDIA_PERMISSION,
    CHANNEL_NOT_ADMIN,
    FORUM_TOPICS_NOT_ALLOWED,
    CHAT_RESTRICTED_OR_BANNED,
    UNKNOWN
}

data class ReconcileResult(
    val scannedMessages: Int,
    val matchedFiles: Int,
    val probableMatches: Int,
    val newlyMarkedUploaded: Int
)

@Singleton
open class TdlibChannelResolver @Inject constructor(
    private val clientManager: TdLibClientManager,
    private val botDao: BotDao,
    private val ruleDao: RuleDao,
    private val topicCacheDao: TopicCacheDao,
    private val mediaFileDao: MediaFileDao,
    private val uploadDao: UploadDao,
    @ApplicationContext private val context: Context?
) {
    companion object {
        val DEFAULT_RULE_TOPICS = listOf(
            "Screenshots · Tech",
            "Screenshots",
            "Camera",
            "Photos",
            "Pictures",
            "WhatsApp",
            "Telegram",
            "Instagram",
            "Videos",
            "Backups"
        )
    }

    // Secondary constructor for testing without injected DAOs
    constructor(clientManager: TdLibClientManager) : this(
        clientManager,
        object : BotDao {
            override suspend fun insertOrUpdate(bot: BotEntity) = 0L
            override suspend fun update(bot: BotEntity) {}
            override suspend fun getById(id: Long) = null
            override suspend fun getByToken(token: String) = null
            override suspend fun getAvailableBots() = emptyList<BotEntity>()
            override fun getAllFlow() = kotlinx.coroutines.flow.flowOf(emptyList<BotEntity>())
            override fun getActiveBotCountFlow() = kotlinx.coroutines.flow.flowOf(0)
            override suspend fun updateStatus(id: Long, status: BotStatus, retryUntil: Long) {}
            override suspend fun incrementFailure(id: Long) {}
            override suspend fun resetFailure(id: Long) {}
            override suspend fun deleteById(id: Long) {}
        },
        object : RuleDao {
            override suspend fun insert(rule: RuleEntity) = 0L
            override suspend fun insertAll(rules: List<RuleEntity>) {}
            override suspend fun update(rule: RuleEntity) {}
            override suspend fun getActiveRulesOrdered() = emptyList<RuleEntity>()
            override fun getAllFlow() = kotlinx.coroutines.flow.flowOf(emptyList<RuleEntity>())
            override suspend fun getById(id: Long) = null
            override suspend fun getCount() = 0
            override suspend fun deleteById(id: Long) {}
        },
        object : TopicCacheDao {
            private val map = mutableMapOf<Pair<String, String>, Long>()
            override suspend fun insertOrUpdate(topic: TopicCacheEntity): Long {
                map[topic.topicName to topic.supergroupId] = topic.messageThreadId
                return 1L
            }
            override suspend fun getTopic(topicName: String, supergroupId: String): TopicCacheEntity? {
                val tid = map[topicName to supergroupId] ?: return null
                return TopicCacheEntity(topicName = topicName, messageThreadId = tid, supergroupId = supergroupId)
            }
            override suspend fun getAllForSupergroup(supergroupId: String) = emptyList<TopicCacheEntity>()
            override suspend fun clearForSupergroup(supergroupId: String) {
                map.keys.removeAll { it.second == supergroupId }
            }
        },
        object : MediaFileDao {
            override suspend fun insert(file: MediaFileEntity) = 0L
            override suspend fun upsert(file: MediaFileEntity) = 0L
            override suspend fun update(file: MediaFileEntity) {}
            override suspend fun findBySha256(sha256: String) = null
            override suspend fun getById(id: String) = null
            override suspend fun getByUri(uri: String) = null
            override fun getAllFlow() = kotlinx.coroutines.flow.flowOf(emptyList<MediaFileEntity>())
            override fun getUploadedFlow() = kotlinx.coroutines.flow.flowOf(emptyList<MediaFileEntity>())
            override fun getTotalCountFlow() = kotlinx.coroutines.flow.flowOf(0)
            override fun getUploadedCountFlow() = kotlinx.coroutines.flow.flowOf(0)
            override fun getUploadedBytesFlow() = kotlinx.coroutines.flow.flowOf(null)
            override suspend fun markUploaded(id: String, uploadedAt: Long, msgId: Long?, fileId: String?) {}
            override suspend fun findBySha256PrefixAndSize(prefix: String, sizeBytes: Long) = null
            override suspend fun findByFileNameAndSize(fileName: String, sizeBytes: Long) = null
        },
        object : UploadDao {
            override suspend fun insertOrIgnore(upload: UploadEntity) = 0L
            override suspend fun upsert(upload: UploadEntity) = 0L
            override suspend fun update(upload: UploadEntity) {}
            override suspend fun findBySha256AndChatId(sha256: String, chatId: Long) = null
            override suspend fun getUploadedForChat(chatId: Long) = emptyList<UploadEntity>()
            override suspend fun getUploadedCountForChat(chatId: Long) = 0
            override fun getUploadedCountForChatFlow(chatId: Long) = kotlinx.coroutines.flow.flowOf(0)
            override suspend fun markUploading(sha256: String, chatId: Long) {}
            override suspend fun markUploaded(sha256: String, chatId: Long, messageId: Long, remoteFileUniqueId: String?, uploadedAt: Long) {}
            override suspend fun resetStaleUploading(chatId: Long) {}
            override suspend fun resetAllStaleUploading() {}
            override suspend fun getStaleUploading() = emptyList<UploadEntity>()
        },
        null
    )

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
     * Verifies that the created chat is strictly a broadcast channel (isChannel = true).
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

        StructuredLogger.i("TdlibChannelResolver", "Creating new broadcast channel (isForum=false, isChannel=true): $title")
        val createResult = clientManager.executeSuspend(
            TdApi.CreateNewSupergroupChat(
                title,
                false, // isForum = false for broadcast channel
                true,  // isChannel = true (broadcast channel: megagroup=false, broadcast=true in MTProto)
                description,
                null,
                0,
                false
            )
        )

        return when (createResult) {
            is AppResult.Success -> {
                val chat = createResult.data
                val sgType = chat.type as? TdApi.ChatTypeSupergroup
                if (sgType == null || !sgType.isChannel) {
                    StructuredLogger.e("TdlibChannelResolver", "Chat created is not a broadcast channel (type=${chat.type})")
                    return AppResult.Error(IllegalStateException("Telegram created a supergroup instead of a broadcast channel (chatId=${chat.id})"))
                }
                StructuredLogger.i("TdlibChannelResolver", "Created broadcast channel successfully: ${chat.id} (isChannel=true)")
                AppResult.Success(chat.id)
            }
            is AppResult.Error -> AppResult.Error(createResult.exception, "Failed to create broadcast channel: ${createResult.message}")
            else -> AppResult.Error(IllegalStateException("Unknown response when creating broadcast channel"))
        }
    }

    /**
     * Finds an existing supergroup by title or creates a new supergroup forum if missing.
     * Guaranteed to create a real supergroup (isChannel = false, megagroup = true in MTProto), NEVER a broadcast channel.
     * Strictly verifies the resulting chat's type after creation.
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
                    !it.isChannel && (it.title.equals(title, ignoreCase = true) || it.title.contains("TeleVault Cloud (Supergroup)", ignoreCase = true))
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
                false,   // isChannel = false (supergroup megagroup: megagroup=true, broadcast=false in MTProto)
                description,
                null,
                0,
                false
            )
        )

        return when (createResult) {
            is AppResult.Success -> {
                val chat = createResult.data
                val sgType = chat.type as? TdApi.ChatTypeSupergroup
                if (sgType == null || sgType.isChannel) {
                    StructuredLogger.e("TdlibChannelResolver", "Chat created is a broadcast channel, expected supergroup (type=${chat.type})")
                    return AppResult.Error(IllegalStateException("Telegram created a broadcast channel instead of a supergroup (chatId=${chat.id}, isChannel=${sgType?.isChannel})"))
                }

                val newChatId = chat.id
                StructuredLogger.i("TdlibChannelResolver", "Created supergroup successfully: $newChatId (isChannel=false, isForum=${chat.viewAsTopics})")

                // Try to add configured bot as administrator if available
                try {
                    val firstBot = botDao.getAvailableBots().firstOrNull()
                    if (firstBot != null && firstBot.id > 0L) {
                        clientManager.executeSuspend(TdApi.AddChatMember(newChatId, firstBot.id, 0))
                        val adminRights = createDefaultAdminRights()
                        clientManager.executeSuspend(
                            TdApi.SetChatMemberStatus(
                                newChatId,
                                TdApi.MessageSenderUser(firstBot.id),
                                TdApi.ChatMemberStatusAdministrator("TeleVault", true, adminRights)
                            )
                        )
                        StructuredLogger.i("TdlibChannelResolver", "Added and promoted bot @${firstBot.username} in supergroup $newChatId")
                    }
                } catch (e: Exception) {
                    StructuredLogger.w("TdlibChannelResolver", "Could not add bot to supergroup: ${e.message}")
                }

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
                
                // Pre-create separate topics for all classification rules if forum mode is enabled
                if (isForum) {
                    try {
                        val sg = chat.type as? TdApi.ChatTypeSupergroup
                        if (sg != null) {
                            clientManager.executeSuspend(TdApi.ToggleSupergroupIsForum(sg.supergroupId, true, false))
                            StructuredLogger.i("TdlibChannelResolver", "Toggled isForum=true on supergroup ${sg.supergroupId}")
                        }
                    } catch (e: Exception) {
                        StructuredLogger.w("TdlibChannelResolver", "ToggleSupergroupIsForum notice: ${e.message}")
                    }
                    try {
                        createRuleTopics(newChatId)
                    } catch (e: Exception) {
                        StructuredLogger.w("TdlibChannelResolver", "Error initializing rule topics: ${e.message}")
                    }
                }

                AppResult.Success(newChatId)
            }
            is AppResult.Error -> AppResult.Error(createResult.exception, "Failed to create supergroup: ${createResult.message}")
            else -> AppResult.Error(IllegalStateException("Unknown response when creating supergroup"))
        }
    }

    /**
     * Creates a standard Telegram basic group via MTProto messages.createChat / TdApi.CreateNewBasicGroupChat.
     * Telegram requires at least one other participant (creator + at least 1 user), otherwise returning USERS_TOO_FEW.
     * If [invitedUserId] is null, defaults to the first active bot from BotDao.
     * Also detects if basic group was migrated to supergroup (BasicGroup.upgradedToSupergroupId)
     * and promotes the invited user/bot to administrator with upload permissions.
     */
    suspend fun getOrCreateBackupBasicGroup(
        title: String = "TeleVault Group",
        invitedUserId: Long? = null
    ): AppResult<Long> {
        // First check existing basic groups
        when (val channelsResult = getUserChannels(100)) {
            is AppResult.Success -> {
                val existing = channelsResult.data.firstOrNull {
                    !it.isChannel && !it.isForum && (it.title.equals(title, ignoreCase = true) || it.title.contains("TeleVault Group", ignoreCase = true))
                }
                if (existing != null) {
                    val resolvedChatId = checkAndResolveMigration(existing.chatId)
                    StructuredLogger.i("TdlibChannelResolver", "Found existing basic group: $resolvedChatId (${existing.title})")
                    return AppResult.Success(resolvedChatId)
                }
            }
            else -> Unit
        }

        val targetUserId = if (invitedUserId != null && invitedUserId > 0L) {
            invitedUserId
        } else {
            botDao.getAvailableBots().firstOrNull()?.id
        }

        if (targetUserId == null || targetUserId <= 0L) {
            return AppResult.Error(
                IllegalArgumentException("USERS_TOO_FEW"),
                "Telegram requires at least 2 members to create a group (USERS_TOO_FEW). Please configure a Bot in the Bots tab first or enter a user/bot ID to invite."
            )
        }

        StructuredLogger.i("TdlibChannelResolver", "Creating new basic group: '$title' inviting userId=$targetUserId")
        val createResult = clientManager.executeSuspend(
            TdApi.CreateNewBasicGroupChat(
                longArrayOf(targetUserId),
                title,
                0
            )
        )

        val createdGroup = when (createResult) {
            is AppResult.Success -> createResult.data
            is AppResult.Error -> {
                val errMsg = createResult.message
                val friendlyMessage = if (errMsg.contains("USERS_TOO_FEW", ignoreCase = true) || errMsg.contains("Users too few", ignoreCase = true)) {
                    "Telegram rejected group creation: at least 2 members are required (USERS_TOO_FEW). Ensure the invited user/bot ID is valid."
                } else {
                    "Failed to create basic group: $errMsg"
                }
                return AppResult.Error(createResult.exception, friendlyMessage)
            }
            else -> return AppResult.Error(IllegalStateException("Unknown response when creating basic group"))
        }

        val initialChatId = createdGroup.chatId
        if (createdGroup.failedToAddMembers?.failedToAddMembers?.isNotEmpty() == true) {
            StructuredLogger.w("TdlibChannelResolver", "Some members failed to be added: ${createdGroup.failedToAddMembers.failedToAddMembers.size}")
        }

        // Verify created chat's type
        val chatInfo = clientManager.executeSuspend(TdApi.GetChat(initialChatId))
        if (chatInfo is AppResult.Success) {
            val chat = chatInfo.data
            if (chat.type !is TdApi.ChatTypeBasicGroup && chat.type !is TdApi.ChatTypeSupergroup) {
                return AppResult.Error(IllegalStateException("Created chat is not a valid group (type=${chat.type})"))
            }
        }

        // Promote the invited user/bot to administrator with upload and message rights
        try {
            val adminRights = createDefaultAdminRights()
            clientManager.executeSuspend(
                TdApi.SetChatMemberStatus(
                    initialChatId,
                    TdApi.MessageSenderUser(targetUserId),
                    TdApi.ChatMemberStatusAdministrator("TeleVault", true, adminRights)
                )
            )
            StructuredLogger.i("TdlibChannelResolver", "Promoted participant $targetUserId to administrator in group $initialChatId")
        } catch (e: Exception) {
            StructuredLogger.w("TdlibChannelResolver", "Failed to promote member as administrator: ${e.message}")
        }

        // Send greeting message
        try {
            val initText = TdApi.FormattedText("🔒 TeleVault Group Initialized\nEnd-to-end encrypted storage ready.", null)
            val content = TdApi.InputMessageText(initText, null, false)
            clientManager.executeSuspend(
                TdApi.SendMessage(initialChatId, null, null, null, null, content)
            )
        } catch (e: Exception) {
            StructuredLogger.w("TdlibChannelResolver", "Initial group greeting skipped: ${e.message}")
        }

        // Upgrade basic group to supergroup so forum topics can be supported
        var finalChatId = initialChatId
        try {
            val upgradeRes = clientManager.executeSuspend(TdApi.UpgradeBasicGroupChatToSupergroupChat(initialChatId))
            if (upgradeRes is AppResult.Success) {
                val upgradedChat = upgradeRes.data
                finalChatId = upgradedChat.id
                val sgType = upgradedChat.type as? TdApi.ChatTypeSupergroup
                if (sgType != null) {
                    clientManager.executeSuspend(TdApi.ToggleSupergroupIsForum(sgType.supergroupId, true, false))
                    StructuredLogger.i("TdlibChannelResolver", "Upgraded basic group to supergroup forum $finalChatId and enabled forum mode")
                }
            } else {
                finalChatId = checkAndResolveMigration(initialChatId)
            }
        } catch (e: Exception) {
            StructuredLogger.w("TdlibChannelResolver", "Basic group upgrade failed: ${e.message}")
            finalChatId = checkAndResolveMigration(initialChatId)
        }

        // Initialize rule-based topics
        try {
            createRuleTopics(finalChatId)
        } catch (e: Exception) {
            StructuredLogger.w("TdlibChannelResolver", "Error initializing topics on basic group: ${e.message}")
        }

        StructuredLogger.i("TdlibChannelResolver", "Created basic group successfully: $finalChatId (migrated=${finalChatId != initialChatId})")
        return AppResult.Success(finalChatId)
    }

    /**
     * Checks if a basic group chat has migrated to a supergroup (BasicGroup.upgradedToSupergroupId != 0).
     * If so, resolves and returns the new supergroup's chatId.
     */
    open suspend fun checkAndResolveMigration(chatId: Long): Long {
        try {
            val chatRes = clientManager.executeSuspend(TdApi.GetChat(chatId))
            if (chatRes is AppResult.Success) {
                val chat = chatRes.data
                if (chat.type is TdApi.ChatTypeBasicGroup) {
                    val bg = chat.type as TdApi.ChatTypeBasicGroup
                    val bgRes = clientManager.executeSuspend(TdApi.GetBasicGroup(bg.basicGroupId))
                    if (bgRes is AppResult.Success) {
                        val upgradedId = bgRes.data.upgradedToSupergroupId
                        if (upgradedId != 0L) {
                            StructuredLogger.i("TdlibChannelResolver", "Chat $chatId migrated to supergroup $upgradedId")
                            val sgChatRes = clientManager.executeSuspend(TdApi.CreateSupergroupChat(upgradedId, false))
                            if (sgChatRes is AppResult.Success) {
                                return sgChatRes.data.id
                            }
                        }
                    }
                }
            }
        } catch (e: Exception) {
            StructuredLogger.w("TdlibChannelResolver", "Error checking group migration: ${e.message}")
        }
        return chatId
    }

    private fun createDefaultAdminRights(): TdApi.ChatAdministratorRights {
        return TdApi.ChatAdministratorRights().apply {
            canManageChat = true
            canChangeInfo = true
            canPostMessages = true
            canEditMessages = true
            canDeleteMessages = true
            canInviteUsers = true
            canRestrictMembers = true
            canPinMessages = true
            canManageTopics = true
            canPromoteMembers = false
            canManageVideoChats = false
            canPostStories = false
            canEditStories = false
            canDeleteStories = false
            canManageDirectMessages = false
            isAnonymous = false
        }
    }

    /**
     * Creates separate topics corresponding to all classification rules in a supergroup.
     * Ensures forum topics are enabled on the chat before creating the topics.
     */
    open suspend fun createRuleTopics(chatId: Long, customTopics: List<String>? = null): AppResult<List<String>> {
        var targetChatId = chatId
        // 1. Check chat type and ensure forum is enabled
        val chatRes = clientManager.executeSuspend(TdApi.GetChat(chatId))
        if (chatRes is AppResult.Success) {
            val chat = chatRes.data
            if (chat.type is TdApi.ChatTypeBasicGroup) {
                // Basic group must be upgraded to supergroup to support topics
                StructuredLogger.i("TdlibChannelResolver", "Upgrading basic group $chatId to supergroup for topics")
                val upgradeRes = clientManager.executeSuspend(TdApi.UpgradeBasicGroupChatToSupergroupChat(chatId))
                if (upgradeRes is AppResult.Success) {
                    targetChatId = upgradeRes.data.id
                    val sgType = upgradeRes.data.type as? TdApi.ChatTypeSupergroup
                    if (sgType != null) {
                        clientManager.executeSuspend(TdApi.ToggleSupergroupIsForum(sgType.supergroupId, true, false))
                    }
                } else {
                    targetChatId = checkAndResolveMigration(chatId)
                }
            } else if (chat.type is TdApi.ChatTypeSupergroup) {
                val sg = chat.type as TdApi.ChatTypeSupergroup
                if (!sg.isChannel) {
                    try {
                        clientManager.executeSuspend(TdApi.ToggleSupergroupIsForum(sg.supergroupId, true, false))
                        StructuredLogger.i("TdlibChannelResolver", "Ensured forum mode enabled on supergroupId=${sg.supergroupId}")
                    } catch (e: Exception) {
                        StructuredLogger.w("TdlibChannelResolver", "ToggleSupergroupIsForum notice: ${e.message}")
                    }
                }
            }
        }

        // 2. Resolve rule-based topics
        val topicsToCreate = if (!customTopics.isNullOrEmpty()) {
            customTopics
        } else {
            val activeRules = try { ruleDao.getActiveRulesOrdered() } catch (e: Exception) { emptyList() }
            val ruleTopics = if (activeRules.isNotEmpty()) {
                activeRules.map { it.destinationTopic }
            } else {
                DEFAULT_RULE_TOPICS
            }
            (ruleTopics + "Backups").map { it.trim() }.filter { it.isNotBlank() && !it.equals("General", ignoreCase = true) }.distinct()
        }

        StructuredLogger.i("TdlibChannelResolver", "Initializing ${topicsToCreate.size} rule topics in chat $targetChatId: $topicsToCreate")
        val created = mutableListOf<String>()
        for (topicName in topicsToCreate) {
            try {
                val res = getOrCreateTopic(targetChatId, topicName)
                if (res is AppResult.Success && res.data != null) {
                    created.add(topicName)
                }
            } catch (e: Exception) {
                StructuredLogger.w("TdlibChannelResolver", "Failed to create topic '$topicName': ${e.message}")
            }
        }

        return AppResult.Success(created)
    }

    /**
     * Preflight write-access verification check before upload batch or chat linking.
     * Inspects TDLib client authorization, directory writability, target chat resolution,
     * and posting/topic creation permissions.
     */
    open suspend fun verifyWriteAccess(chatId: Long, needCreateTopics: Boolean = false): PreflightResult {
        // 1. Check client initialized
        if (!clientManager.isRunning) {
            return PreflightResult.Failure(
                PreflightFailureReason.CLIENT_NOT_INITIALIZED,
                "Telegram MTProto client is not running or initialized.",
                "Go to Settings -> Telegram MTProto and initialize the session."
            )
        }

        // 2. Check authorization state
        val authStateRes = clientManager.executeSuspend(TdApi.GetAuthorizationState())
        if (authStateRes !is AppResult.Success || authStateRes.data !is TdApi.AuthorizationStateReady) {
            return PreflightResult.Failure(
                PreflightFailureReason.CLIENT_NOT_AUTHORIZED,
                "Telegram MTProto account is not fully authorized.",
                "Log in with your phone number and verification code in Settings."
            )
        }

        // 3. Check database directory writability
        try {
            val baseDir = context?.filesDir ?: File(System.getProperty("java.io.tmpdir") ?: ".")
            val testFile = File(baseDir, "tdlib_rw_check_${System.currentTimeMillis()}.tmp")
            testFile.writeText("ok")
            testFile.delete()
        } catch (e: Exception) {
            return PreflightResult.Failure(
                PreflightFailureReason.DATABASE_NOT_WRITABLE,
                "TDLib session database storage directory is not writable: ${e.message}",
                "Check Android app storage permissions or restart the app."
            )
        }

        // 4. Check target chat resolvable
        val chatRes = clientManager.executeSuspend(TdApi.GetChat(chatId))
        val chat = when (chatRes) {
            is AppResult.Success -> chatRes.data
            is AppResult.Error -> return PreflightResult.Failure(
                PreflightFailureReason.CHAT_NOT_RESOLVED,
                "Unable to resolve target chat (ID: $chatId): ${chatRes.message}",
                "Ensure the chat ID, username, or invite link is correct and your account has access to the chat."
            )
            else -> return PreflightResult.Failure(
                PreflightFailureReason.CHAT_NOT_RESOLVED,
                "Unknown response while resolving target chat (ID: $chatId).",
                "Verify network connection and try again."
            )
        }

        // 5. Saved Messages is always writable
        if (chat.type is TdApi.ChatTypePrivate) {
            return PreflightResult.Success
        }

        // 6. Get current user ID to inspect chat member rights
        val meRes = clientManager.executeSuspend(TdApi.GetMe())
        val myUserId = (meRes as? AppResult.Success)?.data?.id ?: 0L

        var memberStatus: TdApi.ChatMemberStatus? = null
        if (chat.type is TdApi.ChatTypeSupergroup) {
            val sg = chat.type as TdApi.ChatTypeSupergroup
            try {
                val sgRes = clientManager.executeSuspend(TdApi.GetSupergroup(sg.supergroupId))
                if (sgRes is AppResult.Success) {
                    val data = sgRes.data
                    if (data is TdApi.Supergroup) {
                        memberStatus = data.status
                    }
                }
            } catch (e: Exception) {
                StructuredLogger.w("TdlibChannelResolver", "Supergroup status check notice: ${e.message}")
            }
        } else if (chat.type is TdApi.ChatTypeBasicGroup) {
            val bg = chat.type as TdApi.ChatTypeBasicGroup
            try {
                val bgRes = clientManager.executeSuspend(TdApi.GetBasicGroup(bg.basicGroupId))
                if (bgRes is AppResult.Success) {
                    val data = bgRes.data
                    if (data is TdApi.BasicGroup) {
                        memberStatus = data.status
                    }
                }
            } catch (e: Exception) {
                StructuredLogger.w("TdlibChannelResolver", "BasicGroup status check notice: ${e.message}")
            }
        }
        if (memberStatus == null && myUserId != 0L) {
            try {
                val memberRes = clientManager.executeSuspend(TdApi.GetChatMember(chatId, TdApi.MessageSenderUser(myUserId)))
                if (memberRes is AppResult.Success) {
                    val data = memberRes.data
                    if (data is TdApi.ChatMember) {
                        memberStatus = data.status
                    }
                }
            } catch (e: Exception) {
                StructuredLogger.w("TdlibChannelResolver", "ChatMember check notice: ${e.message}")
            }
        }

        val isOwnerOrAdmin = memberStatus is TdApi.ChatMemberStatusCreator || memberStatus is TdApi.ChatMemberStatusAdministrator

        if (chat.type is TdApi.ChatTypeSupergroup) {
            val sg = chat.type as TdApi.ChatTypeSupergroup

            if (sg.isChannel) {
                // Broadcast Channel: Must be Creator or Administrator with canPostMessages
                val canPost = when (memberStatus) {
                    is TdApi.ChatMemberStatusCreator -> true
                    is TdApi.ChatMemberStatusAdministrator -> memberStatus.rights.canPostMessages
                    else -> false
                }
                if (!canPost) {
                    return PreflightResult.Failure(
                        PreflightFailureReason.CHANNEL_NOT_ADMIN,
                        "Your account lacks 'Post Messages' rights in this broadcast channel.",
                        "Make your account an administrator with 'Post Messages' permission, or select a Group/Saved Messages."
                    )
                }
            } else {
                // Supergroup / Megagroup
                when (memberStatus) {
                    is TdApi.ChatMemberStatusBanned -> return PreflightResult.Failure(
                        PreflightFailureReason.CHAT_RESTRICTED_OR_BANNED,
                        "Your account is banned in this group.",
                        "Choose a different group or Saved Messages."
                    )
                    is TdApi.ChatMemberStatusRestricted -> {
                        if (!memberStatus.permissions.canSendDocuments &&
                            !memberStatus.permissions.canSendPhotos &&
                            !memberStatus.permissions.canSendVideos &&
                            !memberStatus.permissions.canSendBasicMessages
                        ) {
                            return PreflightResult.Failure(
                                PreflightFailureReason.NO_SEND_MEDIA_PERMISSION,
                                "Your account is restricted from sending media/documents in this group.",
                                "Ask an administrator to lift member restrictions on your account."
                            )
                        }
                    }
                    else -> Unit
                }

                // If not creator/admin, check default member permissions
                if (!isOwnerOrAdmin) {
                    val canSend = chat.permissions.canSendDocuments ||
                        chat.permissions.canSendPhotos ||
                        chat.permissions.canSendVideos ||
                        chat.permissions.canSendBasicMessages
                    if (!canSend) {
                        return PreflightResult.Failure(
                            PreflightFailureReason.NO_SEND_MEDIA_PERMISSION,
                            "Sending documents and media is disabled for regular members in this group.",
                            "Enable 'Send Documents' or 'Send Media' in group permissions or promote your account to administrator."
                        )
                    }
                }

                if (needCreateTopics) {
                    val canManageTopics = memberStatus is TdApi.ChatMemberStatusCreator ||
                        (memberStatus is TdApi.ChatMemberStatusAdministrator && memberStatus.rights.canManageTopics)
                    val canCreateTopics = canManageTopics || chat.permissions.canCreateTopics
                    if (!canCreateTopics) {
                        return PreflightResult.Failure(
                            PreflightFailureReason.FORUM_TOPICS_NOT_ALLOWED,
                            "Your account lacks permission to create forum topics in this group.",
                            "Enable 'Create Topics' in group permissions or grant 'Manage Topics' admin rights."
                        )
                    }
                }
            }
        } else if (chat.type is TdApi.ChatTypeBasicGroup) {
            when (memberStatus) {
                is TdApi.ChatMemberStatusBanned -> return PreflightResult.Failure(
                    PreflightFailureReason.CHAT_RESTRICTED_OR_BANNED,
                    "Your account is banned in this group.",
                    "Choose a different group or Saved Messages."
                )
                is TdApi.ChatMemberStatusRestricted -> {
                    if (!memberStatus.permissions.canSendDocuments &&
                        !memberStatus.permissions.canSendPhotos &&
                        !memberStatus.permissions.canSendVideos &&
                        !memberStatus.permissions.canSendBasicMessages
                    ) {
                        return PreflightResult.Failure(
                            PreflightFailureReason.NO_SEND_MEDIA_PERMISSION,
                            "Your account is restricted from sending media in this group.",
                            "Ask a group admin to lift restrictions."
                        )
                    }
                }
                else -> Unit
            }
            // In basic groups, creators, admins, and normal members can send media freely
        }

        return PreflightResult.Success
    }

    /**
     * Resolves a chat target by query string:
     * - "Saved Messages" or empty -> self chat
     * - Numeric ID (e.g. -100...) -> chat lookup
     * - @username or t.me/username -> search public chat
     * - Invite link -> validate and join if needed
     */
    open suspend fun resolveChatByQuery(query: String): AppResult<TelegramDriveChannel> {
        val trimmed = query.trim()
        if (trimmed.isBlank() || trimmed.equals("Saved Messages", ignoreCase = true) || trimmed.equals("me", ignoreCase = true)) {
            return when (val savedRes = getSavedMessagesChatId()) {
                is AppResult.Success -> {
                    when (val chatRes = clientManager.executeSuspend(TdApi.GetChat(savedRes.data))) {
                        is AppResult.Success -> AppResult.Success(
                            TelegramDriveChannel(
                                chatId = chatRes.data.id,
                                title = "Saved Messages",
                                isChannel = false,
                                isForum = false,
                                unreadCount = 0
                            )
                        )
                        else -> AppResult.Success(
                            TelegramDriveChannel(
                                chatId = savedRes.data,
                                title = "Saved Messages",
                                isChannel = false,
                                isForum = false,
                                unreadCount = 0
                            )
                        )
                    }
                }
                is AppResult.Error -> savedRes
                else -> AppResult.Error(IllegalStateException("Failed to resolve Saved Messages"))
            }
        }

        // 1. If numeric (Chat ID)
        val parsedId = trimmed.toLongOrNull()
        if (parsedId != null) {
            val resolvedId = checkAndResolveMigration(parsedId)
            return when (val chatRes = clientManager.executeSuspend(TdApi.GetChat(resolvedId))) {
                is AppResult.Success -> {
                    val c = chatRes.data
                    val isChan = (c.type as? TdApi.ChatTypeSupergroup)?.isChannel ?: false
                    AppResult.Success(
                        TelegramDriveChannel(
                            chatId = c.id,
                            title = c.title,
                            isChannel = isChan,
                            isForum = c.viewAsTopics,
                            unreadCount = c.unreadCount
                        )
                    )
                }
                is AppResult.Error -> AppResult.Error(chatRes.exception, "Chat ID $parsedId not found: ${chatRes.message}")
                else -> AppResult.Error(IllegalStateException("Unknown response for chat ID $parsedId"))
            }
        }

        // 2. If username (@username or t.me/username)
        val cleanUsername = trimmed
            .removePrefix("https://t.me/")
            .removePrefix("http://t.me/")
            .removePrefix("t.me/")
            .removePrefix("@")
            .trim('/')

        if (!cleanUsername.startsWith("+") && !cleanUsername.contains("joinchat") && cleanUsername.matches(Regex("[a-zA-Z0-9_]{4,}"))) {
            return when (val searchRes = clientManager.executeSuspend(TdApi.SearchPublicChat(cleanUsername))) {
                is AppResult.Success -> {
                    val c = searchRes.data
                    val isChan = (c.type as? TdApi.ChatTypeSupergroup)?.isChannel ?: false
                    AppResult.Success(
                        TelegramDriveChannel(
                            chatId = c.id,
                            title = c.title,
                            isChannel = isChan,
                            isForum = c.viewAsTopics,
                            unreadCount = c.unreadCount
                        )
                    )
                }
                is AppResult.Error -> AppResult.Error(searchRes.exception, "Public chat @$cleanUsername not found: ${searchRes.message}")
                else -> AppResult.Error(IllegalStateException("Unknown response searching @$cleanUsername"))
            }
        }

        // 3. If invite link
        if (trimmed.contains("t.me/+") || trimmed.contains("joinchat") || trimmed.contains("t.me/joinchat")) {
            return when (val inviteRes = clientManager.executeSuspend(TdApi.CheckChatInviteLink(trimmed))) {
                is AppResult.Success -> {
                    val info = inviteRes.data
                    if (info.chatId != 0L) {
                        val resolvedId = checkAndResolveMigration(info.chatId)
                        when (val chatRes = clientManager.executeSuspend(TdApi.GetChat(resolvedId))) {
                            is AppResult.Success -> {
                                val c = chatRes.data
                                val isChan = (c.type as? TdApi.ChatTypeSupergroup)?.isChannel ?: false
                                return AppResult.Success(
                                    TelegramDriveChannel(
                                        chatId = c.id,
                                        title = c.title,
                                        isChannel = isChan,
                                        isForum = c.viewAsTopics,
                                        unreadCount = c.unreadCount
                                    )
                                )
                            }
                            else -> Unit
                        }
                    }
                    // Try joining if not yet a member
                    when (val joinRes = clientManager.executeSuspend(TdApi.JoinChatByInviteLink(trimmed))) {
                        is AppResult.Success -> {
                            val c = joinRes.data
                            val isChan = (c.type as? TdApi.ChatTypeSupergroup)?.isChannel ?: false
                            AppResult.Success(
                                TelegramDriveChannel(
                                    chatId = c.id,
                                    title = c.title,
                                    isChannel = isChan,
                                    isForum = c.viewAsTopics,
                                    unreadCount = c.unreadCount
                                )
                            )
                        }
                        is AppResult.Error -> AppResult.Error(joinRes.exception, "Failed to join via invite link: ${joinRes.message}")
                        else -> AppResult.Error(IllegalStateException("Unknown response joining invite link"))
                    }
                }
                is AppResult.Error -> AppResult.Error(inviteRes.exception, "Invalid invite link: ${inviteRes.message}")
                else -> AppResult.Error(IllegalStateException("Unknown response validating invite link"))
            }
        }

        return AppResult.Error(IllegalArgumentException("Invalid chat target: '$query'. Enter a @username, invite link, chat ID, or 'Saved Messages'."))
    }

    /**
     * Resolves a forum topic ID by name in a supergroup.
     */
    open suspend fun resolveTopicThreadId(chatId: Long, topicName: String): AppResult<Long?> {
        val targetChatId = checkAndResolveMigration(chatId)
        val cached = topicCacheDao.getTopic(topicName, targetChatId.toString())
            ?: topicCacheDao.getTopic(topicName, chatId.toString())
        if (cached != null) {
            return AppResult.Success(cached.messageThreadId)
        }

        val topicsResult = clientManager.executeSuspend(
            TdApi.GetForumTopics(
                targetChatId,
                "",
                0,
                0L,
                0,
                100
            )
        )

        return when (topicsResult) {
            is AppResult.Success -> {
                val cleanQuery = topicName.trim().lowercase()
                val alphanumericQuery = cleanQuery.replace(Regex("[^a-zA-Z0-9]"), "")
                val matched = topicsResult.data.topics.firstOrNull { topic ->
                    val name = topic.info.name.trim().lowercase()
                    val alphanumericName = name.replace(Regex("[^a-zA-Z0-9]"), "")
                    name == cleanQuery ||
                    (alphanumericQuery.isNotEmpty() && alphanumericName == alphanumericQuery) ||
                    name.contains(cleanQuery) ||
                    (cleanQuery.length >= 4 && cleanQuery.contains(name))
                }
                val threadId = matched?.info?.forumTopicId?.toLong()
                if (threadId != null) {
                    try {
                        topicCacheDao.insertOrUpdate(
                            TopicCacheEntity(
                                topicName = topicName,
                                messageThreadId = threadId,
                                supergroupId = targetChatId.toString()
                            )
                        )
                    } catch (e: Exception) {
                        StructuredLogger.w("TdlibChannelResolver", "Failed to cache resolved topic: ${e.message}")
                    }
                }
                AppResult.Success(threadId)
            }
            is AppResult.Error -> AppResult.Error(topicsResult.exception, "Failed to resolve forum topics: ${topicsResult.message}")
            else -> AppResult.Error(IllegalStateException("Unknown response when resolving forum topics"))
        }
    }

    /**
     * Resolves a forum topic ID by name in a supergroup, or creates a new topic if missing.
     * Ensures forum mode is toggled on the supergroup and never silently swallows creation errors.
     */
    open suspend fun getOrCreateTopic(chatId: Long, topicName: String): AppResult<Long?> {
        if (topicName.isBlank() || topicName.equals("General", ignoreCase = true)) {
            return AppResult.Success(null)
        }

        val targetChatId = checkAndResolveMigration(chatId)

        // 1. Check local cache and remote topics
        when (val res = resolveTopicThreadId(targetChatId, topicName)) {
            is AppResult.Success -> {
                if (res.data != null) return AppResult.Success(res.data)
            }
            else -> Unit
        }

        // 2. Ensure supergroup has forum mode enabled
        var effectiveChatId = targetChatId
        val chatRes = clientManager.executeSuspend(TdApi.GetChat(targetChatId))
        if (chatRes is AppResult.Success) {
            val chat = chatRes.data
            if (chat.type is TdApi.ChatTypeBasicGroup) {
                val upgradeRes = clientManager.executeSuspend(TdApi.UpgradeBasicGroupChatToSupergroupChat(targetChatId))
                if (upgradeRes is AppResult.Success) {
                    effectiveChatId = upgradeRes.data.id
                    val sgType = upgradeRes.data.type as? TdApi.ChatTypeSupergroup
                    if (sgType != null) {
                        try {
                            clientManager.executeSuspend(TdApi.ToggleSupergroupIsForum(sgType.supergroupId, true, false))
                        } catch (e: Exception) {
                            StructuredLogger.w("TdlibChannelResolver", "ToggleSupergroupIsForum on upgraded: ${e.message}")
                        }
                    }
                }
            } else if (chat.type is TdApi.ChatTypeSupergroup) {
                val sg = chat.type as TdApi.ChatTypeSupergroup
                if (!chat.viewAsTopics && !sg.isChannel) {
                    try {
                        clientManager.executeSuspend(TdApi.ToggleSupergroupIsForum(sg.supergroupId, true, false))
                        StructuredLogger.i("TdlibChannelResolver", "Enabled forum mode on supergroup ${sg.supergroupId}")
                    } catch (e: Exception) {
                        StructuredLogger.w("TdlibChannelResolver", "ToggleSupergroupIsForum: ${e.message}")
                    }
                }
            }
        }

        // 3. Create new forum topic in supergroup
        StructuredLogger.i("TdlibChannelResolver", "Creating forum topic '$topicName' in chatId=$effectiveChatId")
        val createQuery = TdApi.CreateForumTopic(
            effectiveChatId,
            topicName,
            false, // isNameImplicit
            TdApi.ForumTopicIcon(0x6FB9F0, 0L)
        )

        return when (val createRes = clientManager.executeSuspend(createQuery)) {
            is AppResult.Success -> {
                val topicId = createRes.data.forumTopicId.toLong()
                StructuredLogger.i("TdlibChannelResolver", "Created forum topic '$topicName' with ID=$topicId")
                try {
                    topicCacheDao.insertOrUpdate(
                        TopicCacheEntity(
                            topicName = topicName,
                            messageThreadId = topicId,
                            supergroupId = chatId.toString()
                        )
                    )
                } catch (e: Exception) {
                    StructuredLogger.w("TdlibChannelResolver", "Failed to cache topic: ${e.message}")
                }
                AppResult.Success(topicId)
            }
            is AppResult.Error -> {
                StructuredLogger.e("TdlibChannelResolver", "Could not create topic '$topicName': ${createRes.message}")
                AppResult.Error(createRes.exception, "Failed to create topic '$topicName': ${createRes.message}")
            }
            else -> AppResult.Error(IllegalStateException("Unknown response when creating topic '$topicName'"))
        }
    }

    /**
     * Automatically reconciles files already backed up to a Telegram chat:
     * - Paging through chat history (per topic for forum groups)
     * - Parsing machine-readable 'tv:v1:<sha256-first-32>:<size>' tags
     * - Fallback: matching original filename and file size as 'probable'
     * - Updating uploads table and marking local files as uploaded
     */
    open suspend fun reconcileChatHistory(
        chatId: Long,
        onProgress: ((scanned: Int, matched: Int) -> Unit)? = null
    ): AppResult<ReconcileResult> {
        val chatRes = clientManager.executeSuspend(TdApi.GetChat(chatId))
        val chat = when (chatRes) {
            is AppResult.Success -> chatRes.data
            is AppResult.Error -> return AppResult.Error(chatRes.exception, "Cannot load chat for reconciliation: ${chatRes.message}")
            else -> return AppResult.Error(IllegalStateException("Failed to load chat $chatId"))
        }

        var scannedCount = 0
        var matchedCount = 0
        var probableCount = 0
        var newlyMarkedUploaded = 0

        val messageBatches = mutableListOf<Pair<Long?, List<TdApi.Message>>>()

        if (chat.viewAsTopics) {
            // Forum supergroup: fetch topics and page history per topic
            val topicsRes = clientManager.executeSuspend(TdApi.GetForumTopics(chatId, "", 0, 0, 0, 100))
            val topicIds = mutableListOf<Long>()
            if (topicsRes is AppResult.Success) {
                for (topic in topicsRes.data.topics) {
                    topicIds.add(topic.info.forumTopicId.toLong())
                }
            }
            topicIds.add(0L) // Include general thread

            for (tId in topicIds.distinct()) {
                var fromMsgId = 0L
                var keepFetching = true
                var topicMsgCount = 0

                while (keepFetching && topicMsgCount < 500) {
                    val threadHistoryRes = if (tId != 0L) {
                        clientManager.executeSuspend(
                            TdApi.GetMessageThreadHistory(chatId, tId, fromMsgId, 0, 100)
                        )
                    } else {
                        clientManager.executeSuspend(
                            TdApi.GetChatHistory(chatId, fromMsgId, 0, 100, false)
                        )
                    }

                    if (threadHistoryRes is AppResult.Success && threadHistoryRes.data.messages.isNotEmpty()) {
                        val msgs = threadHistoryRes.data.messages
                        messageBatches.add((if (tId != 0L) tId else null) to msgs.toList())
                        topicMsgCount += msgs.size
                        fromMsgId = msgs.last().id
                        if (msgs.size < 100) {
                            keepFetching = false
                        }
                    } else {
                        keepFetching = false
                    }
                }
            }
        } else {
            // Channel, Saved Messages, or regular group
            var fromMsgId = 0L
            var keepFetching = true
            var totalMsgs = 0

            while (keepFetching && totalMsgs < 1000) {
                val histRes = clientManager.executeSuspend(
                    TdApi.GetChatHistory(chatId, fromMsgId, 0, 100, false)
                )
                if (histRes is AppResult.Success && histRes.data.messages.isNotEmpty()) {
                    val msgs = histRes.data.messages
                    messageBatches.add(null to msgs.toList())
                    totalMsgs += msgs.size
                    fromMsgId = msgs.last().id
                    if (msgs.size < 100) {
                        keepFetching = false
                    }
                } else {
                    keepFetching = false
                }
            }
        }

        // Reconcile each message
        for ((batchTopicId, batchMsgs) in messageBatches) {
            for (msg in batchMsgs) {
                scannedCount++
                var captionText: String? = null
                var docFileName: String? = null
                var docFileSize: Long = 0L
                var fileUniqueId: String? = null

                when (val content = msg.content) {
                    is TdApi.MessageDocument -> {
                        captionText = content.caption?.text
                        docFileName = content.document?.fileName
                        docFileSize = content.document?.document?.size ?: 0L
                        fileUniqueId = content.document?.document?.remote?.uniqueId
                    }
                    is TdApi.MessagePhoto -> {
                        captionText = content.caption?.text
                        val largest = content.photo?.sizes?.maxByOrNull { it.photo?.size ?: 0 }
                        docFileSize = largest?.photo?.size?.toLong() ?: 0L
                        fileUniqueId = largest?.photo?.remote?.uniqueId
                    }
                    is TdApi.MessageVideo -> {
                        captionText = content.caption?.text
                        docFileName = content.video?.fileName
                        docFileSize = content.video?.video?.size ?: 0L
                        fileUniqueId = content.video?.video?.remote?.uniqueId
                    }
                    is TdApi.MessageText -> {
                        captionText = content.text?.text
                    }
                    else -> Unit
                }

                // 1. Try exact machine tag match
                val tag = CaptionBuilder.parseMachineTag(captionText)
                if (tag != null) {
                    val matched = mediaFileDao.findBySha256PrefixAndSize(tag.sha256Prefix, tag.sizeBytes)
                    if (matched != null) {
                        matchedCount++
                        val uploadedAt = if (msg.date > 0) msg.date * 1000L else System.currentTimeMillis()
                        if (!matched.isUploaded) {
                            newlyMarkedUploaded++
                            mediaFileDao.markUploaded(matched.id, uploadedAt, msg.id, fileUniqueId)
                        }
                        uploadDao.upsert(
                            UploadEntity(
                                fileKey = matched.id,
                                sha256 = matched.sha256Hash,
                                size = matched.fileSizeBytes,
                                mime = matched.mimeType,
                                localId = matched.id,
                                chatId = chatId,
                                topicId = batchTopicId,
                                messageId = msg.id,
                                remoteFileUniqueId = fileUniqueId,
                                status = "uploaded",
                                isProbableMatch = false,
                                uploadedAt = uploadedAt
                            )
                        )
                        onProgress?.invoke(scannedCount, matchedCount)
                        continue
                    }
                }

                // 2. Fallback: match by filename + size for older untagged uploads
                if (!docFileName.isNullOrBlank() && docFileSize > 0L) {
                    val matched = mediaFileDao.findByFileNameAndSize(docFileName, docFileSize)
                    if (matched != null) {
                        probableCount++
                        val uploadedAt = if (msg.date > 0) msg.date * 1000L else System.currentTimeMillis()
                        if (!matched.isUploaded) {
                            newlyMarkedUploaded++
                            mediaFileDao.markUploaded(matched.id, uploadedAt, msg.id, fileUniqueId)
                        }
                        uploadDao.upsert(
                            UploadEntity(
                                fileKey = matched.id,
                                sha256 = matched.sha256Hash,
                                size = matched.fileSizeBytes,
                                mime = matched.mimeType,
                                localId = matched.id,
                                chatId = chatId,
                                topicId = batchTopicId,
                                messageId = msg.id,
                                remoteFileUniqueId = fileUniqueId,
                                status = "uploaded",
                                isProbableMatch = true,
                                uploadedAt = uploadedAt
                            )
                        )
                    }
                }

                onProgress?.invoke(scannedCount, matchedCount + probableCount)
            }
        }

        StructuredLogger.i(
            "TdlibChannelResolver",
            "Reconcile complete for chat $chatId: scanned $scannedCount messages, matched $matchedCount exact, $probableCount probable, newly marked $newlyMarkedUploaded"
        )

        return AppResult.Success(
            ReconcileResult(
                scannedMessages = scannedCount,
                matchedFiles = matchedCount,
                probableMatches = probableCount,
                newlyMarkedUploaded = newlyMarkedUploaded
            )
        )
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
