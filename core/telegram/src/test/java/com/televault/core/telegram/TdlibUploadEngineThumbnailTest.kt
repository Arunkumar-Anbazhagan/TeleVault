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
                        val content: TdApi.MessageContent = when (lastSendMessage?.inputMessageContent) {
                            is TdApi.InputMessagePhoto -> {
                                val size = TdApi.PhotoSize("x", file, 800, 600, intArrayOf())
                                TdApi.MessagePhoto(TdApi.Photo(false, null, arrayOf(size)), null, false, false, false)
                            }
                            is TdApi.InputMessageVideo -> {
                                val vid = TdApi.Video(10, 1280, 720, "video.mp4", "video/mp4", false, true, null, null, file)
                                TdApi.MessageVideo(vid, emptyArray(), emptyArray(), null, 0, null, false, false, false)
                            }
                            else -> {
                                val doc = TdApi.Document().apply { document = file }
                                TdApi.MessageDocument(doc, null)
                            }
                        }
                        val msg = TdApi.Message().apply {
                            id = 3001L
                            chatId = 12345L
                            this.content = content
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

    private fun createUploadEngine(generator: ThumbnailGenerator = ThumbnailGenerator()): TdlibUploadEngine {
        return TdlibUploadEngine(
            clientManager = mockClientManager,
            context = null,
            thumbnailGenerator = generator,
            ioDispatcher = kotlinx.coroutines.Dispatchers.Unconfined
        )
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

        val uploadEngine = createUploadEngine(mockGenerator)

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

        val uploadEngine = createUploadEngine(mockGenerator)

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

        val uploadEngine = createUploadEngine(mockGenerator)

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

        val uploadEngine = createUploadEngine(failingGenerator)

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

    @Test
    fun testUploadAsPhotoConstructsInputMessagePhotoWithThumbnail() = runTest {
        val photoFile = tempFolder.newFile("photo_to_send.jpg").apply {
            writeBytes(ByteArray(1500) { 5 })
        }
        val thumbFile = tempFolder.newFile("photo_thumb.jpg").apply {
            writeText("photo thumb data")
        }

        val mockGenerator = object : ThumbnailGenerator() {
            override fun generateThumbnail(sourceFile: File, mimeType: String, cacheDir: File): ThumbnailResult? {
                return ThumbnailResult(thumbFile, 320, 240)
            }
        }

        val uploadEngine = createUploadEngine(mockGenerator)

        val uploadJob = launch {
            val result = uploadEngine.uploadDocument(
                chatId = 12345L,
                filePath = photoFile.absolutePath,
                fileName = "photo_to_send.jpg",
                mimeType = "image/jpeg",
                asPhoto = true,
                uploadPreviewsEnabled = true
            )
            assertTrue(result is AppResult.Success)
            val data = (result as AppResult.Success).data
            assertEquals("remote_photo_id", data.remoteFileId)
        }

        testScheduler.runCurrent()

        // Verify InputMessagePhoto was sent
        assertNotNull(lastSendMessage)
        val photoContent = lastSendMessage?.inputMessageContent as? TdApi.InputMessagePhoto
        assertNotNull("Should construct InputMessagePhoto when asPhoto=true", photoContent)
        val inputThumbnail = photoContent?.thumbnail
        assertNotNull("Thumbnail should be attached to InputMessagePhoto", inputThumbnail)
        assertEquals(320, inputThumbnail?.width)
        assertEquals(240, inputThumbnail?.height)

        // Complete upload
        val finalFile = TdApi.File().apply {
            id = 789
            size = 1500L
            remote = TdApi.RemoteFile("remote_photo_id", "unique_photo_id", false, true, 1500L)
        }
        val photoSize = TdApi.PhotoSize("x", finalFile, 800, 600, intArrayOf())
        val finalMsg = TdApi.Message().apply {
            id = 5001L
            chatId = 12345L
            content = TdApi.MessagePhoto(TdApi.Photo(false, null, arrayOf(photoSize)), null, false, false, false)
            sendingState = null
        }
        mockUpdatesFlow.emit(TdApi.UpdateMessageSendSucceeded(finalMsg, 3001L))
        testScheduler.runCurrent()
        uploadJob.join()

        assertFalse("Thumbnail should be cleaned up", thumbFile.exists())
    }

    @Test
    fun testUploadVideoDefaultsToDocumentFormatPreservingFidelity() = runTest {
        val videoFile = tempFolder.newFile("sample_fidelity_video.mp4").apply {
            writeBytes(ByteArray(2048) { 6 })
        }
        val thumbFile = tempFolder.newFile("video_doc_thumb.jpg").apply {
            writeText("video thumb data")
        }

        val mockGenerator = object : ThumbnailGenerator() {
            override fun generateThumbnail(sourceFile: File, mimeType: String, cacheDir: File): ThumbnailResult? {
                return ThumbnailResult(thumbFile, 320, 180)
            }
        }

        val uploadEngine = createUploadEngine(mockGenerator)

        val uploadJob = launch {
            val result = uploadEngine.uploadDocument(
                chatId = 12345L,
                filePath = videoFile.absolutePath,
                fileName = "sample_fidelity_video.mp4",
                mimeType = "video/mp4",
                asPhoto = false,
                asVideo = false,
                uploadPreviewsEnabled = true
            )
            assertTrue(result is AppResult.Success)
        }

        testScheduler.runCurrent()

        assertNotNull(lastSendMessage)
        val docContent = lastSendMessage?.inputMessageContent as? TdApi.InputMessageDocument
        assertNotNull("Should construct InputMessageDocument for video file when asVideo=false", docContent)
        val inputThumbnail = docContent?.thumbnail
        assertNotNull("Thumbnail should be attached to InputMessageDocument", inputThumbnail)

        val finalFile = TdApi.File().apply {
            id = 790
            size = 2048L
            remote = TdApi.RemoteFile("remote_doc_vid_id", "unique_doc_vid_id", false, true, 2048L)
        }
        val doc = TdApi.Document().apply {
            fileName = "sample_fidelity_video.mp4"
            mimeType = "video/mp4"
            document = finalFile
        }
        val finalMsg = TdApi.Message().apply {
            id = 5003L
            chatId = 12345L
            content = TdApi.MessageDocument(doc, null)
            sendingState = null
        }
        mockUpdatesFlow.emit(TdApi.UpdateMessageSendSucceeded(finalMsg, 3001L))
        testScheduler.runCurrent()
        uploadJob.join()
    }

    @Test
    fun testUploadVideoConstructsInputMessageVideoWithStreamingAndThumbnail() = runTest {
        val videoFile = tempFolder.newFile("sample_video.mp4").apply {
            writeBytes(ByteArray(2048) { 6 })
        }
        val thumbFile = tempFolder.newFile("video_thumb.jpg").apply {
            writeText("video thumb data")
        }

        val mockGenerator = object : ThumbnailGenerator() {
            override fun generateThumbnail(sourceFile: File, mimeType: String, cacheDir: File): ThumbnailResult? {
                return ThumbnailResult(thumbFile, 320, 180)
            }
        }

        val uploadEngine = createUploadEngine(mockGenerator)

        val uploadJob = launch {
            val result = uploadEngine.uploadDocument(
                chatId = 12345L,
                filePath = videoFile.absolutePath,
                fileName = "sample_video.mp4",
                mimeType = "video/mp4",
                asPhoto = false,
                asVideo = true,
                uploadPreviewsEnabled = true
            )
            assertTrue(result is AppResult.Success)
        }

        testScheduler.runCurrent()

        // Verify InputMessageVideo was sent
        assertNotNull(lastSendMessage)
        val videoContent = lastSendMessage?.inputMessageContent as? TdApi.InputMessageVideo
        assertNotNull("Should construct InputMessageVideo for video file with previews enabled", videoContent)
        assertTrue("supportsStreaming should be true for videos", videoContent?.supportsStreaming == true)
        val inputThumbnail = videoContent?.thumbnail
        assertNotNull("Thumbnail should be attached to InputMessageVideo", inputThumbnail)

        // Complete upload
        val finalFile = TdApi.File().apply {
            id = 789
            size = 2048L
            remote = TdApi.RemoteFile("remote_vid_id", "unique_vid_id", false, true, 2048L)
        }
        val vid = TdApi.Video(10, 1280, 720, "sample_video.mp4", "video/mp4", false, true, null, null, finalFile)
        val finalMsg = TdApi.Message().apply {
            id = 5002L
            chatId = 12345L
            content = TdApi.MessageVideo(vid, emptyArray(), emptyArray(), null, 0, null, false, false, false)
            sendingState = null
        }
        mockUpdatesFlow.emit(TdApi.UpdateMessageSendSucceeded(finalMsg, 3001L))
        testScheduler.runCurrent()
        uploadJob.join()

        assertFalse("Thumbnail should be cleaned up", thumbFile.exists())
    }

    @Test
    fun testUploadWithPreviewsDisabledDoesNotAttachThumbnail() = runTest {
        val imageFile = tempFolder.newFile("no_preview.jpg").apply {
            writeBytes(ByteArray(1024) { 7 })
        }
        val thumbFile = tempFolder.newFile("unused_thumb.jpg").apply {
            writeText("unused thumb")
        }

        val mockGenerator = object : ThumbnailGenerator() {
            override fun generateThumbnail(sourceFile: File, mimeType: String, cacheDir: File): ThumbnailResult? {
                return ThumbnailResult(thumbFile, 320, 240)
            }
        }

        val uploadEngine = createUploadEngine(mockGenerator)

        val uploadJob = launch {
            uploadEngine.uploadDocument(
                chatId = 12345L,
                filePath = imageFile.absolutePath,
                fileName = "no_preview.jpg",
                mimeType = "image/jpeg",
                asPhoto = false,
                uploadPreviewsEnabled = false
            )
        }

        testScheduler.runCurrent()

        assertNotNull(lastSendMessage)
        val docContent = lastSendMessage?.inputMessageContent as? TdApi.InputMessageDocument
        assertNotNull(docContent)
        assertNull("Thumbnail should be null when uploadPreviewsEnabled=false", docContent?.thumbnail)

        // Clean up
        val finalFile = TdApi.File().apply {
            id = 789
            size = 1024L
            remote = TdApi.RemoteFile("remote_id", "unique_id", false, true, 1024L)
        }
        val finalMsg = TdApi.Message().apply {
            id = 5003L
            chatId = 12345L
            content = TdApi.MessageDocument(TdApi.Document().apply { document = finalFile }, null)
            sendingState = null
        }
        mockUpdatesFlow.emit(TdApi.UpdateMessageSendSucceeded(finalMsg, 3001L))
        testScheduler.runCurrent()
        uploadJob.join()
    }
}
