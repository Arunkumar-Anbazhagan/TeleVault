package com.televault.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Scaffold
import com.televault.core.ui.component.TeleVaultTopBar
import com.televault.core.ui.theme.ButtonShape
import com.televault.core.ui.theme.CardShape
import com.televault.core.ui.theme.ChipShape
import com.televault.core.ui.theme.CyanAccent
import com.televault.core.ui.theme.DialogShape
import com.televault.core.ui.theme.ObsidianSurfaceElevated
import com.televault.core.ui.theme.SurfaceCard
import com.televault.core.ui.theme.SurfaceElevated
import com.televault.core.ui.theme.TeleVaultDimens
import com.televault.core.ui.theme.VioletPrimary
import com.televault.core.ui.theme.semanticColors
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.FilterList
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Restore
import androidx.compose.material.icons.filled.Schedule
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.filled.Terminal
import androidx.compose.material.icons.filled.Wifi
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ElevatedCard
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.televault.core.telegram.tdlib.TdLibAuthState

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SettingsScreen(
    onNavigateToImportWizard: () -> Unit = {},
    viewModel: SettingsViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val prefs = uiState.preferences
    val scrollState = rememberScrollState()

    LifecycleResumeEffect(Unit) {
        viewModel.refreshBatteryOptimizationStatus()
        onPauseOrDispose { }
    }

    // Local states for proxy and auth editing
    var proxyHost by remember(prefs.proxyHost) { mutableStateOf(prefs.proxyHost) }
    var proxyPortStr by remember(prefs.proxyPort) { mutableStateOf(prefs.proxyPort.toString()) }
    var proxyType by remember(prefs.proxyType) { mutableStateOf(prefs.proxyType) }

    var tdApiIdStr by remember(prefs.telegramApiId) { mutableStateOf(if (prefs.telegramApiId > 0) prefs.telegramApiId.toString() else "") }
    var tdApiHash by remember(prefs.telegramApiHash) { mutableStateOf(prefs.telegramApiHash) }
    var tdPhone by remember { mutableStateOf("") }
    var tdCode by remember { mutableStateOf("") }
    var tdPassword by remember { mutableStateOf("") }

    var showChannelConfirmDialog by remember { mutableStateOf(false) }
    var showSupergroupConfirmDialog by remember { mutableStateOf(false) }
    var showGroupConfirmDialog by remember { mutableStateOf(false) }
    var groupInviteUserIdInput by remember { mutableStateOf("") }
    var showTimeDialog by remember { mutableStateOf(false) }
    var showLinkChatDialog by remember { mutableStateOf(false) }
    var linkTargetInput by remember { mutableStateOf("") }
    var channelSearchFilter by remember { mutableStateOf("") }

    Scaffold(
        topBar = {
            TeleVaultTopBar(
                title = "Settings",
                subtitle = "Engines, Sync & Resilience"
            )
        },
        containerColor = MaterialTheme.colorScheme.background
    ) { innerPadding ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(innerPadding)
                .padding(horizontal = TeleVaultDimens.Space16)
                .verticalScroll(scrollState)
        ) {
            Spacer(modifier = Modifier.height(TeleVaultDimens.Space8))

            // 0. Telegram Connection Engine Selector
            SectionHeader("Telegram Connection Engine", Icons.Default.Sync)
            ElevatedCard(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.elevatedCardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        // Bot Mode Button
                        Card(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { viewModel.setActiveConnectionMode("BOT_POOL") },
                            shape = RoundedCornerShape(12.dp),
                            border = if (prefs.activeConnectionMode == "BOT_POOL") BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                            colors = CardDefaults.cardColors(
                                containerColor = if (prefs.activeConnectionMode == "BOT_POOL") MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
                            )
                        ) {
                            Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Default.SmartToy, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("Bot Pool Mode", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                Text("< 50 MB / DoH", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }

                        // MTProto User Account Mode Button
                        Card(
                            modifier = Modifier
                                .weight(1f)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable { viewModel.setActiveConnectionMode("USER_ACCOUNT") },
                            shape = RoundedCornerShape(12.dp),
                            border = if (prefs.activeConnectionMode == "USER_ACCOUNT") BorderStroke(2.dp, MaterialTheme.colorScheme.primary) else null,
                            colors = CardDefaults.cardColors(
                                containerColor = if (prefs.activeConnectionMode == "USER_ACCOUNT") MaterialTheme.colorScheme.primaryContainer else MaterialTheme.colorScheme.surface
                            )
                        ) {
                            Column(modifier = Modifier.padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                                Icon(Icons.Default.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                                Spacer(modifier = Modifier.height(4.dp))
                                Text("User Account", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold)
                                Text("Unlimited (2/4 GB)", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    if (prefs.activeConnectionMode == "BOT_POOL") {
                        // Bot Mode Details & DNS Resilience
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Dns, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text("DNS-over-HTTPS (DoH) Resilience", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                Text("Active fallback: System DNS → Cloudflare 1.1.1.1 → Google 8.8.8.8", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        // Proxy settings for Bot Mode
                        SettingToggle(
                            title = "HTTP/SOCKS5 Proxy",
                            subtitle = "Route Bot API requests through a local or remote proxy",
                            checked = prefs.proxyEnabled,
                            onCheckedChange = { enabled ->
                                viewModel.setProxySettings(enabled, proxyHost, proxyPortStr.toIntOrNull() ?: 1080, proxyType)
                            }
                        )

                        if (prefs.proxyEnabled) {
                            Spacer(modifier = Modifier.height(8.dp))
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                OutlinedTextField(
                                    value = proxyHost,
                                    onValueChange = { proxyHost = it },
                                    label = { Text("Proxy Host") },
                                    placeholder = { Text("127.0.0.1") },
                                    modifier = Modifier.weight(2f),
                                    singleLine = true
                                )
                                OutlinedTextField(
                                    value = proxyPortStr,
                                    onValueChange = { proxyPortStr = it },
                                    label = { Text("Port") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    modifier = Modifier.weight(1f),
                                    singleLine = true
                                )
                            }
                            Spacer(modifier = Modifier.height(8.dp))
                            Button(
                                onClick = {
                                    viewModel.setProxySettings(true, proxyHost.trim(), proxyPortStr.trim().toIntOrNull() ?: 1080, proxyType)
                                },
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Text("Save Proxy Configuration")
                            }
                        }

                        Spacer(modifier = Modifier.height(12.dp))

                        OutlinedTextField(
                            value = prefs.supergroupChatId,
                            onValueChange = viewModel::setSupergroupId,
                            label = { Text("Supergroup Chat ID") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )

                        Spacer(modifier = Modifier.height(8.dp))

                        OutlinedTextField(
                            value = prefs.customBotApiServerUrl,
                            onValueChange = viewModel::setCustomBotApiUrl,
                            label = { Text("Custom Bot API Server URL (Optional)") },
                            placeholder = { Text("https://my-local-bot-api.example.com") },
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )
                    } else {
                        // User Account (MTProto / TDLib) Section
                        val authState = uiState.tdLibAuthState
                        if (authState is TdLibAuthState.Authenticated) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Row(
                                    modifier = Modifier.padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                                    Spacer(modifier = Modifier.width(10.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            text = "${authState.firstName} ${authState.lastName}".trim().ifEmpty { "Connected User" },
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold
                                        )
                                        if (!authState.username.isNullOrBlank()) {
                                            Text("@${authState.username}", style = MaterialTheme.typography.bodySmall)
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            if (authState.isPremium) {
                                                Icon(Icons.Default.Star, contentDescription = null, tint = MaterialTheme.colorScheme.tertiary, modifier = Modifier.size(12.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Telegram Premium · 4 GB File Limit", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold)
                                            } else {
                                                Text("Standard Account · 2 GB File Limit", style = MaterialTheme.typography.labelSmall)
                                            }
                                        }
                                    }
                                    OutlinedButton(onClick = viewModel::logOutTdLib) {
                                        Text("Log Out")
                                    }
                                }
                            }
                        } else if (uiState.isSessionConnecting) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
                            ) {
                                Row(
                                    modifier = Modifier.padding(14.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.5.dp)
                                    Spacer(modifier = Modifier.width(12.dp))
                                    Column(modifier = Modifier.weight(1f)) {
                                        Text(
                                            "Connecting to MTProto session...",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            "API ID: ${prefs.telegramApiId} · Connecting to Telegram Data Centers",
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                    Spacer(modifier = Modifier.width(8.dp))
                                    OutlinedButton(onClick = viewModel::logOutTdLib) {
                                        Text("Reset")
                                    }
                                }
                            }
                        } else if (uiState.hasConfiguredSession && (authState is TdLibAuthState.AwaitingPhoneNumber || authState is TdLibAuthState.AwaitingCode || authState is TdLibAuthState.AwaitingPassword || authState is TdLibAuthState.Error)) {
                            Card(
                                modifier = Modifier.fillMaxWidth(),
                                shape = RoundedCornerShape(12.dp),
                                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                            ) {
                                Column(modifier = Modifier.padding(12.dp)) {
                                    Text(
                                        "Complete MTProto Verification",
                                        style = MaterialTheme.typography.titleSmall,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Spacer(modifier = Modifier.height(8.dp))

                                    when (authState) {
                                        is TdLibAuthState.AwaitingPhoneNumber -> {
                                            OutlinedTextField(
                                                value = tdPhone,
                                                onValueChange = { tdPhone = it },
                                                label = { Text("Phone Number (+123...)") },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                                modifier = Modifier.fillMaxWidth(),
                                                singleLine = true
                                            )
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Button(
                                                onClick = { viewModel.sendTdLibPhoneNumber(tdPhone) },
                                                modifier = Modifier.fillMaxWidth(),
                                                enabled = !uiState.isTdLibBusy && tdPhone.isNotBlank()
                                            ) {
                                                Text("Send Verification Code")
                                            }
                                        }
                                        is TdLibAuthState.AwaitingCode -> {
                                            OutlinedTextField(
                                                value = tdCode,
                                                onValueChange = { tdCode = it },
                                                label = { Text("Verification Code") },
                                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                modifier = Modifier.fillMaxWidth(),
                                                singleLine = true
                                            )
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Button(
                                                onClick = { viewModel.sendTdLibCode(tdCode) },
                                                modifier = Modifier.fillMaxWidth(),
                                                enabled = !uiState.isTdLibBusy && tdCode.isNotBlank()
                                            ) {
                                                Text("Submit Code")
                                            }
                                        }
                                        is TdLibAuthState.AwaitingPassword -> {
                                            OutlinedTextField(
                                                value = tdPassword,
                                                onValueChange = { tdPassword = it },
                                                label = { Text("2FA Password") },
                                                visualTransformation = PasswordVisualTransformation(),
                                                modifier = Modifier.fillMaxWidth(),
                                                singleLine = true
                                            )
                                            Spacer(modifier = Modifier.height(6.dp))
                                            Button(
                                                onClick = { viewModel.sendTdLibPassword(tdPassword) },
                                                modifier = Modifier.fillMaxWidth(),
                                                enabled = !uiState.isTdLibBusy && tdPassword.isNotBlank()
                                            ) {
                                                Text("Unlock Account")
                                            }
                                        }
                                        is TdLibAuthState.Error -> {
                                            Text(
                                                text = "Connection Error: ${authState.message}",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.error
                                            )
                                            Spacer(modifier = Modifier.height(8.dp))
                                            Row(modifier = Modifier.fillMaxWidth()) {
                                                Button(
                                                    onClick = viewModel::retryConnectSession,
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Text("Retry")
                                                }
                                                Spacer(modifier = Modifier.width(8.dp))
                                                OutlinedButton(
                                                    onClick = viewModel::logOutTdLib,
                                                    modifier = Modifier.weight(1f)
                                                ) {
                                                    Text("Reset")
                                                }
                                            }
                                        }
                                        else -> Unit
                                    }
                                }
                            }
                        } else {
                            OutlinedTextField(
                                value = tdApiIdStr,
                                onValueChange = { tdApiIdStr = it },
                                label = { Text("Telegram API ID") },
                                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )
                            Spacer(modifier = Modifier.height(6.dp))
                            OutlinedTextField(
                                value = tdApiHash,
                                onValueChange = { tdApiHash = it },
                                label = { Text("Telegram API Hash") },
                                modifier = Modifier.fillMaxWidth(),
                                singleLine = true
                            )
                            Spacer(modifier = Modifier.height(8.dp))

                            OutlinedButton(
                                onClick = {
                                    viewModel.startTdLibAuth(tdApiIdStr.toIntOrNull() ?: 0, tdApiHash.trim())
                                },
                                modifier = Modifier.fillMaxWidth(),
                                enabled = !uiState.isTdLibBusy && tdApiIdStr.isNotBlank() && tdApiHash.isNotBlank()
                            ) {
                                Text("Connect MTProto Session")
                            }

                            Spacer(modifier = Modifier.height(8.dp))

                            when (authState) {
                                is TdLibAuthState.AwaitingPhoneNumber -> {
                                    OutlinedTextField(
                                        value = tdPhone,
                                        onValueChange = { tdPhone = it },
                                        label = { Text("Phone Number (+123...)") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                        modifier = Modifier.fillMaxWidth(),
                                        singleLine = true
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Button(
                                        onClick = { viewModel.sendTdLibPhoneNumber(tdPhone) },
                                        modifier = Modifier.fillMaxWidth(),
                                        enabled = !uiState.isTdLibBusy && tdPhone.isNotBlank()
                                    ) {
                                        Text("Send Verification Code")
                                    }
                                }
                                is TdLibAuthState.AwaitingCode -> {
                                    OutlinedTextField(
                                        value = tdCode,
                                        onValueChange = { tdCode = it },
                                        label = { Text("Verification Code") },
                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                        modifier = Modifier.fillMaxWidth(),
                                        singleLine = true
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Button(
                                        onClick = { viewModel.sendTdLibCode(tdCode) },
                                        modifier = Modifier.fillMaxWidth(),
                                        enabled = !uiState.isTdLibBusy && tdCode.isNotBlank()
                                    ) {
                                        Text("Submit Code")
                                    }
                                }
                                is TdLibAuthState.AwaitingPassword -> {
                                    OutlinedTextField(
                                        value = tdPassword,
                                        onValueChange = { tdPassword = it },
                                        label = { Text("2FA Password") },
                                        visualTransformation = PasswordVisualTransformation(),
                                        modifier = Modifier.fillMaxWidth(),
                                        singleLine = true
                                    )
                                    Spacer(modifier = Modifier.height(6.dp))
                                    Button(
                                        onClick = { viewModel.sendTdLibPassword(tdPassword) },
                                        modifier = Modifier.fillMaxWidth(),
                                        enabled = !uiState.isTdLibBusy && tdPassword.isNotBlank()
                                    ) {
                                        Text("Unlock Account")
                                    }
                                }
                                else -> Unit
                            }

                            if (uiState.tdLibError != null) {
                                Spacer(modifier = Modifier.height(6.dp))
                                Text(
                                    text = uiState.tdLibError!!,
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.error
                                )
                            }
                        }

                        if (uiState.hasConfiguredSession || authState is TdLibAuthState.Authenticated) {
                            Spacer(modifier = Modifier.height(14.dp))

                            // Dedicated MTProto Storage Destination Section

                                Text(
                                    "MTProto Storage Destination",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "Select where your media is backed up in your Telegram account:",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                Spacer(modifier = Modifier.height(10.dp))

                                // Dialog 1: Channel Confirmation Dialog
                                if (showChannelConfirmDialog) {
                                    AlertDialog(
                                        onDismissRequest = { showChannelConfirmDialog = false },
                                        title = { Text("Create Broadcast Channel") },
                                        text = {
                                            Column {
                                                Text(
                                                    "TeleVault will create a private broadcast channel named 'TeleVault Cloud (Channel)' via your MTProto user session.\n\n" +
                                                    "• Type: Broadcast Channel (megagroup=false, broadcast=true)\n" +
                                                    "• Uploads will stream into a single linear broadcast feed.\n" +
                                                    "• Verified chat type will be strictly enforced upon creation.",
                                                    style = MaterialTheme.typography.bodyMedium
                                                )
                                            }
                                        },
                                        confirmButton = {
                                            Button(
                                                onClick = {
                                                    showChannelConfirmDialog = false
                                                    viewModel.createTeleVaultCloudChannel()
                                                }
                                            ) {
                                                Text("Create Channel")
                                            }
                                        },
                                        dismissButton = {
                                            TextButton(onClick = { showChannelConfirmDialog = false }) {
                                                Text("Cancel")
                                            }
                                        }
                                    )
                                }

                                // Dialog 2: Supergroup Confirmation Dialog
                                if (showSupergroupConfirmDialog) {
                                    AlertDialog(
                                        onDismissRequest = { showSupergroupConfirmDialog = false },
                                        title = { Text("Create Supergroup Forum") },
                                        text = {
                                            Column {
                                                Text(
                                                    "TeleVault will create a private supergroup named 'TeleVault Cloud (Supergroup)' via your MTProto user session.\n\n" +
                                                    "• Type: Supergroup Forum (megagroup=true, broadcast=false, isForum=true)\n" +
                                                    "• Categorized topic threads ('Camera', 'WhatsApp', 'Backups') will be initialized.\n" +
                                                    "• Configured bots will be automatically added and promoted to administrators.",
                                                    style = MaterialTheme.typography.bodyMedium
                                                )
                                            }
                                        },
                                        confirmButton = {
                                            Button(
                                                onClick = {
                                                    showSupergroupConfirmDialog = false
                                                    viewModel.createTeleVaultCloudSupergroup()
                                                }
                                            ) {
                                                Text("Create Supergroup")
                                            }
                                        },
                                        dismissButton = {
                                            TextButton(onClick = { showSupergroupConfirmDialog = false }) {
                                                Text("Cancel")
                                            }
                                        }
                                    )
                                }

                                // Dialog 3: Basic Group Confirmation Dialog
                                if (showGroupConfirmDialog) {
                                    AlertDialog(
                                        onDismissRequest = { showGroupConfirmDialog = false },
                                        title = { Text("Create Basic Group") },
                                        text = {
                                            Column {
                                                Text(
                                                    "Telegram requires at least 2 participants to create a basic group (messages.createChat). A bot or user account must be invited.\n",
                                                    style = MaterialTheme.typography.bodyMedium
                                                )
                                                val defaultBot = uiState.availableBots.firstOrNull()
                                                if (defaultBot != null) {
                                                    Text(
                                                        "Inviting Bot: @${defaultBot.username} (ID: ${defaultBot.id})\n" +
                                                        "The bot will be invited and promoted as an administrator with upload permissions.",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        fontWeight = FontWeight.Medium
                                                    )
                                                    Spacer(modifier = Modifier.height(8.dp))
                                                    Text("Or enter a custom User / Bot ID to invite:", style = MaterialTheme.typography.labelSmall)
                                                    OutlinedTextField(
                                                        value = groupInviteUserIdInput,
                                                        onValueChange = { groupInviteUserIdInput = it },
                                                        placeholder = { Text(defaultBot.id.toString()) },
                                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                        modifier = Modifier.fillMaxWidth(),
                                                        singleLine = true
                                                    )
                                                } else {
                                                    Text(
                                                        "No bots found in your Bots tab. Telegram requires at least 2 members. Please enter a user or bot ID to invite:",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.error
                                                    )
                                                    Spacer(modifier = Modifier.height(8.dp))
                                                    OutlinedTextField(
                                                        value = groupInviteUserIdInput,
                                                        onValueChange = { groupInviteUserIdInput = it },
                                                        label = { Text("User or Bot ID") },
                                                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                                        modifier = Modifier.fillMaxWidth(),
                                                        singleLine = true
                                                    )
                                                }
                                            }
                                        },
                                        confirmButton = {
                                            val targetId = groupInviteUserIdInput.toLongOrNull() ?: uiState.availableBots.firstOrNull()?.id
                                            Button(
                                                onClick = {
                                                    showGroupConfirmDialog = false
                                                    viewModel.createTeleVaultBasicGroup(invitedUserId = targetId)
                                                },
                                                enabled = targetId != null && targetId > 0L
                                            ) {
                                                Text("Create Group")
                                            }
                                        },
                                        dismissButton = {
                                            TextButton(onClick = { showGroupConfirmDialog = false }) {
                                                Text("Cancel")
                                            }
                                        }
                                    )
                                }

                                // Dialog 4: Preflight Permission Failure Dialog with Fix Action
                                if (uiState.linkErrorWithFix != null) {
                                    val (errorMsg, fixAction) = uiState.linkErrorWithFix!!
                                    AlertDialog(
                                        onDismissRequest = viewModel::dismissLinkError,
                                        title = {
                                            Text("Preflight Permission Check Failed", color = MaterialTheme.colorScheme.error, fontWeight = FontWeight.Bold)
                                        },
                                        text = {
                                            Column {
                                                Text(errorMsg, style = MaterialTheme.typography.bodyMedium)
                                                Spacer(modifier = Modifier.height(12.dp))
                                                Text("How to Fix:", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.primary)
                                                Spacer(modifier = Modifier.height(4.dp))
                                                Text(fixAction, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        },
                                        confirmButton = {
                                            Button(onClick = viewModel::dismissLinkError) {
                                                Text("Got It")
                                            }
                                        }
                                    )
                                }

                                // Dialog 5: Link Existing Chat Dialog
                                if (showLinkChatDialog) {
                                    AlertDialog(
                                        onDismissRequest = { showLinkChatDialog = false },
                                        title = {
                                            Text("Link Existing Chat / Channel", fontWeight = FontWeight.Bold)
                                        },
                                        text = {
                                            Column(
                                                modifier = Modifier
                                                    .fillMaxWidth()
                                                    .heightIn(max = 450.dp)
                                                    .verticalScroll(rememberScrollState())
                                            ) {
                                                Text(
                                                    "Link any channel, supergroup, or forum group where your account has permission to post. Preflight checks will verify your permissions.",
                                                    style = MaterialTheme.typography.bodySmall,
                                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                                )
                                                Spacer(modifier = Modifier.height(12.dp))

                                                // Option: Use Saved Messages
                                                OutlinedButton(
                                                    onClick = {
                                                        showLinkChatDialog = false
                                                        viewModel.useSavedMessages()
                                                    },
                                                    modifier = Modifier.fillMaxWidth()
                                                ) {
                                                    Icon(Icons.Default.Person, contentDescription = null, modifier = Modifier.size(18.dp))
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Text("Use Saved Messages (Self Chat)")
                                                }

                                                Spacer(modifier = Modifier.height(16.dp))
                                                Text("Link by Username, Link, or ID:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                                Spacer(modifier = Modifier.height(6.dp))
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    OutlinedTextField(
                                                        value = linkTargetInput,
                                                        onValueChange = { linkTargetInput = it },
                                                        placeholder = { Text("@channel, invite link, ID") },
                                                        modifier = Modifier.weight(1f),
                                                        singleLine = true
                                                    )
                                                    Spacer(modifier = Modifier.width(8.dp))
                                                    Button(
                                                        onClick = {
                                                            if (linkTargetInput.isNotBlank()) {
                                                                viewModel.linkExistingChat(linkTargetInput) { success ->
                                                                    if (success) {
                                                                        showLinkChatDialog = false
                                                                        linkTargetInput = ""
                                                                    }
                                                                }
                                                            }
                                                        },
                                                        enabled = linkTargetInput.isNotBlank() && !uiState.isTdLibBusy
                                                    ) {
                                                        Text("Link")
                                                    }
                                                }

                                                Spacer(modifier = Modifier.height(16.dp))
                                                Row(
                                                    modifier = Modifier.fillMaxWidth(),
                                                    horizontalArrangement = Arrangement.SpaceBetween,
                                                    verticalAlignment = Alignment.CenterVertically
                                                ) {
                                                    Text("Your Telegram Chats & Channels:", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                                                    TextButton(onClick = viewModel::loadUserChannels) {
                                                        Text("Refresh")
                                                    }
                                                }

                                                OutlinedTextField(
                                                    value = channelSearchFilter,
                                                    onValueChange = { channelSearchFilter = it },
                                                    placeholder = { Text("Search your chats...") },
                                                    modifier = Modifier.fillMaxWidth(),
                                                    singleLine = true
                                                )
                                                Spacer(modifier = Modifier.height(8.dp))

                                                val filteredChannels = remember(uiState.userChannels, channelSearchFilter) {
                                                    if (channelSearchFilter.isBlank()) uiState.userChannels
                                                    else uiState.userChannels.filter { it.title.contains(channelSearchFilter, ignoreCase = true) }
                                                }

                                                if (filteredChannels.isEmpty()) {
                                                    Text(
                                                        if (uiState.userChannels.isEmpty()) "No chats loaded yet. Tap 'Refresh' above." else "No chats matching '$channelSearchFilter'.",
                                                        style = MaterialTheme.typography.bodySmall,
                                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                                        modifier = Modifier.padding(vertical = 8.dp)
                                                    )
                                                } else {
                                                    filteredChannels.forEach { channel ->
                                                        Card(
                                                            modifier = Modifier
                                                                .fillMaxWidth()
                                                                .padding(vertical = 4.dp),
                                                            shape = RoundedCornerShape(8.dp),
                                                            colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.6f))
                                                        ) {
                                                            Row(
                                                                modifier = Modifier
                                                                    .fillMaxWidth()
                                                                    .padding(8.dp),
                                                                verticalAlignment = Alignment.CenterVertically,
                                                                horizontalArrangement = Arrangement.SpaceBetween
                                                            ) {
                                                                Column(modifier = Modifier.weight(1f)) {
                                                                    Text(channel.title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
                                                                    val typeBadge = when {
                                                                        channel.isForum -> "Forum Group"
                                                                        channel.isChannel -> "Channel"
                                                                        else -> "Group"
                                                                    }
                                                                    Text(
                                                                        "$typeBadge · ID: ${channel.chatId}",
                                                                        style = MaterialTheme.typography.labelSmall,
                                                                        color = MaterialTheme.colorScheme.primary
                                                                    )
                                                                }
                                                                Button(
                                                                    onClick = {
                                                                        viewModel.linkExistingChat(channel.chatId.toString()) { success ->
                                                                            if (success) showLinkChatDialog = false
                                                                        }
                                                                    },
                                                                    enabled = !uiState.isTdLibBusy
                                                                ) {
                                                                    Text("Select")
                                                                }
                                                            }
                                                         }
                                                     }
                                                 }
                                             }
                                         },
                                         confirmButton = {},
                                         dismissButton = {
                                             TextButton(onClick = { showLinkChatDialog = false }) {
                                                 Text("Close")
                                             }
                                         }
                                     )
                                 }

                                 // Active Destination Management Card
                                 ElevatedCard(
                                     modifier = Modifier.fillMaxWidth(),
                                     shape = RoundedCornerShape(12.dp),
                                     colors = CardDefaults.elevatedCardColors(
                                         containerColor = MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.35f)
                                     )
                                 ) {
                                     Column(modifier = Modifier.fillMaxWidth().padding(14.dp)) {
                                         Row(verticalAlignment = Alignment.CenterVertically) {
                                             Icon(Icons.Default.CloudDone, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(22.dp))
                                             Spacer(modifier = Modifier.width(8.dp))
                                             Text(
                                                 "Current Backup Destination",
                                                 style = MaterialTheme.typography.titleSmall,
                                                 fontWeight = FontWeight.Bold
                                             )
                                         }
                                         Spacer(modifier = Modifier.height(6.dp))

                                         if (prefs.mtprotoTargetChatId != 0L) {
                                             Text(
                                                 text = prefs.mtprotoTargetTitle.ifBlank { "Telegram Chat" },
                                                 style = MaterialTheme.typography.bodyLarge,
                                                 fontWeight = FontWeight.ExtraBold,
                                                 color = MaterialTheme.colorScheme.primary
                                             )
                                             Text(
                                                 text = "Type: ${prefs.mtprotoTargetType} · Chat ID: ${prefs.mtprotoTargetChatId}",
                                                 style = MaterialTheme.typography.labelMedium,
                                                 color = MaterialTheme.colorScheme.onSurfaceVariant
                                             )
                                         } else {
                                             Text(
                                                 text = "No chat or channel linked yet.",
                                                 style = MaterialTheme.typography.bodyMedium,
                                                 color = MaterialTheme.colorScheme.error
                                             )
                                         }

                                         Spacer(modifier = Modifier.height(12.dp))

                                         Row(
                                             modifier = Modifier.fillMaxWidth(),
                                             horizontalArrangement = Arrangement.spacedBy(8.dp)
                                         ) {
                                             Button(
                                                 onClick = {
                                                     showLinkChatDialog = true
                                                     viewModel.loadUserChannels()
                                                 },
                                                 modifier = Modifier.weight(1f),
                                                 enabled = !uiState.isTdLibBusy && uiState.tdLibAuthState is TdLibAuthState.Authenticated
                                             ) {
                                                 Text("Link Existing Chat")
                                             }

                                             OutlinedButton(
                                                 onClick = viewModel::reconcileChatNow,
                                                 modifier = Modifier.weight(1f),
                                                 enabled = !uiState.isReconciling && !uiState.isTdLibBusy && prefs.mtprotoTargetChatId != 0L
                                             ) {
                                                 if (uiState.isReconciling) {
                                                     CircularProgressIndicator(
                                                         modifier = Modifier.size(16.dp),
                                                         strokeWidth = 2.dp,
                                                         color = MaterialTheme.colorScheme.primary
                                                     )
                                                     Spacer(modifier = Modifier.width(6.dp))
                                                     Text("Scanning...")
                                                 } else {
                                                     Icon(Icons.Default.Sync, contentDescription = null, modifier = Modifier.size(16.dp))
                                                     Spacer(modifier = Modifier.width(4.dp))
                                                     Text("Re-scan History")
                                                 }
                                             }
                                         }
                                     }
                                 }

                                 Spacer(modifier = Modifier.height(14.dp))
                                 Text(
                                     "Or Create / Switch To:",
                                     style = MaterialTheme.typography.labelLarge,
                                     fontWeight = FontWeight.Bold,
                                     color = MaterialTheme.colorScheme.onSurfaceVariant
                                 )
                                 Spacer(modifier = Modifier.height(8.dp))

                                 // Option 1: Saved Messages
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (prefs.mtprotoTargetType == "SAVED_MESSAGES")
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                        else
                                            MaterialTheme.colorScheme.surface
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    "Saved Messages",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                if (prefs.mtprotoTargetType == "SAVED_MESSAGES") {
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        "ACTIVE · Private Chat",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        fontWeight = FontWeight.ExtraBold
                                                    )
                                                }
                                            }
                                            Text(
                                                "Completely private chat with yourself. Zero setup needed.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (prefs.mtprotoTargetType == "SAVED_MESSAGES" && prefs.mtprotoTargetChatId != 0L) {
                                                Text(
                                                    "Type: Private Chat (Self) · ID: ${prefs.mtprotoTargetChatId}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        if (prefs.mtprotoTargetType != "SAVED_MESSAGES") {
                                            OutlinedButton(
                                                onClick = viewModel::useSavedMessages,
                                                enabled = !uiState.isTdLibBusy && uiState.tdLibAuthState is TdLibAuthState.Authenticated
                                            ) {
                                                Text(if (uiState.tdLibAuthState is TdLibAuthState.Authenticated) "Use" else "Connecting...")
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                // Option 2: TeleVault Cloud (Broadcast Channel)
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (prefs.mtprotoTargetType == "CHANNEL")
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                        else
                                            MaterialTheme.colorScheme.surface
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    "TeleVault Cloud (Channel)",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                if (prefs.mtprotoTargetType == "CHANNEL") {
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        "ACTIVE · Broadcast Channel",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        fontWeight = FontWeight.ExtraBold
                                                    )
                                                }
                                            }
                                            Text(
                                                "Private broadcast feed dedicated exclusively to your vault uploads.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (prefs.mtprotoTargetType == "CHANNEL" && prefs.mtprotoTargetChatId != 0L) {
                                                Text(
                                                    "Type: Broadcast Channel (megagroup=false, broadcast=true) · ID: ${prefs.mtprotoTargetChatId}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        if (prefs.mtprotoTargetType != "CHANNEL") {
                                            OutlinedButton(
                                                onClick = { showChannelConfirmDialog = true },
                                                enabled = !uiState.isTdLibBusy && uiState.tdLibAuthState is TdLibAuthState.Authenticated
                                            ) {
                                                Text(if (uiState.tdLibAuthState is TdLibAuthState.Authenticated) "Connect" else "Connecting...")
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                // Option 3: TeleVault Cloud (Supergroup Forum)
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (prefs.mtprotoTargetType == "SUPERGROUP")
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                        else
                                            MaterialTheme.colorScheme.surface
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    "TeleVault Cloud (Supergroup)",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                if (prefs.mtprotoTargetType == "SUPERGROUP") {
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        "ACTIVE · Supergroup Forum",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        fontWeight = FontWeight.ExtraBold
                                                    )
                                                }
                                            }
                                            Text(
                                                "Supergroup with categorized topic sections (Camera, WhatsApp, Backups, etc.).",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (prefs.mtprotoTargetType == "SUPERGROUP" && prefs.mtprotoTargetChatId != 0L) {
                                                Text(
                                                    "Type: Supergroup Forum (megagroup=true, broadcast=false, topics) · ID: ${prefs.mtprotoTargetChatId}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        if (prefs.mtprotoTargetType != "SUPERGROUP") {
                                            OutlinedButton(
                                                onClick = { showSupergroupConfirmDialog = true },
                                                enabled = !uiState.isTdLibBusy && uiState.tdLibAuthState is TdLibAuthState.Authenticated
                                            ) {
                                                Text(if (uiState.tdLibAuthState is TdLibAuthState.Authenticated) "Connect" else "Connecting...")
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(8.dp))

                                // Option 4: TeleVault Group (Basic Group)
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(
                                        containerColor = if (prefs.mtprotoTargetType == "BASIC_GROUP")
                                            MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                        else
                                            MaterialTheme.colorScheme.surface
                                    )
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(
                                                    "TeleVault Group (Basic Group)",
                                                    style = MaterialTheme.typography.titleSmall,
                                                    fontWeight = FontWeight.Bold
                                                )
                                                if (prefs.mtprotoTargetType == "BASIC_GROUP") {
                                                    Spacer(modifier = Modifier.width(6.dp))
                                                    Text(
                                                        "ACTIVE · Basic Group",
                                                        style = MaterialTheme.typography.labelSmall,
                                                        color = MaterialTheme.colorScheme.primary,
                                                        fontWeight = FontWeight.ExtraBold
                                                    )
                                                }
                                            }
                                            Text(
                                                "Standard 2+ member group with your bot invited and promoted as administrator.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                            if (prefs.mtprotoTargetType == "BASIC_GROUP" && prefs.mtprotoTargetChatId != 0L) {
                                                Text(
                                                    "Type: Basic Group (Standard Group) · ID: ${prefs.mtprotoTargetChatId}",
                                                    style = MaterialTheme.typography.labelSmall,
                                                    color = MaterialTheme.colorScheme.primary
                                                )
                                            }
                                        }
                                        Spacer(modifier = Modifier.width(8.dp))
                                        if (prefs.mtprotoTargetType != "BASIC_GROUP") {
                                            OutlinedButton(
                                                onClick = { showGroupConfirmDialog = true },
                                                enabled = !uiState.isTdLibBusy && uiState.tdLibAuthState is TdLibAuthState.Authenticated
                                            ) {
                                                Text(if (uiState.tdLibAuthState is TdLibAuthState.Authenticated) "Create Group" else "Connecting...")
                                            }
                                        }
                                    }
                                }

                                Spacer(modifier = Modifier.height(10.dp))

                                // Rule-Based Forum Topics Sync / Create
                                Card(
                                    modifier = Modifier.fillMaxWidth(),
                                    shape = RoundedCornerShape(12.dp),
                                    colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                                ) {
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(12.dp),
                                        verticalAlignment = Alignment.CenterVertically,
                                        horizontalArrangement = Arrangement.SpaceBetween
                                    ) {
                                        Column(modifier = Modifier.weight(1f)) {
                                            Text(
                                                "Rule-Based Forum Topics",
                                                style = MaterialTheme.typography.titleSmall,
                                                fontWeight = FontWeight.Bold
                                            )
                                            Text(
                                                "Create separate forum topics for your active classification rules (Camera, WhatsApp, Screenshots, etc.) in your linked group.",
                                                style = MaterialTheme.typography.bodySmall,
                                                color = MaterialTheme.colorScheme.onSurfaceVariant
                                            )
                                        }
                                        Spacer(modifier = Modifier.width(10.dp))
                                        Button(
                                            onClick = viewModel::createRuleTopics,
                                            enabled = !uiState.isTdLibBusy && (prefs.mtprotoTargetChatId != 0L || prefs.supergroupChatId.isNotBlank())
                                        ) {
                                            if (uiState.isTdLibBusy) {
                                                CircularProgressIndicator(
                                                    modifier = Modifier.size(16.dp),
                                                    color = MaterialTheme.colorScheme.onPrimary,
                                                    strokeWidth = 2.dp
                                                )
                                                Spacer(modifier = Modifier.width(6.dp))
                                                Text("Creating...")
                                            } else {
                                                Text("Create Topics")
                                            }
                                        }
                                    }
                                }

                                val channelStatus = uiState.channelActionStatus
                                if (!channelStatus.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "✓ $channelStatus",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.primary,
                                        fontWeight = FontWeight.Bold
                                    )
                                }
                            }
                        }
                    }
                }



            Spacer(modifier = Modifier.height(20.dp))

            // 1. Rich Caption Template Editor & Live Preview
            SectionHeader("Captions & Metadata Format", Icons.Default.Description)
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
                        Text("Caption Template", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)

                        TextButton(onClick = viewModel::resetCaptionTemplate) {
                            Icon(Icons.Default.Restore, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(4.dp))
                            Text("Reset")
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    OutlinedTextField(
                        value = prefs.captionTemplate,
                        onValueChange = viewModel::updateCaptionTemplate,
                        modifier = Modifier.fillMaxWidth(),
                        minLines = 6,
                        maxLines = 10,
                        textStyle = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Live Preview Box
                    Text("Live Caption Preview (HTML Mode):", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold)
                    Spacer(modifier = Modifier.height(6.dp))
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Text(
                            text = uiState.liveCaptionPreview,
                            modifier = Modifier.padding(12.dp),
                            style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace),
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Privacy toggles
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Hide relative path (Show filename only)", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = prefs.hideRelativePath, onCheckedChange = viewModel::setHideRelativePath)
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text("Hide hardware device ID", style = MaterialTheme.typography.bodyMedium)
                        Switch(checked = prefs.hideDeviceId, onCheckedChange = viewModel::setHideDeviceId)
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Media Previews & File Format
            SectionHeader("Media Previews & File Format", Icons.Default.Image)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    SettingToggle(
                        title = "Upload Preview Images",
                        subtitle = "Send an auxiliary viewable photo preview into chat prior to uploading the original file",
                        checked = prefs.uploadPreviewsEnabled,
                        onCheckedChange = viewModel::setUploadPreviewsEnabled
                    )

                    if (prefs.uploadPreviewsEnabled) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Preview Resolution",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            text = "Choose the maximum resolution for generated preview images sent to chat:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                        Spacer(modifier = Modifier.height(10.dp))

                        val previewOptions = listOf(
                            Triple("LOW", "Low (480p)", "Max 480px · 75% quality. Fast uploads, minimal data."),
                            Triple("MEDIUM", "Medium (720p) · Recommended", "Max 720px · 80% quality. Optimal balance of clarity and size."),
                            Triple("HIGH", "High (1080p)", "Max 1080px · 85% quality. High-definition preview details.")
                        )

                        previewOptions.forEach { (key, title, subtitle) ->
                            Card(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 4.dp)
                                    .clickable { viewModel.setPreviewResolution(key) },
                                shape = RoundedCornerShape(10.dp),
                                colors = CardDefaults.cardColors(
                                    containerColor = if (prefs.previewResolution == key)
                                        MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                                    else
                                        MaterialTheme.colorScheme.surface
                                )
                            ) {
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    RadioButton(
                                        selected = prefs.previewResolution == key,
                                        onClick = { viewModel.setPreviewResolution(key) }
                                    )
                                    Spacer(modifier = Modifier.width(8.dp))
                                    Column {
                                        Text(
                                            title,
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.SemiBold
                                        )
                                        Text(
                                            subtitle,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    // Notice: Files are always uploaded as Documents
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(10.dp),
                        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface)
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Icon(
                                Icons.Default.Description,
                                contentDescription = null,
                                tint = MaterialTheme.colorScheme.primary,
                                modifier = Modifier.size(24.dp)
                            )
                            Spacer(modifier = Modifier.width(12.dp))
                            Column {
                                Text(
                                    "Original Files Always As Document Format",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.SemiBold
                                )
                                Text(
                                    "All media files are uploaded strictly as uncompressed documents (InputMessageDocument / sendDocument) to preserve original byte-for-byte fidelity without Telegram compression.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Backup & Upload Schedule Section
            SectionHeader("Backup & Upload Schedule", Icons.Default.Schedule)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text(
                        "Upload Trigger & Schedule",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Text(
                        "Choose when TeleVault scans your device and uploads your media:",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(12.dp))

                    // Mode 1: As soon as detected
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.setBackupScheduleMode("AS_SOON_AS_DETECTED") },
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (prefs.backupScheduleMode == "AS_SOON_AS_DETECTED")
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                            else
                                MaterialTheme.colorScheme.surface
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = prefs.backupScheduleMode == "AS_SOON_AS_DETECTED",
                                onClick = { viewModel.setBackupScheduleMode("AS_SOON_AS_DETECTED") }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    "As Soon as Detected (Real-time)",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "Real-time MediaStore ContentObserver automatically scans, categorizes, and queues new photos and videos immediately upon capture.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Mode 2: Scheduled Daily
                    val formattedScheduledTime = remember(prefs.scheduledBackupHour, prefs.scheduledBackupMinute) {
                        val h = prefs.scheduledBackupHour
                        val m = prefs.scheduledBackupMinute
                        val amPm = if (h < 12) "AM" else "PM"
                        val displayH = when {
                            h == 0 -> 12
                            h > 12 -> h - 12
                            else -> h
                        }
                        String.format("%02d:%02d %s", displayH, m, amPm)
                    }

                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.setBackupScheduleMode("SCHEDULED") },
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (prefs.backupScheduleMode == "SCHEDULED")
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                            else
                                MaterialTheme.colorScheme.surface
                        )
                    ) {
                        Column(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp)
                        ) {
                            Row(
                                modifier = Modifier.fillMaxWidth(),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                RadioButton(
                                    selected = prefs.backupScheduleMode == "SCHEDULED",
                                    onClick = { viewModel.setBackupScheduleMode("SCHEDULED") }
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column(modifier = Modifier.weight(1f)) {
                                    Text(
                                        "Scheduled at Custom Time (Daily)",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        "Runs an automated daily scan and backup at your chosen time via background WorkManager.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (prefs.backupScheduleMode == "SCHEDULED") {
                                Spacer(modifier = Modifier.height(10.dp))
                                Row(
                                    modifier = Modifier
                                        .fillMaxWidth()
                                        .padding(start = 40.dp),
                                    verticalAlignment = Alignment.CenterVertically,
                                    horizontalArrangement = Arrangement.SpaceBetween
                                ) {
                                    Column {
                                        Text(
                                            "Scheduled Time:",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                        Text(
                                            formattedScheduledTime,
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.ExtraBold,
                                            color = MaterialTheme.colorScheme.primary
                                        )
                                    }
                                    Button(
                                        onClick = { showTimeDialog = true },
                                        shape = RoundedCornerShape(8.dp)
                                    ) {
                                        Icon(Icons.Default.Schedule, contentDescription = null, modifier = Modifier.size(16.dp))
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Text("Change Time")
                                    }
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(8.dp))

                    // Mode 3: Manual Only
                    Card(
                        modifier = Modifier
                            .fillMaxWidth()
                            .clickable { viewModel.setBackupScheduleMode("MANUAL") },
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (prefs.backupScheduleMode == "MANUAL")
                                MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.5f)
                            else
                                MaterialTheme.colorScheme.surface
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = prefs.backupScheduleMode == "MANUAL",
                                onClick = { viewModel.setBackupScheduleMode("MANUAL") }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Column {
                                Text(
                                    "Manual Only",
                                    style = MaterialTheme.typography.bodyMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Text(
                                    "Background observers and daily schedules are disabled. Media will only be uploaded when you trigger a backup manually.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Run Backup Now button
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween
                    ) {
                        Column(modifier = Modifier.weight(1f)) {
                            Text(
                                "Manual Backup Trigger",
                                style = MaterialTheme.typography.titleSmall,
                                fontWeight = FontWeight.Bold
                            )
                            Text(
                                "Immediately scan for new photos and launch upload queue",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = viewModel::runBackupNow,
                            shape = RoundedCornerShape(10.dp)
                        ) {
                            Icon(Icons.Default.CloudUpload, contentDescription = null, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(6.dp))
                            Text("Run Backup Now")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // 2. Network & Battery Rules
            SectionHeader("Network & Battery Constraints", Icons.Default.Wifi)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    val context = LocalContext.current
                    Card(
                        modifier = Modifier.fillMaxWidth(),
                        shape = RoundedCornerShape(12.dp),
                        colors = CardDefaults.cardColors(
                            containerColor = if (uiState.isBatteryOptimizationIgnored)
                                MaterialTheme.colorScheme.surface
                            else
                                MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.35f)
                        )
                    ) {
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(12.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.SpaceBetween
                        ) {
                            Row(
                                modifier = Modifier.weight(1f),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Icon(
                                    imageVector = if (uiState.isBatteryOptimizationIgnored)
                                        Icons.Default.CheckCircle
                                    else
                                        Icons.Default.BatteryChargingFull,
                                    contentDescription = null,
                                    tint = if (uiState.isBatteryOptimizationIgnored)
                                        MaterialTheme.semanticColors.success
                                    else
                                        MaterialTheme.semanticColors.warning,
                                    modifier = Modifier.size(28.dp)
                                )
                                Spacer(modifier = Modifier.width(12.dp))
                                Column {
                                    Row(verticalAlignment = Alignment.CenterVertically) {
                                        Text(
                                            "Battery Optimization: ",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            if (uiState.isBatteryOptimizationIgnored) "Unrestricted" else "Restricted",
                                            style = MaterialTheme.typography.titleSmall,
                                            fontWeight = FontWeight.Bold,
                                            color = if (uiState.isBatteryOptimizationIgnored)
                                                MaterialTheme.semanticColors.success
                                            else
                                                MaterialTheme.semanticColors.warning
                                        )
                                    }
                                    Spacer(modifier = Modifier.height(2.dp))
                                    Text(
                                        text = if (uiState.isBatteryOptimizationIgnored)
                                            "Background uploads run continuously with screen off"
                                        else
                                            "Android battery manager may kill background uploads",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }

                            if (!uiState.isBatteryOptimizationIgnored) {
                                Spacer(modifier = Modifier.width(8.dp))
                                Button(
                                    onClick = { viewModel.requestBatteryExemption(context) },
                                    shape = RoundedCornerShape(8.dp)
                                ) {
                                    Text("Fix")
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(16.dp))

                    SettingToggle(
                        title = "Upload on Wi-Fi Only",
                        subtitle = "Saves mobile cellular data",
                        checked = prefs.requireWifi,
                        onCheckedChange = viewModel::setRequireWifi
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    SettingToggle(
                        title = "Upload while Charging Only",
                        subtitle = "Prevents battery drain during large scans",
                        checked = prefs.requireCharging,
                        onCheckedChange = viewModel::setRequireCharging
                    )
                    Spacer(modifier = Modifier.height(12.dp))
                    SettingToggle(
                        title = "Auto-Upload New Media (ContentObserver)",
                        subtitle = "Automatically queue photos & screenshots when saved",
                        checked = prefs.autoUploadNewMedia,
                        onCheckedChange = viewModel::setAutoUploadNewMedia
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // Upload & Scan Constraints (File Size Limit & Folder Exclusions)
            SectionHeader("Upload & Scan Constraints", Icons.Default.FilterList)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    // Part 1: File Size Limit
                    Text(
                        text = "Upload File Size Limit",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = if (prefs.maxUploadFileSizeMb == 0L)
                            "Current: Unlimited (no size restriction on uploads)"
                        else
                            "Current: Max ${prefs.maxUploadFileSizeMb} MB (files larger than ${prefs.maxUploadFileSizeMb} MB will not be uploaded)",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(10.dp))

                    val sizePresets = listOf(
                        0L to "Unlimited",
                        25L to "25 MB",
                        50L to "50 MB",
                        100L to "100 MB",
                        500L to "500 MB",
                        1000L to "1 GB",
                        2000L to "2 GB"
                    )

                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        sizePresets.forEach { (sizeMb, label) ->
                            val isSelected = prefs.maxUploadFileSizeMb == sizeMb
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isSelected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surface,
                                border = if (isSelected) null else BorderStroke(1.dp, MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)),
                                modifier = Modifier.clickable { viewModel.setMaxUploadFileSizeMb(sizeMb) }
                            ) {
                                Text(
                                    text = label,
                                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                                    style = MaterialTheme.typography.labelMedium,
                                    fontWeight = if (isSelected) FontWeight.Bold else FontWeight.Normal,
                                    color = if (isSelected) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurface
                                )
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(12.dp))

                    var customSizeText by remember(prefs.maxUploadFileSizeMb) {
                        mutableStateOf(if (prefs.maxUploadFileSizeMb > 0L) prefs.maxUploadFileSizeMb.toString() else "")
                    }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = customSizeText,
                            onValueChange = { input ->
                                val clean = input.filter { it.isDigit() }
                                customSizeText = clean
                                clean.toLongOrNull()?.let { viewModel.setMaxUploadFileSizeMb(it) }
                            },
                            label = { Text("Custom Limit (MB)") },
                            placeholder = { Text("0 for unlimited") },
                            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp)
                        )
                        if (prefs.maxUploadFileSizeMb > 0L) {
                            Spacer(modifier = Modifier.width(8.dp))
                            TextButton(onClick = {
                                customSizeText = ""
                                viewModel.setMaxUploadFileSizeMb(0L)
                            }) {
                                Text("Clear")
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(1.dp)
                            .background(MaterialTheme.colorScheme.outline.copy(alpha = 0.15f))
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    // Part 2: Folder Exclusions
                    Text(
                        text = "Exclude Folders from Scanning",
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = FontWeight.Bold
                    )
                    Spacer(modifier = Modifier.height(4.dp))
                    Text(
                        text = "Photos & videos in excluded folders or matching path segments will be skipped during scanning and backup.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(12.dp))

                    // Quick Presets
                    Text(
                        text = "Quick Exclude Presets:",
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.primary
                    )
                    Spacer(modifier = Modifier.height(6.dp))
                    val commonPresets = listOf("Screenshots", "WhatsApp", "Downloads", "Telegram", "Thumbnails", "Instagram")
                    FlowRow(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        commonPresets.forEach { folderName ->
                            val isExcluded = prefs.excludedScanFolders.any { it.equals(folderName, ignoreCase = true) }
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = if (isExcluded) MaterialTheme.semanticColors.error.copy(alpha = 0.15f) else MaterialTheme.colorScheme.surface,
                                border = BorderStroke(
                                    1.dp,
                                    if (isExcluded) MaterialTheme.semanticColors.error else MaterialTheme.colorScheme.outline.copy(alpha = 0.3f)
                                ),
                                modifier = Modifier.clickable {
                                    if (isExcluded) {
                                        viewModel.removeExcludedScanFolder(folderName)
                                    } else {
                                        viewModel.addExcludedScanFolder(folderName)
                                    }
                                }
                            ) {
                                Row(
                                    modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Text(
                                        text = (if (isExcluded) "✓ Excluded: " else "+ ") + folderName,
                                        style = MaterialTheme.typography.labelMedium,
                                        color = if (isExcluded) MaterialTheme.semanticColors.error else MaterialTheme.colorScheme.onSurface
                                    )
                                }
                            }
                        }
                    }

                    Spacer(modifier = Modifier.height(14.dp))

                    // Add Custom Folder Field
                    var customFolderInput by remember { mutableStateOf("") }
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        OutlinedTextField(
                            value = customFolderInput,
                            onValueChange = { customFolderInput = it },
                            label = { Text("Add Folder to Exclude") },
                            placeholder = { Text("e.g. DCIM/Raw, Private") },
                            modifier = Modifier.weight(1f),
                            singleLine = true,
                            shape = RoundedCornerShape(12.dp)
                        )
                        Spacer(modifier = Modifier.width(8.dp))
                        Button(
                            onClick = {
                                if (customFolderInput.isNotBlank()) {
                                    viewModel.addExcludedScanFolder(customFolderInput.trim())
                                    customFolderInput = ""
                                }
                            },
                            enabled = customFolderInput.isNotBlank(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Text("Add")
                        }
                    }

                    // Display Excluded Folders List
                    if (prefs.excludedScanFolders.isNotEmpty()) {
                        Spacer(modifier = Modifier.height(14.dp))
                        Text(
                            text = "Currently Excluded (${prefs.excludedScanFolders.size}):",
                            style = MaterialTheme.typography.labelMedium,
                            fontWeight = FontWeight.SemiBold
                        )
                        Spacer(modifier = Modifier.height(8.dp))
                        FlowRow(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalArrangement = Arrangement.spacedBy(8.dp)
                        ) {
                            prefs.excludedScanFolders.forEach { excluded ->
                                Surface(
                                    shape = RoundedCornerShape(8.dp),
                                    color = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.5f),
                                    border = BorderStroke(1.dp, MaterialTheme.semanticColors.error.copy(alpha = 0.5f))
                                ) {
                                    Row(
                                        modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp),
                                        verticalAlignment = Alignment.CenterVertically
                                    ) {
                                        Text(
                                            text = excluded,
                                            style = MaterialTheme.typography.bodySmall,
                                            color = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                        Spacer(modifier = Modifier.width(6.dp))
                                        Icon(
                                            imageVector = Icons.Default.Close,
                                            contentDescription = "Remove $excluded",
                                            modifier = Modifier
                                                .size(16.dp)
                                                .clickable { viewModel.removeExcludedScanFolder(excluded) },
                                            tint = MaterialTheme.colorScheme.onErrorContainer
                                        )
                                    }
                                }
                            }
                        }
                    } else {
                        Spacer(modifier = Modifier.height(8.dp))
                        Text(
                            text = "No folders currently excluded (all device media folders are scanned).",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // 3. End-to-End Encryption (Google Tink)
            SectionHeader("End-to-End Encryption (Google Tink)", Icons.Default.Lock)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    SettingToggle(
                        title = "Global Encryption (AES-256-GCM Streaming)",
                        subtitle = "Encrypt all media client-side with Google Tink Keystore master key before upload",
                        checked = prefs.globalEncryptionEnabled,
                        onCheckedChange = viewModel::setGlobalEncryption
                    )

                    Spacer(modifier = Modifier.height(8.dp))

                    Text(
                        text = "⚠️ Important Privacy Note: Standard Telegram chats are not end-to-end encrypted on Telegram's servers. Enabling Tink client-side encryption ensures absolute confidentiality. Files are uploaded as .enc files and can only be decrypted on devices possessing your master key.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // 4. On-Device ML Kit Smart Tagging
            SectionHeader("Smart Tagging (On-Device AI)", Icons.Default.Psychology)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    SettingToggle(
                        title = "On-Device ML Kit Image Labeling",
                        subtitle = "Categorizes untagged images (Document, Receipt, Food, Meme) when no rule matches. Runs 100% locally on device.",
                        checked = prefs.enableSmartTagging,
                        onCheckedChange = viewModel::setSmartTagging
                    )
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // 5. Disaster Recovery & Multi-Device
            SectionHeader("Disaster Recovery & Multi-Device", Icons.Default.Sync)
            Card(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(16.dp))
                    .clickable { onNavigateToImportWizard() },
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Row(
                    modifier = Modifier.padding(16.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Default.Sync, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(28.dp))
                    Spacer(modifier = Modifier.width(16.dp))
                    Column(modifier = Modifier.weight(1f)) {
                        Text("Multi-Device Import & Restore Wizard", style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                        Text("Search cloud backups, restore database, and browse original folder directories", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }

            Spacer(modifier = Modifier.height(20.dp))

            // 6. Diagnostics & Structured Logs
            SectionHeader("Diagnostics & Exportable Logs", Icons.Default.Terminal)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    Text("Structured in-memory logger records rate limits, hashing performance, and error stacktraces for debugging.", style = MaterialTheme.typography.bodySmall)
                    Spacer(modifier = Modifier.height(12.dp))
                    Button(onClick = viewModel::exportLogs, modifier = Modifier.fillMaxWidth()) {
                        Icon(Icons.Default.Terminal, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(modifier = Modifier.width(6.dp))
                        Text("View & Export Logs")
                    }
                }
            }

            Spacer(modifier = Modifier.height(32.dp))
        }
    }

    if (uiState.exportedLogsText != null) {
        AlertDialog(
            onDismissRequest = viewModel::dismissLogsDialog,
            title = { Text("Application Diagnostics Log", fontWeight = FontWeight.Bold) },
            text = {
                Column(modifier = Modifier.verticalScroll(rememberScrollState())) {
                    Text(
                        text = uiState.exportedLogsText!!.ifEmpty { "No logs recorded yet." },
                        style = MaterialTheme.typography.bodySmall.copy(fontFamily = FontFamily.Monospace)
                    )
                }
            },
            confirmButton = {
                Button(onClick = viewModel::dismissLogsDialog) { Text("Close") }
            }
        )
    }

    if (showTimeDialog) {
        var dialogHour by remember(showTimeDialog) { mutableStateOf(prefs.scheduledBackupHour) }
        var dialogMinute by remember(showTimeDialog) { mutableStateOf(prefs.scheduledBackupMinute) }

        AlertDialog(
            onDismissRequest = { showTimeDialog = false },
            title = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(Icons.Default.Schedule, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(modifier = Modifier.width(8.dp))
                    Text("Daily Backup Schedule")
                }
            },
            text = {
                Column {
                    Text(
                        "Set the time when TeleVault automatically scans and backs up your media every day:",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(modifier = Modifier.height(16.dp))

                    Text("Quick Presets", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(6.dp))
                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            modifier = Modifier.weight(1f),
                            onClick = { dialogHour = 0; dialogMinute = 0 }
                        ) {
                            Text("12:00 AM", style = MaterialTheme.typography.labelSmall)
                        }
                        OutlinedButton(
                            modifier = Modifier.weight(1f),
                            onClick = { dialogHour = 2; dialogMinute = 0 }
                        ) {
                            Text("02:00 AM", style = MaterialTheme.typography.labelSmall)
                        }
                        OutlinedButton(
                            modifier = Modifier.weight(1f),
                            onClick = { dialogHour = 4; dialogMinute = 0 }
                        ) {
                            Text("04:00 AM", style = MaterialTheme.typography.labelSmall)
                        }
                    }

                    Spacer(modifier = Modifier.height(20.dp))
                    Text("Custom Time", style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.Bold)
                    Spacer(modifier = Modifier.height(8.dp))

                    val amPm = if (dialogHour < 12) "AM" else "PM"
                    val displayHour = when {
                        dialogHour == 0 -> 12
                        dialogHour > 12 -> dialogHour - 12
                        else -> dialogHour
                    }

                    Row(
                        modifier = Modifier.fillMaxWidth(),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.Center
                    ) {
                        // Hour controls
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Hour", style = MaterialTheme.typography.labelSmall)
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OutlinedButton(
                                    onClick = {
                                        dialogHour = if (dialogHour == 0) 23 else dialogHour - 1
                                    }
                                ) {
                                    Text("-", fontWeight = FontWeight.Bold)
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    String.format(java.util.Locale.US, "%02d", displayHour),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                OutlinedButton(
                                    onClick = {
                                        dialogHour = if (dialogHour == 23) 0 else dialogHour + 1
                                    }
                                ) {
                                    Text("+", fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(16.dp))
                        Text(":", style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
                        Spacer(modifier = Modifier.width(16.dp))

                        // Minute controls
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Text("Minute", style = MaterialTheme.typography.labelSmall)
                            Spacer(modifier = Modifier.height(4.dp))
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                OutlinedButton(
                                    onClick = {
                                        dialogMinute = (dialogMinute - 5 + 60) % 60
                                    }
                                ) {
                                    Text("-", fontWeight = FontWeight.Bold)
                                }
                                Spacer(modifier = Modifier.width(8.dp))
                                Text(
                                    String.format(java.util.Locale.US, "%02d", dialogMinute),
                                    style = MaterialTheme.typography.titleLarge,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                OutlinedButton(
                                    onClick = {
                                        dialogMinute = (dialogMinute + 5) % 60
                                    }
                                ) {
                                    Text("+", fontWeight = FontWeight.Bold)
                                }
                            }
                        }

                        Spacer(modifier = Modifier.width(16.dp))

                        // AM/PM Toggle
                        Button(
                            onClick = {
                                dialogHour = if (dialogHour < 12) dialogHour + 12 else dialogHour - 12
                            }
                        ) {
                            Text(amPm, fontWeight = FontWeight.Bold)
                        }
                    }
                }
            },
            confirmButton = {
                Button(
                    onClick = {
                        showTimeDialog = false
                        viewModel.setScheduledBackupTime(dialogHour, dialogMinute)
                    }
                ) {
                    Text("Save Schedule")
                }
            },
            dismissButton = {
                TextButton(onClick = { showTimeDialog = false }) {
                    Text("Cancel")
                }
            }
        )
    }
}

@Composable
private fun SectionHeader(title: String, icon: ImageVector) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .padding(top = TeleVaultDimens.Space12, bottom = TeleVaultDimens.Space8)
    ) {
        Surface(
            shape = CircleShape,
            color = VioletPrimary.copy(alpha = 0.15f),
            modifier = Modifier.size(32.dp)
        ) {
            androidx.compose.foundation.layout.Box(contentAlignment = Alignment.Center) {
                Icon(icon, contentDescription = null, tint = CyanAccent, modifier = Modifier.size(18.dp))
            }
        }
        Spacer(modifier = Modifier.width(TeleVaultDimens.Space12))
        Text(
            title,
            style = MaterialTheme.typography.titleMedium,
            fontWeight = FontWeight.Bold,
            color = MaterialTheme.colorScheme.onSurface
        )
    }
}

@Composable
private fun SettingToggle(
    title: String,
    subtitle: String,
    checked: Boolean,
    onCheckedChange: (Boolean) -> Unit
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = TeleVaultDimens.Space6),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = TeleVaultDimens.Space12)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.onSurface
            )
            Spacer(modifier = Modifier.height(TeleVaultDimens.Space2))
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Switch(
            checked = checked,
            onCheckedChange = onCheckedChange,
            colors = androidx.compose.material3.SwitchDefaults.colors(
                checkedThumbColor = androidx.compose.ui.graphics.Color.White,
                checkedTrackColor = VioletPrimary,
                uncheckedThumbColor = MaterialTheme.colorScheme.outline,
                uncheckedTrackColor = ObsidianSurfaceElevated
            )
        )
    }
}
