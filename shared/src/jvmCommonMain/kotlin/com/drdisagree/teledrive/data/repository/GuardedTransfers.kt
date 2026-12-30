package com.drdisagree.teledrive.data.repository

import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.domain.model.PendingUploads
import com.drdisagree.teledrive.domain.repository.TransferRepository

class GuardedTransfers(
    private val inner: TransferRepository,
    private val access: DriveAccess
) : TransferRepository by inner {

    override suspend fun enqueueUpload(fileId: String, priority: Int): AppResult<String> =
        access.writing { inner.enqueueUpload(fileId, priority) }

    override suspend fun enqueuePendingUploads(): AppResult<PendingUploads> =
        access.writing { inner.enqueuePendingUploads() }
}
