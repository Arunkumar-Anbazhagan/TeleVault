package com.televault.feature.backups

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.televault.core.common.util.StructuredLogger
import com.televault.core.data.database.dao.BackupDao
import com.televault.core.data.database.entity.BackupRecordEntity
import com.televault.core.data.datastore.TeleVaultPreferencesDataSource
import com.televault.core.work.scheduler.WorkScheduler
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import org.json.JSONObject
import java.io.File
import javax.inject.Inject

data class BackupsUiState(
    val backups: List<BackupRecordEntity> = emptyList(),
    val latestPinnedBackup: BackupRecordEntity? = null,
    val supergroupId: String = "",
    val statusMessage: String? = null
)

@HiltViewModel
class BackupsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val backupDao: BackupDao,
    private val workScheduler: WorkScheduler,
    private val preferencesDataSource: TeleVaultPreferencesDataSource
) : ViewModel() {

    private val _statusMessage = MutableStateFlow<String?>(null)

    val uiState: StateFlow<BackupsUiState> = combine(
        backupDao.getAllFlow(),
        preferencesDataSource.preferencesFlow,
        _statusMessage
    ) { backups, prefs, statusMsg ->
        val pinned = backups.firstOrNull { it.isPinned }
        BackupsUiState(
            backups = backups,
            latestPinnedBackup = pinned,
            supergroupId = prefs.supergroupChatId,
            statusMessage = statusMsg
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BackupsUiState())

    fun triggerInstantBackup() {
        _statusMessage.value = "Starting instant backup..."
        workScheduler.triggerInstantBackup()
        viewModelScope.launch {
            _statusMessage.value = "Backup task enqueued. Checking progress..."
        }
    }

    fun exportSettings(stripTokens: Boolean = true): String {
        return try {
            val prefs = uiState.value
            val json = JSONObject().apply {
                put("supergroupChatId", prefs.supergroupId)
                put("tokensStripped", stripTokens)
                put("exportedAt", System.currentTimeMillis())
            }
            json.toString(2)
        } catch (e: Exception) {
            "{}"
        }
    }
}
