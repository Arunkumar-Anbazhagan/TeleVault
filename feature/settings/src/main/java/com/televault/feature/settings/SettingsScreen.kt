package com.televault.feature.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BatteryChargingFull
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudDone
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Description
import androidx.compose.material.icons.filled.Dns
import androidx.compose.material.icons.filled.Image
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Palette
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Psychology
import androidx.compose.material.icons.filled.Restore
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

    Surface(

        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(20.dp)
                .verticalScroll(scrollState)
        ) {
            Text("Settings", style = MaterialTheme.typography.headlineLarge, fontWeight = FontWeight.Bold)
            Text("Dual upload engines, network resilience, encryption & rules", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)

            Spacer(modifier = Modifier.height(20.dp))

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


                                if (uiState.channelActionStatus != null) {
                                    Spacer(modifier = Modifier.height(8.dp))
                                    Text(
                                        text = "✓ " + uiState.channelActionStatus!!,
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

            // Media & Thumbnail Previews
            SectionHeader("Media Previews & Thumbnails", Icons.Default.Image)
            Card(
                modifier = Modifier.fillMaxWidth(),
                shape = RoundedCornerShape(16.dp),
                colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)
            ) {
                Column(modifier = Modifier.padding(16.dp)) {
                    SettingToggle(
                        title = "Generate & Attach Previews",
                        subtitle = "Attach rich 320x320 thumbnail previews for images and videos in Telegram (Bot and MTProto)",
                        checked = prefs.uploadPreviewsEnabled,
                        onCheckedChange = viewModel::setUploadPreviewsEnabled
                    )

                    if (prefs.uploadPreviewsEnabled) {
                        Spacer(modifier = Modifier.height(16.dp))
                        Text(
                            text = "Media Upload Quality & Previews",
                            style = MaterialTheme.typography.titleSmall,
                            fontWeight = FontWeight.Bold
                        )
                        Spacer(modifier = Modifier.height(8.dp))

                        // Option 1: File with thumbnail (original quality)
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.setMediaUploadMode("DOCUMENT_WITH_THUMBNAIL") },
                            shape = RoundedCornerShape(10.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (prefs.mediaUploadMode == "DOCUMENT_WITH_THUMBNAIL")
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
                                    selected = prefs.mediaUploadMode == "DOCUMENT_WITH_THUMBNAIL",
                                    onClick = { viewModel.setMediaUploadMode("DOCUMENT_WITH_THUMBNAIL") }
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        "Upload as file with thumbnail (original quality)",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        "Preserves full original bytes without re-compression. Generates and embeds a 320px JPEG thumbnail so previews render in chat.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }

                        Spacer(modifier = Modifier.height(8.dp))

                        // Option 2: Photo (compressed preview)
                        Card(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { viewModel.setMediaUploadMode("PHOTO_PREVIEW") },
                            shape = RoundedCornerShape(10.dp),
                            colors = CardDefaults.cardColors(
                                containerColor = if (prefs.mediaUploadMode == "PHOTO_PREVIEW")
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
                                    selected = prefs.mediaUploadMode == "PHOTO_PREVIEW",
                                    onClick = { viewModel.setMediaUploadMode("PHOTO_PREVIEW") }
                                )
                                Spacer(modifier = Modifier.width(8.dp))
                                Column {
                                    Text(
                                        "Upload as photo (compressed preview)",
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.SemiBold
                                    )
                                    Text(
                                        "Uploads images as native Telegram photos with automatic server-generated previews for instant display in chats.",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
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
                                        Color(0xFF4CAF50)
                                    else
                                        Color(0xFFFFA000),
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
                                                Color(0xFF4CAF50)
                                            else
                                                Color(0xFFFFA000)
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
}

@Composable
private fun SectionHeader(title: String, icon: ImageVector) {
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.padding(bottom = 8.dp)) {
        Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(20.dp))
        Spacer(modifier = Modifier.width(8.dp))
        Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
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
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(modifier = Modifier.weight(1f).padding(end = 12.dp)) {
            Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}
