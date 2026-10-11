package com.televault.core.classifier

import com.televault.core.common.model.DestinationType
import com.televault.core.data.database.entity.MediaFileEntity
import com.televault.core.data.database.entity.RuleEntity
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class RuleClassifierTest {

    private val rules = RuleClassifier.DEFAULT_SEED_RULES

    @Test
    fun testScreenshotsTechRule() {
        val file = createDummyFile(
            name = "Screenshot_20261012_code_review.png",
            path = "Screenshots/Tech/Screenshot_20261012_code_review.png",
            mime = "image/png"
        )

        val result = RuleClassifier.classify(file, rules)
        assertEquals("Screenshots · Tech", result.destinationTopic)
        assertEquals("Screenshots · Tech", result.matchedRuleName)
    }

    @Test
    fun testGenericScreenshotsRule() {
        val file = createDummyFile(
            name = "Screenshot_20261012-143000.png",
            path = "Pictures/Screenshots/Screenshot_20261012-143000.png",
            mime = "image/png"
        )

        val result = RuleClassifier.classify(file, rules)
        assertEquals("Screenshots", result.destinationTopic)
    }

    @Test
    fun testCameraRule() {
        val file = createDummyFile(
            name = "IMG_20261012_120000.jpg",
            path = "DCIM/Camera/IMG_20261012_120000.jpg",
            mime = "image/jpeg"
        )

        val result = RuleClassifier.classify(file, rules)
        assertEquals("Camera", result.destinationTopic)
    }

    @Test
    fun testWhatsAppRule() {
        val file = createDummyFile(
            name = "WA0001.jpg",
            path = "Android/media/com.whatsapp/WhatsApp/Media/WhatsApp Images/WA0001.jpg",
            mime = "image/jpeg"
        )

        val result = RuleClassifier.classify(file, rules)
        assertEquals("WhatsApp", result.destinationTopic)
    }

    @Test
    fun testGlobWildcardAndEncryptionPerRule() {
        val customRule = RuleEntity(
            priority = 5,
            name = "Secret Bank Statements",
            filenamePattern = "Bank_Statement_*.pdf",
            destinationTopic = "Vault · Financial",
            destinationType = DestinationType.TELEGRAM_TOPIC,
            isEncrypted = true
        )

        val matchingFile = createDummyFile(
            name = "Bank_Statement_2026_October.pdf",
            path = "Documents/Bank_Statement_2026_October.pdf",
            mime = "application/pdf"
        )

        val result = RuleClassifier.classify(matchingFile, listOf(customRule))
        assertEquals("Vault · Financial", result.destinationTopic)
        assertTrue(result.isEncrypted)
        assertEquals("Secret Bank Statements", result.matchedRuleName)
    }

    @Test
    fun testSmartTagFallback() {
        val unmatchedFile = createDummyFile(
            name = "random_unnamed_doc.jpg",
            path = "Download/random_unnamed_doc.jpg",
            mime = "image/jpeg"
        )

        val result = RuleClassifier.classify(unmatchedFile, emptyList(), smartTagFallback = "Receipt")
        assertEquals("Smart · Receipt", result.destinationTopic)
        assertEquals("Receipt", result.smartTag)
    }

    @Test
    fun testDefaultFallbackForImageIsPhotos() {
        val genericImage = createDummyFile(
            name = "unknown_artwork.png",
            path = "OtherFolder/unknown_artwork.png",
            mime = "image/png"
        )
        val result = RuleClassifier.classify(genericImage, emptyList())
        assertEquals("Photos", result.destinationTopic)
    }

    private fun createDummyFile(name: String, path: String, mime: String): MediaFileEntity {
        return MediaFileEntity(
            id = "test-id",
            uri = "content://dummy/$name",
            relativePath = path,
            fileName = name,
            fileSizeBytes = 2048,
            mimeType = mime,
            sha256Hash = "testhash",
            dateTakenEpochMs = 1728691200000L,
            dateAddedEpochMs = 1728691200000L,
            width = 1080,
            height = 1920
        )
    }
}
