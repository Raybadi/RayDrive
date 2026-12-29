package com.drdisagree.teledrive.core.cloud

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.async
import com.drdisagree.teledrive.domain.model.CloudLink
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import com.drdisagree.teledrive.core.common.AppResult
import com.drdisagree.teledrive.core.crypto.CredentialCipher
import com.drdisagree.teledrive.core.files.DownloadWriter
import com.drdisagree.teledrive.core.files.FileImporter
import com.drdisagree.teledrive.core.media.MediaSourceFactory
import com.drdisagree.teledrive.core.network.NetworkStatus
import com.drdisagree.teledrive.core.telegram.TelegramSession
import com.drdisagree.teledrive.core.transfer.FakeNetworkMonitor
import com.drdisagree.teledrive.core.transfer.FakePowerMonitor
import com.drdisagree.teledrive.data.local.database.TeleDriveDatabase
import com.drdisagree.teledrive.data.local.entity.FileEntity
import com.drdisagree.teledrive.data.local.entity.FolderEntity
import com.drdisagree.teledrive.data.local.openMigrated
import com.drdisagree.teledrive.data.mapper.toDomain
import com.drdisagree.teledrive.data.repository.ActiveChannel
import com.drdisagree.teledrive.data.repository.FakeSettings
import com.drdisagree.teledrive.data.repository.FakeStoragePaths
import com.drdisagree.teledrive.data.repository.FolderPathResolver
import com.drdisagree.teledrive.domain.model.BackupState
import com.drdisagree.teledrive.domain.model.CloudEntry
import com.drdisagree.teledrive.domain.model.CloudPage
import com.drdisagree.teledrive.domain.model.CloudProvider
import com.drdisagree.teledrive.domain.model.CloudQuota
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.FileCategory
import com.drdisagree.teledrive.domain.model.UserPreferences
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.domain.repository.TelegramAuthRepository
import com.drdisagree.teledrive.domain.repository.TransferRepository
import com.drdisagree.teledrive.testing.unused
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream
import java.nio.file.Files
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import okio.Path.Companion.toOkioPath
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CloudSyncEngineTest {

    private val provider = CloudProvider.GOOGLE_DRIVE

    @Test
    fun `only plain visible files get a second copy and only once`() = harness { h ->
        h.addFile("plain", "a.jpg", folderId = "pics")
        h.addFile("sealed", "b.jpg").also { h.database.fileDao().upsert(it.copy(isEncrypted = true)) }
        h.addFile("hidden", "c.jpg").also { h.database.fileDao().upsert(it.copy(isHidden = true)) }
        h.addFile("inside-hidden", "d.jpg", folderId = "secret")
        h.addFile("local-only", "e.jpg").also { h.database.fileDao().upsert(it.copy(messageId = null)) }

        assertTrue(h.engine.hasWork())
        assertEquals(CloudSyncResult.DONE, h.engine.run())
        assertEquals(listOf("RayDrive/Pics/a.jpg"), h.cloud.files.keys.toList())
        assertFalse(h.engine.hasWork())
        val counts = h.database.cloudDao().observeMirrorCounts(provider, 7).first()
        assertEquals(1 to 1, counts.copied to counts.eligible)
    }

    @Test
    fun `a changed file replaces its earlier copy`() = harness { h ->
        val file = h.addFile("f", "a.txt", content = "satu")
        h.engine.run()
        File(file.localPath!!).writeText("dua dua")
        h.database.fileDao().upsert(file.copy(sizeBytes = 7, contentHash = "changed"))

        h.engine.run()

        assertEquals("dua dua", h.cloud.files.getValue("RayDrive/a.txt").decodeToString())
        assertEquals(listOf(null, "RayDrive/a.txt"), h.cloud.replacements)
    }

    @Test
    fun `a file already over there is adopted instead of sent again`() = harness { h ->
        h.cloud.folders += "RayDrive"
        h.cloud.files["RayDrive/a.txt"] = "satu".encodeToByteArray()
        h.addFile("f", "a.txt", content = "satu")

        h.engine.run()

        assertTrue(h.cloud.replacements.isEmpty())
        assertFalse(h.engine.hasWork())
    }

    @Test
    fun `sharing copies the file first and the link can be taken back`() = harness(mirroring = false) { h ->
        h.addFile("f", "a.txt", content = "satu")

        val link = async { h.drives.shareLink("f", provider) }
        while (h.database.cloudDao().waitingJobs() == 0) delay(5)
        h.engine.run()

        assertEquals("https://link/RayDrive/a.txt", link.await())
        assertEquals("satu", h.cloud.files.getValue("RayDrive/a.txt").decodeToString())
        assertEquals("https://link/RayDrive/a.txt", h.drives.shareLink("f", provider))
        h.drives.unshare("f", provider)
        assertTrue(h.cloud.shared.isEmpty())
        assertTrue(h.drives.observeLinks("f").first().isEmpty())
    }

    @Test
    fun `a request nobody waits for never makes a link`() = harness(mirroring = false) { h ->
        h.addFile("f", "a.txt")
        val link = async { h.drives.shareLink("f", provider) }
        while (h.database.cloudDao().waitingJobs() == 0) delay(5)
        val job = h.database.cloudDao().nextJob()!!
        link.cancelAndJoin()
        h.database.cloudDao().addJobs(listOf(job))

        h.engine.run()

        assertTrue(h.cloud.shared.isEmpty())
        assertEquals(0, h.database.cloudDao().waitingJobs())
    }

    @Test
    fun `a full drive stops the pass and is reported`() = harness { h ->
        h.addFile("1", "a.txt")
        h.addFile("2", "b.txt")
        h.cloud.uploadError = CloudException(CloudException.Reason.STORAGE_FULL)

        assertEquals(CloudSyncResult.DONE, h.engine.run())
        assertEquals(1, h.cloud.uploadAttempts)
        assertEquals(CloudException.Reason.STORAGE_FULL, h.engine.problems.value[provider])
    }

    @Test
    fun `one bad file does not hold back the rest`() = harness { h ->
        h.addFile("1", "bad.txt")
        h.addFile("2", "good.txt")
        h.cloud.rejects = "bad.txt"

        assertEquals(CloudSyncResult.DONE, h.engine.run())
        assertEquals(setOf("RayDrive/good.txt"), h.cloud.files.keys)
    }

    @Test
    fun `second copies wait for wifi but chosen files do not`() = harness(
        UserPreferences(storageChatId = 7, backupWifiOnly = true, cloudMirrorProviders = setOf("GOOGLE_DRIVE")),
        NetworkStatus.METERED
    ) { h ->
        h.addFile("f", "a.txt")
        h.cloud.files["lagu.mp3"] = "musik".encodeToByteArray()
        h.drives.import(provider, listOf(h.cloud.entry("lagu.mp3")), null)

        assertEquals(CloudSyncResult.HELD, h.engine.run())
        assertEquals(listOf("lagu.mp3"), h.imported.map { it.first })
        assertEquals(setOf("lagu.mp3"), h.cloud.files.keys)
    }

    @Test
    fun `importing a folder keeps its structure and queues the upload`() = harness(mirroring = false) { h ->
        h.cloud.folders += listOf("Liburan", "Liburan/Bali")
        h.cloud.files["Liburan/1.jpg"] = byteArrayOf(1)
        h.cloud.files["Liburan/Bali/2.jpg"] = byteArrayOf(2, 2)

        assertEquals(2, h.drives.import(provider, listOf(h.cloud.folderEntry("Liburan")), "target"))
        assertEquals(CloudSyncResult.DONE, h.engine.run())

        assertEquals(setOf("1.jpg" to "target/Liburan", "2.jpg" to "target/Liburan/Bali"), h.imported.toSet())
        assertEquals(2, h.queuedUploads.size)
        assertEquals(0, h.database.cloudDao().waitingJobs())
    }

    @Test
    fun `files move between drives without touching this device`() = harness(mirroring = false) { h ->
        h.cloud.folders += "Kerja"
        h.cloud.files["Kerja/a.txt"] = "satu".encodeToByteArray()
        h.cloud.files["Dokumen"] = "ekspor".encodeToByteArray()
        val document = h.cloud.entry("Dokumen").copy(name = "Dokumen.docx", sizeBytes = null)

        h.drives.transfer(provider, listOf(h.cloud.folderEntry("Kerja"), document), CloudProvider.ONEDRIVE, "Tujuan")
        assertEquals(CloudSyncResult.DONE, h.engine.run())

        assertEquals(
            mapOf("Tujuan/Kerja/a.txt" to "satu", "Tujuan/Dokumen.docx" to "ekspor"),
            h.other.files.mapValues { it.value.decodeToString() }
        )
        assertEquals(2, h.cloud.files.size)
        assertTrue(h.imported.isEmpty())
        assertEquals(0, CloudFolders(h.paths).incoming.list()!!.size)
    }

    @Test
    fun `a full target is not blamed on the source`() = harness(mirroring = false) { h ->
        h.cloud.files["a.txt"] = byteArrayOf(1)
        h.other.uploadError = CloudException(CloudException.Reason.STORAGE_FULL)
        h.drives.transfer(provider, listOf(h.cloud.entry("a.txt")), CloudProvider.ONEDRIVE, null)

        h.engine.run()

        assertEquals(mapOf(CloudProvider.ONEDRIVE to CloudException.Reason.STORAGE_FULL), h.engine.problems.value)
        assertEquals(1, h.drives.observeJobCounts(provider).first().failed)
    }

    @Test
    fun `a download cut short is tried again and leaves nothing behind`() = harness(mirroring = false) { h ->
        h.cloud.files["a.bin"] = ByteArray(100)
        h.drives.import(provider, listOf(h.cloud.entry("a.bin").copy(sizeBytes = 150)), null)

        assertEquals(CloudSyncResult.RETRY, h.engine.run())
        assertEquals(1, h.database.cloudDao().waitingJobs())
        assertTrue(h.imported.isEmpty())
        assertEquals(0, CloudFolders(h.paths).incoming.list()!!.size)
    }

    @Test
    fun `a missing file fails alone and can be cleared`() = harness(mirroring = false) { h ->
        h.cloud.files["ada.txt"] = byteArrayOf(1)
        val gone = h.cloud.entry("ada.txt").copy(id = "tidak-ada.txt", name = "tidak-ada.txt")
        h.drives.import(provider, listOf(gone, h.cloud.entry("ada.txt")), null)

        assertEquals(CloudSyncResult.DONE, h.engine.run())
        assertEquals(listOf("ada.txt"), h.imported.map { it.first })
        assertEquals(1, h.drives.observeJobCounts(provider).first().failed)
        h.drives.clearFailed(provider)
        assertEquals(0, h.drives.observeJobCounts(provider).first().failed)
    }

    @Test
    fun `disconnecting forgets the account the queue and the switch`() = harness { h ->
        h.addFile("f", "a.txt")
        h.drives.disconnect(provider)

        assertFalse(h.engine.hasWork())
        assertEquals(null, h.drives.observeAccount(provider).first())
        assertEquals(emptySet<String>(), h.settings.preferences.first().cloudMirrorProviders)
    }

    private class Harness(
        val database: TeleDriveDatabase,
        val engine: CloudSyncEngine,
        val drives: CloudDrives,
        val cloud: FakeCloud,
        val other: FakeCloud,
        val settings: FakeSettings,
        val paths: FakeStoragePaths,
        val imported: List<Pair<String, String?>>,
        val queuedUploads: List<String>,
        private val root: File
    ) {
        suspend fun addFile(
            id: String,
            name: String,
            folderId: String? = null,
            content: String = "isi $id"
        ): FileEntity {
            val local = File(root, "$id-$name").apply { writeText(content) }
            val row = FileEntity(
                id = id, folderId = folderId, name = name, sizeBytes = local.length(),
                mimeType = "text/plain", category = FileCategory.DOCUMENT, localPath = local.absolutePath,
                contentHash = "hash-$id", chatId = 7, messageId = 1, remoteFileId = "r$id",
                remoteUniqueId = "u$id", backupState = BackupState.BACKED_UP,
                createdAt = 1, modifiedAt = 1, addedAt = id.hashCode().toLong()
            )
            database.fileDao().upsert(row)
            return row
        }
    }

    private fun harness(
        prefs: UserPreferences? = null,
        network: NetworkStatus = NetworkStatus.UNMETERED,
        mirroring: Boolean = true,
        block: suspend CoroutineScope.(Harness) -> Unit
    ) = runBlocking {
        val root = Files.createTempDirectory("cloud-engine").toFile()
        val database = openMigrated(File(root, "test.db"))
        try {
            val settings = FakeSettings(
                prefs ?: UserPreferences(
                    storageChatId = 7,
                    cloudMirrorProviders = if (mirroring) setOf(provider.name) else emptySet()
                )
            )
            val paths = FakeStoragePaths()
            val channel = ActiveChannel(settings)
            val dao = database.cloudDao()
            val store = CloudCredentialStore(
                PreferenceDataStoreFactory.createWithPath { File(root, "s.preferences_pb").toOkioPath() },
                object : CredentialCipher {
                    override fun encrypt(plaintext: ByteArray) = plaintext
                    override fun decrypt(ciphertext: ByteArray) = ciphertext
                }
            )
            store.save(provider, CloudCredentials("id", "secret", "refresh", "me"))
            database.folderDao().upsert(FolderEntity(id = "pics", chatId = 7, parentId = null, name = "Pics", createdAt = 1, modifiedAt = 1))
            database.folderDao().upsert(FolderEntity(id = "secret", chatId = 7, parentId = null, name = "S", isHidden = true, createdAt = 1, modifiedAt = 1))

            val cloud = FakeCloud()
            val other = FakeCloud()
            val clients = CloudClients { if (it == provider) cloud else other }
            val folders = CloudFolders(paths)
            val imported = mutableListOf<Pair<String, String?>>()
            val queued = mutableListOf<String>()
            val files = object : FileRepository by unused() {
                override suspend fun resolveImportFolder(relativePath: String, parentId: String?) =
                    listOfNotNull(parentId, relativePath.ifBlank { null }).joinToString("/").ifBlank { null }

                override suspend fun importLocalFile(
                    localPath: String,
                    folderId: String?,
                    displayName: String?
                ): AppResult<DriveFile> {
                    assertTrue(File(localPath).isFile)
                    imported += displayName!! to folderId
                    return AppResult.Success(
                        FileEntity(
                            id = displayName, folderId = null, name = displayName, sizeBytes = 1,
                            mimeType = "", category = FileCategory.OTHER, localPath = localPath,
                            contentHash = null, chatId = 7, messageId = null, remoteFileId = null,
                            remoteUniqueId = null, backupState = BackupState.NONE,
                            createdAt = 1, modifiedAt = 1, addedAt = 1
                        ).toDomain()
                    )
                }
            }
            val transfers = object : TransferRepository by unused() {
                override suspend fun enqueueUpload(fileId: String, priority: Int): AppResult<String> {
                    queued += fileId
                    return AppResult.Success(fileId)
                }
            }
            val engine = CloudSyncEngine(
                clients, store, dao, folders, unused<DownloadWriter>(), files, transfers,
                FolderPathResolver(database.folderDao(), channel, database.folderTombstoneDao()),
                MediaSourceFactory(unused(), com.drdisagree.teledrive.core.crypto.StreamCrypto(), com.drdisagree.teledrive.core.crypto.DriveKeys(unused(), database.storageChannelDao(), settings), database.filePartDao()),
                TelegramSession(unused<TelegramAuthRepository>()), settings,
                FakeNetworkMonitor(network), FakePowerMonitor(false), channel, database.fileDao()
            )
            val drives = CloudDrives(
                store, CloudAuthenticator(store, CloudEndpoints::of), clients, dao, folders, unused<FileImporter>(), settings, channel,
                object : CloudWorkScheduler {
                    override fun kick() = Unit
                },
                lazy { engine }
            )
            block(Harness(database, engine, drives, cloud, other, settings, paths, imported, queued, root))
        } finally {
            database.close()
            root.deleteRecursively()
        }
        Unit
    }

    /** Ids are paths, which keeps every assertion readable. */
    private class FakeCloud : CloudDriveClient {
        val files = linkedMapOf<String, ByteArray>()
        val folders = mutableSetOf<String>()
        val replacements = mutableListOf<String?>()
        var uploadError: CloudException? = null
        var uploadAttempts = 0
        var rejects: String? = null

        fun entry(path: String) = CloudEntry(
            path, path.substringAfterLast('/'), false, files.getValue(path).size.toLong(), "", null
        )

        fun folderEntry(path: String) = CloudEntry(path, path.substringAfterLast('/'), true, null, "", null)

        override suspend fun accountName() = "me"
        override suspend fun quota() = CloudQuota(0, null)

        override suspend fun list(folderId: String?, page: String?): CloudPage {
            fun inside(path: String) = path.substringBeforeLast('/', "") == folderId.orEmpty()
            return CloudPage(
                folders.filter(::inside).map(::folderEntry) + files.keys.filter(::inside).map(::entry), null
            )
        }

        override suspend fun open(id: String, exportMimeType: String?, offset: Long): InputStream =
            ByteArrayInputStream(files[id] ?: throw CloudException(CloudException.Reason.NOT_FOUND))
                .apply { skip(offset) }

        override suspend fun findChild(folderId: String?, name: String): CloudEntry? {
            val path = join(folderId, name)
            return if (path in folders) folderEntry(path) else files[path]?.let { entry(path) }
        }

        override suspend fun createFolder(parentId: String?, name: String): CloudEntry =
            folderEntry(join(parentId, name).also { folders += it })

        override suspend fun upload(
            source: UploadSource,
            name: String,
            mimeType: String,
            parentId: String?,
            replaceId: String?,
            onProgress: (Long) -> Unit
        ): String {
            uploadAttempts++
            uploadError?.let { throw it }
            if (name == rejects) throw CloudException(CloudException.Reason.OTHER)
            replacements += replaceId
            val path = replaceId ?: join(parentId, name)
            files[path] = source.read(0, source.length.toInt())
            return path
        }

        val shared = mutableSetOf<String>()
        override suspend fun share(id: String) = CloudLink("https://link/$id", "p").also { shared += id }
        override suspend fun unshare(id: String, permissionId: String) {
            shared -= id
        }

        private fun join(parent: String?, name: String) = if (parent == null) name else "$parent/$name"
    }
}
