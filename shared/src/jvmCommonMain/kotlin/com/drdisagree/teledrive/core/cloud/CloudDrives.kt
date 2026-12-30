package com.drdisagree.teledrive.core.cloud

import kotlinx.coroutines.NonCancellable
import com.drdisagree.teledrive.domain.model.SharedLink
import com.drdisagree.teledrive.core.cloud.CloudException.Reason
import com.drdisagree.teledrive.core.files.FileImporter
import com.drdisagree.teledrive.data.local.dao.CloudDao
import com.drdisagree.teledrive.data.local.entity.CloudJobEntity
import com.drdisagree.teledrive.data.repository.ActiveChannel
import com.drdisagree.teledrive.domain.model.CloudAccount
import com.drdisagree.teledrive.domain.model.CloudEntry
import com.drdisagree.teledrive.domain.model.CloudJobCounts
import com.drdisagree.teledrive.domain.model.CloudJobKind
import com.drdisagree.teledrive.domain.model.CloudMirrorCounts
import com.drdisagree.teledrive.domain.model.CloudProvider
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import java.io.File
import java.util.UUID
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.withContext

/** The accounts and the queue; [CloudSyncEngine] does the copying. */
class CloudDrives(
    private val store: CloudCredentialStore,
    private val authenticator: CloudAuthenticator,
    private val clients: CloudClients,
    private val cloudDao: CloudDao,
    private val folders: CloudFolders,
    private val fileImporter: FileImporter,
    private val settingsRepository: SettingsRepository,
    private val activeChannel: ActiveChannel,
    private val scheduler: CloudWorkScheduler,
    private val engine: Lazy<CloudSyncEngine>
) {

    fun observeAccount(provider: CloudProvider): Flow<CloudAccount?> = store.observe(provider)
        .map { it?.let { saved -> CloudAccount(provider, saved.accountName, saved.expired) } }
        .distinctUntilChanged()

    fun observeJobCounts(provider: CloudProvider): Flow<CloudJobCounts> =
        cloudDao.observeJobCounts(provider)

    @OptIn(ExperimentalCoroutinesApi::class)
    fun observeMirrorCounts(provider: CloudProvider): Flow<CloudMirrorCounts> =
        activeChannel.observe().flatMapLatest { cloudDao.observeMirrorCounts(provider, it) }

    suspend fun savedClient(provider: CloudProvider): CloudCredentials? = store.get(provider)

    suspend fun connect(
        provider: CloudProvider,
        clientId: String,
        clientSecret: String?,
        openUrl: (String) -> Unit
    ) {
        authenticator.signIn(
            provider,
            clientId.trim(),
            clientSecret?.trim()?.takeIf { it.isNotEmpty() },
            openUrl
        )
        try {
            val name = clients[provider].accountName()
            store.update(provider) { it.copy(accountName = name) }
        } catch (e: CloudException) {
            if (!e.transient) {
                forget(provider)
                throw e
            }
        }
        scheduler.kick()
    }

    /** Files already copied stay where they are, on both sides. */
    suspend fun disconnect(provider: CloudProvider) {
        settingsRepository.update {
            it.copy(cloudMirrorProviders = it.cloudMirrorProviders - provider.name)
        }
        forget(provider)
        discard(cloudDao.jobsOf(provider))
        cloudDao.clearMirror(provider)
        cloudDao.clearLinks(provider)
    }

    suspend fun setMirroring(provider: CloudProvider, enabled: Boolean) {
        settingsRepository.update {
            it.copy(
                cloudMirrorProviders = if (enabled) {
                    it.cloudMirrorProviders + provider.name
                } else {
                    it.cloudMirrorProviders - provider.name
                }
            )
        }
        if (enabled) scheduler.kick()
    }

    suspend fun import(
        provider: CloudProvider,
        entries: List<CloudEntry>,
        targetFolderId: String?
    ): Int = enqueue(CloudJobKind.IMPORT, provider, entries, targetFolderId)

    suspend fun download(provider: CloudProvider, entries: List<CloudEntry>): Int =
        enqueue(CloudJobKind.DOWNLOAD, provider, entries, null)

    /** The bytes go from one service to the other without being saved on this device. */
    suspend fun transfer(
        provider: CloudProvider,
        entries: List<CloudEntry>,
        target: CloudProvider,
        targetFolderId: String?
    ): Int = enqueue(CloudJobKind.TRANSFER, provider, entries, targetFolderId, target)

    suspend fun upload(provider: CloudProvider, references: List<String>, folderId: String?): Int {
        val jobs = withContext(Dispatchers.IO) {
            references.flatMap(fileImporter::expand).mapNotNull { source ->
                val picked = fileImporter.import(source.reference) ?: return@mapNotNull null
                val path = if (fileImporter.isStaged(picked.path)) {
                    val kept = File(folders.outgoing, UUID.randomUUID().toString())
                    if (!File(picked.path).renameTo(kept)) return@mapNotNull null
                    kept.absolutePath
                } else {
                    picked.path
                }
                CloudJobEntity(
                    id = UUID.randomUUID().toString(),
                    kind = CloudJobKind.UPLOAD,
                    provider = provider,
                    remoteId = folderId.orEmpty(),
                    name = picked.name,
                    mimeType = "",
                    exportMimeType = null,
                    sizeBytes = picked.sizeBytes,
                    relativeFolder = source.relativeFolder,
                    targetFolderId = null,
                    targetProvider = null,
                    localPath = path,
                    failed = false,
                    error = null,
                    createdAt = System.currentTimeMillis()
                )
            }
        }
        return submit(jobs)
    }

    fun observeLinks(fileId: String): Flow<List<SharedLink>> = cloudDao.observeLinks(fileId)
        .map { rows -> rows.map { SharedLink(it.provider, it.url, it.createdAt) } }

    /** Copies the file to [provider] first when it is not there yet, then makes a public link. */
    suspend fun shareLink(fileId: String, provider: CloudProvider): String {
        cloudDao.linkOf(fileId, provider)?.let { return it.url }
        if (!engine.value.reachable()) throw CloudException(Reason.NETWORK, "Not connected")
        val id = UUID.randomUUID().toString()
        val result = engine.value.expectShare(id)
        val job = CloudJobEntity(
            id = id,
            kind = CloudJobKind.SHARE,
            provider = provider,
            remoteId = fileId,
            name = "",
            mimeType = "",
            exportMimeType = null,
            sizeBytes = UNKNOWN_SIZE,
            relativeFolder = "",
            targetFolderId = null,
            targetProvider = null,
            localPath = null,
            failed = false,
            error = null,
            createdAt = 0
        )
        try {
            submit(listOf(job))
            return result.await()
        } finally {
            result.cancel()
            withContext(NonCancellable) { cloudDao.deleteJobs(listOf(id)) }
        }
    }

    suspend fun unshare(fileId: String, provider: CloudProvider) {
        val link = cloudDao.linkOf(fileId, provider) ?: return
        try {
            clients[provider].unshare(link.remoteId, link.permissionId)
        } catch (e: CloudException) {
            if (e.reason != Reason.NOT_FOUND) throw e
        }
        cloudDao.deleteLink(fileId, provider)
    }

    suspend fun retryFailed(provider: CloudProvider) {
        cloudDao.retryJobs(provider)
        scheduler.kick()
    }

    suspend fun clearFailed(provider: CloudProvider) = discard(cloudDao.failedJobs(provider))

    private suspend fun forget(provider: CloudProvider) {
        store.remove(provider)
        authenticator.forget(provider)
    }

    private suspend fun discard(jobs: List<CloudJobEntity>) {
        jobs.forEach { job ->
            job.localPath?.takeIf(folders::owns)?.let { File(it).delete() }
        }
        jobs.chunked(SQL_BATCH).forEach { batch -> cloudDao.deleteJobs(batch.map { it.id }) }
    }

    private suspend fun enqueue(
        kind: CloudJobKind,
        provider: CloudProvider,
        entries: List<CloudEntry>,
        targetFolderId: String?,
        targetProvider: CloudProvider? = null
    ): Int {
        val jobs = mutableListOf<CloudJobEntity>()
        val client = clients[provider]

        suspend fun visit(entry: CloudEntry, folder: String, depth: Int) {
            if (entry.isFolder) {
                if (depth >= MAX_DEPTH) throw CloudException(Reason.OTHER, "Folders are nested too deeply")
                val inside = join(folder, entry.name)
                var page: String? = null
                do {
                    val listed = client.list(entry.id, page)
                    listed.entries.forEach { visit(it, inside, depth + 1) }
                    page = listed.nextPage
                } while (page != null)
            } else if (entry.downloadable) {
                jobs += CloudJobEntity(
                    id = UUID.randomUUID().toString(),
                    kind = kind,
                    provider = provider,
                    remoteId = entry.id,
                    name = entry.name,
                    mimeType = entry.mimeType,
                    exportMimeType = entry.exportMimeType,
                    sizeBytes = entry.sizeBytes ?: UNKNOWN_SIZE,
                    relativeFolder = folder,
                    targetFolderId = targetFolderId,
                    targetProvider = targetProvider,
                    localPath = null,
                    failed = false,
                    error = null,
                    createdAt = System.currentTimeMillis()
                )
            }
        }
        entries.forEach { visit(it, "", 0) }
        return submit(jobs)
    }

    private suspend fun submit(jobs: List<CloudJobEntity>): Int {
        if (jobs.isEmpty()) return 0
        cloudDao.addJobs(jobs)
        scheduler.kick()
        return jobs.size
    }

    /** A slash inside a name would otherwise read as another folder level. */
    private fun join(folder: String, name: String): String {
        val segment = name.replace('/', '_')
        return if (folder.isEmpty()) segment else "$folder/$segment"
    }

    internal companion object {
        const val UNKNOWN_SIZE = -1L
        private const val MAX_DEPTH = 32
        private const val SQL_BATCH = 500
    }
}
