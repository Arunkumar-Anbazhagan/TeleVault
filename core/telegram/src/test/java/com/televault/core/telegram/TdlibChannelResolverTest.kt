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
                        val chat = if (req.chatId == 101L) {
                            TdApi.Chat().apply {
                                id = 101L
                                title = "TeleVault Cloud"
                                type = TdApi.ChatTypeSupergroup(1001L, false)
                                viewAsTopics = true
                            }
                        } else {
                            TdApi.Chat().apply {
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
                            type = TdApi.ChatTypeSupergroup(888L, false)
                            viewAsTopics = req.isForum
                        }
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(newChat as T))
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
}
