package com.drdisagree.teledrive.core.documents

import com.drdisagree.teledrive.core.common.AppError
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.files.AppStoragePaths
import com.drdisagree.teledrive.core.files.FileFetcher
import com.drdisagree.teledrive.core.files.FileNameUtils
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.domain.repository.TransferRepository
import io.github.yuroyami.archivekodec.ArchiveAuthenticationException
import io.github.yuroyami.archivekodec.ArchiveException
import io.github.yuroyami.archivekodec.ArchiveKodec
import io.github.yuroyami.archivekodec.ArchivePasswordException
import io.github.yuroyami.archivekodec.ArchiveSizeException
import io.github.yuroyami.archivekodec.archive.ArchiveEntry
import io.github.yuroyami.archivekodec.archive.ArchiveOpenOptions
import io.github.yuroyami.archivekodec.archive.ArchiveReader
import io.github.yuroyami.archivekodec.io.FileRandomAccessSource
import io.github.yuroyami.archivekodec.crypto.ArchivePasswordProvider
import io.github.yuroyami.archivekodec.io.extract
import io.github.yuroyami.archivekodec.security.ArchiveLimits
import io.github.yuroyami.archivekodec.security.DecompressionBombException
import io.github.yuroyami.archivekodec.security.PathGuard
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.withContext
import kotlinx.io.asSink

/** Opens ZIP, 7Z, RAR and TAR archives and puts what is in them into the drive. */
class ArchiveUnpacker(
    private val fetcher: FileFetcher,
    private val files: FileRepository,
    private val transfers: TransferRepository,
    private val paths: AppStoragePaths,
    /** More than this never comes out of one archive, whatever it claims to hold. */
    private val maxBytes: Long = MAX_BYTES
) {

    data class Item(val name: String, val sizeBytes: Long, val encrypted: Boolean)

    /** [skipped] counts entries whose names point outside the archive, or that are only links. */
    data class Listing(val items: List<Item>, val skipped: Int)

    data class Unpacked(val folder: String, val files: Int, val failed: Int)

    enum class Problem { WRONG_PASSWORD, TOO_BIG, UNREADABLE, NO_SPACE, NOT_FETCHED }

    class Failure(val problem: Problem, cause: Throwable? = null) : Exception(problem.name, cause)

    suspend fun list(file: DriveFile, password: String? = null): Listing = opened(file, password) { reader ->
        val all = reader.entries().filterNot { it.isDirectory }
        val usable = all.filter { it.isUsable }
        Listing(usable.map { Item(it.name, it.size, it.isEncrypted) }, all.size - usable.size)
    }

    /** Everything goes into a new folder named after the archive, next to it. */
    suspend fun unpack(
        file: DriveFile,
        names: Set<String>,
        password: String?,
        onProgress: (Float) -> Unit
    ): AppResult<Unpacked> {
        val staging = File(paths.filesDir, "$STAGING/unpack-${UUID.randomUUID()}").apply { mkdirs() }
        try {
            val got = opened(file, password) { reader -> extract(reader, names, staging, onProgress) }
            val folder = when (val made = files.createFolder(file.folderId, freeName(file))) {
                is AppResult.Success -> made.value
                is AppResult.Failure -> return made
            }
            var failed = 0
            var failure: AppError? = null
            got.forEach { (name, source) ->
                val place = files.resolveImportFolder(name.substringBeforeLast('/', ""), folder.id)
                val target = File(staging.parentFile, FileNameUtils.uniqueName(source.name) { File(staging.parentFile, it).exists() })
                if (!source.renameTo(target)) {
                    failed++
                    return@forEach
                }
                when (val saved = files.importLocalFile(target.absolutePath, place, source.name)) {
                    is AppResult.Success -> transfers.enqueueUpload(saved.value.id, priority = 1)
                    is AppResult.Failure -> {
                        target.delete()
                        failed++
                        failure = saved.error
                    }
                }
            }
            failure?.takeIf { failed == got.size }?.let { return AppResult.Failure(it) }
            return AppResult.Success(Unpacked(folder.name, got.size - failed, failed))
        } finally {
            withContext(NonCancellable + Dispatchers.IO) { staging.deleteRecursively() }
        }
    }

    private suspend fun freeName(file: DriveFile): String {
        val wanted = FileNameUtils.baseNameOf(file.name).removeSuffix(".tar").ifBlank { file.name }
        val taken = files.folderNamesIn(file.folderId)
        return FileNameUtils.uniqueName(wanted) { name -> taken.any { it.equals(name, ignoreCase = true) } }
    }

    private suspend fun extract(
        reader: ArchiveReader,
        names: Set<String>,
        staging: File,
        onProgress: (Float) -> Unit
    ): List<Pair<String, File>> {
        val wanted = reader.entries().filter { !it.isDirectory && it.isUsable && it.name in names }
        // What an archive says about its sizes may be a lie, so the limits below count as well.
        if (wanted.sumOf { it.size.coerceAtLeast(0) } > maxBytes) throw Failure(Problem.TOO_BIG)
        if (wanted.sumOf { it.size.coerceAtLeast(0) } + SPARE_BYTES > staging.usableSpace) throw Failure(Problem.NO_SPACE)
        val limits = ArchiveLimits {
            maxUncompressedBytes = minOf(maxBytes, staging.usableSpace - SPARE_BYTES).coerceAtLeast(1)
            maxEntries = MAX_ENTRIES
            rejectUnsafeNames = false
        }
        val result = mutableListOf<Pair<String, File>>()
        reader.extract(
            wanted,
            limits,
            progress = { done, total -> if (total > 0) onProgress(done.toFloat() / total) }
        ) { entry ->
            val path = PathGuard.sanitize(entry.name).replace('\\', '/').split('/').joinToString("/") { FileNameUtils.sanitize(it) }
            // One folder each, because names that differ only by case would land on each other here.
            val target = File(File(staging, result.size.toString()).apply { mkdirs() }, path.substringAfterLast('/'))
            result += path to target
            target.outputStream().asSink()
        }
        return result
    }

    private suspend fun <T> opened(file: DriveFile, password: String?, use: suspend (ArchiveReader) -> T): T =
        fetcher.withFile(file, MAX_BYTES) { local ->
            withContext(Dispatchers.IO) {
                try {
                    val source = FileRandomAccessSource(local.absolutePath)
                    try {
                        val reader = ArchiveKodec.open(source, format = null, ArchiveOpenOptions {
                            this.password = ArchivePasswordProvider { password?.toCharArray() }
                            // Bad names are left out one by one here, instead of the whole archive.
                            limits = limits.copy { rejectUnsafeNames = false }
                        })
                        try {
                            use(reader)
                        } finally {
                            reader.close()
                        }
                    } finally {
                        source.close()
                    }
                } catch (e: ArchivePasswordException) {
                    throw Failure(Problem.WRONG_PASSWORD, e)
                } catch (e: ArchiveAuthenticationException) {
                    throw Failure(Problem.WRONG_PASSWORD, e)
                } catch (e: ArchiveSizeException) {
                    throw Failure(Problem.TOO_BIG, e)
                } catch (e: DecompressionBombException) {
                    throw Failure(Problem.TOO_BIG, e)
                } catch (e: ArchiveException) {
                    throw Failure(Problem.UNREADABLE, e)
                }
            }
        } ?: throw Failure(Problem.NOT_FETCHED)

    private val ArchiveEntry.isUsable: Boolean
        get() = PathGuard.isSafe(name) && !isSymbolicLink && !isHardLink && name.substringAfterLast('/').isNotBlank()

    private companion object {
        const val STAGING = "imports"
        const val MAX_BYTES = 4L * 1024 * 1024 * 1024
        const val MAX_ENTRIES = 20_000
        const val SPARE_BYTES = 200L * 1024 * 1024
    }
}
