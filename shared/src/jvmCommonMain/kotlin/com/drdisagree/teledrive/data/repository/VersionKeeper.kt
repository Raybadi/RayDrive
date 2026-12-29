package com.drdisagree.teledrive.data.repository

import com.drdisagree.teledrive.data.local.entity.FileEntity

fun interface VersionKeeper {

    /**
     * Turns the stored copy of [entity] into its latest earlier version. False when there is
     * nothing to keep, and then the caller still owns that message.
     */
    suspend fun keep(entity: FileEntity): Boolean
}
