package com.drdisagree.teledrive.core.telegram

import com.drdisagree.teledrive.domain.model.DriveMember
import com.drdisagree.teledrive.domain.model.DriveRole

/** People and drives; every call fails with a [TelegramException] when Telegram refuses. */
interface DriveSharing {

    /** Null when the account cannot open the drive any more. */
    suspend fun standing(chatId: Long): DriveStanding?

    /** The link that lets anyone who has it join as a viewer; made once and then kept. */
    suspend fun inviteLink(chatId: Long): String

    /** Takes back every link, so only people who are already in stay in. */
    suspend fun revokeInvites(chatId: Long)

    /** Null when the link leads to something that is not a drive. */
    suspend fun look(link: String): InvitedDrive?

    suspend fun join(link: String): StorageChannel

    suspend fun members(chatId: Long): List<DriveMember>

    suspend fun setRole(chatId: Long, userId: Long, role: DriveRole)

    /** The old links stop working too, or the person could walk right back in. */
    suspend fun remove(chatId: Long, userId: Long)

    suspend fun leave(chatId: Long)
}

/** [invited] is true while a link is out, even if nobody has used it yet. */
data class DriveStanding(val role: DriveRole, val memberCount: Int, val invited: Boolean) {

    /** Whether someone else can read what is in the drive, now or by opening a link. */
    val isShared: Boolean get() = role != DriveRole.OWNER || memberCount > 1 || invited
}

data class InvitedDrive(val title: String, val memberCount: Int, val alreadyIn: Boolean)
