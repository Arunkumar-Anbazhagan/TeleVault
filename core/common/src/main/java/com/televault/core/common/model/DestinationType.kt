package com.televault.core.common.model

import kotlinx.serialization.Serializable

@Serializable
enum class DestinationType {
    TELEGRAM_TOPIC,
    WHATSAPP_SHARE_SHEET
}
