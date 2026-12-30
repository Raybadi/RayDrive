package com.drdisagree.teledrive.data.repository

import com.drdisagree.teledrive.core.common.AppError
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.data.local.dao.StorageChannelDao

/** Whether the open drive may be changed by this account. */
class DriveAccess(private val activeChannel: ActiveChannel, private val drives: StorageChannelDao) {

    suspend fun canWrite(): Boolean = activeChannel.id()?.let { drives.byId(it) }?.role?.canWrite != false

    suspend inline fun <T> writing(block: () -> AppResult<T>): AppResult<T> =
        if (canWrite()) block() else AppResult.Failure(AppError.ReadOnlyDrive)
}
