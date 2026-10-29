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

    /**
     * Builds the standardized machine-readable sync tag for deduplication and remote reconciliation.
     * Format: tv:v1:<sha256-first-32>:<sizeBytes>
     */
    fun buildMachineTag(sha256: String, sizeBytes: Long): String {
        val cleanHash = sha256.lowercase(Locale.ROOT).replace(Regex("[^a-f0-9]"), "")
        val prefix = if (cleanHash.length >= 32) cleanHash.take(32) else cleanHash.padEnd(32, '0')
        return "tv:v1:$prefix:$sizeBytes"
    }

    data class ParsedCaptionTag(
        val sha256Prefix: String,
        val sizeBytes: Long
    )

    /**
     * Parses the machine-readable tag from a caption string or message text.
     * Returns null if no valid tv:v1 tag is found.
     */
    fun parseMachineTag(caption: String?): ParsedCaptionTag? {
        if (caption.isNullOrBlank()) return null
        val match = Regex("""tv:v1:([a-fA-F0-9]{32}):(\d+)""").find(caption) ?: return null
        val prefix = match.groupValues[1].lowercase(Locale.ROOT)
        val size = match.groupValues[2].toLongOrNull() ?: return null
        return ParsedCaptionTag(sha256Prefix = prefix, sizeBytes = size)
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

        // Ensure machine tag is appended for remote indexing if not already present
        val machineTag = buildMachineTag(vars.sha256Hash, vars.fileSizeBytes)
        val fullCaption = if (!escaped.contains("tv:v1:")) {
            "$escaped\n\n$machineTag"
        } else {
            escaped
        }

        return if (fullCaption.length > maxLength) {
            val tagSuffix = "\n\n$machineTag"
            val availableLength = (maxLength - tagSuffix.length - 3).coerceAtLeast(0)
            fullCaption.take(availableLength) + "..." + tagSuffix
        } else {
            fullCaption
        }
    }
}
