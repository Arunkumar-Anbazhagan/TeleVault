package com.televault.feature.backups.wizard

import com.televault.core.data.database.entity.MediaFileEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RestoreMergeLogicTest {

    private fun createDummyEntity(id: String, hash: String, path: String) = MediaFileEntity(
        id = id,
        uri = "content://media/$id",
        relativePath = path,
        fileName = "file_$id.jpg",
        fileSizeBytes = 1000L,
        mimeType = "image/jpeg",
        sha256Hash = hash,
        dateTakenEpochMs = 1000L,
        dateAddedEpochMs = 1000L,
        width = 100,
        height = 100,
        isUploaded = true
    )

    @Test
    fun testMergeStrategyFiltersOutExistingHashes() {
        val localFiles = listOf(
            createDummyEntity("local1", "hash_A", "DCIM/Camera/photo1.jpg"),
            createDummyEntity("local2", "hash_B", "DCIM/Camera/photo2.jpg")
        )

        val restoredFiles = listOf(
            createDummyEntity("restored1", "hash_A", "DCIM/Camera/photo1.jpg"), // Duplicate
            createDummyEntity("restored2", "hash_C", "Download/doc.pdf"),        // New
            createDummyEntity("restored3", "hash_D", "Pictures/wallpaper.png")   // New
        )

        val toInsert = RestoreMergeHelper.resolveFilesToInsert(
            restoredFiles = restoredFiles,
            existingLocalFiles = localFiles,
            strategy = RestoreStrategy.MERGE
        )

        assertEquals(2, toInsert.size)
        assertTrue(toInsert.any { it.sha256Hash == "hash_C" })
        assertTrue(toInsert.any { it.sha256Hash == "hash_D" })
        assertTrue(toInsert.none { it.sha256Hash == "hash_A" })
    }

    @Test
    fun testReplaceStrategyReturnsAllRestoredFiles() {
        val localFiles = listOf(
            createDummyEntity("local1", "hash_A", "DCIM/Camera/photo1.jpg")
        )

        val restoredFiles = listOf(
            createDummyEntity("restored1", "hash_A", "DCIM/Camera/photo1.jpg"),
            createDummyEntity("restored2", "hash_B", "Download/doc.pdf")
        )

        val toInsert = RestoreMergeHelper.resolveFilesToInsert(
            restoredFiles = restoredFiles,
            existingLocalFiles = localFiles,
            strategy = RestoreStrategy.REPLACE
        )

        assertEquals(2, toInsert.size)
        assertEquals(restoredFiles, toInsert)
    }

    @Test
    fun testMergeWithNoExistingFilesInsertsAll() {
        val restoredFiles = listOf(
            createDummyEntity("r1", "hash_1", "DCIM/1.jpg"),
            createDummyEntity("r2", "hash_2", "DCIM/2.jpg")
        )

        val toInsert = RestoreMergeHelper.resolveFilesToInsert(
            restoredFiles = restoredFiles,
            existingLocalFiles = emptyList(),
            strategy = RestoreStrategy.MERGE
        )

        assertEquals(2, toInsert.size)
    }
}
