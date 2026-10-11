package com.televault.core.common.model

import kotlinx.serialization.Serializable

@Serializable
enum class BotStatus {
    ACTIVE,
    RATE_LIMITED,
    DISABLED_AUTH_ERROR,
    DISABLED_PERMISSIONS
}
