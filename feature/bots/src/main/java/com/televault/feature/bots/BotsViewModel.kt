package com.televault.feature.bots

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.televault.core.common.model.AppResult
import com.televault.core.data.database.entity.BotEntity
import com.televault.core.data.datastore.TeleVaultPreferencesDataSource
import com.televault.core.telegram.pool.BotPoolManager
import com.televault.core.telegram.pool.BotRateLimiter
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

data class BotsUiState(
    val bots: List<BotEntity> = emptyList(),
    val supergroupId: String = "",
    val isAddingBot: Boolean = false,
    val addError: String? = null,
    val isRefreshing: Boolean = false
)

@HiltViewModel
class BotsViewModel @Inject constructor(
    private val botPoolManager: BotPoolManager,
    private val botRateLimiter: BotRateLimiter,
    private val preferencesDataSource: TeleVaultPreferencesDataSource
) : ViewModel() {

    private val _isAdding = MutableStateFlow(false)
    private val _addError = MutableStateFlow<String?>(null)
    private val _isRefreshing = MutableStateFlow(false)

    val uiState: StateFlow<BotsUiState> = combine(
        botPoolManager.allBotsFlow,
        preferencesDataSource.preferencesFlow,
        _isAdding,
        _addError,
        _isRefreshing
    ) { bots, prefs, adding, error, refreshing ->
        BotsUiState(
            bots = bots,
            supergroupId = prefs.supergroupChatId,
            isAddingBot = adding,
            addError = error,
            isRefreshing = refreshing
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), BotsUiState())

    fun addBotToken(token: String, onSuccess: () -> Unit) {
        val cleanToken = token.trim()
        if (cleanToken.isBlank()) {
            _addError.value = "Token cannot be empty"
            return
        }

        _isAdding.value = true
        _addError.value = null

        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            val supergroup = com.televault.core.common.util.TelegramChatIdHelper.sanitizeChatId(
                preferencesDataSource.preferencesFlow.first().supergroupChatId
            )
            when (val res = botPoolManager.validateAndAddBot(cleanToken, supergroup)) {
                is AppResult.Success -> {
                    _isAdding.value = false
                    _addError.value = null
                    onSuccess()
                }
                is AppResult.Error -> {
                    _isAdding.value = false
                    _addError.value = res.message
                }
                is AppResult.Loading -> Unit
            }
        }
    }

    fun testBot(botToken: String, onResult: (String) -> Unit, onError: (String) -> Unit) {
        val supergroup = com.televault.core.common.util.TelegramChatIdHelper.sanitizeChatId(uiState.value.supergroupId)
        if (supergroup.isBlank()) {
            onError("Supergroup Chat ID is not configured (must begin with -100)")
            return
        }
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            when (val res = botPoolManager.testGroupConnection(botToken, supergroup)) {
                is AppResult.Success -> onResult(res.data)
                is AppResult.Error -> onError(res.message)
                is AppResult.Loading -> Unit
            }
        }
    }

    fun refreshRights() {
        val supergroup = com.televault.core.common.util.TelegramChatIdHelper.sanitizeChatId(uiState.value.supergroupId)
        if (supergroup.isBlank()) return
        _isRefreshing.value = true
        viewModelScope.launch(kotlinx.coroutines.Dispatchers.IO) {
            botPoolManager.refreshBotRights(supergroup)
            _isRefreshing.value = false
        }
    }

    fun removeBot(botId: Long) {
        viewModelScope.launch {
            botPoolManager.removeBot(botId)
        }
    }

    fun getRemainingCooldown(token: String): Int {
        return botRateLimiter.getRemainingCooldownSeconds(token)
    }
}
