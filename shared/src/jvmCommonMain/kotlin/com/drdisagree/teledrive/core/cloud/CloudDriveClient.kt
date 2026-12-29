package com.drdisagree.teledrive.core.cloud

import com.drdisagree.teledrive.domain.model.CloudLink
import com.drdisagree.teledrive.domain.model.CloudEntry
import com.drdisagree.teledrive.domain.model.CloudPage
import com.drdisagree.teledrive.domain.model.CloudQuota
import java.io.InputStream

/** Every call fails with a [CloudException]. A null folder id means the top of the drive. */
interface CloudDriveClient {

    suspend fun accountName(): String

    suspend fun quota(): CloudQuota

    suspend fun list(folderId: String?, page: String? = null): CloudPage

    suspend fun open(id: String, exportMimeType: String? = null, offset: Long = 0): InputStream

    suspend fun findChild(folderId: String?, name: String): CloudEntry?

    suspend fun createFolder(parentId: String?, name: String): CloudEntry

    /** Lets anyone with the returned address read the file, without an account. */
    suspend fun share(id: String): CloudLink

    suspend fun unshare(id: String, permissionId: String)

    /** Replaces the contents of [replaceId] when given, and returns the id of the stored file. */
    suspend fun upload(
        source: UploadSource,
        name: String,
        mimeType: String,
        parentId: String?,
        replaceId: String? = null,
        onProgress: (Long) -> Unit = {}
    ): String
}
