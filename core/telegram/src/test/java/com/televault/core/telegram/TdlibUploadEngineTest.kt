package com.televault.core.telegram

import com.televault.core.common.model.AppResult
import com.televault.core.telegram.tdlib.TdLibClientManager
import com.televault.core.telegram.tdlib.TdlibUploadEngine
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runTest
import org.drinkless.tdlib.TdApi
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

class TdlibUploadEngineTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var mockUpdatesFlow: MutableSharedFlow<TdApi.Object>
    private lateinit var mockClientManager: TdLibClientManager
    private lateinit var uploadEngine: TdlibUploadEngine

    @Before
    fun setUp() {
        mockUpdatesFlow = MutableSharedFlow(extraBufferCapacity = 64)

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
                        val file = TdApi.File().apply {
                            id = 456
                            size = 1024L
                            expectedSize = 1024L
                            remote = TdApi.RemoteFile("remote_temp", "unique_temp", true, false, 0L)
                        }
                        val doc = TdApi.Document().apply {
                            document = file
                        }
                        val msg = TdApi.Message().apply {
                            id = 1001L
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

        uploadEngine = TdlibUploadEngine(
            clientManager = mockClientManager,
            ioDispatcher = kotlinx.coroutines.Dispatchers.Unconfined
        )
    }

    @Test
    fun testParseCaptionNullOrBlank() = runTest {
        assertNull(uploadEngine.parseCaption(null))
        assertNull(uploadEngine.parseCaption(""))
        assertNull(uploadEngine.parseCaption("   "))
    }

    @Test
    fun testParseCaptionValidHtml() = runTest {
        val result = uploadEngine.parseCaption("<b>Hello</b>")
        assertNotNull(result)
        assertEquals("<b>Hello</b>", result?.text)
    }

    @Test
    fun testUploadDocumentNonExistentFileReturnsError() = runTest {
        val result = uploadEngine.uploadDocument(
            chatId = 12345L,
            filePath = "/non/existent/path.mp4",
            fileName = "path.mp4",
            mimeType = "video/mp4"
        )
        assertTrue(result is AppResult.Error)
        assertTrue((result as AppResult.Error).message.contains("does not exist"))
    }

    @Test
    fun testUploadDocumentSuccessWithProgress() = runTest {
        val dummyFile = tempFolder.newFile("test_upload.dat").apply {
            writeBytes(ByteArray(1024) { 1 })
        }

        var progressReported = false

        val uploadJob = launch {
            val result = uploadEngine.uploadDocument(
                chatId = 12345L,
                filePath = dummyFile.absolutePath,
                fileName = "test_upload.dat",
                mimeType = "application/octet-stream",
                caption = "Sample caption",
                onProgress = { uploaded, total ->
                    if (uploaded == 512L && total == 1024L) {
                        progressReported = true
                    }
                }
            )

            assertTrue(result is AppResult.Success)
            val uploadResult = (result as AppResult.Success).data
            assertEquals(2002L, uploadResult.messageId)
            assertEquals("remote_file_final_id", uploadResult.remoteFileId)
            assertEquals("unique_final_id", uploadResult.remoteFileUniqueId)
        }

        testScheduler.runCurrent()

        // Simulate progress update
        val progressFile = TdApi.File().apply {
            id = 456
            size = 1024L
            expectedSize = 1024L
            remote = TdApi.RemoteFile("remote_temp", "unique_temp", true, false, 512L)
        }
        mockUpdatesFlow.emit(TdApi.UpdateFile(progressFile))
        testScheduler.runCurrent()

        // Simulate success completion update
        val finalFile = TdApi.File().apply {
            id = 456
            size = 1024L
            remote = TdApi.RemoteFile("remote_file_final_id", "unique_final_id", false, true, 1024L)
        }
        val finalDoc = TdApi.Document().apply {
            document = finalFile
        }
        val finalMsg = TdApi.Message().apply {
            id = 2002L
            chatId = 12345L
            content = TdApi.MessageDocument(finalDoc, null)
            sendingState = null
        }
        mockUpdatesFlow.emit(TdApi.UpdateMessageSendSucceeded(finalMsg, 1001L))
        testScheduler.runCurrent()

        uploadJob.join()
        assertTrue(progressReported)
    }

    @Test
    fun testUploadDocumentFailureEmitsError() = runTest {
        val dummyFile = tempFolder.newFile("fail_test.dat").apply {
            writeBytes(ByteArray(512))
        }

        val uploadJob = launch {
            val result = uploadEngine.uploadDocument(
                chatId = 12345L,
                filePath = dummyFile.absolutePath,
                fileName = "fail_test.dat",
                mimeType = "application/octet-stream"
            )

            assertTrue(result is AppResult.Error)
            assertTrue((result as AppResult.Error).message.contains("FLOOD_WAIT_30"))
        }

        testScheduler.runCurrent()

        val failedMsg = TdApi.Message().apply {
            id = 1001L
            chatId = 12345L
        }
        val error = TdApi.Error(429, "FLOOD_WAIT_30")
        mockUpdatesFlow.emit(TdApi.UpdateMessageSendFailed(failedMsg, 1001L, error))
        testScheduler.runCurrent()

        uploadJob.join()
    }
}
