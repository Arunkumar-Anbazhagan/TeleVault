package com.televault.core.telegram.tdlib

import com.televault.core.common.model.AppResult
import com.televault.core.common.model.BotStatus
import com.televault.core.common.util.StructuredLogger
import com.televault.core.data.database.dao.BotDao
import com.televault.core.data.database.dao.RuleDao
import com.televault.core.data.database.dao.TopicCacheDao
import com.televault.core.data.database.entity.BotEntity
import com.televault.core.data.database.entity.RuleEntity
import com.televault.core.data.database.entity.TopicCacheEntity
import org.drinkless.tdlib.TdApi
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
open class TdlibChannelResolver @Inject constructor(
    private val clientManager: TdLibClientManager,
    private val botDao: BotDao,
    private val ruleDao: RuleDao,
    private val topicCacheDao: TopicCacheDao
) {
    companion object {
        val DEFAULT_RULE_TOPICS = listOf(
            "Screenshots · Tech",
            "Screenshots",
            "Camera",
            "Photos",
            "WhatsApp",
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
        }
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
     * Resolves a forum topic ID by name in a supergroup.
     */
    open suspend fun resolveTopicThreadId(chatId: Long, topicName: String): AppResult<Long?> {
        val cached = topicCacheDao.getTopic(topicName, chatId.toString())
        if (cached != null) {
            return AppResult.Success(cached.messageThreadId)
        }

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
                val threadId = matched?.info?.forumTopicId?.toLong()
                if (threadId != null) {
                    try {
                        topicCacheDao.insertOrUpdate(
                            TopicCacheEntity(
                                topicName = topicName,
                                messageThreadId = threadId,
                                supergroupId = chatId.toString()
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
