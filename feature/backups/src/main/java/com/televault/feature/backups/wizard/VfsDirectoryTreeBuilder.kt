package com.televault.feature.backups.wizard

data class RestoredFileItem(
    val id: String,
    val relativePath: String,
    val fileName: String,
    val fileSizeBytes: Long,
    val mimeType: String,
    val sha256Hash: String,
    val telegramMessageId: Long? = null,
    val telegramFileId: String? = null
)

data class VfsDirectoryNode(
    val name: String,
    val fullPath: String,
    val subdirectories: MutableMap<String, VfsDirectoryNode> = mutableMapOf(),
    val files: MutableList<RestoredFileItem> = mutableListOf(),
    var totalSizeBytes: Long = 0L,
    var totalFileCount: Int = 0
)

class VfsDirectoryTreeBuilder {

    /**
     * Builds a hierarchical Virtual File System (VFS) tree from a flat list of restored files.
     * Parses directory separators (/ and \) and recursively aggregates file counts and byte sizes.
     */
    fun buildTree(files: List<RestoredFileItem>): VfsDirectoryNode {
        val root = VfsDirectoryNode(name = "Root", fullPath = "")

        for (file in files) {
            val normalizedPath = file.relativePath.trim().trimStart('/').replace('\\', '/')
            val parts = normalizedPath.split('/').filter { it.isNotBlank() }

            var currentNode = root
            // If the path contains directories (e.g., DCIM/Camera/photo.jpg)
            if (parts.size > 1) {
                var accumulatedPath = ""
                for (i in 0 until parts.size - 1) {
                    val dirName = parts[i]
                    accumulatedPath = if (accumulatedPath.isEmpty()) dirName else "$accumulatedPath/$dirName"
                    currentNode = currentNode.subdirectories.getOrPut(dirName) {
                        VfsDirectoryNode(name = dirName, fullPath = accumulatedPath)
                    }
                }
            }
            currentNode.files.add(file)
        }

        aggregateNodeStats(root)
        return root
    }

    private fun aggregateNodeStats(node: VfsDirectoryNode) {
        var size = node.files.sumOf { it.fileSizeBytes }
        var count = node.files.size

        for (subDir in node.subdirectories.values) {
            aggregateNodeStats(subDir)
            size += subDir.totalSizeBytes
            count += subDir.totalFileCount
        }

        node.totalSizeBytes = size
        node.totalFileCount = count
    }
}
