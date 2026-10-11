package com.televault.core.media.preview

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import java.io.InputStream

object PreviewGenerator {

    /**
     * Generates a preview image scaled to max [maxDimension] pixels (e.g. 1280px)
     * compressed as WebP/JPEG, minimizing memory usage.
     */
    fun generatePreview(
        inputStreamProvider: () -> InputStream,
        maxDimension: Int = 1280,
        quality: Int = 85
    ): ByteArray? {
        // 1. Decode bounds only
        val boundsOptions = BitmapFactory.Options().apply {
            inJustDecodeBounds = true
        }
        inputStreamProvider().use { stream ->
            BitmapFactory.decodeStream(stream, null, boundsOptions)
        }

        val origWidth = boundsOptions.outWidth
        val origHeight = boundsOptions.outHeight
        if (origWidth <= 0 || origHeight <= 0) return null

        // 2. Calculate inSampleSize
        var inSampleSize = 1
        val maxSide = maxOf(origWidth, origHeight)
        if (maxSide > maxDimension) {
            var halfMax = maxSide / 2
            while (halfMax / inSampleSize >= maxDimension) {
                inSampleSize *= 2
            }
        }

        val decodeOptions = BitmapFactory.Options().apply {
            this.inSampleSize = inSampleSize
            inPreferredConfig = Bitmap.Config.ARGB_8888
        }

        val sampledBitmap = inputStreamProvider().use { stream ->
            BitmapFactory.decodeStream(stream, null, decodeOptions)
        } ?: return null

        // 3. Scale precisely if still larger than maxDimension
        val finalBitmap = if (sampledBitmap.width > maxDimension || sampledBitmap.height > maxDimension) {
            val ratio = minOf(
                maxDimension.toFloat() / sampledBitmap.width,
                maxDimension.toFloat() / sampledBitmap.height
            )
            val newW = (sampledBitmap.width * ratio).toInt()
            val newH = (sampledBitmap.height * ratio).toInt()
            val scaled = Bitmap.createScaledBitmap(sampledBitmap, newW, newH, true)
            if (scaled != sampledBitmap) {
                sampledBitmap.recycle()
            }
            scaled
        } else {
            sampledBitmap
        }

        val outputStream = ByteArrayOutputStream()
        finalBitmap.compress(Bitmap.CompressFormat.JPEG, quality, outputStream)
        finalBitmap.recycle()

        return outputStream.toByteArray()
    }
}
