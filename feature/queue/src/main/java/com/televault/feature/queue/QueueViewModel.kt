package com.televault.feature.queue

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.televault.core.common.model.UploadStatus
import com.televault.core.data.database.dao.MediaFileDao
import com.televault.core.data.database.dao.QueueDao
import com.televault.core.data.database.entity.MediaFileEntity
import com.televault.core.data.database.entity.QueueItemEntity
import com.televault.core.work.engine.MultiBotUploadEngine
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class QueueItemWithMedia(
    val queueItem: QueueItemEntity,
    val mediaFile: MediaFileEntity?
)

data class QueueUiState(
    val items: List<QueueItemWithMedia> = emptyList(),
    val selectedFilter: UploadStatus? = null, // null = All
    val isEnginePaused: Boolean = false
)

@HiltViewModel
class QueueViewModel @Inject constructor(
    private val queueDao: QueueDao,
    private val mediaFileDao: MediaFileDao,
    private val uploadEngine: MultiBotUploadEngine
) : ViewModel() {

    private val _selectedFilter = MutableStateFlow<UploadStatus?>(null)

    val uiState: StateFlow<QueueUiState> = combine(
        queueDao.getAllFlow(),
        mediaFileDao.getAllFlow(),
        _selectedFilter,
        uploadEngine.progressFlow
    ) { queueItems, mediaFiles, filter, engineProgress ->
        val mediaMap = mediaFiles.associateBy { it.id }
        val filtered = if (filter == null) {
            queueItems
        } else {
            queueItems.filter { it.status == filter }
        }

        val itemsWithMedia = filtered.map { item ->
            QueueItemWithMedia(
                queueItem = item,
                mediaFile = mediaMap[item.mediaFileId]
            )
        }

        QueueUiState(
            items = itemsWithMedia,
            selectedFilter = filter,
            isEnginePaused = engineProgress.isPaused
        )
    }.flowOn(kotlinx.coroutines.Dispatchers.Default)
    .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), QueueUiState())

    fun setFilter(status: UploadStatus?) {
        _selectedFilter.value = status
    }

    fun retryAllFailed() {
        viewModelScope.launch { queueDao.retryAllFailed() }
    }

    fun retryItem(id: Long) {
        viewModelScope.launch { queueDao.retryItem(id) }
    }

    fun clearCompleted() {
        viewModelScope.launch { queueDao.clearCompleted() }
    }

    fun pauseAll() {
        uploadEngine.pause()
    }

    fun resumeAll() {
        uploadEngine.resume()
    }

    fun deleteItem(id: Long) {
        viewModelScope.launch { queueDao.deleteById(id) }
    }
}
