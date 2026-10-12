package com.televault.feature.backups.wizard

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.InsertDriveFile
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Storage
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ImportWizardScreen(
    onNavigateBack: () -> Unit,
    viewModel: ImportWizardViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()

    var decryptPassword by remember { mutableStateOf("") }

    val filePickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri ->
        if (uri != null) {
            viewModel.processSelectedFileUri(uri)
        }
    }

    if (uiState.requiresPassword) {
        AlertDialog(
            onDismissRequest = {},
            title = { Text("Enter Backup Password", fontWeight = FontWeight.Bold) },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(
                        "Please enter the password used to encrypt this backup vault. This will decrypt the database, configuration, and reconstruct your directory structure.",
                        style = MaterialTheme.typography.bodySmall
                    )
                    OutlinedTextField(
                        value = decryptPassword,
                        onValueChange = { decryptPassword = it },
                        label = { Text("Password") },
                        singleLine = true,
                        visualTransformation = androidx.compose.ui.text.input.PasswordVisualTransformation(),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        if (decryptPassword.isNotBlank()) {
                            viewModel.decryptPendingBackupWithPassword(decryptPassword)
                            decryptPassword = ""
                        }
                    },
                    enabled = decryptPassword.isNotBlank()
                ) {
                    Text("Decrypt & Inspect")
                }
            },
            dismissButton = {
                TextButton(onClick = onNavigateBack) {
                    Text("Cancel")
                }
            }
        )
    }

    Scaffold(
        topBar = {
            TopAppBar(
                title = { Text("Multi-Device Import Wizard") },
                navigationIcon = {
                    IconButton(onClick = onNavigateBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                }
            )
        }
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(16.dp)
            ) {
                // Step Indicator Header
                StepProgressHeader(currentStep = uiState.currentStep)

                Spacer(modifier = Modifier.height(16.dp))

                uiState.statusMessage?.let { msg ->
                    Card(
                        colors = CardDefaults.cardColors(
                            containerColor = MaterialTheme.colorScheme.primaryContainer
                        ),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = 16.dp)
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodyMedium,
                            modifier = Modifier.padding(12.dp)
                        )
                    }
                }

                when (uiState.currentStep) {
                    WizardStep.SELECT_SOURCE -> {
                        SelectSourceStep(
                            onSearchCloud = { viewModel.searchCloudBackup() },
                            onPickFile = { filePickerLauncher.launch(arrayOf("*/*")) }
                        )
                    }
                    WizardStep.DECRYPT_PREVIEW -> {
                        DecryptPreviewStep(
                            fileCount = uiState.previewFileCount,
                            totalBytes = uiState.previewTotalBytes,
                            onProceed = { viewModel.proceedToStrategy() }
                        )
                    }
                    WizardStep.SELECT_STRATEGY -> {
                        SelectStrategyStep(
                            onSelectStrategy = { strategy -> viewModel.applyRestoreStrategy(strategy) }
                        )
                    }
                    WizardStep.DIRECTORY_EXPLORER -> {
                        DirectoryExplorerStep(
                            vfsRoot = uiState.vfsRoot,
                            selectedDir = uiState.selectedDirectory,
                            onSelectDir = { node -> viewModel.selectDirectory(node) },
                            onDownloadFile = { item -> viewModel.downloadFileToStorage(item) },
                            downloadedCount = uiState.downloadedFilesCount
                        )
                    }
                }
            }

            if (uiState.isLoading) {
                Box(
                    modifier = Modifier.fillMaxSize(),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator()
                }
            }
        }
    }
}

@Composable
fun StepProgressHeader(currentStep: WizardStep) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        val steps = listOf("1. Source", "2. Preview", "3. Strategy", "4. Explorer")
        steps.forEachIndexed { index, title ->
            val isActive = currentStep.ordinal == index
            val isDone = currentStep.ordinal > index
            Text(
                text = title,
                style = MaterialTheme.typography.labelSmall,
                fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                color = when {
                    isActive -> MaterialTheme.colorScheme.primary
                    isDone -> MaterialTheme.colorScheme.secondary
                    else -> MaterialTheme.colorScheme.outline
                }
            )
        }
    }
}

@Composable
fun SelectSourceStep(
    onSearchCloud: () -> Unit,
    onPickFile: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            text = "Choose Backup Source",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            text = "Discover an encrypted backup snapshot from your connected Telegram account or import a local backup file.",
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onSearchCloud() },
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.CloudSync, contentDescription = null, modifier = Modifier.size(36.dp))
                Spacer(modifier = Modifier.width(16.dp))
                Column {
                    Text("Search Telegram Cloud", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("Finds latest #televault_backup_v1 from Saved Messages", style = MaterialTheme.typography.bodySmall)
                }
            }
        }

        Card(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onPickFile() },
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Row(
                modifier = Modifier.padding(16.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.Storage, contentDescription = null, modifier = Modifier.size(36.dp))
                Spacer(modifier = Modifier.width(16.dp))
                Column {
                    Text("Import Local File", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                    Text("Select a .db.enc backup file from local storage", style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

@Composable
fun DecryptPreviewStep(
    fileCount: Int,
    totalBytes: Long,
    onProceed: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            text = "Backup Snapshot Decrypted",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )

        Card(
            modifier = Modifier.fillMaxWidth(),
            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
        ) {
            Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.LockOpen, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Tink AEAD Decryption Successful", fontWeight = FontWeight.Bold)
                }
                Spacer(modifier = Modifier.height(4.dp))
                Text("Total Restorable Files: $fileCount", style = MaterialTheme.typography.bodyMedium)
                Text(
                    text = "Total Payload Size: ${formatBytes(totalBytes)}",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
        }

        Button(
            onClick = onProceed,
            modifier = Modifier.fillMaxWidth()
        ) {
            Text("Next: Choose Restore Strategy")
        }
    }
}

@Composable
fun SelectStrategyStep(
    onSelectStrategy: (RestoreStrategy) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            text = "Select Restore Strategy",
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold
        )

        OutlinedCard(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onSelectStrategy(RestoreStrategy.MERGE) }
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Merge Strategy (Recommended)", fontWeight = FontWeight.Bold)
                Text(
                    "Preserves existing local files and adds missing cloud records without duplicating hashes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        OutlinedCard(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onSelectStrategy(RestoreStrategy.REPLACE) }
        ) {
            Column(modifier = Modifier.padding(16.dp)) {
                Text("Replace Strategy", fontWeight = FontWeight.Bold)
                Text(
                    "Replaces existing local records completely with the imported cloud snapshot.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun DirectoryExplorerStep(
    vfsRoot: VfsDirectoryNode?,
    selectedDir: VfsDirectoryNode?,
    onSelectDir: (VfsDirectoryNode) -> Unit,
    onDownloadFile: (RestoredFileItem) -> Unit,
    downloadedCount: Int
) {
    Column(modifier = Modifier.fillMaxSize()) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = "Directory: /${selectedDir?.fullPath ?: ""}",
                style = MaterialTheme.typography.titleSmall,
                fontWeight = FontWeight.Bold
            )
            if (selectedDir != vfsRoot && vfsRoot != null) {
                OutlinedButton(onClick = { onSelectDir(vfsRoot) }) {
                    Text("Root")
                }
            }
        }

        Spacer(modifier = Modifier.height(8.dp))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            // List subdirectories
            selectedDir?.subdirectories?.values?.let { subdirs ->
                items(subdirs.toList()) { subDir ->
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { onSelectDir(subDir) },
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                    ) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.Folder, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(subDir.name, fontWeight = FontWeight.Bold)
                                Text("${subDir.totalFileCount} files (${formatBytes(subDir.totalSizeBytes)})", style = MaterialTheme.typography.bodySmall)
                            }
                        }
                    }
                }
            }

            // List files in current directory
            selectedDir?.files?.let { files ->
                items(files) { fileItem ->
                    Card(modifier = Modifier.fillMaxWidth()) {
                        Row(
                            modifier = Modifier.padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(Icons.Default.InsertDriveFile, contentDescription = null)
                            Spacer(modifier = Modifier.width(12.dp))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(fileItem.fileName, fontWeight = FontWeight.Medium)
                                Text("${formatBytes(fileItem.fileSizeBytes)} • ${fileItem.relativePath}", style = MaterialTheme.typography.bodySmall)
                            }
                            IconButton(onClick = { onDownloadFile(fileItem) }) {
                                Icon(Icons.Default.FileDownload, contentDescription = "Download")
                            }
                        }
                    }
                }
            }
        }
    }
}

private fun formatBytes(bytes: Long): String {
    if (bytes <= 0) return "0 B"
    val units = arrayOf("B", "KB", "MB", "GB")
    val digitGroups = (Math.log10(bytes.toDouble()) / Math.log10(1024.0)).toInt().coerceIn(0, units.size - 1)
    return String.format("%.1f %s", bytes / Math.pow(1024.0, digitGroups.toDouble()), units[digitGroups])
}
