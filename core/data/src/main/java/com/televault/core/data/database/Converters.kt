package com.televault.core.data.database

import androidx.room.TypeConverter
import com.televault.core.common.model.BotStatus
import com.televault.core.common.model.DestinationType
import com.televault.core.common.model.UploadStatus

class Converters {

    @TypeConverter
    fun fromUploadStatus(status: UploadStatus?): String? = status?.name

    @TypeConverter
    fun toUploadStatus(value: String?): UploadStatus? =
        value?.let { runCatching { UploadStatus.valueOf(it) }.getOrDefault(UploadStatus.PENDING) }

    @TypeConverter
    fun fromDestinationType(type: DestinationType?): String? = type?.name

    @TypeConverter
    fun toDestinationType(value: String?): DestinationType? =
        value?.let { runCatching { DestinationType.valueOf(it) }.getOrDefault(DestinationType.TELEGRAM_TOPIC) }

    @TypeConverter
    fun fromBotStatus(status: BotStatus?): String? = status?.name

    @TypeConverter
    fun toBotStatus(value: String?): BotStatus? =
        value?.let { runCatching { BotStatus.valueOf(it) }.getOrDefault(BotStatus.ACTIVE) }
}
