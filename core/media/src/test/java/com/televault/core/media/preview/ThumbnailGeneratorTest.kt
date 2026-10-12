package com.televault.core.media.preview

import android.graphics.Bitmap
import io.mockk.every
import io.mockk.mockk
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.OutputStream

class ThumbnailGeneratorTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    private lateinit var thumbnailGenerator: ThumbnailGenerator
    private lateinit var cacheDir: File

    @Before
    fun setUp() {
        thumbnailGenerator = ThumbnailGenerator()
        cacheDir = tempFolder.newFolder("cache")
    }

    @Test
    fun testCalculateInSampleSizeComputesOptimalPowerOfTwo() {
        // Under target: sample size 1
        assertEquals(1, thumbnailGenerator.calculateInSampleSize(300, 200, 320))
        assertEquals(1, thumbnailGenerator.calculateInSampleSize(320, 320, 320))

        // 640x480: maxSide=640, halfMax=320. 320 / 1 >= 320 -> 2. 320 / 2 = 160 < 320 -> stop.
        assertEquals(2, thumbnailGenerator.calculateInSampleSize(640, 480, 320))

        // 1920x1080: maxSide=1920, halfMax=960. 960/1>=320(2), 960/2>=320(4), 960/4=240<320 -> 4.
        assertEquals(4, thumbnailGenerator.calculateInSampleSize(1920, 1080, 320))

        // 4K (3840x2160): maxSide=3840, halfMax=1920. 1920/1>=320(2), 1920/2>=320(4), 1920/4>=320(8), 1920/8=240<320 -> 8.
        assertEquals(8, thumbnailGenerator.calculateInSampleSize(3840, 2160, 320))

        // Verify each computed inSampleSize is a power of 2
        listOf(100, 500, 1000, 2500, 5000, 10000).forEach { dim ->
            val sample = thumbnailGenerator.calculateInSampleSize(dim, dim, 320)
            assertTrue("Sample size $sample should be power of 2", sample > 0 && (sample and (sample - 1)) == 0)
        }
    }

    @Test
    fun testNonMediaFileReturnsNullGracefully() {
        val pdfFile = tempFolder.newFile("document.pdf").apply { writeText("dummy pdf") }
        val zipFile = tempFolder.newFile("archive.zip").apply { writeText("dummy zip") }
        val audioFile = tempFolder.newFile("song.mp3").apply { writeText("dummy audio") }

        assertNull(thumbnailGenerator.generateThumbnail(pdfFile, "application/pdf", cacheDir))
        assertNull(thumbnailGenerator.generateThumbnail(zipFile, "application/zip", cacheDir))
        assertNull(thumbnailGenerator.generateThumbnail(audioFile, "audio/mpeg", cacheDir))
    }

    @Test
    fun testNonExistentOrEmptyFileReturnsNull() {
        val nonExistent = File(tempFolder.root, "does_not_exist.jpg")
        assertNull(thumbnailGenerator.generateThumbnail(nonExistent, "image/jpeg", cacheDir))

        val emptyFile = tempFolder.newFile("empty.jpg")
        assertNull(thumbnailGenerator.generateThumbnail(emptyFile, "image/jpeg", cacheDir))
    }

    @Test
    fun testImageThumbnailGenerationDownsamplesAndWritesJpeg() {
        val imageFile = tempFolder.newFile("photo.jpg").apply { writeText("valid dummy content") }

        val mockBitmap = mockk<Bitmap>(relaxed = true)
        every { mockBitmap.width } returns 320
        every { mockBitmap.height } returns 180
        every { mockBitmap.compress(Bitmap.CompressFormat.JPEG, 75, any<OutputStream>()) } answers {
            val stream = thirdArg<OutputStream>()
            stream.write(ByteArray(512) { 0xFF.toByte() })
            true
        }

        val testGenerator = object : ThumbnailGenerator() {
            override fun extractImageBitmap(sourceFile: File): Bitmap? {
                return mockBitmap
            }
        }

        val result = testGenerator.generateThumbnail(imageFile, "image/jpeg", cacheDir)
        assertNotNull(result)
        assertEquals(320, result?.width)
        assertEquals(180, result?.height)
        assertTrue(result?.file?.exists() == true)
        assertTrue(result?.file?.name?.startsWith("thumb_") == true)
        assertTrue(result?.file?.name?.endsWith(".jpg") == true)
        assertTrue(result!!.file.length() > 0)
    }

    @Test
    fun testVideoThumbnailGenerationExtractsAndWritesJpeg() {
        val videoFile = tempFolder.newFile("video.mp4").apply { writeText("dummy video") }

        val mockBitmap = mockk<Bitmap>(relaxed = true)
        every { mockBitmap.width } returns 320
        every { mockBitmap.height } returns 240
        every { mockBitmap.compress(Bitmap.CompressFormat.JPEG, 75, any<OutputStream>()) } answers {
            val stream = thirdArg<OutputStream>()
            stream.write(ByteArray(1024) { 0xAA.toByte() })
            true
        }

        val testGenerator = object : ThumbnailGenerator() {
            override fun extractVideoBitmap(sourceFile: File): Bitmap? {
                return mockBitmap
            }
        }

        val result = testGenerator.generateThumbnail(videoFile, "video/mp4", cacheDir)
        assertNotNull(result)
        assertEquals(320, result?.width)
        assertEquals(240, result?.height)
        assertTrue(result?.file?.exists() == true)
        assertTrue(result?.file?.name?.endsWith(".jpg") == true)
    }

    @Test
    fun testExtractionFailureReturnsNullGracefully() {
        val imageFile = tempFolder.newFile("corrupt.png").apply { writeText("corrupt") }

        val failingGenerator = object : ThumbnailGenerator() {
            override fun extractImageBitmap(sourceFile: File): Bitmap? {
                throw IllegalStateException("Decoder failed")
            }
        }

        val result = failingGenerator.generateThumbnail(imageFile, "image/png", cacheDir)
        assertNull(result)
    }
}
