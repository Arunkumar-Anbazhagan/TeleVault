package com.televault.feature.settings

import android.content.Context
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.televault.core.common.BatteryOptimizationHelper
import com.televault.core.common.model.AppResult
import com.televault.core.common.model.CaptionVariables
import com.televault.core.common.util.CaptionBuilder
import com.televault.core.common.util.StructuredLogger
import com.televault.core.data.datastore.TeleVaultPreferencesDataSource
import com.televault.core.data.datastore.UserPreferences
import com.televault.core.telegram.tdlib.TdLibAuthManager
import com.televault.core.telegram.tdlib.TdLibAuthState
import com.televault.core.telegram.tdlib.TdlibChannelResolver
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import com.televault.core.data.database.dao.BotDao
import com.televault.core.data.database.entity.BotEntity
import com.televault.core.common.model.BotStatus
import com.televault.core.telegram.tdlib.TdLibClientManager
import kotlinx.coroutines.launch
import javax.inject.Inject

data class SettingsUiState(
    val preferences: UserPreferences = UserPreferences(),
    val liveCaptionPreview: String = "",
    val exportedLogsText: String? = null,
    val tdLibAuthState: TdLibAuthState = TdLibAuthState.Uninitialized,
    val tdLibError: String? = null,
    val isTdLibBusy: Boolean = false,
    val channelActionStatus: String? = null,
    val isBatteryOptimizationIgnored: Boolean = true,
    val hasConfiguredSession: Boolean = false,
    val isSessionConnecting: Boolean = false,
    val availableBots: List<BotEntity> = emptyList(),
    val userChannels: List<com.televault.core.telegram.tdlib.TelegramDriveChannel> = emptyList(),
    val linkErrorWithFix: Pair<String, String>? = null,
    val isReconciling: Boolean = false
)

private data class DynamicSettingsState(
    val exportedLogs: String? = null,
    val authState: TdLibAuthState = TdLibAuthState.Uninitialized,
    val tdLibError: String? = null,
    val isTdLibBusy: Boolean = false,
    val channelActionStatus: String? = null,
    val userChannels: List<com.televault.core.telegram.tdlib.TelegramDriveChannel> = emptyList(),
    val linkErrorWithFix: Pair<String, String>? = null,
    val isReconciling: Boolean = false
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val preferencesDataSource: TeleVaultPreferencesDataSource,
    private val tdLibAuthManager: TdLibAuthManager,
    private val tdLibClientManager: TdLibClientManager,
    private val channelResolver: TdlibChannelResolver,
    private val botDao: BotDao,
    private val workScheduler: com.televault.core.work.scheduler.WorkScheduler
) : ViewModel() {

    private var ioDispatcher: kotlinx.coroutines.CoroutineDispatcher = Dispatchers.IO

    // Secondary constructor for unit testing without BotDao/WorkScheduler
    constructor(
        context: Context,
        preferencesDataSource: TeleVaultPreferencesDataSource,
        tdLibAuthManager: TdLibAuthManager,
        tdLibClientManager: TdLibClientManager,
        channelResolver: TdlibChannelResolver,
        workScheduler: com.televault.core.work.scheduler.WorkScheduler? = null,
        ioDispatcher: kotlinx.coroutines.CoroutineDispatcher = Dispatchers.IO
    ) : this(
        context,
        preferencesDataSource,
        tdLibAuthManager,
        tdLibClientManager,
        channelResolver,
        object : BotDao {
            override suspend fun insertOrUpdate(bot: BotEntity) = 0L
            override suspend fun update(bot: BotEntity) {}
            override suspend fun getById(id: Long) = null
            override suspend fun getByToken(token: String) = null
            override suspend fun getAvailableBots() = emptyList<BotEntity>()
            override fun getAllFlow() = kotlinx.coroutines.flow.flowOf(emptyList<BotEntity>())
            override fun getActiveBotCountFlow() = kotlinx.coroutines.flow.flowOf(0)
            override suspend fun updateStatus(id: Long, status: BotStatus, retryUntil: Long) {}
            override suspend fun incrementFailure(id: Long) {}
            override suspend fun resetFailure(id: Long) {}
            override suspend fun deleteById(id: Long) {}
        },
        workScheduler ?: com.televault.core.work.scheduler.WorkScheduler(context)
    ) {
        this.ioDispatcher = ioDispatcher
    }

    private val _isBatteryOptimizationIgnored = MutableStateFlow(BatteryOptimizationHelper.isIgnoringBatteryOptimizations(context))
    val isBatteryOptimizationIgnored: StateFlow<Boolean> = _isBatteryOptimizationIgnored.asStateFlow()

    private val _exportedLogs = MutableStateFlow<String?>(null)
    private val _tdLibError = MutableStateFlow<String?>(null)
    private val _isTdLibBusy = MutableStateFlow(false)
    private val _channelActionStatus = MutableStateFlow<String?>(null)
    private val _userChannels = MutableStateFlow<List<com.televault.core.telegram.tdlib.TelegramDriveChannel>>(emptyList())
    private val _linkErrorWithFix = MutableStateFlow<Pair<String, String>?>(null)
    private val _isReconciling = MutableStateFlow(false)

    init {
        viewModelScope.launch {
            tdLibClientManager.autoConnectIfConfigured()
            tdLibAuthManager.refreshAuthState()
        }

        viewModelScope.launch {
            tdLibAuthManager.authState.collect { auth ->
                if (auth is TdLibAuthState.Authenticated) {
                    val currentPrefs = preferencesDataSource.currentPreferences
                    if (currentPrefs.mtprotoTargetChatId == 0L) {
                        when (val res = channelResolver.getSavedMessagesChatId()) {
                            is AppResult.Success -> {
                                preferencesDataSource.setMtprotoTargetChat(res.data, "Saved Messages")
                                preferencesDataSource.setMtprotoTargetType("SAVED_MESSAGES")
                                _channelActionStatus.value = "Storage destination restored to Saved Messages"
                            }
                            else -> Unit
                        }
                    }
                    loadUserChannels()
                }
            }
        }
    }

    private val dynamicStateFlow: StateFlow<DynamicSettingsState> = combine(
        combine(_exportedLogs, tdLibAuthManager.authState, _userChannels) { logs, auth, channels -> Triple(logs, auth, channels) },
        combine(_tdLibError, _isTdLibBusy, _channelActionStatus, _linkErrorWithFix, _isReconciling) { err, busy, chan, linkErr, recon ->
            FiveTuple(err, busy, chan, linkErr, recon)
        }
    ) { (logs, auth, channels), (err, busy, chan, linkErr, recon) ->
        DynamicSettingsState(
            exportedLogs = logs,
            authState = auth,
            tdLibError = err ?: if (auth is TdLibAuthState.Error) auth.message else null,
            isTdLibBusy = busy,
            channelActionStatus = chan,
            userChannels = channels,
            linkErrorWithFix = linkErr,
            isReconciling = recon
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), DynamicSettingsState())

    private data class FiveTuple<A, B, C, D, E>(val a: A, val b: B, val c: C, val d: D, val e: E)

    val uiState: StateFlow<SettingsUiState> = combine(
        preferencesDataSource.preferencesFlow,
        dynamicStateFlow,
        _isBatteryOptimizationIgnored,
        botDao.getAllFlow()
    ) { prefs, dyn, batteryIgnored, bots ->
        val dummyVars = CaptionVariables(
            fileName = "IMG_20261012_143000.jpg",
            relativePath = "DCIM/Camera/IMG_20261012_143000.jpg",
            fileSizeBytes = 4194304L, // 4 MB
            width = 4032,
            height = 3024,
            dateTakenEpochMs = 1728723600000L,
            dateAddedEpochMs = 1728723650000L,
            extension = "jpg",
            topicName = "Camera",
            deviceShortId = "9F2A1C",
            deviceModel = "Pixel 9 Pro",
            sha256Hash = "e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855"
        )

        val preview = CaptionBuilder.buildCaption(
            vars = dummyVars,
            template = prefs.captionTemplate,
            hidePath = prefs.hideRelativePath,
            hideDeviceId = prefs.hideDeviceId
        )

        val isUserAccount = prefs.activeConnectionMode.equals("USER_ACCOUNT", ignoreCase = true) ||
                prefs.activeConnectionMode.equals("MTPROTO_USER", ignoreCase = true)
        val hasConfigured = prefs.telegramApiId != 0 && prefs.telegramApiHash.isNotBlank()
        val isConnecting = isUserAccount && hasConfigured && (dyn.authState is TdLibAuthState.Uninitialized || dyn.authState is TdLibAuthState.AwaitingParameters)

        SettingsUiState(
            preferences = prefs,
            liveCaptionPreview = preview,
            exportedLogsText = dyn.exportedLogs,
            tdLibAuthState = dyn.authState,
            tdLibError = dyn.tdLibError,
            isTdLibBusy = dyn.isTdLibBusy,
            channelActionStatus = dyn.channelActionStatus,
            isBatteryOptimizationIgnored = batteryIgnored,
            hasConfiguredSession = hasConfigured,
            isSessionConnecting = isConnecting,
            availableBots = bots,
            userChannels = dyn.userChannels,
            linkErrorWithFix = dyn.linkErrorWithFix,
            isReconciling = dyn.isReconciling
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), SettingsUiState())



    // Dual-Engine & MTProto Actions
    fun setActiveConnectionMode(mode: String) {
        viewModelScope.launch {
            preferencesDataSource.setActiveConnectionMode(mode)
            if (mode.equals("USER_ACCOUNT", ignoreCase = true) || mode.equals("MTPROTO_USER", ignoreCase = true)) {
                tdLibClientManager.autoConnectIfConfigured()
                tdLibAuthManager.refreshAuthState()
            }
        }
    }

    fun setProxySettings(enabled: Boolean, host: String, port: Int, type: String) {
        viewModelScope.launch {
            preferencesDataSource.setProxySettings(enabled, host, port, type)
        }
    }

    fun setTelegramApiCredentials(apiId: Int, apiHash: String) {
        viewModelScope.launch {
            preferencesDataSource.setTelegramApiCredentials(apiId, apiHash)
        }
    }

    fun startTdLibAuth(apiId: Int, apiHash: String) {
        if (apiId <= 0 || apiHash.isBlank()) {
            _tdLibError.value = "Please enter valid API ID and API Hash"
            return
        }
        _isTdLibBusy.value = true
        _tdLibError.value = null
        viewModelScope.launch {
            preferencesDataSource.setTelegramApiCredentials(apiId, apiHash)
            tdLibAuthManager.start(apiId, apiHash)
            _isTdLibBusy.value = false
        }
    }

    fun sendTdLibPhoneNumber(phone: String) {
        if (phone.isBlank()) {
            _tdLibError.value = "Please enter phone number with country code"
            return
        }
        _isTdLibBusy.value = true
        _tdLibError.value = null
        viewModelScope.launch(Dispatchers.IO) {
            when (val res = tdLibAuthManager.sendPhoneNumber(phone.trim())) {
                is AppResult.Error -> _tdLibError.value = res.message
                else -> Unit
            }
            _isTdLibBusy.value = false
        }
    }

    fun sendTdLibCode(code: String) {
        if (code.isBlank()) {
            _tdLibError.value = "Please enter verification code"
            return
        }
        _isTdLibBusy.value = true
        _tdLibError.value = null
        viewModelScope.launch(Dispatchers.IO) {
            when (val res = tdLibAuthManager.sendCode(code.trim())) {
                is AppResult.Error -> _tdLibError.value = res.message
                else -> Unit
            }
            _isTdLibBusy.value = false
        }
    }

    fun sendTdLibPassword(password: String) {
        if (password.isBlank()) {
            _tdLibError.value = "Please enter 2FA password"
            return
        }
        _isTdLibBusy.value = true
        _tdLibError.value = null
        viewModelScope.launch(Dispatchers.IO) {
            when (val res = tdLibAuthManager.sendPassword(password)) {
                is AppResult.Error -> _tdLibError.value = res.message
                else -> Unit
            }
            _isTdLibBusy.value = false
        }
    }

    fun logOutTdLib() {
        _isTdLibBusy.value = true
        viewModelScope.launch(Dispatchers.IO) {
            tdLibAuthManager.logOut()
            preferencesDataSource.setTelegramApiCredentials(0, "")
            preferencesDataSource.setMtprotoTargetChat(0L, "Saved Messages")
            preferencesDataSource.setMtprotoTargetType("SAVED_MESSAGES")
            _channelActionStatus.value = "MTProto session disconnected"
            _isTdLibBusy.value = false
        }
    }

    fun retryConnectSession() {
        val prefs = preferencesDataSource.currentPreferences
        if (prefs.telegramApiId != 0 && prefs.telegramApiHash.isNotBlank()) {
            startTdLibAuth(prefs.telegramApiId, prefs.telegramApiHash)
        }
    }


    fun useSavedMessages() {
        _isTdLibBusy.value = true
        viewModelScope.launch(Dispatchers.IO) {
            when (val res = channelResolver.getSavedMessagesChatId()) {
                is AppResult.Success -> {
                    preferencesDataSource.setMtprotoTargetChat(res.data, "Saved Messages")
                    preferencesDataSource.setMtprotoTargetType("SAVED_MESSAGES")
                    _channelActionStatus.value = "Storage destination set to Saved Messages"
                }
                is AppResult.Error -> {
                    _channelActionStatus.value = "Failed to resolve Saved Messages: ${res.message}"
                }
                else -> Unit
            }
            _isTdLibBusy.value = false
        }
    }

    fun loadUserChannels() {
        viewModelScope.launch(ioDispatcher) {
            when (val res = channelResolver.getUserChannels(100)) {
                is AppResult.Success -> _userChannels.value = res.data
                else -> Unit
            }
        }
    }

    fun linkExistingChat(targetQuery: String, onComplete: ((Boolean) -> Unit)? = null) {
        if (targetQuery.isBlank()) {
            _channelActionStatus.value = "Please enter a valid @username, chat ID, or invite link."
            return
        }
        _isTdLibBusy.value = true
        _linkErrorWithFix.value = null
        _channelActionStatus.value = "Resolving target chat..."

        viewModelScope.launch(ioDispatcher) {
            when (val resolvedRes = channelResolver.resolveChatByQuery(targetQuery.trim())) {
                is AppResult.Success -> {
                    val channel = resolvedRes.data
                    // Run Preflight Check
                    when (val preflight = channelResolver.verifyWriteAccess(channel.chatId, needCreateTopics = channel.isForum)) {
                        is com.televault.core.telegram.tdlib.PreflightResult.Failure -> {
                            _isTdLibBusy.value = false
                            _linkErrorWithFix.value = Pair(preflight.userMessage, preflight.fixAction)
                            _channelActionStatus.value = "Cannot link chat: ${preflight.userMessage}"
                            onComplete?.invoke(false)
                            return@launch
                        }
                        com.televault.core.telegram.tdlib.PreflightResult.Success -> Unit
                    }

                    // Map target type
                    val type = when {
                        channel.chatId == (channelResolver.getSavedMessagesChatId() as? AppResult.Success)?.data -> "SAVED_MESSAGES"
                        channel.isChannel -> "CHANNEL"
                        channel.isForum -> "SUPERGROUP"
                        else -> "GROUP"
                    }

                    preferencesDataSource.setMtprotoTargetChat(channel.chatId, channel.title)
                    preferencesDataSource.setMtprotoTargetType(type)
                    _channelActionStatus.value = "Linked to '${channel.title}'! Reconciling existing uploads..."

                    // If forum, initialize rule topics
                    if (channel.isForum) {
                        try {
                            channelResolver.createRuleTopics(channel.chatId)
                        } catch (e: Exception) {
                            StructuredLogger.w("SettingsViewModel", "Topic init notice: ${e.message}")
                        }
                    }

                    // Auto-reconcile history
                    when (val recRes = channelResolver.reconcileChatHistory(channel.chatId)) {
                        is AppResult.Success -> {
                            val r = recRes.data
                            _channelActionStatus.value = "Linked to '${channel.title}'. Scanned ${r.scannedMessages} messages: ${r.matchedFiles} exact matches, ${r.probableMatches} probable matches."
                        }
                        is AppResult.Error -> {
                            _channelActionStatus.value = "Linked to '${channel.title}'. (Remote scan notice: ${recRes.message})"
                        }
                        else -> Unit
                    }

                    _isTdLibBusy.value = false
                    onComplete?.invoke(true)
                }
                is AppResult.Error -> {
                    _isTdLibBusy.value = false
                    _channelActionStatus.value = "Could not resolve chat: ${resolvedRes.message}"
                    onComplete?.invoke(false)
                }
                else -> {
                    _isTdLibBusy.value = false
                    onComplete?.invoke(false)
                }
            }
        }
    }

    fun reconcileChatNow() {
        val prefs = preferencesDataSource.currentPreferences
        val chatId = prefs.mtprotoTargetChatId
        if (chatId == 0L) {
            _channelActionStatus.value = "Please link a chat or channel first before reconciling."
            return
        }
        _isReconciling.value = true
        _channelActionStatus.value = "Scanning Telegram chat history to reconcile uploads..."

        viewModelScope.launch(ioDispatcher) {
            when (val res = channelResolver.reconcileChatHistory(chatId)) {
                is AppResult.Success -> {
                    val r = res.data
                    _channelActionStatus.value = "Reconciled! Scanned ${r.scannedMessages} messages: ${r.matchedFiles} exact matches, ${r.probableMatches} probable, ${r.newlyMarkedUploaded} newly indexed."
                }
                is AppResult.Error -> {
                    _channelActionStatus.value = "Reconciliation error: ${res.message}"
                }
                else -> Unit
            }
            _isReconciling.value = false
        }
    }

    fun dismissLinkError() {
        _linkErrorWithFix.value = null
    }

    fun createTeleVaultCloudChannel(
        title: String = "TeleVault Cloud (Channel)",
        description: String = "Encrypted personal media vault broadcast channel"
    ) {
        _isTdLibBusy.value = true
        viewModelScope.launch(ioDispatcher) {
            when (val res = channelResolver.getOrCreateBackupChannel(title, description)) {
                is AppResult.Success -> {
                    preferencesDataSource.setMtprotoTargetChat(res.data, title)
                    preferencesDataSource.setMtprotoTargetType("CHANNEL")
                    _channelActionStatus.value = "Linked to $title (ID: ${res.data}) [Broadcast Channel]"
                }
                is AppResult.Error -> {
                    _channelActionStatus.value = "Failed to create channel: ${res.message}"
                }
                else -> Unit
            }
            _isTdLibBusy.value = false
        }
    }

    fun createTeleVaultCloudSupergroup(
        title: String = "TeleVault Cloud (Supergroup)",
        description: String = "Encrypted media vault supergroup with topic sections"
    ) {
        _isTdLibBusy.value = true
        viewModelScope.launch(ioDispatcher) {
            when (val res = channelResolver.getOrCreateBackupSupergroup(title, description)) {
                is AppResult.Success -> {
                    preferencesDataSource.setMtprotoTargetChat(res.data, title)
                    preferencesDataSource.setMtprotoTargetType("SUPERGROUP")
                    _channelActionStatus.value = "Linked to $title (ID: ${res.data}) [Supergroup with Topics]"
                }
                is AppResult.Error -> {
                    _channelActionStatus.value = "Failed to create supergroup: ${res.message}"
                }
                else -> Unit
            }
            _isTdLibBusy.value = false
        }
    }

    fun createTeleVaultBasicGroup(
        title: String = "TeleVault Group",
        invitedUserId: Long? = null
    ) {
        _isTdLibBusy.value = true
        viewModelScope.launch(ioDispatcher) {
            when (val res = channelResolver.getOrCreateBackupBasicGroup(title, invitedUserId)) {
                is AppResult.Success -> {
                    preferencesDataSource.setMtprotoTargetChat(res.data, title)
                    preferencesDataSource.setMtprotoTargetType("BASIC_GROUP")
                    _channelActionStatus.value = "Linked to $title (ID: ${res.data}) [Basic Group]"
                }
                is AppResult.Error -> {
                    _channelActionStatus.value = "Failed to create group: ${res.message}"
                }
                else -> Unit
            }
            _isTdLibBusy.value = false
        }
    }


    fun setUploadPreviewsEnabled(enabled: Boolean) {
        viewModelScope.launch {
            preferencesDataSource.setUploadPreviewsEnabled(enabled)
        }
    }

    fun setPreviewResolution(resolution: String) {
        viewModelScope.launch {
            preferencesDataSource.setPreviewResolution(resolution)
        }
    }

    fun setMediaUploadMode(mode: String) {
        viewModelScope.launch {
            preferencesDataSource.setMediaUploadMode(mode)
        }
    }

    fun setBackupScheduleMode(mode: String) {
        viewModelScope.launch {
            preferencesDataSource.setBackupScheduleMode(mode)
        }
    }

    fun setScheduledBackupTime(hour: Int, minute: Int) {
        viewModelScope.launch {
            preferencesDataSource.setScheduledBackupTime(hour, minute)
        }
    }

    fun runBackupNow() {
        val prefs = preferencesDataSource.currentPreferences
        workScheduler?.triggerUploadWork(prefs)
        _channelActionStatus.value = "Backup scan and upload initiated."
    }

    fun createRuleTopics() {
        val prefs = preferencesDataSource.currentPreferences
        val targetChatId = if (prefs.mtprotoTargetChatId != 0L) {
            prefs.mtprotoTargetChatId
        } else {
            prefs.supergroupChatId.toLongOrNull() ?: 0L
        }
        if (targetChatId == 0L) {
            _channelActionStatus.value = "Please link a Supergroup or Group first to create topics."
            return
        }
        _isTdLibBusy.value = true
        viewModelScope.launch(ioDispatcher) {
            try {
                val resolvedChatId = channelResolver.checkAndResolveMigration(targetChatId)
                val finalChatId = if (resolvedChatId != 0L) resolvedChatId else targetChatId
                if (finalChatId != targetChatId) {
                    preferencesDataSource.setMtprotoTargetChat(finalChatId, prefs.mtprotoTargetTitle)
                }
                preferencesDataSource.setMtprotoTargetType("SUPERGROUP")

                when (val res = channelResolver.createRuleTopics(finalChatId)) {
                    is AppResult.Success -> {
                        val topics = res.data
                        _channelActionStatus.value = if (topics.isNotEmpty()) {
                            "Created ${topics.size} rule topics: ${topics.joinToString(", ")}"
                        } else {
                            "Rule topics initialized and verified in group."
                        }
                    }
                    is AppResult.Error -> {
                        _channelActionStatus.value = "Failed to initialize rule topics: ${res.message}"
                    }
                    else -> Unit
                }
            } finally {
                _isTdLibBusy.value = false
            }
        }
    }

    fun dismissChannelActionStatus() {
        _channelActionStatus.value = null
    }

    // Existing Preference Setters
    fun updateCaptionTemplate(template: String) {
        viewModelScope.launch { preferencesDataSource.setCaptionTemplate(template) }
    }

    fun resetCaptionTemplate() {
        viewModelScope.launch { preferencesDataSource.setCaptionTemplate(CaptionBuilder.DEFAULT_TEMPLATE) }
    }

    fun setHideRelativePath(hide: Boolean) {
        viewModelScope.launch { preferencesDataSource.setHideRelativePath(hide) }
    }

    fun setHideDeviceId(hide: Boolean) {
        viewModelScope.launch { preferencesDataSource.setHideDeviceId(hide) }
    }

    fun setRequireWifi(wifiOnly: Boolean) {
        viewModelScope.launch { preferencesDataSource.setRequireWifi(wifiOnly) }
    }

    fun setRequireCharging(chargingOnly: Boolean) {
        viewModelScope.launch { preferencesDataSource.setRequireCharging(chargingOnly) }
    }

    fun setAutoUploadNewMedia(autoUpload: Boolean) {
        viewModelScope.launch { preferencesDataSource.setAutoUploadNewMedia(autoUpload) }
    }

    fun setSupergroupId(id: String) {
        val clean = com.televault.core.common.util.TelegramChatIdHelper.sanitizeChatId(id)
        viewModelScope.launch { preferencesDataSource.setSupergroupChatId(clean) }
    }

    fun setCustomBotApiUrl(url: String) {
        viewModelScope.launch { preferencesDataSource.setCustomBotApiServerUrl(url) }
    }

    fun setSmartTagging(enabled: Boolean) {
        viewModelScope.launch { preferencesDataSource.setEnableSmartTagging(enabled) }
    }

    fun setGlobalEncryption(enabled: Boolean) {
        viewModelScope.launch { preferencesDataSource.setGlobalEncryptionEnabled(enabled) }
    }

    fun setMaxUploadFileSizeMb(limitMb: Long) {
        viewModelScope.launch { preferencesDataSource.setMaxUploadFileSizeMb(limitMb) }
    }

    fun setExcludedScanFolders(folders: Set<String>) {
        viewModelScope.launch { preferencesDataSource.setExcludedScanFolders(folders) }
    }

    fun addExcludedScanFolder(folder: String) {
        viewModelScope.launch { preferencesDataSource.addExcludedScanFolder(folder) }
    }

    fun removeExcludedScanFolder(folder: String) {
        viewModelScope.launch { preferencesDataSource.removeExcludedScanFolder(folder) }
    }

    fun setThemeMode(mode: String) {
        viewModelScope.launch { preferencesDataSource.setThemeMode(mode) }
    }

    fun exportLogs() {
        _exportedLogs.value = StructuredLogger.exportLogsAsString()
    }

    fun dismissLogsDialog() {
        _exportedLogs.value = null
    }

    fun refreshBatteryOptimizationStatus() {
        _isBatteryOptimizationIgnored.value = BatteryOptimizationHelper.isIgnoringBatteryOptimizations(context)
    }

    fun requestBatteryExemption(activityContext: Context) {
        try {
            val intent = BatteryOptimizationHelper.createExemptionRequestIntent(activityContext)
            activityContext.startActivity(intent)
        } catch (e: Exception) {
            try {
                val fallbackIntent = BatteryOptimizationHelper.createGenericBatterySettingsIntent()
                activityContext.startActivity(fallbackIntent)
            } catch (fallbackEx: Exception) {
                StructuredLogger.e("SettingsViewModel", "Failed to launch battery settings: ${fallbackEx.message}")
            }
        }
    }
}
