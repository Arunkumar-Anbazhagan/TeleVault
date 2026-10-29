package com.televault.feature.bots

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.televault.core.common.model.BotStatus
import com.televault.core.data.database.entity.BotEntity
import com.televault.core.ui.component.EmptyState
import com.televault.core.ui.component.PrimaryButton
import com.televault.core.ui.component.TeleVaultTopBar
import com.televault.core.ui.theme.BorderHighlight
import com.televault.core.ui.theme.BorderSubtle
import com.televault.core.ui.theme.CardShape
import com.televault.core.ui.theme.CyanSecondary
import com.televault.core.ui.theme.DialogShape
import com.televault.core.ui.theme.ObsidianSurfaceElevated
import com.televault.core.ui.theme.TeleVaultDimens
import com.televault.core.ui.theme.VioletPrimary
import com.televault.core.ui.theme.semanticColors

@Composable
fun BotsScreen(
    viewModel: BotsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    var showAddDialog by remember { mutableStateOf(false) }
    var testFeedback by remember { mutableStateOf<String?>(null) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // TopBar
            TeleVaultTopBar(
                title = "Bot Pool",
                subtitle = "${uiState.bots.size} bot accounts for multi-chunk parallel upload",
                actions = {
                    IconButton(onClick = viewModel::refreshRights) {
                        if (uiState.isRefreshing) {
                            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp, color = VioletPrimary)
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = "Refresh Rights", tint = MaterialTheme.colorScheme.onSurface)
                        }
                    }

                    Spacer(modifier = Modifier.width(TeleVaultDimens.Space4))

                    Button(
                        onClick = { showAddDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(containerColor = VioletPrimary)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(TeleVaultDimens.Space4))
                        Text("Add Bot", fontWeight = FontWeight.Bold)
                    }
                }
            )

            // Feedback Banner (if test performed)
            if (testFeedback != null) {
                Surface(
                    shape = RoundedCornerShape(12.dp),
                    color = MaterialTheme.colorScheme.primaryContainer,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = TeleVaultDimens.Space16, vertical = TeleVaultDimens.Space8)
                ) {
                    Row(
                        modifier = Modifier.padding(TeleVaultDimens.Space12),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = testFeedback!!,
                            style = MaterialTheme.typography.bodySmall,
                            fontWeight = FontWeight.Medium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            modifier = Modifier.weight(1f)
                        )
                        IconButton(onClick = { testFeedback = null }, modifier = Modifier.size(24.dp)) {
                            Icon(Icons.Default.Close, contentDescription = "Dismiss", modifier = Modifier.size(14.dp))
                        }
                    }
                }
            }

            // Bots List or Empty State
            if (uiState.bots.isEmpty()) {
                Box(
                    modifier = Modifier
                        .fillMaxSize()
                        .padding(TeleVaultDimens.Space24),
                    contentAlignment = Alignment.Center
                ) {
                    EmptyState(
                        icon = Icons.Default.SmartToy,
                        title = "No Bots in Pool",
                        description = "Add Telegram bot tokens created via @BotFather to enable high-speed parallel uploads to your supergroup.",
                        actionText = "Add First Bot",
                        onActionClick = { showAddDialog = true }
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
                    items(uiState.bots, key = { it.id }) { bot ->
                        BotCard(
                            bot = bot,
                            onDelete = { viewModel.removeBot(bot.id) },
                            onTest = {
                                viewModel.testBot(
                                    botToken = bot.token,
                                    onResult = { res -> testFeedback = "✓ @${bot.username}: $res" },
                                    onError = { err -> testFeedback = "✗ @${bot.username}: $err" }
                                )
                            },
                            cooldownSeconds = viewModel.getRemainingCooldown(bot.token),
                            modifier = Modifier.animateItem()
                        )
                    }
                }
            }
        }
    }

    // Add Bot Dialog
    if (showAddDialog) {
        AddBotDialog(
            isAdding = uiState.isAddingBot,
            errorMessage = uiState.addError,
            onDismiss = { showAddDialog = false },
            onAdd = { token ->
                viewModel.addBotToken(token) {
                    showAddDialog = false
                }
            }
        )
    }
}

@Composable
private fun BotCard(
    bot: BotEntity,
    onDelete: () -> Unit,
    onTest: () -> Unit,
    cooldownSeconds: Int,
    modifier: Modifier = Modifier
) {
    val statusColor = when (bot.status) {
        BotStatus.ACTIVE -> MaterialTheme.semanticColors.success
        BotStatus.RATE_LIMITED -> MaterialTheme.semanticColors.warning
        BotStatus.DISABLED_AUTH_ERROR, BotStatus.DISABLED_PERMISSIONS -> MaterialTheme.semanticColors.error
    }

    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(ObsidianSurfaceElevated)
            .border(TeleVaultDimens.BorderThin, BorderSubtle, CardShape)
            .padding(TeleVaultDimens.Space16)
    ) {
        Column {
            // Header Row: Avatar, Username, Status Badge, Test & Delete
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Surface(
                        shape = CircleShape,
                        color = VioletPrimary.copy(alpha = 0.2f),
                        modifier = Modifier.size(42.dp)
                    ) {
                        Box(contentAlignment = Alignment.Center) {
                            Icon(Icons.Default.SmartToy, contentDescription = null, tint = VioletPrimary, modifier = Modifier.size(22.dp))
                        }
                    }

                    Spacer(modifier = Modifier.width(TeleVaultDimens.Space12))

                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "@${bot.username}",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis
                            )
                            Spacer(modifier = Modifier.width(TeleVaultDimens.Space8))
                            Box(
                                modifier = Modifier
                                    .size(8.dp)
                                    .background(statusColor, CircleShape)
                            )
                        }

                        Text(
                            text = when (bot.status) {
                                BotStatus.ACTIVE -> "Ready for parallel uploads"
                                BotStatus.RATE_LIMITED -> "Rate Limited (${cooldownSeconds}s cooldown)"
                                BotStatus.DISABLED_AUTH_ERROR -> "Invalid Token / Revoked"
                                BotStatus.DISABLED_PERMISSIONS -> "Missing Admin Permissions"
                            },
                            style = MaterialTheme.typography.bodySmall,
                            color = if (bot.status == BotStatus.ACTIVE) MaterialTheme.colorScheme.onSurfaceVariant else statusColor
                        )
                    }
                }

                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onTest) {
                        Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Test Ping", tint = VioletPrimary, modifier = Modifier.size(18.dp))
                    }
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.semanticColors.error, modifier = Modifier.size(18.dp))
                    }
                }
            }

            Spacer(modifier = Modifier.height(TeleVaultDimens.Space12))

            // Permission Chips Row
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.spacedBy(TeleVaultDimens.Space8)
            ) {
                PermissionChip(label = "Post", granted = bot.canPostMessages, modifier = Modifier.weight(1f))
                PermissionChip(label = "Topics", granted = bot.canManageTopics, modifier = Modifier.weight(1f))
                PermissionChip(label = "Pin", granted = bot.canPinMessages, modifier = Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun PermissionChip(
    label: String,
    granted: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        shape = RoundedCornerShape(8.dp),
        color = if (granted) MaterialTheme.semanticColors.success.copy(alpha = 0.12f) else MaterialTheme.colorScheme.surfaceVariant,
        modifier = modifier
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 8.dp, vertical = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.Center
        ) {
            Icon(
                imageVector = if (granted) Icons.Default.Check else Icons.Default.Close,
                contentDescription = null,
                tint = if (granted) MaterialTheme.semanticColors.success else MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(12.dp)
            )
            Spacer(modifier = Modifier.width(4.dp))
            Text(
                text = label,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.Bold,
                color = if (granted) MaterialTheme.semanticColors.success else MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}

@Composable
private fun AddBotDialog(
    isAdding: Boolean,
    errorMessage: String?,
    onDismiss: () -> Unit,
    onAdd: (token: String) -> Unit
) {
    var tokenInput by remember { mutableStateOf("") }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = DialogShape,
        containerColor = ObsidianSurfaceElevated,
        title = {
            Text("Add Bot Token", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(TeleVaultDimens.Space12)) {
                Text(
                    text = "Create a new bot with @BotFather on Telegram, add it to your destination group as Administrator, and paste the API token below:",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                OutlinedTextField(
                    value = tokenInput,
                    onValueChange = { tokenInput = it },
                    label = { Text("Bot API Token") },
                    placeholder = { Text("123456789:ABCdefGHIjkl...") },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                if (!errorMessage.isNullOrBlank()) {
                    Text(
                        text = errorMessage,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.semanticColors.error
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = { onAdd(tokenInput.trim()) },
                enabled = tokenInput.isNotBlank() && !isAdding,
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = VioletPrimary)
            ) {
                if (isAdding) {
                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                    Spacer(modifier = Modifier.width(TeleVaultDimens.Space6))
                    Text("Validating...")
                } else {
                    Text("Connect Bot", fontWeight = FontWeight.Bold)
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    )
}
