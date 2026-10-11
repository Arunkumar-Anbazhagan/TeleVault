package com.televault.core.common.model

sealed interface AppResult<out T> {
    data class Success<out T>(val data: T) : AppResult<T>
    data class Error(val exception: Throwable, val message: String = exception.message ?: "Unknown error") : AppResult<Nothing>
    data object Loading : AppResult<Nothing>
}
