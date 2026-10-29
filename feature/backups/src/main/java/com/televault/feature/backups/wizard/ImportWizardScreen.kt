package com.televault.feature.backups.wizard

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.CloudDownload
import androidx.compose.material.icons.filled.CloudSync
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.automirrored.filled.InsertDriveFile
import androidx.compose.material.icons.filled.LockOpen
import androidx.compose.material.icons.filled.Storage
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
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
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
            shape = DialogShape,
            containerColor = SurfaceElevated,
            title = {
                Text(
                    "Enter Backup Password",
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Column(verticalArrangement = Arrangement.spacedBy(TeleVaultDimens.Space8)) {
                    Text(
                        "Please enter the password used to encrypt this backup vault. This will decrypt the database, configuration, and reconstruct your directory structure.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(TeleVaultDimens.Space4))
                    OutlinedTextField(
                        value = decryptPassword,
                        onValueChange = { decryptPassword = it },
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
                    text = "Decrypt & Inspect",
                    icon = Icons.Default.LockOpen,
                    onClick = {
                        if (decryptPassword.isNotBlank()) {
                            viewModel.decryptPendingBackupWithPassword(decryptPassword)
                            decryptPassword = ""
                        }
                    },
                    enabled = decryptPassword.isNotBlank()
                )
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
            TeleVaultTopBar(
                title = "Import Wizard",
                subtitle = "Multi-Device Snapshot Restore",
                onBackClick = onNavigateBack
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { paddingValues ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(TeleVaultDimens.Space16)
            ) {
                // Step Indicator Header
                StepProgressHeader(currentStep = uiState.currentStep)

                Spacer(modifier = Modifier.height(TeleVaultDimens.Space16))

                uiState.statusMessage?.let { msg ->
                    Surface(
                        shape = CardShape,
                        color = VioletPrimary.copy(alpha = 0.12f),
                        border = BorderStroke(1.dp, VioletPrimary.copy(alpha = 0.3f)),
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(bottom = TeleVaultDimens.Space16)
                    ) {
                        Text(
                            text = msg,
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurface,
                            modifier = Modifier.padding(TeleVaultDimens.Space12)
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
                    modifier = Modifier
                        .fillMaxSize()
                        .background(Color.Black.copy(alpha = 0.5f)),
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(color = CyanAccent)
                }
            }
        }
    }
}

@Composable
fun StepProgressHeader(currentStep: WizardStep) {
    val steps = listOf("Source", "Preview", "Strategy", "Explorer")

    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        steps.forEachIndexed { index, title ->
            val isActive = currentStep.ordinal == index
            val isDone = currentStep.ordinal > index

            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier.weight(1f, fill = false)
            ) {
                Surface(
                    shape = CircleShape,
                    color = when {
                        isActive -> VioletPrimary
                        isDone -> MaterialTheme.semanticColors.success
                        else -> MaterialTheme.colorScheme.surfaceVariant
                    },
                    modifier = Modifier.size(24.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        if (isDone) {
                            Icon(
                                Icons.Default.Check,
                                contentDescription = null,
                                tint = Color.Black,
                                modifier = Modifier.size(14.dp)
                            )
                        } else {
                            Text(
                                text = "${index + 1}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = if (isActive) Color.White else MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.width(TeleVaultDimens.Space6))

                Text(
                    text = title,
                    style = MaterialTheme.typography.labelSmall,
                    fontWeight = if (isActive) FontWeight.Bold else FontWeight.Normal,
                    color = when {
                        isActive -> VioletPrimary
                        isDone -> MaterialTheme.semanticColors.success
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    }
                )
            }

            if (index < steps.size - 1) {
                Box(
                    modifier = Modifier
                        .weight(1f)
                        .height(2.dp)
                        .padding(horizontal = TeleVaultDimens.Space4)
                        .background(
                            if (currentStep.ordinal > index) MaterialTheme.semanticColors.success
                            else MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.3f)
                        )
                )
            }
        }
    }
}

@Composable
fun SelectSourceStep(
    onSearchCloud: () -> Unit,
    onPickFile: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(TeleVaultDimens.Space16)) {
        Column {
            Text(
                text = "Choose Backup Source",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(TeleVaultDimens.Space4))
            Text(
                text = "Discover an encrypted backup snapshot from your connected Telegram account or import a local backup file.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CardShape)
                .clickable { onSearchCloud() },
            shape = CardShape,
            color = SurfaceCard,
            border = BorderStroke(1.dp, VioletPrimary.copy(alpha = 0.3f))
        ) {
            Row(
                modifier = Modifier.padding(TeleVaultDimens.Space16),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CardShape,
                    color = VioletPrimary.copy(alpha = 0.15f),
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.CloudSync,
                            contentDescription = null,
                            tint = CyanAccent,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(TeleVaultDimens.Space16))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Search Telegram Cloud",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(TeleVaultDimens.Space2))
                    Text(
                        "Finds latest #televault_backup_v1 from Saved Messages",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
            }
        }

        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CardShape)
                .clickable { onPickFile() },
            shape = CardShape,
            color = SurfaceCard,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f))
        ) {
            Row(
                modifier = Modifier.padding(TeleVaultDimens.Space16),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Surface(
                    shape = CardShape,
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier.size(48.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            Icons.Default.Storage,
                            contentDescription = null,
                            tint = VioletPrimary,
                            modifier = Modifier.size(24.dp)
                        )
                    }
                }
                Spacer(modifier = Modifier.width(TeleVaultDimens.Space16))
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        "Import Local File",
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Spacer(modifier = Modifier.height(TeleVaultDimens.Space2))
                    Text(
                        "Select a .tvvault or .db.enc file from local storage",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                Icon(
                    Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = null,
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(18.dp)
                )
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
    Column(verticalArrangement = Arrangement.spacedBy(TeleVaultDimens.Space16)) {
        Column {
            Text(
                text = "Backup Snapshot Decrypted",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(TeleVaultDimens.Space4))
            Text(
                text = "Decryption keys verified. Review the snapshot metrics before choosing your merge strategy.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        Surface(
            modifier = Modifier.fillMaxWidth(),
            shape = CardShape,
            color = SurfaceCard,
            border = BorderStroke(
                1.dp,
                Brush.linearGradient(listOf(MaterialTheme.semanticColors.success.copy(alpha = 0.5f), CyanAccent.copy(alpha = 0.3f)))
            )
        ) {
            Column(
                modifier = Modifier.padding(TeleVaultDimens.Space16),
                verticalArrangement = Arrangement.spacedBy(TeleVaultDimens.Space8)
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        Icons.Default.LockOpen,
                        contentDescription = null,
                        tint = MaterialTheme.semanticColors.success,
                        modifier = Modifier.size(22.dp)
                    )
                    Spacer(modifier = Modifier.width(TeleVaultDimens.Space8))
                    Text(
                        "AES-256-GCM Decryption Successful",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleSmall,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Spacer(modifier = Modifier.height(TeleVaultDimens.Space4))

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "Total Restorable Files:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        "$fileCount items",
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                }

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween
                ) {
                    Text(
                        "Total Payload Size:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Text(
                        formatBytes(totalBytes),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = CyanAccent
                    )
                }
            }
        }

        Spacer(modifier = Modifier.height(TeleVaultDimens.Space8))

        PrimaryButton(
            text = "Next: Choose Restore Strategy",
            icon = Icons.AutoMirrored.Filled.ArrowForward,
            onClick = onProceed,
            modifier = Modifier.fillMaxWidth()
        )
    }
}

@Composable
fun SelectStrategyStep(
    onSelectStrategy: (RestoreStrategy) -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(TeleVaultDimens.Space16)) {
        Column {
            Text(
                text = "Select Restore Strategy",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(TeleVaultDimens.Space4))
            Text(
                text = "Choose how cloud records integrate with your existing database.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }

        // Merge Strategy (Recommended)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CardShape)
                .clickable { onSelectStrategy(RestoreStrategy.MERGE) },
            shape = CardShape,
            color = SurfaceCard,
            border = BorderStroke(1.5.dp, MaterialTheme.semanticColors.success.copy(alpha = 0.5f))
        ) {
            Column(modifier = Modifier.padding(TeleVaultDimens.Space16)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Merge Strategy",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    SuggestionChip(
                        onClick = {},
                        label = { Text("Recommended", style = MaterialTheme.typography.labelSmall) },
                        colors = SuggestionChipDefaults.suggestionChipColors(
                            containerColor = MaterialTheme.semanticColors.success.copy(alpha = 0.15f),
                            labelColor = MaterialTheme.semanticColors.success
                        ),
                        border = null
                    )
                }
                Spacer(modifier = Modifier.height(TeleVaultDimens.Space4))
                Text(
                    "Preserves existing local database records and imports missing cloud media files and settings without duplicating file hashes.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        // Replace Strategy (Destructive)
        Surface(
            modifier = Modifier
                .fillMaxWidth()
                .clip(CardShape)
                .clickable { onSelectStrategy(RestoreStrategy.REPLACE) },
            shape = CardShape,
            color = SurfaceCard,
            border = BorderStroke(1.dp, MaterialTheme.semanticColors.warning.copy(alpha = 0.4f))
        ) {
            Column(modifier = Modifier.padding(TeleVaultDimens.Space16)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        "Replace Strategy",
                        fontWeight = FontWeight.Bold,
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    SuggestionChip(
                        onClick = {},
                        label = { Text("Destructive", style = MaterialTheme.typography.labelSmall) },
                        colors = SuggestionChipDefaults.suggestionChipColors(
                            containerColor = MaterialTheme.semanticColors.error.copy(alpha = 0.15f),
                            labelColor = MaterialTheme.semanticColors.error
                        ),
                        border = null
                    )
                }
                Spacer(modifier = Modifier.height(TeleVaultDimens.Space4))
                Text(
                    "⚠️ Destructive: Completely wipes and replaces all existing local database records and configuration with this imported snapshot.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.semanticColors.warning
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
        Surface(
            shape = CardShape,
            color = SurfaceCard,
            modifier = Modifier.fillMaxWidth()
        ) {
            Row(
                modifier = Modifier.padding(TeleVaultDimens.Space12),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Text(
                    text = "Directory: /${selectedDir?.fullPath ?: ""}",
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = CyanAccent,
                    modifier = Modifier.weight(1f)
                )
                if (selectedDir != vfsRoot && vfsRoot != null) {
                    FilledTonalButton(
                        onClick = { onSelectDir(vfsRoot) },
                        shape = ButtonShape,
                        colors = ButtonDefaults.filledTonalButtonColors(
                            containerColor = VioletPrimary.copy(alpha = 0.15f),
                            contentColor = VioletPrimary
                        )
                    ) {
                        Text("Root", style = MaterialTheme.typography.labelSmall)
                    }
                }
            }
        }

        Spacer(modifier = Modifier.height(TeleVaultDimens.Space12))

        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            verticalArrangement = Arrangement.spacedBy(TeleVaultDimens.Space8)
        ) {
            // List subdirectories
            selectedDir?.subdirectories?.values?.let { subdirs ->
                items(subdirs.toList()) { subDir ->
                    Surface(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CardShape)
                            .clickable { onSelectDir(subDir) },
                        shape = CardShape,
                        color = SurfaceCard,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.2f))
                    ) {
                        Row(
                            modifier = Modifier.padding(TeleVaultDimens.Space12),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Folder,
                                contentDescription = null,
                                tint = VioletPrimary,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(TeleVaultDimens.Space12))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    subDir.name,
                                    fontWeight = FontWeight.SemiBold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    "${subDir.totalFileCount} files (${formatBytes(subDir.totalSizeBytes)})",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            Icon(
                                Icons.AutoMirrored.Filled.ArrowForward,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.size(16.dp)
                            )
                        }
                    }
                }
            }

            // List files in current directory
            selectedDir?.files?.let { files ->
                items(files) { fileItem ->
                    Surface(
                        modifier = Modifier.fillMaxWidth(),
                        shape = CardShape,
                        color = SurfaceCard,
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.15f))
                    ) {
                        Row(
                            modifier = Modifier.padding(TeleVaultDimens.Space12),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.AutoMirrored.Filled.InsertDriveFile,
                                contentDescription = null,
                                tint = CyanAccent,
                                modifier = Modifier.size(20.dp)
                            )
                            Spacer(modifier = Modifier.width(TeleVaultDimens.Space12))
                            Column(modifier = Modifier.weight(1f)) {
                                Text(
                                    fileItem.fileName,
                                    fontWeight = FontWeight.Medium,
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Text(
                                    "${formatBytes(fileItem.fileSizeBytes)} • ${fileItem.relativePath}",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                            IconButton(onClick = { onDownloadFile(fileItem) }) {
                                Icon(
                                    Icons.Default.FileDownload,
                                    contentDescription = "Download",
                                    tint = VioletPrimary
                                )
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
