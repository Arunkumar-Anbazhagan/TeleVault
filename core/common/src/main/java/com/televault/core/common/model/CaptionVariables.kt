package com.televault.core.common.model

import kotlinx.serialization.Serializable

@Serializable
data class CaptionVariables(
    val fileName: String,
    val relativePath: String,
    val fileSizeBytes: Long,
    val width: Int,
    val height: Int,
    val dateTakenEpochMs: Long?,
    val dateAddedEpochMs: Long,
    val extension: String,
    val topicName: String,
    val deviceShortId: String,
    val deviceModel: String,
    val sha256Hash: String
)
