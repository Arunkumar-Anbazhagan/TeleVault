package com.televault.core.classifier

import android.graphics.Bitmap
import com.google.mlkit.vision.common.InputImage
import com.google.mlkit.vision.label.ImageLabeling
import com.google.mlkit.vision.label.defaults.ImageLabelerOptions
import com.televault.core.common.util.StructuredLogger
import kotlinx.coroutines.suspendCancellableCoroutine
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.coroutines.resume

@Singleton
class SmartTagger @Inject constructor() {

    private val labeler by lazy {
        ImageLabeling.getClient(
            ImageLabelerOptions.Builder()
                .setConfidenceThreshold(0.70f)
                .build()
        )
    }

    /**
     * Runs 100% on-device ML Kit image labeling to identify the top content category.
     * Returns a capitalized tag string (e.g. "Document", "Receipt", "Food", "Artwork") or null if low confidence.
     */
    suspend fun labelImage(bitmap: Bitmap): String? = suspendCancellableCoroutine { continuation ->
        try {
            val image = InputImage.fromBitmap(bitmap, 0)
            labeler.process(image)
                .addOnSuccessListener { labels ->
                    val topLabel = labels.maxByOrNull { it.confidence }
                    if (topLabel != null && topLabel.confidence >= 0.70f) {
                        val cleaned = topLabel.text.replaceFirstChar { it.uppercase() }
                        StructuredLogger.d("SmartTagger", "Detected on-device label: $cleaned (confidence: ${topLabel.confidence})")
                        continuation.resume(cleaned)
                    } else {
                        continuation.resume(null)
                    }
                }
                .addOnFailureListener { e ->
                    StructuredLogger.w("SmartTagger", "On-device labeling failed: ${e.message}")
                    continuation.resume(null)
                }
        } catch (e: Exception) {
            StructuredLogger.w("SmartTagger", "Exception preparing image for labeling: ${e.message}")
            continuation.resume(null)
        }
    }
}
