package com.drdisagree.teledrive.core.telegram

import com.drdisagree.teledrive.domain.model.DriveRole

data class StorageChannel(
    val chatId: Long,
    val title: String,
    val documentCount: Int,
    val photoPath: String? = null,
    val role: DriveRole = DriveRole.OWNER,
    val memberCount: Int = 0
)
