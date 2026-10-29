package com.televault.feature.queue

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.QueueMusic
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.DeleteSweep
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilterChip
import androidx.compose.material3.FilterChipDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.televault.core.common.model.UploadStatus
import com.televault.core.common.util.CaptionBuilder
import com.televault.core.ui.component.EmptyState
import com.televault.core.ui.component.TeleVaultTopBar
import com.televault.core.ui.component.UploadProgressCard
import com.televault.core.ui.theme.BorderSubtle
import com.televault.core.ui.theme.CardShape
import com.televault.core.ui.theme.TeleVaultDimens
import com.televault.core.ui.theme.VioletPrimary
import com.televault.core.ui.theme.semanticColors
import java.util.Locale

@Composable
fun QueueScreen(
    viewModel: QueueViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()

    val pendingCount = remember(uiState.items) { uiState.items.count { it.queueItem.status == UploadStatus.PENDING } }
    val uploadingCount = remember(uiState.items) { uiState.items.count { it.queueItem.status == UploadStatus.UPLOADING } }
    val doneCount = remember(uiState.items) { uiState.items.count { it.queueItem.status == UploadStatus.DONE } }
    val failedCount = remember(uiState.items) { uiState.items.count { it.queueItem.status == UploadStatus.FAILED } }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // Edge-to-edge TopBar
            TeleVaultTopBar(
                title = "Upload Queue",
                subtitle = when {
                    uiState.isEnginePaused -> "Engine Paused · ${uiState.items.size} tasks"
                    uploadingCount > 0 -> "Transferring $uploadingCount files in parallel"
                    else -> "${uiState.items.size} tasks in queue"
                }
            )

            // Global Action Controls Bar
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = TeleVaultDimens.Space16, vertical = TeleVaultDimens.Space4),
                horizontalArrangement = Arrangement.spacedBy(TeleVaultDimens.Space8)
            ) {
                // Pause / Resume All Button
                Button(
                    onClick = {
                        if (uiState.isEnginePaused) viewModel.resumeAll() else viewModel.pauseAll()
                    },
                    shape = CardShape,
                    colors = ButtonDefaults.buttonColors(
                        containerColor = if (uiState.isEnginePaused) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant,
                        contentColor = if (uiState.isEnginePaused) Color.White else MaterialTheme.colorScheme.onSurface
                    ),
                    modifier = Modifier.weight(1.2f)
                ) {
                    Icon(
                        imageVector = if (uiState.isEnginePaused) Icons.Default.PlayArrow else Icons.Default.Pause,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(TeleVaultDimens.Space4))
                    Text(
                        text = if (uiState.isEnginePaused) "Resume" else "Pause",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                // Retry Failed Button
                OutlinedButton(
                    onClick = viewModel::retryAllFailed,
                    enabled = failedCount > 0,
                    shape = CardShape,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.Refresh,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(TeleVaultDimens.Space4))
                    Text(
                        text = if (failedCount > 0) "Retry ($failedCount)" else "Retry",
                        style = MaterialTheme.typography.labelLarge
                    )
                }

                // Clear Done Button
                OutlinedButton(
                    onClick = viewModel::clearCompleted,
                    enabled = doneCount > 0,
                    shape = CardShape,
                    modifier = Modifier.weight(1f)
                ) {
                    Icon(
                        imageVector = Icons.Default.DeleteSweep,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp)
                    )
                    Spacer(modifier = Modifier.width(TeleVaultDimens.Space4))
                    Text(
                        text = "Clear",
                        style = MaterialTheme.typography.labelLarge
                    )
                }
            }

            // Status Filter Chips Row
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .horizontalScroll(rememberScrollState())
                    .padding(horizontal = TeleVaultDimens.Space16, vertical = TeleVaultDimens.Space8),
                horizontalArrangement = Arrangement.spacedBy(TeleVaultDimens.Space8)
            ) {
                val filters = listOf(
                    null to "All (${uiState.items.size})",
                    UploadStatus.UPLOADING to "Uploading ($uploadingCount)",
                    UploadStatus.PENDING to "Pending ($pendingCount)",
                    UploadStatus.DONE to "Done ($doneCount)",
                    UploadStatus.FAILED to "Failed ($failedCount)"
                )

                filters.forEach { (status, label) ->
                    val isSelected = uiState.selectedFilter == status

                    FilterChip(
                        selected = isSelected,
                        onClick = { viewModel.setFilter(status) },
                        label = {
                            Text(
                                text = label,
                                fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Medium
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        colors = FilterChipDefaults.filterChipColors(
                            selectedContainerColor = MaterialTheme.colorScheme.primaryContainer,
                            selectedLabelColor = MaterialTheme.colorScheme.onPrimaryContainer,
                            containerColor = MaterialTheme.colorScheme.surfaceVariant,
                            labelColor = MaterialTheme.colorScheme.onSurfaceVariant
                        ),
                        border = FilterChipDefaults.filterChipBorder(
                            enabled = true,
                            selected = isSelected,
                            borderColor = if (isSelected) VioletPrimary else BorderSubtle
                        )
                    )
                }
            }

            // Queue Content List
            if (uiState.items.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(TeleVaultDimens.Space24),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyState(
                        icon = Icons.Default.HourglassEmpty,
                        title = if (uiState.selectedFilter == null) "Queue is Empty" else "No ${uiState.selectedFilter?.name} Tasks",
                        description = if (uiState.selectedFilter == null) {
                            "Files auto-detected by the media observer or manually queued will appear here with live speed and progress."
                        } else {
                            "There are no items currently matching the selected filter."
                        }
                    )
                }
            } else {
                LazyColumn(
                    contentPadding = PaddingValues(
                        start = TeleVaultDimens.Space16,
                        end = TeleVaultDimens.Space16,
                        top = TeleVaultDimens.Space8,
                        bottom = TeleVaultDimens.Space32
                    ),
                    verticalArrangement = Arrangement.spacedBy(TeleVaultDimens.Space12),
                    modifier = Modifier.fillMaxSize()
                ) {
                    items(uiState.items, key = { it.queueItem.id }) { item ->
                        val task = item.queueItem
                        val media = item.mediaFile
                        val isUploading = task.status == UploadStatus.UPLOADING

                        // Sample speed and ETA in the UI layer
                        val (speedText, etaText) = rememberTransferMetrics(
                            taskId = task.id,
                            progressPercent = task.progressPercent,
                            fileSizeBytes = media?.fileSizeBytes,
                            isUploading = isUploading
                        )

                        UploadProgressCard(
                            title = media?.fileName ?: "File #${task.mediaFileId.take(8)}",
                            destinationTopic = task.destinationTopic,
                            status = task.status,
                            fileSizeText = media?.fileSizeBytes?.let { CaptionBuilder.formatFileSize(it) },
                            progressFraction = task.progressPercent / 100f,
                            isEncrypted = task.isEncrypted,
                            speedText = speedText,
                            etaText = etaText,
                            errorMessage = task.lastError,
                            attempts = task.attempts,
                            onPause = if (isUploading) ({ viewModel.pauseAll() }) else null,
                            onResume = if (task.status == UploadStatus.PAUSED) ({ viewModel.resumeAll() }) else null,
                            onRetry = if (task.status == UploadStatus.FAILED) ({ viewModel.retryItem(task.id) }) else null,
                            onCancel = { viewModel.deleteItem(task.id) },
                            modifier = Modifier.animateItem()
                        )
                    }
                }
            }
        }
    }
}

/**
 * UI-layer sliding-window transfer speed and ETA calculator.
 * Computes metrics dynamically without modifying any core workers, ViewModels, or TDLib code.
 */
@Composable
private fun rememberTransferMetrics(
    taskId: Long,
    progressPercent: Int,
    fileSizeBytes: Long?,
    isUploading: Boolean
): Pair<String?, String?> {
    if (!isUploading || fileSizeBytes == null || fileSizeBytes <= 0L || progressPercent <= 0) {
        return Pair(null, null)
    }

    var lastProgress by remember(taskId) { mutableStateOf(progressPercent) }
    var lastTimeMs by remember(taskId) { mutableStateOf(System.currentTimeMillis()) }
    var speedText by remember(taskId) { mutableStateOf<String?>(null) }
    var etaText by remember(taskId) { mutableStateOf<String?>(null) }

    LaunchedEffect(progressPercent) {
        val now = System.currentTimeMillis()
        val dt = (now - lastTimeMs) / 1000.0
        val dp = progressPercent - lastProgress

        if (dt >= 0.8 && dp > 0) {
            val bytesUploadedInInterval = (dp / 100.0) * fileSizeBytes
            val speedBytesSec = bytesUploadedInInterval / dt
            val remainingBytes = fileSizeBytes * (1.0 - (progressPercent / 100.0))

            if (speedBytesSec > 1024) {
                val speedMb = speedBytesSec / (1024.0 * 1024.0)
                speedText = if (speedMb >= 1.0) {
                    String.format(Locale.US, "%.1f MB/s", speedMb)
                } else {
                    String.format(Locale.US, "%.0f KB/s", speedBytesSec / 1024.0)
                }

                val etaSec = (remainingBytes / speedBytesSec).toLong()
                etaText = if (etaSec > 3600) {
                    "${etaSec / 3600}h ${(etaSec % 3600) / 60}m remaining"
                } else if (etaSec > 60) {
                    "${etaSec / 60}m ${etaSec % 60}s remaining"
                } else {
                    "${etaSec}s remaining"
                }
            }
            lastProgress = progressPercent
            lastTimeMs = now
        }
    }

    return Pair(speedText, etaText)
}
