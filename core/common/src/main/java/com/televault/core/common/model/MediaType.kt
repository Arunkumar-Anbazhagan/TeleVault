package com.televault.core.common.model

import kotlinx.serialization.Serializable

@Serializable
enum class MediaType {
    PHOTO,
    VIDEO,
    DOCUMENT;

    companion object {
        fun fromMimeType(mimeType: String?): MediaType {
            return when {
                mimeType == null -> DOCUMENT
                mimeType.startsWith("image/") -> PHOTO
                mimeType.startsWith("video/") -> VIDEO
                else -> DOCUMENT
            }
        }
    }
}
