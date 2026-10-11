package com.televault.core.common.util

import com.televault.core.common.model.CaptionVariables
import org.junit.Assert.assertTrue
import org.junit.Test

class CaptionBuilderTest {

    @Test
    fun testCaptionBuilderDefaultTemplateFormatting() {
        val vars = CaptionVariables(
            fileName = "Screenshot_<test>&1.png",
            relativePath = "DCIM/Screenshots/Screenshot_<test>&1.png",
            fileSizeBytes = 2097152L, // 2 MB
            width = 1080,
            height = 2400,
            dateTakenEpochMs = 1728691200000L, // 12 Oct 2024
            dateAddedEpochMs = 1728691250000L,
            extension = "png",
            topicName = "Screenshots · Tech",
            deviceShortId = "a1b2c3",
            deviceModel = "Pixel 8 Pro",
            sha256Hash = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"
        )

        val caption = CaptionBuilder.buildCaption(vars)

        // Verify HTML escaping
        assertTrue(caption.contains("&lt;test&gt;&amp;1.png"))
        // Verify hashtags
        assertTrue(caption.contains("#png"))
        assertTrue(caption.contains("#Screenshots_Tech"))
        // Verify size
        assertTrue(caption.contains("Size: 2 MB"))
        // Verify resolution
        assertTrue(caption.contains("Res: 1080×2400"))
        // Verify device and hash
        assertTrue(caption.contains("#device: a1b2c3 (Pixel 8 Pro)"))
        assertTrue(caption.contains("#hash: e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"))
    }

    @Test
    fun testCaptionBuilderPrivacyOptions() {
        val vars = CaptionVariables(
            fileName = "photo.jpg",
            relativePath = "Internal/SecretFolder/Sub/photo.jpg",
            fileSizeBytes = 1024,
            width = 800,
            height = 600,
            dateTakenEpochMs = 1728691200000L,
            dateAddedEpochMs = 1728691250000L,
            extension = "jpg",
            topicName = "Camera",
            deviceShortId = "xyz999",
            deviceModel = "Galaxy S24",
            sha256Hash = "dummyhash123"
        )

        val caption = CaptionBuilder.buildCaption(
            vars = vars,
            hidePath = true,
            hideDeviceId = true
        )

        assertTrue(caption.contains("📍 Path:\nphoto.jpg"))
        assertTrue(caption.contains("#device: Private"))
    }
}
