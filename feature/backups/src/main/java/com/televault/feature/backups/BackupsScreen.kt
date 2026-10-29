package com.televault.feature.backups

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.SettingsBackupRestore
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SuggestionChip
import androidx.compose.material3.SuggestionChipDefaults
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.televault.core.common.util.CaptionBuilder
import com.televault.core.data.database.entity.BackupRecordEntity
import com.televault.core.ui.component.EmptyState
import com.televault.core.ui.component.PrimaryButton
import com.televault.core.ui.component.TeleVaultTopBar
import com.televault.core.ui.theme.ButtonShape
import com.televault.core.ui.theme.CardShape
import com.televault.core.ui.theme.CyanAccent
import com.televault.core.ui.theme.DialogShape
import com.televault.core.ui.theme.SurfaceCard
import com.televault.core.ui.theme.SurfaceElevated
import com.televault.core.ui.theme.TeleVaultDimens
import com.televault.core.ui.theme.VioletPrimary
import com.televault.core.ui.theme.semanticColors
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun BackupsScreen(
    onNavigateToImportWizard: () -> Unit = {},
    viewModel: BackupsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    var exportedJson by remember { mutableStateOf<String?>(null) }
    var showPasswordDialog by remember { mutableStateOf(false) }
    var vaultPassword by remember { mutableStateOf("") }

    var showPatDialog by remember { mutableStateOf(false) }
    var enteredPat by remember { mutableStateOf("") }
    var showGistWarningDialog by remember { mutableStateOf(false) }
    var pendingGistAction by remember { mutableStateOf<String?>(null) } // "BACKUP" or "RESTORE"
    var showGistPassphraseDialog by remember { mutableStateOf(false) }
    var gistPassphrase by remember { mutableStateOf("") }
    var showDeleteGistConfirmDialog by remember { mutableStateOf(false) }

    val exportLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null && vaultPassword.isNotBlank()) {
            viewModel.exportVaultToUri(uri, vaultPassword)
            vaultPassword = ""
        }
    }

    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US) }

    Scaffold(
        topBar = {
            TeleVaultTopBar(
                title = "Disaster Recovery",
                subtitle = "Encrypted Vaults & Cloud Sync",
                actions = {
                    FilledTonalButton(
                        onClick = onNavigateToImportWizard,
                        shape = ButtonShape,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = VioletPrimary.copy(alpha = 0.15f),
                            contentColor = VioletPrimary
                        )
                    ) {
                        Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(TeleVaultDimens.Space6))
                        Text("Wizard", style = MaterialTheme.typography.labelMedium)
                    }

                    Spacer(modifier = Modifier.width(TeleVaultDimens.Space8))

                    IconButton(onClick = viewModel::triggerInstantBackup) {
                        Icon(
                            Icons.Default.Backup,
                            contentDescription = "Backup Now",
                            tint = CyanAccent
                        )
                    }
                }
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        LazyColumn(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding),
            contentPadding = PaddingValues(TeleVaultDimens.Space16),
            verticalArrangement = Arrangement.spacedBy(TeleVaultDimens.Space16)
        ) {
            // Cloud Pinned Backup Card
            item(key = "cloud_pinned_card") {
                CloudPinnedBackupCard(
                    pinnedBackup = uiState.latestPinnedBackup,
                    dateFormat = dateFormat,
                    onExportVault = { showPasswordDialog = true },
                    onExportSettings = { exportedJson = viewModel.exportSettings(true) }
                )
            }

            // GitHub Gist Encrypted Backup Card
            item(key = "gist_backup_card") {
                GitHubGistCard(
                    uiState = uiState,
                    onLoginClick = { showPatDialog = true },
                    onUpdateBackup = {
                        pendingGistAction = "BACKUP"
                        showGistWarningDialog = true
                    },
                    onRestore = {
                        pendingGistAction = "RESTORE"
                        showGistWarningDialog = true
                    },
                    onDeleteGist = { showDeleteGistConfirmDialog = true },
                    onLogout = viewModel::logoutGitHub
                )
            }

            // General Status Banner
            if (uiState.statusMessage != null) {
                item(key = "status_banner") {
                    Surface(
                        shape = CardShape,
                        color = VioletPrimary.copy(alpha = 0.12f),
                        border = androidx.compose.foundation.BorderStroke(1.dp, VioletPrimary.copy(alpha = 0.3f)),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(TeleVaultDimens.Space12),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.CheckCircle,
                                contentDescription = null,
                                tint = CyanAccent,
                                modifier = Modifier.size(18.dp)
                            )
                            Spacer(modifier = Modifier.width(TeleVaultDimens.Space8))
                            Text(
                                text = uiState.statusMessage!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                }
            }

            // Local Snapshots Header
            item(key = "snapshots_header") {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = "Local Snapshots (${uiState.backups.size})",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = "VACUUM every 6h",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (uiState.backups.isEmpty()) {
                item(key = "empty_snapshots") {
                    EmptyState(
                        icon = Icons.Default.SettingsBackupRestore,
                        title = "No Local Snapshots Yet",
                        description = "TeleVault automatically performs atomic SQLite VACUUM INTO snapshots every 6 hours and on media scans."
                    )
                }
            } else {
                items(uiState.backups, key = { it.id }) { backup ->
                    BackupItemCard(backup = backup, dateFormat = dateFormat)
                }
            }
        }
    }

    // Password Entry Dialog before picking storage location
    if (showPasswordDialog) {
        AlertDialog(
            onDismissRequest = { showPasswordDialog = false },
            shape = DialogShape,
            containerColor = SurfaceElevated,
            title = {
                Text(
                    "Set Backup Vault Password",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(TeleVaultDimens.Space8)) {
                    Text(
                        "Enter a password to encrypt this backup with AES-256-GCM. You will need this password to restore your vault and database on another device.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(TeleVaultDimens.Space4))
                    OutlinedTextField(
                        value = vaultPassword,
                        onValueChange = { vaultPassword = it },
                        label = { Text("Vault Password") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                        shape = CardShape
                    )
                }
            },
            confirmButton = {
                PrimaryButton(
                    text = "Select Save Location",
                    icon = Icons.AutoMirrored.Filled.ArrowForward,
                    onClick = {
                        if (vaultPassword.isNotBlank()) {
                            showPasswordDialog = false
                            exportLauncher.launch("TeleVault_Backup_${System.currentTimeMillis()}.tvvault")
                        }
                    },
                    enabled = vaultPassword.isNotBlank()
                )
            },
            dismissButton = {
                TextButton(onClick = { showPasswordDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Popup after saving to local storage: prompt to upload to cloud and pin in chat
    if (uiState.showCloudUploadPrompt) {
        AlertDialog(
            onDismissRequest = viewModel::dismissCloudUploadPrompt,
            shape = DialogShape,
            containerColor = SurfaceElevated,
            icon = { Icon(Icons.Default.CloudDone, contentDescription = null, tint = CyanAccent) },
            title = {
                Text(
                    "Upload Backup to Cloud?",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    "Your backup vault was saved locally. Would you like to upload it to Telegram Cloud and pin it in your backup section so you can easily restore it from any device?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                PrimaryButton(
                    text = "Upload & Pin in Cloud",
                    icon = Icons.Default.FileUpload,
                    onClick = viewModel::uploadExportedVaultToCloud
                )
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissCloudUploadPrompt) {
                    Text("No, Keep Local Only")
                }
            }
        )
    }

    // JSON Settings Dialog
    if (exportedJson != null) {
        AlertDialog(
            onDismissRequest = { exportedJson = null },
            shape = DialogShape,
            containerColor = SurfaceElevated,
            title = { Text("Exported Settings", fontWeight = FontWeight.Bold) },
            text = {
                Surface(
                    shape = CardShape,
                    color = MaterialTheme.colorScheme.background,
                    modifier = Modifier.fillMaxWidth()
                ) {
                    Text(
                        text = exportedJson!!,
                        style = MaterialTheme.typography.bodySmall,
                        modifier = Modifier.padding(TeleVaultDimens.Space12)
                    )
                }
            },
            confirmButton = {
                PrimaryButton(
                    text = "Done",
                    onClick = { exportedJson = null }
                )
            }
        )
    }

    // GitHub PAT Entry Dialog
    if (showPatDialog) {
        AlertDialog(
            onDismissRequest = { showPatDialog = false },
            shape = DialogShape,
            containerColor = SurfaceElevated,
            icon = { Icon(Icons.Default.Key, contentDescription = null, tint = VioletPrimary) },
            title = { Text("GitHub Authentication", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(TeleVaultDimens.Space8)) {
                    Text(
                        "Enter a GitHub Personal Access Token (PAT). For maximum security, use a fine-grained token with ONLY the 'gist' permission.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = enteredPat,
                        onValueChange = { enteredPat = it },
                        label = { Text("Personal Access Token (ghp_...)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                        shape = CardShape
                    )
                }
            },
            confirmButton = {
                PrimaryButton(
                    text = "Validate & Connect",
                    onClick = {
                        if (enteredPat.isNotBlank()) {
                            viewModel.loginWithGitHubPat(enteredPat.trim())
                            enteredPat = ""
                            showPatDialog = false
                        }
                    },
                    enabled = enteredPat.isNotBlank()
                )
            },
            dismissButton = {
                TextButton(onClick = { showPatDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // Risk Warning Dialog before Backup or Restore
    if (showGistWarningDialog) {
        AlertDialog(
            onDismissRequest = {
                showGistWarningDialog = false
                pendingGistAction = null
            },
            shape = DialogShape,
            containerColor = SurfaceElevated,
            icon = { Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.semanticColors.warning) },
            title = { Text("Security Notice & Risk Warning", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(TeleVaultDimens.Space8)) {
                    Text(
                        "• Secret Gists are UNLISTED, not private. Anyone with the gist link could view the raw file.\n" +
                        "• TeleVault uses client-side AES-256-GCM encryption with 600,000 PBKDF2 iterations so the data on GitHub is completely unreadable without your passphrase.\n" +
                        "• An MTProto session grants FULL account access. NEVER share your backup passphrase or token with anyone.\n" +
                        "• If you lose your passphrase, this backup CANNOT be decrypted or recovered.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            },
            confirmButton = {
                PrimaryButton(
                    text = "I Understand, Continue",
                    onClick = {
                        showGistWarningDialog = false
                        showGistPassphraseDialog = true
                    }
                )
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showGistWarningDialog = false
                        pendingGistAction = null
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    // Backup Passphrase Entry Dialog
    if (showGistPassphraseDialog) {
        AlertDialog(
            onDismissRequest = {
                showGistPassphraseDialog = false
                pendingGistAction = null
                gistPassphrase = ""
            },
            shape = DialogShape,
            containerColor = SurfaceElevated,
            icon = { Icon(Icons.Default.Lock, contentDescription = null, tint = CyanAccent) },
            title = {
                Text(
                    if (pendingGistAction == "BACKUP") "Enter Backup Passphrase" else "Enter Decryption Passphrase",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(TeleVaultDimens.Space8)) {
                    Text(
                        if (pendingGistAction == "BACKUP")
                            "Choose a strong passphrase to encrypt your credentials with AES-256-GCM (PBKDF2 600k iterations)."
                        else
                            "Enter the passphrase used when creating this backup to verify integrity and decrypt your credentials.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    OutlinedTextField(
                        value = gistPassphrase,
                        onValueChange = { gistPassphrase = it },
                        label = { Text("Passphrase") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth(),
                        shape = CardShape
                    )
                }
            },
            confirmButton = {
                PrimaryButton(
                    text = if (pendingGistAction == "BACKUP") "Encrypt & Backup" else "Decrypt & Restore",
                    onClick = {
                        if (gistPassphrase.isNotBlank()) {
                            val pass = gistPassphrase
                            val action = pendingGistAction
                            showGistPassphraseDialog = false
                            gistPassphrase = ""
                            pendingGistAction = null

                            if (action == "BACKUP") {
                                viewModel.backupToGist(pass)
                            } else if (action == "RESTORE") {
                                viewModel.restoreFromGist(pass)
                            }
                        }
                    },
                    enabled = gistPassphrase.isNotBlank()
                )
            },
            dismissButton = {
                TextButton(
                    onClick = {
                        showGistPassphraseDialog = false
                        pendingGistAction = null
                        gistPassphrase = ""
                    }
                ) {
                    Text("Cancel")
                }
            }
        )
    }

    // Delete Gist Confirmation Dialog
    if (showDeleteGistConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteGistConfirmDialog = false },
            shape = DialogShape,
            containerColor = SurfaceElevated,
            icon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.semanticColors.error) },
            title = { Text("Delete Backup Gist?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Are you sure you want to permanently delete your encrypted credentials gist from GitHub? This action cannot be undone.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteGistConfirmDialog = false
                        viewModel.deleteGistBackup()
                    },
                    shape = ButtonShape,
                    colors = ButtonDefaults.buttonColors(containerColor = MaterialTheme.semanticColors.error)
                ) {
                    Text("Delete Permanently")
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteGistConfirmDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun CloudPinnedBackupCard(
    pinnedBackup: BackupRecordEntity?,
    dateFormat: SimpleDateFormat,
    onExportVault: () -> Unit,
    onExportSettings: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        color = SurfaceCard,
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            Brush.linearGradient(listOf(VioletPrimary.copy(alpha = 0.5f), CyanAccent.copy(alpha = 0.3f)))
        )
    ) {
        Column(modifier = Modifier.padding(TeleVaultDimens.Space16)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.PushPin,
                        contentDescription = null,
                        tint = CyanAccent,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(TeleVaultDimens.Space8))
                    Text(
                        "Cloud Pinned Snapshot",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                if (pinnedBackup != null) {
                    SuggestionChip(
                        onClick = {},
                        label = { Text("Active", style = MaterialTheme.typography.labelSmall) },
                        colors = SuggestionChipDefaults.suggestionChipColors(
                            containerColor = MaterialTheme.semanticColors.success.copy(alpha = 0.15f),
                            labelColor = MaterialTheme.semanticColors.success
                        ),
                        border = null
                    )
                }
            }

            Spacer(modifier = Modifier.height(TeleVaultDimens.Space8))

            if (pinnedBackup != null) {
                Text(
                    text = "Topic: #Backups · ${dateFormat.format(Date(pinnedBackup.timestampEpochMs))}",
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface
                )
                Spacer(modifier = Modifier.height(TeleVaultDimens.Space4))
                Text(
                    text = "Size: ${CaptionBuilder.formatFileSize(pinnedBackup.fileSizeBytes)} · Telegram Msg ID: ${pinnedBackup.telegramMessageId ?: "N/A"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            } else {
                Text(
                    text = "No pinned backup found in Telegram yet. Trigger an instant backup to create and pin an AES-256 cloud snapshot.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            Spacer(modifier = Modifier.height(TeleVaultDimens.Space16))

            Row(horizontalArrangement = Arrangement.spacedBy(TeleVaultDimens.Space8)) {
                PrimaryButton(
                    text = "Export Vault",
                    icon = Icons.Default.FileUpload,
                    onClick = onExportVault,
                    modifier = Modifier.weight(1f)
                )

                OutlinedButton(
                    onClick = onExportSettings,
                    shape = ButtonShape,
                    modifier = Modifier.weight(1f)
                ) {
                    Text("Export JSON")
                }
            }
        }
    }
}

@Composable
private fun GitHubGistCard(
    uiState: BackupsUiState,
    onLoginClick: () -> Unit,
    onUpdateBackup: () -> Unit,
    onRestore: () -> Unit,
    onDeleteGist: () -> Unit,
    onLogout: () -> Unit
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        color = SurfaceCard,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f))
    ) {
        Column(modifier = Modifier.padding(TeleVaultDimens.Space16)) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.CloudSync,
                        contentDescription = null,
                        tint = VioletPrimary,
                        modifier = Modifier.size(20.dp)
                    )
                    Spacer(modifier = Modifier.width(TeleVaultDimens.Space8))
                    Text(
                        "GitHub Gist Vault Sync",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }
                if (uiState.isGistBusy) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(18.dp),
                        strokeWidth = 2.dp,
                        color = CyanAccent
                    )
                }
            }

            Spacer(modifier = Modifier.height(TeleVaultDimens.Space8))

            if (!uiState.isGitHubLoggedIn) {
                Text(
                    text = "Sync Telegram API credentials, bot tokens, and active destinations across devices using an AES-256-GCM encrypted Secret Gist. Decryption key is never stored on GitHub.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(TeleVaultDimens.Space12))
                FilledTonalButton(
                    onClick = onLoginClick,
                    shape = ButtonShape,
                    colors = ButtonDefaults.filledTonalButtonColors(
                        containerColor = VioletPrimary.copy(alpha = 0.15f),
                        contentColor = VioletPrimary
                    )
                ) {
                    Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(modifier = Modifier.width(TeleVaultDimens.Space6))
                    Text("Connect GitHub PAT")
                }
            } else {
                Text(
                    text = "Connected as: @${uiState.gitHubUsername ?: "GitHub User"}\n" +
                            "Gist ID: ${uiState.gistId ?: "No backup uploaded yet"}",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )

                Spacer(modifier = Modifier.height(TeleVaultDimens.Space12))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(TeleVaultDimens.Space8)
                ) {
                    PrimaryButton(
                        text = "Backup",
                        onClick = onUpdateBackup,
                        enabled = !uiState.isGistBusy,
                        modifier = Modifier.weight(1f)
                    )

                    OutlinedButton(
                        onClick = onRestore,
                        enabled = !uiState.isGistBusy,
                        shape = ButtonShape,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text("Restore")
                    }

                    if (uiState.gistId != null) {
                        IconButton(
                            onClick = onDeleteGist,
                            enabled = !uiState.isGistBusy
                        ) {
                            Icon(
                                Icons.Default.Delete,
                                contentDescription = "Delete Gist",
                                tint = MaterialTheme.semanticColors.error
                            )
                        }
                    }

                    TextButton(onClick = onLogout) {
                        Text("Logout", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            if (uiState.gistStatusMessage != null) {
                Spacer(modifier = Modifier.height(TeleVaultDimens.Space8))
                Text(
                    text = uiState.gistStatusMessage!!,
                    style = MaterialTheme.typography.labelSmall,
                    color = CyanAccent
                )
            }
        }
    }
}

@Composable
private fun BackupItemCard(
    backup: BackupRecordEntity,
    dateFormat: SimpleDateFormat
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = CardShape,
        color = SurfaceCard,
        border = androidx.compose.foundation.BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f))
    ) {
        Row(
            modifier = Modifier.padding(TeleVaultDimens.Space14),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f)
            ) {
                Surface(
                    shape = CardShape,
                    color = if (backup.isPinned) MaterialTheme.semanticColors.success.copy(alpha = 0.15f) else VioletPrimary.copy(alpha = 0.15f),
                    modifier = Modifier.size(40.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = if (backup.isPinned) Icons.Default.CloudDone else Icons.Default.Backup,
                            contentDescription = null,
                            tint = if (backup.isPinned) MaterialTheme.semanticColors.success else VioletPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                    }
                }

                Spacer(modifier = Modifier.width(TeleVaultDimens.Space12))

                Column {
                    Text(
                        text = dateFormat.format(Date(backup.timestampEpochMs)),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(TeleVaultDimens.Space2))
                    Text(
                        text = "${CaptionBuilder.formatFileSize(backup.fileSizeBytes)} · Status: ${backup.status}",
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }

            if (backup.isPinned) {
                SuggestionChip(
                    onClick = {},
                    label = { Text("Pinned", style = MaterialTheme.typography.labelSmall) },
                    icon = {
                        Icon(
                            Icons.Default.PushPin,
                            contentDescription = null,
                            modifier = Modifier.size(12.dp)
                        )
                    },
                    colors = SuggestionChipDefaults.suggestionChipColors(
                        containerColor = MaterialTheme.semanticColors.success.copy(alpha = 0.15f),
                        labelColor = MaterialTheme.semanticColors.success,
                        iconContentColor = MaterialTheme.semanticColors.success
                    ),
                    border = null
                )
            }
        }
    }
}
