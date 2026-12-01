package com.televault.core.classifier

import com.televault.core.common.model.DestinationType
import com.televault.core.data.database.entity.RuleEntity
import kotlinx.serialization.Serializable
import kotlinx.serialization.encodeToString
import kotlinx.serialization.json.Json

enum class RuleFormat {
    JSON,
    CSV
}

@Serializable
data class PortableRule(
    val priority: Int = 50,
    val name: String,
    val pathPattern: String? = null,
    val filenamePattern: String? = null,
    val mimeTypePattern: String? = null,
    val sourceApp: String? = null,
    val minSizeBytes: Long? = null,
    val maxSizeBytes: Long? = null,
    val destinationTopic: String,
    val destinationType: String = DestinationType.TELEGRAM_TOPIC.name,
    val isEncrypted: Boolean = false,
    val isEnabled: Boolean = true
)

object RulePortability {

    private val json = Json {
        prettyPrint = true
        ignoreUnknownKeys = true
        encodeDefaults = true
    }

    private val CSV_HEADER = listOf(
        "priority",
        "name",
        "pathPattern",
        "filenamePattern",
        "mimeTypePattern",
        "sourceApp",
        "minSizeBytes",
        "maxSizeBytes",
        "destinationTopic",
        "destinationType",
        "isEncrypted",
        "isEnabled"
    ).joinToString(",")

    fun exportToJson(rules: List<RuleEntity>): String {
        val portable = rules.map { it.toPortable() }
        return json.encodeToString(portable)
    }

    fun exportToCsv(rules: List<RuleEntity>): String {
        val sb = StringBuilder()
        sb.appendLine(CSV_HEADER)
        for (rule in rules) {
            val row = listOf(
                rule.priority.toString(),
                csvEscape(rule.name),
                csvEscape(rule.pathPattern.orEmpty()),
                csvEscape(rule.filenamePattern.orEmpty()),
                csvEscape(rule.mimeTypePattern.orEmpty()),
                csvEscape(rule.sourceApp.orEmpty()),
                rule.minSizeBytes?.toString().orEmpty(),
                rule.maxSizeBytes?.toString().orEmpty(),
                csvEscape(rule.destinationTopic),
                csvEscape(rule.destinationType.name),
                rule.isEncrypted.toString(),
                rule.isEnabled.toString()
            )
            sb.appendLine(row.joinToString(","))
        }
        return sb.toString()
    }

    fun importRules(content: String, formatHint: RuleFormat? = null): List<RuleEntity> {
        val trimmed = content.trim()
        if (trimmed.isEmpty()) return emptyList()

        val detectedFormat = formatHint ?: if (trimmed.startsWith("[") || trimmed.startsWith("{")) {
            RuleFormat.JSON
        } else {
            RuleFormat.CSV
        }

        return when (detectedFormat) {
            RuleFormat.JSON -> importFromJson(trimmed)
            RuleFormat.CSV -> importFromCsv(trimmed)
        }
    }

    fun importFromJson(jsonText: String): List<RuleEntity> {
        val trimmed = jsonText.trim()
        if (trimmed.isEmpty()) return emptyList()

        val portableList = if (trimmed.startsWith("{")) {
            listOf(json.decodeFromString<PortableRule>(trimmed))
        } else {
            json.decodeFromString<List<PortableRule>>(trimmed)
        }

        return portableList.mapNotNull { it.toEntityOrNull() }
    }

    fun importFromCsv(csvText: String): List<RuleEntity> {
        val lines = parseCsvLines(csvText)
        if (lines.isEmpty()) return emptyList()

        val firstRow = lines.first().map { it.trim().lowercase() }
        val hasHeader = firstRow.contains("name") && firstRow.contains("destinationtopic")
        val dataRows = if (hasHeader) lines.drop(1) else lines

        val colIndex = if (hasHeader) {
            firstRow.withIndex().associate { it.value to it.index }
        } else {
            mapOf(
                "priority" to 0,
                "name" to 1,
                "pathpattern" to 2,
                "filenamepattern" to 3,
                "mimetypepattern" to 4,
                "sourceapp" to 5,
                "minsizebytes" to 6,
                "maxsizebytes" to 7,
                "destinationtopic" to 8,
                "destinationtype" to 9,
                "isencrypted" to 10,
                "isenabled" to 11
            )
        }

        return dataRows.mapNotNull { row ->
            fun col(key: String): String? = colIndex[key]?.let { idx -> row.getOrNull(idx)?.trim() }

            val name = col("name")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null
            val topic = col("destinationtopic")?.takeIf { it.isNotBlank() } ?: return@mapNotNull null

            val destType = col("destinationtype")
                ?.let { raw -> DestinationType.entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } }
                ?: DestinationType.TELEGRAM_TOPIC

            RuleEntity(
                id = 0,
                priority = col("priority")?.toIntOrNull() ?: 50,
                name = name,
                pathPattern = col("pathpattern")?.takeIf { it.isNotBlank() },
                filenamePattern = col("filenamepattern")?.takeIf { it.isNotBlank() },
                mimeTypePattern = col("mimetypepattern")?.takeIf { it.isNotBlank() },
                sourceApp = col("sourceapp")?.takeIf { it.isNotBlank() },
                minSizeBytes = col("minsizebytes")?.toLongOrNull(),
                maxSizeBytes = col("maxsizebytes")?.toLongOrNull(),
                destinationTopic = topic,
                destinationType = destType,
                isEncrypted = col("isencrypted")?.toBooleanStrictOrNull() ?: false,
                isEnabled = col("isenabled")?.toBooleanStrictOrNull() ?: true
            )
        }
    }

    private fun RuleEntity.toPortable() = PortableRule(
        priority = priority,
        name = name,
        pathPattern = pathPattern,
        filenamePattern = filenamePattern,
        mimeTypePattern = mimeTypePattern,
        sourceApp = sourceApp,
        minSizeBytes = minSizeBytes,
        maxSizeBytes = maxSizeBytes,
        destinationTopic = destinationTopic,
        destinationType = destinationType.name,
        isEncrypted = isEncrypted,
        isEnabled = isEnabled
    )

    private fun PortableRule.toEntityOrNull(): RuleEntity? {
        val cleanName = name.trim()
        val cleanTopic = destinationTopic.trim()
        if (cleanName.isBlank() || cleanTopic.isBlank()) return null

        val destType = DestinationType.entries.firstOrNull {
            it.name.equals(destinationType, ignoreCase = true)
        } ?: DestinationType.TELEGRAM_TOPIC

        return RuleEntity(
            id = 0,
            priority = priority,
            name = cleanName,
            pathPattern = pathPattern?.takeIf { it.isNotBlank() },
            filenamePattern = filenamePattern?.takeIf { it.isNotBlank() },
            mimeTypePattern = mimeTypePattern?.takeIf { it.isNotBlank() },
            sourceApp = sourceApp?.takeIf { it.isNotBlank() },
            minSizeBytes = minSizeBytes,
            maxSizeBytes = maxSizeBytes,
            destinationTopic = cleanTopic,
            destinationType = destType,
            isEncrypted = isEncrypted,
            isEnabled = isEnabled
        )
    }

    private fun csvEscape(value: String): String {
        val needsQuotes = value.contains(',') || value.contains('"') || value.contains('\n') || value.contains('\r')
        return if (needsQuotes) {
            "\"${value.replace("\"", "\"\"")}\""
        } else {
            value
        }
    }

    private fun parseCsvLines(text: String): List<List<String>> {
        val rows = mutableListOf<List<String>>()
        val currentRow = mutableListOf<String>()
        val currentField = StringBuilder()
        var inQuotes = false
        var i = 0

        while (i < text.length) {
            val c = text[i]
            when {
                inQuotes -> {
                    if (c == '"') {
                        if (i + 1 < text.length && text[i + 1] == '"') {
                            currentField.append('"')
                            i++
                        } else {
                            inQuotes = false
                        }
                    } else {
                        currentField.append(c)
                    }
                }
                c == '"' -> inQuotes = true
                c == ',' -> {
                    currentRow.add(currentField.toString())
                    currentField.clear()
                }
                c == '\r' -> {
                    // ignore CR, handle LF
                }
                c == '\n' -> {
                    currentRow.add(currentField.toString())
                    currentField.clear()
                    if (currentRow.any { it.isNotBlank() }) {
                        rows.add(currentRow.toList())
                    }
                    currentRow.clear()
                }
                else -> currentField.append(c)
            }
            i++
        }

        if (currentField.isNotEmpty() || currentRow.isNotEmpty()) {
            currentRow.add(currentField.toString())
            if (currentRow.any { it.isNotBlank() }) {
                rows.add(currentRow.toList())
            }
        }

        return rows
    }
}
