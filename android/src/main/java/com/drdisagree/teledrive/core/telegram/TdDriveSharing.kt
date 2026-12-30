package com.drdisagree.teledrive.core.telegram

import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.domain.model.DriveMember
import com.drdisagree.teledrive.domain.model.DriveRole
import org.drinkless.tdlib.TdApi

/** Channel members are the people of a drive, and channel admins its editors. */
internal class TdDriveSharing(private val telegram: Sender, private val comments: TdDriveComments) : DriveSharing {

    /** The signed-in client, which waits for the login and gives every request a deadline. */
    interface Sender {
        suspend fun <T : TdApi.Object> request(function: TdApi.Function<T>): T
    }

    override suspend fun standing(chatId: Long): DriveStanding? {
        val supergroupId = supergroupOf(chatId) ?: return null
        val role = roleIn(supergroupId) ?: return null
        return DriveStanding(
            role = role,
            memberCount = memberCount(supergroupId),
            invited = role == DriveRole.OWNER && invites(chatId).isNotEmpty()
        )
    }

    suspend fun roleIn(supergroupId: Long): DriveRole? =
        telegram.request(TdApi.GetSupergroup(supergroupId)).status.toRole()

    suspend fun memberCount(supergroupId: Long): Int =
        telegram.request(TdApi.GetSupergroupFullInfo(supergroupId)).memberCount

    override suspend fun inviteLink(chatId: Long): String =
        (invites(chatId).firstOrNull()
            ?: telegram.request(TdApi.CreateChatInviteLink(chatId, INVITE_NAME, 0, 0, false))).inviteLink

    override suspend fun revokeInvites(chatId: Long) {
        invites(chatId).forEach { telegram.request(TdApi.RevokeChatInviteLink(chatId, it.inviteLink)) }
    }

    /** The primary link every channel has is never shown to anyone, so it does not count. */
    private suspend fun invites(chatId: Long): List<TdApi.ChatInviteLink> {
        val me = telegram.request(TdApi.GetMe()).id
        return telegram.request(TdApi.GetChatInviteLinks(chatId, me, false, 0, "", INVITE_PAGE)).inviteLinks
            .filter { !it.isPrimary && !it.isRevoked }
    }

    override suspend fun look(link: String): InvitedDrive? {
        val info = telegram.request(TdApi.CheckChatInviteLink(link))
        if (info.type !is TdApi.InviteLinkChatTypeChannel || !isDrive(info)) return null
        return InvitedDrive(info.title, info.memberCount, alreadyIn = info.chatId != 0L && isIn(info.chatId))
    }

    /** A drive shared by someone else is only recognised by its marker, never by its title. */
    private fun isDrive(info: TdApi.ChatInviteLinkInfo): Boolean = info.description.orEmpty().contains(DRIVE_MARKER)

    private suspend fun isIn(chatId: Long): Boolean = try {
        standing(chatId) != null
    } catch (_: TelegramException) {
        false
    }

    override suspend fun join(link: String): StorageChannel {
        val before = telegram.request(TdApi.CheckChatInviteLink(link))
        if (!isDrive(before)) throw TelegramException(BAD_REQUEST, "The link does not lead to a drive")
        if (before.chatId == 0L || !isIn(before.chatId)) {
            telegram.request(TdApi.JoinChatByInviteLink(link))
        }
        val chatId = telegram.request(TdApi.CheckChatInviteLink(link)).chatId
        val standing = standing(chatId) ?: throw TelegramException(BAD_REQUEST, "The drive did not open")
        SafeLog.d(TAG, "Joined a shared drive")
        return StorageChannel(
            chatId = chatId,
            title = before.title,
            documentCount = 0,
            role = standing.role,
            memberCount = standing.memberCount
        )
    }

    override suspend fun members(chatId: Long): List<DriveMember> {
        val supergroupId = supergroupOf(chatId) ?: return emptyList()
        val me = telegram.request(TdApi.GetMe()).id
        return telegram.request(
            TdApi.GetSupergroupMembers(supergroupId, TdApi.SupergroupMembersFilterRecent(), 0, MEMBER_PAGE)
        ).members.mapNotNull { member ->
            val userId = (member.memberId as? TdApi.MessageSenderUser)?.userId ?: return@mapNotNull null
            val role = member.status.toRole() ?: return@mapNotNull null
            val user = telegram.request(TdApi.GetUser(userId))
            DriveMember(userId, "${user.firstName} ${user.lastName}".trim(), role, isMe = userId == me)
        }.sortedWith(compareBy({ it.role }, { it.name.lowercase() }))
    }

    override suspend fun setRole(chatId: Long, userId: Long, role: DriveRole) {
        val status = when (role) {
            DriveRole.EDITOR -> TdApi.ChatMemberStatusAdministrator().apply {
                rights = TdApi.ChatAdministratorRights().apply {
                    canManageChat = true
                    canPostMessages = true
                    canEditMessages = true
                    canDeleteMessages = true
                }
            }
            DriveRole.VIEWER -> TdApi.ChatMemberStatusMember()
            DriveRole.OWNER -> throw TelegramException(BAD_REQUEST, "A drive cannot change owner")
        }
        telegram.request(TdApi.SetChatMemberStatus(chatId, TdApi.MessageSenderUser(userId), status))
    }

    /** Banning is what removes someone; lifting it again lets a later invite work. */
    override suspend fun remove(chatId: Long, userId: Long) {
        val member = TdApi.MessageSenderUser(userId)
        telegram.request(TdApi.SetChatMemberStatus(chatId, member, TdApi.ChatMemberStatusBanned()))
        revokeInvites(chatId)
        telegram.request(TdApi.SetChatMemberStatus(chatId, member, TdApi.ChatMemberStatusLeft()))
        comments.expel(chatId, userId)
    }

    override suspend fun leave(chatId: Long) {
        try {
            comments.leave(chatId)
        } catch (e: TelegramException) {
            SafeLog.w(TAG, "Could not leave the group for comments", e)
        }
        telegram.request(TdApi.LeaveChat(chatId))
        SafeLog.d(TAG, "Left a shared drive")
    }

    private suspend fun supergroupOf(chatId: Long): Long? =
        (telegram.request(TdApi.GetChat(chatId)).type as? TdApi.ChatTypeSupergroup)?.supergroupId

    /** An admin who may not do all of it would leave the drive half changed, so counts as a viewer. */
    private fun TdApi.ChatMemberStatus.toRole(): DriveRole? = when (this) {
        is TdApi.ChatMemberStatusCreator -> DriveRole.OWNER
        is TdApi.ChatMemberStatusAdministrator ->
            if (rights.canPostMessages && rights.canEditMessages && rights.canDeleteMessages) {
                DriveRole.EDITOR
            } else {
                DriveRole.VIEWER
            }
        is TdApi.ChatMemberStatusMember -> DriveRole.VIEWER
        else -> null
    }

    companion object {
        /** In the description of every drive's channel. */
        const val DRIVE_MARKER = "#teledrive-storage"
        private const val TAG = "DriveSharing"
        private const val INVITE_NAME = "RayDrive"
        private const val INVITE_PAGE = 100
        private const val MEMBER_PAGE = 200
        private const val BAD_REQUEST = 400
    }
}
