package com.drdisagree.teledrive.core.files

import android.content.Context
import android.content.res.AssetFileDescriptor
import android.database.Cursor
import android.database.MatrixCursor
import android.graphics.Point
import android.os.CancellationSignal
import android.os.Handler
import android.os.HandlerThread
import android.os.ParcelFileDescriptor
import android.os.ProxyFileDescriptorCallback
import android.os.storage.StorageManager
import android.provider.DocumentsContract
import android.provider.DocumentsContract.Document
import android.provider.DocumentsContract.Root
import android.provider.DocumentsProvider
import android.system.ErrnoException
import android.system.OsConstants
import com.drdisagree.teledrive.R
import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.core.media.MediaByteSource
import com.drdisagree.teledrive.core.media.MediaSourceFactory
import com.drdisagree.teledrive.core.media.ThumbnailStore
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.DriveFolder
import com.drdisagree.teledrive.domain.model.FileCategory
import com.drdisagree.teledrive.domain.model.FileQuerySpec
import com.drdisagree.teledrive.domain.repository.ChannelRepository
import com.drdisagree.teledrive.domain.repository.FileRepository
import com.drdisagree.teledrive.domain.repository.SettingsRepository
import java.io.File
import java.io.FileNotFoundException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.jetbrains.compose.resources.getString
import org.koin.core.context.GlobalContext

/**
 * Shows the drive in the system file picker, so other apps can open and attach its files. Files
 * that are only in Telegram are streamed. Nothing is listed while the app lock is on, because the
 * picker would walk around it.
 */
class DriveDocumentsProvider : DocumentsProvider() {

    // The provider is created before the application starts Koin, so nothing may be read early.
    private val files: FileRepository by lazy { GlobalContext.get().get() }
    private val settings: SettingsRepository by lazy { GlobalContext.get().get() }
    private val channels: ChannelRepository by lazy { GlobalContext.get().get() }
    private val sources: MediaSourceFactory by lazy { GlobalContext.get().get() }
    private val thumbnails: ThumbnailStore by lazy { GlobalContext.get().get() }

    override fun onCreate(): Boolean = true

    override fun queryRoots(projection: Array<out String>?): Cursor {
        val cursor = MatrixCursor(projection ?: ROOT_COLUMNS)
        val drive = runBlocking {
            val open = settings.preferences.first().let { it.onboardingComplete && !it.appLockEnabled }
            if (open) channels.observeChannels().first().firstOrNull { it.isActive } else null
        } ?: return cursor
        cursor.newRow()
            .add(Root.COLUMN_ROOT_ID, ROOT)
            .add(Root.COLUMN_DOCUMENT_ID, ROOT)
            .add(Root.COLUMN_TITLE, context?.getString(R.string.app_name))
            .add(Root.COLUMN_SUMMARY, drive.displayName)
            .add(Root.COLUMN_ICON, R.mipmap.ic_launcher)
            .add(Root.COLUMN_FLAGS, Root.FLAG_SUPPORTS_SEARCH or Root.FLAG_SUPPORTS_RECENTS)
        return cursor
    }

    override fun queryDocument(documentId: String, projection: Array<out String>?): Cursor = reading {
        val cursor = MatrixCursor(projection ?: DOCUMENT_COLUMNS)
        when {
            documentId == ROOT -> cursor.addFolder(ROOT, context?.getString(R.string.app_name).orEmpty(), 0)
            documentId.startsWith(FOLDER) -> folder(documentId).let { cursor.addFolder(documentId, it.name, it.modifiedAt) }
            else -> cursor.addFile(file(documentId))
        }
        cursor
    }

    override fun queryChildDocuments(
        parentDocumentId: String,
        projection: Array<out String>?,
        sortOrder: String?
    ): Cursor = reading {
        val cursor = MatrixCursor(projection ?: DOCUMENT_COLUMNS)
        val parent = if (parentDocumentId == ROOT) null else folder(parentDocumentId).id
        files.observeFolders(parent, showHidden = false, showArchived = false).first()
            .forEach { cursor.addFolder(FOLDER + it.id, it.name, it.modifiedAt) }
        files.listFiles(FileQuerySpec(folderId = parent, filterByFolder = true)).forEach { cursor.addFile(it) }
        cursor
    }

    override fun queryRecentDocuments(rootId: String, projection: Array<out String>?): Cursor = reading {
        val cursor = MatrixCursor(projection ?: DOCUMENT_COLUMNS)
        files.observeRecent(MAX_RESULTS).first().forEach { cursor.addFile(it) }
        cursor
    }

    override fun querySearchDocuments(rootId: String, query: String, projection: Array<out String>?): Cursor = reading {
        val cursor = MatrixCursor(projection ?: DOCUMENT_COLUMNS)
        files.listFiles(FileQuerySpec(nameQuery = query)).take(MAX_RESULTS).forEach { cursor.addFile(it) }
        cursor
    }

    override fun openDocument(documentId: String, mode: String, signal: CancellationSignal?): ParcelFileDescriptor {
        if (mode != "r") throw UnsupportedOperationException("Read only")
        return reading {
            val file = file(documentId)
            val local = file.localPath?.let(::File)?.takeIf { it.canRead() }
            if (local != null) {
                ParcelFileDescriptor.open(local, ParcelFileDescriptor.MODE_READ_ONLY)
            } else {
                stream(sources.sourceFor(file) ?: throw FileNotFoundException("Not available"), file.sizeBytes)
            }
        }
    }

    private fun stream(source: MediaByteSource, size: Long): ParcelFileDescriptor {
        val storage = requireNotNull(context).getSystemService(StorageManager::class.java)
        val thread = HandlerThread("drive-document").apply { start() }
        return storage.openProxyFileDescriptor(
            ParcelFileDescriptor.MODE_READ_ONLY,
            object : ProxyFileDescriptorCallback() {
                override fun onGetSize(): Long = size

                override fun onRead(offset: Long, count: Int, data: ByteArray): Int {
                    var filled = 0
                    try {
                        // Anything short of [count] would be taken for the end of the file.
                        while (filled < count && offset + filled < size) {
                            val bytes = runBlocking { source.read(offset + filled, count - filled) }
                            if (bytes.isEmpty()) break
                            val used = minOf(bytes.size, count - filled)
                            bytes.copyInto(data, filled, 0, used)
                            filled += used
                        }
                    } catch (e: Exception) {
                        SafeLog.w(TAG, "Streaming a document failed", e)
                        throw ErrnoException("read", OsConstants.EIO)
                    }
                    return filled
                }

                override fun onRelease() {
                    source.close()
                    thread.quitSafely()
                }
            },
            Handler(thread.looper)
        )
    }

    override fun openDocumentThumbnail(
        documentId: String,
        sizeHint: Point?,
        signal: CancellationSignal?
    ): AssetFileDescriptor = reading {
        val file = file(documentId)
        val bytes = thumbnails.thumbnailBytes(file.id) ?: throw FileNotFoundException("No preview")
        val target = File.createTempFile("document", ".jpg", requireNotNull(context).cacheDir)
        target.writeBytes(bytes)
        val opened = ParcelFileDescriptor.open(target, ParcelFileDescriptor.MODE_READ_ONLY)
        // The open descriptor keeps the bytes alive.
        target.delete()
        AssetFileDescriptor(opened, 0, bytes.size.toLong())
    }

    private fun <T> reading(block: suspend () -> T): T = runBlocking {
        if (settings.preferences.first().appLockEnabled) throw FileNotFoundException("Locked")
        block()
    }

    private suspend fun folder(documentId: String): DriveFolder =
        files.getFolder(documentId.removePrefix(FOLDER))?.takeUnless { it.isHidden }
            ?: throw FileNotFoundException("No such folder")

    private suspend fun file(documentId: String): DriveFile =
        files.getFile(documentId.removePrefix(FILE))?.takeUnless { it.isTrashed || it.isHidden }
            ?: throw FileNotFoundException("No such file")

    private fun MatrixCursor.addFolder(id: String, name: String, modifiedAt: Long) {
        newRow()
            .add(Document.COLUMN_DOCUMENT_ID, id)
            .add(Document.COLUMN_DISPLAY_NAME, name)
            .add(Document.COLUMN_MIME_TYPE, Document.MIME_TYPE_DIR)
            .add(Document.COLUMN_LAST_MODIFIED, modifiedAt.takeIf { it > 0 })
            .add(Document.COLUMN_FLAGS, 0)
    }

    private fun MatrixCursor.addFile(file: DriveFile) {
        val visual = file.category == FileCategory.IMAGE || file.category == FileCategory.VIDEO
        newRow()
            .add(Document.COLUMN_DOCUMENT_ID, FILE + file.id)
            .add(Document.COLUMN_DISPLAY_NAME, file.name)
            .add(Document.COLUMN_MIME_TYPE, file.mimeType)
            .add(Document.COLUMN_SIZE, file.sizeBytes)
            .add(Document.COLUMN_LAST_MODIFIED, file.modifiedAt)
            .add(Document.COLUMN_FLAGS, if (visual) Document.FLAG_SUPPORTS_THUMBNAIL else 0)
    }

    companion object {
        private const val TAG = "DocumentsProvider"
        private const val ROOT = "root"
        private const val FOLDER = "folder:"
        private const val FILE = "file:"
        private const val MAX_RESULTS = 60
        private val ROOT_COLUMNS = arrayOf(
            Root.COLUMN_ROOT_ID,
            Root.COLUMN_DOCUMENT_ID,
            Root.COLUMN_TITLE,
            Root.COLUMN_SUMMARY,
            Root.COLUMN_ICON,
            Root.COLUMN_FLAGS
        )
        private val DOCUMENT_COLUMNS = arrayOf(
            Document.COLUMN_DOCUMENT_ID,
            Document.COLUMN_DISPLAY_NAME,
            Document.COLUMN_MIME_TYPE,
            Document.COLUMN_SIZE,
            Document.COLUMN_LAST_MODIFIED,
            Document.COLUMN_FLAGS
        )

        /** The picker keeps its own copy of the roots until told otherwise. */
        fun refresh(context: Context) {
            val roots = DocumentsContract.buildRootsUri(context.packageName + ".documents")
            context.contentResolver.notifyChange(roots, null)
        }
    }
}
