package com.drdisagree.teledrive.core.media

import com.drdisagree.teledrive.core.common.SafeLog
import com.drdisagree.teledrive.core.documents.PhotoCodec
import com.drdisagree.teledrive.core.files.AppStoragePaths
import com.drdisagree.teledrive.data.local.dao.FileDao
import com.drdisagree.teledrive.data.local.dao.PhotoInsightDao
import com.drdisagree.teledrive.data.local.entity.PhotoLookEntity
import com.drdisagree.teledrive.data.mapper.toDomain
import com.drdisagree.teledrive.data.repository.ActiveChannel
import com.drdisagree.teledrive.domain.model.DriveFile
import com.drdisagree.teledrive.domain.model.PhotoCleanupList
import com.drdisagree.teledrive.domain.model.PhotoGroup
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.withContext

/** Finds photos that look alike, are blurred, or are old screenshots. Everything stays on this device. */
@OptIn(ExperimentalCoroutinesApi::class)
class PhotoCleanup(
    private val dao: PhotoInsightDao,
    private val fileDao: FileDao,
    private val codec: PhotoCodec,
    private val thumbnails: ThumbnailStore,
    private val paths: AppStoragePaths,
    private val activeChannel: ActiveChannel,
    private val now: () -> Long = System::currentTimeMillis
) {

    fun observe(): Flow<PhotoCleanupList> = activeChannel.observe().flatMapLatest { chatId ->
        combine(dao.observeLooks(chatId), fileDao.observeImages(chatId)) { looks, rows ->
            sort(looks.associateBy { it.fileId }, rows.map { it.toDomain() }, now())
        }
    }.flowOn(Dispatchers.Default)

    /** Looks at photos that were not looked at before; [onProgress] gets how many are done. */
    suspend fun look(onProgress: (Int) -> Unit) = withContext(Dispatchers.IO) {
        val chatId = activeChannel.id()
        val skipped = mutableListOf<String>()
        var done = 0
        while (skipped.size < MAX_SKIPPED) {
            val photos = dao.unseen(chatId, BATCH, skipped)
            if (photos.isEmpty()) break
            for (photo in photos) {
                currentCoroutineContext().ensureActive()
                val look = try {
                    lookAt(photo.id, photo.localPath)
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    SafeLog.w(TAG, "A photo could not be looked at", e)
                    null
                }
                if (look == null) skipped += photo.id else dao.upsert(look)
                onProgress(++done)
            }
        }
    }

    private suspend fun lookAt(id: String, localPath: String?): PhotoLookEntity? {
        val local = localPath?.let(::File)?.takeIf { it.isFile && it.canRead() }
        if (local != null) {
            codec.gray(local, LOOK_SIDE)?.let {
                return PhotoLookEntity(id, PhotoLook.hash(it), PhotoLook.sharpness(it), now())
            }
        }
        // A small preview tells what the photo shows, but not whether it is sharp.
        val preview = thumbnails.thumbnailBytes(id) ?: return null
        val copy = File.createTempFile("look", null, paths.cacheDir.apply { mkdirs() })
        return try {
            copy.writeBytes(preview)
            codec.gray(copy, LOOK_SIDE)?.let { PhotoLookEntity(id, PhotoLook.hash(it), null, now()) }
        } finally {
            copy.delete()
        }
    }

    companion object {
        private const val TAG = "PhotoCleanup"
        private const val LOOK_SIDE = 640
        private const val BATCH = 40

        /** Every skipped id goes into the next query. */
        private const val MAX_SKIPPED = 400
        private const val MAX_DISTANCE = 6
        private const val BLURRED_BELOW = 0.52

        /** Photos of the same moment are taken close together; far apart they only look alike by chance. */
        private const val SAME_MOMENT_MS = 60 * 60_000L
        private const val OLD_SCREENSHOT_MS = 30L * 24 * 60 * 60 * 1000
        private val SCREENSHOT = Regex("screen[ _-]?shot|tangkapan[ _-]?layar|^screenrecorder", RegexOption.IGNORE_CASE)

        internal fun sort(looks: Map<String, PhotoLookEntity>, photos: List<DriveFile>, now: Long): PhotoCleanupList {
            val screenshots = photos.filter { SCREENSHOT.containsMatchIn(it.name) }
            val shot = screenshots.mapTo(HashSet()) { it.id }
            return PhotoCleanupList(
                similar = groups(photos.filter { it.id !in shot && it.id in looks }, looks),
                blurred = photos.filter { photo ->
                    photo.id !in shot && !photo.isFavorite && (looks[photo.id]?.sharpness ?: 1.0) < BLURRED_BELOW
                },
                screenshots = screenshots.filter { !it.isFavorite && now - it.createdAt > OLD_SCREENSHOT_MS }
                    .sortedBy { it.createdAt }
            )
        }

        private fun groups(photos: List<DriveFile>, looks: Map<String, PhotoLookEntity>): List<PhotoGroup> {
            val ordered = photos.sortedBy { it.createdAt }
            val taken = HashSet<String>()
            val found = mutableListOf<PhotoGroup>()
            ordered.forEachIndexed { index, first ->
                if (first.id in taken) return@forEachIndexed
                val alike = mutableListOf(first)
                for (next in index + 1 until ordered.size) {
                    val other = ordered[next]
                    if (other.createdAt - alike.last().createdAt > SAME_MOMENT_MS) break
                    if (other.id in taken) continue
                    if (PhotoLook.distance(looks.getValue(first.id).hash, looks.getValue(other.id).hash) <= MAX_DISTANCE) alike += other
                }
                if (alike.size < 2) return@forEachIndexed
                taken += alike.map { it.id }
                found += PhotoGroup(
                    alike.sortedWith(
                        compareByDescending<DriveFile> { it.isFavorite }
                            .thenByDescending { looks.getValue(it.id).sharpness ?: 0.0 }
                            .thenByDescending { it.sizeBytes }
                    )
                )
            }
            return found.sortedByDescending { it.photos.size }
        }
    }
}
