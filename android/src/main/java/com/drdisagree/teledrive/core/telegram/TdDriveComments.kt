package com.drdisagree.teledrive.core.telegram

import com.drdisagree.teledrive.domain.model.DriveComment
import org.drinkless.tdlib.TdApi

/** The group next to a shared drive in which its files are talked about. */
internal class TdDriveComments(private val telegram: TdDriveSharing.Sender) : DriveComments {

    override suspend fun isOn(chatId: Long): Boolean = linkOf(chatId) != null

    override suspend fun turnOn(chatId: Long, driveName: String) {
        if (isOn(chatId)) return
        val group = telegram.request(
            TdApi.CreateNewSupergroupChat("$driveName · RayDrive".take(MAX_TITLE), false, false, "", null, 0, false)
        )
        (group.type as? TdApi.ChatTypeSupergroup)?.let {
            telegram.request(TdApi.ToggleSupergroupIsAllHistoryAvailable(it.supergroupId, true))
        }
        val link = telegram.request(TdApi.CreateChatInviteLink(group.id, INVITE_NAME, 0, 0, false)).inviteLink
        telegram.request(TdApi.SetChatDescription(chatId, DriveComments.withLink(descriptionOf(chatId), link)))
    }

    override suspend fun of(chatId: Long, fileId: String): List<DriveComment> {
        val group = enter(chatId)
        val me = telegram.request(TdApi.GetMe()).id
        val names = HashMap<Long, String>()
        return telegram.request(searchFor(group, DriveComments.tagOf(fileId))).messages
            .mapNotNull { message ->
                val text = (message.content as? TdApi.MessageText)?.text?.text ?: return@mapNotNull null
                val said = DriveComments.textFor(fileId, text) ?: return@mapNotNull null
                val sender = (message.senderId as? TdApi.MessageSenderUser)?.userId
                val name = sender?.let { id -> names.getOrPut(id) { nameOf(id) } }.orEmpty()
                DriveComment(message.id, name, message.isOutgoing || sender == me, said, message.date * 1000L)
            }.sortedBy { it.sentAt }
    }

    override suspend fun add(chatId: Long, fileId: String, fileName: String, text: String): DriveComment {
        val group = enter(chatId)
        val content = TdApi.InputMessageText(
            TdApi.FormattedText(DriveComments.compose(fileId, fileName, text), emptyArray()), null, false
        )
        val sent = telegram.request(messageTo(group, content))
        val me = telegram.request(TdApi.GetMe())
        return DriveComment(sent.id, "${me.firstName} ${me.lastName}".trim(), true, text.trim(), sent.date * 1000L)
    }

    override suspend fun remove(chatId: Long, commentId: Long) {
        telegram.request(TdApi.DeleteMessages(enter(chatId), longArrayOf(commentId), true))
    }

    /** Someone put out of the drive must not keep reading along, and their old link must stop working. */
    suspend fun expel(chatId: Long, userId: Long) {
        val link = linkOf(chatId) ?: return
        val group = enter(chatId)
        val member = TdApi.MessageSenderUser(userId)
        telegram.request(TdApi.SetChatMemberStatus(group, member, TdApi.ChatMemberStatusBanned()))
        telegram.request(TdApi.RevokeChatInviteLink(group, link))
        val next = telegram.request(TdApi.CreateChatInviteLink(group, INVITE_NAME, 0, 0, false)).inviteLink
        telegram.request(TdApi.SetChatDescription(chatId, DriveComments.withLink(descriptionOf(chatId), next)))
        telegram.request(TdApi.SetChatMemberStatus(group, member, TdApi.ChatMemberStatusLeft()))
    }

    suspend fun leave(chatId: Long) {
        val link = linkOf(chatId) ?: return
        val group = telegram.request(TdApi.CheckChatInviteLink(link)).chatId
        if (group != 0L && isIn(group)) telegram.request(TdApi.LeaveChat(group))
    }

    private suspend fun enter(chatId: Long): Long {
        val link = linkOf(chatId) ?: throw TelegramException(BAD_REQUEST, "Comments are off")
        val known = telegram.request(TdApi.CheckChatInviteLink(link)).chatId
        if (known != 0L && isIn(known)) return known
        telegram.request(TdApi.JoinChatByInviteLink(link))
        return telegram.request(TdApi.CheckChatInviteLink(link)).chatId
    }

    private suspend fun isIn(group: Long): Boolean {
        val supergroup = (telegram.request(TdApi.GetChat(group)).type as? TdApi.ChatTypeSupergroup)?.supergroupId ?: return false
        return when (telegram.request(TdApi.GetSupergroup(supergroup)).status) {
            is TdApi.ChatMemberStatusLeft, is TdApi.ChatMemberStatusBanned -> false
            else -> true
        }
    }

    private suspend fun linkOf(chatId: Long): String? = DriveComments.linkIn(descriptionOf(chatId))

    private suspend fun descriptionOf(chatId: Long): String {
        val supergroup = (telegram.request(TdApi.GetChat(chatId)).type as? TdApi.ChatTypeSupergroup)?.supergroupId ?: return ""
        return telegram.request(TdApi.GetSupergroupFullInfo(supergroup)).description.orEmpty()
    }

    private suspend fun nameOf(userId: Long): String =
        telegram.request(TdApi.GetUser(userId)).let { "${it.firstName} ${it.lastName}".trim() }

    private companion object {
        const val INVITE_NAME = "RayDrive"
        const val MAX_TITLE = 100
        const val PAGE = 100
        const val BAD_REQUEST = 400

        fun searchFor(group: Long, tag: String) = TdApi.SearchChatMessages().apply {
            chatId = group
            query = tag
            limit = PAGE
        }

        fun messageTo(group: Long, content: TdApi.InputMessageContent) = TdApi.SendMessage().apply {
            chatId = group
            inputMessageContent = content
        }
    }
}
