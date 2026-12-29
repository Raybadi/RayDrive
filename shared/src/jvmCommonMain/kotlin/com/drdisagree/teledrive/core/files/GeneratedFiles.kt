package com.drdisagree.teledrive.core.files

import com.drdisagree.teledrive.core.common.AppError
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.domain.repository.FileVersionRepository
import com.drdisagree.teledrive.domain.repository.TransferRepository
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Puts something the app made into the drive and sends it on its way. */
class GeneratedFiles(
    private val paths: AppStoragePaths,
    private val files: FileRepository,
    private val versions: FileVersionRepository,
    private val transfers: TransferRepository
) {

    /** The staged copy goes away by itself once it is uploaded. */
    suspend fun save(name: String, folderId: String?, write: suspend (File) -> Unit): AppResult<DriveFile> {
        val clean = FileNameUtils.sanitize(name)
        val target = staged(clean, write)
        val saved = files.importLocalFile(target.absolutePath, folderId, clean)
        when (saved) {
            is AppResult.Success -> transfers.enqueueUpload(saved.value.id, priority = 1)
            is AppResult.Failure -> target.delete()
        }
        return saved
    }

    /** Gives a file new content; what it held before stays in its history. */
    suspend fun replace(file: DriveFile, write: suspend (File) -> Unit): AppResult<Unit> {
        if (!versions.canReplace(file.id)) return AppResult.Failure(AppError.UnsupportedOperation())
        val target = staged(file.name, write)
        val replaced = versions.replaceContent(file.id, target.absolutePath)
        when (replaced) {
            is AppResult.Success -> transfers.enqueueUpload(file.id, priority = 1)
            is AppResult.Failure -> target.delete()
        }
        return replaced
    }

    private suspend fun staged(name: String, write: suspend (File) -> Unit): File {
        val staging = File(paths.filesDir, STAGING).apply { mkdirs() }
        val target = File(staging, FileNameUtils.uniqueName(name) { File(staging, it).exists() })
        try {
            withContext(Dispatchers.IO) { write(target) }
        } catch (e: Exception) {
            target.delete()
            throw e
        }
        return target
    }

    private companion object {
        /** The importers treat this folder as their own too. */
        const val STAGING = "imports"
    }
}
