package com.televault.core.telegram

import com.televault.core.common.model.AppResult
import com.televault.core.telegram.client.TelegramApiClient
import com.televault.core.telegram.client.TelegramRateLimitException
import kotlinx.coroutines.runBlocking
import okhttp3.OkHttpClient
import okhttp3.mockwebserver.MockResponse
import okhttp3.mockwebserver.MockWebServer
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream

class TelegramApiClientTest {

    private lateinit var mockWebServer: MockWebServer
    private lateinit var apiClient: TelegramApiClient

    @Before
    fun setUp() {
        mockWebServer = MockWebServer()
        mockWebServer.start()

        apiClient = TelegramApiClient(OkHttpClient())
        apiClient.setCustomBaseUrl(mockWebServer.url("/").toString().removeSuffix("/"))
    }

    @After
    fun tearDown() {
        mockWebServer.shutdown()
    }

    @Test
    fun testGetMeSuccess() = runBlocking {
        val jsonResponse = """
            {
                "ok": true,
                "result": {
                    "id": 123456789,
                    "is_bot": true,
                    "first_name": "TeleVault Bot",
                    "username": "televault_bot"
                }
            }
        """.trimIndent()

        mockWebServer.enqueue(MockResponse().setResponseCode(200).setBody(jsonResponse))

        val result = apiClient.getMe("123456:ABC-DEF")

        assertTrue(result is AppResult.Success)
        val user = (result as AppResult.Success).data
        assertEquals(123456789L, user.id)
        assertEquals("televault_bot", user.username)
        assertEquals("TeleVault Bot", user.firstName)
    }

    @Test
    fun testCreateForumTopicSuccess() = runBlocking {
        val jsonResponse = """
            {
                "ok": true,
                "result": {
                    "message_thread_id": 42,
                    "name": "Screenshots · Tech"
                }
            }
        """.trimIndent()

        mockWebServer.enqueue(MockResponse().setResponseCode(200).setBody(jsonResponse))

        val result = apiClient.createForumTopic("123456:ABC-DEF", "-1001234567890", "Screenshots · Tech")

        assertTrue(result is AppResult.Success)
        val topic = (result as AppResult.Success).data
        assertEquals(42L, topic.messageThreadId)
        assertEquals("Screenshots · Tech", topic.name)
    }

    @Test
    fun testSendDocumentStreamingUpload() = runBlocking {
        val jsonResponse = """
            {
                "ok": true,
                "result": {
                    "message_id": 999,
                    "date": 1728691200,
                    "document": {
                        "file_id": "file_xyz_123",
                        "file_unique_id": "uniq_xyz",
                        "file_name": "test_photo.jpg",
                        "file_size": 1024
                    }
                }
            }
        """.trimIndent()

        mockWebServer.enqueue(MockResponse().setResponseCode(200).setBody(jsonResponse))

        val fileData = "Binary dummy content for upload".toByteArray()
        var progressReported = 0L

        val result = apiClient.sendDocument(
            botToken = "123456:ABC-DEF",
            chatId = "-1001234567890",
            messageThreadId = 42L,
            inputStreamProvider = { ByteArrayInputStream(fileData) },
            contentLength = fileData.size.toLong(),
            fileName = "test_photo.jpg",
            mimeType = "image/jpeg",
            caption = "<b>File uploaded</b>",
            onProgress = { uploaded, _ -> progressReported = uploaded }
        )

        assertTrue(result is AppResult.Success)
        val message = (result as AppResult.Success).data
        assertEquals(999L, message.messageId)
        assertEquals("file_xyz_123", message.document?.fileId)
        assertEquals(fileData.size.toLong(), progressReported)

        val recordedRequest = mockWebServer.takeRequest()
        assertEquals("POST", recordedRequest.method)
        assertTrue(recordedRequest.path!!.contains("/bot123456:ABC-DEF/sendDocument"))
        assertTrue(recordedRequest.headers["Content-Type"]!!.contains("multipart/form-data"))
    }

    @Test
    fun testRateLimit429Handling() = runBlocking {
        val errorJson = """
            {
                "ok": false,
                "error_code": 429,
                "description": "Too Many Requests: retry after 8",
                "parameters": {
                    "retry_after": 8
                }
            }
        """.trimIndent()

        mockWebServer.enqueue(MockResponse().setResponseCode(429).setBody(errorJson))

        val result = apiClient.getMe("123456:ABC-DEF")

        assertTrue(result is AppResult.Error)
        val error = result as AppResult.Error
        assertTrue(error.exception is TelegramRateLimitException)
        assertEquals(8, (error.exception as TelegramRateLimitException).retryAfterSeconds)
    }

    @Test
    fun testTokenSanitization() {
        assertEquals("123456:ABC-DEF", TelegramApiClient.sanitizeToken("123456:ABC-DEF"))
        assertEquals("123456:ABC-DEF", TelegramApiClient.sanitizeToken("bot123456:ABC-DEF"))
        assertEquals("123456:ABC-DEF", TelegramApiClient.sanitizeToken("  bot123456:ABC-DEF \r\n"))
        assertEquals("123456:ABC-DEF", TelegramApiClient.sanitizeToken("\"123456:ABC-DEF\""))
        assertEquals("123456:ABC-DEF", TelegramApiClient.sanitizeToken("https://api.telegram.org/bot123456:ABC-DEF/getMe"))
        assertTrue(TelegramApiClient.isValidTokenFormat("123456:ABC-DEF-GHIJKL"))
        assertTrue(!TelegramApiClient.isValidTokenFormat("invalid_token"))
    }

    @Test
    fun testUnauthorized401Handling() = runBlocking {
        val errorJson = """
            {
                "ok": false,
                "error_code": 401,
                "description": "Unauthorized"
            }
        """.trimIndent()

        mockWebServer.enqueue(MockResponse().setResponseCode(401).setBody(errorJson))

        val result = apiClient.getMe("123456:ABC-DEF")

        assertTrue(result is AppResult.Error)
        val error = result as AppResult.Error
        assertTrue(error.message.contains("401") || error.message.contains("Unauthorized"))
    }

    @Test
    fun testSendMessageSuccess() = runBlocking {
        val jsonResponse = """
            {
                "ok": true,
                "result": {
                    "message_id": 555,
                    "date": 1728691200,
                    "text": "TeleVault Connected!"
                }
            }
        """.trimIndent()

        mockWebServer.enqueue(MockResponse().setResponseCode(200).setBody(jsonResponse))

        val result = apiClient.sendMessage("123456:ABC-DEF", "-1001234567890", "TeleVault Connected!")

        assertTrue(result is AppResult.Success)
        val msg = (result as AppResult.Success).data
        assertEquals(555L, msg.messageId)

        val recordedRequest = mockWebServer.takeRequest()
        assertEquals("POST", recordedRequest.method)
        assertTrue(recordedRequest.path!!.contains("/sendMessage"))
    }

    @Test
    fun testSendPhotoSuccess() = runBlocking {
        val jsonResponse = """
            {
                "ok": true,
                "result": {
                    "message_id": 888,
                    "date": 1728691200,
                    "photo": [
                        {
                            "file_id": "photo_small",
                            "file_unique_id": "u1",
                            "width": 320,
                            "height": 240,
                            "file_size": 1024
                        },
                        {
                            "file_id": "photo_large",
                            "file_unique_id": "u2",
                            "width": 1280,
                            "height": 960,
                            "file_size": 20485
                        }
                    ]
                }
            }
        """.trimIndent()

        mockWebServer.enqueue(MockResponse().setResponseCode(200).setBody(jsonResponse))

        val photoData = "Dummy JPEG binary".toByteArray()
        val result = apiClient.sendPhoto(
            botToken = "123456:ABC-DEF",
            chatId = "-1001234567890",
            messageThreadId = 42L,
            inputStreamProvider = { ByteArrayInputStream(photoData) },
            contentLength = photoData.size.toLong(),
            fileName = "photo.jpg",
            caption = "<b>Preview Photo</b>",
            replyToMessageId = 123L
        )

        assertTrue(result is AppResult.Success)
        val msg = (result as AppResult.Success).data
        assertEquals(888L, msg.messageId)
        assertEquals(2, msg.photo?.size)
        assertEquals("photo_large", msg.photo?.last()?.fileId)

        val recordedRequest = mockWebServer.takeRequest()
        assertEquals("POST", recordedRequest.method)
        assertTrue(recordedRequest.path!!.contains("/sendPhoto"))
    }
}
