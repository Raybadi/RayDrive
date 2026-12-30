package com.drdisagree.teledrive.core.cloud

import com.drdisagree.teledrive.core.cloud.CloudException.Reason
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.core.files.DownloadWriter
import com.drdisagree.teledrive.core.files.MimeTypes
import com.drdisagree.teledrive.core.media.MediaSourceFactory
import com.drdisagree.teledrive.core.network.NetworkMonitor
import com.drdisagree.teledrive.core.network.NetworkStatus
import com.drdisagree.teledrive.core.power.PowerMonitor
import com.drdisagree.teledrive.core.telegram.TelegramSession
import com.drdisagree.teledrive.core.transfer.BackupGate
import com.drdisagree.teledrive.core.transfer.minuteOfDay
import com.drdisagree.teledrive.data.local.dao.CloudDao
import com.drdisagree.teledrive.data.local.dao.FileDao
import com.drdisagree.teledrive.data.local.entity.CloudJobEntity
import com.drdisagree.teledrive.data.local.entity.CloudMirrorEntity
import com.drdisagree.teledrive.data.local.entity.FileEntity
import com.drdisagree.teledrive.data.local.entity.ShareLinkEntity
import com.drdisagree.teledrive.data.mapper.toDomain
import com.drdisagree.teledrive.data.repository.ActiveChannel
import com.drdisagree.teledrive.data.repository.FolderPathResolver
import com.drdisagree.teledrive.domain.model.CloudJobKind
import com.drdisagree.teledrive.domain.model.CloudProgress
import com.drdisagree.teledrive.domain.model.CloudProvider
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import com.drdisagree.teledrive.domain.repository.TransferRepository
import java.io.ByteArrayOutputStream
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.job
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.withContext

/** One file at a time: what the user asked for first, then the second copies. */
class CloudSyncEngine(
    private val clients: CloudClients,
    private val store: CloudCredentialStore,
    private val cloudDao: CloudDao,
    private val folders: CloudFolders,
    private val downloadWriter: DownloadWriter,
    private val fileRepository: FileRepository,
    private val transferRepository: TransferRepository,
    private val folderPathResolver: FolderPathResolver,
    private val mediaSourceFactory: MediaSourceFactory,
    private val telegramSession: TelegramSession,
    private val settingsRepository: SettingsRepository,
    private val networkMonitor: NetworkMonitor,
    private val powerMonitor: PowerMonitor,
    private val activeChannel: ActiveChannel,
    private val fileDao: FileDao
) {

    private val running = Mutex()

    /** Only touched by the one running pass. */
    private var sourceSide = false

    private val _progress = MutableStateFlow<CloudProgress?>(null)
    val progress: StateFlow<CloudProgress?> = _progress.asStateFlow()

    private val _problems = MutableStateFlow<Map<CloudProvider, Reason>>(emptyMap())
    val problems: StateFlow<Map<CloudProvider, Reason>> = _problems.asStateFlow()

    suspend fun hasWork(): Boolean =
        cloudDao.waitingJobs() > 0 || mirrorTargets().any { nextToMirror(it, emptyList()) != null }

    suspend fun run(): CloudSyncResult {
        if (!running.tryLock()) return CloudSyncResult.DONE
        var settled = false
        return try {
            withContext(Dispatchers.IO) { folders.incoming.listFiles()?.forEach { it.delete() } }
            _problems.value = emptyMap()
            settled = drainJobs()
            if (settled) mirrorAll() else CloudSyncResult.RETRY
        } finally {
            if (!settled) withContext(NonCancellable) { abandonShares() }
            _progress.value = null
            running.unlock()
        }
    }

    suspend fun reachable(): Boolean = !blocked()

    private suspend fun drainJobs(): Boolean {
        while (true) {
            val job = cloudDao.nextJob() ?: return true
            if (blocked()) return false
            try {
                when (job.kind) {
                    CloudJobKind.IMPORT -> import(job)
                    CloudJobKind.DOWNLOAD -> download(job)
                    CloudJobKind.UPLOAD -> upload(job)
                    CloudJobKind.TRANSFER -> transfer(job)
                    CloudJobKind.SHARE -> share(job)
                    CloudJobKind.MIRROR -> Unit
                }
                cloudDao.deleteJobs(listOf(job.id))
            } catch (e: CancellationException) {
                throw e
            } catch (e: CloudException) {
                if (job.kind == CloudJobKind.SHARE) {
                    endShare(job, e)
                    continue
                }
                val side = failedSide(job)
                if (e.transient) {
                    report(side, e)
                    return false
                }
                fail(job, e, side)
            } catch (e: Exception) {
                if (job.kind == CloudJobKind.SHARE) {
                    endShare(job, CloudException(Reason.OTHER, e.message, e))
                    continue
                }
                fail(job, CloudException(Reason.OTHER, e.message, e))
            }
        }
    }

    private suspend fun fail(
        job: CloudJobEntity,
        e: CloudException,
        side: CloudProvider = job.provider
    ) {
        report(side, e)
        cloudDao.failJob(job.id, e.message)
    }

    private fun report(provider: CloudProvider, e: CloudException) {
        SafeLog.w(TAG, "Cloud work failed: ${e.reason}", e)
        _problems.update { it + (provider to e.reason) }
    }

    private val shares = ConcurrentHashMap<String, CompletableDeferred<String>>()

    /** The caller waits on the result; a request nobody waits for any more never makes a link public. */
    internal fun expectShare(jobId: String): CompletableDeferred<String> =
        CompletableDeferred<String>().also { shares[jobId] = it }

    private suspend fun share(job: CloudJobEntity) {
        val waiting = shares[job.id]?.takeIf { it.isActive } ?: return
        val file = fileDao.byId(job.remoteId) ?: throw CloudException(Reason.NOT_FOUND, "The file is gone")
        val client = clients[job.provider]
        val remoteId = mirror(job.provider, file, HashMap())
        if (!waiting.isActive) return
        val link = client.share(remoteId)
        cloudDao.upsertLink(
            ShareLinkEntity(file.id, job.provider, remoteId, link.permissionId, link.url, System.currentTimeMillis())
        )
        shares.remove(job.id)
        waiting.complete(link.url)
    }

    private suspend fun endShare(job: CloudJobEntity, e: CloudException) {
        shares.remove(job.id)?.completeExceptionally(e)
        cloudDao.deleteJobs(listOf(job.id))
    }

    /** Whatever stopped the pass, nobody should keep waiting for a link. */
    private suspend fun abandonShares() {
        val left = shares.keys.toList()
        if (left.isEmpty()) return
        cloudDao.deleteJobs(left)
        left.forEach { shares.remove(it)?.completeExceptionally(CloudException(Reason.NETWORK, "Not connected")) }
    }

    private suspend fun import(job: CloudJobEntity) {
        val staged = fetch(job)
        val target = File(folders.imports, "cloud-${UUID.randomUUID()}")
        if (!staged.renameTo(target)) throw CloudException(Reason.OTHER, "The file could not be stored")
        val folderId = fileRepository.resolveImportFolder(job.relativeFolder, job.targetFolderId)
        when (val added = fileRepository.importLocalFile(target.absolutePath, folderId, job.name)) {
            is AppResult.Success -> transferRepository.enqueueUpload(added.value.id)
            is AppResult.Failure -> {
                target.delete()
                throw CloudException(Reason.OTHER, "The file could not be added")
            }
        }
    }

    private suspend fun download(job: CloudJobEntity) {
        val staged = fetch(job)
        try {
            val mimeType = job.mimeType.ifBlank { MimeTypes.fromFileName(job.name) }
            withContext(Dispatchers.IO) {
                downloadWriter.write(job.name, mimeType, job.relativeFolder.ifBlank { null }) { output ->
                    staged.inputStream().use { it.copyTo(output) }
                }
            } ?: throw CloudException(Reason.OTHER, "The download could not be saved")
        } finally {
            staged.delete()
        }
    }

    private suspend fun upload(job: CloudJobEntity) {
        val source = job.localPath?.let(::File)?.takeIf { it.isFile }
            ?: throw CloudException(Reason.NOT_FOUND, "The file is no longer on this device")
        val client = clients[job.provider]
        val parent = remoteFolder(client, job.remoteId.ifBlank { null }, job.relativeFolder)
        FileUploadSource(source).use { bytes ->
            client.upload(bytes, job.name, MimeTypes.fromFileName(job.name), parent) {
                show(job.provider, job.kind, job.name, it, bytes.length)
            }
        }
        if (folders.owns(source.absolutePath)) source.delete()
    }

    private suspend fun transfer(job: CloudJobEntity) {
        val target = job.targetProvider ?: throw CloudException(Reason.OTHER, "No target drive")
        val from = clients[job.provider]
        val to = clients[target]
        show(job.provider, job.kind, job.name, 0, job.sizeBytes.coerceAtLeast(0))
        sourceSide = true
        val source = if (job.sizeBytes >= 0) {
            StreamUploadSource(job.sizeBytes) { from.open(job.remoteId, job.exportMimeType, it) }
        } else {
            /* Exported documents have no known size, and the service keeps them small. */
            MemoryUploadSource(readExport(from.open(job.remoteId, job.exportMimeType)))
        }
        sourceSide = false
        source.use {
            try {
                val parent = remoteFolder(to, job.targetFolderId, job.relativeFolder)
                to.upload(source, job.name, job.mimeType, parent) { done ->
                    show(job.provider, job.kind, job.name, done, source.length)
                }
            } catch (e: CloudException) {
                sourceSide = (source as? StreamUploadSource)?.failure === e
                throw e
            }
        }
    }

    private suspend fun readExport(input: InputStream): ByteArray = withContext(Dispatchers.IO) {
        input.use { stream ->
            val output = ByteArrayOutputStream()
            copy(stream, output) {
                if (it > MAX_EXPORT) throw CloudException(Reason.OTHER, "The document is too large")
            }
            output.toByteArray()
        }
    }

    /** A full or signed-out target must not be blamed on the drive the file came from. */
    private fun failedSide(job: CloudJobEntity): CloudProvider =
        job.targetProvider?.takeIf { job.kind == CloudJobKind.TRANSFER && !sourceSide }
            ?: job.provider

    private suspend fun fetch(job: CloudJobEntity): File {
        val target = File(folders.incoming, UUID.randomUUID().toString())
        val expected = job.sizeBytes.takeIf { it >= 0 }
        if (expected != null && folders.incoming.usableSpace in 1 until expected + SPACE_MARGIN) {
            throw CloudException(Reason.OTHER, "Not enough free space on this device")
        }
        show(job.provider, job.kind, job.name, 0, expected ?: 0)
        val input = clients[job.provider].open(job.remoteId, job.exportMimeType)
        try {
            val written = withContext(Dispatchers.IO) {
                input.use { source ->
                    target.outputStream().use { output ->
                        copy(source, output) { show(job.provider, job.kind, job.name, it, expected ?: 0) }
                    }
                }
            }
            /* A dropped connection can look like the end of the file. */
            if (expected != null && written != expected) {
                throw CloudException(Reason.NETWORK, "The download ended early")
            }
        } catch (e: Throwable) {
            target.delete()
            throw e
        }
        return target
    }

    private suspend fun copy(
        source: InputStream,
        output: OutputStream,
        onProgress: (Long) -> Unit
    ): Long {
        val job = currentCoroutineContext().job
        val buffer = ByteArray(COPY_BUFFER)
        var total = 0L
        while (true) {
            job.ensureActive()
            val read = try {
                source.read(buffer)
            } catch (e: IOException) {
                throw CloudException(Reason.NETWORK, e.message, e)
            }
            if (read < 0) return total
            output.write(buffer, 0, read)
            total += read
            onProgress(total)
        }
    }

    private suspend fun mirrorTargets(): List<CloudProvider> {
        val chosen = settingsRepository.preferences.first().cloudMirrorProviders
        return CloudProvider.entries.filter { provider ->
            provider.name in chosen && store.get(provider)?.expired == false
        }
    }

    private suspend fun nextToMirror(provider: CloudProvider, skip: List<String>): FileEntity? =
        activeChannel.id()?.let { cloudDao.nextUnmirrored(provider, it, skip) }

    private suspend fun mirrorAll(): CloudSyncResult {
        for (provider in mirrorTargets()) {
            val skipped = mutableListOf<String>()
            val remoteFolders = HashMap<String, String?>()
            while (skipped.size < MAX_SKIPPED) {
                val file = nextToMirror(provider, skipped) ?: break
                if (blocked()) return CloudSyncResult.RETRY
                if (held()) return CloudSyncResult.HELD
                if (cloudDao.waitingJobs() > 0) {
                    if (!drainJobs()) return CloudSyncResult.RETRY
                }
                if (provider !in mirrorTargets()) break
                try {
                    mirror(provider, file, remoteFolders)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: CloudException) {
                    report(provider, e)
                    if (e.transient) return CloudSyncResult.RETRY
                    if (e.reason == Reason.SIGN_IN || e.reason == Reason.STORAGE_FULL ||
                        e.reason == Reason.API_DISABLED
                    ) {
                        break
                    }
                    remoteFolders.clear()
                    skipped += file.id
                } catch (e: Exception) {
                    SafeLog.w(TAG, "A second copy could not be made", e)
                    skipped += file.id
                }
            }
        }
        return CloudSyncResult.DONE
    }

    private suspend fun mirror(
        provider: CloudProvider,
        file: FileEntity,
        remoteFolders: MutableMap<String, String?>
    ): String {
        show(provider, CloudJobKind.MIRROR, file.name, 0, file.sizeBytes)
        val client = clients[provider]
        val path = folderPathResolver.pathOf(file.folderId)
        val parent = remoteFolders.getOrPut(path) {
            remoteFolder(client, null, if (path.isBlank()) ROOT_FOLDER else "$ROOT_FOLDER/$path")
        }
        val previous = cloudDao.mirrorOf(file.id, provider)
        val existing = if (previous == null) client.findChild(parent, file.name) else null

        val remoteId = if (existing != null && !existing.isFolder && existing.sizeBytes == file.sizeBytes) {
            existing.id
        } else {
            withContents(file) { source ->
                val send: suspend (String?) -> String = { replaceId ->
                    FileUploadSource(source).use { bytes ->
                        client.upload(bytes, file.name, file.mimeType, parent, replaceId) {
                            show(provider, CloudJobKind.MIRROR, file.name, it, file.sizeBytes)
                        }
                    }
                }
                try {
                    send(previous?.remoteId)
                } catch (e: CloudException) {
                    /* The user deleted the earlier copy over there. */
                    if (previous == null || e.reason != Reason.NOT_FOUND) throw e
                    send(null)
                }
            }
        }
        cloudDao.upsertMirror(
            CloudMirrorEntity(
                fileId = file.id,
                provider = provider,
                remoteId = remoteId,
                contentHash = file.contentHash,
                sizeBytes = file.sizeBytes,
                mirroredAt = System.currentTimeMillis()
            )
        )
        return remoteId
    }

    private suspend fun withContents(file: FileEntity, use: suspend (File) -> String): String {
        file.localPath?.let(::File)
            ?.takeIf { it.isFile && it.length() == file.sizeBytes }
            ?.let { return use(it) }

        if (!telegramSession.ensureReady()) {
            throw CloudException(Reason.NETWORK, "Telegram is not connected")
        }
        if (folders.incoming.usableSpace in 1 until file.sizeBytes + SPACE_MARGIN) {
            throw CloudException(Reason.OTHER, "Not enough free space on this device")
        }
        val source = mediaSourceFactory.sourceFor(file.toDomain())
            ?: throw CloudException(Reason.OTHER, "The file has no readable copy")
        val target = File(folders.incoming, UUID.randomUUID().toString())
        try {
            withContext(Dispatchers.IO) {
                source.use {
                    target.outputStream().use { output ->
                        var position = 0L
                        while (position < file.sizeBytes) {
                            currentCoroutineContext().ensureActive()
                            val count = minOf(TELEGRAM_CHUNK.toLong(), file.sizeBytes - position).toInt()
                            val chunk = source.read(position, count)
                            if (chunk.isEmpty()) {
                                throw CloudException(Reason.OTHER, "The stored file ended early")
                            }
                            output.write(chunk)
                            position += chunk.size
                        }
                    }
                }
            }
            return use(target)
        } finally {
            target.delete()
        }
    }

    private suspend fun remoteFolder(
        client: CloudDriveClient,
        startId: String?,
        path: String
    ): String? {
        var parent = startId
        for (segment in path.split('/').filter { it.isNotBlank() }) {
            val existing = client.findChild(parent, segment)?.takeIf { it.isFolder }
            parent = (existing ?: client.createFolder(parent, segment)).id
        }
        return parent
    }

    private suspend fun blocked(): Boolean {
        val status = networkMonitor.currentStatus()
        return status == NetworkStatus.UNAVAILABLE || (status == NetworkStatus.METERED &&
                !settingsRepository.preferences.first().allowMeteredTransfers)
    }

    private suspend fun held(): Boolean = BackupGate.hold(
        settingsRepository.preferences.first(),
        networkMonitor.currentStatus(),
        powerMonitor.isCharging(),
        minuteOfDay()
    ) != null

    private fun show(provider: CloudProvider, kind: CloudJobKind, name: String, done: Long, total: Long) {
        _progress.value = CloudProgress(provider, kind, name, done, total)
    }

    private companion object {
        const val TAG = "CloudSync"
        const val ROOT_FOLDER = "RayDrive"
        const val MAX_EXPORT = 32L * 1024 * 1024
        const val COPY_BUFFER = 128 * 1024
        const val TELEGRAM_CHUNK = 512 * 1024
        const val SPACE_MARGIN = 64L * 1024 * 1024
        const val MAX_SKIPPED = 20
    }
}
