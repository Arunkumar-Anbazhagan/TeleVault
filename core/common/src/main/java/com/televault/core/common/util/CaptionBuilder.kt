package com.televault.core.common.util

import com.televault.core.common.model.CaptionVariables
import java.text.DecimalFormat
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

object CaptionBuilder {

    const val DEFAULT_TEMPLATE = """📁 File:
{name}

📍 Path:
{path}

💾 Size: {size} · 🖼️ Res: {w}×{h}
━━━━━━━━━━━━━━━━━━
Date taken:
{date_taken}

Date added:
{date_added}

━━━━━━━━━━━━━━━━━━
#{ext} #{topic} #{year} #{year_month}

━━━━━━━━━━━━━━━━━━
#device: {device}
#hash: {sha256}"""

    private val dateTimeFormat = SimpleDateFormat("dd.MM.yyyy HH:mm:ss", Locale.US).apply {
        timeZone = TimeZone.getDefault()
    }
    private val yearFormat = SimpleDateFormat("yyyy", Locale.US)
    private val yearMonthFormat = SimpleDateFormat("yyyy_MM", Locale.US)

    /**
     * Escapes standard HTML special characters for Telegram HTML parse mode.
     */
    fun escapeHtml(text: String): String {
        return text
            .replace("&", "&amp;")
            .replace("<", "&lt;")
            .replace(">", "&gt;")
    }

    fun formatFileSize(bytes: Long): String {
        if (bytes <= 0) return "0 B"
        val units = arrayOf("B", "KB", "MB", "GB", "TB")
        val digitGroups = (Math.log10(bytes.toDouble()) / Math.log10(1024.0)).toInt()
        val index = digitGroups.coerceIn(0, units.size - 1)
        val value = bytes / Math.pow(1024.0, index.toDouble())
        val symbols = java.text.DecimalFormatSymbols(Locale.US)
        return DecimalFormat("#,##0.#", symbols).format(value) + " " + units[index]
    }

    fun buildCaption(
        vars: CaptionVariables,
        template: String = DEFAULT_TEMPLATE,
        hidePath: Boolean = false,
        hideDeviceId: Boolean = false,
        maxLength: Int = 1024
    ): String {
        val safeDateTakenEpoch = vars.dateTakenEpochMs ?: vars.dateAddedEpochMs
        val dateTakenStr = dateTimeFormat.format(Date(safeDateTakenEpoch))
        val dateAddedStr = dateTimeFormat.format(Date(vars.dateAddedEpochMs))
        val yearStr = yearFormat.format(Date(safeDateTakenEpoch))
        val yearMonthStr = yearMonthFormat.format(Date(safeDateTakenEpoch))

        val sanitizedTopic = vars.topicName
            .replace(Regex("[^a-zA-Z0-9_]"), "_")
            .replace(Regex("_+"), "_")
            .trim('_')
            .ifEmpty { "General" }

        val sanitizedExt = vars.extension
            .lowercase(Locale.ROOT)
            .replace(Regex("[^a-z0-9]"), "")
            .ifEmpty { "file" }

        val pathDisplay = if (hidePath) vars.fileName else vars.relativePath
        val deviceDisplay = if (hideDeviceId) "Private" else "${vars.deviceShortId} (${vars.deviceModel})"

        val rawResolved = template
            .replace("{name}", vars.fileName)
            .replace("{path}", pathDisplay)
            .replace("{size}", formatFileSize(vars.fileSizeBytes))
            .replace("{w}", vars.width.toString())
            .replace("{h}", vars.height.toString())
            .replace("{date_taken}", dateTakenStr)
            .replace("{date_added}", dateAddedStr)
            .replace("{ext}", sanitizedExt)
            .replace("{topic}", sanitizedTopic)
            .replace("{year}", yearStr)
            .replace("{year_month}", yearMonthStr)
            .replace("{device}", deviceDisplay)
            .replace("{sha256}", vars.sha256Hash)

        // Escape for Telegram HTML parse mode
        val escaped = escapeHtml(rawResolved)

        return if (escaped.length > maxLength) {
            escaped.take(maxLength - 3) + "..."
        } else {
            escaped
        }
    }
}
