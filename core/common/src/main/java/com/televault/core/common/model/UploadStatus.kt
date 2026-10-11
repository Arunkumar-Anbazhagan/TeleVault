package com.televault.core.common.model

import kotlinx.serialization.Serializable

@Serializable
enum class UploadStatus {
    PENDING,
    UPLOADING,
    DONE,
    FAILED,
    PAUSED,
    SKIPPED
}
