package com.televault.core.telegram

import com.televault.core.common.model.AppResult
import com.televault.core.media.preview.ThumbnailGenerator
import com.televault.core.telegram.tdlib.TdLibClientManager
import com.televault.core.telegram.tdlib.TdlibUploadEngine
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.drinkless.tdlib.TdApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class TdlibUploadEngineThumbnailTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var mockUpdatesFlow: MutableSharedFlow<TdApi.Object>
    private lateinit var mockClientManager: TdLibClientManager
    private var lastSendMessage: TdApi.SendMessage? = null

    @Before
    fun setUp() {
        mockUpdatesFlow = MutableSharedFlow(extraBufferCapacity = 64)
        lastSendMessage = null

        mockClientManager = object : TdLibClientManager() {
            override val updates = mockUpdatesFlow.asSharedFlow()

            override fun <T : TdApi.Object> send(query: TdApi.Function<T>, callback: ((AppResult<T>) -> Unit)?) {
                when (query.constructor) {
                    TdApi.ParseTextEntities.CONSTRUCTOR -> {
                        val req = query as TdApi.ParseTextEntities
                        val formatted = TdApi.FormattedText().apply {
                            text = req.text
                            entities = emptyArray()
                        }
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(formatted as T))
                    }
                    TdApi.SendMessage.CONSTRUCTOR -> {
                        lastSendMessage = query as TdApi.SendMessage
                        val file = TdApi.File().apply {
                            id = 789
                            size = 2048L
                            expectedSize = 2048L
                            remote = TdApi.RemoteFile("remote_temp", "unique_temp", true, false, 0L)
                        }
                        val doc = TdApi.Document().apply {
                            document = file
                        }
                        val msg = TdApi.Message().apply {
                            id = 3001L
                            chatId = 12345L
                            content = TdApi.MessageDocument(doc, null)
                            sendingState = TdApi.MessageSendingStatePending(1)
                        }
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(msg as T))
                    }
                    else -> {
                        @Suppress("UNCHECKED_CAST")
                        callback?.invoke(AppResult.Success(TdApi.Ok() as T))
                    }
                }
            }
        }
    }

    @Test
    fun testThumbnailAttachedAndCleanedUpOnSuccess() = runTest {
        val imageFile = tempFolder.newFile("sample_photo.jpg").apply {
            writeBytes(ByteArray(2048) { 1 })
        }
        val createdThumbFile = tempFolder.newFile("temp_thumb.jpg").apply {
            writeText("fake thumb content")
        }
        assertTrue("Precondition: thumb file exists", createdThumbFile.exists())

        val mockGenerator = object : ThumbnailGenerator() {
            override fun generateThumbnail(sourceFile: File, mimeType: String, cacheDir: File): ThumbnailResult? {
                return ThumbnailResult(createdThumbFile, 320, 180)
            }
        }

        val uploadEngine = TdlibUploadEngine(
            clientManager = mockClientManager,
            context = null,
            thumbnailGenerator = mockGenerator
        )

        val uploadJob = launch {
            val result = uploadEngine.uploadDocument(
                chatId = 12345L,
                filePath = imageFile.absolutePath,
                fileName = "sample_photo.jpg",
                mimeType = "image/jpeg"
            )
            assertTrue(result is AppResult.Success)
        }

        testScheduler.runCurrent()

        // Verify SendMessage has InputThumbnail attached
        assertNotNull(lastSendMessage)
        val docContent = lastSendMessage?.inputMessageContent as? TdApi.InputMessageDocument
        assertNotNull(docContent)
        val inputThumbnail = docContent?.thumbnail
        assertNotNull("Thumbnail should be attached to InputMessageDocument", inputThumbnail)
        assertEquals(320, inputThumbnail?.width)
        assertEquals(180, inputThumbnail?.height)
        val localFile = inputThumbnail?.thumbnail as? TdApi.InputFileLocal
        assertNotNull(localFile)
        assertEquals(createdThumbFile.absolutePath, localFile?.path)

        // Complete upload
        val finalFile = TdApi.File().apply {
            id = 789
            size = 2048L
            remote = TdApi.RemoteFile("remote_photo_id", "unique_photo_id", false, true, 2048L)
        }
        val finalMsg = TdApi.Message().apply {
            id = 4001L
            chatId = 12345L
            content = TdApi.MessageDocument(TdApi.Document().apply { document = finalFile }, null)
            sendingState = null
        }
        mockUpdatesFlow.emit(TdApi.UpdateMessageSendSucceeded(finalMsg, 3001L))
        testScheduler.runCurrent()

        uploadJob.join()

        // Verify temporary thumbnail file was cleaned up in finally block
        assertFalse("Temporary thumbnail should be deleted after upload", createdThumbFile.exists())
    }

    @Test
    fun testThumbnailCleanedUpOnUploadFailure() = runTest {
        val videoFile = tempFolder.newFile("sample_video.mp4").apply {
            writeBytes(ByteArray(2048) { 2 })
        }
        val createdThumbFile = tempFolder.newFile("temp_video_thumb.jpg").apply {
            writeText("video thumb content")
        }

        val mockGenerator = object : ThumbnailGenerator() {
            override fun generateThumbnail(sourceFile: File, mimeType: String, cacheDir: File): ThumbnailResult? {
                return ThumbnailResult(createdThumbFile, 320, 240)
            }
        }

        val uploadEngine = TdlibUploadEngine(
            clientManager = mockClientManager,
            context = null,
            thumbnailGenerator = mockGenerator
        )

        val uploadJob = launch {
            val result = uploadEngine.uploadDocument(
                chatId = 12345L,
                filePath = videoFile.absolutePath,
                fileName = "sample_video.mp4",
                mimeType = "video/mp4"
            )
            assertTrue(result is AppResult.Error)
        }

        testScheduler.runCurrent()

        // Emit failure
        val failedMsg = TdApi.Message().apply {
            id = 3001L
            chatId = 12345L
        }
        val error = TdApi.Error(500, "NETWORK_ERROR")
        mockUpdatesFlow.emit(TdApi.UpdateMessageSendFailed(failedMsg, 3001L, error))
        testScheduler.runCurrent()

        uploadJob.join()

        // Verify thumbnail cleanup still happened
        assertFalse("Thumbnail file should be deleted even on upload failure", createdThumbFile.exists())
    }

    @Test
    fun testNonMediaUploadDoesNotAttachThumbnail() = runTest {
        val zipFile = tempFolder.newFile("archive.zip").apply {
            writeBytes(ByteArray(1024) { 3 })
        }

        val mockGenerator = object : ThumbnailGenerator() {
            override fun generateThumbnail(sourceFile: File, mimeType: String, cacheDir: File): ThumbnailResult? {
                return null // Non-media
            }
        }

        val uploadEngine = TdlibUploadEngine(
            clientManager = mockClientManager,
            context = null,
            thumbnailGenerator = mockGenerator
        )

        val uploadJob = launch {
            uploadEngine.uploadDocument(
                chatId = 12345L,
                filePath = zipFile.absolutePath,
                fileName = "archive.zip",
                mimeType = "application/zip"
            )
        }

        testScheduler.runCurrent()

        assertNotNull(lastSendMessage)
        val docContent = lastSendMessage?.inputMessageContent as? TdApi.InputMessageDocument
        assertNotNull(docContent)
        assertNull("InputThumbnail should be null for non-media files", docContent?.thumbnail)

        // Clean up coroutine
        val finalFile = TdApi.File().apply {
            id = 789
            size = 1024L
            remote = TdApi.RemoteFile("remote_zip_id", "unique_zip_id", false, true, 1024L)
        }
        val finalMsg = TdApi.Message().apply {
            id = 4002L
            chatId = 12345L
            content = TdApi.MessageDocument(TdApi.Document().apply { document = finalFile }, null)
            sendingState = null
        }
        mockUpdatesFlow.emit(TdApi.UpdateMessageSendSucceeded(finalMsg, 3001L))
        testScheduler.runCurrent()
        uploadJob.join()
    }

    @Test
    fun testThumbnailGeneratorExceptionFallsBackToNullThumbnail() = runTest {
        val photoFile = tempFolder.newFile("error_photo.jpg").apply {
            writeBytes(ByteArray(1024) { 4 })
        }

        val failingGenerator = object : ThumbnailGenerator() {
            override fun generateThumbnail(sourceFile: File, mimeType: String, cacheDir: File): ThumbnailResult? {
                throw RuntimeException("Out of memory during preview")
            }
        }

        val uploadEngine = TdlibUploadEngine(
            clientManager = mockClientManager,
            context = null,
            thumbnailGenerator = failingGenerator
        )

        val uploadJob = launch {
            val result = uploadEngine.uploadDocument(
                chatId = 12345L,
                filePath = photoFile.absolutePath,
                fileName = "error_photo.jpg",
                mimeType = "image/jpeg"
            )
            assertTrue(result is AppResult.Success)
        }

        testScheduler.runCurrent()

        assertNotNull(lastSendMessage)
        val docContent = lastSendMessage?.inputMessageContent as? TdApi.InputMessageDocument
        assertNotNull(docContent)
        assertNull("Thumbnail should gracefully fallback to null when generation throws", docContent?.thumbnail)

        // Complete upload
        val finalFile = TdApi.File().apply {
            id = 789
            size = 1024L
            remote = TdApi.RemoteFile("remote_photo_id", "unique_photo_id", false, true, 1024L)
        }
        val finalMsg = TdApi.Message().apply {
            id = 4003L
            chatId = 12345L
            content = TdApi.MessageDocument(TdApi.Document().apply { document = finalFile }, null)
            sendingState = null
        }
        mockUpdatesFlow.emit(TdApi.UpdateMessageSendSucceeded(finalMsg, 3001L))
        testScheduler.runCurrent()
        uploadJob.join()
    }
}
