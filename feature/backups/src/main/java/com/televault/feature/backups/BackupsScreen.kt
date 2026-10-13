package com.televault.feature.backups

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Backup
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.PushPin
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.OutlinedTextField
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import com.televault.core.common.util.CaptionBuilder
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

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

    val exportLauncher = androidx.activity.compose.rememberLauncherForActivityResult(
        contract = androidx.activity.result.contract.ActivityResultContracts.CreateDocument("application/octet-stream")
    ) { uri ->
        if (uri != null && vaultPassword.isNotBlank()) {
            viewModel.exportVaultToUri(uri, vaultPassword)
            vaultPassword = ""
        }
    }

    val dateFormat = remember { SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US) }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp)
        ) {
            // Header
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column {
                    Text("Backups & Disaster Recovery", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
                    Text("SQLite VACUUM & Telegram Cloud Sync", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }

                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    androidx.compose.material3.FilledTonalButton(onClick = onNavigateToImportWizard) {
                        Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Import Wizard")
                    }

                    Button(onClick = viewModel::triggerInstantBackup) {
                        Icon(Icons.Default.Backup, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("Backup Now")
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // Latest Pinned Backup Card
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Icon(Icons.Default.PushPin, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                        Spacer(modifier = Modifier.width(8.dp))
                        Text("Cloud Pinned Backup", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    if (uiState.latestPinnedBackup != null) {
                        val pinned = uiState.latestPinnedBackup!!
                        Text(
                            text = "Last Pinned in 'Backups' topic: ${dateFormat.format(Date(pinned.timestampEpochMs))}\n" +
                                    "Size: ${CaptionBuilder.formatFileSize(pinned.fileSizeBytes)} (Msg ID: ${pinned.telegramMessageId ?: "N/A"})",
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    } else {
                        Text(
                            text = "No pinned backup found in Telegram yet. Tap 'Backup Now' to generate and pin the latest database snapshot.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onPrimaryContainer
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Button(onClick = { showPasswordDialog = true }) {
                            Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Export Encrypted Vault")
                        }

                        OutlinedButton(onClick = { exportedJson = viewModel.exportSettings(true) }) {
                            Text("Export Settings (JSON)")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(16.dp))

            // GitHub Gist Encrypted Backup Card
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.CloudSync, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(8.dp))
                            Text("GitHub Gist Encrypted Backup", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        }
                        if (uiState.isGistBusy) {
                            androidx.compose.material3.CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    if (!uiState.isGitHubLoggedIn) {
                        Text(
                            text = "Sync Telegram API credentials, bot tokens, and active destinations across devices using an AES-256-GCM encrypted Secret Gist. Decryption key is never stored on GitHub.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(12.dp))
                        Button(onClick = { showPatDialog = true }) {
                            Icon(Icons.Default.Key, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Login with GitHub PAT")
                        }
                    } else {
                        Text(
                            text = "Connected as: @${uiState.gitHubUsername ?: "GitHub User"}\n" +
                                    "Backup Gist: ${uiState.gistId ?: "No backup uploaded yet"}",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(12.dp))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            Button(
                                onClick = {
                                    pendingGistAction = "BACKUP"
                                    showGistWarningDialog = true
                                },
                                enabled = !uiState.isGistBusy
                            ) {
                                Text("Update Backup")
                            }

                            OutlinedButton(
                                onClick = {
                                    pendingGistAction = "RESTORE"
                                    showGistWarningDialog = true
                                },
                                enabled = !uiState.isGistBusy
                            ) {
                                Text("Restore")
                            }

                            if (uiState.gistId != null) {
                                OutlinedButton(
                                    onClick = { showDeleteGistConfirmDialog = true },
                                    enabled = !uiState.isGistBusy,
                                    colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(
                                        contentColor = MaterialTheme.colorScheme.error
                                    )
                                ) {
                                    Text("Delete Gist")
                                }
                            }

                            TextButton(onClick = viewModel::logoutGitHub) {
                                Text("Logout")
                            }
                        }
                    }

                    if (uiState.gistStatusMessage != null) {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = uiState.gistStatusMessage!!,
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                }
            }

            if (uiState.statusMessage != null) {
                Spacer(modifier = Modifier.height(8.dp))
                Text(uiState.statusMessage!!, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.primary)
            }

            Spacer(modifier = Modifier.height(20.dp))

            Text("Local Snapshots (${uiState.backups.size})", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

            Spacer(modifier = Modifier.height(8.dp))

            if (uiState.backups.isEmpty()) {
                Card(
                    modifier = Modifier.fillMaxWidth(),
                    shape = RoundedCornerShape(12.dp),
                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                ) {
                    Column(
                        modifier = Modifier.padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally
                    ) {
                        Text("No Local Backups", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text("Backups are automatically taken every 6 hours with SQLite VACUUM INTO.", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            } else {
                LazyColumn(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    items(uiState.backups, key = { it.id }) { backup ->
                        Card(
                            modifier = Modifier.fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp),
                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                        ) {
                            Row(
                                modifier = Modifier.padding(14.dp),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Icon(
                                        imageVector = if (backup.isPinned) Icons.Default.CloudDone else Icons.Default.Backup,
                                        contentDescription = null,
                                        tint = if (backup.isPinned) Color(0xFF2E7D32) else MaterialTheme.colorScheme.primary
                                    )
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column {
                                        Text(dateFormat.format(Date(backup.timestampEpochMs)), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
                                        Text(
                                            "${CaptionBuilder.formatFileSize(backup.fileSizeBytes)} · Status: ${backup.status}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }

                                if (backup.isPinned) {
                                    Icon(Icons.Default.PushPin, contentDescription = "Pinned", tint = Color(0xFF2E7D32), modifier = Modifier.size(18.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    // Password Entry Dialog before picking storage location
    if (showPasswordDialog) {
        AlertDialog(
            onDismissRequest = { showPasswordDialog = false },
            title = { Text("Set Backup Vault Password", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Enter a password to encrypt this backup. You will need this password to restore your files, database, and settings on another device.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    androidx.compose.material3.OutlinedTextField(
                        value = vaultPassword,
                        onValueChange = { vaultPassword = it },
                        label = { Text("Encryption Password") },
                        singleLine = true,
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (vaultPassword.isNotBlank()) {
                            showPasswordDialog = false
                            exportLauncher.launch("TeleVault_Backup_${System.currentTimeMillis()}.tvvault")
                        }
                    },
                    enabled = vaultPassword.isNotBlank()
                ) {
                    Text("Select Save Location")
                }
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
            icon = { Icon(Icons.Default.CloudDone, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text("Upload Backup to Cloud?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Your backup vault was saved locally. Would you like to upload it to Telegram Cloud and pin it in your backup section so you can easily restore it from any device?",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(onClick = viewModel::uploadExportedVaultToCloud) {
                    Text("Upload & Pin in Cloud")
                }
            },
            dismissButton = {
                TextButton(onClick = viewModel::dismissCloudUploadPrompt) {
                    Text("No, Keep Local Only")
                }
            }
        )
    }

    if (exportedJson != null) {
        AlertDialog(
            onDismissRequest = { exportedJson = null },
            title = { Text("Exported Settings", fontWeight = FontWeight.Bold) },
            text = {
                Text(exportedJson!!, style = MaterialTheme.typography.bodySmall)
            },
            confirmButton = {
                Button(onClick = { exportedJson = null }) { Text("Done") }
            }
        )
    }

    // 1. GitHub PAT Entry Dialog
    if (showPatDialog) {
        AlertDialog(
            onDismissRequest = { showPatDialog = false },
            icon = { Icon(Icons.Default.Key, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = { Text("GitHub Authentication", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Enter a GitHub Personal Access Token (PAT). For maximum security, use a fine-grained token with ONLY the 'gist' permission.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = enteredPat,
                        onValueChange = { enteredPat = it },
                        label = { Text("Personal Access Token (ghp_...)") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (enteredPat.isNotBlank()) {
                            viewModel.loginWithGitHubPat(enteredPat.trim())
                            enteredPat = ""
                            showPatDialog = false
                        }
                    },
                    enabled = enteredPat.isNotBlank()
                ) {
                    Text("Validate & Connect")
                }
            },
            dismissButton = {
                TextButton(onClick = { showPatDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }

    // 2. Risk Warning Dialog before Backup or Restore
    if (showGistWarningDialog) {
        AlertDialog(
            onDismissRequest = {
                showGistWarningDialog = false
                pendingGistAction = null
            },
            icon = { Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Security Notice & Risk Warning", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "• Secret Gists are UNLISTED, not private. Anyone with the gist link could view the raw file.\n" +
                        "• TeleVault uses client-side AES-256-GCM encryption with 600,000 PBKDF2 iterations so the data on GitHub is completely unreadable without your passphrase.\n" +
                        "• An MTProto session grants FULL account access. NEVER share your backup passphrase or token with anyone.\n" +
                        "• If you lose your passphrase, this backup CANNOT be decrypted or recovered.",
                        style = MaterialTheme.typography.bodySmall
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showGistWarningDialog = false
                        showGistPassphraseDialog = true
                    }
                ) {
                    Text("I Understand, Continue")
                }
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

    // 3. Backup Passphrase Entry Dialog
    if (showGistPassphraseDialog) {
        AlertDialog(
            onDismissRequest = {
                showGistPassphraseDialog = false
                pendingGistAction = null
                gistPassphrase = ""
            },
            icon = { Icon(Icons.Default.Lock, contentDescription = null, tint = MaterialTheme.colorScheme.primary) },
            title = {
                Text(
                    if (pendingGistAction == "BACKUP") "Enter Backup Passphrase" else "Enter Decryption Passphrase",
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        if (pendingGistAction == "BACKUP")
                            "Choose a strong passphrase to encrypt your credentials with AES-256-GCM (PBKDF2 600k iterations)."
                        else
                            "Enter the passphrase used when creating this backup to verify integrity and decrypt your credentials.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = gistPassphrase,
                        onValueChange = { gistPassphrase = it },
                        label = { Text("Passphrase") },
                        singleLine = true,
                        visualTransformation = PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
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
                ) {
                    Text(if (pendingGistAction == "BACKUP") "Encrypt & Backup" else "Decrypt & Restore")
                }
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

    // 4. Delete Gist Confirmation Dialog
    if (showDeleteGistConfirmDialog) {
        AlertDialog(
            onDismissRequest = { showDeleteGistConfirmDialog = false },
            icon = { Icon(Icons.Default.Delete, contentDescription = null, tint = MaterialTheme.colorScheme.error) },
            title = { Text("Delete Backup Gist?", fontWeight = FontWeight.Bold) },
            text = {
                Text(
                    "Are you sure you want to permanently delete your encrypted credentials gist from GitHub? This action cannot be undone.",
                    style = MaterialTheme.typography.bodyMedium
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showDeleteGistConfirmDialog = false
                        viewModel.deleteGistBackup()
                    },
                    colors = androidx.compose.material3.ButtonDefaults.buttonColors(containerColor = MaterialTheme.colorScheme.error)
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
