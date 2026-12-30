package com.drdisagree.teledrive.data.repository

import com.drdisagree.teledrive.core.telegram.DriveSharing
import com.drdisagree.teledrive.core.telegram.DriveStanding
import com.drdisagree.teledrive.core.telegram.InvitedDrive
import com.drdisagree.teledrive.core.telegram.StorageChannel
import com.drdisagree.teledrive.domain.model.DriveRole
import com.drdisagree.teledrive.testing.unused

internal class FakeSharing(var standing: DriveStanding?) : DriveSharing by unused() {
    val calls = mutableListOf<String>()

    override suspend fun standing(chatId: Long): DriveStanding? = standing

    override suspend fun inviteLink(chatId: Long): String = "https://t.me/+abcdefgh".also { calls += "invite" }

    override suspend fun look(link: String): InvitedDrive? = InvitedDrive("TeleDrive Keluarga", 3, alreadyIn = false)

    override suspend fun join(link: String): StorageChannel =
        StorageChannel(OTHERS, "TeleDrive Keluarga", 0, role = DriveRole.VIEWER, memberCount = 4)

    override suspend fun leave(chatId: Long) {
        calls += "leave $chatId"
    }

    companion object {
        const val OTHERS = -500L
    }
}
