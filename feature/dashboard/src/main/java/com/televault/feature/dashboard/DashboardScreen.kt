package com.televault.feature.dashboard

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.HourglassEmpty
import androidx.compose.material.icons.filled.Pause
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.televault.core.common.model.BotStatus
import com.televault.core.common.util.CaptionBuilder
import com.televault.core.ui.component.TeleVaultTopBar
import com.televault.core.ui.theme.BorderHighlight
import com.televault.core.ui.theme.BorderSubtle
import com.televault.core.ui.theme.CardShape
import com.televault.core.ui.theme.CyanSecondary
import com.televault.core.ui.theme.ObsidianBlack
import com.televault.core.ui.theme.ObsidianSurface
import com.televault.core.ui.theme.ObsidianSurfaceElevated
import com.televault.core.ui.theme.ObsidianSurfaceHigh
import com.televault.core.ui.theme.TeleVaultDimens
import com.televault.core.ui.theme.TeleVaultGradients
import com.televault.core.ui.theme.VioletPrimary
import com.televault.core.ui.theme.semanticColors
import com.televault.core.ui.util.springPressFeedback

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun DashboardScreen(
    onNavigateToQueue: () -> Unit,
    onNavigateToBots: () -> Unit,
    onNavigateToFolders: () -> Unit,
    onNavigateToBackups: () -> Unit = {},
    viewModel: DashboardViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val scrollState = rememberScrollState()

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // TopBar with Dry-Run toggle action
            TeleVaultTopBar(
                title = "TeleVault",
                subtitle = when {
                    uiState.isDryRunMode -> "Dry-Run Simulation Active"
                    uiState.activeConnectionMode == "USER_ACCOUNT" -> "MTProto Unlimited Cloud Active"
                    else -> "Multi-Bot Live Cloud Active"
                },
                actions = {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier
                            .clip(RoundedCornerShape(20.dp))
                            .background(MaterialTheme.colorScheme.surfaceVariant)
                            .padding(horizontal = TeleVaultDimens.Space8, vertical = 2.dp)
                    ) {
                        Text(
                            text = "Dry-Run",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.Bold,
                            color = if (uiState.isDryRunMode) MaterialTheme.semanticColors.warning else MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.width(TeleVaultDimens.Space4))
                        Switch(
                            checked = uiState.isDryRunMode,
                            onCheckedChange = { viewModel.toggleDryRunMode() },
                            colors = SwitchDefaults.colors(
                                checkedThumbColor = Color.White,
                                checkedTrackColor = MaterialTheme.semanticColors.warning,
                                uncheckedThumbColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                uncheckedTrackColor = Color.Transparent
                            ),
                            modifier = Modifier.size(width = 36.dp, height = 24.dp)
                        )
                    }
                }
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(horizontal = TeleVaultDimens.Space16, vertical = TeleVaultDimens.Space8)
            ) {
                // 1. Hero Upload Status Card
                val totalQueue = uiState.pendingCount + uiState.uploadingCount + uiState.doneCount + uiState.failedCount
                val progressRatio = if (totalQueue > 0) uiState.doneCount.toFloat() / totalQueue else 0f
                val animatedRatio by animateFloatAsState(
                    targetValue = progressRatio,
                    animationSpec = tween(durationMillis = 400),
                    label = "dashboardHeroRatio"
                )

                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CardShape)
                        .background(ObsidianSurfaceElevated)
                        .border(TeleVaultDimens.BorderThin, BorderHighlight, CardShape)
                        .padding(TeleVaultDimens.Space20)
                ) {
                    Column {
                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                modifier = Modifier.weight(1f).padding(end = TeleVaultDimens.Space12)
                            ) {
                                Surface(
                                    shape = CircleShape,
                                    color = if (uiState.isEngineRunning && !uiState.isEnginePaused) VioletPrimary.copy(alpha = 0.2f) else MaterialTheme.colorScheme.surfaceVariant,
                                    modifier = Modifier.size(48.dp)
                                ) {
                                    Box(contentAlignment = Alignment.Center) {
                                        Icon(
                                            imageVector = if (uiState.isEngineRunning && !uiState.isEnginePaused) Icons.Default.CloudUpload else Icons.Default.CloudDone,
                                            contentDescription = null,
                                            modifier = Modifier.size(26.dp),
                                            tint = if (uiState.isEngineRunning && !uiState.isEnginePaused) VioletPrimary else MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.width(TeleVaultDimens.Space12))

                                Column {
                                    Text(
                                        text = when {
                                            uiState.isEnginePaused -> "Engine Paused"
                                            uiState.isEngineRunning -> "Uploading in Parallel"
                                            else -> "Engine Idle"
                                        },
                                        style = MaterialTheme.typography.titleMedium,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )

                                    if (uiState.currentFileName.isNotBlank()) {
                                        Spacer(modifier = Modifier.height(2.dp))
                                        Text(
                                            text = uiState.currentFileName,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = CyanSecondary,
                                            maxLines = 1,
                                            overflow = TextOverflow.Ellipsis
                                        )
                                    } else {
                                        Text(
                                            text = "${uiState.uploadingCount} active transfers",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }

                            // Start / Pause / Resume Button
                            Button(
                                onClick = {
                                    if (uiState.isEngineRunning) {
                                        viewModel.togglePauseResume()
                                    } else {
                                        viewModel.startEngine()
                                    }
                                },
                                shape = RoundedCornerShape(14.dp),
                                colors = ButtonDefaults.buttonColors(
                                    containerColor = if (uiState.isEnginePaused || !uiState.isEngineRunning) VioletPrimary else MaterialTheme.colorScheme.surfaceVariant,
                                    contentColor = if (uiState.isEnginePaused || !uiState.isEngineRunning) Color.White else MaterialTheme.colorScheme.onSurface
                                )
                            ) {
                                Icon(
                                    imageVector = if (uiState.isEnginePaused || !uiState.isEngineRunning) Icons.Default.PlayArrow else Icons.Default.Pause,
                                    contentDescription = null,
                                    modifier = Modifier.size(16.dp)
                                )
                                Spacer(modifier = Modifier.width(TeleVaultDimens.Space4))
                                Text(
                                    text = if (uiState.isEnginePaused) "Resume" else if (!uiState.isEngineRunning) "Start" else "Pause",
                                    fontWeight = FontWeight.Bold
                                )
                            }
                        }

                        Spacer(modifier = Modifier.height(TeleVaultDimens.Space16))

                        LinearProgressIndicator(
                            progress = { animatedRatio },
                            modifier = Modifier
                                .fillMaxWidth()
                                .height(6.dp)
                                .clip(CircleShape),
                            color = VioletPrimary,
                            trackColor = MaterialTheme.colorScheme.surfaceVariant
                        )

                        Spacer(modifier = Modifier.height(TeleVaultDimens.Space8))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Text(
                                text = "${uiState.doneCount} of $totalQueue files completed",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                            Text(
                                text = "${(animatedRatio * 100).toInt()}%",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = VioletPrimary
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(TeleVaultDimens.Space20))

                // 2. Quick-Action Cards Row (Folders, Bots, Backups Hub)
                Text(
                    text = "Vault Controls",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Spacer(modifier = Modifier.height(TeleVaultDimens.Space8))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(TeleVaultDimens.Space12)
                ) {
                    QuickActionCard(
                        title = "Folders",
                        subtitle = "Rules & SAF",
                        icon = Icons.Default.FolderOpen,
                        onClick = onNavigateToFolders,
                        modifier = Modifier.weight(1f)
                    )
                    QuickActionCard(
                        title = "Bot Pool",
                        subtitle = "${uiState.activeBots.size} active",
                        icon = Icons.Default.SmartToy,
                        onClick = onNavigateToBots,
                        modifier = Modifier.weight(1f)
                    )
                    QuickActionCard(
                        title = "Backups",
                        subtitle = "Cloud & Gist",
                        icon = Icons.Default.Backup,
                        onClick = onNavigateToBackups,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(TeleVaultDimens.Space20))

                // 3. Stats 4-Grid (Pending, Uploading, Done, Failed)
                Text(
                    text = "Queue Overview",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.onSurface
                )

                Spacer(modifier = Modifier.height(TeleVaultDimens.Space8))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(TeleVaultDimens.Space12)
                ) {
                    StatMetricCard(
                        title = "Pending",
                        count = uiState.pendingCount,
                        icon = Icons.Default.HourglassEmpty,
                        color = MaterialTheme.colorScheme.secondary,
                        onClick = onNavigateToQueue,
                        modifier = Modifier.weight(1f)
                    )
                    StatMetricCard(
                        title = "Uploading",
                        count = uiState.uploadingCount,
                        icon = Icons.Default.CloudUpload,
                        color = MaterialTheme.colorScheme.primary,
                        onClick = onNavigateToQueue,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(TeleVaultDimens.Space12))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(TeleVaultDimens.Space12)
                ) {
                    StatMetricCard(
                        title = "Done",
                        count = uiState.doneCount,
                        icon = Icons.Default.CheckCircle,
                        color = MaterialTheme.semanticColors.success,
                        onClick = onNavigateToQueue,
                        modifier = Modifier.weight(1f)
                    )
                    StatMetricCard(
                        title = "Failed",
                        count = uiState.failedCount,
                        icon = Icons.Default.Error,
                        color = MaterialTheme.semanticColors.error,
                        onClick = onNavigateToQueue,
                        modifier = Modifier.weight(1f)
                    )
                }

                Spacer(modifier = Modifier.height(TeleVaultDimens.Space20))

                // 4. Storage Ingestion Overview Card
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CardShape)
                        .background(ObsidianSurfaceElevated)
                        .border(TeleVaultDimens.BorderThin, BorderSubtle, CardShape)
                        .padding(TeleVaultDimens.Space16)
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(
                                imageVector = Icons.Default.Storage,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(TeleVaultDimens.Space8))
                            Text(
                                text = "Vault Storage Summary",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Spacer(modifier = Modifier.height(TeleVaultDimens.Space16))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Column {
                                Text(
                                    text = "Indexed Files",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = "${uiState.totalMediaCount}",
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                            }

                            Column(horizontalAlignment = Alignment.End) {
                                Text(
                                    text = "Preserved in Cloud",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(modifier = Modifier.height(2.dp))
                                Text(
                                    text = CaptionBuilder.formatFileSize(uiState.uploadedBytes),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.primary
                                )
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(TeleVaultDimens.Space20))

                // 5. Connection Engine Status (MTProto vs Bot Pool)
                if (uiState.activeConnectionMode == "USER_ACCOUNT") {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CardShape)
                            .background(ObsidianSurfaceElevated)
                            .border(TeleVaultDimens.BorderThin, BorderSubtle, CardShape)
                            .padding(TeleVaultDimens.Space16)
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Surface(
                                shape = CircleShape,
                                color = CyanSecondary.copy(alpha = 0.15f),
                                modifier = Modifier.size(44.dp)
                            ) {
                                Box(contentAlignment = Alignment.Center) {
                                    Icon(
                                        imageVector = Icons.Default.Person,
                                        contentDescription = null,
                                        tint = CyanSecondary,
                                        modifier = Modifier.size(24.dp)
                                    )
                                }
                            }

                            Spacer(modifier = Modifier.width(TeleVaultDimens.Space12))

                            Column {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(
                                        text = "MTProto Direct Engine",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                    Spacer(modifier = Modifier.width(TeleVaultDimens.Space6))
                                    Surface(
                                        shape = RoundedCornerShape(6.dp),
                                        color = CyanSecondary.copy(alpha = 0.2f)
                                    ) {
                                        Text(
                                            text = "2 / 4 GB",
                                            style = MaterialTheme.typography.labelSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = CyanSecondary,
                                            modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                        )
                                    }
                                }

                                Spacer(modifier = Modifier.height(2.dp))

                                Text(
                                    text = "Destination: ${uiState.mtprotoTargetTitle} · Bypasses Bot API 50 MB limits directly to Telegram cloud",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                } else {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CardShape)
                            .background(ObsidianSurfaceElevated)
                            .border(TeleVaultDimens.BorderThin, BorderSubtle, CardShape)
                            .padding(TeleVaultDimens.Space16)
                    ) {
                        Column {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = Icons.Default.SmartToy,
                                        contentDescription = null,
                                        tint = VioletPrimary,
                                        modifier = Modifier.size(20.dp)
                                    )
                                    Spacer(modifier = Modifier.width(TeleVaultDimens.Space8))
                                    Text(
                                        text = "Bot Pool (${uiState.activeBots.size} configured)",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold,
                                        color = MaterialTheme.colorScheme.onSurface
                                    )
                                }

                                OutlinedButton(
                                    onClick = onNavigateToBots,
                                    shape = RoundedCornerShape(10.dp)
                                ) {
                                    Text("Manage", style = MaterialTheme.typography.labelMedium)
                                }
                            }

                            if (uiState.activeBots.isNotEmpty()) {
                                Spacer(modifier = Modifier.height(TeleVaultDimens.Space12))
                                FlowRow(
                                    modifier = Modifier.fillMaxWidth(),
                                    horizontalArrangement = Arrangement.spacedBy(TeleVaultDimens.Space8),
                                    verticalArrangement = Arrangement.spacedBy(TeleVaultDimens.Space8)
                                ) {
                                    uiState.activeBots.forEach { bot ->
                                        val statusColor = when (bot.status) {
                                            BotStatus.ACTIVE -> MaterialTheme.semanticColors.success
                                            BotStatus.RATE_LIMITED -> MaterialTheme.semanticColors.warning
                                            BotStatus.DISABLED_AUTH_ERROR, BotStatus.DISABLED_PERMISSIONS -> MaterialTheme.semanticColors.error
                                        }

                                        Surface(
                                            shape = RoundedCornerShape(12.dp),
                                            color = MaterialTheme.colorScheme.surfaceVariant
                                        ) {
                                            Row(
                                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                                verticalAlignment = Alignment.CenterVertically
                                            ) {
                                                Box(
                                                    modifier = Modifier
                                                        .size(8.dp)
                                                        .background(statusColor, CircleShape)
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text(
                                                    text = "@${bot.username}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    fontWeight = FontWeight.Medium,
                                                    color = MaterialTheme.colorScheme.onSurface
                                                )
                                            }
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(TeleVaultDimens.Space32))
            }
        }
    }
}

@Composable
private fun QuickActionCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(CardShape)
            .background(ObsidianSurfaceElevated)
            .border(TeleVaultDimens.BorderThin, BorderSubtle, CardShape)
            .springPressFeedback(onClick = onClick)
            .padding(TeleVaultDimens.Space12)
    ) {
        Column(horizontalAlignment = Alignment.Start) {
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f),
                modifier = Modifier.size(36.dp)
            ) {
                Box(contentAlignment = Alignment.Center) {
                    Icon(
                        imageVector = icon,
                        contentDescription = title,
                        tint = MaterialTheme.colorScheme.primary,
                        modifier = Modifier.size(18.dp)
                    )
                }
            }
            Spacer(modifier = Modifier.height(TeleVaultDimens.Space8))
            Text(
                text = title,
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun StatMetricCard(
    title: String,
    count: Int,
    icon: ImageVector,
    color: Color,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .clip(CardShape)
            .background(ObsidianSurfaceElevated)
            .border(TeleVaultDimens.BorderThin, BorderSubtle, CardShape)
            .springPressFeedback(onClick = onClick)
            .padding(TeleVaultDimens.Space16)
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Icon(
                    imageVector = icon,
                    contentDescription = null,
                    tint = color,
                    modifier = Modifier.size(18.dp)
                )
            }
            Spacer(modifier = Modifier.height(TeleVaultDimens.Space8))
            Text(
                text = count.toString(),
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = color
            )
        }
    }
}
