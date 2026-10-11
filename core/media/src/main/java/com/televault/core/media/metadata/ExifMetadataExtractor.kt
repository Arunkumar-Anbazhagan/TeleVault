package com.televault.core.media.metadata

import android.os.Build
import androidx.exifinterface.media.ExifInterface
import com.televault.core.common.util.StructuredLogger
import java.io.InputStream
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import java.util.regex.Pattern

data class ExtractedMetadata(
    val width: Int,
    val height: Int,
    val dateTakenEpochMs: Long?,
    val deviceModel: String,
    val deviceShortId: String
)

object ExifMetadataExtractor {

    private val exifDateFormats = arrayOf(
        SimpleDateFormat("yyyy:MM:dd HH:mm:ss", Locale.US),
        SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US)
    )

    // Regex for matching timestamps in filenames like Screenshot_20261012_025110.png or IMG_20261012_143000
    private val fileNameTimestampPattern = Pattern.compile("(\\d{4})[-_]?(\\d{2})[-_]?(\\d{2})[-_]?(\\d{2})[-_]?(\\d{2})[-_]?(\\d{2})")
    private val fileNameDateOnlyPattern = Pattern.compile("(\\d{4})[-_]?(\\d{2})[-_]?(\\d{2})")

    fun extract(
        inputStreamProvider: (() -> InputStream)?,
        fileName: String,
        fallbackMtimeEpochMs: Long
    ): ExtractedMetadata {
        var width = 0
        var height = 0
        var dateTakenEpoch: Long? = null

        // 1. Attempt EXIF extraction
        if (inputStreamProvider != null) {
            try {
                inputStreamProvider().use { stream ->
                    val exif = ExifInterface(stream)
                    val w = exif.getAttributeInt(ExifInterface.TAG_IMAGE_WIDTH, 0)
                    val h = exif.getAttributeInt(ExifInterface.TAG_IMAGE_LENGTH, 0)
                    if (w > 0 && h > 0) {
                        width = w
                        height = h
                    }

                    val dateStr = exif.getAttribute(ExifInterface.TAG_DATETIME_ORIGINAL)
                        ?: exif.getAttribute(ExifInterface.TAG_DATETIME)

                    if (!dateStr.isNullOrBlank()) {
                        for (format in exifDateFormats) {
                            try {
                                val parsed = format.parse(dateStr)
                                if (parsed != null) {
                                    dateTakenEpoch = parsed.time
                                    break
                                }
                            } catch (_: Exception) {}
                        }
                    }
                }
            } catch (e: Exception) {
                StructuredLogger.d("ExifMetadataExtractor", "EXIF read skipped for $fileName: ${e.message}")
            }
        }

        // 2. Fallback: Parse date from filename
        if (dateTakenEpoch == null) {
            dateTakenEpoch = parseTimestampFromFileName(fileName)
        }

        // 3. Fallback: File modification time
        if (dateTakenEpoch == null || dateTakenEpoch <= 0L) {
            dateTakenEpoch = fallbackMtimeEpochMs
        }

        val manufacturer = Build.MANUFACTURER.replaceFirstChar { it.uppercase() }
        val model = Build.MODEL
        val deviceModel = "$manufacturer $model"
        val deviceShortId = generateShortDeviceId()

        return ExtractedMetadata(
            width = width,
            height = height,
            dateTakenEpochMs = dateTakenEpoch,
            deviceModel = deviceModel,
            deviceShortId = deviceShortId
        )
    }

    fun parseTimestampFromFileName(fileName: String): Long? {
        val matcher = fileNameTimestampPattern.matcher(fileName)
        if (matcher.find()) {
            try {
                val year = matcher.group(1)!!.toInt()
                val month = matcher.group(2)!!.toInt()
                val day = matcher.group(3)!!.toInt()
                val hour = matcher.group(4)!!.toInt()
                val minute = matcher.group(5)!!.toInt()
                val second = matcher.group(6)!!.toInt()

                val cal = java.util.Calendar.getInstance(TimeZone.getDefault())
                cal.set(year, month - 1, day, hour, minute, second)
                cal.set(java.util.Calendar.MILLISECOND, 0)
                return cal.timeInMillis
            } catch (_: Exception) {}
        }

        val dateMatcher = fileNameDateOnlyPattern.matcher(fileName)
        if (dateMatcher.find()) {
            try {
                val year = dateMatcher.group(1)!!.toInt()
                val month = dateMatcher.group(2)!!.toInt()
                val day = dateMatcher.group(3)!!.toInt()

                val cal = java.util.Calendar.getInstance(TimeZone.getDefault())
                cal.set(year, month - 1, day, 0, 0, 0)
                cal.set(java.util.Calendar.MILLISECOND, 0)
                return cal.timeInMillis
            } catch (_: Exception) {}
        }

        return null
    }

    private fun generateShortDeviceId(): String {
        val raw = "${Build.BRAND}-${Build.HARDWARE}-${Build.BOARD}"
        val hash = raw.hashCode()
        return Integer.toHexString(hash).takeLast(6).uppercase(Locale.ROOT)
    }
}
