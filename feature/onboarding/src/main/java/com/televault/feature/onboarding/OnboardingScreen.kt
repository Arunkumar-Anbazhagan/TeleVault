package com.televault.feature.onboarding

import android.Manifest
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.CloudUpload
import androidx.compose.material.icons.filled.Error
import androidx.compose.material.icons.filled.Folder
import androidx.compose.material.icons.filled.Key
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Phone
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.SmartToy
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.VpnKey
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.RadioButton
import androidx.compose.material3.RadioButtonDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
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
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.hilt.navigation.compose.hiltViewModel
import com.televault.core.telegram.tdlib.TdLibAuthState
import com.televault.core.ui.component.PrimaryButton
import com.televault.core.ui.theme.BorderHighlight
import com.televault.core.ui.theme.BorderSubtle
import com.televault.core.ui.theme.CardShape
import com.televault.core.ui.theme.CyanSecondary
import com.televault.core.ui.theme.ObsidianBlack
import com.televault.core.ui.theme.ObsidianSurfaceElevated
import com.televault.core.ui.theme.ObsidianSurfaceHigh
import com.televault.core.ui.theme.TeleVaultDimens
import com.televault.core.ui.theme.TeleVaultGradients
import com.televault.core.ui.theme.VioletPrimary
import com.televault.core.ui.theme.semanticColors
import com.televault.core.ui.util.springPressFeedback

@Composable
fun OnboardingScreen(
    onFinished: () -> Unit,
    viewModel: OnboardingViewModel = hiltViewModel()
) {
    val uiState by viewModel.uiState.collectAsState()
    val scrollState = rememberScrollState()
    var permissionsGranted by remember { mutableStateOf(false) }

    val permissionLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.RequestMultiplePermissions()
    ) { results ->
        permissionsGranted = results.values.any { it }
    }

    Surface(
        modifier = Modifier.fillMaxSize(),
        color = MaterialTheme.colorScheme.background
    ) {
        Column(
            modifier = Modifier
                .fillMaxSize()
                .statusBarsPadding()
                .verticalScroll(scrollState)
                .padding(horizontal = TeleVaultDimens.Space20, vertical = TeleVaultDimens.Space16),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Spacer(modifier = Modifier.height(TeleVaultDimens.Space16))

            // Cinematic Hero Brand Header
            Box(
                modifier = Modifier
                    .size(96.dp)
                    .background(TeleVaultGradients.AmbientGlow, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Surface(
                    shape = CircleShape,
                    color = VioletPrimary.copy(alpha = 0.2f),
                    modifier = Modifier.size(68.dp)
                ) {
                    Box(contentAlignment = Alignment.Center) {
                        Icon(
                            imageVector = Icons.Default.CloudUpload,
                            contentDescription = null,
                            tint = VioletPrimary,
                            modifier = Modifier.size(36.dp)
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(TeleVaultDimens.Space12))

            Text(
                text = "TeleVault",
                style = MaterialTheme.typography.displayMedium,
                fontWeight = FontWeight.ExtraBold,
                color = MaterialTheme.colorScheme.onBackground
            )

            Text(
                text = "Automated, private movie & media cloud vault",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center
            )

            Spacer(modifier = Modifier.height(TeleVaultDimens.Space24))

            // 1. Permission Access Card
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
                            imageVector = Icons.Default.Security,
                            contentDescription = null,
                            tint = if (permissionsGranted) MaterialTheme.semanticColors.success else VioletPrimary,
                            modifier = Modifier.size(20.dp)
                        )
                        Spacer(modifier = Modifier.width(TeleVaultDimens.Space8))
                        Text(
                            text = "Storage & Media Access",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                    }

                    Spacer(modifier = Modifier.height(TeleVaultDimens.Space8))

                    Text(
                        text = "TeleVault uses Android MediaStore and SAF tree folder scopes. Zero invasive permissions requested.",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )

                    Spacer(modifier = Modifier.height(TeleVaultDimens.Space12))

                    OutlinedButton(
                        onClick = {
                            val perms = mutableListOf<String>()
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.UPSIDE_DOWN_CAKE) {
                                perms.add(Manifest.permission.READ_MEDIA_IMAGES)
                                perms.add(Manifest.permission.READ_MEDIA_VIDEO)
                                perms.add(Manifest.permission.READ_MEDIA_VISUAL_USER_SELECTED)
                            } else if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                perms.add(Manifest.permission.READ_MEDIA_IMAGES)
                                perms.add(Manifest.permission.READ_MEDIA_VIDEO)
                            } else {
                                perms.add(Manifest.permission.READ_EXTERNAL_STORAGE)
                            }
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                perms.add(Manifest.permission.POST_NOTIFICATIONS)
                            }
                            permissionLauncher.launch(perms.toTypedArray())
                        },
                        shape = RoundedCornerShape(12.dp),
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        if (permissionsGranted) {
                            Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.semanticColors.success, modifier = Modifier.size(16.dp))
                            Spacer(modifier = Modifier.width(TeleVaultDimens.Space6))
                            Text("Permissions Granted ✓", color = MaterialTheme.semanticColors.success)
                        } else {
                            Text("Grant Media Permissions")
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(TeleVaultDimens.Space20))

            // 2. Connection Mode Chooser
            Text(
                text = "Choose Connection Protocol",
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.Bold,
                color = MaterialTheme.colorScheme.onSurface,
                modifier = Modifier.align(Alignment.Start)
            )

            Spacer(modifier = Modifier.height(TeleVaultDimens.Space8))

            // Option A: User Account Mode (MTProto - Unlimited)
            val isUserMode = uiState.connectionMode == "USER_ACCOUNT"
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CardShape)
                    .background(if (isUserMode) VioletPrimary.copy(alpha = 0.12f) else ObsidianSurfaceElevated)
                    .border(
                        TeleVaultDimens.BorderThin,
                        if (isUserMode) VioletPrimary else BorderSubtle,
                        CardShape
                    )
                    .springPressFeedback(onClick = { viewModel.setConnectionMode("USER_ACCOUNT") })
                    .padding(TeleVaultDimens.Space16)
            ) {
                Row(verticalAlignment = Alignment.Top) {
                    RadioButton(
                        selected = isUserMode,
                        onClick = { viewModel.setConnectionMode("USER_ACCOUNT") },
                        colors = RadioButtonDefaults.colors(selectedColor = VioletPrimary)
                    )
                    Spacer(modifier = Modifier.width(TeleVaultDimens.Space8))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "MTProto User Account",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.width(TeleVaultDimens.Space6))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = VioletPrimary.copy(alpha = 0.25f)
                            ) {
                                Text(
                                    text = "2 / 4 GB",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = VioletPrimary,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(TeleVaultDimens.Space4))
                        Text(
                            text = "Direct Telegram client session. High-speed upload up to 2 GB (4 GB Premium) with no Bot API restrictions.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(TeleVaultDimens.Space12))

            // Option B: Bot Pool Mode
            val isBotMode = uiState.connectionMode == "BOT_POOL"
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .clip(CardShape)
                    .background(if (isBotMode) VioletPrimary.copy(alpha = 0.12f) else ObsidianSurfaceElevated)
                    .border(
                        TeleVaultDimens.BorderThin,
                        if (isBotMode) VioletPrimary else BorderSubtle,
                        CardShape
                    )
                    .springPressFeedback(onClick = { viewModel.setConnectionMode("BOT_POOL") })
                    .padding(TeleVaultDimens.Space16)
            ) {
                Row(verticalAlignment = Alignment.Top) {
                    RadioButton(
                        selected = isBotMode,
                        onClick = { viewModel.setConnectionMode("BOT_POOL") },
                        colors = RadioButtonDefaults.colors(selectedColor = VioletPrimary)
                    )
                    Spacer(modifier = Modifier.width(TeleVaultDimens.Space8))
                    Column {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(
                                text = "Telegram Bot Pool",
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = FontWeight.Bold,
                                color = MaterialTheme.colorScheme.onSurface
                            )
                            Spacer(modifier = Modifier.width(TeleVaultDimens.Space6))
                            Surface(
                                shape = RoundedCornerShape(6.dp),
                                color = MaterialTheme.colorScheme.surfaceVariant
                            ) {
                                Text(
                                    text = "50 MB",
                                    style = MaterialTheme.typography.labelSmall,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier.padding(horizontal = 6.dp, vertical = 2.dp)
                                )
                            }
                        }
                        Spacer(modifier = Modifier.height(TeleVaultDimens.Space4))
                        Text(
                            text = "Quick setup with Bot Tokens & Forum Topics. Best for photos and short clips under 50 MB.",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )
                    }
                }
            }

            Spacer(modifier = Modifier.height(TeleVaultDimens.Space20))

            // 3. Dynamic Protocol Configuration Card
            if (uiState.connectionMode == "USER_ACCOUNT") {
                // MTPROTO AUTH FLOW
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CardShape)
                        .background(ObsidianSurfaceElevated)
                        .border(TeleVaultDimens.BorderThin, BorderSubtle, CardShape)
                        .animateContentSize()
                        .padding(TeleVaultDimens.Space20)
                ) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        when (val state = uiState.tdLibAuthState) {
                            is TdLibAuthState.Uninitialized, is TdLibAuthState.AwaitingParameters -> {
                                Text(
                                    text = "API Credentials",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Get your free API ID & Hash from my.telegram.org under 'API development tools'.",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )

                                Spacer(modifier = Modifier.height(TeleVaultDimens.Space16))

                                OutlinedTextField(
                                    value = uiState.apiId,
                                    onValueChange = viewModel::onApiIdChanged,
                                    label = { Text("App API ID (e.g. 1234567)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true
                                )

                                Spacer(modifier = Modifier.height(TeleVaultDimens.Space8))

                                OutlinedTextField(
                                    value = uiState.apiHash,
                                    onValueChange = viewModel::onApiHashChanged,
                                    label = { Text("App API Hash") },
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true
                                )

                                Spacer(modifier = Modifier.height(TeleVaultDimens.Space16))

                                PrimaryButton(
                                    text = "Connect MTProto Client",
                                    isLoading = uiState.isTdLibBusy,
                                    onClick = viewModel::startTdLibAuth,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            is TdLibAuthState.AwaitingPhoneNumber -> {
                                Text(
                                    text = "Sign in to Telegram",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Enter your phone number in international format (+1234567890):",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    textAlign = TextAlign.Center
                                )

                                Spacer(modifier = Modifier.height(TeleVaultDimens.Space16))

                                OutlinedTextField(
                                    value = uiState.phoneNumber,
                                    onValueChange = viewModel::onPhoneNumberChanged,
                                    label = { Text("Phone Number (+...)") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Phone),
                                    shape = RoundedCornerShape(12.dp),
                                    textStyle = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold),
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true
                                )

                                Spacer(modifier = Modifier.height(TeleVaultDimens.Space16))

                                PrimaryButton(
                                    text = "Send Verification Code",
                                    isLoading = uiState.isTdLibBusy,
                                    onClick = viewModel::submitPhoneNumber,
                                    modifier = Modifier.fillMaxWidth()
                                )

                                Spacer(modifier = Modifier.height(TeleVaultDimens.Space8))

                                OutlinedButton(
                                    onClick = viewModel::requestQrCode,
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Icon(Icons.Default.QrCodeScanner, contentDescription = null, modifier = Modifier.size(16.dp))
                                    Spacer(modifier = Modifier.width(TeleVaultDimens.Space6))
                                    Text("Log In with QR Code")
                                }
                            }

                            is TdLibAuthState.AwaitingCode -> {
                                Text(
                                    text = "Verification Code",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Enter the code sent to your Telegram apps:",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                Spacer(modifier = Modifier.height(TeleVaultDimens.Space16))

                                // Centered Large Digit OTP Input
                                OutlinedTextField(
                                    value = uiState.otpCode,
                                    onValueChange = viewModel::onOtpCodeChanged,
                                    label = { Text("Telegram OTP Code") },
                                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                                    shape = RoundedCornerShape(14.dp),
                                    textStyle = MaterialTheme.typography.headlineMedium.copy(
                                        textAlign = TextAlign.Center,
                                        fontWeight = FontWeight.Bold,
                                        letterSpacing = 8.sp,
                                        fontFamily = FontFamily.Monospace
                                    ),
                                    modifier = Modifier.fillMaxWidth(0.8f),
                                    singleLine = true
                                )

                                Spacer(modifier = Modifier.height(TeleVaultDimens.Space16))

                                PrimaryButton(
                                    text = "Verify Code",
                                    isLoading = uiState.isTdLibBusy,
                                    onClick = viewModel::submitOtpCode,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            is TdLibAuthState.AwaitingPassword -> {
                                Text(
                                    text = "Two-Step Verification",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold,
                                    color = MaterialTheme.colorScheme.onSurface
                                )
                                Spacer(modifier = Modifier.height(4.dp))
                                Text(
                                    text = "Enter your Telegram Cloud Password:",
                                    style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )

                                if (!state.passwordHint.isNullOrBlank()) {
                                    Spacer(modifier = Modifier.height(TeleVaultDimens.Space4))
                                    Text(
                                        text = "Hint: ${state.passwordHint}",
                                        style = MaterialTheme.typography.labelSmall,
                                        color = MaterialTheme.semanticColors.warning
                                    )
                                }

                                Spacer(modifier = Modifier.height(TeleVaultDimens.Space16))

                                OutlinedTextField(
                                    value = uiState.twoFactorPassword,
                                    onValueChange = viewModel::onTwoFactorPasswordChanged,
                                    label = { Text("2FA Password") },
                                    visualTransformation = PasswordVisualTransformation(),
                                    shape = RoundedCornerShape(12.dp),
                                    modifier = Modifier.fillMaxWidth(),
                                    singleLine = true
                                )

                                Spacer(modifier = Modifier.height(TeleVaultDimens.Space16))

                                PrimaryButton(
                                    text = "Unlock Account",
                                    isLoading = uiState.isTdLibBusy,
                                    onClick = viewModel::submitPassword,
                                    modifier = Modifier.fillMaxWidth()
                                )
                            }

                            is TdLibAuthState.AwaitingQrScan -> {
                                Text(
                                    text = "QR Code Authentication",
                                    style = MaterialTheme.typography.titleMedium,
                                    fontWeight = FontWeight.Bold
                                )
                                Spacer(modifier = Modifier.height(TeleVaultDimens.Space8))
                                Text(
                                    text = state.qrLink,
                                    style = MaterialTheme.typography.labelMedium,
                                    color = VioletPrimary,
                                    textAlign = TextAlign.Center
                                )
                            }

                            is TdLibAuthState.Authenticated -> {
                                Row(
                                    verticalAlignment = Alignment.CenterVertically,
                                    modifier = Modifier.fillMaxWidth()
                                ) {
                                    Surface(
                                        shape = CircleShape,
                                        color = MaterialTheme.semanticColors.success.copy(alpha = 0.2f),
                                        modifier = Modifier.size(52.dp)
                                    ) {
                                        Box(contentAlignment = Alignment.Center) {
                                            Icon(
                                                imageVector = Icons.Default.CheckCircle,
                                                contentDescription = null,
                                                tint = MaterialTheme.semanticColors.success,
                                                modifier = Modifier.size(28.dp)
                                            )
                                        }
                                    }

                                    Spacer(modifier = Modifier.width(TeleVaultDimens.Space12))

                                    Column {
                                        Text(
                                            text = "${state.firstName} ${state.lastName}".trim().ifEmpty { "Telegram User" },
                                            style = MaterialTheme.typography.titleMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        if (!state.username.isNullOrBlank()) {
                                            Text("@${state.username}", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                        }
                                        Row(verticalAlignment = Alignment.CenterVertically) {
                                            if (state.isPremium) {
                                                Icon(Icons.Default.Star, contentDescription = null, tint = MaterialTheme.semanticColors.warning, modifier = Modifier.size(14.dp))
                                                Spacer(modifier = Modifier.width(4.dp))
                                                Text("Telegram Premium · 4 GB Limit", style = MaterialTheme.typography.labelSmall, fontWeight = FontWeight.Bold, color = MaterialTheme.semanticColors.warning)
                                            } else {
                                                Text("Standard Account · 2 GB Limit", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                            }
                                        }
                                    }
                                }
                            }

                            is TdLibAuthState.Error -> {
                                Text(
                                    text = "Authentication Error: ${state.message}",
                                    color = MaterialTheme.semanticColors.error,
                                    style = MaterialTheme.typography.bodySmall,
                                    textAlign = TextAlign.Center
                                )
                            }
                        }

                        // Inline Error Notice
                        if (uiState.tdLibError != null && uiState.tdLibAuthState !is TdLibAuthState.Error) {
                            Spacer(modifier = Modifier.height(TeleVaultDimens.Space8))
                            Text(
                                text = uiState.tdLibError!!,
                                color = MaterialTheme.semanticColors.error,
                                style = MaterialTheme.typography.bodySmall,
                                textAlign = TextAlign.Center
                            )
                        }
                    }
                }
            } else {
                // BOT POOL SETUP
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(CardShape)
                        .background(ObsidianSurfaceElevated)
                        .border(TeleVaultDimens.BorderThin, BorderSubtle, CardShape)
                        .padding(TeleVaultDimens.Space20)
                ) {
                    Column {
                        Text(
                            text = "Supergroup & Bot Setup",
                            style = MaterialTheme.typography.titleMedium,
                            fontWeight = FontWeight.Bold,
                            color = MaterialTheme.colorScheme.onSurface
                        )
                        Spacer(modifier = Modifier.height(4.dp))
                        Text(
                            text = "1. Enable 'Topics' in your Supergroup.\n2. Add your Bot as Admin.\n3. Paste Chat ID and Bot Token below:",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant
                        )

                        Spacer(modifier = Modifier.height(TeleVaultDimens.Space16))

                        OutlinedTextField(
                            value = uiState.supergroupId,
                            onValueChange = viewModel::onSupergroupIdChanged,
                            label = { Text("Supergroup Chat ID (e.g. -100...)") },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )

                        Spacer(modifier = Modifier.height(TeleVaultDimens.Space8))

                        OutlinedTextField(
                            value = uiState.botToken,
                            onValueChange = viewModel::onBotTokenChanged,
                            label = { Text("Bot Token from @BotFather") },
                            shape = RoundedCornerShape(12.dp),
                            modifier = Modifier.fillMaxWidth(),
                            singleLine = true
                        )

                        Spacer(modifier = Modifier.height(TeleVaultDimens.Space16))

                        Row(
                            modifier = Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(TeleVaultDimens.Space8)
                        ) {
                            OutlinedButton(
                                onClick = viewModel::validateAndAddBot,
                                enabled = !uiState.isValidating && uiState.botToken.isNotBlank(),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                if (uiState.isValidating) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                                } else {
                                    Text("Validate Bot")
                                }
                            }

                            Button(
                                onClick = viewModel::testConnection,
                                enabled = !uiState.isTestingConnection && uiState.botToken.isNotBlank() && uiState.supergroupId.isNotBlank(),
                                shape = RoundedCornerShape(12.dp),
                                modifier = Modifier.weight(1f)
                            ) {
                                if (uiState.isTestingConnection) {
                                    CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = Color.White)
                                } else {
                                    Text("Test Ping 🚀")
                                }
                            }
                        }

                        // Test Success Banner
                        if (uiState.testResult != null) {
                            Spacer(modifier = Modifier.height(TeleVaultDimens.Space8))
                            Text(
                                text = "✓ " + uiState.testResult!!,
                                color = MaterialTheme.semanticColors.success,
                                style = MaterialTheme.typography.bodySmall,
                                fontWeight = FontWeight.Bold
                            )
                        }

                        // Test Error Banner
                        if (uiState.testError != null) {
                            Spacer(modifier = Modifier.height(TeleVaultDimens.Space8))
                            Text(
                                text = uiState.testError!!,
                                color = MaterialTheme.semanticColors.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }

                        // Validated Bot Chip
                        if (uiState.validatedBot != null) {
                            Spacer(modifier = Modifier.height(TeleVaultDimens.Space12))
                            Surface(
                                shape = RoundedCornerShape(10.dp),
                                color = MaterialTheme.semanticColors.success.copy(alpha = 0.15f),
                                modifier = Modifier.fillMaxWidth()
                            ) {
                                Row(
                                    modifier = Modifier.padding(TeleVaultDimens.Space12),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.semanticColors.success)
                                    Spacer(modifier = Modifier.width(TeleVaultDimens.Space8))
                                    Column {
                                        Text(
                                            text = "@${uiState.validatedBot!!.username} Ready",
                                            style = MaterialTheme.typography.bodyMedium,
                                            fontWeight = FontWeight.Bold,
                                            color = MaterialTheme.colorScheme.onSurface
                                        )
                                        Text(
                                            text = "Can Post: ${uiState.validatedBot!!.canPostMessages} · Manage Topics: ${uiState.validatedBot!!.canManageTopics}",
                                            style = MaterialTheme.typography.labelSmall,
                                            color = MaterialTheme.colorScheme.onSurfaceVariant
                                        )
                                    }
                                }
                            }
                        }

                        if (uiState.validationError != null) {
                            Spacer(modifier = Modifier.height(TeleVaultDimens.Space8))
                            Text(
                                text = uiState.validationError!!,
                                color = MaterialTheme.semanticColors.error,
                                style = MaterialTheme.typography.bodySmall
                            )
                        }
                    }
                }
            }

            Spacer(modifier = Modifier.height(TeleVaultDimens.Space32))

            // 4. Complete / Get Started Action Button
            val canComplete = if (uiState.connectionMode == "USER_ACCOUNT") {
                uiState.tdLibAuthState is TdLibAuthState.Authenticated || (uiState.apiId.isNotBlank() && uiState.apiHash.isNotBlank())
            } else {
                true
            }

            PrimaryButton(
                text = "Get Started 🚀",
                enabled = canComplete,
                onClick = { viewModel.completeOnboarding(onFinished) },
                modifier = Modifier
                    .fillMaxWidth()
                    .height(52.dp)
            )

            Spacer(modifier = Modifier.height(TeleVaultDimens.Space32))
        }
    }
}
