package com.drdisagree.teledrive.core.telegram

import com.drdisagree.teledrive.data.local.dao.StorageChannelDao
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emitAll
import kotlinx.coroutines.flow.flow

/**
 * Refuses to change a drive the user may only look at. Telegram would refuse as well, but with errors
 * that look like damage and are tried again.
 */
class ReadOnlyDrives(
    private val inner: TelegramClient,
    private val drives: StorageChannelDao
) : TelegramClient by inner {

    private suspend fun check(chatId: Long) {
        if (drives.byId(chatId)?.role?.canWrite == false) throw TelegramException(REFUSED, "This drive can only be read")
    }

    override fun uploadDocument(
        chatId: Long,
        localPath: String,
        fileName: String,
        mimeType: String,
        caption: String,
        thumbnailPath: String?
    ): Flow<TelegramUploadEvent> = flow {
        check(chatId)
        emitAll(inner.uploadDocument(chatId, localPath, fileName, mimeType, caption, thumbnailPath))
    }

    override suspend fun editDocument(chatId: Long, messageId: Long, localPath: String, caption: String): RemoteDocument {
        check(chatId)
        return inner.editDocument(chatId, messageId, localPath, caption)
    }

    override suspend fun editCaption(chatId: Long, messageId: Long, caption: String) {
        check(chatId)
        inner.editCaption(chatId, messageId, caption)
    }

    override suspend fun copyDocument(
        chatId: Long,
        remoteFileId: String,
        fileName: String,
        mimeType: String,
        caption: String
    ): RemoteDocument {
        check(chatId)
        return inner.copyDocument(chatId, remoteFileId, fileName, mimeType, caption)
    }

    override suspend fun deleteMessages(chatId: Long, messageIds: List<Long>) {
        check(chatId)
        inner.deleteMessages(chatId, messageIds)
    }

    companion object {
        const val REFUSED = 403
    }
}
