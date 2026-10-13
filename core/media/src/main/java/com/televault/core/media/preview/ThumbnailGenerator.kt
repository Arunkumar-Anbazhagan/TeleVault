package com.televault.core.media.preview

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.MediaMetadataRetriever
import com.televault.core.common.util.StructuredLogger
import java.io.File
import java.io.FileOutputStream
import java.util.UUID
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
open class ThumbnailGenerator @Inject constructor() {

    data class ThumbnailResult(
        val file: File,
        val width: Int,
        val height: Int
    )

    companion object {
        const val MAX_THUMBNAIL_DIMENSION = 320
        const val JPEG_QUALITY = 75
        const val MAX_THUMBNAIL_BYTES = 200 * 1024L
    }

    /**
     * Calculates the optimal power-of-two inSampleSize to downsample dimensions
     * towards targetMaxDimension while minimizing memory consumption.
     */
    fun calculateInSampleSize(
        origWidth: Int,
        origHeight: Int,
        targetMaxDimension: Int = MAX_THUMBNAIL_DIMENSION
    ): Int {
        var inSampleSize = 1
        val maxSide = maxOf(origWidth, origHeight)
        if (maxSide > targetMaxDimension) {
            val halfMax = maxSide / 2
            while (halfMax / inSampleSize >= targetMaxDimension) {
                inSampleSize *= 2
            }
        }
        return inSampleSize
    }

    /**
     * Generates a downsampled JPEG thumbnail (max 320x320) for images and videos.
     * Writes into cacheDir/thumbnails/ and returns ThumbnailResult.
     * Returns null gracefully for non-media or if extraction fails.
     */
    open fun generateThumbnail(
        sourceFile: File,
        mimeType: String,
        cacheDir: File
    ): ThumbnailResult? {
        if (!sourceFile.exists() || sourceFile.length() == 0L) {
            return null
        }

        return try {
            val ext = sourceFile.extension.lowercase()
            val isImage = mimeType.startsWith("image/", ignoreCase = true) ||
                    ext in listOf("jpg", "jpeg", "png", "webp", "bmp", "heic", "heif", "gif")
            val isVideo = mimeType.startsWith("video/", ignoreCase = true) ||
                    ext in listOf("mp4", "mkv", "mov", "avi", "webm", "3gp", "ts")

            val bitmap = when {
                isImage -> extractImageBitmap(sourceFile)
                isVideo -> extractVideoBitmap(sourceFile)
                else -> null
            } ?: return null

            val thumbDir = File(cacheDir, "thumbnails").apply {
                if (!exists()) mkdirs()
            }
            val thumbFile = File(
                thumbDir,
                "thumb_${System.currentTimeMillis()}_${UUID.randomUUID().toString().take(8)}_${sourceFile.nameWithoutExtension}.jpg"
            )

            var compressed = FileOutputStream(thumbFile).use { out ->
                bitmap.compress(Bitmap.CompressFormat.JPEG, JPEG_QUALITY, out)
            }

            if (compressed && thumbFile.length() > MAX_THUMBNAIL_BYTES) {
                // Re-compress with lower quality to stay strictly under 200KB per Telegram spec
                compressed = FileOutputStream(thumbFile).use { out ->
                    bitmap.compress(Bitmap.CompressFormat.JPEG, 45, out)
                }
            }

            val finalWidth = bitmap.width
            val finalHeight = bitmap.height
            bitmap.recycle()

            if (!compressed || !thumbFile.exists() || thumbFile.length() == 0L) {
                thumbFile.delete()
                return null
            }

            StructuredLogger.d(
                "ThumbnailGenerator",
                "Generated thumbnail for ${sourceFile.name}: ${finalWidth}x${finalHeight} (${thumbFile.length()} bytes)"
            )

            ThumbnailResult(
                file = thumbFile,
                width = finalWidth,
                height = finalHeight
            )
        } catch (e: Exception) {
            StructuredLogger.w(
                "ThumbnailGenerator",
                "Failed to generate thumbnail for ${sourceFile.name}: ${e.message}"
            )
            null
        }
    }

    protected open fun extractImageBitmap(sourceFile: File): Bitmap? {
        val boundsOptions = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        BitmapFactory.decodeFile(sourceFile.absolutePath, boundsOptions)
        val origWidth = boundsOptions.outWidth
        val origHeight = boundsOptions.outHeight
        if (origWidth <= 0 || origHeight <= 0) return null

        val sampleSize = calculateInSampleSize(origWidth, origHeight, MAX_THUMBNAIL_DIMENSION)
        val decodeOptions = BitmapFactory.Options().apply {
            inSampleSize = sampleSize
            inPreferredConfig = Bitmap.Config.RGB_565
        }
        val sampled = BitmapFactory.decodeFile(sourceFile.absolutePath, decodeOptions) ?: return null
        return scaleToFit(sampled, MAX_THUMBNAIL_DIMENSION)
    }

    protected open fun extractVideoBitmap(sourceFile: File): Bitmap? {
        val retriever = MediaMetadataRetriever()
        return try {
            retriever.setDataSource(sourceFile.absolutePath)
            val raw = retriever.getFrameAtTime(1_000_000L, MediaMetadataRetriever.OPTION_CLOSEST_SYNC)
                ?: retriever.frameAtTime
                ?: return null
            scaleToFit(raw, MAX_THUMBNAIL_DIMENSION)
        } finally {
            try {
                retriever.release()
            } catch (_: Exception) {}
        }
    }

    protected open fun scaleToFit(bitmap: Bitmap, maxDimension: Int): Bitmap {
        if (bitmap.width <= maxDimension && bitmap.height <= maxDimension) {
            return bitmap
        }
        val scale = minOf(
            maxDimension.toFloat() / bitmap.width,
            maxDimension.toFloat() / bitmap.height
        )
        val targetWidth = (bitmap.width * scale).toInt().coerceAtLeast(1)
        val targetHeight = (bitmap.height * scale).toInt().coerceAtLeast(1)
        val scaled = Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
        if (scaled != bitmap) {
            bitmap.recycle()
        }
        return scaled
    }
}
