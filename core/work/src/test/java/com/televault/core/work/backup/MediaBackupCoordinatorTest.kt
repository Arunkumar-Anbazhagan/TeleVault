package com.televault.core.work.backup

import android.content.Context
import com.televault.core.data.database.dao.MediaFileDao
import com.televault.core.data.database.dao.QueueDao
import com.televault.core.data.database.dao.RuleDao
import com.televault.core.data.database.entity.MediaFileEntity
import com.televault.core.data.datastore.TeleVaultPreferencesDataSource
import com.televault.core.data.datastore.UserPreferences
import com.televault.core.media.scanner.MediaScanner
import com.televault.core.telegram.tdlib.TdLibClientManager
import com.televault.core.work.engine.MultiBotUploadEngine
import io.mockk.coEvery
import io.mockk.coVerify
import io.mockk.every
import io.mockk.mockk
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test

class MediaBackupCoordinatorTest {

    private val context: Context = mockk(relaxed = true)
    private val mediaScanner: MediaScanner = mockk(relaxed = true)
    private val mediaFileDao: MediaFileDao = mockk(relaxed = true)
    private val ruleDao: RuleDao = mockk(relaxed = true)
    private val queueDao: QueueDao = mockk(relaxed = true)
    private val uploadEngine: MultiBotUploadEngine = mockk(relaxed = true)
    private val preferencesDataSource: TeleVaultPreferencesDataSource = mockk(relaxed = true)
    private val tdLibClientManager: TdLibClientManager = mockk(relaxed = true)

    private lateinit var coordinator: MediaBackupCoordinator

    @Before
    fun setUp() {
        coEvery { ruleDao.getActiveRulesOrdered() } returns emptyList()
        coEvery { queueDao.getPendingItems(any()) } returns emptyList()
        coEvery { queueDao.getPendingCount() } returns 0

        coordinator = MediaBackupCoordinator(
            context = context,
            mediaScanner = mediaScanner,
            mediaFileDao = mediaFileDao,
            ruleDao = ruleDao,
            queueDao = queueDao,
            uploadEngine = uploadEngine,
            preferencesDataSource = preferencesDataSource,
            tdLibClientManager = tdLibClientManager
        )
    }

    @Test
    fun testScan_autoUploadDisabled_analyzesAndDisplaysWithoutEnqueuing() = runTest {
        val sampleFile = MediaFileEntity(
            id = "file1",
            uri = "content://media/1",
            relativePath = "DCIM/Camera/",
            fileName = "IMG_001.jpg",
            fileSizeBytes = 5000L,
            mimeType = "image/jpeg",
            sha256Hash = "hash1",
            dateTakenEpochMs = null,
            dateAddedEpochMs = 0L,
            width = 100,
            height = 100
        )
        coEvery { mediaScanner.scanAll(any()) } returns listOf(sampleFile)
        every { preferencesDataSource.preferencesFlow } returns flowOf(
            UserPreferences(autoUploadNewMedia = false)
        )

        val result = coordinator.scanAndEnqueueNewMedia()
        assertEquals(1, result)

        // Verifies mediaFileDao was updated with topic classification for UI display
        coVerify { mediaFileDao.update(any()) }
        // Verifies queueDao was NOT inserted into because auto-upload is disabled
        coVerify(exactly = 0) { queueDao.insert(any()) }
        // Verifies upload engine was NOT started
        coVerify(exactly = 0) { uploadEngine.start() }
    }

    @Test
    fun testScan_autoUploadEnabled_enqueuesAndStartsUpload() = runTest {
        val sampleFile = MediaFileEntity(
            id = "file2",
            uri = "content://media/2",
            relativePath = "DCIM/Camera/",
            fileName = "IMG_002.jpg",
            fileSizeBytes = 5000L,
            mimeType = "image/jpeg",
            sha256Hash = "hash2",
            dateTakenEpochMs = null,
            dateAddedEpochMs = 0L,
            width = 100,
            height = 100
        )
        coEvery { mediaScanner.scanAll(any()) } returns listOf(sampleFile)
        every { preferencesDataSource.preferencesFlow } returns flowOf(
            UserPreferences(autoUploadNewMedia = true)
        )

        val result = coordinator.scanAndEnqueueNewMedia()
        assertEquals(1, result)

        coVerify { mediaFileDao.update(any()) }
        coVerify { queueDao.insert(match { it.mediaFileId == "file2" }) }
        coVerify { uploadEngine.start() }
    }

    @Test
    fun testScan_fileSizeLimitExceeded_skipsAutoUpload() = runTest {
        val largeFile = MediaFileEntity(
            id = "fileLarge",
            uri = "content://media/3",
            relativePath = "DCIM/Camera/",
            fileName = "video.mp4",
            fileSizeBytes = 100L * 1024 * 1024, // 100 MB
            mimeType = "video/mp4",
            sha256Hash = "hash3",
            dateTakenEpochMs = null,
            dateAddedEpochMs = 0L,
            width = 100,
            height = 100
        )
        coEvery { mediaScanner.scanAll(any()) } returns listOf(largeFile)
        every { preferencesDataSource.preferencesFlow } returns flowOf(
            UserPreferences(
                autoUploadNewMedia = true,
                maxUploadFileSizeMb = 50L // 50 MB limit
            )
        )

        val result = coordinator.scanAndEnqueueNewMedia()
        assertEquals(1, result)

        // Photo is still analyzed and displayed
        coVerify { mediaFileDao.update(any()) }
        // But NOT queued for upload because it exceeds 50 MB
        coVerify(exactly = 0) { queueDao.insert(any()) }
    }
}
