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
}

