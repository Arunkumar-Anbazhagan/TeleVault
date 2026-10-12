package com.televault.feature.backups.wizard

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test

class VfsDirectoryTreeTest {

    private lateinit var builder: VfsDirectoryTreeBuilder

    @Before
    fun setUp() {
        builder = VfsDirectoryTreeBuilder()
    }

    @Test
    fun testBuildTreeConstructsNestedDirectoriesAndComputesAggregates() {
        val files = listOf(
            RestoredFileItem(
                id = "1",
                relativePath = "DCIM/Camera/IMG_001.jpg",
                fileName = "IMG_001.jpg",
                fileSizeBytes = 2048L,
                mimeType = "image/jpeg",
                sha256Hash = "hash1"
            ),
            RestoredFileItem(
                id = "2",
                relativePath = "DCIM/Camera/IMG_002.jpg",
                fileName = "IMG_002.jpg",
                fileSizeBytes = 4096L,
                mimeType = "image/jpeg",
                sha256Hash = "hash2"
            ),
            RestoredFileItem(
                id = "3",
                relativePath = "DCIM/Screenshots/Screenshot_01.png",
                fileName = "Screenshot_01.png",
                fileSizeBytes = 1024L,
                mimeType = "image/png",
                sha256Hash = "hash3"
            ),
            RestoredFileItem(
                id = "4",
                relativePath = "Download/archive.zip",
                fileName = "archive.zip",
                fileSizeBytes = 8192L,
                mimeType = "application/zip",
                sha256Hash = "hash4"
            ),
            RestoredFileItem(
                id = "5",
                relativePath = "root_file.txt",
                fileName = "root_file.txt",
                fileSizeBytes = 512L,
                mimeType = "text/plain",
                sha256Hash = "hash5"
            )
        )

        val root = builder.buildTree(files)

        // Root checks
        assertEquals("Root", root.name)
        assertEquals(5, root.totalFileCount)
        assertEquals(2048L + 4096L + 1024L + 8192L + 512L, root.totalSizeBytes)
        assertEquals(1, root.files.size) // root_file.txt
        assertEquals("root_file.txt", root.files[0].fileName)

        // DCIM subdirectory
        val dcimNode = root.subdirectories["DCIM"]
        assertNotNull("DCIM directory must exist", dcimNode)
        assertEquals("DCIM", dcimNode?.name)
        assertEquals(3, dcimNode?.totalFileCount)
        assertEquals(2048L + 4096L + 1024L, dcimNode?.totalSizeBytes)

        // DCIM/Camera subdirectory
        val cameraNode = dcimNode?.subdirectories?.get("Camera")
        assertNotNull("Camera directory must exist under DCIM", cameraNode)
        assertEquals("Camera", cameraNode?.name)
        assertEquals("DCIM/Camera", cameraNode?.fullPath)
        assertEquals(2, cameraNode?.files?.size)
        assertEquals(6144L, cameraNode?.totalSizeBytes)

        // Download subdirectory
        val downloadNode = root.subdirectories["Download"]
        assertNotNull("Download directory must exist", downloadNode)
        assertEquals(1, downloadNode?.files?.size)
        assertEquals(8192L, downloadNode?.totalSizeBytes)
    }

    @Test
    fun testEmptyFileListReturnsEmptyRoot() {
        val root = builder.buildTree(emptyList())
        assertEquals(0, root.totalFileCount)
        assertEquals(0L, root.totalSizeBytes)
        assertTrue(root.subdirectories.isEmpty())
        assertTrue(root.files.isEmpty())
    }

    @Test
    fun testWindowsBackslashesNormalizedCleanly() {
        val file = RestoredFileItem(
            id = "w1",
            relativePath = "Pictures\\Wallpapers\\nature.jpg",
            fileName = "nature.jpg",
            fileSizeBytes = 3000L,
            mimeType = "image/jpeg",
            sha256Hash = "hash_w"
        )
        val root = builder.buildTree(listOf(file))
        val pictures = root.subdirectories["Pictures"]
        assertNotNull(pictures)
        val wallpapers = pictures?.subdirectories?.get("Wallpapers")
        assertNotNull(wallpapers)
        assertEquals(1, wallpapers?.files?.size)
    }
}
