package com.televault.core.media.scanner

import android.content.Context
import com.televault.core.data.database.dao.FolderDao
import com.televault.core.data.database.dao.MediaFileDao
import com.televault.core.data.database.dao.QueueDao
import com.televault.core.data.datastore.TeleVaultPreferencesDataSource
import io.mockk.mockk
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class MediaScannerTest {

    private val context: Context = mockk(relaxed = true)
    private val mediaFileDao: MediaFileDao = mockk(relaxed = true)
    private val folderDao: FolderDao = mockk(relaxed = true)
    private val queueDao: QueueDao = mockk(relaxed = true)
    private val preferencesDataSource: TeleVaultPreferencesDataSource = mockk(relaxed = true)

    private lateinit var scanner: MediaScanner

    @Before
    fun setUp() {
        scanner = MediaScanner(
            context = context,
            mediaFileDao = mediaFileDao,
            folderDao = folderDao,
            queueDao = queueDao,
            preferencesDataSource = preferencesDataSource
        )
    }

    @Test
    fun testIsPathExcluded_emptyExcludedSet_returnsFalse() {
        assertFalse(scanner.isPathExcluded("DCIM/Camera/", "IMG_001.jpg", emptySet()))
        assertFalse(scanner.isPathExcluded("Pictures/Screenshots/", "Screenshot_1.png", emptySet()))
    }

    @Test
    fun testIsPathExcluded_matchesFolderSegment_returnsTrue() {
        val excluded = setOf("Screenshots", "WhatsApp")

        assertTrue(scanner.isPathExcluded("Pictures/Screenshots/", "Screenshot_1.png", excluded))
        assertTrue(scanner.isPathExcluded("Android/media/com.whatsapp/WhatsApp Images/", "photo.jpg", excluded))
        assertTrue(scanner.isPathExcluded("screenshots", "pic.jpg", excluded))
    }

    @Test
    fun testIsPathExcluded_caseInsensitiveMatch() {
        val excluded = setOf("downloads")

        assertTrue(scanner.isPathExcluded("Download/", "file.jpg", excluded))
        assertTrue(scanner.isPathExcluded("DOWNLOADS/sub/", "file.jpg", excluded))
    }

    @Test
    fun testIsPathExcluded_nonMatchingPath_returnsFalse() {
        val excluded = setOf("Screenshots", "WhatsApp")

        assertFalse(scanner.isPathExcluded("DCIM/Camera/", "IMG_20261121.jpg", excluded))
        assertFalse(scanner.isPathExcluded("Pictures/Family/", "vacation.png", excluded))
    }
}
