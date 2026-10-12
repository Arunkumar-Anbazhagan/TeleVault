package com.televault.feature.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.televault.core.common.model.UploadStatus
import com.televault.core.data.database.dao.BotDao
import com.televault.core.data.database.dao.MediaFileDao
import com.televault.core.data.database.dao.QueueDao
import com.televault.core.data.database.entity.BotEntity
import com.televault.core.data.datastore.TeleVaultPreferencesDataSource
import com.televault.core.work.engine.MultiBotUploadEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class DashboardUiState(
    val pendingCount: Int = 0,
    val uploadingCount: Int = 0,
    val doneCount: Int = 0,
    val failedCount: Int = 0,
    val totalMediaCount: Int = 0,
    val uploadedBytes: Long = 0L,
    val isEngineRunning: Boolean = false,
    val isEnginePaused: Boolean = false,
    val currentFileName: String = "",
    val activeBots: List<BotEntity> = emptyList(),
    val isDryRunMode: Boolean = false,
    val activeConnectionMode: String = "BOT_POOL",
    val mtprotoTargetTitle: String = "Saved Messages"
)

private data class QueueCounts(
    val pending: Int,
    val uploading: Int,
    val done: Int,
    val failed: Int
)

private data class MediaStats(
    val totalCount: Int,
    val uploadedBytes: Long
)

@HiltViewModel
class DashboardViewModel @Inject constructor(
    private val queueDao: QueueDao,
    private val mediaFileDao: MediaFileDao,
    private val botDao: BotDao,
    private val uploadEngine: MultiBotUploadEngine,
    private val preferencesDataSource: TeleVaultPreferencesDataSource
) : ViewModel() {

    private val queueCountsFlow = combine(
        queueDao.getCountByStatusFlow(UploadStatus.PENDING),
        queueDao.getCountByStatusFlow(UploadStatus.UPLOADING),
        queueDao.getCountByStatusFlow(UploadStatus.DONE),
        queueDao.getCountByStatusFlow(UploadStatus.FAILED)
    ) { pending, uploading, done, failed ->
        QueueCounts(pending, uploading, done, failed)
    }

    private val mediaStatsFlow = combine(
        mediaFileDao.getTotalCountFlow(),
        mediaFileDao.getUploadedBytesFlow()
    ) { total, bytes ->
        MediaStats(total, bytes ?: 0L)
    }

    val uiState: StateFlow<DashboardUiState> = combine(
        queueCountsFlow,
        mediaStatsFlow,
        botDao.getAllFlow(),
        preferencesDataSource.preferencesFlow,
        uploadEngine.progressFlow
    ) { queueCounts, mediaStats, bots, prefs, engineProgress ->
        DashboardUiState(
            pendingCount = queueCounts.pending,
            uploadingCount = queueCounts.uploading,
            doneCount = queueCounts.done,
            failedCount = queueCounts.failed,
            totalMediaCount = mediaStats.totalCount,
            uploadedBytes = mediaStats.uploadedBytes,
            isEngineRunning = engineProgress.isRunning,
            isEnginePaused = engineProgress.isPaused,
            currentFileName = engineProgress.currentFileName,
            activeBots = bots,
            isDryRunMode = prefs.dryRunMode,
            activeConnectionMode = prefs.activeConnectionMode,
            mtprotoTargetTitle = prefs.mtprotoTargetTitle
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DashboardUiState())

    fun togglePauseResume() {
        if (uiState.value.isEnginePaused) {
            uploadEngine.resume()
        } else {
            uploadEngine.pause()
        }
    }

    fun startEngine() {
        uploadEngine.start()
    }

    fun toggleDryRunMode() {
        val next = !uiState.value.isDryRunMode
        viewModelScope.launch {
            preferencesDataSource.setDryRunMode(next)
        }
    }
}
