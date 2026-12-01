package com.televault.feature.folders

import android.Manifest
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.FileDownload
import androidx.compose.material.icons.filled.FileUpload
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.FolderOpen
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Warning
import com.televault.core.classifier.RuleFormat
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
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import com.televault.core.data.database.entity.FolderEntity
import com.televault.core.data.database.entity.RuleEntity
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
fun FoldersScreen(
    viewModel: FoldersViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val scrollState = rememberScrollState()
    val context = LocalContext.current

    var showAddRuleDialog by remember { mutableStateOf(false) }
    var showExportFormatDialog by remember { mutableStateOf(false) }

    val exportJsonLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/json")
    ) { uri: Uri? ->
        if (uri != null) viewModel.exportRulesToUri(uri, RuleFormat.JSON)
    }

    val exportCsvLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/csv")
    ) { uri: Uri? ->
        if (uri != null) viewModel.exportRulesToUri(uri, RuleFormat.CSV)
    }

    val importRulesLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument()
    ) { uri: Uri? ->
        if (uri != null) viewModel.importRulesFromUri(uri)
    }

    // Required media permissions based on Android API level
    val requiredPermissions = remember {
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
            listOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO,
                Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED
            )
        } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
            listOf(
                Manifest.permission.READ_MEDIA_IMAGES,
                Manifest.permission.READ_MEDIA_VIDEO
            )
        } else {
            listOf(Manifest.permission.READ_EXTERNAL_STORAGE)
        }
    }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        val hasPermission = results.values.any { it }
        if (hasPermission) {
            viewModel.runScan()
        } else {
            viewModel.onPermissionDenied()
        }
    }

    val onScanClicked: () -> Unit = {
        val hasPermission = requiredPermissions.any { perm ->
            ContextCompat.checkSelfPermission(context, perm) == PackageManager.PERMISSION_GRANTED
        }
        if (hasPermission) {
            viewModel.runScan()
        } else {
            val permissionsToRequest = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                requiredPermissions + listOf(Manifest.permission.POST_NOTIFICATIONS)
            } else {
                requiredPermissions
            }
            permissionLauncher.launch(permissionsToRequest.toTypedArray())
        }
    }

    // SAF folder picker launcher
    val safPickerLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocumentTree()
    ) { uri: Uri? ->
        if (uri != null) {
            viewModel.addSafFolder(uri)
        }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(modifier = Modifier.fillMaxSize()) {
            // TopBar
            TeleVaultTopBar(
                title = "Folders & Rules",
                subtitle = "Monitored directories & automated topic routing",
                actions = {
                    Button(
                        onClick = onScanClicked,
                        enabled = !uiState.isScanning,
                        shape = RoundedCornerShape(12.dp),
                        colors = ButtonDefaults.buttonColors(
                            containerColor = VioletPrimary,
                            contentColor = Color.White
                        )
                    ) {
                        if (uiState.isScanning) {
                            CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                            Spacer(modifier = Modifier.width(TeleVaultDimens.Space6))
                            Text("Scanning...")
                        } else {
                            Icon(Icons.Default.Refresh, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(TeleVaultDimens.Space4))
                            Text("Scan Now", fontWeight = FontWeight.Bold)
                        }
                    }
                }
            )

            Column(
                modifier = Modifier
                    .fillMaxSize()
                    .verticalScroll(scrollState)
                    .padding(horizontal = TeleVaultDimens.Space16, vertical = TeleVaultDimens.Space8)
            ) {
                // Scan Progress Status Banner
                if (uiState.scanProgressText.isNotBlank()) {
                    val isError = uiState.scanProgressText.startsWith("Scan error", ignoreCase = true) ||
                            uiState.scanProgressText.startsWith("Storage permission", ignoreCase = true)

                    val statusBg = if (isError) MaterialTheme.semanticColors.errorContainer else MaterialTheme.colorScheme.primaryContainer
                    val statusColor = if (isError) MaterialTheme.semanticColors.error else VioletPrimary

                    Surface(
                        shape = RoundedCornerShape(12.dp),
                        color = statusBg,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            if (uiState.isScanning) {
                                CircularProgressIndicator(modifier = Modifier.size(14.dp), strokeWidth = 2.dp, color = statusColor)
                                Spacer(modifier = Modifier.width(TeleVaultDimens.Space8))
                            } else if (isError) {
                                Icon(Icons.Default.Warning, contentDescription = null, modifier = Modifier.size(16.dp), tint = statusColor)
                                Spacer(modifier = Modifier.width(TeleVaultDimens.Space8))
                            } else {
                                Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(16.dp), tint = statusColor)
                                Spacer(modifier = Modifier.width(TeleVaultDimens.Space8))
                            }
                            Text(
                                text = uiState.scanProgressText,
                                style = MaterialTheme.typography.bodyMedium,
                                fontWeight = FontWeight.Medium,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }
                    }
                    Spacer(modifier = Modifier.height(TeleVaultDimens.Space16))
                }

                // 1. Interactive Rule Routing Simulator ("Which topic would this file go to?")
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CardShape)
                        .background(ObsidianSurfaceElevated)
                        .border(TeleVaultDimens.BorderThin, BorderHighlight, CardShape)
                        .padding(TeleVaultDimens.Space16)
                ) {
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Psychology, contentDescription = null, tint = VioletPrimary, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(TeleVaultDimens.Space8))
                            Text(
                                text = "Rule Router Simulator",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                        }

                        Spacer(modifier = Modifier.height(TeleVaultDimens.Space6))
                        Text(
                            text = "Test sample path to see instant topic resolution:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(TeleVaultDimens.Space12))

                        OutlinedTextField(
                            value = uiState.testFilePath,
                            onValueChange = viewModel::onTestPathChanged,
                            label = { Text("Sample File Path / Name") },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )

                        if (uiState.testResult != null) {
                            val res = uiState.testResult!!
                            Spacer(modifier = Modifier.height(TeleVaultDimens.Space12))
                            Surface(
                                shape = RoundedCornerShape(12.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant,
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Column(modifier = Modifier.padding(TeleVaultDimens.Space12)) {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.semanticColors.success, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(TeleVaultDimens.Space6))
                                        Text("Destination Topic: ", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        Text(
                                            text = "#${res.destinationTopic}",
                                            style = MaterialTheme.typography.bodyLarge,
                                            fontWeight = FontWeight.Bold,
                                            color = VioletPrimary
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(TeleVaultDimens.Space4))
                                    Text(
                                        text = if (res.matchedRuleName != null) "Matched Rule: ${res.matchedRuleName}" else "No custom rule matched (Default fallback)",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                    if (res.isEncrypted) {
                                        Spacer(modifier = Modifier.height(TeleVaultDimens.Space4))
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            Icon(Icons.Default.Lock, contentDescription = null, modifier = Modifier.size(13.dp), tint = MaterialTheme.semanticColors.warning)
                                            Spacer(modifier = Modifier.width(TeleVaultDimens.Space4))
                                            Text("Encrypted before upload", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.semanticColors.warning)
                                        }
                                    }
                                }
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(TeleVaultDimens.Space24))

                // 2. Monitored Storage Folders Section
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Monitored Folders", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        Text("SAF Tree Directories (${uiState.folders.size})", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    OutlinedButton(
                        onClick = { safPickerLauncher.launch(null) },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(TeleVaultDimens.Space4))
                        Text("Add Folder")
                    }
                }

                Spacer(modifier = Modifier.height(TeleVaultDimens.Space8))

                if (uiState.folders.isEmpty()) {
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clip(CardShape)
                            .background(ObsidianSurfaceElevated)
                            .padding(TeleVaultDimens.Space20),
                        contentAlignment = Alignment.Center
                    ) {
                        Text(
                            text = "No custom SAF folders added. Default MediaStore media (Camera, Pictures, Movies) are scanned automatically.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                } else {
                    Column(verticalArrangement = Arrangement.spacedBy(TeleVaultDimens.Space8)) {
                        uiState.folders.forEach { folder ->
                            FolderCard(
                                folder = folder,
                                onDelete = { viewModel.removeFolder(folder.id) }
                            )
                        }
                    }
                }

                Spacer(modifier = Modifier.height(TeleVaultDimens.Space24))

                // 3. Auto-Classification Rules Section ("IF pattern THEN topic")
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Column {
                        Text("Auto-Classification Rules", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
                        Text("${uiState.rules.size} routing rules configured", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }

                    Row(horizontalArrangement = Arrangement.spacedBy(TeleVaultDimens.Space6)) {
                        IconButton(onClick = viewModel::syncAllRuleTopics) {
                            Icon(Icons.Default.Sync, contentDescription = "Sync Topics", tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                        }
                        Button(
                            onClick = { showAddRuleDialog = true },
                            shape = RoundedCornerShape(12.dp),
                            colors = ButtonDefaults.buttonColors(containerColor = VioletPrimary)
                        ) {
                            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(TeleVaultDimens.Space4))
                            Text("Add Rule", fontWeight = FontWeight.Bold)
                        }
                    }
                }

                Spacer(modifier = Modifier.height(TeleVaultDimens.Space8))

                // Import / Export Rules Row
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(TeleVaultDimens.Space8)
                ) {
                    OutlinedButton(
                        onClick = {
                            importRulesLauncher.launch(
                                arrayOf("application/json", "text/csv", "text/comma-separated-values", "text/plain", "*/*")
                            )
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.FileDownload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(TeleVaultDimens.Space4))
                        Text("Import Rules")
                    }

                    OutlinedButton(
                        onClick = { showExportFormatDialog = true },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.weight(1f)
                    ) {
                        Icon(Icons.Default.FileUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(TeleVaultDimens.Space4))
                        Text("Export Rules")
                    }
                }

                if (!uiState.ruleActionMessage.isNullOrBlank()) {
                    Spacer(modifier = Modifier.height(TeleVaultDimens.Space8))
                    Surface(
                        shape = RoundedCornerShape(10.dp),
                        color = MaterialTheme.colorScheme.surfaceVariant,
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(horizontal = TeleVaultDimens.Space12, vertical = TeleVaultDimens.Space8),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                text = uiState.ruleActionMessage!!,
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurface,
                                modifier = Modifier.weight(1f)
                            )
                            IconButton(
                                onClick = viewModel::clearRuleActionMessage,
                                modifier = Modifier.size(24.dp)
                            ) {
                                Icon(Icons.Default.Close, contentDescription = "Dismiss", modifier = Modifier.size(16.dp))
                            }
                        }
                    }
                }

                Spacer(modifier = Modifier.height(TeleVaultDimens.Space8))

                // Readable "IF pattern THEN topic" Rules List
                Column(verticalArrangement = Arrangement.spacedBy(TeleVaultDimens.Space12)) {
                    uiState.rules.forEach { rule ->
                        RuleIfThenCard(
                            rule = rule,
                            onDelete = { viewModel.deleteRule(rule.id) }
                        )
                    }
                }

                Spacer(modifier = Modifier.height(TeleVaultDimens.Space32))
            }
        }
    }

    // Redesigned AddRuleDialog
    if (showAddRuleDialog) {
        AddRuleDialog(
            onDismiss = { showAddRuleDialog = false },
            onConfirm = { name, pattern, topic, encrypt ->
                viewModel.addRule(
                    name = name,
                    pathPattern = pattern,
                    filenamePattern = null,
                    mimePattern = null,
                    destinationTopic = topic,
                    isEncrypted = encrypt
                )
                showAddRuleDialog = false
            }
        )
    }

    // Export Format Picker Dialog (JSON or CSV)
    if (showExportFormatDialog) {
        AlertDialog(
            onDismissRequest = { showExportFormatDialog = false },
            shape = DialogShape,
            containerColor = ObsidianSurfaceElevated,
            title = {
                Text("Export Rules", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
            },
            text = {
                Text(
                    "Choose a file format to export your classification rules.",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = {
                        showExportFormatDialog = false
                        exportJsonLauncher.launch("televault_rules.json")
                    },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = VioletPrimary)
                ) {
                    Text("JSON", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                Row(horizontalArrangement = Arrangement.spacedBy(TeleVaultDimens.Space8)) {
                    TextButton(onClick = { showExportFormatDialog = false }) {
                        Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    OutlinedButton(
                        onClick = {
                            showExportFormatDialog = false
                            exportCsvLauncher.launch("televault_rules.csv")
                        },
                        shape = RoundedCornerShape(12.dp)
                    ) {
                        Text("CSV", fontWeight = FontWeight.Bold)
                    }
                }
            }
        )
    }

    // New Folder -> Create Topic Confirmation Dialog (Supergroup)
    val promptFolder = uiState.pendingTopicPromptFolder
    if (promptFolder != null) {
        AlertDialog(
            onDismissRequest = { viewModel.dismissCreateTopicForFolder(promptFolder) },
            shape = DialogShape,
            containerColor = ObsidianSurfaceElevated,
            title = {
                Text(
                    text = "Create Topic for \"$promptFolder\"?",
                    style = MaterialTheme.typography.titleMedium,
                    fontWeight = FontWeight.Bold
                )
            },
            text = {
                Text(
                    text = "A new folder \"$promptFolder\" was found. Since your upload destination is a Supergroup, would you like to create a new topic \"#$promptFolder\" and route files from this folder there?",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            },
            confirmButton = {
                Button(
                    onClick = { viewModel.confirmCreateTopicForFolder(promptFolder) },
                    shape = RoundedCornerShape(12.dp),
                    colors = ButtonDefaults.buttonColors(containerColor = VioletPrimary)
                ) {
                    Text("Create Topic", fontWeight = FontWeight.Bold)
                }
            },
            dismissButton = {
                TextButton(onClick = { viewModel.dismissCreateTopicForFolder(promptFolder) }) {
                    Text("Not Now", color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        )
    }
}

/**
 * Readable "IF pattern THEN topic" Rule Card
 */
@Composable
private fun RuleIfThenCard(
    rule: RuleEntity,
    onDelete: () -> Unit
) {
    val pattern = rule.pathPattern ?: rule.filenamePattern ?: rule.mimeTypePattern ?: ".*"
    val isDefault = rule.id <= 0

    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(ObsidianSurfaceElevated)
            .border(TeleVaultDimens.BorderThin, BorderSubtle, CardShape)
            .padding(TeleVaultDimens.Space16)
    ) {
        Column {
            // Header Row: Rule Name & Actions
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically
            ) {
                Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                    Text(
                        text = rule.name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    if (isDefault) {
                        Spacer(modifier = Modifier.width(TeleVaultDimens.Space6))
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = MaterialTheme.colorScheme.surfaceVariant
                        ) {
                            Text(
                                text = "SYSTEM",
                                style = MaterialTheme.typography.labelSmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                    }
                }

                if (!isDefault) {
                    IconButton(onClick = onDelete) {
                        Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.semanticColors.error, modifier = Modifier.size(18.dp))
                    }
                }
            }

            Spacer(modifier = Modifier.height(TeleVaultDimens.Space12))

            // Readable "IF pattern THEN topic" Block
            Surface(
                shape = RoundedCornerShape(10.dp),
                color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f),
                modifier = Modifier.fillMaxWidth()
            ) {
                Column(modifier = Modifier.padding(TeleVaultDimens.Space12)) {
                    // IF row
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "IF",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = CyanSecondary
                        )
                        Spacer(modifier = Modifier.width(TeleVaultDimens.Space6))
                        Text(
                            text = "path matches ",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Text(
                            text = pattern,
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }

                    Spacer(modifier = Modifier.height(TeleVaultDimens.Space6))

                    // THEN row
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            text = "THEN",
                            style = MaterialTheme.typography.labelSmall,
                            fontWeight = FontWeight.ExtraBold,
                            color = VioletPrimary
                        )
                        Spacer(modifier = Modifier.width(TeleVaultDimens.Space6))
                        Text(
                            text = "route to ",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Surface(
                            shape = RoundedCornerShape(6.dp),
                            color = VioletPrimary.copy(alpha = 0.2f)
                        ) {
                            Text(
                                text = "#${rule.destinationTopic}",
                                style = MaterialTheme.typography.labelSmall,
                                fontWeight = FontWeight.Bold,
                                color = VioletPrimary,
                                modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                            )
                        }
                        if (rule.isEncrypted) {
                            Spacer(modifier = Modifier.width(TeleVaultDimens.Space8))
                            Icon(Icons.Default.Lock, contentDescription = "Encrypted", tint = MaterialTheme.semanticColors.warning, modifier = Modifier.size(13.dp))
                            Spacer(modifier = Modifier.width(2.dp))
                            Text("Encrypted", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.semanticColors.warning)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun FolderCard(
    folder: FolderEntity,
    onDelete: () -> Unit
) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clip(CardShape)
            .background(ObsidianSurfaceElevated)
            .border(TeleVaultDimens.BorderThin, BorderSubtle, CardShape)
            .padding(TeleVaultDimens.Space12)
    ) {
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.weight(1f)) {
                Surface(
                    shape = CircleShape,
                    color = VioletPrimary.copy(alpha = 0.2f),
                    modifier = Modifier.size(36.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(Icons.Default.Folder, contentDescription = null, tint = VioletPrimary, modifier = Modifier.size(18.dp))
                    }
                }

                Spacer(modifier = Modifier.width(TeleVaultDimens.Space12))

                Column {
                    Text(
                        text = folder.displayName,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onSurface
                    )
                    Text(
                        text = folder.treeUri,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }

            IconButton(onClick = onDelete) {
                Icon(Icons.Default.Delete, contentDescription = "Delete", tint = MaterialTheme.semanticColors.error, modifier = Modifier.size(18.dp))
            }
        }
    }
}

@Composable
private fun AddRuleDialog(
    onDismiss: () -> Unit,
    onConfirm: (name: String, pattern: String, topic: String, encrypt: Boolean) -> Unit
) {
    var name by remember { mutableStateOf("") }
    var pattern by remember { mutableStateOf("") }
    var topic by remember { mutableStateOf("") }
    var encrypt by remember { mutableStateOf(false) }

    AlertDialog(
        onDismissRequest = onDismiss,
        shape = DialogShape,
        containerColor = ObsidianSurfaceElevated,
        title = {
            Text("Add Routing Rule", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
        },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(TeleVaultDimens.Space12)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("Rule Name (e.g. Cinema Movies)") },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                OutlinedTextField(
                    value = pattern,
                    onValueChange = { pattern = it },
                    label = { Text("Regex Pattern (e.g. (?i).*movies.*)") },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                OutlinedTextField(
                    value = topic,
                    onValueChange = { topic = it },
                    label = { Text("Destination Topic Name (e.g. Movies)") },
                    shape = RoundedCornerShape(12.dp),
                    modifier = Modifier.fillMaxWidth(),
                    singleLine = true
                )

                Row(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text("Encrypt with AES-256-GCM", style = MaterialTheme.typography.bodySmall)
                    Switch(
                        checked = encrypt,
                        onCheckedChange = { encrypt = it },
                        colors = SwitchDefaults.colors(checkedThumbColor = Color.White, checkedTrackColor = VioletPrimary)
                    )
                }
            }
        },
        confirmButton = {
            Button(
                onClick = {
                    if (name.isNotBlank() && pattern.isNotBlank() && topic.isNotBlank()) {
                        onConfirm(name, pattern, topic, encrypt)
                    }
                },
                enabled = name.isNotBlank() && pattern.isNotBlank() && topic.isNotBlank(),
                shape = RoundedCornerShape(12.dp),
                colors = ButtonDefaults.buttonColors(containerColor = VioletPrimary)
            ) {
                Text("Save Rule", fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text("Cancel", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    )
}
