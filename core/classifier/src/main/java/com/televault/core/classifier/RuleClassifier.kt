package com.televault.core.classifier

import com.televault.core.common.model.DestinationType
import com.televault.core.data.database.entity.MediaFileEntity
import com.televault.core.data.database.entity.RuleEntity
import java.util.regex.Pattern

data class ClassificationResult(
    val destinationTopic: String,
    val destinationType: DestinationType = DestinationType.TELEGRAM_TOPIC,
    val isEncrypted: Boolean = false,
    val matchedRuleName: String? = null,
    val smartTag: String? = null
)

object RuleClassifier {

    val DEFAULT_SEED_RULES = listOf(
        RuleEntity(
            priority = 10,
            name = "Screenshots · Tech",
            pathPattern = "(?i).*screenshots.*tech.*",
            filenamePattern = null,
            destinationTopic = "Screenshots · Tech",
            destinationType = DestinationType.TELEGRAM_TOPIC
        ),
        RuleEntity(
            priority = 20,
            name = "Screenshots",
            pathPattern = "(?i).*screenshots.*",
            filenamePattern = null,
            destinationTopic = "Screenshots",
            destinationType = DestinationType.TELEGRAM_TOPIC
        ),
        RuleEntity(
            priority = 30,
            name = "Camera",
            pathPattern = "(?i).*(dcim/camera|dcim/100media|dcim/100andro|dcim|camera).*",
            filenamePattern = null,
            destinationTopic = "Camera",
            destinationType = DestinationType.TELEGRAM_TOPIC
        ),
        RuleEntity(
            priority = 35,
            name = "Photos",
            pathPattern = "(?i).*(dcim|pictures|photos).*",
            filenamePattern = null,
            mimeTypePattern = "(?i)image/.*",
            destinationTopic = "Photos",
            destinationType = DestinationType.TELEGRAM_TOPIC
        ),
        RuleEntity(
            priority = 40,
            name = "WhatsApp Media",
            pathPattern = "(?i).*whatsapp.*",
            filenamePattern = null,
            destinationTopic = "WhatsApp",
            destinationType = DestinationType.TELEGRAM_TOPIC
        ),
        RuleEntity(
            priority = 45,
            name = "Telegram Media",
            pathPattern = "(?i).*telegram.*",
            filenamePattern = null,
            destinationTopic = "Telegram",
            destinationType = DestinationType.TELEGRAM_TOPIC
        ),
        RuleEntity(
            priority = 48,
            name = "Pictures",
            pathPattern = "(?i).*(pictures|images).*",
            filenamePattern = null,
            destinationTopic = "Pictures",
            destinationType = DestinationType.TELEGRAM_TOPIC
        ),
        RuleEntity(
            priority = 50,
            name = "Instagram",
            pathPattern = null,
            filenamePattern = "*_Instagram*",
            destinationTopic = "Instagram",
            destinationType = DestinationType.TELEGRAM_TOPIC
        ),
        RuleEntity(
            priority = 60,
            name = "Videos",
            pathPattern = null,
            filenamePattern = null,
            mimeTypePattern = "(?i)video/.*",
            destinationTopic = "Videos",
            destinationType = DestinationType.TELEGRAM_TOPIC
        )
    )

    fun classify(
        file: MediaFileEntity,
        rules: List<RuleEntity>,
        smartTagFallback: String? = null
    ): ClassificationResult {
        // Iterate through rules sorted by priority (lowest number = highest priority)
        for (rule in rules.filter { it.isEnabled }.sortedBy { it.priority }) {
            if (matchesRule(file, rule)) {
                return ClassificationResult(
                    destinationTopic = rule.destinationTopic,
                    destinationType = rule.destinationType,
                    isEncrypted = rule.isEncrypted,
                    matchedRuleName = rule.name
                )
            }
        }

        // Check Smart Tagging fallback if available
        if (!smartTagFallback.isNullOrBlank()) {
            return ClassificationResult(
                destinationTopic = "Smart · $smartTagFallback",
                destinationType = DestinationType.TELEGRAM_TOPIC,
                isEncrypted = false,
                smartTag = smartTagFallback
            )
        }

        // Default fallback topic (never "General" as Telegram Bot API rejects createForumTopic("General"))
        val defaultTopic = when {
            file.relativePath.contains("Screenshot", ignoreCase = true) || file.fileName.contains("Screenshot", ignoreCase = true) -> "Screenshots"
            file.relativePath.contains("WhatsApp", ignoreCase = true) || file.fileName.contains("WhatsApp", ignoreCase = true) -> "WhatsApp"
            file.relativePath.contains("Telegram", ignoreCase = true) || file.fileName.contains("Telegram", ignoreCase = true) -> "Telegram"
            file.relativePath.contains("Camera", ignoreCase = true) ||
                file.relativePath.contains("DCIM", ignoreCase = true) ||
                file.fileName.startsWith("IMG_", ignoreCase = true) ||
                file.fileName.startsWith("PXL_", ignoreCase = true) ||
                file.fileName.startsWith("DSC_", ignoreCase = true) ||
                file.fileName.startsWith("VID_", ignoreCase = true) -> "Camera"
            file.mimeType.startsWith("video/") -> "Videos"
            file.relativePath.contains("Pictures", ignoreCase = true) -> "Pictures"
            file.mimeType.startsWith("image/") -> "Photos"
            else -> "Files"
        }

        return ClassificationResult(
            destinationTopic = defaultTopic,
            destinationType = DestinationType.TELEGRAM_TOPIC,
            isEncrypted = false
        )
    }

    fun matchesRule(file: MediaFileEntity, rule: RuleEntity): Boolean {
        // 1. Path pattern
        val pathPattern = rule.pathPattern
        if (!pathPattern.isNullOrBlank()) {
            if (!matchesPattern(file.relativePath, pathPattern)) {
                return false
            }
        }

        // 2. Filename pattern
        val filenamePattern = rule.filenamePattern
        if (!filenamePattern.isNullOrBlank()) {
            if (!matchesPattern(file.fileName, filenamePattern)) {
                return false
            }
        }

        // 3. MIME type pattern
        val mimePattern = rule.mimeTypePattern
        if (!mimePattern.isNullOrBlank()) {
            if (!matchesPattern(file.mimeType, mimePattern)) {
                return false
            }
        }

        // 4. File size bounds
        val minSize = rule.minSizeBytes
        if (minSize != null && file.fileSizeBytes < minSize) {
            return false
        }
        val maxSize = rule.maxSizeBytes
        if (maxSize != null && file.fileSizeBytes > maxSize) {
            return false
        }

        return true
    }

    fun globToRegex(glob: String): String {
        val sb = StringBuilder("(?i)^")
        for (c in glob) {
            when (c) {
                '*' -> sb.append(".*")
                '?' -> sb.append(".")
                '.', '(', ')', '[', ']', '{', '}', '+', '^', '$', '|', '\\' -> {
                    sb.append('\\').append(c)
                }
                else -> sb.append(c)
            }
        }
        sb.append("$")
        return sb.toString()
    }

    private fun matchesPattern(input: String, patternStr: String): Boolean {
        return try {
            val regex = if (!patternStr.startsWith("(?i)") && !patternStr.startsWith("^") && patternStr.contains("*")) {
                Pattern.compile(globToRegex(patternStr), Pattern.CASE_INSENSITIVE)
            } else {
                Pattern.compile(patternStr, Pattern.CASE_INSENSITIVE)
            }
            regex.matcher(input).find()
        } catch (_: Exception) {
            input.contains(patternStr, ignoreCase = true)
        }
    }
}
