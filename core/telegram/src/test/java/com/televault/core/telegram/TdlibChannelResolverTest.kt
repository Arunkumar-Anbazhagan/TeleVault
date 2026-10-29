package com.televault.core.telegram

import com.televault.core.common.model.AppResult
import com.televault.core.telegram.tdlib.TdLibClientManager
import com.televault.core.telegram.tdlib.TdlibChannelResolver
import kotlinx.coroutines.test.runTest
import org.drinkless.tdlib.TdApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class TdlibChannelResolverTest {

    private lateinit var mockClientManager: TdLibClientManager
    private lateinit var resolver: TdlibChannelResolver

    @Before
    fun setUp() {
        mockClientManager = object : TdLibClientManager() {
            override fun <T : TdApi.Object> send(query: TdApi.Function<T>, callback: ((AppResult<T>) -> Unit)?) {
                when (query.constructor) {
                    TdApi.GetMe.CONSTRUCTOR -> {
                        val user = TdApi.User().apply {
                            id = 7777777L
                            firstName = "TestUser"
                        }
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(user as T))
                    }
                    TdApi.CreatePrivateChat.CONSTRUCTOR -> {
                        val req = query as TdApi.CreatePrivateChat
                        val chat = TdApi.Chat().apply {
                            id = req.userId
                            title = "Saved Messages"
                            type = TdApi.ChatTypePrivate(req.userId)
                        }
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(chat as T))
                    }
                    TdApi.LoadChats.CONSTRUCTOR -> {
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(TdApi.Ok() as T))
                    }
                    TdApi.GetChats.CONSTRUCTOR -> {
                        val chats = TdApi.Chats(2, longArrayOf(101L, 102L))
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(chats as T))
                    }
                    TdApi.GetChat.CONSTRUCTOR -> {
                        val req = query as TdApi.GetChat
                        val chat = when (req.chatId) {
                            101L -> TdApi.Chat().apply {
                                id = 101L
                                title = "TeleVault Cloud"
                                type = TdApi.ChatTypeSupergroup(1001L, false)
                                viewAsTopics = true
                            }
                            50505L -> TdApi.Chat().apply {
                                id = 50505L
                                title = "TeleVault Group"
                                type = TdApi.ChatTypeBasicGroup(606L)
                                viewAsTopics = false
                            }
                            else -> TdApi.Chat().apply {
                                id = 102L
                                title = "Some Regular Group"
                                type = TdApi.ChatTypeBasicGroup(500L)
                                viewAsTopics = false
                            }
                        }
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(chat as T))
                    }
                    TdApi.CreateNewSupergroupChat.CONSTRUCTOR -> {
                        val req = query as TdApi.CreateNewSupergroupChat
                        val newChat = TdApi.Chat().apply {
                            id = 999999L
                            title = req.title
                            type = TdApi.ChatTypeSupergroup(888L, req.isChannel)
                            viewAsTopics = req.isForum
                        }
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(newChat as T))
                    }
                    TdApi.CreateNewBasicGroupChat.CONSTRUCTOR -> {
                        val req = query as TdApi.CreateNewBasicGroupChat
                        if (req.userIds.isEmpty()) {
                            callback?.invoke(AppResult.Error(IllegalArgumentException("USERS_TOO_FEW"), "USERS_TOO_FEW"))
                        } else {
                            val created = TdApi.CreatedBasicGroupChat(50505L, TdApi.FailedToAddMembers(emptyArray()))
                            @Suppress("UNCHECKED_CAST")
                            callback?.invoke(AppResult.Success(created as T))
                        }
                    }
                    TdApi.GetBasicGroup.CONSTRUCTOR -> {
                        val req = query as TdApi.GetBasicGroup
                        val basicGroup = TdApi.BasicGroup().apply {
                            id = req.basicGroupId
                            memberCount = 2
                            isActive = true
                            upgradedToSupergroupId = 0L
                        }
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(basicGroup as T))
                    }

                    TdApi.CreateSupergroupChat.CONSTRUCTOR -> {
                        val req = query as TdApi.CreateSupergroupChat
                        val migratedChat = TdApi.Chat().apply {
                            id = 70707L
                            title = "TeleVault Group (Migrated)"
                            type = TdApi.ChatTypeSupergroup(req.supergroupId, false)
                        }
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(migratedChat as T))
                    }
                    TdApi.SetChatMemberStatus.CONSTRUCTOR -> {
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(TdApi.Ok() as T))
                    }
                    TdApi.GetForumTopics.CONSTRUCTOR -> {
                        val topicInfo = TdApi.ForumTopicInfo().apply {
                            forumTopicId = 42
                            name = "General Backups"
                        }
                        val topic = TdApi.ForumTopic().apply {
                            info = topicInfo
                        }
                        val result = TdApi.ForumTopics(1, arrayOf(topic), 0, 0L, 0)
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(result as T))
                    }
                    else -> {
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(TdApi.Ok() as T))
                    }
                }
            }
        }

        resolver = TdlibChannelResolver(mockClientManager)
    }

    @Test
    fun testGetSavedMessagesChatId() = runTest {
        val result = resolver.getSavedMessagesChatId()
        assertTrue(result is AppResult.Success)
        assertEquals(7777777L, (result as AppResult.Success).data)
    }

    @Test
    fun testGetUserChannelsFiltersSupergroups() = runTest {
        val result = resolver.getUserChannels()
        assertTrue(result is AppResult.Success)
        val channels = (result as AppResult.Success).data
        assertEquals(2, channels.size)
        assertEquals("TeleVault Cloud", channels[0].title)
        assertEquals(101L, channels[0].chatId)
        assertTrue(channels[0].isForum)
        assertEquals("Some Regular Group", channels[1].title)
        assertEquals(102L, channels[1].chatId)
    }

    @Test
    fun testGetOrCreateBackupSupergroupFindsExisting() = runTest {
        val result = resolver.getOrCreateBackupSupergroup("TeleVault Cloud")
        assertTrue(result is AppResult.Success)
        assertEquals(101L, (result as AppResult.Success).data)
    }

    @Test
    fun testGetOrCreateBackupChannelFindsExistingBroadcastChannel() = runTest {
        val result = resolver.getOrCreateBackupChannel("TeleVault Cloud (Channel)")
        assertTrue(result is AppResult.Success)
        // Since chat 101L is a supergroup (isChannel = false), it should create a new broadcast channel
        assertEquals(999999L, (result as AppResult.Success).data)
    }

    @Test
    fun testGetOrCreateBackupSupergroupCreatesNew() = runTest {
        val result = resolver.getOrCreateBackupSupergroup("Brand New Supergroup")
        assertTrue(result is AppResult.Success)
        assertEquals(999999L, (result as AppResult.Success).data)
    }

    @Test
    fun testResolveTopicThreadId() = runTest {
        val result = resolver.resolveTopicThreadId(101L, "General Backups")
        assertTrue(result is AppResult.Success)
        assertEquals(42L, (result as AppResult.Success).data)
    }

    @Test
    fun testCreateBasicGroupRequiresInvitedUserWhenNoBot() = runTest {
        val result = resolver.getOrCreateBackupBasicGroup("Brand New Group", null)
        assertTrue(result is AppResult.Error)
        assertTrue((result as AppResult.Error).message.contains("USERS_TOO_FEW"))
    }

    @Test
    fun testCreateBasicGroupSuccessWithInvitedBot() = runTest {
        val result = resolver.getOrCreateBackupBasicGroup("Brand New Group", 12345678L)
        assertTrue(result is AppResult.Success)
        assertEquals(50505L, (result as AppResult.Success).data)
    }

    @Test
    fun testCreateBasicGroupHandlesMigrationToSupergroup() = runTest {
        // Mock returning chat 50505L with basic group id 808L (which migrates to supergroup 777L)
        val customClientManager = object : TdLibClientManager() {
            override fun <T : TdApi.Object> send(query: TdApi.Function<T>, callback: ((AppResult<T>) -> Unit)?) {
                when (query.constructor) {
                    TdApi.LoadChats.CONSTRUCTOR -> callback?.invoke(AppResult.Success(TdApi.Ok() as T))
                    TdApi.GetChats.CONSTRUCTOR -> callback?.invoke(AppResult.Success(TdApi.Chats(0, longArrayOf()) as T))
                    TdApi.CreateNewBasicGroupChat.CONSTRUCTOR -> {
                        val created = TdApi.CreatedBasicGroupChat(50505L, TdApi.FailedToAddMembers(emptyArray()))
                        callback?.invoke(AppResult.Success(created as T))
                    }
                    TdApi.GetChat.CONSTRUCTOR -> {
                        val chat = TdApi.Chat().apply {
                            id = 50505L
                            title = "TeleVault Group"
                            type = TdApi.ChatTypeBasicGroup(808L)
                        }
                        callback?.invoke(AppResult.Success(chat as T))
                    }
                    TdApi.GetBasicGroup.CONSTRUCTOR -> {
                        val bg = TdApi.BasicGroup().apply {
                            id = 808L
                            upgradedToSupergroupId = 777L
                        }
                        callback?.invoke(AppResult.Success(bg as T))
                    }
                    TdApi.CreateSupergroupChat.CONSTRUCTOR -> {
                        val migratedChat = TdApi.Chat().apply {
                            id = 70707L
                            title = "TeleVault Group (Migrated)"
                            type = TdApi.ChatTypeSupergroup(777L, false)
                        }
                        callback?.invoke(AppResult.Success(migratedChat as T))
                    }
                    TdApi.SetChatMemberStatus.CONSTRUCTOR -> callback?.invoke(AppResult.Success(TdApi.Ok() as T))
                    TdApi.SendMessage.CONSTRUCTOR -> callback?.invoke(AppResult.Success(TdApi.Message() as T))
                    else -> callback?.invoke(AppResult.Success(TdApi.Ok() as T))
                }
            }
        }
        val customResolver = TdlibChannelResolver(customClientManager)
        val result = customResolver.getOrCreateBackupBasicGroup("Brand New Group", 12345678L)
        assertTrue(result is AppResult.Success)
        assertEquals(70707L, (result as AppResult.Success).data)
    }

    @Test
    fun testVerifyWriteAccessFailsWhenClientNotRunning() = runTest {
        val nonRunningManager = object : TdLibClientManager() {
            override val isRunning: Boolean get() = false
        }
        val testResolver = TdlibChannelResolver(nonRunningManager)
        val result = testResolver.verifyWriteAccess(101L)
        assertTrue(result is com.televault.core.telegram.tdlib.PreflightResult.Failure)
        assertEquals(
            com.televault.core.telegram.tdlib.PreflightFailureReason.CLIENT_NOT_INITIALIZED,
            (result as com.televault.core.telegram.tdlib.PreflightResult.Failure).reason
        )
    }

    @Test
    fun testVerifyWriteAccessFailsWhenNotAuthorized() = runTest {
        val unauthManager = object : TdLibClientManager() {
            override val isRunning: Boolean get() = true
            override fun <T : TdApi.Object> send(query: TdApi.Function<T>, callback: ((AppResult<T>) -> Unit)?) {
                if (query.constructor == TdApi.GetAuthorizationState.CONSTRUCTOR) {
                    val waitPhone = TdApi.AuthorizationStateWaitPhoneNumber()
                    @Suppress("UNCHECKED_CAST")
                    callback?.invoke(AppResult.Success(waitPhone as T))
                } else {
                    @Suppress("UNCHECKED_CAST")
                    callback?.invoke(AppResult.Success(TdApi.Ok() as T))
                }
            }
        }
        val testResolver = TdlibChannelResolver(unauthManager)
        val result = testResolver.verifyWriteAccess(101L)
        assertTrue(result is com.televault.core.telegram.tdlib.PreflightResult.Failure)
        assertEquals(
            com.televault.core.telegram.tdlib.PreflightFailureReason.CLIENT_NOT_AUTHORIZED,
            (result as com.televault.core.telegram.tdlib.PreflightResult.Failure).reason
        )
    }

    @Test
    fun testVerifyWriteAccessSuccessForSavedMessages() = runTest {
        val readyManager = object : TdLibClientManager() {
            override val isRunning: Boolean get() = true
            override fun <T : TdApi.Object> send(query: TdApi.Function<T>, callback: ((AppResult<T>) -> Unit)?) {
                when (query.constructor) {
                    TdApi.GetAuthorizationState.CONSTRUCTOR -> {
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(TdApi.AuthorizationStateReady() as T))
                    }
                    TdApi.GetChat.CONSTRUCTOR -> {
                        val chat = TdApi.Chat().apply {
                            id = 7777777L
                            title = "Saved Messages"
                            type = TdApi.ChatTypePrivate(7777777L)
                        }
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(chat as T))
                    }
                    else -> {
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(TdApi.Ok() as T))
                    }
                }
            }
        }
        val testResolver = TdlibChannelResolver(readyManager)
        val result = testResolver.verifyWriteAccess(7777777L)
        assertTrue(result is com.televault.core.telegram.tdlib.PreflightResult.Success)
    }

    @Test
    fun testVerifyWriteAccessFailsWhenBroadcastChannelNotAdmin() = runTest {
        val readyManager = object : TdLibClientManager() {
            override val isRunning: Boolean get() = true
            override fun <T : TdApi.Object> send(query: TdApi.Function<T>, callback: ((AppResult<T>) -> Unit)?) {
                when (query.constructor) {
                    TdApi.GetAuthorizationState.CONSTRUCTOR -> {
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(TdApi.AuthorizationStateReady() as T))
                    }
                    TdApi.GetChat.CONSTRUCTOR -> {
                        val chat = TdApi.Chat().apply {
                            id = 888888L
                            title = "Read Only Broadcast Channel"
                            type = TdApi.ChatTypeSupergroup(999L, true) // isChannel = true
                        }
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(chat as T))
                    }
                    TdApi.GetMe.CONSTRUCTOR -> {
                        val me = TdApi.User().apply { id = 12345L }
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(me as T))
                    }
                    TdApi.GetSupergroup.CONSTRUCTOR -> {
                        val sg = TdApi.Supergroup().apply {
                            id = 999L
                            status = TdApi.ChatMemberStatusMember()
                            isChannel = true
                        }
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(sg as T))
                    }
                    TdApi.GetChatMember.CONSTRUCTOR -> {
                        // Regular member (no post rights)
                        val member = TdApi.ChatMember().apply {
                            status = TdApi.ChatMemberStatusMember()
                        }
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(member as T))
                    }
                    else -> {
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(TdApi.Ok() as T))
                    }
                }
            }
        }
        val testResolver = TdlibChannelResolver(readyManager)
        val result = testResolver.verifyWriteAccess(888888L)
        assertTrue(result is com.televault.core.telegram.tdlib.PreflightResult.Failure)
        val failure = result as com.televault.core.telegram.tdlib.PreflightResult.Failure
        assertEquals(com.televault.core.telegram.tdlib.PreflightFailureReason.CHANNEL_NOT_ADMIN, failure.reason)
        assertTrue(failure.fixAction.contains("administrator"))
    }

    @Test
    fun testResolveChatByQuery() = runTest {
        val readyManager = object : TdLibClientManager() {
            override val isRunning: Boolean get() = true
            override fun <T : TdApi.Object> send(query: TdApi.Function<T>, callback: ((AppResult<T>) -> Unit)?) {
                when (query.constructor) {
                    TdApi.GetMe.CONSTRUCTOR -> {
                        val me = TdApi.User().apply { id = 5555L }
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(me as T))
                    }
                    TdApi.CreatePrivateChat.CONSTRUCTOR -> {
                        val chat = TdApi.Chat().apply {
                            id = 5555L
                            title = "Saved Messages"
                            type = TdApi.ChatTypePrivate(5555L)
                        }
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(chat as T))
                    }
                    TdApi.GetChat.CONSTRUCTOR -> {
                        val req = query as TdApi.GetChat
                        val chat = TdApi.Chat().apply {
                            id = req.chatId
                            title = "Direct ID Chat"
                            type = TdApi.ChatTypeSupergroup(111L, false)
                        }
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(chat as T))
                    }
                    TdApi.SearchPublicChat.CONSTRUCTOR -> {
                        val req = query as TdApi.SearchPublicChat
                        val chat = TdApi.Chat().apply {
                            id = 99999L
                            title = "Public @${req.username}"
                            type = TdApi.ChatTypeSupergroup(222L, true)
                        }
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(chat as T))
                    }
                    else -> {
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(TdApi.Ok() as T))
                    }
                }
            }
        }
        val testResolver = TdlibChannelResolver(readyManager)

        // 1. Saved messages query
        val savedRes = testResolver.resolveChatByQuery("Saved Messages")
        assertTrue(savedRes is AppResult.Success)
        assertEquals(5555L, (savedRes as AppResult.Success).data.chatId)

        // 2. Direct ID query
        val idRes = testResolver.resolveChatByQuery("100200300")
        assertTrue(idRes is AppResult.Success)
        assertEquals(100200300L, (idRes as AppResult.Success).data.chatId)

        // 3. Username query
        val usernameRes = testResolver.resolveChatByQuery("@my_backup_channel")
        assertTrue(usernameRes is AppResult.Success)
        assertEquals(99999L, (usernameRes as AppResult.Success).data.chatId)
    }

    @Test
    fun testReconcileChatHistoryMatchesMachineTags() = runTest {
        val readyManager = object : TdLibClientManager() {
            override val isRunning: Boolean get() = true
            override fun <T : TdApi.Object> send(query: TdApi.Function<T>, callback: ((AppResult<T>) -> Unit)?) {
                when (query.constructor) {
                    TdApi.GetChat.CONSTRUCTOR -> {
                        val chat = TdApi.Chat().apply {
                            id = 30303L
                            title = "Reconcile Target Channel"
                            type = TdApi.ChatTypeSupergroup(404L, true)
                            viewAsTopics = false
                        }
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(chat as T))
                    }
                    TdApi.GetChatHistory.CONSTRUCTOR -> {
                        val req = query as TdApi.GetChatHistory
                        if (req.fromMessageId == 0L) {
                            val msg1 = TdApi.Message().apply {
                                id = 1001L
                                content = TdApi.MessageDocument().apply {
                                    document = TdApi.Document().apply {
                                        fileName = "photo1.jpg"
                                        document = TdApi.File().apply {
                                            size = 1048576L
                                            remote = TdApi.RemoteFile().apply {
                                                uniqueId = "remote_unique_1"
                                            }
                                        }
                                    }
                                    caption = TdApi.FormattedText().apply {
                                        text = "Photo caption\n\ntv:v1:0123456789abcdef0123456789abcdef:1048576"
                                    }
                                }
                            }
                            val msg2 = TdApi.Message().apply {
                                id = 1002L
                                content = TdApi.MessageText().apply {
                                    text = TdApi.FormattedText().apply { text = "Just a text message" }
                                }
                            }
                            val messages = TdApi.Messages(2, arrayOf(msg1, msg2))
                            @Suppress("UNCHECKED_CAST")
                            callback?.invoke(AppResult.Success(messages as T))
                        } else {
                            val emptyMessages = TdApi.Messages(0, emptyArray())
                            @Suppress("UNCHECKED_CAST")
                            callback?.invoke(AppResult.Success(emptyMessages as T))
                        }
                    }
                    else -> {
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(TdApi.Ok() as T))
                    }
                }
            }
        }
        val mockMediaFileDao = object : com.televault.core.data.database.dao.MediaFileDao {
            override suspend fun insert(file: com.televault.core.data.database.entity.MediaFileEntity) = 0L
            override suspend fun upsert(file: com.televault.core.data.database.entity.MediaFileEntity) = 0L
            override suspend fun update(file: com.televault.core.data.database.entity.MediaFileEntity) {}
            override suspend fun findBySha256(sha256: String) = null
            override suspend fun getById(id: String) = null
            override suspend fun getByUri(uri: String) = null
            override fun getAllFlow() = kotlinx.coroutines.flow.flowOf(emptyList<com.televault.core.data.database.entity.MediaFileEntity>())
            override fun getUploadedFlow() = kotlinx.coroutines.flow.flowOf(emptyList<com.televault.core.data.database.entity.MediaFileEntity>())
            override fun getTotalCountFlow() = kotlinx.coroutines.flow.flowOf(0)
            override fun getUploadedCountFlow() = kotlinx.coroutines.flow.flowOf(0)
            override fun getUploadedBytesFlow() = kotlinx.coroutines.flow.flowOf(null)
            override suspend fun markUploaded(id: String, uploadedAt: Long, msgId: Long?, fileId: String?) {}
            override suspend fun findBySha256PrefixAndSize(prefix: String, sizeBytes: Long): com.televault.core.data.database.entity.MediaFileEntity? {
                return if (prefix.startsWith("0123456789abcdef") && sizeBytes == 1048576L) {
                    com.televault.core.data.database.entity.MediaFileEntity(
                        id = "media_1",
                        uri = "content://media/1",
                        relativePath = "DCIM/Camera/photo1.jpg",
                        fileName = "photo1.jpg",
                        fileSizeBytes = 1048576L,
                        mimeType = "image/jpeg",
                        sha256Hash = "0123456789abcdef0123456789abcdef0123456789abcdef0123456789abcdef",
                        dateTakenEpochMs = 1700000000000L,
                        dateAddedEpochMs = 1700000000000L,
                        width = 1920,
                        height = 1080
                    )
                } else null
            }
            override suspend fun findByFileNameAndSize(fileName: String, sizeBytes: Long) = null
        }
        val mockUploadDao = object : com.televault.core.data.database.dao.UploadDao {
            override suspend fun insertOrIgnore(upload: com.televault.core.data.database.entity.UploadEntity) = 0L
            override suspend fun upsert(upload: com.televault.core.data.database.entity.UploadEntity) = 0L
            override suspend fun update(upload: com.televault.core.data.database.entity.UploadEntity) {}
            override suspend fun findBySha256AndChatId(sha256: String, chatId: Long) = null
            override suspend fun getUploadedForChat(chatId: Long) = emptyList<com.televault.core.data.database.entity.UploadEntity>()
            override suspend fun getUploadedCountForChat(chatId: Long) = 0
            override fun getUploadedCountForChatFlow(chatId: Long) = kotlinx.coroutines.flow.flowOf(0)
            override suspend fun markUploading(sha256: String, chatId: Long) {}
            override suspend fun markUploaded(sha256: String, chatId: Long, messageId: Long, remoteFileUniqueId: String?, uploadedAt: Long) {}
            override suspend fun resetStaleUploading(chatId: Long) {}
            override suspend fun resetAllStaleUploading() {}
            override suspend fun getStaleUploading() = emptyList<com.televault.core.data.database.entity.UploadEntity>()
        }
        val testResolver = TdlibChannelResolver(
            clientManager = readyManager,
            botDao = object : com.televault.core.data.database.dao.BotDao {
                override suspend fun insertOrUpdate(bot: com.televault.core.data.database.entity.BotEntity) = 0L
                override suspend fun update(bot: com.televault.core.data.database.entity.BotEntity) {}
                override suspend fun getById(id: Long) = null
                override suspend fun getByToken(token: String) = null
                override suspend fun getAvailableBots() = emptyList<com.televault.core.data.database.entity.BotEntity>()
                override fun getAllFlow() = kotlinx.coroutines.flow.flowOf(emptyList<com.televault.core.data.database.entity.BotEntity>())
                override fun getActiveBotCountFlow() = kotlinx.coroutines.flow.flowOf(0)
                override suspend fun updateStatus(id: Long, status: com.televault.core.common.model.BotStatus, retryUntil: Long) {}
                override suspend fun incrementFailure(id: Long) {}
                override suspend fun resetFailure(id: Long) {}
                override suspend fun deleteById(id: Long) {}
            },
            ruleDao = object : com.televault.core.data.database.dao.RuleDao {
                override suspend fun insert(rule: com.televault.core.data.database.entity.RuleEntity) = 0L
                override suspend fun insertAll(rules: List<com.televault.core.data.database.entity.RuleEntity>) {}
                override suspend fun update(rule: com.televault.core.data.database.entity.RuleEntity) {}
                override suspend fun getActiveRulesOrdered() = emptyList<com.televault.core.data.database.entity.RuleEntity>()
                override fun getAllFlow() = kotlinx.coroutines.flow.flowOf(emptyList<com.televault.core.data.database.entity.RuleEntity>())
                override suspend fun getById(id: Long) = null
                override suspend fun getCount() = 0
                override suspend fun deleteById(id: Long) {}
            },
            topicCacheDao = object : com.televault.core.data.database.dao.TopicCacheDao {
                override suspend fun insertOrUpdate(topic: com.televault.core.data.database.entity.TopicCacheEntity) = 0L
                override suspend fun getTopic(topicName: String, supergroupId: String) = null
                override suspend fun getAllForSupergroup(supergroupId: String) = emptyList<com.televault.core.data.database.entity.TopicCacheEntity>()
                override suspend fun clearForSupergroup(supergroupId: String) {}
            },
            mediaFileDao = mockMediaFileDao,
            uploadDao = mockUploadDao,
            context = null
        )
        val recResult = testResolver.reconcileChatHistory(30303L)
        assertTrue(recResult is AppResult.Success)
        val data = (recResult as AppResult.Success).data
        assertEquals(2, data.scannedMessages)
        assertEquals(1, data.matchedFiles)
    }

    @Test
    fun testVerifyWriteAccessSuccessForSupergroupCreatorEvenIfDefaultPermissionsDisableDocuments() = runTest {
        val readyManager = object : TdLibClientManager() {
            override val isRunning: Boolean get() = true
            override fun <T : TdApi.Object> send(query: TdApi.Function<T>, callback: ((AppResult<T>) -> Unit)?) {
                when (query.constructor) {
                    TdApi.GetAuthorizationState.CONSTRUCTOR -> {
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(TdApi.AuthorizationStateReady() as T))
                    }
                    TdApi.GetChat.CONSTRUCTOR -> {
                        val chat = TdApi.Chat().apply {
                            id = 55555L
                            title = "Creator Group"
                            type = TdApi.ChatTypeSupergroup(123L, false)
                            permissions = TdApi.ChatPermissions().apply {
                                canSendDocuments = false
                                canSendBasicMessages = false
                            }
                        }
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(chat as T))
                    }
                    TdApi.GetSupergroup.CONSTRUCTOR -> {
                        val sg = TdApi.Supergroup().apply {
                            id = 123L
                            status = TdApi.ChatMemberStatusCreator("", false, true)
                        }
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(sg as T))
                    }
                    TdApi.GetMe.CONSTRUCTOR -> {
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(TdApi.User().apply { id = 999L } as T))
                    }
                    else -> {
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(TdApi.Ok() as T))
                    }
                }
            }
        }
        val resolver = TdlibChannelResolver(readyManager)
        val result = resolver.verifyWriteAccess(55555L)
        assertTrue("Creator must have write access even if default permissions disable documents", result is com.televault.core.telegram.tdlib.PreflightResult.Success)
    }

    @Test
    fun testVerifyWriteAccessFailsWhenRegularMemberHasAllSendingDisabled() = runTest {
        val readyManager = object : TdLibClientManager() {
            override val isRunning: Boolean get() = true
            override fun <T : TdApi.Object> send(query: TdApi.Function<T>, callback: ((AppResult<T>) -> Unit)?) {
                when (query.constructor) {
                    TdApi.GetAuthorizationState.CONSTRUCTOR -> {
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(TdApi.AuthorizationStateReady() as T))
                    }
                    TdApi.GetChat.CONSTRUCTOR -> {
                        val chat = TdApi.Chat().apply {
                            id = 66666L
                            title = "Restricted Group"
                            type = TdApi.ChatTypeSupergroup(456L, false)
                            permissions = TdApi.ChatPermissions().apply {
                                canSendDocuments = false
                                canSendBasicMessages = false
                                canSendPhotos = false
                                canSendVideos = false
                            }
                        }
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(chat as T))
                    }
                    TdApi.GetSupergroup.CONSTRUCTOR -> {
                        val sg = TdApi.Supergroup().apply {
                            id = 456L
                            status = TdApi.ChatMemberStatusMember()
                        }
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(sg as T))
                    }
                    TdApi.GetMe.CONSTRUCTOR -> {
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(TdApi.User().apply { id = 999L } as T))
                    }
                    else -> {
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(TdApi.Ok() as T))
                    }
                }
            }
        }
        val resolver = TdlibChannelResolver(readyManager)
        val result = resolver.verifyWriteAccess(66666L)
        assertTrue(result is com.televault.core.telegram.tdlib.PreflightResult.Failure)
        assertEquals(com.televault.core.telegram.tdlib.PreflightFailureReason.NO_SEND_MEDIA_PERMISSION, (result as com.televault.core.telegram.tdlib.PreflightResult.Failure).reason)
    }

    @Test
    fun testResolveTopicThreadIdFuzzyMatchWithEmojis() = runTest {
        val readyManager = object : TdLibClientManager() {
            override val isRunning: Boolean get() = true
            override fun <T : TdApi.Object> send(query: TdApi.Function<T>, callback: ((AppResult<T>) -> Unit)?) {
                when (query.constructor) {
                    TdApi.GetForumTopics.CONSTRUCTOR -> {
                        val topics = arrayOf(
                            TdApi.ForumTopic().apply {
                                info = TdApi.ForumTopicInfo().apply {
                                    forumTopicId = 1001
                                    name = "📷 Camera"
                                }
                            },
                            TdApi.ForumTopic().apply {
                                info = TdApi.ForumTopicInfo().apply {
                                    forumTopicId = 1002
                                    name = "Screenshots · Tech"
                                }
                            }
                        )
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(TdApi.ForumTopics(2, topics, 0, 0, 0) as T))
                    }
                    else -> {
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(TdApi.Ok() as T))
                    }
                }
            }
        }
        val resolver = TdlibChannelResolver(readyManager)
        val resCamera = resolver.resolveTopicThreadId(111L, "Camera")
        assertTrue(resCamera is AppResult.Success)
        assertEquals(1001L, (resCamera as AppResult.Success).data)

        val resScreenshots = resolver.resolveTopicThreadId(111L, "Screenshots · Tech")
        assertTrue(resScreenshots is AppResult.Success)
        assertEquals(1002L, (resScreenshots as AppResult.Success).data)
    }
}

