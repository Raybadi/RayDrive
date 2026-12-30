package com.drdisagree.teledrive.domain.model

data class FileVersion(
    val fileId: String,
    val messageId: Long,
    val name: String,
    val sizeBytes: Long,
    val modifiedAt: Long,
    val savedAt: Long
)
