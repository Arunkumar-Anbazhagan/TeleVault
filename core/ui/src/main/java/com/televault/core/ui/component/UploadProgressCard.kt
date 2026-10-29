package com.televault.core.ui.component

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.televault.core.common.model.UploadStatus
import com.televault.core.ui.theme.BorderSubtle
import com.televault.core.ui.theme.CardShape
import com.televault.core.ui.theme.ObsidianSurfaceElevated
import com.televault.core.ui.theme.TeleVaultDimens
import com.televault.core.ui.theme.semanticColors

@Composable
fun UploadProgressCard(
    title: String,
    destinationTopic: String,
    status: UploadStatus,
    fileSizeText: String?,
    progressFraction: Float,
    isEncrypted: Boolean = false,
    speedText: String? = null,
    etaText: String? = null,
    errorMessage: String? = null,
    attempts: Int = 0,
    onPause: (() -> Unit)? = null,
    onResume: (() -> Unit)? = null,
    onRetry: (() -> Unit)? = null,
    onCancel: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    val animatedProgress by animateFloatAsState(
        targetValue = progressFraction.coerceIn(0f, 1f),
        animationSpec = tween(durationMillis = 300),
        label = "animatedProgress"
    )

    val statusColor = when (status) {
        UploadStatus.PENDING -> MaterialTheme.colorScheme.secondary
        UploadStatus.UPLOADING -> MaterialTheme.colorScheme.primary
        UploadStatus.DONE -> MaterialTheme.semanticColors.success
        UploadStatus.FAILED -> MaterialTheme.semanticColors.error
        UploadStatus.PAUSED -> MaterialTheme.semanticColors.warning
        UploadStatus.SKIPPED -> MaterialTheme.colorScheme.outline
    }

    Card(
        modifier = modifier
            .fillMaxWidth()
            .border(TeleVaultDimens.BorderThin, BorderSubtle, CardShape),
        shape = CardShape,
        colors = CardDefaults.cardColors(containerColor = ObsidianSurfaceElevated)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(TeleVaultDimens.Space16)
        ) {
            // Header Row: Title & Action / Status
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(modifier = Modifier.weight(1f).padding(end = TeleVaultDimens.Space8)) {
                    Text(
                        text = title,
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )

                    Spacer(modifier = Modifier.height(2.dp))

                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = "#$destinationTopic",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }

                        if (!fileSizeText.isNullOrBlank()) {
                            Spacer(modifier = Modifier.width(TeleVaultDimens.Space8))
                            Text(
                                text = fileSizeText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }

                        if (isEncrypted) {
                            Spacer(modifier = Modifier.width(TeleVaultDimens.Space8))
                            Icon(
                                imageVector = Icons.Default.Lock,
                                contentDescription = "Encrypted",
                                tint = MaterialTheme.semanticColors.warning,
                                modifier = Modifier.size(13.dp)
                            )
                        }
                    }
                }

                // Status Badge & Action buttons
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Surface(
                        shape = RoundedCornerShape(8.dp),
                        color = statusColor.copy(alpha = 0.15f)
                    ) {
                        Text(
                            text = status.name,
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = statusColor,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 4.dp)
                        )
                    }

                    if (status == UploadStatus.UPLOADING && onPause != null) {
                        IconButton(onClick = onPause) {
                            Icon(
                                imageVector = Icons.Default.Pause,
                                contentDescription = "Pause",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else if (status == UploadStatus.PAUSED && onResume != null) {
                        IconButton(onClick = onResume) {
                            Icon(
                                imageVector = Icons.Default.PlayArrow,
                                contentDescription = "Resume",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    } else if (status == UploadStatus.FAILED && onRetry != null) {
                        IconButton(onClick = onRetry) {
                            Icon(
                                imageVector = Icons.Default.Refresh,
                                contentDescription = "Retry",
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(18.dp)
                            )
                        }
                    }

                    if (onCancel != null && status != UploadStatus.DONE) {
                        IconButton(onClick = onCancel) {
                            Icon(
                                imageVector = Icons.Default.Close,
                                contentDescription = "Cancel",
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // Progress Indicator when Uploading
            if (status == UploadStatus.UPLOADING || status == UploadStatus.PAUSED) {
                Spacer(modifier = Modifier.height(TeleVaultDimens.Space12))
                LinearProgressIndicator(
                    progress = { animatedProgress },
                    modifier = Modifier
                        .fillMaxWidth()
                        .height(6.dp)
                        .clip(CircleShape),
                    color = if (status == UploadStatus.PAUSED) MaterialTheme.semanticColors.warning else MaterialTheme.colorScheme.primary,
                    trackColor = MaterialTheme.colorScheme.surfaceVariant
                )

                // Optional Speed & ETA row (computed in UI)
                if (!speedText.isNullOrBlank() || !etaText.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(4.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        if (!speedText.isNullOrBlank()) {
                            Text(
                                text = speedText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        if (!etaText.isNullOrBlank()) {
                            Text(
                                text = etaText,
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }

            // Error Message (if any)
            if (!errorMessage.isNullOrBlank()) {
                Spacer(modifier = Modifier.height(TeleVaultDimens.Space8))
                Text(
                    text = "Error: $errorMessage" + if (attempts > 0) " (Attempt $attempts)" else "",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.semanticColors.error,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
    }
}
