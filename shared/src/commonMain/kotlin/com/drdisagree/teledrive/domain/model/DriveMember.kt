package com.drdisagree.teledrive.domain.model


data class DriveMember(
    val userId: Long,
    val name: String,
    val role: DriveRole,
    val isMe: Boolean
)
