package com.televault.feature.backups.wizard

import com.televault.core.data.database.entity.MediaFileEntity

enum class RestoreStrategy {
    MERGE,
    REPLACE
}

object RestoreMergeHelper {

    /**
     * Resolves the list of media files to insert based on the chosen strategy.
     * In MERGE mode: preserves existing local files and only adds restored files whose sha256Hash is not present locally.
     * In REPLACE mode: replaces all existing files with the complete restored set.
     */
    fun resolveFilesToInsert(
        restoredFiles: List<MediaFileEntity>,
        existingLocalFiles: List<MediaFileEntity>,
        strategy: RestoreStrategy
    ): List<MediaFileEntity> {
        return when (strategy) {
            RestoreStrategy.REPLACE -> restoredFiles
            RestoreStrategy.MERGE -> {
                val existingHashes = existingLocalFiles.map { it.sha256Hash }.toSet()
                restoredFiles.filter { it.sha256Hash !in existingHashes }
            }
        }
    }
}
