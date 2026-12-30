package com.drdisagree.teledrive.domain.model


data class DriveComment(val id: Long, val author: String, val isMine: Boolean, val text: String, val sentAt: Long)
