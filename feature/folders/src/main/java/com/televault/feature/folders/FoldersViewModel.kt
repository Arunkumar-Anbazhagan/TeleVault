package com.televault.feature.folders

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.televault.core.classifier.ClassificationResult
import com.televault.core.classifier.RuleClassifier
import com.televault.core.classifier.RuleFormat
import com.televault.core.classifier.RulePortability
import com.televault.core.common.model.AppResult
import com.televault.core.common.model.DestinationType
import com.televault.core.common.util.StructuredLogger
import com.televault.core.common.util.TelegramChatIdHelper
import com.televault.core.data.database.dao.FolderDao
import com.televault.core.data.database.dao.MediaFileDao
import com.televault.core.data.database.dao.QueueDao
import com.televault.core.data.database.dao.RuleDao
import com.televault.core.data.database.dao.TopicCacheDao
import com.televault.core.data.database.entity.FolderEntity
import com.televault.core.data.database.entity.MediaFileEntity
import com.televault.core.data.database.entity.QueueItemEntity
import com.televault.core.data.database.entity.RuleEntity
import com.televault.core.data.database.entity.TopicCacheEntity
import com.televault.core.data.datastore.TeleVaultPreferencesDataSource
import com.televault.core.data.datastore.UserPreferences
import com.televault.core.telegram.client.TelegramApiClient
import com.televault.core.telegram.pool.BotPoolManager
import com.televault.core.telegram.tdlib.TdlibChannelResolver
import com.televault.core.work.backup.MediaBackupCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import javax.inject.Inject

data class FoldersUiState(
    val folders: List<FolderEntity> = emptyList(),
    val rules: List<RuleEntity> = emptyList(),
    val isScanning: Boolean = false,
    val scanProgressText: String = "",
    val testFilePath: String = "DCIM/Screenshots/Screenshot_20261012_test.png",
    val testResult: ClassificationResult? = null,
    val ruleActionMessage: String? = null,
    val pendingTopicPromptFolder: String? = null
)

@HiltViewModel
class FoldersViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val folderDao: FolderDao,
    private val ruleDao: RuleDao,
    private val queueDao: QueueDao,
    private val mediaFileDao: MediaFileDao,
    private val topicCacheDao: TopicCacheDao,
    private val mediaBackupCoordinator: MediaBackupCoordinator,
    private val preferencesDataSource: TeleVaultPreferencesDataSource,
    private val tdlibChannelResolver: TdlibChannelResolver,
    private val apiClient: TelegramApiClient,
    private val botPoolManager: BotPoolManager
) : ViewModel() {

    private val _testFilePath = MutableStateFlow("DCIM/Screenshots/Screenshot_20261012_test.png")
    private val _isScanning = MutableStateFlow(false)
    private val _scanProgressText = MutableStateFlow("")
    private val _ruleActionMessage = MutableStateFlow<String?>(null)
    private val _manualPromptFolders = MutableStateFlow<List<String>>(emptyList())

    val uiState: StateFlow<FoldersUiState> = combine(
        folderDao.getAllFlow(),
        ruleDao.getAllFlow(),
        _testFilePath,
        _isScanning,
        _scanProgressText,
        _ruleActionMessage,
        _manualPromptFolders,
        mediaBackupCoordinator.pendingNewFolders
    ) { values ->
        @Suppress("UNCHECKED_CAST")
        val folders = values[0] as List<FolderEntity>
        @Suppress("UNCHECKED_CAST")
        val rules = values[1] as List<RuleEntity>
        val testPath = values[2] as String
        val isScanning = values[3] as Boolean
        val scanProgress = values[4] as String
        val actionMsg = values[5] as String?
        @Suppress("UNCHECKED_CAST")
        val manualFolders = values[6] as List<String>
        @Suppress("UNCHECKED_CAST")
        val scannedFolders = values[7] as List<String>

        val effectiveRules = if (rules.isEmpty()) RuleClassifier.DEFAULT_SEED_RULES else rules
        val dummyFile = MediaFileEntity(
            id = "test",
            uri = "content://test",
            relativePath = testPath,
            fileName = testPath.substringAfterLast('/'),
            fileSizeBytes = 2048576,
            mimeType = if (testPath.endsWith(".mp4", ignoreCase = true)) "video/mp4" else "image/png",
            sha256Hash = "testhash",
            dateTakenEpochMs = System.currentTimeMillis(),
            dateAddedEpochMs = System.currentTimeMillis(),
            width = 1080,
            height = 1920
        )
        val testResult = RuleClassifier.classify(dummyFile, effectiveRules)
        val nextPromptFolder = manualFolders.firstOrNull() ?: scannedFolders.firstOrNull()

        FoldersUiState(
            folders = folders,
            rules = effectiveRules,
            isScanning = isScanning,
            scanProgressText = scanProgress,
            testFilePath = testPath,
            testResult = testResult,
            ruleActionMessage = actionMsg,
            pendingTopicPromptFolder = nextPromptFolder
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), FoldersUiState())

    init {
        // Seed initial rules if empty
        viewModelScope.launch {
            if (ruleDao.getCount() == 0) {
                ruleDao.insertAll(RuleClassifier.DEFAULT_SEED_RULES)
                StructuredLogger.i("FoldersViewModel", "Seeded default classification rules")
            }
        }
    }

    fun onTestPathChanged(path: String) {
        _testFilePath.value = path
    }

    fun addSafFolder(treeUri: Uri) {
        try {
            val flags = Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_GRANT_WRITE_URI_PERMISSION
            context.contentResolver.takePersistableUriPermission(treeUri, flags)
        } catch (e: Exception) {
            StructuredLogger.w("FoldersViewModel", "Could not take persistable permission: ${e.message}")
        }

        viewModelScope.launch {
            val displayName = treeUri.lastPathSegment?.substringAfterLast(':')?.substringAfterLast('/')?.ifBlank { "Custom Folder" } ?: "Custom Folder"
            folderDao.insert(
                FolderEntity(
                    treeUri = treeUri.toString(),
                    displayName = displayName,
                    isRecursive = true
                )
            )
            StructuredLogger.i("FoldersViewModel", "Added SAF folder: $displayName")

            // Prompt to create a dedicated topic if destination is a Supergroup and no rule exists yet
            val prefs = preferencesDataSource.preferencesFlow.first()
            if (isSupergroupDestination(prefs)) {
                val existingRules = ruleDao.getActiveRulesOrdered().ifEmpty { RuleClassifier.DEFAULT_SEED_RULES }
                val hasDedicatedRule = existingRules.any { r ->
                    r.destinationTopic.equals(displayName, ignoreCase = true) ||
                        (r.pathPattern?.contains(displayName, ignoreCase = true) == true)
                }
                if (!hasDedicatedRule && _manualPromptFolders.value.none { it.equals(displayName, ignoreCase = true) }) {
                    _manualPromptFolders.value = _manualPromptFolders.value + displayName
                }
            }
        }
    }

    private fun isSupergroupDestination(prefs: UserPreferences): Boolean {
        val isUserAccount = prefs.activeConnectionMode.equals("USER_ACCOUNT", ignoreCase = true) ||
            prefs.activeConnectionMode.equals("MTPROTO_USER", ignoreCase = true)
        return if (isUserAccount) {
            prefs.mtprotoTargetChatId != 0L && prefs.mtprotoTargetType.equals("SUPERGROUP", ignoreCase = true)
        } else {
            prefs.supergroupChatId.isNotBlank()
        }
    }

    fun confirmCreateTopicForFolder(folderName: String) {
        viewModelScope.launch {
            try {
                val escaped = Regex.escape(folderName)
                addRuleInternal(
                    name = "Folder · $folderName",
                    pathPattern = "(?i).*$escaped.*",
                    filenamePattern = null,
                    mimePattern = null,
                    destinationTopic = folderName,
                    isEncrypted = false,
                    destinationType = DestinationType.TELEGRAM_TOPIC
                )
                reclassifyPendingItems()
                _ruleActionMessage.value = "Created topic & routing rule for '#$folderName'"
            } catch (e: Exception) {
                StructuredLogger.w("FoldersViewModel", "Error creating topic for folder '$folderName': ${e.message}")
                _ruleActionMessage.value = "Failed to create topic for '$folderName': ${e.message}"
            } finally {
                dismissCreateTopicForFolder(folderName)
            }
        }
    }

    fun dismissCreateTopicForFolder(folderName: String) {
        _manualPromptFolders.value = _manualPromptFolders.value.filterNot { it.equals(folderName, ignoreCase = true) }
        mediaBackupCoordinator.dismissNewFolder(folderName)
    }

    fun clearRuleActionMessage() {
        _ruleActionMessage.value = null
    }

    fun removeFolder(id: Long) {
        viewModelScope.launch { folderDao.deleteById(id) }
    }

    fun addRule(
        name: String,
        pathPattern: String?,
        filenamePattern: String?,
        mimePattern: String?,
        destinationTopic: String,
        isEncrypted: Boolean,
        destinationType: DestinationType = DestinationType.TELEGRAM_TOPIC
    ) {
        viewModelScope.launch {
            addRuleInternal(name, pathPattern, filenamePattern, mimePattern, destinationTopic, isEncrypted, destinationType)
            reclassifyPendingItems()
        }
    }

    private suspend fun addRuleInternal(
        name: String,
        pathPattern: String?,
        filenamePattern: String?,
        mimePattern: String?,
        destinationTopic: String,
        isEncrypted: Boolean,
        destinationType: DestinationType = DestinationType.TELEGRAM_TOPIC
    ) {
        val effectiveTopic = destinationTopic.trim().ifBlank { "Files" }
        val minPriority = uiState.value.rules.minOfOrNull { it.priority } ?: 10
        val priority = minOf(minPriority - 1, 5)
        ruleDao.insert(
            RuleEntity(
                priority = priority,
                name = name.trim(),
                pathPattern = pathPattern?.ifBlank { null },
                filenamePattern = filenamePattern?.ifBlank { null },
                mimeTypePattern = mimePattern?.ifBlank { null },
                destinationTopic = effectiveTopic,
                destinationType = destinationType,
                isEncrypted = isEncrypted
            )
        )

        ensureTopicCreatedInDestination(effectiveTopic)
    }

    private suspend fun ensureTopicCreatedInDestination(topicName: String) {
        if (topicName.isBlank() || topicName.equals("General", ignoreCase = true)) return
        try {
            val prefs = preferencesDataSource.preferencesFlow.first()
            val isUserAccount = prefs.activeConnectionMode.equals("USER_ACCOUNT", ignoreCase = true) ||
                prefs.activeConnectionMode.equals("MTPROTO_USER", ignoreCase = true)
            if (isUserAccount) {
                val targetChatId = prefs.mtprotoTargetChatId
                if (targetChatId != 0L && prefs.mtprotoTargetType.equals("SUPERGROUP", ignoreCase = true)) {
                    tdlibChannelResolver.getOrCreateTopic(targetChatId, topicName)
                }
            } else {
                val cleanChatId = TelegramChatIdHelper.sanitizeChatId(prefs.supergroupChatId)
                if (cleanChatId.isNotBlank() && topicCacheDao.getTopic(topicName, cleanChatId) == null) {
                    val bot = botPoolManager.getAvailableBot()
                    if (bot != null) {
                        val res = apiClient.createForumTopic(bot.token, cleanChatId, topicName)
                        if (res is AppResult.Success) {
                            topicCacheDao.insertOrUpdate(
                                TopicCacheEntity(
                                    topicName = topicName,
                                    messageThreadId = res.data.messageThreadId,
                                    supergroupId = cleanChatId
                                )
                            )
                        }
                    }
                }
            }
        } catch (e: Exception) {
            StructuredLogger.w("FoldersViewModel", "Auto-topic creation notice for '$topicName': ${e.message}")
        }
    }

    private suspend fun reclassifyPendingItems() {
        val rules = ruleDao.getActiveRulesOrdered().ifEmpty { RuleClassifier.DEFAULT_SEED_RULES }
        val prefs = preferencesDataSource.preferencesFlow.first()
        val pendingItems = queueDao.getPendingItems(500)
        for (pending in pendingItems) {
            val mf = mediaFileDao.getById(pending.mediaFileId) ?: continue
            val classified = RuleClassifier.classify(mf, rules)
            if (mf.destinationTopic != classified.destinationTopic) {
                mediaFileDao.update(mf.copy(destinationTopic = classified.destinationTopic))
            }
            if (pending.destinationTopic != classified.destinationTopic) {
                queueDao.update(
                    pending.copy(
                        destinationTopic = classified.destinationTopic,
                        isEncrypted = classified.isEncrypted || prefs.globalEncryptionEnabled
                    )
                )
            }
        }
    }

    fun exportRulesToUri(uri: Uri, format: RuleFormat) {
        viewModelScope.launch {
            try {
                val rules = ruleDao.getActiveRulesOrdered().ifEmpty { uiState.value.rules }
                val content = when (format) {
                    RuleFormat.JSON -> RulePortability.exportToJson(rules)
                    RuleFormat.CSV -> RulePortability.exportToCsv(rules)
                }
                withContext(Dispatchers.IO) {
                    context.contentResolver.openOutputStream(uri)?.use { out ->
                        out.write(content.toByteArray(Charsets.UTF_8))
                    } ?: throw IllegalStateException("Cannot open destination file for writing")
                }
                _ruleActionMessage.value = "Exported ${rules.size} rules (${format.name})"
                StructuredLogger.i("FoldersViewModel", "Exported ${rules.size} rules as ${format.name}")
            } catch (e: Exception) {
                StructuredLogger.e("FoldersViewModel", "Failed to export rules: ${e.message}", e)
                _ruleActionMessage.value = "Export failed: ${e.localizedMessage ?: e.message}"
            }
        }
    }

    fun importRulesFromUri(uri: Uri) {
        viewModelScope.launch {
            try {
                val raw = withContext(Dispatchers.IO) {
                    context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
                        ?: throw IllegalStateException("Cannot open selected file")
                }
                val fileName = uri.lastPathSegment.orEmpty().lowercase()
                val hint = when {
                    fileName.endsWith(".json") -> RuleFormat.JSON
                    fileName.endsWith(".csv") -> RuleFormat.CSV
                    else -> null
                }
                val imported = RulePortability.importRules(raw, hint)
                if (imported.isEmpty()) {
                    _ruleActionMessage.value = "No valid rules found in selected file"
                    return@launch
                }

                val existing = ruleDao.getActiveRulesOrdered()
                val existingKeys = existing.map { "${it.name.lowercase()}|${it.destinationTopic.lowercase()}" }.toSet()
                val toInsert = imported.filter {
                    "${it.name.lowercase()}|${it.destinationTopic.lowercase()}" !in existingKeys
                }

                if (toInsert.isNotEmpty()) {
                    ruleDao.insertAll(toInsert)
                    reclassifyPendingItems()
                    for (rule in toInsert) {
                        ensureTopicCreatedInDestination(rule.destinationTopic)
                    }
                }
                val skipped = imported.size - toInsert.size
                _ruleActionMessage.value = if (skipped > 0) {
                    "Imported ${toInsert.size} rules ($skipped duplicates skipped)"
                } else {
                    "Imported ${toInsert.size} rules"
                }
                StructuredLogger.i("FoldersViewModel", "Imported ${toInsert.size} rules ($skipped skipped)")
            } catch (e: Exception) {
                StructuredLogger.e("FoldersViewModel", "Failed to import rules: ${e.message}", e)
                _ruleActionMessage.value = "Import failed: ${e.localizedMessage ?: e.message}"
            }
        }
    }

    fun syncAllRuleTopics() {
        viewModelScope.launch {
            try {
                val prefs = preferencesDataSource.preferencesFlow.first()
                val targetChatId = prefs.mtprotoTargetChatId
                if (targetChatId != 0L) {
                    tdlibChannelResolver.createRuleTopics(targetChatId)
                }
            } catch (e: Exception) {
                com.televault.core.common.util.StructuredLogger.w("FoldersViewModel", "Failed to sync rule topics: ${e.message}")
            }
        }
    }

    fun deleteRule(id: Long) {
        viewModelScope.launch {
            ruleDao.deleteById(id)
            reclassifyPendingItems()
        }
    }

    fun onPermissionDenied() {
        _scanProgressText.value = "Storage permission is required to scan media. Please grant access in device settings."
    }

    fun runScan() {
        if (_isScanning.value) return
        _isScanning.value = true
        _scanProgressText.value = "Scanning media storage and folders..."

        viewModelScope.launch {
            try {
                val enqueuedCount = mediaBackupCoordinator.scanAndEnqueueNewMedia(forceUpload = true) { scanned, newCount ->
                    _scanProgressText.value = "Scanned $scanned files ($newCount new discovered)..."
                }

                val pendingCount = queueDao.getPendingCount()
                _scanProgressText.value = when {
                    enqueuedCount > 0 -> "Scan complete: $enqueuedCount new file${if (enqueuedCount == 1) "" else "s"} queued for backup."
                    pendingCount > 0 -> "Scan complete: Upload active for $pendingCount pending file${if (pendingCount == 1) "" else "s"}."
                    else -> "Scan complete: All files are up to date."
                }
                StructuredLogger.i("FoldersViewModel", "Scan completed. Enqueued: $enqueuedCount, Total pending: $pendingCount")
            } catch (e: Exception) {
                StructuredLogger.e("FoldersViewModel", "Scan error: ${e.message}", e)
                _scanProgressText.value = "Scan error: ${e.localizedMessage ?: e.message}"
            } finally {
                _isScanning.value = false
            }
        }
    }
}
