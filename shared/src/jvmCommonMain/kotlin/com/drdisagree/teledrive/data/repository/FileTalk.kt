package com.drdisagree.teledrive.data.repository

import com.drdisagree.teledrive.core.common.AppError
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.telegram.DriveComments
import com.drdisagree.teledrive.core.telegram.TelegramException
import com.drdisagree.teledrive.domain.model.DriveChannel
import com.drdisagree.teledrive.domain.model.DriveComment
import com.drdisagree.teledrive.domain.repository.ChannelRepository
import com.drdisagree.teledrive.domain.repository.FileRepository
import kotlinx.coroutines.flow.first

/** Comments on the files of the open drive. */
class FileTalk(
    private val comments: DriveComments,
    private val files: FileRepository,
    private val channels: ChannelRepository
) {

    /** Null when nobody else is in the drive, so there is nobody to talk to. */
    suspend fun drive(): DriveChannel? = channels.observeChannels().first().firstOrNull { it.isActive && it.isShared }

    suspend fun isOn(): AppResult<Boolean> = asking { comments.isOn(it.chatId) }

    suspend fun turnOn(): AppResult<Unit> = asking { drive ->
        if (!drive.isOwn) throw TelegramException(NOT_ALLOWED, "Only the owner can turn comments on")
        comments.turnOn(drive.chatId, drive.displayName)
    }

    suspend fun of(fileId: String): AppResult<List<DriveComment>> = asking { comments.of(it.chatId, fileId) }

    suspend fun add(fileId: String, text: String): AppResult<DriveComment> {
        val file = files.getFile(fileId) ?: return AppResult.Failure(AppError.NotFound)
        return asking { comments.add(it.chatId, fileId, file.name, text) }
    }

    suspend fun remove(commentId: Long): AppResult<Unit> = asking { comments.remove(it.chatId, commentId) }

    private suspend fun <T> asking(block: suspend (DriveChannel) -> T): AppResult<T> {
        val drive = drive() ?: return AppResult.Failure(AppError.NotFound)
        return try {
            AppResult.Success(block(drive))
        } catch (e: TelegramException) {
            AppResult.Failure(
                if (e.isRateLimit) AppError.RateLimited(e.retryAfterSeconds ?: 0) else AppError.TelegramError(e.code, e.message)
            )
        }
    }

    private companion object {
        const val NOT_ALLOWED = 403
    }
}
