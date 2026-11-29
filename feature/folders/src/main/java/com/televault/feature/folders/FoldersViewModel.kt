package com.televault.feature.folders

import android.content.Context
import android.content.Intent
import android.net.Uri
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.televault.core.classifier.ClassificationResult
import com.televault.core.classifier.RuleClassifier
import com.televault.core.common.model.DestinationType
import com.televault.core.common.util.StructuredLogger
import com.televault.core.data.database.dao.FolderDao
import com.televault.core.data.database.dao.MediaFileDao
import com.televault.core.data.database.dao.QueueDao
import com.televault.core.data.database.dao.RuleDao
import com.televault.core.data.database.entity.FolderEntity
import com.televault.core.data.database.entity.MediaFileEntity
import com.televault.core.data.database.entity.QueueItemEntity
import com.televault.core.data.database.entity.RuleEntity
import com.televault.core.work.backup.MediaBackupCoordinator
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import com.televault.core.data.datastore.TeleVaultPreferencesDataSource
import com.televault.core.telegram.tdlib.TdlibChannelResolver
import kotlinx.coroutines.flow.first
import javax.inject.Inject

data class FoldersUiState(
    val folders: List<FolderEntity> = emptyList(),
    val rules: List<RuleEntity> = emptyList(),
    val isScanning: Boolean = false,
    val scanProgressText: String = "",
    val testFilePath: String = "DCIM/Screenshots/Screenshot_20261012_test.png",
    val testResult: ClassificationResult? = null
)

@HiltViewModel
class FoldersViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val folderDao: FolderDao,
    private val ruleDao: RuleDao,
    private val queueDao: QueueDao,
    private val mediaBackupCoordinator: MediaBackupCoordinator,
    private val preferencesDataSource: TeleVaultPreferencesDataSource,
    private val tdlibChannelResolver: TdlibChannelResolver
) : ViewModel() {

    private val _testFilePath = MutableStateFlow("DCIM/Screenshots/Screenshot_20261012_test.png")
    private val _isScanning = MutableStateFlow(false)
    private val _scanProgressText = MutableStateFlow("")

    val uiState: StateFlow<FoldersUiState> = combine(
        folderDao.getAllFlow(),
        ruleDao.getAllFlow(),
        _testFilePath,
        _isScanning,
        _scanProgressText
    ) { folders, rules, testPath, isScanning, scanProgress ->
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

        FoldersUiState(
            folders = folders,
            rules = effectiveRules,
            isScanning = isScanning,
            scanProgressText = scanProgress,
            testFilePath = testPath,
            testResult = testResult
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
            val displayName = treeUri.lastPathSegment?.substringAfterLast(':') ?: "Custom Folder"
            folderDao.insert(
                FolderEntity(
                    treeUri = treeUri.toString(),
                    displayName = displayName,
                    isRecursive = true
                )
            )
            StructuredLogger.i("FoldersViewModel", "Added SAF folder: $displayName")
        }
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
            val effectiveTopic = destinationTopic.ifBlank { "General" }
            val priority = (uiState.value.rules.maxOfOrNull { it.priority } ?: 0) + 10
            ruleDao.insert(
                RuleEntity(
                    priority = priority,
                    name = name,
                    pathPattern = pathPattern?.ifBlank { null },
                    filenamePattern = filenamePattern?.ifBlank { null },
                    mimeTypePattern = mimePattern?.ifBlank { null },
                    destinationTopic = effectiveTopic,
                    destinationType = destinationType,
                    isEncrypted = isEncrypted
                )
            )

            // If a Telegram group is linked, automatically create the topic for this new rule
            try {
                val prefs = preferencesDataSource.preferencesFlow.first()
                val targetChatId = prefs.mtprotoTargetChatId
                if (targetChatId != 0L && !effectiveTopic.equals("General", ignoreCase = true)) {
                    tdlibChannelResolver.getOrCreateTopic(targetChatId, effectiveTopic)
                }
            } catch (e: Exception) {
                com.televault.core.common.util.StructuredLogger.w("FoldersViewModel", "Auto-topic creation notice for '$effectiveTopic': ${e.message}")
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
        viewModelScope.launch { ruleDao.deleteById(id) }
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
