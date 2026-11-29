package com.televault.core.telegram

import android.content.Context
import com.televault.core.common.model.AppResult
import com.televault.core.data.database.entity.BotEntity
import com.televault.core.data.datastore.TeleVaultPreferencesDataSource
import com.televault.core.data.datastore.UserPreferences
import com.televault.core.telegram.client.TelegramApiClient
import com.televault.core.telegram.gateway.ConnectionStatus
import com.televault.core.telegram.gateway.TelegramUploadGateway
import com.televault.core.telegram.gateway.UploadItem
import com.televault.core.telegram.model.TelegramMessage
import com.televault.core.telegram.model.TelegramUser
import com.televault.core.telegram.pool.BotPoolManager
import com.televault.core.telegram.tdlib.TdlibChannelResolver
import com.televault.core.telegram.tdlib.TdlibUploadEngine
import com.televault.core.telegram.tdlib.TdlibUploadResult
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.ByteArrayInputStream
import java.io.File
import java.lang.reflect.Proxy

class TelegramUploadGatewayTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private var dummyContext: Context? = null
    private lateinit var mockPrefsSource: TeleVaultPreferencesDataSource
    private lateinit var mockBotPool: BotPoolManager
    private lateinit var mockApiClient: TelegramApiClient
    private lateinit var mockTdlibUploadEngine: TdlibUploadEngine
    private lateinit var mockTdlibResolver: TdlibChannelResolver

    private var activeMode = "BOT_POOL"
    private var botApiCalled = false
    private var mtprotoCalled = false
    private var lastUploadedDiskFileName: String? = null

    @Before
    fun setUp() {
        botApiCalled = false
        mtprotoCalled = false
        lastUploadedDiskFileName = null
        activeMode = "BOT_POOL"

        mockPrefsSource = object : TeleVaultPreferencesDataSource() {
            override val preferencesFlow: kotlinx.coroutines.flow.Flow<UserPreferences>
                get() = kotlinx.coroutines.flow.flow {
                    emit(
                        UserPreferences(
                            supergroupChatId = "-1001234567890",
                            activeConnectionMode = activeMode,
                            mtprotoTargetChatId = 987654321L
                        )
                    )
                }
        }

        val testBot = BotEntity(
            id = 12345L,
            token = "123:ABC",
            username = "vault_bot",
            botName = "VaultBot",
            status = com.televault.core.common.model.BotStatus.ACTIVE
        )
        mockBotPool = object : BotPoolManager(
            botDao = Proxy.newProxyInstance(Context::class.java.classLoader, arrayOf(com.televault.core.data.database.dao.BotDao::class.java)) { _, _, _ -> null } as com.televault.core.data.database.dao.BotDao,
            apiClient = TelegramApiClient(okhttp3.OkHttpClient()),
            rateLimiter = com.televault.core.telegram.pool.BotRateLimiter()
        ) {
            override suspend fun getAvailableBot(): BotEntity? = testBot
        }

        mockApiClient = object : TelegramApiClient(
            okHttpClient = okhttp3.OkHttpClient()
        ) {
            override suspend fun sendDocument(
                botToken: String,
                chatId: String,
                messageThreadId: Long?,
                inputStreamProvider: () -> java.io.InputStream,
                contentLength: Long,
                fileName: String,
                mimeType: String,
                caption: String?,
                replyToMessageId: Long?,
                thumbnailBytes: ByteArray?,
                onProgress: ((Long, Long) -> Unit)?
            ): AppResult<TelegramMessage> {
                botApiCalled = true
                onProgress?.invoke(500L, 1000L)
                return AppResult.Success(
                    TelegramMessage(
                        messageId = 111L,
                        date = 1000,
                        document = com.televault.core.telegram.model.TelegramDocument(
                            fileId = "bot_file_id_123",
                            fileUniqueId = "bot_unique_123",
                            fileName = fileName,
                            fileSize = contentLength
                        )
                    )
                )
            }

            override suspend fun getMe(botToken: String): AppResult<TelegramUser> {
                return AppResult.Success(
                    TelegramUser(id = 123L, isBot = true, firstName = "VaultBot", username = "vault_bot")
                )
            }
        }

        mockTdlibUploadEngine = object : TdlibUploadEngine(
            clientManager = object : com.televault.core.telegram.tdlib.TdLibClientManager() {}
        ) {
            override suspend fun uploadDocument(
                chatId: Long,
                messageThreadId: Long?,
                filePath: String,
                fileName: String,
                mimeType: String,
                caption: String?,
                thumbnailPath: String?,
                asPhoto: Boolean,
                asVideo: Boolean,
                uploadPreviewsEnabled: Boolean,
                onProgress: ((Long, Long) -> Unit)?
            ): AppResult<TdlibUploadResult> {
                mtprotoCalled = true
                lastUploadedDiskFileName = java.io.File(filePath).name
                onProgress?.invoke(500L, 1000L)
                return AppResult.Success(
                    TdlibUploadResult(
                        messageId = 222L,
                        remoteFileId = "mtproto_remote_id_456",
                        remoteFileUniqueId = "mtproto_unique_456",
                        fileSize = 1000L
                    )
                )
            }

            override suspend fun uploadDocument(
                chatId: Long,
                messageThreadId: Long?,
                filePath: String,
                fileName: String,
                mimeType: String,
                caption: String?,
                thumbnailPath: String?,
                asPhoto: Boolean,
                uploadPreviewsEnabled: Boolean,
                onProgress: ((Long, Long) -> Unit)?
            ): AppResult<TdlibUploadResult> = uploadDocument(
                chatId = chatId,
                messageThreadId = messageThreadId,
                filePath = filePath,
                fileName = fileName,
                mimeType = mimeType,
                caption = caption,
                thumbnailPath = thumbnailPath,
                asPhoto = asPhoto,
                asVideo = false,
                uploadPreviewsEnabled = uploadPreviewsEnabled,
                onProgress = onProgress
            )
        }

        mockTdlibResolver = object : TdlibChannelResolver(
            clientManager = object : com.televault.core.telegram.tdlib.TdLibClientManager() {}
        ) {
            override suspend fun getSavedMessagesChatId(): AppResult<Long> {
                return AppResult.Success(987654321L)
            }
            override suspend fun verifyWriteAccess(chatId: Long, needCreateTopics: Boolean): com.televault.core.telegram.tdlib.PreflightResult {
                return com.televault.core.telegram.tdlib.PreflightResult.Success
            }
        }
    }

    @Test
    fun testBotPoolModeUploadsViaBotApi() = runTest {
        activeMode = "BOT_POOL"
        val gateway = TelegramUploadGateway(
            context = dummyContext,
            preferencesDataSource = mockPrefsSource,
            botPoolManager = mockBotPool,
            apiClient = mockApiClient,
            tdlibUploadEngine = mockTdlibUploadEngine,
            tdlibChannelResolver = mockTdlibResolver
        )

        var progressReported = false
        val item = UploadItem(
            id = "item1",
            fileName = "photo.jpg",
            mimeType = "image/jpeg",
            fileSizeBytes = 1000L,
            caption = "Test caption",
            inputStreamProvider = { ByteArrayInputStream(ByteArray(1000)) }
        )

        val result = gateway.uploadFile(item) { uploaded, total ->
            if (uploaded == 500L && total == 1000L) progressReported = true
        }

        assertTrue(result is AppResult.Success)
        val uploadRes = (result as AppResult.Success).data
        assertEquals(111L, uploadRes.messageId)
        assertEquals("bot_file_id_123", uploadRes.telegramFileId)
        assertTrue(botApiCalled)
        assertTrue(!mtprotoCalled)
        assertTrue(progressReported)
    }

    @Test
    fun testUserAccountModeUploadsViaMtproto() = runTest {
        activeMode = "USER_ACCOUNT"
        val gateway = TelegramUploadGateway(
            context = dummyContext,
            preferencesDataSource = mockPrefsSource,
            botPoolManager = mockBotPool,
            apiClient = mockApiClient,
            tdlibUploadEngine = mockTdlibUploadEngine,
            tdlibChannelResolver = mockTdlibResolver
        )

        var progressReported = false
        val dummyFile = tempFolder.newFile("large_backup.zip").apply {
            writeBytes(ByteArray(1000))
        }

        val item = UploadItem(
            id = "item2",
            fileName = "large_backup.zip",
            mimeType = "application/zip",
            fileSizeBytes = 1000L,
            caption = "Large backup",
            inputStreamProvider = { dummyFile.inputStream() },
            localFile = dummyFile
        )

        val result = gateway.uploadFile(item) { uploaded, total ->
            if (uploaded == 500L && total == 1000L) progressReported = true
        }

        assertTrue(result is AppResult.Success)
        val uploadRes = (result as AppResult.Success).data
        assertEquals(222L, uploadRes.messageId)
        assertEquals("mtproto_remote_id_456", uploadRes.telegramFileId)
        assertEquals("large_backup.zip", lastUploadedDiskFileName)
        assertTrue(mtprotoCalled)
        assertTrue(!botApiCalled)
        assertTrue(progressReported)
    }

    @Test
    fun testUserAccountModeUploadsStreamWithActualFileNameWithoutPrefix() = runTest {
        activeMode = "USER_ACCOUNT"
        val gateway = TelegramUploadGateway(
            context = dummyContext,
            preferencesDataSource = mockPrefsSource,
            botPoolManager = mockBotPool,
            apiClient = mockApiClient,
            tdlibUploadEngine = mockTdlibUploadEngine,
            tdlibChannelResolver = mockTdlibResolver
        )

        val item = UploadItem(
            id = "streamItem",
            fileName = "my_vacation_photo.jpg",
            mimeType = "image/jpeg",
            fileSizeBytes = 500L,
            caption = "Photo caption",
            inputStreamProvider = { java.io.ByteArrayInputStream(ByteArray(500)) },
            localFile = null // forces gateway to buffer stream to disk
        )

        val result = gateway.uploadFile(item)
        assertTrue(result is AppResult.Success)
        assertTrue(mtprotoCalled)
        assertEquals("my_vacation_photo.jpg", lastUploadedDiskFileName)
    }

    @Test
    fun testConnectionStatusForBotPoolAndMtproto() = runTest {
        activeMode = "BOT_POOL"
        val botGateway = TelegramUploadGateway(
            context = dummyContext,
            preferencesDataSource = mockPrefsSource,
            botPoolManager = mockBotPool,
            apiClient = mockApiClient,
            tdlibUploadEngine = mockTdlibUploadEngine,
            tdlibChannelResolver = mockTdlibResolver
        )
        val botStatus = botGateway.testConnection()
        assertTrue(botStatus is AppResult.Success)
        assertTrue((botStatus as AppResult.Success).data is ConnectionStatus.Connected)

        activeMode = "USER_ACCOUNT"
        val mtprotoGateway = TelegramUploadGateway(
            context = dummyContext,
            preferencesDataSource = mockPrefsSource,
            botPoolManager = mockBotPool,
            apiClient = mockApiClient,
            tdlibUploadEngine = mockTdlibUploadEngine,
            tdlibChannelResolver = mockTdlibResolver
        )
        val mtprotoStatus = mtprotoGateway.testConnection()
        assertTrue(mtprotoStatus is AppResult.Success)
        assertTrue((mtprotoStatus as AppResult.Success).data is ConnectionStatus.Connected)
    }
}
